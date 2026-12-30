package com.knotit.app.core.canvas

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Draws a hemp rope segment with rounded base stroke, diagonal twisted double-strand fiber ticks
 * in [ropeHighlight], and optional tiny frayed tassel ends.
 */
fun DrawScope.drawHempRopeSegment(
    start: Offset,
    end: Offset,
    ropeBase: Color,
    ropeHighlight: Color,
    strokeWidthPx: Float,
    drawStartTassel: Boolean = false,
    drawEndTassel: Boolean = false,
    alpha: Float = 1f,
) {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val length = hypot(dx, dy)
    if (length < 0.5f) return

    val ux = dx / length
    val uy = dy / length
    // Perpendicular unit vector
    val px = -uy
    val py = ux

    // Base hemp cord
    drawLine(
        color = ropeBase.copy(alpha = ropeBase.alpha * alpha),
        start = start,
        end = end,
        strokeWidth = strokeWidthPx,
        cap = StrokeCap.Round,
    )

    // Subtle twisted fiber diagonal ticks in ropeHighlight
    val tickStep = (strokeWidthPx * 1.65f).coerceAtLeast(4.dp.toPx())
    val halfThick = strokeWidthPx * 0.34f
    val slant = strokeWidthPx * 0.42f
    val tickWidth = (strokeWidthPx * 0.24f).coerceAtLeast(0.8f)
    val highlightColor = ropeHighlight.copy(alpha = (0.72f * alpha).coerceIn(0f, 1f))

    var dist = tickStep * 0.6f
    while (dist < length - tickStep * 0.4f) {
        val cx = start.x + ux * dist
        val cy = start.y + uy * dist
        val tStart = Offset(
            x = cx - ux * slant - px * halfThick,
            y = cy - uy * slant - py * halfThick,
        )
        val tEnd = Offset(
            x = cx + ux * slant + px * halfThick,
            y = cy + uy * slant + py * halfThick,
        )
        drawLine(
            color = highlightColor,
            start = tStart,
            end = tEnd,
            strokeWidth = tickWidth,
            cap = StrokeCap.Round,
        )
        dist += tickStep
    }

    if (drawStartTassel) {
        drawFrayedTassel(
            anchor = start,
            dirAngleRad = atan2(-uy, -ux),
            ropeBase = ropeBase,
            ropeHighlight = ropeHighlight,
            strokeWidthPx = strokeWidthPx,
            alpha = alpha,
        )
    }
    if (drawEndTassel) {
        drawFrayedTassel(
            anchor = end,
            dirAngleRad = atan2(uy, ux),
            ropeBase = ropeBase,
            ropeHighlight = ropeHighlight,
            strokeWidthPx = strokeWidthPx,
            alpha = alpha,
        )
    }
}

/**
 * Draws a curved hemp rope path (e.g., inter-row meander corridors in Month view).
 */
fun DrawScope.drawHempRopePath(
    path: Path,
    ropeBase: Color,
    ropeHighlight: Color,
    strokeWidthPx: Float,
    alpha: Float = 1f,
) {
    drawPath(
        path = path,
        color = ropeBase.copy(alpha = ropeBase.alpha * alpha),
        style = Stroke(
            width = strokeWidthPx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        ),
    )
    drawPath(
        path = path,
        color = ropeHighlight.copy(alpha = 0.48f * alpha),
        style = Stroke(
            width = (strokeWidthPx * 0.28f).coerceAtLeast(0.8f),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
            pathEffect = PathEffect.dashPathEffect(
                floatArrayOf(strokeWidthPx * 0.8f, strokeWidthPx * 1.4f),
                0f,
            ),
        ),
    )
}

internal fun DrawScope.drawFrayedTassel(
    anchor: Offset,
    dirAngleRad: Float,
    ropeBase: Color,
    ropeHighlight: Color,
    strokeWidthPx: Float,
    alpha: Float = 1f,
) {
    val tasselLen = (strokeWidthPx * 1.55f).coerceIn(3.5.dp.toPx(), 6.5.dp.toPx())
    val strandWidth = (strokeWidthPx * 0.34f).coerceAtLeast(0.9f)
    val spreadAngles = floatArrayOf(-0.42f, 0f, 0.42f)
    val lengthScales = floatArrayOf(0.86f, 1.05f, 0.84f)

    for (i in spreadAngles.indices) {
        val a = dirAngleRad + spreadAngles[i]
        val len = tasselLen * lengthScales[i]
        val end = Offset(
            x = anchor.x + cos(a) * len,
            y = anchor.y + sin(a) * len,
        )
        drawLine(
            color = (if (i == 1) ropeHighlight else ropeBase).copy(alpha = 0.78f * alpha),
            start = anchor,
            end = end,
            strokeWidth = strandWidth,
            cap = StrokeCap.Round,
        )
    }
}

