package com.hinnka.mycamera.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import com.hinnka.mycamera.utils.PLog
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile
import kotlin.math.exp

data class DetectedObjectBox(
    val rect: RectF,
    val label: String,
    val score: Float,
)

data class SceneClassificationResult(
    val labels: List<String>,
    val topLabel: String,
    val topConfidence: Float,
)

data class SegmentationMaskResult(
    val mask: FloatArray,
    val width: Int,
    val height: Int,
    val foregroundCoverage: Float,
)

/**
 * Unified mmap-backed LiteRT/TFLite runner for downloaded models in `filesDir/ml_detection_models/`.
 * Supports:
 * - Image classification (`efficientnet_lite0_int8`, `efficientnet_lite2_float`)
 * - Object detection (`efficientdet_lite0_int8`, `efficientdet_lite2_float`)
 * - Semantic & portrait segmentation (`deeplab_v3_seg`, `selfie_multiclass_256`)
 *
 * Uses `FileChannel.MapMode.READ_ONLY` + XNNPACK (2 threads) so RAM overhead stays tiny
 * on low-memory devices (`memoryClass <= 256 MB`).
 */
object TfliteVisionModelRunner {
    private const val TAG = "TfliteVisionRunner"
    const val MODEL_DIR = "ml_detection_models"

    const val ID_EFFICIENTNET_LITE0 = "efficientnet_lite0_int8"
    const val ID_EFFICIENTNET_LITE2 = "efficientnet_lite2_float"
    const val ID_EFFICIENTDET_LITE0 = "efficientdet_lite0_int8"
    const val ID_EFFICIENTDET_LITE2 = "efficientdet_lite2_float"
    const val ID_DEEPLAB_V3 = "deeplab_v3_seg"
    const val ID_SELFIE_MULTICLASS = "selfie_multiclass_256"

    private class LoadedModel(
        val file: File,
        val stamp: Long,
        val interpreter: Interpreter,
        val labels: List<String>,
        val lock: Any = Any(),
        var inputBuffer: ByteBuffer? = null,
        var segOutputBuffer: ByteBuffer? = null,
        var pixelBuf: IntArray? = null,
        var clsScores: FloatArray? = null,
        var clsBytes: ByteArray? = null,
        var clsFloats: Array<FloatArray>? = null,
        var detLocations: Array<Array<FloatArray>>? = null,
        var detClasses: Array<FloatArray>? = null,
        var detScores: Array<FloatArray>? = null,
        var detCount: FloatArray? = null,
    )

    private val loaded = ConcurrentHashMap<String, LoadedModel>()
    private val loadLock = Any()

    @Volatile
    private var cachedImageNetLabels: List<String>? = null

    @Volatile
    private var cachedCoco91Labels: List<String>? = null

    @Volatile
    private var cachedCoco80Labels: List<String>? = null

    fun modelFile(context: Context, modelId: String): File =
        File(File(context.applicationContext.filesDir, MODEL_DIR), "$modelId.tflite")

    fun isModelAvailable(context: Context, modelId: String): Boolean {
        val f = modelFile(context, modelId)
        return f.exists() && f.length() > 1024L
    }

    fun invalidate(modelId: String) {
        synchronized(loadLock) {
            loaded.remove(modelId)?.let { entry ->
                synchronized(entry.lock) {
                    runCatching { entry.interpreter.close() }
                }
            }
        }
    }

    fun closeAll() {
        synchronized(loadLock) {
            loaded.values.forEach { entry ->
                synchronized(entry.lock) {
                    runCatching { entry.interpreter.close() }
                }
            }
            loaded.clear()
        }
    }

