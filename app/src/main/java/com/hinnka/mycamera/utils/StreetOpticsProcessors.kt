package com.hinnka.mycamera.utils

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.provider.MediaStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class SnapFocusPreset(
    val label: String,
    val distanceMeters: Float?,
    val diopters: Float,
) {
    M1_0("1.0m", 1.0f, 1.0f),
    M1_5("1.5m", 1.5f, 0.667f),
    M2_5("2.5m", 2.5f, 0.4f),
    M5_0("5.0m", 5.0f, 0.2f),
    INFINITY("∞", null, 0.0f),
    ;
    fun next(): SnapFocusPreset = entries[(ordinal + 1) % entries.size]
}

/**
 * Zero-download Street, Classic Compact, and Optical Lab processors inspired by
 * Ricoh GR III HDF, Hasselblad XPan, Pixel Action Pan, Vivo X200 Ultra APO/Macro,
 * Samsung Reflection Eraser, and analog darkroom contact sheets.
 */
object StreetOpticsProcessors {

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

    private fun luma(c: Int): Float =
        0.2126f * (((c shr 16) and 0xFF) / 255f) +
            0.7152f * (((c shr 8) and 0xFF) / 255f) +
            0.0722f * ((c and 0xFF) / 255f)

    private fun screen(base: Float, glow: Float): Float =
        1f - (1f - base.coerceIn(0f, 1f)) * (1f - glow.coerceIn(0f, 1f))

    private fun boxBlurFloat(src: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        val tmp = FloatArray(src.size)
        val dst = FloatArray(src.size)
        val r = radius.coerceIn(1, 20)
        for (y in 0 until h) {
            val row = y * w
            var sum = 0f
            var count = 0
            for (x in 0 until min(w, r)) { sum += src[row + x]; count++ }
            for (x in 0 until w) {
                if (x + r < w) { sum += src[row + x + r]; count++ }
                if (x - r - 1 >= 0) { sum -= src[row + x - r - 1]; count-- }
                tmp[row + x] = if (count > 0) sum / count else 0f
            }
        }
        for (x in 0 until w) {
            var sum = 0f
            var count = 0
            for (y in 0 until min(h, r)) { sum += tmp[y * w + x]; count++ }
            for (y in 0 until h) {
                if (y + r < h) { sum += tmp[(y + r) * w + x]; count++ }
                if (y - r - 1 >= 0) { sum -= tmp[(y - r - 1) * w + x]; count-- }
                dst[y * w + x] = if (count > 0) sum / count else 0f
            }
        }
        return dst
    }

    /** #2 Ricoh GR III HDF / Black Mist Highlight Diffusion Filter (soft neutral glow on bright speculars). */
    fun applyHighlightDiffusionFilter(
        context: Context,
        source: Bitmap,
        strength: Float = 0.58f,
    ): String? = transformAndSave(context, source, "scam_hdf_mist") { px, w, h ->
        val hw = max(1, w / 2)
        val hh = max(1, h / 2)
        val hiPlane = FloatArray(hw * hh)
        for (y in 0 until hh) {
            val sy = min(h - 1, y * 2) * w
            val row = y * hw
            for (x in 0 until hw) {
                val sx = min(w - 1, x * 2)
                val yL = luma(px[sy + sx])
                hiPlane[row + x] = if (yL > 0.72f) ((yL - 0.72f) / 0.28f).coerceIn(0f, 1f) else 0f
            }
        }
        val radius = max(5, min(hw, hh) / 36)
        val glowPlane = boxBlurFloat(boxBlurFloat(hiPlane, hw, hh, radius), hw, hh, max(2, radius / 2))
        val out = IntArray(px.size)
        val s = strength.coerceIn(0.15f, 1.2f)
        for (y in 0 until h) {
            val by = min(hh - 1, y / 2) * hw
            val row = y * w
            for (x in 0 until w) {
                val bx = min(hw - 1, x / 2)
                val gVal = glowPlane[by + bx] * s * 0.68f
                val c = px[row + x]
                val r = ((c shr 16) and 0xFF) / 255f
                val g = ((c shr 8) and 0xFF) / 255f
                val b = (c and 0xFF) / 255f
                // Soft dreamy neutral-warm mist (subtle compared to red halation)
                out[row + x] = pack(
                    screen(r, gVal * 1.02f),
                    screen(g, gVal * 0.99f),
                    screen(b, gVal * 0.94f),
                )
            }
        }
        out
    }

