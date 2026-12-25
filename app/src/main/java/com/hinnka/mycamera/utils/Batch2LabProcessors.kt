package com.hinnka.mycamera.utils

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class CreativeFilmEmulation(val label: String) {
    TEAL_ORANGE("Teal & Orange"),
    CROSS_PROCESS("Cross-Process"),
    INFRARED("Infrared B&W/Red"),
    CINEMA_FADE("Cinema Fade"),
    ;
    fun next(): CreativeFilmEmulation = entries[(ordinal + 1) % entries.size]
}

/**
 * Zero-download, universal offline Batch 2 studio processors:
 * 1. Creative Film Emulations (Teal & Orange, Cross-Process, Infrared, Cinema Fade)
 * 2. Star-Trail Multi-Frame Max-Stack Generator
 * 3. Custom Film Recipe Export / Import (Clipboard share code)
 * 4. Offline Photography Coach & Setting Explainer
 * 5. Adaptive Shadow Noise Profile Estimator
 * 6. Composition Balance & Negative-Space Score
 * 7. Portrait Skin-Tone Protection & Eye-Pop Polish
 * 8. Food Warmth & Texture Booster
 * 9. Gallery Duplicate & Blurry Photo Finder
 */
object Batch2LabProcessors {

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

    /** #1 Infrared, Cross-Process, Teal-Orange, and Cinema Fade film emulations. */
    fun applyFilmEmulation(
        context: Context,
        source: Bitmap,
        style: CreativeFilmEmulation,
    ): String? = transformAndSave(context, source, "scam_${style.name.lowercase(Locale.US)}") { px, _, _ ->
        IntArray(px.size) { i ->
            val c = px[i]
            val r = ((c shr 16) and 0xFF) / 255f
            val g = ((c shr 8) and 0xFF) / 255f
            val b = (c and 0xFF) / 255f
            val y = 0.2126f * r + 0.7152f * g + 0.0722f * b
            when (style) {
                CreativeFilmEmulation.TEAL_ORANGE -> {
                    val shW = (1f - y).coerceIn(0f, 1f)
                    val hiW = y.coerceIn(0f, 1f)
                    pack(
                        r * (0.94f + 0.16f * hiW) - 0.05f * shW,
                        g * (0.98f + 0.05f * shW),
                        b * (0.90f + 0.22f * shW) - 0.07f * hiW,
                    )
                }
                CreativeFilmEmulation.CROSS_PROCESS -> {
                    val rr = (r * r * (3f - 2f * r)) * 1.06f
                    val gg = g * 1.04f + 0.03f * (1f - g)
                    val bb = b * 0.88f + 0.10f * (1f - y)
                    pack(rr, gg, bb)
                }
                CreativeFilmEmulation.INFRARED -> {
                    // Classic Wood-effect false-color infrared: bright foliage, deep dark sky
                    val ir = (r * 0.65f + g * 0.55f - b * 0.22f).coerceIn(0f, 1f)
                    val glow = ir * ir * (3f - 2f * ir)
                    pack(glow * 1.08f, glow * 0.94f, glow * 0.90f)
                }
                CreativeFilmEmulation.CINEMA_FADE -> {
                    pack(
                        0.06f + r * 0.86f,
                        0.06f + g * 0.86f,
                        0.08f + b * 0.84f,
                    )
                }
            }
        }
    }

