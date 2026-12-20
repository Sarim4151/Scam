package com.hinnka.mycamera.camera

import com.hinnka.mycamera.data.UserPreferences

/** One sensor burst, not rendered source photos. User preferences and preview state stay unchanged. */
internal fun CameraState.forRawNightBurst(frames: Int): CameraState {
    require(useRaw && isRawSupported && isRawMultiFrameSupported && flashMode == 0)
    require(frames >= 3)
    return copy(
        multiFrameOutputScale = 1f,
        hdrPlusFrameCount = frames,
        hdrPlusBracketExposureEnabled = false,
        useLivePhoto = false,
        useMultipleExposure = false,
        burstCapturing = false,
        hdrBracketCapturing = false,
        hdrBracketFrameCount = 0,
    )
}

/** Keep the RAW Night finish at native sensor resolution.
 * Persisted Pro preferences stay intact.
 */
internal fun UserPreferences.forRawNightProcessing(): UserPreferences = this
