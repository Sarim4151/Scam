package com.hinnka.mycamera.camera

import com.hinnka.mycamera.lut.FilmEmulationParams
import com.hinnka.mycamera.lut.NaturalPortraitTextureParams
import com.hinnka.mycamera.lut.OpticalBokehProfile
import com.hinnka.mycamera.lut.OpticalFilterParams
import com.hinnka.mycamera.lut.ProMistStrength
import com.hinnka.mycamera.raw.RawRenderingEngine

/**
 * Complete physical camera "Soul" profile bundling color engine, aspect framing,
 * film grain/halation, optical diffusion, portrait texture, and vintage bokeh character.
 */
data class CameraSoulProfile(
    val id: String,
    val name: String,
    val subtitle: String,
    val engine: RawRenderingEngine,
    val aspectRatio: AspectRatio? = null,
    val film: FilmEmulationParams = FilmEmulationParams(),
    val optical: OpticalFilterParams = OpticalFilterParams(),
    val portraitTexture: NaturalPortraitTextureParams = NaturalPortraitTextureParams.OFF,
    val bokehProfile: OpticalBokehProfile = OpticalBokehProfile.OFF,
    val enableZeroDce: Boolean = false,
) {
    companion object {
        val ALL = listOf(
            CameraSoulProfile(
                id = "leica_m9",
                name = "Leica M9",
                subtitle = "3:2 warm micro-contrast · fine organic grain",
                engine = RawRenderingEngine.Leica,
                aspectRatio = AspectRatio.RATIO_3_2,
                film = FilmEmulationParams(grainAmount = 0.14f, halationAmount = 0f),
            ),
            CameraSoulProfile(
                id = "xpan_street",
                name = "XPan Street",
                subtitle = "65:24 panoramic · HNCS medium-format tones",
                engine = RawRenderingEngine.Hncs,
                aspectRatio = AspectRatio.XPAN,
            ),
            CameraSoulProfile(
                id = "cine_65mm",
                name = "Cine 65mm",
                subtitle = "16:9 JP2499 filmic · Pro-Mist 1/8 · halation",
                engine = RawRenderingEngine.Jp2499,
                aspectRatio = AspectRatio.RATIO_16_9,
                film = FilmEmulationParams(grainAmount = 0.12f, halationAmount = 0.16f),
                optical = OpticalFilterParams(proMist = ProMistStrength.ONE_EIGHTH),
            ),
            CameraSoulProfile(
                id = "night_noir",
                name = "Night Noir",
                subtitle = "Silver monochrome · deep shadows · silver grain",
                engine = RawRenderingEngine.SilverMonochrome,
                aspectRatio = AspectRatio.RATIO_3_2,
                film = FilmEmulationParams(grainAmount = 0.24f, halationAmount = 0f),
                enableZeroDce = true,
            ),
            CameraSoulProfile(
                id = "portrait_studio",
                name = "Portrait Studio",
                subtitle = "Canon skin tones · Natural Texture · Helios swirl",
                engine = RawRenderingEngine.Canon,
                aspectRatio = AspectRatio.RATIO_4_3,
                portraitTexture = NaturalPortraitTextureParams.NATURAL_PRO,
                bokehProfile = OpticalBokehProfile.SWIRLY_HELIOS,
            ),
            CameraSoulProfile(
                id = "true_hdr",
                name = "True HDR",
                subtitle = "ACES 2.0 JMh · RGC neon protection · OkLCh gamut",
                engine = RawRenderingEngine.Aces2,
                aspectRatio = AspectRatio.RATIO_4_3,
            ),
        )
    }
}

/**
 * Pure-math Smart Scene Engine Auto-Selector: recommends the strongest rendering engine
 * using live histogram highlight/shadow clipping, detected subject presence, and shooting mode.
 */
object SmartEngineSelector {
    data class Recommendation(
        val engine: RawRenderingEngine,
        val reason: String,
    )

    fun recommend(
        highlightRatio: Float,
        shadowRatio: Float,
        hasFaceOrSubject: Boolean,
        isNight: Boolean,
        isVideo: Boolean,
    ): Recommendation = when {
        isVideo -> Recommendation(RawRenderingEngine.Jp2499, "Filmic shadow density & smooth highlight rolloff")
        isNight -> Recommendation(RawRenderingEngine.OppoLumoHasselblad, "Velvety night shadows & controlled neon LEDs")
        highlightRatio > 0.12f -> Recommendation(RawRenderingEngine.Aces2, "Bright highlights · ACES RGC hue-locked protection")
        hasFaceOrSubject -> Recommendation(RawRenderingEngine.Canon, "Detected subject · flattering natural skin tones")
        shadowRatio > 0.18f -> Recommendation(RawRenderingEngine.OpenDRT, "High contrast scene · clean shadow toe")
        else -> Recommendation(RawRenderingEngine.Hncs, "Balanced scene · Hasselblad natural color")
    }
}

/**
 * Automatic mode-aware defaults applied when switching camera modes (`PHOTO`, `PORTRAIT`,
 * `NIGHT`, `PRO`, `VIDEO`) so each mode immediately starts with its strongest tuning.
 */
object ModeAutoPreset {
    fun forTabName(tabName: String): CameraSoulProfile = when (tabName.uppercase()) {
        "PORTRAIT" -> CameraSoulProfile(
            id = "mode_portrait",
            name = "Portrait Auto",
            subtitle = "Canon skin tones · Natural Texture · Helios bokeh",
            engine = RawRenderingEngine.Canon,
            portraitTexture = NaturalPortraitTextureParams.NATURAL_PRO,
            bokehProfile = OpticalBokehProfile.SWIRLY_HELIOS,
        )
        "NIGHT" -> CameraSoulProfile(
            id = "mode_night",
            name = "Night Auto",
            subtitle = "Oppo LUMO×H · velvety shadows · low-light lift",
            engine = RawRenderingEngine.OppoLumoHasselblad,
            enableZeroDce = true,
        )
        "PRO" -> CameraSoulProfile(
            id = "mode_pro",
            name = "Pro Auto",
            subtitle = "ACES 2.0 · RGC neon protection · clean reference",
            engine = RawRenderingEngine.Aces2,
        )
        "VIDEO" -> CameraSoulProfile(
            id = "mode_video",
            name = "Video Auto",
            subtitle = "JP2499 DRT · filmic cinema rolloff",
            engine = RawRenderingEngine.Jp2499,
        )
        else -> CameraSoulProfile(
            id = "mode_photo",
            name = "Photo Auto",
            subtitle = "HNCS natural color · clean optics",
            engine = RawRenderingEngine.Hncs,
        )
    }
}
