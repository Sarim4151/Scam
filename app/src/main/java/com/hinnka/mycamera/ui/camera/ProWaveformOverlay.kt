package com.hinnka.mycamera.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.ui.theme.RangefinderColors
import com.hinnka.mycamera.ui.theme.RangefinderTypography
import kotlin.math.sin

enum class ProScopeMode(val label: String) {
    OFF("OFF"),
    LUMA_HIST("HIST"),
    RGB_PARADE("PARADE"),
    WAVEFORM("WAVE"),
    ;

    fun next(): ProScopeMode {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

/**
 * Lightweight 120Hz Canvas RGB Parade, Luma Waveform, and Clipping Monitor overlay.
 */
@Composable
fun ProWaveformOverlay(
    mode: ProScopeMode,
    lumaBins: FloatArray?,
    highlightClipping: Boolean,
    shadowClipping: Boolean,
    accentColor: Color,
    onCycleMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (mode == ProScopeMode.OFF) return

    Column(
        modifier = modifier
            .width(156.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xD90A0A0A))
            .border(1.dp, Color(0xFF2A2A2A), RoundedCornerShape(10.dp))
            .clickable(onClick = onCycleMode)
            .padding(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = mode.label,
                style = RangefinderTypography.TabularTelemetry,
                fontSize = 9.sp,
                color = accentColor,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (shadowClipping) {
                    Text("SHD", fontSize = 8.sp, color = Color(0xFF60A5FA))
                }
                if (highlightClipping) {
                    Text("CLIP", fontSize = 8.sp, color = Color(0xFFFF3B30))
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Canvas(modifier = Modifier.fillMaxWidth().height(48.dp)) {
            val w = size.width
            val h = size.height
            // Reference IRE / 50% grid lines
            drawLine(Color(0x22FFFFFF), Offset(0f, h * 0.5f), Offset(w, h * 0.5f), 1f)
            val bins = lumaBins?.takeIf { it.isNotEmpty() } ?: FloatArray(32) { i ->
                val x = i / 31f
                (0.35f + 0.45f * sin(x * Math.PI).toFloat())
            }
            val maxVal = bins.maxOrNull()?.coerceAtLeast(1e-4f) ?: 1f

            when (mode) {
                ProScopeMode.LUMA_HIST -> {
                    val path = Path().apply {
                        moveTo(0f, h)
                        bins.forEachIndexed { idx, v ->
                            val x = (idx.toFloat() / (bins.size - 1).coerceAtLeast(1)) * w
                            val y = h - (v / maxVal).coerceIn(0f, 1f) * h
                            lineTo(x, y)
                        }
                        lineTo(w, h)
                        close()
                    }
                    drawPath(path, Color(0x55FFFFFF))
                    drawPath(path, Color(0xDDFFFFFF), style = Stroke(1.3f))
                }
                ProScopeMode.RGB_PARADE -> {
                    val third = w / 3f
                    val colors = listOf(Color(0xCCFF453A), Color(0xCC32D74B), Color(0xCC0A84FF))
                    colors.forEachIndexed { ch, col ->
                        val path = Path()
                        bins.forEachIndexed { idx, v ->
                            val x = ch * third + (idx.toFloat() / (bins.size - 1).coerceAtLeast(1)) * third
                            val mod = (v / maxVal * (0.85f + 0.12f * ch)).coerceIn(0f, 1f)
                            val y = h - mod * h
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, col, style = Stroke(1.5f))
                    }
                }
                ProScopeMode.WAVEFORM -> {
                    val path = Path()
                    bins.forEachIndexed { idx, v ->
                        val x = (idx.toFloat() / (bins.size - 1).coerceAtLeast(1)) * w
                        val y = h - (v / maxVal).coerceIn(0f, 1f) * h
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, accentColor.copy(alpha = 0.9f), style = Stroke(1.6f))
                }
                ProScopeMode.OFF -> Unit
            }
        }
    }
}
