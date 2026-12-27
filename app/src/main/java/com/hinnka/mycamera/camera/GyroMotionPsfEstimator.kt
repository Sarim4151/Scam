package com.hinnka.mycamera.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.hypot

/**
 * Records Sensor.TYPE_GYROSCOPE samples during shutter exposure to compute a normalized
 * 2D angular motion-blur PSF vector (dx, dy) for directional Polyblur deconvolution.
 */
class GyroMotionPsfEstimator(context: Context) : SensorEventListener {
    private val sensorManager = runCatching {
        context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    }.getOrNull()
    private val gyro = runCatching { sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE) }.getOrNull()

    private val lock = Any()
    private var lastTimestampNs = 0L
    private var accumX = 0f
    private var accumY = 0f
    @Volatile
    private var isCapturing = false

    fun startWindow() {
        synchronized(lock) {
            accumX = 0f
            accumY = 0f
            lastTimestampNs = 0L
            isCapturing = true
        }
        if (gyro != null) {
            runCatching { sensorManager?.registerListener(this, gyro, SensorManager.SENSOR_DELAY_GAME) }
        }
    }

    /** Returns normalized 2D PSF motion vector (x, y) in texel units, clamped to [0..2.5]. */
    fun finishWindowAndEstimatePsf(): Pair<Float, Float> {
        val ax: Float
        val ay: Float
        synchronized(lock) {
            isCapturing = false
            ax = accumX
            ay = accumY
        }
        runCatching { sensorManager?.unregisterListener(this) }
        val mag = hypot(ax, ay)
        if (mag < 1e-4f) return 0f to 0f
        val scale = (mag * 120f).coerceAtMost(2.5f) / mag
        return (ay * scale) to (ax * scale)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!isCapturing || event.sensor.type != Sensor.TYPE_GYROSCOPE || event.values.size < 2) return
        synchronized(lock) {
            if (!isCapturing) return
            val prev = lastTimestampNs
            lastTimestampNs = event.timestamp
            if (prev <= 0L) return
            val dt = ((event.timestamp - prev).coerceIn(0L, 100_000_000L)) * 1e-9f
            accumX += event.values[0] * dt
            accumY += event.values[1] * dt
        }
    }

    fun release() {
        synchronized(lock) { isCapturing = false }
        runCatching { sensorManager?.unregisterListener(this) }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
