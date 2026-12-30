package com.knotit.app.core.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Typography system for Knot It (结绳记).
 * - Serif ([FontFamily.Serif]) for narrative headings, hero greetings, day counts, card titles, widget inscriptions.
 * - Sans-Serif ([FontFamily.SansSerif]) with tabular figures (`tnum`) for calendar digits and aligned numerals.
 */
@Immutable
data class KnotTypography(
    val heroGreeting: TextStyle,
    val heroNarrative: TextStyle,
    val heroDayCount: TextStyle,
    val screenTitle: TextStyle,
    val cardTitle: TextStyle,
    val sectionTitle: TextStyle,
    val body: TextStyle,
    val bodySmall: TextStyle,
    val label: TextStyle,
    val calendarDigit: TextStyle,
    val calendarWeekday: TextStyle,
    val yearAnchorDigit: TextStyle,
    val caption: TextStyle,
)

val DefaultKnotTypography = KnotTypography(
    heroGreeting = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.2.sp,
    ),
    heroNarrative = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 25.sp,
        letterSpacing = 0.2.sp,
    ),
    heroDayCount = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 38.sp,
        lineHeight = 44.sp,
        fontFeatureSettings = "tnum",
    ),
    screenTitle = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.2.sp,
    ),
    cardTitle = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 17.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.1.sp,
    ),
    sectionTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    body = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp,
    ),
    label = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    calendarDigit = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum",
    ),
    calendarWeekday = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
    yearAnchorDigit = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 8.5.sp,
        lineHeight = 10.sp,
        fontFeatureSettings = "tnum",
    ),
    caption = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontFeatureSettings = "tnum",
    ),
)

internal fun KnotTypography.toMaterialTypography(): Typography = Typography(
    displaySmall = heroDayCount,
    headlineMedium = heroGreeting,
    headlineSmall = screenTitle,
    titleLarge = screenTitle,
    titleMedium = cardTitle,
    titleSmall = sectionTitle,
    bodyLarge = heroNarrative,
    bodyMedium = body,
    bodySmall = bodySmall,
    labelLarge = label,
    labelMedium = calendarDigit,
    labelSmall = caption,
)
