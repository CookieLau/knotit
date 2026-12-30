package com.knotit.app.core.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.knotit.app.core.theme.KnotTheme

/**
 * Compact month card for the 3-column Year grid (DESIGN_SYSTEM.md §4.4).
 *
 * - True weekday column offset for Day 1 (leading blank slots left empty).
 * - ONLY displays tiny tabular numerals on Day 1 and the Last Day (28/29/30/31).
 * - Middle days render as clean mineral-dyed beads:
 *   - 0 logs: faint linen dot
 *   - 1 log: 40% alpha bead
 *   - 2 logs: 72% alpha bead
 *   - >=3 logs: 100% solid bead
 */
@Composable
fun YearBeadMonthCard(
    monthTitle: String,
    cells: List<MonthDayCell>,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val colors = KnotTheme.colors
    val typography = KnotTheme.typography
    val textMeasurer = rememberTextMeasurer()

    val shape = RoundedCornerShape(14.dp)
    val firstOffset = remember(cells) {
        cells.firstOrNull()?.dayOfWeekIndex?.coerceIn(0, 6) ?: 0
    }
    val lastDayOfMonth = remember(cells) {
        cells.lastOrNull()?.dayOfMonth ?: 30
    }
    val totalRows = remember(cells, firstOffset) {
        if (cells.isEmpty()) 5
        else ((firstOffset + cells.size - 1) / 7) + 1
    }

    val clickModifier = if (onClick != null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .clip(shape)
            .background(colors.surfaceCard)
            .border(width = 0.5.dp, color = colors.cardHairline, shape = shape)
            .then(clickModifier)
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Text(
            text = monthTitle,
            style = typography.label,
            color = colors.textPrimary,
        )
        Spacer(modifier = Modifier.height(6.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(7f / 6f),
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f || cells.isEmpty()) return@Canvas

            val colW = w / 7f
            val rowH = h / 6f
            val beadRadius = (minOf(colW, rowH) * 0.36f).coerceAtLeast(2.8.dp.toPx())
            val emptyDotRadius = (minOf(colW, rowH) * 0.14f).coerceAtLeast(1.2.dp.toPx())

            for (cell in cells) {
                val linear = firstOffset + (cell.dayOfMonth - 1)
                val row = linear / 7
                val col = cell.dayOfWeekIndex.coerceIn(0, 6)
                if (row >= totalRows) continue

                val cx = (col + 0.5f) * colW
                val cy = (row + 0.5f) * rowH
                val center = Offset(cx, cy)

                val knot = cell.knot
                val count = knot?.count ?: 0
                val isFirstOrLast = cell.dayOfMonth == 1 || cell.dayOfMonth == lastDayOfMonth
                val beadColor = knot?.knotColors?.firstOrNull() ?: accentColor

                val beadAlpha = when {
                    count <= 0 -> 0f
                    count == 1 -> 0.40f
                    count == 2 -> 0.72f
                    else -> 1.00f
                }

                if (count > 0) {
                    drawCircle(
                        color = beadColor.copy(alpha = beadAlpha),
                        radius = beadRadius,
                        center = center,
                    )
                } else if (!isFirstOrLast) {
                    drawCircle(
                        color = colors.ropeBase.copy(alpha = 0.48f),
                        radius = emptyDotRadius,
                        center = center,
                    )
                }

                if (knot?.isToday == true) {
                    drawCircle(
                        color = colors.textPrimary.copy(alpha = 0.65f),
                        radius = beadRadius + 1.2.dp.toPx(),
                        center = center,
                        style = Stroke(width = 0.9.dp.toPx()),
                    )
                }

                // Only Day 1 and Last Day display tiny tabular numerals
                if (isFirstOrLast) {
                    val digitColor = if (count >= 2) {
                        colors.surfaceSheet
                    } else if (count == 1) {
                        colors.textPrimary
                    } else {
                        colors.textMuted
                    }
                    val measured = textMeasurer.measure(
                        text = cell.dayOfMonth.toString(),
                        style = typography.yearAnchorDigit.copy(color = digitColor),
                    )
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(
                            x = cx - measured.size.width / 2f,
                            y = cy - measured.size.height / 2f,
                        ),
                    )
                }
            }
        }
    }
}