    private fun obtainModel(context: Context, modelId: String): LoadedModel? {
        val file = modelFile(context, modelId)
        if (!file.exists() || file.length() <= 1024L) {
            invalidate(modelId)
            return null
        }
        val stamp = file.lastModified() xor (file.length() shl 12)
        val existing = loaded[modelId]
        if (existing != null && existing.stamp == stamp) return existing
        synchronized(loadLock) {
            val recheck = loaded[modelId]
            if (recheck != null && recheck.stamp == stamp) return recheck
            recheck?.let { old ->
                synchronized(old.lock) { runCatching { old.interpreter.close() } }
            }
            return runCatching {
                val mapped = FileInputStream(file).channel.use { ch ->
                    ch.map(FileChannel.MapMode.READ_ONLY, 0L, ch.size())
                }
                val accel = com.hinnka.mycamera.camera.ProcessorAcceleratorProfile.current()
                val opts = Interpreter.Options()
                    .setUseXNNPACK(accel.useLiteRtXnnpack)
                    .setNumThreads(accel.performanceThreads)
                val interpreter = Interpreter(mapped, opts)
                interpreter.allocateTensors()
                val labels = resolveLabels(context.applicationContext, file, modelId)
                val entry = LoadedModel(file, stamp, interpreter, labels)
                loaded[modelId] = entry
                PLog.i(TAG, "Loaded $modelId (${file.length() / 1024} KB, labels=${labels.size})")
                entry
            }.onFailure { err ->
                PLog.w(TAG, "Failed to load $modelId: ${err.message}")
                loaded.remove(modelId)
            }.getOrNull()
        }
    }

    private fun resolveLabels(context: Context, file: File, modelId: String): List<String> {
        // MediaPipe .tflite bundles often store labelmap.txt / labels.txt inside zip metadata.
        readEmbeddedZipLabels(file)?.takeIf { it.isNotEmpty() }?.let { return it }
        return when {
            modelId.startsWith("efficientnet") -> loadAssetLabels(
                context = context,
                assetPath = "ml/imagenet_classes.txt",
                getter = { cachedImageNetLabels },
                setter = { cachedImageNetLabels = it },
            )
            modelId.startsWith("efficientdet") -> loadAssetLabels(
                context = context,
                assetPath = "ml/coco_labels.txt",
                getter = { cachedCoco91Labels },
                setter = { cachedCoco91Labels = it },
            )
            modelId.startsWith("yolox") -> loadAssetLabels(
                context = context,
                assetPath = "labels.txt",
                getter = { cachedCoco80Labels },
                setter = { cachedCoco80Labels = it },
            )
            else -> emptyList()
        }
    }

    private fun loadAssetLabels(
        context: Context,
        assetPath: String,
        getter: () -> List<String>?,
        setter: (List<String>) -> Unit,
    ): List<String> {
        getter()?.let { return it }
        return runCatching {
            context.assets.open(assetPath).bufferedReader().use { r ->
                r.readLines().map { it.trim() }.filter { it.isNotEmpty() }
            }
        }.onSuccess(setter).getOrDefault(emptyList())
    }

    private fun readEmbeddedZipLabels(file: File): List<String>? = runCatching {
        ZipFile(file).use { zf ->
            val entry = zf.entries().asSequence().firstOrNull {
                val lower = it.name.lowercase()
                lower.endsWith("labelmap.txt") || lower.endsWith("labels.txt")
            } ?: return@runCatching null
            zf.getInputStream(entry).bufferedReader().use { r ->
                r.readLines().map { it.trim() }.filter { it.isNotEmpty() }
            }
        }
    }.getOrNull()

