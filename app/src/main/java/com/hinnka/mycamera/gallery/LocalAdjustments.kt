package com.hinnka.mycamera.gallery

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Lightroom-style local adjustment masking models and undo/redo history.
 * Supports brush, linear gradient, radial gradient, and luminance-range constraints.
 */
enum class LocalMaskKind {
    BRUSH,
    LINEAR_GRADIENT,
    RADIAL_GRADIENT,
    LUMINANCE_RANGE,
    SUBJECT,
}

enum class LocalMaskOperation {
    ADD,
    SUBTRACT,
    INTERSECT,
}

enum class LocalCurveChannel {
    RGB,
    RED,
    GREEN,
    BLUE,
}

data class LocalCurvePoint(
    val x: Float,
    val y: Float,
) {
    fun toJson(): JSONObject = JSONObject().put("x", x.toDouble()).put("y", y.toDouble())

    companion object {
        fun fromJson(obj: JSONObject): LocalCurvePoint = LocalCurvePoint(
            x = obj.optDouble("x", 0.0).toFloat().takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f,
            y = obj.optDouble("y", 0.0).toFloat().takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f,
        )
    }
}

data class LocalToneCurves(
    val rgb: List<LocalCurvePoint> = emptyList(),
    val red: List<LocalCurvePoint> = emptyList(),
    val green: List<LocalCurvePoint> = emptyList(),
    val blue: List<LocalCurvePoint> = emptyList(),
) {
    fun pointsFor(channel: LocalCurveChannel): List<LocalCurvePoint> = when (channel) {
        LocalCurveChannel.RGB -> rgb
        LocalCurveChannel.RED -> red
        LocalCurveChannel.GREEN -> green
        LocalCurveChannel.BLUE -> blue
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("rgb", JSONArray().apply { rgb.forEach { put(it.toJson()) } })
        put("red", JSONArray().apply { red.forEach { put(it.toJson()) } })
        put("green", JSONArray().apply { green.forEach { put(it.toJson()) } })
        put("blue", JSONArray().apply { blue.forEach { put(it.toJson()) } })
    }

    companion object {
        private fun parseList(arr: JSONArray?): List<LocalCurvePoint> {
            if (arr == null) return emptyList()
            return (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { LocalCurvePoint.fromJson(it) } }
        }

        fun fromJson(obj: JSONObject?): LocalToneCurves {
            if (obj == null) return LocalToneCurves()
            return LocalToneCurves(
                rgb = parseList(obj.optJSONArray("rgb")),
                red = parseList(obj.optJSONArray("red")),
                green = parseList(obj.optJSONArray("green")),
                blue = parseList(obj.optJSONArray("blue")),
            )
        }
    }
}

data class LocalLuminanceConstraint(
    val low: Float = 0f,
    val high: Float = 1f,
    val feather: Float = 0.15f,
    val inverted: Boolean = false,
) {
    fun weightForLuma(luma: Float): Float {
        val v = luma.coerceIn(0f, 1f)
        val f = feather.coerceIn(0.01f, 0.5f)
        val lowWeight = ((v - (low - f)) / f).coerceIn(0f, 1f)
        val highWeight = (((high + f) - v) / f).coerceIn(0f, 1f)
        val w = (lowWeight * highWeight).coerceIn(0f, 1f)
        return if (inverted) 1f - w else w
    }

    fun toJson(): JSONObject = JSONObject()
        .put("low", low.toDouble())
        .put("high", high.toDouble())
        .put("feather", feather.toDouble())
        .put("inverted", inverted)

    companion object {
        fun fromJson(obj: JSONObject?): LocalLuminanceConstraint? {
            if (obj == null) return null
            return LocalLuminanceConstraint(
                low = obj.optDouble("low", 0.0).toFloat().coerceIn(0f, 1f),
                high = obj.optDouble("high", 1.0).toFloat().coerceIn(0f, 1f),
                feather = obj.optDouble("feather", 0.15).toFloat().coerceIn(0.01f, 0.5f),
                inverted = obj.optBoolean("inverted", false),
            )
        }
    }
}

data class LocalMaskPoint(
    val x: Float,
    val y: Float,
    val radius: Float = 0.08f,
    val pressure: Float = 1f,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("x", x.toDouble())
        .put("y", y.toDouble())
        .put("radius", radius.toDouble())
        .put("pressure", pressure.toDouble())

    companion object {
        fun fromJson(obj: JSONObject): LocalMaskPoint = LocalMaskPoint(
            x = obj.optDouble("x", 0.5).toFloat().coerceIn(0f, 1f),
            y = obj.optDouble("y", 0.5).toFloat().coerceIn(0f, 1f),
            radius = obj.optDouble("radius", 0.08).toFloat().coerceIn(0.005f, 1f),
            pressure = obj.optDouble("pressure", 1.0).toFloat().coerceIn(0f, 1f),
        )
    }
}

