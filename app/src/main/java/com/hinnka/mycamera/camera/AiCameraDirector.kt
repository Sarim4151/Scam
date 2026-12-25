package com.hinnka.mycamera.camera

import android.graphics.Bitmap
import android.graphics.RectF
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class AddMePhase(val label: String) {
    IDLE("Off"),
    ALIGN_SECOND_SHOT("Align Ghost & Shoot"),
    MERGING("Merging Add Me…"),
}

data class AddMeState(
    val phase: AddMePhase = AddMePhase.IDLE,
    val ghostBitmap: Bitmap? = null,
    val ghostOpacity: Float = 0.42f,
    val lastMergedUri: String? = null,
)

data class FramingAdvice(
    val hint: String = "",
    val suggestedZoom: Float = 1.0f,
    val suggestedFocalMm: Int = 24,
    val score: Int = 0,
)

data class TrackedSubject(
    val trackId: Int = 0,
    val rect: RectF = RectF(),
    val missedFrames: Int = 0,
    val locked: Boolean = false,
)

data class AiDirectorState(
    val directorEnabled: Boolean = false,
    val trackingEnabled: Boolean = false,
    val ghostEnabled: Boolean = false,
    val ghostOpacity: Float = 0.35f,
    val addMe: AddMeState = AddMeState(),
    val advice: FramingAdvice = FramingAdvice(),
    val tracked: TrackedSubject? = null,
    val autoTagLabel: String? = null,
)

/**
 * Coordinates the lightweight AI Camera Director suite:
 * - Pixel-style "Add Me" dual-shot merger state + ghost overlay
 * - Live Pose & Framing Director hints (from subject bounds & centroid)
 * - Smart Focal-Length Auto-Zoom recommendation
 * - ByteTrack-lite single-target IoU tracker with short occlusion persistence
 */
object AiDirectorStore {
    private val _state = MutableStateFlow(AiDirectorState())
    val state: StateFlow<AiDirectorState> = _state.asStateFlow()

    private var nextTrackId = 1

    fun update(transform: (AiDirectorState) -> AiDirectorState) {
        _state.value = transform(_state.value)
    }

    fun clearAddMe() {
        val prevGhost = _state.value.addMe.ghostBitmap
        _state.value = _state.value.copy(
            addMe = AddMeState(lastMergedUri = _state.value.addMe.lastMergedUri),
        )
        if (prevGhost != null && !prevGhost.isRecycled) {
            prevGhost.recycle()
        }
    }

    fun toggleDirector(): Boolean {
        val next = !_state.value.directorEnabled
        _state.value = _state.value.copy(directorEnabled = next)
        return next
    }

    fun toggleTracking(): Boolean {
        val next = !_state.value.trackingEnabled
        _state.value = _state.value.copy(
            trackingEnabled = next,
            tracked = if (!next) null else _state.value.tracked,
        )
        return next
    }

    /** Evaluates crisp 1-line framing guidance + ideal focal length from normalized subject bounds. */
    fun evaluateFraming(bounds: RectF?, cx: Float, cy: Float): FramingAdvice {
        if (bounds == null || bounds.isEmpty) {
            return FramingAdvice(
                hint = "Frame subject inside grid",
                suggestedZoom = 1.0f,
                suggestedFocalMm = 24,
                score = 50,
            )
        }
        val fillH = bounds.height().coerceIn(0.01f, 1f)
        val fillW = bounds.width().coerceIn(0.01f, 1f)
        val fillMax = max(fillH, fillW)

        val (zoom, focal) = when {
            fillMax < 0.28f -> 2.08f to 50
            fillMax < 0.42f -> 1.46f to 35
            fillMax > 0.78f -> 1.0f to 24
            else -> 1.17f to 28
        }

        val hint = when {
            bounds.top < 0.06f -> "Step back / lower angle for headroom"
            fillMax < 0.24f -> "Move closer or tap Auto Frame (${focal}mm)"
            fillMax > 0.82f -> "Step back 1 step for breathing room"
            cx < 0.24f -> "Pan slightly left to balance frame"
            cx > 0.76f -> "Pan slightly right to balance frame"
            abs(cx - 0.33f) < 0.09f || abs(cx - 0.67f) < 0.09f -> "Great thirds framing — shoot!"
            abs(cy - 0.36f) < 0.09f -> "Strong portrait balance — shoot!"
            else -> "Aim subject onto a thirds line"
        }

        val thirdDist = min(abs(cx - 0.333f), abs(cx - 0.667f))
        val horizScore = ((1f - (thirdDist / 0.35f).coerceIn(0f, 1f)) * 45f).toInt()
        val fillScore = if (fillMax in 0.32f..0.72f) 40 else 22
        val headroomScore = if (bounds.top >= 0.06f) 15 else 5
        val score = (horizScore + fillScore + headroomScore).coerceIn(10, 100)

        return FramingAdvice(
            hint = hint,
            suggestedZoom = zoom,
            suggestedFocalMm = focal,
            score = score,
        )
    }

    /** Updates ByteTrack-lite target lock from detected boxes; tolerates up to 6 missed frames. */
    fun updateTrack(candidate: RectF?) {
        val cur = _state.value.tracked
        if (!_state.value.trackingEnabled) return
        if (candidate == null || candidate.isEmpty) {
            if (cur != null) {
                val missed = cur.missedFrames + 1
                _state.value = _state.value.copy(
                    tracked = if (missed > 6) null else cur.copy(missedFrames = missed),
                )
            }
            return
        }
        if (cur == null) {
            _state.value = _state.value.copy(
                tracked = TrackedSubject(
                    trackId = nextTrackId++,
                    rect = RectF(candidate),
                    missedFrames = 0,
                    locked = true,
                ),
            )
            return
        }
        val overlap = iou(cur.rect, candidate)
        val dist = hypot(
            (cur.rect.centerX() - candidate.centerX()).toDouble(),
            (cur.rect.centerY() - candidate.centerY()).toDouble(),
        ).toFloat()
        if (overlap >= 0.12f || dist <= 0.28f) {
            // Smooth exponential update for rock-steady viewfinder box
            val a = 0.45f
            val smoothed = RectF(
                cur.rect.left + (candidate.left - cur.rect.left) * a,
                cur.rect.top + (candidate.top - cur.rect.top) * a,
                cur.rect.right + (candidate.right - cur.rect.right) * a,
                cur.rect.bottom + (candidate.bottom - cur.rect.bottom) * a,
            )
            _state.value = _state.value.copy(
                tracked = cur.copy(rect = smoothed, missedFrames = 0, locked = true),
            )
        } else {
            val missed = cur.missedFrames + 1
            _state.value = _state.value.copy(
                tracked = if (missed > 6) {
                    TrackedSubject(trackId = nextTrackId++, rect = RectF(candidate), missedFrames = 0, locked = true)
                } else {
                    cur.copy(missedFrames = missed)
                },
            )
        }
    }

    private fun iou(a: RectF, b: RectF): Float {
        val left = max(a.left, b.left)
        val top = max(a.top, b.top)
        val right = min(a.right, b.right)
        val bottom = min(a.bottom, b.bottom)
        val interW = (right - left).coerceAtLeast(0f)
        val interH = (bottom - top).coerceAtLeast(0f)
        val inter = interW * interH
        val union = (a.width() * a.height() + b.width() * b.height() - inter).coerceAtLeast(1e-6f)
        return (inter / union).coerceIn(0f, 1f)
    }
}
