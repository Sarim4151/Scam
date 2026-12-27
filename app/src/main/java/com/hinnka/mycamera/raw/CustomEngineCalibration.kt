package com.hinnka.mycamera.raw

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Full calibratable parameter set for building a user-defined custom rendering engine.
 * Combines base tone engine, D65-neutral 3x3 CCM, WB offsets, tone curve, hue/sat,
 * highlight/shadow tint split, detail, noise, grain, and halation tuning.
 */
data class CustomEngineProfile(
    val id: String = "custom_default",
    val name: String = "My Custom Engine",
    val baseEngine: String = RawRenderingEngine.NeutralTone.name,
    // White point & CCM (row-major 3x3, neutral-normalized)
    val wbTempShift: Float = 0f,          // -1..1
    val wbTintShift: Float = 0f,          // -1..1
    val ccm: List<Float> = listOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f),
    // Tone curve & dynamic range
    val exposureEv: Float = 0f,           // -2..2
    val contrastPower: Float = 1.0f,      // 0.6..1.6
    val shoulderKnee: Float = 0.78f,      // 0.4..0.95
    val shadowLift: Float = 0f,           // 0..0.2
    val blackPointLift: Float = 0f,       // 0..0.05
    val highlightRolloff: Float = 0.45f,  // 0.1..1.2
    // Color & film balance
    val globalSaturation: Float = 1.0f,   // 0..1.8
    val skinSaturationScale: Float = 1.0f,// 0.5..1.4
    val highlightDesaturation: Float = 0.18f, // 0..0.8
    val coolShadowTint: Float = 0f,       // -0.2..0.2
    val warmHighlightTint: Float = 0f,    // -0.2..0.2
    // Detail & noise character
    val sharpenScale: Float = 1.0f,       // 0..2.0
    val denoiseLumaScale: Float = 1.0f,   // 0..2.0
    val denoiseChromaScale: Float = 1.0f, // 0..2.0
    val grainAmount: Float = 0f,          // 0..0.5
    val halationAmount: Float = 0f,       // 0..0.5
) {
    /** Evaluates this custom engine profile on a single linear RGB pixel `[0..∞)`. */
    fun evaluateLinearRgb(rIn: Float, gIn: Float, bIn: Float): FloatArray {
        val gain = 2.0.pow(exposureEv.coerceIn(-2f, 2f).toDouble()).toFloat()
        var r = (rIn * gain).coerceAtLeast(0f)
        var g = (gIn * gain).coerceAtLeast(0f)
        var b = (bIn * gain).coerceAtLeast(0f)

        // Apply calibrated 3x3 CCM
        if (ccm.size >= 9) {
            val mr = ccm[0] * r + ccm[1] * g + ccm[2] * b
            val mg = ccm[3] * r + ccm[4] * g + ccm[5] * b
            val mb = ccm[6] * r + ccm[7] * g + ccm[8] * b
            r = mr.coerceAtLeast(0f)
            g = mg.coerceAtLeast(0f)
            b = mb.coerceAtLeast(0f)
        }

        // WB shift
        val temp = wbTempShift.coerceIn(-1f, 1f) * 0.18f
        val tint = wbTintShift.coerceIn(-1f, 1f) * 0.12f
        r = (r * (1f + temp)).coerceAtLeast(0f)
        g = (g * (1f - tint)).coerceAtLeast(0f)
        b = (b * (1f - temp)).coerceAtLeast(0f)

        // Tone curve anchored at 0.18 middle gray
        val y = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceAtLeast(1e-5f)
        val powY = (0.18f * (y / 0.18f).pow(contrastPower.coerceIn(0.6f, 1.6f)))
        val lifted = powY + shadowLift.coerceIn(0f, 0.2f) * (1f - (powY / (powY + 0.25f)))
        val knee = shoulderKnee.coerceIn(0.4f, 0.95f)
        val outY = if (lifted <= knee) {
            lifted
        } else {
            val excess = lifted - knee
            knee + (1f - knee) * (excess / (excess + (1f - knee) * highlightRolloff.coerceIn(0.1f, 1.2f)))
        } + blackPointLift.coerceIn(0f, 0.05f)

        val scale = (outY / y).coerceIn(0f, 8f)
        r *= scale; g *= scale; b *= scale

        // Saturation + highlight desaturation
        val hiT = ((outY - 0.55f) / 0.45f).coerceIn(0f, 1f)
        val sat = (globalSaturation.coerceIn(0f, 1.8f) * (1f - highlightDesaturation.coerceIn(0f, 0.8f) * hiT))
            .coerceIn(0f, 2f)
        r = outY + (r - outY) * sat
        g = outY + (g - outY) * sat
        b = outY + (b - outY) * sat

        // Shadow / highlight tint split
        val shW = (1f - outY).coerceIn(0f, 1f) * coolShadowTint.coerceIn(-0.2f, 0.2f)
        val hiW = outY.coerceIn(0f, 1f) * warmHighlightTint.coerceIn(-0.2f, 0.2f)
        r = (r - shW * 0.5f + hiW).coerceIn(0f, 1f)
        g = (g + hiW * 0.35f).coerceIn(0f, 1f)
        b = (b + shW - hiW * 0.7f).coerceIn(0f, 1f)
        return floatArrayOf(r, g, b)
    }

    /** Generates a standard `.cube` 3D LUT string (`lutSize` 9..33) representing this custom engine. */
    fun buildCubeLutString(lutSize: Int = 17): String {
        val size = lutSize.coerceIn(9, 33)
        return buildString(size * size * size * 28) {
            appendLine("TITLE \"$name\"")
            appendLine("LUT_3D_SIZE $size")
            appendLine("DOMAIN_MIN 0.0 0.0 0.0")
            appendLine("DOMAIN_MAX 1.0 1.0 1.0")
            val maxIdx = (size - 1).toFloat()
            for (bi in 0 until size) {
                val b = (bi / maxIdx).toDouble().pow(2.2).toFloat()
                for (gi in 0 until size) {
                    val g = (gi / maxIdx).toDouble().pow(2.2).toFloat()
                    for (ri in 0 until size) {
                        val r = (ri / maxIdx).toDouble().pow(2.2).toFloat()
                        val lin = evaluateLinearRgb(r, g, b)
                        val sr = lin[0].coerceIn(0f, 1f).toDouble().pow(1.0 / 2.2)
                        val sg = lin[1].coerceIn(0f, 1f).toDouble().pow(1.0 / 2.2)
                        val sb = lin[2].coerceIn(0f, 1f).toDouble().pow(1.0 / 2.2)
                        appendLine(String.format(Locale.US, "%.6f %.6f %.6f", sr, sg, sb))
                    }
                }
            }
        }
    }

    fun toJson(): JSONObject {
        fun d(v: Float, fallback: Float, lo: Float, hi: Float): Double =
            (if (v.isFinite()) v else fallback).coerceIn(lo, hi).toDouble()
        return JSONObject().apply {
            put("id", id)
            put("name", name)
            put("baseEngine", baseEngine)
            put("wbTempShift", d(wbTempShift, 0f, -1f, 1f))
            put("wbTintShift", d(wbTintShift, 0f, -1f, 1f))
            put("ccm", JSONArray().apply { ccm.take(9).forEach { put(d(it, 0f, -4f, 4f)) } })
            put("exposureEv", d(exposureEv, 0f, -2f, 2f))
            put("contrastPower", d(contrastPower, 1f, 0.6f, 1.6f))
            put("shoulderKnee", d(shoulderKnee, 0.78f, 0.4f, 0.95f))
            put("shadowLift", d(shadowLift, 0f, 0f, 0.2f))
            put("blackPointLift", d(blackPointLift, 0f, 0f, 0.05f))
            put("highlightRolloff", d(highlightRolloff, 0.45f, 0.1f, 1.2f))
            put("globalSaturation", d(globalSaturation, 1f, 0f, 1.8f))
            put("skinSaturationScale", d(skinSaturationScale, 1f, 0.5f, 1.4f))
            put("highlightDesaturation", d(highlightDesaturation, 0.18f, 0f, 0.8f))
            put("coolShadowTint", d(coolShadowTint, 0f, -0.2f, 0.2f))
            put("warmHighlightTint", d(warmHighlightTint, 0f, -0.2f, 0.2f))
            put("sharpenScale", d(sharpenScale, 1f, 0f, 2f))
            put("denoiseLumaScale", d(denoiseLumaScale, 1f, 0f, 2f))
            put("denoiseChromaScale", d(denoiseChromaScale, 1f, 0f, 2f))
            put("grainAmount", d(grainAmount, 0f, 0f, 0.5f))
            put("halationAmount", d(halationAmount, 0f, 0f, 0.5f))
        }
    }

    companion object {
        fun fromJson(obj: JSONObject?): CustomEngineProfile? {
            if (obj == null) return null
            fun f(key: String, def: Float, lo: Float, hi: Float): Float =
                obj.optDouble(key, def.toDouble()).toFloat().takeIf { it.isFinite() }?.coerceIn(lo, hi) ?: def
            val ccmArr = obj.optJSONArray("ccm")
            val ccm = if (ccmArr != null && ccmArr.length() == 9) {
                List(9) { i -> ccmArr.optDouble(i, if (i % 4 == 0) 1.0 else 0.0).toFloat().takeIf { it.isFinite() } ?: if (i % 4 == 0) 1f else 0f }
            } else {
                listOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
            }
            return CustomEngineProfile(
                id = obj.optString("id", "custom_${System.currentTimeMillis()}").ifBlank { "custom_default" },
                name = obj.optString("name", "My Custom Engine").ifBlank { "My Custom Engine" },
                baseEngine = obj.optString("baseEngine", RawRenderingEngine.NeutralTone.name),
                wbTempShift = f("wbTempShift", 0f, -1f, 1f),
                wbTintShift = f("wbTintShift", 0f, -1f, 1f),
                ccm = ccm,
                exposureEv = f("exposureEv", 0f, -2f, 2f),
                contrastPower = f("contrastPower", 1f, 0.6f, 1.6f),
                shoulderKnee = f("shoulderKnee", 0.78f, 0.4f, 0.95f),
                shadowLift = f("shadowLift", 0f, 0f, 0.2f),
                blackPointLift = f("blackPointLift", 0f, 0f, 0.05f),
                highlightRolloff = f("highlightRolloff", 0.45f, 0.1f, 1.2f),
                globalSaturation = f("globalSaturation", 1f, 0f, 1.8f),
                skinSaturationScale = f("skinSaturationScale", 1f, 0.5f, 1.4f),
                highlightDesaturation = f("highlightDesaturation", 0.18f, 0f, 0.8f),
                coolShadowTint = f("coolShadowTint", 0f, -0.2f, 0.2f),
                warmHighlightTint = f("warmHighlightTint", 0f, -0.2f, 0.2f),
                sharpenScale = f("sharpenScale", 1f, 0f, 2f),
                denoiseLumaScale = f("denoiseLumaScale", 1f, 0f, 2f),
                denoiseChromaScale = f("denoiseChromaScale", 1f, 0f, 2f),
                grainAmount = f("grainAmount", 0f, 0f, 0.5f),
                halationAmount = f("halationAmount", 0f, 0f, 0.5f),
            )
        }
    }
}

