package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkAiColorScheme = darkColorScheme(
    primary = AmethystPrimary,
    onPrimary = TextPrimary,
    primaryContainer = AmethystContainer,
    onPrimaryContainer = AmethystGlow,
    secondary = CrimsonSecondary,
    onSecondary = TextPrimary,
    secondaryContainer = CrimsonContainer,
    onSecondaryContainer = CrimsonBright,
    tertiary = AbyssalCyan,
    onTertiary = ObsidianVoid,
    tertiaryContainer = AbyssalCyanContainer,
    onTertiaryContainer = TextPrimary,
    background = ObsidianVoid,
    onBackground = TextPrimary,
    surface = ObsidianLowest,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianLowest,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianBorder,
    outlineVariant = ObsidianBorderSubtle,
    error = CrimsonBright,
    onError = ObsidianVoid,
    errorContainer = CrimsonContainer,
    onErrorContainer = OnCrimson
)

private val DarkAiShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun IADasTrevasTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DarkAiColorScheme,
        typography = Typography,
        shapes = DarkAiShapes,
        content = content
    )
}
