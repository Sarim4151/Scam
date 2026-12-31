package com.hinnka.mycamera.camera

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Dinesh 1.30.0 / Helicon PMax-inspired 4-level Laplacian Pyramid Focus Stacker.
 *
 * Unlike single-scale pixel blending (which bleeds blurry background halos onto sharp edges),
 * pyramid stacking decomposes every aligned slice into spatial frequency bands:
 * - High/mid detail bands (`L0..L2`) use PMax winner-take-all sharpness selection per pixel.
 * - Low-frequency base (`G3`) averages smoothly so lighting & colors stay seamless with zero blotches.
 */
object PyramidFocusStacker {

    private const val LEVELS = 4

    private class Plane(val w: Int, val h: Int, val r: FloatArray, val g: FloatArray, val b: FloatArray)

    class Session(val w0: Int, val h0: Int) {
        private val detailLevels = LEVELS - 1
        private val bestL = arrayOfNulls<Plane>(detailLevels)
        private val bestE = arrayOfNulls<FloatArray>(detailLevels)
        private var baseSum: Plane? = null
        private var frameCount = 0

        val count: Int get() = frameCount

        /**
         * Adds one ARGB pixel buffer (already focus-breathing scaled) with optional `(shiftX, shiftY)`
         * alignment directly into the 4-level Laplacian pyramid. Zero extra Bitmap copies needed.
         */
        fun addFrame(pixels: IntArray, shiftX: Int = 0, shiftY: Int = 0) {
            val n0 = w0 * h0
            if (pixels.size < n0) return

            val r0 = FloatArray(n0)
            val g0 = FloatArray(n0)
            val b0 = FloatArray(n0)
            if (shiftX == 0 && shiftY == 0) {
                for (i in 0 until n0) {
                    val c = pixels[i]
                    r0[i] = ((c shr 16) and 0xFF).toFloat()
                    g0[i] = ((c shr 8) and 0xFF).toFloat()
                    b0[i] = (c and 0xFF).toFloat()
                }
            } else {
                for (y in 0 until h0) {
                    val sy = (y - shiftY).coerceIn(0, h0 - 1)
                    val dstRow = y * w0
                    val srcRow = sy * w0
                    for (x in 0 until w0) {
                        val sx = (x - shiftX).coerceIn(0, w0 - 1)
                        val c = pixels[srcRow + sx]
                        val di = dstRow + x
                        r0[di] = ((c shr 16) and 0xFF).toFloat()
                        g0[di] = ((c shr 8) and 0xFF).toFloat()
                        b0[di] = (c and 0xFF).toFloat()
                    }
                }
            }

            val gauss = arrayOfNulls<Plane>(LEVELS)
            gauss[0] = Plane(w0, h0, r0, g0, b0)
            for (lvl in 1 until LEVELS) {
                gauss[lvl] = downsample(gauss[lvl - 1]!!)
            }

            // Accumulate smooth low-frequency base residual (no color/exposure blotches)
            val top = gauss[LEVELS - 1]!!
            val accBase = baseSum
            if (accBase == null) {
                baseSum = Plane(top.w, top.h, top.r.copyOf(), top.g.copyOf(), top.b.copyOf())
            } else {
                for (i in top.r.indices) {
                    accBase.r[i] += top.r[i]
                    accBase.g[i] += top.g[i]
                    accBase.b[i] += top.b[i]
                }
            }

            // PMax winner-take-all Laplacian selection per frequency band
            for (lvl in 0 until detailLevels) {
                val cur = gauss[lvl]!!
                val up = upsample(gauss[lvl + 1]!!, cur.w, cur.h)
                val n = cur.w * cur.h
                var bL = bestL[lvl]
                var bE = bestE[lvl]
                if (bL == null || bE == null) {
                    bL = Plane(cur.w, cur.h, FloatArray(n), FloatArray(n), FloatArray(n))
                    bE = FloatArray(n) { -1f }
                    bestL[lvl] = bL
                    bestE[lvl] = bE
                }
                for (i in 0 until n) {
                    val dr = cur.r[i] - up.r[i]
                    val dg = cur.g[i] - up.g[i]
                    val db = cur.b[i] - up.b[i]
                    val energy = abs(0.299f * dr + 0.587f * dg + 0.114f * db) +
                        0.15f * (abs(dr) + abs(dg) + abs(db))
                    if (energy > bE[i]) {
                        bE[i] = energy
                        bL.r[i] = dr
                        bL.g[i] = dg
                        bL.b[i] = db
                    }
                }
            }
            frameCount++
        }

