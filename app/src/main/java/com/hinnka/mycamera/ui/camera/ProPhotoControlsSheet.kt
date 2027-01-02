package com.hinnka.mycamera.ui.camera

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.camera.CameraLensSlot
import com.hinnka.mycamera.camera.CustomModeSlotData
import com.hinnka.mycamera.camera.PerLensTuning
import com.hinnka.mycamera.camera.PerLensTuningStore
import com.hinnka.mycamera.camera.ProPhotoControlsStore
import com.hinnka.mycamera.raw.RawRenderingEngine
import com.hinnka.mycamera.viewmodel.CameraViewModel
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProPhotoControlsSheet(
    viewModel: CameraViewModel,
    activeEngine: RawRenderingEngine,
    accentColor: Color,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { ProPhotoControlsStore.ensureLoaded(context) }
    val cfg by ProPhotoControlsStore.state.collectAsState()
    val camState by viewModel.state.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedLens by remember {
        mutableStateOf(
            PerLensTuningStore.classifySlot(camState.getCurrentCameraInfo()?.focalLength35mmEquivalent ?: 26f)
        )
    }
    var lensTuning by remember(selectedLens) {
        mutableStateOf(PerLensTuningStore.load(context, selectedLens))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF141417),
        contentColor = Color.White,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Normal & Pro Controls", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text("Custom slots C1-C3, Auto-ISO floor, Auto-Level, Per-Lens memory & ZSL", fontSize = 11.sp, color = Color(0xFFA1A1AA))

            // #6 Custom Mode Slots (C1 / C2 / C3)
            Text("Custom Mode Slots (Save / Recall)", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("C1", "C2", "C3").forEach { slot ->
                    val data = cfg.customSlots[slot]
                    val isSaved = data?.saved == true
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        FilterChip(
                            selected = cfg.activeSlot == slot,
                            onClick = {
                                if (isSaved && data != null) {
                                    RawRenderingEngine.entries.firstOrNull { it.name == data.engineName }?.let {
                                        viewModel.setRawColorEngine(it)
                                    }
                                    if (data.iso > 0) viewModel.setIso(data.iso)
                                    if (data.shutterNs > 0L) viewModel.setShutterSpeed(data.shutterNs)
                                    if (data.wbKelvin in 2000..10000) viewModel.setAwbTemperature(data.wbKelvin)
                                    if (data.zoomRatio >= 0.5f) viewModel.setZoomRatio(data.zoomRatio)
                                    viewModel.setExposureCompensation(data.evComp)
                                    if (data.videoLogName.isNotBlank()) {
                                        com.hinnka.mycamera.video.VideoLogProfile.entries
                                            .firstOrNull { it.name == data.videoLogName }
                                            ?.let { viewModel.setVideoLogProfile(it) }
                                    }
                                    if (data.depthOn != viewModel.isDepthEnabledForCurrentMode()) {
                                        viewModel.toggleDepthForMode()
                                    }
                                    val nightOn = com.hinnka.mycamera.camera.UniversalNightModePlanner.config.value.enabled
                                    val engineApplied = !nightOn && (
                                        camState.captureMode == com.hinnka.mycamera.video.CaptureMode.VIDEO ||
                                            camState.isProfessionalMode ||
                                            cfg.allowCustomEngineInPhoto
                                        )
                                    val note = if (!engineApplied && data.engineName.isNotBlank() && data.engineName != RawRenderingEngine.Standard.name) {
                                        " — switch to Pro/Video/Macro to apply ${data.engineName}"
                                    } else ""
                                    ProPhotoControlsStore.update(context) { it.copy(activeSlot = slot) }
                                    Toast.makeText(context, "Recalled $slot (${data.engineName.ifBlank { "Current" }})$note", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Tap Save below to store $slot", Toast.LENGTH_SHORT).show()
                                }
                            },
                            label = { Text(if (isSaved) "$slot •" else slot, fontSize = 12.sp) },
                        )
                        TextButton(
                            onClick = {
                                ProPhotoControlsStore.saveSlot(
                                    context,
                                    CustomModeSlotData(
                                        slot = slot,
                                        engineName = activeEngine.name,
                                        iso = camState.iso,
                                        shutterNs = camState.shutterSpeed,
                                        wbKelvin = camState.actualAwbTemperature ?: camState.awbTemperature,
                                        zoomRatio = camState.zoomRatio,
                                        evComp = camState.exposureCompensation,
                                        videoLogName = camState.videoConfig.logProfile.name,
                                        depthOn = viewModel.isDepthEnabledForCurrentMode(),
                                    ),
                                )
                                Toast.makeText(context, "Saved current setup to $slot", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = accentColor),
                        ) {
                            Text("Save", fontSize = 10.sp)
                        }
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // #8 Auto-ISO Min Shutter Speed Rule
            Text("Auto-ISO Min Shutter Floor", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(0, 60, 125, 250, 500).forEach { denom ->
                    FilterChip(
                        selected = cfg.autoIsoMinShutterDenom == denom,
                        onClick = { ProPhotoControlsStore.update(context) { it.copy(autoIsoMinShutterDenom = denom) } },
                        label = { Text(if (denom == 0) "Auto" else "1/${denom}s", fontSize = 11.sp) },
                    )
                }
            }

            // #1, #2, #3, #4, #7, #11 Toggles
            ProToggle("Zero-Shutter-Lag (ZSL) Ring", "Grab sharpest instant frame on tap", cfg.zslBestFrameEnabled) { v ->
                ProPhotoControlsStore.update(context) { it.copy(zslBestFrameEnabled = v) }
            }
            ProToggle("Auto-Level Horizon Straighten", "Gently levels crooked handheld photos", cfg.autoLevelEnabled) { v ->
                ProPhotoControlsStore.update(context) { it.copy(autoLevelEnabled = v) }
            }
            ProToggle("Smart Best-Frame Picker", "Scores sharpness across bursts", cfg.smartBestFrameEnabled) { v ->
                ProPhotoControlsStore.update(context) { it.copy(smartBestFrameEnabled = v) }
            }
            ProToggle("Auto Macro Distance Hint", "Shows MACRO? pill for close subjects", cfg.autoMacroHintEnabled) { v ->
                ProPhotoControlsStore.update(context) { it.copy(autoMacroHintEnabled = v) }
            }
            ProToggle("RGB Clipping Monitor", "Flags blown R/G/B highlight channels", cfg.rgbClipMonitorEnabled) { v ->
                ProPhotoControlsStore.update(context) { it.copy(rgbClipMonitorEnabled = v) }
            }
            ProToggle("Async Save Queue RAM Guard", "Prevents lag during rapid RAW bursts", cfg.asyncSaveThrottleEnabled) { v ->
                ProPhotoControlsStore.update(context) { it.copy(asyncSaveThrottleEnabled = v) }
            }
            ProToggle("Vivid Color Boost", "Optional skin-safe vibrance + contrast for YUV photos", cfg.vividColorBoost) { v ->
                ProPhotoControlsStore.update(context) { it.copy(vividColorBoost = v) }
            }
            ProToggle("Allow Engines in Photo Mode", "Unlock all 35 rendering engines outside Pro/Video/Macro", cfg.allowCustomEngineInPhoto) { v ->
                ProPhotoControlsStore.update(context) { it.copy(allowCustomEngineInPhoto = v) }
            }
            ProToggle("Auto High-ISO Denoise (Bundled ONNX)", "Runs offline ffdnet_color.onnx automatically at ISO ≥ 3200", cfg.autoHighIsoDenoise) { v ->
                ProPhotoControlsStore.update(context) { it.copy(autoHighIsoDenoise = v) }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // #10 Per-Lens Memory & Calibration (UW / Main / Tele)
            Text("Per-Lens Tuning (${selectedLens.label})", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CameraLensSlot.entries.forEach { slot ->
                    FilterChip(
                        selected = selectedLens == slot,
                        onClick = { selectedLens = slot },
                        label = { Text(slot.label, fontSize = 11.sp) },
                    )
                }
            }
            LensSlider("Sharpening", lensTuning.sharpening, 0f..1f, "${(lensTuning.sharpening * 100).roundToInt()}%", accentColor) { v ->
                val next = lensTuning.copy(sharpening = v)
                lensTuning = next
                PerLensTuningStore.save(context, selectedLens, next)
            }
            LensSlider("Warmth", lensTuning.warmth, -1f..1f, String.format(Locale.US, "%+.2f", lensTuning.warmth), accentColor) { v ->
                val next = lensTuning.copy(warmth = v)
                lensTuning = next
                PerLensTuningStore.save(context, selectedLens, next)
            }
            LensSlider("Noise Reduction", lensTuning.noiseReduction, 0f..1f, "${(lensTuning.noiseReduction * 100).roundToInt()}%", accentColor) { v ->
                val next = lensTuning.copy(noiseReduction = v)
                lensTuning = next
                PerLensTuningStore.save(context, selectedLens, next)
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        com.hinnka.mycamera.camera.EngineSignatureStore.save(
                            context,
                            activeEngine,
                            com.hinnka.mycamera.camera.EngineSignatureLook(
                                contrast = 1.0f,
                                warmth = lensTuning.warmth,
                                grain = 0.0f,
                                sharpness = lensTuning.sharpening,
                            ),
                        )
                        Toast.makeText(context, "Saved Signature Look for ${activeEngine.name}", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = accentColor),
                ) {
                    Text("Save Engine Look", fontSize = 11.sp)
                }
                TextButton(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val preset = com.hinnka.mycamera.camera.ScamLookPreset(
                            name = "MSS2_${activeEngine.name}",
                            engine = activeEngine,
                            wbKelvin = camState.actualAwbTemperature ?: camState.awbTemperature,
                            exposureEv = camState.exposureCompensation / 3f,
                            warmth = lensTuning.warmth,
                            sharpness = lensTuning.sharpening,
                        )
                        com.hinnka.mycamera.camera.ScamPresetShareHelper.exportPresetFile(context, preset)
                        com.hinnka.mycamera.camera.ScamPresetShareHelper.sharePresetText(context, preset)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                ) {
                    Text("Share .scam", fontSize = 11.sp)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun ProToggle(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, color = Color.White, fontSize = 12.sp)
            Text(subtitle, color = Color(0xFFA1A1AA), fontSize = 10.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun LensSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    accentColor: Color,
    onChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color.White, fontSize = 12.sp)
            Text(valueText, color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor),
        )
    }
}
