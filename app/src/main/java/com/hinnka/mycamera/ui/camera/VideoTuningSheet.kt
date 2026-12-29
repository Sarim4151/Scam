package com.hinnka.mycamera.ui.camera

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.hinnka.mycamera.video.MicIsolationMode
import com.hinnka.mycamera.video.VideoEngineLookMapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.raw.RawRenderingEngine
import com.hinnka.mycamera.video.VideoBitratePreset
import com.hinnka.mycamera.video.VideoCodec
import com.hinnka.mycamera.video.VideoLogLutMode
import com.hinnka.mycamera.video.VideoLogProfile
import com.hinnka.mycamera.video.VideoStabilizationMode
import com.hinnka.mycamera.video.VideoTuningController
import com.hinnka.mycamera.viewmodel.CameraViewModel
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Lag-free opaque-dark Video Image Tuning sheet giving full control over
 * bitrate, codec, resolution, FPS, stabilization, Log profile, rendering-engine
 * color look, sharpening, luma/chroma noise reduction, contrast, saturation,
 * highlights, shadows, warmth/tint, and Camera2 hardware EDGE_MODE / NR_MODE.
 */
@Composable
fun VideoTuningSheet(
    viewModel: CameraViewModel,
    accentColor: Color,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { VideoTuningController.ensureLoaded(context) }
    val cfg by VideoTuningController.config.collectAsState()
    val audioState by viewModel.audioConsoleController.state.collectAsState()
    val uiState by viewModel.state.collectAsState()
    val vCfg = uiState.videoConfig
    val vCaps = uiState.videoCapabilities

    // Push live Video Tuning sliders & selected 33-engine look into the Video GL shader only while in Video mode.
    LaunchedEffect(cfg, uiState.captureMode) {
        if (uiState.captureMode == com.hinnka.mycamera.video.CaptureMode.VIDEO) {
            viewModel.applyLiveVideoTuningRecipe(VideoEngineLookMapper.toLiveColorRecipe(cfg))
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
                .fillMaxHeight(0.76f)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(Color(0xFF101014))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Video Image Tuning", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text("Sharpening · Noise · Tone · Color · ISP", color = accentColor, fontSize = 11.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { VideoTuningController.reset(context) }) {
                        Text("Reset", color = Color(0xFF9CA3AF), fontSize = 12.sp)
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = Color.White, fontSize = 13.sp)
                    }
                }
            }

            // 1-tap Presets
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                VideoTuningController.VideoTuningPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = cfg == preset.config,
                        onClick = { VideoTuningController.update(context) { preset.config } },
                        label = { Text(preset.label, fontSize = 11.sp) },
                    )
                }
            }

            // Bitrate, Codec, Resolution, FPS, Stabilization & Log Profile
            var customMbps by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf(com.hinnka.mycamera.video.VideoRecorder.customBitrateMbpsOverride)
            }
            val displayMbps = if (customMbps > 0) customMbps else vCfg.bitrate.bitrateMbps
            Text("Bitrate ($displayMbps Mbps${if (customMbps > 0) " · Custom" else ""})", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val bitrates = vCaps.availableBitrates.ifEmpty { VideoBitratePreset.entries }
                bitrates.forEach { br ->
                    FilterChip(
                        selected = customMbps == 0 && vCfg.bitrate == br,
                        onClick = {
                            customMbps = 0
                            com.hinnka.mycamera.video.VideoRecorder.customBitrateMbpsOverride = 0
                            viewModel.setVideoBitrate(br)
                        },
                        label = { Text("${br.bitrateMbps} Mbps", fontSize = 11.sp) },
                    )
                }
            }
            TuningSlider(
                "Custom Bitrate",
                displayMbps.toFloat().coerceIn(8f, 250f),
                8f..250f,
                "$displayMbps Mbps",
                accentColor,
            ) { v ->
                val mbps = v.roundToInt().coerceIn(8, 250)
                customMbps = mbps
                com.hinnka.mycamera.video.VideoRecorder.customBitrateMbpsOverride = mbps
            }

            // One-Tap HLG HDR + Rolling-Shutter Deshake
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val isHlg = vCfg.logProfile == com.hinnka.mycamera.video.VideoLogProfile.HLG_BT2020
                FilterChip(
                    selected = isHlg,
                    onClick = {
                        viewModel.setVideoLogProfile(
                            if (isHlg) com.hinnka.mycamera.video.VideoLogProfile.OFF
                            else com.hinnka.mycamera.video.VideoLogProfile.HLG_BT2020
                        )
                    },
                    label = { Text("HLG HDR 10-bit", fontSize = 11.sp) },
                )
                var rsDeshake by androidx.compose.runtime.remember {
                    androidx.compose.runtime.mutableStateOf(com.hinnka.mycamera.video.VideoRecorder.rollingShutterDeshakeEnabled)
                }
                FilterChip(
                    selected = rsDeshake,
                    onClick = {
                        rsDeshake = !rsDeshake
                        com.hinnka.mycamera.video.VideoRecorder.rollingShutterDeshakeEnabled = rsDeshake
                    },
                    label = { Text("RS Deshake", fontSize = 11.sp) },
                )
                val apvSupported = com.hinnka.mycamera.camera.DeviceCapabilityProfile.current()?.displayAndEncoder?.supportsApv422 == true
                FilterChip(
                    selected = vCfg.codec == VideoCodec.APV,
                    enabled = apvSupported,
                    onClick = { if (apvSupported) viewModel.userPreferencesRepository.updateAsync { videoCodec = VideoCodec.APV } },
                    label = { Text(if (apvSupported) "APV 4:2:2" else "APV (No HW)", fontSize = 11.sp) },
                )
            }

            // Timelapse / Hyperlapse Speed
            var tlSpeed by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf(com.hinnka.mycamera.video.VideoRecorder.timelapseMultiplier)
            }
            Text("Timelapse Speed (${tlSpeed}×)", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(1, 2, 5, 10, 30).forEach { mult ->
                    FilterChip(
                        selected = tlSpeed == mult,
                        onClick = {
                            tlSpeed = mult
                            com.hinnka.mycamera.video.VideoRecorder.timelapseMultiplier = mult
                        },
                        label = { Text(if (mult == 1) "1× Normal" else "${mult}×", fontSize = 11.sp) },
                    )
                }
            }

            // Subtle Background Blur Styles (ON/OFF + 5 styles)
            var blurStyle by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf(com.hinnka.mycamera.video.VideoRecorder.backgroundBlurStyle)
            }
            Text("Background Blur (${blurStyle.label})", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                com.hinnka.mycamera.video.VideoBackgroundBlurStyle.entries.forEach { st ->
                    FilterChip(
                        selected = blurStyle == st,
                        onClick = {
                            blurStyle = st
                            com.hinnka.mycamera.video.VideoRecorder.backgroundBlurStyle = st
                        },
                        label = { Text(st.label, fontSize = 11.sp) },
                    )
                }
            }

            if (vCaps.availableResolutions.isNotEmpty()) {
                Text("Resolution & FPS (${vCfg.resolution.displayName} · ${vCfg.fps.fps} fps)", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    vCaps.availableResolutions.forEach { res ->
                        FilterChip(
                            selected = vCfg.resolution == res,
                            onClick = { viewModel.setVideoResolution(res) },
                            label = { Text(res.displayName, fontSize = 11.sp) },
                        )
                    }
                }
            }
            if (vCaps.availableFps.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    vCaps.availableFps.forEach { fps ->
                        FilterChip(
                            selected = vCfg.fps == fps,
                            onClick = { viewModel.setVideoFps(fps) },
                            label = { Text("${fps.fps} fps", fontSize = 11.sp) },
                        )
                    }
                }
            }

            if (vCaps.availableStabilizationModes.isNotEmpty()) {
                Text("Stabilization & Log", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    vCaps.availableStabilizationModes.forEach { stab ->
                        FilterChip(
                            selected = vCfg.stabilizationMode == stab,
                            onClick = { viewModel.setVideoStabilizationMode(stab) },
                            label = { Text(stab.displayName, fontSize = 11.sp) },
                        )
                    }
                }
            }
            if (vCaps.availableLogProfiles.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    vCaps.availableLogProfiles.forEach { lp ->
                        FilterChip(
                            selected = vCfg.logProfile == lp,
                            onClick = { viewModel.setVideoLogProfile(lp) },
                            label = { Text(lp.displayName, fontSize = 11.sp) },
                        )
                    }
                }
            }

            // Rendering Engine Color Look in Video Mode
            Text("Video Engine Color Look (33 Engines)", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = cfg.selectedEngineLookName == null,
                    onClick = { VideoTuningController.update(context) { it.copy(selectedEngineLookName = null) } },
                    label = { Text("Default", fontSize = 11.sp) },
                )
                RawRenderingEngine.entries.forEach { engine ->
                    FilterChip(
                        selected = cfg.selectedEngineLookName == engine.name,
                        onClick = {
                            VideoTuningController.update(context) { it.copy(selectedEngineLookName = engine.name) }
                        },
                        label = { Text(engine.name, fontSize = 11.sp) },
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // Camera2 Hardware Edge & NR Modes
            Text("Hardware Sharpening (EDGE_MODE)", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                VideoTuningController.HardwareMode.entries.forEach { mode ->
                    FilterChip(
                        selected = cfg.edgeMode == mode,
                        onClick = { VideoTuningController.update(context) { it.copy(edgeMode = mode) } },
                        label = { Text(mode.label, fontSize = 11.sp) },
                    )
                }
            }

            Text("Hardware Noise Reduction (NR_MODE)", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                VideoTuningController.HardwareMode.entries.forEach { mode ->
                    FilterChip(
                        selected = cfg.nrMode == mode,
                        onClick = { VideoTuningController.update(context) { it.copy(nrMode = mode) } },
                        label = { Text(mode.label, fontSize = 11.sp) },
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            TuningSlider("Sharpening", cfg.sharpening, 0f..1f, "${(cfg.sharpening * 100).roundToInt()}%", accentColor) { v ->
                VideoTuningController.update(context) { it.copy(sharpening = v) }
            }
            TuningSlider("Luma Noise Reduction", cfg.lumaNoiseReduction, 0f..1f, "${(cfg.lumaNoiseReduction * 100).roundToInt()}%", accentColor) { v ->
                VideoTuningController.update(context) { it.copy(lumaNoiseReduction = v) }
            }
            TuningSlider("Chroma Denoise", cfg.chromaDenoise, 0f..1f, "${(cfg.chromaDenoise * 100).roundToInt()}%", accentColor) { v ->
                VideoTuningController.update(context) { it.copy(chromaDenoise = v) }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            TuningSlider("Contrast", cfg.contrast, -50f..50f, String.format(Locale.US, "%+.0f", cfg.contrast), accentColor) { v ->
                VideoTuningController.update(context) { it.copy(contrast = v) }
            }
            TuningSlider("Saturation", cfg.saturation, -50f..50f, String.format(Locale.US, "%+.0f", cfg.saturation), accentColor) { v ->
                VideoTuningController.update(context) { it.copy(saturation = v) }
            }
            TuningSlider("Highlights", cfg.highlights, -50f..50f, String.format(Locale.US, "%+.0f", cfg.highlights), accentColor) { v ->
                VideoTuningController.update(context) { it.copy(highlights = v) }
            }
            TuningSlider("Shadows", cfg.shadows, -50f..50f, String.format(Locale.US, "%+.0f", cfg.shadows), accentColor) { v ->
                VideoTuningController.update(context) { it.copy(shadows = v) }
            }
            TuningSlider("Warmth", cfg.warmth, -50f..50f, String.format(Locale.US, "%+.0f", cfg.warmth), accentColor) { v ->
                VideoTuningController.update(context) { it.copy(warmth = v) }
            }
            TuningSlider("Tint (G / M)", cfg.tint, -50f..50f, String.format(Locale.US, "%+.0f", cfg.tint), accentColor) { v ->
                VideoTuningController.update(context) { it.copy(tint = v) }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // Audio Gain / Safety Limiter / Wind-Cut Quick Strip
            Text("Audio Quick Strip", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            TuningSlider(
                "Mic Gain",
                audioState.gainDb,
                -18f..18f,
                String.format(Locale.US, "%+.1f dB", audioState.gainDb),
                accentColor,
            ) { v -> viewModel.audioConsoleController.setGainDb(v) }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MicIsolationMode.entries.forEach { mode ->
                    FilterChip(
                        selected = audioState.isolationMode == mode,
                        onClick = { viewModel.audioConsoleController.setIsolationMode(mode) },
                        label = { Text(mode.label, fontSize = 11.sp) },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (audioState.clippingDetected) "Safety Limiter (CLIPPING!)" else "Safety Limiter (Anti-Clip)",
                    color = if (audioState.clippingDetected) Color(0xFFEF4444) else Color.White,
                    fontSize = 12.sp,
                )
                Switch(
                    checked = audioState.safetyLimiterEnabled,
                    onCheckedChange = { viewModel.audioConsoleController.setSafetyLimiter(it) },
                )
            }
            var safetyPad by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf(com.hinnka.mycamera.video.VideoRecorder.audioSafetyPadEnabled)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Safety Pad (R-ch −12 dB backup)", color = Color.White, fontSize = 12.sp)
                Switch(
                    checked = safetyPad,
                    onCheckedChange = {
                        safetyPad = it
                        com.hinnka.mycamera.video.VideoRecorder.audioSafetyPadEnabled = it
                    },
                )
            }
            val proLabDepth by com.hinnka.mycamera.camera.ProLabStore.state.collectAsState()
            val videoDepthOn = "VIDEO" in proLabDepth.depthEnabledModes
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Depth Model (VIDEO mode only)", color = Color.White, fontSize = 12.sp)
                Switch(
                    checked = videoDepthOn,
                    onCheckedChange = { viewModel.toggleDepthForMode("VIDEO") },
                )
            }
        }
    }
}

@Composable
private fun TuningSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    readout: String,
    accentColor: Color,
    onCommit: (Float) -> Unit,
) {
    var drag by remember(value) { mutableFloatStateOf(value.coerceIn(range.start, range.endInclusive)) }
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color.White, fontSize = 12.sp)
            Text(readout, color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = drag,
            onValueChange = { drag = it },
            onValueChangeFinished = { onCommit(drag) },
            valueRange = range,
        )
    }
}
