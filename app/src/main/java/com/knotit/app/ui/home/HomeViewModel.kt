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
import com.knotit.app.domain.DailyRollup
import com.knotit.app.domain.NarrativeEngine
import com.knotit.app.domain.NarrativePrompt
import com.knotit.app.domain.RollupAggregator
import com.knotit.app.ui.sheets.KnotToastController
import kotlinx.coroutines.Dispatchers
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
        val activeLogs = logs.filter { it.deletedAt == null }
        val logsByEventId = activeLogs.groupBy { it.eventId }
        val tops = sorted.filter { it.parentId == null }.sortedBy { it.sortOrder }
        val cards = tops.map { top ->
            val familyLogs = RollupAggregator.logsForParentCategory(top.id, sorted, activeLogs)
            val children = sorted.filter { it.parentId == top.id }.sortedBy { it.sortOrder }.map { child ->
                ChildRowState(
                    child,
                    CadenceCalculator.calculate(child, logsByEventId[child.id].orEmpty(), top, today)
                        .primaryStatusText,
                )
            }
            val rollup = RollupAggregator.rollupForParent(top.id, sorted, activeLogs)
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
            prompts = NarrativeEngine.generatePrompts(prefs.displayName, sorted, activeLogs, today),
            cards = cards,
            weekStartDay = prefs.weekStartDay,
            weekStart = weekStart,
            today = today,
            totalKnots = activeLogs.size,
        )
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

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                HomeViewModel(AppContainer.getInstance(context.applicationContext)) as T
        }
    }
}
