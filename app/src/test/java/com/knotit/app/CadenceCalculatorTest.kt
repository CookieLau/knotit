package com.knotit.app

import com.knotit.app.data.local.EventEntity
import com.knotit.app.data.local.KnotLogEntity
import com.knotit.app.domain.CadenceCalculator
import com.knotit.app.domain.CadenceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CadenceCalculatorTest {

    private val today = LocalDate.of(2026, 12, 30)

    private fun event(
        id: String = "e1",
        parentId: String? = null,
        name: String = "健身",
        cadence: CadenceType = CadenceType.CONTINUOUS,
        thresholdDays: Int? = null,
        anchorDate: String? = null,
        remindAdvanceDays: Int = 0,
        reminderEnabled: Boolean = true
    ) = EventEntity(
        id = id,
        parentId = parentId,
        name = name,
        colorKey = "01",
        cadenceType = cadence.wireValue,
        thresholdDays = thresholdDays,
        anchorDate = anchorDate,
        remindAdvanceDays = remindAdvanceDays,
        reminderEnabled = reminderEnabled,
        createdAt = 1000L,
        updatedAt = 1000L
    )

    private fun log(
        id: String,
        eventId: String = "e1",
        localDate: String,
        deletedAt: Long? = null
    ) = KnotLogEntity(
        id = id,
        eventId = eventId,
        occurredAt = 1000L,
        localDate = localDate,
        createdAt = 1000L,
        updatedAt = 1000L,
        deletedAt = deletedAt
    )

    @Test
    fun continuous_activeStreak_computesStreakAndNotDue() {
        val e = event(cadence = CadenceType.CONTINUOUS, thresholdDays = 2)
        val logs = listOf(
            log("1", localDate = "2026-12-30"),
            log("2", localDate = "2026-12-29"),
            log("3", localDate = "2026-12-28"),
            log("4", localDate = "2026-12-26") // gap on 27th
        )

        val summary = CadenceCalculator.calculate(e, logs, today = today)
        assertEquals(CadenceType.CONTINUOUS, summary.effectiveCadence)
        assertEquals(3, summary.currentStreak)
        assertEquals(0, summary.daysSinceLast)
        assertEquals("已连续系结 3 天", summary.primaryStatusText)
        assertFalse(summary.isDueForReminder)
    }

    @Test
    fun continuous_gapReachesThreshold_isDueForReminder() {
        val e = event(cadence = CadenceType.CONTINUOUS, thresholdDays = 2, reminderEnabled = true)
        val logs = listOf(log("1", localDate = "2026-12-28"))

        val summary = CadenceCalculator.calculate(e, logs, today = today)
        assertEquals(0, summary.currentStreak)
        assertEquals(2, summary.daysSinceLast)
        assertEquals("距上次 2 天", summary.primaryStatusText)
        assertTrue(summary.isDueForReminder)
    }

    @Test
    fun periodic_beforeDue_showsRemainingDays() {
        val e = event(name = "换猫砂", cadence = CadenceType.PERIODIC, thresholdDays = 30)
        val logs = listOf(log("1", localDate = "2026-12-10"))

        val summary = CadenceCalculator.calculate(e, logs, today = today)
        assertEquals(20, summary.daysSinceLast)
        assertEquals(10, summary.remainingDays)
        assertNull(summary.overdueDays)
        assertEquals("距上次 20 天 · 还有 10 天到期", summary.primaryStatusText)
        assertFalse(summary.isDueForReminder)
    }

    @Test
    fun periodic_overdue_showsOverdueDaysAndTriggersReminder() {
        val e = event(name = "换猫砂", cadence = CadenceType.PERIODIC, thresholdDays = 10)
        val logs = listOf(log("1", localDate = "2026-12-15"))

        val summary = CadenceCalculator.calculate(e, logs, today = today)
        assertEquals(15, summary.daysSinceLast)
        assertEquals(5, summary.overdueDays)
        assertEquals("已超期 5 天", summary.primaryStatusText)
        assertTrue(summary.isDueForReminder)
    }

    @Test
    fun observation_neverReminds_andDetectsPeacefulMilestone() {
        val e = event(name = "皮肤过敏", cadence = CadenceType.OBSERVATION, reminderEnabled = true)
        val sixtyDaysAgo = today.minusDays(60).toString()
        val logs = listOf(log("1", localDate = sixtyDaysAgo))

        val summary = CadenceCalculator.calculate(e, logs, today = today)
        assertEquals(60, summary.daysSinceLast)
        assertEquals(60, summary.peacefulMilestoneDays)
        assertEquals("距上次已平安度过 60 天", summary.primaryStatusText)
        assertFalse(summary.isDueForReminder)
    }

    @Test
    fun anniversary_fullDate_computesDaysSinceAnchorAndCountdown() {
        val e = event(
            name = "恋爱纪念日",
            cadence = CadenceType.ANNIVERSARY,
            anchorDate = "2024-01-02",
            remindAdvanceDays = 5,
            reminderEnabled = true
        )

        val summary = CadenceCalculator.calculate(e, emptyList(), today = today)
        assertEquals(3, summary.daysUntilNextAnniversary)
        assertEquals(1093, summary.daysSinceAnchor)
        assertEquals("距起始日已 1093 天 · 距下个纪念日还有 3 天", summary.primaryStatusText)
        assertTrue(summary.isDueForReminder)
    }

    @Test
    fun inherit_childResolvesToParentCadence() {
        val parent = event(
            id = "p1",
            name = "生活",
            cadence = CadenceType.PERIODIC,
            thresholdDays = 14,
            reminderEnabled = true
        )
        val child = event(
            id = "c1",
            parentId = "p1",
            name = "换床单",
            cadence = CadenceType.INHERIT,
            thresholdDays = null,
            reminderEnabled = false
        )
        val logs = listOf(log("1", eventId = "c1", localDate = "2026-12-16"))

        val summary = CadenceCalculator.calculate(child, logs, parent = parent, today = today)
        assertEquals(CadenceType.PERIODIC, summary.effectiveCadence)
        assertEquals(14, summary.daysSinceLast)
        assertTrue(summary.isDueForReminder)
        assertEquals("距上次 14 天 · 今日到期", summary.primaryStatusText)
    }

    @Test
    fun softDeletedLogs_areIgnored() {
        val e = event(cadence = CadenceType.CONTINUOUS, thresholdDays = 2)
        val logs = listOf(
            log("1", localDate = "2026-12-30", deletedAt = 9999L)
        )
        val summary = CadenceCalculator.calculate(e, logs, today = today)
        assertNull(summary.daysSinceLast)
        assertEquals("尚未系结", summary.primaryStatusText)
    }
}
