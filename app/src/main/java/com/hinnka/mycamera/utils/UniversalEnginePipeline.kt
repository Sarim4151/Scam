package com.hinnka.mycamera.utils

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Universal optical/color/texture finishes applied cleanly after ANY rendering engine during
 * normal shutter capture. All toggles default to OFF so existing engines and photos remain
 * 100% untouched unless the user enables a finish.
 */
data class UniversalEngineFxState(
    val apoFringeClean: Boolean = false,
    val telescopeAuto3x: Boolean = false,
    val hypermicroPolish: Boolean = false,
    val exposureRescue: Boolean = false,
    val reflectionReducer: Boolean = false,
    val adaptiveSceneBalance: Boolean = false,
    val halationBloom: Boolean = false,
    val hdfBlackMist: Boolean = false,
    val anamorphicStreaks: Boolean = false,
    val anamorphicTint: AnamorphicTint = AnamorphicTint.BLUE,
    val organicGrain: Boolean = false,
    val grainTier: GrainTier = GrainTier.FINE,
    val colorMoireReduction: Boolean = false,
    val subjectDetailBoost: Boolean = false,
    val xpan65x24Crop: Boolean = false,
) {
    fun hasAnyActive(zoomRatio: Float): Boolean =
        apoFringeClean ||
            (telescopeAuto3x && zoomRatio >= 3f) ||
            hypermicroPolish ||
            exposureRescue ||
            reflectionReducer ||
            adaptiveSceneBalance ||
            halationBloom ||
            hdfBlackMist ||
            anamorphicStreaks ||
            organicGrain ||
            colorMoireReduction ||
            subjectDetailBoost ||
            xpan65x24Crop
}

object UniversalEngineFxStore {
    private const val PREFS_NAME = "universal_engine_fx_prefs"
    @Volatile
    private var prefs: android.content.SharedPreferences? = null
    @Volatile
    private var loaded = false

    private val _state = MutableStateFlow(UniversalEngineFxState())
    val state: StateFlow<UniversalEngineFxState> = _state.asStateFlow()

    fun ensureLoaded(context: android.content.Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
            prefs = sp
            val tintName = sp.getString("anamorphic_tint", AnamorphicTint.BLUE.name)
            val tint = AnamorphicTint.entries.firstOrNull { it.name == tintName } ?: AnamorphicTint.BLUE
            val grainName = sp.getString("grain_tier", GrainTier.FINE.name)
            val grain = GrainTier.entries.firstOrNull { it.name == grainName } ?: GrainTier.FINE
            _state.value = UniversalEngineFxState(
                apoFringeClean = sp.getBoolean("apo_fringe_clean", false),
                telescopeAuto3x = sp.getBoolean("telescope_auto_3x", false),
                hypermicroPolish = sp.getBoolean("hypermicro_polish", false),
                exposureRescue = sp.getBoolean("exposure_rescue", false),
                reflectionReducer = sp.getBoolean("reflection_reducer", false),
                adaptiveSceneBalance = sp.getBoolean("adaptive_scene_balance", false),
                halationBloom = sp.getBoolean("halation_bloom", false),
                hdfBlackMist = sp.getBoolean("hdf_black_mist", false),
                anamorphicStreaks = sp.getBoolean("anamorphic_streaks", false),
                anamorphicTint = tint,
                organicGrain = sp.getBoolean("organic_grain", false),
                grainTier = grain,
                colorMoireReduction = sp.getBoolean("color_moire_reduction", false),
                subjectDetailBoost = sp.getBoolean("subject_detail_boost", false),
                xpan65x24Crop = sp.getBoolean("xpan_65x24_crop", false),
            )
            loaded = true
        }
    }

    fun update(transform: (UniversalEngineFxState) -> UniversalEngineFxState) {
        val next = transform(_state.value)
        _state.value = next
        prefs?.edit()
            ?.putBoolean("apo_fringe_clean", next.apoFringeClean)
            ?.putBoolean("telescope_auto_3x", next.telescopeAuto3x)
            ?.putBoolean("hypermicro_polish", next.hypermicroPolish)
            ?.putBoolean("exposure_rescue", next.exposureRescue)
            ?.putBoolean("reflection_reducer", next.reflectionReducer)
            ?.putBoolean("adaptive_scene_balance", next.adaptiveSceneBalance)
            ?.putBoolean("halation_bloom", next.halationBloom)
            ?.putBoolean("hdf_black_mist", next.hdfBlackMist)
            ?.putBoolean("anamorphic_streaks", next.anamorphicStreaks)
            ?.putString("anamorphic_tint", next.anamorphicTint.name)
            ?.putBoolean("organic_grain", next.organicGrain)
            ?.putString("grain_tier", next.grainTier.name)
            ?.putBoolean("color_moire_reduction", next.colorMoireReduction)
            ?.putBoolean("subject_detail_boost", next.subjectDetailBoost)
            ?.putBoolean("xpan_65x24_crop", next.xpan65x24Crop)
            ?.apply()
    }
}

