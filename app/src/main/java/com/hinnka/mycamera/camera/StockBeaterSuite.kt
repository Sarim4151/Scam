package com.hinnka.mycamera.camera

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock
import com.hinnka.mycamera.video.ThermalPostProcessGuard

/**
 * Universal computational-photography & hardware-continuity suite:
 * - Multi-frame HDR+ / ETTR highlight-protection bias
 * - Per-lens HQ distortion & chromatic-aberration policy
 * - Face-priority exposure & skin-tone lock helper
 * - Thermal + Battery adaptive capture/AI throttle guard
 * - Quick lens-switch color/WB continuity snapshot
 */
object StockBeaterSuite {
    const val LOW_BATTERY_THRESHOLD_PERCENT = 15

    /** #2 ETTR highlight protection bias (EV steps, negative = protect highlights). */
    fun computeEttrBiasEv(highlightClipRatio: Float, sceneContrast: Float = 0.5f): Int {
        if (!highlightClipRatio.isFinite() || highlightClipRatio < 0.03f) return 0
        return when {
            highlightClipRatio >= 0.14f || sceneContrast >= 0.85f -> -3
            highlightClipRatio >= 0.08f -> -2
            else -> -1
        }
    }

    /** #3 True when ultrawide (`< 1.0x`) or zoomed (`>= 2.0x`) benefit most from HQ distortion/CA correction. */
    fun shouldForceHqLensCorrection(zoomRatio: Float): Boolean =
        zoomRatio.isFinite() && (zoomRatio < 0.99f || zoomRatio >= 2.0f)

    /** #6 Computes a gentle positive EV bias for backlit faces so skin tones stay natural. */
    fun computeFacePriorityBiasEv(faceCount: Int, backlitRatio: Float): Int {
        if (faceCount <= 0 || !backlitRatio.isFinite() || backlitRatio < 0.25f) return 0
        return if (backlitRatio >= 0.55f) 2 else 1
    }

    /** #7 Reads current battery percentage safely (returns 100 if unavailable). */
    fun readBatteryPercent(context: Context): Int = runCatching {
        val intent = context.applicationContext.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
        ) ?: return@runCatching 100
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) 100 else ((level * 100f) / scale.toFloat()).toInt().coerceIn(0, 100)
    }.getOrDefault(100)

    /** #7 True when device is thermally warm or battery is under 15% — skip heavy AI SR to keep frame rate silky. */
    fun shouldThrottleHeavyAi(context: Context): Boolean {
        val thermalHot = ThermalPostProcessGuard.update(context)
        val lowBattery = readBatteryPercent(context) < LOW_BATTERY_THRESHOLD_PERCENT
        return thermalHot || lowBattery
    }

    /** #7 Scales requested burst frame count gracefully when thermally warm or on low battery. */
    fun adaptiveBurstBudget(context: Context, requestedFrames: Int): Int {
        val base = requestedFrames.coerceAtLeast(1)
        if (base == 1) return 1
        return when {
            ThermalPostProcessGuard.update(context) -> (base / 2).coerceIn(1, base)
            readBatteryPercent(context) < LOW_BATTERY_THRESHOLD_PERCENT -> (base * 2 / 3).coerceIn(1, base)
            else -> base
        }
    }

    /** #9 Quick lens-switch color/exposure continuity snapshot. */
    data class LensContinuitySnapshot(
        val exposureCompensation: Int,
        val awbLocked: Boolean,
        val savedAtMs: Long,
    )

    private val lastLensSnapshot = java.util.concurrent.atomic.AtomicReference<LensContinuitySnapshot?>(null)

    fun recordBeforeLensSwitch(exposureCompensation: Int, awbLocked: Boolean) {
        lastLensSnapshot.set(
            LensContinuitySnapshot(
                exposureCompensation = exposureCompensation,
                awbLocked = awbLocked,
                savedAtMs = SystemClock.elapsedRealtime(),
            )
        )
    }

    fun consumeLensSnapshotIfFresh(maxAgeMs: Long = 4_000L): LensContinuitySnapshot? {
        val snap = lastLensSnapshot.getAndSet(null) ?: return null
        val age = SystemClock.elapsedRealtime() - snap.savedAtMs
        return if (age in 0L..maxAgeMs) snap else null
    }
}
