package com.hinnka.mycamera.camera

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Portrait Virtual Aperture, Front Screen Fill Light, Studio/Beauty Dish Lighting presets,
 * Optical Bokeh disc shapes, Vintage Swirl/Cat's-Eye profiles, Focal presets, Skin/Hair/LoCA
 * controls, and Interactive Virtual Key Light state.
 */
enum class PortraitLightingPreset(
    val label: String,
    val defaultAperture: Float,
    val warmthOffset: Float,
    val keyFillStrength: Float,
) {
    NATURAL("Natural", 2.8f, 0.0f, 0.0f),
    BEAUTY_DISH("Beauty Dish", 2.2f, 0.08f, 0.45f),
    STUDIO_SOFT("Studio Soft", 2.4f, 0.04f, 0.35f),
    CONTOUR("Contour", 2.0f, -0.02f, 0.25f),
    HIGH_KEY("High-Key", 3.2f, 0.02f, 0.60f),
}

enum class PortraitBokehShape(val label: String) {
    ROUND("Round"),
    HEX_6("6-Blade Hex"),
    OCTA_8("8-Blade Octa"),
    HEART("Heart"),
    ANAMORPHIC_OVAL("Anamorphic"),
}

enum class PortraitVintageBokeh(val label: String, val swirlAmount: Float, val catEyeAmount: Float) {
    OFF("Modern", 0.0f, 0.0f),
    HELIOS_44("Helios 44-2", 0.75f, 0.60f),
    PETZVAL("Petzval", 0.92f, 0.45f),
    NOCTILUX("Noctilux", 0.30f, 0.78f),
}

enum class PortraitFocalPreset(val label: String, val zoomRatio: Float, val defaultAperture: Float) {
    MM_35("35mm", 1.45f, 2.0f),
    MM_50("50mm", 2.0f, 1.8f),
    MM_85("85mm", 3.4f, 1.4f),
    MM_135("135mm", 5.2f, 2.0f),
}

enum class PortraitBackgroundStyle(val label: String) {
    NORMAL("Natural"),
    COLOR_POP("Color Pop"),
    BW_BACKGROUND("B&W BG"),
    STUDIO_DARK("Studio Dark"),
}

data class PortraitLightingState(
    val virtualAperture: Float = 2.8f,
    val frontFillEnabled: Boolean = false,
    val frontFillStrength: Float = 0.5f,
    val preset: PortraitLightingPreset = PortraitLightingPreset.NATURAL,
)

data class PortraitOpticsState(
    val bokehShape: PortraitBokehShape = PortraitBokehShape.ROUND,
    val vintageBokeh: PortraitVintageBokeh = PortraitVintageBokeh.OFF,
    val focalPreset: PortraitFocalPreset = PortraitFocalPreset.MM_50,
    val backgroundStyle: PortraitBackgroundStyle = PortraitBackgroundStyle.NORMAL,
    val apertureFStop: Float = 2.0f,
    val specularBoost: Float = 0.35f,
    val skinPolish: Float = 0.0f,
    val hairFeather: Float = 0.55f,
    val locaFringing: Boolean = false,
    val eyeCatchlight: Float = 0.0f,
    val keyLightX: Float = 0.35f, // 0..1 normalized interactive studio light position
    val keyLightY: Float = 0.25f,
    val keyLightEnabled: Boolean = false,
    val keyLightIntensity: Float = 0.50f,
    val rimLightEnabled: Boolean = false,
    val rimLightX: Float = 0.80f,
    val rimLightY: Float = 0.30f,
    val rimLightIntensity: Float = 0.45f,
    val rimLightWarm: Boolean = false,
    val frontFillRingEnabled: Boolean = false,
    val frontFillWarmth: Float = 0.5f,
    val faceEyeAfEnabled: Boolean = true,
    val smileShutterEnabled: Boolean = false,
    val headroomGuideEnabled: Boolean = false,
    val portraitHdrFusionEnabled: Boolean = false,
)

object PortraitOpticsStore {
    private val _state = MutableStateFlow(PortraitOpticsState())
    val state: StateFlow<PortraitOpticsState> = _state.asStateFlow()

    fun update(transform: (PortraitOpticsState) -> PortraitOpticsState) {
        _state.update(transform)
    }

    fun reset() {
        _state.value = PortraitOpticsState()
    }
}
