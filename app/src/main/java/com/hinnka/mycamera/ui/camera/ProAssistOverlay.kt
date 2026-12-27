package com.hinnka.mycamera.ui.camera

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.hinnka.mycamera.preview.FocusPeakingAndIreProcessor
import com.hinnka.mycamera.preview.ProAssistState
import com.hinnka.mycamera.viewmodel.CameraViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Live viewfinder overlay rendering Focus Peaking edges or IRE False-Color / Zebra warnings.
 * Completely idle (zero CPU/GPU work) whenever all Pro Assist monitors are switched OFF.
 */
@Composable
fun ProAssistOverlay(
    viewModel: CameraViewModel,
    modifier: Modifier = Modifier,
) {
    val cfg by ProAssistState.config.collectAsState()
    val active = cfg.peakingStyle.isEnabled || cfg.ireSettings.enabled || cfg.ireSettings.falseColorEnabled
    var overlayBitmap by remember { mutableStateOf<Bitmap?>(null) }

    DisposableEffect(active) {
        onDispose {
            overlayBitmap?.let { if (!it.isRecycled) it.recycle() }
            overlayBitmap = null
        }
    }

    LaunchedEffect(active, cfg.peakingStyle, cfg.peakingColor, cfg.ireSettings) {
        if (!active) {
            overlayBitmap?.let { if (!it.isRecycled) it.recycle() }
            overlayBitmap = null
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
                    val next = withContext(Dispatchers.Default) {
                        try {
                            if (cfg.peakingStyle.isEnabled) {
                                FocusPeakingAndIreProcessor.renderPeakingOverlay(
                                    frame, cfg.peakingStyle, cfg.peakingColor,
                                )
                            } else {
                                FocusPeakingAndIreProcessor.renderIreOverlay(
                                    frame, cfg.ireSettings,
                                )
                            }
                        } finally {
                            if (!frame.isRecycled) frame.recycle()
                        }
                    }
                    val prev = overlayBitmap
                    overlayBitmap = next
                    if (prev != null && prev !== next && !prev.isRecycled) prev.recycle()
                }
            }
            delay(180L)
        }
    }

    val bmp = overlayBitmap
    if (active && bmp != null && !bmp.isRecycled) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.fillMaxSize(),
        )
    }
}
