package com.knotit.app.core.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Adds a subtle procedural Xuan-paper fiber micro-noise overlay (2.5% - 3.5% opacity)
 * to eliminate digital plastic feel without requiring external bitmap textures.
 */
fun Modifier.paperTexture(
    opacity: Float = 0.03f,
    isDark: Boolean? = null,
): Modifier = composed {
    val knotColors = KnotTheme.colors
    val effectiveDark = isDark ?: knotColors.isDark
    val grainColor = if (effectiveDark) knotColors.textPrimary else knotColors.textPrimary
    val clampedOpacity = opacity.coerceIn(0.015f, 0.05f)

    drawWithCache {
        val w = size.width
        val h = size.height
        val speckleCount = ((w * h) / 2600f).toInt().coerceIn(80, 520)
        val fiberCount = ((w * h) / 14000f).toInt().coerceIn(18, 90)

        val speckles = ArrayList<Offset>(speckleCount)
        val speckleRadii = FloatArray(speckleCount)
        var seed = 0x5A3C91E7L
        fun nextFloat(): Float {
            seed = (seed * 6364136223846793005L + 1442695040888963407L)
            return ((seed ushr 33).toInt() and 0x7FFFFFFF) / Int.MAX_VALUE.toFloat()
        }

        for (i in 0 until speckleCount) {
            speckles.add(Offset(nextFloat() * w, nextFloat() * h))
            speckleRadii[i] = 0.6f + nextFloat() * 0.9f
        }

        val fiberStarts = ArrayList<Offset>(fiberCount)
        val fiberEnds = ArrayList<Offset>(fiberCount)
        for (i in 0 until fiberCount) {
            val sx = nextFloat() * w
            val sy = nextFloat() * h
            val angle = nextFloat() * (Math.PI * 2.0)
            val len = 6f + nextFloat() * 14f
            fiberStarts.add(Offset(sx, sy))
            fiberEnds.add(
                Offset(
                    x = sx + (cos(angle) * len).toFloat(),
                    y = sy + (sin(angle) * len).toFloat(),
                )
            )
        }

        onDrawWithContent {
            drawContent()
            val dotColor = grainColor.copy(alpha = clampedOpacity)
            val fiberColor = grainColor.copy(alpha = clampedOpacity * 0.78f)
            for (i in speckles.indices) {
                drawCircle(
                    color = dotColor,
                    radius = speckleRadii[i],
                    center = speckles[i],
                )
            }
            for (i in fiberStarts.indices) {
                drawLine(
                    color = fiberColor,
                    start = fiberStarts[i],
                    end = fiberEnds[i],
                    strokeWidth = 0.75f,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

/**
 * Home hero background with warm top tint ([KnotColors.bgHeroTop]), 2-3 low-opacity (6-8%)
 * diagonal relaxed hemp rope & loose knot watermarks with gentle parallax, fading seamlessly
 * into [KnotColors.bgPrimary] across the lower 48.dp transition zone.
 *
 * Designed for Edge-to-Edge: place behind status bar and apply safeDrawing insets to inner content.
 */
@Composable
fun HeroWatermarkBackground(
    modifier: Modifier = Modifier,
    scrollOffsetPx: Float = 0f,
    collapseProgress: Float = 0f,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = KnotTheme.colors
    val clampedProgress = collapseProgress.coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .clipToBounds()
            .background(colors.bgPrimary)
            .paperTexture(opacity = 0.03f, isDark = colors.isDark),
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val fadeHeight = 56.dp.toPx().coerceAtMost(h * 0.45f)
            val fadeStartRatio = ((h - fadeHeight) / h).coerceIn(0.45f, 0.90f)
            val topTintAlpha = (1f - clampedProgress * 0.65f).coerceIn(0.35f, 1f)

            // Base vertical warm gradient from bgHeroTop into bgPrimary
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to colors.bgHeroTop.copy(alpha = topTintAlpha),
                        fadeStartRatio to colors.bgHeroTop.copy(alpha = 0.58f * topTintAlpha),
                        1f to colors.bgPrimary,
                    )
                )
            )

            // Subtle parallax shift & gentle fade for diagonal hemp rope & knot watermarks
            val watermarkVisibility = (1f - clampedProgress * 1.15f).coerceIn(0f, 1f)
            if (watermarkVisibility > 0.01f) {
                val parallaxY = -(scrollOffsetPx * 0.16f).coerceIn(-36.dp.toPx(), 36.dp.toPx())
                val scale = 1f - clampedProgress * 0.08f
                val baseAlpha = (if (colors.isDark) 0.09f else 0.085f) * watermarkVisibility
                val highlightAlpha = (if (colors.isDark) 0.07f else 0.065f) * watermarkVisibility
                val watermarkColor = colors.ropeBase.copy(alpha = baseAlpha)
                val watermarkHighlight = colors.ropeHighlight.copy(alpha = highlightAlpha)

                // Diagonal relaxed rope 1 (upper right sweeping gently down-right)
                drawWatermarkRopeStrand(
                    start = Offset(w * 0.48f, -h * 0.08f + parallaxY),
                    ctrl1 = Offset(w * 0.66f, h * 0.24f + parallaxY),
                    ctrl2 = Offset(w * 0.84f, h * 0.38f + parallaxY),
                    end = Offset(w * 1.08f, h * 0.66f + parallaxY),
                    knotT = 0.48f,
                    knotRadius = 20.dp.toPx() * scale,
                    strokeColor = watermarkColor,
                    highlightColor = watermarkHighlight,
                    strokeWidth = 2.6.dp.toPx(),
                )

                // Diagonal relaxed rope 2 (mid-right gentle arc)
                drawWatermarkRopeStrand(
                    start = Offset(w * 0.70f, -h * 0.04f + parallaxY * 0.7f),
                    ctrl1 = Offset(w * 0.79f, h * 0.18f + parallaxY * 0.7f),
                    ctrl2 = Offset(w * 0.92f, h * 0.32f + parallaxY * 0.7f),
                    end = Offset(w * 1.06f, h * 0.48f + parallaxY * 0.7f),
                    knotT = 0.56f,
                    knotRadius = 13.dp.toPx() * scale,
                    strokeColor = watermarkColor.copy(alpha = watermarkColor.alpha * 0.82f),
                    highlightColor = watermarkHighlight,
                    strokeWidth = 2.0.dp.toPx(),
                )

                // Diagonal relaxed rope 3 (soft left-side counter-balance)
                drawWatermarkRopeStrand(
                    start = Offset(-w * 0.06f, h * 0.18f + parallaxY * 0.5f),
                    ctrl1 = Offset(w * 0.10f, h * 0.40f + parallaxY * 0.5f),
                    ctrl2 = Offset(w * 0.22f, h * 0.56f + parallaxY * 0.5f),
                    end = Offset(w * 0.38f, h * 0.90f + parallaxY * 0.5f),
                    knotT = 0.42f,
                    knotRadius = 15.dp.toPx() * scale,
                    strokeColor = watermarkColor.copy(alpha = watermarkColor.alpha * 0.72f),
                    highlightColor = watermarkHighlight,
                    strokeWidth = 2.0.dp.toPx(),
                )
            }

            // Seamless bottom fade mask into bgPrimary
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to Color.Transparent,
                        fadeStartRatio to Color.Transparent,
                        1f to colors.bgPrimary,
                    )
                )
            )
        }

        content()
    }
}