/**
 * Single-decode, single-reencode, EXIF-preserving processor so enabling multiple universal
 * finishes never compounds JPEG compression loss and never breaks any rendering engine's color.
 */
object UniversalEnginePipeline {

    private val PRESERVED_EXIF_TAGS = listOf(
        ExifInterface.TAG_ORIENTATION,
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
        ExifInterface.TAG_WHITE_BALANCE,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
    )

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

    private val rowWorkers: Int by lazy {
        Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
    }

    private val rowExecutor: java.util.concurrent.ExecutorService by lazy {
        val nextId = java.util.concurrent.atomic.AtomicInteger(1)
        java.util.concurrent.Executors.newFixedThreadPool(rowWorkers) { r ->
            Thread(r, "ScamFxRow-${nextId.getAndIncrement()}").apply { isDaemon = true }
        }
    }

    private fun parallelRows(fromY: Int, untilY: Int, block: (yStart: Int, yEnd: Int) -> Unit) {
        val total = untilY - fromY
        if (total <= 0) return
        val workers = rowWorkers
        if (total < 64 || workers <= 1) {
            block(fromY, untilY)
            return
        }
        val rowsPerWorker = (total + workers - 1) / workers
        val latch = java.util.concurrent.CountDownLatch(workers)
        val firstErr = java.util.concurrent.atomic.AtomicReference<Throwable?>(null)
        for (workerIdx in 0 until workers) {
            val yStart = fromY + workerIdx * rowsPerWorker
            val yEnd = min(untilY, yStart + rowsPerWorker)
            if (yStart >= yEnd) {
                latch.countDown()
                continue
            }
            try {
                rowExecutor.execute {
                    try {
                        if (firstErr.get() == null) block(yStart, yEnd)
                    } catch (t: Throwable) {
                        firstErr.compareAndSet(null, t)
                    } finally {
                        latch.countDown()
                    }
                }
            } catch (t: Throwable) {
                firstErr.compareAndSet(null, t)
                latch.countDown()
            }
        }
        latch.await()
        firstErr.get()?.let { throw it }
    }

