package com.hinnka.mycamera.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import com.hinnka.mycamera.camera.InstantFilmProfile
import com.hinnka.mycamera.camera.TiltShiftState
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure-Android offline photo bakers for Polaroid / Instant Film prints and
 * Tilt-Shift miniature blur, saving directly into public `DCIM/Scam/`.
 */
object ProLabPhotoRenderer {
    fun renderPolaroidToGallery(
        context: Context,
        sourceFile: File,
        profile: InstantFilmProfile,
        photoId: String,
    ): String? {
        if (profile == InstantFilmProfile.OFF || !sourceFile.exists() || sourceFile.length() <= 0L) return null
        val src = decodeAdaptive(context, sourceFile, frameCount = 2) ?: return null
        var styled: Bitmap? = null
        var out: Bitmap? = null
        return try {
            styled = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
            val sCanvas = Canvas(styled)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            val cm = ColorMatrix()
            when (profile) {
                InstantFilmProfile.BW_600 -> cm.setSaturation(0f)
                InstantFilmProfile.FRESH_SX70 -> {
                    cm.setSaturation(0.92f)
                    cm.postConcat(ColorMatrix(floatArrayOf(
                        1.04f, 0f, 0f, 0f, 6f,
                        0f, 1.01f, 0f, 0f, 4f,
                        0f, 0f, 0.93f, 0f, -2f,
                        0f, 0f, 0f, 1f, 0f,
                    )))
                }
                InstantFilmProfile.EXPIRED_600 -> {
                    cm.setSaturation(0.78f)
                    cm.postConcat(ColorMatrix(floatArrayOf(
                        1.08f, 0f, 0f, 0f, 14f,
                        0f, 0.98f, 0f, 0f, 8f,
                        0f, 0f, 0.84f, 0f, 4f,
                        0f, 0f, 0f, 1f, 0f,
                    )))
                }
                InstantFilmProfile.INSTAX_COOL -> {
                    cm.setSaturation(1.06f)
                    cm.postConcat(ColorMatrix(floatArrayOf(
                        0.96f, 0f, 0f, 0f, 4f,
                        0f, 1.00f, 0f, 0f, 6f,
                        0f, 0f, 1.06f, 0f, 10f,
                        0f, 0f, 0f, 1f, 0f,
                    )))
                }
                InstantFilmProfile.OFF -> Unit
            }
            paint.colorFilter = ColorMatrixColorFilter(cm)
            sCanvas.drawBitmap(src, 0f, 0f, paint)

            // Subtle authentic lens vignette
            val vig = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    styled.width * 0.5f,
                    styled.height * 0.5f,
                    maxOf(styled.width, styled.height) * 0.72f,
                    intArrayOf(Color.TRANSPARENT, Color.argb(95, 20, 14, 10)),
                    floatArrayOf(0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            sCanvas.drawRect(0f, 0f, styled.width.toFloat(), styled.height.toFloat(), vig)

            val padSide = (src.width * 0.06f).toInt().coerceAtLeast(24)
            val padTop = padSide
            val padBottom = (src.width * 0.24f).toInt().coerceAtLeast(padSide * 3)
            out = Bitmap.createBitmap(
                src.width + padSide * 2,
                src.height + padTop + padBottom,
                Bitmap.Config.ARGB_8888,
            )
            val oCanvas = Canvas(out)
            oCanvas.drawColor(profile.borderHex.toInt())
            oCanvas.drawBitmap(styled, padSide.toFloat(), padTop.toFloat(), null)

            saveTempAndExport(context, out, "SCAM_${photoId.take(6)}_INSTANT.jpg")
        } finally {
            src.recycle()
            styled?.recycle()
            out?.recycle()
        }
    }

    fun renderTiltShiftToGallery(
        context: Context,
        sourceFile: File,
        cfg: TiltShiftState,
        photoId: String,
    ): String? {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return null
        val src = decodeAdaptive(context, sourceFile, frameCount = 3) ?: return null
        var small: Bitmap? = null
        var blurred: Bitmap? = null
        var mask: Bitmap? = null
        var out: Bitmap? = null
        return try {
            val w = src.width
            val h = src.height
            // Fast miniature bokeh blur via downsample + bilinear upscale
            val scale = (0.04f + (1f - cfg.strength.coerceIn(0f, 1f)) * 0.10f).coerceIn(0.03f, 0.20f)
            val sw = (w * scale).toInt().coerceAtLeast(24)
            val sh = (h * scale).toInt().coerceAtLeast(24)
            small = Bitmap.createScaledBitmap(src, sw, sh, true)
            blurred = Bitmap.createScaledBitmap(small, w, h, true)

            // Build sharp-band alpha mask (opaque where sharp, transparent where blurred)
            mask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val mCanvas = Canvas(mask)
            val cY = (cfg.centerY.coerceIn(0.1f, 0.9f)) * h
            val halfBand = (cfg.bandWidth.coerceIn(0.08f, 0.50f) * 0.5f) * h
            val feather = (0.14f * h).coerceAtLeast(16f)
            val p0 = ((cY - halfBand - feather) / h).coerceIn(0f, 1f)
            val p1 = ((cY - halfBand) / h).coerceIn(0f, 1f)
            val p2 = ((cY + halfBand) / h).coerceIn(0f, 1f)
            val p3 = ((cY + halfBand + feather) / h).coerceIn(0f, 1f)
            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, h.toFloat(),
                    intArrayOf(Color.TRANSPARENT, Color.WHITE, Color.WHITE, Color.TRANSPARENT),
                    floatArrayOf(p0, p1, p2, p3),
                    Shader.TileMode.CLAMP,
                )
            }
            mCanvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), maskPaint)

            val sharpMasked = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val smCanvas = Canvas(sharpMasked)
            smCanvas.drawBitmap(src, 0f, 0f, null)
            smCanvas.drawBitmap(mask, 0f, 0f, Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            })

            out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val oCanvas = Canvas(out)
            val satBoost = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.16f) })
            }
            oCanvas.drawBitmap(blurred, 0f, 0f, satBoost)
            oCanvas.drawBitmap(sharpMasked, 0f, 0f, satBoost)
            sharpMasked.recycle()

            saveTempAndExport(context, out, "SCAM_${photoId.take(6)}_TILTSHIFT.jpg")
        } finally {
            src.recycle()
            small?.recycle()
            blurred?.recycle()
            mask?.recycle()
            out?.recycle()
        }
    }

    private fun decodeAdaptive(context: Context, file: File, frameCount: Int): Bitmap? {
        val maxEdge = com.hinnka.mycamera.camera.DeviceCapabilityProfile.recommendedProcessingEdge(context, frameCount)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxEdge) sample *= 2
        return BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun saveTempAndExport(context: Context, bmp: Bitmap, displayName: String): String? {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val tmp = File(context.cacheDir, "prolab_${stamp}_${displayName}")
        return try {
            tmp.outputStream().use { os ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 95, os)
                os.flush()
            }
            PublicExportHelper.saveJpegFileToGallery(context, tmp, displayName)
        } finally {
            runCatching { tmp.delete() }
        }
    }
}
