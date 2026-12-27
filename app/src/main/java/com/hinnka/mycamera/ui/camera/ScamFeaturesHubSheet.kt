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
    var concertOpen by remember { mutableStateOf(false) }
    var calibrateOpen by remember { mutableStateOf(false) }
    var proVideoHudOpen by remember { mutableStateOf(false) }
    var nightOpen by remember { mutableStateOf(false) }
    val hubStates by ScamFeaturesHub.states.collectAsState()
    val nightCfg by UniversalNightModePlanner.config.collectAsState()
    val showProVideoBtn = hubStates[ScamFeaturesHub.ID_PRO_VIDEO_LOG_HUD] ?: true
    androidx.activity.compose.BackHandler(enabled = sheetOpen || concertOpen || calibrateOpen || proVideoHudOpen || nightOpen) {
        when {
            nightOpen -> nightOpen = false
            proVideoHudOpen -> proVideoHudOpen = false
            calibrateOpen -> calibrateOpen = false
            concertOpen -> concertOpen = false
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
        if (!sheetOpen && !concertOpen && !calibrateOpen && !proVideoHudOpen && !nightOpen) {
            LiveBridgeOverlayBadges(accentColor = accentColor)
            ProVideoLiveEdgeBadges(viewModel = viewModel, accentColor = accentColor)
        }
        ProAssistOverlay(
            viewModel = viewModel,
            modifier = Modifier.fillMaxSize(),
        )
        if (showPill && !sheetOpen && !concertOpen && !calibrateOpen && !proVideoHudOpen && !nightOpen) {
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
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0xAA121216))
                        .border(1.dp, accentColor.copy(alpha = 0.55f), CircleShape)
                        .clickable { concertOpen = true },
                ) {
                    Icon(
                        imageVector = AppIcons.AutoAwesome,
                        contentDescription = "Concert Mode",
                        tint = accentColor,
                        modifier = Modifier.size(18.dp),
                    )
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
                if (showProVideoBtn) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0xAA121216))
                            .border(1.dp, Color(0xFFFACC15).copy(alpha = 0.55f), CircleShape)
                            .clickable { proVideoHudOpen = true },
                    ) {
                        Icon(
                            imageVector = AppIcons.Videocam,
                            contentDescription = "Pro Video LUT & Size",
                            tint = Color(0xFFFACC15),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (nightCfg.enabled) Color(0xCC2A1F47) else Color(0xAA121216))
                        .border(1.dp, Color(0xFFA78BFA).copy(alpha = if (nightCfg.enabled) 0.9f else 0.55f), CircleShape)
                        .clickable { nightOpen = true },
                ) {
                    Text(
                        text = "☾",
                        color = Color(0xFFA78BFA),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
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
                onDismiss = { concertOpen = false },
            )
        }
        if (calibrateOpen) {
            CustomEngineCalibrationSheet(
                accentColor = accentColor,
                onDismiss = { calibrateOpen = false },
            )
        }
        if (proVideoHudOpen) {
            ProVideoLogHudSheet(
                viewModel = viewModel,
                accentColor = accentColor,
                onDismiss = { proVideoHudOpen = false },
            )
        }
        if (nightOpen) {
            NightModeSheet(
                viewModel = viewModel,
                accentColor = accentColor,
                onDismiss = { nightOpen = false },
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
