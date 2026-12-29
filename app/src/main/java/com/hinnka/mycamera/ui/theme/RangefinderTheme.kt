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
        RawRenderingEngine.Standard -> Color(0xFFFF6A1A)            // MSS 2 Signature Amber
        RawRenderingEngine.Hncs -> Color(0xFFFF9F1C)                // Hasselblad Warm Amber
        RawRenderingEngine.Leica -> Color(0xFFE30613)               // Leica Classic Red
        RawRenderingEngine.XiaomiLeicaAuth -> Color(0xFFDC2626)     // Xiaomi Leica Crimson
        RawRenderingEngine.Canon -> Color(0xFFEF4444)               // Canon Scarlet
        RawRenderingEngine.NikonRichPortrait -> Color(0xFFFFD400)   // Nikon Signature Yellow
        RawRenderingEngine.Lumix -> Color(0xFF38BDF8)               // Lumix Electric Blue
        RawRenderingEngine.SonyInspiredNatural -> Color(0xFFFF6B00) // Sony Alpha Orange
        RawRenderingEngine.SonySCinetone -> Color(0xFFFB923C)       // Sony S-Cinetone Copper
        RawRenderingEngine.ApplePhotonic -> Color(0xFF93C5FD)       // Titanium Silver-Blue
        RawRenderingEngine.GalaxyS26 -> Color(0xFF3B82F6)           // Galaxy Cobalt
        RawRenderingEngine.SamsungIvory -> Color(0xFF60A5FA)        // Samsung Sky Blue
        RawRenderingEngine.GooglePixelHdr -> Color(0xFF34D399)      // Pixel Mint-Teal
        RawRenderingEngine.OppoMaster -> Color(0xFFF59E0B)          // Oppo Warm Gold
        RawRenderingEngine.OppoLumoHasselblad -> Color(0xFFFF7A00)  // Lumo×Hasselblad Orange
        RawRenderingEngine.FujifilmClassicChrome -> Color(0xFF10B981) // Fuji Emerald
        RawRenderingEngine.FujifilmClassicNeg -> Color(0xFF059669)  // Fuji Classic Green
        RawRenderingEngine.FujifilmEterna -> Color(0xFF14B8A6)      // Fuji Eterna Teal
        RawRenderingEngine.RicohPositiveFilm -> Color(0xFFFB7185)   // Ricoh GR Rose-Coral
        RawRenderingEngine.Fotufilm -> Color(0xFF2EC4B6)            // Fotufilm Jade
        RawRenderingEngine.Spektrafilm -> Color(0xFFF97316)         // Spektrafilm Copper
        RawRenderingEngine.Kodak2383 -> Color(0xFFFACC15)           // Kodak Cinema Gold
        RawRenderingEngine.ArriReveal -> Color(0xFF0EA5E9)          // ARRI Broadcast Blue
        RawRenderingEngine.RedIpp2 -> Color(0xFFF43F5E)             // RED Scarlet
        RawRenderingEngine.VivoX500ProMax -> Color(0xFF00A8D6)      // vivo X500 Jewel Cyan-Teal
        RawRenderingEngine.VivoX500Natural -> Color(0xFF38BDF8)     // ZEISS Natural Sky Blue
        RawRenderingEngine.Aces2 -> Color(0xFF22D3EE)               // ACES Cyan
        RawRenderingEngine.OpenDRT -> Color(0xFFA78BFA)             // OpenDRT Violet
        RawRenderingEngine.AgX -> Color(0xFF818CF8)                 // AgX Indigo
        RawRenderingEngine.Jp2499 -> Color(0xFFC084FC)              // JP2499 Lavender
        RawRenderingEngine.DarktableSigmoid -> Color(0xFF2DD4BF)    // Sigmoid Aqua
        RawRenderingEngine.DarktableFilmic -> Color(0xFF34D399)     // Filmic Sage
        RawRenderingEngine.SoftPortrait -> Color(0xFFFDA4AF)        // Soft Portrait Blush
        RawRenderingEngine.NeutralTone -> Color(0xFFD4D4D8)         // Neutral Titanium
        RawRenderingEngine.SilverMonochrome -> Color(0xFFE5E7EB)    // Pure Brushed Silver
    }

    fun accentForModeOrScene(
        engine: RawRenderingEngine,
        isProfessionalMode: Boolean,
        activeTabName: String?,
        isConcert: Boolean,
        isMacro: Boolean,
        sceneCategory: String?,
    ): Color = when {
        isConcert -> Color(0xFFE879F9)                              // Stage Magenta
        isMacro -> Color(0xFF34D399)                                // Macro Leaf Emerald
        activeTabName == "VIDEO" -> Color(0xFFEF4444)               // Cinema Record Red
        activeTabName == "NIGHT" -> Color(0xFF818CF8)               // Moonlight Indigo
        activeTabName == "PORTRAIT" -> Color(0xFFFB7185)            // Portrait Rose-Gold
        sceneCategory == "RETRO_FILM" -> Color(0xFFF59E0B)          // Vintage Kodak Amber
        sceneCategory == "NIGHT" -> Color(0xFF818CF8)               // Night Indigo
        sceneCategory == "CINEMA" -> Color(0xFF22D3EE)              // Cinema Cyan
        sceneCategory == "NATURE" -> Color(0xFF10B981)              // Nature Emerald
        sceneCategory == "PEOPLE" -> Color(0xFFFB7185)              // People Warm Rose
        sceneCategory == "STREET" -> Color(0xFFFF6A1A)              // Street Amber
        isProfessionalMode -> accentForEngine(engine)
        else -> accentForEngine(engine)
    }
}

@Composable
fun rememberEngineAdaptiveAccent(
    engine: RawRenderingEngine,
    isProfessionalMode: Boolean = true,
    activeTabName: String? = null,
    isConcert: Boolean = false,
    isMacro: Boolean = false,
    sceneCategory: String? = null,
): State<Color> =
    animateColorAsState(
        targetValue = RangefinderColors.accentForModeOrScene(
            engine = engine,
            isProfessionalMode = isProfessionalMode,
            activeTabName = activeTabName,
            isConcert = isConcert,
            isMacro = isMacro,
            sceneCategory = sceneCategory,
        ),
        animationSpec = tween(durationMillis = 320),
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
