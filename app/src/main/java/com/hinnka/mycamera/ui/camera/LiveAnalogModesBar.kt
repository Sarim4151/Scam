package com.hinnka.mycamera.ui.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.lut.AnalogCreativeMode
import com.hinnka.mycamera.lut.AnalogCreativeStore
import java.util.Locale

@Composable
fun LiveAnalogModesBar(
    visible: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val s by AnalogCreativeStore.state.collectAsState()
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xCC0D0D12))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Analog Modes (Isolated)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(s.mode.subtitle, color = Color.White.copy(alpha = 0.58f), fontSize = 10.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Off",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable { AnalogCreativeStore.reset() }.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                    Text(
                        "Done",
                        color = accentColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable { AnalogCreativeStore.update { it.copy(panelOpen = false) } }.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AnalogCreativeMode.entries.forEach { mode ->
                    val sel = s.mode == mode
                    Text(
                        text = mode.label,
                        color = if (sel) Color.Black else Color.White,
                        fontSize = 11.sp,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (sel) accentColor else Color.White.copy(alpha = 0.12f))
                            .clickable { AnalogCreativeStore.selectMode(mode) }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
            if (s.mode != AnalogCreativeMode.OFF) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (s.mode == AnalogCreativeMode.SPEKTRA_DIR) {
                        Text(
                            text = if (s.grainEnabled) "Grain ON" else "Grain OFF",
                            color = if (s.grainEnabled) Color.Black else Color.White.copy(alpha = 0.75f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (s.grainEnabled) accentColor else Color.White.copy(alpha = 0.14f))
                                .clickable { AnalogCreativeStore.update { it.copy(grainEnabled = !it.grainEnabled) } }
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                    Text("Intensity", color = Color.White.copy(alpha = 0.8f), fontSize = 10.sp, modifier = Modifier.width(56.dp))
                    Slider(
                        value = s.intensity.coerceIn(0f, 1f),
                        onValueChange = { v -> AnalogCreativeStore.update { it.copy(intensity = v) } },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor),
                        modifier = Modifier.weight(1f).height(24.dp),
                    )
                    Text(
                        String.format(Locale.US, "%d%%", (s.intensity * 100).toInt()),
                        color = accentColor,
                        fontSize = 10.sp,
                        modifier = Modifier.width(34.dp),
                    )
                }
            }
        }
    }
}
