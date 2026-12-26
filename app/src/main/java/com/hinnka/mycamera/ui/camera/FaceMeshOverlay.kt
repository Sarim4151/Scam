package com.hinnka.mycamera.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.hinnka.mycamera.ml.MediaPipeFaceMeshEngine
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Strictly non-blocking (zero pointerInput) crisp white 3D face mesh overlay.
 *
 * 1) When MediaPipe Face Landmarker (`face_landmarker.task`) detects real 468/478 3D landmarks,
 *    renders razor-sharp pure white triangulated tessellation + eye/brow/lip/oval contours —
 *    even simultaneously alongside the shader's `fwidth()` object/person wireframe!
 * 2) When MediaPipe isn't downloaded yet and face-only tracking is active (no pixel mask),
 *    falls back cleanly to a sleek vector geodesic oval locked onto the detected face centroid.
 */
@Composable
fun FaceMeshOverlay(
    visible: Boolean,
    centroidX: Float,
    centroidY: Float,
    hasSubject: Boolean,
    usingMask: Boolean,
    mediaPipeFaces: List<FloatArray> = emptyList(),
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    val hasMediaPipe = mediaPipeFaces.isNotEmpty()
    if (!hasMediaPipe && (!hasSubject || usingMask)) return

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        if (hasMediaPipe) {
            val tessEdges = MediaPipeFaceMeshEngine.tesselationEdges
            val contourEdges = MediaPipeFaceMeshEngine.contourEdges
            val tessColor = Color.White.copy(alpha = 0.42f)
            val contourColor = Color.White.copy(alpha = 0.88f)
            for (face in mediaPipeFaces) {
                val count = face.size / 2
                if (count < 10) continue
                var i = 0
                while (i + 1 < tessEdges.size) {
                    val a = tessEdges[i]
                    val b = tessEdges[i + 1]
                    if (a < count && b < count) {
                        drawLine(
                            color = tessColor,
                            start = Offset(face[a * 2] * w, face[a * 2 + 1] * h),
                            end = Offset(face[b * 2] * w, face[b * 2 + 1] * h),
                            strokeWidth = 1.0f,
                            cap = StrokeCap.Round,
                        )
                    }
                    i += 2
                }
                i = 0
                while (i + 1 < contourEdges.size) {
                    val a = contourEdges[i]
                    val b = contourEdges[i + 1]
                    if (a < count && b < count) {
                        drawLine(
                            color = contourColor,
                            start = Offset(face[a * 2] * w, face[a * 2 + 1] * h),
                            end = Offset(face[b * 2] * w, face[b * 2 + 1] * h),
                            strokeWidth = 1.8f,
                            cap = StrokeCap.Round,
                        )
                    }
                    i += 2
                }
            }
            return@Canvas
        }

        // Clean vector portrait oval fallback when MediaPipe model isn't downloaded yet
        val cx = (centroidX.coerceIn(0.15f, 0.85f)) * w
        val cy = (centroidY.coerceIn(0.15f, 0.85f)) * h
        val rx = minOf(w, h) * 0.17f
        val ry = rx * 1.28f

        val contourColor = Color.White.copy(alpha = 0.82f)
        val meshColor = Color.White.copy(alpha = 0.48f)
        val contourStroke = Stroke(width = 2.0f, cap = StrokeCap.Round)
        val strutStroke = Stroke(width = 1.1f, cap = StrokeCap.Round)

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

        val center = Offset(cx, cy)
        for (i in 0 until segs step 2) {
            drawLine(meshColor, outerPts[i], innerPts[i], strokeWidth = 1.1f, cap = StrokeCap.Round)
            drawLine(meshColor, outerPts[i], innerPts[(i + 2) % segs], strokeWidth = 0.9f, cap = StrokeCap.Round)
            if (i % 4 == 0) {
                drawLine(meshColor, innerPts[i], center, strokeWidth = 0.9f, cap = StrokeCap.Round)
            }
        }
        for (band in listOf(-0.48f, -0.14f, 0.20f, 0.52f)) {
            val y = cy + ry * band
            val halfSpan = rx * kotlin.math.sqrt((1f - band * band).coerceAtLeast(0f))
            drawLine(meshColor, Offset(cx - halfSpan, y), Offset(cx + halfSpan, y), strokeWidth = 1.0f, cap = StrokeCap.Round)
        }
    }
}
