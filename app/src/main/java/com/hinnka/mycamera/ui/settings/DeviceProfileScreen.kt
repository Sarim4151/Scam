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
            DiagnosticsRow("App Heap Limit", "${Runtime.getRuntime().maxMemory() / (1024 * 1024)} MB")
            DiagnosticsRow("Dynamic SR Max Edge", "${DeviceCapabilityProfile.recommendedMaxOutputEdge(context)} px")
            DiagnosticsRow("Dynamic Photo / Stack Edge", "${DeviceCapabilityProfile.recommendedProcessingEdge(context, 1)} / ${DeviceCapabilityProfile.recommendedProcessingEdge(context, 4)} px")
            DiagnosticsRow("Dynamic LUT Cache", "${DeviceCapabilityProfile.recommendedLutCacheCount(context)} LUTs")
            DiagnosticsRow("Dynamic Frame / Loc Cache", "${DeviceCapabilityProfile.recommendedFrameCacheCount(context)} / ${DeviceCapabilityProfile.recommendedLocationCacheCount(context)}")
            val galleryCacheMb = (
                DeviceCapabilityProfile.recommendedGalleryCacheBytes(context, 8) +
                    DeviceCapabilityProfile.recommendedGalleryCacheBytes(context, 12) +
                    DeviceCapabilityProfile.recommendedGalleryCacheBytes(context, 16)
                ) / (1024 * 1024)
            DiagnosticsRow("Dynamic Gallery Cache", "$galleryCacheMb MB (${DeviceCapabilityProfile.recommendedGallerySourceCacheCount(context)} src)")
            DiagnosticsRow("Dynamic Capture / Composite Edge", "${DeviceCapabilityProfile.recommendedCapturePreviewEdge(context, false)} / ${DeviceCapabilityProfile.recommendedCapturePreviewEdge(context, true)} px")
            DiagnosticsRow("Dynamic Preview Texture", "${DeviceCapabilityProfile.recommendedPreviewTextureLongEdge()} px long edge")
            DiagnosticsRow("Dynamic Virtual ND Cap", "${DeviceCapabilityProfile.recommendedVirtualNdMaxFrames(context, 64)} frames max")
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
        BenchmarkReportSection()

        Spacer(modifier = Modifier.height(12.dp))
        Hal50MpProbeSection()

        Spacer(modifier = Modifier.height(12.dp))
        SessionDiagnosticsSection()
    }
}