    private fun fillInputBuffer(
        entry: LoadedModel,
        bitmap: Bitmap,
        width: Int,
        height: Int,
        channelsFirst: Boolean,
        dataType: DataType,
        quantScale: Float,
        quantZeroPoint: Int,
        floatNormalizedMinusOneToOne: Boolean,
    ): ByteBuffer {
        val pixelCount = width * height
        val bytesPerChannel = when (dataType) {
            DataType.FLOAT32 -> 4
            DataType.UINT8, DataType.INT8 -> 1
            else -> 4
        }
        val needed = pixelCount * 3 * bytesPerChannel
        val buf = entry.inputBuffer?.takeIf { it.capacity() == needed } ?: ByteBuffer
            .allocateDirect(needed)
            .order(ByteOrder.nativeOrder())
            .also { entry.inputBuffer = it }
        buf.clear()

        val safeSrc = if (bitmap.config == Bitmap.Config.HARDWARE) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
        } else bitmap
        val scaled = if (safeSrc.width == width && safeSrc.height == height) {
            safeSrc
        } else {
            Bitmap.createScaledBitmap(safeSrc, width, height, true)
        }
        val pixels = entry.pixelBuf?.takeIf { it.size == pixelCount } ?: IntArray(pixelCount).also {
            entry.pixelBuf = it
        }
        try {
            scaled.getPixels(pixels, 0, width, 0, 0, width, height)
        } finally {
            if (scaled !== safeSrc && scaled !== bitmap && !scaled.isRecycled) scaled.recycle()
            if (safeSrc !== bitmap && !safeSrc.isRecycled) safeSrc.recycle()
        }

