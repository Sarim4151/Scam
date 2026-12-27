package com.hinnka.mycamera.ui.camera

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.hinnka.mycamera.camera.ScamFeaturesHub
import com.hinnka.mycamera.video.CaptureMode
import com.hinnka.mycamera.video.VideoFpsPreset
import com.hinnka.mycamera.video.VideoResolutionPreset
import com.hinnka.mycamera.viewmodel.CameraViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

data class LogPreviewLutPreset(
    val id: String,
    val label: String,
    val description: String,
)

private val SAMSUNG_LOG_PRESETS = listOf(
    LogPreviewLutPreset("none", "Off", "Flat ungraded Log preview"),
    LogPreviewLutPreset("samsung_log_standard", "Standard", "Neutral Rec.709 conversion"),
    LogPreviewLutPreset("samsung_log_blockbuster", "Blockbuster", "Teal & orange cinema split"),
    LogPreviewLutPreset("samsung_log_coming_of_age", "Coming-of-age", "Calm pastel nostalgic tones"),
    LogPreviewLutPreset("samsung_log_romance", "Romance", "Warm soft emotional glow"),
    LogPreviewLutPreset("samsung_log_thriller", "Thriller", "Desaturated gritty suspense"),
)

/**
 * Compact edge-overlay badges rendered during Video mode:
 * - Left-edge stereo audio L/R vertical peak bars
 * - Right-edge storage-aware recording time remaining badge (e.g. "54m")
 */
