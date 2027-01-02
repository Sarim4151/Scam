package com.hinnka.mycamera.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.utils.CompositionGuideStyle
import com.hinnka.mycamera.utils.PortraitPoseStyle
import com.hinnka.mycamera.utils.SmartLabStore

/**
 * Strictly non-blocking Smart Lab overlay (no pointerInput) rendering Golden-Ratio,
 * Symmetry Axis, Leading Diagonal guides, and Dirty-Lens warning pill.
 */
@Composable
fun SmartLabOverlay(
    modifier: Modifier = Modifier,
) {
    val state by SmartLabStore.state.collectAsState()
    if (!state.hasOverlay()) return

    Box(modifier = modifier.fillMaxSize()) {
        if (state.compositionGuide != CompositionGuideStyle.OFF) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val lineColor = Color.White.copy(alpha = 0.42f)
                val goldColor = Color(0xFFFFD54F).copy(alpha = 0.55f)
                when (state.compositionGuide) {
                    CompositionGuideStyle.GOLDEN_RATIO -> {
                        val phi = 0.618f
                        val x1 = w * (1f - phi); val x2 = w * phi
                        val y1 = h * (1f - phi); val y2 = h * phi
                        drawLine(goldColor, Offset(x1, 0f), Offset(x1, h), 1.6f)
                        drawLine(goldColor, Offset(x2, 0f), Offset(x2, h), 1.6f)
                        drawLine(goldColor, Offset(0f, y1), Offset(w, y1), 1.6f)
                        drawLine(goldColor, Offset(0f, y2), Offset(w, y2), 1.6f)
                        drawCircle(goldColor, 6f, Offset(x1, y1))
                        drawCircle(goldColor, 6f, Offset(x2, y1))
                        drawCircle(goldColor, 6f, Offset(x1, y2))
                        drawCircle(goldColor, 6f, Offset(x2, y2))
                    }
                    CompositionGuideStyle.SYMMETRY -> {
                        drawLine(goldColor, Offset(w / 2f, 0f), Offset(w / 2f, h), 1.8f)
                        drawLine(lineColor, Offset(0f, h / 2f), Offset(w, h / 2f), 1.2f)
                    }
                    CompositionGuideStyle.DIAGONALS -> {
                        drawLine(lineColor, Offset(0f, 0f), Offset(w, h), 1.5f)
                        drawLine(lineColor, Offset(w, 0f), Offset(0f, h), 1.5f)
                    }
                    CompositionGuideStyle.PORTRAIT_HEADSHOT -> {
                        drawCircle(goldColor, minOf(w, h) * 0.22f, Offset(w * 0.5f, h * 0.36f), style = Stroke(2.2f))
                        drawLine(lineColor, Offset(0f, h * 0.33f), Offset(w, h * 0.33f), 1.3f)
                    }
                    CompositionGuideStyle.PORTRAIT_HALF_BODY -> {
                        drawCircle(goldColor, minOf(w, h) * 0.11f, Offset(w * 0.5f, h * 0.28f), style = Stroke(2f))
                        drawOval(lineColor, topLeft = Offset(w * 0.24f, h * 0.39f), size = Size(w * 0.52f, h * 0.50f), style = Stroke(1.6f))
                    }
                    CompositionGuideStyle.PORTRAIT_FULL_BODY, CompositionGuideStyle.PORTRAIT_HERO_LOW -> {
                        drawLine(lineColor, Offset(0f, h * 0.14f), Offset(w, h * 0.14f), 1.2f)
                        drawLine(lineColor, Offset(0f, h * 0.88f), Offset(w, h * 0.88f), 1.2f)
                        drawLine(goldColor, Offset(w * 0.5f, h * 0.14f), Offset(w * 0.5f, h * 0.88f), 1.4f)
                    }
                    CompositionGuideStyle.PORTRAIT_WINDOW -> {
                        drawLine(goldColor, Offset(w * 0.33f, 0f), Offset(w * 0.33f, h), 1.8f)
                        drawLine(lineColor, Offset(w * 0.67f, 0f), Offset(w * 0.67f, h), 1.2f)
                        drawCircle(goldColor, minOf(w, h) * 0.14f, Offset(w * 0.33f, h * 0.36f), style = Stroke(2f))
                    }
                    CompositionGuideStyle.TRAVEL_LANDMARK -> {
                        drawLine(goldColor, Offset(w * 0.33f, 0f), Offset(w * 0.33f, h), 1.6f)
                        drawLine(goldColor, Offset(w * 0.67f, 0f), Offset(w * 0.67f, h), 1.6f)
                        drawLine(lineColor, Offset(0f, h * 0.66f), Offset(w, h * 0.66f), 1.4f)
                    }
                    CompositionGuideStyle.TRAVEL_STREET_LEAD -> {
                        val vp = Offset(w * 0.5f, h * 0.42f)
                        drawLine(goldColor, Offset(0f, h), vp, 1.6f)
                        drawLine(goldColor, Offset(w, h), vp, 1.6f)
                        drawLine(lineColor, Offset(0f, 0f), vp, 1.1f)
                        drawLine(lineColor, Offset(w, 0f), vp, 1.1f)
                        drawCircle(goldColor, 6f, vp)
                    }
                    CompositionGuideStyle.TRAVEL_ARCHITECTURE -> {
                        for (i in 1..3) {
                            val x = w * i / 4f
                            drawLine(lineColor, Offset(x, 0f), Offset(x, h), 1.2f)
                        }
                        drawLine(goldColor, Offset(0f, h * 0.5f), Offset(w, h * 0.5f), 1.6f)
                    }
                    CompositionGuideStyle.TRAVEL_CAFE_POV -> {
                        drawCircle(goldColor, minOf(w, h) * 0.16f, Offset(w * 0.36f, h * 0.66f), style = Stroke(2f))
                        drawLine(lineColor, Offset(0f, h * 0.33f), Offset(w, h * 0.33f), 1.2f)
                    }
                    CompositionGuideStyle.FOOD_OVERHEAD -> {
                        val r = minOf(w, h) * 0.34f
                        drawCircle(goldColor, r, Offset(w * 0.5f, h * 0.5f), style = Stroke(2f))
                        drawCircle(lineColor, r * 0.65f, Offset(w * 0.5f, h * 0.5f), style = Stroke(1.3f))
                    }
                    CompositionGuideStyle.FOOD_HERO_45 -> {
                        drawOval(goldColor, topLeft = Offset(w * 0.18f, h * 0.40f), size = Size(w * 0.64f, h * 0.36f), style = Stroke(2f))
                        drawLine(lineColor, Offset(0f, h * 0.33f), Offset(w, h * 0.33f), 1.2f)
                    }
                    CompositionGuideStyle.FOOD_LOW_STACK -> {
                        drawLine(goldColor, Offset(0f, h * 0.72f), Offset(w, h * 0.72f), 1.8f)
                        drawLine(lineColor, Offset(w * 0.5f, h * 0.25f), Offset(w * 0.5f, h * 0.72f), 1.2f)
                    }
                    CompositionGuideStyle.CINEMA_239 -> {
                        val barH = ((h - (w / 2.39f)) * 0.5f).coerceAtLeast(0f)
                        drawRect(Color.Black.copy(alpha = 0.55f), topLeft = Offset.Zero, size = Size(w, barH))
                        drawRect(Color.Black.copy(alpha = 0.55f), topLeft = Offset(0f, h - barH), size = Size(w, barH))
                        drawLine(goldColor, Offset(0f, h * 0.38f), Offset(w, h * 0.38f), 1.1f)
                    }
                    CompositionGuideStyle.RULE_OF_THIRDS_PRO -> {
                        val x1 = w / 3f; val x2 = w * 2f / 3f
                        val y1 = h / 3f; val y2 = h * 2f / 3f
                        drawLine(lineColor, Offset(x1, 0f), Offset(x1, h), 1.3f)
                        drawLine(lineColor, Offset(x2, 0f), Offset(x2, h), 1.3f)
                        drawLine(lineColor, Offset(0f, y1), Offset(w, y1), 1.3f)
                        drawLine(lineColor, Offset(0f, y2), Offset(w, y2), 1.3f)
                        drawCircle(goldColor, 6f, Offset(x1, y1))
                        drawCircle(goldColor, 6f, Offset(x2, y1))
                        drawCircle(goldColor, 6f, Offset(x1, y2))
                        drawCircle(goldColor, 6f, Offset(x2, y2))
                    }
                    CompositionGuideStyle.OFF -> Unit
                }
            }
            if (state.compositionGuide.tip.isNotBlank()) {
                Text(
                    text = "${state.compositionGuide.label} · ${state.compositionGuide.tip}",
                    color = Color(0xFFFFE082),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 148.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        if (state.portraitPoseGuide != PortraitPoseStyle.OFF) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val pColor = Color(0xFF80DEEA).copy(alpha = 0.68f)
                val sw = 3.2f
                val headR = minOf(w, h) * 0.055f
                val cx = w * 0.5f
                val headCy = h * 0.27f
                val neck = Offset(cx, headCy + headR)
                val shL: Offset; val shR: Offset; val hipC: Offset
                val elL: Offset; val haL: Offset; val elR: Offset; val haR: Offset
                val knL: Offset; val ftL: Offset; val knR: Offset; val ftR: Offset
                when (state.portraitPoseGuide) {
                    PortraitPoseStyle.SHOULDER_TURN -> {
                        shL = Offset(cx - w * 0.08f, h * 0.36f); shR = Offset(cx + w * 0.05f, h * 0.37f)
                        hipC = Offset(cx - w * 0.02f, h * 0.55f)
                        elL = Offset(cx - w * 0.12f, h * 0.46f); haL = Offset(cx - w * 0.08f, h * 0.55f)
                        elR = Offset(cx + w * 0.08f, h * 0.46f); haR = Offset(cx + w * 0.04f, h * 0.54f)
                        knL = Offset(cx - w * 0.07f, h * 0.70f); ftL = Offset(cx - w * 0.09f, h * 0.85f)
                        knR = Offset(cx + w * 0.05f, h * 0.70f); ftR = Offset(cx + w * 0.04f, h * 0.85f)
                    }
                    PortraitPoseStyle.SIDE_PROFILE -> {
                        shL = Offset(cx - w * 0.03f, h * 0.36f); shR = Offset(cx + w * 0.03f, h * 0.36f)
                        hipC = Offset(cx, h * 0.55f)
                        elL = Offset(cx - w * 0.02f, h * 0.46f); haL = Offset(cx + w * 0.03f, h * 0.55f)
                        elR = Offset(cx + w * 0.03f, h * 0.46f); haR = Offset(cx + w * 0.05f, h * 0.55f)
                        knL = Offset(cx - w * 0.02f, h * 0.70f); ftL = Offset(cx - w * 0.04f, h * 0.85f)
                        knR = Offset(cx + w * 0.04f, h * 0.70f); ftR = Offset(cx + w * 0.02f, h * 0.85f)
                    }
                    PortraitPoseStyle.WALKING_CANDID -> {
                        shL = Offset(cx - w * 0.10f, h * 0.36f); shR = Offset(cx + w * 0.10f, h * 0.36f)
                        hipC = Offset(cx, h * 0.55f)
                        elL = Offset(cx - w * 0.14f, h * 0.45f); haL = Offset(cx - w * 0.18f, h * 0.53f)
                        elR = Offset(cx + w * 0.13f, h * 0.46f); haR = Offset(cx + w * 0.08f, h * 0.55f)
                        knL = Offset(cx - w * 0.08f, h * 0.69f); ftL = Offset(cx - w * 0.16f, h * 0.84f)
                        knR = Offset(cx + w * 0.07f, h * 0.71f); ftR = Offset(cx + w * 0.14f, h * 0.85f)
                    }
                    PortraitPoseStyle.SEATED_CLASSIC -> {
                        shL = Offset(cx - w * 0.10f, h * 0.38f); shR = Offset(cx + w * 0.10f, h * 0.38f)
                        hipC = Offset(cx, h * 0.58f)
                        elL = Offset(cx - w * 0.12f, h * 0.50f); haL = Offset(cx - w * 0.03f, h * 0.56f)
                        elR = Offset(cx + w * 0.12f, h * 0.50f); haR = Offset(cx + w * 0.03f, h * 0.56f)
                        knL = Offset(cx - w * 0.10f, h * 0.66f); ftL = Offset(cx - w * 0.09f, h * 0.84f)
                        knR = Offset(cx + w * 0.10f, h * 0.66f); ftR = Offset(cx + w * 0.09f, h * 0.84f)
                    }
                    PortraitPoseStyle.HERO_LOW -> {
                        shL = Offset(cx - w * 0.13f, h * 0.34f); shR = Offset(cx + w * 0.13f, h * 0.34f)
                        hipC = Offset(cx, h * 0.53f)
                        elL = Offset(cx - w * 0.19f, h * 0.45f); haL = Offset(cx - w * 0.12f, h * 0.52f)
                        elR = Offset(cx + w * 0.19f, h * 0.45f); haR = Offset(cx + w * 0.12f, h * 0.52f)
                        knL = Offset(cx - w * 0.10f, h * 0.69f); ftL = Offset(cx - w * 0.13f, h * 0.86f)
                        knR = Offset(cx + w * 0.10f, h * 0.69f); ftR = Offset(cx + w * 0.13f, h * 0.86f)
                    }
                    PortraitPoseStyle.LOOKING_BACK -> {
                        shL = Offset(cx - w * 0.09f, h * 0.36f); shR = Offset(cx + w * 0.13f, h * 0.39f)
                        hipC = Offset(cx + w * 0.02f, h * 0.56f)
                        elL = Offset(cx - w * 0.11f, h * 0.47f); haL = Offset(cx - w * 0.06f, h * 0.54f)
                        elR = Offset(cx + w * 0.16f, h * 0.49f); haR = Offset(cx + w * 0.10f, h * 0.56f)
                        knL = Offset(cx - w * 0.04f, h * 0.71f); ftL = Offset(cx - w * 0.06f, h * 0.85f)
                        knR = Offset(cx + w * 0.08f, h * 0.71f); ftR = Offset(cx + w * 0.10f, h * 0.85f)
                    }
                    PortraitPoseStyle.HANDS_POCKETS -> {
                        shL = Offset(cx - w * 0.11f, h * 0.36f); shR = Offset(cx + w * 0.11f, h * 0.36f)
                        hipC = Offset(cx, h * 0.55f)
                        elL = Offset(cx - w * 0.16f, h * 0.46f); haL = Offset(cx - w * 0.07f, h * 0.56f)
                        elR = Offset(cx + w * 0.16f, h * 0.46f); haR = Offset(cx + w * 0.07f, h * 0.56f)
                        knL = Offset(cx - w * 0.06f, h * 0.70f); ftL = Offset(cx - w * 0.07f, h * 0.85f)
                        knR = Offset(cx + w * 0.08f, h * 0.70f); ftR = Offset(cx + w * 0.11f, h * 0.85f)
                    }
                    PortraitPoseStyle.STANDING_RELAXED, else -> {
                        shL = Offset(cx - w * 0.11f, h * 0.36f); shR = Offset(cx + w * 0.11f, h * 0.36f)
                        hipC = Offset(cx, h * 0.55f)
                        elL = Offset(cx - w * 0.15f, h * 0.46f); haL = Offset(cx - w * 0.08f, h * 0.55f)
                        elR = Offset(cx + w * 0.15f, h * 0.46f); haR = Offset(cx + w * 0.08f, h * 0.55f)
                        knL = Offset(cx - w * 0.07f, h * 0.70f); ftL = Offset(cx - w * 0.08f, h * 0.85f)
                        knR = Offset(cx + w * 0.07f, h * 0.70f); ftR = Offset(cx + w * 0.09f, h * 0.85f)
                    }
                }
                drawCircle(pColor, headR, Offset(cx, headCy), style = Stroke(sw))
                drawLine(pColor, neck, hipC, sw)
                drawLine(pColor, shL, shR, sw)
                drawLine(pColor, shL, elL, sw); drawLine(pColor, elL, haL, sw)
                drawLine(pColor, shR, elR, sw); drawLine(pColor, elR, haR, sw)
                drawLine(pColor, hipC, knL, sw); drawLine(pColor, knL, ftL, sw)
                drawLine(pColor, hipC, knR, sw); drawLine(pColor, knR, ftR, sw)
            }
            Text(
                text = "Pose: ${state.portraitPoseGuide.label} · ${state.portraitPoseGuide.tip}",
                color = Color(0xFF80DEEA),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 176.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }

        if (state.dirtyLensWarning) {
            Text(
                text = "⚠ Wipe lens? Haze/smudge detected",
                color = Color(0xFFFFE082),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 118.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
    }
}
