package com.hinnka.mycamera.viewmodel

import com.hinnka.mycamera.mgc.PhotonLookContract
import android.app.Application
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CaptureResult
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hinnka.mycamera.camera.*
import com.hinnka.mycamera.data.ContentRepository
import com.hinnka.mycamera.data.CaptureButtonStyle
import com.hinnka.mycamera.data.CaptureSoundRepository
import com.hinnka.mycamera.R
import com.hinnka.mycamera.data.DevelopAnimationStyle
import com.hinnka.mycamera.frame.FrameRenderer
import com.hinnka.mycamera.data.PresetPackageManager
import com.hinnka.mycamera.data.RawTuningConfiguration
import com.hinnka.mycamera.data.RawTuningProfileInfo
import com.hinnka.mycamera.data.RawTuningProfileManager
import com.hinnka.mycamera.data.RawTuningSettings
import com.hinnka.mycamera.processor.PhotonSensorSizeGroup
import com.hinnka.mycamera.data.UserPreferences
import com.hinnka.mycamera.data.VolumeKeyAction
import com.hinnka.mycamera.data.builtInPresetRevision
import com.hinnka.mycamera.data.isBuiltInRecord
import com.hinnka.mycamera.data.resolveCameraPresets
import com.hinnka.mycamera.frame.FrameEditorDraft
import com.hinnka.mycamera.frame.FrameInfo
import com.hinnka.mycamera.frame.FramePreviewFactory
import com.hinnka.mycamera.frame.FramePreviewSelection
import com.hinnka.mycamera.gallery.GalleryManager
import com.hinnka.mycamera.gallery.MediaMetadata
import com.hinnka.mycamera.gallery.PhotoColorRecipeEdits
import com.hinnka.mycamera.gallery.PhotoSavePath
import com.hinnka.mycamera.lut.BaselineColorCorrectionTarget
import com.hinnka.mycamera.lut.BakedLutExporter
import com.hinnka.mycamera.lut.LutConfig
import com.hinnka.mycamera.lut.LutConverter
import com.hinnka.mycamera.lut.RawAdaptivePreviewSettings
import com.hinnka.mycamera.lut.sortLutsByUserOrder
import com.hinnka.mycamera.lut.LutInfo
import com.hinnka.mycamera.lut.creator.LutGenerator
import com.hinnka.mycamera.model.CameraPreset
import com.hinnka.mycamera.model.ColorRecipeParams
import com.hinnka.mycamera.model.LutSelectorMode
import com.hinnka.mycamera.model.RecipeParam
import com.hinnka.mycamera.model.SafeImage
import com.hinnka.mycamera.model.toEffectParams
import com.hinnka.mycamera.model.withoutIndependentEffects
import com.hinnka.mycamera.ml.DepthModel
import com.hinnka.mycamera.ml.DepthModelManager
import com.hinnka.mycamera.ml.SharedDepthEstimator
import com.hinnka.mycamera.phantom.PhantomWidgetProvider
import com.hinnka.mycamera.preview.EyeFocusPreviewFrame
import com.hinnka.mycamera.preview.PreviewEyeFocusProcessor
import com.hinnka.mycamera.processor.CaptureProcessingQueue
import com.hinnka.mycamera.processor.RawBurstFrameRole
import com.hinnka.mycamera.processor.RawmaxExposurePlanner
import com.hinnka.mycamera.processor.RawStackFrame
import com.hinnka.mycamera.raw.ColorSpace
import com.hinnka.mycamera.raw.DcpProfileParser
import com.hinnka.mycamera.raw.DcpInfo
import com.hinnka.mycamera.raw.RawEnginePreviewAdjustments
import com.hinnka.mycamera.raw.RawEnginePreviewPlan
import com.hinnka.mycamera.raw.RawEnginePreviewResolver
import com.hinnka.mycamera.raw.RawEnginePreviewSettings
import com.hinnka.mycamera.raw.RawEnginePreviewSource
import com.hinnka.mycamera.raw.RawGoogleLtmDehazeOptions
import com.hinnka.mycamera.raw.HncsFilmCurveMode
import com.hinnka.mycamera.raw.HncsRenderIntent
import com.hinnka.mycamera.raw.RawColorCalibrationMode
import com.hinnka.mycamera.raw.RawOutputUpscaleMode
import com.hinnka.mycamera.raw.HncsProfileManager
import com.hinnka.mycamera.color.TransferCurve
import com.hinnka.mycamera.model.EffectParams
import com.hinnka.mycamera.raw.RawProcessingPreferences
import com.hinnka.mycamera.raw.RawSceneExposureMath
import com.hinnka.mycamera.raw.RawProfile
import com.hinnka.mycamera.raw.RawCfaCorrection
import com.hinnka.mycamera.raw.RawCaptureExposureCompensationMetadata
import com.hinnka.mycamera.raw.RawDemosaicProcessor
import com.hinnka.mycamera.raw.RawDigitalZoomResampling
import com.hinnka.mycamera.raw.DcpManager
import com.hinnka.mycamera.raw.DcpRole
import com.hinnka.mycamera.raw.RawProfileToneMapMode
import com.hinnka.mycamera.raw.LumixPhotoStyle
import com.hinnka.mycamera.raw.CanonPictureStyle
import com.hinnka.mycamera.raw.RawRenderingEngine
import com.hinnka.mycamera.raw.RawDenoiseDefaults
import com.hinnka.mycamera.raw.SingleImageDenoiseTuning
import com.hinnka.mycamera.raw.RawSharpeningDefaults
import com.hinnka.mycamera.raw.RawToneMappingParameters
import com.hinnka.mycamera.raw.RawNoiseProfileInfo
import com.hinnka.mycamera.raw.RawNoiseProfileManager
import com.hinnka.mycamera.raw.RawWhiteLevelCorrection
import com.hinnka.mycamera.raw.SpectralFilmProfile
import com.hinnka.mycamera.raw.SpectralFilmSelection
import com.hinnka.mycamera.raw.SpectralFilmTuning
import com.hinnka.mycamera.raw.fotufilm.FotufilmDocument
import com.hinnka.mycamera.raw.fotufilm.FotufilmDocumentStorage
import com.hinnka.mycamera.screencapture.PhantomPipCrop
import com.hinnka.mycamera.stabilization.ExternalLensStabilizationConfig
import com.hinnka.mycamera.ui.camera.CameraGLSurfaceView
import com.hinnka.mycamera.ui.camera.ZoomDisplayMode
import com.hinnka.mycamera.utils.*
import com.hinnka.mycamera.video.CaptureMode
import com.hinnka.mycamera.video.VideoAudioInputManager
import com.hinnka.mycamera.video.VideoAudioInputOption
import com.hinnka.mycamera.video.VideoAspectRatio
import com.hinnka.mycamera.video.VideoBitratePreset
import com.hinnka.mycamera.video.VideoFpsPreset
import com.hinnka.mycamera.video.VideoLogProfile
import com.hinnka.mycamera.video.VideoLogLutMode
import com.hinnka.mycamera.video.VideoRecordingPath
import com.hinnka.mycamera.video.VideoResolutionPreset
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.hypot

data class MultipleExposureFrame(
    val index: Int,
    val file: File
)

private data class PendingRawStackFrame(
    val frame: RawStackFrame,
    val captureInfo: CaptureInfo,
    val characteristics: CameraCharacteristics?,
    val captureResult: CaptureResult?,
)

private data class CaptureSettingsSnapshot(
    @Volatile var state: CameraState,
    val preferences: UserPreferences,
    val lutId: String,
    val frameId: String?,
    val recipe: ColorRecipeParams,
    val photoColorRecipeEdits: String?,
    val cameraId: String,
    val sensorSizeGroup: PhotonSensorSizeGroup?,
    val sensorOrientation: Int,
    val lensFacing: Int,
    val deviceRotation: Int,
    val blackBorderCrop: RawBlackBorderCrop,
    val multipleExposure: Boolean,
    val computationalDepthModel: Deferred<String>?,
    val photoId: String = UUID.randomUUID().toString(),
    val galleryRegistration: CompletableDeferred<Unit> = CompletableDeferred(),
    // Exposure matching needs the unfiltered source; UI placeholders need the displayed look.
    @Volatile var originalThumbnail: Bitmap? = null,
    @Volatile var displayThumbnail: Bitmap? = null,
    var livePhotoVideo: CompletableDeferred<Pair<File, Long>?>? = null,
    var captureId: Long = 0L,
    @Volatile var captureCompleted: Boolean = false,
    @Volatile var processingFinished: Boolean = false,
    @Volatile var savedPhotoId: String? = null,
) {
    val computationalAperture = state.virtualAperture.takeIf { state.isVirtualApertureEnabled }

    val rawTuningSettings = preferences.rawTuningConfiguration.settingsForLens(cameraId, sensorSizeGroup)
    val rawTuningImaging by lazy { preferences.rawTuningConfiguration.imagingForLens(cameraId, sensorSizeGroup) }

    fun photoOrientationOffset(captureInfo: CaptureInfo): Int {
        val manualOffset = preferences.cameraOrientationOffsets[cameraId] ?: 0
        val opticallyInverted = preferences.externalLensStabilizationConfig
            .isInvertedFor(captureInfo.opticalCameraId)
        return (manualOffset + if (opticallyInverted) 180 else 0) % 360
    }
}

/** The shutter preview remains visible until the matching final thumbnail has loaded. */
data class CapturedThumbnail(
    val captureId: Long,
    val photoId: String,
    val bitmap: Bitmap?,
    val savedPhotoId: String?,
    val processingFinished: Boolean,
    val finalThumbnailLoaded: Boolean = false,
)

data class MultipleExposureSessionState(
    val enabled: Boolean = false,
    val sessionId: String? = null,
    val targetCount: Int = 2,
    val capturedCount: Int = 0,
    val frames: List<MultipleExposureFrame> = emptyList(),
    val isProcessing: Boolean = false,
    val previewBitmap: Bitmap? = null
) {
    val isSessionActive: Boolean
        get() = sessionId != null

    val canFinish: Boolean
        get() = capturedCount >= 2 && !isProcessing
}

private fun resolvePreviewBaselineTarget(prefs: UserPreferences, rawCaptureEnabled: Boolean): BaselineColorCorrectionTarget? {
    return BaselineColorCorrectionTarget.RAW.takeIf {
        rawCaptureEnabled && !prefs.phantomMode
    }
}

private fun UserPreferences.resolveRawAdaptivePreviewSettings(
    cameraId: String,
    sensorSizeGroup: PhotonSensorSizeGroup?,
): RawAdaptivePreviewSettings {
    val mode = rawAdaptiveExposureModeForLens(cameraId, sensorSizeGroup)
    return RawAdaptivePreviewSettings(
        mode = mode,
        maxHdrRatio = mlAeMaxHdrRatio,
        meteringTuning = rawTuningConfiguration.imagingForLens(cameraId, sensorSizeGroup).profile.exposureMetering,
        dehazeOptions = if (mode.usesGoogleLtm) googleLtmDehazeOptions else RawGoogleLtmDehazeOptions.DEFAULT,
    )
}

private fun CameraState.canSwitchShootingMode(): Boolean =
    !videoRecordingState.isRecording && !videoRecordingState.isProcessing &&
        !isCapturing && !isCapturingLivePhoto && countdownValue == 0

private data class RawSpectralFilmSettings(
    val stock: String?,
    val print: String?,
    val tuning: SpectralFilmTuning
)

private data class CaptureEngineMetadata(
    val engine: RawRenderingEngine,
    val toneMappingParameters: RawToneMappingParameters,
    val spectralFilmStock: String?,
    val spectralFilmPrint: String?,
    val spectralFilmParameters: String?,
    val fotufilmDocument: String?,
)

private fun resolveEffectiveRawAutoExposure(
    userPrefs: UserPreferences? = null,
): Boolean = false

private fun rawProcessingMetadataProperties(
    userPrefs: UserPreferences?,
): Map<String, String> =
    RawDigitalZoomResampling.captureProperties(userPrefs?.rawDigitalZoomResamplingEnabled != false)

private fun resolveCaptureSharpening(
    isRawCapture: Boolean,
    tuning: RawTuningSettings,
    isUltraHighResolution: Boolean = false,
    engine: RawRenderingEngine = RawRenderingEngine.Standard,
): Float {
    if (!isRawCapture) return 0f
    val base = if (isUltraHighResolution) {
        tuning.ultraHighResolutionSharpening
    } else {
        tuning.rawMaxSharpening
    }
    val isp = com.hinnka.mycamera.raw.EngineIspProfile.forEngine(engine)
    return RawSharpeningDefaults.normalize(base * isp.sharpeningMultiplier)
}

internal data class CaptureDenoiseStrengths(
    val editableLuma: Float,
    val editableChroma: Float,
    val bakedLuma: Float?,
    val bakedChroma: Float?,
)

/**
 * A merge bakes its configured strengths before writing the DNG and starts with zero editable
 * denoise. A single RAW starts with the fixed single-image strengths in the USER_ADJUSTMENT pass.
 */
internal fun resolveCaptureDenoiseStrengths(
    isRawCapture: Boolean,
    isMergedCapture: Boolean,
    tuning: RawTuningSettings,
    isUltraHighResolution: Boolean = false,
    engine: RawRenderingEngine = RawRenderingEngine.Standard,
): CaptureDenoiseStrengths {
    if (!isRawCapture) return CaptureDenoiseStrengths(0f, 0f, null, null)
    val isp = com.hinnka.mycamera.raw.EngineIspProfile.forEngine(engine)
    if (!isMergedCapture) {
        return CaptureDenoiseStrengths(
            editableLuma = RawDenoiseDefaults.normalize(SingleImageDenoiseTuning.DEFAULT_LUMA_STRENGTH * isp.lumaDenoiseMultiplier),
            editableChroma = RawDenoiseDefaults.normalize(SingleImageDenoiseTuning.DEFAULT_CHROMA_STRENGTH * isp.chromaDenoiseMultiplier),
            bakedLuma = null,
            bakedChroma = null,
        )
    }
    val configuredLuma = if (isUltraHighResolution) {
        tuning.ultraHighResolutionNoiseReduction
    } else {
        tuning.rawMaxNoiseReduction
    }
    val configuredChroma = if (isUltraHighResolution) {
        tuning.ultraHighResolutionChromaNoiseReduction
    } else {
        tuning.rawMaxChromaNoiseReduction
    }
    return CaptureDenoiseStrengths(
        editableLuma = 0f,
        editableChroma = 0f,
        bakedLuma = RawDenoiseDefaults.normalize(configuredLuma * isp.lumaDenoiseMultiplier),
        bakedChroma = RawDenoiseDefaults.normalize(configuredChroma * isp.chromaDenoiseMultiplier),
    )
}

private data class PresetMatchSnapshot(
    val lutId: String?,
    val colorRecipe: ColorRecipeParams,
    val effects: EffectParams,
    val captureMode: CaptureMode,
    val aspectRatio: String,
    val isProfessionalMode: Boolean,
    val ultraHdrGainMapEnabled: Boolean,
    val frameId: String?,
    val rawDcpId: String?,
    val rawDcpIdsByLens: Map<String, String?>,
    val rawCalibrationDcpId: String?,
    val rawCalibrationDcpIdsByLens: Map<String, String?>,
    val rawHncsProfileId: String?,
    val rawHncsRenderIntent: HncsRenderIntent,
    val rawHncsFilmCurveMode: HncsFilmCurveMode,
    val rawRenderingEngine: RawRenderingEngine,
    val rawMaxSharpening: Float,
    val rawMaxNoiseReduction: Float,
    val rawMaxChromaNoiseReduction: Float,
    val rawExposureCompensation: Float,
    val rawHighlightsAdjustment: Float,
    val rawShadowsAdjustment: Float,
    val rawBlackPointCorrection: Float,
    val rawWhitePointCorrection: Float,
    val rawFilmToneMap: Boolean,
    val rawLumixPhotoStyle: LumixPhotoStyle,
    val rawCanonPictureStyle: CanonPictureStyle,
    val rawCanonExposureCompensationEv: Float,
    val rawLumixColorMatchingEnabled: Boolean,
    val rawHncsColorMatchingEnabled: Boolean,
    val rawCanonUseR5ColorMatrix: Boolean,
    val rawLeicaUseM9ColorMatrix: Boolean,
    val rawOppoMasterVignetteEnabled: Boolean,
    /** 仅含 AgX / Filmic 曲线参数，见 [RawToneMappingParameters.engineToneCurve]。 */
    val rawEngineToneCurve: RawToneMappingParameters,
    val rawSpectralFilmStock: String?,
    val rawSpectralFilmPrint: String?,
    val rawFotufilmDocument: FotufilmDocument?,
    val rawDROMode: String,
    val rawBaselineLutId: String?
) {
    fun matches(preset: com.hinnka.mycamera.model.CameraPreset): Boolean {
        val colorRecipeMatches = colorRecipe.withoutIndependentEffects()
            .isSameAs(preset.colorRecipe.withoutIndependentEffects())
        val presetLutId = CameraPreset.normalizeLutId(preset.lutId)
//        PLog.d("PresetMatchSnapshot", "colorRecipe=$colorRecipe ${preset.colorRecipe} colorRecipe match: $colorRecipeMatches")
        val sharedSettingsMatch = lutId == presetLutId &&
            colorRecipeMatches &&
            effects == preset.effects &&
            frameId == preset.frameId
        if (!sharedSettingsMatch) return false

        if (captureMode.isPhoto && aspectRatio != preset.aspectRatio) {
            return false
        }
        if (!isProfessionalMode) return true

        return ultraHdrGainMapEnabled == preset.ultraHdrGainMapEnabled &&
            rawDcpId == preset.rawDcpId &&
            rawDcpIdsByLens == preset.rawDcpIdsByLens &&
            rawCalibrationDcpId == preset.rawCalibrationDcpId &&
            rawCalibrationDcpIdsByLens == preset.rawCalibrationDcpIdsByLens &&
            rawHncsFilmCurveMode == HncsFilmCurveMode.fromPersistedValue(
                preset.rawHncsFilmCurveMode
            ) &&
            rawRenderingEngine == RawRenderingEngine.fromPersistedName(preset.rawRenderingEngine) &&
            rawMaxSharpening == preset.rawMaxSharpening &&
            rawMaxNoiseReduction == preset.rawMaxNoiseReduction &&
            rawMaxChromaNoiseReduction == preset.rawMaxChromaNoiseReduction &&
            rawExposureCompensation == preset.rawExposureCompensation &&
            rawHighlightsAdjustment == preset.rawHighlightsAdjustment &&
            rawShadowsAdjustment == preset.rawShadowsAdjustment &&
            rawBlackPointCorrection == preset.rawBlackPointCorrection &&
            rawWhitePointCorrection == preset.rawWhitePointCorrection &&
            rawLumixPhotoStyle == LumixPhotoStyle.fromPersistedValue(preset.rawLumixPhotoStyle) &&
            rawCanonPictureStyle == CanonPictureStyle.fromPersistedValue(preset.rawCanonPictureStyle) &&
            rawCanonExposureCompensationEv == preset.rawCanonExposureCompensationEv &&
            rawLumixColorMatchingEnabled == preset.rawLumixColorMatchingEnabled &&
            rawHncsColorMatchingEnabled == preset.rawHncsColorMatchingEnabled &&
            rawCanonUseR5ColorMatrix == preset.rawCanonUseR5ColorMatrix &&
            rawLeicaUseM9ColorMatrix == preset.rawLeicaUseM9ColorMatrix &&
            rawOppoMasterVignetteEnabled == preset.rawOppoMasterVignetteEnabled &&
            rawFilmToneMap == preset.rawFilmToneMap &&
            rawEngineToneCurve == preset.rawEngineToneCurve() &&
            rawSpectralFilmStock == preset.rawSpectralFilmStock &&
            rawSpectralFilmPrint == preset.rawSpectralFilmPrint &&
            rawFotufilmDocument == FotufilmDocumentStorage.decode(preset.rawFotufilmDocument, "preset ${preset.id}") &&
            rawDROMode == preset.rawDROMode &&
            rawBaselineLutId == preset.rawBaselineLutId
    }

    fun mismatchSummary(preset: com.hinnka.mycamera.model.CameraPreset): String {
        val presetLutId = CameraPreset.normalizeLutId(preset.lutId)
        val presetRawRenderingEngine = RawRenderingEngine.fromPersistedName(preset.rawRenderingEngine)
        val differences = buildList {
            if (lutId != presetLutId) add("lutId current=$lutId preset=$presetLutId")
            if (
                !colorRecipe.withoutIndependentEffects()
                    .isSameAs(preset.colorRecipe.withoutIndependentEffects())
            ) {
                add("colorRecipe differs")
            }
            if (effects != preset.effects) add("effects current=$effects preset=${preset.effects}")
            if (frameId != preset.frameId) add("frameId current=$frameId preset=${preset.frameId}")
            if (captureMode.isPhoto && aspectRatio != preset.aspectRatio) {
                add("aspectRatio current=$aspectRatio preset=${preset.aspectRatio}")
            }
            if (isProfessionalMode) {
                if (ultraHdrGainMapEnabled != preset.ultraHdrGainMapEnabled) {
                    add(
                        "ultraHdrGainMapEnabled current=$ultraHdrGainMapEnabled " +
                            "preset=${preset.ultraHdrGainMapEnabled}"
                    )
                }
                if (rawDcpId != preset.rawDcpId) add("rawDcpId current=$rawDcpId preset=${preset.rawDcpId}")
                if (rawDcpIdsByLens != preset.rawDcpIdsByLens) {
                    add("rawDcpIdsByLens current=$rawDcpIdsByLens preset=${preset.rawDcpIdsByLens}")
                }
                if (rawCalibrationDcpId != preset.rawCalibrationDcpId) {
                    add("rawCalibrationDcpId current=$rawCalibrationDcpId preset=${preset.rawCalibrationDcpId}")
                }
                if (rawCalibrationDcpIdsByLens != preset.rawCalibrationDcpIdsByLens) {
                    add("rawCalibrationDcpIdsByLens current=$rawCalibrationDcpIdsByLens preset=${preset.rawCalibrationDcpIdsByLens}")
                }
                val presetHncsFilmCurveMode = HncsFilmCurveMode.fromPersistedValue(
                    preset.rawHncsFilmCurveMode
                )
                if (rawHncsFilmCurveMode != presetHncsFilmCurveMode) {
                    add(
                        "rawHncsFilmCurveMode current=$rawHncsFilmCurveMode " +
                            "preset=$presetHncsFilmCurveMode"
                    )
                }
                if (rawRenderingEngine != presetRawRenderingEngine) {
                    add("rawRenderingEngine current=$rawRenderingEngine preset=$presetRawRenderingEngine")
                }
                if (rawMaxSharpening != preset.rawMaxSharpening) {
                    add("rawMaxSharpening current=$rawMaxSharpening preset=${preset.rawMaxSharpening}")
                }
                if (rawMaxNoiseReduction != preset.rawMaxNoiseReduction) {
                    add(
                        "rawMaxNoiseReduction current=$rawMaxNoiseReduction " +
                            "preset=${preset.rawMaxNoiseReduction}"
                    )
                }
                if (rawMaxChromaNoiseReduction != preset.rawMaxChromaNoiseReduction) {
                    add(
                        "rawMaxChromaNoiseReduction current=$rawMaxChromaNoiseReduction " +
                            "preset=${preset.rawMaxChromaNoiseReduction}"
                    )
                }
                if (rawExposureCompensation != preset.rawExposureCompensation) {
                    add(
                        "rawExposureCompensation current=$rawExposureCompensation " +
                            "preset=${preset.rawExposureCompensation}"
                    )
                }
                if (rawHighlightsAdjustment != preset.rawHighlightsAdjustment) {
                    add(
                        "rawHighlightsAdjustment current=$rawHighlightsAdjustment " +
                            "preset=${preset.rawHighlightsAdjustment}"
                    )
                }
                if (rawShadowsAdjustment != preset.rawShadowsAdjustment) {
                    add(
                        "rawShadowsAdjustment current=$rawShadowsAdjustment " +
                            "preset=${preset.rawShadowsAdjustment}"
                    )
                }
                if (rawBlackPointCorrection != preset.rawBlackPointCorrection) {
                    add(
                        "rawBlackPointCorrection current=$rawBlackPointCorrection " +
                            "preset=${preset.rawBlackPointCorrection}"
                    )
                }
                if (rawWhitePointCorrection != preset.rawWhitePointCorrection) {
                    add(
                        "rawWhitePointCorrection current=$rawWhitePointCorrection " +
                            "preset=${preset.rawWhitePointCorrection}"
                    )
                }
                if (rawLumixPhotoStyle != LumixPhotoStyle.fromPersistedValue(preset.rawLumixPhotoStyle)) {
                    add("rawLumixPhotoStyle current=$rawLumixPhotoStyle preset=${preset.rawLumixPhotoStyle}")
                }
                if (rawCanonPictureStyle != CanonPictureStyle.fromPersistedValue(preset.rawCanonPictureStyle)) {
                    add("rawCanonPictureStyle current=$rawCanonPictureStyle preset=${preset.rawCanonPictureStyle}")
                }
                if (rawCanonExposureCompensationEv != preset.rawCanonExposureCompensationEv) {
                    add("rawCanonExposureCompensationEv current=$rawCanonExposureCompensationEv preset=${preset.rawCanonExposureCompensationEv}")
                }
                if (rawLumixColorMatchingEnabled != preset.rawLumixColorMatchingEnabled ||
                    rawHncsColorMatchingEnabled != preset.rawHncsColorMatchingEnabled
                ) {
                    add(
                        "rawColorMatching current=$rawLumixColorMatchingEnabled/$rawHncsColorMatchingEnabled " +
                            "preset=${preset.rawLumixColorMatchingEnabled}/${preset.rawHncsColorMatchingEnabled}"
                    )
                }
                if (rawCanonUseR5ColorMatrix != preset.rawCanonUseR5ColorMatrix) {
                    add(
                        "rawCanonUseR5ColorMatrix current=$rawCanonUseR5ColorMatrix " +
                            "preset=${preset.rawCanonUseR5ColorMatrix}"
                    )
                }
                if (rawLeicaUseM9ColorMatrix != preset.rawLeicaUseM9ColorMatrix) {
                    add(
                        "rawLeicaUseM9ColorMatrix current=$rawLeicaUseM9ColorMatrix " +
                            "preset=${preset.rawLeicaUseM9ColorMatrix}"
                    )
                }
                if (rawOppoMasterVignetteEnabled != preset.rawOppoMasterVignetteEnabled) {
                    add(
                        "rawOppoMasterVignetteEnabled current=$rawOppoMasterVignetteEnabled " +
                            "preset=${preset.rawOppoMasterVignetteEnabled}"
                    )
                }
                if (rawFilmToneMap != preset.rawFilmToneMap) {
                    add(
                        "rawFilmToneMap current=$rawFilmToneMap " +
                            "preset=${preset.rawFilmToneMap}"
                    )
                }
                if (rawEngineToneCurve != preset.rawEngineToneCurve()) {
                    add("rawEngineToneCurve current=$rawEngineToneCurve preset=${preset.rawEngineToneCurve()}")
                }
                if (rawSpectralFilmStock != preset.rawSpectralFilmStock) {
                    add("rawSpectralFilmStock current=$rawSpectralFilmStock preset=${preset.rawSpectralFilmStock}")
                }
                if (rawSpectralFilmPrint != preset.rawSpectralFilmPrint) {
                    add("rawSpectralFilmPrint current=$rawSpectralFilmPrint preset=${preset.rawSpectralFilmPrint}")
                }
                val presetFotufilmDocument =
                    FotufilmDocumentStorage.decode(preset.rawFotufilmDocument, "preset ${preset.id}")
                if (rawFotufilmDocument != presetFotufilmDocument) {
                    add("rawFotufilmDocument current=$rawFotufilmDocument preset=$presetFotufilmDocument")
                }
                if (rawDROMode != preset.rawDROMode) {
                    add("rawDROMode current=$rawDROMode preset=${preset.rawDROMode}")
                }
                if (rawBaselineLutId != preset.rawBaselineLutId) {
                    add("rawBaselineLutId current=$rawBaselineLutId preset=${preset.rawBaselineLutId}")
                }
            }
        }
        return differences.joinToString("; ").ifEmpty { "unknown" }
    }
}

private data class ActivePresetMatchState(
    val prefs: UserPreferences,
    val presets: List<com.hinnka.mycamera.model.CameraPreset>,
    val isProfessionalMode: Boolean,
    val aspectRatio: String,
    val lutId: String,
    val recipe: ColorRecipeParams,
    val effects: EffectParams
)

private data class SettingValue<T>(val value: T)

internal fun resolveMultiFrameOutputScale(
    useJpgMax: Boolean,
    useRawMax: Boolean,
    rawMaxOutputScale: Float,
    jpgMultiFrameDenoiseOutputScale: Float = MultiFrameConfig.DEFAULT_SUPER_RESOLUTION_SCALE,
): Float? = when {
    useRawMax -> MultiFrameConfig.normalizeOutputScale(
        outputScale = rawMaxOutputScale,
        fallback = MultiFrameConfig.DEFAULT_SUPER_RESOLUTION_SCALE,
    )
    useJpgMax -> MultiFrameConfig.normalizeOutputScale(jpgMultiFrameDenoiseOutputScale)
    else -> null
}

internal fun resolveLutIdForCaptureMode(
    photoLutId: String?,
    videoLutId: String?,
    separateVideoLutEnabled: Boolean,
    captureMode: CaptureMode,
    defaultLutId: String?,
): String? {
    val persistedLutId = if (captureMode == CaptureMode.VIDEO && separateVideoLutEnabled) {
        videoLutId ?: photoLutId
    } else {
        photoLutId
    }
    return persistedLutId ?: defaultLutId
}

private data class CameraFeatureUpdate(
    val captureMode: SettingValue<CaptureMode>? = null,
    val ultraHighResolution: Boolean? = null,
    val preset: SettingValue<CameraPreset?>? = null,
    val aspectRatio: SettingValue<AspectRatio>? = null,
    val useRaw: SettingValue<Boolean>? = null,
    val useJpgMax: SettingValue<Boolean>? = null,
    val useRawMax: SettingValue<Boolean>? = null,
    val ultraHdrGainMapEnabled: SettingValue<Boolean>? = null,
    val frameId: SettingValue<String?>? = null,
    val rawDcpId: SettingValue<String?>? = null,
    val rawDcpIdsByLens: SettingValue<Map<String, String?>>? = null,
    val rawCalibrationDcpId: SettingValue<String?>? = null,
    val rawCalibrationDcpIdsByLens: SettingValue<Map<String, String?>>? = null,
    val rawHncsProfileId: SettingValue<String?>? = null,
    val rawHncsRenderIntent: SettingValue<HncsRenderIntent>? = null,
    val rawHncsFilmCurveMode: SettingValue<HncsFilmCurveMode>? = null,
    val rawRenderingEngine: SettingValue<RawRenderingEngine>? = null,
    val rawMaxSharpening: SettingValue<Float>? = null,
    val rawMaxNoiseReduction: SettingValue<Float>? = null,
    val rawMaxChromaNoiseReduction: SettingValue<Float>? = null,
    val rawExposureCompensation: SettingValue<Float>? = null,
    val rawHighlightsAdjustment: SettingValue<Float>? = null,
    val rawShadowsAdjustment: SettingValue<Float>? = null,
    val rawBlackPointCorrection: SettingValue<Float>? = null,
    val rawWhitePointCorrection: SettingValue<Float>? = null,
    val rawProfileToneMapMode: SettingValue<RawProfileToneMapMode>? = null,
    val rawFilmToneMap: SettingValue<Boolean>? = null,
    val rawLumixPhotoStyle: SettingValue<LumixPhotoStyle>? = null,
    val rawCanonPictureStyle: SettingValue<CanonPictureStyle>? = null,
    val rawCanonExposureCompensationEv: SettingValue<Float>? = null,
    val rawLumixColorMatchingEnabled: SettingValue<Boolean>? = null,
    val rawHncsColorMatchingEnabled: SettingValue<Boolean>? = null,
    val rawCanonUseR5ColorMatrix: SettingValue<Boolean>? = null,
    val rawLeicaUseM9ColorMatrix: SettingValue<Boolean>? = null,
    val rawOppoMasterVignetteEnabled: SettingValue<Boolean>? = null,
    /** 仅消费 AgX / Filmic 曲线参数。 */
    val rawEngineToneCurve: SettingValue<RawToneMappingParameters>? = null,
    val rawSpectralFilmStock: SettingValue<String?>? = null,
    val rawSpectralFilmTuning: SpectralFilmSelection? = null,
    val rawSpectralFilmPrint: SettingValue<String?>? = null,
    val rawFotufilmDocument: SettingValue<FotufilmDocument?>? = null,
    val droMode: SettingValue<String>? = null,
    val rawBaselineLutId: SettingValue<String?>? = null,
    val useMultipleExposure: SettingValue<Boolean>? = null,
)

internal data class CameraLookSelection(
    val lutId: String,
    val presetRecipe: ColorRecipeParams? = null,
) {
    companion object {
        val None = CameraLookSelection("none")
    }
}

data class CameraLutLook(
    val id: String,
    val config: LutConfig?,
    val recipe: ColorRecipeParams,
    val fromPreset: Boolean = false,
) {
    companion object {
        val None = CameraLutLook("none", null, ColorRecipeParams.DEFAULT)
    }
}

private fun CameraLutLook.photoColorRecipeEdits(): String? =
    if (id == "none" && (fromPreset || !recipe.isSameAs(ColorRecipeParams.DEFAULT))) {
        PhotoColorRecipeEdits(base = recipe).toJson()
    } else {
        null
    }

/**
 * 相机 ViewModel
 * 使用 Camera2Controller 支持隐藏摄像头
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CameraViewModel(application: Application) : AndroidViewModel(application) {
    // Must stay above all init {} blocks so Main.immediate coroutines never synchronize on null.
    private val yuvEnginePlanLock = Any()

    @Volatile
    private var lastResolvedYuvEnginePlan: RawEnginePreviewPlan? = null

    companion object {
        private const val TAG = "CameraViewModel"
        private const val HDR_BRACKET_FRAME_COUNT = 3
        private const val HDR_BRACKET_ZERO_INDEX = 0
        private const val HDR_BRACKET_LOW_INDEX = 2
        private const val FIRST_PREVIEW_PREWARM_GRACE_MS = 1_000L
        private const val MIN_PREWARM_MEMORY_CLASS_MB = 384
        private const val DEFAULT_PORTRAIT_APERTURE = 2f
        private const val EYE_FOCUS_MOVE_THRESHOLD = 0.035f
        private const val EYE_FOCUS_MAX_AF_TRIGGER_FPS = 15L
        private const val EYE_FOCUS_MIN_TRIGGER_INTERVAL_MS =
            (1_000L + EYE_FOCUS_MAX_AF_TRIGGER_FPS - 1L) / EYE_FOCUS_MAX_AF_TRIGGER_FPS
        private const val EYE_FOCUS_REFRESH_INTERVAL_MS = 1_800L
        private const val EYE_FOCUS_RETRY_INTERVAL_MS = 1_200L
    }

    private data class HdrBracketFrame(
        val image: SafeImage,
        val captureResult: CaptureResult?,
        val originalIndex: Int,
        val timestamp: Long
    )

    private data class HdrBracketFrameOrder(
        val images: List<SafeImage>,
        val captureResults: List<CaptureResult?>
    )

    private val cameraController = Camera2Controller(application)

    // 内容仓库（单例，与 GalleryViewModel 共享）
    private val contentRepository = ContentRepository.getInstance(application)
    private val presetPackageManager = PresetPackageManager(application, contentRepository)

    internal val userPreferencesRepository = contentRepository.userPreferencesRepository
    private val previewEyeFocusProcessor = PreviewEyeFocusProcessor(application)

    // 计费管理器
    private val billingManager = com.hinnka.mycamera.billing.BillingManagerImpl(application)
    val isPurchased = billingManager.isPurchased

    // 快门音效播放器
    private val shutterSoundPlayer = ShutterSoundPlayer(application)
    private val captureSoundRepository = CaptureSoundRepository(application, userPreferencesRepository)
    private val _captureSoundImporting = MutableStateFlow(false)
    val captureSoundImporting = _captureSoundImporting.asStateFlow()
    private val _captureSoundErrors = MutableSharedFlow<Int>(extraBufferCapacity = 1)
    val captureSoundErrors = _captureSoundErrors.asSharedFlow()

    // 震动辅助类
    private val vibrationHelper = VibrationHelper(application)
    private val videoAudioInputManager = VideoAudioInputManager(application)

    private val locationManager = LocationManager(application)
    private var locationTrackingForeground = false

    val state: StateFlow<CameraState> = cameraController.state
    val photoCaptureCapabilities = cameraController.photoCaptureCapabilities
    val livePhotoRecorder get() = cameraController.livePhotoRecorder
    val realtimeStabilizationCoordinator get() = cameraController.realtimeStabilizationCoordinator
    val previewYuvChannel get() = cameraController.previewYuvChannel
    val sharedEisRgbFrames get() = cameraController.sharedEisRgbFrames
    val isAlgorithmicStabilizationSupported: Boolean
        get() = cameraController.realtimeStabilizationCoordinator.isGyroscopeAvailable

    // 照片保存完成事件
    private val _imageSavedEvent = MutableSharedFlow<String?>()
    val imageSavedEvent: SharedFlow<String?> = _imageSavedEvent.asSharedFlow()
    private val _ultraHighResolutionFailureEvent = MutableSharedFlow<Boolean>()
    val ultraHighResolutionFailureEvent: SharedFlow<Boolean> = _ultraHighResolutionFailureEvent.asSharedFlow()

    // Shutter completion is independent of image delivery and the render/save queue.
    private val _captureCompletedEvent = MutableSharedFlow<MediaMetadata>()
    val captureCompletedEvent = _captureCompletedEvent.asSharedFlow()

    private val _isInitialized = MutableStateFlow(false)
    val isInitialized = _isInitialized.asStateFlow()

    private val _canStartShutterAnimation = MutableStateFlow(false)
    val canStartShutterAnimation = _canStartShutterAnimation.asStateFlow()

    // 预览和拍摄使用同一个已加载快照，直到新 LUT 和配方都已就绪。
    private val _currentLutLook = MutableStateFlow(CameraLutLook.None)
    val currentLutLook = _currentLutLook.asStateFlow()

    var currentBaselineLutConfig: LutConfig? by mutableStateOf(null)
        private set

    private val _currentEnginePreviewSettings = MutableStateFlow<RawEnginePreviewSettings?>(null)
    val currentEnginePreviewSettings = _currentEnginePreviewSettings.asStateFlow()
    @Volatile
    private var yuvEnginePreviewPlan: RawEnginePreviewPlan? = null

    val horizonLockStabilizer = com.hinnka.mycamera.camera.HorizonLockStabilizer(getApplication())
    val zoomRampController = com.hinnka.mycamera.camera.ZoomRampController()
    val rackFocusController = com.hinnka.mycamera.camera.RackFocusController()
    private val _cinemaFramingGuide = MutableStateFlow(com.hinnka.mycamera.camera.CinemaFramingGuide.OFF)
    val cinemaFramingGuide = _cinemaFramingGuide.asStateFlow()
    private var zoomRampJob: kotlinx.coroutines.Job? = null
    private var rackFocusJob: kotlinx.coroutines.Job? = null

    fun cycleCinemaFramingGuide(): com.hinnka.mycamera.camera.CinemaFramingGuide {
        val next = _cinemaFramingGuide.value.next()
        _cinemaFramingGuide.value = next
        return next
    }

    fun setCinemaFramingGuide(guide: com.hinnka.mycamera.camera.CinemaFramingGuide) {
        _cinemaFramingGuide.value = guide
    }

    fun triggerZoomRamp() {
        val ramp = zoomRampController.state.value
        if (ramp.isRunning) {
            zoomRampJob?.cancel()
            zoomRampController.setRunning(false)
            return
        }
        val startZoom = zoomRatioByMain.coerceAtLeast(0.5f)
        val endZoom = if (kotlin.math.abs(startZoom - ramp.targetZoom) < 0.1f) {
            if (startZoom >= 1.8f) 1.0f else 2.0f
        } else {
            ramp.targetZoom
        }
        val durationMs = (ramp.duration.seconds * 1000f).toLong().coerceAtLeast(500L)
        zoomRampJob = viewModelScope.launch {
            zoomRampController.setRunning(true)
            val startTime = SystemClock.elapsedRealtime()
            try {
                while (true) {
                    val elapsed = SystemClock.elapsedRealtime() - startTime
                    val t = (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    val eased = com.hinnka.mycamera.camera.LogarithmicZoomScale.smoothstep(t)
                    val nextZoom = kotlin.math.exp(
                        kotlin.math.ln(startZoom) + (kotlin.math.ln(endZoom) - kotlin.math.ln(startZoom)) * eased
                    )
                    setZoomRatio(nextZoom)
                    if (t >= 1f) break
                    kotlinx.coroutines.delay(16L)
                }
            } finally {
                zoomRampController.setRunning(false)
            }
        }
    }

    fun triggerRackFocusPull() {
        val rf = rackFocusController.state.value
        val curFocus = state.value.focusDistance
        val minFocus = state.value.minimumFocusDistance.takeIf { it > 0f } ?: 10f
        if (rf.pointA == null) {
            rackFocusController.setPointA(curFocus)
            return
        }
        if (rf.pointB == null) {
            rackFocusController.setPointB(if (kotlin.math.abs(curFocus - rf.pointA) < 0.1f) minFocus * 0.5f else curFocus)
            return
        }
        if (rf.isPulling) {
            rackFocusJob?.cancel()
            rackFocusController.setPulling(false)
            return
        }
        val toB = !rf.atPointB
        val startD = if (toB) rf.pointA else rf.pointB
        val endD = if (toB) rf.pointB else rf.pointA
        val durationMs = (rf.duration.seconds * 1000f).toLong().coerceAtLeast(500L)
        setAutoFocus(false)
        rackFocusJob = viewModelScope.launch {
            rackFocusController.setPulling(true, toB)
            val startTime = SystemClock.elapsedRealtime()
            try {
                while (true) {
                    val elapsed = SystemClock.elapsedRealtime() - startTime
                    val t = (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    val eased = com.hinnka.mycamera.camera.LogarithmicZoomScale.smoothstep(t)
                    setFocusDistance(startD + (endD - startD) * eased)
                    if (t >= 1f) break
                    kotlinx.coroutines.delay(16L)
                }
            } finally {
                rackFocusController.setPulling(false, toB)
            }
        }
    }

    val aebCaptureController = com.hinnka.mycamera.camera.AebCaptureController()

    fun toggleClippingBlinkies() {
        val next = !userPreferencesRepository.current.clippingBlinkiesEnabled
        userPreferencesRepository.updateAsync { clippingBlinkiesEnabled = next }
    }

    fun runAebBurst() {
        if (aebCaptureController.state.value.isRunning) return
        val mode = aebCaptureController.state.value.mode
        if (mode == com.hinnka.mycamera.camera.AebMode.OFF) {
            capture()
            return
        }
        val curState = state.value
        val evRange = curState.getExposureCompensationRange()
        val evStep = curState.getExposureCompensationStep()
        val steps = aebCaptureController.computeStepIndices(
            mode = mode,
            baseEvIndex = curState.exposureCompensation,
            evStepSize = evStep,
            minEvIndex = evRange.lower,
            maxEvIndex = evRange.upper,
        )
        val baseEv = curState.exposureCompensation
        val app = getApplication<Application>()
        viewModelScope.launch {
            val tempDir = java.io.File(app.cacheDir, "aeb_session").apply { mkdirs() }
            runCatching { tempDir.listFiles()?.forEach { it.delete() } }
            val stagedFiles = mutableListOf<java.io.File>()
            aebCaptureController.begin(steps.size)
            try {
                steps.forEachIndexed { idx, evIdx ->
                    setExposureCompensation(evIdx)
                    kotlinx.coroutines.delay(140L)
                    val savedDeferred = async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                        kotlinx.coroutines.withTimeoutOrNull(4_500L) {
                            imageSavedEvent.firstOrNull { !it.isNullOrBlank() }
                        }
                    }
                    submitPhotoCapture()
                    val savedId = savedDeferred.await()
                    if (!savedId.isNullOrBlank()) {
                        val src = GalleryManager.getPhotoFile(app, savedId)
                        if (src.isFile && src.length() > 0L) {
                            val dst = java.io.File(tempDir, "aeb_${idx}_${System.currentTimeMillis()}.jpg")
                            val copied = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                runCatching { src.copyTo(dst, overwrite = true); dst.isFile && dst.length() > 0L }.getOrDefault(false)
                            }
                            if (copied) {
                                stagedFiles.add(dst)
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    runCatching { GalleryManager.deletePhoto(app, savedId) }
                                }
                            }
                        }
                    }
                    aebCaptureController.markShot(idx + 1)
                    kotlinx.coroutines.withTimeoutOrNull(2_000L) {
                        state.firstOrNull { !it.isCapturing }
                    }
                }
                if (stagedFiles.size >= 2) {
                    val merged = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.hinnka.mycamera.utils.CreativeLabProcessors.mergeMertensHdr(app, stagedFiles, "AEB")
                    }
                    android.widget.Toast.makeText(
                        app,
                        if (merged != null) "AEB HDR merged (${stagedFiles.size} frames) — Gallery kept clean"
                        else "AEB HDR merge failed",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            } finally {
                runCatching { tempDir.deleteRecursively() }
                setExposureCompensation(baseEv)
                aebCaptureController.finish()
            }
        }
    }
    val virtualNdCapture = com.hinnka.mycamera.camera.VirtualNdCapture()
    val virtualNdState = virtualNdCapture.state
    val burstSuperResProcessor = com.hinnka.mycamera.raw.BurstSuperResProcessor()
    val zslRingBuffer = com.hinnka.mycamera.camera.ZslRingBuffer<ByteArray>(
        estimatedFrameBytes = { 16L * 1024L * 1024L },
    )
    val hardwareBufferBurstStaging = com.hinnka.mycamera.camera.HardwareBufferBurstStaging(maxFrames = 6)
    private val zslTrimListener: (Int) -> Unit = { level ->
        zslRingBuffer.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            hardwareBufferBurstStaging.clear()
        }
    }

    private val _quickShotState = MutableStateFlow(com.hinnka.mycamera.camera.QuickShotState())
    val quickShotState = _quickShotState.asStateFlow()

    private val _macroModeState = MutableStateFlow(com.hinnka.mycamera.camera.MacroModeState())
    val macroModeState = _macroModeState.asStateFlow()

    private val _scenePreset = MutableStateFlow(com.hinnka.mycamera.camera.ScenePreset.NONE)
    val scenePreset = _scenePreset.asStateFlow()

    private val _sceneAdvisorHint = MutableStateFlow(com.hinnka.mycamera.camera.SceneAdvisorHint.BALANCED)
    val sceneAdvisorHint = _sceneAdvisorHint.asStateFlow()

    private val _portraitLightingState = MutableStateFlow(com.hinnka.mycamera.camera.PortraitLightingState())
    val portraitLightingState = _portraitLightingState.asStateFlow()

    private val _cinemaMonitoringState = MutableStateFlow(com.hinnka.mycamera.video.CinemaMonitoringState())
    val cinemaMonitoringState = _cinemaMonitoringState.asStateFlow()

    private val _teleprompterState = MutableStateFlow(com.hinnka.mycamera.video.TeleprompterState())
    val teleprompterState = _teleprompterState.asStateFlow()

    val audioConsoleController = com.hinnka.mycamera.video.AudioConsoleController(getApplication())

    val nightSightPipeline = com.hinnka.mycamera.camera.NightSightPipeline(getApplication())
    @Volatile private var lastNightModePlan: com.hinnka.mycamera.camera.UniversalNightModePlanner.NightModePlan? = null

    fun pushZslFrameSnapshot(timestampNs: Long, jpegBytes: ByteArray) {
        if (!zslRingBuffer.enabled || jpegBytes.isEmpty()) return
        zslRingBuffer.pushFrame(timestampNs, jpegBytes)
    }

    fun executePlannedNightSightMerge(
        frames: List<FloatArray>,
        width: Int,
        height: Int,
        darkFrame: FloatArray? = null,
    ): FloatArray? {
        val cfg = com.hinnka.mycamera.camera.UniversalNightModePlanner.config.value
        val plan = lastNightModePlan ?: com.hinnka.mycamera.camera.UniversalNightModePlanner.computePlan(
            config = cfg,
            motion = nightSightPipeline.motionState.value,
            autoIso = state.value.iso.takeIf { it > 0 } ?: 1600,
        )
        return nightSightPipeline.executePlannedMerge(
            frames = frames,
            width = width,
            height = height,
            config = cfg,
            plan = plan,
            darkFrame = darkFrame,
        )
    }
    val liveCompositeCapture = com.hinnka.mycamera.camera.LiveCompositeCapture()
    val multiExposureCapture = com.hinnka.mycamera.camera.MultiExposureCapture()

    private val _focusPeakingEnabled = MutableStateFlow(false)
    val focusPeakingEnabled = _focusPeakingEnabled.asStateFlow()

    private val _proExposurePriority = MutableStateFlow(com.hinnka.mycamera.camera.ProExposurePriority.MANUAL)
    val proExposurePriority = _proExposurePriority.asStateFlow()

    val subjectAwareLightingEngine = com.hinnka.mycamera.ml.SubjectAwareLightingEngine()
    val autoSceneClassifier = com.hinnka.mycamera.ml.AutoSceneClassifier().also { classifier ->
        val savedScene = runCatching {
            com.hinnka.mycamera.ml.SceneDetectorBackend.valueOf(
                userPreferencesRepository.current.selectedSceneDetectorBackend
            )
        }.getOrDefault(com.hinnka.mycamera.ml.SceneDetectorBackend.ML_KIT_FAST)
        classifier.setBackend(savedScene)
    }
    private val _magicTouchPointNorm = MutableStateFlow<Pair<Float, Float>?>(null)
    val magicTouchPointNorm: StateFlow<Pair<Float, Float>?> = _magicTouchPointNorm.asStateFlow()

    fun setMagicTouchPoint(normX: Float, normY: Float) {
        _magicTouchPointNorm.value = normX.coerceIn(0f, 1f) to normY.coerceIn(0f, 1f)
    }

    private var macroPreviousFocusPeaking: Boolean? = null

    private val _subjectMaskBackend = MutableStateFlow(
        runCatching {
            com.hinnka.mycamera.ml.SubjectMaskBackend.valueOf(
                userPreferencesRepository.current.selectedSubjectMaskBackend
            )
        }.getOrDefault(com.hinnka.mycamera.ml.SubjectMaskBackend.AUTO_BEST)
    )
    val subjectMaskBackend = _subjectMaskBackend.asStateFlow()
    private val _liveDepthBackend = MutableStateFlow(
        runCatching {
            com.hinnka.mycamera.ml.LiveDepthBackend.valueOf(
                userPreferencesRepository.current.selectedLiveDepthBackend
            )
        }.getOrDefault(com.hinnka.mycamera.ml.LiveDepthBackend.AUTO_FAST)
    )
    val liveDepthBackend = _liveDepthBackend.asStateFlow()
    private val _autoSceneEnabled = MutableStateFlow(userPreferencesRepository.current.autoSceneEnabledPref)
    val autoSceneEnabled = _autoSceneEnabled.asStateFlow()
    private val _keepManualEngineOnModeSwitch = MutableStateFlow(
        userPreferencesRepository.current.keepManualEngineOnModeSwitchPref
    )
    val keepManualEngineOnModeSwitch = _keepManualEngineOnModeSwitch.asStateFlow()

    init {
        com.hinnka.mycamera.camera.ModeUpgradeRuntimeState.hydrateFrom(userPreferencesRepository.current)
        zslRingBuffer.setEnabled(userPreferencesRepository.current.zslEnabled)
        if (userPreferencesRepository.current.subjectDetailBoostPref) {
            com.hinnka.mycamera.utils.UniversalEngineFxStore.update { it.copy(subjectDetailBoost = true) }
        }
    }

    fun setSubjectDetailBoost(enabled: Boolean) {
        com.hinnka.mycamera.utils.UniversalEngineFxStore.update { it.copy(subjectDetailBoost = enabled) }
        userPreferencesRepository.updateAsync { subjectDetailBoostPref = enabled }
        syncLiveDepthLoop()
    }

    fun setSubjectMaskBackend(backend: com.hinnka.mycamera.ml.SubjectMaskBackend) {
        _subjectMaskBackend.value = backend
        userPreferencesRepository.updateAsync { selectedSubjectMaskBackend = backend.name }
    }

    fun cycleSubjectMaskBackend() {
        setSubjectMaskBackend(_subjectMaskBackend.value.next())
    }

    fun setLiveDepthBackend(backend: com.hinnka.mycamera.ml.LiveDepthBackend) {
        _liveDepthBackend.value = backend
        userPreferencesRepository.updateAsync { selectedLiveDepthBackend = backend.name }
        // Restart live loop immediately so switching away from a heavy model frees GPU right away.
        liveDepthJob?.cancel()
        liveDepthJob = null
        syncLiveDepthLoop()
    }

    fun setKeepManualEngineOnModeSwitch(enabled: Boolean) {
        _keepManualEngineOnModeSwitch.value = enabled
        userPreferencesRepository.updateAsync { keepManualEngineOnModeSwitchPref = enabled }
    }

    fun setDefaultBokehStyle(style: com.hinnka.mycamera.processor.BokehStyle) {
        userPreferencesRepository.updateAsync { defaultBokehStyle = style }
    }
    private var autoSceneJob: Job? = null

    private val _colorBalanceParams = MutableStateFlow(com.hinnka.mycamera.lut.ColorBalanceRgbParams())
    val colorBalanceParams = _colorBalanceParams.asStateFlow()

    private val _waveletParams = MutableStateFlow(com.hinnka.mycamera.lut.WaveletContrastParams())
    val waveletParams = _waveletParams.asStateFlow()

    private val _filmEmulationParams = MutableStateFlow(com.hinnka.mycamera.lut.FilmEmulationParams())
    val filmEmulationParams = _filmEmulationParams.asStateFlow()

    private val _opticalFilterParams = MutableStateFlow(com.hinnka.mycamera.lut.OpticalFilterParams())
    val opticalFilterParams = _opticalFilterParams.asStateFlow()

    private val _vintageBokehProfile = MutableStateFlow(com.hinnka.mycamera.lut.OpticalBokehProfile.OFF)
    val vintageBokehProfile = _vintageBokehProfile.asStateFlow()

    private val _smartExifFrameStyle = MutableStateFlow(com.hinnka.mycamera.frame.SmartExifFrameStyle.OFF)
    val smartExifFrameStyle = _smartExifFrameStyle.asStateFlow()

    private val _autoHorizonUprightEnabled = MutableStateFlow(false)
    val autoHorizonUprightEnabled = _autoHorizonUprightEnabled.asStateFlow()

    private val _focusBracketState = MutableStateFlow(com.hinnka.mycamera.camera.FocusBracketState())
    val focusBracketState = _focusBracketState.asStateFlow()
    private val _focusFusionState = MutableStateFlow(com.hinnka.mycamera.camera.FocusFusionState())
    val focusFusionState = _focusFusionState.asStateFlow()
    val focusFusionSheetOpen = MutableStateFlow(false)
    val focusFusionArmed = MutableStateFlow(false)
    private var focusFusionJob: kotlinx.coroutines.Job? = null
    @Volatile
    private var suppressAutoSaveForStack: Boolean = false

    fun armFocusFusion(config: com.hinnka.mycamera.camera.FocusFusionConfig) {
        _focusFusionState.value = _focusFusionState.value.copy(config = config)
        focusFusionArmed.value = true
        focusFusionSheetOpen.value = false
        val app = getApplication<Application>()
        android.widget.Toast.makeText(
            app,
            "Focus Fusion ready (${config.frameCount}f) — frame shot & tap Shutter",
            android.widget.Toast.LENGTH_SHORT,
        ).show()
    }

    fun disarmFocusFusion() {
        focusFusionArmed.value = false
    }

    private fun focusFusionTempDir(app: Application): java.io.File =
        java.io.File(app.cacheDir, "focus_fusion_session").apply { mkdirs() }

    private fun clearFocusFusionTempDir(app: Application) {
        runCatching { java.io.File(app.cacheDir, "focus_fusion_session").deleteRecursively() }
    }

    private val _intervalCaptureState = MutableStateFlow(com.hinnka.mycamera.camera.IntervalCaptureState())
    val intervalCaptureState = _intervalCaptureState.asStateFlow()
    private var intervalCaptureJob: kotlinx.coroutines.Job? = null
    private var focusBracketJob: kotlinx.coroutines.Job? = null

    val hdrDualExposureController = com.hinnka.mycamera.camera.HdrDualExposureController()

    @Volatile
    private var gyroMotionPsfEstimatorInitialized = false

    val gyroMotionPsfEstimator by lazy {
        gyroMotionPsfEstimatorInitialized = true
        com.hinnka.mycamera.camera.GyroMotionPsfEstimator(getApplication())
    }

    fun exportLinearDng(
        outFile: java.io.File,
        linearRgb: FloatArray,
        width: Int,
        height: Int,
    ): Boolean = com.hinnka.mycamera.raw.LinearDngWriter.write(outFile, linearRgb, width, height)

    private val _liveHistogramBins = MutableStateFlow<FloatArray?>(null)
    val liveHistogramBins = _liveHistogramBins.asStateFlow()

    private val _zeroDceNightEnabled = MutableStateFlow(false)
    val zeroDceNightEnabled = _zeroDceNightEnabled.asStateFlow()

    private val _neuralWbEnabled = MutableStateFlow(false)
    val neuralWbEnabled = _neuralWbEnabled.asStateFlow()

    private val _liveDepthBokehEnabled = MutableStateFlow(false)
    val liveDepthBokehEnabled = _liveDepthBokehEnabled.asStateFlow()

    private val _lensOpticalConfig = MutableStateFlow(com.hinnka.mycamera.lut.LensOpticalConfig())
    val lensOpticalConfig = _lensOpticalConfig.asStateFlow()

    private val _astroStackMode = MutableStateFlow(com.hinnka.mycamera.raw.AstroStackAndMtfProcessor.StackMode.STAR_MEAN_CLIP)
    val astroStackMode = _astroStackMode.asStateFlow()

    fun toggleLensOpticalCorrection() {
        val cur = _lensOpticalConfig.value
        val equivMm = state.value.getCurrentCameraInfo()?.focalLength35mmEquivalent ?: 24f
        _lensOpticalConfig.value = if (!cur.enabled) {
            com.hinnka.mycamera.lut.LensOpticalCorrectionShader.defaultForFocal35mm(equivMm, enabled = true)
        } else {
            cur.copy(enabled = false)
        }
        syncCreativeShadersToRenderers()
    }

    fun cycleAstroStackMode() {
        _astroStackMode.value = _astroStackMode.value.next()
    }

    fun matchReferencePhotoToCube(uri: android.net.Uri): java.io.File? {
        val file = com.hinnka.mycamera.lut.ReferenceColorMatcherLut.matchAndExportCube(getApplication(), uri)
        val built = com.hinnka.mycamera.lut.ReferenceColorMatcherLut.buildLutConfigFromUri(getApplication(), uri)
        if (built != null) {
            runCatching {
                val info = contentRepository.importGeneratedLut(built.second, built.first, "Matched")
                setLut(info.id)
            }
        }
        return file
    }

    private var liveDepthJob: Job? = null

    fun currentDepthModeKey(): String {
        val st = state.value
        return when {
            st.captureMode == CaptureMode.VIDEO -> "VIDEO"
            st.captureMode == CaptureMode.PORTRAIT -> "PORTRAIT"
            com.hinnka.mycamera.camera.UniversalNightModePlanner.config.value.enabled -> "NIGHT"
            _macroModeState.value.enabled -> "MACRO"
            st.isProfessionalMode -> "PRO"
            else -> "PHOTO"
        }
    }

    private val allDepthModes = setOf("PHOTO", "PRO", "PORTRAIT", "VIDEO", "NIGHT", "MACRO")

    fun isDepthEnabledForCurrentMode(): Boolean {
        val cur = com.hinnka.mycamera.camera.ProLabStore.state.value
        return cur.universalDepthEnabled || currentDepthModeKey() in cur.depthEnabledModes
    }

    fun toggleDepthForMode(modeKey: String = currentDepthModeKey()) {
        var nowOn = false
        com.hinnka.mycamera.camera.ProLabStore.update { cur ->
            val nextSet = if (modeKey in cur.depthEnabledModes) {
                cur.depthEnabledModes - modeKey
            } else {
                cur.depthEnabledModes + modeKey
            }
            nowOn = modeKey in nextSet
            cur.copy(
                depthEnabledModes = nextSet,
                universalDepthEnabled = nextSet.size == allDepthModes.size && cur.universalDepthEnabled,
            )
        }
        if (modeKey == "VIDEO" && !nowOn) {
            com.hinnka.mycamera.video.VideoRecorder.latestDepthMask = null
        }
        if (!nowOn && modeKey == currentDepthModeKey() && _liveDepthBokehEnabled.value) {
            _liveDepthBokehEnabled.value = false
        }
        syncLiveDepthLoop()
        syncCreativeShadersToRenderers()
        val app = getApplication<android.app.Application>()
        viewModelScope.launch(Dispatchers.Main) {
            android.widget.Toast.makeText(
                app,
                "Depth Model ($modeKey): ${if (nowOn) "ON" else "OFF"}",
                android.widget.Toast.LENGTH_SHORT,
            ).show()
        }
    }

    /** Toggles the Depth Model across ALL camera modes (Photo, Pro, Portrait, Video, Night, Macro). */
    fun toggleUniversalDepthModel() {
        var nowOn = false
        com.hinnka.mycamera.camera.ProLabStore.update { cur ->
            nowOn = !cur.universalDepthEnabled
            cur.copy(
                universalDepthEnabled = nowOn,
                depthEnabledModes = if (nowOn) allDepthModes else emptySet(),
            )
        }
        if (!nowOn) {
            com.hinnka.mycamera.video.VideoRecorder.latestDepthMask = null
            _liveDepthBokehEnabled.value = false
        }
        syncLiveDepthLoop()
        syncCreativeShadersToRenderers()
        val app = getApplication<android.app.Application>()
        viewModelScope.launch(Dispatchers.Main) {
            android.widget.Toast.makeText(
                app,
                "Depth Model (All Modes): ${if (nowOn) "ON" else "OFF"}",
                android.widget.Toast.LENGTH_SHORT,
            ).show()
        }
    }

    private fun syncLiveDepthLoop() {
        val modeDepth = isDepthEnabledForCurrentMode()
        val detailBoostWanted = com.hinnka.mycamera.utils.UniversalEngineFxStore.state.value.subjectDetailBoost
        val needed = _liveDepthBokehEnabled.value || _virtualLightingConfig.value.enabled || _autoSceneEnabled.value || modeDepth || detailBoostWanted
        if (needed) {
            if (liveDepthJob?.isActive == true) return
            liveDepthJob = viewModelScope.launch(Dispatchers.Default) {
                val appCtx = getApplication<android.app.Application>()
                suspend fun resolveSelectedLiveDepthModel(): com.hinnka.mycamera.ml.DepthModel.Estimator? =
                    when (val choice = _liveDepthBackend.value) {
                        com.hinnka.mycamera.ml.LiveDepthBackend.SILHOUETTE_ONLY -> null
                        com.hinnka.mycamera.ml.LiveDepthBackend.AUTO_FAST ->
                            com.hinnka.mycamera.ml.DepthModelManager.resolveFastLiveEstimator(appCtx)
                        else -> choice.builtInModel?.let {
                            com.hinnka.mycamera.ml.DepthModelManager.resolveEstimatorIfInstalled(appCtx, it)
                        } ?: choice.catalogHint?.let {
                            com.hinnka.mycamera.ml.DepthModelManager.resolveImportedMatchIfInstalled(appCtx, it)
                        }
                    }

                var lastDepthBackend = _liveDepthBackend.value
                var model = resolveSelectedLiveDepthModel()
                var lastModelRetryMs = android.os.SystemClock.elapsedRealtime()
                if (model == null) {
                    val modeLabel = lastDepthBackend.label
                    com.hinnka.mycamera.utils.PLog.d("DepthBokeh", "Live depth inactive ($modeLabel); using fast segmentation + 3D silhouette bevel normals")
                } else {
                    com.hinnka.mycamera.utils.PLog.d("DepthBokeh", "Live object segmentation + 3D depth normals running with model=${model.persistedName}")
                }
                while (isActive && (_liveDepthBokehEnabled.value || _virtualLightingConfig.value.enabled || _autoSceneEnabled.value || isDepthEnabledForCurrentMode() || com.hinnka.mycamera.utils.UniversalEngineFxStore.state.value.subjectDetailBoost)) {
                    val currentBackend = _liveDepthBackend.value
                    if (currentBackend != lastDepthBackend) {
                        lastDepthBackend = currentBackend
                        model = resolveSelectedLiveDepthModel()
                        lastModelRetryMs = android.os.SystemClock.elapsedRealtime()
                        com.hinnka.mycamera.utils.PLog.d("DepthBokeh", "Live depth backend switched to ${currentBackend.label} (loaded=${model?.persistedName ?: "none"})")
                    } else if (model == null && currentBackend != com.hinnka.mycamera.ml.LiveDepthBackend.SILHOUETTE_ONLY) {
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (now - lastModelRetryMs >= 4000L) {
                            lastModelRetryMs = now
                            model = resolveSelectedLiveDepthModel()
                            if (model != null) {
                                com.hinnka.mycamera.utils.PLog.d("DepthBokeh", "Live depth model ready: ${model.persistedName}")
                            }
                        }
                    }
                    val view = glSurfaceView
                    val sampleEdge = 192
                    val loopDelayMs = if (model != null) 950L else 750L
                    if (view != null && !state.value.isCapturing) {
                        val frame = withTimeoutOrNull(600L) {
                            suspendCancellableCoroutine<android.graphics.Bitmap?> { cont ->
                                var resumed = false
                                runCatching {
                                    view.capturePreviewFrame(sampleEdge) { bmp ->
                                        if (!resumed && cont.isActive) {
                                            resumed = true
                                            cont.resumeWith(Result.success(bmp))
                                        } else {
                                            bmp.recycle()
                                        }
                                    }
                                }.onFailure {
                                    if (!resumed && cont.isActive) {
                                        resumed = true
                                        cont.resumeWith(Result.success(null))
                                    }
                                }
                            }
                        }
                        if (frame != null && !frame.isRecycled) {
                            try {
                                val appCtx = getApplication<android.app.Application>()
                                // Run selected segmentation model (DeepLab v3 / Selfie Multiclass 256 / ML Kit)
                                // so downloaded models genuinely replace ML Kit on the live viewfinder.
                                if (_virtualLightingConfig.value.enabled || _liveDepthBokehEnabled.value || _autoSceneEnabled.value || com.hinnka.mycamera.utils.UniversalEngineFxStore.state.value.subjectDetailBoost) {
                                    val chosenMask = _subjectMaskBackend.value
                                    val targetSegId = when (chosenMask) {
                                        com.hinnka.mycamera.ml.SubjectMaskBackend.SELFIE_MULTICLASS ->
                                            com.hinnka.mycamera.ml.TfliteVisionModelRunner.ID_SELFIE_MULTICLASS
                                                .takeIf { com.hinnka.mycamera.ml.TfliteVisionModelRunner.isModelAvailable(appCtx, it) }
                                        com.hinnka.mycamera.ml.SubjectMaskBackend.DEEPLAB_V3 ->
                                            com.hinnka.mycamera.ml.TfliteVisionModelRunner.ID_DEEPLAB_V3
                                                .takeIf { com.hinnka.mycamera.ml.TfliteVisionModelRunner.isModelAvailable(appCtx, it) }
                                        com.hinnka.mycamera.ml.SubjectMaskBackend.DIS_ISNET,
                                        com.hinnka.mycamera.ml.SubjectMaskBackend.ORMBG,
                                        com.hinnka.mycamera.ml.SubjectMaskBackend.MODNET,
                                        com.hinnka.mycamera.ml.SubjectMaskBackend.UNISAL_SALIENCY,
                                        com.hinnka.mycamera.ml.SubjectMaskBackend.HAIR_SEGMENTER ->
                                            chosenMask.catalogModelId?.takeIf {
                                                com.hinnka.mycamera.ml.TfliteVisionModelRunner.isModelAvailable(appCtx, it)
                                            }
                                        com.hinnka.mycamera.ml.SubjectMaskBackend.MAGIC_TOUCH -> null
                                        com.hinnka.mycamera.ml.SubjectMaskBackend.AUTO_BEST -> {
                                            val preferSelfie = state.value.captureMode == CaptureMode.PORTRAIT ||
                                                cameraController.getLensFacing() == android.hardware.camera2.CameraCharacteristics.LENS_FACING_FRONT
                                            val ordered = if (preferSelfie) {
                                                listOf(
                                                    com.hinnka.mycamera.ml.TfliteVisionModelRunner.ID_SELFIE_MULTICLASS,
                                                    "modnet_litert",
                                                    "mediapipe_hair_segmenter",
                                                    "dis_isnet_litert",
                                                    "ormbg_litert",
                                                    "unisal_saliency_fp16",
                                                    com.hinnka.mycamera.ml.TfliteVisionModelRunner.ID_DEEPLAB_V3,
                                                )
                                            } else {
                                                listOf(
                                                    "dis_isnet_litert",
                                                    "ormbg_litert",
                                                    "unisal_saliency_fp16",
                                                    com.hinnka.mycamera.ml.TfliteVisionModelRunner.ID_DEEPLAB_V3,
                                                    "modnet_litert",
                                                    com.hinnka.mycamera.ml.TfliteVisionModelRunner.ID_SELFIE_MULTICLASS,
                                                )
                                            }
                                            ordered.firstOrNull {
                                                com.hinnka.mycamera.ml.TfliteVisionModelRunner.isModelAvailable(appCtx, it)
                                            }
                                        }
                                        com.hinnka.mycamera.ml.SubjectMaskBackend.ML_KIT_SUBJECT -> null
                                    }
                                    val segResult = if (chosenMask == com.hinnka.mycamera.ml.SubjectMaskBackend.MAGIC_TOUCH &&
                                        com.hinnka.mycamera.ml.MediaPipeTasksRunner.isModelAvailable(
                                            appCtx,
                                            com.hinnka.mycamera.ml.MediaPipeTasksRunner.ID_MAGIC_TOUCH,
                                        )
                                    ) {
                                        val tp = _magicTouchPointNorm.value
                                        com.hinnka.mycamera.ml.MediaPipeTasksRunner.segmentAtPoint(
                                            context = appCtx,
                                            bitmap = frame,
                                            tapX = tp?.first ?: 0.5f,
                                            tapY = tp?.second ?: 0.5f,
                                        )
                                    } else if (targetSegId != null) {
                                        com.hinnka.mycamera.ml.TfliteVisionModelRunner.segmentForeground(appCtx, targetSegId, frame)
                                    } else null
                                    if (segResult != null) {
                                        subjectAwareLightingEngine.updateFromExternalMask(
                                            segResult.mask,
                                            segResult.width,
                                            segResult.height,
                                        )
                                    } else {
                                        subjectAwareLightingEngine.processPreviewBitmapAsync(frame)
                                    }

                                    // 3D face mesh overlay disabled per user preference; keep engine cleared.
                                    com.hinnka.mycamera.ml.MediaPipeFaceMeshEngine.clear()

                                    // Anchor subject centroid/box via EfficientDet if downloaded.
                                    if (_virtualLightingConfig.value.enabled) {
                                        val detId = listOf(
                                            com.hinnka.mycamera.ml.TfliteVisionModelRunner.ID_EFFICIENTDET_LITE2,
                                            com.hinnka.mycamera.ml.TfliteVisionModelRunner.ID_EFFICIENTDET_LITE0,
                                        ).firstOrNull {
                                            com.hinnka.mycamera.ml.TfliteVisionModelRunner.isModelAvailable(appCtx, it)
                                        }
                                        if (detId != null) {
                                            val boxes = com.hinnka.mycamera.ml.TfliteVisionModelRunner.detectObjects(appCtx, detId, frame)
                                            if (boxes.isNotEmpty()) {
                                                subjectAwareLightingEngine.updateFromDetectedObjects(boxes)
                                            }
                                        }
                                    }
                                }
                                    val activeModel = model
                                    val depthWanted = _liveDepthBokehEnabled.value ||
                                        _virtualLightingConfig.value.enabled ||
                                        isDepthEnabledForCurrentMode() ||
                                        com.hinnka.mycamera.utils.UniversalEngineFxStore.state.value.subjectDetailBoost
                                    if (activeModel != null && depthWanted) {
                                        val depth = com.hinnka.mycamera.ml.SharedDepthEstimator.estimateDepth(
                                            appCtx,
                                            frame,
                                            activeModel,
                                        )
                                        if (depth != null && (_liveDepthBokehEnabled.value || _virtualLightingConfig.value.enabled || isDepthEnabledForCurrentMode() || com.hinnka.mycamera.utils.UniversalEngineFxStore.state.value.subjectDetailBoost)) {
                                            subjectAwareLightingEngine.updateFromDepthMap(depth)
                                            if (currentDepthModeKey() == "VIDEO" && com.hinnka.mycamera.video.VideoRecorder.backgroundBlurStyle != com.hinnka.mycamera.video.VideoBackgroundBlurStyle.OFF) {
                                                com.hinnka.mycamera.video.VideoRecorder.updateDepthMask(depth.width, depth.height, depth.values)
                                            }
                                        }
                                    }
                            } finally {
                                if (!frame.isRecycled) frame.recycle()
                            }
                        }
                    }
                    delay(loopDelayMs)
                }
            }
        } else {
            liveDepthJob?.cancel()
            liveDepthJob = null
            subjectAwareLightingEngine.clearMask()
            com.hinnka.mycamera.ml.MediaPipeFaceMeshEngine.clear()
            if (!state.value.isCapturing) {
                viewModelScope.launch(Dispatchers.Default) {
                    com.hinnka.mycamera.ml.SharedDepthEstimator.close()
                }
            }
        }
    }

    fun toggleLiveDepthBokeh() {
        val next = !_liveDepthBokehEnabled.value
        _liveDepthBokehEnabled.value = next
        if (next && _vintageBokehProfile.value == com.hinnka.mycamera.lut.OpticalBokehProfile.OFF) {
            _vintageBokehProfile.value = com.hinnka.mycamera.lut.OpticalBokehProfile.SWIRLY_HELIOS
            syncCreativeShadersToRenderers()
        } else if (!next && _vintageBokehProfile.value != com.hinnka.mycamera.lut.OpticalBokehProfile.OFF) {
            _vintageBokehProfile.value = com.hinnka.mycamera.lut.OpticalBokehProfile.OFF
            syncCreativeShadersToRenderers()
        }
        syncLiveDepthLoop()
    }

    fun applyActiveSmartExifFrame(
        bitmap: android.graphics.Bitmap,
        lensLabel: String,
        aperture: String,
        shutter: String,
        iso: String,
    ): android.graphics.Bitmap {
        val style = _smartExifFrameStyle.value
        if (style == com.hinnka.mycamera.frame.SmartExifFrameStyle.OFF) return bitmap
        val engine = resolveActiveRenderingEngine()
        return com.hinnka.mycamera.frame.SmartExifFrame.renderFrame(
            source = bitmap,
            style = style,
            exifSummary = "$lensLabel • $aperture • $shutter • $iso • ${engine.name}",
        )
    }

    @Volatile
    private var tiledRestorationRunnerInitialized = false

    val tiledRestorationRunner by lazy {
        tiledRestorationRunnerInitialized = true
        com.hinnka.mycamera.ml.TiledRestorationModelRunner(getApplication())
    }

    fun toggleZeroDceNight() {
        _zeroDceNightEnabled.value = !_zeroDceNightEnabled.value
        syncCreativeShadersToRenderers()
    }

    fun toggleNeuralWb() {
        _neuralWbEnabled.value = !_neuralWbEnabled.value
        syncCreativeShadersToRenderers()
    }

    private val _externalMicSummary = MutableStateFlow(
        com.hinnka.mycamera.video.ExternalMicProfileManager.detectActiveMic(getApplication())
    )
    val externalMicSummary = _externalMicSummary.asStateFlow()

    private val externalMicCallback: android.media.AudioDeviceCallback? =
        com.hinnka.mycamera.video.ExternalMicProfileManager.registerHotPlugCallback(getApplication()) { summary ->
            _externalMicSummary.value = summary
            if (summary.isExternal) {
                audioConsoleController.setGainDb(summary.savedGainDb)
                audioConsoleController.setSafetyLimiter(summary.savedLimiter)
            }
        }

    fun refreshExternalMic(): com.hinnka.mycamera.video.ExternalMicProfileManager.MicDeviceSummary {
        val detected = com.hinnka.mycamera.video.ExternalMicProfileManager.detectActiveMic(getApplication())
        _externalMicSummary.value = detected
        if (detected.isExternal) {
            audioConsoleController.setGainDb(detected.savedGainDb)
            audioConsoleController.setSafetyLimiter(detected.savedLimiter)
        }
        return detected
    }

    fun saveShootingBank(slot: com.hinnka.mycamera.camera.CustomShootingBanks.BankSlot): com.hinnka.mycamera.camera.CustomShootingBanks.ShootingBankSnapshot {
        val prefs = userPreferencesRepository.current
        return com.hinnka.mycamera.camera.CustomShootingBanks.save(
            context = getApplication(),
            slot = slot,
            engine = prefs.rawRenderingEngine,
            lutId = prefs.lutId,
            aspectRatio = state.value.aspectRatio,
            cb = _colorBalanceParams.value,
            film = _filmEmulationParams.value,
            optical = _opticalFilterParams.value,
            bokeh = _vintageBokehProfile.value,
            frame = _smartExifFrameStyle.value,
        )
    }

    fun loadShootingBank(slot: com.hinnka.mycamera.camera.CustomShootingBanks.BankSlot): Boolean {
        val snap = com.hinnka.mycamera.camera.CustomShootingBanks.load(getApplication(), slot) ?: return false
        runCatching { RawRenderingEngine.valueOf(snap.engineName) }.getOrNull()?.let { setRawColorEngine(it) }
        runCatching { AspectRatio.valueOf(snap.aspectRatioName) }.getOrNull()?.let { setAspectRatio(it) }
        if (snap.lutId != null) setLut(snap.lutId)
        _colorBalanceParams.value = com.hinnka.mycamera.lut.ColorBalanceRgbParams(
            enabled = snap.cbEnabled,
            saturation = snap.cbSaturation,
            brilliance = snap.cbBrilliance,
        )
        _filmEmulationParams.value = _filmEmulationParams.value.copy(
            grainAmount = snap.grainAmount,
            halationAmount = snap.halationAmount,
        )
        runCatching { com.hinnka.mycamera.lut.ProMistStrength.valueOf(snap.proMistName) }.getOrNull()?.let { pm ->
            _opticalFilterParams.value = _opticalFilterParams.value.copy(proMist = pm)
        }
        runCatching { com.hinnka.mycamera.lut.OpticalBokehProfile.valueOf(snap.bokehName) }.getOrNull()?.let {
            _vintageBokehProfile.value = it
        }
        runCatching { com.hinnka.mycamera.frame.SmartExifFrameStyle.valueOf(snap.frameName) }.getOrNull()?.let {
            _smartExifFrameStyle.value = it
        }
        syncCreativeShadersToRenderers()
        return true
    }

    private val _proScopeMode = MutableStateFlow(com.hinnka.mycamera.ui.camera.ProScopeMode.OFF)
    val proScopeMode = _proScopeMode.asStateFlow()

    fun cycleProScopeMode() {
        _proScopeMode.value = _proScopeMode.value.next()
    }

    fun setProScopeMode(mode: com.hinnka.mycamera.ui.camera.ProScopeMode) {
        _proScopeMode.value = mode
    }

    fun resolveInSensorZoomPlan(requestedZoom: Float): com.hinnka.mycamera.camera.InSensorZoomController.ZoomPlan =
        com.hinnka.mycamera.camera.InSensorZoomController.resolvePlan(state.value.currentCameraId, requestedZoom)

    fun calibrateCurrentLensGrayCard(): com.hinnka.mycamera.camera.PerLensCalibrationStore.LensCalibration {
        val camId = state.value.currentCameraId
        var tempOffset = 0f
        var tintOffset = 0f
        val view = glSurfaceView
        if (view != null) {
            view.capturePreviewFrame(96) { bmp ->
                try {
                    val cx = bmp.width / 2
                    val cy = bmp.height / 2
                    val half = minOf(10, cx, cy)
                    var sumR = 0.0
                    var sumG = 0.0
                    var sumB = 0.0
                    var count = 0
                    for (y in (cy - half)..(cy + half)) {
                        for (x in (cx - half)..(cx + half)) {
                            val px = bmp.getPixel(x, y)
                            sumR += ((px shr 16) and 0xFF) / 255.0
                            sumG += ((px shr 8) and 0xFF) / 255.0
                            sumB += (px and 0xFF) / 255.0
                            count++
                        }
                    }
                    if (count > 0) {
                        val r = (sumR / count).coerceAtLeast(1e-3)
                        val g = (sumG / count).coerceAtLeast(1e-3)
                        val b = (sumB / count).coerceAtLeast(1e-3)
                        val gray = (r + g + b) / 3.0
                        // Blue-minus-Red imbalance maps to warm/cool temp offset; Green maps to tint.
                        tempOffset = (((b - r) / gray) * 40f).toFloat().coerceIn(-40f, 40f)
                        tintOffset = (((gray - g) / gray) * 40f).toFloat().coerceIn(-40f, 40f)
                        com.hinnka.mycamera.camera.PerLensCalibrationStore.saveGrayCardCalibration(
                            context = getApplication(),
                            cameraId = camId,
                            tempOffset = tempOffset,
                            tintOffset = tintOffset,
                            blackOffset = 0f,
                        )
                    }
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
        }
        return com.hinnka.mycamera.camera.PerLensCalibrationStore.saveGrayCardCalibration(
            context = getApplication(),
            cameraId = camId,
            tempOffset = tempOffset,
            tintOffset = tintOffset,
            blackOffset = 0f,
        )
    }

    /** Refreshes full-frame object mask + 3D depth normals asynchronously for capture-time relighting/bokeh. */
    fun refreshDepthNormalsForCapture() {
        if (!_virtualLightingConfig.value.enabled && !_liveDepthBokehEnabled.value && !isDepthEnabledForCurrentMode()) return
        val view = glSurfaceView ?: return
        viewModelScope.launch(Dispatchers.Default) {
            val model = com.hinnka.mycamera.ml.DepthModelManager.resolveBestEstimator(getApplication())
            val frame = withTimeoutOrNull(700L) {
                suspendCancellableCoroutine<android.graphics.Bitmap?> { cont ->
                    var resumed = false
                    runCatching {
                        view.capturePreviewFrame(512) { bmp ->
                            if (!resumed && cont.isActive) {
                                resumed = true
                                cont.resumeWith(Result.success(bmp))
                            } else {
                                bmp.recycle()
                            }
                        }
                    }.onFailure {
                        if (!resumed && cont.isActive) {
                            resumed = true
                            cont.resumeWith(Result.success(null))
                        }
                    }
                }
            } ?: return@launch
            try {
                if (_virtualLightingConfig.value.enabled) {
                    subjectAwareLightingEngine.processPreviewBitmapAsync(frame, forceFullCapture = true)
                }
                if (model != null) {
                    val depth = com.hinnka.mycamera.ml.SharedDepthEstimator.estimateDepth(
                        getApplication(),
                        frame,
                        model,
                    )
                    if (depth != null) {
                        subjectAwareLightingEngine.updateFromDepthMap(depth)
                    }
                }
            } finally {
                if (!frame.isRecycled) frame.recycle()
            }
        }
    }

    fun setAutoSubjectLightEnabled(enabled: Boolean) {
        subjectAwareLightingEngine.setAutoSubjectLightEnabled(enabled)
        syncCreativeShadersToRenderers()
    }

    fun cycleVintageBokehProfile() {
        _vintageBokehProfile.value = _vintageBokehProfile.value.next()
        syncCreativeShadersToRenderers()
    }

    fun setVintageBokehProfile(profile: com.hinnka.mycamera.lut.OpticalBokehProfile) {
        if (_vintageBokehProfile.value == profile) return
        _vintageBokehProfile.value = profile
        syncCreativeShadersToRenderers()
        if (profile != com.hinnka.mycamera.lut.OpticalBokehProfile.OFF) {
            syncLiveDepthLoop()
        }
    }

    fun cycleSmartExifFrameStyle() {
        val entries = com.hinnka.mycamera.frame.SmartExifFrameStyle.entries
        val cur = _smartExifFrameStyle.value
        _smartExifFrameStyle.value = entries[(cur.ordinal + 1) % entries.size]
    }

    fun toggleAutoHorizonUpright() {
        _autoHorizonUprightEnabled.value = !_autoHorizonUprightEnabled.value
    }

    fun startFocusBracket(near: Float, far: Float, count: Int, autoMerge: Boolean) {
        focusBracketJob?.cancel()
        val wasAutoFocus = state.value.isAutoFocus
        focusBracketJob = viewModelScope.launch {
            _focusBracketState.value = com.hinnka.mycamera.camera.FocusBracketState(
                outcome = com.hinnka.mycamera.camera.FocusBracketOutcome.RUNNING,
                total = count,
                accepted = 0,
            )
            try {
                setAutoFocus(false)
                for (i in 0 until count) {
                    val frac = if (count <= 1) 0f else i.toFloat() / (count - 1).toFloat()
                    val targetDist = near + (far - near) * frac
                    setFocusDistance(targetDist)
                    kotlinx.coroutines.delay(140L)
                    capture()
                    _focusBracketState.value = _focusBracketState.value.copy(accepted = i + 1)
                    kotlinx.coroutines.delay(450L)
                }
                _focusBracketState.value = _focusBracketState.value.copy(
                    outcome = com.hinnka.mycamera.camera.FocusBracketOutcome.COMPLETE,
                )
            } finally {
                setAutoFocus(wasAutoFocus)
            }
        }
    }

    fun stopFocusBracket() {
        focusBracketJob?.cancel()
        _focusBracketState.value = _focusBracketState.value.copy(
            outcome = com.hinnka.mycamera.camera.FocusBracketOutcome.STOPPED,
        )
    }

    fun updateFocusFusionConfig(config: com.hinnka.mycamera.camera.FocusFusionConfig) {
        _focusFusionState.value = _focusFusionState.value.copy(config = config)
    }

    fun startFocusFusion(config: com.hinnka.mycamera.camera.FocusFusionConfig) {
        if (_focusFusionState.value.isBusy) return
        focusFusionSheetOpen.value = false
        focusFusionJob?.cancel()
        val app = getApplication<Application>()
        val minFocus = state.value.minimumFocusDistance.takeIf { it.isFinite() && it > 0.1f } ?: 10f
        val wasAutoFocus = state.value.isAutoFocus
        val steps = com.hinnka.mycamera.camera.FocusFusionEngine.buildFocusSteps(minFocus, config)
        focusFusionJob = viewModelScope.launch {
            val sessionDir = focusFusionTempDir(app)
            runCatching { sessionDir.listFiles()?.forEach { it.delete() } }
            val captured = mutableListOf<com.hinnka.mycamera.camera.FocusFusionFrame>()
            _focusFusionState.value = com.hinnka.mycamera.camera.FocusFusionState(
                phase = com.hinnka.mycamera.camera.FocusFusionPhase.CAPTURING,
                config = config,
                capturedCount = 0,
                totalCount = steps.size,
                frames = emptyList(),
                errorMessage = null,
            )
            try {
                // Prevent intermediate focus slices from ever exporting to the device gallery (MediaStore)!
                suppressAutoSaveForStack = true
                // Lock manual focus once up front so continuous AF never fights setFocusDistance()
                setAutoFocus(false)
                for ((i, diopter) in steps.withIndex()) {
                    setFocusDistance(diopter)
                    kotlinx.coroutines.delay(120L)
                    val prevSavedId = imageSavedEvent.replayCache.lastOrNull()
                    val savedIdDeferred = async {
                        kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                            imageSavedEvent.firstOrNull { !it.isNullOrBlank() && it != prevSavedId }
                        }
                    }
                    kotlinx.coroutines.delay(20L)
                    submitPhotoCapture()
                    val savedId = savedIdDeferred.await()
                    if (!savedId.isNullOrBlank()) {
                        try {
                            val src = GalleryManager.getOriginalImageFile(app, savedId)
                            if (src != null && src.isFile && src.length() > 0L) {
                                val ext = src.extension.ifBlank { "jpg" }
                                val tempFile = java.io.File(sessionDir, "ff_${i}_${System.currentTimeMillis()}.$ext")
                                val copied = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    runCatching {
                                        src.copyTo(tempFile, overwrite = true)
                                        tempFile.isFile && tempFile.length() > 0L
                                    }.getOrDefault(false)
                                }
                                if (copied) {
                                    captured.add(
                                        com.hinnka.mycamera.camera.FocusFusionFrame(
                                            index = i,
                                            focusDiopter = diopter,
                                            distanceLabel = com.hinnka.mycamera.camera.FocusFusionEngine.formatDiopterDistance(diopter),
                                            file = tempFile,
                                            included = true,
                                            isAnchor = false,
                                        )
                                    )
                                }
                            }
                        } finally {
                            // Always delete intermediate bracket photos so ONLY the final merged photo is kept!
                            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable + kotlinx.coroutines.Dispatchers.IO) {
                                runCatching { GalleryManager.deletePhoto(app, savedId) }
                            }
                        }
                    }
                    _focusFusionState.value = _focusFusionState.value.copy(
                        capturedCount = i + 1,
                        frames = captured.toList(),
                    )
                    // Wait briefly for camera capture state to clear before stepping focus again
                    kotlinx.coroutines.withTimeoutOrNull(2_000L) {
                        state.firstOrNull { !it.isCapturing }
                    }
                }
                if (captured.size >= 2) {
                    val midIdx = captured.size / 2
                    val scored = if (config.autoSkipBlurryFrames) {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            captured.map { it to com.hinnka.mycamera.camera.FocusFusionEngine.scoreFrameSharpness(it.file) }
                        }
                    } else {
                        captured.map { it to 1f }
                    }
                    val maxScore = scored.maxOfOrNull { it.second } ?: 1f
                    val minKeepScore = maxScore * 0.35f
                    val prepared = scored.mapIndexed { idx, (fr, sc) ->
                        val keep = !config.autoSkipBlurryFrames || sc >= minKeepScore || idx == midIdx
                        fr.copy(included = keep, isAnchor = idx == midIdx)
                    }
                    val autoSkipped = prepared.count { !it.included }
                    if (autoSkipped > 0) {
                        android.widget.Toast.makeText(
                            app,
                            "Auto-skipped $autoSkipped soft/shaken frame(s)",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    }
                    _focusFusionState.value = _focusFusionState.value.copy(
                        phase = com.hinnka.mycamera.camera.FocusFusionPhase.REVIEW,
                        frames = prepared,
                    )
                } else {
                    _focusFusionState.value = com.hinnka.mycamera.camera.FocusFusionState(
                        phase = com.hinnka.mycamera.camera.FocusFusionPhase.IDLE,
                        config = config,
                    )
                    android.widget.Toast.makeText(app, "Focus Fusion needs at least 2 frames", android.widget.Toast.LENGTH_SHORT).show()
                }
            } catch (_: kotlinx.coroutines.CancellationException) {
                _focusFusionState.value = com.hinnka.mycamera.camera.FocusFusionState(
                    phase = com.hinnka.mycamera.camera.FocusFusionPhase.IDLE,
                    config = config,
                )
            } finally {
                suppressAutoSaveForStack = false
                setAutoFocus(wasAutoFocus)
            }
        }
    }

    fun stopFocusFusion() {
        focusFusionJob?.cancel()
        setAutoFocus(true)
        _focusFusionState.value = _focusFusionState.value.copy(
            phase = com.hinnka.mycamera.camera.FocusFusionPhase.IDLE,
        )
    }

    fun toggleFocusFusionFrame(frameIndex: Int) {
        _focusFusionState.value = _focusFusionState.value.copy(
            frames = _focusFusionState.value.frames.map {
                if (it.index == frameIndex) it.copy(included = !it.included) else it
            },
        )
    }

    fun setFocusFusionAnchor(frameIndex: Int) {
        _focusFusionState.value = _focusFusionState.value.copy(
            frames = _focusFusionState.value.frames.map {
                if (it.index == frameIndex) it.copy(isAnchor = !it.isAnchor, included = true)
                else it.copy(isAnchor = false)
            },
        )
    }

    fun selectAllFocusFusionFrames() {
        _focusFusionState.value = _focusFusionState.value.copy(
            frames = _focusFusionState.value.frames.map { it.copy(included = true) },
        )
    }

    fun blendFocusFusion() {
        val cur = _focusFusionState.value
        if (cur.phase == com.hinnka.mycamera.camera.FocusFusionPhase.MERGING) return
        val app = getApplication<Application>()
        _focusFusionState.value = cur.copy(phase = com.hinnka.mycamera.camera.FocusFusionPhase.MERGING)
        focusFusionJob = viewModelScope.launch {
            val result = com.hinnka.mycamera.camera.FocusFusionEngine.blendAndSave(
                context = app,
                frames = cur.frames,
                config = cur.config,
            )
            if (result.uri != null) {
                // Register the single final merged Focus Fusion photo inside the app's own Gallery too!
                val importedId = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        GalleryManager.importPhoto(
                            context = app,
                            uri = result.uri,
                            lutId = null,
                        )
                    }.getOrNull()
                }
                if (!importedId.isNullOrBlank()) {
                    _imageSavedEvent.emit(importedId)
                }
                val sec = String.format(java.util.Locale.US, "%.1fs", result.elapsedMs / 1000f)
                val pairSuffix = if (result.heroUri != null) " + Hero Pair" else ""
                android.widget.Toast.makeText(
                    app,
                    "Focus Fusion saved (${result.mergedCount} frames, $sec$pairSuffix) → Gallery & DCIM",
                    android.widget.Toast.LENGTH_LONG,
                ).show()
                _focusFusionState.value = com.hinnka.mycamera.camera.FocusFusionState(
                    phase = com.hinnka.mycamera.camera.FocusFusionPhase.IDLE,
                    config = cur.config,
                    lastSavedUri = result.uri,
                    lastElapsedMs = result.elapsedMs,
                )
                clearFocusFusionTempDir(app)
            } else {
                android.widget.Toast.makeText(
                    app,
                    result.error ?: "Focus Fusion blend failed",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
                _focusFusionState.value = cur.copy(
                    phase = com.hinnka.mycamera.camera.FocusFusionPhase.REVIEW,
                    errorMessage = result.error,
                )
            }
        }
    }

    fun discardFocusFusion() {
        focusFusionJob?.cancel()
        focusFusionArmed.value = false
        clearFocusFusionTempDir(getApplication())
        _focusFusionState.value = com.hinnka.mycamera.camera.FocusFusionState(
            phase = com.hinnka.mycamera.camera.FocusFusionPhase.IDLE,
            config = _focusFusionState.value.config,
        )
    }

    fun saveFocusFusionSinglePlane(frame: com.hinnka.mycamera.camera.FocusFusionFrame) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val saved = com.hinnka.mycamera.camera.FocusFusionEngine.saveSinglePlane(app, frame)
            android.widget.Toast.makeText(
                app,
                if (saved != null) "Saved ${frame.distanceLabel} plane → DCIM/Scam_FocusFusion"
                else "Could not save single plane",
                android.widget.Toast.LENGTH_SHORT,
            ).show()
        }
    }

    private var directorPlanJob: kotlinx.coroutines.Job? = null

    fun runDirectorPlan() {
        directorPlanJob?.cancel()
        val app = getApplication<Application>()
        val plan = com.hinnka.mycamera.camera.CreativeModesStore.state.value.directorPlan
        if (plan.isEmpty()) return
        directorPlanJob = viewModelScope.launch {
            com.hinnka.mycamera.camera.CreativeModesStore.update {
                it.copy(directorRunning = true, directorStepIndex = 0)
            }
            try {
                for ((idx, step) in plan.withIndex()) {
                    com.hinnka.mycamera.camera.CreativeModesStore.update { it.copy(directorStepIndex = idx) }
                    setZoomRatio(step.zoomRatio)
                    android.widget.Toast.makeText(
                        app,
                        "Director ${idx + 1}/${plan.size}: ${step.label} (${step.zoomRatio}×)",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                    kotlinx.coroutines.delay(step.durationSec * 1_000L)
                }
            } finally {
                com.hinnka.mycamera.camera.CreativeModesStore.update { it.copy(directorRunning = false) }
            }
        }
    }

    fun runCloneBestShotBurst() {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val savedEntries = mutableListOf<Pair<String, java.io.File>>()
            android.widget.Toast.makeText(app, "Capturing 3-frame Best Shot burst…", android.widget.Toast.LENGTH_SHORT).show()
            for (i in 0 until 3) {
                val savedDeferred = async {
                    kotlinx.coroutines.withTimeoutOrNull(4_500L) {
                        imageSavedEvent.firstOrNull { !it.isNullOrBlank() }
                    }
                }
                kotlinx.coroutines.delay(40L)
                submitPhotoCapture()
                val id = savedDeferred.await()
                if (!id.isNullOrBlank()) {
                    val f = GalleryManager.getPhotoFile(app, id)
                    if (f.isFile) savedEntries.add(id to f)
                }
                kotlinx.coroutines.withTimeoutOrNull(2_000L) {
                    state.firstOrNull { !it.isCapturing }
                }
            }
            if (savedEntries.isNotEmpty()) {
                val bestIdx = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    savedEntries.withIndex().maxByOrNull {
                        com.hinnka.mycamera.camera.FocusFusionEngine.scoreFrameSharpness(it.value.second)
                    }?.index ?: 0
                }
                // Keep only the sharpest winner — delete weaker duplicates so Gallery stays clean!
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    savedEntries.forEachIndexed { idx, (photoId, _) ->
                        if (idx != bestIdx) {
                            runCatching { GalleryManager.deletePhoto(app, photoId) }
                        }
                    }
                }
                android.widget.Toast.makeText(
                    app,
                    "Best Shot kept sharpest frame (#${bestIdx + 1} of ${savedEntries.size}) — duplicates cleaned",
                    android.widget.Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    /** #1 Zero-Blowout Street Auto-ETTR: drops EV slightly when live histogram highlights approach clipping. */
    fun applyZeroBlowoutEttr(): Int {
        val bins = _liveHistogramBins.value
        val evSteps = if (bins != null && bins.size >= 8) {
            val topBins = (bins.size / 12).coerceAtLeast(2)
            var topSum = 0f
            var total = 0f
            for (i in bins.indices) {
                val v = bins[i].coerceAtLeast(0f)
                total += v
                if (i >= bins.size - topBins) topSum += v
            }
            val clipFrac = if (total > 0f) topSum / total else 0f
            when {
                clipFrac > 0.08f -> -4 // -1.3 EV
                clipFrac > 0.04f -> -3 // -1.0 EV
                clipFrac > 0.015f -> -2 // -0.7 EV
                else -> -1 // -0.3 EV
            }
        } else {
            -2
        }
        val evRange = state.value.getExposureCompensationRange()
        val target = evSteps.coerceIn(evRange.lower, evRange.upper)
        setExposureCompensation(target)
        return target
    }

    /** #3 Long-Exposure Silk Water (6-frame aligned handheld ND average stack; temp-cached, clean Gallery). */
    fun runSilkWaterNdStack() {
        val app = getApplication<Application>()
        if (_focusFusionState.value.isBusy) return
        focusFusionJob = viewModelScope.launch {
            val sessionDir = focusFusionTempDir(app)
            runCatching { sessionDir.listFiles()?.forEach { it.delete() } }
            val frames = mutableListOf<com.hinnka.mycamera.camera.FocusFusionFrame>()
            _focusFusionState.value = com.hinnka.mycamera.camera.FocusFusionState(
                phase = com.hinnka.mycamera.camera.FocusFusionPhase.CAPTURING,
                config = _focusFusionState.value.config,
                capturedCount = 0,
                totalCount = 6,
                frames = emptyList(),
            )
            try {
                for (i in 0 until 6) {
                    val d = async {
                        kotlinx.coroutines.withTimeoutOrNull(4_500L) {
                            imageSavedEvent.firstOrNull { !it.isNullOrBlank() }
                        }
                    }
                    kotlinx.coroutines.delay(40L)
                    submitPhotoCapture()
                    val id = d.await()
                    if (!id.isNullOrBlank()) {
                        val src = GalleryManager.getPhotoFile(app, id)
                        if (src.isFile && src.length() > 0L) {
                            val tmp = java.io.File(sessionDir, "sw_${i}_${System.currentTimeMillis()}.jpg")
                            val copied = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                runCatching { src.copyTo(tmp, overwrite = true); tmp.isFile && tmp.length() > 0L }.getOrDefault(false)
                            }
                            if (copied) {
                                frames.add(
                                    com.hinnka.mycamera.camera.FocusFusionFrame(
                                        index = i, focusDiopter = 0f, distanceLabel = "ND ${i + 1}/6", file = tmp,
                                    )
                                )
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    runCatching { GalleryManager.deletePhoto(app, id) }
                                }
                            }
                        }
                    }
                    _focusFusionState.value = _focusFusionState.value.copy(capturedCount = i + 1, frames = frames.toList())
                    kotlinx.coroutines.withTimeoutOrNull(2_000L) { state.firstOrNull { !it.isCapturing } }
                }
                val uri = com.hinnka.mycamera.camera.FocusFusionEngine.averageStackAndSave(app, frames.map { it.file })
                android.widget.Toast.makeText(
                    app,
                    if (uri != null) "Silk Water ND saved (${frames.size} frames) → DCIM/Scam_FocusFusion"
                    else "Silk Water ND needs at least 2 frames",
                    android.widget.Toast.LENGTH_LONG,
                ).show()
            } finally {
                clearFocusFusionTempDir(app)
                _focusFusionState.value = com.hinnka.mycamera.camera.FocusFusionState(
                    phase = com.hinnka.mycamera.camera.FocusFusionPhase.IDLE,
                    config = _focusFusionState.value.config,
                )
            }
        }
    }

    /** #4 Reflect-Cut Window / Aquarium (3-frame micro-shift glare suppression stack; temp-cached, clean Gallery). */
    fun runReflectCutGlassStack() {
        val app = getApplication<Application>()
        if (_focusFusionState.value.isBusy) return
        focusFusionJob = viewModelScope.launch {
            val sessionDir = focusFusionTempDir(app)
            runCatching { sessionDir.listFiles()?.forEach { it.delete() } }
            val frames = mutableListOf<com.hinnka.mycamera.camera.FocusFusionFrame>()
            _focusFusionState.value = com.hinnka.mycamera.camera.FocusFusionState(
                phase = com.hinnka.mycamera.camera.FocusFusionPhase.CAPTURING,
                config = _focusFusionState.value.config,
                capturedCount = 0,
                totalCount = 3,
                frames = emptyList(),
            )
            try {
                for (i in 0 until 3) {
                    val d = async {
                        kotlinx.coroutines.withTimeoutOrNull(4_500L) {
                            imageSavedEvent.firstOrNull { !it.isNullOrBlank() }
                        }
                    }
                    kotlinx.coroutines.delay(40L)
                    submitPhotoCapture()
                    val id = d.await()
                    if (!id.isNullOrBlank()) {
                        val src = GalleryManager.getPhotoFile(app, id)
                        if (src.isFile && src.length() > 0L) {
                            val tmp = java.io.File(sessionDir, "rc_${i}_${System.currentTimeMillis()}.jpg")
                            val copied = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                runCatching { src.copyTo(tmp, overwrite = true); tmp.isFile && tmp.length() > 0L }.getOrDefault(false)
                            }
                            if (copied) {
                                frames.add(
                                    com.hinnka.mycamera.camera.FocusFusionFrame(
                                        index = i, focusDiopter = 0f, distanceLabel = "CPL ${i + 1}/3", file = tmp,
                                    )
                                )
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    runCatching { GalleryManager.deletePhoto(app, id) }
                                }
                            }
                        }
                    }
                    _focusFusionState.value = _focusFusionState.value.copy(capturedCount = i + 1, frames = frames.toList())
                    kotlinx.coroutines.withTimeoutOrNull(2_000L) { state.firstOrNull { !it.isCapturing } }
                }
                val uri = com.hinnka.mycamera.camera.FocusFusionEngine.glareSuppressStackAndSave(app, frames.map { it.file })
                android.widget.Toast.makeText(
                    app,
                    if (uri != null) "Reflect-Cut saved (${frames.size} frames) → DCIM/Scam_FocusFusion"
                    else "Reflect-Cut needs at least 2 frames",
                    android.widget.Toast.LENGTH_LONG,
                ).show()
            } finally {
                clearFocusFusionTempDir(app)
                _focusFusionState.value = com.hinnka.mycamera.camera.FocusFusionState(
                    phase = com.hinnka.mycamera.camera.FocusFusionPhase.IDLE,
                    config = _focusFusionState.value.config,
                )
            }
        }
    }

    private var shotContinuityLocked = false

    /** #5 Cinema Shot Continuity Lock: freezes AE/AWB/180° shutter & keeps active engine across clips. */
    fun toggleShotContinuityLock(): Boolean {
        shotContinuityLocked = !shotContinuityLocked
        if (shotContinuityLocked) {
            setCaptureMode(CaptureMode.VIDEO)
            updateCinemaMonitoring { it.copy(shutter180Lock = true) }
            setKeepManualEngineOnModeSwitch(true)
            state.value.actualAwbTemperature?.let { setAwbTemperature(it) }
        } else {
            updateCinemaMonitoring { it.copy(shutter180Lock = false) }
        }
        return shotContinuityLocked
    }

    /** #6 Concert / Stage Rescue: -1.3 EV spotlight guard + Wind/Bass Cut + -12 dB R-ch safety pad. */
    fun applyConcertStageRescue() {
        val evRange = state.value.getExposureCompensationRange()
        setExposureCompensation((-4).coerceIn(evRange.lower, evRange.upper))
        setAwbTemperature(4300)
        audioConsoleController.setSafetyLimiter(true)
        audioConsoleController.setIsolationMode(com.hinnka.mycamera.video.MicIsolationMode.WIND_CUT)
        com.hinnka.mycamera.video.VideoRecorder.audioSafetyPadEnabled = true
    }

    fun startIntervalCapture(intervalSec: Int, totalSlots: Int) {
        intervalCaptureJob?.cancel()
        com.hinnka.mycamera.camera.ProLabStore.resetHolyGrail()
        intervalCaptureJob = viewModelScope.launch {
            _intervalCaptureState.value = com.hinnka.mycamera.camera.IntervalCaptureState(
                isRunning = true,
                plannedSlots = totalSlots,
            )
            for (slot in 1..totalSlots) {
                if (com.hinnka.mycamera.camera.ProLabStore.state.value.holyGrail.enabled) {
                    val meteredEv = state.value.exposureCompensation / 3f
                    val smoothedEv = com.hinnka.mycamera.camera.ProLabStore.nextHolyGrailEv(meteredEv)
                    setExposureCompensation((smoothedEv * 3f).roundToInt())
                }
                capture()
                _intervalCaptureState.value = _intervalCaptureState.value.copy(
                    completedSlots = slot,
                    acceptedCaptures = slot,
                )
                if (slot < totalSlots) {
                    kotlinx.coroutines.delay(intervalSec * 1000L)
                }
            }
            _intervalCaptureState.value = _intervalCaptureState.value.copy(isRunning = false)
        }
    }

    fun stopIntervalCapture() {
        intervalCaptureJob?.cancel()
        _intervalCaptureState.value = _intervalCaptureState.value.copy(isRunning = false)
    }

    private val _portraitTextureParams = MutableStateFlow(com.hinnka.mycamera.lut.NaturalPortraitTextureParams.OFF)
    val portraitTextureParams = _portraitTextureParams.asStateFlow()

    fun setPortraitTextureParams(params: com.hinnka.mycamera.lut.NaturalPortraitTextureParams) {
        _portraitTextureParams.value = params
        syncCreativeShadersToRenderers()
    }

    fun toggleNaturalPortraitTexture() {
        _portraitTextureParams.value = if (_portraitTextureParams.value.isActive) {
            com.hinnka.mycamera.lut.NaturalPortraitTextureParams.OFF
        } else {
            com.hinnka.mycamera.lut.NaturalPortraitTextureParams.NATURAL_PRO
        }
        syncCreativeShadersToRenderers()
    }

    private val _activeSoulProfileId = MutableStateFlow<String?>(null)
    val activeSoulProfileId = _activeSoulProfileId.asStateFlow()

    /**
     * Applies a complete physical camera & scene mode profile (color balance, wavelet micro-contrast,
     * framing, grain/halation, optics, portrait texture, bokeh, Zero-DCE, Neural AWB, lens correction,
     * macro, and focus peaking). When [preserveManualEngine] is true, the user's selected rendering
     * engine is kept untouched while all mode-specific settings still apply automatically.
     */
    fun applySoulProfile(
        profile: com.hinnka.mycamera.camera.CameraSoulProfile,
        preserveManualEngine: Boolean = false,
    ) {
        _activeSoulProfileId.value = profile.id
        if (!preserveManualEngine) {
            setRawColorEngine(profile.engine)
        }
        profile.aspectRatio?.let { setAspectRatio(it) }
        _colorBalanceParams.value = profile.colorBalance
        _waveletParams.value = profile.wavelet
        _filmEmulationParams.value = profile.film
        _opticalFilterParams.value = profile.optical
        _portraitTextureParams.value = profile.portraitTexture
        _vintageBokehProfile.value = profile.bokehProfile
        _zeroDceNightEnabled.value = profile.enableZeroDce
        _neuralWbEnabled.value = profile.enableNeuralWb
        val curLens = _lensOpticalConfig.value
        _lensOpticalConfig.value = if (profile.enableLensCorrection &&
            curLens.distK1 == 0f && curLens.tcaRed == 1f && curLens.tcaBlue == 1f && curLens.vignetteK1 == 0f
        ) {
            curLens.copy(
                enabled = true,
                tcaRed = 1.0015f,
                tcaBlue = 0.9985f,
                vignetteK1 = 0.14f,
            )
        } else {
            curLens.copy(enabled = profile.enableLensCorrection)
        }
        setMacroModeEnabled(profile.enableMacro)
        if (_focusPeakingEnabled.value != profile.enableFocusPeaking) {
            _focusPeakingEnabled.value = profile.enableFocusPeaking
            glSurfaceView?.setFocusPeaking(profile.enableFocusPeaking, androidx.compose.ui.graphics.Color(0xFFFF4D36))
        }
        syncCreativeShadersToRenderers()
        syncLiveDepthLoop()
    }

    /** Resets all scene-mode creative tweaks back to clean neutral without changing the active engine. */
    fun resetSoulProfile() {
        _activeSoulProfileId.value = null
        _colorBalanceParams.value = com.hinnka.mycamera.lut.ColorBalanceRgbParams()
        _waveletParams.value = com.hinnka.mycamera.lut.WaveletContrastParams()
        _filmEmulationParams.value = com.hinnka.mycamera.lut.FilmEmulationParams()
        _opticalFilterParams.value = com.hinnka.mycamera.lut.OpticalFilterParams()
        _portraitTextureParams.value = com.hinnka.mycamera.lut.NaturalPortraitTextureParams.OFF
        _vintageBokehProfile.value = com.hinnka.mycamera.lut.OpticalBokehProfile.OFF
        _zeroDceNightEnabled.value = false
        _neuralWbEnabled.value = false
        _lensOpticalConfig.value = _lensOpticalConfig.value.copy(enabled = false)
        setMacroModeEnabled(false)
        if (_focusPeakingEnabled.value) {
            _focusPeakingEnabled.value = false
            glSurfaceView?.setFocusPeaking(false, androidx.compose.ui.graphics.Color(0xFFFF4D36))
        }
        syncCreativeShadersToRenderers()
        syncLiveDepthLoop()
    }

    // --- Automated Camera Benchmark & Self-Test ---
    val benchmarkState = com.hinnka.mycamera.benchmark.CameraBenchmarkRunner.state
    private var benchmarkJob: kotlinx.coroutines.Job? = null

    fun startCameraBenchmark() {
        if (benchmarkJob?.isActive == true) return
        val app = getApplication<android.app.Application>()
        val host = object : com.hinnka.mycamera.benchmark.CameraBenchmarkHost {
            override fun getCaptureMode(): CaptureMode = state.value.captureMode
            override fun setCaptureMode(mode: CaptureMode) = this@CameraViewModel.setCaptureMode(mode)
            override fun getCurrentCameraId(): String = state.value.currentCameraId
            override fun getAspectRatio(): AspectRatio = state.value.aspectRatio
            override fun setAspectRatio(ratio: AspectRatio) = this@CameraViewModel.setAspectRatio(ratio)
            override fun getZoomRatio(): Float = state.value.zoomRatio
            override fun setZoomRatio(ratio: Float) = this@CameraViewModel.setZoomRatio(ratio)
            override fun switchCamera() = this@CameraViewModel.switchCamera()
            override fun getCurrentRawEngine(): RawRenderingEngine = userPreferences.value.rawRenderingEngine
            override fun setRawColorEngine(engine: RawRenderingEngine) = this@CameraViewModel.setRawColorEngine(engine)
            override fun isUseRawCapture(): Boolean = state.value.useRaw || userPreferences.value.useRaw
            override fun setShootingMode(mode: CaptureMode, useRaw: Boolean?) =
                this@CameraViewModel.setShootingMode(mode, useRaw)
            override fun isAutoSuperResEnabled(): Boolean = userPreferencesRepository.current.autoSuperResCaptureEnabled
            override fun setAutoSuperResEnabled(enabled: Boolean) {
                userPreferencesRepository.updateAsync {
                    autoSuperResCaptureEnabled = enabled
                }
            }
            override fun getActiveSoulProfileId(): String? = _activeSoulProfileId.value
            override fun applySoulProfile(profile: com.hinnka.mycamera.camera.CameraSoulProfile) =
                this@CameraViewModel.applySoulProfile(profile)
            override fun resetSoulProfile() = this@CameraViewModel.resetSoulProfile()
            override fun snapshotCreativeFlags() = com.hinnka.mycamera.benchmark.CreativeFlagsSnapshot(
                zeroDce = _zeroDceNightEnabled.value,
                neuralWb = _neuralWbEnabled.value,
                lensCorrection = _lensOpticalConfig.value.enabled,
                liveDepthBokeh = _liveDepthBokehEnabled.value,
                autoScene = _autoSceneEnabled.value,
                focusPeaking = _focusPeakingEnabled.value,
                virtualLightingEnabled = _virtualLightingConfig.value.enabled,
            )
            override fun restoreCreativeFlags(snapshot: com.hinnka.mycamera.benchmark.CreativeFlagsSnapshot) {
                _zeroDceNightEnabled.value = snapshot.zeroDce
                _neuralWbEnabled.value = snapshot.neuralWb
                _lensOpticalConfig.value = _lensOpticalConfig.value.copy(enabled = snapshot.lensCorrection)
                _liveDepthBokehEnabled.value = snapshot.liveDepthBokeh
                setAutoSceneEnabled(snapshot.autoScene)
                setFocusPeakingEnabled(snapshot.focusPeaking, androidx.compose.ui.graphics.Color(0xFFFF4D36))
                _virtualLightingConfig.value = _virtualLightingConfig.value.copy(enabled = snapshot.virtualLightingEnabled)
                syncCreativeShadersToRenderers()
                syncLiveDepthLoop()
            }
            override fun toggleZeroDceNight() = this@CameraViewModel.toggleZeroDceNight()
            override fun toggleNeuralWb() = this@CameraViewModel.toggleNeuralWb()
            override fun toggleLensOpticalCorrection() = this@CameraViewModel.toggleLensOpticalCorrection()
            override fun toggleLiveDepthBokeh() = this@CameraViewModel.toggleLiveDepthBokeh()
            override fun setAutoSceneEnabled(enabled: Boolean) = this@CameraViewModel.setAutoSceneEnabled(enabled)
            override fun setFocusPeakingEnabled(enabled: Boolean) =
                this@CameraViewModel.setFocusPeakingEnabled(enabled, androidx.compose.ui.graphics.Color(0xFFFF4D36))
            override fun selectVirtualLightingPreset(preset: com.hinnka.mycamera.camera.VirtualLightingPreset) =
                this@CameraViewModel.selectVirtualLightingPreset(preset)
            override fun disableVirtualLighting() {
                _virtualLightingConfig.value = _virtualLightingConfig.value.copy(enabled = false)
                syncCreativeShadersToRenderers()
            }
            override fun cycleExtraToolsAndRestore(): String {
                val origBokeh = _vintageBokehProfile.value
                val origFrame = _smartExifFrameStyle.value
                val origUpright = _autoHorizonUprightEnabled.value
                val origCine = _cinemaFramingGuide.value
                val origPriority = _proExposurePriority.value
                val origAeb = aebCaptureController.state.value.mode
                val origMacro = _macroModeState.value.enabled
                val origScope = _proScopeMode.value
                val origBlinkies = userPreferencesRepository.current.clippingBlinkiesEnabled
                val origZoomRamp = zoomRampController.state.value.enabled
                val origRackFocus = rackFocusController.state.value.enabled

                cycleVintageBokehProfile()
                cycleSmartExifFrameStyle()
                toggleAutoHorizonUpright()
                cycleCinemaFramingGuide()
                cycleProExposurePriority()
                aebCaptureController.cycleMode()
                setMacroModeEnabled(!origMacro)
                toggleClippingBlinkies()
                cycleProScopeMode()
                zoomRampController.setEnabled(!origZoomRamp)
                rackFocusController.setEnabled(!origRackFocus)

                // Restore every single toggled tool back to original state
                _vintageBokehProfile.value = origBokeh
                _smartExifFrameStyle.value = origFrame
                _autoHorizonUprightEnabled.value = origUpright
                _cinemaFramingGuide.value = origCine
                _proExposurePriority.value = origPriority
                aebCaptureController.setMode(origAeb)
                setMacroModeEnabled(origMacro)
                setProScopeMode(origScope)
                if (userPreferencesRepository.current.clippingBlinkiesEnabled != origBlinkies) {
                    toggleClippingBlinkies()
                }
                zoomRampController.setEnabled(origZoomRamp)
                rackFocusController.setEnabled(origRackFocus)
                syncCreativeShadersToRenderers()
                return "Cycled & restored: VintageBokeh, EXIF Frame, AutoUpright, CineGuide, ExposurePriority, AEB, Macro, Blinkies, VideoScopes, ZoomRamp, RackFocus"
            }
            override fun triggerCapture() = this@CameraViewModel.capture()
            override fun isVideoRecording(): Boolean = state.value.videoRecordingState.isRecording
            override fun isVideoProcessing(): Boolean = state.value.videoRecordingState.isProcessing
            override fun hasPreviewSurface(): Boolean = glSurfaceView != null
            override suspend fun awaitNextSavedPhoto(timeoutMs: Long): String? =
                kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
                    imageSavedEvent.firstOrNull { !it.isNullOrBlank() }
                }
        }
        benchmarkJob = viewModelScope.launch {
            com.hinnka.mycamera.benchmark.CameraBenchmarkRunner.run(app, host)
        }
    }

    fun cancelCameraBenchmark() {
        benchmarkJob?.cancel()
        benchmarkJob = null
    }

    fun exportLastBenchmarkReport(): String? =
        com.hinnka.mycamera.benchmark.CameraBenchmarkRunner.exportLastReport(getApplication())

    fun dismissBenchmarkBanner() {
        com.hinnka.mycamera.benchmark.CameraBenchmarkRunner.dismissBanner()
    }

    // --- Pro Lab (20-Tool Suite) ---
    val compositionCoach = com.hinnka.mycamera.camera.CompositionCoach()
    val gyroflowLogger = com.hinnka.mycamera.video.GyroflowCsvLogger()
    val remoteShutterServer = com.hinnka.mycamera.camera.RemoteShutterServer(
        onTriggerShutter = {
            viewModelScope.launch {
                if (state.value.captureMode == CaptureMode.VIDEO) {
                    setCaptureMode(CaptureMode.PHOTO)
                    kotlinx.coroutines.delay(300L)
                }
                capture()
            }
        },
        onToggleVideo = {
            viewModelScope.launch {
                if (state.value.captureMode != CaptureMode.VIDEO) {
                    setCaptureMode(CaptureMode.VIDEO)
                    kotlinx.coroutines.delay(400L)
                }
                capture()
            }
        },
        statusProvider = {
            val engineName = runCatching { userPreferences.value.rawRenderingEngine.name }.getOrDefault("Standard")
            "Mode=${state.value.captureMode.name} | Engine=$engineName | Rec=${state.value.videoRecordingState.isRecording}"
        },
    )

    @Volatile
    private var lastSavedPhotoId: String? = null

    init {
        viewModelScope.launch {
            imageSavedEvent.collect { id ->
                if (!id.isNullOrBlank()) {
                    lastSavedPhotoId = id
                    com.hinnka.mycamera.camera.Lab23Store.recordPhotoId(id)
                    com.hinnka.mycamera.camera.ProLabStore.attachLastFocusPointToPhoto(id)
                    if (com.hinnka.mycamera.camera.Lab23Store.state.value.orbitActive) {
                        com.hinnka.mycamera.camera.Lab23Store.update {
                            it.copy(orbitFramesCaptured = it.orbitFramesCaptured + 1)
                        }
                    }
                    if (remoteShutterServer.state.value.running) {
                        viewModelScope.launch(Dispatchers.IO) {
                            runCatching {
                                val f = resolvePhotoFile(id)
                                val bmp = android.graphics.BitmapFactory.decodeFile(
                                    f.absolutePath,
                                    android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 },
                                ) ?: return@runCatching
                                val baos = java.io.ByteArrayOutputStream()
                                bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, baos)
                                bmp.recycle()
                                remoteShutterServer.updatePreviewFrame(baos.toByteArray())
                            }
                        }
                    }
                }
            }
        }
    }

    fun triggerAddMeStep() {
        val cur = com.hinnka.mycamera.camera.AiDirectorStore.state.value.addMe
        val view = glSurfaceView ?: return
        val app = getApplication<android.app.Application>()
        val edge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedCapturePreviewEdge(app, multiFrame = false)
        viewModelScope.launch {
            val d = CompletableDeferred<android.graphics.Bitmap?>()
            view.capturePreviewFrame(edge) { bmp -> d.complete(bmp) }
            val shot = withTimeoutOrNull(700L) { d.await() } ?: return@launch
            if (shot.isRecycled) return@launch

            if (cur.phase == com.hinnka.mycamera.camera.AddMePhase.IDLE || cur.ghostBitmap == null || cur.ghostBitmap.isRecycled) {
                com.hinnka.mycamera.camera.AiDirectorStore.update {
                    it.copy(
                        addMe = it.addMe.copy(
                            phase = com.hinnka.mycamera.camera.AddMePhase.ALIGN_SECOND_SHOT,
                            ghostBitmap = shot,
                        ),
                    )
                }
                PLog.i(TAG, "Add Me step 1 captured (${shot.width}x${shot.height}) — align ghost & capture step 2")
            } else {
                val base = cur.ghostBitmap
                com.hinnka.mycamera.camera.AiDirectorStore.update {
                    it.copy(addMe = it.addMe.copy(phase = com.hinnka.mycamera.camera.AddMePhase.MERGING))
                }
                val savedUri = withContext(Dispatchers.Default) {
                    com.hinnka.mycamera.utils.AddMeCompositor.mergeAndSave(app, base, shot)
                }
                if (!shot.isRecycled) shot.recycle()
                com.hinnka.mycamera.camera.AiDirectorStore.clearAddMe()
                com.hinnka.mycamera.camera.AiDirectorStore.update {
                    it.copy(addMe = it.addMe.copy(lastMergedUri = savedUri))
                }
                PLog.i(TAG, "Add Me merged & saved: $savedUri")
            }
        }
    }

    fun applySmartAutoFrame() {
        val sub = subjectAwareLightingEngine.state.value
        val advice = com.hinnka.mycamera.camera.AiDirectorStore.evaluateFraming(sub.bounds, sub.centroidX, sub.centroidY)
        com.hinnka.mycamera.camera.AiDirectorStore.update { it.copy(advice = advice) }
        setZoomRatio(advice.suggestedZoom)
        PLog.i(TAG, "Smart Auto-Frame zoomed to ${advice.suggestedFocalMm}mm (${advice.suggestedZoom}x)")
    }

    private var astroDarkFrameBitmap: android.graphics.Bitmap? = null
    var wbRescuePreset: com.hinnka.mycamera.utils.WbRescuePreset = com.hinnka.mycamera.utils.WbRescuePreset.AUTO_NEUTRAL
    var timeOfDayMood: com.hinnka.mycamera.utils.TimeOfDayMood = com.hinnka.mycamera.utils.TimeOfDayMood.GOLDEN_HOUR

    fun runProColorLabAction(actionId: String, onDone: (String) -> Unit = {}) {
        val view = glSurfaceView ?: run { onDone("Camera preview not ready"); return }
        val app = getApplication<android.app.Application>()
        val edge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedCapturePreviewEdge(app, multiFrame = false)
        viewModelScope.launch {
            val d = CompletableDeferred<android.graphics.Bitmap?>()
            view.capturePreviewFrame(edge) { bmp -> d.complete(bmp) }
            val shot = withTimeoutOrNull(800L) { d.await() } ?: run {
                onDone("Could not capture preview frame")
                return@launch
            }
            if (shot.isRecycled) return@launch
            if (actionId == "astro_dark_capture") {
                astroDarkFrameBitmap?.let { if (!it.isRecycled) it.recycle() }
                astroDarkFrameBitmap = shot
                onDone("Dark frame stored — cover lens & shoot astro next")
                return@launch
            }
            val msg = withContext(Dispatchers.Default) {
                try {
                    val sub = subjectAwareLightingEngine.state.value
                    when (actionId) {
                        "adaptive_lut" -> {
                            val uri = com.hinnka.mycamera.utils.ProColorLabProcessors.applyAdaptiveSceneLut(app, shot)
                            if (uri != null) "Saved Adaptive 3D LUT → DCIM/Scam" else "Failed"
                        }
                        "wb_rescue" -> {
                            val uri = com.hinnka.mycamera.utils.ProColorLabProcessors.applyWhiteBalanceRescue(app, shot, wbRescuePreset)
                            if (uri != null) "Saved WB Rescue (${wbRescuePreset.label}) → DCIM/Scam" else "Failed"
                        }
                        "exposure_rescue" -> {
                            val uri = com.hinnka.mycamera.utils.ProColorLabProcessors.applyMultiScaleExposureRescue(app, shot)
                            if (uri != null) "Saved Exposure Rescue → DCIM/Scam" else "Failed"
                        }
                        "deeplpf" -> {
                            val uri = com.hinnka.mycamera.utils.ProColorLabProcessors.applyDeepLpfLocalFilters(app, shot, sub.centroidX, sub.centroidY)
                            if (uri != null) "Saved DeepLPF Local Filters → DCIM/Scam" else "Failed"
                        }
                        "relight_mood" -> {
                            val uri = com.hinnka.mycamera.utils.ProColorLabProcessors.applyTimeOfDayRelight(app, shot, timeOfDayMood)
                            if (uri != null) "Saved ${timeOfDayMood.label} → DCIM/Scam" else "Failed"
                        }
                        "deblur_night" -> {
                            val uri = com.hinnka.mycamera.utils.ProColorLabProcessors.applyLowLightMotionDeblur(app, shot)
                            if (uri != null) "Saved Deblur Night → DCIM/Scam" else "Failed"
                        }
                        "astro_subtract" -> {
                            val dark = astroDarkFrameBitmap
                            if (dark == null || dark.isRecycled) {
                                "Capture Dark Frame first"
                            } else {
                                val uri = com.hinnka.mycamera.utils.ProColorLabProcessors.applyAstroDarkFrameSubtract(app, shot, dark)
                                if (uri != null) "Saved Dark-Subtracted Astro → DCIM/Scam" else "Failed"
                            }
                        }
                        "ev_meter" -> com.hinnka.mycamera.utils.ProColorLabProcessors.computeSceneReferredEv(shot)
                        "graduated_nd" -> {
                            val ndBmp = com.hinnka.mycamera.utils.ComputationalExtras.applyGraduatedNd(
                                source = shot,
                                horizonFrac = com.hinnka.mycamera.utils.ComputationalExtrasStore.state.value.graduatedNdHorizon,
                                stops = com.hinnka.mycamera.utils.ComputationalExtrasStore.state.value.graduatedNdStops,
                            )
                            if (ndBmp != null) {
                                val tmp = java.io.File(app.cacheDir, "scam_gradnd_tmp.jpg")
                                try {
                                    val wrote = tmp.outputStream().use { ndBmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, it) }
                                    val uri = if (wrote) {
                                        com.hinnka.mycamera.utils.PublicExportHelper.saveJpegFileToGallery(
                                            app, tmp, "scam_gradnd_${System.currentTimeMillis()}.jpg",
                                        )
                                    } else null
                                    if (uri != null) "Saved Graduated ND → DCIM/Scam" else "Failed to save Graduated ND"
                                } finally {
                                    if (tmp.exists()) tmp.delete()
                                    if (!ndBmp.isRecycled) ndBmp.recycle()
                                }
                            } else "Graduated ND failed"
                        }
                        "pre_release", "quick_shutter", "best_take" -> {
                            withContext(Dispatchers.Main) {
                                com.hinnka.mycamera.camera.ActiveProLabModeStore.clear()
                                capture()
                            }
                            when (actionId) {
                                "pre_release" -> "Pre-Release capture triggered"
                                "quick_shutter" -> "Quick Shutter capture triggered"
                                else -> "Best Take burst triggered"
                            }
                        }
                        "ml_nafnet_denoise",
                        "ml_nafnet_deblur",
                        "ml_gfpgan_face",
                        "ml_zero_dce",
                        "ml_dewarpnet" -> {
                            val (modelId, label, prefix) = when (actionId) {
                                "ml_nafnet_denoise" -> Triple(com.hinnka.mycamera.ml.SpecializedImageRestoreRunner.ID_NAFNET_DENOISE, "NAFNet SIDD", "scam_nafnet_denoise")
                                "ml_nafnet_deblur" -> Triple(com.hinnka.mycamera.ml.SpecializedImageRestoreRunner.ID_NAFNET_DEBLUR, "NAFNet GoPro", "scam_nafnet_deblur")
                                "ml_gfpgan_face" -> Triple(com.hinnka.mycamera.ml.SpecializedImageRestoreRunner.ID_GFPGAN_FACE, "GFPGAN v1.4", "scam_gfpgan")
                                "ml_zero_dce" -> Triple(com.hinnka.mycamera.ml.SpecializedImageRestoreRunner.ID_ZERO_DCE, "Zero-DCE 512", "scam_zerodce")
                                else -> Triple(com.hinnka.mycamera.ml.SpecializedImageRestoreRunner.ID_DEWARPNET, "DewarpNet", "scam_dewarp")
                            }
                            if (!com.hinnka.mycamera.ml.SpecializedImageRestoreRunner.isModelAvailable(app, modelId)) {
                                "Download $label in Settings → Direct AI Model Downloads first"
                            } else {
                                val outBmp = com.hinnka.mycamera.ml.SpecializedImageRestoreRunner.processImage(app, modelId, shot)
                                if (outBmp != null) {
                                    val tmp = java.io.File(app.cacheDir, "${prefix}_tmp.jpg")
                                    try {
                                        val wrote = tmp.outputStream().use { os ->
                                            outBmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, os)
                                        }
                                        val uri = if (wrote) {
                                            com.hinnka.mycamera.utils.PublicExportHelper.saveJpegFileToGallery(
                                                context = app,
                                                file = tmp,
                                                displayName = "${prefix}_${System.currentTimeMillis()}.jpg",
                                            )
                                        } else null
                                        if (uri != null) "Saved $label → DCIM/Scam" else "Failed to save $label"
                                    } finally {
                                        if (tmp.exists()) tmp.delete()
                                        if (!outBmp.isRecycled) outBmp.recycle()
                                    }
                                } else {
                                    "$label returned no output"
                                }
                            }
                        }
                        "ml_migan_erase" -> {
                            val id = com.hinnka.mycamera.ml.SpecializedImageRestoreRunner.ID_MIGAN_INPAINT
                            if (!com.hinnka.mycamera.ml.SpecializedImageRestoreRunner.isModelAvailable(app, id)) {
                                "Download MI-GAN 512 in Settings → Direct AI Model Downloads first"
                            } else {
                                val seg = com.hinnka.mycamera.ml.MediaPipeTasksRunner.segmentAtPoint(app, shot, 0.5f, 0.5f)
                                val mw = seg?.width ?: shot.width.coerceAtMost(512)
                                val mh = seg?.height ?: shot.height.coerceAtMost(512)
                                val maskBmp = android.graphics.Bitmap.createBitmap(mw, mh, android.graphics.Bitmap.Config.ARGB_8888)
                                try {
                                    if (seg != null) {
                                        val mp = IntArray(mw * mh) { i ->
                                            if (seg.mask[i] > 0.5f) android.graphics.Color.WHITE else android.graphics.Color.BLACK
                                        }
                                        maskBmp.setPixels(mp, 0, mw, 0, 0, mw, mh)
                                    } else {
                                        val c = android.graphics.Canvas(maskBmp)
                                        c.drawColor(android.graphics.Color.BLACK)
                                        val p = android.graphics.Paint().apply { color = android.graphics.Color.WHITE }
                                        c.drawOval(mw * 0.34f, mh * 0.34f, mw * 0.66f, mh * 0.66f, p)
                                    }
                                    val outBmp = com.hinnka.mycamera.ml.SpecializedImageRestoreRunner.inpaint(app, shot, maskBmp)
                                    if (outBmp != null) {
                                        val tmp = java.io.File(app.cacheDir, "scam_migan_tmp.jpg")
                                        try {
                                            val wrote = tmp.outputStream().use { os ->
                                                outBmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, os)
                                            }
                                            val uri = if (wrote) {
                                                com.hinnka.mycamera.utils.PublicExportHelper.saveJpegFileToGallery(
                                                    context = app,
                                                    file = tmp,
                                                    displayName = "scam_migan_erase_${System.currentTimeMillis()}.jpg",
                                                )
                                            } else null
                                            if (uri != null) "Saved Object Eraser → DCIM/Scam" else "Failed to save erased image"
                                        } finally {
                                            if (tmp.exists()) tmp.delete()
                                            if (!outBmp.isRecycled) outBmp.recycle()
                                        }
                                    } else {
                                        "MI-GAN returned no output"
                                    }
                                } finally {
                                    if (!maskBmp.isRecycled) maskBmp.recycle()
                                }
                            }
                        }
                        "ml_magictouch_mask" -> {
                            val id = com.hinnka.mycamera.ml.MediaPipeTasksRunner.ID_MAGIC_TOUCH
                            if (!com.hinnka.mycamera.ml.MediaPipeTasksRunner.isModelAvailable(app, id)) {
                                "Download MediaPipe MagicTouch in Settings → Direct AI Model Downloads first"
                            } else {
                                val seg = com.hinnka.mycamera.ml.MediaPipeTasksRunner.segmentAtPoint(app, shot, 0.5f, 0.5f)
                                if (seg != null) {
                                    subjectAwareLightingEngine.updateFromExternalMask(seg.mask, seg.width, seg.height)
                                    "MagicTouch mask applied (${(seg.foregroundCoverage * 100).toInt()}% object)"
                                } else {
                                    "No object found at center"
                                }
                            }
                        }
                        "ml_hand_landmarks" -> {
                            val id = com.hinnka.mycamera.ml.MediaPipeTasksRunner.ID_HAND_LANDMARKER
                            if (!com.hinnka.mycamera.ml.MediaPipeTasksRunner.isModelAvailable(app, id)) {
                                "Download MediaPipe Hand Landmarker in Settings → Direct AI Model Downloads first"
                            } else {
                                val isFront = cameraController.getLensFacing() == android.hardware.camera2.CameraCharacteristics.LENS_FACING_FRONT
                                val hands = com.hinnka.mycamera.ml.MediaPipeTasksRunner.detectHands(app, shot, isFront)
                                if (hands.isEmpty()) "No hands detected"
                                else "Detected ${hands.size} hand(s) (${hands.sumOf { it.size / 2 }} landmarks)"
                            }
                        }
                        "ml_pose_landmarks" -> {
                            val id = com.hinnka.mycamera.ml.MediaPipeTasksRunner.ID_POSE_LANDMARKER
                            if (!com.hinnka.mycamera.ml.MediaPipeTasksRunner.isModelAvailable(app, id)) {
                                "Download MediaPipe Pose Landmarker in Settings → Direct AI Model Downloads first"
                            } else {
                                val isFront = cameraController.getLensFacing() == android.hardware.camera2.CameraCharacteristics.LENS_FACING_FRONT
                                val poses = com.hinnka.mycamera.ml.MediaPipeTasksRunner.detectPose(app, shot, isFront)
                                if (poses.isEmpty()) "No person/pose detected"
                                else "Detected ${poses.size} body pose (${poses.first().size / 2} landmarks)"
                            }
                        }
                        "ml_gesture_shutter" -> {
                            val id = com.hinnka.mycamera.ml.MediaPipeTasksRunner.ID_GESTURE_RECOGNIZER
                            if (!com.hinnka.mycamera.ml.MediaPipeTasksRunner.isModelAvailable(app, id)) {
                                "Download MediaPipe Gesture Recognizer in Settings → Direct AI Model Downloads first"
                            } else {
                                val g = com.hinnka.mycamera.ml.MediaPipeTasksRunner.recognizeGesture(app, shot)
                                if (g == null) {
                                    "No hand gesture recognized (try Palm / Peace / Thumbs Up)"
                                } else {
                                    val triggers = setOf("Open_Palm", "Victory", "Thumb_Up")
                                    if (g.name in triggers && g.score >= 0.45f) {
                                        com.hinnka.mycamera.camera.ActiveProLabModeStore.clear()
                                        withContext(Dispatchers.Main) { capture() }
                                        "Gesture ${g.name} (${(g.score * 100).toInt()}%) → Shutter!"
                                    } else {
                                        "Gesture: ${g.name} (${(g.score * 100).toInt()}%)"
                                    }
                                }
                            }
                        }
                        else -> "Unknown action"
                    }
                } finally {
                    if (!shot.isRecycled) shot.recycle()
                }
            }
            onDone(msg)
        }
    }

    var anamorphicTint: com.hinnka.mycamera.utils.AnamorphicTint = com.hinnka.mycamera.utils.AnamorphicTint.BLUE
    var grainTier: com.hinnka.mycamera.utils.GrainTier = com.hinnka.mycamera.utils.GrainTier.FINE
    var zeissBokehStyle: com.hinnka.mycamera.utils.ZeissBokehStyle = com.hinnka.mycamera.utils.ZeissBokehStyle.PLANAR

    fun runFlagshipFxAction(actionId: String, onDone: (String) -> Unit = {}) {
        val view = glSurfaceView ?: run { onDone("Camera preview not ready"); return }
        val app = getApplication<android.app.Application>()
        val isBurst = actionId == "auto_best_take" || actionId == "lightning_snap"
        val edge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedCapturePreviewEdge(app, multiFrame = isBurst)
        viewModelScope.launch {
            if (isBurst) {
                val frameCount = if (actionId == "auto_best_take") 4 else 5
                val gapMs = if (actionId == "auto_best_take") 120L else 65L
                val prefix = if (actionId == "auto_best_take") "scam_best_take" else "scam_lightning_snap"
                val frames = mutableListOf<android.graphics.Bitmap>()
                try {
                    repeat(frameCount) { idx ->
                        val d = CompletableDeferred<android.graphics.Bitmap?>()
                        view.capturePreviewFrame(edge) { bmp -> d.complete(bmp) }
                        val shot = withTimeoutOrNull(700L) { d.await() }
                        if (shot != null && !shot.isRecycled) frames.add(shot)
                        if (idx < frameCount - 1) kotlinx.coroutines.delay(gapMs)
                    }
                    val msg = withContext(Dispatchers.Default) {
                        if (frames.isEmpty()) {
                            "No burst frames captured"
                        } else {
                            val (uri, bestIdx) = com.hinnka.mycamera.utils.FlagshipFxProcessors.pickAndSaveSharpestFrame(app, frames, prefix)
                            if (uri != null) {
                                val label = if (actionId == "auto_best_take") "Auto Best Take" else "Lightning Snap"
                                "Saved $label (frame ${bestIdx + 1}/${frames.size}) → DCIM/Scam"
                            } else "Failed to save burst frame"
                        }
                    }
                    onDone(msg)
                } finally {
                    for (f in frames) {
                        if (!f.isRecycled) f.recycle()
                    }
                }
                return@launch
            }
            if (actionId == "super_stage") {
                setRawColorEngine(com.hinnka.mycamera.raw.RawRenderingEngine.SamsungIvory)
                setExposureCompensation(-3)
                kotlinx.coroutines.delay(140L)
            }
            val d = CompletableDeferred<android.graphics.Bitmap?>()
            view.capturePreviewFrame(edge) { bmp -> d.complete(bmp) }
            val shot = withTimeoutOrNull(800L) { d.await() } ?: run {
                onDone("Could not capture preview frame")
                return@launch
            }
            if (shot.isRecycled) return@launch
            val msg = withContext(Dispatchers.Default) {
                try {
                    val sub = subjectAwareLightingEngine.state.value
                    when (actionId) {
                        "halation_bloom" -> {
                            val uri = com.hinnka.mycamera.utils.FlagshipFxProcessors.applyOpticalHalationAndBloom(app, shot)
                            if (uri != null) "Saved Halation & Bloom → DCIM/Scam" else "Failed"
                        }
                        "anamorphic_streaks" -> {
                            val uri = com.hinnka.mycamera.utils.FlagshipFxProcessors.applyAnamorphicStreaks(app, shot, anamorphicTint)
                            if (uri != null) "Saved Anamorphic (${anamorphicTint.label}) → DCIM/Scam" else "Failed"
                        }
                        "organic_grain" -> {
                            val uri = com.hinnka.mycamera.utils.FlagshipFxProcessors.applyOrganicFilmGrain(app, shot, grainTier, colorGrain = true)
                            if (uri != null) "Saved Film Grain (${grainTier.label}) → DCIM/Scam" else "Failed"
                        }
                        "zeiss_bokeh" -> {
                            val uri = com.hinnka.mycamera.utils.FlagshipFxProcessors.applyZeissMultifocalBokeh(app, shot, zeissBokehStyle, sub.centroidX, sub.centroidY)
                            if (uri != null) "Saved ZEISS ${zeissBokehStyle.label} → DCIM/Scam" else "Failed"
                        }
                        "super_stage" -> {
                            val uri = com.hinnka.mycamera.utils.FlagshipFxProcessors.applyStageAntiFringePolish(app, shot)
                            if (uri != null) "Super Stage (-1.0 EV) saved → DCIM/Scam" else "Failed"
                        }
                        "telescope_boost" -> {
                            val uri = com.hinnka.mycamera.utils.FlagshipFxProcessors.applyTelescopeDetailBoost(app, shot)
                            if (uri != null) "Saved AI Telescope Boost → DCIM/Scam" else "Failed"
                        }
                        else -> "Unknown Cinema FX action"
                    }
                } finally {
                    if (!shot.isRecycled) shot.recycle()
                }
            }
            onDone(msg)
        }
    }

    private var cinemaPullJob: kotlinx.coroutines.Job? = null
    private var cinemaSensorRegistered = false
    private val cinemaTiltListener = object : android.hardware.SensorEventListener {
        private var lastRoll = 0f
        override fun onSensorChanged(event: android.hardware.SensorEvent) {
            val ax = event.values[0]
            val ay = event.values[1]
            val roll = Math.toDegrees(kotlin.math.atan2(ax.toDouble(), ay.toDouble())).toFloat()
            val stability = com.hinnka.mycamera.video.CinemaProKit.computeStabilityScore(lastRoll, roll)
            lastRoll = roll
            com.hinnka.mycamera.video.CinemaProKit.update {
                it.copy(rollDegrees = roll, stabilityScore = stability)
            }
        }
        override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) = Unit
    }

    fun syncCinemaHorizonSensor(enabled: Boolean) {
        val app = getApplication<android.app.Application>()
        val sm = app.getSystemService(android.content.Context.SENSOR_SERVICE) as? android.hardware.SensorManager ?: return
        if (enabled && !cinemaSensorRegistered) {
            val sensor = sm.getDefaultSensor(android.hardware.Sensor.TYPE_GRAVITY)
                ?: sm.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)
            if (sensor != null) {
                sm.registerListener(cinemaTiltListener, sensor, android.hardware.SensorManager.SENSOR_DELAY_UI)
                cinemaSensorRegistered = true
            }
        } else if (!enabled && cinemaSensorRegistered) {
            sm.unregisterListener(cinemaTiltListener)
            cinemaSensorRegistered = false
        }
    }

    fun runCinemaProAction(actionId: String, onDone: (String) -> Unit = {}) {
        val app = getApplication<android.app.Application>()
        when (actionId) {
            "shutter_angle_next" -> {
                val next = com.hinnka.mycamera.video.CinemaProKit.state.value.shutterAngle.next()
                com.hinnka.mycamera.video.CinemaProKit.update { it.copy(shutterAngle = next) }
                if (next == com.hinnka.mycamera.video.ShutterAnglePreset.OFF) {
                    setShutterSpeedAuto(true)
                    onDone("Shutter Angle: Auto")
                } else {
                    val fps = state.value.videoConfig.fps.fps.coerceIn(15, 240)
                    val ns = com.hinnka.mycamera.video.CinemaProKit.shutterExposureNs(next, fps)
                    setShutterSpeedAuto(false)
                    setShutterSpeed(ns)
                    onDone("Shutter locked: ${next.label} (${fps}fps)")
                }
            }
            "save_focus_a" -> {
                val cur = state.value.focusDistance
                com.hinnka.mycamera.video.CinemaProKit.update { it.copy(focusPointA = cur) }
                onDone("Rack Focus Point A saved (${String.format(java.util.Locale.US, "%.2f", cur)}D)")
            }
            "save_focus_b" -> {
                val cur = state.value.focusDistance
                com.hinnka.mycamera.video.CinemaProKit.update { it.copy(focusPointB = cur) }
                onDone("Rack Focus Point B saved (${String.format(java.util.Locale.US, "%.2f", cur)}D)")
            }
            "pull_focus" -> {
                val cfg = com.hinnka.mycamera.video.CinemaProKit.state.value
                cinemaPullJob?.cancel()
                cinemaPullJob = viewModelScope.launch {
                    com.hinnka.mycamera.video.CinemaProKit.update { it.copy(isPullingFocus = true) }
                    setAutoFocus(false)
                    val steps = (cfg.rackDurationMs / 33L).toInt().coerceIn(10, 180)
                    for (i in 0..steps) {
                        val t = i.toFloat() / steps
                        val ease = if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).let { it * it * it } / 2f
                        setFocusDistance(cfg.focusPointA + (cfg.focusPointB - cfg.focusPointA) * ease)
                        kotlinx.coroutines.delay(33L)
                    }
                    com.hinnka.mycamera.video.CinemaProKit.update { it.copy(isPullingFocus = false) }
                }
                onDone("Pulling Rack Focus A → B (${cfg.rackDurationMs / 1000f}s)")
            }
            "save_zoom_a" -> {
                com.hinnka.mycamera.video.CinemaProKit.update { it.copy(zoomPointA = zoomRatioByMain) }
                onDone("Zoom Point A saved (${String.format(java.util.Locale.US, "%.1fx", zoomRatioByMain)})")
            }
            "save_zoom_b" -> {
                com.hinnka.mycamera.video.CinemaProKit.update { it.copy(zoomPointB = zoomRatioByMain) }
                onDone("Zoom Point B saved (${String.format(java.util.Locale.US, "%.1fx", zoomRatioByMain)})")
            }
            "pull_zoom", "vertigo" -> {
                val isVertigo = actionId == "vertigo"
                val cfg = com.hinnka.mycamera.video.CinemaProKit.state.value
                val startZ = if (isVertigo) maxOf(1f, zoomRatioByMain) else cfg.zoomPointA
                val endZ = if (isVertigo) (startZ * 2.4f).coerceAtMost(8f) else cfg.zoomPointB
                val dur = if (isVertigo) 3500L else cfg.zoomDurationMs
                cinemaPullJob?.cancel()
                cinemaPullJob = viewModelScope.launch {
                    com.hinnka.mycamera.video.CinemaProKit.update { it.copy(isPullingZoom = true, vertigoActive = isVertigo) }
                    val steps = (dur / 33L).toInt().coerceIn(10, 240)
                    for (i in 0..steps) {
                        val t = i.toFloat() / steps
                        val ease = if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).let { it * it * it } / 2f
                        setZoomRatio(startZ + (endZ - startZ) * ease)
                        kotlinx.coroutines.delay(33L)
                    }
                    com.hinnka.mycamera.video.CinemaProKit.update { it.copy(isPullingZoom = false, vertigoActive = false) }
                }
                onDone(if (isVertigo) "Vertigo Dolly-Zoom started!" else "Smooth Zoom A → B started")
            }
            "slate_fire" -> {
                com.hinnka.mycamera.video.CinemaProKit.playClapperBeep()
                viewModelScope.launch {
                    com.hinnka.mycamera.video.CinemaProKit.update { it.copy(slateFlashActive = true) }
                    kotlinx.coroutines.delay(260L)
                    com.hinnka.mycamera.video.CinemaProKit.update { it.copy(slateFlashActive = false) }
                }
                val s = com.hinnka.mycamera.video.CinemaProKit.state.value
                onDone("Slate S${String.format(java.util.Locale.US, "%02d", s.slateScene)} • T${String.format(java.util.Locale.US, "%02d", s.slateTake)}")
            }
            "slate_next_scene" -> {
                com.hinnka.mycamera.video.CinemaProKit.update { it.copy(slateScene = it.slateScene + 1, slateTake = 1) }
                onDone("Advanced to Scene ${com.hinnka.mycamera.video.CinemaProKit.state.value.slateScene}, Take 1")
            }
            "log_good" -> onDone("Logged: ${com.hinnka.mycamera.video.CinemaProKit.logTakeCsv(app, "GOOD ★")}")
            "log_ng" -> onDone("Logged: ${com.hinnka.mycamera.video.CinemaProKit.logTakeCsv(app, "NG ×")}")
            "toggle_horizon" -> {
                val next = !com.hinnka.mycamera.video.CinemaProKit.state.value.horizonGuideEnabled
                com.hinnka.mycamera.video.CinemaProKit.update { it.copy(horizonGuideEnabled = next) }
                syncCinemaHorizonSensor(next || com.hinnka.mycamera.video.CinemaProKit.state.value.actionModeEnabled)
                onDone(if (next) "Horizon Level Guide ON" else "Horizon Level Guide OFF")
            }
            "toggle_action_mode" -> {
                val next = !com.hinnka.mycamera.video.CinemaProKit.state.value.actionModeEnabled
                com.hinnka.mycamera.video.CinemaProKit.update { it.copy(actionModeEnabled = next) }
                syncCinemaHorizonSensor(next || com.hinnka.mycamera.video.CinemaProKit.state.value.horizonGuideEnabled)
                setVideoStabilizationMode(
                    if (next) com.hinnka.mycamera.video.VideoStabilizationMode.ENHANCED
                    else com.hinnka.mycamera.video.VideoStabilizationMode.OIS
                )
                onDone(if (next) "Action Mode (EIS+) ON" else "Action Mode OFF")
            }
            "cycle_audio_mix" -> {
                val next = com.hinnka.mycamera.video.CinemaProKit.state.value.audioMixProfile.next()
                com.hinnka.mycamera.video.CinemaProKit.update { it.copy(audioMixProfile = next) }
                val filterMode = when (next) {
                    com.hinnka.mycamera.video.AudioMixProfile.STANDARD ->
                        com.hinnka.mycamera.camera.VoiceWindFilterMode.OFF
                    com.hinnka.mycamera.video.AudioMixProfile.IN_FRAME,
                    com.hinnka.mycamera.video.AudioMixProfile.STUDIO ->
                        com.hinnka.mycamera.camera.VoiceWindFilterMode.VOICE_BOOST
                    com.hinnka.mycamera.video.AudioMixProfile.CINEMATIC ->
                        com.hinnka.mycamera.camera.VoiceWindFilterMode.OUTDOOR_CLEAN
                }
                com.hinnka.mycamera.camera.Lab23Store.update { it.copy(voiceWindFilter = filterMode) }
                onDone("Audio Mix: ${next.label}")
            }
            "toggle_audio_eraser" -> {
                val next = !com.hinnka.mycamera.video.CinemaProKit.state.value.audioEraserEnabled
                com.hinnka.mycamera.video.CinemaProKit.update { it.copy(audioEraserEnabled = next) }
                com.hinnka.mycamera.camera.Lab23Store.update {
                    it.copy(
                        voiceWindFilter = if (next) {
                            com.hinnka.mycamera.camera.VoiceWindFilterMode.WIND_HPF
                        } else {
                            com.hinnka.mycamera.camera.VoiceWindFilterMode.OFF
                        }
                    )
                }
                onDone(if (next) "Audio Eraser / Wind Cut ON" else "Audio Eraser OFF")
            }
            "toggle_telemetry" -> {
                val next = !com.hinnka.mycamera.video.CinemaProKit.state.value.telemetryBarEnabled
                com.hinnka.mycamera.video.CinemaProKit.update { it.copy(telemetryBarEnabled = next) }
                if (next) com.hinnka.mycamera.video.CinemaProKit.refreshDeviceTelemetry(app)
                onDone(if (next) "Live Telemetry & Thermal Guard ON" else "Telemetry Bar OFF")
            }
            "grab_still" -> {
                val view = glSurfaceView ?: run { onDone("Camera preview not ready"); return }
                val edge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedCapturePreviewEdge(app, multiFrame = false)
                viewModelScope.launch {
                    val d = CompletableDeferred<android.graphics.Bitmap?>()
                    view.capturePreviewFrame(edge) { bmp -> d.complete(bmp) }
                    val shot = withTimeoutOrNull(700L) { d.await() } ?: run {
                        onDone("Could not grab still frame")
                        return@launch
                    }
                    val uri = withContext(Dispatchers.Default) {
                        try {
                            com.hinnka.mycamera.video.CinemaProKit.saveStillFrame(app, shot)
                        } finally {
                            if (!shot.isRecycled) shot.recycle()
                        }
                    }
                    onDone(if (uri != null) "Still frame saved → DCIM/Scam" else "Failed")
                }
            }
        }
    }

    fun runSmartLabAction(actionId: String, onDone: (String) -> Unit = {}) {
        val app = getApplication<android.app.Application>()
        when (actionId) {
            "nd_calc" -> {
                val next = com.hinnka.mycamera.utils.SmartLabStore.state.value.ndStop.next()
                com.hinnka.mycamera.utils.SmartLabStore.update { it.copy(ndStop = next) }
                onDone(com.hinnka.mycamera.utils.SmartLabSuite.calculateNdShutter(1.0 / 60.0, next))
                return
            }
            "check_power_guard" -> {
                val msg = com.hinnka.mycamera.utils.SmartLabSuite.refreshPowerGuard(app)
                onDone("Power Guard: $msg")
                return
            }
        }
        val view = glSurfaceView ?: run { onDone("Camera preview not ready"); return }
        val baseEdge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedCapturePreviewEdge(app, multiFrame = false)
        val edge = com.hinnka.mycamera.utils.SmartLabSuite.safePreviewEdge(baseEdge)
        viewModelScope.launch {
            val d = CompletableDeferred<android.graphics.Bitmap?>()
            view.capturePreviewFrame(edge) { bmp -> d.complete(bmp) }
            val shot = withTimeoutOrNull(800L) { d.await() } ?: run {
                onDone("Could not capture preview frame")
                return@launch
            }
            if (shot.isRecycled) return@launch
            val msg = withContext(Dispatchers.Default) {
                try {
                    when (actionId) {
                        "scan_lens" -> com.hinnka.mycamera.utils.SmartLabSuite.analyzeLensClarity(shot).second
                        "clip_auto_ev" -> {
                            val res = com.hinnka.mycamera.utils.SmartLabSuite.analyzeExposureClipping(shot)
                            val delta = com.hinnka.mycamera.utils.SmartLabStore.state.value.suggestedEvDelta
                            if (delta != 0) {
                                withContext(Dispatchers.Main) {
                                    setExposureCompensation((state.value.exposureCompensation + delta).coerceIn(-6, 6))
                                }
                            }
                            res
                        }
                        "quality_score" -> com.hinnka.mycamera.utils.SmartLabSuite.scoreShotQuality(shot)
                        "skyglow_cut" -> {
                            val uri = com.hinnka.mycamera.utils.SmartLabSuite.applySkyGlowCut(app, shot)
                            if (uri != null) "Saved Sky-Glow Cut → DCIM/Scam" else "Failed"
                        }
                        else -> "Unknown Smart Lab action"
                    }
                } finally {
                    if (!shot.isRecycled) shot.recycle()
                }
            }
            onDone(msg)
        }
    }

    var creativeFilmEmulation: com.hinnka.mycamera.utils.CreativeFilmEmulation = com.hinnka.mycamera.utils.CreativeFilmEmulation.TEAL_ORANGE

    fun runBatch2Action(actionId: String, onDone: (String) -> Unit = {}) {
        val app = getApplication<android.app.Application>()
        when (actionId) {
            "export_recipe" -> {
                val eng = runCatching { userPreferences.value.rawRenderingEngine.name }.getOrDefault("Standard")
                onDone(com.hinnka.mycamera.utils.Batch2LabProcessors.exportRecipeToClipboard(app, eng))
                return
            }
            "import_recipe" -> {
                val (msg, engName) = com.hinnka.mycamera.utils.Batch2LabProcessors.importRecipeFromClipboard(app)
                if (engName != null) {
                    runCatching { com.hinnka.mycamera.raw.RawRenderingEngine.valueOf(engName) }
                        .getOrNull()?.let { setRawColorEngine(it) }
                }
                onDone(msg)
                return
            }
            "coach_tip" -> {
                onDone(
                    com.hinnka.mycamera.utils.Batch2LabProcessors.buildOfflineCoachTip(
                        modeName = state.value.captureMode.name,
                        zoomRatio = zoomRatioByMain,
                        evSteps = state.value.exposureCompensation,
                    )
                )
                return
            }
            "scan_gallery" -> {
                viewModelScope.launch {
                    val msg = withContext(Dispatchers.IO) {
                        com.hinnka.mycamera.utils.Batch2LabProcessors.scanGalleryDuplicatesAndBlurry(app)
                    }
                    onDone(msg)
                }
                return
            }
        }
        val view = glSurfaceView ?: run { onDone("Camera preview not ready"); return }
        val isStack = actionId == "star_trails"
        val baseEdge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedCapturePreviewEdge(app, multiFrame = isStack)
        val edge = com.hinnka.mycamera.utils.SmartLabSuite.safePreviewEdge(baseEdge)
        viewModelScope.launch {
            if (isStack) {
                val frames = mutableListOf<android.graphics.Bitmap>()
                try {
                    repeat(6) { idx ->
                        val d = CompletableDeferred<android.graphics.Bitmap?>()
                        view.capturePreviewFrame(edge) { bmp -> d.complete(bmp) }
                        val shot = withTimeoutOrNull(750L) { d.await() }
                        if (shot != null && !shot.isRecycled) frames.add(shot)
                        if (idx < 5) kotlinx.coroutines.delay(220L)
                    }
                    val msg = withContext(Dispatchers.Default) {
                        val uri = com.hinnka.mycamera.utils.Batch2LabProcessors.buildStarTrailStack(app, frames)
                        if (uri != null) "Saved Star-Trail Stack (${frames.size} frames) → DCIM/Scam" else "Failed"
                    }
                    onDone(msg)
                } finally {
                    for (f in frames) {
                        if (!f.isRecycled) f.recycle()
                    }
                }
                return@launch
            }
            val d = CompletableDeferred<android.graphics.Bitmap?>()
            view.capturePreviewFrame(edge) { bmp -> d.complete(bmp) }
            val shot = withTimeoutOrNull(800L) { d.await() } ?: run {
                onDone("Could not capture preview frame")
                return@launch
            }
            if (shot.isRecycled) return@launch
            val msg = withContext(Dispatchers.Default) {
                try {
                    when (actionId) {
                        "apply_emu" -> {
                            val uri = com.hinnka.mycamera.utils.Batch2LabProcessors.applyFilmEmulation(app, shot, creativeFilmEmulation)
                            if (uri != null) "Saved ${creativeFilmEmulation.label} → DCIM/Scam" else "Failed"
                        }
                        "shadow_noise" -> com.hinnka.mycamera.utils.Batch2LabProcessors.estimateShadowNoise(shot)
                        "comp_balance" -> com.hinnka.mycamera.utils.Batch2LabProcessors.analyzeCompositionBalance(shot)
                        "portrait_polish" -> {
                            val uri = com.hinnka.mycamera.utils.Batch2LabProcessors.applyPortraitPolish(app, shot)
                            if (uri != null) "Saved Portrait Polish → DCIM/Scam" else "Failed"
                        }
                        "food_boost" -> {
                            val uri = com.hinnka.mycamera.utils.Batch2LabProcessors.applyFoodBoost(app, shot)
                            if (uri != null) "Saved Food Boost → DCIM/Scam" else "Failed"
                        }
                        else -> "Unknown Studio 2 action"
                    }
                } finally {
                    if (!shot.isRecycled) shot.recycle()
                }
            }
            onDone(msg)
        }
    }

    fun runBatch3Action(actionId: String, onDone: (String) -> Unit = {}) {
        val app = getApplication<android.app.Application>()
        when (actionId) {
            "hyperfocal_calc" -> {
                val eqMm = (24f * zoomRatioByMain).coerceIn(12f, 200f)
                onDone(com.hinnka.mycamera.utils.Batch3LabProcessors.calculateHyperfocalAndBracket(eqMm, 1.8f))
                return
            }
            "cam_diagnostics" -> {
                val eng = runCatching { userPreferences.value.rawRenderingEngine.name }.getOrDefault("Standard")
                val rawOk = state.value.getCurrentCameraInfo()?.supportsRaw == true
                onDone(
                    com.hinnka.mycamera.utils.Batch3LabProcessors.buildCameraDiagnostics(
                        modeName = state.value.captureMode.name,
                        engineName = eng,
                        zoomRatio = zoomRatioByMain,
                        isRawSupported = rawOk,
                        evSteps = state.value.exposureCompensation,
                    )
                )
                return
            }
        }
        val view = glSurfaceView ?: run { onDone("Camera preview not ready"); return }
        val isStack = actionId == "silky_water" || actionId == "traffic_trails"
        val baseEdge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedCapturePreviewEdge(app, multiFrame = isStack)
        val edge = com.hinnka.mycamera.utils.SmartLabSuite.safePreviewEdge(baseEdge)
        viewModelScope.launch {
            if (isStack) {
                val count = if (actionId == "silky_water") 6 else 8
                val gapMs = if (actionId == "silky_water") 180L else 220L
                val frames = mutableListOf<android.graphics.Bitmap>()
                try {
                    repeat(count) { idx ->
                        val d = CompletableDeferred<android.graphics.Bitmap?>()
                        view.capturePreviewFrame(edge) { bmp -> d.complete(bmp) }
                        val shot = withTimeoutOrNull(750L) { d.await() }
                        if (shot != null && !shot.isRecycled) frames.add(shot)
                        if (idx < count - 1) kotlinx.coroutines.delay(gapMs)
                    }
                    val msg = withContext(Dispatchers.Default) {
                        val uri = if (actionId == "silky_water") {
                            com.hinnka.mycamera.utils.Batch3LabProcessors.buildSilkyWaterBlend(app, frames)
                        } else {
                            com.hinnka.mycamera.utils.Batch3LabProcessors.buildTrafficLightTrails(app, frames)
                        }
                        val label = if (actionId == "silky_water") "Silky Water" else "Traffic Light-Trails"
                        if (uri != null) "Saved $label (${frames.size} frames) → DCIM/Scam" else "Failed"
                    }
                    onDone(msg)
                } finally {
                    for (f in frames) {
                        if (!f.isRecycled) f.recycle()
                    }
                }
                return@launch
            }
            val d = CompletableDeferred<android.graphics.Bitmap?>()
            view.capturePreviewFrame(edge) { bmp -> d.complete(bmp) }
            val shot = withTimeoutOrNull(800L) { d.await() } ?: run {
                onDone("Could not capture preview frame")
                return@launch
            }
            if (shot.isRecycled) return@launch
            val msg = withContext(Dispatchers.Default) {
                try {
                    when (actionId) {
                        "dehaze" -> {
                            val uri = com.hinnka.mycamera.utils.Batch3LabProcessors.applyDehaze(app, shot)
                            if (uri != null) "Saved Dehaze → DCIM/Scam" else "Failed"
                        }
                        "landscape_sep" -> {
                            val uri = com.hinnka.mycamera.utils.Batch3LabProcessors.applyLandscapeSeparation(app, shot)
                            if (uri != null) "Saved Landscape Separation → DCIM/Scam" else "Failed"
                        }
                        "product_polish" -> {
                            val uri = com.hinnka.mycamera.utils.Batch3LabProcessors.applyProductStudioPolish(app, shot)
                            if (uri != null) "Saved Product Studio → DCIM/Scam" else "Failed"
                        }
                        else -> "Unknown Studio 3 action"
                    }
                } finally {
                    if (!shot.isRecycled) shot.recycle()
                }
            }
            onDone(msg)
        }
    }

    var snapFocusPreset: com.hinnka.mycamera.utils.SnapFocusPreset = com.hinnka.mycamera.utils.SnapFocusPreset.M2_5

    fun runStreetOpticsAction(actionId: String, onDone: (String) -> Unit = {}) {
        if (actionId == "snap_focus") {
            setAutoFocus(false)
            setFocusDistance(snapFocusPreset.diopters)
            onDone("Snap Focus locked at ${snapFocusPreset.label}")
            return
        }
        val view = glSurfaceView ?: run { onDone("Camera preview not ready"); return }
        val app = getApplication<android.app.Application>()
        val isSheet = actionId == "contact_sheet"
        val rawEdge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedCapturePreviewEdge(app, multiFrame = isSheet)
        val edge = if (isSheet) minOf(rawEdge, 480) else rawEdge
        viewModelScope.launch {
            if (isSheet) {
                val frames = mutableListOf<android.graphics.Bitmap>()
                try {
                    repeat(9) { idx ->
                        val d = CompletableDeferred<android.graphics.Bitmap?>()
                        view.capturePreviewFrame(edge) { bmp -> d.complete(bmp) }
                        val shot = withTimeoutOrNull(650L) { d.await() }
                        if (shot != null && !shot.isRecycled) frames.add(shot)
                        if (idx < 8) kotlinx.coroutines.delay(140L)
                    }
                    val msg = withContext(Dispatchers.Default) {
                        val uri = com.hinnka.mycamera.utils.StreetOpticsProcessors.buildContactSheet(app, frames)
                        if (uri != null) "Saved 3x3 Contact Sheet (${frames.size} frames) → DCIM/Scam" else "Failed"
                    }
                    onDone(msg)
                } finally {
                    for (f in frames) {
                        if (!f.isRecycled) f.recycle()
                    }
                }
                return@launch
            }
            val d = CompletableDeferred<android.graphics.Bitmap?>()
            view.capturePreviewFrame(edge) { bmp -> d.complete(bmp) }
            val shot = withTimeoutOrNull(800L) { d.await() } ?: run {
                onDone("Could not capture preview frame")
                return@launch
            }
            if (shot.isRecycled) return@launch
            val msg = withContext(Dispatchers.Default) {
                try {
                    val sub = subjectAwareLightingEngine.state.value
                    when (actionId) {
                        "hdf_mist" -> {
                            val uri = com.hinnka.mycamera.utils.StreetOpticsProcessors.applyHighlightDiffusionFilter(app, shot)
                            if (uri != null) "Saved HDF Black Mist → DCIM/Scam" else "Failed"
                        }
                        "xpan_65x24" -> {
                            val uri = com.hinnka.mycamera.utils.StreetOpticsProcessors.applyXpanCropAndFrame(app, shot, withGateBorder = true)
                            if (uri != null) "Saved XPan 65:24 → DCIM/Scam" else "Failed"
                        }
                        "action_pan" -> {
                            val uri = com.hinnka.mycamera.utils.StreetOpticsProcessors.applyActionPan(app, shot, sub.centroidX, sub.centroidY)
                            if (uri != null) "Saved Action Pan → DCIM/Scam" else "Failed"
                        }
                        "deglare" -> {
                            val uri = com.hinnka.mycamera.utils.StreetOpticsProcessors.applyReflectionReducer(app, shot)
                            if (uri != null) "Saved Reflection-Reduced → DCIM/Scam" else "Failed"
                        }
                        "apo_clean" -> {
                            val uri = com.hinnka.mycamera.utils.StreetOpticsProcessors.applyApoFringeCleaner(app, shot)
                            if (uri != null) "Saved APO Clean → DCIM/Scam" else "Failed"
                        }
                        "hypermicro" -> {
                            val uri = com.hinnka.mycamera.utils.StreetOpticsProcessors.applyHypermicroTexturePolish(app, shot)
                            if (uri != null) "Saved Hypermicro Macro → DCIM/Scam" else "Failed"
                        }
                        else -> "Unknown Street/Optics action"
                    }
                } finally {
                    if (!shot.isRecycled) shot.recycle()
                }
            }
            onDone(msg)
        }
    }

    fun captureMoonZoomAiPhoto() {
        val view = glSurfaceView ?: return
        val app = getApplication<android.app.Application>()
        val edge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedCapturePreviewEdge(app, multiFrame = false)
        setRawColorEngine(com.hinnka.mycamera.raw.RawRenderingEngine.SamsungIvory)
        setAutoFocus(false)
        setFocusDistance(0f)
        setExposureCompensation(-3)
        viewModelScope.launch {
            kotlinx.coroutines.delay(180L)
            val d = CompletableDeferred<android.graphics.Bitmap?>()
            view.capturePreviewFrame(edge) { bmp -> d.complete(bmp) }
            val shot = withTimeoutOrNull(800L) { d.await() } ?: return@launch
            if (shot.isRecycled) return@launch
            val result = withContext(Dispatchers.Default) {
                try {
                    com.hinnka.mycamera.utils.MoonZoomEnhancer.enhanceAndSave(app, shot)
                } finally {
                    if (!shot.isRecycled) shot.recycle()
                }
            }
            PLog.i(TAG, "Moon Zoom AI enhanced (found=${result.moonFound}): ${result.savedUri}")
        }
    }

    fun toggleRemoteShutterServer() {
        if (remoteShutterServer.state.value.running) {
            remoteShutterServer.stop()
        } else {
            remoteShutterServer.start(getApplication())
        }
    }

    private var liveCompositeJob: kotlinx.coroutines.Job? = null
    private var proLabMonitorJob: kotlinx.coroutines.Job? = null

    init {
        proLabMonitorJob = viewModelScope.launch {
            // Wait until CameraViewModel.<init>() completes so Compose delegates (e.g. previewGlSurfaceView)
            // declared later in the class body are guaranteed initialized before first read.
            kotlinx.coroutines.delay(800L)
            var prevMotionLuma: FloatArray? = null
            var lastMotionTriggerMs = 0L
            var lastUltraHdrPref: Boolean? = null
            while (isActive) {
                try {
                    val lab = com.hinnka.mycamera.camera.ProLabStore.state.value
                    val ext = com.hinnka.mycamera.camera.Lab23Store.state.value
                    val cPro = com.hinnka.mycamera.video.CinemaProKit.state.value
                    if (state.value.videoRecordingState.isRecording) {
                        val st = state.value
                        val ns = st.shutterSpeed
                        val shutterTxt = if (ns > 0L) {
                            val inv = (1_000_000_000.0 / ns.toDouble()).toInt()
                            if (inv >= 1) "1/${inv}s" else String.format(java.util.Locale.US, "%.1fs", ns / 1_000_000_000.0)
                        } else ""
                        com.hinnka.mycamera.video.VideoRecorder.updateLiveMetadata(
                            com.hinnka.mycamera.video.VideoCaptureMetadata(
                                zoomRatio = st.zoomRatio,
                                focalLengthMm = st.getCurrentCameraInfo()?.focalLength35mmEquivalent ?: 0f,
                                iso = st.iso,
                                shutterSpeedText = shutterTxt,
                                whiteBalanceKelvin = st.actualAwbTemperature ?: st.awbTemperature,
                            )
                        )
                    }
                    if (cPro.timecodeEnabled || cPro.telemetryBarEnabled) {
                        com.hinnka.mycamera.video.CinemaProKit.update { it.copy(elapsedMs = it.elapsedMs + 500L) }
                        if (cPro.telemetryBarEnabled && (cPro.elapsedMs % 4000L == 0L)) {
                            com.hinnka.mycamera.video.CinemaProKit.refreshDeviceTelemetry(getApplication<android.app.Application>())
                        }
                    }
                    val aiDir = com.hinnka.mycamera.camera.AiDirectorStore.state.value
                    if (aiDir.directorEnabled || aiDir.trackingEnabled) {
                        val sub = subjectAwareLightingEngine.state.value
                        if (aiDir.directorEnabled) {
                            val advice = com.hinnka.mycamera.camera.AiDirectorStore.evaluateFraming(
                                bounds = sub.bounds,
                                cx = sub.centroidX,
                                cy = sub.centroidY,
                            )
                            com.hinnka.mycamera.camera.AiDirectorStore.update { it.copy(advice = advice) }
                        }
                        if (aiDir.trackingEnabled) {
                            com.hinnka.mycamera.camera.AiDirectorStore.updateTrack(sub.bounds)
                        }
                    }
                    val ultra = lab.ultraHdrJpegREnabled
                    if (lastUltraHdrPref != null && lastUltraHdrPref != ultra) {
                        userPreferencesRepository.update { applyUltraHDR = ultra }
                    }
                    lastUltraHdrPref = ultra

                    val view = glSurfaceView
                    if (view != null && (ext.motionTriggerEnabled || lab.sharpnessHeatmap.enabled)) {
                        val frameDeferred = CompletableDeferred<android.graphics.Bitmap?>()
                        view.capturePreviewFrame(128) { bmp -> frameDeferred.complete(bmp) }
                        val bmp = withTimeoutOrNull(350L) { frameDeferred.await() }
                        if (bmp != null && !bmp.isRecycled) {
                            val result = withContext(Dispatchers.Default) {
                                val w = bmp.width
                                val h = bmp.height
                                val px = IntArray(w * h)
                                bmp.getPixels(px, 0, w, 0, 0, w, h)
                                bmp.recycle()
                                val luma = FloatArray(px.size) { idx ->
                                    val c = px[idx]
                                    (0.2126f * ((c shr 16) and 0xFF) +
                                        0.7152f * ((c shr 8) and 0xFF) +
                                        0.0722f * (c and 0xFF)) / 255f
                                }

                                var fireMotion = false
                                var motionDelta = 0f
                                if (ext.motionTriggerEnabled) {
                                    val prev = prevMotionLuma
                                    if (prev != null && prev.size == luma.size) {
                                        var diffSum = 0f
                                        for (i in luma.indices) diffSum += kotlin.math.abs(luma[i] - prev[i])
                                        motionDelta = diffSum / luma.size
                                        val now = System.currentTimeMillis()
                                        if (motionDelta >= 0.14f && now - lastMotionTriggerMs > 2000L) {
                                            lastMotionTriggerMs = now
                                            fireMotion = true
                                        }
                                    }
                                    prevMotionLuma = luma
                                } else {
                                    prevMotionLuma = null
                                }

                                var sharpPair: Pair<Int, Int>? = null
                                if (lab.sharpnessHeatmap.enabled && w >= 8 && h >= 8) {
                                    var ctrSum = 0f
                                    var ctrCnt = 0
                                    var edgeSum = 0f
                                    var edgeCnt = 0
                                    val cx0 = w / 4
                                    val cx1 = (w * 3) / 4
                                    val cy0 = h / 4
                                    val cy1 = (h * 3) / 4
                                    for (y in 1 until h - 1) {
                                        val row = y * w
                                        for (x in 1 until w - 1) {
                                            val i = row + x
                                            val lap = kotlin.math.abs(
                                                4f * luma[i] - luma[i - 1] - luma[i + 1] - luma[i - w] - luma[i + w]
                                            )
                                            if (x in cx0 until cx1 && y in cy0 until cy1) {
                                                ctrSum += lap
                                                ctrCnt++
                                            } else {
                                                edgeSum += lap
                                                edgeCnt++
                                            }
                                        }
                                    }
                                    val ctrScore = ((ctrSum / ctrCnt.coerceAtLeast(1)) * 900f).roundToInt().coerceIn(0, 100)
                                    val edgeScore = ((edgeSum / edgeCnt.coerceAtLeast(1)) * 900f).roundToInt().coerceIn(0, 100)
                                    sharpPair = ctrScore to edgeScore
                                }
                                Triple(fireMotion, motionDelta, sharpPair)
                            }
                            if (result.first) {
                                PLog.i(TAG, "Motion/flash trigger fired (delta=${result.second})")
                                capture()
                            }
                            result.third?.let { (ctrScore, edgeScore) ->
                                com.hinnka.mycamera.camera.ProLabStore.update {
                                    it.copy(sharpnessHeatmap = it.sharpnessHeatmap.copy(centerScore = ctrScore, edgeScore = edgeScore))
                                }
                            }
                        }
                        kotlinx.coroutines.delay(320L)
                    } else {
                        prevMotionLuma = null
                        kotlinx.coroutines.delay(500L)
                    }
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    PLog.w(TAG, "proLabMonitorJob recovered from error: ${t.message}")
                    kotlinx.coroutines.delay(1000L)
                }
            }
        }
    }

    private fun runVirtualNdCapture(ndStop: com.hinnka.mycamera.camera.VirtualNdStop) {
        val view = glSurfaceView ?: return
        val app = getApplication<android.app.Application>()
        val target = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedVirtualNdMaxFrames(app, ndStop.targetFrames)
        val sampleEdge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedCapturePreviewEdge(app, multiFrame = true)
        viewModelScope.launch {
            var initialized = false
            var lastAvg: FloatArray? = null
            var initW = 0
            var initH = 0
            try {
                for (i in 0 until target) {
                    val d = CompletableDeferred<android.graphics.Bitmap?>()
                    view.capturePreviewFrame(sampleEdge) { bmp -> d.complete(bmp) }
                    val frame = withTimeoutOrNull(400L) { d.await() } ?: continue
                    if (frame.isRecycled) continue
                    val fw = frame.width
                    val fh = frame.height
                    if (initialized && (fw != initW || fh != initH)) {
                        frame.recycle()
                        continue
                    }
                    lastAvg = withContext(Dispatchers.Default) {
                        val px = IntArray(fw * fh)
                        frame.getPixels(px, 0, fw, 0, 0, fw, fh)
                        frame.recycle()
                        val lin = FloatArray(fw * fh * 3)
                        for (idx in px.indices) {
                            val c = px[idx]
                            val r = ((c shr 16) and 0xFF) / 255f
                            val g = ((c shr 8) and 0xFF) / 255f
                            val b = (c and 0xFF) / 255f
                            val p = idx * 3
                            lin[p] = r * r
                            lin[p + 1] = g * g
                            lin[p + 2] = b * b
                        }
                        if (!initialized) {
                            virtualNdCapture.start(ndStop, fw, fh)
                            initW = fw
                            initH = fh
                            initialized = true
                        }
                        virtualNdCapture.accumulateLinearFrame(lin)
                    }
                    kotlinx.coroutines.delay(70L)
                }
                val avg = lastAvg ?: virtualNdCapture.snapshotAverage()
                if (avg != null && initW > 0 && initH > 0 && avg.size == initW * initH * 3) {
                    withContext(Dispatchers.IO) {
                        val bmp = android.graphics.Bitmap.createBitmap(initW, initH, android.graphics.Bitmap.Config.ARGB_8888)
                        val outPx = IntArray(initW * initH)
                        for (idx in outPx.indices) {
                            val p = idx * 3
                            val r = (kotlin.math.sqrt(avg[p].coerceIn(0f, 1f)) * 255f + 0.5f).toInt().coerceIn(0, 255)
                            val g = (kotlin.math.sqrt(avg[p + 1].coerceIn(0f, 1f)) * 255f + 0.5f).toInt().coerceIn(0, 255)
                            val b = (kotlin.math.sqrt(avg[p + 2].coerceIn(0f, 1f)) * 255f + 0.5f).toInt().coerceIn(0, 255)
                            outPx[idx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                        }
                        bmp.setPixels(outPx, 0, initW, 0, 0, initW, initH)
                        val app = getApplication<android.app.Application>()
                        val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
                            .format(java.util.Date())
                        val values = android.content.ContentValues().apply {
                            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "scam_nd_${ndStop.label}_$stamp.jpg")
                            put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                            put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Scam")
                        }
                        val resolver = app.contentResolver
                        val uri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        uri?.also { targetUri ->
                            resolver.openOutputStream(targetUri)?.use { os ->
                                bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 94, os)
                            }
                        }
                        bmp.recycle()
                        PLog.i(TAG, "Saved Virtual ND (${ndStop.label}, $target frames): $uri")
                    }
                }
            } finally {
                virtualNdCapture.reset()
            }
        }
    }

    fun toggleLiveCompositeCapture() {
        val current = liveCompositeCapture.state.value
        if (current.isActive) {
            liveCompositeJob?.cancel()
            liveCompositeJob = null
            val result = liveCompositeCapture.stop()
            val w = current.width
            val h = current.height
            if (result != null && w > 0 && h > 0 && result.size == w * h * 3) {
                viewModelScope.launch(Dispatchers.IO) {
                    val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
                    val pixels = IntArray(w * h)
                    for (i in pixels.indices) {
                        val p = i * 3
                        val r = (kotlin.math.sqrt(result[p].coerceIn(0f, 1f)) * 255f + 0.5f).toInt().coerceIn(0, 255)
                        val g = (kotlin.math.sqrt(result[p + 1].coerceIn(0f, 1f)) * 255f + 0.5f).toInt().coerceIn(0, 255)
                        val b = (kotlin.math.sqrt(result[p + 2].coerceIn(0f, 1f)) * 255f + 0.5f).toInt().coerceIn(0, 255)
                        pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                    }
                    bmp.setPixels(pixels, 0, w, 0, 0, w, h)
                    val app = getApplication<android.app.Application>()
                    val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
                        .format(java.util.Date())
                    val values = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "scam_composite_$stamp.jpg")
                        put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                        put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Scam")
                    }
                    val resolver = app.contentResolver
                    val uri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    uri?.also { targetUri ->
                        resolver.openOutputStream(targetUri)?.use { os ->
                            bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 94, os)
                        }
                    }
                    bmp.recycle()
                    PLog.i(TAG, "Saved live composite (${current.framesBlended} frames): $uri")
                }
            }
            return
        }

        val view = glSurfaceView ?: return
        val sampleEdge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedCapturePreviewEdge(getApplication(), multiFrame = true)
        liveCompositeJob?.cancel()
        liveCompositeJob = viewModelScope.launch {
            var initialized = false
            while (isActive) {
                val frameDeferred = CompletableDeferred<android.graphics.Bitmap?>()
                view.capturePreviewFrame(sampleEdge) { bmp -> frameDeferred.complete(bmp) }
                val frame = withTimeoutOrNull(500L) { frameDeferred.await() }
                if (frame != null && !frame.isRecycled) {
                    withContext(Dispatchers.Default) {
                        val w = frame.width
                        val h = frame.height
                        val px = IntArray(w * h)
                        frame.getPixels(px, 0, w, 0, 0, w, h)
                        frame.recycle()
                        val lin = FloatArray(w * h * 3)
                        for (i in px.indices) {
                            val c = px[i]
                            val r = ((c shr 16) and 0xFF) / 255f
                            val g = ((c shr 8) and 0xFF) / 255f
                            val b = (c and 0xFF) / 255f
                            val p = i * 3
                            lin[p] = r * r
                            lin[p + 1] = g * g
                            lin[p + 2] = b * b
                        }
                        if (!initialized) {
                            liveCompositeCapture.start(lin, w, h)
                            initialized = true
                        } else {
                            liveCompositeCapture.accumulateFrame(lin)
                        }
                    }
                }
                kotlinx.coroutines.delay(250L)
            }
        }
    }

    fun startSlitScanSweep() {
        val snap = com.hinnka.mycamera.camera.ProLabStore.state.value.slitScan
        val dur = snap.durationSec.coerceIn(2, 6)
        val direction = snap.direction
        val view = glSurfaceView
        val sampleEdge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedCapturePreviewEdge(getApplication(), multiFrame = false)
        viewModelScope.launch {
            com.hinnka.mycamera.camera.ProLabStore.update {
                it.copy(slitScan = it.slitScan.copy(enabled = true, isScanning = true, progress = 0f))
            }
            val steps = 32
            val stepDelay = (dur * 1000L) / steps
            var outBmp: android.graphics.Bitmap? = null
            var outCanvas: android.graphics.Canvas? = null
            try {
                for (i in 0 until steps) {
                    val frameDeferred = CompletableDeferred<android.graphics.Bitmap?>()
                    if (view != null) {
                        view.capturePreviewFrame(sampleEdge) { bmp ->
                            frameDeferred.complete(bmp)
                        }
                    } else {
                        frameDeferred.complete(null)
                    }
                    val frame = withTimeoutOrNull(400L) { frameDeferred.await() }
                    if (frame != null && !frame.isRecycled) {
                        if (outBmp == null) {
                            outBmp = android.graphics.Bitmap.createBitmap(
                                frame.width,
                                frame.height,
                                android.graphics.Bitmap.Config.ARGB_8888,
                            )
                            outCanvas = android.graphics.Canvas(outBmp)
                        }
                        val dst = outBmp
                        val cvs = outCanvas
                        if (dst != null && cvs != null && frame.width == dst.width && frame.height == dst.height) {
                            val rect = if (direction == com.hinnka.mycamera.camera.SlitScanDirection.HORIZONTAL) {
                                val x0 = (i * dst.width) / steps
                                val x1 = (((i + 1) * dst.width) / steps).coerceAtLeast(x0 + 1).coerceAtMost(dst.width)
                                android.graphics.Rect(x0, 0, x1, dst.height)
                            } else {
                                val y0 = (i * dst.height) / steps
                                val y1 = (((i + 1) * dst.height) / steps).coerceAtLeast(y0 + 1).coerceAtMost(dst.height)
                                android.graphics.Rect(0, y0, dst.width, y1)
                            }
                            cvs.drawBitmap(frame, rect, rect, null)
                        }
                        if (!frame.isRecycled) frame.recycle()
                    }
                    com.hinnka.mycamera.camera.ProLabStore.update {
                        it.copy(slitScan = it.slitScan.copy(progress = (i + 1).toFloat() / steps))
                    }
                    kotlinx.coroutines.delay(stepDelay)
                }
                val finalBmp = outBmp
                if (finalBmp != null && !finalBmp.isRecycled) {
                    val savedPath = withContext(Dispatchers.IO) {
                        val app = getApplication<android.app.Application>()
                        val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
                            .format(java.util.Date())
                        val values = android.content.ContentValues().apply {
                            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "scam_slitscan_$stamp.jpg")
                            put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                            put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Scam")
                        }
                        val resolver = app.contentResolver
                        val uri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        uri?.also { targetUri ->
                            resolver.openOutputStream(targetUri)?.use { os ->
                                finalBmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 94, os)
                            }
                        }?.toString()
                    }
                    PLog.i(TAG, "Saved slit-scan photo: $savedPath")
                    if (!finalBmp.isRecycled) finalBmp.recycle()
                    outBmp = null
                } else {
                    capture()
                }
            } finally {
                outBmp?.let { if (!it.isRecycled) it.recycle() }
                com.hinnka.mycamera.camera.ProLabStore.update {
                    it.copy(slitScan = it.slitScan.copy(isScanning = false, progress = 0f))
                }
            }
        }
    }

    suspend fun exportLastPhotoTiff16(): String? = withContext(Dispatchers.IO) {
        val id = lastSavedPhotoId ?: return@withContext null
        val app = getApplication<android.app.Application>()
        val file = GalleryManager.getHighQualityPhotoFile(app, id).takeIf { it.exists() && it.length() > 0L }
            ?: GalleryManager.getPhotoFile(app, id)
        com.hinnka.mycamera.utils.Tiff16Exporter.exportPhotoFileToTiff16(app, file, "SCAM_${id.take(6)}")
    }

    suspend fun privacySafeShareLastPhoto(): Boolean = withContext(Dispatchers.IO) {
        val id = lastSavedPhotoId ?: return@withContext false
        val app = getApplication<android.app.Application>()
        val file = GalleryManager.getHighQualityPhotoFile(app, id).takeIf { it.exists() && it.length() > 0L }
            ?: GalleryManager.getPhotoFile(app, id)
        com.hinnka.mycamera.utils.PrivacySafeShareHelper.shareWithoutExif(app, file)
    }

    suspend fun exportLastPhotoPolaroid(): String? = withContext(Dispatchers.IO) {
        val id = lastSavedPhotoId ?: return@withContext null
        val profile = com.hinnka.mycamera.camera.ProLabStore.state.value.instantFilm.profile
            .takeIf { it != com.hinnka.mycamera.camera.InstantFilmProfile.OFF }
            ?: com.hinnka.mycamera.camera.InstantFilmProfile.FRESH_SX70
        val app = getApplication<android.app.Application>()
        val file = GalleryManager.getHighQualityPhotoFile(app, id).takeIf { it.exists() && it.length() > 0L }
            ?: GalleryManager.getPhotoFile(app, id)
        com.hinnka.mycamera.utils.ProLabPhotoRenderer.renderPolaroidToGallery(app, file, profile, id)
    }

    suspend fun exportLastPhotoTiltShift(): String? = withContext(Dispatchers.IO) {
        val id = lastSavedPhotoId ?: return@withContext null
        val cfg = com.hinnka.mycamera.camera.ProLabStore.state.value.tiltShift
        val app = getApplication<android.app.Application>()
        val file = GalleryManager.getHighQualityPhotoFile(app, id).takeIf { it.exists() && it.length() > 0L }
            ?: GalleryManager.getPhotoFile(app, id)
        com.hinnka.mycamera.utils.ProLabPhotoRenderer.renderTiltShiftToGallery(app, file, cfg, id)
    }

    // --- Extended Lab 23 Suite (Creative, HDR, Stacking, 3D Orbit, Triggers, DSP) ---
    private val clapTrigger = com.hinnka.mycamera.camera.ClapShutterTrigger {
        viewModelScope.launch {
            PLog.i(TAG, "Clap trigger fired shutter")
            capture()
        }
    }

    fun toggleClapTrigger(): Boolean {
        val next = !com.hinnka.mycamera.camera.Lab23Store.state.value.clapTriggerEnabled
        val active = if (next) clapTrigger.start(getApplication()) else { clapTrigger.stop(); false }
        com.hinnka.mycamera.camera.Lab23Store.update { it.copy(clapTriggerEnabled = active) }
        return active
    }

    private fun resolvePhotoFile(photoId: String): java.io.File {
        val app = getApplication<android.app.Application>()
        return GalleryManager.getHighQualityPhotoFile(app, photoId).takeIf { it.exists() && it.length() > 0L }
            ?: GalleryManager.getPhotoFile(app, photoId)
    }

    suspend fun applyDateStampAndLeakLast(): String? = withContext(Dispatchers.IO) {
        val id = lastSavedPhotoId ?: return@withContext null
        val st = com.hinnka.mycamera.camera.Lab23Store.state.value
        com.hinnka.mycamera.utils.CreativeLabProcessors.renderDateStampAndLeak(
            getApplication(), resolvePhotoFile(id),
            dateStamp = st.dateStampEnabled,
            leakStyle = st.lightLeakStyle,
            photoId = id,
        )
    }

    suspend fun mergeLastTwoAnaglyph(): String? = withContext(Dispatchers.IO) {
        val ids = com.hinnka.mycamera.camera.Lab23Store.getLastNPhotoIds(2)
        if (ids.size < 2) return@withContext null
        com.hinnka.mycamera.utils.CreativeLabProcessors.renderAnaglyph(
            getApplication(),
            resolvePhotoFile(ids[0]),
            resolvePhotoFile(ids[1]),
            com.hinnka.mycamera.camera.Lab23Store.state.value.anaglyphMode,
            ids[1],
        )
    }

    suspend fun invertLastFilmNegative(): String? = withContext(Dispatchers.IO) {
        val id = lastSavedPhotoId ?: return@withContext null
        com.hinnka.mycamera.utils.CreativeLabProcessors.invertFilmNegative(
            getApplication(), resolvePhotoFile(id), id,
        )
    }

    suspend fun mergeLastFocusStack(): String? = withContext(Dispatchers.IO) {
        val ids = com.hinnka.mycamera.camera.Lab23Store.getLastNPhotoIds(4)
        if (ids.size < 2) return@withContext null
        com.hinnka.mycamera.utils.CreativeLabProcessors.mergeFocusStack(
            getApplication(), ids.map(::resolvePhotoFile), ids.last().take(6),
        )
    }

    suspend fun mergeLastLuckyImaging(): Pair<String?, String> = withContext(Dispatchers.IO) {
        val ids = com.hinnka.mycamera.camera.Lab23Store.getLastNPhotoIds(8)
        if (ids.size < 2) return@withContext null to "Take at least 2 photos first"
        com.hinnka.mycamera.utils.CreativeLabProcessors.mergeLuckyImaging(
            getApplication(), ids.map(::resolvePhotoFile), ids.last().take(6),
        )
    }

    suspend fun scanLastDocument(): String? = withContext(Dispatchers.IO) {
        val id = lastSavedPhotoId ?: return@withContext null
        com.hinnka.mycamera.utils.CreativeLabProcessors.renderDocumentScan(
            getApplication(), resolvePhotoFile(id),
            com.hinnka.mycamera.camera.Lab23Store.state.value.documentScanStyle, id,
        )
    }

    suspend fun mergeLastMertensHdr(): String? = withContext(Dispatchers.IO) {
        val ids = com.hinnka.mycamera.camera.Lab23Store.getLastNPhotoIds(3)
        if (ids.size < 2) return@withContext null
        com.hinnka.mycamera.utils.CreativeLabProcessors.mergeMertensHdr(
            getApplication(), ids.map(::resolvePhotoFile), ids.last().take(6),
        )
    }

    suspend fun stitchLastPanorama(): String? = withContext(Dispatchers.IO) {
        val ids = com.hinnka.mycamera.camera.Lab23Store.getLastNPhotoIds(4)
        if (ids.size < 2) return@withContext null
        com.hinnka.mycamera.utils.CreativeLabProcessors.stitchPanorama(
            getApplication(), ids.map(::resolvePhotoFile), ids.last().take(6),
        )
    }

    suspend fun applyBilateralLtmLast(): String? = withContext(Dispatchers.IO) {
        val id = lastSavedPhotoId ?: return@withContext null
        com.hinnka.mycamera.utils.CreativeLabProcessors.renderBilateralLtm(
            getApplication(), resolvePhotoFile(id),
            com.hinnka.mycamera.camera.Lab23Store.state.value.bilateralLtmStrength, id,
        )
    }

    suspend fun synthesizeMidFrameLastTwo(): String? = withContext(Dispatchers.IO) {
        val ids = com.hinnka.mycamera.camera.Lab23Store.getLastNPhotoIds(2)
        if (ids.size < 2) return@withContext null
        com.hinnka.mycamera.utils.CreativeLabProcessors.synthesizeMidFrame(
            getApplication(), resolvePhotoFile(ids[0]), resolvePhotoFile(ids[1]), ids[1].take(6),
        )
    }

    suspend fun calibrateColorCheckerLast(): String? = withContext(Dispatchers.IO) {
        val id = lastSavedPhotoId ?: return@withContext null
        val file = resolvePhotoFile(id)
        if (!file.exists()) return@withContext null
        val bmp = android.graphics.BitmapFactory.decodeFile(
            file.absolutePath,
            android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 },
        ) ?: return@withContext null
        val cx = bmp.width / 2; val cy = bmp.height / 2
        val patch = android.graphics.Bitmap.createBitmap(
            bmp, (cx - 20).coerceAtLeast(0), (cy - 20).coerceAtLeast(0),
            40.coerceAtMost(bmp.width), 40.coerceAtMost(bmp.height),
        )
        if (patch !== bmp) bmp.recycle()
        val px = IntArray(patch.width * patch.height)
        patch.getPixels(px, 0, patch.width, 0, 0, patch.width, patch.height)
        patch.recycle()
        var sr = 0.0; var sg = 0.0; var sb = 0.0
        for (c in px) {
            sr += ((c shr 16) and 0xFF) / 255.0
            sg += ((c shr 8) and 0xFF) / 255.0
            sb += (c and 0xFF) / 255.0
        }
        val n = px.size.coerceAtLeast(1)
        val cal = com.hinnka.mycamera.camera.computeColorCheckerGains((sr / n).toFloat(), (sg / n).toFloat(), (sb / n).toFloat())
        com.hinnka.mycamera.camera.Lab23Store.update { it.copy(colorChecker = cal) }
        "Gains R=%.2f G=1.00 B=%.2f".format(java.util.Locale.US, cal.gainR, cal.gainB)
    }

    suspend fun sampleColorPickerLast(): String? = withContext(Dispatchers.IO) {
        val id = lastSavedPhotoId ?: return@withContext null
        val file = resolvePhotoFile(id)
        if (!file.exists()) return@withContext null
        val bmp = android.graphics.BitmapFactory.decodeFile(
            file.absolutePath,
            android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 },
        ) ?: return@withContext null
        val c = bmp.getPixel(bmp.width / 2, bmp.height / 2)
        bmp.recycle()
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        val hex = "#%02X%02X%02X".format(java.util.Locale.US, r, g, b)
        val k = com.hinnka.mycamera.utils.CreativeLabProcessors.estimateKelvinFromRgb(r, g, b)
        com.hinnka.mycamera.camera.Lab23Store.update { it.copy(colorPickerLoupeEnabled = true, pickedHex = hex, pickedKelvin = k) }
        "$hex • ${k}K"
    }

    fun exportGaussianSplatOrbit(): String? =
        com.hinnka.mycamera.camera.Lab23Store.exportGaussianSplatTransforms(getApplication())

    private val autoModelDownloadInFlight = java.util.concurrent.atomic.AtomicBoolean(false)
    private val dismissedModelSuggestions = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val _pendingModelSuggestion = MutableStateFlow<com.hinnka.mycamera.ml.CatalogModelEntry?>(null)
    val pendingModelSuggestion = _pendingModelSuggestion.asStateFlow()

    /** Automatically applies the optimal rendering engine, texture, bokeh, and low-light tuning for the mode. */
    fun applyModeAutoPreset(tabName: String) {
        val upper = tabName.uppercase()
        val preset = com.hinnka.mycamera.camera.ModeAutoPreset.forTabName(tabName)
        if (upper == "PHOTO" || upper == "NIGHT") {
            // Normal Photo and Night mode MUST always use the Standard rendering engine.
            applySoulProfile(preset, preserveManualEngine = true)
            setRawColorEngine(RawRenderingEngine.Standard)
            updateYuvEnginePreviewPlan(null)
        } else {
            applySoulProfile(preset, preserveManualEngine = _keepManualEngineOnModeSwitch.value)
        }
        suggestBestModelIfMissing(tabName)
    }

    /**
     * Checks if a mode benefits from a model that isn't installed or imported yet, and
     * surfaces a confirmation prompt explaining what the model does (NEVER downloads silently).
     */
    fun suggestBestModelIfMissing(tabName: String) {
        if (autoModelDownloadInFlight.get() || _pendingModelSuggestion.value != null) return
        viewModelScope.launch(Dispatchers.IO) {
            val app = getApplication<android.app.Application>()
            val modeUpper = tabName.uppercase()
            if (modeUpper == "PORTRAIT" || _virtualLightingConfig.value.enabled) {
                if (com.hinnka.mycamera.ml.DepthModelManager.isAnyDepthModelInstalled(app)) return@launch
                if (dismissedModelSuggestions.contains("depth_anything_v2_float")) return@launch
                val entry = com.hinnka.mycamera.ml.ModelCatalog.entries
                    .firstOrNull { it.id == "depth_anything_v2_float" } ?: return@launch
                _pendingModelSuggestion.value = entry
            } else if ((modeUpper == "PRO" || modeUpper == "PHOTO") &&
                userPreferencesRepository.current.autoAiZoomUpscaleEnabled &&
                !tiledRestorationRunner.isReady
            ) {
                if (dismissedModelSuggestions.contains("sesr_m5_w8a8")) return@launch
                val entry = com.hinnka.mycamera.ml.ModelCatalog.entries
                    .firstOrNull { it.id == "sesr_m5_w8a8" } ?: return@launch
                _pendingModelSuggestion.value = entry
            }
        }
    }

    fun dismissSuggestedModelDownload() {
        _pendingModelSuggestion.value?.let { dismissedModelSuggestions.add(it.id) }
        _pendingModelSuggestion.value = null
    }

    fun confirmSuggestedModelDownload() {
        val entry = _pendingModelSuggestion.value ?: return
        dismissedModelSuggestions.add(entry.id)
        _pendingModelSuggestion.value = null
        if (!autoModelDownloadInFlight.compareAndSet(false, true)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                com.hinnka.mycamera.utils.PLog.d(TAG, "User confirmed download of ${entry.title}")
                com.hinnka.mycamera.ml.ModelCatalog.installEntry(
                    context = getApplication(),
                    entry = entry,
                    restorationRunner = tiledRestorationRunner,
                    onProgress = {},
                )
            } catch (e: Exception) {
                com.hinnka.mycamera.utils.PLog.w(TAG, "Model download failed: ${e.message}")
            } finally {
                autoModelDownloadInFlight.set(false)
            }
        }
    }

    /** Selects the best rendering engine dynamically from live histogram, subject detection, and mode. */
    fun applySmartAutoEngine(): com.hinnka.mycamera.camera.SmartEngineSelector.Recommendation {
        val bins = liveHistogramBins.value
        val hi = bins?.lastOrNull() ?: 0f
        val lo = bins?.firstOrNull() ?: 0f
        val rec = com.hinnka.mycamera.camera.SmartEngineSelector.recommend(
            highlightRatio = hi,
            shadowRatio = lo,
            hasFaceOrSubject = subjectAwareLightingEngine.state.value.hasSubject,
            isNight = _zeroDceNightEnabled.value,
            isVideo = state.value.captureMode == CaptureMode.VIDEO,
        )
        setRawColorEngine(rec.engine)
        return rec
    }

    fun setAutoSceneEnabled(enabled: Boolean) {
        _autoSceneEnabled.value = enabled
        userPreferencesRepository.updateAsync { autoSceneEnabledPref = enabled }
        autoSceneJob?.cancel()
        autoSceneJob = null
        syncLiveDepthLoop()
        if (!enabled) {
            autoSceneClassifier.reset()
            resetSoulProfile()
            return
        }
        autoSceneJob = viewModelScope.launch(Dispatchers.Default) {
            while (isActive && _autoSceneEnabled.value) {
                val view = glSurfaceView
                if (view != null && !state.value.isCapturing) {
                    val frame = withTimeoutOrNull(600L) {
                        suspendCancellableCoroutine<android.graphics.Bitmap?> { cont ->
                            var resumed = false
                            runCatching {
                                view.capturePreviewFrame(160) { bmp ->
                                    if (!resumed && cont.isActive) {
                                        resumed = true
                                        cont.resumeWith(Result.success(bmp))
                                    } else {
                                        bmp.recycle()
                                    }
                                }
                            }.onFailure {
                                if (!resumed && cont.isActive) {
                                    resumed = true
                                    cont.resumeWith(Result.success(null))
                                }
                            }
                        }
                    }
                    if (frame != null && !frame.isRecycled) {
                        try {
                            autoSceneClassifier.classifyPreviewBitmapAsync(
                                bitmap = frame,
                                hasFaceOrSubject = subjectAwareLightingEngine.state.value.hasSubject,
                                isNight = _zeroDceNightEnabled.value,
                                context = getApplication(),
                            ) { scene ->
                                val profile = com.hinnka.mycamera.ml.AutoSceneClassifier.profileForScene(scene)
                                viewModelScope.launch(Dispatchers.Main) {
                                    if (_autoSceneEnabled.value) {
                                        applySoulProfile(profile, preserveManualEngine = _keepManualEngineOnModeSwitch.value)
                                    }
                                }
                            }
                        } finally {
                            if (!frame.isRecycled) frame.recycle()
                        }
                    }
                }
                delay(1500L)
            }
        }
    }

    fun toggleAutoScene() {
        setAutoSceneEnabled(!_autoSceneEnabled.value)
    }

    fun cycleSceneDetectorBackend() {
        autoSceneClassifier.setBackend(autoSceneClassifier.state.value.backend.next())
    }

    fun setSceneDetectorBackend(backend: com.hinnka.mycamera.ml.SceneDetectorBackend) {
        autoSceneClassifier.setBackend(backend)
        userPreferencesRepository.updateAsync { selectedSceneDetectorBackend = backend.name }
    }

    private fun syncCreativeShadersToRenderers() {
        val cb = _colorBalanceParams.value
        val wv = _waveletParams.value
        val fm = _filmEmulationParams.value
        val op = _opticalFilterParams.value
        val vb = _vintageBokehProfile.value
        com.hinnka.mycamera.lut.LutImageProcessor.colorBalanceParams = cb
        com.hinnka.mycamera.lut.LutImageProcessor.waveletParams = wv
        com.hinnka.mycamera.lut.LutImageProcessor.filmEmulationParams = fm
        com.hinnka.mycamera.lut.LutImageProcessor.opticalFilterParams = op
        com.hinnka.mycamera.lut.LutImageProcessor.vintageBokehProfile = vb
        com.hinnka.mycamera.lut.LutImageProcessor.subjectAwareLightingEngine = subjectAwareLightingEngine
        com.hinnka.mycamera.lut.LutImageProcessor.zeroDceEnabled = _zeroDceNightEnabled.value
        com.hinnka.mycamera.lut.LutImageProcessor.neuralWbEnabled = _neuralWbEnabled.value
        com.hinnka.mycamera.lut.LutImageProcessor.lensOpticalConfig = _lensOpticalConfig.value
        com.hinnka.mycamera.lut.LutImageProcessor.portraitTextureParams = _portraitTextureParams.value
        glSurfaceView?.let { view ->
            view.setCreativeGradingParams(cb, wv, fm, op)
            view.setVintageBokehProfile(vb)
            view.setPortraitTextureParams(_portraitTextureParams.value)
            view.setSubjectAwareLightingEngine(subjectAwareLightingEngine)
            view.setAiEnhancements(_zeroDceNightEnabled.value, _neuralWbEnabled.value)
            view.setLensOpticalConfig(_lensOpticalConfig.value)
        }
    }

    fun exportActiveRecipeCubeLut(): java.io.File? =
        com.hinnka.mycamera.lut.RecipeLutExporter.exportCubeLut(
            context = getApplication(),
            engine = resolveActiveRenderingEngine(),
            cb = _colorBalanceParams.value,
        )

    fun setFocusPeakingEnabled(enabled: Boolean, accentColor: androidx.compose.ui.graphics.Color) {
        _focusPeakingEnabled.value = enabled
        glSurfaceView?.setFocusPeaking(enabled, accentColor)
    }

    fun cycleProExposurePriority() {
        _proExposurePriority.value = _proExposurePriority.value.next()
    }

    private val _virtualLightingConfig = MutableStateFlow(com.hinnka.mycamera.camera.VirtualLightingConfig())
    val virtualLightingConfig = _virtualLightingConfig.asStateFlow()

    private val _virtualLightingStudioOpen = MutableStateFlow(false)
    val virtualLightingStudioOpen = _virtualLightingStudioOpen.asStateFlow()

    fun setVirtualLightingStudioOpen(open: Boolean) {
        _virtualLightingStudioOpen.value = open
    }

    fun updateVirtualLighting(config: com.hinnka.mycamera.camera.VirtualLightingConfig) {
        _virtualLightingConfig.value = config
        com.hinnka.mycamera.lut.LutImageProcessor.virtualLightingConfig = config
        glSurfaceView?.setVirtualLightingConfig(config)
        syncLiveDepthLoop()
    }

    fun selectVirtualLightingPreset(preset: com.hinnka.mycamera.camera.VirtualLightingPreset) {
        updateVirtualLighting(preset.config.copy(enabled = true))
    }

    private var macroPreviousCameraId: String? = null

    fun setQuickShotEnabled(enabled: Boolean) {
        val current = _quickShotState.value.copy(enabled = enabled)
        _quickShotState.value = current
        if (enabled) {
            setZoomRatio(current.focalPreset.zoomFrom24mm)
            val diopters = current.snapDistance.meters?.let { 1f / it } ?: 0f
            setFocusDistance(diopters)
            setAutoFocus(false)
        } else {
            setAutoFocus(true)
        }
    }

    fun setStreetFocalPreset(preset: com.hinnka.mycamera.camera.StreetFocalPreset) {
        _quickShotState.value = _quickShotState.value.copy(focalPreset = preset)
        if (_quickShotState.value.enabled) {
            setZoomRatio(preset.zoomFrom24mm)
        }
    }

    fun setStreetSnapDistance(distance: com.hinnka.mycamera.camera.SnapFocusDistance) {
        _quickShotState.value = _quickShotState.value.copy(snapDistance = distance)
        if (_quickShotState.value.enabled) {
            val diopters = distance.meters?.let { 1f / it } ?: 0f
            setFocusDistance(diopters)
            setAutoFocus(false)
        }
    }

    fun setMacroModeEnabled(enabled: Boolean) {
        val closest = if (enabled) {
            com.hinnka.mycamera.camera.MacroModeController.selectClosestFocusLens(
                preference = _macroModeState.value.lensPreference,
            )
        } else null
        val prevPreset = _macroModeState.value.preset
        _macroModeState.value = _macroModeState.value.copy(
            enabled = enabled,
            selectedCameraId = closest?.cameraId,
        )
        if (enabled) {
            if (macroPreviousCameraId == null) {
                macroPreviousCameraId = state.value.currentCameraId
            }
            if (closest != null && closest.cameraId != state.value.currentCameraId) {
                PLog.d(TAG, "Macro mode switching to closest-focus lens=${closest.cameraId}")
                cameraController.switchToCameraId(closest.cameraId)
            }
            setExposureCompensation((prevPreset.exposureBiasEv * 3f).roundToInt())
        } else {
            val restoreId = macroPreviousCameraId
            macroPreviousCameraId = null
            if (restoreId != null && restoreId != state.value.currentCameraId) {
                cameraController.switchToCameraId(restoreId)
            }
            setExposureCompensation(0)
        }
        updateYuvEnginePreviewPlan(lastResolvedYuvEnginePlan)
    }

    fun setMacroPreset(preset: com.hinnka.mycamera.camera.MacroPreset) {
        _macroModeState.value = _macroModeState.value.copy(preset = preset)
        if (_macroModeState.value.enabled) {
            setExposureCompensation((preset.exposureBiasEv * 3f).roundToInt())
        }
    }

    fun updateMacroModeState(next: com.hinnka.mycamera.camera.MacroModeState) {
        val prev = _macroModeState.value
        val closest = if (next.enabled) {
            com.hinnka.mycamera.camera.MacroModeController.selectClosestFocusLens(preference = next.lensPreference)
        } else {
            null
        }
        _macroModeState.value = next.copy(selectedCameraId = closest?.cameraId ?: if (next.enabled) next.selectedCameraId else null)
        if (next.enabled && (!prev.enabled || prev.lensPreference != next.lensPreference)) {
            if (!prev.enabled && macroPreviousCameraId == null) {
                macroPreviousCameraId = state.value.currentCameraId
            }
            if (closest != null && closest.cameraId != state.value.currentCameraId) {
                PLog.d(TAG, "Macro mode switching to ${next.lensPreference.label} lens=${closest.cameraId}")
                cameraController.switchToCameraId(closest.cameraId)
            }
            if (!prev.enabled) {
                setExposureCompensation((next.preset.exposureBiasEv * 3f).roundToInt())
            }
        } else if (!next.enabled && prev.enabled) {
            val restoreId = macroPreviousCameraId
            macroPreviousCameraId = null
            if (restoreId != null && restoreId != state.value.currentCameraId) {
                cameraController.switchToCameraId(restoreId)
            }
            setExposureCompensation(0)
        }
        if (next.enabled != prev.enabled) {
            updateYuvEnginePreviewPlan(lastResolvedYuvEnginePlan)
        }
        if (next.enabled && !prev.enabled && macroPreviousFocusPeaking == null) {
            macroPreviousFocusPeaking = _focusPeakingEnabled.value
        }
        if (next.enabled && next.focusPeakingEnabled != _focusPeakingEnabled.value) {
            _focusPeakingEnabled.value = next.focusPeakingEnabled
            glSurfaceView?.setFocusPeaking(next.focusPeakingEnabled, androidx.compose.ui.graphics.Color(0xFFFF4D36))
        } else if (!next.enabled && prev.enabled) {
            macroPreviousFocusPeaking?.let { restorePeaking ->
                macroPreviousFocusPeaking = null
                if (_focusPeakingEnabled.value != restorePeaking) {
                    _focusPeakingEnabled.value = restorePeaking
                    glSurfaceView?.setFocusPeaking(restorePeaking, androidx.compose.ui.graphics.Color(0xFFFF4D36))
                }
            }
        }
    }

    fun applyCustomMode(engineName: String, evBiasTenths: Int) {
        val engine = RawRenderingEngine.fromPersistedName(engineName)
        setRawColorEngine(engine)
        setExposureCompensation(((evBiasTenths / 10f) * 3f).roundToInt().coerceIn(-6, 6))
    }

    fun setScenePreset(preset: com.hinnka.mycamera.camera.ScenePreset) {
        _scenePreset.value = preset
        setExposureCompensation((preset.evBias * 3f).roundToInt())
    }

    fun updateSceneAdvisorHint(avgLuma: Float, highlightRatio: Float, shadowRatio: Float) {
        _sceneAdvisorHint.value = com.hinnka.mycamera.camera.SceneAdvisorHint.evaluateOfflineHint(
            avgLuma = avgLuma,
            highlightRatio = highlightRatio,
            shadowRatio = shadowRatio,
        )
    }

    fun setPortraitLightingPreset(preset: com.hinnka.mycamera.camera.PortraitLightingPreset) {
        _portraitLightingState.value = _portraitLightingState.value.copy(
            preset = preset,
            virtualAperture = preset.defaultAperture,
        )
        if (preset == com.hinnka.mycamera.camera.PortraitLightingPreset.NATURAL) {
            updateVirtualLighting(_virtualLightingConfig.value.copy(enabled = false))
        } else {
            updateVirtualLighting(
                _virtualLightingConfig.value.copy(
                    enabled = true,
                    intensity = preset.keyFillStrength.coerceIn(0.15f, 1.0f),
                )
            )
        }
    }

    fun setPortraitFrontFill(enabled: Boolean) {
        _portraitLightingState.value = _portraitLightingState.value.copy(frontFillEnabled = enabled)
    }

    fun updateCinemaMonitoring(transform: (com.hinnka.mycamera.video.CinemaMonitoringState) -> com.hinnka.mycamera.video.CinemaMonitoringState) {
        val next = transform(_cinemaMonitoringState.value)
        _cinemaMonitoringState.value = next
        glSurfaceView?.setCinemaMonitoringState(next)
    }

    fun updateTeleprompter(transform: (com.hinnka.mycamera.video.TeleprompterState) -> com.hinnka.mycamera.video.TeleprompterState) {
        _teleprompterState.value = transform(_teleprompterState.value)
    }

    fun setHorizonLockEnabled(enabled: Boolean) {
        horizonLockStabilizer.setEnabled(enabled)
        viewModelScope.launch {
            userPreferencesRepository.update { horizonLockEnabled = enabled }
        }
    }

    fun setVirtualNdStop(stop: com.hinnka.mycamera.camera.VirtualNdStop) {
        viewModelScope.launch {
            userPreferencesRepository.update { virtualNdStop = stop }
        }
    }

    fun setZslEnabled(enabled: Boolean) {
        zslRingBuffer.setEnabled(enabled)
        viewModelScope.launch {
            userPreferencesRepository.update { zslEnabled = enabled }
        }
    }

    fun setBurstSuperResEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.update { burstSuperResEnabled = enabled }
        }
    }

    private val _lutLookSelection = MutableStateFlow(CameraLookSelection("standard"))
    internal val lutLookSelection = _lutLookSelection.asStateFlow()

    val allPresets: StateFlow<List<CameraPreset>> = userPreferencesRepository.userPreferences
        .map(UserPreferences::resolveCameraPresets)
        .stateIn(viewModelScope, SharingStarted.Eagerly, CameraPreset.BUILT_IN_PRESETS)

    private val activePresetMatchState: StateFlow<ActivePresetMatchState?> = combine(
        combine(
            userPreferencesRepository.userPreferences,
            allPresets,
            isInitialized
        ) { prefs, presets, initialized ->
            if (initialized) prefs to presets else null
        },
        state.map { it.aspectRatio.name to it.isProfessionalMode }.distinctUntilChanged(),
        currentLutLook
    ) { inputs, (aspectRatio, isProfessionalMode), look ->
        inputs?.let { (prefs, presets) ->
            ActivePresetMatchState(
                prefs = prefs,
                presets = presets,
                isProfessionalMode = isProfessionalMode,
                aspectRatio = aspectRatio,
                lutId = look.id,
                recipe = look.recipe,
                effects = look.recipe.toEffectParams()
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val presetApplyInProgress = MutableStateFlow(false)

    /**
     * Whether the settings currently in use differ from the selected preset.
     * Selection and matching are deliberately independent: editing a setting keeps the preset
     * selected and only marks it as modified.
     */
    val isActivePresetModified: StateFlow<Boolean> = combine(
        activePresetMatchState,
        presetApplyInProgress
    ) { matchState, applyingPreset ->
        if (applyingPreset) {
            false
        } else {
            val presetId = matchState?.prefs?.activePresetId ?: return@combine false
            val preset = matchState.presets.firstOrNull { it.id == presetId }
                ?: return@combine false
            preset.isAvailableInMode(matchState.isProfessionalMode) && !matchState.toPresetMatchSnapshot().matches(preset)
        }
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    var draftPreset: com.hinnka.mycamera.model.CameraPreset? = null

    private val cameraLookMutex = Mutex()
    private val presetMutationMutex = Mutex()
    private var presetApplyGeneration = 0L
    private var lutLoadJob: Job? = null
    private var shootingModeSwitchJob: Job? = null

    fun prepareCurrentSettingsPresetDraft(name: String): com.hinnka.mycamera.model.CameraPreset {
        return createPresetFromCurrentSettings(
            id = UUID.randomUUID().toString(),
            name = name,
            isBuiltIn = false
        ).also {
            draftPreset = it
        }
    }

    private fun createPresetFromCurrentSettings(
        id: String,
        name: String,
        isBuiltIn: Boolean
    ): com.hinnka.mycamera.model.CameraPreset {
        val look = currentLutLook.value
        return com.hinnka.mycamera.model.CameraPreset(
            id = id,
            name = name,
            lutId = CameraPreset.normalizeLutId(look.id),
            colorRecipe = look.recipe.withoutIndependentEffects(),
            effects = look.recipe.toEffectParams(),
            aspectRatio = state.value.aspectRatio.name,
            ultraHdrGainMapEnabled = userPreferencesRepository.current.ultraHdrGainMapEnabled,
            frameId = currentFrameId,
            rawDcpId = userPreferencesRepository.current.rawDcpId,
            rawDcpIdsByLens = userPreferences.value.rawDcpIdsByLens,
            rawCalibrationDcpId = userPreferencesRepository.current.rawCalibrationDcpId,
            rawCalibrationDcpIdsByLens = userPreferences.value.rawCalibrationDcpIdsByLens,
            rawHncsProfileId = userPreferencesRepository.current.rawHncsProfileId,
            rawHncsRenderIntent = userPreferencesRepository.current.rawHncsRenderIntent.assetValue,
            rawHncsFilmCurveMode = userPreferencesRepository.current.rawHncsFilmCurveMode.persistedValue,
            rawRenderingEngine = userPreferencesRepository.current.rawRenderingEngine.name,
            rawMaxSharpening = userPreferences.value.rawMaxSharpening,
            rawMaxNoiseReduction = userPreferences.value.rawMaxNoiseReduction,
            rawMaxChromaNoiseReduction = userPreferences.value.rawMaxChromaNoiseReduction,
            rawExposureCompensation = userPreferences.value.rawExposureCompensation,
            rawHighlightsAdjustment = userPreferences.value.rawHighlightsAdjustment,
            rawShadowsAdjustment = userPreferences.value.rawShadowsAdjustment,
            rawBlackPointCorrection = userPreferences.value.rawBlackPointCorrection,
            rawWhitePointCorrection = userPreferences.value.rawWhitePointCorrection,
            rawFilmToneMap = userPreferencesRepository.current.rawToneMappingParameters.useFilmToneMap,
            rawLumixPhotoStyle = userPreferencesRepository.current.rawToneMappingParameters.lumixPhotoStyle.assetName,
            rawCanonPictureStyle = userPreferencesRepository.current.rawToneMappingParameters.canonPictureStyle.persistedValue,
            rawCanonExposureCompensationEv = userPreferencesRepository.current.rawToneMappingParameters.canonExposureCompensationEv,
            rawLumixColorMatchingEnabled = userPreferencesRepository.current.rawToneMappingParameters.lumixColorMatchingEnabled,
            rawHncsColorMatchingEnabled = userPreferencesRepository.current.rawToneMappingParameters.hncsColorMatchingEnabled,
            rawCanonUseR5ColorMatrix = userPreferencesRepository.current.rawToneMappingParameters.canonUseR5ColorMatrix,
            rawLeicaUseM9ColorMatrix = userPreferencesRepository.current.rawToneMappingParameters.leicaUseM9ColorMatrix,
            rawOppoMasterVignetteEnabled = userPreferencesRepository.current.rawToneMappingParameters.oppoMasterVignetteEnabled,
            rawAgxBlackRelativeExposure = userPreferencesRepository.current.rawToneMappingParameters.agxBlackRelativeExposure,
            rawAgxWhiteRelativeExposure = userPreferencesRepository.current.rawToneMappingParameters.agxWhiteRelativeExposure,
            rawAgxToe = userPreferencesRepository.current.rawToneMappingParameters.agxToe,
            rawAgxShoulder = userPreferencesRepository.current.rawToneMappingParameters.agxShoulder,
            rawFilmicBlackRelativeExposure = userPreferencesRepository.current.rawToneMappingParameters.filmicBlackRelativeExposure,
            rawFilmicWhiteRelativeExposure = userPreferencesRepository.current.rawToneMappingParameters.filmicWhiteRelativeExposure,
            rawSpectralFilmStock = userPreferencesRepository.current.rawSpectralFilmStock,
            rawSpectralFilmPrint = userPreferencesRepository.current.rawSpectralFilmPrint,
            rawFotufilmDocument = FotufilmDocumentStorage.encode(rawFotufilmDocument.value),
            rawDROMode = userPreferencesRepository.current.droMode,
            rawBaselineLutId = userPreferencesRepository.current.rawBaselineLutId,
            isBuiltIn = isBuiltIn
        )
    }

    fun applyPreset(preset: com.hinnka.mycamera.model.CameraPreset?) {
        val applyGeneration = ++presetApplyGeneration
        presetApplyInProgress.value = true
        viewModelScope.launch {
            try {
                cameraLookMutex.withLock {
                    if (presetApplyGeneration != applyGeneration) {
                        return@withLock
                    }
                    val currentState = state.value
                    val includePhotoSettings = currentState.captureMode.isPhoto
                    val includeProfessionalSettings = currentState.isProfessionalMode
                    if (preset != null && !preset.isAvailableInMode(includeProfessionalSettings)) return@withLock
                    PLog.d(
                        TAG,
                        "Applying preset id=${preset?.id}, captureMode=${currentState.captureMode}, " +
                            "professional=$includeProfessionalSettings, frameId=${preset?.frameId}"
                    )
                    applyCameraFeatureUpdate(
                        preset.toCameraFeatureUpdate(
                            includePhotoSettings = includePhotoSettings,
                            includeProfessionalSettings = includeProfessionalSettings
                        )
                    )
                }
            } finally {
                if (presetApplyGeneration == applyGeneration) {
                    presetApplyInProgress.value = false
                }
            }
        }
    }

    private fun com.hinnka.mycamera.model.CameraPreset?.toCameraFeatureUpdate(
        includePhotoSettings: Boolean,
        includeProfessionalSettings: Boolean
    ): CameraFeatureUpdate {
        val ratio = if (includePhotoSettings) {
            try {
                AspectRatio.valueOf(this?.aspectRatio ?: AspectRatio.RATIO_4_3.name)
            } catch (e: Exception) {
                PLog.e(TAG, "Failed to apply preset aspectRatio: ${this?.aspectRatio}", e)
                AspectRatio.RATIO_4_3
            }
        } else {
            null
        }
        val sharedUpdate = CameraFeatureUpdate(
            preset = SettingValue(this),
            aspectRatio = ratio?.let(::SettingValue),
            frameId = SettingValue(this?.frameId)
        )
        if (!includeProfessionalSettings) return sharedUpdate

        return sharedUpdate.copy(
            ultraHdrGainMapEnabled = SettingValue(this?.ultraHdrGainMapEnabled ?: false),
            rawDcpId = SettingValue(this?.rawDcpId),
            rawDcpIdsByLens = SettingValue(this?.rawDcpIdsByLens ?: emptyMap()),
            rawCalibrationDcpId = SettingValue(this?.rawCalibrationDcpId),
            rawCalibrationDcpIdsByLens = SettingValue(this?.rawCalibrationDcpIdsByLens ?: emptyMap()),
            rawHncsProfileId = SettingValue(HncsProfileManager.DEFAULT_PROFILE_ID),
            rawHncsRenderIntent = SettingValue(HncsRenderIntent.Standard),
            rawHncsFilmCurveMode = SettingValue(
                HncsFilmCurveMode.fromPersistedValue(this?.rawHncsFilmCurveMode)
            ),
            rawRenderingEngine = SettingValue(
                RawRenderingEngine.fromPersistedName(this?.rawRenderingEngine)
            ),
            rawMaxSharpening = SettingValue(
                this?.rawMaxSharpening ?: RawSharpeningDefaults.DEFAULT_STRENGTH
            ),
            rawMaxNoiseReduction = SettingValue(
                this?.rawMaxNoiseReduction ?: RawDenoiseDefaults.RAW_MAX_LUMA_STRENGTH
            ),
            rawMaxChromaNoiseReduction = SettingValue(
                this?.rawMaxChromaNoiseReduction
                    ?: RawDenoiseDefaults.RAW_MAX_CHROMA_STRENGTH
            ),
            rawExposureCompensation = SettingValue(this?.rawExposureCompensation ?: 0f),
            rawHighlightsAdjustment = SettingValue(this?.rawHighlightsAdjustment ?: 0f),
            rawShadowsAdjustment = SettingValue(this?.rawShadowsAdjustment ?: 0f),
            rawBlackPointCorrection = SettingValue(this?.rawBlackPointCorrection ?: 0f),
            rawWhitePointCorrection = SettingValue(this?.rawWhitePointCorrection ?: 0f),
            rawFilmToneMap = SettingValue(this?.rawFilmToneMap ?: false),
            rawLumixPhotoStyle = SettingValue(LumixPhotoStyle.fromPersistedValue(this?.rawLumixPhotoStyle)),
            rawCanonPictureStyle = SettingValue(CanonPictureStyle.fromPersistedValue(this?.rawCanonPictureStyle)),
            rawCanonExposureCompensationEv = SettingValue(this?.rawCanonExposureCompensationEv
                ?: RawToneMappingParameters.CANON_EXPOSURE_COMPENSATION_DEFAULT),
            rawLumixColorMatchingEnabled = SettingValue(this?.rawLumixColorMatchingEnabled ?: true),
            rawHncsColorMatchingEnabled = SettingValue(this?.rawHncsColorMatchingEnabled ?: true),
            rawCanonUseR5ColorMatrix = SettingValue(this?.rawCanonUseR5ColorMatrix ?: false),
            rawLeicaUseM9ColorMatrix = SettingValue(this?.rawLeicaUseM9ColorMatrix ?: false),
            rawOppoMasterVignetteEnabled = SettingValue(this?.rawOppoMasterVignetteEnabled ?: true),
            rawEngineToneCurve = SettingValue(
                this?.rawEngineToneCurve() ?: RawToneMappingParameters.DEFAULT
            ),
            rawSpectralFilmStock = SettingValue(this?.rawSpectralFilmStock),
            rawSpectralFilmPrint = SettingValue(this?.rawSpectralFilmPrint),
            rawFotufilmDocument = SettingValue(
                FotufilmDocumentStorage.decode(this?.rawFotufilmDocument, "preset ${this?.id}")
            ),
            droMode = SettingValue(
                this?.rawDROMode ?: RawProcessingPreferences.DROMode.OFF.name
            ),
            rawBaselineLutId = SettingValue(this?.rawBaselineLutId)
        )
    }

    private suspend fun applyCameraFeatureUpdate(
        update: CameraFeatureUpdate,
        reconfigureCameraIfNeeded: Boolean = true,
    ) {
        val prefs = userPreferencesRepository.userPreferences.first()
        // This preference read can suspend after the user has requested a mode switch.
        if (update.ultraHighResolution != null) {
            val current = state.value
            if (!current.canSwitchShootingMode() ||
                (update.ultraHighResolution && !current.ultraHighResolutionSupported)
            ) return
        }
        var desiredUseRaw = prefs.useRaw
        var desiredUseJpgMax = prefs.useJpgMax
        var desiredUseRawMax = prefs.useRawMax
        var desiredUseMultipleExposure = prefs.useMultipleExposure
        var desiredRawRenderingEngine = prefs.rawRenderingEngine

        update.useRaw?.let { desiredUseRaw = it.value }
        update.useJpgMax?.let { desiredUseJpgMax = it.value }
        update.useRawMax?.let { desiredUseRawMax = it.value }
        update.useMultipleExposure?.let { desiredUseMultipleExposure = it.value }
        update.rawRenderingEngine?.let { desiredRawRenderingEngine = it.value }

        if (update.useRaw?.value == true) {
            desiredUseMultipleExposure = false
            desiredUseRawMax = true
        } else if (update.useRaw?.value == false) {
            desiredUseRawMax = false
        }
        if (update.useJpgMax?.value == true) {
            desiredUseRaw = false
            desiredUseMultipleExposure = false
            desiredUseRawMax = false
        }
        if (update.useRawMax?.value == true) {
            desiredUseRaw = true
            desiredUseMultipleExposure = false
        }
        if (update.useMultipleExposure?.value == true) {
            desiredUseRaw = false
            desiredUseJpgMax = false
            desiredUseRawMax = false
        }
        // 专业模式与 HDR+ 是同一个拍摄能力，不再保留可独立关闭的状态。
        desiredUseRawMax = desiredUseRaw
        val activeUseJpgMax = desiredUseJpgMax && !desiredUseRaw
        if (activeUseJpgMax && prefs.useLivePhoto) {
            cameraController.setUseLivePhoto(false)
            userPreferencesRepository.update { useLivePhoto = false }
        }
        val desiredMultiFrameOutputScale = resolveMultiFrameOutputScale(
            useJpgMax = activeUseJpgMax,
            useRawMax = desiredUseRawMax,
            rawMaxOutputScale = prefs.rawMaxOutputScale,
            jpgMultiFrameDenoiseOutputScale = prefs.jpgMultiFrameDenoiseOutputScale,
        )
        val currentState = state.value
        val targetCaptureMode = update.captureMode?.value ?: currentState.captureMode
        val captureModeWillChange = targetCaptureMode != currentState.captureMode
        val targetUltraHighResolution = targetCaptureMode == CaptureMode.PHOTO &&
            (update.ultraHighResolution ?: currentState.ultraHighResolutionEnabled)
        val ultraModeWillChange = targetUltraHighResolution != currentState.ultraHighResolutionEnabled
        val persistLutInVideoSlot = currentState.captureMode == CaptureMode.VIDEO && prefs.separateVideoLutEnabled
        val targetAspectRatio = update.aspectRatio?.value
        val needsCameraReopen =
            targetAspectRatio != null && targetAspectRatio != currentState.aspectRatio ||
                desiredUseRaw != prefs.useRaw ||
                desiredMultiFrameOutputScale != currentState.multiFrameOutputScale || ultraModeWillChange

        val preset = update.preset?.value
        val presetLook = update.preset?.let {
            CameraLookSelection(
                lutId = CameraPreset.normalizeLutId(preset?.lutId) ?: "none",
                presetRecipe = preset?.let { it.effects.applyTo(it.colorRecipe) },
            )
        }
        val presetLoadJob = presetLook?.let(::applyLut)

        update.aspectRatio?.let {
            cameraController.setAspectRatio(it.value)
        }

        if (desiredUseMultipleExposure != prefs.useMultipleExposure) {
            if (!desiredUseMultipleExposure) {
                cancelMultipleExposureSession()
            }
            multipleExposureState = multipleExposureState.copy(enabled = desiredUseMultipleExposure)
        }
        if (update.useMultipleExposure != null || desiredUseMultipleExposure != prefs.useMultipleExposure) {
            cameraController.setUseMultipleExposure(desiredUseMultipleExposure)
        }

        if (update.useRaw != null || desiredUseRaw != prefs.useRaw) {
            cameraController.setUseRaw(
                enabled = desiredUseRaw,
                // This transaction already performs the required reopen below. Avoid a
                // duplicate restart, but still let same-value calls repair a stale output.
                reconfigureCaptureOutputIfNeeded =
                    reconfigureCameraIfNeeded &&
                        !needsCameraReopen &&
                        !captureModeWillChange
            )
        }
        if (update.useJpgMax != null || update.useRawMax != null ||
            desiredMultiFrameOutputScale != currentState.multiFrameOutputScale
        ) {
            cameraController.setMultiFrameOutputScale(desiredMultiFrameOutputScale)
        }

        if (captureModeWillChange || ultraModeWillChange) {
            cameraController.setCaptureMode(
                targetCaptureMode,
                targetUltraHighResolution,
                virtualAperture = if (captureModeWillChange) {
                    resolveDefaultVirtualAperture(targetCaptureMode, prefs.defaultVirtualAperture)
                } else null,
            )
        }
        if (captureModeWillChange) {
            if (targetCaptureMode == CaptureMode.PORTRAIT) syncVisibleZoomRatio()
            if (targetCaptureMode == CaptureMode.VIDEO) {
                // Photo mode disables the active Log profile without clearing the saved selection.
                cameraController.setVideoLogProfile(prefs.videoLogProfile)
            }
            resolveLookForMode(prefs, targetCaptureMode)?.let(::applyLut)
            currentSurfaceTexture = null
            cameraController.closeCamera()
        }

        update.frameId?.let {
            currentFrameId = it.value
        }

        if (update.rawDcpId != null || update.rawDcpIdsByLens != null) {
            prewarmRawDcp(update.rawDcpId?.value ?: prefs.rawDcpId)
        }
        if (update.rawCalibrationDcpId != null || update.rawCalibrationDcpIdsByLens != null) {
            prewarmRawDcp(
                UserPreferences.resolveRawDcpIdForLens(
                    rawDcpId = update.rawCalibrationDcpId?.value ?: prefs.rawCalibrationDcpId,
                    rawDcpIdsByLens = update.rawCalibrationDcpIdsByLens?.value ?: prefs.rawCalibrationDcpIdsByLens,
                    lensId = currentState.currentCameraId,
                )
            )
        }

        val rawToneMappingUpdate = if (
            update.rawProfileToneMapMode != null ||
            update.rawFilmToneMap != null ||
            update.rawLumixPhotoStyle != null ||
            update.rawCanonPictureStyle != null || update.rawCanonExposureCompensationEv != null ||
            update.rawLumixColorMatchingEnabled != null || update.rawHncsColorMatchingEnabled != null ||
            update.rawCanonUseR5ColorMatrix != null ||
            update.rawLeicaUseM9ColorMatrix != null || update.rawOppoMasterVignetteEnabled != null ||
            update.rawEngineToneCurve != null
        ) {
            var toneMappingParameters = prefs.rawToneMappingParameters
            update.rawProfileToneMapMode?.let {
                toneMappingParameters = toneMappingParameters.withProfileToneMapMode(it.value)
            }
            update.rawFilmToneMap?.let {
                toneMappingParameters = toneMappingParameters.withFilmToneMap(it.value)
            }
            update.rawLumixPhotoStyle?.let {
                toneMappingParameters = toneMappingParameters.copy(lumixPhotoStyle = it.value)
            }
            update.rawCanonPictureStyle?.let {
                toneMappingParameters = toneMappingParameters.copy(canonPictureStyle = it.value)
            }
            update.rawCanonExposureCompensationEv?.let {
                toneMappingParameters = toneMappingParameters.copy(canonExposureCompensationEv = it.value)
            }
            update.rawLumixColorMatchingEnabled?.let {
                toneMappingParameters = toneMappingParameters.copy(lumixColorMatchingEnabled = it.value)
            }
            update.rawHncsColorMatchingEnabled?.let {
                toneMappingParameters = toneMappingParameters.copy(hncsColorMatchingEnabled = it.value)
            }
            update.rawCanonUseR5ColorMatrix?.let {
                toneMappingParameters = toneMappingParameters.copy(canonUseR5ColorMatrix = it.value)
            }
            update.rawLeicaUseM9ColorMatrix?.let {
                toneMappingParameters = toneMappingParameters.copy(leicaUseM9ColorMatrix = it.value)
            }
            update.rawOppoMasterVignetteEnabled?.let {
                toneMappingParameters = toneMappingParameters.copy(oppoMasterVignetteEnabled = it.value)
            }
            update.rawEngineToneCurve?.let {
                toneMappingParameters = toneMappingParameters.withEngineToneCurveFrom(it.value)
            }
            toneMappingParameters
        } else {
            null
        }

        userPreferencesRepository.update {
            update.captureMode?.let { captureMode = it.value }
            presetLook?.let { look ->
                photoPresetRecipe = null
                videoPresetRecipe = null
                if (persistLutInVideoSlot) {
                    videoLutId = look.lutId
                    videoPresetRecipe = look.presetRecipe
                } else {
                    lutId = look.lutId
                    photoPresetRecipe = look.presetRecipe
                }
                activePresetId = preset?.id
            }
            update.aspectRatio?.let { aspectRatio = it.value.name }
            if (update.useRaw != null || desiredUseRaw != prefs.useRaw) useRaw = desiredUseRaw
            if (update.useJpgMax != null || desiredUseJpgMax != prefs.useJpgMax) useJpgMax = desiredUseJpgMax
            if (update.useRawMax != null || desiredUseRawMax != prefs.useRawMax) useRawMax = desiredUseRawMax
            update.ultraHdrGainMapEnabled?.let { ultraHdrGainMapEnabled = it.value }
            if (update.useMultipleExposure != null || desiredUseMultipleExposure != prefs.useMultipleExposure) {
                useMultipleExposure = desiredUseMultipleExposure
            }
            update.frameId?.let { frameId = it.value }
            update.rawDcpId?.let { rawDcpId = it.value }
            update.rawDcpIdsByLens?.let { rawDcpIdsByLens = it.value }
            update.rawCalibrationDcpId?.let { rawCalibrationDcpId = it.value }
            update.rawCalibrationDcpIdsByLens?.let { rawCalibrationDcpIdsByLens = it.value }
            update.rawHncsFilmCurveMode?.let { rawHncsFilmCurveMode = it.value }
            if (update.rawRenderingEngine != null || desiredRawRenderingEngine != prefs.rawRenderingEngine) {
                rawRenderingEngine = desiredRawRenderingEngine
            }
            rawToneMappingUpdate?.let { rawToneMappingParameters = it }
            val bundledCommon = RawTuningConfiguration.bundled.settingsForLens(null)
            update.rawMaxSharpening?.let {
                val normalized = RawSharpeningDefaults.normalize(it.value)
                rawTuningConfiguration = rawTuningConfiguration.edit(null) { scope ->
                    scope.copy(rawMaxSharpening = normalized.takeUnless { it == bundledCommon.rawMaxSharpening })
                }
            }
            update.rawMaxNoiseReduction?.let {
                val normalized = RawDenoiseDefaults.normalize(it.value)
                rawTuningConfiguration = rawTuningConfiguration.edit(null) { scope ->
                    scope.copy(rawMaxNoiseReduction = normalized.takeUnless { it == bundledCommon.rawMaxNoiseReduction })
                }
            }
            update.rawMaxChromaNoiseReduction?.let {
                val normalized = RawDenoiseDefaults.normalize(it.value)
                rawTuningConfiguration = rawTuningConfiguration.edit(null) { scope ->
                    scope.copy(rawMaxChromaNoiseReduction = normalized.takeUnless { it == bundledCommon.rawMaxChromaNoiseReduction })
                }
            }
            update.rawExposureCompensation?.let { rawExposureCompensation = it.value }
            update.rawHighlightsAdjustment?.let { rawHighlightsAdjustment = it.value }
            update.rawShadowsAdjustment?.let { rawShadowsAdjustment = it.value }
            update.rawBlackPointCorrection?.let { rawBlackPointCorrection = it.value }
            update.rawWhitePointCorrection?.let { rawWhitePointCorrection = it.value }
            update.rawSpectralFilmTuning?.let { selection ->
                val previousStock = rawSpectralFilmStock ?: "kodak_portra_400"
                if (selection.id == previousStock || selection.tuning != SpectralFilmTuning.DEFAULT) {
                    rawSpectralFilmTuningsByStock = rawSpectralFilmTuningsByStock + (selection.id to selection.tuning)
                }
            }
            update.rawSpectralFilmStock?.let { rawSpectralFilmStock = it.value }
            update.rawSpectralFilmPrint?.let { rawSpectralFilmPrint = it.value }
            update.rawFotufilmDocument?.let { rawFotufilmDocument = FotufilmDocumentStorage.encode(it.value) }
            update.droMode?.let { droMode = it.value }
            update.rawBaselineLutId?.let {
                rawBaselineLutId = it.value
                rawBaselineLutConfigured = true
            }
        }
        if (presetLook != null) {
            PhotonLookContract.notifyLookChanged(getApplication<Application>())
        }

        if (reconfigureCameraIfNeeded && needsCameraReopen && !captureModeWillChange) {
            reopenCamera()
        }
        presetLoadJob?.join()
    }

    private fun resolveCaptureRawRenderingEngine(userPrefs: UserPreferences?): RawRenderingEngine {
        return userPrefs?.rawRenderingEngine ?: RawRenderingEngine.Standard
    }

    private fun resolveActiveRenderingEngine(): RawRenderingEngine {
        return userPreferencesRepository.current.rawRenderingEngine
    }

    /**
     * Rendering-engine metadata is a Pro-mode feature. Regular captures must record the
     * Standard engine defaults even if an engine was selected while Pro mode was last active.
     */
    private fun resolveCaptureEngineMetadata(
        userPrefs: UserPreferences?,
        isProfessionalMode: Boolean,
        cameraId: String?,
        sensorSizeGroup: PhotonSensorSizeGroup?,
    ): CaptureEngineMetadata {
        if (!isProfessionalMode) {
            return CaptureEngineMetadata(
                engine = RawRenderingEngine.Standard,
                toneMappingParameters = RawToneMappingParameters.DEFAULT,
                spectralFilmStock = null,
                spectralFilmPrint = null,
                spectralFilmParameters = null,
                fotufilmDocument = null,
            )
        }
        val spectralFilmSettings = resolveRawSpectralFilmSettings(userPrefs)
        return CaptureEngineMetadata(
            engine = resolveCaptureRawRenderingEngine(userPrefs),
            toneMappingParameters = resolveCaptureRawToneMappingParameters(
                userPrefs, cameraId, sensorSizeGroup,
            ),
            spectralFilmStock = spectralFilmSettings.stock,
            spectralFilmPrint = spectralFilmSettings.print,
            spectralFilmParameters = spectralFilmSettings.tuning.encodeParameters(),
            fotufilmDocument = resolveRawFotufilmDocument(userPrefs)?.toJson(),
        )
    }

    private fun resolveCaptureRawToneMappingParameters(
        userPrefs: UserPreferences?,
        cameraId: String?,
        sensorSizeGroup: PhotonSensorSizeGroup?,
    ): RawToneMappingParameters {
        val prefs = userPrefs ?: return RawToneMappingParameters.DEFAULT
        return prefs.rawToneMappingParameters.withAdaptiveExposureMode(
            prefs.rawAdaptiveExposureModeForLens(cameraId, sensorSizeGroup),
        )
    }

    fun savePreset(preset: com.hinnka.mycamera.model.CameraPreset) {
        viewModelScope.launch {
            val resolvedPreset = presetMutationMutex.withLock {
                val normalizedPreset = preset.normalizedForPersistence()
                val currentList = userPreferencesRepository.userPreferences
                    .first()
                    .customPresets
                    .toMutableList()
                val index = currentList.indexOfFirst { it.id == normalizedPreset.id }
                if (index >= 0) {
                    currentList[index] = normalizedPreset
                } else {
                    currentList.add(normalizedPreset)
                }
                userPreferencesRepository.update {
                    customPresets = currentList
                    builtInPresetRevision(normalizedPreset.id)?.let { revision ->
                        builtInPresetEditRevisions = builtInPresetEditRevisions.orEmpty() + (normalizedPreset.id to revision)
                    }
                }
                normalizedPreset
            }
            applyPreset(resolvedPreset)
        }
    }

    fun unsavedCameraPreset(preset: CameraPreset): CameraPreset? {
        val matchState = activePresetMatchState.value ?: return null
        if (!preset.isAvailableInMode(matchState.isProfessionalMode)) return null
        if (presetApplyInProgress.value || matchState.prefs.activePresetId != preset.id) return null
        val snapshot = matchState.toPresetMatchSnapshot()
        if (snapshot.matches(preset)) return null
        if (snapshot.isProfessionalMode) {
            return createPresetFromCurrentSettings(preset.id, preset.name, preset.isBuiltIn)
                .copy(professionalModeOnly = preset.professionalModeOnly)
        }
        // Only merge fields this shooting mode actually applied from the preset.
        return preset.copy(
            lutId = snapshot.lutId,
            colorRecipe = snapshot.colorRecipe.withoutIndependentEffects(),
            effects = snapshot.effects,
            frameId = snapshot.frameId,
            aspectRatio = if (snapshot.captureMode.isPhoto) snapshot.aspectRatio else preset.aspectRatio
        )
    }

    suspend fun exportPresetPackage(
        preset: com.hinnka.mycamera.model.CameraPreset,
        displayName: String,
    ): ByteArray? = withContext(Dispatchers.IO) {
        presetPackageManager.exportPreset(preset, displayName)
    }

    suspend fun importPresetPackage(uri: Uri): Boolean = presetMutationMutex.withLock {
        withContext(NonCancellable) transaction@{
            val imported = withContext(Dispatchers.IO) {
                presetPackageManager.importPreset(uri)
            } ?: return@transaction false

            try {
                val currentPresets = userPreferencesRepository.userPreferences.first().customPresets
                userPreferencesRepository.update { customPresets = currentPresets + imported.preset }
            } catch (e: Exception) {
                withContext(Dispatchers.IO) {
                    presetPackageManager.rollbackImport(imported)
                    runCatching { contentRepository.refreshCustomContent() }
                }
                PLog.e(TAG, "Failed to persist imported preset: $uri", e)
                return@transaction false
            }

            withContext(Dispatchers.IO) {
                runCatching { contentRepository.refreshCustomContent() }
                    .onFailure { PLog.e(TAG, "Failed to refresh imported preset resources", it) }
            }
            true
        }
    }

    fun deletePreset(presetId: String) {
        viewModelScope.launch {
            presetMutationMutex.withLock {
                userPreferencesRepository.update {
                    customPresets = customPresets.filterNot { it.id == presetId }
                    presetOrder = presetOrder.orEmpty() - presetId
                    builtInPresetEditRevisions = builtInPresetEditRevisions?.minus(presetId)?.takeIf { it.isNotEmpty() }
                    if (CameraPreset.BUILT_IN_PRESETS.any { it.id == presetId }) {
                        val deletedIds = deletedBuiltInIds.split(',').filter { it.isNotEmpty() }.toSet()
                        deletedBuiltInIds = (deletedIds + presetId).joinToString(",")
                    }
                }

                cameraLookMutex.withLock {
                    if (userPreferencesRepository.latest().activePresetId == presetId) {
                        userPreferencesRepository.update {
                            activePresetId = null
                            photoPresetRecipe = null
                            videoPresetRecipe = null
                        }
                        resolveLookForMode(userPreferencesRepository.latest(), state.value.captureMode)?.let(::applyLut)
                        PhotonLookContract.notifyLookChanged(getApplication<Application>())
                    }
                }
            }
        }
    }

    fun resetToDefaultPresets() {
        viewModelScope.launch {
            presetMutationMutex.withLock {
                userPreferencesRepository.update {
                    customPresets = resolveCameraPresets().filterNot { it.isBuiltInRecord }
                    deletedBuiltInIds = ""
                    builtInPresetEditRevisions = null
                    presetOrder = emptyList()
                }
            }
        }
    }

    fun savePresetOrder(presetIds: List<String>) {
        viewModelScope.launch {
            presetMutationMutex.withLock {
                userPreferencesRepository.update {
                    val currentIds = resolveCameraPresets().map { it.id }
                    val currentIdSet = currentIds.toSet()
                    val newOrder = (presetIds.filter { it in currentIdSet } + currentIds).distinct()
                    if (newOrder != currentIds) presetOrder = newOrder
                }
            }
        }
    }

    private fun ActivePresetMatchState.toPresetMatchSnapshot(): PresetMatchSnapshot {
        return PresetMatchSnapshot(
            lutId = CameraPreset.normalizeLutId(lutId),
            colorRecipe = recipe,
            effects = effects,
            captureMode = prefs.captureMode,
            aspectRatio = aspectRatio,
            isProfessionalMode = isProfessionalMode,
            ultraHdrGainMapEnabled = prefs.ultraHdrGainMapEnabled,
            frameId = prefs.frameId,
            rawDcpId = prefs.rawDcpId,
            rawDcpIdsByLens = prefs.rawDcpIdsByLens,
            rawCalibrationDcpId = prefs.rawCalibrationDcpId,
            rawCalibrationDcpIdsByLens = prefs.rawCalibrationDcpIdsByLens,
            rawHncsProfileId = prefs.rawHncsProfileId,
            rawHncsRenderIntent = prefs.rawHncsRenderIntent,
            rawHncsFilmCurveMode = prefs.rawHncsFilmCurveMode,
            rawRenderingEngine = prefs.rawRenderingEngine,
            rawMaxSharpening = prefs.rawMaxSharpening,
            rawMaxNoiseReduction = prefs.rawMaxNoiseReduction,
            rawMaxChromaNoiseReduction = prefs.rawMaxChromaNoiseReduction,
            rawExposureCompensation = prefs.rawExposureCompensation,
            rawHighlightsAdjustment = prefs.rawHighlightsAdjustment,
            rawShadowsAdjustment = prefs.rawShadowsAdjustment,
            rawBlackPointCorrection = prefs.rawBlackPointCorrection,
            rawWhitePointCorrection = prefs.rawWhitePointCorrection,
            rawFilmToneMap = prefs.rawToneMappingParameters.useFilmToneMap,
            rawLumixPhotoStyle = prefs.rawToneMappingParameters.lumixPhotoStyle,
            rawCanonPictureStyle = prefs.rawToneMappingParameters.canonPictureStyle,
            rawCanonExposureCompensationEv = prefs.rawToneMappingParameters.canonExposureCompensationEv,
            rawLumixColorMatchingEnabled = prefs.rawToneMappingParameters.lumixColorMatchingEnabled,
            rawHncsColorMatchingEnabled = prefs.rawToneMappingParameters.hncsColorMatchingEnabled,
            rawCanonUseR5ColorMatrix = prefs.rawToneMappingParameters.canonUseR5ColorMatrix,
            rawLeicaUseM9ColorMatrix = prefs.rawToneMappingParameters.leicaUseM9ColorMatrix,
            rawOppoMasterVignetteEnabled = prefs.rawToneMappingParameters.oppoMasterVignetteEnabled,
            rawEngineToneCurve = prefs.rawToneMappingParameters.engineToneCurve(),
            rawSpectralFilmStock = prefs.rawSpectralFilmStock,
            rawSpectralFilmPrint = prefs.rawSpectralFilmPrint,
            rawFotufilmDocument = FotufilmDocumentStorage.decode(prefs.rawFotufilmDocument, "preferences"),
            rawDROMode = prefs.droMode,
            rawBaselineLutId = prefs.rawBaselineLutId
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val currentBaselineRecipeParams: StateFlow<ColorRecipeParams> =
        combine(
            userPreferencesRepository.userPreferences,
            state.map { it.isRawCaptureEnabled }.distinctUntilChanged(),
        ) { prefs, rawCaptureEnabled -> prefs to rawCaptureEnabled }.flatMapLatest { (prefs, rawCaptureEnabled) ->
            val target = resolvePreviewBaselineTarget(prefs, rawCaptureEnabled)
            val lutId = prefs.rawBaselineLutId.takeIf { target != null }
            if (target == null || lutId == null) {
                flowOf(ColorRecipeParams.DEFAULT)
            } else {
                contentRepository.lutManager.getColorRecipeParams(lutId, target)
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = ColorRecipeParams.DEFAULT
        )

    var availableLutList: List<LutInfo> by mutableStateOf(emptyList())
        private set

    val selectableLutList: List<LutInfo>
        get() {
            val profile = state.value.videoConfig.logProfile
            return if (state.value.captureMode == CaptureMode.VIDEO && profile.isEnabled) {
                availableLutList.filter {
                    it.id == "none" || profile.matchesLut(it.inputCurve, it.inputColorSpace)
                }
            } else availableLutList
        }

    // 未套引擎和滤镜的 ISP 预览帧，供滤镜与预设缩略图共用。
    var previewThumbnail by mutableStateOf<Bitmap?>(null)

    // 新请求使先前相机/拍摄模式的异步回调失效。
    private var thumbnailGeneration = 0L
    var presetThumbnailInput by mutableStateOf<com.hinnka.mycamera.lut.PresetThumbnailInput?>(null)
        private set

    // 边框相关状态
    var currentFrameId: String? by mutableStateOf(null)
        private set

    var availableFrameList: List<FrameInfo> by mutableStateOf(emptyList())
        private set

    var zoomRatioByMain by mutableFloatStateOf(1f)
    var isZooming by mutableStateOf(false)
    val globalMinZoom: Float
        get() = state.value.availableCameras.filter { it.lensType != LensType.FRONT }.minOfOrNull { it.minZoom * it.displayIntrinsicZoomRatio } ?: 1f
    val globalMaxZoom: Float
        get() = state.value.availableCameras.filter { it.lensType != LensType.FRONT }.maxOfOrNull { it.maxZoom * it.displayIntrinsicZoomRatio } ?: 20f

    // 付费弹窗状态
    var showPaymentDialog by mutableStateOf(false)

    var isExpanded by mutableStateOf(false)

    private var startupPrewarmJob: Job? = null
    private var startupPrewarmAttempted = false

    val availablePhotoAspectRatios: StateFlow<List<AspectRatio>> = userPreferencesRepository.userPreferences
        .map { AspectRatio.entries + it.customAspectRatios }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AspectRatio.entries)
    val rawFotufilmDocument: StateFlow<FotufilmDocument?> = userPreferencesRepository.userPreferences
        .map { it.rawFotufilmDocument }
        .distinctUntilChanged()
        .map { FotufilmDocumentStorage.decode(it, "preferences") }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val rawSpectralFilmSelection: StateFlow<SpectralFilmSelection?> = userPreferencesRepository.userPreferences
        .map { prefs ->
            prefs.rawSpectralFilmStock?.let { stock ->
                SpectralFilmSelection(
                    id = stock,
                    tuning = prefs.rawSpectralFilmTuningsByStock[stock] ?: SpectralFilmTuning.DEFAULT
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val zoomDisplayMode: StateFlow<ZoomDisplayMode> = userPreferencesRepository.userPreferences
        .map { ZoomDisplayMode.fromPersistedName(it.zoomDisplayMode) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ZoomDisplayMode.FOCAL_LENGTH)
    val userPreferences: StateFlow<UserPreferences> = userPreferencesRepository.userPreferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())
    val rawBlackLevelMode: StateFlow<String> = combine(
        state.map { it.currentCameraId }.distinctUntilChanged(),
        userPreferencesRepository.userPreferences
    ) { cameraId, prefs ->
        prefs.rawBlackLevelModes[cameraId] ?: "Default"
    }.stateIn(viewModelScope, SharingStarted.Eagerly, "Default")
    val rawCustomBlackLevel: StateFlow<Float> = combine(
        state.map { it.currentCameraId }.distinctUntilChanged(),
        userPreferencesRepository.userPreferences
    ) { cameraId, prefs ->
        prefs.rawCustomBlackLevels[cameraId] ?: 0f
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0f)
    val rawWhiteLevelMode: StateFlow<String> = combine(
        state.map { it.currentCameraId }.distinctUntilChanged(),
        userPreferencesRepository.userPreferences
    ) { cameraId, prefs ->
        prefs.rawWhiteLevelModes[cameraId] ?: RawWhiteLevelCorrection.MODE_DEFAULT
    }.stateIn(viewModelScope, SharingStarted.Eagerly, RawWhiteLevelCorrection.MODE_DEFAULT)
    val rawCustomWhiteLevel: StateFlow<Float> = combine(
        state.map { it.currentCameraId }.distinctUntilChanged(),
        userPreferencesRepository.userPreferences
    ) { cameraId, prefs ->
        prefs.rawCustomWhiteLevels[cameraId] ?: 0f
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0f)
    val rawCfaCorrectionMode: StateFlow<String> = combine(
        state.map { it.currentCameraId }.distinctUntilChanged(),
        userPreferencesRepository.userPreferences
    ) { cameraId, prefs ->
        prefs.rawCfaCorrectionModes[cameraId] ?: RawCfaCorrection.MODE_DEFAULT
    }.stateIn(viewModelScope, SharingStarted.Eagerly, RawCfaCorrection.MODE_DEFAULT)
    var availableDcps: List<DcpInfo> by mutableStateOf(emptyList())
        private set
    var availableRawNoiseProfiles: List<RawNoiseProfileInfo> by mutableStateOf(emptyList())
        private set
    var availableRawTuningProfiles: List<RawTuningProfileInfo> by mutableStateOf(
        listOf(RawTuningProfileManager.BUILT_IN_DEFAULT_PROFILE),
    )
        private set
    val rawTuningProfileModified: StateFlow<Boolean> = combine(
        userPreferencesRepository.flow { it.rawTuningProfileId },
        contentRepository.availableRawTuningProfiles,
    ) { selectedId, profiles ->
        val effectiveId = selectedId.takeIf { id -> profiles.any { it.id == id } }
            ?: RawTuningProfileManager.DEFAULT_PROFILE_ID
        selectedId to effectiveId
    }.distinctUntilChanged().mapLatest { (selectedId, effectiveId) ->
        val baseline = withContext(Dispatchers.IO) {
            contentRepository.rawTuningProfileManager.loadConfiguration(effectiveId)
        }
        selectedId to baseline
    }.combine(userPreferencesRepository.userPreferences) { (selectedId, baseline), prefs ->
        baseline != null && selectedId == prefs.rawTuningProfileId && prefs.isRawTuningModified(baseline)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), false)
    val jpgMultiFrameDenoiseOutputScale: StateFlow<Float> = userPreferencesRepository.userPreferences
        .map { MultiFrameConfig.normalizeOutputScale(it.jpgMultiFrameDenoiseOutputScale) }
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            MultiFrameConfig.DEFAULT_SUPER_RESOLUTION_SCALE,
        )
    val rawMaxOutputScale: StateFlow<Float> = userPreferencesRepository.userPreferences
        .map {
            MultiFrameConfig.normalizeOutputScale(
                outputScale = it.rawMaxOutputScale,
                fallback = MultiFrameConfig.DEFAULT_SUPER_RESOLUTION_SCALE,
            )
        }
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            MultiFrameConfig.DEFAULT_SUPER_RESOLUTION_SCALE,
        )

    val rawLut: StateFlow<String> = userPreferencesRepository.userPreferences
        .map { prefs ->
            prefs.rawLuts[prefs.logCurve.name] ?: RawProfile.defaultLutFor(prefs.colorSpace, prefs.logCurve)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, RawProfile.default.rawLut)
    val rawProfile: StateFlow<RawProfile> = userPreferencesRepository.userPreferences
        .map { prefs ->
            RawProfile.fromComponents(
                colorSpace = prefs.colorSpace,
                logCurve = prefs.logCurve,
                rawLut = prefs.rawLuts[prefs.logCurve.name]
            )
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, RawProfile.default)

    val videoAudioInputOptions: StateFlow<List<VideoAudioInputOption>> = videoAudioInputManager.availableInputs

    val widgetTheme = userPreferencesRepository.userPreferences.map { it.widgetTheme }
        .stateIn(viewModelScope, SharingStarted.Eagerly, com.hinnka.mycamera.data.WidgetTheme.FOLLOW_SYSTEM)

    // 动态获取可用的 AI 模型列表 (UI 层按需触发刷新)

    /** 在 ViewModel 生命周期内订阅设置中的一个字段（含当前值），用于把设置同步到副作用组件。 */
    private fun <T> syncPreference(select: (UserPreferences) -> T, apply: (T) -> Unit) {
        viewModelScope.launch { userPreferencesRepository.flow(select).collect { apply(it) } }
    }

    private fun resolveRawPreviewLevelOverrides(prefs: UserPreferences): Map<String, RawPreviewLevelOverrides> {
        val blackModes = prefs.rawBlackLevelModes
        val whiteModes = prefs.rawWhiteLevelModes
        val customBlackLevels = prefs.rawCustomBlackLevels
        val customWhiteLevels = prefs.rawCustomWhiteLevels
        return buildMap {
            for (lensId in blackModes.keys + whiteModes.keys) {
                val black = RawProcessor.resolveBlackLevelOverride(blackModes[lensId], customBlackLevels[lensId])
                val white = RawWhiteLevelCorrection.resolveWhiteLevelOverride(whiteModes[lensId], customWhiteLevels[lensId])
                if (black != null || white != null) put(lensId, RawPreviewLevelOverrides(black, white))
            }
        }
    }

    private val isShutterSoundEnabled: Boolean
        get() = userPreferencesRepository.current.shutterSoundEnabled
    private val isVibrationEnabled: Boolean
        get() = userPreferencesRepository.current.vibrationEnabled

    private var previewGlSurfaceView by mutableStateOf<CameraGLSurfaceView?>(null)
    var glSurfaceView: CameraGLSurfaceView?
        get() = previewGlSurfaceView
        set(value) {
            if (previewGlSurfaceView === value) return
            previewGlSurfaceView = value
            value?.let { view ->
                val prefs = userPreferencesRepository.current
                val camera = state.value
                val sensorSizeGroup = camera.getCurrentCameraInfo()?.sensorSizeGroup
                view.setPreviewRawChannel(cameraController.previewRawChannel)
                view.setEnginePreview(
                    currentEnginePreviewSettings.value
                )
                view.setYuvEnginePreview(
                    yuvEnginePreviewPlan
                )
                view.setAdaptivePreviewSettings(
                    prefs.resolveRawAdaptivePreviewSettings(camera.currentCameraId, sensorSizeGroup),
                )
            }
        }
    var isEyeFocusBusy by mutableStateOf(false)
        private set
    var isEyeFocusRuntimeAvailable by mutableStateOf(true)
        private set
    private var lastEyeFocusTriggerPoint: Pair<Float, Float>? = null
    private var lastEyeFocusTriggerElapsedMs = 0L

    // 保存当前的 SurfaceTexture 以便切换摄像头时重用
    private var currentSurfaceTexture: SurfaceTexture? = null
    private var cameraScreenResumed = false
    private var cameraNeedsResume = false
    private var cameraOpenInFlight = false
    private var cameraReopenJob: Job? = null
    private var cameraErrorRecoveryJob: Job? = null

    // 用于处理音量键连续按下的时间戳，防止抖动和过快响应
    private var lastVolumeKeyEventTime = 0L
    private val VOLUME_KEY_DEBOUNCE_TIME = 200L // 毫秒

    private var hasAppliedDefaultFocalLength = false

    val captureProcessingState = CaptureProcessingQueue.state
    private val _capturedThumbnail = MutableStateFlow<CapturedThumbnail?>(null)
    val capturedThumbnail = _capturedThumbnail.asStateFlow()
    private val pendingCaptureSettings = java.util.concurrent.ConcurrentHashMap<Long, CaptureSettingsSnapshot>()
    private var multipleExposureMetadata: MediaMetadata? = null
    var multipleExposureState by mutableStateOf(MultipleExposureSessionState())
        private set

    private var burstSettings: CaptureSettingsSnapshot? = null
    private var livePhotoIndicatorJob: Job? = null
    private var burstPhotoId: String? = null
    var burstImageCount by mutableStateOf(0)
        private set

    var showGhostPermissions by mutableStateOf(false)

    var showEnhancedStabilizationUnavailableDialog by mutableStateOf(false)
        private set

    init {
        com.hinnka.mycamera.camera.DeviceCapabilityProfile.registerTrimMemoryListener(zslTrimListener)
        nightSightPipeline.startGyroMonitoring()
        viewModelScope.launch(Dispatchers.Main) {
            horizonLockStabilizer.state.collect { hlState ->
                glSurfaceView?.setHorizonLockState(hlState)
            }
        }
        viewModelScope.launch {
            userPreferencesRepository.flow { it.saveLocation }.collect { applyLocationTracking(it) }
        }
        cameraController.onEnhancedStabilizationUnavailable = { fallback ->
            viewModelScope.launch(Dispatchers.Main.immediate) {
                showEnhancedStabilizationUnavailableDialog = true
                when (fallback) {
                    is EnhancedStabilizationFallback.Video -> {
                        val resolvedConfig = cameraController.state.value.videoConfig
                        userPreferencesRepository.update {
                            videoStabilizationMode = fallback.mode
                            videoResolution = resolvedConfig.resolution
                            videoFps = resolvedConfig.fps
                        }
                    }

                    EnhancedStabilizationFallback.PhotoPreview -> {
                        userPreferencesRepository.update { photoPreviewStabilizationEnabled = false }
                    }
                }
            }
        }
        previewEyeFocusProcessor.onBusyStateChanged = { busy ->
            viewModelScope.launch(Dispatchers.Main.immediate) {
                isEyeFocusBusy = busy
                glSurfaceView?.setEyeFocusBusy(busy)
            }
        }
        previewEyeFocusProcessor.onFrameProcessed = { timing ->
            viewModelScope.launch(Dispatchers.Main.immediate) {
                glSurfaceView?.updateEyeFocusTiming(timing)
            }
        }
        previewEyeFocusProcessor.onEyeTarget = { target ->
            viewModelScope.launch(Dispatchers.Main.immediate) {
                handleEyeFocusTarget(target)
            }
        }
        previewEyeFocusProcessor.onTargetLost = {
            viewModelScope.launch(Dispatchers.Main.immediate) {
                resetEyeFocusTracking(cancelCameraFocus = true, reason = "target_lost")
            }
        }
        previewEyeFocusProcessor.onInitializationError = { error ->
            viewModelScope.launch(Dispatchers.Main.immediate) {
                isEyeFocusRuntimeAvailable = false
                resetEyeFocusTracking(cancelCameraFocus = true, reason = "initialization_failed")
                userPreferencesRepository.update { eyeFocusEnabled = false }
                PLog.e(TAG, "Human eye autofocus is unavailable", error)
            }
        }
        previewEyeFocusProcessor.onError = { error ->
            PLog.e(TAG, "Human eye autofocus inference failed", error)
        }
        viewModelScope.launch {
            userPreferencesRepository.flow { it.eyeFocusEnabled }.collect { enabled ->
                if (enabled && isEyeFocusRuntimeAvailable) {
                    previewEyeFocusProcessor.prewarm()
                } else if (!enabled) {
                    previewEyeFocusProcessor.resetTracking()
                    resetEyeFocusTracking(cancelCameraFocus = true, reason = "disabled")
                }
            }
        }
        cameraController.initialize()
        viewModelScope.launch {
            cameraController.state.collect { cameraState ->
                if (cameraState.isPreviewActive) {
                    cameraOpenInFlight = false
                }
                if (
                    cameraState.focusPointSource == FocusPointSource.EYE &&
                    (
                        !cameraState.isPreviewActive ||
                            !cameraState.isAutoFocus ||
                            cameraState.isHyperfocalFocusEnabled
                    )
                ) {
                    previewEyeFocusProcessor.resetTracking()
                    resetEyeFocusTracking(cancelCameraFocus = true, reason = "camera_state_changed")
                }
            }
        }
        cameraController.onImageCaptured = { image, captureInfo, _, _, _ ->
            val photoId = burstPhotoId
            val settings = burstSettings
            if (photoId == null || settings == null) {
                image.close()
            } else {
                burstImageCount++
                contentRepository.recordLutCapture(settings.lutId)
                CaptureProcessingQueue.enqueue(listOf(image)) {
                    val context = getApplication<Application>()
                    if (GalleryManager.loadMetadata(context, photoId) == null) {
                        prepareBurst(context, photoId, image, captureInfo, settings)
                    }
                    withContext(Dispatchers.IO) {
                        GalleryManager.saveBurstPhoto(
                            context, photoId, image, settings.preferences.autoSaveAfterCapture,
                            contentRepository.photoProcessor, settings.preferences.photoQuality,
                        )
                    }
                    _imageSavedEvent.emit(photoId)
                }
            }
        }
        cameraController.onPhotoCaptureCompleted = { id, captureInfo ->
            pendingCaptureSettings[id]?.let { settings ->
                viewModelScope.launch {
                    try {
                        val metadata = buildPhotoMetadata(
                            width = captureInfo.imageWidth,
                            height = captureInfo.imageHeight,
                            captureInfo = captureInfo,
                            settings = settings,
                        )
                        if (!settings.multipleExposure && !settings.processingFinished) {
                            GalleryManager.registerProcessingPhoto(
                                getApplication(), settings.photoId, metadata, settings.displayThumbnail
                            )
                        }
                        settings.captureCompleted = true
                        publishCapturedThumbnail(settings)
                        settings.galleryRegistration.complete(Unit)
                        _captureCompletedEvent.emit(metadata)
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        settings.galleryRegistration.completeExceptionally(e)
                        PLog.e(TAG, "Failed to register captured photo ${settings.photoId}", e)
                    }
                }.invokeOnCompletion { error ->
                    // A queued capture must also finish if the camera owner is cleared before registration starts.
                    if (error != null) settings.galleryRegistration.completeExceptionally(error)
                }
            }
        }
        cameraController.onPhotoCaptureReady = { photo ->
            val settings = pendingCaptureSettings.remove(photo.id)
            if (settings == null) {
                photo.frames.forEach { it.image.close() }
            } else {
                // 每次完成的拍摄仅计一次，HDR / 多帧合成不按输入帧数累加。
                contentRepository.recordLutCapture(settings.lutId)
                val shotSettings = settings
                shotSettings.state = photo.state
                photo.livePhotoCapture?.let { capture ->
                    val primaryFrame = photo.frames.firstOrNull { frame ->
                        val role = frame.frameMetadata?.multiFrameCaptureRole
                            ?: (frame.captureResult?.request?.operationTag as? MultiFrameCaptureRole)
                        role == null || role == MultiFrameCaptureRole.BASE
                    } ?: photo.frames.first()
                    shotSettings.livePhotoVideo = CompletableDeferred<Pair<File, Long>?>().also { deferred ->
                        livePhotoRecorder.recordVideo(
                            capture,
                            (photo.rawZslAnchorTimestampNs ?: primaryFrame.image.timestamp) / 1_000L,
                        ) { file, timestamp ->
                            deferred.complete(if (file.name == "error") null else file to timestamp)
                        }
                    }
                }
                CaptureProcessingQueue.enqueue(photo.frames.map { it.image }) {
                    try {
                        shotSettings.galleryRegistration.await()
                        processCapturedPhoto(photo, shotSettings)
                    } finally {
                        GalleryManager.finishProcessingPhoto(
                            getApplication(), shotSettings.photoId, shotSettings.savedPhotoId != null
                        )
                        // A failed photo preparation must not orphan its already-recorded video.
                        withContext(Dispatchers.IO) {
                            shotSettings.livePhotoVideo?.await()?.first?.delete()
                        }
                        shotSettings.processingFinished = true
                        publishCapturedThumbnail(shotSettings)
                    }
                }
            }
        }
        cameraController.onPhotoCaptureFailed = { id ->
            virtualNdCapture.reset()
            pendingCaptureSettings.remove(id)?.let { settings ->
                settings.processingFinished = true
                publishCapturedThumbnail(settings)
                viewModelScope.launch {
                    GalleryManager.finishProcessingPhoto(getApplication(), settings.photoId, false)
                }
            }
        }
        cameraController.onVideoSaved = { uri ->
            if (uri != null) {
                viewModelScope.launch {
                    val mediaId = GalleryManager.recordVideoCapture(getApplication(), uri)
                    if (mediaId != null) {
                        _imageSavedEvent.emit(mediaId)
                    }
                }
            }
        }

        cameraController.onUltraHighResolutionFailure = { exhausted ->
            viewModelScope.launch { _ultraHighResolutionFailureEvent.emit(exhausted) }
        }
        cameraController.onRawPreviewFallback = {
            userPreferencesRepository.updateAsync {
                if (rawPreviewStream == RawPreviewStream.RAW) rawPreviewStream = RawPreviewStream.YUV
            }
        }
        cameraController.onCameraError = { code, message, canRetry ->
            // 只记录错误日志，不在这里重试打开相机
            // 相机恢复应该由 CameraScreen 的 ON_RESUME 生命周期事件处理
            // 这样可以避免在相机被其他应用占用时的无限重试循环
            PLog.d(TAG, "onCameraError: code=$code, message=$message, canRetry=$canRetry")
            cameraOpenInFlight = false
            scheduleCameraListRefreshAfterError(code)
            resetExposureCompensationForCameraRestart()
            burstImageCount = 0
        }

        // 关闭快门声音时立即停止正在播放的连拍声
        syncPreference({ it.shutterSoundEnabled }) { enabled -> if (!enabled) shutterSoundPlayer.stopBurst() }
        syncPreference({ it.multipleExposureCount }) { count ->
            multipleExposureState = multipleExposureState.copy(targetCount = count)
        }
        // 设置项 -> 相机控制器
        syncPreference({ it.mirrorFrontCamera }, cameraController::setMirrorFrontCameraEnabled)
        syncPreference({ it.showGrid to it.gridStyle }) { (visible, style) ->
            cameraController.setGridOverlay(visible, style)
        }
        syncPreference({ it.nrLevel }) { level ->
            if (cameraController.state.value.nrLevel != level) cameraController.setNRLevel(level)
        }
        syncPreference({ it.edgeLevel }, cameraController::setEdgeLevel)
        syncPreference({ it.rawMinShutterSpeedNs }) { value ->
            if (cameraController.state.value.rawMinShutterSpeedNs != value) {
                cameraController.setRawMinShutterSpeedNs(value)
            }
        }
        syncPreference({ it.applyUltraHDR }, cameraController::setApplyUltraHDR)
        syncPreference({ it.rawCaptureFormat }, cameraController::setRawCaptureFormat)
        syncPreference({ it.photoPreviewResolutions }, cameraController::setPhotoPreviewResolutions)
        syncPreference({ it.photoCaptureResolutions }, cameraController::setPhotoCaptureResolutions)
        syncPreference({ it.rawPreviewStream }, cameraController::setRawPreviewStream)
        syncPreference({ it.rawLensShadingCorrectionEnabled }, cameraController::setRawPreviewLensShadingCorrectionEnabled)
        syncPreference({ it.useP010 }, cameraController::setUseP010)
        syncPreference({ it.useP3ColorSpace }, cameraController::setUseP3ColorSpace)
        syncPreference({ it.videoAudioInputId }, cameraController::setVideoAudioInputId)
        syncPreference({ it.videoTorchEnabled }, cameraController::setVideoTorchEnabled)
        syncPreference({ it.videoLensLockEnabled }, cameraController::setVideoLensLockEnabled)
        syncPreference({ it.videoWhiteBalanceLockEnabled }, cameraController::setVideoWhiteBalanceLockEnabled)

        // 监听快门声音文件和软件处理设置
        viewModelScope.launch {
            var firstPreferencesLogged = false
            val preferenceCollectStart = SystemClock.elapsedRealtime()
            userPreferencesRepository.userPreferences.collect {
                if (!firstPreferencesLogged) {
                    firstPreferencesLogged = true

                    StartupTrace.mark(
                        "CameraViewModel.userPreferences first collect",
                        "costMs=${SystemClock.elapsedRealtime() - preferenceCollectStart}"
                    )
                }
                shutterSoundPlayer.configure(
                    it.shutterSoundFileName,
                    it.burstSoundFileName,
                )
                val currentCameraState = cameraController.state.value
                if (currentCameraState.vendorCaptureSettingsByLens != it.vendorCaptureSettingsByLens) {
                    cameraController.setVendorCaptureSettingsByLens(it.vendorCaptureSettingsByLens)
                }
                if (currentCameraState.customVendorKeySettings != it.customVendorKeySettings) {
                    cameraController.setCustomVendorKeySettings(it.customVendorKeySettings)
                }
                // 同步 RAW 设置到相机控制器
                if (currentCameraState.rawCfaCorrectionModes != it.rawCfaCorrectionModes) {
                    cameraController.setRawCfaCorrectionModes(it.rawCfaCorrectionModes)
                }
                val multipleExposureEnabled = it.useMultipleExposure
                val effectiveUseRaw = it.useRaw && !multipleExposureEnabled
                val effectiveUseJpgMax = it.effectiveUseJpgMax
                val effectiveUseRawMax =
                    it.useRawMax && effectiveUseRaw && !multipleExposureEnabled
                val effectiveMultiFrameOutputScale = resolveMultiFrameOutputScale(
                    useJpgMax = effectiveUseJpgMax,
                    useRawMax = effectiveUseRawMax,
                    rawMaxOutputScale = it.rawMaxOutputScale,
                    jpgMultiFrameDenoiseOutputScale = it.jpgMultiFrameDenoiseOutputScale,
                )
                val effectiveRawRenderingEngine = resolveCaptureRawRenderingEngine(it)
                if (effectiveRawRenderingEngine != it.rawRenderingEngine) {
                    viewModelScope.launch {
                        userPreferencesRepository.update { rawRenderingEngine = effectiveRawRenderingEngine }
                    }
                }
                if (currentCameraState.useMultipleExposure != multipleExposureEnabled) {
                    cameraController.setUseMultipleExposure(multipleExposureEnabled)
                }
                if (currentCameraState.useRaw != effectiveUseRaw) {
                    cameraController.setUseRaw(effectiveUseRaw)
                }
                if (currentCameraState.multiFrameOutputScale != effectiveMultiFrameOutputScale) {
                    cameraController.setMultiFrameOutputScale(effectiveMultiFrameOutputScale)
                }
                if (
                    currentCameraState.jpgMultiFrameDenoiseFrameCount !=
                    it.jpgMultiFrameDenoiseFrameCount
                ) {
                    cameraController.setJpgMultiFrameDenoiseFrameCount(
                        it.jpgMultiFrameDenoiseFrameCount
                    )
                }
                cameraController.setRawTuningFrameCounts(it.rawTuningConfiguration)
                if (currentCameraState.useJpgMaxHdrComposition != it.useJpgMaxHdrComposition) {
                    cameraController.setUseJpgMaxHdrComposition(it.useJpgMaxHdrComposition)
                }
                if (
                    currentCameraState.hdrPlusBracketExposureEnabled !=
                    it.hdrPlusBracketExposureEnabled
                ) {
                    cameraController.setHdrPlusBracketExposureEnabled(
                        it.hdrPlusBracketExposureEnabled
                    )
                }
                if (currentCameraState.hdrPlusLongFrameExposureEv != it.hdrPlusLongFrameExposureEv) {
                    cameraController.setHdrPlusLongFrameExposureEv(it.hdrPlusLongFrameExposureEv)
                }
                if (currentCameraState.hdrPlusShortFrameExposureEv != it.hdrPlusShortFrameExposureEv) {
                    cameraController.setHdrPlusShortFrameExposureEv(it.hdrPlusShortFrameExposureEv)
                }
                if (multipleExposureEnabled && (it.useRaw || it.useJpgMax || it.useRawMax)) {
                    viewModelScope.launch {
                        userPreferencesRepository.update {
                            useRaw = false
                            useJpgMax = false
                            useRawMax = false
                        }
                    }
                }
                if (it.useLivePhoto && effectiveUseJpgMax) {
                    viewModelScope.launch {
                        userPreferencesRepository.update { useLivePhoto = false }
                    }
                }
                if (cameraController.state.value.meteringMode != it.meteringMode) {
                    cameraController.setMeteringMode(it.meteringMode)
                }
                cameraController.setVideoPipelineSettings(it.videoPipelineSettings)
                if (cameraController.state.value.captureMode != it.captureMode) {
                    applyPreferredCaptureMode(it)
                }
                cameraController.setVideoResolution(it.videoResolution)
                cameraController.setVideoFps(it.videoFps)
                cameraController.setVideoAspectRatio(it.videoAspectRatio)
                cameraController.setVideoLogProfile(it.videoLogProfile)
                cameraController.setVideoLogLutMode(it.videoLogLutMode)
                cameraController.setVideoBitrate(it.videoBitrate)
                cameraController.setVideoRecordingPath(it.videoRecordingPath, it.videoRecordingTreeUri)
                cameraController.setVideoEnhancedStabilizationStrength(
                    it.videoEnhancedStabilizationStrength
                )
                cameraController.setVideoEnhancedStabilizationLookahead(
                    it.videoEnhancedStabilizationLookahead
                )
                cameraController.setExternalLensStabilizationConfig(
                    it.externalLensStabilizationConfig
                )
                cameraController.setPhotoPreviewStabilizationEnabled(
                    it.photoPreviewStabilizationEnabled
                )
                cameraController.setVideoCodec(it.videoCodec)
                multipleExposureState = multipleExposureState.copy(enabled = it.useMultipleExposure)
                // 同步 Live Photo 设置到相机控制器
                cameraController.setUseLivePhoto(shouldEnableLivePhoto(it))
            }
        }

        // 设置快门音效和震动回调
        cameraController.onPlayShutterSound = {
            if (isShutterSoundEnabled) {
                shutterSoundPlayer.play()
            }
            if (isVibrationEnabled) {
                vibrationHelper.vibrate()
            }
        }
        cameraController.onFacesDetected = { faces, activeW, activeH ->
            val info = state.value.getCurrentCameraInfo()
            val orientation = info?.sensorOrientation ?: 90
            val mirror = info?.lensFacing == android.hardware.camera2.CameraCharacteristics.LENS_FACING_FRONT
            subjectAwareLightingEngine.updateFromHardwareFaces(faces, activeW, activeH, orientation, mirror)
        }

        // 订阅 ContentRepository 的 StateFlow，结合用户自定义排序
        viewModelScope.launch {
            contentRepository.availableLuts.combine(
                userPreferencesRepository.userPreferences.map { it.filterOrder }
            ) { luts, order ->
                sortLutsByUserOrder(luts, order)
            }.collect { sortedLuts ->
                availableLutList = sortedLuts
            }
        }

        viewModelScope.launch {
            contentRepository.availableDcps.collect { dcps ->
                availableDcps = dcps.sortedBy { it.getName() }
            }
        }

        viewModelScope.launch {
            contentRepository.availableRawNoiseProfiles.collect { profiles ->
                availableRawNoiseProfiles = profiles
            }
        }

        viewModelScope.launch {
            contentRepository.availableRawTuningProfiles.collect { profiles ->
                availableRawTuningProfiles = profiles
            }
        }

        viewModelScope.launch {
            contentRepository.availableFrames.combine(
                userPreferencesRepository.userPreferences.map { it.frameOrder }
            ) { frames, order ->
                if (order.isEmpty()) {
                    frames
                } else {
                    val orderMap = order.withIndex().associate { it.value to it.index }
                    frames.sortedBy { orderMap[it.id] ?: Int.MAX_VALUE }
                }
            }.collect { sortedFrames ->
                availableFrameList = sortedFrames
            }
        }

        viewModelScope.launch {
            combine(
                userPreferencesRepository.userPreferences,
                state.map { it.isRawCaptureEnabled }.distinctUntilChanged(),
            ) { prefs, rawCaptureEnabled -> prefs to rawCaptureEnabled }.collectLatest { (prefs, rawCaptureEnabled) ->
                currentBaselineLutConfig = withContext(Dispatchers.IO) {
                    resolvePreviewBaselineLut(prefs, rawCaptureEnabled)
                }
            }
        }

        viewModelScope.launch {
            var lastAdaptiveMeteringEnabled: Boolean? = null
            combine(
                userPreferencesRepository.userPreferences,
                state.map { camera ->
                    camera.currentCameraId to camera.getCurrentCameraInfo()?.sensorSizeGroup
                }.distinctUntilChanged(),
            ) { prefs, (cameraId, sensorGroup) ->
                prefs.resolveRawAdaptivePreviewSettings(cameraId, sensorGroup)
            }
                .distinctUntilChanged()
                .collect { settings ->
                    val adaptiveMeteringEnabled = settings.mode.generatesProfileGainTableMap
                    if (lastAdaptiveMeteringEnabled != adaptiveMeteringEnabled) {
                        lastAdaptiveMeteringEnabled = adaptiveMeteringEnabled
                        cameraController.setRawAdaptiveMeteringEnabled(adaptiveMeteringEnabled)
                    }
                    glSurfaceView?.setAdaptivePreviewSettings(settings)
                }
        }

        viewModelScope.launch {
            combine(
                userPreferencesRepository.userPreferences,
                contentRepository.availableDcps,
                state.map { camera ->
                    Pair(
                        Triple(
                            camera.currentCameraId to camera.getCurrentCameraInfo()?.sensorSizeGroup,
                            camera.isRawMaxEnabled,
                            camera.isProfessionalMode,
                        ),
                        camera.captureMode,
                    )
                }.distinctUntilChanged(),
                combine(
                    com.hinnka.mycamera.camera.UniversalNightModePlanner.config.map { it.enabled }.distinctUntilChanged(),
                    com.hinnka.mycamera.camera.ProPhotoControlsStore.state.map { it.allowCustomEngineInPhoto }.distinctUntilChanged(),
                ) { nightOn, photoEngines -> nightOn to photoEngines },
            ) { prefs, dcps, (modeState, _), _ ->
                val (lens, isLinearRawCapture, _) = modeState
                val (lensId, sensorSizeGroup) = lens
                val settings = if (prefs.phantomMode) null else {
                    val film = resolveRawSpectralFilmSettings(prefs)
                    val engine = resolveCaptureRawRenderingEngine(prefs)
                    val tone = resolveCaptureRawToneMappingParameters(prefs, lensId, sensorSizeGroup)
                    val effectiveProfileId = DcpManager.resolveEffectiveProfileId(
                        selectedProfileId = prefs.rawDcpId,
                        toneMappingParameters = tone,
                    )
                    val effectiveCalibrationId = prefs.rawCalibrationDcpIdForLens(lensId)
                    RawEnginePreviewSettings(
                        engine = engine,
                        dcp = dcps.firstOrNull { it.id == effectiveProfileId }
                            ?.takeIf { engine == RawRenderingEngine.Standard },
                        calibrationDcp = dcps.firstOrNull { it.id == effectiveCalibrationId }
                            ?.takeIf { engine == RawRenderingEngine.Standard },
                        exposureEv = prefs.rawExposureCompensation,
                        tone = tone,
                        hncsFilmCurve = prefs.rawHncsFilmCurveMode,
                        filmStock = requireNotNull(film.stock), filmPrint = requireNotNull(film.print), filmTuning = film.tuning,
                        fotufilmDocument = resolveRawFotufilmDocument(prefs)
                            ?.takeIf { engine == RawRenderingEngine.Fotufilm },
                        adjustments = RawEnginePreviewAdjustments(
                            highlights = prefs.rawHighlightsAdjustment,
                            shadows = prefs.rawShadowsAdjustment,
                            blacks = prefs.rawBlackPointCorrection,
                            whites = prefs.rawWhitePointCorrection,
                        ),
                        isLinearRawCapture = isLinearRawCapture,
                    )
                }
                lensId to settings
            }.onEach { (_, settings) -> _currentEnginePreviewSettings.value = settings }
                .map { (lensId, settings) ->
                    lensId to settings?.copy(adjustments = RawEnginePreviewAdjustments.NEUTRAL, isLinearRawCapture = false)
                }
                .distinctUntilChanged()
                .collectLatest { (lensId, selection) ->
                    updateYuvEnginePreviewPlan(null)
                    if (selection == null) return@collectLatest
                    cameraController.yuvEnginePreviewSession.collectLatest { session ->
                        updateYuvEnginePreviewPlan(null)
                        if (session?.lensId == lensId) resolveYuvEnginePreviewPlan(selection, session)
                    }
                }
        }

        // 加载用户偏好设置
        viewModelScope.launch {
            val prefs = userPreferencesRepository.userPreferences.firstOrNull()
            if (prefs != null) {
                cameraController.setRawCaptureFormat(prefs.rawCaptureFormat)
                cameraController.setPhotoPreviewResolutions(prefs.photoPreviewResolutions)
                cameraController.setPhotoCaptureResolutions(prefs.photoCaptureResolutions)
                cameraController.setRawPreviewStream(prefs.rawPreviewStream)
                cameraController.setRawPreviewLensShadingCorrectionEnabled(prefs.rawLensShadingCorrectionEnabled)
                cameraController.setCaptureSettingsRetention(
                    prefs.retainCaptureSettings,
                    prefs.customCaptureSettings,
                )
                // 应用保存的画面比例
                try {
                    val savedAspectRatio = AspectRatio.valueOf(prefs.aspectRatio)
                    cameraController.setAspectRatio(savedAspectRatio)
                } catch (e: IllegalArgumentException) {
                    // 如果保存的值无效，使用默认值
                }
                cameraController.setVideoPipelineSettings(prefs.videoPipelineSettings)
                applyPreferredCaptureMode(prefs)
                cameraController.setVideoResolution(prefs.videoResolution)
                cameraController.setVideoFps(prefs.videoFps)
                cameraController.setVideoAspectRatio(prefs.videoAspectRatio)
                cameraController.setVideoLogProfile(prefs.videoLogProfile)
                cameraController.setVideoLogLutMode(prefs.videoLogLutMode)
                cameraController.setVideoBitrate(prefs.videoBitrate)
                cameraController.setVideoAudioInputId(userPreferencesRepository.latest().videoAudioInputId)
                cameraController.setVideoRecordingPath(prefs.videoRecordingPath, prefs.videoRecordingTreeUri)
                cameraController.setVideoEnhancedStabilizationStrength(
                    prefs.videoEnhancedStabilizationStrength
                )
                cameraController.setVideoEnhancedStabilizationLookahead(
                    prefs.videoEnhancedStabilizationLookahead
                )
                cameraController.setExternalLensStabilizationConfig(
                    prefs.externalLensStabilizationConfig
                )
                cameraController.setVideoTorchEnabled(userPreferencesRepository.latest().videoTorchEnabled)
                cameraController.setVideoLensLockEnabled(userPreferencesRepository.latest().videoLensLockEnabled)
                cameraController.setVideoWhiteBalanceLockEnabled(
                    userPreferencesRepository.latest().videoWhiteBalanceLockEnabled
                )
                cameraController.setVideoCodec(prefs.videoCodec)
                cameraController.setMeteringMode(prefs.meteringMode)

                // 根据启动时的拍摄模式应用照片 LUT 或独立的视频 LUT。
                resolveLookForMode(prefs, prefs.captureMode)?.let(::applyLut)

                // 应用保存的边框配置
                if (prefs.frameId != null) {
                    currentFrameId = prefs.frameId
                }

                cameraController.setUseMultipleExposure(prefs.useMultipleExposure)
                cameraController.setRawCfaCorrectionModes(prefs.rawCfaCorrectionModes)
                cameraController.setRawPreviewLevelOverrides(resolveRawPreviewLevelOverrides(prefs))
                cameraController.setMultiFrameOutputScale(
                    resolveMultiFrameOutputScale(
                        useJpgMax = prefs.effectiveUseJpgMax,
                        useRawMax = prefs.useRawMax && prefs.useRaw &&
                            !prefs.useMultipleExposure,
                        rawMaxOutputScale = prefs.rawMaxOutputScale,
                        jpgMultiFrameDenoiseOutputScale = prefs.jpgMultiFrameDenoiseOutputScale,
                    )
                )
                cameraController.setJpgMultiFrameDenoiseFrameCount(
                    prefs.jpgMultiFrameDenoiseFrameCount
                )
                cameraController.setRawTuningFrameCounts(prefs.rawTuningConfiguration)
                cameraController.setUseJpgMaxHdrComposition(prefs.useJpgMaxHdrComposition)
                cameraController.setHdrPlusBracketExposureEnabled(
                    prefs.hdrPlusBracketExposureEnabled
                )
                cameraController.setHdrPlusLongFrameExposureEv(prefs.hdrPlusLongFrameExposureEv)
                cameraController.setHdrPlusShortFrameExposureEv(prefs.hdrPlusShortFrameExposureEv)
                cameraController.setUseLivePhoto(shouldEnableLivePhoto(prefs))
            } else {
                // 如果没有任何偏好设置，使用配置文件中的默认 LUT（第一个）
                val defaultLut = availableLutList.firstOrNull { it.isDefault }
                defaultLut?.let { applyLut(CameraLookSelection(it.id)) }
            }

            syncPreference(::resolveRawPreviewLevelOverrides, cameraController::setRawPreviewLevelOverrides)
            _isInitialized.value = true
            StartupTrace.mark("CameraViewModel.isInitialized set to true")
        }

        // 监听相机状态，用于同步预览渲染参数
        viewModelScope.launch {
            state.collect { currentState ->
                if (currentState.captureMode == CaptureMode.VIDEO) {
                    validateAndCancelNonMatchingVideoLut(currentState.videoConfig.logProfile)
                }
                glSurfaceView?.let { view ->
                    view.setVideoLogProfile(currentState.videoConfig.logProfile)
                    view.setAutoFocus(currentState.isAutoFocus)
                }
            }
        }

        StartupTrace.mark("CameraViewModel.init end")
    }

    fun dismissEnhancedStabilizationUnavailableDialog() {
        showEnhancedStabilizationUnavailableDialog = false
    }

    fun getAvailableRawLutList(context: Context, logCurve: TransferCurve): List<String> {
        try {
            val files = logCurve.rawFolder?.let { context.assets.list(it) }
            return files?.filter { it.endsWith(".plut") }?.toList() ?: emptyList()
        } catch (e: Exception) {
            PLog.e(TAG, "Failed to list raw luts", e)
        }
        return emptyList()
    }

    fun setRawDcpId(dcpId: String?) {
        viewModelScope.launch {
            applyCameraFeatureUpdate(
                CameraFeatureUpdate(
                    rawDcpId = SettingValue(dcpId),
                    rawProfileToneMapMode = dcpId?.let {
                        SettingValue(RawProfileToneMapMode.Profile)
                    },
                )
            )
        }
    }

    fun setRawDcpIdsByLens(rawDcpIdsByLens: Map<String, String?>) {
        viewModelScope.launch {
            applyCameraFeatureUpdate(
                CameraFeatureUpdate(
                    rawDcpIdsByLens = SettingValue(rawDcpIdsByLens),
                    rawProfileToneMapMode = if (rawDcpIdsByLens.values.any { it != null }) {
                        SettingValue(RawProfileToneMapMode.Profile)
                    } else {
                        null
                    },
                )
            )
        }
    }

    fun setRawCalibrationDcpId(dcpId: String?) {
        viewModelScope.launch {
            applyCameraFeatureUpdate(
                CameraFeatureUpdate(
                    rawCalibrationDcpId = SettingValue(dcpId),
                )
            )
        }
    }

    fun setRawCalibrationDcpIdsByLens(rawCalibrationDcpIdsByLens: Map<String, String?>) {
        viewModelScope.launch {
            applyCameraFeatureUpdate(
                CameraFeatureUpdate(
                    rawCalibrationDcpIdsByLens = SettingValue(rawCalibrationDcpIdsByLens),
                )
            )
        }
    }

    fun setRawHncsFilmCurveMode(mode: HncsFilmCurveMode) {
        viewModelScope.launch {
            applyCameraFeatureUpdate(
                CameraFeatureUpdate(rawHncsFilmCurveMode = SettingValue(mode))
            )
        }
    }

    fun setRawBaselineLutId(lutId: String?) {
        viewModelScope.launch {
            applyCameraFeatureUpdate(
                CameraFeatureUpdate(rawBaselineLutId = SettingValue(lutId))
            )
        }
    }
    fun setRawColorEngine(engine: RawRenderingEngine) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val sig = com.hinnka.mycamera.camera.EngineSignatureStore.get(app, engine)
            if (sig.saved) {
                val activeSlot = com.hinnka.mycamera.camera.PerLensTuningStore.classifySlot(
                    state.value.getCurrentCameraInfo()?.focalLength35mmEquivalent ?: 26f
                )
                val cur = com.hinnka.mycamera.camera.PerLensTuningStore.load(app, activeSlot)
                com.hinnka.mycamera.camera.PerLensTuningStore.save(
                    app,
                    activeSlot,
                    cur.copy(sharpening = sig.sharpness, warmth = sig.warmth),
                )
            }
            val prefs = userPreferencesRepository.userPreferences.first()
            applyCameraFeatureUpdate(
                CameraFeatureUpdate(
                    rawRenderingEngine = SettingValue(engine),
                    rawSpectralFilmStock = if (engine == RawRenderingEngine.Spektrafilm && prefs.rawSpectralFilmStock == null) {
                        SettingValue("kodak_portra_400")
                    } else {
                        null
                    },
                    rawSpectralFilmPrint = if (engine == RawRenderingEngine.Spektrafilm && prefs.rawSpectralFilmPrint == null) {
                        SettingValue("kodak_portra_endura")
                    } else {
                        null
                    },
                    rawFotufilmDocument = if (
                        engine == RawRenderingEngine.Fotufilm &&
                        FotufilmDocumentStorage.decode(prefs.rawFotufilmDocument, "preferences") == null
                    ) {
                        SettingValue(FotufilmDocumentStorage.defaultDocument())
                    } else {
                        null
                    }
                )
            )
        }
    }
    fun setRawSpectralFilmStock(stock: String?) {
        viewModelScope.launch {
            applyCameraFeatureUpdate(
                CameraFeatureUpdate(rawSpectralFilmStock = SettingValue(stock))
            )
        }
    }
    fun setRawSpectralFilmPrint(print: String?) {
        viewModelScope.launch {
            applyCameraFeatureUpdate(
                CameraFeatureUpdate(rawSpectralFilmPrint = SettingValue(print))
            )
        }
    }
    fun setRawFotufilmDocument(document: FotufilmDocument?) {
        viewModelScope.launch {
            applyCameraFeatureUpdate(
                CameraFeatureUpdate(rawFotufilmDocument = SettingValue(document))
            )
        }
    }
    fun setRawSpectralFilmSelection(selection: SpectralFilmSelection?) {
        viewModelScope.launch {
            applyCameraFeatureUpdate(
                CameraFeatureUpdate(
                    rawSpectralFilmStock = SettingValue(selection?.id),
                    rawSpectralFilmTuning = selection?.normalized(),
                )
            )
        }
    }

    fun setRawDngMetadataCorrections(
        cameraId: String,
        corrections: IszRawDngMetadataCorrections
    ) {
        viewModelScope.launch {
            userPreferencesRepository.update { putRawDngMetadataCorrections(cameraId, corrections) }
        }
    }
    fun setRawBlackLevelMode(mode: String) {
        val cameraId = state.value.currentCameraId
        viewModelScope.launch {
            userPreferencesRepository.update { rawBlackLevelModes = rawBlackLevelModes + (cameraId to mode) }
        }
    }
    fun setRawCustomBlackLevel(value: Float) {
        val cameraId = state.value.currentCameraId
        viewModelScope.launch {
            userPreferencesRepository.update { rawCustomBlackLevels = rawCustomBlackLevels + (cameraId to value) }
        }
    }
    fun setRawWhiteLevelMode(mode: String) {
        val cameraId = state.value.currentCameraId
        viewModelScope.launch {
            userPreferencesRepository.update { rawWhiteLevelModes = rawWhiteLevelModes + (cameraId to mode) }
        }
    }
    fun setRawCustomWhiteLevel(value: Float) {
        val cameraId = state.value.currentCameraId
        viewModelScope.launch {
            userPreferencesRepository.update { rawCustomWhiteLevels = rawCustomWhiteLevels + (cameraId to value) }
        }
    }
    fun setRawCfaCorrectionMode(mode: String) {
        val cameraId = state.value.currentCameraId
        viewModelScope.launch {
            userPreferencesRepository.update { rawCfaCorrectionModes = rawCfaCorrectionModes + (cameraId to mode) }
        }
    }
    fun importRawDcp(uri: Uri, targetRole: DcpRole = DcpRole.PROFILE, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val success = contentRepository.getCustomImportManager().importDcp(uri, targetRole = targetRole) != null
            if (success) {
                contentRepository.refreshCustomContent()
            }
            onComplete(success)
        }
    }

    fun importRawDcps(
        uris: List<Uri>,
        targetRole: DcpRole = DcpRole.PROFILE,
        onComplete: (importedDcps: List<DcpInfo>, failedCount: Int) -> Unit,
    ) {
        viewModelScope.launch {
            val importedIds = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    contentRepository.getCustomImportManager().importDcp(uri, targetRole = targetRole)
                }
            }
            val importedDcps = if (importedIds.isNotEmpty()) {
                contentRepository.refreshCustomContent()
                val dcpById = contentRepository.getAvailableDcps().associateBy { it.id }
                importedIds.mapNotNull { dcpById[it] }
            } else {
                emptyList()
            }
            onComplete(importedDcps, uris.size - importedDcps.size)
        }
    }

    fun deleteRawDcp(dcpId: String, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val success = withContext(Dispatchers.IO) {
                contentRepository.getCustomImportManager().deleteCustomDcp(dcpId)
            }
            if (success) {
                userPreferencesRepository.update {
                    if (rawDcpId == dcpId) rawDcpId = null
                    rawDcpIdsByLens = rawDcpIdsByLens.filterValues { it != dcpId }
                    if (rawCalibrationDcpId == dcpId) rawCalibrationDcpId = null
                    rawCalibrationDcpIdsByLens = rawCalibrationDcpIdsByLens.filterValues { it != dcpId }
                }
                contentRepository.refreshCustomContent()
            }
            onComplete(success)
        }
    }

    fun importRawNoiseProfiles(
        uris: List<Uri>,
        onComplete: (importedProfiles: List<RawNoiseProfileInfo>, failedCount: Int) -> Unit,
    ) {
        viewModelScope.launch {
            val importedIds = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    contentRepository.getCustomImportManager().importRawNoiseProfile(uri)
                }
            }
            val importedProfiles = if (importedIds.isNotEmpty()) {
                contentRepository.refreshCustomContent()
                val profilesById = contentRepository.getAvailableRawNoiseProfiles().associateBy { it.id }
                importedIds.mapNotNull(profilesById::get)
            } else {
                emptyList()
            }
            onComplete(importedProfiles, uris.size - importedProfiles.size)
        }
    }

    fun deleteRawNoiseProfile(profileId: String, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val success = withContext(Dispatchers.IO) {
                contentRepository.getCustomImportManager().deleteCustomRawNoiseProfile(profileId)
            }
            if (success) {
                userPreferencesRepository.update {
                    if (rawNoiseProfileId == profileId) rawNoiseProfileId = RawNoiseProfileManager.DEFAULT_PROFILE_ID
                    rawNoiseProfileIdsByLens = rawNoiseProfileIdsByLens.filterValues { it != profileId }
                }
                contentRepository.refreshCustomContent()
            }
            onComplete(success)
        }
    }

    fun selectRawTuningProfile(profileId: String, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val success = try {
                val configuration = withContext(Dispatchers.IO) {
                    if (profileId == RawTuningProfileManager.DEFAULT_PROFILE_ID) {
                        RawTuningConfiguration.reloadBundled(getApplication<Application>().applicationContext)
                    }
                    contentRepository.rawTuningProfileManager.loadConfiguration(profileId)
                }
                if (configuration != null) {
                    userPreferencesRepository.update { applyRawTuningProfile(profileId, configuration) }
                }
                configuration != null
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                PLog.w(TAG, "Failed to apply RAW tuning profile $profileId", error)
                false
            }
            onComplete(success)
        }
    }

    fun importRawTuningProfiles(
        uris: List<Uri>,
        onComplete: (importedProfiles: List<RawTuningProfileInfo>, failedCount: Int, hasMissingNoiseProfiles: Boolean) -> Unit,
    ) {
        viewModelScope.launch {
            val results = withContext(Dispatchers.IO) {
                val availableNoiseIds = contentRepository.rawNoiseProfileManager
                    .getAvailableProfiles()
                    .mapTo(mutableSetOf()) { it.id }
                uris.mapNotNull { uri ->
                    runCatching {
                        contentRepository.rawTuningProfileManager.importProfile(uri, availableNoiseIds)
                    }.onFailure { error ->
                        PLog.w(TAG, "RAW tuning import failed for $uri", error)
                    }.getOrNull()
                }
            }
            if (results.isNotEmpty()) {
                val latest = results.last()
                userPreferencesRepository.update {
                    applyRawTuningProfile(latest.profile.id, latest.configuration)
                }
                contentRepository.refreshRawTuningProfiles()
            }
            onComplete(
                results.map { it.profile },
                uris.size - results.size,
                results.any { it.hasMissingNoiseProfiles },
            )
        }
    }

    fun renameRawTuningProfile(profileId: String, newName: String, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val success = withContext(Dispatchers.IO) {
                contentRepository.rawTuningProfileManager.renameProfile(profileId, newName)
            }
            if (success) {
                contentRepository.refreshRawTuningProfiles()
            }
            onComplete(success)
        }
    }

    fun deleteRawTuningProfile(profileId: String, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val success = withContext(Dispatchers.IO) {
                contentRepository.rawTuningProfileManager.deleteProfile(profileId)
            }
            if (success) {
                userPreferencesRepository.update {
                    if (rawTuningProfileId == profileId) {
                        RawTuningConfiguration.reloadBundled(getApplication<Application>().applicationContext)
                        resetRawTuning()
                    }
                }
                contentRepository.refreshRawTuningProfiles()
            }
            onComplete(success)
        }
    }

    fun exportRawTuningProfile(profileId: String, outputUri: Uri, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val success = withContext(Dispatchers.IO) {
                runCatching {
                    val prefs = userPreferencesRepository.latest()
                    val document = checkNotNull(
                        contentRepository.rawTuningProfileManager.buildExportJson(
                            profileId = profileId,
                            activeProfileId = prefs.rawTuningProfileId,
                            activeConfiguration = prefs.rawTuningConfiguration,
                        )
                    ) { "RAW tuning profile unavailable for export: $profileId" }
                    checkNotNull(
                        getApplication<Application>().contentResolver.openOutputStream(outputUri, "wt")
                    ).bufferedWriter(Charsets.UTF_8).use { writer ->
                        writer.write(document)
                    }
                    true
                }.onFailure { error ->
                    PLog.w(TAG, "RAW tuning export failed for $profileId", error)
                }.getOrDefault(false)
            }
            onComplete(success)
        }
    }

    /**
     * 打开相机（Camera2 接口）
     */
    fun openCamera(surfaceTexture: SurfaceTexture) {
        PLog.d(TAG, "openCamera")
        if (!cameraScreenResumed) {
            currentSurfaceTexture = surfaceTexture
            PLog.d(TAG, "Deferring camera open while camera screen is paused")
            return
        }
        if (currentSurfaceTexture === surfaceTexture && (state.value.isPreviewActive || cameraOpenInFlight)) {
            PLog.d(
                TAG,
                "openCamera skipped: same SurfaceTexture active=${state.value.isPreviewActive}, inFlight=$cameraOpenInFlight"
            )
            return
        }
        currentSurfaceTexture = surfaceTexture
        requestCameraOpen(surfaceTexture)
    }

    private fun requestCameraOpen(
        surfaceTexture: SurfaceTexture,
        preserveVideoRecording: Boolean = false,
    ) {
        if (!cameraScreenResumed) return
        cameraReopenJob?.cancel()
        cameraOpenInFlight = true
        cameraReopenJob = viewModelScope.launch {
            isInitialized.first { it }
            if (!cameraScreenResumed || currentSurfaceTexture !== surfaceTexture) return@launch
            syncVendorCaptureSettingsToController()
            cameraNeedsResume = false
            cameraController.openCamera(
                surfaceTexture = surfaceTexture,
                preserveVideoRecording = preserveVideoRecording,
            )
        }
    }

    suspend fun prepareCamera(): Boolean {
        if (!cameraController.prepareCameras()) return false
        if (!hasAppliedDefaultFocalLength) {
            if (cameraController.state.value.captureMode == CaptureMode.PORTRAIT) {
                syncVisibleZoomRatio()
            } else {
                val defaultFocalLength = userPreferencesRepository.latest().defaultFocalLength
                if (defaultFocalLength != 0f) {
                    applyStartupDefaultFocalLength(defaultFocalLength)
                }
            }
            hasAppliedDefaultFocalLength = true
        }
        return cameraController.preparePreviewSize()
    }

    /**
     * 关闭相机
     */
    fun closeCamera(surfaceTexture: SurfaceTexture? = null) {
        if (surfaceTexture != null && currentSurfaceTexture !== surfaceTexture) {
            PLog.d(
                TAG,
                "closeCamera skipped: stale SurfaceTexture destroyed=" +
                        "${System.identityHashCode(surfaceTexture)}, current=" +
                        "${currentSurfaceTexture?.let { System.identityHashCode(it) }}"
            )
            return
        }
        cameraReopenJob?.cancel()
        cameraOpenInFlight = false
        currentSurfaceTexture = null
        cameraController.closeCamera(expectedSurfaceTexture = surfaceTexture)
    }

    private fun scheduleCameraListRefreshAfterError(errorCode: Int) {
        val shouldRefreshCameraList = when (errorCode) {
            CameraDevice.StateCallback.ERROR_CAMERA_DEVICE,
            CameraDevice.StateCallback.ERROR_CAMERA_SERVICE,
            Camera2Controller.ERROR_CAMERA_OPEN_FAILED,
            Camera2Controller.ERROR_CAMERA_CHARACTERISTICS_UNAVAILABLE -> true

            else -> false
        }
        if (!shouldRefreshCameraList) return

        cameraErrorRecoveryJob?.cancel()
        cameraErrorRecoveryJob = viewModelScope.launch {
            delay(800)
            cameraController.refreshCameraList()
        }
    }

    private suspend fun prewarmCapturePipeline() {
        val prefs = userPreferencesRepository.userPreferences.firstOrNull()
            ?: return
        val currentState = state.value
        val captureSize = currentState.currentCaptureSize
        // Rendering-engine prewarm belongs to Pro mode only; regular photo startup must not
        // load Fotufilm/engine resources or compile engine shaders.
        val enginePrewarmEnabled = currentState.isProfessionalMode
        supervisorScope {
            val dcpPrewarmJob = if (enginePrewarmEnabled) {
                async {
                    runCatching {
                        prewarmRawDcp(prefs.rawDcpId)
                        prewarmRawDcp(prefs.rawCalibrationDcpIdForLens(currentState.currentCameraId))
                    }.onFailure { error ->
                        if (error is CancellationException) throw error
                        PLog.w(TAG, "RAW DCP prewarm failed", error)
                    }
                }
            } else {
                null
            }

            // Keep the two GL warmups sequential. They use independent contexts but still
            // share one GPU with preview, so running both at once only increases contention.
            if (enginePrewarmEnabled) {
                runCatching {
                    RawDemosaicProcessor.getInstance().prewarmCapturePipeline(
                        getApplication<Application>().applicationContext,
                        prefs.rawRenderingEngine,
                        captureWidth = captureSize.width,
                        captureHeight = captureSize.height,
                    )
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                    PLog.w(TAG, "RAW capture pipeline prewarm failed", error)
                }
            }
            currentCoroutineContext().ensureActive()
            runCatching {
                contentRepository.imageProcessor.prewarmCapturePipeline()
            }.onFailure { error ->
                if (error is CancellationException) throw error
                PLog.w(TAG, "LUT capture pipeline prewarm failed", error)
            }
            dcpPrewarmJob?.await()
        }
    }

    fun onFirstPreviewFrame() {
        if (startupPrewarmAttempted) return
        startupPrewarmAttempted = true
        startupPrewarmJob = viewModelScope.launch {
            delay(FIRST_PREVIEW_PREWARM_GRACE_MS)
            val appContext = getApplication<Application>().applicationContext
            val currentState = state.value
            if (
                !currentState.isPreviewActive ||
                !currentState.captureMode.isPhoto ||
                currentState.isCapturing
            ) {
                PLog.d(
                    TAG,
                    "Skip startup capture prewarm: preview=${currentState.isPreviewActive} " +
                        "mode=${currentState.captureMode} " +
                        "capturing=${currentState.isCapturing}",
                )
                return@launch
            }
            if (!isStartupCapturePrewarmAllowed(appContext)) return@launch
            prewarmCapturePipeline()
        }
    }

    private fun isStartupCapturePrewarmAllowed(context: Context): Boolean = true

    private suspend fun prewarmRawDcp(dcpId: String?) = withContext(Dispatchers.IO) {
        val dcpInfo = dcpId?.let { id ->
            contentRepository.getAvailableDcps().firstOrNull { it.id == id }
        } ?: return@withContext
        DcpProfileParser.prewarm(getApplication<Application>(), dcpInfo)
    }

    /**
     * 检查相机状态并在必要时恢复
     */
    fun pauseCameraScreen() {
        cameraScreenResumed = false
        cameraNeedsResume = true
        cameraReopenJob?.cancel()
        cameraOpenInFlight = false
        // Keep the texture identity for a retained GL surface, but release the Camera2 device.
        // A texture replacement on resume will supersede it through openCamera().
        PLog.i(TAG, "Camera screen paused: releasing Camera2 device")
        runCatching { gyroMotionPsfEstimator.release() }
        runCatching { com.hinnka.mycamera.camera.LiveNovelFeaturesBridge.release() }
        cameraController.closeCamera()
    }

    fun checkAndRecoverCamera() {
        cameraScreenResumed = true
        if (!state.value.isPreviewActive) {
            resetExposureCompensationForCameraRestart()
        }

        // 如果有保存的 SurfaceTexture，重新打开相机
        currentSurfaceTexture?.let { texture ->
            if ((cameraNeedsResume || !state.value.isPreviewActive) && !cameraOpenInFlight) {
                PLog.i(TAG, "Camera screen resumed: reopening Camera2 device")
                requestCameraOpen(texture)
            } else {
                PLog.d(
                    TAG,
                    "checkAndRecoverCamera skipped: active=${state.value.isPreviewActive}, inFlight=$cameraOpenInFlight"
                )
            }
        }
        restorePreviewLutAfterResume()
    }

    private fun resetExposureCompensationForCameraRestart() {
        if (cameraController.retainCaptureSettingsEnabled) return
        if (state.value.exposureCompensation == 0) return
        PLog.d(TAG, "Reset exposure compensation for camera restart")
        cameraController.setExposureCompensation(0)
    }

    private fun updateYuvEnginePreviewPlan(plan: RawEnginePreviewPlan?) {
        synchronized(yuvEnginePlanLock) {
            lastResolvedYuvEnginePlan = plan
            // Normal Photo and Night always use the Standard rendering engine.
            // Custom rendering engines are selectable in Pro, Video, and Macro modes (not Night).
            val isNightActive = com.hinnka.mycamera.camera.UniversalNightModePlanner.config.value.enabled
            val allowInPhoto = com.hinnka.mycamera.camera.ProPhotoControlsStore.state.value.allowCustomEngineInPhoto
            val allowCustomEngine = !isNightActive && (
                allowInPhoto ||
                    state.value.captureMode == CaptureMode.VIDEO ||
                    state.value.isProfessionalMode ||
                    _macroModeState.value.enabled
                )
            val effectivePlan = if (allowCustomEngine) plan else null
            val previousPlan = yuvEnginePreviewPlan
            if (previousPlan === effectivePlan) return
            yuvEnginePreviewPlan = effectivePlan
            if (previousPlan?.engine != effectivePlan?.engine || previousPlan?.restoration != effectivePlan?.restoration) {
                PLog.d(TAG, "YUV engine preview active: engine=${effectivePlan?.engine} restoration=${effectivePlan?.restoration}")
            }
            glSurfaceView?.setYuvEnginePreview(effectivePlan)
        }
    }

    private suspend fun resolveYuvEnginePreviewPlan(
        settings: RawEnginePreviewSettings,
        session: Camera2Controller.YuvEnginePreviewSession,
    ) {
        try {
            val resolver = withContext(Dispatchers.IO) { RawEnginePreviewResolver(getApplication(), settings) }
            var lastFailure: String? = null
            suspend fun resolve(source: RawEnginePreviewSource?) {
                val result = withContext(Dispatchers.Default) { runCatching { resolver.resolve(source) } }
                if (cameraController.yuvEnginePreviewSession.value !== session ||
                    state.value.currentCameraId != session.lensId ||
                    (resolver.needsCameraMetadata && source?.cameraId != session.source.value?.cameraId)
                ) return
                updateYuvEnginePreviewPlan(result.getOrNull())
                val error = result.exceptionOrNull()
                if (error != null && lastFailure != error.message) {
                    PLog.e(TAG, "YUV engine preview ${settings.engine} rejected", error)
                }
                lastFailure = error?.message
            }

            if (resolver.needsCameraMetadata) {
                // Publish an immediate neutral fallback plan so Leica/Canon/Lumix/HNCS never
                // stay blank while waiting for the first frame's Camera2 WB metadata.
                resolve(session.source.value)
                // Quantize WB gains to 2% steps so tiny live AWB jitter doesn't trigger expensive 65-cube LUT re-bakes.
                session.source.map { src ->
                    if (src == null) return@map null
                    val qGains = src.whiteBalanceGains.map { g -> (g * 50f).toInt() / 50f }
                    src.copy(
                        whiteBalanceGains = qGains,
                        iso = if (settings.engine.isLumix) src.iso else 100,
                    )
                }.distinctUntilChanged().collect { resolve(it) }
            } else {
                resolve(null)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            PLog.e(TAG, "Unable to prepare ${settings.engine} YUV preview", error)
        }
    }

    private fun restorePreviewLutAfterResume() {
        updateLut(reload = true)
        val look = currentLutLook.value
        glSurfaceView?.let { view ->
            val isProfessionalMode = state.value.isProfessionalMode
            view.setEnginePreview(
                currentEnginePreviewSettings.value
            )
            view.setYuvEnginePreview(
                yuvEnginePreviewPlan
            )
            view.setCameraPreviewLooks(
                currentBaselineLutConfig, currentBaselineRecipeParams.value, look.config, look.recipe,
            )
            view.setVideoLogProfile(state.value.videoConfig.logProfile)
            view.setHorizonLockState(horizonLockStabilizer.state.value)
            view.setCinemaMonitoringState(_cinemaMonitoringState.value)
            view.setVirtualLightingConfig(_virtualLightingConfig.value)
            syncCreativeShadersToRenderers()
            view.restoreRenderStateAfterResume()
        }
    }

    private suspend fun buildPhotoMetadata(
        width: Int,
        height: Int,
        captureInfo: CaptureInfo,
        sharpeningValue: Float = 0f,
        noiseReductionValue: Float = 0f,
        chromaNoiseReductionValue: Float = 0f,
        captureMode: String? = null,
        multipleExposureFrameCount: Int? = null,
        baselineTarget: BaselineColorCorrectionTarget? = null,
        settings: CaptureSettingsSnapshot = snapshotCaptureSettings(),
    ): MediaMetadata {
        val lutIdToSave = settings.lutId
        val aspectRatio = settings.state.aspectRatio
        val frameIdToSave = settings.frameId
        val currentCameraId = settings.cameraId

        val sensorOrientation = settings.sensorOrientation
        val lensFacing = settings.lensFacing
        val deviceRotation = settings.deviceRotation
        val baseRotation = if (lensFacing == CameraCharacteristics.LENS_FACING_FRONT) {
            (sensorOrientation - deviceRotation + 360) % 360
        } else {
            (sensorOrientation + deviceRotation) % 360
        }

        val userPrefs: UserPreferences? = settings.preferences
        val orientationOffset = settings.photoOrientationOffset(captureInfo)
        val rotation = (baseRotation + orientationOffset) % 360
        val shouldMirror = lensFacing == CameraCharacteristics.LENS_FACING_FRONT &&
            settings.preferences.mirrorFrontCamera

        val engineMetadata = resolveCaptureEngineMetadata(
            userPrefs = userPrefs,
            isProfessionalMode = settings.state.isProfessionalMode,
            cameraId = currentCameraId,
            sensorSizeGroup = settings.sensorSizeGroup,
        )
        val defaultHdrEffectEnabled = defaultHdrEffectEnabled(
            hasEmbeddedGainmap = false,
            userPrefs = userPrefs,
        )
        val baselineMetadata = resolveBaselineMetadata(
            target = baselineTarget,
            userPrefs = userPrefs,
        )
        val effectiveRawAutoExposure = resolveEffectiveRawAutoExposure(userPrefs)

        return MediaMetadata(
            lutId = lutIdToSave,
            frameId = frameIdToSave,
            colorRecipeParams = settings.recipe,
            photoColorRecipeEdits = settings.photoColorRecipeEdits,
            baselineTarget = baselineMetadata?.first,
            baselineLutId = baselineMetadata?.second,
            baselineColorRecipeParams = baselineMetadata?.third,
            sharpening = sharpeningValue,
            noiseReduction = noiseReductionValue,
            chromaNoiseReduction = chromaNoiseReductionValue,
            captureNoiseReductionLevel = settings.state.photoNoiseReductionLevel,
            rawDcpId = userPrefs?.rawDcpId,
            rawCalibrationDcpId = userPrefs?.rawCalibrationDcpIdForLens(currentCameraId),
            rawHncsProfileId = userPrefs?.rawHncsProfileId,
            rawHncsRenderIntent = userPrefs?.rawHncsRenderIntent
                ?: HncsRenderIntent.Standard,
            rawHncsFilmCurveMode = userPrefs?.rawHncsFilmCurveMode
                ?: HncsFilmCurveMode.Standard,
            rawExposureCompensation = userPrefs?.rawExposureCompensation ?: 0f,
            rawAutoExposure = effectiveRawAutoExposure,
            customProperties = rawProcessingMetadataProperties(userPrefs),
            rawHighlightsAdjustment = userPrefs?.rawHighlightsAdjustment ?: 0f,
            rawShadowsAdjustment = userPrefs?.rawShadowsAdjustment ?: 0f,
            rawBlackPointCorrection = userPrefs?.rawBlackPointCorrection ?: 0f,
            rawWhitePointCorrection = userPrefs?.rawWhitePointCorrection ?: 0f,
            rawLensShadingCorrectionEnabled = userPreferencesRepository.latest().rawLensShadingCorrectionEnabled,
            rawBlackLevelMode = userPrefs?.rawBlackLevelModes?.get(currentCameraId) ?: "Default",
            rawCustomBlackLevel = userPrefs?.rawCustomBlackLevels?.get(currentCameraId) ?: 0f,
            rawWhiteLevelMode = userPrefs?.rawWhiteLevelModes?.get(currentCameraId)
                ?: RawWhiteLevelCorrection.MODE_DEFAULT,
            rawCustomWhiteLevel = userPrefs?.rawCustomWhiteLevels?.get(currentCameraId) ?: 0f,
            rawCfaCorrectionMode = userPrefs?.rawCfaCorrectionModes?.get(currentCameraId) ?: RawCfaCorrection.MODE_DEFAULT,
            cameraId = currentCameraId,
            rawBlackBorderCrop = settings.blackBorderCrop,
            rawRenderingEngine = engineMetadata.engine,
            rawToneMappingParameters = engineMetadata.toneMappingParameters,
            rawOutputUpscaleMode = settings.rawTuningSettings.rawOutputUpscaleMode,
            spectralFilmStock = engineMetadata.spectralFilmStock,
            spectralFilmPrint = engineMetadata.spectralFilmPrint,
            spectralFilmParameters = engineMetadata.spectralFilmParameters,
            fotufilmDocument = engineMetadata.fotufilmDocument,
            width = width,
            height = height,
            ratio = aspectRatio,
            rotation = rotation,
            deviceModel = DeviceUtil.model,
            brand = captureInfo.make,
            dateTaken = captureInfo.captureTime,
            latitude = captureInfo.latitude,
            longitude = captureInfo.longitude,
            altitude = captureInfo.altitude,
            iso = captureInfo.iso,
            shutterSpeed = captureInfo.formatExposureTime(),
            focalLength = captureInfo.formatFocalLength(),
            focalLength35mm = captureInfo.formatFocalLength35mm(),
            aperture = captureInfo.formatAperture(),
            exposureBias = settings.state.exposureBias,
            droMode = settings.preferences.droMode,
            isMirrored = shouldMirror,
            colorSpace = captureInfo.colorSpace,
            computationalAperture = settings.computationalAperture,
            computationalBokehStyle = settings.preferences.defaultBokehStyle.persistedName,
            computationalDepthModel = settings.computationalDepthModel?.await(),
            focusPointX = settings.state.focusPoint?.first,
            focusPointY = settings.state.focusPoint?.second,
            manualHdrEffectEnabled = defaultHdrEffectEnabled,
            captureMode = captureMode,
            multipleExposureFrameCount = multipleExposureFrameCount
        )
    }

    private fun resolveRawSpectralFilmSettings(
        userPrefs: UserPreferences?
    ): RawSpectralFilmSettings {
        val stock = userPrefs?.rawSpectralFilmStock ?: "kodak_portra_400"
        return RawSpectralFilmSettings(
            stock = stock,
            print = userPrefs?.rawSpectralFilmPrint ?: "kodak_portra_endura",
            tuning = (userPrefs?.rawSpectralFilmTuningsByStock?.get(stock) ?: SpectralFilmTuning.DEFAULT).normalized()
        )
    }

    /**
     * The Fotufilm document a capture records: the stored one, else the default film when the
     * capture renders with Fotufilm (as [resolveRawSpectralFilmSettings] supplies a default stock).
     */
    private fun resolveRawFotufilmDocument(userPrefs: UserPreferences?): FotufilmDocument? {
        return FotufilmDocumentStorage.decode(userPrefs?.rawFotufilmDocument, "preferences")
            ?: if (resolveCaptureRawRenderingEngine(userPrefs) == RawRenderingEngine.Fotufilm) {
                FotufilmDocumentStorage.defaultDocument()
            } else {
                null
            }
    }

    private fun resolvePreviewBaselineLut(userPrefs: UserPreferences, rawCaptureEnabled: Boolean): LutConfig? {
        val baselineLutId = userPrefs.rawBaselineLutId
            .takeIf { resolvePreviewBaselineTarget(userPrefs, rawCaptureEnabled) != null }
        return baselineLutId?.let { contentRepository.lutManager.loadLut(it) }
    }

    private suspend fun resolveBaselineMetadata(
        target: BaselineColorCorrectionTarget?,
        userPrefs: UserPreferences? = null
    ): Triple<BaselineColorCorrectionTarget, String, ColorRecipeParams>? {
        if (target != BaselineColorCorrectionTarget.RAW) return null
        val preferences = userPrefs ?: userPreferencesRepository.userPreferences.firstOrNull() ?: return null
        val baselineLutId = preferences.rawBaselineLutId ?: return null
        val params = contentRepository.lutManager.loadColorRecipeParams(baselineLutId, target)
        return Triple(target, baselineLutId, params)
    }

    private fun isRawCaptureFormat(format: Int): Boolean {
        return when (format) {
            ImageFormat.RAW_SENSOR,
            ImageFormat.RAW10,
            ImageFormat.RAW12 -> true
            else -> false
        }
    }

    private fun currentRawBlackBorderCrop(): RawBlackBorderCrop {
        val cameraInfo = state.value.getCurrentCameraInfo() ?: return RawBlackBorderCrop()
        return cameraInfo.rawBlackBorderCrop.takeIf { cameraInfo.isVirtualIszLens }
            ?: RawBlackBorderCrop()
    }

    private fun defaultHdrEffectEnabled(
        hasEmbeddedGainmap: Boolean,
        userPrefs: UserPreferences?,
    ): Boolean {
        if (hasEmbeddedGainmap) return true
        return userPrefs?.ultraHdrGainMapEnabled ?: false
    }

    fun setUseMultipleExposure(enabled: Boolean) {
        viewModelScope.launch {
            applyCameraFeatureUpdate(
                CameraFeatureUpdate(useMultipleExposure = SettingValue(enabled))
            )
            if (enabled) {
                userPreferencesRepository.update { useLivePhoto = false }
                cameraController.setUseLivePhoto(false)
            }
        }
    }

    fun cancelMultipleExposureSession() {
        multipleExposureState.sessionId?.let { sessionId ->
            GalleryManager.clearMultipleExposureSession(getApplication(), sessionId)
        }
        multipleExposureMetadata = null
        multipleExposureState = multipleExposureState.copy(
            sessionId = null,
            capturedCount = 0,
            frames = emptyList(),
            isProcessing = false,
            previewBitmap = null
        )
    }

    fun undoLastMultipleExposureFrame() {
        val sessionId = multipleExposureState.sessionId ?: return
        if (!GalleryManager.removeLastMultipleExposureFrame(getApplication(), sessionId)) return
        refreshMultipleExposurePreview(sessionId)
    }

    fun finishMultipleExposureSession() {
        if (!multipleExposureState.canFinish) return
        val captureId = _capturedThumbnail.value?.captureId
        multipleExposureState = multipleExposureState.copy(isProcessing = true)
        CaptureProcessingQueue.enqueue(emptyList()) {
            finishMultipleExposureSessionNow { photoId ->
                _capturedThumbnail.update { current ->
                    if (current?.captureId == captureId) {
                        current?.copy(savedPhotoId = photoId, processingFinished = true)
                    } else current
                }
            }
        }
    }

    private suspend fun finishMultipleExposureSessionNow(onSaved: (String) -> Unit) {
        val sessionId = multipleExposureState.sessionId ?: return
        val baseMetadata = multipleExposureMetadata ?: return
        withContext(Dispatchers.IO) {
            multipleExposureState = multipleExposureState.copy(isProcessing = true)
            try {
                val context = getApplication<Application>()
                val composedBitmap = GalleryManager.composeMultipleExposurePhoto(context, sessionId) ?: run {
                    multipleExposureState = multipleExposureState.copy(isProcessing = false)
                    return@withContext
                }
                val shouldAutoSave = userPreferencesRepository.latest().autoSaveAfterCapture && !suppressAutoSaveForStack
                val photoQualityValue = userPreferencesRepository.latest().photoQuality
                val sharpeningValue = 0f
                val noiseReductionValue = 0f
                val chromaNoiseReductionValue = 0f

                val photoId = GalleryManager.preparePhoto(
                    context,
                    // preparePhoto derives output dimensions from the sensor dimensions and rotation.
                    // The composed bitmap has already been cropped and rotated once.
                    baseMetadata.copy(
                        captureMode = "multiple_exposure",
                        multipleExposureFrameCount = multipleExposureState.capturedCount
                    ),
                    null,
                    previewThumbnail,
                    false,
                    1.0f
                ) ?: run {
                    composedBitmap.recycle()
                    multipleExposureState = multipleExposureState.copy(isProcessing = false)
                    return@withContext
                }

                GalleryManager.saveBitmapPhoto(
                    context,
                    photoId,
                    composedBitmap,
                    shouldAutoSave,
                    contentRepository.photoProcessor,
                    sharpeningValue,
                    noiseReductionValue,
                    chromaNoiseReductionValue,
                    photoQualityValue
                )
                composedBitmap.recycle()
                cancelMultipleExposureSession()
                onSaved(photoId)
                _imageSavedEvent.emit(photoId)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                PLog.e(TAG, "Failed to finish multiple exposure session", e)
                multipleExposureState = multipleExposureState.copy(isProcessing = false)
            }
        }
    }

    fun pauseVideoRecording() {
        cameraController.pauseVideoRecording()
    }

    fun resumeVideoRecording() {
        cameraController.resumeVideoRecording()
    }

    fun stopVideoRecording() {
        com.hinnka.mycamera.video.BackgroundRecordingService.stop(getApplication())
        cameraController.stopVideoRecording()
    }

    val videoAutoStopSeconds = MutableStateFlow(0) // 0=OFF, 15, 30, 60, 300
    val videoOrientationLock = MutableStateFlow("AUTO") // AUTO, PORTRAIT, LANDSCAPE
    val videoCountdownSeconds = MutableStateFlow(0) // 0=OFF, 3, 5
    val quickModelMenuOpen = MutableStateFlow(false)
    val portraitStudioOpen = MutableStateFlow(false)

    fun cycleVideoAutoStop() {
        videoAutoStopSeconds.value = when (videoAutoStopSeconds.value) {
            0 -> 15
            15 -> 30
            30 -> 60
            60 -> 300
            else -> 0
        }
    }

    fun cycleVideoOrientationLock() {
        videoOrientationLock.value = when (videoOrientationLock.value) {
            "AUTO" -> "PORTRAIT"
            "PORTRAIT" -> "LANDSCAPE"
            else -> "AUTO"
        }
    }

    fun cycleVideoCountdown() {
        videoCountdownSeconds.value = when (videoCountdownSeconds.value) {
            0 -> 3
            3 -> 5
            else -> 0
        }
    }

    fun snapPhotoWhileRecording() {
        val app = getApplication<Application>()
        val ok = cameraController.captureVideoFrame { snapshot ->
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    val rawBmp = snapshot.bitmap
                    val matrix = android.graphics.Matrix().apply {
                        // glReadPixels is bottom-to-top; flip Y and apply mirror + orientation hint
                        postScale(if (snapshot.isMirrored) -1f else 1f, -1f)
                        if (snapshot.orientationDegrees != 0) {
                            postRotate(snapshot.orientationDegrees.toFloat())
                        }
                    }
                    val upright = android.graphics.Bitmap.createBitmap(
                        rawBmp, 0, 0, rawBmp.width, rawBmp.height, matrix, true
                    )
                    if (upright !== rawBmp && !rawBmp.isRecycled) rawBmp.recycle()
                    val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date())
                    val name = "SCAM_SNAP_${stamp}.jpg"
                    val values = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
                        put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                        put(android.provider.MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                            put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "${android.os.Environment.DIRECTORY_DCIM}/Scam_LiveSnaps")
                            put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
                        }
                    }
                    val resolver = app.contentResolver
                    val uri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    if (uri != null) {
                        resolver.openOutputStream(uri)?.use { out ->
                            upright.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, out)
                        }
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                            val done = android.content.ContentValues().apply {
                                put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
                            }
                            runCatching { resolver.update(uri, done, null, null) }
                        }
                    }
                    if (!upright.isRecycled) upright.recycle()
                    launch(Dispatchers.Main) {
                        android.widget.Toast.makeText(
                            app,
                            if (uri != null) "Live photo saved to DCIM/Scam_LiveSnaps" else "Snapshot failed",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    }
                } catch (_: Exception) {
                }
            }
        }
        if (!ok) {
            android.widget.Toast.makeText(app, "Start video recording to snap a photo", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshMultipleExposurePreview(sessionId: String): Job {
        return viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            val frameFiles = GalleryManager.getMultipleExposureFrameFiles(context, sessionId)
            val preview = if (frameFiles.isNotEmpty()) {
                GalleryManager.composeMultipleExposurePreview(context, sessionId)
            } else {
                null
            }
            multipleExposureState = multipleExposureState.copy(
                capturedCount = frameFiles.size,
                frames = frameFiles.mapIndexed { index, file -> MultipleExposureFrame(index + 1, file) },
                previewBitmap = preview,
                sessionId = if (frameFiles.isEmpty()) null else sessionId,
                isProcessing = false
            )
            if (frameFiles.isEmpty()) {
                multipleExposureMetadata = null
            }
        }
    }

    private suspend fun handleMultipleExposureFrameCaptured(
        image: SafeImage,
        captureInfo: CaptureInfo,
        settings: CaptureSettingsSnapshot
    ) {
        try {
            if (isRawCaptureFormat(image.format)) {
                image.close()
                PLog.w(TAG, "Multiple exposure currently supports processed YUV captures only")
                return
            }

            val context = getApplication<Application>()
            val sessionId = multipleExposureState.sessionId ?: UUID.randomUUID().toString()
            val frameIndex = multipleExposureState.capturedCount + 1
            val metadata = multipleExposureMetadata ?: buildPhotoMetadata(
                width = image.width,
                height = image.height,
                captureInfo = captureInfo,
                captureMode = "multiple_exposure",
                multipleExposureFrameCount = multipleExposureState.targetCount,
                settings = settings
            ).also { multipleExposureMetadata = it }

            val frameFile = GalleryManager.saveMultipleExposureFrame(
                context,
                sessionId,
                frameIndex,
                image,
                metadata.rotation,
                settings.state.aspectRatio,
                metadata.isMirrored,
                settings.preferences.photoQuality
            ) ?: return

            multipleExposureState = multipleExposureState.copy(
                sessionId = sessionId,
                frames = multipleExposureState.frames + MultipleExposureFrame(frameIndex, frameFile),
                capturedCount = frameIndex
            )
            if (frameIndex >= multipleExposureState.targetCount) {
                finishMultipleExposureSessionNow { markCapturedThumbnailSaved(settings, it) }
            } else {
                refreshMultipleExposurePreview(sessionId).join()
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            PLog.e(TAG, "Failed to handle multiple exposure frame", e)
        }
    }

    fun capture() {
        if (focusFusionArmed.value && state.value.captureMode != CaptureMode.VIDEO) {
            focusFusionArmed.value = false
            startFocusFusion(_focusFusionState.value.config)
            return
        }
        val armedProLabMode = com.hinnka.mycamera.camera.ActiveProLabModeStore.active.value
        if (armedProLabMode != null && state.value.captureMode != CaptureMode.VIDEO) {
            val app = getApplication<android.app.Application>()
            val notify: (String) -> Unit = { msg ->
                viewModelScope.launch(Dispatchers.Main) {
                    android.widget.Toast.makeText(app, msg, android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            when (armedProLabMode.group) {
                com.hinnka.mycamera.camera.ProLabModeGroup.SPECIAL -> when (armedProLabMode) {
                    com.hinnka.mycamera.camera.ProLabCaptureMode.ADD_ME -> triggerAddMeStep()
                    com.hinnka.mycamera.camera.ProLabCaptureMode.MOON_AI -> captureMoonZoomAiPhoto()
                    else -> runProColorLabAction(armedProLabMode.actionId, notify)
                }
                com.hinnka.mycamera.camera.ProLabModeGroup.AI_LAB ->
                    runProColorLabAction(armedProLabMode.actionId, notify)
                com.hinnka.mycamera.camera.ProLabModeGroup.CINEMA_FX ->
                    runFlagshipFxAction(armedProLabMode.actionId, notify)
                com.hinnka.mycamera.camera.ProLabModeGroup.STREET ->
                    runStreetOpticsAction(armedProLabMode.actionId, notify)
                com.hinnka.mycamera.camera.ProLabModeGroup.SMART_LAB ->
                    runSmartLabAction(armedProLabMode.actionId, notify)
                com.hinnka.mycamera.camera.ProLabModeGroup.STUDIO_2 ->
                    runBatch2Action(armedProLabMode.actionId, notify)
                com.hinnka.mycamera.camera.ProLabModeGroup.STUDIO_3 ->
                    runBatch3Action(armedProLabMode.actionId, notify)
            }
            return
        }
        if (state.value.captureMode != CaptureMode.VIDEO) {
            gyroMotionPsfEstimator.startWindow()
        }
        if (state.value.captureMode == CaptureMode.VIDEO) {
            if (state.value.videoRecordingState.isProcessing) {
                return
            }
            if (state.value.videoRecordingState.isRecording) {
                val app = getApplication<android.app.Application>()
                val fps = state.value.videoConfig.fps.fps
                viewModelScope.launch(Dispatchers.IO) {
                    gyroflowLogger.stopAndExport(app, fps)
                }
                stopVideoRecording()
            } else {
                val currentState = state.value
                val look = currentLutLook.value
                val orientationOffset = userPreferences.value.cameraOrientationOffsets[
                    currentState.currentCameraId
                ] ?: 0
                val delaySec = videoCountdownSeconds.value
                viewModelScope.launch {
                    if (delaySec > 0) {
                        val app = getApplication<android.app.Application>()
                        for (rem in delaySec downTo 1) {
                            if (state.value.captureMode != CaptureMode.VIDEO || state.value.videoRecordingState.isRecording) {
                                return@launch
                            }
                            android.widget.Toast.makeText(app, "Recording in ${rem}s…", android.widget.Toast.LENGTH_SHORT).show()
                            delay(1_000L)
                        }
                        if (state.value.captureMode != CaptureMode.VIDEO || state.value.videoRecordingState.isRecording) {
                            return@launch
                        }
                    }
                    gyroflowLogger.startRecording(getApplication())
                    if (userPreferencesRepository.current.videoBackgroundRecordingEnabled) {
                        com.hinnka.mycamera.video.BackgroundRecordingService.start(getApplication())
                    }
                    audioConsoleController.stopMeteringAndAwait()
                    cameraController.startVideoRecording(
                        creativeLutConfig = look.config.takeIf { currentState.lutEnabled },
                        creativeRecipeParams = look.recipe,
                        orientationOffsetDegrees = orientationOffset
                    )
                }
            }
            return
        }
        if (aebCaptureController.state.value.mode != com.hinnka.mycamera.camera.AebMode.OFF &&
            !aebCaptureController.state.value.isRunning
        ) {
            runAebBurst()
            return
        }

        startupPrewarmJob?.takeIf { it.isActive }?.let { job ->
            PLog.d(TAG, "Canceling idle capture prewarm for shutter priority")
            job.cancel()
        }

        if (userPreferencesRepository.current.saveLocation) {
            val location = locationManager.getCurrentLocation()
            cameraController.setLocation(location?.latitude, location?.longitude)
        } else {
            cameraController.setLocation(null, null)
        }

        val nightCfg = com.hinnka.mycamera.camera.UniversalNightModePlanner.config.value
        if (nightCfg.enabled) {
            val plan = com.hinnka.mycamera.camera.UniversalNightModePlanner.computePlan(
                config = nightCfg,
                motion = nightSightPipeline.motionState.value,
                autoIso = state.value.iso.takeIf { it > 0 } ?: 1600,
            )
            lastNightModePlan = plan
            PLog.i(
                TAG,
                "UniversalNight plan: tier=${plan.tier} frames=${plan.frameCount} " +
                    "shutterMs=${plan.shutterNs / 1_000_000} iso=${plan.iso} raw=${plan.usesRawPipeline}",
            )
        } else {
            lastNightModePlan = null
        }

        val macroCfg = _macroModeState.value
        com.hinnka.mycamera.camera.ShutterHapticPack.ensureLoaded(getApplication())
        com.hinnka.mycamera.camera.ShutterHapticPack.performShutterHaptic(getApplication())
        if (macroCfg.enabled && macroCfg.focusStackEnabled) {
            val minFocus = state.value.minimumFocusDistance.takeIf { it.isFinite() && it > 0.1f } ?: 10f
            startFocusBracket(
                near = minFocus * 0.85f,
                far = minFocus * 0.08f,
                count = macroCfg.focusStackFrames.coerceIn(5, 9),
                autoMerge = true,
            )
            return
        }

        val timerSeconds = if (macroCfg.enabled && macroCfg.timerSeconds > 0 && state.value.timerSeconds == 0) {
            macroCfg.timerSeconds
        } else {
            state.value.timerSeconds
        }

        // 检查 VIP 权限
        val currentLut = getLutInfo(currentLutLook.value.id)
        if (currentLut?.isVip == true && !isPurchased.value) {
            showPaymentDialog = true
            return
        }

        if (timerSeconds > 0) {
            // 延时拍摄：开始倒计时
            viewModelScope.launch {
                for (i in timerSeconds downTo 1) {
                    cameraController.setCountdownValue(i)
                    delay(1000)
                }
                // 倒计时结束，拍照
                cameraController.setCountdownValue(0)
                submitPhotoCapture()
            }
        } else {
            submitPhotoCapture()
        }
    }

    private fun snapshotCaptureSettings(): CaptureSettingsSnapshot {
        val look = currentLutLook.value
        val captureState = state.value
        val computationalDepthModel = if (captureState.captureMode == CaptureMode.PORTRAIT &&
            captureState.isVirtualApertureEnabled
        ) {
            // Retain one model selection for every metadata/render stage without blocking the shutter.
            val preferredModel = SharedDepthEstimator.loadedModel
            viewModelScope.async {
                val model = DepthModelManager.findVerifiedInstalledEstimator(getApplication(), preferredModel)
                (model ?: DepthModel.PORTRAIT_MATTE).persistedName
            }
        } else null
        return CaptureSettingsSnapshot(
            state = captureState,
            preferences = userPreferencesRepository.current,
            lutId = look.id,
            frameId = currentFrameId,
            recipe = look.recipe,
            photoColorRecipeEdits = look.photoColorRecipeEdits(),
            cameraId = captureState.currentCameraId,
            sensorSizeGroup = captureState.getCurrentCameraInfo()?.sensorSizeGroup,
            sensorOrientation = cameraController.getSensorOrientation(),
            lensFacing = cameraController.getLensFacing(),
            deviceRotation = OrientationObserver.captureRotationDegrees.toInt(),
            blackBorderCrop = currentRawBlackBorderCrop(),
            multipleExposure = multipleExposureState.enabled && !captureState.ultraHighResolutionEnabled,
            computationalDepthModel = computationalDepthModel,
        )
    }

    private val flashHoldActive = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun submitPhotoCapture() {
        if (flashHoldActive.get()) return
        val currentState = state.value
        if (currentState.captureMode != CaptureMode.VIDEO &&
            currentState.flashMode == android.hardware.camera2.CameraMetadata.FLASH_MODE_SINGLE
        ) {
            if (!flashHoldActive.compareAndSet(false, true)) return
            viewModelScope.launch {
                var abortedByUser = false
                try {
                    // Hold real torch LED ON for ~2.8s so AE/AWB/AF settle under real light,
                    // avoiding MediaTek Dimensity single-pulse sync black photos.
                    cameraController.setFlashMode(android.hardware.camera2.CameraMetadata.FLASH_MODE_TORCH)
                    val waitSlices = 14 // 14 * 200ms = 2800ms
                    for (i in 0 until waitSlices) {
                        delay(200L)
                        val st = state.value
                        if (st.captureMode == CaptureMode.VIDEO ||
                            st.flashMode == android.hardware.camera2.CameraMetadata.FLASH_MODE_OFF
                        ) {
                            abortedByUser = true
                            return@launch
                        }
                    }
                    val prevSavedId = imageSavedEvent.replayCache.lastOrNull()
                    val savedDeferred = async {
                        withTimeoutOrNull(12_000L) {
                            imageSavedEvent.firstOrNull { !it.isNullOrBlank() && it != prevSavedId }
                        }
                    }
                    delay(40L)
                    submitPhotoCaptureInternal()
                    savedDeferred.await()
                } finally {
                    withContext(kotlinx.coroutines.NonCancellable) {
                        if (state.value.flashMode != android.hardware.camera2.CameraMetadata.FLASH_MODE_OFF) {
                            // Always turn flash OFF after capture completes so the LED/icon never stay stuck on
                            // (even if user switched to Video mid-hold) and preview returns cleanly to normal AE.
                            cameraController.setFlashMode(android.hardware.camera2.CameraMetadata.FLASH_MODE_OFF)
                        }
                        flashHoldActive.set(false)
                    }
                }
            }
            return
        }
        submitPhotoCaptureInternal()
    }

    private fun submitPhotoCaptureInternal() {
        val settings = snapshotCaptureSettings()
        if (settings.preferences.zslEnabled) {
            val tapTimestampNs = SystemClock.elapsedRealtimeNanos()
            zslRingBuffer.captureNearestToTap(tapTimestampNs)?.let { matched ->
                val deltaMs = kotlin.math.abs(tapTimestampNs - matched.timestampNs) / 1_000_000L
                PLog.d(TAG, "ZSL ring buffer matched frame delta=${deltaMs}ms")
            }
        }
        val ndStop = settings.preferences.virtualNdStop
        if (ndStop != com.hinnka.mycamera.camera.VirtualNdStop.OFF) {
            runVirtualNdCapture(ndStop)
        }
        val zoomPolicy = com.hinnka.mycamera.raw.ZoomSuperResShader.evaluate(
            zoomRatio = zoomRatioByMain,
            autoAiEnabled = settings.preferences.autoAiZoomUpscaleEnabled,
        )
        if (zoomPolicy.shouldBoostBurstFrames) {
            PLog.d(
                TAG,
                "ZoomSR active: zoom=${zoomRatioByMain}x polyblur=${zoomPolicy.recommendedPolyblur} " +
                    "aiUpscale=${zoomPolicy.shouldRunAiUpscale}",
            )
        }
        refreshDepthNormalsForCapture()
        cameraController.capture(
            cameraId = settings.cameraId,
            rawTuningConfiguration = settings.preferences.rawTuningConfiguration,
            photoCaptureOptions = settings.preferences.photoCaptureOptions,
        ) { id ->
            settings.captureId = id
            pendingCaptureSettings[id] = settings
            capturePhotoThumbnails(settings)
            if (settings.state.isLivePhotoEnabled) {
                cameraController.setCapturingLivePhoto(true)
                livePhotoIndicatorJob?.cancel()
                livePhotoIndicatorJob = viewModelScope.launch {
                    delay(1500)
                    cameraController.setCapturingLivePhoto(false)
                }
            }
        }
    }

    private fun publishCapturedThumbnail(settings: CaptureSettingsSnapshot) {
        if (!settings.captureCompleted) return
        _capturedThumbnail.update { current ->
            if (current != null && (current.captureId > settings.captureId ||
                    (current.captureId == settings.captureId && current.finalThumbnailLoaded))
            ) {
                current
            } else {
                CapturedThumbnail(
                    captureId = settings.captureId,
                    photoId = settings.photoId,
                    bitmap = settings.displayThumbnail.takeUnless {
                        settings.processingFinished && settings.savedPhotoId == null && !settings.multipleExposure
                    },
                    savedPhotoId = settings.savedPhotoId,
                    processingFinished = settings.processingFinished,
                )
            }
        }
    }

    private fun markCapturedThumbnailSaved(settings: CaptureSettingsSnapshot, photoId: String) {
        settings.savedPhotoId = photoId
        publishCapturedThumbnail(settings)
    }

    fun acknowledgeCapturedThumbnail(captureId: Long) {
        _capturedThumbnail.update { current ->
            if (current?.captureId == captureId) {
                current.copy(bitmap = null, finalThumbnailLoaded = true)
            } else current
        }
    }

    private suspend fun processCapturedPhoto(photo: CapturedPhoto, settings: CaptureSettingsSnapshot) {
        val first = photo.frames.first()
        val captureInfo = first.captureInfo
        val characteristics = first.characteristics
        val captureResult = first.captureResult
        if (settings.multipleExposure) {
            handleMultipleExposureFrameCaptured(first.image, captureInfo, settings)
        } else if (photo.state.hdrBracketCapturing) {
            processHdrBracket(
                images = photo.frames.map { it.image },
                captureResults = photo.frames.map { it.captureResult },
                zeroEvFrameCount = photo.frames.size - 2,
                expectedFrameCount = photo.frames.size,
                captureInfo = captureInfo,
                characteristics = characteristics,
                captureResult = captureResult,
                settings = settings,
            )
        } else if (photo.state.isMultiFrameEnabled) {
            val burstPlanningStartedAtMs = SystemClock.elapsedRealtime()
            val chronologicalFrames = photo.frames.map {
                PendingRawStackFrame(
                    frame = rawStackFrame(it.image, it.captureResult, it.frameMetadata, it.characteristics),
                    captureInfo = it.captureInfo,
                    characteristics = it.characteristics,
                    captureResult = it.captureResult,
                )
            }.sortedBy { it.frame.sensorTimestampNs }
            val maxSuperResFrames = if (settings.preferences.burstSuperResEnabled) {
                val noiseArr = captureResult?.get(android.hardware.camera2.CaptureResult.SENSOR_NOISE_PROFILE)
                val noiseProfile = if (noiseArr != null && noiseArr.isNotEmpty()) {
                    com.hinnka.mycamera.raw.BurstSuperResProcessor.NoiseProfile(
                        alpha = noiseArr[0].first.toFloat(),
                        beta = noiseArr[0].second.toFloat(),
                    )
                } else {
                    com.hinnka.mycamera.raw.BurstSuperResProcessor.NoiseProfile.DEFAULT
                }
                val budget = burstSuperResProcessor.maxBurstFramesForMemory(
                    first.image.width,
                    first.image.height,
                )
                val iso = captureResult?.get(android.hardware.camera2.CaptureResult.SENSOR_SENSITIVITY) ?: 100
                val wienerTile = com.hinnka.mycamera.raw.HdrPlusWienerDenoiser.TileConfig.forScene(
                    avgLuma = if (iso >= 800) 0.12f else 0.35f,
                    iso = iso,
                )
                PLog.d(
                    TAG,
                    "BurstSuperRes enabled: budget=$budget frames=${chronologicalFrames.size} " +
                        "wienerTile=${wienerTile.tileSize}x${wienerTile.tileSize} " +
                        "noise=(alpha=${noiseProfile.alpha}, beta=${noiseProfile.beta})",
                )
                budget
            } else {
                Int.MAX_VALUE
            }
            val rawMaxHdrFusionEnabled = photo.state.isHdrPlusBracketExposureEnabled
            val exposurePlan = RawmaxExposurePlanner.plan(
                exposureProducts = chronologicalFrames.map { it.frame.exposureProduct },
                frameRoles = chronologicalFrames.map { it.frame.role },
                enableHdrFusion = rawMaxHdrFusionEnabled,
            )
            val normalFrames = exposurePlan.normalIndices.map(chronologicalFrames::get)
            val auxiliaryIndices = buildList {
                exposurePlan.shortIndex?.let(::add)
                addAll(exposurePlan.longIndices.toList())
            }
            val auxiliaryFrames = auxiliaryIndices.map(chronologicalFrames::get)
            exposurePlan.excludedIndices.forEach { excludedIndex ->
                chronologicalFrames[excludedIndex].frame.image.close()
            }
            val isRawStack = normalFrames.firstOrNull()?.frame?.image?.format
                ?.let(::isRawCaptureFormat) == true
            // Geometry is planned by the Radiance stacker's coarse temporal-flow graph.
            // Running a second exhaustive RAW proxy registration here blocks the
            // post-capture path on CPU and duplicates the GLES registration work.
            // Keep 100% of already-captured normal frames so the MGC/Radiance temporal
            // super-resolution and multi-frame merge preserve full optical detail and SNR.
            val orderedNormalFrames = normalFrames
            val orderedFrames = orderedNormalFrames + auxiliaryFrames
            val referencePlanLog = if (isRawStack) {
                "deferred_mgc_gles, reference=pending, "
            } else {
                "chronological, reference=0, "
            }
            PLog.i(
                TAG,
                "RAW burst plan: referenceSource=$referencePlanLog" +
                    "accepted=${orderedFrames.size}, " +
                    "normal=${orderedNormalFrames.size}, " +
                    "short=${if (exposurePlan.shortIndex != null) 1 else 0}, " +
                    "long=${exposurePlan.longIndices.size}, " +
                    "exposureRejected=${exposurePlan.excludedIndices.joinToString()}, " +
                    "geometry=GLES_TEMPORAL_GRAPH, " +
                    "costMs=${SystemClock.elapsedRealtime() - burstPlanningStartedAtMs}",
            )
            val processingFrames = if (isRawStack) {
                orderedFrames
            } else {
                auxiliaryFrames.forEach { it.frame.image.close() }
                if (auxiliaryFrames.isNotEmpty()) {
                    PLog.i(
                        TAG,
                        "Excluded ${auxiliaryFrames.size} short/auxiliary frames from " +
                            "non-RAW multi-frame accumulation",
                    )
                }
                orderedNormalFrames
            }
            val framesToProcess = processingFrames.map { it.frame }
            val rawZslAnchor = photo.rawZslAnchorTimestampNs?.takeIf { isRawStack }?.let { timestampNs ->
                orderedNormalFrames.firstOrNull { it.frame.image.timestamp == timestampNs }
            }
            val firstNormalFrame = orderedNormalFrames.firstOrNull()
            val referenceCaptureInfo = rawZslAnchor?.captureInfo ?: firstNormalFrame?.captureInfo
                ?: captureInfo
            val referenceMetadataFrame = rawZslAnchor?.takeIf { it.captureResult != null }
                ?: firstNormalFrame?.takeIf { it.captureResult != null }
            try {
                processStacking(
                    frames = framesToProcess,
                    captureInfo = referenceCaptureInfo,
                    characteristics = if (isRawStack) {
                        referenceMetadataFrame?.characteristics ?: characteristics
                    } else {
                        characteristics
                    },
                    captureResult = referenceMetadataFrame?.captureResult ?: captureResult,
                    rawMaxHdrFusionEnabled = rawMaxHdrFusionEnabled,
                    settings = settings,
                )
            } finally {
                framesToProcess.forEach { runCatching { it.image.close() } }
                if (settings.preferences.virtualNdStop != com.hinnka.mycamera.camera.VirtualNdStop.OFF) {
                    virtualNdCapture.reset()
                }
            }
        } else {
            saveImage(first.image, captureInfo, characteristics, captureResult, settings)
        }
    }

    fun captureVideoFrame() {
        val currentState = state.value
        if (currentState.captureMode != CaptureMode.VIDEO || !currentState.videoRecordingState.isRecording) {
            return
        }

        if (userPreferencesRepository.current.saveLocation) {
            val location = locationManager.getCurrentLocation()
            cameraController.setLocation(location?.latitude, location?.longitude)
        } else {
            cameraController.setLocation(null, null)
        }

        val look = currentLutLook.value
        val captureState = state.value
        if (currentState.videoRecordingState.isPaused) {
            val glView = glSurfaceView ?: return
            val frameId = currentFrameId
            val mirror = cameraController.getLensFacing() == CameraCharacteristics.LENS_FACING_FRONT &&
                userPreferencesRepository.current.mirrorFrontCamera
            glView.captureRenderedPreviewFrame { bitmap ->
                contentRepository.recordLutCapture(look.id)
                viewModelScope.launch {
                    saveVideoSnapshot(bitmap, look, frameId, mirror, captureState)
                }.invokeOnCompletion { bitmap.recycle() }
            }
        } else {
            val accepted = cameraController.captureVideoFrame { snapshot ->
                viewModelScope.launch(Dispatchers.IO) {
                    val transform = Matrix().apply {
                        setScale(1f, -1f)
                        postRotate(snapshot.orientationDegrees.toFloat())
                    }
                    val source = snapshot.bitmap
                    val bitmap = Bitmap.createBitmap(source, 0, 0, source.width, source.height, transform, false)
                    if (bitmap !== source) source.recycle()
                    try {
                        saveVideoSnapshot(bitmap, CameraLutLook.None, null, snapshot.isMirrored, captureState)
                    } finally {
                        if (bitmap !== source) bitmap.recycle()
                    }
                }.invokeOnCompletion {
                    if (!snapshot.bitmap.isRecycled) snapshot.bitmap.recycle()
                }
            }
            if (!accepted) return
        }

        if (isShutterSoundEnabled) {
            shutterSoundPlayer.play()
        }
        if (isVibrationEnabled) {
            vibrationHelper.vibrate()
        }
    }

    /**
     * 开始连拍
     */
    fun startContinuousCapture() {
        if (state.value.isRawCaptureEnabled) return
        val settings = snapshotCaptureSettings()
        cameraController.startBurstCapture(settings.preferences.photoCaptureOptions) {
            burstImageCount = 0
            burstPhotoId = UUID.randomUUID().toString()
            burstSettings = settings
            capturePhotoThumbnails(settings)
            if (isShutterSoundEnabled) {
                shutterSoundPlayer.playBurst()
            }
        }
    }

    /**
     * 停止连拍
     */
    fun stopContinuousCapture() {
        if (state.value.isRawCaptureEnabled) return
        cameraController.stopBurstCapture()
        shutterSoundPlayer.stopBurst()
        viewModelScope.launch {
            _imageSavedEvent.emit(burstPhotoId)
        }
    }

    /**
     * 切换摄像头（前后置切换）
     */
    fun switchCamera() {
        val currentState = state.value
        com.hinnka.mycamera.camera.StockBeaterSuite.recordBeforeLensSwitch(
            exposureCompensation = currentState.exposureCompensation,
            awbLocked = currentState.awbMode == 0,
        )
        cameraController.switchCamera()
        reopenCamera(
            preserveVideoRecording = true
        )
        if (cameraController.state.value.captureMode == CaptureMode.PORTRAIT) {
            syncVisibleZoomRatio()
        } else {
            zoomRatioByMain = 1f
        }
    }

    /**
     * 切换到指定的镜头类型
     */
    fun switchToLens(cameraId: String) {
        if (isVideoLensLocked()) return
        val targetCamera = state.value.availableCameras.find { it.cameraId == cameraId }
        syncVendorCaptureSettingsToController()
        cameraController.switchToCameraId(cameraId)
        targetCamera?.let { camera ->
            setZoomRatioForCamera(camera.defaultVisibleZoomRatio(), camera.cameraId)
        }
        reopenCamera(
            preserveVideoRecording = true
        )
    }

    fun switchToLensAndSetZoomRatio(cameraId: String, ratio: Float) {
        if (isVideoLensLocked()) {
            setZoomRatio(ratio)
            return
        }
        syncVendorCaptureSettingsToController()
        cameraController.switchToCameraId(cameraId)
        setZoomRatioForCamera(ratio, cameraId)
        reopenCamera(
            preserveVideoRecording = true
        )
    }

    /**
     * 重新打开相机（切换摄像头后使用）
     */
    private fun reopenCamera(
        preserveVideoRecording: Boolean = false
    ) {
        val texture = currentSurfaceTexture
        if (texture == null) {
            cameraOpenInFlight = false
            return
        }
        requestCameraOpen(texture, preserveVideoRecording)
    }

    /**
     * 获取所有后置摄像头
     */
    fun getBackCameras(): List<CameraInfo> {
        return cameraController.getBackCameras()
    }

    /**
     * 设置曝光补偿
     */
    fun setExposureCompensation(value: Int) {
        updateUserCaptureSettings { setExposureCompensation(value) }
    }

    /**
     * 设置 ISO
     */
    fun setIso(value: Int) {
        updateUserCaptureSettings { setIso(value) }
    }

    /**
     * 设置快门速度
     */
    fun setShutterSpeed(value: Long) {
        updateUserCaptureSettings { setShutterSpeed(value) }
    }

    fun setPhysicalAperture(value: Float) {
        cameraController.setPhysicalAperture(value)
    }

    fun setPhysicalApertureAuto(enabled: Boolean) {
        cameraController.setPhysicalApertureAuto(enabled)
    }

    /**
     * 设置计算光圈 (等效虚化)
     */
    fun setAperture(value: Float) {
        cameraController.setAperture(value)
    }

    /**
     * 设置是否开启虚拟光圈 (等效虚化控制)
     */
    fun setVirtualApertureAuto(enabled: Boolean) {
        cameraController.setVirtualApertureEnabled(enabled)
    }

    fun setAutoFocus(auto: Boolean) {
        updateUserCaptureSettings { setAutoFocus(auto) }
    }

    fun setFocusDistance(distance: Float) {
        updateUserCaptureSettings {
            if (state.value.isAutoFocus) setAutoFocus(false)
            setFocusDistance(distance)
        }
    }

    fun setHyperfocalFocusEnabled(enabled: Boolean) {
        updateUserCaptureSettings { setHyperfocalFocusEnabled(enabled) }
    }

    private fun updateUserCaptureSettings(update: Camera2Controller.() -> Unit) {
        cameraController.updateUserCaptureSettings(update) { settings ->
            viewModelScope.launch {
                userPreferencesRepository.update {
                    if (retainCaptureSettings) customCaptureSettings = settings
                }
            }
        }
    }

    fun setRetainCaptureSettings(enabled: Boolean) {
        cameraController.setCaptureSettingsRetention(enabled) { settings ->
            // 开关与快照同一次写入；关闭时一并清除已保存的参数
            viewModelScope.launch {
                userPreferencesRepository.update {
                    retainCaptureSettings = enabled
                    customCaptureSettings = settings.takeIf { enabled }
                }
            }
        }
    }

    /**
     * 设置变焦倍数
     */
    fun setZoomRatio(ratio: Float) {
        zoomRatioByMain = ratio
        val cameraInfo = state.value.getCurrentCameraInfo()
        setCameraControllerZoomRatio(ratio, cameraInfo)
    }

    private fun setZoomRatioForCamera(ratio: Float, cameraId: String) {
        zoomRatioByMain = ratio
        val cameraInfo = state.value.availableCameras.find { it.cameraId == cameraId }
        setCameraControllerZoomRatio(ratio, cameraInfo)
    }

    private fun setCameraControllerZoomRatio(ratio: Float, cameraInfo: CameraInfo?) {
        val displayIntrinsicZoomRatio = cameraInfo?.displayIntrinsicZoomRatio?.takeIf { it > 0f } ?: 1.0f
        cameraController.setZoomRatio(ratio / displayIntrinsicZoomRatio)
    }

    private fun CameraInfo.defaultVisibleZoomRatio(): Float {
        return displayIntrinsicZoomRatio.takeIf { it > 0f }
            ?: intrinsicZoomRatio.takeIf { it > 0f }
            ?: 1f
    }

    private fun syncVisibleZoomRatio() {
        val cameraState = cameraController.state.value
        val lensRatio = cameraState.getCurrentCameraInfo()?.defaultVisibleZoomRatio() ?: 1f
        zoomRatioByMain = lensRatio * cameraState.zoomRatio
    }

    private fun syncVendorCaptureSettingsToController() {
        val settings = userPreferencesRepository.current.vendorCaptureSettingsByLens
        if (cameraController.state.value.vendorCaptureSettingsByLens != settings) {
            cameraController.setVendorCaptureSettingsByLens(settings)
        }
        val customSettings = userPreferencesRepository.current.customVendorKeySettings
        if (cameraController.state.value.customVendorKeySettings != customSettings) {
            cameraController.setCustomVendorKeySettings(customSettings)
        }
    }

    /**
     * 设置画面比例
     */
    fun setAspectRatio(ratio: AspectRatio) {
        viewModelScope.launch {
            applyCameraFeatureUpdate(
                CameraFeatureUpdate(aspectRatio = SettingValue(ratio))
            )
        }
    }

    fun setTopSheetAspectRatios(ratios: List<AspectRatio>) {
        val sanitizedRatios = AspectRatio.sanitizeTopSheetRatios(ratios)
        if (state.value.aspectRatio !in sanitizedRatios) {
            setAspectRatio(sanitizedRatios.first())
        }
        viewModelScope.launch {
            userPreferencesRepository.update { topSheetAspectRatios = sanitizedRatios }
        }
    }

    fun addCustomAspectRatio(widthRatio: Int, heightRatio: Int) {
        val ratio = AspectRatio.custom(widthRatio, heightRatio)
        val customRatios = AspectRatio.sanitizeCustomRatios(userPreferencesRepository.current.customAspectRatios + ratio)
        viewModelScope.launch {
            userPreferencesRepository.update { customAspectRatios = customRatios }
            val selectedRatios = AspectRatio.sanitizeTopSheetRatios(userPreferencesRepository.current.topSheetAspectRatios + ratio)
            userPreferencesRepository.update { topSheetAspectRatios = selectedRatios }
        }
    }

    fun deleteCustomAspectRatio(ratio: AspectRatio) {
        val customRatios = userPreferencesRepository.current.customAspectRatios.filterNot { it.name == ratio.name }
        val selectedRatios = userPreferencesRepository.current.topSheetAspectRatios.filterNot { it.name == ratio.name }
        if (state.value.aspectRatio.name == ratio.name) {
            setAspectRatio(AspectRatio.RATIO_4_3)
        }
        viewModelScope.launch {
            userPreferencesRepository.update { customAspectRatios = customRatios }
            userPreferencesRepository.update { topSheetAspectRatios = selectedRatios }
        }
    }

    fun setCaptureMode(mode: CaptureMode) {
        setShootingMode(mode, useRaw = null)
    }

    /**
     * Applies the base capture mode and its RAW output together before reopening the camera.
     */
    fun setShootingMode(mode: CaptureMode, useRaw: Boolean?, ultraHighResolution: Boolean = false) {
        val current = state.value
        if (!mode.isAvailable || !current.canSwitchShootingMode()) return
        if (ultraHighResolution && (mode != CaptureMode.PHOTO || !current.ultraHighResolutionSupported)) return
        shootingModeSwitchJob?.cancel()
        val standardRaw = useRaw.takeUnless { ultraHighResolution }
        val rawNeedsUpdate = standardRaw != null &&
            (current.useRaw != standardRaw || userPreferencesRepository.current.useRaw != standardRaw)
        if (current.captureMode == mode && current.ultraHighResolutionEnabled == ultraHighResolution && !rawNeedsUpdate) return

        shootingModeSwitchJob = viewModelScope.launch {
            cameraLookMutex.withLock {
                applyCameraFeatureUpdate(
                    CameraFeatureUpdate(
                        captureMode = SettingValue(mode),
                        ultraHighResolution = ultraHighResolution,
                        useRaw = standardRaw?.let(::SettingValue),
                    )
                )
            }
        }
    }

    fun setVideoResolution(resolution: VideoResolutionPreset) {
        cameraController.setVideoResolution(resolution)
        val resolvedConfig = state.value.videoConfig
        reopenCamera()
        viewModelScope.launch {
            userPreferencesRepository.update {
                videoStabilizationMode = resolvedConfig.stabilizationMode
                videoResolution = resolvedConfig.resolution
                videoFps = resolvedConfig.fps
            }
        }
    }

    fun setVideoFps(fps: VideoFpsPreset) {
        cameraController.setVideoFps(fps)
        val resolvedConfig = state.value.videoConfig
        reopenCamera()
        viewModelScope.launch {
            userPreferencesRepository.update {
                videoStabilizationMode = resolvedConfig.stabilizationMode
                videoResolution = resolvedConfig.resolution
                videoFps = resolvedConfig.fps
            }
        }
    }

    fun setVideoAspectRatio(aspectRatio: VideoAspectRatio) {
        cameraController.setVideoAspectRatio(aspectRatio)
        reopenCamera()
        viewModelScope.launch {
            userPreferencesRepository.update { videoAspectRatio = aspectRatio }
        }
    }

    fun setVideoStabilizationMode(mode: com.hinnka.mycamera.video.VideoStabilizationMode) {
        if (state.value.videoRecordingState.isRecording || state.value.videoRecordingState.isProcessing) return
        viewModelScope.launch {
            userPreferencesRepository.update { videoStabilizationMode = mode }
        }
    }

    fun setPhotoPreviewStabilizationEnabled(enabled: Boolean) {
        cameraController.setPhotoPreviewStabilizationEnabled(enabled)
        val resolvedEnabled = state.value.photoPreviewStabilizationEnabled
        viewModelScope.launch {
            userPreferencesRepository.update { photoPreviewStabilizationEnabled = resolvedEnabled }
        }
    }

    fun setOppoSuperStabilizationEnabled(enabled: Boolean) {
        if (state.value.videoRecordingState.isRecording || state.value.videoRecordingState.isProcessing) return
        viewModelScope.launch {
            userPreferencesRepository.update { oppoSuperStabilizationEnabled = enabled }
        }
    }

    fun setVideoEnhancedStabilizationStrength(strength: Float) {
        cameraController.setVideoEnhancedStabilizationStrength(strength)
        viewModelScope.launch {
            userPreferencesRepository.update { videoEnhancedStabilizationStrength = strength }
        }
    }

    fun setVideoEnhancedStabilizationLookahead(lookahead: Int) {
        cameraController.setVideoEnhancedStabilizationLookahead(lookahead)
        viewModelScope.launch {
            userPreferencesRepository.update { videoEnhancedStabilizationLookahead = lookahead }
        }
    }

    fun setExternalLensStabilizationConfig(config: ExternalLensStabilizationConfig) {
        val normalized = config.normalized()
        cameraController.setExternalLensStabilizationConfig(normalized)
        viewModelScope.launch {
            userPreferencesRepository.update { externalLensStabilizationConfig = normalized }
        }
    }

    fun setVideoLogProfile(logProfile: VideoLogProfile) {
        cameraController.setVideoLogProfile(logProfile)
        reopenCamera()
        viewModelScope.launch {
            userPreferencesRepository.update { videoLogProfile = logProfile }
        }
        validateAndCancelNonMatchingVideoLut(logProfile)
    }

    fun setVideoLogLutMode(mode: VideoLogLutMode) {
        if (state.value.videoRecordingState.isRecording || state.value.videoRecordingState.isProcessing) return
        cameraController.setVideoLogLutMode(mode)
        viewModelScope.launch { userPreferencesRepository.update { videoLogLutMode = mode } }
    }

    /**
     * 验证并取消选择非匹配的视频 LUT
     * 如果当前处于视频模式且启用了 Log，若当前选中的 LUT 与 Log 格式不匹配，则取消该 LUT
     */
    private fun validateAndCancelNonMatchingVideoLut(logProfile: VideoLogProfile) {
        val look = currentLutLook.value
        val lutConfig = look.config ?: return
        val isSamsungLogPreview = look.id?.startsWith("samsung_log_") == true &&
            state.value.videoConfig.logLutMode == VideoLogLutMode.MONITOR_ONLY
        if (isSamsungLogPreview) return
        if (logProfile != VideoLogProfile.OFF && !logProfile.matchesLut(lutConfig.curve, lutConfig.colorSpace)) {
            PLog.d(TAG, "Cancelling active LUT [${lutConfig.title}] because it does not match video log profile [${logProfile.name}] colorSpace/curve")
            if (look.id == lutLookSelection.value.lutId) applyLut(CameraLookSelection.None)
            else publishLutLook(CameraLutLook.None)
        }
    }

    fun setVideoBitrate(bitrate: VideoBitratePreset) {
        cameraController.setVideoBitrate(bitrate)
        reopenCamera()
        viewModelScope.launch {
            userPreferencesRepository.update { videoBitrate = bitrate }
        }
    }

    fun setVideoRecordingPath(recordingPath: VideoRecordingPath, treeUri: String? = null) {
        cameraController.setVideoRecordingPath(recordingPath, treeUri)
        viewModelScope.launch {
            userPreferencesRepository.update {
                videoRecordingPath = recordingPath
                videoRecordingTreeUri = treeUri.takeIf { recordingPath == VideoRecordingPath.EXTERNAL_TREE }
            }
        }
    }

    fun setPhotoSavePath(savePath: PhotoSavePath, treeUri: String? = null) {
        viewModelScope.launch {
            userPreferencesRepository.update {
                photoSavePath = savePath
                photoSaveTreeUri = treeUri.takeIf { savePath == PhotoSavePath.EXTERNAL_TREE }
            }
        }
    }

    /**
     * 点击对焦
     */
    fun focusOnPoint(x: Float, y: Float, viewWidth: Int, viewHeight: Int) {
        if (viewWidth > 0 && viewHeight > 0) {
            com.hinnka.mycamera.camera.ProLabStore.recordTapFocus(x / viewWidth, y / viewHeight)
        }
        cameraController.focusOnPoint(x, y, viewWidth, viewHeight)
    }

    fun moveMeteringPoint(x: Float, y: Float, viewAspectRatio: Float) {
        cameraController.moveMeteringPoint(x, y, viewAspectRatio)
    }

    fun moveFocusPoint(x: Float, y: Float, viewAspectRatio: Float, finished: Boolean) {
        cameraController.moveFocusPoint(x, y, viewAspectRatio, finished)
    }

    fun mergeMeteringPoint() {
        cameraController.mergeMeteringPoint()
    }

    fun lockFocusOnPoint(x: Float, y: Float, viewWidth: Int, viewHeight: Int) {
        cameraController.lockFocusOnPoint(x, y, viewWidth, viewHeight)
    }

    fun unlockFocus() {
        cameraController.unlockFocus()
    }

    fun toggleFlash() {
        cameraController.setFlashMode(
            when (state.value.flashMode) {
                0 -> 1
                1 -> 2
                2 -> 0
                else -> 0
            }
        )
    }

    /**
     * 设置曝光自动模式
     */
    fun setAutoExposure(enabled: Boolean) {
        updateUserCaptureSettings { setAutoExposure(enabled) }
    }

    /**
     * 设置 ISO 自动模式
     */
    fun setIsoAuto(enabled: Boolean) {
        updateUserCaptureSettings { setIsoAuto(enabled) }
    }

    /**
     * 设置快门自动模式
     */
    fun setShutterSpeedAuto(enabled: Boolean) {
        updateUserCaptureSettings { setShutterSpeedAuto(enabled) }
    }

    /**
     * 设置白平衡模式
     */
    fun setAwbMode(mode: Int) {
        updateUserCaptureSettings { setAwbMode(mode) }
    }

    /**
     * 设置白平衡色温
     */
    fun setAwbTemperature(kelvin: Int) {
        updateUserCaptureSettings { setAwbTemperature(kelvin) }
    }

    fun setMeteringMode(mode: MeteringMode) {
        cameraController.setMeteringMode(mode)
        viewModelScope.launch {
            userPreferencesRepository.update { meteringMode = mode }
        }
    }

    // ==================== 计费相关方法 ====================

    /**
     * 发起购买
     */
    fun purchase(activity: android.app.Activity) {
        billingManager.purchase(activity)
    }

    // ==================== 自定义导入相关方法 ====================

    /**
     * 获取自定义导入管理器
     */
    fun getCustomImportManager() = contentRepository.getCustomImportManager()

    /**
     * 刷新自定义内容（在导入新的LUT或边框后调用）
     * StateFlow 会自动通知订阅者更新
     */
    fun refreshCustomContent() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                // 重新初始化内容仓库
                // StateFlow 会自动更新 availableLutList 和 availableFrameList
                contentRepository.refreshCustomContent()
            }
            PLog.d(TAG, "Custom content refreshed via ContentRepository")
        }
    }

    /**
     * 复制 LUT
     */
    fun copyLut(lut: LutInfo, copyName: String) {
        viewModelScope.launch {
            val newLutId = withContext(Dispatchers.IO) {
                contentRepository.getCustomImportManager().copyLut(lut, copyName)
            }
            if (newLutId != null) {
                withContext(Dispatchers.IO) {
                    // 同时复制色彩配方
                    val params = contentRepository.lutManager.loadColorRecipeParams(lut.id)
                    contentRepository.lutManager.saveColorRecipeParams(newLutId, params)

                    // 更新排序顺序：放在原版下面
                    val currentOrder = userPreferencesRepository.userPreferences.first().filterOrder.toMutableList()
                    if (currentOrder.isEmpty()) {
                        // 如果当前没有排序，则从当前列表初始化并插入
                        val allIds = availableLutList.map { it.id }.toMutableList()
                        val index = allIds.indexOf(lut.id)
                        if (index != -1) {
                            allIds.add(index + 1, newLutId)
                        } else {
                            allIds.add(newLutId)
                        }
                        userPreferencesRepository.update { filterOrder = allIds }
                    } else {
                        val index = currentOrder.indexOf(lut.id)
                        if (index != -1) {
                            currentOrder.add(index + 1, newLutId)
                        } else {
                            currentOrder.add(newLutId)
                        }
                        userPreferencesRepository.update { filterOrder = currentOrder }
                    }

                    // 刷新列表
                    contentRepository.refreshCustomContent()
                }
            }
        }
    }

    /**
     * 获取滤镜排序顺序
     */

    /**
     * 获取边框排序顺序
     */

    /**
     * 获取分类排序顺序
     */

    private val _lutSelectorMode = MutableStateFlow(LutSelectorMode.Style)
    val lutSelectorMode: StateFlow<LutSelectorMode> = _lutSelectorMode.asStateFlow()
    private var lutSelectorModeSelectionGeneration = 0

    init {
        val initializationGeneration = lutSelectorModeSelectionGeneration
        viewModelScope.launch {
            val persistedMode = userPreferencesRepository.userPreferences.first().lutSelectorMode
            if (lutSelectorModeSelectionGeneration == initializationGeneration) {
                _lutSelectorMode.value = persistedMode
            }
        }
    }

    /**
     * 保存分类排序顺序
     */
    fun saveCategoryOrder(order: List<String>) =
        viewModelScope.launch {
            userPreferencesRepository.update { categoryOrder = order }
        }

    suspend fun retainLutCategories(categories: List<String>) {
        userPreferencesRepository.update {
            categoryOrder = (categoryOrder + categories).filter { it.isNotBlank() }.distinct()
        }
    }

    fun setLutSelectorMode(mode: LutSelectorMode) {
        if (_lutSelectorMode.value == mode) return
        lutSelectorModeSelectionGeneration++
        _lutSelectorMode.value = mode
        viewModelScope.launch {
            userPreferencesRepository.update { lutSelectorMode = mode }
        }
    }

    // ==================== LUT 相关方法 ====================

    /**
     * 设置当前 LUT
     */
    fun setLut(lutId: String?) {
        selectLut(lutId, videoSlot = null)
    }

    private fun canSelectLut(lutId: String): Boolean {
        val cameraState = state.value
        val profile = cameraState.videoConfig.logProfile
        if (cameraState.captureMode != CaptureMode.VIDEO || !profile.isEnabled || lutId == "none") return true
        if (lutId.startsWith("samsung_log_") && cameraState.videoConfig.logLutMode == VideoLogLutMode.MONITOR_ONLY) return true
        val info = contentRepository.lutManager.getLutInfo(lutId) ?: return true
        return profile.matchesLut(info.inputCurve, info.inputColorSpace)
    }

    private var lutIntensitySaveJob: Job? = null

    fun updateLutIntensity(intensity: Float) {
        val look = currentLutLook.value
        val selection = lutLookSelection.value
        if (selection.presetRecipe != null || look.fromPreset || look.id == "none" || look.id != selection.lutId) return
        val updated = look.recipe.copy(lutIntensity = RecipeParam.LUT_INTENSITY.clamp(intensity))
        lutIntensitySaveJob?.cancel()
        lutIntensitySaveJob = viewModelScope.launch {
            delay(200)
            contentRepository.lutManager.saveColorRecipeParams(look.id, updated)
        }
    }

    fun setPhotoLut(lutId: String?) {
        selectLut(lutId, videoSlot = false)
    }

    fun setVideoLut(lutId: String?) {
        selectLut(lutId, videoSlot = true)
    }

    /** Applies a Pro Video preview LUT immediately to whichever slot is currently active. */
    fun setProVideoPreviewLut(lutId: String?) {
        selectLut(lutId, videoSlot = null)
    }

    private fun selectLut(lutId: String?, videoSlot: Boolean?) {
        val selection = CameraLookSelection(CameraPreset.normalizeLutId(lutId) ?: "none")
        viewModelScope.launch {
            cameraLookMutex.withLock {
                val prefs = userPreferencesRepository.latest()
                val activeVideoSlot = state.value.captureMode == CaptureMode.VIDEO && prefs.separateVideoLutEnabled
                val useVideoSlot = videoSlot ?: activeVideoSlot
                if (useVideoSlot == activeVideoSlot) {
                    if (videoSlot == null && !canSelectLut(selection.lutId)) return@withLock
                    applyLut(selection)
                }
                userPreferencesRepository.update {
                    if (useVideoSlot) videoLutId = selection.lutId else this.lutId = selection.lutId
                }
                if (!useVideoSlot) PhotonLookContract.notifyLookChanged(getApplication<Application>())
            }
        }
    }

    /** Applies a Video Tuning / Engine Look [ColorRecipeParams] directly to the live Video look. */
    fun applyLiveVideoTuningRecipe(recipe: ColorRecipeParams) {
        val current = _currentLutLook.value
        publishLutLook(current.copy(recipe = recipe))
    }

    fun setSeparateVideoLutEnabled(enabled: Boolean) {
        viewModelScope.launch {
            cameraLookMutex.withLock {
                val prefs = userPreferencesRepository.latest()
                if (prefs.separateVideoLutEnabled == enabled) return@withLock
                val initialVideoLutId = prefs.lutId ?: lutLookSelection.value.lutId
                userPreferencesRepository.update {
                    separateVideoLutEnabled = enabled
                    if (enabled && videoLutId == null) videoLutId = initialVideoLutId
                }
                if (state.value.captureMode == CaptureMode.VIDEO) {
                    resolveLookForMode(userPreferencesRepository.latest(), CaptureMode.VIDEO)?.let(::applyLut)
                }
            }
        }
    }

    private fun resolveLookForMode(preferences: UserPreferences, mode: CaptureMode): CameraLookSelection? {
        val lutManager = contentRepository.lutManager
        val photoLutId = preferences.lutId?.takeIf { it == "none" || lutManager.getLutInfo(it) != null }
        val videoLutId = preferences.videoLutId?.takeIf { it == "none" || lutManager.getLutInfo(it) != null }
        val lutId = resolveLutIdForCaptureMode(
            photoLutId = photoLutId,
            videoLutId = videoLutId,
            separateVideoLutEnabled = preferences.separateVideoLutEnabled,
            captureMode = mode,
            defaultLutId = lutManager.getAvailableLuts().firstOrNull { it.isDefault }?.id,
        ) ?: return null
        val presetRecipe = if (mode == CaptureMode.VIDEO && preferences.separateVideoLutEnabled && videoLutId != null) {
            preferences.videoPresetRecipe
        } else if (photoLutId != null) {
            preferences.photoPresetRecipe
        } else {
            null
        }
        return CameraLookSelection(lutId, presetRecipe)
    }

    private fun applyLut(request: CameraLookSelection): Job? {
        lutLoadJob?.cancel()
        val selection = request.takeIf { canSelectLut(it.lutId) } ?: CameraLookSelection.None
        val lutId = selection.lutId
        val presetRecipe = selection.presetRecipe
        _lutLookSelection.value = selection

        val currentState = state.value
        if (currentState.captureMode == CaptureMode.VIDEO && lutId != "none") {
            validateAndCancelNonMatchingVideoLut(currentState.videoConfig.logProfile)
            if (lutLookSelection.value.lutId != lutId) return null
        }
        val loadJob = viewModelScope.launch {
            val loadedLut = lutId.takeUnless { it == "none" }?.let { id ->
                withContext(Dispatchers.IO) { contentRepository.lutManager.loadLut(id) }
            }
            fun publishRecipe(recipe: ColorRecipeParams) {
                val activeState = state.value
                val profile = activeState.videoConfig.logProfile
                if (activeState.captureMode == CaptureMode.VIDEO && profile.isEnabled && loadedLut != null &&
                    !profile.matchesLut(loadedLut.curve, loadedLut.colorSpace)
                ) {
                    PLog.d(TAG, "Deselecting newly selected LUT [${loadedLut.title}] because it does not match video log profile [${profile.name}] colorSpace/curve")
                    applyLut(CameraLookSelection.None)
                    return
                }
                publishLutLook(CameraLutLook(lutId, loadedLut, recipe, presetRecipe != null))
            }
            if (presetRecipe != null) {
                publishRecipe(presetRecipe)
            } else {
                contentRepository.lutManager.getColorRecipeParams(lutId).collect(::publishRecipe)
            }
        }.also { lutLoadJob = it }
        // Only a preset load completes. The global recipe is observed until the selection changes.
        return loadJob.takeIf { presetRecipe != null }
    }

    private fun publishLutLook(look: CameraLutLook) {
        _currentLutLook.value = look
        cameraController.setLogLutActive(look.config?.curve?.isLog == true)
        cameraController.setLutEnabled(look.config != null)
    }

    /**
     * 预览下一个滤镜（不切换）
     */
    fun peekNextLut(): LutInfo? {
        val luts = selectableLutList
        if (luts.isEmpty()) return null
        val currentIndex = luts.indexOfFirst { it.id == lutLookSelection.value.lutId }
        val nextIndex = if (currentIndex == -1 || currentIndex == luts.size - 1) 0 else currentIndex + 1
        return luts[nextIndex]
    }

    /**
     * 预览上一个滤镜（不切换）
     */
    fun peekPreviousLut(): LutInfo? {
        val luts = selectableLutList
        if (luts.isEmpty()) return null
        val currentIndex = luts.indexOfFirst { it.id == lutLookSelection.value.lutId }
        val prevIndex = if (currentIndex <= 0) luts.size - 1 else currentIndex - 1
        return luts[prevIndex]
    }

    /**
     * 切换到下一个滤镜
     */
    fun switchToNextLut(): LutInfo? {
        val nextLut = peekNextLut() ?: return null
        setLut(nextLut.id)
        vibrationHelper.vibrate()
        return nextLut
    }

    /**
     * 切换到上一个滤镜
     */
    fun switchToPreviousLut(): LutInfo? {
        val previousLut = peekPreviousLut() ?: return null
        setLut(previousLut.id)
        vibrationHelper.vibrate()
        return previousLut
    }

    fun updateLut(reload: Boolean = false) {
        viewModelScope.launch {
            cameraLookMutex.withLock {
                val preferences = userPreferencesRepository.userPreferences.first()
                val look = resolveLookForMode(preferences, state.value.captureMode) ?: return@withLock
                if (reload || lutLookSelection.value != look) {
                    applyLut(look)
                }
            }
        }
    }

    fun setLocationTrackingForeground(foreground: Boolean) {
        locationTrackingForeground = foreground
        applyLocationTracking(userPreferencesRepository.current.saveLocation)
    }

    private fun applyLocationTracking(saveLocation: Boolean) {
        if (locationTrackingForeground && saveLocation) {
            locationManager.startUpdates()
        } else {
            locationManager.stopUpdates()
        }
    }

    fun setUseP3ColorSpace(enabled: Boolean) {
        cameraController.setUseP3ColorSpace(enabled)
        userPreferencesRepository.updateAsync { useP3ColorSpace = enabled }
        reopenCamera()
    }

    /**
     * 获取 LUT 信息
     */
    fun getLutInfo(id: String): LutInfo? {
        return contentRepository.lutManager.getLutInfo(id)
    }

    private fun capturePhotoThumbnails(settings: CaptureSettingsSnapshot) {
        val glView = glSurfaceView ?: run {
            previewThumbnail = null
            return
        }
        val rotation = capturePreviewThumbnailRotation()
        glView.capturePhotoPreviewFrames(
            onDisplayCaptured = { bitmap ->
                val thumbnail = rotatePreviewBitmapForCapture(bitmap, rotation)
                settings.displayThumbnail = thumbnail
                GalleryManager.updateProcessingThumbnail(settings.photoId, thumbnail)
                publishCapturedThumbnail(settings)
            },
            onOriginalCaptured = { bitmap ->
                val thumbnail = rotatePreviewBitmapForCapture(bitmap, rotation)
                settings.originalThumbnail = thumbnail
                previewThumbnail = thumbnail
            },
        )
    }

    /**
     * 从相机捕获预览帧并生成所有 LUT 的预览图
     */
    fun clearLookThumbnails() {
        ++thumbnailGeneration
        previewThumbnail = null
        presetThumbnailInput = null
    }

    fun generateThumbnail(onGenerated: ((Bitmap?) -> Unit)? = null) {
        clearLookThumbnails()
        val generation = thumbnailGeneration
        val glView = glSurfaceView
        if (glView == null) {
            onGenerated?.invoke(null)
            return
        }
        val cameraState = state.value
        val prefs = userPreferencesRepository.current
        val professional = cameraState.isRawCaptureEnabled && !prefs.phantomMode
        val lensId = cameraState.currentCameraId
        val thumbnailRotation = capturePreviewThumbnailRotation()
        cameraController.captureEnginePreviewSource { cameraSource ->
            glView.captureOriginalPreviewFrame { bitmap, raw ->
                viewModelScope.launch {
                    if (generation != thumbnailGeneration) {
                        bitmap.recycle()
                        onGenerated?.invoke(null)
                        return@launch
                    }
                    val thumbnail = rotatePreviewBitmapForCapture(bitmap, thumbnailRotation)
                    previewThumbnail = thumbnail
                    presetThumbnailInput = com.hinnka.mycamera.lut.PresetThumbnailInput(
                        bitmap = thumbnail,
                        professional = professional,
                        camera = cameraSource,
                        lensId = lensId,
                        filmTunings = prefs.rawSpectralFilmTuningsByStock.toMap(),
                        tone = resolveCaptureRawToneMappingParameters(
                            prefs, lensId, cameraState.getCurrentCameraInfo()?.sensorSizeGroup,
                        ),
                        raw = raw,
                        displayRotation = thumbnailRotation,
                    )
                    onGenerated?.invoke(thumbnail)
                }
            }
        }
    }

    private fun capturePreviewThumbnailRotation(): Float {
        val deviceRotation = OrientationObserver.captureRotationDegrees.toInt()
        val lensFacing = cameraController.getLensFacing()
        val baseRotation = if (lensFacing == CameraCharacteristics.LENS_FACING_FRONT) {
            (360 - deviceRotation) % 360
        } else {
            deviceRotation
        }
        val currentCameraId = cameraController.getCurrentCameraId()
        val orientationOffset = userPreferences.value.cameraOrientationOffsets[currentCameraId] ?: 0
        return ((baseRotation + orientationOffset) % 360).toFloat()
    }

    private fun rotatePreviewBitmapForCapture(bitmap: Bitmap, rotationDegrees: Float): Bitmap {
        if (rotationDegrees == 0f) {
            return bitmap
        }
        val sourceWidth = bitmap.width
        val sourceHeight = bitmap.height
        val rotated = BitmapUtils.rotate(bitmap, rotationDegrees)
        PLog.d(
            TAG,
            "Preview bitmap rotated for capture: ${sourceWidth}x${sourceHeight}, rotation=$rotationDegrees"
        )
        return rotated
    }

    suspend fun applyCaptureLook(bitmap: Bitmap, metadata: MediaMetadata): Bitmap = withContext(Dispatchers.IO) {
        val lut = metadata.lutId?.let(contentRepository.lutManager::loadLut) ?: return@withContext bitmap
        contentRepository.imageProcessor.applyLut(
            bitmap = bitmap,
            lutConfig = lut,
            colorRecipeParams = metadata.colorRecipeParams
        )
    }

    /** The display preview already includes its look; only composite the captured photo's frame. */
    suspend fun renderCaptureAnimationFrame(bitmap: Bitmap, metadata: MediaMetadata): Bitmap =
        withContext(Dispatchers.IO) {
            val context = getApplication<Application>()
            val frameId = metadata.frameId ?: return@withContext bitmap
            val manager = contentRepository.frameManager
            val template = manager.loadTemplate(frameId) ?: return@withContext bitmap
            val frameMetadata = manager.resolveFrameLocation(
                template,
                metadata.copy(
                    customProperties = metadata.customProperties.ifEmpty {
                        manager.loadCustomProperties(frameId)
                    }
                )
            )
            // FrameRenderer holds mutable Canvas/Paint state; do not share it with photo export.
            FrameRenderer(context, contentRepository.lutManager).render(bitmap, template, frameMetadata)
        }

    fun handleHistogramUpdate(histogram: IntArray) {
        cameraController.updateHistogram(histogram)
        if (histogram.isNotEmpty()) {
            val down = FloatArray(32)
            val step = (histogram.size / 32).coerceAtLeast(1)
            for (i in 0 until 32) {
                var sum = 0f
                val start = i * step
                val end = ((i + 1) * step).coerceAtMost(histogram.size)
                for (j in start until end) sum += histogram[j].toFloat()
                down[i] = sum / (end - start).coerceAtLeast(1)
            }
            _liveHistogramBins.value = down
        }
    }

    fun handleMeteringUpdate(totalWeight: Double, weightedSumLuminance: Double) {
        cameraController.calculateAutoMetering(totalWeight, weightedSumLuminance)
    }

    fun handleHighlightPointUpdate(x: Float, y: Float) {
        cameraController.updateHighlightPoint(x, y)
    }

    fun handleEyeFocusInputUpdate(frame: EyeFocusPreviewFrame) {
        val cameraState = state.value
        val acceptsEyeFocus = userPreferencesRepository.current.eyeFocusEnabled &&
            isEyeFocusRuntimeAvailable &&
            cameraState.isPreviewActive &&
            cameraState.isAutoFocus &&
            !cameraState.isHyperfocalFocusEnabled &&
            !cameraState.isCapturing &&
            (cameraState.focusPoint == null || cameraState.focusPointSource == FocusPointSource.EYE)
        if (!acceptsEyeFocus) {
            frame.bitmap.recycle()
            completeEyeFocusInput()
            return
        }

        if (
            !previewEyeFocusProcessor.processFrame(
                frame = frame,
                detectEyeTarget = acceptsEyeFocus,
                createFaceMask = false,
            )
        ) {
            frame.bitmap.recycle()
            completeEyeFocusInput()
        }
    }

    private fun handleEyeFocusTarget(target: PreviewEyeFocusProcessor.EyeTarget) {
        val cameraState = state.value
        if (
            !userPreferencesRepository.current.eyeFocusEnabled ||
            !isEyeFocusRuntimeAvailable ||
            !cameraState.isPreviewActive ||
            !cameraState.isAutoFocus ||
            cameraState.isHyperfocalFocusEnabled ||
            cameraState.isCapturing ||
            (cameraState.focusPoint != null && cameraState.focusPointSource == FocusPointSource.MANUAL)
        ) {
            return
        }

        cameraController.updateEyeFocusTarget(target.x, target.y, target.viewportAspectRatio)
        if (!cameraState.supportsPointAutoFocus) {
            return
        }

        val now = SystemClock.elapsedRealtime()
        val previousPoint = lastEyeFocusTriggerPoint
        val elapsed = now - lastEyeFocusTriggerElapsedMs
        val moved = previousPoint != null && hypot(
            target.x - previousPoint.first,
            target.y - previousPoint.second,
        ) >= EYE_FOCUS_MOVE_THRESHOLD
        val retryAfterFailure = cameraState.focusPointSource == FocusPointSource.EYE &&
            cameraState.focusSuccess == false && elapsed >= EYE_FOCUS_RETRY_INTERVAL_MS
        val periodicRefresh = previousPoint != null && elapsed >= EYE_FOCUS_REFRESH_INTERVAL_MS
        val shouldTrigger = previousPoint == null || moved || retryAfterFailure || periodicRefresh
        if (shouldTrigger && !cameraState.isFocusing && elapsed >= EYE_FOCUS_MIN_TRIGGER_INTERVAL_MS) {
            lastEyeFocusTriggerPoint = Pair(target.x, target.y)
            lastEyeFocusTriggerElapsedMs = now
            cameraController.focusOnNormalizedPoint(
                normX = target.x,
                normY = target.y,
                source = FocusPointSource.EYE,
                previewViewAspectRatio = target.viewportAspectRatio,
            )
        }
    }

    private fun completeEyeFocusInput() {
        isEyeFocusBusy = false
        glSurfaceView?.setEyeFocusBusy(false)
    }

    private fun resetEyeFocusTracking(cancelCameraFocus: Boolean, reason: String) {
        lastEyeFocusTriggerPoint = null
        lastEyeFocusTriggerElapsedMs = 0L
        if (cancelCameraFocus) {
            cameraController.cancelEyeFocus(reason)
        }
    }

    fun setFrame(frameId: String?) {
        if (currentFrameId == frameId) return
        currentFrameId = frameId
        viewModelScope.launch {
            applyCameraFeatureUpdate(
                CameraFeatureUpdate(frameId = SettingValue(frameId))
            )
        }
    }

    /**
     * 获取边框的自定义属性
     */
    suspend fun getFrameCustomProperties(frameId: String): Map<String, String> {
        return contentRepository.frameManager.loadCustomProperties(frameId)
    }

    /**
     * 保存边框的自定义属性
     */
    suspend fun saveFrameCustomProperties(frameId: String, properties: Map<String, String>) {
        contentRepository.frameManager.saveCustomProperties(frameId, properties)
    }

    fun loadFrameEditorDraft(frameId: String?, imageFrame: Boolean = false): FrameEditorDraft {
        return contentRepository.frameManager.createEditorDraft(frameId, imageFrame)
    }

    suspend fun saveFrameEditorDraft(draft: FrameEditorDraft): String? = withContext(Dispatchers.IO) {
        val savedId = contentRepository.frameManager.saveEditorDraft(draft)
        if (savedId != null) {
            contentRepository.refreshCustomContent()
        }
        savedId
    }

    fun importFrameEditorImage(uri: Uri, frameIdHint: String? = null): String? {
        return contentRepository.frameManager.importEditorFrameImage(uri, frameIdHint)
    }

    fun readFrameEditorImageDesignSize(path: String) =
        contentRepository.frameRenderer.readImageFrameDesignSize(path)

    suspend fun renderFrameEditorPreview(draft: FrameEditorDraft, selectionColor: Int? = null): Bitmap =
        withContext(Dispatchers.Default) {
            val source = FramePreviewFactory.createPreviewBitmap(draft.layout.designSize)
            val template = draft.toTemplate(draft.editableFrameId ?: draft.sourceFrameId ?: "preview_frame")
            val metadata = FramePreviewFactory.createPreviewMetadata(source.width, source.height)
            val selectedId = draft.effectiveSelectedElementId
            val selectedElement = template.elements.getOrNull(draft.elements.indexOfFirst { it.draftId == selectedId })
                ?: template.elementsTop?.getOrNull(draft.elementsTop.orEmpty().indexOfFirst { it.draftId == selectedId })
            val selection = if (selectionColor != null && selectedElement != null) {
                FramePreviewSelection(selectedElement, selectionColor)
            } else null
            var rendered: Bitmap? = null
            try {
                contentRepository.frameRenderer.render(source, template, metadata, selection).also { rendered = it }
            } finally {
                if (rendered !== source) source.recycle()
            }
        }

    // ==================== 延时拍摄和网格线相关方法 ====================

    /** 拍照模式：YUV 多帧降噪。 */
    fun setUseJpgMax(enabled: Boolean) {
        viewModelScope.launch {
            applyCameraFeatureUpdate(
                CameraFeatureUpdate(useJpgMax = SettingValue(enabled))
            )
        }
    }

    fun setJpgMultiFrameDenoiseFrameCount(count: Int) {
        val normalizedCount = MultiFrameConfig.normalizeDenoiseFrameCount(count)
        cameraController.setJpgMultiFrameDenoiseFrameCount(normalizedCount)
        viewModelScope.launch {
            userPreferencesRepository.update { jpgMultiFrameDenoiseFrameCount = normalizedCount }
        }
    }

    fun setJpgMultiFrameDenoiseOutputScale(scale: Float) {
        viewModelScope.launch {
            userPreferencesRepository.update { jpgMultiFrameDenoiseOutputScale = MultiFrameConfig.normalizeOutputScale(scale) }
        }
    }

    fun setHdrPlusFrameCount(count: Int) {
        val normalizedCount = MultiFrameConfig.normalizeHdrPlusFrameCount(
            count,
            bracketExposureEnabled = cameraController.state.value.hdrPlusBracketExposureEnabled,
        )
        viewModelScope.launch {
            userPreferencesRepository.update { hdrPlusFrameCount = normalizedCount }
        }
    }

    fun setHdrPlusBracketExposureEnabled(enabled: Boolean) {
        cameraController.setHdrPlusBracketExposureEnabled(enabled)
        viewModelScope.launch {
            userPreferencesRepository.update { hdrPlusBracketExposureEnabled = enabled }
        }
    }

    fun setHdrPlusLongFrameExposureEv(value: Float) {
        val normalized = MultiFrameConfig.normalizeLongFrameExposureEv(value)
        cameraController.setHdrPlusLongFrameExposureEv(normalized)
        viewModelScope.launch { userPreferencesRepository.update { hdrPlusLongFrameExposureEv = normalized } }
    }

    fun setHdrPlusShortFrameExposureEv(value: Float) {
        val normalized = MultiFrameConfig.normalizeShortFrameExposureEv(value)
        cameraController.setHdrPlusShortFrameExposureEv(normalized)
        viewModelScope.launch { userPreferencesRepository.update { hdrPlusShortFrameExposureEv = normalized } }
    }

    fun setRawMaxOutputScale(scale: Float) {
        userPreferencesRepository.updateAsync { rawMaxOutputScale = scale }
    }

    fun setRawOutputUpscaleMode(mode: RawOutputUpscaleMode) {
        userPreferencesRepository.updateAsync { rawOutputUpscaleMode = mode }
    }

    private fun shouldEnableLivePhoto(prefs: UserPreferences): Boolean {
        // RAWmax supports Live Photo. A saved JPGmax preference is inactive in RAW mode.
        val activeUseJpgMax = prefs.useJpgMax && !prefs.useRaw
        return prefs.useLivePhoto && !activeUseJpgMax && !prefs.useMultipleExposure &&
            prefs.captureMode.isPhoto
    }

    /**
     * 设置是否启用 Live Photo
     */
    fun setUseLivePhoto(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                applyCameraFeatureUpdate(
                    CameraFeatureUpdate(
                        useJpgMax = SettingValue(false),
                        useMultipleExposure = SettingValue(false),
                    )
                )
            }
            cameraController.setUseLivePhoto(enabled)
            userPreferencesRepository.update { useLivePhoto = enabled }
        }
    }

    /**
     * 切换延时拍摄档位（0s → 3s → 5s → 10s → 0s）
     */
    fun toggleTimer() {
        val currentTimer = state.value.timerSeconds
        val nextTimer = when (currentTimer) {
            0 -> 3
            3 -> 5
            5 -> 10
            10 -> 0
            else -> 0
        }
        cameraController.setTimerSeconds(nextTimer)
    }

    /**
     * 切换网格线显示
     */
    fun toggleGrid() {
        userPreferencesRepository.updateAsync { showGrid = !state.value.showGrid }
    }

    fun setGridStyle(style: GridStyle) {
        userPreferencesRepository.updateAsync { gridStyle = style }
    }

    /**
     * 切换 RAW 格式拍摄
     */
    fun toggleRaw() {
        val nextValue = !userPreferencesRepository.current.useRaw
        setUseRaw(nextValue)
    }

    fun setUseRaw(useRaw: Boolean) {
        viewModelScope.launch {
            applyCameraFeatureUpdate(
                CameraFeatureUpdate(useRaw = SettingValue(useRaw))
            )
        }
    }

    fun setRawPreviewStream(stream: RawPreviewStream) {
        userPreferencesRepository.updateAsync { rawPreviewStream = stream }
    }

    fun setRawCaptureFormat(format: RawCaptureFormat) {
        userPreferencesRepository.updateAsync { rawCaptureFormat = format }
    }

    // ==================== 新增设置项方法 ====================

    fun setEyeFocusEnabled(enabled: Boolean) {
        if (enabled && isEyeFocusRuntimeAvailable) {
            previewEyeFocusProcessor.prewarm()
        } else if (!enabled) {
            previewEyeFocusProcessor.resetTracking()
            resetEyeFocusTracking(cancelCameraFocus = true, reason = "disabled")
        }
        userPreferencesRepository.updateAsync { eyeFocusEnabled = enabled }
    }

    /**
     * 复制边框并把副本插入到原边框后面。
     */
    fun copyFrame(frame: FrameInfo, copyName: String) {
        viewModelScope.launch {
            val newFrameId = withContext(Dispatchers.IO) {
                contentRepository.getCustomImportManager().copyFrame(frame, copyName)
            }
            if (newFrameId != null) {
                withContext(Dispatchers.IO) {
                    val currentOrder = userPreferencesRepository.userPreferences.first().frameOrder.toMutableList()
                    if (currentOrder.isEmpty()) {
                        val allIds = availableFrameList.map { it.id }.toMutableList()
                        val index = allIds.indexOf(frame.id)
                        if (index != -1) {
                            allIds.add(index + 1, newFrameId)
                        } else {
                            allIds.add(newFrameId)
                        }
                        userPreferencesRepository.update { frameOrder = allIds }
                    } else {
                        val index = currentOrder.indexOf(frame.id)
                        if (index != -1) {
                            currentOrder.add(index + 1, newFrameId)
                        } else {
                            currentOrder.add(newFrameId)
                        }
                        userPreferencesRepository.update { frameOrder = currentOrder }
                    }
                    contentRepository.refreshCustomContent()
                }
            }
        }
    }

    fun importCaptureSound(isBurst: Boolean, uri: Uri) {
        updateCaptureSound(R.string.settings_shutter_sound_import_failed) {
            captureSoundRepository.import(isBurst, uri)
        }
    }

    fun resetCaptureSound(isBurst: Boolean) {
        updateCaptureSound(R.string.settings_shutter_sound_save_failed) {
            captureSoundRepository.reset(isBurst)
        }
    }

    private fun updateCaptureSound(errorMessage: Int, operation: suspend () -> Unit) {
        if (_captureSoundImporting.value) return
        _captureSoundImporting.value = true
        viewModelScope.launch {
            try {
                operation()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PLog.e(TAG, "Cannot update capture sound", e)
                _captureSoundErrors.emit(errorMessage)
            } finally {
                _captureSoundImporting.value = false
            }
        }
    }

    /**
     * 处理音量键按下
     * @return 是否消费了该事件
     */
    fun handleVolumeKey(isUp: Boolean): Boolean {
        val proAction = com.hinnka.mycamera.camera.ProLabStore.state.value.volumeKeyAction
        val currentTime = System.currentTimeMillis()
        if (proAction != com.hinnka.mycamera.camera.VolumeKeyAction.SHUTTER) {
            if (currentTime - lastVolumeKeyEventTime < VOLUME_KEY_DEBOUNCE_TIME) return true
            lastVolumeKeyEventTime = currentTime
            return when (proAction) {
                com.hinnka.mycamera.camera.VolumeKeyAction.ZOOM -> {
                    handleVolumeZoom(isUp)
                    true
                }
                com.hinnka.mycamera.camera.VolumeKeyAction.EXPOSURE_COMP -> {
                    val currentEV = state.value.exposureCompensation
                    val range = state.value.getExposureCompensationRange()
                    if (range.lower == 0 && range.upper == 0) return true
                    if (isUp && currentEV < range.upper) setExposureCompensation(currentEV + 1)
                    else if (!isUp && currentEV > range.lower) setExposureCompensation(currentEV - 1)
                    true
                }
                com.hinnka.mycamera.camera.VolumeKeyAction.AE_AF_LOCK -> {
                    val nextAuto = !state.value.isAutoFocus
                    setAutoFocus(nextAuto)
                    setAutoExposure(nextAuto)
                    true
                }
                com.hinnka.mycamera.camera.VolumeKeyAction.SHUTTER -> false
            }
        }
        val action = userPreferencesRepository.current.volumeKeyAction
        if (action == VolumeKeyAction.NONE) return false

        if (currentTime - lastVolumeKeyEventTime < VOLUME_KEY_DEBOUNCE_TIME) {
            return true // 还在冷却时间内，消费事件但不做处理
        }
        lastVolumeKeyEventTime = currentTime

        return when (action) {
            VolumeKeyAction.CAPTURE -> {
                capture()
                true
            }

            VolumeKeyAction.EXPOSURE_COMPENSATION -> {
                val currentEV = state.value.exposureCompensation
                val range = state.value.getExposureCompensationRange()
                if (range.lower == 0 && range.upper == 0) return true // 不支持曝光补偿

                if (isUp) {
                    if (currentEV < range.upper) {
                        setExposureCompensation(currentEV + 1)
                    }
                } else {
                    if (currentEV > range.lower) {
                        setExposureCompensation(currentEV - 1)
                    }
                }
                true
            }

            VolumeKeyAction.ZOOM -> {
                handleVolumeZoom(isUp)
                true
            }
        }
    }

    /**
     * 处理音量键变焦切换
     * 逻辑：切换到下一个/上一个 ZoomStop
     */
    private fun handleVolumeZoom(isUp: Boolean) {
        val currentState = state.value
        val availableCameras = currentState.availableCameras
        val currentCamera = currentState.getCurrentCameraInfo() ?: return

        // 1. 获取主摄
        val mainCamera = availableCameras.find {
            it.lensType == if (currentCamera.lensType == LensType.FRONT) LensType.FRONT else LensType.BACK_MAIN
        } ?: return

        // 2. 计算变焦档位 (逻辑同步自 ZoomControlBar.kt)
        val lensZoomStops = calculateLensZoomStops(availableCameras, currentCamera)
        val zoomStops = allZoomStops(
            lensZoomStops,
            mainCamera,
            currentCamera,
            userPreferences.value.customFocalLengths,
            userPreferences.value.hiddenFocalLengths
        )

        if (zoomStops.isEmpty()) return

        // 3. 找到当前或者最近的档位索引
        val currentZoomRatio = zoomRatioByMain
        var currentIndex = zoomStops.indexOfFirst { abs(it - currentZoomRatio) < 0.05f }

        if (currentIndex == -1) {
            // 如果不在已知档位，找到最近的一个
            currentIndex = zoomStops.indices.minByOrNull { abs(zoomStops[it] - currentZoomRatio) } ?: 0
        }

        // 4. 计算下一个索引
        val nextIndex = if (isUp) {
            (currentIndex + 1).coerceAtMost(zoomStops.lastIndex)
        } else {
            (currentIndex - 1).coerceAtLeast(0)
        }

        if (nextIndex != currentIndex) {
            val targetZoom = zoomStops[nextIndex]

            if (isCurrentLensCustomZoomRatioStop(targetZoom)) {
                setZoomRatio(targetZoom)
                return
            }

            // 5. 检查是否需要切换镜头 (逻辑同步自 ZoomControlBar.kt)
            val optimalLens = findOptimalLens(targetZoom, availableCameras, currentCamera.cameraId)
            if (optimalLens != null && optimalLens.cameraId != currentCamera.cameraId) {
                switchToLensAndSetZoomRatio(optimalLens.cameraId, targetZoom)
            } else {
                setZoomRatio(targetZoom)
            }
        }
    }

    /**
     * 计算变焦档位
     */
    fun calculateLensZoomStops(
        cameras: List<CameraInfo>,
        currentCamera: CameraInfo?
    ): List<Float> {
        val stops = mutableListOf<Float>()

        val filter: (CameraInfo) -> Boolean = if (currentCamera?.lensType == LensType.FRONT) {
            { it.lensType == LensType.FRONT }
        } else {
            { it.lensType != LensType.FRONT && it.lensType != LensType.BACK_MACRO }
        }

        // 添加各个镜头的固有变焦比例
        cameras.filter(filter).forEach { camera ->
            val displayZoomRatio = camera.displayIntrinsicZoomRatio
            if (displayZoomRatio > 0) {
                // 避免添加极其接近的变焦倍率（例如 1.0 和 1.0006）
                if (stops.none { abs(it - displayZoomRatio) < 0.01f }) {
                    stops.add(displayZoomRatio)
                }
            }
        }
        return stops.sorted()
    }

    /**
     * 计算变焦档位
     */
    fun allZoomStops(
        lensZoomStops: List<Float>,
        mainCamera: CameraInfo?,
        currentCamera: CameraInfo?,
        customFocalLengths: List<Float> = emptyList(),
        hiddenFocalLengths: List<Float> = emptyList()
    ): List<Float> {
        val stops = mutableListOf<Float>()

        if (currentCamera?.lensType == LensType.FRONT) {
            stops.addAll(lensZoomStops)
            if (stops.none { abs(it - 2f) <= 0.1f }) {
                stops.add(2f)
            }
            customFocalLengths.forEach { value ->
                CustomFocalLengthValue.toZoomRatio(value, mainCamera, currentCamera)?.let { zoom ->
                    if (stops.none { abs(it - zoom) <= 0.01f }) {
                        stops.add(zoom)
                    }
                }
            }
            return stops.sorted()
        }

        mainCamera ?: return lensZoomStops.sorted()

        // 1. 添加并过滤原生镜头焦段
        if (mainCamera.focalLength35mmEquivalent > 0) {
            val filteredLensStops = lensZoomStops.filter { zoom ->
                val fl = zoom * mainCamera.focalLength35mmEquivalent
                hiddenFocalLengths.none { abs(it - fl) < 0.5f }
            }
            stops.addAll(filteredLensStops)
        } else {
            stops.addAll(lensZoomStops)
        }

        addDefaultMinimumZoomStop(stops, lensZoomStops, mainCamera, hiddenFocalLengths)

        // 2. 添加自定义焦段/倍率 (不参与隐藏过滤)
        customFocalLengths.forEach { value ->
            CustomFocalLengthValue.toZoomRatio(value, mainCamera, currentCamera)?.let { zoom ->
                if (stops.none { abs(it - zoom) <= 0.01f }) {
                    stops.add(zoom)
                }
            }
        }

        return stops.sorted()
    }

    private fun addDefaultMinimumZoomStop(
        stops: MutableList<Float>,
        lensZoomStops: List<Float>,
        mainCamera: CameraInfo,
        hiddenFocalLengths: List<Float> = emptyList()
    ) {
        val mainZoom = mainCamera.displayIntrinsicZoomRatio
        val hasSmallerLens = lensZoomStops.any { it < mainZoom - 0.01f }
        val minimumZoom = mainCamera.minZoom * mainZoom

        if (hasSmallerLens || minimumZoom >= mainZoom - 0.01f) return

        val isHidden = if (mainCamera.focalLength35mmEquivalent > 0) {
            val minimumFocalLength = minimumZoom * mainCamera.focalLength35mmEquivalent
            hiddenFocalLengths.any { abs(it - minimumFocalLength) < 0.5f }
        } else {
            false
        }

        if (!isHidden && stops.none { abs(it - minimumZoom) <= 0.01f }) {
            stops.add(minimumZoom)
        }
    }

    /**
     * 根据变焦倍率找到最佳镜头
     */
    fun findOptimalLens(
        targetZoom: Float,
        cameras: List<CameraInfo>,
        currentCameraId: String
    ): CameraInfo? {
        if (isVideoLensLocked()) {
            return cameras.firstOrNull { it.cameraId == currentCameraId }
        }
        val currentLensType = cameras.find { it.cameraId == currentCameraId }?.lensType
        val zoomableCameras =
            cameras.filter { if (currentLensType == LensType.FRONT) it.lensType == LensType.FRONT else (it.lensType != LensType.FRONT && it.lensType != LensType.BACK_MACRO) }
        if (zoomableCameras.isEmpty()) return null
        val candidates = zoomableCameras
            .filter { it.displayIntrinsicZoomRatio <= targetZoom + 0.01f }
        val bestZoom = candidates.maxOfOrNull { it.displayIntrinsicZoomRatio }
            ?: zoomableCameras.minOfOrNull { it.displayIntrinsicZoomRatio }
            ?: return null
        val tiedCandidates = candidates.filter { abs(it.displayIntrinsicZoomRatio - bestZoom) <= 0.01f }
            .ifEmpty { zoomableCameras.filter { abs(it.displayIntrinsicZoomRatio - bestZoom) <= 0.01f } }
        return tiedCandidates.firstOrNull { it.cameraId == currentCameraId }
            ?: tiedCandidates.firstOrNull()
    }

    fun isCurrentLensCustomZoomRatioStop(targetZoom: Float): Boolean {
        val currentState = state.value
        val currentCamera = currentState.getCurrentCameraInfo() ?: return false
        val mainCamera = currentState.availableCameras.find {
            it.lensType == if (currentCamera.lensType == LensType.FRONT) LensType.FRONT else LensType.BACK_MAIN
        } ?: return false
        return userPreferences.value.customFocalLengths.any { value ->
            CustomFocalLengthValue.isZoomRatio(value) &&
                    abs((CustomFocalLengthValue.toZoomRatio(value, mainCamera, currentCamera) ?: return@any false) - targetZoom) <= 0.01f
        }
    }

    fun isVideoLensLocked(): Boolean {
        val currentState = state.value
        return currentState.videoConfig.shouldLockLens(
            captureMode = currentState.captureMode,
            isRecording = currentState.videoRecordingState.isRecording
        )
    }

    fun addCustomFocalLength(focalLength: Float) {
        viewModelScope.launch {
            val prefs = userPreferencesRepository.userPreferences.first()
            val list = prefs.customFocalLengths.toMutableList()
            if (list.none { CustomFocalLengthValue.matches(it, focalLength) }) {
                list.add(focalLength)
                userPreferencesRepository.update { customFocalLengths = list.sortedBy { CustomFocalLengthValue.sortKey(it, state.value.getCurrentCameraInfo()) } }
            }
        }
    }

    fun removeCustomFocalLength(focalLength: Float) {
        viewModelScope.launch {
            val prefs = userPreferencesRepository.userPreferences.first()
            val list = prefs.customFocalLengths.toMutableList()
            list.removeAll { CustomFocalLengthValue.matches(it, focalLength) }
            userPreferencesRepository.update { customFocalLengths = list }

            // 如果删除了当前的默认焦段，重置为0
            if (CustomFocalLengthValue.matches(userPreferencesRepository.latest().defaultFocalLength, focalLength)) {
                userPreferencesRepository.update { defaultFocalLength = 0f }
            }
        }
    }

    fun toggleFocalLengthVisibility(focalLength: Float) {
        viewModelScope.launch {
            val prefs = userPreferencesRepository.userPreferences.first()
            val list = prefs.hiddenFocalLengths.toMutableList()
            val index = list.indexOfFirst { abs(it - focalLength) < 0.5f }
            if (index != -1) {
                list.removeAt(index)
            } else {
                list.add(focalLength)
                // 如果隐藏了当前的默认焦段，重置默认焦段为0
                if (abs(userPreferencesRepository.latest().defaultFocalLength - focalLength) < 0.5f) {
                    userPreferencesRepository.update { defaultFocalLength = 0f }
                }
            }
            userPreferencesRepository.update { hiddenFocalLengths = list }
        }
    }

    fun setRawProfile(rawProfile: RawProfile) {
        viewModelScope.launch {
            userPreferencesRepository.update {
                colorSpace = rawProfile.colorSpace
                logCurve = rawProfile.logCurve
                rawLuts = rawLuts + (rawProfile.logCurve.name to rawProfile.rawLut)
            }
        }
    }

    /**
     * 为指定颜色推荐最合适的 LUT 列表
     */
    suspend fun recommendLutsForColor(color: Int): List<LutInfo> = withContext(Dispatchers.IO) {
        contentRepository.lutManager.recommendLutsForColor(color)
    }

    fun setVendorCaptureSettings(lensId: String, settings: VendorCaptureSettings) {
        viewModelScope.launch {
            if (lensId.isBlank()) return@launch
            userPreferencesRepository.update {
                vendorCaptureSettingsByLens = vendorCaptureSettingsByLens.withSettings(lensId, settings)
            }
        }
    }

    fun upsertCustomVendorKey(key: CustomVendorKey) {
        viewModelScope.launch {
            userPreferencesRepository.update { customVendorKeySettings = customVendorKeySettings.upsert(key) }
        }
    }

    fun removeCustomVendorKey(id: String) {
        viewModelScope.launch {
            userPreferencesRepository.update { customVendorKeySettings = customVendorKeySettings.remove(id) }
        }
    }

    /**
     * 设置摄像头方向偏移
     * @param cameraId 摄像头 ID
     * @param offset 旋转偏移角度 (0, 90, 180, 270)
     */
    fun setCameraOrientationOffset(cameraId: String, offset: Int) {
        require(offset in listOf(0, 90, 180, 270)) { "Offset must be 0, 90, 180, or 270" }
        viewModelScope.launch {
            userPreferencesRepository.update {
                cameraOrientationOffsets = cameraOrientationOffsets + (cameraId to offset)
            }
        }
    }

    fun getPhotoResolutionOptions(camera: CameraInfo): Camera2Controller.PhotoResolutionOptions {
        return cameraController.getPhotoResolutionOptions(camera)
    }

    fun setPhotoPreviewResolution(cameraId: String, size: android.util.Size?) {
        viewModelScope.launch {
            userPreferencesRepository.update {
                photoPreviewResolutions = if (size == null) {
                    photoPreviewResolutions - cameraId
                } else {
                    photoPreviewResolutions + (cameraId to size)
                }
            }
        }
    }

    fun setPhotoCaptureResolution(cameraId: String, size: android.util.Size?) {
        viewModelScope.launch {
            userPreferencesRepository.update {
                photoCaptureResolutions = if (size == null) {
                    photoCaptureResolutions - cameraId
                } else {
                    photoCaptureResolutions + (cameraId to size)
                }
            }
        }
    }

    fun saveZoomDisplayMode(mode: ZoomDisplayMode) {
        viewModelScope.launch {
            userPreferencesRepository.update { zoomDisplayMode = mode.name }
        }
    }

    fun setCustomLensIds(value: String) {
        viewModelScope.launch {
            val lensIds = value.split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            userPreferencesRepository.update { customLensIds = lensIds }
            cameraController.refreshCameraList()
        }
    }

    fun setLensIdBlacklist(value: String) {
        viewModelScope.launch {
            val lensIds = value.split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            userPreferencesRepository.update { lensIdBlacklist = lensIds }
            cameraController.refreshCameraList()
        }
    }

    fun addIszLensConfig(
        baseCameraId: String,
        iszZoomRatio: Float,
        isMacro: Boolean,
        portraitRawBlackBorderCrop: RawBlackBorderCrop,
        rawDngMetadataCorrections: IszRawDngMetadataCorrections,
        settings: VendorCaptureSettings
    ) {
        viewModelScope.launch {
            val normalizedBaseCameraId = baseCameraId.trim()
            if (normalizedBaseCameraId.isEmpty() || !iszZoomRatio.isFinite() || iszZoomRatio < 1f) return@launch

            val baseCamera = state.value.availableCameras.firstOrNull {
                it.cameraId == normalizedBaseCameraId && !it.isVirtualIszLens
            } ?: return@launch
            val config = IszLensConfig(
                baseCameraId = normalizedBaseCameraId,
                iszZoomRatio = iszZoomRatio,
                isMacro = isMacro,
                rawBlackBorderCrop = IszLensConfig.portraitCropToSensor(
                    portraitCrop = portraitRawBlackBorderCrop,
                    sensorRotation = baseCamera.sensorOrientation,
                ),
                vendorCaptureProfileId = settings.toVirtualLensProfileId()
            )
            userPreferencesRepository.update {
                val assigned = config.withAssignedCameraId(iszLensConfigs, iszLensIdAliases)
                iszLensConfigs = iszLensConfigs.filterNot { it.legacyCameraId == assigned.legacyCameraId } + assigned
                iszLensIdAliases = iszLensIdAliases + (assigned.legacyCameraId to assigned.virtualCameraId)
                vendorCaptureSettingsByLens = vendorCaptureSettingsByLens.withSettings(assigned.virtualCameraId, settings)
                putRawDngMetadataCorrections(assigned.virtualCameraId, rawDngMetadataCorrections)
            }
            cameraDiscovery.clearCache()
            cameraController.refreshCameraList()
        }
    }

    fun removeIszLensConfig(config: IszLensConfig) {
        viewModelScope.launch {
            userPreferencesRepository.update {
                iszLensConfigs = iszLensConfigs.filterNot { it.virtualCameraId == config.virtualCameraId }
                vendorCaptureSettingsByLens = vendorCaptureSettingsByLens.withSettings(config.virtualCameraId, VendorCaptureSettings.Empty)
                removeRawDngMetadataCorrections(config.virtualCameraId)
            }
            cameraDiscovery.clearCache()
            cameraController.refreshCameraList()
        }
    }

    private val cameraDiscovery by lazy { CameraDiscovery(getApplication()) }

    suspend fun discoverMainCameraIdOptions(): List<String> = withContext(Dispatchers.IO) {
        cameraDiscovery.discoverMainCameraIdOptions()
    }

    suspend fun discoverMacroCameraIdOptions(): List<String> = withContext(Dispatchers.IO) {
        cameraDiscovery.discoverMacroCameraIdOptions()
    }

    fun refreshCameraDiscoveryCacheAndList() {
        cameraDiscovery.clearCache()
        cameraController.refreshCameraList()
    }

    fun setPreferredMainCameraId(cameraId: String?) {
        viewModelScope.launch {
            userPreferencesRepository.update { preferredMainCameraId = cameraId }
            cameraDiscovery.clearCache()
            cameraController.refreshCameraList()
        }
    }

    fun setPreferredMacroCameraId(cameraId: String?) {
        viewModelScope.launch {
            userPreferencesRepository.update { preferredMacroCameraId = cameraId }
            cameraDiscovery.clearCache()
            cameraController.refreshCameraList()
        }
    }

    fun setLogicalCameraBindingWhitelist(value: String) {
        viewModelScope.launch {
            userPreferencesRepository.update {
                logicalCameraBindingWhitelist = value.split(",")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
            }
            cameraDiscovery.clearCache()
            cameraController.refreshCameraList()
        }
    }

    /**
     * 首次打开 CameraDevice 前选择默认焦段，避免先打开主摄再切换。
     */
    private fun applyStartupDefaultFocalLength(focalLength: Float) {
        val currentState = state.value
        val availableCameras = currentState.availableCameras
        val currentCamera = currentState.getCurrentCameraInfo() ?: return

        // 找到主摄来计算变焦倍率
        val mainCamera = availableCameras.find {
            it.lensType == if (currentCamera.lensType == LensType.FRONT) LensType.FRONT else LensType.BACK_MAIN
        } ?: return

        val targetZoom = CustomFocalLengthValue.toZoomRatio(focalLength, mainCamera, currentCamera) ?: return

        if (CustomFocalLengthValue.isZoomRatio(focalLength)) {
            setZoomRatio(targetZoom)
            PLog.d(
                TAG,
                "Applied default focal length: ${CustomFocalLengthValue.displayText(focalLength)} " +
                        "on current lens ${currentCamera.cameraId} (zoom: $targetZoom)"
            )
            return
        }

        // 找到该变焦倍率下的最佳镜头
        val optimalLens = findOptimalLens(targetZoom, availableCameras, currentCamera.cameraId)
        if (optimalLens != null && optimalLens.cameraId != currentCamera.cameraId) {
            cameraController.switchToCameraId(optimalLens.cameraId)
            setZoomRatioForCamera(targetZoom, optimalLens.cameraId)
        } else {
            setZoomRatio(targetZoom)
        }
        PLog.d(TAG, "Applied default focal length: ${CustomFocalLengthValue.displayText(focalLength)} (zoom: $targetZoom)")
    }

    /**
     * 获取摄像头方向偏移
     * @param cameraId 摄像头 ID
     * @return 旋转偏移角度的 Flow
     */
    fun getCameraOrientationOffset(cameraId: String): Flow<Int> {
        return userPreferencesRepository.userPreferences.map { prefs ->
            prefs.cameraOrientationOffsets[cameraId] ?: 0
        }
    }

    fun isFrameOpticallyInverted(timestampNs: Long): Boolean =
        cameraController.isFrameOpticallyInverted(timestampNs)

    /**
     * 保存图片
     */
    private suspend fun saveImage(
        image: SafeImage,
        captureInfo: CaptureInfo,
        characteristics: CameraCharacteristics?,
        captureResult: CaptureResult?,
        settings: CaptureSettingsSnapshot,
    ) {
        try {
            PLog.d(TAG, "saveImage started - dimensions: ${image.width}x${image.height}, format: ${image.format}")
            val context = getApplication<Application>()

            // 保存当前配置信息
            val lutIdToSave = settings.lutId
            val aspectRatio = settings.state.aspectRatio
            val frameIdToSave = settings.frameId
            val shouldAutoSave = settings.preferences.autoSaveAfterCapture && !suppressAutoSaveForStack
            val userPrefs: UserPreferences? = settings.preferences
            val isRawCapture = isRawCaptureFormat(image.format)
            val tuningEngine = if (settings.state.isProfessionalMode || _macroModeState.value.enabled) {
                resolveCaptureRawRenderingEngine(userPrefs)
            } else {
                RawRenderingEngine.Standard
            }
            val sharpeningValue = resolveCaptureSharpening(
                isRawCapture = isRawCapture,
                tuning = settings.rawTuningSettings,
                isUltraHighResolution = captureInfo.isUltraHighResolutionRaw,
                engine = tuningEngine,
            )
            val denoiseStrengths = resolveCaptureDenoiseStrengths(
                isRawCapture = isRawCapture,
                isMergedCapture = false,
                tuning = settings.rawTuningSettings,
                isUltraHighResolution = captureInfo.isUltraHighResolutionRaw,
                engine = tuningEngine,
            )
            val noiseReductionValue = denoiseStrengths.editableLuma
            val chromaNoiseReductionValue = denoiseStrengths.editableChroma
            val photoQualityValue = settings.preferences.photoQuality
            val droModeString = settings.preferences.droMode
            val droModeForProcessing =
                RawProcessingPreferences.DROMode.fromPersistedName(droModeString)
            val currentCameraId = settings.cameraId

            // 计算旋转角度
            val sensorOrientation = settings.sensorOrientation
            val lensFacing = settings.lensFacing
            val deviceRotation = settings.deviceRotation

            // 基础旋转角度计算
            val baseRotation = if (lensFacing == CameraCharacteristics.LENS_FACING_FRONT) {
                (sensorOrientation - deviceRotation + 360) % 360
            } else {
                (sensorOrientation + deviceRotation) % 360
            }

            // 获取用户配置的摄像头方向偏移
            val orientationOffset = settings.photoOrientationOffset(captureInfo)

            // 应用方向偏移
            val rotation = (baseRotation + orientationOffset) % 360

            val shouldMirror = lensFacing == CameraCharacteristics.LENS_FACING_FRONT &&
                    settings.preferences.mirrorFrontCamera

            val baselineTarget = if (isRawCapture) {
                BaselineColorCorrectionTarget.RAW
            } else {
                null
            }
            val engineMetadata = resolveCaptureEngineMetadata(
                userPrefs = userPrefs,
                isProfessionalMode = settings.state.isProfessionalMode,
                cameraId = currentCameraId,
                sensorSizeGroup = settings.sensorSizeGroup,
            )
            val defaultHdrEffectEnabled = defaultHdrEffectEnabled(
                hasEmbeddedGainmap = false,
                userPrefs = userPrefs,
            )
            val baselineMetadata = resolveBaselineMetadata(baselineTarget, userPrefs)
            val effectiveRawAutoExposure = resolveEffectiveRawAutoExposure(userPrefs)
            val captureExposureBias = settings.state.exposureBias
            val captureExposureCompensationEv = captureInfo.exposureCompensation ?: 0f
            val resolvedCharacteristics = characteristics ?: run {
                PLog.e(TAG, "Failed to save image: camera characteristics unavailable")
                return
            }
            val cfaCorrectionMode = captureInfo.ultraHighResolutionCfaMode
                ?: userPrefs?.rawCfaCorrectionModes?.get(currentCameraId)
                ?: RawCfaCorrection.MODE_DEFAULT

            // 创建统一的 PhotoMetadata，包含编辑配置和拍摄信息
            val metadata = MediaMetadata(
                lutId = lutIdToSave,
                frameId = frameIdToSave,
                colorRecipeParams = settings.recipe,
                photoColorRecipeEdits = settings.photoColorRecipeEdits,
                baselineTarget = baselineMetadata?.first,
                baselineLutId = baselineMetadata?.second,
                baselineColorRecipeParams = baselineMetadata?.third,
                sharpening = sharpeningValue,
                noiseReduction = noiseReductionValue,
                chromaNoiseReduction = chromaNoiseReductionValue,
                rawDenoiseValue = denoiseStrengths.bakedLuma,
                rawChromaDenoiseValue = denoiseStrengths.bakedChroma,
                captureNoiseReductionLevel = settings.state.photoNoiseReductionLevel,
                rawDcpId = userPrefs?.rawDcpId,
            rawCalibrationDcpId = userPrefs?.rawCalibrationDcpIdForLens(currentCameraId),
                rawHncsProfileId = userPrefs?.rawHncsProfileId,
                rawHncsRenderIntent = userPrefs?.rawHncsRenderIntent
                    ?: HncsRenderIntent.Standard,
                rawHncsFilmCurveMode = userPrefs?.rawHncsFilmCurveMode
                    ?: HncsFilmCurveMode.Standard,
                rawExposureCompensation = userPrefs?.rawExposureCompensation ?: 0f,
                rawAutoExposure = effectiveRawAutoExposure,
                customProperties = RawCaptureExposureCompensationMetadata.write(
                    rawProcessingMetadataProperties(userPrefs),
                    captureExposureCompensationEv,
                ),
                rawHighlightsAdjustment = userPrefs?.rawHighlightsAdjustment ?: 0f,
                rawShadowsAdjustment = userPrefs?.rawShadowsAdjustment ?: 0f,
                rawBlackPointCorrection = userPrefs?.rawBlackPointCorrection ?: 0f,
                rawWhitePointCorrection = userPrefs?.rawWhitePointCorrection ?: 0f,
                rawLensShadingCorrectionEnabled = userPreferencesRepository.latest().rawLensShadingCorrectionEnabled,
                rawBlackLevelMode = userPrefs?.rawBlackLevelModes?.get(currentCameraId) ?: "Default",
                rawCustomBlackLevel = userPrefs?.rawCustomBlackLevels?.get(currentCameraId) ?: 0f,
                rawWhiteLevelMode = userPrefs?.rawWhiteLevelModes?.get(currentCameraId)
                    ?: RawWhiteLevelCorrection.MODE_DEFAULT,
                rawCustomWhiteLevel = userPrefs?.rawCustomWhiteLevels?.get(currentCameraId) ?: 0f,
                rawCfaCorrectionMode = cfaCorrectionMode,
                cameraId = currentCameraId,
                rawBlackBorderCrop = settings.blackBorderCrop,
                rawRenderingEngine = engineMetadata.engine,
                rawToneMappingParameters = engineMetadata.toneMappingParameters,
                rawOutputUpscaleMode = settings.rawTuningSettings.rawOutputUpscaleMode,
                spectralFilmStock = engineMetadata.spectralFilmStock,
                spectralFilmPrint = engineMetadata.spectralFilmPrint,
                spectralFilmParameters = engineMetadata.spectralFilmParameters,
                fotufilmDocument = engineMetadata.fotufilmDocument,
                width = image.width,
                height = image.height,
                ratio = aspectRatio,
                rotation = rotation,
                deviceModel = DeviceUtil.model,
                brand = captureInfo.make,
                dateTaken = captureInfo.captureTime,
                latitude = captureInfo.latitude,
                longitude = captureInfo.longitude,
                altitude = captureInfo.altitude,
                iso = captureInfo.iso,
                shutterSpeed = captureInfo.formatExposureTime(),
                focalLength = captureInfo.formatFocalLength(),
                focalLength35mm = captureInfo.formatFocalLength35mm(),
                aperture = captureInfo.formatAperture(),
                exposureBias = captureExposureBias,
                droMode = droModeString,
                isMirrored = shouldMirror,
                colorSpace = captureInfo.colorSpace,
                computationalAperture = settings.computationalAperture,
                computationalBokehStyle = settings.preferences.defaultBokehStyle.persistedName,
                computationalDepthModel = settings.computationalDepthModel?.await(),
                focusPointX = settings.state.focusPoint?.first,
                focusPointY = settings.state.focusPoint?.second,
                manualHdrEffectEnabled = defaultHdrEffectEnabled,
            )

            val livePhotoVideoDeferred = settings.livePhotoVideo
            val photoId =
                GalleryManager.preparePhoto(
                    context,
                    metadata,
                    captureResult,
                    settings.displayThumbnail,
                    settings.state.isLivePhotoEnabled,
                    1.0f,
                    includeCropRegionInOutputSize = shouldIncludeCropRegionInOutputSize(image.format),
                    photoId = settings.photoId,
                )
            if (photoId == null) {
                PLog.e(TAG, "Failed to save image")
                return
            }

            withContext(Dispatchers.IO) {
                GalleryManager.saveVideo(context, photoId, livePhotoVideoDeferred)

                GalleryManager.savePhoto(
                    context,
                    photoId,
                    image,
                    settings.originalThumbnail,
                    rotation,
                    aspectRatio,
                    resolvedCharacteristics,
                    captureResult,
                    shouldAutoSave,
                    contentRepository.photoProcessor,
                    sharpeningValue,
                    noiseReductionValue,
                    chromaNoiseReductionValue,
                    photoQualityValue,
                    exposureBias = captureExposureBias,
                    captureExposureCompensationEv = captureExposureCompensationEv,
                    exportDngWithRawExport = settings.preferences.exportDngWithRawExport,
                    rawNoiseProfileId = settings.rawTuningSettings.rawNoiseProfileId,
                    imagingTuningJson = if (isRawCapture) settings.rawTuningImaging.json else null,
                )
            }
            if (isRawCapture && GalleryManager.getPhotoFile(context, photoId).length() == 0L) return
            // Non-RAW JPEG saves apply custom RawRenderingEngine in Pro, Video & Macro modes (not Night);
            // Normal Photo and Night always use the Standard rendering engine.
            val isNightSaveActive = com.hinnka.mycamera.camera.UniversalNightModePlanner.config.value.enabled
            val allowSaveInPhoto = com.hinnka.mycamera.camera.ProPhotoControlsStore.state.value.allowCustomEngineInPhoto
            val allowCustomSaveEngine = !isNightSaveActive && (
                allowSaveInPhoto ||
                    settings.state.captureMode == CaptureMode.VIDEO ||
                    settings.state.isProfessionalMode ||
                    _macroModeState.value.enabled
                )
            val applyPreviewEngine = allowCustomSaveEngine && !isRawCapture && !settings.preferences.phantomMode
            val activeEnginePlan = if (applyPreviewEngine) {
                yuvEnginePreviewPlan ?: currentEnginePreviewSettings.value?.let { previewSettings ->
                    withContext(Dispatchers.Default) {
                        runCatching {
                            RawEnginePreviewResolver(context, previewSettings).resolve(null)
                        }.getOrNull()
                    }
                }
            } else null
            if (applyPreviewEngine && activeEnginePlan != null) {
                val engStartMs = android.os.SystemClock.elapsedRealtime()
                val photoFile = GalleryManager.getPhotoFile(context, photoId)
                if (photoFile.exists() && photoFile.length() > 0L) {
                    runCatching {
                        val (srcExif, decoded) = withContext(Dispatchers.IO) {
                            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            android.graphics.BitmapFactory.decodeFile(photoFile.absolutePath, bounds)
                            val maxHeap = Runtime.getRuntime().maxMemory().coerceAtLeast(128L * 1024L * 1024L)
                            val freeHeap = (maxHeap - (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()))
                                .coerceAtLeast(32L * 1024L * 1024L)
                            val safeMaxPx = (freeHeap / 16L).coerceIn(4_000_000L, 16_000_000L)
                            var sample = 1
                            while (bounds.outWidth > 0 && bounds.outHeight > 0 &&
                                (bounds.outWidth.toLong() / sample) * (bounds.outHeight.toLong() / sample) > safeMaxPx &&
                                sample < 8
                            ) {
                                sample *= 2
                            }
                            androidx.exifinterface.media.ExifInterface(photoFile.absolutePath) to
                                android.graphics.BitmapFactory.decodeFile(
                                    photoFile.absolutePath,
                                    android.graphics.BitmapFactory.Options().apply { inSampleSize = sample },
                                )
                        }
                        if (decoded != null) {
                            val rendered = try {
                                contentRepository.imageProcessor.applyPreviewEngine(
                                    bitmap = decoded,
                                    plan = activeEnginePlan,
                                    sceneLinearSource = false,
                                )
                            } finally {
                                decoded.recycle()
                            }
                            try {
                                withContext(Dispatchers.IO) {
                                    photoFile.outputStream().use { os ->
                                        rendered.compress(android.graphics.Bitmap.CompressFormat.JPEG, photoQualityValue, os)
                                        os.flush()
                                    }
                                    val dstExif = androidx.exifinterface.media.ExifInterface(photoFile.absolutePath)
                                    val tags = listOf(
                                        androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
                                        androidx.exifinterface.media.ExifInterface.TAG_MAKE,
                                        androidx.exifinterface.media.ExifInterface.TAG_MODEL,
                                        androidx.exifinterface.media.ExifInterface.TAG_DATETIME,
                                        androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL,
                                        androidx.exifinterface.media.ExifInterface.TAG_EXPOSURE_TIME,
                                        androidx.exifinterface.media.ExifInterface.TAG_F_NUMBER,
                                        androidx.exifinterface.media.ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
                                        androidx.exifinterface.media.ExifInterface.TAG_FOCAL_LENGTH,
                                        androidx.exifinterface.media.ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
                                        androidx.exifinterface.media.ExifInterface.TAG_GPS_LATITUDE,
                                        androidx.exifinterface.media.ExifInterface.TAG_GPS_LATITUDE_REF,
                                        androidx.exifinterface.media.ExifInterface.TAG_GPS_LONGITUDE,
                                        androidx.exifinterface.media.ExifInterface.TAG_GPS_LONGITUDE_REF,
                                    )
                                    tags.forEach { tag ->
                                        srcExif.getAttribute(tag)?.let { v -> dstExif.setAttribute(tag, v) }
                                    }
                                    dstExif.saveAttributes()
                                }
                            } finally {
                                rendered.recycle()
                            }
                            PLog.d(TAG, "Applied engine ${activeEnginePlan.engine} to non-RAW photo $photoId in ${android.os.SystemClock.elapsedRealtime() - engStartMs}ms")
                        }
                    }.onFailure { err ->
                        PLog.w(TAG, "Failed to apply engine ${activeEnginePlan.engine} to JPEG $photoId: ${err.message}")
                    }
                }
            }
            val universalCfg = com.hinnka.mycamera.utils.UniversalEngineFxStore.state.value
            if (universalCfg.hasAnyActive(settings.state.zoomRatio)) {
                val fxStartMs = android.os.SystemClock.elapsedRealtime()
                val photoFile = GalleryManager.getPhotoFile(context, photoId)
                withContext(Dispatchers.Default) {
                    runCatching {
                        val maskSnap = if (universalCfg.subjectDetailBoost) subjectAwareLightingEngine.copyLatestMaskSnapshot() else null
                        com.hinnka.mycamera.utils.UniversalEnginePipeline.applyToPhotoFileInPlace(
                            photoFile = photoFile,
                            jpegQuality = photoQualityValue,
                            zoomRatio = settings.state.zoomRatio,
                            cfg = universalCfg,
                            subjectMask = maskSnap?.mask,
                            subjectMaskW = maskSnap?.width ?: 0,
                            subjectMaskH = maskSnap?.height ?: 0,
                        )
                        PLog.i(TAG, "Save timing: UniversalEngineFX ${photoId} took ${android.os.SystemClock.elapsedRealtime() - fxStartMs}ms")
                    }.onFailure { err ->
                        PLog.w(TAG, "Universal engine FX skipped for $photoId: ${err.message}")
                    }
                }
            }
            val nightCfg = com.hinnka.mycamera.camera.UniversalNightModePlanner.config.value
            val nightPhotoFile = GalleryManager.getOriginalImageFile(context, photoId)
            val actualExifIso = runCatching {
                if (nightPhotoFile != null && nightPhotoFile.exists()) {
                    androidx.exifinterface.media.ExifInterface(nightPhotoFile.absolutePath)
                        .getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, 0)
                } else 0
            }.getOrDefault(0)
            val effectiveIso = maxOf(settings.state.iso, actualExifIso)
            // Always run GCam-style Night Sight lift + shadow chroma cleanup on dark non-RAW frames
            // (fixes pitch-black ISO 8960 captures when auto exposure sets state.iso=100)
            if (!isRawCapture && !settings.preferences.phantomMode && nightPhotoFile != null && nightPhotoFile.exists() && nightPhotoFile.length() > 0L) {
                val nsStartMs = android.os.SystemClock.elapsedRealtime()
                withContext(Dispatchers.IO) {
                    val ran = com.hinnka.mycamera.camera.GcamNightSightEnhancer.enhanceFileIfDark(
                        photoFile = nightPhotoFile,
                        isNightMode = nightCfg.enabled,
                        exifIso = effectiveIso,
                        jpegQuality = photoQualityValue.coerceAtLeast(95),
                        toneMapStrength = nightCfg.toneMapStrength,
                        shadowsLift = nightCfg.shadowsLift,
                        highlightGuardStrength = if (nightCfg.highlightGuard) nightCfg.highlightGuardStrength else 0f,
                        gyroMotionRadPerSec = nightSightPipeline.motionState.value.smoothedRadPerSec,
                        skinSafeFaceRestore = nightCfg.saliencyFaceAeEnabled,
                    )
                    if (ran) {
                        PLog.i(TAG, "Save timing: NightSight ${photoId} took ${android.os.SystemClock.elapsedRealtime() - nsStartMs}ms")
                    }
                }
            }
            val shouldRunNightAi = nightCfg.enabled && (nightCfg.autoAiNightV3 || effectiveIso >= 3200)
            val macroAiCfg = _macroModeState.value
            val shouldRunMacroDenoise = macroAiCfg.enabled && macroAiCfg.aiModelEnabled && macroAiCfg.aiModelMode == "DENOISE"
            val shouldRunHighIsoDenoise = (com.hinnka.mycamera.camera.ProPhotoControlsStore.state.value.autoHighIsoDenoise &&
                effectiveIso >= 3200) || shouldRunMacroDenoise
            if (shouldRunNightAi || shouldRunHighIsoDenoise) {
                val photoFile = GalleryManager.getPhotoFile(context, photoId)
                if (photoFile.exists() && photoFile.length() > 0L) {
                    withContext(Dispatchers.IO) {
                        runCatching {
                            val srcExif = runCatching {
                                androidx.exifinterface.media.ExifInterface(photoFile.absolutePath)
                            }.getOrNull()
                            val opts = android.graphics.BitmapFactory.Options().apply {
                                inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
                            }
                            var bmp = android.graphics.BitmapFactory.decodeFile(photoFile.absolutePath, opts)
                                ?: return@runCatching
                            val origDecodedW = bmp.width
                            val origDecodedH = bmp.height
                            var modified = false
                            try {
                                if (shouldRunHighIsoDenoise) {
                                    // Route 3-channel RGB Bitmap post-denoise to ffdnet_color.onnx (matches [1,3,H,W] tensor).
                                    // pmrid_bayer.onnx stays staged for 4-channel Bayer RAW [1,4,384,384] denoising.
                                    // Gentle high-ISO sigma so fine fur, hair, whiskers & fabric textures never turn watercolor-smooth.
                                    // Skip slow CPU DnCnn fallback on the capture hot path (kept for explicit Gallery Restore only).
                                    val isoSigma = (effectiveIso / 12800f).coerceIn(0.02f, 0.08f)
                                    val denoised = com.hinnka.mycamera.ml.OnnxEnhancementRunner.runTiledRgb(
                                        context = context,
                                        modelName = "ffdnet_color.onnx",
                                        source = bmp,
                                        tileSize = 256,
                                        scale = 1,
                                        sigma = isoSigma,
                                    ) ?: bmp
                                    if (denoised !== bmp) {
                                        if (!bmp.isRecycled) bmp.recycle()
                                        bmp = denoised
                                        modified = true
                                    }
                                }
                                if (shouldRunNightAi) {
                                    val boostedRaw = com.hinnka.mycamera.camera.NightSightPipeline.applyAutoAiNightBoostIfEnabled(
                                        context = context,
                                        bitmap = bmp,
                                    )
                                    val boosted = if (boostedRaw !== bmp) boostedRaw else {
                                        com.hinnka.mycamera.ml.NightBundledModelRunner.enhance(
                                            context = context,
                                            source = bmp,
                                            choice = settings.preferences.nightBundledModelChoice,
                                        )
                                    }
                                    if (boosted !== bmp) {
                                        if (!bmp.isRecycled) bmp.recycle()
                                        bmp = boosted
                                        modified = true
                                    }
                                }
                                if (modified) {
                                    // Preserve full-res sharpness only when the AI runner actually downscaled bmp
                                    // (skips a redundant full-res JPEG decode on 1:1 passes).
                                    val wasDownscaled = bmp.width < origDecodedW || bmp.height < origDecodedH
                                    val origFileBmp = if (wasDownscaled) {
                                        android.graphics.BitmapFactory.decodeFile(photoFile.absolutePath, opts)
                                    } else {
                                        null
                                    }
                                    val finalBmp = if (origFileBmp != null &&
                                        (origFileBmp.width > bmp.width || origFileBmp.height > bmp.height)
                                    ) {
                                        try {
                                            val origSmall = android.graphics.Bitmap.createScaledBitmap(
                                                origFileBmp, bmp.width, bmp.height, true
                                            )
                                            val outFull = origFileBmp.copy(android.graphics.Bitmap.Config.ARGB_8888, true)
                                            val wS = bmp.width
                                            val hS = bmp.height
                                            val oPx = IntArray(wS * hS)
                                            val ePx = IntArray(wS * hS)
                                            origSmall.getPixels(oPx, 0, wS, 0, 0, wS, hS)
                                            bmp.getPixels(ePx, 0, wS, 0, 0, wS, hS)
                                            if (origSmall !== origFileBmp && !origSmall.isRecycled) origSmall.recycle()
                                            val deltaW = wS
                                            val deltaH = hS
                                            val wF = outFull.width
                                            val hF = outFull.height
                                            val fullPx = if (wF.toLong() * hF.toLong() <= 24_000_000L) IntArray(wF * hF) else null
                                            val rustDeltaOk = if (fullPx != null) {
                                                outFull.getPixels(fullPx, 0, wF, 0, 0, wF, hF)
                                                val ok = com.hinnka.mycamera.nativebridge.RustImageEngine.applyAiDeltaTransferInPlace(
                                                    fullPx, wF, hF, oPx, ePx, deltaW, deltaH,
                                                )
                                                if (ok) outFull.setPixels(fullPx, 0, wF, 0, 0, wF, hF)
                                                ok
                                            } else false
                                            if (!rustDeltaOk) {
                                                val rowBuf = IntArray(wF)
                                                for (y in 0 until hF) {
                                                    val sy = (y.toLong() * deltaH / hF).toInt().coerceIn(0, deltaH - 1)
                                                    val sRow = sy * deltaW
                                                    outFull.getPixels(rowBuf, 0, wF, 0, y, wF, 1)
                                                    for (x in 0 until wF) {
                                                        val sx = (x.toLong() * deltaW / wF).toInt().coerceIn(0, deltaW - 1)
                                                        val si = sRow + sx
                                                        val oc = oPx[si]
                                                        val ec = ePx[si]
                                                        val dr = ((ec shr 16) and 0xFF) - ((oc shr 16) and 0xFF)
                                                        val dg = ((ec shr 8) and 0xFF) - ((oc shr 8) and 0xFF)
                                                        val db = (ec and 0xFF) - (oc and 0xFF)
                                                        val fc = rowBuf[x]
                                                        val rr = (((fc shr 16) and 0xFF) + dr).coerceIn(0, 255)
                                                        val gg = (((fc shr 8) and 0xFF) + dg).coerceIn(0, 255)
                                                        val bb = ((fc and 0xFF) + db).coerceIn(0, 255)
                                                        rowBuf[x] = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
                                                    }
                                                    outFull.setPixels(rowBuf, 0, wF, 0, y, wF, 1)
                                                }
                                            }
                                            if (!origFileBmp.isRecycled) origFileBmp.recycle()
                                            outFull
                                        } catch (_: Throwable) {
                                            if (!origFileBmp.isRecycled) origFileBmp.recycle()
                                            bmp
                                        }
                                    } else {
                                        origFileBmp?.let { if (!it.isRecycled) it.recycle() }
                                        bmp
                                    }
                                    val tmpFile = java.io.File(photoFile.parentFile, "${photoFile.name}.ai_tmp")
                                    tmpFile.outputStream().use { out ->
                                        finalBmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, photoQualityValue, out)
                                        out.flush()
                                    }
                                    if (finalBmp !== bmp && !finalBmp.isRecycled) finalBmp.recycle()
                                    if (srcExif != null) {
                                        runCatching {
                                            val dstExif = androidx.exifinterface.media.ExifInterface(tmpFile.absolutePath)
                                            val tags = listOf(
                                                androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
                                                androidx.exifinterface.media.ExifInterface.TAG_MAKE,
                                                androidx.exifinterface.media.ExifInterface.TAG_MODEL,
                                                androidx.exifinterface.media.ExifInterface.TAG_DATETIME,
                                                androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL,
                                                androidx.exifinterface.media.ExifInterface.TAG_EXPOSURE_TIME,
                                                androidx.exifinterface.media.ExifInterface.TAG_F_NUMBER,
                                                androidx.exifinterface.media.ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
                                                androidx.exifinterface.media.ExifInterface.TAG_FOCAL_LENGTH,
                                                androidx.exifinterface.media.ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
                                                androidx.exifinterface.media.ExifInterface.TAG_GPS_LATITUDE,
                                                androidx.exifinterface.media.ExifInterface.TAG_GPS_LATITUDE_REF,
                                                androidx.exifinterface.media.ExifInterface.TAG_GPS_LONGITUDE,
                                                androidx.exifinterface.media.ExifInterface.TAG_GPS_LONGITUDE_REF,
                                            )
                                            tags.forEach { tag ->
                                                srcExif.getAttribute(tag)?.let { v -> dstExif.setAttribute(tag, v) }
                                            }
                                            dstExif.saveAttributes()
                                        }
                                    }
                                    if (!tmpFile.renameTo(photoFile)) {
                                        tmpFile.copyTo(photoFile, overwrite = true)
                                        tmpFile.delete()
                                    }
                                }
                            } finally {
                                if (!bmp.isRecycled) bmp.recycle()
                            }
                        }.onFailure { err ->
                            PLog.w(TAG, "Auto AI Night/Denoise skipped for $photoId: ${err.message}")
                        }
                    }
                }
            }
            val resProfile = com.hinnka.mycamera.camera.DeviceCapabilityProfile.current()?.resources
            val thermalOrBatteryThrottled = com.hinnka.mycamera.camera.StockBeaterSuite.shouldThrottleHeavyAi(context)
            val srMemoryOk = !thermalOrBatteryThrottled &&
                (resProfile == null || (!resProfile.lowMemory && resProfile.backoffScale > 0.25f))
            val isHighZoomCapture = settings.state.zoomRatio >= com.hinnka.mycamera.raw.ZoomSuperResShader.AUTO_AI_UPSCALE_ZOOM_THRESHOLD
            val shouldRunAutoSr = srMemoryOk && (
                (settings.preferences.autoSuperResCaptureEnabled && isHighZoomCapture) ||
                    (settings.preferences.autoAiZoomUpscaleEnabled && isHighZoomCapture) ||
                    (macroAiCfg.enabled && macroAiCfg.aiModelEnabled && macroAiCfg.aiModelMode == "DETAIL_SR")
                )
            var srEnhanced = false
            if (shouldRunAutoSr) {
                val photoFile = GalleryManager.getPhotoFile(context, photoId)
                val modelFile = com.hinnka.mycamera.ml.TiledRestorationModelRunner.findBestInstalledModelFile(
                    context = context,
                    preferredModelId = settings.preferences.selectedZoomSrModelId,
                )
                if (modelFile != null && photoFile.exists() && photoFile.length() > 0L) {
                    val enhanced = withContext(Dispatchers.IO) {
                        val loaded = tiledRestorationRunner.ensureLoaded(modelFile)
                        if (loaded) {
                            val dynamicEdge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedMaxOutputEdge(context)
                            val ok = tiledRestorationRunner.enhancePhotoFileInPlace(
                                photoFile = photoFile,
                                jpegQuality = photoQualityValue,
                                maxOutputLongEdge = dynamicEdge,
                            )
                            if (ok && shouldAutoSave) {
                                com.hinnka.mycamera.utils.PublicExportHelper.saveJpegFileToGallery(
                                    context = context,
                                    file = photoFile,
                                    displayName = "SCAM_${photoId}_SR.jpg",
                                )
                            }
                            ok
                        } else false
                    }
                    srEnhanced = enhanced
                    if (enhanced) {
                        runCatching {
                            val nowMs = System.currentTimeMillis()
                            com.hinnka.mycamera.gallery.NamedEditVersionStore.save(
                                context = context,
                                photoId = photoId,
                                snapshot = com.hinnka.mycamera.gallery.NamedEditVersionStore.VersionSnapshot(
                                    id = "orig",
                                    name = "Original",
                                    timestampMs = nowMs - 1L,
                                    lutId = lutIdToSave,
                                    paramsJson = """{"zoom":${settings.state.zoomRatio},"stage":"original"}""",
                                ),
                            )
                            com.hinnka.mycamera.gallery.NamedEditVersionStore.save(
                                context = context,
                                photoId = photoId,
                                snapshot = com.hinnka.mycamera.gallery.NamedEditVersionStore.VersionSnapshot(
                                    id = "ai_sr",
                                    name = "AI Zoom SR",
                                    timestampMs = nowMs,
                                    lutId = lutIdToSave,
                                    paramsJson = org.json.JSONObject()
                                        .put("zoom", settings.state.zoomRatio.toDouble())
                                        .put("model", modelFile.name)
                                        .toString(),
                                ),
                            )
                        }
                    }
                    PLog.i(TAG, "Auto ESRGAN/SRNet photo=$photoId model=${modelFile.name} enhanced=$enhanced")
                } else if (modelFile == null) {
                    PLog.w(TAG, "Auto ESRGAN/SRNet enabled, but no restoration .tflite model is installed yet")
                }
            }
            // Built-in high-zoom upscaler: guarantees zoomed photos (1.2x+) are always crisp >= 12MP
            // (never tiny low-res crops) even without an external .tflite SR model installed.
            if (!srEnhanced && settings.state.zoomRatio >= 1.2f) {
                val photoFile = GalleryManager.getPhotoFile(context, photoId)
                withContext(Dispatchers.Default) {
                    runCatching {
                        val ok = com.hinnka.mycamera.utils.ZoomUpscaleEnhancer.ensureHighResZoomPhoto(
                            photoFile = photoFile,
                            zoomRatio = settings.state.zoomRatio,
                            jpegQuality = photoQualityValue.coerceAtLeast(95),
                            targetLongEdge = 4000,
                        )
                        if (ok) {
                            PLog.i(TAG, "Upscaled zoomed photo=$photoId (${settings.state.zoomRatio}x) to 12MP+ detailed JPEG")
                        }
                    }.onFailure { err ->
                        PLog.w(TAG, "Built-in zoom upscale skipped for $photoId: ${err.message}")
                    }
                }
            }
            if (settings.preferences.autoAiZoomUpscaleEnabled &&
                settings.state.zoomRatio >= com.hinnka.mycamera.camera.ZoomProSuite.TEXT_RESCUE_ZOOM_THRESHOLD
            ) {
                val photoFile = GalleryManager.getPhotoFile(context, photoId)
                withContext(Dispatchers.Default) {
                    val rescued = com.hinnka.mycamera.camera.ZoomProSuite.enhanceFileTextContrast(
                        photoFile = photoFile,
                        zoomRatio = settings.state.zoomRatio,
                        jpegQuality = photoQualityValue.coerceAtLeast(95),
                    )
                    if (rescued) {
                        val capNs = com.hinnka.mycamera.camera.ZoomProSuite.recommendedShutterCapNs(settings.state.zoomRatio)
                        PLog.i(
                            TAG,
                            "Applied adaptive text-contrast rescue to $photoId (${settings.state.zoomRatio}x, " +
                                "targetShutterCap=${capNs?.let(com.hinnka.mycamera.camera.ZoomProSuite::formatShutterCapLabel) ?: "AUTO"})",
                        )
                    }
                }
            }
            PLog.d(TAG, "Image saved: $photoId, LUT: $lutIdToSave, Frame: $frameIdToSave")
            markCapturedThumbnailSaved(settings, photoId)
            _imageSavedEvent.emit(photoId)
            val stampIntegrity = com.hinnka.mycamera.utils.SmartLabStore.state.value.integrityHashEnabled
            val signProvenance = com.hinnka.mycamera.utils.ComputationalExtrasStore.state.value.signedProvenanceEnabled
            if (stampIntegrity || signProvenance) {
                val photoFile = GalleryManager.getPhotoFile(context, photoId)
                val engineName = engineMetadata.engine.name
                viewModelScope.launch(Dispatchers.IO) {
                    if (stampIntegrity) {
                        com.hinnka.mycamera.utils.SmartLabSuite.stampIntegrityHash(context, photoFile, engineName)
                    }
                    if (signProvenance) {
                        com.hinnka.mycamera.utils.ComputationalExtras.signCaptureProvenanceManifest(context, photoFile, engineName)
                    }
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            PLog.e(TAG, "Failed to save image", e)
        } finally {
            image.close()
        }
    }

    private suspend fun saveVideoSnapshot(
        bitmap: Bitmap,
        look: CameraLutLook,
        frameId: String?,
        shouldMirror: Boolean,
        captureState: CameraState,
    ) {
        try {
            val context = getApplication<Application>()
            val shouldAutoSave = userPreferencesRepository.latest().autoSaveAfterCapture && !suppressAutoSaveForStack
            val sharpeningValue = 0f
            val noiseReductionValue = 0f
            val chromaNoiseReductionValue = 0f
            val photoQualityValue = userPreferencesRepository.latest().photoQuality
            val userPrefs = userPreferencesRepository.userPreferences.firstOrNull()
            val currentCameraId = captureState.currentCameraId
            val effectiveRawAutoExposure = resolveEffectiveRawAutoExposure(userPrefs)
            val engineMetadata = resolveCaptureEngineMetadata(
                userPrefs = userPrefs,
                isProfessionalMode = captureState.isProfessionalMode,
                cameraId = currentCameraId,
                sensorSizeGroup = captureState.getCurrentCameraInfo()?.sensorSizeGroup,
            )
            val captureInfo = cameraController.rebuildCaptureInfo(
                result = null,
                imageWidth = bitmap.width,
                imageHeight = bitmap.height,
                latitude = captureState.latitude,
                longitude = captureState.longitude,
                captureState = captureState,
            )
            val computationalAperture = if (captureState.isVirtualApertureEnabled) {
                captureState.virtualAperture
            } else {
                null
            }

            val metadata = MediaMetadata(
                lutId = look.id,
                frameId = frameId,
                colorRecipeParams = look.recipe,
                photoColorRecipeEdits = look.photoColorRecipeEdits(),
                sharpening = sharpeningValue,
                noiseReduction = noiseReductionValue,
                chromaNoiseReduction = chromaNoiseReductionValue,
                captureNoiseReductionLevel = captureState.nrLevel,
                rawDcpId = userPrefs?.rawDcpId,
            rawCalibrationDcpId = userPrefs?.rawCalibrationDcpIdForLens(currentCameraId),
                rawHncsProfileId = userPrefs?.rawHncsProfileId,
                rawHncsRenderIntent = userPrefs?.rawHncsRenderIntent
                    ?: HncsRenderIntent.Standard,
                rawHncsFilmCurveMode = userPrefs?.rawHncsFilmCurveMode
                    ?: HncsFilmCurveMode.Standard,
                rawExposureCompensation = userPrefs?.rawExposureCompensation ?: 0f,
                rawAutoExposure = effectiveRawAutoExposure,
                customProperties = rawProcessingMetadataProperties(userPrefs),
                rawHighlightsAdjustment = userPrefs?.rawHighlightsAdjustment ?: 0f,
                rawShadowsAdjustment = userPrefs?.rawShadowsAdjustment ?: 0f,
                rawBlackPointCorrection = userPrefs?.rawBlackPointCorrection ?: 0f,
                rawWhitePointCorrection = userPrefs?.rawWhitePointCorrection ?: 0f,
                rawLensShadingCorrectionEnabled = userPreferencesRepository.latest().rawLensShadingCorrectionEnabled,
                rawBlackLevelMode = userPrefs?.rawBlackLevelModes?.get(currentCameraId) ?: "Default",
                rawCustomBlackLevel = userPrefs?.rawCustomBlackLevels?.get(currentCameraId) ?: 0f,
                rawWhiteLevelMode = userPrefs?.rawWhiteLevelModes?.get(currentCameraId)
                    ?: RawWhiteLevelCorrection.MODE_DEFAULT,
                rawCustomWhiteLevel = userPrefs?.rawCustomWhiteLevels?.get(currentCameraId) ?: 0f,
                rawCfaCorrectionMode = userPrefs?.rawCfaCorrectionModes?.get(currentCameraId) ?: RawCfaCorrection.MODE_DEFAULT,
                cameraId = currentCameraId,
                rawBlackBorderCrop = currentRawBlackBorderCrop(),
                rawRenderingEngine = engineMetadata.engine,
                rawToneMappingParameters = engineMetadata.toneMappingParameters,
                spectralFilmStock = engineMetadata.spectralFilmStock,
                spectralFilmPrint = engineMetadata.spectralFilmPrint,
                spectralFilmParameters = engineMetadata.spectralFilmParameters,
                fotufilmDocument = engineMetadata.fotufilmDocument,
                width = bitmap.width,
                height = bitmap.height,
                rotation = 0,
                deviceModel = DeviceUtil.model,
                brand = captureInfo.make,
                dateTaken = captureInfo.captureTime,
                latitude = captureInfo.latitude,
                longitude = captureInfo.longitude,
                altitude = captureInfo.altitude,
                iso = captureInfo.iso,
                shutterSpeed = captureInfo.formatExposureTime(),
                focalLength = captureInfo.formatFocalLength(),
                focalLength35mm = captureInfo.formatFocalLength35mm(),
                aperture = captureInfo.formatAperture(),
                exposureBias = captureState.exposureBias,
                droMode = userPreferencesRepository.current.droMode,
                isMirrored = shouldMirror,
                colorSpace = captureInfo.colorSpace,
                computationalAperture = computationalAperture,
                computationalBokehStyle = (userPrefs ?: userPreferencesRepository.current).defaultBokehStyle.persistedName,
                focusPointX = captureState.focusPoint?.first,
                focusPointY = captureState.focusPoint?.second,
                captureMode = "video_snapshot"
            )

            val photoId = GalleryManager.preparePhoto(
                context,
                metadata,
                null,
                bitmap,
                false,
                1.0f,
                outputDimensionsFinal = true
            )
            if (photoId == null) {
                PLog.e(TAG, "Failed to prepare video snapshot")
                return
            }

            withContext(Dispatchers.IO) {
                GalleryManager.saveBitmapPhoto(
                    context,
                    photoId,
                    bitmap,
                    shouldAutoSave,
                    contentRepository.photoProcessor,
                    sharpeningValue,
                    noiseReductionValue,
                    chromaNoiseReductionValue,
                    photoQualityValue
                )
            }
            PLog.d(TAG, "Video snapshot saved: $photoId, ${bitmap.width}x${bitmap.height}")
            _imageSavedEvent.emit(photoId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PLog.e(TAG, "Failed to save video snapshot", e)
        }
    }

    private fun rawStackFrame(
        image: SafeImage,
        captureResult: CaptureResult?,
        metadata: CapturedFrameMetadata?,
        characteristics: CameraCharacteristics?,
    ): RawStackFrame {
        val role = when (
            metadata?.multiFrameCaptureRole
                ?: (captureResult?.request?.operationTag as? MultiFrameCaptureRole)
        ) {
            MultiFrameCaptureRole.SHORT -> RawBurstFrameRole.HIGHLIGHT_SHORT
            MultiFrameCaptureRole.LONG -> RawBurstFrameRole.SHADOW_LONG
            else -> RawBurstFrameRole.NORMAL
        }
        return RawStackFrame(
            image = image,
            sensorTimestampNs = metadata?.sensorTimestampNs ?: image.timestamp,
            frameNumber = metadata?.frameNumber ?: -1L,
            exposureTimeNs = metadata?.exposureTimeNs
                ?: captureResult?.get(CaptureResult.SENSOR_EXPOSURE_TIME)
                ?: 0L,
            sensitivityIso = metadata?.sensitivityIso
                ?: captureResult?.get(CaptureResult.SENSOR_SENSITIVITY)
                ?: 0,
            minimumSensitivityIso = metadata?.minimumSensitivityIso ?: 0,
            maximumAnalogSensitivityIso = metadata?.maximumAnalogSensitivityIso ?: 0,
            exposureProduct = metadata?.exposureProduct
                ?: captureResult?.let(::captureExposureProduct)
                ?: if (role == RawBurstFrameRole.NORMAL) 1.0 else 0.0,
            desiredExposureProduct = if (metadata != null) {
                metadata.desiredExposureProduct
            } else {
                captureResult?.let { RawExposureMath.requestedProductOrNull(it.request) }
            },
            focusDistanceDiopters = metadata?.focusDistanceDiopters
                ?: captureResult?.get(CaptureResult.LENS_FOCUS_DISTANCE)
                ?: Float.NaN,
            lensState = metadata?.lensState ?: captureResult?.get(CaptureResult.LENS_STATE),
            rollingShutterSkewNs = metadata?.rollingShutterSkewNs
                ?: captureResult?.get(CaptureResult.SENSOR_ROLLING_SHUTTER_SKEW),
            gyroWindow = metadata?.gyroWindow,
            channelNoiseProfile = metadata?.channelNoiseProfile,
            dynamicBlackLevelByCfaPosition = metadata
                ?.dynamicBlackLevelByCfaPosition
                ?.copyOf()
                ?: captureResult
                    ?.get(CaptureResult.SENSOR_DYNAMIC_BLACK_LEVEL)
                    ?.takeIf { it.size >= 4 }
                    ?.copyOf(4),
            role = role,
            fromRawZsl = metadata?.fromRawZsl == true,
            captureResult = captureResult,
            captureCharacteristics = characteristics,
        )
    }

    private suspend fun processStacking(
        frames: List<RawStackFrame>,
        captureInfo: CaptureInfo,
        characteristics: CameraCharacteristics?,
        captureResult: CaptureResult?,
        rawMaxHdrFusionEnabled: Boolean,
        settings: CaptureSettingsSnapshot,
    ) {
        try {
            val images = frames.map { it.image }
            PLog.d(TAG, "processStacking started - image size ${images.size}")
            val context = getApplication<Application>()

            // 保存当前配置信息
            val lutIdToSave = settings.lutId
            val aspectRatio = settings.state.aspectRatio
            val frameIdToSave = settings.frameId
            val shouldAutoSave = settings.preferences.autoSaveAfterCapture && !suppressAutoSaveForStack
            val isRawStack = images.firstOrNull()?.format?.let(::isRawCaptureFormat) == true
            val userPrefs: UserPreferences? = settings.preferences
            val tuningEngine = if (settings.state.isProfessionalMode || _macroModeState.value.enabled) {
                resolveCaptureRawRenderingEngine(userPrefs)
            } else {
                RawRenderingEngine.Standard
            }
            val sharpeningValue = resolveCaptureSharpening(
                isRawCapture = isRawStack,
                tuning = settings.rawTuningSettings,
                isUltraHighResolution = captureInfo.isUltraHighResolutionRaw,
                engine = tuningEngine,
            )
            val denoiseStrengths = resolveCaptureDenoiseStrengths(
                isRawCapture = isRawStack,
                isMergedCapture = true,
                tuning = settings.rawTuningSettings,
                isUltraHighResolution = captureInfo.isUltraHighResolutionRaw,
                engine = tuningEngine,
            )
            val noiseReductionValue = denoiseStrengths.editableLuma
            val chromaNoiseReductionValue = denoiseStrengths.editableChroma
            val photoQualityValue = settings.preferences.photoQuality
            val droModeString = settings.preferences.droMode
            val currentCameraId = settings.cameraId

            // 计算旋转角度
            val sensorOrientation = settings.sensorOrientation
            val lensFacing = settings.lensFacing
            val deviceRotation = settings.deviceRotation

            // 基础旋转角度计算
            val baseRotation = if (lensFacing == CameraCharacteristics.LENS_FACING_FRONT) {
                (sensorOrientation - deviceRotation + 360) % 360
            } else {
                (sensorOrientation + deviceRotation) % 360
            }

            val shouldMirror = lensFacing == CameraCharacteristics.LENS_FACING_FRONT &&
                    settings.preferences.mirrorFrontCamera

            // 获取用户配置的摄像头方向偏移
            val orientationOffset = settings.photoOrientationOffset(captureInfo)

            // 应用方向偏移
            val rotation = (baseRotation + orientationOffset) % 360

            val rawUpscaleMode = settings.rawTuningSettings.rawOutputUpscaleMode
            val superResScale = when {
                captureInfo.isUltraHighResolutionRaw -> 1f
                isRawStack && settings.preferences.useRawMax ->
                    settings.rawTuningSettings.rawMaxOutputScale
                isRawStack -> 1f
                else -> MultiFrameConfig.normalizeOutputScale(
                    userPrefs?.jpgMultiFrameDenoiseOutputScale
                        ?: MultiFrameConfig.DEFAULT_SUPER_RESOLUTION_SCALE
                )
            }
            val useSuperRes = superResScale > MultiFrameConfig.MIN_OUTPUT_SCALE
            if (isRawStack) {
                PLog.i(
                    TAG,
                    "RAWmax Sabre " +
                        "upscaleMode=${rawUpscaleMode.name} outputScale=$superResScale " +
                        "superResolution=$useSuperRes",
                )
            }

            val baselineTarget = if (isRawStack) {
                BaselineColorCorrectionTarget.RAW
            } else {
                null
            }
            val engineMetadata = resolveCaptureEngineMetadata(
                userPrefs = userPrefs,
                isProfessionalMode = settings.state.isProfessionalMode,
                cameraId = currentCameraId,
                sensorSizeGroup = settings.sensorSizeGroup,
            )
            val defaultHdrEffectEnabled = defaultHdrEffectEnabled(
                hasEmbeddedGainmap = false,
                userPrefs = userPrefs,
            )
            val baselineMetadata = resolveBaselineMetadata(baselineTarget, userPrefs)
            val effectiveRawAutoExposure = resolveEffectiveRawAutoExposure(userPrefs)
            val captureExposureBias = settings.state.exposureBias
            val captureExposureCompensationEv = captureInfo.exposureCompensation ?: 0f
            val cfaCorrectionMode = captureInfo.ultraHighResolutionCfaMode
                ?: userPrefs?.rawCfaCorrectionModes?.get(currentCameraId)
                ?: RawCfaCorrection.MODE_DEFAULT

            // 创建统一的 PhotoMetadata，包含编辑配置和拍摄信息
            val metadata = MediaMetadata(
                lutId = lutIdToSave,
                frameId = frameIdToSave,
                colorRecipeParams = settings.recipe,
                photoColorRecipeEdits = settings.photoColorRecipeEdits,
                baselineTarget = baselineMetadata?.first,
                baselineLutId = baselineMetadata?.second,
                baselineColorRecipeParams = baselineMetadata?.third,
                sharpening = sharpeningValue,
                noiseReduction = noiseReductionValue,
                chromaNoiseReduction = chromaNoiseReductionValue,
                rawDenoiseValue = denoiseStrengths.bakedLuma,
                rawChromaDenoiseValue = denoiseStrengths.bakedChroma,
                captureNoiseReductionLevel = settings.state.photoNoiseReductionLevel,
                rawDcpId = userPrefs?.rawDcpId,
            rawCalibrationDcpId = userPrefs?.rawCalibrationDcpIdForLens(currentCameraId),
                rawHncsProfileId = userPrefs?.rawHncsProfileId,
                rawHncsRenderIntent = userPrefs?.rawHncsRenderIntent
                    ?: HncsRenderIntent.Standard,
                rawHncsFilmCurveMode = userPrefs?.rawHncsFilmCurveMode
                    ?: HncsFilmCurveMode.Standard,
                rawExposureCompensation = userPrefs?.rawExposureCompensation ?: 0f,
                rawAutoExposure = effectiveRawAutoExposure,
                customProperties = RawCaptureExposureCompensationMetadata.write(
                    rawProcessingMetadataProperties(userPrefs),
                    captureExposureCompensationEv,
                ),
                rawHighlightsAdjustment = userPrefs?.rawHighlightsAdjustment ?: 0f,
                rawShadowsAdjustment = userPrefs?.rawShadowsAdjustment ?: 0f,
                rawBlackPointCorrection = userPrefs?.rawBlackPointCorrection ?: 0f,
                rawWhitePointCorrection = userPrefs?.rawWhitePointCorrection ?: 0f,
                rawLensShadingCorrectionEnabled = userPreferencesRepository.latest().rawLensShadingCorrectionEnabled,
                rawBlackLevelMode = userPrefs?.rawBlackLevelModes?.get(currentCameraId) ?: "Default",
                rawCustomBlackLevel = userPrefs?.rawCustomBlackLevels?.get(currentCameraId) ?: 0f,
                rawWhiteLevelMode = userPrefs?.rawWhiteLevelModes?.get(currentCameraId)
                    ?: RawWhiteLevelCorrection.MODE_DEFAULT,
                rawCustomWhiteLevel = userPrefs?.rawCustomWhiteLevels?.get(currentCameraId) ?: 0f,
                rawCfaCorrectionMode = cfaCorrectionMode,
                cameraId = currentCameraId,
                rawBlackBorderCrop = settings.blackBorderCrop,
                rawRenderingEngine = engineMetadata.engine,
                rawToneMappingParameters = engineMetadata.toneMappingParameters,
                rawOutputUpscaleMode = rawUpscaleMode,
                spectralFilmStock = engineMetadata.spectralFilmStock,
                spectralFilmPrint = engineMetadata.spectralFilmPrint,
                spectralFilmParameters = engineMetadata.spectralFilmParameters,
                fotufilmDocument = engineMetadata.fotufilmDocument,
                width = MultiFrameConfig.scaledRawOutputDimension(images[0].width, superResScale),
                height = MultiFrameConfig.scaledRawOutputDimension(images[0].height, superResScale),
                ratio = aspectRatio,
                rotation = rotation,
                deviceModel = DeviceUtil.model,
                brand = captureInfo.make,
                dateTaken = captureInfo.captureTime,
                latitude = captureInfo.latitude,
                longitude = captureInfo.longitude,
                altitude = captureInfo.altitude,
                iso = captureInfo.iso,
                shutterSpeed = captureInfo.formatExposureTime(),
                focalLength = captureInfo.formatFocalLength(),
                focalLength35mm = captureInfo.formatFocalLength35mm(),
                aperture = captureInfo.formatAperture(),
                exposureBias = captureExposureBias,
                droMode = droModeString,
                isMirrored = shouldMirror,
                colorSpace = captureInfo.colorSpace,
                computationalAperture = settings.computationalAperture,
                computationalBokehStyle = settings.preferences.defaultBokehStyle.persistedName,
                computationalDepthModel = settings.computationalDepthModel?.await(),
                focusPointX = settings.state.focusPoint?.first,
                focusPointY = settings.state.focusPoint?.second,
                manualHdrEffectEnabled = defaultHdrEffectEnabled,
                captureMode = if (isRawStack) null else "jpg_max",
            )

            val livePhotoVideoDeferred = settings.livePhotoVideo

            val photoId = GalleryManager.preparePhoto(
                context,
                metadata,
                captureResult,
                settings.displayThumbnail,
                settings.state.isLivePhotoEnabled,
                superResScale,
                includeCropRegionInOutputSize = images.firstOrNull()?.let {
                    shouldIncludeCropRegionInOutputSize(it.format)
                } ?: false,
                photoId = settings.photoId,
            )
            if (photoId == null) {
                PLog.e(TAG, "Failed to save burst image")
                return
            }

            withContext(Dispatchers.IO) {
                GalleryManager.saveVideo(context, photoId, livePhotoVideoDeferred)

                GalleryManager.saveStackedPhoto(
                    context,
                    photoId,
                    images,
                    rotation,
                    aspectRatio,
                    characteristics,
                    captureResult,
                    shouldAutoSave,
                    contentRepository.photoProcessor,
                    sharpeningValue,
                    noiseReductionValue,
                    chromaNoiseReductionValue,
                    photoQualityValue,
                    useSuperResolution = useSuperRes,
                    superResolutionScale = superResScale,
                    exposureBias = captureExposureBias,
                    captureExposureCompensationEv = captureExposureCompensationEv,
                    exportDngWithRawExport = settings.preferences.exportDngWithRawExport,
                    capturePreviewThumbnail = settings.originalThumbnail,
                    rawStackFrames = frames,
                    rawMaxHdrFusionEnabled = rawMaxHdrFusionEnabled,
                    rawNoiseProfileId = settings.rawTuningSettings.rawNoiseProfileId,
                    imagingTuning = settings.rawTuningImaging.profile,
                    imagingTuningJson = settings.rawTuningImaging.json,
                )
            }
            if (isRawStack && GalleryManager.getPhotoFile(context, photoId).length() == 0L) {
                if (captureInfo.isUltraHighResolutionRaw) {
                    PLog.e(TAG, "Ultra-high-resolution RAW burst did not publish a JPEG: $photoId")
                    GalleryManager.deletePhotoOnly(context, photoId)
                    _ultraHighResolutionFailureEvent.emit(false)
                }
                return
            }
            // YUV stacked captures already run GcamNightSightEnhancer.enhanceBitmapIfDark()
            // in-memory inside GalleryManager.saveYuvStackedPhoto BEFORE HEIC encoding & MediaStore export.
            // Only skip duplicate file rewrite here to prevent double-lifting or overwriting original.heic with JPEG bytes.
            val universalStackCfg = com.hinnka.mycamera.utils.UniversalEngineFxStore.state.value
            if (universalStackCfg.hasAnyActive(settings.state.zoomRatio)) {
                val photoFile = GalleryManager.getPhotoFile(context, photoId)
                withContext(Dispatchers.Default) {
                    runCatching {
                        val maskSnap = if (universalStackCfg.subjectDetailBoost) subjectAwareLightingEngine.copyLatestMaskSnapshot() else null
                        com.hinnka.mycamera.utils.UniversalEnginePipeline.applyToPhotoFileInPlace(
                            photoFile = photoFile,
                            jpegQuality = photoQualityValue,
                            zoomRatio = settings.state.zoomRatio,
                            cfg = universalStackCfg,
                            subjectMask = maskSnap?.mask,
                            subjectMaskW = maskSnap?.width ?: 0,
                            subjectMaskH = maskSnap?.height ?: 0,
                        )
                    }.onFailure { err ->
                        PLog.w(TAG, "Universal engine FX skipped for stacked photo $photoId: ${err.message}")
                    }
                }
            }
            if (settings.state.zoomRatio >= 1.2f) {
                val photoFile = GalleryManager.getPhotoFile(context, photoId)
                withContext(Dispatchers.Default) {
                    runCatching {
                        val ok = com.hinnka.mycamera.utils.ZoomUpscaleEnhancer.ensureHighResZoomPhoto(
                            photoFile = photoFile,
                            zoomRatio = settings.state.zoomRatio,
                            jpegQuality = photoQualityValue.coerceAtLeast(95),
                            targetLongEdge = 4000,
                        )
                        if (ok) {
                            PLog.i(TAG, "Upscaled RAW burst zoomed photo=$photoId (${settings.state.zoomRatio}x) to 12MP+ detailed JPEG")
                        }
                    }.onFailure { err ->
                        PLog.w(TAG, "Built-in zoom upscale skipped for RAW burst $photoId: ${err.message}")
                    }
                }
            }
            PLog.d(TAG, "Image saved: $photoId, LUT: $lutIdToSave, Frame: $frameIdToSave")
            markCapturedThumbnailSaved(settings, photoId)
            _imageSavedEvent.emit(photoId)
            val stampIntegrity = com.hinnka.mycamera.utils.SmartLabStore.state.value.integrityHashEnabled
            val signProvenance = com.hinnka.mycamera.utils.ComputationalExtrasStore.state.value.signedProvenanceEnabled
            if (stampIntegrity || signProvenance) {
                val photoFile = GalleryManager.getPhotoFile(context, photoId)
                val engineName = engineMetadata.engine.name
                viewModelScope.launch(Dispatchers.IO) {
                    if (stampIntegrity) {
                        com.hinnka.mycamera.utils.SmartLabSuite.stampIntegrityHash(context, photoFile, engineName)
                    }
                    if (signProvenance) {
                        com.hinnka.mycamera.utils.ComputationalExtras.signCaptureProvenanceManifest(context, photoFile, engineName)
                    }
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            PLog.e(TAG, "Failed to save image", e)
        }
    }

    private suspend fun processHdrBracket(
        images: List<SafeImage>,
        captureResults: List<CaptureResult?>,
        zeroEvFrameCount: Int,
        expectedFrameCount: Int,
        captureInfo: CaptureInfo,
        characteristics: CameraCharacteristics?,
        captureResult: CaptureResult?,
        settings: CaptureSettingsSnapshot,
    ) {
        val orderedFrames = orderHdrBracketFramesByTimestamp(images, captureResults)
        val orderedImages = orderedFrames.images
        val orderedCaptureResults = orderedFrames.captureResults
        var imagesHandedToGallery = false
        try {
            if (orderedImages.size != expectedFrameCount) return
            val context = getApplication<Application>()
            val shouldAutoSave = settings.preferences.autoSaveAfterCapture && !suppressAutoSaveForStack
            val sharpeningValue = 0f
            val noiseReductionValue = 0f
            val chromaNoiseReductionValue = 0f
            val photoQualityValue = settings.preferences.photoQuality
            val baseImage = orderedImages[HDR_BRACKET_ZERO_INDEX]
            val useSuperRes = false
            val superResScale = 1.0f
            val captureMode = "jpg_max"
            val metadataCaptureInfo = captureInfo
            val metadata = buildPhotoMetadata(
                width = (baseImage.width.toFloat() * superResScale).roundToInt(),
                height = (baseImage.height.toFloat() * superResScale).roundToInt(),
                captureInfo = metadataCaptureInfo,
                sharpeningValue = sharpeningValue,
                noiseReductionValue = noiseReductionValue,
                chromaNoiseReductionValue = chromaNoiseReductionValue,
                captureMode = captureMode,
                multipleExposureFrameCount = expectedFrameCount,
                settings = settings,
            )

            val photoId = GalleryManager.preparePhoto(
                context,
                metadata,
                null,
                settings.displayThumbnail,
                false,
                superResScale,
                includeCropRegionInOutputSize = false,
                photoId = settings.photoId,
            ) ?: return

            val aspectRatio = metadata.ratio ?: settings.state.aspectRatio
            val colorSpace = android.graphics.ColorSpace.get(metadataCaptureInfo.colorSpace)
            imagesHandedToGallery = true
            withContext(Dispatchers.IO) {
                var fusedBitmap: Bitmap? = null
                try {
                    fusedBitmap = GalleryManager.composeHdrBracketPhoto(
                        images = orderedImages,
                        captureResults = orderedCaptureResults,
                        zeroEvFrameCount = zeroEvFrameCount,
                        rotation = metadata.rotation,
                        aspectRatio = aspectRatio,
                        shouldMirror = metadata.isMirrored,
                        useSuperResolution = useSuperRes,
                        colorSpace = colorSpace
                    )
                    val outputBitmap = fusedBitmap ?: return@withContext

                    GalleryManager.saveBitmapPhoto(
                        context,
                        photoId,
                        outputBitmap,
                        shouldAutoSave,
                        contentRepository.photoProcessor,
                        sharpeningValue,
                        noiseReductionValue,
                        chromaNoiseReductionValue,
                        photoQualityValue
                    )
                    if (!settings.preferences.phantomMode) {
                        val hdrNightCfg = com.hinnka.mycamera.camera.UniversalNightModePlanner.config.value
                        val hdrFile = GalleryManager.getOriginalImageFile(context, photoId)
                        if (hdrFile != null && hdrFile.exists() && hdrFile.length() > 0L) {
                            val hdrExifIso = runCatching {
                                androidx.exifinterface.media.ExifInterface(hdrFile.absolutePath)
                                    .getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, 0)
                            }.getOrDefault(0)
                            com.hinnka.mycamera.camera.GcamNightSightEnhancer.enhanceFileIfDark(
                                photoFile = hdrFile,
                                isNightMode = hdrNightCfg.enabled || settings.preferences.useJpgMax,
                                exifIso = maxOf(settings.state.iso, hdrExifIso),
                                jpegQuality = photoQualityValue.coerceAtLeast(95),
                                toneMapStrength = hdrNightCfg.toneMapStrength,
                                shadowsLift = hdrNightCfg.shadowsLift,
                                highlightGuardStrength = if (hdrNightCfg.highlightGuard) hdrNightCfg.highlightGuardStrength else 0f,
                                gyroMotionRadPerSec = nightSightPipeline.motionState.value.smoothedRadPerSec,
                                skinSafeFaceRestore = hdrNightCfg.saliencyFaceAeEnabled,
                            )
                        }
                    }
                    PLog.d(TAG, "HDR bracket image saved: $photoId, characteristics=${characteristics != null}, result=${captureResult != null}")
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    PLog.e(TAG, "Failed to process HDR bracket", e)
                } finally {
                    fusedBitmap?.takeIf { !it.isRecycled }?.recycle()
                }
            }
            PLog.d(TAG, "Image saved: $photoId, HDR mode: $captureMode")
            markCapturedThumbnailSaved(settings, photoId)
            _imageSavedEvent.emit(photoId)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            PLog.e(TAG, "Failed to process HDR bracket", e)
        } finally {
            if (!imagesHandedToGallery) {
                orderedImages.forEach { it.close() }
            }
        }
    }

    private fun orderHdrBracketFramesByTimestamp(
        images: List<SafeImage>,
        captureResults: List<CaptureResult?>
    ): HdrBracketFrameOrder {
        val frames = images.mapIndexed { index, image ->
            val result = captureResults.getOrNull(index)
            HdrBracketFrame(
                image = image,
                captureResult = result,
                originalIndex = index,
                timestamp = result?.get(CaptureResult.SENSOR_TIMESTAMP) ?: image.timestamp
            )
        }
        val sortedFrames = frames.sortedWith(
            compareBy<HdrBracketFrame> { it.timestamp }
                .thenBy { it.originalIndex }
        )
        val sortedOrder = sortedFrames.map { it.originalIndex }
        val originalOrder = frames.map { it.originalIndex }
        if (sortedOrder != originalOrder) {
            PLog.d(
                TAG,
                "HDR bracket frames reordered by timestamp: " +
                        sortedFrames.joinToString { "${it.originalIndex}:${it.timestamp}" }
            )
        }
        return HdrBracketFrameOrder(
            images = sortedFrames.map { it.image },
            captureResults = sortedFrames.map { it.captureResult }
        )
    }

    private fun captureExposureProduct(result: CaptureResult): Double? {
        return RawExposureMath.productOrNull(
            exposureTimeNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME),
            sensitivityIso = result.get(CaptureResult.SENSOR_SENSITIVITY),
        )
    }

    private suspend fun prepareBurst(context: Context, photoId: String, image: SafeImage, captureInfo: CaptureInfo, settings: CaptureSettingsSnapshot) {
        // 保存当前配置信息
        val lutIdToSave = settings.lutId
        val aspectRatio = settings.state.aspectRatio
        val frameIdToSave = settings.frameId
        val userPrefs: UserPreferences? = settings.preferences
        val isRawCapture = isRawCaptureFormat(image.format)
        val tuningEngine = if (settings.state.isProfessionalMode || _macroModeState.value.enabled) {
            resolveCaptureRawRenderingEngine(userPrefs)
        } else {
            RawRenderingEngine.Standard
        }
        val sharpeningValue = resolveCaptureSharpening(
            isRawCapture = isRawCapture,
            tuning = settings.rawTuningSettings,
            engine = tuningEngine,
        )
        val denoiseStrengths = resolveCaptureDenoiseStrengths(
            isRawCapture = isRawCapture,
            isMergedCapture = true,
            tuning = settings.rawTuningSettings,
            engine = tuningEngine,
        )
        val noiseReductionValue = denoiseStrengths.editableLuma
        val chromaNoiseReductionValue = denoiseStrengths.editableChroma
        val currentCameraId = settings.cameraId

        // 计算旋转角度
        val sensorOrientation = settings.sensorOrientation
        val lensFacing = settings.lensFacing
        val deviceRotation = settings.deviceRotation

        // 基础旋转角度计算
        val baseRotation = if (lensFacing == CameraCharacteristics.LENS_FACING_FRONT) {
            (sensorOrientation - deviceRotation + 360) % 360
        } else {
            (sensorOrientation + deviceRotation) % 360
        }

        // 获取用户配置的摄像头方向偏移
        val orientationOffset = settings.photoOrientationOffset(captureInfo)

        // 应用方向偏移
        val rotation = (baseRotation + orientationOffset) % 360

        val shouldMirror = lensFacing == CameraCharacteristics.LENS_FACING_FRONT &&
                settings.preferences.mirrorFrontCamera

        val baselineTarget = if (isRawCapture) {
            BaselineColorCorrectionTarget.RAW
        } else {
            null
        }
        val engineMetadata = resolveCaptureEngineMetadata(
            userPrefs = userPrefs,
            isProfessionalMode = settings.state.isProfessionalMode,
            cameraId = currentCameraId,
            sensorSizeGroup = settings.sensorSizeGroup,
        )
        val defaultHdrEffectEnabled = defaultHdrEffectEnabled(
            hasEmbeddedGainmap = false,
            userPrefs = userPrefs,
        )
        val baselineMetadata = resolveBaselineMetadata(baselineTarget, userPrefs)
        val effectiveRawAutoExposure = resolveEffectiveRawAutoExposure(userPrefs)

        // 创建统一的 PhotoMetadata，包含编辑配置和拍摄信息
        val metadata = MediaMetadata(
            lutId = lutIdToSave,
            frameId = frameIdToSave,
            colorRecipeParams = settings.recipe,
            photoColorRecipeEdits = settings.photoColorRecipeEdits,
            baselineTarget = baselineMetadata?.first,
            baselineLutId = baselineMetadata?.second,
            baselineColorRecipeParams = baselineMetadata?.third,
            sharpening = sharpeningValue,
            noiseReduction = noiseReductionValue,
            chromaNoiseReduction = chromaNoiseReductionValue,
            rawDenoiseValue = denoiseStrengths.bakedLuma,
            rawChromaDenoiseValue = denoiseStrengths.bakedChroma,
            captureNoiseReductionLevel = settings.state.photoNoiseReductionLevel,
            rawDcpId = userPrefs?.rawDcpId,
            rawCalibrationDcpId = userPrefs?.rawCalibrationDcpIdForLens(currentCameraId),
            rawHncsProfileId = userPrefs?.rawHncsProfileId,
            rawHncsRenderIntent = userPrefs?.rawHncsRenderIntent
                ?: HncsRenderIntent.Standard,
            rawHncsFilmCurveMode = userPrefs?.rawHncsFilmCurveMode
                ?: HncsFilmCurveMode.Standard,
            rawExposureCompensation = userPrefs?.rawExposureCompensation ?: 0f,
            rawAutoExposure = effectiveRawAutoExposure,
            customProperties = rawProcessingMetadataProperties(userPrefs),
            rawHighlightsAdjustment = userPrefs?.rawHighlightsAdjustment ?: 0f,
            rawShadowsAdjustment = userPrefs?.rawShadowsAdjustment ?: 0f,
            rawBlackPointCorrection = userPrefs?.rawBlackPointCorrection ?: 0f,
            rawWhitePointCorrection = userPrefs?.rawWhitePointCorrection ?: 0f,
            rawLensShadingCorrectionEnabled = userPreferencesRepository.latest().rawLensShadingCorrectionEnabled,
            rawBlackLevelMode = userPrefs?.rawBlackLevelModes?.get(currentCameraId) ?: "Default",
            rawCustomBlackLevel = userPrefs?.rawCustomBlackLevels?.get(currentCameraId) ?: 0f,
            rawWhiteLevelMode = userPrefs?.rawWhiteLevelModes?.get(currentCameraId)
                ?: RawWhiteLevelCorrection.MODE_DEFAULT,
            rawCustomWhiteLevel = userPrefs?.rawCustomWhiteLevels?.get(currentCameraId) ?: 0f,
            rawCfaCorrectionMode = userPrefs?.rawCfaCorrectionModes?.get(currentCameraId) ?: RawCfaCorrection.MODE_DEFAULT,
            cameraId = currentCameraId,
            rawBlackBorderCrop = settings.blackBorderCrop,
            rawRenderingEngine = engineMetadata.engine,
            rawToneMappingParameters = engineMetadata.toneMappingParameters,
            rawOutputUpscaleMode = settings.rawTuningSettings.rawOutputUpscaleMode,
            spectralFilmStock = engineMetadata.spectralFilmStock,
            spectralFilmPrint = engineMetadata.spectralFilmPrint,
            spectralFilmParameters = engineMetadata.spectralFilmParameters,
            fotufilmDocument = engineMetadata.fotufilmDocument,
            width = image.width,
            height = image.height,
            ratio = aspectRatio,
            rotation = rotation,
            deviceModel = DeviceUtil.model,
            brand = captureInfo.make,
            dateTaken = captureInfo.captureTime,
            latitude = captureInfo.latitude,
            longitude = captureInfo.longitude,
            altitude = captureInfo.altitude,
            iso = captureInfo.iso,
            shutterSpeed = captureInfo.formatExposureTime(),
            focalLength = captureInfo.formatFocalLength(),
            focalLength35mm = captureInfo.formatFocalLength35mm(),
            aperture = captureInfo.formatAperture(),
            isMirrored = shouldMirror,
            colorSpace = captureInfo.colorSpace,
            computationalAperture = settings.computationalAperture,
            computationalBokehStyle = settings.preferences.defaultBokehStyle.persistedName,
            computationalDepthModel = settings.computationalDepthModel?.await(),
            focusPointX = settings.state.focusPoint?.first,
            focusPointY = settings.state.focusPoint?.second,
            manualHdrEffectEnabled = defaultHdrEffectEnabled
        )

        GalleryManager.preparePhoto(
            context,
            metadata,
            null,
            settings.displayThumbnail,
            false,
            1.0f,
            photoId = photoId
        )
    }

    fun getAvailableFocalLengths(): List<Float> {
        val currentState = state.value
        val availableCameras = currentState.availableCameras
        if (availableCameras.isEmpty()) return emptyList()

        val mainCamera = availableCameras.find {
            it.lensType == LensType.BACK_MAIN
        } ?: availableCameras.firstOrNull { it.lensFacing == CameraCharacteristics.LENS_FACING_BACK }
        ?: return emptyList()

        if (mainCamera.focalLength35mmEquivalent <= 0) return emptyList()

        val lensZoomStops = calculateLensZoomStops(availableCameras, mainCamera)
        val stops = lensZoomStops.toMutableList()
        addDefaultMinimumZoomStop(stops, lensZoomStops, mainCamera)

        return stops
            .map { it * mainCamera.focalLength35mmEquivalent }
            .distinctBy { it.roundToInt() }
            .sorted()
    }

    /**
     * 保存从外部选择的背景图
     */
    fun saveCustomBackgroundImage(uri: Uri) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                try {
                    val context = getApplication<Application>()
                    val inputStream = context.contentResolver.openInputStream(uri)
                    if (inputStream != null) {
                        val backgroundDir = File(context.filesDir, "backgrounds")
                        if (!backgroundDir.exists()) {
                            backgroundDir.mkdirs()
                        }
                        val fileName = "custom_bg_${System.currentTimeMillis()}.jpg"
                        val outputFile = File(backgroundDir, fileName)
                        inputStream.use { input ->
                            outputFile.outputStream().use { output ->
                                input.copyTo(output)
                            }
                        }
                        userPreferencesRepository.update { backgroundImage = outputFile.absolutePath }
                    }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    PLog.e(TAG, "Failed to save custom background image", e)
                }
            }
        }
    }

    fun setCaptureButtonColor(color: Int) {
        viewModelScope.launch {
            userPreferencesRepository.update {
                captureButtonColor = color
                captureButtonStyle = CaptureButtonStyle.COLOR
            }
        }
    }

    fun saveCustomCaptureButtonImage(uri: Uri) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val context = getApplication<Application>()
                val imageDirectory = File(context.filesDir, "capture_buttons")
                val outputFile = File(
                    imageDirectory,
                    "capture_button_${UUID.randomUUID()}.image"
                )
                try {
                    if (!imageDirectory.exists() && !imageDirectory.mkdirs()) {
                        throw IllegalStateException(
                            "Unable to create capture button image directory"
                        )
                    }
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        outputFile.outputStream().use(input::copyTo)
                    } ?: throw IllegalArgumentException("Unable to open selected image")

                    val previousPath = userPreferencesRepository.userPreferences
                        .first()
                        .captureButtonImagePath
                    userPreferencesRepository.update {
                        captureButtonImagePath = outputFile.absolutePath
                        captureButtonStyle = CaptureButtonStyle.IMAGE
                    }

                    runCatching {
                        previousPath
                            ?.let(::File)
                            ?.takeIf {
                                it != outputFile &&
                                    it.parentFile?.canonicalFile == imageDirectory.canonicalFile
                            }
                            ?.delete()
                    }.onFailure {
                        PLog.w(TAG, "Failed to remove previous capture button image", it)
                    }
                } catch (e: Exception) {
                    outputFile.delete()
                    if (e is CancellationException) throw e
                    PLog.e(TAG, "Failed to save custom capture button image", e)
                }
            }
        }
    }

    fun onShutterAnimationTriggered() {
        _canStartShutterAnimation.value = true
    }

    override fun onCleared() {
        hardwareBufferBurstStaging.clear()
        com.hinnka.mycamera.video.BackgroundRecordingService.stop(getApplication())
        syncCinemaHorizonSensor(false)
        cinemaPullJob?.cancel()
        com.hinnka.mycamera.camera.ActiveProLabModeStore.clear()
        com.hinnka.mycamera.camera.AiDirectorStore.clearAddMe()
        com.hinnka.mycamera.video.ExternalMicProfileManager.unregisterHotPlugCallback(
            getApplication(),
            externalMicCallback,
        )
        com.hinnka.mycamera.camera.DeviceCapabilityProfile.unregisterTrimMemoryListener(zslTrimListener)
        horizonLockStabilizer.release()
        subjectAwareLightingEngine.close()
        autoSceneClassifier.close()
        com.hinnka.mycamera.ml.TfliteVisionModelRunner.closeAll()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
            com.hinnka.mycamera.ml.SharedDepthEstimator.close()
        }
        if (tiledRestorationRunnerInitialized) tiledRestorationRunner.close()
        if (gyroMotionPsfEstimatorInitialized) gyroMotionPsfEstimator.release()
        com.hinnka.mycamera.camera.LiveNovelFeaturesBridge.release()
        autoSceneJob?.cancel()
        nightSightPipeline.stopGyroMonitoring()
        clapTrigger.stop()
        remoteShutterServer.destroy()
        gyroflowLogger.stopAndExportAsync(getApplication(), state.value.videoConfig.fps.fps)
        liveCompositeJob?.cancel()
        proLabMonitorJob?.cancel()
        astroDarkFrameBitmap?.let { if (!it.isRecycled) it.recycle() }
        astroDarkFrameBitmap = null
        liveCompositeCapture.reset()
        multiExposureCapture.reset()
        zslRingBuffer.clear()
        com.hinnka.mycamera.ml.SelfieMulticlassSegmenter.release()
        com.hinnka.mycamera.processor.PortraitDepthSidecarStore.clear()
        virtualNdCapture.reset()
        audioConsoleController.release()
        cameraController.onEnhancedStabilizationUnavailable = null
        cameraController.onRawPreviewFallback = null
        cameraReopenJob?.cancel()
        cameraErrorRecoveryJob?.cancel()
        zoomRampJob?.cancel()
        rackFocusJob?.cancel()
        focusBracketJob?.cancel()
        intervalCaptureJob?.cancel()
        liveDepthJob?.cancel()
        com.hinnka.mycamera.ml.MediaPipeFaceMeshEngine.invalidate()
        com.hinnka.mycamera.ml.MediaPipeTasksRunner.closeAll()
        com.hinnka.mycamera.ml.SpecializedImageRestoreRunner.closeAll()
        com.hinnka.mycamera.ml.OnnxEnhancementRunner.closeAll()
        com.hinnka.mycamera.ml.AdaptiveToneLutRunner.close()
        previewEyeFocusProcessor.close()
        locationManager.stopUpdates()
        cameraController.release()
        contentRepository.lutManager.clearCache()
        contentRepository.frameManager.clearCache()
        shutterSoundPlayer.release()
        videoAudioInputManager.release()

        // Accepted photo jobs retain their own images until the process-wide queue finishes.
        burstImageCount = 0
        multipleExposureState.previewBitmap?.takeIf { !it.isRecycled }?.recycle()
        multipleExposureState = MultipleExposureSessionState()
        multipleExposureState.sessionId?.let { GalleryManager.clearMultipleExposureSession(getApplication(), it) }
        super.onCleared()
    }

    /**
     * 设置当前 RAW 动态范围
     */
    fun setDroMode(mode: String) {
        viewModelScope.launch {
            applyCameraFeatureUpdate(
                CameraFeatureUpdate(droMode = SettingValue(mode))
            )
        }
    }

    fun togglePhantomMode() {
        val newMode = !userPreferencesRepository.current.phantomMode
        viewModelScope.launch {
            userPreferencesRepository.update { phantomMode = newMode }
        }
    }

    fun setDefaultVirtualAperture(aperture: Float) {
        val resolved = resolveDefaultVirtualAperture(cameraController.state.value.captureMode, aperture)
        if (resolved > 0f) setAperture(resolved)
        setVirtualApertureAuto(resolved > 0f)
        userPreferencesRepository.updateAsync { defaultVirtualAperture = aperture }
    }

    private fun applyPreferredCaptureMode(prefs: UserPreferences) {
        cameraController.setCaptureMode(
            prefs.captureMode,
            virtualAperture = resolveDefaultVirtualAperture(prefs.captureMode, prefs.defaultVirtualAperture),
        )
        if (prefs.captureMode == CaptureMode.PORTRAIT) syncVisibleZoomRatio()
    }

    private fun resolveDefaultVirtualAperture(mode: CaptureMode, aperture: Float): Float = when {
        mode == CaptureMode.PORTRAIT -> aperture.takeIf { it > 0f } ?: DEFAULT_PORTRAIT_APERTURE
        aperture > 0f && DepthModelManager.isInstalled(getApplication()) -> aperture
        else -> 0f
    }

    /**
     * 设置 Widget 主题
     */
    fun setWidgetTheme(theme: com.hinnka.mycamera.data.WidgetTheme) {
        viewModelScope.launch {
            userPreferencesRepository.update { widgetTheme = theme }
            // 通知 Widget 更新
            val intent = Intent(
                getApplication<Application>(),
                PhantomWidgetProvider::class.java
            ).apply {
                action = android.appwidget.AppWidgetManager.ACTION_APPWIDGET_UPDATE
                val ids = android.appwidget.AppWidgetManager.getInstance(getApplication())
                    .getAppWidgetIds(
                        android.content.ComponentName(
                            getApplication(),
                            PhantomWidgetProvider::class.java
                        )
                    )
                putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            }
            getApplication<Application>().sendBroadcast(intent)
        }
    }

    /**
     * 获取 LUT 的 .cube 字符串内容
     */
    suspend fun getLutCubeString(lutId: String): String? = withContext(Dispatchers.IO) {
        val lutInfo = contentRepository.lutManager.getLutInfo(lutId) ?: return@withContext null
        val lutConfig = contentRepository.lutManager.loadLut(lutId) ?: return@withContext null

        val floatBuffer = lutConfig.toFloatBuffer()
        val floatArray = FloatArray(floatBuffer.capacity())
        floatBuffer.position(0)
        floatBuffer.get(floatArray)

        LutGenerator.exportToCubeString(floatArray, lutConfig.size, lutInfo.getName())
    }

    /**
     * 将 LUT（含色彩配方）导出为 .plut v4 字节数组
     * 若该 LUT 没有色彩配方则导出为标准 v3 格式
     */
    suspend fun exportLutToPlut(lutId: String): ByteArray? = withContext(Dispatchers.IO) {
        val lutConfig = contentRepository.lutManager.loadLut(lutId) ?: return@withContext null
        val recipe = contentRepository.lutManager.loadColorRecipeParams(lutId)
        val recipeJson = if (!recipe.isDefault()) recipe.toJson() else null

        val outputStream = java.io.ByteArrayOutputStream()
        LutConverter.exportToPlut(lutConfig, outputStream, recipeJson)
        outputStream.toByteArray()
    }

    /**
     * 导出原始无损 .cube 字节数组
     */
    suspend fun exportLutToCube(lutId: String): ByteArray? = withContext(Dispatchers.IO) {
        getLutCubeString(lutId)?.toByteArray(Charsets.UTF_8)
    }

    /**
     * 将 LUT 和色彩配方永久烘焙并导出为标准 .cube 字节数组
     */
    suspend fun exportBakedLutToCube(lutId: String): ByteArray? = withContext(Dispatchers.IO) {
        val lutConfig = contentRepository.lutManager.loadLut(lutId) ?: return@withContext null
        val recipe = contentRepository.lutManager.loadColorRecipeParams(lutId)

        try {
            val lutInfo = contentRepository.lutManager.getLutInfo(lutId)
            val name = lutInfo?.getName() ?: "BakedLUT"
            BakedLutExporter.exportBakedCube(getApplication(), lutConfig, recipe, name)
        } catch (e: Exception) {
            PLog.e("CameraViewModel", "Failed to bake LUT to cube", e)
            null
        }
    }

    /**
     * 将 LUT 和色彩配方永久烘焙并导出为 HALD CLUT .png 字节数组
     */
    suspend fun exportBakedLutToHaldPng(lutId: String): ByteArray? = withContext(Dispatchers.IO) {
        val lutConfig = contentRepository.lutManager.loadLut(lutId) ?: return@withContext null
        val recipe = contentRepository.lutManager.loadColorRecipeParams(lutId)

        try {
            BakedLutExporter.exportBakedHaldPng(getApplication(), lutConfig, recipe)
        } catch (e: Exception) {
            PLog.e("CameraViewModel", "Failed to bake LUT to HALD PNG", e)
            null
        }
    }

    suspend fun exportFrameToJson(frame: FrameInfo): ByteArray? = withContext(Dispatchers.IO) {
        contentRepository.getCustomImportManager().exportFrameJson(frame)
    }

    /**
     * 从导入的 .plut URI 中提取嵌入的色彩配方并保存到指定 LUT（仅 v4 文件含有配方）
     */
    suspend fun extractAndSaveColorRecipeFromPlut(lutId: String, uri: Uri) = withContext(Dispatchers.IO) {
        try {
            val recipeJson = getApplication<Application>().contentResolver
                .openInputStream(uri)?.use { LutConverter.extractRecipeJsonFromPlut(it) }
                ?: return@withContext
            val params = ColorRecipeParams.fromJson(recipeJson)
            contentRepository.lutManager.saveColorRecipeParams(lutId, params)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            PLog.e("CameraViewModel", "Failed to extract recipe from plut", e)
        }
    }

}

private fun shouldIncludeCropRegionInOutputSize(imageFormat: Int): Boolean {
    return when (imageFormat) {
        ImageFormat.RAW_SENSOR,
        ImageFormat.RAW10,
        ImageFormat.RAW12 -> true

        else -> false
    }
}
