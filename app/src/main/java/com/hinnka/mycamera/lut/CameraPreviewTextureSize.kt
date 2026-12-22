package com.hinnka.mycamera.lut

import android.util.Size
import com.hinnka.mycamera.camera.DeviceCapabilityProfile

/** Fits the complete source into the dynamic RAM-scaled preview budget without upscaling or changing orientation. */
internal fun cameraPreviewTextureSize(width: Int, height: Int): Size {
    require(width > 0 && height > 0)
    val maxLong = DeviceCapabilityProfile.recommendedPreviewTextureLongEdge()
    val maxShort = (maxLong * 9L / 16L).toInt().coerceAtLeast(1)
    val longEdge = maxOf(width, height)
    val shortEdge = minOf(width, height)
    if (longEdge <= maxLong && shortEdge <= maxShort) return Size(width, height)
    val outputLong: Int
    val outputShort: Int
    if (longEdge.toLong() * maxShort > shortEdge.toLong() * maxLong) {
        outputLong = maxLong
        outputShort = (shortEdge.toLong() * maxLong / longEdge).toInt().coerceAtLeast(1)
    } else {
        outputShort = maxShort
        outputLong = (longEdge.toLong() * maxShort / shortEdge).toInt().coerceAtLeast(1)
    }
    return if (width >= height) Size(outputLong, outputShort) else Size(outputShort, outputLong)
}
