package com.knotit.app

import com.knotit.app.data.repository.KnotRepository
import com.knotit.app.domain.CadenceCalculator
import com.knotit.app.domain.CadenceType
import com.knotit.app.domain.RollupAggregator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class InitialDemoSeedTest {

    @Test
    fun shouldSeedInitialDemo_onlyWhenNotSeededAndNoActiveEvents() {
        assertTrue(KnotRepository.shouldSeedInitialDemo(hasSeededInitialDemo = false, activeEventCount = 0))
        assertFalse(KnotRepository.shouldSeedInitialDemo(hasSeededInitialDemo = true, activeEventCount = 0))
        assertFalse(KnotRepository.shouldSeedInitialDemo(hasSeededInitialDemo = false, activeEventCount = 1))
        assertFalse(KnotRepository.shouldSeedInitialDemo(hasSeededInitialDemo = true, activeEventCount = 4))
    }

    @Test
    fun buildInitialDemoSeedData_usesExplicitDemoLabelsAndMultiColorSubEvents() {
        val today = LocalDate.of(2026, 4, 17)
        val seed = KnotRepository.buildInitialDemoSeedData(
            today = today,
            zoneId = ZoneId.of("Asia/Shanghai"),
            nowMillis = 1_776_384_000_000L
        )

        val topEvents = seed.events.filter { it.parentId == null }.sortedBy { it.sortOrder }
        assertEquals(2, topEvents.size)
        assertEquals(listOf("示例 · 习惯养成", "示例 · 周期提醒"), topEvents.map { it.name })
        assertEquals(listOf("01", "05"), topEvents.map { it.colorKey })
        assertEquals(
            listOf(
                CadenceType.CONTINUOUS.wireValue,
                CadenceType.PERIODIC.wireValue
            ),
            topEvents.map { it.cadenceType }
        )

        val habit = topEvents[0]
        val habitChildren = seed.events.filter { it.parentId == habit.id }.sortedBy { it.sortOrder }
        assertEquals(listOf("示例子项 A", "示例子项 B"), habitChildren.map { it.name })
        assertEquals(listOf("03", "02"), habitChildren.map { it.colorKey })

        val habitLogs = RollupAggregator.logsForParentCategory(habit.id, seed.events, seed.logs)
        assertEquals(3, habitLogs.size)
        assertTrue(habitLogs.any { it.note.contains("示例记录") })

        val habitSummary = CadenceCalculator.calculate(habit, habitLogs, null, today)
        assertEquals("已连续 3 天", habitSummary.primaryStatusText)
        assertFalse(habitSummary.isDueForReminder)

        val periodic = topEvents[1]
        val periodicLogs = seed.logs.filter { it.eventId == periodic.id }
        assertEquals(1, periodicLogs.size)
        val periodicSummary = CadenceCalculator.calculate(periodic, periodicLogs, null, today)
        assertEquals("距上次 5 天 · 还有 9 天到期", periodicSummary.primaryStatusText)
        assertFalse(periodicSummary.isDueForReminder)
    }
}
