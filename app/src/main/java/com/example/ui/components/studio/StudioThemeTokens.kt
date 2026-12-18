package com.example.ui.components.studio

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamBlueSoft
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamEmeraldBright
import com.example.ui.theme.ShamError
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSurfaceDark
import com.example.ui.theme.ShamSurfaceElevated
import com.example.ui.theme.ShamWarning

/**
 * Semantic dark-studio surface and track colors derived cleanly from Sham AI's core palette.
 */
object StudioThemeTokens {
    val CanvasBlack = Color(0xFF04060A)
    val WorkspaceBg = ShamObsidian
    val PanelBg = ShamSurfaceDark
    val CardBg = ShamSurfaceElevated
    val DockBg = Color(0xFF0A0F18)
    val SheetBg = Color(0xFF090E17)
    val TileBg = Color(0xFF121A28)
    val DividerSubtle = Color(0xFF1F2B3D)

    val AccentPrimary = ShamEmerald
    val AccentPrimaryBright = ShamEmeraldBright
    val AccentSecondary = ShamBlue
    val AccentSecondarySoft = ShamBlueSoft
    val CyanNeon = Color(0xFF00E5FF)
    val Danger = ShamError
    val Warning = ShamWarning

    val BrandGradient = Brush.horizontalGradient(
        listOf(ShamEmerald, CyanNeon, ShamBlue)
    )
    val BrandGlowGradient = Brush.linearGradient(
        listOf(ShamEmeraldBright, CyanNeon, ShamBlueSoft)
    )

    // Pink-only surface tokens dedicated strictly to the Effects Library panel (never tints preview/exports)
    val EffectsSheetPinkBg = Color(0xFF5A1437)
    val EffectsSheetPinkSurface = Color(0xFF701B46)
    val EffectsSheetPinkTile = Color(0xFF3E0C25)
    val EffectsSheetPinkDivider = Color(0xFFF472B6).copy(alpha = 0.35f)
    val EffectsSheetPinkAccent = Color(0xFFF472B6)
    val EffectsSheetPinkAccentBright = Color(0xFFFBCFE8)
    val EffectsSheetPinkGradient = Brush.horizontalGradient(
        listOf(Color(0xFFEC4899), Color(0xFFF472B6), Color(0xFFF9A8D4))
    )

    // Sleek CapCut-style matte dark surface tokens for the Effects Library sheet
    val CapCutSheetBg = Color(0xFF0F1013)
    val CapCutSheetSurface = Color(0xFF17181D)
    val CapCutSheetTile = Color(0xFF1F2027)
    val CapCutSheetDivider = Color(0xFF2B2C35)
    val CapCutSheetAccent = Color(0xFF00E5D4)
    val CapCutSheetRose = Color(0xFFFE2C55)
    val CapCutSheetTextMuted = Color(0xFF8E909C)
    val CapCutSheetAccentGradient = Brush.horizontalGradient(
        listOf(Color(0xFF00E5D4), ShamEmeraldBright)
    )

    // Distinct color coding for each timeline track
    val TrackVideo = Color(0xFF12352C)
    val TrackVideoBorder = ShamEmerald
    val TrackPip = Color(0xFF132C4A)
    val TrackPipBorder = ShamBlueSoft
    val TrackText = Color(0xFF3E2912)
    val TrackTextBorder = Color(0xFFF59E0B)
    val TrackSticker = Color(0xFF3B1B3B)
    val TrackStickerBorder = Color(0xFFEC4899)
    val TrackEffect = Color(0xFF281A45)
    val TrackEffectBorder = Color(0xFFA855F7)
    val TrackAudio = Color(0xFF0F3540)
    val TrackAudioBorder = Color(0xFF22D3EE)

    val ColorSwatches = listOf(
        0xFF080C12L, 0xFF000000L, 0xFFF8FAFC, 0xFF00E676L,
        0xFF00FF00L, 0xFF3B82F6L, 0xFF0000FFL, 0xFFF59E0BL,
        0xFFEF4444L, 0xFFEC4899L, 0xFFA855F7L, 0xFF14B8A6L
    )

    val ChromaSwatches = listOf(
        0xFF00FF00L to ("أخضر" to "Green"),
        0xFF0000FFL to ("أزرق" to "Blue"),
        0xFFFF00FFL to ("أرجواني" to "Magenta"),
        0xFF000000L to ("أسود" to "Black"),
        0xFFFFFFFFL to ("أبيض" to "White")
    )
}
