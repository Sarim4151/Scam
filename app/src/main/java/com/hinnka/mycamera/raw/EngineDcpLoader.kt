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
        val matrix = profile?.let { dcp ->
            // Derive a normalized XYZ/sRGB-safe 3x3 tint/matrix from ColorMatrix1 when available,
            // falling back cleanly to the provided matrix if invalid.
            val cm = dcp.colorMatrix2 ?: dcp.colorMatrix1
            if (cm != null && cm.size == 9 && cm.all { it.isFinite() }) {
                val inv = RawToneMappingGl.invertMatrix3x3(cm)
                if (inv != null) {
                    val xyzToSrgb = RawToneMappingGl.computeXyzD50ToGamut(ColorSpace.SRGB)
                    if (xyzToSrgb != null) {
                        val derived = RawToneMappingGl.multiplyMatrix3x3(xyzToSrgb, inv)
                        // Normalize neutral white gain so D65/D50 stays balanced
                        val row0 = derived[0] + derived[1] + derived[2]
                        val row1 = derived[3] + derived[4] + derived[5]
                        val row2 = derived[6] + derived[7] + derived[8]
                        if (row0 > 0.1f && row1 > 0.1f && row2 > 0.1f) {
                            floatArrayOf(
                                derived[0] / row0, derived[1] / row0, derived[2] / row0,
                                derived[3] / row1, derived[4] / row1, derived[5] / row1,
                                derived[6] / row2, derived[7] / row2, derived[8] / row2,
                            )
                        } else fallbackMatrix
                    } else fallbackMatrix
                } else fallbackMatrix
            } else fallbackMatrix
        } ?: fallbackMatrix

        return LoadedDcp(
            assetPath = assetPath,
            profile = profile,
            loaded = loaded,
            srgbMatrix = matrix,
        ).also { cache[assetPath] = it }
    }
}
