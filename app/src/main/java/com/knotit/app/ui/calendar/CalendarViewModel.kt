package com.knotit.app.ui.calendar

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.knotit.app.data.AppContainer
import com.knotit.app.data.local.EventEntity
import com.knotit.app.data.local.KnotLogEntity
import com.knotit.app.data.local.WeekStartDay
import com.knotit.app.data.repository.KnotRepository
import com.knotit.app.domain.DailyRollup
import com.knotit.app.domain.DayKnotInfo
import com.knotit.app.ui.home.KnotVisualMapper
import com.knotit.app.ui.sheets.KnotToastController
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth

enum class CalendarMode(val label: String) { WEEK("周"), MONTH("月"), YEAR("年") }

data class CalendarData(
    val events: List<EventEntity> = emptyList(),
    val logs: List<KnotLogEntity> = emptyList(),
    val weekStartDay: WeekStartDay = WeekStartDay.MONDAY,
)

class CalendarViewModel(container: AppContainer) : ViewModel() {

    val repository: KnotRepository = container.knotRepository
    val photoCompressor = container.photoCompressor

    val toastController = KnotToastController(repository, viewModelScope)
    val toast = toastController.toast

    var mode by mutableStateOf(CalendarMode.WEEK)
        private set
    /** Any date inside the displayed week. */
    var weekAnchor by mutableStateOf(LocalDate.now())
        private set
    var month by mutableStateOf(YearMonth.now())
        private set
    var year by mutableStateOf(LocalDate.now().year)
        private set
    var filterParentId by mutableStateOf<String?>(null)
        private set
    var filterChildId by mutableStateOf<String?>(null)
        private set

    val data: StateFlow<CalendarData> = combine(
        repository.observeAllEvents(),
        repository.observeAllLogs(),
        container.preferencesRepository.preferencesFlow,
    ) { events, logs, prefs ->
        CalendarData(events.filter { it.deletedAt == null }, logs.filter { it.deletedAt == null }, prefs.weekStartDay)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CalendarData())

    fun selectMode(newMode: CalendarMode) {
        mode = newMode
    }

    fun selectParent(id: String?) {
        filterParentId = id
        filterChildId = null
    }

    fun selectChild(id: String?) {
        filterChildId = id
    }

    /** Public deep-link trigger (e.g. Month Widget): show Month View for [yearMonth] and [eventId]. */
    fun openMonth(yearMonth: YearMonth, eventId: String?) {
        mode = CalendarMode.MONTH
        month = yearMonth
        year = yearMonth.year
        if (eventId == null) {
            filterParentId = null
            filterChildId = null
        } else {
            val ev = data.value.events.firstOrNull { it.id == eventId }
            if (ev?.parentId != null) {
                filterParentId = ev.parentId
                filterChildId = ev.id
            } else {
                filterParentId = eventId
                filterChildId = null
            }
        }
    }

    fun jumpToToday() {
        val today = LocalDate.now()
        weekAnchor = today
        month = YearMonth.from(today)
        year = today.year
    }

    fun isAwayFromToday(weekStartDay: WeekStartDay): Boolean {
        val today = LocalDate.now()
        return when (mode) {
            CalendarMode.WEEK -> KnotVisualMapper.weekStartOf(weekAnchor, weekStartDay) !=
                KnotVisualMapper.weekStartOf(today, weekStartDay)
            CalendarMode.MONTH -> month != YearMonth.from(today)
            CalendarMode.YEAR -> year != today.year
        }
    }

    fun step(delta: Int) {
        when (mode) {
            CalendarMode.WEEK -> weekAnchor = weekAnchor.plusWeeks(delta.toLong())
            CalendarMode.MONTH -> { month = month.plusMonths(delta.toLong()); year = month.year }
            CalendarMode.YEAR -> year = (year + delta).coerceAtMost(LocalDate.now().year)
        }
    }

    fun openMonthFromYear(ym: YearMonth) {
        month = ym
        mode = CalendarMode.MONTH
    }

    companion object {
        /** Aggregates all active events' logs across every category, preserving each log's event color. */
        fun rollupForAllEvents(
            allEvents: List<EventEntity>,
            allLogs: List<KnotLogEntity>,
        ): Map<String, DailyRollup> {
            val activeEventsById = allEvents.filter { it.deletedAt == null }.associateBy { it.id }
            return allLogs
                .asSequence()
                .filter { it.deletedAt == null }
                .sortedBy { it.occurredAt }
                .mapNotNull { log ->
                    val event = activeEventsById[log.eventId] ?: return@mapNotNull null
                    DayKnotInfo(
                        logId = log.id,
                        eventId = event.id,
                        eventName = event.name,
                        parentEventId = event.parentId,
                        colorKey = event.colorKey,
                        occurredAt = log.occurredAt,
                        endedAt = log.endedAt,
                        localDate = log.localDate,
                        pendingSubSelection = log.pendingSubSelection,
                        note = log.note,
                    )
                }
                .groupBy { it.localDate }
                .mapValues { (date, dayKnots) -> DailyRollup(localDate = date, knots = dayKnots) }
        }

        fun factory(context: Context): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                CalendarViewModel(AppContainer.getInstance(context.applicationContext)) as T
        }
    }
}
