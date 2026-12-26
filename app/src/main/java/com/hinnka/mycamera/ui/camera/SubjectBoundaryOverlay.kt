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
 * Strictly non-blocking (zero pointerInput) live viewfinder overlay that renders ONLY a crisp
 * silhouette boundary outline and tight focus corner frame around the detected subject (no
 * full-screen green wash!). Scoped inside the viewfinder bounds so it never covers the top
 * bar, Pro controls, mode strip, or shutter area. Only rebuilds when a new mask version arrives.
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
    val smoother = remember { MaskSmoother() }

    DisposableEffect(Unit) {
        disposed.set(false)
        onDispose {
            disposed.set(true)
            smoother.reset()
            overlayBitmap?.takeIf { !it.isRecycled }?.recycle()
            overlayBitmap = null
        }
    }

    LaunchedEffect(visible, engine) {
        var lastVersion = -1L
        while (visible && !disposed.get()) {
            val ver = engine.getMaskVersion()
            if (ver != lastVersion) {
                lastVersion = ver
                val built = withContext(Dispatchers.Default) {
                    val snap = engine.copyLatestMaskSnapshot() ?: return@withContext null
                    val smoothed = smoother.smooth(snap.mask, snap.width, snap.height)
                    buildBoundaryBitmap(smoothed, snap.width, snap.height)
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
                } else {
                    val old = overlayBitmap
                    overlayBitmap = null
                    maskBounds = null
                    if (old != null && !old.isRecycled) old.recycle()
                }
            }
            delay(140L)
        }
    }

    // Keep outline & status badge strictly inside the preview area (never over top/Pro/shutter bars).
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 116.dp, bottom = 248.dp),
    ) {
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
                val areaFrac = (bw * bh) / (size.width * size.height).coerceAtLeast(1f)
                // Skip degenerate full-screen box so the frame only appears on real subjects.
                if (bw > 24f && bh > 24f && areaFrac < 0.85f) {
                    drawRoundRect(
                        color = accentColor.copy(alpha = 0.45f),
                        topLeft = Offset(left, top),
                        size = Size(bw, bh),
                        cornerRadius = CornerRadius(10f, 10f),
                        style = Stroke(width = 1.2.dp.toPx()),
                    )
                    val tick = minOf(18.dp.toPx(), bw * 0.22f, bh * 0.22f)
                    val strokeW = 2.4.dp.toPx()
                    val c = Color.White.copy(alpha = 0.92f)
                    drawLine(c, Offset(left, top), Offset(left + tick, top), strokeW)
                    drawLine(c, Offset(left, top), Offset(left, top + tick), strokeW)
                    drawLine(c, Offset(right, top), Offset(right - tick, top), strokeW)
                    drawLine(c, Offset(right, top), Offset(right, top + tick), strokeW)
                    drawLine(c, Offset(left, bottom), Offset(left + tick, bottom), strokeW)
                    drawLine(c, Offset(left, bottom), Offset(left, bottom - tick), strokeW)
                    drawLine(c, Offset(right, bottom), Offset(right - tick, bottom), strokeW)
                    drawLine(c, Offset(right, bottom), Offset(right, bottom - tick), strokeW)
                }
            }
        }

        // Compact badge tucked neatly at top-left inside the viewfinder (well clear of Pro/shutter/zoom controls)
        Text(
            text = "SEG • $activeModelLabel",
            color = Color.White.copy(alpha = 0.90f),
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 12.dp, top = 8.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(Color.Black.copy(alpha = 0.50f))
                .border(0.7.dp, accentColor.copy(alpha = 0.65f), RoundedCornerShape(7.dp))
                .padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
}

private class MaskSmoother {
    private var buf: FloatArray? = null
    private var lastW = 0
    private var lastH = 0

    fun smooth(raw: FloatArray, w: Int, h: Int): FloatArray {
        val count = w * h
        if (count <= 0 || raw.size < count) return raw
        val existing = buf
        if (existing == null || lastW != w || lastH != h || existing.size != count) {
            val copy = FloatArray(count)
            System.arraycopy(raw, 0, copy, 0, count)
            buf = copy
            lastW = w
            lastH = h
            return copy
        }
        val alpha = 0.48f
        val inv = 1f - alpha
        for (i in 0 until count) {
            existing[i] = existing[i] * inv + raw[i] * alpha
        }
        return existing
    }

    fun reset() {
        buf = null
        lastW = 0
        lastH = 0
    }
}

private fun buildBoundaryBitmap(
    mask: FloatArray,
    w: Int,
    h: Int,
): Pair<Bitmap, RectF?>? {
    if (w < 4 || h < 4 || mask.size < w * h) return null
    val total = w * h
    var minV = Float.POSITIVE_INFINITY
    var maxV = Float.NEGATIVE_INFINITY
    var insideCount = 0
    val thr = 0.50f
    for (i in 0 until total) {
        val v = mask[i]
        if (v < minV) minV = v
        if (v > maxV) maxV = v
        if (v >= thr) insideCount++
    }
    val coverage = insideCount.toFloat() / total.toFloat()
    // Guard against degenerate/unusable masks (entire frame or empty frame)
    if (maxV - minV < 0.08f || coverage > 0.86f || coverage < 0.01f) {
        return null
    }

    val pixels = IntArray(total)
    var minX = w
    var minY = h
    var maxX = -1
    var maxY = -1

    for (y in 0 until h) {
        val row = y * w
        val ym = (y - 1).coerceAtLeast(0) * w
        val yp = (y + 1).coerceAtMost(h - 1) * w
        for (x in 0 until w) {
            val v = mask[row + x]
            if (v >= thr) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
            val xm = (x - 1).coerceAtLeast(0)
            val xp = (x + 1).coerceAtMost(w - 1)
            val grad = abs(mask[row + xp] - mask[row + xm]) + abs(mask[yp + x] - mask[ym + x])

            // Crisp silhouette boundary outline ONLY — zero full-screen green tint!
            val dist = abs(v - thr)
            if (dist < 0.14f && grad > 0.05f) {
                val edgeFactor = ((1f - dist / 0.14f) * (0.50f + (grad * 2.4f).coerceAtMost(0.50f))).coerceIn(0f, 1f)
                val ea = (edgeFactor * 235f).toInt().coerceIn(0, 240)
                val r = (0x4A + (0xE8 - 0x4A) * edgeFactor).toInt().coerceIn(0, 255)
                val g = (0xDE + (0xFF - 0xDE) * edgeFactor).toInt().coerceIn(0, 255)
                val b = (0x80 + (0xEC - 0x80) * edgeFactor).toInt().coerceIn(0, 255)
                pixels[row + x] = (ea shl 24) or (r shl 16) or (g shl 8) or b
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
