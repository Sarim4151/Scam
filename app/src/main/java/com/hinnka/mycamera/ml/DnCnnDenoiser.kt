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
            val opts = Interpreter.Options().setNumThreads(4)
            Interpreter(mapped, opts).also {
                interpreter = it
                PLog.i(TAG, "Loaded bundled $ASSET_PATH successfully")
            }
        } catch (e: Throwable) {
            PLog.w(TAG, "Failed to load $ASSET_PATH: ${e.message}")
            initFailed = true
            null
        }
    }

    /**
     * Runs tiled or whole-frame DnCNN denoising with safe fallback returning [source] on failure.
     */
    fun denoise(context: Context, source: Bitmap, blendStrength: Float = 0.75f): Bitmap {
        if (source.isRecycled) return source
        val res = DeviceCapabilityProfile.current()?.resources
        if (res != null && (res.lowMemory || res.backoffScale <= 0.25f)) return source
        var safeCopy: Bitmap? = null
        var scaled: Bitmap? = null
        return synchronized(this) {
            val interp = ensureInterpreter(context) ?: return@synchronized source
            try {
            val base = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE) {
                source.copy(Bitmap.Config.ARGB_8888, false)?.also { safeCopy = it } ?: return source
            } else source

            val inShape = interp.getInputTensor(0).shape() // [1, H, W, C] or [1, C, H, W]
            if (inShape.size != 4) return source
            val nchw = inShape[1] == 3 && inShape[3] != 3
            val inH = (if (nchw) inShape[2] else inShape[1]).takeIf { it > 0 } ?: 256
            val inW = (if (nchw) inShape[3] else inShape[2]).takeIf { it > 0 } ?: 256
            val channels = if (nchw) inShape[1] else inShape[3]
            if (channels != 3) return source

            val work = if (base.width == inW && base.height == inH) base else {
                Bitmap.createScaledBitmap(base, inW, inH, true).also { scaled = it }
            }
            val n = inW * inH
            val px = IntArray(n)
            work.getPixels(px, 0, inW, 0, 0, inW, inH)

            val inBuf = ByteBuffer.allocateDirect(n * 3 * 4).order(ByteOrder.nativeOrder())
            if (nchw) {
                for (c in 0 until 3) {
                    val shift = (2 - c) * 8
                    for (i in 0 until n) inBuf.putFloat(((px[i] shr shift) and 0xFF) / 255f)
                }
            } else {
                for (i in 0 until n) {
                    val p = px[i]
                    inBuf.putFloat(((p shr 16) and 0xFF) / 255f)
                    inBuf.putFloat(((p shr 8) and 0xFF) / 255f)
                    inBuf.putFloat((p and 0xFF) / 255f)
                }
            }
            inBuf.rewind()
            val outBuf = ByteBuffer.allocateDirect(n * 3 * 4).order(ByteOrder.nativeOrder())
            interp.run(inBuf, outBuf)
            outBuf.rewind()

            val alpha = blendStrength.coerceIn(0f, 1f)
            val inv = 1f - alpha
            val outPx = IntArray(n)
            if (nchw) {
                val arr = FloatArray(n * 3)
                outBuf.asFloatBuffer().get(arr)
                for (i in 0 until n) {
                    val r = (arr[i].coerceIn(0f, 1f) * 255f * alpha + ((px[i] shr 16) and 0xFF) * inv).toInt().coerceIn(0, 255)
                    val g = (arr[n + i].coerceIn(0f, 1f) * 255f * alpha + ((px[i] shr 8) and 0xFF) * inv).toInt().coerceIn(0, 255)
                    val b = (arr[2 * n + i].coerceIn(0f, 1f) * 255f * alpha + (px[i] and 0xFF) * inv).toInt().coerceIn(0, 255)
                    outPx[i] = Color.argb(255, r, g, b)
                }
            } else {
                for (i in 0 until n) {
                    val nr = outBuf.float.coerceIn(0f, 1f) * 255f
                    val ng = outBuf.float.coerceIn(0f, 1f) * 255f
                    val nb = outBuf.float.coerceIn(0f, 1f) * 255f
                    val r = (nr * alpha + ((px[i] shr 16) and 0xFF) * inv).toInt().coerceIn(0, 255)
                    val g = (ng * alpha + ((px[i] shr 8) and 0xFF) * inv).toInt().coerceIn(0, 255)
                    val b = (nb * alpha + (px[i] and 0xFF) * inv).toInt().coerceIn(0, 255)
                    outPx[i] = Color.argb(255, r, g, b)
                }
            }

            val denoisedSmall = Bitmap.createBitmap(inW, inH, Bitmap.Config.ARGB_8888).apply {
                setPixels(outPx, 0, inW, 0, 0, inW, inH)
            }
            if (inW == base.width && inH == base.height) {
                denoisedSmall
            } else {
                Bitmap.createScaledBitmap(denoisedSmall, base.width, base.height, true).also {
                    if (it !== denoisedSmall && !denoisedSmall.isRecycled) denoisedSmall.recycle()
                }
            }
        } catch (e: Throwable) {
            PLog.w(TAG, "DnCNN inference skipped: ${e.message}")
            source
        } finally {
            scaled?.let { if (it !== source && it !== safeCopy && !it.isRecycled) it.recycle() }
            safeCopy?.let { if (it !== source && !it.isRecycled) it.recycle() }
        }
        }
    }

    @Synchronized
    fun close() {
        runCatching { interpreter?.close() }
        interpreter = null
    }
}
