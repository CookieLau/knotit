package com.knotit.app.core.canvas

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.knotit.app.core.theme.KnotTheme

/**
 * 7-column pixel-aligned horizontal hemp rope with spring-animated 3-tier Chinese knots.
 *
 * Column `i` center X is always `(i + 0.5f) * (width / 7f)`, matching any 7-column equal-weight
 * week strip header pixel-for-pixel.
 */
@Composable
fun WeekRopeCanvas(
    slots: List<WeekDaySlot>,
    modifier: Modifier = Modifier,
    showHeader: Boolean = false,
    knotSize: Dp = 22.dp,
    ropeWidth: Dp = 3.5.dp,
    canvasHeight: Dp = 36.dp,
    backgroundColor: Color = KnotTheme.colors.surfaceCard,
    onDayClick: ((localDate: String) -> Unit)? = null,
) {
    val colors = KnotTheme.colors
    val typography = KnotTheme.typography

    val infiniteTransition = rememberInfiniteTransition(label = "week_today_pulse")
    val pulseProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    // Spring scale per column for smooth elastic tightening when a knot appears or upgrades
    val scales = List(7) { index ->
        val count = slots.getOrNull(index)?.knot?.count ?: 0
        val scale by animateFloatAsState(
            targetValue = if (count > 0) 1f else 0f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
            label = "knot_scale_$index",
        )
        scale
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (showHeader && slots.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
            ) {
                for (i in 0 until 7) {
                    val slot = slots.getOrNull(i)
                    val isToday = slot?.knot?.isToday == true
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = slot?.dayOfWeekLabel.orEmpty(),
                            style = typography.calendarWeekday,
                            color = if (isToday) colors.textPrimary else colors.textMuted,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = slot?.dayOfMonth?.toString().orEmpty(),
                            style = typography.calendarDigit.copy(
                                fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            color = if (isToday) colors.textPrimary else colors.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        val tapModifier = if (onDayClick != null) {
            Modifier.pointerInput(slots) {
                detectTapGestures { offset ->
                    val colWidth = size.width / 7f
                    if (colWidth > 0f) {
                        val col = (offset.x / colWidth).toInt().coerceIn(0, 6)
                        slots.getOrNull(col)?.let { slot ->
                            onDayClick(slot.localDate)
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
            if (w <= 0f || h <= 0f) return@Canvas

            val colWidth = w / 7f
            val centerY = h / 2f
            val ropeWidthPx = ropeWidth.toPx()
            val knotSizePx = knotSize.toPx()

            val ropeStart = Offset(colWidth * 0.28f, centerY)
            val ropeEnd = Offset(w - colWidth * 0.28f, centerY)

            // Continuous horizontal hemp rope with frayed start/end tassels
            drawHempRopeSegment(
                start = ropeStart,
                end = ropeEnd,
                ropeBase = colors.ropeBase,
                ropeHighlight = colors.ropeHighlight,
                strokeWidthPx = ropeWidthPx,
                drawStartTassel = true,
                drawEndTassel = true,
            )

            // Draw anchor rings & 3-tier Chinese knots on each of the 7 columns
            for (col in 0 until 7) {
                val centerX = (col + 0.5f) * colWidth
                val nodeCenter = Offset(centerX, centerY)
                val knot = slots.getOrNull(col)?.knot

                if (knot != null && knot.count > 0) {
                    drawChineseKnot(
                        center = nodeCenter,
                        sizePx = knotSizePx,
                        knotColors = knot.knotColors,
                        count = knot.count,
                        hasPendingSubSelection = knot.hasPendingSubSelection,
                        backgroundColor = backgroundColor,
                        ropeBase = colors.ropeBase,
                        ropeHighlight = colors.ropeHighlight,
                        scale = scales[col],
                    )
                } else if (knot?.isToday == true) {
                    drawTodayHollowRing(
                        center = nodeCenter,
                        radiusPx = 4.8.dp.toPx(),
                        ropeBase = colors.ropeBase,
                        ropeHighlight = colors.ropeHighlight,
                        backgroundColor = backgroundColor,
                        pulseProgress = pulseProgress,
                    )
                }
            }
        }
    }
}
