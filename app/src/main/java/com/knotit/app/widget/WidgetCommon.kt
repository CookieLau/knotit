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
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.knotit.app.MainActivity
import com.knotit.app.core.theme.DarkKnotColors
import com.knotit.app.core.theme.KnotColors
import com.knotit.app.core.theme.LightKnotColors

internal fun colorsFor(isDark: Boolean): KnotColors = if (isDark) DarkKnotColors else LightKnotColors

internal suspend fun appWidgetIdOf(context: Context, id: GlanceId): Int =
    GlanceAppWidgetManager(context).getAppWidgetId(id)

internal fun configureAction(
    context: Context,
    appWidgetId: Int,
    configClass: Class<*> = WidgetConfigActivity::class.java,
): Action = actionStartActivity(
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

internal fun tieAction(eventId: String, eventName: String = ""): Action =
    actionRunCallback<WidgetQuickTieAction>(
        actionParametersOf(
            WidgetQuickTieAction.EventIdKey to eventId,
            WidgetQuickTieAction.EventNameKey to eventName,
        )
    )

internal fun undoTieAction(logId: String): Action =
    actionRunCallback<WidgetUndoTieAction>(
        actionParametersOf(WidgetUndoTieAction.LogIdKey to logId)
    )

/** 「系」stamp button in 赭石 seal-red. */
@Composable
internal fun StampButton(
    eventId: String,
    eventName: String,
    colors: KnotColors,
    sizeDp: Int = 34,
) {
    val cornerDp = if (sizeDp <= 30) 8.dp else 10.dp
    Box(
        modifier = GlanceModifier
            .width(sizeDp.dp)
            .height(sizeDp.dp)
            .padding(0.dp)
            .background(ColorProvider(colors.sealRed))
            .cornerRadius(cornerDp)
            .clickable(tieAction(eventId, eventName)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "系",
            maxLines = 1,
            style = TextStyle(
                color = ColorProvider(Color(0xFFFBF6EA)),
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = (sizeDp * 0.44f).sp,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

/** Tappable 「撤销」 pill shown during the 10-second instant tie feedback window. */
@Composable
internal fun UndoPillButton(
    logId: String,
    colors: KnotColors,
    compact: Boolean = false,
) {
    val pillBg = if (colors.isDark) Color(0xFF3E352E) else Color(0xFFE6DDD0)
    val pillW = if (compact) 46.dp else 54.dp
    val pillH = if (compact) 28.dp else 32.dp
    Box(
        modifier = GlanceModifier
            .width(pillW)
            .height(pillH)
            .padding(0.dp)
            .background(ColorProvider(pillBg))
            .cornerRadius(12.dp)
            .clickable(undoTieAction(logId)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "撤销",
            maxLines = 1,
            style = TextStyle(
                color = ColorProvider(colors.sealRed),
                fontWeight = FontWeight.Bold,
                fontSize = if (compact) 11.sp else 12.sp,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

internal fun allWidgetIds(context: Context, receiver: Class<*>): IntArray =
    AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, receiver))
