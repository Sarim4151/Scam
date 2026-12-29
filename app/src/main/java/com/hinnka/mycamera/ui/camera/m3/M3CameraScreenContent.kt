package com.hinnka.mycamera.ui.camera.m3

import android.graphics.Bitmap
import android.hardware.camera2.CameraMetadata
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Transition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.ui.theme.rangefinderPillSurface
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.hinnka.mycamera.R
import com.hinnka.mycamera.camera.AspectRatio
import com.hinnka.mycamera.camera.CameraState
import com.hinnka.mycamera.camera.GridStyle
import com.hinnka.mycamera.camera.LensType
import com.hinnka.mycamera.camera.MeteringMode
import com.hinnka.mycamera.gallery.MediaData
import com.hinnka.mycamera.lut.PresetThumbnailInput
import com.hinnka.mycamera.model.CameraPreset
import com.hinnka.mycamera.model.ColorRecipeParams
import com.hinnka.mycamera.model.LutSelectorMode
import com.hinnka.mycamera.raw.DcpInfo
import com.hinnka.mycamera.raw.DcpRole
import com.hinnka.mycamera.raw.HncsFilmCurveMode
import com.hinnka.mycamera.raw.RawRenderingEngine
import com.hinnka.mycamera.raw.RawToneMappingParameters
import com.hinnka.mycamera.raw.SpectralFilmSelection
import com.hinnka.mycamera.raw.fotufilm.FotufilmDocument
import com.hinnka.mycamera.ui.camera.ViewfinderQuickOverlays
import com.hinnka.mycamera.ui.camera.ActivePanel
import com.hinnka.mycamera.ui.camera.CameraBottomControlsLayout
import com.hinnka.mycamera.ui.camera.CameraCapturePlacement
import com.hinnka.mycamera.ui.camera.CameraControlsLayoutDefaults
import com.hinnka.mycamera.ui.camera.CameraParameter
import com.hinnka.mycamera.ui.camera.CameraShootingMode
import com.hinnka.mycamera.ui.camera.LutEditBottomSheet
import com.hinnka.mycamera.ui.camera.MeteringModeFeedback
import com.hinnka.mycamera.ui.camera.MeteringModeFeedbackState
import com.hinnka.mycamera.ui.camera.PanelDismissPreviewOverlay
import com.hinnka.mycamera.ui.camera.VideoLogLutModeSelector
import com.hinnka.mycamera.ui.camera.autoRotate
import com.hinnka.mycamera.ui.camera.computeFixedShutterLiftForScreen
import com.hinnka.mycamera.ui.camera.cycleVideoFps
import com.hinnka.mycamera.ui.camera.cycleVideoResolution
import com.hinnka.mycamera.ui.camera.defaultResetValue
import com.hinnka.mycamera.ui.components.RawDcpLensOption
import com.hinnka.mycamera.ui.icons.AppIcons
import com.hinnka.mycamera.ui.theme.M3CameraShapeTokens
import com.hinnka.mycamera.ui.theme.M3Motion
import com.hinnka.mycamera.ui.theme.tabularNumerals
import com.hinnka.mycamera.video.CaptureMode
import com.hinnka.mycamera.video.VideoAspectRatio
import com.hinnka.mycamera.video.VideoAudioInputOption
import com.hinnka.mycamera.video.VideoBitratePreset
import com.hinnka.mycamera.video.VideoCodec
import com.hinnka.mycamera.video.VideoLogProfile
import com.hinnka.mycamera.viewmodel.CameraViewModel
import com.hinnka.mycamera.viewmodel.GalleryViewModel
import com.hinnka.mycamera.viewmodel.MultipleExposureSessionState
import kotlin.math.roundToInt

private val M3TopBarHeight = 52.dp
private val M3TopBarViewfinderGap = 8.dp
private val M3ViewfinderDockGap = 12.dp
private val M3TallViewfinderModeGap = 8.dp
private val M3UltraTallTopMargin = 12.dp
private val M3XpanSideReservedWidth = 58.dp

