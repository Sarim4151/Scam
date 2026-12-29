package com.hinnka.mycamera.gallery

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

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

    @Synchronized
    fun delete(context: Context, photoId: String, versionId: String) {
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
