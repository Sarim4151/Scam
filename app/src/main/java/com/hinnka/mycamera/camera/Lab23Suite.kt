package com.hinnka.mycamera.camera

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.hinnka.mycamera.utils.PLog
import com.hinnka.mycamera.utils.PublicExportHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

enum class VoiceWindFilterMode(val label: String) {
    OFF("Off"),
    WIND_HPF("Wind Cut 120Hz"),
    VOICE_BOOST("Voice Isolate"),
    OUTDOOR_CLEAN("Outdoor Clean"),
    ;
    fun next(): VoiceWindFilterMode = entries[(ordinal + 1) % entries.size]
}

data class ColorCheckerCalibration(
    val gainR: Float = 1f,
    val gainG: Float = 1f,
    val gainB: Float = 1f,
    val calibratedAtMs: Long = 0L,
)

data class Lab23State(
    val dateStampEnabled: Boolean = false,
    val lightLeakStyle: com.hinnka.mycamera.utils.LightLeakStyle = com.hinnka.mycamera.utils.LightLeakStyle.OFF,
    val anaglyphMode: com.hinnka.mycamera.utils.AnaglyphMode = com.hinnka.mycamera.utils.AnaglyphMode.OPTIMIZED,
    val documentScanStyle: com.hinnka.mycamera.utils.DocumentScanStyle = com.hinnka.mycamera.utils.DocumentScanStyle.COLOR_DOC,
    val colorPickerLoupeEnabled: Boolean = false,
    val pickedHex: String = "#808080",
    val pickedKelvin: Int = 5500,
    val clapTriggerEnabled: Boolean = false,
    val clapThresholdDb: Float = -12f,
    val motionTriggerEnabled: Boolean = false,
    val palmTimerEnabled: Boolean = false,
    val orbitFramesCaptured: Int = 0,
    val orbitTargetFrames: Int = 20,
    val orbitActive: Boolean = false,
    val temporalVideoDenoiseEnabled: Boolean = false,
    val temporalDenoiseStrength: Float = 0.55f,
    val bilateralLtmStrength: Float = 0.45f,
    val voiceWindFilter: VoiceWindFilterMode = VoiceWindFilterMode.OFF,
    val colorChecker: ColorCheckerCalibration = ColorCheckerCalibration(),
)

/**
 * Unified reactive state store & exports for the extended 23-feature Lab suite
 * (Clap/Sound trigger, ColorChecker matrix store, 3D Gaussian Splat / Nerfstudio
 * `transforms.json` orbit exporter, Temporal Video Denoise, Voice/Wind DSP presets).
 */
object Lab23Store {
    private val _state = MutableStateFlow(Lab23State())
    val state: StateFlow<Lab23State> = _state.asStateFlow()

    val recentPhotoIds = ArrayDeque<String>(24)

    fun recordPhotoId(id: String) {
        synchronized(recentPhotoIds) {
            if (recentPhotoIds.size >= 24) recentPhotoIds.removeFirst()
            recentPhotoIds.addLast(id)
        }
    }

    fun getLastNPhotoIds(n: Int): List<String> = synchronized(recentPhotoIds) {
        recentPhotoIds.takeLast(n)
    }

    fun update(transform: (Lab23State) -> Lab23State) {
        _state.value = transform(_state.value)
    }

