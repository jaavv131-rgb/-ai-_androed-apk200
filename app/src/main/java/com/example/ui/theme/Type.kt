package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp

fun buildShamTypography(
    displayOption: ArabicFontOption = ArabicFontOption.THULUTH,
    bodyOption: ArabicFontOption = ArabicFontOption.CAIRO,
    applySelectedToAll: Boolean = true,
    fontScale: Float = 1.0f,
    fontWeightLevel: Int = 400
): Typography {
    val titleFamily = displayOption.toFontFamily()
    val bodyFamily = if (applySelectedToAll) titleFamily else bodyOption.toFontFamily()
    val baseWeight = when {
        fontWeightLevel <= 350 -> FontWeight.Light
        fontWeightLevel <= 450 -> FontWeight.Normal
        fontWeightLevel <= 550 -> FontWeight.Medium
        fontWeightLevel <= 650 -> FontWeight.SemiBold
        else -> FontWeight.Bold
    }
    val safeLineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.None
    )
    @Suppress("DEPRECATION")
    val platformStyle = PlatformTextStyle(includeFontPadding = true)

    val titleMult = displayOption.recommendedLineMultiplier
    val bodyMult = if (applySelectedToAll) {
        displayOption.recommendedLineMultiplier
    } else {
        bodyOption.recommendedLineMultiplier
    }

    fun spScaled(size: Float) = (size * fontScale).sp

    return Typography(
        displayLarge = TextStyle(
            fontFamily = titleFamily,
            fontWeight = FontWeight.Bold,
            fontSize = spScaled(34f),
            lineHeight = spScaled(34f * titleMult),
            platformStyle = platformStyle,
            lineHeightStyle = safeLineHeightStyle
        ),
        displayMedium = TextStyle(
            fontFamily = titleFamily,
            fontWeight = FontWeight.Bold,
            fontSize = spScaled(30f),
            lineHeight = spScaled(30f * titleMult),
            platformStyle = platformStyle,
            lineHeightStyle = safeLineHeightStyle
        ),
        displaySmall = TextStyle(
            fontFamily = titleFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = spScaled(28f),
            lineHeight = spScaled(28f * titleMult),
            platformStyle = platformStyle,
            lineHeightStyle = safeLineHeightStyle
        ),
        headlineLarge = TextStyle(
            fontFamily = titleFamily,
            fontWeight = FontWeight.Bold,
            fontSize = spScaled(26f),
            lineHeight = spScaled(26f * titleMult),
            platformStyle = platformStyle,
            lineHeightStyle = safeLineHeightStyle
        ),
        headlineMedium = TextStyle(
            fontFamily = titleFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = spScaled(22f),
            lineHeight = spScaled(22f * titleMult),
            platformStyle = platformStyle,
            lineHeightStyle = safeLineHeightStyle
        ),
        headlineSmall = TextStyle(
            fontFamily = titleFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = spScaled(20f),
            lineHeight = spScaled(20f * titleMult),
            platformStyle = platformStyle,
            lineHeightStyle = safeLineHeightStyle
        ),
        titleLarge = TextStyle(
            fontFamily = titleFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = spScaled(20f),
            lineHeight = spScaled(20f * titleMult),
            platformStyle = platformStyle,
            lineHeightStyle = safeLineHeightStyle
        ),
        titleMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = spScaled(16f),
            lineHeight = spScaled(16f * bodyMult),
            platformStyle = platformStyle,
            lineHeightStyle = safeLineHeightStyle
        ),
        titleSmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = spScaled(14f),
            lineHeight = spScaled(14f * bodyMult),
            platformStyle = platformStyle,
            lineHeightStyle = safeLineHeightStyle
        ),
        bodyLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = baseWeight,
            fontSize = spScaled(16f),
            lineHeight = spScaled(16f * bodyMult),
            platformStyle = platformStyle,
            lineHeightStyle = safeLineHeightStyle
        ),
        bodyMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = baseWeight,
            fontSize = spScaled(14f),
            lineHeight = spScaled(14f * bodyMult),
            platformStyle = platformStyle,
            lineHeightStyle = safeLineHeightStyle
        ),
        bodySmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = baseWeight,
            fontSize = spScaled(12f),
            lineHeight = spScaled(12f * bodyMult),
            platformStyle = platformStyle,
            lineHeightStyle = safeLineHeightStyle
        ),
        labelLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = spScaled(14f),
            lineHeight = spScaled(14f * bodyMult),
            platformStyle = platformStyle,
            lineHeightStyle = safeLineHeightStyle
        ),
        labelMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = spScaled(12f),
            lineHeight = spScaled(12f * bodyMult),
            platformStyle = platformStyle,
            lineHeightStyle = safeLineHeightStyle
        ),
        labelSmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = spScaled(11f),
            lineHeight = spScaled(11f * bodyMult),
            platformStyle = platformStyle,
            lineHeightStyle = safeLineHeightStyle
        )
    )
}
