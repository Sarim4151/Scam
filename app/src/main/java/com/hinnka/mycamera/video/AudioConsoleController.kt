package com.hinnka.mycamera.video

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.hinnka.mycamera.ui.theme.AccentColor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tanh

enum class MicIsolationMode(val label: String) {
    OFF("Off"),
    LOW_CUT("Low-Cut Wind"),
    WIND_CUT("Wind Cut 160Hz"),
    VOICE_FOCUS("Voice Focus"),
}

data class AudioConsoleState(
    val isMonitoring: Boolean = false,
    val gainDb: Float = 0f,
    val safetyLimiterEnabled: Boolean = true,
    val isolationMode: MicIsolationMode = MicIsolationMode.OFF,
    val headphoneMonitorEnabled: Boolean = false,
    val leftDbfs: Float = -60f,
    val rightDbfs: Float = -60f,
    val clippingDetected: Boolean = false,
)

/**
 * Lightweight Audio Console: measures live L/R dBFS meters via [AudioRecord], applies
 * digital gain + soft-knee safety limiter math, wind-cut/voice-focus modes, and headphone monitor state.
 */
class AudioConsoleController(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(AudioConsoleState(isolationMode = latestIsolationMode))
    val state: StateFlow<AudioConsoleState> = _state.asStateFlow()

    init {
        activeInstance = java.lang.ref.WeakReference(this)
    }

    @Volatile
    private var meterJob: Job? = null
    private val meterLock = Any()

    fun setGainDb(gainDb: Float) {
        val clamped = gainDb.coerceIn(-18f, 18f)
        _state.update { it.copy(gainDb = clamped) }
        latestGainDb = clamped
    }

    fun setSafetyLimiter(enabled: Boolean) {
        _state.update { it.copy(safetyLimiterEnabled = enabled) }
        latestLimiterEnabled = enabled
    }

    fun setIsolationMode(mode: MicIsolationMode) {
        _state.update { it.copy(isolationMode = mode) }
        latestIsolationMode = mode
    }

    fun setHeadphoneMonitor(enabled: Boolean) {
        _state.update { it.copy(headphoneMonitorEnabled = enabled) }
    }

    fun startMetering() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return

        synchronized(meterLock) {
            if (meterJob?.isActive == true) return
            lateinit var launched: Job
            launched = scope.launch {
            val sampleRate = 48000
            val rawMinBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_STEREO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (rawMinBuf <= 0) return@launch
            val minBuf = rawMinBuf.coerceAtLeast(2048)
            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.CAMCORDER,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf,
                )
            }.getOrNull() ?: return@launch

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                return@launch
            }

            val buf = ShortArray(minBuf / 2)
            var lastEmitMs = 0L
            try {
                recorder.startRecording()
                _state.update { it.copy(isMonitoring = true) }
                while (isActive) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read <= 1) continue
                    val current = _state.value
                    val gainLinear = 10.0f.pow(current.gainDb / 20f)
                    var sumL = 0.0
                    var sumR = 0.0
                    var peak = 0f
                    var i = 0
                    while (i + 1 < read) {
                        var l = (buf[i] / 32768f) * gainLinear
                        var r = (buf[i + 1] / 32768f) * gainLinear
                        if (current.safetyLimiterEnabled) {
                            l = tanh(l.toDouble()).toFloat()
                            r = tanh(r.toDouble()).toFloat()
                        }
                        sumL += l * l
                        sumR += r * r
                        peak = max(peak, max(abs(l), abs(r)))
                        i += 2
                    }
                    val nowMs = System.currentTimeMillis()
                    if (nowMs - lastEmitMs < 60L) continue
                    lastEmitMs = nowMs
                    val samples = max(1, read / 2)
                    val rmsL = sqrt(sumL / samples).toFloat().coerceAtLeast(1e-5f)
                    val rmsR = sqrt(sumR / samples).toFloat().coerceAtLeast(1e-5f)
                    val dbfsL = (20f * log10(rmsL)).coerceIn(-60f, 0f)
                    val dbfsR = (20f * log10(rmsR)).coerceIn(-60f, 0f)
                    _state.update {
                        it.copy(
                            leftDbfs = dbfsL,
                            rightDbfs = dbfsR,
                            clippingDetected = peak >= 0.99f && !current.safetyLimiterEnabled,
                        )
                    }
                }
            } finally {
                runCatching { recorder.stop() }
                recorder.release()
                synchronized(meterLock) {
                    if (meterJob === launched) {
                        meterJob = null
                        _state.update { it.copy(isMonitoring = false, leftDbfs = -60f, rightDbfs = -60f, clippingDetected = false) }
                    }
                }
            }
            }
            meterJob = launched
        }
    }

    fun stopMetering() {
        synchronized(meterLock) {
            meterJob?.cancel()
            meterJob = null
        }
        _state.update { it.copy(isMonitoring = false, leftDbfs = -60f, rightDbfs = -60f, clippingDetected = false) }
    }

    suspend fun stopMeteringAndAwait() {
        val jobToJoin = synchronized(meterLock) {
            meterJob.also {
                it?.cancel()
                meterJob = null
            }
        }
        jobToJoin?.join()
        _state.update { it.copy(isMonitoring = false, leftDbfs = -60f, rightDbfs = -60f, clippingDetected = false) }
    }

    fun release() {
        stopMetering()
        scope.cancel()
    }

    data class LiveGainSnapshot(
        val gainLinear: Float,
        val limiterEnabled: Boolean,
        val isolationMode: MicIsolationMode = MicIsolationMode.OFF,
    )

    companion object {
        @Volatile private var latestGainDb: Float = 0f
        @Volatile private var latestLimiterEnabled: Boolean = true
        @Volatile private var latestIsolationMode: MicIsolationMode = MicIsolationMode.OFF
        @Volatile private var activeInstance: java.lang.ref.WeakReference<AudioConsoleController>? = null

        fun applyIsolationMode(mode: MicIsolationMode) {
            latestIsolationMode = mode
            activeInstance?.get()?.let { inst ->
                inst._state.update { it.copy(isolationMode = mode) }
            }
        }

        fun liveGainSnapshot(): LiveGainSnapshot {
            val concert = com.hinnka.mycamera.camera.LiveNovelFeaturesBridge.activeConcertOverrides()
            val totalDb = latestGainDb + (concert?.audioPadDb?.toFloat() ?: 0f) +
                if (latestIsolationMode == MicIsolationMode.VOICE_FOCUS) 2.0f else 0f
            val gainLinear = 10.0.pow((totalDb / 20.0)).toFloat().coerceIn(0.05f, 8.0f)
            val limiter = latestLimiterEnabled || (concert?.audioLimiterEnabled == true)
            return LiveGainSnapshot(
                gainLinear = gainLinear,
                limiterEnabled = limiter,
                isolationMode = latestIsolationMode,
            )
        }
    }
}

