package com.hinnka.mycamera.camera

/**
 * Quick Shot / Street Mode state built on top of [SnapFocusDistance] with 35mm-eq
 * focal length presets, framing guide toggle, and hold-shutter burst support.
 */
enum class StreetFocalPreset(
    val focalMm: Int,
    val zoomFrom24mm: Float,
) {
    MM_24(24, 1.0f),
    MM_28(28, 1.17f),
    MM_35(35, 1.46f),
    MM_50(50, 2.08f),
    MM_85(85, 3.54f),
}

data class QuickShotState(
    val enabled: Boolean = false,
    val focalPreset: StreetFocalPreset = StreetFocalPreset.MM_35,
    val snapDistance: SnapFocusDistance = SnapFocusDistance.TWO_METERS,
    val framingGuideEnabled: Boolean = true,
    val holdBurstEnabled: Boolean = true,
)
