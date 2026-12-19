package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.preferences.AppThemeStyle

val LocalAppThemeStyle = staticCompositionLocalOf { AppThemeStyle.APPLE_DARK }

private val AppleDarkScheme = darkColorScheme(
    primary = AppleCrimson,
    onPrimary = Color.White,
    primaryContainer = AppleCrimsonContainer,
    onPrimaryContainer = AppleCrimsonSoft,
    secondary = LuminousCyan,
    onSecondary = OnCyan,
    secondaryContainer = DeepCyanContainer,
    onSecondaryContainer = LuminousCyanBright,
    tertiary = CinemaAmber,
    onTertiary = OnAmber,
    background = ObsidianBackground,
    onBackground = AlabasterText,
    surface = SmokedSurface,
    onSurface = AlabasterText,
    surfaceVariant = CharcoalContainer,
    onSurfaceVariant = MistSecondaryText,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = SmokedSurface,
    surfaceContainer = CharcoalContainer,
    surfaceContainerHigh = ElevatedContainer,
    surfaceContainerHighest = HighestContainer,
    outline = SubtleOutline,
    outlineVariant = HairlineOutline,
    error = CinemaRoseError,
    onError = ObsidianBackground,
    errorContainer = DeepErrorContainer,
    onErrorContainer = CinemaRoseError
)

private val AppleLightScheme = lightColorScheme(
    primary = AppleCrimson,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE4E8),
    onPrimaryContainer = Color(0xFF990A20),
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF075985),
    tertiary = Color(0xFFD97706),
    onTertiary = Color.White,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightContainer,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightBg,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightContainer,
    surfaceContainerHighest = LightContainerHigh,
    outline = LightOutline,
    outlineVariant = LightOutlineSubtle,
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B)
)

private val CockpitOledScheme = darkColorScheme(
    primary = CockpitCyan,
    onPrimary = Color.Black,
    primaryContainer = DeepCyanContainer,
    onPrimaryContainer = CockpitCyan,
    secondary = CinemaAmber,
    onSecondary = OnAmber,
    secondaryContainer = DeepAmberContainer,
    onSecondaryContainer = CinemaAmber,
    tertiary = AppleCrimson,
    onTertiary = Color.White,
    background = CockpitBg,
    onBackground = AlabasterText,
    surface = CockpitSurface,
    onSurface = AlabasterText,
    surfaceVariant = CockpitContainer,
    onSurfaceVariant = MistSecondaryText,
    surfaceContainerLowest = CockpitBg,
    surfaceContainerLow = CockpitSurface,
    surfaceContainer = CockpitContainer,
    surfaceContainerHigh = CockpitContainerHigh,
    surfaceContainerHighest = ElevatedContainer,
    outline = SubtleOutline,
    outlineVariant = Color(0xFF1A2233),
    error = CinemaRoseError,
    onError = CockpitBg,
    errorContainer = DeepErrorContainer,
    onErrorContainer = CinemaRoseError
)

private val VinylAmberScheme = darkColorScheme(
    primary = CinemaAmber,
    onPrimary = OnAmber,
    primaryContainer = DeepAmberContainer,
    onPrimaryContainer = Color(0xFFFCD34D),
    secondary = Color(0xFFE8795E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF3E1E16),
    onSecondaryContainer = Color(0xFFFDBA94),
    tertiary = LuminousCyan,
    onTertiary = OnCyan,
    background = VinylBg,
    onBackground = VinylText,
    surface = VinylSurface,
    onSurface = VinylText,
    surfaceVariant = VinylContainer,
    onSurfaceVariant = VinylMuted,
    surfaceContainerLowest = VinylBg,
    surfaceContainerLow = VinylSurface,
    surfaceContainer = VinylContainer,
    surfaceContainerHigh = VinylContainerHigh,
    surfaceContainerHighest = Color(0xFF3E3026),
    outline = Color(0xFF47372B),
    outlineVariant = Color(0xFF2B211A),
    error = CinemaRoseError,
    onError = VinylBg,
    errorContainer = DeepErrorContainer,
    onErrorContainer = CinemaRoseError
)

private val AuroraVioletScheme = darkColorScheme(
    primary = CinemaViolet,
    onPrimary = Color(0xFF130B2E),
    primaryContainer = DeepVioletContainer,
    onPrimaryContainer = Color(0xFFDDD6FE),
    secondary = LuminousCyan,
    onSecondary = OnCyan,
    secondaryContainer = DeepCyanContainer,
    onSecondaryContainer = LuminousCyanBright,
    tertiary = AppleCrimsonSoft,
    onTertiary = Color.White,
    background = AuroraBg,
    onBackground = AlabasterText,
    surface = AuroraSurface,
    onSurface = AlabasterText,
    surfaceVariant = AuroraContainer,
    onSurfaceVariant = Color(0xFFA7A3C4),
    surfaceContainerLowest = AuroraBg,
    surfaceContainerLow = AuroraSurface,
    surfaceContainer = AuroraContainer,
    surfaceContainerHigh = AuroraContainerHigh,
    surfaceContainerHighest = Color(0xFF352D61),
    outline = Color(0xFF3B3466),
    outlineVariant = Color(0xFF231E42),
    error = CinemaRoseError,
    onError = AuroraBg,
    errorContainer = DeepErrorContainer,
    onErrorContainer = CinemaRoseError
)

fun colorSchemeForStyle(style: AppThemeStyle): ColorScheme = when (style) {
    AppThemeStyle.APPLE_DARK -> AppleDarkScheme
    AppThemeStyle.APPLE_LIGHT -> AppleLightScheme
    AppThemeStyle.COCKPIT_OLED -> CockpitOledScheme
    AppThemeStyle.VINYL_AMBER -> VinylAmberScheme
    AppThemeStyle.AURORA_VIOLET -> AuroraVioletScheme
}

private val AuraShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun AuraPlayTheme(
    themeStyle: AppThemeStyle = AppThemeStyle.APPLE_DARK,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalAppThemeStyle provides themeStyle) {
        MaterialTheme(
            colorScheme = colorSchemeForStyle(themeStyle),
            typography = AuraTypography,
            shapes = AuraShapes,
            content = content
        )
    }
}
