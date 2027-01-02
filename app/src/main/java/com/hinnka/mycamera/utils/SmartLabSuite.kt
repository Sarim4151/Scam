package com.hinnka.mycamera.utils

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.os.BatteryManager
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class CompositionGuideStyle(val label: String, val tip: String = "") {
    OFF("Off", ""),
    GOLDEN_RATIO("Golden Ratio", "Place subject on a gold intersection"),
    SYMMETRY("Symmetry Axis", "Center horizon & verticals evenly"),
    DIAGONALS("Leading Diagonals", "Align roads/edges along diagonals"),
    PORTRAIT_HEADSHOT("Portrait: Headshot", "Eye-level · 0° · 50–85mm · 0.8–1.2m"),
    PORTRAIT_HALF_BODY("Portrait: Half Body", "Chest-level · 0° · 50mm · 1.5m"),
    PORTRAIT_FULL_BODY("Portrait: Full Body", "Waist-level · +5° tilt · 35–50mm · 2.5–3m"),
    PORTRAIT_HERO_LOW("Portrait: Hero Low-Angle", "Knee-level · +15° tilt · 24–35mm · 2m"),
    PORTRAIT_WINDOW("Portrait: Window Side", "Eye-level · 45° side light · 50mm · 1.5m"),
    TRAVEL_LANDMARK("Travel: Landmark", "Chest-level · 24mm · person on left 1/3"),
    TRAVEL_STREET_LEAD("Travel: Street Lead", "Hip-level · 28–35mm · vanishing center"),
    TRAVEL_ARCHITECTURE("Travel: Architecture", "Keep verticals parallel · 24mm · level"),
    TRAVEL_CAFE_POV("Travel: Cafe POV", "Seated eye-level · 35mm · cup in fore-1/3"),
    FOOD_OVERHEAD("Food: Flat-Lay 90°", "Directly above · 90° down · 24–35mm · 0.5m"),
    FOOD_HERO_45("Food: Hero 45°", "Table edge · 45° down · 50mm · 0.4–0.6m"),
    FOOD_LOW_STACK("Food: Low Stack", "Plate-level · 10° down · 50–85mm · 0.5m"),
    CINEMA_239("Cinema: 2.39:1 Frame", "Level · keep eyes on upper third line"),
    RULE_OF_THIRDS_PRO("Rule of Thirds Pro", "Match eyes/horizon to 1/3 intersections"),
    ;
    fun next(): CompositionGuideStyle = entries[(ordinal + 1) % entries.size]
}

/** Original minimalist vector pose wireframe templates for Portrait Mode framing. */
enum class PortraitPoseStyle(val label: String, val tip: String) {
    OFF("Off", ""),
    STANDING_RELAXED("Standing Relaxed", "Weight on back leg, shoulders angled 30°"),
    SHOULDER_TURN("Shoulder Turn", "Turn torso 45°, look over front shoulder"),
    SIDE_PROFILE("Side Profile", "90° side stance, chin slightly forward & up"),
    WALKING_CANDID("Walking Candid", "Step naturally toward 1/3 line, loose arms"),
    HERO_LOW("Hero Low-Angle", "Wide stance, chin slightly down, camera low"),
    SEATED_CLASSIC("Seated Classic", "Lean slightly forward, elbows on knees"),
    LOOKING_BACK("Looking Back", "Back 3/4 to lens, head turned smoothly back"),
    HANDS_POCKETS("Hands in Pockets", "Thumbs visible, relax shoulders & neck"),
    ;
    fun next(): PortraitPoseStyle = entries[(ordinal + 1) % entries.size]
}

enum class NdFilterStop(val label: String, val factor: Int, val stops: Int) {
    ND8("ND8 (3 stops)", 8, 3),
    ND16("ND16 (4 stops)", 16, 4),
    ND64("ND64 (6 stops)", 64, 6),
    ND1000("ND1000 (10 stops)", 1000, 10),
    ;
    fun next(): NdFilterStop = entries[(ordinal + 1) % entries.size]
}

