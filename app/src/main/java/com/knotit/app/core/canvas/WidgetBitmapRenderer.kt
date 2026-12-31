package com.knotit.app.core.canvas

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.annotation.ColorInt
import androidx.compose.ui.graphics.toArgb
import com.knotit.app.core.theme.DarkKnotColors
import com.knotit.app.core.theme.LightKnotColors
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Pure data model for offscreen Widget bitmap rendering (decoupled from Compose/Room).
 */
data class WidgetDayKnot(
    val localDate: String,
    val dayOfMonth: Int,
    val knotColorInts: List<Int>,
    val count: Int,
    val hasPendingSubSelection: Boolean = false,
    val isToday: Boolean = false,
)

/**
 * Pure data model for a day cell in the offscreen Month Meander Widget bitmap renderer.
 */
data class WidgetMonthCell(
    val localDate: String,
    val dayOfMonth: Int,
    val dayOfWeekIndex: Int,
    val knot: WidgetDayKnot? = null,
)

/**
 * High-DPI anti-aliased offscreen [android.graphics.Canvas] renderer for the 3 Glance Widgets:
 * 1. [renderSuiShiSignRope] — 2×2 岁时签 vertical top-hanging hemp rope & event knot
 * 2. [renderWeekRopeBitmap] — 4×1 / 4×2 七日横绳 7-day horizontal hemp rope & knots
 * 3. [renderMonthMeanderBitmap] — 4×2 / 4×3 旬月蜿蜒谱 compact full-month meandering rope
 */
object WidgetBitmapRenderer {

    private data class WidgetThemePalette(
        @ColorInt val bgSurface: Int,
        @ColorInt val textPrimary: Int,
        @ColorInt val textSecondary: Int,
        @ColorInt val textMuted: Int,
        @ColorInt val ropeBase: Int,
        @ColorInt val ropeHighlight: Int,
    )

    private fun paletteFor(isDark: Boolean): WidgetThemePalette {
        val c = if (isDark) DarkKnotColors else LightKnotColors
        return WidgetThemePalette(
            bgSurface = c.surfaceCard.toArgb(),
            textPrimary = c.textPrimary.toArgb(),
            textSecondary = c.textSecondary.toArgb(),
            textMuted = c.textMuted.toArgb(),
            ropeBase = c.ropeBase.toArgb(),
            ropeHighlight = c.ropeHighlight.toArgb(),
        )
    }

    /**
     * Renders the vertical top-hanging hemp rope + event knot for the 2×2「岁时签」widget.
     */
    fun renderSuiShiSignRope(
        widthPx: Int,
        heightPx: Int,
        density: Float,
        @ColorInt knotColorInt: Int,
        isDark: Boolean,
        count: Int = 1,
        hasPendingSubSelection: Boolean = false,
        knotColorInts: List<Int> = listOf(knotColorInt),
        @ColorInt backgroundColorInt: Int? = null,
    ): Bitmap {
        val safeW = widthPx.coerceAtLeast(1)
        val safeH = heightPx.coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val palette = paletteFor(isDark)
        val bg = backgroundColorInt ?: palette.bgSurface

        val cx = safeW / 2f
        val ropeStroke = (3.0f * density).coerceAtLeast(2.5f)
        val knotSize = (22f * density).coerceAtMost(safeW * 0.78f)
        val knotCenterY = (safeH - knotSize * 0.85f).coerceAtLeast(safeH * 0.56f)
        val ropeBottomY = (knotCenterY + knotSize * 0.52f).coerceAtMost(safeH - 5f * density)

        drawHempRopeSegment(
            canvas = canvas,
            startX = cx,
            startY = 0f,
            endX = cx,
            endY = ropeBottomY,
            ropeBase = palette.ropeBase,
            ropeHighlight = palette.ropeHighlight,
            strokeWidthPx = ropeStroke,
            density = density,
            drawStartTassel = false,
            drawEndTassel = true,
            alpha = 1f,
        )

        if (count > 0) {
            drawChineseKnot(
                canvas = canvas,
                cx = cx,
                cy = knotCenterY,
                sizePx = knotSize,
                knotColors = if (knotColorInts.isEmpty()) listOf(knotColorInt) else knotColorInts,
                count = count,
                hasPendingSubSelection = hasPendingSubSelection,
                backgroundColor = bg,
                ropeBase = palette.ropeBase,
                ropeHighlight = palette.ropeHighlight,
                density = density,
            )
        } else {
            drawTodayHollowRing(
                canvas = canvas,
                cx = cx,
                cy = knotCenterY,
                radiusPx = 4.6f * density,
                ropeBase = palette.ropeBase,
                ropeHighlight = palette.ropeHighlight,
                backgroundColor = bg,
                density = density,
            )
        }

        return bitmap
    }

