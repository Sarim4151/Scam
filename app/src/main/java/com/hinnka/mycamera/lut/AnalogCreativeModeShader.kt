package com.hinnka.mycamera.lut

import android.opengl.GLES30
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Mutually-exclusive native GLES ES 3.00 Analog & Creative Film Modes.
 * Completely independent from Standard/Pro/Portrait/Night/Video engines:
 * when `mode == OFF`, a single early-out branch yields zero GPU cost.
 */
enum class AnalogCreativeMode(val id: Int, val label: String, val subtitle: String) {
    OFF(0, "Off", "No analog overlay"),
    SPEKTRA_DIR(1, "Spectral Film", "DIR couplers + multi-layer density grain"),
    FILM_OVERSCAN(2, "Film Rebate", "Overscan border + warm edge light leak"),
    CCD_DIGICAM(3, "CCD 2003", "8×8 chroma bleed + dual green vignette"),
    COLOR_BLOOM(4, "Dream Bloom", "Colorized highlight bloom + glass ghost"),
    INSTANT_PAPER(5, "Instant Paper", "Paper fibers, micro-dust & soft fade"),
    MOVIE_SPROCKET(6, "35mm Strip", "Rounded cinema gate + sprocket holes"),
    KEEPSAKE_PRISM(7, "Prism Veil", "Edge RGB prism + porcelain corona veil"),
    MOTION_SCANLINE(8, "VHS / Scan", "Retro scanlines + subtle shutter drag"),
}

data class AnalogCreativeState(
    val mode: AnalogCreativeMode = AnalogCreativeMode.OFF,
    val intensity: Float = 0.75f,
    val grainEnabled: Boolean = true,
    val panelOpen: Boolean = false,
) {
    val isActive: Boolean get() = mode != AnalogCreativeMode.OFF && intensity > 0.01f
}

object AnalogCreativeStore {
    private val _state = MutableStateFlow(AnalogCreativeState())
    val state: StateFlow<AnalogCreativeState> = _state.asStateFlow()

    fun update(transform: (AnalogCreativeState) -> AnalogCreativeState) {
        _state.update(transform)
    }

    fun selectMode(mode: AnalogCreativeMode) {
        _state.update { it.copy(mode = mode) }
    }

    fun reset() {
        _state.update { AnalogCreativeState(panelOpen = it.panelOpen) }
    }
}

object AnalogCreativeModeShader {
    val GLSL_UNIFORMS = """
        uniform int uAnalogMode;
        uniform float uAnalogIntensity;
        uniform float uAnalogGrain;
    """.trimIndent()

