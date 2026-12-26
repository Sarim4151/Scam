package com.hinnka.mycamera.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.camera.VirtualNdCapture
import com.hinnka.mycamera.camera.VirtualNdStop
import com.hinnka.mycamera.ui.theme.RangefinderTypography
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Compact frosted-dark floating right-side Virtual ND card matching the Virtual Reflector panel.
 * Displays live EV / transmittance readout, tick-mark slider, and one-tap stop pills while
 * leaving the live viewfinder unobstructed on the left.
 */
@Composable
fun VirtualNdSidePanel(
    currentStop: VirtualNdStop,
    accumulationState: VirtualNdCapture.AccumulationState,
    accentColor: Color,
    onSelectStop: (VirtualNdStop) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val stops = VirtualNdStop.entries
    val ev = if (currentStop == VirtualNdStop.OFF) 0.0 else -(ln(currentStop.targetFrames.toDouble()) / ln(2.0))
    val transmittancePct = (100.0 / currentStop.targetFrames.coerceAtLeast(1)).coerceIn(0.1, 100.0)
    val panelShape = RoundedCornerShape(18.dp)

    Column(
        modifier = modifier
            .width(230.dp)
            .clip(panelShape)
            .background(Color(0xDC141416))
            .border(1.dp, Color.White.copy(alpha = 0.14f), panelShape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Virtual ND",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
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

        Spacer(modifier = Modifier.height(10.dp))

        // Live EV & light transmittance readout
        Text(
            text = "${String.format(java.util.Locale.US, "%.1f", ev)} EV · ${String.format(java.util.Locale.US, "%.1f", transmittancePct)}% level",
            style = RangefinderTypography.TabularTelemetry,
            color = if (currentStop == VirtualNdStop.OFF) Color.White.copy(alpha = 0.78f) else accentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = if (currentStop == VirtualNdStop.OFF) "Bypassed (single frame)" else "Stacks ${currentStop.targetFrames} handheld linear frames",
            color = Color.White.copy(alpha = 0.52f),
            fontSize = 9.5.sp,
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Tick-mark ruler above slider
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .padding(horizontal = 8.dp),
        ) {
            val totalTicks = 24
            for (i in 0..totalTicks) {
                val x = size.width * (i.toFloat() / totalTicks)
                val major = i % 6 == 0
                drawLine(
                    color = if (major) Color.White.copy(alpha = 0.58f) else Color.White.copy(alpha = 0.22f),
                    start = Offset(x, if (major) 0f else size.height * 0.42f),
                    end = Offset(x, size.height),
                    strokeWidth = if (major) 1.6f else 1f,
                )
            }
        }

        Slider(
            value = currentStop.ordinal.toFloat(),
            onValueChange = { raw ->
                val idx = raw.roundToInt().coerceIn(0, stops.lastIndex)
                val next = stops[idx]
                if (next != currentStop) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectStop(next)
                }
            },
            valueRange = 0f..stops.lastIndex.toFloat(),
            steps = (stops.size - 2).coerceAtLeast(0),
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = accentColor,
                inactiveTrackColor = Color.White.copy(alpha = 0.18f),
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
            modifier = Modifier.height(26.dp),
        )

        Spacer(modifier = Modifier.height(8.dp))

        // One-tap stop pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            stops.forEach { stop ->
                val selected = stop == currentStop
                val shape = RoundedCornerShape(7.dp)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(shape)
                        .background(if (selected) accentColor.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f))
                        .border(
                            width = 1.dp,
                            color = if (selected) accentColor else Color.White.copy(alpha = 0.10f),
                            shape = shape,
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectStop(stop)
                        }
                        .padding(vertical = 5.dp),
                ) {
                    Text(
                        text = if (stop == VirtualNdStop.OFF) "Off" else stop.label.removePrefix("ND"),
                        color = if (selected) accentColor else Color.White.copy(alpha = 0.80f),
                        fontSize = 9.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }

        if (accumulationState.isActive) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Stacking ${accumulationState.accumulatedFrames}/${accumulationState.targetFrames} frames…",
                style = RangefinderTypography.TabularTelemetry,
                color = accentColor,
                fontSize = 9.5.sp,
            )
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { accumulationState.progress },
                color = accentColor,
                trackColor = Color.White.copy(alpha = 0.14f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp)),
            )
        }
    }
}