data class SmartLabState(
    val compositionGuide: CompositionGuideStyle = CompositionGuideStyle.OFF,
    val portraitPoseGuide: PortraitPoseStyle = PortraitPoseStyle.OFF,
    val ndStop: NdFilterStop = NdFilterStop.ND64,
    val dirtyLensWarning: Boolean = false,
    val lensClarityMessage: String = "Tap to scan lens clarity",
    val clipHighlightPct: Float = 0f,
    val clipShadowPct: Float = 0f,
    val suggestedEvDelta: Int = 0,
    val lastQualityScore: Int = -1,
    val lastQualityLabel: String = "Not checked yet",
    val integrityHashEnabled: Boolean = false,
    val lastIntegrityHash: String = "Off",
    val adaptiveThermalGuard: Boolean = true,
    val powerModeLabel: String = "NORMAL",
    val batteryPct: Int = 100,
    val thermalCelsius: Float = 32f,
) {
    fun hasOverlay(): Boolean =
        compositionGuide != CompositionGuideStyle.OFF ||
            portraitPoseGuide != PortraitPoseStyle.OFF ||
            dirtyLensWarning
}

object SmartLabStore {
    private val _state = MutableStateFlow(SmartLabState())
    val state: StateFlow<SmartLabState> = _state.asStateFlow()

    fun update(transform: (SmartLabState) -> SmartLabState) {
        _state.value = transform(_state.value)
    }
}

/**
 * Universal, zero-download, cross-device Smart Photography Lab implementing:
 * 1. Dirty Lens / Smudge / Haze Detection
 * 2. Highlight & Shadow Clipping Predictor + Auto EV Fix
 * 3. Golden Ratio / Symmetry / Leading Diagonal Guides
 * 4. ND-Filter Exposure Calculator
 * 5. Post-Shot Sharpness & Blur Quality Score
 * 6. Star-Trail / Light-Pollution Sky-Glow Cut
 * 7. SHA-256 Capture Integrity Verification Stamp
 * 8. Battery & Thermal-Aware Adaptive AI Guard
 */
object SmartLabSuite {

    private fun luma(c: Int): Float =
        0.2126f * (((c shr 16) and 0xFF) / 255f) +
            0.7152f * (((c shr 8) and 0xFF) / 255f) +
            0.0722f * ((c and 0xFF) / 255f)

