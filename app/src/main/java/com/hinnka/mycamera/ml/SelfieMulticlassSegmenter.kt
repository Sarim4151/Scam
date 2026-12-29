package com.hinnka.mycamera.ml

import android.content.Context
import android.graphics.Bitmap
import com.hinnka.mycamera.utils.PLog
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * Runs the bundled MediaPipe 6-class `selfie_multiclass_256x256.tflite` model lazily on demand.
 * Produces separate probability masks (0..1) for:
 *   0 = background, 1 = hair, 2 = body skin, 3 = face skin, 4 = clothes, 5 = accessories.
 */
object SelfieMulticlassSegmenter {
    private const val TAG = "SelfieMulticlass"
    private const val ASSET_PATH = "ml_models/selfie_multiclass_256x256.tflite"
    private const val SIZE = 256
    private const val NUM_CLASSES = 6

    data class Masks(
        val width: Int,
        val height: Int,
        val background: FloatArray,
        val hair: FloatArray,
        val bodySkin: FloatArray,
        val faceSkin: FloatArray,
        val clothes: FloatArray,
        val accessories: FloatArray,
    )

    private val lock = Any()
    private var interpreter: Interpreter? = null
    private var initFailed = false

    fun isAvailable(context: Context): Boolean = runCatching {
        context.assets.open(ASSET_PATH).use { true }
    }.getOrDefault(false)

    private fun ensureInterpreter(context: Context): Interpreter? = synchronized(lock) {
        if (interpreter != null) return interpreter
        if (initFailed) return null
        return try {
            val mapped = mapAsset(context, ASSET_PATH)
            val opts = Interpreter.Options().setNumThreads(2)
            Interpreter(mapped, opts).also { interpreter = it }
        } catch (e: Exception) {
            PLog.w(TAG, "Failed to load $ASSET_PATH: ${e.message}")
            initFailed = true
            null
        }
    }

    private fun mapAsset(context: Context, assetPath: String): MappedByteBuffer {
        return context.assets.openFd(assetPath).use { afd ->
            FileInputStream(afd.fileDescriptor).use { fis ->
                fis.channel.map(FileChannel.MapMode.READ_ONLY, afd.startOffset, afd.declaredLength)
            }
        }
    }

    fun segment(context: Context, source: Bitmap): Masks? {
        if (source.isRecycled) return null
        val interp = ensureInterpreter(context) ?: return null
        var safeSrc: Bitmap? = null
        var scaled: Bitmap? = null
        return try {
            safeSrc = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE) {
                source.copy(Bitmap.Config.ARGB_8888, false) ?: return null
            } else null
            val base = safeSrc ?: source
            scaled = if (base.width == SIZE && base.height == SIZE) base else Bitmap.createScaledBitmap(base, SIZE, SIZE, true)
            val px = IntArray(SIZE * SIZE)
            scaled.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
            val input = ByteBuffer.allocateDirect(SIZE * SIZE * 3 * 4).order(ByteOrder.nativeOrder())
            for (c in px) {
                input.putFloat(((c shr 16) and 0xFF) / 255f)
                input.putFloat(((c shr 8) and 0xFF) / 255f)
                input.putFloat((c and 0xFF) / 255f)
            }
            input.rewind()
            val output = Array(1) { Array(SIZE) { Array(SIZE) { FloatArray(NUM_CLASSES) } } }
            synchronized(lock) {
                if (interpreter !== interp) return null
                interp.run(input, output)
            }
            val total = SIZE * SIZE
            val bg = FloatArray(total)
            val hair = FloatArray(total)
            val body = FloatArray(total)
            val face = FloatArray(total)
            val clothes = FloatArray(total)
            val acc = FloatArray(total)
            for (y in 0 until SIZE) {
                val rowOff = y * SIZE
                for (x in 0 until SIZE) {
                    val cls = output[0][y][x]
                    val idx = rowOff + x
                    bg[idx] = cls[0]
                    hair[idx] = cls[1]
                    body[idx] = cls[2]
                    face[idx] = cls[3]
                    clothes[idx] = cls[4]
                    acc[idx] = cls[5]
                }
            }
            Masks(SIZE, SIZE, bg, hair, body, face, clothes, acc)
        } catch (e: Exception) {
            PLog.w(TAG, "Selfie multiclass inference failed: ${e.message}")
            null
        } finally {
            scaled?.let { if (it !== source && it !== safeSrc && !it.isRecycled) it.recycle() }
            safeSrc?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    fun release() = synchronized(lock) {
        runCatching { interpreter?.close() }
        interpreter = null
    }
}
