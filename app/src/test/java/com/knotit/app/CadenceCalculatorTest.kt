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
        assertEquals("已连续 3 天", summary.primaryStatusText)
        assertFalse(summary.isDueForReminder)
    }

    @Test
    fun continuous_yesterdayStreakStillActive_andMultipleSameDayLogsDeduplicated() {
        val e = event(cadence = CadenceType.CONTINUOUS, thresholdDays = 3)
        val logs = listOf(
            log("1", localDate = "2026-12-29"),
            log("2", localDate = "2026-12-29"),
            log("3", localDate = "2026-12-28")
        )

        val summary = CadenceCalculator.calculate(e, logs, today = today)
        assertEquals(2, summary.currentStreak)
        assertEquals(1, summary.daysSinceLast)
        assertEquals("已连续 2 天", summary.primaryStatusText)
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
    fun continuous_reminderDisabled_neverDueEvenPastThreshold() {
        val e = event(cadence = CadenceType.CONTINUOUS, thresholdDays = 2, reminderEnabled = false)
        val logs = listOf(log("1", localDate = "2026-12-20"))

        val summary = CadenceCalculator.calculate(e, logs, today = today)
        assertEquals(10, summary.daysSinceLast)
        assertFalse(summary.isDueForReminder)
    }

    @Test
    fun continuous_futureDatedLogs_areIgnored() {
        val e = event(cadence = CadenceType.CONTINUOUS, thresholdDays = 2)
        val logs = listOf(log("1", localDate = "2027-01-05"))

        val summary = CadenceCalculator.calculate(e, logs, today = today)
        assertNull(summary.daysSinceLast)
        assertEquals(0, summary.currentStreak)
        assertEquals("尚未系结", summary.primaryStatusText)
    }

    @Test
    fun periodic_noLogs_usesDefaultPeriodWhenThresholdNull() {
        val e = event(name = "换滤芯", cadence = CadenceType.PERIODIC, thresholdDays = null)
        val summary = CadenceCalculator.calculate(e, emptyList(), today = today)
        assertNull(summary.daysSinceLast)
        assertEquals(7, summary.remainingDays)
        assertNull(summary.overdueDays)
        assertEquals("尚未系结", summary.primaryStatusText)
        assertFalse(summary.isDueForReminder)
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
        assertEquals(0, summary.remainingDays)
        assertEquals("已超期 5 天", summary.primaryStatusText)
        assertTrue(summary.isDueForReminder)
    }

    @Test
    fun noneAndLegacyObservation_neverReminds_andUsesNeutralLastTimeCopy() {
        val e = event(name = "换猫砂", cadence = CadenceType.NONE, reminderEnabled = true)
        val todaySummary = CadenceCalculator.calculate(e, listOf(log("1", localDate = today.toString())), today = today)
        assertEquals(0, todaySummary.daysSinceLast)
        assertEquals("今日已系", todaySummary.primaryStatusText)
        assertFalse(todaySummary.isDueForReminder)

        val pastSummary = CadenceCalculator.calculate(e, listOf(log("1", localDate = today.minusDays(5).toString())), today = today)
        assertEquals(5, pastSummary.daysSinceLast)
        assertEquals("距上次 5 天", pastSummary.primaryStatusText)
        assertFalse(pastSummary.primaryStatusText.contains("平安"))
        assertFalse(pastSummary.isDueForReminder)

        val legacyObs = event(name = "皮肤过敏", cadence = CadenceType.OBSERVATION, reminderEnabled = true)
        val obsSummary = CadenceCalculator.calculate(
            legacyObs,
            listOf(log("1", localDate = today.minusDays(45).toString())),
            today = today
        )
        assertEquals(CadenceType.NONE, obsSummary.effectiveCadence)
        assertEquals(45, obsSummary.daysSinceLast)
        assertEquals("距上次 45 天", obsSummary.primaryStatusText)
        assertNull(obsSummary.peacefulMilestoneDays)
        assertFalse(obsSummary.isDueForReminder)

        val noLogs = CadenceCalculator.calculate(e, emptyList(), today = today)
        assertNull(noLogs.daysSinceLast)
        assertEquals("尚未系结", noLogs.primaryStatusText)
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
        assertFalse(summary.isDueForReminder)
    }

    @Test
    fun anniversary_monthDayOnly_andTodayAndLeapYearAndInvalidAnchor() {
        val mmDdToday = event(
            name = "生日",
            cadence = CadenceType.ANNIVERSARY,
            anchorDate = "12-30",
            remindAdvanceDays = 0,
            reminderEnabled = true
        )
        val todaySummary = CadenceCalculator.calculate(mmDdToday, emptyList(), today = today)
        assertNull(todaySummary.daysSinceAnchor)
        assertEquals(0, todaySummary.daysUntilNextAnniversary)
        assertEquals("今日纪念日", todaySummary.primaryStatusText)
        assertFalse(todaySummary.isDueForReminder)

        // Feb 29 on a non-leap year (2026) resolves to Feb 28
        val leapEvent = event(
            name = "闰日",
            cadence = CadenceType.ANNIVERSARY,
            anchorDate = "2024-02-29",
            remindAdvanceDays = 3,
            reminderEnabled = true
        )
        val leapSummary = CadenceCalculator.calculate(
            leapEvent,
            emptyList(),
            today = LocalDate.of(2026, 2, 26)
        )
        assertEquals(2, leapSummary.daysUntilNextAnniversary)
        assertFalse(leapSummary.isDueForReminder)

        // Missing or malformed anchor date
        val invalidEvent = event(
            name = "未设日期",
            cadence = CadenceType.ANNIVERSARY,
            anchorDate = "invalid-date",
            reminderEnabled = true
        )
        val invalidSummary = CadenceCalculator.calculate(invalidEvent, emptyList(), today = today)
        assertEquals("未设置纪念日", invalidSummary.primaryStatusText)
        assertFalse(invalidSummary.isDueForReminder)
    }

    @Test
    fun inherit_childResolvesToParentCadence_andFallsBackToContinuousWithoutParent() {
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
        assertEquals("今日到期", summary.primaryStatusText)

        val orphanSummary = CadenceCalculator.calculate(child, logs, parent = null, today = today)
        assertEquals(CadenceType.NONE, orphanSummary.effectiveCadence)
        assertEquals("距上次 14 天", orphanSummary.primaryStatusText)
    }

    @Test
    fun cadenceType_fromString_andNaturalDisplayName() {
        assertEquals(CadenceType.PERIODIC, CadenceType.fromString("periodic"))
        assertEquals(CadenceType.NONE, CadenceType.fromString("unknown"))
        assertEquals(CadenceType.NONE, CadenceType.fromString(null))
        assertTrue(CadenceType.CONTINUOUS.supportsReminder)
        assertTrue(CadenceType.PERIODIC.supportsReminder)
        assertFalse(CadenceType.NONE.supportsReminder)
        assertFalse(CadenceType.OBSERVATION.supportsReminder)
        assertFalse(CadenceType.ANNIVERSARY.supportsReminder)
        assertFalse(CadenceType.INHERIT.displayNameZh.contains("一级"))
        assertFalse(CadenceType.INHERIT.displayNameZh.contains("二级"))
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
