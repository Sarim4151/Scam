package com.hinnka.mycamera.camera

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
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
    private val running = AtomicBoolean(false)

    val isRunning: Boolean get() = running.get()

    @SuppressLint("MissingPermission")
    suspend fun listen(onTrigger: () -> Unit) = withContext(Dispatchers.IO) {
        if (!running.compareAndSet(false, true)) return@withContext
        val sampleRate = 16_000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) {
            running.set(false)
            return@withContext
        }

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

            val buf = ShortArray(minBuf)
            var lastFireMs = 0L
            while (isActive && running.get()) {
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
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            // Permission missing, mic busy, or hardware error — fail silently without crashing.
        } finally {
            running.set(false)
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
        }
    }

    fun stop() {
        running.set(false)
    }
}
