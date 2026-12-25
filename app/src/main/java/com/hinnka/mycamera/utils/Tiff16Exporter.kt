package com.hinnka.mycamera.utils

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure Kotlin uncompressed 16-bit-per-channel RGB TIFF writer (little-endian baseline TIFF)
 * exporting directly to public `Downloads/Scam_TIFFs/` for banding-free grading in
 * Lightroom, Darktable, or DaVinci Resolve.
 */
object Tiff16Exporter {
    const val TIFFS_SUBDIR = "Scam_TIFFs"

    fun exportPhotoFileToTiff16(context: Context, jpegFile: File, label: String = "SCAM"): String? {
        if (!jpegFile.exists() || jpegFile.length() <= 0L) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(jpegFile.absolutePath, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return null
        val maxHeap = Runtime.getRuntime().maxMemory().coerceAtLeast(128L * 1024L * 1024L)
        val freeHeap = (maxHeap - (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()))
            .coerceAtLeast(32L * 1024L * 1024L)
        val safeMaxPixels = (freeHeap / 16L).coerceIn(2_000_000L, 16_000_000L)
        var sample = 1
        while ((rawW.toLong() / sample) * (rawH.toLong() / sample) > safeMaxPixels && sample < 8) {
            sample *= 2
        }
        val bmp = BitmapFactory.decodeFile(
            jpegFile.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        ) ?: return null
        return try {
            exportBitmapToTiff16(context, bmp, label)
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    fun exportBitmapToTiff16(context: Context, bitmap: Bitmap, label: String = "SCAM"): String? {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "${label}_${stamp}_16bit.tiff"
        val streamWriter: (OutputStream) -> Unit = { os -> writeTiff16(bitmap, os) }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val saved = runCatching {
                val relPath = "${Environment.DIRECTORY_DOWNLOADS}/$TIFFS_SUBDIR"
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "image/tiff")
                    put(MediaStore.Downloads.RELATIVE_PATH, relPath)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching null
                resolver.openOutputStream(uri)?.use(streamWriter) ?: run {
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
                TIFFS_SUBDIR,
            ).apply { mkdirs() }
            val outFile = File(dir, fileName)
            outFile.outputStream().use(streamWriter)
            outFile.absolutePath
        }.getOrNull()
    }

    private fun writeTiff16(bitmap: Bitmap, os: OutputStream) {
        val w = bitmap.width
        val h = bitmap.height
        val rowBytes = w * 6 // 3 channels * 2 bytes (uint16)
        val stripByteCount = rowBytes * h
        val numEntries = 12
        val ifdOffset = 8
        val ifdSize = 2 + numEntries * 12 + 4
        val bpsOffset = ifdOffset + ifdSize // 3 shorts = 6 bytes
        val xResOffset = bpsOffset + 6      // 2 ints = 8 bytes
        val yResOffset = xResOffset + 8     // 2 ints = 8 bytes
        val pixelOffset = yResOffset + 8

        val header = ByteBuffer.allocate(pixelOffset).order(ByteOrder.LITTLE_ENDIAN)
        header.put('I'.code.toByte()).put('I'.code.toByte())
        header.putShort(42)
        header.putInt(ifdOffset)

        header.putShort(numEntries.toShort())
        fun entry(tag: Int, type: Int, count: Int, valueOrOffset: Int) {
            header.putShort(tag.toShort())
            header.putShort(type.toShort())
            header.putInt(count)
            header.putInt(valueOrOffset)
        }
        entry(256, 4, 1, w)                  // ImageWidth (LONG)
        entry(257, 4, 1, h)                  // ImageLength (LONG)
        entry(258, 3, 3, bpsOffset)          // BitsPerSample (SHORT x3 = 16,16,16)
        entry(259, 3, 1, 1)                  // Compression = None
        entry(262, 3, 1, 2)                  // Photometric = RGB
        entry(273, 4, 1, pixelOffset)        // StripOffsets
        entry(277, 3, 1, 3)                  // SamplesPerPixel
        entry(278, 4, 1, h)                  // RowsPerStrip
        entry(279, 4, 1, stripByteCount)     // StripByteCounts
        entry(282, 5, 1, xResOffset)         // XResolution (RATIONAL)
        entry(283, 5, 1, yResOffset)         // YResolution (RATIONAL)
        entry(296, 3, 1, 2)                  // ResolutionUnit = inches
        header.putInt(0) // next IFD = 0

        // BitsPerSample: 16, 16, 16
        header.putShort(16).putShort(16).putShort(16)
        // XResolution = 300/1
        header.putInt(300).putInt(1)
        // YResolution = 300/1 (reserved padding)
        header.putInt(300).putInt(1)

        os.write(header.array())

        val rowPixels = IntArray(w)
        val rowOut = ByteArray(rowBytes)
        val rowBuf = ByteBuffer.wrap(rowOut).order(ByteOrder.LITTLE_ENDIAN)
        for (y in 0 until h) {
            bitmap.getPixels(rowPixels, 0, w, 0, y, w, 1)
            rowBuf.clear()
            for (x in 0 until w) {
                val px = rowPixels[x]
                // Scale 8-bit 0..255 cleanly to full 16-bit 0..65535 (v * 257)
                val r16 = ((px shr 16) and 0xFF) * 257
                val g16 = ((px shr 8) and 0xFF) * 257
                val b16 = (px and 0xFF) * 257
                rowBuf.putShort(r16.toShort())
                rowBuf.putShort(g16.toShort())
                rowBuf.putShort(b16.toShort())
            }
            os.write(rowOut)
        }
        os.flush()
    }
}
