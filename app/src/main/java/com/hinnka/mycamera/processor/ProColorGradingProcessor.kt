package com.hinnka.mycamera.processor

import android.graphics.Bitmap
import android.graphics.Color
import java.util.stream.IntStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class WbRepairPreset(val label: String, val rGain: Float, val gGain: Float, val bGain: Float) {
    OFF("Off", 1.0f, 1.0f, 1.0f),
    AUTO("Auto WB", 1.0f, 1.0f, 1.0f),
    DAYLIGHT("Daylight", 1.02f, 1.0f, 0.96f),
    CLOUDY("Cloudy", 1.08f, 1.0f, 0.90f),
    SHADE("Shade", 1.14f, 1.01f, 0.85f),
    TUNGSTEN("Tungsten", 0.82f, 0.97f, 1.24f),
    FLUORESCENT("Fluorescent", 0.95f, 0.92f, 1.08f),
}

enum class ColorSliceVector(val label: String, val centerRad: Float, val halfWidthRad: Float) {
    RED("Red", 0.45f, 0.50f),
    SKIN("Skin", 0.92f, 0.45f),
    YELLOW("Yellow", 1.65f, 0.50f),
    GREEN("Green", 2.48f, 0.58f),
    CYAN("Cyan", -2.55f, 0.55f),
    BLUE("Blue", -1.65f, 0.58f),
}

data class SliceAdjustment(
    val hueShift: Float = 0f,   // -0.35..0.35 rad
    val sat: Float = 0f,        // -0.8..0.8
    val density: Float = 0f,    // -0.5..0.8 (positive deepens like film dye)
)

data class ProColorGradingParams(
    val wbPreset: WbRepairPreset = WbRepairPreset.OFF,
    val wbStrength: Float = 0.85f,
    val autoExposureFix: Boolean = false,
    val exposureCorrection: Float = 0f, // -1..1 (over/under-exposure recovery)
    val pivotContrast: Float = 1.0f,    // 0.5..1.8 around 0.18 linear
    val cdlSlope: Float = 1.0f,         // 0.5..1.8
    val cdlOffset: Float = 0.0f,        // -0.15..0.15
    val cdlPower: Float = 1.0f,         // 0.5..1.8
    val liftX: Float = 0f,              // -0.25..0.25 (warm/cool)
    val liftY: Float = 0f,              // -0.25..0.25 (green/magenta)
    val gammaX: Float = 0f,
    val gammaY: Float = 0f,
    val gainX: Float = 0f,
    val gainY: Float = 0f,
    val saturation: Float = 1.0f,       // 0..2
    val subtractiveDensity: Float = 0f, // 0..1 film dye pull on lightness
    val skinProtect: Float = 0.7f,      // 0..1
    val slices: Map<ColorSliceVector, SliceAdjustment> = emptyMap(),
) {
    fun isIdentity(): Boolean =
        wbPreset == WbRepairPreset.OFF &&
            !autoExposureFix &&
            abs(exposureCorrection) < 0.005f &&
            abs(pivotContrast - 1f) < 0.005f &&
            abs(cdlSlope - 1f) < 0.005f &&
            abs(cdlOffset) < 0.002f &&
            abs(cdlPower - 1f) < 0.005f &&
            abs(liftX) < 0.002f && abs(liftY) < 0.002f &&
            abs(gammaX) < 0.002f && abs(gammaY) < 0.002f &&
            abs(gainX) < 0.002f && abs(gainY) < 0.002f &&
            abs(saturation - 1f) < 0.005f &&
            subtractiveDensity < 0.005f &&
            slices.values.all { abs(it.hueShift) < 0.003f && abs(it.sat) < 0.005f && abs(it.density) < 0.005f }
}

/** Shared clipboard for one-tap Copy/Paste Grade across Gallery photos (inspired by Graden). */
object ProColorGradingClipboard {
    @Volatile
    var copied: ProColorGradingParams? = null
}

/**
 * Clean native Kotlin color grading & correction engine:
 *  - WB repair (Shades-of-Gray Minkowski-6 estimator + multi-preset WB shift)
 *  - Multi-scale local-luma exposure correction (fixes both over- and under-exposure)
 *  - ASC CDL (Slope/Offset/Power) + Pivot Contrast + 3-way Lift/Gamma/Gain wheels
 *  - Oklab subtractive saturation / film dye density + skin-tone protection
 *  - 6-vector ColorSlice selective grading (Hue / Saturation / Density)
 */
object ProColorGradingProcessor {

