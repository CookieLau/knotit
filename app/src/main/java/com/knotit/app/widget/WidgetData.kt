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
    val cadenceType: CadenceType,
    val canTie: Boolean,
    val totalLogs: Int,
    val daysCount: Int?,
    val currentStreak: Int,
    val remainingDays: Int?,
    val overdueDays: Int?,
    val daysSinceAnchor: Int?,
    val daysUntilNextAnniversary: Int?,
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
            cadenceType = cadence,
            canTie = cadence != CadenceType.ANNIVERSARY,
            totalLogs = relevantLogs.size,
            daysCount = summary.daysSinceLast,
            currentStreak = summary.currentStreak,
            remainingDays = summary.remainingDays,
            overdueDays = summary.overdueDays,
            daysSinceAnchor = summary.daysSinceAnchor,
            daysUntilNextAnniversary = summary.daysUntilNextAnniversary,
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

    /**
     * Generates a rich, authentic demo snapshot used when a widget has not been bound to an event
     * yet (or its bound event was deleted), so widgets never appear as blank boxes.
     */
    fun sampleSnapshot(isDark: Boolean): WidgetSnapshot {
        val today = LocalDate.now()
        val primaryColor = KnotPalette.colorIntFor("01", isDark) // 赭石
        val secondaryColor = KnotPalette.colorIntFor("02", isDark) // 竹青
        val labels = listOf("一", "二", "三", "四", "五", "六", "日")
        val weekStart = today.with(DayOfWeek.MONDAY).let { if (it.isAfter(today)) it.minusWeeks(1) else it }
        val sampleWeekDays = (0..6).map { offset ->
            val d = weekStart.plusDays(offset.toLong())
            val isToday = d == today
            val tied = !d.isAfter(today) && (offset in listOf(0, 1, 3, 4, 5) || isToday)
            WidgetDayKnot(
                localDate = d.toString(),
                dayOfMonth = d.dayOfMonth,
                knotColorInts = when {
                    !tied -> emptyList()
                    offset == 4 -> listOf(primaryColor, secondaryColor)
                    else -> listOf(primaryColor)
                },
                count = when {
                    !tied -> 0
                    offset == 4 -> 2
                    else -> 1
                },
                hasPendingSubSelection = false,
                isToday = isToday,
            )
        }

        val firstOfMonth = today.withDayOfMonth(1)
        val sampleMonthCells = (1..today.lengthOfMonth()).map { d ->
            val date = firstOfMonth.plusDays((d - 1).toLong())
            val idx = date.dayOfWeek.value - 1
            val isToday = date == today
            val tied = !date.isAfter(today) && (d % 2 == 1 || d % 5 == 0 || isToday)
            val knot = if (tied || isToday) {
                WidgetDayKnot(
                    localDate = date.toString(),
                    dayOfMonth = d,
                    knotColorInts = if (tied) listOf(if (d % 5 == 0) secondaryColor else primaryColor) else emptyList(),
                    count = if (tied) 1 else 0,
                    isToday = isToday,
                )
            } else null
            WidgetMonthCell(date.toString(), d, idx, knot)
        }
        val monthCount = sampleMonthCells.sumOf { it.knot?.count ?: 0 }.coerceAtLeast(6)

        return WidgetSnapshot(
            eventId = "",
            name = "示例 · 习惯养成",
            colorKey = "01",
            isDark = isDark,
            weekStartDay = WeekStartDay.MONDAY,
            cadenceType = CadenceType.CONTINUOUS,
            canTie = false,
            totalLogs = 12,
            daysCount = 0,
            currentStreak = 6,
            remainingDays = null,
            overdueDays = null,
            daysSinceAnchor = null,
            daysUntilNextAnniversary = null,
            statusText = "示例 · 点击配置事项",
            knotColorInt = primaryColor,
            todayCount = 1,
            todayPending = false,
            todayColorInts = listOf(primaryColor),
            weekDays = sampleWeekDays,
            weekdayLabels = labels,
            monthCells = sampleMonthCells,
            monthNumber = today.monthValue,
            monthKnotCount = monthCount,
        )
    }
}
