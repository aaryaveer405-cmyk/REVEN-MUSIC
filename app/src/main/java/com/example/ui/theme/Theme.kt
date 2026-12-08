package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.domain.model.FontPreference
import com.example.domain.model.ThemePreference

private val RevenDarkColorScheme = darkColorScheme(
    primary = RevenAccentWhite,
    onPrimary = ObsidianBlack,
    primaryContainer = RevenAccentContainer,
    onPrimaryContainer = RevenAccentWhite,
    secondary = TextPrimary,
    onSecondary = ObsidianBlack,
    secondaryContainer = ObsidianSurfaceHighest,
    onSecondaryContainer = TextPrimary,
    tertiary = RevenAccentSilver,
    onTertiary = ObsidianBlack,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = Color(0xFF2B2B37),
    outline = ObsidianDivider,
    outlineVariant = Color(0xFF1D1D26),
    error = Color(0xFFE57373),
    onError = Color.Black,
)

private val RevenLightColorScheme = lightColorScheme(
    primary = LightTextPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE3E3EC),
    onPrimaryContainer = LightTextPrimary,
    secondary = LightTextPrimary,
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceElevated,
    onSecondaryContainer = LightTextPrimary,
    tertiary = Color(0xFF484852),
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = LightTextSecondary,
    outline = Color(0xFFDADAE3),
    outlineVariant = Color(0xFFE7E7EE),
)

val RevenShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun RevenTheme(
    themePreference: ThemePreference = ThemePreference.DARK_OBSIDIAN,
    fontPreference: FontPreference = FontPreference.INTER_EDITORIAL,
    content: @Composable () -> Unit,
) {
    val isDark = themePreference != ThemePreference.LIGHT_MINIMAL
    val colorScheme = when (themePreference) {
        ThemePreference.DARK_OBSIDIAN -> RevenDarkColorScheme
        ThemePreference.DARK_AMOLED -> RevenDarkColorScheme.copy(
            background = Color.Black,
            surface = Color(0xFF0A0A0D),
            surfaceContainerLowest = Color.Black,
        )
        ThemePreference.LIGHT_MINIMAL -> RevenLightColorScheme
    }

    val typography = when (fontPreference) {
        FontPreference.INTER_EDITORIAL -> buildRevenTypography(1f, useEditorialDisplay = true)
        FontPreference.INTER_PURE -> buildRevenTypography(1f, useEditorialDisplay = false)
        FontPreference.COMPACT -> buildRevenTypography(0.93f, useEditorialDisplay = true)
        FontPreference.LARGE -> buildRevenTypography(1.08f, useEditorialDisplay = true)
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !isDark
                isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        shapes = RevenShapes,
        content = content,
    )
}
