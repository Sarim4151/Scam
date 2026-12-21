package com.hinnka.mycamera.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import com.hinnka.mycamera.camera.DeviceCapabilityProfile
import com.hinnka.mycamera.ui.theme.AccentColor

@Composable
internal fun DeviceProfileDiagnosticsPage(
    useP3ColorSpace: Boolean,
    applyUltraHDR: Boolean,
) {
    val context = LocalContext.current
    val snapshot by DeviceCapabilityProfile.profileFlow.collectAsState()

    LaunchedEffect(Unit) {
        DeviceCapabilityProfile.refresh(context, probeGpuIfNeeded = true)
    }

    val current = snapshot ?: DeviceCapabilityProfile.getSnapshot(context)
    val encoder = current.displayAndEncoder
    val gpu = current.gpu
    val res = current.resources

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Live Hardware & Pipeline Capabilities",
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 13.sp,
            )
            Text(
                text = "Refresh",
                color = AccentColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(AccentColor.copy(alpha = 0.14f))
                    .clickable {
                        DeviceCapabilityProfile.refresh(context, probeGpuIfNeeded = true)
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        DiagnosticsGroup(title = "GPU & Color Pipeline") {
            DiagnosticsRow("OpenGL ES", gpu.glVersion.ifBlank { "Probing..." })
            DiagnosticsRow("Active FBO Precision", gpu.activePrecisionLabel)
            DiagnosticsRow("LUT Sampling", gpu.lutSamplingLabel)
            DiagnosticsRow("Max 3D LUT Size", "${gpu.max3dTextureSize} (Target ${gpu.recommendedLutSize}\u00B3)")
            val outputSpaceLabel = buildString {
                append(if (useP3ColorSpace) "Display P3" else "sRGB")
                if (applyUltraHDR) append(" + UltraHDR Gainmap")
            }
            DiagnosticsRow("Output Color Space", outputSpaceLabel)
            DiagnosticsRow(
                "Display Gamut / HDR",
                "${if (encoder.isWideColorGamut) "Wide Gamut (P3)" else "sRGB"} · ${if (encoder.isHdrDisplay) "HDR" else "SDR"}",
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        DiagnosticsGroup(title = "Video & Hardware Encoder") {
            DiagnosticsRow("Max HEVC Resolution", "${encoder.maxHevcWidth}×${encoder.maxHevcHeight}")
            DiagnosticsRow("HEVC 10-bit (Main10)", if (encoder.supportsHevc10Bit) "Supported" else "8-bit only")
            DiagnosticsRow("Max Encoder FPS", "${encoder.maxHevcFps} fps")
            DiagnosticsRow("Max Hardware Bitrate", "${encoder.maxHevcBitrateMbps} Mbps")
        }

        Spacer(modifier = Modifier.height(14.dp))

        DiagnosticsGroup(title = "Memory, CPU & Thermal Budget") {
            val availMb = res.availMemBytes / (1024 * 1024)
            val totalMb = res.totalMemBytes / (1024 * 1024)
            DiagnosticsRow("Live Free / Total RAM", "$availMb MB / $totalMb MB")
            DiagnosticsRow("CPU Parallelism", "${res.cpuCores} cores")
            DiagnosticsRow("Dynamic Max RAW Burst", "${current.dynamicMaxRawBurstFrames} frames")
            DiagnosticsRow("Thermal Status", res.thermalStatusLabel)
            DiagnosticsRow("Backoff State", res.backoffStateLabel)
            DiagnosticsRow("Anscombe VST Denoise", "Active (HDR+ Wiener)")
            DiagnosticsRow("Color Pipeline", "21 Engines · ACES RGC · OkLCh")
            DiagnosticsRow("FidelityFX CAS / RCAS", "Ready (Zero-Halo Detail)")
            DiagnosticsRow("Virtual Lighting", "3D Depth Normals + ML Kit Objects")
        }

        Spacer(modifier = Modifier.height(14.dp))

        DiagnosticsGroup(title = "Per-Lens Camera2 Capabilities (${current.lenses.size})") {
            current.lenses.forEachIndexed { index, lens ->
                if (index > 0) {
                    HorizontalDivider(
                        color = Color.White.copy(alpha = 0.08f),
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
                val kind = if (lens.isPhysical) "Physical" else "Logical"
                val focal = lens.focalLengths.firstOrNull()?.let { "${it}mm" } ?: "-"
                DiagnosticsRow(
                    "Camera ${lens.cameraId} (${lens.facingLabel}, $kind, $focal)",
                    lens.hardwareLevelLabel,
                )
                val rawStr = if (lens.supportsRaw && lens.maxRawSize != null) {
                    "${lens.maxRawSize.width}×${lens.maxRawSize.height} (${lens.rawFormatLabel})"
                } else {
                    "Not supported"
                }
                DiagnosticsRow("  Max RAW", rawStr)
                val jpegStr = lens.maxJpegSize?.let { "${it.width}×${it.height}" } ?: "-"
                val jpegrStr = lens.maxJpegRSize?.let { " · JPEG_R ${it.width}×${it.height}" } ?: ""
                DiagnosticsRow("  Max Photo", "$jpegStr$jpegrStr")
                DiagnosticsRow("  Color Calibration", lens.forwardMatrixStatus)
                val extras = buildList {
                    add("Max ${lens.maxFps}fps")
                    if (lens.supportsOis) add("OIS")
                    if (lens.supportsPreviewStabilization) add("PreviewStab")
                    if (lens.supportsP010) add("P010")
                    if (lens.supportsDisplayP3) add("P3")
                }.joinToString(" · ")
                DiagnosticsRow("  Features", extras)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        val backLens = current.lenses.firstOrNull {
            it.lensFacing == android.hardware.camera2.CameraCharacteristics.LENS_FACING_BACK
        } ?: current.lenses.firstOrNull()
        DiagnosticsGroup(title = "Peak ISP Pipeline") {
            DiagnosticsRow(
                "1. Optical Calibration",
                buildString {
                    append(if (backLens?.supportsLensShadingMap == true) "LSC Map" else "Static")
                    append(" • ")
                    append(if (backLens?.supportsHotPixelHq == true) "HotPixel HQ" else "Std")
                    append(" • ")
                    append(if (backLens?.supportsAberrationHq == true) "CA HQ" else "Std")
                },
            )
            DiagnosticsRow("2. Bayer Highlight Recovery", "Active (Inpaint Opposed Linear)")
            DiagnosticsRow(
                "3. HDR+ Wiener Tile Merge",
                "Active (16×16 / 32×32 Low-Light, Max ${current.dynamicMaxRawBurstFrames}f)",
            )
            DiagnosticsRow("4. Polyblur Deconvolution", "Active (Auto Anti-Ringing GLSL)")
            DiagnosticsRow("5. Green Eq & Fringe Suppr.", "Active (Linear Edge-Aware CA)")
            DiagnosticsRow("6. Guided-Filter Linear LTM", "Active (Pre-Curve Halo-Free)")
        }

        Spacer(modifier = Modifier.height(12.dp))
        SessionDiagnosticsSection()
    }
}

@Composable
private fun SessionDiagnosticsSection() {
    val context = LocalContext.current
    var minLevel by remember { mutableStateOf(com.hinnka.mycamera.utils.PLog.LogLevel.VERBOSE) }
    var tagFilter by remember { mutableStateOf("") }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    var refreshTick by remember { mutableStateOf(0) }
    val logs = remember(minLevel, tagFilter, refreshTick) {
        com.hinnka.mycamera.utils.PLog.getFilteredLogs(minLevel, tagFilter).take(120)
    }

    DiagnosticsGroup(title = "Crash & Session Diagnostics (2000-line buffer)") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(
                com.hinnka.mycamera.utils.PLog.LogLevel.VERBOSE to "All",
                com.hinnka.mycamera.utils.PLog.LogLevel.WARNING to "Warn+",
                com.hinnka.mycamera.utils.PLog.LogLevel.ERROR to "Error",
            ).forEach { (lvl, label) ->
                val selected = minLevel == lvl
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) AccentColor.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f))
                        .clickable { minLevel = lvl }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "Export Log",
                color = AccentColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(AccentColor.copy(alpha = 0.16f))
                    .clickable {
                        val exported = com.hinnka.mycamera.utils.PLog.exportDiagnosticsFile(context)
                        exportMessage = exported?.let { "Saved: ${it.absolutePath}" } ?: "Export failed"
                        refreshTick++
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = tagFilter,
            onValueChange = { tagFilter = it },
            placeholder = { Text("Filter by tag or message", fontSize = 12.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        exportMessage?.let { msg ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = msg, color = AccentColor, fontSize = 11.sp)
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (logs.isEmpty()) {
            Text(
                text = "No matching retained log entries.",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 11.sp,
            )
        } else {
            logs.forEach { entry ->
                Text(
                    text = entry.getFormattedLog(),
                    color = if (entry.level == com.hinnka.mycamera.utils.PLog.LogLevel.ERROR) {
                        Color(0xFFFF7A7A)
                    } else if (entry.level == com.hinnka.mycamera.utils.PLog.LogLevel.WARNING) {
                        Color(0xFFFFD166)
                    } else {
                        Color.White.copy(alpha = 0.78f)
                    },
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    modifier = Modifier.padding(vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun DiagnosticsGroup(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(14.dp),
    ) {
        Text(
            text = title,
            color = AccentColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun DiagnosticsRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.72f),
            fontSize = 12.sp,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}
