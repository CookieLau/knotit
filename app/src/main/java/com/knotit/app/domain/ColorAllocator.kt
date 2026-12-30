package com.knotit.app.domain

import kotlin.random.Random

object ColorAllocator {

    val PALETTE_KEYS: List<String> = (1..12).map { it.toString().padStart(2, '0') }

    /**
     * Picks a color key from the 12-color palette ("01".."12") with the minimum usage count.
     * Ties are broken randomly via [random] to avoid repetitive ordering while keeping low collision.
     */
    fun allocateNext(
        usedColorKeys: Collection<String>,
        random: Random = Random.Default
    ): String {
        val counts = PALETTE_KEYS.associateWith { 0 }.toMutableMap()
        for (key in usedColorKeys) {
            if (counts.containsKey(key)) {
                counts[key] = (counts[key] ?: 0) + 1
            }
        }
        val minCount = counts.values.minOrNull() ?: 0
        val leastUsed = PALETTE_KEYS.filter { (counts[it] ?: 0) == minCount }
        return leastUsed[random.nextInt(leastUsed.size)]
    }
}
