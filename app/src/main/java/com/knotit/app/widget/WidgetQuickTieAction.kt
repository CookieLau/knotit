package com.knotit.app.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.knotit.app.data.AppContainer

class WidgetQuickTieAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val eventId = parameters[EventIdKey]
            ?: runCatching {
                WidgetPrefs.getEventId(context, GlanceAppWidgetManager(context).getAppWidgetId(glanceId))
            }.getOrNull()
        if (eventId != null) {
            runCatching { AppContainer.getInstance(context).knotRepository.widgetQuickTie(eventId) }
        }
        WidgetUpdater.updateAllWidgets(context)
    }

    companion object {
        val EventIdKey = ActionParameters.Key<String>("event_id")
    }
}
