package com.hinnka.mycamera.ui.camera

import android.hardware.camera2.CameraCharacteristics
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.camera.DeviceCapabilityProfile
import com.hinnka.mycamera.ui.theme.RangefinderColors
import com.hinnka.mycamera.ui.theme.RangefinderTypography
import com.hinnka.mycamera.ui.theme.rangefinderPillSurface
import kotlin.math.abs
import kotlin.math.roundToInt

enum class RangefinderModeTab(val label: String) {
    STREET("STREET"),
    PHOTO("PHOTO"),
    PRO("PRO"),
    PORTRAIT("PORTRAIT"),
    CINEMA("CINEMA"),
    MORE("MORE ▴"),
}

data class RangefinderDialItem(
    val key: String,
    val label: String,
    val valueText: String,
    val selected: Boolean,
)

@Composable
fun RangefinderQuickDialStrip(
    items: List<RangefinderDialItem>,
    showTickRuler: Boolean,
    accentColor: Color,
    onSelectItem: (String) -> Unit,
    onTickStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    var dragAccum by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (showTickRuler) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 4.dp)
                    .height(28.dp)
                    .rangefinderPillSurface(accentActive = true, accentColor = accentColor)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures { change, dragAmount ->
                            change.consume()
                            dragAccum += dragAmount
                            val threshold = 16f
                            if (abs(dragAccum) >= threshold) {
                                val steps = (dragAccum / threshold).roundToInt()
                                dragAccum -= steps * threshold
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onTickStep(steps)
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(16.dp).padding(horizontal = 16.dp)) {
                    val count = 25
                    val stepX = size.width / (count - 1)
                    for (i in 0 until count) {
                        val x = i * stepX
                        val isCenter = i == count / 2
                        val top = if (isCenter) 0f else if (i % 4 == 0) 4f else 8f
                        drawLine(
                            color = if (isCenter) accentColor else RangefinderColors.MutedSecondary,
                            start = androidx.compose.ui.geometry.Offset(x, top),
                            end = androidx.compose.ui.geometry.Offset(x, size.height),
                            strokeWidth = if (isCenter) 2.5f else 1.2f,
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            items.forEach { item ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (item.selected) accentColor.copy(alpha = 0.14f)
                            else RangefinderColors.SmokedGlassSurface,
                        )
                        .border(
                            width = 1.dp,
                            color = if (item.selected) accentColor else RangefinderColors.HairlineBorder,
                            shape = RoundedCornerShape(10.dp),
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectItem(item.key)
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = item.label,
                        fontSize = 9.sp,
                        color = RangefinderColors.MutedSecondary,
                    )
                    Text(
                        text = item.valueText,
                        style = RangefinderTypography.TabularTelemetry,
                        color = if (item.selected) accentColor else RangefinderColors.PrimaryText,
                    )
                }
            }
        }
    }
}

@Composable
fun RangefinderLensArc(
    activeCameraId: String,
    accentColor: Color,
    onSelectCameraId: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val lenses = remember {
        DeviceCapabilityProfile.current()?.lenses
            ?.filter { it.lensFacing == CameraCharacteristics.LENS_FACING_BACK }
            ?.distinctBy { it.cameraId }
            .orEmpty()
    }
    if (lenses.isEmpty()) return

    Row(
        modifier = modifier
            .rangefinderPillSurface(accentColor = accentColor)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        lenses.take(5).forEach { lens ->
            val selected = lens.cameraId == activeCameraId
            val mm = lens.focalLengths.firstOrNull()?.let { "${(it * 4.5f).roundToInt()}mm" } ?: "Cam ${lens.cameraId}"
            Text(
                text = mm,
                style = RangefinderTypography.TabularTelemetry,
                color = if (selected) accentColor else RangefinderColors.PrimaryText,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (selected) accentColor.copy(alpha = 0.16f)
                        else RangefinderColors.ObsidianBlack.copy(alpha = 0.3f),
                    )
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectCameraId(lens.cameraId)
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
fun RangefinderDualRingShutter(
    captureProgress: Float?,
    highlightClipWarning: Boolean,
    accentColor: Color,
    onShutterClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onEngineToggleClick: () -> Unit,
    engineBadge: String,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    var pressed by remember { mutableStateOf(false) }
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "ShutterRecoil",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(RangefinderColors.SmokedGlassSurface)
                .border(1.dp, RangefinderColors.HairlineBorder, CircleShape)
                .clickable(onClick = onGalleryClick),
            contentAlignment = Alignment.Center,
        ) {
            Text("GAL", style = RangefinderTypography.TabularTelemetry, fontSize = 10.sp)
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .scale(pressScale)
                    .clickable {
                        pressed = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onShutterClick()
                        pressed = false
                    },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(72.dp)) {
                    drawCircle(
                        color = RangefinderColors.HairlineBorder,
                        style = Stroke(width = 3.dp.toPx()),
                    )
                    if (captureProgress != null && captureProgress > 0f) {
                        drawArc(
                            color = accentColor,
                            startAngle = -90f,
                            sweepAngle = 360f * captureProgress.coerceIn(0f, 1f),
                            useCenter = false,
                            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(RangefinderColors.PrimaryText)
                        .border(2.dp, RangefinderColors.ObsidianBlack, CircleShape),
                )
            }
            // Tiny highlight-clip indicator dot beside the ring
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(
                        if (highlightClipWarning) Color(0xFFFF3B30)
                        else RangefinderColors.HairlineBorder,
                    ),
            )
        }

        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(RangefinderColors.SmokedGlassSurface)
                .border(1.dp, accentColor.copy(alpha = 0.7f), CircleShape)
                .clickable(onClick = onEngineToggleClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(engineBadge, style = RangefinderTypography.TabularTelemetry, fontSize = 9.sp)
        }
    }
}