data class LocalMaskComponent(
    val id: String = UUID.randomUUID().toString(),
    val kind: LocalMaskKind,
    val operation: LocalMaskOperation = LocalMaskOperation.ADD,
    val points: List<LocalMaskPoint> = emptyList(),
    val feather: Float = 0.5f,
    val inverted: Boolean = false,
    val luminanceConstraint: LocalLuminanceConstraint? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("kind", kind.name)
        put("operation", operation.name)
        put("points", JSONArray().apply { points.forEach { put(it.toJson()) } })
        put("feather", feather.toDouble())
        put("inverted", inverted)
        luminanceConstraint?.let { put("luminanceConstraint", it.toJson()) }
    }

    companion object {
        fun fromJson(obj: JSONObject): LocalMaskComponent {
            val ptsArr = obj.optJSONArray("points")
            val pts = if (ptsArr != null) {
                List(ptsArr.length()) { LocalMaskPoint.fromJson(ptsArr.getJSONObject(it)) }
            } else {
                emptyList()
            }
            return LocalMaskComponent(
                id = obj.optString("id", UUID.randomUUID().toString()),
                kind = runCatching { LocalMaskKind.valueOf(obj.optString("kind")) }.getOrDefault(LocalMaskKind.BRUSH),
                operation = runCatching { LocalMaskOperation.valueOf(obj.optString("operation")) }.getOrDefault(LocalMaskOperation.ADD),
                points = pts,
                feather = obj.optDouble("feather", 0.5).toFloat().coerceIn(0f, 1f),
                inverted = obj.optBoolean("inverted", false),
                luminanceConstraint = LocalLuminanceConstraint.fromJson(obj.optJSONObject("luminanceConstraint")),
            )
        }
    }
}

data class LocalAdjustment(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Mask",
    val enabled: Boolean = true,
    val components: List<LocalMaskComponent> = emptyList(),
    val exposureEv: Float = 0f,
    val contrast: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val saturation: Float = 0f,
    val clarity: Float = 0f,
    val dehaze: Float = 0f,
    val toneCurves: LocalToneCurves = LocalToneCurves(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("enabled", enabled)
        put("components", JSONArray().apply { components.forEach { put(it.toJson()) } })
        put("exposureEv", exposureEv.toDouble())
        put("contrast", contrast.toDouble())
        put("highlights", highlights.toDouble())
        put("shadows", shadows.toDouble())
        put("temperature", temperature.toDouble())
        put("tint", tint.toDouble())
        put("saturation", saturation.toDouble())
        put("clarity", clarity.toDouble())
        put("dehaze", dehaze.toDouble())
        put("toneCurves", toneCurves.toJson())
    }

    companion object {
        fun fromJson(obj: JSONObject): LocalAdjustment {
            val compsArr = obj.optJSONArray("components")
            val comps = if (compsArr != null) {
                List(compsArr.length()) { LocalMaskComponent.fromJson(compsArr.getJSONObject(it)) }
            } else {
                emptyList()
            }
            return LocalAdjustment(
                id = obj.optString("id", UUID.randomUUID().toString()),
                name = obj.optString("name", "Mask"),
                enabled = obj.optBoolean("enabled", true),
                components = comps,
                exposureEv = obj.optDouble("exposureEv", 0.0).toFloat(),
                contrast = obj.optDouble("contrast", 0.0).toFloat(),
                highlights = obj.optDouble("highlights", 0.0).toFloat(),
                shadows = obj.optDouble("shadows", 0.0).toFloat(),
                temperature = obj.optDouble("temperature", 0.0).toFloat(),
                tint = obj.optDouble("tint", 0.0).toFloat(),
                saturation = obj.optDouble("saturation", 0.0).toFloat(),
                clarity = obj.optDouble("clarity", 0.0).toFloat(),
                dehaze = obj.optDouble("dehaze", 0.0).toFloat(),
                toneCurves = LocalToneCurves.fromJson(obj.optJSONObject("toneCurves")),
            )
        }
    }
}

data class LocalAdjustmentProject(
    val adjustments: List<LocalAdjustment> = emptyList(),
) {
    fun toJsonString(): String = JSONObject().apply {
        put("adjustments", JSONArray().apply { adjustments.forEach { put(it.toJson()) } })
    }.toString()

    companion object {
        fun fromJsonString(json: String?): LocalAdjustmentProject {
            if (json.isNullOrBlank()) return LocalAdjustmentProject()
            return runCatching {
                val arr = JSONObject(json).optJSONArray("adjustments") ?: return LocalAdjustmentProject()
                LocalAdjustmentProject(
                    adjustments = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { LocalAdjustment.fromJson(it) } },
                )
            }.getOrDefault(LocalAdjustmentProject())
        }
    }
}

class LocalAdjustmentHistory(initial: LocalAdjustmentProject = LocalAdjustmentProject()) {
    private val undoStack = ArrayDeque<LocalAdjustmentProject>()
    private val redoStack = ArrayDeque<LocalAdjustmentProject>()
    var current: LocalAdjustmentProject = initial
        private set

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun commit(next: LocalAdjustmentProject) {
        if (next == current) return
        undoStack.addLast(current)
        while (undoStack.size > MAX_HISTORY) undoStack.removeFirst()
        redoStack.clear()
        current = next
    }

    fun undo(): LocalAdjustmentProject {
        if (undoStack.isEmpty()) return current
        redoStack.addLast(current)
        current = undoStack.removeLast()
        return current
    }

    fun redo(): LocalAdjustmentProject {
        if (redoStack.isEmpty()) return current
        undoStack.addLast(current)
        current = redoStack.removeLast()
        return current
    }

    companion object {
        private const val MAX_HISTORY = 32
    }
}
