package com.knotit.app

import com.knotit.app.domain.ColorAllocator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ColorAllocatorTest {

    @Test
    fun paletteHas12KeysFrom01To12() {
        assertEquals(12, ColorAllocator.PALETTE_KEYS.size)
        assertEquals("01", ColorAllocator.PALETTE_KEYS.first())
        assertEquals("12", ColorAllocator.PALETTE_KEYS.last())
    }

    @Test
    fun allocatesOnlyRemainingUnusedColor() {
        val used = ColorAllocator.PALETTE_KEYS.filter { it != "07" }
        val next = ColorAllocator.allocateNext(used, Random(42))
        assertEquals("07", next)
    }

    @Test
    fun allocatesLeastUsedColorWhenAllUsedAtLeastOnce() {
        val used = ColorAllocator.PALETTE_KEYS + ColorAllocator.PALETTE_KEYS.filter { it != "11" }
        val next = ColorAllocator.allocateNext(used, Random(7))
        assertEquals("11", next)
    }

    @Test
    fun ignoresUnknownOrCustomHexKeysWhenCounting() {
        val used = listOf("#AABBCC", "01", "02", "03", "04", "05", "06", "07", "08", "09", "10", "12")
        val next = ColorAllocator.allocateNext(used, Random(1))
        assertEquals("11", next)
    }

    @Test
    fun emptyUsedReturnsValidPaletteKey() {
        val next = ColorAllocator.allocateNext(emptyList(), Random(99))
        assertTrue(next in ColorAllocator.PALETTE_KEYS)
    }

    @Test
    fun twelveSequentialAllocationsCoverEntirePaletteWithoutDuplicates() {
        val used = mutableListOf<String>()
        val rng = Random(2026)
        repeat(12) {
            val next = ColorAllocator.allocateNext(used, rng)
            used += next
        }
        assertEquals(12, used.toSet().size)
        assertEquals(ColorAllocator.PALETTE_KEYS.toSet(), used.toSet())
    }

    @Test
    fun twentyFourSequentialAllocationsDistributeColorsEvenly() {
        val used = mutableListOf<String>()
        val rng = Random(1337)
        repeat(24) {
            used += ColorAllocator.allocateNext(used, rng)
        }
        val counts = used.groupingBy { it }.eachCount()
        assertEquals(12, counts.size)
        assertTrue(counts.values.all { it == 2 })
    }
}
