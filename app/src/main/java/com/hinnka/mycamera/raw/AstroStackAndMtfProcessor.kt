package com.hinnka.mycamera.raw

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Deep-Sky Astrophotography & Star-Trail Stacking + Midtone Transfer Function (MTF) auto-stretch
 * inspired by OpenLiveStacker / AstroView / StarStaX.
 */
object AstroStackAndMtfProcessor {
    enum class StackMode(val label: String) {
        STAR_MEAN_CLIP("Astro Sigma-Clip"),
        STAR_TRAILS("Star Trails (Max)"),
        ;

        fun next(): StackMode = if (this == STAR_MEAN_CLIP) STAR_TRAILS else STAR_MEAN_CLIP
    }

    /**
     * Stacks linear RGB frames using either sigma-clipped mean (pinpoint stars) or
     * gap-free lighten/max blending (star trails), optionally applying MTF auto-stretch.
     */
    fun stackFrames(
        frames: List<FloatArray>,
        width: Int,
        height: Int,
        mode: StackMode,
        applyMtfStretch: Boolean = true,
    ): FloatArray {
        if (frames.isEmpty()) return FloatArray(0)
        val expected = width * height * 3
        val base = frames[0]
        if (frames.size == 1 || base.size != expected) {
            return if (applyMtfStretch) applyMtfAutoStretch(base.copyOf()) else base.copyOf()
        }

        val out = FloatArray(expected)
        when (mode) {
            StackMode.STAR_TRAILS -> {
                System.arraycopy(base, 0, out, 0, expected)
                for (f in 1 until frames.size) {
                    val cur = frames[f]
                    if (cur.size != expected) continue
                    for (i in 0 until expected) {
                        if (cur[i] > out[i]) out[i] = cur[i]
                    }
                }
            }
            StackMode.STAR_MEAN_CLIP -> {
                val counts = IntArray(expected)
                for (i in 0 until expected) {
                    out[i] = base[i]
                    counts[i] = 1
                }
                for (f in 1 until frames.size) {
                    val cur = frames[f]
                    if (cur.size != expected) continue
                    for (i in 0 until expected) {
                        val mean = out[i] / counts[i]
                        // Reject satellite/airplane trails & hot pixels (> 2.8x local mean + 0.08)
                        if (abs(cur[i] - mean) < max(0.08f, mean * 1.8f)) {
                            out[i] += cur[i]
                            counts[i]++
                        }
                    }
                }
                for (i in 0 until expected) {
                    out[i] /= counts[i].coerceAtLeast(1)
                }
            }
        }
        return if (applyMtfStretch) applyMtfAutoStretch(out) else out
    }

    /**
     * PixInsight-style Midtone Transfer Function (MTF) auto-stretch for faint night-sky detail:
     * `MTF(x, m) = ((m - 1) * x) / ((2 * m - 1) * x - m)`.
     */
    fun applyMtfAutoStretch(linearRgb: FloatArray, targetMedian: Float = 0.22f): FloatArray {
        if (linearRgb.isEmpty()) return linearRgb
        var sum = 0.0
        val step = 12
        var count = 0
        for (i in linearRgb.indices step step) {
            sum += linearRgb[i].coerceIn(0f, 1f)
            count++
        }
        val currentMedian = if (count > 0) (sum / count).toFloat().coerceIn(0.01f, 0.45f) else 0.1f
        if (currentMedian >= targetMedian) return linearRgb

        // Solve midtone balance m in (0, 0.5) to lift currentMedian -> targetMedian
        val m = (currentMedian * (targetMedian - 1f)) /
            ((2f * targetMedian - 1f) * currentMedian - targetMedian)
        val clampedM = m.coerceIn(0.05f, 0.48f)

        for (i in linearRgb.indices) {
            val x = linearRgb[i].coerceIn(0f, 1f)
            val denom = (2f * clampedM - 1f) * x - clampedM
            linearRgb[i] = if (abs(denom) > 1e-6f) {
                (((clampedM - 1f) * x) / denom).coerceIn(0f, 1f)
            } else x
        }
        return linearRgb
    }
}
