package com.hinnka.mycamera.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import com.hinnka.mycamera.camera.DeviceCapabilityProfile
import com.hinnka.mycamera.camera.ModeUpgradesSuite
import com.hinnka.mycamera.nativebridge.RustImageEngine
import com.hinnka.mycamera.utils.PLog
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * Offline TFLite runner for the bundled `night_models/night_v2.tflite` (6.9 MB)
 * and `night_models/night_v3.tflite` (6.9 MB) low-light enhancement models.
 */
object NightBundledModelRunner {
    private const val TAG = "NightBundledModelRunner"

    @Volatile
    private var loadedAsset: String? = null
    @Volatile
    private var interpreter: Interpreter? = null

    @Synchronized
    private fun ensureInterpreter(context: Context, assetPath: String): Interpreter? {
        if (interpreter != null && loadedAsset == assetPath) return interpreter
        close()
        return try {
            val mapped: MappedByteBuffer = context.assets.openFd(assetPath).use { afd ->
                FileInputStream(afd.fileDescriptor).use { fis ->
                    fis.channel.map(FileChannel.MapMode.READ_ONLY, afd.startOffset, afd.declaredLength)
                }
            }
            val opts = Interpreter.Options().setNumThreads(4)
            Interpreter(mapped, opts).also {
                interpreter = it
                loadedAsset = assetPath
                PLog.i(TAG, "Loaded bundled $assetPath")
            }
        } catch (e: Throwable) {
            PLog.w(TAG, "Failed to load $assetPath: ${e.message}")
            null
        }
    }

    /** Enhances [source] using overlapping-tile bundled Night V2 or V3; returns [source] unchanged on failure. */
    fun enhance(
        context: Context,
        source: Bitmap,
        choice: String = "V3",
        blendStrength: Float = 0.65f,
    ): Bitmap {
        if (source.isRecycled) return source
        val res = DeviceCapabilityProfile.current()?.resources
        if (res != null && (res.lowMemory || res.backoffScale <= 0.25f)) return source
        val assetPath = ModeUpgradesSuite.resolveNightBundledAsset(choice)
        return synchronized(this) {
            val interp = ensureInterpreter(context, assetPath) ?: return@synchronized source
            val enhanced = TiledTfliteImageRunner.runTiledRgb(interp = interp, source = source, blendStrength = blendStrength)
            // Step 6: strip isolated high-ISO hot pixels & chroma speckles in parallel Rust
            if (enhanced !== source && !enhanced.isRecycled && enhanced.width.toLong() * enhanced.height.toLong() <= 8_000_000L) {
                runCatching {
                    val w = enhanced.width
                    val h = enhanced.height
                    val px = IntArray(w * h)
                    enhanced.getPixels(px, 0, w, 0, 0, w, h)
                    if (RustImageEngine.removeHotPixelsAndCleanChromaInPlace(px, w, h, hotThreshold = 42f)) {
                        val cleaned = if (enhanced.isMutable) enhanced else enhanced.copy(Bitmap.Config.ARGB_8888, true)
                        if (cleaned != null) {
                            cleaned.setPixels(px, 0, w, 0, 0, w, h)
                            if (cleaned !== enhanced && !enhanced.isRecycled) enhanced.recycle()
                            return@synchronized cleaned
                        }
                    }
                }
            }
            enhanced
        }
    }

    @Synchronized
    fun close() {
        runCatching { interpreter?.close() }
        interpreter = null
        loadedAsset = null
    }
}
