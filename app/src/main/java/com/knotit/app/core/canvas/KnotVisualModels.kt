package com.knotit.app.core.canvas

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Pure visual data model for a single day's knot state, decoupled from Room/domain entities.
 */
@Immutable
data class DayKnotVisual(
    val localDate: String,
    val dayOfMonth: Int,
    val knotColors: List<Color>,
    val count: Int,
    val hasPendingSubSelection: Boolean = false,
    val isToday: Boolean = false,
)

/**
 * Visual slot for one column of a 7-day horizontal week rope.
 */
@Immutable
data class WeekDaySlot(
    val localDate: String,
    val dayOfWeekLabel: String,
    val dayOfMonth: Int,
    val knot: DayKnotVisual? = null,
)

/**
 * Visual cell for one day in a month meander rope or year bead calendar.
 *
 * @property dayOfWeekIndex 0..6 column index aligned with the user's configured week start day.
 */
@Immutable
data class MonthDayCell(
    val localDate: String,
    val dayOfMonth: Int,
    val dayOfWeekIndex: Int,
    val knot: DayKnotVisual? = null,
)
