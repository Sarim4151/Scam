package com.hinnka.mycamera.ml

import android.content.Context
import com.hinnka.mycamera.utils.PLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Streaming HTTPS downloader for optional ONNX models stored under `filesDir/onnx_models/`.
 * Writes atomically via `.tmp` rename and optionally verifies SHA-256 digests.
 */
object OnnxModelDownloader {
    private const val TAG = "OnnxModelDownloader"

    suspend fun download(
        context: Context,
        url: String,
        fileName: String,
        expectedSha256: String? = null,
        onProgress: (percent: Int) -> Unit = {},
    ): Result<File> = withContext(Dispatchers.IO) {
        val dir = OnnxEnhancementRunner.modelsDir(context)
        val safeName = fileName.substringAfterLast('/').substringAfterLast('\\')
        val dest = File(dir, safeName)
        val tmp = File(dir, "$safeName.tmp")
        var conn: HttpURLConnection? = null
        runCatching {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = true
            }
            val code = conn!!.responseCode
            check(code in 200..299) { "HTTP $code downloading $safeName" }
            val total = conn!!.contentLengthLong
            val digest = if (!expectedSha256.isNullOrBlank()) MessageDigest.getInstance("SHA-256") else null

            conn!!.inputStream.use { input ->
                FileOutputStream(tmp).use { out ->
                    val buf = ByteArray(32 * 1024)
                    var readTotal = 0L
                    var lastPct = -1
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        digest?.update(buf, 0, n)
                        readTotal += n
                        if (total > 0L) {
                            val pct = ((readTotal * 100L) / total).toInt().coerceIn(0, 100)
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                    out.flush()
                }
            }
            if (digest != null) {
                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                check(actual.equals(expectedSha256, ignoreCase = true)) {
                    "SHA-256 mismatch for $safeName (expected $expectedSha256, got $actual)"
                }
            }
            check(tmp.renameTo(dest) || run {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
                true
            }) { "Failed to rename ${tmp.name} -> ${dest.name}" }
            PLog.i(TAG, "Downloaded ONNX model $safeName (${dest.length()} bytes)")
            dest
        }.onFailure {
            runCatching { tmp.delete() }
            PLog.e(TAG, "Failed downloading $safeName", it)
        }.also {
            conn?.disconnect()
        }
    }
}
