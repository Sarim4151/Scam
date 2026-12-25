package com.hinnka.mycamera.utils

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.provider.MediaStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class AnamorphicTint(val label: String) {
    BLUE("Cinema Blue"),
    AMBER("Warm Amber"),
    ;
    fun next(): AnamorphicTint = entries[(ordinal + 1) % entries.size]
}

enum class GrainTier(
    val label: String,
    val amplitude: Float,
    val cellSize: Int,
) {
    SUPERFINE("Superfine", 0.022f, 1),
    FINE("Fine", 0.042f, 1),
    MEDIUM("Medium", 0.068f, 2),
    COARSE("Coarse", 0.095f, 3),
    ;
    fun next(): GrainTier = entries[(ordinal + 1) % entries.size]
}

enum class ZeissBokehStyle(
    val label: String,
    val sharpRadius: Float,
    val transition: Float,
    val maxBlurRadius: Int,
    val swirly: Boolean,
) {
    DISTAGON("Distagon 24/35mm", 0.34f, 0.38f, 3, false),
    PLANAR("Planar 50mm", 0.25f, 0.34f, 5, false),
    SONNAR("Sonnar 85mm", 0.18f, 0.28f, 7, false),
    BIOTAR("Biotar Swirly", 0.20f, 0.30f, 6, true),
    ;
    fun next(): ZeissBokehStyle = entries[(ordinal + 1) % entries.size]
}

/**
 * Zero-download flagship & cinema computational photography FX inspired by
 * LumenFilm, FilmFrame, Spektrafilm-android, GrainGleam, Pixel 10, Vivo X200 Pro, and Oppo Find X8.
 */
object FlagshipFxProcessors {