    private fun boxBlurFloat(src: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        val r = radius.coerceIn(1, 20)
        com.hinnka.mycamera.nativebridge.RustImageEngine.boxBlurFloat(src, w, h, r)?.let { return it }
        val tmp = FloatArray(src.size)
        val dst = FloatArray(src.size)
        parallelRows(0, h) { yStart, yEnd ->
            for (y in yStart until yEnd) {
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
        }
        parallelRows(0, w) { xStart, xEnd ->
            for (x in xStart until xEnd) {
                var sum = 0f
                var count = 0
                for (y in 0 until min(h, r)) { sum += tmp[y * w + x]; count++ }
                for (y in 0 until h) {
                    if (y + r < h) { sum += tmp[(y + r) * w + x]; count++ }
                    if (y - r - 1 >= 0) { sum -= tmp[(y - r - 1) * w + x]; count-- }
                    dst[y * w + x] = if (count > 0) sum / count else 0f
                }
            }
        }
        return dst
    }

    private fun hashNoise(x: Int, y: Int, seed: Int): Float {
        var n = x * 374761393 + y * 668265263 + seed * 1442695041
        n = (n xor (n ushr 13)) * 1274126177
        n = n xor (n ushr 16)
        return ((n and 0x7FFFFF).toFloat() / 0x3FFFFF.toFloat()) - 1f
    }

    /**
     * Applies enabled universal finishes in-place to [photoFile] with a single decode/encode cycle
     * and preserves EXIF metadata. Returns true if the file was updated.
     */
    fun applyToPhotoFileInPlace(
        photoFile: File,
        jpegQuality: Int,
        zoomRatio: Float,
        cfg: UniversalEngineFxState = UniversalEngineFxStore.state.value,
        subjectMask: FloatArray? = null,
        subjectMaskW: Int = 0,
        subjectMaskH: Int = 0,
    ): Boolean {
        if (!cfg.hasAnyActive(zoomRatio)) return false
        if (!photoFile.exists() || photoFile.length() == 0L) return false

        val srcExif = runCatching { ExifInterface(photoFile.absolutePath) }.getOrNull()
        val orientation = srcExif?.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        ) ?: ExifInterface.ORIENTATION_NORMAL
        val isRotated90or270 = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            orientation == ExifInterface.ORIENTATION_ROTATE_270

        // Guard against OOM on 48MP/50MP+ photos by computing a safe inSampleSize from heap budget
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(photoFile.absolutePath, boundsOpts)
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) return false
        val maxHeap = Runtime.getRuntime().maxMemory().coerceAtLeast(128L * 1024L * 1024L)
        val freeHeap = (maxHeap - (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()))
            .coerceAtLeast(32L * 1024L * 1024L)
        // Reserve room for Bitmap/IntArray + optional scratch IntArray (~28 bytes/px since decoded is recycled early)
        val safeMaxPixels = (freeHeap / 28L).coerceIn(1_500_000L, 32_000_000L)
        var sample = 1
        while ((rawW.toLong() / sample) * (rawH.toLong() / sample) > safeMaxPixels && sample < 8) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(photoFile.absolutePath, decodeOpts) ?: return false
        var w = decoded.width
        var h = decoded.height
        if (w <= 0 || h <= 0) {
            if (!decoded.isRecycled) decoded.recycle()
            return false
        }
        var px = IntArray(w * h)
        decoded.getPixels(px, 0, w, 0, 0, w, h)
        if (!decoded.isRecycled) decoded.recycle()

        // 1. Exposure Rescue (non-destructive highlight pull + shadow lift keeping hue ratio)
        if (cfg.exposureRescue) {
            parallelRows(0, h) { yStart, yEnd ->
                for (y in yStart until yEnd) {
                    val row = y * w
                    for (x in 0 until w) {
                        val c = px[row + x]
                        val r = ((c shr 16) and 0xFF) / 255f
                        val g = ((c shr 8) and 0xFF) / 255f
                        val b = (c and 0xFF) / 255f
                        val yL = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceAtLeast(1e-4f)
                        val lift = (1f - (yL / 0.40f).coerceIn(0f, 1f)).pow(2f) * 0.20f
                        val pull = (((yL - 0.66f) / 0.34f).coerceIn(0f, 1f)).pow(1.6f) * 0.12f
                        val sc = ((yL + lift - pull) / yL).coerceIn(0.75f, 1.85f)
                        px[row + x] = pack(r * sc, g * sc, b * sc)
                    }
                }
            }
        }

        // 2. Reflection Reducer (2nd-percentile glare veil removal robust against single black pixels)
        if (cfg.reflectionReducer) {
            val step = max(1, px.size / 1024)
            val samples = FloatArray((px.size / step) + 2)
            var sCount = 0
            var idx = 0
            while (idx < px.size) {
                if (sCount < samples.size) samples[sCount++] = luma(px[idx])
                idx += step
            }
            val minY = if (sCount > 0) {
                samples.sort(0, sCount)
                samples[(sCount * 0.02f).toInt().coerceIn(0, sCount - 1)]
            } else 0f
            val veil = (minY * 0.65f).coerceIn(0f, 0.14f)
            val sc = (1f / (1f - veil)).coerceIn(1f, 1.18f)
            parallelRows(0, h) { yStart, yEnd ->
                for (y in yStart until yEnd) {
                    val row = y * w
                    for (x in 0 until w) {
                        val c = px[row + x]
                        var r = ((((c shr 16) and 0xFF) / 255f) - veil) * sc
                        var g = ((((c shr 8) and 0xFF) / 255f) - veil) * sc
                        var b = (((c and 0xFF) / 255f) - veil) * sc
                        val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                        r = lum + (r - lum) * 1.08f
                        g = lum + (g - lum) * 1.08f
                        b = lum + (b - lum) * 1.08f
                        px[row + x] = pack(r, g, b)
                    }
                }
            }
        }

