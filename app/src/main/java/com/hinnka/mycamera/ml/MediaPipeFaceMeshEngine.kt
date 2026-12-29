package com.hinnka.mycamera.ml

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.hinnka.mycamera.utils.PLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Optional on-demand MediaPipe 478-landmark 3D Face Mesh engine.
 * Runs non-invasively in RunningMode.IMAGE alongside Camera2 RAW/GL, any scene/object detector
 * (EfficientDet), any live segmentation model (Selfie Multiclass / DeepLab V3 / ML Kit), and any
 * depth model (SharedDepthEstimator). Never hijacks the camera session.
 */
object MediaPipeFaceMeshEngine {
    private const val TAG = "MediaPipeFaceMesh"
    const val MODEL_ID = "mediapipe_face_landmarker"
    private const val MIN_INTERVAL_MS = 110L

    data class FaceMeshFrame(
        /** Each face is a packed FloatArray of normalized (x, y) pairs: [x0, y0, x1, y1, ...]. */
        val faces: List<FloatArray> = emptyList(),
        val timestampMs: Long = 0L,
    )

    private val _state = MutableStateFlow(FaceMeshFrame())
    val state: StateFlow<FaceMeshFrame> = _state.asStateFlow()

    private val lock = Any()
    private val busy = AtomicBoolean(false)
    @Volatile
    private var lastRunMs = 0L
    private var landmarker: FaceLandmarker? = null
    private var loadedModelPath: String? = null
    private var failedModelPath: String? = null

    val tesselationEdges: IntArray by lazy {
        runCatching {
            val conns = FaceLandmarker.FACE_LANDMARKS_TESSELATION
            val out = IntArray(conns.size * 2)
            var i = 0
            for (c in conns) {
                out[i++] = c.start()
                out[i++] = c.end()
            }
            out
        }.getOrElse { IntArray(0) }
    }

    val contourEdges: IntArray by lazy {
        runCatching {
            val all = buildList {
                addAll(FaceLandmarker.FACE_LANDMARKS_FACE_OVAL)
                addAll(FaceLandmarker.FACE_LANDMARKS_LEFT_EYE)
                addAll(FaceLandmarker.FACE_LANDMARKS_RIGHT_EYE)
                addAll(FaceLandmarker.FACE_LANDMARKS_LIPS)
            }
            val out = IntArray(all.size * 2)
            var i = 0
            for (c in all) {
                out[i++] = c.start()
                out[i++] = c.end()
            }
            out
        }.getOrElse { IntArray(0) }
    }

    fun installedModelFile(context: Context): File? {
        val dir = File(context.filesDir, "ml_detection_models").apply { mkdirs() }
        val taskFile = File(dir, "$MODEL_ID.task")
        if (taskFile.exists() && taskFile.length() > 1024L) return taskFile
        val tfliteFallback = File(dir, "$MODEL_ID.tflite")
        if (tfliteFallback.exists() && tfliteFallback.length() > 1024L) return tfliteFallback
        // Auto-stage bundled offline assets/face_landmarker.task atomically.
        synchronized(lock) {
            if (taskFile.exists() && taskFile.length() > 1024L) return taskFile
            runCatching {
                val tmp = File(dir, "$MODEL_ID.task.tmp")
                context.assets.open("face_landmarker.task").use { inp ->
                    tmp.outputStream().use { out -> inp.copyTo(out) }
                }
                if (!tmp.renameTo(taskFile)) {
                    tmp.copyTo(taskFile, overwrite = true)
                    tmp.delete()
                }
            }
            if (taskFile.exists() && taskFile.length() > 1024L) return taskFile
        }
        return null
    }

    fun isModelAvailable(context: Context): Boolean = installedModelFile(context) != null

    fun processPreviewFrame(context: Context, bitmap: Bitmap, mirrorHorizontal: Boolean = false) {
        if (bitmap.isRecycled) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastRunMs < MIN_INTERVAL_MS) return
        val file = installedModelFile(context) ?: run {
            if (_state.value.faces.isNotEmpty()) _state.value = FaceMeshFrame()
            return
        }
        if (!busy.compareAndSet(false, true)) return
        lastRunMs = now
        var swCopy: Bitmap? = null
        try {
            val safeBitmap = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
                bitmap.copy(Bitmap.Config.ARGB_8888, false)?.also { swCopy = it } ?: return
            } else bitmap
            val result = synchronized(lock) {
                val detector = ensureLandmarker(context.applicationContext, file) ?: return
                val mpImage = BitmapImageBuilder(safeBitmap).build()
                detector.detect(mpImage)
            }
            val landmarksList = result?.faceLandmarks().orEmpty()
            if (landmarksList.isEmpty()) {
                if (_state.value.faces.isNotEmpty()) _state.value = FaceMeshFrame(timestampMs = now)
                return
            }
            val packed = landmarksList.map { lm ->
                val arr = FloatArray(lm.size * 2)
                for (i in lm.indices) {
                    val x = lm[i].x().coerceIn(0f, 1f)
                    val y = lm[i].y().coerceIn(0f, 1f)
                    arr[i * 2] = if (mirrorHorizontal) (1f - x) else x
                    arr[i * 2 + 1] = y
                }
                arr
            }
            _state.value = FaceMeshFrame(faces = packed, timestampMs = now)
        } catch (err: Throwable) {
            PLog.w(TAG, "FaceLandmarker skipped frame: ${err.message}")
        } finally {
            swCopy?.let { if (!it.isRecycled) it.recycle() }
            busy.set(false)
        }
    }

    fun clear() {
        if (_state.value.faces.isNotEmpty()) {
            _state.value = FaceMeshFrame()
        }
    }

    fun invalidate() = synchronized(lock) {
        runCatching { landmarker?.close() }
        landmarker = null
        loadedModelPath = null
        failedModelPath = null
        _state.value = FaceMeshFrame()
    }

    private fun ensureLandmarker(context: Context, modelFile: File): FaceLandmarker? = synchronized(lock) {
        val path = modelFile.absolutePath
        if (landmarker != null && loadedModelPath == path) return landmarker
        if (failedModelPath == path) return null
        runCatching { landmarker?.close() }
        landmarker = null
        loadedModelPath = null
        return runCatching {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(path)
                .setDelegate(Delegate.CPU)
                .build()
            val options = FaceLandmarker.FaceLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.IMAGE)
                .setNumFaces(2)
                .setMinFaceDetectionConfidence(0.45f)
                .setMinFacePresenceConfidence(0.45f)
                .setMinTrackingConfidence(0.45f)
                .build()
            FaceLandmarker.createFromOptions(context.applicationContext, options).also {
                landmarker = it
                loadedModelPath = path
            }
        }.onFailure { err ->
            PLog.w(TAG, "Failed to init MediaPipe FaceLandmarker: ${err.message}")
            failedModelPath = path
        }.getOrNull()
    }
}
