package com.hinnka.mycamera.ui.gallery

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.exifinterface.media.ExifInterface
import com.hinnka.mycamera.camera.ActionPanAndLongExposureEngine
import com.hinnka.mycamera.gallery.GalleryManager
import com.hinnka.mycamera.gallery.NamedEditVersionStore
import com.hinnka.mycamera.nativebridge.RustImageEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Snap Camera HDR `hdr_editor.xml` / `filtershow_menu_*`-inspired non-destructive
 * in-Gallery HDR editor featuring:
 * - Fast 512 px live preview
 * - Press-and-hold Before / After comparison
 * - One-tap Action Pan motion-blur effect
 * - Rust NEON CLAHE, hot-pixel/chroma cleanup, and motion deblur
 * - Full EXIF preservation + automatic `Original` backup in [NamedEditVersionStore].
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
    var actionPan by remember(photoId) { mutableStateOf(false) }
    var saving by remember(photoId) { mutableStateOf(false) }
    var comparingOriginal by remember(photoId) { mutableStateOf(false) }

    // Load a fast 512px thumbnail once for smooth live previews
    var baseThumb by remember(photoId) { mutableStateOf<Bitmap?>(null) }
    var previewThumb by remember(photoId) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(photoId) {
        baseThumb = withContext(Dispatchers.IO) {
            runCatching {
                val file = GalleryManager.getOriginalImageFile(context, photoId) ?: return@runCatching null
                if (!file.exists()) return@runCatching null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                val maxEdge = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                var sample = 1
                while (maxEdge / sample > 512) sample *= 2
                BitmapFactory.decodeFile(
                    file.absolutePath,
                    BitmapFactory.Options().apply { inSampleSize = sample },
                )
            }.getOrNull()
        }
    }

    LaunchedEffect(baseThumb, shadows, highlights, localContrast, warmth, vignette, denoise, sharpness, actionPan) {
        val base = baseThumb ?: return@LaunchedEffect
        val rendered = withContext(Dispatchers.Default) {
            runCatching {
                val w = base.width
                val h = base.height
                val px = IntArray(w * h)
                base.getPixels(px, 0, w, 0, 0, w, h)
                applySnapHdrEdits(px, w, h, shadows, highlights, localContrast, warmth, vignette, denoise, sharpness)
                val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                    setPixels(px, 0, w, 0, 0, w, h)
                }
                if (actionPan) {
                    val panned = ActionPanAndLongExposureEngine.renderActionPan(out, blurRadiusPx = 10)
                    if (panned != null) {
                        out.recycle()
                        panned
                    } else out
                } else out
            }.getOrNull()
        }
        previewThumb = rendered
    }

    // Let ART reclaim 512px UI-bound thumbnails safely without risking use-after-recycle in draw/Default threads.
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 360.dp)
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
                    actionPan = false
                }) { Text("Reset", color = Color(0xFFA1A1AA), fontSize = 12.sp) }
                TextButton(onClick = onDismiss) { Text("Close", color = Color.White, fontSize = 12.sp) }
            }
        }

        // Fast 512px Live Preview with Press-and-Hold Before/After Compare
        val shownBmp = if (comparingOriginal) baseThumb else (previewThumb ?: baseThumb)
        if (shownBmp != null && !shownBmp.isRecycled) {
            val imageBitmap = remember(shownBmp) { shownBmp.asImageBitmap() }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black)
                    .pointerInput(photoId) {
                        detectTapGestures(
                            onPress = {
                                comparingOriginal = true
                                tryAwaitRelease()
                                comparingOriginal = false
                            },
                        )
                    },
            ) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = "HDR live preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Text(
                    text = if (comparingOriginal) "ORIGINAL" else "HOLD TO COMPARE",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x99000000))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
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
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (actionPan) "✦ Action Pan: ON" else "Action Pan: OFF",
                color = if (actionPan) Color(0xFF10141A) else Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (actionPan) accentColor else Color(0xFF232732))
                    .clickable(enabled = !saving) { actionPan = !actionPan }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
            Text(
                text = if (saving) "Saving…" else "Save HDR Edit",
                color = Color(0xFF10141A),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (saving) Color.Gray else accentColor)
                    .clickable(enabled = !saving) {
                        val sShadows = shadows
                        val sHighlights = highlights
                        val sLocalContrast = localContrast
                        val sWarmth = warmth
                        val sVignette = vignette
                        val sDenoise = denoise
                        val sSharpness = sharpness
                        val sActionPan = actionPan
                        saving = true
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                var out: Bitmap? = null
                                var tmp: File? = null
                                try {
                                    val file = GalleryManager.getOriginalImageFile(context, photoId) ?: return@withContext false
                                    if (!file.exists()) return@withContext false
                                    val srcExif = runCatching { ExifInterface(file.absolutePath) }.getOrNull()
                                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                    BitmapFactory.decodeFile(file.absolutePath, bounds)
                                    val maxEdge = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                                    val edgeCap = if (sActionPan) 3400 else 4096
                                    var sample = 1
                                    while (maxEdge / sample > edgeCap) sample *= 2
                                    val src = BitmapFactory.decodeFile(
                                        file.absolutePath,
                                        BitmapFactory.Options().apply { inSampleSize = sample },
                                    ) ?: return@withContext false
                                    val w = src.width
                                    val h = src.height
                                    val px = IntArray(w * h)
                                    src.getPixels(px, 0, w, 0, 0, w, h)
                                    src.recycle()

                                    applySnapHdrEdits(
                                        px, w, h,
                                        sShadows, sHighlights, sLocalContrast,
                                        sWarmth, sVignette, sDenoise, sSharpness,
                                    )
                                    var rendered = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                                        setPixels(px, 0, w, 0, 0, w, h)
                                    }
                                    if (sActionPan) {
                                        val panned = ActionPanAndLongExposureEngine.renderActionPan(rendered)
                                        if (panned != null) {
                                            rendered.recycle()
                                            rendered = panned
                                        }
                                    }
                                    out = rendered
                                    val tmpFile = File(file.absoluteFile.parentFile, "${file.name}.hdr.tmp")
                                    tmp = tmpFile
                                    val wrote = FileOutputStream(tmpFile).use { os ->
                                        rendered.compress(Bitmap.CompressFormat.JPEG, 96, os)
                                    }
                                    if (!wrote || tmpFile.length() <= 1024L) return@withContext false
                                    if (srcExif != null) {
                                        copyKeyExifTags(srcExif, tmpFile)
                                    }
                                    if (!NamedEditVersionStore.hasBackup(context, photoId, "orig")) {
                                        NamedEditVersionStore.saveBackup(context, photoId, "orig", file)
                                        NamedEditVersionStore.save(
                                            context, photoId,
                                            NamedEditVersionStore.VersionSnapshot("orig", "Original", System.currentTimeMillis() - 1L, null, "{}"),
                                        )
                                    }
                                    val savedOk = tmpFile.renameTo(file) || runCatching {
                                        tmpFile.copyTo(file, overwrite = true)
                                        tmpFile.delete()
                                        true
                                    }.getOrDefault(false)
                                    if (!savedOk) return@withContext false
                                    val verId = "hdr_${System.currentTimeMillis()}"
                                    NamedEditVersionStore.saveBackup(context, photoId, verId, file)
                                    NamedEditVersionStore.save(
                                        context, photoId,
                                        NamedEditVersionStore.VersionSnapshot(
                                            verId,
                                            if (sActionPan) "HDR + Pan" else "HDR Edit",
                                            System.currentTimeMillis(),
                                            null,
                                            "{}",
                                        ),
                                    )
                                    true
                                } catch (_: Throwable) {
                                    false
                                } finally {
                                    tmp?.takeIf { it.exists() }?.delete()
                                    out?.takeIf { !it.isRecycled }?.recycle()
                                }
                            }
                            saving = false
                            Toast.makeText(
                                context,
                                if (ok) "Saved with EXIF (Original backed up)" else "HDR Edit failed",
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

private fun copyKeyExifTags(srcExif: ExifInterface, dstFile: File) {
    runCatching {
        val dstExif = ExifInterface(dstFile.absolutePath)
        listOf(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_EXPOSURE_TIME,
            ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
            ExifInterface.TAG_FOCAL_LENGTH,
            ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
            ExifInterface.TAG_WHITE_BALANCE,
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
        ).forEach { tag ->
            srcExif.getAttribute(tag)?.let { dstExif.setAttribute(tag, it) }
        }
        dstExif.saveAttributes()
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
    Slider(value = value, onValueChange = onValueChange, valueRange = range)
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
    val usedRustTone = RustImageEngine.snapHdrEditInPlace(px, w, h, shadows, highlights, warmth, vignette)
    if (!usedRustTone) {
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
