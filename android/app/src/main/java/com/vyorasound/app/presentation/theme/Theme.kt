package com.vyorasound.app.presentation.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.unit.dp

private val NexaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NexaMusicTheme(
    themeId: String = THEME_DEFAULT,
    content: @Composable () -> Unit
) {
    SideEffect { NexaColors.applyTheme(themeId) }
    val colorScheme = if (NexaColors.IsLiquidGlass) lightColorScheme(
        primary = NexaColors.Primary,
        onPrimary = NexaColors.OnPrimary,
        primaryContainer = NexaColors.Accent.copy(alpha = 0.28f),
        onPrimaryContainer = NexaColors.TextPrimary,
        secondary = NexaColors.Accent,
        onSecondary = NexaColors.TextPrimary,
        background = NexaColors.Background,
        onBackground = NexaColors.TextPrimary,
        surface = NexaColors.Surface,
        onSurface = NexaColors.TextPrimary,
        surfaceVariant = NexaColors.SurfaceHigh,
        onSurfaceVariant = NexaColors.TextSecondary,
        outline = NexaColors.GlassBorder,
        error = NexaColors.Error,
        onError = NexaColors.TextPrimary
    ) else darkColorScheme(
        primary = NexaColors.Primary,
        onPrimary = NexaColors.OnPrimary,
        primaryContainer = NexaColors.Accent.copy(alpha = 0.24f),
        onPrimaryContainer = NexaColors.Primary,
        secondary = NexaColors.Accent,
        onSecondary = NexaColors.TextPrimary,
        background = NexaColors.Background,
        onBackground = NexaColors.TextPrimary,
        surface = NexaColors.Surface,
        onSurface = NexaColors.TextPrimary,
        surfaceVariant = NexaColors.SurfaceHigh,
        onSurfaceVariant = NexaColors.TextSecondary,
        outline = NexaColors.GlassBorder,
        error = NexaColors.Error,
        onError = NexaColors.TextPrimary
    )
    MaterialTheme(colorScheme = colorScheme, typography = NexaTypography, shapes = NexaShapes, content = content)
}