    /**
     * Renders the crisp 7-day horizontal hemp rope + multi-color 3-tier / pending-dashed knots
     * for the 4×1 / 4×2「七日横绳」widget.
     */
    fun renderWeekRopeBitmap(
        widthPx: Int,
        heightPx: Int,
        density: Float,
        days: List<WidgetDayKnot>,
        isDark: Boolean,
        showHeaders: Boolean = false,
        weekdayLabels: List<String> = emptyList(),
        @ColorInt backgroundColorInt: Int? = null,
    ): Bitmap {
        val safeW = widthPx.coerceAtLeast(1)
        val safeH = heightPx.coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val palette = paletteFor(isDark)
        val bg = backgroundColorInt ?: palette.bgSurface

        val colW = safeW / 7f
        val ropeStroke = (3.0f * density).coerceAtLeast(2.4f)

        val ropeY: Float
        val knotSize: Float
        if (showHeaders) {
            val weekdaySize = (9.5f * density).coerceAtMost(safeH * 0.20f)
            val digitSize = (11.0f * density).coerceAtMost(safeH * 0.23f)
            val weekdayBaseline = (safeH * 0.19f).coerceAtLeast(weekdaySize + 0.5f * density)
            val digitBaseline = (safeH * 0.41f).coerceAtLeast(weekdayBaseline + digitSize * 1.08f)

            val weekdayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                textSize = weekdaySize
                typeface = Typeface.DEFAULT
            }
            val digitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                textSize = digitSize
                fontFeatureSettings = "tnum"
            }

            for (col in 0 until 7) {
                val cx = (col + 0.5f) * colW
                val day = days.getOrNull(col)
                val isToday = day?.isToday == true
                val wkLabel = weekdayLabels.getOrNull(col).orEmpty()

                if (wkLabel.isNotEmpty()) {
                    weekdayPaint.color = if (isToday) palette.textPrimary else palette.textMuted
                    canvas.drawText(wkLabel, cx, weekdayBaseline, weekdayPaint)
                }
                if (day != null) {
                    digitPaint.color = if (isToday) palette.textPrimary else palette.textSecondary
                    digitPaint.typeface = if (isToday) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    canvas.drawText(day.dayOfMonth.toString(), cx, digitBaseline, digitPaint)
                }
            }

