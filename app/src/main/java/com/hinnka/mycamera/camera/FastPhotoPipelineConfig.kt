package com.hinnka.mycamera.camera

/**
 * Lightweight 3-frame Zero-Shutter-Lag (ZSL) fast Photo mode policy:
 * keeps regular Photo mode instant (no heavy Fotufilm/halation shaders) while preserving
 * full multi-frame Sabre and custom rendering engines for Pro mode.
 */
data class FastPhotoPipelineConfig(
    val burstFrameCount: Int = 3,
    val useCustomRenderingEngine: Boolean = false,
    val enableHalationAndDiffusion: Boolean = false,
    val preferInlineSave: Boolean = true,
) {
    companion object {
        val STANDARD_FAST_PHOTO = FastPhotoPipelineConfig(
            burstFrameCount = 3,
            useCustomRenderingEngine = false,
            enableHalationAndDiffusion = false,
            preferInlineSave = true,
        )

        fun forMode(isProfessionalMode: Boolean): FastPhotoPipelineConfig =
            if (isProfessionalMode) {
                FastPhotoPipelineConfig(
                    burstFrameCount = 5,
                    useCustomRenderingEngine = true,
                    enableHalationAndDiffusion = true,
                    preferInlineSave = false,
                )
            } else {
                STANDARD_FAST_PHOTO
            }
    }
}