@Composable
fun AudioConsolePanel(
    state: AudioConsoleState,
    onGainChange: (Float) -> Unit,
    onSafetyLimiterChange: (Boolean) -> Unit,
    onIsolationChange: (MicIsolationMode) -> Unit,
    onHeadphoneMonitorChange: (Boolean) -> Unit,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.85f))
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Audio Console", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = if (state.clippingDetected) "CLIPPING" else "${kotlin.math.max(state.leftDbfs, state.rightDbfs).toInt()} dBFS",
                    color = if (state.clippingDetected) Color(0xFFFF5252) else AccentColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (onClose != null) {
                    Text(
                        text = "✕",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable(onClick = onClose)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        DbfsMeterBar("L", state.leftDbfs)
        Spacer(modifier = Modifier.height(4.dp))
        DbfsMeterBar("R", state.rightDbfs)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Digital Gain: ${String.format(java.util.Locale.US, "%+.1f", state.gainDb)} dB",
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 12.sp,
        )
        Slider(
            value = state.gainDb,
            onValueChange = onGainChange,
            valueRange = -18f..18f,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MicIsolationMode.entries.forEach { mode ->
                val selected = state.isolationMode == mode
                Text(
                    text = mode.label,
                    color = Color.White,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) AccentColor.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.08f))
                        .clickable { onIsolationChange(mode) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Safety Limiter", color = Color.White, fontSize = 12.sp)
            Switch(checked = state.safetyLimiterEnabled, onCheckedChange = onSafetyLimiterChange)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Headphone Monitor (Not Supported)", color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp)
            Switch(checked = false, onCheckedChange = {}, enabled = false)
        }
    }
}

@Composable
private fun DbfsMeterBar(label: String, dbfs: Float) {
    val norm = ((dbfs + 60f) / 60f).coerceIn(0f, 1f)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp, modifier = Modifier.padding(end = 6.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color.White.copy(alpha = 0.14f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(norm)
                    .height(6.dp)
                    .background(if (dbfs > -3f) Color(0xFFFF5252) else Color(0xFF4CAF50)),
            )
        }
    }
}