/**
 * Draws an animated breathing hollow hemp ring on today's anchor when count == 0.
 *
 * @param pulseProgress 0f..1f oscillating animation progress.
 */
fun DrawScope.drawTodayHollowRing(
    center: Offset,
    radiusPx: Float,
    ropeBase: Color,
    ropeHighlight: Color,
    backgroundColor: Color,
    pulseProgress: Float,
) {
    val breathScale = 0.94f + 0.12f * pulseProgress
    val outerAlpha = 0.16f + 0.18f * pulseProgress
    val ringStroke = (radiusPx * 0.34f).coerceAtLeast(1.6.dp.toPx())

    // Soft outer breathing aura
    drawCircle(
        color = ropeBase.copy(alpha = outerAlpha),
        radius = radiusPx * 1.45f * breathScale,
        center = center,
    )
    // Clear interior so the ring feels hollow over the hemp rope
    drawCircle(
        color = backgroundColor,
        radius = radiusPx * 0.82f,
        center = center,
    )
    // Main hollow hemp ring
    drawCircle(
        color = ropeBase.copy(alpha = 0.82f + 0.18f * pulseProgress),
        radius = radiusPx,
        center = center,
        style = Stroke(width = ringStroke),
    )
    // Subtle inner highlight glint
    drawCircle(
        color = ropeHighlight.copy(alpha = 0.55f),
        radius = (radiusPx - ringStroke * 0.35f).coerceAtLeast(1f),
        center = center,
        style = Stroke(width = (ringStroke * 0.32f).coerceAtLeast(0.8f)),
    )
}

/**
 * Draws the 3-tier Oriental Chinese knot (or pending dashed raw-hemp knot) at [center].
 *
 * - `count == 1 && hasPendingSubSelection`: raw-hemp dashed single flat knot
 * - `count == 1`: plump single flat knot (单平结)
 * - `count == 2`: symmetrical interlocking double-loop knot (双联结 / 双钱结) with dual-color support
 * - `count >= 3`: symmetrical 3-lobe Pan-Chang trefoil knot (盘长繁结) with up to 3 distinct colors
 */
fun DrawScope.drawChineseKnot(
    center: Offset,
    sizePx: Float,
    knotColors: List<Color>,
    count: Int,
    hasPendingSubSelection: Boolean,
    backgroundColor: Color,
    ropeBase: Color,
    ropeHighlight: Color,
    scale: Float = 1f,
) {
    if (count <= 0 || scale <= 0.01f) return

    val effectiveSize = sizePx * scale
    val outlineWidth = 1.dp.toPx()

    withTransform({
        translate(left = center.x, top = center.y)
    }) {
        when {
            count == 1 && hasPendingSubSelection -> {
                drawPendingSingleKnot(
                    sizePx = effectiveSize,
                    tintColor = knotColors.firstOrNull(),
                    ropeBase = ropeBase,
                    ropeHighlight = ropeHighlight,
                    backgroundColor = backgroundColor,
                    outlineWidth = outlineWidth,
                )
            }

            count == 1 -> {
                val primary = knotColors.firstOrNull() ?: ropeBase
                drawSingleFlatKnot(
                    sizePx = effectiveSize,
                    color = primary,
                    backgroundColor = backgroundColor,
                    outlineWidth = outlineWidth,
                )
            }

            count == 2 -> {
                val leftColor = knotColors.firstOrNull() ?: ropeBase
                val rightColor = knotColors.getOrElse(1) { leftColor }
                drawDoubleLoopKnot(
                    sizePx = effectiveSize,
                    leftColor = leftColor,
                    rightColor = rightColor,
                    backgroundColor = backgroundColor,
                    outlineWidth = outlineWidth,
                )
            }

            else -> {
                val topColor = knotColors.firstOrNull() ?: ropeBase
                val leftColor = knotColors.getOrElse(1) { topColor }
                val rightColor = knotColors.getOrElse(2) { leftColor }
                drawPanChangTrefoilKnot(
                    sizePx = effectiveSize,
                    topColor = topColor,
                    leftColor = leftColor,
                    rightColor = rightColor,
                    backgroundColor = backgroundColor,
                    outlineWidth = outlineWidth,
                )
            }
        }
    }
}