    private fun pack(r: Float, g: Float, b: Float): Int {
        val ri = (r.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        val gi = (g.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        val bi = (b.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
    }

    /** #1 Dirty Lens / Smudge / Haze Detector (checks global contrast veil & edge softness). */
    fun analyzeLensClarity(bmp: Bitmap): Pair<Boolean, String> {
        if (bmp.isRecycled || bmp.width < 16 || bmp.height < 16) return false to "Preview unavailable"
        val w = bmp.width
        val h = bmp.height
        val step = max(2, min(w, h) / 64)
        var minY = 1f
        var maxY = 0f
        var edgeSum = 0.0
        var count = 0
        var y = step
        while (y < h - step) {
            var x = step
            while (x < w - step) {
                val c = luma(bmp.getPixel(x, y))
                if (c < minY) minY = c
                if (c > maxY) maxY = c
                val g = abs(luma(bmp.getPixel(x + step, y)) - c) +
                    abs(luma(bmp.getPixel(x, y + step)) - c)
                edgeSum += g
                count++
                x += step
            }
            y += step
        }
        if (count == 0) return false to "No samples"
        val contrast = maxY - minY
        val avgEdge = (edgeSum / count).toFloat()
        val hazy = (minY > 0.16f && contrast < 0.55f) || avgEdge < 0.025f
        val msg = if (hazy) {
            "Wipe lens? Low contrast/haze detected"
        } else {
            "Lens looks clean (edge ${(avgEdge * 100).toInt()}%)"
        }
        SmartLabStore.update { it.copy(dirtyLensWarning = hazy, lensClarityMessage = msg) }
        return hazy to msg
    }

    /** #2 Highlight & Shadow Clipping Predictor with recommended EV compensation step delta. */
    fun analyzeExposureClipping(bmp: Bitmap): String {
        if (bmp.isRecycled || bmp.width < 8 || bmp.height < 8) return "Preview unavailable"
        val w = bmp.width
        val h = bmp.height
        val step = max(2, min(w, h) / 72)
        var hiClip = 0
        var shClip = 0
        var total = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val l = luma(bmp.getPixel(x, y))
                if (l >= 0.97f) hiClip++
                if (l <= 0.03f) shClip++
                total++
                x += step
            }
            y += step
        }
        if (total == 0) return "No samples"
        val hiPct = (hiClip * 100f) / total
        val shPct = (shClip * 100f) / total
        val evDelta = when {
            hiPct >= 8f -> -2
            hiPct >= 3.5f -> -1
            shPct >= 22f && hiPct < 1.5f -> 2
            shPct >= 12f && hiPct < 2.0f -> 1
            else -> 0
        }
        SmartLabStore.update {
            it.copy(
                clipHighlightPct = hiPct,
                clipShadowPct = shPct,
                suggestedEvDelta = evDelta,
            )
        }
        val hint = when {
            evDelta < 0 -> "Try ${evDelta} EV step"
            evDelta > 0 -> "Try +${evDelta} EV step"
            else -> "Exposure balanced"
        }
        return String.format(Locale.US, "Hi %.1f%% • Sh %.1f%% • %s", hiPct, shPct, hint)
    }

    /** #4 ND-Filter Exposure Calculator (formats resulting shutter time cleanly). */
    fun calculateNdShutter(baseSeconds: Double, stop: NdFilterStop): String {
        val safeBase = baseSeconds.coerceIn(1.0 / 8000.0, 60.0)
        val target = safeBase * stop.factor
        val baseLabel = if (safeBase < 0.9) "1/${max(1, (1.0 / safeBase).toInt())}s" else String.format(Locale.US, "%.1fs", safeBase)
        val targetLabel = when {
            target < 0.9 -> "1/${max(1, (1.0 / target).toInt())}s"
            target < 60.0 -> String.format(Locale.US, "%.1fs", target)
            else -> String.format(Locale.US, "%.1fm", target / 60.0)
        }
        return "${stop.label}: $baseLabel → $targetLabel"
    }

    /** #5 Post-Shot Sharpness & Blur Quality Check (0..100). */
    fun scoreShotQuality(bmp: Bitmap): String {
        if (bmp.isRecycled) return "Frame unavailable"
        val sharp = FlagshipFxProcessors.scoreSharpness(bmp)
        val score = (sharp * 2400.0).toInt().coerceIn(5, 100)
        val label = when {
            score >= 68 -> "Sharp ($score/100)"
            score >= 38 -> "Acceptable ($score/100)"
            else -> "Soft / Blurry ($score/100) — consider retake"
        }
        SmartLabStore.update { it.copy(lastQualityScore = score, lastQualityLabel = label) }
        return label
    }

    /** #6 Star-Trail / Light-Pollution Sky-Glow Cut (reduces warm sodium/LED glow while keeping stars). */
    fun applySkyGlowCut(context: Context, source: Bitmap): String? {
        if (source.isRecycled) return null
        val w = source.width
        val h = source.height
        if (w <= 0 || h <= 0) return null
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        // Sample background sky median-ish floor from upper 65%
        var sr = 0.0; var sg = 0.0; var sb = 0.0; var cnt = 0
        val step = max(1, (w * h) / 4096)
        var i = 0
        val sampleLimit = ((px.size.toLong() * 65L) / 100L).toInt()
        while (i < sampleLimit) {
            val c = px[i]
            val l = luma(c)
            if (l < 0.42f) {
                sr += ((c shr 16) and 0xFF) / 255.0
                sg += ((c shr 8) and 0xFF) / 255.0
                sb += (c and 0xFF) / 255.0
                cnt++
            }
            i += step
        }
        val bgR = if (cnt > 0) (sr / cnt).toFloat().coerceAtMost(0.32f) else 0.06f
        val bgG = if (cnt > 0) (sg / cnt).toFloat().coerceAtMost(0.26f) else 0.05f
        val bgB = if (cnt > 0) (sb / cnt).toFloat().coerceAtMost(0.22f) else 0.04f
        val outPx = IntArray(px.size) { idx ->
            val c = px[idx]
            val r = ((c shr 16) and 0xFF) / 255f
            val g = ((c shr 8) and 0xFF) / 255f
            val b = (c and 0xFF) / 255f
            val l = 0.2126f * r + 0.7152f * g + 0.0722f * b
            // Preserve crisp pinpoint stars while subtracting warm urban sky glow
            val starKeep = if (l > 0.68f) 1f else 0.62f
            val nr = ((r - bgR * 0.78f * (1f - (starKeep - 0.62f) / 0.38f)).coerceAtLeast(0f)) * 1.12f
            val ng = ((g - bgG * 0.68f * (1f - (starKeep - 0.62f) / 0.38f)).coerceAtLeast(0f)) * 1.06f
            val nb = ((b - bgB * 0.42f * (1f - (starKeep - 0.62f) / 0.38f)).coerceAtLeast(0f)) * 1.04f
            pack(nr, ng, nb)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(outPx, 0, w, 0, 0, w, h)
        return try {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "scam_skyglow_cut_$stamp.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Scam")
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            try {
                val wrote = resolver.openOutputStream(uri)?.use { os ->
                    out.compress(Bitmap.CompressFormat.JPEG, 95, os)
                } == true
                if (!wrote) {
                    resolver.delete(uri, null, null)
                    null
                } else {
                    uri.toString()
                }
            } catch (_: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                null
            }
        } finally {
            if (!out.isRecycled) out.recycle()
        }
    }

    /** #7 SHA-256 Capture Integrity Stamp appended to scam_integrity_log.csv. */
    fun stampIntegrityHash(context: Context, photoFile: File, engineName: String): String? {
        if (!photoFile.exists() || photoFile.length() <= 0L) return null
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            photoFile.inputStream().use { ins ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val read = ins.read(buf)
                    if (read <= 0) break
                    md.update(buf, 0, read)
                }
            }
            val hex = md.digest().joinToString("") { String.format(Locale.US, "%02x", it) }
            val shortHash = hex.take(12)
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
            val logFile = File(dir, "scam_integrity_log.csv")
            if (!logFile.exists()) {
                logFile.writeText("timestamp,file,engine,sha256\n")
            }
            logFile.appendText("$stamp,${photoFile.name},$engineName,$hex\n")
            SmartLabStore.update { it.copy(lastIntegrityHash = shortHash) }
            shortHash
        }.getOrNull()
    }

    /** #8 Battery & Thermal-Aware Adaptive AI Guard (universal across all Android phones). */
    fun refreshPowerGuard(context: Context): String {
        val intent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) ?: 100
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
        val pct = (level * 100) / scale
        val tempC = (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 320) ?: 320) / 10f
        val mode = when {
            tempC >= 42f -> "THERMAL GUARD"
            pct <= 15 -> "ECO GUARD"
            else -> "NORMAL"
        }
        SmartLabStore.update {
            it.copy(
                batteryPct = pct,
                thermalCelsius = tempC,
                powerModeLabel = mode,
            )
        }
        return "$mode • ${pct}% • ${tempC.toInt()}°C"
    }

    /** Returns a thermal/battery-safe preview edge override when Smart Lab guard is ON. */
    fun safePreviewEdge(requestedEdge: Int): Int {
        val st = SmartLabStore.state.value
        if (!st.adaptiveThermalGuard) return requestedEdge
        return when (st.powerModeLabel) {
            "THERMAL GUARD" -> minOf(requestedEdge, 720)
            "ECO GUARD" -> minOf(requestedEdge, 960)
            else -> requestedEdge
        }
    }
}
