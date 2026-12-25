package com.hinnka.mycamera.video

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

enum class ShutterAnglePreset(val label: String, val degrees: Float) {
    OFF("Auto", 0f),
    DEG_45("45° Crisp", 45f),
    DEG_90("90° Action", 90f),
    DEG_180("180° Film", 180f),
    DEG_270("270° Smooth", 270f),
    DEG_360("360° Blur", 360f),
    ;
    fun next(): ShutterAnglePreset = entries[(ordinal + 1) % entries.size]
}

enum class CinemaFrameGuide(val label: String, val aspect: Float) {
    OFF("Off", 0f),
    SCOPE_239("2.39:1 Scope", 2.39f),
    THEATRICAL_185("1.85:1 Cinema", 1.85f),
    VERTICAL_916("9:16 Reels Safe", 9f / 16f),
    CLASSIC_43("4:3 Classic", 4f / 3f),
    ACTION_SAFE("Action/Title Safe", -1f),
    ;
    fun next(): CinemaFrameGuide = entries[(ordinal + 1) % entries.size]
}

enum class AnamorphicDesqueeze(val label: String, val factor: Float) {
    OFF("1.0x Off", 1.0f),
    X1_33("1.33x Anamorphic", 1.33f),
    X1_55("1.55x Anamorphic", 1.55f),
    X2_0("2.0x Scope", 2.0f),
    ;
    fun next(): AnamorphicDesqueeze = entries[(ordinal + 1) % entries.size]
}

enum class AudioMixProfile(val label: String) {
    STANDARD("Standard"),
    IN_FRAME("In-Frame Voice"),
    STUDIO("Studio Vocal"),
    CINEMATIC("Cinematic Surround"),
    ;
    fun next(): AudioMixProfile = entries[(ordinal + 1) % entries.size]
}

enum class SpeedRampPreset(val label: String, val multiplier: Float) {
    X0_5("0.5x Slow", 0.5f),
    X1_0("1.0x Normal", 1.0f),
    X2_0("2.0x Fast", 2.0f),
    X4_0("4.0x Hyper", 4.0f),
    ;
    fun next(): SpeedRampPreset = entries[(ordinal + 1) % entries.size]
}

data class CinemaProState(
    val shutterAngle: ShutterAnglePreset = ShutterAnglePreset.OFF,
    val focusPointA: Float = 0.0f,
    val focusPointB: Float = 1.5f,
    val rackDurationMs: Long = 2500L,
    val isPullingFocus: Boolean = false,
    val zoomPointA: Float = 1.0f,
    val zoomPointB: Float = 2.5f,
    val zoomDurationMs: Long = 4000L,
    val isPullingZoom: Boolean = false,
    val frameGuide: CinemaFrameGuide = CinemaFrameGuide.OFF,
    val desqueeze: AnamorphicDesqueeze = AnamorphicDesqueeze.OFF,
    val slateScene: Int = 1,
    val slateTake: Int = 1,
    val slateFlashActive: Boolean = false,
    val timecodeEnabled: Boolean = false,
    val telemetryBarEnabled: Boolean = false,
    val horizonGuideEnabled: Boolean = false,
    val actionModeEnabled: Boolean = false,
    val vertigoActive: Boolean = false,
    val audioMixProfile: AudioMixProfile = AudioMixProfile.STANDARD,
    val audioEraserEnabled: Boolean = false,
    val speedRamp: SpeedRampPreset = SpeedRampPreset.X1_0,
    val rollDegrees: Float = 0f,
    val stabilityScore: Int = 100,
    val thermalCelsius: Float = 32f,
    val freeStorageGb: Float = 0f,
    val remainingMinutes: Int = 0,
    val elapsedMs: Long = 0L,
    val lastTakeNote: String = "No takes logged yet",
) {
    val thermalLabel: String
        get() = when {
            thermalCelsius >= 43f -> "HOT"
            thermalCelsius >= 38f -> "WARM"
            else -> "COOL"
        }

    fun hasOverlay(): Boolean =
        frameGuide != CinemaFrameGuide.OFF ||
            horizonGuideEnabled ||
            timecodeEnabled ||
            telemetryBarEnabled ||
            slateFlashActive ||
            actionModeEnabled ||
            vertigoActive ||
            desqueeze != AnamorphicDesqueeze.OFF
}

/**
 * Modular Cinema Pro Video Kit backing all 16 pro filmmaking features:
 * Shutter Angle lock, Rack-Focus A->B, Smooth Zoom A->B, Frame Guides, Anamorphic Desqueeze,
 * Digital Film Slate, Timecode/Storage/Thermal Guard, Take CSV Logger, Audio Mix Profiles,
 * Audio Eraser indicator, Vertigo Dolly-Zoom, Speed-Ramp markers, Action Mode stability meter,
 * Horizon-Lock level guide, Recording Telemetry bar, and Video Still Frame Grab.
 */
