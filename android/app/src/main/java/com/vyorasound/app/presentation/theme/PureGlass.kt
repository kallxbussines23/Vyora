package com.vyorasound.app.presentation.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.styropyr0.prismal.PrismalGlassSurface
import com.styropyr0.prismal.shapes.PrismalRoundedRectangle
import com.styropyr0.prismal.sources.PrismalGlassLayer

/**
 * A single shared backdrop captured from the scrolling screen underneath the dock.
 * Keeping the capture scoped to page content avoids blurring every individual card.
 */
val LocalPureGlassBackdrop = staticCompositionLocalOf<PrismalGlassLayer?> { null }

/**
 * Shared translucent glass surface used for the bottom playback/navigation dock.
 * The neutral tint preserves the color underneath instead of recoloring it.
 */
@Composable
fun PureGlassSurface(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    blurRadius: Dp = 13.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val backdrop = LocalPureGlassBackdrop.current
    if (NexaColors.IsPureGlass && backdrop != null) {
        PrismalGlassSurface(
            backdrop = backdrop,
            modifier = modifier,
            shape = { PrismalRoundedRectangle(cornerRadius) },
            blurRadius = blurRadius,
            tint = Color.White,
            tintAlpha = 0.075f,
            saturation = 1f,
            refractionHeightPx = 0f,
            refractionAmountPx = 0f,
            depthEffect = false,
            chromaticAberration = 0f,
            content = content
        )
    } else {
        Box(modifier = modifier, content = content)
    }
}
