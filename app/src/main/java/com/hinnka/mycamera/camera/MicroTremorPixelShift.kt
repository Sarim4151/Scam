package com.hinnka.mycamera.camera

import kotlin.math.abs
import kotlin.math.floor

/**
 * Micro-Tremor Sub-Pixel Super-Resolution ("Biological Pixel-Shift") frame gate.
 *
 * Uses natural handheld physiological tremor (8–12 Hz) converted from gyroscope
 * angular deltas to sub-pixel displacements so burst frames populate all four
 * sub-pixel Bayer quadrants without mechanical sensor-shift actuators.
 */
object MicroTremorPixelShift {

    enum class SubPixelQuadrant { Q00, Q10, Q01, Q11 }

    data class DisplacementSample(
        val dxPx: Float,
        val dyPx: Float,
        val quadrant: SubPixelQuadrant,
        val accepted: Boolean,
    )

    /**
     * Converts angular delta (radians) into sensor pixel displacement using
     * effective focal length in pixels (`focalPx = imageWidth * focalMm / sensorWidthMm`).
     */
    fun estimateDisplacement(
        dPitchRad: Float,
        dYawRad: Float,
        focalLengthPx: Float,
        minShiftPx: Float = 0.25f,
        maxShiftPx: Float = 0.75f,
    ): DisplacementSample {
        val dx = dYawRad * focalLengthPx
        val dy = dPitchRad * focalLengthPx
        val fracX = dx - floor(dx)
        val fracY = dy - floor(dy)
        val isAnchor = abs(dx) < 0.1f && abs(dy) < 0.1f
        val magOk = isAnchor || (abs(fracX) in minShiftPx..maxShiftPx) || (abs(fracY) in minShiftPx..maxShiftPx)
        val quadrant = when {
            fracX < 0.5f && fracY < 0.5f -> SubPixelQuadrant.Q00
            fracX >= 0.5f && fracY < 0.5f -> SubPixelQuadrant.Q10
            fracX < 0.5f && fracY >= 0.5f -> SubPixelQuadrant.Q01
            else -> SubPixelQuadrant.Q11
        }
        return DisplacementSample(dx, dy, quadrant, accepted = magOk)
    }

    /**
     * Selects up to [targetCount] frames maximizing coverage across the four sub-pixel quadrants.
     */
    fun selectBestBurstIndices(
        samples: List<DisplacementSample>,
        targetCount: Int = 4,
    ): List<Int> {
        if (samples.isEmpty() || targetCount <= 0) return emptyList()
        val chosen = mutableListOf<Int>()
        val seenQuadrants = mutableSetOf<SubPixelQuadrant>()

        samples.forEachIndexed { idx, s ->
            if (chosen.size >= targetCount) return chosen
            if (s.accepted && seenQuadrants.add(s.quadrant)) {
                chosen.add(idx)
            }
        }
        if (chosen.size < targetCount) {
            samples.indices.forEach { idx ->
                if (chosen.size >= targetCount) return chosen
                if (idx !in chosen && samples[idx].accepted) {
                    chosen.add(idx)
                }
            }
        }
        return chosen
    }
}
