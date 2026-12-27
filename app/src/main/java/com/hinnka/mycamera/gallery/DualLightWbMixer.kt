package com.hinnka.mycamera.gallery

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.roundToInt

/**
 * Spectral Illuminant "Dual-Light" White Balance Mixer.
 *
 * Separates warm and cool illuminant casts across shadows vs. highlights so mixed-light
 * indoor/concert scenes can be balanced smoothly with a single slider without washing
 * out sunsets or neon colors.
 */
object DualLightWbMixer {

    /**
     * @param blend -1f warms shadows / cools highlights, +1f cools shadows / warms highlights.
     * @param strength overall correction intensity (0f..1f).
     */
    fun apply(src: Bitmap, blend: Float, strength: Float = 0.6f): Bitmap {
        if (src.isRecycled || src.width <= 0 || src.height <= 0) return src
        val safeSrc = if (src.config == Bitmap.Config.HARDWARE) {
            src.copy(Bitmap.Config.ARGB_8888, false) ?: return src
        } else {
            src
        }
        val w = safeSrc.width
        val h = safeSrc.height
        val pixels = IntArray(w * h)
        safeSrc.getPixels(pixels, 0, w, 0, 0, w, h)

        val b = blend.coerceIn(-1f, 1f) * strength.coerceIn(0f, 1f)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = Color.red(c)
            val g = Color.green(c)
            val bl = Color.blue(c)
            val luma = (0.299f * r + 0.587f * g + 0.114f * bl) / 255f

            // Smooth shadow/highlight split centered at mid-gray
            val zone = (luma - 0.5f) * 2f // -1 (shadow) .. +1 (highlight)
            val shift = zone * b * 36f
            val nr = (r + shift).roundToInt().coerceIn(0, 255)
            val nb = (bl - shift).roundToInt().coerceIn(0, 255)
            pixels[i] = Color.argb(Color.alpha(c), nr, g, nb)
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
        if (safeSrc !== src && !safeSrc.isRecycled) safeSrc.recycle()
        return out
    }
}
