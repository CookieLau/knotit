package com.knotit.app.ui.home

import com.knotit.app.core.canvas.DayKnotVisual
import com.knotit.app.core.canvas.MonthDayCell
import com.knotit.app.core.canvas.WeekDaySlot
import com.knotit.app.core.theme.KnotPalette
import com.knotit.app.data.local.WeekStartDay
import com.knotit.app.domain.DailyRollup
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** Maps domain rollups to pure canvas visual models (shared by Home & Calendar). */
object KnotVisualMapper {

    fun startDow(start: WeekStartDay): DayOfWeek =
        if (start == WeekStartDay.SUNDAY) DayOfWeek.SUNDAY else DayOfWeek.MONDAY

    fun weekdayLabels(start: WeekStartDay): List<String> {
        val base = listOf("一", "二", "三", "四", "五", "六", "日")
        return if (start == WeekStartDay.SUNDAY) listOf("日") + base.take(6) else base
    }

    fun weekStartOf(date: LocalDate, start: WeekStartDay): LocalDate {
        val offset = (date.dayOfWeek.value - startDow(start).value + 7) % 7
        return date.minusDays(offset.toLong())
    }

    fun dayIndex(date: LocalDate, start: WeekStartDay): Int =
        (date.dayOfWeek.value - startDow(start).value + 7) % 7

    private fun visual(
        date: LocalDate,
        rollup: Map<String, DailyRollup>,
        isDark: Boolean,
        today: LocalDate,
    ): DayKnotVisual {
        val r = rollup[date.toString()]
        return DayKnotVisual(
            localDate = date.toString(),
            dayOfMonth = date.dayOfMonth,
            knotColors = r?.knots?.map { KnotPalette.colorFor(it.colorKey, isDark) }.orEmpty(),
            count = r?.count ?: 0,
            hasPendingSubSelection = r?.hasPendingSubSelection ?: false,
            isToday = date == today,
        )
    }

    fun weekSlots(
        weekStart: LocalDate,
        rollup: Map<String, DailyRollup>,
        start: WeekStartDay,
        isDark: Boolean,
        today: LocalDate = LocalDate.now(),
    ): List<WeekDaySlot> {
        val labels = weekdayLabels(start)
        return (0 until 7).map { i ->
            val d = weekStart.plusDays(i.toLong())
            WeekDaySlot(
                localDate = d.toString(),
                dayOfWeekLabel = labels[i],
                dayOfMonth = d.dayOfMonth,
                knot = visual(d, rollup, isDark, today),
            )
        }
    }

    fun monthCells(
        ym: YearMonth,
        rollup: Map<String, DailyRollup>,
        start: WeekStartDay,
        isDark: Boolean,
        today: LocalDate = LocalDate.now(),
    ): List<MonthDayCell> = (1..ym.lengthOfMonth()).map { day ->
        val d = ym.atDay(day)
        MonthDayCell(
            localDate = d.toString(),
            dayOfMonth = day,
            dayOfWeekIndex = dayIndex(d, start),
            knot = visual(d, rollup, isDark, today),
        )
    }
}