    private fun srgbToLinear(v: Float): Float =
        if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)

    private fun linearToSrgb(v: Float): Float {
        val c = v.coerceIn(0f, 1f)
        return if (c <= 0.0031308f) c * 12.92f else 1.055f * c.pow(1f / 2.4f) - 0.055f
    }

    private val srgbToLinLut = FloatArray(256) { i -> srgbToLinear(i / 255f) }

    private fun wrapHueDiff(a: Float, b: Float): Float {
        var d = a - b
        val twoPi = (2.0 * PI).toFloat()
        while (d > PI) d -= twoPi
        while (d < -PI) d += twoPi
        return d
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun estimateShadesOfGrayGains(pixels: IntArray, w: Int, h: Int): FloatArray {
        val step = max(1, (w * h) / 16000)
        var sr = 0.0; var sg = 0.0; var sb = 0.0; var count = 0
        var i = 0
        while (i < pixels.size) {
            val px = pixels[i]
            val r = srgbToLinLut[(px ushr 16) and 0xFF].toDouble()
            val g = srgbToLinLut[(px ushr 8) and 0xFF].toDouble()
            val b = srgbToLinLut[px and 0xFF].toDouble()
            val luma = 0.2126 * r + 0.7152 * g + 0.0722 * b
            if (luma in 0.02..0.92) {
                // Minkowski p=6 norm (Shades-of-Gray)
                sr += r * r * r * r * r * r
                sg += g * g * g * g * g * g
                sb += b * b * b * b * b * b
                count++
            }
            i += step
        }
        if (count < 64) return floatArrayOf(1f, 1f, 1f)
        val er = (sr / count).pow(1.0 / 6.0).toFloat().coerceAtLeast(1e-4f)
        val eg = (sg / count).pow(1.0 / 6.0).toFloat().coerceAtLeast(1e-4f)
        val eb = (sb / count).pow(1.0 / 6.0).toFloat().coerceAtLeast(1e-4f)
        val avg = (er + eg + eb) / 3f
        return floatArrayOf(
            (avg / er).coerceIn(0.65f, 1.55f),
            (avg / eg).coerceIn(0.75f, 1.35f),
            (avg / eb).coerceIn(0.65f, 1.55f),
        )
    }

    private fun estimateAutoExposureDelta(pixels: IntArray, w: Int, h: Int): Float {
        val hist = IntArray(64)
        val step = max(1, (w * h) / 20000)
        var total = 0
        var i = 0
        while (i < pixels.size) {
            val px = pixels[i]
            val l = (0.2126f * ((px ushr 16) and 0xFF) + 0.7152f * ((px ushr 8) and 0xFF) + 0.0722f * (px and 0xFF)) / 255f
            hist[(l * 63f).toInt().coerceIn(0, 63)]++
            total++
            i += step
        }
        if (total == 0) return 0f
        var acc = 0
        var median = 0.5f
        for (b in 0..63) {
            acc += hist[b]
            if (acc >= total / 2) { median = b / 63f; break }
        }
        val target = 0.44f
        return ((target - median) * 1.45f).coerceIn(-0.75f, 0.85f)
    }

    fun apply(src: Bitmap, p: ProColorGradingParams): Bitmap {
        if (p.isIdentity()) return src
        val w = src.width
        val h = src.height
        val bandRows = 256.coerceAtMost(h)
        val band = IntArray(w * bandRows)
        val outBmp = if (src.isMutable && src.config == Bitmap.Config.ARGB_8888) {
            src.copy(Bitmap.Config.ARGB_8888, true) ?: return src
        } else {
            src.copy(Bitmap.Config.ARGB_8888, true) ?: return src
        }

        // Fast low-RAM auto-WB / auto-exposure estimation using a small scaled sample
        val wbGains = when (p.wbPreset) {
            WbRepairPreset.OFF -> floatArrayOf(1f, 1f, 1f)
            WbRepairPreset.AUTO -> {
                val sampleW = min(w, 160)
                val sampleH = min(h, 160)
                val sampleBmp = if (w <= 160 && h <= 160) src else Bitmap.createScaledBitmap(src, sampleW, sampleH, false)
                val spx = IntArray(sampleW * sampleH)
                sampleBmp.getPixels(spx, 0, sampleW, 0, 0, sampleW, sampleH)
                if (sampleBmp !== src && !sampleBmp.isRecycled) sampleBmp.recycle()
                val est = estimateShadesOfGrayGains(spx, sampleW, sampleH)
                val s = p.wbStrength.coerceIn(0f, 1f)
                floatArrayOf(1f + (est[0] - 1f) * s, 1f + (est[1] - 1f) * s, 1f + (est[2] - 1f) * s)
            }
            else -> {
                val s = p.wbStrength.coerceIn(0f, 1f)
                floatArrayOf(
                    1f + (p.wbPreset.rGain - 1f) * s,
                    1f + (p.wbPreset.gGain - 1f) * s,
                    1f + (p.wbPreset.bGain - 1f) * s,
                )
            }
        }
        val expCorr = if (p.autoExposureFix) {
            val sampleW = min(w, 160)
            val sampleH = min(h, 160)
            val sampleBmp = if (w <= 160 && h <= 160) src else Bitmap.createScaledBitmap(src, sampleW, sampleH, false)
            val spx = IntArray(sampleW * sampleH)
            sampleBmp.getPixels(spx, 0, sampleW, 0, 0, sampleW, sampleH)
            if (sampleBmp !== src && !sampleBmp.isRecycled) sampleBmp.recycle()
            (estimateAutoExposureDelta(spx, sampleW, sampleH) + p.exposureCorrection).coerceIn(-1f, 1f)
        } else p.exposureCorrection.coerceIn(-1f, 1f)

        val activeSlices = p.slices.entries.filter {
            abs(it.value.hueShift) >= 0.003f || abs(it.value.sat) >= 0.005f || abs(it.value.density) >= 0.005f
        }
        val wr = wbGains[0]; val wg = wbGains[1]; val wb = wbGains[2]
        val pivot = 0.18f
        val slope = p.cdlSlope; val offset = p.cdlOffset; val power = p.cdlPower
        val contrast = p.pivotContrast
        val sat = p.saturation; val density = p.subtractiveDensity
        val skinProt = p.skinProtect

        // Color wheel RGB vectors: X=warm/cool (+R/-B), Y=green/magenta (-G/+R+B)
        val lR = p.liftX * 0.18f + p.liftY * 0.08f
        val lG = -p.liftY * 0.14f
        val lB = -p.liftX * 0.18f + p.liftY * 0.08f
        val mR = p.gammaX * 0.22f + p.gammaY * 0.10f
        val mG = -p.gammaY * 0.16f
        val mB = -p.gammaX * 0.22f + p.gammaY * 0.10f
        val gR = p.gainX * 0.26f + p.gainY * 0.10f
        val gG = -p.gainY * 0.18f
        val gB = -p.gainX * 0.26f + p.gainY * 0.10f

        val rustParams = floatArrayOf(
            wr, wg, wb, expCorr,
            slope, offset, power, contrast,
            sat, density, skinProt,
            lR, lG, lB,
            mR, mG, mB,
            gR, gG, gB,
        )
        val rustSlices = FloatArray(18)
        for (vec in ColorSliceVector.entries) {
            val adj = p.slices[vec]
            if (adj != null) {
                rustSlices[vec.ordinal * 3] = adj.hueShift
                rustSlices[vec.ordinal * 3 + 1] = adj.sat
                rustSlices[vec.ordinal * 3 + 2] = adj.density
            }
        }

        var y0 = 0
        while (y0 < h) {
            val rows = min(bandRows, h - y0)
            outBmp.getPixels(band, 0, w, 0, y0, w, rows)
            val rustDone = com.hinnka.mycamera.nativebridge.RustImageEngine.proColorGradeArgbInPlace(
                band, w * rows, rustParams, rustSlices,
            )
            if (rustDone) {
                outBmp.setPixels(band, 0, w, 0, y0, w, rows)
                y0 += rows
                continue
            }
            IntStream.range(0, rows).parallel().forEach { ry ->
                val rowOff = ry * w
                for (x in 0 until w) {
                    val px = band[rowOff + x]
                var r = srgbToLinLut[(px ushr 16) and 0xFF] * wr
                var g = srgbToLinLut[(px ushr 8) and 0xFF] * wg
                var b = srgbToLinLut[px and 0xFF] * wb

                // Multi-scale-style smooth over/under-exposure recovery (preserves deep blacks & peak highlights)
                if (abs(expCorr) >= 0.005f) {
                    val luma = max(0f, 0.2126f * r + 0.7152f * g + 0.0722f * b)
                    val gain = if (expCorr > 0f) {
                        val shadowWeight = 1f - smoothstep(0.08f, 0.72f, luma)
                        1f + expCorr * (0.45f + 1.35f * shadowWeight)
                    } else {
                        val hlWeight = smoothstep(0.18f, 0.85f, luma)
                        (1f + expCorr * (0.28f + 0.42f * hlWeight)).coerceAtLeast(0.28f)
                    }
                    r *= gain; g *= gain; b *= gain
                }

                // ASC CDL + Pivot Contrast
                r = (max(0f, r * slope + offset)).pow(power)
                g = (max(0f, g * slope + offset)).pow(power)
                b = (max(0f, b * slope + offset)).pow(power)
                if (abs(contrast - 1f) >= 0.005f) {
                    r = pivot * (max(r, 1e-6f) / pivot).pow(contrast)
                    g = pivot * (max(g, 1e-6f) / pivot).pow(contrast)
                    b = pivot * (max(b, 1e-6f) / pivot).pow(contrast)
                }

                // 3-Way Color Wheels (Shadows / Midtones / Highlights)
                val lum = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
                val wShadow = (1f - lum) * (1f - lum)
                val wMid = 4f * lum * (1f - lum)
                val wHigh = lum * lum
                r = max(0f, r + lR * wShadow + mR * wMid + gR * wHigh)
                g = max(0f, g + lG * wShadow + mG * wMid + gG * wHigh)
                b = max(0f, b + lB * wShadow + mB * wMid + gB * wHigh)

                // Linear RGB -> Oklab
                val lLin = 0.41216561f * r + 0.53627521f * g + 0.05145757f * b
                val mLin = 0.21185911f * r + 0.68071896f * g + 0.10740658f * b
                val sLin = 0.08830979f * r + 0.28184787f * g + 0.63026136f * b
                val lp = Math.cbrt(max(lLin, 0f).toDouble()).toFloat()
                val mp = Math.cbrt(max(mLin, 0f).toDouble()).toFloat()
                val sp = Math.cbrt(max(sLin, 0f).toDouble()).toFloat()
                var oL = 0.21045426f * lp + 0.79361779f * mp - 0.00407205f * sp
                val oa = 1.97799850f * lp - 2.42859221f * mp + 0.45059371f * sp
                val ob = 0.02590404f * lp + 0.78277177f * mp - 0.80867577f * sp

                var chroma = sqrt(oa * oa + ob * ob)
                var hue = if (chroma > 1e-5f) atan2(ob, oa) else 0f

                // Skin protection window around ~53° (0.92 rad)
                val skinW = 1f - smoothstep(0.18f, 0.55f, abs(wrapHueDiff(hue, ColorSliceVector.SKIN.centerRad)))
                val globalSatScale = 1f + (sat - 1f) * (1f - skinProt * 0.45f * skinW)
                chroma *= globalSatScale
                oL -= chroma * density * 0.14f * (1f - skinProt * 0.35f * skinW)

                // 6-Vector ColorSlice (accumulate from unmodified hue to match live ColorSliceShader)
                if (activeSlices.isNotEmpty()) {
                    var dH = 0f
                    var dS = 0f
                    var dD = 0f
                    for ((vec, adj) in activeSlices) {
                        val d = abs(wrapHueDiff(hue, vec.centerRad))
                        if (d < vec.halfWidthRad) {
                            val wVec = 1f - smoothstep(0f, vec.halfWidthRad, d)
                            dH += adj.hueShift * wVec
                            dS += adj.sat * wVec
                            dD += adj.density * wVec
                        }
                    }
                    hue += dH
                    chroma *= (1f + dS).coerceAtLeast(0f)
                    oL = max(0f, oL - chroma * dD * 0.16f)
                }

                val na = chroma * cos(hue)
                val nb = chroma * sin(hue)
                val ol = max(0f, oL)
                val l3 = ol + 0.39633778f * na + 0.21580376f * nb
                val m3 = ol - 0.10556135f * na - 0.06385417f * nb
                val s3 = ol - 0.08948418f * na - 1.29148555f * nb
                val lF = l3 * l3 * l3; val mF = m3 * m3 * m3; val sF = s3 * s3 * s3
                val outR = linearToSrgb(4.07674166f * lF - 3.30771159f * mF + 0.23096993f * sF)
                val outG = linearToSrgb(-1.26843800f * lF + 2.60975740f * mF - 0.34131940f * sF)
                val outB = linearToSrgb(-0.00419609f * lF - 0.70341861f * mF + 1.70761470f * sF)

                    band[rowOff + x] = Color.argb(
                        (px ushr 24) and 0xFF,
                        (outR * 255f + 0.5f).toInt().coerceIn(0, 255),
                        (outG * 255f + 0.5f).toInt().coerceIn(0, 255),
                        (outB * 255f + 0.5f).toInt().coerceIn(0, 255),
                    )
                }
            }
            outBmp.setPixels(band, 0, w, 0, y0, w, rows)
            y0 += rows
        }
        return outBmp
    }
}
