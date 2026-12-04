package com.vyorasound.app.presentation.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Safe Pure Glass surface.
 *
 * Uses Compose's standard draw pipeline only. No backdrop capture, render-node
 * recursion, native blur, or Prismal GPU effects are used. The translucent
 * layered treatment keeps the Pure Glass appearance while remaining stable
 * on devices with limited/quirky HWUI implementations.
 */
@Composable
fun PureGlassSurface(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    blurRadius: Dp = 13.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.145f),
                        Color.White.copy(alpha = 0.055f),
                        Color.White.copy(alpha = 0.095f)
                    )
                )
            )
            .border(
                width = 0.85.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.34f),
                        Color.White.copy(alpha = 0.10f),
                        Color.White.copy(alpha = 0.22f)
                    )
                ),
                shape = shape
            ),
        content = content
    )
}
