package com.hinnka.mycamera.ui.camera

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.ml.SubjectAwareLightingEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/**
 * Strictly non-blocking (zero pointerInput) live viewfinder overlay that renders the active
 * segmentation model's foreground tint, crisp silhouette boundary outline, and tight bounding
 * box so you can see exactly what the camera is focusing on. Never baked into saved photos.
 */
@Composable
fun SubjectBoundaryOverlay(
    visible: Boolean,
    engine: SubjectAwareLightingEngine,
    activeModelLabel: String,
    subjectBounds: RectF?,
    accentColor: Color = Color(0xFF4ADE80),
    modifier: Modifier = Modifier,
) {
    if (!visible) return

    var overlayBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var maskBounds by remember { mutableStateOf<RectF?>(null) }
    val disposed = remember { AtomicBoolean(false) }

    DisposableEffect(Unit) {
        disposed.set(false)
        onDispose {
            disposed.set(true)
            overlayBitmap?.takeIf { !it.isRecycled }?.recycle()
            overlayBitmap = null
        }
    }

    LaunchedEffect(visible, engine) {
        while (visible && !disposed.get()) {
            val built = withContext(Dispatchers.Default) {
                val snap = engine.copyLatestMaskSnapshot() ?: return@withContext null
                buildBoundaryBitmap(snap.mask, snap.width, snap.height)
            }
            if (disposed.get()) {
                built?.first?.takeIf { !it.isRecycled }?.recycle()
                break
            }
            if (built != null) {
                val old = overlayBitmap
                overlayBitmap = built.first
                maskBounds = built.second
                if (old != null && old !== built.first && !old.isRecycled) {
                    old.recycle()
                }
            }
            delay(110L)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        val bmp = overlayBitmap?.takeIf { !it.isRecycled }
        val activeBox = maskBounds ?: subjectBounds
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (bmp != null) {
                drawImage(
                    image = bmp.asImageBitmap(),
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(bmp.width, bmp.height),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)),
                    filterQuality = FilterQuality.Low,
                )
            }
            if (activeBox != null) {
                val left = (activeBox.left * size.width).coerceIn(0f, size.width)
                val top = (activeBox.top * size.height).coerceIn(0f, size.height)
                val right = (activeBox.right * size.width).coerceIn(left, size.width)
                val bottom = (activeBox.bottom * size.height).coerceIn(top, size.height)
                val bw = right - left
                val bh = bottom - top
                if (bw > 24f && bh > 24f) {
                    // Subtle bounding frame with corner accent ticks
                    drawRoundRect(
                        color = accentColor.copy(alpha = 0.55f),
                        topLeft = Offset(left, top),
                        size = Size(bw, bh),
                        cornerRadius = CornerRadius(10f, 10f),
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                    val tick = minOf(18.dp.toPx(), bw * 0.22f, bh * 0.22f)
                    val strokeW = 2.6.dp.toPx()
                    val c = Color.White.copy(alpha = 0.92f)
                    // Top-left
                    drawLine(c, Offset(left, top), Offset(left + tick, top), strokeW)
                    drawLine(c, Offset(left, top), Offset(left, top + tick), strokeW)
                    // Top-right
                    drawLine(c, Offset(right, top), Offset(right - tick, top), strokeW)
                    drawLine(c, Offset(right, top), Offset(right, top + tick), strokeW)
                    // Bottom-left
                    drawLine(c, Offset(left, bottom), Offset(left + tick, bottom), strokeW)
                    drawLine(c, Offset(left, bottom), Offset(left, bottom - tick), strokeW)
                    // Bottom-right
                    drawLine(c, Offset(right, bottom), Offset(right - tick, bottom), strokeW)
                    drawLine(c, Offset(right, bottom), Offset(right, bottom - tick), strokeW)
                }
            }
        }

        // Compact status badge indicating live segmentation model in use
        Text(
            text = "SEG • $activeModelLabel",
            color = Color.White,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 14.dp, bottom = 140.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.56f))
                .border(0.8.dp, accentColor.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

private fun buildBoundaryBitmap(
    mask: FloatArray,
    w: Int,
    h: Int,
): Pair<Bitmap, RectF?>? {
    if (w < 4 || h < 4 || mask.size < w * h) return null
    val pixels = IntArray(w * h)
    val thr = 0.42f
    var minX = w
    var minY = h
    var maxX = -1
    var maxY = -1
    // Translucent emerald/green foreground tint (ARGB)
    val fillColor = (0x36 shl 24) or (0x4A shl 16) or (0xDE shl 8) or 0x80
    // Crisp white/bright-green boundary contour
    val edgeColor = (0xEC shl 24) or (0xD8 shl 16) or (0xFF shl 8) or 0xE5

    for (y in 0 until h) {
        val row = y * w
        val ym = (y - 1).coerceAtLeast(0) * w
        val yp = (y + 1).coerceAtMost(h - 1) * w
        for (x in 0 until w) {
            val v = mask[row + x]
            val inside = v >= thr
            if (inside) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
            val xm = (x - 1).coerceAtLeast(0)
            val xp = (x + 1).coerceAtMost(w - 1)
            val nIn = mask[ym + x] >= thr
            val sIn = mask[yp + x] >= thr
            val lIn = mask[row + xm] >= thr
            val rIn = mask[row + xp] >= thr
            val isEdge = inside != nIn || inside != sIn || inside != lIn || inside != rIn
            if (isEdge) {
                val grad = abs(mask[row + xp] - mask[row + xm]) + abs(mask[yp + x] - mask[ym + x])
                pixels[row + x] = if (grad > 0.08f) edgeColor else fillColor
            } else if (inside) {
                pixels[row + x] = fillColor
            }
        }
    }

    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bmp.setPixels(pixels, 0, w, 0, 0, w, h)
    val box = if (maxX > minX + 2 && maxY > minY + 2) {
        RectF(
            minX.toFloat() / (w - 1),
            minY.toFloat() / (h - 1),
            maxX.toFloat() / (w - 1),
            maxY.toFloat() / (h - 1),
        )
    } else null
    return bmp to box
}