@Composable
private fun BenchmarkReportSection() {
    val context = LocalContext.current
    val uiState by com.hinnka.mycamera.benchmark.CameraBenchmarkRunner.state.collectAsState()
    var exportStatus by remember { mutableStateOf<String?>(null) }
    val report = uiState.lastReport

    DiagnosticsGroup(title = "Automated Camera Benchmark") {
        Text(
            text = "To test live preview, all 21 engines, scene modes, shaders, zoom, photo/RAW capture, and video recording, open the Camera viewfinder → More → Auto Benchmark.",
            color = Color.White.copy(alpha = 0.72f),
            fontSize = 11.sp,
        )
        Spacer(modifier = Modifier.height(8.dp))
        if (report == null) {
            Text(
                text = "No benchmark run recorded in this session yet.",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 11.sp,
            )
        } else {
            DiagnosticsRow("Last Result", report.shortSummary)
            DiagnosticsRow("Duration", "${"%.1f".format(java.util.Locale.US, report.totalDurationMs / 1000.0)} s")
            DiagnosticsRow("New Warn / Error", "${report.newWarningLogs.size} / ${report.newErrorLogs.size}")
            report.savedPath?.let { path ->
                Text(text = "Saved: $path", color = Color(0xFF7BE495), fontSize = 11.sp)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Re-Export Benchmark Report to Downloads",
                color = AccentColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(AccentColor.copy(alpha = 0.16f))
                    .clickable {
                        val saved = com.hinnka.mycamera.benchmark.CameraBenchmarkRunner.exportLastReport(context)
                        exportStatus = saved?.let { "Exported: $it" } ?: "Export failed"
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
            exportStatus?.let { msg ->
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = msg, color = Color(0xFF7BE495), fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun Hal50MpProbeSection() {
    val context = LocalContext.current
    var reportText by remember { mutableStateOf<String?>(null) }
    var savedPath by remember { mutableStateOf<String?>(null) }

    DiagnosticsGroup(title = "50MP / Max-Resolution HAL Probe") {
        Text(
            text = "Checks every camera ID for Android 12+ MAXIMUM_RESOLUTION streams, high-res output sizes, and vendor remosaic keys.",
            color = Color.White.copy(alpha = 0.72f),
            fontSize = 11.sp,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Run 50MP HAL Probe & Save to Downloads",
            color = AccentColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(AccentColor.copy(alpha = 0.16f))
                .clickable {
                    val report = buildHal50MpProbeReport(context)
                    reportText = report
                    val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
                        .format(java.util.Date())
                    savedPath = com.hinnka.mycamera.utils.PublicExportHelper.saveTextToDownloads(
                        context = context,
                        subDir = com.hinnka.mycamera.utils.PublicExportHelper.LOGS_SUBDIR,
                        fileName = "scam_hal_probe_$stamp.txt",
                        content = report,
                    )
                }
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
        savedPath?.let { path ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = "Saved: $path", color = Color(0xFF7BE495), fontSize = 11.sp)
        }
        reportText?.let { txt ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = txt,
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 10.sp,
                lineHeight = 14.sp,
            )
        }
    }
}

private fun buildHal50MpProbeReport(context: android.content.Context): String = buildString {
    val cm = context.getSystemService(android.content.Context.CAMERA_SERVICE) as? android.hardware.camera2.CameraManager
    if (cm == null) {
        appendLine("CameraManager unavailable")
        return@buildString
    }
    appendLine("=== SCAM 50MP / MAX-RES HAL PROBE ===")
    appendLine("Device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} (${android.os.Build.DEVICE})")
    appendLine("Android: ${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT})")
    appendLine("Board/SoC: ${android.os.Build.BOARD} / ${android.os.Build.HARDWARE}")
    appendLine()
    val keywords = listOf("remosaic", "fullsize", "full_size", "ultra", "highres", "high_res", "sensormode", "sensor_mode", "capture_mode", "50m", "quad")
    runCatching {
        cm.cameraIdList.forEach { id ->
            val ch = cm.getCameraCharacteristics(id)
            val facing = when (ch.get(android.hardware.camera2.CameraCharacteristics.LENS_FACING)) {
                android.hardware.camera2.CameraCharacteristics.LENS_FACING_BACK -> "BACK"
                android.hardware.camera2.CameraCharacteristics.LENS_FACING_FRONT -> "FRONT"
                else -> "EXT"
            }
            val pixelArr = ch.get(android.hardware.camera2.CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
            val activeArr = ch.get(android.hardware.camera2.CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
            val caps = ch.get(android.hardware.camera2.CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
            val hasUltraCap = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                caps.contains(android.hardware.camera2.CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_ULTRA_HIGH_RESOLUTION_SENSOR)
            } else false
            appendLine("Camera $id ($facing):")
            appendLine("  PIXEL_ARRAY_SIZE: $pixelArr | ACTIVE_ARRAY: ${activeArr?.width()}x${activeArr?.height()}")
            appendLine("  ULTRA_HIGH_RESOLUTION_SENSOR: $hasUltraCap")
            val stdMap = ch.get(android.hardware.camera2.CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            if (stdMap != null) {
                listOf(
                    "JPEG" to android.graphics.ImageFormat.JPEG,
                    "RAW_SENSOR" to android.graphics.ImageFormat.RAW_SENSOR,
                    "YUV_420_888" to android.graphics.ImageFormat.YUV_420_888,
                ).forEach { (label, fmt) ->
                    val maxStd = stdMap.getOutputSizes(fmt)?.maxByOrNull { it.width * it.height }
                    val hiRes = stdMap.getHighResolutionOutputSizes(fmt)?.maxByOrNull { it.width * it.height }
                    appendLine("  std[$label] max=$maxStd | hiRes=$hiRes")
                }
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                val maxMap = ch.get(android.hardware.camera2.CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION)
                if (maxMap != null) {
                    listOf(
                        "JPEG" to android.graphics.ImageFormat.JPEG,
                        "RAW_SENSOR" to android.graphics.ImageFormat.RAW_SENSOR,
                        "YUV_420_888" to android.graphics.ImageFormat.YUV_420_888,
                    ).forEach { (label, fmt) ->
                        val maxSz = maxMap.getOutputSizes(fmt)?.maxByOrNull { it.width * it.height }
                        if (maxSz != null) appendLine("  MAX_RES[$label] max=$maxSz")
                    }
                } else {
                    appendLine("  MAX_RES map: null (not exposed)")
                }
            }
            val matchedKeys = (ch.keys.map { it.name } + (ch.availableSessionKeys?.map { it.name } ?: emptyList()))
                .distinct()
                .filter { name -> val l = name.lowercase(); keywords.any { it in l } }
                .take(20)
            if (matchedKeys.isNotEmpty()) {
                appendLine("  Matching vendor keys:")
                matchedKeys.forEach { appendLine("    - $it") }
            }
            appendLine()
        }
    }.onFailure { err ->
        appendLine("Probe error: ${err.message}")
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
                        val exportedPath = com.hinnka.mycamera.utils.PLog.exportDiagnosticsToDownloads(context)
                        exportMessage = exportedPath?.let { "Saved: $it" } ?: "Export failed"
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
