package com.hinnka.mycamera.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Strictly non-blocking (zero pointerInput) vector 3D geodesic face wireframe overlay.
 * Renders crisp antialiased white lines locked onto the detected subject/face centroid
 * when Virtual Lighting Studio is active in Mesh mode (debugOverlayMode == 3).
 */
@Composable
fun FaceMeshOverlay(
    visible: Boolean,
    centroidX: Float,
    centroidY: Float,
    hasSubject: Boolean,
    usingMask: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!visible || !hasSubject) return
    // When a full pixel-level object/person segmentation/depth mask is already active,
    // the GL shader's fwidth()-antialiased 3D wireframe handles the exact silhouette.
    // This vector geodesic mesh draws crisp portrait structure when face-only tracking is active.
    if (usingMask) return

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = (centroidX.coerceIn(0.15f, 0.85f)) * w
        val cy = (centroidY.coerceIn(0.15f, 0.85f)) * h
        val rx = minOf(w, h) * 0.17f
        val ry = rx * 1.28f

        val contourColor = Color.White.copy(alpha = 0.82f)
        val meshColor = Color.White.copy(alpha = 0.48f)
        val contourStroke = Stroke(width = 2.0f, cap = StrokeCap.Round)
        val strutStroke = Stroke(width = 1.1f, cap = StrokeCap.Round)

        // Outer oval contour (smooth 24-segment geodesic ring)
        val segs = 24
        val outerPts = Array(segs) { i ->
            val a = (2.0 * PI * i / segs).toFloat()
            Offset(cx + cos(a) * rx, cy + sin(a) * ry)
        }
        val innerPts = Array(segs) { i ->
            val a = (2.0 * PI * i / segs).toFloat()
            Offset(cx + cos(a) * rx * 0.56f, cy + sin(a) * ry * 0.56f)
        }
        val outerPath = Path().apply {
            moveTo(outerPts[0].x, outerPts[0].y)
            for (i in 1 until segs) lineTo(outerPts[i].x, outerPts[i].y)
            close()
        }
        val innerPath = Path().apply {
            moveTo(innerPts[0].x, innerPts[0].y)
            for (i in 1 until segs) lineTo(innerPts[i].x, innerPts[i].y)
            close()
        }
        drawPath(outerPath, contourColor, style = contourStroke)
        drawPath(innerPath, meshColor, style = strutStroke)

        // Longitudinal & diagonal geodesic wireframe facets connecting outer -> inner -> center
        val center = Offset(cx, cy)
        for (i in 0 until segs step 2) {
            drawLine(meshColor, outerPts[i], innerPts[i], strokeWidth = 1.1f, cap = StrokeCap.Round)
            drawLine(meshColor, outerPts[i], innerPts[(i + 2) % segs], strokeWidth = 0.9f, cap = StrokeCap.Round)
            if (i % 4 == 0) {
                drawLine(meshColor, innerPts[i], center, strokeWidth = 0.9f, cap = StrokeCap.Round)
            }
        }
        // Subtle horizontal latitude bands across forehead / eye-line / cheek / jaw
        for (band in listOf(-0.48f, -0.14f, 0.20f, 0.52f)) {
            val y = cy + ry * band
            val halfSpan = rx * kotlin.math.sqrt((1f - band * band).coerceAtLeast(0f))
            drawLine(meshColor, Offset(cx - halfSpan, y), Offset(cx + halfSpan, y), strokeWidth = 1.0f, cap = StrokeCap.Round)
        }
    }
}
