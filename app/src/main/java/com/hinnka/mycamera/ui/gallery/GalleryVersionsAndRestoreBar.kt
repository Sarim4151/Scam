package com.hinnka.mycamera.ui.gallery

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import com.hinnka.mycamera.ml.DnCnnDenoiser
import com.hinnka.mycamera.ml.TiledRestorationModelRunner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Compact dark-frosted Gallery Detail overlay bar offering:
 * - Named Edit Versions pill switcher (`Original`, `AI Zoom SR`, `DnCNN Clean`, etc.)
 * - One-Tap offline AI Restore actions: `DnCNN` (fast denoise) & `ESRGAN` (4x detail SR)
 */
@Composable
fun GalleryVersionsAndRestoreBar(
    photoId: String,
    showVersions: Boolean,
    showOneTapRestore: Boolean,
    selectedSrModelId: String = "AUTO",
    onPhotoUpdated: () -> Unit = {},
    accentColor: Color = Color(0xFF00A8D6),
    modifier: Modifier = Modifier,
) {
    if (!showVersions && !showOneTapRestore) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var versionTick by remember(photoId) { mutableIntStateOf(0) }
    var busyLabel by remember(photoId) { mutableStateOf<String?>(null) }
    var showHdrEditor by remember(photoId) { mutableStateOf(false) }

    val versions = remember(photoId, versionTick, showVersions) {
        if (showVersions) NamedEditVersionStore.list(context, photoId) else emptyList()
    }
    // Pre-warm the cached SR runner in the background so the first AI 4x SR tap is instant.
    LaunchedEffect(showOneTapRestore, selectedSrModelId) {
        if (showOneTapRestore) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val modelFile = TiledRestorationModelRunner.findBestInstalledModelFile(context, selectedSrModelId)
                    if (modelFile != null) {
                        TiledRestorationModelRunner.getShared(context.applicationContext).ensureLoaded(modelFile)
                    }
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (showHdrEditor) {
            GallerySnapHdrEditorSheet(
                photoId = photoId,
                accentColor = accentColor,
                onPhotoUpdated = {
                    versionTick++
                    onPhotoUpdated()
                },
                onDismiss = { showHdrEditor = false },
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (showHdrEditor) "HDR Editor ▾" else "✦ HDR Edit",
                color = if (showHdrEditor) Color(0xFF10141A) else Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (showHdrEditor) accentColor else Color(0xB810141A))
                    .border(1.dp, accentColor.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
                    .clickable(enabled = busyLabel == null) { showHdrEditor = !showHdrEditor }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        versions.forEach { v ->
            val canRestore = NamedEditVersionStore.hasBackup(context, photoId, v.id)
            Text(
                text = v.name,
                color = Color.White.copy(alpha = if (canRestore) 0.95f else 0.70f),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xB810141A))
                    .border(
                        1.dp,
                        if (canRestore) accentColor.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.22f),
                        RoundedCornerShape(999.dp),
                    )
                    .clickable(enabled = canRestore && busyLabel == null) {
                        busyLabel = "restore_${v.id}"
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                val file = GalleryManager.getOriginalImageFile(context, photoId) ?: return@withContext false
                                NamedEditVersionStore.restoreBackup(context, photoId, v.id, file)
                            }
                            busyLabel = null
                            Toast.makeText(
                                context,
                                if (ok) "Restored ${v.name}" else "No backup saved for ${v.name}",
                                Toast.LENGTH_SHORT,
                            ).show()
                            if (ok) onPhotoUpdated()
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
        if (showOneTapRestore) {
            val isBusy = busyLabel != null
            Text(
                text = if (busyLabel == "dncnn") "Denoising…" else "✦ DnCNN Clean",
                color = Color(0xFF10141A),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (isBusy) Color.Gray else accentColor)
                    .clickable(enabled = !isBusy) {
                        busyLabel = "dncnn"
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                runCatching {
                                    val file = GalleryManager.getOriginalImageFile(context, photoId) ?: return@runCatching false
                                    if (!file.exists()) return@runCatching false
                                    if (!NamedEditVersionStore.hasBackup(context, photoId, "orig")) {
                                        NamedEditVersionStore.saveBackup(context, photoId, "orig", file)
                                        NamedEditVersionStore.save(
                                            context,
                                            photoId,
                                            NamedEditVersionStore.VersionSnapshot("orig", "Original", System.currentTimeMillis() - 1L, null, "{}"),
                                        )
                                    }
                                    val srcExif = runCatching { androidx.exifinterface.media.ExifInterface(file.absolutePath) }.getOrNull()
                                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                    BitmapFactory.decodeFile(file.absolutePath, bounds)
                                    val maxEdge = maxOf(bounds.outWidth, bounds.outHeight)
                                    var sample = 1
                                    while (maxEdge / sample > 4096) sample *= 2
                                    val src = BitmapFactory.decodeFile(
                                        file.absolutePath,
                                        BitmapFactory.Options().apply {
                                            inPreferredConfig = Bitmap.Config.ARGB_8888
                                            inSampleSize = sample
                                        },
                                    ) ?: return@runCatching false
                                    var out: Bitmap? = null
                                    val tmp = File(file.parentFile, "${file.name}.dncnn.tmp")
                                    try {
                                        val denoised = DnCnnDenoiser.denoise(context, src, 0.72f)
                                        if (denoised === src) return@runCatching false
                                        out = denoised
                                        val compressed = FileOutputStream(tmp).use { fos ->
                                            denoised.compress(Bitmap.CompressFormat.JPEG, 95, fos)
                                        }
                                        if (!compressed || tmp.length() <= 1024L) return@runCatching false
                                        if (srcExif != null) {
                                            runCatching {
                                                val dstExif = androidx.exifinterface.media.ExifInterface(tmp.absolutePath)
                                                listOf(
                                                    androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
                                                    androidx.exifinterface.media.ExifInterface.TAG_MAKE,
                                                    androidx.exifinterface.media.ExifInterface.TAG_MODEL,
                                                    androidx.exifinterface.media.ExifInterface.TAG_DATETIME,
                                                    androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL,
                                                    androidx.exifinterface.media.ExifInterface.TAG_EXPOSURE_TIME,
                                                    androidx.exifinterface.media.ExifInterface.TAG_F_NUMBER,
                                                    androidx.exifinterface.media.ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
                                                    androidx.exifinterface.media.ExifInterface.TAG_FOCAL_LENGTH,
                                                    androidx.exifinterface.media.ExifInterface.TAG_WHITE_BALANCE,
                                                ).forEach { tag ->
                                                    srcExif.getAttribute(tag)?.let { dstExif.setAttribute(tag, it) }
                                                }
                                                dstExif.saveAttributes()
                                            }
                                        }
                                        val saved = tmp.renameTo(file)
                                        if (saved) {
                                            NamedEditVersionStore.saveBackup(context, photoId, "dncnn", file)
                                            NamedEditVersionStore.save(
                                                context,
                                                photoId,
                                                NamedEditVersionStore.VersionSnapshot("dncnn", "DnCNN Clean", System.currentTimeMillis(), null, "{}"),
                                            )
                                        }
                                        saved
                                    } finally {
                                        if (tmp.exists()) tmp.delete()
                                        out?.let { if (it !== src && !it.isRecycled) it.recycle() }
                                        if (!src.isRecycled) src.recycle()
                                    }
                                }.getOrDefault(false)
                            }
                            busyLabel = null
                            versionTick++
                            Toast.makeText(context, if (ok) "DnCNN denoise applied" else "Denoise skipped", Toast.LENGTH_SHORT).show()
                            if (ok) onPhotoUpdated()
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
            Text(
                text = if (busyLabel == "esrgan") "Upscaling…" else "✦ AI 4× SR",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (isBusy) Color.DarkGray else Color(0xCC1E293B))
                    .border(1.dp, accentColor.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                    .clickable(enabled = !isBusy) {
                        busyLabel = "esrgan"
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                runCatching {
                                    val file = GalleryManager.getOriginalImageFile(context, photoId) ?: return@runCatching false
                                    val modelFile = TiledRestorationModelRunner.findBestInstalledModelFile(context, selectedSrModelId)
                                        ?: return@runCatching false
                                    val runner = TiledRestorationModelRunner.getShared(context.applicationContext)
                                    if (!runner.ensureLoaded(modelFile)) return@runCatching false
                                    if (!NamedEditVersionStore.hasBackup(context, photoId, "orig")) {
                                        NamedEditVersionStore.saveBackup(context, photoId, "orig", file)
                                        NamedEditVersionStore.save(
                                            context,
                                            photoId,
                                            NamedEditVersionStore.VersionSnapshot("orig", "Original", System.currentTimeMillis() - 1L, null, "{}"),
                                        )
                                    }
                                    val enhanced = runner.enhancePhotoFileInPlace(file, jpegQuality = 95)
                                    if (enhanced) {
                                        NamedEditVersionStore.saveBackup(context, photoId, "sr4x", file)
                                        NamedEditVersionStore.save(
                                            context,
                                            photoId,
                                            NamedEditVersionStore.VersionSnapshot("sr4x", "AI 4× SR", System.currentTimeMillis(), null, "{}"),
                                        )
                                    }
                                    enhanced
                                }.getOrDefault(false)
                            }
                            busyLabel = null
                            versionTick++
                            Toast.makeText(context, if (ok) "AI 4× SR applied" else "SR unavailable", Toast.LENGTH_SHORT).show()
                            if (ok) onPhotoUpdated()
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
    }
}
