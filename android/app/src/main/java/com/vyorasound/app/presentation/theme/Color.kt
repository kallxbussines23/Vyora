package com.vyorasound.app.presentation.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

private data class VyoraPalette(
    val background: Color, val backgroundElevated: Color, val surface: Color, val surfaceHigh: Color,
    val glass: Color, val glassStrong: Color, val glassBorder: Color, val glassBorderSubtle: Color,
    val primary: Color, val accent: Color, val onPrimary: Color, val textPrimary: Color,
    val textSecondary: Color, val error: Color, val success: Color
)

private val DefaultPalette = VyoraPalette(
    Color(0xFF09090D), Color(0xFF101016), Color(0xFF15151D), Color(0xFF20202A),
    Color(0x16FFFFFF), Color(0x22FFFFFF), Color(0x30FFFFFF), Color(0x18FFFFFF),
    Color(0xFFC1ADFF), Color(0xFF927CE8), Color(0xFF171022), Color(0xFFF7F5FB),
    Color(0xFFB7B2C2), Color(0xFFFF8198), Color(0xFF72D8C2)
)

// Liquid Glass: violet is the visual foundation; translucent lavender layers provide the glass effect.
private val LiquidGlassPalette = VyoraPalette(
    Color(0xFF211333), Color(0xFF2B1942), Color(0xB85B3B82), Color(0xD06B4795),
    Color(0x40DCC8FF), Color(0x66DCC8FF), Color(0xA6FFFFFF), Color(0x58E8D9FF),
    Color(0xFFB58AFF), Color(0xFFD5B8FF), Color(0xFF241336), Color(0xFFFFFAFF),
    Color(0xFFE0D0F2), Color(0xFFFF91AE), Color(0xFF83E2D0)
)

object NexaColors {
    private var active by mutableStateOf(DefaultPalette)

    fun applyTheme(themeId: String) {
        active = if (themeId == THEME_LIQUID_GLASS) LiquidGlassPalette else DefaultPalette
    }

    val Background get() = active.background
    val BackgroundElevated get() = active.backgroundElevated
    val Surface get() = active.surface
    val SurfaceHigh get() = active.surfaceHigh
    val Glass get() = active.glass
    val GlassStrong get() = active.glassStrong
    val GlassBorder get() = active.glassBorder
    val GlassBorderSubtle get() = active.glassBorderSubtle
    val Primary get() = active.primary
    val Accent get() = active.accent
    val OnPrimary get() = active.onPrimary
    val TextPrimary get() = active.textPrimary
    val TextSecondary get() = active.textSecondary
    val Error get() = active.error
    val Success get() = active.success
}

const val THEME_DEFAULT = "default"
const val THEME_LIQUID_GLASS = "liquid_glass"
