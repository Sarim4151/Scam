package com.hinnka.mycamera.camera

import android.content.Context
import android.graphics.Bitmap
import com.hinnka.mycamera.gallery.VirtualNdMotionBrush
import com.hinnka.mycamera.preview.GhostGuideOverlayState
import com.hinnka.mycamera.video.MultiLensDirectorController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Central lifecycle-safe runtime bridge connecting all 12 novel computational features,
 * Concert Mode, and Multi-Lens Director into CameraViewModel, viewfinder overlays,
 * and Gallery pipelines without bloating M3CameraLayout.
 */
object LiveNovelFeaturesBridge {

    data class LiveTelemetry(
        val detectedFlickerHz: Float = 0f,
        val windShakeRisk: Float = 0f,
        val sniperArmed: Boolean = false,
        val lastAcousticTriggerMs: Long = 0L,
    )

    private val _telemetry = MutableStateFlow(LiveTelemetry())
    val telemetry: StateFlow<LiveTelemetry> = _telemetry.asStateFlow()

    @Volatile
    private var sniperController: SniperShutterController? = null

    fun ensureSniper(context: Context): SniperShutterController {
        sniperController?.let { return it }
        return synchronized(this) {
            sniperController ?: SniperShutterController(context.applicationContext).also {
                sniperController = it
            }
        }
    }

    /**
     * If `ID_SNIPER_SHUTTER` is enabled, arms the gyro stillness gate and fires [onFire]
     * at the stillness minimum. Otherwise runs [onFire] immediately.
     */
    fun runWithSniperGate(context: Context, onFire: () -> Unit) {
        if (!ScamFeaturesHub.isEnabled(ScamFeaturesHub.ID_SNIPER_SHUTTER)) {
            onFire()
            return
        }
        _telemetry.value = _telemetry.value.copy(sniperArmed = true)
        ensureSniper(context).arm(hapticOnFire = true) {
            _telemetry.value = _telemetry.value.copy(sniperArmed = false)
            onFire()
        }
    }

    fun probeFlickerAndSyncConcert(rowLumaMeans: FloatArray, readoutMs: Float = 16.6f): FlickerPhaseLock.DetectionResult {
        val result = FlickerPhaseLock.detectFlicker(rowLumaMeans, readoutMs)
        _telemetry.value = _telemetry.value.copy(detectedFlickerHz = result.detectedHz)
        if (result.detectedHz > 0f &&
            ScamFeaturesHub.isEnabled(ScamFeaturesHub.ID_FLICKER_PHASE_LOCK) &&
            ConcertModeProfile.config.value.enabled
        ) {
            ConcertModeProfile.applyDetectedFlicker(result.detectedHz)
        }
        return result
    }

    fun feedZoneTrapSharpness(normalizedSharpness: Float, onFire: () -> Unit): Boolean {
        if (!ScamFeaturesHub.isEnabled(ScamFeaturesHub.ID_ZONE_TRAP_FOCUS)) return false
        val fired = ZoneTrapFocusController.onSharpnessSample(normalizedSharpness)
        if (fired) onFire()
        return fired
    }

    fun feedAcousticFrame(
        pcm: ShortArray,
        length: Int,
        sampleRateHz: Int,
        band: AcousticTransientTrigger.TargetBand = AcousticTransientTrigger.TargetBand.CLAP,
        onFire: () -> Unit,
    ): AcousticTransientTrigger.FrameAnalysis {
        val analysis = AcousticTransientTrigger.analyzePcm16(pcm, length, sampleRateHz, band)
        _telemetry.value = _telemetry.value.copy(windShakeRisk = analysis.windShakeRisk)
        if (ScamFeaturesHub.isEnabled(ScamFeaturesHub.ID_ACOUSTIC_TRANSIENT) && analysis.triggered) {
            val now = System.currentTimeMillis()
            if (now - _telemetry.value.lastAcousticTriggerMs > 1200L) {
                _telemetry.value = _telemetry.value.copy(lastAcousticTriggerMs = now)
                onFire()
            }
        }
        return analysis
    }

    fun recordDarkroomFrameIfActive(uri: String, exposureLabel: String = ""): Boolean {
        if (!ScamFeaturesHub.isEnabled(ScamFeaturesHub.ID_DARKROOM_ROLL)) return false
        return DarkroomRollManager.recordFrame(uri, exposureLabel)
    }

    fun compareGhostGuideFrame(previewBmp: Bitmap, referenceSig: FloatArray): Float {
        if (!GhostGuideOverlayState.config.value.enabled) return 0f
        val sig = GhostGuideOverlayState.computeEdgeSignature(previewBmp)
        return GhostGuideOverlayState.compareSignatures(sig, referenceSig)
    }

    fun selectMicroTremorBurst(
        dPitchesRad: FloatArray,
        dYawsRad: FloatArray,
        focalLengthPx: Float,
        targetCount: Int = 4,
    ): List<Int> {
        val n = minOf(dPitchesRad.size, dYawsRad.size)
        val samples = List(n) { i ->
            MicroTremorPixelShift.estimateDisplacement(dPitchesRad[i], dYawsRad[i], focalLengthPx)
        }
        return MicroTremorPixelShift.selectBestBurstIndices(samples, targetCount)
    }

    fun deskewIfEnabled(
        bitmap: Bitmap,
        focalLengthPx: Float,
        readoutMs: Float,
        samples: List<RollingShutterDeskew.GyroSample>,
    ): Bitmap {
        if (!ScamFeaturesHub.isEnabled(ScamFeaturesHub.ID_ROLLING_SHUTTER_DESKEW)) return bitmap
        val table = RollingShutterDeskew.buildRowShiftTable(bitmap.height, focalLengthPx, readoutMs, samples)
        return RollingShutterDeskew.applyDeskew(bitmap, table)
    }

    fun suppressGlareIfEnabled(frames: List<Bitmap>, strength: Float = 0.75f): Bitmap? {
        if (!ScamFeaturesHub.isEnabled(ScamFeaturesHub.ID_SOFTWARE_CPL)) return frames.firstOrNull()
        return SoftwareCplFilter.suppressGlare(frames, strength)
    }

    fun mergeMotionBrushIfEnabled(frames: List<Bitmap>, varianceThreshold: Float = 0.008f): Bitmap? {
        if (!ScamFeaturesHub.isEnabled(ScamFeaturesHub.ID_VIRTUAL_ND_BRUSH)) return frames.firstOrNull()
        return VirtualNdMotionBrush.merge(frames, varianceThreshold)
    }

    /**
     * Returns the effective Concert Mode capture snapshot when enabled (null when off).
     */
    fun activeConcertOverrides(): ConcertModeProfile.Config? {
        val cfg = ConcertModeProfile.config.value
        return cfg.takeIf { it.enabled }
    }

    fun activeDirectorAudioCamera(): String? = MultiLensDirectorController.state.value.activeAudioCameraId

    fun release() {
        runCatching { sniperController?.cancel() }
        _telemetry.value = _telemetry.value.copy(sniperArmed = false)
    }
}