    /** #2 Star-Trail Multi-Frame Max-Stack Generator (composites brightest star streaks cleanly). */
    fun buildStarTrailStack(context: Context, frames: List<Bitmap>): String? {
        val valid = frames.filter { !it.isRecycled && it.width > 0 && it.height > 0 }
        if (valid.isEmpty()) return null
        val w = valid[0].width
        val h = valid[0].height
        val accum = IntArray(w * h)
        val tmp = IntArray(w * h)
        valid[0].getPixels(accum, 0, w, 0, 0, w, h)
        for (idx in 1 until valid.size) {
            val f = valid[idx]
            val src = if (f.width != w || f.height != h) Bitmap.createScaledBitmap(f, w, h, true) else f
            src.getPixels(tmp, 0, w, 0, 0, w, h)
            if (src !== f && !src.isRecycled) src.recycle()
            for (i in accum.indices) {
                val a = accum[i]; val b = tmp[i]
                val r = max((a shr 16) and 0xFF, (b shr 16) and 0xFF)
                val g = max((a shr 8) and 0xFF, (b shr 8) and 0xFF)
                val bl = max(a and 0xFF, b and 0xFF)
                accum[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(accum, 0, w, 0, 0, w, h)
        return try {
            saveJpeg(context, out, "scam_star_trails")
        } finally {
            if (!out.isRecycled) out.recycle()
        }
    }

    /** #3 Custom Film Recipe Share Code Export to Clipboard. */
    fun exportRecipeToClipboard(context: Context, engineName: String): String {
        val u = UniversalEngineFxStore.state.value
        val code = buildString {
            append("SCAM_RECIPE|eng=").append(engineName)
            append("|apo=").append(if (u.apoFringeClean) 1 else 0)
            append("|tel=").append(if (u.telescopeAuto3x) 1 else 0)
            append("|hm=").append(if (u.hypermicroPolish) 1 else 0)
            append("|exp=").append(if (u.exposureRescue) 1 else 0)
            append("|deg=").append(if (u.reflectionReducer) 1 else 0)
            append("|bal=").append(if (u.adaptiveSceneBalance) 1 else 0)
            append("|hal=").append(if (u.halationBloom) 1 else 0)
            append("|hdf=").append(if (u.hdfBlackMist) 1 else 0)
            append("|ana=").append(if (u.anamorphicStreaks) 1 else 0)
            append("|at=").append(u.anamorphicTint.name)
            append("|gr=").append(if (u.organicGrain) 1 else 0)
            append("|gt=").append(u.grainTier.name)
            append("|moi=").append(if (u.colorMoireReduction) 1 else 0)
            append("|xp=").append(if (u.xpan65x24Crop) 1 else 0)
        }
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("Scam Film Recipe", code))
        }
        return "Recipe copied ($engineName)"
    }

    /** #3 Custom Film Recipe Import from Clipboard. Returns imported engine name or null. */
    fun importRecipeFromClipboard(context: Context): Pair<String, String?> {
        val text = runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
        }.getOrNull()?.trim().orEmpty()
        if (!text.startsWith("SCAM_RECIPE|")) return "No SCAM_RECIPE found in clipboard" to null
        val map = text.removePrefix("SCAM_RECIPE|").split("|").mapNotNull {
            val idx = it.indexOf('=')
            if (idx > 0) it.substring(0, idx) to it.substring(idx + 1) else null
        }.toMap()
        UniversalEngineFxStore.update { cur ->
            cur.copy(
                apoFringeClean = map["apo"] == "1",
                telescopeAuto3x = map["tel"] == "1",
                hypermicroPolish = map["hm"] == "1",
                exposureRescue = map["exp"] == "1",
                reflectionReducer = map["deg"] == "1",
                adaptiveSceneBalance = map["bal"] == "1",
                halationBloom = map["hal"] == "1",
                hdfBlackMist = map["hdf"] == "1",
                anamorphicStreaks = map["ana"] == "1",
                anamorphicTint = map["at"]?.let { n -> runCatching { AnamorphicTint.valueOf(n) }.getOrNull() } ?: cur.anamorphicTint,
                organicGrain = map["gr"] == "1",
                grainTier = map["gt"]?.let { n -> runCatching { GrainTier.valueOf(n) }.getOrNull() } ?: cur.grainTier,
                colorMoireReduction = map["moi"] == "1",
                xpan65x24Crop = map["xp"] == "1",
            )
        }
        val eng = map["eng"]
        return "Recipe imported (${eng ?: "current engine"})" to eng
    }

