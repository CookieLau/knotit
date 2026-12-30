package com.knotit.app

import com.knotit.app.data.local.EventEntity
import com.knotit.app.data.local.KnotLogEntity
import com.knotit.app.domain.CadenceType
import com.knotit.app.domain.NarrativeEngine
import com.knotit.app.domain.NarrativePriority
import com.knotit.app.domain.NarrativePrompt
import org.junit.Assert.assertEquals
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
    fun emptyState_returnsWarmWelcomePrompt() {
        val prompts = NarrativeEngine.generatePrompts(
            displayName = "旅人",
            allEvents = emptyList(),
            allLogs = emptyList(),
            today = today
        )
        assertEquals(1, prompts.size)
        val welcome = prompts.single() as NarrativePrompt.Welcome
        assertEquals("欢迎回来，旅人 · 时光绳上已系下 0 个结。", welcome.message)
    }
}
