package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val ShamDarkColorScheme = darkColorScheme(
    primary = ShamEmerald,
    onPrimary = ShamObsidian,
    primaryContainer = ShamSurfaceElevated,
    onPrimaryContainer = ShamEmeraldBright,
    secondary = ShamBlue,
    onSecondary = ShamSilverBright,
    secondaryContainer = ShamSurfaceElevated,
    onSecondaryContainer = ShamBlueSoft,
    tertiary = ShamSilver,
    onTertiary = ShamObsidian,
    background = ShamObsidian,
    onBackground = ShamSilverBright,
    surface = ShamSurfaceDark,
    onSurface = ShamSilverBright,
    surfaceVariant = ShamSurfaceElevated,
    onSurfaceVariant = ShamSilverMuted,
    outline = ShamEmerald,
    outlineVariant = ShamBlue,
    error = ShamError,
    onError = ShamSilverBright
)

val ShamShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

data class ShamTypographyPrefs(
    val selectedFont: ArabicFontOption = ArabicFontOption.THULUTH,
    val applyToAllText: Boolean = false,
    val applyThuluthToChats: Boolean = false,
    val fontScale: Float = 1.0f,
    val fontWeightLevel: Int = 400
)

val LocalShamTypographyPrefs = staticCompositionLocalOf { ShamTypographyPrefs() }

@Composable
fun ShamAITheme(
    typographyPrefs: ShamTypographyPrefs = ShamTypographyPrefs(),
    content: @Composable () -> Unit
) {
    val typography = buildShamTypography(
        displayOption = typographyPrefs.selectedFont,
        bodyOption = if (typographyPrefs.applyToAllText) typographyPrefs.selectedFont else ArabicFontOption.CAIRO,
        applySelectedToAll = typographyPrefs.applyToAllText,
        fontScale = typographyPrefs.fontScale,
        fontWeightLevel = typographyPrefs.fontWeightLevel
    )

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalShamTypographyPrefs provides typographyPrefs
    ) {
        MaterialTheme(
            colorScheme = ShamDarkColorScheme,
            typography = typography,
            shapes = ShamShapes
        ) {
            ProvideTextStyle(value = typography.bodyLarge, content = content)
        }
    }
}
