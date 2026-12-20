package com.hinnka.mycamera.camera

import android.content.Context
import org.json.JSONObject

/**
 * Per-lens gray-card WB/tint/black-level calibration offset store keyed by physical cameraId,
 * ensuring consistent neutral colorimetry across Ultra-Wide, Main, Telephoto, and Selfie lenses.
 */
object PerLensCalibrationStore {
    private const val PREFS_NAME = "scam_per_lens_cal"

    data class LensCalibration(
        val cameraId: String,
        val tempOffset: Float = 0f,
        val tintOffset: Float = 0f,
        val blackOffset: Float = 0f,
        val calibratedAtMs: Long = 0L,
    ) {
        val isCalibrated: Boolean get() = calibratedAtMs > 0L
    }

    fun load(context: Context, cameraId: String): LensCalibration {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(cameraId, null) ?: return LensCalibration(cameraId)
        return runCatching {
            val obj = JSONObject(raw)
            LensCalibration(
                cameraId = cameraId,
                tempOffset = obj.optDouble("temp", 0.0).toFloat(),
                tintOffset = obj.optDouble("tint", 0.0).toFloat(),
                blackOffset = obj.optDouble("black", 0.0).toFloat(),
                calibratedAtMs = obj.optLong("ts", 0L),
            )
        }.getOrElse { LensCalibration(cameraId) }
    }

    fun saveGrayCardCalibration(
        context: Context,
        cameraId: String,
        tempOffset: Float,
        tintOffset: Float,
        blackOffset: Float = 0f,
    ): LensCalibration {
        val cal = LensCalibration(
            cameraId = cameraId,
            tempOffset = tempOffset.coerceIn(-0.5f, 0.5f),
            tintOffset = tintOffset.coerceIn(-0.5f, 0.5f),
            blackOffset = blackOffset.coerceIn(-0.05f, 0.05f),
            calibratedAtMs = System.currentTimeMillis(),
        )
        val obj = JSONObject().apply {
            put("temp", cal.tempOffset.toDouble())
            put("tint", cal.tintOffset.toDouble())
            put("black", cal.blackOffset.toDouble())
            put("ts", cal.calibratedAtMs)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(cameraId, obj.toString())
            .apply()
        return cal
    }

    fun reset(context: Context, cameraId: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(cameraId)
            .apply()
    }
}
