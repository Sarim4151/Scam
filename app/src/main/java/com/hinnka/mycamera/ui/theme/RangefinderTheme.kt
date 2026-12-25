package com.hinnka.mycamera.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.raw.RawRenderingEngine

/**
 * Obsidian Rangefinder design system: pure OLED #000000 aesthetic, smoked-glass pills,
 * 1.dp hairline borders, monospace tabular numerals, and Engine-Adaptive Accent.
 */
object RangefinderColors {
    val ObsidianBlack = Color(0xFF000000)
    val SmokedGlassSurface = Color(0x66121212)
    val FrostedSheetSurface = Color(0xF0101010)
    val HairlineBorder = Color(0x36FFFFFF)
    val PrimaryText = Color(0xFFF5F5F5)
    val MutedSecondary = Color(0xFF8A8A8A)

    val AnodizedVermilion = Color(0xFFFF4D36)
    val HasselbladOrange = Color(0xFFFF7A00)
    val FilmJade = Color(0xFF2EC4B6)
    val BrushedSilver = Color(0xFFE5E7EB)
    val IceBlue = Color(0xFF60A5FA)
    val LevelSnapGreen = Color(0xFF4CD964)

    fun accentForEngine(engine: RawRenderingEngine): Color = when (engine) {
        RawRenderingEngine.Leica,
        RawRenderingEngine.OpenDRT,
        RawRenderingEngine.Aces2,
        RawRenderingEngine.Jp2499 -> AnodizedVermilion
        RawRenderingEngine.OppoLumoHasselblad,
        RawRenderingEngine.OppoMaster,
        RawRenderingEngine.Hncs -> HasselbladOrange
        RawRenderingEngine.Fotufilm,
        RawRenderingEngine.Spektrafilm -> FilmJade
        RawRenderingEngine.SilverMonochrome -> BrushedSilver
        RawRenderingEngine.SonyInspiredNatural,
        RawRenderingEngine.GalaxyS26,
        RawRenderingEngine.SamsungIvory,
        RawRenderingEngine.ApplePhotonic -> IceBlue
        else -> AnodizedVermilion
    }
}

@Composable
fun rememberEngineAdaptiveAccent(engine: RawRenderingEngine): State<Color> =
    animateColorAsState(
        targetValue = RangefinderColors.accentForEngine(engine),
        animationSpec = tween(durationMillis = 280),
        label = "EngineAdaptiveAccent",
    )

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
    accentColor: Color = RangefinderColors.AnodizedVermilion,
): Modifier = this
    .clip(RoundedCornerShape(50))
    .background(RangefinderColors.SmokedGlassSurface)
    .border(
        width = 1.dp,
        color = if (accentActive) accentColor else RangefinderColors.HairlineBorder,
        shape = RoundedCornerShape(50),
    )