@Composable
fun RangefinderModeRail(
    activeTab: RangefinderModeTab,
    accentColor: Color,
    onSelectTab: (RangefinderModeTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val mainTabs = remember {
        RangefinderModeTab.entries.filter { it != RangefinderModeTab.MORE }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Modern centered floating pill-capsule mode switcher with horizontal scroll
        androidx.compose.foundation.lazy.LazyRow(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f, fill = false)
                .clip(RoundedCornerShape(50))
                .background(Color(0xE6111111))
                .border(1.dp, Color(0xFF2A2A2A), RoundedCornerShape(50))
                .padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            items(mainTabs.size) { idx ->
                val tab = mainTabs[idx]
                val selected = tab == activeTab
                Text(
                    text = tab.label,
                    style = RangefinderTypography.ModeLabel,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) Color(0xFF0A0A0A) else RangefinderColors.PrimaryText.copy(alpha = 0.72f),
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) accentColor else Color.Transparent)
                        .clickable { onSelectTab(tab) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        // Dedicated MORE drawer pill
        val moreSelected = activeTab == RangefinderModeTab.MORE
        Text(
            text = "MORE",
            style = RangefinderTypography.ModeLabel,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (moreSelected) Color(0xFF0A0A0A) else RangefinderColors.PrimaryText,
            maxLines = 1,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (moreSelected) accentColor else Color(0xE6111111))
                .border(
                    1.dp,
                    if (moreSelected) accentColor else Color(0xFF2A2A2A),
                    RoundedCornerShape(50),
                )
                .clickable { onSelectTab(RangefinderModeTab.MORE) }
                .padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

data class PinnedToolPill(
    val id: String,
    val label: String,
    val valueText: String,
    val onCycle: () -> Unit,
    val onDismiss: () -> Unit,
)

/**
 * Compact frosted-glass pill strip pinned directly on the viewfinder whenever any tool
 * from the `•••` Bento menu is active. Tap a pill to cycle its options live while viewing
 * the scene; tap `×` to turn it off and remove it from the strip.
 */
@Composable
fun RangefinderActiveToolsBar(
    tools: List<PinnedToolPill>,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    if (tools.isEmpty()) return
    val haptic = LocalHapticFeedback.current

    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        contentPadding = PaddingValues(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(tools, key = { it.id }) { tool ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0x99121212))
                    .border(1.dp, accentColor.copy(alpha = 0.72f), RoundedCornerShape(50))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        tool.onCycle()
                    }
                    .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(accentColor),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${tool.label}: ",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = RangefinderColors.PrimaryText.copy(alpha = 0.80f),
                )
                Text(
                    text = tool.valueText,
                    style = RangefinderTypography.TabularTelemetry,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            tool.onDismiss()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Turn off ${tool.label}",
                        tint = Color.White,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun RangefinderMoreBentoSheet(
    visible: Boolean,
    macroEnabled: Boolean,
    nightLabel: String,
    virtualNdLabel: String,
    teleprompterEnabled: Boolean,
    liveCompositeActive: Boolean = false,
    multiExposureLabel: String = "OFF",
    redNightUiEnabled: Boolean = false,
    virtualLightingEnabled: Boolean = false,
    focusPeakingEnabled: Boolean = false,
    exposurePriorityLabel: String = "M",
    hyperfocalLabel: String = "H --",
    vintageBokehLabel: String = "Off",
    smartFrameLabel: String = "Off",
    autoUprightEnabled: Boolean = false,
    accentColor: Color,
    onMacroClick: () -> Unit,
    onNightClick: () -> Unit,
    onVirtualNdClick: () -> Unit,
    onFocusBracketClick: () -> Unit,
    onIntervalClick: () -> Unit,
    onTeleprompterClick: () -> Unit,
    onLiveCompositeClick: () -> Unit = {},
    onMultiExposureClick: () -> Unit = {},
    onRedNightUiClick: () -> Unit = {},
    onVirtualLightingClick: () -> Unit = {},
    onFocusPeakingClick: () -> Unit = {},
    onExposurePriorityClick: () -> Unit = {},
    onVintageBokehClick: () -> Unit = {},
    onSmartFrameClick: () -> Unit = {},
    onAutoUprightClick: () -> Unit = {},
    onExportCubeLutClick: () -> Unit = {},
    onImportDepthModelClick: () -> Unit = {},
    hdrBracketEnabled: Boolean = false,
    onHdrBracketClick: () -> Unit = {},
    onLensCalibrateClick: () -> Unit = {},
    micLabel: String = "Internal",
    micExternal: Boolean = false,
    onMicRefreshClick: () -> Unit = {},
    onBankLoadClick: (com.hinnka.mycamera.camera.CustomShootingBanks.BankSlot) -> Unit = {},
    onBankSaveClick: (com.hinnka.mycamera.camera.CustomShootingBanks.BankSlot) -> Unit = {},
    zeroDceEnabled: Boolean = false,
    neuralWbEnabled: Boolean = false,
    restorationBackendLabel: String = ".tflite 2GB",
    onZeroDceClick: () -> Unit = {},
    onNeuralWbClick: () -> Unit = {},
    onImportRestorationClick: () -> Unit = {},
    onModelCatalogClick: () -> Unit = {},
    depthModelEnabled: Boolean = false,
    depthModelLabel: String = "OFF",
    onDepthModelClick: () -> Unit = {},
    liveDepthBackend: com.hinnka.mycamera.ml.LiveDepthBackend = com.hinnka.mycamera.ml.LiveDepthBackend.AUTO_FAST,
    onSelectLiveDepthBackend: (com.hinnka.mycamera.ml.LiveDepthBackend) -> Unit = {},
    subjectMaskBackend: com.hinnka.mycamera.ml.SubjectMaskBackend = com.hinnka.mycamera.ml.SubjectMaskBackend.AUTO_BEST,
    onSelectSubjectMaskBackend: (com.hinnka.mycamera.ml.SubjectMaskBackend) -> Unit = {},
    sceneDetectorBackend: com.hinnka.mycamera.ml.SceneDetectorBackend = com.hinnka.mycamera.ml.SceneDetectorBackend.ML_KIT_FAST,
    onSelectSceneDetectorBackend: (com.hinnka.mycamera.ml.SceneDetectorBackend) -> Unit = {},
    colorSliceActive: Boolean = false,
    onColorSliceClick: () -> Unit = {},
    colorScienceActive: Boolean = true,
    onColorScienceClick: () -> Unit = {},
    analogModeLabel: String = "Off",
    analogModeActive: Boolean = false,
    onAnalogModeClick: () -> Unit = {},
    liveDepthBokehEnabled: Boolean = false,
    onLiveDepthBokehClick: () -> Unit = {},
    lensCorrectionEnabled: Boolean = false,
    onLensCorrectionClick: () -> Unit = {},
    astroStackLabel: String = "Astro Sigma-Clip",
    onAstroStackClick: () -> Unit = {},
    onMatchLookClick: () -> Unit = {},
    aebLabel: String = "OFF",
    onAebClick: () -> Unit = {},
    blinkiesEnabled: Boolean = false,
    onBlinkiesClick: () -> Unit = {},
    zoomRampLabel: String = "OFF",
    onZoomRampClick: () -> Unit = {},
    rackFocusLabel: String = "OFF",
    onRackFocusClick: () -> Unit = {},
    cineGuideLabel: String = "OFF",
    onCineGuideClick: () -> Unit = {},
    autoZoomSrEnabled: Boolean = false,
    onAutoZoomSrClick: () -> Unit = {},
    autoSuperResEnabled: Boolean = false,
    onAutoSuperResClick: () -> Unit = {},
    sceneModesLabel: String = "26 Modes",
    sceneModesActive: Boolean = false,
    onSceneModesClick: () -> Unit = {},
    benchmarkRunning: Boolean = false,
    benchmarkLastSummary: String = "No run yet",
    onBenchmarkClick: () -> Unit = {},
    onExportBenchmarkClick: () -> Unit = {},
    proLabActiveCount: Int = 0,
    onProLabClick: () -> Unit = {},
    onClose: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { it },
        exit = slideOutVertically { it },
        modifier = modifier,
    ) {
        val scrollState = rememberScrollState()
        val openModelPickerState = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
        val depthContext = androidx.compose.ui.platform.LocalContext.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(Color(0xEB101010))
                .border(1.dp, Color(0xFF2A2A2A), RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Handle + hint header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "TOOLS • Active items pin to viewfinder",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = RangefinderColors.MutedSecondary,
                )
                Text(
                    text = "Done",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onClose)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoCell("Scene Modes", sceneModesLabel, sceneModesActive, accentColor, onSceneModesClick, Modifier.weight(1f))
                BentoCell("Lighting Studio", if (virtualLightingEnabled) "ON" else "Open", virtualLightingEnabled, accentColor, onVirtualLightingClick, Modifier.weight(1f))
                BentoCell("Focus Peaking", if (focusPeakingEnabled) "ON" else "OFF", focusPeakingEnabled, accentColor, onFocusPeakingClick, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoCell("Priority", "$exposurePriorityLabel • $hyperfocalLabel", exposurePriorityLabel != "M", accentColor, onExposurePriorityClick, Modifier.weight(1f))
                BentoCell("Macro", if (macroEnabled) "ON" else "OFF", macroEnabled, accentColor, onMacroClick, Modifier.weight(1f))
                BentoCell("Night / Astro", nightLabel, false, accentColor, onNightClick, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoCell("Virtual ND", virtualNdLabel, virtualNdLabel != "Off", accentColor, onVirtualNdClick, Modifier.weight(1f))
                BentoCell("Vintage Bokeh", vintageBokehLabel, vintageBokehLabel != "Off", accentColor, onVintageBokehClick, Modifier.weight(1f))
                BentoCell("EXIF Frame", smartFrameLabel, smartFrameLabel != "Off", accentColor, onSmartFrameClick, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoCell("Auto Upright", if (autoUprightEnabled) "ON" else "OFF", autoUprightEnabled, accentColor, onAutoUprightClick, Modifier.weight(1f))
                BentoCell("Live Comp.", if (liveCompositeActive) "REC" else "Start", liveCompositeActive, accentColor, onLiveCompositeClick, Modifier.weight(1f))
                BentoCell("Multi-Exp.", multiExposureLabel, multiExposureLabel != "OFF", accentColor, onMultiExposureClick, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoCell("Focus Bracket", "Setup", false, accentColor, onFocusBracketClick, Modifier.weight(1f))
                BentoCell("Interval", "Setup", false, accentColor, onIntervalClick, Modifier.weight(1f))
                BentoCell("Export .cube", "33³ LUT", false, accentColor, onExportCubeLutClick, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoCell("Depth Model", depthModelLabel, depthModelEnabled, accentColor, onDepthModelClick, Modifier.weight(1f))
                BentoCell(
                    "Depth Engine",
                    liveDepthBackend.label.substringBefore(" ("),
                    openModelPickerState.value == "DEPTH" || liveDepthBackend != com.hinnka.mycamera.ml.LiveDepthBackend.AUTO_FAST,
                    accentColor,
                    { openModelPickerState.value = if (openModelPickerState.value == "DEPTH") null else "DEPTH" },
                    Modifier.weight(1f),
                )
                BentoCell("Depth Bokeh", if (liveDepthBokehEnabled) "ON" else "OFF", liveDepthBokehEnabled, accentColor, onLiveDepthBokehClick, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoCell(
                    "Mask Model",
                    subjectMaskBackend.label.substringBefore(" ("),
                    openModelPickerState.value == "MASK" || subjectMaskBackend != com.hinnka.mycamera.ml.SubjectMaskBackend.AUTO_BEST,
                    accentColor,
                    { openModelPickerState.value = if (openModelPickerState.value == "MASK") null else "MASK" },
                    Modifier.weight(1f),
                )
                BentoCell(
                    "Scene Model",
                    sceneDetectorBackend.label.substringBefore(" ("),
                    openModelPickerState.value == "SCENE" || sceneDetectorBackend != com.hinnka.mycamera.ml.SceneDetectorBackend.ML_KIT_FAST,
                    accentColor,
                    { openModelPickerState.value = if (openModelPickerState.value == "SCENE") null else "SCENE" },
                    Modifier.weight(1f),
                )
                BentoCell("AI Restore", restorationBackendLabel, false, accentColor, onImportRestorationClick, Modifier.weight(1f))
            }
            AnimatedVisibility(visible = openModelPickerState.value == "DEPTH") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    com.hinnka.mycamera.ml.LiveDepthBackend.entries.forEach { backend ->
                        val ready = backend.isReady(depthContext)
                        val selected = backend == liveDepthBackend
                        val shortName = backend.label.substringBefore(" (")
                        Text(
                            text = when {
                                selected -> "✓ $shortName"
                                ready -> shortName
                                else -> "↓ $shortName"
                            },
                            color = when {
                                selected -> Color.Black
                                ready -> Color.White
                                else -> Color.White.copy(alpha = 0.55f)
                            },
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) accentColor else Color(0xFF1F1F24))
                                .border(1.dp, if (selected) accentColor else Color(0xFF33333B), RoundedCornerShape(50))
                                .clickable {
                                    if (ready) {
                                        onSelectLiveDepthBackend(backend)
                                        openModelPickerState.value = null
                                    } else {
                                        onModelCatalogClick()
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
            AnimatedVisibility(visible = openModelPickerState.value == "MASK") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    com.hinnka.mycamera.ml.SubjectMaskBackend.entries.forEach { backend ->
                        val ready = backend.isReady(depthContext)
                        val selected = backend == subjectMaskBackend
                        val shortName = backend.label.substringBefore(" (")
                        Text(
                            text = when {
                                selected -> "✓ $shortName"
                                ready -> shortName
                                else -> "↓ $shortName"
                            },
                            color = when {
                                selected -> Color.Black
                                ready -> Color.White
                                else -> Color.White.copy(alpha = 0.55f)
                            },
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) accentColor else Color(0xFF1F1F24))
                                .border(1.dp, if (selected) accentColor else Color(0xFF33333B), RoundedCornerShape(50))
                                .clickable {
                                    if (ready) {
                                        onSelectSubjectMaskBackend(backend)
                                        openModelPickerState.value = null
                                    } else {
                                        onModelCatalogClick()
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
            AnimatedVisibility(visible = openModelPickerState.value == "SCENE") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    com.hinnka.mycamera.ml.SceneDetectorBackend.entries.forEach { backend ->
                        val ready = backend.isReady(depthContext)
                        val selected = backend == sceneDetectorBackend
                        val shortName = backend.label.substringBefore(" (")
                        Text(
                            text = when {
                                selected -> "✓ $shortName"
                                ready -> shortName
                                else -> "↓ $shortName"
                            },
                            color = when {
                                selected -> Color.Black
                                ready -> Color.White
                                else -> Color.White.copy(alpha = 0.55f)
                            },
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) accentColor else Color(0xFF1F1F24))
                                .border(1.dp, if (selected) accentColor else Color(0xFF33333B), RoundedCornerShape(50))
                                .clickable {
                                    if (ready) {
                                        onSelectSceneDetectorBackend(backend)
                                        openModelPickerState.value = null
                                    } else {
                                        onModelCatalogClick()
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoCell("Import Depth", ".tflite 2GB", false, accentColor, onImportDepthModelClick, Modifier.weight(1f))
                BentoCell("Lens Cal.", "Gray Card", false, accentColor, onLensCalibrateClick, Modifier.weight(1f))
                BentoCell("Mic Input", micLabel, micExternal, accentColor, onMicRefreshClick, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoCell("Model Links", "Download", false, accentColor, onModelCatalogClick, Modifier.weight(1f))
                BentoCell("Teleprompter", if (teleprompterEnabled) "ON" else "OFF", teleprompterEnabled, accentColor, onTeleprompterClick, Modifier.weight(1f))
                BentoCell("HDR+ Bracket", if (hdrBracketEnabled) "ON" else "OFF", hdrBracketEnabled, accentColor, onHdrBracketClick, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoCell("Lens Corr.", if (lensCorrectionEnabled) "ON" else "OFF", lensCorrectionEnabled, accentColor, onLensCorrectionClick, Modifier.weight(1f))
                BentoCell("Astro Mode", astroStackLabel, false, accentColor, onAstroStackClick, Modifier.weight(1f))
                BentoCell("Match Look", "Photo → .cube", false, accentColor, onMatchLookClick, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoCell("Blinkies", if (blinkiesEnabled) "R/B ON" else "OFF", blinkiesEnabled, accentColor, onBlinkiesClick, Modifier.weight(1f))
                BentoCell("Zoom Ramp", zoomRampLabel, zoomRampLabel != "OFF", accentColor, onZoomRampClick, Modifier.weight(1f))
                BentoCell("Rack Focus", rackFocusLabel, rackFocusLabel != "OFF", accentColor, onRackFocusClick, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoCell("Cine Guide", cineGuideLabel, cineGuideLabel != "OFF", accentColor, onCineGuideClick, Modifier.weight(1f))
                BentoCell("Auto Zoom SR", if (autoZoomSrEnabled) ">3x AI" else "OFF", autoZoomSrEnabled, accentColor, onAutoZoomSrClick, Modifier.weight(1f))
                BentoCell("Auto ESRGAN", if (autoSuperResEnabled) "ON • Auto" else "OFF", autoSuperResEnabled, accentColor, onAutoSuperResClick, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoCell("Red Night", if (redNightUiEnabled) "ON" else "OFF", redNightUiEnabled, Color(0xFFFF3B30), onRedNightUiClick, Modifier.weight(1f))
                BentoCell("Zero-DCE", if (zeroDceEnabled) "ON" else "OFF", zeroDceEnabled, accentColor, onZeroDceClick, Modifier.weight(1f))
                BentoCell("Neural AWB", if (neuralWbEnabled) "ON" else "OFF", neuralWbEnabled, accentColor, onNeuralWbClick, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoCell("AEB Bracket", aebLabel, aebLabel != "OFF", accentColor, onAebClick, Modifier.weight(1f))
                BentoCell("ColorSlice", if (colorSliceActive) "ON • Live" else "6-Vector", colorSliceActive, accentColor, onColorSliceClick, Modifier.weight(1f))
                BentoCell("Color Sci.", if (colorScienceActive) "6-Stage" else "OFF", colorScienceActive, accentColor, onColorScienceClick, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.hinnka.mycamera.camera.CustomShootingBanks.BankSlot.entries.forEach { slot ->
                    BentoCell("Load ${slot.label}", "Tap", false, accentColor, { onBankLoadClick(slot) }, Modifier.weight(1f))
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.hinnka.mycamera.camera.CustomShootingBanks.BankSlot.entries.forEach { slot ->
                    BentoCell("Save ${slot.label}", "Store", false, accentColor, { onBankSaveClick(slot) }, Modifier.weight(1f))
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoCell("Analog Modes", analogModeLabel, analogModeActive, accentColor, onAnalogModeClick, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoCell(
                    "Auto Benchmark",
                    if (benchmarkRunning) "Running..." else "Test All + Save",
                    benchmarkRunning,
                    accentColor,
                    onBenchmarkClick,
                    Modifier.weight(1f),
                )
                BentoCell(
                    "Export Report",
                    benchmarkLastSummary,
                    false,
                    accentColor,
                    onExportBenchmarkClick,
                    Modifier.weight(1f),
                )
                BentoCell(
                    "Pro Lab (43)",
                    if (proLabActiveCount > 0) "$proLabActiveCount ON" else "Open",
                    proLabActiveCount > 0,
                    accentColor,
                    onProLabClick,
                    Modifier.weight(1f),
                )
            }
            }
        }
    }
}

@Composable
private fun BentoCell(
    title: String,
    subtitle: String,
    active: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (active) accentColor.copy(alpha = 0.16f)
                else RangefinderColors.SmokedGlassSurface,
            )
            .border(
                width = 1.dp,
                color = if (active) accentColor else RangefinderColors.HairlineBorder,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Text(title, color = RangefinderColors.PrimaryText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            subtitle,
            style = RangefinderTypography.TabularTelemetry,
            color = if (active) accentColor else RangefinderColors.MutedSecondary,
        )
    }
}
