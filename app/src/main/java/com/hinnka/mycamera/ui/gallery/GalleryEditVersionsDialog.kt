package com.hinnka.mycamera.ui.gallery

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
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
import com.hinnka.mycamera.gallery.EditVersionIndex
import com.hinnka.mycamera.gallery.NamedEditVersion
import java.io.File

/**
 * Simple persistent store + Compose dialog for Named Edit Versions (A/B snapshots per photo).
 */
object EditVersionStore {
    private fun fileFor(context: Context, photoId: String): File {
        val dir = File(context.filesDir, "edit_versions").apply { mkdirs() }
        val safe = photoId.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(dir, "$safe.json")
    }

    fun load(context: Context, photoId: String): EditVersionIndex {
        val f = fileFor(context, photoId)
        if (!f.isFile) return EditVersionIndex()
        return EditVersionIndex.fromJsonString(runCatching { f.readText(Charsets.UTF_8) }.getOrNull())
    }

    fun save(context: Context, photoId: String, index: EditVersionIndex) {
        runCatching { fileFor(context, photoId).writeText(index.toJsonString(), Charsets.UTF_8) }
    }
}

@Composable
fun GalleryEditVersionsDialog(
    context: Context,
    photoId: String,
    currentSnapshotJson: () -> String,
    onApplyVersion: (NamedEditVersion) -> Unit,
    onDismiss: () -> Unit,
) {
    var index by remember(photoId) { mutableStateOf(EditVersionStore.load(context, photoId)) }
    var newName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF16161A),
        titleContentColor = Color.White,
        textContentColor = Color(0xFFE4E4E7),
        title = { Text("Saved Edit Versions") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        placeholder = { Text("Version name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            val updated = index.addVersion(newName, currentSnapshotJson())
                            index = updated
                            EditVersionStore.save(context, photoId, updated)
                            newName = ""
                        },
                    ) {
                        Text("Save")
                    }
                }
                if (index.versions.isEmpty()) {
                    Text(
                        "No saved versions yet. Save a snapshot above to compare looks non-destructively.",
                        fontSize = 12.sp,
                        color = Color(0xFFA1A1AA),
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(index.versions, key = { it.id }) { ver ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(ver.name, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                TextButton(onClick = { onApplyVersion(ver) }) {
                                    Text("Load")
                                }
                                TextButton(
                                    onClick = {
                                        val updated = index.deleteVersion(ver.id)
                                        index = updated
                                        EditVersionStore.save(context, photoId, updated)
                                    },
                                ) {
                                    Text("Del", color = Color(0xFFEF4444))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
