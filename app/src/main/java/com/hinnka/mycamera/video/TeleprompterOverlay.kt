package com.hinnka.mycamera.video

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.ui.theme.AccentColor
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

data class TeleprompterState(
    val visible: Boolean = false,
    val script: String = "Tap Edit to paste your teleprompter script. Use Play to scroll smoothly while recording.",
    val isPlaying: Boolean = false,
    val scrollSpeed: Int = 3,
    val fontSizeSp: Int = 18,
)

@Composable
fun TeleprompterOverlay(
    state: TeleprompterState,
    onTogglePlay: () -> Unit,
    onSpeedChange: (Int) -> Unit,
    onFontSizeChange: (Int) -> Unit,
    onScriptChange: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!state.visible) return

    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var boxHeightDp by remember { mutableFloatStateOf(160f) }
    var editing by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    LaunchedEffect(state.isPlaying, state.scrollSpeed, editing) {
        while (state.isPlaying && !editing) {
            delay(32L)
            val next = (scrollState.value + state.scrollSpeed).coerceAtMost(scrollState.maxValue)
            scrollState.scrollTo(next)
            if (next >= scrollState.maxValue) break
        }
    }

    Column(
        modifier = modifier
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .width(300.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.78f))
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    offsetX += dragAmount.x
                    offsetY += dragAmount.y
                }
            }
            .padding(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (state.isPlaying) "Pause" else "Play",
                color = AccentColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { onTogglePlay() },
            )
            Text(
                text = "Spd ${state.scrollSpeed}",
                color = Color.White,
                fontSize = 11.sp,
                modifier = Modifier.clickable {
                    onSpeedChange(if (state.scrollSpeed >= 8) 1 else state.scrollSpeed + 1)
                },
            )
            Text(
                text = "${state.fontSizeSp}sp",
                color = Color.White,
                fontSize = 11.sp,
                modifier = Modifier.clickable {
                    onFontSizeChange(if (state.fontSizeSp >= 26) 14 else state.fontSizeSp + 2)
                },
            )
            Text(
                text = if (editing) "Done" else "Edit",
                color = Color.White,
                fontSize = 11.sp,
                modifier = Modifier.clickable { editing = !editing },
            )
            Text(
                text = "×",
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 14.sp,
                modifier = Modifier.clickable { onClose() },
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        if (editing) {
            OutlinedTextField(
                value = state.script,
                onValueChange = onScriptChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(boxHeightDp.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(boxHeightDp.dp)
                    .verticalScroll(scrollState),
            ) {
                Text(
                    text = state.script,
                    color = Color.White,
                    fontSize = state.fontSizeSp.sp,
                    lineHeight = (state.fontSizeSp + 6).sp,
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        boxHeightDp = (boxHeightDp + dragAmount.y / 2f).coerceIn(90f, 320f)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.35f)),
            )
        }
    }
}
