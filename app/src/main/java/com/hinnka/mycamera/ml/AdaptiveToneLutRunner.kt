package com.hinnka.mycamera.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.hinnka.mycamera.camera.ProcessorAcceleratorProfile
import com.hinnka.mycamera.utils.PLog
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.gpu.GpuDelegate
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Runs the bundled Image-Adaptive 3D LUT classifier (`assets/adaptive_tone/adaptive_srgb.tflite`)
 * with its basis LUT bank (`adaptive_srgb_basis.bin`) to predict a per-photo 3D LUT and apply
 * it with trilinear interpolation (Apache-2.0, HuiZeng/Image-Adaptive-3DLUT).
 */
object AdaptiveToneLutRunner {
    private const val TAG = "AdaptiveToneLutRunner"
    private const val MODEL_ASSET = "adaptive_tone/adaptive_srgb.tflite"
    private const val BASIS_ASSET = "adaptive_tone/adaptive_srgb_basis.bin"
    private const val LUT_DIM = 33
    private const val BASIS_COUNT = 3
    private const val CLASSIFIER_SIZE = 256

    @Volatile
    private var cachedBasis: FloatArray? = null

    @Volatile
    private var cachedInterpreter: Interpreter? = null

    @Volatile
    private var cachedGpuDelegate: GpuDelegate? = null

