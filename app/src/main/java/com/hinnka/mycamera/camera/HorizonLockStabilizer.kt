package com.hinnka.mycamera.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * 360-degree Horizon Lock stabilizer: fuses [Sensor.TYPE_ROTATION_VECTOR] quaternion
 * into a smooth roll angle and computes exact crop-compensation scale so tilted/rotated
 * preview and video frames never expose black corners.
 */
class HorizonLockStabilizer(context: Context) : SensorEventListener {
    data class HorizonState(
        val enabled: Boolean = false,
        val rollRadians: Float = 0f,
        val cropScale: Float = 1f,
    )

    private val sensorManager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    private val _state = MutableStateFlow(HorizonState())
    val state: StateFlow<HorizonState> = _state.asStateFlow()

    private val rotationMatrix = FloatArray(9)
    private val orientation = FloatArray(3)
    private var aspectRatio: Float = 16f / 9f
    private var smoothedRoll: Float = 0f

    fun setEnabled(enabled: Boolean, viewportAspectRatio: Float = aspectRatio) {
        aspectRatio = viewportAspectRatio.coerceAtLeast(0.25f)
        if (enabled == _state.value.enabled) return
        if (enabled && rotationSensor != null) {
            sensorManager?.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_GAME)
            _state.value = _state.value.copy(enabled = true)
        } else {
            sensorManager?.unregisterListener(this)
            smoothedRoll = 0f
            _state.value = HorizonState(enabled = false, rollRadians = 0f, cropScale = 1f)
        }
    }

    fun updateAspectRatio(viewportAspectRatio: Float) {
        aspectRatio = viewportAspectRatio.coerceAtLeast(0.25f)
        if (_state.value.enabled) {
            _state.value = _state.value.copy(
                cropScale = computeCropCompensationScale(aspectRatio, smoothedRoll),
            )
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR || !_state.value.enabled) return
        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
        SensorManager.getOrientation(rotationMatrix, orientation)
        // orientation[2] is roll in radians (-PI/2..PI/2), extend smoothly for full 360 using matrix
        val rawRoll = atan2(rotationMatrix[6], rotationMatrix[7])
        val delta = shortestAngleDelta(smoothedRoll, rawRoll)
        smoothedRoll += delta * 0.25f
        val nextRoll = -smoothedRoll
        if (kotlin.math.abs(nextRoll - _state.value.rollRadians) < 0.002f) return
        val scale = computeCropCompensationScale(aspectRatio, smoothedRoll)
        _state.value = HorizonState(
            enabled = true,
            rollRadians = nextRoll,
            cropScale = scale,
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    fun release() {
        sensorManager?.unregisterListener(this)
    }

    private fun shortestAngleDelta(from: Float, to: Float): Float {
        var diff = (to - from) % (2f * Math.PI.toFloat())
        if (diff > Math.PI) diff -= 2f * Math.PI.toFloat()
        if (diff < -Math.PI) diff += 2f * Math.PI.toFloat()
        return diff
    }

    companion object {
        /**
         * Exact inscribed-rectangle scale factor for rotating a rectangle of [aspectRatio]
         * by [rollRadians] so all 4 corners stay strictly inside `[0, 1] x [0, 1]`.
         */
        fun computeCropCompensationScale(aspectRatio: Float, rollRadians: Float): Float {
            val c = abs(cos(rollRadians))
            val s = abs(sin(rollRadians))
            val w = aspectRatio.coerceAtLeast(0.25f)
            val h = 1f
            val scaleW = (w * c + h * s) / w
            val scaleH = (w * s + h * c) / h
            return maxOf(scaleW, scaleH, 1f)
        }

        val GLSL_UNIFORMS = """
            uniform float uHorizonLockEnabled;
            uniform float uHorizonLockRoll;
            uniform float uHorizonLockScale;
            uniform float uHorizonLockAspect;
        """.trimIndent()

        val GLSL_FUNCTIONS = """
            vec2 applyHorizonLockUv(vec2 uv) {
                if (uHorizonLockEnabled < 0.5) return uv;
                vec2 centered = uv - vec2(0.5);
                centered.x *= max(uHorizonLockAspect, 0.25);
                float c = cos(uHorizonLockRoll);
                float s = sin(uHorizonLockRoll);
                vec2 rotated = vec2(
                    centered.x * c - centered.y * s,
                    centered.x * s + centered.y * c
                );
                rotated /= max(uHorizonLockScale, 1.0);
                rotated.x /= max(uHorizonLockAspect, 0.25);
                return clamp(rotated + vec2(0.5), 0.0, 1.0);
            }
        """.trimIndent()
    }
}
