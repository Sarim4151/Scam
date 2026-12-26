package com.hinnka.mycamera.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.hinnka.mycamera.utils.PLog
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min

/**
 * Dedicated mmap-backed LiteRT/TFLite runner for specialized `image-to-image` & inpainting models
 * downloaded via [ModelCatalog] into `filesDir/ml_catalog_downloads/`:
 * - `nafnet_sidd_width32_fp16` (AI Denoise — tiled full-detail)
 * - `nafnet_gopro_width32_fp16` (AI Motion Deblur — tiled full-detail)
 * - `gfpgan_v14_fp16` (AI Face Restoration)
 * - `zerodce_512_fp16` (Neural Low-Light Enhancement — tiled full-detail)
 * - `dewarpnet_litert` (Document Perspective Unwarp)
 * - `migan_512_places2_fp16` (Mask-Guided Object/Person Eraser Inpainting)
 *
 * Uses `FileChannel.MapMode.READ_ONLY` + XNNPACK (2 threads), handles NHWC/NCHW and
 * FLOAT32/UINT8/INT8 tensors safely, and performs overlapping feathered tiling for denoise/deblur
 * so 12MP photos stay crisp instead of getting squashed down to a blurry 512px thumbnail.
 */
object SpecializedImageRestoreRunner {
    private const val TAG = "SpecializedRestore"
    private const val DOWNLOAD_DIR = "ml_catalog_downloads"

    const val ID_NAFNET_DENOISE = "nafnet_sidd_width32_fp16"
    const val ID_NAFNET_DEBLUR = "nafnet_gopro_width32_fp16"
    const val ID_GFPGAN_FACE = "gfpgan_v14_fp16"
    const val ID_ZERO_DCE = "zerodce_512_fp16"
    const val ID_DEWARPNET = "dewarpnet_litert"
    const val ID_MIGAN_INPAINT = "migan_512_places2_fp16"

    private val TILED_FULL_DETAIL_MODELS = setOf(ID_NAFNET_DENOISE, ID_NAFNET_DEBLUR, ID_ZERO_DCE)

    private class Loaded(val stamp: Long, val interpreter: Interpreter, val lock: Any = Any())

    private val cache = ConcurrentHashMap<String, Loaded>()
    private val loadLock = Any()

    fun modelFile(context: Context, modelId: String): File =
        File(File(context.applicationContext.filesDir, DOWNLOAD_DIR), "$modelId.tflite")

    fun isModelAvailable(context: Context, modelId: String): Boolean =
        modelFile(context, modelId).let { it.exists() && it.length() > 1024L }

    /**
     * Runs a single-image restoration/enhancement model. Full-frame models (NAFNet Denoise/Deblur,
     * Zero-DCE) use overlapping feathered tiles to preserve full detail and text sharpness.
     */
    fun processImage(context: Context, modelId: String, source: Bitmap): Bitmap? {
        if (source.isRecycled) return null
        val loaded = ensureLoaded(context, modelId) ?: return null
        return synchronized(loaded.lock) {
            runCatching {
                val interp = loaded.interpreter
                val inTensor = interp.getInputTensor(0)
                val inShape = inTensor.shape()
                if (inShape.size != 4) return@runCatching null
                val nchw = inShape[1] == 3 && inShape[3] != 3
                val inH = (if (nchw) inShape[2] else inShape[1]).let { if (it in 32..1024) it else 512 }
                val inW = (if (nchw) inShape[3] else inShape[2]).let { if (it in 32..1024) it else 512 }
                val outTensor = interp.getOutputTensor(0)
                val outShape = outTensor.shape()
                val outNchw = outShape.size == 4 && outShape[1] == 3 && outShape[3] != 3
                val outH = if (outShape.size == 4) (if (outNchw) outShape[2] else outShape[1]).let { if (it in 32..2048) it else inH } else inH
                val outW = if (outShape.size == 4) (if (outNchw) outShape[3] else outShape[2]).let { if (it in 32..2048) it else inW } else inW

                val useTiling = modelId in TILED_FULL_DETAIL_MODELS &&
                    inW == outW && inH == outH &&
                    (source.width > inW || source.height > inH)

                if (useTiling) {
                    processTiled(interp, inTensor, outTensor, source, inW, inH, nchw, outNchw)
                } else {
                    processWholeFrame(interp, inTensor, outTensor, source, inW, inH, outW, outH, nchw, outNchw)
                }
            }.onFailure { err ->
                PLog.w(TAG, "processImage($modelId) failed: ${err.message}")
            }.getOrNull()
        }
    }

