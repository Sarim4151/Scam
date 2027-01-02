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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.lut.ColorSliceStore
import com.hinnka.mycamera.lut.LiveColorSliceVector
import com.hinnka.mycamera.lut.LiveSliceVec
import java.util.Locale

private fun vecDotColor(v: LiveColorSliceVector): Color = when (v) {
    LiveColorSliceVector.RED -> Color(0xFFFF5252)
    LiveColorSliceVector.SKIN -> Color(0xFFFFA06B)
    LiveColorSliceVector.YELLOW -> Color(0xFFFFD54F)
    LiveColorSliceVector.GREEN -> Color(0xFF66BB6A)
    LiveColorSliceVector.CYAN -> Color(0xFF26C6DA)
    LiveColorSliceVector.BLUE -> Color(0xFF538DFF)
}

@Composable
fun LiveColorSliceBar(
    visible: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val state by ColorSliceStore.state.collectAsState()
    var selectedVec by remember { mutableStateOf(LiveColorSliceVector.SKIN) }

    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        val current = state.vectors.getOrNull(selectedVec.index) ?: LiveSliceVec()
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
                Text(
                    text = "ColorSlice 6-Vector (Live)",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Reset",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { ColorSliceStore.reset() }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                    Text(
                        text = "Done",
                        color = accentColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { ColorSliceStore.update { it.copy(panelOpen = false) } }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiveColorSliceVector.entries.forEach { vec ->
                    val sel = selectedVec == vec
                    val dot = vecDotColor(vec)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (sel) accentColor else Color.White.copy(alpha = 0.10f))
                            .clickable { selectedVec = vec }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dot))
                        Text(
                            text = vec.label,
                            color = if (sel) Color.Black else Color.White,
                            fontSize = 11.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }

            LiveSliceSlider("Hue", current.hueShift, -0.35f..0.35f, accentColor) { v ->
                ColorSliceStore.update {
                    val cur = it.vectors.getOrNull(selectedVec.index) ?: LiveSliceVec()
                    it.withVector(selectedVec, cur.copy(hueShift = v))
                }
            }
            LiveSliceSlider("Sat", current.sat, -0.8f..0.8f, accentColor) { v ->
                ColorSliceStore.update {
                    val cur = it.vectors.getOrNull(selectedVec.index) ?: LiveSliceVec()
                    it.withVector(selectedVec, cur.copy(sat = v))
                }
            }
            LiveSliceSlider("Density", current.density, -0.5f..0.8f, accentColor) { v ->
                ColorSliceStore.update {
                    val cur = it.vectors.getOrNull(selectedVec.index) ?: LiveSliceVec()
                    it.withVector(selectedVec, cur.copy(density = v))
                }
            }
            LiveSliceSlider("Film Density", state.subtractiveDensity, 0f..1f, accentColor) { v ->
                ColorSliceStore.update { it.copy(enabled = true, subtractiveDensity = v) }
            }
        }
    }
}

@Composable
private fun LiveSliceSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    onChange: (Float) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 10.sp,
            modifier = Modifier.width(64.dp),
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor),
            modifier = Modifier.weight(1f).height(24.dp),
        )
        Text(
            text = String.format(Locale.US, "%+.2f", value),
            color = accentColor,
            fontSize = 10.sp,
            modifier = Modifier.width(36.dp),
        )
    }
}
