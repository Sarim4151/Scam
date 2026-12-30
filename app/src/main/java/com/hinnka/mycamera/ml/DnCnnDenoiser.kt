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
     */
    fun denoise(context: Context, source: Bitmap, blendStrength: Float = 0.75f): Bitmap {
        if (source.isRecycled) return source
        val res = DeviceCapabilityProfile.current()?.resources
        if (res != null && (res.lowMemory || res.backoffScale <= 0.25f)) return source
        return synchronized(this) {
            val interp = ensureInterpreter(context) ?: return@synchronized source
            TiledTfliteImageRunner.runTiledRgb(interp = interp, source = source, blendStrength = blendStrength)
        }
    }

    @Synchronized
    fun close() {
        runCatching { interpreter?.close() }
        interpreter = null
        initFailed = false
    }
}
