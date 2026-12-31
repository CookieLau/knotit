package com.knotit.app

import com.knotit.app.data.local.BackupData
import com.knotit.app.data.local.BackupEventDto
import com.knotit.app.data.local.BackupKnotLogDto
import com.knotit.app.data.local.BackupKnotPhotoDto
import com.knotit.app.data.local.BackupManifest
import com.knotit.app.data.local.CsvFormatter
import com.knotit.app.data.local.EventEntity
import com.knotit.app.data.local.KnotLogEntity
import com.knotit.app.data.local.KnotPhotoEntity
import com.knotit.app.domain.CadenceType
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class CsvFormatterTest {

    @Test
    fun format_includesUtf8Bom_exactNaturalHeader_andProperlyEscapedRows() {
        val zone = ZoneId.of("Asia/Shanghai")
        val startMs = LocalDateTime.of(2026, 12, 30, 19, 5).atZone(zone).toInstant().toEpochMilli()
        val endMs = LocalDateTime.of(2026, 12, 30, 20, 15).atZone(zone).toInstant().toEpochMilli()

        val parent = EventEntity(
            id = "p1",
            name = "生病",
            colorKey = "02",
            cadenceType = CadenceType.OBSERVATION.wireValue,
            createdAt = 100L,
            updatedAt = 100L
        )
        val child = EventEntity(
            id = "c1",
            parentId = "p1",
            name = "皮肤过敏",
            colorKey = "03",
            cadenceType = CadenceType.INHERIT.wireValue,
            createdAt = 101L,
            updatedAt = 101L
        )
        val log = KnotLogEntity(
            id = "log1",
            eventId = "c1",
            occurredAt = startMs,
            endedAt = endMs,
            localDate = "2026-12-30",
            pendingSubSelection = false,
            note = "左手腕红疹，\"疑似尘螨\", 涂药",
            createdAt = startMs,
            updatedAt = startMs
        )
        val photo = KnotPhotoEntity(
            id = "ph1",
            logId = "log1",
            localUri = "photos/ph1.webp",
            sizeBytes = 42000,
            width = 1280,
            height = 960,
            createdAt = startMs,
            updatedAt = startMs
        )

        val csv = CsvFormatter.format(
            events = listOf(parent, child),
            logs = listOf(log),
            photos = listOf(photo),
            zoneId = zone
        )

        assertTrue(csv.startsWith(CsvFormatter.UTF8_BOM))
        val lines = csv.removePrefix(CsvFormatter.UTF8_BOM).trimEnd().split("\r\n")
        assertEquals(2, lines.size)
        assertEquals(
            "日期,开始时间,结束时间,事项分类,子项名称,待归类状态,节律类型,文字说明,含图片数量",
            lines[0]
        )
        assertFalse(lines[0].contains("一级"))
        assertFalse(lines[0].contains("二级"))
        assertEquals(
            "2026-12-30,19:05,20:15,生病,皮肤过敏,,低频观察,\"左手腕红疹，\"\"疑似尘螨\"\", 涂药\",1",
            lines[1]
        )
    }

    @Test
    fun format_excludesDeletedRecords_handlesTopLevelPendingAndSorting() {
        val zone = ZoneId.of("Asia/Shanghai")
        val day1Ms = LocalDateTime.of(2026, 12, 29, 8, 30).atZone(zone).toInstant().toEpochMilli()
        val day2Ms = LocalDateTime.of(2026, 12, 30, 9, 0).atZone(zone).toInstant().toEpochMilli()

        val parent = EventEntity(
            id = "p1",
            name = "健身",
            colorKey = "01",
            cadenceType = CadenceType.CONTINUOUS.wireValue,
            createdAt = 100L,
            updatedAt = 100L
        )
        val deletedEvent = EventEntity(
            id = "p_del",
            name = "已删",
            colorKey = "02",
            cadenceType = CadenceType.CONTINUOUS.wireValue,
            createdAt = 101L,
            updatedAt = 101L,
            deletedAt = 200L
        )
        val logs = listOf(
            KnotLogEntity(
                id = "l_old",
                eventId = "p1",
                occurredAt = day1Ms,
                endedAt = null,
                localDate = "2026-12-29",
                pendingSubSelection = true,
                note = "桌面速记",
                createdAt = day1Ms,
                updatedAt = day1Ms
            ),
            KnotLogEntity(
                id = "l_new",
                eventId = "p1",
                occurredAt = day2Ms,
                endedAt = null,
                localDate = "2026-12-30",
                pendingSubSelection = false,
                note = "晨练",
                createdAt = day2Ms,
                updatedAt = day2Ms
            ),
            KnotLogEntity(
                id = "l_deleted",
                eventId = "p1",
                occurredAt = day2Ms,
                localDate = "2026-12-30",
                deletedAt = day2Ms + 10,
                createdAt = day2Ms,
                updatedAt = day2Ms
            ),
            KnotLogEntity(
                id = "l_orphan",
                eventId = "p_del",
                occurredAt = day2Ms,
                localDate = "2026-12-30",
                createdAt = day2Ms,
                updatedAt = day2Ms
            )
        )
        val photos = listOf(
            KnotPhotoEntity(
                id = "ph_active",
                logId = "l_new",
                localUri = "photos/ph_active.webp",
                sizeBytes = 1000,
                width = 800,
                height = 600,
                createdAt = day2Ms,
                updatedAt = day2Ms
            ),
            KnotPhotoEntity(
                id = "ph_deleted",
                logId = "l_new",
                localUri = "photos/ph_deleted.webp",
                sizeBytes = 1000,
                width = 800,
                height = 600,
                createdAt = day2Ms,
                updatedAt = day2Ms,
                deletedAt = day2Ms + 1
            )
        )

        val csv = CsvFormatter.format(
            events = listOf(parent, deletedEvent),
            logs = logs,
            photos = photos,
            zoneId = zone
        )
        val lines = csv.removePrefix(CsvFormatter.UTF8_BOM).trimEnd().split("\r\n")
        assertEquals(3, lines.size)
        // Sorted newest date first
        assertEquals("2026-12-30,09:00,,健身,,,持续养成,晨练,1", lines[1])
        assertEquals("2026-12-29,08:30,,健身,,待归类,持续养成,桌面速记,0", lines[2])
    }

    @Test
    fun escapeField_handlesCommasQuotesAndNewlines() {
        assertEquals("plain", CsvFormatter.escapeField("plain"))
        assertEquals("\"a,b\"", CsvFormatter.escapeField("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", CsvFormatter.escapeField("say \"hi\""))
        assertEquals("\"line1\nline2\"", CsvFormatter.escapeField("line1\nline2"))
        assertEquals("\"line1\r\nline2\"", CsvFormatter.escapeField("line1\r\nline2"))
    }

    @Test
    fun backupJsonSerialization_roundTripsManifestAndDataLosslessly() {
        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
        val manifest = BackupManifest(
            schemaVersion = BackupManifest.CURRENT_SCHEMA_VERSION,
            exportedAt = "2026-12-30T12:00:00Z",
            appVersion = "0.1.0"
        )
        val data = BackupData(
            events = listOf(
                BackupEventDto(
                    id = "e1",
                    name = "健身",
                    colorKey = "01",
                    cadenceType = CadenceType.CONTINUOUS.wireValue,
                    createdAt = 100L,
                    updatedAt = 200L
                )
            ),
            knotLogs = listOf(
                BackupKnotLogDto(
                    id = "l1",
                    eventId = "e1",
                    occurredAt = 300L,
                    localDate = "2026-12-30",
                    note = "配图测试",
                    createdAt = 300L,
                    updatedAt = 400L
                )
            ),
            knotPhotos = listOf(
                BackupKnotPhotoDto(
                    id = "p1",
                    logId = "l1",
                    localUri = "photos/p1.webp",
                    sizeBytes = 12345,
                    width = 1080,
                    height = 720,
                    createdAt = 300L,
                    updatedAt = 400L
                )
            )
        )

        val decodedManifest = json.decodeFromString<BackupManifest>(json.encodeToString(manifest))
        val decodedData = json.decodeFromString<BackupData>(json.encodeToString(data))

        assertEquals(manifest, decodedManifest)
        assertEquals(data, decodedData)
    }
}
