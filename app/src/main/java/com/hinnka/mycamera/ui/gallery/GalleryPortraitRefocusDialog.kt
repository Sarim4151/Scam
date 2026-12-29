package com.hinnka.mycamera.ui.gallery

import android.graphics.Bitmap
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.camera.PortraitBackgroundStyle
import com.hinnka.mycamera.camera.PortraitOpticsStore
import com.hinnka.mycamera.processor.PortraitDepthSidecarStore
import com.hinnka.mycamera.processor.PortraitOpticsPostProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Post-capture Portrait Refocus & Background Style re-edit dialog backed by the
 * persisted `.depth` sidecar stored in [PortraitDepthSidecarStore].
 */
@Composable
fun GalleryPortraitRefocusDialog(
    sourceBitmap: Bitmap,
    depthKey: String = "latest",
    onApply: (Bitmap) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var aperture by remember { mutableFloatStateOf(PortraitOpticsStore.state.value.apertureFStop) }
    var bgStyle by remember { mutableStateOf(PortraitOpticsStore.state.value.backgroundStyle) }
    var isApplying by remember { mutableStateOf(false) }
    var hasDepth by remember(depthKey) { mutableStateOf(false) }
    LaunchedEffect(depthKey) {
        hasDepth = withContext(kotlinx.coroutines.Dispatchers.IO) {
            PortraitDepthSidecarStore.loadFromDisk(context, depthKey) != null ||
                (depthKey == "latest" && PortraitDepthSidecarStore.lastDepthMap != null)
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isApplying) onDismiss() },
        title = { Text("Portrait Refocus") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (hasDepth) "Re-render background style & aperture using saved .depth map."
                    else "No saved .depth sidecar found for this photo — shoot in Portrait with Depth ON first.",
                    fontSize = 12.sp,
                    color = Color(0xFFD4D4D8),
                )
                if (hasDepth) {
                    Text(String.format(Locale.US, "Virtual Aperture: f/%.1f", aperture), fontSize = 12.sp)
                    Slider(
                        value = aperture,
                        onValueChange = { aperture = it },
                        valueRange = 1.2f..8.0f,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PortraitBackgroundStyle.entries.forEach { st ->
                            FilterChip(
                                selected = bgStyle == st,
                                onClick = { bgStyle = st },
                                label = { Text(st.label, fontSize = 11.sp) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = hasDepth && !isApplying,
                onClick = {
                    isApplying = true
                    scope.launch {
                        val prev = PortraitOpticsStore.state.value
                        try {
                            val depth = withContext(kotlinx.coroutines.Dispatchers.IO) {
                                PortraitDepthSidecarStore.loadFromDisk(context, depthKey)
                                    ?: if (depthKey == "latest") PortraitDepthSidecarStore.lastDepthMap else null
                            }
                            PortraitOpticsStore.update { it.copy(apertureFStop = aperture, backgroundStyle = bgStyle) }
                            val updated = withContext(Dispatchers.Default) {
                                // #5 Apply real depth-guided bokeh blur keyed to virtual aperture before optics post-process
                                val bokehBmp = if (depth != null && aperture < 7.2f) {
                                    applyDepthApertureBlur(sourceBitmap, depth, aperture)
                                } else sourceBitmap
                                var resultBmp: Bitmap? = null
                                try {
                                    resultBmp = PortraitOpticsPostProcessor.applyIfNeeded(bokehBmp, depth, context)
                                    resultBmp
                                } finally {
                                    if (bokehBmp !== sourceBitmap && bokehBmp !== resultBmp && !bokehBmp.isRecycled) {
                                        bokehBmp.recycle()
                                    }
                                }
                            }
                            onApply(updated)
                            onDismiss()
                        } finally {
                            PortraitOpticsStore.update { prev }
                            isApplying = false
                        }
                    }
                },
            ) {
                Text(if (isApplying) "Applying…" else "Apply")
            }
        },
        dismissButton = {
            TextButton(enabled = !isApplying, onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/**
 * Fast, lightweight depth-guided bokeh blur keyed to [apertureFStop] (f/1.2 = strong, f/8.0 = sharp).
 */
private fun applyDepthApertureBlur(
    source: Bitmap,
    depth: com.hinnka.mycamera.ml.RelativeDepthMap,
    apertureFStop: Float,
): Bitmap {
    val safeSrc = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
        source.config == Bitmap.Config.HARDWARE
    ) {
        source.copy(Bitmap.Config.ARGB_8888, false) ?: return source
    } else source
    var small: Bitmap? = null
    var blurFull: Bitmap? = null
    var blurUp: Bitmap? = null
    try {
        val w = safeSrc.width
        val h = safeSrc.height
        if (w < 8 || h < 8 || depth.width <= 0 || depth.height <= 0 || depth.values.isEmpty()) return source

        val strength = ((7.5f - apertureFStop) / 6.3f).coerceIn(0f, 1f)
        val radius = (1 + (strength * 5f).toInt()).coerceIn(1, 6)
        val downScale = (maxOf(w, h) / 480f).coerceAtLeast(1f)
        val bw = (w / downScale).toInt().coerceAtLeast(16)
        val bh = (h / downScale).toInt().coerceAtLeast(16)
        small = Bitmap.createScaledBitmap(safeSrc, bw, bh, true)
        val sPx = IntArray(bw * bh)
        small.getPixels(sPx, 0, bw, 0, 0, bw, bh)
        if (small !== safeSrc && !small.isRecycled) small.recycle()
        small = null

        val tmp = IntArray(bw * bh)
        val blurred = IntArray(bw * bh)
        for (y in 0 until bh) {
            val row = y * bw
            for (x in 0 until bw) {
                var r = 0; var g = 0; var b = 0; var c = 0
                for (dx in -radius..radius) {
                    val sx = (x + dx).coerceIn(0, bw - 1)
                    val p = sPx[row + sx]
                    r += (p shr 16) and 0xFF
                    g += (p shr 8) and 0xFF
                    b += p and 0xFF
                    c++
                }
                tmp[row + x] = (0xFF shl 24) or ((r / c) shl 16) or ((g / c) shl 8) or (b / c)
            }
        }
        for (y in 0 until bh) {
            val row = y * bw
            for (x in 0 until bw) {
                var r = 0; var g = 0; var b = 0; var c = 0
                for (dy in -radius..radius) {
                    val sy = (y + dy).coerceIn(0, bh - 1)
                    val p = tmp[sy * bw + x]
                    r += (p shr 16) and 0xFF
                    g += (p shr 8) and 0xFF
                    b += p and 0xFF
                    c++
                }
                blurred[row + x] = (0xFF shl 24) or ((r / c) shl 16) or ((g / c) shl 8) or (b / c)
            }
        }
        blurFull = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888).apply {
            setPixels(blurred, 0, bw, 0, 0, bw, bh)
        }
        blurUp = Bitmap.createScaledBitmap(blurFull, w, h, true)
        if (blurUp !== blurFull && !blurFull.isRecycled) blurFull.recycle()
        blurFull = null

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val rowSharp = IntArray(w)
        val rowBlur = IntArray(w)
        val dw = depth.width
        val dh = depth.height
        val dv = depth.values
        var minD = Float.POSITIVE_INFINITY
        var maxD = Float.NEGATIVE_INFINITY
        for (i in dv.indices step 4) {
            val v = dv[i]
            if (!v.isFinite()) continue
            if (v < minD) minD = v
            if (v > maxD) maxD = v
        }
        val span = (maxD - minD).takeIf { it.isFinite() && it > 1e-4f } ?: 1f
        for (y in 0 until h) {
            safeSrc.getPixels(rowSharp, 0, w, 0, y, w, 1)
            blurUp.getPixels(rowBlur, 0, w, 0, y, w, 1)
            val dy = (y * dh / h).coerceIn(0, dh - 1) * dw
            for (x in 0 until w) {
                val dx = (x * dw / w).coerceIn(0, dw - 1)
                val rawD = dv[dy + dx]
                val nearness = if (rawD.isFinite() && minD.isFinite()) {
                    ((rawD - minD) / span).coerceIn(0f, 1f)
                } else 1f
                val farMask = ((1f - nearness - 0.35f) / 0.45f).coerceIn(0f, 1f) * strength
                if (farMask <= 0.02f) continue
                val s = rowSharp[x]
                val bl = rowBlur[x]
                val inv = 1f - farMask
                val rr = (((s shr 16) and 0xFF) * inv + ((bl shr 16) and 0xFF) * farMask).toInt().coerceIn(0, 255)
                val gg = (((s shr 8) and 0xFF) * inv + ((bl shr 8) and 0xFF) * farMask).toInt().coerceIn(0, 255)
                val bb = ((s and 0xFF) * inv + (bl and 0xFF) * farMask).toInt().coerceIn(0, 255)
                rowSharp[x] = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
            }
            out.setPixels(rowSharp, 0, w, 0, y, w, 1)
        }
        return out
    } finally {
        small?.let { if (!it.isRecycled) it.recycle() }
        blurFull?.let { if (!it.isRecycled) it.recycle() }
        blurUp?.let { if (!it.isRecycled) it.recycle() }
        if (safeSrc !== source && !safeSrc.isRecycled) safeSrc.recycle()
    }
}
