package com.hinnka.mycamera.raw

/**
 * Per-engine ISP tuning profile so noise reduction, detail/micro-contrast,
 * highlight recovery, and film grain/halation adapt authentically to each
 * of the 19 RAW rendering engines.
 */
data class EngineIspProfile(
    val lumaDenoiseMultiplier: Float = 1.0f,
    val chromaDenoiseMultiplier: Float = 1.0f,
    val polyblurMode: PolyblurMode = PolyblurMode.OFF,
    val polyblurStrength: Float = 0.0f,
    val highlightClipThreshold: Float = 0.96f,
    val waveletFineDefault: Float = 0.0f,
    val waveletMediumDefault: Float = 0.0f,
    val filmGrainDefault: Float = 0.0f,
    val filmHalationDefault: Float = 0.0f,
) {
    companion object {
        private val LEICA_MONOCHROME = EngineIspProfile(
            lumaDenoiseMultiplier = 0.72f,
            chromaDenoiseMultiplier = 1.05f,
            polyblurMode = PolyblurMode.OFF,
            polyblurStrength = 0.0f,
            highlightClipThreshold = 0.97f,
        )

        private val HASSELBLAD_OPPO = EngineIspProfile(
            lumaDenoiseMultiplier = 0.82f,
            chromaDenoiseMultiplier = 1.05f,
            polyblurMode = PolyblurMode.OFF,
            polyblurStrength = 0.0f,
            highlightClipThreshold = 0.96f,
        )

        private val FILM_SIM = EngineIspProfile(
            lumaDenoiseMultiplier = 0.75f,
            chromaDenoiseMultiplier = 1.05f,
            polyblurMode = PolyblurMode.OFF,
            polyblurStrength = 0.0f,
            highlightClipThreshold = 0.96f,
        )

        private val COMPUTATIONAL_CLEAN = EngineIspProfile(
            lumaDenoiseMultiplier = 0.92f,
            chromaDenoiseMultiplier = 1.08f,
            polyblurMode = PolyblurMode.OFF,
            polyblurStrength = 0.0f,
            highlightClipThreshold = 0.96f,
        )

        private val BALANCED_NATURAL = EngineIspProfile(
            lumaDenoiseMultiplier = 0.88f,
            chromaDenoiseMultiplier = 1.0f,
            polyblurMode = PolyblurMode.OFF,
            polyblurStrength = 0.0f,
            highlightClipThreshold = 0.96f,
        )

        fun forEngine(engine: RawRenderingEngine): EngineIspProfile = when (engine) {
            RawRenderingEngine.Leica,
            RawRenderingEngine.SilverMonochrome,
            RawRenderingEngine.OpenDRT -> LEICA_MONOCHROME

            RawRenderingEngine.OppoLumoHasselblad,
            RawRenderingEngine.OppoMaster,
            RawRenderingEngine.Hncs -> HASSELBLAD_OPPO

            RawRenderingEngine.Spektrafilm,
            RawRenderingEngine.Fotufilm -> FILM_SIM

            RawRenderingEngine.ApplePhotonic,
            RawRenderingEngine.GalaxyS26,
            RawRenderingEngine.SoftPortrait -> COMPUTATIONAL_CLEAN

            RawRenderingEngine.Standard,
            RawRenderingEngine.Canon,
            RawRenderingEngine.Lumix,
            RawRenderingEngine.SonyInspiredNatural,
            RawRenderingEngine.NeutralTone,
            RawRenderingEngine.AgX,
            RawRenderingEngine.DarktableSigmoid,
            RawRenderingEngine.DarktableFilmic -> BALANCED_NATURAL
        }
    }
}
