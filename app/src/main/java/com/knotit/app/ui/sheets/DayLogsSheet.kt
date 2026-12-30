package com.knotit.app.ui.sheets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.knotit.app.core.theme.KnotPalette
import com.knotit.app.core.theme.KnotTheme
import com.knotit.app.data.local.EventEntity
import com.knotit.app.data.local.KnotLogEntity
import com.knotit.app.data.local.KnotPhotoEntity
import com.knotit.app.data.local.PhotoCompressor
import com.knotit.app.data.repository.KnotRepository
import com.knotit.app.ui.components.KnotBottomSheet
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/**
 * All logs of one date in chronological order. Tap a row -> [LogDetailSheet];
 * tap `解结` -> immediately [onUntieLog] (no confirmation; parent shows the 3s undo toast).
 *
 * @param eventIds optional filter (e.g. selected category family); null = all events.
 */
@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
fun DayLogsSheet(
    date: LocalDate,
    repository: KnotRepository,
    photoCompressor: PhotoCompressor,
    onDismiss: () -> Unit,
    onUntieLog: (KnotLogEntity) -> Unit,
    eventIds: Set<String>? = null,
) {
    val colors = KnotTheme.colors
    val typography = KnotTheme.typography
    val zone = remember { ZoneId.systemDefault() }

    val allLogs by repository.observeLogsForDate(date.toString()).collectAsState(initial = emptyList<KnotLogEntity>())
    val events by repository.observeAllEvents().collectAsState(initial = emptyList<EventEntity>())
    val allPhotos by repository.observeAllActivePhotos().collectAsState(initial = emptyList<KnotPhotoEntity>())
    val eventsById = remember(events) { events.associateBy { it.id } }
    val photosByLog = remember(allPhotos) { allPhotos.groupBy { it.logId } }

    val logs = remember(allLogs, eventIds) {
        allLogs.filter { eventIds == null || it.eventId in eventIds }.sortedBy { it.occurredAt }
    }

    var detailLogId by remember { mutableStateOf<String?>(null) }
    var hadLogs by remember { mutableStateOf(false) }
    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) hadLogs = true
        else if (hadLogs) onDismiss()
    }

    KnotBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val weekday = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.CHINA)
            Text(
                text = "${date.monthValue}月${date.dayOfMonth}日 · $weekday · ${logs.size} 结",
                style = typography.sectionTitle,
                color = colors.textPrimary,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            if (logs.isEmpty()) {
                Text("这一天还没有结", style = typography.body, color = colors.textMuted)
            }
            logs.forEach { log ->
                val event = eventsById[log.eventId]
                val parent = event?.parentId?.let { eventsById[it] }
                val start = Instant.ofEpochMilli(log.occurredAt).atZone(zone).toLocalTime()
                val timeText = log.endedAt?.let {
                    val end = Instant.ofEpochMilli(it).atZone(zone).toLocalTime()
                    "%02d:%02d – %02d:%02d".format(start.hour, start.minute, end.hour, end.minute)
                } ?: "%02d:%02d".format(start.hour, start.minute)
                val photos = photosByLog[log.id].orEmpty().sortedBy { it.sortOrder }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { detailLogId = log.id }
                        .padding(horizontal = 4.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(timeText, style = typography.calendarDigit, color = colors.textSecondary)
                        Spacer(Modifier.width(12.dp))
                        ColorBead(
                            KnotPalette.colorFor((event?.colorKey ?: parent?.colorKey).orEmpty(), colors.isDark),
                            size = 10.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when {
                                event == null -> ""
                                parent != null -> "${parent.name} · ${event.name}"
                                else -> event.name
                            } + if (log.pendingSubSelection) "（待归类）" else "",
                            style = typography.body,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                        )
                        Text(
                            text = "解结",
                            style = typography.bodySmall,
                            color = colors.textMuted,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onUntieLog(log) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    if (log.note.isNotBlank()) {
                        Text(log.note, style = typography.bodySmall, color = colors.textSecondary, maxLines = 3)
                    }
                    if (photos.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            photos.forEach {
                                AsyncImage(
                                    model = photoCompressor.resolvePhotoFile(it.localUri),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }

    detailLogId?.let { id ->
        LogDetailSheet(
            repository = repository,
            photoCompressor = photoCompressor,
            logId = id,
            onDismiss = { detailLogId = null },
        )
    }
}
