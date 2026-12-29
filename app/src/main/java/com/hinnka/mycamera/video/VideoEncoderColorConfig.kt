package com.hinnka.mycamera.video

import android.media.MediaCodecInfo
import android.media.MediaFormat
import com.hinnka.mycamera.raw.ColorSpace

enum class VideoEncodedColorPipeline {
    SDR_DISPLAY,
    CUSTOM_LOG
}

data class VideoEncoderColorRequest(
    val logProfile: VideoLogProfile = VideoLogProfile.OFF,
    val hasActiveLut: Boolean = false
)

data class VideoEncoderColorConfig(
    val pipeline: VideoEncodedColorPipeline,
    val colorStandard: Int?,
    val colorTransfer: Int?,
    val colorRange: Int = MediaFormat.COLOR_RANGE_LIMITED,
    val codecProfile: Int? = null,
    val prefer10BitInputSurface: Boolean = false,
    val debugName: String
) {
    fun applyTo(format: MediaFormat) {
        colorStandard?.let { format.setInteger(MediaFormat.KEY_COLOR_STANDARD, it) }
        colorTransfer?.let { format.setInteger(MediaFormat.KEY_COLOR_TRANSFER, it) }
        format.setInteger(MediaFormat.KEY_COLOR_RANGE, colorRange)
        codecProfile?.let { format.setInteger(MediaFormat.KEY_PROFILE, it) }
    }

    companion object {
        fun sdrDisplay(debugName: String = "sdr-display"): VideoEncoderColorConfig {
            return VideoEncoderColorConfig(
                pipeline = VideoEncodedColorPipeline.SDR_DISPLAY,
                colorStandard = MediaFormat.COLOR_STANDARD_BT709,
                colorTransfer = MediaFormat.COLOR_TRANSFER_SDR_VIDEO,
                colorRange = MediaFormat.COLOR_RANGE_LIMITED,
                codecProfile = null,
                prefer10BitInputSurface = false,
                debugName = debugName
            )
        }
    }
}

fun resolveVideoEncoderColorConfig(
    codecInfo: MediaCodecInfo,
    codecMime: String,
    request: VideoEncoderColorRequest
): VideoEncoderColorConfig {
    val customLogRequested = request.logProfile.isEnabled && !request.hasActiveLut
    if (!customLogRequested) {
        val debugName = if (request.logProfile.isEnabled && request.hasActiveLut) {
            "baked-display-from-log"
        } else {
            "sdr-display"
        }
        return VideoEncoderColorConfig.sdrDisplay(debugName = debugName)
    }

    val colorStandard = resolveContainerColorStandard(request.logProfile.colorSpace)
    val codecProfile = resolve10BitProfile(codecInfo, codecMime)
    return VideoEncoderColorConfig(
        pipeline = VideoEncodedColorPipeline.CUSTOM_LOG,
        colorStandard = colorStandard,
        // Android/ISO container metadata没有 Apple Log / V-Log / LogC4 等传递函数枚举。
        // 为了让播放器不对 Log 视频进行 HDR 色调映射而丢失灰片效果，
        // HLG BT.2020 must carry COLOR_TRANSFER_HLG so HDR players activate HLG tone mapping;
        // other custom Log profiles use SDR transfer to preserve flat log gamut.
        colorTransfer = if (request.logProfile == VideoLogProfile.HLG_BT2020) {
            MediaFormat.COLOR_TRANSFER_HLG
        } else {
            MediaFormat.COLOR_TRANSFER_SDR_VIDEO
        },
        colorRange = MediaFormat.COLOR_RANGE_LIMITED,
        codecProfile = codecProfile,
        prefer10BitInputSurface = codecProfile != null,
        debugName = "custom-log-${request.logProfile.name.lowercase()}"
    )
}

private fun resolve10BitProfile(codecInfo: MediaCodecInfo, codecMime: String): Int? {
    val capabilities = runCatching { codecInfo.getCapabilitiesForType(codecMime) }.getOrNull() ?: return null
    val supportedProfiles = capabilities.profileLevels.map { it.profile }.toSet()
    return when (codecMime) {
        MediaFormat.MIMETYPE_VIDEO_HEVC -> {
            val preferred = listOf(
                MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10,
                MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10,
                MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus,
            )
            preferred.firstOrNull { supportedProfiles.contains(it) }
        }
        MediaFormat.MIMETYPE_VIDEO_AVC -> {
            MediaCodecInfo.CodecProfileLevel.AVCProfileHigh10.takeIf { supportedProfiles.contains(it) }
        }
        "video/apv" -> {
            // Android 16 APV 4:2:2 10-bit profiles (APVProfile422_10 = 1, APVProfile422_10HDR10 = 2)
            supportedProfiles.firstOrNull { it == 1 || it == 2 }
        }
        else -> null
    }
}

private fun resolveContainerColorStandard(colorSpace: ColorSpace): Int {
    return when (colorSpace) {
        ColorSpace.SRGB -> MediaFormat.COLOR_STANDARD_BT709
        else -> MediaFormat.COLOR_STANDARD_BT2020
    }
}
