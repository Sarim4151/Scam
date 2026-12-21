package com.hinnka.mycamera.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hinnka.mycamera.ml.CatalogModelEntry
import com.hinnka.mycamera.ml.ModelCatalog
import com.hinnka.mycamera.ml.TiledRestorationModelRunner
import kotlinx.coroutines.launch

@Composable
fun AiModelCatalogDialog(
    restorationRunner: TiledRestorationModelRunner? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeDownloadId by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }

    AlertDialog(
        onDismissRequest = { if (activeDownloadId == null) onDismiss() },
        title = { Text("Direct AI Model Downloads") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Direct Depth, Object Detection, Segmentation, Scene & Super-Resolution .tflite models (streamed & loaded safely on 6 GB RAM phones).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                com.hinnka.mycamera.ml.CatalogModelCategory.entries.forEach { cat ->
                    val items = ModelCatalog.entries.filter { it.category == cat }
                    if (items.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = cat.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        items.forEachIndexed { idx, entry ->
                            if (idx > 0) HorizontalDivider()
                            var installed by remember(entry.id) { mutableStateOf(ModelCatalog.isInstalled(context, entry)) }
                            CatalogModelItem(
                                entry = entry,
                                isInstalled = installed,
                                isDownloading = activeDownloadId == entry.id,
                                anyDownloading = activeDownloadId != null,
                                progress = progress,
                                onDownload = {
                                    activeDownloadId = entry.id
                                    progress = 0f
                                    scope.launch {
                                        val res = ModelCatalog.installEntry(
                                            context = context,
                                            entry = entry,
                                            restorationRunner = restorationRunner,
                                            onProgress = { progress = it },
                                        )
                                        activeDownloadId = null
                                        if (res.isSuccess) installed = true
                                        Toast.makeText(
                                            context,
                                            res.fold(
                                                onSuccess = { "Installed $it" },
                                                onFailure = { "Download failed: ${it.message}" },
                                            ),
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                },
                                onOpenRepo = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(entry.repoUrl))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = activeDownloadId == null, onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

@Composable
private fun CatalogModelItem(
    entry: CatalogModelEntry,
    isInstalled: Boolean,
    isDownloading: Boolean,
    anyDownloading: Boolean,
    progress: Float,
    onDownload: () -> Unit,
    onOpenRepo: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            text = if (isInstalled) "${entry.title}  ✓" else entry.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            entry.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (isDownloading) {
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(enabled = !anyDownloading, onClick = onDownload) {
                Text(
                    when {
                        isDownloading -> "Downloading ${(progress * 100).toInt()}%"
                        isInstalled -> "Re-download"
                        else -> "Download & Install"
                    }
                )
            }
            OutlinedButton(enabled = !anyDownloading, onClick = onOpenRepo) {
                Text("Open Link")
            }
        }
    }
}
