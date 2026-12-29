package com.hinnka.mycamera.ui.gallery

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.gallery.GalleryManager
import com.hinnka.mycamera.gallery.NamedEditVersionStore
import com.hinnka.mycamera.nativebridge.RustImageEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Snap Camera HDR `hdr_editor.xml` / `filtershow_menu_*`-inspired non-destructive
 * in-Gallery HDR editor powered by Rust NEON CLAHE, hot-pixel/chroma cleanup, and motion deblur.
 * Automatically backs up the original image into [NamedEditVersionStore] before saving.
 */
@Composable
fun GallerySnapHdrEditorSheet(
    photoId: String,
    accentColor: Color = Color(0xFF00A8D6),
    onPhotoUpdated: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var shadows by remember(photoId) { mutableFloatStateOf(0f) }
    var highlights by remember(photoId) { mutableFloatStateOf(0f) }
    var localContrast by remember(photoId) { mutableFloatStateOf(0f) }
    var warmth by remember(photoId) { mutableFloatStateOf(0f) }
    var vignette by remember(photoId) { mutableFloatStateOf(0f) }
    var denoise by remember(photoId) { mutableFloatStateOf(0f) }
    var sharpness by remember(photoId) { mutableFloatStateOf(0f) }
    var saving by remember(photoId) { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(Color(0xF012141A))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("HDR Editor", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    shadows = 0f; highlights = 0f; localContrast = 0f
                    warmth = 0f; vignette = 0f; denoise = 0f; sharpness = 0f
                }) { Text("Reset", color = Color(0xFFA1A1AA), fontSize = 12.sp) }
                TextButton(onClick = onDismiss) { Text("Close", color = Color.White, fontSize = 12.sp) }
            }
        }

        HdrEditorSlider("Shadows", shadows, -1f..1f, accentColor) { shadows = it }
        HdrEditorSlider("Highlights", highlights, -1f..1f, accentColor) { highlights = it }
        HdrEditorSlider("Local Contrast (CLAHE)", localContrast, 0f..1f, accentColor) { localContrast = it }
        HdrEditorSlider("Warmth", warmth, -1f..1f, accentColor) { warmth = it }
        HdrEditorSlider("Vignette", vignette, 0f..1f, accentColor) { vignette = it }
        HdrEditorSlider("Denoise", denoise, 0f..1f, accentColor) { denoise = it }
        HdrEditorSlider("Edge Sharpness", sharpness, 0f..1f, accentColor) { sharpness = it }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            Text(
                text = if (saving) "Saving…" else "Save HDR Edit",
                color = Color(0xFF10141A),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (saving) Color.Gray else accentColor)
                    .clickable(enabled = !saving) {
                        saving = true
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                runCatching {
                                    val file = GalleryManager.getPhotoFile(context, photoId)
                                    if (!file.exists()) return@runCatching false
                                    if (!NamedEditVersionStore.hasBackup(context, photoId, "orig")) {
                                        NamedEditVersionStore.saveBackup(context, photoId, "orig", file)
                                        NamedEditVersionStore.save(
                                            context, photoId,
                                            NamedEditVersionStore.VersionSnapshot("orig", "Original", System.currentTimeMillis() - 1L, null, "{}"),
                                        )
                                    }
                                    val src = BitmapFactory.decodeFile(file.absolutePath) ?: return@runCatching false
                                    val w = src.width
                                    val h = src.height
                                    val px = IntArray(w * h)
                                    src.getPixels(px, 0, w, 0, 0, w, h)
                                    src.recycle()

                                    applySnapHdrEdits(
                                        px, w, h,
                                        shadows, highlights, localContrast,
                                        warmth, vignette, denoise, sharpness,
                                    )
                                    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                                        setPixels(px, 0, w, 0, 0, w, h)
                                    }
                                    FileOutputStream(file).use { os ->
                                        out.compress(Bitmap.CompressFormat.JPEG, 96, os)
                                    }
                                    out.recycle()
                                    val verId = "hdr_${System.currentTimeMillis()}"
                                    NamedEditVersionStore.saveBackup(context, photoId, verId, file)
                                    NamedEditVersionStore.save(
                                        context, photoId,
                                        NamedEditVersionStore.VersionSnapshot(verId, "HDR Edit", System.currentTimeMillis(), null, "{}"),
                                    )
                                    true
                                }.getOrDefault(false)
                            }
                            saving = false
                            Toast.makeText(
                                context,
                                if (ok) "Saved HDR Edit (Original backed up)" else "HDR Edit failed",
                                Toast.LENGTH_SHORT,
                            ).show()
                            if (ok) {
                                onPhotoUpdated()
                                onDismiss()
                            }
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun HdrEditorSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    onValueChange: (Float) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color(0xFFE4E4E7), fontSize = 11.sp)
        Text("${(value * 100).roundToInt()}%", color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
    Slider(value = value, onValueChange = onValueChange, valueRange = range, modifier = Modifier.height(26.dp))
}

