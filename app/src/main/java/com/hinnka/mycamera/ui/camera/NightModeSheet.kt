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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.hinnka.mycamera.camera.NightSightPipeline
import com.hinnka.mycamera.camera.ScamFeaturesHub
import com.hinnka.mycamera.camera.UniversalNightModePlanner
import com.hinnka.mycamera.viewmodel.CameraViewModel

/**
 * Lag-free opaque-dark Universal Night Mode sheet powered by [UniversalNightModePlanner]
 * and [NightSightPipeline]. Shows live gyro stability tier, exposure/ISO split recipe,
 * and universal RAW/YUV fallback status so it works smoothly on every Android phone.
 */
@Composable
fun NightModeSheet(
    viewModel: CameraViewModel,
    accentColor: Color,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        UniversalNightModePlanner.ensureLoaded(context)
        if (UniversalNightModePlanner.config.value.enabled) {
            viewModel.nightSightPipeline.startGyroMonitoring()
        }
    }

    val cfg by UniversalNightModePlanner.config.collectAsState()
    val motion by viewModel.nightSightPipeline.motionState.collectAsState()
    val cameraState by viewModel.state.collectAsState()
    val camInfo = cameraState.getCurrentCameraInfo()
    val plan = remember(cfg, motion, camInfo?.supportsRaw, camInfo?.focalLength35mmEquivalent) {
        UniversalNightModePlanner.computePlan(
            config = cfg,
            motion = motion,
            device = UniversalNightModePlanner.DeviceConstraints(
                supportsRaw = camInfo?.supportsRaw ?: false,
                hasOis = camInfo?.supportsRaw ?: false,
                focalLength35mm = camInfo?.focalLength35mmEquivalent?.takeIf { it > 0f } ?: 26f,
            ),
        )
    }

    var localStrength by remember(cfg.shadowCleanStrength) { mutableFloatStateOf(cfg.shadowCleanStrength) }
    var localToneMap by remember(cfg.toneMapStrength) { mutableFloatStateOf(cfg.toneMapStrength) }
    var localShadows by remember(cfg.shadowsLift) { mutableFloatStateOf(cfg.shadowsLift) }
    var localHlGuard by remember(cfg.highlightGuardStrength) { mutableFloatStateOf(cfg.highlightGuardStrength) }

    val nightAccent = Color(0xFFA78BFA)

    Box(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.78f)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(Color(0xFF121216))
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
                    Text(
                        text = "Night Mode",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (cfg.enabled) "${plan.tier.label} · ${plan.frameCount} frames" else "Universal Night Sight (Off)",
                        color = if (cfg.enabled) nightAccent else Color(0xFFA1A1AA),
                        fontSize = 12.sp,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(onClick = {
                        UniversalNightModePlanner.update(context) { it.copy(enabled = false) }
                        ScamFeaturesHub.setEnabled(context, ScamFeaturesHub.ID_NIGHT_MODE, false)
                        viewModel.nightSightPipeline.stopGyroMonitoring()
                        onDismiss()
                    }) {
                        Text("Exit Night", color = Color(0xFFEF4444), fontSize = 12.sp)
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = Color.White, fontSize = 13.sp)
                    }
                }
            }

            // Live Auto-Planned Recipe Telemetry Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF1A1A22))
                    .border(1.dp, nightAccent.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TelemetryStat("Shutter", plan.shutterDisplay, nightAccent)
                TelemetryStat("ISO", "${plan.iso}", Color.White)
                TelemetryStat("Frames", "${plan.frameCount}", Color.White)
                TelemetryStat("EV Guard", String.format("%+.2f", plan.evBias), if (cfg.highlightGuard) Color(0xFFFACC15) else Color(0xFFA1A1AA))
                TelemetryStat("Path", if (plan.usesRawPipeline) "RAW" else "YUV", accentColor)
            }

            // Scene Mode selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                UniversalNightModePlanner.SceneMode.entries.forEach { mode ->
                    val selected = cfg.sceneMode == mode
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) nightAccent.copy(alpha = 0.22f) else Color(0xFF1E1E25))
                            .border(
                                1.dp,
                                if (selected) nightAccent else Color.White.copy(alpha = 0.14f),
                                RoundedCornerShape(14.dp),
                            )
                            .clickable {
                                UniversalNightModePlanner.update(context) { it.copy(sceneMode = mode, enabled = true) }
                                ScamFeaturesHub.setEnabled(context, ScamFeaturesHub.ID_NIGHT_MODE, true)
                                viewModel.nightSightPipeline.startGyroMonitoring()
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = mode.label,
                            color = if (selected) nightAccent else Color.White,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                        Text(
                            text = mode.subtitle,
                            color = Color(0xFFA1A1AA),
                            fontSize = 10.sp,
                        )
                    }
                }
            }

            // Lag-free Shadow Cleanliness / Denoise slider
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Shadow Cleanliness", color = Color.White, fontSize = 13.sp)
                    Text("${(localStrength * 100).toInt()}%", color = nightAccent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                Slider(
                    value = localStrength,
                    onValueChange = { localStrength = it },
                    onValueChangeFinished = {
                        UniversalNightModePlanner.update(context) { it.copy(shadowCleanStrength = localStrength) }
                    },
                    valueRange = 0f..1f,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Tone Map Strength", color = Color.White, fontSize = 13.sp)
                    Text("${(localToneMap * 100).toInt()}%", color = nightAccent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                Slider(
                    value = localToneMap,
                    onValueChange = { localToneMap = it },
                    onValueChangeFinished = {
                        UniversalNightModePlanner.update(context) { it.copy(toneMapStrength = localToneMap) }
                    },
                    valueRange = 0f..1f,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Shadows Lift", color = Color.White, fontSize = 13.sp)
                    Text("${(localShadows * 100).toInt()}%", color = nightAccent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                Slider(
                    value = localShadows,
                    onValueChange = { localShadows = it },
                    onValueChangeFinished = {
                        UniversalNightModePlanner.update(context) { it.copy(shadowsLift = localShadows) }
                    },
                    valueRange = 0f..1f,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Highlight Guard Strength", color = Color.White, fontSize = 13.sp)
                    Text("${(localHlGuard * 100).toInt()}%", color = nightAccent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                Slider(
                    value = localHlGuard,
                    onValueChange = { localHlGuard = it },
                    onValueChangeFinished = {
                        UniversalNightModePlanner.update(context) { it.copy(highlightGuardStrength = localHlGuard) }
                    },
                    valueRange = 0f..1f,
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            NightToggleRow(
                title = "Highlight Guard (Streetlights & Neon)",
                subtitle = "Protects bright signs/lamps from blowing out",
                checked = cfg.highlightGuard,
                onCheckedChange = { v -> UniversalNightModePlanner.update(context) { it.copy(highlightGuard = v) } },
            )
            NightToggleRow(
                title = "Chroma Cleanup (Universal)",
                subtitle = "Kills rainbow shadow blotches while keeping stars crisp",
                checked = cfg.chromaCleanup,
                onCheckedChange = { v -> UniversalNightModePlanner.update(context) { it.copy(chromaCleanup = v) } },
            )
            NightToggleRow(
                title = "Dark-Frame Subtraction (Astro)",
                subtitle = "Removes hot pixels on long tripod exposures",
                checked = cfg.darkFrameSubtraction,
                onCheckedChange = { v ->
                    UniversalNightModePlanner.update(context) { it.copy(darkFrameSubtraction = v) }
                    viewModel.nightSightPipeline.updateAstroConfig { it.copy(darkFrameSubtraction = v) }
                },
            )
            NightToggleRow(
                title = "Red Night UI (Dark Adaptation)",
                subtitle = "Subtle red viewfinder tint for stargazing",
                checked = cfg.redNightUi,
                onCheckedChange = { v ->
                    UniversalNightModePlanner.update(context) { it.copy(redNightUi = v) }
                    viewModel.nightSightPipeline.updateAstroConfig { it.copy(redNightUi = v) }
                },
            )
            NightToggleRow(
                title = "Dark-Shading Banding Fix (PMN)",
                subtitle = "Removes thermal row banding in deep shadows",
                checked = cfg.darkShadingCorrection,
                onCheckedChange = { v -> UniversalNightModePlanner.update(context) { it.copy(darkShadingCorrection = v) } },
            )
            NightToggleRow(
                title = "Pyramid Anti-Ghost Align (HDR+)",
                subtitle = "2-level tile alignment rejects moving people/cars",
                checked = cfg.motionRejectAlign,
                onCheckedChange = { v -> UniversalNightModePlanner.update(context) { it.copy(motionRejectAlign = v) } },
            )
            NightToggleRow(
                title = "Star-Field Drift Align (AstroShoot)",
                subtitle = "Median star-centroid tracking prevents star trailing",
                checked = cfg.starFieldAlign,
                onCheckedChange = { v -> UniversalNightModePlanner.update(context) { it.copy(starFieldAlign = v) } },
            )
            NightToggleRow(
                title = "Bilateral Local Tone Lift (HDRNet)",
                subtitle = "Lifts dark subjects while keeping skies deep black",
                checked = cfg.bilateralLocalTone,
                onCheckedChange = { v -> UniversalNightModePlanner.update(context) { it.copy(bilateralLocalTone = v) } },
            )
            NightToggleRow(
                title = "Dark-Current & Hot-Pixel Clean",
                subtitle = "Subtracts thermal haze & removes stuck dots on long frames",
                checked = cfg.darkCurrentHotPixelClean,
                onCheckedChange = { v -> UniversalNightModePlanner.update(context) { it.copy(darkCurrentHotPixelClean = v) } },
            )
            NightToggleRow(
                title = "2D/3D Wiener Sky Denoise",
                subtitle = "Cleans dark-sky shot noise while keeping stars & edges sharp",
                checked = cfg.wienerFrequencyDenoise,
                onCheckedChange = { v -> UniversalNightModePlanner.update(context) { it.copy(wienerFrequencyDenoise = v) } },
            )
            NightToggleRow(
                title = "Light-Pollution Gradient Fix (Astro)",
                subtitle = "Removes orange/brown city glow for deep indigo night skies",
                checked = cfg.astroLightPollutionReject,
                onCheckedChange = { v -> UniversalNightModePlanner.update(context) { it.copy(astroLightPollutionReject = v) } },
            )
            NightToggleRow(
                title = "PSF Star & Lamp Deconvolution",
                subtitle = "Tightens pinpoint stars & distant lights without halos",
                checked = cfg.psfStarDeconvolution,
                onCheckedChange = { v -> UniversalNightModePlanner.update(context) { it.copy(psfStarDeconvolution = v) } },
            )
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            Text("Night Tone Style", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                UniversalNightModePlanner.NightToneStyle.entries.forEach { style ->
                    val selected = cfg.toneStyle == style
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) nightAccent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f))
                            .border(1.dp, if (selected) nightAccent else Color.Transparent, RoundedCornerShape(10.dp))
                            .clickable { UniversalNightModePlanner.update(context) { it.copy(toneStyle = style) } }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(style.label, color = if (selected) nightAccent else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            NightToggleRow(
                title = "Star-Trail / Light Painting (Lighten-Max)",
                subtitle = "Preserves bright trails from cars, sparklers & stars",
                checked = cfg.lightTrailComposite,
                onCheckedChange = { v -> UniversalNightModePlanner.update(context) { it.copy(lightTrailComposite = v) } },
            )
            NightToggleRow(
                title = "Infinity Focus Lock (★ Stars)",
                subtitle = "Locks focus to infinity for razor-sharp night skies",
                checked = cfg.infinityFocusLock,
                onCheckedChange = { v ->
                    UniversalNightModePlanner.update(context) { it.copy(infinityFocusLock = v) }
                    if (v) {
                        viewModel.setAutoFocus(false)
                        viewModel.setFocusDistance(0f)
                    } else {
                        viewModel.setAutoFocus(true)
                    }
                },
            )
            NightToggleRow(
                title = "Sky / Moon AE Mode (1/250s · ISO 100)",
                subtitle = "Stops bright moons & planets from clipping white",
                checked = cfg.moonModeEnabled,
                onCheckedChange = { v -> UniversalNightModePlanner.update(context) { it.copy(moonModeEnabled = v) } },
            )
            NightToggleRow(
                title = "Anti-Orange Sodium-Lamp WB Fix",
                subtitle = "Neutralizes harsh yellow/orange streetlight casts",
                checked = cfg.antiOrangeWb,
                onCheckedChange = { v -> UniversalNightModePlanner.update(context) { it.copy(antiOrangeWb = v) } },
            )
            NightToggleRow(
                title = "Saliency / Face-Safe Night AE",
                subtitle = "Protects faces & skin tones from blown-out background lamps",
                checked = cfg.saliencyFaceAeEnabled,
                onCheckedChange = { v -> UniversalNightModePlanner.update(context) { it.copy(saliencyFaceAeEnabled = v) } },
            )
            NightToggleRow(
                title = "Auto AI Night Boost (night_v3.onnx)",
                subtitle = "Bundled offline neural brightening after dark Night shots (slower)",
                checked = cfg.autoAiNightV3,
                onCheckedChange = { v -> UniversalNightModePlanner.update(context) { it.copy(autoAiNightV3 = v) } },
            )
            val proLabDepth by com.hinnka.mycamera.camera.ProLabStore.state.collectAsState()
            val nightDepthOn = "NIGHT" in proLabDepth.depthEnabledModes
            NightToggleRow(
                title = "Depth Model (NIGHT mode only)",
                subtitle = if (nightDepthOn) "ON • Active during Night captures" else "OFF • Recommended OFF for faster bursts",
                checked = nightDepthOn,
                onCheckedChange = { viewModel.toggleDepthForMode("NIGHT") },
            )
        }
    }
}

@Composable
private fun TelemetryStat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(label, color = Color(0xFFA1A1AA), fontSize = 10.sp)
    }
}

@Composable
private fun NightToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = Color.White, fontSize = 13.sp)
            Text(subtitle, color = Color(0xFFA1A1AA), fontSize = 11.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
