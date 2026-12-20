package com.hinnka.mycamera.frame

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class SmartExifFrameStyle(val label: String) {
    OFF("Off"),
    GALLERY_MAT("Gallery Mat"),
    FILM_BORDER_35MM("35mm Border"),
    ;

    fun next(): SmartExifFrameStyle {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

/**
 * Smart EXIF Film Frame renderer & Capture-time Auto-Horizon Upright crop/rotate utility.
 */
object SmartExifFrame {
    fun renderFrame(
        source: Bitmap,
        style: SmartExifFrameStyle,
        exifSummary: String,
    ): Bitmap {
        if (style == SmartExifFrameStyle.OFF) return source
        val isMat = style == SmartExifFrameStyle.GALLERY_MAT
        val sidePad = (source.width * if (isMat) 0.06f else 0.03f).toInt().coerceAtLeast(16)
        val topPad = sidePad
        val bottomPad = (source.height * if (isMat) 0.14f else 0.10f).toInt().coerceAtLeast(64)
        val outW = source.width + sidePad * 2
        val outH = source.height + topPad + bottomPad

        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(if (isMat) Color.WHITE else Color.BLACK)
        canvas.drawBitmap(source, sidePad.toFloat(), topPad.toFloat(), null)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isMat) Color.rgb(34, 34, 34) else Color.rgb(225, 225, 225)
            textSize = (bottomPad * 0.28f).coerceIn(18f, 52f)
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            exifSummary,
            outW / 2f,
            (topPad + source.height + bottomPad * 0.58f),
            paint,
        )
        return out
    }

    /**
     * Auto-Horizon Upright: straightens [source] by [rollDegrees] with exact inscribed-rectangle
     * scale compensation so zero black corners appear.
     */
    fun autoStraightenHorizon(source: Bitmap, rollDegrees: Float): Bitmap {
        if (abs(rollDegrees) < 0.35f) return source
        val w = source.width.toFloat()
        val h = source.height.toFloat()
        val rad = Math.toRadians(abs(rollDegrees).toDouble())
        val c = abs(cos(rad)).toFloat()
        val s = abs(sin(rad)).toFloat()
        val scale = maxOf((w * c + h * s) / w, (w * s + h * c) / h, 1f)
        val matrix = Matrix().apply {
            postTranslate(-w / 2f, -h / 2f)
            postRotate(rollDegrees)
            postScale(scale, scale)
            postTranslate(w / 2f, h / 2f)
        }
        val out = Bitmap.createBitmap(source.width, source.height, source.config ?: Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }
}
