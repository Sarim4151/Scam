package com.hinnka.mycamera.camera

import com.hinnka.mycamera.processor.MgcRawMaxMode
import com.hinnka.mycamera.data.UserPreferences
import com.hinnka.mycamera.raw.RawOutputUpscaleMode

/** One sensor burst, not rendered source photos. User preferences and preview state stay unchanged. */
internal fun CameraState.forRawNightBurst(frames: Int): CameraState {
    require(useRaw && isRawSupported && isRawMultiFrameSupported && flashMode == 0)
    require(frames in 3..15)
    return copy(
        multiFrameOutputScale = 1f,
        photoFinishUpscaleEnabled = false,
        hdrPlusFrameCount = frames,
        hdrPlusMergeMode = MgcRawMaxMode.HDR_PLUS_INSPIRED,
        hdrPlusBracketExposureEnabled = false,
        useLivePhoto = false,
        useMultipleExposure = false,
        burstCapturing = false,
        hdrBracketCapturing = false,
        hdrBracketFrameCount = 0,
    )
}

/** Keep the RAW Night finish at native sensor resolution. RAISR independently pins
 * rendering to 2x, so capture state and rendering preferences must agree.
 * Only the immutable shot snapshot changes; persisted Pro preferences stay intact.
 */
internal fun UserPreferences.forRawNightProcessing(): UserPreferences = copy(
    rawMaxOutputScale = 1f,
    rawOutputUpscaleMode = RawOutputUpscaleMode.LANCZOS3,
    photoFinishUpscale = false,
    enhancedZoomEnabled = false,
)
