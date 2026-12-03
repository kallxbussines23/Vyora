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

// Liquid Glass: clear neutral crystal over a softly lit, non-solid backdrop.
private val LiquidGlassPalette = VyoraPalette(
    Color(0xFFFAFCEF), Color(0xFFF3F7E7), Color(0x18FFFFFF), Color(0x28FFFFFF),
    Color(0x28FFFFFF), Color(0x4AFFFFFF), Color(0xE0FFFFFF), Color(0x88FFFFFF),
    Color(0xFF65734B), Color(0xFF9AAE62), Color(0xFFFFFFFF), Color(0xFF303A27),
    Color(0xFF68735A), Color(0xFFB85E70), Color(0xFF71864A)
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
