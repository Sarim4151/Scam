package com.hinnka.mycamera.raw

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.sqrt

/**
 * Corner-to-center lens aberration correction (lateral chromatic aberration R/B scaling
 * and subtle radial corner sharpness recovery) with full bounds safety.
 */
data class LensAberrationProfile(
    val lensId: String = "default",
    val redScale: Float = 1.0005f,
    val blueScale: Float = 0.9995f,
    val cornerSharpen: Float = 0.14f,
) {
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
                val rx = (cx + dx * rScale).toInt().coerceIn(0, w - 1)
                val ry = (cy + dy * rScale).toInt().coerceIn(0, h - 1)
                val bx = (cx + dx * bScale).toInt().coerceIn(0, w - 1)
                val by = (cy + dy * bScale).toInt().coerceIn(0, h - 1)

                val center = src[row + x]
                var r = Color.red(src[ry * w + rx])
                var g = Color.green(center)
                var b = Color.blue(src[by * w + bx])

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
