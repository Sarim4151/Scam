package com.hinnka.mycamera.ui.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex

/**
 * Sleek frosted-glass viewfinder dropdown replacing the old Auto Scene pill.
 * Lets users switch Depth, Object ID, and Segmentation models directly over the live
 * preview with clear explanations of what each model does — zero trip to Settings needed.
 */
@Composable
fun GlassModelSelectorDropdown(
    visible: Boolean,
    accentColor: Color,
    depthLabel: String,
    objectIdLabel: String,
    segmentationLabel: String,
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
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 260.dp, max = 330.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xA60E1015))
                .border(0.9.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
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
                value = depthLabel,
                description = "Drives 3D surface normals, tight object wireframe mesh & portrait bokeh.",
                accentColor = accentColor,
                onClick = onCycleDepth,
            )
            GlassModelRow(
                title = "Object ID / Detector",
                value = objectIdLabel,
                description = "Detects people, mugs, pets & products to anchor Studio Lighting.",
                accentColor = accentColor,
                onClick = onCycleObjectId,
            )
            GlassModelRow(
                title = "Live Segmentation",
                value = segmentationLabel,
                description = "Cuts out foreground subjects & hair cleanly from the background.",
                accentColor = accentColor,
                onClick = onCycleSegmentation,
            )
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
private fun GlassModelRow(
    title: String,
    value: String,
    description: String,
    accentColor: Color,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.6.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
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
            Text(
                text = "$value ↻",
                color = accentColor,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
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
    val meshSubjectState by viewModel.subjectAwareLightingEngine.state.collectAsState()
    val mediaPipeFaceState by com.hinnka.mycamera.ml.MediaPipeFaceMeshEngine.state.collectAsState()
    FaceMeshOverlay(
        visible = vLightEnabled && vLightDebugMode == 3,
        centroidX = meshSubjectState.centroidX,
        centroidY = meshSubjectState.centroidY,
        hasSubject = meshSubjectState.hasSubject,
        usingMask = meshSubjectState.usingMlKitMask,
        mediaPipeFaces = mediaPipeFaceState.faces,
        modifier = Modifier
            .fillMaxSize()
            .zIndex(8.5f),
    )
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
    LaunchedEffect(captureWideForMinimap, captureLiveForMinimap) {
        while (true) {
            val view = viewModel.glSurfaceView
            if (view != null && !minimapDisposedRef.get()) {
                if (captureWideForMinimap) {
                    view.captureNextPreviewFrame(160) { bmp ->
                        if (minimapDisposedRef.get()) {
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
                    kotlinx.coroutines.delay(450L)
                } else if (captureLiveForMinimap) {
                    view.captureNextPreviewFrame(160) { bmp ->
                        if (minimapDisposedRef.get()) {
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
                    kotlinx.coroutines.delay(250L)
                } else {
                    kotlinx.coroutines.delay(500L)
                }
            } else {
                kotlinx.coroutines.delay(500L)
            }
        }
    }
    val activeMinimapBitmap = minimapWideBitmap?.takeIf { !it.isRecycled }
        ?: minimapLiveBitmap?.takeIf { !it.isRecycled }
    val minimapIsLiveFallback = minimapWideBitmap?.let { it.isRecycled } ?: true
    ZoomMinimapOverlay(
        zoomRatio = viewModel.zoomRatioByMain,
        previewBitmap = activeMinimapBitmap,
        isLiveCroppedFallback = minimapIsLiveFallback,
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(top = 88.dp, end = 14.dp)
            .zIndex(10f),
    )
    val cinemaProActive by com.hinnka.mycamera.video.CinemaProKit.state.collectAsState()
    val s25Config by com.hinnka.mycamera.camera.S25UltraStore.state.collectAsState()
    val quickModelDepth by viewModel.liveDepthBackend.collectAsState()
    val quickModelScene by viewModel.autoSceneClassifier.state.collectAsState()
    val quickModelMask by viewModel.subjectMaskBackend.collectAsState()
    val quickModelProLab by com.hinnka.mycamera.camera.ProLabStore.state.collectAsState()
    val quickModelUfx by com.hinnka.mycamera.utils.UniversalEngineFxStore.state.collectAsState()
    val s25Ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        com.hinnka.mycamera.camera.S25UltraStore.ensureLoaded(s25Ctx)
    }
    val activePillTopPadding = if (cinemaProActive.timecodeEnabled || cinemaProActive.telemetryBarEnabled) 128.dp else 88.dp
    // Sleek frosted-glass 1-tap viewfinder pill for opt-in Subject Detail Boost
    val subjectBoostOn = quickModelUfx.subjectDetailBoost
    val boostAccent = Color(0xFFFFB703)
    Row(
        modifier = Modifier
            .align(Alignment.TopStart)
            .padding(top = 128.dp, start = 14.dp)
            .zIndex(10f)
            .clip(RoundedCornerShape(50))
            .background(if (subjectBoostOn) boostAccent.copy(alpha = 0.24f) else Color(0x880E1015))
            .border(
                width = 0.8.dp,
                color = if (subjectBoostOn) boostAccent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.22f),
                shape = RoundedCornerShape(50),
            )
            .clickable {
                com.hinnka.mycamera.utils.UniversalEngineFxStore.update {
                    it.copy(subjectDetailBoost = !it.subjectDetailBoost)
                }
            }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = if (subjectBoostOn) "● Subject+ ON" else "○ Subject+",
            color = if (subjectBoostOn) boostAccent else Color.White.copy(alpha = 0.86f),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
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
    GlassModelSelectorDropdown(
        visible = showQuickModelMenu,
        accentColor = Color(0xFFFFB703),
        depthLabel = quickModelDepth.label,
        objectIdLabel = quickModelScene.backend.label,
        segmentationLabel = quickModelMask.label,
        universalDepthEnabled = quickModelProLab.universalDepthEnabled,
        subjectDetailBoostEnabled = quickModelUfx.subjectDetailBoost,
        onCycleDepth = {
            val all = com.hinnka.mycamera.ml.LiveDepthBackend.entries
            val cur = viewModel.liveDepthBackend.value
            viewModel.setLiveDepthBackend(all[(all.indexOf(cur) + 1) % all.size])
        },
        onCycleObjectId = {
            val all = com.hinnka.mycamera.ml.SceneDetectorBackend.entries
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
            com.hinnka.mycamera.utils.UniversalEngineFxStore.update { it.copy(subjectDetailBoost = !it.subjectDetailBoost) }
        },
        onOpenModelCatalog = onOpenModelCatalog,
        onDismiss = onDismissQuickModelMenu,
        modifier = Modifier
            .align(Alignment.TopStart)
            .padding(top = 128.dp, start = 14.dp, end = 14.dp)
            .zIndex(18f),
    )
}

