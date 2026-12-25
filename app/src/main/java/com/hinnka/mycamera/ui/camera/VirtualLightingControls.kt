package com.hinnka.mycamera.ui.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.camera.LightingCategory
import com.hinnka.mycamera.camera.VirtualLightingConfig
import com.hinnka.mycamera.camera.VirtualLightingPreset
import com.hinnka.mycamera.camera.VirtualLightingStudio
import com.hinnka.mycamera.ui.theme.RangefinderColors
import com.hinnka.mycamera.ui.theme.RangefinderTypography
import com.hinnka.mycamera.ui.theme.rangefinderPillSurface
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun VirtualLightingStudioPanel(
    config: VirtualLightingConfig,
    accentColor: Color,
    autoSubjectLightEnabled: Boolean = false,
    onAutoSubjectLightToggle: (Boolean) -> Unit = {},
    onConfigChange: (VirtualLightingConfig) -> Unit,
    onSelectPreset: (VirtualLightingPreset) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedCategory by remember { mutableStateOf<LightingCategory?>(null) }
    var fineTuneExpanded by remember { mutableStateOf(false) }

    val filteredPresets = remember(selectedCategory) {
        if (selectedCategory == null) VirtualLightingStudio.PRESETS
        else VirtualLightingStudio.PRESETS.filter { it.category == selectedCategory }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(Color(0xFF101010))
            .border(1.dp, RangefinderColors.HairlineBorder, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "VIRTUAL LIGHTING STUDIO",
                style = RangefinderTypography.ModeLabel,
                color = accentColor,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Switch(
                    checked = config.enabled,
                    onCheckedChange = { onConfigChange(config.copy(enabled = it)) },
                )
                Text(
                    text = "×",
                    color = RangefinderColors.PrimaryText,
                    fontSize = 18.sp,
                    modifier = Modifier.clickable(onClick = onClose).padding(horizontal = 4.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Draggable 2D Light Orb Pad + Readout + Flip L/R
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            VirtualLightingOrbPad(
                azimuthDeg = config.effectiveAzimuthDeg,
                elevationDeg = config.elevationDeg,
                accentColor = accentColor,
                onOrbDrag = { az, el ->
                    val rawAz = if (config.mirrorLeftRight) (360f - az) % 360f else az
                    onConfigChange(config.copy(enabled = true, azimuthDeg = rawAz, elevationDeg = el))
                },
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "AZ ${config.effectiveAzimuthDeg.roundToInt()}°  •  EL ${config.elevationDeg.roundToInt()}°",
                    style = RangefinderTypography.TabularReadout,
                )
                Text(
                    text = "${config.kelvinTemp.roundToInt()}K  •  INT ${(config.intensity * 100).roundToInt()}%",
                    style = RangefinderTypography.TabularTelemetry,
                    color = RangefinderColors.MutedSecondary,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        val meshActive = config.debugOverlayMode == 3
                        Text(
                            text = if (meshActive) "3D Mesh: ON" else "3D Mesh",
                            style = RangefinderTypography.TabularTelemetry,
                            color = if (meshActive) accentColor else RangefinderColors.PrimaryText,
                            modifier = Modifier
                                .rangefinderPillSurface(accentActive = meshActive, accentColor = accentColor)
                                .clickable {
                                    onConfigChange(config.copy(enabled = true, debugOverlayMode = if (meshActive) 0 else 3))
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    item {
                        Text(
                            text = if (autoSubjectLightEnabled) "Auto Subject: ON" else "Auto Subject",
                            style = RangefinderTypography.TabularTelemetry,
                            color = if (autoSubjectLightEnabled) accentColor else RangefinderColors.PrimaryText,
                            modifier = Modifier
                                .rangefinderPillSurface(accentActive = autoSubjectLightEnabled, accentColor = accentColor)
                                .clickable { onAutoSubjectLightToggle(!autoSubjectLightEnabled) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    item {
                        Text(
                            text = if (config.mirrorLeftRight) "Flip L/R: ON" else "Flip L/R",
                            style = RangefinderTypography.TabularTelemetry,
                            color = if (config.mirrorLeftRight) accentColor else RangefinderColors.PrimaryText,
                            modifier = Modifier
                                .rangefinderPillSurface(accentActive = config.mirrorLeftRight, accentColor = accentColor)
                                .clickable { onConfigChange(config.copy(mirrorLeftRight = !config.mirrorLeftRight)) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    item {
                        Text(
                            text = if (fineTuneExpanded) "Hide Tune" else "Fine Tune",
                            style = RangefinderTypography.TabularTelemetry,
                            color = if (fineTuneExpanded) accentColor else RangefinderColors.PrimaryText,
                            modifier = Modifier
                                .rangefinderPillSurface(accentActive = fineTuneExpanded, accentColor = accentColor)
                                .clickable { fineTuneExpanded = !fineTuneExpanded }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    item {
                        val debugLabel = when (config.debugOverlayMode) {
                            1 -> "View: Mask"
                            2 -> "View: Norm"
                            3 -> "View: Mesh"
                            else -> "View: Clean"
                        }
                        Text(
                            text = debugLabel,
                            style = RangefinderTypography.TabularTelemetry,
                            color = if (config.debugOverlayMode > 0) accentColor else RangefinderColors.PrimaryText,
                            modifier = Modifier
                                .rangefinderPillSurface(accentActive = config.debugOverlayMode > 0, accentColor = accentColor)
                                .clickable {
                                    val nextMode = (config.debugOverlayMode + 1) % 4
                                    onConfigChange(config.copy(enabled = true, debugOverlayMode = nextMode))
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Category filter pills
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                CategoryPill("All (25)", selectedCategory == null, accentColor) { selectedCategory = null }
            }
            items(LightingCategory.entries) { cat ->
                CategoryPill(cat.label, selectedCategory == cat, accentColor) { selectedCategory = cat }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 25-Preset Film-Strip
        LazyRow(
            contentPadding = PaddingValues(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(filteredPresets) { preset ->
                val selected = config.presetId == preset.id
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) accentColor.copy(alpha = 0.16f)
                            else RangefinderColors.SmokedGlassSurface,
                        )
                        .border(
                            width = 1.dp,
                            color = if (selected) accentColor else RangefinderColors.HairlineBorder,
                            shape = RoundedCornerShape(10.dp),
                        )
                        .clickable { onSelectPreset(preset) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(preset.swatchColor),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = preset.name,
                        style = RangefinderTypography.TabularTelemetry,
                        color = if (selected) accentColor else RangefinderColors.PrimaryText,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }

        AnimatedVisibility(visible = fineTuneExpanded) {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                LightSlider("Intensity", config.intensity, 0f..1.5f) { onConfigChange(config.copy(enabled = true, intensity = it)) }
                LightSlider("Softness", config.softness, 0.1f..1f) { onConfigChange(config.copy(enabled = true, softness = it)) }
                LightSlider("Shadow Fill", config.fillRatio, 0f..1f) { onConfigChange(config.copy(enabled = true, fillRatio = it)) }
                LightSlider("Rim Kicker", config.rimIntensity, 0f..1f) { onConfigChange(config.copy(enabled = true, rimIntensity = it)) }
                LightSlider("Kelvin (${config.kelvinTemp.roundToInt()}K)", config.kelvinTemp, 1800f..10000f) {
                    onConfigChange(config.copy(enabled = true, kelvinTemp = it))
                }
                LightSlider("Gel Hue (${config.gelHue.roundToInt()}°)", config.gelHue, 0f..360f) {
                    onConfigChange(config.copy(enabled = true, gelHue = it))
                }
                LightSlider("Gel Strength", config.gelSaturation, 0f..1f) {
                    onConfigChange(config.copy(enabled = true, gelSaturation = it))
                }
            }
        }
    }
}

@Composable
fun VirtualLightingOrbPad(
    azimuthDeg: Float,
    elevationDeg: Float,
    accentColor: Color,
    onOrbDrag: (azimuthDeg: Float, elevationDeg: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    var lastCardinalBucket by remember { mutableIntStateOf(-1) }

    Box(
        modifier = modifier
            .size(116.dp)
            .clip(CircleShape)
            .background(RangefinderColors.SmokedGlassSurface)
            .border(1.dp, RangefinderColors.HairlineBorder, CircleShape)
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val dx = change.position.x - cx
                    val dy = change.position.y - cy
                    val maxR = (size.width / 2f) * 0.85f
                    val distNorm = (hypot(dx, dy) / maxR).coerceIn(0f, 1f)
                    val az = ((Math.toDegrees(atan2(dx.toDouble(), -dy.toDouble())) + 360.0) % 360.0).toFloat()
                    // Center = high +90° overhead, rim = -30° low/under light
                    val el = 90f - distNorm * 120f
                    val bucket = ((az + 22.5f) / 45f).toInt() % 8
                    if (bucket != lastCardinalBucket) {
                        lastCardinalBucket = bucket
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onOrbDrag(az, el)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(116.dp)) {
            val r = size.minDimension / 2f
            val c = Offset(r, r)
            // Hemisphere rings
            drawCircle(RangefinderColors.HairlineBorder, radius = r * 0.75f, style = Stroke(1f))
            drawCircle(RangefinderColors.HairlineBorder, radius = r * 0.40f, style = Stroke(1f))
            // Cardinal ticks
            for (deg in 0 until 360 step 45) {
                val rad = Math.toRadians(deg.toDouble())
                val sx = c.x + (sin(rad) * r * 0.85f).toFloat()
                val sy = c.y - (cos(rad) * r * 0.85f).toFloat()
                val ex = c.x + (sin(rad) * r * 0.96f).toFloat()
                val ey = c.y - (cos(rad) * r * 0.96f).toFloat()
                drawLine(RangefinderColors.MutedSecondary, Offset(sx, sy), Offset(ex, ey), 1.5f)
            }
            // Subject dot at center
            drawCircle(RangefinderColors.PrimaryText.copy(alpha = 0.5f), radius = 4.dp.toPx(), center = c)

            // Glowing Light Orb position
            val distNorm = ((90f - elevationDeg) / 120f).coerceIn(0f, 1f)
            val azRad = Math.toRadians(azimuthDeg.toDouble())
            val orbR = distNorm * r * 0.82f
            val ox = c.x + (sin(azRad) * orbR).toFloat()
            val oy = c.y - (cos(azRad) * orbR).toFloat()
            val orbPos = Offset(ox, oy)
            drawLine(accentColor.copy(alpha = 0.45f), c, orbPos, 1.5f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accentColor, accentColor.copy(alpha = 0.25f), Color.Transparent),
                    center = orbPos,
                    radius = 16.dp.toPx(),
                ),
                radius = 16.dp.toPx(),
                center = orbPos,
            )
            drawCircle(RangefinderColors.PrimaryText, radius = 5.dp.toPx(), center = orbPos)
        }
    }
}

@Composable
private fun CategoryPill(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        style = RangefinderTypography.TabularTelemetry,
        color = if (selected) accentColor else RangefinderColors.MutedSecondary,
        modifier = Modifier
            .rangefinderPillSurface(accentActive = selected, accentColor = accentColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun LightSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(label, style = RangefinderTypography.TabularTelemetry, fontSize = 10.sp)
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onValueChange, valueRange = range)
    }
}
