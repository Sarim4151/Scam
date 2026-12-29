package com.hinnka.mycamera.camera

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.ColorSpace
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.params.StreamConfigurationMap
import android.hardware.display.DisplayManager
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES30
import android.os.Build
import android.os.PowerManager
import android.util.Range
import android.util.Size
import android.view.Display
import com.hinnka.mycamera.raw.ForwardMatrixPolicy
import com.hinnka.mycamera.utils.PLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import kotlin.math.max

/**
 * Runtime hardware capability prober cached at startup and updated with live
 * memory/thermal pressure signals. Contains zero hardcoded phone-model checks.
 */
object DeviceCapabilityProfile {
    private const val TAG = "DeviceCapabilityProfile"
    private const val DEFAULT_FALLBACK_RAW_WIDTH = 4000
    private const val DEFAULT_FALLBACK_RAW_HEIGHT = 3000

    data class LensCapability(
        val cameraId: String,
        val isPhysical: Boolean,
        val lensFacing: Int,
        val focalLengths: List<Float>,
        val hardwareLevel: Int,
        val supportsRaw: Boolean,
        val supportsBurstCapture: Boolean,
        val supportsConstrainedHighSpeed: Boolean,
        val hasColorTransform1: Boolean,
        val hasColorTransform2: Boolean,
        val hasForwardMatrix1: Boolean,
        val hasForwardMatrix2: Boolean,
        val forwardMatrixStatus: String,
        val illuminant1: Int?,
        val illuminant2: Int?,
        val hasNoiseProfile: Boolean,
        val bestRawFormat: Int?,
        val maxRawSize: Size?,
        val maxJpegSize: Size?,
        val maxJpegRSize: Size?,
        val maxYuvSize: Size?,
        val supportsP010: Boolean,
        val fpsRanges: List<Range<Int>>,
        val highSpeedFpsRanges: List<Range<Int>>,
        val supportsOis: Boolean,
        val supportsPreviewStabilization: Boolean,
        val supportsDisplayP3: Boolean,
        val supportsHotPixelHq: Boolean = false,
        val supportsAberrationHq: Boolean = false,
        val supportsLensShadingMap: Boolean = false,
    ) {
        val hardwareLevelLabel: String
            get() = when (hardwareLevel) {
                CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
                CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
                CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
                CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
                CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
                else -> "UNKNOWN($hardwareLevel)"
            }

        val facingLabel: String
            get() = when (lensFacing) {
                CameraCharacteristics.LENS_FACING_BACK -> "Back"
                CameraCharacteristics.LENS_FACING_FRONT -> "Front"
                CameraCharacteristics.LENS_FACING_EXTERNAL -> "External"
                else -> "Unknown"
            }

        val rawFormatLabel: String
            get() = when (bestRawFormat) {
                ImageFormat.RAW12 -> "RAW12"
                ImageFormat.RAW10 -> "RAW10"
                ImageFormat.RAW_SENSOR -> "RAW_SENSOR"
                else -> "None"
            }

        val maxFps: Int
            get() = maxOf(
                fpsRanges.maxOfOrNull { it.upper } ?: 30,
                highSpeedFpsRanges.maxOfOrNull { it.upper } ?: 0,
            )
    }

    data class GpuCapability(
        val glVersion: String = "Unprobed",
        val supportsHalfFloatFbo: Boolean = true,
        val supportsFloat32Fbo: Boolean = false,
        val max3dTextureSize: Int = 64,
        val supportsTetrahedralLut: Boolean = true,
        val recommendedLutSize: Int = 65,
        val probed: Boolean = false,
    ) {
        val activePrecisionLabel: String
            get() = when {
                supportsFloat32Fbo -> "RGBA32F / RGBA16F"
                supportsHalfFloatFbo -> "RGBA16F"
                else -> "RGBA8 (Fallback)"
            }

        val lutSamplingLabel: String
            get() = if (supportsTetrahedralLut) "Tetrahedral (texelFetch)" else "Trilinear (GL_LINEAR)"
    }

    data class DisplayAndEncoderCapability(
        val isWideColorGamut: Boolean = false,
        val isHdrDisplay: Boolean = false,
        val maxHevcWidth: Int = 3840,
        val maxHevcHeight: Int = 2160,
        val maxHevcFps: Int = 60,
        val maxHevcBitrateBps: Int = 100_000_000,
        val supportsHevc10Bit: Boolean = false,
        val maxAvcWidth: Int = 3840,
        val maxAvcHeight: Int = 2160,
        val maxAvcBitrateBps: Int = 60_000_000,
        val supportsApv422: Boolean = false,
        val maxApvWidth: Int = 0,
        val maxApvHeight: Int = 0,
        val maxApvBitrateBps: Int = 0,
    ) {
        val maxHevcBitrateMbps: Int
            get() = (maxHevcBitrateBps / 1_000_000).coerceAtLeast(1)
    }

