package com.hinnka.mycamera.video

import com.hinnka.mycamera.camera.DeviceCapabilityProfile

/**
 * Queries DeviceCapabilityProfile for 10-bit HEVC HLG / Rec.2020 support and max hardware bitrate.
 */
object ProVideoCapabilityHelper {
    data class VideoCapabilitySummary(
        val supports10BitHlg: Boolean,
        val maxBitrateMbps: Int,
        val maxFps: Int,
        val supports4k60: Boolean,
    )

    fun query(): VideoCapabilitySummary {
        val profile = DeviceCapabilityProfile.current()
        val video = profile?.displayAndEncoder
        val maxMbps = ((video?.maxHevcBitrateBps ?: 60_000_000) / 1_000_000).coerceIn(25, 200)
        val maxFps = profile?.lenses?.flatMap { it.highSpeedFpsRanges }?.maxOfOrNull { it.upper } ?: 60
        return VideoCapabilitySummary(
            supports10BitHlg = video?.supportsHevc10Bit == true,
            maxBitrateMbps = maxMbps,
            maxFps = maxFps,
            supports4k60 = (video?.maxHevcWidth ?: 0) >= 3840 && (video?.maxHevcFps ?: 0) >= 60,
        )
    }
}
