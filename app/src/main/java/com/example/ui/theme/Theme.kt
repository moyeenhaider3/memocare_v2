package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class MemoCareThemeMode(val prefValue: String, val label: String) {
    WARM_LIGHT("warm_light", "Warm Light"),
    WARM_NIGHT("warm_night", "Warm Night"),
    HIGH_CONTRAST("high_contrast", "High Contrast");

    companion object {
        fun fromPref(value: String?, legacyHighContrast: Boolean = false): MemoCareThemeMode {
            return when (value) {
                WARM_NIGHT.prefValue -> WARM_NIGHT
                HIGH_CONTRAST.prefValue -> HIGH_CONTRAST
                WARM_LIGHT.prefValue -> WARM_LIGHT
                else -> if (legacyHighContrast) HIGH_CONTRAST else WARM_LIGHT
            }
        }
    }
}

@Immutable
data class MemoCareColors(
    val cardBorder: Color,
    val borderWidth: Dp,
    val done: Color,
    val doneContainer: Color,
    val onDoneContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val skipped: Color,
    val skippedContainer: Color,
    val subtleText: Color,
    val isDark: Boolean,
    val isHighContrast: Boolean
)

val LocalMemoCareColors = staticCompositionLocalOf {
    MemoCareColors(
        cardBorder = WarmOutline,
        borderWidth = 1.dp,
        done = GentleSage,
        doneContainer = PaleSage,
        onDoneContainer = OnPaleSage,
        warning = WarmTerracotta,
        warningContainer = WarmAmberBg,
        onWarningContainer = OnWarmAmber,
        skipped = CalmCrimson,
        skippedContainer = SoftCrimsonBg,
        subtleText = WarmMutedInk,
        isDark = false,
        isHighContrast = false
    )
}

val LocalFontScale = staticCompositionLocalOf { 1.0f }

private val WarmLightColorScheme = lightColorScheme(
    primary = DeepCalmTeal,
    onPrimary = Color.White,
    primaryContainer = SoftMistTeal,
    onPrimaryContainer = OnMistTeal,
    secondary = GentleSage,
    onSecondary = Color.White,
    secondaryContainer = PaleSage,
    onSecondaryContainer = OnPaleSage,
    tertiary = WarmTerracotta,
    onTertiary = Color.White,
    tertiaryContainer = WarmAmberBg,
    onTertiaryContainer = OnWarmAmber,
    error = CalmCrimson,
    onError = Color.White,
    errorContainer = SoftCrimsonBg,
    onErrorContainer = CalmCrimson,
    background = WarmCreamBg,
    onBackground = WarmCharcoal,
    surface = WarmSurface,
    onSurface = WarmCharcoal,
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = WarmMutedInk,
    outline = WarmOutline
)

private val WarmNightColorScheme = darkColorScheme(
    primary = NightTeal,
    onPrimary = Color(0xFF062527),
    primaryContainer = NightTealContainer,
    onPrimaryContainer = NightOnTealContainer,
    secondary = NightSage,
    onSecondary = Color(0xFF0A2918),
    secondaryContainer = NightSageContainer,
    onSecondaryContainer = NightSage,
    tertiary = NightTerracotta,
    onTertiary = Color(0xFF331808),
    tertiaryContainer = NightAmberBg,
    onTertiaryContainer = NightTerracotta,
    error = NightCrimson,
    onError = Color(0xFF3A0E0B),
    errorContainer = NightCrimsonBg,
    onErrorContainer = NightCrimson,
    background = NightBg,
    onBackground = NightIvory,
    surface = NightSurface,
    onSurface = NightIvory,
    surfaceVariant = NightSurfaceVariant,
    onSurfaceVariant = NightMuted,
    outline = NightOutline
)

private val HighContrastColorScheme = lightColorScheme(
    primary = HcBlack,
    onPrimary = Color.White,
    primaryContainer = HcSurfaceVariant,
    onPrimaryContainer = HcBlack,
    secondary = HcDone,
    onSecondary = Color.White,
    secondaryContainer = HcDoneBg,
    onSecondaryContainer = HcBlack,
    tertiary = HcAmber,
    onTertiary = Color.White,
    tertiaryContainer = HcAmberBg,
    onTertiaryContainer = HcBlack,
    error = HcError,
    onError = Color.White,
    errorContainer = HcErrorBg,
    onErrorContainer = HcBlack,
    background = HcBg,
    onBackground = HcBlack,
    surface = HcSurface,
    onSurface = HcBlack,
    surfaceVariant = HcSurfaceVariant,
    onSurfaceVariant = HcBlack,
    outline = HcBlack
)

fun fontScaleForPref(textSizePref: String): Float = when (textSizePref) {
    "Large" -> 1.15f
    "Extra Large" -> 1.30f
    else -> 1.0f
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun MyApplicationTheme(
    themeMode: MemoCareThemeMode = MemoCareThemeMode.WARM_LIGHT,
    textSizePref: String = "Medium",
    forceDarkSystemBars: Boolean = false,
    content: @Composable () -> Unit
) {
    val scale = fontScaleForPref(textSizePref)

    val colorScheme = when (themeMode) {
        MemoCareThemeMode.WARM_LIGHT -> WarmLightColorScheme
        MemoCareThemeMode.WARM_NIGHT -> WarmNightColorScheme
        MemoCareThemeMode.HIGH_CONTRAST -> HighContrastColorScheme
    }

    val extended = when (themeMode) {
        MemoCareThemeMode.WARM_LIGHT -> MemoCareColors(
            cardBorder = WarmOutline,
            borderWidth = 1.dp,
            done = GentleSage,
            doneContainer = PaleSage,
            onDoneContainer = OnPaleSage,
            warning = WarmTerracotta,
            warningContainer = WarmAmberBg,
            onWarningContainer = OnWarmAmber,
            skipped = CalmCrimson,
            skippedContainer = SoftCrimsonBg,
            subtleText = WarmMutedInk,
            isDark = false,
            isHighContrast = false
        )
        MemoCareThemeMode.WARM_NIGHT -> MemoCareColors(
            cardBorder = NightOutline,
            borderWidth = 1.dp,
            done = NightSage,
            doneContainer = NightSageContainer,
            onDoneContainer = NightSage,
            warning = NightTerracotta,
            warningContainer = NightAmberBg,
            onWarningContainer = NightTerracotta,
            skipped = NightCrimson,
            skippedContainer = NightCrimsonBg,
            subtleText = NightMuted,
            isDark = true,
            isHighContrast = false
        )
        MemoCareThemeMode.HIGH_CONTRAST -> MemoCareColors(
            cardBorder = HcBlack,
            borderWidth = 2.dp,
            done = HcDone,
            doneContainer = HcDoneBg,
            onDoneContainer = HcBlack,
            warning = HcAmber,
            warningContainer = HcAmberBg,
            onWarningContainer = HcBlack,
            skipped = HcError,
            skippedContainer = HcErrorBg,
            subtleText = HcBlack,
            isDark = false,
            isHighContrast = true
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val useLightBars = !forceDarkSystemBars && themeMode != MemoCareThemeMode.WARM_NIGHT
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = useLightBars
            controller.isAppearanceLightNavigationBars = useLightBars
        }
    }

    CompositionLocalProvider(
        LocalMemoCareColors provides extended,
        LocalFontScale provides scale
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildMemoCareTypography(scale),
            content = content
        )
    }
}
