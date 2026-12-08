package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

val JakartaSansFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold),
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.Bold),
)

val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold),
)

val SpaceGroteskFontFamily = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.SemiBold),
    Font(R.font.space_grotesk, FontWeight.Bold),
)

fun buildRevenTypography(fontScaleMultiplier: Float = 1f, useEditorialDisplay: Boolean = true): Typography {
    val displayFamily = if (useEditorialDisplay) JakartaSansFontFamily else InterFontFamily
    val bodyFamily = if (useEditorialDisplay) JakartaSansFontFamily else InterFontFamily
    return Typography(
        displayLarge = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (42 * fontScaleMultiplier).sp,
            lineHeight = (48 * fontScaleMultiplier).sp,
            letterSpacing = (-1.2).sp,
        ),
        displayMedium = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (31 * fontScaleMultiplier).sp,
            lineHeight = (37 * fontScaleMultiplier).sp,
            letterSpacing = (-0.8).sp,
        ),
        headlineLarge = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (26 * fontScaleMultiplier).sp,
            lineHeight = (32 * fontScaleMultiplier).sp,
            letterSpacing = (-0.5).sp,
        ),
        headlineMedium = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (21 * fontScaleMultiplier).sp,
            lineHeight = (27 * fontScaleMultiplier).sp,
            letterSpacing = (-0.3).sp,
        ),
        headlineSmall = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (18 * fontScaleMultiplier).sp,
            lineHeight = (24 * fontScaleMultiplier).sp,
            letterSpacing = (-0.2).sp,
        ),
        titleLarge = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (17 * fontScaleMultiplier).sp,
            lineHeight = (22 * fontScaleMultiplier).sp,
            letterSpacing = (-0.15).sp,
        ),
        titleMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = (15 * fontScaleMultiplier).sp,
            lineHeight = (20 * fontScaleMultiplier).sp,
            letterSpacing = (-0.1).sp,
        ),
        titleSmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = (13 * fontScaleMultiplier).sp,
            lineHeight = (18 * fontScaleMultiplier).sp,
            letterSpacing = 0.sp,
        ),
        bodyLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (15 * fontScaleMultiplier).sp,
            lineHeight = (22 * fontScaleMultiplier).sp,
            letterSpacing = 0.sp,
        ),
        bodyMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (13 * fontScaleMultiplier).sp,
            lineHeight = (19 * fontScaleMultiplier).sp,
            letterSpacing = 0.1.sp,
        ),
        bodySmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (12 * fontScaleMultiplier).sp,
            lineHeight = (16 * fontScaleMultiplier).sp,
            letterSpacing = 0.15.sp,
        ),
        labelLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (13 * fontScaleMultiplier).sp,
            lineHeight = (18 * fontScaleMultiplier).sp,
            letterSpacing = 0.15.sp,
        ),
        labelMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = (11 * fontScaleMultiplier).sp,
            lineHeight = (15 * fontScaleMultiplier).sp,
            letterSpacing = 0.3.sp,
        ),
        labelSmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = (10 * fontScaleMultiplier).sp,
            lineHeight = (14 * fontScaleMultiplier).sp,
            letterSpacing = 0.4.sp,
        ),
    )
}
