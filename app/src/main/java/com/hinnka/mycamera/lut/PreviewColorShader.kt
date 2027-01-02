package com.hinnka.mycamera.lut

import com.hinnka.mycamera.camera.DeviceCapabilityProfile
import com.hinnka.mycamera.camera.FocusPeakingShader
import com.hinnka.mycamera.camera.HorizonLockStabilizer
import com.hinnka.mycamera.ml.SubjectAwareLightingEngine
import com.hinnka.mycamera.video.CinemaMonitoringTools


internal object PreviewColorShader {
    fun source(variant: PreviewColorShaderVariant): String {
        val extension = if (variant.textureSource == PreviewColorTextureSource.EXTERNAL_OES) {
            "#extension GL_OES_EGL_image_external_essl3 : require\n"
        } else {
            ""
        }
        val sampler = if (variant.textureSource == PreviewColorTextureSource.EXTERNAL_OES) {
            "samplerExternalOES"
        } else {
            "sampler2D"
        }
        val needsOklab = variant.includeOklchDensity || variant.includeLchMixer
        val needsClassifiers = variant.includeLchMixer || variant.includeLutMask
        val needsLogInput = variant.includeVideoLog ||
            variant.includeExtendedLutCurves
        val prepareSource = when {
            variant.sceneLinearInput -> "sampled.rgb = linearToSrgb(clamp(sampled.rgb, 0.0, 1.0));"
            variant.includeEnginePreview -> "sampled.rgb = sampleEnginePreview(sampled.rgb);"
            else -> ""
        }
        fun op(bit: Int, code: String) = if (variant.recipeOps and bit != 0) code else ""
        return """
            #version 300 es
            ${extension}
            precision highp float;
            precision highp int;
            precision highp sampler2D;
            precision highp sampler3D;

            in vec2 vTexCoord;
            in vec2 vRawCoord;
            in vec2 vOutputCoord;
            out vec4 fragColor;

            uniform highp $sampler uCameraTexture;
            uniform highp sampler3D uLutTexture;

            uniform float uLutSize;
            uniform float uLutIntensity;
            uniform bool uLutEnabled;
            uniform int uLutMaskType;
            uniform int uLutCurve;
            uniform int uLutColorSpace;
            uniform bool uVideoLogEnabled;
            uniform int uVideoLogCurve;
            uniform int uVideoColorSpace;

            uniform bool uColorRecipeEnabled;
            uniform mat4 uSTMatrix;
            uniform float uExposure;
            uniform float uContrast;
            uniform float uSaturation;
            uniform float uTemperature;
            uniform float uTint;
            uniform float uFade;
            uniform float uVibrance;
            uniform float uHighlights;
            uniform float uShadows;
            uniform int uToneBaseOnly;
            ${if (variant.includeSharpening) "uniform float uSharpening;" else ""}
            ${if (variant.includePreLogFilmGrain || variant.includeFinalFilmGrain) """
            uniform float uFilmGrain;
            uniform float uFilmGrainSeed;
            uniform float uFilmGrainPixelScale;
            """ else ""}
            uniform float uVignette;
            uniform float uFlash;
            uniform float uBleachBypass;
            uniform float uChromaticAberration;
            uniform float uNoise;
            uniform float uNoiseSeed;
            uniform float uLowRes;
            uniform float uAspectRatio;
            ${HorizonLockStabilizer.GLSL_UNIFORMS}
            ${CinemaMonitoringTools.GLSL_UNIFORMS}
            ${VirtualLightingShader.GLSL_UNIFORMS}
            ${FocusPeakingShader.GLSL_UNIFORMS}
            ${ColorBalanceRgbShader.GLSL_UNIFORMS}
            ${ColorSliceShader.GLSL_UNIFORMS}
            ${ColorSciencePipelineShader.GLSL_UNIFORMS}
            ${AnalogCreativeModeShader.GLSL_UNIFORMS}
            ${WaveletMicroContrastShader.GLSL_UNIFORMS}
            ${FilmEmulationShader.GLSL_UNIFORMS}
            ${OpticalFilterShader.GLSL_UNIFORMS}
            ${NaturalPortraitTextureShader.GLSL_UNIFORMS}
            ${SubjectAwareLightingEngine.GLSL_UNIFORMS}
            ${VintageBokehShader.GLSL_UNIFORMS}
            ${ZeroDceNightCurveShader.GLSL_UNIFORMS}
            ${com.hinnka.mycamera.raw.NeuralWhiteBalanceCorrector.GLSL_UNIFORMS}
            ${LensOpticalCorrectionShader.GLSL_UNIFORMS}
            uniform vec3 uGradingHues;
            uniform vec3 uGradingAmounts;
            uniform vec3 uGradingLuminances;
            uniform float uGradingBalance;
            uniform float uGradingBlending;
            uniform mat3 uPrimaryCalibrationMatrix;
            uniform vec2 uTexelSize;
            uniform sampler2D uCurveTexture;
            uniform bool uCurveEnabled;
            ${if (variant.includeSpatialRecipeEffects) """
            uniform sampler2D uSoftLightTexture;
            uniform float uSoftLight;
            """ else ""}

            const vec3 W = vec3(0.2126, 0.7152, 0.0722);
            const float PI = 3.14159265359;

            ${PreviewColorShaderModules.COLOR_TRANSFER_CORE}
            ${if (needsLogInput) LogInputGl.GLSL else ""}
            ${PreviewColorShaderModules.EXPOSURE}
            ${ContrastShader.GLSL}
            ${DirectFlashShader.GLSL}
            ${ThreeWayColorGradingShader.GLSL}
            ${PreviewColorShaderModules.SANITIZE}
            ${BasicToneLutShader.GLSL}

            float getLuma(vec3 color) {
                return dot(color, W);
            }
            ${HorizonLockStabilizer.GLSL_FUNCTIONS}
            ${CinemaMonitoringTools.GLSL_FUNCTIONS}
            ${VirtualLightingShader.GLSL_FUNCTIONS}
            ${FocusPeakingShader.GLSL_FUNCTIONS}
            ${ColorBalanceRgbShader.GLSL_FUNCTIONS}
            ${ColorSliceShader.GLSL_FUNCTIONS}
            ${ColorSciencePipelineShader.GLSL_FUNCTIONS}
            ${AnalogCreativeModeShader.GLSL_FUNCTIONS}
            ${WaveletMicroContrastShader.GLSL_FUNCTIONS}
            ${FilmEmulationShader.GLSL_FUNCTIONS}
            ${OpticalFilterShader.GLSL_FUNCTIONS}
            ${SubjectAwareLightingEngine.GLSL_FUNCTIONS}
            ${NaturalPortraitTextureShader.GLSL_FUNCTIONS}
            ${VintageBokehShader.GLSL_FUNCTIONS}
            ${ZeroDceNightCurveShader.GLSL_FUNCTIONS}
            ${com.hinnka.mycamera.raw.NeuralWhiteBalanceCorrector.GLSL_FUNCTIONS}
            ${LensOpticalCorrectionShader.GLSL_FUNCTIONS}

            vec3 applyVintageBokehPreview(vec3 colorRgb, vec2 uv, vec2 texelSize) {
                if (uVintageBokehProfile == 0 || uVintageBokehStrength <= 0.001) return colorRgb;
                float fg = sampleSubjectConfidence(uv);
                float bgWeight = (1.0 - fg) * clamp(uVintageBokehStrength, 0.0, 1.0);
                if (bgWeight <= 0.02) return colorRgb;
                // Fast live preview: reuse center sample + 4 shaped outer taps (55% fewer fetches
                // and ~85% less trig math than the old 9-tap per-pixel loop on mobile GPUs).
                float rad = mix(1.5, 4.5, bgWeight);
                vec2 d = uv - vec2(0.5);
                float dist = length(d);
                vec2 dir = (dist > 1e-4) ? (d / dist) : vec2(1.0, 0.0);
                vec2 tang = vec2(-dir.y, dir.x);
                vec2 o1 = vec2(0.7071, 0.7071);
                vec2 o2 = vec2(-0.7071, 0.7071);
                if (uVintageBokehProfile == 1) {
                    // Helios-44 tangential swirl stretch toward corners
                    float stretch = 1.0 + dist * 0.85;
                    o1 = tang * stretch;
                    o2 = dir * (0.65 / stretch);
                } else if (uVintageBokehProfile == 2) {
                    // Noctilux cat's-eye corner squash
                    float sq = 1.0 - smoothstep(0.0, 0.55, dist) * 0.42;
                    o1 = vec2(0.7071 * sq, 0.7071);
                    o2 = vec2(-0.7071 * sq, 0.7071);
                }
                vec2 step1 = o1 * texelSize * rad;
                vec2 step2 = o2 * texelSize * rad;
                vec3 acc = colorRgb * 0.24
                    + (texture(uCameraTexture, uv + step1).rgb + texture(uCameraTexture, uv - step1).rgb) * 0.19
                    + (texture(uCameraTexture, uv + step2).rgb + texture(uCameraTexture, uv - step2).rgb) * 0.19;
                return mix(colorRgb, acc, bgWeight * 0.78);
            }

            ${if (needsOklab) PreviewColorShaderModules.OKLAB else ""}
            ${if (needsClassifiers) PreviewColorShaderModules.LCH_CLASSIFIERS else ""}
            ${if (variant.includeOklchDensity) PreviewColorShaderModules.OKLCH_DENSITY else PreviewColorShaderModules.OKLCH_DENSITY_STUB}
            ${if (variant.includeLchMixer) PreviewColorShaderModules.LCH_MIXER else PreviewColorShaderModules.LCH_MIXER_STUB}
            ${if (variant.includeLutMask) PreviewColorShaderModules.LUT_MASK else PreviewColorShaderModules.LUT_MASK_STUB}
            ${if (variant.includeExtendedLutCurves) PreviewColorShaderModules.EXTENDED_LUT_CURVES else PreviewColorShaderModules.SIMPLE_LUT_CURVES}
            ${ShadowsHighlightsShader.GLSL}

            ${if (variant.includePreLogFilmGrain) FilmGrainShaders.FUNCTIONS else ""}
            ${if (variant.includeFinalFilmGrain) PreviewLiteEffectsGl.GRAIN_GLSL else ""}
            ${if (variant.includePreviewBlur) PreviewLiteEffectsGl.GLSL else ""}

            ${PreviewColorShaderModules.PRIMARY_CALIBRATION}
            ${PreviewColorShaderModules.LUT_COLOR_SPACE}
            ${HdrLutRenderPass.TETRAHEDRAL_SAMPLING}

            vec4 sampleLutTetrahedral(vec3 lutInColor) {
                ${if (DeviceCapabilityProfile.shouldUseTetrahedralLut()) """
                int size = int(uLutSize + 0.5);
                if (size < 2) {
                    return texelFetch(uLutTexture, ivec3(0), 0);
                }
                vec3 position = clamp(lutInColor, 0.0, 1.0) * float(size - 1);
                LutTetrahedron cell = lutTetrahedron(position, size);
                vec3 rgb = interpolateTetrahedron(
                    cell.fraction,
                    texelFetch(uLutTexture, cell.base, 0).rgb,
                    texelFetch(uLutTexture, cell.base + cell.firstEdge, 0).rgb,
                    texelFetch(uLutTexture, cell.base + cell.secondEdge, 0).rgb,
                    texelFetch(uLutTexture, cell.base + ivec3(1), 0).rgb
                );
                return vec4(rgb, 1.0);
                """ else """
                float scale = (uLutSize - 1.0) / uLutSize;
                float offset = 1.0 / (2.0 * uLutSize);
                return texture(uLutTexture, lutInColor * scale + offset);
                """}
            }

            ${if (variant.includeEnginePreview) RawEnginePreviewGl.SAMPLING_GLSL else ""}
            vec4 samplePreviewSource(vec2 uv) {
                vec4 sampled = texture(uCameraTexture, uv);
                $prepareSource
                return sampled;
            }

            void main() {
                vec2 rcCoord = vRawCoord;
                // The vertex stage already applies crop and the SurfaceTexture transform.
                // Only effects that change raw coordinates need a fragment-stage transform.
                vec2 uvCoord = applyAnamorphicDesqueezeUv(applyHorizonLockUv(vTexCoord));
                vec2 baseUv = uvCoord;
                if (uLensCorrEnabled > 0.5) {
                    uvCoord = lensCorrectedUv(baseUv, 1.0);
                }
                if (${if (variant.recipeOps and RecipeOps.LOW_RES != 0) "uLowRes > 0.005" else "false"}) {
                    float blocksX = mix(512.0, 32.0, uLowRes);
                    vec2 gridSize = vec2(1.0 / blocksX, 1.0 / (blocksX / uAspectRatio));
                    vec2 gridRC = floor(rcCoord / gridSize) * gridSize + gridSize * 0.5;
                    vec2 gridUV = (uSTMatrix * vec4(gridRC, 0.0, 1.0)).xy;
                    uvCoord = mix(uvCoord, gridUV, 0.95);
                    rcCoord = mix(rcCoord, gridRC, 0.95);
                }

                ${if (variant.includeChromaticAberration) """
                vec4 color;
                {
                    vec2 center = vec2(0.5);
                    vec2 dir = rcCoord - center;
                    float dist = length(dir);
                    float offset = pow(max(dist, 1e-6), 1.5) * uChromaticAberration * 0.08;
                    vec2 baseR = (uLensCorrEnabled > 0.5) ? lensCorrectedUv(baseUv, uLensTcaRed) : (rcCoord + dir * offset);
                    vec2 baseB = (uLensCorrEnabled > 0.5) ? lensCorrectedUv(baseUv, uLensTcaBlue) : (rcCoord - dir * offset);
                    vec2 rCoord = (uLensCorrEnabled > 0.5) ? baseR : (uSTMatrix * vec4(baseR, 0.0, 1.0)).xy;
                    vec2 bCoord = (uLensCorrEnabled > 0.5) ? baseB : (uSTMatrix * vec4(baseB, 0.0, 1.0)).xy;
                    float r = samplePreviewSource(rCoord).r;
                    vec4 centerSample = samplePreviewSource(uvCoord);
                    float g = centerSample.g;
                    float b = samplePreviewSource(bCoord).b;
                    float a = centerSample.a;
                    color = vec4(r, g, b, a);
                    if (uLensCorrEnabled > 0.5) {
                        color.rgb *= lensVignetteGain(baseUv);
                    }
                }
                """ else """
                vec4 color = samplePreviewSource(uvCoord);
                if (uLensCorrEnabled > 0.5) {
                    vec2 uvR = lensCorrectedUv(baseUv, uLensTcaRed);
                    vec2 uvB = lensCorrectedUv(baseUv, uLensTcaBlue);
                    color.r = samplePreviewSource(uvR).r;
                    color.b = samplePreviewSource(uvB).b;
                    color.rgb *= lensVignetteGain(baseUv);
                }
                """}

                ${if (variant.includeLiteClarity) "float previewSourceLuma = getLuma(color.rgb);" else ""}

                if (${if (variant.includeColorRecipe) "uColorRecipeEnabled" else "false"}) {
                    ${op(RecipeOps.EXPOSURE, """
                    if (abs(uExposure) > 0.001) {
                        color.rgb = applyExposureInLinearSpace(color.rgb, uExposure);
                        color.rgb = sanitizeColor(color.rgb);
                    }
                    """)}

                    ${if (variant.includeShadowsHighlights) """
                    if (uToneBaseOnly != 0) {
                        fragColor = vec4(
                            shLogLuminance(srgbToLinear(max(color.rgb, 0.0))),
                            0.0,
                            0.0,
                            1.0
                        );
                        return;
                    }
                    color.rgb = linearToSrgb(applyShadowsHighlightsLinear(
                        srgbToLinear(max(color.rgb, 0.0)),
                        vOutputCoord
                    ));
                    color.rgb = sanitizeColor(color.rgb);
                    """ else ""}

                    ${op(RecipeOps.CONTRAST, """
                    color.rgb = applyContrastSCurve(color.rgb, uContrast);
                    color.rgb = sanitizeColor(color.rgb);
                    """)}

                    ${op(RecipeOps.BASIC_TONE, """
                    color.rgb = applyBasicToneLut(color.rgb);
                    color.rgb = sanitizeColor(color.rgb);
                    """)}

                    ${op(RecipeOps.WHITE_BALANCE, """
                    color.r += uTemperature * 0.1;
                    color.b -= uTemperature * 0.1;
                    color.g -= uTint * 0.05;
                    color.rgb = sanitizeColor(color.rgb);
                    """)}

                    float luma = getLuma(color.rgb);

                    if (${if (variant.recipeOps and RecipeOps.SATURATION != 0) "abs(uSaturation - 1.0) > 0.001" else "false"}) {
                        luma = dot(color.rgb, W);
                        color.rgb = mix(vec3(luma), color.rgb, uSaturation);
                        color.rgb = sanitizeColor(color.rgb);
                    }

                    if (abs(uVibrance) > 0.001) {
                        color.rgb = applyOklchDensity(color.rgb, uVibrance);
                        color.rgb = sanitizeColor(color.rgb);
                    }

                    ${op(RecipeOps.PRIMARY_CALIBRATION, """
                    color.rgb = applyPrimaryCalibration(color.rgb);
                    color.rgb = sanitizeColor(color.rgb);
                    """)}

                    ${if (variant.includeLchMixer) """
                    color.rgb = applyLchColorMixer(color.rgb);
                    color.rgb = sanitizeColor(color.rgb);
                    """ else ""}

                    ${op(RecipeOps.GRADING, """
                    color.rgb = applyThreeWayColorGrading(
                        color.rgb,
                        uGradingHues,
                        uGradingAmounts,
                        uGradingLuminances,
                        uGradingBalance,
                        uGradingBlending,
                        W
                    );
                    color.rgb = sanitizeColor(color.rgb);
                    """)}

                    ${op(RecipeOps.FADE, """
                    if (uFade > 0.001) {
                        float fadeAmount = uFade * 0.3;
                        color.rgb = mix(color.rgb, vec3(0.5), fadeAmount) + fadeAmount * 0.1;
                        color.rgb = sanitizeColor(color.rgb);
                    }
                    """)}

                    ${op(RecipeOps.BLEACH_BYPASS, """
                    if (uBleachBypass > 0.001) {
                        luma = dot(color.rgb, W);
                        vec3 desaturated = mix(color.rgb, vec3(luma), 0.6);
                        desaturated = (desaturated - 0.5) * 1.3 + 0.5;
                        desaturated.r *= 0.95;
                        desaturated.g *= 1.02;
                        desaturated.b *= 1.05;
                        color.rgb = mix(color.rgb, desaturated, uBleachBypass);
                        color.rgb = sanitizeColor(color.rgb);
                    }
                    """)}

                    ${op(RecipeOps.FLASH, """
                    if (uFlash > 0.001) {
                        color.rgb = applyDirectFlash(color.rgb, vTexCoord, uAspectRatio, uFlash);
                        color.rgb = sanitizeColor(color.rgb);
                    }
                    """)}

                    ${op(RecipeOps.VIGNETTE, """
                    if (abs(uVignette) > 0.001) {
                        float dist = distance(vTexCoord, vec2(0.5));
                        float vignetteMask = smoothstep(0.8, 0.3, dist);
                        if (uVignette < 0.0) {
                            color.rgb *= mix(0.01, 1.0, vignetteMask) * abs(uVignette) + (1.0 + uVignette);
                        } else {
                            color.rgb = mix(color.rgb, vec3(1.0), (1.0 - vignetteMask) * uVignette);
                        }
                        color.rgb = sanitizeColor(color.rgb);
                    }
                    """)}

                    ${op(RecipeOps.NOISE, """
                    if (uNoise > 0.001) {
                        vec2 seedOffset = vec2(fract(uNoiseSeed * 1.234), fract(uNoiseSeed * 3.456));
                        vec2 noiseCoord = uvCoord * 800.0 + seedOffset * 100.0;
                        float lumNoise = fract(sin(dot(noiseCoord, vec2(12.9898, 78.233))) * 43758.5453);
                        lumNoise = (lumNoise - 0.5) * 2.0;
                        float colorNoiseR = fract(sin(dot(noiseCoord + vec2(1.1, 2.2), vec2(39.346, 11.135))) * 43758.5453);
                        float colorNoiseG = fract(sin(dot(noiseCoord + vec2(3.3, 4.4), vec2(73.156, 52.235))) * 43758.5453);
                        float colorNoiseB = fract(sin(dot(noiseCoord + vec2(5.5, 6.6), vec2(27.423, 83.136))) * 43758.5453);
                        vec3 colorNoise = (vec3(colorNoiseR, colorNoiseG, colorNoiseB) - 0.5) * 2.0;
                        luma = dot(color.rgb, W);
                        float noiseMask = mix(0.5, 1.0, 1.0 - abs(luma - 0.5) * 1.5);
                        vec3 finalNoise = mix(vec3(lumNoise), mix(vec3(lumNoise), colorNoise, 0.7), 0.8);
                        color.rgb += finalNoise * uNoise * max(0.0, noiseMask);
                        color.rgb = sanitizeColor(color.rgb);
                    }
                    """)}

                    color.rgb = sanitizeColor(color.rgb);
                }

                // Independent lighting, bokeh, portrait texture, Zero-DCE, Neural WB & linear grading stages
                // (must run even when color recipe sliders are at default values).
                if (uVLightEnabled > 0.5) {
                    float cY = getLuma(samplePreviewSource(uvCoord).rgb);
                    float rY = getLuma(samplePreviewSource(uvCoord + vec2(uTexelSize.x * 2.0, 0.0)).rgb);
                    float dY = getLuma(samplePreviewSource(uvCoord + vec2(0.0, uTexelSize.y * 2.0)).rgb);
                    vec3 vLit = applyVirtualLightingLinear(
                        srgbToLinear(max(color.rgb, vec3(0.0))),
                        uvCoord,
                        vec3(rY - cY, dY - cY, cY)
                    );
                    color.rgb = sanitizeColor(linearToSrgb(vLit));
                } else if (uSubjectMaskEnabled > 0.5 || uSubjectBgFalloff > 0.001) {
                    vec3 vLit = applySubjectAwareSeparation(
                        srgbToLinear(max(color.rgb, vec3(0.0))),
                        uvCoord,
                        0.14,
                        0.18
                    );
                    color.rgb = sanitizeColor(linearToSrgb(vLit));
                }

                if (uVintageBokehProfile != 0 && uVintageBokehStrength > 0.001) {
                    color.rgb = sanitizeColor(applyVintageBokehPreview(color.rgb, uvCoord, uTexelSize));
                }

                if (uCbEnabled > 0.5 || uCsEnabled > 0.5 ||
                    uSciAcesRgc > 0.5 || uSciCat16 > 0.005 || uSciLensMatch > 0.5 ||
                    uSciSkinAnchor > 0.005 || uSciHighlightRoll > 0.005 || uSciFpeDye > 0.005 ||
                    uFilmPcgGrain > 0.001 || uFilmHalation > 0.001 ||
                    uProMistAmount > 0.001 || uAnamorphicStreak > 0.001 ||
                    uZeroDceEnabled > 0.5 || uNeuralWbEnabled > 0.5 ||
                    uPortraitSkinEvenness > 0.001 || uSubjectDetailPop > 0.001 || uSkinToneHarmonize > 0.001 ||
                    dot(abs(uWaveletBands), vec3(1.0)) > 0.001) {
                    bool needsPortrait = uPortraitSkinEvenness > 0.001 || uSubjectDetailPop > 0.001 || uSkinToneHarmonize > 0.001;
                    bool needsWavelet = dot(abs(uWaveletBands), vec3(1.0)) > 0.001;
                    bool needsFine = needsPortrait || needsWavelet || uAnamorphicStreak > 0.001;
                    bool needsMed = needsPortrait || needsWavelet || uProMistAmount > 0.001 || uAnamorphicStreak > 0.001;
                    bool needsCoarse = needsWavelet || uFilmHalation > 0.001;
                    vec3 lin = srgbToLinear(max(color.rgb, vec3(0.0)));
                    vec3 nFine = lin;
                    if (needsFine) {
                        nFine = 0.25 * (
                            srgbToLinear(max(samplePreviewSource(uvCoord + vec2( uTexelSize.x, 0.0)).rgb, vec3(0.0))) +
                            srgbToLinear(max(samplePreviewSource(uvCoord + vec2(-uTexelSize.x, 0.0)).rgb, vec3(0.0))) +
                            srgbToLinear(max(samplePreviewSource(uvCoord + vec2(0.0,  uTexelSize.y)).rgb, vec3(0.0))) +
                            srgbToLinear(max(samplePreviewSource(uvCoord + vec2(0.0, -uTexelSize.y)).rgb, vec3(0.0)))
                        );
                    }
                    vec3 nMed = lin;
                    if (needsMed) {
                        nMed = 0.25 * (
                            srgbToLinear(max(samplePreviewSource(uvCoord + vec2( uTexelSize.x * 2.5, 0.0)).rgb, vec3(0.0))) +
                            srgbToLinear(max(samplePreviewSource(uvCoord + vec2(-uTexelSize.x * 2.5, 0.0)).rgb, vec3(0.0))) +
                            srgbToLinear(max(samplePreviewSource(uvCoord + vec2(0.0,  uTexelSize.y * 2.5)).rgb, vec3(0.0))) +
                            srgbToLinear(max(samplePreviewSource(uvCoord + vec2(0.0, -uTexelSize.y * 2.5)).rgb, vec3(0.0)))
                        );
                    }
                    vec3 nCoarse = lin;
                    if (needsCoarse) {
                        nCoarse = 0.25 * (
                            srgbToLinear(max(samplePreviewSource(uvCoord + vec2( uTexelSize.x * 5.0,  uTexelSize.y * 5.0)).rgb, vec3(0.0))) +
                            srgbToLinear(max(samplePreviewSource(uvCoord + vec2(-uTexelSize.x * 5.0,  uTexelSize.y * 5.0)).rgb, vec3(0.0))) +
                            srgbToLinear(max(samplePreviewSource(uvCoord + vec2( uTexelSize.x * 5.0, -uTexelSize.y * 5.0)).rgb, vec3(0.0))) +
                            srgbToLinear(max(samplePreviewSource(uvCoord + vec2(-uTexelSize.x * 5.0, -uTexelSize.y * 5.0)).rgb, vec3(0.0)))
                        );
                    }
                    lin = applyZeroDceNightCurve(lin);
                    lin = applyNeuralWhiteBalanceLinear(lin);
                    lin = applyColorBalanceRgbLinear(lin);
                    lin = applyColorSliceLinear(lin);
                    lin = applyColorSciencePipelineLinear(lin);
                    if (needsPortrait) lin = applyNaturalPortraitTextureLinear(lin, nFine, nMed, uvCoord);
                    if (needsWavelet) lin = applyWaveletMicroContrast(lin, nFine, nMed, nCoarse);
                    if (uProMistAmount > 0.001 || uAnamorphicStreak > 0.001) lin = applyOpticalFiltersLinear(lin, nMed, nFine);
                    if (uFilmPcgGrain > 0.001 || uFilmHalation > 0.001) lin = applyFilmGrainAndHalationLinear(lin, gl_FragCoord.xy, nCoarse);
                    color.rgb = sanitizeColor(linearToSrgb(lin));
                }

                if (uAnalogMode != 0 && uAnalogIntensity > 0.01) {
                    color.rgb = sanitizeColor(applyAnalogCreativeMode(color.rgb, uvCoord, gl_FragCoord.xy, uTexelSize));
                }

                if (uCurveEnabled) {
                    vec3 clamped = clamp(color.rgb, 0.0, 1.0);
                    float r = texture(uCurveTexture, vec2(clamped.r, 0.5)).r;
                    float g = texture(uCurveTexture, vec2(clamped.g, 0.5)).g;
                    float b = texture(uCurveTexture, vec2(clamped.b, 0.5)).b;
                    color.rgb = sanitizeColor(vec3(r, g, b));
                }


                ${if (variant.includePreLogFilmGrain) """
                if (uFilmGrain > 0.001) {
                    color.rgb = applyDensityFilmGrain(
                        color.rgb,
                        gl_FragCoord.xy,
                        uFilmGrain,
                        uFilmGrainSeed,
                        uFilmGrainPixelScale
                    );
                    color.rgb = sanitizeColor(color.rgb);
                }
                """ else ""}

                ${if (variant.includeVideoLog) """
                if (uVideoLogEnabled) {
                    vec3 linearColor = srgbToLinear(max(color.rgb, vec3(0.0)));
                    linearColor = prepareLogLinearInput(linearColor);
                    vec3 outputColorSpace = applyLutColorSpace(linearColor, uVideoColorSpace);
                    color.rgb = sanitizeColor(applyLutCurve(outputColorSpace, uVideoLogCurve));
                }
                """ else ""}

                if (uLutEnabled && uLutIntensity > 0.0) {
                    vec3 lutInColor;
                    float effectiveLutIntensity = uLutIntensity;
                    if (uVideoLogEnabled) {
                        lutInColor = color.rgb;
                    } else {
                        vec3 linearRGB = srgbToLinear(max(color.rgb, vec3(0.0)));
                        effectiveLutIntensity *= lutMaskWeight(uLutMaskType, linearRGB);
                        ${if (needsLogInput) "linearRGB = prepareLutLinearInput(linearRGB, uLutCurve);" else ""}
                        vec3 colorSpaceRGB = applyLutColorSpace(linearRGB, uLutColorSpace);
                        lutInColor = applyLutCurve(colorSpaceRGB, uLutCurve);
                    }
                    vec4 lutColor = sampleLutTetrahedral(lutInColor);
                    // 保留大于 1.0 的混合权重，沿 LUT 色差外推以支持最高 200% 强度。
                    color.rgb = mix(color.rgb, lutColor.rgb, effectiveLutIntensity);
                    color.rgb = sanitizeColor(color.rgb);
                }

                ${if (variant.includeSpatialRecipeEffects) """
                if (uSoftLight > 0.0) {
                    vec3 softBlur = texture(uSoftLightTexture, uvCoord).rgb;
                    vec3 screen = vec3(1.0) - (vec3(1.0) - color.rgb) * (vec3(1.0) - softBlur);
                    vec3 softGlow = mix(color.rgb, screen, 0.42);
                    color.rgb = mix(color.rgb, softGlow, uSoftLight * 0.75);
                    float softLuma = dot(softBlur, W);
                    color.rgb += vec3(softLuma) * (uSoftLight * 0.025);
                    color.rgb = (color.rgb - 0.5) * (1.0 - uSoftLight * 0.05) + 0.5;
                    color.rgb = sanitizeColor(color.rgb);
                }
                """ else ""}

                ${if (variant.includeSharpening) """
                // 锐度是色彩配方的最终 sRGB 空间操作。邻域只用于提取亮度细节，
                // 调整量直接叠加到完成曲线、LUT 与空间效果后的 sRGB 结果。
                if (uColorRecipeEnabled && abs(uSharpening) > 0.0001) {
                    vec2 rawDx = vec2(uTexelSize.x, 0.0);
                    vec2 rawDy = vec2(0.0, uTexelSize.y);
                    float centerLuma = getLuma(samplePreviewSource(uvCoord).rgb);
                    float neighborLuma = 0.0;
                    neighborLuma += getLuma(samplePreviewSource(
                        (uSTMatrix * vec4(rcCoord - rawDx, 0.0, 1.0)).xy
                    ).rgb);
                    neighborLuma += getLuma(samplePreviewSource(
                        (uSTMatrix * vec4(rcCoord + rawDx, 0.0, 1.0)).xy
                    ).rgb);
                    neighborLuma += getLuma(samplePreviewSource(
                        (uSTMatrix * vec4(rcCoord - rawDy, 0.0, 1.0)).xy
                    ).rgb);
                    neighborLuma += getLuma(samplePreviewSource(
                        (uSTMatrix * vec4(rcCoord + rawDy, 0.0, 1.0)).xy
                    ).rgb);
                    float delta = centerLuma - neighborLuma * 0.25;
                    float detail = sign(delta) * max(abs(delta) - 0.005, 0.0);
                    float sharpeningStrength = uSharpening > 0.0
                        ? uSharpening * 2.0
                        : uSharpening;
                    color.rgb = sanitizeColor(color.rgb + vec3(detail * sharpeningStrength));
                }
                """ else ""}

                // Preview-only stand-ins, in the order of the full post-process chain.
                ${if (variant.includeLiteClarity) """
                color.rgb = sanitizeColor(applyPreviewClarity(color.rgb, previewSourceLuma, uvCoord));
                """ else ""}
                ${if (variant.includeLiteSoftLight) """
                color.rgb = sanitizeColor(applyPreviewSoftLight(clamp(color.rgb, 0.0, 1.0), uvCoord));
                """ else ""}
                ${if (variant.includeLiteBloom) """
                color.rgb = sanitizeColor(applyPreviewBloom(clamp(color.rgb, 0.0, 1.0), uvCoord));
                """ else ""}
                ${if (variant.includeLiteRedHalation) """
                color.rgb = sanitizeColor(applyPreviewRedHalation(clamp(color.rgb, 0.0, 1.0), uvCoord));
                """ else ""}
                ${if (variant.includeFinalFilmGrain) """
                if (uFilmGrain > 0.001) {
                    color.rgb = applyPreviewFilmGrain(
                        clamp(color.rgb, 0.0, 1.0),
                        gl_FragCoord.xy,
                        uFilmGrain,
                        uFilmGrainSeed,
                        uFilmGrainPixelScale
                    );
                }
                """ else ""}

                if (uFocusPeakingEnabled > 0.5) {
                    vec4 fpEdges = vec4(
                        getLuma(samplePreviewSource(uvCoord + vec2(-uTexelSize.x, 0.0)).rgb),
                        getLuma(samplePreviewSource(uvCoord + vec2( uTexelSize.x, 0.0)).rgb),
                        getLuma(samplePreviewSource(uvCoord + vec2(0.0, -uTexelSize.y)).rgb),
                        getLuma(samplePreviewSource(uvCoord + vec2(0.0,  uTexelSize.y)).rgb)
                    );
                    color.rgb = applyFocusPeakingOverlay(color.rgb, fpEdges);
                }
                color.rgb = applyCinemaMonitoringOverlay(clamp(sanitizeColor(color.rgb), 0.0, 1.0), gl_FragCoord.xy);
                fragColor = vec4(clamp(color.rgb, 0.0, 1.0), color.a);
            }
        """.trimIndent().trimStart()
    }

}
