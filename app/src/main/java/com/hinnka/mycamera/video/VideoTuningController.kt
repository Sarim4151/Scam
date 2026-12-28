package com.hinnka.mycamera.video

import android.content.Context
import android.hardware.camera2.CaptureRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Full persistent Video Processing & Image Control settings:
 * sharpening, luma/chroma noise reduction, contrast, saturation, highlights,
 * shadows, warmth/tint, and Camera2 hardware EDGE_MODE / NOISE_REDUCTION_MODE.
 */
object VideoTuningController {
    private const val PREFS_NAME = "scam_video_tuning_prefs"

    enum class HardwareMode(val label: String) {
        OFF("Off"),
        MINIMAL("Minimal"),
        FAST("Fast"),
        HIGH_QUALITY("HQ"),
    }

    enum class VideoTuningPreset(
        val label: String,
        val config: VideoTuningConfig,
    ) {
        NATURAL("Natural", VideoTuningConfig()),
        CRISP_CINEMA("Crisp Cinema", VideoTuningConfig(sharpening = 0.22f, lumaNoiseReduction = 0.25f, chromaDenoise = 0.50f, contrast = 10f, saturation = -4f, highlights = -12f, shadows = 6f, edgeMode = HardwareMode.OFF, nrMode = HardwareMode.MINIMAL)),
        CLEAN_NIGHT("Clean Night", VideoTuningConfig(sharpening = 0.18f, lumaNoiseReduction = 0.72f, chromaDenoise = 0.85f, contrast = 4f, saturation = -2f, highlights = -18f, shadows = 12f, edgeMode = HardwareMode.OFF, nrMode = HardwareMode.HIGH_QUALITY)),
        SOFT_PORTRAIT("Soft Portrait", VideoTuningConfig(sharpening = 0.10f, lumaNoiseReduction = 0.45f, chromaDenoise = 0.60f, contrast = -6f, saturation = 2f, warmth = 6f, edgeMode = HardwareMode.MINIMAL, nrMode = HardwareMode.FAST)),
    }

    data class VideoTuningConfig(
        val sharpening: Float = 0.35f,          // 0..1
        val lumaNoiseReduction: Float = 0.40f,  // 0..1
        val chromaDenoise: Float = 0.55f,       // 0..1
        val contrast: Float = 0f,               // -50..50
        val saturation: Float = 0f,             // -50..50
        val highlights: Float = 0f,             // -50..50
        val shadows: Float = 0f,                // -50..50
        val warmth: Float = 0f,                 // -50..50
        val tint: Float = 0f,                   // -50..50
        val edgeMode: HardwareMode = HardwareMode.FAST,
        val nrMode: HardwareMode = HardwareMode.FAST,
        val selectedEngineLookName: String? = null,
    )

    private val _config = MutableStateFlow(VideoTuningConfig())
    val config: StateFlow<VideoTuningConfig> = _config.asStateFlow()

    private val _sheetOpen = MutableStateFlow(false)
    val sheetOpen: StateFlow<Boolean> = _sheetOpen.asStateFlow()

    @Volatile
    private var loaded = false

    fun setSheetOpen(open: Boolean) {
        _sheetOpen.value = open
    }

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val edge = HardwareMode.entries.firstOrNull { it.name == p.getString("edge_mode", HardwareMode.FAST.name) } ?: HardwareMode.FAST
            val nr = HardwareMode.entries.firstOrNull { it.name == p.getString("nr_mode", HardwareMode.FAST.name) } ?: HardwareMode.FAST
            _config.value = VideoTuningConfig(
                sharpening = p.getFloat("sharpening", 0.35f).coerceIn(0f, 1f),
                lumaNoiseReduction = p.getFloat("luma_nr", 0.40f).coerceIn(0f, 1f),
                chromaDenoise = p.getFloat("chroma_nr", 0.55f).coerceIn(0f, 1f),
                contrast = p.getFloat("contrast", 0f).coerceIn(-50f, 50f),
                saturation = p.getFloat("saturation", 0f).coerceIn(-50f, 50f),
                highlights = p.getFloat("highlights", 0f).coerceIn(-50f, 50f),
                shadows = p.getFloat("shadows", 0f).coerceIn(-50f, 50f),
                warmth = p.getFloat("warmth", 0f).coerceIn(-50f, 50f),
                tint = p.getFloat("tint", 0f).coerceIn(-50f, 50f),
                edgeMode = edge,
                nrMode = nr,
                selectedEngineLookName = p.getString("engine_look", null),
            )
            loaded = true
        }
    }

    fun update(context: Context, transform: (VideoTuningConfig) -> VideoTuningConfig) {
        ensureLoaded(context)
        var saved = _config.value
        _config.update { cur ->
            val next = transform(cur)
            saved = next.copy(
                sharpening = next.sharpening.coerceIn(0f, 1f),
                lumaNoiseReduction = next.lumaNoiseReduction.coerceIn(0f, 1f),
                chromaDenoise = next.chromaDenoise.coerceIn(0f, 1f),
                contrast = next.contrast.coerceIn(-50f, 50f),
                saturation = next.saturation.coerceIn(-50f, 50f),
                highlights = next.highlights.coerceIn(-50f, 50f),
                shadows = next.shadows.coerceIn(-50f, 50f),
                warmth = next.warmth.coerceIn(-50f, 50f),
                tint = next.tint.coerceIn(-50f, 50f),
            )
            saved
        }
        persist(context, saved)
    }

    fun reset(context: Context) {
        val def = VideoTuningConfig()
        _config.value = def
        persist(context, def)
    }

    private fun persist(context: Context, c: VideoTuningConfig) {
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putFloat("sharpening", c.sharpening)
                .putFloat("luma_nr", c.lumaNoiseReduction)
                .putFloat("chroma_nr", c.chromaDenoise)
                .putFloat("contrast", c.contrast)
                .putFloat("saturation", c.saturation)
                .putFloat("highlights", c.highlights)
                .putFloat("shadows", c.shadows)
                .putFloat("warmth", c.warmth)
                .putFloat("tint", c.tint)
                .putString("edge_mode", c.edgeMode.name)
                .putString("nr_mode", c.nrMode.name)
                .putString("engine_look", c.selectedEngineLookName)
                .apply()
        }
    }

    /** Applies hardware Camera2 EDGE_MODE and NOISE_REDUCTION_MODE onto a video CaptureRequest. */
    fun applyToCaptureRequest(builder: CaptureRequest.Builder) {
        val c = _config.value
        val edgeValue = when (c.edgeMode) {
            HardwareMode.OFF -> CaptureRequest.EDGE_MODE_OFF
            HardwareMode.MINIMAL -> CaptureRequest.EDGE_MODE_ZERO_SHUTTER_LAG
            HardwareMode.FAST -> CaptureRequest.EDGE_MODE_FAST
            HardwareMode.HIGH_QUALITY -> CaptureRequest.EDGE_MODE_HIGH_QUALITY
        }
        val nrValue = when (c.nrMode) {
            HardwareMode.OFF -> CaptureRequest.NOISE_REDUCTION_MODE_OFF
            HardwareMode.MINIMAL -> CaptureRequest.NOISE_REDUCTION_MODE_MINIMAL
            HardwareMode.FAST -> CaptureRequest.NOISE_REDUCTION_MODE_FAST
            HardwareMode.HIGH_QUALITY -> CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY
        }
        runCatching { builder.set(CaptureRequest.EDGE_MODE, edgeValue) }
        runCatching { builder.set(CaptureRequest.NOISE_REDUCTION_MODE, nrValue) }
    }
}
