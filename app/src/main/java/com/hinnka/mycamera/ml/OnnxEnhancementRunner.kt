package com.hinnka.mycamera.ml

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.providers.NNAPIFlags
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.hinnka.mycamera.camera.ProcessorAcceleratorProfile
import com.hinnka.mycamera.utils.PLog
import java.io.File
import java.nio.FloatBuffer
import java.util.EnumSet

/**
 * ONNX Runtime inference runner for optional neural RAW/low-light/SR models:
 * - `pmrid_bayer.onnx` (4-channel Bayer RAW, 384x384 tiles)
 * - `ffdnet_color.onnx` (color denoiser)
 * - `night_v2.onnx` / `night_v3.onnx` (256x256 tiled Night-to-Day enhancement)
 * - `rrdb_sr.onnx` (128x128 tiled 4x low-light super-resolution)
 */
object OnnxEnhancementRunner {
    private const val TAG = "OnnxEnhancementRunner"
    private const val MODELS_DIR = "onnx_models"

    @Volatile
    private var env: OrtEnvironment? = null

    private val sessions = LinkedHashMap<String, OrtSession>()

    fun modelsDir(context: Context): File = File(context.filesDir, MODELS_DIR).apply { mkdirs() }

    private val BUNDLED_ASSETS = mapOf(
        "pmrid_bayer.onnx" to "denoise/pmrid_bayer.onnx",
        "ffdnet_color.onnx" to "denoise/ffdnet_color.onnx",
        "night_v2.onnx" to "night_models/night_v2.onnx",
        "night_v3.onnx" to "night_models/night_v3.onnx",
    )

    private val CATALOG_ALIASES = mapOf(
        "pmrid_bayer_onnx.onnx" to "pmrid_bayer.onnx",
        "night_to_day_v3_onnx.onnx" to "night_v3.onnx",
        "night_to_day_v2_onnx.onnx" to "night_v2.onnx",
        "rrdbnet_lowlight_4x_sr_onnx.onnx" to "rrdb_sr.onnx",
    )

    private val stagingLock = Any()

    fun modelFile(context: Context, modelName: String): File {
        val dir = modelsDir(context)
        val canonical = CATALOG_ALIASES[modelName] ?: modelName
        val primary = File(dir, canonical)
        if (primary.isFile && primary.length() > 1024L) return primary
        // Auto-stage bundled offline denoisers/night models atomically via .tmp rename.
        BUNDLED_ASSETS[canonical]?.let { assetPath ->
            synchronized(stagingLock) {
                if (primary.isFile && primary.length() > 1024L) return primary
                runCatching {
                    val tmp = File(dir, "$canonical.tmp")
                    context.assets.open(assetPath).use { inp ->
                        tmp.outputStream().use { out -> inp.copyTo(out) }
                    }
                    if (!tmp.renameTo(primary)) {
                        tmp.copyTo(primary, overwrite = true)
                        tmp.delete()
                    }
                }
            }
            if (primary.isFile && primary.length() > 1024L) return primary
        }
        val legacy = File(dir, modelName)
        return if (legacy.isFile && legacy.length() > 1024L) legacy else primary
    }

    fun isModelAvailable(context: Context, modelName: String): Boolean {
        val canonical = CATALOG_ALIASES[modelName] ?: modelName
        val f = modelFile(context, canonical)
        return f.isFile && f.length() > 1024L
    }

    @Synchronized
    private fun getSession(file: File): OrtSession? {
        val key = file.absolutePath
        sessions[key]?.let { return it }
        val profile = ProcessorAcceleratorProfile.current()
        val ortEnv = runCatching { env ?: OrtEnvironment.getEnvironment().also { env = it } }.getOrNull() ?: return null

        // Try processor-tuned NNAPI FP16 + XNNPACK first; fall back cleanly to XNNPACK/CPU if unsupported.
        if (profile.useOnnxNnapiFp16) {
            val nnapiAttempt = runCatching {
                val opts = OrtSession.SessionOptions()
                try {
                    opts.setIntraOpNumThreads(profile.performanceThreads)
                    opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                    opts.addNnapi(EnumSet.of(NNAPIFlags.USE_FP16))
                    if (profile.useOnnxXnnpack) {
                        runCatching { opts.addXnnpack(mapOf("intra_op_num_threads" to profile.performanceThreads.toString())) }
                    }
                    ortEnv.createSession(file.absolutePath, opts).also {
                        sessions[key] = it
                        PLog.i(TAG, "Opened ONNX ${file.name} with NNAPI-FP16+XNNPACK (${profile.performanceThreads}T)")
                    }
                } finally {
                    runCatching { opts.close() }
                }
            }.onFailure {
                PLog.w(TAG, "NNAPI FP16 unsupported for ${file.name}, falling back to XNNPACK CPU: ${it.message}")
            }.getOrNull()
            if (nnapiAttempt != null) return nnapiAttempt
        }

        return runCatching {
            val opts = OrtSession.SessionOptions()
            try {
                opts.setIntraOpNumThreads(profile.performanceThreads)
                opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                if (profile.useOnnxXnnpack) {
                    runCatching { opts.addXnnpack(mapOf("intra_op_num_threads" to profile.performanceThreads.toString())) }
                }
                ortEnv.createSession(file.absolutePath, opts).also {
                    sessions[key] = it
                    PLog.i(TAG, "Opened ONNX ${file.name} with XNNPACK=${profile.useOnnxXnnpack} (${profile.performanceThreads}T)")
                }
            } finally {
                runCatching { opts.close() }
            }
        }.onFailure {
            PLog.w(TAG, "Failed to open ONNX model ${file.name}: ${it.message}")
        }.getOrNull()
    }

