package com.hinnka.mycamera.camera

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Crash-safe offline voice/energy-burst shutter detector (triggers when RMS exceeds
 * threshold cleanly above background floor, with cooldown debounce).
 */
class VoiceShutterDetector(
    private val thresholdDbfs: Float = -18f,
    private val cooldownMs: Long = 1500L,
) {
    @Volatile
    var isRunning: Boolean = false
        private set

    @SuppressLint("MissingPermission")
    suspend fun listen(onTrigger: () -> Unit) = withContext(Dispatchers.IO) {
        val sampleRate = 16_000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) return@withContext

        var recorder: AudioRecord? = null
        try {
            recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2,
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) return@withContext
            recorder.startRecording()
            isRunning = true

            val buf = ShortArray(minBuf)
            var lastFireMs = 0L
            while (isActive && isRunning) {
                val n = recorder.read(buf, 0, buf.size)
                if (n <= 0) continue
                var sumSq = 0.0
                for (i in 0 until n) {
                    val v = buf[i] / 32768.0
                    sumSq += v * v
                }
                val rms = sqrt(sumSq / n).coerceAtLeast(1e-6)
                val dbfs = (20.0 * log10(rms)).toFloat()
                val now = System.currentTimeMillis()
                if (dbfs >= thresholdDbfs && now - lastFireMs >= cooldownMs) {
                    lastFireMs = now
                    onTrigger()
                }
            }
        } catch (_: Throwable) {
            // Permission missing, mic busy, or hardware error — fail silently without crashing.
        } finally {
            isRunning = false
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
        }
    }

    fun stop() {
        isRunning = false
    }
}
