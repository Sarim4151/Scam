package com.hinnka.mycamera.ui.camera.m3

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.zIndex
import com.hinnka.mycamera.benchmark.BenchmarkStatus
import com.hinnka.mycamera.camera.AebMode
import com.hinnka.mycamera.camera.CameraSoulProfile
import com.hinnka.mycamera.camera.CameraState
import com.hinnka.mycamera.camera.CinemaFramingGuide
import com.hinnka.mycamera.camera.Lab23Store
import com.hinnka.mycamera.camera.ProExposurePriority
import com.hinnka.mycamera.camera.ProLabStore
import com.hinnka.mycamera.camera.UniversalNightModePlanner
import com.hinnka.mycamera.frame.SmartExifFrameStyle
import com.hinnka.mycamera.lut.AnalogCreativeStore
import com.hinnka.mycamera.lut.ColorScienceStore
import com.hinnka.mycamera.lut.ColorSliceStore
import com.hinnka.mycamera.lut.OpticalBokehProfile
import com.hinnka.mycamera.ml.TiledRestorationModelRunner
import com.hinnka.mycamera.raw.AstroStackAndMtfProcessor
import com.hinnka.mycamera.raw.RawToneMappingParameters
import com.hinnka.mycamera.ui.camera.CameraShootingMode
import com.hinnka.mycamera.ui.camera.RangefinderMoreBentoSheet
import com.hinnka.mycamera.viewmodel.CameraViewModel

/**
 * Extracted from `M3CameraLayout` to keep `M3CameraLayout$lambda$9$0` well under the
 * JVM 64 KB bytecode method limit (`org.jetbrains.org.objectweb.asm.MethodTooLargeException`).
 */
