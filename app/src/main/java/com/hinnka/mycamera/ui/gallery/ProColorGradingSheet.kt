package com.hinnka.mycamera.ui.gallery

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.processor.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProColorGradingSheet(
    sourceBitmap: Bitmap,
    onApply: (ProColorGradingParams) -> Unit,
    onDismiss: () -> Unit,
) {
    var params by remember { mutableStateOf(ProColorGradingParams()) }
    var activeTab by remember { mutableStateOf(0) }
    var selectedSlice by remember { mutableStateOf(ColorSliceVector.SKIN) }
    var clipboardAvailable by remember { mutableStateOf(ProColorGradingClipboard.copied != null) }

    val thumbSource = remember(sourceBitmap) {
        val maxEdge = 640
        if (maxOf(sourceBitmap.width, sourceBitmap.height) <= maxEdge) sourceBitmap
        else {
            val scale = maxEdge.toFloat() / maxOf(sourceBitmap.width, sourceBitmap.height)
            Bitmap.createScaledBitmap(
                sourceBitmap,
                (sourceBitmap.width * scale).toInt().coerceAtLeast(1),
                (sourceBitmap.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        }
    }
    var previewBmp by remember(thumbSource) { mutableStateOf(thumbSource) }
    DisposableEffect(thumbSource, sourceBitmap) {
        onDispose {
            if (thumbSource !== sourceBitmap && !thumbSource.isRecycled) thumbSource.recycle()
        }
    }
    LaunchedEffect(params, thumbSource) {
        delay(35)
        val next = withContext(Dispatchers.Default) {
            ProColorGradingProcessor.apply(thumbSource, params)
        }
        val prev = previewBmp
        previewBmp = next
        if (prev !== thumbSource && prev !== next && !prev.isRecycled) prev.recycle()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF121216),
        contentColor = Color.White,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Pro Color Grade", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SmallActionPill("Copy") {
                        ProColorGradingClipboard.copied = params
                        clipboardAvailable = true
                    }
                    SmallActionPill("Paste", enabled = clipboardAvailable) {
                        ProColorGradingClipboard.copied?.let { params = it }
                    }
                    SmallActionPill("Reset") { params = ProColorGradingParams() }
                    Text(
                        text = "Apply",
                        color = Color.Black,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFFFFB020))
                            .clickable { onApply(params) }
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }

            Image(
                bitmap = previewBmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black),
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("WB & Exp", "Wheels & CDL", "Oklab & Slice").forEachIndexed { i, title ->
                    val sel = activeTab == i
                    Text(
                        text = title,
                        color = if (sel) Color.Black else Color.White.copy(alpha = 0.8f),
                        fontSize = 11.sp,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(if (sel) Color(0xFFFFB020) else Color(0xFF1F1F26))
                            .clickable { activeTab = i }
                            .padding(vertical = 7.dp)
                            .wrapContentWidth(Alignment.CenterHorizontally),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                when (activeTab) {
                    0 -> {
                        Text("WB Repair (Shades-of-Gray / Presets)", fontSize = 11.sp, color = Color(0xFFA1A1AA))
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            WbRepairPreset.entries.forEach { preset ->
                                val sel = params.wbPreset == preset
                                Text(
                                    text = preset.label,
                                    color = if (sel) Color.Black else Color.White,
                                    fontSize = 11.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (sel) Color(0xFFFFB020) else Color(0xFF23232B))
                                        .clickable { params = params.copy(wbPreset = preset) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                        if (params.wbPreset != WbRepairPreset.OFF) {
                            GradeSlider("WB Strength", params.wbStrength, 0f..1f) { params = params.copy(wbStrength = it) }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Auto Over/Under Exposure Fix", fontSize = 12.sp)
                            Switch(checked = params.autoExposureFix, onCheckedChange = { params = params.copy(autoExposureFix = it) })
                        }
                        GradeSlider("Exposure Recovery", params.exposureCorrection, -1f..1f) { params = params.copy(exposureCorrection = it) }
                        GradeSlider("Pivot Contrast", params.pivotContrast, 0.5f..1.8f) { params = params.copy(pivotContrast = it) }
                    }
                    1 -> {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            ColorWheelControl("Lift", params.liftX, params.liftY) { x, y -> params = params.copy(liftX = x, liftY = y) }
                            ColorWheelControl("Gamma", params.gammaX, params.gammaY) { x, y -> params = params.copy(gammaX = x, gammaY = y) }
                            ColorWheelControl("Gain", params.gainX, params.gainY) { x, y -> params = params.copy(gainX = x, gainY = y) }
                        }
                        GradeSlider("CDL Slope", params.cdlSlope, 0.5f..1.8f) { params = params.copy(cdlSlope = it) }
                        GradeSlider("CDL Offset", params.cdlOffset, -0.15f..0.15f) { params = params.copy(cdlOffset = it) }
                        GradeSlider("CDL Power", params.cdlPower, 0.5f..1.8f) { params = params.copy(cdlPower = it) }
                    }
                    2 -> {
                        GradeSlider("Saturation", params.saturation, 0f..2f) { params = params.copy(saturation = it) }
                        GradeSlider("Subtractive Density (Film)", params.subtractiveDensity, 0f..1f) { params = params.copy(subtractiveDensity = it) }
                        GradeSlider("Skin Protection", params.skinProtect, 0f..1f) { params = params.copy(skinProtect = it) }
                        Text("ColorSlice 6-Vector", fontSize = 11.sp, color = Color(0xFFA1A1AA))
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ColorSliceVector.entries.forEach { vec ->
                                val sel = selectedSlice == vec
                                Text(
                                    text = vec.label,
                                    color = if (sel) Color.Black else Color.White,
                                    fontSize = 11.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (sel) Color(0xFFFFB020) else Color(0xFF23232B))
                                        .clickable { selectedSlice = vec }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                        val adj = params.slices[selectedSlice] ?: SliceAdjustment()
                        GradeSlider("${selectedSlice.label} Hue", adj.hueShift, -0.35f..0.35f) { v ->
                            params = params.copy(slices = params.slices + (selectedSlice to adj.copy(hueShift = v)))
                        }
                        GradeSlider("${selectedSlice.label} Sat", adj.sat, -0.8f..0.8f) { v ->
                            params = params.copy(slices = params.slices + (selectedSlice to adj.copy(sat = v)))
                        }
                        GradeSlider("${selectedSlice.label} Density", adj.density, -0.5f..0.8f) { v ->
                            params = params.copy(slices = params.slices + (selectedSlice to adj.copy(density = v)))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallActionPill(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (enabled) Color.White else Color.White.copy(alpha = 0.35f),
        fontSize = 11.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xFF23232B))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
    )
}

@Composable
private fun GradeSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 11.sp, color = Color(0xFFD4D4D8))
            Text(String.format(Locale.US, "%.2f", value), fontSize = 11.sp, color = Color(0xFFFFB020))
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = Color(0xFFFFB020), activeTrackColor = Color(0xFFFFB020)),
            modifier = Modifier.height(26.dp),
        )
    }
}

