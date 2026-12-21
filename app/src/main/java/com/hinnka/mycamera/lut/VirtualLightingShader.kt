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
        uniform int uVLightDebugMode;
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

            // Optional real-time Subject Mask / 3D Normal visualization
            if (uVLightDebugMode == 1) {
                float mask = (uSubjectMaskEnabled > 0.5) ? texture(uSubjectMask, uv).r : 0.0;
                return mix(linearRgb * 0.35, vec3(0.15, 0.85, 0.95), mask * 0.72);
            }
            if (uVLightDebugMode == 2) {
                vec3 nVis = (uNormalMapEnabled > 0.5)
                    ? texture(uSubjectMask, uv).gba
                    : normalize(vec3(-gradSampleLuma.x * 5.0, -gradSampleLuma.y * 5.0, 0.45)) * 0.5 + 0.5;
                return clamp(nVis, 0.0, 1.0);
            }

            // Use real depth-derived 3D surface normals when available; fallback to luminance gradients
            vec3 normal;
            if (uNormalMapEnabled > 0.5) {
                vec3 depthNormal = texture(uSubjectMask, uv).gba * 2.0 - 1.0;
                normal = normalize(depthNormal + vec3(-gradSampleLuma.x * 1.2, -gradSampleLuma.y * 1.2, 0.0));
            } else {
                normal = normalize(vec3(-gradSampleLuma.x * 5.0, -gradSampleLuma.y * 5.0, 0.45));
            }

            vec3 lightDir = normalize(uVLightDir);
            vec3 viewDir = vec3(0.0, 0.0, 1.0);
            float nDotL = dot(normal, lightDir);

            // Half-Lambert wrapped diffuse (studio softbox feel around faces/shoulders)
            float wrap = mix(0.08, 0.68, clamp(uVLightSoftness, 0.0, 1.0));
            float diffuse = clamp((nDotL + wrap) / (1.0 + wrap), 0.0, 1.0);

            // Blinn-Phong subtle specular catchlight lobe for skin/eyes/objects
            vec3 halfVec = normalize(lightDir + viewDir);
            float shininess = mix(36.0, 8.0, clamp(uVLightSoftness, 0.0, 1.0));
            float spec = pow(max(dot(normal, halfVec), 1e-6), shininess) * mix(0.28, 0.10, clamp(uVLightSoftness, 0.0, 1.0));

            // Radial distance & inverse-square falloff from orb position
            vec2 delta = uv - uVLightPos;
            float dist2 = dot(delta, delta);
            float atten = 1.0 / (1.0 + dist2 * (2.6 / max(uVLightDistance * uVLightDistance, 0.15)));

            float gobo = virtualLightGoboMask(uv, uVLightGobo);
            float keyGain = diffuse * atten * gobo * uVLightIntensity;
            float specGain = spec * atten * gobo * uVLightIntensity;

            // Shadow fill + Fresnel rim kicker
            float fillGain = uVLightFill * (1.0 - diffuse) * 0.45;
            float fresnel = pow(max(1.0 - max(dot(normal, viewDir), 0.0), 1e-6), 2.4);
            float rimMask = (uNormalMapEnabled > 0.5) ? smoothstep(0.18, 0.72, fresnel) : (fresnel * smoothstep(0.15, 0.85, gradSampleLuma.z));
            float rimGain = rimMask * uVLightRim * 0.90;

            vec3 keyColor = uVLightPrimaryTint * (keyGain * 0.58);
            vec3 oppColor = mix(uVLightPrimaryTint, uVLightSecondaryTint, uVLightDualGel) * ((fillGain + rimGain) * 0.55);
            vec3 lit = linearRgb * (0.82 + 0.35 * uVLightFill + keyColor + oppColor) + uVLightPrimaryTint * (specGain * 0.16);

            // Gentle highlight rolloff in linear working space
            return lit / (1.0 + 0.12 * max(lit - vec3(0.85), vec3(0.0)));
        }
    """.trimIndent()

    // Pre-allocated scratch buffers to eliminate per-frame allocations at 120Hz
    private val primaryTintBuf = FloatArray(3)
    private val secondaryTintBuf = FloatArray(3)

    fun bind(program: Int, config: VirtualLightingConfig, mirrorHorizontal: Boolean = false) {
        GLES30.glUniform1f(
            GlUniformCache.loc(program, "uVLightEnabled"),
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

        GLES30.glUniform3f(GlUniformCache.loc(program, "uVLightDir"), lx, ly, lz)
        GLES30.glUniform2f(
            GlUniformCache.loc(program, "uVLightPos"),
            0.5f + lx * 0.45f,
            0.5f + ly * 0.45f,
        )
        GLES30.glUniform1f(GlUniformCache.loc(program, "uVLightDistance"), config.distance)
        GLES30.glUniform1f(GlUniformCache.loc(program, "uVLightIntensity"), config.intensity)
        GLES30.glUniform1f(GlUniformCache.loc(program, "uVLightSoftness"), config.softness)
        GLES30.glUniform1f(GlUniformCache.loc(program, "uVLightFill"), config.fillRatio)
        GLES30.glUniform1f(GlUniformCache.loc(program, "uVLightRim"), config.rimIntensity)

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
            GlUniformCache.loc(program, "uVLightPrimaryTint"),
            primaryTintBuf[0],
            primaryTintBuf[1],
            primaryTintBuf[2],
        )
        GLES30.glUniform3f(
            GlUniformCache.loc(program, "uVLightSecondaryTint"),
            secondaryTintBuf[0],
            secondaryTintBuf[1],
            secondaryTintBuf[2],
        )
        GLES30.glUniform1f(
            GlUniformCache.loc(program, "uVLightDualGel"),
            if (config.dualGelEnabled) 1f else 0f,
        )
        GLES30.glUniform1i(
            GlUniformCache.loc(program, "uVLightGobo"),
            config.goboPattern.id,
        )
        GLES30.glUniform1i(
            GlUniformCache.loc(program, "uVLightDebugMode"),
            config.debugOverlayMode.coerceIn(0, 2),
        )
    }
}
