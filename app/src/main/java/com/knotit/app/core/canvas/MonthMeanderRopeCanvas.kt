package com.knotit.app.core.canvas

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.knotit.app.core.theme.KnotTheme
import kotlin.math.ceil

/**
 * Column-aligned continuous meandering rope across a full month (DESIGN_SYSTEM.md §4.3).
 *
 * - Strictly starts at Day 1's weekday column and ends with a tassel at the last day (28/29/30/31).
 * - Connects end of each week row (col 6 + offset) to start of next week row (col 0) via smooth
 *   Cubic Bézier corridor curves at 55% [ropeBase] alpha, never overlapping date numbers.
 * - Displays tabular date digits cleanly above each node and supports tap on any day cell.
 */
@Composable
fun MonthMeanderRopeCanvas(
    cells: List<MonthDayCell>,
    modifier: Modifier = Modifier,
    showWeekdayHeaders: Boolean = true,
    weekdayLabels: List<String> = listOf("一", "二", "三", "四", "五", "六", "日"),
    knotSize: Dp = 22.dp,
    ropeWidth: Dp = 2.5.dp,
    rowPitch: Dp = 64.dp,
    backgroundColor: Color = KnotTheme.colors.surfaceCard,
    onDayClick: ((localDate: String, hasKnots: Boolean) -> Unit)? = null,
) {
    val colors = KnotTheme.colors
    val typography = KnotTheme.typography
    val textMeasurer = rememberTextMeasurer()

    val positionedCells = remember(cells) {
        if (cells.isEmpty()) {
            emptyList()
        } else {
            val firstOffset = cells.first().dayOfWeekIndex.coerceIn(0, 6)
            cells.map { cell ->
                val linear = firstOffset + (cell.dayOfMonth - 1)
                PositionedMonthCell(
                    cell = cell,
                    row = linear / 7,
                    col = cell.dayOfWeekIndex.coerceIn(0, 6),
                )
            }
        }
    }

    val rowCount = remember(positionedCells) {
        if (positionedCells.isEmpty()) 5
        else (positionedCells.maxOf { it.row } + 1).coerceAtLeast(4)
    }

    val cellsByRow = remember(positionedCells) {
        positionedCells.groupBy { it.row }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "month_today_pulse")
    val pulseProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    val canvasHeight = rowPitch * rowCount + 12.dp

    Column(modifier = modifier.fillMaxWidth()) {
        if (showWeekdayHeaders && weekdayLabels.size == 7) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
            ) {
                weekdayLabels.forEach { label ->
                    Text(
                        text = label,
                        modifier = Modifier.weight(1f),
                        style = typography.calendarWeekday,
                        color = colors.textMuted,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        val tapModifier = if (onDayClick != null) {
            Modifier.pointerInput(positionedCells, rowCount) {
                detectTapGestures { offset ->
                    val sideInsetPx = 14.dp.toPx()
                    val gridWidth = (size.width - sideInsetPx * 2f).coerceAtLeast(1f)
                    val colWidth = gridWidth / 7f
                    val pitchPx = rowPitch.toPx()
                    val topPadPx = 6.dp.toPx()

                    val tappedCol = ((offset.x - sideInsetPx) / colWidth).toInt()
                    val tappedRow = ((offset.y - topPadPx) / pitchPx).toInt()

                    if (tappedCol in 0..6 && tappedRow in 0 until rowCount) {
                        val hit = positionedCells.firstOrNull {
                            it.row == tappedRow && it.col == tappedCol
                        }
                        if (hit != null) {
                            onDayClick(hit.cell.localDate, (hit.cell.knot?.count ?: 0) > 0)
                        }
                    }
                }
            }
        } else {
            Modifier
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(canvasHeight)
                .then(tapModifier),
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f || positionedCells.isEmpty()) return@Canvas

            val sideInsetPx = 14.dp.toPx()
            val gridWidth = (w - sideInsetPx * 2f).coerceAtLeast(1f)
            val colWidth = gridWidth / 7f
            val pitchPx = rowPitch.toPx()
            val topPadPx = 6.dp.toPx()

            val ropeWidthPx = ropeWidth.toPx()
            val knotSizePx = knotSize.toPx()

            // Within each row of height `pitchPx`:
            // - Date digit sits near y = rowTop + 10.dp
            // - Rope line sits at y = rowTop + 34.dp
            // - Inter-row meander corridor runs cleanly in the gap between row r's rope
            //   and row (r+1)'s date digits (around rowTop + 53.dp)
            val digitOffsetY = 9.dp.toPx()
            val ropeOffsetY = 33.dp.toPx()
            val corridorOffsetFromRowTop = 53.dp.toPx()

            fun colCenterX(col: Int): Float = sideInsetPx + (col + 0.5f) * colWidth
            fun rowRopeY(row: Int): Float = topPadPx + row * pitchPx + ropeOffsetY

            // 1. Draw inter-row Cubic Bézier meander corridors first (at 55% ropeBase alpha)
            for (r in 0 until rowCount - 1) {
                val currentRowCells = cellsByRow[r].orEmpty()
                val nextRowCells = cellsByRow[r + 1].orEmpty()
                if (currentRowCells.isEmpty() || nextRowCells.isEmpty()) continue

                val endCol = currentRowCells.maxOf { it.col }
                val startColNext = nextRowCells.minOf { it.col }

                val yCurr = rowRopeY(r)
                val yNext = rowRopeY(r + 1)
                val yCorridor = topPadPx + r * pitchPx + corridorOffsetFromRowTop

                val xEnd = colCenterX(endCol)
                val xNextStart = colCenterX(startColNext)
                val turnOutRight = (xEnd + 12.dp.toPx()).coerceAtMost(w - 4.dp.toPx())
                val turnOutLeft = (xNextStart - 12.dp.toPx()).coerceAtLeast(4.dp.toPx())

                val corridorPath = Path().apply {
                    moveTo(xEnd, yCurr)
                    // Smooth right turnaround down into corridor
                    cubicTo(
                        turnOutRight + 4.dp.toPx(), yCurr,
                        turnOutRight + 4.dp.toPx(), yCorridor,
                        xEnd - colWidth * 0.25f, yCorridor,
                    )
                    // Straight clean traversal across the inter-row whitespace corridor
                    lineTo(xNextStart + colWidth * 0.25f, yCorridor)
                    // Smooth left turnaround down into next row's col 0
                    cubicTo(
                        turnOutLeft - 4.dp.toPx(), yCorridor,
                        turnOutLeft - 4.dp.toPx(), yNext,
                        xNextStart, yNext,
                    )
                }

                drawHempRopePath(
                    path = corridorPath,
                    ropeBase = colors.ropeBase,
                    ropeHighlight = colors.ropeHighlight,
                    strokeWidthPx = ropeWidthPx * 0.9f,
                    alpha = 0.55f,
                )
            }

            // 2. Draw horizontal hemp rope segments per row (strictly Day 1 .. Last Day)
            val firstRow = positionedCells.minOf { it.row }
            val lastRow = positionedCells.maxOf { it.row }

            for (r in firstRow..lastRow) {
                val rowCells = cellsByRow[r].orEmpty()
                if (rowCells.isEmpty()) continue
                val minCol = rowCells.minOf { it.col }
                val maxCol = rowCells.maxOf { it.col }
                val y = rowRopeY(r)

                val startX = colCenterX(minCol)
                val endX = colCenterX(maxCol)

                if (minCol == maxCol) {
                    // Single-day row (e.g., Day 1 on Sunday or Day 31 on Monday): draw a short stub
                    drawHempRopeSegment(
                        start = Offset(startX - colWidth * 0.22f, y),
                        end = Offset(endX + colWidth * 0.22f, y),
                        ropeBase = colors.ropeBase,
                        ropeHighlight = colors.ropeHighlight,
                        strokeWidthPx = ropeWidthPx,
                        drawStartTassel = (r == firstRow),
                        drawEndTassel = (r == lastRow),
                    )
                } else {
                    drawHempRopeSegment(
                        start = Offset(startX, y),
                        end = Offset(endX, y),
                        ropeBase = colors.ropeBase,
                        ropeHighlight = colors.ropeHighlight,
                        strokeWidthPx = ropeWidthPx,
                        drawStartTassel = (r == firstRow),
                        drawEndTassel = (r == lastRow),
                    )
                }
            }

            // 3. Draw date numbers & knots / today hollow rings
            val normalDigitStyle: TextStyle = typography.calendarDigit.copy(color = colors.textSecondary)
            val todayDigitStyle: TextStyle = typography.calendarDigit.copy(
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
            )

            for (pos in positionedCells) {
                val cell = pos.cell
                val cx = colCenterX(pos.col)
                val yRope = rowRopeY(pos.row)
                val yDigitCenter = topPadPx + pos.row * pitchPx + digitOffsetY
                val isToday = cell.knot?.isToday == true

                // Date numeral cleanly positioned above the rope
                val measured = textMeasurer.measure(
                    text = cell.dayOfMonth.toString(),
                    style = if (isToday) todayDigitStyle else normalDigitStyle,
                )
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        x = cx - measured.size.width / 2f,
                        y = yDigitCenter - measured.size.height / 2f,
                    ),
                )

                val knot = cell.knot
                if (knot != null && knot.count > 0) {
                    drawChineseKnot(
                        center = Offset(cx, yRope),
                        sizePx = knotSizePx,
                        knotColors = knot.knotColors,
                        count = knot.count,
                        hasPendingSubSelection = knot.hasPendingSubSelection,
                        backgroundColor = backgroundColor,
                        ropeBase = colors.ropeBase,
                        ropeHighlight = colors.ropeHighlight,
                    )
                } else if (isToday) {
                    drawTodayHollowRing(
                        center = Offset(cx, yRope),
                        radiusPx = 4.2.dp.toPx(),
                        ropeBase = colors.ropeBase,
                        ropeHighlight = colors.ropeHighlight,
                        backgroundColor = backgroundColor,
                        pulseProgress = pulseProgress,
                    )
                } else {
                    // Minimal subtle hemp node dot on empty days
                    drawCircle(
                        color = colors.ropeBase,
                        radius = 2.0.dp.toPx(),
                        center = Offset(cx, yRope),
                    )
                }
            }
        }
    }
}

private data class PositionedMonthCell(
    val cell: MonthDayCell,
    val row: Int,
    val col: Int,
)
