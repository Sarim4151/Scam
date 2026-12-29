package com.hinnka.mycamera.ml

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import com.hinnka.mycamera.utils.PLog
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

/**
 * Shared true overlapping-tile TFLite RGB runner with feathered linear blend weights
 * (zero tile seams). Supports NHWC/NCHW layouts and FLOAT32/UINT8/INT8 tensors.
 * Caller must hold the interpreter lock while calling [runTiledRgb].
 */
object TiledTfliteImageRunner {
    private const val TAG = "TiledTfliteImageRunner"

    fun runTiledRgb(
        interp: Interpreter,
        source: Bitmap,
        blendStrength: Float = 0.72f,
        maxWorkEdge: Int = 1536,
    ): Bitmap {
        if (source.isRecycled || source.width < 8 || source.height < 8) return source
        var safeCopy: Bitmap? = null
        var workScaled: Bitmap? = null
        return try {
            val inTensor = interp.getInputTensor(0)
            val outTensor = interp.getOutputTensor(0)
            val inShape = inTensor.shape()
            val outShape = outTensor.shape()
            if (inShape.size != 4 || outShape.size != 4) return source

            val nchw = inShape[1] == 3 && inShape[3] != 3
            val tileH = (if (nchw) inShape[2] else inShape[1]).takeIf { it in 32..1024 } ?: 256
            val tileW = (if (nchw) inShape[3] else inShape[2]).takeIf { it in 32..1024 } ?: 256
            val channels = if (nchw) inShape[1] else inShape[3]
            if (channels != 3) return source

            val inType = inTensor.dataType()
            val outType = outTensor.dataType()
            if (inType != DataType.FLOAT32 && inType != DataType.UINT8 && inType != DataType.INT8) return source
            if (outType != DataType.FLOAT32 && outType != DataType.UINT8 && outType != DataType.INT8) return source
            val outC = if (nchw) outShape[1] else outShape[3]
            val outH = if (nchw) outShape[2] else outShape[1]
            val outW = if (nchw) outShape[3] else outShape[2]
            if (outC != 3 || outH != tileH || outW != tileW) return source
            val isFloatIn = inType == DataType.FLOAT32
            val isFloatOut = outType == DataType.FLOAT32
            val inQuant = inTensor.quantizationParams()
            val outQuant = outTensor.quantizationParams()

            val base = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE) {
                source.copy(Bitmap.Config.ARGB_8888, false)?.also { safeCopy = it } ?: return source
            } else source

            val srcMax = max(base.width, base.height)
            val work = if (srcMax > maxWorkEdge) {
                val scale = maxWorkEdge.toFloat() / srcMax.toFloat()
                val nw = max(tileW, (base.width * scale).toInt())
                val nh = max(tileH, (base.height * scale).toInt())
                Bitmap.createScaledBitmap(base, nw, nh, true).also { workScaled = it }
            } else base

            val w = work.width
            val h = work.height
            val n = w * h
            val srcPx = IntArray(n)
            work.getPixels(srcPx, 0, w, 0, 0, w, h)

            val accR = FloatArray(n)
            val accG = FloatArray(n)
            val accB = FloatArray(n)
            val accW = FloatArray(n)

            val overlapY = (tileH / 6).coerceIn(16, 48)
            val overlapX = (tileW / 6).coerceIn(16, 48)
            val strideY = max(1, tileH - overlapY)
            val strideX = max(1, tileW - overlapX)

            val yStarts = buildTileStarts(h, tileH, strideY)
            val xStarts = buildTileStarts(w, tileW, strideX)

            val tileN = tileW * tileH
            val bytesPerIn = if (isFloatIn) 4 else 1
            val bytesPerOut = if (isFloatOut) 4 else 1
            val inBuf = ByteBuffer.allocateDirect(tileN * 3 * bytesPerIn).order(ByteOrder.nativeOrder())
            val outBuf = ByteBuffer.allocateDirect(tileN * 3 * bytesPerOut).order(ByteOrder.nativeOrder())
            val tileR = FloatArray(tileN)
            val tileG = FloatArray(tileN)
            val tileB = FloatArray(tileN)

            val featherW = FloatArray(tileW) { x ->
                val dEdge = min(x, tileW - 1 - x).toFloat()
                ((dEdge + 1f) / overlapX.toFloat()).coerceIn(0.05f, 1f)
            }
            val featherH = FloatArray(tileH) { y ->
                val dEdge = min(y, tileH - 1 - y).toFloat()
                ((dEdge + 1f) / overlapY.toFloat()).coerceIn(0.05f, 1f)
            }

            for (y0 in yStarts) {
                for (x0 in xStarts) {
                    // Fill input tile (border-replicated padding if image < tile)
                    for (ty in 0 until tileH) {
                        val sy = (y0 + ty).coerceIn(0, h - 1)
                        val row = sy * w
                        for (tx in 0 until tileW) {
                            val sx = (x0 + tx).coerceIn(0, w - 1)
                            val p = srcPx[row + sx]
                            val idx = ty * tileW + tx
                            tileR[idx] = ((p shr 16) and 0xFF) / 255f
                            tileG[idx] = ((p shr 8) and 0xFF) / 255f
                            tileB[idx] = (p and 0xFF) / 255f
                        }
                    }

                    inBuf.clear()
                    if (nchw) {
                        for (i in 0 until tileN) writeSample(inBuf, tileR[i], inType, inQuant.scale, inQuant.zeroPoint)
                        for (i in 0 until tileN) writeSample(inBuf, tileG[i], inType, inQuant.scale, inQuant.zeroPoint)
                        for (i in 0 until tileN) writeSample(inBuf, tileB[i], inType, inQuant.scale, inQuant.zeroPoint)
                    } else {
                        for (i in 0 until tileN) {
                            writeSample(inBuf, tileR[i], inType, inQuant.scale, inQuant.zeroPoint)
                            writeSample(inBuf, tileG[i], inType, inQuant.scale, inQuant.zeroPoint)
                            writeSample(inBuf, tileB[i], inType, inQuant.scale, inQuant.zeroPoint)
                        }
                    }
                    inBuf.rewind()
                    outBuf.clear()
                    interp.run(inBuf, outBuf)
                    outBuf.rewind()

                    if (nchw) {
                        val outR = FloatArray(tileN) { readSample(outBuf, outType, outQuant.scale, outQuant.zeroPoint) }
                        val outG = FloatArray(tileN) { readSample(outBuf, outType, outQuant.scale, outQuant.zeroPoint) }
                        val outB = FloatArray(tileN) { readSample(outBuf, outType, outQuant.scale, outQuant.zeroPoint) }
                        for (ty in 0 until tileH) {
                            val dy = y0 + ty
                            if (dy !in 0 until h) continue
                            val wy = featherH[ty]
                            val dstRow = dy * w
                            val srcRow = ty * tileW
                            for (tx in 0 until tileW) {
                                val dx = x0 + tx
                                if (dx !in 0 until w) continue
                                val wt = wy * featherW[tx]
                                val si = srcRow + tx
                                val di = dstRow + dx
                                accR[di] += outR[si] * wt
                                accG[di] += outG[si] * wt
                                accB[di] += outB[si] * wt
                                accW[di] += wt
                            }
                        }
                    } else {
                        for (ty in 0 until tileH) {
                            val dy = y0 + ty
                            val wy = featherH[ty]
                            for (tx in 0 until tileW) {
                                val r = readSample(outBuf, outType, outQuant.scale, outQuant.zeroPoint)
                                val g = readSample(outBuf, outType, outQuant.scale, outQuant.zeroPoint)
                                val b = readSample(outBuf, outType, outQuant.scale, outQuant.zeroPoint)
                                val dx = x0 + tx
                                if (dy !in 0 until h || dx !in 0 until w) continue
                                val wt = wy * featherW[tx]
                                val di = dy * w + dx
                                accR[di] += r * wt
                                accG[di] += g * wt
                                accB[di] += b * wt
                                accW[di] += wt
                            }
                        }
                    }
                }
            }

            val alpha = blendStrength.coerceIn(0f, 1f)
            val inv = 1f - alpha
            val outPx = IntArray(n)
            for (i in 0 until n) {
                val denom = accW[i].takeIf { it > 1e-5f } ?: 1f
                val nr = (accR[i] / denom).let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0f } * 255f
                val ng = (accG[i] / denom).let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0f } * 255f
                val nb = (accB[i] / denom).let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0f } * 255f
                val orig = srcPx[i]
                val r = (nr * alpha + ((orig shr 16) and 0xFF) * inv).toInt().coerceIn(0, 255)
                val g = (ng * alpha + ((orig shr 8) and 0xFF) * inv).toInt().coerceIn(0, 255)
                val b = (nb * alpha + (orig and 0xFF) * inv).toInt().coerceIn(0, 255)
                outPx[i] = Color.argb(255, r, g, b)
            }

            val outWork = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setPixels(outPx, 0, w, 0, 0, w, h)
            }
            if (w == base.width && h == base.height) {
                outWork
            } else {
                Bitmap.createScaledBitmap(outWork, base.width, base.height, true).also {
                    if (it !== outWork && !outWork.isRecycled) outWork.recycle()
                }
            }
        } catch (e: Throwable) {
            PLog.w(TAG, "Tiled TFLite inference skipped: ${e.message}")
            source
        } finally {
            workScaled?.let { if (it !== source && it !== safeCopy && !it.isRecycled) it.recycle() }
            safeCopy?.let { if (it !== source && !it.isRecycled) it.recycle() }
        }
    }

    private fun buildTileStarts(dim: Int, tile: Int, stride: Int): List<Int> {
        if (dim <= tile) return listOf(0)
        val list = mutableListOf<Int>()
        var p = 0
        while (p + tile < dim) {
            list += p
            p += stride
        }
        list += (dim - tile)
        return list.distinct()
    }

    private fun writeSample(buf: ByteBuffer, v01: Float, type: DataType, scale: Float, zeroPoint: Int) {
        when (type) {
            DataType.FLOAT32 -> buf.putFloat(v01)
            DataType.UINT8 -> {
                val q = if (scale > 0f) kotlin.math.round(v01 / scale + zeroPoint).toInt() else kotlin.math.round(v01 * 255f).toInt()
                buf.put(q.coerceIn(0, 255).toByte())
            }
            DataType.INT8 -> {
                val q = if (scale > 0f) kotlin.math.round(v01 / scale + zeroPoint).toInt() else kotlin.math.round(v01 * 255f - 128f).toInt()
                buf.put(q.coerceIn(-128, 127).toByte())
            }
            else -> buf.putFloat(v01)
        }
    }

    private fun readSample(buf: ByteBuffer, type: DataType, scale: Float, zeroPoint: Int): Float = when (type) {
        DataType.FLOAT32 -> buf.float
        DataType.UINT8 -> {
            val q = buf.get().toInt() and 0xFF
            if (scale > 0f) (q - zeroPoint) * scale else q / 255f
        }
        DataType.INT8 -> {
            val q = buf.get().toInt()
            if (scale > 0f) (q - zeroPoint) * scale else (q + 128) / 255f
        }
        else -> buf.float
    }
}
