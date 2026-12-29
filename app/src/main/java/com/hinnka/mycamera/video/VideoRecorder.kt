package com.hinnka.mycamera.video

import com.hinnka.mycamera.lut.SharedEisRgbFrameChannel
import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTimestamp
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Size
import android.view.Surface
import androidx.core.app.ActivityCompat
import com.hinnka.mycamera.lut.RealtimeVideoRenderer
import com.hinnka.mycamera.lut.VideoColorEffectLayer
import com.hinnka.mycamera.stabilization.DEFAULT_VIDEO_STABILIZATION_LOOKAHEAD
import com.hinnka.mycamera.stabilization.DEFAULT_VIDEO_STABILIZATION_STRENGTH
import com.hinnka.mycamera.stabilization.RealtimeStabilizationCoordinator
import com.hinnka.mycamera.stabilization.StabilizationImageReader
import com.hinnka.mycamera.stabilization.normalizeStabilizationLookahead
import com.hinnka.mycamera.stabilization.normalizeStabilizationStrength
import com.hinnka.mycamera.utils.PLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import kotlin.math.abs

internal data class VideoFrameSnapshot(
    val bitmap: Bitmap,
    val orientationDegrees: Int,
    val isMirrored: Boolean,
)

data class LiveVideoTelemetry(
    val isRecording: Boolean = false,
    val bitDepth: Int = 8,
    val droppedFrames: Long = 0L,
    val encoderSizeLabel: String = "",
    val thermalWarning: Boolean = false,
    val thermalHeadroom: Float = 0f,
    val preRecordSeconds: Int = 0,
    val sidecarEnabled: Boolean = true,
    val asyncEncoderActive: Boolean = false,
    val remainingSeconds: Long = -1L,
    val lowStorageWarning: Boolean = false,
    val markerCount: Int = 0,
    val audioLeftDbfs: Float = -60f,
    val audioRightDbfs: Float = -60f,
    val audioClipping: Boolean = false,
    val waveformColumns: List<Float> = emptyList(),
)

data class VideoCaptureMetadata(
    val zoomRatio: Float = 1f,
    val focalLengthMm: Float = 0f,
    val iso: Int = 0,
    val shutterSpeedText: String = "",
    val whiteBalanceKelvin: Int = 0,
)

data class VideoDepthMask(
    val width: Int,
    val height: Int,
    val maskBytes: ByteArray,
    val version: Long,
)

