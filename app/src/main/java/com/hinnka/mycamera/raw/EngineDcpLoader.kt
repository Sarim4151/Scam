package com.hinnka.mycamera.raw

import android.content.Context
import com.hinnka.mycamera.utils.PLog
import java.util.concurrent.ConcurrentHashMap

/**
 * Loads and caches built-in asset DCP profiles for rendering engines that blend
 * camera-specific DCP colorimetry with custom linear tone/gamut shaders.
 */
internal object EngineDcpLoader {
    private const val TAG = "EngineDcpLoader"

    data class LoadedDcp(
        val assetPath: String,
        val profile: DcpProfile?,
        val loaded: Boolean,
        val srgbMatrix: FloatArray,
    )

    private val cache = ConcurrentHashMap<String, LoadedDcp>()

    fun getCachedLookTable(assetPath: String): DcpHueSatMap? =
        cache[assetPath]?.profile?.lookTable?.takeIf { it.isValid }

    fun load(
        context: Context,
        assetPath: String,
        id: String,
        fallbackMatrix: FloatArray = RawToneMappingGl.identityMatrix3x3(),
    ): LoadedDcp {
        cache[assetPath]?.let { return it }
        val profile = runCatching {
            val info = DcpInfo(
                id = id,
                nameMap = mapOf("en" to id),
                filePath = assetPath,
                isBuiltIn = true,
                group = DcpProfileGroup.BUILT_IN_STANDARD,
            )
            DcpProfileParser.resolveProfile(context.applicationContext, info)
        }.onFailure { err ->
            PLog.w(TAG, "Failed to load DCP asset $assetPath: ${err.message}")
        }.getOrNull()

        val loaded = profile != null
        // DCP ColorMatrix1/2 maps XYZ_D50 -> raw sensor CameraRGB. Multiplying linear sRGB/Display P3
        // pixels by inv(ColorMatrix) -> sRGB treats already-calibrated display RGB as raw sensor RGB
        // and severely skews hue/saturation in both Pro mode viewfinder and saved photos.
        // Keep the loaded DCP profile cached (loaded = true) and apply the clean sRGB/P3-domain matrix.
        val matrix = fallbackMatrix.copyOf()

        return LoadedDcp(
            assetPath = assetPath,
            profile = profile,
            loaded = loaded,
            srgbMatrix = matrix,
        ).also { cache[assetPath] = it }
    }
}
