package com.hinnka.mycamera.ui.camera

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
 * Live viewfinder overlay rendering Focus Peaking edges, IRE False-Color / Zebra warnings,
 * and a Luma Waveform / RGB Parade monitor. Zero overhead when all monitors are OFF.
 */
@Composable
fun ProAssistOverlay(
    viewModel: CameraViewModel,
    modifier: Modifier = Modifier,
) {
    val cfg by ProAssistState.config.collectAsState()
    val hasWaveform = cfg.waveformMode != WaveformMonitorRenderer.Mode.OFF
    val active = cfg.peakingStyle.isEnabled || cfg.ireSettings.enabled || cfg.ireSettings.falseColorEnabled || hasWaveform
    var overlayBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var waveformBitmap by remember { mutableStateOf<Bitmap?>(null) }

    DisposableEffect(active) {
        onDispose {
            overlayBitmap?.let { if (!it.isRecycled) it.recycle() }
            overlayBitmap = null
            waveformBitmap?.let { if (!it.isRecycled) it.recycle() }
            waveformBitmap = null
        }
    }

    LaunchedEffect(active, cfg.peakingStyle, cfg.peakingColor, cfg.ireSettings, cfg.waveformMode) {
        if (!active) {
            overlayBitmap?.let { if (!it.isRecycled) it.recycle() }
            overlayBitmap = null
            waveformBitmap?.let { if (!it.isRecycled) it.recycle() }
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
                            val ov = when {
                                cfg.peakingStyle.isEnabled -> FocusPeakingAndIreProcessor.renderPeakingOverlay(
                                    frame, cfg.peakingStyle, cfg.peakingColor,
                                )
                                cfg.ireSettings.enabled || cfg.ireSettings.falseColorEnabled -> FocusPeakingAndIreProcessor.renderIreOverlay(
                                    frame, cfg.ireSettings,
                                )
                                else -> null
                            }
                            val wf = if (hasWaveform) {
                                WaveformMonitorRenderer.render(frame, cfg.waveformMode)
                            } else null
                            ov to wf
                        } finally {
                            if (!frame.isRecycled) frame.recycle()
                        }
                    }
                    val prevOv = overlayBitmap
                    overlayBitmap = pair.first
                    if (prevOv != null && prevOv !== pair.first && !prevOv.isRecycled) prevOv.recycle()
                    val prevWf = waveformBitmap
                    waveformBitmap = pair.second
                    if (prevWf != null && prevWf !== pair.second && !prevWf.isRecycled) prevWf.recycle()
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
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (hasWaveform && wfBmp != null && !wfBmp.isRecycled) {
                Image(
                    bitmap = wfBmp.asImageBitmap(),
                    contentDescription = "Waveform Monitor",
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 12.dp, bottom = 148.dp)
                        .size(width = 168.dp, height = 84.dp)
                        .clip(RoundedCornerShape(8.dp)),
                )
            }
        }
    }
}
