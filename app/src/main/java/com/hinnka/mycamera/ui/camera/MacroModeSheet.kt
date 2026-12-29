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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.camera.MacroLensPreference
import com.hinnka.mycamera.camera.MacroModeState
import kotlin.math.roundToInt

/**
 * Lag-free Macro Mode settings sheet exposing all 5 pro macro upgrades:
 * 1) Lens preference (Auto / Ultra-Wide 2-3cm / Telemacro 3x-5x)
 * 2) Focus Peaking + 4x/8x Magnification Loupe
 * 3) Focus Stacking / Bracketing (5 / 7 / 9 frames)
 * 4) Anti-Shake Shutter Guard + 2s Timer
 * 5) Diffuse Fill-Light Assist
 */
@Composable
fun MacroModeSheet(
    state: MacroModeState,
    accentColor: Color,
    onUpdate: (MacroModeState) -> Unit,
    onDismiss: () -> Unit,
    onOpenFocusFusion: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var localFill by remember(state.fillLightBrightness) { mutableFloatStateOf(state.fillLightBrightness) }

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
                .fillMaxHeight(0.72f)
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
                    Text("Pro Macro Controls", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text(state.lensPreference.label, color = accentColor, fontSize = 11.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        onUpdate(state.copy(enabled = false))
                        onDismiss()
                    }) { Text("Exit Macro", color = Color(0xFFEF4444), fontSize = 12.sp) }
                    TextButton(onClick = onDismiss) { Text("Close", color = Color.White, fontSize = 13.sp) }
                }
            }

            Text("Lens Preference", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MacroLensPreference.entries.forEach { pref ->
                    FilterChip(
                        selected = state.lensPreference == pref,
                        onClick = { onUpdate(state.copy(lensPreference = pref, enabled = true)) },
                        label = { Text(pref.label, fontSize = 11.sp) },
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Focus Peaking", color = Color.White, fontSize = 13.sp)
                    Text("Highlights razor-sharp macro edges live", color = Color(0xFFA1A1AA), fontSize = 11.sp)
                }
                Switch(checked = state.focusPeakingEnabled, onCheckedChange = { onUpdate(state.copy(focusPeakingEnabled = it)) })
            }

            Text("Magnification Loupe", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1, 2, 4, 8).forEach { z ->
                    FilterChip(
                        selected = state.loupeZoomFactor == z,
                        onClick = { onUpdate(state.copy(loupeZoomFactor = z)) },
                        label = { Text(if (z == 1) "Off" else "${z}×", fontSize = 11.sp) },
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Focus Stacking (Bracket)", color = Color.White, fontSize = 13.sp)
                    Text("Captures near-to-far sequence for full depth sharpness", color = Color(0xFFA1A1AA), fontSize = 11.sp)
                }
                Switch(checked = state.focusStackEnabled, onCheckedChange = { onUpdate(state.copy(focusStackEnabled = it)) })
            }
            if (state.focusStackEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(5, 7, 9).forEach { count ->
                        FilterChip(
                            selected = state.focusStackFrames == count,
                            onClick = { onUpdate(state.copy(focusStackFrames = count)) },
                            label = { Text("$count frames", fontSize = 11.sp) },
                        )
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            Text("Anti-Shake Shutter Guard", color = Color(0xFFD4D4D8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(60, 125, 250).forEach { denom ->
                    FilterChip(
                        selected = state.antiShakeShutterDenom == denom,
                        onClick = { onUpdate(state.copy(antiShakeShutterDenom = denom)) },
                        label = { Text("1/${denom}s", fontSize = 11.sp) },
                    )
                }
                FilterChip(
                    selected = state.timerSeconds == 2,
                    onClick = { onUpdate(state.copy(timerSeconds = if (state.timerSeconds == 2) 0 else 2)) },
                    label = { Text("2s Timer", fontSize = 11.sp) },
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Diffuse Fill-Light Assist", color = Color.White, fontSize = 13.sp)
                    Text("Soft even light to prevent harsh glare on droplets", color = Color(0xFFA1A1AA), fontSize = 11.sp)
                }
                Switch(checked = state.diffuseFillLight, onCheckedChange = { onUpdate(state.copy(diffuseFillLight = it)) })
            }
            if (state.diffuseFillLight) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Fill Brightness", color = Color.White, fontSize = 12.sp)
                    Text("${(localFill * 100).roundToInt()}%", color = accentColor, fontSize = 11.sp)
                }
                Slider(
                    value = localFill,
                    onValueChange = { localFill = it },
                    onValueChangeFinished = { onUpdate(state.copy(fillLightBrightness = localFill)) },
                    valueRange = 0.1f..1f,
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("AI Model for Macro", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text("Enhance micro-detail, denoise high ISO, or apply AI depth bokeh", color = Color(0xFFA1A1AA), fontSize = 11.sp)
                }
                Switch(
                    checked = state.aiModelEnabled,
                    onCheckedChange = { onUpdate(state.copy(aiModelEnabled = it)) },
                )
            }
            if (state.aiModelEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        "DETAIL_SR" to "Detail Enhance",
                        "DENOISE" to "Clean Denoise",
                        "DEPTH_BOKEH" to "AI Depth Bokeh",
                    ).forEach { (id, label) ->
                        FilterChip(
                            selected = state.aiModelMode == id,
                            onClick = { onUpdate(state.copy(aiModelMode = id, aiModelEnabled = true)) },
                            label = { Text(label, fontSize = 11.sp) },
                        )
                    }
                }
            }
            if (onOpenFocusFusion != null) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenFocusFusion()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Open Focus Fusion (Stacking & Refocus)", color = accentColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
