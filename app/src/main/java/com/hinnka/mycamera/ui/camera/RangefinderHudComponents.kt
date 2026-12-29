package com.hinnka.mycamera.ui.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.raw.RawRenderingEngine
import com.hinnka.mycamera.ui.theme.RangefinderColors
import com.hinnka.mycamera.ui.theme.RangefinderTypography
import com.hinnka.mycamera.ui.theme.rangefinderPillSurface
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class RangefinderAspectBracket(val label: String, val ratio: Float) {
    RATIO_4_3("4:3", 4f / 3f),
    RATIO_3_2("3:2", 3f / 2f),
    RATIO_16_9("16:9", 16f / 9f),
    XPAN("XPAN 65:24", 65f / 24f),
}

@Composable
fun RangefinderTopTelemetryRibbon(
    isRaw: Boolean,
    isP3: Boolean,
    isHdr: Boolean,
    activeEngine: RawRenderingEngine,
    accentColor: Color,
    filmStripOpen: Boolean,
    histogramActive: Boolean,
    splitCompareActive: Boolean,
    moreOpen: Boolean = false,
    flashMode: Int,
    onPipelineClick: () -> Unit,
    onEnginePillClick: () -> Unit,
    onSplitCompareClick: () -> Unit,
    onHistogramClick: () -> Unit,
    onMoreClick: () -> Unit = {},
    onFlashClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pipelineText = buildString {
        append(if (isRaw) "RAW" else "JPG")
        append(" • ")
        append(if (isP3) "P3" else "sRGB")
        if (isHdr) append(" • HDR")
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = pipelineText,
            style = RangefinderTypography.TabularTelemetry,
            modifier = Modifier
                .rangefinderPillSurface(accentColor = accentColor)
                .clickable(onClick = onPipelineClick)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )

        Row(
            modifier = Modifier
                .rangefinderPillSurface(accentActive = filmStripOpen, accentColor = accentColor)
                .clickable(onClick = onEnginePillClick)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(accentColor),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = engineShortLabel(activeEngine),
                style = RangefinderTypography.TabularTelemetry,
            )
        }

        Row(
            modifier = Modifier
                .rangefinderPillSurface(accentColor = accentColor)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "A/B",
                style = RangefinderTypography.TabularTelemetry,
                fontSize = 10.sp,
                color = if (splitCompareActive) accentColor else RangefinderColors.PrimaryText,
                modifier = Modifier
                    .clickable(onClick = onSplitCompareClick)
                    .padding(horizontal = 2.dp),
            )
            Text(
                text = "HIST",
                style = RangefinderTypography.TabularTelemetry,
                fontSize = 10.sp,
                color = if (histogramActive) accentColor else RangefinderColors.PrimaryText,
                modifier = Modifier
                    .clickable(onClick = onHistogramClick)
                    .padding(horizontal = 2.dp),
            )
            Text(
                text = "•••",
                style = RangefinderTypography.TabularTelemetry,
                fontSize = 11.sp,
                color = if (moreOpen) accentColor else RangefinderColors.PrimaryText,
                modifier = Modifier
                    .clickable(onClick = onMoreClick)
                    .padding(horizontal = 3.dp),
            )
            Text(
                text = when (flashMode) {
                    1 -> "FL"
                    2 -> "AF"
                    else -> "OFF"
                },
                style = RangefinderTypography.TabularTelemetry,
                fontSize = 10.sp,
                color = if (flashMode != 0) accentColor else RangefinderColors.PrimaryText,
                modifier = Modifier
                    .clickable(onClick = onFlashClick)
                    .padding(horizontal = 2.dp),
            )
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = "Settings",
                tint = RangefinderColors.PrimaryText,
                modifier = Modifier
                    .size(18.dp)
                    .clickable(onClick = onSettingsClick),
            )
        }
    }
}