    data class RuntimeResourceState(
        val availMemBytes: Long = 0L,
        val totalMemBytes: Long = 0L,
        val lowMemory: Boolean = false,
        val cpuCores: Int = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
        val thermalStatus: Int = PowerManager.THERMAL_STATUS_NONE,
        val trimMemoryLevel: Int = 0,
    ) {
        private val activeRunningTrimLevel: Int
            get() = if (trimMemoryLevel <= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) trimMemoryLevel else 0

        val isMemoryPressure: Boolean
            get() = lowMemory ||
                activeRunningTrimLevel >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                (totalMemBytes > 0L && availMemBytes in 1L until (totalMemBytes * 15L) / 100L) ||
                availMemBytes in 1L..(900L * 1024L * 1024L)

        val isThermalThrottled: Boolean
            get() = thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE

        val backoffScale: Float
            get() = when {
                activeRunningTrimLevel >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
                    availMemBytes in 1L..(450L * 1024L * 1024L) ||
                    thermalStatus >= PowerManager.THERMAL_STATUS_CRITICAL -> 0.25f
                isMemoryPressure || isThermalThrottled -> 0.50f
                else -> 1.0f
            }

        val thermalStatusLabel: String
            get() = when (thermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "Normal"
                PowerManager.THERMAL_STATUS_LIGHT -> "Light"
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
                PowerManager.THERMAL_STATUS_SEVERE -> "Severe (Backoff)"
                PowerManager.THERMAL_STATUS_CRITICAL -> "Critical (Backoff)"
                PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency (Backoff)"
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
                else -> "Unknown($thermalStatus)"
            }

        val backoffStateLabel: String
            get() = when {
                backoffScale <= 0.25f -> "Critical Backoff (25%)"
                backoffScale < 1.0f -> "Pressure Backoff (50%)"
                else -> "Full Peak (100%)"
            }
    }

