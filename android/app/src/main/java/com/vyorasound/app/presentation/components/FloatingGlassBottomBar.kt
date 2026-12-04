package com.vyorasound.app.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import com.vyorasound.app.presentation.theme.NexaColors

enum class NexaTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "Beranda", Icons.Rounded.Home, Icons.Outlined.Home),
    EXPLORE("explore", "Jelajahi", Icons.Rounded.Explore, Icons.Outlined.Explore),
    SEARCH("search", "Cari", Icons.Rounded.Search, Icons.Outlined.Search),
    LIBRARY("library", "Pustaka", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic)
}

@Composable
fun FloatingGlassBottomBar(
    currentRoute: String?,
    onTabSelected: (NexaTab) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val activeTab = NexaTab.entries.firstOrNull { it.route == currentRoute } ?: NexaTab.HOME

    if (compact) {
        var menuExpanded by remember { mutableStateOf(false) }
        val tint by animateColorAsState(
            targetValue = if (NexaColors.IsLiquidGlass) Color(0xFF40595D) else NexaColors.Primary,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "active_nav_tint"
        )
        val shape = CircleShape
        Box(
            modifier = modifier
                .size(54.dp)
                .shadow(if (NexaColors.IsPureGlass) 0.dp else if (NexaColors.IsLiquidGlass) 24.dp else 12.dp, shape, ambientColor = Color.Black.copy(alpha = 0.09f), spotColor = Color.Black.copy(alpha = 0.13f))
                .clip(shape)
                .then(
                    if (NexaColors.IsPureGlass) Modifier
                    else Modifier
                        .background(Brush.verticalGradient(if (NexaColors.IsLiquidGlass) listOf(
                            Color.White.copy(alpha = 0.24f),
                            Color(0xFFDDEBE8).copy(alpha = 0.13f),
                            Color(0xFFB8CFD0).copy(alpha = 0.18f)
                        ) else listOf(
                            NexaColors.GlassStrong.copy(alpha = 0.92f),
                            NexaColors.SurfaceHigh.copy(alpha = 0.88f),
                            NexaColors.Surface.copy(alpha = 0.82f)
                        )))
                        .border(1.dp, Brush.verticalGradient(if (NexaColors.IsLiquidGlass) listOf(
                            Color.White.copy(alpha = 0.88f),
                            Color.White.copy(alpha = 0.24f),
                            Color(0xFF91AAAC).copy(alpha = 0.42f)
                        ) else listOf(
                            NexaColors.GlassBorder.copy(alpha = 0.92f),
                            NexaColors.GlassBorderSubtle.copy(alpha = 0.48f)
                        )), shape)
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { menuExpanded = true }
                .testTag("nav_active_menu"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = activeTab.selectedIcon,
                contentDescription = "Navigasi: ${activeTab.label}",
                tint = tint,
                modifier = Modifier.size(25.dp)
            )
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                modifier = Modifier.background(if (NexaColors.IsLiquidGlass) Color(0xFFE4ECEA).copy(alpha = 0.94f) else NexaColors.SurfaceHigh)
            ) {
                NexaTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    DropdownMenuItem(
                        text = {
                            Text(
                                tab.label,
                                color = if (selected) NexaColors.Primary else MaterialTheme.colorScheme.onSurface
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = null,
                                tint = if (selected) NexaColors.Primary else NexaColors.TextSecondary
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onTabSelected(tab)
                        }
                    )
                }
            }
        }
    } else {
        var isIndicatorDragging by remember { mutableStateOf(false) }
        var dragPositionPx by remember { mutableStateOf<Float?>(null) }
        val shape = RoundedCornerShape(22.dp)
        val selectedIndex = NexaTab.entries.indexOfFirst { it.route == currentRoute }
        Box(
            modifier = modifier.fillMaxWidth().height(70.dp)
                .shadow(if (NexaColors.IsPureGlass) 0.dp else if (NexaColors.IsLiquidGlass) 28.dp else 12.dp, shape, ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = 0.14f))
                .clip(shape)
                .then(
                    if (NexaColors.IsPureGlass) Modifier
                    else Modifier
                        .background(Brush.verticalGradient(if (NexaColors.IsLiquidGlass) listOf(
                            Color(0xFFFFFEF8).copy(alpha = 0.94f),
                            Color(0xFFF4F8E8).copy(alpha = 0.91f),
                            Color(0xFFE4ECD4).copy(alpha = 0.88f)
                        ) else listOf(
                            NexaColors.SurfaceHigh.copy(alpha = 0.98f),
                            NexaColors.SurfaceHigh.copy(alpha = 0.98f),
                            NexaColors.SurfaceHigh.copy(alpha = 0.98f)
                        )))
                        .border(1.dp, Brush.verticalGradient(if (NexaColors.IsLiquidGlass) listOf(
                            Color.White.copy(alpha = 0.90f),
                            Color.White.copy(alpha = 0.25f),
                            Color(0xFF91AAAC).copy(alpha = 0.42f)
                        ) else listOf(
                            NexaColors.GlassBorder.copy(alpha = 0.92f),
                            NexaColors.GlassBorderSubtle.copy(alpha = 0.48f)
                        )), shape)
                )
                .padding(horizontal = 5.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            BoxWithConstraints(
                Modifier.fillMaxWidth().pointerInput(Unit) {
                    val segmentPx = size.width / NexaTab.entries.size.toFloat()
                    detectDragGesturesAfterLongPress(
                        onDragStart = { start ->
                            isIndicatorDragging = true
                            dragPositionPx = start.x
                            val index = (start.x / segmentPx).toInt().coerceIn(0, NexaTab.entries.lastIndex)
                            onTabSelected(NexaTab.entries[index])
                        },
                        onDragEnd = {
                            isIndicatorDragging = false
                            dragPositionPx = null
                        },
                        onDragCancel = {
                            isIndicatorDragging = false
                            dragPositionPx = null
                        }
                    ) { change, _ ->
                        change.consume()
                        dragPositionPx = change.position.x
                        val index = (change.position.x / segmentPx).toInt().coerceIn(0, NexaTab.entries.lastIndex)
                        onTabSelected(NexaTab.entries[index])
                    }
                }
            ) {
                val itemWidth = maxWidth / NexaTab.entries.size
                val indicatorWidth by animateDpAsState(
                    targetValue = if (isIndicatorDragging) 78.dp else 58.dp,
                    animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
                    label = "nav_glass_capsule_width"
                )
                val indicatorOffset by animateDpAsState(
                    targetValue = if (selectedIndex >= 0) itemWidth * selectedIndex + (itemWidth - indicatorWidth) / 2 else -itemWidth,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
                    label = "nav_glass_capsule_position"
                )
                if (selectedIndex >= 0 && (NexaColors.IsLiquidGlass || NexaColors.IsPureGlass)) {
                    val capsuleShape = RoundedCornerShape(50)
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset {
                                val fingerX = dragPositionPx
                                if (isIndicatorDragging && fingerX != null) {
                                    val widthPx = indicatorWidth.toPx()
                                    val maxX = (maxWidth.toPx() - widthPx).coerceAtLeast(0f)
                                    IntOffset((fingerX - widthPx / 2f).coerceIn(0f, maxX).roundToInt(), 0)
                                } else {
                                    IntOffset(indicatorOffset.roundToPx(), 0)
                                }
                            }
                            .size(width = indicatorWidth, height = 48.dp)
                            .shadow(26.dp, capsuleShape, ambientColor = Color.Black.copy(alpha = 0.14f), spotColor = Color.Black.copy(alpha = 0.17f))
                            .clip(capsuleShape)
                            .background(
                                if (NexaColors.IsPureGlass) {
                                    Brush.verticalGradient(listOf(
                                        Color.White.copy(alpha = 0.78f),
                                        Color.White.copy(alpha = 0.34f),
                                        Color.White.copy(alpha = 0.56f)
                                    ))
                                } else {
                                    Brush.radialGradient(listOf(
                                        Color.White.copy(alpha = 0.99f),
                                        Color(0xFFF4F8E8).copy(alpha = 0.84f),
                                        Color(0xFFD5E2B5).copy(alpha = 0.68f)
                                    ))
                                }
                            )
                            .border(
                                1.dp,
                                Brush.verticalGradient(
                                    if (NexaColors.IsPureGlass) listOf(
                                        Color.White.copy(alpha = 0.96f),
                                        Color.White.copy(alpha = 0.46f),
                                        Color.White.copy(alpha = 0.72f)
                                    ) else listOf(
                                        Color.White.copy(alpha = 1.0f),
                                        Color.White.copy(alpha = 0.62f),
                                        Color(0xFF9EAD7B).copy(alpha = 0.58f)
                                    )
                                ),
                                capsuleShape
                            )
                    ) {
                        Box(Modifier.fillMaxWidth().height(14.dp).align(Alignment.TopCenter)
                            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.88f), Color.Transparent))))
                    }
                } else if (selectedIndex >= 0) {
                    Box(
                        modifier = Modifier.padding(bottom = 2.dp)
                            .size(width = 24.dp, height = 3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(NexaColors.Primary)
                            .align(Alignment.BottomStart)
                            .offsetX(indicatorOffset)
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NexaTab.entries.forEach { tab ->
                        val selected = currentRoute == tab.route
                        val tint by animateColorAsState(
                            targetValue = if (selected) {
                                when {
                                    NexaColors.IsLiquidGlass -> Color(0xFF40595D)
                                    NexaColors.IsPureGlass -> Color(0xFF182027)
                                    else -> NexaColors.Primary
                                }
                            } else (if (NexaColors.IsLiquidGlass) NexaColors.TextPrimary else NexaColors.TextSecondary),
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "nav_tint_${tab.route}"
                        )
                        Column(
                            modifier = Modifier.weight(1f).height(62.dp).clip(RoundedCornerShape(15.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { onTabSelected(tab) }
                                .testTag("nav_${tab.route}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.label,
                                tint = tint,
                                modifier = Modifier.size(if (selected) 23.dp else 21.dp)
                            )
                            Text(tab.label, color = tint, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.offsetX(value: androidx.compose.ui.unit.Dp): Modifier =
    this.then(Modifier.offset(x = value))
