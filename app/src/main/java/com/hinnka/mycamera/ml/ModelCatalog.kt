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

enum class CatalogModelCategory {
    DEPTH,
    RESTORATION,
}

data class CatalogModelEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: CatalogModelCategory,
    val downloadUrl: String,
    val repoUrl: String,
)

/**
 * Verified direct download catalog for Qualcomm AI Hub LiteRT / TFLite models.
 */
object ModelCatalog {
    val entries = listOf(
        CatalogModelEntry(
            id = "depth_anything_v2_float",
            title = "Depth Anything V2 (Float TFLite)",
            subtitle = "High-accuracy monocular depth for Portrait Bokeh & Focus Zones",
            category = CatalogModelCategory.DEPTH,
            downloadUrl = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/depth_anything_v2/releases/v0.70.0/depth_anything_v2-tflite-float.zip",
            repoUrl = "https://huggingface.co/qualcomm/Depth-Anything-V2",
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

    suspend fun downloadAndExtractTflite(
        context: Context,
        entry: CatalogModelEntry,
        onProgress: (Float) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "ml_catalog_downloads").apply { mkdirs() }
            val zipFile = File(dir, "${entry.id}.zip")
            val conn = (URL(entry.downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = true
            }
            conn.connect()
            if (conn.responseCode !in 200..299) {
                error("HTTP ${conn.responseCode} downloading ${entry.title}")
            }
            val totalBytes = conn.contentLengthLong
            conn.inputStream.use { input ->
                FileOutputStream(zipFile).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var downloaded = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        downloaded += n
                        if (totalBytes > 0) {
                            onProgress((downloaded.toFloat() / totalBytes).coerceIn(0f, 0.95f))
                        }
                    }
                }
            }

            var extractedTflite: File? = null
            ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
                while (true) {
                    val ze = zis.nextEntry ?: break
                    if (!ze.isDirectory && ze.name.endsWith(".tflite", ignoreCase = true)) {
                        val outFile = File(dir, "${entry.id}.tflite")
                        FileOutputStream(outFile).use { fos ->
                            zis.copyTo(fos, bufferSize = 64 * 1024)
                        }
                        extractedTflite = outFile
                        break
                    }
                }
            }
            zipFile.delete()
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
                CatalogModelCategory.RESTORATION -> {
                    restorationRunner?.loadFromFile(tfliteFile, entry.title)
                    entry.title
                }
            }
        }
    }
}
