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
    fun buildInitialDemoSeedData_coversAllFourCadencesAndMultiColorSubEvents() {
        val today = LocalDate.of(2026, 4, 17)
        val seed = KnotRepository.buildInitialDemoSeedData(
            today = today,
            zoneId = ZoneId.of("Asia/Shanghai"),
            nowMillis = 1_776_384_000_000L
        )

        val topEvents = seed.events.filter { it.parentId == null }.sortedBy { it.sortOrder }
        assertEquals(4, topEvents.size)
        assertEquals(listOf("健身", "换猫砂", "皮肤过敏", "纪念日"), topEvents.map { it.name })
        assertEquals(listOf("01", "05", "06", "04"), topEvents.map { it.colorKey })
        assertEquals(
            listOf(
                CadenceType.CONTINUOUS.wireValue,
                CadenceType.PERIODIC.wireValue,
                CadenceType.OBSERVATION.wireValue,
                CadenceType.ANNIVERSARY.wireValue
            ),
            topEvents.map { it.cadenceType }
        )

        // 健身: 2 children (力量训练 03, 有氧跑步 02), 4 knots across 3 consecutive days + multi-color rollup on today
        val fitness = topEvents[0]
        val fitnessChildren = seed.events.filter { it.parentId == fitness.id }.sortedBy { it.sortOrder }
        assertEquals(listOf("力量训练", "有氧跑步"), fitnessChildren.map { it.name })
        assertEquals(listOf("03", "02"), fitnessChildren.map { it.colorKey })

        val fitnessLogs = RollupAggregator.logsForParentCategory(fitness.id, seed.events, seed.logs)
        assertEquals(4, fitnessLogs.size)
        assertTrue(fitnessLogs.any { it.note == "核心 + 慢跑 5 公里" })

        val fitnessSummary = CadenceCalculator.calculate(fitness, fitnessLogs, null, today)
        assertEquals("已连续系结 3 天", fitnessSummary.primaryStatusText)
        assertFalse(fitnessSummary.isDueForReminder)

        val fitnessRollup = RollupAggregator.rollupForParent(fitness.id, seed.events, seed.logs)
        val todayRollup = fitnessRollup[today.toString()]
        assertEquals(2, todayRollup?.count)
        assertEquals(listOf("03", "02"), todayRollup?.knots?.map { it.colorKey })

        // 换猫砂: 14-day periodic, 5 days ago -> 距上次 5 天 · 还有 9 天到期
        val catLitter = topEvents[1]
        val catLogs = seed.logs.filter { it.eventId == catLitter.id }
        assertEquals(1, catLogs.size)
        val catSummary = CadenceCalculator.calculate(catLitter, catLogs, null, today)
        assertEquals("距上次 5 天 · 还有 9 天到期", catSummary.primaryStatusText)
        assertFalse(catSummary.isDueForReminder)

        // 皮肤过敏: observation, 18 days ago -> 距上次已平安度过 18 天
        val allergy = topEvents[2]
        val allergyLogs = seed.logs.filter { it.eventId == allergy.id }
        assertEquals(1, allergyLogs.size)
        val allergySummary = CadenceCalculator.calculate(allergy, allergyLogs, null, today)
        assertEquals("距上次已平安度过 18 天", allergySummary.primaryStatusText)
        assertFalse(allergySummary.isDueForReminder)

        // 纪念日: anniversary anchor -> 距起始日已 X 天 · 距下个纪念日还有 52 天
        val anniversary = topEvents[3]
        val anniversarySummary = CadenceCalculator.calculate(anniversary, emptyList(), null, today)
        assertEquals(52, anniversarySummary.daysUntilNextAnniversary)
        assertTrue(anniversarySummary.primaryStatusText.contains("距起始日已"))
        assertTrue(anniversarySummary.primaryStatusText.contains("距下个纪念日还有 52 天"))
        assertFalse(anniversarySummary.isDueForReminder)
    }
}
