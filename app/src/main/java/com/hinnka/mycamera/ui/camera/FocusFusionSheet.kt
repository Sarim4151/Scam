package com.hinnka.mycamera.ui.camera

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.hinnka.mycamera.camera.FocusFusionConfig
import com.hinnka.mycamera.camera.FocusFusionEngine
import com.hinnka.mycamera.camera.FocusFusionPresetMode
import com.hinnka.mycamera.camera.FocusPlaneSpacing

/**
 * Clean, lightweight Focus Fusion configuration panel.
 * Supports Smart Auto / Auto / Macro / Pro modes, Fast–Max presets,
 * dual-thumb sweep range, focus plane spacing, sweep direction, handheld align,
 * border auto-crop, and optional AI depth overlay (no heatmap).
 */
@Composable
fun FocusFusionSheet(
    initialConfig: FocusFusionConfig,
    minimumFocusDistance: Float,
    canStart: Boolean,
    accentColor: Color,
    onConfigChange: (FocusFusionConfig) -> Unit,
    onStart: (FocusFusionConfig) -> Unit,
    onDismiss: () -> Unit,
) {
    val limit = minimumFocusDistance.takeIf { it.isFinite() && it > 0.1f } ?: 10f
    var cfg by remember { mutableStateOf(initialConfig) }
    val steps = remember(cfg, limit) { FocusFusionEngine.buildFocusSteps(limit, cfg) }
    val firstLabel = FocusFusionEngine.formatDiopterDistance(steps.firstOrNull() ?: 0f)
    val lastLabel = FocusFusionEngine.formatDiopterDistance(steps.lastOrNull() ?: limit)

    fun update(block: (FocusFusionConfig) -> FocusFusionConfig) {
        val next = block(cfg)
        cfg = next
        onConfigChange(next)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(Color(0xEE121318))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Focus Fusion", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(
                "Fast near-to-far sharpness stacking with handheld shift alignment & interactive refocus review.",
                fontSize = 11.sp,
                color = Color(0xFFA1A1AA),
            )

            // Mode selector: Smart Auto / Auto / Macro / Pro
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FocusFusionPresetMode.entries.forEach { m ->
                    val selected = cfg.mode == m
                    FilterChip(
                        selected = selected,
                        onClick = { update { it.withModeDefaults(m) } },
                        label = { Text(m.label, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accentColor.copy(alpha = 0.25f),
                            selectedLabelColor = accentColor,
                            labelColor = Color.White,
                        ),
                    )
                }
            }

            // Frame count presets
            val presets = listOf(
                5 to "Fast · 5",
                7 to "Balanced · 7",
                9 to "Precise · 9",
                11 to "Deep · 11",
                15 to "Max · 15",
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                presets.forEach { (count, label) ->
                    val selected = cfg.frameCount == count
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) accentColor.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f))
                            .border(1.dp, if (selected) accentColor else Color.Transparent, RoundedCornerShape(10.dp))
                            .clickable { update { it.copy(frameCount = count) } }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text(label, color = if (selected) accentColor else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            // Estimated sweep summary + Close-up shortcut
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Sweep: ${cfg.frameCount} frames  •  $firstLabel → $lastLabel",
                    fontSize = 12.sp,
                    color = accentColor,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Auto Steps",
                    fontSize = 11.sp,
                    color = accentColor,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentColor.copy(alpha = 0.16f))
                        .clickable {
                            val rec = FocusFusionEngine.recommendStepCount(limit, cfg.farFraction, cfg.nearFraction)
                            update { it.copy(frameCount = rec) }
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
                Text(
                    "Close-up",
                    fontSize = 11.sp,
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable {
                            update {
                                it.copy(
                                    mode = FocusFusionPresetMode.MACRO,
                                    farFraction = 0.50f,
                                    nearFraction = 1f,
                                    spacing = FocusPlaneSpacing.NEAR_DETAIL,
                                    sweepNearToFar = true,
                                )
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }

            // Sweep range dual slider
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Far ${(cfg.farFraction * 100).toInt()}%  –  Near ${(cfg.nearFraction * 100).toInt()}% of lens travel",
                    fontSize = 11.sp,
                    color = Color(0xFFD4D4D8),
                )
                RangeSlider(
                    value = cfg.farFraction..cfg.nearFraction,
                    onValueChange = { range ->
                        val lo = range.start.coerceIn(0f, 0.90f)
                        val hi = range.endInclusive.coerceIn(lo + 0.05f, 1f)
                        update { it.copy(farFraction = lo, nearFraction = hi) }
                    },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = accentColor,
                        activeTrackColor = accentColor,
                        inactiveTrackColor = Color.White.copy(alpha = 0.2f),
                    ),
                )
            }

            // Focus plane spacing
            Text("Focus Plane Spacing", fontSize = 12.sp, color = Color(0xFFD4D4D8), fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FocusPlaneSpacing.entries.forEach { sp ->
                    val selected = cfg.spacing == sp
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) accentColor.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
                            .border(1.dp, if (selected) accentColor else Color.Transparent, RoundedCornerShape(10.dp))
                            .clickable { update { it.copy(spacing = sp) } }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(sp.label, fontSize = 11.sp, color = if (selected) accentColor else Color.White, fontWeight = FontWeight.Medium)
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            FusionToggleRow(
                title = "Sweep from near to far",
                subtitle = "Starts at closest focus and walks toward infinity",
                checked = cfg.sweepNearToFar,
                accentColor = accentColor,
                onCheckedChange = { v -> update { it.copy(sweepNearToFar = v) } },
            )
            FusionToggleRow(
                title = "Handheld shift alignment",
                subtitle = "Fast 128px translation alignment eliminates slight drift",
                checked = cfg.alignFrames,
                accentColor = accentColor,
                onCheckedChange = { v -> update { it.copy(alignFrames = v) } },
            )
            FusionToggleRow(
                title = "Auto-crop alignment borders",
                subtitle = "Removes edge shift margin for a clean frame",
                checked = cfg.autoCropBorders,
                accentColor = accentColor,
                onCheckedChange = { v -> update { it.copy(autoCropBorders = v) } },
            )
            FusionToggleRow(
                title = "Focus breathing scale align",
                subtitle = "Compensates tiny zoom shift across macro focus steps",
                checked = cfg.compensateFocusBreathing,
                accentColor = accentColor,
                onCheckedChange = { v -> update { it.copy(compensateFocusBreathing = v) } },
            )
            FusionToggleRow(
                title = "Auto-skip blurry / shaken frames",
                subtitle = "Automatically unchecks soft outlier frames in Review",
                checked = cfg.autoSkipBlurryFrames,
                accentColor = accentColor,
                onCheckedChange = { v -> update { it.copy(autoSkipBlurryFrames = v) } },
            )
            FusionToggleRow(
                title = "Export All-Sharp + Hero Pair",
                subtitle = "Also saves the single-plane Anchor bokeh photo",
                checked = cfg.exportHeroPair,
                accentColor = accentColor,
                onCheckedChange = { v -> update { it.copy(exportHeroPair = v) } },
            )
            FusionToggleRow(
                title = "AI depth overlay",
                subtitle = "Use active depth model when capturing review frames",
                checked = cfg.aiDepthOverlay,
                accentColor = accentColor,
                onCheckedChange = { v -> update { it.copy(aiDepthOverlay = v) } },
            )

            if (cfg.frameCount >= 11) {
                Text(
                    "Tip: 11–15 steps work best on a tripod or steady grip with a cool device.",
                    fontSize = 11.sp,
                    color = Color(0xFFFBBF24),
                )
            }

            Spacer(modifier = Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Cancel", color = Color.White)
                }
                Button(
                    enabled = canStart,
                    onClick = { onStart(cfg) },
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black),
                    modifier = Modifier.weight(1.4f),
                ) {
                    Text("Start Fusion (${cfg.frameCount})", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun FusionToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.Medium)
            Text(subtitle, fontSize = 11.sp, color = Color(0xFF9CA3AF))
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = accentColor,
            ),
        )
    }
}