        fun finish(): Bitmap? {
            if (frameCount < 2) return null
            val finalBase = baseSum ?: return null
            val invN = 1f / frameCount.toFloat()
            for (i in finalBase.r.indices) {
                finalBase.r[i] *= invN
                finalBase.g[i] *= invN
                finalBase.b[i] *= invN
            }

            // Reconstruct bottom-up from base residual + winning Laplacian bands
            var recon = finalBase
            for (lvl in detailLevels - 1 downTo 0) {
                val band = bestL[lvl]!!
                val up = upsample(recon, band.w, band.h)
                val n = band.w * band.h
                for (i in 0 until n) {
                    up.r[i] += band.r[i]
                    up.g[i] += band.g[i]
                    up.b[i] += band.b[i]
                }
                recon = up
            }

            val outPx = IntArray(w0 * h0) { i ->
                val r = recon.r[i].roundToInt().coerceIn(0, 255)
                val g = recon.g[i].roundToInt().coerceIn(0, 255)
                val b = recon.b[i].roundToInt().coerceIn(0, 255)
                (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            bestL.fill(null)
            bestE.fill(null)
            baseSum = null
            return Bitmap.createBitmap(w0, h0, Bitmap.Config.ARGB_8888).apply {
                setPixels(outPx, 0, w0, 0, 0, w0, h0)
            }
        }
    }

    fun merge(alignedFrames: List<Bitmap>): Bitmap? {
        val valid = alignedFrames.filter { !it.isRecycled && it.width >= 16 && it.height >= 16 }
        if (valid.isEmpty()) return null
        val w0 = valid[0].width
        val h0 = valid[0].height
        if (valid.any { it.width != w0 || it.height != h0 }) return null
        if (valid.size == 1) return valid[0].copy(Bitmap.Config.ARGB_8888, false)
        val n0 = w0.toLong() * h0.toLong()
        if (n0 > 16_800_000L) return null

        // Fast path: parallel Rust/rayon 4-level Laplacian PMax stacker (capped to avoid heap spikes)
        if (valid.size in 2..15 && n0 * valid.size.toLong() <= 24_000_000L &&
            com.hinnka.mycamera.nativebridge.RustImageEngine.isAvailable
        ) {
            val outPx = runCatching {
                val n = n0.toInt()
                val flat = IntArray(n * valid.size)
                val tmp = IntArray(n)
                valid.forEachIndexed { idx, bmp ->
                    bmp.getPixels(tmp, 0, w0, 0, 0, w0, h0)
                    System.arraycopy(tmp, 0, flat, idx * n, n)
                }
                com.hinnka.mycamera.nativebridge.RustImageEngine.pyramidFocusStack(flat, valid.size, w0, h0)
            }.getOrNull()
            if (outPx != null) {
                return Bitmap.createBitmap(w0, h0, Bitmap.Config.ARGB_8888).apply {
                    setPixels(outPx, 0, w0, 0, 0, w0, h0)
                }
            }
        }

        val session = Session(w0, h0)
        val framePx = IntArray(w0 * h0)
        for (bmp in valid) {
            bmp.getPixels(framePx, 0, w0, 0, 0, w0, h0)
            session.addFrame(framePx)
        }
        return session.finish()
    }

    private fun downsample(src: Plane): Plane {
        val nw = max(2, src.w / 2)
        val nh = max(2, src.h / 2)
        val dr = FloatArray(nw * nh)
        val dg = FloatArray(nw * nh)
        val db = FloatArray(nw * nh)
        for (y in 0 until nh) {
            val y0 = (y * 2).coerceAtMost(src.h - 1)
            val y1 = (y0 + 1).coerceAtMost(src.h - 1)
            val row0 = y0 * src.w
            val row1 = y1 * src.w
            val dstRow = y * nw
            for (x in 0 until nw) {
                val x0 = (x * 2).coerceAtMost(src.w - 1)
                val x1 = (x0 + 1).coerceAtMost(src.w - 1)
                val i00 = row0 + x0
                val i10 = row0 + x1
                val i01 = row1 + x0
                val i11 = row1 + x1
                dr[dstRow + x] = 0.25f * (src.r[i00] + src.r[i10] + src.r[i01] + src.r[i11])
                dg[dstRow + x] = 0.25f * (src.g[i00] + src.g[i10] + src.g[i01] + src.g[i11])
                db[dstRow + x] = 0.25f * (src.b[i00] + src.b[i10] + src.b[i01] + src.b[i11])
            }
        }
        return Plane(nw, nh, dr, dg, db)
    }

    private fun upsample(src: Plane, tw: Int, th: Int): Plane {
        val dr = FloatArray(tw * th)
        val dg = FloatArray(tw * th)
        val db = FloatArray(tw * th)
        val sxScale = (src.w - 1).toFloat() / max(1, tw - 1)
        val syScale = (src.h - 1).toFloat() / max(1, th - 1)
        for (y in 0 until th) {
            val fy = y * syScale
            val y0 = fy.toInt().coerceIn(0, src.h - 1)
            val y1 = (y0 + 1).coerceAtMost(src.h - 1)
            val wy = fy - y0
            val wy0 = 1f - wy
            val row0 = y0 * src.w
            val row1 = y1 * src.w
            val dstRow = y * tw
            for (x in 0 until tw) {
                val fx = x * sxScale
                val x0 = fx.toInt().coerceIn(0, src.w - 1)
                val x1 = (x0 + 1).coerceAtMost(src.w - 1)
                val wx = fx - x0
                val wx0 = 1f - wx
                val i00 = row0 + x0
                val i10 = row0 + x1
                val i01 = row1 + x0
                val i11 = row1 + x1
                dr[dstRow + x] = wy0 * (wx0 * src.r[i00] + wx * src.r[i10]) + wy * (wx0 * src.r[i01] + wx * src.r[i11])
                dg[dstRow + x] = wy0 * (wx0 * src.g[i00] + wx * src.g[i10]) + wy * (wx0 * src.g[i01] + wx * src.g[i11])
                db[dstRow + x] = wy0 * (wx0 * src.b[i00] + wx * src.b[i10]) + wy * (wx0 * src.b[i01] + wx * src.b[i11])
            }
        }
        return Plane(tw, th, dr, dg, db)
    }
}