@Composable
fun RangefinderContextualSubPills(
    isPortraitMode: Boolean,
    isNightMode: Boolean,
    isRecordingVideo: Boolean,
    virtualApertureLabel: String,
    lightingLabel: String,
    accentColor: Color,
    onApertureClick: () -> Unit,
    onLightingClick: () -> Unit,
    onNightClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!isPortraitMode && !isNightMode && !isRecordingVideo) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isRecordingVideo) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .rangefinderPillSurface(accentColor = accentColor)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFF3B30)),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("REC", style = RangefinderTypography.TabularTelemetry)
            }
        }
        if (isPortraitMode) {
            Text(
                text = "$virtualApertureLabel ▾",
                style = RangefinderTypography.TabularTelemetry,
                modifier = Modifier
                    .rangefinderPillSurface(accentColor = accentColor)
                    .clickable(onClick = onApertureClick)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            )
            Text(
                text = "☀ $lightingLabel ▾",
                style = RangefinderTypography.TabularTelemetry,
                modifier = Modifier
                    .rangefinderPillSurface(accentColor = accentColor)
                    .clickable(onClick = onLightingClick)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
        if (isNightMode) {
            Text(
                text = "☾ Night Sight ▾",
                style = RangefinderTypography.TabularTelemetry,
                color = accentColor,
                modifier = Modifier
                    .rangefinderPillSurface(accentActive = true, accentColor = accentColor)
                    .clickable(onClick = onNightClick)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
fun RangefinderEngineFilmStrip(
    visible: Boolean,
    activeEngine: RawRenderingEngine,
    accentColor: Color,
    previewThumbnail: android.graphics.Bitmap? = null,
    onSelectEngine: (RawRenderingEngine) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        val thumbImage = androidx.compose.runtime.remember(previewThumbnail) {
            previewThumbnail?.takeIf { !it.isRecycled }?.let {
                android.graphics.Bitmap.createScaledBitmap(it, 96, 64, true).asImageBitmap()
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF101010))
                .border(1.dp, Color(0xFF2A2A2A)),
        ) {
            items(RawRenderingEngine.entries) { engine ->
                val selected = engine == activeEngine
                val dna = engineColorDna(engine)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) accentColor.copy(alpha = 0.16f)
                            else RangefinderColors.SmokedGlassSurface,
                        )
                        .border(
                            width = 1.dp,
                            color = if (selected) accentColor else RangefinderColors.HairlineBorder,
                            shape = RoundedCornerShape(10.dp),
                        )
                        .clickable { onSelectEngine(engine) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    if (thumbImage != null) {
                        Box(
                            modifier = Modifier
                                .width(54.dp)
                                .height(34.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(dna.first()),
                        ) {
                            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                                drawRect(color = dna.getOrElse(1) { Color.Gray }.copy(alpha = 0.28f))
                            }
                            androidx.compose.foundation.Image(
                                bitmap = thumbImage,
                                contentDescription = engineShortLabel(engine),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                alpha = 0.88f,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Text(
                        text = engineShortLabel(engine),
                        style = RangefinderTypography.TabularTelemetry,
                        color = if (selected) accentColor else RangefinderColors.PrimaryText,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    // 4-dot Color DNA swatch bar: shadows, midtones, skin, highlights
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        dna.forEach { swatch ->
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(swatch),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = engine.workingColorSpace.name,
                        fontSize = 8.sp,
                        color = RangefinderColors.MutedSecondary,
                    )
                }
            }
        }
    }
}

@Composable
fun RangefinderViewfinderOverlay(
    aspectBracket: RangefinderAspectBracket,
    horizonRollDegrees: Float,
    showHorizonLevel: Boolean,
    accentColor: Color,
    liveExifText: String?,
    focusNormalized: Offset?,
    evOffset: Float,
    onEvDragDelta: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLevel = abs(horizonRollDegrees) < 0.8f

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val targetH = (w / aspectBracket.ratio).coerceAtMost(h)
            val targetW = (targetH * aspectBracket.ratio).coerceAtMost(w)
            val left = (w - targetW) / 2f
            val top = (h - targetH) / 2f
            val right = left + targetW
            val bottom = top + targetH
            val arm = 18.dp.toPx()
            val bracketColor = RangefinderColors.PrimaryText.copy(alpha = 0.65f)

            drawLine(bracketColor, Offset(left, top), Offset(left + arm, top), 1.5f)
            drawLine(bracketColor, Offset(left, top), Offset(left, top + arm), 1.5f)
            drawLine(bracketColor, Offset(right - arm, top), Offset(right, top), 1.5f)
            drawLine(bracketColor, Offset(right, top), Offset(right, top + arm), 1.5f)
            drawLine(bracketColor, Offset(left, bottom - arm), Offset(left, bottom), 1.5f)
            drawLine(bracketColor, Offset(left, bottom), Offset(left + arm, bottom), 1.5f)
            drawLine(bracketColor, Offset(right - arm, bottom), Offset(right, bottom), 1.5f)
            drawLine(bracketColor, Offset(right, bottom - arm), Offset(right, bottom), 1.5f)

            if (showHorizonLevel) {
                val cx = w / 2f
                val cy = h / 2f
                val halfBar = 44.dp.toPx()
                val levelColor = if (isLevel) RangefinderColors.LevelSnapGreen else RangefinderColors.PrimaryText.copy(alpha = 0.72f)
                val rad = Math.toRadians(horizonRollDegrees.toDouble())
                val dx = (cos(rad) * halfBar).toFloat()
                val dy = (sin(rad) * halfBar).toFloat()
                drawLine(levelColor, Offset(cx - dx, cy - dy), Offset(cx + dx, cy + dy), if (isLevel) 2.5f else 1.5f)
                drawCircle(levelColor, radius = 3.dp.toPx(), center = Offset(cx, cy))
            }
        }

        if (!liveExifText.isNullOrBlank()) {
            Text(
                text = liveExifText,
                style = RangefinderTypography.TabularTelemetry,
                color = RangefinderColors.PrimaryText.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 56.dp)
                    .rangefinderPillSurface(accentColor = accentColor)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }

        if (focusNormalized != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset(
                            (focusNormalized.x * 320).roundToInt(),
                            (focusNormalized.y * 520).roundToInt(),
                        )
                    }
                    .pointerInput(Unit) {
                        detectVerticalDragGestures { change, dragAmount ->
                            change.consume()
                            onEvDragDelta(-dragAmount * 0.01f)
                        }
                    },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .border(1.5.dp, accentColor, RoundedCornerShape(4.dp)),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = String.format("%+.1f EV", evOffset),
                        style = RangefinderTypography.TabularTelemetry,
                        color = accentColor,
                        modifier = Modifier
                            .rangefinderPillSurface(accentColor = accentColor)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun RangefinderSplitCompareCurtain(
    visible: Boolean,
    splitFraction: Float,
    accentColor: Color,
    onSplitChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    var containerWidth by remember { mutableFloatStateOf(1080f) }
    val clamped = splitFraction.coerceIn(0.08f, 0.92f)
    val latestClamped by androidx.compose.runtime.rememberUpdatedState(clamped)
    val latestOnSplitChange by androidx.compose.runtime.rememberUpdatedState(onSplitChange)

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerWidth = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    latestOnSplitChange((latestClamped + dragAmount / containerWidth).coerceIn(0.08f, 0.92f))
                }
            },
    ) {
        // Left label: Neutral RAW
        Text(
            text = "NEUTRAL RAW",
            style = RangefinderTypography.TabularTelemetry,
            fontSize = 9.sp,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 12.dp)
                .rangefinderPillSurface()
                .padding(horizontal = 8.dp, vertical = 3.dp),
        )
        // Right label: Engine + LUT
        Text(
            text = "ENGINE + LUT",
            style = RangefinderTypography.TabularTelemetry,
            fontSize = 9.sp,
            color = accentColor,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp)
                .rangefinderPillSurface(accentActive = true, accentColor = accentColor)
                .padding(horizontal = 8.dp, vertical = 3.dp),
        )
        // Glowing vertical hairline
        Box(
            modifier = Modifier
                .offset { IntOffset((clamped * containerWidth).roundToInt(), 0) }
                .width(2.dp)
                .fillMaxHeight()
                .background(accentColor.copy(alpha = 0.9f)),
        )
    }
}

