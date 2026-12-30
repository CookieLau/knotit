package com.knotit.app.widget

import android.content.Context
import android.content.res.Configuration
import com.knotit.app.core.canvas.WidgetDayKnot
import com.knotit.app.core.canvas.WidgetMonthCell
import com.knotit.app.core.theme.KnotPalette
import com.knotit.app.data.AppContainer
import com.knotit.app.data.local.ThemeMode
import com.knotit.app.data.local.WeekStartDay
import com.knotit.app.domain.CadenceCalculator
import com.knotit.app.domain.CadenceType
import com.knotit.app.domain.DailyRollup
import com.knotit.app.domain.RollupAggregator
import java.time.DayOfWeek
import java.time.LocalDate

data class WidgetSnapshot(
    val eventId: String,
    val name: String,
    val colorKey: String,
    val isDark: Boolean,
    val weekStartDay: WeekStartDay,
    val canTie: Boolean,
    val daysCount: Int?,
    val statusText: String,
    val knotColorInt: Int,
    val todayCount: Int,
    val todayPending: Boolean,
    val todayColorInts: List<Int>,
    val weekDays: List<WidgetDayKnot>,
    val weekdayLabels: List<String>,
    val monthCells: List<WidgetMonthCell>,
    val monthNumber: Int,
    val monthKnotCount: Int,
)

object WidgetData {

    fun resolveIsDark(context: Context, mode: ThemeMode): Boolean = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM ->
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
    }

    suspend fun isDark(context: Context): Boolean =
        resolveIsDark(context, AppContainer.getInstance(context).preferencesRepository.getPreferences().themeMode)

    suspend fun load(context: Context, eventId: String): WidgetSnapshot? {
        val container = AppContainer.getInstance(context)
        val prefs = container.preferencesRepository.getPreferences()
        val repo = container.knotRepository
        val event = repo.getEventById(eventId)?.takeIf { it.deletedAt == null } ?: return null
        val allEvents = repo.getAllActiveEvents()
        val allLogs = repo.getAllActiveLogs()
        val parent = event.parentId?.let { pid -> allEvents.firstOrNull { it.id == pid } }
        val isDark = resolveIsDark(context, prefs.themeMode)
        val today = LocalDate.now()

        val rollup: Map<String, DailyRollup> = if (event.parentId == null) {
            RollupAggregator.rollupForParent(event.id, allEvents, allLogs)
        } else {
            RollupAggregator.rollupForSingleEvent(event.id, allEvents, allLogs)
        }
        val relevantLogs = if (event.parentId == null) {
            RollupAggregator.logsForParentCategory(event.id, allEvents, allLogs)
        } else allLogs.filter { it.eventId == event.id }
        val summary = CadenceCalculator.calculate(event, relevantLogs, parent, today)

        fun colorInt(key: String) = KnotPalette.colorIntFor(key, isDark)
        fun dayKnot(date: LocalDate): WidgetDayKnot {
            val r = rollup[date.toString()]
            return WidgetDayKnot(
                localDate = date.toString(),
                dayOfMonth = date.dayOfMonth,
                knotColorInts = r?.colorKeys?.distinct()?.take(3)?.map(::colorInt) ?: emptyList(),
                count = r?.count ?: 0,
                hasPendingSubSelection = r?.hasPendingSubSelection ?: false,
                isToday = date == today,
            )
        }

        val sundayFirst = prefs.weekStartDay == WeekStartDay.SUNDAY
        val weekStart = today.with(if (sundayFirst) DayOfWeek.SUNDAY else DayOfWeek.MONDAY)
            .let { if (it.isAfter(today)) it.minusWeeks(1) else it }
        val weekDays = (0..6).map { dayKnot(weekStart.plusDays(it.toLong())) }
        val labels = if (sundayFirst) listOf("日", "一", "二", "三", "四", "五", "六")
        else listOf("一", "二", "三", "四", "五", "六", "日")

        val firstOfMonth = today.withDayOfMonth(1)
        val monthCells = (1..today.lengthOfMonth()).map { d ->
            val date = firstOfMonth.plusDays((d - 1).toLong())
            val idx = if (sundayFirst) date.dayOfWeek.value % 7 else date.dayOfWeek.value - 1
            val k = dayKnot(date)
            WidgetMonthCell(date.toString(), d, idx, k.takeIf { it.count > 0 || it.isToday })
        }
        val monthCount = monthCells.sumOf { it.knot?.count ?: 0 }

        val cadence = summary.effectiveCadence
        val todayKnot = rollup[today.toString()]
        return WidgetSnapshot(
            eventId = event.id,
            name = event.name,
            colorKey = event.colorKey,
            isDark = isDark,
            weekStartDay = prefs.weekStartDay,
            canTie = cadence == CadenceType.CONTINUOUS || cadence == CadenceType.PERIODIC ||
                cadence == CadenceType.INHERIT,
            daysCount = summary.daysSinceLast,
            statusText = summary.primaryStatusText,
            knotColorInt = colorInt(event.colorKey),
            todayCount = todayKnot?.count ?: 0,
            todayPending = todayKnot?.hasPendingSubSelection ?: false,
            todayColorInts = todayKnot?.colorKeys?.distinct()?.take(3)?.map(::colorInt) ?: emptyList(),
            weekDays = weekDays,
            weekdayLabels = labels,
            monthCells = monthCells,
            monthNumber = today.monthValue,
            monthKnotCount = monthCount,
        )
    }
}
