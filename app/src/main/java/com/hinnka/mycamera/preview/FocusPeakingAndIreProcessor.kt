package com.hinnka.mycamera.preview

import android.graphics.Bitmap
import android.graphics.Color
import com.hinnka.mycamera.model.MultipleExposureBlend
import kotlin.math.abs

/**
 * Lightweight preview overlay renderer for Focus Peaking edges, IRE False-Color / Zebra
 * warnings, and in-camera Multiple Exposure blending.
 */
object FocusPeakingAndIreProcessor {

    fun renderPeakingOverlay(
        source: Bitmap,
        style: FocusPeakingStyle,
        color: FocusPeakingColor,
    ): Bitmap? {
        if (!style.isEnabled) return null
        val w = source.width
        val h = source.height
        if (w < 3 || h < 3) return null
        val src = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)
        val threshold = (style.edgeThreshold * 255f).toInt().coerceIn(8, 220)
        val peakArgb = color.argb

        fun luma(px: Int): Int = (Color.red(px) * 77 + Color.green(px) * 150 + Color.blue(px) * 29) shr 8

        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val gx = abs(luma(src[row + x + 1]) - luma(src[row + x - 1]))
                val gy = abs(luma(src[row + w + x]) - luma(src[row - w + x]))
                if (gx + gy >= threshold) {
                    out[row + x] = peakArgb
                }
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    fun renderIreOverlay(
        source: Bitmap,
        settings: IreSettings,
    ): Bitmap? {
        if (!settings.enabled && !settings.falseColorEnabled) return null
        val w = source.width
        val h = source.height
        if (w <= 0 || h <= 0) return null
        val src = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)
        val alpha = (settings.opacity.coerceIn(0.1f, 1f) * 255f).toInt().shl(24)

        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val c = src[row + x]
                val luma = (Color.red(c) * 0.2126f + Color.green(c) * 0.7152f + Color.blue(c) * 0.0722f) / 255f
                if (settings.falseColorEnabled) {
                    val rgb = settings.falseColorForLuma(luma) and 0x00FFFFFF
                    out[row + x] = alpha or rgb
                } else {
                    val stripe = ((x + y) shr 3) and 1 == 0
                    out[row + x] = when {
                        settings.isHighlightClipped(luma) && stripe -> 0xCCE53935.toInt()
                        settings.isShadowCrushed(luma) && stripe -> 0xCC1E88E5.toInt()
                        else -> 0
                    }
                }
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    fun blendMultipleExposure(
        base: Bitmap,
        over: Bitmap,
        blend: MultipleExposureBlend,
        weight: Float = 0.5f,
    ): Bitmap {
        val w = base.width
        val h = base.height
        val scaledOver = if (over.width == w && over.height == h) over else Bitmap.createScaledBitmap(over, w, h, true)
        val a = IntArray(w * h)
        val b = IntArray(w * h)
        base.getPixels(a, 0, w, 0, 0, w, h)
        scaledOver.getPixels(b, 0, w, 0, 0, w, h)
        if (scaledOver !== over && !scaledOver.isRecycled) scaledOver.recycle()

        val out = IntArray(w * h)
        for (i in out.indices) {
            val ca = a[i]
            val cb = b[i]
            val r = (blend.blendChannel(Color.red(ca) / 255f, Color.red(cb) / 255f, weight) * 255f + 0.5f).toInt().coerceIn(0, 255)
            val g = (blend.blendChannel(Color.green(ca) / 255f, Color.green(cb) / 255f, weight) * 255f + 0.5f).toInt().coerceIn(0, 255)
            val bl = (blend.blendChannel(Color.blue(ca) / 255f, Color.blue(cb) / 255f, weight) * 255f + 0.5f).toInt().coerceIn(0, 255)
            out[i] = Color.argb(255, r, g, bl)
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }
}
