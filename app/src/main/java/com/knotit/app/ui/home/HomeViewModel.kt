package com.knotit.app.ui.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.knotit.app.data.AppContainer
import com.knotit.app.data.local.EventEntity
import com.knotit.app.data.local.KnotLogEntity
import com.knotit.app.data.local.WeekStartDay
import com.knotit.app.data.repository.KnotRepository
import com.knotit.app.domain.CadenceCalculator
import com.knotit.app.domain.CadenceType
import com.knotit.app.domain.DailyRollup
import com.knotit.app.domain.NarrativeEngine
import com.knotit.app.domain.NarrativePrompt
import com.knotit.app.domain.RollupAggregator
import com.knotit.app.ui.sheets.KnotToastController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class ChildRowState(val event: EventEntity, val status: String)

data class EventCardState(
    val event: EventEntity,
    val status: String,
    val children: List<ChildRowState>,
    val weekRollup: Map<String, DailyRollup>,
)

data class HomeUiState(
    val loaded: Boolean = false,
    val prompts: List<NarrativePrompt> = emptyList(),
    val cards: List<EventCardState> = emptyList(),
    val weekStartDay: WeekStartDay = WeekStartDay.MONDAY,
    val weekStart: LocalDate = LocalDate.now(),
    val today: LocalDate = LocalDate.now(),
    val totalKnots: Int = 0,
)

enum class StarterTemplate { FITNESS, SICK, LIFE, PARTNER }

class HomeViewModel(private val container: AppContainer) : ViewModel() {

    val repository: KnotRepository = container.knotRepository
    val photoCompressor = container.photoCompressor

    val toastController = KnotToastController(repository, viewModelScope)
    val toast = toastController.toast

    val uiState: StateFlow<HomeUiState> = combine(
        repository.observeAllEvents(),
        repository.observeAllLogs(),
        container.preferencesRepository.preferencesFlow,
    ) { events, logs, prefs ->
        val today = LocalDate.now()
        val weekStart = KnotVisualMapper.weekStartOf(today, prefs.weekStartDay)
        val weekEnd = weekStart.plusDays(6)
        val sorted = events.filter { it.deletedAt == null }
        val byId = sorted.associateBy { it.id }
        val tops = sorted.filter { it.parentId == null }.sortedBy { it.sortOrder }
        val cards = tops.map { top ->
            val familyLogs = RollupAggregator.logsForParentCategory(top.id, sorted, logs)
            val children = sorted.filter { it.parentId == top.id }.sortedBy { it.sortOrder }.map { child ->
                ChildRowState(
                    child,
                    CadenceCalculator.calculate(child, logs.filter { it.eventId == child.id && it.deletedAt == null }, top, today)
                        .primaryStatusText,
                )
            }
            val rollup = RollupAggregator.rollupForParent(top.id, sorted, logs)
                .filterKeys { it >= weekStart.toString() && it <= weekEnd.toString() }
            EventCardState(
                event = top,
                status = CadenceCalculator.calculate(top, familyLogs, null, today).primaryStatusText,
                children = children,
                weekRollup = rollup,
            )
        }
        HomeUiState(
            loaded = true,
            prompts = NarrativeEngine.generatePrompts(prefs.displayName, sorted, logs, today),
            cards = cards,
            weekStartDay = prefs.weekStartDay,
            weekStart = weekStart,
            today = today,
            totalKnots = logs.count { it.deletedAt == null },
        ).also { byId.size }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    fun tie(event: EventEntity) = toastController.tie(event)

    fun undoToast() = toastController.undo()
    fun dismissToast() = toastController.dismiss()

    fun resolvePending(logId: String, chosenEventId: String) {
        viewModelScope.launch { repository.resolvePendingSubSelection(logId, chosenEventId) }
    }

    fun move(event: EventEntity, delta: Int) {
        viewModelScope.launch {
            val siblings = repository.getAllActiveEvents()
                .filter { it.parentId == event.parentId }
                .sortedBy { it.sortOrder }
                .map { it.id }
                .toMutableList()
            val i = siblings.indexOf(event.id)
            val j = i + delta
            if (i < 0 || j !in siblings.indices) return@launch
            siblings[i] = siblings[j].also { siblings[j] = siblings[i] }
            repository.reorderEvents(siblings)
        }
    }

    fun addTemplate(template: StarterTemplate) {
        viewModelScope.launch {
            val md = LocalDate.now().let { "%02d-%02d".format(it.monthValue, it.dayOfMonth) }
            when (template) {
                StarterTemplate.FITNESS -> {
                    val p = repository.createEvent("健身", cadenceType = CadenceType.CONTINUOUS, thresholdDays = 2, reminderEnabled = true)
                    listOf("胸部训练", "背部训练", "腿部训练", "有氧跑步").forEach {
                        repository.createEvent(it, parentId = p.id)
                    }
                }
                StarterTemplate.SICK -> {
                    val p = repository.createEvent("生病", cadenceType = CadenceType.OBSERVATION)
                    listOf("偏头痛", "过敏").forEach { repository.createEvent(it, parentId = p.id) }
                }
                StarterTemplate.LIFE -> {
                    val p = repository.createEvent("生活", cadenceType = CadenceType.OBSERVATION)
                    repository.createEvent(
                        "换猫砂", parentId = p.id, cadenceType = CadenceType.PERIODIC,
                        thresholdDays = 30, reminderEnabled = true,
                    )
                }
                StarterTemplate.PARTNER -> {
                    val p = repository.createEvent("伴侣", cadenceType = CadenceType.OBSERVATION)
                    repository.createEvent(
                        "纪念日", parentId = p.id, cadenceType = CadenceType.ANNIVERSARY,
                        anchorDate = md, remindAdvanceDays = 3, reminderEnabled = true,
                    )
                }
            }
        }
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                HomeViewModel(AppContainer.getInstance(context.applicationContext)) as T
        }
    }
}
