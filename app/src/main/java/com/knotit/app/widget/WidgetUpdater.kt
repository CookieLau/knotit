package com.knotit.app.widget

import android.content.Context
import androidx.glance.appwidget.updateAll

object WidgetUpdater {
    /** Refreshes all 3 Glance widgets (after tie/untie, theme or week-start change, etc.). */
    suspend fun updateAllWidgets(context: Context) {
        val app = context.applicationContext
        runCatching { SuiShiSignWidget().updateAll(app) }
        runCatching { WeekRopeWidget().updateAll(app) }
        runCatching { MonthMeanderWidget().updateAll(app) }
    }
}
