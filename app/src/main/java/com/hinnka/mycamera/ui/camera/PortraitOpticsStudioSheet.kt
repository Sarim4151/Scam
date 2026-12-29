package com.hinnka.mycamera.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.camera.PortraitBokehShape
import com.hinnka.mycamera.camera.PortraitFocalPreset
import com.hinnka.mycamera.camera.PortraitOpticsStore
import com.hinnka.mycamera.camera.PortraitVintageBokeh
import com.hinnka.mycamera.camera.ProLabStore
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Full Portrait Optics & Studio sheet covering all 10 Portrait Mode controls:
 * bokeh disc shapes, vintage swirl/cat's-eye lenses, specular boost, focal presets,
 * finger-drag virtual key light pad, skin polish, hair feathering, LoCA fringing,
 * eye catchlight micro-pop, aperture f-stop slider, and dedicated PORTRAIT depth toggle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortraitOpticsStudioSheet(
    accentColor: Color,
    onSelectFocalZoom: (Float) -> Unit,
    onTogglePortraitDepth: () -> Unit,
    onDismiss: () -> Unit,
) {
    val opts by PortraitOpticsStore.state.collectAsState()
    val proLab by ProLabStore.state.collectAsState()
    val portraitDepthOn = "PORTRAIT" in proLab.depthEnabledModes
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF141417),
        contentColor = Color.White,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Portrait Optics Studio", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("Optical bokeh, vintage glass, key light & skin polish", fontSize = 11.sp, color = Color(0xFFA1A1AA))
                }
                TextButton(onClick = { PortraitOpticsStore.reset() }) {
                    Text("Reset", color = accentColor, fontSize = 12.sp)
                }
            }

            // #10 Dedicated Depth Toggle (PORTRAIT mode only)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Depth Model (PORTRAIT only)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text(if (portraitDepthOn) "ON • Active for Portrait shots" else "OFF • Tap to enable for Portrait", color = Color(0xFFA1A1AA), fontSize = 10.sp)
                }
                Switch(checked = portraitDepthOn, onCheckedChange = { onTogglePortraitDepth() })
            }

            // #10 Aperture f-stop slider (f/1.2 – f/8.0)
            PortraitSlider(
                label = "Virtual Aperture",
                value = opts.apertureFStop,
                range = 1.2f..8.0f,
                valueText = String.format(Locale.US, "f/%.1f", opts.apertureFStop),
                accentColor = accentColor,
            ) { v -> PortraitOpticsStore.update { it.copy(apertureFStop = v) } }

            // #4 Focal Length Presets (35 / 50 / 85 / 135mm)
            Text("Focal Length Preset", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PortraitFocalPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = opts.focalPreset == preset,
                        onClick = {
                            PortraitOpticsStore.update {
                                it.copy(focalPreset = preset, apertureFStop = preset.defaultAperture)
                            }
                            onSelectFocalZoom(preset.zoomRatio)
                        },
                        label = { Text("${preset.label} · f/${preset.defaultAperture}", fontSize = 11.sp) },
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // #1 Optical Bokeh Disc Shapes
            Text("Bokeh Aperture Shape", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PortraitBokehShape.entries.forEach { shape ->
                    FilterChip(
                        selected = opts.bokehShape == shape,
                        onClick = { PortraitOpticsStore.update { it.copy(bokehShape = shape) } },
                        label = { Text(shape.label, fontSize = 11.sp) },
                    )
                }
            }

            // #2 Vintage Swirly & Cat's-Eye Bokeh
            Text("Vintage Lens Character", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PortraitVintageBokeh.entries.forEach { lens ->
                    FilterChip(
                        selected = opts.vintageBokeh == lens,
                        onClick = { PortraitOpticsStore.update { it.copy(vintageBokeh = lens) } },
                        label = { Text(lens.label, fontSize = 11.sp) },
                    )
                }
            }

            // #3 Specular Highlight Boost & #8 Chromatic Bokeh Fringing (LoCA)
            PortraitSlider(
                label = "Specular Bokeh Orbs",
                value = opts.specularBoost,
                range = 0f..1f,
                valueText = "${(opts.specularBoost * 100).roundToInt()}%",
                accentColor = accentColor,
            ) { v -> PortraitOpticsStore.update { it.copy(specularBoost = v) } }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Chromatic Bokeh Fringe (LoCA)", color = Color.White, fontSize = 12.sp)
                Switch(
                    checked = opts.locaFringing,
                    onCheckedChange = { on -> PortraitOpticsStore.update { it.copy(locaFringing = on) } },
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // #5 Interactive Finger-Drag Virtual Key Light Pad
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("3D Virtual Key Light", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Switch(
                    checked = opts.keyLightEnabled,
                    onCheckedChange = { on -> PortraitOpticsStore.update { it.copy(keyLightEnabled = on) } },
                )
            }
            if (opts.keyLightEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0A0A0D))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val nx = (change.position.x / size.width.toFloat()).coerceIn(0.05f, 0.95f)
                                val ny = (change.position.y / size.height.toFloat()).coerceIn(0.05f, 0.95f)
                                PortraitOpticsStore.update { it.copy(keyLightX = nx, keyLightY = ny) }
                            }
                        },
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val lx = opts.keyLightX * size.width
                        val ly = opts.keyLightY * size.height
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(accentColor.copy(alpha = 0.55f), Color.Transparent),
                                center = Offset(lx, ly),
                                radius = 64f,
                            ),
                            radius = 64f,
                            center = Offset(lx, ly),
                        )
                        drawCircle(color = Color.White, radius = 8f, center = Offset(lx, ly))
                        // Center subject reference dot
                        drawCircle(color = Color.White.copy(alpha = 0.25f), radius = 14f, center = center)
                    }
                    Text(
                        text = "Drag to move key light",
                        color = Color.White.copy(alpha = 0.45f),
                        fontSize = 10.sp,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
                    )
                }
                PortraitSlider(
                    label = "Key Light Intensity",
                    value = opts.keyLightIntensity,
                    range = 0f..1f,
                    valueText = "${(opts.keyLightIntensity * 100).roundToInt()}%",
                    accentColor = accentColor,
                ) { v -> PortraitOpticsStore.update { it.copy(keyLightIntensity = v) } }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // #6 Skin-Tone Protection & Texture Polish, #7 Hair Feather, #9 Eye Catchlight
            PortraitSlider(
                label = "Natural Skin Polish",
                value = opts.skinPolish,
                range = 0f..1f,
                valueText = "${(opts.skinPolish * 100).roundToInt()}%",
                accentColor = accentColor,
            ) { v -> PortraitOpticsStore.update { it.copy(skinPolish = v) } }
            PortraitSlider(
                label = "Hair & Edge Feather",
                value = opts.hairFeather,
                range = 0f..1f,
                valueText = "${(opts.hairFeather * 100).roundToInt()}%",
                accentColor = accentColor,
            ) { v -> PortraitOpticsStore.update { it.copy(hairFeather = v) } }
            PortraitSlider(
                label = "Eye Catchlight & Micro-Pop",
                value = opts.eyeCatchlight,
                range = 0f..1f,
                valueText = "${(opts.eyeCatchlight * 100).roundToInt()}%",
                accentColor = accentColor,
            ) { v -> PortraitOpticsStore.update { it.copy(eyeCatchlight = v) } }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // #7 Portrait Background Styles (Color Pop / B&W BG / Studio Dark)
            Text("Background Style", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                com.hinnka.mycamera.camera.PortraitBackgroundStyle.entries.forEach { st ->
                    FilterChip(
                        selected = opts.backgroundStyle == st,
                        onClick = { PortraitOpticsStore.update { it.copy(backgroundStyle = st) } },
                        label = { Text(st.label, fontSize = 11.sp) },
                    )
                }
            }

            // #4 Dual-Light Rim Light
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Dual Rim Light (Hair Separator)", color = Color.White, fontSize = 12.sp)
                Switch(
                    checked = opts.rimLightEnabled,
                    onCheckedChange = { on -> PortraitOpticsStore.update { it.copy(rimLightEnabled = on) } },
                )
            }
            if (opts.rimLightEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (opts.rimLightWarm) "Rim Tint: Warm Gold" else "Rim Tint: Cool Cyan", color = Color(0xFFD4D4D8), fontSize = 11.sp)
                    Switch(
                        checked = opts.rimLightWarm,
                        onCheckedChange = { warm -> PortraitOpticsStore.update { it.copy(rimLightWarm = warm) } },
                    )
                }
                PortraitSlider(
                    label = "Rim Light Intensity",
                    value = opts.rimLightIntensity,
                    range = 0f..1f,
                    valueText = "${(opts.rimLightIntensity * 100).roundToInt()}%",
                    accentColor = accentColor,
                ) { v -> PortraitOpticsStore.update { it.copy(rimLightIntensity = v) } }
            }

            // #5 Front-Camera Ring Fill Light, #6 Eye-AF & Smile Shutter, #8 Headroom Oval Guide
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Selfie Ring Fill-Light Border", color = Color.White, fontSize = 12.sp)
                Switch(
                    checked = opts.frontFillRingEnabled,
                    onCheckedChange = { on -> PortraitOpticsStore.update { it.copy(frontFillRingEnabled = on) } },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Headroom & Eyes Oval Guide", color = Color.White, fontSize = 12.sp)
                Switch(
                    checked = opts.headroomGuideEnabled,
                    onCheckedChange = { on -> PortraitOpticsStore.update { it.copy(headroomGuideEnabled = on) } },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Face/Eye-AF Priority", color = Color.White, fontSize = 12.sp)
                Switch(
                    checked = opts.faceEyeAfEnabled,
                    onCheckedChange = { on -> PortraitOpticsStore.update { it.copy(faceEyeAfEnabled = on) } },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Smile Shutter (Hands-Free)", color = Color.White, fontSize = 12.sp)
                Switch(
                    checked = opts.smileShutterEnabled,
                    onCheckedChange = { on -> PortraitOpticsStore.update { it.copy(smileShutterEnabled = on) } },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Night Portrait HDR Fusion", color = Color.White, fontSize = 12.sp)
                Switch(
                    checked = opts.portraitHdrFusionEnabled,
                    onCheckedChange = { on -> PortraitOpticsStore.update { it.copy(portraitHdrFusionEnabled = on) } },
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun PortraitSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    accentColor: Color,
    onChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, color = Color.White, fontSize = 12.sp)
            Text(valueText, color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
            ),
        )
    }
}
