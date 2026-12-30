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
    private val other = EventEntity(
        id = "life",
        name = "生活",
        colorKey = "05",
        cadenceType = CadenceType.PERIODIC.wireValue,
        createdAt = 103L,
        updatedAt = 103L
    )

    @Test
    fun rollupForParent_combinesDirectAndChildLogs_preservingActualColorsAndPendingFlag() {
        val events = listOf(fitness, chest, cardio, other)
        val logs = listOf(
            KnotLogEntity(
                id = "l1",
                eventId = "chest",
                occurredAt = 1000L,
                localDate = "2026-12-28",
                createdAt = 1000L,
                updatedAt = 1000L
            ),
            KnotLogEntity(
                id = "l2",
                eventId = "cardio",
                occurredAt = 2000L,
                localDate = "2026-12-28",
                createdAt = 2000L,
                updatedAt = 2000L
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
        assertEquals(listOf("03", "08"), day28.colorKeys)
        assertFalse(day28.hasPendingSubSelection)

        val day29 = rollup.getValue("2026-12-29")
        assertEquals(1, day29.count)
        assertEquals(listOf("01"), day29.colorKeys)
        assertTrue(day29.hasPendingSubSelection)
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
