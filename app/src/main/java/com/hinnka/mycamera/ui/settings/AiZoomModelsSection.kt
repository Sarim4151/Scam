package com.hinnka.mycamera.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.ml.CatalogModelEntry
import com.hinnka.mycamera.ml.ModelCatalog
import com.hinnka.mycamera.ml.TiledRestorationModelRunner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Download & select AI Zoom / Super-Resolution TFLite models right inside
 * Settings -> Capture Image. The selected model is persisted in
 * `UserPreferences.selectedZoomSrModelId` and loaded automatically on >= 2x zoom.
 */
@Composable
fun AiZoomModelsSection(
    selectedModelId: String,
    onSelectModel: (String) -> Unit,
    accentColor: Color = Color(0xFFFFB74D),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val runner = remember(context) { TiledRestorationModelRunner(context.applicationContext) }
    DisposableEffect(runner) {
        onDispose { runner.close() }
    }

    val zoomModels = remember {
        // Keep only fast, universal high-quality W8A8/INT8 SR models (3-5x faster, cooler, works on every device)
        val fastIds = setOf(
            "realesrgan_general_x4v3_w8a8",
            "realesrgan_x4plus_w8a8",
            "quicksrnetlarge_w8a8",
            "sesr_m5_w8a8",
        )
        ModelCatalog.entries.filter { entry ->
            entry.id.lowercase() in fastIds && entry.downloadUrl.isNotBlank()
        }
    }

    var installVersion by remember { mutableIntStateOf(0) }
    val installingIds = remember { mutableStateMapOf<String, Float>() }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val installedMap = remember(installVersion) {
        zoomModels.associate { it.id to ModelCatalog.isInstalled(context, it) }
    }
    val sizeMap = remember(installVersion) {
        zoomModels.associate { it.id to ModelCatalog.installedSizeBytes(context, it) }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "AI Zoom Models (Super-Res)",
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = "Download and select which AI model sharpens and upscales photos captured at 2× zoom and above.",
            color = Color.White.copy(alpha = 0.65f),
            fontSize = 12.sp,
            lineHeight = 16.sp,
        )

        statusMessage?.let { msg ->
            Text(
                text = msg,
                color = accentColor,
                fontSize = 11.sp,
            )
        }

        // Default offline bundled Real-ESRGAN entry
        val isAutoSelected = selectedModelId.isBlank() || selectedModelId == "AUTO"
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                    onSelectModel("AUTO")
                    statusMessage = "Using Auto (Bundled Real-ESRGAN x4v3)"
                },
            color = if (isAutoSelected) accentColor.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.05f),
            border = BorderStroke(
                1.dp,
                if (isAutoSelected) accentColor.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.10f),
            ),
            shape = RoundedCornerShape(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = if (isAutoSelected) accentColor else Color.White.copy(alpha = 0.28f),
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Auto (Bundled Real-ESRGAN)",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "OFFLINE",
                            color = accentColor,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .background(accentColor.copy(alpha = 0.18f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                    Text(
                        text = "Built-in real_esrgan_general_x4v3.tflite (4.7 MB) — ready with no download",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 11.sp,
                    )
                }
            }
        }

        // Downloadable catalog models
        zoomModels.forEach { entry: CatalogModelEntry ->
            val installed = installedMap[entry.id] == true
            val sizeBytes = sizeMap[entry.id] ?: 0L
            val progress = installingIds[entry.id]
            val isSelected = selectedModelId == entry.id && installed

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = installed && progress == null) {
                        onSelectModel(entry.id)
                        statusMessage = "Selected ${entry.title} for zoom"
                    },
                color = if (isSelected) accentColor.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.04f),
                border = BorderStroke(
                    1.dp,
                    if (isSelected) accentColor.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.09f),
                ),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (installed) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = if (isSelected) accentColor else Color.White.copy(alpha = 0.28f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            val sizeLabel = if (installed && sizeBytes > 0L) {
                                " · ${String.format("%.1f MB", sizeBytes / (1024f * 1024f))}"
                            } else ""
                            Text(
                                text = "${entry.subtitle}$sizeLabel",
                                color = Color.White.copy(alpha = 0.58f),
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                            )
                        }
                        if (progress != null) {
                            Text(
                                text = "${(progress * 100f).toInt()}%",
                                color = accentColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        } else if (installed) {
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        ModelCatalog.deleteEntry(context, entry, runner)
                                        if (selectedModelId == entry.id) {
                                            onSelectModel("AUTO")
                                        }
                                        installVersion++
                                        statusMessage = "Removed ${entry.title}"
                                    }
                                },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "Delete model",
                                    tint = Color.White.copy(alpha = 0.6f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else {
                            FilledTonalButton(
                                onClick = {
                                    if (installingIds.containsKey(entry.id)) return@FilledTonalButton
                                    installingIds[entry.id] = 0f
                                    statusMessage = "Downloading ${entry.title}…"
                                    scope.launch {
                                        val res = withContext(Dispatchers.IO) {
                                            ModelCatalog.installEntry(
                                                context = context,
                                                entry = entry,
                                                restorationRunner = runner,
                                                onProgress = { p ->
                                                    val clamped = p.coerceIn(0f, 1f)
                                                    scope.launch(Dispatchers.Main) {
                                                        if (installingIds.containsKey(entry.id)) {
                                                            installingIds[entry.id] = clamped
                                                        }
                                                    }
                                                },
                                            )
                                        }
                                        installingIds.remove(entry.id)
                                        if (res.isSuccess) {
                                            installVersion++
                                            onSelectModel(entry.id)
                                            statusMessage = "Installed & selected ${entry.title}"
                                        } else {
                                            statusMessage = "Download failed: ${res.exceptionOrNull()?.message ?: "network error"}"
                                        }
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(30.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(text = "Get", fontSize = 11.sp)
                            }
                        }
                    }
                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = accentColor,
                            trackColor = Color.White.copy(alpha = 0.12f),
                        )
                    }
                }
            }
        }
    }
}
