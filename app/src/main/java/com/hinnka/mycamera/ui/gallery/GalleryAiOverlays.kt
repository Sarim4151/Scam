package com.hinnka.mycamera.ui.gallery

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Interactive draggable Before / After split-slider overlay for pixel-by-pixel inspection of
 * AI edits (Denoise, Deblur, GFPGAN, Zero-DCE, DewarpNet, Remaster, MI-GAN) before exporting.
 */
@Composable
fun GalleryAiBeforeAfterSlider(
    beforeBitmap: Bitmap,
    afterBitmap: Bitmap,
    onExport: () -> Unit,
    onDiscard: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    appliedSteps: List<String> = emptyList(),
) {
    var split by remember { mutableFloatStateOf(0.5f) }
    var viewW by remember { mutableIntStateOf(1) }
    val beforeImage = remember(beforeBitmap) { beforeBitmap.asImageBitmap() }
    val afterImage = remember(afterBitmap) { afterBitmap.asImageBitmap() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .zIndex(40f)
            .onSizeChanged { viewW = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    split = (offset.x / viewW.toFloat()).coerceIn(0.04f, 0.96f)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    split = (change.position.x / viewW.toFloat()).coerceIn(0.04f, 0.96f)
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (beforeBitmap.isRecycled || afterBitmap.isRecycled) return@Canvas
            val imgAspect = afterBitmap.width.toFloat() / afterBitmap.height.coerceAtLeast(1)
            val boxAspect = size.width / size.height.coerceAtLeast(1f)
            val dstW: Float
            val dstH: Float
            if (imgAspect > boxAspect) {
                dstW = size.width
                dstH = size.width / imgAspect
            } else {
                dstH = size.height
                dstW = size.height * imgAspect
            }
            val offX = (size.width - dstW) / 2f
            val offY = (size.height - dstH) / 2f
            val dstOff = IntOffset(offX.roundToInt(), offY.roundToInt())
            val dstSz = IntSize(dstW.roundToInt().coerceAtLeast(1), dstH.roundToInt().coerceAtLeast(1))
            val splitX = size.width * split

            // Draw AFTER on right side
            clipRect(left = splitX, top = 0f, right = size.width, bottom = size.height) {
                drawImage(
                    image = afterImage,
                    dstOffset = dstOff,
                    dstSize = dstSz,
                )
            }
            // Draw BEFORE on left side
            clipRect(left = 0f, top = 0f, right = splitX, bottom = size.height) {
                drawImage(
                    image = beforeImage,
                    dstOffset = dstOff,
                    dstSize = dstSz,
                )
            }
            // Crisp vertical divider line
            drawLine(
                color = Color.White,
                start = Offset(splitX, offY),
                end = Offset(splitX, offY + dstH),
                strokeWidth = 2.dp.toPx(),
            )
            // Drag handle circle
            val handleY = offY + dstH / 2f
            drawCircle(
                color = Color(0xCC141416),
                radius = 18.dp.toPx(),
                center = Offset(splitX, handleY),
            )
            drawCircle(
                color = Color.White,
                radius = 18.dp.toPx(),
                center = Offset(splitX, handleY),
                style = Stroke(width = 1.6.dp.toPx()),
            )
        }

        // BEFORE / AFTER badges
        Text(
            text = "BEFORE",
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = 48.dp, start = 16.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.62f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
        Text(
            text = "AFTER",
            color = Color(0xFF4ADE80),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 48.dp, end = 16.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.62f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )

        if (appliedSteps.isNotEmpty()) {
            Text(
                text = appliedSteps.mapIndexed { idx, s -> "${idx + 1}. $s" }.joinToString("  •  "),
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 92.dp, start = 16.dp, end = 16.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xD8141416))
                    .border(1.dp, Color(0xFF4ADE80).copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }

        // Bottom control bar
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 36.dp, start = 16.dp, end = 16.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xDC141416))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OverlayPillButton("Discard", Color.White.copy(alpha = 0.10f), Color(0xFFF87171), onDiscard)
            OverlayPillButton("Done", Color.White.copy(alpha = 0.12f), Color.White, onDone)
            OverlayPillButton("Export", Color(0xFF4ADE80).copy(alpha = 0.24f), Color(0xFF4ADE80), onExport)
        }
    }
}

