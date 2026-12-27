package com.hinnka.mycamera.camera

import android.graphics.Bitmap
import com.hinnka.mycamera.model.MultipleExposureBlend
import com.hinnka.mycamera.preview.FocusPeakingAndIreProcessor

/**
 * Stateful in-camera Multiple Exposure session that blends 2/3/5/9 sequential frames using
 * [FocusPeakingAndIreProcessor.blendMultipleExposure] and tracks ghost-preview state.
 */
class MultipleExposureSession(
    val targetFrames: Int,
    val blendMode: MultipleExposureBlend,
) {
    var capturedFrames: Int = 0
        private set

    var composite: Bitmap? = null
        private set

    val isComplete: Boolean get() = capturedFrames >= targetFrames

    /**
     * Adds the next exposure [frame]. Returns the updated composite bitmap.
     * Takes ownership of recycling previous intermediate composites when replaced.
     */
    @Synchronized
    fun addFrame(frame: Bitmap): Bitmap {
        val current = composite
        if (frame.isRecycled) return current ?: frame
        val next = if (current == null || current.isRecycled) {
            frame.copy(Bitmap.Config.ARGB_8888, false) ?: frame
        } else {
            val weight = 1f / (capturedFrames + 1).toFloat()
            val blended = FocusPeakingAndIreProcessor.blendMultipleExposure(
                base = current,
                over = frame,
                blend = blendMode,
                weight = weight,
            )
            if (blended !== current) current.recycle()
            blended
        }
        composite = next
        capturedFrames += 1
        return next
    }

    /** Returns the final composite and resets session without recycling the returned bitmap. */
    @Synchronized
    fun finishAndDetach(): Bitmap? {
        val out = composite
        composite = null
        capturedFrames = 0
        return out
    }

    @Synchronized
    fun reset() {
        composite?.let { if (!it.isRecycled) it.recycle() }
        composite = null
        capturedFrames = 0
    }
}
