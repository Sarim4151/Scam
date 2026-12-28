package com.hinnka.mycamera.camera

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Optional Pro-mode framing assist that temporarily lifts dark viewfinder preview brightness
 * for night/astro composition without modifying final capture exposure.
 */
object BrightFramingController {
    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    fun toggle() {
        _enabled.value = !_enabled.value
    }

    fun setEnabled(value: Boolean) {
        _enabled.value = value
    }

    /** Suggested EV preview lift in stops while Bright Framing is active. */
    fun previewLiftEv(): Float = if (_enabled.value) 2.0f else 0.0f
}