private class BrushStroke(
    val points: MutableList<Offset>,
    val radiusFrac: Float,
)

/**
 * Brush / tap-to-erase mask painter for MI-GAN 512 Object Eraser.
 * Paint directly over the object or person you want erased and tap Erase.
 */
@Composable
fun GalleryAiBrushEraserOverlay(
    sourceBitmap: Bitmap,
    onApplyMask: (Bitmap) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strokes = remember { mutableStateListOf<BrushStroke>() }
    val brushSizes = listOf("S" to 0.030f, "M" to 0.055f, "L" to 0.090f)
    var sizeIdx by remember { mutableIntStateOf(1) }
    val activeRadiusFrac = brushSizes[sizeIdx].second

    var viewW by remember { mutableIntStateOf(1) }
    var viewH by remember { mutableIntStateOf(1) }
    var strokeVersion by remember { mutableIntStateOf(0) }
    val sourceImage = remember(sourceBitmap) { sourceBitmap.asImageBitmap() }

    fun imageRect(w: Float, h: Float): FloatArray {
        val imgAspect = sourceBitmap.width.toFloat() / sourceBitmap.height.coerceAtLeast(1)
        val boxAspect = w / h.coerceAtLeast(1f)
        val dstW: Float
        val dstH: Float
        if (imgAspect > boxAspect) {
            dstW = w
            dstH = w / imgAspect
        } else {
            dstH = h
            dstW = h * imgAspect
        }
        val offX = (w - dstW) / 2f
        val offY = (h - dstH) / 2f
        return floatArrayOf(offX, offY, dstW, dstH)
    }

    fun toNorm(pos: Offset): Offset {
        val r = imageRect(viewW.toFloat(), viewH.toFloat())
        val nx = ((pos.x - r[0]) / r[2].coerceAtLeast(1f)).coerceIn(0f, 1f)
        val ny = ((pos.y - r[1]) / r[3].coerceAtLeast(1f)).coerceIn(0f, 1f)
        return Offset(nx, ny)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .zIndex(42f),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged {
                    viewW = it.width.coerceAtLeast(1)
                    viewH = it.height.coerceAtLeast(1)
                }
                .pointerInput(sizeIdx) {
                    detectTapGestures { offset ->
                        val p = toNorm(offset)
                        strokes.add(BrushStroke(mutableListOf(p, p), activeRadiusFrac))
                        strokeVersion++
                    }
                }
                .pointerInput(sizeIdx) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            strokes.add(BrushStroke(mutableListOf(toNorm(offset)), activeRadiusFrac))
                            strokeVersion++
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            strokes.lastOrNull()?.points?.add(toNorm(change.position))
                            strokeVersion++
                        },
                    )
                },
        ) {
            if (sourceBitmap.isRecycled) return@Canvas
            @Suppress("UNUSED_EXPRESSION")
            strokeVersion
            val r = imageRect(size.width, size.height)
            val offX = r[0]
            val offY = r[1]
            val dstW = r[2]
            val dstH = r[3]

            drawImage(
                image = sourceImage,
                dstOffset = IntOffset(offX.roundToInt(), offY.roundToInt()),
                dstSize = IntSize(dstW.roundToInt().coerceAtLeast(1), dstH.roundToInt().coerceAtLeast(1)),
            )

            val minDim = min(dstW, dstH)
            strokes.forEach { st ->
                val sw = (st.radiusFrac * minDim * 2f).coerceAtLeast(8f)
                if (st.points.size == 1) {
                    val p = st.points[0]
                    drawCircle(
                        color = Color(0x99FF4D4D),
                        radius = sw / 2f,
                        center = Offset(offX + p.x * dstW, offY + p.y * dstH),
                    )
                } else if (st.points.size > 1) {
                    val path = Path().apply {
                        val first = st.points[0]
                        moveTo(offX + first.x * dstW, offY + first.y * dstH)
                        for (i in 1 until st.points.size) {
                            val pt = st.points[i]
                            lineTo(offX + pt.x * dstW, offY + pt.y * dstH)
                        }
                    }
                    drawPath(
                        path = path,
                        color = Color(0x99FF4D4D),
                        style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
        }

        // Top instruction pill
        Text(
            text = "Paint over the object to erase",
            color = Color.White,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xCC141416))
                .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )

        // Bottom brush & action bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 28.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xDC141416))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Brush:", color = Color.White.copy(alpha = 0.72f), fontSize = 11.sp)
                brushSizes.forEachIndexed { idx, (label, _) ->
                    val sel = idx == sizeIdx
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (sel) Color(0xFFFFB703).copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f))
                            .border(1.dp, if (sel) Color(0xFFFFB703) else Color.White.copy(alpha = 0.14f), CircleShape)
                            .clickable { sizeIdx = idx },
                    ) {
                        Text(label, color = if (sel) Color(0xFFFFB703) else Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OverlayPillButton("Cancel", Color.White.copy(alpha = 0.10f), Color.White, onCancel)
                OverlayPillButton("Clear", Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.85f)) {
                    strokes.clear()
                }
                OverlayPillButton(
                    label = "Erase",
                    bg = if (strokes.isNotEmpty()) Color(0xFF4ADE80).copy(alpha = 0.26f) else Color.White.copy(alpha = 0.06f),
                    fg = if (strokes.isNotEmpty()) Color(0xFF4ADE80) else Color.White.copy(alpha = 0.35f),
                    onClick = {
                        if (strokes.isEmpty()) return@OverlayPillButton
                        val maxSide = 512
                        val scale = min(1f, maxSide.toFloat() / max(sourceBitmap.width, sourceBitmap.height).coerceAtLeast(1))
                        val mw = (sourceBitmap.width * scale).toInt().coerceAtLeast(64)
                        val mh = (sourceBitmap.height * scale).toInt().coerceAtLeast(64)
                        val maskBmp = Bitmap.createBitmap(mw, mh, Bitmap.Config.ARGB_8888)
                        val canvas = AndroidCanvas(maskBmp)
                        canvas.drawColor(AndroidColor.BLACK)
                        val minDim = min(mw, mh)
                        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = AndroidColor.WHITE
                            style = Paint.Style.STROKE
                            strokeCap = Paint.Cap.ROUND
                            strokeJoin = Paint.Join.ROUND
                        }
                        strokes.forEach { st ->
                            val sw = (st.radiusFrac * minDim * 2f).coerceAtLeast(6f)
                            paint.strokeWidth = sw
                            if (st.points.size == 1) {
                                val p = st.points[0]
                                paint.style = Paint.Style.FILL
                                canvas.drawCircle(p.x * mw, p.y * mh, sw / 2f, paint)
                                paint.style = Paint.Style.STROKE
                            } else if (st.points.size > 1) {
                                val path = AndroidPath().apply {
                                    val first = st.points[0]
                                    moveTo(first.x * mw, first.y * mh)
                                    for (i in 1 until st.points.size) {
                                        val pt = st.points[i]
                                        lineTo(pt.x * mw, pt.y * mh)
                                    }
                                }
                                canvas.drawPath(path, paint)
                            }
                        }
                        onApplyMask(maskBmp)
                    },
                )
            }
        }
    }
}

@Composable
private fun OverlayPillButton(
    label: String,
    bg: Color,
    fg: Color,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        color = fg,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(0.8.dp, fg.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    )
}
