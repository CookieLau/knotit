package com.knotit.app.core.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * Dual-theme color tokens for Knot It (结绳记).
 * Light: 宣纸晨光 (Xuan Paper Morning Light)
 * Dark: 烛光夜读 (Candlelight Night Reading)
 *
 * Strictly avoids pure black (#000000), cold dark blue-black, and neon colors.
 */
@Immutable
data class KnotColors(
    val isDark: Boolean,
    val bgPrimary: Color,
    val bgHeroTop: Color,
    val surfaceCard: Color,
    val surfaceSheet: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val ropeBase: Color,
    val ropeHighlight: Color,
    val cardHairline: Color,
    val scrim: Color,
    val sealRed: Color,
)

val LightKnotColors = KnotColors(
    isDark = false,
    bgPrimary = Color(0xFFF7F4EC),
    bgHeroTop = Color(0xFFEFE9DA),
    surfaceCard = Color(0xFFEFECE3),
    surfaceSheet = Color(0xFFFAF8F2),
    textPrimary = Color(0xFF2C2A27),
    textSecondary = Color(0xFF6E685F),
    textMuted = Color(0xFFA39C91),
    ropeBase = Color(0xFFCEC4B4),
    ropeHighlight = Color(0xFFDFD7C9),
    cardHairline = Color(0xFF2C2A27).copy(alpha = 0.04f),
    scrim = Color(0xFF221F1B).copy(alpha = 0.36f),
    sealRed = Color(0xFFB5654D),
)

val DarkKnotColors = KnotColors(
    isDark = true,
    bgPrimary = Color(0xFF221F1B),
    bgHeroTop = Color(0xFF2B2620),
    surfaceCard = Color(0xFF2C2823),
    surfaceSheet = Color(0xFF35302A),
    textPrimary = Color(0xFFEAE4D7),
    textSecondary = Color(0xFFA39B8E),
    textMuted = Color(0xFF6E675D),
    ropeBase = Color(0xFF5C5347),
    ropeHighlight = Color(0xFF706658),
    cardHairline = Color(0xFFEAE4D7).copy(alpha = 0.04f),
    scrim = Color(0xFF171411).copy(alpha = 0.56f),
    sealRed = Color(0xFFCC7A62),
)

@Immutable
data class KnotPaletteEntry(
    val key: String,
    val name: String,
    val lightColor: Color,
    val darkColor: Color,
) {
    fun color(isDark: Boolean): Color = if (isDark) darkColor else lightColor
}

/**
 * 12-color Oriental Mineral & Botanical Event Palette (DESIGN_SYSTEM.md §2.2).
 */
object KnotPalette {

    val entries: List<KnotPaletteEntry> = listOf(
        KnotPaletteEntry(
            key = "01",
            name = "赭石",
            lightColor = Color(0xFFB5654D),
            darkColor = Color(0xFFCC7A62),
        ),
        KnotPaletteEntry(
            key = "02",
            name = "竹青",
            lightColor = Color(0xFF6B8E78),
            darkColor = Color(0xFF81A68E),
        ),
        KnotPaletteEntry(
            key = "03",
            name = "靛青",
            lightColor = Color(0xFF4E6E8E),
            darkColor = Color(0xFF6889AA),
        ),
        KnotPaletteEntry(
            key = "04",
            name = "胭脂",
            lightColor = Color(0xFFB85D6F),
            darkColor = Color(0xFFCF7486),
        ),
        KnotPaletteEntry(
            key = "05",
            name = "姜黄",
            lightColor = Color(0xFFC49345),
            darkColor = Color(0xFFD9AA5B),
        ),
        KnotPaletteEntry(
            key = "06",
            name = "藕荷",
            lightColor = Color(0xFF96768A),
            darkColor = Color(0xFFB08FA4),
        ),
        KnotPaletteEntry(
            key = "07",
            name = "松花",
            lightColor = Color(0xFF8A9A64),
            darkColor = Color(0xFFA1B27A),
        ),
        KnotPaletteEntry(
            key = "08",
            name = "黛蓝",
            lightColor = Color(0xFF556178),
            darkColor = Color(0xFF73819C),
        ),
        KnotPaletteEntry(
            key = "09",
            name = "珊瑚朱",
            lightColor = Color(0xFFC46D5E),
            darkColor = Color(0xFFDB8475),
        ),
        KnotPaletteEntry(
            key = "10",
            name = "苍绿",
            lightColor = Color(0xFF537A74),
            darkColor = Color(0xFF6B968F),
        ),
        KnotPaletteEntry(
            key = "11",
            name = "茶褐",
            lightColor = Color(0xFF8C6D53),
            darkColor = Color(0xFFA6866A),
        ),
        KnotPaletteEntry(
            key = "12",
            name = "秋香",
            lightColor = Color(0xFFA68B56),
            darkColor = Color(0xFFBFA46E),
        ),
    )

    private val entryByKey: Map<String, KnotPaletteEntry> = entries.associateBy { it.key }

    fun entryFor(key: String): KnotPaletteEntry? = entryByKey[key]

    /**
     * Resolves a palette key ("01".."12") or custom hex ("#RRGGBB" / "#AARRGGBB")
     * to a Compose [Color] calibrated for the active theme.
     */
    fun colorFor(key: String, isDark: Boolean): Color {
        entryByKey[key]?.let { return it.color(isDark) }
        parseHexColorOrNull(key)?.let { return it }
        return entries.first().color(isDark)
    }

    /**
     * Resolves a palette key or custom hex to an ARGB Int for Android Canvas / Glance widgets.
     */
    fun colorIntFor(key: String, isDark: Boolean): Int = colorFor(key, isDark).toArgb()

    /**
     * Returns a palette key with the lowest usage count in [usedKeys].
     */
    fun leastUsedKey(usedKeys: Collection<String>): String {
        val counts = usedKeys.groupingBy { it }.eachCount()
        val minCount = entries.minOf { counts[it.key] ?: 0 }
        val candidates = entries.filter { (counts[it.key] ?: 0) == minCount }
        return candidates.random().key
    }

    private fun parseHexColorOrNull(raw: String): Color? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("#")) return null
        val hex = trimmed.substring(1)
        val parsed = hex.toLongOrNull(16) ?: return null
        return when (hex.length) {
            6 -> Color(0xFF000000L or parsed)
            8 -> Color(parsed)
            else -> null
        }
    }
}
