package com.hinnka.mycamera.camera

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Registry for user-configured device-specific Camera2 VendorTag overrides
 * (e.g., MediaTek / Qualcomm EIS, HDR, ZSL, and SAT keys).
 */
object CustomVendorKeyRegistry {
    private const val PREFS = "scam_custom_vendor_keys"
    private const val KEY_JSON = "keys"

    data class VendorKeyEntry(
        val keyName: String,
        val valueType: String = "INT", // INT | BYTE | BOOL | STRING
        val value: String,
        val enabled: Boolean = true,
    )

    fun load(context: Context): List<VendorKeyEntry> = runCatching {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_JSON, null) ?: return@runCatching emptyList()
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("keyName").takeIf { it.isNotBlank() } ?: continue
                add(
                    VendorKeyEntry(
                        keyName = name,
                        valueType = o.optString("valueType", "INT"),
                        value = o.optString("value", "0"),
                        enabled = o.optBoolean("enabled", true),
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    fun save(context: Context, entries: List<VendorKeyEntry>) {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("keyName", e.keyName)
                    put("valueType", e.valueType)
                    put("value", e.value)
                    put("enabled", e.enabled)
                }
            )
        }
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_JSON, arr.toString())
            .apply()
    }
}
