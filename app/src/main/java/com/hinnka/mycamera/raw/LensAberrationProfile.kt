package com.hinnka.mycamera.raw

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.sqrt

/**
 * Corner-to-center lens aberration correction using bilinear sampling for symmetric
 * lateral chromatic aberration R/B scaling and gentle radial corner sharpness recovery.
 */
data class LensAberrationProfile(
    val lensId: String = "default",
    val redScale: Float = 1.0005f,
    val blueScale: Float = 0.9995f,
    val cornerSharpen: Float = 0.14f,
) {
    private fun sampleBilinearChannel(src: IntArray, w: Int, h: Int, fx: Float, fy: Float, isRed: Boolean): Int {
        val x = fx.coerceIn(0f, (w - 1).toFloat())
        val y = fy.coerceIn(0f, (h - 1).toFloat())
        val x0 = x.toInt()
        val y0 = y.toInt()
        val x1 = (x0 + 1).coerceAtMost(w - 1)
        val y1 = (y0 + 1).coerceAtMost(h - 1)
        val dx = x - x0
        val dy = y - y0
        fun ch(p: Int): Float = (if (isRed) Color.red(p) else Color.blue(p)).toFloat()
        val c00 = ch(src[y0 * w + x0])
        val c10 = ch(src[y0 * w + x1])
        val c01 = ch(src[y1 * w + x0])
        val c11 = ch(src[y1 * w + x1])
        val top = c00 + (c10 - c00) * dx
        val bot = c01 + (c11 - c01) * dx
        return (top + (bot - top) * dy + 0.5f).toInt().coerceIn(0, 255)
    }

    fun apply(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        if (w < 8 || h < 8 || source.isRecycled) return source

        val src = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)
        val out = IntArray(src.size)
        val cx = w * 0.5f
        val cy = h * 0.5f
        val maxR = sqrt(cx * cx + cy * cy).coerceAtLeast(1f)
        val rScale = redScale.coerceIn(0.990f, 1.010f)
        val bScale = blueScale.coerceIn(0.990f, 1.010f)
        val cs = cornerSharpen.coerceIn(0f, 0.45f)

        for (y in 0 until h) {
            val row = y * w
            val dy = y - cy
            for (x in 0 until w) {
                val dx = x - cx
                val center = src[row + x]
                var r = sampleBilinearChannel(src, w, h, cx + dx * rScale, cy + dy * rScale, isRed = true)
                var g = Color.green(center)
                var b = sampleBilinearChannel(src, w, h, cx + dx * bScale, cy + dy * bScale, isRed = false)

                if (cs > 0f && x > 0 && x < w - 1 && y > 0 && y < h - 1) {
                    val normR = (sqrt(dx * dx + dy * dy) / maxR).coerceIn(0f, 1f)
                    val k = cs * normR * normR
                    if (k > 0.01f) {
                        val avgG = (Color.green(src[row + x - 1]) + Color.green(src[row + x + 1]) +
                            Color.green(src[row - w + x]) + Color.green(src[row + w + x])) shr 2
                        val dg = ((g - avgG) * k).toInt()
                        r = (r + dg).coerceIn(0, 255)
                        g = (g + dg).coerceIn(0, 255)
                        b = (b + dg).coerceIn(0, 255)
                    }
                }
                out[row + x] = Color.argb(Color.alpha(center), r, g, b)
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }
}
