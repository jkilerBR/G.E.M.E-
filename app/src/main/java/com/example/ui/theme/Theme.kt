package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp
import com.example.model.AdaptiveUiConfig
import com.example.model.UiThemePreset

val LocalAdaptiveUiConfig = staticCompositionLocalOf { AdaptiveUiConfig() }

private fun buildColorScheme(preset: UiThemePreset) = darkColorScheme(
    primary = preset.primary,
    onPrimary = TextPrimary,
    primaryContainer = preset.primaryContainer,
    onPrimaryContainer = preset.accent,
    secondary = preset.secondary,
    onSecondary = TextPrimary,
    secondaryContainer = preset.secondaryContainer,
    onSecondaryContainer = preset.primaryBright,
    tertiary = preset.accent,
    onTertiary = DeepSpaceVoid,
    tertiaryContainer = preset.accentContainer,
    onTertiaryContainer = TextPrimary,
    background = DeepSpaceVoid,
    onBackground = TextPrimary,
    surface = DeepSpaceLowest,
    onSurface = TextPrimary,
    surfaceVariant = DeepSpaceSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = DeepSpaceVoid,
    surfaceContainerLow = DeepSpaceLowest,
    surfaceContainer = DeepSpaceSurface,
    surfaceContainerHigh = DeepSpaceSurfaceHigh,
    surfaceContainerHighest = DeepSpaceSurfaceHighest,
    outline = preset.borderColor,
    outlineVariant = HoloBorderSubtle,
    error = ErrorCoral,
    onError = DeepSpaceVoid,
    errorContainer = ErrorContainer,
    onErrorContainer = OnErrorContainer
)

private val GemeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun IADasTrevasTheme(
    uiConfig: AdaptiveUiConfig = AdaptiveUiConfig(),
    content: @Composable () -> Unit
) {
    val scheme = remember(uiConfig.themePreset) {
        buildColorScheme(uiConfig.themePreset)
    }
    CompositionLocalProvider(LocalAdaptiveUiConfig provides uiConfig) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography,
            shapes = GemeShapes,
            content = content
        )
    }
}
