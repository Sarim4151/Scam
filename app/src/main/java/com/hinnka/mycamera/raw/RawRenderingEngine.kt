package com.hinnka.mycamera.raw

const val RAW_RENDERING_ENGINE_DEFAULT_EXPOSURE_EV = 0f

enum class RawExposureCompensationDomain {
    Curve,
    Linear
}

enum class RawRenderingEngine(
    val shaderId: Int,
    val workingColorSpace: ColorSpace,
    val defaultExposureCompensationEv: Float,
    val exposureCompensationDomain: RawExposureCompensationDomain
) {
    Standard(
        shaderId = 0,
        workingColorSpace = ColorSpace.ProPhoto,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Curve
    ),
    Hncs(
        shaderId = 6,
        workingColorSpace = ColorSpace.HNCS,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    Lumix(
        shaderId = 7,
        // Output/adjustment space only: calibration maps source WB camera RGB
        // to S9 camera RGB before the PhotoStyle curve/LUT, without sRGB encoding.
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    Canon(
        shaderId = 8,
        // Output/adjustment space; the renderer owns its Picture Style input domain.
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    Leica(
        shaderId = 10,
        // Output/adjustment space; M9's matrix/LUT stage consumes WB camera RGB.
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    OppoMaster(
        shaderId = 12,
        workingColorSpace = ColorSpace.DisplayP3,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    AgX(
        shaderId = 1,
        workingColorSpace = ColorSpace.BT2020,
        defaultExposureCompensationEv = RAW_RENDERING_ENGINE_DEFAULT_EXPOSURE_EV,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    /**
     * Fotufilm physically based film simulation (docs/fotufilm-rendering-engine.md). Scene light
     * enters as linear Rec.2020; the print leaves as linear Display P3.
     */
    Fotufilm(
        shaderId = 11,
        workingColorSpace = ColorSpace.BT2020,
        defaultExposureCompensationEv = RAW_RENDERING_ENGINE_DEFAULT_EXPOSURE_EV,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    Spektrafilm(
        shaderId = 2,
        workingColorSpace = ColorSpace.ProPhoto,
        defaultExposureCompensationEv = RAW_RENDERING_ENGINE_DEFAULT_EXPOSURE_EV,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    DarktableSigmoid(
        shaderId = 3,
        workingColorSpace = ColorSpace.BT2020,
        defaultExposureCompensationEv = RAW_RENDERING_ENGINE_DEFAULT_EXPOSURE_EV,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    DarktableFilmic(
        shaderId = 4,
        workingColorSpace = ColorSpace.BT2020,
        defaultExposureCompensationEv = RAW_RENDERING_ENGINE_DEFAULT_EXPOSURE_EV,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    NeutralTone(
        shaderId = 13,
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    SoftPortrait(
        shaderId = 14,
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    SilverMonochrome(
        shaderId = 15,
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    SonyInspiredNatural(
        shaderId = 16,
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    OpenDRT(
        shaderId = 17,
        workingColorSpace = ColorSpace.BT2020,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    ApplePhotonic(
        shaderId = 18,
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    OppoLumoHasselblad(
        shaderId = 19,
        workingColorSpace = ColorSpace.DisplayP3,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    GalaxyS26(
        shaderId = 20,
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    Aces2(
        shaderId = 21,
        workingColorSpace = ColorSpace.BT2020,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    Jp2499(
        shaderId = 22,
        workingColorSpace = ColorSpace.BT2020,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    SamsungIvory(
        shaderId = 23,
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    GooglePixelHdr(
        shaderId = 24,
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    NikonRichPortrait(
        shaderId = 25,
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    XiaomiLeicaAuth(
        shaderId = 26,
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    SonySCinetone(
        shaderId = 27,
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    FujifilmClassicChrome(
        shaderId = 28,
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    FujifilmClassicNeg(
        shaderId = 29,
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    FujifilmEterna(
        shaderId = 30,
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    RicohPositiveFilm(
        shaderId = 31,
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    ArriReveal(
        shaderId = 32,
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    Kodak2383(
        shaderId = 33,
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    RedIpp2(
        shaderId = 34,
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    VivoX500ProMax(
        shaderId = 35,
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = -0.10f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    VivoX500Natural(
        shaderId = 36,
        workingColorSpace = ColorSpace.SRGB,
        defaultExposureCompensationEv = 0f,
        exposureCompensationDomain = RawExposureCompensationDomain.Linear
    ),
    ;

    val isFotufilm: Boolean
        get() = this == Fotufilm

    val isHncs: Boolean
        get() = this == Hncs

    val isLumix: Boolean
        get() = this == Lumix

    val isCanon: Boolean
        get() = this == Canon

    val isLeica: Boolean
        get() = this == Leica

    val isOppoMaster: Boolean
        get() = this == OppoMaster

    val usesCameraInputDomain: Boolean
        get() = isLumix || isHncs || isCanon || isLeica

    companion object {
        fun fromPersistedName(
            value: String?,
            fallback: RawRenderingEngine = Standard
        ): RawRenderingEngine {
            if (value.equals("AdobeCurve", ignoreCase = true)) return Standard
            if (value.equals("HncsCcm", ignoreCase = true) ||
                value.equals("HncsLut", ignoreCase = true)) return Hncs
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: fallback
        }
    }
}
