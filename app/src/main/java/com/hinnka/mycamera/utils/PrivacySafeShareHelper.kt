package com.hinnka.mycamera.utils

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Creates a privacy-safe copy of a photo stripped of GPS coordinates, device metadata,
 * timestamps, and EXIF blocks, then opens the Android share sheet.
 */
object PrivacySafeShareHelper {
    fun shareWithoutExif(context: Context, sourceFile: File): Boolean {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return false
        return runCatching {
            val bmp = BitmapFactory.decodeFile(sourceFile.absolutePath) ?: return false
            val cacheDir = File(context.cacheDir, "shared_clean").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outFile = File(cacheDir, "clean_$stamp.jpg")
            outFile.outputStream().use { os ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 95, os)
                os.flush()
            }
            bmp.recycle()
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile,
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, "Share Clean Photo (No EXIF/GPS)").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrElse { err ->
            PLog.w("PrivacySafeShare", "Failed clean share: ${err.message}")
            false
        }
    }
}
