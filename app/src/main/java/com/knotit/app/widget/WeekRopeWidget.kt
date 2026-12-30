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
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.knotit.app.core.canvas.WidgetBitmapRenderer
import com.knotit.app.core.theme.KnotColors

/** 4×1 / 4×2 七日横绳 */
class WeekRopeWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetId = runCatching { appWidgetIdOf(context, id) }.getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)
        val snap = WidgetPrefs.getEventId(context, widgetId)
            ?.let { runCatching { WidgetData.load(context, it) }.getOrNull() }
        val density = context.resources.displayMetrics.density
        val bitmap = snap?.let {
            WidgetBitmapRenderer.renderWeekRopeBitmap(
                widthPx = (280 * density).toInt(),
                heightPx = (48 * density).toInt(),
                density = density,
                days = it.weekDays,
                isDark = it.isDark,
                showHeaders = true,
                weekdayLabels = it.weekdayLabels,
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
            modifier = root.padding(horizontal = 14.dp, vertical = 8.dp)
                .clickable(openAppAction(context, "calendar_week", snap.eventId)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        snap.name, maxLines = 1,
                        style = TextStyle(color = ColorProvider(colors.textPrimary), fontFamily = FontFamily.Serif, fontSize = 15.sp),
                    )
                    Text(
                        snap.statusText, maxLines = 1,
                        style = TextStyle(color = ColorProvider(colors.textSecondary), fontSize = 11.sp),
                    )
                }
                if (snap.canTie) StampButton(snap.eventId, colors, 34)
            }
            Spacer(GlanceModifier.height(4.dp))
            if (bitmap != null) {
                Image(
                    provider = ImageProvider(bitmap),
                    contentDescription = null,
                    modifier = GlanceModifier.fillMaxWidth().height(48.dp),
                    contentScale = ContentScale.Fit,
                )
            }
        }
    }
}

class WeekRopeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeekRopeWidget()
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WidgetPrefs.remove(context, it) }
        super.onDeleted(context, appWidgetIds)
    }
}
