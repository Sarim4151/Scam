package com.hinnka.mycamera.gallery

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Named edit version snapshots for non-destructive A/B comparison in the Gallery editor.
 */
data class NamedEditVersion(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val snapshotJson: String,
    val note: String? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("createdAtMs", createdAtMs)
        put("snapshotJson", snapshotJson)
        if (!note.isNullOrBlank()) put("note", note)
    }

    companion object {
        fun fromJson(obj: JSONObject): NamedEditVersion = NamedEditVersion(
            id = obj.optString("id", UUID.randomUUID().toString()),
            name = obj.optString("name", "Version"),
            createdAtMs = obj.optLong("createdAtMs", 0L),
            snapshotJson = obj.optString("snapshotJson", "{}"),
            note = obj.optString("note").takeIf { it.isNotBlank() },
        )
    }
}

data class EditVersionIndex(
    val versions: List<NamedEditVersion> = emptyList(),
    val activeVersionId: String? = null,
) {
    fun addVersion(name: String, snapshotJson: String, note: String? = null): EditVersionIndex {
        val cleanName = name.trim().ifEmpty { "Version ${versions.size + 1}" }
        val entry = NamedEditVersion(name = cleanName, snapshotJson = snapshotJson, note = note)
        return copy(versions = versions + entry, activeVersionId = entry.id)
    }

    fun renameVersion(id: String, newName: String): EditVersionIndex {
        val clean = newName.trim().ifEmpty { return this }
        return copy(versions = versions.map { if (it.id == id) it.copy(name = clean) else it })
    }

    fun deleteVersion(id: String): EditVersionIndex {
        val remaining = versions.filterNot { it.id == id }
        val nextActive = if (activeVersionId == id) remaining.lastOrNull()?.id else activeVersionId
        return copy(versions = remaining, activeVersionId = nextActive)
    }

    fun toJsonString(): String = JSONObject().apply {
        put("versions", JSONArray().apply { versions.forEach { put(it.toJson()) } })
        if (activeVersionId != null) put("activeVersionId", activeVersionId)
    }.toString()

    companion object {
        fun fromJsonString(json: String?): EditVersionIndex {
            if (json.isNullOrBlank()) return EditVersionIndex()
            return runCatching {
                val obj = JSONObject(json)
                val arr = obj.optJSONArray("versions") ?: JSONArray()
                EditVersionIndex(
                    versions = (0 until arr.length()).mapNotNull { i ->
                        arr.optJSONObject(i)?.let { NamedEditVersion.fromJson(it) }
                    },
                    activeVersionId = obj.optString("activeVersionId").takeIf { it.isNotBlank() },
                )
            }.getOrDefault(EditVersionIndex())
        }
    }
}
