package com.hinnka.mycamera.ui.camera

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.hinnka.mycamera.camera.CreativeModeCategory
import com.hinnka.mycamera.camera.CreativeModeId
import com.hinnka.mycamera.camera.CreativeModesStore
import com.hinnka.mycamera.camera.UniversalNightModePlanner
import com.hinnka.mycamera.video.CaptureMode
import com.hinnka.mycamera.video.VideoRecorder
import com.hinnka.mycamera.viewmodel.CameraViewModel

/**
 * Unified Creative Modes Hub featuring all upgraded Dinesh-inspired modes + Focus Fusion
 * (excludes Motion Photo as requested). Every mode activates real camera controls.
 */
@Composable
fun CreativeModesHubSheet(
    viewModel: CameraViewModel,
    accentColor: Color,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val cmState by CreativeModesStore.state.collectAsState()
    var selectedCategory by remember { mutableStateOf(CreativeModeCategory.ALL) }

    val visibleModes = remember(selectedCategory) {
        if (selectedCategory == CreativeModeCategory.ALL) {
            CreativeModeId.entries
        } else {
            CreativeModeId.entries.filter { it.category == selectedCategory }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(Color(0xEE111217))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Creative Modes", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("All pro capture modes wired directly to camera controls", fontSize = 11.sp, color = Color(0xFFA1A1AA))
                }
                Text(
                    "Focus Fusion",
                    fontSize = 11.sp,
                    color = Color.Black,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(accentColor)
                        .clickable {
                            onDismiss()
                            viewModel.focusFusionSheetOpen.value = true
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }

            // Category filter pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CreativeModeCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat.label, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accentColor.copy(alpha = 0.25f),
                            selectedLabelColor = accentColor,
                            labelColor = Color.White,
                        ),
                    )
                }
            }

            // Triple Lens instant zoom bar
            if (cmState.activeMode == CreativeModeId.TRIPLE_LENS_VIEW) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0.6f to "0.6×", 1.0f to "1×", 2.0f to "2×", 3.0f to "3×").forEach { (z, lbl) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.12f))
                                .clickable {
                                    viewModel.setZoomRatio(z)
                                    Toast.makeText(context, "Lens → $lbl", Toast.LENGTH_SHORT).show()
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(lbl, color = accentColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Hyperlapse multiplier selector
            if (cmState.activeMode == CreativeModeId.HYPERLAPSE_SLOWMO) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(1, 2, 5, 10, 30).forEach { mult ->
                        val sel = cmState.hyperlapseMultiplier == mult
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) accentColor.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f))
                                .border(1.dp, if (sel) accentColor else Color.Transparent, RoundedCornerShape(10.dp))
                                .clickable {
                                    VideoRecorder.timelapseMultiplier = mult
                                    CreativeModesStore.update { it.copy(hyperlapseMultiplier = mult) }
                                    Toast.makeText(
                                        context,
                                        if (mult == 1) "Normal Video Speed (1×)" else "Hyperlapse ${mult}× active",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(if (mult == 1) "1×" else "${mult}×", color = if (sel) accentColor else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Mode cards
            visibleModes.forEach { mode ->
                val isActive = cmState.activeMode == mode ||
                    (mode == CreativeModeId.SMART_FRAMING && cmState.smartFraming != com.hinnka.mycamera.camera.SmartFramingGuide.OFF)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isActive) accentColor.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f))
                        .border(1.dp, if (isActive) accentColor else Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                        .clickable {
                            when (mode) {
                                CreativeModeId.TRIPLE_LENS_VIEW -> {
                                    CreativeModesStore.update { it.copy(activeMode = mode) }
                                    viewModel.setCaptureMode(CaptureMode.VIDEO)
                                    Toast.makeText(context, "Triple Lens selector ready", Toast.LENGTH_SHORT).show()
                                }
                                CreativeModeId.SWITCHING_VIDEO -> {
                                    CreativeModesStore.update { it.copy(activeMode = mode) }
                                    viewModel.setCaptureMode(CaptureMode.VIDEO)
                                    viewModel.switchCamera()
                                    Toast.makeText(context, "Switched camera for Switching Video", Toast.LENGTH_SHORT).show()
                                }
                                CreativeModeId.MULTI_LENS_DIRECTOR -> {
                                    CreativeModesStore.update { it.copy(activeMode = mode) }
                                    viewModel.setCaptureMode(CaptureMode.VIDEO)
                                    viewModel.runDirectorPlan()
                                    onDismiss()
                                }
                                CreativeModeId.SMART_FRAMING -> {
                                    val next = CreativeModesStore.cycleSmartFraming()
                                    Toast.makeText(context, "Smart Framing: ${next.label}", Toast.LENGTH_SHORT).show()
                                }
                                CreativeModeId.DOCUMENT_CAMERA -> {
                                    CreativeModesStore.update {
                                        it.copy(activeMode = mode, documentEnhanceActive = !it.documentEnhanceActive)
                                    }
                                    viewModel.setCaptureMode(CaptureMode.PHOTO)
                                    viewModel.setShutterSpeed(1_000_000_000L / 250L)
                                    viewModel.setAwbTemperature(5200)
                                    viewModel.setAutoFocus(true)
                                    Toast.makeText(context, "Document Scan preset armed (1/250s · 5200K)", Toast.LENGTH_SHORT).show()
                                }
                                CreativeModeId.HYPERLAPSE_SLOWMO -> {
                                    CreativeModesStore.update { it.copy(activeMode = mode) }
                                    viewModel.setCaptureMode(CaptureMode.VIDEO)
                                    Toast.makeText(context, "Pick 2×–30× speed above for Hyperlapse", Toast.LENGTH_SHORT).show()
                                }
                                CreativeModeId.ACTION_SNAPSHOT -> {
                                    CreativeModesStore.update { it.copy(activeMode = mode) }
                                    viewModel.setCaptureMode(CaptureMode.PHOTO)
                                    viewModel.setShutterSpeed(1_000_000_000L / 1000L)
                                    viewModel.setAutoFocus(true)
                                    Toast.makeText(context, "Action / Sports armed (1/1000s freeze)", Toast.LENGTH_SHORT).show()
                                }
                                CreativeModeId.CLONE_BEST_SHOT -> {
                                    CreativeModesStore.update { it.copy(activeMode = mode) }
                                    viewModel.setCaptureMode(CaptureMode.PHOTO)
                                    viewModel.runCloneBestShotBurst()
                                    onDismiss()
                                }
                                CreativeModeId.NIGHT_RAW_SKY_PRO -> {
                                    CreativeModesStore.update { it.copy(activeMode = mode) }
                                    viewModel.setCaptureMode(CaptureMode.PHOTO)
                                    UniversalNightModePlanner.update(context) {
                                        it.copy(
                                            enabled = true,
                                            infinityFocusLock = true,
                                            antiOrangeWb = true,
                                            lightTrailComposite = true,
                                        )
                                    }
                                    viewModel.setAutoFocus(false)
                                    viewModel.setFocusDistance(0f)
                                    Toast.makeText(context, "Night Sky Pro armed (∞ Lock · Anti-Orange · Trails)", Toast.LENGTH_SHORT).show()
                                    onDismiss()
                                }
                                CreativeModeId.ZERO_BLOWOUT_ETTR -> {
                                    CreativeModesStore.update { it.copy(activeMode = mode) }
                                    viewModel.setCaptureMode(CaptureMode.PHOTO)
                                    val evDelta = viewModel.applyZeroBlowoutEttr()
                                    Toast.makeText(
                                        context,
                                        "Zero-Blowout ETTR armed (EV ${evDelta / 3f} stop guard)",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                                CreativeModeId.MOTION_PANNING -> {
                                    CreativeModesStore.update { it.copy(activeMode = mode) }
                                    viewModel.setCaptureMode(CaptureMode.PHOTO)
                                    viewModel.setShutterSpeed(1_000_000_000L / 40L)
                                    viewModel.setAutoFocus(true)
                                    Toast.makeText(context, "Motion-Panning Lock armed (1/40s whip-pan)", Toast.LENGTH_SHORT).show()
                                }
                                CreativeModeId.SILK_WATER_ND -> {
                                    CreativeModesStore.update { it.copy(activeMode = mode) }
                                    viewModel.setCaptureMode(CaptureMode.PHOTO)
                                    viewModel.runSilkWaterNdStack()
                                    onDismiss()
                                }
                                CreativeModeId.REFLECT_CUT_GLASS -> {
                                    CreativeModesStore.update { it.copy(activeMode = mode) }
                                    viewModel.setCaptureMode(CaptureMode.PHOTO)
                                    viewModel.runReflectCutGlassStack()
                                    onDismiss()
                                }
                                CreativeModeId.SHOT_CONTINUITY_LOCK -> {
                                    val engaged = viewModel.toggleShotContinuityLock()
                                    CreativeModesStore.update {
                                        it.copy(activeMode = if (engaged) mode else null)
                                    }
                                    Toast.makeText(
                                        context,
                                        if (engaged) "Shot Continuity LOCKED (180° · WB · Engine)" else "Shot Continuity unlocked",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                                CreativeModeId.CONCERT_STAGE_RESCUE -> {
                                    CreativeModesStore.update { it.copy(activeMode = mode) }
                                    viewModel.applyConcertStageRescue()
                                    Toast.makeText(
                                        context,
                                        "Concert Stage Rescue ON (-1.3 EV · Wind/Bass Cut · -12 dB pad)",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(mode.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(mode.subtitle, color = Color(0xFF9CA3AF), fontSize = 11.sp)
                    }
                    Text(
                        text = if (isActive) "ON" else mode.badge,
                        color = if (isActive) Color.Black else accentColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isActive) accentColor else accentColor.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        CreativeModesStore.update {
                            it.copy(
                                activeMode = null,
                                smartFraming = com.hinnka.mycamera.camera.SmartFramingGuide.OFF,
                                documentEnhanceActive = false,
                                hyperlapseMultiplier = 1,
                            )
                        }
                        VideoRecorder.timelapseMultiplier = 1
                        viewModel.setAutoFocus(true)
                        Toast.makeText(context, "Creative modes reset", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Reset", color = Color.White)
                }
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Done", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}
