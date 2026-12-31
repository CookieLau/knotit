package com.knotit.app

import com.knotit.app.data.local.EventEntity
import com.knotit.app.data.local.KnotLogEntity
import com.knotit.app.domain.CadenceType
import com.knotit.app.domain.NarrativeEngine
import com.knotit.app.domain.NarrativePriority
import com.knotit.app.domain.NarrativePrompt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class NarrativeEngineTest {

    private val today = LocalDate.of(2026, 12, 30)

    @Test
    fun prioritizesP0PendingSubSelectionBeforeP1P2P3() {
        val fitness = EventEntity(
            id = "fitness",
            name = "健身",
            colorKey = "01",
            cadenceType = CadenceType.CONTINUOUS.wireValue,
            thresholdDays = 2,
            reminderEnabled = true,
            createdAt = 100L,
            updatedAt = 100L
        )
        val chest = EventEntity(
            id = "chest",
            parentId = "fitness",
            name = "胸部训练",
            colorKey = "02",
            cadenceType = CadenceType.INHERIT.wireValue,
            createdAt = 101L,
            updatedAt = 101L
        )
        val catLitter = EventEntity(
            id = "cat",
            name = "换猫砂",
            colorKey = "04",
            cadenceType = CadenceType.PERIODIC.wireValue,
            thresholdDays = 30,
            reminderEnabled = true,
            createdAt = 102L,
            updatedAt = 102L
        )
        val allergy = EventEntity(
            id = "allergy",
            name = "皮肤过敏",
            colorKey = "06",
            cadenceType = CadenceType.OBSERVATION.wireValue,
            createdAt = 103L,
            updatedAt = 103L
        )

        val logs = listOf(
            KnotLogEntity(
                id = "pendingLog",
                eventId = "fitness",
                occurredAt = 5000L,
                localDate = today.toString(),
                pendingSubSelection = true,
                createdAt = 5000L,
                updatedAt = 5000L
            ),
            KnotLogEntity(
                id = "catLog",
                eventId = "cat",
                occurredAt = 2000L,
                localDate = today.minusDays(30).toString(),
                createdAt = 2000L,
                updatedAt = 2000L
            ),
            KnotLogEntity(
                id = "allergyLog",
                eventId = "allergy",
                occurredAt = 1000L,
                localDate = today.minusDays(60).toString(),
                createdAt = 1000L,
                updatedAt = 1000L
            )
        )

        val prompts = NarrativeEngine.generatePrompts(
            displayName = "子墨",
            allEvents = listOf(fitness, chest, catLitter, allergy),
            allLogs = logs,
            today = today
        )

        assertTrue(prompts.size >= 4)
        assertEquals(NarrativePriority.P0_PENDING_SUB_SELECTION, prompts[0].priority)
        val p0 = prompts[0] as NarrativePrompt.PendingSubSelection
        assertEquals("pendingLog", p0.logId)
        assertEquals("fitness", p0.parentEvent.id)
        assertEquals(listOf("chest"), p0.childOptions.map { it.id })
        assertTrue(p0.message.contains("健身"))

        assertEquals(NarrativePriority.P1_REMINDER_DUE, prompts[1].priority)
        assertTrue(prompts[1].message.contains("换猫砂"))

        assertEquals(NarrativePriority.P2_MILESTONE, prompts[2].priority)
        assertTrue(prompts[2].message.contains("皮肤过敏"))
        assertTrue(prompts[2].message.contains("60"))

        assertEquals(NarrativePriority.P3_WELCOME, prompts.last().priority)
        assertTrue(prompts.last().message.contains("子墨"))
        assertTrue(prompts.last().message.contains("3"))
    }

    @Test
    fun emptyState_andBlankDisplayNameFallbackToTraveler() {
        val prompts = NarrativeEngine.generatePrompts(
            displayName = "   ",
            allEvents = emptyList(),
            allLogs = emptyList(),
            today = today
        )
        assertEquals(1, prompts.size)
        val welcome = prompts.single() as NarrativePrompt.Welcome
        assertEquals("旅人", welcome.displayName)
        assertEquals("欢迎回来，旅人 · 时光绳上已系下 0 个结。", welcome.message)
    }

    @Test
    fun totalKnotMilestones_emittedAtTensUnder100AndHundredsAbove() {
        val event = EventEntity(
            id = "e1",
            name = "阅读",
            colorKey = "01",
            cadenceType = CadenceType.CONTINUOUS.wireValue,
            reminderEnabled = false,
            createdAt = 100L,
            updatedAt = 100L
        )
        fun makeLogs(n: Int) = (1..n).map { i ->
            KnotLogEntity(
                id = "l$i",
                eventId = "e1",
                occurredAt = i * 1000L,
                localDate = today.toString(),
                createdAt = i * 1000L,
                updatedAt = i * 1000L
            )
        }

        val at10 = NarrativeEngine.generatePrompts("旅人", listOf(event), makeLogs(10), today)
        assertTrue(at10.any { it is NarrativePrompt.Milestone && it.milestoneValue == 10 })

        val at15 = NarrativeEngine.generatePrompts("旅人", listOf(event), makeLogs(15), today)
        assertFalse(at15.any { it is NarrativePrompt.Milestone })

        val at100 = NarrativeEngine.generatePrompts("旅人", listOf(event), makeLogs(100), today)
        assertTrue(at100.any { it is NarrativePrompt.Milestone && it.milestoneValue == 100 })

        val at150 = NarrativeEngine.generatePrompts("旅人", listOf(event), makeLogs(150), today)
        assertFalse(at150.any { it is NarrativePrompt.Milestone })
    }

    @Test
    fun continuousGapAndAnniversaryReminders_generateExpectedNaturalPrompts() {
        val reading = EventEntity(
            id = "reading",
            name = "读书",
            colorKey = "01",
            cadenceType = CadenceType.CONTINUOUS.wireValue,
            thresholdDays = 3,
            reminderEnabled = true,
            createdAt = 100L,
            updatedAt = 100L
        )
        val anniversaryToday = EventEntity(
            id = "anniv_today",
            name = "结婚纪念日",
            colorKey = "02",
            cadenceType = CadenceType.ANNIVERSARY.wireValue,
            anchorDate = "2020-12-30",
            remindAdvanceDays = 3,
            reminderEnabled = true,
            createdAt = 101L,
            updatedAt = 101L
        )
        val anniversarySoon = EventEntity(
            id = "anniv_soon",
            name = "妈妈生日",
            colorKey = "03",
            cadenceType = CadenceType.ANNIVERSARY.wireValue,
            anchorDate = "01-01",
            remindAdvanceDays = 3,
            reminderEnabled = true,
            createdAt = 102L,
            updatedAt = 102L
        )

        val logs = listOf(
            KnotLogEntity(
                id = "r1",
                eventId = "reading",
                occurredAt = 1000L,
                localDate = today.minusDays(4).toString(),
                createdAt = 1000L,
                updatedAt = 1000L
            )
        )

        val prompts = NarrativeEngine.generatePrompts(
            displayName = "阿青",
            allEvents = listOf(reading, anniversaryToday, anniversarySoon),
            allLogs = logs,
            today = today
        )

        val reminders = prompts.filterIsInstance<NarrativePrompt.ReminderDue>()
        assertEquals(3, reminders.size)
        assertTrue(reminders.any { it.event.id == "reading" && it.message.contains("空了 4 天") })
        assertTrue(reminders.any { it.event.id == "anniv_today" && it.message.contains("今天是「结婚纪念日」") })
        assertTrue(reminders.any { it.event.id == "anniv_soon" && it.message.contains("还有 2 天") })
    }

    @Test
    fun pendingSubSelectionWithoutActiveChildren_isSkipped() {
        val soloParent = EventEntity(
            id = "solo",
            name = "冥想",
            colorKey = "01",
            cadenceType = CadenceType.CONTINUOUS.wireValue,
            reminderEnabled = false,
            createdAt = 100L,
            updatedAt = 100L
        )
        val pendingLog = KnotLogEntity(
            id = "p1",
            eventId = "solo",
            occurredAt = 1000L,
            localDate = today.toString(),
            pendingSubSelection = true,
            createdAt = 1000L,
            updatedAt = 1000L
        )

        val prompts = NarrativeEngine.generatePrompts("旅人", listOf(soloParent), listOf(pendingLog), today)
        assertFalse(prompts.any { it is NarrativePrompt.PendingSubSelection })
    }
}
