package com.knotit.app

import com.knotit.app.data.local.EventEntity
import com.knotit.app.data.local.KnotLogEntity
import com.knotit.app.domain.CadenceType
import com.knotit.app.domain.RollupAggregator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RollupAggregatorTest {

    private val fitness = EventEntity(
        id = "fitness",
        name = "健身",
        colorKey = "01",
        cadenceType = CadenceType.CONTINUOUS.wireValue,
        createdAt = 100L,
        updatedAt = 100L
    )
    private val chest = EventEntity(
        id = "chest",
        parentId = "fitness",
        name = "胸部训练",
        colorKey = "03",
        cadenceType = CadenceType.INHERIT.wireValue,
        createdAt = 101L,
        updatedAt = 101L
    )
    private val cardio = EventEntity(
        id = "cardio",
        parentId = "fitness",
        name = "有氧跑步",
        colorKey = "08",
        cadenceType = CadenceType.INHERIT.wireValue,
        createdAt = 102L,
        updatedAt = 102L
    )
    private val deletedChild = EventEntity(
        id = "deleted_child",
        parentId = "fitness",
        name = "已删子项",
        colorKey = "09",
        cadenceType = CadenceType.INHERIT.wireValue,
        createdAt = 103L,
        updatedAt = 103L,
        deletedAt = 500L
    )
    private val other = EventEntity(
        id = "life",
        name = "生活",
        colorKey = "05",
        cadenceType = CadenceType.PERIODIC.wireValue,
        createdAt = 104L,
        updatedAt = 104L
    )

    @Test
    fun rollupForParent_combinesDirectAndChildLogs_preservingActualColorsAndPendingFlag() {
        val events = listOf(fitness, chest, cardio, other)
        val logs = listOf(
            KnotLogEntity(
                id = "l2",
                eventId = "cardio",
                occurredAt = 2000L,
                localDate = "2026-12-28",
                createdAt = 2000L,
                updatedAt = 2000L
            ),
            KnotLogEntity(
                id = "l1",
                eventId = "chest",
                occurredAt = 1000L,
                localDate = "2026-12-28",
                createdAt = 1000L,
                updatedAt = 1000L
            ),
            KnotLogEntity(
                id = "l3",
                eventId = "fitness",
                occurredAt = 3000L,
                localDate = "2026-12-29",
                pendingSubSelection = true,
                createdAt = 3000L,
                updatedAt = 3000L
            ),
            KnotLogEntity(
                id = "l4",
                eventId = "life",
                occurredAt = 4000L,
                localDate = "2026-12-29",
                createdAt = 4000L,
                updatedAt = 4000L
            )
        )

        val rollup = RollupAggregator.rollupForParent("fitness", events, logs)
        assertEquals(2, rollup.size)

        val day28 = rollup.getValue("2026-12-28")
        assertEquals(2, day28.count)
        assertEquals(2, day28.visualTier)
        // Sorted chronologically by occurredAt: l1 (chest: 03) before l2 (cardio: 08)
        assertEquals(listOf("03", "08"), day28.colorKeys)
        assertEquals(listOf("l1", "l2"), day28.knots.map { it.logId })
        assertFalse(day28.hasPendingSubSelection)

        val day29 = rollup.getValue("2026-12-29")
        assertEquals(1, day29.count)
        assertEquals(listOf("01"), day29.colorKeys)
        assertTrue(day29.hasPendingSubSelection)
    }

    @Test
    fun rollupForSingleEvent_isolatesSpecificEventAndExcludesSoftDeletedLogs() {
        val events = listOf(fitness, chest, cardio)
        val logs = listOf(
            KnotLogEntity(
                id = "l1",
                eventId = "chest",
                occurredAt = 1000L,
                localDate = "2026-12-28",
                note = "推举",
                createdAt = 1000L,
                updatedAt = 1000L
            ),
            KnotLogEntity(
                id = "l2",
                eventId = "chest",
                occurredAt = 2000L,
                localDate = "2026-12-28",
                deletedAt = 3000L,
                createdAt = 2000L,
                updatedAt = 3000L
            ),
            KnotLogEntity(
                id = "l3",
                eventId = "cardio",
                occurredAt = 3000L,
                localDate = "2026-12-28",
                createdAt = 3000L,
                updatedAt = 3000L
            )
        )

        val rollup = RollupAggregator.rollupForSingleEvent("chest", events, logs)
        assertEquals(1, rollup.size)
        val day = rollup.getValue("2026-12-28")
        assertEquals(1, day.count)
        assertEquals("l1", day.knots.single().logId)
        assertEquals("推举", day.knots.single().note)
        assertEquals("fitness", day.knots.single().parentEventId)
    }

    @Test
    fun logsForParentCategory_excludesDeletedChildrenAndDeletedLogs() {
        val events = listOf(fitness, chest, deletedChild, other)
        val logs = listOf(
            KnotLogEntity(id = "parentLog", eventId = "fitness", occurredAt = 1000L, localDate = "2026-12-28", createdAt = 1000L, updatedAt = 1000L),
            KnotLogEntity(id = "childLog", eventId = "chest", occurredAt = 2000L, localDate = "2026-12-28", createdAt = 2000L, updatedAt = 2000L),
            KnotLogEntity(id = "deletedChildLog", eventId = "deleted_child", occurredAt = 3000L, localDate = "2026-12-28", createdAt = 3000L, updatedAt = 3000L),
            KnotLogEntity(id = "softDeletedLog", eventId = "chest", occurredAt = 4000L, localDate = "2026-12-28", createdAt = 4000L, updatedAt = 4000L, deletedAt = 5000L),
            KnotLogEntity(id = "otherLog", eventId = "life", occurredAt = 5000L, localDate = "2026-12-28", createdAt = 5000L, updatedAt = 5000L)
        )

        val categoryLogs = RollupAggregator.logsForParentCategory("fitness", events, logs)
        assertEquals(setOf("parentLog", "childLog"), categoryLogs.map { it.id }.toSet())
    }

    @Test
    fun visualTier_capsAtThreeEvenWhenMoreThanThreeKnots() {
        val events = listOf(fitness, chest)
        val logs = (1..5).map { idx ->
            KnotLogEntity(
                id = "l$idx",
                eventId = "chest",
                occurredAt = idx * 1000L,
                localDate = "2026-12-30",
                createdAt = idx * 1000L,
                updatedAt = idx * 1000L
            )
        }

        val rollup = RollupAggregator.rollupForParent("fitness", events, logs)
        val day = rollup.getValue("2026-12-30")
        assertEquals(5, day.count)
        assertEquals(3, day.visualTier)
    }
}
