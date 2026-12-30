package com.knotit.app.widget

import android.annotation.SuppressLint
import android.content.Context

/** Stores `appWidgetId -> eventId` bindings synchronously so Glance workers read fresh values immediately. */
object WidgetPrefs {
    private const val FILE = "knotit_widget_prefs"
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    @SuppressLint("ApplySharedPref")
    fun setEventId(context: Context, appWidgetId: Int, eventId: String) {
        prefs(context).edit().putString("w_$appWidgetId", eventId).commit()
    }

    fun getEventId(context: Context, appWidgetId: Int): String? =
        prefs(context).getString("w_$appWidgetId", null)

    @SuppressLint("ApplySharedPref")
    fun remove(context: Context, appWidgetId: Int) {
        prefs(context).edit().remove("w_$appWidgetId").commit()
    }
}
