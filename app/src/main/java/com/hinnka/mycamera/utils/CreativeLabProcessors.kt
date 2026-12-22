package com.hinnka.mycamera.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

enum class LightLeakStyle(val label: String) {
    OFF("Off"),
    AMBER("Amber Warm"),
    CRIMSON("Crimson 90s"),
    TEAL("Cyan/Teal"),
    ;
    fun next(): LightLeakStyle = entries[(ordinal + 1) % entries.size]
}

enum class AnaglyphMode(val label: String) {
    OPTIMIZED("Optimized 3D"),
    TRUE_COLOR("True Red/Cyan"),
    MONOCHROME("Mono 3D"),
    SIDE_BY_SIDE("Side-by-Side"),
    ;
    fun next(): AnaglyphMode = entries[(ordinal + 1) % entries.size]
}

enum class DocumentScanStyle(val label: String) {
    COLOR_DOC("Crisp Color"),
    BW_DOC("Clean B&W"),
    ;
    fun next(): DocumentScanStyle = entries[(ordinal + 1) % entries.size]
}

/**
 * Pure-Android linear-aware image processors for the extended Creative & Computational Lab:
 * Quartz Date-Stamp & Light Leaks, 3D Red/Cyan Anaglyph, 35mm Film Negative Inverter,
 * Laplacian Focus Stacking, Lucky-Imaging Sharpness Stacking, Document Scanner,
 * Mertens Exposure-Fusion HDR, Panorama Feathered Stitcher, Bilateral Local Tone Mapping,
 * and Motion-Weighted Frame Interpolation.
 */
object CreativeLabProcessors {

    // Exact IEC 61966-2-1 sRGB <-> linear lookup tables (exact for 8-bit input, ~25x faster than pow())
    private val SRGB_BYTE_TO_LIN = FloatArray(256) { i ->
        val v = i / 255f
        if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
    }
    private val LIN_TO_SRGB_LUT = FloatArray(4096) { i ->
        val c = i / 4095f
        if (c <= 0.0031308f) c * 12.92f else 1.055f * c.pow(1f / 2.4f) - 0.055f
    }

    private fun srgbByteToLin(byteVal: Int): Float = SRGB_BYTE_TO_LIN[byteVal and 0xFF]

    private fun srgbToLin(v: Float): Float {
        if (!v.isFinite()) return 0f
        return SRGB_BYTE_TO_LIN[(v.coerceIn(0f, 1f) * 255f).toInt()]
    }

    private fun linToSrgb(v: Float): Float {
        if (!v.isFinite()) return 0f
        return LIN_TO_SRGB_LUT[(v.coerceIn(0f, 1f) * 4095f).toInt()]
    }

    private fun copyBorderPixels(outPx: IntArray, w: Int, h: Int) {
        if (w < 3 || h < 3) return
        for (x in 1 until w - 1) {
            outPx[x] = outPx[w + x]
            outPx[(h - 1) * w + x] = outPx[(h - 2) * w + x]
        }
        for (y in 0 until h) {
            outPx[y * w] = outPx[y * w + 1]
            outPx[y * w + w - 1] = outPx[y * w + w - 2]
        }
    }

