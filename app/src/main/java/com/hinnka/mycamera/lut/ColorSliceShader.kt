package com.hinnka.mycamera.lut

import android.opengl.GLES30
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.abs

/**
 * Live 6-vector Oklab ColorSlice + Subtractive Film Density for GLES ES 3.00 viewfinder & capture.
 * Uses a single early-out branch (`uCsEnabled < 0.5`) so it has zero cost when inactive.
 */
enum class LiveColorSliceVector(val index: Int, val label: String, val centerRad: Float, val halfWidthRad: Float) {
    RED(0, "Red", 0.45f, 0.50f),
    SKIN(1, "Skin", 0.92f, 0.45f),
    YELLOW(2, "Yellow", 1.65f, 0.50f),
    GREEN(3, "Green", 2.48f, 0.58f),
    CYAN(4, "Cyan", -2.55f, 0.55f),
    BLUE(5, "Blue", -1.65f, 0.58f),
}

data class LiveSliceVec(
    val hueShift: Float = 0f, // -0.35..+0.35 rad
    val sat: Float = 0f,      // -0.80..+0.80
    val density: Float = 0f,  // -0.50..+0.80 (positive deepens like film dye)
)

data class LiveColorSliceParams(
    val enabled: Boolean = false,
    val panelOpen: Boolean = false,
    val subtractiveDensity: Float = 0f, // 0..1 global film density pull on Oklab L
    val skinProtect: Float = 0.7f,
    val vectors: List<LiveSliceVec> = List(6) { LiveSliceVec() },
) {
    val isActive: Boolean
        get() = enabled && (
            subtractiveDensity > 0.005f ||
                vectors.any { abs(it.hueShift) > 0.003f || abs(it.sat) > 0.005f || abs(it.density) > 0.005f }
            )

    fun withVector(vec: LiveColorSliceVector, value: LiveSliceVec): LiveColorSliceParams {
        val next = vectors.toMutableList()
        next[vec.index] = value
        return copy(enabled = true, vectors = next)
    }
}

object ColorSliceStore {
    private val _state = MutableStateFlow(LiveColorSliceParams())
    val state: StateFlow<LiveColorSliceParams> = _state.asStateFlow()

    fun update(transform: (LiveColorSliceParams) -> LiveColorSliceParams) {
        _state.update(transform)
    }

    fun reset() {
        _state.update { LiveColorSliceParams(panelOpen = it.panelOpen) }
    }
}

object ColorSliceShader {
    val GLSL_UNIFORMS = """
        uniform float uCsEnabled;
        uniform float uCsDensity;
        uniform float uCsSkinProtect;
        uniform vec3 uCsVec0;
        uniform vec3 uCsVec1;
        uniform vec3 uCsVec2;
        uniform vec3 uCsVec3;
        uniform vec3 uCsVec4;
        uniform vec3 uCsVec5;
    """.trimIndent()

