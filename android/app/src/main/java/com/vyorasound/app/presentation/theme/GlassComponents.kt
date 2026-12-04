package com.vyorasound.app.presentation.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun NexaAmbientBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val backgroundModifier = if (NexaColors.IsPureGlass) {
        Modifier.background(NexaColors.Background)
    } else {
        Modifier.background(
            Brush.linearGradient(
                listOf(
                    NexaColors.Background,
                    NexaColors.BackgroundElevated,
                    NexaColors.Background
                )
            )
        )
    }
    Box(modifier = modifier.fillMaxSize().then(backgroundModifier)) {
        if (!NexaColors.IsPureGlass) {
            // Ambient color is kept only for the existing themes; Pure Glass uses a neutral
            // canvas so transparency and backdrop blur remain the visual focus.
            val ambientTop = if (NexaColors.IsLiquidGlass) Color(0xFFDDEBE8).copy(alpha = 0.25f) else NexaColors.Primary.copy(alpha = 0.20f)
            val ambientBottom = if (NexaColors.IsLiquidGlass) Color(0xFFC9D9E5).copy(alpha = 0.22f) else NexaColors.Accent.copy(alpha = 0.16f)
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size(300.dp)
                    .offset(x = 110.dp, y = (-90).dp)
                    .background(
                        Brush.radialGradient(
                            listOf(ambientTop, Color.Transparent)
                        )
                    )
            )
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .size(260.dp)
                    .offset(x = (-110).dp, y = 80.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(ambientBottom, Color.Transparent)
                        )
                    )
            )
        }
        content()
    }
}

/** Layered translucent glass with a raised edge, soft depth and a top light reflection. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    backgroundAlpha: Float = 1f,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val alpha = backgroundAlpha.coerceIn(if (NexaColors.IsLiquidGlass) 0.88f else 0.48f, 1f)
    val baseModifier = modifier
        .shadow(
            elevation = when {
                NexaColors.IsPureGlass -> 0.dp
                NexaColors.IsLiquidGlass -> 32.dp
                else -> 16.dp
            },
            shape = shape,
            ambientColor = Color.Black.copy(alpha = if (NexaColors.IsLiquidGlass) 0.105f else 0.085f),
            spotColor = Color.Black.copy(alpha = if (NexaColors.IsLiquidGlass) 0.14f else 0.12f)
        )
        .clip(shape)
        .background(
            Brush.verticalGradient(
                when {
                    NexaColors.IsPureGlass -> listOf(
                        Color.White.copy(alpha = 0.105f * alpha),
                        Color.White.copy(alpha = 0.035f * alpha),
                        Color.White.copy(alpha = 0.075f * alpha)
                    )
                    NexaColors.IsLiquidGlass -> listOf(
                        Color(0xFFFFFEF8).copy(alpha = 0.96f * alpha),
                        Color(0xFFF5F8E9).copy(alpha = 0.94f * alpha),
                        Color(0xFFE5ECD4).copy(alpha = 0.92f * alpha)
                    )
                    else -> listOf(
                        NexaColors.GlassStrong.copy(alpha = NexaColors.GlassStrong.alpha * alpha),
                        NexaColors.Surface.copy(alpha = NexaColors.Surface.alpha * alpha),
                        NexaColors.SurfaceHigh.copy(alpha = NexaColors.SurfaceHigh.alpha * alpha)
                    )
                }
            )
        )
        .border(
            width = if (NexaColors.IsLiquidGlass) 1.15.dp else if (NexaColors.IsPureGlass) 0.8.dp else 1.dp,
            brush = Brush.verticalGradient(
                when {
                    NexaColors.IsLiquidGlass -> listOf(
                        Color.White.copy(alpha = 0.88f),
                        Color.White.copy(alpha = 0.30f),
                        Color(0xFF8FA9AC).copy(alpha = 0.38f)
                    )
                    NexaColors.IsPureGlass -> listOf(
                        Color.White.copy(alpha = 0.30f),
                        Color.White.copy(alpha = 0.10f),
                        Color.White.copy(alpha = 0.20f)
                    )
                    else -> listOf(
                        NexaColors.GlassBorder.copy(alpha = 0.92f),
                        NexaColors.GlassBorderSubtle.copy(alpha = 0.52f),
                        NexaColors.GlassBorderSubtle.copy(alpha = 0.30f)
                    )
                }
            ),
            shape = shape
        )
        .let { current ->
            if (onClick != null) current.clickable(onClick = onClick) else current
        }
    Box(modifier = baseModifier) {
        if (NexaColors.IsLiquidGlass) {
            Box(
                Modifier.fillMaxSize()
                    .blur(22.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(Color.White.copy(alpha = 0.54f), Color(0xFFDDE8BD).copy(alpha = 0.20f), Color.Transparent)
                        )
                    )
            )
            Box(
                Modifier.fillMaxWidth().height(34.dp).align(Alignment.TopCenter)
                    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.42f), Color.Transparent)))
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = if (NexaColors.IsLiquidGlass) 0.72f else 0.22f),
                            Color(0xFFB8D0D0).copy(alpha = if (NexaColors.IsLiquidGlass) 0.22f else 0.22f),
                            Color.Transparent
                        )
                    )
                )
        )
        content()
    }
}


/** Compact selectable glass chip used by library and search filters. */
@Composable
fun GlassPill(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .shadow(
                elevation = if (NexaColors.IsPureGlass) 0.dp else if (selected) 12.dp else 8.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.075f),
                spotColor = Color.Black.copy(alpha = 0.10f)
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    if (NexaColors.IsPureGlass) {
                        if (selected) listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.08f))
                        else listOf(Color.White.copy(alpha = 0.075f), Color.White.copy(alpha = 0.035f))
                    } else if (NexaColors.IsLiquidGlass) {
                        if (selected) listOf(Color(0xFFFFFEF8).copy(alpha = 0.96f), Color(0xFFF3F7E6).copy(alpha = 0.92f), Color(0xFFE3EBD1).copy(alpha = 0.90f))
                        else listOf(Color(0xFFFFFEF8).copy(alpha = 0.90f), Color(0xFFF0F4E5).copy(alpha = 0.86f))
                    } else if (selected) listOf(
                        NexaColors.GlassStrong.copy(alpha = 0.92f),
                        NexaColors.Primary.copy(alpha = 0.22f),
                        NexaColors.SurfaceHigh.copy(alpha = 0.82f)
                    ) else listOf(
                        NexaColors.Glass.copy(alpha = 0.72f),
                        NexaColors.Surface.copy(alpha = 0.78f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (selected) 0.78f else 0.48f),
                        (if (NexaColors.IsLiquidGlass) Color(0xFF91AAAC) else NexaColors.GlassBorderSubtle).copy(alpha = if (NexaColors.IsPureGlass) 0.20f else 0.34f)
                    )
                ),
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        content()
    }
}

