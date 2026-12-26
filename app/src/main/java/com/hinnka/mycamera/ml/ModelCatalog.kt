package com.hinnka.mycamera.ml

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

enum class CatalogModelCategory(val label: String) {
    DEPTH("Depth & 3D Normals"),
    DETECTION("Object, Segmentation & Scene"),
    RESTORATION("Super-Resolution & Restore"),
}

data class CatalogModelEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: CatalogModelCategory,
    val downloadUrl: String,
    val repoUrl: String,
    val builtInDepthModel: DepthModel.BuiltIn? = null,
)

/**
 * Verified direct download catalog for LiteRT / TFLite models (built-in Hugging Face depth
 * models, MediaPipe detection/segmentation/scene models, and Qualcomm AI Hub models).
 */
object ModelCatalog {
    val entries = listOf(
        CatalogModelEntry(
            id = "depth_anything_v3_small_fp16",
            title = "Depth Anything V3 Small (GPU FP16, ~52 MB)",
            subtitle = "Best daily balance of sharp edges, 3D geometry & speed (SHA-256 verified)",
            category = CatalogModelCategory.DEPTH,
            downloadUrl = "https://huggingface.co/litert-community/Depth-Anything-3-Small/resolve/5cd25d936e3fde2edef68f53b4123401454ac9c8/da3_small_gpu_fp16.tflite",
            repoUrl = "https://huggingface.co/litert-community/Depth-Anything-3-Small",
            builtInDepthModel = DepthModel.DEPTH_ANYTHING_V3,
        ),
        CatalogModelEntry(
            id = "apple_depth_pro_2_fp16",
            title = "Apple Depth Pro 2 (504×896 FP16, ~185 MB)",
            subtitle = "Highest still-photo edge detail (hair, foliage, glass). Research license; heavy on RAM",
            category = CatalogModelCategory.DEPTH,
            downloadUrl = "https://huggingface.co/Binjia/depth-pro-2-b-litert/resolve/e0b8153f70a8e5053fa39659abe8b868c347fb95/depth_pro_2_b_504x896_fp16_weights.tflite",
            repoUrl = "https://huggingface.co/apple/DepthPro2-B",
            builtInDepthModel = DepthModel.APPLE_DEPTH_PRO_2,
        ),
        CatalogModelEntry(
            id = "depth_anything_v2_float",
            title = "Depth Anything V2 (Float TFLite)",
            subtitle = "High-accuracy monocular depth for Portrait Bokeh & Focus Zones",
            category = CatalogModelCategory.DEPTH,
            downloadUrl = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/depth_anything_v2/releases/v0.70.0/depth_anything_v2-tflite-float.zip",
            repoUrl = "https://huggingface.co/qualcomm/Depth-Anything-V2",
        ),
        CatalogModelEntry(
            id = "efficientdet_lite0_int8",
            title = "EfficientDet-Lite0 (Object Detection, INT8)",
            subtitle = "Fast multi-object detection (~4 MB) for people, pets, food, cars & objects",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/object_detector/efficientdet_lite0/int8/1/efficientdet_lite0.tflite",
            repoUrl = "https://ai.google.dev/edge/mediapipe/solutions/vision/object_detector",
        ),
        CatalogModelEntry(
            id = "efficientdet_lite2_float",
            title = "EfficientDet-Lite2 (Object Detection, Float)",
            subtitle = "Higher-accuracy object detector (~19 MB) for detailed framing & lighting",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/object_detector/efficientdet_lite2/float32/1/efficientdet_lite2.tflite",
            repoUrl = "https://ai.google.dev/edge/mediapipe/solutions/vision/object_detector",
        ),
        CatalogModelEntry(
            id = "yolox_w8a8",
            title = "YOLOX (Object Detection, W8A8)",
            subtitle = "Qualcomm AI Hub quantized fast object detector",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/yolox/releases/v0.70.0/yolox-tflite-w8a8.zip",
            repoUrl = "https://huggingface.co/qualcomm/YOLOX",
        ),
        CatalogModelEntry(
            id = "deeplab_v3_seg",
            title = "DeepLab v3 (21-Class Object Segmentation)",
            subtitle = "Segments people, pets, cars, furniture & foreground objects (~3 MB)",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/image_segmenter/deeplab_v3/float32/1/deeplab_v3.tflite",
            repoUrl = "https://ai.google.dev/edge/mediapipe/solutions/vision/image_segmenter",
        ),
        CatalogModelEntry(
            id = "selfie_multiclass_256",
            title = "Selfie Multiclass 256 (Person / Hair / Skin)",
            subtitle = "6-class portrait & skin segmentation mask (~16 MB)",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/image_segmenter/selfie_multiclass_256x256/float32/1/selfie_multiclass_256x256.tflite",
            repoUrl = "https://ai.google.dev/edge/mediapipe/solutions/vision/image_segmenter",
        ),
        CatalogModelEntry(
            id = "efficientnet_lite0_int8",
            title = "EfficientNet-Lite0 (Scene Classifier, INT8)",
            subtitle = "Fast 1,000-class object & scene recognizer (~5 MB)",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/image_classifier/efficientnet_lite0/int8/1/efficientnet_lite0.tflite",
            repoUrl = "https://ai.google.dev/edge/mediapipe/solutions/vision/image_classifier",
        ),
        CatalogModelEntry(
            id = "efficientnet_lite2_float",
            title = "EfficientNet-Lite2 (Scene Classifier, Float)",
            subtitle = "Higher-accuracy 1,000-class object & scene recognizer (~24 MB)",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/image_classifier/efficientnet_lite2/float32/1/efficientnet_lite2.tflite",
            repoUrl = "https://ai.google.dev/edge/mediapipe/solutions/vision/image_classifier",
        ),
        CatalogModelEntry(
            id = "mediapipe_face_landmarker",
            title = "MediaPipe Face Mesh (478 3D Landmarks)",
            subtitle = "Crisp real-time 3D wireframe mesh for portraits & Studio Lighting (~3.8 MB)",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task",
            repoUrl = "https://ai.google.dev/edge/mediapipe/solutions/vision/face_landmarker",
        ),
        CatalogModelEntry(
            id = "realesrgan_general_x4v3_w8a8",
            title = "Real-ESRGAN General x4v3 (W8A8)",
            subtitle = "Fast quantized NPU/CPU 4x super-resolution & detail restoration",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/real_esrgan_general_x4v3/releases/v0.70.0/real_esrgan_general_x4v3-tflite-w8a8.zip",
            repoUrl = "https://huggingface.co/qualcomm/Real-ESRGAN-General-x4v3",
        ),
        CatalogModelEntry(
            id = "realesrgan_general_x4v3_float",
            title = "Real-ESRGAN General x4v3 (Float)",
            subtitle = "Full-precision 4x super-resolution for maximum fine texture",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/real_esrgan_general_x4v3/releases/v0.70.0/real_esrgan_general_x4v3-tflite-float.zip",
            repoUrl = "https://huggingface.co/qualcomm/Real-ESRGAN-General-x4v3",
        ),
        CatalogModelEntry(
            id = "realesrgan_x4plus_w8a8",
            title = "Real-ESRGAN x4plus (W8A8)",
            subtitle = "Fast quantized photo restoration & sharpening",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/real_esrgan_x4plus/releases/v0.70.0/real_esrgan_x4plus-tflite-w8a8.zip",
            repoUrl = "https://huggingface.co/qualcomm/Real-ESRGAN-x4plus",
        ),
        CatalogModelEntry(
            id = "realesrgan_x4plus_float",
            title = "Real-ESRGAN x4plus (Float)",
            subtitle = "Full-precision photo restoration & 4x upscaling",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/real_esrgan_x4plus/releases/v0.70.0/real_esrgan_x4plus-tflite-float.zip",
            repoUrl = "https://huggingface.co/qualcomm/Real-ESRGAN-x4plus",
        ),
        CatalogModelEntry(
            id = "quicksrnetlarge_float",
            title = "QuickSRNet Large (4x Fast SR)",
            subtitle = "Ultra-fast mobile super-resolution tuned for zoomed crops",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/quicksrnetlarge/releases/v0.70.0/quicksrnetlarge-tflite-float.zip",
            repoUrl = "https://huggingface.co/qualcomm/QuickSRNetLarge",
        ),
        CatalogModelEntry(
            id = "quicksrnetlarge_w8a8",
            title = "QuickSRNet Large (W8A8)",
            subtitle = "Fast quantized mobile 4x digital-zoom upscaler",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/quicksrnetlarge/releases/v0.70.0/quicksrnetlarge-tflite-w8a8.zip",
            repoUrl = "https://huggingface.co/qualcomm/QuickSRNetLarge",
        ),
        CatalogModelEntry(
            id = "sesr_m5_float",
            title = "SESR-M5 (Float Fast SR)",
            subtitle = "Sparsity-enforced mobile super-resolution for crisp low-power zoom detail",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/sesr_m5/releases/v0.50.2/sesr_m5-tflite-float.zip",
            repoUrl = "https://huggingface.co/qualcomm/SESR-M5",
        ),
        CatalogModelEntry(
            id = "sesr_m5_w8a8",
            title = "SESR-M5 (W8A8 Ultra-Fast)",
            subtitle = "Quantized NPU/CPU sparse super-resolution for rapid photo enhancement",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/sesr_m5/releases/v0.50.2/sesr_m5-tflite-w8a8.zip",
            repoUrl = "https://huggingface.co/qualcomm/SESR-M5",
        ),
    )