/**
 * Pending sub-event knot: raw-hemp dashed single flat knot indicating "tied, awaiting category dye".
 */
private fun DrawScope.drawPendingSingleKnot(
    sizePx: Float,
    tintColor: Color?,
    ropeBase: Color,
    ropeHighlight: Color,
    backgroundColor: Color,
    outlineWidth: Float,
) {
    val r = sizePx * 0.40f
    val rx = r * 1.12f
    val ry = r * 0.88f

    // Clear rope behind knot with soft background cushion
    drawOval(
        color = backgroundColor,
        topLeft = Offset(-rx - outlineWidth, -ry - outlineWidth),
        size = Size((rx + outlineWidth) * 2f, (ry + outlineWidth) * 2f),
    )

    // Soft undyed hemp / light parent tint fill
    val fillTint = tintColor?.copy(alpha = 0.16f) ?: ropeHighlight.copy(alpha = 0.45f)
    drawOval(
        color = fillTint,
        topLeft = Offset(-rx, -ry),
        size = Size(rx * 2f, ry * 2f),
    )

    // Dashed raw-hemp perimeter
    val dashStroke = (sizePx * 0.105f).coerceAtLeast(1.6.dp.toPx())
    val dashEffect = PathEffect.dashPathEffect(
        floatArrayOf(sizePx * 0.16f, sizePx * 0.11f),
        0f,
    )
    drawOval(
        color = ropeBase,
        topLeft = Offset(-rx, -ry),
        size = Size(rx * 2f, ry * 2f),
        style = Stroke(width = dashStroke, cap = StrokeCap.Round, pathEffect = dashEffect),
    )

    // Subtle inner diagonal cord stitch
    drawLine(
        color = ropeBase.copy(alpha = 0.72f),
        start = Offset(-rx * 0.42f, -ry * 0.36f),
        end = Offset(rx * 0.42f, ry * 0.36f),
        strokeWidth = dashStroke * 0.72f,
        cap = StrokeCap.Round,
    )
}

/**
 * Tier 1 (count == 1): Plump single flat knot (单平结) with 1.dp background weave separation.
 */
private fun DrawScope.drawSingleFlatKnot(
    sizePx: Float,
    color: Color,
    backgroundColor: Color,
    outlineWidth: Float,
) {
    val r = sizePx * 0.40f
    val rx = r * 1.14f
    val ry = r * 0.88f
    val bandWidth = sizePx * 0.25f

    // Background cutout silhouette so the rope enters cleanly under the knot
    drawOval(
        color = backgroundColor,
        topLeft = Offset(-rx - outlineWidth, -ry - outlineWidth),
        size = Size((rx + outlineWidth) * 2f, (ry + outlineWidth) * 2f),
    )

    // Main plump flat knot body
    drawOval(
        color = color,
        topLeft = Offset(-rx, -ry),
        size = Size(rx * 2f, ry * 2f),
        style = Fill,
    )

    // Over-under woven cross strand (diagonal slash separated by 1.dp background outline)
    val p1 = Offset(-rx * 0.54f, -ry * 0.62f)
    val p2 = Offset(rx * 0.54f, ry * 0.62f)
    drawLine(
        color = backgroundColor,
        start = p1,
        end = p2,
        strokeWidth = bandWidth + outlineWidth * 2f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = color,
        start = p1,
        end = p2,
        strokeWidth = bandWidth,
        cap = StrokeCap.Round,
    )

    // Subtle silk sheen highlight
    drawCircle(
        color = Color.White.copy(alpha = 0.14f),
        radius = r * 0.22f,
        center = Offset(-rx * 0.26f, -ry * 0.28f),
    )
}

/**
 * Tier 2 (count == 2): Symmetrical double-loop knot (双联结 / 双钱结).
 * Supports dual colors on roll-up ropes (leftColor + rightColor).
 */
