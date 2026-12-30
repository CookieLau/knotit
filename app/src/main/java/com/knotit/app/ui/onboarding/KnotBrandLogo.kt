package com.knotit.app.ui.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.knotit.app.core.theme.KnotTheme

/**
 * Reusable Oriental minimalist Knot It (结绳记) brand emblem.
 * Mirrors the adaptive launcher icon's symmetrical Chinese knot / braided loop geometry
 * in Ochre (#B5654D) & Hemp (#CEC4B4) on Xuan paper (#F7F4EC / dark candlelight).
 */
@Composable
fun KnotBrandLogo(
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
) {
    val colors = KnotTheme.colors
    val tileShape = RoundedCornerShape(size * 0.28f)
    val tileBg = if (colors.isDark) colors.surfaceCard else Color(0xFFF7F4EC)
    val haloBg = if (colors.isDark) colors.bgHeroTop else Color(0xFFEFE9DA)
    val ropeColor = colors.ropeBase
    val ropeHighlight = colors.ropeHighlight
    val knotColor = colors.sealRed

    Box(
        modifier = modifier
            .size(size)
            .clip(tileShape)
            .background(tileBg)
            .border(width = 0.8.dp, color = colors.ropeBase.copy(alpha = 0.35f), shape = tileShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val s = this.size.minDimension
            if (s <= 0f) return@Canvas
            val u = s / 108f // 1:1 coordinate mapping with ic_launcher_foreground (108x108)

            // Subtle warm paper halo & hairline seal ring
            drawCircle(
                color = haloBg.copy(alpha = 0.65f),
                radius = 36f * u,
                center = Offset(54f * u, 54f * u),
            )
            drawCircle(
                color = ropeColor.copy(alpha = 0.45f),
                radius = 31f * u,
                center = Offset(54f * u, 54f * u),
                style = Stroke(width = 1.2f * u),
            )

            // Horizontal hemp rope passing through the knot
            drawLine(
                color = ropeColor,
                start = Offset(22f * u, 54f * u),
                end = Offset(86f * u, 54f * u),
                strokeWidth = 4.6f * u,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = ropeHighlight,
                start = Offset(23f * u, 52.8f * u),
                end = Offset(85f * u, 52.8f * u),
                strokeWidth = 1.4f * u,
                cap = StrokeCap.Round,
            )

            // Subtle bottom tassel cords
            val leftTassel = Path().apply {
                moveTo(50.5f * u, 69f * u)
                cubicTo(49.5f * u, 74.5f * u, 48.2f * u, 78.5f * u, 47f * u, 81.5f * u)
            }
            val rightTassel = Path().apply {
                moveTo(57.5f * u, 69f * u)
                cubicTo(58.5f * u, 74.5f * u, 59.8f * u, 78.5f * u, 61f * u, 81.5f * u)
            }
            drawPath(
                path = leftTassel,
                color = ropeColor,
                style = Stroke(width = 3.2f * u, cap = StrokeCap.Round),
            )
            drawPath(
                path = rightTassel,
                color = ropeColor,
                style = Stroke(width = 3.2f * u, cap = StrokeCap.Round),
            )

            // Top suspension loop
            val topLoop = Path().apply {
                moveTo(50f * u, 35f * u)
                cubicTo(50f * u, 27.5f * u, 58f * u, 27.5f * u, 58f * u, 35f * u)
            }
            drawPath(
                path = topLoop,
                color = ropeColor,
                style = Stroke(width = 3.2f * u, cap = StrokeCap.Round),
            )

            // Symmetrical four-petal braided Chinese knot loop
            val knotPath = Path().apply {
                moveTo(54f * u, 34f * u)
                cubicTo(61f * u, 34f * u, 65f * u, 38f * u, 65f * u, 43f * u)
                cubicTo(70f * u, 43f * u, 74f * u, 47f * u, 74f * u, 54f * u)
                cubicTo(74f * u, 61f * u, 70f * u, 65f * u, 65f * u, 65f * u)
                cubicTo(65f * u, 70f * u, 61f * u, 74f * u, 54f * u, 74f * u)
                cubicTo(47f * u, 74f * u, 43f * u, 70f * u, 43f * u, 65f * u)
                cubicTo(38f * u, 65f * u, 34f * u, 61f * u, 34f * u, 54f * u)
                cubicTo(34f * u, 47f * u, 38f * u, 43f * u, 43f * u, 43f * u)
                cubicTo(43f * u, 38f * u, 47f * u, 34f * u, 54f * u, 34f * u)
                close()
            }
            // Clearance halo for woven over/under depth
            drawPath(
                path = knotPath,
                color = tileBg,
                style = Stroke(width = 8.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawPath(
                path = knotPath,
                color = knotColor,
                style = Stroke(width = 4.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )

            // Inner diamond weave (diagonal over-under cross)
            drawLine(
                color = knotColor,
                start = Offset(43.5f * u, 43.5f * u),
                end = Offset(64.5f * u, 64.5f * u),
                strokeWidth = 4.4f * u,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = tileBg,
                start = Offset(47f * u, 61f * u),
                end = Offset(61f * u, 47f * u),
                strokeWidth = 7.4f * u,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = knotColor,
                start = Offset(43.5f * u, 64.5f * u),
                end = Offset(64.5f * u, 43.5f * u),
                strokeWidth = 4.4f * u,
                cap = StrokeCap.Round,
            )

            // Central mineral bead
            drawCircle(
                color = tileBg,
                radius = 2.8f * u,
                center = Offset(54f * u, 54f * u),
            )
            drawCircle(
                color = knotColor,
                radius = 1.6f * u,
                center = Offset(54f * u, 54f * u),
            )
        }
    }
}