    private fun modelExt(entry: CatalogModelEntry): String =
        if (entry.downloadUrl.endsWith(".task", ignoreCase = true)) "task" else "tflite"

    fun modelFile(context: Context, entry: CatalogModelEntry): File {
        val dir = when (entry.category) {
            CatalogModelCategory.DETECTION -> File(context.filesDir, "ml_detection_models")
            else -> File(context.filesDir, "ml_catalog_downloads")
        }
        val primary = File(dir, "${entry.id}.${modelExt(entry)}")
        if (primary.exists() && primary.length() > 1024L) return primary
        // Compatibility fallback if an older download saved .task under .tflite
        val fallback = File(dir, "${entry.id}.tflite")
        return if (fallback.exists() && fallback.length() > 1024L) fallback else primary
    }

    fun isInstalled(context: Context, entry: CatalogModelEntry): Boolean {
        entry.builtInDepthModel?.let { builtIn ->
            return DepthModelManager.isInstalled(context, builtIn)
        }
        return modelFile(context, entry).let { it.exists() && it.length() > 1024L }
    }

    fun installedSizeBytes(context: Context, entry: CatalogModelEntry): Long {
        entry.builtInDepthModel?.let { builtIn ->
            return DepthModelManager.installedModelFileOrNull(context, builtIn)?.length() ?: 0L
        }
        return modelFile(context, entry).takeIf { it.exists() }?.length() ?: 0L
    }

