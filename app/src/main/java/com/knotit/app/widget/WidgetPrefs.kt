package com.knotit.app.widget

import android.content.Context

/** Stores `appWidgetId -> eventId` bindings. */
object WidgetPrefs {
    private const val FILE = "knotit_widget_prefs"
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun setEventId(context: Context, appWidgetId: Int, eventId: String) {
        prefs(context).edit().putString("w_$appWidgetId", eventId).apply()
    }

    fun getEventId(context: Context, appWidgetId: Int): String? =
        prefs(context).getString("w_$appWidgetId", null)

    fun remove(context: Context, appWidgetId: Int) {
        prefs(context).edit().remove("w_$appWidgetId").apply()
    }
}