        // 3. Adaptive Scene Balance (subtle counterbalance against extreme color casts)
        if (cfg.adaptiveSceneBalance) {
            var sr = 0.0; var sb = 0.0
            val step = max(1, px.size / 4096)
            var cnt = 0
            var idx = 0
            while (idx < px.size) {
                val c = px[idx]
                sr += ((c shr 16) and 0xFF) / 255.0
                sb += (c and 0xFF) / 255.0
                cnt++
                idx += step
            }
            if (cnt > 0) {
                val cast = ((sr - sb) / cnt).toFloat()
                val rg = (1f - cast * 0.16f).coerceIn(0.94f, 1.06f)
                val bg = (1f + cast * 0.16f).coerceIn(0.94f, 1.06f)
                parallelRows(0, h) { yStart, yEnd ->
                    for (y in yStart until yEnd) {
                        val row = y * w
                        for (x in 0 until w) {
                            val c = px[row + x]
                            px[row + x] = pack(
                                (((c shr 16) and 0xFF) / 255f) * rg,
                                ((c shr 8) and 0xFF) / 255f,
                                ((c and 0xFF) / 255f) * bg,
                            )
                        }
                    }
                }
            }
        }

        // 4. ZEISS APO Long-Range Fringe Cleaner (high-contrast edges only)
        if (cfg.apoFringeClean) {
            val out = px.copyOf()
            parallelRows(1, h - 1) { yStart, yEnd ->
                for (y in yStart until yEnd) {
                    val ym = (y - 1) * w; val row = y * w; val yp = (y + 1) * w
                    for (x in 1 until w - 1) {
                        val c = px[row + x]
                        val edge = abs(luma(px[row + x + 1]) - luma(px[row + x - 1])) +
                            abs(luma(px[yp + x]) - luma(px[ym + x]))
                        if (edge <= 0.15f) continue
                        var r = ((c shr 16) and 0xFF) / 255f
                        var g = ((c shr 8) and 0xFF) / 255f
                        var b = (c and 0xFF) / 255f
                        val rbAvg = (r + b) * 0.5f
                        val amt = ((edge - 0.15f) / 0.35f).coerceIn(0f, 1f) * 0.65f
                        if (min(r, b) - g > 0.08f) {
                            val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                            r += (lum - r) * amt
                            b += (lum - b) * amt
                            out[row + x] = pack(r, g, b)
                        } else if (g - rbAvg > 0.09f) {
                            g += (rbAvg - g) * amt * 0.7f
                            out[row + x] = pack(r, g, b)
                        }
                    }
                }
            }
            px = out
        }

