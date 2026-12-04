package com.vyorasound.app.presentation.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.vyorasound.app.presentation.theme.NexaColors
import com.vyorasound.app.presentation.theme.THEME_DEFAULT
import com.vyorasound.app.presentation.theme.THEME_LIQUID_GLASS
import com.vyorasound.app.presentation.theme.THEME_PURE_GLASS

@Composable
fun ThemeAppearanceScreen(
    selectedTheme: String,
    onSelectTheme: (String) -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(42.dp).clip(CircleShape).background(NexaColors.GlassStrong)
            ) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Kembali", tint = NexaColors.TextPrimary)
            }
            Spacer(Modifier.size(12.dp))
            Column {
                Text("Tema & tampilan", style = MaterialTheme.typography.headlineMedium, color = NexaColors.TextPrimary)
                Text("Pilih gaya visual Vyora", style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary)
            }
        }

        ThemeOptionCard(
            title = "Default",
            description = "Obsidian gelap dengan aksen lavender khas Vyora",
            selected = selectedTheme == THEME_DEFAULT,
            onClick = { onSelectTheme(THEME_DEFAULT) },
            preview = { DefaultThemePreview() }
        )
        ThemeOptionCard(
            title = "Liquid Glass",
            description = "Kristal transparan berlapis dengan refraksi dan kedalaman 3D",
            selected = selectedTheme == THEME_LIQUID_GLASS,
            onClick = { onSelectTheme(THEME_LIQUID_GLASS) },
            preview = { LiquidGlassThemePreview() }
        )

        ThemeOptionCard(
            title = "Pure Glass",
            description = "Kaca bening netral dengan blur backdrop yang halus",
            selected = selectedTheme == THEME_PURE_GLASS,
            onClick = { onSelectTheme(THEME_PURE_GLASS) },
            preview = { PureGlassThemePreview() }
        )
    }
}

@Composable
private fun ThemeOptionCard(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    preview: @Composable () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(NexaColors.SurfaceHigh)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) NexaColors.Primary.copy(alpha = 0.48f) else NexaColors.GlassBorderSubtle,
                shape = RoundedCornerShape(22.dp)
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.fillMaxWidth().height(142.dp).clip(RoundedCornerShape(15.dp))) {
            preview()
            if (selected) {
                Box(
                    modifier = Modifier.align(Alignment.TopEnd).padding(9.dp)
                        .size(28.dp).clip(CircleShape).background(NexaColors.Primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = "Tema dipilih", tint = NexaColors.OnPrimary, modifier = Modifier.size(17.dp))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = NexaColors.TextPrimary)
                Text(description, style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary)
            }
            if (selected) Text("Aktif", style = MaterialTheme.typography.labelMedium, color = NexaColors.Primary)
        }
    }
}

@Composable
private fun DefaultThemePreview() {
    Box(
        Modifier.fillMaxSize().background(Color(0xFF09090D)).padding(13.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
                .background(Color(0xFF20202A)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(25.dp).clip(CircleShape).background(Color(0xFFC1ADFF)))
                Spacer(Modifier.size(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.fillMaxWidth(0.42f).height(7.dp).clip(CircleShape).background(Color(0xFFF7F5FB)))
                    Box(Modifier.fillMaxWidth(0.25f).height(5.dp).clip(CircleShape).background(Color(0xFFB7B2C2)))
                }
            }
            Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Color(0xFF927CE8)))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                repeat(3) {
                    Box(Modifier.weight(1f).height(30.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF15151D)))
                }
            }
        }
    }
}

@Composable
private fun LiquidGlassThemePreview() {
    Box(
        Modifier.fillMaxSize().background(
            Brush.linearGradient(listOf(Color(0xFFD6E2DF), Color(0xFFB9CFCE), Color(0xFFE0E6E3)))
        ).padding(13.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp))
                .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color(0xFFDDEBE8).copy(alpha = 0.10f), Color(0xFFB8CFD0).copy(alpha = 0.16f))))
                .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.88f), Color.White.copy(alpha = 0.22f), Color(0xFF91AAAC).copy(alpha = 0.40f))), RoundedCornerShape(17.dp))
                .padding(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(27.dp).clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(0xFFEAF5F2), Color(0xFF91AAAC))))
                    )
                    Spacer(Modifier.size(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.fillMaxWidth(0.44f).height(7.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.92f)))
                        Box(Modifier.fillMaxWidth(0.27f).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.48f)))
                    }
                }
                Box(
                    Modifier.fillMaxWidth().height(5.dp).clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(Color(0xFF9DB9B7).copy(alpha = 0.62f), Color(0xFF78999B).copy(alpha = 0.48f))))
                )
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    repeat(3) {
                        Box(
                            Modifier.weight(1f).height(30.dp).clip(RoundedCornerShape(8.dp))
                                .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color(0xFFDDEBE8).copy(alpha = 0.10f))))
                                .border(1.dp, Color.White.copy(alpha = 0.56f), RoundedCornerShape(8.dp))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PureGlassThemePreview() {
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier.fillMaxSize().background(Color(0xFF12181E)).padding(13.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.align(Alignment.TopStart).size(72.dp).clip(CircleShape)
                .background(Color(0xFF53616B).copy(alpha = 0.42f))
        )
        Box(
            Modifier.align(Alignment.BottomEnd).size(84.dp).clip(CircleShape)
                .background(Color(0xFF3D4B55).copy(alpha = 0.70f))
        )
        Column(
            Modifier.fillMaxWidth().clip(shape)
                .background(Color.White.copy(alpha = 0.085f))
                .border(1.dp, Color.White.copy(alpha = 0.28f), shape)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(27.dp).clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.17f))
                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                )
                Spacer(Modifier.size(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.fillMaxWidth(0.44f).height(7.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.90f)))
                    Box(Modifier.fillMaxWidth(0.27f).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.42f)))
                }
            }
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.28f)))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                repeat(3) { index ->
                    Box(
                        Modifier.weight(1f).height(28.dp).clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = if (index == 0) 0.14f else 0.065f))
                            .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(8.dp))
                    )
                }
            }
        }
    }
}
