package com.hinnka.mycamera.ml

import android.content.Context
import android.graphics.Bitmap
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.ByteBufferExtractor
import com.google.mediapipe.tasks.components.containers.NormalizedKeypoint
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizer
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.interactivesegmenter.InteractiveSegmenter
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.hinnka.mycamera.utils.PLog
import java.io.File

/**
 * Dedicated on-demand runner for MediaPipe `.task` vision bundles downloaded via [ModelCatalog]:
 * - `mediapipe_hand_landmarker` (21 3D hand landmarks per hand)
 * - `mediapipe_pose_landmarker_full` (33 3D full-body pose landmarks)
 * - `mediapipe_gesture_recognizer` (palm / peace / thumbs-up gesture shutter)
 * - `mediapipe_magic_touch` (interactive tap-to-mask object segmentation)
 *
 * All runners operate strictly in `RunningMode.IMAGE` so they never hijack the Camera2 RAW/GL
 * preview session. Models are loaded lazily on first use and cleanly released on delete/clear.
 */
object MediaPipeTasksRunner {
    private const val TAG = "MediaPipeTasksRunner"
    const val ID_HAND_LANDMARKER = "mediapipe_hand_landmarker"
    const val ID_POSE_LANDMARKER = "mediapipe_pose_landmarker_full"
    const val ID_GESTURE_RECOGNIZER = "mediapipe_gesture_recognizer"
    const val ID_MAGIC_TOUCH = "mediapipe_magic_touch"

    private val lock = Any()
    private var handLandmarker: HandLandmarker? = null
    private var poseLandmarker: PoseLandmarker? = null
    private var gestureRecognizer: GestureRecognizer? = null
    private var interactiveSegmenter: InteractiveSegmenter? = null

    data class GestureDetection(val name: String, val score: Float)

    private fun resolveTaskFile(context: Context, modelId: String): File? {
        val dir = File(context.applicationContext.filesDir, "ml_detection_models")
        val task = File(dir, "$modelId.task")
        if (task.exists() && task.length() > 1024L) return task
        val fallback = File(dir, "$modelId.tflite")
        return fallback.takeIf { it.exists() && it.length() > 1024L }
    }

    fun isModelAvailable(context: Context, modelId: String): Boolean =
        resolveTaskFile(context, modelId) != null

    /** Returns packed normalized `(x, y)` arrays (`[x0, y0, ...]`) for each detected hand (21 pts). */
    fun detectHands(context: Context, bitmap: Bitmap, mirrorHorizontal: Boolean = false): List<FloatArray> {
        if (bitmap.isRecycled) return emptyList()
        val file = resolveTaskFile(context, ID_HAND_LANDMARKER) ?: return emptyList()
        return runCatching {
            val result = synchronized(lock) {
                val runner = handLandmarker ?: HandLandmarker.createFromOptions(
                    context.applicationContext,
                    HandLandmarker.HandLandmarkerOptions.builder()
                        .setBaseOptions(
                            BaseOptions.builder()
                                .setModelAssetPath(file.absolutePath)
                                .setDelegate(Delegate.CPU)
                                .build(),
                        )
                        .setRunningMode(RunningMode.IMAGE)
                        .setNumHands(2)
                        .build(),
                ).also { handLandmarker = it }
                runner.detect(BitmapImageBuilder(bitmap).build())
            }
            result?.landmarks().orEmpty().map { lm ->
                FloatArray(lm.size * 2).also { out ->
                    for (i in lm.indices) {
                        val x = lm[i].x().coerceIn(0f, 1f)
                        out[i * 2] = if (mirrorHorizontal) 1f - x else x
                        out[i * 2 + 1] = lm[i].y().coerceIn(0f, 1f)
                    }
                }
            }
        }.onFailure { err ->
            PLog.w(TAG, "detectHands failed: ${err.message}")
        }.getOrDefault(emptyList())
    }

    /** Returns packed normalized `(x, y)` arrays (`[x0, y0, ...]`) for each detected body (33 pts). */
    fun detectPose(context: Context, bitmap: Bitmap, mirrorHorizontal: Boolean = false): List<FloatArray> {
        if (bitmap.isRecycled) return emptyList()
        val file = resolveTaskFile(context, ID_POSE_LANDMARKER) ?: return emptyList()
        return runCatching {
            val result = synchronized(lock) {
                val runner = poseLandmarker ?: PoseLandmarker.createFromOptions(
                    context.applicationContext,
                    PoseLandmarker.PoseLandmarkerOptions.builder()
                        .setBaseOptions(
                            BaseOptions.builder()
                                .setModelAssetPath(file.absolutePath)
                                .setDelegate(Delegate.CPU)
                                .build(),
                        )
                        .setRunningMode(RunningMode.IMAGE)
                        .setNumPoses(1)
                        .build(),
                ).also { poseLandmarker = it }
                runner.detect(BitmapImageBuilder(bitmap).build())
            }
            result?.landmarks().orEmpty().map { lm ->
                FloatArray(lm.size * 2).also { out ->
                    for (i in lm.indices) {
                        val x = lm[i].x().coerceIn(0f, 1f)
                        out[i * 2] = if (mirrorHorizontal) 1f - x else x
                        out[i * 2 + 1] = lm[i].y().coerceIn(0f, 1f)
                    }
                }
            }
        }.onFailure { err ->
            PLog.w(TAG, "detectPose failed: ${err.message}")
        }.getOrDefault(emptyList())
    }

