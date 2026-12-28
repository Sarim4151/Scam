package com.hinnka.mycamera.ui.gallery

import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.ml.CatalogModelEntry
import com.hinnka.mycamera.ml.ModelCatalog
import com.hinnka.mycamera.ml.OnnxEnhancementRunner
import com.hinnka.mycamera.ml.SpecializedImageRestoreRunner
import com.hinnka.mycamera.ml.TiledRestorationModelRunner
import com.hinnka.mycamera.ui.icons.AppIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Definition of an AI model or instant enhancement tool selectable inside Gallery Edit's AI tab.
 * Multiple models can be stacked sequentially on the same photo.
 */
private data class GalleryAiToolItem(
    val id: String,
    val title: String,
    val shortLabel: String,
    val subtitle: String,
    val catalogId: String? = null,
    val onnxFileName: String? = null,
    val isBuiltIn: Boolean = false,
    val isUpscaler: Boolean = false,
    val isBrushTool: Boolean = false,
)

private val GALLERY_AI_TOOLS = listOf(
    GalleryAiToolItem(
        id = "remaster",
        title = "Remaster",
        shortLabel = "Remaster",
        subtitle = "Auto polish",
        isBuiltIn = true,
    ),
    GalleryAiToolItem(
        id = "adaptive_tone",
        title = "Auto Tone",
        shortLabel = "Auto Tone",
        subtitle = "AI 3D LUT",
        isBuiltIn = true,
    ),
    GalleryAiToolItem(
        id = "wavelet_sharpen",
        title = "Wavelet Clean",
        shortLabel = "Wavelet",
        subtitle = "Sharpen & hot-px",
        isBuiltIn = true,
    ),
    GalleryAiToolItem(
        id = "dual_light_wb",
        title = "Dual-Light WB",
        shortLabel = "Dual WB",
        subtitle = "Mixed light fix",
        isBuiltIn = true,
    ),
    GalleryAiToolItem(
        id = SpecializedImageRestoreRunner.ID_NAFNET_DENOISE,
        title = "NAFNet Denoise",
        shortLabel = "Denoise",
        subtitle = "High-ISO clean",
        catalogId = SpecializedImageRestoreRunner.ID_NAFNET_DENOISE,
    ),
    GalleryAiToolItem(
        id = SpecializedImageRestoreRunner.ID_NAFNET_DEBLUR,
        title = "NAFNet Deblur",
        shortLabel = "Deblur",
        subtitle = "Motion rescue",
        catalogId = SpecializedImageRestoreRunner.ID_NAFNET_DEBLUR,
    ),
    GalleryAiToolItem(
        id = SpecializedImageRestoreRunner.ID_GFPGAN_FACE,
        title = "GFPGAN Face",
        shortLabel = "Face Restore",
        subtitle = "Portrait detail",
        catalogId = SpecializedImageRestoreRunner.ID_GFPGAN_FACE,
    ),
    GalleryAiToolItem(
        id = SpecializedImageRestoreRunner.ID_ZERO_DCE,
        title = "Zero-DCE Night",
        shortLabel = "Low-Light",
        subtitle = "Shadow lift",
        catalogId = SpecializedImageRestoreRunner.ID_ZERO_DCE,
    ),
    GalleryAiToolItem(
        id = "ai_restore_4x",
        title = "AI Restore 4×",
        shortLabel = "4× Restore",
        subtitle = "Real-ESRGAN SR",
        catalogId = "realesrgan_general_x4v3_w8a8",
        isUpscaler = true,
    ),
    GalleryAiToolItem(
        id = SpecializedImageRestoreRunner.ID_DEWARPNET,
        title = "DewarpNet",
        shortLabel = "Unwarp",
        subtitle = "Document flat",
        catalogId = SpecializedImageRestoreRunner.ID_DEWARPNET,
    ),
    GalleryAiToolItem(
        id = SpecializedImageRestoreRunner.ID_MIGAN_INPAINT,
        title = "Object Eraser",
        shortLabel = "Eraser",
        subtitle = "MI-GAN brush",
        catalogId = SpecializedImageRestoreRunner.ID_MIGAN_INPAINT,
        isBrushTool = true,
    ),
    GalleryAiToolItem(
        id = "night_v3.onnx",
        title = "Night v3 ONNX",
        shortLabel = "Night v3",
        subtitle = "ONNX model",
        onnxFileName = "night_v3.onnx",
    ),
    GalleryAiToolItem(
        id = "night_v2.onnx",
        title = "Night v2 ONNX",
        shortLabel = "Night v2",
        subtitle = "ONNX model",
        onnxFileName = "night_v2.onnx",
    ),
    GalleryAiToolItem(
        id = "rrdb_sr.onnx",
        title = "RRDB 4× ONNX",
        shortLabel = "RRDB 4×",
        subtitle = "ONNX low-light SR",
        onnxFileName = "rrdb_sr.onnx",
    ),
)

