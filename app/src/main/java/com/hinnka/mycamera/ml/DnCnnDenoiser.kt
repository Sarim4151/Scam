package com.hinnka.mycamera.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import com.hinnka.mycamera.camera.DeviceCapabilityProfile
import com.hinnka.mycamera.utils.PLog
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * Lightweight offline TFLite denoiser backed by bundled `assets/dncnn.tflite` (2.12 MB).
 * Inspects tensor shapes dynamically, normalizes HARDWARE bitmaps safely, and blends
 * cleanly at full speed with automatic RAM pressure backoff.
 */
object DnCnnDenoiser {
    private const val TAG = "DnCnnDenoiser"
    const val ASSET_PATH = "dncnn.tflite"

    @Volatile
    private var interpreter: Interpreter? = null
    @Volatile
    private var initFailed = false

    fun isAvailable(context: Context): Boolean = runCatching {
        context.assets.openFd(ASSET_PATH).use { it.declaredLength > 1024L }
    }.getOrDefault(false)

    @Synchronized
    private fun ensureInterpreter(context: Context): Interpreter? {
        interpreter?.let { return it }
        if (initFailed) return null
        return try {
            val mapped: MappedByteBuffer = context.assets.openFd(ASSET_PATH).use { afd ->
                FileInputStream(afd.fileDescriptor).use { fis ->
                    fis.channel.map(FileChannel.MapMode.READ_ONLY, afd.startOffset, afd.declaredLength)
                }
            }
            val opt = NpuDelegateHelper.buildOptimizedOptions(preferNpu = true)
            val built = runCatching {
                val created = Interpreter(mapped, opt.options)
                try {
                    created.allocateTensors()
                    created
                } catch (t: Throwable) {
                    runCatching { created.close() }
                    throw t
                }
            }
            val interp = built.getOrElse {
                mapped.rewind()
                val perfThreads = com.hinnka.mycamera.camera.ProcessorAcceleratorProfile.current().performanceThreads
                val fallbackOpts = Interpreter.Options().setUseXNNPACK(true).setNumThreads(perfThreads)
                val fallback = Interpreter(mapped, fallbackOpts)
                try {
                    fallback.allocateTensors()
                    fallback
                } catch (t: Throwable) {
                    runCatching { fallback.close() }
                    throw t
                }
            }
            interp.also {
                interpreter = it
                PLog.i(TAG, "Loaded bundled $ASSET_PATH successfully (backend=${if (built.isSuccess) opt.backend.label else "XNNPACK_CPU"})")
            }
        } catch (oom: OutOfMemoryError) {
            PLog.w(TAG, "OOM loading $ASSET_PATH (will retry later): ${oom.message}")
            null
        } catch (e: Throwable) {
            PLog.w(TAG, "Failed to load $ASSET_PATH: ${e.message}")
            initFailed = true
            null
        }
    }

    /**
     * Runs overlapping-tile feathered DnCNN denoising with safe fallback returning [source] on failure.
     * Supports both 3-channel RGB models and bundled 1-channel luma `dncnn.tflite` (`[1, 256, 256, 1]`).
     */
    fun denoise(context: Context, source: Bitmap, blendStrength: Float = 0.75f): Bitmap {
        if (source.isRecycled) return source
        val res = DeviceCapabilityProfile.current()?.resources
        if (res != null && (res.lowMemory || res.backoffScale <= 0.25f)) return source
        val strength = blendStrength.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.75f
        if (strength <= 0.01f) return source
        return synchronized(this) {
            val interp = ensureInterpreter(context) ?: return@synchronized source
            val shape = runCatching { interp.getInputTensor(0).shape() }.getOrNull()
            val channels = if (shape != null && shape.size == 4) shape[3] else 3
            if (channels == 1 && shape != null && shape.size == 4) {
                runTiledLuma(interp, shape[1], shape[2], source, strength)
            } else {
                TiledTfliteImageRunner.runTiledRgb(interp = interp, source = source, blendStrength = strength)
            }
        }
    }