    /** Returns top recognized hand gesture (e.g. `Open_Palm`, `Victory`, `Thumb_Up`). */
    fun recognizeGesture(context: Context, bitmap: Bitmap): GestureDetection? {
        if (bitmap.isRecycled) return null
        val file = resolveTaskFile(context, ID_GESTURE_RECOGNIZER) ?: return null
        return runCatching {
            val result = synchronized(lock) {
                val runner = gestureRecognizer ?: GestureRecognizer.createFromOptions(
                    context.applicationContext,
                    GestureRecognizer.GestureRecognizerOptions.builder()
                        .setBaseOptions(
                            BaseOptions.builder()
                                .setModelAssetPath(file.absolutePath)
                                .setDelegate(Delegate.CPU)
                                .build(),
                        )
                        .setRunningMode(RunningMode.IMAGE)
                        .setNumHands(1)
                        .build(),
                ).also { gestureRecognizer = it }
                runner.recognize(BitmapImageBuilder(bitmap).build())
            }
            val top = result?.gestures()?.firstOrNull()?.firstOrNull() ?: return@runCatching null
            val name = top.categoryName().orEmpty()
            if (name.isBlank() || name.equals("None", ignoreCase = true)) null
            else GestureDetection(name = name, score = top.score())
        }.onFailure { err ->
            PLog.w(TAG, "recognizeGesture failed: ${err.message}")
        }.getOrNull()
    }

    /** Interactive tap-to-mask: isolates the exact object at normalized `(tapX, tapY)`. */
    fun segmentAtPoint(
        context: Context,
        bitmap: Bitmap,
        tapX: Float,
        tapY: Float,
    ): SegmentationMaskResult? {
        if (bitmap.isRecycled) return null
        val file = resolveTaskFile(context, ID_MAGIC_TOUCH) ?: return null
        return runCatching {
            val roi = InteractiveSegmenter.RegionOfInterest.create(
                NormalizedKeypoint.create(tapX.coerceIn(0f, 1f), tapY.coerceIn(0f, 1f)),
            )
            val result = synchronized(lock) {
                val runner = interactiveSegmenter ?: InteractiveSegmenter.createFromOptions(
                    context.applicationContext,
                    InteractiveSegmenter.InteractiveSegmenterOptions.builder()
                        .setBaseOptions(
                            BaseOptions.builder()
                                .setModelAssetPath(file.absolutePath)
                                .setDelegate(Delegate.CPU)
                                .build(),
                        )
                        .setOutputCategoryMask(false)
                        .setOutputConfidenceMasks(true)
                        .build(),
                ).also { interactiveSegmenter = it }
                runner.segment(BitmapImageBuilder(bitmap).build(), roi)
            }
            val confMasksOpt = result?.confidenceMasks() ?: return@runCatching null
            if (!confMasksOpt.isPresent) return@runCatching null
            val maskImg = confMasksOpt.get().firstOrNull() ?: return@runCatching null
            val w = maskImg.width
            val h = maskImg.height
            val total = w * h
            val buf = ByteBufferExtractor.extract(maskImg).asFloatBuffer()
            buf.rewind()
            val out = FloatArray(total)
            var fg = 0
            for (i in 0 until total) {
                val v = if (buf.hasRemaining()) buf.get().coerceIn(0f, 1f) else 0f
                out[i] = v
                if (v > 0.5f) fg++
            }
            SegmentationMaskResult(
                mask = out,
                width = w,
                height = h,
                foregroundCoverage = fg.toFloat() / total.coerceAtLeast(1),
            )
        }.onFailure { err ->
            PLog.w(TAG, "segmentAtPoint failed: ${err.message}")
        }.getOrNull()
    }

    fun invalidate(modelId: String) = synchronized(lock) {
        when (modelId) {
            ID_HAND_LANDMARKER -> {
                runCatching { handLandmarker?.close() }
                handLandmarker = null
            }
            ID_POSE_LANDMARKER -> {
                runCatching { poseLandmarker?.close() }
                poseLandmarker = null
            }
            ID_GESTURE_RECOGNIZER -> {
                runCatching { gestureRecognizer?.close() }
                gestureRecognizer = null
            }
            ID_MAGIC_TOUCH -> {
                runCatching { interactiveSegmenter?.close() }
                interactiveSegmenter = null
            }
        }
    }

    fun closeAll() = synchronized(lock) {
        runCatching { handLandmarker?.close() }; handLandmarker = null
        runCatching { poseLandmarker?.close() }; poseLandmarker = null
        runCatching { gestureRecognizer?.close() }; gestureRecognizer = null
        runCatching { interactiveSegmenter?.close() }; interactiveSegmenter = null
    }
}