private fun DrawScope.drawDoubleLoopKnot(
    sizePx: Float,
    leftColor: Color,
    rightColor: Color,
    backgroundColor: Color,
    outlineWidth: Float,
) {
    val loopRadius = sizePx * 0.29f
    val offsetX = sizePx * 0.21f
    val cordWidth = (sizePx * 0.19f).coerceAtLeast(2.4.dp.toPx())

    val leftCenter = Offset(-offsetX, 0f)
    val rightCenter = Offset(offsetX, 0f)

    // Background silhouette clear
    drawCircle(
        color = backgroundColor,
        radius = loopRadius + cordWidth * 0.5f + outlineWidth,
        center = leftCenter,
    )
    drawCircle(
        color = backgroundColor,
        radius = loopRadius + cordWidth * 0.5f + outlineWidth,
        center = rightCenter,
    )

    // Left loop base
    drawCircle(
        color = leftColor,
        radius = loopRadius,
        center = leftCenter,
        style = Stroke(width = cordWidth),
    )

    // Right loop over-under weave outline then stroke
    drawCircle(
        color = backgroundColor,
        radius = loopRadius,
        center = rightCenter,
        style = Stroke(width = cordWidth + outlineWidth * 2f),
    )
    drawCircle(
        color = rightColor,
        radius = loopRadius,
        center = rightCenter,
        style = Stroke(width = cordWidth),
    )

    // Re-draw top arc of left loop OVER right loop for genuine interlocking over/under weave
    val leftArcRect = Rect(
        left = leftCenter.x - loopRadius,
        top = leftCenter.y - loopRadius,
        right = leftCenter.x + loopRadius,
        bottom = leftCenter.y + loopRadius,
    )
    drawArc(
        color = backgroundColor,
        startAngle = -65f,
        sweepAngle = 70f,
        useCenter = false,
        topLeft = leftArcRect.topLeft,
        size = leftArcRect.size,
        style = Stroke(width = cordWidth + outlineWidth * 2f, cap = StrokeCap.Round),
    )
    drawArc(
        color = leftColor,
        startAngle = -65f,
        sweepAngle = 70f,
        useCenter = false,
        topLeft = leftArcRect.topLeft,
        size = leftArcRect.size,
        style = Stroke(width = cordWidth, cap = StrokeCap.Round),
    )
}

/**
 * Tier 3 (count >= 3): Symmetrical 3-lobe Pan-Chang trefoil knot (盘长繁结 / 三叶团锦结).
 * Supports up to 3 distinct colors mapped to top, bottom-left, and bottom-right lobes.
 */
private fun DrawScope.drawPanChangTrefoilKnot(
    sizePx: Float,
    topColor: Color,
    leftColor: Color,
    rightColor: Color,
    backgroundColor: Color,
    outlineWidth: Float,
) {
    val lobeR = sizePx * 0.23f
    val dist = sizePx * 0.24f
    val cordWidth = (sizePx * 0.165f).coerceAtLeast(2.2.dp.toPx())

    val topCenter = Offset(0f, -dist * 0.96f)
    val leftCenter = Offset(-dist * 0.92f, dist * 0.62f)
    val rightCenter = Offset(dist * 0.92f, dist * 0.62f)

    // Background cutout cushion behind all 3 lobes
    val cushionR = lobeR + cordWidth * 0.5f + outlineWidth
    drawCircle(color = backgroundColor, radius = cushionR, center = topCenter)
    drawCircle(color = backgroundColor, radius = cushionR, center = leftCenter)
    drawCircle(color = backgroundColor, radius = cushionR, center = rightCenter)

    // Draw the 3 symmetrical loops with over/under outlines
    drawCircle(
        color = leftColor,
        radius = lobeR,
        center = leftCenter,
        style = Stroke(width = cordWidth),
    )

    drawCircle(
        color = backgroundColor,
        radius = lobeR,
        center = rightCenter,
        style = Stroke(width = cordWidth + outlineWidth * 2f),
    )
    drawCircle(
        color = rightColor,
        radius = lobeR,
        center = rightCenter,
        style = Stroke(width = cordWidth),
    )

    drawCircle(
        color = backgroundColor,
        radius = lobeR,
        center = topCenter,
        style = Stroke(width = cordWidth + outlineWidth * 2f),
    )
    drawCircle(
        color = topColor,
        radius = lobeR,
        center = topCenter,
        style = Stroke(width = cordWidth),
    )

    // Central woven diamond clasp (盘长中心结心) binding all 3 lobes
    val coreSize = sizePx * 0.22f
    withTransform({
        rotate(degrees = 45f)
    }) {
        drawRoundRect(
            color = backgroundColor,
            topLeft = Offset(-coreSize / 2f - outlineWidth, -coreSize / 2f - outlineWidth),
            size = Size(coreSize + outlineWidth * 2f, coreSize + outlineWidth * 2f),
            cornerRadius = CornerRadius(coreSize * 0.28f),
        )
        drawRoundRect(
            color = topColor,
            topLeft = Offset(-coreSize / 2f, -coreSize / 2f),
            size = Size(coreSize, coreSize),
            cornerRadius = CornerRadius(coreSize * 0.24f),
        )
    }
}
