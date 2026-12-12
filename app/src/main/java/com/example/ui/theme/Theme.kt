package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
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

@Immutable
data class DawnExtendedColors(
    val sleepAccent: Color,
    val sleepContainer: Color,
    val onSleepContainer: Color,
    val awakeAccent: Color,
    val awakeContainer: Color,
    val onAwakeContainer: Color,
    val duelAccent: Color,
    val duelContainer: Color,
    val onDuelContainer: Color,
    val gold: Color,
    val silver: Color,
    val bronze: Color,
    val cardBorder: Color
)

private val DarkDawnExtended = DawnExtendedColors(
    sleepAccent = LunarViolet,
    sleepContainer = LunarVioletContainer,
    onSleepContainer = LunarVioletOnContainer,
    awakeAccent = MorningTeal,
    awakeContainer = MorningTealContainer,
    onAwakeContainer = MorningTealOnContainer,
    duelAccent = DawnCoral,
    duelContainer = DawnCoralContainer,
    onDuelContainer = DawnCoralOnContainer,
    gold = GoldMedal,
    silver = SilverMedal,
    bronze = BronzeMedal,
    cardBorder = TwilightOutline
)

private val LightDawnExtended = DawnExtendedColors(
    sleepAccent = Color(0xFF5D48C8),
    sleepContainer = Color(0xFFEBE7FF),
    onSleepContainer = Color(0xFF1F1160),
    awakeAccent = CrispEmerald,
    awakeContainer = CrispEmeraldContainer,
    onAwakeContainer = CrispEmeraldOnContainer,
    duelAccent = SunriseTerracotta,
    duelContainer = SunriseTerracottaContainer,
    onDuelContainer = SunriseTerracottaOnContainer,
    gold = Color(0xFFD69A00),
    silver = Color(0xFF7B8AA3),
    bronze = Color(0xFFB56230),
    cardBorder = AlabasterOutline
)

val LocalDawnColors = staticCompositionLocalOf { DarkDawnExtended }

private val DawnDarkColorScheme = darkColorScheme(
    primary = SolarAmber,
    onPrimary = SolarAmberDeep,
    primaryContainer = SolarAmberContainer,
    onPrimaryContainer = SolarAmberOnContainer,
    secondary = DawnCoral,
    onSecondary = DawnCoralDeep,
    secondaryContainer = DawnCoralContainer,
    onSecondaryContainer = DawnCoralOnContainer,
    tertiary = MorningTeal,
    onTertiary = MorningTealDeep,
    tertiaryContainer = MorningTealContainer,
    onTertiaryContainer = MorningTealOnContainer,
    background = TwilightMidnight,
    onBackground = InkLight,
    surface = TwilightSurface,
    onSurface = InkLight,
    surfaceVariant = TwilightSurfaceElevated,
    onSurfaceVariant = InkMuted,
    surfaceContainerLow = TwilightSurface,
    surfaceContainer = TwilightSurfaceElevated,
    surfaceContainerHigh = TwilightSurfaceHighest,
    outline = TwilightOutline,
    outlineVariant = Color(0xFF242E47),
    error = Color(0xFFFF6B7A),
    onError = Color(0xFF4D0011)
)

private val DawnLightColorScheme = lightColorScheme(
    primary = BurntAmber,
    onPrimary = Color.White,
    primaryContainer = BurntAmberContainer,
    onPrimaryContainer = BurntAmberOnContainer,
    secondary = SunriseTerracotta,
    onSecondary = Color.White,
    secondaryContainer = SunriseTerracottaContainer,
    onSecondaryContainer = SunriseTerracottaOnContainer,
    tertiary = CrispEmerald,
    onTertiary = Color.White,
    tertiaryContainer = CrispEmeraldContainer,
    onTertiaryContainer = CrispEmeraldOnContainer,
    background = AlabasterCanvas,
    onBackground = IndigoInk,
    surface = AlabasterSurface,
    onSurface = IndigoInk,
    surfaceVariant = AlabasterElevated,
    onSurfaceVariant = IndigoMuted,
    surfaceContainerLow = AlabasterSurface,
    surfaceContainer = AlabasterElevated,
    surfaceContainerHigh = Color(0xFFEAE2D6),
    outline = AlabasterOutline,
    outlineVariant = Color(0xFFE7DFD3)
)

val DawnClubShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun DawnClubTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DawnDarkColorScheme else DawnLightColorScheme
    val extendedColors = if (darkTheme) DarkDawnExtended else LightDawnExtended

    CompositionLocalProvider(LocalDawnColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = DawnClubTypography,
            shapes = DawnClubShapes,
            content = content
        )
    }
}