    /** #3 Hasselblad XPan 65:24 Cinematic Panorama crop with subtle black film-gate frame. */
    fun applyXpanCropAndFrame(
        context: Context,
        source: Bitmap,
        withGateBorder: Boolean = true,
    ): String? {
        if (source.isRecycled) return null
        val w = source.width
        val h = source.height
        if (w <= 0 || h <= 0) return null
        val targetAspect = 65f / 24f
        val cropW: Int
        val cropH: Int
        if (w.toFloat() / h.toFloat() > targetAspect) {
            cropH = h
            cropW = (h * targetAspect).toInt().coerceIn(1, w)
        } else {
            cropW = w
            cropH = (w / targetAspect).toInt().coerceIn(1, h)
        }
        val left = (w - cropW) / 2
        val top = (h - cropH) / 2
        val cropped = Bitmap.createBitmap(source, left, top, cropW, cropH)
        val output = if (withGateBorder) {
            val pad = max(8, min(cropW, cropH) / 24)
            val framed = Bitmap.createBitmap(cropW + pad * 2, cropH + pad * 2, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(framed)
            canvas.drawColor(Color.rgb(12, 12, 13))
            canvas.drawBitmap(cropped, pad.toFloat(), pad.toFloat(), null)
            if (cropped !== source && !cropped.isRecycled) cropped.recycle()
            framed
        } else {
            cropped
        }
        return try {
            saveJpeg(context, output, "scam_xpan_65x24")
        } finally {
            if (output !== source && !output.isRecycled) output.recycle()
        }
    }

    /** #4 Action Pan (synthetic subject-locked horizontal panning motion blur). */
    fun applyActionPan(
        context: Context,
        source: Bitmap,
        cx: Float = 0.5f,
        cy: Float = 0.5f,
    ): String? = transformAndSave(context, source, "scam_action_pan") { px, w, h ->
        val out = IntArray(px.size)
        val maxSpan = max(8, w / 42)
        for (y in 0 until h) {
            val ny = y.toFloat() / h
            val dy = (ny - cy) * 1.15f
            val row = y * w
            for (x in 0 until w) {
                val nx = x.toFloat() / w
                val dx = (nx - cx) * 1.35f
                val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                val panAmt = ((dist - 0.18f) / 0.34f).coerceIn(0f, 1f)
                if (panAmt <= 0.02f) {
                    out[row + x] = px[row + x]
                    continue
                }
                val span = (panAmt * maxSpan).toInt().coerceAtLeast(1)
                val step = max(1, span / 4)
                var sr = 0f
                var sg = 0f
                var sb = 0f
                var count = 0
                var ox = -span
                while (ox <= span) {
                    val sx = (x + ox).coerceIn(0, w - 1)
                    val sc = px[row + sx]
                    sr += ((sc shr 16) and 0xFF) / 255f
                    sg += ((sc shr 8) and 0xFF) / 255f
                    sb += (sc and 0xFF) / 255f
                    count++
                    ox += step
                }
                val bc = px[row + x]
                val br = ((bc shr 16) and 0xFF) / 255f
                val bg = ((bc shr 8) and 0xFF) / 255f
                val bb = (bc and 0xFF) / 255f
                val inv = if (count > 0) 1f / count else 1f
                out[row + x] = pack(
                    br + (sr * inv - br) * panAmt,
                    bg + (sg * inv - bg) * panAmt,
                    bb + (sb * inv - bb) * panAmt,
                )
            }
        }
        out
    }

    /** #5 Glass / Window Reflection Reducer (polarization-style glare veil removal + contrast punch). */
    fun applyReflectionReducer(
        context: Context,
        source: Bitmap,
    ): String? = transformAndSave(context, source, "scam_deglare") { px, _, _ ->
        // Estimate global veil floor from 2nd-percentile luminance (robust against single black pixels)
        val step = max(1, px.size / 1024)
        val samples = FloatArray((px.size / step) + 2)
        var sCount = 0
        var i = 0
        while (i < px.size) {
            if (sCount < samples.size) samples[sCount++] = luma(px[i])
            i += step
        }
        val minY = if (sCount > 0) {
            samples.sort(0, sCount)
            samples[(sCount * 0.02f).toInt().coerceIn(0, sCount - 1)]
        } else 0f
        val veil = (minY * 0.72f).coerceIn(0f, 0.18f)
        val scale = (1f / (1f - veil)).coerceIn(1f, 1.24f)
        IntArray(px.size) { idx ->
            val c = px[idx]
            var r = ((((c shr 16) and 0xFF) / 255f) - veil) * scale
            var g = ((((c shr 8) and 0xFF) / 255f) - veil) * scale
            var b = (((c and 0xFF) / 255f) - veil) * scale
            // Gentle highlight veil pull on bright low-sat reflections
            val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
            val sat = max(r, max(g, b)) - min(r, min(g, b))
            if (lum > 0.68f && sat < 0.18f) {
                val pull = ((lum - 0.68f) / 0.32f).coerceIn(0f, 1f) * 0.16f
                r -= pull
                g -= pull
                b -= pull
            }
            // Subtle polarizer saturation boost
            r = lum + (r - lum) * 1.12f
            g = lum + (g - lum) * 1.12f
            b = lum + (b - lum) * 1.12f
            pack(r, g, b)
        }
    }

    /** #6 ZEISS APO Long-Range Fringe Cleaner (suppresses green/magenta/blue lateral CA on telephoto edges). */
    fun applyApoFringeCleaner(
        context: Context,
        source: Bitmap,
    ): String? = transformAndSave(context, source, "scam_apo_clean") { px, w, h ->
        val out = IntArray(px.size)
        for (y in 0 until h) {
            val ym = max(0, y - 1) * w
            val row = y * w
            val yp = min(h - 1, y + 1) * w
            for (x in 0 until w) {
                val xm = max(0, x - 1)
                val xp = min(w - 1, x + 1)
                val c = px[row + x]
                val edge = abs(luma(px[row + xp]) - luma(px[row + xm])) +
                    abs(luma(px[yp + x]) - luma(px[ym + x]))
                var r = ((c shr 16) and 0xFF) / 255f
                var g = ((c shr 8) and 0xFF) / 255f
                var b = (c and 0xFF) / 255f
                if (edge > 0.14f) {
                    val rbAvg = (r + b) * 0.5f
                    val fringePurple = (min(r, b) - g).coerceAtLeast(0f)
                    val fringeGreen = (g - rbAvg).coerceAtLeast(0f)
                    val amt = ((edge - 0.14f) / 0.35f).coerceIn(0f, 1f) * 0.72f
                    if (fringePurple > 0.08f) {
                        val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                        r += (lum - r) * amt
                        b += (lum - b) * amt
                    } else if (fringeGreen > 0.09f) {
                        g += (rbAvg - g) * amt * 0.75f
                    }
                }
                out[row + x] = pack(r, g, b)
            }
        }
        out
    }

    /** #7 Hypermicro / 3.4:1 Macro Texture Enhancer (edge-preserving local micro-contrast). */
    fun applyHypermicroTexturePolish(
        context: Context,
        source: Bitmap,
        strength: Float = 0.68f,
    ): String? = transformAndSave(context, source, "scam_hypermicro") { px, w, h ->
        val out = IntArray(px.size)
        val s = strength.coerceIn(0.2f, 1.2f)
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
                fun clarify(shift: Int): Float {
                    val cv = ((c shr shift) and 0xFF) / 255f
                    val avg = ((((n shr shift) and 0xFF) + ((so shr shift) and 0xFF) +
                        ((l shr shift) and 0xFF) + ((ri shr shift) and 0xFF)) * 0.25f) / 255f
                    val detail = cv - avg
                    // Strong boost for micro-textures while avoiding harsh halos on huge edges
                    val softGain = s / (1f + abs(detail) * 6f)
                    return (cv + detail * softGain * 1.45f).coerceIn(0f, 1f)
                }
                out[row + x] = pack(clarify(16), clarify(8), clarify(0))
            }
        }
        out
    }

    /** #8 Film Negative Contact Sheet (3x3 burst strip with darkroom borders & sprocket notches). */
    fun buildContactSheet(
        context: Context,
        frames: List<Bitmap>,
    ): String? {
        val valid = frames.filter { !it.isRecycled && it.width > 0 && it.height > 0 }.take(9)
        if (valid.isEmpty()) return null
        val cols = 3
        val rows = 3
        val tileW = 400
        val tileH = (tileW * valid[0].height / max(1, valid[0].width)).coerceIn(225, 533)
        val gap = 16
        val outer = 34
        val header = 54
        val sheetW = outer * 2 + cols * tileW + (cols - 1) * gap
        val sheetH = outer * 2 + header + rows * tileH + (rows - 1) * gap
        val sheet = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.rgb(14, 14, 16))
        val sprocketPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(38, 38, 42) }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 255, 198, 92)
            textSize = 22f
            isFakeBoldText = true
        }
        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(185, 255, 198, 92)
            textSize = 14f
        }
        // Subtle sprocket notches along top and bottom film edges
        var sx = outer
        while (sx < sheetW - outer) {
            canvas.drawRoundRect(sx.toFloat(), 10f, (sx + 18).toFloat(), 22f, 3f, 3f, sprocketPaint)
            canvas.drawRoundRect(sx.toFloat(), (sheetH - 22).toFloat(), (sx + 18).toFloat(), (sheetH - 10).toFloat(), 3f, 3f, sprocketPaint)
            sx += 38
        }
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        canvas.drawText("SCAM CONTACT SHEET  •  $stamp", outer.toFloat(), 48f, textPaint)
        for (i in 0 until rows * cols) {
            if (i >= valid.size) break
            val r = i / cols
            val c = i % cols
            val x = outer + c * (tileW + gap)
            val y = outer + header + r * (tileH + gap)
            val scaled = Bitmap.createScaledBitmap(valid[i], tileW, tileH, true)
            canvas.drawBitmap(scaled, x.toFloat(), y.toFloat(), null)
            if (scaled !== valid[i] && !scaled.isRecycled) scaled.recycle()
            canvas.drawText(String.format(Locale.US, "%02dA", i + 1), (x + 6).toFloat(), (y + tileH - 6).toFloat(), numPaint)
        }
        return try {
            saveJpeg(context, sheet, "scam_contact_sheet")
        } finally {
            if (!sheet.isRecycled) sheet.recycle()
        }
    }
}
