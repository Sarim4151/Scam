package com.hinnka.mycamera.gallery

import org.json.JSONArray
import org.json.JSONObject

/**
 * RapidRAW-inspired immutable non-destructive edit-operation stack with undo/redo
 * and NaN-safe JSON serialization for repeatable preview-before-export replay.
 */
enum class EditOpKind {
    EXPOSURE,
    CONTRAST,
    DUAL_LIGHT_WB,
    WAVELET_SHARPEN,
    LOG_LUT_BRIDGE,
    COLOR_MATCH,
    LOCAL_MASK,
    XMP_PRESET,
}

data class EditOp(
    val kind: EditOpKind,
    val strength: Float = 1f,
    val label: String = "",
    val enabled: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("kind", kind.name)
        put("strength", (if (strength.isFinite()) strength else 1f).coerceIn(-2f, 2f).toDouble())
        put("label", label)
        put("enabled", enabled)
    }

    companion object {
        fun fromJson(obj: JSONObject?): EditOp? {
            if (obj == null) return null
            val kind = runCatching { EditOpKind.valueOf(obj.optString("kind")) }.getOrNull() ?: return null
            val s = obj.optDouble("strength", 1.0).toFloat().takeIf { it.isFinite() }?.coerceIn(-2f, 2f) ?: 1f
            return EditOp(
                kind = kind,
                strength = s,
                label = obj.optString("label", ""),
                enabled = obj.optBoolean("enabled", true),
            )
        }
    }
}

class NonDestructiveEditStack(initial: List<EditOp> = emptyList()) {
    private val undoStack = ArrayDeque<List<EditOp>>()
    private val redoStack = ArrayDeque<List<EditOp>>()
    var current: List<EditOp> = initial
        private set

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun push(op: EditOp) {
        undoStack.addLast(current)
        redoStack.clear()
        current = current + op
    }

    fun undo(): List<EditOp> {
        if (undoStack.isEmpty()) return current
        redoStack.addLast(current)
        current = undoStack.removeLast()
        return current
    }

    fun redo(): List<EditOp> {
        if (redoStack.isEmpty()) return current
        undoStack.addLast(current)
        current = redoStack.removeLast()
        return current
    }

    fun toJsonString(): String = JSONArray().apply {
        current.forEach { put(it.toJson()) }
    }.toString()

    companion object {
        fun fromJsonString(json: String?): NonDestructiveEditStack {
            if (json.isNullOrBlank()) return NonDestructiveEditStack()
            val ops = runCatching {
                val arr = JSONArray(json)
                (0 until arr.length()).mapNotNull { EditOp.fromJson(arr.optJSONObject(it)) }
            }.getOrDefault(emptyList())
            return NonDestructiveEditStack(ops)
        }
    }
}
