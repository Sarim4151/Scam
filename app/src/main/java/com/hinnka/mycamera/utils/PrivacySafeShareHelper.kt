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
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
            val rawW = bounds.outWidth
            val rawH = bounds.outHeight
            if (rawW <= 0 || rawH <= 0) return false
            val maxHeap = Runtime.getRuntime().maxMemory().coerceAtLeast(128L * 1024L * 1024L)
            val freeHeap = (maxHeap - (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()))
                .coerceAtLeast(32L * 1024L * 1024L)
            val safeMaxPixels = (freeHeap / 12L).coerceIn(2_000_000L, 16_000_000L)
            var sample = 1
            while ((rawW.toLong() / sample) * (rawH.toLong() / sample) > safeMaxPixels && sample < 8) {
                sample *= 2
            }
            val bmp = BitmapFactory.decodeFile(
                sourceFile.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample },
            ) ?: return false
            val cacheDir = File(context.cacheDir, "shared_clean").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outFile = File(cacheDir, "clean_$stamp.jpg")
            try {
                outFile.outputStream().use { os ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 95, os)
                    os.flush()
                }
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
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
