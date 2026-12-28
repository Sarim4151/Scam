package com.hinnka.mycamera.ui.camera

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import com.hinnka.mycamera.camera.ConcertModeProfile
import com.hinnka.mycamera.camera.DarkroomRollManager
import com.hinnka.mycamera.camera.FeatureCategory
import com.hinnka.mycamera.camera.LiveNovelFeaturesBridge
import com.hinnka.mycamera.camera.ScamFeaturesHub
import com.hinnka.mycamera.camera.UniversalNightModePlanner
import com.hinnka.mycamera.ui.icons.AppIcons
import com.hinnka.mycamera.preview.GhostGuideOverlayState

/**
 * Dedicated floating glass tab sheet on the viewfinder listing every added feature
 * with an independent persistent ON/OFF switch.
 */
@Composable
fun ScamFeaturesHubSheet(
    accentColor: Color,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { ScamFeaturesHub.ensureLoaded(context) }

    val states by ScamFeaturesHub.states.collectAsState()
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(FeatureCategory.ALL) }

    val filtered = remember(query, selectedCategory) {
        val q = query.trim().lowercase()
        ScamFeaturesHub.ALL_FEATURES.filter { item ->
            val catOk = selectedCategory == FeatureCategory.ALL || item.category == selectedCategory
            val qOk = q.isEmpty() || item.title.lowercase().contains(q) || item.description.lowercase().contains(q)
            catOk && qOk
        }
    }
    val enabledCount = remember(states) { states.values.count { it } }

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
                .background(Color(0xFF121216))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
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
                        text = "Features Hub",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "$enabledCount / ${ScamFeaturesHub.ALL_FEATURES.size} ON",
                        color = accentColor,
                        fontSize = 12.sp,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { ScamFeaturesHub.resetAllOff(context) }) {
                        Text("All Off", color = Color(0xFFEF4444), fontSize = 12.sp)
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = Color.White, fontSize = 13.sp)
                    }
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search features...", fontSize = 13.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // Quick Pro Controls: Shutter Haptic Pack, Bright Framing & Histogram Mode
            LaunchedEffect(context) { com.hinnka.mycamera.camera.ShutterHapticPack.ensureLoaded(context) }
            val hapticProfile by com.hinnka.mycamera.camera.ShutterHapticPack.profile.collectAsState()
            val brightFramingOn by com.hinnka.mycamera.camera.BrightFramingController.enabled.collectAsState()
            val histMode by com.hinnka.mycamera.camera.LiveHistogramState.mode.collectAsState()
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = brightFramingOn,
                    onClick = { com.hinnka.mycamera.camera.BrightFramingController.toggle() },
                    label = { Text(if (brightFramingOn) "Bright Framing: ON" else "Bright Framing: OFF", fontSize = 11.sp) },
                )
                FilterChip(
                    selected = histMode != com.hinnka.mycamera.camera.LiveHistogramMode.LUMA,
                    onClick = { com.hinnka.mycamera.camera.LiveHistogramState.cycleMode() },
                    label = { Text("Histogram: ${histMode.label}", fontSize = 11.sp) },
                )
                FilterChip(
                    selected = hapticProfile != com.hinnka.mycamera.camera.ShutterHapticProfile.SILENT_STEALTH,
                    onClick = {
                        val all = com.hinnka.mycamera.camera.ShutterHapticProfile.entries
                        val next = all[(hapticProfile.ordinal + 1) % all.size]
                        com.hinnka.mycamera.camera.ShutterHapticPack.setProfile(context, next)
                        com.hinnka.mycamera.camera.ShutterHapticPack.performShutterHaptic(context)
                    },
                    label = { Text("Haptic: ${hapticProfile.label}", fontSize = 11.sp) },
                )
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FeatureCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat.label, fontSize = 12.sp) },
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(filtered, key = { it.id }, contentType = { "feature_row" }) { spec ->
                    val on = states[spec.id] ?: false
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { ScamFeaturesHub.setEnabled(context, spec.id, !on) }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = spec.title,
                                color = if (on) Color.White else Color(0xFFD4D4D8),
                                fontSize = 14.sp,
                                fontWeight = if (on) FontWeight.Medium else FontWeight.Normal,
                            )
                            Text(
                                text = spec.description,
                                color = Color(0xFFA1A1AA),
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                            )
                        }
                        Switch(
                            checked = on,
                            onCheckedChange = { ScamFeaturesHub.setEnabled(context, spec.id, it) },
                        )
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                }
            }
        }
    }
}

