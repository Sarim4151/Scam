package com.hinnka.mycamera.camera

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Zero-Spoil "Darkroom Roll" Mode.
 *
 * Locks a virtual film roll (12 / 24 / 36 frames) with one chosen stock and WB.
 * Captured frame URIs stay sealed inside the active roll until the user finishes the
 * roll and taps "Develop Roll" to reveal the full contact sheet at once.
 */
object DarkroomRollManager {

    enum class RollLength(val frames: Int) {
        ROLL_12(12),
        ROLL_24(24),
        ROLL_36(36),
    }

    data class RollFrame(
        val index: Int,
        val uri: String,
        val timestampMs: Long,
        val exposureLabel: String,
    )

    data class ActiveRoll(
        val id: String,
        val filmStockId: String,
        val whiteBalanceLabel: String,
        val length: RollLength,
        val frames: List<RollFrame> = emptyList(),
        val developed: Boolean = false,
    ) {
        val isComplete: Boolean get() = frames.size >= length.frames
        val remainingFrames: Int get() = (length.frames - frames.size).coerceAtLeast(0)
    }

    private val _activeRoll = MutableStateFlow<ActiveRoll?>(null)
    val activeRoll: StateFlow<ActiveRoll?> = _activeRoll.asStateFlow()

    fun startNewRoll(
        filmStockId: String,
        whiteBalanceLabel: String = "Auto",
        length: RollLength = RollLength.ROLL_24,
    ) {
        _activeRoll.value = ActiveRoll(
            id = "roll_${System.currentTimeMillis()}",
            filmStockId = filmStockId,
            whiteBalanceLabel = whiteBalanceLabel,
            length = length,
        )
    }

    fun recordFrame(uri: String, exposureLabel: String = ""): Boolean {
        val roll = _activeRoll.value ?: return false
        if (roll.developed || roll.isComplete) return false
        val frame = RollFrame(
            index = roll.frames.size + 1,
            uri = uri,
            timestampMs = System.currentTimeMillis(),
            exposureLabel = exposureLabel,
        )
        _activeRoll.value = roll.copy(frames = roll.frames + frame)
        return true
    }

    fun developRoll(): List<RollFrame> {
        val roll = _activeRoll.value ?: return emptyList()
        _activeRoll.value = roll.copy(developed = true)
        return roll.frames
    }

    fun clearRoll() {
        _activeRoll.value = null
    }
}
