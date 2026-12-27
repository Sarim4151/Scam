package com.hinnka.mycamera.video

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.hinnka.mycamera.utils.PLog
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.util.Locale

/**
 * Records timestamped gyroscope + accelerometer samples to a Gyroflow-compatible `.gcsv`
 * sidecar file alongside recorded video clips for pro post-production stabilization.
 */
class GyroflowCsvLogger(context: Context) : SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val gyroSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val accelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var writer: BufferedWriter? = null
    private var outputFile: File? = null
    private var startTimestampNs: Long = -1L
    private var lastAccel = floatArrayOf(0f, 0f, 0f)
    private var sampleCount: Int = 0

    @Volatile
    var isRecording: Boolean = false
        private set

    @Synchronized
    fun start(sidecarFile: File, fps: Double = 30.0): Boolean {
        if (isRecording) stop()
        val sm = sensorManager ?: return false
        if (gyroSensor == null) {
            PLog.w(TAG, "No gyroscope sensor available for Gyroflow logging")
            return false
        }
        return runCatching {
            sidecarFile.parentFile?.mkdirs()
            val w = BufferedWriter(FileWriter(sidecarFile, false))
            w.write("GYROFLOW IMU LOG\n")
            w.write("version,1.3\n")
            w.write("id,ScamCamera\n")
            w.write("orientation,YxZ\n")
            w.write(String.format(Locale.US, "note,fps=%.3f\n", fps))
            w.write("tscale,0.000001\n")
            w.write("gscale,1.0\n")
            w.write("ascale,1.0\n")
            w.write("t,gx,gy,gz,ax,ay,az\n")
            writer = w
            outputFile = sidecarFile
            startTimestampNs = -1L
            sampleCount = 0
            isRecording = true
            sm.registerListener(this, gyroSensor, SensorManager.SENSOR_DELAY_FASTEST)
            accelSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_FASTEST) }
            PLog.i(TAG, "Started Gyroflow .gcsv logging -> ${sidecarFile.name}")
            true
        }.onFailure {
            PLog.e(TAG, "Failed to start Gyroflow logging", it)
            stop()
        }.getOrDefault(false)
    }

    @Synchronized
    fun stop(): File? {
        if (!isRecording && writer == null) return outputFile
        isRecording = false
        runCatching { sensorManager?.unregisterListener(this) }
        runCatching {
            writer?.flush()
            writer?.close()
        }
        writer = null
        val done = outputFile
        PLog.i(TAG, "Stopped Gyroflow logging ($sampleCount samples) -> ${done?.name}")
        return done
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val ev = event ?: return
        if (!isRecording) return
        if (ev.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            lastAccel[0] = ev.values[0]
            lastAccel[1] = ev.values[1]
            lastAccel[2] = ev.values[2]
            return
        }
        if (ev.sensor.type != Sensor.TYPE_GYROSCOPE) return
        synchronized(this) {
            val w = writer ?: return
            if (startTimestampNs < 0L) startTimestampNs = ev.timestamp
            val tMicros = (ev.timestamp - startTimestampNs) / 1000L
            runCatching {
                w.write(
                    String.format(
                        Locale.US,
                        "%d,%.6f,%.6f,%.6f,%.5f,%.5f,%.5f\n",
                        tMicros,
                        ev.values[0], ev.values[1], ev.values[2],
                        lastAccel[0], lastAccel[1], lastAccel[2],
                    ),
                )
                sampleCount += 1
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        private const val TAG = "GyroflowCsvLogger"
    }
}
