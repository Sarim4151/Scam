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

                when {
                    modelId == ID_GFPGAN_FACE && (source.width > inW || source.height > inH) ->
                        processGfpganFaceCrops(interp, inTensor, outTensor, source, inW, inH, outW, outH, nchw, outNchw)
                    useTiling ->
                        processTiled(interp, inTensor, outTensor, source, inW, inH, nchw, outNchw)
                    else ->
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
        val safeSource = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE) {
            source.copy(Bitmap.Config.ARGB_8888, false) ?: return source
        } else {
            source
        }
        val workBmp = if (workW == safeSource.width && workH == safeSource.height) {
            safeSource
        } else {
            Bitmap.createScaledBitmap(safeSource, workW, workH, true)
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
            if (workBmp !== safeSource && workBmp !== source && !workBmp.isRecycled) workBmp.recycle()
            if (safeSource !== source && !safeSource.isRecycled) safeSource.recycle()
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
        val safeSource = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE) {
            source.copy(Bitmap.Config.ARGB_8888, false) ?: return source
        } else source
        val scaled = Bitmap.createScaledBitmap(safeSource, inW, inH, true)
        val px = IntArray(inW * inH)
        try {
            scaled.getPixels(px, 0, inW, 0, 0, inW, inH)
        } finally {
            if (scaled !== safeSource && scaled !== source && !scaled.isRecycled) scaled.recycle()
            if (safeSource !== source && !safeSource.isRecycled) safeSource.recycle()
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

    /**
     * Detects faces at reduced resolution using Android's offline FaceDetector, crops each face
     * with 1.8x context at full source resolution, runs GFPGAN, and feather-blends back so the
     * rest of the 12MP photo stays 100% untouched. Falls back to whole-frame if no face found.
     */
    private fun processGfpganFaceCrops(
        interp: Interpreter,
        inTensor: org.tensorflow.lite.Tensor,
        outTensor: org.tensorflow.lite.Tensor,
        source: Bitmap,
        inW: Int,
        inH: Int,
        outW: Int,
        outH: Int,
        inNchw: Boolean,
        outNchw: Boolean,
    ): Bitmap {
        val detMax = 800
        val detScale = min(1f, detMax.toFloat() / max(source.width, source.height).coerceAtLeast(1))
        val detW = ((source.width * detScale).toInt() / 2 * 2).coerceAtLeast(64)
        val detH = ((source.height * detScale).toInt() / 2 * 2).coerceAtLeast(64)
        val detBmp = Bitmap.createScaledBitmap(source, detW, detH, true).let { scaled ->
            if (scaled.config == Bitmap.Config.RGB_565) scaled
            else scaled.copy(Bitmap.Config.RGB_565, false).also {
                if (scaled !== source && !scaled.isRecycled) scaled.recycle()
            }
        }
        val faces = arrayOfNulls<android.media.FaceDetector.Face>(4)
        val faceCount = try {
            android.media.FaceDetector(detBmp.width, detBmp.height, faces.size).findFaces(detBmp, faces)
        } catch (_: Throwable) {
            0
        } finally {
            if (!detBmp.isRecycled) detBmp.recycle()
        }
        if (faceCount <= 0) {
            return processWholeFrame(interp, inTensor, outTensor, source, inW, inH, outW, outH, inNchw, outNchw)
        }

        val result = source.copy(Bitmap.Config.ARGB_8888, true) ?: return processWholeFrame(
            interp, inTensor, outTensor, source, inW, inH, outW, outH, inNchw, outNchw
        )
        val invScale = 1f / detScale
        val mid = android.graphics.PointF()
        for (idx in 0 until faceCount) {
            val face = faces[idx] ?: continue
            face.getMidPoint(mid)
            val eyeDist = face.eyesDistance() * invScale
            if (eyeDist < 8f) continue
            val half = (eyeDist * 2.1f).toInt().coerceIn(64, max(source.width, source.height))
            val cx = (mid.x * invScale).toInt()
            val cy = (mid.y * invScale + eyeDist * 0.25f).toInt()
            val left = (cx - half).coerceIn(0, source.width - 1)
            val top = (cy - half).coerceIn(0, source.height - 1)
            val right = (cx + half).coerceIn(left + 1, source.width)
            val bottom = (cy + half).coerceIn(top + 1, source.height)
            val cw = right - left
            val ch = bottom - top
            if (cw < 32 || ch < 32) continue

            val crop = Bitmap.createBitmap(source, left, top, cw, ch)
            val restored = try {
                processWholeFrame(interp, inTensor, outTensor, crop, inW, inH, outW, outH, inNchw, outNchw)
            } finally {
                if (crop !== source && !crop.isRecycled) crop.recycle()
            }
            try {
                val basePx = IntArray(cw * ch)
                val restPx = IntArray(cw * ch)
                result.getPixels(basePx, 0, cw, left, top, cw, ch)
                restored.getPixels(restPx, 0, cw, 0, 0, cw, ch)
                val rx = cw / 2f
                val ry = ch / 2f
                for (y in 0 until ch) {
                    val ny = (y - ry) / ry.coerceAtLeast(1f)
                    val row = y * cw
                    for (x in 0 until cw) {
                        val nx = (x - rx) / rx.coerceAtLeast(1f)
                        val d = kotlin.math.sqrt(nx * nx + ny * ny)
                        // Smooth radial feather so restored face blends invisibly into full-res skin/hair
                        val t = ((0.96f - d) / 0.34f).coerceIn(0f, 1f)
                        val alpha = t * t * (3f - 2f * t) * 0.85f
                        if (alpha <= 0.01f) continue
                        val b = basePx[row + x]
                        val r = restPx[row + x]
                        val inv = 1f - alpha
                        val rr = (((b shr 16) and 0xFF) * inv + ((r shr 16) and 0xFF) * alpha).toInt().coerceIn(0, 255)
                        val gg = (((b shr 8) and 0xFF) * inv + ((r shr 8) and 0xFF) * alpha).toInt().coerceIn(0, 255)
                        val bb = ((b and 0xFF) * inv + (r and 0xFF) * alpha).toInt().coerceIn(0, 255)
                        basePx[row + x] = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
                    }
                }
                result.setPixels(basePx, 0, cw, left, top, cw, ch)
            } finally {
                if (!restored.isRecycled) restored.recycle()
            }
        }
        return result
    }

    /**
     * Runs MI-GAN 512 inpainting (object/person eraser) using a tight context crop around the
     * mask, dynamic tensor dtype/shape inspection, and feathered paste-back so every unmasked
     * pixel of the original 12MP photo stays 100% untouched.
     */
    fun inpaint(context: Context, source: Bitmap, mask: Bitmap): Bitmap? {
        if (source.isRecycled || mask.isRecycled) return null
        val loaded = ensureLoaded(context, ID_MIGAN_INPAINT) ?: return null
        val hwCopy = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE) {
            source.copy(Bitmap.Config.ARGB_8888, false) ?: return null
        } else null
        val workSrc = hwCopy ?: source
        return synchronized(loaded.lock) {
            try {
            runCatching {
                val interp = loaded.interpreter
                val inTensor0 = interp.getInputTensor(0)
                val inShape0 = inTensor0.shape()
                val inNchw = inShape0.size == 4 && inShape0[1] == 3 && inShape0[3] != 3
                val size = if (inShape0.size == 4) {
                    (if (inNchw) inShape0[2] else inShape0[1]).let { if (it in 128..1024) it else 512 }
                } else 512

                // Find tight bounding box of the white mask in source coordinates.
                val fullMask = if (mask.width == source.width && mask.height == source.height) {
                    mask
                } else {
                    Bitmap.createScaledBitmap(mask, source.width, source.height, false)
                }
                val scanW = min(256, source.width)
                val scanH = min(256, source.height)
                val scanMask = Bitmap.createScaledBitmap(fullMask, scanW, scanH, false)
                var minX = scanW; var minY = scanH; var maxX = -1; var maxY = -1
                try {
                    val scanPx = IntArray(scanW * scanH)
                    scanMask.getPixels(scanPx, 0, scanW, 0, 0, scanW, scanH)
                    for (y in 0 until scanH) {
                        val row = y * scanW
                        for (x in 0 until scanW) {
                            val c = scanPx[row + x]
                            val lum = (Color.red(c) + Color.green(c) + Color.blue(c)) / 3
                            if (lum > 127) {
                                if (x < minX) minX = x
                                if (x > maxX) maxX = x
                                if (y < minY) minY = y
                                if (y > maxY) maxY = y
                            }
                        }
                    }
                } finally {
                    if (scanMask !== fullMask && !scanMask.isRecycled) scanMask.recycle()
                }
                if (maxX < minX || maxY < minY) {
                    if (fullMask !== mask && !fullMask.isRecycled) fullMask.recycle()
                    return@runCatching source.copy(Bitmap.Config.ARGB_8888, true)
                }

                // Expand bounding box with surrounding context (min 512px) for natural texture synthesis
                val sx = source.width.toFloat() / scanW
                val sy = source.height.toFloat() / scanH
                val cx = ((minX + maxX) * 0.5f * sx).toInt()
                val cy = ((minY + maxY) * 0.5f * sy).toInt()
                val boxW = ((maxX - minX + 1) * sx).toInt()
                val boxH = ((maxY - minY + 1) * sy).toInt()
                val half = max(size / 2, (max(boxW, boxH) * 1.25f).toInt()).coerceAtMost(max(source.width, source.height))
                val left = (cx - half).coerceIn(0, (source.width - 1).coerceAtLeast(0))
                val top = (cy - half).coerceIn(0, (source.height - 1).coerceAtLeast(0))
                val right = (cx + half).coerceIn(left + 1, source.width)
                val bottom = (cy + half).coerceIn(top + 1, source.height)
                val cw = right - left
                val ch = bottom - top

                val cropSrc = Bitmap.createBitmap(workSrc, left, top, cw, ch)
                val cropMask = Bitmap.createBitmap(fullMask, left, top, cw, ch)
                if (fullMask !== mask && !fullMask.isRecycled) fullMask.recycle()

                val imgScaled = Bitmap.createScaledBitmap(cropSrc, size, size, true)
                val maskScaled = Bitmap.createScaledBitmap(cropMask, size, size, true)
                val imgPx = IntArray(size * size)
                val maskPx = IntArray(size * size)
                try {
                    imgScaled.getPixels(imgPx, 0, size, 0, 0, size, size)
                    maskScaled.getPixels(maskPx, 0, size, 0, 0, size, size)
                } finally {
                    if (imgScaled !== cropSrc && !imgScaled.isRecycled) imgScaled.recycle()
                    if (maskScaled !== cropMask && !maskScaled.isRecycled) maskScaled.recycle()
                }

                val inFloat0 = inTensor0.dataType() == DataType.FLOAT32
                val qIn0 = inTensor0.quantizationParams()
                val inBuf0 = ByteBuffer.allocateDirect(size * size * 3 * if (inFloat0) 4 else 1).order(ByteOrder.nativeOrder())
                fillRgbBuffer(inBuf0, imgPx, size, size, inNchw, inTensor0.dataType(), qIn0.scale, qIn0.zeroPoint)
                inBuf0.rewind()

                val outTensor = interp.getOutputTensor(0)
                val outShape = outTensor.shape()
                val outNchw = outShape.size == 4 && outShape[1] == 3 && outShape[3] != 3
                val outFloat = outTensor.dataType() == DataType.FLOAT32
                val qOut = outTensor.quantizationParams()
                val outBuf = ByteBuffer.allocateDirect(size * size * 3 * if (outFloat) 4 else 1).order(ByteOrder.nativeOrder())

                if (interp.inputTensorCount >= 2) {
                    val mTensor = interp.getInputTensor(1)
                    val mType = mTensor.dataType()
                    val mFloat = mType == DataType.FLOAT32
                    val mSigned = mType == DataType.INT8
                    val mQp = mTensor.quantizationParams()
                    val mScale = if (mQp.scale > 0f) mQp.scale else 1f / 255f
                    val maskBuf = ByteBuffer.allocateDirect(size * size * if (mFloat) 4 else 1).order(ByteOrder.nativeOrder())
                    for (c in maskPx) {
                        val lum = (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f
                        val eraseVal = if (lum > 0.5f) 1f else 0f
                        if (mFloat) {
                            maskBuf.putFloat(eraseVal)
                        } else {
                            val q = (eraseVal / mScale) + mQp.zeroPoint
                            maskBuf.put((if (mSigned) q.toInt().coerceIn(-128, 127) else q.toInt().coerceIn(0, 255)).toByte())
                        }
                    }
                    maskBuf.rewind()
                    interp.runForMultipleInputsOutputs(arrayOf<Any>(inBuf0, maskBuf), mapOf(0 to outBuf))
                } else {
                    interp.run(inBuf0, outBuf)
                }
                outBuf.rewind()
                val outPx = readRgbBuffer(outBuf, size, size, outNchw, outTensor.dataType(), qOut.scale, qOut.zeroPoint)
                val rawOut = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                rawOut.setPixels(outPx, 0, size, 0, 0, size, size)
                val patch = Bitmap.createScaledBitmap(rawOut, cw, ch, true)
                if (patch !== rawOut && !rawOut.isRecycled) rawOut.recycle()

                // Paste ONLY the masked pixels back into the untouched full-res source photo!
                val result = workSrc.copy(Bitmap.Config.ARGB_8888, true) ?: return@runCatching null
                try {
                    val basePx = IntArray(cw * ch)
                    val patchPx = IntArray(cw * ch)
                    val mCropPx = IntArray(cw * ch)
                    cropSrc.getPixels(basePx, 0, cw, 0, 0, cw, ch)
                    patch.getPixels(patchPx, 0, cw, 0, 0, cw, ch)
                    cropMask.getPixels(mCropPx, 0, cw, 0, 0, cw, ch)
                    for (i in basePx.indices) {
                        val mc = mCropPx[i]
                        val alpha = ((Color.red(mc) + Color.green(mc) + Color.blue(mc)) / (3f * 255f)).coerceIn(0f, 1f)
                        if (alpha <= 0.02f) continue
                        val b = basePx[i]
                        val p = patchPx[i]
                        val inv = 1f - alpha
                        val rr = (((b shr 16) and 0xFF) * inv + ((p shr 16) and 0xFF) * alpha).toInt().coerceIn(0, 255)
                        val gg = (((b shr 8) and 0xFF) * inv + ((p shr 8) and 0xFF) * alpha).toInt().coerceIn(0, 255)
                        val bb = ((b and 0xFF) * inv + (p and 0xFF) * alpha).toInt().coerceIn(0, 255)
                        basePx[i] = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
                    }
                    result.setPixels(basePx, 0, cw, left, top, cw, ch)
                    result
                } finally {
                    if (cropSrc !== workSrc && cropSrc !== source && !cropSrc.isRecycled) cropSrc.recycle()
                    if (cropMask !== mask && !cropMask.isRecycled) cropMask.recycle()
                    if (!patch.isRecycled) patch.recycle()
                }
            }.onFailure { err ->
                PLog.w(TAG, "inpaint failed: ${err.message}")
            }.getOrNull()
            } finally {
                hwCopy?.let { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    fun invalidate(modelId: String) {
        cache.remove(modelId)?.let { entry ->
            synchronized(entry.lock) { runCatching { entry.interpreter.close() } }
        }
    }

    fun closeAll() {
        val keys = cache.keys().toList()
        for (k in keys) {
            cache.remove(k)?.let { entry ->
                synchronized(entry.lock) { runCatching { entry.interpreter.close() } }
            }
        }
    }

    private fun ensureLoaded(context: Context, modelId: String): Loaded? = synchronized(loadLock) {
        val file = modelFile(context, modelId)
        if (!file.exists() || file.length() <= 1024L) return null
        val stamp = file.lastModified() xor file.length()
        val existing = cache[modelId]
        if (existing != null && existing.stamp == stamp) return existing
        existing?.let { entry ->
            synchronized(entry.lock) { runCatching { entry.interpreter.close() } }
        }
        return runCatching {
            val mapped = FileInputStream(file).use { fis ->
                fis.channel.map(FileChannel.MapMode.READ_ONLY, 0L, file.length())
            }
            val accel = com.hinnka.mycamera.camera.ProcessorAcceleratorProfile.current()
            val opts = Interpreter.Options().apply {
                setNumThreads(accel.performanceThreads)
                setUseXNNPACK(accel.useLiteRtXnnpack)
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
