package com.hinnka.mycamera.video

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.hinnka.mycamera.utils.PLog
import com.hinnka.mycamera.utils.PublicExportHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Logs high-rate Android gyroscope/accelerometer samples alongside video recordings and
 * exports a standard Gyroflow `.gcsv` sidecar file directly to `Downloads/Scam_Logs/`.
 */
class GyroflowCsvLogger {
    data class LoggerState(
        val enabled: Boolean = false,
        val isRecording: Boolean = false,
        val sampleCount: Int = 0,
        val lastSavedPath: String? = null,
    )

    private val _state = MutableStateFlow(LoggerState())
    val state: StateFlow<LoggerState> = _state.asStateFlow()

    private var sensorManager: SensorManager? = null
    private var gyroSensor: Sensor? = null
    private var startNs: Long = 0L
    private var samples = ArrayList<String>(2048)

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            val ev = event ?: return
            if (!_state.value.isRecording) return
            if (startNs == 0L) startNs = ev.timestamp
            val tMs = (ev.timestamp - startNs) / 1_000_000.0
            val gx = ev.values[0]
            val gy = ev.values[1]
            val gz = ev.values[2]
            synchronized(samples) {
                if (samples.size < 60_000) {
                    samples.add(
                        "%.3f,%.6f,%.6f,%.6f".format(Locale.US, tMs, gx, gy, gz)
                    )
                }
            }
            if (samples.size % 30 == 0) {
                _state.value = _state.value.copy(sampleCount = samples.size)
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun setEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(enabled = enabled)
    }

    fun startRecording(context: Context) {
        if (!_state.value.enabled || _state.value.isRecording) return
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        val gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE) ?: run {
            PLog.w(TAG, "Gyroscope sensor unavailable")
            return
        }
        synchronized(samples) { samples.clear() }
        startNs = 0L
        sensorManager = sm
        gyroSensor = gyro
        _state.value = _state.value.copy(isRecording = true, sampleCount = 0)
        runCatching {
            sm.registerListener(listener, gyro, SensorManager.SENSOR_DELAY_FASTEST)
        }.onFailure {
            sm.registerListener(listener, gyro, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    fun stopAndExport(context: Context, fps: Int = 30): String? {
        if (!_state.value.isRecording) return null
        sensorManager?.unregisterListener(listener)
        val snapshot = synchronized(samples) { samples.toList() }
        _state.value = _state.value.copy(isRecording = false, sampleCount = snapshot.size)
        if (snapshot.isEmpty()) return null

        val content = buildString {
            appendLine("GYROFLOW IMU LOG")
            appendLine("version,1.3")
            appendLine("id,Scam_Android")
            appendLine("orientation,XYZ")
            appendLine("note,fps=$fps")
            appendLine("tscale,0.001")
            appendLine("gscale,1.0")
            appendLine("t,gx,gy,gz")
            snapshot.forEach { appendLine(it) }
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val saved = PublicExportHelper.saveTextToDownloads(
            context = context,
            subDir = PublicExportHelper.LOGS_SUBDIR,
            fileName = "scam_gyro_$stamp.gcsv",
            content = content,
            mimeType = "text/csv",
        )
        _state.value = _state.value.copy(lastSavedPath = saved)
        PLog.i(TAG, "Exported Gyroflow IMU log (${snapshot.size} samples): $saved")
        return saved
    }

    companion object {
        private const val TAG = "GyroflowCsvLogger"
    }
}
