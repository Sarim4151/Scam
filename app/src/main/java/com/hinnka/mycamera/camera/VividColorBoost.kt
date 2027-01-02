package com.hinnka.mycamera.camera

import android.content.Context
import android.graphics.Bitmap
import com.hinnka.mycamera.utils.PLog
import kotlin.math.max
import kotlin.math.min

/**
 * Optional Vivid Color Boost (OFF by default): skin-safe vibrance + gentle S-curve contrast
 * applied to the final 8-bit YUV photo for users who want punchier output. Toggle lives in Pro Photo Controls.
 */
object VividColorBoost {
    private const val TAG = "VividColorBoost"
    private const val VIBRANCE = 0.30f
    private const val CURVE_MIX = 0.14f
    private const val BAND_ROWS = 256

    private val curve = IntArray(256) { i ->
        val x = i / 255f
        val s = x * x * (3f - 2f * x)
        ((x + (s - x) * CURVE_MIX) * 255f + 0.5f).toInt().coerceIn(0, 255)
    }

    fun isEnabled(context: Context): Boolean {
        ProPhotoControlsStore.ensureLoaded(context)
        return ProPhotoControlsStore.state.value.vividColorBoost
    }

    /** Returns [bitmap] itself when mutated in place, a boosted copy, or [bitmap] untouched on skip/failure. */
    fun apply(context: Context, bitmap: Bitmap, skip: Boolean = false): Bitmap {
        if (skip || bitmap.isRecycled || bitmap.width < 8 || bitmap.height < 8) return bitmap
        if (!isEnabled(context)) return bitmap
        return runCatching {
            val work = if (bitmap.isMutable && bitmap.config == Bitmap.Config.ARGB_8888) {
                bitmap
            } else {
                bitmap.copy(Bitmap.Config.ARGB_8888, true) ?: return bitmap
            }
            val w = work.width
            val h = work.height
            val px = IntArray(w * BAND_ROWS)
            var y0 = 0
            while (y0 < h) {
                val rows = min(BAND_ROWS, h - y0)
                work.getPixels(px, 0, w, 0, y0, w, rows)
                boostBand(px, w * rows)
                work.setPixels(px, 0, w, 0, y0, w, rows)
                y0 += rows
            }
            work
        }.onFailure { PLog.w(TAG, "Vivid boost skipped: ${it.message}") }.getOrDefault(bitmap)
    }

    private fun boostBand(px: IntArray, count: Int) {
        for (i in 0 until count) {
            val c = px[i]
            val r = ((c shr 16) and 0xFF) / 255f
            val g = ((c shr 8) and 0xFF) / 255f
            val b = (c and 0xFF) / 255f
            val mx = max(r, max(g, b))
            val mn = min(r, min(g, b))
            val chroma = mx - mn
            val y = 0.2126f * r + 0.7152f * g + 0.0722f * b
            // Warm skin-like hues (R > G > B) at moderate chroma get half the boost.
            val skin = if (r > g && g > b && chroma < 0.55f) 1f else 0f
            val gain = 1f + VIBRANCE * (1f - chroma) * (1f - 0.5f * skin)
            val nr = (y + (r - y) * gain).coerceIn(0f, 1f)
            val ng = (y + (g - y) * gain).coerceIn(0f, 1f)
            val nb = (y + (b - y) * gain).coerceIn(0f, 1f)
            val ri = curve[(nr * 255f + 0.5f).toInt().coerceIn(0, 255)]
            val gi = curve[(ng * 255f + 0.5f).toInt().coerceIn(0, 255)]
            val bi = curve[(nb * 255f + 0.5f).toInt().coerceIn(0, 255)]
            px[i] = (c and (0xFF shl 24)) or (ri shl 16) or (gi shl 8) or bi
        }
    }
}
