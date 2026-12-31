package com.hinnka.mycamera.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import com.google.ai.edge.litert.CompiledModel
import com.hinnka.mycamera.utils.PLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/**
 * 2 GB `mmap`-capable Tiled AI Restoration / Super-Resolution `.tflite` runner
 * (Real-ESRGAN / QuickSRNet / SESR-M5 / NAFNet / MIRNet / EDSR):
 * - Validates available internal storage via StatFs before streaming 1 MB chunks (zero heap spike)
 * - Maps model via FileChannel.map(READ_ONLY) up to 2 GiB (Long arithmetic)
 * - Supports FLOAT32, UINT8, and INT8 quantized models, NHWC and NCHW layouts
 * - Replicates border pixels on partial tiles (zero black-border seams)
 * - Caps output dimensions safely so 6 GB / low-memory phones never OOM.
 */
class TiledRestorationModelRunner(private val context: Context) {
    private val lock = Any()
    @Volatile
    private var interpreter: Interpreter? = null
    private var liteRtGpuModel: LiteRtGpuModel? = null
    @Volatile
    private var activeBackend: NpuDelegateHelper.Backend = NpuDelegateHelper.Backend.XNNPACK_CPU
    @Volatile
    private var activeModelName: String? = null
    @Volatile
    private var activeModelStamp: Long = 0L

    val isReady: Boolean get() = interpreter != null
    val backendLabel: String get() = activeBackend.label
    val modelName: String? get() = activeModelName