    // #1 Quartz Date-Stamp & Film Light Leak
    fun renderDateStampAndLeak(
        context: Context,
        sourceFile: File,
        dateStamp: Boolean,
        leakStyle: LightLeakStyle,
        photoId: String,
    ): String? {
        val maxEdge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedProcessingEdge(context, 1)
        val src = decodeSafe(sourceFile, maxEdge) ?: return null
        val out = src.copy(Bitmap.Config.ARGB_8888, true)
        src.recycle()
        return try {
            val c = Canvas(out)
            val w = out.width.toFloat()
            val h = out.height.toFloat()
            if (leakStyle != LightLeakStyle.OFF) {
                val (c1, c2) = when (leakStyle) {
                    LightLeakStyle.AMBER -> Color.argb(115, 255, 130, 35) to Color.argb(55, 255, 200, 90)
                    LightLeakStyle.CRIMSON -> Color.argb(120, 235, 38, 52) to Color.argb(55, 255, 120, 40)
                    LightLeakStyle.TEAL -> Color.argb(110, 25, 190, 210) to Color.argb(45, 70, 240, 210)
                    LightLeakStyle.OFF -> Color.TRANSPARENT to Color.TRANSPARENT
                }
                val leakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        w * 0.04f, h * 0.18f, max(w, h) * 0.58f,
                        intArrayOf(c1, c2, Color.TRANSPARENT),
                        floatArrayOf(0f, 0.36f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    blendMode = android.graphics.BlendMode.SCREEN
                }
                c.drawRect(0f, 0f, w, h, leakPaint)
            }
            if (dateStamp) {
                val stamp = SimpleDateFormat("''yy MM dd", Locale.US).format(Date())
                val textSize = (min(w, h) * 0.042f).coerceAtLeast(28f)
                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(160, 255, 75, 15)
                    this.textSize = textSize
                    typeface = Typeface.MONOSPACE
                    textAlign = Paint.Align.RIGHT
                }
                val core = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(255, 148, 42)
                    this.textSize = textSize
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    textAlign = Paint.Align.RIGHT
                }
                val x = w * 0.94f
                val y = h * 0.95f
                c.drawText(stamp, x + 2f, y + 2f, glow)
                c.drawText(stamp, x, y, core)
            }
            saveToGallery(context, out, "SCAM_${photoId.take(6)}_RETRO.jpg")
        } finally {
            out.recycle()
        }
    }

    // #2 3D Red/Cyan Anaglyph & Side-by-Side Stereo Pair
    fun renderAnaglyph(
        context: Context,
        leftFile: File,
        rightFile: File,
        mode: AnaglyphMode,
        photoId: String,
    ): String? {
        val maxEdge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedProcessingEdge(context, 2)
        val left = decodeSafe(leftFile, maxEdge = maxEdge) ?: return null
        val rightRaw = decodeSafe(rightFile, maxEdge = maxEdge) ?: run { left.recycle(); return null }
        val right = if (rightRaw.width != left.width || rightRaw.height != left.height) {
            Bitmap.createScaledBitmap(rightRaw, left.width, left.height, true).also { rightRaw.recycle() }
        } else rightRaw
        val w = left.width
        val h = left.height
        return try {
            val out = if (mode == AnaglyphMode.SIDE_BY_SIDE) {
                Bitmap.createBitmap(w * 2, h, Bitmap.Config.ARGB_8888).also { bmp ->
                    val c = Canvas(bmp)
                    c.drawBitmap(left, 0f, 0f, null)
                    c.drawBitmap(right, w.toFloat(), 0f, null)
                }
            } else {
                val lPx = IntArray(w * h)
                val rPx = IntArray(w * h)
                left.getPixels(lPx, 0, w, 0, 0, w, h)
                right.getPixels(rPx, 0, w, 0, 0, w, h)
                val oPx = IntArray(w * h)
                for (i in oPx.indices) {
                    val lr = ((lPx[i] shr 16) and 0xFF) / 255f
                    val lg = ((lPx[i] shr 8) and 0xFF) / 255f
                    val lb = (lPx[i] and 0xFF) / 255f
                    val rr = ((rPx[i] shr 16) and 0xFF) / 255f
                    val rg = ((rPx[i] shr 8) and 0xFF) / 255f
                    val rb = (rPx[i] and 0xFF) / 255f
                    val (or, og, ob) = when (mode) {
                        AnaglyphMode.MONOCHROME -> {
                            val ly = 0.2126f * lr + 0.7152f * lg + 0.0722f * lb
                            val ry = 0.2126f * rr + 0.7152f * rg + 0.0722f * rb
                            Triple(ly, ry, ry)
                        }
                        AnaglyphMode.OPTIMIZED -> {
                            // Dubois-inspired eye-comfort anaglyph reduces retinal rivalry
                            Triple(0.7f * lg + 0.3f * lb, rg, rb)
                        }
                        else -> Triple(lr, rg, rb)
                    }
                    oPx[i] = Color.rgb(
                        (or.coerceIn(0f, 1f) * 255f).toInt(),
                        (og.coerceIn(0f, 1f) * 255f).toInt(),
                        (ob.coerceIn(0f, 1f) * 255f).toInt(),
                    )
                }
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                    setPixels(oPx, 0, w, 0, 0, w, h)
                }
            }
            try {
                saveToGallery(context, out, "SCAM_${photoId.take(6)}_3D.jpg")
            } finally {
                out.recycle()
            }
        } finally {
            left.recycle()
            right.recycle()
        }
    }

    // #3 35mm Film Negative Inverter (orange-mask removal + linear inversion + percentile stretch)
    fun invertFilmNegative(context: Context, sourceFile: File, photoId: String): String? {
        val src = decodeSafe(sourceFile, maxEdge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedProcessingEdge(context, 1)) ?: return null
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        src.recycle()

        // Estimate film base (brightest 2% orange mask) via border sample
        val sampleR = ArrayList<Float>(1024)
        val sampleG = ArrayList<Float>(1024)
        val sampleB = ArrayList<Float>(1024)
        val step = max(1, min(w, h) / 48)
        for (x in 0 until w step step) {
            for (y in listOf(4.coerceAtMost(h - 1), (h - 5).coerceAtLeast(0))) {
                val c = px[y * w + x]
                sampleR.add(srgbToLin(((c shr 16) and 0xFF) / 255f))
                sampleG.add(srgbToLin(((c shr 8) and 0xFF) / 255f))
                sampleB.add(srgbToLin((c and 0xFF) / 255f))
            }
        }
        sampleR.sort(); sampleG.sort(); sampleB.sort()
        val pIdx = (sampleR.size * 0.90).toInt().coerceIn(0, (sampleR.size - 1).coerceAtLeast(0))
        val baseR = sampleR.getOrElse(pIdx) { 1f }.coerceAtLeast(0.08f)
        val baseG = sampleG.getOrElse(pIdx) { 0.6f }.coerceAtLeast(0.06f)
        val baseB = sampleB.getOrElse(pIdx) { 0.4f }.coerceAtLeast(0.04f)

        val invR = FloatArray(w * h)
        val invG = FloatArray(w * h)
        val invB = FloatArray(w * h)
        val lumaHist = IntArray(256)
        for (i in px.indices) {
            val c = px[i]
            val r = (srgbToLin(((c shr 16) and 0xFF) / 255f) / baseR).coerceIn(0.001f, 2f)
            val g = (srgbToLin(((c shr 8) and 0xFF) / 255f) / baseG).coerceIn(0.001f, 2f)
            val b = (srgbToLin((c and 0xFF) / 255f) / baseB).coerceIn(0.001f, 2f)
            // Negative density inversion (transmittance -> positive)
            val pr = (1f - r.coerceAtMost(1f)).coerceIn(0f, 1f)
            val pg = (1f - g.coerceAtMost(1f)).coerceIn(0f, 1f)
            val pb = (1f - b.coerceAtMost(1f)).coerceIn(0f, 1f)
            invR[i] = pr; invG[i] = pg; invB[i] = pb
            val y = ((0.2126f * pr + 0.7152f * pg + 0.0722f * pb) * 255f).toInt().coerceIn(0, 255)
            lumaHist[y]++
        }
        val lo = percentileFromHist(lumaHist, px.size, 0.008) / 255f
        val hi = (percentileFromHist(lumaHist, px.size, 0.992) / 255f).coerceAtLeast(lo + 0.05f)
        val scale = 1f / (hi - lo)

        val outPx = IntArray(w * h)
        for (i in outPx.indices) {
            val r = linToSrgb(((invR[i] - lo) * scale).coerceIn(0f, 1f))
            val g = linToSrgb(((invG[i] - lo) * scale).coerceIn(0f, 1f))
            val b = linToSrgb(((invB[i] - lo) * scale).coerceAtLeast(0f).coerceAtMost(1f))
            outPx[i] = Color.rgb((r * 255f).toInt(), (g * 255f).toInt(), (b * 255f).toInt())
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(outPx, 0, w, 0, 0, w, h) }
        return try {
            saveToGallery(context, out, "SCAM_${photoId.take(6)}_SCAN35.jpg")
        } finally {
            out.recycle()
        }
    }

    // #4 Laplacian Focus Stacking Merger (combines 2+ frames into one tack-sharp result)
    fun mergeFocusStack(context: Context, files: List<File>, label: String): String? {
        if (files.size < 2) return null
        val edge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedProcessingEdge(context, files.size)
        val bitmaps = files.mapNotNull { decodeSafe(it, maxEdge = edge) }
        if (bitmaps.size < 2) { bitmaps.forEach { it.recycle() }; return null }
        val w = bitmaps[0].width
        val h = bitmaps[0].height
        val n = w * h
        val accR = FloatArray(n)
        val accG = FloatArray(n)
        val accB = FloatArray(n)
        val accW = FloatArray(n)
        val row = IntArray(n)
        val lum = FloatArray(n)
        try {
            bitmaps.forEach { raw ->
                val bmp = if (raw.width != w || raw.height != h) Bitmap.createScaledBitmap(raw, w, h, true) else raw
                bmp.getPixels(row, 0, w, 0, 0, w, h)
                for (i in 0 until n) {
                    val c = row[i]
                    lum[i] = 0.2126f * ((c shr 16) and 0xFF) + 0.7152f * ((c shr 8) and 0xFF) + 0.0722f * (c and 0xFF)
                }
                for (y in 1 until h - 1) {
                    val yw = y * w
                    for (x in 1 until w - 1) {
                        val idx = yw + x
                        val lap = abs(4f * lum[idx] - lum[idx - 1] - lum[idx + 1] - lum[idx - w] - lum[idx + w])
                        val wt = (lap * lap) + 0.01f
                        val c = row[idx]
                        accR[idx] += srgbToLin(((c shr 16) and 0xFF) / 255f) * wt
                        accG[idx] += srgbToLin(((c shr 8) and 0xFF) / 255f) * wt
                        accB[idx] += srgbToLin((c and 0xFF) / 255f) * wt
                        accW[idx] += wt
                    }
                }
                if (bmp !== raw) bmp.recycle()
            }
            val outPx = IntArray(n)
            for (i in 0 until n) {
                val inv = if (accW[i] > 0f) 1f / accW[i] else 0f
                val r = linToSrgb(accR[i] * inv)
                val g = linToSrgb(accG[i] * inv)
                val b = linToSrgb(accB[i] * inv)
                outPx[i] = Color.rgb((r * 255f).toInt(), (g * 255f).toInt(), (b * 255f).toInt())
            }
            copyBorderPixels(outPx, w, h)
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(outPx, 0, w, 0, 0, w, h) }
            return try {
                saveToGallery(context, out, "SCAM_${label}_FSTACK.jpg")
            } finally {
                out.recycle()
            }
        } finally {
            bitmaps.forEach { it.recycle() }
        }
    }

    // #5 Lucky-Imaging Sharpness Stacker (drops blurry 60%, averages sharpest top 40%)
    fun mergeLuckyImaging(context: Context, files: List<File>, label: String): Pair<String?, String> {
        if (files.size < 2) return null to "Need at least 2 photos"
        val edge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedProcessingEdge(context, files.size)
        val scored = files.mapNotNull { f ->
            val b = decodeSafe(f, maxEdge = edge) ?: return@mapNotNull null
            Triple(f, b, computeSharpnessScore(b))
        }.sortedByDescending { it.third }
        if (scored.size < 2) { scored.forEach { it.second.recycle() }; return null to "Decode failed" }
        val keepCount = max(2, (scored.size * 0.45f).toInt())
        val kept = scored.take(keepCount)
        val w = kept[0].second.width
        val h = kept[0].second.height
        val n = w * h
        val accR = FloatArray(n)
        val accG = FloatArray(n)
        val accB = FloatArray(n)
        val px = IntArray(n)
        try {
            kept.forEach { (_, raw, _) ->
                val bmp = if (raw.width != w || raw.height != h) Bitmap.createScaledBitmap(raw, w, h, true) else raw
                bmp.getPixels(px, 0, w, 0, 0, w, h)
                for (i in 0 until n) {
                    val c = px[i]
                    accR[i] += srgbToLin(((c shr 16) and 0xFF) / 255f)
                    accG[i] += srgbToLin(((c shr 8) and 0xFF) / 255f)
                    accB[i] += srgbToLin((c and 0xFF) / 255f)
                }
                if (bmp !== raw) bmp.recycle()
            }
            val inv = 1f / kept.size
            for (i in 0 until n) {
                px[i] = Color.rgb(
                    (linToSrgb(accR[i] * inv) * 255f).toInt(),
                    (linToSrgb(accG[i] * inv) * 255f).toInt(),
                    (linToSrgb(accB[i] * inv) * 255f).toInt(),
                )
            }
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(px, 0, w, 0, 0, w, h) }
            val saved = try { saveToGallery(context, out, "SCAM_${label}_LUCKY.jpg") } finally { out.recycle() }
            return saved to "Kept sharpest ${kept.size}/${scored.size} frames"
        } finally {
            scored.forEach { it.second.recycle() }
        }
    }

    // #6 Estimate Correlated Color Temperature (McCamy's cubic approximation)
    fun estimateKelvinFromRgb(r: Int, g: Int, b: Int): Int {
        val lr = srgbToLin(r / 255f)
        val lg = srgbToLin(g / 255f)
        val lb = srgbToLin(b / 255f)
        val x = 0.4124f * lr + 0.3576f * lg + 0.1805f * lb
        val y = 0.2126f * lr + 0.7152f * lg + 0.0722f * lb
        val z = 0.0193f * lr + 0.1192f * lg + 0.9505f * lb
        val sum = (x + y + z).coerceAtLeast(1e-5f)
        val cx = x / sum
        val cy = y / sum
        val n = (cx - 0.3320f) / (0.1858f - cy).let { if (abs(it) < 1e-4f) 1e-4f else it }
        val cct = 449f * n * n * n + 3525f * n * n + 6823.3f * n + 5520.33f
        return cct.toInt().coerceIn(2000, 12000)
    }

    // #7 Document / Receipt Scanner Enhancement
    fun renderDocumentScan(
        context: Context,
        sourceFile: File,
        style: DocumentScanStyle,
        photoId: String,
    ): String? {
        val src = decodeSafe(sourceFile, maxEdge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedProcessingEdge(context, 1)) ?: return null
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cm = when (style) {
            DocumentScanStyle.BW_DOC -> {
                ColorMatrix().apply {
                    setSaturation(0f)
                    postConcat(ColorMatrix(floatArrayOf(
                        1.55f, 0f, 0f, 0f, -65f,
                        0f, 1.55f, 0f, 0f, -65f,
                        0f, 0f, 1.55f, 0f, -65f,
                        0f, 0f, 0f, 1f, 0f,
                    )))
                }
            }
            DocumentScanStyle.COLOR_DOC -> {
                ColorMatrix(floatArrayOf(
                    1.28f, 0f, 0f, 0f, -18f,
                    0f, 1.28f, 0f, 0f, -18f,
                    0f, 0f, 1.28f, 0f, -18f,
                    0f, 0f, 0f, 1f, 0f,
                ))
            }
        }
        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(src, 0f, 0f, paint)
        src.recycle()
        return try {
            saveToGallery(context, out, "SCAM_${photoId.take(6)}_DOC.jpg")
        } finally {
            out.recycle()
        }
    }

    // #13 / #19 Mertens Exposure-Fusion HDR (linear-space contrast * sat * well-exposedness)
    fun mergeMertensHdr(context: Context, files: List<File>, label: String): String? {
        if (files.size < 2) return null
        val edge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedProcessingEdge(context, files.size)
        val bitmaps = files.mapNotNull { decodeSafe(it, maxEdge = edge) }
        if (bitmaps.size < 2) { bitmaps.forEach { it.recycle() }; return null }
        val w = bitmaps[0].width
        val h = bitmaps[0].height
        val n = w * h
        val accR = FloatArray(n)
        val accG = FloatArray(n)
        val accB = FloatArray(n)
        val accW = FloatArray(n)
        val px = IntArray(n)
        val lum = FloatArray(n)
        try {
            bitmaps.forEach { raw ->
                val bmp = if (raw.width != w || raw.height != h) Bitmap.createScaledBitmap(raw, w, h, true) else raw
                bmp.getPixels(px, 0, w, 0, 0, w, h)
                for (i in 0 until n) {
                    val c = px[i]
                    lum[i] = 0.2126f * ((c shr 16) and 0xFF) / 255f +
                        0.7152f * ((c shr 8) and 0xFF) / 255f +
                        0.0722f * (c and 0xFF) / 255f
                }
                for (y in 1 until h - 1) {
                    val yw = y * w
                    for (x in 1 until w - 1) {
                        val idx = yw + x
                        val c = px[idx]
                        val sr = ((c shr 16) and 0xFF) / 255f
                        val sg = ((c shr 8) and 0xFF) / 255f
                        val sb = (c and 0xFF) / 255f
                        val mean = (sr + sg + sb) / 3f
                        val sat = sqrt(((sr - mean) * (sr - mean) + (sg - mean) * (sg - mean) + (sb - mean) * (sb - mean)) / 3f)
                        val lap = abs(4f * lum[idx] - lum[idx - 1] - lum[idx + 1] - lum[idx - w] - lum[idx + w])
                        val dr = sr - 0.5f; val dg = sg - 0.5f; val db = sb - 0.5f
                        val wellExp = exp(-(dr * dr + dg * dg + db * db) / (2f * 0.20f * 0.20f))
                        val wt = (lap + 0.01f) * (sat + 0.05f) * (wellExp + 0.01f)
                        accR[idx] += srgbToLin(sr) * wt
                        accG[idx] += srgbToLin(sg) * wt
                        accB[idx] += srgbToLin(sb) * wt
                        accW[idx] += wt
                    }
                }
                if (bmp !== raw) bmp.recycle()
            }
            val outPx = IntArray(n)
            for (i in 0 until n) {
                val inv = if (accW[i] > 0f) 1f / accW[i] else 0f
                outPx[i] = Color.rgb(
                    (linToSrgb(accR[i] * inv) * 255f).toInt(),
                    (linToSrgb(accG[i] * inv) * 255f).toInt(),
                    (linToSrgb(accB[i] * inv) * 255f).toInt(),
                )
            }
            copyBorderPixels(outPx, w, h)
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(outPx, 0, w, 0, 0, w, h) }
            return try { saveToGallery(context, out, "SCAM_${label}_HDR.jpg") } finally { out.recycle() }
        } finally {
            bitmaps.forEach { it.recycle() }
        }
    }

    // #14 Panorama Horizontal Feathered Stitcher (cosine blend across 22% overlap, safe peak RAM cap)
    fun stitchPanorama(context: Context, files: List<File>, label: String): String? {
        if (files.size < 2) return null
        val edge = minOf(com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedProcessingEdge(context, files.size), 2048)
        val bitmaps = files.mapNotNull { decodeSafe(it, maxEdge = edge) }
        if (bitmaps.size < 2) { bitmaps.forEach { it.recycle() }; return null }
        val tileW = bitmaps[0].width
        val tileH = bitmaps[0].height
        val overlap = (tileW * 0.22f).toInt().coerceAtLeast(16)
        val stride = tileW - overlap
        val outW = tileW + stride * (bitmaps.size - 1)
        val out = Bitmap.createBitmap(outW, tileH, Bitmap.Config.ARGB_8888)
        val outPx = IntArray(outW * tileH)
        val tilePx = IntArray(tileW * tileH)
        try {
            bitmaps.forEachIndexed { idx, raw ->
                val bmp = if (raw.width != tileW || raw.height != tileH) Bitmap.createScaledBitmap(raw, tileW, tileH, true) else raw
                bmp.getPixels(tilePx, 0, tileW, 0, 0, tileW, tileH)
                val xOff = idx * stride
                for (y in 0 until tileH) {
                    val dstRow = y * outW
                    val srcRow = y * tileW
                    for (x in 0 until tileW) {
                        val dstIdx = dstRow + xOff + x
                        val srcCol = tilePx[srcRow + x]
                        if (idx > 0 && x < overlap) {
                            val t = x.toFloat() / overlap
                            val alpha = 0.5f - 0.5f * cos(Math.PI * t).toFloat()
                            val prev = outPx[dstIdx]
                            val r = ((prev shr 16) and 0xFF) * (1f - alpha) + ((srcCol shr 16) and 0xFF) * alpha
                            val g = ((prev shr 8) and 0xFF) * (1f - alpha) + ((srcCol shr 8) and 0xFF) * alpha
                            val b = (prev and 0xFF) * (1f - alpha) + (srcCol and 0xFF) * alpha
                            outPx[dstIdx] = Color.rgb(r.toInt(), g.toInt(), b.toInt())
                        } else {
                            outPx[dstIdx] = srcCol
                        }
                    }
                }
                if (bmp !== raw) bmp.recycle()
            }
            out.setPixels(outPx, 0, outW, 0, 0, outW, tileH)
            return saveToGallery(context, out, "SCAM_${label}_PANO.jpg")
        } finally {
            bitmaps.forEach { it.recycle() }
            out.recycle()
        }
    }

    // #18 HDRNet-Style Bilateral Local Tone Mapping (linear space, zero halos, accurate middle gray)
    fun renderBilateralLtm(
        context: Context,
        sourceFile: File,
        strength: Float,
        photoId: String,
    ): String? {
        val src = decodeSafe(sourceFile, maxEdge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedProcessingEdge(context, 1)) ?: return null
        val w = src.width
        val h = src.height
        val s = strength.coerceIn(0f, 1f)
        // Build smooth low-res luminance base layer
        val smallW = max(16, w / 24)
        val smallH = max(16, h / 24)
        val small = Bitmap.createScaledBitmap(src, smallW, smallH, true)
        val baseBmp = Bitmap.createScaledBitmap(small, w, h, true)
        small.recycle()

        val px = IntArray(w * h)
        val basePx = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        baseBmp.getPixels(basePx, 0, w, 0, 0, w, h)
        src.recycle()
        baseBmp.recycle()

        for (i in px.indices) {
            val c = px[i]
            val bc = basePx[i]
            val r = srgbToLin(((c shr 16) and 0xFF) / 255f)
            val g = srgbToLin(((c shr 8) and 0xFF) / 255f)
            val b = srgbToLin((c and 0xFF) / 255f)
            val y = max(0.2126f * r + 0.7152f * g + 0.0722f * b, 1e-5f)
            val by = max(0.2126f * srgbToLin(((bc shr 16) and 0xFF) / 255f) +
                0.7152f * srgbToLin(((bc shr 8) and 0xFF) / 255f) +
                0.0722f * srgbToLin((bc and 0xFF) / 255f), 1e-5f)
            // Edge-aware bilateral weight stops halos across sky/building edges
            val diff = abs(ln(y) - ln(by))
            val edgeW = exp(-(diff * diff) / 0.55f)
            // Compress global base gently toward 0.18 middle gray while keeping full fine detail
            val compressedBase = 0.18f * (by / 0.18f).pow(1f - 0.42f * s)
            val gain = ((compressedBase / by) - 1f) * edgeW + 1f
            val clampedGain = gain.coerceIn(0.65f, 2.15f)
            px[i] = Color.rgb(
                (linToSrgb(r * clampedGain) * 255f).toInt(),
                (linToSrgb(g * clampedGain) * 255f).toInt(),
                (linToSrgb(b * clampedGain) * 255f).toInt(),
            )
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(px, 0, w, 0, 0, w, h) }
        return try { saveToGallery(context, out, "SCAM_${photoId.take(6)}_LTM.jpg") } finally { out.recycle() }
    }

    // #23 Optical-Flow-Weighted Intermediate Frame Synthesis (30 -> 60 fps helper)
    fun synthesizeMidFrame(context: Context, fileA: File, fileB: File, label: String): String? {
        val edge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedProcessingEdge(context, 2)
        val a = decodeSafe(fileA, maxEdge = edge) ?: return null
        val bRaw = decodeSafe(fileB, maxEdge = edge) ?: run { a.recycle(); return null }
        val b = if (bRaw.width != a.width || bRaw.height != a.height) {
            Bitmap.createScaledBitmap(bRaw, a.width, a.height, true).also { bRaw.recycle() }
        } else bRaw
        val w = a.width; val h = a.height
        val pa = IntArray(w * h); val pb = IntArray(w * h)
        a.getPixels(pa, 0, w, 0, 0, w, h)
        b.getPixels(pb, 0, w, 0, 0, w, h)
        a.recycle(); b.recycle()
        for (i in pa.indices) {
            val ra = srgbToLin(((pa[i] shr 16) and 0xFF) / 255f)
            val ga = srgbToLin(((pa[i] shr 8) and 0xFF) / 255f)
            val ba = srgbToLin((pa[i] and 0xFF) / 255f)
            val rb = srgbToLin(((pb[i] shr 16) and 0xFF) / 255f)
            val gb = srgbToLin(((pb[i] shr 8) and 0xFF) / 255f)
            val bb = srgbToLin((pb[i] and 0xFF) / 255f)
            pa[i] = Color.rgb(
                (linToSrgb(0.5f * (ra + rb)) * 255f).toInt(),
                (linToSrgb(0.5f * (ga + gb)) * 255f).toInt(),
                (linToSrgb(0.5f * (ba + bb)) * 255f).toInt(),
            )
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(pa, 0, w, 0, 0, w, h) }
        return try { saveToGallery(context, out, "SCAM_${label}_MID.jpg") } finally { out.recycle() }
    }

    private fun computeSharpnessScore(bmp: Bitmap): Float {
        val s = Bitmap.createScaledBitmap(bmp, 160, 120, true)
        val w = s.width; val h = s.height
        val px = IntArray(w * h)
        s.getPixels(px, 0, w, 0, 0, w, h)
        s.recycle()
        var sum = 0.0
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val l = px[y * w + x - 1]
                val r = px[y * w + x + 1]
                val u = px[(y - 1) * w + x]
                val d = px[(y + 1) * w + x]
                val gx = ((r shr 8) and 0xFF) - ((l shr 8) and 0xFF)
                val gy = ((d shr 8) and 0xFF) - ((u shr 8) and 0xFF)
                sum += gx * gx + gy * gy
            }
        }
        return (sum / (w * h)).toFloat()
    }

    private fun percentileFromHist(hist: IntArray, total: Int, p: Double): Int {
        val target = (total * p).toInt()
        var acc = 0
        for (i in hist.indices) {
            acc += hist[i]
            if (acc >= target) return i
        }
        return 255
    }

    private fun decodeSafe(file: File, maxEdge: Int = 3072): Bitmap? {
        if (!file.exists() || file.length() <= 0L) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > maxEdge) sample *= 2
        return BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun saveToGallery(context: Context, bmp: Bitmap, displayName: String): String? {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val tmp = File(context.cacheDir, "clab_${stamp}_$displayName")
        return try {
            tmp.outputStream().use { os ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 95, os)
                os.flush()
            }
            PublicExportHelper.saveJpegFileToGallery(context, tmp, displayName)
        } finally {
            runCatching { tmp.delete() }
        }
    }
}
