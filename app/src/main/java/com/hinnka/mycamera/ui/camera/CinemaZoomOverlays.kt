package com.hinnka.mycamera.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import com.hinnka.mycamera.camera.CinemaFramingGuide

/**
 * Purely visual cinema aspect-ratio letterbox / pillarbox guide overlay.
 * Uses zero pointerInput modifiers so viewfinder tap-to-focus & pinch-zoom remain 100% responsive.
 */
@Composable
fun CinemaFramingGuideOverlay(
    guide: CinemaFramingGuide,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val targetRatio = guide.ratio ?: return
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val viewRatio = w / h
        val maskColor = Color.Black.copy(alpha = 0.56f)
        val lineColor = accentColor.copy(alpha = 0.65f)

        if (targetRatio > viewRatio) {
            // Horizontal letterbox bars (e.g. 2.39:1, 2.00:1, 1.85:1)
            val activeH = w / targetRatio
            val barH = ((h - activeH) / 2f).coerceAtLeast(0f)
            drawRect(maskColor, Offset.Zero, Size(w, barH))
            drawRect(maskColor, Offset(0f, h - barH), Size(w, barH))
            drawLine(lineColor, Offset(0f, barH), Offset(w, barH), 1.2f)
            drawLine(lineColor, Offset(0f, h - barH), Offset(w, h - barH), 1.2f)
        } else {
            // Vertical pillarbox bars (e.g. 9:16 social crop guide)
            val activeW = h * targetRatio
            val barW = ((w - activeW) / 2f).coerceAtLeast(0f)
            drawRect(maskColor, Offset.Zero, Size(barW, h))
            drawRect(maskColor, Offset(w - barW, 0f), Size(barW, h))
            drawLine(lineColor, Offset(barW, 0f), Offset(barW, h), 1.2f)
            drawLine(lineColor, Offset(w - barW, 0f), Offset(w - barW, h), 1.2f)
        }
    }
}
