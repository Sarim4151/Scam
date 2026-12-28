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

            // Sample real Depth Model / ML subject mask & depth-derived 3D surface normals
            float hasMask = (uSubjectMaskEnabled > 0.5) ? 1.0 : 0.0;
            // Strict subject-only isolation: never invent a fake radial center blob when no real mask is ready.
            if (hasMask < 0.5 && uVLightDebugMode == 0) return linearRgb;
            float hasDepthNormals = (uNormalMapEnabled > 0.5) ? 1.0 : 0.0;
            vec4 maskData = (hasMask > 0.5) ? texture(uSubjectMask, uv) : vec4(0.0, 0.5, 0.5, 1.0);
            vec2 focusOffset = (uv - vec2(0.5, 0.5)) * vec2(1.0, 1.25);
            float focusDist = length(focusOffset);
            // Gentle focus bias only so off-center (rule-of-thirds) subjects remain fully lit.
            float focusBias = 1.0 - smoothstep(0.35, 0.72, focusDist);
            float depthObjectMask = smoothstep(0.52, 0.80, maskData.r) * (0.85 + 0.15 * focusBias);
            float subjectMask = (hasMask > 0.5)
                ? ((hasDepthNormals > 0.5) ? depthObjectMask : smoothstep(0.30, 0.70, maskData.r))
                : 0.0;

            // Debug visualizations: 1 = Mask, 2 = Normal Map
            if (uVLightDebugMode == 1) {
                return mix(linearRgb * 0.35, vec3(0.15, 0.85, 0.95), subjectMask * 0.72);
            }
            if (uVLightDebugMode == 2) {
                vec3 nFallback = vec3(-gradSampleLuma.x * 5.0, -gradSampleLuma.y * 5.0, 0.45);
                float nFallbackLen = length(nFallback);
                vec3 nVis = (uNormalMapEnabled > 0.5)
                    ? maskData.gba
                    : ((nFallbackLen > 1e-5) ? (nFallback / nFallbackLen) : vec3(0.0, 0.0, 1.0)) * 0.5 + 0.5;
                return clamp(nVis, 0.0, 1.0);
            }

            // Build true 3D surface normal from depth normals + micro-relief luminance gradients
            vec3 normal;
            if (uNormalMapEnabled > 0.5) {
                vec3 depthNormal = maskData.gba * 2.0 - 1.0;
                vec3 nRaw = depthNormal + vec3(-gradSampleLuma.x * 1.4, -gradSampleLuma.y * 1.4, 0.0);
                float nLen = length(nRaw);
                normal = (nLen > 1e-5) ? (nRaw / nLen) : vec3(0.0, 0.0, 1.0);
            } else {
                vec3 nRaw = vec3(-gradSampleLuma.x * 5.5, -gradSampleLuma.y * 5.5, 0.42);
                float nLen = length(nRaw);
                normal = (nLen > 1e-5) ? (nRaw / nLen) : vec3(0.0, 0.0, 1.0);
            }

            float lLen = length(uVLightDir);
            vec3 lightDir = (lLen > 1e-5) ? (uVLightDir / lLen) : vec3(0.0, 0.0, 1.0);
            vec3 viewDir = vec3(0.0, 0.0, 1.0);
            float nDotL = dot(normal, lightDir);

            // Real directional shading: lit side catches key light, opposite side drops into shadow
            float wrap = mix(0.04, 0.52, clamp(uVLightSoftness, 0.0, 1.0));
            float diffuse = clamp((nDotL + wrap) / (1.0 + wrap), 0.0, 1.0);
            float shadowSide = pow(max(1.0 - diffuse, 1e-4), 1.35);

            // Physically-inspired Blinn-Phong specular catchlight for eyes, skin & glossy objects
            vec3 hRaw = lightDir + viewDir;
            float hLen = length(hRaw);
            vec3 halfVec = (hLen > 1e-5) ? (hRaw / hLen) : vec3(0.0, 0.0, 1.0);
            float shininess = mix(42.0, 10.0, clamp(uVLightSoftness, 0.0, 1.0));
            float spec = pow(max(dot(normal, halfVec), 1e-4), shininess) * mix(0.38, 0.12, clamp(uVLightSoftness, 0.0, 1.0));

            // Inverse-square directional falloff centered on the virtual lamp position
            vec2 delta = uv - uVLightPos;
            float dist2 = dot(delta, delta);
            float d2 = max(uVLightDistance * uVLightDistance, 0.18);
            float baseDistAtten = clamp(1.0 / max(d2, 0.35), 0.35, 1.35);
            float atten = baseDistAtten / (1.0 + dist2 * (2.6 / d2));

            float gobo = virtualLightGoboMask(uv, uVLightGobo);
            float keyFactor = diffuse * atten * gobo * uVLightIntensity;
            float specFactor = spec * atten * gobo * uVLightIntensity;

            // Shadow-side ambient fill + grazing Fresnel rim light wrapping behind the object edge
            float ambientBase = mix(0.28, 0.85, clamp(uVLightFill, 0.0, 1.0));
            float rimFresnel = pow(max(1.0 - max(dot(normal, viewDir), 0.0), 1e-4), 2.8);
            float rimEdge = (uNormalMapEnabled > 0.5)
                ? smoothstep(0.16, 0.70, rimFresnel)
                : (rimFresnel * smoothstep(0.12, 0.78, gradSampleLuma.z));
            float rimDirectional = 0.35 + 0.65 * clamp(-nDotL + 0.35, 0.0, 1.0);
            float rimFactor = rimEdge * rimDirectional * uVLightRim * clamp(uVLightIntensity, 0.0, 1.5) * 1.05;

            // Apply realistic light & shadow strictly to the detected subject
            vec3 keyTint = uVLightPrimaryTint;
            vec3 oppTint = mix(uVLightPrimaryTint, uVLightSecondaryTint, uVLightDualGel);
            vec3 subjectLight = vec3(ambientBase * (1.0 - 0.32 * shadowSide))
                + keyTint * (keyFactor * 0.92)
                + oppTint * (rimFactor * 0.85 + uVLightFill * shadowSide * 0.24);
            float specBlackGate = smoothstep(0.01, 0.12, dot(linearRgb, vec3(0.2126, 0.7152, 0.0722)));
            vec3 subjectLit = linearRgb * subjectLight + keyTint * (specFactor * 0.22 * specBlackGate);

            // Background stays clean without foreground directional key-light bleed or highlight dulling
            float bgDim = mix(0.72, 1.0, clamp(uVLightFill, 0.0, 1.0));
            vec3 bgLit = linearRgb * bgDim;

            // Apply highlight shoulder strictly to subject highlights so background whites stay crisp
            vec3 subjectCompressed = subjectLit / (1.0 + max(subjectLit - vec3(0.72), vec3(0.0)) * 0.85);
            vec3 lit = mix(bgLit, subjectCompressed, subjectMask);

            return clamp(lit, vec3(0.0), vec3(1.0));
        }
    """.trimIndent()

    // Cached tint state & pre-allocated scratch buffers (zero allocations at 120Hz)
    private val primaryTintBuf = FloatArray(3)
    private val secondaryTintBuf = FloatArray(3)
    private var lastKelvin = -1f
    private var lastGelHue = -1f
    private var lastGelSat = -1f
    private var lastSecHue = -1f
    private var lastDualGel = false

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
        val ly = sin(elRad).toFloat()
        // Spherical z = cos(az)*cos(el): az=0° is front (+z), 90° is side (0), 180° is rear backlight (-z).
        val rawLz = (cos(azRad) * cosEl).toFloat().coerceAtLeast(-0.92f)
        val len = kotlin.math.sqrt(lx * lx + ly * ly + rawLz * rawLz).coerceAtLeast(1e-4f)
        val nlx = lx / len
        val nly = ly / len
        val nlz = rawLz / len

        GLES30.glUniform3f(GlUniformCache.loc(program, "uVLightDir"), nlx, nly, nlz)
        GLES30.glUniform2f(
            GlUniformCache.loc(program, "uVLightPos"),
            0.5f + nlx * 0.45f,
            0.5f + nly * 0.45f,
        )
        GLES30.glUniform1f(GlUniformCache.loc(program, "uVLightDistance"), config.distance)
        GLES30.glUniform1f(GlUniformCache.loc(program, "uVLightIntensity"), config.intensity)
        GLES30.glUniform1f(GlUniformCache.loc(program, "uVLightSoftness"), config.softness)
        GLES30.glUniform1f(GlUniformCache.loc(program, "uVLightFill"), config.fillRatio)
        GLES30.glUniform1f(GlUniformCache.loc(program, "uVLightRim"), config.rimIntensity)

        var p0: Float
        var p1: Float
        var p2: Float
        var s0: Float
        var s1: Float
        var s2: Float
        synchronized(this) {
            if (config.kelvinTemp != lastKelvin ||
                config.gelHue != lastGelHue ||
                config.gelSaturation != lastGelSat ||
                config.secondaryHue != lastSecHue ||
                config.dualGelEnabled != lastDualGel
            ) {
                val kelvinTint = VirtualLightingStudio.kelvinToLinearRgb(config.kelvinTemp)
                val gelTint = VirtualLightingStudio.hsvToLinearRgb(config.gelHue, config.gelSaturation)
                primaryTintBuf[0] = kelvinTint[0] * gelTint[0]
                primaryTintBuf[1] = kelvinTint[1] * gelTint[1]
                primaryTintBuf[2] = kelvinTint[2] * gelTint[2]
                val sec = VirtualLightingStudio.hsvToLinearRgb(config.secondaryHue, if (config.dualGelEnabled) 0.85f else 0f)
                secondaryTintBuf[0] = sec[0]
                secondaryTintBuf[1] = sec[1]
                secondaryTintBuf[2] = sec[2]
                lastKelvin = config.kelvinTemp
                lastGelHue = config.gelHue
                lastGelSat = config.gelSaturation
                lastSecHue = config.secondaryHue
                lastDualGel = config.dualGelEnabled
            }
            p0 = primaryTintBuf[0]; p1 = primaryTintBuf[1]; p2 = primaryTintBuf[2]
            s0 = secondaryTintBuf[0]; s1 = secondaryTintBuf[1]; s2 = secondaryTintBuf[2]
        }
        GLES30.glUniform3f(GlUniformCache.loc(program, "uVLightPrimaryTint"), p0, p1, p2)
        GLES30.glUniform3f(GlUniformCache.loc(program, "uVLightSecondaryTint"), s0, s1, s2)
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
