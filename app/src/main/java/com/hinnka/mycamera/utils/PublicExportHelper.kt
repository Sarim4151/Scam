package com.hinnka.mycamera.utils

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File

/**
 * Exports user-readable logs, crash traces, and `.cube` LUTs directly into the public
 * `Downloads/<subDir>/` folder via [MediaStore.Downloads] on Android 10+ (zero permissions,
 * immediately visible in every file manager — never trapped inside `Android/data/`).
 */
object PublicExportHelper {
    const val LOGS_SUBDIR = "Scam_Logs"
    const val LUTS_SUBDIR = "Scam_LUTs"

    /**
     * Writes [content] as a UTF-8 text file inside `Downloads/<subDir>/<fileName>`.
     * Returns a human-readable saved path string (e.g. `Downloads/Scam_Logs/foo.txt`), or `null` on failure.
     */
    fun saveTextToDownloads(
        context: Context,
        subDir: String,
        fileName: String,
        content: String,
        mimeType: String = "text/plain",
    ): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val saved = runCatching {
                val relPath = "${Environment.DIRECTORY_DOWNLOADS}/$subDir"
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, relPath)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching null
                resolver.openOutputStream(uri)?.use { os ->
                    os.write(content.toByteArray(Charsets.UTF_8))
                    os.flush()
                } ?: run {
                    resolver.delete(uri, null, null)
                    return@runCatching null
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "$relPath/$fileName"
            }.getOrNull()
            if (saved != null) return saved
        }
        return runCatching {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                subDir,
            ).apply { mkdirs() }
            val file = File(dir, fileName)
            file.writeText(content, Charsets.UTF_8)
            file.absolutePath
        }.getOrNull()
    }

    /**
     * Copies an already-encoded JPEG [file] straight into public `DCIM/Scam` via
     * [MediaStore.Images.Media] without re-decoding or re-applying LUTs/filters.
     */
    fun saveJpegFileToGallery(
        context: Context,
        file: File,
        displayName: String,
    ): String? {
        if (!file.exists() || file.length() <= 0L) return null
        return runCatching {
            val relPath = "${Environment.DIRECTORY_DCIM}/Scam"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, relPath)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@runCatching null
            resolver.openOutputStream(uri)?.use { os ->
                file.inputStream().use { ins -> ins.copyTo(os, bufferSize = 64 * 1024) }
                os.flush()
            } ?: run {
                resolver.delete(uri, null, null)
                return@runCatching null
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            "$relPath/$displayName"
        }.getOrNull()
    }
}
