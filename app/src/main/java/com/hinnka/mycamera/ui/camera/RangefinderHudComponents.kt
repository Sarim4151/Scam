package com.hinnka.mycamera.ui.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.raw.RawRenderingEngine
import com.hinnka.mycamera.ui.theme.RangefinderColors
import com.hinnka.mycamera.ui.theme.RangefinderTypography
import com.hinnka.mycamera.ui.theme.rangefinderPillSurface
import kotlin.math.abs
import kotlin.math.roundToInt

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
    filmStripOpen: Boolean,
    histogramActive: Boolean,
    flashMode: Int,
    onPipelineClick: () -> Unit,
    onEnginePillClick: () -> Unit,
    onHistogramClick: () -> Unit,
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
                .rangefinderPillSurface()
                .clickable(onClick = onPipelineClick)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )

        Row(
            modifier = Modifier
                .rangefinderPillSurface(accentActive = filmStripOpen)
                .clickable(onClick = onEnginePillClick)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(RangefinderColors.AnodizedVermilion),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = engineShortLabel(activeEngine),
                style = RangefinderTypography.TabularTelemetry,
            )
        }

        Row(
            modifier = Modifier
                .rangefinderPillSurface()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.BarChart,
                contentDescription = "Histogram",
                tint = if (histogramActive) RangefinderColors.AnodizedVermilion else RangefinderColors.PrimaryText,
                modifier = Modifier
                    .size(18.dp)
                    .clickable(onClick = onHistogramClick),
            )
            Icon(
                imageVector = when (flashMode) {
                    1 -> Icons.Default.FlashOn
                    2 -> Icons.Default.FlashAuto
                    else -> Icons.Default.FlashOff
                },
                contentDescription = "Flash",
                tint = if (flashMode != 0) RangefinderColors.AnodizedVermilion else RangefinderColors.PrimaryText,
                modifier = Modifier
                    .size(18.dp)
                    .clickable(onClick = onFlashClick),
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
fun RangefinderEngineFilmStrip(
    visible: Boolean,
    activeEngine: RawRenderingEngine,
    onSelectEngine: (RawRenderingEngine) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(RangefinderColors.ObsidianBlack.copy(alpha = 0.85f)),
        ) {
            items(RawRenderingEngine.entries) { engine ->
                val selected = engine == activeEngine
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) RangefinderColors.AnodizedVermilion.copy(alpha = 0.16f)
                            else RangefinderColors.SmokedGlassSurface,
                        )
                        .border(
                            width = 1.dp,
                            color = if (selected) RangefinderColors.AnodizedVermilion else RangefinderColors.HairlineBorder,
                            shape = RoundedCornerShape(10.dp),
                        )
                        .clickable { onSelectEngine(engine) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = engineShortLabel(engine),
                        style = RangefinderTypography.TabularTelemetry,
                        color = if (selected) RangefinderColors.AnodizedVermilion else RangefinderColors.PrimaryText,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    )
                    Text(
                        text = engine.workingColorSpace.name,
                        fontSize = 9.sp,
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

            // Top-left
            drawLine(bracketColor, Offset(left, top), Offset(left + arm, top), 1.5f)
            drawLine(bracketColor, Offset(left, top), Offset(left, top + arm), 1.5f)
            // Top-right
            drawLine(bracketColor, Offset(right - arm, top), Offset(right, top), 1.5f)
            drawLine(bracketColor, Offset(right, top), Offset(right, top + arm), 1.5f)
            // Bottom-left
            drawLine(bracketColor, Offset(left, bottom - arm), Offset(left, bottom), 1.5f)
            drawLine(bracketColor, Offset(left, bottom), Offset(left + arm, bottom), 1.5f)
            // Bottom-right
            drawLine(bracketColor, Offset(right - arm, bottom), Offset(right, bottom), 1.5f)
            drawLine(bracketColor, Offset(right, bottom - arm), Offset(right, bottom), 1.5f)

            if (showHorizonLevel) {
                val cx = w / 2f
                val cy = h / 2f
                val halfBar = 44.dp.toPx()
                val levelColor = if (isLevel) RangefinderColors.LevelSnapGreen else RangefinderColors.PrimaryText.copy(alpha = 0.72f)
                val rad = Math.toRadians(horizonRollDegrees.toDouble())
                val dx = (kotlin.math.cos(rad) * halfBar).toFloat()
                val dy = (kotlin.math.sin(rad) * halfBar).toFloat()
                drawLine(levelColor, Offset(cx - dx, cy - dy), Offset(cx + dx, cy + dy), if (isLevel) 2.5f else 1.5f)
                drawCircle(levelColor, radius = 3.dp.toPx(), center = Offset(cx, cy))
            }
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
                            .border(1.5.dp, RangefinderColors.AnodizedVermilion, RoundedCornerShape(4.dp)),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = String.format("%+.1f EV", evOffset),
                        style = RangefinderTypography.TabularTelemetry,
                        color = RangefinderColors.AnodizedVermilion,
                        modifier = Modifier
                            .rangefinderPillSurface()
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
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
}