/**
 * Compact wrapper hosting ProAssistOverlay, the left-edge Features pill, and ScamFeaturesHubSheet
 * outside M3CameraLayout's body to keep M3CameraLayout comfortably below the JVM 64 KB limit.
 */
@Composable
fun FeaturesHubAndProAssistLayer(
    viewModel: com.hinnka.mycamera.viewmodel.CameraViewModel,
    accentColor: Color,
    showPill: Boolean,
    modifier: Modifier = Modifier,
) {
    var sheetOpen by remember { mutableStateOf(false) }
    val concertOpen by ConcertModeProfile.sheetOpen.collectAsState()
    val concertCfg by ConcertModeProfile.config.collectAsState()
    var calibrateOpen by remember { mutableStateOf(false) }
    val nightOpen by UniversalNightModePlanner.sheetOpen.collectAsState()
    val nightCfg by UniversalNightModePlanner.config.collectAsState()
    val macroOpen by com.hinnka.mycamera.camera.MacroModeController.sheetOpen.collectAsState()
    val macroState by viewModel.macroModeState.collectAsState()
    val videoTuningOpen by com.hinnka.mycamera.video.VideoTuningController.sheetOpen.collectAsState()
    val camUiState by viewModel.state.collectAsState()
    val isVideoMode = camUiState.captureMode == com.hinnka.mycamera.video.CaptureMode.VIDEO
    androidx.activity.compose.BackHandler(enabled = sheetOpen || concertOpen || calibrateOpen || nightOpen || macroOpen || videoTuningOpen) {
        when {
            videoTuningOpen -> com.hinnka.mycamera.video.VideoTuningController.setSheetOpen(false)
            macroOpen -> com.hinnka.mycamera.camera.MacroModeController.setSheetOpen(false)
            nightOpen -> UniversalNightModePlanner.setSheetOpen(false)
            calibrateOpen -> calibrateOpen = false
            concertOpen -> ConcertModeProfile.setSheetOpen(false)
            else -> sheetOpen = false
        }
    }
    Box(modifier = modifier.fillMaxSize()) {
        if (nightCfg.enabled && nightCfg.redNightUi) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x28FF1A1A)),
            )
        }
        if (macroState.enabled && macroState.diffuseFillLight) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(
                        width = 28.dp,
                        color = Color(0xFFFFF8EE).copy(
                            alpha = (macroState.fillLightBrightness * 0.85f).coerceIn(0.15f, 0.85f),
                        ),
                    ),
            )
        }
        if (macroState.enabled && macroState.loupeZoomFactor > 1) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(if (macroState.loupeZoomFactor >= 8) 92.dp else if (macroState.loupeZoomFactor >= 4) 112.dp else 136.dp)
                    .border(1.5.dp, Color(0xFF34D399).copy(alpha = 0.85f), CircleShape),
                contentAlignment = Alignment.TopCenter,
            ) {
                Text(
                    text = "MACRO ${macroState.loupeZoomFactor}× LOUPE",
                    color = Color(0xFF34D399),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xAA0A0A0D))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        if (!sheetOpen && !concertOpen && !calibrateOpen && !nightOpen && !macroOpen && !videoTuningOpen) {
            LiveBridgeOverlayBadges(accentColor = accentColor)
            ProVideoLiveEdgeBadges(viewModel = viewModel, accentColor = accentColor)
        }
        ProAssistOverlay(
            viewModel = viewModel,
            modifier = Modifier.fillMaxSize(),
        )
        if (showPill && !sheetOpen && !concertOpen && !calibrateOpen && !nightOpen && !macroOpen && !videoTuningOpen) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0xAA121216))
                        .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                        .clickable { sheetOpen = true },
                ) {
                    Icon(
                        imageVector = AppIcons.Tune,
                        contentDescription = "Features Hub",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (concertCfg.enabled) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(0xCC2A1719))
                            .border(1.dp, accentColor, CircleShape)
                            .clickable { ConcertModeProfile.setSheetOpen(true) },
                    ) {
                        Icon(
                            imageVector = AppIcons.AutoAwesome,
                            contentDescription = "Concert Mode Settings / Off",
                            tint = accentColor,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0xAA121216))
                        .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.55f), CircleShape)
                        .clickable { calibrateOpen = true },
                ) {
                    Icon(
                        imageVector = AppIcons.Palette,
                        contentDescription = "Custom Engine Studio",
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (isVideoMode) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(0xCC121216))
                            .border(1.dp, Color(0xFFFACC15).copy(alpha = 0.7f), CircleShape)
                            .clickable { com.hinnka.mycamera.video.VideoTuningController.setSheetOpen(true) },
                    ) {
                        Icon(
                            imageVector = AppIcons.Videocam,
                            contentDescription = "Video Image Tuning",
                            tint = Color(0xFFFACC15),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
        if (sheetOpen) {
            ScamFeaturesHubSheet(
                accentColor = accentColor,
                onDismiss = { sheetOpen = false },
            )
        }
        if (concertOpen) {
            ConcertModeSheet(
                accentColor = accentColor,
                onDismiss = { ConcertModeProfile.setSheetOpen(false) },
            )
        }
        if (calibrateOpen) {
            CustomEngineCalibrationSheet(
                accentColor = accentColor,
                onDismiss = { calibrateOpen = false },
            )
        }
        if (videoTuningOpen) {
            VideoTuningSheet(
                viewModel = viewModel,
                accentColor = accentColor,
                onDismiss = { com.hinnka.mycamera.video.VideoTuningController.setSheetOpen(false) },
            )
        }
        if (macroOpen) {
            MacroModeSheet(
                state = macroState,
                accentColor = accentColor,
                onUpdate = { viewModel.updateMacroModeState(it) },
                onDismiss = { com.hinnka.mycamera.camera.MacroModeController.setSheetOpen(false) },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (nightOpen) {
            NightModeSheet(
                viewModel = viewModel,
                accentColor = accentColor,
                onDismiss = { UniversalNightModePlanner.setSheetOpen(false) },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun LiveBridgeOverlayBadges(accentColor: Color) {
    val concertCfg by ConcertModeProfile.config.collectAsState()
    val ghostCfg by GhostGuideOverlayState.config.collectAsState()
    val darkroomRoll by DarkroomRollManager.activeRoll.collectAsState()
    val telemetry by LiveNovelFeaturesBridge.telemetry.collectAsState()
    Box(modifier = Modifier.fillMaxSize()) {
        if (concertCfg.enabled && concertCfg.stealthDimUi) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = concertCfg.stealthDimAlpha.coerceIn(0f, 0.55f))),
            )
        }
        if (ghostCfg.enabled && ghostCfg.matchConfidence > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 74.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xCC121216))
                    .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text("Ghost Match ${(ghostCfg.matchConfidence * 100).toInt()}%", color = Color.White, fontSize = 11.sp)
            }
        }
        val activeRoll = darkroomRoll
        if (activeRoll != null && !activeRoll.developed) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 74.dp, end = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xCC121216))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                    .clickable { DarkroomRollManager.developRoll() }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = if (activeRoll.isComplete) "Develop Roll (${activeRoll.frames.size})" else "Roll ${activeRoll.frames.size}/${activeRoll.length.frames}",
                    color = accentColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        if (telemetry.sniperArmed) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xCC121216))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text("Waiting stillness...", color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}
