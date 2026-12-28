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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.video.VideoTuningController
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Lag-free opaque-dark Video Image Tuning sheet giving full control over
 * sharpening, luma/chroma noise reduction, contrast, saturation, highlights,
 * shadows, warmth/tint, and Camera2 hardware EDGE_MODE / NOISE_REDUCTION_MODE.
 */
@Composable
fun VideoTuningSheet(
    accentColor: Color,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { VideoTuningController.ensureLoaded(context) }
    val cfg by VideoTuningController.config.collectAsState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.76f)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(Color(0xFF101014))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .verticalScroll(rememberScrollState())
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
                    Text("Video Image Tuning", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text("Sharpening · Noise · Tone · Color · ISP", color = accentColor, fontSize = 11.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { VideoTuningController.reset(context) }) {
                        Text("Reset", color = Color(0xFF9CA3AF), fontSize = 12.sp)
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = Color.White, fontSize = 13.sp)
                    }
                }
            }

            // 1-tap Presets
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                VideoTuningController.VideoTuningPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = cfg == preset.config,
                        onClick = { VideoTuningController.update(context) { preset.config } },
                        label = { Text(preset.label, fontSize = 11.sp) },
                    )
                }
            }

            // Camera2 Hardware Edge & NR Modes
            Text("Hardware Sharpening (EDGE_MODE)", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                VideoTuningController.HardwareMode.entries.forEach { mode ->
                    FilterChip(
                        selected = cfg.edgeMode == mode,
                        onClick = { VideoTuningController.update(context) { it.copy(edgeMode = mode) } },
                        label = { Text(mode.label, fontSize = 11.sp) },
                    )
                }
            }

            Text("Hardware Noise Reduction (NR_MODE)", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                VideoTuningController.HardwareMode.entries.forEach { mode ->
                    FilterChip(
                        selected = cfg.nrMode == mode,
                        onClick = { VideoTuningController.update(context) { it.copy(nrMode = mode) } },
                        label = { Text(mode.label, fontSize = 11.sp) },
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            TuningSlider("Sharpening", cfg.sharpening, 0f..1f, "${(cfg.sharpening * 100).roundToInt()}%", accentColor) { v ->
                VideoTuningController.update(context) { it.copy(sharpening = v) }
            }
            TuningSlider("Luma Noise Reduction", cfg.lumaNoiseReduction, 0f..1f, "${(cfg.lumaNoiseReduction * 100).roundToInt()}%", accentColor) { v ->
                VideoTuningController.update(context) { it.copy(lumaNoiseReduction = v) }
            }
            TuningSlider("Chroma Denoise", cfg.chromaDenoise, 0f..1f, "${(cfg.chromaDenoise * 100).roundToInt()}%", accentColor) { v ->
                VideoTuningController.update(context) { it.copy(chromaDenoise = v) }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            TuningSlider("Contrast", cfg.contrast, -50f..50f, String.format(Locale.US, "%+.0f", cfg.contrast), accentColor) { v ->
                VideoTuningController.update(context) { it.copy(contrast = v) }
            }
            TuningSlider("Saturation", cfg.saturation, -50f..50f, String.format(Locale.US, "%+.0f", cfg.saturation), accentColor) { v ->
                VideoTuningController.update(context) { it.copy(saturation = v) }
            }
            TuningSlider("Highlights", cfg.highlights, -50f..50f, String.format(Locale.US, "%+.0f", cfg.highlights), accentColor) { v ->
                VideoTuningController.update(context) { it.copy(highlights = v) }
            }
            TuningSlider("Shadows", cfg.shadows, -50f..50f, String.format(Locale.US, "%+.0f", cfg.shadows), accentColor) { v ->
                VideoTuningController.update(context) { it.copy(shadows = v) }
            }
            TuningSlider("Warmth", cfg.warmth, -50f..50f, String.format(Locale.US, "%+.0f", cfg.warmth), accentColor) { v ->
                VideoTuningController.update(context) { it.copy(warmth = v) }
            }
            TuningSlider("Tint (G / M)", cfg.tint, -50f..50f, String.format(Locale.US, "%+.0f", cfg.tint), accentColor) { v ->
                VideoTuningController.update(context) { it.copy(tint = v) }
            }
        }
    }
}

@Composable
private fun TuningSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    readout: String,
    accentColor: Color,
    onCommit: (Float) -> Unit,
) {
    var drag by remember(value) { mutableFloatStateOf(value.coerceIn(range.start, range.endInclusive)) }
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color.White, fontSize = 12.sp)
            Text(readout, color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = drag,
            onValueChange = { drag = it },
            onValueChangeFinished = { onCommit(drag) },
            valueRange = range,
        )
    }
}
