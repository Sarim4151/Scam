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
import com.hinnka.mycamera.lut.ColorScienceStore
import java.util.Locale

@Composable
fun LiveColorScienceBar(
    visible: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val s by ColorScienceStore.state.collectAsState()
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
                Text("Color Science (6-Stage Live)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Reset",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable { ColorScienceStore.reset() }.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                    Text(
                        "Done",
                        color = accentColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable { ColorScienceStore.update { it.copy(panelOpen = false) } }.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SciChip("ACES RGC", s.acesRgcEnabled, accentColor) {
                    ColorScienceStore.update { it.copy(acesRgcEnabled = !it.acesRgcEnabled) }
                }
                SciChip("Lens CCM", s.lensMatchEnabled, accentColor) {
                    ColorScienceStore.update { it.copy(lensMatchEnabled = !it.lensMatchEnabled) }
                }
                SciChip("CAT16", s.cat16Strength > 0.01f, accentColor) {
                    ColorScienceStore.update { it.copy(cat16Strength = if (it.cat16Strength > 0.01f) 0f else 0.7f) }
                }
                SciChip("FPE Dye", s.fpeDyeStrength > 0.01f, accentColor) {
                    ColorScienceStore.update { it.copy(fpeDyeStrength = if (it.fpeDyeStrength > 0.01f) 0f else 0.55f) }
                }
            }
            SciSlider("Skin Anchor", s.skinAnchorStrength, 0f..1f, accentColor) { v -> ColorScienceStore.update { it.copy(skinAnchorStrength = v) } }
            SciSlider("HL Roll-Off", s.highlightRollOff, 0f..1f, accentColor) { v -> ColorScienceStore.update { it.copy(highlightRollOff = v) } }
            SciSlider("CAT16 Warm", s.cat16WarmthShift, -1f..1f, accentColor) { v -> ColorScienceStore.update { it.copy(cat16WarmthShift = v, cat16Strength = if (v != 0f) maxOf(it.cat16Strength, 0.7f) else it.cat16Strength) } }
            SciSlider("FPE Film", s.fpeDyeStrength, 0f..1f, accentColor) { v -> ColorScienceStore.update { it.copy(fpeDyeStrength = v) } }
        }
    }
}

@Composable
private fun SciChip(label: String, active: Boolean, accentColor: Color, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (active) Color.Black else Color.White,
        fontSize = 11.sp,
        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) accentColor else Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun SciSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, accentColor: Color, onChange: (Float) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = Color.White.copy(alpha = 0.8f), fontSize = 10.sp, modifier = Modifier.width(68.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor),
            modifier = Modifier.weight(1f).height(24.dp),
        )
        Text(String.format(Locale.US, "%+.2f", value), color = accentColor, fontSize = 10.sp, modifier = Modifier.width(36.dp))
    }
}
