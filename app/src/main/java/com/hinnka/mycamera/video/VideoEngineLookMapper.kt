package com.hinnka.mycamera.video

import com.hinnka.mycamera.model.ColorRecipeParams
import com.hinnka.mycamera.raw.RawRenderingEngine

/**
 * Maps all 33 [RawRenderingEngine] signatures and live [VideoTuningController.VideoTuningConfig]
 * sliders directly onto [ColorRecipeParams], which executes in real time inside the Video GL
 * shader for both live preview and recorded video.
 */
object VideoEngineLookMapper {

    fun recipeForEngine(engine: RawRenderingEngine): ColorRecipeParams = when (engine) {
        RawRenderingEngine.GooglePixelHdr -> ColorRecipeParams(contrast = 1.06f, saturation = 0.98f, highlights = -0.18f, shadows = 0.14f, temperature = -0.02f)
        RawRenderingEngine.NikonRichPortrait -> ColorRecipeParams(contrast = 1.10f, saturation = 1.04f, highlights = -0.15f, shadows = 0.08f, temperature = 0.06f)
        RawRenderingEngine.XiaomiLeicaAuth -> ColorRecipeParams(exposure = -0.25f, contrast = 1.22f, saturation = 0.91f, highlights = -0.12f, shadows = -0.14f, vignette = -0.28f)
        RawRenderingEngine.SonySCinetone -> ColorRecipeParams(contrast = 1.10f, saturation = 1.02f, highlights = -0.26f, shadows = 0.06f, temperature = 0.02f)
        RawRenderingEngine.FujifilmClassicChrome -> ColorRecipeParams(contrast = 1.04f, saturation = 0.82f, fade = 0.06f, highlights = -0.20f, temperature = -0.04f)
        RawRenderingEngine.FujifilmClassicNeg -> ColorRecipeParams(contrast = 1.26f, saturation = 1.08f, fade = 0.05f, highlights = -0.10f, shadows = -0.08f, temperature = 0.08f, tint = 0.04f)
        RawRenderingEngine.FujifilmEterna -> ColorRecipeParams(contrast = 0.88f, saturation = 0.76f, fade = 0.10f, highlights = -0.28f, shadows = 0.16f)
        RawRenderingEngine.RicohPositiveFilm -> ColorRecipeParams(contrast = 1.30f, saturation = 1.16f, shadows = -0.18f, highlights = 0.05f, clarity = 0.18f)
        RawRenderingEngine.ArriReveal -> ColorRecipeParams(contrast = 0.96f, saturation = 0.92f, fade = 0.04f, highlights = -0.32f, shadows = 0.14f, temperature = 0.02f)
        RawRenderingEngine.Kodak2383 -> ColorRecipeParams(contrast = 1.28f, saturation = 1.06f, highlights = -0.16f, shadows = -0.18f, temperature = 0.10f, tint = -0.02f)
        RawRenderingEngine.RedIpp2 -> ColorRecipeParams(contrast = 1.18f, saturation = 1.06f, highlights = -0.24f, shadows = -0.06f, clarity = 0.10f)
        RawRenderingEngine.VivoX500ProMax -> ColorRecipeParams(exposure = -0.10f, contrast = 1.16f, saturation = 1.12f, highlights = -0.22f, shadows = -0.10f, temperature = 0.06f, tint = -0.02f, clarity = 0.22f, vignette = -0.22f)
        RawRenderingEngine.VivoX500Natural -> ColorRecipeParams(contrast = 1.04f, saturation = 1.01f, highlights = -0.18f, shadows = 0.06f, temperature = 0.02f)
        RawRenderingEngine.ApplePhotonic -> ColorRecipeParams(contrast = 1.04f, saturation = 0.97f, highlights = -0.20f, shadows = 0.12f, temperature = 0.03f)
        RawRenderingEngine.GalaxyS26 -> ColorRecipeParams(contrast = 1.08f, saturation = 1.05f, highlights = -0.14f, shadows = 0.08f)
        RawRenderingEngine.SamsungIvory -> ColorRecipeParams(contrast = 0.94f, saturation = 0.92f, fade = 0.06f, highlights = -0.22f, shadows = 0.10f, temperature = 0.08f)
        RawRenderingEngine.OppoMaster -> ColorRecipeParams(contrast = 1.10f, saturation = 1.02f, highlights = -0.18f, shadows = -0.04f)
        RawRenderingEngine.OppoLumoHasselblad -> ColorRecipeParams(contrast = 1.08f, saturation = 0.98f, highlights = -0.22f, shadows = -0.06f, clarity = 0.08f)
        RawRenderingEngine.Hncs -> ColorRecipeParams(contrast = 1.02f, saturation = 0.98f, highlights = -0.16f, shadows = 0.06f)
        RawRenderingEngine.Canon -> ColorRecipeParams(contrast = 1.06f, saturation = 1.02f, temperature = 0.05f, tint = 0.03f)
        RawRenderingEngine.Leica -> ColorRecipeParams(contrast = 1.18f, saturation = 0.96f, shadows = -0.10f, clarity = 0.12f, vignette = -0.16f)
        RawRenderingEngine.Lumix -> ColorRecipeParams(contrast = 1.05f, saturation = 0.96f, highlights = -0.16f, shadows = 0.08f)
        RawRenderingEngine.AgX -> ColorRecipeParams(contrast = 1.08f, saturation = 0.92f, highlights = -0.28f, shadows = 0.06f)
        RawRenderingEngine.OpenDRT -> ColorRecipeParams(contrast = 1.04f, saturation = 0.94f, highlights = -0.26f, shadows = 0.08f)
        RawRenderingEngine.Aces2 -> ColorRecipeParams(contrast = 1.06f, saturation = 0.96f, highlights = -0.30f, shadows = 0.06f)
        RawRenderingEngine.Jp2499 -> ColorRecipeParams(contrast = 1.14f, saturation = 1.02f, highlights = -0.22f, shadows = -0.06f)
        RawRenderingEngine.DarktableFilmic -> ColorRecipeParams(contrast = 1.06f, saturation = 0.95f, highlights = -0.24f, shadows = 0.04f)
        RawRenderingEngine.DarktableSigmoid -> ColorRecipeParams(contrast = 1.08f, saturation = 0.98f, highlights = -0.22f)
        RawRenderingEngine.SilverMonochrome -> ColorRecipeParams(contrast = 1.24f, saturation = 0f, shadows = -0.12f, clarity = 0.18f)
        RawRenderingEngine.SoftPortrait -> ColorRecipeParams(contrast = 0.94f, saturation = 0.96f, highlights = -0.18f, shadows = 0.12f, softLight = 0.12f)
        RawRenderingEngine.NeutralTone -> ColorRecipeParams()
        RawRenderingEngine.SonyInspiredNatural -> ColorRecipeParams(contrast = 1.04f, saturation = 0.98f, highlights = -0.14f)
        RawRenderingEngine.Standard -> ColorRecipeParams()
        RawRenderingEngine.Fotufilm -> ColorRecipeParams(contrast = 1.12f, saturation = 1.04f, fade = 0.04f, highlights = -0.20f)
        RawRenderingEngine.Spektrafilm -> ColorRecipeParams(contrast = 1.10f, saturation = 1.02f, fade = 0.05f, highlights = -0.18f)
    }

    /** Combines an optional selected engine look with live [VideoTuningController.VideoTuningConfig] sliders. */
    fun toLiveColorRecipe(cfg: VideoTuningController.VideoTuningConfig): ColorRecipeParams {
        val base = cfg.selectedEngineLookName
            ?.let { name -> RawRenderingEngine.entries.firstOrNull { it.name == name } }
            ?.let(::recipeForEngine)
            ?: ColorRecipeParams()
        return base.copy(
            contrast = (base.contrast + cfg.contrast / 100f).coerceIn(0.5f, 1.5f),
            saturation = (base.saturation + cfg.saturation / 50f).coerceIn(0f, 2f),
            highlights = (base.highlights + cfg.highlights / 50f).coerceIn(-1f, 1f),
            shadows = (base.shadows + cfg.shadows / 50f).coerceIn(-1f, 1f),
            temperature = (base.temperature + cfg.warmth / 50f).coerceIn(-1f, 1f),
            tint = (base.tint + cfg.tint / 50f).coerceIn(-1f, 1f),
            sharpness = ((cfg.sharpening - 0.35f) * 1.5f).coerceIn(-1f, 1f),
        )
    }
}
