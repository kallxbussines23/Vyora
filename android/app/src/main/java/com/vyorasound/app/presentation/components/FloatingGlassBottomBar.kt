package com.vyorasound.app.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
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
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(28.dp)
    val selectedIndex = NexaTab.entries.indexOfFirst { it.route == currentRoute }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .shadow(
                    elevation = 18.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = 0.48f),
                    spotColor = NexaColors.Accent.copy(alpha = 0.20f)
                )
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            NexaColors.SurfaceHigh.copy(alpha = 0.78f),
                            NexaColors.Surface.copy(alpha = 0.70f),
                            NexaColors.BackgroundElevated.copy(alpha = 0.82f)
                        )
                    )
                )
                .background(NexaColors.Glass)
                .border(
                    BorderStroke(
                        1.dp,
                        Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = 0.22f),
                                NexaColors.GlassBorderSubtle,
                                NexaColors.Primary.copy(alpha = 0.12f)
                            )
                        )
                    ),
                    shape
                )
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            val tabWidth = maxWidth / NexaTab.entries.size
            val indicatorOffset by animateDpAsState(
                targetValue = if (selectedIndex >= 0) {
                    tabWidth * selectedIndex + 4.dp
                } else {
                    (-tabWidth)
                },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "nav_indicator_position"
            )

            // One shared indicator glides between destinations instead of fading four separate pills.
            if (selectedIndex >= 0) {
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .size(width = tabWidth - 8.dp, height = 52.dp)
                        .clip(RoundedCornerShape(21.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    NexaColors.Primary.copy(alpha = 0.25f),
                                    NexaColors.Accent.copy(alpha = 0.16f)
                                )
                            )
                        )
                        .border(
                            1.dp,
                            NexaColors.Primary.copy(alpha = 0.22f),
                            RoundedCornerShape(21.dp)
                        )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NexaTab.entries.forEach { tab ->
                    val selected = currentRoute == tab.route
                    val tint by animateColorAsState(
                        targetValue = if (selected) NexaColors.Primary else NexaColors.TextSecondary,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "nav_tint_${tab.route}"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(21.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onTabSelected(tab) }
                            )
                            .testTag("nav_${tab.route}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = tab.label,
                            tint = tint,
                            modifier = Modifier.size(if (selected) 26.dp else 24.dp)
                        )
                    }
                }
            }
        }
    }
}
