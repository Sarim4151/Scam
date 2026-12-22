package com.hinnka.mycamera.ui.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.camera.CompositionCoach
import com.hinnka.mycamera.camera.LiveCompositeCapture
import com.hinnka.mycamera.camera.ProLabStore
import com.hinnka.mycamera.camera.RemoteShutterServer
import com.hinnka.mycamera.video.GyroflowCsvLogger
import java.util.Locale

@Composable
fun ProLabSheet(
    visible: Boolean,
    accentColor: Color,
    compositionCoach: CompositionCoach,
    gyroflowLogger: GyroflowCsvLogger,
    remoteShutterServer: RemoteShutterServer,
    liveCompositeCapture: LiveCompositeCapture,
    onExportLastTiff16: () -> Unit,
    onPrivacySafeShareLast: () -> Unit,
    onApplyPolaroidLast: () -> Unit,
    onApplyTiltShiftLast: () -> Unit,
    onStartSlitScan: () -> Unit,
    onToggleRemoteServer: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { it },
        exit = slideOutVertically { it },
        modifier = modifier,
    ) {
        val lab by ProLabStore.state.collectAsState()
        val coach by compositionCoach.state.collectAsState()
        val gyro by gyroflowLogger.state.collectAsState()
        val remote by remoteShutterServer.state.collectAsState()
        val liveComp by liveCompositeCapture.state.collectAsState()
        var tabIndex by remember { mutableIntStateOf(0) }
        val tabs = listOf("Optics", "Video & Rig", "Assist", "Export")

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(Color(0xF5111317))
                .border(1.dp, Color(0xFF2B3038), RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "PRO LAB (20 TOOLS)",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Close",
                    color = accentColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onClose)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                tabs.forEachIndexed { idx, label ->
                    val active = idx == tabIndex
                    Text(
                        text = label,
                        color = if (active) Color.Black else Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) accentColor else Color(0xFF1E222A))
                            .clickable { tabIndex = idx }
                            .padding(vertical = 7.dp)
                            .padding(horizontal = 4.dp),
                        maxLines = 1,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (tabIndex) {
                    0 -> {
                        LabToggleRow(
                            title = "Tilt-Shift Miniature Lens",
                            subtitle = if (lab.tiltShift.enabled) "ON • Band ${(lab.tiltShift.bandWidth * 100).toInt()}% • ${lab.tiltShift.angleDeg.toInt()}°" else "OFF",
                            active = lab.tiltShift.enabled,
                            accent = accentColor,
                            onClick = {
                                ProLabStore.update { it.copy(tiltShift = it.tiltShift.copy(enabled = !it.tiltShift.enabled)) }
                            },
                        )
                        if (lab.tiltShift.enabled) {
                            LabSliderRow(
                                label = "Tilt-Shift Band Width",
                                value = lab.tiltShift.bandWidth,
                                onChange = { v -> ProLabStore.update { it.copy(tiltShift = it.tiltShift.copy(bandWidth = v.coerceIn(0.10f, 0.50f))) } },
                                range = 0.10f..0.50f,
                                accent = accentColor,
                            )
                        }
                        LabToggleRow(
                            title = "Slit-Scan / Time-Warp",
                            subtitle = "${lab.slitScan.direction.label} • ${lab.slitScan.durationSec}s (tap to start)",
                            active = lab.slitScan.enabled || lab.slitScan.isScanning,
                            accent = accentColor,
                            onClick = {
                                if (!lab.slitScan.enabled) {
                                    ProLabStore.update { it.copy(slitScan = it.slitScan.copy(enabled = true)) }
                                } else {
                                    onStartSlitScan()
                                }
                            },
                        )
                        LabToggleRow(
                            title = "Polaroid / Instant Film",
                            subtitle = lab.instantFilm.profile.label,
                            active = lab.instantFilm.profile.ordinal != 0,
                            accent = accentColor,
                            onClick = {
                                ProLabStore.update {
                                    it.copy(instantFilm = it.instantFilm.copy(profile = it.instantFilm.profile.next(), developingProgress = 1f))
                                }
                            },
                        )
                        LabSliderRow(
                            label = "Adaptive RAW Pre-Sharpen (raw_detail): ${(lab.rawDetailSharpen * 100).toInt()}%",
                            value = lab.rawDetailSharpen,
                            onChange = { v -> ProLabStore.update { it.copy(rawDetailSharpen = v) } },
                            range = 0f..1f,
                            accent = accentColor,
                        )
                        LabToggleRow(
                            title = "Schwarzschild Reciprocity",
                            subtitle = "${lab.reciprocity.label} • ${lab.reciprocity.colorShiftHint}",
                            active = lab.reciprocity.ordinal != 0,
                            accent = accentColor,
                            onClick = {
                                ProLabStore.update { it.copy(reciprocity = it.reciprocity.next()) }
                            },
                        )
                        LabToggleRow(
                            title = "Save Last Photo as Polaroid Print",
                            subtitle = "Bakes ${if (lab.instantFilm.profile.ordinal != 0) lab.instantFilm.profile.label else "SX-70 Fresh"} border & tint to DCIM/Scam/",
                            active = false,
                            accent = accentColor,
                            onClick = onApplyPolaroidLast,
                        )
                        LabToggleRow(
                            title = "Save Last Photo with Tilt-Shift Blur",
                            subtitle = "Renders miniature focus band to DCIM/Scam/",
                            active = false,
                            accent = accentColor,
                            onClick = onApplyTiltShiftLast,
                        )
                    }
                    1 -> {
                        LabToggleRow(
                            title = "Gyroflow IMU (.gcsv) Logger",
                            subtitle = buildString {
                                append(if (gyro.enabled) "ON" else "OFF")
                                if (gyro.isRecording) append(" • REC ${gyro.sampleCount}")
                                gyro.lastSavedPath?.let { append(" • Saved") }
                            },
                            active = gyro.enabled,
                            accent = accentColor,
                            onClick = { gyroflowLogger.setEnabled(!gyro.enabled) },
                        )
                        LabToggleRow(
                            title = "True CFR Video Lock",
                            subtitle = if (lab.cfrVideoLockEnabled) "ON • Locked [fps, fps]" else "OFF • Variable allowed",
                            active = lab.cfrVideoLockEnabled,
                            accent = accentColor,
                            onClick = { ProLabStore.update { it.copy(cfrVideoLockEnabled = !it.cfrVideoLockEnabled) } },
                        )
                        LabToggleRow(
                            title = "Wi-Fi Remote Shutter UI",
                            subtitle = if (remote.running) "${remote.url} (${remote.lastCommand ?: "Ready"})" else "OFF • Tap to start :8088",
                            active = remote.running,
                            accent = accentColor,
                            onClick = onToggleRemoteServer,
                        )
                        LabToggleRow(
                            title = "Dual-Camera PiP",
                            subtitle = if (lab.dualPip.enabled) "ON • ${lab.dualPip.corner.label}${if (lab.dualPip.swapMain) " (Swapped)" else ""}" else "OFF",
                            active = lab.dualPip.enabled,
                            accent = accentColor,
                            onClick = {
                                ProLabStore.update {
                                    if (!it.dualPip.enabled) {
                                        it.copy(dualPip = it.dualPip.copy(enabled = true))
                                    } else {
                                        val nextCorner = it.dualPip.corner.next()
                                        it.copy(dualPip = it.dualPip.copy(enabled = nextCorner.ordinal != 0, corner = nextCorner))
                                    }
                                }
                            },
                        )
                        LabToggleRow(
                            title = "Motion Photo (Rolling Clip)",
                            subtitle = if (lab.motionPhotoEnabled) "ON • 1.5s living buffer" else "OFF",
                            active = lab.motionPhotoEnabled,
                            accent = accentColor,
                            onClick = { ProLabStore.update { it.copy(motionPhotoEnabled = !it.motionPhotoEnabled) } },
                        )
                    }
                    2 -> {
                        LabToggleRow(
                            title = "AI Composition Coach",
                            subtitle = if (coach.enabled) "ON • Score ${coach.score}/100 • ${coach.hint}" else "OFF • Zero extra model RAM",
                            active = coach.enabled,
                            accent = accentColor,
                            onClick = { compositionCoach.setEnabled(!coach.enabled) },
                        )
                        LabToggleRow(
                            title = "Lens Sharpness Heatmap",
                            subtitle = if (lab.sharpnessHeatmap.enabled) "ON • Center/Edge contrast grid" else "OFF",
                            active = lab.sharpnessHeatmap.enabled,
                            accent = accentColor,
                            onClick = {
                                ProLabStore.update { it.copy(sharpnessHeatmap = it.sharpnessHeatmap.copy(enabled = !it.sharpnessHeatmap.enabled)) }
                            },
                        )
                        LabToggleRow(
                            title = "AF Focus-Point Overlay",
                            subtitle = if (lab.afFocusOverlayEnabled) "ON • Shows saved focus box" else "OFF",
                            active = lab.afFocusOverlayEnabled,
                            accent = accentColor,
                            onClick = { ProLabStore.update { it.copy(afFocusOverlayEnabled = !it.afFocusOverlayEnabled) } },
                        )
                        LabToggleRow(
                            title = "Holy Grail Timelapse EV Ramp",
                            subtitle = if (lab.holyGrail.enabled) "ON • Smoothed EV ${"%.2f".format(Locale.US, lab.holyGrail.smoothedEv)} (${lab.holyGrail.frameCount}f)" else "OFF",
                            active = lab.holyGrail.enabled,
                            accent = accentColor,
                            onClick = {
                                ProLabStore.update { it.copy(holyGrail = it.holyGrail.copy(enabled = !it.holyGrail.enabled)) }
                            },
                        )
                        LabToggleRow(
                            title = "Light-Painting Blend Mode",
                            subtitle = "${liveComp.blendMode.label}${if (liveComp.isActive) " • ACTIVE" else ""}",
                            active = liveComp.isActive || liveComp.blendMode.ordinal != 0,
                            accent = accentColor,
                            onClick = { liveCompositeCapture.cycleBlendMode() },
                        )
                        LabSliderRow(
                            label = "Highlight Recovery Burst: ${(lab.highlightRecoveryStrength * 100).toInt()}%",
                            value = lab.highlightRecoveryStrength,
                            onChange = { v -> ProLabStore.update { it.copy(highlightRecoveryStrength = v) } },
                            range = 0f..1f,
                            accent = accentColor,
                        )
                        LabToggleRow(
                            title = "Native Ultra HDR (JPEG_R)",
                            subtitle = if (lab.ultraHdrJpegREnabled) "ON • Hardware HDR gainmap" else "OFF • Standard SDR",
                            active = lab.ultraHdrJpegREnabled,
                            accent = accentColor,
                            onClick = { ProLabStore.update { it.copy(ultraHdrJpegREnabled = !it.ultraHdrJpegREnabled) } },
                        )
                    }
                    else -> {
                        LabToggleRow(
                            title = "Export Last Photo as 16-Bit TIFF",
                            subtitle = "Saves uncompressed RGB16 to Downloads/Scam_TIFFs/",
                            active = false,
                            accent = accentColor,
                            onClick = onExportLastTiff16,
                        )
                        LabToggleRow(
                            title = "Privacy-Safe Share (No EXIF/GPS)",
                            subtitle = "Strips GPS, device info & timestamp before sharing",
                            active = false,
                            accent = accentColor,
                            onClick = onPrivacySafeShareLast,
                        )
                        LabToggleRow(
                            title = "Volume Key Action",
                            subtitle = "Current: ${lab.volumeKeyAction.label} (tap to cycle)",
                            active = lab.volumeKeyAction.ordinal != 0,
                            accent = accentColor,
                            onClick = { ProLabStore.update { it.copy(volumeKeyAction = it.volumeKeyAction.next()) } },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun LabToggleRow(
    title: String,
    subtitle: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) accent.copy(alpha = 0.16f) else Color(0xFF1B1F27))
            .border(1.dp, if (active) accent.copy(alpha = 0.55f) else Color(0xFF282D36), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(text = subtitle, color = Color.White.copy(alpha = 0.68f), fontSize = 10.sp)
        }
        Text(
            text = if (active) "ON" else "TAP",
            color = if (active) accent else Color.White.copy(alpha = 0.55f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun LabSliderRow(
    label: String,
    value: Float,
    onChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF1B1F27))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(text = label, color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
            ),
        )
    }
}
