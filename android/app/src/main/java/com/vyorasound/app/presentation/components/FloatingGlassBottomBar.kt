package com.vyorasound.app.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
    var menuExpanded by remember { mutableStateOf(false) }
    val activeTab = NexaTab.entries.firstOrNull { it.route == currentRoute } ?: NexaTab.HOME
    val tint by animateColorAsState(
        targetValue = NexaColors.Primary,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "active_nav_tint"
    )
    val shape = CircleShape

    Box(
        modifier = modifier
            .size(54.dp)
            .shadow(10.dp, shape, ambientColor = Color.Black.copy(alpha = 0.30f), spotColor = Color.Black.copy(alpha = 0.24f))
            .clip(shape)
            .background(NexaColors.SurfaceHigh)
            .border(1.dp, NexaColors.GlassBorderSubtle, shape)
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
            modifier = Modifier.background(NexaColors.SurfaceHigh)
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
}