/** Static skeletons avoid an endless shimmer animation while data is loading. */
@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp)
) {
    Box(modifier = modifier.clip(shape).background(NexaColors.SurfaceHigh))
}

@Composable
fun HomeFeedSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        ShimmerBox(Modifier.fillMaxWidth().height(112.dp), RoundedCornerShape(22.dp))
        repeat(2) {
            Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                ShimmerBox(Modifier.width(154.dp).height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(3) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ShimmerBox(Modifier.size(132.dp), RoundedCornerShape(16.dp))
                            ShimmerBox(Modifier.width(108.dp).height(13.dp))
                            ShimmerBox(Modifier.width(76.dp).height(11.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    GlassCard(
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        shape = RoundedCornerShape(22.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Surface(
                modifier = Modifier.size(54.dp),
                shape = RoundedCornerShape(17.dp),
                color = NexaColors.Primary.copy(alpha = 0.14f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = NexaColors.Primary, modifier = Modifier.size(26.dp))
                }
            }
            Text(title, style = MaterialTheme.typography.titleLarge, color = NexaColors.TextPrimary, textAlign = TextAlign.Center)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = NexaColors.TextSecondary, textAlign = TextAlign.Center)
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(3.dp))
                Button(
                    onClick = onAction,
                    colors = ButtonDefaults.buttonColors(containerColor = NexaColors.Primary, contentColor = NexaColors.OnPrimary),
                    shape = RoundedCornerShape(13.dp)
                ) { Text(actionLabel, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

@Composable
fun ErrorStateCard(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    GlassCard(
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
        shape = RoundedCornerShape(22.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Icon(Icons.Rounded.WifiOff, contentDescription = null, tint = NexaColors.Error, modifier = Modifier.size(30.dp))
            Text("Tidak dapat memuat musik", style = MaterialTheme.typography.titleLarge, color = NexaColors.TextPrimary)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = NexaColors.TextSecondary, textAlign = TextAlign.Center)
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = NexaColors.Primary, contentColor = NexaColors.OnPrimary),
                shape = RoundedCornerShape(13.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Coba lagi", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun GlassBottomSpacer(height: Dp = 160.dp) {
    Spacer(Modifier.height(height))
}
