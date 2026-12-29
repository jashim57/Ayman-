package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp

enum class AppThemeMode(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark")
}

private val LightColorScheme = lightColorScheme(
    primary = RoyalPurple,
    onPrimary = PureWhite,
    primaryContainer = SoftLavender,
    onPrimaryContainer = RoyalPurpleDark,
    secondary = ElectricViolet,
    onSecondary = PureWhite,
    secondaryContainer = LavenderMist,
    onSecondaryContainer = RoyalPurpleDark,
    tertiary = PresenceGreen,
    onTertiary = PureWhite,
    background = SoftCanvasLight,
    onBackground = InkDark,
    surface = PureWhite,
    onSurface = InkDark,
    surfaceVariant = SurfaceContainerLight,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = LavenderMist,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    outline = OutlineLight,
    error = CallRed,
    onError = PureWhite,
    errorContainer = CallRedSoft,
    onErrorContainer = CallRed
)

private val DarkColorScheme = darkColorScheme(
    primary = LavenderLightPrimary,
    onPrimary = LavenderInkDark,
    primaryContainer = RoyalPurple,
    onPrimaryContainer = OffWhiteInk,
    secondary = ElectricViolet,
    onSecondary = PureWhite,
    secondaryContainer = PlumSurfaceHigh,
    onSecondaryContainer = OffWhiteInk,
    tertiary = PresenceGreen,
    onTertiary = ObsidianPlum,
    background = ObsidianPlum,
    onBackground = OffWhiteInk,
    surface = PlumSurface,
    onSurface = OffWhiteInk,
    surfaceVariant = PlumSurfaceVariant,
    onSurfaceVariant = MutedLavenderInk,
    surfaceContainerLowest = ObsidianPlum,
    surfaceContainerLow = PlumSurface,
    surfaceContainer = PlumSurfaceVariant,
    surfaceContainerHigh = PlumSurfaceHigh,
    outline = OutlineDark,
    error = CallRed,
    onError = PureWhite,
    errorContainer = CallRed.copy(alpha = 0.2f),
    onErrorContainer = CallRedSoft
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun AymanCallTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    language: AppLanguage = AppLanguage.EN,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val typography = buildAppTypography(isBengali = language == AppLanguage.BN)
    val strings = if (language == AppLanguage.BN) BengaliStrings else EnglishStrings

    CompositionLocalProvider(LocalAppStrings provides strings) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = AppShapes,
            content = content
        )
    }
}
