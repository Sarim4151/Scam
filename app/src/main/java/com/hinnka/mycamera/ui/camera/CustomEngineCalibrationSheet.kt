package com.hinnka.mycamera.ui.camera

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.raw.CustomEngineProfile
import com.hinnka.mycamera.raw.CustomEngineStore
import com.hinnka.mycamera.raw.RawRenderingEngine
import com.hinnka.mycamera.utils.PublicExportHelper
import java.util.Locale

/**
 * Lag-free Custom Engine Calibration Studio sheet (solid opaque container + local slider
 * drag state) allowing users to calibrate WB, tone curve, saturation, tint split, detail,
 * noise, grain, and halation — and export directly as a reusable `.cube` 3D LUT or JSON.
 */
@Composable
fun CustomEngineCalibrationSheet(
    accentColor: Color,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { CustomEngineStore.ensureLoaded(context) }

    val profiles by CustomEngineStore.profiles.collectAsState()
    val active by CustomEngineStore.activeProfile.collectAsState()

    val baseChoices = remember {
        listOf(
            RawRenderingEngine.NeutralTone,
            RawRenderingEngine.SoftPortrait,
            RawRenderingEngine.AgX,
            RawRenderingEngine.OpenDRT,
            RawRenderingEngine.Aces2,
            RawRenderingEngine.Standard,
            RawRenderingEngine.Leica,
            RawRenderingEngine.Canon,
            RawRenderingEngine.Lumix,
        )
    }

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
                .fillMaxHeight(0.82f)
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
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Custom Engine Studio", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text("Calibrate & export your own rendering engine", color = accentColor, fontSize = 11.sp)
                }
                TextButton(onClick = onDismiss) {
                    Text("Done", color = Color.White, fontSize = 13.sp)
                }
            }

            // Saved custom engines row
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                profiles.forEach { p ->
                    FilterChip(
                        selected = p.id == active.id,
                        onClick = { CustomEngineStore.selectProfile(context, p.id) },
                        label = { Text(p.name, fontSize = 11.sp) },
                    )
                }
                TextButton(onClick = {
                    CustomEngineStore.createNewProfile(context, "Custom ${profiles.size + 1}")
                }) {
                    Text("+ New", color = accentColor, fontSize = 12.sp)
                }
            }

            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = active.name,
                    onValueChange = { n -> CustomEngineStore.updateActive(context) { it.copy(name = n) } },
                    label = { Text("Engine Name", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text("Base Tone Engine", color = Color(0xFFA1A1AA), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    baseChoices.forEach { eng ->
                        FilterChip(
                            selected = active.baseEngine == eng.name,
                            onClick = { CustomEngineStore.updateActive(context) { it.copy(baseEngine = eng.name) } },
                            label = { Text(eng.name, fontSize = 11.sp) },
                        )
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Text("Tone Curve & Dynamic Range", color = Color(0xFFA1A1AA), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                CalibSlider("Exposure Bias", active.exposureEv, -2f..2f, { String.format(Locale.US, "%+.2f EV", it) }) { v ->
                    CustomEngineStore.updateActive(context) { it.copy(exposureEv = v) }
                }
                CalibSlider("Contrast Power", active.contrastPower, 0.6f..1.6f, { String.format(Locale.US, "%.2f", it) }) { v ->
                    CustomEngineStore.updateActive(context) { it.copy(contrastPower = v) }
                }
                CalibSlider("Highlight Shoulder Knee", active.shoulderKnee, 0.4f..0.95f, { String.format(Locale.US, "%.2f", it) }) { v ->
                    CustomEngineStore.updateActive(context) { it.copy(shoulderKnee = v) }
                }
                CalibSlider("Shadow Lift", active.shadowLift, 0f..0.2f, { String.format(Locale.US, "%.2f", it) }) { v ->
                    CustomEngineStore.updateActive(context) { it.copy(shadowLift = v) }
                }
                CalibSlider("Matte Black Point", active.blackPointLift, 0f..0.05f, { String.format(Locale.US, "%.3f", it) }) { v ->
                    CustomEngineStore.updateActive(context) { it.copy(blackPointLift = v) }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Text("Color, White Point & Split-Tone", color = Color(0xFFA1A1AA), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                CalibSlider("WB Temperature", active.wbTempShift, -1f..1f, { String.format(Locale.US, "%+.2f", it) }) { v ->
                    CustomEngineStore.updateActive(context) { it.copy(wbTempShift = v) }
                }
                CalibSlider("WB Tint (Green ↔ Magenta)", active.wbTintShift, -1f..1f, { String.format(Locale.US, "%+.2f", it) }) { v ->
                    CustomEngineStore.updateActive(context) { it.copy(wbTintShift = v) }
                }
                CalibSlider("Global Saturation", active.globalSaturation, 0f..1.8f, { String.format(Locale.US, "%.2f×", it) }) { v ->
                    CustomEngineStore.updateActive(context) { it.copy(globalSaturation = v) }
                }
                CalibSlider("Highlight Desaturation", active.highlightDesaturation, 0f..0.8f, { String.format(Locale.US, "%.0f%%", it * 100f) }) { v ->
                    CustomEngineStore.updateActive(context) { it.copy(highlightDesaturation = v) }
                }
                CalibSlider("Cool Shadow Tint", active.coolShadowTint, -0.2f..0.2f, { String.format(Locale.US, "%+.2f", it) }) { v ->
                    CustomEngineStore.updateActive(context) { it.copy(coolShadowTint = v) }
                }
                CalibSlider("Warm Highlight Tint", active.warmHighlightTint, -0.2f..0.2f, { String.format(Locale.US, "%+.2f", it) }) { v ->
                    CustomEngineStore.updateActive(context) { it.copy(warmHighlightTint = v) }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Text("Detail, Noise & Film Feel", color = Color(0xFFA1A1AA), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                CalibSlider("Sharpening Scale", active.sharpenScale, 0f..2f, { String.format(Locale.US, "%.2f×", it) }) { v ->
                    CustomEngineStore.updateActive(context) { it.copy(sharpenScale = v) }
                }
                CalibSlider("Luma Denoise Scale", active.denoiseLumaScale, 0f..2f, { String.format(Locale.US, "%.2f×", it) }) { v ->
                    CustomEngineStore.updateActive(context) { it.copy(denoiseLumaScale = v) }
                }
                CalibSlider("Chroma Denoise Scale", active.denoiseChromaScale, 0f..2f, { String.format(Locale.US, "%.2f×", it) }) { v ->
                    CustomEngineStore.updateActive(context) { it.copy(denoiseChromaScale = v) }
                }
                CalibSlider("Organic Grain", active.grainAmount, 0f..0.5f, { String.format(Locale.US, "%.0f%%", it * 200f) }) { v ->
                    CustomEngineStore.updateActive(context) { it.copy(grainAmount = v) }
                }
                CalibSlider("Red Halation", active.halationAmount, 0f..0.5f, { String.format(Locale.US, "%.0f%%", it * 200f) }) { v ->
                    CustomEngineStore.updateActive(context) { it.copy(halationAmount = v) }
                }
            }

            // Export / Copy / Reset actions
            val calibScope = rememberCoroutineScope()
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    modifier = Modifier.weight(1.1f),
                    onClick = {
                        val snapshot = active
                        calibScope.launch {
                            val importedId = withContext(Dispatchers.IO) {
                                val safeName = snapshot.name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "custom_engine" }
                                val cube = snapshot.buildCubeLutString(17)
                                val tmp = java.io.File(context.cacheDir, "${safeName}_apply.cube")
                                runCatching { tmp.writeText(cube) }
                                try {
                                    runCatching {
                                        com.hinnka.mycamera.data.CustomImportManager(context).importLut(
                                            uri = android.net.Uri.fromFile(tmp),
                                            displayName = snapshot.name.ifBlank { "Custom Engine" },
                                            category = "Custom",
                                        )
                                    }.getOrNull()
                                } finally {
                                    runCatching { if (tmp.exists()) tmp.delete() }
                                }
                            }
                            Toast.makeText(
                                context,
                                if (importedId != null) "Imported '${snapshot.name}' into LUT library!" else "Could not apply LUT",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                ) {
                    Text("Apply LUT", fontSize = 11.sp)
                }
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val snapshot = active
                        calibScope.launch {
                            val saved = withContext(Dispatchers.IO) {
                                val safeName = snapshot.name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "custom_engine" }
                                val cube = snapshot.buildCubeLutString(17)
                                PublicExportHelper.saveTextToDownloads(
                                    context = context,
                                    subDir = "Scam_LUTs",
                                    fileName = "${safeName}_${System.currentTimeMillis()}.cube",
                                    content = cube,
                                    mimeType = "text/plain",
                                )
                            }
                            Toast.makeText(
                                context,
                                if (saved != null) "Exported .cube: $saved" else "Export failed — check storage permission",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                ) {
                    Text("Export", fontSize = 11.sp)
                }
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Scam Custom Engine", active.toJson().toString()))
                        Toast.makeText(context, "Copied engine JSON", Toast.LENGTH_SHORT).show()
                    },
                ) {
                    Text("Copy JSON", fontSize = 12.sp)
                }
                TextButton(
                    onClick = {
                        CustomEngineStore.updateActive(context) {
                            CustomEngineProfile(id = it.id, name = it.name, baseEngine = it.baseEngine)
                        }
                    },
                ) {
                    Text("Reset", color = Color(0xFFEF4444), fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun CalibSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    formatValue: (Float) -> String,
    onCommit: (Float) -> Unit,
) {
    var dragValue by remember(value) { mutableFloatStateOf(value) }
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color.White, fontSize = 12.sp)
            Text(formatValue(dragValue), color = Color(0xFFD4D4D8), fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = dragValue,
            onValueChange = { dragValue = it },
            onValueChangeFinished = { onCommit(dragValue) },
            valueRange = range,
        )
    }
}
