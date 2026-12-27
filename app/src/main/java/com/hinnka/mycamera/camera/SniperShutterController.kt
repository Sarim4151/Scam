package com.hinnka.mycamera.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

/**
 * Heartbeat-Sync / Stillness-Gated ("Sniper") Shutter.
 *
 * When armed during a shutter press/hold, watches gyroscope angular velocity over a
 * short window (default 400 ms) and fires the capture callback at the local stillness
 * minimum — avoiding the shake spike caused by finger impact or pulse beats.
 */
class SniperShutterController(
    context: Context,
    private val windowMs: Long = 400L,
    private val stillnessThresholdRadPerSec: Float = 0.045f,
    private val minSettleMs: Long = 60L,
) : SensorEventListener {

    private val appContext = context.applicationContext
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val gyroSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    private val armed = AtomicBoolean(false)
    @Volatile private var armedAtMs = 0L
    @Volatile private var bestVelocity = Float.MAX_VALUE
    @Volatile private var risingCount = 0
    @Volatile private var onFire: (() -> Unit)? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val timeoutRunnable = Runnable { fireOnce() }

    fun arm(hapticOnFire: Boolean = true, callback: () -> Unit) {
        cancel()
        if (gyroSensor == null || sensorManager == null) {
            callback()
            return
        }
        onFire = {
            if (hapticOnFire) performTick()
            callback()
        }
        bestVelocity = Float.MAX_VALUE
        risingCount = 0
        armedAtMs = System.currentTimeMillis()
        armed.set(true)
        runCatching {
            val sm = sensorManager ?: run {
                fireOnce()
                return
            }
            sm.registerListener(this, gyroSensor, SensorManager.SENSOR_DELAY_GAME)
            mainHandler.postDelayed(timeoutRunnable, windowMs)
        }.onFailure {
            fireOnce()
        }
    }

    fun cancel() {
        armed.set(false)
        mainHandler.removeCallbacks(timeoutRunnable)
        onFire = null
        runCatching { sensorManager?.unregisterListener(this) }
    }

    private fun fireOnce() {
        if (armed.compareAndSet(true, false)) {
            mainHandler.removeCallbacks(timeoutRunnable)
            val cb = onFire
            onFire = null
            runCatching { sensorManager?.unregisterListener(this) }
            cb?.invoke()
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!armed.get() || event.sensor.type != Sensor.TYPE_GYROSCOPE) return
        val wx = event.values.getOrNull(0) ?: 0f
        val wy = event.values.getOrNull(1) ?: 0f
        val wz = event.values.getOrNull(2) ?: 0f
        val speed = sqrt(wx * wx + wy * wy + wz * wz)
        val elapsed = System.currentTimeMillis() - armedAtMs

        if (elapsed >= minSettleMs) {
            if (speed <= bestVelocity) {
                bestVelocity = speed
                risingCount = 0
            } else {
                risingCount++
            }
        }

        val hitDeepStillness = elapsed >= minSettleMs && speed <= stillnessThresholdRadPerSec
        val passedLocalMinimum = elapsed >= minSettleMs && risingCount >= 2 && bestVelocity < 0.25f
        val timedOut = elapsed >= windowMs

        if (hitDeepStillness || passedLocalMinimum || timedOut) {
            fireOnce()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun performTick() {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(12L)
                }
            }
        }
    }
}
