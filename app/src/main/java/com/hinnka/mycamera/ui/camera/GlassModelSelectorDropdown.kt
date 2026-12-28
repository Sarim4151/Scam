package com.hinnka.mycamera.ui.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.hinnka.mycamera.ml.LiveDepthBackend
import com.hinnka.mycamera.ml.SceneDetectorBackend
import com.hinnka.mycamera.ml.SubjectMaskBackend

private enum class ModelPickerSection { NONE, DEPTH, OBJECT_ID, SEGMENTATION }

data class ModelPickerOption(
    val label: String,
    val description: String,
    val selected: Boolean,
    val ready: Boolean,
    val onSelect: () -> Unit,
)

/**
 * Compact frosted-glass viewfinder dropdown for picking ANY installed AI model directly
 * (Depth, Object ID/Scene, and Live Segmentation — including DIS-ISNet, ORMBG, MODNet,
 * UniSal Saliency, Hair Segmenter, DeepLabV3, and Selfie Multiclass) with clear status tags.
 */
@Composable
fun GlassModelSelectorDropdown(
    visible: Boolean,
    accentColor: Color,
    depthLabel: String,
    objectIdLabel: String,
    segmentationLabel: String,
    depthOptions: List<ModelPickerOption> = emptyList(),
    objectIdOptions: List<ModelPickerOption> = emptyList(),
    segmentationOptions: List<ModelPickerOption> = emptyList(),
    universalDepthEnabled: Boolean,
    subjectDetailBoostEnabled: Boolean = false,
    onCycleDepth: () -> Unit,
    onCycleObjectId: () -> Unit,
    onCycleSegmentation: () -> Unit,
    onToggleUniversalDepth: () -> Unit,
    onToggleSubjectDetailBoost: () -> Unit = {},
    onOpenModelCatalog: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expandedSection by remember(visible) { mutableStateOf(ModelPickerSection.NONE) }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.94f),
        exit = fadeOut() + scaleOut(targetScale = 0.94f),
        modifier = modifier,
    ) {
        val shape = RoundedCornerShape(18.dp)
        Column(
            modifier = Modifier
                .widthIn(min = 258.dp, max = 316.dp)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xE8161A22),
                            Color(0xE20F1218),
                        ),
                    ),
                )
                .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "AI Models",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Close ✕",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.14f), thickness = 0.6.dp)

            GlassModelRow(
                title = "Depth & 3D Normals",
                value = if (expandedSection == ModelPickerSection.DEPTH) "$depthLabel ▴" else "$depthLabel ▾",
                description = "Drives 3D surface normals, depth-guided lighting & portrait bokeh.",
                accentColor = accentColor,
                onClick = {
                    if (depthOptions.isNotEmpty()) {
                        expandedSection = if (expandedSection == ModelPickerSection.DEPTH) ModelPickerSection.NONE else ModelPickerSection.DEPTH
                    } else {
                        onCycleDepth()
                    }
                },
            )
            if (expandedSection == ModelPickerSection.DEPTH) {
                ModelOptionList(
                    options = depthOptions,
                    accentColor = accentColor,
                    onAfterSelect = { expandedSection = ModelPickerSection.NONE },
                    onOpenModelCatalog = onOpenModelCatalog,
                )
            }

            GlassModelRow(
                title = "Object ID / Detector",
                value = if (expandedSection == ModelPickerSection.OBJECT_ID) "$objectIdLabel ▴" else "$objectIdLabel ▾",
                description = "Detects people, mugs, pets & products to anchor Studio Lighting.",
                accentColor = accentColor,
                onClick = {
                    if (objectIdOptions.isNotEmpty()) {
                        expandedSection = if (expandedSection == ModelPickerSection.OBJECT_ID) ModelPickerSection.NONE else ModelPickerSection.OBJECT_ID
                    } else {
                        onCycleObjectId()
                    }
                },
            )
            if (expandedSection == ModelPickerSection.OBJECT_ID) {
                ModelOptionList(
                    options = objectIdOptions,
                    accentColor = accentColor,
                    onAfterSelect = { expandedSection = ModelPickerSection.NONE },
                    onOpenModelCatalog = onOpenModelCatalog,
                )
            }

            GlassModelRow(
                title = "Live Segmentation",
                value = if (expandedSection == ModelPickerSection.SEGMENTATION) "$segmentationLabel ▴" else "$segmentationLabel ▾",
                description = "Choose DIS-ISNet, ORMBG, MODNet, UniSal, Hair Seg, or Auto Best.",
                accentColor = accentColor,
                onClick = {
                    if (segmentationOptions.isNotEmpty()) {
                        expandedSection = if (expandedSection == ModelPickerSection.SEGMENTATION) ModelPickerSection.NONE else ModelPickerSection.SEGMENTATION
                    } else {
                        onCycleSegmentation()
                    }
                },
            )
            if (expandedSection == ModelPickerSection.SEGMENTATION) {
                ModelOptionList(
                    options = segmentationOptions,
                    accentColor = accentColor,
                    onAfterSelect = { expandedSection = ModelPickerSection.NONE },
                    onOpenModelCatalog = onOpenModelCatalog,
                )
            }

            GlassModelRow(
                title = "Depth in All Modes & Video",
                value = if (universalDepthEnabled) "ON" else "OFF",
                description = "Runs the active depth model across Normal, Pro, Modes & Video.",
                accentColor = accentColor,
                onClick = onToggleUniversalDepth,
            )
            GlassModelRow(
                title = "Subject Detail Boost (All Modes)",
                value = if (subjectDetailBoostEnabled) "ON" else "OFF",
                description = "Runs object/foreground detection & sharpens subject detail only when ON.",
                accentColor = accentColor,
                onClick = onToggleSubjectDetailBoost,
            )

            Spacer(modifier = Modifier.height(2.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.14f), thickness = 0.6.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.18f))
                    .border(0.8.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenModelCatalog)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Download / Manage All Models (★ Best Tags) →",
                    color = accentColor,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun ModelOptionList(
    options: List<ModelPickerOption>,
    accentColor: Color,
    onAfterSelect: () -> Unit,
    onOpenModelCatalog: () -> Unit,
) {
    val scroll = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 176.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.34f))
            .border(0.6.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
            .verticalScroll(scroll)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { opt ->
            val shape = RoundedCornerShape(8.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(
                        when {
                            opt.selected -> accentColor.copy(alpha = 0.22f)
                            opt.ready -> Color.White.copy(alpha = 0.06f)
                            else -> Color.White.copy(alpha = 0.02f)
                        },
                    )
                    .border(
                        width = 0.7.dp,
                        color = if (opt.selected) accentColor.copy(alpha = 0.85f) else Color.Transparent,
                        shape = shape,
                    )
                    .clickable {
                        if (opt.ready) {
                            opt.onSelect()
                            onAfterSelect()
                        } else {
                            onOpenModelCatalog()
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                opt.selected -> accentColor
                                opt.ready -> Color(0xFF4ADE80).copy(alpha = 0.85f)
                                else -> Color.White.copy(alpha = 0.22f)
                            },
                        ),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = opt.label,
                        color = if (opt.ready) Color.White else Color.White.copy(alpha = 0.55f),
                        fontSize = 10.5.sp,
                        fontWeight = if (opt.selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = opt.description,
                        color = Color.White.copy(alpha = 0.48f),
                        fontSize = 8.8.sp,
                        lineHeight = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when {
                        opt.selected -> "Active"
                        opt.ready -> "Use"
                        else -> "Get"
                    },
                    color = when {
                        opt.selected -> accentColor
                        opt.ready -> Color(0xFF4ADE80)
                        else -> Color.White.copy(alpha = 0.45f)
                    },
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun GlassModelRow(
    title: String,
    value: String,
    description: String,
    accentColor: Color,
    onClick: () -> Unit,
) {
    val rowShape = RoundedCornerShape(12.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.7.dp, Color.White.copy(alpha = 0.14f), rowShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = value,
                color = accentColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = description,
            color = Color.White.copy(alpha = 0.68f),
            fontSize = 9.5.sp,
            lineHeight = 12.sp,
        )
    }
}

/**
 * Self-contained viewfinder overlay bundle extracted from `M3CameraLayout` to stay well under
 * the 64 KB JVM bytecode limit per Compose lambda while keeping live recomposition isolated.
 */
@Composable
fun BoxScope.ViewfinderQuickOverlays(
    viewModel: com.hinnka.mycamera.viewmodel.CameraViewModel,
    vLightEnabled: Boolean,
    vLightDebugMode: Int,
    showQuickModelMenu: Boolean,
    onDismissQuickModelMenu: () -> Unit,
    onOpenModelCatalog: () -> Unit,
) {
    SmartLabOverlay(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(9f),
    )
    var minimapWideBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var minimapWidePendingRecycle by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var minimapLiveBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var minimapLivePendingRecycle by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    val minimapDisposedRef = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    DisposableEffect(Unit) {
        minimapDisposedRef.set(false)
        onDispose {
            minimapDisposedRef.set(true)
            minimapWideBitmap?.takeIf { !it.isRecycled }?.recycle()
            minimapWideBitmap = null
            minimapWidePendingRecycle?.takeIf { !it.isRecycled }?.recycle()
            minimapWidePendingRecycle = null
            minimapLiveBitmap?.takeIf { !it.isRecycled }?.recycle()
            minimapLiveBitmap = null
            minimapLivePendingRecycle?.takeIf { !it.isRecycled }?.recycle()
            minimapLivePendingRecycle = null
        }
    }
    val captureWideForMinimap = viewModel.zoomRatioByMain in 0.95f..1.85f
    val captureLiveForMinimap = viewModel.zoomRatioByMain >= 2.0f
    val minimapCameraId = viewModel.state.collectAsState().value.currentCameraId
    val minimapGen = remember { java.util.concurrent.atomic.AtomicInteger(0) }
    LaunchedEffect(minimapCameraId) {
        minimapGen.incrementAndGet()
        minimapWideBitmap = null
        minimapLiveBitmap = null
    }
    LaunchedEffect(captureLiveForMinimap) {
        if (!captureLiveForMinimap) {
            minimapLiveBitmap = null
        }
    }
    LaunchedEffect(captureWideForMinimap, captureLiveForMinimap, minimapCameraId) {
        if (!captureWideForMinimap && !captureLiveForMinimap) return@LaunchedEffect
        val myGen = minimapGen.get()
        var wideCaptured = false
        while (true) {
            val view = viewModel.glSurfaceView
            if (view != null && !minimapDisposedRef.get() && minimapGen.get() == myGen) {
                if (captureLiveForMinimap) {
                    view.captureNextPreviewFrame(160) { bmp ->
                        if (minimapDisposedRef.get() || minimapGen.get() != myGen) {
                            if (!bmp.isRecycled) bmp.recycle()
                            return@captureNextPreviewFrame
                        }
                        val toRecycle = minimapLivePendingRecycle
                        minimapLivePendingRecycle = minimapLiveBitmap
                        minimapLiveBitmap = bmp
                        if (toRecycle != null && toRecycle !== bmp && !toRecycle.isRecycled) {
                            toRecycle.recycle()
                        }
                    }
                    kotlinx.coroutines.delay(500L)
                } else if (captureWideForMinimap) {
                    if (!wideCaptured) {
                        wideCaptured = true
                        view.captureNextPreviewFrame(160) { bmp ->
                            if (minimapDisposedRef.get() || minimapGen.get() != myGen) {
                                if (!bmp.isRecycled) bmp.recycle()
                                return@captureNextPreviewFrame
                            }
                            val toRecycle = minimapWidePendingRecycle
                            minimapWidePendingRecycle = minimapWideBitmap
                            minimapWideBitmap = bmp
                            if (toRecycle != null && toRecycle !== bmp && !toRecycle.isRecycled) {
                                toRecycle.recycle()
                            }
                        }
                    }
                    kotlinx.coroutines.delay(1500L)
                    wideCaptured = false
                }
            } else {
                kotlinx.coroutines.delay(350L)
            }
        }
    }
    val activeMinimapBitmap = if (captureLiveForMinimap) {
        minimapLiveBitmap?.takeIf { !it.isRecycled }
    } else {
        minimapWideBitmap?.takeIf { !it.isRecycled }
    }
    val minimapIsLiveFallback = captureLiveForMinimap
    ZoomMinimapOverlay(
        zoomRatio = viewModel.zoomRatioByMain,
        previewBitmap = activeMinimapBitmap,
        isLiveCroppedFallback = minimapIsLiveFallback,
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(top = 104.dp, end = 14.dp)
            .zIndex(11f),
    )
    val cinemaProActive by com.hinnka.mycamera.video.CinemaProKit.state.collectAsState()
    val s25Config by com.hinnka.mycamera.camera.S25UltraStore.state.collectAsState()
    val s25Ctx = LocalContext.current
    val quickModelDepth by viewModel.liveDepthBackend.collectAsState()
    val quickModelScene by viewModel.autoSceneClassifier.state.collectAsState()
    val quickModelMask by viewModel.subjectMaskBackend.collectAsState()
    val quickModelProLab by com.hinnka.mycamera.camera.ProLabStore.state.collectAsState()
    val quickModelUfx by com.hinnka.mycamera.utils.UniversalEngineFxStore.state.collectAsState()
    LaunchedEffect(Unit) {
        com.hinnka.mycamera.camera.S25UltraStore.ensureLoaded(s25Ctx)
    }
    val activePillTopPadding = if (cinemaProActive.timecodeEnabled || cinemaProActive.telemetryBarEnabled) 128.dp else 88.dp
    DocCornerGuideOverlay(
        visible = s25Config.docCornerHighlightEnabled,
        modifier = Modifier.zIndex(7.5f),
    )
    ZoomLockBadge(
        visible = s25Config.highZoomStabilizerEnabled,
        locked = s25Config.zoomLockEngaged,
        zoomRatio = viewModel.zoomRatioByMain,
        onToggleLock = {
            com.hinnka.mycamera.camera.S25UltraStore.update { it.copy(zoomLockEngaged = !it.zoomLockEngaged) }
        },
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(top = 186.dp, end = 14.dp)
            .zIndex(11f),
    )
    FloatingShutterButton(
        visible = s25Config.floatingShutterEnabled,
        normX = s25Config.floatingShutterX,
        normY = s25Config.floatingShutterY,
        onPositionChanged = { fx, fy ->
            com.hinnka.mycamera.camera.S25UltraStore.update(s25Ctx) {
                it.copy(floatingShutterX = fx, floatingShutterY = fy)
            }
        },
        onShutterClick = { viewModel.capture() },
    )
    ActiveProLabModePill(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = activePillTopPadding)
            .zIndex(11f),
    )

    val depthOptions = remember(showQuickModelMenu, quickModelDepth) {
        if (!showQuickModelMenu) emptyList()
        else LiveDepthBackend.entries.map { backend ->
            ModelPickerOption(
                label = backend.label,
                description = backend.description,
                selected = backend == quickModelDepth,
                ready = backend.isReady(s25Ctx),
                onSelect = { viewModel.setLiveDepthBackend(backend) },
            )
        }
    }
    val objectIdOptions = remember(showQuickModelMenu, quickModelScene.backend) {
        if (!showQuickModelMenu) emptyList()
        else SceneDetectorBackend.entries.map { backend ->
            ModelPickerOption(
                label = backend.label,
                description = backend.description,
                selected = backend == quickModelScene.backend,
                ready = backend.isReady(s25Ctx),
                onSelect = { viewModel.setSceneDetectorBackend(backend) },
            )
        }
    }
    val segmentationOptions = remember(showQuickModelMenu, quickModelMask) {
        if (!showQuickModelMenu) emptyList()
        else SubjectMaskBackend.entries.map { backend ->
            ModelPickerOption(
                label = backend.label,
                description = backend.description,
                selected = backend == quickModelMask,
                ready = backend.isReady(s25Ctx),
                onSelect = { viewModel.setSubjectMaskBackend(backend) },
            )
        }
    }

    GlassModelSelectorDropdown(
        visible = showQuickModelMenu,
        accentColor = Color(0xFFFFB703),
        depthLabel = quickModelDepth.label,
        objectIdLabel = quickModelScene.backend.label,
        segmentationLabel = quickModelMask.label,
        depthOptions = depthOptions,
        objectIdOptions = objectIdOptions,
        segmentationOptions = segmentationOptions,
        universalDepthEnabled = quickModelProLab.universalDepthEnabled,
        subjectDetailBoostEnabled = quickModelUfx.subjectDetailBoost,
        onCycleDepth = {
            val all = LiveDepthBackend.entries
            val cur = viewModel.liveDepthBackend.value
            viewModel.setLiveDepthBackend(all[(all.indexOf(cur) + 1) % all.size])
        },
        onCycleObjectId = {
            val all = SceneDetectorBackend.entries
            val cur = viewModel.autoSceneClassifier.state.value.backend
            viewModel.setSceneDetectorBackend(all[(all.indexOf(cur) + 1) % all.size])
        },
        onCycleSegmentation = {
            viewModel.cycleSubjectMaskBackend()
        },
        onToggleUniversalDepth = {
            viewModel.toggleUniversalDepthModel()
        },
        onToggleSubjectDetailBoost = {
            viewModel.setSubjectDetailBoost(!quickModelUfx.subjectDetailBoost)
        },
        onOpenModelCatalog = onOpenModelCatalog,
        onDismiss = onDismissQuickModelMenu,
        modifier = Modifier
            .align(Alignment.TopStart)
            .padding(top = 128.dp, start = 14.dp, end = 14.dp)
            .zIndex(21f),
    )
}
