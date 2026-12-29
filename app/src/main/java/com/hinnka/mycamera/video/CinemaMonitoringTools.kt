package com.hinnka.mycamera.video

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class AnamorphicFactor(
    val label: String,
    val factor: Float,
) {
    OFF("Off", 1.0f),
    X1_33("1.33x", 1.33f),
    X1_55("1.55x", 1.55f),
    X1_60("1.6x", 1.60f),
    X2_00("2.0x", 2.00f),
    ;

    fun next(): AnamorphicFactor {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

enum class SocialSafeGuide(val label: String, val ratio: Float?) {
    OFF("OFF", null),
    REELS_916("9:16", 9f / 16f),
    IG_45("4:5", 4f / 5f),
    WIDE_169("16:9", 16f / 9f),
    SCOPE_239("2.39:1", 2.39f),
    ;

    fun next(): SocialSafeGuide {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

enum class VideoStabPreset(val shortLabel: String, val title: String, val subtitle: String) {
    EIS("EIS", "EIS", "Electronic video stabilization"),
    OIS("OIS", "OIS Only", "Optical lens stabilization"),
    GIMBAL("GIMBAL", "Gimbal Follow", "Smooth pan/tilt damped follow"),
    GYRO("GYRO", "Gyro + Deshake", "Gyro-assisted rolling shutter fix"),
    HORIZON("HORIZ", "Horizon Level", "Locks horizon against phone tilt"),
    LOCK_360("360°", "360° Horizon Lock", "Full-rotation dead-level horizon"),
}

data class CinemaMonitoringState(
    val shutter180Lock: Boolean = false,
    val falseColorEnabled: Boolean = false,
    val zebrasEnabled: Boolean = false,
    val zebraThresholdIre: Float = 95f,
    val vectorscopeEnabled: Boolean = false,
    val waveformEnabled: Boolean = false,
    val rollingShutterDeshake: Boolean = false,
    val safeGuide: SocialSafeGuide = SocialSafeGuide.OFF,
    val anamorphic: AnamorphicFactor = AnamorphicFactor.OFF,
    val stabPreset: VideoStabPreset = VideoStabPreset.EIS,
)

object CinemaMonitoringTools {
    /** Exact 180-degree shutter duration in nanoseconds for [fps]. */
    fun recommended180ShutterNs(fps: Int): Long =
        (1_000_000_000.0 / (2.0 * fps.coerceAtLeast(1))).toLong()

    val GLSL_UNIFORMS = """
        uniform float uCinemaAnamorphicFactor;
        uniform float uCinemaFalseColor;
        uniform float uCinemaZebras;
        uniform float uCinemaZebraIre;
    """.trimIndent()

    /**
     * Preview-only UV anamorphic desqueeze and False Color / IRE Zebra overlays.
     * Never alters final saved/recorded color science.
     */
    val GLSL_FUNCTIONS = """
        vec2 applyAnamorphicDesqueezeUv(vec2 uv) {
            if (uCinemaAnamorphicFactor <= 1.01) return uv;
            // Squeeze vertically so 1.33x-2.0x anamorphic optics display in proper wide aspect
            float invFactor = 1.0 / uCinemaAnamorphicFactor;
            vec2 centered = uv - vec2(0.5);
            centered.y = (centered.y * uCinemaAnamorphicFactor);
            if (abs(centered.y) > 0.5) {
                return clamp(uv, 0.0, 1.0);
            }
            return clamp(centered + vec2(0.5), 0.0, 1.0);
        }

        vec3 applyCinemaMonitoringOverlay(vec3 displayRgb, vec2 fragPx) {
            float ire = dot(displayRgb, vec3(0.2126, 0.7152, 0.0722)) * 100.0;
            vec3 outRgb = displayRgb;
            if (uCinemaFalseColor > 0.5) {
                if (ire < 5.0) outRgb = vec3(0.35, 0.0, 0.65);         // Purple: crushed shadows
                else if (ire < 20.0) outRgb = vec3(0.0, 0.25, 0.90);   // Blue: deep shadows
                else if (ire < 45.0) outRgb = vec3(0.35, 0.35, 0.35);  // Dark grey
                else if (ire < 58.0) outRgb = vec3(0.10, 0.78, 0.25);  // Green: 18% middle grey / skin
                else if (ire < 72.0) outRgb = vec3(0.95, 0.55, 0.70);  // Pink: +1 stop skin key
                else if (ire < 90.0) outRgb = vec3(0.75, 0.75, 0.75);  // Light grey
                else if (ire < 98.0) outRgb = vec3(0.95, 0.85, 0.10);  // Yellow: near clip
                else outRgb = vec3(0.95, 0.08, 0.08);                  // Red: clipping
            }
            if (uCinemaZebras > 0.5 && ire >= uCinemaZebraIre) {
                float stripe = step(0.5, fract((fragPx.x + fragPx.y) * 0.08));
                outRgb = mix(outRgb, vec3(0.98, 0.20, 0.15), stripe * 0.75);
            }
            return outRgb;
        }
    """.trimIndent()
}

@Composable
fun VideoVectorscopeOverlay(
    chromaPoints: List<Pair<Float, Float>> = emptyList(),
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(96.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.65f))
            .then(if (onClose != null) Modifier.clickable(onClick = onClose) else Modifier)
            .padding(6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(84.dp)) {
            val r = size.minDimension / 2f
            val c = Offset(size.width / 2f, size.height / 2f)
            drawCircle(color = Color.White.copy(alpha = 0.28f), radius = r, style = Stroke(width = 1.5f))
            drawCircle(color = Color.White.copy(alpha = 0.16f), radius = r * 0.5f, style = Stroke(width = 1f))
            drawLine(Color.White.copy(alpha = 0.22f), Offset(0f, c.y), Offset(size.width, c.y), 1f)
            drawLine(Color.White.copy(alpha = 0.22f), Offset(c.x, 0f), Offset(c.x, size.height), 1f)
            // Skin-tone I-line (approx 123 deg in Cb/Cr vectorscope)
            drawLine(
                color = Color(0xFFFFB74D).copy(alpha = 0.75f),
                start = c,
                end = Offset(c.x - r * 0.52f, c.y - r * 0.78f),
                strokeWidth = 2f,
            )
            // Rec.709 target boxes (R, Mg, B, Cy, G, Yl)
            val targets = listOf(
                Color.Red to Offset(c.x - r * 0.25f, c.y - r * 0.62f),
                Color.Magenta to Offset(c.x + r * 0.45f, c.y - r * 0.50f),
                Color.Blue to Offset(c.x + r * 0.62f, c.y + r * 0.20f),
                Color.Cyan to Offset(c.x + r * 0.25f, c.y + r * 0.62f),
                Color.Green to Offset(c.x - r * 0.45f, c.y + r * 0.50f),
                Color.Yellow to Offset(c.x - r * 0.62f, c.y - r * 0.20f),
            )
            targets.forEach { (col, pos) ->
                drawCircle(color = col.copy(alpha = 0.8f), radius = 3f, center = pos)
            }
            // Real sampled Cb/Cr chroma scatter points from active frame
            chromaPoints.forEach { (cb, cr) ->
                val px = (c.x + cb * r * 1.8f).coerceIn(c.x - r, c.x + r)
                val py = (c.y - cr * r * 1.8f).coerceIn(c.y - r, c.y + r)
                drawCircle(color = Color(0xFF4ADE80).copy(alpha = 0.55f), radius = 1.6f, center = Offset(px, py))
            }
        }
        Text(
            text = "VEC",
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 8.sp,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/**
 * Compact luminance Waveform (IRE 0/18/50/70/100) graticule overlay for Log/HDR exposure.
 */
@Composable
fun VideoWaveformOverlay(
    columns: List<Float> = emptyList(),
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(width = 112.dp, height = 64.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.65f))
            .then(if (onClose != null) Modifier.clickable(onClick = onClose) else Modifier)
            .padding(horizontal = 6.dp, vertical = 4.dp),
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val ireLevels = listOf(0f, 0.18f, 0.50f, 0.70f, 1.0f)
            ireLevels.forEach { ire ->
                val y = h * (1f - ire)
                val col = when (ire) {
                    1.0f -> Color(0xFFEF4444).copy(alpha = 0.55f)
                    0.50f -> Color(0xFF22C55E).copy(alpha = 0.45f)
                    0.70f -> Color(0xFFF59E0B).copy(alpha = 0.40f)
                    else -> Color.White.copy(alpha = 0.22f)
                }
                drawLine(col, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
            }
            if (columns.isNotEmpty()) {
                val n = columns.size
                val step = w / n.toFloat().coerceAtLeast(1f)
                columns.forEachIndexed { i, v ->
                    val luma = v.coerceIn(0f, 1f)
                    val x = i * step + step * 0.5f
                    val y = h * (1f - luma)
                    val traceColor = when {
                        luma >= 0.95f -> Color(0xFFEF4444)
                        luma >= 0.70f -> Color(0xFFF59E0B)
                        else -> Color(0xFF4ADE80)
                    }
                    drawCircle(traceColor.copy(alpha = 0.85f), radius = 1.8f, center = Offset(x, y))
                    drawLine(traceColor.copy(alpha = 0.28f), Offset(x, h), Offset(x, y), strokeWidth = 1.2f)
                }
            } else {
                // Blank dashed 50% mid-grey reference line until real frame samples arrive (no fake trace)
                val midY = h * 0.5f
                drawLine(Color.White.copy(alpha = 0.25f), Offset(0f, midY), Offset(w, midY), strokeWidth = 1f)
            }
        }
        Text(
            text = if (columns.isEmpty()) "WAIT" else "WFM IRE",
            color = Color.White.copy(alpha = 0.60f),
            fontSize = 8.sp,
            modifier = Modifier.align(Alignment.BottomEnd),
        )
    }
}

/**
 * Action-safe & social framing guide overlay (9:16, 4:5, 16:9, 2.39:1).
 */
@Composable
fun SocialSafeGuideOverlay(
    guide: SocialSafeGuide,
    modifier: Modifier = Modifier,
) {
    val targetRatio = guide.ratio ?: return
    Canvas(modifier = modifier) {
        val viewW = size.width
        val viewH = size.height
        if (viewW <= 0f || viewH <= 0f) return@Canvas
        val viewRatio = viewW / viewH
        val boxW: Float
        val boxH: Float
        if (targetRatio > viewRatio) {
            boxW = viewW
            boxH = viewW / targetRatio
        } else {
            boxH = viewH
            boxW = viewH * targetRatio
        }
        val left = (viewW - boxW) / 2f
        val top = (viewH - boxH) / 2f
        val mask = Color.Black.copy(alpha = 0.38f)
        if (top > 1f) {
            drawRect(mask, Offset(0f, 0f), androidx.compose.ui.geometry.Size(viewW, top))
            drawRect(mask, Offset(0f, top + boxH), androidx.compose.ui.geometry.Size(viewW, top))
        }
        if (left > 1f) {
            drawRect(mask, Offset(0f, top), androidx.compose.ui.geometry.Size(left, boxH))
            drawRect(mask, Offset(left + boxW, top), androidx.compose.ui.geometry.Size(left, boxH))
        }
        drawRect(
            color = Color.White.copy(alpha = 0.72f),
            topLeft = Offset(left, top),
            size = androidx.compose.ui.geometry.Size(boxW, boxH),
            style = Stroke(width = 1.5f),
        )
    }
}
