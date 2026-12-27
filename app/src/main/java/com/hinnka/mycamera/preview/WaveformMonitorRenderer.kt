package com.hinnka.mycamera.preview

import android.graphics.Bitmap
import android.graphics.Color

/**
 * Renders a real-time cinema Luma Waveform or RGB Parade monitor bitmap from a preview frame.
 * Zero extra dependencies; operates on small sampled frames (e.g., 160–240 px wide).
 */
object WaveformMonitorRenderer {

    enum class Mode(val label: String) {
        OFF("Off"),
        LUMA("Luma Waveform"),
        RGB_PARADE("RGB Parade"),
    }

    fun render(
        source: Bitmap,
        mode: Mode,
        outWidth: Int = 192,
        outHeight: Int = 96,
    ): Bitmap? {
        if (mode == Mode.OFF) return null
        val sw = source.width
        val sh = source.height
        if (sw < 2 || sh < 2 || outWidth < 16 || outHeight < 16) return null

        val src = IntArray(sw * sh)
        source.getPixels(src, 0, sw, 0, 0, sw, sh)
        val out = IntArray(outWidth * outHeight)
        // Translucent dark backing with subtle 25% / 50% / 75% IRE graticule lines
        val bg = 0xAA0A0A0D.toInt()
        val grid = 0x55FFFFFF
        for (i in out.indices) out[i] = bg
        listOf(0.25f, 0.50f, 0.75f).forEach { frac ->
            val gy = ((1f - frac) * (outHeight - 1)).toInt().coerceIn(0, outHeight - 1)
            val rowOff = gy * outWidth
            for (x in 0 until outWidth) out[rowOff + x] = grid
        }

        val yStep = (sh / 48).coerceAtLeast(1)
        if (mode == Mode.LUMA) {
            for (ox in 0 until outWidth) {
                val sx = (ox * sw) / outWidth
                var sy = 0
                while (sy < sh) {
                    val c = src[sy * sw + sx]
                    val luma = (Color.red(c) * 0.2126f + Color.green(c) * 0.7152f + Color.blue(c) * 0.0722f) / 255f
                    val oy = ((1f - luma.coerceIn(0f, 1f)) * (outHeight - 1)).toInt().coerceIn(0, outHeight - 1)
                    val idx = oy * outWidth + ox
                    val prev = out[idx]
                    val g = (Color.green(prev) + 42).coerceAtMost(255)
                    val r = (Color.red(prev) + 26).coerceAtMost(255)
                    val b = (Color.blue(prev) + 30).coerceAtMost(255)
                    out[idx] = Color.argb(235, r, g, b)
                    sy += yStep
                }
            }
        } else {
            val segW = (outWidth / 3).coerceAtLeast(4)
            for (ch in 0..2) {
                val xOffset = ch * segW
                for (lx in 0 until segW) {
                    val sx = (lx * sw) / segW
                    var sy = 0
                    while (sy < sh) {
                        val c = src[sy * sw + sx]
                        val v = when (ch) {
                            0 -> Color.red(c)
                            1 -> Color.green(c)
                            else -> Color.blue(c)
                        } / 255f
                        val oy = ((1f - v.coerceIn(0f, 1f)) * (outHeight - 1)).toInt().coerceIn(0, outHeight - 1)
                        val ox = (xOffset + lx).coerceIn(0, outWidth - 1)
                        val idx = oy * outWidth + ox
                        val prev = out[idx]
                        val r = if (ch == 0) (Color.red(prev) + 48).coerceAtMost(255) else Color.red(prev)
                        val g = if (ch == 1) (Color.green(prev) + 48).coerceAtMost(255) else Color.green(prev)
                        val b = if (ch == 2) (Color.blue(prev) + 52).coerceAtMost(255) else Color.blue(prev)
                        out[idx] = Color.argb(235, r, g, b)
                        sy += yStep
                    }
                }
            }
        }
        return Bitmap.createBitmap(out, outWidth, outHeight, Bitmap.Config.ARGB_8888)
    }
}
