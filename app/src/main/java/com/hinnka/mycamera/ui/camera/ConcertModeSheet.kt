package com.hinnka.mycamera.ui.camera

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.camera.ConcertModeProfile
import com.hinnka.mycamera.camera.ScamFeaturesHub
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Dedicated Concert Mode settings sheet containing all practical controls for
 * filming and shooting live music without blown spotlights, LED banding, bass
 * clipping, focus hunting, or blinding screen glare.
 */
@Composable
fun ConcertModeSheet(
    accentColor: Color,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cfg by ConcertModeProfile.config.collectAsState()
    val context = LocalContext.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(onClick = {
                ConcertModeProfile.persist(context)
                onDismiss()
            }),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.78f)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(Color(0xFF101014))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Concert Mode", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = if (cfg.enabled) {
                            val sh = if (cfg.lockedShutterDenom > 0) "1/${cfg.lockedShutterDenom}s" else "Auto"
                            "${cfg.preset.label} • ${cfg.targetFps} fps • $sh"
                        } else "Off",
                        color = accentColor,
                        fontSize = 12.sp,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = cfg.enabled,
                        onCheckedChange = { ScamFeaturesHub.setEnabled(context, ScamFeaturesHub.ID_CONCERT_MODE, it) },
                    )
                    TextButton(onClick = {
                        ConcertModeProfile.persist(context)
                        onDismiss()
                    }) {
                        Text("Done", color = Color.White, fontSize = 13.sp)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Venue Preset", color = Color(0xFFA1A1AA), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ConcertModeProfile.VenuePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = cfg.enabled && cfg.preset == preset,
                            onClick = {
                                ConcertModeProfile.applyPreset(preset)
                                ScamFeaturesHub.setEnabled(context, ScamFeaturesHub.ID_CONCERT_MODE, true)
                            },
                            label = { Text(preset.label, fontSize = 12.sp) },
                        )
                    }
                }
                Text(cfg.preset.description, color = Color(0xFF9CA3AF), fontSize = 11.sp)

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                // Exposure & Shutter
                ConcertSliderRow(
                    label = "Spotlight EV Bias",
                    valueText = { v -> String.format(Locale.US, "%+.1f EV", v) },
                    value = cfg.evBias,
                    range = -3.0f..0.0f,
                    onValueChange = { v -> ConcertModeProfile.update { it.copy(evBias = (v * 10f).roundToInt() / 10f) } },
                )
                ConcertSliderRow(
                    label = "Max ISO Ceiling",
                    valueText = { v -> "ISO ${(v / 100f).roundToInt() * 100}" },
                    value = cfg.maxIso.toFloat(),
                    range = 400f..6400f,
                    onValueChange = { v -> ConcertModeProfile.update { it.copy(maxIso = (v / 100f).roundToInt() * 100) } },
                )
                ConcertSliderRow(
                    label = "Stage White Balance",
                    valueText = { v -> "${(v / 100f).roundToInt() * 100}K" },
                    value = cfg.whiteBalanceKelvin.toFloat(),
                    range = 2700f..6500f,
                    onValueChange = { v -> ConcertModeProfile.update { it.copy(whiteBalanceKelvin = (v / 100f).roundToInt() * 100) } },
                )

                Text("Anti-Flicker Shutter & FPS", color = Color(0xFFA1A1AA), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(50, 60, 100, 120, 240).forEach { denom ->
                        FilterChip(
                            selected = cfg.lockedShutterDenom == denom,
                            onClick = { ConcertModeProfile.update { it.copy(lockedShutterDenom = denom) } },
                            label = { Text("1/$denom", fontSize = 11.sp) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(24, 30, 60).forEach { fps ->
                        FilterChip(
                            selected = cfg.targetFps == fps,
                            onClick = { ConcertModeProfile.update { it.copy(targetFps = fps) } },
                            label = { Text("$fps fps", fontSize = 11.sp) },
                        )
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                // Audio Protection
                Text("High-SPL Audio Protection", color = Color(0xFFA1A1AA), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                ConcertSliderRow(
                    label = "Bass Input Pad",
                    valueText = { v -> "${v.roundToInt()} dB" },
                    value = cfg.audioPadDb.toFloat(),
                    range = -18f..0f,
                    onValueChange = { v -> ConcertModeProfile.update { it.copy(audioPadDb = v.roundToInt()) } },
                )
                ConcertSliderRow(
                    label = "Low-Cut High-Pass Filter",
                    valueText = { v -> "${(v / 10f).roundToInt() * 10} Hz" },
                    value = cfg.audioHighPassHz.toFloat(),
                    range = 60f..200f,
                    onValueChange = { v -> ConcertModeProfile.update { it.copy(audioHighPassHz = (v / 10f).roundToInt() * 10) } },
                )
                ConcertToggleRow(
                    title = "Concert Audio Limiter",
                    subtitle = "Prevent sub-bass distortion & hard clipping",
                    checked = cfg.audioLimiterEnabled,
                    onCheckedChange = { c -> ConcertModeProfile.update { it.copy(audioLimiterEnabled = c) } },
                )

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                // Crowd & Focus Safety
                ConcertToggleRow(
                    title = "Spotlight Highlight Guard",
                    subtitle = "Protect singer faces & LED screens from blowing out",
                    checked = cfg.spotlightHighlightGuard,
                    onCheckedChange = { c -> ConcertModeProfile.update { it.copy(spotlightHighlightGuard = c) } },
                )
                ConcertToggleRow(
                    title = "Lock Focus Assist",
                    subtitle = "Stop AF hunting on smoke, haze & lasers",
                    checked = cfg.lockFocusEnabled,
                    onCheckedChange = { c -> ConcertModeProfile.update { it.copy(lockFocusEnabled = c) } },
                )
                ConcertToggleRow(
                    title = "Stealth Dim HUD",
                    subtitle = "Lower overlay brightness so you don't blind the crowd",
                    checked = cfg.stealthDimUi,
                    onCheckedChange = { c -> ConcertModeProfile.update { it.copy(stealthDimUi = c) } },
                )
                ConcertToggleRow(
                    title = "Gyro Stabilization Priority",
                    subtitle = "Favor steady footage during bass vibrations",
                    checked = cfg.gyroStabilizationPreferred,
                    onCheckedChange = { c -> ConcertModeProfile.update { it.copy(gyroStabilizationPreferred = c) } },
                )
            }
        }
    }
}

@Composable
private fun ConcertSliderRow(
    label: String,
    valueText: (Float) -> String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    var dragValue by remember(value) { mutableFloatStateOf(value) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color.White, fontSize = 13.sp)
            Text(valueText(dragValue), color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = dragValue,
            onValueChange = { dragValue = it },
            onValueChangeFinished = { onValueChange(dragValue) },
            valueRange = range,
        )
    }
}

@Composable
private fun ConcertToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = Color(0xFF9CA3AF), fontSize = 11.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