@Composable
fun ProVideoLiveEdgeBadges(
    viewModel: CameraViewModel,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.state.collectAsState()
    if (uiState.captureMode != CaptureMode.VIDEO) return

    val hubStates by ScamFeaturesHub.states.collectAsState()
    val showAudio = hubStates[ScamFeaturesHub.ID_STEREO_AUDIO_HUD] ?: true
    val showRemaining = hubStates[ScamFeaturesHub.ID_VIDEO_REMAINING_TIME] ?: true
    if (!showAudio && !showRemaining) return

    val context = LocalContext.current
    val bitrateMbps = uiState.videoConfig.bitrate.bitrateMbps.coerceAtLeast(10)
    val isRecording = uiState.videoRecordingState.isRecording
    val recordingPath = uiState.videoConfig.recordingPath

    var leftNorm by remember { mutableFloatStateOf(0.06f) }
    var rightNorm by remember { mutableFloatStateOf(0.06f) }
    var remainingMinutes by remember { mutableLongStateOf(-1L) }

    if (showRemaining) {
        LaunchedEffect(bitrateMbps, recordingPath) {
            while (isActive) {
                val mins = withContext(Dispatchers.IO) {
                    runCatching {
                        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DCIM) ?: context.filesDir
                        val stat = StatFs(dir.path)
                        val freeBytes = stat.availableBytes.coerceAtLeast(0L)
                        val bytesPerSec = (bitrateMbps * 1_000_000L) / 8L
                        if (bytesPerSec > 0L) (freeBytes / bytesPerSec) / 60L else -1L
                    }.getOrDefault(-1L)
                }
                remainingMinutes = mins
                delay(10_000L)
            }
        }
    }

    val audioConsoleState by viewModel.audioConsoleController.state.collectAsState()
    if (showAudio && !isRecording && !audioConsoleState.isMonitoring) {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        LaunchedEffect(hasMic, isRecording, audioConsoleState.isMonitoring) {
            if (!hasMic || isRecording) return@LaunchedEffect
            withContext(Dispatchers.IO) {
                val sampleRate = 48000
                val rawMin = AudioRecord.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_IN_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT,
                )
                if (rawMin <= 0) return@withContext
                val bufSize = rawMin.coerceAtLeast(2048)
                val recorder = runCatching {
                    AudioRecord(
                        MediaRecorder.AudioSource.CAMCORDER,
                        sampleRate,
                        AudioFormat.CHANNEL_IN_STEREO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        bufSize,
                    )
                }.getOrNull() ?: return@withContext
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    recorder.release()
                    return@withContext
                }
                val buf = ShortArray(bufSize / 2)
                var lastEmitMs = 0L
                try {
                    recorder.startRecording()
                    while (isActive) {
                        val read = recorder.read(buf, 0, buf.size)
                        if (read <= 1) continue
                        var sumL = 0.0
                        var sumR = 0.0
                        var i = 0
                        while (i + 1 < read) {
                            val l = buf[i] / 32768f
                            val r = buf[i + 1] / 32768f
                            sumL += l * l
                            sumR += r * r
                            i += 2
                        }
                        val nowMs = System.currentTimeMillis()
                        if (nowMs - lastEmitMs < 60L) continue
                        lastEmitMs = nowMs
                        val n = max(1, read / 2)
                        val dbL = (20f * log10(sqrt(sumL / n).toFloat().coerceAtLeast(1e-5f))).coerceIn(-60f, 0f)
                        val dbR = (20f * log10(sqrt(sumR / n).toFloat().coerceAtLeast(1e-5f))).coerceIn(-60f, 0f)
                        val nextL = ((dbL + 60f) / 60f).coerceIn(0.04f, 1f)
                        val nextR = ((dbR + 60f) / 60f).coerceIn(0.04f, 1f)
                        withContext(Dispatchers.Main.immediate) {
                            leftNorm = nextL
                            rightNorm = nextR
                        }
                    }
                } finally {
                    runCatching { recorder.stop() }
                    recorder.release()
                }
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (showAudio) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 112.dp, start = 12.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xBB101014))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 7.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.Bottom,
                    modifier = Modifier.height(32.dp),
                ) {
                    StereoMeterColumn({ leftNorm }, accentColor)
                    StereoMeterColumn({ rightNorm }, accentColor)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("L", color = Color.White.copy(alpha = 0.8f), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    Text("R", color = Color.White.copy(alpha = 0.8f), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (showRemaining && remainingMinutes >= 0L) {
            val label = if (remainingMinutes >= 60L) {
                val h = remainingMinutes / 60L
                val m = remainingMinutes % 60L
                "${h}h ${m}m"
            } else {
                "${remainingMinutes}m"
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 112.dp, end = 12.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xBB101014))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = label,
                    color = if (remainingMinutes < 5L) Color(0xFFFF5252) else Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun StereoMeterColumn(levelProvider: () -> Float, accentColor: Color) {
    Canvas(
        modifier = Modifier
            .width(5.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(3.dp))
            .background(Color.White.copy(alpha = 0.16f)),
    ) {
        val level = levelProvider().coerceIn(0.05f, 1f)
        val barColor = when {
            level > 0.90f -> Color(0xFFFF5252)
            level > 0.72f -> Color(0xFFFACC15)
            else -> accentColor
        }
        val barH = size.height * level
        drawRect(
            color = barColor,
            topLeft = Offset(0f, size.height - barH),
            size = Size(size.width, barH),
        )
    }
}

/**
 * Samsung-style Pro Video HUD sheet with:
 * 1) Log LUT Preview bar (`Off`, `Standard`, `Blockbuster`, `Coming-of-age`, `Romance`, `Thriller`)
 *    plus an `i` info dialog showing a split before/after Log vs graded preview.
 * 2) Video Size & FPS matrix (`MAX`/`2160p`/`1080p`/`720p` × `24–120 fps` including 25/48/50/100 fps).
 * 3) Mutual-exclusion banner (`"Not available while Log is on."`).
 */
@Composable
fun ProVideoLogHudSheet(
    viewModel: CameraViewModel,
    accentColor: Color,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.state.collectAsState()
    val currentLutLook by viewModel.currentLutLook.collectAsState()
    val videoConfig = uiState.videoConfig
    val videoCaps = uiState.videoCapabilities
    val isLogOn = videoConfig.logProfile.isEnabled

    var showLutInfo by remember { mutableStateOf(false) }
    var guardMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(guardMessage) {
        if (guardMessage != null) {
            delay(2200L)
            guardMessage = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(Color(0xFF121216))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Pro Video · LUT & Size",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${videoConfig.resolution.displayName} · ${videoConfig.fps.fps} fps" +
                            if (isLogOn) " · LOG (${videoConfig.logProfile.displayName})" else "",
                        color = accentColor,
                        fontSize = 12.sp,
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("Close", color = Color.White, fontSize = 13.sp)
                }
            }

            if (guardMessage != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF27272A))
                        .border(1.dp, Color(0xFFFACC15).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = guardMessage ?: "",
                        color = Color(0xFFFACC15),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            // LUT Preview Strip
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("LUT preview", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable { showLutInfo = true },
                    ) {
                        Text("i", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SAMSUNG_LOG_PRESETS.forEach { preset ->
                        val selected = (preset.id == "none" && (currentLutLook.id == null || currentLutLook.id == "none")) ||
                            currentLutLook.id == preset.id
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (selected) Color(0xFFFACC15).copy(alpha = 0.22f) else Color(0xFF1F1F26))
                                .border(
                                    1.dp,
                                    if (selected) Color(0xFFFACC15) else Color.White.copy(alpha = 0.14f),
                                    RoundedCornerShape(18.dp),
                                )
                                .clickable {
                                    viewModel.setProVideoPreviewLut(if (preset.id == "none") null else preset.id)
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = preset.label,
                                color = if (selected) Color(0xFFFACC15) else Color.White,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
                val activePreset = SAMSUNG_LOG_PRESETS.firstOrNull { it.id == currentLutLook.id }
                if (activePreset != null) {
                    Text(
                        text = activePreset.description,
                        color = Color(0xFFA1A1AA),
                        fontSize = 11.sp,
                    )
                }
            }

            // Video Size & FPS Matrix
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Video size", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)

                val sizes = remember(videoCaps.availableResolutions) {
                    videoCaps.availableResolutions.ifEmpty {
                        listOf(
                            VideoResolutionPreset.MAX,
                            VideoResolutionPreset.UHD_2160P,
                            VideoResolutionPreset.FHD_1080P,
                            VideoResolutionPreset.HD_720P,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Size", color = Color(0xFFA1A1AA), fontSize = 12.sp, modifier = Modifier.width(34.dp))
                    sizes.forEach { preset ->
                        val active = videoConfig.resolution == preset
                        val label = when (preset) {
                            VideoResolutionPreset.MAX -> "MAX"
                            VideoResolutionPreset.UHD_2160P -> "UHD"
                            VideoResolutionPreset.FHD_1080P -> "FHD"
                            VideoResolutionPreset.HD_720P -> "HD"
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (active) Color(0xFFFACC15).copy(alpha = 0.22f) else Color(0xFF1F1F26))
                                .border(
                                    1.dp,
                                    if (active) Color(0xFFFACC15) else Color.White.copy(alpha = 0.14f),
                                    RoundedCornerShape(16.dp),
                                )
                                .clickable {
                                    if (isLogOn && preset == VideoResolutionPreset.HD_720P) {
                                        guardMessage = "Not available while Log is on."
                                    } else {
                                        viewModel.setVideoResolution(preset)
                                    }
                                }
                                .padding(vertical = 8.dp),
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color(0xFFFACC15) else Color.White,
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }

                val fpsList = remember(videoCaps.availableFps) {
                    videoCaps.availableFps.ifEmpty {
                        listOf(VideoFpsPreset.FPS_30)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "FPS",
                        color = Color(0xFFA1A1AA),
                        fontSize = 12.sp,
                        modifier = Modifier.width(34.dp).padding(top = 8.dp),
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        fpsList.forEach { preset ->
                            val active = videoConfig.fps == preset
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (active) Color(0xFFFACC15).copy(alpha = 0.22f) else Color(0xFF1F1F26))
                                    .border(
                                        1.dp,
                                        if (active) Color(0xFFFACC15) else Color.White.copy(alpha = 0.14f),
                                        RoundedCornerShape(14.dp),
                                    )
                                    .clickable { viewModel.setVideoFps(preset) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                            ) {
                                Text(
                                    text = preset.getDisplayName(),
                                    color = if (active) Color(0xFFFACC15) else Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }

                Text(
                    text = videoSizeSubtitle(videoConfig.resolution, videoConfig.fps),
                    color = Color(0xFFA1A1AA),
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }

        if (showLutInfo) {
            LogLutInfoDialog(onDismiss = { showLutInfo = false })
        }
    }
}

private fun videoSizeSubtitle(res: VideoResolutionPreset, fps: VideoFpsPreset): String {
    val base = when (res) {
        VideoResolutionPreset.MAX -> "Highest full-sensor resolution"
        VideoResolutionPreset.UHD_2160P -> "Ultra HD resolution"
        VideoResolutionPreset.FHD_1080P -> "Full HD resolution"
        VideoResolutionPreset.HD_720P -> "HD resolution"
    }
    return when {
        fps.fps >= 100 -> "$base with high frame rate"
        fps.fps >= 50 -> "$base with smooth frame rate"
        fps.fps == 24 || fps.fps == 25 || fps.fps == 48 -> "$base · cinema cadence"
        else -> base
    }
}

@Composable
private fun LogLutInfoDialog(onDismiss: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF1A1A20))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("LUT preview", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "✕",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 16.sp,
                    modifier = Modifier.clickable(onClick = onDismiss).padding(4.dp),
                )
            }
            Text(
                text = "Select a LUT preview to see what your Log video will look like after you apply colour correction.",
                color = Color(0xFFD4D4D8),
                fontSize = 13.sp,
                lineHeight = 18.sp,
            )
            // Split before (flat Log) vs after (color-graded) preview graphic
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .clip(RoundedCornerShape(14.dp)),
            ) {
                val w = size.width
                val h = size.height
                val mid = w * 0.5f

                // Left half: flat washed-out Log sunset
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFCFCAC2), Color(0xFFDED7CB), Color(0xFFB3B0AC)),
                    ),
                    topLeft = Offset.Zero,
                    size = Size(mid, h),
                )
                drawCircle(
                    color = Color(0xFFEBE7DF),
                    radius = h * 0.14f,
                    center = Offset(mid * 0.42f, h * 0.44f),
                )
                // Flat horizon & sea
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFA7ACB0), Color(0xFF9A9FA2)),
                    ),
                    topLeft = Offset(0f, h * 0.58f),
                    size = Size(mid, h * 0.42f),
                )

                // Right half: rich color-graded Rec.709 / Blockbuster sunset
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFFFB347), Color(0xFFFF7E5F), Color(0xFF5D768E)),
                    ),
                    topLeft = Offset(mid, 0f),
                    size = Size(w - mid, h),
                )
                val cliffs = Path().apply {
                    moveTo(mid, h)
                    lineTo(mid, h * 0.56f)
                    lineTo(mid + (w - mid) * 0.28f, h * 0.38f)
                    lineTo(mid + (w - mid) * 0.55f, h * 0.54f)
                    lineTo(mid + (w - mid) * 0.78f, h * 0.44f)
                    lineTo(w, h * 0.58f)
                    lineTo(w, h)
                    close()
                }
                drawPath(cliffs, color = Color(0xFF283747))
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF1F618D), Color(0xFF154360)),
                    ),
                    topLeft = Offset(mid, h * 0.66f),
                    size = Size(w - mid, h * 0.34f),
                )

                // Center divider line
                drawLine(
                    color = Color.White,
                    start = Offset(mid, 0f),
                    end = Offset(mid, h),
                    strokeWidth = 2.5f,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Flat Log", color = Color(0xFFA1A1AA), fontSize = 11.sp)
                Text("Graded LUT Preview", color = Color(0xFFFACC15), fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}
