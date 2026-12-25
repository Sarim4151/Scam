package com.hinnka.mycamera.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.hinnka.mycamera.camera.AddMePhase
import com.hinnka.mycamera.camera.AiDirectorState

/**
 * Purely visual AI Director & Pixel "Add Me" viewfinder overlay.
 * ZERO `pointerInput` so tap-to-focus, AF/AE lock, and pinch-to-zoom remain 100% unobstructed.
 */
@Composable
fun AiDirectorViewfinderOverlay(
    state: AiDirectorState,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize().zIndex(4f)) {
        // 1. Add Me / Reference Ghost Overlay (semi-transparent Shot #1)
        val ghost = state.addMe.ghostBitmap
        if (state.addMe.phase == AddMePhase.ALIGN_SECOND_SHOT && ghost != null && !ghost.isRecycled) {
            Image(
                bitmap = ghost.asImageBitmap(),
                contentDescription = "Add Me ghost alignment guide",
                contentScale = ContentScale.Crop,
                alpha = state.addMe.ghostOpacity.coerceIn(0.15f, 0.7f),
                modifier = Modifier.fillMaxSize(),
            )
        }

        // 2. ByteTrack-lite locked subject corner-bracket reticle
        val tracked = state.tracked
        if (state.trackingEnabled && tracked != null && !tracked.rect.isEmpty) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = tracked.rect
                val x = r.left * size.width
                val y = r.top * size.height
                val w = (r.width() * size.width).coerceAtLeast(24f)
                val h = (r.height() * size.height).coerceAtLeast(24f)
                val strokeColor = if (tracked.missedFrames == 0) accentColor else Color(0xFFFFB74D)
                drawRect(
                    color = strokeColor.copy(alpha = 0.75f),
                    topLeft = Offset(x, y),
                    size = Size(w, h),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }

        // 3. Top-center compact banner (Add Me step or Live Framing Director hint)
        val bannerText: String? = when {
            state.addMe.phase == AddMePhase.ALIGN_SECOND_SHOT ->
                "ADD ME (2/2): Match ghost outline & tap Add Me again"
            state.addMe.phase == AddMePhase.MERGING ->
                "ADD ME: Merging both photos seamlessly…"
            state.directorEnabled && state.advice.hint.isNotBlank() ->
                "${state.advice.hint}  •  ${state.advice.suggestedFocalMm}mm"
            else -> null
        }
        if (bannerText != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 64.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = bannerText,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .background(Color(0xC810141A), RoundedCornerShape(12.dp))
                        .border(1.dp, accentColor.copy(alpha = 0.75f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }
    }
}
