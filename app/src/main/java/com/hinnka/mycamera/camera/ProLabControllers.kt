package com.hinnka.mycamera.camera

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.pow

// --- #11 Tilt-Shift / Miniature Lens ---
data class TiltShiftState(
    val enabled: Boolean = false,
    val centerY: Float = 0.5f,
    val bandWidth: Float = 0.24f,
    val angleDeg: Float = 0f,
    val strength: Float = 0.65f,
)

// --- #12 Slit-Scan / Time-Warp ---
enum class SlitScanDirection(val label: String) {
    HORIZONTAL("Left -> Right"),
    VERTICAL("Top -> Bottom"),
    ;
    fun next(): SlitScanDirection = entries[(ordinal + 1) % entries.size]
}

data class SlitScanState(
    val enabled: Boolean = false,
    val isScanning: Boolean = false,
    val direction: SlitScanDirection = SlitScanDirection.HORIZONTAL,
    val durationSec: Int = 3,
    val progress: Float = 0f,
)

// --- #13 Polaroid / Instant Film Chemistry ---
enum class InstantFilmProfile(val label: String, val borderHex: Long, val warmTint: Float) {
    OFF("Off", 0xFFF7F4EC, 0f),
    FRESH_SX70("SX-70 Fresh", 0xFFF7F4EC, 0.08f),
    EXPIRED_600("600 Expired", 0xFFEDE6D6, 0.18f),
    INSTAX_COOL("Instax Cool", 0xFFFFFFFF, -0.06f),
    BW_600("600 B&W", 0xFFF4F4F2, 0f),
    ;
    fun next(): InstantFilmProfile = entries[(ordinal + 1) % entries.size]
}

data class InstantFilmState(
    val profile: InstantFilmProfile = InstantFilmProfile.OFF,
    val developingProgress: Float = 1f,
)

// --- #14 Dual-Camera Concurrent PiP ---
enum class DualPipCorner(val label: String) {
    TOP_RIGHT("Top-Right"),
    TOP_LEFT("Top-Left"),
    BOTTOM_RIGHT("Bottom-Right"),
    BOTTOM_LEFT("Bottom-Left"),
    ;
    fun next(): DualPipCorner = entries[(ordinal + 1) % entries.size]
}

data class DualCameraPipState(
    val enabled: Boolean = false,
    val corner: DualPipCorner = DualPipCorner.TOP_RIGHT,
    val swapMain: Boolean = false,
)

// --- #15 "Holy Grail" Flicker-Free Timelapse Ramping ---
data class HolyGrailTimelapseState(
    val enabled: Boolean = false,
    val smoothingAlpha: Float = 0.22f,
    val smoothedEv: Float = 0f,
    val frameCount: Int = 0,
)

// --- #16 Schwarzschild Reciprocity Failure ---
enum class ReciprocityFilmStock(val label: String, val pExponent: Float, val colorShiftHint: String) {
    OFF("Off", 1.0f, "Linear digital"),
    PORTRA_400("Portra 400", 1.30f, "Warm magenta >1s"),
    VELVIA_50("Velvia 50", 1.36f, "Deep green/cyan >4s"),
    HP5_PLUS("Ilford HP5+", 1.31f, "Neutral boost >1s"),
    CINESTILL_800T("CineStill 800T", 1.33f, "Cool tungsten >2s"),
    ;
    fun next(): ReciprocityFilmStock = entries[(ordinal + 1) % entries.size]

    fun effectiveExposureSeconds(meteredSeconds: Float): Float {
        if (this == OFF || meteredSeconds <= 1f) return meteredSeconds
        return meteredSeconds.pow(pExponent)
    }
}

// --- #18 Live Lens Sharpness Heatmap ---
data class SharpnessHeatmapState(
    val enabled: Boolean = false,
    val centerScore: Int = 0,
    val edgeScore: Int = 0,
)

// --- #20 Custom Volume-Key Profiles ---
enum class VolumeKeyAction(val label: String) {
    SHUTTER("Shutter"),
    ZOOM("Zoom Step"),
    EXPOSURE_COMP("±EV Step"),
    AE_AF_LOCK("AE/AF Lock"),
    ;
    fun next(): VolumeKeyAction = entries[(ordinal + 1) % entries.size]
}

// --- Unified Pro Lab State (single reactive store, zero ViewModel bloat) ---
data class ProLabState(
    val cfrVideoLockEnabled: Boolean = false,              // #3
    val afFocusOverlayEnabled: Boolean = true,             // #4
    val motionPhotoEnabled: Boolean = false,               // #6
    val highlightRecoveryStrength: Float = 0f,             // #7 (0..1)
    val ultraHdrJpegREnabled: Boolean = false,             // #8
    val rawDetailSharpen: Float = 0.25f,                   // #10 (0..1)
    val tiltShift: TiltShiftState = TiltShiftState(),      // #11
    val slitScan: SlitScanState = SlitScanState(),         // #12
    val instantFilm: InstantFilmState = InstantFilmState(), // #13
    val dualPip: DualCameraPipState = DualCameraPipState(), // #14
    val holyGrail: HolyGrailTimelapseState = HolyGrailTimelapseState(), // #15
    val reciprocity: ReciprocityFilmStock = ReciprocityFilmStock.OFF, // #16
    val sharpnessHeatmap: SharpnessHeatmapState = SharpnessHeatmapState(), // #18
    val volumeKeyAction: VolumeKeyAction = VolumeKeyAction.SHUTTER, // #20
    val universalDepthEnabled: Boolean = false,
    val depthEnabledModes: Set<String> = emptySet(),
)

/**
 * Coordinates the lightweight Pro Lab features across Camera, Video, Optics, Film Physics,
 * and Gallery without cluttering `CameraViewModel`.
 */
object ProLabStore {
    private val _state = MutableStateFlow(ProLabState())
    val state: StateFlow<ProLabState> = _state.asStateFlow()

    // #4 AF focus rectangles keyed by photoId (normalized 0..1)
    private val afRectsByPhotoId = ConcurrentHashMap<String, AfFocusPoint>()
    @Volatile
    var lastTapFocusPoint: AfFocusPoint? = null
        private set

    data class AfFocusPoint(val nx: Float, val ny: Float, val radius: Float = 0.06f)

    fun recordTapFocus(nx: Float, ny: Float) {
        lastTapFocusPoint = AfFocusPoint(nx.coerceIn(0f, 1f), ny.coerceIn(0f, 1f))
    }

    fun attachLastFocusPointToPhoto(photoId: String) {
        val pt = lastTapFocusPoint ?: return
        afRectsByPhotoId[photoId] = pt
    }

    fun getFocusPointForPhoto(photoId: String): AfFocusPoint? = afRectsByPhotoId[photoId]

    fun update(transform: (ProLabState) -> ProLabState) {
        _state.update(transform)
    }

    fun nextHolyGrailEv(meteredEv: Float): Float {
        val cur = _state.value.holyGrail
        if (!cur.enabled) return meteredEv
        val smoothed = if (cur.frameCount == 0) {
            meteredEv
        } else {
            cur.smoothedEv + cur.smoothingAlpha * (meteredEv - cur.smoothedEv)
        }
        _state.value = _state.value.copy(
            holyGrail = cur.copy(smoothedEv = smoothed, frameCount = cur.frameCount + 1)
        )
        return smoothed
    }

    fun resetHolyGrail() {
        val cur = _state.value.holyGrail
        _state.value = _state.value.copy(holyGrail = cur.copy(smoothedEv = 0f, frameCount = 0))
    }
}
