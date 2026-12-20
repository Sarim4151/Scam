package com.hinnka.mycamera.ui.camera

import android.hardware.camera2.CameraCharacteristics
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
                    .rangefinderPillSurface(accentActive = true)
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
                            color = if (isCenter) RangefinderColors.AnodizedVermilion else RangefinderColors.MutedSecondary,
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
                            if (item.selected) RangefinderColors.AnodizedVermilion.copy(alpha = 0.14f)
                            else RangefinderColors.SmokedGlassSurface,
                        )
                        .border(
                            width = 1.dp,
                            color = if (item.selected) RangefinderColors.AnodizedVermilion else RangefinderColors.HairlineBorder,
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
                        color = if (item.selected) RangefinderColors.AnodizedVermilion else RangefinderColors.PrimaryText,
                    )
                }
            }
        }
    }
}

@Composable
fun RangefinderLensArc(
    activeCameraId: String,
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
            .rangefinderPillSurface()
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
                color = if (selected) RangefinderColors.AnodizedVermilion else RangefinderColors.PrimaryText,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (selected) RangefinderColors.AnodizedVermilion.copy(alpha = 0.16f)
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
    onShutterClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onEngineToggleClick: () -> Unit,
    engineBadge: String,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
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

        Box(
            modifier = Modifier
                .size(72.dp)
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onShutterClick()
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
                        color = RangefinderColors.AnodizedVermilion,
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

        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(RangefinderColors.SmokedGlassSurface)
                .border(1.dp, RangefinderColors.AnodizedVermilion.copy(alpha = 0.7f), CircleShape)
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
    onSelectTab: (RangefinderModeTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(RangefinderColors.ObsidianBlack)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RangefinderModeTab.entries.forEach { tab ->
            val selected = tab == activeTab
            Text(
                text = tab.label,
                style = RangefinderTypography.ModeLabel,
                color = if (selected) RangefinderColors.AnodizedVermilion else RangefinderColors.MutedSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSelectTab(tab) }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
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
    onMacroClick: () -> Unit,
    onNightClick: () -> Unit,
    onVirtualNdClick: () -> Unit,
    onFocusBracketClick: () -> Unit,
    onIntervalClick: () -> Unit,
    onTeleprompterClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { it },
        exit = slideOutVertically { it },
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(RangefinderColors.FrostedSheetSurface)
                .border(1.dp, RangefinderColors.HairlineBorder, RoundedCornerShape(18.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoCell("Macro", if (macroEnabled) "ON" else "OFF", macroEnabled, onMacroClick, Modifier.weight(1f))
                BentoCell("Night / Astro", nightLabel, false, onNightClick, Modifier.weight(1f))
                BentoCell("Virtual ND", virtualNdLabel, virtualNdLabel != "Off", onVirtualNdClick, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoCell("Focus Bracket", "Setup", false, onFocusBracketClick, Modifier.weight(1f))
                BentoCell("Interval", "Setup", false, onIntervalClick, Modifier.weight(1f))
                BentoCell("Teleprompter", if (teleprompterEnabled) "ON" else "OFF", teleprompterEnabled, onTeleprompterClick, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BentoCell(
    title: String,
    subtitle: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (active) RangefinderColors.AnodizedVermilion.copy(alpha = 0.16f)
                else RangefinderColors.SmokedGlassSurface,
            )
            .border(
                width = 1.dp,
                color = if (active) RangefinderColors.AnodizedVermilion else RangefinderColors.HairlineBorder,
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
            color = if (active) RangefinderColors.AnodizedVermilion else RangefinderColors.MutedSecondary,
        )
    }
}
