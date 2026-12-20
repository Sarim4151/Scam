package com.hinnka.mycamera.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Obsidian Rangefinder design system: pure OLED #000000 aesthetic, smoked-glass pills,
 * 1.dp hairline borders, monospace tabular numerals, and Anodized Vermilion accent.
 */
object RangefinderColors {
    val ObsidianBlack = Color(0xFF000000)
    val SmokedGlassSurface = Color(0xAD121212)
    val FrostedSheetSurface = Color(0xE60B0B0B)
    val HairlineBorder = Color(0xFF2A2A2A)
    val PrimaryText = Color(0xFFF5F5F5)
    val MutedSecondary = Color(0xFF8A8A8A)
    val AnodizedVermilion = Color(0xFFFF4D36)
    val LevelSnapGreen = Color(0xFF4CD964)
}

object RangefinderTypography {
    val TabularTelemetry = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        fontFeatureSettings = "tnum",
        color = RangefinderColors.PrimaryText,
    )

    val TabularReadout = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        fontFeatureSettings = "tnum",
        color = RangefinderColors.PrimaryText,
    )

    val ModeLabel = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        letterSpacing = 1.1.sp,
        color = RangefinderColors.PrimaryText,
    )
}

fun Modifier.rangefinderPillSurface(
    accentActive: Boolean = false,
): Modifier = this
    .clip(RoundedCornerShape(50))
    .background(RangefinderColors.SmokedGlassSurface)
    .border(
        width = 1.dp,
        color = if (accentActive) RangefinderColors.AnodizedVermilion else RangefinderColors.HairlineBorder,
        shape = RoundedCornerShape(50),
    )
