package com.hinnka.mycamera.utils

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.provider.MediaStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * Pixel "Add Me" dual-shot compositor:
 * Merges Shot #1 (base scene) and Shot #2 (same frame after the photographer steps in)
 * using smooth feathered change-detection alpha blending so it works reliably on ANY phone
 * with people, pets, or objects — even without internet or Play Services model downloads.
 */
object AddMeCompositor {
    fun mergeAndSave(
        context: Context,
        base: Bitmap,
        withPhotographer: Bitmap,
        sensitivityThreshold: Float = 0.095f,
    ): String? {
        if (base.isRecycled || withPhotographer.isRecycled) return null
        val w = base.width
        val h = base.height
        if (w <= 0 || h <= 0) return null

        val second = if (withPhotographer.width != w || withPhotographer.height != h) {
            Bitmap.createScaledBitmap(withPhotographer, w, h, true)
        } else {
            withPhotographer
        }

        val total = w * h
        val pxA = IntArray(total)
        val pxB = IntArray(total)
        base.getPixels(pxA, 0, w, 0, 0, w, h)
        second.getPixels(pxB, 0, w, 0, 0, w, h)
        if (second !== withPhotographer && !second.isRecycled) second.recycle()

        // 1. Compute soft foreground difference alpha mask (detects the added person cleanly)
        val rawAlpha = FloatArray(total)
        val softSpan = 0.14f
        for (i in 0 until total) {
            val a = pxA[i]
            val b = pxB[i]
            val dr = abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)) / 255f
            val dg = abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)) / 255f
            val db = abs((a and 0xFF) - (b and 0xFF)) / 255f
            val diff = max(dr, max(dg, db))
            rawAlpha[i] = ((diff - sensitivityThreshold) / softSpan).coerceIn(0f, 1f)
        }

        // 2. Fast separable 3x3 box feathering pass to eliminate hard cutout seams
        val temp = FloatArray(total)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val xm = if (x > 0) x - 1 else x
                val xp = if (x + 1 < w) x + 1 else x
                temp[row + x] = (rawAlpha[row + xm] + rawAlpha[row + x] * 2f + rawAlpha[row + xp]) * 0.25f
            }
        }
        val outPx = IntArray(total)
        for (y in 0 until h) {
            val ym = if (y > 0) (y - 1) * w else y * w
            val row = y * w
            val yp = if (y + 1 < h) (y + 1) * w else y * w
            for (x in 0 until w) {
                val alpha = (temp[ym + x] + temp[row + x] * 2f + temp[yp + x]) * 0.25f
                if (alpha <= 0.01f) {
                    outPx[row + x] = pxA[row + x]
                } else if (alpha >= 0.99f) {
                    outPx[row + x] = pxB[row + x]
                } else {
                    val inv = 1f - alpha
                    val a = pxA[row + x]
                    val b = pxB[row + x]
                    val r = (((a shr 16) and 0xFF) * inv + ((b shr 16) and 0xFF) * alpha).toInt().coerceIn(0, 255)
                    val g = (((a shr 8) and 0xFF) * inv + ((b shr 8) and 0xFF) * alpha).toInt().coerceIn(0, 255)
                    val bl = ((a and 0xFF) * inv + (b and 0xFF) * alpha).toInt().coerceIn(0, 255)
                    outPx[row + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
                }
            }
        }

        val merged = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        merged.setPixels(outPx, 0, w, 0, 0, w, h)
        return try {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "scam_addme_$stamp.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Scam")
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            uri?.also { targetUri ->
                resolver.openOutputStream(targetUri)?.use { os ->
                    merged.compress(Bitmap.CompressFormat.JPEG, 95, os)
                }
            }?.toString()
        } finally {
            if (!merged.isRecycled) merged.recycle()
        }
    }
}
