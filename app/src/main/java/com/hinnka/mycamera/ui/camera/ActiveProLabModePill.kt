package com.hinnka.mycamera.ui.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.camera.ActiveProLabModeStore

/**
 * Compact floating pill shown at the top of the viewfinder when a Pro Lab photo-capture mode
 * is armed. Pressing the real shutter button captures using that mode until dismissed with ✕.
 */
@Composable
fun ActiveProLabModePill(
    modifier: Modifier = Modifier,
) {
    val active by ActiveProLabModeStore.active.collectAsState()
    AnimatedVisibility(
        visible = active != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        val mode = active ?: return@AnimatedVisibility
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color(0xD9111317))
                .border(1.dp, Color(0xFFFF4D36).copy(alpha = 0.78f), RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "● ${mode.title.uppercase()}  •  TAP SHUTTER",
                color = Color(0xFFFFD54F),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = "✕",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clickable { ActiveProLabModeStore.clear() }
                    .padding(horizontal = 4.dp),
            )
        }
    }
}