    private fun processTiled(
        interp: Interpreter,
        inTensor: org.tensorflow.lite.Tensor,
        outTensor: org.tensorflow.lite.Tensor,
        source: Bitmap,
        tileW: Int,
        tileH: Int,
        inNchw: Boolean,
        outNchw: Boolean,
    ): Bitmap {
        // Cap working resolution to 1600px long edge on mobile so tiled CPU inference finishes quickly
        // while staying ~10x sharper than squashing the entire 12MP photo to a single 512px square.
        val maxLong = 1600
        val srcLong = max(source.width, source.height)
        val scale = if (srcLong > maxLong) maxLong.toFloat() / srcLong else 1f
        val workW = max(tileW, (source.width * scale).toInt())
        val workH = max(tileH, (source.height * scale).toInt())
        val workBmp = if (workW == source.width && workH == source.height) {
            source
        } else {
            Bitmap.createScaledBitmap(source, workW, workH, true)
        }
        try {
            val workPx = IntArray(workW * workH)
            workBmp.getPixels(workPx, 0, workW, 0, 0, workW, workH)

            val rAcc = FloatArray(workW * workH)
            val gAcc = FloatArray(workW * workH)
            val bAcc = FloatArray(workW * workH)
            val wAcc = FloatArray(workW * workH)

            val overlap = min(32, min(tileW, tileH) / 6).coerceAtLeast(8)
            val stepX = (tileW - overlap).coerceAtLeast(1)
            val stepY = (tileH - overlap).coerceAtLeast(1)

            val inFloat = inTensor.dataType() == DataType.FLOAT32
            val outFloat = outTensor.dataType() == DataType.FLOAT32
            val qIn = inTensor.quantizationParams()
            val qOut = outTensor.quantizationParams()
            val inBuf = ByteBuffer.allocateDirect(tileW * tileH * 3 * if (inFloat) 4 else 1)
                .order(ByteOrder.nativeOrder())
            val outBuf = ByteBuffer.allocateDirect(tileW * tileH * 3 * if (outFloat) 4 else 1)
                .order(ByteOrder.nativeOrder())
            val tilePx = IntArray(tileW * tileH)

            val xs = buildTileStarts(workW, tileW, stepX)
            val ys = buildTileStarts(workH, tileH, stepY)
            for (ty in ys) {
                for (tx in xs) {
                    for (row in 0 until tileH) {
                        System.arraycopy(workPx, (ty + row) * workW + tx, tilePx, row * tileW, tileW)
                    }
                    inBuf.clear()
                    fillRgbBuffer(inBuf, tilePx, tileW, tileH, inNchw, inTensor.dataType(), qIn.scale, qIn.zeroPoint)
                    inBuf.rewind()
                    outBuf.clear()
                    interp.run(inBuf, outBuf)
                    outBuf.rewind()
                    val outPx = readRgbBuffer(outBuf, tileW, tileH, outNchw, outTensor.dataType(), qOut.scale, qOut.zeroPoint)

                    for (row in 0 until tileH) {
                        val wy = weight1D(row, tileH, overlap, ty == 0, ty + tileH >= workH)
                        val dstRow = (ty + row) * workW
                        val srcRow = row * tileW
                        for (col in 0 until tileW) {
                            val wx = weight1D(col, tileW, overlap, tx == 0, tx + tileW >= workW)
                            val wt = wx * wy
                            val di = dstRow + tx + col
                            val c = outPx[srcRow + col]
                            rAcc[di] += ((c shr 16) and 0xFF) * wt
                            gAcc[di] += ((c shr 8) and 0xFF) * wt
                            bAcc[di] += (c and 0xFF) * wt
                            wAcc[di] += wt
                        }
                    }
                }
            }

            val finalPx = IntArray(workW * workH)
            for (i in finalPx.indices) {
                val wt = wAcc[i]
                if (wt > 1e-4f) {
                    val r = (rAcc[i] / wt + 0.5f).toInt().coerceIn(0, 255)
                    val g = (gAcc[i] / wt + 0.5f).toInt().coerceIn(0, 255)
                    val b = (bAcc[i] / wt + 0.5f).toInt().coerceIn(0, 255)
                    finalPx[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                } else {
                    finalPx[i] = workPx[i]
                }
            }
            val resultBmp = Bitmap.createBitmap(workW, workH, Bitmap.Config.ARGB_8888)
            resultBmp.setPixels(finalPx, 0, workW, 0, 0, workW, workH)
            return if (workW == source.width && workH == source.height) {
                resultBmp
            } else {
                val resized = Bitmap.createScaledBitmap(resultBmp, source.width, source.height, true)
                if (resized !== resultBmp && !resultBmp.isRecycled) resultBmp.recycle()
                resized
            }
        } finally {
            if (workBmp !== source && !workBmp.isRecycled) workBmp.recycle()
        }
    }

    private fun buildTileStarts(total: Int, tile: Int, step: Int): List<Int> {
        if (total <= tile) return listOf(0)
        val list = mutableListOf<Int>()
        var pos = 0
        while (pos + tile < total) {
            list.add(pos)
            pos += step
        }
        val last = total - tile
        if (list.isEmpty() || list.last() != last) list.add(last)
        return list
    }

    private fun weight1D(idx: Int, len: Int, overlap: Int, isFirst: Boolean, isLast: Boolean): Float {
        if (overlap <= 0) return 1f
        val left = if (!isFirst && idx < overlap) (idx + 1).toFloat() / overlap else 1f
        val right = if (!isLast && idx >= len - overlap) (len - idx).toFloat() / overlap else 1f
        return min(left, right).coerceIn(0.01f, 1f)
    }

    private fun processWholeFrame(
        interp: Interpreter,
        inTensor: org.tensorflow.lite.Tensor,
        outTensor: org.tensorflow.lite.Tensor,
        source: Bitmap,
        inW: Int,
        inH: Int,
        outW: Int,
        outH: Int,
        nchw: Boolean,
        outNchw: Boolean,
    ): Bitmap {
        val scaled = Bitmap.createScaledBitmap(source, inW, inH, true)
        val px = IntArray(inW * inH)
        try {
            scaled.getPixels(px, 0, inW, 0, 0, inW, inH)
        } finally {
            if (scaled !== source && !scaled.isRecycled) scaled.recycle()
        }
        val isFloat = inTensor.dataType() == DataType.FLOAT32
        val qIn = inTensor.quantizationParams()
        val inBuf = ByteBuffer.allocateDirect(inW * inH * 3 * if (isFloat) 4 else 1)
            .order(ByteOrder.nativeOrder())
        fillRgbBuffer(inBuf, px, inW, inH, nchw, inTensor.dataType(), qIn.scale, qIn.zeroPoint)
        inBuf.rewind()

        val outFloat = outTensor.dataType() == DataType.FLOAT32
        val outBuf = ByteBuffer.allocateDirect(outW * outH * 3 * if (outFloat) 4 else 1)
            .order(ByteOrder.nativeOrder())
        interp.run(inBuf, outBuf)
        outBuf.rewind()
        val qOut = outTensor.quantizationParams()
        val outPx = readRgbBuffer(outBuf, outW, outH, outNchw, outTensor.dataType(), qOut.scale, qOut.zeroPoint)
        val outBmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        outBmp.setPixels(outPx, 0, outW, 0, 0, outW, outH)
        return if (outW == source.width && outH == source.height) {
            outBmp
        } else {
            val resized = Bitmap.createScaledBitmap(outBmp, source.width, source.height, true)
            if (resized !== outBmp && !outBmp.isRecycled) outBmp.recycle()
            resized
        }
    }

    /** Runs MI-GAN 512 inpainting (object/person eraser). White pixels in [mask] are erased & filled. */
    fun inpaint(context: Context, source: Bitmap, mask: Bitmap): Bitmap? {
        if (source.isRecycled || mask.isRecycled) return null
        val loaded = ensureLoaded(context, ID_MIGAN_INPAINT) ?: return null
        return synchronized(loaded.lock) {
            runCatching {
                val interp = loaded.interpreter
                val size = 512
                val imgScaled = Bitmap.createScaledBitmap(source, size, size, true)
                val maskScaled = Bitmap.createScaledBitmap(mask, size, size, true)
                val imgPx = IntArray(size * size)
                val maskPx = IntArray(size * size)
                try {
                    imgScaled.getPixels(imgPx, 0, size, 0, 0, size, size)
                    maskScaled.getPixels(maskPx, 0, size, 0, 0, size, size)
                } finally {
                    if (imgScaled !== source && !imgScaled.isRecycled) imgScaled.recycle()
                    if (maskScaled !== mask && !maskScaled.isRecycled) maskScaled.recycle()
                }
                val inTensor0 = interp.getInputTensor(0)
                val inCount = interp.inputTensorCount
                val inBuf0 = ByteBuffer.allocateDirect(size * size * 3 * 4).order(ByteOrder.nativeOrder())
                fillRgbBuffer(inBuf0, imgPx, size, size, inTensor0.shape().let { it.size == 4 && it[1] == 3 }, DataType.FLOAT32, 1f, 0)
                inBuf0.rewind()
                val outTensor = interp.getOutputTensor(0)
                val outNchw = outTensor.shape().let { it.size == 4 && it[1] == 3 }
                val outBuf = ByteBuffer.allocateDirect(size * size * 3 * 4).order(ByteOrder.nativeOrder())

                if (inCount >= 2) {
                    val maskBuf = ByteBuffer.allocateDirect(size * size * 4).order(ByteOrder.nativeOrder())
                    for (c in maskPx) {
                        val lum = (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f
                        maskBuf.putFloat(if (lum > 0.5f) 1f else 0f)
                    }
                    maskBuf.rewind()
                    interp.runForMultipleInputsOutputs(arrayOf<Any>(inBuf0, maskBuf), mapOf(0 to outBuf))
                } else {
                    interp.run(inBuf0, outBuf)
                }
                outBuf.rewind()
                val outPx = readRgbBuffer(outBuf, size, size, outNchw, DataType.FLOAT32, 1f, 0)
                val rawOut = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                rawOut.setPixels(outPx, 0, size, 0, 0, size, size)
                val resized = Bitmap.createScaledBitmap(rawOut, source.width, source.height, true)
                if (resized !== rawOut && !rawOut.isRecycled) rawOut.recycle()
                resized
            }.onFailure { err ->
                PLog.w(TAG, "inpaint failed: ${err.message}")
            }.getOrNull()
        }
    }

    fun invalidate(modelId: String) {
        cache.remove(modelId)?.let { runCatching { it.interpreter.close() } }
    }

    fun closeAll() {
        val keys = cache.keys().toList()
        for (k in keys) {
            cache.remove(k)?.let { runCatching { it.interpreter.close() } }
        }
    }

    private fun ensureLoaded(context: Context, modelId: String): Loaded? = synchronized(loadLock) {
        val file = modelFile(context, modelId)
        if (!file.exists() || file.length() <= 1024L) return null
        val stamp = file.lastModified() xor file.length()
        val existing = cache[modelId]
        if (existing != null && existing.stamp == stamp) return existing
        existing?.let { runCatching { it.interpreter.close() } }
        return runCatching {
            val mapped = FileInputStream(file).use { fis ->
                fis.channel.map(FileChannel.MapMode.READ_ONLY, 0L, file.length())
            }
            val opts = Interpreter.Options().apply {
                setNumThreads(2)
                setUseXNNPACK(true)
            }
            val interp = Interpreter(mapped, opts)
            Loaded(stamp, interp).also { cache[modelId] = it }
        }.onFailure { err ->
            PLog.w(TAG, "Failed to load $modelId: ${err.message}")
        }.getOrNull()
    }

    private fun fillRgbBuffer(
        buf: ByteBuffer,
        px: IntArray,
        w: Int,
        h: Int,
        nchw: Boolean,
        dataType: DataType,
        scale: Float,
        zeroPoint: Int,
    ) {
        val plane = w * h
        val isFloat = dataType == DataType.FLOAT32
        val isSigned = dataType == DataType.INT8
        fun writeVal(v: Float) {
            if (isFloat) {
                buf.putFloat(v)
            } else {
                val s = if (scale > 0f) scale else 1f / 255f
                val q = (v / s) + zeroPoint
                buf.put((if (isSigned) q.toInt().coerceIn(-128, 127) else q.toInt().coerceIn(0, 255)).toByte())
            }
        }
        if (nchw) {
            for (cIdx in 0..2) {
                val shift = when (cIdx) { 0 -> 16; 1 -> 8; else -> 0 }
                for (i in 0 until plane) {
                    writeVal(((px[i] shr shift) and 0xFF) / 255f)
                }
            }
        } else {
            for (i in 0 until plane) {
                val c = px[i]
                for (shift in intArrayOf(16, 8, 0)) {
                    writeVal(((c shr shift) and 0xFF) / 255f)
                }
            }
        }
    }

    private fun readRgbBuffer(
        buf: ByteBuffer,
        w: Int,
        h: Int,
        nchw: Boolean,
        dataType: DataType,
        scale: Float,
        zeroPoint: Int,
    ): IntArray {
        val plane = w * h
        val total = plane * 3
        val isFloat = dataType == DataType.FLOAT32
        val isSigned = dataType == DataType.INT8
        val raw = FloatArray(total)
        var minV = Float.POSITIVE_INFINITY
        var maxV = Float.NEGATIVE_INFINITY
        for (i in 0 until total) {
            val v = if (isFloat) {
                buf.getFloat()
            } else {
                val s = if (scale > 0f) scale else 1f / 255f
                val q = if (isSigned) buf.get().toInt() else (buf.get().toInt() and 0xFF)
                (q - zeroPoint) * s
            }
            raw[i] = v
            if (v < minV) minV = v
            if (v > maxV) maxV = v
        }
        // Determine normalization mode ONCE per frame/tile (fixes shadow banding!)
        val mode255 = maxV > 1.5f
        val modeNeg1To1 = !mode255 && minV < -0.1f
        fun toByte(v: Float): Int {
            val normalized = when {
                mode255 -> v / 255f
                modeNeg1To1 -> v * 0.5f + 0.5f
                else -> v
            }
            return (max(0f, min(1f, normalized)) * 255f + 0.5f).toInt().coerceIn(0, 255)
        }
        val out = IntArray(plane)
        if (nchw) {
            for (i in 0 until plane) {
                out[i] = (0xFF shl 24) or
                    (toByte(raw[i]) shl 16) or
                    (toByte(raw[plane + i]) shl 8) or
                    toByte(raw[plane * 2 + i])
            }
        } else {
            for (i in 0 until plane) {
                val bIdx = i * 3
                out[i] = (0xFF shl 24) or
                    (toByte(raw[bIdx]) shl 16) or
                    (toByte(raw[bIdx + 1]) shl 8) or
                    toByte(raw[bIdx + 2])
            }
        }
        return out
    }
}