    suspend fun importAndLoad(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var displayName = "restoration_model.tflite"
            var fileSize = -1L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { c ->
                    if (c.moveToFirst()) {
                        val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) displayName = c.getString(nameIdx) ?: displayName
                        val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0) fileSize = c.getLong(sizeIdx)
                    }
                }
            if (fileSize > MAX_MODEL_BYTES) {
                error("Model exceeds 2 GB limit (${fileSize / (1024L * 1024L)} MB)")
            }
            val modelDir = File(context.filesDir, "ml_restoration_models").apply { mkdirs() }
            val stat = StatFs(modelDir.absolutePath)
            val freeBytes = stat.availableBytes
            if (fileSize > 0 && freeBytes < fileSize + 64L * 1024L * 1024L) {
                error("Not enough internal storage to import model")
            }

            val dest = File(modelDir, displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_"))
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    val buf = ByteArray(1024 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_MODEL_BYTES) {
                            dest.delete()
                            error("Model exceeds 2 GB limit")
                        }
                        output.write(buf, 0, read)
                    }
                }
            } ?: error("Unable to open model stream")

            loadFromFile(dest, displayName)
            displayName
        }
    }

    fun ensureLoaded(file: File): Boolean = synchronized(lock) {
        val stamp = file.lastModified() xor (file.length() shl 12)
        if (interpreter != null && activeModelStamp == stamp) return@synchronized true
        runCatching {
            loadFromFileLocked(file, file.name)
            true
        }.getOrDefault(false)
    }

    fun loadFromFile(file: File, name: String = file.name) = synchronized(lock) {
        loadFromFileLocked(file, name)
    }

    private fun loadFromFileLocked(file: File, name: String) {
        closeLocked()
        val mapped = FileInputStream(file).channel.use { ch ->
            ch.map(FileChannel.MapMode.READ_ONLY, 0L, file.length())
        }
        val perfThreads = com.hinnka.mycamera.camera.ProcessorAcceleratorProfile.current().performanceThreads
        val cpuOpts = Interpreter.Options().setUseXNNPACK(true).setNumThreads(perfThreads)
        val interp = Interpreter(mapped, cpuOpts)
        try {
            interp.allocateTensors()
        } catch (t: Throwable) {
            runCatching { interp.close() }
            throw t
        }
        interpreter = interp
        activeBackend = NpuDelegateHelper.Backend.XNNPACK_CPU

        // Wire REAL LiteRT GPU FP16 acceleration for single-I/O NHWC FLOAT32 SR models (Mali/Adreno).
        runCatching {
            val inTensor = interp.getInputTensor(0)
            val outTensor = interp.getOutputTensor(0)
            val inSh = inTensor.shape()
            val outSh = outTensor.shape()
            val isNhwcRgb = inSh.size == 4 && outSh.size == 4 &&
                inSh[0] == 1 && outSh[0] == 1 &&
                inSh[3] == 3 && outSh[3] == 3
            if (isNhwcRgb && inTensor.dataType() == DataType.FLOAT32 && outTensor.dataType() == DataType.FLOAT32 &&
                inSh.all { it > 0 } && outSh.all { it > 0 }
            ) {
                val inElems = inTensor.numElements()
                val outElems = outTensor.numElements()
                if (inElems > 0 && outElems > 0) {
                    liteRtGpuModel = runOnGpuThread {
                        LiteRtGpuModel.fromFile(
                            file = file,
                            cache = null,
                            precision = CompiledModel.GpuOptions.Precision.FP16,
                            inputElementCount = inElems,
                            outputElementCount = outElems,
                        )
                    }
                    activeBackend = NpuDelegateHelper.Backend.LITERT_GPU
                }
            }
        }.onFailure { err ->
            PLog.w(TAG, "LiteRT GPU FP16 unavailable for $name, staying on XNNPACK CPU: ${err.message}")
            liteRtGpuModel = null
        }

        activeModelName = name
        activeModelStamp = file.lastModified() xor (file.length() shl 12)
        PLog.d(TAG, "Loaded tiled restoration model=$name backend=${activeBackend.label}")
    }

    /**
     * Runs tiled inference across [bitmap] safely on mobile RAM.
     * Supports FLOAT32, UINT8, and INT8 quantized models, NHWC and NCHW tensor layouts,
     * 1:1 restoration (NAFNet/MIRNet) and integer upscalers (2x/4x Real-ESRGAN / QuickSRNet / SESR).
     */
    fun enhanceBitmap(bitmap: Bitmap, maxOutputLongEdge: Int = DEFAULT_MAX_OUTPUT_EDGE): Bitmap = synchronized(lock) {
        val interp = interpreter ?: return@synchronized bitmap
        if (bitmap.isRecycled) return@synchronized bitmap
        var workingBitmap: Bitmap? = null
        var outBmp: Bitmap? = null
        try {
            val inTensor = interp.getInputTensor(0)
            val outTensor = interp.getOutputTensor(0)
            val inShape = inTensor.shape()
            val outShape = outTensor.shape()
            if (inShape.size != 4 || outShape.size != 4 || inShape[0] != 1 || outShape[0] != 1) return@synchronized bitmap

            val inChannelsFirst = inShape[1] == 3 && inShape[3] != 3
            val outChannelsFirst = outShape[1] == 3 && outShape[3] != 3
            val tileH = (if (inChannelsFirst) inShape[2] else inShape[1]).takeIf { it in 32..512 } ?: return@synchronized bitmap
            val tileW = (if (inChannelsFirst) inShape[3] else inShape[2]).takeIf { it in 32..512 } ?: return@synchronized bitmap
            val rawOutH = (if (outChannelsFirst) outShape[2] else outShape[1]).takeIf { it in tileH..2048 } ?: return@synchronized bitmap
            val rawOutW = (if (outChannelsFirst) outShape[3] else outShape[2]).takeIf { it in tileW..2048 } ?: return@synchronized bitmap
            val scaleY = (rawOutH.toFloat() / tileH).coerceIn(1f, 4f)
            val scaleX = (rawOutW.toFloat() / tileW).coerceIn(1f, 4f)

            val maxScale = maxOf(scaleX, scaleY)
            val maxInEdge = (maxOutputLongEdge / maxScale).toInt().coerceAtLeast(tileW)
            val srcLong = maxOf(bitmap.width, bitmap.height)
            val baseSrc = if (bitmap.config == Bitmap.Config.HARDWARE) {
                bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return@synchronized bitmap
            } else {
                bitmap
            }
            val workBmp = if (srcLong > maxInEdge) {
                val r = maxInEdge.toFloat() / srcLong
                val scaled = Bitmap.createScaledBitmap(
                    baseSrc,
                    (baseSrc.width * r).toInt().coerceAtLeast(1),
                    (baseSrc.height * r).toInt().coerceAtLeast(1),
                    true,
                )
                if (baseSrc !== bitmap && !baseSrc.isRecycled) baseSrc.recycle()
                scaled
            } else {
                baseSrc
            }
            workingBitmap = workBmp

            val outW = (workBmp.width * scaleX).toInt().coerceAtLeast(1)
            val outH = (workBmp.height * scaleY).toInt().coerceAtLeast(1)
            val dstBmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            outBmp = dstBmp

            val inType = inTensor.dataType()
            val outType = outTensor.dataType()
            val inQp = inTensor.quantizationParams()
            val outQp = outTensor.quantizationParams()
            val inElemBytes = if (inType == DataType.FLOAT32) 4 else 1
            val outElemBytes = if (outType == DataType.FLOAT32) 4 else 1

            val inTilePixels = tileW * tileH
            val outTilePixels = rawOutW * rawOutH
            val inBuf = ByteBuffer.allocateDirect(inTilePixels * 3 * inElemBytes).order(ByteOrder.nativeOrder())
            val outBuf = ByteBuffer.allocateDirect(outTilePixels * 3 * outElemBytes).order(ByteOrder.nativeOrder())
            val pixels = IntArray(inTilePixels)
            val outPixels = IntArray(outTilePixels)
            val rPlane = if (outChannelsFirst) IntArray(outTilePixels) else IntArray(0)
            val gPlane = if (outChannelsFirst) IntArray(outTilePixels) else IntArray(0)
            val bPlane = if (outChannelsFirst) IntArray(outTilePixels) else IntArray(0)
            val inFloatArray = if (inType == DataType.FLOAT32 && !inChannelsFirst) FloatArray(inTilePixels * 3) else FloatArray(0)
            val outFloatArray = if (outType == DataType.FLOAT32 && !outChannelsFirst) FloatArray(outTilePixels * 3) else FloatArray(0)
            val inFloatBuf = if (inFloatArray.isNotEmpty()) inBuf.asFloatBuffer() else null
            val outFloatBuf = if (outFloatArray.isNotEmpty()) outBuf.asFloatBuffer() else null
            val inv255 = 1f / 255f

            fun putChannel(ch: Int) {
                when (inType) {
                    DataType.UINT8 -> {
                        val s = if (inQp.scale > 0f) inQp.scale else (1f / 255f)
                        inBuf.put((((ch / 255f) / s) + inQp.zeroPoint).toInt().coerceIn(0, 255).toByte())
                    }
                    DataType.INT8 -> {
                        val s = if (inQp.scale > 0f) inQp.scale else (1f / 255f)
                        inBuf.put((((ch / 255f) / s) + inQp.zeroPoint).toInt().coerceIn(-128, 127).toByte())
                    }
                    else -> inBuf.putFloat(ch / 255f)
                }
            }

            fun readChannel(): Int {
                val f = when (outType) {
                    DataType.UINT8 -> {
                        val s = if (outQp.scale > 0f) outQp.scale else (1f / 255f)
                        ((outBuf.get().toInt() and 0xFF) - outQp.zeroPoint) * s
                    }
                    DataType.INT8 -> {
                        val s = if (outQp.scale > 0f) outQp.scale else (1f / 255f)
                        (outBuf.get().toInt() - outQp.zeroPoint) * s
                    }
                    else -> outBuf.float
                }
                return (f.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
            }

            var y = 0
            while (y < workBmp.height) {
                var x = 0
                while (x < workBmp.width) {
                    val cw = (workBmp.width - x).coerceAtMost(tileW)
                    val ch = (workBmp.height - y).coerceAtMost(tileH)
                    workBmp.getPixels(pixels, 0, tileW, x, y, cw, ch)
                    // Replicate edge pixels on partial tiles to avoid dark seam halos.
                    if (cw < tileW || ch < tileH) {
                        for (py in 0 until tileH) {
                            val sy = py.coerceAtMost(ch - 1) * tileW
                            val dy = py * tileW
                            for (px in 0 until tileW) {
                                if (py >= ch || px >= cw) {
                                    pixels[dy + px] = pixels[sy + px.coerceAtMost(cw - 1)]
                                }
                            }
                        }
                    }

                    var gpuOut: FloatArray? = null
                    val activeGpu = liteRtGpuModel
                    if (activeGpu != null && inFloatBuf != null) {
                        var fi = 0
                        for (i in 0 until inTilePixels) {
                            val p = pixels[i]
                            inFloatArray[fi++] = ((p ushr 16) and 0xFF) * inv255
                            inFloatArray[fi++] = ((p ushr 8) and 0xFF) * inv255
                            inFloatArray[fi++] = (p and 0xFF) * inv255
                        }
                        gpuOut = runCatching { runOnGpuThread { activeGpu.run(inFloatArray) } }.onFailure { err ->
                            PLog.w(TAG, "LiteRT GPU run failed, falling back to CPU: ${err.message}")
                            runCatching { runOnGpuThread { activeGpu.close() } }
                            liteRtGpuModel = null
                            activeBackend = NpuDelegateHelper.Backend.XNNPACK_CPU
                        }.getOrNull()
                        if (gpuOut != null && gpuOut.any { !it.isFinite() }) {
                            PLog.w(TAG, "LiteRT GPU returned non-finite FP16 values, falling back to CPU")
                            runCatching { runOnGpuThread { activeGpu.close() } }
                            liteRtGpuModel = null
                            activeBackend = NpuDelegateHelper.Backend.XNNPACK_CPU
                            gpuOut = null
                        }
                    }
                    if (gpuOut == null) {
                        if (inFloatBuf != null) {
                            var fi = 0
                            for (i in 0 until inTilePixels) {
                                val p = pixels[i]
                                inFloatArray[fi++] = ((p ushr 16) and 0xFF) * inv255
                                inFloatArray[fi++] = ((p ushr 8) and 0xFF) * inv255
                                inFloatArray[fi++] = (p and 0xFF) * inv255
                            }
                            inFloatBuf.rewind()
                            inFloatBuf.put(inFloatArray)
                        } else if (inChannelsFirst) {
                            inBuf.rewind()
                            for (c in 0 until 3) {
                                val shift = (2 - c) * 8
                                for (i in 0 until inTilePixels) {
                                    putChannel((pixels[i] ushr shift) and 0xFF)
                                }
                            }
                        } else {
                            inBuf.rewind()
                            for (i in 0 until inTilePixels) {
                                val px = pixels[i]
                                putChannel((px ushr 16) and 0xFF)
                                putChannel((px ushr 8) and 0xFF)
                                putChannel(px and 0xFF)
                            }
                        }
                        inBuf.rewind()
                        outBuf.rewind()
                        interp.run(inBuf, outBuf)
                        outBuf.rewind()
                    }

                    val finalOutFloats = gpuOut
                    if (finalOutFloats != null) {
                        var fi = 0
                        for (i in 0 until outTilePixels) {
                            val r = (finalOutFloats[fi++].coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
                            val g = (finalOutFloats[fi++].coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
                            val b = (finalOutFloats[fi++].coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
                            outPixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                        }
                    } else if (outFloatBuf != null) {
                        outFloatBuf.rewind()
                        outFloatBuf.get(outFloatArray)
                        var fi = 0
                        for (i in 0 until outTilePixels) {
                            val r = (outFloatArray[fi++].coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
                            val g = (outFloatArray[fi++].coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
                            val b = (outFloatArray[fi++].coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
                            outPixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                        }
                    } else if (outChannelsFirst) {
                        for (i in 0 until outTilePixels) rPlane[i] = readChannel()
                        for (i in 0 until outTilePixels) gPlane[i] = readChannel()
                        for (i in 0 until outTilePixels) bPlane[i] = readChannel()
                        for (i in 0 until outTilePixels) {
                            outPixels[i] = (0xFF shl 24) or (rPlane[i] shl 16) or (gPlane[i] shl 8) or bPlane[i]
                        }
                    } else {
                        for (i in 0 until outTilePixels) {
                            val r = readChannel()
                            val g = readChannel()
                            val b = readChannel()
                            outPixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                        }
                    }
                    val ox = (x * scaleX).toInt()
                    val oy = (y * scaleY).toInt()
                    val ocw = (cw * scaleX).toInt().coerceAtMost(outW - ox)
                    val och = (ch * scaleY).toInt().coerceAtMost(outH - oy)
                    dstBmp.setPixels(outPixels, 0, rawOutW, ox, oy, ocw, och)
                    x += tileW
                }
                y += tileH
            }
            dstBmp
        } catch (oom: OutOfMemoryError) {
            outBmp?.let { if (!it.isRecycled) it.recycle() }
            PLog.w(TAG, "OOM skipped during tiled restoration: ${oom.message}")
            bitmap
        } catch (err: Exception) {
            outBmp?.let { if (!it.isRecycled) it.recycle() }
            PLog.w(TAG, "Tiled restoration failed, returning original: ${err.message}")
            bitmap
        } finally {
            if (workingBitmap != null && workingBitmap !== bitmap && !workingBitmap.isRecycled) {
                workingBitmap.recycle()
            }
        }
    }

    /**
     * Enhances a saved JPEG file in-place using the loaded model while preserving EXIF tags
     * and writing atomically via a temporary file so captures are never corrupted.
     */
    fun enhancePhotoFileInPlace(photoFile: File, jpegQuality: Int = 95, maxOutputLongEdge: Int = DEFAULT_MAX_OUTPUT_EDGE): Boolean {
        if (!photoFile.exists() || photoFile.length() <= 0L || interpreter == null) return false
        return runCatching {
            val origExif = runCatching { ExifInterface(photoFile.absolutePath) }.getOrNull()
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(photoFile.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching false

            val decodeOpts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxOutputLongEdge) {
                sample *= 2
            }
            decodeOpts.inSampleSize = sample
            val src = BitmapFactory.decodeFile(photoFile.absolutePath, decodeOpts) ?: return@runCatching false
            val enhanced = try {
                enhanceBitmap(src, maxOutputLongEdge)
            } finally {
                // recycled below if replaced
            }
            if (enhanced === src) {
                if (!src.isRecycled) src.recycle()
                return@runCatching false
            }
            val tmp = File(photoFile.parentFile, "${photoFile.name}.sr_tmp")
            val written = try {
                FileOutputStream(tmp).use { out ->
                    enhanced.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(70, 100), out)
                }
            } finally {
                if (!src.isRecycled) src.recycle()
                if (enhanced !== src && !enhanced.isRecycled) enhanced.recycle()
            }
            if (!written || tmp.length() <= 0L) {
                tmp.delete()
                return@runCatching false
            }
            try {
                if (origExif != null) {
                    runCatching {
                        val newExif = ExifInterface(tmp.absolutePath)
                        EXIF_COPY_TAGS.forEach { tag ->
                            origExif.getAttribute(tag)?.let { v -> newExif.setAttribute(tag, v) }
                        }
                        newExif.saveAttributes()
                    }
                }
                if (!tmp.renameTo(photoFile)) {
                    tmp.copyTo(photoFile, overwrite = true)
                    tmp.delete()
                }
            } finally {
                if (tmp.exists()) tmp.delete()
            }
            PLog.i(TAG, "Auto-enhanced ${photoFile.name} with $activeModelName")
            true
        }.onFailure { err ->
            PLog.w(TAG, "enhancePhotoFileInPlace failed: ${err.message}")
        }.getOrDefault(false)
    }

    fun close() = synchronized(lock) { closeLocked() }

    private fun closeLocked() {
        val gpu = liteRtGpuModel
        liteRtGpuModel = null
        if (gpu != null) {
            runCatching { runOnGpuThread { gpu.close() } }
        }
        runCatching { interpreter?.close() }
        interpreter = null
        activeBackend = NpuDelegateHelper.Backend.XNNPACK_CPU
        activeModelName = null
        activeModelStamp = 0L
    }

    private fun <T> runOnGpuThread(block: () -> T): T {
        return if (isGpuThread.get() == true) {
            block()
        } else {
            gpuExecutor.submit<T> { block() }.get()
        }
    }

    companion object {
        private const val TAG = "TiledRestorationRunner"
        private const val MAX_MODEL_BYTES = 2L * 1024L * 1024L * 1024L
        private val isGpuThread = ThreadLocal.withInitial { false }
        private val gpuExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
            Thread {
                isGpuThread.set(true)
                r.run()
            }.apply {
                name = "LiteRtGpuRestore"
                isDaemon = true
            }
        }
        const val DEFAULT_MAX_OUTPUT_EDGE = 4096

        private val EXIF_COPY_TAGS = listOf(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_EXPOSURE_TIME,
            ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
            ExifInterface.TAG_FOCAL_LENGTH,
            ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
            ExifInterface.TAG_WHITE_BALANCE,
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
        )

        fun findBestInstalledModelFile(context: Context, preferredModelId: String = "AUTO"): File? {
            if (preferredModelId.isNotBlank() && preferredModelId != "AUTO") {
                val entry = ModelCatalog.entries.firstOrNull { it.id == preferredModelId }
                if (entry != null) {
                    val file = ModelCatalog.modelFile(context, entry)
                    if (file.isFile && file.length() > 1024L) {
                        return file
                    }
                }
            }
            val dirs = listOf(
                File(context.filesDir, "ml_restoration_models"),
                File(context.filesDir, "ml_catalog_downloads"),
            )
            return dirs.asSequence()
                .flatMap { it.listFiles()?.asSequence() ?: emptySequence() }
                .filter { f ->
                    val lower = f.name.lowercase()
                    f.isFile && f.length() > 1024L &&
                        lower.endsWith(".tflite") &&
                        !lower.contains("depth") &&
                        !lower.startsWith("nafnet") &&
                        !lower.startsWith("gfpgan") &&
                        !lower.startsWith("zerodce") &&
                        !lower.startsWith("dewarpnet") &&
                        !lower.startsWith("migan") &&
                        !lower.startsWith("dis_isnet") &&
                        !lower.startsWith("ormbg") &&
                        !lower.startsWith("modnet") &&
                        !lower.startsWith("unisal") &&
                        !lower.startsWith("efficientdet") &&
                        !lower.startsWith("efficientnet") &&
                        !lower.startsWith("deeplab") &&
                        !lower.startsWith("selfie_multiclass") &&
                        !lower.startsWith("mlsd") &&
                        !lower.startsWith("ppocr") &&
                        !lower.startsWith("mediapipe_") &&
                        !lower.startsWith("metric3d") &&
                        !lower.startsWith("tipsv2") &&
                        !lower.startsWith("midas") &&
                        !lower.startsWith("yolox") &&
                        !lower.startsWith("hair_segmenter")
                }
                .sortedByDescending { f ->
                    // Prioritize fast, universal W8A8/INT8 mobile SR models (same quality, 3-5x faster & cooler)
                    val n = f.name.lowercase()
                    when {
                        "sesr" in n && "w8a8" in n -> 10
                        "quicksr" in n && "w8a8" in n -> 9
                        "general_x4v3" in n && "w8a8" in n -> 8
                        "x4plus" in n && "w8a8" in n -> 7
                        "sesr" in n -> 4
                        "quicksr" in n -> 3
                        "general_x4v3" in n -> 2
                        "esrgan" in n -> 1
                        else -> 0
                    }
                }
                .firstOrNull()
                ?: ensureBundledRealEsrganStaged(context)
        }

        private const val BUNDLED_SR_ASSET = "real_esrgan_general_x4v3.tflite"

        @Volatile
        private var sharedInstance: TiledRestorationModelRunner? = null

        fun getShared(context: Context): TiledRestorationModelRunner {
            return sharedInstance ?: synchronized(this) {
                sharedInstance ?: TiledRestorationModelRunner(context.applicationContext).also {
                    sharedInstance = it
                }
            }
        }

        private fun ensureBundledRealEsrganStaged(context: Context): File? {
            return runCatching {
                val modelDir = File(context.filesDir, "ml_restoration_models").apply { mkdirs() }
                val dest = File(modelDir, BUNDLED_SR_ASSET)
                if (dest.isFile && dest.length() > 1024L) return@runCatching dest
                val tmp = File.createTempFile(BUNDLED_SR_ASSET, ".tmp", modelDir)
                context.assets.open(BUNDLED_SR_ASSET).use { input ->
                    FileOutputStream(tmp).use { output -> input.copyTo(output, bufferSize = 64 * 1024) }
                }
                if (tmp.length() > 1024L && (tmp.renameTo(dest) || run { tmp.copyTo(dest, overwrite = true); tmp.delete(); true })) {
                    PLog.i(TAG, "Staged bundled $BUNDLED_SR_ASSET (${dest.length() / 1024} KB) for offline Super-Res")
                    dest
                } else {
                    tmp.delete()
                    null
                }
            }.getOrNull()
        }
    }
}
