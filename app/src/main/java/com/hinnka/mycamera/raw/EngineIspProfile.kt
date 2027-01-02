package com.hinnka.mycamera.raw

/**
 * Individual per-engine ISP tuning profile for all 33 RAW rendering engines so
 * luminance noise retention, chroma cleanliness, optical sharpening, and highlight
 * clipping thresholds authentically match each camera/film engine's character.
 *
 * No unsolicited grain, halation, or halo-prone blur is injected by default.
 */
data class EngineIspProfile(
    val lumaDenoiseMultiplier: Float = 1.0f,
    val chromaDenoiseMultiplier: Float = 1.0f,
    val sharpeningMultiplier: Float = 1.0f,
    val polyblurMode: PolyblurMode = PolyblurMode.OFF,
    val polyblurStrength: Float = 0.0f,
    val highlightClipThreshold: Float = 0.96f,
    val waveletFineDefault: Float = 0.0f,
    val waveletMediumDefault: Float = 0.0f,
    val filmGrainDefault: Float = 0.0f,
    val filmHalationDefault: Float = 0.0f,
) {
    companion object {
        fun forEngine(engine: RawRenderingEngine): EngineIspProfile = when (engine) {
            // Reference Adobe DCP baseline
            RawRenderingEngine.Standard -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.95f,
                chromaDenoiseMultiplier = 1.00f,
                sharpeningMultiplier = 0.95f,
                highlightClipThreshold = 0.96f,
            )

            // Hasselblad Natural Colour Solution (medium-format tonal smoothness, gradual highlight extension)
            RawRenderingEngine.Hncs -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.85f,
                chromaDenoiseMultiplier = 1.10f,
                sharpeningMultiplier = 0.78f,
                waveletFineDefault = 0.08f,
                waveletMediumDefault = 0.16f,
                highlightClipThreshold = 0.98f,
            )

            // Panasonic Lumix S9 (clean organic detail, neutral full-frame latitude)
            RawRenderingEngine.Lumix -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.88f,
                chromaDenoiseMultiplier = 1.06f,
                sharpeningMultiplier = 0.84f,
                highlightClipThreshold = 0.97f,
            )

            // Canon EOS R5 (skin-friendly luma denoise, Highlight Tone Priority headroom)
            RawRenderingEngine.Canon -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.98f,
                chromaDenoiseMultiplier = 1.08f,
                sharpeningMultiplier = 0.82f,
                highlightClipThreshold = 0.98f,
            )

            // Leica M9 CCD (organic fine-grain character, crisp optical acutance, clean chroma shadows)
            RawRenderingEngine.Leica -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.68f,
                chromaDenoiseMultiplier = 1.12f,
                sharpeningMultiplier = 0.90f,
                polyblurMode = PolyblurMode.SUBTLE,
                polyblurStrength = 0.35f,
                waveletFineDefault = 0.20f,
                waveletMediumDefault = 0.14f,
                highlightClipThreshold = 0.97f,
            )

            // OPPO Master / Find X8 Ultra (organic optical sharpness, deep dimensional shadows)
            RawRenderingEngine.OppoMaster -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.82f,
                chromaDenoiseMultiplier = 1.10f,
                sharpeningMultiplier = 0.82f,
                polyblurMode = PolyblurMode.SUBTLE,
                polyblurStrength = 0.28f,
                highlightClipThreshold = 0.97f,
            )

            // OPPO Lumo × Hasselblad (velvety shadows, true medium-format optical roll-off)
            RawRenderingEngine.OppoLumoHasselblad -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.78f,
                chromaDenoiseMultiplier = 1.12f,
                sharpeningMultiplier = 0.76f,
                waveletFineDefault = 0.10f,
                waveletMediumDefault = 0.18f,
                highlightClipThreshold = 0.98f,
            )

            // Apple Photonic (clean aggressive shadow lift control, dialed-back natural sharpening)
            RawRenderingEngine.ApplePhotonic -> EngineIspProfile(
                lumaDenoiseMultiplier = 1.04f,
                chromaDenoiseMultiplier = 1.10f,
                sharpeningMultiplier = 0.92f,
                highlightClipThreshold = 0.97f,
            )

            // Samsung Galaxy S26 (balanced dynamic range, reduced edge halos & less waxy shadows)
            RawRenderingEngine.GalaxyS26 -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.90f,
                chromaDenoiseMultiplier = 1.10f,
                sharpeningMultiplier = 0.94f,
                highlightClipThreshold = 0.97f,
            )

            // Samsung Ivory (creamy skin tones, warm ivory highlights, soft velvety contrast)
            RawRenderingEngine.SamsungIvory -> EngineIspProfile(
                lumaDenoiseMultiplier = 1.02f,
                chromaDenoiseMultiplier = 1.08f,
                sharpeningMultiplier = 0.92f,
                highlightClipThreshold = 0.95f,
            )

            RawRenderingEngine.GooglePixelHdr -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.95f,
                chromaDenoiseMultiplier = 1.15f,
                sharpeningMultiplier = 1.04f,
                polyblurMode = PolyblurMode.SUBTLE,
                polyblurStrength = 0.30f,
                waveletFineDefault = 0.16f,
                waveletMediumDefault = 0.10f,
                highlightClipThreshold = 0.96f,
            )

            RawRenderingEngine.NikonRichPortrait -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.90f,
                chromaDenoiseMultiplier = 1.05f,
                sharpeningMultiplier = 1.00f,
                polyblurMode = PolyblurMode.SUBTLE,
                polyblurStrength = 0.25f,
                waveletFineDefault = 0.12f,
                waveletMediumDefault = 0.12f,
                highlightClipThreshold = 0.94f,
            )

            RawRenderingEngine.XiaomiLeicaAuth -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.78f,
                chromaDenoiseMultiplier = 1.00f,
                sharpeningMultiplier = 0.85f,
                polyblurMode = PolyblurMode.SUBTLE,
                polyblurStrength = 0.30f,
                waveletFineDefault = 0.16f,
                waveletMediumDefault = 0.12f,
                highlightClipThreshold = 0.95f,
            )

            RawRenderingEngine.SonySCinetone -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.88f,
                chromaDenoiseMultiplier = 1.06f,
                sharpeningMultiplier = 0.76f,
                highlightClipThreshold = 0.98f,
            )

            RawRenderingEngine.FujifilmClassicChrome -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.80f,
                chromaDenoiseMultiplier = 1.02f,
                sharpeningMultiplier = 0.82f,
                highlightClipThreshold = 0.96f,
            )

            RawRenderingEngine.FujifilmClassicNeg -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.76f,
                chromaDenoiseMultiplier = 1.00f,
                sharpeningMultiplier = 0.86f,
                highlightClipThreshold = 0.98f,
            )

            RawRenderingEngine.FujifilmEterna -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.88f,
                chromaDenoiseMultiplier = 1.06f,
                sharpeningMultiplier = 0.70f,
                highlightClipThreshold = 0.95f,
            )

            RawRenderingEngine.RicohPositiveFilm -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.72f,
                chromaDenoiseMultiplier = 0.96f,
                sharpeningMultiplier = 0.96f,
                polyblurMode = PolyblurMode.SUBTLE,
                polyblurStrength = 0.32f,
                waveletFineDefault = 0.22f,
                waveletMediumDefault = 0.16f,
                highlightClipThreshold = 0.99f,
            )

            RawRenderingEngine.ArriReveal -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.80f,
                chromaDenoiseMultiplier = 1.10f,
                sharpeningMultiplier = 0.65f,
                highlightClipThreshold = 0.98f,
            )

            RawRenderingEngine.Kodak2383 -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.74f,
                chromaDenoiseMultiplier = 1.18f,
                sharpeningMultiplier = 0.72f,
                highlightClipThreshold = 0.96f,
            )

            RawRenderingEngine.RedIpp2 -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.85f,
                chromaDenoiseMultiplier = 1.15f,
                sharpeningMultiplier = 0.82f,
                highlightClipThreshold = 0.99f,
            )

            // vivo X500 Pro Max (clean bokeh, crisp high-acutance subject detail, soft highlight knee)
            RawRenderingEngine.VivoX500ProMax -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.80f,
                chromaDenoiseMultiplier = 1.08f,
                sharpeningMultiplier = 1.08f,
                polyblurMode = PolyblurMode.SUBTLE,
                polyblurStrength = 0.30f,
                waveletFineDefault = 0.18f,
                waveletMediumDefault = 0.14f,
                highlightClipThreshold = 0.96f,
            )

            // vivo X500 Natural (neutral balanced ZEISS Natural everyday profile)
            RawRenderingEngine.VivoX500Natural -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.90f,
                chromaDenoiseMultiplier = 1.05f,
                sharpeningMultiplier = 0.90f,
                highlightClipThreshold = 0.98f,
            )

            // Sony Inspired Natural (true-to-life optical texture, gentle chroma cleanup)
            RawRenderingEngine.SonyInspiredNatural -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.86f,
                chromaDenoiseMultiplier = 1.04f,
                sharpeningMultiplier = 0.94f,
                highlightClipThreshold = 0.96f,
            )

            // Neutral Tone (unprocessed faithful reference)
            RawRenderingEngine.NeutralTone -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.82f,
                chromaDenoiseMultiplier = 1.00f,
                sharpeningMultiplier = 0.78f,
                highlightClipThreshold = 0.97f,
            )

            // Soft Portrait (gentle skin smoothness, zero harsh sharpening)
            RawRenderingEngine.SoftPortrait -> EngineIspProfile(
                lumaDenoiseMultiplier = 1.02f,
                chromaDenoiseMultiplier = 1.06f,
                sharpeningMultiplier = 0.65f,
                highlightClipThreshold = 0.96f,
            )

            // Silver Monochrome (preserves organic silver-halide luminance grain, max chroma cleanup)
            RawRenderingEngine.SilverMonochrome -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.62f,
                chromaDenoiseMultiplier = 1.15f,
                sharpeningMultiplier = 0.96f,
                polyblurMode = PolyblurMode.SUBTLE,
                polyblurStrength = 0.28f,
                waveletFineDefault = 0.22f,
                waveletMediumDefault = 0.16f,
                highlightClipThreshold = 0.97f,
            )

            // Fotufilm (physical film emulation: preserve natural fine grain, soft optical edge)
            RawRenderingEngine.Fotufilm -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.72f,
                chromaDenoiseMultiplier = 1.06f,
                sharpeningMultiplier = 0.62f,
                highlightClipThreshold = 0.96f,
            )

            // Spektrafilm (spectral film simulation: preserve organic grain, gentle acutance)
            RawRenderingEngine.Spektrafilm -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.70f,
                chromaDenoiseMultiplier = 1.05f,
                sharpeningMultiplier = 0.58f,
                highlightClipThreshold = 0.96f,
            )

            // OpenDRT (cinema display transform: faithful linear texture, clean chroma)
            RawRenderingEngine.OpenDRT -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.80f,
                chromaDenoiseMultiplier = 1.06f,
                sharpeningMultiplier = 0.82f,
                highlightClipThreshold = 0.98f,
            )

            // AgX (scene-referred cinema transform: natural texture, zero edge halos)
            RawRenderingEngine.AgX -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.84f,
                chromaDenoiseMultiplier = 1.06f,
                sharpeningMultiplier = 0.80f,
                highlightClipThreshold = 0.97f,
            )

            // Darktable Sigmoid (filmic scene-referred: balanced texture preservation)
            RawRenderingEngine.DarktableSigmoid -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.86f,
                chromaDenoiseMultiplier = 1.06f,
                sharpeningMultiplier = 0.84f,
                highlightClipThreshold = 0.97f,
            )

            // Darktable Filmic (high dynamic range rolloff: clean shadows, fine texture)
            RawRenderingEngine.DarktableFilmic -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.88f,
                chromaDenoiseMultiplier = 1.06f,
                sharpeningMultiplier = 0.85f,
                highlightClipThreshold = 0.98f,
            )

            // ACES 2.0 Output Transform (JMh perceptual hue-locked cinema transform)
            RawRenderingEngine.Aces2 -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.82f,
                chromaDenoiseMultiplier = 1.06f,
                sharpeningMultiplier = 0.84f,
                highlightClipThreshold = 0.98f,
            )

            // JP2499 DRT (filmic shadow density, Abney-corrected purity attenuation)
            RawRenderingEngine.Jp2499 -> EngineIspProfile(
                lumaDenoiseMultiplier = 0.80f,
                chromaDenoiseMultiplier = 1.06f,
                sharpeningMultiplier = 0.82f,
                highlightClipThreshold = 0.98f,
            )
        }
    }
}
