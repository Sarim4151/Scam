package com.hinnka.mycamera.lut

import android.opengl.GLES30
import com.hinnka.mycamera.utils.PLog

internal data class ColorPassLocations(
    val programId: Int,
    val uMVPMatrixLocation: Int,
    val uSTMatrixLocation: Int,
    val uCameraTextureLocation: Int,
    val uEnginePreviewLutLocation: Int,
    val uLutTextureLocation: Int,
    val uLutSizeLocation: Int,
    val uLutIntensityLocation: Int,
    val uLutEnabledLocation: Int,
    val uLutMaskTypeLocation: Int,
    val uLutCurveLocation: Int,
    val uLutColorSpaceLocation: Int,
    val uVideoLogEnabledLocation: Int,
    val uVideoLogCurveLocation: Int,
    val uVideoColorSpaceLocation: Int,
    val uInverseAcr3TextureLocation: Int,
    val uColorRecipeEnabledLocation: Int,
    val uExposureLocation: Int,
    val uContrastLocation: Int,
    val uSaturationLocation: Int,
    val uTemperatureLocation: Int,
    val uTintLocation: Int,
    val uFadeLocation: Int,
    val uVibranceLocation: Int,
    val uHighlightsLocation: Int,
    val uShadowsLocation: Int,
    val uToneBaseOnlyLocation: Int,
    val uSharpeningLocation: Int,
    val uFilmGrainLocation: Int,
    val uFilmGrainSeedLocation: Int,
    val uFilmGrainPixelScaleLocation: Int,
    val uBasicToneLutLocation: Int,
    val uBasicToneIntensityLocation: Int,
    val uVignetteLocation: Int,
    val uFlashLocation: Int,
    val uBleachBypassLocation: Int,
    val uChromaticAberrationLocation: Int,
    val uNoiseLocation: Int,
    val uNoiseSeedLocation: Int,
    val uLowResLocation: Int,
    val uAspectRatioLocation: Int,
    val uGradingHuesLocation: Int,
    val uGradingAmountsLocation: Int,
    val uGradingLuminancesLocation: Int,
    val uGradingBalanceLocation: Int,
    val uGradingBlendingLocation: Int,
    val uLchHueAdjustmentsLocation: Int,
    val uLchChromaAdjustmentsLocation: Int,
    val uLchLightnessAdjustmentsLocation: Int,
    val uPrimaryCalibrationMatrixLocation: Int,
    val uCropRectLocation: Int,
    val uTexelSizeLocation: Int,
    val uCurveTextureLocation: Int,
    val uCurveEnabledLocation: Int,
    val uPreviewBlurLocation: Int,
    val uPreviewClarityLocation: Int,
    val uPreviewSoftLightLocation: Int,
    val uPreviewBloomLocation: Int,
    val uPreviewRedHalationLocation: Int,
    val aPositionLocation: Int,
    val aTexCoordLocation: Int,
    val previewBlur: Boolean,
)

internal class PreviewColorProgramCache {
    private val programs = mutableMapOf<PreviewColorShaderVariant, ColorPassLocations>()
    private val logInput = LogInputGl()

    fun bindLogInput(locations: ColorPassLocations) {
        logInput.bind(locations.uInverseAcr3TextureLocation, textureUnit = 4)
    }

    fun get(variant: PreviewColorShaderVariant): ColorPassLocations? {
        programs[variant]?.let { return it }

        val vertexShader = GlUtils.compileShader(GLES30.GL_VERTEX_SHADER, Shaders.VERTEX_SHADER)
        val fragmentShader = GlUtils.compileShader(
            GLES30.GL_FRAGMENT_SHADER,
            PreviewColorShader.source(variant)
        )
        if (vertexShader == 0 || fragmentShader == 0) {
            PLog.e(TAG, "Failed to compile preview color shader: $variant")
            if (vertexShader != 0) GLES30.glDeleteShader(vertexShader)
            if (fragmentShader != 0) GLES30.glDeleteShader(fragmentShader)
            return null
        }

        val programId = GlUtils.linkProgram(vertexShader, fragmentShader)
        GLES30.glDeleteShader(vertexShader)
        GLES30.glDeleteShader(fragmentShader)
        if (programId == 0) {
            PLog.e(TAG, "Failed to link preview color shader: $variant")
            return null
        }

        val locations = queryLocations(programId, variant)
        programs[variant] = locations
        PLog.d(TAG, "Compiled preview color shader variant: $variant")
        return locations
    }

