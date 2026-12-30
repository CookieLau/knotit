package com.knotit.app

import com.knotit.app.data.local.CsvFormatter
import com.knotit.app.data.local.EventEntity
import com.knotit.app.data.local.KnotLogEntity
import com.knotit.app.data.local.KnotPhotoEntity
import com.knotit.app.domain.CadenceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class CsvFormatterTest {

    @Test
    fun format_includesUtf8Bom_exactHeader_andProperlyEscapedRows() {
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
            "日期,开始时间,结束时间,一级事件,二级事件,待归类状态,节律类型,文字说明,含图片数量",
            lines[0]
        )
        assertEquals(
            "2026-12-30,19:05,20:15,生病,皮肤过敏,,低频观察,\"左手腕红疹，\"\"疑似尘螨\"\", 涂药\",1",
            lines[1]
        )
    }

    @Test
    fun escapeField_handlesCommasQuotesAndNewlines() {
        assertEquals("plain", CsvFormatter.escapeField("plain"))
        assertEquals("\"a,b\"", CsvFormatter.escapeField("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", CsvFormatter.escapeField("say \"hi\""))
        assertEquals("\"line1\nline2\"", CsvFormatter.escapeField("line1\nline2"))
    }
}