object CinemaProKit {
    private val _state = MutableStateFlow(CinemaProState())
    val state: StateFlow<CinemaProState> = _state.asStateFlow()

    fun update(transform: (CinemaProState) -> CinemaProState) {
        _state.value = transform(_state.value)
    }

    /** Computes shutter exposure time in nanoseconds for [angle] at [fps] (180° rule). */
    fun shutterExposureNs(angle: ShutterAnglePreset, fps: Int): Long {
        if (angle == ShutterAnglePreset.OFF || angle.degrees <= 0f) return 0L
        val safeFps = fps.coerceIn(15, 240).toDouble()
        val seconds = (angle.degrees / 360.0) / safeFps
        return (seconds * 1_000_000_000.0).toLong().coerceIn(50_000L, 100_000_000L)
    }

    /** Formats elapsed recording/session time as cinema HH:MM:SS:FF timecode. */
    fun formatTimecode(elapsedMs: Long, fps: Int = 30): String {
        val safeFps = fps.coerceIn(1, 120)
        val totalSec = max(0L, elapsedMs / 1000L)
        val hh = (totalSec / 3600L) % 24L
        val mm = (totalSec / 60L) % 60L
        val ss = totalSec % 60L
        val ff = ((elapsedMs % 1000L) * safeFps / 1000L) % safeFps
        return String.format(Locale.US, "%02d:%02d:%02d:%02d", hh, mm, ss, ff)
    }

    /** Plays a short, safe 1kHz sync beep for the digital clapperboard slate. */
    fun playClapperBeep() {
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 70)
            try {
                tg.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    runCatching { tg.release() }
                }, 220L)
            } catch (t: Throwable) {
                runCatching { tg.release() }
            }
        }
    }

    /** Reads battery temperature + free internal storage and updates remaining recording estimate. */
    fun refreshDeviceTelemetry(context: Context, approxMbps: Int = 50) {
        val tempC = runCatching {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 320) ?: 320) / 10f
        }.getOrDefault(32f)
        val freeBytes = runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            stat.availableBytes
        }.getOrDefault(0L)
        val freeGb = freeBytes / (1024f * 1024f * 1024f)
        val bytesPerMin = max(1f, (approxMbps * 1_000_000f / 8f) * 60f)
        val remMin = (freeBytes / bytesPerMin).toInt().coerceAtLeast(0)
        update {
            it.copy(
                thermalCelsius = tempC,
                freeStorageGb = freeGb,
                remainingMinutes = remMin,
            )
        }
    }

    /** Logs a take rating (GOOD / NG) to DCIM/Scam/scam_shot_log.csv and app files fallback. */
    fun logTakeCsv(context: Context, rating: String): String {
        val cur = _state.value
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val line = "$stamp,S${String.format(Locale.US, "%02d", cur.slateScene)},T${String.format(Locale.US, "%02d", cur.slateTake)},$rating,${cur.shutterAngle.label},${cur.speedRamp.label},${cur.audioMixProfile.label}\n"
        runCatching {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
            val file = File(dir, "scam_shot_log.csv")
            if (!file.exists()) {
                file.writeText("timestamp,scene,take,rating,shutter_angle,speed_ramp,audio_mix\n")
            }
            file.appendText(line)
        }
        val summary = "S${String.format(Locale.US, "%02d", cur.slateScene)} T${String.format(Locale.US, "%02d", cur.slateTake)} • $rating"
        update {
            it.copy(
                slateTake = it.slateTake + 1,
                lastTakeNote = summary,
            )
        }
        return summary
    }

    /** Saves a video still grab cleanly to DCIM/Scam/ without interrupting recording. */
    fun saveStillFrame(context: Context, bmp: Bitmap): String? {
        if (bmp.isRecycled) return null
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "scam_video_grab_$stamp.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Scam")
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        val ok = runCatching {
            resolver.openOutputStream(uri)?.use { os ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 95, os)
            } ?: false
        }.getOrDefault(false)
        if (!ok) {
            runCatching { resolver.delete(uri, null, null) }
            return null
        }
        return uri.toString()
    }

    /** Computes stability score (0..100) from frame-to-frame roll delta. */
    fun computeStabilityScore(prevRoll: Float, nextRoll: Float): Int {
        val delta = abs(nextRoll - prevRoll)
        return (100f - delta * 8f).toInt().coerceIn(0, 100)
    }
}