object CustomEngineStore {
    private const val FILE_NAME = "custom_engines.json"
    private val _profiles = MutableStateFlow<List<CustomEngineProfile>>(listOf(CustomEngineProfile()))
    val profiles: StateFlow<List<CustomEngineProfile>> = _profiles.asStateFlow()

    private val _activeProfile = MutableStateFlow(CustomEngineProfile())
    val activeProfile: StateFlow<CustomEngineProfile> = _activeProfile.asStateFlow()

    @Volatile private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val file = File(context.applicationContext.filesDir, FILE_NAME)
            if (file.isFile) {
                runCatching {
                    val obj = JSONObject(file.readText(Charsets.UTF_8))
                    val arr = obj.optJSONArray("profiles")
                    val list = if (arr != null) {
                        (0 until arr.length()).mapNotNull { CustomEngineProfile.fromJson(arr.optJSONObject(it)) }
                    } else emptyList()
                    if (list.isNotEmpty()) {
                        _profiles.value = list
                        val activeId = obj.optString("activeId")
                        _activeProfile.value = list.firstOrNull { it.id == activeId } ?: list.first()
                    }
                }
            }
            loaded = true
        }
    }

    fun updateActive(context: Context, transform: (CustomEngineProfile) -> CustomEngineProfile) {
        ensureLoaded(context)
        val updated = transform(_activeProfile.value)
        _activeProfile.value = updated
        val existing = _profiles.value
        _profiles.value = if (existing.any { it.id == updated.id }) {
            existing.map { if (it.id == updated.id) updated else it }
        } else {
            existing + updated
        }
        persist(context)
    }

    fun selectProfile(context: Context, id: String) {
        ensureLoaded(context)
        _profiles.value.firstOrNull { it.id == id }?.let {
            _activeProfile.value = it
            persist(context)
        }
    }

    fun createNewProfile(context: Context, name: String) {
        ensureLoaded(context)
        val next = _activeProfile.value.copy(
            id = "custom_${System.currentTimeMillis()}",
            name = name.trim().ifBlank { "Custom ${_profiles.value.size + 1}" },
        )
        _profiles.value = _profiles.value + next
        _activeProfile.value = next
        persist(context)
    }

    fun deleteActiveProfile(context: Context) {
        ensureLoaded(context)
        if (_profiles.value.size <= 1) return
        val curId = _activeProfile.value.id
        val rem = _profiles.value.filterNot { it.id == curId }
        _profiles.value = rem
        _activeProfile.value = rem.first()
        persist(context)
    }

    fun persist(context: Context) {
        runCatching {
            val file = File(context.applicationContext.filesDir, FILE_NAME)
            val tmp = File(file.parentFile, "$FILE_NAME.tmp")
            val json = JSONObject()
                .put("activeId", _activeProfile.value.id)
                .put("profiles", JSONArray().apply { _profiles.value.forEach { put(it.toJson()) } })
                .toString()
            tmp.writeText(json, Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(json, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }
}