        // 4b. Color Moiré Reduction (gentle chroma-only smoothing on fine high-frequency patterns)
        if (cfg.colorMoireReduction) {
            val out = px.copyOf()
            parallelRows(1, h - 1) { yStart, yEnd ->
                for (y in yStart until yEnd) {
                    val ym = (y - 1) * w; val row = y * w; val yp = (y + 1) * w
                    for (x in 1 until w - 1) {
                        val c = px[row + x]
                        val cr = ((c shr 16) and 0xFF) / 255f
                        val cg = ((c shr 8) and 0xFF) / 255f
                        val cb = (c and 0xFF) / 255f
                        val lum = 0.2126f * cr + 0.7152f * cg + 0.0722f * cb
                        val n = px[ym + x]; val s = px[yp + x]
                        val l = px[row + x - 1]; val ri = px[row + x + 1]
                        val avgR = ((((n shr 16) and 0xFF) + ((s shr 16) and 0xFF) + ((l shr 16) and 0xFF) + ((ri shr 16) and 0xFF)) * 0.25f) / 255f
                        val avgG = ((((n shr 8) and 0xFF) + ((s shr 8) and 0xFF) + ((l shr 8) and 0xFF) + ((ri shr 8) and 0xFF)) * 0.25f) / 255f
                        val avgB = (((n and 0xFF) + (s and 0xFF) + (l and 0xFF) + (ri and 0xFF)) * 0.25f) / 255f
                        val avgLum = 0.2126f * avgR + 0.7152f * avgG + 0.0722f * avgB
                        // Blend neighbor chroma while preserving full center luminance detail!
                        val nr = lum + ((cr - lum) * 0.45f + (avgR - avgLum) * 0.55f)
                        val ng = lum + ((cg - lum) * 0.45f + (avgG - avgLum) * 0.55f)
                        val nb = lum + ((cb - lum) * 0.45f + (avgB - avgLum) * 0.55f)
                        out[row + x] = pack(nr, ng, nb)
                    }
                }
            }
            px = out
        }

        // 5. Gentle Hypermicro / Auto Telescope (>=3x) Structural Clarity
        val runTel = cfg.telescopeAuto3x && zoomRatio >= 3f
        if (cfg.hypermicroPolish || runTel) {
            val strength = when {
                runTel && cfg.hypermicroPolish -> 0.68f
                runTel -> 0.58f
                else -> 0.36f
            }
            val out = px.copyOf()
            parallelRows(1, h - 1) { yStart, yEnd ->
                for (y in yStart until yEnd) {
                    val ym = (y - 1) * w; val row = y * w; val yp = (y + 1) * w
                    for (x in 1 until w - 1) {
                        val c = px[row + x]
                        val n = px[ym + x]; val s = px[yp + x]
                        val l = px[row + x - 1]; val ri = px[row + x + 1]
                        val edge = abs(luma(ri) - luma(l)) + abs(luma(s) - luma(n))
                        val gain = (edge * 3.0f).coerceIn(0f, 1f) * strength
                        if (gain <= 0.02f) continue
                        val rC = (c shr 16) and 0xFF; val gC = (c shr 8) and 0xFF; val bC = c and 0xFF
                        val rN = (n shr 16) and 0xFF; val gN = (n shr 8) and 0xFF; val bN = n and 0xFF
                        val rS = (s shr 16) and 0xFF; val gS = (s shr 8) and 0xFF; val bS = s and 0xFF
                        val rL = (l shr 16) and 0xFF; val gL = (l shr 8) and 0xFF; val bL = l and 0xFF
                        val rR = (ri shr 16) and 0xFF; val gR = (ri shr 8) and 0xFF; val bR = ri and 0xFF
                        val rLo = min(rC, min(min(rN, rS), min(rL, rR)))
                        val rHi = max(rC, max(max(rN, rS), max(rL, rR)))
                        val gLo = min(gC, min(min(gN, gS), min(gL, gR)))
                        val gHi = max(gC, max(max(gN, gS), max(gL, gR)))
                        val bLo = min(bC, min(min(bN, bS), min(bL, bR)))
                        val bHi = max(bC, max(max(bN, bS), max(bL, bR)))
                        val rOut = (rC + (rC - (rN + rS + rL + rR) * 0.25f) * gain).toInt().coerceIn(rLo, rHi)
                        val gOut = (gC + (gC - (gN + gS + gL + gR) * 0.25f) * gain).toInt().coerceIn(gLo, gHi)
                        val bOut = (bC + (bC - (bN + bS + bL + bR) * 0.25f) * gain).toInt().coerceIn(bLo, bHi)
                        out[row + x] = (0xFF shl 24) or (rOut shl 16) or (gOut shl 8) or bOut
                    }
                }
            }
            px = out
        }

