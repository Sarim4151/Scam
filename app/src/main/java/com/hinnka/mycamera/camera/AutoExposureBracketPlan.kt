package com.hinnka.mycamera.camera

import kotlin.math.roundToInt

/**
 * Generates safe Camera2 AE exposure-compensation step sequences for HDR/Panorama
 * bracketing (e.g., -2 / 0 / +2 EV), clamped cleanly to real hardware EV bounds.
 */
object AutoExposureBracketPlan {

    fun buildEvSteps(
        evOffsets: List<Float> = listOf(-2f, 0f, 2f),
        minIndex: Int,
        maxIndex: Int,
        evStep: Float,
    ): List<Int> {
        if (evStep <= 0f || !evStep.isFinite() || minIndex >= maxIndex) {
            return listOf(0)
        }
        return evOffsets
            .filter { it.isFinite() }
            .map { offset -> (offset / evStep).roundToInt().coerceIn(minIndex, maxIndex) }
            .distinct()
            .ifEmpty { listOf(0) }
    }
}
