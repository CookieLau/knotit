package com.knotit.app.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.knotit.app.core.theme.KnotPalette
import com.knotit.app.core.theme.KnotTheme
import com.knotit.app.data.AppContainer
import com.knotit.app.data.local.EventEntity
import kotlinx.coroutines.launch

class WidgetConfigActivity : ComponentActivity() {
    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)
        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val container = AppContainer.getInstance(this)
        setContent {
            var events by remember { mutableStateOf<List<EventEntity>>(emptyList()) }
            var isDark by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                events = container.knotRepository.getAllActiveEvents()
                isDark = WidgetData.isDark(this@WidgetConfigActivity)
            }
            val ordered = remember(events) {
                val tops = events.filter { it.parentId == null }.sortedBy { it.sortOrder }
                tops.flatMap { p ->
                    listOf(p to false) + events.filter { it.parentId == p.id }.sortedBy { it.sortOrder }.map { it to true }
                }
            }
            KnotTheme(darkTheme = isDark) {
                val colors = KnotTheme.colors
                Column(
                    Modifier.fillMaxSize().background(colors.bgPrimary)
                        .statusBarsPadding().navigationBarsPadding().padding(20.dp)
                ) {
                    Text("选择要展示的事件", style = KnotTheme.typography.screenTitle, color = colors.textPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text("可选一级或二级事件", style = KnotTheme.typography.caption, color = colors.textMuted)
                    Spacer(Modifier.height(12.dp))
                    if (ordered.isEmpty()) {
                        Text("还没有事件，请先在应用内创建一个。", style = KnotTheme.typography.body, color = colors.textSecondary)
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ordered, key = { it.first.id }) { (event, isChild) ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                                    .background(colors.surfaceCard)
                                    .clickable { choose(event.id) }
                                    .padding(start = if (isChild) 32.dp else 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier.size(12.dp).clip(CircleShape)
                                        .background(KnotPalette.colorFor(event.colorKey, isDark))
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(event.name, style = KnotTheme.typography.body, color = colors.textPrimary)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun choose(eventId: String) {
        lifecycleScope.launch {
            WidgetPrefs.setEventId(this@WidgetConfigActivity, appWidgetId, eventId)
            WidgetUpdater.updateAllWidgets(this@WidgetConfigActivity)
            setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
            finish()
        }
    }
}
