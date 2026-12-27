package com.hinnka.mycamera.ui.gallery

import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.gallery.LocalAdjustment
import com.hinnka.mycamera.gallery.LocalAdjustmentHistory
import com.hinnka.mycamera.gallery.LocalAdjustmentProject
import com.hinnka.mycamera.gallery.LocalMaskComponent
import com.hinnka.mycamera.gallery.LocalMaskKind
import java.io.File

/**
 * Persistent store + Compose dialog for Lightroom-style Local Adjustment masks with undo/redo.
 */
object LocalAdjustmentStore {
    private fun fileFor(context: Context, photoId: String): File {
        val dir = File(context.filesDir, "local_masks").apply { mkdirs() }
        val safe = photoId.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(dir, "$safe.json")
    }

    fun load(context: Context, photoId: String): LocalAdjustmentProject {
        val f = fileFor(context, photoId)
        if (!f.isFile) return LocalAdjustmentProject()
        return LocalAdjustmentProject.fromJsonString(runCatching { f.readText(Charsets.UTF_8) }.getOrNull())
    }

    fun save(context: Context, photoId: String, project: LocalAdjustmentProject) {
        runCatching { fileFor(context, photoId).writeText(project.toJsonString(), Charsets.UTF_8) }
    }
}

@Composable
fun GalleryLocalMaskDialog(
    context: Context,
    photoId: String,
    onApplyProject: (LocalAdjustmentProject) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val history = remember(photoId) { LocalAdjustmentHistory(LocalAdjustmentStore.load(context, photoId)) }
    var project by remember(photoId) { mutableStateOf(history.current) }
    var selectedId by remember(photoId) { mutableStateOf(project.adjustments.firstOrNull()?.id) }

    fun updateProject(next: LocalAdjustmentProject) {
        history.commit(next)
        project = next
        LocalAdjustmentStore.save(context, photoId, next)
        onApplyProject(next)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF16161A),
        titleContentColor = Color.White,
        textContentColor = Color(0xFFE4E4E7),
        title = { Text("Local Adjustment Masks") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LocalMaskKind.entries.forEach { kind ->
                        Button(
                            onClick = {
                                val nextAdj = LocalAdjustment(
                                    name = "${kind.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }} ${project.adjustments.size + 1}",
                                    components = listOf(LocalMaskComponent(kind = kind)),
                                )
                                updateProject(project.copy(adjustments = project.adjustments + nextAdj))
                                selectedId = nextAdj.id
                            },
                        ) {
                            Text("+ ${kind.name.substringBefore('_')}", fontSize = 11.sp)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        enabled = history.canUndo,
                        onClick = {
                            project = history.undo()
                            LocalAdjustmentStore.save(context, photoId, project)
                            onApplyProject(project)
                        },
                    ) { Text("Undo") }
                    TextButton(
                        enabled = history.canRedo,
                        onClick = {
                            project = history.redo()
                            LocalAdjustmentStore.save(context, photoId, project)
                            onApplyProject(project)
                        },
                    ) { Text("Redo") }
                }
                if (project.adjustments.isEmpty()) {
                    Text("Add a mask above (Brush, Radial, Linear, Luminance, or Subject).", fontSize = 12.sp, color = Color(0xFFA1A1AA))
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 200.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(project.adjustments, key = { it.id }) { adj ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FilterChip(
                                    selected = adj.id == selectedId,
                                    onClick = { selectedId = adj.id },
                                    label = { Text(adj.name, fontSize = 12.sp) },
                                )
                                TextButton(
                                    onClick = {
                                        val rem = project.adjustments.filterNot { it.id == adj.id }
                                        updateProject(project.copy(adjustments = rem))
                                        if (selectedId == adj.id) selectedId = rem.firstOrNull()?.id
                                    },
                                ) { Text("Del", color = Color(0xFFEF4444)) }
                            }
                        }
                    }
                    project.adjustments.firstOrNull { it.id == selectedId }?.let { active ->
                        Text("Exposure: ${"%.2f".format(active.exposureEv)} EV", fontSize = 12.sp)
                        Slider(
                            value = active.exposureEv,
                            onValueChange = { ev ->
                                project = project.copy(
                                    adjustments = project.adjustments.map {
                                        if (it.id == active.id) it.copy(exposureEv = ev) else it
                                    },
                                )
                            },
                            onValueChangeFinished = { updateProject(project) },
                            valueRange = -2f..2f,
                        )
                        Text("Contrast: ${"%.2f".format(active.contrast)}", fontSize = 12.sp)
                        Slider(
                            value = active.contrast,
                            onValueChange = { c ->
                                project = project.copy(
                                    adjustments = project.adjustments.map {
                                        if (it.id == active.id) it.copy(contrast = c) else it
                                    },
                                )
                            },
                            onValueChangeFinished = { updateProject(project) },
                            valueRange = -1f..1f,
                        )
                        Text("Saturation: ${"%.2f".format(active.saturation)}", fontSize = 12.sp)
                        Slider(
                            value = active.saturation,
                            onValueChange = { s ->
                                project = project.copy(
                                    adjustments = project.adjustments.map {
                                        if (it.id == active.id) it.copy(saturation = s) else it
                                    },
                                )
                            },
                            onValueChangeFinished = { updateProject(project) },
                            valueRange = -1f..1f,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onApplyProject(project)
                onDismiss()
            }) { Text("Done") }
        },
    )
}