@Composable
private fun ColorWheelControl(label: String, xVal: Float, yVal: Float, onChange: (Float, Float) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val nx = ((change.position.x / size.width.toFloat()) * 2f - 1f).coerceIn(-1f, 1f) * 0.25f
                        val ny = -((change.position.y / size.height.toFloat()) * 2f - 1f).coerceIn(-1f, 1f) * 0.25f
                        onChange(nx, ny)
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(Color(0xFFFF6B6B), Color(0xFFFFD93D), Color(0xFF6BCB77), Color(0xFF4D96FF), Color(0xFFC77DFF), Color(0xFFFF6B6B)),
                    ),
                    alpha = 0.55f,
                )
                drawCircle(brush = Brush.radialGradient(listOf(Color(0xFF202026), Color.Transparent)))
                val px = size.width * (0.5f + (xVal / 0.25f) * 0.42f)
                val py = size.height * (0.5f - (yVal / 0.25f) * 0.42f)
                drawCircle(Color.White, radius = 6.dp.toPx(), center = Offset(px, py))
                drawCircle(Color.Black, radius = 6.dp.toPx(), center = Offset(px, py), style = Stroke(1.5.dp.toPx()))
            }
        }
        Text(label, fontSize = 11.sp, color = Color(0xFFD4D4D8), modifier = Modifier.clickable { onChange(0f, 0f) })
    }
}