    /**
     * Overlapping-tile BT.601 luma denoiser for 1-channel `[1, H, W, 1]` FLOAT32 DnCNN models.
     * Applies `deltaY = yDenoised - yOrig` evenly to R/G/B so chroma and hues stay untouched.
     */
    private fun runTiledLuma(
        interp: Interpreter,
        tileHRaw: Int,
        tileWRaw: Int,
        source: Bitmap,
        strength: Float,
    ): Bitmap {
        val tileH = tileHRaw.coerceIn(32, 512)
        val tileW = tileWRaw.coerceIn(32, 512)
        val sw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE) {
            source.copy(Bitmap.Config.ARGB_8888, false) ?: return source
        } else {
            source
        }
        val ownSw = sw !== source
        try {
            val w = sw.width
            val h = sw.height
            if (w < 8 || h < 8) return source
            val srcPx = IntArray(w * h)
            sw.getPixels(srcPx, 0, w, 0, 0, w, h)
            val accDelta = FloatArray(w * h)
            val accW = FloatArray(w * h)

            val overlap = 24.coerceAtMost(minOf(tileW, tileH) / 4)
            val stepX = (tileW - overlap).coerceAtLeast(16)
            val stepY = (tileH - overlap).coerceAtLeast(16)
            val tileElems = tileW * tileH
            val inBuf = ByteBuffer.allocateDirect(tileElems * 4).order(ByteOrder.nativeOrder())
            val outBuf = ByteBuffer.allocateDirect(tileElems * 4).order(ByteOrder.nativeOrder())
            val tileY = FloatArray(tileElems)

            var y0 = 0
            while (y0 < h) {
                val th = minOf(tileH, h - y0)
                var x0 = 0
                while (x0 < w) {
                    val tw = minOf(tileW, w - x0)
                    inBuf.rewind()
                    for (ty in 0 until tileH) {
                        val sy = (y0 + ty.coerceAtMost(th - 1)) * w
                        for (tx in 0 until tileW) {
                            val p = srcPx[sy + x0 + tx.coerceAtMost(tw - 1)]
                            val luma = (0.299f * ((p ushr 16) and 0xFF) +
                                0.587f * ((p ushr 8) and 0xFF) +
                                0.114f * (p and 0xFF)) / 255f
                            tileY[ty * tileW + tx] = luma
                            inBuf.putFloat(luma)
                        }
                    }
                    inBuf.rewind()
                    outBuf.rewind()
                    val ok = runCatching {
                        interp.run(inBuf, outBuf)
                        true
                    }.getOrDefault(false)
                    if (!ok) return source

                    outBuf.rewind()
                    for (ty in 0 until th) {
                        val wy = when {
                            overlap <= 0 -> 1f
                            y0 > 0 && ty < overlap -> (ty + 1f) / (overlap + 1f)
                            y0 + th < h && ty >= th - overlap -> (th - ty).toFloat() / (overlap + 1f)
                            else -> 1f
                        }
                        val rowOff = (y0 + ty) * w
                        val tRow = ty * tileW
                        for (tx in 0 until tw) {
                            val wx = when {
                                overlap <= 0 -> 1f
                                x0 > 0 && tx < overlap -> (tx + 1f) / (overlap + 1f)
                                x0 + tw < w && tx >= tw - overlap -> (tw - tx).toFloat() / (overlap + 1f)
                                else -> 1f
                            }
                            val wt = (wx * wy).coerceAtLeast(0.01f)
                            val yIn = tileY[tRow + tx]
                            val yOutRaw = outBuf.getFloat((tRow + tx) * 4)
                            val yOut = if (yOutRaw.isFinite()) yOutRaw.coerceIn(0f, 1f) else yIn
                            val di = rowOff + x0 + tx
                            accDelta[di] += (yOut - yIn) * wt
                            accW[di] += wt
                        }
                    }
                    if (x0 + tileW >= w) break
                    x0 += stepX
                }
                if (y0 + tileH >= h) break
                y0 += stepY
            }

            val outPx = IntArray(w * h)
            val scale = 255f * strength
            for (i in srcPx.indices) {
                val p = srcPx[i]
                val invW = if (accW[i] > 0f) 1f / accW[i] else 0f
                val delta = (accDelta[i] * invW) * scale
                val r = (((p ushr 16) and 0xFF) + delta + 0.5f).toInt().coerceIn(0, 255)
                val g = (((p ushr 8) and 0xFF) + delta + 0.5f).toInt().coerceIn(0, 255)
                val b = ((p and 0xFF) + delta + 0.5f).toInt().coerceIn(0, 255)
                outPx[i] = (p and (0xFF shl 24)) or (r shl 16) or (g shl 8) or b
            }
            return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setPixels(outPx, 0, w, 0, 0, w, h)
            }
        } catch (t: Throwable) {
            PLog.w(TAG, "DnCNN luma tiled inference failed, returning original: ${t.message}")
            return source
        } finally {
            if (ownSw && !sw.isRecycled) sw.recycle()
        }
    }

    @Synchronized
    fun close() {
        runCatching { interpreter?.close() }
        interpreter = null
        initFailed = false
    }
}
