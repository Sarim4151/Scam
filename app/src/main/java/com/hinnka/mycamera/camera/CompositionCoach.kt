package com.hinnka.mycamera.camera

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Offline rule-of-thirds, golden-ratio & horizon-level composition coach.
 * Uses zero extra AI model RAM — consumes the active horizon roll angle and optional
 * detected subject box center `(0..1, 0..1)`.
 */
class CompositionCoach {
    data class CoachState(
        val enabled: Boolean = false,
        val score: Int = 0,
        val hint: String = "Tap to guide framing",
        val isBalanced: Boolean = false,
    )

    private val _state = MutableStateFlow(CoachState())
    val state: StateFlow<CoachState> = _state.asStateFlow()

    private val thirds = listOf(
        1f / 3f to 1f / 3f,
        2f / 3f to 1f / 3f,
        1f / 3f to 2f / 3f,
        2f / 3f to 2f / 3f,
    )

    fun setEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(enabled = enabled)
    }

    fun update(rollDegrees: Float, subjectX: Float? = null, subjectY: Float? = null) {
        if (!_state.value.enabled) return
        val absRoll = abs(rollDegrees)
        val rollPenalty = (absRoll * 4.2f).coerceIn(0f, 38f)

        val (subjScore, subjHint) = if (subjectX != null && subjectY != null) {
            val best = thirds.minByOrNull { (tx, ty) -> hypot(subjectX - tx, subjectY - ty) }
                ?: (0.5f to 0.5f)
            val dist = hypot(subjectX - best.first, subjectY - best.second)
            val p = (dist * 85f).coerceIn(0f, 45f)
            val hint = when {
                dist < 0.08f -> "Strong thirds lock"
                abs(subjectX - best.first) > abs(subjectY - best.second) ->
                    if (subjectX < best.first) "Pan slightly left" else "Pan slightly right"
                else -> if (subjectY < best.second) "Tilt slightly down" else "Tilt slightly up"
            }
            (100f - p) to hint
        } else {
            92f to "Level & compose on thirds"
        }

        val score = (subjScore - rollPenalty).roundToInt().coerceIn(0, 100)
        val finalHint = when {
            absRoll > 2.5f -> "Level horizon (${if (rollDegrees > 0f) "-" else "+"}${absRoll.roundToInt()}°)"
            else -> subjHint
        }
        _state.value = CoachState(
            enabled = true,
            score = score,
            hint = finalHint,
            isBalanced = score >= 82 && absRoll <= 2.0f,
        )
    }
}
