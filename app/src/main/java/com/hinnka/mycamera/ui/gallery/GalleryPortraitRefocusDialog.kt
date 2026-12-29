package com.hinnka.mycamera.ui.gallery

import android.graphics.Bitmap
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.camera.PortraitBackgroundStyle
import com.hinnka.mycamera.camera.PortraitOpticsStore
import com.hinnka.mycamera.processor.PortraitDepthSidecarStore
import com.hinnka.mycamera.processor.PortraitOpticsPostProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Post-capture Portrait Refocus & Background Style re-edit dialog backed by the
 * persisted `.depth` sidecar stored in [PortraitDepthSidecarStore].
 */
@Composable
fun GalleryPortraitRefocusDialog(
    sourceBitmap: Bitmap,
    depthKey: String = "latest",
    onApply: (Bitmap) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var aperture by remember { mutableFloatStateOf(PortraitOpticsStore.state.value.apertureFStop) }
    var bgStyle by remember { mutableStateOf(PortraitOpticsStore.state.value.backgroundStyle) }
    var isApplying by remember { mutableStateOf(false) }
    var hasDepth by remember(depthKey) { mutableStateOf(false) }
    LaunchedEffect(depthKey) {
        hasDepth = withContext(kotlinx.coroutines.Dispatchers.IO) {
            PortraitDepthSidecarStore.loadFromDisk(context, depthKey) != null ||
                (depthKey == "latest" && PortraitDepthSidecarStore.lastDepthMap != null)
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isApplying) onDismiss() },
        title = { Text("Portrait Refocus") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (hasDepth) "Re-render background style & aperture using saved .depth map."
                    else "No saved .depth sidecar found for this photo — shoot in Portrait with Depth ON first.",
                    fontSize = 12.sp,
                    color = Color(0xFFD4D4D8),
                )
                if (hasDepth) {
                    Text(String.format(Locale.US, "Virtual Aperture: f/%.1f", aperture), fontSize = 12.sp)
                    Slider(
                        value = aperture,
                        onValueChange = { aperture = it },
                        valueRange = 1.2f..8.0f,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PortraitBackgroundStyle.entries.forEach { st ->
                            FilterChip(
                                selected = bgStyle == st,
                                onClick = { bgStyle = st },
                                label = { Text(st.label, fontSize = 11.sp) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = hasDepth && !isApplying,
                onClick = {
                    isApplying = true
                    scope.launch {
                        val prev = PortraitOpticsStore.state.value
                        try {
                            val depth = withContext(kotlinx.coroutines.Dispatchers.IO) {
                                PortraitDepthSidecarStore.loadFromDisk(context, depthKey)
                                    ?: if (depthKey == "latest") PortraitDepthSidecarStore.lastDepthMap else null
                            }
                            PortraitOpticsStore.update { it.copy(apertureFStop = aperture, backgroundStyle = bgStyle) }
                            val updated = withContext(Dispatchers.Default) {
                                PortraitOpticsPostProcessor.applyIfNeeded(sourceBitmap, depth, context)
                            }
                            onApply(updated)
                            onDismiss()
                        } finally {
                            PortraitOpticsStore.update { prev }
                            isApplying = false
                        }
                    }
                },
            ) {
                Text(if (isApplying) "Applying…" else "Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