@Composable
internal fun BoxScope.M3MoreBentoOverlay(
    viewModel: CameraViewModel,
    state: CameraState,
    rawToneMappingParameters: RawToneMappingParameters,
    adaptiveAccent: Color,
    hfLabel: String,
    nightPlannerOn: Boolean,
    showAiModelCatalog: Boolean,
    onCaptureModeSelected: (CameraShootingMode) -> Unit,
    onSelectGlassTab: (GlassCameraTab) -> Unit,
    onRawToneMappingParametersChange: (RawToneMappingParameters) -> Unit,
    onDismiss: () -> Unit,
    onOpenDialog: (String) -> Unit,
) {
    val context = LocalContext.current
    val prefsSnapshot by viewModel.userPreferencesRepository.userPreferences.collectAsState(
        initial = viewModel.userPreferencesRepository.current,
    )
    val proLabState by ProLabStore.state.collectAsState()
    val lab23State by Lab23Store.state.collectAsState()
    val coachHudState by viewModel.compositionCoach.state.collectAsState()
    val gyroHudState by viewModel.gyroflowLogger.state.collectAsState()
    val remoteHudState by viewModel.remoteShutterServer.state.collectAsState()
    val vLightConfig by viewModel.virtualLightingConfig.collectAsState()
    val cineGuide by viewModel.cinemaFramingGuide.collectAsState()
    val hdrDualState by viewModel.hdrDualExposureController.state.collectAsState()
    val micSummary by viewModel.externalMicSummary.collectAsState()
    val zeroDceOn by viewModel.zeroDceNightEnabled.collectAsState()
    val neuralWbOn by viewModel.neuralWbEnabled.collectAsState()
    val liveDepthBokehOn by viewModel.liveDepthBokehEnabled.collectAsState()
    val lensCorrCfg by viewModel.lensOpticalConfig.collectAsState()
    val astroStackMode by viewModel.astroStackMode.collectAsState()
    val macroHudState by viewModel.macroModeState.collectAsState()
    val teleprompterHudState by viewModel.teleprompterState.collectAsState()
    val liveCompState by viewModel.liveCompositeCapture.state.collectAsState()
    val multiExpState by viewModel.multiExposureCapture.state.collectAsState()
    val astroConfig by viewModel.nightSightPipeline.astroConfig.collectAsState()
    val expPriority by viewModel.proExposurePriority.collectAsState()
    val vintageBokehProfile by viewModel.vintageBokehProfile.collectAsState()
    val smartFrameStyle by viewModel.smartExifFrameStyle.collectAsState()
    val autoUprightOn by viewModel.autoHorizonUprightEnabled.collectAsState()
    val focusPeakingOn by viewModel.focusPeakingEnabled.collectAsState()
    val aebState by viewModel.aebCaptureController.state.collectAsState()
    val zoomRampState by viewModel.zoomRampController.state.collectAsState()
    val rackFocusState by viewModel.rackFocusController.state.collectAsState()
    val benchmarkUiState by viewModel.benchmarkState.collectAsState()
    val activeSoulProfileId by viewModel.activeSoulProfileId.collectAsState()
    val liveDepthBackend by viewModel.liveDepthBackend.collectAsState()
    val subjectMaskBackend by viewModel.subjectMaskBackend.collectAsState()
    val sceneClassifierState by viewModel.autoSceneClassifier.state.collectAsState()
    val colorSliceState by ColorSliceStore.state.collectAsState()
    val colorScienceState by ColorScienceStore.state.collectAsState()
    val analogState by AnalogCreativeStore.state.collectAsState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(30f)
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    ) {
        RangefinderMoreBentoSheet(
            visible = true,
            macroEnabled = macroHudState.enabled,
            nightLabel = if (rawToneMappingParameters.usePhotonHdr) "HDR+" else "Auto",
            virtualNdLabel = prefsSnapshot.virtualNdStop.label,
            teleprompterEnabled = teleprompterHudState.visible,
            liveCompositeActive = liveCompState.isActive,
            multiExposureLabel = if (multiExpState.enabled) multiExpState.blendMode.label else "OFF",
            redNightUiEnabled = astroConfig.redNightUi,
            virtualLightingEnabled = vLightConfig.enabled,
            focusPeakingEnabled = focusPeakingOn,
            exposurePriorityLabel = expPriority.label,
            hyperfocalLabel = hfLabel,
            vintageBokehLabel = vintageBokehProfile.label,
            smartFrameLabel = smartFrameStyle.label,
            autoUprightEnabled = autoUprightOn,
            accentColor = adaptiveAccent,
            onMacroClick = {
                UniversalNightModePlanner.update(context) { it.copy(enabled = false) }
                onSelectGlassTab(GlassCameraTab.MACRO)
                onCaptureModeSelected(CameraShootingMode.PHOTO)
                viewModel.setMacroModeEnabled(true)
                onDismiss()
            },
            onNightClick = {
                viewModel.setMacroModeEnabled(false)
                onSelectGlassTab(GlassCameraTab.NIGHT)
                onCaptureModeSelected(CameraShootingMode.PHOTO)
                onRawToneMappingParametersChange(rawToneMappingParameters.copy(usePhotonHdr = true))
                UniversalNightModePlanner.update(context) { it.copy(enabled = true) }
                onDismiss()
            },
            onVirtualNdClick = { onDismiss(); onOpenDialog("virtual_nd") },
            onFocusBracketClick = { onDismiss(); onOpenDialog("focus_bracket") },
            onIntervalClick = { onDismiss(); onOpenDialog("interval") },
            onTeleprompterClick = {
                val next = !teleprompterHudState.visible
                viewModel.updateTeleprompter { it.copy(visible = next) }
                if (next) onDismiss()
            },
            onLiveCompositeClick = {
                val wasActive = liveCompState.isActive
                viewModel.toggleLiveCompositeCapture()
                if (!wasActive) onDismiss()
            },
            onMultiExposureClick = {
                if (!multiExpState.enabled) {
                    viewModel.multiExposureCapture.setEnabled(true)
                    onDismiss()
                } else {
                    viewModel.multiExposureCapture.setBlendMode(multiExpState.blendMode.next())
                }
            },
            onRedNightUiClick = {
                val next = !astroConfig.redNightUi
                viewModel.nightSightPipeline.updateAstroConfig { it.copy(redNightUi = next) }
                if (next) onDismiss()
            },
            onVirtualLightingClick = {
                onDismiss()
                viewModel.setVirtualLightingStudioOpen(true)
            },
            onFocusPeakingClick = {
                val next = !focusPeakingOn
                viewModel.setFocusPeakingEnabled(next, adaptiveAccent)
                if (next) onDismiss()
            },
            onExposurePriorityClick = {
                viewModel.cycleProExposurePriority()
                if (viewModel.proExposurePriority.value != ProExposurePriority.MANUAL) onDismiss()
            },
            onVintageBokehClick = {
                viewModel.cycleVintageBokehProfile()
                if (viewModel.vintageBokehProfile.value != OpticalBokehProfile.OFF) onDismiss()
            },
            onSmartFrameClick = {
                viewModel.cycleSmartExifFrameStyle()
                if (viewModel.smartExifFrameStyle.value != SmartExifFrameStyle.OFF) onDismiss()
            },
            onAutoUprightClick = {
                val next = !autoUprightOn
                viewModel.toggleAutoHorizonUpright()
                if (next) onDismiss()
            },
            onExportCubeLutClick = {
                val exported = viewModel.exportActiveRecipeCubeLut()
                Toast.makeText(
                    context,
                    if (exported != null) "Exported ${exported.name}" else "LUT export failed",
                    Toast.LENGTH_SHORT,
                ).show()
            },
            onImportDepthModelClick = { onDismiss(); onOpenDialog("depth_import") },
            hdrBracketEnabled = hdrDualState.enabled,
            onHdrBracketClick = {
                val next = !hdrDualState.enabled
                viewModel.hdrDualExposureController.toggle()
                if (next) onDismiss()
            },
            onLensCalibrateClick = {
                val cal = viewModel.calibrateCurrentLensGrayCard()
                Toast.makeText(context, "Calibrated lens ${cal.cameraId}", Toast.LENGTH_SHORT).show()
            },
            micLabel = micSummary.label,
            micExternal = micSummary.isExternal,
            onMicRefreshClick = {
                val mic = viewModel.refreshExternalMic()
                Toast.makeText(context, "Mic: ${mic.label}", Toast.LENGTH_SHORT).show()
            },
            onBankLoadClick = { slot ->
                val ok = viewModel.loadShootingBank(slot)
                Toast.makeText(context, if (ok) "Loaded ${slot.label}" else "${slot.label} is empty", Toast.LENGTH_SHORT).show()
            },
            onBankSaveClick = { slot ->
                viewModel.saveShootingBank(slot)
                Toast.makeText(context, "Saved ${slot.label}", Toast.LENGTH_SHORT).show()
            },
            zeroDceEnabled = zeroDceOn,
            neuralWbEnabled = neuralWbOn,
            restorationBackendLabel = remember(showAiModelCatalog, viewModel.tiledRestorationRunner.modelName) {
                val active = viewModel.tiledRestorationRunner.modelName
                    ?: TiledRestorationModelRunner.findBestInstalledModelFile(context)?.name
                when {
                    active == null -> "Import .tflite"
                    "sesr" in active.lowercase() -> "SESR-M5 ✓"
                    "quicksr" in active.lowercase() -> "QuickSRNet ✓"
                    "esrgan" in active.lowercase() -> "ESRGAN ✓"
                    else -> "SR Ready ✓"
                }
            },
            onZeroDceClick = {
                val next = !zeroDceOn
                viewModel.toggleZeroDceNight()
                if (next) onDismiss()
            },
            onNeuralWbClick = {
                val next = !neuralWbOn
                viewModel.toggleNeuralWb()
                if (next) onDismiss()
            },
            onImportRestorationClick = { onDismiss(); onOpenDialog("ai_restore") },
            onModelCatalogClick = { onDismiss(); onOpenDialog("model_catalog") },
            depthModelEnabled = proLabState.universalDepthEnabled || remember(
                proLabState.depthEnabledModes, state.captureMode, state.isProfessionalMode, macroHudState.enabled, nightPlannerOn,
            ) { viewModel.isDepthEnabledForCurrentMode() },
            depthModelLabel = if (proLabState.universalDepthEnabled) "ON • All" else remember(
                proLabState.depthEnabledModes, state.captureMode, state.isProfessionalMode, macroHudState.enabled, nightPlannerOn,
            ) {
                val modeKey = viewModel.currentDepthModeKey()
                if (viewModel.isDepthEnabledForCurrentMode()) "ON • $modeKey" else "OFF"
            },
            onDepthModelClick = { viewModel.toggleUniversalDepthModel() },
            liveDepthBackend = liveDepthBackend,
            onSelectLiveDepthBackend = { backend ->
                viewModel.setLiveDepthBackend(backend)
                Toast.makeText(context, "Depth Engine: ${backend.label}", Toast.LENGTH_SHORT).show()
            },
            subjectMaskBackend = subjectMaskBackend,
            onSelectSubjectMaskBackend = { backend ->
                viewModel.setSubjectMaskBackend(backend)
                Toast.makeText(context, "Mask Model: ${backend.label}", Toast.LENGTH_SHORT).show()
            },
            sceneDetectorBackend = sceneClassifierState.backend,
            onSelectSceneDetectorBackend = { backend ->
                viewModel.setSceneDetectorBackend(backend)
                Toast.makeText(context, "Scene Model: ${backend.label}", Toast.LENGTH_SHORT).show()
            },
            colorSliceActive = colorSliceState.isActive,
            onColorSliceClick = {
                onDismiss()
                ColorScienceStore.update { it.copy(panelOpen = false) }
                AnalogCreativeStore.update { it.copy(panelOpen = false) }
                ColorSliceStore.update { it.copy(panelOpen = !it.panelOpen) }
            },
            colorScienceActive = colorScienceState.isAnyActive,
            onColorScienceClick = {
                onDismiss()
                ColorSliceStore.update { it.copy(panelOpen = false) }
                AnalogCreativeStore.update { it.copy(panelOpen = false) }
                ColorScienceStore.update { it.copy(panelOpen = !it.panelOpen) }
            },
            analogModeLabel = analogState.mode.label,
            analogModeActive = analogState.isActive,
            onAnalogModeClick = {
                onDismiss()
                ColorSliceStore.update { it.copy(panelOpen = false) }
                ColorScienceStore.update { it.copy(panelOpen = false) }
                AnalogCreativeStore.update { it.copy(panelOpen = !it.panelOpen) }
            },
            liveDepthBokehEnabled = liveDepthBokehOn,
            onLiveDepthBokehClick = {
                val next = !liveDepthBokehOn
                viewModel.toggleLiveDepthBokeh()
                if (next) onDismiss()
            },
            lensCorrectionEnabled = lensCorrCfg.enabled,
            onLensCorrectionClick = {
                val next = !lensCorrCfg.enabled
                viewModel.toggleLensOpticalCorrection()
                if (next) onDismiss()
            },
            astroStackLabel = astroStackMode.label,
            onAstroStackClick = {
                viewModel.cycleAstroStackMode()
                if (viewModel.astroStackMode.value != AstroStackAndMtfProcessor.StackMode.STAR_MEAN_CLIP) onDismiss()
            },
            onMatchLookClick = { onDismiss(); onOpenDialog("match_look") },
            aebLabel = aebState.mode.label,
            onAebClick = {
                val next = viewModel.aebCaptureController.cycleMode()
                if (next != AebMode.OFF) onDismiss()
            },
            blinkiesEnabled = prefsSnapshot.clippingBlinkiesEnabled,
            onBlinkiesClick = {
                val next = !prefsSnapshot.clippingBlinkiesEnabled
                viewModel.toggleClippingBlinkies()
                if (next) onDismiss()
            },
            zoomRampLabel = if (zoomRampState.enabled) zoomRampState.duration.label else "OFF",
            onZoomRampClick = {
                val next = !zoomRampState.enabled
                viewModel.zoomRampController.setEnabled(next)
                if (next) onDismiss()
            },
            rackFocusLabel = if (rackFocusState.enabled) rackFocusState.duration.label else "OFF",
            onRackFocusClick = {
                val next = !rackFocusState.enabled
                viewModel.rackFocusController.setEnabled(next)
                if (next) onDismiss()
            },
            cineGuideLabel = cineGuide.label,
            onCineGuideClick = {
                val next = viewModel.cycleCinemaFramingGuide()
                if (next != CinemaFramingGuide.OFF) onDismiss()
            },
            autoZoomSrEnabled = prefsSnapshot.autoAiZoomUpscaleEnabled,
            onAutoZoomSrClick = {
                val next = !prefsSnapshot.autoAiZoomUpscaleEnabled
                viewModel.userPreferencesRepository.updateAsync { autoAiZoomUpscaleEnabled = next }
                if (next) onDismiss()
            },
            autoSuperResEnabled = prefsSnapshot.autoSuperResCaptureEnabled,
            onAutoSuperResClick = {
                val next = !prefsSnapshot.autoSuperResCaptureEnabled
                val installedModel = TiledRestorationModelRunner.findBestInstalledModelFile(context)
                if (next && installedModel == null) {
                    onDismiss()
                    onOpenDialog("model_catalog")
                    Toast.makeText(
                        context,
                        "Download SESR-M5, QuickSRNet, or Real-ESRGAN to enable Auto ESRGAN",
                        Toast.LENGTH_LONG,
                    ).show()
                } else {
                    viewModel.userPreferencesRepository.updateAsync { autoSuperResCaptureEnabled = next }
                    Toast.makeText(
                        context,
                        if (next) "Auto ESRGAN/SRNet ON (${installedModel?.name})" else "Auto ESRGAN/SRNet OFF",
                        Toast.LENGTH_SHORT,
                    ).show()
                    if (next) onDismiss()
                }
            },
            sceneModesLabel = remember(activeSoulProfileId) {
                CameraSoulProfile.ALL
                    .firstOrNull { it.id == activeSoulProfileId }?.name?.substringBefore(" (")
                    ?: "${CameraSoulProfile.ALL.size} Modes"
            },
            sceneModesActive = activeSoulProfileId != null,
            onSceneModesClick = { onDismiss(); onOpenDialog("scene_modes") },
            benchmarkRunning = benchmarkUiState.status == BenchmarkStatus.RUNNING,
            benchmarkLastSummary = benchmarkUiState.lastReport?.shortSummary ?: "No run yet",
            onBenchmarkClick = { onDismiss(); viewModel.startCameraBenchmark() },
            onExportBenchmarkClick = {
                val path = viewModel.exportLastBenchmarkReport()
                Toast.makeText(
                    context,
                    if (path != null) "Saved: $path" else "Run Auto Benchmark first",
                    Toast.LENGTH_LONG,
                ).show()
            },
            proLabActiveCount = listOf(
                proLabState.tiltShift.enabled,
                proLabState.slitScan.enabled,
                proLabState.instantFilm.profile.ordinal != 0,
                proLabState.cfrVideoLockEnabled,
                proLabState.dualPip.enabled,
                proLabState.motionPhotoEnabled,
                proLabState.ultraHdrJpegREnabled,
                proLabState.reciprocity.ordinal != 0,
                proLabState.sharpnessHeatmap.enabled,
                proLabState.holyGrail.enabled,
                coachHudState.enabled,
                gyroHudState.enabled,
                remoteHudState.running,
                lab23State.dateStampEnabled,
                lab23State.lightLeakStyle.ordinal != 0,
                lab23State.colorPickerLoupeEnabled,
                lab23State.clapTriggerEnabled,
                lab23State.motionTriggerEnabled,
                lab23State.palmTimerEnabled,
                lab23State.orbitActive,
                lab23State.temporalVideoDenoiseEnabled,
                lab23State.voiceWindFilter.ordinal != 0,
            ).count { it },
            onProLabClick = { onDismiss(); onOpenDialog("pro_lab") },
            onClose = onDismiss,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        )
    }
}
