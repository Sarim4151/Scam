package com.hinnka.mycamera.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kotlin.math.abs

/**
 * Hugin `align_image_stack`-inspired exposure-invariant Median Threshold Bitmap (MTB)
 * translational frame aligner for handheld HDR brackets and multi-frame stacks.
 * Works reliably even across large -2 / 0 / +2 EV exposure differences.
 */
object ExposureFusionAligner {

    data class Shift(val dx: Int, val dy: Int, val errorRatio: Float)

    private fun toMtb(bitmap: Bitmap, targetWidth: Int): Triple<Int, Int, ByteArray> {
        val scale = targetWidth.toFloat() / bitmap.width.coerceAtLeast(1)
        val tw = targetWidth.coerceAtLeast(16)
        val th = (bitmap.height * scale).toInt().coerceAtLeast(16)
        val scaled = Bitmap.createScaledBitmap(bitmap, tw, th, true)
        return try {
            val px = IntArray(tw * th)
            scaled.getPixels(px, 0, tw, 0, 0, tw, th)
            val hist = IntArray(256)
            val lumas = IntArray(px.size)
            for (i in px.indices) {
                val c = px[i]
                val y = ((Color.red(c) * 77 + Color.green(c) * 150 + Color.blue(c) * 29) shr 8).coerceIn(0, 255)
                lumas[i] = y
                hist[y]++
            }
            // Find median intensity
            val half = px.size / 2
            var acc = 0
            var median = 128
            for (v in 0..255) {
                acc += hist[v]
                if (acc >= half) {
                    median = v
                    break
                }
            }
            // 1 = above median, -1 = below median, 0 = within exclusion band (+/- 4)
            val mtb = ByteArray(px.size) { i ->
                val d = lumas[i] - median
                when {
                    d > 4 -> 1
                    d < -4 -> -1
                    else -> 0
                }
            }
            Triple(tw, th, mtb)
        } finally {
            if (scaled !== bitmap && !scaled.isRecycled) scaled.recycle()
        }
    }

    /**
     * Estimates optimal full-resolution translation `(dx, dy)` to align [target] onto [reference]
     * using a 3-level coarse-to-fine MTB pyramid.
     */
    fun estimateShift(reference: Bitmap, target: Bitmap): Shift {
        if (reference.isRecycled || target.isRecycled) return Shift(0, 0, 1f)
        val pyramidWidths = intArrayOf(64, 128, 256)
        var estDx = 0
        var estDy = 0
        var bestErr = 1f

        for ((level, pw) in pyramidWidths.withIndex()) {
            val (rw, rh, refMtb) = toMtb(reference, pw)
            val (tw, th, tgtMtb) = toMtb(target, pw)
            val searchRadius = if (level == 0) 6 else 2
            val startDx = estDx * (if (level == 0) 1 else 2)
            val startDy = estDy * (if (level == 0) 1 else 2)

            var bestLocalDx = startDx
            var bestLocalDy = startDy
            var minDiff = Long.MAX_VALUE
            var totalValid = 1L

            for (dy in startDy - searchRadius..startDy + searchRadius) {
                for (dx in startDx - searchRadius..startDx + searchRadius) {
                    var diff = 0L
                    var valid = 0L
                    for (y in 4 until rh - 4) {
                        val ty = y + dy
                        if (ty < 0 || ty >= th) continue
                        val rOff = y * rw
                        val tOff = ty * tw
                        for (x in 4 until rw - 4) {
                            val tx = x + dx
                            if (tx < 0 || tx >= tw) continue
                            val rv = refMtb[rOff + x]
                            val tv = tgtMtb[tOff + tx]
                            if (rv != 0.toByte() && tv != 0.toByte()) {
                                valid++
                                if (rv != tv) diff++
                            }
                        }
                    }
                    if (valid > 64 && diff < minDiff) {
                        minDiff = diff
                        totalValid = valid
                        bestLocalDx = dx
                        bestLocalDy = dy
                    }
                }
            }
            estDx = bestLocalDx
            estDy = bestLocalDy
            bestErr = if (totalValid > 0) minDiff.toFloat() / totalValid.toFloat() else 1f
        }

        val scaleBack = reference.width.toFloat() / pyramidWidths.last().toFloat()
        return Shift(
            dx = (estDx * scaleBack).toInt(),
            dy = (estDy * scaleBack).toInt(),
            errorRatio = bestErr,
        )
    }

    /**
     * Returns a copy of [target] shifted to align with [reference].
     */
    fun alignToReference(reference: Bitmap, target: Bitmap): Pair<Bitmap, Shift> {
        val shift = estimateShift(reference, target)
        if (abs(shift.dx) <= 1 && abs(shift.dy) <= 1) {
            return target to shift
        }
        val out = Bitmap.createBitmap(reference.width, reference.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(target, -shift.dx.toFloat(), -shift.dy.toFloat(), paint)
        return out to shift
    }
}