    /**
     * Runs a tiled RGB NCHW ONNX image model (e.g. `night_v2.onnx`, `night_v3.onnx`, `rrdb_sr.onnx`)
     * with overlap feathering so tile seams are invisible.
     */
    fun runTiledRgb(
        context: Context,
        modelName: String,
        source: Bitmap,
        tileSize: Int = 256,
        overlap: Int = 24,
        scale: Int = 1,
        sigma: Float = 0.08f,
    ): Bitmap? {
        val file = modelFile(context, modelName)
        if (!file.isFile) return null
        val session = getSession(file) ?: return null
        val ortEnv = env ?: return null
        val inputNames = session.inputNames.toList()
        val inputName = inputNames.firstOrNull { !it.equals("sigma", ignoreCase = true) }
            ?: inputNames.firstOrNull() ?: return null
        val sigmaInputName = inputNames.firstOrNull { it.equals("sigma", ignoreCase = true) }

        var swSrc: Bitmap? = null
        return runCatching {
            val baseSrc = if (source.config == Bitmap.Config.HARDWARE) {
                source.copy(Bitmap.Config.ARGB_8888, false)?.also { swSrc = it } ?: return null
            } else source
            // Cap input long edge relative to scale so accumulator arrays stay safely within mobile RAM.
            val maxInEdge = (1280 / scale.coerceAtLeast(1)).coerceAtLeast(tileSize)
            val longEdge = maxOf(baseSrc.width, baseSrc.height)
            val working = if (longEdge > maxInEdge) {
                val ratio = maxInEdge.toFloat() / longEdge.toFloat()
                Bitmap.createScaledBitmap(
                    baseSrc,
                    (baseSrc.width * ratio).toInt().coerceAtLeast(tileSize),
                    (baseSrc.height * ratio).toInt().coerceAtLeast(tileSize),
                    true,
                ).also { if (it !== baseSrc) swSrc?.let { old -> if (old !== source && !old.isRecycled) old.recycle() }; swSrc = it }
            } else baseSrc

            val inW = working.width
            val inH = working.height
            val outW = inW * scale
            val outH = inH * scale
            val srcPx = IntArray(inW * inH)
            working.getPixels(srcPx, 0, inW, 0, 0, inW, inH)

            val accR = FloatArray(outW * outH)
            val accG = FloatArray(outW * outH)
            val accB = FloatArray(outW * outH)
            val accW = FloatArray(outW * outH)

            val step = (tileSize - overlap).coerceAtLeast(tileSize / 2)
            val planeSize = tileSize * tileSize
            val inData = FloatArray(3 * planeSize)

            var y0 = 0
            while (y0 < inH) {
                val ty = minOf(y0, (inH - tileSize).coerceAtLeast(0))
                var x0 = 0
                while (x0 < inW) {
                    val tx = minOf(x0, (inW - tileSize).coerceAtLeast(0))
                    for (py in 0 until tileSize) {
                        val sy = (ty + py).coerceIn(0, inH - 1)
                        val rowOff = sy * inW
                        for (px in 0 until tileSize) {
                            val sx = (tx + px).coerceIn(0, inW - 1)
                            val c = srcPx[rowOff + sx]
                            val idx = py * tileSize + px
                            inData[idx] = Color.red(c) / 255f
                            inData[planeSize + idx] = Color.green(c) / 255f
                            inData[2 * planeSize + idx] = Color.blue(c) / 255f
                        }
                    }

                    val shape = longArrayOf(1L, 3L, tileSize.toLong(), tileSize.toLong())
                    val tensor = OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(inData), shape)
                    val sigmaTensor = sigmaInputName?.let { sName ->
                        val sInfo = session.inputInfo[sName]?.info as? ai.onnxruntime.TensorInfo
                        if (sInfo != null && sInfo.type != ai.onnxruntime.OnnxJavaType.FLOAT) return@let null
                        val sShape = sInfo?.shape?.map { if (it > 0L) it else 1L }?.toLongArray()
                            ?: longArrayOf(1L, 1L, 1L, 1L)
                        val sCount = sShape.fold(1L) { acc, d -> acc * d }.toInt().coerceAtLeast(1)
                        val sBuf = FloatArray(sCount) { sigma.coerceIn(0.01f, 0.35f) }
                        OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(sBuf), sShape)
                    }
                    try {
                        val inputs = if (sigmaInputName != null && sigmaTensor != null) {
                            mapOf(inputName to tensor, sigmaInputName to sigmaTensor)
                        } else {
                            mapOf(inputName to tensor)
                        }
                        synchronized(this) {
                            session.run(inputs).use { result ->
                                val outTensor = result[0] as? OnnxTensor ?: return@use
                                val fb = outTensor.floatBuffer
                                val outTile = tileSize * scale
                                val outPlane = outTile * outTile
                                val outData = FloatArray(fb.remaining())
                                fb.get(outData)
                                if (outData.size < 3 * outPlane) {
                                    PLog.w(TAG, "Unexpected ONNX output size ${outData.size} < ${3 * outPlane} for $modelName")
                                    swSrc?.let { b -> if (b !== source && !b.isRecycled) b.recycle() }
                                    return null
                                }
                                if (true) {
                                    val fade = (overlap * scale).coerceAtLeast(1)
                                    for (oy in 0 until outTile) {
                                        val gy = ty * scale + oy
                                        if (gy >= outH) continue
                                        val wy = minOf(
                                            1f,
                                            minOf(oy + 1, outTile - oy).toFloat() / fade,
                                        ).coerceAtLeast(0.05f)
                                        for (ox in 0 until outTile) {
                                            val gx = tx * scale + ox
                                            if (gx >= outW) continue
                                            val wx = minOf(
                                                1f,
                                                minOf(ox + 1, outTile - ox).toFloat() / fade,
                                            ).coerceAtLeast(0.05f)
                                            val wgt = wx * wy
                                            val oIdx = oy * outTile + ox
                                            val gIdx = gy * outW + gx
                                            accR[gIdx] += outData[oIdx].let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0f } * wgt
                                            accG[gIdx] += outData[outPlane + oIdx].let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0f } * wgt
                                            accB[gIdx] += outData[2 * outPlane + oIdx].let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0f } * wgt
                                            accW[gIdx] += wgt
                                        }
                                    }
                                }
                            }
                        }
                    } finally {
                        runCatching { tensor.close() }
                        runCatching { sigmaTensor?.close() }
                    }
                    if (tx + tileSize >= inW) break
                    x0 += step
                }
                if (ty + tileSize >= inH) break
                y0 += step
            }

            val dstPx = IntArray(outW * outH)
            for (i in dstPx.indices) {
                val w = accW[i].takeIf { it > 0f } ?: 1f
                val r = ((accR[i] / w) * 255f + 0.5f).toInt().coerceIn(0, 255)
                val g = ((accG[i] / w) * 255f + 0.5f).toInt().coerceIn(0, 255)
                val b = ((accB[i] / w) * 255f + 0.5f).toInt().coerceIn(0, 255)
                dstPx[i] = Color.argb(255, r, g, b)
            }
            Bitmap.createBitmap(dstPx, outW, outH, Bitmap.Config.ARGB_8888)
        }.onFailure {
            PLog.e(TAG, "ONNX inference failed for $modelName", it)
        }.getOrNull().also {
            swSrc?.let { b -> if (b !== source && !b.isRecycled) b.recycle() }
        }
    }

    @Synchronized
    fun invalidate(modelName: String) {
        val canonical = CATALOG_ALIASES[modelName] ?: modelName
        sessions.entries.filter {
            it.key.endsWith(File.separator + canonical) || it.key == canonical ||
                it.key.endsWith(File.separator + modelName) || it.key == modelName
        }.forEach { (k, s) ->
            runCatching { s.close() }
            sessions.remove(k)
        }
    }

    @Synchronized
    fun closeAll() {
        sessions.values.forEach { runCatching { it.close() } }
        sessions.clear()
    }
}
