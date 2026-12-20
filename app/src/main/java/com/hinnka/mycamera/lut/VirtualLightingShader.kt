package com.hinnka.mycamera.lut

import android.opengl.GLES30
import com.hinnka.mycamera.camera.VirtualLightingConfig
import com.hinnka.mycamera.camera.VirtualLightingStudio
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure GLSL linear-space relighting shader for Virtual Lighting Studio.
 * Uses local luminance gradients (pseudo-normal), 3D directional light vector from
 * (azimuth, elevation, distance), inverse-square falloff, rim kicker, dual-gel tint, and gobos.
 */
internal object VirtualLightingShader {
    val GLSL_UNIFORMS = """
        uniform float uVLightEnabled;
        uniform vec3 uVLightDir;
        uniform vec2 uVLightPos;
        uniform float uVLightDistance;
        uniform float uVLightIntensity;
        uniform float uVLightSoftness;
        uniform float uVLightFill;
        uniform float uVLightRim;
        uniform vec3 uVLightPrimaryTint;
        uniform vec3 uVLightSecondaryTint;
        uniform float uVLightDualGel;
        uniform int uVLightGobo;
    """.trimIndent()

    val GLSL_FUNCTIONS = """
        float virtualLightGoboMask(vec2 uv, int pattern) {
            if (pattern == 1) {
                // Window blinds
                return 0.35 + 0.65 * smoothstep(0.30, 0.70, sin(uv.y * 42.0 + uv.x * 8.0) * 0.5 + 0.5);
            }
            if (pattern == 2) {
                // Dappled leaves
                float a = sin(uv.x * 23.0 + uv.y * 17.0) * cos(uv.y * 29.0 - uv.x * 13.0);
                return 0.45 + 0.55 * smoothstep(-0.2, 0.5, a);
            }
            if (pattern == 3) {
                // Moonlight / arch shaft
                float d = abs((uv.x - 0.5) * 1.3 + (uv.y - 0.5) * 0.45);
                return 0.25 + 0.75 * (1.0 - smoothstep(0.10, 0.38, d));
            }
            return 1.0;
        }

        vec3 applyVirtualLightingLinear(vec3 linearRgb, vec2 uv, vec3 gradSampleLuma) {
            if (uVLightEnabled < 0.5) return linearRgb;

            // Pseudo-normal from local luminance gradients
            vec3 normal = normalize(vec3(-gradSampleLuma.x * 5.0, -gradSampleLuma.y * 5.0, 0.45));
            float nDotL = dot(normal, normalize(uVLightDir));
            float wrap = mix(0.05, 0.65, clamp(uVLightSoftness, 0.0, 1.0));
            float diffuse = clamp((nDotL + wrap) / (1.0 + wrap), 0.0, 1.0);

            // Radial distance & inverse-square falloff from orb position
            vec2 delta = uv - uVLightPos;
            float dist2 = dot(delta, delta);
            float atten = 1.0 / (1.0 + dist2 * (2.6 / max(uVLightDistance * uVLightDistance, 0.15)));

            float gobo = virtualLightGoboMask(uv, uVLightGobo);
            float keyGain = diffuse * atten * gobo * uVLightIntensity;

            // Shadow fill + edge rim kicker
            float fillGain = uVLightFill * (1.0 - diffuse) * 0.45;
            float rimFactor = pow(1.0 - abs(normal.z), 1.8) * smoothstep(0.15, 0.85, gradSampleLuma.z);
            float rimGain = rimFactor * uVLightRim * 0.85;

            vec3 keyColor = uVLightPrimaryTint * keyGain;
            vec3 oppColor = mix(uVLightPrimaryTint, uVLightSecondaryTint, uVLightDualGel) * (fillGain + rimGain);
            vec3 lit = linearRgb * (0.68 + 0.55 * uVLightFill + keyColor + oppColor);

            // Gentle highlight rolloff in linear working space
            return lit / (1.0 + 0.08 * max(lit - vec3(0.85), vec3(0.0)));
        }
    """.trimIndent()

    // Pre-allocated scratch buffers to eliminate per-frame allocations at 120Hz
    private val primaryTintBuf = FloatArray(3)
    private val secondaryTintBuf = FloatArray(3)

    fun bind(program: Int, config: VirtualLightingConfig, mirrorHorizontal: Boolean = false) {
        GLES30.glUniform1f(
            GLES30.glGetUniformLocation(program, "uVLightEnabled"),
            if (config.enabled) 1f else 0f,
        )
        if (!config.enabled) return

        val effectiveMirror = config.mirrorLeftRight xor mirrorHorizontal
        val effectiveAz = if (effectiveMirror) (360f - config.azimuthDeg) % 360f else config.azimuthDeg
        val azRad = Math.toRadians(effectiveAz.toDouble())
        val elRad = Math.toRadians(config.elevationDeg.toDouble())
        val cosEl = cos(elRad).toFloat()
        val lx = (sin(azRad) * cosEl).toFloat()
        val ly = (-cos(azRad) * cosEl).toFloat()
        val lz = sin(elRad).toFloat().coerceAtLeast(-0.85f)

        GLES30.glUniform3f(GLES30.glGetUniformLocation(program, "uVLightDir"), lx, ly, lz)
        GLES30.glUniform2f(
            GLES30.glGetUniformLocation(program, "uVLightPos"),
            0.5f + lx * 0.45f,
            0.5f + ly * 0.45f,
        )
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uVLightDistance"), config.distance)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uVLightIntensity"), config.intensity)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uVLightSoftness"), config.softness)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uVLightFill"), config.fillRatio)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uVLightRim"), config.rimIntensity)

        val kelvinTint = VirtualLightingStudio.kelvinToLinearRgb(config.kelvinTemp)
        val gelTint = VirtualLightingStudio.hsvToLinearRgb(config.gelHue, config.gelSaturation)
        primaryTintBuf[0] = kelvinTint[0] * gelTint[0]
        primaryTintBuf[1] = kelvinTint[1] * gelTint[1]
        primaryTintBuf[2] = kelvinTint[2] * gelTint[2]
        val sec = VirtualLightingStudio.hsvToLinearRgb(config.secondaryHue, if (config.dualGelEnabled) 0.85f else 0f)
        secondaryTintBuf[0] = sec[0]
        secondaryTintBuf[1] = sec[1]
        secondaryTintBuf[2] = sec[2]
        GLES30.glUniform3f(
            GLES30.glGetUniformLocation(program, "uVLightPrimaryTint"),
            primaryTintBuf[0],
            primaryTintBuf[1],
            primaryTintBuf[2],
        )
        GLES30.glUniform3f(
            GLES30.glGetUniformLocation(program, "uVLightSecondaryTint"),
            secondaryTintBuf[0],
            secondaryTintBuf[1],
            secondaryTintBuf[2],
        )
        GLES30.glUniform1f(
            GLES30.glGetUniformLocation(program, "uVLightDualGel"),
            if (config.dualGelEnabled) 1f else 0f,
        )
        GLES30.glUniform1i(
            GLES30.glGetUniformLocation(program, "uVLightGobo"),
            config.goboPattern.id,
        )
    }
}