    fun release() {
        logInput.release()
        programs.values.forEach { GlUtils.deleteProgram(it.programId) }
        programs.clear()
    }

    fun reset() {
        logInput.reset()
        programs.clear()
    }

    private fun queryLocations(program: Int, variant: PreviewColorShaderVariant): ColorPassLocations {
        return ColorPassLocations(
            programId = program,
            uMVPMatrixLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uMVPMatrix"),
            uSTMatrixLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uSTMatrix"),
            uCameraTextureLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uCameraTexture"),
            uEnginePreviewLutLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uEnginePreviewLut"),
            uLutTextureLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uLutTexture"),
            uLutSizeLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uLutSize"),
            uLutIntensityLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uLutIntensity"),
            uLutEnabledLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uLutEnabled"),
            uLutMaskTypeLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uLutMaskType"),
            uLutCurveLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uLutCurve"),
            uLutColorSpaceLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uLutColorSpace"),
            uVideoLogEnabledLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uVideoLogEnabled"),
            uVideoLogCurveLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uVideoLogCurve"),
            uVideoColorSpaceLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uVideoColorSpace"),
            uInverseAcr3TextureLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uInverseAcr3Texture"),
            uColorRecipeEnabledLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uColorRecipeEnabled"),
            uExposureLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uExposure"),
            uContrastLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uContrast"),
            uSaturationLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uSaturation"),
            uTemperatureLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uTemperature"),
            uTintLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uTint"),
            uFadeLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uFade"),
            uVibranceLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uVibrance"),
            uHighlightsLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uHighlights"),
            uShadowsLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uShadows"),
            uToneBaseOnlyLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uToneBaseOnly"),
            uSharpeningLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uSharpening"),
            uFilmGrainLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uFilmGrain"),
            uFilmGrainSeedLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uFilmGrainSeed"),
            uFilmGrainPixelScaleLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uFilmGrainPixelScale"),
            uBasicToneLutLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uBasicToneLut"),
            uBasicToneIntensityLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uBasicToneIntensity"),
            uVignetteLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uVignette"),
            uFlashLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uFlash"),
            uBleachBypassLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uBleachBypass"),
            uChromaticAberrationLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uChromaticAberration"),
            uNoiseLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uNoise"),
            uNoiseSeedLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uNoiseSeed"),
            uLowResLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uLowRes"),
            uAspectRatioLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uAspectRatio"),
            uGradingHuesLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uGradingHues"),
            uGradingAmountsLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uGradingAmounts"),
            uGradingLuminancesLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(
                program,
                "uGradingLuminances",
            ),
            uGradingBalanceLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uGradingBalance"),
            uGradingBlendingLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uGradingBlending"),
            uLchHueAdjustmentsLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uLchHueAdjustments"),
            uLchChromaAdjustmentsLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uLchChromaAdjustments"),
            uLchLightnessAdjustmentsLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uLchLightnessAdjustments"),
            uPrimaryCalibrationMatrixLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uPrimaryCalibrationMatrix"),
            uCropRectLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uCropRect"),
            uTexelSizeLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uTexelSize"),
            uCurveTextureLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uCurveTexture"),
            uCurveEnabledLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uCurveEnabled"),
            uPreviewBlurLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uPreviewBlur"),
            uPreviewClarityLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uPreviewClarity"),
            uPreviewSoftLightLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uPreviewSoftLight"),
            uPreviewBloomLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uPreviewBloom"),
            uPreviewRedHalationLocation = com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uPreviewRedHalation"),
            aPositionLocation = GLES30.glGetAttribLocation(program, "aPosition"),
            aTexCoordLocation = GLES30.glGetAttribLocation(program, "aTexCoord"),
            previewBlur = variant.includePreviewBlur,
        )
    }

    private companion object {
        const val TAG = "PreviewColorProgram"
    }
}