        when (dataType) {
            DataType.UINT8 -> {
                if (channelsFirst) {
                    for (c in 0 until 3) {
                        val shift = (2 - c) * 8
                        for (i in 0 until pixelCount) {
                            buf.put(((pixels[i] shr shift) and 0xFF).toByte())
                        }
                    }
                } else {
                    for (i in 0 until pixelCount) {
                        val px = pixels[i]
                        buf.put(((px shr 16) and 0xFF).toByte())
                        buf.put(((px shr 8) and 0xFF).toByte())
                        buf.put((px and 0xFF).toByte())
                    }
                }
            }
            DataType.INT8 -> {
                val safeScale = if (quantScale > 0f) quantScale else (1f / 127.5f)
                fun q(ch: Int): Byte {
                    val norm = if (floatNormalizedMinusOneToOne) (ch - 127.5f) / 127.5f else ch / 255f
                    return ((norm / safeScale) + quantZeroPoint).toInt().coerceIn(-128, 127).toByte()
                }
                if (channelsFirst) {
                    for (c in 0 until 3) {
                        val shift = (2 - c) * 8
                        for (i in 0 until pixelCount) {
                            buf.put(q((pixels[i] shr shift) and 0xFF))
                        }
                    }
                } else {
                    for (i in 0 until pixelCount) {
                        val px = pixels[i]
                        buf.put(q((px shr 16) and 0xFF))
                        buf.put(q((px shr 8) and 0xFF))
                        buf.put(q(px and 0xFF))
                    }
                }
            }
            else -> {
                fun normF(ch: Int): Float =
                    if (floatNormalizedMinusOneToOne) (ch - 127.5f) / 127.5f else ch / 255f
                if (channelsFirst) {
                    for (c in 0 until 3) {
                        val shift = (2 - c) * 8
                        for (i in 0 until pixelCount) {
                            buf.putFloat(normF((pixels[i] shr shift) and 0xFF))
                        }
                    }
                } else {
                    for (i in 0 until pixelCount) {
                        val px = pixels[i]
                        buf.putFloat(normF((px shr 16) and 0xFF))
                        buf.putFloat(normF((px shr 8) and 0xFF))
                        buf.putFloat(normF(px and 0xFF))
                    }
                }
            }
        }
        buf.rewind()
        return buf
    }

    /**
     * Runs an ImageNet-1000 scene/object classifier (`efficientnet_lite0_int8` or
     * `efficientnet_lite2_float`). Safe against recycled bitmaps & OOM.
     */
    fun classifyScene(
        context: Context,
        modelId: String,
        bitmap: Bitmap,
        topK: Int = 5,
    ): SceneClassificationResult? {
        if (bitmap.isRecycled) return null
        val entry = obtainModel(context, modelId) ?: return null
        return runCatching {
            synchronized(entry.lock) {
                val inTensor = entry.interpreter.getInputTensor(0)
                val inShape = inTensor.shape()
                if (inShape.size != 4) return null
                val channelsFirst = inShape[1] == 3 && inShape[3] != 3
                val inH = if (channelsFirst) inShape[2] else inShape[1]
                val inW = if (channelsFirst) inShape[3] else inShape[2]
                val inQp = inTensor.quantizationParams()
                val input = fillInputBuffer(
                    entry = entry,
                    bitmap = bitmap,
                    width = inW,
                    height = inH,
                    channelsFirst = channelsFirst,
                    dataType = inTensor.dataType(),
                    quantScale = inQp.scale,
                    quantZeroPoint = inQp.zeroPoint,
                    floatNormalizedMinusOneToOne = true,
                )
                val outTensor = entry.interpreter.getOutputTensor(0)
                val outShape = outTensor.shape()
                val numClasses = outShape.lastOrNull() ?: return null
                val scores = entry.clsScores?.takeIf { it.size == numClasses }
                    ?: FloatArray(numClasses).also { entry.clsScores = it }
                val outQp = outTensor.quantizationParams()
                when (outTensor.dataType()) {
                    DataType.UINT8 -> {
                        val outBytes = entry.clsBytes?.takeIf { it.size == numClasses }
                            ?: ByteArray(numClasses).also { entry.clsBytes = it }
                        entry.interpreter.run(input, arrayOf(outBytes))
                        val scale = if (outQp.scale > 0f) outQp.scale else (1f / 255f)
                        for (i in 0 until numClasses) {
                            scores[i] = ((outBytes[i].toInt() and 0xFF) - outQp.zeroPoint) * scale
                        }
                    }
                    DataType.INT8 -> {
                        val outBytes = entry.clsBytes?.takeIf { it.size == numClasses }
                            ?: ByteArray(numClasses).also { entry.clsBytes = it }
                        entry.interpreter.run(input, arrayOf(outBytes))
                        val scale = if (outQp.scale > 0f) outQp.scale else (1f / 128f)
                        for (i in 0 until numClasses) {
                            scores[i] = (outBytes[i].toInt() - outQp.zeroPoint) * scale
                        }
                    }
                    else -> {
                        val outFloats = entry.clsFloats?.takeIf { it[0].size == numClasses }
                            ?: Array(1) { FloatArray(numClasses) }.also { entry.clsFloats = it }
                        entry.interpreter.run(input, outFloats)
                        System.arraycopy(outFloats[0], 0, scores, 0, numClasses)
                    }
                }
                val bgOffset = if (numClasses == entry.labels.size + 1) 1 else 0
                val ranked = (bgOffset until numClasses)
                    .map { idx -> idx to scores[idx] }
                    .sortedByDescending { it.second }
                    .take(topK)
                val top = ranked.firstOrNull() ?: return null
                val labels = ranked.mapNotNull { (idx, score) ->
                    if (score < 0.08f) return@mapNotNull null
                    val lblIdx = idx - bgOffset
                    entry.labels.getOrNull(lblIdx)?.lowercase()
                }
                val topLbl = entry.labels.getOrNull(top.first - bgOffset) ?: "scene"
                SceneClassificationResult(
                    labels = labels.ifEmpty { listOf(topLbl.lowercase()) },
                    topLabel = topLbl,
                    topConfidence = top.second.coerceIn(0f, 1f),
                )
            }
        }.onFailure { err ->
            PLog.w(TAG, "classifyScene($modelId) failed: ${err.message}")
        }.getOrNull()
    }

    /**
     * Runs a TFLite 4-output object detector (`efficientdet_lite0_int8` or
     * `efficientdet_lite2_float`) and returns normalized screen-space boxes.
     */
    fun detectObjects(
        context: Context,
        modelId: String,
        bitmap: Bitmap,
        scoreThreshold: Float = 0.35f,
    ): List<DetectedObjectBox> {
        if (bitmap.isRecycled) return emptyList()
        val entry = obtainModel(context, modelId) ?: return emptyList()
        return runCatching {
            synchronized(entry.lock) {
                val interp = entry.interpreter
                if (interp.outputTensorCount < 4) return emptyList()
                val inTensor = interp.getInputTensor(0)
                val inShape = inTensor.shape()
                if (inShape.size != 4) return emptyList()
                val channelsFirst = inShape[1] == 3 && inShape[3] != 3
                val inH = if (channelsFirst) inShape[2] else inShape[1]
                val inW = if (channelsFirst) inShape[3] else inShape[2]
                val inQp = inTensor.quantizationParams()
                val input = fillInputBuffer(
                    entry = entry,
                    bitmap = bitmap,
                    width = inW,
                    height = inH,
                    channelsFirst = channelsFirst,
                    dataType = inTensor.dataType(),
                    quantScale = inQp.scale,
                    quantZeroPoint = inQp.zeroPoint,
                    floatNormalizedMinusOneToOne = true,
                )

                // Detect output slot indices dynamically by tensor shape (robust across TFLite exports).
                var locIdx = -1
                var clsIdx = -1
                var scoreIdx = -1
                var countIdx = -1
                var maxDet = 0
                for (i in 0 until interp.outputTensorCount) {
                    val t = interp.getOutputTensor(i)
                    val s = t.shape()
                    val name = t.name().lowercase()
                    when {
                        s.size == 3 && s[2] == 4 -> { locIdx = i; maxDet = s[1] }
                        s.size == 1 && s[0] == 1 -> countIdx = i
                        s.size == 2 && ("class" in name || "categor" in name) -> clsIdx = i
                        s.size == 2 && "score" in name -> scoreIdx = i
                    }
                }
                if (locIdx == -1) return emptyList()
                val remaining2d = (0 until interp.outputTensorCount).filter {
                    it != locIdx && it != countIdx && it != clsIdx && it != scoreIdx &&
                        interp.getOutputTensor(it).shape().size == 2
                }
                if (clsIdx == -1 && remaining2d.isNotEmpty()) clsIdx = remaining2d[0]
                if (scoreIdx == -1 && remaining2d.size >= 2) scoreIdx = remaining2d[1]
                if (clsIdx == -1 || scoreIdx == -1 || countIdx == -1) return emptyList()
                val n = maxDet.coerceIn(1, 100)
                val locations = entry.detLocations?.takeIf { it[0].size == n }
                    ?: Array(1) { Array(n) { FloatArray(4) } }.also { entry.detLocations = it }
                val classes = entry.detClasses?.takeIf { it[0].size == n }
                    ?: Array(1) { FloatArray(n) }.also { entry.detClasses = it }
                val scores = entry.detScores?.takeIf { it[0].size == n }
                    ?: Array(1) { FloatArray(n) }.also { entry.detScores = it }
                val count = entry.detCount ?: FloatArray(1).also { entry.detCount = it }
                val outputs = hashMapOf<Int, Any>(
                    locIdx to locations,
                    clsIdx to classes,
                    scoreIdx to scores,
                    countIdx to count,
                )
                interp.runForMultipleInputsOutputs(arrayOf(input), outputs)

                val detectedCount = count[0].toInt().coerceIn(0, n)
                val results = ArrayList<DetectedObjectBox>(detectedCount)
                for (i in 0 until detectedCount) {
                    val score = scores[0][i]
                    if (score < scoreThreshold || !score.isFinite()) continue
                    val box = locations[0][i]
                    val top = box[0].coerceIn(0f, 1f)
                    val left = box[1].coerceIn(0f, 1f)
                    val bottom = box[2].coerceIn(0f, 1f)
                    val right = box[3].coerceIn(0f, 1f)
                    if (right <= left || bottom <= top) continue
                    val clsId = classes[0][i].toInt().coerceAtLeast(0)
                    val label = entry.labels.getOrNull(clsId)?.takeIf { it != "???" } ?: "object"
                    results.add(DetectedObjectBox(RectF(left, top, right, bottom), label, score))
                }
                results.sortedByDescending { it.score }
            }
        }.onFailure { err ->
            PLog.w(TAG, "detectObjects($modelId) failed: ${err.message}")
        }.getOrDefault(emptyList())
    }

    /**
     * Runs a semantic or portrait segmentation model (`deeplab_v3_seg` or
     * `selfie_multiclass_256`) and returns a normalized foreground confidence mask `[0..1]`.
     */
    fun segmentForeground(
        context: Context,
        modelId: String,
        bitmap: Bitmap,
    ): SegmentationMaskResult? {
        if (bitmap.isRecycled) return null
        val entry = obtainModel(context, modelId) ?: return null
        return runCatching {
            synchronized(entry.lock) {
                val interp = entry.interpreter
                val inTensor = interp.getInputTensor(0)
                val inShape = inTensor.shape()
                if (inShape.size != 4) return null
                val channelsFirst = inShape[1] == 3 && inShape[3] != 3
                val inH = if (channelsFirst) inShape[2] else inShape[1]
                val inW = if (channelsFirst) inShape[3] else inShape[2]
                val inQp = inTensor.quantizationParams()
                val input = fillInputBuffer(
                    entry = entry,
                    bitmap = bitmap,
                    width = inW,
                    height = inH,
                    channelsFirst = channelsFirst,
                    dataType = inTensor.dataType(),
                    quantScale = inQp.scale,
                    quantZeroPoint = inQp.zeroPoint,
                    // DeepLab v3 expects [-1, 1]; Selfie/DIS-ISNet/ORMBG/MODNet/UniSal/Hair expect [0, 1].
                    floatNormalizedMinusOneToOne = modelId == ID_DEEPLAB_V3,
                )
                val outTensor = interp.getOutputTensor(0)
                val outShape = outTensor.shape()
                if (outShape.size !in 3..4) return null
                val outNchw = outShape.size == 4 && outShape[1] in 1..64 && outShape[2] >= outShape[1] && outShape[3] >= outShape[1] && outShape[3] != 1
                val outH = if (outNchw) outShape[2] else outShape[1]
                val outW = if (outNchw) outShape[3] else outShape[2]
                val numClasses = when {
                    outShape.size == 3 -> 1
                    outNchw -> outShape[1]
                    else -> outShape[3]
                }
                if (outW <= 0 || outH <= 0 || numClasses <= 0) return null
                val total = outW * outH
                val mask = FloatArray(total)
                var fgSum = 0.0

                val outType = outTensor.dataType()
                if (outShape.size == 3 && (outType == DataType.INT32 || outType == DataType.UINT8 || outType == DataType.INT64)) {
                    // Argmax class-index output (e.g., 0 = background, >0 = foreground object)
                    if (outType == DataType.INT32) {
                        val out = Array(1) { Array(outH) { IntArray(outW) } }
                        interp.run(input, out)
                        for (y in 0 until outH) {
                            val row = y * outW
                            for (x in 0 until outW) {
                                val fg = if (out[0][y][x] != 0) 1f else 0f
                                mask[row + x] = fg
                                fgSum += fg
                            }
                        }
                    } else if (outType == DataType.UINT8) {
                        val out = Array(1) { Array(outH) { ByteArray(outW) } }
                        interp.run(input, out)
                        for (y in 0 until outH) {
                            val row = y * outW
                            for (x in 0 until outW) {
                                val fg = if ((out[0][y][x].toInt() and 0xFF) != 0) 1f else 0f
                                mask[row + x] = fg
                                fgSum += fg
                            }
                        }
                    } else {
                        return null
                    }
                } else {
                    val elemBytes = when (outType) {
                        DataType.FLOAT32 -> 4
                        DataType.UINT8, DataType.INT8 -> 1
                        else -> return null
                    }
                    val outBytesNeeded = total * numClasses * elemBytes
                    val outBuf = entry.segOutputBuffer?.takeIf { it.capacity() == outBytesNeeded }
                        ?: ByteBuffer.allocateDirect(outBytesNeeded)
                            .order(ByteOrder.nativeOrder())
                            .also { entry.segOutputBuffer = it }
                    outBuf.clear()
                    interp.run(input, outBuf)
                    outBuf.rewind()
                    val qp = outTensor.quantizationParams()
                    val qScale = if (qp.scale > 0f) qp.scale else 1f / 255f
                    val qZero = qp.zeroPoint
                    val fb = if (outType == DataType.FLOAT32) outBuf.asFloatBuffer() else null
                    fun readAt(pixelIdx: Int, classIdx: Int): Float {
                        val linearIdx = if (outNchw) classIdx * total + pixelIdx else pixelIdx * numClasses + classIdx
                        return when (outType) {
                            DataType.FLOAT32 -> fb!!.get(linearIdx)
                            DataType.UINT8 -> ((outBuf.get(linearIdx).toInt() and 0xFF) - qZero) * qScale
                            DataType.INT8 -> (outBuf.get(linearIdx).toInt() - qZero) * qScale
                            else -> 0f
                        }
                    }
                    if (numClasses == 1) {
                        var minRaw = Float.POSITIVE_INFINITY
                        var maxRaw = Float.NEGATIVE_INFINITY
                        for (i in 0 until total) {
                            val v = readAt(i, 0)
                            if (v < minRaw) minRaw = v
                            if (v > maxRaw) maxRaw = v
                        }
                        val needsSigmoid = minRaw < -0.05f || maxRaw > 1.05f
                        val range = (maxRaw - minRaw).coerceAtLeast(1e-5f)
                        val needsMinMax = !needsSigmoid && maxRaw > 0.05f && minRaw > 0.25f && range > 0.15f
                        for (i in 0 until total) {
                            val v = readAt(i, 0)
                            val fg = when {
                                needsSigmoid -> 1f / (1f + exp((-v).coerceIn(-20f, 20f)))
                                needsMinMax -> ((v - minRaw) / range).coerceIn(0f, 1f)
                                else -> v.coerceIn(0f, 1f)
                            }
                            mask[i] = fg
                            fgSum += fg
                        }
                    } else {
                        for (i in 0 until total) {
                            // Softmax over class logits -> foreground probability = 1 - P(background=0).
                            // If already normalized probabilities [0..1] summing ~1, use 1 - p(0) directly.
                            var sumRaw = 0f
                            var allUnit = true
                            var maxLogit = Float.NEGATIVE_INFINITY
                            for (c in 0 until numClasses) {
                                val v = readAt(i, c)
                                if (v > maxLogit) maxLogit = v
                                if (v < -0.01f || v > 1.01f) allUnit = false
                                sumRaw += v
                            }
                            val p0 = readAt(i, 0)
                            val fg = if (allUnit && sumRaw in 0.90f..1.10f) {
                                (1f - p0).coerceIn(0f, 1f)
                            } else {
                                var expSum = 0f
                                val bgExp = exp((p0 - maxLogit).coerceIn(-30f, 0f))
                                for (c in 0 until numClasses) {
                                    expSum += exp((readAt(i, c) - maxLogit).coerceIn(-30f, 0f))
                                }
                                if (expSum > 1e-6f) (1f - bgExp / expSum).coerceIn(0f, 1f) else 0f
                            }
                            mask[i] = fg
                            fgSum += fg
                        }
                    }
                }

                SegmentationMaskResult(
                    mask = mask,
                    width = outW,
                    height = outH,
                    foregroundCoverage = (fgSum / total).toFloat().coerceIn(0f, 1f),
                )
            }
        }.onFailure { err ->
            PLog.w(TAG, "segmentForeground($modelId) failed: ${err.message}")
        }.getOrNull()
    }
}
