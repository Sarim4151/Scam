package com.hinnka.mycamera.camera

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Optimized frame-reseeded, luminance-weighted film grain processor.
 * Applies stronger organic grain in shadows/midtones while keeping bright highlights clean,
 * using a zero-allocation Xorshift32 PRNG.
 */
object LuminanceGrainProcessor {

    fun apply(
        source: Bitmap,
        amount: Float = 0.22f,
        seed: Int = (System.nanoTime() xor (System.nanoTime() ushr 32)).toInt(),
    ): Bitmap {
        val w = source.width
        val h = source.height
        val s = amount.coerceIn(0f, 1f)
        if (w <= 0 || h <= 0 || s <= 0.001f || source.isRecycled) return source

        val src = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)
        val out = IntArray(src.size)
        var rng = if (seed == 0) 0x6D2B79F5 else seed
        val maxDelta = s * 38f

        for (i in src.indices) {
            val c = src[i]
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            val luma = (r * 0.2126f + g * 0.7152f + b * 0.0722f) / 255f
            // Bell curve peaking near midtones with shadow floor so deep shadows keep natural grain.
            val bell = sqrt((4f * luma * (1f - luma)).coerceIn(0f, 1f)) * (1.15f - luma * 0.55f)
            val midWeight = maxOf(bell, 0.35f * (1f - luma))

            rng = rng xor (rng shl 13)
            rng = rng xor (rng ushr 17)
            rng = rng xor (rng shl 5)
            val n = ((rng and 0xFFFF) / 32767.5f) - 1f
            val delta = (n * maxDelta * midWeight).roundToInt()

            out[i] = Color.argb(
                Color.alpha(c),
                (r + delta).coerceIn(0, 255),
                (g + delta).coerceIn(0, 255),
                (b + delta).coerceIn(0, 255),
            )
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }
}