        // 6. Optical Halation &/or HDF Black Mist (single shared highlight blur pass!)
        if (cfg.halationBloom || cfg.hdfBlackMist) {
            val hw = max(1, w / 2)
            val hh = max(1, h / 2)
            val hiPlane = FloatArray(hw * hh)
            parallelRows(0, hh) { yStart, yEnd ->
                for (y in yStart until yEnd) {
                    val sy = min(h - 1, y * 2) * w
                    val row = y * hw
                    for (x in 0 until hw) {
                        val sx = min(w - 1, x * 2)
                        val yL = luma(px[sy + sx])
                        hiPlane[row + x] = if (yL > 0.74f) ((yL - 0.74f) / 0.26f).coerceIn(0f, 1f) else 0f
                    }
                }
            }
            val radius = max(5, min(hw, hh) / 38)
            val bloom = boxBlurFloat(boxBlurFloat(hiPlane, hw, hh, radius), hw, hh, max(2, radius / 2))
            parallelRows(0, h) { yStart, yEnd ->
                for (y in yStart until yEnd) {
                    val by = min(hh - 1, y / 2) * hw
                    val row = y * w
                    for (x in 0 until w) {
                        val bx = min(hw - 1, x / 2)
                        val gVal = bloom[by + bx]
                        if (gVal <= 0.005f) continue
                        val c = px[row + x]
                        var r = ((c shr 16) and 0xFF) / 255f
                        var g = ((c shr 8) and 0xFF) / 255f
                        var b = (c and 0xFF) / 255f
                        if (cfg.halationBloom) {
                            val hGlow = gVal * 0.50f
                            r = screen(r, hGlow * 0.92f)
                            g = screen(g, hGlow * 0.36f)
                            b = screen(b, hGlow * 0.14f)
                        }
                        if (cfg.hdfBlackMist) {
                            val mGlow = gVal * 0.38f
                            r = screen(r, mGlow * 1.02f)
                            g = screen(g, mGlow * 0.99f)
                            b = screen(b, mGlow * 0.94f)
                        }
                        px[row + x] = pack(r, g, b)
                    }
                }
            }
        }

        // 7. Anamorphic Horizontal Flare Streaks (half-resolution buffer for 4x lower RAM, orientation-aware)
        if (cfg.anamorphicStreaks) {
            val (tr, tg, tb) = when (cfg.anamorphicTint) {
                AnamorphicTint.BLUE -> Triple(0.28f, 0.72f, 1.0f)
                AnamorphicTint.AMBER -> Triple(1.0f, 0.68f, 0.26f)
            }
            val hw = max(1, w / 2)
            val hh = max(1, h / 2)
            val streak = FloatArray(hw * hh)
            val decay = 0.926f
            if (!isRotated90or270) {
                parallelRows(0, hh) { yStart, yEnd ->
                    for (y in yStart until yEnd) {
                        val sy = min(h - 1, y * 2) * w
                        val row = y * hw
                        var carry = 0f
                        for (x in 0 until hw) {
                            val yL = luma(px[sy + min(w - 1, x * 2)])
                            carry = max(if (yL > 0.87f) (yL - 0.87f) / 0.13f else 0f, carry * decay)
                            streak[row + x] = carry
                        }
                        carry = 0f
                        for (x in hw - 1 downTo 0) {
                            val yL = luma(px[sy + min(w - 1, x * 2)])
                            carry = max(if (yL > 0.87f) (yL - 0.87f) / 0.13f else 0f, carry * decay)
                            streak[row + x] = max(streak[row + x], carry)
                        }
                    }
                }
            } else {
                // Displayed image is rotated 90°/270°, so true horizontal runs along buffer Y axis
                parallelRows(0, hw) { xStart, xEnd ->
                    for (x in xStart until xEnd) {
                        val sx = min(w - 1, x * 2)
                        var carry = 0f
                        for (y in 0 until hh) {
                            val yL = luma(px[min(h - 1, y * 2) * w + sx])
                            carry = max(if (yL > 0.87f) (yL - 0.87f) / 0.13f else 0f, carry * decay)
                            streak[y * hw + x] = carry
                        }
                        carry = 0f
                        for (y in hh - 1 downTo 0) {
                            val yL = luma(px[min(h - 1, y * 2) * w + sx])
                            carry = max(if (yL > 0.87f) (yL - 0.87f) / 0.13f else 0f, carry * decay)
                            streak[y * hw + x] = max(streak[y * hw + x], carry)
                        }
                    }
                }
            }
            parallelRows(0, h) { yStart, yEnd ->
                for (y in yStart until yEnd) {
                    val by = min(hh - 1, y / 2) * hw
                    val row = y * w
                    for (x in 0 until w) {
                        val st = streak[by + min(hw - 1, x / 2)] * 0.54f
                        if (st <= 0.005f) continue
                        val c = px[row + x]
                        px[row + x] = pack(
                            screen(((c shr 16) and 0xFF) / 255f, st * tr),
                            screen(((c shr 8) and 0xFF) / 255f, st * tg),
                            screen((c and 0xFF) / 255f, st * tb),
                        )
                    }
                }
            }
        }