    private fun loadAssetBytes(context: Context, assetPath: String): ByteArray {
        return context.assets.open(assetPath).use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
            }
            out.toByteArray()
        }
    }

    @Synchronized
    private fun getInterpreter(context: Context): Interpreter? {
        cachedInterpreter?.let { return it }
        val profile = ProcessorAcceleratorProfile.current()
        val bytes = runCatching { loadAssetBytes(context, MODEL_ASSET) }.getOrNull() ?: return null
        val modelBuf = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).apply {
            put(bytes)
            rewind()
        }
        // Try GPU FP16 delegate first on capable Mali/Adreno/Xclipse GPUs, then fall back cleanly to XNNPACK CPU.
        if (profile.useLiteRtGpuFp16) {
            val gpuAttempt = runCatching {
                val delegate = GpuDelegate(GpuDelegate.Options().setPrecisionLossAllowed(true))
                val opts = Interpreter.Options().apply {
                    addDelegate(delegate)
                    setNumThreads(profile.performanceThreads)
                }
                Interpreter(modelBuf, opts).also {
                    cachedGpuDelegate = delegate
                    cachedInterpreter = it
                    PLog.i(TAG, "Initialized AdaptiveToneLutRunner with GPU FP16 (${profile.socFamily.label})")
                }
            }.onFailure {
                runCatching { cachedGpuDelegate?.close() }
                cachedGpuDelegate = null
                PLog.w(TAG, "GPU FP16 delegate unavailable, falling back to XNNPACK CPU: ${it.message}")
            }.getOrNull()
            if (gpuAttempt != null) return gpuAttempt
            modelBuf.rewind()
        }
        return runCatching {
            val options = Interpreter.Options().apply {
                setNumThreads(profile.performanceThreads)
                setUseXNNPACK(profile.useLiteRtXnnpack)
            }
            Interpreter(modelBuf, options).also {
                cachedInterpreter = it
                PLog.i(TAG, "Initialized AdaptiveToneLutRunner with CPU XNNPACK=${profile.useLiteRtXnnpack} (${profile.performanceThreads}T)")
            }
        }.onFailure {
            PLog.w(TAG, "Failed to load adaptive_srgb.tflite: ${it.message}")
        }.getOrNull()
    }

    @Synchronized
    private fun getBasis(context: Context): FloatArray? {
        cachedBasis?.let { return it }
        return runCatching {
            val bytes = loadAssetBytes(context, BASIS_ASSET)
            val fb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            val floats = FloatArray(fb.remaining())
            fb.get(floats)
            floats.also { cachedBasis = it }
        }.onFailure {
            PLog.w(TAG, "Failed to load adaptive_srgb_basis.bin: ${it.message}")
        }.getOrNull()
    }

    fun apply(context: Context, source: Bitmap, strength: Float = 1.0f): Bitmap? {
        val interpreter = getInterpreter(context) ?: return null
        val basis = getBasis(context) ?: return null
        val s = strength.coerceIn(0f, 1f)
        if (s <= 0f) return source

        return runCatching {
            val inputShape = interpreter.getInputTensor(0).shape()
            val nchw = inputShape.size == 4 && inputShape[1] == 3
            val inH = if (nchw) inputShape[2] else if (inputShape.size == 4) inputShape[1] else CLASSIFIER_SIZE
            val inW = if (nchw) inputShape[3] else if (inputShape.size == 4) inputShape[2] else CLASSIFIER_SIZE

            val thumb = Bitmap.createScaledBitmap(source, inW.coerceAtLeast(16), inH.coerceAtLeast(16), true)
            val px = IntArray(thumb.width * thumb.height)
            thumb.getPixels(px, 0, thumb.width, 0, 0, thumb.width, thumb.height)
            if (thumb !== source && !thumb.isRecycled) thumb.recycle()

            val inBuf = ByteBuffer.allocateDirect(px.size * 3 * 4).order(ByteOrder.nativeOrder())
            if (nchw) {
                for (i in px.indices) inBuf.putFloat(Color.red(px[i]) / 255f)
                for (i in px.indices) inBuf.putFloat(Color.green(px[i]) / 255f)
                for (i in px.indices) inBuf.putFloat(Color.blue(px[i]) / 255f)
            } else {
                for (c in px) {
                    inBuf.putFloat(Color.red(c) / 255f)
                    inBuf.putFloat(Color.green(c) / 255f)
                    inBuf.putFloat(Color.blue(c) / 255f)
                }
            }
            inBuf.rewind()

            val outShape = interpreter.getOutputTensor(0).shape()
            val outCount = outShape.fold(1) { acc, v -> acc * v.coerceAtLeast(1) }
            val outBuf = ByteBuffer.allocateDirect(outCount * 4).order(ByteOrder.nativeOrder())
            interpreter.run(inBuf, outBuf)
            outBuf.rewind()

            val weights = FloatArray(outCount) { outBuf.float }
            val lutPixels = LUT_DIM * LUT_DIM * LUT_DIM
            val lutStride = lutPixels * 3
            if (basis.size < BASIS_COUNT * lutStride) return null
            val numBasis = minOf(weights.size, BASIS_COUNT)

            // Fuse basis 3D LUTs with predicted per-image weights
            val fused = FloatArray(lutStride)
            for (k in 0 until numBasis) {
                val wk = weights[k]
                val baseOff = k * lutStride
                for (i in 0 until lutStride) {
                    fused[i] += wk * basis[baseOff + i]
                }
            }

            // Apply fused 3D LUT with trilinear interpolation (basis stored RGB-interleaved B,G,R)
            val w = source.width
            val h = source.height
            val srcPixels = IntArray(w * h)
            source.getPixels(srcPixels, 0, w, 0, 0, w, h)
            val dstPixels = IntArray(w * h)
            val maxIdx = LUT_DIM - 1

            for (i in srcPixels.indices) {
                val c = srcPixels[i]
                val rf = (Color.red(c) / 255f) * maxIdx
                val gf = (Color.green(c) / 255f) * maxIdx
                val bf = (Color.blue(c) / 255f) * maxIdx

                val r0 = rf.toInt().coerceIn(0, maxIdx)
                val g0 = gf.toInt().coerceIn(0, maxIdx)
                val b0 = bf.toInt().coerceIn(0, maxIdx)
                val r1 = (r0 + 1).coerceAtMost(maxIdx)
                val g1 = (g0 + 1).coerceAtMost(maxIdx)
                val b1 = (b0 + 1).coerceAtMost(maxIdx)
                val dr = rf - r0
                val dg = gf - g0
                val db = bf - b0

                fun sample(ri: Int, gi: Int, bi: Int, ch: Int): Float =
                    fused[((bi * LUT_DIM + gi) * LUT_DIM + ri) * 3 + ch]

                val outRgb = FloatArray(3)
                for (ch in 0..2) {
                    val c000 = sample(r0, g0, b0, ch)
                    val c100 = sample(r1, g0, b0, ch)
                    val c010 = sample(r0, g1, b0, ch)
                    val c110 = sample(r1, g1, b0, ch)
                    val c001 = sample(r0, g0, b1, ch)
                    val c101 = sample(r1, g0, b1, ch)
                    val c011 = sample(r0, g1, b1, ch)
                    val c111 = sample(r1, g1, b1, ch)
                    val c00 = c000 + (c100 - c000) * dr
                    val c10 = c010 + (c110 - c010) * dr
                    val c01 = c001 + (c101 - c001) * dr
                    val c11 = c011 + (c111 - c011) * dr
                    val c0 = c00 + (c10 - c00) * dg
                    val c1 = c01 + (c11 - c01) * dg
                    outRgb[ch] = (c0 + (c1 - c0) * db).coerceIn(0f, 1f)
                }
                val rOut = ((Color.red(c) / 255f) * (1f - s) + outRgb[0] * s).coerceIn(0f, 1f)
                val gOut = ((Color.green(c) / 255f) * (1f - s) + outRgb[1] * s).coerceIn(0f, 1f)
                val bOut = ((Color.blue(c) / 255f) * (1f - s) + outRgb[2] * s).coerceIn(0f, 1f)
                dstPixels[i] = Color.argb(
                    Color.alpha(c),
                    (rOut * 255f + 0.5f).toInt().coerceIn(0, 255),
                    (gOut * 255f + 0.5f).toInt().coerceIn(0, 255),
                    (bOut * 255f + 0.5f).toInt().coerceIn(0, 255),
                )
            }
            Bitmap.createBitmap(dstPixels, w, h, Bitmap.Config.ARGB_8888)
        }.onFailure {
            PLog.e(TAG, "AdaptiveToneLutRunner failed", it)
        }.getOrNull()
    }

    @Synchronized
    fun close() {
        runCatching { cachedInterpreter?.close() }
        runCatching { cachedGpuDelegate?.close() }
        cachedInterpreter = null
        cachedGpuDelegate = null
    }
}
