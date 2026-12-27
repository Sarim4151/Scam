package com.hinnka.mycamera.ui.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.hinnka.mycamera.preview.FocusPeakingAndIreProcessor
import com.hinnka.mycamera.preview.ProAssistState
import com.hinnka.mycamera.preview.WaveformMonitorRenderer
import com.hinnka.mycamera.viewmodel.CameraViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Live viewfinder overlay rendering Focus Peaking edges AND IRE False-Color / Zebra warnings
 * (simultaneously when both are enabled) plus a Luma Waveform / RGB Parade monitor positioned
 * clear of the bottom frosted control dock. Zero overhead when all monitors are OFF.
 */
@Composable
fun ProAssistOverlay(
    viewModel: CameraViewModel,
    modifier: Modifier = Modifier,
) {
    val cfg by ProAssistState.config.collectAsState()
    val hasWaveform = cfg.waveformMode != WaveformMonitorRenderer.Mode.OFF
    val hasPeaking = cfg.peakingStyle.isEnabled
    val hasIre = cfg.ireSettings.enabled || cfg.ireSettings.falseColorEnabled
    val active = hasPeaking || hasIre || hasWaveform
    var overlayBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var waveformBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(active, cfg.peakingStyle, cfg.peakingColor, cfg.ireSettings, cfg.waveformMode) {
        if (!active) {
            overlayBitmap = null
            waveformBitmap = null
            return@LaunchedEffect
        }
        while (true) {
            val view = viewModel.glSurfaceView
            if (view != null) {
                val frame = withTimeoutOrNull(450L) {
                    suspendCancellableCoroutine<Bitmap?> { cont ->
                        var resumed = false
                        runCatching {
                            view.capturePreviewFrame(240) { bmp ->
                                if (!resumed && cont.isActive) {
                                    resumed = true
                                    cont.resume(bmp)
                                } else if (bmp != null && !bmp.isRecycled) {
                                    bmp.recycle()
                                }
                            }
                        }.onFailure {
                            if (!resumed && cont.isActive) {
                                resumed = true
                                cont.resume(null)
                            }
                        }
                    }
                }
                if (frame != null && !frame.isRecycled) {
                    val pair = withContext(Dispatchers.Default) {
                        try {
                            val peaking = if (hasPeaking) {
                                FocusPeakingAndIreProcessor.renderPeakingOverlay(
                                    frame, cfg.peakingStyle, cfg.peakingColor,
                                )
                            } else null
                            val ire = if (hasIre) {
                                FocusPeakingAndIreProcessor.renderIreOverlay(
                                    frame, cfg.ireSettings,
                                )
                            } else null
                            val ov = when {
                                peaking != null && ire != null -> {
                                    val c = Canvas(ire)
                                    c.drawBitmap(peaking, 0f, 0f, Paint())
                                    if (!peaking.isRecycled) peaking.recycle()
                                    ire
                                }
                                peaking != null -> peaking
                                else -> ire
                            }
                            val wf = if (hasWaveform) {
                                WaveformMonitorRenderer.render(frame, cfg.waveformMode)
                            } else null
                            ov to wf
                        } finally {
                            if (!frame.isRecycled) frame.recycle()
                        }
                    }
                    overlayBitmap = pair.first
                    waveformBitmap = pair.second
                    // Wait one frame so Compose never reads a recycled Bitmap during draw.
                    withFrameNanos { }
                }
            }
            delay(180L)
        }
    }

    val bmp = overlayBitmap
    val wfBmp = waveformBitmap
    if (active) {
        Box(modifier = modifier.fillMaxSize()) {
            if (bmp != null && !bmp.isRecycled) {
                val img = remember(bmp) { bmp.asImageBitmap() }
                Image(
                    bitmap = img,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (hasWaveform && wfBmp != null && !wfBmp.isRecycled) {
                val wfImg = remember(wfBmp) { wfBmp.asImageBitmap() }
                Image(
                    bitmap = wfImg,
                    contentDescription = "Waveform Monitor",
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 12.dp, bottom = 264.dp)
                        .size(width = 168.dp, height = 84.dp)
                        .clip(RoundedCornerShape(8.dp)),
                )
            }
        }
    }
}
