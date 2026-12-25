package com.hinnka.mycamera.ui.camera

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/**
 * Flagship-style Zoom Minimap / Framing Guide overlay (strictly non-blocking, zero pointerInput).
 * Appears automatically when zoomed >= 2.0x to show the live viewfinder preview / cached 1x FOV
 * and a glowing rectangle marking the exact zoomed region.
 */
@Composable
fun ZoomMinimapOverlay(
    zoomRatio: Float,
    previewBitmap: Bitmap? = null,
    isLiveCroppedFallback: Boolean = false,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = zoomRatio >= 2.0f,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        val frac = (1f / zoomRatio.coerceAtLeast(1f)).coerceIn(0.06f, 0.92f)
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black.copy(alpha = 0.62f))
                .border(0.8.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(76.dp)
                    .height(56.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF1A1E26)),
            ) {
                if (previewBitmap != null && !previewBitmap.isRecycled) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alpha = if (isLiveCroppedFallback) 0.72f else 0.92f,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    // Highlighted zoomed region box (exact 1/zoomRatio area)
                    val bw = (w * frac).coerceAtLeast(6f)
                    val bh = (h * frac).coerceAtLeast(5f)
                    val bx = (w - bw) / 2f
                    val by = (h - bh) / 2f

                    // Slightly dim area outside the crop box so the active zoom region pops
                    val dim = Color.Black.copy(alpha = 0.34f)
                    drawRect(dim, Offset(0f, 0f), Size(w, by))
                    drawRect(dim, Offset(0f, by + bh), Size(w, h - (by + bh)))
                    drawRect(dim, Offset(0f, by), Size(bx, bh))
                    drawRect(dim, Offset(bx + bw, by), Size(w - (bx + bw), bh))

                    // Subtle rule-of-thirds grid representing the full 1x field of view
                    val grid = Color.White.copy(alpha = 0.16f)
                    drawLine(grid, Offset(w / 3f, 0f), Offset(w / 3f, h), 1f)
                    drawLine(grid, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), 1f)
                    drawLine(grid, Offset(0f, h / 3f), Offset(w, h / 3f), 1f)
                    drawLine(grid, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), 1f)

                    drawRect(
                        color = Color(0xFFFFD54F),
                        topLeft = Offset(bx, by),
                        size = Size(bw, bh),
                        style = Stroke(width = 2f),
                    )
                }
            }
            Text(
                text = String.format(Locale.US, "%.1fx • AREA", zoomRatio),
                color = Color(0xFFFFD54F),
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
