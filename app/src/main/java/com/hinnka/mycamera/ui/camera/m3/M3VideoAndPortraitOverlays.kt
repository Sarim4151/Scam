package com.hinnka.mycamera.ui.camera.m3

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.hinnka.mycamera.camera.CameraState
import com.hinnka.mycamera.camera.PortraitBackgroundStyle
import com.hinnka.mycamera.camera.PortraitOpticsStore
import com.hinnka.mycamera.camera.RackFocusState
import com.hinnka.mycamera.camera.ZoomRampState
import com.hinnka.mycamera.raw.RawRenderingEngine
import com.hinnka.mycamera.video.CaptureMode
import com.hinnka.mycamera.video.SocialSafeGuide
import com.hinnka.mycamera.video.SocialSafeGuideOverlay
import com.hinnka.mycamera.video.TeleprompterOverlay
import com.hinnka.mycamera.video.VideoRecorder
import com.hinnka.mycamera.video.VideoVectorscopeOverlay
import com.hinnka.mycamera.video.VideoWaveformOverlay
import com.hinnka.mycamera.viewmodel.CameraViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Extracted out of M3CameraLayout to keep its JVM bytecode well under the 64 KB method limit.
 */
@Composable
internal fun BoxScope.M3VideoAndPortraitOverlays(
    viewModel: CameraViewModel,
    state: CameraState,
    rawRenderingEngine: RawRenderingEngine,
    adaptiveAccent: Color,
    stealthPureGlass: Boolean,
    redNightUi: Boolean,
    zoomRampState: ZoomRampState,
    rackFocusState: RackFocusState,
) {
    val cinemaMonitorState by viewModel.cinemaMonitoringState.collectAsState()
    val teleprompterState by viewModel.teleprompterState.collectAsState()
    val audioState by viewModel.audioConsoleController.state.collectAsState()
    val videoTelemetry by VideoRecorder.liveTelemetry.collectAsState()

    if (cinemaMonitorState.vectorscopeEnabled) {
        var vecPoints by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
        LaunchedEffect(cinemaMonitorState.vectorscopeEnabled, viewModel.previewThumbnail) {
            val bmp = viewModel.previewThumbnail
            if (bmp != null && !bmp.isRecycled && bmp.width >= 16 && bmp.height >= 16) {
                vecPoints = withContext(Dispatchers.Default) {
                    val pts = ArrayList<Pair<Float, Float>>(196)
                    val stepX = (bmp.width / 14).coerceAtLeast(1)
                    val stepY = (bmp.height / 14).coerceAtLeast(1)
                    var y = 0
                    while (y < bmp.height) {
                        var x = 0
                        while (x < bmp.width) {
                            val px = bmp.getPixel(x, y)
                            val r = ((px shr 16) and 0xFF) / 255f
                            val g = ((px shr 8) and 0xFF) / 255f
                            val b = (px and 0xFF) / 255f
                            val cb = -0.1687f * r - 0.3313f * g + 0.5f * b
                            val cr = 0.5f * r - 0.4187f * g - 0.0813f * b
                            pts.add(cb to cr)
                            x += stepX
                        }
                        y += stepY
                    }
                    pts
                }
            }
        }
        VideoVectorscopeOverlay(
            chromaPoints = vecPoints,
            onClose = { viewModel.updateCinemaMonitoring { it.copy(vectorscopeEnabled = false) } },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .zIndex(12f)
                .padding(top = 252.dp, end = 66.dp),
        )
    }

    if (cinemaMonitorState.waveformEnabled) {
        LaunchedEffect(cinemaMonitorState.waveformEnabled, viewModel.previewThumbnail) {
            val bmp = viewModel.previewThumbnail
            if (bmp != null && !bmp.isRecycled && bmp.width >= 24 && bmp.height >= 4) {
                val bins = withContext(Dispatchers.Default) {
                    val n = 24
                    val stepX = (bmp.width / n).coerceAtLeast(1)
                    val stepY = (bmp.height / 12).coerceAtLeast(1)
                    List(n) { col ->
                        val x = (col * stepX).coerceIn(0, bmp.width - 1)
                        var sum = 0f
                        var count = 0
                        var y = 0
                        while (y < bmp.height) {
                            val px = bmp.getPixel(x, y)
                            val r = (px shr 16) and 0xFF
                            val g = (px shr 8) and 0xFF
                            val b = px and 0xFF
                            sum += (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f
                            count += 1
                            y += stepY
                        }
                        if (count > 0) (sum / count).coerceIn(0f, 1f) else 0f
                    }
                }
                VideoRecorder.updateWaveformColumns(bins)
            }
        }
        VideoWaveformOverlay(
            columns = videoTelemetry.waveformColumns,
            onClose = { viewModel.updateCinemaMonitoring { it.copy(waveformEnabled = false) } },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .zIndex(12f)
                .padding(top = if (cinemaMonitorState.vectorscopeEnabled) 356.dp else 252.dp, end = 66.dp),
        )
    }

    if (cinemaMonitorState.safeGuide != SocialSafeGuide.OFF) {
        SocialSafeGuideOverlay(
            guide = cinemaMonitorState.safeGuide,
            modifier = Modifier.fillMaxSize().zIndex(6f),
        )
    }

    val autoStopSec by viewModel.videoAutoStopSeconds.collectAsState()
    LaunchedEffect(state.videoRecordingState.isRecording, state.videoRecordingState.elapsedMs, autoStopSec) {
        if (state.videoRecordingState.isRecording && autoStopSec > 0 && state.videoRecordingState.elapsedMs >= autoStopSec * 1000L) {
            viewModel.stopVideoRecording()
        }
    }

    val orientLock by viewModel.videoOrientationLock.collectAsState()
    val hostActivity = LocalContext.current as? Activity
    LaunchedEffect(state.captureMode, orientLock) {
        if (hostActivity != null) {
            hostActivity.requestedOrientation = if (state.captureMode == CaptureMode.VIDEO) {
                when (orientLock) {
                    "PORTRAIT" -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    "LANDSCAPE" -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                    else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            } else {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
    }

    if (state.captureMode == CaptureMode.VIDEO && zoomRampState.enabled) {
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .zIndex(21f)
                .padding(bottom = if (rackFocusState.enabled) 216.dp else 176.dp)
                .background(Color.Black.copy(alpha = 0.68f), RoundedCornerShape(18.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "RAMP ${zoomRampState.duration.label}",
                color = Color(0xFFD4D4D8),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { viewModel.zoomRampController.cycleDuration() },
            )
            Text(
                text = if (zoomRampState.isRunning) "STOP" else "ZOOM",
                color = Color.Black,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(adaptiveAccent, RoundedCornerShape(10.dp))
                    .clickable { viewModel.triggerZoomRamp() }
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
    }

    var videoScreenDimmed by remember { mutableStateOf(false) }
    LaunchedEffect(state.videoRecordingState.isRecording) {
        if (!state.videoRecordingState.isRecording) {
            videoScreenDimmed = false
        }
    }
    if (state.captureMode == CaptureMode.VIDEO && state.videoRecordingState.isRecording) {
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .zIndex(21f)
                .padding(bottom = 132.dp)
                .background(Color.Black.copy(alpha = 0.68f), RoundedCornerShape(18.dp))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (state.videoRecordingState.isPaused) "RESUME" else "PAUSE",
                color = if (state.videoRecordingState.isPaused) adaptiveAccent else Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable {
                    if (state.videoRecordingState.isPaused) viewModel.resumeVideoRecording()
                    else viewModel.pauseVideoRecording()
                },
            )
            Text(
                text = "SNAP",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { viewModel.snapPhotoWhileRecording() },
            )
            Text(
                text = if (videoScreenDimmed) "WAKE" else "DIM",
                color = Color(0xFFD4D4D8),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { videoScreenDimmed = !videoScreenDimmed },
            )
        }
    }

    if (videoScreenDimmed && state.videoRecordingState.isRecording) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(50f)
                .background(Color.Black.copy(alpha = 0.85f))
                .clickable { videoScreenDimmed = false },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "REC DIMMED • Tap to wake",
                color = Color.White.copy(alpha = 0.45f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }

    if (state.captureMode == CaptureMode.VIDEO && rackFocusState.enabled) {
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .zIndex(21f)
                .padding(bottom = 176.dp)
                .background(Color.Black.copy(alpha = 0.68f), RoundedCornerShape(18.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (rackFocusState.pointA != null) "A✓" else "SET A",
                color = if (!rackFocusState.atPointB && rackFocusState.pointA != null) adaptiveAccent else Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { viewModel.rackFocusController.setPointA(state.focusDistance) },
            )
            Text(
                text = if (rackFocusState.pointB != null) "B✓" else "SET B",
                color = if (rackFocusState.atPointB && rackFocusState.pointB != null) adaptiveAccent else Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { viewModel.rackFocusController.setPointB(state.focusDistance) },
            )
            Text(
                text = rackFocusState.duration.label,
                color = Color(0xFFD4D4D8),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { viewModel.rackFocusController.cycleDuration() },
            )
            Text(
                text = if (rackFocusState.isPulling) "STOP" else "PULL",
                color = Color.Black,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(adaptiveAccent, RoundedCornerShape(10.dp))
                    .clickable { viewModel.triggerRackFocusPull() }
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
    }

    val rustActive = remember { com.hinnka.mycamera.nativebridge.RustImageEngine.isAvailable }
    var heldOriginalEngine by remember { mutableStateOf<RawRenderingEngine?>(null) }
    val latestEngine by rememberUpdatedState(rawRenderingEngine)
    if (rawRenderingEngine != RawRenderingEngine.Standard && !stealthPureGlass || heldOriginalEngine != null) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .zIndex(12f)
                .padding(top = 148.dp, end = if (state.isProfessionalMode || state.captureMode == CaptureMode.VIDEO) 66.dp else 14.dp),
        ) {
            if (rustActive) {
                Text(
                    text = "RS",
                    color = adaptiveAccent,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 5.dp, vertical = 4.dp),
                )
            }
            Text(
                text = if (heldOriginalEngine != null) "ORIG" else "CMP",
                color = if (heldOriginalEngine != null) Color.Black else Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(
                        if (heldOriginalEngine != null) adaptiveAccent else Color.Black.copy(alpha = 0.55f),
                        RoundedCornerShape(8.dp),
                    )
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                val saved = latestEngine
                                if (saved != RawRenderingEngine.Standard) {
                                    heldOriginalEngine = saved
                                    viewModel.setRawColorEngine(RawRenderingEngine.Standard)
                                }
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    heldOriginalEngine?.let { viewModel.setRawColorEngine(it) }
                                    heldOriginalEngine = null
                                }
                            }
                        )
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }

    val micClipNow = if (state.videoRecordingState.isRecording) {
        videoTelemetry.audioClipping
    } else {
        audioState.clippingDetected
    }
    if (state.captureMode == CaptureMode.VIDEO && micClipNow) {
        Text(
            text = "MIC CLIP",
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopStart)
                .zIndex(12f)
                .padding(top = 186.dp, start = 14.dp)
                .background(Color(0xD9EF4444), RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }

    TeleprompterOverlay(
        state = teleprompterState,
        onTogglePlay = { viewModel.updateTeleprompter { it.copy(isPlaying = !it.isPlaying) } },
        onSpeedChange = { spd -> viewModel.updateTeleprompter { it.copy(scrollSpeed = spd) } },
        onFontSizeChange = { sp -> viewModel.updateTeleprompter { it.copy(fontSizeSp = sp) } },
        onScriptChange = { txt -> viewModel.updateTeleprompter { it.copy(script = txt) } },
        onClose = { viewModel.updateTeleprompter { it.copy(visible = false, isPlaying = false) } },
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 88.dp),
    )

    if (redNightUi) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x38FF0000)),
        )
    }

    val nightCfg by com.hinnka.mycamera.camera.UniversalNightModePlanner.config.collectAsState()
    val nightMotion by viewModel.nightSightPipeline.motionState.collectAsState()
    val nightStack by com.hinnka.mycamera.camera.UniversalNightModePlanner.stackProgress.collectAsState()
    // Auto GCam-style Night Sight suggestion pill in dark Photo scenes
    if (!nightCfg.enabled && state.captureMode == CaptureMode.PHOTO &&
        (state.iso >= 1600 || state.shutterSpeed >= 40_000_000L)
    ) {
        val pillContext = androidx.compose.ui.platform.LocalContext.current
        Text(
            text = "☾ Night Sight?",
            color = Color(0xFFC4B5FD),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopStart)
                .zIndex(12f)
                .padding(top = 218.dp, start = 14.dp)
                .background(Color.Black.copy(alpha = 0.70f), RoundedCornerShape(10.dp))
                .clickable {
                    com.hinnka.mycamera.camera.UniversalNightModePlanner.update(pillContext) {
                        it.copy(enabled = true)
                    }
                    viewModel.nightSightPipeline.startGyroMonitoring()
                }
                .padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
    if (nightCfg.enabled && state.captureMode == CaptureMode.PHOTO) {
        var loupePrevZoom by remember { mutableStateOf<Float?>(null) }
        val badgeText = when {
            nightStack.active && nightStack.totalFrames > 0 -> "NIGHT ${nightStack.currentFrame}/${nightStack.totalFrames} • HOLD"
            nightCfg.moonModeEnabled -> "MOON · 1/250s ISO100"
            nightCfg.lightTrailComposite -> "LIGHT TRAIL"
            nightMotion.isTripodStill -> "TRIPOD READY"
            else -> "HANDHELD NIGHT"
        }
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .zIndex(12f)
                .padding(top = 218.dp, start = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (nightStack.active && nightStack.totalFrames > 0) {
                val frac = (nightStack.currentFrame.toFloat() / nightStack.totalFrames.toFloat()).coerceIn(0f, 1f)
                androidx.compose.material3.CircularProgressIndicator(
                    progress = { frac },
                    color = Color(0xFFA78BFA),
                    trackColor = Color.White.copy(alpha = 0.2f),
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = badgeText,
                color = Color(0xFFA78BFA),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
            if (nightStack.active) {
                Text(
                    text = "■ STOP & MERGE",
                    color = Color.Black,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(Color(0xFFFACC15), RoundedCornerShape(8.dp))
                        .clickable {
                            com.hinnka.mycamera.camera.UniversalNightModePlanner.requestCancelStack()
                        }
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            Text(
                text = if (loupePrevZoom != null) "★ 4×" else "★",
                color = if (loupePrevZoom != null) Color.Black else Color(0xFFA78BFA),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(
                        if (loupePrevZoom != null) Color(0xFFA78BFA) else Color.Black.copy(alpha = 0.65f),
                        RoundedCornerShape(8.dp),
                    )
                    .clickable {
                        val prev = loupePrevZoom
                        if (prev != null) {
                            viewModel.setZoomRatio(prev)
                            loupePrevZoom = null
                        } else {
                            loupePrevZoom = state.zoomRatio
                            viewModel.setZoomRatio((state.zoomRatio * 4f).coerceAtMost(8f))
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }

    val portraitOptsState by PortraitOpticsStore.state.collectAsState()
    if (state.captureMode == CaptureMode.PHOTO && portraitOptsState.backgroundStyle == PortraitBackgroundStyle.STUDIO_DARK) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(5f)
                .background(
                    Brush.radialGradient(colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.42f))),
                ),
        )
    }
    if (portraitOptsState.keyLightEnabled && state.captureMode == CaptureMode.PHOTO) {
        Canvas(modifier = Modifier.fillMaxSize().zIndex(5f)) {
            val centerPt = Offset(size.width * portraitOptsState.keyLightX, size.height * portraitOptsState.keyLightY)
            val rad = size.maxDimension * 0.55f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x28FFF3DC), Color.Transparent),
                    center = centerPt,
                    radius = rad,
                ),
                radius = rad,
                center = centerPt,
            )
        }
    }
    val isFrontCameraActive = state.getCurrentCameraInfo()?.lensFacing ==
        android.hardware.camera2.CameraCharacteristics.LENS_FACING_FRONT
    if (portraitOptsState.frontFillRingEnabled && state.captureMode == CaptureMode.PHOTO && isFrontCameraActive) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(18f)
                .border(width = 18.dp, color = Color(0xD9FFF5E4), shape = RoundedCornerShape(28.dp)),
        )
    }
    if (portraitOptsState.headroomGuideEnabled && state.captureMode == CaptureMode.PHOTO) {
        Canvas(modifier = Modifier.fillMaxSize().zIndex(7f)) {
            val ovalW = size.width * 0.46f
            val ovalH = size.height * 0.34f
            val left = (size.width - ovalW) / 2f
            val top = size.height * 0.16f
            drawOval(
                color = Color.White.copy(alpha = 0.50f),
                topLeft = Offset(left, top),
                size = Size(ovalW, ovalH),
                style = Stroke(width = 2f),
            )
            val eyeY = top + ovalH * 0.42f
            drawLine(
                color = Color.White.copy(alpha = 0.30f),
                start = Offset(left, eyeY),
                end = Offset(left + ovalW, eyeY),
                strokeWidth = 1f,
            )
        }
    }

    // Normal & Pro Photo Controls: Auto Macro Hint, AEB pill, RGB Clipping monitor, Per-Lens hook & Sheet
    val proCtrlCtx = LocalContext.current
    LaunchedEffect(Unit) { com.hinnka.mycamera.camera.ProPhotoControlsStore.ensureLoaded(proCtrlCtx) }
    val proCtrl by com.hinnka.mycamera.camera.ProPhotoControlsStore.state.collectAsState()
    val proCtrlSheetOpen by com.hinnka.mycamera.camera.ProPhotoControlsStore.sheetOpen.collectAsState()
    val aebState by viewModel.aebCaptureController.state.collectAsState()

    // #10 Per-Lens Tuning live recall hook when switching UW / Main / Tele
    val focal35 = state.getCurrentCameraInfo()?.focalLength35mmEquivalent ?: 26f
    LaunchedEffect(focal35) {
        val slot = com.hinnka.mycamera.camera.PerLensTuningStore.classifySlot(focal35)
        com.hinnka.mycamera.camera.PerLensTuningStore.load(proCtrlCtx, slot)
    }

    // #4 Auto Macro Distance Hint pill
    val minFocusD = state.minimumFocusDistance
    val isCloseUp = minFocusD > 0f && state.focusDistance >= minFocusD * 0.85f
    if (state.captureMode == CaptureMode.PHOTO && proCtrl.autoMacroHintEnabled && isCloseUp) {
        Text(
            text = "MACRO?",
            color = Color.Black,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .zIndex(21f)
                .padding(bottom = 176.dp, start = 16.dp)
                .background(adaptiveAccent, RoundedCornerShape(10.dp))
                .clickable {
                    val cur = viewModel.macroModeState.value
                    viewModel.updateMacroModeState(cur.copy(enabled = !cur.enabled))
                }
                .padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }

    // #9 Pro Mode AEB quick pill
    if (state.captureMode == CaptureMode.PHOTO && state.isProfessionalMode) {
        Text(
            text = if (aebState.mode == com.hinnka.mycamera.camera.AebMode.OFF) "AEB" else "AEB ${aebState.mode.label}",
            color = if (aebState.mode != com.hinnka.mycamera.camera.AebMode.OFF) Color.Black else Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .zIndex(21f)
                .padding(bottom = 176.dp, end = 16.dp)
                .background(
                    if (aebState.mode != com.hinnka.mycamera.camera.AebMode.OFF) adaptiveAccent else Color.Black.copy(alpha = 0.60f),
                    RoundedCornerShape(10.dp),
                )
                .clickable { viewModel.aebCaptureController.cycleMode() }
                .padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }

    // #7 Live RGB Highlight Clipping indicator (driven by live histogram bins)
    if (state.captureMode == CaptureMode.PHOTO && proCtrl.rgbClipMonitorEnabled) {
        val histBins by viewModel.liveHistogramBins.collectAsState()
        val rgbClipped = remember(histBins) {
            val bins = histBins
            if (bins == null || bins.size < 8) {
                false
            } else {
                val topCount = (bins.size / 16).coerceAtLeast(2)
                var topSum = 0f
                var total = 0f
                for (i in bins.indices) {
                    val v = bins[i].coerceAtLeast(0f)
                    total += v
                    if (i >= bins.size - topCount) topSum += v
                }
                total > 0f && (topSum / total) > 0.045f
            }
        }
        if (rgbClipped) {
            Text(
                text = "RGB CLIP",
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .zIndex(12f)
                    .padding(top = 222.dp, end = if (state.isProfessionalMode || state.captureMode == CaptureMode.VIDEO) 66.dp else 14.dp)
                    .background(Color(0xD9EF4444), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }

    if (proCtrlSheetOpen) {
        com.hinnka.mycamera.ui.camera.ProPhotoControlsSheet(
            viewModel = viewModel,
            activeEngine = rawRenderingEngine,
            accentColor = adaptiveAccent,
            onDismiss = { com.hinnka.mycamera.camera.ProPhotoControlsStore.setSheetOpen(false) },
        )
    }

    val focusFusionState by viewModel.focusFusionState.collectAsState()
    val focusFusionSheetOpen by viewModel.focusFusionSheetOpen.collectAsState()
    val focusFusionArmed by viewModel.focusFusionArmed.collectAsState()
    if (focusFusionSheetOpen) {
        androidx.activity.compose.BackHandler { viewModel.focusFusionSheetOpen.value = false }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(34f)
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable { viewModel.focusFusionSheetOpen.value = false },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(modifier = Modifier.clickable(enabled = false) {}) {
                com.hinnka.mycamera.ui.camera.FocusFusionSheet(
                    initialConfig = focusFusionState.config,
                    minimumFocusDistance = state.minimumFocusDistance,
                    canStart = state.isPreviewActive && !focusFusionState.isBusy,
                    accentColor = adaptiveAccent,
                    onConfigChange = viewModel::updateFocusFusionConfig,
                    onStart = viewModel::armFocusFusion,
                    onDismiss = { viewModel.focusFusionSheetOpen.value = false },
                )
            }
        }
    }

    if (focusFusionArmed && !focusFusionState.isBusy && state.captureMode != CaptureMode.VIDEO) {
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .zIndex(20f)
                .padding(bottom = 196.dp)
                .clip(RoundedCornerShape(50))
                .background(Color(0xE6101218))
                .border(1.dp, adaptiveAccent.copy(alpha = 0.85f), RoundedCornerShape(50))
                .clickable { viewModel.disarmFocusFusion() }
                .padding(horizontal = 14.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "● FUSION ARMED · ${focusFusionState.config.frameCount}f · Tap Shutter",
                color = adaptiveAccent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
            Text("×", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }

    if (focusFusionState.phase == com.hinnka.mycamera.camera.FocusFusionPhase.CAPTURING) {
        com.hinnka.mycamera.ui.camera.FocusFusionLiveCaptureWindow(
            state = focusFusionState,
            accentColor = adaptiveAccent,
            onCancel = viewModel::stopFocusFusion,
            modifier = Modifier.zIndex(44f),
        )
    }

    if (focusFusionState.phase == com.hinnka.mycamera.camera.FocusFusionPhase.REVIEW ||
        focusFusionState.phase == com.hinnka.mycamera.camera.FocusFusionPhase.MERGING
    ) {
        Box(modifier = Modifier.fillMaxSize().zIndex(45f)) {
            com.hinnka.mycamera.ui.camera.FocusFusionReviewDialog(
                state = focusFusionState,
                accentColor = adaptiveAccent,
                onToggleFrame = viewModel::toggleFocusFusionFrame,
                onSetAnchor = viewModel::setFocusFusionAnchor,
                onSelectAll = viewModel::selectAllFocusFusionFrames,
                onSavePlane = viewModel::saveFocusFusionSinglePlane,
                onBlend = viewModel::blendFocusFusion,
                onDiscard = viewModel::discardFocusFusion,
            )
        }
    }

    val creativeModesState by com.hinnka.mycamera.camera.CreativeModesStore.state.collectAsState()
    if (creativeModesState.smartFraming != com.hinnka.mycamera.camera.SmartFramingGuide.OFF) {
        val guideColor = adaptiveAccent.copy(alpha = 0.55f)
        Canvas(modifier = Modifier.fillMaxSize().zIndex(8f)) {
            val w = size.width
            val h = size.height
            when (creativeModesState.smartFraming) {
                com.hinnka.mycamera.camera.SmartFramingGuide.RULE_OF_THIRDS -> {
                    drawLine(guideColor, Offset(w / 3f, 0f), Offset(w / 3f, h), strokeWidth = 1.5f)
                    drawLine(guideColor, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), strokeWidth = 1.5f)
                    drawLine(guideColor, Offset(0f, h / 3f), Offset(w, h / 3f), strokeWidth = 1.5f)
                    drawLine(guideColor, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), strokeWidth = 1.5f)
                }
                com.hinnka.mycamera.camera.SmartFramingGuide.GOLDEN_SPIRAL -> {
                    val phi = 0.382f
                    drawLine(guideColor, Offset(w * phi, 0f), Offset(w * phi, h), strokeWidth = 1.5f)
                    drawLine(guideColor, Offset(w * (1f - phi), 0f), Offset(w * (1f - phi), h), strokeWidth = 1.5f)
                    drawLine(guideColor, Offset(0f, h * phi), Offset(w, h * phi), strokeWidth = 1.5f)
                    drawLine(guideColor, Offset(0f, h * (1f - phi)), Offset(w, h * (1f - phi)), strokeWidth = 1.5f)
                }
                com.hinnka.mycamera.camera.SmartFramingGuide.CENTER_PORTRAIT -> {
                    drawLine(guideColor, Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1.5f)
                    drawLine(guideColor, Offset(0f, h * 0.36f), Offset(w, h * 0.36f), strokeWidth = 1.5f)
                }
                com.hinnka.mycamera.camera.SmartFramingGuide.LEADING_LINES -> {
                    drawLine(guideColor, Offset(0f, 0f), Offset(w, h), strokeWidth = 1.5f)
                    drawLine(guideColor, Offset(w, 0f), Offset(0f, h), strokeWidth = 1.5f)
                }
                com.hinnka.mycamera.camera.SmartFramingGuide.OFF -> Unit
            }
        }
    }

    if (creativeModesState.directorRunning) {
        val step = creativeModesState.directorPlan.getOrNull(creativeModesState.directorStepIndex)
        if (step != null) {
            Text(
                text = "DIRECTOR ${creativeModesState.directorStepIndex + 1}/${creativeModesState.directorPlan.size} • ${step.label}",
                color = Color.Black,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(14f)
                    .padding(
                        top = if (focusFusionState.phase == com.hinnka.mycamera.camera.FocusFusionPhase.CAPTURING) 190.dp else 148.dp
                    )
                    .background(adaptiveAccent, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }

    val activeCreative = creativeModesState.activeMode
    if (activeCreative != null && !creativeModesState.directorRunning) {
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .zIndex(12f)
                .padding(top = 152.dp, start = 14.dp)
                .background(Color.Black.copy(alpha = 0.68f), RoundedCornerShape(14.dp))
                .border(1.dp, adaptiveAccent.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                .clickable {
                    com.hinnka.mycamera.camera.CreativeModesStore.update {
                        it.copy(
                            activeMode = null,
                            smartFraming = com.hinnka.mycamera.camera.SmartFramingGuide.OFF,
                            documentEnhanceActive = false,
                            hyperlapseMultiplier = 1,
                        )
                    }
                    com.hinnka.mycamera.video.VideoRecorder.timelapseMultiplier = 1
                    viewModel.setAutoFocus(true)
                }
                .padding(horizontal = 9.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(activeCreative.badge, color = adaptiveAccent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Text("×", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }

    if (creativeModesState.hubOpen) {
        androidx.activity.compose.BackHandler { com.hinnka.mycamera.camera.CreativeModesStore.setHubOpen(false) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(36f)
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable { com.hinnka.mycamera.camera.CreativeModesStore.setHubOpen(false) },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(modifier = Modifier.clickable(enabled = false) {}) {
                com.hinnka.mycamera.ui.camera.CreativeModesHubSheet(
                    viewModel = viewModel,
                    accentColor = adaptiveAccent,
                    onDismiss = { com.hinnka.mycamera.camera.CreativeModesStore.setHubOpen(false) },
                )
            }
        }
    }

    val macroSheetOpen by com.hinnka.mycamera.camera.MacroModeController.sheetOpen.collectAsState()
    val liveMacroState by viewModel.macroModeState.collectAsState()
        if (macroSheetOpen) {
            androidx.activity.compose.BackHandler {
                com.hinnka.mycamera.camera.MacroModeController.setSheetOpen(false)
            }
            com.hinnka.mycamera.ui.camera.MacroModeSheet(
            state = liveMacroState,
            accentColor = adaptiveAccent,
            onUpdate = { next ->
                viewModel.updateMacroModeState(next)
                com.hinnka.mycamera.camera.ProLabStore.update { cur ->
                    val updatedSet = if (next.enabled && next.aiModelEnabled && next.aiModelMode == "DEPTH_BOKEH") {
                        cur.depthEnabledModes + "MACRO"
                    } else {
                        cur.depthEnabledModes - "MACRO"
                    }
                    cur.copy(depthEnabledModes = updatedSet)
                }
            },
            onOpenFocusFusion = { viewModel.focusFusionSheetOpen.value = true },
            onDismiss = { com.hinnka.mycamera.camera.MacroModeController.setSheetOpen(false) },
            modifier = Modifier.zIndex(37f),
        )
    }

    // Pro Video: Styled 6-mode Stabilization Dropdown + Dynamic Rendering-Engine-Colored Info Strip
    if (state.captureMode == CaptureMode.VIDEO && !stealthPureGlass) {
        val ctx = LocalContext.current
        var stabMenuExpanded by remember { mutableStateOf(false) }
        val activeStab = cinemaMonitorState.stabPreset
        val lensMm = (state.getCurrentCameraInfo()?.focalLength35mmEquivalent?.takeIf { it > 0f } ?: 24f).toInt()
        val activeFps = state.videoConfig.fps.fps.coerceAtLeast(1)
        val shutterSec = if (state.shutterSpeed > 0L) state.shutterSpeed / 1_000_000_000.0 else (1.0 / (activeFps * 2.0))
        val shutterAngleDeg = (shutterSec * activeFps * 360.0).toInt().coerceIn(1, 360)

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(13f)
                .padding(top = 98.dp, start = 12.dp, end = 12.dp)
                .background(Color(0xD90E1016), RoundedCornerShape(14.dp))
                .border(1.dp, adaptiveAccent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Styled Dropdown Menu trigger (never clips GIMBAL / 360°)
            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(adaptiveAccent.copy(alpha = 0.18f))
                        .border(1.dp, adaptiveAccent.copy(alpha = 0.70f), RoundedCornerShape(10.dp))
                        .clickable { stabMenuExpanded = true }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = activeStab.shortLabel,
                        color = adaptiveAccent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text("▾", color = adaptiveAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                androidx.compose.material3.DropdownMenu(
                    expanded = stabMenuExpanded,
                    onDismissRequest = { stabMenuExpanded = false },
                    modifier = Modifier
                        .background(Color(0xF514161D))
                        .border(1.dp, adaptiveAccent.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                ) {
                    com.hinnka.mycamera.video.VideoStabPreset.entries.forEach { preset ->
                        val selected = preset == activeStab
                        androidx.compose.material3.DropdownMenuItem(
                            text = {
                                androidx.compose.foundation.layout.Column {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = if (selected) "✓ ${preset.title}" else preset.title,
                                            color = if (selected) adaptiveAccent else Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    }
                                    Text(
                                        text = preset.subtitle,
                                        color = Color(0xFF9CA3AF),
                                        fontSize = 10.sp,
                                    )
                                }
                            },
                            onClick = {
                                stabMenuExpanded = false
                                viewModel.updateCinemaMonitoring { it.copy(stabPreset = preset) }
                                when (preset) {
                                    com.hinnka.mycamera.video.VideoStabPreset.EIS -> {
                                        VideoRecorder.rollingShutterDeshakeEnabled = false
                                        viewModel.setHorizonLockEnabled(false)
                                    }
                                    com.hinnka.mycamera.video.VideoStabPreset.OIS -> {
                                        VideoRecorder.rollingShutterDeshakeEnabled = false
                                        viewModel.setHorizonLockEnabled(false)
                                    }
                                    com.hinnka.mycamera.video.VideoStabPreset.GIMBAL -> {
                                        VideoRecorder.rollingShutterDeshakeEnabled = true
                                        viewModel.setHorizonLockEnabled(true)
                                    }
                                    com.hinnka.mycamera.video.VideoStabPreset.GYRO -> {
                                        VideoRecorder.rollingShutterDeshakeEnabled = true
                                        viewModel.setHorizonLockEnabled(false)
                                    }
                                    com.hinnka.mycamera.video.VideoStabPreset.HORIZON -> {
                                        VideoRecorder.rollingShutterDeshakeEnabled = false
                                        viewModel.setHorizonLockEnabled(true)
                                    }
                                    com.hinnka.mycamera.video.VideoStabPreset.LOCK_360 -> {
                                        VideoRecorder.rollingShutterDeshakeEnabled = true
                                        viewModel.setHorizonLockEnabled(true)
                                    }
                                }
                                android.widget.Toast.makeText(
                                    ctx,
                                    "Stabilization: ${preset.title}",
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            },
                        )
                    }
                }
            }

            // Dynamic rendering-engine-colored Cinema Info Strip (LENS · FPS · SHUTTER A)
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("LENS", color = adaptiveAccent.copy(alpha = 0.72f), fontSize = 7.sp, fontWeight = FontWeight.Bold)
                    Text("${lensMm}mm", color = adaptiveAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("FPS", color = adaptiveAccent.copy(alpha = 0.72f), fontSize = 7.sp, fontWeight = FontWeight.Bold)
                    Text("$activeFps", color = adaptiveAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("SHUTTER A", color = adaptiveAccent.copy(alpha = 0.72f), fontSize = 7.sp, fontWeight = FontWeight.Bold)
                    Text("${shutterAngleDeg}°", color = adaptiveAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