private fun DrawScope.drawWatermarkRopeStrand(
    start: Offset,
    ctrl1: Offset,
    ctrl2: Offset,
    end: Offset,
    knotT: Float,
    knotRadius: Float,
    strokeColor: Color,
    highlightColor: Color,
    strokeWidth: Float,
) {
    val path = Path().apply {
        moveTo(start.x, start.y)
        cubicTo(ctrl1.x, ctrl1.y, ctrl2.x, ctrl2.y, end.x, end.y)
    }
    drawPath(
        path = path,
        color = strokeColor,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )

    // Evaluate point on cubic Bezier at knotT for a loose decorative knot loop
    val u = 1f - knotT
    val kx = u * u * u * start.x +
        3 * u * u * knotT * ctrl1.x +
        3 * u * knotT * knotT * ctrl2.x +
        knotT * knotT * knotT * end.x
    val ky = u * u * u * start.y +
        3 * u * u * knotT * ctrl1.y +
        3 * u * knotT * knotT * ctrl2.y +
        knotT * knotT * knotT * end.y

    val knotLoop = Path().apply {
        moveTo(kx - knotRadius, ky)
        cubicTo(
            kx - knotRadius * 0.6f, ky - knotRadius * 1.1f,
            kx + knotRadius * 0.6f, ky - knotRadius * 1.1f,
            kx + knotRadius, ky,
        )
        cubicTo(
            kx + knotRadius * 0.6f, ky + knotRadius * 1.1f,
            kx - knotRadius * 0.6f, ky + knotRadius * 1.1f,
            kx - knotRadius, ky,
        )
        close()
    }
    drawPath(
        path = knotLoop,
        color = strokeColor,
        style = Stroke(width = strokeWidth * 1.05f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawCircle(
        color = highlightColor,
        radius = knotRadius * 0.42f,
        center = Offset(kx, ky),
        style = Stroke(width = strokeWidth * 0.75f),
    )
}
