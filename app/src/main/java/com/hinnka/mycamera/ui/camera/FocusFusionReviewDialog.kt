package com.hinnka.mycamera.ui.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.camera.FocusFusionFrame
import com.hinnka.mycamera.camera.FocusFusionPhase
import com.hinnka.mycamera.camera.FocusFusionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Interactive Focus Fusion Refocus / Blend review screen (no heatmap).
 * - Pinch or double-tap to inspect sharpness
 * - Tap a thumbnail to include/exclude that focus plane
 * - Long-press a thumbnail to lock/unlock it as the alignment Anchor
 * - Blend N merges selected frames; Discard clears the session
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FocusFusionReviewDialog(
    state: FocusFusionState,
    accentColor: Color,
    onToggleFrame: (Int) -> Unit,
    onSetAnchor: (Int) -> Unit,
    onSelectAll: () -> Unit,
    onSavePlane: ((FocusFusionFrame) -> Unit)? = null,
    onBlend: () -> Unit,
    onDiscard: () -> Unit,
) {
    val frames = state.frames
    var activeIndex by remember(frames.size) { mutableIntStateOf(frames.size / 2) }
    val activeFrame = frames.getOrNull(activeIndex) ?: frames.firstOrNull()
    val isMerging = state.phase == FocusFusionPhase.MERGING

    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    var previewBmp by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(activeFrame?.file?.absolutePath) {
        val file = activeFrame?.file ?: return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) { decodeThumb(file, 1080) }
        previewBmp = loaded
    }
    DisposableEffect(Unit) {
        onDispose {
            previewBmp = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF50B0C10))
            .padding(horizontal = 14.dp, vertical = 18.dp),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        "Focus Fusion  •  ${state.selectedCount} of ${frames.size} selected",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "Tap frame to toggle  •  Hold to set Anchor  •  Double-tap / pinch to zoom",
                        color = Color(0xFF9CA3AF),
                        fontSize = 10.sp,
                    )
                }
                Text(
                    String.format(java.util.Locale.US, "%.1f×", scale),
                    color = accentColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Zoomable preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.2f) {
                                    scale = 1f; offsetX = 0f; offsetY = 0f
                                } else {
                                    scale = 2.6f
                                }
                            },
                        )
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val next = (scale * zoom).coerceIn(1f, 4f)
                            scale = next
                            if (next > 1.05f) {
                                offsetX += pan.x
                                offsetY += pan.y
                            } else {
                                offsetX = 0f; offsetY = 0f
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                val bmp = previewBmp
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Focus plane preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offsetX,
                                translationY = offsetY,
                            ),
                    )
                } else {
                    CircularProgressIndicator(color = accentColor)
                }
                if (isMerging) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.65f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = accentColor)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                "Aligning & blending ${state.selectedCount} frames…",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Frame filmstrip (tap = toggle include, long-press = anchor)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                frames.forEachIndexed { idx, frame ->
                    FusionFrameThumbnail(
                        frame = frame,
                        isActive = idx == activeIndex,
                        accentColor = accentColor,
                        modifier = Modifier.combinedClickable(
                            enabled = !isMerging,
                            onClick = {
                                if (activeIndex == idx) {
                                    onToggleFrame(frame.index)
                                } else {
                                    activeIndex = idx
                                }
                            },
                            onLongClick = { onSetAnchor(frame.index) },
                        ),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    enabled = !isMerging,
                    onClick = onDiscard,
                ) {
                    Text("Discard", color = Color(0xFFEF4444), fontSize = 12.sp)
                }
                TextButton(
                    enabled = !isMerging,
                    onClick = onSelectAll,
                ) {
                    Text("All", color = Color.White, fontSize = 12.sp)
                }
                if (onSavePlane != null && activeFrame != null) {
                    TextButton(
                        enabled = !isMerging,
                        onClick = { onSavePlane(activeFrame) },
                    ) {
                        Text("Save Plane", color = accentColor, fontSize = 11.sp)
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Button(
                    enabled = !isMerging && state.selectedCount >= 2,
                    onClick = onBlend,
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black),
                ) {
                    Text(
                        if (isMerging) "Blending…" else "Blend ${state.selectedCount}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun FusionFrameThumbnail(
    frame: FocusFusionFrame,
    isActive: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    var thumb by remember(frame.file.absolutePath) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(frame.file.absolutePath) {
        val loaded = withContext(Dispatchers.IO) { decodeThumb(frame.file, 160) }
        thumb = loaded
    }
    DisposableEffect(Unit) {
        onDispose { thumb = null }
    }

    val borderColor = when {
        frame.isAnchor -> Color(0xFFFBBF24)
        isActive -> accentColor
        frame.included -> Color.White.copy(alpha = 0.25f)
        else -> Color.Transparent
    }
    Column(
        modifier = modifier
            .width(72.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF181A22))
            .border(if (isActive || frame.isAnchor) 2.dp else 1.dp, borderColor, RoundedCornerShape(10.dp))
            .padding(3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(Color.Black),
        ) {
            val bmp = thumb
            if (bmp != null && !bmp.isRecycled) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = frame.distanceLabel,
                    contentScale = ContentScale.Crop,
                    alpha = if (frame.included) 1f else 0.35f,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (frame.isAnchor) {
                Text(
                    "ANCHOR",
                    color = Color.Black,
                    fontSize = 7.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .background(Color(0xFFFBBF24), RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                        .padding(horizontal = 3.dp, vertical = 1.dp),
                )
            }
        }
        Text(
            text = (if (frame.included) "✓ " else "✕ ") + frame.distanceLabel,
            color = if (frame.included) Color.White else Color(0xFF71717A),
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

private fun decodeThumb(file: File, maxEdge: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxEdge * 2) sample *= 2
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.RGB_565
    }
    val raw = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return@runCatching null
    val orientation = runCatching {
        androidx.exifinterface.media.ExifInterface(file.absolutePath).getAttributeInt(
            androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
            androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL,
        )
    }.getOrDefault(androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL)
    val matrix = android.graphics.Matrix().apply {
        when (orientation) {
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
            else -> return@runCatching raw
        }
    }
    val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    if (rotated !== raw && !raw.isRecycled) raw.recycle()
    rotated
}.getOrNull()

/**
 * Aesthetic dark frosted-glass live capture preview window shown during Focus Fusion sweeps.
 * Displays the latest real-photo frame (no harsh heatmap), live progress bar, distance tag,
 * compact captured thumbnail filmstrip, and a clean Cancel button.
 */
@Composable
fun FocusFusionLiveCaptureWindow(
    state: FocusFusionState,
    accentColor: Color,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val latest = state.frames.lastOrNull()
    val progress = if (state.totalCount > 0) {
        (state.capturedCount.toFloat() / state.totalCount.toFloat()).coerceIn(0f, 1f)
    } else 0f

    var previewBmp by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(latest?.file?.absolutePath) {
        val file = latest?.file ?: return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) { decodeThumb(file, 720) }
        previewBmp = loaded
    }
    DisposableEffect(Unit) {
        onDispose { previewBmp = null }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xD907080C))
            .padding(horizontal = 20.dp, vertical = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xF012141C))
                .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(26.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        "Focus Fusion",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "Hold steady • Capturing ${state.capturedCount} of ${state.totalCount}",
                        color = Color(0xFFA1A1AA),
                        fontSize = 11.sp,
                    )
                }
                Text(
                    latest?.distanceLabel ?: "Starting…",
                    color = Color.Black,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(accentColor)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }

            // Aesthetic real-photo preview card (no purple heatmap)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF0A0B0F))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = previewBmp
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Latest captured focus frame",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = accentColor, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Capturing first plane…", color = Color(0xFFA1A1AA), fontSize = 12.sp)
                    }
                }
            }

            // Smooth progress bar
            androidx.compose.material3.LinearProgressIndicator(
                progress = { progress },
                color = accentColor,
                trackColor = Color.White.copy(alpha = 0.12f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(50)),
            )

            // Captured thumbnail filmstrip
            if (state.frames.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.frames.forEachIndexed { idx, frame ->
                        FusionFrameThumbnail(
                            frame = frame,
                            isActive = idx == state.frames.lastIndex,
                            accentColor = accentColor,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Temp cache only — Gallery stays clean",
                    color = Color(0xFF71717A),
                    fontSize = 10.sp,
                )
                TextButton(onClick = onCancel) {
                    Text("Cancel", color = Color(0xFFEF4444), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
