package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.model.AppThemeMode

private val TunnelDarkColorScheme = darkColorScheme(
    primary = TealElectric,
    onPrimary = TealDeep,
    primaryContainer = TealContainerDark,
    onPrimaryContainer = TealElectric,
    secondary = EmeraldPulse,
    onSecondary = Color(0xFF00291B),
    secondaryContainer = Color(0xFF0D3428),
    onSecondaryContainer = EmeraldPulse,
    tertiary = SkySignal,
    onTertiary = Color(0xFF00243E),
    tertiaryContainer = Color(0xFF0E2C47),
    onTertiaryContainer = SkySignal,
    background = ObsidianBg,
    onBackground = ObsidianText,
    surface = ObsidianSurface,
    onSurface = ObsidianText,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = ObsidianTextMuted,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceVariant,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF1F2C40),
    error = CoralError,
    onError = Color(0xFF3E0007),
    errorContainer = CoralContainerDark,
    onErrorContainer = CoralError
)

private val TunnelLightColorScheme = lightColorScheme(
    primary = TealLightPrimary,
    onPrimary = Color.White,
    primaryContainer = TealLightContainer,
    onPrimaryContainer = Color(0xFF00322C),
    secondary = EmeraldLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCDEFE2),
    onSecondaryContainer = Color(0xFF043826),
    tertiary = SkyLight,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD2E8FF),
    onTertiaryContainer = Color(0xFF002C52),
    background = DaylightBg,
    onBackground = DaylightText,
    surface = DaylightSurface,
    onSurface = DaylightText,
    surfaceVariant = DaylightSurfaceVariant,
    onSurfaceVariant = DaylightTextMuted,
    surfaceContainerLowest = DaylightSurface,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = DaylightSurfaceVariant,
    surfaceContainerHigh = DaylightSurfaceHigh,
    outline = DaylightOutline,
    outlineVariant = Color(0xFFDCE5F0),
    error = CoralLight,
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD9),
    onErrorContainer = Color(0xFF410004)
)

private val TunnelShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun TunnelShareTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (useDark) TunnelDarkColorScheme else TunnelLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = TunnelShapes,
        content = content
    )
}