        // 8. Luminance-Weighted Organic Film Grain (always last so grain stays authentic!)
        if (cfg.organicGrain) {
            val cell = max(1, cfg.grainTier.cellSize)
            val amp = cfg.grainTier.amplitude
            val chromaAmp = amp * 0.30f
            parallelRows(0, h) { yStart, yEnd ->
                for (y in yStart until yEnd) {
                    val row = y * w
                    val gy = y / cell
                    for (x in 0 until w) {
                        val gx = x / cell
                        val c = px[row + x]
                        val r = ((c shr 16) and 0xFF) / 255f
                        val g = ((c shr 8) and 0xFF) / 255f
                        val b = (c and 0xFF) / 255f
                        val yL = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
                        val env = (sin(yL * PI.toFloat()) * (1f - yL * 0.45f)).coerceIn(0.08f, 1f)
                        val n = hashNoise(gx, gy, 17) * amp * env
                        px[row + x] = pack(
                            r + n + hashNoise(gx, gy, 31) * chromaAmp * env,
                            g + n + hashNoise(gx, gy, 53) * chromaAmp * env,
                            b + n + hashNoise(gx, gy, 79) * chromaAmp * env,
                        )
                    }
                }
            }
        }

        // 8b. Opt-in Subject-Only Detail & Clarity Boost (works across ALL engines & modes)
        if (cfg.subjectDetailBoost) {
            val hasMask = subjectMask != null && subjectMaskW > 1 && subjectMaskH > 1 &&
                subjectMask.size >= subjectMaskW * subjectMaskH
            val src = px.copyOf()
            val denomH = (h - 1).coerceAtLeast(1).toFloat()
            val denomW = (w - 1).coerceAtLeast(1).toFloat()
            parallelRows(1, h - 1) { yStart, yEnd ->
                for (y in yStart until yEnd) {
                    val ym = (y - 1) * w; val row = y * w; val yp = (y + 1) * w
                    val my = if (hasMask) ((y / denomH) * (subjectMaskH - 1)).toInt().coerceIn(0, subjectMaskH - 1) else 0
                    val ny = y / denomH - 0.5f
                    val maskRow = my * subjectMaskW
                    for (x in 1 until w - 1) {
                        val fg = if (hasMask) {
                            val mx = ((x / denomW) * (subjectMaskW - 1)).toInt().coerceIn(0, subjectMaskW - 1)
                            val raw = subjectMask!![maskRow + mx].coerceIn(0f, 1f)
                            ((raw - 0.25f) / 0.45f).coerceIn(0f, 1f)
                        } else {
                            val nx = x / denomW - 0.5f
                            val d = kotlin.math.sqrt(nx * nx + ny * ny * 1.35f)
                            (1f - ((d - 0.18f) / 0.26f).coerceIn(0f, 1f))
                        }
                        if (fg <= 0.04f) continue
                        val c = src[row + x]
                        val n = src[ym + x]; val s = src[yp + x]
                        val l = src[row + x - 1]; val ri = src[row + x + 1]
                        val gN = (n shr 8) and 0xFF; val gS = (s shr 8) and 0xFF
                        val gL = (l shr 8) and 0xFF; val gR = (ri shr 8) and 0xFF
                        val edge = abs(gR - gL) + abs(gS - gN)
                        val sharpGain = (edge / 72f).coerceIn(0f, 1f) * 0.65f * fg
                        val pop = 1f + 0.045f * fg
                        val rC = (c shr 16) and 0xFF; val gC = (c shr 8) and 0xFF; val bC = c and 0xFF
                        val rN = (n shr 16) and 0xFF; val bN = n and 0xFF
                        val rS = (s shr 16) and 0xFF; val bS = s and 0xFF
                        val rL = (l shr 16) and 0xFF; val bL = l and 0xFF
                        val rR = (ri shr 16) and 0xFF; val bR = ri and 0xFF
                        val rLo = min(rC, min(min(rN, rS), min(rL, rR)))
                        val rHi = max(rC, max(max(rN, rS), max(rL, rR)))
                        val gLo = min(gC, min(min(gN, gS), min(gL, gR)))
                        val gHi = max(gC, max(max(gN, gS), max(gL, gR)))
                        val bLo = min(bC, min(min(bN, bS), min(bL, bR)))
                        val bHi = max(bC, max(max(bN, bS), max(bL, bR)))
                        val rOut = ((rC + (rC - (rN + rS + rL + rR) * 0.25f) * sharpGain).coerceIn(rLo.toFloat(), rHi.toFloat()) * pop).toInt().coerceIn(0, 255)
                        val gOut = ((gC + (gC - (gN + gS + gL + gR) * 0.25f) * sharpGain).coerceIn(gLo.toFloat(), gHi.toFloat()) * pop).toInt().coerceIn(0, 255)
                        val bOut = ((bC + (bC - (bN + bS + bL + bR) * 0.25f) * sharpGain).coerceIn(bLo.toFloat(), bHi.toFloat()) * pop).toInt().coerceIn(0, 255)
                        px[row + x] = (0xFF shl 24) or (rOut shl 16) or (gOut shl 8) or bOut
                    }
                }
            }
        }

