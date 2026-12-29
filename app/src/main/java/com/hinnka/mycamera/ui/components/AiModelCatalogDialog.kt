package com.hinnka.mycamera.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.collectAsState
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
import com.hinnka.mycamera.ml.DepthModel
import com.hinnka.mycamera.ml.DepthModelDownloadState
import com.hinnka.mycamera.ml.DepthModelManager
import com.hinnka.mycamera.ml.HfModelSource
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
    var selectedBuiltInDepthModel by remember { mutableStateOf<DepthModel.BuiltIn?>(null) }
    var pendingDeleteEntry by remember { mutableStateOf<Pair<CatalogModelEntry, () -> Unit>?>(null) }

    pendingDeleteEntry?.let { (entry, onDeleted) ->
        val sizeMb = remember(entry.id) { ModelCatalog.installedSizeBytes(context, entry) / (1024L * 1024L) }
        AlertDialog(
            onDismissRequest = { pendingDeleteEntry = null },
            title = { Text("Delete Model?") },
            text = {
                Text(
                    "Remove ${entry.title}${if (sizeMb > 0) " (~$sizeMb MB)" else ""} from device storage? You can re-download it anytime.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteEntry = null
                        scope.launch {
                            val res = ModelCatalog.deleteEntry(context, entry, restorationRunner)
                            if (res.isSuccess) onDeleted()
                            Toast.makeText(
                                context,
                                res.fold(
                                    onSuccess = { "Deleted $it" },
                                    onFailure = { "Delete failed: ${it.message}" },
                                ),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteEntry = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    selectedBuiltInDepthModel?.let { builtIn ->
        var source by remember(builtIn) { mutableStateOf(HfModelSource.preferred(context)) }
        val builtInState by remember(context.applicationContext, builtIn) {
            DepthModelManager.observe(context, builtIn)
        }.collectAsState()
        DepthModelDownloadDialog(
            model = builtIn,
            state = builtInState,
            source = source,
            onSourceChange = { source = it },
            onDownload = { DepthModelManager.download(context, source, builtIn) },
            onDismiss = { selectedBuiltInDepthModel = null },
        )
    }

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
                    val items = ModelCatalog.entries.filter {
                        it.category == cat &&
                            (it.builtInDepthModel == null || DepthModelManager.isDownloadAvailable(it.builtInDepthModel))
                    }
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
                            androidx.compose.runtime.key(entry.id) {
                                val builtInModel = entry.builtInDepthModel
                                val builtInInstalled = if (builtInModel != null) {
                                    val st by remember(context.applicationContext, builtInModel) {
                                        DepthModelManager.observe(context, builtInModel)
                                    }.collectAsState()
                                    st is DepthModelDownloadState.Ready
                                } else {
                                    false
                                }
                                var localInstalled by remember(entry.id) {
                                    mutableStateOf(
                                        if (builtInModel == null) ModelCatalog.isInstalled(context, entry) else false
                                    )
                                }
                                val installed = if (builtInModel != null) builtInInstalled else localInstalled
                                val sizeMb = remember(entry.id, installed) {
                                    if (installed) ModelCatalog.installedSizeBytes(context, entry) / (1024L * 1024L) else 0L
                                }
                                CatalogModelItem(
                                    entry = entry,
                                    isInstalled = installed,
                                    installedSizeMb = sizeMb,
                                    isBuiltInDepth = builtInModel != null,
                                    isDownloading = activeDownloadId == entry.id,
                                    anyDownloading = activeDownloadId != null,
                                    progress = progress,
                                    onDelete = {
                                        pendingDeleteEntry = entry to { localInstalled = false }
                                    },
                                    onDownload = {
                                        if (builtInModel != null) {
                                            selectedBuiltInDepthModel = builtInModel
                                            return@CatalogModelItem
                                        }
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
                                            if (res.isSuccess) localInstalled = true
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
    installedSizeMb: Long,
    isBuiltInDepth: Boolean,
    isDownloading: Boolean,
    anyDownloading: Boolean,
    progress: Float,
    onDelete: () -> Unit,
    onDownload: () -> Unit,
    onOpenRepo: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        entry.badge?.let { badgeText ->
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            text = when {
                isInstalled && installedSizeMb > 0 -> "${entry.title}  ✓ ($installedSizeMb MB)"
                isInstalled -> "${entry.title}  ✓"
                else -> entry.title
            },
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
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val isBundledOrManual = entry.downloadUrl.isBlank()
            if (!isBundledOrManual || isBuiltInDepth) {
                TextButton(enabled = !anyDownloading, onClick = onDownload) {
                    Text(
                        when {
                            isDownloading -> "Downloading ${(progress * 100).toInt()}%"
                            isInstalled && isBuiltInDepth -> "Installed"
                            isInstalled -> "Re-download"
                            else -> "Download & Install"
                        },
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            } else {
                Text(
                    if (isInstalled) "Bundled Offline ✓" else "Manual Import",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (isInstalled && !isDownloading && !isBundledOrManual) {
                TextButton(enabled = !anyDownloading, onClick = onDelete) {
                    Text(
                        "Delete",
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            OutlinedButton(enabled = !anyDownloading, onClick = onOpenRepo) {
                Text("Open Link", maxLines = 1, softWrap = false)
            }
        }
    }
}