    /** #4 Offline Photography Coach & Setting Explainer. */
    fun buildOfflineCoachTip(modeName: String, zoomRatio: Float, evSteps: Int): String = when {
        modeName.contains("NIGHT", ignoreCase = true) ->
            "Night tip: Brace phone steady, lower EV -1 if neon signs clip, try Sky-Glow Cut for dark skies."
        modeName.contains("VIDEO", ignoreCase = true) ->
            "Video tip: Use 180° shutter angle in Cinema Pro for natural motion blur & enable Horizon Guide."
        zoomRatio >= 3f ->
            "Zoom tip (${String.format(Locale.US, "%.1fx", zoomRatio)}): Turn ON Auto AI Telescope (≥3x) + APO Fringe Cleaner."
        evSteps <= -2 ->
            "Low EV (${evSteps}): Great for preserving skies & stage lights; lift shadows cleanly with Exposure Rescue."
        evSteps >= 2 ->
            "High EV (+${evSteps}): Watch highlight clipping in Smart Lab → Clipping Predictor."
        else ->
            "Balanced shot: Try Golden Ratio guide + tap to lock AF on your main subject."
    }

    /** #5 Adaptive Shadow Noise Profile Estimator. */
    fun estimateShadowNoise(bmp: Bitmap): String {
        if (bmp.isRecycled || bmp.width < 16 || bmp.height < 16) return "Preview unavailable"
        val w = bmp.width
        val h = bmp.height
        val step = max(2, min(w, h) / 64)
        var sum = 0.0; var sumSq = 0.0; var cnt = 0
        var y = step
        while (y < h - step) {
            var x = step
            while (x < w - step) {
                val c = luma(bmp.getPixel(x, y))
                if (c < 0.25f) {
                    val d = (c - luma(bmp.getPixel(x + step, y))).toDouble()
                    sum += abs(d)
                    sumSq += d * d
                    cnt++
                }
                x += step
            }
            y += step
        }
        if (cnt < 10) return "Bright scene — minimal shadow noise"
        val std = sqrt((sumSq / cnt).coerceAtLeast(0.0))
        val level = when {
            std < 0.020 -> "Clean (Low noise)"
            std < 0.042 -> "Moderate — fine grain ok"
            std < 0.070 -> "High — lower ISO / use Night Stack"
            else -> "Heavy — brace & use Astro/DarkIR"
        }
        return String.format(Locale.US, "Shadow σ=%.3f • %s", std, level)
    }

    /** #6 Composition Balance & Negative-Space Score. */
    fun analyzeCompositionBalance(bmp: Bitmap): String {
        if (bmp.isRecycled || bmp.width < 16 || bmp.height < 16) return "Preview unavailable"
        val w = bmp.width
        val h = bmp.height
        val step = max(2, min(w, h) / 48)
        var leftEdge = 0.0; var rightEdge = 0.0; var quiet = 0; var total = 0
        var y = step
        while (y < h - step) {
            var x = step
            while (x < w - step) {
                val c = luma(bmp.getPixel(x, y))
                val g = abs(luma(bmp.getPixel(x + step, y)) - c) + abs(luma(bmp.getPixel(x, y + step)) - c)
                if (x < w / 2) leftEdge += g else rightEdge += g
                if (g < 0.03f) quiet++
                total++
                x += step
            }
            y += step
        }
        if (total == 0) return "No samples"
        val sumE = (leftEdge + rightEdge).coerceAtLeast(1e-4)
        val balance = (100.0 - (abs(leftEdge - rightEdge) / sumE) * 100.0).toInt().coerceIn(0, 100)
        val negSpace = (quiet * 100) / total
        return "Balance $balance/100 • Negative space $negSpace%"
    }

    /** #7 Portrait Skin-Tone Protection & Eye-Pop Polish. */
    fun applyPortraitPolish(context: Context, source: Bitmap): String? =
        transformAndSave(context, source, "scam_portrait_polish") { px, w, h ->
            val out = IntArray(px.size)
            for (y in 0 until h) {
                val ym = max(0, y - 1) * w; val row = y * w; val yp = min(h - 1, y + 1) * w
                for (x in 0 until w) {
                    val xm = max(0, x - 1); val xp = min(w - 1, x + 1)
                    val c = px[row + x]
                    var r = ((c shr 16) and 0xFF) / 255f
                    var g = ((c shr 8) and 0xFF) / 255f
                    var b = (c and 0xFF) / 255f
                    val isSkin = r > g && g > b && (r - b) > 0.08f && r > 0.25f
                    if (isSkin) {
                        // Soft natural warm sheen keeping skin texture intact
                        r = (r * 1.03f).coerceIn(0f, 1f)
                        g = (g * 1.015f).coerceIn(0f, 1f)
                        b = (b * 0.985f).coerceIn(0f, 1f)
                    } else {
                        // Subtle crisp detail pop on eyes, hair & catchlights
                        val avg = (luma(px[ym + x]) + luma(px[yp + x]) + luma(px[row + xm]) + luma(px[row + xp])) * 0.25f
                        val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                        val d = (lum - avg) * 0.55f
                        r += d; g += d; b += d
                    }
                    out[row + x] = pack(r, g, b)
                }
            }
            out
        }

