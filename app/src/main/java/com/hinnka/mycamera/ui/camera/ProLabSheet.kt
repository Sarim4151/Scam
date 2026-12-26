package com.hinnka.mycamera.ui.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.camera.CompositionCoach
import com.hinnka.mycamera.camera.Lab23Store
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
    onApplyDateStampLeakLast: () -> Unit,
    onMergeAnaglyphLastTwo: () -> Unit,
    onInvertFilmNegativeLast: () -> Unit,
    onMergeFocusStackLast: () -> Unit,
    onMergeLuckyImagingLast: () -> Unit,
    onScanDocumentLast: () -> Unit,
    onMergeMertensHdrLast: () -> Unit,
    onStitchPanoramaLast: () -> Unit,
    onApplyBilateralLtmLast: () -> Unit,
    onSynthesizeMidFrameLastTwo: () -> Unit,
    onCalibrateColorCheckerLast: () -> Unit,
    onSampleColorPickerLast: () -> Unit,
    onExportGaussianSplatOrbit: () -> Unit,
    onToggleClapTrigger: () -> Unit,
    onStartSlitScan: () -> Unit,
    onToggleRemoteServer: () -> Unit,
    onOpenAiModels: () -> Unit,
    activeLiveDepthLabel: String,
    activeSceneModelLabel: String,
    activeMaskModelLabel: String,
    onCycleLiveDepthModel: () -> Unit,
    onCycleSceneModel: () -> Unit,
    onCycleMaskModel: () -> Unit,
    onTriggerAddMe: () -> Unit = {},
    onCancelAddMe: () -> Unit = {},
    onSmartAutoFrame: () -> Unit = {},
    onCaptureMoonAi: () -> Unit = {},
    onAiLabAction: (String) -> Unit = {},
    onFlagshipFxAction: (String) -> Unit = {},
    onStreetOpticsAction: (String) -> Unit = {},
    onCinemaProAction: (String) -> Unit = {},
    onSmartLabAction: (String) -> Unit = {},
    onBatch2Action: (String) -> Unit = {},
    onBatch3Action: (String) -> Unit = {},
    onToggleUniversalDepth: () -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var tabIndex by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var filmEmu by remember { mutableStateOf(com.hinnka.mycamera.utils.CreativeFilmEmulation.TEAL_ORANGE) }
    var wbPreset by remember { mutableStateOf(com.hinnka.mycamera.utils.WbRescuePreset.AUTO_NEUTRAL) }
    var mood by remember { mutableStateOf(com.hinnka.mycamera.utils.TimeOfDayMood.GOLDEN_HOUR) }
    var anamorphicTint by remember { mutableStateOf(com.hinnka.mycamera.utils.AnamorphicTint.BLUE) }
    var grainTier by remember { mutableStateOf(com.hinnka.mycamera.utils.GrainTier.FINE) }
    var zeissStyle by remember { mutableStateOf(com.hinnka.mycamera.utils.ZeissBokehStyle.PLANAR) }
    var snapPreset by remember { mutableStateOf(com.hinnka.mycamera.utils.SnapFocusPreset.M2_5) }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { it },
        exit = slideOutVertically { it },
        modifier = modifier,
    ) {
        val lab by ProLabStore.state.collectAsState()
        val ext by Lab23Store.state.collectAsState()
        val coach by compositionCoach.state.collectAsState()
        val gyro by gyroflowLogger.state.collectAsState()
        val remote by remoteShutterServer.state.collectAsState()
        val liveComp by liveCompositeCapture.state.collectAsState()
        val aiDir by com.hinnka.mycamera.camera.AiDirectorStore.state.collectAsState()
        val ufx by com.hinnka.mycamera.utils.UniversalEngineFxStore.state.collectAsState()
        val cPro by com.hinnka.mycamera.video.CinemaProKit.state.collectAsState()
        val sLab by com.hinnka.mycamera.utils.SmartLabStore.state.collectAsState()
        val tabs = listOf("Optics", "Video", "Analog", "Stack/3D", "Triggers", "Export", "AI Lab", "Cinema FX", "Street", "All Engines", "Cinema Pro", "Smart Lab", "Studio 2", "Studio 3")

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(Color(0xB80A0C10))
                .border(0.8.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 2.dp)
                    .fillMaxWidth(0.12f)
                    .heightIn(min = 3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.30f)),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Pro Lab",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Done",
                    color = Color.Black,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(accentColor)
                        .clickable(onClick = onClose)
                        .padding(horizontal = 14.dp, vertical = 5.dp),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(0.7.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Search tools (grain, moon, dehaze, horizon…)",
                            color = Color.White.copy(alpha = 0.48f),
                            fontSize = 11.5.sp,
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 11.5.sp),
                        cursorBrush = SolidColor(accentColor),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Text(
                        text = "✕",
                        color = accentColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable { searchQuery = "" }
                            .padding(start = 8.dp),
                    )
                }
            }

            if (searchQuery.isBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    tabs.forEachIndexed { idx, label ->
                        val active = idx == tabIndex
                        Text(
                            text = label,
                            color = if (active) Color.Black else Color.White.copy(alpha = 0.88f),
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) accentColor else Color.White.copy(alpha = 0.08f))
                                .border(
                                    width = 0.6.dp,
                                    color = if (active) accentColor else Color.White.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(50),
                                )
                                .clickable { tabIndex = idx }
                                .padding(vertical = 6.dp, horizontal = 13.dp),
                            maxLines = 1,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val showAll = searchQuery.isNotBlank()
                CompositionLocalProvider(LocalProLabQuery provides searchQuery.trim()) {
                    if (showAll || tabIndex == 0) {
                        LabToggleRow(
                            "Tilt-Shift Miniature Lens",
                            if (lab.tiltShift.enabled) "ON • Band ${(lab.tiltShift.bandWidth * 100).toInt()}%" else "OFF",
                            lab.tiltShift.enabled, accentColor,
                        ) { ProLabStore.update { it.copy(tiltShift = it.tiltShift.copy(enabled = !it.tiltShift.enabled)) } }
                        if (lab.tiltShift.enabled) {
                            LabSliderRow("Tilt-Shift Band Width", lab.tiltShift.bandWidth, { v ->
                                ProLabStore.update { it.copy(tiltShift = it.tiltShift.copy(bandWidth = v.coerceIn(0.10f, 0.50f))) }
                            }, 0.10f..0.50f, accentColor)
                        }
                        LabToggleRow("Save Last Photo with Tilt-Shift Blur", "Saves to DCIM/Scam/SCAM_*_TILTSHIFT.jpg", false, accentColor, onApplyTiltShiftLast)
                        LabToggleRow(
                            "Slit-Scan / Time-Warp",
                            "${lab.slitScan.direction.label} • ${lab.slitScan.durationSec}s (tap to run)",
                            lab.slitScan.enabled || lab.slitScan.isScanning, accentColor,
                        ) {
                            if (!lab.slitScan.enabled) ProLabStore.update { it.copy(slitScan = it.slitScan.copy(enabled = true)) }
                            else onStartSlitScan()
                        }
                        if (lab.slitScan.enabled && !lab.slitScan.isScanning) {
                            LabToggleRow("Disable Slit-Scan", "Turn off Slit-Scan / Time-Warp arm state", false, accentColor) {
                                ProLabStore.update { it.copy(slitScan = it.slitScan.copy(enabled = false)) }
                            }
                        }
                        LabSliderRow("Adaptive RAW Pre-Sharpen: ${(lab.rawDetailSharpen * 100).toInt()}%", lab.rawDetailSharpen, { v ->
                            ProLabStore.update { it.copy(rawDetailSharpen = v) }
                        }, 0f..1f, accentColor)
                        LabSliderRow("Bilateral LTM Strength: ${(ext.bilateralLtmStrength * 100).toInt()}%", ext.bilateralLtmStrength, { v ->
                            Lab23Store.update { it.copy(bilateralLtmStrength = v) }
                        }, 0f..1f, accentColor)
                        LabToggleRow("Apply Bilateral LTM (HDRNet) to Last Photo", "Halo-free linear shadow/highlight balance", false, accentColor, onApplyBilateralLtmLast)
                        LabToggleRow("Live Color Picker & Kelvin Loupe", "Last: ${ext.pickedHex} • ${ext.pickedKelvin}K (tap to sample)", ext.colorPickerLoupeEnabled, accentColor, onSampleColorPickerLast)
                        LabToggleRow(
                            "ColorChecker Auto-Calibration",
                            "R=${"%.2f".format(Locale.US, ext.colorChecker.gainR)} G=1.00 B=${"%.2f".format(Locale.US, ext.colorChecker.gainB)} (center patch)",
                            ext.colorChecker.calibratedAtMs > 0L, accentColor, onCalibrateColorCheckerLast,
                        )
                    }
                    if (showAll || tabIndex == 1) {
                        LabToggleRow(
                            "Gyroflow IMU (.gcsv) Logger",
                            buildString {
                                append(if (gyro.enabled) "ON" else "OFF")
                                if (gyro.isRecording) append(" • REC ${gyro.sampleCount}")
                                gyro.lastSavedPath?.let { append(" • Saved") }
                            },
                            gyro.enabled, accentColor,
                        ) { gyroflowLogger.setEnabled(!gyro.enabled) }
                        LabToggleRow("True CFR Video Lock", if (lab.cfrVideoLockEnabled) "ON • Locked SENSOR_FRAME_DURATION" else "OFF", lab.cfrVideoLockEnabled, accentColor) {
                            ProLabStore.update { it.copy(cfrVideoLockEnabled = !it.cfrVideoLockEnabled) }
                        }
                        LabToggleRow("Motion-Aware Temporal Video Denoise", if (ext.temporalVideoDenoiseEnabled) "ON • ${(ext.temporalDenoiseStrength * 100).toInt()}%" else "OFF", ext.temporalVideoDenoiseEnabled, accentColor) {
                            Lab23Store.update { it.copy(temporalVideoDenoiseEnabled = !it.temporalVideoDenoiseEnabled) }
                        }
                        LabToggleRow("Voice & Wind Audio Filter", ext.voiceWindFilter.label, ext.voiceWindFilter.ordinal != 0, accentColor) {
                            Lab23Store.update { it.copy(voiceWindFilter = it.voiceWindFilter.next()) }
                        }
                        LabToggleRow("Wi-Fi Remote Shutter + MJPEG Stream", if (remote.running) "${remote.url} (/stream live)" else "OFF • Tap to start :8088", remote.running, accentColor, onToggleRemoteServer)
                        LabToggleRow("Dual-Camera PiP", if (lab.dualPip.enabled) "ON • ${lab.dualPip.corner.label}" else "OFF", lab.dualPip.enabled, accentColor) {
                            ProLabStore.update {
                                val next = it.dualPip.corner.next()
                                if (!it.dualPip.enabled) it.copy(dualPip = it.dualPip.copy(enabled = true))
                                else it.copy(dualPip = it.dualPip.copy(enabled = next.ordinal != 0, corner = next))
                            }
                        }
                        LabToggleRow("Synthesize Slow-Mo Mid-Frame (Last 2)", "Linear optical-blend intermediate frame (30→60)", false, accentColor, onSynthesizeMidFrameLastTwo)
                        LabToggleRow("Motion Photo (Rolling Clip)", if (lab.motionPhotoEnabled) "ON • 1.5s buffer" else "OFF", lab.motionPhotoEnabled, accentColor) {
                            ProLabStore.update { it.copy(motionPhotoEnabled = !it.motionPhotoEnabled) }
                        }
                        LabToggleRow("Cinema Log Profiles (Video Menu)", "Now includes S-Log3, ACEScct, HLG HDR, LogC4, V-Log, C-Log3, Apple-Log2", true, accentColor, onClose)
                    }
                    if (showAll || tabIndex == 2) {
                        LabToggleRow("Polaroid / Instant Film Profile", lab.instantFilm.profile.label, lab.instantFilm.profile.ordinal != 0, accentColor) {
                            ProLabStore.update { it.copy(instantFilm = it.instantFilm.copy(profile = it.instantFilm.profile.next())) }
                        }
                        LabToggleRow("Save Last Photo as Polaroid Print", "Border + authentic film tint to DCIM/Scam/", false, accentColor, onApplyPolaroidLast)
                        LabToggleRow("Quartz Date-Stamp ('YY MM DD)", if (ext.dateStampEnabled) "ON • Burnt-orange LCD" else "OFF", ext.dateStampEnabled, accentColor) {
                            Lab23Store.update { it.copy(dateStampEnabled = !it.dateStampEnabled) }
                        }
                        LabToggleRow("Film Light-Leak Overlay", ext.lightLeakStyle.label, ext.lightLeakStyle.ordinal != 0, accentColor) {
                            Lab23Store.update { it.copy(lightLeakStyle = it.lightLeakStyle.next()) }
                        }
                        LabToggleRow("Apply Date-Stamp / Light Leak to Last Photo", "Screen-blended retro print to DCIM/Scam/", false, accentColor, onApplyDateStampLeakLast)
                        LabToggleRow("35mm Film Negative Inverter (Scan)", "Removes orange mask & stretches black/white points", false, accentColor, onInvertFilmNegativeLast)
                        LabToggleRow("Schwarzschild Reciprocity Failure", "${lab.reciprocity.label} • ${lab.reciprocity.colorShiftHint}", lab.reciprocity.ordinal != 0, accentColor) {
                            ProLabStore.update { it.copy(reciprocity = it.reciprocity.next()) }
                        }
                        LabToggleRow("Document Scan Style", ext.documentScanStyle.label, true, accentColor) {
                            Lab23Store.update { it.copy(documentScanStyle = it.documentScanStyle.next()) }
                        }
                        LabToggleRow("Scan Last Photo as Document / Receipt", "High-contrast flat page export to DCIM/Scam/", false, accentColor, onScanDocumentLast)
                    }
                    if (showAll || tabIndex == 3) {
                        val comp by com.hinnka.mycamera.utils.ComputationalExtrasStore.state.collectAsState()
                        LabToggleRow(
                            "Live Graduated ND (Split Horizon)",
                            if (comp.graduatedNdEnabled) "ON • -${String.format(Locale.US, "%.1f", comp.graduatedNdStops)} stops above horizon" else "OFF • OM-style soft sky darkening",
                            comp.graduatedNdEnabled,
                            accentColor,
                        ) {
                            com.hinnka.mycamera.utils.ComputationalExtrasStore.update { it.copy(graduatedNdEnabled = !it.graduatedNdEnabled) }
                        }
                        LabToggleRow(
                            "Pre-Release / Pro Capture Buffer",
                            if (comp.preReleaseEnabled) "ON • Rolling RAM frame ring buffer" else "OFF • Standard capture",
                            comp.preReleaseEnabled,
                            accentColor,
                        ) {
                            com.hinnka.mycamera.utils.ComputationalExtrasStore.update { it.copy(preReleaseEnabled = !it.preReleaseEnabled) }
                        }
                        LabToggleRow(
                            "Focus Breathing Compensation",
                            if (comp.focusBreathingCompEnabled) "ON • Cancels zoom shift during focus pulls" else "OFF • Native lens breathing",
                            comp.focusBreathingCompEnabled,
                            accentColor,
                        ) {
                            com.hinnka.mycamera.utils.ComputationalExtrasStore.update { it.copy(focusBreathingCompEnabled = !it.focusBreathingCompEnabled) }
                        }
                        LabToggleRow(
                            "Best Take Burst Picker",
                            if (comp.bestTakePickerEnabled) "ON • Scores & picks sharpest burst frame" else "OFF • Keep default frame",
                            comp.bestTakePickerEnabled,
                            accentColor,
                        ) {
                            com.hinnka.mycamera.utils.ComputationalExtrasStore.update { it.copy(bestTakePickerEnabled = !it.bestTakePickerEnabled) }
                        }
                        LabToggleRow(
                            "Signed Provenance (C2PA-Style ECDSA)",
                            if (comp.signedProvenanceEnabled) "ON • AndroidKeyStore signature manifest" else "OFF • Unsigned captures",
                            comp.signedProvenanceEnabled,
                            accentColor,
                        ) {
                            com.hinnka.mycamera.utils.ComputationalExtrasStore.update { it.copy(signedProvenanceEnabled = !it.signedProvenanceEnabled) }
                        }
                        LabToggleRow(
                            "Add Me (Pixel Dual-Shot Merge)",
                            when (aiDir.addMe.phase) {
                                com.hinnka.mycamera.camera.AddMePhase.IDLE -> "Step 1: Shoot scene → step in → align ghost & merge"
                                com.hinnka.mycamera.camera.AddMePhase.ALIGN_SECOND_SHOT -> "Step 2 READY: Tap to merge with ghost & save"
                                com.hinnka.mycamera.camera.AddMePhase.MERGING -> "Merging both shots…"
                            },
                            aiDir.addMe.phase != com.hinnka.mycamera.camera.AddMePhase.IDLE,
                            accentColor,
                            onTriggerAddMe,
                        )
                        if (aiDir.addMe.phase == com.hinnka.mycamera.camera.AddMePhase.ALIGN_SECOND_SHOT) {
                            LabToggleRow("Cancel Add Me", "Discard Shot #1 ghost overlay", false, accentColor, onCancelAddMe)
                        }
                        LabToggleRow(
                            "Live Pose & Framing Director",
                            if (aiDir.directorEnabled) "ON • ${aiDir.advice.score}/100 • ${aiDir.advice.hint}" else "OFF • Real-time thirds & headroom hints",
                            aiDir.directorEnabled,
                            accentColor,
                        ) {
                            com.hinnka.mycamera.camera.AiDirectorStore.toggleDirector()
                        }
                        LabToggleRow(
                            "Smart Auto-Frame Zoom",
                            "Auto-picks 24/28/35/50mm from subject size",
                            false,
                            accentColor,
                            onSmartAutoFrame,
                        )
                        LabToggleRow(
                            "Subject Lock Tracking (ByteTrack-lite)",
                            if (aiDir.trackingEnabled) "ON • Locks box through brief occlusion" else "OFF • Single-target tracking reticle",
                            aiDir.trackingEnabled,
                            accentColor,
                        ) {
                            com.hinnka.mycamera.camera.AiDirectorStore.toggleTracking()
                        }
                        LabToggleRow(
                            "Samsung Moon Zoom AI Enhancer",
                            "Warm ivory moon disc, crater boost & midnight sky → DCIM/Scam/",
                            false,
                            accentColor,
                            onCaptureMoonAi,
                        )
                        LabToggleRow("Mertens Exposure-Fusion HDR (Last 3)", "Halo-free linear HDR JPEG merge", false, accentColor, onMergeMertensHdrLast)
                        LabToggleRow("Focus Stacking Merger (Last 4)", "Laplacian sharpness-weighted macro stack", false, accentColor, onMergeFocusStackLast)
                        LabToggleRow("Lucky-Imaging Moon Stacker (Last 8)", "Drops blurry frames, averages sharpest top 45%", false, accentColor, onMergeLuckyImagingLast)
                        LabToggleRow("Panorama Strip Stitcher (Last 4)", "Cosine-feathered horizontal panorama blend", false, accentColor, onStitchPanoramaLast)
                        LabToggleRow("3D Anaglyph Mode", ext.anaglyphMode.label, true, accentColor) {
                            Lab23Store.update { it.copy(anaglyphMode = it.anaglyphMode.next()) }
                        }
                        LabToggleRow("Create 3D Anaglyph / Stereo (Last 2)", "Red/Cyan Dubois 3D or Side-by-Side stereo pair", false, accentColor, onMergeAnaglyphLastTwo)
                        LabToggleRow(
                            "3D Orbit / Gaussian Splat Guide",
                            if (ext.orbitActive) "RECORDING ${ext.orbitFramesCaptured}/${ext.orbitTargetFrames} frames" else "Tap to start 20-shot AE-locked orbit",
                            ext.orbitActive, accentColor,
                        ) {
                            Lab23Store.update { it.copy(orbitActive = !it.orbitActive, orbitFramesCaptured = if (!it.orbitActive) 0 else it.orbitFramesCaptured) }
                        }
                        LabToggleRow("Export Nerfstudio / Splat transforms.json", "Saves camera poses to Downloads/Scam_Logs/", false, accentColor, onExportGaussianSplatOrbit)
                        LabToggleRow("Light-Painting Blend Mode", "${liveComp.blendMode.label}${if (liveComp.isActive) " • ACTIVE" else ""}", liveComp.isActive || liveComp.blendMode.ordinal != 0, accentColor) {
                            liveCompositeCapture.cycleBlendMode()
                        }
                    }
                    if (showAll || tabIndex == 4) {
                        val s25 by com.hinnka.mycamera.camera.S25UltraStore.state.collectAsState()
                        val s25Context = androidx.compose.ui.platform.LocalContext.current
                        LabToggleRow(
                            "Floating Shutter Button",
                            if (s25.floatingShutterEnabled) "ON • Drag anywhere on screen for 1-hand reach" else "OFF • Adds a movable floating shutter button",
                            s25.floatingShutterEnabled,
                            accentColor,
                        ) {
                            com.hinnka.mycamera.camera.S25UltraStore.update(s25Context) { it.copy(floatingShutterEnabled = !it.floatingShutterEnabled) }
                        }
                        LabToggleRow(
                            "High-Zoom Stabilizer / Zoom Lock",
                            if (s25.highZoomStabilizerEnabled) "ON • Shows Zoom Lock pill at ≥10x" else "OFF • Standard unstabilized framing",
                            s25.highZoomStabilizerEnabled,
                            accentColor,
                        ) {
                            com.hinnka.mycamera.camera.S25UltraStore.update(s25Context) { it.copy(highZoomStabilizerEnabled = !it.highZoomStabilizerEnabled) }
                        }
                        LabToggleRow(
                            "Quick Shutter (Fast Subjects)",
                            if (s25.quickShutterEnabled) "ON • Low-latency priority for pets, kids & sports" else "OFF • Full multi-frame quality",
                            s25.quickShutterEnabled,
                            accentColor,
                        ) {
                            com.hinnka.mycamera.camera.S25UltraStore.update(s25Context) { it.copy(quickShutterEnabled = !it.quickShutterEnabled) }
                        }
                        LabToggleRow(
                            "Live Document Corner Guide",
                            if (s25.docCornerHighlightEnabled) "ON • Amber framing brackets for receipts & pages" else "OFF • Hidden",
                            s25.docCornerHighlightEnabled,
                            accentColor,
                        ) {
                            com.hinnka.mycamera.camera.S25UltraStore.update(s25Context) { it.copy(docCornerHighlightEnabled = !it.docCornerHighlightEnabled) }
                        }
                        LabToggleRow(
                            "Remember Last Mode",
                            if (s25.rememberLastMode) "ON • Reopens in last camera mode" else "OFF • Starts in default mode",
                            s25.rememberLastMode,
                            accentColor,
                        ) {
                            com.hinnka.mycamera.camera.S25UltraStore.update(s25Context) { it.copy(rememberLastMode = !it.rememberLastMode) }
                        }
                        LabToggleRow(
                            "Remember Last Zoom",
                            if (s25.rememberLastZoom) "ON • Reopens at last zoom ratio" else "OFF • Resets to 1.0x",
                            s25.rememberLastZoom,
                            accentColor,
                        ) {
                            com.hinnka.mycamera.camera.S25UltraStore.update(s25Context) { it.copy(rememberLastZoom = !it.rememberLastZoom) }
                        }
                        LabToggleRow(
                            "Remember Last EV",
                            if (s25.rememberLastEv) "ON • Keeps exposure compensation" else "OFF • Resets EV to 0.0",
                            s25.rememberLastEv,
                            accentColor,
                        ) {
                            com.hinnka.mycamera.camera.S25UltraStore.update(s25Context) { it.copy(rememberLastEv = !it.rememberLastEv) }
                        }
                        LabToggleRow(
                            "Clap / Sound-Spike Shutter",
                            if (ext.clapTriggerEnabled) "ON • Mic >= ${ext.clapThresholdDb.toInt()} dBFS" else "OFF • Hands-free group/tripod shutter",
                            ext.clapTriggerEnabled, accentColor, onToggleClapTrigger,
                        )
                        LabSliderRow("Clap Mic Sensitivity: ${ext.clapThresholdDb.toInt()} dBFS", ext.clapThresholdDb, { v ->
                            Lab23Store.update { it.copy(clapThresholdDb = v) }
                        }, -28f..-2f, accentColor)
                        LabToggleRow("Motion / Lightning-Flash Trigger", if (ext.motionTriggerEnabled) "ON • Delta watch active" else "OFF", ext.motionTriggerEnabled, accentColor) {
                            Lab23Store.update { it.copy(motionTriggerEnabled = !it.motionTriggerEnabled) }
                        }
                        LabToggleRow("Palm / Hand-Gesture 3s Timer", if (ext.palmTimerEnabled) "ON • Uses live subject mask" else "OFF", ext.palmTimerEnabled, accentColor) {
                            Lab23Store.update { it.copy(palmTimerEnabled = !it.palmTimerEnabled) }
                        }
                        LabToggleRow("AI Composition Coach", if (coach.enabled) "ON • ${coach.score}/100 • ${coach.hint}" else "OFF • Zero extra model RAM", coach.enabled, accentColor) {
                            compositionCoach.setEnabled(!coach.enabled)
                        }
                        LabToggleRow("Lens Sharpness Heatmap", if (lab.sharpnessHeatmap.enabled) "ON" else "OFF", lab.sharpnessHeatmap.enabled, accentColor) {
                            ProLabStore.update { it.copy(sharpnessHeatmap = it.sharpnessHeatmap.copy(enabled = !it.sharpnessHeatmap.enabled)) }
                        }
                        LabToggleRow("AF Focus-Point Overlay", if (lab.afFocusOverlayEnabled) "ON • Recorded on tap-focus" else "OFF", lab.afFocusOverlayEnabled, accentColor) {
                            ProLabStore.update { it.copy(afFocusOverlayEnabled = !it.afFocusOverlayEnabled) }
                        }
                        LabToggleRow("Holy Grail Timelapse EV Ramp", if (lab.holyGrail.enabled) "ON • EV ${"%.2f".format(Locale.US, lab.holyGrail.smoothedEv)}" else "OFF", lab.holyGrail.enabled, accentColor) {
                            ProLabStore.update { it.copy(holyGrail = it.holyGrail.copy(enabled = !it.holyGrail.enabled)) }
                        }
                        LabSliderRow("Highlight Recovery Burst: ${(lab.highlightRecoveryStrength * 100).toInt()}%", lab.highlightRecoveryStrength, { v ->
                            ProLabStore.update { it.copy(highlightRecoveryStrength = v) }
                        }, 0f..1f, accentColor)
                    }
                    if (showAll || tabIndex == 5) {
                        LabToggleRow("Export Last Photo as 16-Bit TIFF", "Uncompressed RGB16 300 DPI → Downloads/Scam_TIFFs/", false, accentColor, onExportLastTiff16)
                        LabToggleRow("Privacy-Safe Share (No EXIF/GPS)", "Strips GPS, device info & timestamp before sharing", false, accentColor, onPrivacySafeShareLast)
                        LabToggleRow("Volume Key Action", "Current: ${lab.volumeKeyAction.label} (tap to cycle)", lab.volumeKeyAction.ordinal != 0, accentColor) {
                            ProLabStore.update { it.copy(volumeKeyAction = it.volumeKeyAction.next()) }
                        }
                        LabToggleRow("Native Ultra HDR (JPEG_R)", if (lab.ultraHdrJpegREnabled) "ON • Hardware HDR gainmap" else "OFF • Standard SDR", lab.ultraHdrJpegREnabled, accentColor) {
                            ProLabStore.update { it.copy(ultraHdrJpegREnabled = !it.ultraHdrJpegREnabled) }
                        }
                        LabToggleRow("Depth Model (Saved)", "$activeLiveDepthLabel (tap to cycle — never resets)", true, accentColor, onCycleLiveDepthModel)
                        LabToggleRow("Object ID Model (Saved)", "$activeSceneModelLabel (tap to cycle — never resets)", true, accentColor, onCycleSceneModel)
                        LabToggleRow("Segmentation Model (Saved)", "$activeMaskModelLabel (tap to cycle — never resets)", true, accentColor, onCycleMaskModel)
                        LabToggleRow("AI Models & Denoise Importer", "Manage/import TFLite SR, Depth, Detection & Denoise", false, accentColor, onOpenAiModels)
                    }
                    if (showAll || tabIndex == 6) {
                        LabToggleRow("Adaptive Scene 3D LUT", "Dynamic Daylight / Warm / Contrast blend → DCIM/Scam/", false, accentColor) {
                            onAiLabAction("adaptive_lut")
                        }
                        LabToggleRow("WB Rescue Preset: ${wbPreset.label}", "Tap to cycle Auto/Shade/Cloudy/Tungsten/Fluorescent", true, accentColor) {
                            wbPreset = wbPreset.next()
                            onAiLabAction("cycle_wb:${wbPreset.name}")
                        }
                        LabToggleRow("Apply White-Balance Rescue", "Fixes indoor/color casts even on JPEGs → DCIM/Scam/", false, accentColor) {
                            onAiLabAction("wb_rescue")
                        }
                        LabToggleRow("Multi-Scale Exposure Rescue", "Lifts backlit subjects & recovers blown sky → DCIM/Scam/", false, accentColor) {
                            onAiLabAction("exposure_rescue")
                        }
                        LabToggleRow("DeepLPF Graduated + Radial Filters", "Sky ND pull + subject spotlight → DCIM/Scam/", false, accentColor) {
                            onAiLabAction("deeplpf")
                        }
                        LabToggleRow("Time-of-Day Mood: ${mood.label}", "Tap to cycle Golden/Blue/Sunset/Twilight", true, accentColor) {
                            mood = mood.next()
                            onAiLabAction("cycle_mood:${mood.name}")
                        }
                        LabToggleRow("Apply Time-of-Day Relight (HiDT)", "Height-aware sky & ground relight → DCIM/Scam/", false, accentColor) {
                            onAiLabAction("relight_mood")
                        }
                        LabToggleRow("Low-Light Motion Deblur (DarkIR)", "Anti-ringing night deblur polish → DCIM/Scam/", false, accentColor) {
                            onAiLabAction("deblur_night")
                        }
                        LabToggleRow("Astro: Capture Dark Reference Frame", "Cover lens once to record hot-pixel/amp-glow map", false, accentColor) {
                            onAiLabAction("astro_dark_capture")
                        }
                        LabToggleRow("Astro: Subtract Dark Frame", "Removes sensor hot pixels & glow → DCIM/Scam/", false, accentColor) {
                            onAiLabAction("astro_subtract")
                        }
                        LabToggleRow("Scene-Referred EV & Clipping Meter", "RawLens-style live EV + highlight clip readout", false, accentColor) {
                            onAiLabAction("ev_meter")
                        }
                        LabToggleRow("MagicTouch Object Mask", "Isolates center object into live Lighting/Mesh mask", false, accentColor) {
                            onAiLabAction("ml_magictouch_mask")
                        }
                        LabToggleRow("MediaPipe Hand Landmarks", "Detects 21 3D landmarks per hand on live preview", false, accentColor) {
                            onAiLabAction("ml_hand_landmarks")
                        }
                        LabToggleRow("MediaPipe Body Pose (33 pts)", "Detects full-body 3D pose landmarks live", false, accentColor) {
                            onAiLabAction("ml_pose_landmarks")
                        }
                        LabToggleRow("MediaPipe Gesture Shutter", "Detects palm / peace / thumbs-up & captures", false, accentColor) {
                            onAiLabAction("ml_gesture_shutter")
                        }
                        Text(
                            text = "Saved-photo AI tools (Denoise, Deblur, Face Restore, Zero-DCE, DewarpNet & Object Eraser) now live in Gallery → Edit → ⋯ so you can apply them to any saved image.",
                            color = Color.White.copy(alpha = 0.62f),
                            fontSize = 10.5.sp,
                            lineHeight = 14.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.05f))
                                .border(0.6.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                        )
                    }
                    if (showAll || tabIndex == 7) {
                        LabToggleRow("Optical Halation & Highlight Bloom", "Red/amber film halation ring around lights → DCIM/Scam/", false, accentColor) {
                            onFlagshipFxAction("halation_bloom")
                        }
                        LabToggleRow("Anamorphic Streak Tint: ${anamorphicTint.label}", "Tap to cycle Cinema Blue / Warm Amber", true, accentColor) {
                            anamorphicTint = anamorphicTint.next()
                            onFlagshipFxAction("cycle_anamorphic:${anamorphicTint.name}")
                        }
                        LabToggleRow("Apply Anamorphic Flare Streaks", "Horizontal cinema streaks across bright points → DCIM/Scam/", false, accentColor) {
                            onFlagshipFxAction("anamorphic_streaks")
                        }
                        LabToggleRow("Film Grain Tier: ${grainTier.label}", "Tap to cycle Superfine / Fine / Medium / Coarse", true, accentColor) {
                            grainTier = grainTier.next()
                            onFlagshipFxAction("cycle_grain:${grainTier.name}")
                        }
                        LabToggleRow("Apply Organic Film Grain", "Luminance-weighted analog grain (clean skies) → DCIM/Scam/", false, accentColor) {
                            onFlagshipFxAction("organic_grain")
                        }
                        LabToggleRow("Auto Best Take (Blink-Fixer)", "4-frame group burst — auto-saves sharpest → DCIM/Scam/", false, accentColor) {
                            onFlagshipFxAction("auto_best_take")
                        }
                        LabToggleRow("ZEISS Bokeh Style: ${zeissStyle.label}", "Tap to cycle Distagon / Planar / Sonnar / Biotar", true, accentColor) {
                            zeissStyle = zeissStyle.next()
                            onFlagshipFxAction("cycle_zeiss:${zeissStyle.name}")
                        }
                        LabToggleRow("Apply ZEISS Multifocal Bokeh", "Classic optical & swirly portrait falloff → DCIM/Scam/", false, accentColor) {
                            onFlagshipFxAction("zeiss_bokeh")
                        }
                        LabToggleRow("Super Stage / Concert Mode", "-1.0 EV highlight lock + anti-purple-fringe → DCIM/Scam/", false, accentColor) {
                            onFlagshipFxAction("super_stage")
                        }
                        LabToggleRow("Lightning Snap (Action Burst)", "Fast 5-frame burst — keeps sharpest shot → DCIM/Scam/", false, accentColor) {
                            onFlagshipFxAction("lightning_snap")
                        }
                        LabToggleRow("AI Telescope Detail Boost (3x–10x)", "Edge-aware multi-scale zoom sharpening → DCIM/Scam/", false, accentColor) {
                            onFlagshipFxAction("telescope_boost")
                        }
                    }
                    if (showAll || tabIndex == 8) {
                        LabToggleRow("Snap Focus Distance: ${snapPreset.label}", "Tap to cycle 1.0m / 1.5m / 2.5m / 5.0m / ∞", true, accentColor) {
                            snapPreset = snapPreset.next()
                            onStreetOpticsAction("cycle_snap:${snapPreset.name}")
                        }
                        LabToggleRow("Lock Ricoh GR Snap Focus", "Zero-lag zone focus bypassing AF hunting", false, accentColor) {
                            onStreetOpticsAction("snap_focus")
                        }
                        LabToggleRow("Highlight Diffusion Filter (HDF)", "Soft Black Mist glow on speculars → DCIM/Scam/", false, accentColor) {
                            onStreetOpticsAction("hdf_mist")
                        }
                        LabToggleRow("Hasselblad XPan 65:24 Panorama", "Cinema aspect crop + darkroom gate border → DCIM/Scam/", false, accentColor) {
                            onStreetOpticsAction("xpan_65x24")
                        }
                        LabToggleRow("Action Pan (Motion Blur)", "Sharp subject with directional panning blur → DCIM/Scam/", false, accentColor) {
                            onStreetOpticsAction("action_pan")
                        }
                        LabToggleRow("Glass / Window Reflection Reducer", "Polarizer glare veil removal + contrast → DCIM/Scam/", false, accentColor) {
                            onStreetOpticsAction("deglare")
                        }
                        LabToggleRow("ZEISS APO Fringe Cleaner", "Removes lateral CA on backlit edges → DCIM/Scam/", false, accentColor) {
                            onStreetOpticsAction("apo_clean")
                        }
                        LabToggleRow("Hypermicro 3.4:1 Texture Polish", "Edge-preserving macro micro-contrast → DCIM/Scam/", false, accentColor) {
                            onStreetOpticsAction("hypermicro")
                        }
                        LabToggleRow("Film Contact Sheet (3x3 Strip)", "Captures 9-frame analog strip w/ sprockets → DCIM/Scam/", false, accentColor) {
                            onStreetOpticsAction("contact_sheet")
                        }
                    }
                    if (showAll || tabIndex == 9) {
                        LabToggleRow(
                            "Universal Depth Model (All Modes & Video)",
                            if (lab.universalDepthEnabled) "ON • $activeLiveDepthLabel running on Photo, Pro, Night, Portrait & Video" else "OFF • Tap to run depth model everywhere",
                            lab.universalDepthEnabled,
                            accentColor,
                            onToggleUniversalDepth,
                        )
                        LabToggleRow("ZEISS APO Fringe Cleaner", "Auto-removes purple/green CA on every photo", ufx.apoFringeClean, accentColor) {
                            com.hinnka.mycamera.utils.UniversalEngineFxStore.update { it.copy(apoFringeClean = !it.apoFringeClean) }
                        }
                        LabToggleRow("Auto AI Telescope Boost (≥ 3x)", "Only activates at 3x+ zoom — keeps 1x natural", ufx.telescopeAuto3x, accentColor) {
                            com.hinnka.mycamera.utils.UniversalEngineFxStore.update { it.copy(telescopeAuto3x = !it.telescopeAuto3x) }
                        }
                        LabToggleRow("Hypermicro Texture Polish", "Gentle edge-preserving clarity on all engines", ufx.hypermicroPolish, accentColor) {
                            com.hinnka.mycamera.utils.UniversalEngineFxStore.update { it.copy(hypermicroPolish = !it.hypermicroPolish) }
                        }
                        LabToggleRow("Multi-Scale Exposure Rescue", "Lifts dark shadows & tames highlights cleanly", ufx.exposureRescue, accentColor) {
                            com.hinnka.mycamera.utils.UniversalEngineFxStore.update { it.copy(exposureRescue = !it.exposureRescue) }
                        }
                        LabToggleRow("Glass / Window Reflection Reducer", "Reduces glare veil through windows & glass", ufx.reflectionReducer, accentColor) {
                            com.hinnka.mycamera.utils.UniversalEngineFxStore.update { it.copy(reflectionReducer = !it.reflectionReducer) }
                        }
                        LabToggleRow("Adaptive Scene Balance", "Subtle cast counterbalance (keeps engine look)", ufx.adaptiveSceneBalance, accentColor) {
                            com.hinnka.mycamera.utils.UniversalEngineFxStore.update { it.copy(adaptiveSceneBalance = !it.adaptiveSceneBalance) }
                        }
                        LabToggleRow("Optical Halation & Bloom", "Warm red/amber glow around bright lights", ufx.halationBloom, accentColor) {
                            com.hinnka.mycamera.utils.UniversalEngineFxStore.update { it.copy(halationBloom = !it.halationBloom) }
                        }
                        LabToggleRow("HDF Black Mist Diffusion", "Soft neutral specular glow on highlights", ufx.hdfBlackMist, accentColor) {
                            com.hinnka.mycamera.utils.UniversalEngineFxStore.update { it.copy(hdfBlackMist = !it.hdfBlackMist) }
                        }
                        LabToggleRow("Anamorphic Flare Streaks", "Horizontal streaks (${ufx.anamorphicTint.label}) on lights", ufx.anamorphicStreaks, accentColor) {
                            com.hinnka.mycamera.utils.UniversalEngineFxStore.update { it.copy(anamorphicStreaks = !it.anamorphicStreaks) }
                        }
                        LabToggleRow("Anamorphic Tint: ${ufx.anamorphicTint.label}", "Tap to switch Cinema Blue / Warm Amber", ufx.anamorphicStreaks, accentColor) {
                            com.hinnka.mycamera.utils.UniversalEngineFxStore.update { it.copy(anamorphicTint = it.anamorphicTint.next()) }
                        }
                        LabToggleRow("Organic Film Grain", "Midtone/shadow grain (${ufx.grainTier.label}) on every shot", ufx.organicGrain, accentColor) {
                            com.hinnka.mycamera.utils.UniversalEngineFxStore.update { it.copy(organicGrain = !it.organicGrain) }
                        }
                        LabToggleRow("Film Grain Tier: ${ufx.grainTier.label}", "Tap to cycle Superfine / Fine / Medium / Coarse", ufx.organicGrain, accentColor) {
                            com.hinnka.mycamera.utils.UniversalEngineFxStore.update { it.copy(grainTier = it.grainTier.next()) }
                        }
                        LabToggleRow("Color Moiré Reduction", "Smooths fine fabric/building chroma aliasing cleanly", ufx.colorMoireReduction, accentColor) {
                            com.hinnka.mycamera.utils.UniversalEngineFxStore.update { it.copy(colorMoireReduction = !it.colorMoireReduction) }
                        }
                        LabToggleRow("XPan 65:24 Film Crop", "Crops normal shots to 65:24 with gate border", ufx.xpan65x24Crop, accentColor) {
                            com.hinnka.mycamera.utils.UniversalEngineFxStore.update { it.copy(xpan65x24Crop = !it.xpan65x24Crop) }
                        }
                    }
                    if (showAll || tabIndex == 10) {
                        LabToggleRow("Shutter Angle Rule: ${cPro.shutterAngle.label}", "Tap to cycle Auto / 45° / 90° / 180° / 270° / 360°", cPro.shutterAngle.ordinal != 0, accentColor) {
                            onCinemaProAction("shutter_angle_next")
                        }
                        LabToggleRow("Rack Focus: Save Point A", "Current A = ${String.format(Locale.US, "%.2fD", cPro.focusPointA)}", false, accentColor) {
                            onCinemaProAction("save_focus_a")
                        }
                        LabToggleRow("Rack Focus: Save Point B", "Current B = ${String.format(Locale.US, "%.2fD", cPro.focusPointB)}", false, accentColor) {
                            onCinemaProAction("save_focus_b")
                        }
                        LabToggleRow("Trigger Rack Focus A → B", "Smooth cubic-eased focus pull (${cPro.rackDurationMs / 1000f}s)", cPro.isPullingFocus, accentColor) {
                            onCinemaProAction("pull_focus")
                        }
                        LabToggleRow("Smooth Zoom: Save Point A", "A=${String.format(Locale.US, "%.1fx", cPro.zoomPointA)} → B=${String.format(Locale.US, "%.1fx", cPro.zoomPointB)} (tap to save A)", false, accentColor) {
                            onCinemaProAction("save_zoom_a")
                        }
                        LabToggleRow("Smooth Zoom: Save Point B", "Tap at target focal length to set B", false, accentColor) {
                            onCinemaProAction("save_zoom_b")
                        }
                        LabToggleRow("Trigger Smooth Zoom Push-In", "Steady automated zoom A → B", cPro.isPullingZoom, accentColor) {
                            onCinemaProAction("pull_zoom")
                        }
                        LabToggleRow("Vertigo / Hitchcock Dolly-Zoom", "Automated zoom ramp + step-back cue", cPro.vertigoActive, accentColor) {
                            onCinemaProAction("vertigo")
                        }
                        LabToggleRow("Frame Guide: ${cPro.frameGuide.label}", "Tap to cycle 2.39:1 / 1.85:1 / 9:16 Safe / 4:3 / Safe", cPro.frameGuide.ordinal != 0, accentColor) {
                            com.hinnka.mycamera.video.CinemaProKit.update { it.copy(frameGuide = it.frameGuide.next()) }
                        }
                        LabToggleRow("Anamorphic Desqueeze: ${cPro.desqueeze.label}", "Preview stretch for 1.33x / 1.55x / 2.0x lenses", cPro.desqueeze.ordinal != 0, accentColor) {
                            com.hinnka.mycamera.video.CinemaProKit.update { it.copy(desqueeze = it.desqueeze.next()) }
                        }
                        LabToggleRow("Digital Film Slate (S${cPro.slateScene} • T${cPro.slateTake})", "Flashes clapperboard + 1kHz sync beep", false, accentColor) {
                            onCinemaProAction("slate_fire")
                        }
                        LabToggleRow("Next Scene (Reset Take to 1)", "Increments scene counter cleanly", false, accentColor) {
                            onCinemaProAction("slate_next_scene")
                        }
                        LabToggleRow("Log Take: GOOD ★ (CSV)", "Last: ${cPro.lastTakeNote}", false, accentColor) {
                            onCinemaProAction("log_good")
                        }
                        LabToggleRow("Log Take: NG × (CSV)", "Logs rejected take to scam_shot_log.csv", false, accentColor) {
                            onCinemaProAction("log_ng")
                        }
                        LabToggleRow("Audio Mix Profile: ${cPro.audioMixProfile.label}", "Standard / In-Frame / Studio / Cinematic (linked to Audio Filter)", cPro.audioMixProfile.ordinal != 0, accentColor) {
                            onCinemaProAction("cycle_audio_mix")
                        }
                        LabToggleRow("Live Audio Eraser / Wind Cut", if (cPro.audioEraserEnabled) "ON • Wind & rumble suppression active" else "OFF", cPro.audioEraserEnabled, accentColor) {
                            onCinemaProAction("toggle_audio_eraser")
                        }
                        LabToggleRow("Speed-Ramp Marker: ${cPro.speedRamp.label}", "Tap to cycle 0.5x / 1.0x / 2.0x / 4.0x", cPro.speedRamp.ordinal != 1, accentColor) {
                            com.hinnka.mycamera.video.CinemaProKit.update { it.copy(speedRamp = it.speedRamp.next()) }
                        }
                        LabToggleRow("Horizon-Lock Level Guide (360°)", "Live gyro roll bar (turns green at 0°)", cPro.horizonGuideEnabled, accentColor) {
                            onCinemaProAction("toggle_horizon")
                        }
                        LabToggleRow("Action Mode Stability Meter", "Live steadiness score (${cPro.stabilityScore}%)", cPro.actionModeEnabled, accentColor) {
                            onCinemaProAction("toggle_action_mode")
                        }
                        LabToggleRow("Live Timecode HUD (HH:MM:SS:FF)", "Running cinema timecode overlay", cPro.timecodeEnabled, accentColor) {
                            com.hinnka.mycamera.video.CinemaProKit.update { it.copy(timecodeEnabled = !it.timecodeEnabled) }
                        }
                        LabToggleRow("Telemetry & Thermal Guard Bar", "Storage, remaining mins & battery temp (${cPro.thermalLabel})", cPro.telemetryBarEnabled, accentColor) {
                            onCinemaProAction("toggle_telemetry")
                        }
                        LabToggleRow("Grab Still Frame Now", "Saves clean frame → DCIM/Scam without interrupting", false, accentColor) {
                            onCinemaProAction("grab_still")
                        }
                    }
                    if (showAll || tabIndex == 11) {
                        LabToggleRow("Scan Lens Clarity (Smudge/Haze)", sLab.lensClarityMessage, sLab.dirtyLensWarning, accentColor) {
                            onSmartLabAction("scan_lens")
                        }
                        LabToggleRow("Clipping Predictor & Auto EV Fix", "Hi ${String.format(Locale.US, "%.1f%%", sLab.clipHighlightPct)} • Sh ${String.format(Locale.US, "%.1f%%", sLab.clipShadowPct)} (tap to scan + fix EV)", sLab.suggestedEvDelta != 0, accentColor) {
                            onSmartLabAction("clip_auto_ev")
                        }
                        LabToggleRow("Composition Guide: ${sLab.compositionGuide.label}", "Tap to cycle Off / Golden Ratio / Symmetry / Diagonals", sLab.compositionGuide.ordinal != 0, accentColor) {
                            com.hinnka.mycamera.utils.SmartLabStore.update { it.copy(compositionGuide = it.compositionGuide.next()) }
                        }
                        LabToggleRow("ND-Filter Calculator: ${sLab.ndStop.label}", "Tap to compute shutter speed for ND8/16/64/1000", false, accentColor) {
                            onSmartLabAction("nd_calc")
                        }
                        LabToggleRow("Check Live Sharpness / Blur Score", sLab.lastQualityLabel, sLab.lastQualityScore in 1..37, accentColor) {
                            onSmartLabAction("quality_score")
                        }
                        LabToggleRow("Astro Sky-Glow / Light-Pollution Cut", "Reduces urban orange glow while keeping stars → DCIM/Scam/", false, accentColor) {
                            onSmartLabAction("skyglow_cut")
                        }
                        LabToggleRow("SHA-256 Capture Integrity Stamp", if (sLab.integrityHashEnabled) "ON • Last: ${sLab.lastIntegrityHash}" else "OFF • Verifiable unedited hash log", sLab.integrityHashEnabled, accentColor) {
                            com.hinnka.mycamera.utils.SmartLabStore.update { it.copy(integrityHashEnabled = !it.integrityHashEnabled) }
                        }
                        LabToggleRow("Battery & Thermal AI Guard", "${sLab.powerModeLabel} • ${sLab.batteryPct}% • ${sLab.thermalCelsius.toInt()}°C", sLab.adaptiveThermalGuard, accentColor) {
                            onSmartLabAction("check_power_guard")
                        }
                    }
                    if (showAll || tabIndex == 12) {
                        LabToggleRow("Film Emulation: ${filmEmu.label}", "Tap to cycle Teal & Orange / Cross-Process / Infrared / Fade", true, accentColor) {
                            filmEmu = filmEmu.next()
                            onBatch2Action("cycle_emu:${filmEmu.name}")
                        }
                        LabToggleRow("Apply Creative Film Emulation", "Saves ${filmEmu.label} shot → DCIM/Scam/", false, accentColor) {
                            onBatch2Action("apply_emu")
                        }
                        LabToggleRow("Star-Trail Max-Stack (6 Frames)", "Composites brightest star arcs → DCIM/Scam/", false, accentColor) {
                            onBatch2Action("star_trails")
                        }
                        LabToggleRow("Export Film Recipe Code (Clipboard)", "Copies engine + All Engines toggles as shareable text", false, accentColor) {
                            onBatch2Action("export_recipe")
                        }
                        LabToggleRow("Import Film Recipe Code (Clipboard)", "Applies a copied SCAM_RECIPE instantly", false, accentColor) {
                            onBatch2Action("import_recipe")
                        }
                        LabToggleRow("Offline Photography Coach Tip", "Plain-English ISO / EV / shutter tip for current scene", false, accentColor) {
                            onBatch2Action("coach_tip")
                        }
                        LabToggleRow("Estimate Shadow Noise Profile", "Measures shadow σ & recommends ISO/Night Stack", false, accentColor) {
                            onBatch2Action("shadow_noise")
                        }
                        LabToggleRow("Composition Balance & Negative Space", "Scores left/right visual weight & clean quiet space", false, accentColor) {
                            onBatch2Action("comp_balance")
                        }
                        LabToggleRow("Portrait Skin-Tone & Eye-Pop Polish", "Protects skin texture + adds catchlight clarity → DCIM/Scam/", false, accentColor) {
                            onBatch2Action("portrait_polish")
                        }
                        LabToggleRow("Food Warmth & Texture Booster", "Appetizing amber lift + crisp detail → DCIM/Scam/", false, accentColor) {
                            onBatch2Action("food_boost")
                        }
                        LabToggleRow("Scan Gallery: Duplicates & Blurry", "Scans latest 24 DCIM/Scam JPEGs safely", false, accentColor) {
                            onBatch2Action("scan_gallery")
                        }
                    }
                    if (showAll || tabIndex == 13) {
                        LabToggleRow("Moving-Water Silky Blend (6 Frames)", "Linear average smooths waterfalls & waves → DCIM/Scam/", false, accentColor) {
                            onBatch3Action("silky_water")
                        }
                        LabToggleRow("Traffic Light-Trail Stack (8 Frames)", "Max-bright streaks keeping street sharp → DCIM/Scam/", false, accentColor) {
                            onBatch3Action("traffic_trails")
                        }
                        LabToggleRow("Atmospheric Haze / Dehaze Filter", "Cuts smog/haze airlight for crisp contrast → DCIM/Scam/", false, accentColor) {
                            onBatch3Action("dehaze")
                        }
                        LabToggleRow("Landscape Sky & Foliage Separation", "Deeper blue sky + natural greens → DCIM/Scam/", false, accentColor) {
                            onBatch3Action("landscape_sep")
                        }
                        LabToggleRow("Product Studio Backdrop Polish", "Neutralizes white backdrop + crisp edges → DCIM/Scam/", false, accentColor) {
                            onBatch3Action("product_polish")
                        }
                        LabToggleRow("Hyperfocal & Focus-Bracket Calc", "Distance + recommended macro bracket steps", false, accentColor) {
                            onBatch3Action("hyperfocal_calc")
                        }
                        LabToggleRow("Offline Camera Diagnostics Card", "Active mode, engine, RAW status & handheld min shutter", false, accentColor) {
                            onBatch3Action("cam_diagnostics")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

private val LocalProLabQuery = compositionLocalOf { "" }

@Composable
private fun LabToggleRow(
    title: String,
    subtitle: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val q = LocalProLabQuery.current
    if (q.isNotBlank() && !title.contains(q, ignoreCase = true) && !subtitle.contains(q, ignoreCase = true)) {
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.055f))
            .border(
                width = 0.7.dp,
                color = if (active) accent.copy(alpha = 0.62f) else Color.White.copy(alpha = 0.12f),
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(text = title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(text = subtitle, color = Color.White.copy(alpha = 0.66f), fontSize = 10.sp, lineHeight = 13.sp)
        }
        Text(
            text = if (active) "ON" else "TAP",
            color = if (active) Color.Black else Color.White.copy(alpha = 0.72f),
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (active) accent else Color.White.copy(alpha = 0.10f))
                .padding(horizontal = 9.dp, vertical = 4.dp),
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
    val q = LocalProLabQuery.current
    if (q.isNotBlank() && !label.contains(q, ignoreCase = true)) {
        return
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.055f))
            .border(0.7.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
            .padding(horizontal = 13.dp, vertical = 8.dp),
    ) {
        Text(text = label, color = Color.White.copy(alpha = 0.90f), fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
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
