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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.utils.CompositionGuideStyle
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
                    CompositionGuideStyle.OFF -> Unit
                }
            }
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
