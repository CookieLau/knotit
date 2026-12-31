package com.knotit.app.widget

import android.annotation.SuppressLint
import android.content.Context

data class WidgetTieFeedback(
    val logId: String,
    val eventName: String,
    val expiresAtMillis: Long,
)

/**
 * Stores `appWidgetId -> eventId` bindings and ephemeral quick-tie undo feedback synchronously
 * (`commit()`) so Glance workers and action callbacks always read fresh values immediately.
 */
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
    fun saveTieFeedback(
        context: Context,
        appWidgetId: Int,
        logId: String,
        eventName: String,
        expiresAtMillis: Long,
    ) {
        prefs(context).edit()
            .putString("fb_log_$appWidgetId", logId)
            .putString("fb_name_$appWidgetId", eventName)
            .putLong("fb_exp_$appWidgetId", expiresAtMillis)
            .commit()
    }

    @SuppressLint("ApplySharedPref")
    fun getActiveTieFeedback(
        context: Context,
        appWidgetId: Int,
        nowMillis: Long = System.currentTimeMillis(),
    ): WidgetTieFeedback? {
        val sp = prefs(context)
        val logId = sp.getString("fb_log_$appWidgetId", null) ?: return null
        val expiresAt = sp.getLong("fb_exp_$appWidgetId", 0L)
        if (expiresAt <= nowMillis) {
            clearTieFeedback(context, appWidgetId)
            return null
        }
        val eventName = sp.getString("fb_name_$appWidgetId", "").orEmpty()
        return WidgetTieFeedback(
            logId = logId,
            eventName = eventName,
            expiresAtMillis = expiresAt,
        )
    }

    @SuppressLint("ApplySharedPref")
    fun clearTieFeedback(context: Context, appWidgetId: Int) {
        prefs(context).edit()
            .remove("fb_log_$appWidgetId")
            .remove("fb_name_$appWidgetId")
            .remove("fb_exp_$appWidgetId")
            .commit()
    }

    @SuppressLint("ApplySharedPref")
    fun remove(context: Context, appWidgetId: Int) {
        prefs(context).edit()
            .remove("w_$appWidgetId")
            .remove("fb_log_$appWidgetId")
            .remove("fb_name_$appWidgetId")
            .remove("fb_exp_$appWidgetId")
            .commit()
    }
}
