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

// Liquid Glass: neutral smoked-glass foundation; lavender is only a restrained light accent.
private val LiquidGlassPalette = VyoraPalette(
    Color(0xFF111218), Color(0xFF1B1D26), Color(0x661B1D27), Color(0x80272A36),
    Color(0x38FFFFFF), Color(0x55FFFFFF), Color(0x8CFFFFFF), Color(0x45FFFFFF),
    Color(0xFFCBB9F4), Color(0xFF9D82D9), Color(0xFF191522), Color(0xFFF7F5FC),
    Color(0xFFE0DCEB), Color(0xFFFF91AE), Color(0xFF83E2D0)
)

object NexaColors {
    private var active by mutableStateOf(DefaultPalette)
    private var activeThemeId by mutableStateOf(THEME_DEFAULT)

    val IsLiquidGlass: Boolean get() = activeThemeId == THEME_LIQUID_GLASS

    fun applyTheme(themeId: String) {
        activeThemeId = themeId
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