        var outBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        return try {
            outBmp.setPixels(px, 0, w, 0, 0, w, h)

            // 9. Optional Hasselblad XPan 65:24 Panorama Crop + Gate Frame (EXIF orientation-aware)
            if (cfg.xpan65x24Crop) {
                val targetAspect = if (isRotated90or270) 24f / 65f else 65f / 24f
                val cropW: Int
                val cropH: Int
                if (w.toFloat() / h.toFloat() > targetAspect) {
                    cropH = h
                    cropW = (h * targetAspect).toInt().coerceIn(1, w)
                } else {
                    cropW = w
                    cropH = (w / targetAspect).toInt().coerceIn(1, h)
                }
                val cropped = Bitmap.createBitmap(outBmp, (w - cropW) / 2, (h - cropH) / 2, cropW, cropH)
                try {
                    val pad = max(8, min(cropW, cropH) / 28)
                    val framed = Bitmap.createBitmap(cropW + pad * 2, cropH + pad * 2, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(framed)
                    canvas.drawColor(Color.rgb(12, 12, 13))
                    canvas.drawBitmap(cropped, pad.toFloat(), pad.toFloat(), null)
                    if (!outBmp.isRecycled) outBmp.recycle()
                    outBmp = framed
                } finally {
                    if (cropped !== outBmp && !cropped.isRecycled) cropped.recycle()
                }
            }

            val tmpFile = File(photoFile.parentFile, "${photoFile.name}.fx_tmp")
            try {
                tmpFile.outputStream().use { os ->
                    outBmp.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(90, 100), os)
                    os.flush()
                }
                if (srcExif != null) {
                    val dstExif = ExifInterface(tmpFile.absolutePath)
                    for (tag in PRESERVED_EXIF_TAGS) {
                        srcExif.getAttribute(tag)?.let { v -> dstExif.setAttribute(tag, v) }
                    }
                    dstExif.saveAttributes()
                }
                if (!tmpFile.renameTo(photoFile)) {
                    tmpFile.copyTo(photoFile, overwrite = true)
                    tmpFile.delete()
                }
            } finally {
                if (tmpFile.exists()) tmpFile.delete()
            }
            true
        } finally {
            if (!outBmp.isRecycled) outBmp.recycle()
        }
    }
}
