package com.knotit.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontFamily
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.knotit.app.core.canvas.WidgetBitmapRenderer
import com.knotit.app.core.theme.KnotColors

/** 4×2 / 4×3 旬月蜿蜒谱 */
class MonthMeanderWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetId = runCatching { appWidgetIdOf(context, id) }.getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)
        val snap = WidgetPrefs.getEventId(context, widgetId)
            ?.let { runCatching { WidgetData.load(context, it) }.getOrNull() }
        val density = context.resources.displayMetrics.density
        val bitmap = snap?.let {
            WidgetBitmapRenderer.renderMonthMeanderBitmap(
                widthPx = (280 * density).toInt(),
                heightPx = (170 * density).toInt(),
                density = density,
                cells = it.monthCells,
                weekdayLabels = it.weekdayLabels,
                isDark = it.isDark,
            )
        }
        val isDark = snap?.isDark ?: WidgetData.isDark(context)
        provideContent { Content(context, widgetId, snap, bitmap, colorsFor(isDark)) }
    }

    @Composable
    private fun Content(context: Context, widgetId: Int, snap: WidgetSnapshot?, bitmap: android.graphics.Bitmap?, colors: KnotColors) {
        val root = GlanceModifier.fillMaxSize().background(ColorProvider(colors.surfaceCard)).cornerRadius(24.dp)
        if (snap == null) {
            Box(root.clickable(configureAction(context, widgetId)), contentAlignment = Alignment.Center) {
                Text("点按选择事件", style = TextStyle(color = ColorProvider(colors.textSecondary), fontFamily = FontFamily.Serif, fontSize = 14.sp))
            }
            return
        }
        Column(
            modifier = root.padding(horizontal = 12.dp, vertical = 10.dp)
                .clickable(openAppAction(context, "calendar_month", snap.eventId)),
        ) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    snap.name, maxLines = 1, modifier = GlanceModifier.defaultWeight(),
                    style = TextStyle(color = ColorProvider(colors.textPrimary), fontFamily = FontFamily.Serif, fontSize = 15.sp),
                )
                Text(
                    "${snap.monthNumber}月 · ${snap.monthKnotCount} 结",
                    style = TextStyle(color = ColorProvider(colors.textSecondary), fontSize = 12.sp),
                )
            }
            Spacer(GlanceModifier.height(4.dp))
            if (bitmap != null) {
                Image(
                    provider = ImageProvider(bitmap),
                    contentDescription = null,
                    modifier = GlanceModifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            }
        }
    }
}

class MonthMeanderWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MonthMeanderWidget()
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WidgetPrefs.remove(context, it) }
        super.onDeleted(context, appWidgetIds)
    }
}