    data class Snapshot(
        val lenses: List<LensCapability>,
        val gpu: GpuCapability,
        val displayAndEncoder: DisplayAndEncoderCapability,
        val resources: RuntimeResourceState,
        val dynamicMaxRawBurstFrames: Int,
        val probedAtMs: Long,
    ) {
        val anyLensSupportsDisplayP3: Boolean
            get() = lenses.any { it.supportsDisplayP3 }

        val anyLensSupportsUltraHdr: Boolean
            get() = lenses.any { it.maxJpegRSize != null }

        val shouldDefaultDisplayP3: Boolean
            get() = displayAndEncoder.isWideColorGamut

        val shouldDefaultUltraHdr: Boolean
            get() = displayAndEncoder.isHdrDisplay && (anyLensSupportsUltraHdr || Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _profileFlow = MutableStateFlow<Snapshot?>(null)
    val profileFlow: StateFlow<Snapshot?> = _profileFlow.asStateFlow()

    @Volatile
    private var cachedLenses: List<LensCapability>? = null

    @Volatile
    private var cachedDisplayAndEncoder: DisplayAndEncoderCapability? = null

    @Volatile
    private var cachedGpu: GpuCapability = GpuCapability()

    @Volatile
    private var currentTrimMemoryLevel: Int = 0

    fun current(): Snapshot? = _profileFlow.value

    /** Returns the primary front-facing lens capability probed with full rear-lens parity. */
    fun frontLens(snapshot: Snapshot? = current()): LensCapability? =
        snapshot?.lenses?.firstOrNull { it.lensFacing == CameraCharacteristics.LENS_FACING_FRONT }

    /**
     * Picks the smoothest preview FPS range for [cameraId]:
     * prefers [60, 60] / [30, 60] in good light, relaxing to [15, 30] in low light / Night mode.
     */
    fun preferredPreviewFpsRange(
        cameraId: String?,
        isLowLight: Boolean,
        snapshot: Snapshot? = current(),
    ): Range<Int>? {
        val lens = snapshot?.lenses?.firstOrNull { it.cameraId == cameraId } ?: return null
        val ranges = lens.fpsRanges
        if (ranges.isEmpty()) return null
        return if (isLowLight) {
            ranges.firstOrNull { it.lower <= 15 && it.upper == 30 }
                ?: ranges.minByOrNull { it.lower }
        } else {
            ranges.firstOrNull { it.lower == 60 && it.upper == 60 }
                ?: ranges.firstOrNull { it.lower >= 30 && it.upper == 60 }
                ?: ranges.maxByOrNull { it.upper }
        }
    }

    fun probeAsync(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            // Never create an offscreen EGL/GLES context during Application.onCreate;
            // GPU extensions are recorded on the real GL thread via recordGpuCapabilities().
            runCatching { refresh(appContext, probeGpuIfNeeded = false) }
                .onFailure { PLog.w(TAG, "Async capability probe failed: ${it.message}") }
        }
    }

    fun getSnapshot(context: Context): Snapshot {
        return _profileFlow.value ?: refresh(context.applicationContext, probeGpuIfNeeded = false)
    }

    fun refresh(context: Context, probeGpuIfNeeded: Boolean = false): Snapshot {
        val appContext = context.applicationContext
        val lenses = cachedLenses ?: runCatching { probeLenses(appContext) }
            .onFailure { PLog.w(TAG, "probeLenses failed: ${it.message}") }
            .getOrDefault(emptyList())
            .also { if (it.isNotEmpty()) cachedLenses = it }
        val displayAndEncoder = cachedDisplayAndEncoder
            ?: runCatching { probeDisplayAndEncoder(appContext) }
                .onFailure { PLog.w(TAG, "probeDisplayAndEncoder failed: ${it.message}") }
                .getOrDefault(DisplayAndEncoderCapability())
                .also { cachedDisplayAndEncoder = it }
        if (probeGpuIfNeeded && !cachedGpu.probed) {
            runCatching { probeGpuWithOffscreenEgl() }.getOrNull()?.let { cachedGpu = it }
        }
        val resources = runCatching { readRuntimeResources(appContext) }
            .onFailure { PLog.w(TAG, "readRuntimeResources failed: ${it.message}") }
            .getOrDefault(RuntimeResourceState())
        val referenceRaw = lenses.firstOrNull { it.supportsRaw && it.maxRawSize != null }?.maxRawSize
        val dynamicFrames = computeMaxRawBurstFrames(
            rawWidth = referenceRaw?.width ?: DEFAULT_FALLBACK_RAW_WIDTH,
            rawHeight = referenceRaw?.height ?: DEFAULT_FALLBACK_RAW_HEIGHT,
            resources = resources,
        )
        return Snapshot(
            lenses = lenses,
            gpu = cachedGpu,
            displayAndEncoder = displayAndEncoder,
            resources = resources,
            dynamicMaxRawBurstFrames = dynamicFrames,
            probedAtMs = System.currentTimeMillis(),
        ).also { _profileFlow.value = it }
    }

    private val trimMemoryListeners = java.util.concurrent.CopyOnWriteArrayList<(Int) -> Unit>()

    fun registerTrimMemoryListener(listener: (Int) -> Unit) {
        trimMemoryListeners.addIfAbsent(listener)
    }

    fun unregisterTrimMemoryListener(listener: (Int) -> Unit) {
        trimMemoryListeners.remove(listener)
    }

    fun onTrimMemory(context: Context, level: Int) {
        // Ignore non-foreground UI lifecycle notifications (TRIM_MEMORY_UI_HIDDEN = 20, BACKGROUND = 40, etc.)
        // so opening Gallery or switching apps never latches permanent low-memory throttling.
        when {
            level == 0 -> currentTrimMemoryLevel = 0
            level <= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> {
                currentTrimMemoryLevel = max(currentTrimMemoryLevel, level)
            }
        }
        trimMemoryListeners.forEach { it(level) }
        if (_profileFlow.value != null) {
            refresh(context.applicationContext, probeGpuIfNeeded = false)
        }
    }

    fun recordGpuCapabilities(
        glVersion: String,
        supportsHalfFloatFbo: Boolean,
        supportsFloat32Fbo: Boolean,
        max3dTextureSize: Int,
    ) {
        val supportsTetrahedral = max3dTextureSize >= 32
        val recommendedLut = when {
            max3dTextureSize >= 65 -> 65
            max3dTextureSize >= 33 -> 33
            else -> maxOf(16, max3dTextureSize)
        }
        cachedGpu = GpuCapability(
            glVersion = glVersion,
            supportsHalfFloatFbo = supportsHalfFloatFbo,
            supportsFloat32Fbo = supportsFloat32Fbo,
            max3dTextureSize = max3dTextureSize,
            supportsTetrahedralLut = supportsTetrahedral,
            recommendedLutSize = recommendedLut,
            probed = true,
        )
        _profileFlow.value?.let { existing ->
            _profileFlow.value = existing.copy(gpu = cachedGpu)
        }
    }

    fun shouldUseTetrahedralLut(): Boolean = cachedGpu.supportsTetrahedralLut

    fun computeMaxRawBurstFrames(
        rawWidth: Int,
        rawHeight: Int,
        resources: RuntimeResourceState? = null,
        bytesPerPixel: Int = 2,
    ): Int {
        val res = resources ?: _profileFlow.value?.resources
        val safeW = rawWidth.coerceAtLeast(1).toLong()
        val safeH = rawHeight.coerceAtLeast(1).toLong()
        val frameBytes = (safeW * safeH * bytesPerPixel.coerceAtLeast(1)).coerceAtLeast(1L)
        val availBytes = res?.availMemBytes?.takeIf { it > 0L } ?: (900L * 1024L * 1024L)
        val budgetBytes = (availBytes * 28L) / 100L
        val ramCap = (budgetBytes / frameBytes).toInt().coerceIn(1, 10)
        val backoff = res?.backoffScale ?: 1.0f
        val scaledCap = when {
            backoff <= 0.25f -> minOf(ramCap, 2)
            backoff < 1.0f -> minOf(ramCap, 5)
            availBytes >= 2_200L * 1024L * 1024L -> minOf(ramCap, 10)
            availBytes >= 1_200L * 1024L * 1024L -> minOf(ramCap, 7)
            else -> minOf(ramCap, 5)
        }
        return scaledCap.coerceIn(if (backoff <= 0.25f) 1 else 2, MultiFrameConfig.DEFAULT_HDR_PLUS_FRAME_COUNT.coerceAtLeast(10))
    }

    /** Returns fresh free system RAM in bytes straight from ActivityManager (never stale). */
    fun readLiveAvailMemBytes(context: Context): Long {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 0L
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return info.availMem
    }

    /**
     * Super-Resolution output long-edge cap scaled by live free RAM and heap limit.
     */
    fun recommendedMaxOutputEdge(context: Context): Int {
        val availMb = readLiveAvailMemBytes(context) / (1024L * 1024L)
        val heapMb = Runtime.getRuntime().maxMemory() / (1024L * 1024L)
        return when {
            availMb >= 1800L && heapMb >= 512L -> 6144
            availMb >= 1100L && heapMb >= 384L -> 4608
            availMb >= 700L -> 3840
            else -> 2560
        }
    }

    /**
     * Image decode long-edge for single- or multi-frame processors capped to prevent OOM and lag.
     */
    fun recommendedProcessingEdge(context: Context, frameCount: Int = 1): Int {
        val availMb = readLiveAvailMemBytes(context) / (1024L * 1024L)
        return if (frameCount <= 1) {
            when {
                availMb >= 1500L -> 4096
                availMb >= 900L -> 3072
                else -> 2560
            }
        } else {
            when {
                availMb >= 1500L -> 2560
                availMb >= 900L -> 2048
                else -> 1600
            }
        }
    }

    /**
     * Dynamically scales the in-memory LUT cache capacity from live free RAM and heap limit
     * so scrolling and previewing 400+ LUTs stays instant without risking OOM crashes.
     */
    fun recommendedLutCacheCount(context: Context): Int {
        val availMb = readLiveAvailMemBytes(context) / (1024L * 1024L)
        val heapMb = Runtime.getRuntime().maxMemory() / (1024L * 1024L)
        return when {
            availMb >= 1400L && heapMb >= 512L -> 96
            availMb >= 1000L && heapMb >= 384L -> 64
            availMb >= 650L -> 40
            else -> 24
        }
    }

    /**
     * Dynamically scales the in-memory frame template cache from live free RAM and heap limit.
     */
    fun recommendedFrameCacheCount(context: Context): Int {
        val availMb = readLiveAvailMemBytes(context) / (1024L * 1024L)
        val heapMb = Runtime.getRuntime().maxMemory() / (1024L * 1024L)
        return when {
            availMb >= 1400L && heapMb >= 512L -> 48
            availMb >= 1000L && heapMb >= 384L -> 32
            availMb >= 650L -> 20
            else -> 12
        }
    }

    /**
     * Dynamically scales the reverse-geocoding location cache from live free RAM and heap limit.
     */
    fun recommendedLocationCacheCount(context: Context): Int {
        val availMb = readLiveAvailMemBytes(context) / (1024L * 1024L)
        val heapMb = Runtime.getRuntime().maxMemory() / (1024L * 1024L)
        return when {
            availMb >= 1400L && heapMb >= 512L -> 1024
            availMb >= 1000L && heapMb >= 384L -> 512
            availMb >= 650L -> 256
            else -> 128
        }
    }

    /**
     * Dynamically scales the gallery editor source bitmap cache count from live free RAM.
     */
    fun recommendedGallerySourceCacheCount(context: Context): Int {
        val availMb = readLiveAvailMemBytes(context) / (1024L * 1024L)
        val heapMb = Runtime.getRuntime().maxMemory() / (1024L * 1024L)
        return when {
            availMb >= 1400L && heapMb >= 512L -> 10
            availMb >= 1000L && heapMb >= 384L -> 7
            availMb >= 650L -> 5
            else -> 3
        }
    }

    /**
     * Dynamically computes a safe byte budget for Gallery LRU bitmap caches based on heap limit
     * and live free RAM (up to 1.5x when RAM is plentiful, down to 0.7x under memory pressure).
     */
    fun recommendedGalleryCacheBytes(context: Context, baseDivisor: Int): Int {
        val heap = Runtime.getRuntime().maxMemory().coerceAtLeast(64L * 1024L * 1024L)
        val availMb = readLiveAvailMemBytes(context) / (1024L * 1024L)
        val scale = when {
            availMb >= 1100L -> 1.5f
            availMb >= 750L -> 1.25f
            availMb >= 450L -> 1.0f
            else -> 0.7f
        }
        val rawBytes = ((heap.toDouble() / baseDivisor.coerceAtLeast(1)) * scale).toLong()
        val maxSafe = heap / 4L
        return rawBytes.coerceIn(8L * 1024L * 1024L, minOf(maxSafe, Int.MAX_VALUE / 2L)).toInt()
    }

    /**
     * Dynamically scales preview-frame capture resolution for Slit-Scan, Live Composite,
     * and Virtual ND from live free RAM and heap limit (up to 1440 px with plenty of RAM).
     */
    fun recommendedCapturePreviewEdge(context: Context, multiFrame: Boolean = true): Int {
        val availMb = readLiveAvailMemBytes(context) / (1024L * 1024L)
        val heapMb = Runtime.getRuntime().maxMemory() / (1024L * 1024L)
        return when {
            availMb >= 1400L && heapMb >= 512L -> if (multiFrame) 1280 else 1440
            availMb >= 900L && heapMb >= 384L -> if (multiFrame) 1080 else 1280
            availMb >= 550L -> if (multiFrame) 900 else 1080
            else -> if (multiFrame) 640 else 720
        }
    }

    /**
     * Dynamically caps Virtual ND burst accumulation frames based on live free RAM.
     */
    fun recommendedVirtualNdMaxFrames(context: Context, requestedFrames: Int): Int {
        val availMb = readLiveAvailMemBytes(context) / (1024L * 1024L)
        val heapMb = Runtime.getRuntime().maxMemory() / (1024L * 1024L)
        val maxFrames = when {
            availMb >= 1400L && heapMb >= 512L -> 32
            availMb >= 900L && heapMb >= 384L -> 24
            availMb >= 550L -> 16
            else -> 8
        }
        return requestedFrames.coerceIn(2, maxFrames)
    }

    /**
     * Dynamically scales the camera preview texture long-edge cap (1600 / 1920 / 2560 px)
     * from the cached capability profile without allocating or requiring a Context.
     */
    fun recommendedPreviewTextureLongEdge(): Int {
        val res = _profileFlow.value?.resources ?: return 1920
        val availMb = res.availMemBytes / (1024L * 1024L)
        return when {
            res.backoffScale < 1.0f || availMb in 1L..549L -> 1600
            availMb >= 1200L -> 2560
            else -> 1920
        }
    }

    /**
     * Dynamically picks the (short, long) edge limits before RAW rendering switches from
     * the fast full-frame path to bounded-memory tiling.
     */
    fun recommendedRawFullFrameLimits(): Pair<Int, Int> {
        val res = _profileFlow.value?.resources ?: return 3_072 to 4_096
        val availMb = res.availMemBytes / (1024L * 1024L)
        return if (res.backoffScale >= 1.0f && availMb >= 1400L) {
            4_096 to 6_144
        } else {
            3_072 to 4_096
        }
    }

    private fun readRuntimeResources(context: Context): RuntimeResourceState {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        // Clear foreground trim flags only after memory comfortably recovers (hysteresis >25% total RAM)
        val recoveryThreshold = maxOf(512L * 1024L * 1024L, memInfo.totalMem / 4L)
        if (!memInfo.lowMemory && memInfo.availMem > recoveryThreshold &&
            currentTrimMemoryLevel <= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        ) {
            currentTrimMemoryLevel = 0
        }
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val thermal = pm?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE
        return RuntimeResourceState(
            availMemBytes = memInfo.availMem,
            totalMemBytes = memInfo.totalMem,
            lowMemory = memInfo.lowMemory,
            cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
            thermalStatus = thermal,
            trimMemoryLevel = currentTrimMemoryLevel,
        )
    }

    private fun probeLenses(context: Context): List<LensCapability> {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return emptyList()
        val results = mutableListOf<LensCapability>()
        val seenIds = linkedSetOf<String>()

        fun inspectCamera(id: String, isPhysical: Boolean) {
            if (!seenIds.add(id)) return
            val chars = runCatching { cameraManager.getCameraCharacteristics(id) }.getOrNull() ?: return
            val capabilities = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: intArrayOf()
            val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val hardwareLevel = chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
                ?: CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED
            val supportsRaw = capabilities.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_RAW)
            val supportsBurst = capabilities.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_BURST_CAPTURE)
            val supportsHighSpeed = capabilities.contains(
                CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_CONSTRAINED_HIGH_SPEED_VIDEO
            )

            val rawCandidates = listOf(ImageFormat.RAW12, ImageFormat.RAW10, ImageFormat.RAW_SENSOR)
            var bestRawFormat: Int? = null
            var maxRawSize: Size? = null
            if (map != null && supportsRaw) {
                for (fmt in rawCandidates) {
                    val sizes = allSizesForFormat(map, fmt)
                    val largest = sizes.maxByOrNull { it.width.toLong() * it.height.toLong() }
                    if (largest != null) {
                        if (maxRawSize == null ||
                            largest.width.toLong() * largest.height.toLong() >
                            maxRawSize.width.toLong() * maxRawSize.height.toLong()
                        ) {
                            maxRawSize = largest
                            bestRawFormat = fmt
                        } else if (bestRawFormat == null) {
                            bestRawFormat = fmt
                        }
                    }
                }
            }

            val maxJpegSize = map?.let { m ->
                allSizesForFormat(m, ImageFormat.JPEG).maxByOrNull { it.width.toLong() * it.height.toLong() }
            }
            val maxJpegRSize = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && map != null) {
                allSizesForFormat(map, ImageFormat.JPEG_R).maxByOrNull { it.width.toLong() * it.height.toLong() }
            } else {
                null
            }
            val maxYuvSize = map?.let { m ->
                allSizesForFormat(m, ImageFormat.YUV_420_888).maxByOrNull { it.width.toLong() * it.height.toLong() }
            }
            val supportsP010 = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && map != null) {
                allSizesForFormat(map, ImageFormat.YCBCR_P010).isNotEmpty() ||
                    capabilities.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_DYNAMIC_RANGE_TEN_BIT)
            } else {
                false
            }

            val fpsRanges = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)?.toList().orEmpty()
            val highSpeedRanges = if (supportsHighSpeed && map != null) {
                runCatching {
                    map.highSpeedVideoSizes?.flatMap { size ->
                        runCatching { map.getHighSpeedVideoFpsRangesFor(size)?.toList().orEmpty() }
                            .getOrDefault(emptyList())
                    }.orEmpty().distinctBy { "${it.lower}-${it.upper}" }
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }

            val forwardMatrices = ForwardMatrixPolicy.fromCharacteristics(chars, rejectPlaceholder = true)
            val hasCm1 = chars.get(CameraCharacteristics.SENSOR_COLOR_TRANSFORM1) != null
            val hasCm2 = chars.get(CameraCharacteristics.SENSOR_COLOR_TRANSFORM2) != null
            val fmStatus = when {
                forwardMatrices.isPlaceholder -> "Placeholder rejected (using ColorMatrix)"
                forwardMatrices.first != null && forwardMatrices.second != null -> "Valid FM1 + FM2"
                forwardMatrices.first != null -> "Valid FM1"
                hasCm1 -> "ColorMatrix only"
                else -> "sRGB D65 fallback"
            }

            val oisModes = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION) ?: intArrayOf()
            val stabModes = chars.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES) ?: intArrayOf()
            val previewStab = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                stabModes.contains(CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION)
            val supportsP3 = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                runCatching {
                    chars.get(CameraCharacteristics.REQUEST_AVAILABLE_COLOR_SPACE_PROFILES)
                        ?.getSupportedColorSpaces(ImageFormat.JPEG)
                        ?.contains(ColorSpace.Named.DISPLAY_P3) == true
                }.getOrDefault(false)
            } else {
                false
            }

            results.add(
                LensCapability(
                    cameraId = id,
                    isPhysical = isPhysical,
                    lensFacing = chars.get(CameraCharacteristics.LENS_FACING) ?: CameraCharacteristics.LENS_FACING_BACK,
                    focalLengths = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.toList().orEmpty(),
                    hardwareLevel = hardwareLevel,
                    supportsRaw = supportsRaw,
                    supportsBurstCapture = supportsBurst,
                    supportsConstrainedHighSpeed = supportsHighSpeed,
                    hasColorTransform1 = hasCm1,
                    hasColorTransform2 = hasCm2,
                    hasForwardMatrix1 = forwardMatrices.first != null,
                    hasForwardMatrix2 = forwardMatrices.second != null,
                    forwardMatrixStatus = fmStatus,
                    illuminant1 = chars.get(CameraCharacteristics.SENSOR_REFERENCE_ILLUMINANT1)?.toInt(),
                    illuminant2 = chars.get(CameraCharacteristics.SENSOR_REFERENCE_ILLUMINANT2)?.toInt(),
                    hasNoiseProfile = chars.get(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES)
                        ?.isNotEmpty() == true,
                    bestRawFormat = bestRawFormat,
                    maxRawSize = maxRawSize,
                    maxJpegSize = maxJpegSize,
                    maxJpegRSize = maxJpegRSize,
                    maxYuvSize = maxYuvSize,
                    supportsP010 = supportsP010,
                    fpsRanges = fpsRanges,
                    highSpeedFpsRanges = highSpeedRanges,
                    supportsOis = oisModes.contains(CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON),
                    supportsPreviewStabilization = previewStab,
                    supportsDisplayP3 = supportsP3,
                    supportsHotPixelHq = chars.get(CameraCharacteristics.HOT_PIXEL_AVAILABLE_HOT_PIXEL_MODES)
                        ?.contains(CameraMetadata.HOT_PIXEL_MODE_HIGH_QUALITY) == true,
                    supportsAberrationHq = chars.get(CameraCharacteristics.COLOR_CORRECTION_AVAILABLE_ABERRATION_MODES)
                        ?.contains(CameraMetadata.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY) == true,
                    supportsLensShadingMap = chars.get(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_LENS_SHADING_MAP_MODES)
                        ?.contains(CameraMetadata.STATISTICS_LENS_SHADING_MAP_MODE_ON) == true,
                )
            )
        }

        val logicalIds = runCatching { cameraManager.cameraIdList.toList() }.getOrDefault(emptyList())
        for (id in logicalIds) {
            inspectCamera(id, isPhysical = false)
            val chars = runCatching { cameraManager.getCameraCharacteristics(id) }.getOrNull() ?: continue
            for (physicalId in chars.physicalCameraIds) {
                inspectCamera(physicalId, isPhysical = true)
            }
        }
        return results
    }

    private fun allSizesForFormat(map: StreamConfigurationMap, format: Int): List<Size> {
        val standard = runCatching { map.getOutputSizes(format)?.toList().orEmpty() }.getOrDefault(emptyList())
        val highRes = runCatching { map.getHighResolutionOutputSizes(format)?.toList().orEmpty() }.getOrDefault(emptyList())
        return (standard + highRes).distinctBy { "${it.width}x${it.height}" }
    }

    private fun probeDisplayAndEncoder(context: Context): DisplayAndEncoderCapability {
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
        val isWideColor = display?.isWideColorGamut == true ||
            context.resources.configuration.isScreenWideColorGamut
        val isHdr = display?.isHdr == true ||
            (display?.hdrCapabilities?.supportedHdrTypes?.isNotEmpty() == true)

        var maxHevcW = 3840
        var maxHevcH = 2160
        var maxHevcFps = 60
        var maxHevcBitrate = 100_000_000
        var hevc10Bit = false
        var maxAvcW = 3840
        var maxAvcH = 2160
        var maxAvcBitrate = 60_000_000
        var supportsApv422 = false
        var maxApvW = 0
        var maxApvH = 0
        var maxApvBitrate = 0

        val codecs = runCatching { MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos }.getOrNull()
        codecs?.filter { it.isEncoder && !it.isSoftwareOnly }?.forEach { info ->
            for (type in info.supportedTypes) {
                val caps = runCatching { info.getCapabilitiesForType(type) }.getOrNull() ?: continue
                val vc = caps.videoCapabilities ?: continue
                if (type.equals(MediaFormat.MIMETYPE_VIDEO_HEVC, ignoreCase = true)) {
                    maxHevcW = maxOf(maxHevcW, vc.supportedWidths.upper)
                    maxHevcH = maxOf(maxHevcH, vc.supportedHeights.upper)
                    maxHevcFps = maxOf(maxHevcFps, vc.supportedFrameRates.upper)
                    maxHevcBitrate = maxOf(maxHevcBitrate, vc.bitrateRange.upper)
                    if (caps.profileLevels.any {
                            it.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10 ||
                                it.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10 ||
                                it.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus
                        }
                    ) {
                        hevc10Bit = true
                    }
                } else if (type.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true)) {
                    maxAvcW = maxOf(maxAvcW, vc.supportedWidths.upper)
                    maxAvcH = maxOf(maxAvcH, vc.supportedHeights.upper)
                    maxAvcBitrate = maxOf(maxAvcBitrate, vc.bitrateRange.upper)
                } else if (type.equals("video/apv", ignoreCase = true)) {
                    supportsApv422 = true
                    maxApvW = maxOf(maxApvW, vc.supportedWidths.upper)
                    maxApvH = maxOf(maxApvH, vc.supportedHeights.upper)
                    maxApvBitrate = maxOf(maxApvBitrate, vc.bitrateRange.upper)
                }
            }
        }

        return DisplayAndEncoderCapability(
            isWideColorGamut = isWideColor,
            isHdrDisplay = isHdr,
            maxHevcWidth = maxHevcW,
            maxHevcHeight = maxHevcH,
            maxHevcFps = maxHevcFps,
            maxHevcBitrateBps = maxHevcBitrate,
            supportsHevc10Bit = hevc10Bit,
            maxAvcWidth = maxAvcW,
            maxAvcHeight = maxAvcH,
            maxAvcBitrateBps = maxAvcBitrate,
            supportsApv422 = supportsApv422,
            maxApvWidth = maxApvW,
            maxApvHeight = maxApvH,
            maxApvBitrateBps = maxApvBitrate,
        )
    }

    private fun probeGpuWithOffscreenEgl(): GpuCapability? {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) return null
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) return null
        val configAttribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0) || configs[0] == null) {
            EGL14.eglTerminate(display)
            return null
        }
        val ctx = EGL14.eglCreateContext(
            display,
            configs[0],
            EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE),
            0,
        )
        if (ctx == EGL14.EGL_NO_CONTEXT) {
            EGL14.eglTerminate(display)
            return null
        }
        val surface = EGL14.eglCreatePbufferSurface(
            display,
            configs[0],
            intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE),
            0,
        )
        if (surface == EGL14.EGL_NO_SURFACE || !EGL14.eglMakeCurrent(display, surface, surface, ctx)) {
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
            com.hinnka.mycamera.lut.GlUniformCache.invalidateContext(ctx.nativeHandle)
            EGL14.eglDestroyContext(display, ctx)
            EGL14.eglTerminate(display)
            return null
        }
        return try {
            val glVersion = GLES30.glGetString(GLES30.GL_VERSION).orEmpty()
            val exts = GLES30.glGetString(GLES30.GL_EXTENSIONS).orEmpty()
            val max3d = IntArray(1)
            GLES30.glGetIntegerv(GLES30.GL_MAX_3D_TEXTURE_SIZE, max3d, 0)
            val has16fExt = exts.contains("GL_EXT_color_buffer_half_float") || exts.contains("GL_EXT_color_buffer_float")
            val has32fExt = exts.contains("GL_EXT_color_buffer_float")
            val rgba16fComplete = has16fExt && checkFboCompleteness(GLES30.GL_RGBA16F, GLES30.GL_HALF_FLOAT)
            val rgba32fComplete = has32fExt && checkFboCompleteness(GLES30.GL_RGBA32F, GLES30.GL_FLOAT)
            val max3dSize = max3d[0].coerceAtLeast(16)
            recordGpuCapabilities(
                glVersion = glVersion,
                supportsHalfFloatFbo = rgba16fComplete,
                supportsFloat32Fbo = rgba32fComplete,
                max3dTextureSize = max3dSize,
            )
            cachedGpu
        } finally {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, surface)
            com.hinnka.mycamera.lut.GlUniformCache.invalidateContext(ctx.nativeHandle)
            EGL14.eglDestroyContext(display, ctx)
            EGL14.eglTerminate(display)
        }
    }

    private fun checkFboCompleteness(internalFormat: Int, type: Int): Boolean {
        val tex = IntArray(1)
        val fbo = IntArray(1)
        GLES30.glGenTextures(1, tex, 0)
        GLES30.glGenFramebuffers(1, fbo, 0)
        return try {
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[0])
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, internalFormat, 4, 4, 0, GLES30.GL_RGBA, type, null as ByteBuffer?)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo[0])
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, tex[0], 0)
            GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
        } catch (_: Throwable) {
            false
        } finally {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
            GLES30.glDeleteFramebuffers(1, fbo, 0)
            GLES30.glDeleteTextures(1, tex, 0)
        }
    }
}
