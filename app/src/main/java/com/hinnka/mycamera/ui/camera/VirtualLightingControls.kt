package com.hinnka.mycamera.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.camera.GoboPattern
import com.hinnka.mycamera.camera.LightingCategory
import com.hinnka.mycamera.camera.VirtualLightingConfig
import com.hinnka.mycamera.camera.VirtualLightingPreset
import com.hinnka.mycamera.camera.VirtualLightingStudio
import com.hinnka.mycamera.ui.theme.RangefinderColors
import com.hinnka.mycamera.ui.theme.RangefinderTypography
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class ReflectorTab(val label: String) {
    DIRECTION("Direction"),
    REFLECTANCE("Reflectance"),
    COLOR("Color"),
    STUDIO("Studio"),
}

/**
 * Compact floating right-side Virtual Reflector card inspired by practical rangefinder studio UIs.
 * Leaves the live viewfinder unobstructed on the left while adjusting light direction, reflectance,
 * color/gels, and studio presets. Zero wireframe mesh overlay over the camera image.
 */
@Composable
fun VirtualLightingStudioPanel(
    config: VirtualLightingConfig,
    accentColor: Color,
    autoSubjectLightEnabled: Boolean = false,
    onAutoSubjectLightToggle: (Boolean) -> Unit = {},
    depthGuidedEnabled: Boolean = false,
    onDepthGuidedToggle: (Boolean) -> Unit = {},
    showSubjectBoundary: Boolean = false,
    onShowSubjectBoundaryToggle: (Boolean) -> Unit = {},
    onConfigChange: (VirtualLightingConfig) -> Unit,
    onSelectPreset: (VirtualLightingPreset) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var activeTab by remember { mutableStateOf(ReflectorTab.DIRECTION) }
    var selectedCategory by remember { mutableStateOf<LightingCategory?>(null) }

    val filteredPresets = remember(selectedCategory) {
        if (selectedCategory == null) VirtualLightingStudio.PRESETS
        else VirtualLightingStudio.PRESETS.filter { it.category == selectedCategory }
    }

    val panelShape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .width(234.dp)
            .clip(panelShape)
            .background(Color(0xDC141416))
            .border(1.dp, Color.White.copy(alpha = 0.14f), panelShape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        // Header: title + Close
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Virtual reflector",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.1).sp,
            )
            Text(
                text = "Close",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onClose)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 4 tabs: Direction | Reflectance | Color | Studio
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ReflectorTab.entries.forEach { tab ->
                val selected = activeTab == tab
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clickable { activeTab = tab }
                        .padding(vertical = 2.dp),
                ) {
                    Text(
                        text = tab.label,
                        color = if (selected) Color.White else Color.White.copy(alpha = 0.48f),
                        fontSize = 10.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .width(if (selected) 36.dp else 0.dp)
                            .height(1.5.dp)
                            .background(if (selected) accentColor else Color.Transparent),
                    )
                }
            }
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.10f), thickness = 0.75.dp)

        Spacer(modifier = Modifier.height(10.dp))

        when (activeTab) {
            ReflectorTab.DIRECTION -> {
                // Auto | Manual pill switcher
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    ModeSwitchPill(
                        label = "Auto",
                        selected = autoSubjectLightEnabled,
                        accentColor = accentColor,
                        onClick = { onAutoSubjectLightToggle(true) },
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    ModeSwitchPill(
                        label = "Manual",
                        selected = !autoSubjectLightEnabled,
                        accentColor = accentColor,
                        onClick = { onAutoSubjectLightToggle(false) },
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 3D Wireframe Sphere Direction Pad (compact control widget inside panel)
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    VirtualLightingOrbPad(
                        azimuthDeg = config.effectiveAzimuthDeg,
                        elevationDeg = config.elevationDeg,
                        accentColor = accentColor,
                        onOrbDrag = { az, el ->
                            if (autoSubjectLightEnabled) onAutoSubjectLightToggle(false)
                            val rawAz = if (config.mirrorLeftRight) (360f - az) % 360f else az
                            onConfigChange(
                                config.copy(
                                    enabled = true,
                                    azimuthDeg = rawAz,
                                    elevationDeg = el,
                                    debugOverlayMode = 0,
                                ),
                            )
                        },
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "AZ ${config.effectiveAzimuthDeg.roundToInt()}° · EL ${config.elevationDeg.roundToInt()}° · ${config.kelvinTemp.roundToInt()}K",
                    style = RangefinderTypography.TabularTelemetry,
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 9.5.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Follow subject toggle row
                ReflectorToggleRow(
                    title = "Follow subject",
                    subtitle = if (autoSubjectLightEnabled) "Subject tracking active" else "Drag sphere or tap Auto",
                    checked = autoSubjectLightEnabled,
                    accentColor = accentColor,
                    onCheckedChange = onAutoSubjectLightToggle,
                )

                Spacer(modifier = Modifier.height(6.dp))

                // Depth-guided toggle row
                ReflectorToggleRow(
                    title = "Depth-guided",
                    subtitle = if (depthGuidedEnabled) "Using depth surface normals" else "Standard surface normals",
                    checked = depthGuidedEnabled,
                    accentColor = accentColor,
                    onCheckedChange = onDepthGuidedToggle,
                )

                Spacer(modifier = Modifier.height(6.dp))

                // Subject boundary preview toggle row
                ReflectorToggleRow(
                    title = "Show boundary",
                    subtitle = if (showSubjectBoundary) "Live outline on viewfinder" else "Preview-only subject mask",
                    checked = showSubjectBoundary,
                    accentColor = accentColor,
                    onCheckedChange = onShowSubjectBoundaryToggle,
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Bottom action row: Off | Centre / Flip L-R
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CompactFooterButton(
                        label = if (config.enabled) "Off" else "On",
                        highlighted = !config.enabled,
                        accentColor = accentColor,
                        onClick = { onConfigChange(config.copy(enabled = !config.enabled, debugOverlayMode = 0)) },
                        modifier = Modifier.weight(0.7f),
                    )
                    CompactFooterButton(
                        label = "Centre key",
                        highlighted = false,
                        accentColor = accentColor,
                        onClick = {
                            onConfigChange(
                                config.copy(
                                    enabled = true,
                                    azimuthDeg = 0f,
                                    elevationDeg = 28f,
                                    debugOverlayMode = 0,
                                ),
                            )
                        },
                        modifier = Modifier.weight(1.3f),
                    )
                }
            }

            ReflectorTab.REFLECTANCE -> {
                LightSlider("Intensity", "${(config.intensity * 100).roundToInt()}%", config.intensity, 0f..1.5f, accentColor) {
                    onConfigChange(config.copy(enabled = true, intensity = it, debugOverlayMode = 0))
                }
                LightSlider("Softness", "${(config.softness * 100).roundToInt()}%", config.softness, 0.1f..1f, accentColor) {
                    onConfigChange(config.copy(enabled = true, softness = it, debugOverlayMode = 0))
                }
                LightSlider("Shadow fill", "${(config.fillRatio * 100).roundToInt()}%", config.fillRatio, 0f..1f, accentColor) {
                    onConfigChange(config.copy(enabled = true, fillRatio = it, debugOverlayMode = 0))
                }
                LightSlider("Rim kicker", "${(config.rimIntensity * 100).roundToInt()}%", config.rimIntensity, 0f..1f, accentColor) {
                    onConfigChange(config.copy(enabled = true, rimIntensity = it, debugOverlayMode = 0))
                }
                LightSlider("Distance", "${String.format(java.util.Locale.US, "%.1f", config.distance)}×", config.distance, 0.6f..1.8f, accentColor) {
                    onConfigChange(config.copy(enabled = true, distance = it, debugOverlayMode = 0))
                }
            }

            ReflectorTab.COLOR -> {
                LightSlider("Kelvin", "${config.kelvinTemp.roundToInt()}K", config.kelvinTemp, 1800f..10000f, accentColor) {
                    onConfigChange(config.copy(enabled = true, kelvinTemp = it, debugOverlayMode = 0))
                }
                LightSlider("Gel hue", "${config.gelHue.roundToInt()}°", config.gelHue, 0f..360f, accentColor) {
                    onConfigChange(config.copy(enabled = true, gelHue = it, debugOverlayMode = 0))
                }
                LightSlider("Gel strength", "${(config.gelSaturation * 100).roundToInt()}%", config.gelSaturation, 0f..1f, accentColor) {
                    onConfigChange(config.copy(enabled = true, gelSaturation = it, debugOverlayMode = 0))
                }
                ReflectorToggleRow(
                    title = "Dual gel",
                    subtitle = "Add opposing rim tint",
                    checked = config.dualGelEnabled,
                    accentColor = accentColor,
                    onCheckedChange = { onConfigChange(config.copy(enabled = true, dualGelEnabled = it, debugOverlayMode = 0)) },
                )
                if (config.dualGelEnabled) {
                    LightSlider("Rim hue", "${config.secondaryHue.roundToInt()}°", config.secondaryHue, 0f..360f, accentColor) {
                        onConfigChange(config.copy(enabled = true, secondaryHue = it, debugOverlayMode = 0))
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Gobo pattern",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(modifier = Modifier.height(4.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    items(GoboPattern.entries) { pattern ->
                        SmallChoiceChip(
                            label = pattern.label,
                            selected = config.goboPattern == pattern,
                            accentColor = accentColor,
                            onClick = { onConfigChange(config.copy(enabled = true, goboPattern = pattern, debugOverlayMode = 0)) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                CompactFooterButton(
                    label = if (config.mirrorLeftRight) "Flip L/R: ON" else "Flip L/R",
                    highlighted = config.mirrorLeftRight,
                    accentColor = accentColor,
                    onClick = { onConfigChange(config.copy(mirrorLeftRight = !config.mirrorLeftRight)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            ReflectorTab.STUDIO -> {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    item {
                        SmallChoiceChip("All", selectedCategory == null, accentColor) { selectedCategory = null }
                    }
                    items(LightingCategory.entries) { cat ->
                        SmallChoiceChip(cat.label, selectedCategory == cat, accentColor) { selectedCategory = cat }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 228.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    contentPadding = PaddingValues(bottom = 2.dp),
                ) {
                    items(filteredPresets) { preset ->
                        val selected = config.presetId == preset.id
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    if (selected) accentColor.copy(alpha = 0.20f)
                                    else Color.White.copy(alpha = 0.06f),
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) accentColor.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(9.dp),
                                )
                                .clickable { onSelectPreset(preset) }
                                .padding(horizontal = 9.dp, vertical = 7.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(preset.swatchColor),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = preset.name,
                                color = if (selected) accentColor else Color.White.copy(alpha = 0.90f),
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeSwitchPill(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(shape)
            .background(if (selected) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f))
            .border(1.dp, if (selected) Color.White.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.10f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.58f),
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

@Composable
private fun ReflectorToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.50f),
                fontSize = 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.scale(0.72f),
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accentColor,
                uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                uncheckedTrackColor = Color.White.copy(alpha = 0.18f),
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

@Composable
private fun CompactFooterButton(
    label: String,
    highlighted: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(9.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(shape)
            .background(if (highlighted) accentColor.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
            .border(1.dp, if (highlighted) accentColor else Color.White.copy(alpha = 0.14f), shape)
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp, horizontal = 8.dp),
    ) {
        Text(
            text = label,
            color = if (highlighted) accentColor else Color.White.copy(alpha = 0.90f),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/**
 * Interactive 3D wireframe sphere pad (control widget inside the Virtual Reflector panel).
 * Shows subtle latitude/longitude ellipses + glowing light orb for effortless 3D aiming.
 */
@Composable
fun VirtualLightingOrbPad(
    azimuthDeg: Float,
    elevationDeg: Float,
    accentColor: Color,
    onOrbDrag: (azimuthDeg: Float, elevationDeg: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val currentOnOrbDrag by androidx.compose.runtime.rememberUpdatedState(onOrbDrag)
    var lastCardinalBucket by remember { mutableIntStateOf(-1) }

    fun updateFromPoint(px: Float, py: Float, w: Float, h: Float) {
        val cx = w / 2f
        val cy = h / 2f
        val dx = px - cx
        val dy = py - cy
        val maxR = (minOf(w, h) / 2f) * 0.88f
        val distNorm = (hypot(dx, dy) / maxR).coerceIn(0f, 1f)
        val az = ((Math.toDegrees(atan2(dx.toDouble(), -dy.toDouble())) + 360.0) % 360.0).toFloat()
        // Center = +90° overhead, rim = -30° low/under light
        val el = 90f - distNorm * 120f
        val bucket = ((az + 22.5f) / 45f).toInt() % 8
        if (bucket != lastCardinalBucket) {
            lastCardinalBucket = bucket
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        currentOnOrbDrag(az, el)
    }

    Box(
        modifier = modifier
            .size(134.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.04f))
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    updateFromPoint(offset.x, offset.y, size.width.toFloat(), size.height.toFloat())
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    updateFromPoint(change.position.x, change.position.y, size.width.toFloat(), size.height.toFloat())
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(134.dp)) {
            val r = size.minDimension / 2f * 0.90f
            val c = Offset(size.width / 2f, size.height / 2f)
            val wire = Color.White.copy(alpha = 0.24f)
            val wireSubtle = Color.White.copy(alpha = 0.13f)

            // Soft shaded sphere backdrop
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
                    center = Offset(c.x - r * 0.2f, c.y - r * 0.2f),
                    radius = r * 1.2f,
                ),
                radius = r,
                center = c,
            )

            // Outer sphere silhouette
            drawCircle(wire, radius = r, center = c, style = Stroke(1.2f))

            // Latitude ellipses
            for (frac in listOf(0.28f, 0.56f, 0.80f)) {
                val er = r * frac
                drawOval(
                    color = wireSubtle,
                    topLeft = Offset(c.x - r, c.y - er * 0.32f),
                    size = Size(r * 2f, er * 0.64f),
                    style = Stroke(1f),
                )
            }
            drawLine(wire, Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1f)

            // Longitude ellipses
            for (frac in listOf(0.36f, 0.72f)) {
                val ew = r * frac
                drawOval(
                    color = wireSubtle,
                    topLeft = Offset(c.x - ew, c.y - r),
                    size = Size(ew * 2f, r * 2f),
                    style = Stroke(1f),
                )
            }
            drawLine(wire, Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1f)

            // Glowing Light Orb position
            val distNorm = ((90f - elevationDeg) / 120f).coerceIn(0f, 1f)
            val azRad = Math.toRadians(azimuthDeg.toDouble())
            val orbR = distNorm * r * 0.88f
            val orbPos = Offset(
                c.x + (sin(azRad) * orbR).toFloat(),
                c.y - (cos(azRad) * orbR).toFloat(),
            )
            drawLine(accentColor.copy(alpha = 0.52f), c, orbPos, 1.4f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accentColor.copy(alpha = 0.85f), accentColor.copy(alpha = 0.22f), Color.Transparent),
                    center = orbPos,
                    radius = 16.dp.toPx(),
                ),
                radius = 16.dp.toPx(),
                center = orbPos,
            )
            drawCircle(Color.White, radius = 4.5.dp.toPx(), center = orbPos)
        }
    }
}

@Composable
private fun SmallChoiceChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(7.dp)
    Text(
        text = label,
        color = if (selected) accentColor else RangefinderColors.MutedSecondary,
        fontSize = 10.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        modifier = Modifier
            .clip(shape)
            .background(if (selected) accentColor.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f))
            .border(1.dp, if (selected) accentColor else Color.White.copy(alpha = 0.10f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun LightSlider(
    label: String,
    readout: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, color = Color.White.copy(alpha = 0.82f), fontSize = 10.sp, fontWeight = FontWeight.Medium)
            Text(readout, style = RangefinderTypography.TabularTelemetry, color = accentColor, fontSize = 10.sp)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = accentColor,
                inactiveTrackColor = Color.White.copy(alpha = 0.18f),
            ),
            modifier = Modifier.height(28.dp),
        )
    }
}