    val GLSL_FUNCTIONS = """
        float csWrapHueDiff(float a, float b) {
            float d = a - b;
            if (d > 3.14159265) d -= 6.28318530;
            if (d < -3.14159265) d += 6.28318530;
            return d;
        }
        vec3 applyColorSliceLinear(vec3 linearRgb) {
            if (uCsEnabled < 0.5) return linearRgb;
            vec3 c = max(linearRgb, vec3(0.0));
            float lLin = 0.41216561 * c.r + 0.53627521 * c.g + 0.05145757 * c.b;
            float mLin = 0.21185911 * c.r + 0.68071896 * c.g + 0.10740658 * c.b;
            float sLin = 0.08830979 * c.r + 0.28184787 * c.g + 0.63026136 * c.b;
            float lp = pow(max(lLin, 1e-6), 0.33333333);
            float mp = pow(max(mLin, 1e-6), 0.33333333);
            float sp = pow(max(sLin, 1e-6), 0.33333333);
            float oL = 0.21045426 * lp + 0.79361779 * mp - 0.00407205 * sp;
            float oa = 1.97799850 * lp - 2.42859221 * mp + 0.45059371 * sp;
            float ob = 0.02590404 * lp + 0.78277177 * mp - 0.80867577 * sp;
            float chroma = sqrt(max(oa * oa + ob * ob, 0.0));
            float hue = (chroma > 1e-5) ? atan(ob, oa) : 0.0;

            float skinW = 1.0 - smoothstep(0.18, 0.55, abs(csWrapHueDiff(hue, 0.92)));
            oL -= chroma * uCsDensity * 0.14 * (1.0 - uCsSkinProtect * 0.35 * skinW);

            float w0 = 1.0 - smoothstep(0.0, 0.50, abs(csWrapHueDiff(hue,  0.45)));
            float w1 = 1.0 - smoothstep(0.0, 0.45, abs(csWrapHueDiff(hue,  0.92)));
            float w2 = 1.0 - smoothstep(0.0, 0.50, abs(csWrapHueDiff(hue,  1.65)));
            float w3 = 1.0 - smoothstep(0.0, 0.58, abs(csWrapHueDiff(hue,  2.48)));
            float w4 = 1.0 - smoothstep(0.0, 0.55, abs(csWrapHueDiff(hue, -2.55)));
            float w5 = 1.0 - smoothstep(0.0, 0.58, abs(csWrapHueDiff(hue, -1.65)));

            float dH = uCsVec0.x * w0 + uCsVec1.x * w1 + uCsVec2.x * w2 + uCsVec3.x * w3 + uCsVec4.x * w4 + uCsVec5.x * w5;
            float dS = uCsVec0.y * w0 + uCsVec1.y * w1 + uCsVec2.y * w2 + uCsVec3.y * w3 + uCsVec4.y * w4 + uCsVec5.y * w5;
            float dD = uCsVec0.z * w0 + uCsVec1.z * w1 + uCsVec2.z * w2 + uCsVec3.z * w3 + uCsVec4.z * w4 + uCsVec5.z * w5;

            hue += dH;
            chroma *= max(1.0 + dS, 0.0);
            oL = max(oL - chroma * dD * 0.16, 0.0);

            float na = chroma * cos(hue);
            float nb = chroma * sin(hue);
            float l3 = oL + 0.39633778 * na + 0.21580376 * nb;
            float m3 = oL - 0.10556135 * na - 0.06385417 * nb;
            float s3 = oL - 0.08948418 * na - 1.29148555 * nb;
            float lF = l3 * l3 * l3;
            float mF = m3 * m3 * m3;
            float sF = s3 * s3 * s3;
            return max(vec3(
                 4.07674166 * lF - 3.30771159 * mF + 0.23096993 * sF,
                -1.26843800 * lF + 2.60975740 * mF - 0.34131940 * sF,
                -0.00419609 * lF - 0.70341861 * mF + 1.70761470 * sF
            ), vec3(0.0));
        }
    """.trimIndent()

    fun bind(program: Int, p: LiveColorSliceParams) {
        GLES30.glUniform1f(GlUniformCache.loc(program, "uCsEnabled"), if (p.isActive) 1f else 0f)
        GLES30.glUniform1f(GlUniformCache.loc(program, "uCsDensity"), p.subtractiveDensity.coerceIn(0f, 1f))
        GLES30.glUniform1f(GlUniformCache.loc(program, "uCsSkinProtect"), p.skinProtect.coerceIn(0f, 1f))
        for (i in 0 until 6) {
            val v = p.vectors.getOrNull(i) ?: LiveSliceVec()
            GLES30.glUniform3f(
                GlUniformCache.loc(program, "uCsVec$i"),
                v.hueShift.coerceIn(-0.35f, 0.35f),
                v.sat.coerceIn(-0.8f, 0.8f),
                v.density.coerceIn(-0.5f, 0.8f),
            )
        }
    }
}