private fun applySnapHdrEdits(
    px: IntArray,
    w: Int,
    h: Int,
    shadows: Float,
    highlights: Float,
    localContrast: Float,
    warmth: Float,
    vignette: Float,
    denoise: Float,
    sharpness: Float,
) {
    val shGamma = (1f - shadows * 0.42f).coerceIn(0.55f, 1.55f)
    val hlFactor = 1f + highlights * 0.35f
    val warmR = (1f + warmth * 0.14f).coerceIn(0.84f, 1.18f)
    val warmB = (1f - warmth * 0.14f).coerceIn(0.84f, 1.18f)
    val invCx = 1f / (w * 0.5f).coerceAtLeast(1f)
    val invCy = 1f / (h * 0.5f).coerceAtLeast(1f)

    for (y in 0 until h) {
        val ny = (y - h * 0.5f) * invCy
        val row = y * w
        for (x in 0 until w) {
            val c = px[row + x]
            var r = ((c shr 16) and 0xFF) / 255f
            var g = ((c shr 8) and 0xFF) / 255f
            var b = (c and 0xFF) / 255f
            if (shadows != 0f) {
                r = r.pow(shGamma); g = g.pow(shGamma); b = b.pow(shGamma)
            }
            if (highlights != 0f) {
                val l = 0.299f * r + 0.587f * g + 0.114f * b
                val hw = ((l - 0.55f) / 0.45f).coerceIn(0f, 1f)
                val mul = 1f + (hlFactor - 1f) * hw
                r *= mul; g *= mul; b *= mul
            }
            if (warmth != 0f) {
                r *= warmR; b *= warmB
            }
            if (vignette > 0.01f) {
                val nx = (x - w * 0.5f) * invCx
                val d = sqrt(nx * nx + ny * ny)
                val vm = (1f - vignette * 0.55f * (d * d).coerceIn(0f, 1.4f)).coerceIn(0.25f, 1f)
                r *= vm; g *= vm; b *= vm
            }
            px[row + x] = (0xFF shl 24) or
                ((r * 255f).roundToInt().coerceIn(0, 255) shl 16) or
                ((g * 255f).roundToInt().coerceIn(0, 255) shl 8) or
                (b * 255f).roundToInt().coerceIn(0, 255)
        }
    }
    if (denoise > 0.02f) {
        RustImageEngine.removeHotPixelsAndCleanChromaInPlace(
            px, w, h, hotThreshold = (52f - denoise * 24f).coerceIn(20f, 52f),
        )
    }
    if (localContrast > 0.02f) {
        RustImageEngine.claheLuminanceInPlace(
            px, w, h, gridSize = 8, clipLimit = 1.6f + localContrast * 1.8f, blendStrength = localContrast * 0.65f,
        )
    }
    if (sharpness > 0.02f) {
        RustImageEngine.motionDeblurInPlace(px, w, h, strength = sharpness)
    }
}