    private fun saveJpeg(context: Context, bmp: Bitmap, prefix: String): String? {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "${prefix}_$stamp.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Scam")
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            val wrote = resolver.openOutputStream(uri)?.use { os ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 95, os)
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
    }

    private inline fun transformAndSave(
        context: Context,
        source: Bitmap,
        prefix: String,
        transform: (px: IntArray, w: Int, h: Int) -> IntArray,
    ): String? {
        if (source.isRecycled) return null
        val w = source.width
        val h = source.height
        if (w <= 0 || h <= 0) return null
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        val outPx = transform(px, w, h)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(outPx, 0, w, 0, 0, w, h)
        return try {
            saveJpeg(context, out, prefix)
        } finally {
            if (!out.isRecycled) out.recycle()
        }
    }

    private fun pack(r: Float, g: Float, b: Float): Int {
        val ri = (r.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        val gi = (g.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        val bi = (b.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
    }

    private fun luma(c: Int): Float {
        val r = ((c shr 16) and 0xFF) / 255f
        val g = ((c shr 8) and 0xFF) / 255f
        val b = (c and 0xFF) / 255f
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    private fun screen(base: Float, glow: Float): Float =
        1f - (1f - base.coerceIn(0f, 1f)) * (1f - glow.coerceIn(0f, 1f))

    /** Fast separable box blur on a single float plane (in-place via scratch buffer). */
    private fun boxBlurFloat(src: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        val tmp = FloatArray(src.size)
        val dst = FloatArray(src.size)
        val r = radius.coerceIn(1, 24)
        // Horizontal pass
        for (y in 0 until h) {
            val row = y * w
            var sum = 0f
            var count = 0
            for (x in 0 until min(w, r)) {
                sum += src[row + x]
                count++
            }
            for (x in 0 until w) {
                val addIdx = x + r
                if (addIdx < w) {
                    sum += src[row + addIdx]
                    count++
                }
                val subIdx = x - r - 1
                if (subIdx >= 0) {
                    sum -= src[row + subIdx]
                    count--
                }
                tmp[row + x] = if (count > 0) sum / count else 0f
            }
        }
        // Vertical pass
        for (x in 0 until w) {
            var sum = 0f
            var count = 0
            for (y in 0 until min(h, r)) {
                sum += tmp[y * w + x]
                count++
            }
            for (y in 0 until h) {
                val addIdx = y + r
                if (addIdx < h) {
                    sum += tmp[addIdx * w + x]
                    count++
                }
                val subIdx = y - r - 1
                if (subIdx >= 0) {
                    sum -= tmp[subIdx * w + x]
                    count--
                }
                dst[y * w + x] = if (count > 0) sum / count else 0f
            }
        }
        return dst
    }

    /** #1 Optical Halation & Highlight Bloom (warm red/amber film halation ring around bright lights). */
    fun applyOpticalHalationAndBloom(
        context: Context,
        source: Bitmap,
        strength: Float = 0.65f,
    ): String? = transformAndSave(context, source, "scam_halation_bloom") { px, w, h ->
        val hw = max(1, w / 2)
        val hh = max(1, h / 2)
        val hiPlane = FloatArray(hw * hh)
        for (y in 0 until hh) {
            val sy = min(h - 1, y * 2) * w
            val row = y * hw
            for (x in 0 until hw) {
                val sx = min(w - 1, x * 2)
                val yL = luma(px[sy + sx])
                hiPlane[row + x] = if (yL > 0.74f) ((yL - 0.74f) / 0.26f).coerceIn(0f, 1f) else 0f
            }
        }
        val radius = max(4, min(hw, hh) / 40)
        val pass1 = boxBlurFloat(hiPlane, hw, hh, radius)
        val bloom = boxBlurFloat(pass1, hw, hh, max(2, radius / 2))
        val out = IntArray(px.size)
        val s = strength.coerceIn(0.1f, 1.5f)
        for (y in 0 until h) {
            val by = min(hh - 1, y / 2) * hw
            val row = y * w
            for (x in 0 until w) {
                val bx = min(hw - 1, x / 2)
                val glow = bloom[by + bx] * s
                val c = px[row + x]
                val r = ((c shr 16) and 0xFF) / 255f
                val g = ((c shr 8) and 0xFF) / 255f
                val b = (c and 0xFF) / 255f
                // Red/amber halation ring + softer neutral bloom
                out[row + x] = pack(
                    screen(r, glow * 0.92f),
                    screen(g, glow * 0.38f),
                    screen(b, glow * 0.14f),
                )
            }
        }
        out
    }

    /** #2 Anamorphic Horizontal Flare Streaks (half-res buffer for 4x lower RAM). */
    fun applyAnamorphicStreaks(
        context: Context,
        source: Bitmap,
        tint: AnamorphicTint = AnamorphicTint.BLUE,
    ): String? = transformAndSave(context, source, "scam_anamorphic_${tint.name.lowercase(Locale.US)}") { px, w, h ->
        val (tr, tg, tb) = when (tint) {
            AnamorphicTint.BLUE -> Triple(0.28f, 0.72f, 1.0f)
            AnamorphicTint.AMBER -> Triple(1.0f, 0.68f, 0.26f)
        }
        val hw = max(1, w / 2)
        val hh = max(1, h / 2)
        val streak = FloatArray(hw * hh)
        val decay = 0.926f
        val thresh = 0.86f
        for (y in 0 until hh) {
            val sy = min(h - 1, y * 2) * w
            val row = y * hw
            var carry = 0f
            // Left -> right pass
            for (x in 0 until hw) {
                val yL = luma(px[sy + min(w - 1, x * 2)])
                val seed = if (yL > thresh) ((yL - thresh) / (1f - thresh)) else 0f
                carry = max(seed, carry * decay)
                streak[row + x] = carry
            }
            // Right -> left pass
            carry = 0f
            for (x in hw - 1 downTo 0) {
                val yL = luma(px[sy + min(w - 1, x * 2)])
                val seed = if (yL > thresh) ((yL - thresh) / (1f - thresh)) else 0f
                carry = max(seed, carry * decay)
                streak[row + x] = max(streak[row + x], carry)
            }
        }
        val out = IntArray(px.size)
        for (y in 0 until h) {
            val by = min(hh - 1, y / 2) * hw
            val row = y * w
            for (x in 0 until w) {
                val i = row + x
                val c = px[i]
                val r = ((c shr 16) and 0xFF) / 255f
                val g = ((c shr 8) and 0xFF) / 255f
                val b = (c and 0xFF) / 255f
                val st = streak[by + min(hw - 1, x / 2)] * 0.62f
                out[i] = pack(
                    screen(r, st * tr),
                    screen(g, st * tg),
                    screen(b, st * tb),
                )
            }
        }
        out
    }

    private fun hashNoise(x: Int, y: Int, seed: Int): Float {
        var n = x * 374761393 + y * 668265263 + seed * 1442695041
        n = (n xor (n ushr 13)) * 1274126177
        n = n xor (n ushr 16)
        return ((n and 0x7FFFFF).toFloat() / 0x3FFFFF.toFloat()) - 1f
    }

    /** #3 Luminance-Weighted Multi-Tier Organic Film Grain (stronger in midtones/shadows, clean in skies). */
    fun applyOrganicFilmGrain(
        context: Context,
        source: Bitmap,
        tier: GrainTier = GrainTier.FINE,
        colorGrain: Boolean = true,
    ): String? = transformAndSave(context, source, "scam_grain_${tier.name.lowercase(Locale.US)}") { px, w, h ->
        val out = IntArray(px.size)
        val cell = max(1, tier.cellSize)
        val amp = tier.amplitude
        val chromaAmp = if (colorGrain) amp * 0.34f else 0f
        for (y in 0 until h) {
            val row = y * w
            val gy = y / cell
            for (x in 0 until w) {
                val gx = x / cell
                val c = px[row + x]
                val r = ((c shr 16) and 0xFF) / 255f
                val g = ((c shr 8) and 0xFF) / 255f
                val b = (c and 0xFF) / 255f
                val yL = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
                // Peaked in midtones/shadows, suppressed in bright skies/highlights
                val envelope = (sin(yL * PI.toFloat()) * (1f - yL * 0.45f)).coerceIn(0.08f, 1f)
                val baseN = hashNoise(gx, gy, 17) * amp * envelope
                val dr = baseN + if (colorGrain) hashNoise(gx, gy, 31) * chromaAmp * envelope else 0f
                val dg = baseN + if (colorGrain) hashNoise(gx, gy, 53) * chromaAmp * envelope else 0f
                val db = baseN + if (colorGrain) hashNoise(gx, gy, 79) * chromaAmp * envelope else 0f
                out[row + x] = pack(r + dr, g + dg, b + db)
            }
        }
        out
    }

    /** #5 ZEISS Multifocal Portrait Bokeh Styles (Distagon / Planar / Sonnar / Biotar swirly). */
    fun applyZeissMultifocalBokeh(
        context: Context,
        source: Bitmap,
        style: ZeissBokehStyle = ZeissBokehStyle.PLANAR,
        cx: Float = 0.5f,
        cy: Float = 0.45f,
    ): String? = transformAndSave(context, source, "scam_zeiss_${style.name.lowercase(Locale.US)}") { px, w, h ->
        val out = IntArray(px.size)
        val taps = 8
        for (y in 0 until h) {
            val ny = y.toFloat() / h
            val dy = ny - cy
            val row = y * w
            for (x in 0 until w) {
                val nx = x.toFloat() / w
                val dx = nx - cx
                val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                val blurAmt = ((dist - style.sharpRadius) / style.transition).coerceIn(0f, 1f)
                if (blurAmt <= 0.02f) {
                    out[row + x] = px[row + x]
                    continue
                }
                val rad = blurAmt * style.maxBlurRadius
                var sr = 0f
                var sg = 0f
                var sb = 0f
                var wSum = 0f
                val invDist = if (dist > 1e-4f) 1f / dist else 0f
                // Biotar tangential swirl vector perpendicular to radius
                val tx = -dy * invDist
                val ty = dx * invDist
                for (t in 0 until taps) {
                    val (ox, oy) = if (style.swirly) {
                        val k = ((t - taps / 2f) / (taps / 2f)) * rad * 1.45f
                        (tx * k) to (ty * k)
                    } else {
                        val ang = (t * 2.0 * PI / taps)
                        (kotlin.math.cos(ang).toFloat() * rad) to (kotlin.math.sin(ang).toFloat() * rad)
                    }
                    val sx = (x + ox.toInt()).coerceIn(0, w - 1)
                    val sy = (y + oy.toInt()).coerceIn(0, h - 1)
                    val sc = px[sy * w + sx]
                    val cr = ((sc shr 16) and 0xFF) / 255f
                    val cg = ((sc shr 8) and 0xFF) / 255f
                    val cb = (sc and 0xFF) / 255f
                    // Subtle specular bokeh disc boost on bright background highlights
                    val lum = 0.2126f * cr + 0.7152f * cg + 0.0722f * cb
                    val wt = if (lum > 0.72f) 1.65f else 1f
                    sr += cr * wt
                    sg += cg * wt
                    sb += cb * wt
                    wSum += wt
                }
                val bc = px[row + x]
                val br = ((bc shr 16) and 0xFF) / 255f
                val bg = ((bc shr 8) and 0xFF) / 255f
                val bb = (bc and 0xFF) / 255f
                val inv = if (wSum > 0f) 1f / wSum else 1f
                out[row + x] = pack(
                    br + ((sr * inv) - br) * blurAmt,
                    bg + ((sg * inv) - bg) * blurAmt,
                    bb + ((sb * inv) - bb) * blurAmt,
                )
            }
        }
        out
    }

    /** #6 Super Stage Anti-Purple-Fringe Polish (removes LED wash violet spikes while keeping stage lights crisp). */
    fun applyStageAntiFringePolish(
        context: Context,
        source: Bitmap,
    ): String? = transformAndSave(context, source, "scam_super_stage") { px, _, _ ->
        IntArray(px.size) { i ->
            val c = px[i]
            var r = ((c shr 16) and 0xFF) / 255f
            var g = ((c shr 8) and 0xFF) / 255f
            var b = (c and 0xFF) / 255f
            val minRB = min(r, b)
            if (minRB > 0.56f && g < minRB * 0.78f) {
                val excess = ((minRB - g) / 0.5f).coerceIn(0f, 1f) * 0.55f
                val neutral = 0.2126f * r + 0.7152f * g + 0.0722f * b
                r += (neutral - r) * excess
                g += (neutral - g) * (excess * 0.75f)
                b += (neutral - b) * excess
            }
            // Gentle highlight roll-off to keep spotlit faces detailed
            r /= (1f + 0.12f * max(r - 0.72f, 0f))
            g /= (1f + 0.12f * max(g - 0.72f, 0f))
            b /= (1f + 0.12f * max(b - 0.72f, 0f))
            pack(r, g, b)
        }
    }

    /** #8 AI Telescope Structural Detail Boost (edge-aware multi-scale sharpening for 3x–10x digital zoom). */
    fun applyTelescopeDetailBoost(
        context: Context,
        source: Bitmap,
        strength: Float = 0.78f,
    ): String? = transformAndSave(context, source, "scam_telescope_boost") { px, w, h ->
        val out = IntArray(px.size)
        val s = strength.coerceIn(0.2f, 1.4f)
        for (y in 0 until h) {
            val ym = max(0, y - 1) * w
            val row = y * w
            val yp = min(h - 1, y + 1) * w
            for (x in 0 until w) {
                val xm = max(0, x - 1)
                val xp = min(w - 1, x + 1)
                val c = px[row + x]
                val n = px[ym + x]; val so = px[yp + x]
                val l = px[row + xm]; val ri = px[row + xp]
                val yc = luma(c)
                val edge = abs(luma(ri) - luma(l)) + abs(luma(so) - luma(n))
                // Dampen flat sky/noise while boosting true structural edges
                val gain = (edge * 3.2f).coerceIn(0f, 1f) * s
                fun boost(shift: Int): Float {
                    val cv = ((c shr shift) and 0xFF) / 255f
                    val nv = ((n shr shift) and 0xFF) / 255f
                    val sv = ((so shr shift) and 0xFF) / 255f
                    val lv = ((l shr shift) and 0xFF) / 255f
                    val rv = ((ri shr shift) and 0xFF) / 255f
                    val avg = (nv + sv + lv + rv) * 0.25f
                    val lo = min(cv, min(min(nv, sv), min(lv, rv)))
                    val hi = max(cv, max(max(nv, sv), max(lv, rv)))
                    return (cv + (cv - avg) * gain).coerceIn(lo, hi)
                }
                val r = boost(16)
                val g = boost(8)
                val b = boost(0)
                // Suppress extreme zoom chroma fringe on very bright edges
                if (yc > 0.78f && edge > 0.18f) {
                    val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    out[row + x] = pack(
                        r + (lum - r) * 0.22f,
                        g + (lum - g) * 0.22f,
                        b + (lum - b) * 0.22f,
                    )
                } else {
                    out[row + x] = pack(r, g, b)
                }
            }
        }
        out
    }

    /** Fast Laplacian sharpness score (subsampled grid, zero allocations) for burst frame selection. */
    fun scoreSharpness(bmp: Bitmap): Double {
        if (bmp.isRecycled) return -1.0
        val w = bmp.width
        val h = bmp.height
        if (w < 8 || h < 8) return 0.0
        val step = max(2, min(w, h) / 96)
        var sum = 0.0
        var sumSq = 0.0
        var count = 0
        var y = step
        while (y < h - step) {
            var x = step
            while (x < w - step) {
                val c = luma(bmp.getPixel(x, y))
                val lap = 4f * c -
                    luma(bmp.getPixel(x - step, y)) -
                    luma(bmp.getPixel(x + step, y)) -
                    luma(bmp.getPixel(x, y - step)) -
                    luma(bmp.getPixel(x, y + step))
                sum += lap
                sumSq += lap * lap
                count++
                x += step
            }
            y += step
        }
        if (count == 0) return 0.0
        val mean = sum / count
        return (sumSq / count) - (mean * mean)
    }

    /**
     * #4 Auto Best Take (Group Shot Blink-Fixer) & #7 Lightning Snap (Zero-Lag Action Burst):
     * Scores all burst frames by sharpness, saves the best one to DCIM/Scam/, and returns (uri, index).
     */
    fun pickAndSaveSharpestFrame(
        context: Context,
        frames: List<Bitmap>,
        prefix: String,
    ): Pair<String?, Int> {
        var bestIdx = -1
        var bestScore = -1.0
        for (i in frames.indices) {
            val score = scoreSharpness(frames[i])
            if (score > bestScore) {
                bestScore = score
                bestIdx = i
            }
        }
        if (bestIdx < 0) return null to -1
        val uri = saveJpeg(context, frames[bestIdx], prefix)
        return uri to bestIdx
    }
}