    /** #8 Food Warmth & Texture Booster (appetizing warmth, clarity & rich chroma). */
    fun applyFoodBoost(context: Context, source: Bitmap): String? =
        transformAndSave(context, source, "scam_food_boost") { px, w, h ->
            val out = IntArray(px.size)
            for (y in 0 until h) {
                val ym = max(0, y - 1) * w; val row = y * w; val yp = min(h - 1, y + 1) * w
                for (x in 0 until w) {
                    val xm = max(0, x - 1); val xp = min(w - 1, x + 1)
                    val c = px[row + x]
                    var r = ((c shr 16) and 0xFF) / 255f
                    var g = ((c shr 8) and 0xFF) / 255f
                    var b = (c and 0xFF) / 255f
                    val avg = (luma(px[ym + x]) + luma(px[yp + x]) + luma(px[row + xm]) + luma(px[row + xp])) * 0.25f
                    val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    val micro = (lum - avg) * 0.42f
                    r = (r * 1.07f + micro)
                    g = (g * 1.02f + micro)
                    b = (b * 0.93f + micro)
                    val nl = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    out[row + x] = pack(
                        nl + (r - nl) * 1.18f,
                        nl + (g - nl) * 1.18f,
                        nl + (b - nl) * 1.18f,
                    )
                }
            }
            out
        }

    /** #9 Gallery Duplicate & Blurry Photo Finder (MediaStore-safe across Android 10–16 scoped storage). */
    fun scanGalleryDuplicatesAndBlurry(context: Context): String {
        val uris = mutableListOf<Pair<String, android.net.Uri>>()
        runCatching {
            val resolver = context.contentResolver
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
            )
            val selection = "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
            val args = arrayOf("DCIM/Scam%")
            val sortOrder = "${MediaStore.Images.Media.DATE_MODIFIED} DESC"
            resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                args,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                while (cursor.moveToNext() && uris.size < 24) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: "img_$id.jpg"
                    val uri = android.content.ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        id,
                    )
                    uris.add(name to uri)
                }
            }
        }
        if (uris.isEmpty()) return "No photos found in DCIM/Scam (grant media permission if needed)"

        val hashes = mutableListOf<Pair<String, Long>>()
        var blurryCount = 0
        var dupCount = 0
        val opts = BitmapFactory.Options().apply { inSampleSize = 16 }
        for ((name, uri) in uris) {
            val bmp = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            }.getOrNull() ?: continue
            try {
                if (FlagshipFxProcessors.scoreSharpness(bmp) < 0.010) blurryCount++
                val tiny = Bitmap.createScaledBitmap(bmp, 8, 8, true)
                var avg = 0f
                val lumas = FloatArray(64)
                for (y in 0 until 8) {
                    for (x in 0 until 8) {
                        val v = luma(tiny.getPixel(x, y))
                        lumas[y * 8 + x] = v
                        avg += v
                    }
                }
                if (tiny !== bmp && !tiny.isRecycled) tiny.recycle()
                avg /= 64f
                var bits = 0L
                for (i in 0 until 64) {
                    if (lumas[i] >= avg) bits = bits or (1L shl i)
                }
                val isDup = hashes.any { (_, h) -> java.lang.Long.bitCount(h xor bits) <= 5 }
                if (isDup) dupCount++
                hashes.add(name to bits)
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
        return "Scanned ${uris.size} photos • $dupCount similar • $blurryCount soft/blurry"
    }
}
