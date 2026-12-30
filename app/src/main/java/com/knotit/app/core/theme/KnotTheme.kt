package com.knotit.app.core.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

val LocalKnotColors = staticCompositionLocalOf { LightKnotColors }
val LocalKnotTypography = staticCompositionLocalOf { DefaultKnotTypography }

object KnotTheme {
    val colors: KnotColors
        @Composable
        @ReadOnlyComposable
        get() = LocalKnotColors.current

    val typography: KnotTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalKnotTypography.current
}

@Composable
fun KnotTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val knotColors = if (darkTheme) DarkKnotColors else LightKnotColors
    val knotTypography = DefaultKnotTypography

    val materialColorScheme = if (darkTheme) {
        darkColorScheme(
            primary = knotColors.sealRed,
            onPrimary = knotColors.bgPrimary,
            primaryContainer = knotColors.surfaceSheet,
            onPrimaryContainer = knotColors.textPrimary,
            secondary = KnotPalette.entries[1].darkColor,
            onSecondary = knotColors.bgPrimary,
            secondaryContainer = knotColors.surfaceCard,
            onSecondaryContainer = knotColors.textPrimary,
            tertiary = KnotPalette.entries[2].darkColor,
            onTertiary = knotColors.bgPrimary,
            background = knotColors.bgPrimary,
            onBackground = knotColors.textPrimary,
            surface = knotColors.bgPrimary,
            onSurface = knotColors.textPrimary,
            surfaceVariant = knotColors.surfaceCard,
            onSurfaceVariant = knotColors.textSecondary,
            surfaceContainerLowest = knotColors.bgPrimary,
            surfaceContainerLow = knotColors.bgHeroTop,
            surfaceContainer = knotColors.surfaceCard,
            surfaceContainerHigh = knotColors.surfaceSheet,
            surfaceContainerHighest = knotColors.surfaceSheet,
            outline = knotColors.ropeBase,
            outlineVariant = knotColors.cardHairline,
            scrim = knotColors.scrim,
        )
    } else {
        lightColorScheme(
            primary = knotColors.sealRed,
            onPrimary = knotColors.surfaceSheet,
            primaryContainer = knotColors.surfaceCard,
            onPrimaryContainer = knotColors.textPrimary,
            secondary = KnotPalette.entries[1].lightColor,
            onSecondary = knotColors.surfaceSheet,
            secondaryContainer = knotColors.surfaceCard,
            onSecondaryContainer = knotColors.textPrimary,
            tertiary = KnotPalette.entries[2].lightColor,
            onTertiary = knotColors.surfaceSheet,
            background = knotColors.bgPrimary,
            onBackground = knotColors.textPrimary,
            surface = knotColors.bgPrimary,
            onSurface = knotColors.textPrimary,
            surfaceVariant = knotColors.surfaceCard,
            onSurfaceVariant = knotColors.textSecondary,
            surfaceContainerLowest = knotColors.surfaceSheet,
            surfaceContainerLow = knotColors.bgPrimary,
            surfaceContainer = knotColors.surfaceCard,
            surfaceContainerHigh = knotColors.bgHeroTop,
            surfaceContainerHighest = knotColors.surfaceCard,
            outline = knotColors.ropeBase,
            outlineVariant = knotColors.cardHairline,
            scrim = knotColors.scrim,
        )
    }

    CompositionLocalProvider(
        LocalKnotColors provides knotColors,
        LocalKnotTypography provides knotTypography,
    ) {
        MaterialTheme(
            colorScheme = materialColorScheme,
            typography = knotTypography.toMaterialTypography(),
            content = content,
        )
    }
}
