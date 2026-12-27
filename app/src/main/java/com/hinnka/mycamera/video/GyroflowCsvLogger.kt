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
 * Logs high-rate Android gyroscope samples alongside video recordings using zero-allocation
 * primitive arrays (zero GC pressure at 400-500 Hz) and exports a standard Gyroflow `.gcsv`
 * sidecar file directly to `Downloads/Scam_Logs/` when recording stops.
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

    private val lock = Any()
    private var sensorManager: SensorManager? = null
    private var startNs: Long = 0L
    private var count: Int = 0
    private var tNs: LongArray = LongArray(0)
    private var gxArr: FloatArray = FloatArray(0)
    private var gyArr: FloatArray = FloatArray(0)
    private var gzArr: FloatArray = FloatArray(0)

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            val ev = event ?: return
            if (!_state.value.isRecording) return
            val reportCount: Int
            synchronized(lock) {
                if (count >= tNs.size) return
                if (startNs == 0L) startNs = ev.timestamp
                val idx = count
                tNs[idx] = ev.timestamp - startNs
                gxArr[idx] = ev.values[0]
                gyArr[idx] = ev.values[1]
                gzArr[idx] = ev.values[2]
                count = idx + 1
                reportCount = if (count % 40 == 0) count else -1
            }
            if (reportCount >= 0) {
                _state.value = _state.value.copy(sampleCount = reportCount)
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
        synchronized(lock) {
            if (tNs.size != MAX_SAMPLES) {
                tNs = LongArray(MAX_SAMPLES)
                gxArr = FloatArray(MAX_SAMPLES)
                gyArr = FloatArray(MAX_SAMPLES)
                gzArr = FloatArray(MAX_SAMPLES)
            }
            startNs = 0L
            count = 0
        }
        sensorManager = sm
        _state.value = _state.value.copy(isRecording = true, sampleCount = 0)
        runCatching {
            sm.registerListener(listener, gyro, SensorManager.SENSOR_DELAY_FASTEST)
        }.onFailure {
            sm.registerListener(listener, gyro, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    fun stopAndExportAsync(context: Context, fps: Int = 30) {
        if (!_state.value.isRecording) return
        val appContext = context.applicationContext
        val (n, tCopy, gxCopy, gyCopy, gzCopy) = detachSamples()
        if (n == 0) return
        Thread {
            writeCsv(appContext, fps, n, tCopy, gxCopy, gyCopy, gzCopy)
        }.apply {
            name = "ScamGyroExport"
            isDaemon = true
            start()
        }
    }

    fun stopAndExport(context: Context, fps: Int = 30): String? {
        if (!_state.value.isRecording) return null
        val (n, tCopy, gxCopy, gyCopy, gzCopy) = detachSamples()
        if (n == 0) return null
        return writeCsv(context, fps, n, tCopy, gxCopy, gyCopy, gzCopy)
    }

    private data class DetachedSamples(
        val n: Int,
        val t: LongArray,
        val gx: FloatArray,
        val gy: FloatArray,
        val gz: FloatArray,
    )

    private fun detachSamples(): DetachedSamples {
        sensorManager?.unregisterListener(listener)
        sensorManager = null

        val n: Int
        val tCopy: LongArray
        val gxCopy: FloatArray
        val gyCopy: FloatArray
        val gzCopy: FloatArray
        synchronized(lock) {
            n = count
            tCopy = tNs.copyOf(n)
            gxCopy = gxArr.copyOf(n)
            gyCopy = gyArr.copyOf(n)
            gzCopy = gzArr.copyOf(n)
            count = 0
            startNs = 0L
        }
        _state.value = _state.value.copy(isRecording = false, sampleCount = n)
        return DetachedSamples(n, tCopy, gxCopy, gyCopy, gzCopy)
    }

    private fun writeCsv(
        context: Context,
        fps: Int,
        n: Int,
        tCopy: LongArray,
        gxCopy: FloatArray,
        gyCopy: FloatArray,
        gzCopy: FloatArray,
    ): String? {
        val content = buildString(capacity = 160 + n * 36) {
            appendLine("GYROFLOW IMU LOG")
            appendLine("version,1.3")
            appendLine("id,Scam_Android")
            appendLine("orientation,XYZ")
            appendLine("note,fps=$fps")
            appendLine("tscale,0.001")
            appendLine("gscale,1.0")
            appendLine("t,gx,gy,gz")
            for (i in 0 until n) {
                append("%.3f,%.6f,%.6f,%.6f\n".format(Locale.US, tCopy[i] / 1_000_000.0, gxCopy[i], gyCopy[i], gzCopy[i]))
            }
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
        PLog.i(TAG, "Exported Gyroflow IMU log ($n samples): $saved")
        return saved
    }

    companion object {
        private const val TAG = "GyroflowCsvLogger"
        private const val MAX_SAMPLES = 60_000
    }
}