            // Guarantee crisp clearance between date numerals and the top lobe of a 3-tier Pan-Chang knot
            // (top extent of 3-tier knot = ~0.543 * knotSize + 1dp).
            val digitClearance = (3.5f * density).coerceAtLeast(safeH * 0.06f)
            val knotTopBound = digitBaseline + digitClearance
            val bottomBound = (safeH - 2.0f * density).coerceAtLeast(knotTopBound + 6f * density)
            val bandH = (bottomBound - knotTopBound).coerceAtLeast(6f * density)
            ropeY = knotTopBound + bandH * 0.54f
            val maxKnotByTop = ((ropeY - knotTopBound - 1.2f * density) / 0.55f).coerceAtLeast(8f * density)
            val maxKnotByBottom = ((bottomBound - ropeY - 1.2f * density) / 0.47f).coerceAtLeast(8f * density)
            knotSize = minOf(20f * density, colW * 0.62f, maxKnotByTop, maxKnotByBottom)
        } else {
            ropeY = safeH * 0.52f
            knotSize = minOf(22f * density, colW * 0.68f, safeH * 0.72f)
        }

        // Main horizontal hemp rope with frayed ends
        drawHempRopeSegment(
            canvas = canvas,
            startX = colW * 0.28f,
            startY = ropeY,
            endX = safeW - colW * 0.28f,
            endY = ropeY,
            ropeBase = palette.ropeBase,
            ropeHighlight = palette.ropeHighlight,
            strokeWidthPx = ropeStroke,
            density = density,
            drawStartTassel = true,
            drawEndTassel = true,
            alpha = 1f,
        )

        for (col in 0 until 7) {
            val cx = (col + 0.5f) * colW
            val day = days.getOrNull(col) ?: continue

            if (day.count > 0) {
                drawChineseKnot(
                    canvas = canvas,
                    cx = cx,
                    cy = ropeY,
                    sizePx = knotSize,
                    knotColors = day.knotColorInts,
                    count = day.count,
                    hasPendingSubSelection = day.hasPendingSubSelection,
                    backgroundColor = bg,
                    ropeBase = palette.ropeBase,
                    ropeHighlight = palette.ropeHighlight,
                    density = density,
                )
            } else if (day.isToday) {
                drawTodayHollowRing(
                    canvas = canvas,
                    cx = cx,
                    cy = ropeY,
                    radiusPx = 4.4f * density,
                    ropeBase = palette.ropeBase,
                    ropeHighlight = palette.ropeHighlight,
                    backgroundColor = bg,
                    density = density,
                )
            }
        }

        return bitmap
    }

    /**
     * Renders the compact full-month column-aligned meandering rope with weekday headers + 1..31
     * date digits for the 4×2 / 4×3「旬月蜿蜒谱」widget.
     */
    fun renderMonthMeanderBitmap(
        widthPx: Int,
        heightPx: Int,
        density: Float,
        cells: List<WidgetMonthCell>,
        weekdayLabels: List<String> = listOf("一", "二", "三", "四", "五", "六", "日"),
        isDark: Boolean,
        @ColorInt backgroundColorInt: Int? = null,
    ): Bitmap {
        val safeW = widthPx.coerceAtLeast(1)
        val safeH = heightPx.coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (cells.isEmpty()) return bitmap

        val palette = paletteFor(isDark)
        val bg = backgroundColorInt ?: palette.bgSurface

        val firstOffset = cells.first().dayOfWeekIndex.coerceIn(0, 6)
        data class PosCell(val cell: WidgetMonthCell, val row: Int, val col: Int)
        val positioned = cells.map { cell ->
            val linear = firstOffset + (cell.dayOfMonth - 1)
            PosCell(cell = cell, row = linear / 7, col = cell.dayOfWeekIndex.coerceIn(0, 6))
        }
        val rowCount = (positioned.maxOf { it.row } + 1).coerceAtLeast(4)
        val cellsByRow = positioned.groupBy { it.row }

        val sideInset = (10f * density).coerceAtMost(safeW * 0.06f)
        val gridW = (safeW - sideInset * 2f).coerceAtLeast(1f)
        val colW = gridW / 7f

        val headerH = (15f * density).coerceAtMost(safeH * 0.11f)
        val bottomPad = 3f * density
        val bodyH = (safeH - headerH - bottomPad).coerceAtLeast(1f)
        val rowPitch = bodyH / rowCount

        val digitSize = (8.8f * density).coerceAtMost(rowPitch * 0.28f)
        val ropeStroke = (2.0f * density).coerceIn(1.5f, 2.8f * density)

        fun colCenterX(col: Int): Float = sideInset + (col + 0.5f) * colW
        fun rowTopY(row: Int): Float = headerH + row * rowPitch
        fun rowDigitBaselineY(row: Int): Float = rowTopY(row) + digitSize + 0.6f * density
        fun rowRopeY(row: Int): Float = rowTopY(row) + rowPitch * 0.65f
        fun rowCorridorY(row: Int): Float = rowTopY(row) + rowPitch * 0.94f

        // Compute knotSize with strict mathematical clearance below date digits AND above corridor
        // (3-tier Pan-Chang knot extends ~0.543 * knotSize + 1dp upward and ~0.461 * knotSize + 1dp downward).
        val digitToRope = rowRopeY(0) - rowDigitBaselineY(0)
        val digitGap = (2.6f * density).coerceAtLeast(rowPitch * 0.085f)
        val maxKnotByDigitGap = ((digitToRope - digitGap - 1.1f * density) / 0.55f).coerceAtLeast(6.5f * density)
        val maxKnotByCorridor = ((rowCorridorY(0) - rowRopeY(0) - 1.1f * density) / 0.48f).coerceAtLeast(6.5f * density)
        val knotSize = minOf(15f * density, colW * 0.50f, maxKnotByDigitGap, maxKnotByCorridor)

        // 1. Weekday header row
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textMuted
            textAlign = Paint.Align.CENTER
            textSize = (9.5f * density).coerceAtMost(headerH * 0.72f)
            typeface = Typeface.DEFAULT
        }
        val headerBaseline = headerH * 0.72f
        for (col in 0 until 7) {
            val label = weekdayLabels.getOrNull(col).orEmpty()
            if (label.isNotEmpty()) {
                canvas.drawText(label, colCenterX(col), headerBaseline, headerPaint)
            }
        }

        // 2. Inter-row Bezier meander corridors at 55% ropeBase alpha
        val corridorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = applyAlpha(palette.ropeBase, 0.55f)
            strokeWidth = ropeStroke * 0.88f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        for (r in 0 until rowCount - 1) {
            val curCells = cellsByRow[r].orEmpty()
            val nxtCells = cellsByRow[r + 1].orEmpty()
            if (curCells.isEmpty() || nxtCells.isEmpty()) continue

            val endCol = curCells.maxOf { it.col }
            val nextStartCol = nxtCells.minOf { it.col }

            val xEnd = colCenterX(endCol)
            val xNextStart = colCenterX(nextStartCol)
            val yCurr = rowRopeY(r)
            val yNext = rowRopeY(r + 1)
            val yCorr = rowCorridorY(r)

            val turnRight = (xEnd + 9f * density).coerceAtMost(safeW - 3f * density)
            val turnLeft = (xNextStart - 9f * density).coerceAtLeast(3f * density)

            val path = Path().apply {
                moveTo(xEnd, yCurr)
                cubicTo(
                    turnRight + 2.5f * density, yCurr,
                    turnRight + 2.5f * density, yCorr,
                    xEnd - colW * 0.22f, yCorr,
                )
                lineTo(xNextStart + colW * 0.22f, yCorr)
                cubicTo(
                    turnLeft - 2.5f * density, yCorr,
                    turnLeft - 2.5f * density, yNext,
                    xNextStart, yNext,
                )
            }
            canvas.drawPath(path, corridorPaint)
        }

        // 3. Horizontal hemp rope segments per row (Day 1 .. Last Day)
        val firstRow = positioned.minOf { it.row }
        val lastRow = positioned.maxOf { it.row }
        for (r in firstRow..lastRow) {
            val rowCells = cellsByRow[r].orEmpty()
            if (rowCells.isEmpty()) continue
            val minCol = rowCells.minOf { it.col }
            val maxCol = rowCells.maxOf { it.col }
            val y = rowRopeY(r)
            val startX = colCenterX(minCol)
            val endX = colCenterX(maxCol)

            if (minCol == maxCol) {
                drawHempRopeSegment(
                    canvas = canvas,
                    startX = startX - colW * 0.20f,
                    startY = y,
                    endX = endX + colW * 0.20f,
                    endY = y,
                    ropeBase = palette.ropeBase,
                    ropeHighlight = palette.ropeHighlight,
                    strokeWidthPx = ropeStroke,
                    density = density,
                    drawStartTassel = (r == firstRow),
                    drawEndTassel = (r == lastRow),
                    alpha = 1f,
                )
            } else {
                drawHempRopeSegment(
                    canvas = canvas,
                    startX = startX,
                    startY = y,
                    endX = endX,
                    endY = y,
                    ropeBase = palette.ropeBase,
                    ropeHighlight = palette.ropeHighlight,
                    strokeWidthPx = ropeStroke,
                    density = density,
                    drawStartTassel = (r == firstRow),
                    drawEndTassel = (r == lastRow),
                    alpha = 1f,
                )
            }
        }

        // 4. Date digits (1..31) & knots / hollow today ring
        val digitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = digitSize
            fontFeatureSettings = "tnum"
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = palette.ropeBase
        }

        for (pos in positioned) {
            val cell = pos.cell
            val cx = colCenterX(pos.col)
            val yRope = rowRopeY(pos.row)
            val isToday = cell.knot?.isToday == true

            digitPaint.color = if (isToday) palette.textPrimary else palette.textSecondary
            digitPaint.typeface = if (isToday) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            canvas.drawText(
                cell.dayOfMonth.toString(),
                cx,
                rowDigitBaselineY(pos.row),
                digitPaint,
            )

            val knot = cell.knot
            if (knot != null && knot.count > 0) {
                drawChineseKnot(
                    canvas = canvas,
                    cx = cx,
                    cy = yRope,
                    sizePx = knotSize,
                    knotColors = knot.knotColorInts,
                    count = knot.count,
                    hasPendingSubSelection = knot.hasPendingSubSelection,
                    backgroundColor = bg,
                    ropeBase = palette.ropeBase,
                    ropeHighlight = palette.ropeHighlight,
                    density = density,
                )
            } else if (isToday) {
                drawTodayHollowRing(
                    canvas = canvas,
                    cx = cx,
                    cy = yRope,
                    radiusPx = (3.4f * density).coerceAtMost(knotSize * 0.28f),
                    ropeBase = palette.ropeBase,
                    ropeHighlight = palette.ropeHighlight,
                    backgroundColor = bg,
                    density = density,
                )
            } else {
                canvas.drawCircle(cx, yRope, (1.6f * density).coerceAtLeast(1.2f), dotPaint)
            }
        }

        return bitmap
    }

    // -------------------------------------------------------------------------
    // Internal Android Canvas primitives (mirroring Compose KnotCanvasPrimitives)
    // -------------------------------------------------------------------------

    private fun drawHempRopeSegment(
        canvas: Canvas,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        @ColorInt ropeBase: Int,
        @ColorInt ropeHighlight: Int,
        strokeWidthPx: Float,
        density: Float,
        drawStartTassel: Boolean,
        drawEndTassel: Boolean,
        alpha: Float,
    ) {
        val dx = endX - startX
        val dy = endY - startY
        val length = hypot(dx, dy)
        if (length < 0.5f) return

        val ux = dx / length
        val uy = dy / length
        val px = -uy
        val py = ux

        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = applyAlpha(ropeBase, alpha)
            strokeWidth = strokeWidthPx
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(startX, startY, endX, endY, basePaint)

        // Twisted fiber ticks
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = applyAlpha(ropeHighlight, 0.72f * alpha)
            strokeWidth = (strokeWidthPx * 0.24f).coerceAtLeast(0.8f)
            strokeCap = Paint.Cap.ROUND
        }
        val tickStep = (strokeWidthPx * 1.65f).coerceAtLeast(4f * density)
        val halfThick = strokeWidthPx * 0.34f
        val slant = strokeWidthPx * 0.42f

        var dist = tickStep * 0.6f
        while (dist < length - tickStep * 0.4f) {
            val cx = startX + ux * dist
            val cy = startY + uy * dist
            canvas.drawLine(
                cx - ux * slant - px * halfThick,
                cy - uy * slant - py * halfThick,
                cx + ux * slant + px * halfThick,
                cy + uy * slant + py * halfThick,
                tickPaint,
            )
            dist += tickStep
        }

        if (drawStartTassel) {
            drawFrayedTassel(
                canvas = canvas,
                anchorX = startX,
                anchorY = startY,
                dirAngleRad = atan2(-uy, -ux),
                ropeBase = ropeBase,
                ropeHighlight = ropeHighlight,
                strokeWidthPx = strokeWidthPx,
                density = density,
                alpha = alpha,
            )
        }
        if (drawEndTassel) {
            drawFrayedTassel(
                canvas = canvas,
                anchorX = endX,
                anchorY = endY,
                dirAngleRad = atan2(uy, ux),
                ropeBase = ropeBase,
                ropeHighlight = ropeHighlight,
                strokeWidthPx = strokeWidthPx,
                density = density,
                alpha = alpha,
            )
        }
    }

    private fun drawFrayedTassel(
        canvas: Canvas,
        anchorX: Float,
        anchorY: Float,
        dirAngleRad: Float,
        @ColorInt ropeBase: Int,
        @ColorInt ropeHighlight: Int,
        strokeWidthPx: Float,
        density: Float,
        alpha: Float,
    ) {
        val tasselLen = (strokeWidthPx * 1.55f).coerceIn(3.2f * density, 6f * density)
        val strandWidth = (strokeWidthPx * 0.34f).coerceAtLeast(0.9f)
        val spreadAngles = floatArrayOf(-0.42f, 0f, 0.42f)
        val lengthScales = floatArrayOf(0.86f, 1.05f, 0.84f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strandWidth
            strokeCap = Paint.Cap.ROUND
        }

        for (i in spreadAngles.indices) {
            val a = dirAngleRad + spreadAngles[i]
            val len = tasselLen * lengthScales[i]
            paint.color = applyAlpha(if (i == 1) ropeHighlight else ropeBase, 0.78f * alpha)
            canvas.drawLine(
                anchorX,
                anchorY,
                anchorX + cos(a) * len,
                anchorY + sin(a) * len,
                paint,
            )
        }
    }

    private fun drawTodayHollowRing(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radiusPx: Float,
        @ColorInt ropeBase: Int,
        @ColorInt ropeHighlight: Int,
        @ColorInt backgroundColor: Int,
        density: Float,
    ) {
        val ringStroke = (radiusPx * 0.34f).coerceAtLeast(1.4f * density)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        fillPaint.color = applyAlpha(ropeBase, 0.22f)
        canvas.drawCircle(cx, cy, radiusPx * 1.42f, fillPaint)

        fillPaint.color = backgroundColor
        canvas.drawCircle(cx, cy, radiusPx * 0.82f, fillPaint)

        strokePaint.color = ropeBase
        strokePaint.strokeWidth = ringStroke
        canvas.drawCircle(cx, cy, radiusPx, strokePaint)

        strokePaint.color = applyAlpha(ropeHighlight, 0.55f)
        strokePaint.strokeWidth = (ringStroke * 0.32f).coerceAtLeast(0.8f)
        canvas.drawCircle(cx, cy, (radiusPx - ringStroke * 0.35f).coerceAtLeast(1f), strokePaint)
    }

    private fun drawChineseKnot(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        sizePx: Float,
        knotColors: List<Int>,
        count: Int,
        hasPendingSubSelection: Boolean,
        @ColorInt backgroundColor: Int,
        @ColorInt ropeBase: Int,
        @ColorInt ropeHighlight: Int,
        density: Float,
    ) {
        if (count <= 0) return
        val outlineW = (1f * density).coerceAtLeast(1f)

        canvas.save()
        canvas.translate(cx, cy)

        when {
            count == 1 && hasPendingSubSelection -> {
                drawPendingSingleKnot(
                    canvas = canvas,
                    sizePx = sizePx,
                    tintColor = knotColors.firstOrNull(),
                    ropeBase = ropeBase,
                    ropeHighlight = ropeHighlight,
                    backgroundColor = backgroundColor,
                    outlineW = outlineW,
                    density = density,
                )
            }

            count == 1 -> {
                val primary = knotColors.firstOrNull() ?: ropeBase
                drawSingleFlatKnot(
                    canvas = canvas,
                    sizePx = sizePx,
                    color = primary,
                    backgroundColor = backgroundColor,
                    outlineW = outlineW,
                )
            }

            count == 2 -> {
                val left = knotColors.firstOrNull() ?: ropeBase
                val right = knotColors.getOrElse(1) { left }
                drawDoubleLoopKnot(
                    canvas = canvas,
                    sizePx = sizePx,
                    leftColor = left,
                    rightColor = right,
                    backgroundColor = backgroundColor,
                    outlineW = outlineW,
                    density = density,
                )
            }

            else -> {
                val top = knotColors.firstOrNull() ?: ropeBase
                val left = knotColors.getOrElse(1) { top }
                val right = knotColors.getOrElse(2) { left }
                drawPanChangTrefoilKnot(
                    canvas = canvas,
                    sizePx = sizePx,
                    topColor = top,
                    leftColor = left,
                    rightColor = right,
                    backgroundColor = backgroundColor,
                    outlineW = outlineW,
                    density = density,
                )
            }
        }

        canvas.restore()
    }

    private fun drawPendingSingleKnot(
        canvas: Canvas,
        sizePx: Float,
        @ColorInt tintColor: Int?,
        @ColorInt ropeBase: Int,
        @ColorInt ropeHighlight: Int,
        @ColorInt backgroundColor: Int,
        outlineW: Float,
        density: Float,
    ) {
        val r = sizePx * 0.40f
        val rx = r * 1.12f
        val ry = r * 0.88f

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        fillPaint.color = backgroundColor
        canvas.drawOval(RectF(-rx - outlineW, -ry - outlineW, rx + outlineW, ry + outlineW), fillPaint)

        fillPaint.color = if (tintColor != null) applyAlpha(tintColor, 0.16f) else applyAlpha(ropeHighlight, 0.45f)
        canvas.drawOval(RectF(-rx, -ry, rx, ry), fillPaint)

        val dashStroke = (sizePx * 0.105f).coerceAtLeast(1.4f * density)
        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = ropeBase
            strokeWidth = dashStroke
            strokeCap = Paint.Cap.ROUND
            pathEffect = DashPathEffect(floatArrayOf(sizePx * 0.16f, sizePx * 0.11f), 0f)
        }
        canvas.drawOval(RectF(-rx, -ry, rx, ry), dashPaint)

        val stitchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = applyAlpha(ropeBase, 0.72f)
            strokeWidth = dashStroke * 0.72f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(-rx * 0.42f, -ry * 0.36f, rx * 0.42f, ry * 0.36f, stitchPaint)
    }

    private fun drawSingleFlatKnot(
        canvas: Canvas,
        sizePx: Float,
        @ColorInt color: Int,
        @ColorInt backgroundColor: Int,
        outlineW: Float,
    ) {
        val r = sizePx * 0.40f
        val rx = r * 1.14f
        val ry = r * 0.88f
        val bandW = sizePx * 0.25f

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        fillPaint.color = backgroundColor
        canvas.drawOval(RectF(-rx - outlineW, -ry - outlineW, rx + outlineW, ry + outlineW), fillPaint)

        fillPaint.color = color
        canvas.drawOval(RectF(-rx, -ry, rx, ry), fillPaint)

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        linePaint.color = backgroundColor
        linePaint.strokeWidth = bandW + outlineW * 2f
        canvas.drawLine(-rx * 0.54f, -ry * 0.62f, rx * 0.54f, ry * 0.62f, linePaint)

        linePaint.color = color
        linePaint.strokeWidth = bandW
        canvas.drawLine(-rx * 0.54f, -ry * 0.62f, rx * 0.54f, ry * 0.62f, linePaint)
    }

    private fun drawDoubleLoopKnot(
        canvas: Canvas,
        sizePx: Float,
        @ColorInt leftColor: Int,
        @ColorInt rightColor: Int,
        @ColorInt backgroundColor: Int,
        outlineW: Float,
        density: Float,
    ) {
        val loopR = sizePx * 0.29f
        val offsetX = sizePx * 0.21f
        val cordW = (sizePx * 0.19f).coerceAtLeast(2.0f * density)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = backgroundColor
        }
        canvas.drawCircle(-offsetX, 0f, loopR + cordW * 0.5f + outlineW, fillPaint)
        canvas.drawCircle(offsetX, 0f, loopR + cordW * 0.5f + outlineW, fillPaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        strokePaint.color = leftColor
        strokePaint.strokeWidth = cordW
        canvas.drawCircle(-offsetX, 0f, loopR, strokePaint)

        strokePaint.color = backgroundColor
        strokePaint.strokeWidth = cordW + outlineW * 2f
        canvas.drawCircle(offsetX, 0f, loopR, strokePaint)

        strokePaint.color = rightColor
        strokePaint.strokeWidth = cordW
        canvas.drawCircle(offsetX, 0f, loopR, strokePaint)

        val leftRect = RectF(-offsetX - loopR, -loopR, -offsetX + loopR, loopR)
        strokePaint.color = backgroundColor
        strokePaint.strokeWidth = cordW + outlineW * 2f
        canvas.drawArc(leftRect, -65f, 70f, false, strokePaint)

        strokePaint.color = leftColor
        strokePaint.strokeWidth = cordW
        canvas.drawArc(leftRect, -65f, 70f, false, strokePaint)
    }

    private fun drawPanChangTrefoilKnot(
        canvas: Canvas,
        sizePx: Float,
        @ColorInt topColor: Int,
        @ColorInt leftColor: Int,
        @ColorInt rightColor: Int,
        @ColorInt backgroundColor: Int,
        outlineW: Float,
        density: Float,
    ) {
        val lobeR = sizePx * 0.23f
        val dist = sizePx * 0.24f
        val cordW = (sizePx * 0.165f).coerceAtLeast(1.8f * density)

        val topX = 0f
        val topY = -dist * 0.96f
        val leftX = -dist * 0.92f
        val leftY = dist * 0.62f
        val rightX = dist * 0.92f
        val rightY = dist * 0.62f

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = backgroundColor
        }
        val cushionR = lobeR + cordW * 0.5f + outlineW
        canvas.drawCircle(topX, topY, cushionR, fillPaint)
        canvas.drawCircle(leftX, leftY, cushionR, fillPaint)
        canvas.drawCircle(rightX, rightY, cushionR, fillPaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        strokePaint.color = leftColor
        strokePaint.strokeWidth = cordW
        canvas.drawCircle(leftX, leftY, lobeR, strokePaint)

        strokePaint.color = backgroundColor
        strokePaint.strokeWidth = cordW + outlineW * 2f
        canvas.drawCircle(rightX, rightY, lobeR, strokePaint)
        strokePaint.color = rightColor
        strokePaint.strokeWidth = cordW
        canvas.drawCircle(rightX, rightY, lobeR, strokePaint)

        strokePaint.color = backgroundColor
        strokePaint.strokeWidth = cordW + outlineW * 2f
        canvas.drawCircle(topX, topY, lobeR, strokePaint)
        strokePaint.color = topColor
        strokePaint.strokeWidth = cordW
        canvas.drawCircle(topX, topY, lobeR, strokePaint)

        // Central woven diamond clasp
        val coreSize = sizePx * 0.22f
        canvas.save()
        canvas.rotate(45f)
        fillPaint.color = backgroundColor
        canvas.drawRoundRect(
            RectF(
                -coreSize / 2f - outlineW,
                -coreSize / 2f - outlineW,
                coreSize / 2f + outlineW,
                coreSize / 2f + outlineW,
            ),
            coreSize * 0.28f,
            coreSize * 0.28f,
            fillPaint,
        )
        fillPaint.color = topColor
        canvas.drawRoundRect(
            RectF(-coreSize / 2f, -coreSize / 2f, coreSize / 2f, coreSize / 2f),
            coreSize * 0.24f,
            coreSize * 0.24f,
            fillPaint,
        )
        canvas.restore()
    }

    @ColorInt
    private fun applyAlpha(@ColorInt color: Int, factor: Float): Int {
        val baseAlpha = android.graphics.Color.alpha(color)
        val newAlpha = (baseAlpha * factor).toInt().coerceIn(0, 255)
        return (color and 0x00FFFFFF) or (newAlpha shl 24)
    }
}
