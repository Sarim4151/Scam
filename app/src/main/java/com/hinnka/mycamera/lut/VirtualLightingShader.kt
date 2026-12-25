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
            float hasDepthNormals = (uNormalMapEnabled > 0.5) ? 1.0 : 0.0;
            vec4 maskData = (hasMask > 0.5) ? texture(uSubjectMask, uv) : vec4(0.0, 0.5, 0.5, 1.0);
            // Tight focused-object fallback mask only when neither depth model nor ML mask is ready
            vec2 focusOffset = (uv - vec2(0.5, 0.5)) * vec2(1.0, 1.25);
            float focusDist = length(focusOffset);
            float edgeRelief = smoothstep(0.03, 0.18, gradSampleLuma.z);
            float fallbackObjectMask = clamp(
                (1.0 - smoothstep(0.18, 0.36, focusDist)) * (0.72 + 0.28 * edgeRelief),
                0.0,
                1.0
            );
            // When the Depth Model is active, threshold higher (0.42..0.76) so ONLY the closest
            // foreground 3D object receives the mesh wrap & key light — keeping the background clean!
            float depthObjectMask = smoothstep(0.42, 0.76, maskData.r);
            float subjectMask = (hasMask > 0.5)
                ? ((hasDepthNormals > 0.5) ? depthObjectMask : smoothstep(0.28, 0.68, maskData.r))
                : fallbackObjectMask;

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

            vec3 lightDir = normalize(uVLightDir);
            vec3 viewDir = vec3(0.0, 0.0, 1.0);
            float nDotL = dot(normal, lightDir);

            // Real directional shading: lit side catches key light, opposite side drops into shadow
            float wrap = mix(0.04, 0.52, clamp(uVLightSoftness, 0.0, 1.0));
            float diffuse = clamp((nDotL + wrap) / (1.0 + wrap), 0.0, 1.0);
            float shadowSide = pow(clamp(1.0 - diffuse, 0.0, 1.0), 1.35);

            // Physically-inspired Blinn-Phong specular catchlight for eyes, skin & glossy objects
            vec3 halfVec = normalize(lightDir + viewDir);
            float shininess = mix(42.0, 10.0, clamp(uVLightSoftness, 0.0, 1.0));
            float spec = pow(max(dot(normal, halfVec), 1e-6), shininess) * mix(0.38, 0.12, clamp(uVLightSoftness, 0.0, 1.0));

            // Inverse-square directional falloff centered on the virtual lamp position
            vec2 delta = uv - uVLightPos;
            float dist2 = dot(delta, delta);
            float atten = 1.0 / (1.0 + dist2 * (3.2 / max(uVLightDistance * uVLightDistance, 0.18)));

            float gobo = virtualLightGoboMask(uv, uVLightGobo);
            float keyFactor = diffuse * atten * gobo * uVLightIntensity;
            float specFactor = spec * atten * gobo * uVLightIntensity;

            // Shadow-side ambient fill + grazing Fresnel rim light wrapping behind the object edge
            float ambientBase = mix(0.28, 0.85, clamp(uVLightFill, 0.0, 1.0));
            float rimFresnel = pow(max(1.0 - max(dot(normal, viewDir), 0.0), 1e-6), 2.8);
            float rimEdge = (uNormalMapEnabled > 0.5)
                ? smoothstep(0.16, 0.70, rimFresnel)
                : (rimFresnel * smoothstep(0.12, 0.78, gradSampleLuma.z));
            float rimDirectional = 0.35 + 0.65 * clamp(-nDotL + 0.35, 0.0, 1.0);
            float rimFactor = rimEdge * rimDirectional * uVLightRim * 1.15;

            // Apply realistic light & shadow separately to the detected object vs background
            vec3 keyTint = uVLightPrimaryTint;
            vec3 oppTint = mix(uVLightPrimaryTint, uVLightSecondaryTint, uVLightDualGel);
            vec3 subjectLight = vec3(ambientBase * (1.0 - 0.35 * shadowSide))
                + keyTint * (keyFactor * 1.08)
                + oppTint * (rimFactor * 0.92 + uVLightFill * shadowSide * 0.28);
            vec3 subjectLit = linearRgb * subjectLight + keyTint * (specFactor * 0.24);

            // Background falls off smoothly behind the subject so the object pops naturally
            float bgDim = mix(0.62, 0.96, clamp(uVLightFill, 0.0, 1.0));
            vec3 bgLight = vec3(bgDim) + keyTint * (keyFactor * 0.24);
            vec3 bgLit = linearRgb * bgLight;

            vec3 lit = mix(bgLit, subjectLit, subjectMask);

            // Gentle photographic highlight rolloff so whites stay textured instead of glowing
            lit = lit / (1.0 + 0.28 * max(lit - vec3(0.68), vec3(0.0)));

            // Mode 3: Sleek translucent white 3D wireframe mesh locked ONLY to the focused object
            // + glowing virtual lamp orb & directional light ray showing exact light direction
            if (uVLightDebugMode == 3) {
                if (subjectMask > 0.16) {
                    // Warp grid UV gently along the real surface normal so the mesh wraps the 3D object
                    vec2 warped = uv + normal.xy * 0.030;
                    vec2 cell = abs(fract(warped * 20.0 - 0.5) - 0.5);
                    float lineDist = min(cell.x, cell.y);
                    float wire = 1.0 - smoothstep(0.020, 0.060, lineDist);
                    // Brighten the mesh wireframe where the virtual light strikes the object
                    float litWire = 0.22 + 0.78 * diffuse;
                    float edgeContour = smoothstep(0.18, 0.30, subjectMask) * (1.0 - smoothstep(0.32, 0.52, subjectMask));
                    float meshAlpha = clamp((wire * litWire * 0.45 + edgeContour * 0.78) * subjectMask, 0.0, 0.80);
                    vec3 meshTint = mix(vec3(0.88, 0.94, 1.0), keyTint, clamp(diffuse * 0.55, 0.0, 0.55));
                    lit = mix(lit, meshTint, meshAlpha);
                }

                // Draw directional light beam from virtual lamp position -> focused object center
                vec2 objCenter = vec2(0.5, 0.5);
                vec2 lampPos = clamp(uVLightPos, vec2(0.08, 0.10), vec2(0.92, 0.86));
                vec2 seg = objCenter - lampPos;
                float segLen2 = max(dot(seg, seg), 1e-4);
                float tProj = clamp(dot(uv - lampPos, seg) / segLen2, 0.0, 1.0);
                vec2 closest = lampPos + seg * tProj;
                float dLine = length(uv - closest);
                // Crisp subtle dashed beam ray
                float dash = step(0.42, fract(tProj * 10.0));
                float ray = (1.0 - smoothstep(0.0025, 0.0075, dLine)) * dash * (1.0 - tProj * 0.35);
                // Glowing lamp orb at source position
                float dLamp = length(uv - lampPos);
                float orbCore = 1.0 - smoothstep(0.014, 0.022, dLamp);
                float orbRing = (1.0 - smoothstep(0.026, 0.036, dLamp)) - (1.0 - smoothstep(0.020, 0.026, dLamp));
                float orbHalo = exp(-dLamp * 28.0) * 0.55;
                // Target arrowhead/ring near focused object center
                float dTarget = length(uv - objCenter);
                float arrowRing = (1.0 - smoothstep(0.012, 0.018, dTarget)) - (1.0 - smoothstep(0.008, 0.012, dTarget));
                float indicatorAlpha = clamp(ray * 0.72 + orbCore * 0.95 + orbRing * 0.85 + orbHalo + arrowRing * 0.65, 0.0, 0.95);
                lit = mix(lit, mix(vec3(1.0, 0.92, 0.65), keyTint, 0.45), indicatorAlpha);
            }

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
            config.debugOverlayMode.coerceIn(0, 3),
        )
    }
}
