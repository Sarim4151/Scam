package com.hinnka.mycamera.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.video.CinemaFrameGuide
import com.hinnka.mycamera.video.CinemaProKit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Strictly non-blocking cinema monitoring overlay (no pointerInput) so tap-to-focus,
 * AF/AE lock, and pinch-to-zoom remain 100% responsive across the entire viewfinder.
 */
@Composable
fun CinemaProOverlay(
    modifier: Modifier = Modifier,
) {
    val state by CinemaProKit.state.collectAsState()
    if (!state.hasOverlay()) return

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Cinema Frame Guides & Social Safe-Zones
        if (state.frameGuide != CinemaFrameGuide.OFF) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val guide = state.frameGuide
                if (guide == CinemaFrameGuide.ACTION_SAFE) {
                    val ax = w * 0.05f; val ay = h * 0.05f
                    val tx = w * 0.10f; val ty = h * 0.10f
                    drawRect(
                        color = Color.White.copy(alpha = 0.45f),
                        topLeft = Offset(ax, ay),
                        size = Size(w - ax * 2, h - ay * 2),
                        style = Stroke(width = 1.5f),
                    )
                    drawRect(
                        color = Color(0xFFFFC107).copy(alpha = 0.55f),
                        topLeft = Offset(tx, ty),
                        size = Size(w - tx * 2, h - ty * 2),
                        style = Stroke(width = 1.5f),
                    )
                } else {
                    val targetAspect = guide.aspect
                    val boxW: Float
                    val boxH: Float
                    if (w / h > targetAspect) {
                        boxH = h
                        boxW = h * targetAspect
                    } else {
                        boxW = w
                        boxH = w / targetAspect
                    }
                    val left = (w - boxW) / 2f
                    val top = (h - boxH) / 2f
                    val dim = Color.Black.copy(alpha = 0.48f)
                    if (top > 1f) {
                        drawRect(dim, Offset.Zero, Size(w, top))
                        drawRect(dim, Offset(0f, top + boxH), Size(w, h - (top + boxH)))
                    }
                    if (left > 1f) {
                        drawRect(dim, Offset(0f, top), Size(left, boxH))
                        drawRect(dim, Offset(left + boxW, top), Size(w - (left + boxW), boxH))
                    }
                    drawRect(
                        color = Color.White.copy(alpha = 0.72f),
                        topLeft = Offset(left, top),
                        size = Size(boxW, boxH),
                        style = Stroke(width = 1.8f),
                    )
                }
            }
        }

        // 2. Live Horizon-Lock Level Guide (360° roll indicator)
        if (state.horizonGuideEnabled) {
            val roll = state.rollDegrees
            val absRoll = abs(roll)
            val levelColor = when {
                absRoll <= 1.5f -> Color(0xFF4ADE80)
                absRoll <= 6f -> Color(0xFFFBBF24)
                else -> Color(0xFFF87171)
            }
            Box(
                modifier = Modifier.align(Alignment.Center),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.width(140.dp).height(36.dp)) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val rad = Math.toRadians(roll.toDouble())
                    val dx = (cos(rad) * 52f).toFloat()
                    val dy = (sin(rad) * 52f).toFloat()
                    drawLine(
                        color = Color.White.copy(alpha = 0.25f),
                        start = Offset(cx - 58f, cy),
                        end = Offset(cx + 58f, cy),
                        strokeWidth = 2f,
                    )
                    drawLine(
                        color = levelColor,
                        start = Offset(cx - dx, cy - dy),
                        end = Offset(cx + dx, cy + dy),
                        strokeWidth = 4f,
                    )
                }
                Text(
                    text = String.format(Locale.US, "%+.1f°", roll),
                    color = levelColor,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 34.dp),
                )
            }
        }

        // 3. Top Compact Telemetry / Timecode / Thermal Strip
        if (state.timecodeEnabled || state.telemetryBarEnabled || state.actionModeEnabled || state.vertigoActive || state.desqueeze != com.hinnka.mycamera.video.AnamorphicDesqueeze.OFF) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 82.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (state.timecodeEnabled || state.telemetryBarEnabled) {
                    val thermalColor = when (state.thermalLabel) {
                        "HOT" -> Color(0xFFF87171)
                        "WARM" -> Color(0xFFFBBF24)
                        else -> Color(0xFF4ADE80)
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.58f))
                            .border(0.8.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (state.timecodeEnabled) {
                            Text(
                                text = CinemaProKit.formatTimecode(state.elapsedMs),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        if (state.telemetryBarEnabled) {
                            Text(
                                text = String.format(Locale.US, "%.1fGB • ~%dm", state.freeStorageGb, state.remainingMinutes),
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                            Text(
                                text = "${state.thermalLabel} ${state.thermalCelsius.toInt()}°C",
                                color = thermalColor,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                if (state.actionModeEnabled || state.vertigoActive || state.desqueeze != com.hinnka.mycamera.video.AnamorphicDesqueeze.OFF) {
                    val badgeText = when {
                        state.vertigoActive -> "DOLLY-ZOOM ACTIVE • Step backward smoothly"
                        state.actionModeEnabled -> "ACTION STEADY (EIS+) • Stability ${state.stabilityScore}%"
                        else -> "DESQUEEZE ${state.desqueeze.label}"
                    }
                    Text(
                        text = badgeText,
                        color = Color(0xFFFFD54F),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.62f))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
            }
        }

        // 4. Digital Film Slate Sync Flash
        if (state.slateFlashActive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.88f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = String.format(Locale.US, "SCENE %02d  •  TAKE %02d", state.slateScene, state.slateTake),
                    color = Color.Black,
                    fontSize = 26.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
    }
}