class VideoRecorder(
    private val context: Context,
    private val stabilizationCoordinator: RealtimeStabilizationCoordinator? = null,
    private val sharedEisRgbFrames: SharedEisRgbFrameChannel? = null,
) {

    companion object {
        private const val TAG = "VideoRecorder"

        private const val AUDIO_MIME = MediaFormat.MIMETYPE_AUDIO_AAC
        private const val AUDIO_SAMPLE_RATE = 48_000
        private const val AUDIO_MONO_CHANNEL_COUNT = 1
        private const val AUDIO_STEREO_CHANNEL_COUNT = 2
        private const val AUDIO_BYTES_PER_SAMPLE = 2
        private const val AUDIO_MONO_BITRATE = 96_000
        private const val AUDIO_STEREO_BITRATE = 192_000
        private const val I_FRAME_INTERVAL = 1
        private const val UNSET_TIMESTAMP = Long.MIN_VALUE
        private const val NANOS_PER_SECOND = 1_000_000_000L
        private const val MICROS_PER_SECOND = 1_000_000L
        private const val MAX_AUDIO_HARDWARE_TIMESTAMP_LAG_NS = 1_000_000_000L
        private const val MAX_AUDIO_HARDWARE_TIMESTAMP_LEAD_NS = 250_000_000L
        private const val MAX_CAMERA_REALTIME_DRIFT_NS = 2_000_000_000L
        private const val AUDIO_EOS_MAX_ATTEMPTS = 200
        private const val AUDIO_EOS_RETRY_DELAY_MS = 5L
        private const val AUDIO_STOP_JOIN_TIMEOUT_MS = 300L
        private const val AUDIO_DRAIN_JOIN_TIMEOUT_MS = 2_000L
        private const val THERMAL_POLL_INTERVAL_MS = 5_000L
        private const val THERMAL_STEPDOWN_THRESHOLD = 0.90f
        private const val PRE_RECORD_MAX_BYTES = 48 * 1024 * 1024L

        private val _liveTelemetry = MutableStateFlow(LiveVideoTelemetry())
        val liveTelemetry: StateFlow<LiveVideoTelemetry> = _liveTelemetry.asStateFlow()

        @Volatile
        var preRecordBufferSeconds: Int = 0
            set(value) {
                val clamped = when {
                    value <= 0 -> 0
                    value <= 3 -> 3
                    else -> 5
                }
                field = clamped
                _liveTelemetry.update { it.copy(preRecordSeconds = clamped) }
            }

        @Volatile
        var sidecarTelemetryEnabled: Boolean = true
            set(value) {
                field = value
                _liveTelemetry.update { it.copy(sidecarEnabled = value) }
            }

        @Volatile
        var asyncEncoderEnabled: Boolean = true

        /** 0 = use preset bitrate; >0 = free custom bitrate override (Mbps), clamped to hardware cap. */
        @Volatile
        var customBitrateMbpsOverride: Int = 0

        @Volatile
        var rollingShutterDeshakeEnabled: Boolean = false

        @Volatile
        var audioSafetyPadEnabled: Boolean = false

        @Volatile
        var timelapseMultiplier: Int = 1

        @Volatile
        var backgroundBlurStyle: VideoBackgroundBlurStyle = VideoBackgroundBlurStyle.OFF

        @Volatile
        var latestDepthMask: VideoDepthMask? = null

        private val depthMaskVersion = java.util.concurrent.atomic.AtomicLong(0L)

        /** Downsamples a model disparity map into a compact 64x48 R8 mask for fast GL upload. */
        fun updateDepthMask(srcWidth: Int, srcHeight: Int, values: FloatArray) {
            if (srcWidth <= 0 || srcHeight <= 0 || values.size.toLong() < srcWidth.toLong() * srcHeight.toLong()) return
            val dstW = 64
            val dstH = 48
            var minV = Float.POSITIVE_INFINITY
            var maxV = Float.NEGATIVE_INFINITY
            for (i in values.indices step 4) {
                val v = values[i]
                if (v < minV) minV = v
                if (v > maxV) maxV = v
            }
            val span = (maxV - minV).takeIf { it > 1e-4f } ?: 1f
            val out = ByteArray(dstW * dstH)
            for (y in 0 until dstH) {
                val sy = (y * srcHeight / dstH).coerceIn(0, srcHeight - 1)
                val rowOff = sy * srcWidth
                for (x in 0 until dstW) {
                    val sx = (x * srcWidth / dstW).coerceIn(0, srcWidth - 1)
                    val norm = ((values[rowOff + sx] - minV) / span).coerceIn(0f, 1f)
                    out[y * dstW + x] = (norm * 255f).toInt().toByte()
                }
            }
            latestDepthMask = VideoDepthMask(dstW, dstH, out, depthMaskVersion.incrementAndGet())
        }

        private const val LOW_STORAGE_WARN_BYTES = 2L * 1024L * 1024L * 1024L
        private const val LOW_STORAGE_STOP_BYTES = 250L * 1024L * 1024L
        private const val SAFETY_PAD_GAIN = 0.2512f // -12 dB
        private const val SAMPLE_POOL_MAX_SIZE = 24

        private val pendingClipMarkers = ConcurrentLinkedQueue<Long>()
        private val sampleBytePool = ConcurrentLinkedQueue<ByteArray>()

        @Volatile
        private var recordingStartWallMs: Long = 0L
        @Volatile
        private var recordingStartElapsedMs: Long = 0L

        fun dropClipMarker() {
            val startMs = recordingStartWallMs
            if (startMs <= 0L) return
            val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            pendingClipMarkers.add(elapsedMs)
            _liveTelemetry.update { it.copy(markerCount = it.markerCount + 1) }
        }

        fun updateWaveformColumns(columns: List<Float>) {
            _liveTelemetry.update { it.copy(waveformColumns = columns) }
        }

        fun updateLiveAudioLevels(leftDbfs: Float, rightDbfs: Float, clipping: Boolean = false) {
            _liveTelemetry.update {
                it.copy(audioLeftDbfs = leftDbfs, audioRightDbfs = rightDbfs, audioClipping = clipping)
            }
        }

        private fun acquireSampleBuffer(minSize: Int): ByteArray {
            val pooled = sampleBytePool.poll()
            return if (pooled != null && pooled.size >= minSize) pooled else ByteArray(minSize)
        }

        private fun recycleSampleBuffer(bytes: ByteArray) {
            if (bytes.size <= 4 * 1024 * 1024 && sampleBytePool.size < SAMPLE_POOL_MAX_SIZE) {
                sampleBytePool.add(bytes)
            }
        }

        @Volatile
        private var latestMetadata: VideoCaptureMetadata = VideoCaptureMetadata()

        fun updateLiveMetadata(metadata: VideoCaptureMetadata) {
            latestMetadata = metadata
        }
    }

    private data class AudioCaptureConfig(
        val channelMask: Int,
        val channelCount: Int,
        val bitrate: Int,
        val label: String
    )

    private data class AudioRecordPlan(
        val config: AudioCaptureConfig,
        val preferredDevice: AudioDeviceInfo?,
    )

    private data class PreparedAudioRecord(
        val recorder: AudioRecord,
        val plan: AudioRecordPlan,
        val remainingPlans: List<AudioRecordPlan>,
    )

    private data class EncodedSample(
        val data: ByteArray,
        val info: MediaCodec.BufferInfo
    )

    private data class PauseInterval(
        val startTimeUs: Long,
        val endTimeUs: Long,
    )

    private data class FrameRange(
        val startFrame: Int,
        val endFrameExclusive: Int,
    )

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val renderDispatcher: ExecutorCoroutineDispatcher =
        Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val muxerLock = Any()
    private val timelineLock = Any()
    private val realtimeFrameLock = Any()
    private val videoCodecLock = Any()
    private val audioCodecLock = Any()

    @Volatile
    private var isRecording = false

    @Volatile
    private var isPaused = false

    @Volatile
    private var stopRequested = false

    @Volatile
    private var videoEncoder: MediaCodec? = null
    private var audioEncoder: MediaCodec? = null
    @Volatile
    private var audioRecord: AudioRecord? = null
    private var inputSurface: Surface? = null
    private var renderer: RealtimeVideoRenderer? = null
    private var requestedBitrateMbps: Int = 30
    private var requestedCodecMime: String = MediaFormat.MIMETYPE_VIDEO_AVC
    private var requestedOrientationHintDegrees: Int = 0
    private var requestedFlipEncodedFrame: Boolean = false
    private var requestedRecordingPath: VideoRecordingPath = VideoRecordingPath.DCIM_PHOTON
    private var requestedRecordingTreeUri: String? = null
    private var preferredAudioInputId: String = VIDEO_AUDIO_INPUT_AUTO
    private var requestedColorConfig: VideoEncoderColorRequest = VideoEncoderColorRequest()
    private var preparedEncoderColorConfig: VideoEncoderColorConfig? = null
    private var requestedOutputSize = Size(1080, 1920)
    private var requestedCameraInputSize = Size(1920, 1080)
    private var requestedColorLayers: List<VideoColorEffectLayer> = emptyList()
    private var requestedInputMode = VideoInputMode.OES
    private var requestedEnhancedStabilization = false
    private var requestedEnhancedStabilizationStrength = DEFAULT_VIDEO_STABILIZATION_STRENGTH
    private var requestedEnhancedStabilizationLookahead = DEFAULT_VIDEO_STABILIZATION_LOOKAHEAD
    private var cameraInputStarted = false
    private var requestedCameraTimestampSource = CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_UNKNOWN
    private var requestedSensorOrientationDegrees = 0
    private var cameraTimestampCalibrated = false
    private var cameraTimestampToBoottimeOffsetNs = 0L
    private var timelineOriginUs = UNSET_TIMESTAMP
    private var pauseIntervals = mutableListOf<PauseInterval>()
    private var activePauseStartTimeUs = UNSET_TIMESTAMP

    private var requestedSize = Size(1080, 1920)
    private var requestedFps = 30
    private var outputDateTakenMs: Long = 0L
    private var pendingVideoOutput: VideoMediaStoreWriter.PendingVideo? = null
    private var muxer: MediaMuxer? = null
    private var videoTrackIndex = -1
    private var audioTrackIndex = -1
    private var colorMetadataTrackIndex = -1
    private var muxerStarted = false
    @Volatile
    private var audioEnabled = true
    private var pendingVideoSamples = mutableListOf<EncodedSample>()
    private var pendingAudioSamples = mutableListOf<EncodedSample>()
    private var videoFormat: MediaFormat? = null
    private var audioFormat: MediaFormat? = null
    private var errorCallback: ((String) -> Unit)? = null
    private var finishCallback: ((Uri?) -> Unit)? = null
    private var audioFramesRead = 0L
    private var audioFallbackStartTimeNs = UNSET_TIMESTAMP
    private var audioHardwareTimestampBroken = false
    private var firstAudioCaptureTimeUs = UNSET_TIMESTAMP
    private var lastQueuedAudioPresentationTimeUs = UNSET_TIMESTAMP
    private var audioEndPresentationTimeUs = UNSET_TIMESTAMP
    private var activeAudioConfig = monoAudioConfig()
    private var remainingAudioPlans: List<AudioRecordPlan> = emptyList()
    private var lastMuxedVideoPresentationTimeUs = Long.MIN_VALUE
    private var lastMuxedAudioPresentationTimeUs = Long.MIN_VALUE
    private var muxedVideoSampleCount = 0
    private var muxedAudioSampleCount = 0
    private var droppedPreOriginAudioSampleCount = 0
    private var pendingRealtimeFrameCount = 0
    private val pendingYuvFrames = ArrayDeque<StabilizationImageReader.AcquiredImage>()
    private var pendingSnapshot: ((VideoFrameSnapshot) -> Unit)? = null
    private var renderLoopRunning = false
    private var statsWindowStartMs: Long = 0L
    private var statsIncomingFrames: Int = 0
    private var statsAcceptedFrames: Int = 0
    private var statsRenderedFrames: Int = 0
    private var statsRenderTimeTotalMs: Long = 0L
    private var statsRenderTimeMaxMs: Long = 0L
    private var totalDroppedFrames: Long = 0L
    private var timelapseFrameCounter: Int = 0
    @Volatile private var sessionTimelapseMultiplier: Int = 1
    private var currentEncoderBitrateBps: Int = 0
    private var thermalBitrateSteppedDown: Boolean = false
    private var lastThermalPollMs: Long = 0L
    private val powerManager by lazy { context.getSystemService(PowerManager::class.java) }
    private var asyncCodecThread: HandlerThread? = null
    private var asyncCodecHandler: Handler? = null
    @Volatile
    private var usingAsyncVideoEncoder: Boolean = false
    @Volatile
    private var asyncVideoEosSeen: Boolean = false
    private val asyncVideoSampleQueue = ConcurrentLinkedQueue<EncodedSample>()
    @Volatile
    private var pendingAsyncVideoFormat: MediaFormat? = null
    private var preRecordVideoBuffer = ArrayDeque<EncodedSample>()
    private var preRecordAudioBuffer = ArrayDeque<EncodedSample>()
    private var preRecordBufferedBytes: Long = 0L
    private val sidecarBuilder = StringBuilder()
    private var sidecarIndex = 0
    private var lastSidecarSecond = -1L

    private var videoDrainJob: Job? = null
    private var audioDrainJob: Job? = null
    private var audioRecordJob: Job? = null

    val cameraInputSurface: Surface?
        get() = renderer?.inputSurface.takeIf { isRecording && !stopRequested }

    internal val acceptsYuvFrames: Boolean
        get() = isRecording && cameraInputStarted && !stopRequested && !isPaused &&
            requestedInputMode == VideoInputMode.YUV && !requestedEnhancedStabilization

    /** Takes ownership of a recording lease; preview has an independent latest-only lease. */
    internal fun submitYuvFrame(frame: StabilizationImageReader.AcquiredImage) {
        synchronized(realtimeFrameLock) {
            if (!acceptsYuvFrames) {
                frame.close()
                return
            }
            pendingYuvFrames.addLast(frame)
            enqueueRealtimeFrameLocked()
        }
    }

    fun startRecording(
        size: Size,
        cameraInputSize: Size = size,
        fps: Int,
        bitrateMbps: Int,
        codecMime: String,
        colorConfig: VideoEncoderColorRequest = VideoEncoderColorRequest(),
        colorLayers: List<VideoColorEffectLayer> = emptyList(),
        cameraTimestampSource: Int = CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_UNKNOWN,
        sensorOrientationDegrees: Int = 0,
        orientationHintDegrees: Int = 0,
        flipEncodedFrame: Boolean = false,
        inputMode: VideoInputMode = VideoInputMode.OES,
        enhancedStabilization: Boolean = false,
        enhancedStabilizationStrength: Float = DEFAULT_VIDEO_STABILIZATION_STRENGTH,
        enhancedStabilizationLookahead: Int = DEFAULT_VIDEO_STABILIZATION_LOOKAHEAD,
        recordingPath: VideoRecordingPath = VideoRecordingPath.DCIM_PHOTON,
        recordingTreeUri: String? = null,
        isFrameOpticallyInverted: (Long) -> Boolean = { false },
        onError: ((String) -> Unit)? = null,
        onFinished: ((Uri?) -> Unit)? = null
    ): Boolean {
        if (isRecording) return false

        requestedOrientationHintDegrees = normalizeOrientationHint(orientationHintDegrees)
        requestedOutputSize = Size(size.width.align16(), size.height.align16())
        requestedCameraInputSize = cameraInputSize
        // YUV 经传感器方向矩阵呈现到自然显示方向；编码画布使用解析后的显示尺寸。
        // 片门全开使用最大相机输入尺寸，设备横竖屏差异通过容器 rotation metadata 表达。
        requestedSize = requestedOutputSize
        requestedFps = fps
        requestedBitrateMbps = bitrateMbps
        requestedCodecMime = codecMime
        requestedColorConfig = colorConfig
        requestedColorLayers = colorLayers.toList()
        requestedCameraTimestampSource = cameraTimestampSource
        requestedSensorOrientationDegrees = sensorOrientationDegrees
        requestedFlipEncodedFrame = flipEncodedFrame
        requestedInputMode = if (enhancedStabilization) VideoInputMode.YUV else inputMode
        requestedEnhancedStabilization = enhancedStabilization
        requestedEnhancedStabilizationStrength =
            normalizeStabilizationStrength(enhancedStabilizationStrength)
        requestedEnhancedStabilizationLookahead =
            normalizeStabilizationLookahead(enhancedStabilizationLookahead)
        requestedRecordingPath = recordingPath
        requestedRecordingTreeUri = recordingTreeUri?.takeIf { it.isNotBlank() }
        outputDateTakenMs = System.currentTimeMillis()
        this.errorCallback = onError
        this.finishCallback = onFinished
        resetMuxerState()
        isPaused = false
        statsWindowStartMs = 0L
        statsIncomingFrames = 0
        statsAcceptedFrames = 0
        statsRenderedFrames = 0
        statsRenderTimeTotalMs = 0L
        statsRenderTimeMaxMs = 0L
        totalDroppedFrames = 0L
        timelapseFrameCounter = 0
        sessionTimelapseMultiplier = timelapseMultiplier.coerceAtLeast(1)
        thermalBitrateSteppedDown = false
        lastThermalPollMs = 0L
        asyncVideoEosSeen = false
        asyncVideoSampleQueue.clear()
        pendingAsyncVideoFormat = null
        sidecarBuilder.clear()
        sidecarIndex = 0
        lastSidecarSecond = -1L
        stopRequested = false
        cameraInputStarted = false
        try {
            prepareVideoEncoder()
            runBlocking(renderDispatcher) {
                initializeRealtimeRenderer(isFrameOpticallyInverted)
            }
            createMuxer()
            audioEnabled = initAudioEncoder(startLoop = false)
            startVideoDrain()
        } catch (e: Exception) {
            PLog.e(TAG, "Failed to prepare video recording before start", e)
            cleanupPreparedStart()
            errorCallback?.invoke("Failed to prepare video recording: ${e.localizedMessage ?: "Unknown error"}")
            return false
        }
        isRecording = true
        recordingStartWallMs = System.currentTimeMillis()
        recordingStartElapsedMs = SystemClock.elapsedRealtime()
        pendingClipMarkers.clear()
        if (rollingShutterDeshakeEnabled) {
            GyroRollingShutterTracker.ensureStarted(context)
        }
        _liveTelemetry.update {
            it.copy(
                isRecording = true,
                droppedFrames = 0L,
                thermalWarning = false,
                thermalHeadroom = 0f,
                markerCount = 0,
                lowStorageWarning = false,
                remainingSeconds = -1L,
                asyncEncoderActive = usingAsyncVideoEncoder,
                preRecordSeconds = preRecordBufferSeconds,
                sidecarEnabled = sidecarTelemetryEnabled,
            )
        }
        PLog.d(
            TAG,
            "Video recording prepared: encoder=${requestedSize.width}x${requestedSize.height}, " +
                "output=${requestedOutputSize.width}x${requestedOutputSize.height} @ " +
                "${requestedFps}fps, orientationHint=$requestedOrientationHintDegrees, " +
                "sensorOrientation=$requestedSensorOrientationDegrees, " +
                "enhancedStabilization=$requestedEnhancedStabilization, " +
                "stabilizationStrength=$requestedEnhancedStabilizationStrength, " +
                "input=${if (requestedEnhancedStabilization) "stabilized-shared-yuv" else requestedInputMode.name}, " +
                "cameraTimestampSource=$requestedCameraTimestampSource, " +
                "path=${requestedRecordingPath.name}, uri=${requestedRecordingTreeUri?.take(48)}"
        )
        return true
    }

    fun onCameraInputStarted(): Boolean {
        if (!isRecording || stopRequested || cameraInputStarted) return false
        cameraInputStarted = true
        renderer?.resumeStabilization()
        if (audioEnabled) {
            startAudioLoop()
        }
        PLog.d(TAG, "Camera2 recording input started: $requestedInputMode")
        return true
    }

    fun stopRecording() {
        if (!isRecording || stopRequested) return
        stopRequested = true
        val completion = finishCallback
        scope.launch {
            var publishedUri: Uri? = null
            try {
                stopAudioRecordJobCleanly()
                withContext(renderDispatcher) {
                    drainRealtimeFrames()
                    renderer?.pauseStabilization()
                    signalVideoEndOfInputStream()
                }
                if (audioDrainJob != null) {
                    queueAudioEndOfStream()
                }
                videoDrainJob?.let { drainJob ->
                    val drained = withTimeoutOrNull(3_000L) {
                        drainJob.join()
                        true
                    } ?: false
                    if (!drained) {
                        asyncVideoEosSeen = true
                        drainJob.cancel()
                        PLog.w(TAG, "Timed out waiting for video encoder drain during stop")
                    }
                }
                audioDrainJob?.let { drainJob ->
                    val drained = withTimeoutOrNull(AUDIO_DRAIN_JOIN_TIMEOUT_MS) {
                        drainJob.join()
                        true
                    } ?: false
                    if (!drained) {
                        PLog.w(TAG, "Timed out waiting for audio encoder drain during stop")
                    }
                }

                releaseCaptureResources()
                isRecording = false
                publishedUri = finalizeOutput()
            } catch (e: Exception) {
                PLog.e(TAG, "Failed to stop recording cleanly", e)
            } finally {
                cleanup()
                completion?.invoke(publishedUri)
            }
        }
    }

    fun forceStop() {
        if (!isRecording || stopRequested) return
        stopRequested = true
        val completion = finishCallback
        scope.launch {
            errorCallback?.invoke("Recording stopped unexpectedly")
            cleanup()
            completion?.invoke(null)
        }
    }

    fun pauseRecording() {
        if (!isRecording || isPaused || stopRequested) return
        val nowUs = SystemClock.elapsedRealtimeNanos() / 1_000L
        synchronized(timelineLock) {
            activePauseStartTimeUs = nowUs
        }
        isPaused = true
        synchronized(realtimeFrameLock) { pendingSnapshot = null }
        renderer?.pauseStabilization()
        PLog.d(TAG, "Video recording paused")
    }

    fun resumeRecording() {
        if (!isRecording || !isPaused || stopRequested) return
        val nowUs = SystemClock.elapsedRealtimeNanos() / 1_000L
        synchronized(timelineLock) {
            val pauseStartUs = activePauseStartTimeUs
            if (pauseStartUs != UNSET_TIMESTAMP && nowUs > pauseStartUs) {
                pauseIntervals += PauseInterval(pauseStartUs, nowUs)
            }
            activePauseStartTimeUs = UNSET_TIMESTAMP
        }
        renderer?.resumeStabilization()
        isPaused = false
        PLog.d(TAG, "Video recording resumed")
    }

    fun isRecording(): Boolean = isRecording && !stopRequested

    internal fun requestFrameSnapshot(onCaptured: (VideoFrameSnapshot) -> Unit): Boolean =
        synchronized(realtimeFrameLock) {
            if (!isRecording || isPaused || stopRequested || pendingSnapshot != null) {
                return@synchronized false
            }
            pendingSnapshot = onCaptured
            true
        }

    fun setPreferredAudioInputId(audioInputId: String) {
        preferredAudioInputId = audioInputId.ifBlank { VIDEO_AUDIO_INPUT_AUTO }
    }

    private fun initializeRealtimeRenderer(isFrameOpticallyInverted: (Long) -> Boolean) {
        val encoderSurface = inputSurface ?: throw IllegalStateException("Video encoder input surface is not prepared")
        val encoderColorConfig = preparedEncoderColorConfig ?: VideoEncoderColorConfig.sdrDisplay()
        val realtimeRenderer = RealtimeVideoRenderer(
            context = context,
            cameraInputSize = requestedCameraInputSize,
            encoderOutputSize = requestedSize,
            sensorOrientationDegrees = requestedSensorOrientationDegrees,
            colorLayers = requestedColorLayers,
            videoLogProfile = requestedColorConfig.logProfile,
            mirrorHorizontally =
                requestedFlipEncodedFrame && requestedOrientationHintDegrees % 180 == 0,
            mirrorVertically =
                requestedFlipEncodedFrame && requestedOrientationHintDegrees % 180 != 0,
            encoderColorConfig = encoderColorConfig,
            stabilizationCoordinator = stabilizationCoordinator,
            sharedEisRgbFrames = sharedEisRgbFrames,
            inputMode = requestedInputMode,
            enhancedStabilizationEnabled = requestedEnhancedStabilization,
            enhancedStabilizationStrength = requestedEnhancedStabilizationStrength,
            enhancedStabilizationLookahead = requestedEnhancedStabilizationLookahead,
            isFrameOpticallyInverted = isFrameOpticallyInverted,
        )
        renderer = realtimeRenderer
        realtimeRenderer.initialize(
            encoderSurface = encoderSurface,
            onFrameAvailable = ::onRealtimeFrameAvailable,
        )
        PLog.d(
            TAG,
            "Realtime video renderer initialized: ${requestedSize.width}x${requestedSize.height} @ ${requestedFps}fps"
        )
    }

    private fun onRealtimeFrameAvailable() {
        synchronized(realtimeFrameLock) {
            if (!isRecording || stopRequested || isPaused) return
            enqueueRealtimeFrameLocked()
        }
    }

    private fun enqueueRealtimeFrameLocked() {
        statsIncomingFrames += 1
        // SurfaceTexture exposes only its newest frame; YUV leases and EIS results are FIFO.
        pendingRealtimeFrameCount = if (requestedInputMode == VideoInputMode.OES) 1
            else pendingRealtimeFrameCount + 1
        if (!renderLoopRunning) {
            renderLoopRunning = true
            scope.launch(renderDispatcher) {
                drainRealtimeFrames()
            }
        }
    }

    private fun prepareVideoEncoder() {
        if (videoEncoder != null && inputSurface != null) return
        val width = requestedSize.width
        val height = requestedSize.height
        val effectiveBitrateMbps = customBitrateMbpsOverride.takeIf { it > 0 } ?: requestedBitrateMbps
        val videoBitrate = (effectiveBitrateMbps * 1_000_000).coerceIn(2_000_000, 300_000_000)

        videoEncoder = MediaCodec.createEncoderByType(requestedCodecMime).apply {
            val capabilities = codecInfo.getCapabilitiesForType(requestedCodecMime)
            val videoCaps = capabilities.videoCapabilities
            var encW = width
            var encH = height
            if (videoCaps != null && !videoCaps.isSizeSupported(encW, encH)) {
                val maxW = videoCaps.supportedWidths.upper.coerceAtLeast(16)
                val maxH = videoCaps.supportedHeights.upper.coerceAtLeast(16)
                val wAlign = videoCaps.widthAlignment.coerceAtLeast(2)
                val hAlign = videoCaps.heightAlignment.coerceAtLeast(2)
                val scale = minOf(1.0, maxW.toDouble() / encW.toDouble(), maxH.toDouble() / encH.toDouble())
                encW = (((encW * scale).toInt() / wAlign) * wAlign).coerceAtLeast(wAlign)
                encH = (((encH * scale).toInt() / hAlign) * hAlign).coerceAtLeast(hAlign)
                if (!videoCaps.isSizeSupported(encW, encH)) {
                    // Fallback cap to 4K pixel budget preserving exact aspect ratio (e.g. 2880x2160 for 4:3 Open Gate).
                    val pixelCap = 3840.0 * 2160.0
                    val pxScale = kotlin.math.sqrt(pixelCap / (width.toDouble() * height.toDouble())).coerceAtMost(1.0)
                    encW = (((width * pxScale).toInt() / 16) * 16).coerceAtLeast(16)
                    encH = (((height * pxScale).toInt() / 16) * 16).coerceAtLeast(16)
                }
                PLog.w(TAG, "Adjusted unsupported encoder size ${width}x$height -> ${encW}x$encH for $requestedCodecMime")
                requestedSize = Size(encW, encH)
            }
            val isCbrSupported = capabilities.encoderCapabilities?.isBitrateModeSupported(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR) == true
            val bitrateMode = if (isCbrSupported) {
                MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR
            } else {
                PLog.w(TAG, "CBR bitrate mode not supported, falling back to VBR")
                MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR
            }
            val resolvedColorConfig = resolveVideoEncoderColorConfig(codecInfo, requestedCodecMime, requestedColorConfig)
            preparedEncoderColorConfig = resolvedColorConfig
            val resolvedBitrate = codecInfo?.let { info ->
                runCatching {
                    val range = info.getCapabilitiesForType(requestedCodecMime).videoCapabilities.bitrateRange
                    videoBitrate.coerceIn(range.lower, range.upper)
                }.getOrDefault(videoBitrate)
            } ?: videoBitrate
            val format = MediaFormat.createVideoFormat(requestedCodecMime, encW, encH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, resolvedBitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, requestedFps)
                setInteger(MediaFormat.KEY_CAPTURE_RATE, requestedFps)
                setInteger(MediaFormat.KEY_OPERATING_RATE, requestedFps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, I_FRAME_INTERVAL)
                setInteger(MediaFormat.KEY_PRIORITY, 0)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    setInteger(MediaFormat.KEY_LATENCY, 0)
                }
                setInteger(MediaFormat.KEY_BITRATE_MODE, bitrateMode)
                setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
                resolvedColorConfig.applyTo(this)
            }
            currentEncoderBitrateBps = resolvedBitrate
            usingAsyncVideoEncoder = false
            fun tryConfigureAndStart(fmt: MediaFormat, useAsync: Boolean) {
                if (useAsync) {
                    val thread = HandlerThread("VideoEncoderAsync").apply { start() }
                    val handler = Handler(thread.looper)
                    asyncCodecThread = thread
                    asyncCodecHandler = handler
                    setCallback(object : MediaCodec.Callback() {
                        override fun onInputBufferAvailable(codec: MediaCodec, index: Int) {
                            // Surface input mode does not use input buffers.
                        }

                        override fun onOutputBufferAvailable(
                            codec: MediaCodec,
                            index: Int,
                            info: MediaCodec.BufferInfo,
                        ) {
                            if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                                val buf = try { codec.getOutputBuffer(index) } catch (_: IllegalStateException) { null }
                                if (buf != null) {
                                    asyncVideoSampleQueue.add(copyEncodedSample(buf, info))
                                }
                            }
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                asyncVideoEosSeen = true
                            }
                            try {
                                codec.releaseOutputBuffer(index, false)
                            } catch (_: IllegalStateException) {
                            }
                        }

                        override fun onError(codec: MediaCodec, e: MediaCodec.CodecException) {
                            PLog.e(TAG, "Async video encoder error: isTransient=${e.isTransient}, errorCode=${e.errorCode}", e)
                            if (!e.isTransient) {
                                asyncVideoEosSeen = true
                                errorCallback?.invoke("Video encoder error: ${e.diagnosticInfo}")
                                if (!stopRequested) {
                                    forceStop()
                                }
                            }
                        }

                        override fun onOutputFormatChanged(codec: MediaCodec, format: MediaFormat) {
                            pendingAsyncVideoFormat = format
                        }
                    }, handler)
                    usingAsyncVideoEncoder = true
                } else {
                    usingAsyncVideoEncoder = false
                    asyncCodecThread?.quitSafely()
                    asyncCodecThread = null
                    asyncCodecHandler = null
                }
                configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                inputSurface = createInputSurface()
                start()
            }
            try {
                if (asyncEncoderEnabled) {
                    try {
                        tryConfigureAndStart(format, useAsync = true)
                    } catch (asyncEx: Exception) {
                        PLog.w(TAG, "Async encoder mode unavailable, falling back to sync: ${asyncEx.message}")
                        inputSurface?.release()
                        inputSurface = null
                        asyncCodecThread?.quitSafely()
                        asyncCodecThread = null
                        asyncCodecHandler = null
                        reset()
                        tryConfigureAndStart(format, useAsync = false)
                    }
                } else {
                    tryConfigureAndStart(format, useAsync = false)
                }
            } catch (e: Exception) {
                PLog.e(TAG, "Failed to start video encoder with primary config: ${e.message}")
                inputSurface?.release()
                inputSurface = null
                format.setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
                reset()
                try {
                    tryConfigureAndStart(format, useAsync = false)
                } catch (e2: Exception) {
                    PLog.w(TAG, "Retrying encoder without KEY_OPERATING_RATE/CAPTURE_RATE: ${e2.message}")
                    inputSurface?.release()
                    inputSurface = null
                    runCatching { format.setInteger(MediaFormat.KEY_OPERATING_RATE, 0) }
                    reset()
                    tryConfigureAndStart(format, useAsync = false)
                }
            }
            val negotiatedBitDepth = if (resolvedColorConfig.codecProfile != null && requestedColorConfig.logProfile.isEnabled) 10 else 8
            _liveTelemetry.update {
                it.copy(
                    bitDepth = negotiatedBitDepth,
                    encoderSizeLabel = "${encW}x${encH}",
                    asyncEncoderActive = usingAsyncVideoEncoder,
                )
            }
            PLog.i(
                TAG,
                "Prepared video encoder: mime=$requestedCodecMime, size=${encW}x${encH}, " +
                    "bitDepth=${negotiatedBitDepth}bit, async=$usingAsyncVideoEncoder, " +
                    "bitrateMode=${if (bitrateMode == 2) "CBR" else "VBR"}, " +
                    "colorPipeline=${resolvedColorConfig.pipeline}, colorStandard=${resolvedColorConfig.colorStandard}, " +
                    "colorTransfer=${resolvedColorConfig.colorTransfer}, colorRange=${resolvedColorConfig.colorRange}, " +
                    "codecProfile=${resolvedColorConfig.codecProfile}, prefer10BitSurface=${resolvedColorConfig.prefer10BitInputSurface}, " +
                    "request=${requestedColorConfig.logProfile.name}, hasLut=${requestedColorConfig.hasActiveLut}"
            )
            if (requestedColorConfig.logProfile.isEnabled && resolvedColorConfig.codecProfile == null) {
                PLog.w(
                    TAG,
                    "Selected codec does not expose a 10-bit profile for ${requestedColorConfig.logProfile.name}. " +
                        "Recording will continue, but encoded Log compatibility may be reduced."
                )
            }
        }
    }

    private fun initAudioEncoder(startLoop: Boolean = true): Boolean {
        if (sessionTimelapseMultiplier > 1) {
            PLog.i(TAG, "Timelapse ${sessionTimelapseMultiplier}x active: skipping audio track for clean speed-up")
            return false
        }
        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            PLog.w(TAG, "Audio permission missing, continue without audio")
            return false
        }

        return try {
            val plans = buildAudioRecordPlans()
            val preparedAudioRecord = createAudioRecordFromPlans(plans) ?: return false
            audioRecord = preparedAudioRecord.recorder.apply {
                if (startLoop) {
                    startRecording()
                }
            }
            activeAudioConfig = preparedAudioRecord.plan.config
            remainingAudioPlans = preparedAudioRecord.remainingPlans
            audioEncoder = createAndStartAudioEncoder(activeAudioConfig)

            PLog.i(
                TAG,
                "Audio encoder initialized: ${activeAudioConfig.label}, " +
                    "channels=${activeAudioConfig.channelCount}, bitrate=${activeAudioConfig.bitrate}, " +
                    "device=${preparedAudioRecord.plan.preferredDevice?.toVideoAudioInputId() ?: VIDEO_AUDIO_INPUT_AUTO}"
            )
            if (startLoop) {
                startAudioLoop()
            }
            true
        } catch (e: Exception) {
            PLog.e(TAG, "Failed to initialize audio encoder", e)
            audioRecord?.release()
            audioRecord = null
            remainingAudioPlans = emptyList()
            audioEncoder?.release()
            audioEncoder = null
            false
        }
    }

    private fun createAndStartAudioEncoder(config: AudioCaptureConfig): MediaCodec {
        return MediaCodec.createEncoderByType(AUDIO_MIME).apply {
            val format = MediaFormat.createAudioFormat(
                AUDIO_MIME,
                AUDIO_SAMPLE_RATE,
                config.channelCount
            ).apply {
                setInteger(MediaFormat.KEY_BIT_RATE, config.bitrate)
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            }
            configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            start()
        }
    }

    private fun buildAudioRecordPlans(): List<AudioRecordPlan> {
        val preferredDevice = resolvePreferredAudioInputDevice()
        val plans = mutableListOf<AudioRecordPlan>()
        if (preferredDevice != null) {
            val supportedChannelCounts = preferredDevice.channelCounts
            val preferredConfigs = if (
                supportedChannelCounts.isNotEmpty() &&
                AUDIO_STEREO_CHANNEL_COUNT !in supportedChannelCounts
            ) {
                PLog.i(
                    TAG,
                    "Preferred audio input ${preferredDevice.toVideoAudioInputId()} reports channelCounts=" +
                        "${supportedChannelCounts.joinToString()}, preferring mono"
                )
                listOf(monoAudioConfig())
            } else {
                listOf(stereoAudioConfig(), monoAudioConfig())
            }
            preferredConfigs.forEach { config ->
                plans += AudioRecordPlan(config = config, preferredDevice = preferredDevice)
            }
        }
        listOf(stereoAudioConfig(), monoAudioConfig()).forEach { config ->
            plans += AudioRecordPlan(config = config, preferredDevice = null)
        }
        return plans.distinctBy { it.config.channelMask to it.preferredDevice?.id }
    }

    private fun createAudioRecordFromPlans(plans: List<AudioRecordPlan>): PreparedAudioRecord? {
        for (index in plans.indices) {
            val plan = plans[index]
            val recorder = createAudioRecord(plan) ?: continue
            return PreparedAudioRecord(
                recorder = recorder,
                plan = plan,
                remainingPlans = plans.drop(index + 1),
            )
        }
        PLog.w(TAG, "No supported audio capture channel configuration found")
        return null
    }

    private fun createAudioRecord(plan: AudioRecordPlan): AudioRecord? {
        val config = plan.config
        val minBufferSize = try {
            AudioRecord.getMinBufferSize(
                AUDIO_SAMPLE_RATE,
                config.channelMask,
                AudioFormat.ENCODING_PCM_16BIT
            )
        } catch (e: Exception) {
            PLog.w(TAG, "AudioRecord min buffer query failed for ${config.label}: ${e.message}")
            return null
        }
        if (minBufferSize <= 0) {
            PLog.w(TAG, "AudioRecord does not support ${config.label}: minBufferSize=$minBufferSize")
            return null
        }

        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.CAMCORDER,
                AUDIO_SAMPLE_RATE,
                config.channelMask,
                AudioFormat.ENCODING_PCM_16BIT,
                minBufferSize * 2
            )
        } catch (e: Exception) {
            PLog.w(TAG, "AudioRecord creation failed for ${config.label}: ${e.message}")
            return null
        }
        if (recorder.state == AudioRecord.STATE_INITIALIZED) {
            applyPreferredAudioInput(recorder, plan.preferredDevice)
            PLog.i(
                TAG,
                "AudioRecord initialized: ${config.label}, bufferSize=${minBufferSize * 2}, " +
                    "device=${plan.preferredDevice?.toVideoAudioInputId() ?: VIDEO_AUDIO_INPUT_AUTO}"
            )
            return recorder
        }

        recorder.release()
        PLog.w(TAG, "AudioRecord failed to initialize with ${config.label}")
        return null
    }

    private fun stereoAudioConfig(): AudioCaptureConfig {
        return AudioCaptureConfig(
            channelMask = AudioFormat.CHANNEL_IN_STEREO,
            channelCount = AUDIO_STEREO_CHANNEL_COUNT,
            bitrate = AUDIO_STEREO_BITRATE,
            label = "stereo"
        )
    }

    private fun monoAudioConfig(): AudioCaptureConfig {
        return AudioCaptureConfig(
            channelMask = AudioFormat.CHANNEL_IN_MONO,
            channelCount = AUDIO_MONO_CHANNEL_COUNT,
            bitrate = AUDIO_MONO_BITRATE,
            label = "mono"
        )
    }

    private fun resolvePreferredAudioInputDevice(): AudioDeviceInfo? {
        if (preferredAudioInputId == VIDEO_AUDIO_INPUT_AUTO) {
            PLog.d(TAG, "Use system default audio input routing")
            return null
        }
        val preferredDevice = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
            .firstOrNull { it.isSource && it.toVideoAudioInputId() == preferredAudioInputId }
        if (preferredDevice == null) {
            PLog.w(TAG, "Preferred audio input not found, fallback to system routing: $preferredAudioInputId")
        }
        return preferredDevice
    }

    private fun applyPreferredAudioInput(audioRecord: AudioRecord, preferredDevice: AudioDeviceInfo?) {
        if (preferredDevice == null) {
            PLog.d(TAG, "Use system default audio input routing")
            return
        }
        val routed = audioRecord.setPreferredDevice(preferredDevice)
        PLog.i(
            TAG,
            "Apply preferred audio input=${preferredDevice.toVideoAudioInputId()}, type=${preferredDevice.type}, success=$routed"
        )
    }

    private fun createMuxer() {
        val output = VideoMediaStoreWriter.createPendingVideo(
            context = context,
            dateTakenMs = outputDateTakenMs,
            recordingPath = requestedRecordingPath,
            recordingTreeUri = requestedRecordingTreeUri
        ) ?: throw IllegalStateException("Failed to create video output")
        pendingVideoOutput = output
        muxer = MediaMuxer(output.descriptor.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).apply {
            setOrientationHint(requestedOrientationHintDegrees)
            colorMetadataTrackIndex = VideoColorMetadata.addTrack(this)
        }
    }

    private fun startAudioLoop() {
        audioRecordJob = scope.launch {
            val activePair = startAudioCaptureWithFallback()
            if (activePair == null) {
                disableAudioIfMuxerNotStarted("All audio capture configurations failed to start")
                return@launch
            }
            val (recorder, encoder) = activePair
            if (!isRecording || stopRequested) {
                try {
                    recorder.stop()
                } catch (_: Exception) {
                }
                return@launch
            }

            startAudioDrain()

            val buffer = ByteArray(4096)
            var consecutiveReadErrors = 0
            var hpPrevInL = 0f
            var hpPrevOutL = 0f
            var hpPrevInR = 0f
            var hpPrevOutR = 0f
            var windDuckGain = 1f
            var hpStage2InL = 0f
            var hpStage2OutL = 0f
            var hpStage2InR = 0f
            var hpStage2OutR = 0f
            recordingLoop@ while (isRecording && !stopRequested) {
                val read = try {
                    recorder.read(buffer, 0, buffer.size)
                } catch (e: Exception) {
                    PLog.e(TAG, "AudioRecord.read threw exception", e)
                    break@recordingLoop
                }
                if (read < 0) {
                    consecutiveReadErrors += 1
                    PLog.e(
                        TAG,
                        "AudioRecord.read failed: code=$read, consecutive=$consecutiveReadErrors, " +
                            "config=${activeAudioConfig.label}"
                    )
                    val fatalError = read == AudioRecord.ERROR_INVALID_OPERATION ||
                        read == AudioRecord.ERROR_BAD_VALUE ||
                        read == AudioRecord.ERROR_DEAD_OBJECT ||
                        consecutiveReadErrors >= 5
                    if (fatalError) {
                        break@recordingLoop
                    }
                    delay(5L)
                    continue
                }
                if (read == 0) {
                    delay(5L)
                    continue
                }
                consecutiveReadErrors = 0
                val readCompleteBoottimeNs = SystemClock.elapsedRealtimeNanos()
                val bytesPerFrame = audioBytesPerFrame()
                val frameAlignedRead = read - (read % bytesPerFrame)
                if (frameAlignedRead <= 0) continue

                val frameCount = frameAlignedRead / bytesPerFrame
                val firstFramePosition = audioFramesRead
                val bufferStartTimeUs = resolveAudioCaptureTimeUs(
                    recorder = recorder,
                    firstFramePosition = firstFramePosition,
                    frameCount = frameCount,
                    readCompleteBoottimeNs = readCompleteBoottimeNs,
                )
                audioFramesRead += frameCount.toLong()
                logFirstAudioCaptureTime(bufferStartTimeUs)

                val activeRanges = resolveActiveAudioFrameRanges(
                    bufferStartTimeUs = bufferStartTimeUs,
                    frameCount = frameCount,
                )
                // Apply live Audio Console / Concert Mode gain, high-pass isolation, wind-cut ducking & soft safety limiter in-place
                val audioCfg = com.hinnka.mycamera.video.AudioConsoleController.liveGainSnapshot()
                val isWindCut = audioCfg.isolationMode == com.hinnka.mycamera.video.MicIsolationMode.WIND_CUT
                val hpAlpha = when (audioCfg.isolationMode) {
                    com.hinnka.mycamera.video.MicIsolationMode.LOW_CUT -> 0.9845f
                    com.hinnka.mycamera.video.MicIsolationMode.WIND_CUT -> 0.9793f // ~160 Hz @ 48 kHz
                    com.hinnka.mycamera.video.MicIsolationMode.VOICE_FOCUS -> 0.9740f
                    com.hinnka.mycamera.video.MicIsolationMode.OFF -> 0f
                }
                val needsDsp = audioCfg.gainLinear != 1f || audioCfg.limiterEnabled || hpAlpha > 0f || audioSafetyPadEnabled
                run {
                    val endByte = frameAlignedRead - 1
                    var idx = 0
                    var ch = 0
                    var sumSqL = 0.0
                    var sumSqR = 0.0
                    var countL = 0
                    var countR = 0
                    var peakClipped = false
                    while (idx < endByte) {
                        val lo = buffer[idx].toInt() and 0xFF
                        val hi = buffer[idx + 1].toInt()
                        var sample = ((hi shl 8) or lo).toShort().toFloat() / 32768f
                        if (needsDsp) {
                            if (hpAlpha > 0f) {
                                if (ch == 0) {
                                    var y = hpAlpha * (hpPrevOutL + sample - hpPrevInL)
                                    hpPrevInL = sample
                                    hpPrevOutL = y
                                    if (isWindCut) {
                                        // Cascaded 2nd-order HPF (12 dB/oct rumble cut) + gust transient ducking
                                        val y2 = hpAlpha * (hpStage2OutL + y - hpStage2InL)
                                        hpStage2InL = y
                                        hpStage2OutL = y2
                                        y = y2
                                    }
                                    sample = y
                                } else {
                                    var y = hpAlpha * (hpPrevOutR + sample - hpPrevInR)
                                    hpPrevInR = sample
                                    hpPrevOutR = y
                                    if (isWindCut) {
                                        val y2 = hpAlpha * (hpStage2OutR + y - hpStage2InR)
                                        hpStage2InR = y
                                        hpStage2OutR = y2
                                        y = y2
                                    }
                                    sample = y
                                }
                                if (isWindCut) {
                                    val peak = kotlin.math.abs(sample)
                                    val targetDuck = if (peak > 0.72f) (0.72f / peak).coerceAtLeast(0.45f) else 1f
                                    val coeff = if (targetDuck < windDuckGain) 0.12f else 0.002f
                                    windDuckGain += (targetDuck - windDuckGain) * coeff
                                    sample *= windDuckGain
                                }
                            }
                            sample *= audioCfg.gainLinear
                            if (audioSafetyPadEnabled && activeAudioConfig.channelCount > 1 && ch == 1) {
                                // Right channel records at -12 dB safety pad so loud peaks never ruin the take
                                sample *= SAFETY_PAD_GAIN
                            }
                            if (audioCfg.limiterEnabled) {
                                sample = kotlin.math.tanh(sample.toDouble()).toFloat()
                            }
                            val out = (sample.coerceIn(-1f, 1f) * 32767f).toInt()
                            buffer[idx] = (out and 0xFF).toByte()
                            buffer[idx + 1] = ((out shr 8) and 0xFF).toByte()
                        }
                        if (kotlin.math.abs(sample) >= 0.985f) {
                            peakClipped = true
                        }
                        if (ch == 0 || activeAudioConfig.channelCount == 1) {
                            sumSqL += (sample * sample).toDouble()
                            countL += 1
                        } else {
                            sumSqR += (sample * sample).toDouble()
                            countR += 1
                        }
                        if (activeAudioConfig.channelCount > 1) ch = ch xor 1
                        idx += 2
                    }
                    if (countL > 0) {
                        val rmsL = kotlin.math.sqrt(sumSqL / countL).coerceAtLeast(1e-4)
                        val dbL = (20.0 * kotlin.math.log10(rmsL)).toFloat().coerceIn(-60f, 0f)
                        val dbR = if (countR > 0) {
                            val rmsR = kotlin.math.sqrt(sumSqR / countR).coerceAtLeast(1e-4)
                            (20.0 * kotlin.math.log10(rmsR)).toFloat().coerceIn(-60f, 0f)
                        } else dbL
                        updateLiveAudioLevels(dbL, dbR, peakClipped)
                    }
                }
                for (range in activeRanges) {
                    val rangeFrameCount = range.endFrameExclusive - range.startFrame
                    val rangeStartTimeUs = bufferStartTimeUs +
                        audioFramesToDurationUs(range.startFrame.toLong())
                    if (!queueAudioPcm(
                            encoder = encoder,
                            source = buffer,
                            sourceOffset = range.startFrame * bytesPerFrame,
                            byteCount = rangeFrameCount * bytesPerFrame,
                            firstPresentationTimeUs = rangeStartTimeUs,
                        )
                    ) {
                        break@recordingLoop
                    }
                }
            }
            try {
                recorder.stop()
            } catch (_: Exception) {
            }
            if (!stopRequested) {
                disableAudioIfMuxerNotStarted("Audio recording loop exited before audio format was ready")
            }
        }
    }

    private fun startAudioCaptureWithFallback(): Pair<AudioRecord, MediaCodec>? {
        val initialRecorder = audioRecord
        val initialEncoder = audioEncoder
        if (initialRecorder != null && initialEncoder != null && tryStartAudioRecord(initialRecorder)) {
            return initialRecorder to initialEncoder
        }

        PLog.w(
            TAG,
            "Initial AudioRecord failed to enter RECORDSTATE_RECORDING (${activeAudioConfig.label}), " +
                "trying ${remainingAudioPlans.size} fallback plan(s)"
        )
        try {
            initialRecorder?.stop()
        } catch (_: Exception) {
        }
        try {
            initialRecorder?.release()
        } catch (_: Exception) {
        }
        audioRecord = null

        val fallbackPlans = remainingAudioPlans
        remainingAudioPlans = emptyList()
        for (plan in fallbackPlans) {
            if (!isRecording || stopRequested) return null
            val candidateRecorder = createAudioRecord(plan) ?: continue
            if (!tryStartAudioRecord(candidateRecorder)) {
                try {
                    candidateRecorder.stop()
                } catch (_: Exception) {
                }
                try {
                    candidateRecorder.release()
                } catch (_: Exception) {
                }
                continue
            }

            val encoder = try {
                if (audioEncoder != null && plan.config.channelCount == activeAudioConfig.channelCount) {
                    audioEncoder!!
                } else {
                    synchronized(audioCodecLock) {
                        try {
                            audioEncoder?.stop()
                        } catch (_: Exception) {
                        }
                        try {
                            audioEncoder?.release()
                        } catch (_: Exception) {
                        }
                        audioEncoder = null
                        createAndStartAudioEncoder(plan.config).also { audioEncoder = it }
                    }
                }
            } catch (e: Exception) {
                PLog.e(TAG, "Failed to reconfigure audio encoder for fallback ${plan.config.label}", e)
                try {
                    candidateRecorder.stop()
                } catch (_: Exception) {
                }
                try {
                    candidateRecorder.release()
                } catch (_: Exception) {
                }
                continue
            }

            audioRecord = candidateRecorder
            activeAudioConfig = plan.config
            PLog.i(
                TAG,
                "Audio capture fallback active: ${plan.config.label}, " +
                    "device=${plan.preferredDevice?.toVideoAudioInputId() ?: VIDEO_AUDIO_INPUT_AUTO}"
            )
            return candidateRecorder to encoder
        }

        return null
    }

    private fun tryStartAudioRecord(recorder: AudioRecord): Boolean {
        return try {
            if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                recorder.startRecording()
            }
            val started = recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING
            if (!started) {
                PLog.w(TAG, "AudioRecord.startRecording completed but recordingState=${recorder.recordingState}")
            }
            started
        } catch (e: Exception) {
            PLog.w(TAG, "AudioRecord.startRecording failed: ${e.message}")
            false
        }
    }

    private fun disableAudioIfMuxerNotStarted(reason: String) {
        synchronized(muxerLock) {
            if (muxerStarted || audioFormat != null) return
            if (audioEnabled) {
                PLog.w(TAG, "Disabling audio track before muxer start: $reason")
                audioEnabled = false
                maybeStartMuxerLocked()
            }
        }
    }

    private suspend fun stopAudioRecordJobCleanly() {
        val job = audioRecordJob ?: return
        val finishedNaturally = withTimeoutOrNull(AUDIO_STOP_JOIN_TIMEOUT_MS) {
            job.join()
            true
        } ?: false
        if (!finishedNaturally) {
            PLog.w(TAG, "AudioRecord read did not finish within ${AUDIO_STOP_JOIN_TIMEOUT_MS}ms; stopping AudioRecord")
            try {
                audioRecord?.stop()
            } catch (_: Exception) {
            }
            job.cancel()
            withTimeoutOrNull(AUDIO_STOP_JOIN_TIMEOUT_MS) {
                job.join()
            }
        }
    }

    private fun queueAudioPcm(
        encoder: MediaCodec,
        source: ByteArray,
        sourceOffset: Int,
        byteCount: Int,
        firstPresentationTimeUs: Long,
    ): Boolean {
        var offset = sourceOffset
        val endOffset = sourceOffset + byteCount
        while (offset < endOffset && isRecording && !stopRequested) {
            val inputIndex = try {
                encoder.dequeueInputBuffer(10_000L)
            } catch (_: IllegalStateException) {
                return false
            }
            if (inputIndex < 0) continue

            val inputBuffer = encoder.getInputBuffer(inputIndex) ?: continue
            inputBuffer.clear()
            val bytesPerFrame = audioBytesPerFrame()
            val maxChunkSize = minOf(endOffset - offset, inputBuffer.remaining())
            val chunkSize = maxChunkSize - (maxChunkSize % bytesPerFrame)
            if (chunkSize <= 0) {
                PLog.w(TAG, "Skip audio chunk because encoder input buffer cannot fit a complete audio frame")
                return true
            }

            inputBuffer.put(source, offset, chunkSize)
            val sourceFrameOffset = (offset - sourceOffset) / bytesPerFrame
            val capturePresentationTimeUs = firstPresentationTimeUs +
                audioFramesToDurationUs(sourceFrameOffset.toLong())
            val presentationTimeUs = if (lastQueuedAudioPresentationTimeUs == UNSET_TIMESTAMP) {
                capturePresentationTimeUs
            } else {
                capturePresentationTimeUs.coerceAtLeast(lastQueuedAudioPresentationTimeUs + 1L)
            }
            try {
                encoder.queueInputBuffer(
                    inputIndex,
                    0,
                    chunkSize,
                    presentationTimeUs,
                    0
                )
            } catch (_: IllegalStateException) {
                return false
            }
            lastQueuedAudioPresentationTimeUs = presentationTimeUs
            audioEndPresentationTimeUs = presentationTimeUs +
                audioFramesToDurationUs((chunkSize / bytesPerFrame).toLong())
            offset += chunkSize
        }
        return true
    }

    private fun resolveAudioCaptureTimeUs(
        recorder: AudioRecord,
        firstFramePosition: Long,
        frameCount: Int,
        readCompleteBoottimeNs: Long,
    ): Long {
        val totalFramesAfterRead = firstFramePosition + frameCount.toLong()
        val expectedBufferStartNs =
            readCompleteBoottimeNs - audioFramesToDurationNs(frameCount.toLong())

        if (!audioHardwareTimestampBroken) {
            val timestamp = AudioTimestamp()
            val status = recorder.getTimestamp(
                timestamp,
                AudioTimestamp.TIMEBASE_BOOTTIME,
            )
            if (status == AudioRecord.SUCCESS) {
                if (timestamp.nanoTime > 0L && timestamp.framePosition >= 0L) {
                    val hardwareTimeNs = timestamp.nanoTime +
                        audioFramesToDurationNs(firstFramePosition - timestamp.framePosition)
                    val deltaNs = hardwareTimeNs - expectedBufferStartNs
                    if (deltaNs in -MAX_AUDIO_HARDWARE_TIMESTAMP_LAG_NS..MAX_AUDIO_HARDWARE_TIMESTAMP_LEAD_NS) {
                        audioFallbackStartTimeNs =
                            hardwareTimeNs - audioFramesToDurationNs(firstFramePosition)
                        return hardwareTimeNs / 1_000L
                    }
                    audioHardwareTimestampBroken = true
                    PLog.w(
                        TAG,
                        "AudioRecord hardware timestamp out of BOOTTIME bounds; falling back to " +
                            "elapsedRealtime clock (framePos=${timestamp.framePosition}, readPos=$firstFramePosition, " +
                            "hwNano=${timestamp.nanoTime}, expectedStartNs=$expectedBufferStartNs, " +
                            "deltaMs=${deltaNs / 1_000_000L})"
                    )
                } else {
                    audioHardwareTimestampBroken = true
                    PLog.w(
                        TAG,
                        "AudioRecord hardware timestamp invalid; falling back to elapsedRealtime clock " +
                            "(framePos=${timestamp.framePosition}, hwNano=${timestamp.nanoTime})"
                    )
                }
            }
        }

        val fallbackStartNs = audioFallbackStartTimeNs.takeIf { it != UNSET_TIMESTAMP }
            ?: (readCompleteBoottimeNs - audioFramesToDurationNs(totalFramesAfterRead)).also {
                audioFallbackStartTimeNs = it
            }
        return (fallbackStartNs + audioFramesToDurationNs(firstFramePosition)) / 1_000L
    }

    private fun logFirstAudioCaptureTime(captureTimeUs: Long) {
        if (firstAudioCaptureTimeUs != UNSET_TIMESTAMP) return
        firstAudioCaptureTimeUs = captureTimeUs
        val originUs = synchronized(timelineLock) { timelineOriginUs }
        val offsetMs = if (originUs == UNSET_TIMESTAMP) {
            "pending-video-origin"
        } else {
            "${(captureTimeUs - originUs) / 1_000f}"
        }
        PLog.i(
            TAG,
            "Audio capture timeline established: firstAudioCaptureUs=$captureTimeUs, " +
                "initialAvOffsetMs=$offsetMs"
        )
    }

    private fun resolveActiveAudioFrameRanges(
        bufferStartTimeUs: Long,
        frameCount: Int,
    ): List<FrameRange> {
        if (frameCount <= 0) return emptyList()
        val bufferEndTimeUs = bufferStartTimeUs + audioFramesToDurationUs(frameCount.toLong())
        val pauses = synchronized(timelineLock) {
            buildList {
                addAll(pauseIntervals)
                if (activePauseStartTimeUs != UNSET_TIMESTAMP) {
                    add(PauseInterval(activePauseStartTimeUs, Long.MAX_VALUE))
                }
            }
        }
        var activeRanges = listOf(FrameRange(0, frameCount))
        for (pause in pauses) {
            if (pause.startTimeUs >= bufferEndTimeUs || pause.endTimeUs <= bufferStartTimeUs) continue
            val pauseStartFrame = audioFrameOffsetAtOrAfter(
                timestampUs = pause.startTimeUs,
                bufferStartTimeUs = bufferStartTimeUs,
                bufferEndTimeUs = bufferEndTimeUs,
                frameCount = frameCount,
            )
            val pauseEndFrame = if (pause.endTimeUs == Long.MAX_VALUE) {
                frameCount
            } else {
                audioFrameOffsetAtOrAfter(
                    timestampUs = pause.endTimeUs,
                    bufferStartTimeUs = bufferStartTimeUs,
                    bufferEndTimeUs = bufferEndTimeUs,
                    frameCount = frameCount,
                )
            }
            activeRanges = activeRanges.flatMap { range ->
                if (pauseEndFrame <= range.startFrame || pauseStartFrame >= range.endFrameExclusive) {
                    listOf(range)
                } else {
                    buildList {
                        if (range.startFrame < pauseStartFrame) {
                            add(FrameRange(range.startFrame, pauseStartFrame))
                        }
                        if (pauseEndFrame < range.endFrameExclusive) {
                            add(FrameRange(pauseEndFrame, range.endFrameExclusive))
                        }
                    }
                }
            }
            if (activeRanges.isEmpty()) break
        }
        return activeRanges
    }

    private fun audioFrameOffsetAtOrAfter(
        timestampUs: Long,
        bufferStartTimeUs: Long,
        bufferEndTimeUs: Long,
        frameCount: Int,
    ): Int {
        if (timestampUs <= bufferStartTimeUs) return 0
        if (timestampUs >= bufferEndTimeUs) return frameCount
        val deltaUs = timestampUs - bufferStartTimeUs
        return ((deltaUs * AUDIO_SAMPLE_RATE + MICROS_PER_SECOND - 1L) / MICROS_PER_SECOND)
            .toInt()
            .coerceIn(0, frameCount)
    }

    private fun audioFramesToDurationUs(frameCount: Long): Long {
        return frameCount * MICROS_PER_SECOND / AUDIO_SAMPLE_RATE
    }

    private fun audioFramesToDurationNs(frameCount: Long): Long {
        return frameCount * NANOS_PER_SECOND / AUDIO_SAMPLE_RATE
    }

    private fun audioBytesPerFrame(): Int {
        return activeAudioConfig.channelCount * AUDIO_BYTES_PER_SAMPLE
    }

    private fun mapCameraTimestampToBoottimeNs(cameraTimestampNs: Long): Long {
        if (!cameraTimestampCalibrated) {
            val nowBoottimeNs = SystemClock.elapsedRealtimeNanos()
            val driftNs = nowBoottimeNs - cameraTimestampNs
            cameraTimestampToBoottimeOffsetNs =
                if (requestedCameraTimestampSource == CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME &&
                    abs(driftNs) <= MAX_CAMERA_REALTIME_DRIFT_NS
                ) {
                    0L
                } else {
                    PLog.w(
                        TAG,
                        "Calibrating camera timestamp to BOOTTIME: source=$requestedCameraTimestampSource, " +
                            "cameraNs=$cameraTimestampNs, boottimeNs=$nowBoottimeNs, offsetMs=${driftNs / 1_000_000L}"
                    )
                    driftNs
                }
            cameraTimestampCalibrated = true
        }
        return cameraTimestampNs + cameraTimestampToBoottimeOffsetNs
    }

    private fun establishTimelineOrigin(firstVideoPresentationTimeUs: Long) {
        val established = synchronized(timelineLock) {
            if (timelineOriginUs != UNSET_TIMESTAMP) {
                false
            } else {
                timelineOriginUs = firstVideoPresentationTimeUs
                true
            }
        }
        if (established) {
            val audioOffsetMs = firstAudioCaptureTimeUs
                .takeIf { it != UNSET_TIMESTAMP }
                ?.let { (it - firstVideoPresentationTimeUs) / 1_000f }
            PLog.i(
                TAG,
                "Recording timeline established: firstVideoCaptureUs=$firstVideoPresentationTimeUs, " +
                    "initialAvOffsetMs=${audioOffsetMs ?: "pending-audio"}"
            )
        }
    }

    private fun drainRealtimeFrames() {
        while (true) {
            val yuvFrame = synchronized(realtimeFrameLock) {
                if (pendingRealtimeFrameCount <= 0) {
                    renderLoopRunning = false
                    return
                }
                pendingRealtimeFrameCount -= 1
                if (requestedInputMode == VideoInputMode.OES || requestedEnhancedStabilization) null else pendingYuvFrames.pollFirst()
            }

            // Ordinary FIFO leases were captured before stop and must be drained. EIS
            // notifications are wake-ups: consuming them after stop can select newer frames
            // still being produced for preview and accidentally extend the recording.
            if (!isRecording || isPaused || (stopRequested && (requestedEnhancedStabilization || requestedInputMode == VideoInputMode.OES))) {
                yuvFrame?.close()
                continue
            }

            try {
                val videoRenderer = renderer
                if (videoRenderer == null) {
                    yuvFrame?.close()
                    continue
                }
                val renderStartMs = SystemClock.elapsedRealtime()
                val snapshotRequest = synchronized(realtimeFrameLock) { pendingSnapshot }
                val snapshotCallback: ((Bitmap?) -> Unit)? = snapshotRequest?.let { request ->
                    { bitmap ->
                        synchronized(realtimeFrameLock) {
                            if (pendingSnapshot === request) {
                                pendingSnapshot = null
                            }
                        }
                        if (bitmap != null) {
                            request(
                                VideoFrameSnapshot(
                                    bitmap,
                                    requestedOrientationHintDegrees,
                                    requestedFlipEncodedFrame,
                                )
                            )
                        }
                    }
                }
                val tlMult = sessionTimelapseMultiplier
                if (tlMult > 1) {
                    val idx = timelapseFrameCounter++
                    if (idx % tlMult != 0) {
                        if (yuvFrame != null) {
                            yuvFrame.close()
                        } else {
                            videoRenderer.consumeSkippedOesFrame()
                        }
                        statsIncomingFrames = (statsIncomingFrames - 1).coerceAtLeast(0)
                        continue
                    }
                }
                val presentationTimeNs = yuvFrame.use { frame ->
                    videoRenderer.renderLatestFrame(
                        mapPresentationTimeNs = ::mapCameraTimestampToBoottimeNs,
                        yuvImage = frame?.image,
                        onSnapshot = snapshotCallback,
                    )
                } ?: continue
                establishTimelineOrigin(presentationTimeNs / 1_000L)
                val renderCostMs = (SystemClock.elapsedRealtime() - renderStartMs).coerceAtLeast(0L)
                statsAcceptedFrames += 1
                statsRenderedFrames += 1
                statsRenderTimeTotalMs += renderCostMs
                if (renderCostMs > statsRenderTimeMaxMs) {
                    statsRenderTimeMaxMs = renderCostMs
                }
                logRenderStatsIfNeeded()
            } catch (e: Exception) {
                val diagnostic = if (e is MediaCodec.CodecException) {
                    "isTransient=${e.isTransient}, isRecoverable=${e.isRecoverable}, errorCode=${e.errorCode}"
                } else ""
                val message = "Failed to render dedicated recording frame. $diagnostic"
                PLog.e(TAG, message, e)
                synchronized(realtimeFrameLock) {
                    renderLoopRunning = false
                }
                errorCallback?.invoke(message)
                if (!stopRequested) {
                    forceStop()
                }
                return
            }
        }
    }

    private fun logRenderStatsIfNeeded() {
        val nowMs = SystemClock.elapsedRealtime()
        if (statsWindowStartMs == 0L) {
            statsWindowStartMs = nowMs
            return
        }
        val elapsedMs = nowMs - statsWindowStartMs
        if (elapsedMs < 1000L) return

        val incomingFps = statsIncomingFrames * 1000f / elapsedMs.toFloat()
        val acceptedFps = statsAcceptedFrames * 1000f / elapsedMs.toFloat()
        val renderedFps = statsRenderedFrames * 1000f / elapsedMs.toFloat()
        val avgRenderMs = if (statsRenderedFrames > 0) {
            statsRenderTimeTotalMs.toFloat() / statsRenderedFrames.toFloat()
        } else {
            0f
        }
        val windowDropped = (statsIncomingFrames - statsRenderedFrames).coerceAtLeast(0).toLong()
        totalDroppedFrames += windowDropped

        // Live Thermal Headroom & Low-Storage Guard (every ~5s)
        if (nowMs - lastThermalPollMs >= THERMAL_POLL_INTERVAL_MS) {
            lastThermalPollMs = nowMs
            val freeBytes = runCatching {
                StatFs(Environment.getExternalStorageDirectory().path).availableBytes
            }.getOrDefault(Long.MAX_VALUE)
            val bytesPerSec = (currentEncoderBitrateBps / 8L).coerceAtLeast(250_000L)
            val estRemainingSec = if (freeBytes == Long.MAX_VALUE) -1L else (freeBytes / bytesPerSec).coerceAtLeast(0L)
            val lowStorage = freeBytes < LOW_STORAGE_WARN_BYTES
            if (freeBytes < LOW_STORAGE_STOP_BYTES && isRecording && !stopRequested) {
                PLog.w(TAG, "Free storage critically low (${freeBytes / (1024 * 1024)} MB) — stopping recording safely to prevent corruption")
                stopRecording()
            }

            var warn = false
            var validHeadroom = 0f
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val headroom = runCatching { powerManager?.getThermalHeadroom(10) ?: 0f }.getOrDefault(0f)
                validHeadroom = if (headroom.isNaN() || headroom.isInfinite()) 0f else headroom.coerceAtLeast(0f)
                warn = validHeadroom >= THERMAL_STEPDOWN_THRESHOLD
                if (com.hinnka.mycamera.camera.ModeUpgradeRuntimeState.videoThermalAutoStepDownEnabled) {
                    ThermalPostProcessGuard.update(context)
                }
                if (warn && !thermalBitrateSteppedDown && currentEncoderBitrateBps > 8_000_000) {
                    thermalBitrateSteppedDown = true
                    val steppedBps = (currentEncoderBitrateBps * 3 / 4).coerceAtLeast(8_000_000)
                    currentEncoderBitrateBps = steppedBps
                    runCatching {
                        val params = Bundle().apply {
                            putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE, steppedBps)
                        }
                        synchronized(videoCodecLock) {
                            videoEncoder?.setParameters(params)
                        }
                    }
                    PLog.w(TAG, "Thermal headroom ${"%.2f".format(Locale.US, validHeadroom)} >= $THERMAL_STEPDOWN_THRESHOLD: stepped video bitrate down to ${steppedBps / 1_000_000} Mbps")
                }
            }
            _liveTelemetry.update {
                it.copy(
                    droppedFrames = totalDroppedFrames,
                    thermalWarning = warn,
                    thermalHeadroom = validHeadroom,
                    remainingSeconds = estRemainingSec,
                    lowStorageWarning = lowStorage,
                )
            }
        } else {
            _liveTelemetry.update { it.copy(droppedFrames = totalDroppedFrames) }
        }

        // Flush user FLAG clip markers into SRT sidecar
        if (sidecarTelemetryEnabled && isRecording) {
            var markerIdx = _liveTelemetry.value.markerCount
            while (true) {
                val markMs = pendingClipMarkers.poll() ?: break
                sidecarIndex += 1
                sidecarBuilder.append(sidecarIndex).append('\n')
                    .append(formatSrtTime(markMs)).append(" --> ").append(formatSrtTime(markMs + 1000L)).append('\n')
                    .append("[MARK ").append(markerIdx.coerceAtLeast(1)).append("]\n\n")
            }
        }

        // Metadata Sidecar (.srt) 1-second entry (both nowMs & recordingStartElapsedMs use elapsedRealtime)
        if (sidecarTelemetryEnabled && isRecording && !isPaused) {
            val baseMs = recordingStartElapsedMs.takeIf { it > 0L } ?: nowMs
            val recSec = ((nowMs - baseMs).coerceAtLeast(0L) / 1000L)
            if (recSec > lastSidecarSecond) {
                lastSidecarSecond = recSec
                sidecarIndex += 1
                val m = latestMetadata
                val startTs = formatSrtTime(recSec * 1000L)
                val endTs = formatSrtTime((recSec + 1L) * 1000L)
                val line = buildString {
                    append(String.format(Locale.US, "%.1fx", m.zoomRatio))
                    if (m.focalLengthMm > 0f) append(String.format(Locale.US, " | %.1fmm", m.focalLengthMm))
                    if (m.iso > 0) append(" | ISO ${m.iso}")
                    if (m.shutterSpeedText.isNotBlank()) append(" | ${m.shutterSpeedText}")
                    if (m.whiteBalanceKelvin > 0) append(" | ${m.whiteBalanceKelvin}K")
                    append(" | ${requestedFps}fps")
                }
                sidecarBuilder.append(sidecarIndex).append('\n')
                    .append(startTs).append(" --> ").append(endTs).append('\n')
                    .append(line).append("\n\n")
            }
        }

        PLog.i(
            TAG,
            "Video encoder stats: requested=${requestedFps}, incomingFps=${"%.1f".format(incomingFps)}, " +
                "acceptedFps=${"%.1f".format(acceptedFps)}, renderedFps=${"%.1f".format(renderedFps)}, " +
                "droppedTotal=$totalDroppedFrames, pendingFrames=$pendingRealtimeFrameCount, " +
                "avgRenderMs=${"%.1f".format(avgRenderMs)}, maxRenderMs=$statsRenderTimeMaxMs"
        )

        statsWindowStartMs = nowMs
        statsIncomingFrames = 0
        statsAcceptedFrames = 0
        statsRenderedFrames = 0
        statsRenderTimeTotalMs = 0L
        statsRenderTimeMaxMs = 0L
    }

    private fun startVideoDrain() {
        videoDrainJob = scope.launch {
            if (usingAsyncVideoEncoder) {
                while (isActive) {
                    val fmt = pendingAsyncVideoFormat
                    if (fmt != null) {
                        pendingAsyncVideoFormat = null
                        synchronized(muxerLock) {
                            videoFormat = fmt
                            maybeStartMuxerLocked()
                        }
                    }
                    var drainedAny = false
                    while (true) {
                        val sample = asyncVideoSampleQueue.poll() ?: break
                        drainedAny = true
                        writeSample(
                            isVideo = true,
                            buffer = ByteBuffer.wrap(sample.data, 0, sample.info.size),
                            info = sample.info,
                        )
                        recycleSampleBuffer(sample.data)
                    }
                    if (asyncVideoEosSeen && asyncVideoSampleQueue.isEmpty()) {
                        break
                    }
                    if (!drainedAny) {
                        delay(4L)
                    }
                }
            } else {
                val bufferInfo = MediaCodec.BufferInfo()
                while (isActive) {
                    if (!drainVideoEncoderOnce(bufferInfo)) {
                        break
                    }
                }
            }
        }
    }

    private fun startAudioDrain() {
        if (!audioEnabled || audioDrainJob != null) return
        audioDrainJob = scope.launch {
            val bufferInfo = MediaCodec.BufferInfo()
            while (isActive) {
                if (!drainAudioEncoderOnce(bufferInfo)) {
                    break
                }
            }
        }
    }

    private fun drainVideoEncoderOnce(bufferInfo: MediaCodec.BufferInfo): Boolean {
        return synchronized(videoCodecLock) {
            val encoder = videoEncoder ?: return@synchronized false
            val index = try {
                encoder.dequeueOutputBuffer(bufferInfo, 10_000L)
            } catch (_: IllegalStateException) {
                return@synchronized false
            }
            drainEncoderOutput(
                encoder = encoder,
                bufferInfo = bufferInfo,
                index = index,
                isVideo = true
            )
        }
    }

    private fun drainAudioEncoderOnce(bufferInfo: MediaCodec.BufferInfo): Boolean {
        return synchronized(audioCodecLock) {
            val encoder = audioEncoder ?: return@synchronized false
            val index = try {
                encoder.dequeueOutputBuffer(bufferInfo, 10_000L)
            } catch (_: IllegalStateException) {
                return@synchronized false
            }
            drainEncoderOutput(
                encoder = encoder,
                bufferInfo = bufferInfo,
                index = index,
                isVideo = false
            )
        }
    }

    private fun drainEncoderOutput(
        encoder: MediaCodec,
        bufferInfo: MediaCodec.BufferInfo,
        index: Int,
        isVideo: Boolean
    ): Boolean {
        when {
            index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                synchronized(muxerLock) {
                    if (isVideo) {
                        videoFormat = encoder.outputFormat
                    } else {
                        audioFormat = encoder.outputFormat
                    }
                    maybeStartMuxerLocked()
                }
            }
            index >= 0 -> {
                val outputBuffer = try {
                    encoder.getOutputBuffer(index)
                } catch (_: IllegalStateException) {
                    return false
                }
                if (outputBuffer != null && bufferInfo.size > 0) {
                    writeSample(
                        isVideo = isVideo,
                        buffer = outputBuffer,
                        info = bufferInfo
                    )
                }
                val isEos = bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                try {
                    encoder.releaseOutputBuffer(index, false)
                } catch (e: IllegalStateException) {
                    PLog.w(TAG, "Encoder output buffer release skipped during codec state change: ${e.message}")
                    return false
                }
                if (isEos) {
                    return false
                }
            }
        }
        return true
    }

    private suspend fun queueAudioEndOfStream() {
        repeat(AUDIO_EOS_MAX_ATTEMPTS) {
            val queued = synchronized(audioCodecLock) {
                val encoder = audioEncoder ?: return
                val inputIndex = try {
                    encoder.dequeueInputBuffer(0L)
                } catch (_: IllegalStateException) {
                    return
                }
                if (inputIndex >= 0) {
                    try {
                        val endOfStreamTimeUs = audioEndPresentationTimeUs
                            .takeIf { it != UNSET_TIMESTAMP }
                            ?: SystemClock.elapsedRealtimeNanos() / 1_000L
                        encoder.queueInputBuffer(
                            inputIndex,
                            0,
                            0,
                            endOfStreamTimeUs,
                            MediaCodec.BUFFER_FLAG_END_OF_STREAM
                        )
                    } catch (_: IllegalStateException) {
                    }
                    true
                } else {
                    false
                }
            }
            if (queued) return
            delay(AUDIO_EOS_RETRY_DELAY_MS)
        }
        PLog.w(TAG, "Unable to queue audio EOS because encoder input buffers stayed full")
    }

    private fun signalVideoEndOfInputStream() {
        synchronized(videoCodecLock) {
            try {
                videoEncoder?.signalEndOfInputStream()
            } catch (e: IllegalStateException) {
                asyncVideoEosSeen = true
                PLog.w(TAG, "Video encoder EOS signal skipped during codec state change: ${e.message}")
            }
        }
    }

    private fun writeSample(
        isVideo: Boolean,
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo
    ) {
        if (info.size <= 0 ||
            info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
        ) {
            return
        }
        synchronized(muxerLock) {
            val timelineReady = synchronized(timelineLock) {
                timelineOriginUs != UNSET_TIMESTAMP
            }
            if (!muxerStarted || !timelineReady) {
                val preSec = preRecordBufferSeconds
                if (preSec > 0 && !muxerStarted) {
                    val copied = copyEncodedSample(buffer = buffer, info = info)
                    val targetRing = if (isVideo) preRecordVideoBuffer else preRecordAudioBuffer
                    targetRing.addLast(copied)
                    preRecordBufferedBytes += copied.info.size.toLong()
                    prunePreRecordBufferLocked(preSec * MICROS_PER_SECOND)
                } else {
                    val pending = if (isVideo) pendingVideoSamples else pendingAudioSamples
                    pending += copyEncodedSample(buffer = buffer, info = info)
                }
                return
            }

            flushPendingSamplesLocked()
            val sampleBuffer = buffer.duplicate()
            sampleBuffer.position(info.offset)
            sampleBuffer.limit(info.offset + info.size)
            writeEncodedSampleLocked(
                isVideo = isVideo,
                buffer = sampleBuffer.slice(),
                info = info,
            )
        }
    }

    private fun copyEncodedSample(
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo
    ): EncodedSample {
        val sampleBytes = acquireSampleBuffer(info.size)
        val duplicate = buffer.duplicate()
        duplicate.position(info.offset)
        duplicate.limit(info.offset + info.size)
        duplicate.get(sampleBytes, 0, info.size)
        val copiedInfo = MediaCodec.BufferInfo().apply {
            set(0, info.size, info.presentationTimeUs, info.flags)
        }
        return EncodedSample(
            data = sampleBytes,
            info = copiedInfo,
        )
    }

    private fun normalizeSampleInfo(
        isVideo: Boolean,
        info: MediaCodec.BufferInfo
    ): MediaCodec.BufferInfo? {
        val rawNormalizedTimeUs = synchronized(timelineLock) {
            val originUs = timelineOriginUs
            if (originUs == UNSET_TIMESTAMP || info.presentationTimeUs < originUs) {
                if (!isVideo && originUs != UNSET_TIMESTAMP) {
                    droppedPreOriginAudioSampleCount += 1
                }
                return null
            }
            info.presentationTimeUs - originUs -
                pausedDurationBetweenLocked(originUs, info.presentationTimeUs)
        }
        val normalizedSourceTimeUs = if (isVideo && sessionTimelapseMultiplier > 1) {
            rawNormalizedTimeUs / sessionTimelapseMultiplier.toLong()
        } else {
            rawNormalizedTimeUs
        }
        val lastPresentationTimeUs = if (isVideo) {
            lastMuxedVideoPresentationTimeUs
        } else {
            lastMuxedAudioPresentationTimeUs
        }
        val sanitizedPresentationTimeUs = if (lastPresentationTimeUs == Long.MIN_VALUE) {
            normalizedSourceTimeUs.coerceAtLeast(0L)
        } else {
            normalizedSourceTimeUs.coerceAtLeast(lastPresentationTimeUs + 1L)
        }
        val sanitizedInfo = MediaCodec.BufferInfo().apply {
            set(0, info.size, sanitizedPresentationTimeUs, info.flags)
        }
        if (isVideo) {
            lastMuxedVideoPresentationTimeUs = sanitizedPresentationTimeUs
        } else {
            lastMuxedAudioPresentationTimeUs = sanitizedPresentationTimeUs
        }
        return sanitizedInfo
    }

    private fun pausedDurationBetweenLocked(startTimeUs: Long, endTimeUs: Long): Long {
        if (endTimeUs <= startTimeUs) return 0L
        var pausedDurationUs = 0L
        pauseIntervals.forEach { pause ->
            val overlapStartUs = maxOf(startTimeUs, pause.startTimeUs)
            val overlapEndUs = minOf(endTimeUs, pause.endTimeUs)
            if (overlapEndUs > overlapStartUs) {
                pausedDurationUs += overlapEndUs - overlapStartUs
            }
        }
        val activePauseStartUs = activePauseStartTimeUs
        if (activePauseStartUs != UNSET_TIMESTAMP) {
            val overlapStartUs = maxOf(startTimeUs, activePauseStartUs)
            if (endTimeUs > overlapStartUs) {
                pausedDurationUs += endTimeUs - overlapStartUs
            }
        }
        return pausedDurationUs
    }

    private fun writeEncodedSampleLocked(
        isVideo: Boolean,
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo,
    ) {
        val trackIndex = if (isVideo) videoTrackIndex else audioTrackIndex
        if (trackIndex < 0) return
        val normalizedInfo = normalizeSampleInfo(isVideo = isVideo, info = info) ?: return
        try {
            muxer?.writeSampleData(trackIndex, buffer, normalizedInfo)
            if (isVideo) {
                muxedVideoSampleCount += 1
            } else {
                muxedAudioSampleCount += 1
            }
        } catch (e: Exception) {
            PLog.w(TAG, "Video recorder write sample error", e)
        }
    }

    private fun prunePreRecordBufferLocked(maxDurationUs: Long) {
        val newestUs = preRecordVideoBuffer.lastOrNull()?.info?.presentationTimeUs ?: return
        val cutoffUs = newestUs - maxDurationUs
        while (preRecordVideoBuffer.size > 1 &&
            (preRecordVideoBuffer.first().info.presentationTimeUs < cutoffUs || preRecordBufferedBytes > PRE_RECORD_MAX_BYTES)
        ) {
            val removed = preRecordVideoBuffer.removeFirst()
            preRecordBufferedBytes = (preRecordBufferedBytes - removed.info.size.toLong()).coerceAtLeast(0L)
            recycleSampleBuffer(removed.data)
        }
        // Keep ring aligned on a keyframe boundary for clean MP4 playback.
        while (preRecordVideoBuffer.size > 1 &&
            preRecordVideoBuffer.first().info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME == 0
        ) {
            val removed = preRecordVideoBuffer.removeFirst()
            preRecordBufferedBytes = (preRecordBufferedBytes - removed.info.size.toLong()).coerceAtLeast(0L)
            recycleSampleBuffer(removed.data)
        }
        val firstVideoUs = preRecordVideoBuffer.firstOrNull()?.info?.presentationTimeUs ?: return
        while (preRecordAudioBuffer.isNotEmpty() && preRecordAudioBuffer.first().info.presentationTimeUs < firstVideoUs) {
            val removed = preRecordAudioBuffer.removeFirst()
            preRecordBufferedBytes = (preRecordBufferedBytes - removed.info.size.toLong()).coerceAtLeast(0L)
            recycleSampleBuffer(removed.data)
        }
    }

    private fun flushPendingSamplesLocked() {
        if (!muxerStarted) return
        val timelineReady = synchronized(timelineLock) {
            timelineOriginUs != UNSET_TIMESTAMP
        }
        if (!timelineReady) return

        while (preRecordVideoBuffer.isNotEmpty()) {
            val sample = preRecordVideoBuffer.removeFirst()
            writeEncodedSampleLocked(
                isVideo = true,
                buffer = ByteBuffer.wrap(sample.data, 0, sample.info.size),
                info = sample.info,
            )
            recycleSampleBuffer(sample.data)
        }
        pendingVideoSamples.forEach { sample ->
            writeEncodedSampleLocked(
                isVideo = true,
                buffer = ByteBuffer.wrap(sample.data, 0, sample.info.size),
                info = sample.info,
            )
            recycleSampleBuffer(sample.data)
        }
        pendingVideoSamples.clear()

        while (preRecordAudioBuffer.isNotEmpty()) {
            val sample = preRecordAudioBuffer.removeFirst()
            writeEncodedSampleLocked(
                isVideo = false,
                buffer = ByteBuffer.wrap(sample.data, 0, sample.info.size),
                info = sample.info,
            )
            recycleSampleBuffer(sample.data)
        }
        pendingAudioSamples.forEach { sample ->
            writeEncodedSampleLocked(
                isVideo = false,
                buffer = ByteBuffer.wrap(sample.data, 0, sample.info.size),
                info = sample.info,
            )
            recycleSampleBuffer(sample.data)
        }
        pendingAudioSamples.clear()
        preRecordBufferedBytes = 0L
    }

    private fun writeColorMetadata(localMuxer: MediaMuxer) {
        val profile = if (preparedEncoderColorConfig?.pipeline == VideoEncodedColorPipeline.CUSTOM_LOG) {
            requestedColorConfig.logProfile
        } else {
            VideoLogProfile.OFF
        }
        VideoColorMetadata.writeSample(localMuxer, colorMetadataTrackIndex, profile)
    }

    private fun maybeStartMuxerLocked() {
        if (muxerStarted) return
        val localMuxer = muxer ?: return
        val localVideoFormat = videoFormat ?: return
        val canStartWithAudio = !audioEnabled || audioFormat != null
        if (!canStartWithAudio) return

        videoTrackIndex = localMuxer.addTrack(localVideoFormat)
        if (audioEnabled && audioFormat != null) {
            audioTrackIndex = localMuxer.addTrack(audioFormat!!)
        }
        localMuxer.start()
        writeColorMetadata(localMuxer)
        muxerStarted = true
        flushPendingSamplesLocked()
    }

    private suspend fun finalizeOutput(): Uri? {
        val output = pendingVideoOutput ?: return null
        var muxerStopSucceeded = false
        synchronized(muxerLock) {
            if (!muxerStarted && videoFormat != null) {
                maybeStartMuxerLocked()
                if (!muxerStarted) {
                    if (audioEnabled) {
                        PLog.w(
                            TAG,
                            "Finalizing video without audio track because audio format was never produced " +
                                "(audioFramesRead=$audioFramesRead, pendingAudioSamples=${pendingAudioSamples.size})"
                        )
                    }
                    videoTrackIndex = muxer?.addTrack(videoFormat!!) ?: -1
                    muxer?.let {
                        it.start()
                        writeColorMetadata(it)
                    }
                    muxerStarted = true
                    flushPendingSamplesLocked()
                }
            }

            flushPendingSamplesLocked()
            PLog.i(
                TAG,
                "Finalizing video output: audioEnabled=$audioEnabled, audioTrackIndex=$audioTrackIndex, " +
                    "videoSamples=$muxedVideoSampleCount, audioSamples=$muxedAudioSampleCount, " +
                    "droppedPreOriginAudio=$droppedPreOriginAudioSampleCount, " +
                    "audioHwTsBroken=$audioHardwareTimestampBroken"
            )

            try {
                if (muxerStarted) {
                    muxer?.stop()
                    muxerStopSucceeded = true
                }
            } catch (e: Exception) {
                PLog.w(TAG, "Failed to stop muxer cleanly: ${e.message}")
            } finally {
                try {
                    muxer?.release()
                } catch (_: Exception) {
                }
                muxer = null
            }
        }

        try {
            output.descriptor.close()
        } catch (_: Exception) {
        }

        if (!muxerStopSucceeded) {
            VideoMediaStoreWriter.discardPendingVideo(context, output)
            pendingVideoOutput = null
            return null
        }

        val uri = VideoMediaStoreWriter.publishPendingVideo(context, output)
        if (uri == null) {
            VideoMediaStoreWriter.discardPendingVideo(context, output)
        } else if (sidecarTelemetryEnabled && sidecarBuilder.isNotEmpty()) {
            writeSidecarSrt()
        }
        pendingVideoOutput = null
        return uri
    }

    private fun writeSidecarSrt() {
        runCatching {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(outputDateTakenMs))
            val fileName = "SCAM_${stamp}.srt"
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/x-subrip")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Scam_Video_Metadata")
                }
            }
            val resolver = context.contentResolver
            val srtUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
            resolver.openOutputStream(srtUri)?.use { out ->
                out.write(sidecarBuilder.toString().toByteArray(Charsets.UTF_8))
            }
            PLog.i(TAG, "Saved video telemetry sidecar: $fileName")
        }.onFailure {
            PLog.w(TAG, "Failed to save video telemetry sidecar: ${it.message}")
        }
    }

    private fun formatSrtTime(ms: Long): String {
        val total = ms.coerceAtLeast(0L)
        val hours = total / 3_600_000L
        val minutes = (total % 3_600_000L) / 60_000L
        val seconds = (total % 60_000L) / 1_000L
        val millis = total % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
    }

    private suspend fun releaseCaptureResources() {
        try {
            audioRecord?.stop()
        } catch (_: Exception) {
        }
        videoDrainJob?.cancel()
        audioDrainJob?.cancel()
        audioRecordJob?.cancel()
        videoDrainJob?.join()
        audioDrainJob?.join()
        withTimeoutOrNull(AUDIO_STOP_JOIN_TIMEOUT_MS) {
            audioRecordJob?.join()
        }
        videoDrainJob = null
        audioDrainJob = null
        audioRecordJob = null
        remainingAudioPlans = emptyList()

        withContext(renderDispatcher) {
            try {
                renderer?.release()
            } catch (_: Exception) {
            }
            renderer = null
            inputSurface?.release()
            inputSurface = null
            synchronized(videoCodecLock) {
                try {
                    videoEncoder?.stop()
                } catch (_: Exception) {
                }
                try {
                    videoEncoder?.release()
                } catch (_: Exception) {
                }
                videoEncoder = null
            }
            GyroRollingShutterTracker.stop()
            asyncCodecThread?.quitSafely()
            asyncCodecThread = null
            asyncCodecHandler = null
            usingAsyncVideoEncoder = false
        }

        try {
            audioRecord?.stop()
        } catch (_: Exception) {
        }
        try {
            audioRecord?.release()
        } catch (_: Exception) {
        }
        audioRecord = null

        synchronized(audioCodecLock) {
            try {
                audioEncoder?.stop()
            } catch (_: Exception) {
            }
            try {
                audioEncoder?.release()
            } catch (_: Exception) {
            }
            audioEncoder = null
        }
    }

    private suspend fun cleanup() {
        releaseCaptureResources()

        resetMuxerState()
        finishCallback = null
        pendingVideoOutput?.let { output ->
            try {
                output.descriptor.close()
            } catch (_: Exception) {
            }
            VideoMediaStoreWriter.discardPendingVideo(context, output)
        }
        pendingVideoOutput = null
        isRecording = false
        stopRequested = false
        recordingStartWallMs = 0L
        pendingClipMarkers.clear()
        _liveTelemetry.update {
            it.copy(
                isRecording = false,
                thermalWarning = false,
                asyncEncoderActive = false,
            )
        }
    }

    private fun resetMuxerState() {
        synchronized(muxerLock) {
            pendingVideoSamples = mutableListOf()
            pendingAudioSamples = mutableListOf()
            preRecordVideoBuffer.clear()
            preRecordAudioBuffer.clear()
            preRecordBufferedBytes = 0L
            asyncVideoSampleQueue.clear()
            pendingAsyncVideoFormat = null
            asyncVideoEosSeen = false
            videoTrackIndex = -1
            audioTrackIndex = -1
            colorMetadataTrackIndex = -1
            muxerStarted = false
            videoFormat = null
            audioFormat = null
            audioFramesRead = 0L
            audioFallbackStartTimeNs = UNSET_TIMESTAMP
            audioHardwareTimestampBroken = false
            firstAudioCaptureTimeUs = UNSET_TIMESTAMP
            lastQueuedAudioPresentationTimeUs = UNSET_TIMESTAMP
            audioEndPresentationTimeUs = UNSET_TIMESTAMP
            activeAudioConfig = monoAudioConfig()
            remainingAudioPlans = emptyList()
            lastMuxedVideoPresentationTimeUs = Long.MIN_VALUE
            lastMuxedAudioPresentationTimeUs = Long.MIN_VALUE
            muxedVideoSampleCount = 0
            muxedAudioSampleCount = 0
            droppedPreOriginAudioSampleCount = 0
        }
        synchronized(timelineLock) {
            cameraTimestampCalibrated = false
            cameraTimestampToBoottimeOffsetNs = 0L
            timelineOriginUs = UNSET_TIMESTAMP
            pauseIntervals = mutableListOf()
            activePauseStartTimeUs = UNSET_TIMESTAMP
        }
        synchronized(realtimeFrameLock) {
            pendingYuvFrames.forEach { it.close() }
            pendingYuvFrames.clear()
            pendingRealtimeFrameCount = 0
            pendingSnapshot = null
            renderLoopRunning = false
        }
    }

    private fun cleanupPreparedStart() {
        runBlocking(renderDispatcher) {
            try {
                renderer?.release()
            } catch (_: Exception) {
            }
        }
        renderer = null
        try {
            inputSurface?.release()
        } catch (_: Exception) {
        }
        inputSurface = null
        try {
            videoEncoder?.stop()
        } catch (_: Exception) {
        }
        try {
            videoEncoder?.release()
        } catch (_: Exception) {
        }
        videoEncoder = null
        preparedEncoderColorConfig = null
        try {
            audioRecord?.stop()
        } catch (_: Exception) {
        }
        try {
            audioRecord?.release()
        } catch (_: Exception) {
        }
        audioRecord = null
        try {
            audioEncoder?.stop()
        } catch (_: Exception) {
        }
        try {
            audioEncoder?.release()
        } catch (_: Exception) {
        }
        audioEncoder = null
        pendingVideoOutput?.let { output ->
            try {
                output.descriptor.close()
            } catch (_: Exception) {
            }
            VideoMediaStoreWriter.discardPendingVideo(context, output)
        }
        pendingVideoOutput = null
        try {
            muxer?.release()
        } catch (_: Exception) {
        }
        muxer = null
        isRecording = false
        stopRequested = false
        recordingStartWallMs = 0L
        recordingStartElapsedMs = 0L
        pendingClipMarkers.clear()
        asyncCodecThread?.quitSafely()
        asyncCodecThread = null
        asyncCodecHandler = null
        usingAsyncVideoEncoder = false
        resetMuxerState()
    }

    fun release() {
        if (isRecording || renderer != null || videoEncoder != null || audioEncoder != null) {
            stopRequested = true
            runBlocking {
                cleanup()
            }
        }
        scope.cancel()
        renderDispatcher.close()
    }
}

private fun Int.align16(): Int {
    return (this / 16 * 16).coerceAtLeast(16)
}

private fun normalizeOrientationHint(degrees: Int): Int {
    val normalized = ((degrees % 360) + 360) % 360
    return (normalized / 90) * 90
}
