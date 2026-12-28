package com.hinnka.mycamera.camera

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistent store for user-created reusable Custom Modes (name + rendering engine + EV bias).
 */
object CustomModesStore {
    private const val PREFS_NAME = "scam_custom_modes_store"
    private const val KEY_JSON = "modes_json"

    data class CustomModeEntry(
        val id: String,
        val name: String,
        val engineName: String,
        val evBiasTenths: Int = 0,
    )

    private val _modes = MutableStateFlow<List<CustomModeEntry>>(emptyList())
    val modes: StateFlow<List<CustomModeEntry>> = _modes.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val raw = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_JSON, "[]")
                .orEmpty()
            val list = runCatching {
                val arr = JSONArray(raw)
                List(arr.length()) { i ->
                    val o = arr.getJSONObject(i)
                    CustomModeEntry(
                        id = o.getString("id"),
                        name = o.getString("name"),
                        engineName = o.optString("engineName", "Standard"),
                        evBiasTenths = o.optInt("evBiasTenths", 0),
                    )
                }
            }.getOrDefault(emptyList())
            _modes.value = list
            loaded = true
        }
    }

    fun saveMode(context: Context, name: String, engineName: String, evBiasTenths: Int = 0) {
        ensureLoaded(context)
        val trimmed = name.trim().ifEmpty { "My Mode" }
        synchronized(this) {
            val entry = CustomModeEntry(
                id = "custom_${java.util.UUID.randomUUID()}",
                name = trimmed,
                engineName = engineName,
                evBiasTenths = evBiasTenths,
            )
            val updated = listOf(entry) + _modes.value.filterNot { it.name.equals(trimmed, ignoreCase = true) }
            _modes.value = updated
            persist(context, updated)
        }
    }

    fun deleteMode(context: Context, id: String) {
        ensureLoaded(context)
        synchronized(this) {
            val updated = _modes.value.filterNot { it.id == id }
            _modes.value = updated
            persist(context, updated)
        }
    }

    fun exportAllJson(): String {
        val arr = JSONArray()
        _modes.value.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("name", m.name)
                    put("engineName", m.engineName)
                    put("evBiasTenths", m.evBiasTenths)
                },
            )
        }
        return arr.toString(2)
    }

    fun importJson(context: Context, rawJson: String): Int {
        ensureLoaded(context)
        return runCatching {
            val arr = JSONArray(rawJson.trim())
            val parsed = ArrayList<CustomModeEntry>()
            val seen = HashSet<String>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name", "").trim()
                if (name.isEmpty()) continue
                val key = name.lowercase()
                if (!seen.add(key)) continue
                parsed.add(
                    CustomModeEntry(
                        id = "custom_${java.util.UUID.randomUUID()}",
                        name = name,
                        engineName = o.optString("engineName", "Standard"),
                        evBiasTenths = o.optInt("evBiasTenths", 0),
                    ),
                )
            }
            if (parsed.isEmpty()) return@runCatching 0
            synchronized(this) {
                val importedKeys = parsed.map { it.name.lowercase() }.toSet()
                val updated = parsed + _modes.value.filterNot { it.name.lowercase() in importedKeys }
                _modes.value = updated
                persist(context, updated)
            }
            parsed.size
        }.getOrDefault(0)
    }

    private fun persist(context: Context, list: List<CustomModeEntry>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { m ->
                arr.put(
                    JSONObject().apply {
                        put("id", m.id)
                        put("name", m.name)
                        put("engineName", m.engineName)
                        put("evBiasTenths", m.evBiasTenths)
                    },
                )
            }
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_JSON, arr.toString())
                .apply()
        }
    }
}
