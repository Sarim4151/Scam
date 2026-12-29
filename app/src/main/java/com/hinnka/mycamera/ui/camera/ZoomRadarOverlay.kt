package com.hinnka.mycamera.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.hinnka.mycamera.camera.ZoomProSuite

/**
 * Compact dark-frosted Mini Zoom Radar PiP shown at `>= 5×` zoom so framing
 * small distant subjects or text is effortless without cluttering the viewfinder.
 */
@Composable
fun ZoomRadarOverlay(
    zoomRatio: Float,
    accentColor: Color = Color(0xFFFFB74D),
    modifier: Modifier = Modifier,
) {
    if (zoomRatio < ZoomProSuite.RADAR_ZOOM_THRESHOLD) return
    val shutterNs = ZoomProSuite.recommendedShutterCapNs(zoomRatio)
    val shutterLabel = shutterNs?.let { ZoomProSuite.formatShutterCapLabel(it) }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xB810141A))
            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(10.dp))
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Canvas(
            modifier = Modifier
                .width(60.dp)
                .height(45.dp),
        ) {
            // Outer 1x reference frame
            drawRect(
                color = Color.White.copy(alpha = 0.40f),
                style = Stroke(width = 1.5f),
            )
            // Subtle crosshair
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            drawLine(Color.White.copy(alpha = 0.18f), Offset(cx - 5f, cy), Offset(cx + 5f, cy), 1f)
            drawLine(Color.White.copy(alpha = 0.18f), Offset(cx, cy - 5f), Offset(cx, cy + 5f), 1f)
            // Live crop box scaled to 1 / zoomRatio
            val frac = (1f / zoomRatio.coerceAtLeast(1f)).coerceIn(0.08f, 1f)
            val bw = size.width * frac
            val bh = size.height * frac
            drawRect(
                color = accentColor.copy(alpha = 0.22f),
                topLeft = Offset((size.width - bw) * 0.5f, (size.height - bh) * 0.5f),
                size = Size(bw, bh),
            )
            drawRect(
                color = accentColor,
                topLeft = Offset((size.width - bw) * 0.5f, (size.height - bh) * 0.5f),
                size = Size(bw, bh),
                style = Stroke(width = 2f),
            )
        }
        Text(
            text = String.format("%.1f×", zoomRatio) + (shutterLabel?.let { " · $it" } ?: ""),
            color = Color.White,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.2.sp,
        )
    }
}
