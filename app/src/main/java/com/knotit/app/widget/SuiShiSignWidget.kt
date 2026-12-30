package com.knotit.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.action.clickable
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
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.knotit.app.core.canvas.WidgetBitmapRenderer
import com.knotit.app.core.theme.KnotColors

/** 2×2 岁时签 */
class SuiShiSignWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetId = runCatching { appWidgetIdOf(context, id) }.getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)
        val eventId = WidgetPrefs.getEventId(context, widgetId)
        val snap = eventId?.let { runCatching { WidgetData.load(context, it) }.getOrNull() }
        val density = context.resources.displayMetrics.density
        val bitmap = snap?.let {
            WidgetBitmapRenderer.renderSuiShiSignRope(
                widthPx = (60 * density).toInt(),
                heightPx = (36 * density).toInt(),
                density = density,
                knotColorInt = it.knotColorInt,
                isDark = it.isDark,
                count = it.todayCount.coerceAtLeast(1),
                hasPendingSubSelection = it.todayPending,
                knotColorInts = it.todayColorInts.ifEmpty { listOf(it.knotColorInt) },
                backgroundColorInt = null,
            )
        }
        val isDark = snap?.isDark ?: WidgetData.isDark(context)
        provideContent { Content(context, widgetId, snap, bitmap, colorsFor(isDark)) }
    }

    @androidx.compose.runtime.Composable
    private fun Content(
        context: Context,
        widgetId: Int,
        snap: WidgetSnapshot?,
        bitmap: android.graphics.Bitmap?,
        colors: KnotColors,
    ) {
        val root = GlanceModifier.fillMaxSize().background(ColorProvider(colors.surfaceCard)).cornerRadius(24.dp)
        if (snap == null) {
            Box(
                modifier = root.clickable(configureAction(context, widgetId)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "点按选择事件",
                    style = TextStyle(color = ColorProvider(colors.textSecondary), fontFamily = FontFamily.Serif, fontSize = 14.sp),
                )
            }
            return
        }
        Box(modifier = root.clickable(openAppAction(context, null, snap.eventId))) {
            Column(
                modifier = GlanceModifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (bitmap != null) {
                    Image(
                        provider = ImageProvider(bitmap),
                        contentDescription = null,
                        modifier = GlanceModifier.width(60.dp).height(36.dp),
                        contentScale = ContentScale.Fit,
                    )
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = snap.daysCount?.toString() ?: "—",
                        style = TextStyle(
                            color = ColorProvider(colors.textPrimary),
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold,
                            fontSize = 34.sp,
                        ),
                    )
                    Text(
                        text = " 天",
                        style = TextStyle(color = ColorProvider(colors.textSecondary), fontSize = 12.sp),
                    )
                }
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = snap.name,
                        maxLines = 1,
                        modifier = GlanceModifier.defaultWeight(),
                        style = TextStyle(
                            color = ColorProvider(colors.textSecondary),
                            fontFamily = FontFamily.Serif,
                            fontSize = 13.sp,
                        ),
                    )
                    if (snap.canTie) {
                        Spacer(GlanceModifier.width(4.dp))
                        StampButton(snap.eventId, colors, 32)
                    }
                }
            }
        }
    }
}

class SuiShiSignWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SuiShiSignWidget()
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WidgetPrefs.remove(context, it) }
        super.onDeleted(context, appWidgetIds)
    }
}
