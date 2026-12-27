package com.hinnka.mycamera.ui.camera

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.model.MultipleExposureBlend
import com.hinnka.mycamera.model.MultipleExposureShutter
import com.hinnka.mycamera.preview.FocusPeakingColor
import com.hinnka.mycamera.preview.FocusPeakingStyle
import com.hinnka.mycamera.preview.ProAssistState
import com.hinnka.mycamera.preview.WaveformMonitorRenderer

/**
 * Compact Pro Assist dialog for Focus Peaking styles/colors, IRE False-Color/Zebra thresholds,
 * and Multiple Exposure blend/shutter settings.
 */
@Composable
fun ProAssistDialog(onDismiss: () -> Unit) {
    val cfg by ProAssistState.config.collectAsState()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF16161A),
        titleContentColor = Color.White,
        textContentColor = Color(0xFFE4E4E7),
        title = { Text("Pro Assist & Multiple Exposure") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Focus Peaking Style", fontSize = 13.sp, color = Color(0xFFA1A1AA))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FocusPeakingStyle.entries.forEach { style ->
                        FilterChip(
                            selected = cfg.peakingStyle == style,
                            onClick = { ProAssistState.setPeakingStyle(style) },
                            label = { Text(style.displayName, fontSize = 12.sp) },
                        )
                    }
                }
                if (cfg.peakingStyle.isEnabled) {
                    Text("Peaking Color", fontSize = 12.sp, color = Color(0xFFA1A1AA))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FocusPeakingColor.entries.forEach { c ->
                            FilterChip(
                                selected = cfg.peakingColor == c,
                                onClick = { ProAssistState.setPeakingColor(c) },
                                label = { Text(c.displayName, fontSize = 12.sp) },
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("IRE Zebra Clipping", fontSize = 13.sp)
                    Switch(
                        checked = cfg.ireSettings.enabled,
                        onCheckedChange = { ProAssistState.setIreSettings(cfg.ireSettings.copy(enabled = it)) },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("IRE False Color", fontSize = 13.sp)
                    Switch(
                        checked = cfg.ireSettings.falseColorEnabled,
                        onCheckedChange = { ProAssistState.setIreSettings(cfg.ireSettings.copy(falseColorEnabled = it)) },
                    )
                }
                if (cfg.ireSettings.enabled) {
                    Text("Highlight Zebra: ${cfg.ireSettings.zebraHighlightIre.toInt()} IRE", fontSize = 12.sp)
                    Slider(
                        value = cfg.ireSettings.zebraHighlightIre,
                        onValueChange = { ProAssistState.setIreSettings(cfg.ireSettings.copy(zebraHighlightIre = it)) },
                        valueRange = 70f..100f,
                    )
                }

                Text("Waveform Monitor", fontSize = 13.sp, color = Color(0xFFA1A1AA))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WaveformMonitorRenderer.Mode.entries.forEach { mode ->
                        FilterChip(
                            selected = cfg.waveformMode == mode,
                            onClick = { ProAssistState.setWaveformMode(mode) },
                            label = { Text(mode.label, fontSize = 12.sp) },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Multiple Exposure", fontSize = 13.sp)
                    Switch(
                        checked = cfg.multipleExposureEnabled,
                        onCheckedChange = { ProAssistState.setMultipleExposureEnabled(it) },
                    )
                }
                if (cfg.multipleExposureEnabled) {
                    Text("Blend Mode", fontSize = 12.sp, color = Color(0xFFA1A1AA))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MultipleExposureBlend.entries.forEach { blend ->
                            FilterChip(
                                selected = cfg.multipleExposureBlend == blend,
                                onClick = { ProAssistState.setMultipleExposureBlend(blend) },
                                label = { Text(blend.displayName, fontSize = 12.sp) },
                            )
                        }
                    }
                    Text("Frame Count", fontSize = 12.sp, color = Color(0xFFA1A1AA))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MultipleExposureShutter.entries.forEach { sh ->
                            FilterChip(
                                selected = cfg.multipleExposureShutter == sh,
                                onClick = { ProAssistState.setMultipleExposureShutter(sh) },
                                label = { Text(sh.displayName, fontSize = 12.sp) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}