@Composable
fun RangefinderKnurledThumbWheel(
    label: String,
    valueText: String,
    accentColor: Color,
    onStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    var dragAccum by remember { mutableFloatStateOf(0f) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .width(34.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(RangefinderColors.SmokedGlassSurface)
            .border(1.dp, RangefinderColors.HairlineBorder, RoundedCornerShape(17.dp))
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, dragAmount ->
                    change.consume()
                    dragAccum -= dragAmount
                    val threshold = 18f
                    if (abs(dragAccum) >= threshold) {
                        val steps = (dragAccum / threshold).roundToInt()
                        dragAccum -= steps * threshold
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onStep(steps)
                    }
                }
            }
            .padding(vertical = 8.dp),
    ) {
        Text(label, fontSize = 8.sp, color = RangefinderColors.MutedSecondary)
        Spacer(modifier = Modifier.height(4.dp))
        Canvas(modifier = Modifier.width(18.dp).height(96.dp)) {
            val ticks = 13
            val stepY = size.height / (ticks - 1)
            for (i in 0 until ticks) {
                val y = i * stepY
                val isCenter = i == ticks / 2
                val xStart = if (isCenter) 0f else if (i % 3 == 0) 4f else 8f
                drawLine(
                    color = if (isCenter) accentColor else RangefinderColors.MutedSecondary,
                    start = Offset(xStart, y),
                    end = Offset(size.width, y),
                    strokeWidth = if (isCenter) 2.5f else 1.2f,
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = valueText,
            style = RangefinderTypography.TabularTelemetry,
            fontSize = 9.sp,
            color = accentColor,
        )
    }
}

private fun engineColorDna(engine: RawRenderingEngine): List<Color> = when (engine) {
    RawRenderingEngine.Leica -> listOf(Color(0xFF1A1918), Color(0xFF6B5344), Color(0xFFD69F7E), Color(0xFFF4EDE4))
    RawRenderingEngine.OpenDRT -> listOf(Color(0xFF141619), Color(0xFF566270), Color(0xFFD9A689), Color(0xFFF7F7F5))
    RawRenderingEngine.OppoLumoHasselblad,
    RawRenderingEngine.OppoMaster -> listOf(Color(0xFF161311), Color(0xFF7B5E42), Color(0xFFE0AC82), Color(0xFFFAF3EA))
    RawRenderingEngine.Hncs -> listOf(Color(0xFF14171A), Color(0xFF5C7267), Color(0xFFD7A688), Color(0xFFF6F4EE))
    RawRenderingEngine.Fotufilm,
    RawRenderingEngine.Spektrafilm -> listOf(Color(0xFF11201E), Color(0xFF2E7D73), Color(0xFFD49E7A), Color(0xFFF3EFE2))
    RawRenderingEngine.SilverMonochrome -> listOf(Color(0xFF111111), Color(0xFF555555), Color(0xFFA8A8A8), Color(0xFFF2F2F2))
    RawRenderingEngine.SonyInspiredNatural -> listOf(Color(0xFF15181C), Color(0xFF4F6478), Color(0xFFD4A286), Color(0xFFF4F6F9))
    RawRenderingEngine.GalaxyS26 -> listOf(Color(0xFF121820), Color(0xFF3E6B89), Color(0xFFDBA78C), Color(0xFFF5F8FC))
    RawRenderingEngine.SamsungIvory -> listOf(Color(0xFF16242E), Color(0xFF5D7682), Color(0xFFE7CEB5), Color(0xFFFAF3E6))
    RawRenderingEngine.GooglePixelHdr -> listOf(Color(0xFF181C22), Color(0xFF5C6B7C), Color(0xFFD6A891), Color(0xFFF6F7F9))
    RawRenderingEngine.NikonRichPortrait -> listOf(Color(0xFF1E1B16), Color(0xFF70644F), Color(0xFFE0B18F), Color(0xFFFBF6EE))
    RawRenderingEngine.XiaomiLeicaAuth -> listOf(Color(0xFF111113), Color(0xFF58403A), Color(0xFFC96F5E), Color(0xFFEBE4DC))
    RawRenderingEngine.SonySCinetone -> listOf(Color(0xFF121417), Color(0xFF56606A), Color(0xFFD39F86), Color(0xFFF2F3F5))
    RawRenderingEngine.FujifilmClassicChrome -> listOf(Color(0xFF1A2226), Color(0xFF4F6973), Color(0xFFC5A996), Color(0xFFECEAE4))
    RawRenderingEngine.FujifilmClassicNeg -> listOf(Color(0xFF0E2120), Color(0xFF396963), Color(0xFFD9956D), Color(0xFFF5E6D3))
    RawRenderingEngine.FujifilmEterna -> listOf(Color(0xFF202226), Color(0xFF5E656B), Color(0xFFB5ABA4), Color(0xFFE8E6E3))
    RawRenderingEngine.RicohPositiveFilm -> listOf(Color(0xFF0E1414), Color(0xFF2D5D5C), Color(0xFFD97254), Color(0xFFF4EDE4))
    RawRenderingEngine.ArriReveal -> listOf(Color(0xFF14181E), Color(0xFF4E5C6B), Color(0xFFD6AD94), Color(0xFFF4F1EC))
    RawRenderingEngine.Kodak2383 -> listOf(Color(0xFF0B1C20), Color(0xFF2D5D63), Color(0xFFE0A46B), Color(0xFFFAF0DC))
    RawRenderingEngine.RedIpp2 -> listOf(Color(0xFF121216), Color(0xFF495264), Color(0xFFC95A52), Color(0xFFF3F1EF))
    RawRenderingEngine.VivoX500ProMax -> listOf(Color(0xFF0D2024), Color(0xFF1E6E78), Color(0xFFFF7A18), Color(0xFFF4EFE8))
    RawRenderingEngine.VivoX500Natural -> listOf(Color(0xFF182228), Color(0xFF4F7282), Color(0xFFD8B9A0), Color(0xFFF5F4F0))
    RawRenderingEngine.Aces2 -> listOf(Color(0xFF111318), Color(0xFF47627E), Color(0xFFD9A386), Color(0xFFF8F7F4))
    RawRenderingEngine.Jp2499 -> listOf(Color(0xFF161312), Color(0xFF6B5349), Color(0xFFE0A485), Color(0xFFF7F2EA))
    RawRenderingEngine.ApplePhotonic -> listOf(Color(0xFF181615), Color(0xFF6C635C), Color(0xFFE2AE8F), Color(0xFFFAF6F0))
    RawRenderingEngine.Canon -> listOf(Color(0xFF1D1514), Color(0xFF7D5346), Color(0xFFE5A488), Color(0xFFFAF1EC))
    RawRenderingEngine.Lumix -> listOf(Color(0xFF13181C), Color(0xFF4A6670), Color(0xFFD39F82), Color(0xFFF2F4F6))
    RawRenderingEngine.AgX -> listOf(Color(0xFF161618), Color(0xFF5D6068), Color(0xFFD1A48A), Color(0xFFF3F2EE))
    else -> listOf(Color(0xFF181818), Color(0xFF666666), Color(0xFFD5A58A), Color(0xFFF5F5F5))
}

private fun engineShortLabel(engine: RawRenderingEngine): String = when (engine) {
    RawRenderingEngine.Standard -> "STD"
    RawRenderingEngine.Hncs -> "HNCS"
    RawRenderingEngine.Lumix -> "LUMIX"
    RawRenderingEngine.Canon -> "CANON"
    RawRenderingEngine.Leica -> "LEICA"
    RawRenderingEngine.OppoMaster -> "OPPO"
    RawRenderingEngine.AgX -> "AgX"
    RawRenderingEngine.Fotufilm -> "FOTU"
    RawRenderingEngine.Spektrafilm -> "SPEKTRA"
    RawRenderingEngine.DarktableSigmoid -> "SIGMOID"
    RawRenderingEngine.DarktableFilmic -> "FILMIC"
    RawRenderingEngine.NeutralTone -> "NEUTRAL"
    RawRenderingEngine.SoftPortrait -> "PORTRAIT"
    RawRenderingEngine.SilverMonochrome -> "SILVER"
    RawRenderingEngine.SonyInspiredNatural -> "SONY"
    RawRenderingEngine.OpenDRT -> "OpenDRT"
    RawRenderingEngine.ApplePhotonic -> "APPLE"
    RawRenderingEngine.OppoLumoHasselblad -> "LUMO×H"
    RawRenderingEngine.GalaxyS26 -> "S26"
    RawRenderingEngine.SamsungIvory -> "IVORY"
    RawRenderingEngine.GooglePixelHdr -> "PIXEL"
    RawRenderingEngine.NikonRichPortrait -> "NIKON"
    RawRenderingEngine.XiaomiLeicaAuth -> "XIAOMI"
    RawRenderingEngine.SonySCinetone -> "SCINE"
    RawRenderingEngine.FujifilmClassicChrome -> "FUJI CC"
    RawRenderingEngine.FujifilmClassicNeg -> "FUJI NC"
    RawRenderingEngine.FujifilmEterna -> "ETERNA"
    RawRenderingEngine.RicohPositiveFilm -> "GR POS"
    RawRenderingEngine.ArriReveal -> "ARRI"
    RawRenderingEngine.Kodak2383 -> "2383"
    RawRenderingEngine.RedIpp2 -> "RED"
    RawRenderingEngine.VivoX500ProMax -> "VIVO X500"
    RawRenderingEngine.VivoX500Natural -> "VIVO NAT"
    RawRenderingEngine.Aces2 -> "ACES2"
    RawRenderingEngine.Jp2499 -> "JP2499"
}
