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

    val versions = remember(photoId, versionTick, showVersions) {
        if (showVersions) NamedEditVersionStore.list(context, photoId) else emptyList()
    }
    if (versions.isEmpty() && !showOneTapRestore) return

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        versions.forEach { v ->
            Text(
                text = v.name,
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xB810141A))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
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
                                    val file = GalleryManager.getPhotoFile(context, photoId)
                                    if (!file.exists()) return@runCatching false
                                    val src = BitmapFactory.decodeFile(file.absolutePath) ?: return@runCatching false
                                    val out = DnCnnDenoiser.denoise(context, src, 0.72f)
                                    val changed = out !== src
                                    if (changed) {
                                        val tmp = File(file.parentFile, "${file.name}.dncnn.tmp")
                                        FileOutputStream(tmp).use { fos -> out.compress(Bitmap.CompressFormat.JPEG, 95, fos) }
                                        if (tmp.length() > 1024L && (tmp.renameTo(file) || run { tmp.copyTo(file, true); tmp.delete(); true })) {
                                            NamedEditVersionStore.save(
                                                context,
                                                photoId,
                                                NamedEditVersionStore.VersionSnapshot("dncnn", "DnCNN Clean", System.currentTimeMillis(), null, "{}"),
                                            )
                                        }
                                        if (!out.isRecycled) out.recycle()
                                    }
                                    if (!src.isRecycled) src.recycle()
                                    changed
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
                                    val file = GalleryManager.getPhotoFile(context, photoId)
                                    val modelFile = TiledRestorationModelRunner.findBestInstalledModelFile(context, selectedSrModelId)
                                        ?: return@runCatching false
                                    val runner = TiledRestorationModelRunner(context.applicationContext)
                                    try {
                                        if (!runner.ensureLoaded(modelFile)) return@runCatching false
                                        val enhanced = runner.enhancePhotoFileInPlace(file, jpegQuality = 95)
                                        if (enhanced) {
                                            NamedEditVersionStore.save(
                                                context,
                                                photoId,
                                                NamedEditVersionStore.VersionSnapshot("sr4x", "AI 4× SR", System.currentTimeMillis(), null, "{}"),
                                            )
                                        }
                                        enhanced
                                    } finally {
                                        runner.close()
                                    }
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