    val GLSL_FUNCTIONS = """
        float anHash(vec2 p) {
            vec3 p3 = fract(vec3(p.xyx) * 0.1031);
            p3 += dot(p3, p3.yzx + 33.33);
            return fract((p3.x + p3.y) * p3.z);
        }

        vec3 applyAnalogCreativeMode(vec3 srgb, vec2 uv, vec2 fragCoord, vec2 texelSize) {
            if (uAnalogMode == 0 || uAnalogIntensity <= 0.01) return srgb;
            float amt = clamp(uAnalogIntensity, 0.0, 1.0);
            vec3 c = clamp(srgb, 0.0, 1.0);
            float luma = dot(c, vec3(0.2126, 0.7152, 0.0722));
            vec3 outC = c;

            if (uAnalogMode == 1) {
                // Spectral Film: DIR coupler inter-layer dye inhibition + density-weighted 3-layer grain
                vec3 dir = max(vec3(
                    1.06 * c.r - 0.04 * c.g - 0.02 * c.b,
                   -0.02 * c.r + 1.04 * c.g - 0.02 * c.b,
                   -0.03 * c.r - 0.02 * c.g + 1.05 * c.b
                ), vec3(0.0));
                float grain = 0.0;
                if (uAnalogGrain > 0.5) {
                    float midWeight = clamp(4.0 * luma * (1.0 - luma), 0.15, 1.0);
                    float gFine = anHash(fragCoord * 1.0) - 0.5;
                    float gMed = anHash(floor(fragCoord * 0.5)) - 0.5;
                    float gCoarse = anHash(floor(fragCoord * 0.25)) - 0.5;
                    grain = (0.50 * gFine + 0.32 * gMed + 0.18 * gCoarse) * 0.075 * midWeight;
                }
                outC = clamp(dir + vec3(grain), 0.0, 1.0);
            } else if (uAnalogMode == 2) {
                // Film Rebate: overscan dark film border + warm corner light leak
                vec2 edge = abs(uv - vec2(0.5)) * 2.0;
                float mask = smoothstep(0.90, 0.945, max(edge.x, edge.y));
                float cornerLeak = smoothstep(0.55, 1.15, length(uv - vec2(0.05, 0.15))) * 0.0;
                float leak = (1.0 - smoothstep(0.0, 0.55, uv.x)) * smoothstep(0.2, 0.9, 1.0 - abs(uv.y - 0.35));
                vec3 leaked = clamp(c + vec3(0.24, 0.09, 0.02) * leak * 0.65, 0.0, 1.0);
                outC = mix(leaked, vec3(0.025, 0.020, 0.018), mask);
                cornerLeak += 0.0;
            } else if (uAnalogMode == 3) {
                // CCD 2003: subtle 8x8 chroma bleed + dual green/amber vignette + crisp digicam contrast
                vec2 cell = floor(fragCoord / 4.0) * 4.0;
                float quant = (anHash(cell) - 0.5) * 0.022;
                vec2 d = (uv - vec2(0.5)) * 2.0;
                float r2 = dot(d, d);
                float vig = clamp(1.0 - r2 * 0.26, 0.45, 1.0);
                vec3 dualTint = mix(vec3(1.02, 1.00, 0.96), vec3(0.90, 1.03, 0.93), smoothstep(0.35, 1.25, r2));
                vec3 contrast = clamp((c - 0.5) * 1.12 + 0.5, 0.0, 1.0);
                outC = clamp(contrast * vig * dualTint + vec3(quant), 0.0, 1.0);
            } else if (uAnalogMode == 4) {
                // Dream Bloom: warm tinted highlight bloom + subtle internal glass ghost reflection
                float hi = smoothstep(0.62, 0.96, luma);
                vec3 bloomTint = vec3(1.12, 0.96, 0.80);
                vec3 glow = c * bloomTint * hi * 0.38;
                vec2 ghostUv = vec2(1.0) - uv;
                float ghostDist = length(ghostUv - vec2(0.5));
                float ghost = (1.0 - smoothstep(0.05, 0.38, ghostDist)) * hi * 0.14;
                outC = clamp(c + glow + vec3(0.18, 0.24, 0.20) * ghost, 0.0, 1.0);
            } else if (uAnalogMode == 5) {
                // Instant Paper: soft chemical fade, organic paper fibers & subtle micro-dust
                vec3 faded = mix(c, vec3(0.07, 0.065, 0.058) + c * 0.86, 0.55);
                faded = clamp(faded * vec3(1.03, 1.01, 0.95), 0.0, 1.0);
                float fiber = (anHash(vec2(floor(fragCoord.x * 0.35), floor(fragCoord.y * 0.85))) - 0.5) * 0.032;
                float dustSeed = anHash(floor(fragCoord * 0.5));
                float dust = smoothstep(0.9965, 0.9995, dustSeed) * 0.28;
                outC = clamp(faded + vec3(fiber + dust), 0.0, 1.0);
            } else if (uAnalogMode == 6) {
                // 35mm Movie Strip: dark sprocket rails + rounded gate + perforation holes
                float rail = smoothstep(0.085, 0.092, abs(uv.x - 0.5) > 0.408 ? 1.0 : 0.0);
                float inLeft = step(uv.x, 0.095);
                float inRight = step(0.905, uv.x);
                float inRail = max(inLeft, inRight);
                float holeY = fract(uv.y * 9.0);
                float holeX = inLeft > 0.5 ? (uv.x - 0.048) / 0.024 : (uv.x - 0.952) / 0.024;
                float inHole = step(abs(holeX), 1.0) * step(abs(holeY - 0.5), 0.28);
                vec3 printC = clamp(pow(max(c, vec3(1e-6)), vec3(1.06)) * vec3(1.02, 1.00, 0.96), 0.0, 1.0);
                vec3 railC = mix(vec3(0.03, 0.028, 0.026), vec3(0.90, 0.88, 0.84), inHole);
                outC = mix(printC, railC, inRail);
                rail += 0.0;
            } else if (uAnalogMode == 7) {
                // Prism Veil: subtle edge chromatic prism shift + soft porcelain light veil
                vec2 d = uv - vec2(0.5);
                float edgeW = smoothstep(0.18, 0.72, length(d));
                vec3 veil = vec3(1.06, 1.01, 0.98) * edgeW * 0.14;
                vec3 prismTint = vec3(
                    c.r + d.x * edgeW * 0.24,
                    c.g + (d.y - d.x) * edgeW * 0.08,
                    c.b - d.x * edgeW * 0.24
                );
                float corona = (1.0 - smoothstep(0.2, 0.8, length(d))) * 0.05;
                outC = clamp(mix(c, prismTint, 0.65) + veil + vec3(corona), 0.0, 1.0);
            } else if (uAnalogMode == 8) {
                // VHS / Scanline: retro CRT scanlines + subtle muted phosphor vignette
                float scan = 0.88 + 0.12 * sin(fragCoord.y * 1.5707963);
                float jitter = (anHash(vec2(floor(fragCoord.y * 0.5), 1.0)) - 0.5) * 0.03;
                vec2 d = (uv - vec2(0.5)) * 2.0;
                float vig = clamp(1.0 - dot(d, d) * 0.22, 0.5, 1.0);
                vec3 vhs = c * vec3(1.02, 0.97, 1.04) * scan * vig + vec3(jitter);
                outC = clamp(vhs, 0.0, 1.0);
            }
            return mix(c, outC, amt);
        }
    """.trimIndent()

    fun bind(program: Int, state: AnalogCreativeState) {
        GLES30.glUniform1i(GlUniformCache.loc(program, "uAnalogMode"), if (state.isActive) state.mode.id else 0)
        GLES30.glUniform1f(GlUniformCache.loc(program, "uAnalogIntensity"), state.intensity.coerceIn(0f, 1f))
        GLES30.glUniform1f(GlUniformCache.loc(program, "uAnalogGrain"), if (state.grainEnabled) 1f else 0f)
    }
}
