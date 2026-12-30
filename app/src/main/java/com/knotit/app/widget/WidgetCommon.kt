package com.knotit.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.size
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.knotit.app.MainActivity
import com.knotit.app.core.theme.DarkKnotColors
import com.knotit.app.core.theme.KnotColors
import com.knotit.app.core.theme.LightKnotColors

internal fun colorsFor(isDark: Boolean): KnotColors = if (isDark) DarkKnotColors else LightKnotColors

internal suspend fun appWidgetIdOf(context: Context, id: GlanceId): Int =
    GlanceAppWidgetManager(context).getAppWidgetId(id)

internal fun configureAction(context: Context, appWidgetId: Int, configClass: Class<*> = WidgetConfigActivity::class.java): Action =
    actionStartActivity(
        Intent(context, configClass).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            action = "com.knotit.app.WIDGET_CONFIGURE_$appWidgetId"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    )

internal fun openAppAction(context: Context, tab: String?, eventId: String): Action =
    actionStartActivity(
        Intent(context, MainActivity::class.java).apply {
            action = "com.knotit.app.WIDGET_OPEN_$eventId"
            if (tab != null) putExtra("open_tab", tab)
            putExtra("event_id", eventId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
    )

internal fun tieAction(eventId: String): Action =
    actionRunCallback<WidgetQuickTieAction>(
        actionParametersOf(WidgetQuickTieAction.EventIdKey to eventId)
    )

/** 「系」stamp button. */
@Composable
internal fun StampButton(eventId: String, colors: KnotColors, sizeDp: Int = 40) {
    Box(
        modifier = GlanceModifier
            .size(sizeDp.dp)
            .background(ColorProvider(colors.sealRed))
            .cornerRadius(10.dp)
            .clickable(tieAction(eventId)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "系",
            style = TextStyle(
                color = ColorProvider(Color(0xFFFBF6EA)),
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = (sizeDp * 0.45f).sp,
            ),
        )
    }
}

internal fun allWidgetIds(context: Context, receiver: Class<*>): IntArray =
    AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, receiver))
