package com.hinnka.mycamera.ui.camera

import android.hardware.camera2.CameraMetadata
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.hinnka.mycamera.R
import com.hinnka.mycamera.video.CaptureMode
import com.hinnka.mycamera.camera.ShootingPreset
import com.hinnka.mycamera.camera.CameraInfo
import com.hinnka.mycamera.camera.LensType
import com.hinnka.mycamera.camera.ShootingPresetPolicy
import com.hinnka.mycamera.viewmodel.CameraViewModel
import kotlin.math.roundToInt

@Composable
fun ShootingPresetControls(enabled: Boolean, canApply: (ShootingPreset) -> Boolean,
                           onApply: (ShootingPreset) -> Unit) {
    Text(stringResource(R.string.shooting_presets_title), style = MaterialTheme.typography.titleSmall)
    Text(stringResource(R.string.shooting_presets_help), style = MaterialTheme.typography.bodySmall)
    val choices = listOf(
        Triple(ShootingPreset.STANDARD, R.string.shooting_standard, R.string.shooting_standard_help),
        Triple(ShootingPreset.STREET, R.string.shooting_street, R.string.shooting_street_help),
        Triple(ShootingPreset.ACTION, R.string.shooting_action, R.string.shooting_action_help),
        Triple(ShootingPreset.LANDSCAPE, R.string.shooting_landscape, R.string.shooting_landscape_help),
        Triple(ShootingPreset.MACRO, R.string.shooting_macro, R.string.shooting_macro_help),
        Triple(ShootingPreset.STAGE, R.string.shooting_stage, R.string.shooting_stage_help),
        Triple(ShootingPreset.CONCERT, R.string.shooting_concert, R.string.shooting_concert_help),
        Triple(ShootingPreset.FOOD, R.string.shooting_food, R.string.shooting_food_help),
        Triple(ShootingPreset.DOCUMENT, R.string.shooting_document, R.string.shooting_document_help),
        Triple(ShootingPreset.BACKLIT, R.string.shooting_backlit, R.string.shooting_backlit_help),
        Triple(ShootingPreset.SUNSET, R.string.shooting_sunset, R.string.shooting_sunset_help),
    )
    choices.forEach { (preset, title, description) ->
        TextButton(enabled = enabled && canApply(preset), onClick = { onApply(preset) }) {
            Column {
                Text(stringResource(title))
                Text(stringResource(description), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun CameraViewModel.macroLens(): CameraInfo? {
    val current = state.value
    val requireRaw = current.captureMode == CaptureMode.PHOTO && current.useRaw && current.isRawSupported
    val candidates = current.availableCameras.filter {
        it.lensType != LensType.FRONT && !it.isVirtualIszLens && (!requireRaw || it.supportsRaw)
    }
    return candidates.firstOrNull { it.cameraId == current.currentCameraId && it.lensType == LensType.BACK_MACRO }
        ?: candidates.firstOrNull { it.lensType == LensType.BACK_MACRO }
        ?: candidates.filter { it.minimumFocusDistance.isFinite() && it.minimumFocusDistance > 0f }
            .maxByOrNull { it.focalLength35mmEquivalent * it.minimumFocusDistance }
}

internal fun CameraViewModel.shootingPresetPlan(preset: ShootingPreset): ShootingPresetPolicy.Plan? {
    val current = state.value
    val shutter = current.getManualShutterSpeedRange()
    val lens = if (preset == ShootingPreset.MACRO) macroLens() else null
    return ShootingPresetPolicy.plan(preset, false, shutter.lower, shutter.upper,
        lens?.minimumFocusDistance ?: current.minimumFocusDistance, current.supportsPointMetering,
        hasDedicatedMacroLens = lens?.lensType == LensType.BACK_MACRO)
}

fun CameraViewModel.canApplyShootingPreset(preset: ShootingPreset): Boolean {
    val current = state.value
    return current.captureMode == CaptureMode.PHOTO && current.isPreviewActive &&
        !current.isCapturing && current.countdownValue == 0 &&
        !current.videoRecordingState.isRecording && !current.videoRecordingState.isProcessing &&
        shootingPresetPlan(preset) != null
}

/** User-selected recipes persist through the existing capture-settings path. No automatic capture. */
fun CameraViewModel.applyShootingPreset(preset: ShootingPreset): Boolean {
    if (!canApplyShootingPreset(preset)) return false
    val plan = shootingPresetPlan(preset) ?: return false
    val targetMacro = if (preset == ShootingPreset.MACRO) macroLens() else null
    setHyperfocalFocusEnabled(false)
    setAutoFocus(plan.focusDistanceDiopters == null)
    plan.focusDistanceDiopters?.let { setFocusDistance(it) }
    setMeteringMode(plan.metering)
    val compensation = if (plan.exposureCompensationEv != 0f) {
        val current = state.value
        val step = current.getExposureCompensationStep()
        val range = current.getExposureCompensationRange()
        if (step.isFinite() && step > 0f) (plan.exposureCompensationEv / step).roundToInt().coerceIn(range.lower, range.upper)
        else 0.coerceIn(range.lower, range.upper)
    } else 0
    setExposureCompensation(compensation)
    setAutoExposure(true)
    if (plan.autoWhiteBalance) setAwbMode(CameraMetadata.CONTROL_AWB_MODE_AUTO)
    plan.shutterNs?.let { setShutterSpeed(it) }
    if (targetMacro != null && targetMacro.cameraId != state.value.currentCameraId) {
        switchToLens(targetMacro.cameraId)
    }
    return true
}