    /** Exports a Nerfstudio / 3D Gaussian Splatting compatible `transforms.json` ring orbit file. */
    fun exportGaussianSplatTransforms(context: Context, focalPx: Double = 1400.0): String? {
        val count = _state.value.orbitFramesCaptured.coerceAtLeast(1)
        val json = buildString {
            appendLine("{")
            appendLine("""  "camera_model": "OPENCV",""")
            appendLine("""  "fl_x": $focalPx, "fl_y": $focalPx,""")
            appendLine("""  "w": 1920, "h": 1080,""")
            appendLine("""  "cx": 960.0, "cy": 540.0,""")
            appendLine("""  "frames": [""")
            for (i in 0 until count) {
                val theta = (2.0 * Math.PI * i) / count
                val r = 2.0
                val tx = r * cos(theta)
                val ty = r * sin(theta)
                val tz = 0.35
                val comma = if (i < count - 1) "," else ""
                appendLine("""    { "file_path": "images/frame_${"%03d".format(Locale.US, i + 1)}.jpg", "transform_matrix": [[1,0,0,${"%.4f".format(Locale.US, tx)}],[0,1,0,${"%.4f".format(Locale.US, ty)}],[0,0,1,${"%.4f".format(Locale.US, tz)}],[0,0,0,1]] }$comma""")
            }
            appendLine("  ]")
            appendLine("}")
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return PublicExportHelper.saveTextToDownloads(
            context = context,
            subDir = PublicExportHelper.LOGS_SUBDIR,
            fileName = "scam_3d_transforms_$stamp.json",
            content = json,
            mimeType = "application/json",
        )
    }
}

/**
 * Zero-allocation hands-free Clap / Sound-Spike shutter trigger backed by Android `AudioRecord`.
 */
class ClapShutterTrigger(
    private val onClapDetected: () -> Unit,
) {
    private val lifecycleLock = Any()
    private val running = AtomicBoolean(false)
    private var worker: Thread? = null
    @Volatile
    private var lastTriggerMs = 0L

    @SuppressLint("MissingPermission")
    fun start(context: Context): Boolean = synchronized(lifecycleLock) {
        if (!running.compareAndSet(false, true)) return@synchronized true
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) {
            running.set(false)
            return@synchronized false
        }
        val rec = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2,
            )
        }.getOrNull() ?: run {
            running.set(false)
            PLog.w("ClapTrigger", "AudioRecord unavailable (mic permission?)")
            return@synchronized false
        }
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            running.set(false)
            return@synchronized false
        }
        worker = Thread {
            val buf = ShortArray(1024)
            try {
                rec.startRecording()
                while (running.get()) {
                    val read = rec.read(buf, 0, buf.size)
                    if (read > 0) {
                        var sumSq = 0.0
                        for (i in 0 until read) {
                            val s = buf[i] / 32768.0
                            sumSq += s * s
                        }
                        val rms = sqrt(sumSq / read).coerceAtLeast(1e-6)
                        val db = (20.0 * log10(rms)).toFloat()
                        val thresh = Lab23Store.state.value.clapThresholdDb
                        val now = System.currentTimeMillis()
                        if (db >= thresh && now - lastTriggerMs > 1200L) {
                            lastTriggerMs = now
                            onClapDetected()
                        }
                    }
                }
            } catch (e: Exception) {
                PLog.w("ClapTrigger", "Stopped: ${e.message}")
            } finally {
                runCatching { rec.stop() }
                runCatching { rec.release() }
            }
        }.apply { name = "ScamClapTrigger"; isDaemon = true; start() }
        return@synchronized true
    }

    fun stop() = synchronized(lifecycleLock) {
        running.set(false)
        val t = worker
        if (t != null && t !== Thread.currentThread()) {
            runCatching { t.join(350L) }
        }
        worker = null
    }
}

/**
 * Pure-Kotlin helper that computes white-balance calibration gains from a neutral/chart RGB sample.
 */
fun computeColorCheckerGains(avgR: Float, avgG: Float, avgB: Float): ColorCheckerCalibration {
    val g = avgG.coerceAtLeast(0.05f)
    return ColorCheckerCalibration(
        gainR = (g / avgR.coerceAtLeast(0.05f)).coerceIn(0.65f, 1.55f),
        gainG = 1f,
        gainB = (g / avgB.coerceAtLeast(0.05f)).coerceIn(0.65f, 1.55f),
        calibratedAtMs = System.currentTimeMillis(),
    )
}
