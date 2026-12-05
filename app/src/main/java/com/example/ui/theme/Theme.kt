package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.data.TextScalePreset

@Immutable
data class PinkLineExtraColors(
    val safetyBg: Color,
    val safetyBorder: Color,
    val safetyFg: Color,
    val disruptionBg: Color,
    val disruptionBorder: Color,
    val disruptionFg: Color,
    val interchangeBg: Color,
    val line1Purple: Color,
    val line2Aqua: Color,
    val voiceActive: Color,
    val headerScrimTop: Color,
    val headerScrimBottom: Color,
    val highContrastBorderWidth: Boolean
)

val LocalPinkLineColors = staticCompositionLocalOf {
    PinkLineExtraColors(
        safetyBg = SafetyAlertBgLight,
        safetyBorder = SafetyAlertBorderLight,
        safetyFg = SafetyAlertFgLight,
        disruptionBg = DisruptionBgLight,
        disruptionBorder = DisruptionBorderLight,
        disruptionFg = DisruptionFgLight,
        interchangeBg = InterchangeBgLight,
        line1Purple = PuneMetroLine1Purple,
        line2Aqua = PuneMetroLine2Aqua,
        voiceActive = VoiceActiveGreen,
        headerScrimTop = HeaderScrimTop,
        headerScrimBottom = HeaderScrimBottom,
        highContrastBorderWidth = false
    )
}

private val LightPinkLineScheme = lightColorScheme(
    primary = PinkLinePrimary,
    onPrimary = Color.White,
    primaryContainer = PinkLineSoftContainer,
    onPrimaryContainer = PinkLineOnSoftContainer,
    secondary = PinkLinePrimaryDark,
    onSecondary = Color.White,
    secondaryContainer = DaylightSurfaceVariant,
    onSecondaryContainer = DaylightOnSurface,
    background = DaylightBackground,
    onBackground = DaylightOnSurface,
    surface = DaylightSurface,
    onSurface = DaylightOnSurface,
    surfaceVariant = DaylightSurfaceVariant,
    onSurfaceVariant = DaylightOnSurfaceVariant,
    outline = DaylightOutline,
    error = DisruptionBorderLight,
    onError = Color.White,
    errorContainer = DisruptionBgLight,
    onErrorContainer = DisruptionFgLight
)

private val DarkPinkLineScheme = darkColorScheme(
    primary = NightPrimary,
    onPrimary = NightOnPrimary,
    primaryContainer = NightPrimaryContainer,
    onPrimaryContainer = NightOnPrimaryContainer,
    secondary = PinkLinePrimaryLight,
    onSecondary = NightOnPrimary,
    secondaryContainer = NightSurfaceVariant,
    onSecondaryContainer = NightOnSurface,
    background = NightBackground,
    onBackground = NightOnSurface,
    surface = NightSurface,
    onSurface = NightOnSurface,
    surfaceVariant = NightSurfaceVariant,
    onSurfaceVariant = NightOnSurfaceVariant,
    outline = NightOutline,
    error = DisruptionBorderDark,
    onError = Color.Black,
    errorContainer = DisruptionBgDark,
    onErrorContainer = DisruptionFgDark
)

private val HighContrastLightScheme = lightColorScheme(
    primary = HighContrastLightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD6E5),
    onPrimaryContainer = Color.Black,
    secondary = Color.Black,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF5F5F5),
    onSecondaryContainer = Color.Black,
    background = HighContrastLightBg,
    onBackground = HighContrastLightFg,
    surface = HighContrastLightBg,
    onSurface = HighContrastLightFg,
    surfaceVariant = Color(0xFFF0E4E9),
    onSurfaceVariant = Color.Black,
    outline = HighContrastLightBorder,
    error = Color(0xFFB00020),
    onError = Color.White,
    errorContainer = Color(0xFFFFDADB),
    onErrorContainer = Color.Black
)

private val HighContrastDarkScheme = darkColorScheme(
    primary = HighContrastDarkPrimary,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF69002B),
    onPrimaryContainer = Color.White,
    secondary = Color.White,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF1A1A1A),
    onSecondaryContainer = Color.White,
    background = HighContrastDarkBg,
    onBackground = HighContrastDarkFg,
    surface = HighContrastDarkBg,
    onSurface = HighContrastDarkFg,
    surfaceVariant = Color(0xFF1E1218),
    onSurfaceVariant = Color.White,
    outline = HighContrastDarkBorder,
    error = Color(0xFFFF6E7A),
    onError = Color.Black,
    errorContainer = Color(0xFF4A000A),
    onErrorContainer = Color.White
)

private val PinkLineShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun PinkLineTheme(
    darkTheme: Boolean,
    highContrast: Boolean,
    textScale: TextScalePreset = TextScalePreset.STANDARD,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        highContrast && darkTheme -> HighContrastDarkScheme
        highContrast && !darkTheme -> HighContrastLightScheme
        darkTheme -> DarkPinkLineScheme
        else -> LightPinkLineScheme
    }

    val extraColors = if (darkTheme) {
        PinkLineExtraColors(
            safetyBg = if (highContrast) Color(0xFF2B1600) else SafetyAlertBgDark,
            safetyBorder = SafetyAlertBorderDark,
            safetyFg = if (highContrast) Color.White else SafetyAlertFgDark,
            disruptionBg = if (highContrast) Color(0xFF330007) else DisruptionBgDark,
            disruptionBorder = DisruptionBorderDark,
            disruptionFg = if (highContrast) Color.White else DisruptionFgDark,
            interchangeBg = if (highContrast) Color(0xFF1E0B29) else InterchangeBgDark,
            line1Purple = Color(0xFFCE93D8),
            line2Aqua = Color(0xFF4DD0E1),
            voiceActive = VoiceActiveGreenBright,
            headerScrimTop = if (highContrast) Color(0xE6000000) else HeaderScrimTop,
            headerScrimBottom = if (highContrast) Color(0xF5000000) else HeaderScrimBottom,
            highContrastBorderWidth = highContrast
        )
    } else {
        PinkLineExtraColors(
            safetyBg = if (highContrast) Color(0xFFFFF8E1) else SafetyAlertBgLight,
            safetyBorder = SafetyAlertBorderLight,
            safetyFg = if (highContrast) Color.Black else SafetyAlertFgLight,
            disruptionBg = if (highContrast) Color(0xFFFFEBEE) else DisruptionBgLight,
            disruptionBorder = DisruptionBorderLight,
            disruptionFg = if (highContrast) Color.Black else DisruptionFgLight,
            interchangeBg = if (highContrast) Color(0xFFF3E5F5) else InterchangeBgLight,
            line1Purple = PuneMetroLine1Purple,
            line2Aqua = PuneMetroLine2Aqua,
            voiceActive = VoiceActiveGreen,
            headerScrimTop = if (highContrast) Color(0xE03B0019) else HeaderScrimTop,
            headerScrimBottom = if (highContrast) Color(0xF21A000B) else HeaderScrimBottom,
            highContrastBorderWidth = highContrast
        )
    }

    CompositionLocalProvider(LocalPinkLineColors provides extraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = pinkLineTypography(textScale.multiplier),
            shapes = PinkLineShapes,
            content = content
        )
    }
}
