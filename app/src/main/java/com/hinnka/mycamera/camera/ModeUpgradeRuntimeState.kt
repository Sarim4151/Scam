package com.hinnka.mycamera.camera

import androidx.compose.ui.graphics.Color

/**
 * Zero-latency in-memory mirror of every toggle in `ModeUpgradesSettingsSection`
 * so Camera2, VideoRecorder, overlays, and capture pipelines read them without
 * blocking on DataStore I/O.
 */
object ModeUpgradeRuntimeState {
    // Photo
    @Volatile var hdrHighlightProtectEnabled: Boolean = true
    @Volatile var smartActionFreezeEnabled: Boolean = true
    @Volatile var autoInSensorCrop50MpEnabled: Boolean = true
    // Pro
    @Volatile var zebraThresholdPercent: Int = 98
    @Volatile var focusPeakingColorName: String = "AMBER"
    @Volatile var splitClippingBlinkiesEnabled: Boolean = false
    // Macro
    @Volatile var macroAutoPeakingBoostEnabled: Boolean = true
    @Volatile var macroFlashDiffuserEnabled: Boolean = true
    @Volatile var macroGyroStillShutterEnabled: Boolean = true
    // Night
    @Volatile var nightBundledModelChoice: String = "V3"
    @Volatile var nightSkyForegroundSplitEnabled: Boolean = true
    @Volatile var nightTripodAutoLongEnabled: Boolean = true
    // Portrait
    @Volatile var portraitFacePriorityAeEnabled: Boolean = true
    @Volatile var portraitEdgeRefineEnabled: Boolean = true
    @Volatile var portraitApertureRampEnabled: Boolean = true
    @Volatile var hybridCoarseDepthEnabled: Boolean = false
    // Video
    @Volatile var videoBackgroundRecordingEnabled: Boolean = false
    @Volatile var videoAudioFilterMode: String = "OFF"
    @Volatile var videoThermalAutoStepDownEnabled: Boolean = true
    // Gallery
    @Volatile var galleryNamedVersionsUiEnabled: Boolean = true
    @Volatile var galleryBatchExportEnabled: Boolean = true
    @Volatile var galleryOneTapAiRestoreEnabled: Boolean = true

    fun peakingColor(): Color = when (focusPeakingColorName.uppercase()) {
        "RED" -> Color(0xFFFF4D36)
        "GREEN" -> Color(0xFF34D399)
        "CYAN" -> Color(0xFF22D3EE)
        else -> Color(0xFFFFB74D)
    }
}
