package com.hinnka.mycamera.gallery

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Non-destructive Named Edit Versions store for Gallery editing
 * (inspired by Dinesh 1.30.0 `NamedEditVersion` / `EditVersionSnapshot`).
 */
object NamedEditVersionStore {
    private const val PREFS = "scam_named_edit_versions"

    data class VersionSnapshot(
        val id: String,
        val name: String,
        val timestampMs: Long,
        val lutId: String?,
        val paramsJson: String,
    )

    @Synchronized
    fun list(context: Context, photoId: String): List<VersionSnapshot> = runCatching {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(photoId, null) ?: return@runCatching emptyList()
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    VersionSnapshot(
                        id = o.optString("id"),
                        name = o.optString("name", "Version ${i + 1}"),
                        timestampMs = o.optLong("timestampMs", 0L),
                        lutId = o.optString("lutId").takeIf { it.isNotBlank() },
                        paramsJson = o.optString("paramsJson", "{}"),
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    @Synchronized
    fun save(context: Context, photoId: String, snapshot: VersionSnapshot) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(photoId, null)
        val current = if (raw.isNullOrBlank()) emptyList() else runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        VersionSnapshot(
                            id = o.optString("id"),
                            name = o.optString("name", "Version ${i + 1}"),
                            timestampMs = o.optLong("timestampMs", 0L),
                            lutId = o.optString("lutId").takeIf { it.isNotBlank() },
                            paramsJson = o.optString("paramsJson", "{}"),
                        )
                    )
                }
            }
        }.getOrElse { return }
        val updated = (current.filterNot { it.id == snapshot.id } + snapshot).takeLast(12)
        val arr = JSONArray()
        updated.forEach { v ->
            arr.put(
                JSONObject().apply {
                    put("id", v.id)
                    put("name", v.name)
                    put("timestampMs", v.timestampMs)
                    put("lutId", v.lutId ?: "")
                    put("paramsJson", v.paramsJson)
                }
            )
        }
        prefs.edit().putString(photoId, arr.toString()).apply()
    }

    private fun backupDir(context: Context, photoId: String): File {
        val safeId = photoId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(context.applicationContext.filesDir, "edit_versions/$safeId")
    }

    fun backupFile(context: Context, photoId: String, versionId: String): File {
        val safeVer = versionId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(backupDir(context, photoId), "$safeVer.jpg")
    }

    @Synchronized
    fun hasBackup(context: Context, photoId: String, versionId: String): Boolean {
        val f = backupFile(context, photoId, versionId)
        return f.isFile && f.length() > 1024L
    }

    @Synchronized
    fun saveBackup(context: Context, photoId: String, versionId: String, sourceFile: File): Boolean = runCatching {
        if (!sourceFile.isFile || sourceFile.length() <= 1024L) return@runCatching false
        val dir = backupDir(context, photoId).apply { mkdirs() }
        val dest = backupFile(context, photoId, versionId)
        val tmp = File(dir, "${dest.name}.tmp")
        sourceFile.copyTo(tmp, overwrite = true)
        val ok = tmp.length() > 1024L && tmp.renameTo(dest)
        if (!ok) tmp.delete()
        ok
    }.getOrDefault(false)

    @Synchronized
    fun restoreBackup(context: Context, photoId: String, versionId: String, targetFile: File): Boolean = runCatching {
        val src = backupFile(context, photoId, versionId)
        if (!src.isFile || src.length() <= 1024L) return@runCatching false
        val tmp = File(targetFile.parentFile, "${targetFile.name}.restore.tmp")
        src.copyTo(tmp, overwrite = true)
        val ok = tmp.length() > 1024L && tmp.renameTo(targetFile)
        if (!ok) tmp.delete()
        ok
    }.getOrDefault(false)

    @Synchronized
    fun delete(context: Context, photoId: String, versionId: String) {
        runCatching { backupFile(context, photoId, versionId).delete() }
        val remaining = list(context, photoId).filterNot { it.id == versionId }
        val arr = JSONArray()
        remaining.forEach { v ->
            arr.put(
                JSONObject().apply {
                    put("id", v.id)
                    put("name", v.name)
                    put("timestampMs", v.timestampMs)
                    put("lutId", v.lutId ?: "")
                    put("paramsJson", v.paramsJson)
                }
            )
        }
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(photoId, arr.toString())
            .apply()
    }
}
