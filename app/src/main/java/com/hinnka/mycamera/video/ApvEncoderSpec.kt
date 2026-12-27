package com.hinnka.mycamera.video

import android.content.Context

/**
 * Registry for the bundled Vulkan APV (Advanced Professional Video) 10-bit SPIR-V compute
 * shaders extracted under `assets/spirv/apv/`.
 */
object ApvEncoderSpec {
    enum class ShaderAsset(val assetPath: String) {
        DCT_QUANT_P010("spirv/apv/dct_quant_p010.spv"),
        DCT_QUANT_P210("spirv/apv/dct_quant_p210.spv"),
        ENTROPY_COUNT("spirv/apv/entropy_count.spv"),
        ENTROPY_WRITE("spirv/apv/entropy_write.spv"),
        ENTROPY_ZERO("spirv/apv/entropy_zero.spv"),
        LAYOUT("spirv/apv/layout.spv"),
    }

    enum class ChromaFormat(val label: String) {
        P010_420_10BIT("4:2:0 10-bit (P010)"),
        P210_422_10BIT("4:2:2 10-bit (P210)"),
    }

    fun areShadersBundled(context: Context): Boolean = runCatching {
        ShaderAsset.entries.all { shader ->
            context.assets.open(shader.assetPath).use { it.available() > 0 }
        }
    }.getOrDefault(false)

    fun loadShaderBytes(context: Context, shader: ShaderAsset): ByteArray? = runCatching {
        context.assets.open(shader.assetPath).use { it.readBytes() }
    }.getOrNull()
}
