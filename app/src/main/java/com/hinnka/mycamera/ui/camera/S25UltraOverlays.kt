package com.hinnka.mycamera.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt

/**
 * Draggable frosted-glass floating shutter button (S25 Ultra-style) for comfortable one-hand
 * capture. Persists its dragged normalized position via [onPositionChanged].
 */
@Composable
fun BoxScope.FloatingShutterButton(
    visible: Boolean,
    normX: Float,
    normY: Float,
    onPositionChanged: (Float, Float) -> Unit,
    onShutterClick: () -> Unit,
) {
    if (!visible) return
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val screenW = with(density) { config.screenWidthDp.dp.toPx() }.coerceAtLeast(1f)
    val screenH = with(density) { config.screenHeightDp.dp.toPx() }.coerceAtLeast(1f)
    val btnPx = with(density) { 58.dp.toPx() }

    var xFrac by remember(normX) { mutableFloatStateOf(normX.coerceIn(0.10f, 0.90f)) }
    var yFrac by remember(normY) { mutableFloatStateOf(normY.coerceIn(0.18f, 0.82f)) }

    val currentOnPositionChanged by androidx.compose.runtime.rememberUpdatedState(onPositionChanged)
    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    x = (xFrac * screenW - btnPx / 2f).roundToInt(),
                    y = (yFrac * screenH - btnPx / 2f).roundToInt(),
                )
            }
            .size(58.dp)
            .zIndex(19f)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.22f))
            .border(2.2.dp, Color.White.copy(alpha = 0.92f), CircleShape)
            .pointerInput(screenW, screenH) {
                detectDragGestures(
                    onDragEnd = { currentOnPositionChanged(xFrac, yFrac) },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        xFrac = (xFrac + dragAmount.x / screenW).coerceIn(0.10f, 0.90f)
                        yFrac = (yFrac + dragAmount.y / screenH).coerceIn(0.18f, 0.82f)
                    },
                )
            }
            .clickable(onClick = onShutterClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.88f)),
        )
    }
}

/**
 * Compact high-zoom framing stabilizer pill (appears automatically at >= 10x when enabled).
 */
@Composable
fun ZoomLockBadge(
    visible: Boolean,
    locked: Boolean,
    zoomRatio: Float,
    onToggleLock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible || zoomRatio < 10f) return
    val accent = if (locked) Color(0xFF34D399) else Color(0xFFFFD54F)
    Text(
        text = if (locked) "ZOOM LOCKED" else "STABILIZE",
        color = Color.Black,
        fontSize = 9.5.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(accent.copy(alpha = 0.92f))
            .clickable(onClick = onToggleLock)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/**
 * Strictly non-blocking crisp white document-corner framing brackets for quick receipt/page scans.
 */
@Composable
fun DocCornerGuideOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val l = w * 0.12f
        val r = w * 0.88f
        val t = h * 0.22f
        val b = h * 0.72f
        val len = minOf(w, h) * 0.085f
        val col = Color(0xFFFFD54F).copy(alpha = 0.88f)
        val stroke = 4.5f
        // Top-left
        drawLine(col, Offset(l, t), Offset(l + len, t), stroke, StrokeCap.Round)
        drawLine(col, Offset(l, t), Offset(l, t + len), stroke, StrokeCap.Round)
        // Top-right
        drawLine(col, Offset(r, t), Offset(r - len, t), stroke, StrokeCap.Round)
        drawLine(col, Offset(r, t), Offset(r, t + len), stroke, StrokeCap.Round)
        // Bottom-left
        drawLine(col, Offset(l, b), Offset(l + len, b), stroke, StrokeCap.Round)
        drawLine(col, Offset(l, b), Offset(l, b - len), stroke, StrokeCap.Round)
        // Bottom-right
        drawLine(col, Offset(r, b), Offset(r - len, b), stroke, StrokeCap.Round)
        drawLine(col, Offset(r, b), Offset(r, b - len), stroke, StrokeCap.Round)
    }
}
