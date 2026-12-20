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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