    suspend fun deleteEntry(
        context: Context,
        entry: CatalogModelEntry,
        restorationRunner: TiledRestorationModelRunner? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            entry.builtInDepthModel?.let { builtIn ->
                DepthModelManager.deleteBuiltInModel(context, builtIn)
                return@runCatching entry.title
            }
            val dir = when (entry.category) {
                CatalogModelCategory.DETECTION -> File(context.filesDir, "ml_detection_models")
                else -> File(context.filesDir, "ml_catalog_downloads")
            }
            val tflite = File(dir, "${entry.id}.tflite")
            val task = File(dir, "${entry.id}.task")
            val zip = File(dir, "${entry.id}.zip")
            if (entry.category == CatalogModelCategory.DETECTION) {
                TfliteVisionModelRunner.invalidate(entry.id)
                if (entry.id == MediaPipeFaceMeshEngine.MODEL_ID) {
                    MediaPipeFaceMeshEngine.invalidate()
                }
            }
            if (entry.category == CatalogModelCategory.RESTORATION) {
                val active = restorationRunner?.modelName
                if (active != null && (active == entry.title || active == tflite.name)) {
                    restorationRunner.close()
                }
            }
            if (tflite.exists()) tflite.delete()
            if (task.exists()) task.delete()
            if (zip.exists()) zip.delete()
            entry.title
        }
    }

    suspend fun downloadAndExtractTflite(
        context: Context,
        entry: CatalogModelEntry,
        onProgress: (Float) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = if (entry.category == CatalogModelCategory.DETECTION) {
                File(context.filesDir, "ml_detection_models").apply { mkdirs() }
            } else {
                File(context.filesDir, "ml_catalog_downloads").apply { mkdirs() }
            }
            val cleanUrl = entry.downloadUrl.substringBefore('?')
            val isDirectTask = cleanUrl.endsWith(".task", ignoreCase = true)
            val isDirectTflite = cleanUrl.endsWith(".tflite", ignoreCase = true)
            val targetFile = when {
                isDirectTask -> File(dir, "${entry.id}.task")
                isDirectTflite -> File(dir, "${entry.id}.tflite")
                else -> File(dir, "${entry.id}.zip")
            }
            val partFile = File(dir, "${targetFile.name}.part")
            val conn = (URL(entry.downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = true
            }
            try {
                conn.connect()
                if (conn.responseCode !in 200..299) {
                    error("HTTP ${conn.responseCode} downloading ${entry.title}")
                }
                val totalBytes = conn.contentLengthLong
                conn.inputStream.use { input ->
                    FileOutputStream(partFile).use { out ->
                        val buf = ByteArray(64 * 1024)
                        var downloaded = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            downloaded += n
                            if (totalBytes > 0) {
                                onProgress((downloaded.toFloat() / totalBytes).coerceIn(0f, if (isDirectTflite || isDirectTask) 0.99f else 0.95f))
                            }
                        }
                    }
                }
                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }
            } catch (e: Throwable) {
                partFile.delete()
                throw e
            } finally {
                conn.disconnect()
            }

            if (isDirectTflite || isDirectTask) {
                onProgress(1f)
                return@runCatching targetFile
            }

            var extractedTflite: File? = null
            try {
                ZipInputStream(targetFile.inputStream().buffered()).use { zis ->
                    while (true) {
                        val ze = zis.nextEntry ?: break
                        if (!ze.isDirectory && ze.name.endsWith(".tflite", ignoreCase = true)) {
                            val outFile = File(dir, "${entry.id}.tflite")
                            try {
                                FileOutputStream(outFile).use { fos ->
                                    zis.copyTo(fos, bufferSize = 64 * 1024)
                                }
                                extractedTflite = outFile
                            } catch (t: Throwable) {
                                outFile.delete()
                                throw t
                            }
                            break
                        }
                    }
                }
            } finally {
                targetFile.delete()
            }
            onProgress(1f)
            extractedTflite ?: error("No .tflite file found in archive")
        }
    }

    suspend fun installEntry(
        context: Context,
        entry: CatalogModelEntry,
        restorationRunner: TiledRestorationModelRunner?,
        onProgress: (Float) -> Unit,
    ): Result<String> {
        if (entry.builtInDepthModel != null) {
            return Result.failure(
                IllegalStateException("Built-in depth models must be downloaded via DepthModelManager")
            )
        }
        val fileRes = downloadAndExtractTflite(context, entry, onProgress)
        val tfliteFile = fileRes.getOrElse { return Result.failure(it) }
        return runCatching {
            when (entry.category) {
                CatalogModelCategory.DEPTH -> {
                    val imported = DepthModelManager.importModel(
                        context = context,
                        uri = Uri.fromFile(tfliteFile),
                        outputType = DepthOutputType.INVERSE_DEPTH,
                    )
                    imported.displayName
                }
                CatalogModelCategory.DETECTION -> {
                    TfliteVisionModelRunner.invalidate(entry.id)
                    entry.title
                }
                CatalogModelCategory.RESTORATION -> {
                    restorationRunner?.loadFromFile(tfliteFile, entry.title)
                    entry.title
                }
            }
        }
    }
}