/**
 * Complete Material 3 Camera Layout.
 * Uses pure M3 tonal surface hierarchy (`surface` canvas, rounded framed viewfinder,
 * safe-area-aware top toolbar, unified-height zoom bar, sleek telemetry parameter strip,
 * balanced capture dock, M3 look panel, and top quick settings sheet).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun M3CameraLayout(
    state: CameraState,
    viewModel: CameraViewModel,
    galleryViewModel: GalleryViewModel?,
    latestPhoto: MediaData?,
    previewAspectRatio: Float,
    isXpan: Boolean,
    activePanel: ActivePanel,
    onActivePanelChange: (ActivePanel) -> Unit,
    filterPanelTransition: Transition<Boolean>,
    filterPanelVisible: Boolean,
    filterPanelExpanded: Boolean,
    capturePlacement: CameraCapturePlacement,
    showShootingControls: Boolean,
    selectedParameter: CameraParameter,
    showParameterRuler: Boolean,
    onParameterClick: (CameraParameter) -> Unit,
    onWhiteBalanceLongClick: () -> Unit,
    onCloseParameterRuler: () -> Unit,
    cameraScreenBounds: Rect?,
    previewBounds: Rect?,
    onViewfinderAreaBoundsChanged: (Rect) -> Unit,
    onZoomBarBoundsChanged: (Rect?) -> Unit,
    onParameterRulerBoundsChanged: (Rect?) -> Unit,
    onGalleryThumbnailBoundsChanged: (Rect) -> Unit,
    meteringModeFeedback: MeteringModeFeedbackState,
    onMeteringModeChange: (MeteringMode) -> Unit,
    canSwitchCamera: Boolean,
    onSwitchCamera: () -> Unit,
    onZoomChange: (Float) -> Unit,
    onZoomStopClick: (Float) -> Unit,
    onLensSwitch: (String) -> Unit,
    onCaptureModeSelected: (CameraShootingMode) -> Unit,
    modeSwitchEnabled: Boolean,
    onCaptureTap: () -> Unit,
    onGalleryClick: () -> Unit,
    currentLutId: String?,
    presetLookSelected: Boolean,
    canEditCurrentLut: Boolean,
    lutSelectorMode: LutSelectorMode,
    activePresetId: String?,
    activePresetModified: Boolean,
    categoryOrder: List<String>,
    previewRecipeParams: ColorRecipeParams,
    onPreviewRecipeParamsOverride: (ColorRecipeParams?) -> Unit,
    onDiscardTransientLookEdits: () -> Unit,
    onCloseRecipeEditor: () -> Unit,
    onPresetSelected: (CameraPreset?) -> Unit,
    onFilterManagementClick: (String?) -> Unit,
    onFrameManagementClick: () -> Unit,
    onPresetEditClick: (String?) -> Unit,
    onPresetManagementClick: () -> Unit,
    onToolboxClick: () -> Unit,
    onMoreSettingsClick: () -> Unit,
    // Quick settings props
    topSheetAspectRatios: List<AspectRatio>,
    onAspectRatioChange: (AspectRatio) -> Unit,
    onVideoAspectRatioChange: (VideoAspectRatio) -> Unit,
    videoCodec: VideoCodec,
    onVideoCodecChange: (VideoCodec) -> Unit,
    videoAudioInputOptions: List<VideoAudioInputOption>,
    onVideoAudioInputChange: (String) -> Unit,
    onVideoTorchToggle: () -> Unit,
    rawDcpId: String?,
    rawCalibrationDcpId: String? = null,
    rawCalibrationDcpIdsByLens: Map<String, String?> = emptyMap(),
    rawDcpLensOptions: List<RawDcpLensOption>,
    rawHncsFilmCurveMode: HncsFilmCurveMode,
    rawRenderingEngine: RawRenderingEngine,
    rawExposureCompensation: Float,
    rawToneMappingParameters: RawToneMappingParameters,
    rawSpectralFilmSelection: SpectralFilmSelection?,
    rawSpectralFilmPrint: String?,
    rawFotufilmDocument: FotufilmDocument?,
    ultraHdrEnabled: Boolean,
    onUltraHdrToggle: (Boolean) -> Unit,
    onImportRawDcp: ((DcpRole) -> Unit)?,
    onDeleteRawDcp: ((DcpInfo) -> Unit)?,
    onRawToneMappingParametersChange: (RawToneMappingParameters) -> Unit,
    showHistogram: Boolean,
    onHistogramChange: (Boolean) -> Unit,
    onGridStyleChange: (GridStyle?) -> Unit,
    showLevelIndicator: Boolean,
    onLevelIndicatorChange: (Boolean) -> Unit,
    useJpgMax: Boolean,
    useMultipleExposure: Boolean,
    multipleExposureState: MultipleExposureSessionState,
    viewfinderContent: @Composable BoxScope.(viewfinderTopOverlayPadding: Dp) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val isVideoMode = state.captureMode == CaptureMode.VIDEO
    val isProShootingMode = state.captureMode != CaptureMode.VIDEO &&
        !(state.captureMode == CaptureMode.PORTRAIT && CaptureMode.PORTRAIT.isAvailable) &&
        !state.ultraHighResolutionEnabled &&
        state.isProfessionalMode
    val density = LocalDensity.current

    var showControlsSheet by remember(
        state.captureMode,
        state.useRaw,
        state.ultraHighResolutionEnabled
    ) { mutableStateOf(false) }
    var controlsSheetParameter by remember { mutableStateOf(CameraParameter.EXPOSURE_COMPENSATION) }

    LaunchedEffect(isProShootingMode, activePanel, state.countdownValue) {
        if (isProShootingMode || activePanel != ActivePanel.NONE || state.countdownValue > 0) {
            showControlsSheet = false
        }
    }

    BackHandler(enabled = showControlsSheet) {
        showControlsSheet = false
    }

    val onToggleControlsSheet: () -> Unit = {
        if (showControlsSheet) {
            showControlsSheet = false
        } else {
            controlsSheetParameter = CameraParameter.EXPOSURE_COMPENSATION
            onCloseParameterRuler()
            if (activePanel != ActivePanel.NONE) {
                onActivePanelChange(ActivePanel.NONE)
            }
            showControlsSheet = true
        }
    }

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .navigationBarsPadding()
    ) {
        // Use statusBarsIgnoringVisibility + displayCutout so top controls always clear notch/cutout
        // even when system bars are hidden in fullscreen camera mode.
        val topSafeInset = with(density) {
            maxOf(
                WindowInsets.statusBarsIgnoringVisibility.getTop(this).toDp(),
                WindowInsets.displayCutout.getTop(this).toDp(),
                12.dp
            )
        }
        val width = maxWidth
        val height = maxHeight
        val topBarBottom = topSafeInset + M3TopBarHeight
        val horizontalMargin = if (isXpan) M3XpanSideReservedWidth else 0.dp
        val maxCardWidth = (width - horizontalMargin * 2).coerceAtLeast(1.dp)
        val preferredTop = topBarBottom + M3TopBarViewfinderGap
        val fixedShutterLift = computeFixedShutterLiftForScreen(
            screenWidth = width,
            screenHeight = height,
            referenceViewfinderTop = preferredTop,
            referenceHorizontalMargin = 0.dp,
            collapsedDockHeight = M3CaptureDockCollapsedHeight,
            referenceBelowBarHeight = M3ParameterBarHeight + 12.dp,
            baseModeGap = M3ModeSwitcherTopSpacing
        )
        val effectiveDockCollapsedHeight = M3CaptureDockCollapsedHeight + fixedShutterLift
        val bottomDockReserve = effectiveDockCollapsedHeight + M3ViewfinderDockGap
        val availableAboveDock = (height - preferredTop - bottomDockReserve).coerceAtLeast(1.dp)
        val maxTallHeight = height.coerceAtLeast(1.dp)
        val fullWidthPreviewHeight = maxCardWidth / previewAspectRatio

        val isTallOverlayLayout = !isXpan && fullWidthPreviewHeight > availableAboveDock
        val maxCardHeight = when {
            isXpan -> (height - preferredTop - CameraControlsLayoutDefaults.XpanViewfinderClearance)
                .coerceAtLeast(1.dp)
            else -> maxTallHeight
        }
        val viewfinderWidth = minOf(maxCardWidth, maxCardHeight * previewAspectRatio)
        val viewfinderHeight = viewfinderWidth / previewAspectRatio
        val xpanSideWidth = ((width - viewfinderWidth) / 2).coerceAtLeast(0.dp)
        val viewfinderSideInset = ((width - viewfinderWidth) / 2).coerceAtLeast(horizontalMargin)

        val viewfinderTop = when {
            isXpan -> preferredTop
            !isTallOverlayLayout -> preferredTop
            else -> ((height - viewfinderHeight) / 2f).coerceAtLeast(0.dp)
        }
        val viewfinderBottom = viewfinderTop + viewfinderHeight
        val viewfinderTopOverlayPadding = (topBarBottom - viewfinderTop).coerceAtLeast(0.dp)
        val viewfinderShape = RoundedCornerShape(
            when {
                isXpan -> M3CameraShapeTokens.XpanViewfinderCornerRadius
                isTallOverlayLayout -> 0.dp
                else -> 18.dp
            }
        )
        val floatingControlInset = (viewfinderSideInset + 8.dp).coerceAtLeast(16.dp)

        // Layer 1: Borderless Framed Material 3 Viewfinder Surface
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(viewfinderHeight)
                .align(Alignment.TopCenter)
                .offset(y = viewfinderTop)
                .onGloballyPositioned { coordinates ->
                    onViewfinderAreaBoundsChanged(coordinates.boundsInRoot())
                },
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .width(viewfinderWidth)
                    .height(viewfinderHeight),
                shape = viewfinderShape,
                color = Color.Black
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(viewfinderShape)
                ) {
                    viewfinderContent(viewfinderTopOverlayPadding)
                    if (viewfinderTopOverlayPadding > 0.dp) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .height(viewfinderTopOverlayPadding + 20.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.36f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                    }
                }
            }

            if (isXpan) {
                val sideControlsBottom = minOf(
                    viewfinderTop + viewfinderHeight,
                    height - CameraControlsLayoutDefaults.CaptureAreaHeight -
                        CameraControlsLayoutDefaults.CaptureClearance
                )
                val sideControlsHeight = (sideControlsBottom - viewfinderTop).coerceIn(0.dp, viewfinderHeight)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(viewfinderHeight)
                        .padding(bottom = viewfinderHeight - sideControlsHeight),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .width(xpanSideWidth),
                        contentAlignment = Alignment.Center
                    ) {
                        M3ZoomControlBarVertical(
                            viewModel = viewModel,
                            zoomRatio = viewModel.zoomRatioByMain,
                            availableCameras = state.availableCameras,
                            currentCameraId = state.getCurrentCameraInfo()?.cameraId ?: "0",
                            onZoomChange = onZoomChange,
                            onZoomStopClick = onZoomStopClick,
                            onLensSwitch = onLensSwitch,
                            onMeteringModeChange = onMeteringModeChange
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(xpanSideWidth),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isProShootingMode) {
                            M3ParameterBarVertical(
                                state = state,
                                selectedParameter = selectedParameter.takeIf { showParameterRuler },
                                onParameterClick = onParameterClick,
                                onWhiteBalanceLongClick = onWhiteBalanceLongClick
                            )
                        } else {
                            M3ControlsTriggerButton(
                                isExpanded = showControlsSheet,
                                hasManualAdjustments = state.hasNonProManualAdjustments(),
                                floatingOverPreview = false,
                                onClick = onToggleControlsSheet,
                                size = 40.dp
                            )
                        }
                    }
                }
            }

            MeteringModeFeedback(
                state = meteringModeFeedback,
                modifier = if (isXpan) {
                    Modifier.align(Alignment.Center)
                } else {
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = viewfinderTopOverlayPadding + 16.dp)
                }
            )
        }

        // Layer 2: Tap-to-dismiss preview scrim when Look panel or Controls sheet is open
        if (activePanel == ActivePanel.FILTERS || activePanel == ActivePanel.PRESETS || showControlsSheet) {
            PanelDismissPreviewOverlay(
                bounds = previewBounds,
                parentBounds = cameraScreenBounds,
                onDismiss = {
                    if (showControlsSheet) showControlsSheet = false
                    if (activePanel == ActivePanel.FILTERS || activePanel == ActivePanel.PRESETS) {
                        onActivePanelChange(ActivePanel.NONE)
                    }
                }
            )
        }

        val prefsSnapshot by viewModel.userPreferencesRepository.userPreferences.collectAsState(
            initial = viewModel.userPreferencesRepository.current,
        )
        val ndAccumState by viewModel.virtualNdState.collectAsState()
        val horizonLockHudState by viewModel.horizonLockStabilizer.state.collectAsState()
        var engineFilmStripOpen by remember { mutableStateOf(false) }
        val showEngineFilmStrip = state.isProfessionalMode && engineFilmStripOpen
        var moreBentoOpen by remember { mutableStateOf(false) }
        var virtualNdPanelOpen by remember { mutableStateOf(false) }
        var splitCompareVisible by remember { mutableStateOf(false) }
        var splitFraction by remember { mutableFloatStateOf(0.5f) }
        var stealthPureGlass by remember { mutableStateOf(false) }
        val hudAlpha by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (stealthPureGlass) 0f else 1f,
            label = "StealthPureGlassAlpha",
        )
        var activeGlassTab by remember {
            mutableStateOf(
                when {
                    state.captureMode == CaptureMode.VIDEO -> GlassCameraTab.VIDEO
                    state.captureMode == CaptureMode.PORTRAIT -> GlassCameraTab.PORTRAIT
                    state.isProfessionalMode -> GlassCameraTab.PRO
                    else -> GlassCameraTab.PHOTO
                }
            )
        }
        LaunchedEffect(state.captureMode, state.isProfessionalMode) {
            when {
                state.captureMode == CaptureMode.VIDEO -> activeGlassTab = GlassCameraTab.VIDEO
                state.captureMode == CaptureMode.PORTRAIT -> activeGlassTab = GlassCameraTab.PORTRAIT
                state.isProfessionalMode && activeGlassTab != GlassCameraTab.PRO -> activeGlassTab = GlassCameraTab.PRO
                !state.isProfessionalMode && activeGlassTab == GlassCameraTab.PRO && state.isRawSupported ->
                    activeGlassTab = GlassCameraTab.PHOTO
            }
        }
        val activeConcertOn = com.hinnka.mycamera.camera.ConcertModeProfile.config.collectAsState().value.enabled
        val activeMacroOn = viewModel.macroModeState.collectAsState().value.enabled
        val activeSceneProfileId by viewModel.activeSoulProfileId.collectAsState()
        val activeSceneCategory = remember(activeSceneProfileId) {
            com.hinnka.mycamera.camera.CameraSoulProfile.ALL
                .firstOrNull { it.id == activeSceneProfileId }?.category?.name
        }
        val adaptiveAccent by com.hinnka.mycamera.ui.theme.rememberEngineAdaptiveAccent(
            engine = if (state.isProfessionalMode) rawRenderingEngine else RawRenderingEngine.Standard,
            isProfessionalMode = state.isProfessionalMode,
            activeTabName = activeGlassTab.name,
            isConcert = activeConcertOn,
            isMacro = activeMacroOn,
            sceneCategory = activeSceneCategory,
        )
        LaunchedEffect(state.isProfessionalMode) {
            if (!state.isProfessionalMode) engineFilmStripOpen = false
        }
        val isProTabActive = activeGlassTab == GlassCameraTab.PRO || isProShootingMode

        val vLightConfig by viewModel.virtualLightingConfig.collectAsState()
        val vLightStudioOpen by viewModel.virtualLightingStudioOpen.collectAsState()
        var showSceneModesSheet by remember { mutableStateOf(false) }
        var showProLabSheet by remember { mutableStateOf(false) }
        var showQuickModelMenu by remember { mutableStateOf(false) }
        val proLabState by com.hinnka.mycamera.camera.ProLabStore.state.collectAsState()
        val lab23State by com.hinnka.mycamera.camera.Lab23Store.state.collectAsState()
        val coachHudState by viewModel.compositionCoach.state.collectAsState()
        val gyroHudState by viewModel.gyroflowLogger.state.collectAsState()
        val remoteHudState by viewModel.remoteShutterServer.state.collectAsState()

        // Close any Rangefinder overlay/sheet before bubbling Back press out of the camera
        BackHandler(enabled = vLightStudioOpen || virtualNdPanelOpen || showQuickModelMenu || moreBentoOpen || showEngineFilmStrip || showSceneModesSheet || showProLabSheet) {
            when {
                showProLabSheet -> showProLabSheet = false
                showSceneModesSheet -> showSceneModesSheet = false
                showQuickModelMenu -> showQuickModelMenu = false
                virtualNdPanelOpen -> virtualNdPanelOpen = false
                vLightStudioOpen -> viewModel.setVirtualLightingStudioOpen(false)
                moreBentoOpen -> moreBentoOpen = false
                showEngineFilmStrip -> engineFilmStripOpen = false
            }
        }

        val cineGuide by viewModel.cinemaFramingGuide.collectAsState()
        val aiDirectorState by com.hinnka.mycamera.camera.AiDirectorStore.state.collectAsState()
        // Purely visual cinema framing guide overlay (zero touch interception)
        com.hinnka.mycamera.ui.camera.CinemaFramingGuideOverlay(
            guide = cineGuide,
            accentColor = GlassAmber,
        )
        // Purely visual AI Director & Pixel "Add Me" ghost overlay (zero touch interception)
        com.hinnka.mycamera.ui.camera.AiDirectorViewfinderOverlay(
            state = aiDirectorState,
            accentColor = GlassAmber,
        )

        // NOTE: Do NOT place a pointerInput overlay over the center viewfinder — it intercepts
        // ACTION_DOWN and blocks tap-to-focus, AF/AE lock, and pinch-to-zoom on CameraPreview.

        // Purely visual horizon level (ZERO pointerInput here so viewfinder tap-to-focus & pinch-zoom work 100%)
        if (showLevelIndicator || horizonLockHudState.enabled) {
            com.hinnka.mycamera.ui.camera.RangefinderViewfinderOverlay(
                aspectBracket = when (state.aspectRatio) {
                    AspectRatio.RATIO_16_9 -> com.hinnka.mycamera.ui.camera.RangefinderAspectBracket.RATIO_16_9
                    AspectRatio.RATIO_3_2 -> com.hinnka.mycamera.ui.camera.RangefinderAspectBracket.RATIO_3_2
                    AspectRatio.XPAN -> com.hinnka.mycamera.ui.camera.RangefinderAspectBracket.XPAN
                    else -> com.hinnka.mycamera.ui.camera.RangefinderAspectBracket.RATIO_4_3
                },
                horizonRollDegrees = Math.toDegrees(horizonLockHudState.rollRadians.toDouble()).toFloat(),
                showHorizonLevel = true,
                accentColor = GlassAmber,
                liveExifText = null,
                focusNormalized = null,
                evOffset = state.exposureCompensation.toFloat(),
                onEvDragDelta = {},
            )
        }

        com.hinnka.mycamera.ui.camera.RangefinderSplitCompareCurtain(
            visible = splitCompareVisible,
            splitFraction = splitFraction,
            accentColor = adaptiveAccent,
            onSplitChange = { splitFraction = it },
        )

        // Click-blocking scrim when the Rendering Engine Film-Strip is open
        if (showEngineFilmStrip && !stealthPureGlass) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(24f)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { engineFilmStripOpen = false },
                    ),
            )
        }

        val proScopeMode by viewModel.proScopeMode.collectAsState()
        val hdrDualState by viewModel.hdrDualExposureController.state.collectAsState()
        val micSummary by viewModel.externalMicSummary.collectAsState()
        val zeroDceOn by viewModel.zeroDceNightEnabled.collectAsState()
        val neuralWbOn by viewModel.neuralWbEnabled.collectAsState()
        val liveDepthBokehOn by viewModel.liveDepthBokehEnabled.collectAsState()
        val autoSceneOn by viewModel.autoSceneEnabled.collectAsState()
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
        val aiRestoreScope = rememberCoroutineScope()
        val restoreToastContext = androidx.compose.ui.platform.LocalContext.current
        val matchLookLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.GetContent()
        ) { uri ->
            if (uri != null) {
                aiRestoreScope.launch {
                    val out = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        viewModel.matchReferencePhotoToCube(uri)
                    }
                    android.widget.Toast.makeText(
                        restoreToastContext,
                        if (out != null) "Saved ${out.name}" else "Color match failed",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
        val aiRestoreLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                aiRestoreScope.launch {
                    val res = viewModel.tiledRestorationRunner.importAndLoad(uri)
                    android.widget.Toast.makeText(
                        restoreToastContext,
                        res.fold(
                            onSuccess = { "AI Restore ready ($it • ${viewModel.tiledRestorationRunner.backendLabel})" },
                            onFailure = { "AI Restore failed: ${it.message}" },
                        ),
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }

        // Layer 3: Frosted Glass Top Toolbar + Contextual Mode Pills + Active Pinned Tools + 19-Engine Picker
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(if (showEngineFilmStrip) 25f else 15f)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.45f),
                            Color.Transparent,
                        )
                    )
                )
                .padding(top = topSafeInset)
                .graphicsLayer { alpha = hudAlpha },
        ) {
            androidx.compose.runtime.CompositionLocalProvider(LocalXProAccent provides adaptiveAccent) {
            GlassTopToolbar(
                activeTab = activeGlassTab,
                state = state,
                activeEngine = rawRenderingEngine,
                engineStripOpen = showEngineFilmStrip,
                ultraHdrEnabled = ultraHdrEnabled,
                moreOpen = moreBentoOpen,
                quickSettingsOpen = activePanel == ActivePanel.SETTINGS,
                onFlashClick = {
                    if (state.captureMode == CaptureMode.VIDEO) onVideoTorchToggle()
                    else viewModel.toggleFlash()
                },
                onHdrToggle = { onUltraHdrToggle(!ultraHdrEnabled) },
                onAspectClick = {
                    val ratios = listOf(
                        AspectRatio.RATIO_4_3,
                        AspectRatio.RATIO_3_2,
                        AspectRatio.RATIO_16_9,
                        AspectRatio.RATIO_1_1,
                        AspectRatio.RATIO_21_9,
                        AspectRatio.XPAN,
                    )
                    val curIdx = ratios.indexOf(state.aspectRatio)
                    val nextIdx = if (curIdx >= 0) (curIdx + 1) % ratios.size else 0
                    onAspectRatioChange(ratios[nextIdx])
                },
                onEnginePillClick = {
                    if (!state.isProfessionalMode) {
                        engineFilmStripOpen = false
                    } else {
                        if (!engineFilmStripOpen) {
                            moreBentoOpen = false
                            viewModel.setVirtualLightingStudioOpen(false)
                        }
                        engineFilmStripOpen = !engineFilmStripOpen
                    }
                },
                onTimerClick = { viewModel.toggleTimer() },
                onVideoResFpsClick = {
                    cycleVideoResolution(state)?.let(viewModel::setVideoResolution)
                },
                onMoreClick = {
                    engineFilmStripOpen = false
                    viewModel.setVirtualLightingStudioOpen(false)
                    onActivePanelChange(ActivePanel.NONE)
                    moreBentoOpen = !moreBentoOpen
                },
                onQuickSettingsClick = {
                    engineFilmStripOpen = false
                    moreBentoOpen = false
                    viewModel.setVirtualLightingStudioOpen(false)
                    onActivePanelChange(
                        if (activePanel == ActivePanel.SETTINGS) ActivePanel.NONE else ActivePanel.SETTINGS
                    )
                },
            )
            }
            GlassContextualSubPills(
                activeTab = activeGlassTab,
                virtualAperture = state.virtualAperture.takeIf { it > 0f } ?: (state.physicalAperture ?: 2.8f),
                lightingEnabled = vLightConfig.enabled,
                lightingLabel = if (vLightConfig.enabled) "Studio light" else "Natural light",
                nightSightActive = rawToneMappingParameters.usePhotonHdr || useJpgMax || zeroDceOn,
                onApertureChange = { ap ->
                    viewModel.setVirtualApertureAuto(false)
                    viewModel.setAperture(ap)
                },
                onLightingClick = { viewModel.setVirtualLightingStudioOpen(true) },
                onNightSightToggle = {
                    com.hinnka.mycamera.camera.UniversalNightModePlanner.setSheetOpen(true)
                },
            )
            val coachSubjectState by viewModel.subjectAwareLightingEngine.state.collectAsState()
            val histSnapshot = viewModel.liveHistogramBins.value
            val coachHint = com.hinnka.mycamera.camera.BestShotBurstPicker.framingHint(
                rollDegrees = Math.toDegrees(horizonLockHudState.rollRadians.toDouble()).toFloat(),
                highlightClip = (histSnapshot?.lastOrNull() ?: 0f) > 0.15f,
                shadowClip = (histSnapshot?.firstOrNull() ?: 0f) > 0.15f,
                hasFace = coachSubjectState.hasSubject,
            )
            if (coachHint != null) {
                Text(
                    text = coachHint,
                    style = com.hinnka.mycamera.ui.theme.RangefinderTypography.TabularTelemetry,
                    color = GlassAmber,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 4.dp)
                        .frostedGlassSurface(RoundedCornerShape(50), highlighted = true)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            com.hinnka.mycamera.ui.camera.RangefinderEngineFilmStrip(
                visible = showEngineFilmStrip,
                activeEngine = rawRenderingEngine,
                accentColor = GlassAmber,
                previewThumbnail = viewModel.previewThumbnail,
                onSelectEngine = { engine ->
                    viewModel.setRawColorEngine(engine)
                    engineFilmStripOpen = false
                },
            )
            val ufxPillState by com.hinnka.mycamera.utils.UniversalEngineFxStore.state.collectAsState()
            val pinnedTools = buildList {
                add(
                    com.hinnka.mycamera.ui.camera.PinnedToolPill(
                        id = "subject_boost",
                        label = "Subject+",
                        valueText = if (ufxPillState.subjectDetailBoost) "ON" else "OFF",
                        onCycle = {
                            com.hinnka.mycamera.utils.UniversalEngineFxStore.update {
                                it.copy(subjectDetailBoost = !it.subjectDetailBoost)
                            }
                        },
                        onDismiss = {
                            com.hinnka.mycamera.utils.UniversalEngineFxStore.update {
                                it.copy(subjectDetailBoost = false)
                            }
                        },
                    )
                )
                if (vLightConfig.enabled) {
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "lighting",
                            label = "Lighting",
                            valueText = "Studio",
                            onCycle = { viewModel.setVirtualLightingStudioOpen(true) },
                            onDismiss = { viewModel.updateVirtualLighting(vLightConfig.copy(enabled = false)) },
                        )
                    )
                }
                if (focusPeakingOn) {
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "peaking",
                            label = "Peaking",
                            valueText = "ON",
                            onCycle = { viewModel.setFocusPeakingEnabled(false, adaptiveAccent) },
                            onDismiss = { viewModel.setFocusPeakingEnabled(false, adaptiveAccent) },
                        )
                    )
                }
                if (expPriority != com.hinnka.mycamera.camera.ProExposurePriority.MANUAL) {
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "priority",
                            label = "Priority",
                            valueText = expPriority.label,
                            onCycle = { viewModel.cycleProExposurePriority() },
                            onDismiss = {
                                while (viewModel.proExposurePriority.value != com.hinnka.mycamera.camera.ProExposurePriority.MANUAL) {
                                    viewModel.cycleProExposurePriority()
                                }
                            },
                        )
                    )
                }
                if (macroHudState.enabled) {
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "macro",
                            label = "Macro",
                            valueText = macroHudState.preset.label,
                            onCycle = {
                                val all = com.hinnka.mycamera.camera.MacroPreset.entries
                                viewModel.setMacroPreset(all[(macroHudState.preset.ordinal + 1) % all.size])
                            },
                            onDismiss = { viewModel.setMacroModeEnabled(false) },
                        )
                    )
                }
                if (prefsSnapshot.virtualNdStop != com.hinnka.mycamera.camera.VirtualNdStop.OFF) {
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "nd",
                            label = "ND",
                            valueText = prefsSnapshot.virtualNdStop.label,
                            onCycle = { viewModel.setVirtualNdStop(prefsSnapshot.virtualNdStop.next()) },
                            onDismiss = { viewModel.setVirtualNdStop(com.hinnka.mycamera.camera.VirtualNdStop.OFF) },
                        )
                    )
                }
                if (vintageBokehProfile != com.hinnka.mycamera.lut.OpticalBokehProfile.OFF) {
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "bokeh",
                            label = "Bokeh",
                            valueText = vintageBokehProfile.label,
                            onCycle = { viewModel.cycleVintageBokehProfile() },
                            onDismiss = {
                                while (viewModel.vintageBokehProfile.value != com.hinnka.mycamera.lut.OpticalBokehProfile.OFF) {
                                    viewModel.cycleVintageBokehProfile()
                                }
                            },
                        )
                    )
                }
                if (smartFrameStyle != com.hinnka.mycamera.frame.SmartExifFrameStyle.OFF) {
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "frame",
                            label = "Frame",
                            valueText = smartFrameStyle.label,
                            onCycle = { viewModel.cycleSmartExifFrameStyle() },
                            onDismiss = {
                                while (viewModel.smartExifFrameStyle.value != com.hinnka.mycamera.frame.SmartExifFrameStyle.OFF) {
                                    viewModel.cycleSmartExifFrameStyle()
                                }
                            },
                        )
                    )
                }
                if (autoUprightOn) {
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "upright",
                            label = "Upright",
                            valueText = "ON",
                            onCycle = { viewModel.toggleAutoHorizonUpright() },
                            onDismiss = { viewModel.toggleAutoHorizonUpright() },
                        )
                    )
                }
                if (liveCompState.isActive) {
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "livecomp",
                            label = "Live Comp",
                            valueText = "REC",
                            onCycle = { viewModel.liveCompositeCapture.stop() },
                            onDismiss = { viewModel.liveCompositeCapture.stop() },
                        )
                    )
                }
                if (multiExpState.enabled) {
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "multiexp",
                            label = "Multi-Exp",
                            valueText = multiExpState.blendMode.label,
                            onCycle = { viewModel.multiExposureCapture.setBlendMode(multiExpState.blendMode.next()) },
                            onDismiss = { viewModel.multiExposureCapture.setEnabled(false) },
                        )
                    )
                }
                if (astroConfig.redNightUi) {
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "rednight",
                            label = "Red Night",
                            valueText = "ON",
                            onCycle = { viewModel.nightSightPipeline.updateAstroConfig { it.copy(redNightUi = false) } },
                            onDismiss = { viewModel.nightSightPipeline.updateAstroConfig { it.copy(redNightUi = false) } },
                        )
                    )
                }
                if (teleprompterHudState.visible) {
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "teleprompter",
                            label = "Script",
                            valueText = if (teleprompterHudState.isPlaying) "PLAY" else "PAUSE",
                            onCycle = { viewModel.updateTeleprompter { it.copy(isPlaying = !it.isPlaying) } },
                            onDismiss = { viewModel.updateTeleprompter { it.copy(visible = false, isPlaying = false) } },
                        )
                    )
                }
                if (hdrDualState.enabled) {
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "hdrbracket",
                            label = "HDR+",
                            valueText = "Bracket",
                            onCycle = { viewModel.hdrDualExposureController.toggle() },
                            onDismiss = { viewModel.hdrDualExposureController.toggle() },
                        )
                    )
                }
                if (liveDepthBokehOn) {
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "depthbokeh",
                            label = "Depth Bokeh",
                            valueText = "ON",
                            onCycle = { viewModel.cycleVintageBokehProfile() },
                            onDismiss = { viewModel.toggleLiveDepthBokeh() },
                        )
                    )
                }
                if (lensCorrCfg.enabled) {
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "lenscorr",
                            label = "Lens Corr",
                            valueText = "ON",
                            onCycle = { viewModel.toggleLensOpticalCorrection() },
                            onDismiss = { viewModel.toggleLensOpticalCorrection() },
                        )
                    )
                }
                if (zeroDceOn) {
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "zerodce",
                            label = "Zero-DCE",
                            valueText = "ON",
                            onCycle = { viewModel.toggleZeroDceNight() },
                            onDismiss = { viewModel.toggleZeroDceNight() },
                        )
                    )
                }
                if (neuralWbOn) {
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "neuralwb",
                            label = "Neural AWB",
                            valueText = "ON",
                            onCycle = { viewModel.toggleNeuralWb() },
                            onDismiss = { viewModel.toggleNeuralWb() },
                        )
                    )
                }
                if (aebState.mode != com.hinnka.mycamera.camera.AebMode.OFF) {
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "aeb",
                            label = "AEB",
                            valueText = if (aebState.isRunning) "${aebState.currentShot}/${aebState.totalShots}" else aebState.mode.label,
                            onCycle = { viewModel.runAebBurst() },
                            onDismiss = { viewModel.aebCaptureController.setMode(com.hinnka.mycamera.camera.AebMode.OFF) },
                        )
                    )
                }
                if (prefsSnapshot.clippingBlinkiesEnabled) {
                    val histSnapshot = viewModel.liveHistogramBins.value
                    val hiClip = (histSnapshot?.lastOrNull() ?: 0f) > 0.12f
                    val loClip = (histSnapshot?.firstOrNull() ?: 0f) > 0.12f
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "blinkies",
                            label = "Clip",
                            valueText = when {
                                hiClip && loClip -> "HI+LO"
                                hiClip -> "HIGH"
                                loClip -> "LOW"
                                else -> "SAFE"
                            },
                            onCycle = { viewModel.toggleClippingBlinkies() },
                            onDismiss = { viewModel.toggleClippingBlinkies() },
                        )
                    )
                }
                if (zoomRampState.enabled) {
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "zoomramp",
                            label = "Ramp",
                            valueText = if (zoomRampState.isRunning) "LIVE" else zoomRampState.duration.label,
                            onCycle = { viewModel.triggerZoomRamp() },
                            onDismiss = { viewModel.zoomRampController.setEnabled(false) },
                        )
                    )
                }
                if (rackFocusState.enabled) {
                    val rfVal = when {
                        rackFocusState.isPulling -> "PULL"
                        rackFocusState.pointA == null -> "Set A"
                        rackFocusState.pointB == null -> "Set B"
                        rackFocusState.atPointB -> "B→A"
                        else -> "A→B"
                    }
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "rackfocus",
                            label = "Focus",
                            valueText = rfVal,
                            onCycle = { viewModel.triggerRackFocusPull() },
                            onDismiss = { viewModel.rackFocusController.reset() },
                        )
                    )
                }
                if (cineGuide != com.hinnka.mycamera.camera.CinemaFramingGuide.OFF) {
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "cineguide",
                            label = "Guide",
                            valueText = cineGuide.label,
                            onCycle = { viewModel.cycleCinemaFramingGuide() },
                            onDismiss = { viewModel.setCinemaFramingGuide(com.hinnka.mycamera.camera.CinemaFramingGuide.OFF) },
                        )
                    )
                }
                if (prefsSnapshot.autoAiZoomUpscaleEnabled) {
                    val activeZoom = viewModel.zoomRatioByMain
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "zoomsr",
                            label = "Zoom SR",
                            valueText = if (activeZoom >= 3.0f) "ACTIVE" else ">3×",
                            onCycle = {
                                viewModel.userPreferencesRepository.updateAsync {
                                    autoAiZoomUpscaleEnabled = !autoAiZoomUpscaleEnabled
                                }
                            },
                            onDismiss = {
                                viewModel.userPreferencesRepository.updateAsync {
                                    autoAiZoomUpscaleEnabled = false
                                }
                            },
                        )
                    )
                }
                if (astroStackMode != com.hinnka.mycamera.raw.AstroStackAndMtfProcessor.StackMode.STAR_MEAN_CLIP) {
                    add(
                        com.hinnka.mycamera.ui.camera.PinnedToolPill(
                            id = "astromode",
                            label = "Astro",
                            valueText = astroStackMode.label,
                            onCycle = { viewModel.cycleAstroStackMode() },
                            onDismiss = {
                                while (viewModel.astroStackMode.value != com.hinnka.mycamera.raw.AstroStackAndMtfProcessor.StackMode.STAR_MEAN_CLIP) {
                                    viewModel.cycleAstroStackMode()
                                }
                            },
                        )
                    )
                }
            }
            if (!showEngineFilmStrip) {
                com.hinnka.mycamera.ui.camera.RangefinderActiveToolsBar(
                    tools = pinnedTools,
                    accentColor = GlassAmber,
                )
            }
        }

        val isHistogramActive = showHistogram || proScopeMode != com.hinnka.mycamera.ui.camera.ProScopeMode.OFF
        val toggleHistogram: (Boolean) -> Unit = { enabled ->
            onHistogramChange(enabled)
            viewModel.setProScopeMode(
                if (enabled) com.hinnka.mycamera.ui.camera.ProScopeMode.LUMA_HIST
                else com.hinnka.mycamera.ui.camera.ProScopeMode.OFF
            )
        }
        if ((isProTabActive || isVideoMode || isHistogramActive) && !stealthPureGlass) {
            IsolatedProSideRailHost(
                viewModel = viewModel,
                focusPeakingActive = focusPeakingOn,
                lightingActive = vLightConfig.enabled,
                histogramActive = isHistogramActive,
                onLightingClick = { viewModel.setVirtualLightingStudioOpen(true) },
                onFocusPeakingClick = { viewModel.setFocusPeakingEnabled(!focusPeakingOn, adaptiveAccent) },
                onHistogramClick = { toggleHistogram(!isHistogramActive) },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(18f)
                    .padding(top = topSafeInset + 56.dp),
            )
        }

        val subjectState by viewModel.subjectAwareLightingEngine.state.collectAsState()
        val focusBracketState by viewModel.focusBracketState.collectAsState()
        val intervalCaptureState by viewModel.intervalCaptureState.collectAsState()
        var showFocusBracketDialog by remember { mutableStateOf(false) }
        var showIntervalDialog by remember { mutableStateOf(false) }
        var showAiModelCatalog by remember { mutableStateOf(false) }
        val showPortraitStudioSheet by viewModel.portraitStudioOpen.collectAsState()
        val quickModelMenuRequested by viewModel.quickModelMenuOpen.collectAsState()
        val activeSoulProfileId by viewModel.activeSoulProfileId.collectAsState()
        val keepManualEngineOnModeSwitch by viewModel.keepManualEngineOnModeSwitch.collectAsState()
        var depthImportUri by remember { mutableStateOf<android.net.Uri?>(null) }
        val depthImportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) depthImportUri = uri
        }
        val contextForToast = androidx.compose.ui.platform.LocalContext.current

        com.hinnka.mycamera.ui.camera.FeaturesHubAndProAssistLayer(
            viewModel = viewModel,
            accentColor = adaptiveAccent,
            showPill = !stealthPureGlass && !showProLabSheet && !vLightStudioOpen && !moreBentoOpen && !showSceneModesSheet && !virtualNdPanelOpen && !showQuickModelMenu,
            modifier = Modifier.fillMaxSize().zIndex(45f),
        )

        if (vLightStudioOpen && !stealthPureGlass) {
            val proLabStateForLight by com.hinnka.mycamera.camera.ProLabStore.state.collectAsState()
            // Compact floating right-side Virtual Reflector card (keeps live viewfinder clear!)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(30f),
            ) {
                com.hinnka.mycamera.ui.camera.VirtualLightingStudioPanel(
                    config = vLightConfig,
                    accentColor = adaptiveAccent,
                    autoSubjectLightEnabled = subjectState.autoSubjectLightEnabled,
                    onAutoSubjectLightToggle = viewModel::setAutoSubjectLightEnabled,
                    depthGuidedEnabled = proLabStateForLight.universalDepthEnabled,
                    onDepthGuidedToggle = { enabled ->
                        if (enabled != com.hinnka.mycamera.camera.ProLabStore.state.value.universalDepthEnabled) {
                            viewModel.toggleUniversalDepthModel()
                        }
                    },
                    onConfigChange = viewModel::updateVirtualLighting,
                    onSelectPreset = viewModel::selectVirtualLightingPreset,
                    onClose = { viewModel.setVirtualLightingStudioOpen(false) },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 10.dp, bottom = 12.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                )
            }
        }

        if (virtualNdPanelOpen && !stealthPureGlass && !vLightStudioOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(29f),
            ) {
                com.hinnka.mycamera.ui.camera.VirtualNdSidePanel(
                    currentStop = prefsSnapshot.virtualNdStop,
                    accumulationState = ndAccumState,
                    accentColor = adaptiveAccent,
                    onSelectStop = viewModel::setVirtualNdStop,
                    onClose = { virtualNdPanelOpen = false },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 10.dp, bottom = 12.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                )
            }
        }

        // Layer 4: Coordinated Bottom M3 Control Deck
        val filterSelector: @Composable (Boolean) -> Unit = { showOptions ->
            val allPresets by viewModel.allPresets.collectAsState()
            val selectablePresets = remember(allPresets, state.isProfessionalMode) {
                allPresets.filter { it.isAvailableInMode(state.isProfessionalMode) }
            }
            val defaultPresetName = stringResource(R.string.preset_new_preset_default)
            val isVideoLog = isVideoMode && state.videoConfig.logProfile.isEnabled
            var displayedThumbnails by remember(state.currentCameraId, state.captureMode, state.isRawCaptureEnabled) {
                mutableStateOf<Pair<Bitmap?, PresetThumbnailInput?>>(null to null)
            }
            val thumbnails = if (filterPanelExpanded) {
                viewModel.previewThumbnail to viewModel.presetThumbnailInput
            } else displayedThumbnails
            if (filterPanelExpanded) SideEffect { displayedThumbnails = thumbnails }

            M3LookPanel(
                availableLuts = viewModel.selectableLutList,
                currentLutId = currentLutId,
                thumbnail = thumbnails.first,
                presetThumbnailInput = thumbnails.second,
                onLutSelected = {
                    onDiscardTransientLookEdits()
                    viewModel.setLut(it)
                },
                allPresets = selectablePresets,
                presetModeEnabled = !isVideoLog,
                activePresetId = activePresetId,
                activePresetModified = activePresetModified,
                presetLookActive = presetLookSelected,
                selectedMode = if (isVideoLog) LutSelectorMode.Style else lutSelectorMode,
                onModeSelected = { viewModel.setLutSelectorMode(it) },
                availableFrames = viewModel.availableFrameList,
                currentFrameId = viewModel.currentFrameId,
                onFrameSelected = if (isVideoLog) null else viewModel::setFrame,
                onFrameManagementClick = {
                    onActivePanelChange(ActivePanel.NONE)
                    onFrameManagementClick()
                },
                onPresetSelected = onPresetSelected,
                onCreatePresetClick = {
                    onActivePanelChange(ActivePanel.NONE)
                    viewModel.prepareCurrentSettingsPresetDraft(defaultPresetName)
                    onPresetEditClick(null)
                },
                onEditPreset = { presetId ->
                    onActivePanelChange(ActivePanel.NONE)
                    onPresetEditClick(presetId)
                },
                onPresetManagementClick = {
                    onActivePanelChange(ActivePanel.NONE)
                    onPresetManagementClick()
                },
                onEditClick = if (canEditCurrentLut) {
                    { onActivePanelChange(ActivePanel.EDIT) }
                } else null,
                onManageClick = { lutId ->
                    onActivePanelChange(ActivePanel.NONE)
                    onFilterManagementClick(lutId)
                },
                categoryOrder = categoryOrder,
                headerContent = if (isVideoLog) {
                    {
                        VideoLogLutModeSelector(
                            mode = state.videoConfig.logLutMode,
                            enabled = !state.videoRecordingState.isRecording &&
                                !state.videoRecordingState.isProcessing,
                            onModeSelected = viewModel::setVideoLogLutMode
                        )
                    }
                } else null,
                showExpandedOptions = showOptions,
                scrollCaption = filterPanelVisible,
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) { detectTapGestures { } }
            )
        }

        // Layer 4: Immersive Frosted-Glass Bottom Control Zone
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.45f),
                            Color.Black.copy(alpha = 0.78f),
                        )
                    )
                )
                .padding(top = 18.dp, bottom = 10.dp)
                .graphicsLayer { alpha = hudAlpha },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Precision Ruler Card above Pro Parameter Deck when tuning ISO/S/WB/EV/AF
            AnimatedVisibility(
                visible = isProTabActive && showParameterRuler && activePanel == ActivePanel.NONE,
                enter = expandVertically(
                    animationSpec = M3Motion.enterVertical(),
                    expandFrom = Alignment.Bottom
                ) + fadeIn(M3Motion.fastEffects()),
                exit = shrinkVertically(
                    animationSpec = M3Motion.exitVertical(),
                    shrinkTowards = Alignment.Bottom
                ) + fadeOut(M3Motion.fastEffects())
            ) {
                key(state.currentCameraId) {
                    val parameter = selectedParameter
                    val cameraId = state.currentCameraId
                    val whiteBalanceSelected = parameter == CameraParameter.WHITE_BALANCE
                    val isWhiteBalanceAuto = state.awbMode == CameraMetadata.CONTROL_AWB_MODE_AUTO
                    val whiteBalanceCurrentValue = if (isWhiteBalanceAuto) {
                        state.actualAwbTemperature?.toFloat() ?: 0f
                    } else {
                        state.awbTemperature.toFloat()
                    }
                    val apertureValue = state.requestedPhysicalAperture
                        ?: state.physicalAperture
                        ?: state.availableApertures.firstOrNull() ?: 0f
                    val apertureSelected = parameter == CameraParameter.APERTURE
                    val evRange = state.getExposureCompensationRange()
                    val evStep = state.getExposureCompensationStep()

                    M3ParameterRulerCard(
                        parameter = parameter,
                        currentValue = when (parameter) {
                            CameraParameter.EXPOSURE_COMPENSATION -> state.exposureCompensation * evStep
                            CameraParameter.SHUTTER_SPEED -> state.shutterSpeed.toFloat()
                            CameraParameter.APERTURE -> apertureValue
                            CameraParameter.ISO -> state.iso.toFloat()
                            CameraParameter.FOCUS -> state.focusDistance
                            CameraParameter.WHITE_BALANCE -> whiteBalanceCurrentValue
                        },
                        minValue = when (parameter) {
                            CameraParameter.EXPOSURE_COMPENSATION -> evRange.lower * evStep
                            CameraParameter.SHUTTER_SPEED -> state.getManualShutterSpeedRange().lower.toFloat()
                            CameraParameter.APERTURE -> state.availableApertures.firstOrNull() ?: apertureValue
                            CameraParameter.ISO -> state.getIsoRange().lower.toFloat()
                            CameraParameter.FOCUS -> 0f
                            CameraParameter.WHITE_BALANCE -> state.awbTemperatureMin.toFloat()
                        },
                        maxValue = when (parameter) {
                            CameraParameter.EXPOSURE_COMPENSATION -> evRange.upper * evStep
                            CameraParameter.SHUTTER_SPEED -> state.getManualShutterSpeedRange().upper.toFloat()
                            CameraParameter.APERTURE -> state.availableApertures.lastOrNull() ?: apertureValue
                            CameraParameter.ISO -> state.getIsoRange().upper.toFloat()
                            CameraParameter.FOCUS -> state.minimumFocusDistance
                            CameraParameter.WHITE_BALANCE -> state.awbTemperatureMax.toFloat()
                        },
                        isAdjustable = showParameterRuler && when (parameter) {
                            CameraParameter.EXPOSURE_COMPENSATION -> state.isAutoExposure && evRange.lower < evRange.upper
                            CameraParameter.SHUTTER_SPEED, CameraParameter.ISO -> true
                            CameraParameter.APERTURE -> state.isApertureAdjustable
                            CameraParameter.FOCUS -> state.minimumFocusDistance > 0f
                            CameraParameter.WHITE_BALANCE -> state.canAdjustWhiteBalance
                        },
                        isAutoMode = when (parameter) {
                            CameraParameter.SHUTTER_SPEED -> state.isShutterSpeedAuto
                            CameraParameter.APERTURE -> state.isApertureAuto
                            CameraParameter.ISO -> state.isIsoAuto
                            CameraParameter.FOCUS -> state.isAutoFocus
                            CameraParameter.WHITE_BALANCE -> isWhiteBalanceAuto
                            CameraParameter.EXPOSURE_COMPENSATION -> false
                        },
                        showAutoButton = parameter != CameraParameter.EXPOSURE_COMPENSATION &&
                            (!whiteBalanceSelected || state.canAdjustWhiteBalance),
                        showScale = !whiteBalanceSelected || state.canAdjustWhiteBalance,
                        isAutoModeToggleEnabled = when (parameter) {
                            CameraParameter.FOCUS -> state.minimumFocusDistance > 0f
                            CameraParameter.APERTURE -> state.isApertureAdjustable
                            else -> true
                        },
                        valueStep = evStep,
                        discreteValues = state.availableApertures.takeIf { apertureSelected },
                        resetValue = parameter.defaultResetValue(),
                        showHyperfocalButton = parameter == CameraParameter.FOCUS && state.minimumFocusDistance > 0f,
                        hyperfocalEnabled = state.isHyperfocalFocusEnabled,
                        hyperfocalDistanceMeters = state.hyperfocalDistanceMeters,
                        onHyperfocalToggle = { enabled -> viewModel.setHyperfocalFocusEnabled(enabled) },
                        onValueChange = onValueChange@{ value ->
                            if (!showParameterRuler || parameter != selectedParameter || cameraId != state.currentCameraId) {
                                return@onValueChange
                            }
                            when (parameter) {
                                CameraParameter.EXPOSURE_COMPENSATION -> viewModel.setExposureCompensation((value / evStep).roundToInt())
                                CameraParameter.SHUTTER_SPEED -> viewModel.setShutterSpeed(value.toLong())
                                CameraParameter.APERTURE -> viewModel.setPhysicalAperture(value)
                                CameraParameter.ISO -> viewModel.setIso(value.toInt())
                                CameraParameter.FOCUS -> viewModel.setFocusDistance(value)
                                CameraParameter.WHITE_BALANCE -> viewModel.setAwbTemperature(value.toInt())
                            }
                        },
                        onAutoModeToggle = {
                            when (parameter) {
                                CameraParameter.SHUTTER_SPEED -> viewModel.setShutterSpeedAuto(!state.isShutterSpeedAuto)
                                CameraParameter.APERTURE -> viewModel.setPhysicalApertureAuto(!state.isApertureAuto)
                                CameraParameter.ISO -> viewModel.setIsoAuto(!state.isIsoAuto)
                                CameraParameter.WHITE_BALANCE -> {
                                    if (showParameterRuler && selectedParameter == parameter && cameraId == state.currentCameraId) {
                                        viewModel.setAwbMode(CameraMetadata.CONTROL_AWB_MODE_AUTO)
                                    }
                                }
                                CameraParameter.FOCUS -> viewModel.setAutoFocus(!state.isAutoFocus)
                                else -> {}
                            }
                        },
                        horizontalInset = floatingControlInset,
                        modifier = Modifier
                            .padding(bottom = 8.dp)
                            .onGloballyPositioned { coordinates ->
                                onParameterRulerBoundsChanged(coordinates.boundsInRoot())
                            }
                    )
                }
            }

            // Zoom Pill Capsule (0.5x | (1x) | 2x | 5x)
            androidx.compose.runtime.CompositionLocalProvider(LocalXProAccent provides adaptiveAccent) {
            if (!isXpan && activePanel != ActivePanel.FILTERS) {
                GlassZoomCapsule(
                    viewModel = viewModel,
                    zoomRatio = viewModel.zoomRatioByMain,
                    availableCameras = state.availableCameras,
                    currentCameraId = state.getCurrentCameraInfo()?.cameraId ?: "0",
                    onZoomStopClick = onZoomStopClick,
                    onLensSwitch = onLensSwitch,
                    onBoundsChanged = { onZoomBarBoundsChanged(it) },
                    modifier = Modifier.padding(bottom = if (isProTabActive) 10.dp else 6.dp),
                )
            } else {
                SideEffect { onZoomBarBoundsChanged(null) }
            }

            // Frosted Glass Pro Telemetry Bar (ISO | S | WB | EV | AF) when in Pro Tab
            if (isProTabActive && activePanel != ActivePanel.FILTERS) {
                GlassProParameterDeck(
                    state = state,
                    selectedParameter = selectedParameter.takeIf { showParameterRuler },
                    onParameterClick = onParameterClick,
                    onWhiteBalanceLongClick = onWhiteBalanceLongClick,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }

            // Floating Glass Strip (Night • Video • Photo • Portrait • Pro | Modes • Pro Lab)
            GlassModeStrip(
                activeTab = activeGlassTab,
                enabled = modeSwitchEnabled,
                modesOpen = showSceneModesSheet,
                proLabOpen = showProLabSheet,
                onModesClick = {
                    onCloseParameterRuler()
                    moreBentoOpen = false
                    showProLabSheet = false
                    showQuickModelMenu = false
                    showSceneModesSheet = !showSceneModesSheet
                },
                onProLabClick = {
                    onCloseParameterRuler()
                    moreBentoOpen = false
                    showSceneModesSheet = false
                    showQuickModelMenu = false
                    showProLabSheet = !showProLabSheet
                },
                onSelectTab = { nextTab ->
                    onCloseParameterRuler()
                    activeGlassTab = nextTab
                    viewModel.applyModeAutoPreset(nextTab.name)
                    when (nextTab) {
                        GlassCameraTab.NIGHT -> {
                            onCaptureModeSelected(CameraShootingMode.PHOTO)
                            onRawToneMappingParametersChange(rawToneMappingParameters.copy(usePhotonHdr = true))
                            viewModel.setUseJpgMax(true)
                        }
                        GlassCameraTab.VIDEO -> {
                            onCaptureModeSelected(CameraShootingMode.VIDEO)
                        }
                        GlassCameraTab.PHOTO -> {
                            onCaptureModeSelected(CameraShootingMode.PHOTO)
                            viewModel.setVirtualApertureAuto(true)
                        }
                        GlassCameraTab.PORTRAIT -> {
                            if (CaptureMode.PORTRAIT.isAvailable) {
                                onCaptureModeSelected(CameraShootingMode.PORTRAIT)
                            } else {
                                onCaptureModeSelected(CameraShootingMode.PHOTO)
                                viewModel.setVirtualApertureAuto(false)
                                viewModel.setAperture(2.8f)
                            }
                        }
                        GlassCameraTab.PRO -> {
                            if (state.isRawSupported) {
                                onCaptureModeSelected(CameraShootingMode.PROFESSIONAL)
                            } else {
                                onCaptureModeSelected(CameraShootingMode.PHOTO)
                            }
                        }
                    }
                },
            )

            // Framed Gallery Thumbnail + Iconic Hollow White Ring Shutter + Looks & Camera Flip
            GlassShutterDock(
                activeTab = activeGlassTab,
                state = state,
                viewModel = viewModel,
                galleryViewModel = galleryViewModel,
                latestPhoto = latestPhoto,
                canSwitchCamera = canSwitchCamera,
                isFilterPanelOpen = activePanel == ActivePanel.FILTERS,
                hasActiveLook = (!currentLutId.isNullOrBlank() && currentLutId != "standard") || presetLookSelected,
                allowLongPressBurst = state.captureMode.isPhoto && !useMultipleExposure && !state.ultraHighResolutionEnabled,
                onCaptureTap = onCaptureTap,
                onGalleryClick = onGalleryClick,
                onFilterClick = {
                    if (activePanel == ActivePanel.FILTERS) {
                        onActivePanelChange(ActivePanel.NONE)
                    } else {
                        onCloseParameterRuler()
                        onActivePanelChange(ActivePanel.FILTERS)
                    }
                },
                onSwitchCamera = onSwitchCamera,
                onGalleryThumbnailBoundsChanged = onGalleryThumbnailBoundsChanged,
            )
            }
        }

        // Frosted Modal Sheet for LUTs / Presets / Frames when Looks button is tapped
        if (activePanel == ActivePanel.FILTERS) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(28f)
                    .background(Color.Black.copy(alpha = 0.48f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onActivePanelChange(ActivePanel.NONE) },
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                        .background(Color(0xF2121212))
                        .border(1.dp, GlassHairline, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                        .padding(vertical = 10.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    filterSelector(true)
                }
            }
        }

        // Layer 4b: Non-Pro Mode Material 3 Controls Sheet (defaults to EV, switches to Tv/Av/ISO/AF/AWB)
        M3CameraControlsSheet(
            visible = !isProTabActive && showControlsSheet,
            state = state,
            viewModel = viewModel,
            selectedParameter = controlsSheetParameter,
            onSelectParameter = { controlsSheetParameter = it },
            onMeteringModeChange = onMeteringModeChange,
            onDismiss = { showControlsSheet = false },
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        val cinemaMonitorState by viewModel.cinemaMonitoringState.collectAsState()
        val teleprompterState by viewModel.teleprompterState.collectAsState()
        val audioState by viewModel.audioConsoleController.state.collectAsState()
        if (cinemaMonitorState.vectorscopeEnabled) {
            com.hinnka.mycamera.video.VideoVectorscopeOverlay(
                onClose = { viewModel.updateCinemaMonitoring { it.copy(vectorscopeEnabled = false) } },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .zIndex(20f)
                    .padding(top = 84.dp, end = 16.dp),
            )
        }
        if (cinemaMonitorState.waveformEnabled) {
            val videoTel by com.hinnka.mycamera.video.VideoRecorder.liveTelemetry.collectAsState()
            // Live luminance IRE column readback from previewThumbnail (zero GL stall)
            LaunchedEffect(cinemaMonitorState.waveformEnabled, viewModel.previewThumbnail) {
                val bmp = viewModel.previewThumbnail
                if (bmp != null && !bmp.isRecycled && bmp.width >= 24 && bmp.height >= 4) {
                    val bins = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                        val n = 24
                        val stepX = (bmp.width / n).coerceAtLeast(1)
                        val stepY = (bmp.height / 12).coerceAtLeast(1)
                        List(n) { col ->
                            val x = (col * stepX).coerceIn(0, bmp.width - 1)
                            var sum = 0f
                            var count = 0
                            var y = 0
                            while (y < bmp.height) {
                                val px = bmp.getPixel(x, y)
                                val r = (px shr 16) and 0xFF
                                val g = (px shr 8) and 0xFF
                                val b = px and 0xFF
                                sum += (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f
                                count += 1
                                y += stepY
                            }
                            if (count > 0) (sum / count).coerceIn(0f, 1f) else 0f
                        }
                    }
                    com.hinnka.mycamera.video.VideoRecorder.updateWaveformColumns(bins)
                }
            }
            com.hinnka.mycamera.video.VideoWaveformOverlay(
                columns = videoTel.waveformColumns,
                onClose = { viewModel.updateCinemaMonitoring { it.copy(waveformEnabled = false) } },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .zIndex(20f)
                    .padding(top = if (cinemaMonitorState.vectorscopeEnabled) 188.dp else 84.dp, end = 16.dp),
            )
        }
        // #5 Social Safe-Area & Action-Safe Guide overlay
        if (cinemaMonitorState.safeGuide != com.hinnka.mycamera.video.SocialSafeGuide.OFF) {
            com.hinnka.mycamera.video.SocialSafeGuideOverlay(
                guide = cinemaMonitorState.safeGuide,
                modifier = Modifier.fillMaxSize().zIndex(6f),
            )
        }
        // #8 Auto-Stop Recording Timer
        val autoStopSec by viewModel.videoAutoStopSeconds.collectAsState()
        LaunchedEffect(state.videoRecordingState.isRecording, state.videoRecordingState.elapsedMs, autoStopSec) {
            if (state.videoRecordingState.isRecording && autoStopSec > 0 && state.videoRecordingState.elapsedMs >= autoStopSec * 1000L) {
                viewModel.stopVideoRecording()
            }
        }
        // #9 Video Orientation Lock
        val orientLock by viewModel.videoOrientationLock.collectAsState()
        val hostActivity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
        LaunchedEffect(state.captureMode, orientLock) {
            if (hostActivity != null) {
                hostActivity.requestedOrientation = if (state.captureMode == CaptureMode.VIDEO) {
                    when (orientLock) {
                        "PORTRAIT" -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        "LANDSCAPE" -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                        else -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    }
                } else {
                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
            }
        }
        // #1 Smooth Dolly-Zoom / Zoom Ramp HUD pill in Video mode
        if (state.captureMode == CaptureMode.VIDEO && zoomRampState.enabled) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(21f)
                    .padding(bottom = if (rackFocusState.enabled) 216.dp else 176.dp)
                    .background(Color.Black.copy(alpha = 0.68f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "RAMP ${zoomRampState.duration.label}",
                    color = Color(0xFFD4D4D8),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { viewModel.zoomRampController.cycleDuration() },
                )
                Text(
                    text = if (zoomRampState.isRunning) "STOP" else "ZOOM",
                    color = Color.Black,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(adaptiveAccent, RoundedCornerShape(10.dp))
                        .clickable { viewModel.triggerZoomRamp() }
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
        }
        // #2 Pause/Resume, #3 Photo Snap While Recording, #4 Stealth Screen Dimmer
        var videoScreenDimmed by remember { mutableStateOf(false) }
        if (state.captureMode == CaptureMode.VIDEO && state.videoRecordingState.isRecording) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(21f)
                    .padding(bottom = 132.dp)
                    .background(Color.Black.copy(alpha = 0.68f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (state.videoRecordingState.isPaused) "RESUME" else "PAUSE",
                    color = if (state.videoRecordingState.isPaused) adaptiveAccent else Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable {
                        if (state.videoRecordingState.isPaused) viewModel.resumeVideoRecording()
                        else viewModel.pauseVideoRecording()
                    },
                )
                Text(
                    text = "SNAP",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { viewModel.snapPhotoWhileRecording() },
                )
                Text(
                    text = if (videoScreenDimmed) "WAKE" else "DIM",
                    color = Color(0xFFD4D4D8),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { videoScreenDimmed = !videoScreenDimmed },
                )
            }
        } else if (videoScreenDimmed) {
            videoScreenDimmed = false
        }
        if (videoScreenDimmed && state.videoRecordingState.isRecording) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(50f)
                    .background(Color.Black.copy(alpha = 0.85f))
                    .clickable { videoScreenDimmed = false },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "REC DIMMED • Tap to wake",
                    color = Color.White.copy(alpha = 0.45f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        // #3 Focus Pull (Rack Focus) floating A/B HUD pill in Video mode
        if (state.captureMode == CaptureMode.VIDEO && rackFocusState.enabled) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(21f)
                    .padding(bottom = 176.dp)
                    .background(Color.Black.copy(alpha = 0.68f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (rackFocusState.pointA != null) "A✓" else "SET A",
                    color = if (!rackFocusState.atPointB && rackFocusState.pointA != null) adaptiveAccent else Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { viewModel.rackFocusController.setPointA(state.focusDistance) },
                )
                Text(
                    text = if (rackFocusState.pointB != null) "B✓" else "SET B",
                    color = if (rackFocusState.atPointB && rackFocusState.pointB != null) adaptiveAccent else Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { viewModel.rackFocusController.setPointB(state.focusDistance) },
                )
                Text(
                    text = rackFocusState.duration.label,
                    color = Color(0xFFD4D4D8),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { viewModel.rackFocusController.cycleDuration() },
                )
                Text(
                    text = if (rackFocusState.isPulling) "STOP" else "PULL",
                    color = Color.Black,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(adaptiveAccent, RoundedCornerShape(10.dp))
                        .clickable { viewModel.triggerRackFocusPull() }
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
        }
        // #7 Hold-to-Compare RAW/Standard vs Active Engine pill
        var heldOriginalEngine by remember { mutableStateOf<RawRenderingEngine?>(null) }
        val latestEngine by androidx.compose.runtime.rememberUpdatedState(rawRenderingEngine)
        if (rawRenderingEngine != RawRenderingEngine.Standard && !stealthPureGlass || heldOriginalEngine != null) {
            Text(
                text = if (heldOriginalEngine != null) "ORIG" else "CMP",
                color = if (heldOriginalEngine != null) Color.Black else Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .zIndex(21f)
                    .padding(top = 50.dp, end = 14.dp)
                    .background(
                        if (heldOriginalEngine != null) adaptiveAccent else Color.Black.copy(alpha = 0.55f),
                        RoundedCornerShape(8.dp),
                    )
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                val saved = latestEngine
                                if (saved != RawRenderingEngine.Standard) {
                                    heldOriginalEngine = saved
                                    viewModel.setRawColorEngine(RawRenderingEngine.Standard)
                                }
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    heldOriginalEngine?.let { viewModel.setRawColorEngine(it) }
                                    heldOriginalEngine = null
                                }
                            }
                        )
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        if (state.captureMode == CaptureMode.VIDEO && audioState.clippingDetected) {
            Text(
                text = "MIC CLIP",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .zIndex(21f)
                    .padding(top = 84.dp, start = 16.dp)
                    .background(Color(0xD9EF4444), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        com.hinnka.mycamera.video.TeleprompterOverlay(
            state = teleprompterState,
            onTogglePlay = { viewModel.updateTeleprompter { it.copy(isPlaying = !it.isPlaying) } },
            onSpeedChange = { spd -> viewModel.updateTeleprompter { it.copy(scrollSpeed = spd) } },
            onFontSizeChange = { sp -> viewModel.updateTeleprompter { it.copy(fontSizeSp = sp) } },
            onScriptChange = { txt -> viewModel.updateTeleprompter { it.copy(script = txt) } },
            onClose = { viewModel.updateTeleprompter { it.copy(visible = false, isPlaying = false) } },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 88.dp),
        )
        // Optional Astro Red Night dark-adaptation filter overlay
        if (astroConfig.redNightUi) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x38FF0000)),
            )
        }
        // Portrait Optics Studio: Selfie Ring Fill Light, Live Preview Style Parity & Headroom Oval Guide overlays
        val portraitOptsState by com.hinnka.mycamera.camera.PortraitOpticsStore.state.collectAsState()
        if (state.captureMode == CaptureMode.PHOTO && portraitOptsState.backgroundStyle == com.hinnka.mycamera.camera.PortraitBackgroundStyle.STUDIO_DARK) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(5f)
                    .background(
                        androidx.compose.ui.graphics.Brush.radialGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.42f)),
                        ),
                    ),
            )
        }
        if (portraitOptsState.keyLightEnabled && state.captureMode == CaptureMode.PHOTO) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(5f)
                    .background(
                        androidx.compose.ui.graphics.Brush.radialGradient(
                            colors = listOf(Color(0x28FFF3DC), Color.Transparent),
                        ),
                    ),
            )
        }
        if (portraitOptsState.frontFillRingEnabled && state.captureMode == CaptureMode.PHOTO) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(18f)
                    .border(
                        width = 18.dp,
                        color = Color(0xD9FFF5E4),
                        shape = RoundedCornerShape(28.dp),
                    ),
            )
        }
        if (portraitOptsState.headroomGuideEnabled && state.captureMode == CaptureMode.PHOTO) {
            androidx.compose.foundation.Canvas(
                modifier = Modifier.fillMaxSize().zIndex(7f),
            ) {
                val ovalW = size.width * 0.46f
                val ovalH = size.height * 0.34f
                val left = (size.width - ovalW) / 2f
                val top = size.height * 0.16f
                drawOval(
                    color = Color.White.copy(alpha = 0.50f),
                    topLeft = androidx.compose.ui.geometry.Offset(left, top),
                    size = androidx.compose.ui.geometry.Size(ovalW, ovalH),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f),
                )
                // Upper-third eye alignment line
                val eyeY = top + ovalH * 0.42f
                drawLine(
                    color = Color.White.copy(alpha = 0.30f),
                    start = androidx.compose.ui.geometry.Offset(left, eyeY),
                    end = androidx.compose.ui.geometry.Offset(left + ovalW, eyeY),
                    strokeWidth = 1f,
                )
            }
        }

        val focalMmNum = state.getCurrentCameraInfo()?.focalLength35mmEquivalent?.takeIf { it > 0f } ?: 24f
        val apNum = (state.physicalAperture ?: 0f).takeIf { it > 0f } ?: 1.8f
        val hfMeters = com.hinnka.mycamera.camera.ExposurePrioritySolver.computeHyperfocalMeters(focalMmNum, apNum)
        val hfLabel = String.format("H %.1fm", hfMeters)

        // Opaque modal bottom sheet + click-blocking scrim for MORE drawer (zero bleed-through)
        if (moreBentoOpen && !stealthPureGlass) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(30f)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { moreBentoOpen = false },
                    ),
            ) {
                com.hinnka.mycamera.ui.camera.RangefinderMoreBentoSheet(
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
                        val next = !macroHudState.enabled
                        viewModel.setMacroModeEnabled(next)
                        if (next) moreBentoOpen = false
                    },
                    onNightClick = {
                        onRawToneMappingParametersChange(
                            rawToneMappingParameters.copy(usePhotonHdr = !rawToneMappingParameters.usePhotonHdr)
                        )
                    },
                    onVirtualNdClick = {
                        moreBentoOpen = false
                        virtualNdPanelOpen = true
                    },
                    onFocusBracketClick = {
                        moreBentoOpen = false
                        showFocusBracketDialog = true
                    },
                    onIntervalClick = {
                        moreBentoOpen = false
                        showIntervalDialog = true
                    },
                    onTeleprompterClick = {
                        val next = !teleprompterHudState.visible
                        viewModel.updateTeleprompter { it.copy(visible = next) }
                        if (next) moreBentoOpen = false
                    },
                    onLiveCompositeClick = {
                        val wasActive = liveCompState.isActive
                        viewModel.toggleLiveCompositeCapture()
                        if (!wasActive) moreBentoOpen = false
                    },
                    onMultiExposureClick = {
                        if (!multiExpState.enabled) {
                            viewModel.multiExposureCapture.setEnabled(true)
                            moreBentoOpen = false
                        } else {
                            viewModel.multiExposureCapture.setBlendMode(multiExpState.blendMode.next())
                        }
                    },
                    onRedNightUiClick = {
                        val next = !astroConfig.redNightUi
                        viewModel.nightSightPipeline.updateAstroConfig { it.copy(redNightUi = next) }
                        if (next) moreBentoOpen = false
                    },
                    onVirtualLightingClick = {
                        moreBentoOpen = false
                        viewModel.setVirtualLightingStudioOpen(true)
                    },
                    onFocusPeakingClick = {
                        val next = !focusPeakingOn
                        viewModel.setFocusPeakingEnabled(next, adaptiveAccent)
                        if (next) moreBentoOpen = false
                    },
                    onExposurePriorityClick = {
                        viewModel.cycleProExposurePriority()
                        if (viewModel.proExposurePriority.value != com.hinnka.mycamera.camera.ProExposurePriority.MANUAL) {
                            moreBentoOpen = false
                        }
                    },
                    onVintageBokehClick = {
                        viewModel.cycleVintageBokehProfile()
                        if (viewModel.vintageBokehProfile.value != com.hinnka.mycamera.lut.OpticalBokehProfile.OFF) {
                            moreBentoOpen = false
                        }
                    },
                    onSmartFrameClick = {
                        viewModel.cycleSmartExifFrameStyle()
                        if (viewModel.smartExifFrameStyle.value != com.hinnka.mycamera.frame.SmartExifFrameStyle.OFF) {
                            moreBentoOpen = false
                        }
                    },
                    onAutoUprightClick = {
                        val next = !autoUprightOn
                        viewModel.toggleAutoHorizonUpright()
                        if (next) moreBentoOpen = false
                    },
                    onExportCubeLutClick = {
                        val exported = viewModel.exportActiveRecipeCubeLut()
                        android.widget.Toast.makeText(
                            contextForToast,
                            if (exported != null) "Exported ${exported.name}" else "LUT export failed",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    },
                    onImportDepthModelClick = {
                        moreBentoOpen = false
                        depthImportLauncher.launch(arrayOf("*/*"))
                    },
                    hdrBracketEnabled = hdrDualState.enabled,
                    onHdrBracketClick = {
                        val next = !hdrDualState.enabled
                        viewModel.hdrDualExposureController.toggle()
                        if (next) moreBentoOpen = false
                    },
                    onLensCalibrateClick = {
                        val cal = viewModel.calibrateCurrentLensGrayCard()
                        android.widget.Toast.makeText(
                            contextForToast,
                            "Calibrated lens ${cal.cameraId}",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    },
                    micLabel = micSummary.label,
                    micExternal = micSummary.isExternal,
                    onMicRefreshClick = {
                        val mic = viewModel.refreshExternalMic()
                        android.widget.Toast.makeText(
                            contextForToast,
                            "Mic: ${mic.label}",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    },
                    onBankLoadClick = { slot ->
                        val ok = viewModel.loadShootingBank(slot)
                        android.widget.Toast.makeText(
                            contextForToast,
                            if (ok) "Loaded ${slot.label}" else "${slot.label} is empty",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    },
                    onBankSaveClick = { slot ->
                        viewModel.saveShootingBank(slot)
                        android.widget.Toast.makeText(
                            contextForToast,
                            "Saved ${slot.label}",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    },
                    zeroDceEnabled = zeroDceOn,
                    neuralWbEnabled = neuralWbOn,
                    restorationBackendLabel = remember(
                        moreBentoOpen,
                        showAiModelCatalog,
                        viewModel.tiledRestorationRunner.modelName,
                    ) {
                        val active = viewModel.tiledRestorationRunner.modelName
                            ?: com.hinnka.mycamera.ml.TiledRestorationModelRunner.findBestInstalledModelFile(contextForToast)?.name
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
                        if (next) moreBentoOpen = false
                    },
                    onNeuralWbClick = {
                        val next = !neuralWbOn
                        viewModel.toggleNeuralWb()
                        if (next) moreBentoOpen = false
                    },
                    onImportRestorationClick = {
                        moreBentoOpen = false
                        aiRestoreLauncher.launch(arrayOf("*/*"))
                    },
                    onModelCatalogClick = {
                        moreBentoOpen = false
                        showAiModelCatalog = true
                    },
                    liveDepthBokehEnabled = liveDepthBokehOn,
                    onLiveDepthBokehClick = {
                        val next = !liveDepthBokehOn
                        viewModel.toggleLiveDepthBokeh()
                        if (next) moreBentoOpen = false
                    },
                    lensCorrectionEnabled = lensCorrCfg.enabled,
                    onLensCorrectionClick = {
                        val next = !lensCorrCfg.enabled
                        viewModel.toggleLensOpticalCorrection()
                        if (next) moreBentoOpen = false
                    },
                    astroStackLabel = astroStackMode.label,
                    onAstroStackClick = {
                        viewModel.cycleAstroStackMode()
                        if (viewModel.astroStackMode.value != com.hinnka.mycamera.raw.AstroStackAndMtfProcessor.StackMode.STAR_MEAN_CLIP) {
                            moreBentoOpen = false
                        }
                    },
                    onMatchLookClick = {
                        moreBentoOpen = false
                        matchLookLauncher.launch("image/*")
                    },
                    aebLabel = aebState.mode.label,
                    onAebClick = {
                        val next = viewModel.aebCaptureController.cycleMode()
                        if (next != com.hinnka.mycamera.camera.AebMode.OFF) moreBentoOpen = false
                    },
                    blinkiesEnabled = prefsSnapshot.clippingBlinkiesEnabled,
                    onBlinkiesClick = {
                        val next = !prefsSnapshot.clippingBlinkiesEnabled
                        viewModel.toggleClippingBlinkies()
                        if (next) moreBentoOpen = false
                    },
                    zoomRampLabel = if (zoomRampState.enabled) zoomRampState.duration.label else "OFF",
                    onZoomRampClick = {
                        val next = !zoomRampState.enabled
                        viewModel.zoomRampController.setEnabled(next)
                        if (next) moreBentoOpen = false
                    },
                    rackFocusLabel = if (rackFocusState.enabled) rackFocusState.duration.label else "OFF",
                    onRackFocusClick = {
                        val next = !rackFocusState.enabled
                        viewModel.rackFocusController.setEnabled(next)
                        if (next) moreBentoOpen = false
                    },
                    cineGuideLabel = cineGuide.label,
                    onCineGuideClick = {
                        val next = viewModel.cycleCinemaFramingGuide()
                        if (next != com.hinnka.mycamera.camera.CinemaFramingGuide.OFF) moreBentoOpen = false
                    },
                    autoZoomSrEnabled = prefsSnapshot.autoAiZoomUpscaleEnabled,
                    onAutoZoomSrClick = {
                        val next = !prefsSnapshot.autoAiZoomUpscaleEnabled
                        viewModel.userPreferencesRepository.updateAsync {
                            autoAiZoomUpscaleEnabled = next
                        }
                        if (next) moreBentoOpen = false
                    },
                    autoSuperResEnabled = prefsSnapshot.autoSuperResCaptureEnabled,
                    onAutoSuperResClick = {
                        val next = !prefsSnapshot.autoSuperResCaptureEnabled
                        val installedModel = com.hinnka.mycamera.ml.TiledRestorationModelRunner.findBestInstalledModelFile(contextForToast)
                        if (next && installedModel == null) {
                            moreBentoOpen = false
                            showAiModelCatalog = true
                            android.widget.Toast.makeText(
                                contextForToast,
                                "Download SESR-M5, QuickSRNet, or Real-ESRGAN to enable Auto ESRGAN",
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        } else {
                            viewModel.userPreferencesRepository.updateAsync {
                                autoSuperResCaptureEnabled = next
                            }
                            android.widget.Toast.makeText(
                                contextForToast,
                                if (next) "Auto ESRGAN/SRNet ON (${installedModel?.name})" else "Auto ESRGAN/SRNet OFF",
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                            if (next) moreBentoOpen = false
                        }
                    },
                    sceneModesLabel = remember(activeSoulProfileId) {
                        com.hinnka.mycamera.camera.CameraSoulProfile.ALL
                            .firstOrNull { it.id == activeSoulProfileId }?.name?.substringBefore(" (")
                            ?: "${com.hinnka.mycamera.camera.CameraSoulProfile.ALL.size} Modes"
                    },
                    sceneModesActive = activeSoulProfileId != null,
                    onSceneModesClick = {
                        moreBentoOpen = false
                        showSceneModesSheet = true
                    },
                    benchmarkRunning = benchmarkUiState.status == com.hinnka.mycamera.benchmark.BenchmarkStatus.RUNNING,
                    benchmarkLastSummary = benchmarkUiState.lastReport?.shortSummary ?: "No run yet",
                    onBenchmarkClick = {
                        moreBentoOpen = false
                        viewModel.startCameraBenchmark()
                    },
                    onExportBenchmarkClick = {
                        val path = viewModel.exportLastBenchmarkReport()
                        android.widget.Toast.makeText(
                            contextForToast,
                            if (path != null) "Saved: $path" else "Run Auto Benchmark first",
                            android.widget.Toast.LENGTH_LONG,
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
                    onProLabClick = {
                        moreBentoOpen = false
                        showProLabSheet = true
                    },
                    onClose = { moreBentoOpen = false },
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
        if (showSceneModesSheet) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(25f)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { showSceneModesSheet = false },
                    ),
            ) {
                com.hinnka.mycamera.ui.camera.SceneModesSheet(
                    visible = true,
                    activeProfileId = activeSoulProfileId,
                    keepSelectedEngine = keepManualEngineOnModeSwitch,
                    accentColor = Color(0xFFFF4D36),
                    onKeepSelectedEngineChange = { viewModel.setKeepManualEngineOnModeSwitch(it) },
                    onSelectProfile = { profile ->
                        if (profile.id == activeSoulProfileId) {
                            viewModel.resetSoulProfile()
                            showSceneModesSheet = false
                            android.widget.Toast.makeText(
                                contextForToast,
                                "${profile.name} OFF",
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        } else {
                            viewModel.applySoulProfile(
                                profile = profile,
                                preserveManualEngine = keepManualEngineOnModeSwitch,
                            )
                            showSceneModesSheet = false
                            android.widget.Toast.makeText(
                                contextForToast,
                                if (keepManualEngineOnModeSwitch) "${profile.name} (kept your engine)" else profile.name,
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    onReset = {
                        viewModel.resetSoulProfile()
                        showSceneModesSheet = false
                        android.widget.Toast.makeText(
                            contextForToast,
                            "Scene mode settings reset to neutral",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    },
                    onClose = { showSceneModesSheet = false },
                    currentEngineName = prefsSnapshot.rawRenderingEngine.name,
                    currentEvTenths = ((state.exposureCompensation / 3f) * 10f).roundToInt(),
                    macroEnabled = macroHudState.enabled,
                    onMacroToggle = { on -> viewModel.setMacroModeEnabled(on) },
                    onApplyCustomMode = { entry ->
                        viewModel.applyCustomMode(entry.engineName, entry.evBiasTenths)
                        showSceneModesSheet = false
                        android.widget.Toast.makeText(
                            contextForToast,
                            "Applied ${entry.name} (${entry.engineName})",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding(),
                )
            }
        }
        com.hinnka.mycamera.ui.camera.CinemaProOverlay(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(8f),
        )
        ViewfinderQuickOverlays(
            viewModel = viewModel,
            vLightEnabled = vLightConfig.enabled,
            vLightDebugMode = vLightConfig.debugOverlayMode,
            showQuickModelMenu = showQuickModelMenu,
            onDismissQuickModelMenu = { showQuickModelMenu = false },
            onOpenModelCatalog = {
                showQuickModelMenu = false
                showAiModelCatalog = true
            },
        )

        if (showProLabSheet) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(26f)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { showProLabSheet = false },
                    ),
            ) {
                com.hinnka.mycamera.ui.camera.ProLabSheet(
                    visible = true,
                    accentColor = Color(0xFFFF4D36),
                    compositionCoach = viewModel.compositionCoach,
                    gyroflowLogger = viewModel.gyroflowLogger,
                    remoteShutterServer = viewModel.remoteShutterServer,
                    liveCompositeCapture = viewModel.liveCompositeCapture,
                    onExportLastTiff16 = {
                        aiRestoreScope.launch {
                            val saved = viewModel.exportLastPhotoTiff16()
                            android.widget.Toast.makeText(
                                contextForToast,
                                if (saved != null) "Saved 16-bit TIFF: $saved" else "Take a photo first",
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    onPrivacySafeShareLast = {
                        aiRestoreScope.launch {
                            val ok = viewModel.privacySafeShareLastPhoto()
                            if (!ok) {
                                android.widget.Toast.makeText(
                                    contextForToast,
                                    "Take a photo first to share cleanly",
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    },
                    onApplyPolaroidLast = {
                        aiRestoreScope.launch {
                            val saved = viewModel.exportLastPhotoPolaroid()
                            android.widget.Toast.makeText(
                                contextForToast,
                                if (saved != null) "Saved Polaroid: $saved" else "Take a photo first",
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    onApplyTiltShiftLast = {
                        aiRestoreScope.launch {
                            val saved = viewModel.exportLastPhotoTiltShift()
                            android.widget.Toast.makeText(
                                contextForToast,
                                if (saved != null) "Saved Tilt-Shift: $saved" else "Take a photo first",
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    onApplyDateStampLeakLast = {
                        aiRestoreScope.launch {
                            val saved = viewModel.applyDateStampAndLeakLast()
                            android.widget.Toast.makeText(
                                contextForToast,
                                if (saved != null) "Saved Retro: $saved" else "Take a photo first",
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    onMergeAnaglyphLastTwo = {
                        aiRestoreScope.launch {
                            val saved = viewModel.mergeLastTwoAnaglyph()
                            android.widget.Toast.makeText(
                                contextForToast,
                                if (saved != null) "Saved 3D: $saved" else "Take 2 photos first",
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    onInvertFilmNegativeLast = {
                        aiRestoreScope.launch {
                            val saved = viewModel.invertLastFilmNegative()
                            android.widget.Toast.makeText(
                                contextForToast,
                                if (saved != null) "Saved 35mm Scan: $saved" else "Take a photo of a negative first",
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    onMergeFocusStackLast = {
                        aiRestoreScope.launch {
                            val saved = viewModel.mergeLastFocusStack()
                            android.widget.Toast.makeText(
                                contextForToast,
                                if (saved != null) "Saved Focus Stack: $saved" else "Take 2-4 bracketed photos first",
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    onMergeLuckyImagingLast = {
                        aiRestoreScope.launch {
                            val (saved, msg) = viewModel.mergeLastLuckyImaging()
                            android.widget.Toast.makeText(
                                contextForToast,
                                if (saved != null) "$msg → $saved" else msg,
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    onScanDocumentLast = {
                        aiRestoreScope.launch {
                            val saved = viewModel.scanLastDocument()
                            android.widget.Toast.makeText(
                                contextForToast,
                                if (saved != null) "Saved Scan: $saved" else "Take a photo first",
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    onMergeMertensHdrLast = {
                        aiRestoreScope.launch {
                            val saved = viewModel.mergeLastMertensHdr()
                            android.widget.Toast.makeText(
                                contextForToast,
                                if (saved != null) "Saved HDR Fusion: $saved" else "Take 2-3 bracketed photos first",
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    onStitchPanoramaLast = {
                        aiRestoreScope.launch {
                            val saved = viewModel.stitchLastPanorama()
                            android.widget.Toast.makeText(
                                contextForToast,
                                if (saved != null) "Saved Panorama: $saved" else "Take 2-4 overlapping photos first",
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    onApplyBilateralLtmLast = {
                        aiRestoreScope.launch {
                            val saved = viewModel.applyBilateralLtmLast()
                            android.widget.Toast.makeText(
                                contextForToast,
                                if (saved != null) "Saved LTM: $saved" else "Take a photo first",
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    onSynthesizeMidFrameLastTwo = {
                        aiRestoreScope.launch {
                            val saved = viewModel.synthesizeMidFrameLastTwo()
                            android.widget.Toast.makeText(
                                contextForToast,
                                if (saved != null) "Saved Mid-Frame: $saved" else "Take 2 photos first",
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    onCalibrateColorCheckerLast = {
                        aiRestoreScope.launch {
                            val msg = viewModel.calibrateColorCheckerLast()
                            android.widget.Toast.makeText(
                                contextForToast,
                                msg?.let { "ColorChecker: $it" } ?: "Photograph neutral chart first",
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    onSampleColorPickerLast = {
                        aiRestoreScope.launch {
                            val msg = viewModel.sampleColorPickerLast()
                            android.widget.Toast.makeText(
                                contextForToast,
                                msg?.let { "Picked $it" } ?: "Take a photo first",
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    onExportGaussianSplatOrbit = {
                        val saved = viewModel.exportGaussianSplatOrbit()
                        android.widget.Toast.makeText(
                            contextForToast,
                            saved?.let { "Saved transforms.json: $it" } ?: "Export failed",
                            android.widget.Toast.LENGTH_LONG,
                        ).show()
                    },
                    onToggleClapTrigger = {
                        val on = viewModel.toggleClapTrigger()
                        android.widget.Toast.makeText(
                            contextForToast,
                            if (on) "Clap trigger armed — clap to shoot" else "Clap trigger off",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    },
                    onStartSlitScan = {
                        showProLabSheet = false
                        viewModel.startSlitScanSweep()
                    },
                    onToggleRemoteServer = {
                        viewModel.toggleRemoteShutterServer()
                        val st = viewModel.remoteShutterServer.state.value
                        android.widget.Toast.makeText(
                            contextForToast,
                            if (st.running) "Remote UI: ${st.url}" else "Remote shutter stopped",
                            android.widget.Toast.LENGTH_LONG,
                        ).show()
                    },
                    onOpenAiModels = {
                        showProLabSheet = false
                        showAiModelCatalog = true
                    },
                    activeLiveDepthLabel = viewModel.liveDepthBackend.collectAsState().value.label,
                    activeSceneModelLabel = viewModel.autoSceneClassifier.state.collectAsState().value.backend.label,
                    activeMaskModelLabel = viewModel.subjectMaskBackend.collectAsState().value.label,
                    onCycleLiveDepthModel = {
                        val all = com.hinnka.mycamera.ml.LiveDepthBackend.entries
                        val cur = viewModel.liveDepthBackend.value
                        val next = all[(all.indexOf(cur) + 1) % all.size]
                        viewModel.setLiveDepthBackend(next)
                    },
                    onCycleSceneModel = {
                        val all = com.hinnka.mycamera.ml.SceneDetectorBackend.entries
                        val cur = viewModel.autoSceneClassifier.state.value.backend
                        val next = all[(all.indexOf(cur) + 1) % all.size]
                        viewModel.setSceneDetectorBackend(next)
                    },
                    onCycleMaskModel = {
                        viewModel.cycleSubjectMaskBackend()
                    },
                    onTriggerAddMe = {
                        viewModel.triggerAddMeStep()
                        showProLabSheet = false
                    },
                    onCancelAddMe = {
                        com.hinnka.mycamera.camera.AiDirectorStore.clearAddMe()
                    },
                    onSmartAutoFrame = {
                        viewModel.applySmartAutoFrame()
                    },
                    onCaptureMoonAi = {
                        com.hinnka.mycamera.camera.ActiveProLabModeStore.select(
                            com.hinnka.mycamera.camera.ProLabCaptureMode.MOON_AI
                        )
                        showProLabSheet = false
                        android.widget.Toast.makeText(
                            contextForToast,
                            "Moon Zoom AI Mode ready — frame moon & tap shutter",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    },
                    onAiLabAction = { actionId ->
                        when {
                            actionId.startsWith("cycle_wb:") -> {
                                val name = actionId.removePrefix("cycle_wb:")
                                runCatching { com.hinnka.mycamera.utils.WbRescuePreset.valueOf(name) }
                                    .getOrNull()?.let { viewModel.wbRescuePreset = it }
                            }
                            actionId.startsWith("cycle_mood:") -> {
                                val name = actionId.removePrefix("cycle_mood:")
                                runCatching { com.hinnka.mycamera.utils.TimeOfDayMood.valueOf(name) }
                                    .getOrNull()?.let { viewModel.timeOfDayMood = it }
                            }
                            else -> {
                                val mode = com.hinnka.mycamera.camera.ProLabCaptureMode.findByAction(
                                    com.hinnka.mycamera.camera.ProLabModeGroup.AI_LAB, actionId
                                )
                                if (mode != null) {
                                    com.hinnka.mycamera.camera.ActiveProLabModeStore.select(mode)
                                    showProLabSheet = false
                                    android.widget.Toast.makeText(
                                        contextForToast,
                                        "${mode.title} Mode ready — tap shutter to capture",
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                } else {
                                    showProLabSheet = false
                                    viewModel.runProColorLabAction(actionId) { msg ->
                                        android.widget.Toast.makeText(
                                            contextForToast,
                                            msg,
                                            android.widget.Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            }
                        }
                    },
                    onFlagshipFxAction = { actionId ->
                        when {
                            actionId.startsWith("cycle_anamorphic:") -> {
                                val name = actionId.removePrefix("cycle_anamorphic:")
                                runCatching { com.hinnka.mycamera.utils.AnamorphicTint.valueOf(name) }
                                    .getOrNull()?.let { viewModel.anamorphicTint = it }
                            }
                            actionId.startsWith("cycle_grain:") -> {
                                val name = actionId.removePrefix("cycle_grain:")
                                runCatching { com.hinnka.mycamera.utils.GrainTier.valueOf(name) }
                                    .getOrNull()?.let { viewModel.grainTier = it }
                            }
                            actionId.startsWith("cycle_zeiss:") -> {
                                val name = actionId.removePrefix("cycle_zeiss:")
                                runCatching { com.hinnka.mycamera.utils.ZeissBokehStyle.valueOf(name) }
                                    .getOrNull()?.let { viewModel.zeissBokehStyle = it }
                            }
                            else -> {
                                val mode = com.hinnka.mycamera.camera.ProLabCaptureMode.findByAction(
                                    com.hinnka.mycamera.camera.ProLabModeGroup.CINEMA_FX, actionId
                                )
                                if (mode != null) {
                                    com.hinnka.mycamera.camera.ActiveProLabModeStore.select(mode)
                                    showProLabSheet = false
                                    android.widget.Toast.makeText(
                                        contextForToast,
                                        "${mode.title} Mode ready — tap shutter to capture",
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                } else {
                                    showProLabSheet = false
                                    viewModel.runFlagshipFxAction(actionId) { msg ->
                                        android.widget.Toast.makeText(
                                            contextForToast,
                                            msg,
                                            android.widget.Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            }
                        }
                    },
                    onStreetOpticsAction = { actionId ->
                        if (actionId.startsWith("cycle_snap:")) {
                            val name = actionId.removePrefix("cycle_snap:")
                            runCatching { com.hinnka.mycamera.utils.SnapFocusPreset.valueOf(name) }
                                .getOrNull()?.let { viewModel.snapFocusPreset = it }
                        } else {
                            val mode = com.hinnka.mycamera.camera.ProLabCaptureMode.findByAction(
                                com.hinnka.mycamera.camera.ProLabModeGroup.STREET, actionId
                            )
                            if (mode != null) {
                                com.hinnka.mycamera.camera.ActiveProLabModeStore.select(mode)
                                showProLabSheet = false
                                android.widget.Toast.makeText(
                                    contextForToast,
                                    "${mode.title} Mode ready — tap shutter to capture",
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            } else {
                                showProLabSheet = false
                                viewModel.runStreetOpticsAction(actionId) { msg ->
                                    android.widget.Toast.makeText(
                                        contextForToast,
                                        msg,
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                        }
                    },
                    onCinemaProAction = { actionId ->
                        if (actionId in setOf("pull_focus", "pull_zoom", "vertigo", "slate_fire", "grab_still")) {
                            showProLabSheet = false
                        }
                        viewModel.runCinemaProAction(actionId) { msg ->
                            android.widget.Toast.makeText(
                                contextForToast,
                                msg,
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    onSmartLabAction = { actionId ->
                        val mode = com.hinnka.mycamera.camera.ProLabCaptureMode.findByAction(
                            com.hinnka.mycamera.camera.ProLabModeGroup.SMART_LAB, actionId
                        )
                        if (mode != null) {
                            com.hinnka.mycamera.camera.ActiveProLabModeStore.select(mode)
                            showProLabSheet = false
                            android.widget.Toast.makeText(
                                contextForToast,
                                "${mode.title} Mode ready — tap shutter to capture",
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        } else {
                            viewModel.runSmartLabAction(actionId) { msg ->
                                android.widget.Toast.makeText(
                                    contextForToast,
                                    msg,
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    },
                    onBatch2Action = { actionId ->
                        if (actionId.startsWith("cycle_emu:")) {
                            val name = actionId.removePrefix("cycle_emu:")
                            runCatching { com.hinnka.mycamera.utils.CreativeFilmEmulation.valueOf(name) }
                                .getOrNull()?.let { viewModel.creativeFilmEmulation = it }
                        } else {
                            val mode = com.hinnka.mycamera.camera.ProLabCaptureMode.findByAction(
                                com.hinnka.mycamera.camera.ProLabModeGroup.STUDIO_2, actionId
                            )
                            if (mode != null) {
                                com.hinnka.mycamera.camera.ActiveProLabModeStore.select(mode)
                                showProLabSheet = false
                                android.widget.Toast.makeText(
                                    contextForToast,
                                    "${mode.title} Mode ready — tap shutter to capture",
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            } else {
                                viewModel.runBatch2Action(actionId) { msg ->
                                    android.widget.Toast.makeText(
                                        contextForToast,
                                        msg,
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                        }
                    },
                    onBatch3Action = { actionId ->
                        val mode = com.hinnka.mycamera.camera.ProLabCaptureMode.findByAction(
                            com.hinnka.mycamera.camera.ProLabModeGroup.STUDIO_3, actionId
                        )
                        if (mode != null) {
                            com.hinnka.mycamera.camera.ActiveProLabModeStore.select(mode)
                            showProLabSheet = false
                            android.widget.Toast.makeText(
                                contextForToast,
                                "${mode.title} Mode ready — tap shutter to capture",
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        } else {
                            viewModel.runBatch3Action(actionId) { msg ->
                                android.widget.Toast.makeText(
                                    contextForToast,
                                    msg,
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    },
                    onToggleUniversalDepth = { viewModel.toggleUniversalDepthModel() },
                    onClose = { showProLabSheet = false },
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
        // Subtle live viewfinder badges & guides for active Pro Lab tools
        if (coachHudState.enabled) {
            Text(
                text = "Coach ${coachHudState.score} • ${coachHudState.hint}",
                color = if (coachHudState.isBalanced) Color(0xFF7BE495) else Color(0xFFFFD166),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 116.dp)
                    .zIndex(12f)
                    .background(Color(0xA6101216), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        if (proLabState.tiltShift.enabled) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .height((proLabState.tiltShift.bandWidth * 360f).dp)
                    .zIndex(5f)
                    .border(1.dp, Color(0x88FFD166)),
            )
        }
        if (proLabState.sharpnessHeatmap.enabled) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxSize()
                    .padding(48.dp)
                    .zIndex(5f)
                    .border(1.dp, Color(0x667BE495), RoundedCornerShape(12.dp)),
            ) {
                Text(
                    text = "SHARP CTR ${proLabState.sharpnessHeatmap.centerScore} · EDGE ${proLabState.sharpnessHeatmap.edgeScore}",
                    color = Color(0xFF7BE495),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                        .background(Color(0xB810141A), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
        if (proLabState.dualPip.enabled) {
            val pipAlign = when (proLabState.dualPip.corner) {
                com.hinnka.mycamera.camera.DualPipCorner.TOP_RIGHT -> Alignment.TopEnd
                com.hinnka.mycamera.camera.DualPipCorner.TOP_LEFT -> Alignment.TopStart
                com.hinnka.mycamera.camera.DualPipCorner.BOTTOM_RIGHT -> Alignment.BottomEnd
                com.hinnka.mycamera.camera.DualPipCorner.BOTTOM_LEFT -> Alignment.BottomStart
            }
            Text(
                text = if (proLabState.dualPip.swapMain) "BACK PiP" else "FRONT PiP",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(pipAlign)
                    .padding(horizontal = 16.dp, vertical = 140.dp)
                    .zIndex(12f)
                    .background(Color(0xB810141A), RoundedCornerShape(8.dp))
                    .border(1.dp, Color(0x88FFFFFF), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        if (proLabState.slitScan.isScanning) {
            androidx.compose.foundation.layout.BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(15f),
            ) {
                val p = proLabState.slitScan.progress.coerceIn(0f, 1f)
                if (proLabState.slitScan.direction == com.hinnka.mycamera.camera.SlitScanDirection.HORIZONTAL) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(3.dp)
                            .offset(x = maxWidth * p)
                            .background(Color(0xFFFF4D36)),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .offset(y = maxHeight * p)
                            .background(Color(0xFFFF4D36)),
                    )
                }
            }
        }
        if (benchmarkUiState.status != com.hinnka.mycamera.benchmark.BenchmarkStatus.IDLE) {
            val isRunning = benchmarkUiState.status == com.hinnka.mycamera.benchmark.BenchmarkStatus.RUNNING
            val report = benchmarkUiState.lastReport
            val statusColor = when (benchmarkUiState.status) {
                com.hinnka.mycamera.benchmark.BenchmarkStatus.RUNNING -> Color(0xFFFFD166)
                com.hinnka.mycamera.benchmark.BenchmarkStatus.DONE ->
                    if ((report?.failedCount ?: 0) == 0) Color(0xFF7BE495) else Color(0xFFFF7A7A)
                com.hinnka.mycamera.benchmark.BenchmarkStatus.CANCELLED -> Color(0xFFB0B8C4)
                else -> Color(0xFFFF7A7A)
            }
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 64.dp, start = 16.dp, end = 16.dp)
                    .zIndex(30f)
                    .fillMaxWidth()
                    .background(Color(0xE8121418), RoundedCornerShape(14.dp))
                    .border(1.dp, statusColor.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isRunning) {
                            "Benchmark ${benchmarkUiState.stepIndex}/${benchmarkUiState.totalSteps}"
                        } else {
                            "Benchmark ${benchmarkUiState.status.name}: ${report?.shortSummary ?: ""}"
                        },
                        color = statusColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isRunning) {
                            Text(
                                text = "Cancel",
                                color = Color(0xFFFF7A7A),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clickable { viewModel.cancelCameraBenchmark() }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        } else {
                            Text(
                                text = "Export",
                                color = Color(0xFF7BE495),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clickable {
                                        val path = viewModel.exportLastBenchmarkReport()
                                        android.widget.Toast.makeText(
                                            contextForToast,
                                            if (path != null) "Saved: $path" else "Export failed",
                                            android.widget.Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                            Text(
                                text = "Close",
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .clickable { viewModel.dismissBenchmarkBanner() }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isRunning) {
                        benchmarkUiState.currentStepLabel
                    } else {
                        report?.savedPath?.let { "Saved: $it" }
                            ?: "Report ready — tap Export to save to Downloads/Scam_Logs"
                    },
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 11.sp,
                )
            }
        }
        if (showAiModelCatalog) {
            com.hinnka.mycamera.ui.components.AiModelCatalogDialog(
                restorationRunner = viewModel.tiledRestorationRunner,
                onDismiss = { showAiModelCatalog = false },
            )
        }
        LaunchedEffect(quickModelMenuRequested) {
            if (quickModelMenuRequested) {
                showQuickModelMenu = true
                viewModel.quickModelMenuOpen.value = false
            }
        }
        if (showPortraitStudioSheet) {
            com.hinnka.mycamera.ui.camera.PortraitOpticsStudioSheet(
                accentColor = adaptiveAccent,
                onSelectFocalZoom = { zoom -> viewModel.setZoomRatio(zoom) },
                onTogglePortraitDepth = { viewModel.toggleDepthForMode("PORTRAIT") },
                onDismiss = { viewModel.portraitStudioOpen.value = false },
            )
        }
        if (showFocusBracketDialog) {
            com.hinnka.mycamera.ui.camera.FocusBracketDialog(
                state = focusBracketState,
                minimumFocusDistance = state.minimumFocusDistance.takeIf { it > 0f } ?: 10f,
                canStart = state.isPreviewActive,
                onStart = viewModel::startFocusBracket,
                onStop = viewModel::stopFocusBracket,
                onDismiss = { showFocusBracketDialog = false },
            )
        }
        depthImportUri?.let { uri ->
            com.hinnka.mycamera.ui.components.DepthModelImportDialog(
                uri = uri,
                onDismiss = { depthImportUri = null },
                onImported = { imported ->
                    depthImportUri = null
                    android.widget.Toast.makeText(
                        contextForToast,
                        "Imported ${imported.displayName}",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                },
            )
        }
        if (showIntervalDialog) {
            com.hinnka.mycamera.ui.camera.IntervalCaptureDialog(
                state = intervalCaptureState,
                canStart = state.isPreviewActive,
                onStart = viewModel::startIntervalCapture,
                onStop = viewModel::stopIntervalCapture,
                onDismiss = { showIntervalDialog = false },
                onFocusBracket = {
                    showIntervalDialog = false
                    showFocusBracketDialog = true
                },
            )
        }
        if (audioState.isMonitoring) {
            com.hinnka.mycamera.video.AudioConsolePanel(
                state = audioState,
                onGainChange = viewModel.audioConsoleController::setGainDb,
                onSafetyLimiterChange = viewModel.audioConsoleController::setSafetyLimiter,
                onIsolationChange = viewModel.audioConsoleController::setIsolationMode,
                onHeadphoneMonitorChange = viewModel.audioConsoleController::setHeadphoneMonitor,
                onClose = viewModel.audioConsoleController::stopMetering,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(22f)
                    .padding(horizontal = 16.dp, vertical = 140.dp),
            )
        }

        val suggestedModel by viewModel.pendingModelSuggestion.collectAsState()
        suggestedModel?.let { entry ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = viewModel::dismissSuggestedModelDownload,
                containerColor = Color(0xFF161616),
                titleContentColor = Color.White,
                textContentColor = Color(0xFFD0D0D0),
                title = { Text("Download ${entry.title}?") },
                text = {
                    Text(
                        "${entry.subtitle}.\n\nNo model of this type is installed yet. " +
                            "Skip if you prefer to import your own .tflite model."
                    )
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = viewModel::confirmSuggestedModelDownload) {
                        Text("Download", color = GlassAmber)
                    }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = viewModel::dismissSuggestedModelDownload) {
                        Text("Not Now", color = Color(0xFFAAAAAA))
                    }
                },
            )
        }
    }

    val horizonLockState by viewModel.horizonLockStabilizer.state.collectAsState()
    val quickShotState by viewModel.quickShotState.collectAsState()
    val macroModeState by viewModel.macroModeState.collectAsState()
    val scenePresetState by viewModel.scenePreset.collectAsState()
    val portraitLightingState by viewModel.portraitLightingState.collectAsState()
    val cinemaState by viewModel.cinemaMonitoringState.collectAsState()
    val teleprompterState by viewModel.teleprompterState.collectAsState()
    val audioState by viewModel.audioConsoleController.state.collectAsState()
    val prefsState by viewModel.userPreferencesRepository.userPreferences.collectAsState(
        initial = viewModel.userPreferencesRepository.current,
    )
    // Layer 5: Material 3 Quick Settings Top Sheet (recomposition-isolated via @Immutable state + @Stable actions)
    val quickSettingsUiState = M3QuickSettingsUiState(
        captureMode = state.captureMode,
        aspectRatio = state.aspectRatio,
        topSheetAspectRatios = topSheetAspectRatios,
        videoAspectRatio = state.videoConfig.aspectRatio,
        videoLogProfile = state.videoConfig.logProfile,
        availableVideoLogProfiles = state.videoCapabilities.availableLogProfiles,
        videoBitrate = state.videoConfig.bitrate,
        videoCodec = videoCodec,
        videoAudioInputId = state.videoConfig.audioInputId,
        videoAudioInputOptions = videoAudioInputOptions,
        isProfessionalMode = state.isProfessionalMode,
        isRawSupported = state.isRawSupported || state.ultraHighResolutionEnabled,
        ultraHdrEnabled = ultraHdrEnabled,
        photoPreviewStabilizationEnabled = state.isPhotoPreviewStabilizationEnabled,
        photoPreviewStabilizationAvailable = !state.ultraHighResolutionEnabled &&
            viewModel.realtimeStabilizationCoordinator.isCurrentCameraSupported,
        showHistogram = showHistogram,
        showGrid = state.showGrid,
        gridStyle = state.gridStyle,
        showLevelIndicator = showLevelIndicator,
        useJpgMax = useJpgMax,
        ultraHighResolutionEnabled = state.ultraHighResolutionEnabled,
        useMultipleExposure = useMultipleExposure,
        horizonLockEnabled = horizonLockState.enabled,
        zslEnabled = prefsState.zslEnabled,
        burstSuperResEnabled = prefsState.burstSuperResEnabled,
        virtualNdStop = prefsState.virtualNdStop,
        quickShotEnabled = quickShotState.enabled,
        macroModeEnabled = macroModeState.enabled,
        scenePreset = scenePresetState,
        portraitPreset = portraitLightingState.preset,
        cinemaState = cinemaState,
        audioConsoleOpen = audioState.isMonitoring,
        teleprompterVisible = teleprompterState.visible,
    )
    val quickSettingsRawState = M3QuickSettingsRawState(
        rawDcpId = rawDcpId,
        rawCalibrationDcpId = rawCalibrationDcpId,
        rawCalibrationDcpIdsByLens = rawCalibrationDcpIdsByLens,
        rawDcpLensOptions = rawDcpLensOptions,
        availableDcps = viewModel.availableDcps,
        rawHncsFilmCurveMode = rawHncsFilmCurveMode,
        rawRenderingEngine = rawRenderingEngine,
        rawExposureCompensation = rawExposureCompensation,
        rawToneMappingParameters = rawToneMappingParameters,
        rawSpectralFilmSelection = rawSpectralFilmSelection,
        rawSpectralFilmPrint = rawSpectralFilmPrint,
        rawFotufilmDocument = rawFotufilmDocument,
    )
    val quickSettingsActions = remember(viewModel) {
        M3QuickSettingsActions(
            onDismiss = { onActivePanelChange(ActivePanel.NONE) },
            onAspectRatioChange = onAspectRatioChange,
            onVideoAspectRatioChange = onVideoAspectRatioChange,
            onVideoLogProfileChange = { viewModel.setVideoLogProfile(it) },
            onVideoBitrateChange = { viewModel.setVideoBitrate(it) },
            onVideoCodecChange = onVideoCodecChange,
            onVideoAudioInputChange = onVideoAudioInputChange,
            onUltraHdrToggle = onUltraHdrToggle,
            onPhotoPreviewStabilizationChange = viewModel::setPhotoPreviewStabilizationEnabled,
            onRawDcpChange = { viewModel.setRawDcpId(it) },
            onRawCalibrationDcpChange = { viewModel.setRawCalibrationDcpId(it) },
            onRawCalibrationDcpIdsByLensChange = { viewModel.setRawCalibrationDcpIdsByLens(it) },
            onRawHncsFilmCurveModeChange = { viewModel.setRawHncsFilmCurveMode(it) },
            onImportRawDcp = onImportRawDcp,
            onDeleteRawDcp = onDeleteRawDcp,
            onRawColorEngineChange = { viewModel.setRawColorEngine(it) },
            onRawToneMappingParametersChange = onRawToneMappingParametersChange,
            onRawSpectralFilmSelectionChange = { viewModel.setRawSpectralFilmSelection(it) },
            onRawSpectralFilmPrintChange = { viewModel.setRawSpectralFilmPrint(it) },
            onRawFotufilmDocumentChange = { viewModel.setRawFotufilmDocument(it) },
            onFilterManageClick = {
                onActivePanelChange(ActivePanel.NONE)
                onFilterManagementClick(null)
            },
            onFrameManageClick = {
                onActivePanelChange(ActivePanel.NONE)
                onFrameManagementClick()
            },
            onPresetManageClick = {
                onActivePanelChange(ActivePanel.NONE)
                onPresetManagementClick()
            },
            onToolboxClick = {
                onActivePanelChange(ActivePanel.NONE)
                onToolboxClick()
            },
            onHistogramChange = { enabled ->
                onHistogramChange(enabled)
                viewModel.setProScopeMode(
                    if (enabled) com.hinnka.mycamera.ui.camera.ProScopeMode.LUMA_HIST
                    else com.hinnka.mycamera.ui.camera.ProScopeMode.OFF
                )
            },
            onGridStyleChange = onGridStyleChange,
            onLevelIndicatorChange = onLevelIndicatorChange,
            onMoreSettingsClick = {
                onActivePanelChange(ActivePanel.NONE)
                onMoreSettingsClick()
            },
            onJpgMaxToggle = { viewModel.setUseJpgMax(it) },
            onMultipleExposureToggle = { viewModel.setUseMultipleExposure(it) },
            onHorizonLockToggle = { viewModel.setHorizonLockEnabled(it) },
            onZslToggle = { viewModel.setZslEnabled(it) },
            onBurstSuperResToggle = { viewModel.setBurstSuperResEnabled(it) },
            onVirtualNdCycle = {
                val next = viewModel.userPreferencesRepository.current.virtualNdStop.next()
                viewModel.setVirtualNdStop(next)
            },
            onQuickShotToggle = { viewModel.setQuickShotEnabled(it) },
            onMacroModeToggle = { viewModel.setMacroModeEnabled(it) },
            onScenePresetCycle = {
                val all = com.hinnka.mycamera.camera.ScenePreset.entries
                val cur = viewModel.scenePreset.value
                viewModel.setScenePreset(all[(cur.ordinal + 1) % all.size])
            },
            onPortraitPresetCycle = {
                val all = com.hinnka.mycamera.camera.PortraitLightingPreset.entries
                val cur = viewModel.portraitLightingState.value.preset
                viewModel.setPortraitLightingPreset(all[(cur.ordinal + 1) % all.size])
            },
            onCinemaFalseColorToggle = { enabled ->
                viewModel.updateCinemaMonitoring { it.copy(falseColorEnabled = enabled) }
            },
            onCinemaZebrasToggle = { enabled ->
                viewModel.updateCinemaMonitoring { it.copy(zebrasEnabled = enabled) }
            },
            onCinemaVectorscopeToggle = { enabled ->
                viewModel.updateCinemaMonitoring { it.copy(vectorscopeEnabled = enabled) }
            },
            onCinemaWaveformToggle = { enabled ->
                viewModel.updateCinemaMonitoring { it.copy(waveformEnabled = enabled) }
            },
            onCinemaFocusPeakingToggle = { enabled ->
                viewModel.setFocusPeakingEnabled(enabled, Color(0xFFFF4D36))
            },
            onOpenModelSelector = {
                viewModel.quickModelMenuOpen.value = true
            },
            onToggleModeDepth = {
                viewModel.toggleDepthForMode()
            },
            onSafeGuideCycle = {
                viewModel.updateCinemaMonitoring { it.copy(safeGuide = it.safeGuide.next()) }
            },
            onAutoStopCycle = {
                viewModel.cycleVideoAutoStop()
                val s = viewModel.videoAutoStopSeconds.value
                android.widget.Toast.makeText(
                    viewModel.getApplication<android.app.Application>(),
                    if (s == 0) "Auto-Stop: OFF" else "Auto-Stop: ${s}s",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            },
            onOrientationLockCycle = {
                viewModel.cycleVideoOrientationLock()
                android.widget.Toast.makeText(
                    viewModel.getApplication<android.app.Application>(),
                    "Orientation Lock: ${viewModel.videoOrientationLock.value}",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            },
            onCountdownCycle = {
                viewModel.cycleVideoCountdown()
                val d = viewModel.videoCountdownSeconds.value
                android.widget.Toast.makeText(
                    viewModel.getApplication<android.app.Application>(),
                    if (d == 0) "Rec Delay: OFF" else "Rec Delay: ${d}s",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            },
            onOpenPortraitStudio = {
                viewModel.portraitStudioOpen.value = true
            },
            onCinemaShutter180Toggle = { enabled ->
                viewModel.updateCinemaMonitoring { it.copy(shutter180Lock = enabled) }
            },
            onCinemaAnamorphicCycle = {
                viewModel.updateCinemaMonitoring { it.copy(anamorphic = it.anamorphic.next()) }
            },
            onAudioConsoleToggle = { enabled ->
                if (enabled) {
                    if (!viewModel.state.value.videoRecordingState.isRecording) {
                        viewModel.audioConsoleController.startMetering()
                    }
                } else {
                    viewModel.audioConsoleController.stopMetering()
                }
            },
            onTeleprompterToggle = { enabled ->
                viewModel.updateTeleprompter { it.copy(visible = enabled) }
            },
        )
    }
    SideEffect {
        quickSettingsActions.onDismiss = { onActivePanelChange(ActivePanel.NONE) }
        quickSettingsActions.onAspectRatioChange = onAspectRatioChange
        quickSettingsActions.onVideoAspectRatioChange = onVideoAspectRatioChange
        quickSettingsActions.onVideoCodecChange = onVideoCodecChange
        quickSettingsActions.onVideoAudioInputChange = onVideoAudioInputChange
        quickSettingsActions.onUltraHdrToggle = onUltraHdrToggle
        quickSettingsActions.onImportRawDcp = onImportRawDcp
        quickSettingsActions.onDeleteRawDcp = onDeleteRawDcp
        quickSettingsActions.onRawToneMappingParametersChange = onRawToneMappingParametersChange
        quickSettingsActions.onFilterManageClick = {
            onActivePanelChange(ActivePanel.NONE)
            onFilterManagementClick(null)
        }
        quickSettingsActions.onFrameManageClick = {
            onActivePanelChange(ActivePanel.NONE)
            onFrameManagementClick()
        }
        quickSettingsActions.onPresetManageClick = {
            onActivePanelChange(ActivePanel.NONE)
            onPresetManagementClick()
        }
        quickSettingsActions.onToolboxClick = {
            onActivePanelChange(ActivePanel.NONE)
            onToolboxClick()
        }
        quickSettingsActions.onHistogramChange = { enabled ->
            onHistogramChange(enabled)
            viewModel.setProScopeMode(
                if (enabled) com.hinnka.mycamera.ui.camera.ProScopeMode.LUMA_HIST
                else com.hinnka.mycamera.ui.camera.ProScopeMode.OFF
            )
        }
        quickSettingsActions.onGridStyleChange = onGridStyleChange
        quickSettingsActions.onLevelIndicatorChange = onLevelIndicatorChange
        quickSettingsActions.onMoreSettingsClick = {
            onActivePanelChange(ActivePanel.NONE)
            onMoreSettingsClick()
        }
    }
    M3CameraQuickSettingsSheet(
        visible = activePanel == ActivePanel.SETTINGS,
        uiState = quickSettingsUiState,
        rawState = quickSettingsRawState,
        actions = quickSettingsActions
    )

    // Layer 6: Material 3 LUT Recipe Editor Sheet
    if (activePanel == ActivePanel.EDIT && canEditCurrentLut) {
        key(currentLutId) {
            LutEditBottomSheet(
                lutId = currentLutId!!,
                initialParams = previewRecipeParams,
                onParamsPreviewChange = { onPreviewRecipeParamsOverride(it) },
                showEffects = true,
                containerColor = colorScheme.surfaceContainerLow,
                backdrop = null,
                onDismiss = onCloseRecipeEditor
            )
        }
    }
    }
}

/** Single tonal parameter control trigger button for non-Pro modes. */
@Composable
private fun M3ControlsTriggerButton(
    isExpanded: Boolean,
    hasManualAdjustments: Boolean,
    floatingOverPreview: Boolean,
    onClick: () -> Unit,
    size: Dp = M3ZoomBarHeight
) {
    val colorScheme = MaterialTheme.colorScheme
    val isHighlighted = isExpanded || hasManualAdjustments
    val containerColor by animateColorAsState(
        targetValue = when {
            isHighlighted -> colorScheme.primaryContainer
            floatingOverPreview -> colorScheme.surface.copy(alpha = 0.72f)
            else -> colorScheme.surfaceContainerLow
        },
        animationSpec = M3Motion.fastEffects(),
        label = "m3ControlsTriggerBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (isHighlighted) colorScheme.onPrimaryContainer else colorScheme.onSurface,
        animationSpec = M3Motion.fastEffects(),
        label = "m3ControlsTriggerFg"
    )
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        modifier = Modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = AppIcons.Tune,
                contentDescription = stringResource(R.string.camera_parameter_exposure),
                tint = contentColor,
                modifier = Modifier
                    .size(18.dp)
                    .autoRotate()
            )
        }
    }
}

/** Material 3 Live Photo active badge for the viewfinder HUD. */
@Composable
internal fun M3LivePhotoBadge(modifier: Modifier = Modifier) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        color = colorScheme.primaryContainer.copy(alpha = 0.94f),
        contentColor = colorScheme.onPrimaryContainer,
        shape = CircleShape
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_live_photo),
            contentDescription = stringResource(R.string.settings_use_live_photo),
            modifier = Modifier
                .padding(6.dp)
                .size(16.dp)
        )
    }
}

/** Material 3 Multiple Exposure HUD pill for the viewfinder overlay. */
@Composable
internal fun M3MultipleExposureOverlay(
    state: MultipleExposureSessionState,
    onFinish: () -> Unit,
    onUndo: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    Box(modifier = modifier.padding(10.dp)) {
        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .wrapContentWidth(),
            color = colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
            contentColor = colorScheme.onSurface,
            shape = CircleShape
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = AppIcons.Layers,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "${state.capturedCount}/${state.targetCount}",
                    color = colorScheme.onSurface,
                    style = MaterialTheme.typography.labelLarge.tabularNumerals(),
                    fontWeight = FontWeight.SemiBold
                )
                if (state.isSessionActive) {
                    IconButton(
                        onClick = onUndo,
                        enabled = state.capturedCount > 0 && !state.isProcessing,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            AppIcons.AutoMirroredOutlinedUndo,
                            contentDescription = stringResource(R.string.multiple_exposure_undo),
                            modifier = Modifier.size(16.dp),
                            tint = colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = onFinish,
                        enabled = state.canFinish,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = stringResource(R.string.multiple_exposure_finish),
                            modifier = Modifier.size(16.dp),
                            tint = colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onCancel,
                        enabled = !state.isProcessing,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.multiple_exposure_cancel),
                            modifier = Modifier.size(16.dp),
                            tint = colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IsolatedProSideRailHost(
    viewModel: CameraViewModel,
    focusPeakingActive: Boolean,
    lightingActive: Boolean,
    histogramActive: Boolean,
    onLightingClick: () -> Unit,
    onFocusPeakingClick: () -> Unit,
    onHistogramClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liveHistBins by viewModel.liveHistogramBins.collectAsState()
    GlassProSideRailAndScopes(
        focusPeakingActive = focusPeakingActive,
        lightingActive = lightingActive,
        histogramActive = histogramActive,
        lumaBins = liveHistBins,
        onLightingClick = onLightingClick,
        onFocusPeakingClick = onFocusPeakingClick,
        onHistogramClick = onHistogramClick,
        modifier = modifier,
    )
}