private fun findCatalogEntry(id: String?): CatalogModelEntry? =
    if (id == null) null else ModelCatalog.entries.firstOrNull { it.id == id }

private fun isToolReady(context: Context, item: GalleryAiToolItem): Boolean = when {
    item.isBuiltIn -> true
    item.isUpscaler -> TiledRestorationModelRunner.findBestInstalledModelFile(context) != null
    item.onnxFileName != null -> OnnxEnhancementRunner.isModelAvailable(context, item.onnxFileName)
    item.catalogId != null -> SpecializedImageRestoreRunner.isModelAvailable(context, item.catalogId)
    else -> false
}

/**
 * Dedicated in-place AI editing panel inside Gallery Edit (not a 3-dot menu).
 * Supports stacking multiple AI models on one photo, displaying all applied steps,
 * toggling Before/After split comparison in the same preview, undo/clear, and
 * downloading individual models directly from the card.
 */
@Composable
fun GalleryAiEditPanel(
    appliedSteps: List<String>,
    isRunning: Boolean,
    runningLabel: String?,
    hasCompare: Boolean,
    isComparing: Boolean,
    onToggleCompare: () -> Unit,
    onUndoLast: () -> Unit,
    onClearAll: () -> Unit,
    onOpenLocalMasks: () -> Unit,
    onOpenCatalog: () -> Unit,
    onOpenBrushEraser: () -> Unit,
    onRunTool: (toolId: String, label: String, block: suspend (Bitmap) -> Bitmap?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val downloadProgress = remember { mutableStateMapOf<String, Float>() }
    var installVersion by remember { mutableIntStateOf(0) }
    val primary = MaterialTheme.colorScheme.primary

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Applied steps summary ("What you've done") + quick actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (appliedSteps.isEmpty()) {
                    "Stack multiple models on this photo"
                } else {
                    "${appliedSteps.size} applied"
                },
                color = if (appliedSteps.isEmpty()) Color.White.copy(alpha = 0.65f) else Color(0xFF4ADE80),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (hasCompare) {
                SmallActionPill(
                    label = if (isComparing) "Hide Split" else "Before/After",
                    active = isComparing,
                    activeColor = primary,
                    onClick = onToggleCompare,
                )
            }
            if (appliedSteps.isNotEmpty()) {
                SmallActionPill(
                    label = "Undo",
                    active = false,
                    activeColor = Color.White,
                    enabled = !isRunning,
                    onClick = onUndoLast,
                )
                SmallActionPill(
                    label = "Clear",
                    active = false,
                    activeColor = Color(0xFFF87171),
                    enabled = !isRunning,
                    onClick = onClearAll,
                )
            }
        }

        // Ordered history chips showing every edit applied to this photo
        if (appliedSteps.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                appliedSteps.forEachIndexed { idx, step ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.12f))
                            .border(1.dp, Color(0xFF4ADE80).copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "${idx + 1}.",
                            color = Color(0xFF4ADE80),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = step,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }

        if (isRunning && runningLabel != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = primary,
                )
                Text(
                    text = "Applying $runningLabel…",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                )
            }
        }

        // Horizontal carousel of all AI models + direct Download buttons
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(GALLERY_AI_TOOLS, key = { it.id }) { item ->
                val ready = remember(item.id, installVersion) { isToolReady(context, item) }
                val progress = downloadProgress[item.id]
                val isDownloading = progress != null
                val catalogEntry = remember(item.catalogId) { findCatalogEntry(item.catalogId) }
                val appliedCount = appliedSteps.count { it == item.shortLabel }

                GalleryAiToolCard(
                    item = item,
                    ready = ready,
                    appliedCount = appliedCount,
                    isRunning = isRunning,
                    downloadProgress = progress,
                    canDirectDownload = catalogEntry != null,
                    onClick = {
                        when {
                            isDownloading || isRunning -> Unit
                            !ready && catalogEntry != null -> {
                                downloadProgress[item.id] = 0f
                                scope.launch {
                                    val result = ModelCatalog.downloadAndExtractTflite(
                                        context = context,
                                        entry = catalogEntry,
                                        onProgress = { p -> downloadProgress[item.id] = p },
                                    )
                                    downloadProgress.remove(item.id)
                                    if (result.isSuccess) {
                                        installVersion++
                                        Toast.makeText(
                                            context,
                                            "${item.title} ready — tap again to apply",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    } else {
                                        Toast.makeText(
                                            context,
                                            "Download failed: ${result.exceptionOrNull()?.message ?: "network error"}",
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                }
                            }
                            !ready && item.onnxFileName != null -> {
                                Toast.makeText(
                                    context,
                                    "Place ${item.onnxFileName} in files/onnx_models/ or open Catalog",
                                    Toast.LENGTH_LONG,
                                ).show()
                                onOpenCatalog()
                            }
                            item.isBrushTool -> onOpenBrushEraser()
                            else -> {
                                onRunTool(item.id, item.shortLabel) { srcBmp ->
                                    when (item.id) {
                                        "remaster" -> com.hinnka.mycamera.utils.OneTapRemaster.remaster(srcBmp)
                                        "adaptive_tone" -> com.hinnka.mycamera.ml.AdaptiveToneLutRunner.apply(context, srcBmp)
                                        "wavelet_sharpen" -> com.hinnka.mycamera.raw.WaveletSharpenAndImpulseFilter.apply(srcBmp)
                                        "dual_light_wb" -> com.hinnka.mycamera.gallery.DualLightWbMixer.apply(srcBmp, blend = 0.55f, strength = 0.65f)
                                        "ai_restore_4x" -> {
                                            val file = TiledRestorationModelRunner.findBestInstalledModelFile(context) ?: return@onRunTool null
                                            val runner = TiledRestorationModelRunner(context)
                                            try {
                                                if (runCatching { runner.loadFromFile(file) }.isSuccess) {
                                                    runner.enhanceBitmap(srcBmp)
                                                } else null
                                            } finally {
                                                runner.close()
                                            }
                                        }
                                        else -> when {
                                            item.onnxFileName != null -> {
                                                val scale = if (item.onnxFileName.contains("sr")) 4 else 1
                                                val tile = if (item.onnxFileName.contains("sr")) 128 else 256
                                                OnnxEnhancementRunner.runTiledRgb(
                                                    context, item.onnxFileName, srcBmp, tileSize = tile, scale = scale,
                                                )
                                            }
                                            item.catalogId != null -> {
                                                SpecializedImageRestoreRunner.processImage(context, item.catalogId, srcBmp)
                                            }
                                            else -> null
                                        }
                                    }
                                }
                            }
                        }
                    },
                )
            }
        }

        // Utility row: Masks + Full Catalog
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SmallActionPill(
                label = "Local Masks",
                active = false,
                activeColor = Color.White,
                enabled = !isRunning,
                onClick = onOpenLocalMasks,
            )
            SmallActionPill(
                label = "All Models Catalog",
                active = false,
                activeColor = primary,
                enabled = !isRunning,
                onClick = onOpenCatalog,
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "Tap ✓ to save • Export in Gallery",
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 10.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun GalleryAiToolCard(
    item: GalleryAiToolItem,
    ready: Boolean,
    appliedCount: Int,
    isRunning: Boolean,
    downloadProgress: Float?,
    canDirectDownload: Boolean,
    onClick: () -> Unit,
) {
    val isDownloading = downloadProgress != null
    val borderColor = when {
        appliedCount > 0 -> Color(0xFF4ADE80).copy(alpha = 0.85f)
        ready -> Color.White.copy(alpha = 0.22f)
        else -> Color(0xFFFBBF24).copy(alpha = 0.55f)
    }
    val bgColor = when {
        appliedCount > 0 -> Color(0xFF1A2E22)
        ready -> Color.White.copy(alpha = 0.10f)
        else -> Color(0xFF2B2418)
    }

    Column(
        modifier = Modifier
            .width(116.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(enabled = !isRunning || isDownloading, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Icon(
                imageVector = if (appliedCount > 0) Icons.Default.Check else AppIcons.AutoAwesome,
                contentDescription = null,
                tint = when {
                    appliedCount > 0 -> Color(0xFF4ADE80)
                    ready -> Color.White
                    else -> Color(0xFFFBBF24)
                },
                modifier = Modifier.size(16.dp),
            )
            when {
                isDownloading -> Text(
                    text = "${((downloadProgress ?: 0f) * 100).toInt()}%",
                    color = Color(0xFFFBBF24),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
                appliedCount > 0 -> Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xFF4ADE80))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = "×$appliedCount",
                        color = Color.Black,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                !ready && canDirectDownload -> Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFFFBBF24))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = "GET",
                        color = Color.Black,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                !ready -> Text(
                    text = "ONNX",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Text(
            text = item.title,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = when {
                isDownloading -> "Downloading…"
                !ready && canDirectDownload -> "Tap to download"
                else -> item.subtitle
            },
            color = Color.White.copy(alpha = 0.65f),
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (isDownloading) {
            LinearProgressIndicator(
                progress = { (downloadProgress ?: 0f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = Color(0xFFFBBF24),
                trackColor = Color.White.copy(alpha = 0.15f),
            )
        }
    }
}

@Composable
private fun SmallActionPill(
    label: String,
    active: Boolean,
    activeColor: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) activeColor.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.10f))
            .border(
                1.dp,
                if (active) activeColor else Color.White.copy(alpha = 0.18f),
                RoundedCornerShape(10.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            color = if (enabled) {
                if (active) Color.White else activeColor.takeIf { it != Color.White } ?: Color.White.copy(alpha = 0.9f)
            } else Color.White.copy(alpha = 0.35f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}
