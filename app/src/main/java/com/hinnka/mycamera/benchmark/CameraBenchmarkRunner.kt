package com.hinnka.mycamera.benchmark

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import com.hinnka.mycamera.BuildConfig
import com.hinnka.mycamera.camera.CameraSoulProfile
import com.hinnka.mycamera.camera.DeviceCapabilityProfile
import com.hinnka.mycamera.camera.SoulProfileCategory
import com.hinnka.mycamera.camera.VirtualLightingPreset
import com.hinnka.mycamera.ml.DepthModel
import com.hinnka.mycamera.ml.DepthModelManager
import com.hinnka.mycamera.ml.ModelCatalog
import com.hinnka.mycamera.ml.TiledRestorationModelRunner
import com.hinnka.mycamera.camera.VirtualLightingStudio
import com.hinnka.mycamera.raw.RawRenderingEngine
import com.hinnka.mycamera.utils.PLog
import com.hinnka.mycamera.utils.PublicExportHelper
import com.hinnka.mycamera.video.CaptureMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class BenchmarkStatus {
    IDLE,
    RUNNING,
    DONE,
    CANCELLED,
    ERROR,
}

data class BenchmarkStepResult(
    val name: String,
    val category: String,
    val passed: Boolean,
    val durationMs: Long,
    val detail: String,
    val warningCount: Int = 0,
    val errorCount: Int = 0,
)

data class BenchmarkReport(
    val startedAtMs: Long,
    val finishedAtMs: Long,
    val deviceSummary: String,
    val results: List<BenchmarkStepResult>,
    val newWarningLogs: List<String>,
    val newErrorLogs: List<String>,
    val savedPath: String? = null,
) {
    val passedCount: Int get() = results.count { it.passed }
    val failedCount: Int get() = results.count { !it.passed }
    val totalDurationMs: Long get() = (finishedAtMs - startedAtMs).coerceAtLeast(0L)
    val shortSummary: String get() = "$passedCount/${results.size} PASS" + if (failedCount > 0) " • $failedCount FAIL" else ""

    fun formatAsText(): String = buildString {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        appendLine("====================================================")
        appendLine("SCAM AUTOMATED CAMERA BENCHMARK REPORT")
        appendLine("====================================================")
        appendLine("Started:      ${fmt.format(Date(startedAtMs))}")
        appendLine("Finished:     ${fmt.format(Date(finishedAtMs))}")
        appendLine("Total Time:   ${"%.1f".format(Locale.US, totalDurationMs / 1000.0)} s")
        appendLine("App Version:  ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("Device:       $deviceSummary")
        appendLine("Result:       $passedCount PASS / $failedCount FAIL (${results.size} checks)")
        appendLine("New Warnings: ${newWarningLogs.size} | New Errors: ${newErrorLogs.size}")
        appendLine()
        appendLine("--- STEP RESULTS ---")
        results.forEachIndexed { idx, r ->
            val badge = if (r.passed) "PASS" else "FAIL"
            val issues = buildString {
                if (r.warningCount > 0) append(" W=${r.warningCount}")
                if (r.errorCount > 0) append(" E=${r.errorCount}")
            }
            appendLine("[${idx + 1}] $badge | ${r.category} | ${r.name} (${r.durationMs}ms)$issues")
            if (r.detail.isNotBlank()) {
                appendLine("    ${r.detail}")
            }
        }
        appendLine()
        if (newErrorLogs.isNotEmpty()) {
            appendLine("--- NEW ERROR LOGS DURING RUN (${newErrorLogs.size}) ---")
            newErrorLogs.take(80).forEach { appendLine(it) }
            appendLine()
        }
        if (newWarningLogs.isNotEmpty()) {
            appendLine("--- NEW WARNING LOGS DURING RUN (${newWarningLogs.size}) ---")
            newWarningLogs.take(80).forEach { appendLine(it) }
            appendLine()
        }
        appendLine("=== END OF REPORT ===")
    }
}

data class BenchmarkUiState(
    val status: BenchmarkStatus = BenchmarkStatus.IDLE,
    val currentStepLabel: String = "",
    val stepIndex: Int = 0,
    val totalSteps: Int = 0,
    val lastReport: BenchmarkReport? = null,
    val errorMessage: String? = null,
)

/**
 * Abstraction implemented by [com.hinnka.mycamera.viewmodel.CameraViewModel] so the benchmark
 * runner can exercise real hardware capture, video recording, engine switching, scene modes,
 * creative shaders, zoom, and lens switching, then cleanly restore the user's original state.
 */
interface CameraBenchmarkHost {
    fun getCaptureMode(): CaptureMode
    fun setCaptureMode(mode: CaptureMode)
    fun getCurrentCameraId(): String
    fun getZoomRatio(): Float
    fun setZoomRatio(ratio: Float)
    fun switchCamera()
    fun getCurrentRawEngine(): RawRenderingEngine
    fun setRawColorEngine(engine: RawRenderingEngine)
    fun isUseRawCapture(): Boolean
    fun setShootingMode(mode: CaptureMode, useRaw: Boolean?)
    fun getActiveSoulProfileId(): String?
    fun applySoulProfile(profile: CameraSoulProfile)
    fun resetSoulProfile()
    fun snapshotCreativeFlags(): CreativeFlagsSnapshot
    fun restoreCreativeFlags(snapshot: CreativeFlagsSnapshot)
    fun toggleZeroDceNight()
    fun toggleNeuralWb()
    fun toggleLensOpticalCorrection()
    fun toggleLiveDepthBokeh()
    fun setAutoSceneEnabled(enabled: Boolean)
    fun setFocusPeakingEnabled(enabled: Boolean)
    fun selectVirtualLightingPreset(preset: VirtualLightingPreset)
    fun disableVirtualLighting()
    fun triggerCapture()
    fun isVideoRecording(): Boolean
    fun isVideoProcessing(): Boolean
    fun hasPreviewSurface(): Boolean
    suspend fun awaitNextSavedPhoto(timeoutMs: Long): String?
}

data class CreativeFlagsSnapshot(
    val zeroDce: Boolean,
    val neuralWb: Boolean,
    val lensCorrection: Boolean,
    val liveDepthBokeh: Boolean,
    val autoScene: Boolean,
    val focusPeaking: Boolean,
    val virtualLightingEnabled: Boolean,
)

object CameraBenchmarkRunner {
    private const val TAG = "CameraBenchmark"

    private val _state = MutableStateFlow(BenchmarkUiState())
    val state: StateFlow<BenchmarkUiState> = _state.asStateFlow()

    @Volatile
    private var lastSavedReport: BenchmarkReport? = null

    fun exportLastReport(context: Context): String? {
        val report = lastSavedReport ?: _state.value.lastReport ?: return null
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(report.finishedAtMs))
        val path = PublicExportHelper.saveTextToDownloads(
            context = context,
            subDir = PublicExportHelper.LOGS_SUBDIR,
            fileName = "scam_benchmark_$stamp.txt",
            content = report.formatAsText(),
        )
        if (path != null) {
            val updated = report.copy(savedPath = path)
            lastSavedReport = updated
            _state.value = _state.value.copy(lastReport = updated)
        }
        return path
    }

    fun dismissBanner() {
        if (_state.value.status != BenchmarkStatus.RUNNING) {
            _state.value = _state.value.copy(status = BenchmarkStatus.IDLE)
        }
    }

    suspend fun run(context: Context, host: CameraBenchmarkHost): BenchmarkReport {
        val startedAt = System.currentTimeMillis()
        val deviceSummary = "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}) | Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})"
        val results = mutableListOf<BenchmarkStepResult>()
        val baselineLogs = PLog.getAllLogs()
        val baselineTs = baselineLogs.maxOfOrNull { it.timestamp } ?: startedAt

        val origMode = host.getCaptureMode()
        val origUseRaw = host.isUseRawCapture()
        val origEngine = host.getCurrentRawEngine()
        val origZoom = host.getZoomRatio()
        val origCameraId = host.getCurrentCameraId()
        val origSoulId = host.getActiveSoulProfileId()
        val origFlags = host.snapshotCreativeFlags()

        val sampledModes = SoulProfileCategory.entries.mapNotNull { cat ->
            CameraSoulProfile.ALL.firstOrNull { it.category == cat }
        }
        val totalSteps = 10

        suspend fun runStep(
            index: Int,
            category: String,
            name: String,
            block: suspend () -> Pair<Boolean, String>,
        ) {
            _state.value = BenchmarkUiState(
                status = BenchmarkStatus.RUNNING,
                currentStepLabel = name,
                stepIndex = index,
                totalSteps = totalSteps,
                lastReport = lastSavedReport,
            )
            val stepStartLogsTs = PLog.getAllLogs().maxOfOrNull { it.timestamp } ?: System.currentTimeMillis()
            val t0 = System.currentTimeMillis()
            val (passed, detail) = try {
                block()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                PLog.e(TAG, "Step '$name' threw", e)
                false to "Exception: ${e.javaClass.simpleName}: ${e.message}"
            }
            val dt = (System.currentTimeMillis() - t0).coerceAtLeast(0L)
            val stepNewLogs = PLog.getAllLogs().filter { it.timestamp > stepStartLogsTs }
            val warns = stepNewLogs.count { it.level == PLog.LogLevel.WARNING }
            val errs = stepNewLogs.count { it.level == PLog.LogLevel.ERROR }
            results.add(
                BenchmarkStepResult(
                    name = name,
                    category = category,
                    passed = passed,
                    durationMs = dt,
                    detail = detail,
                    warningCount = warns,
                    errorCount = errs,
                )
            )
        }

        try {
            PLog.i(TAG, "Starting automated camera benchmark ($totalSteps steps)")

            // 1. Hardware & Memory Snapshot
            runStep(1, "System", "Hardware, RAM & GPU Snapshot") {
                val cap = DeviceCapabilityProfile.getSnapshot(context)
                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val mi = ActivityManager.MemoryInfo()
                am?.getMemoryInfo(mi)
                val availMb = mi.availMem / (1024L * 1024L)
                val totalMb = mi.totalMem / (1024L * 1024L)
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    pm?.currentThermalStatus ?: -1
                } else -1
                val detail = "GL=${cap.gpu.glVersion.ifBlank { "?" }} | Precision=${cap.gpu.activePrecisionLabel} | " +
                    "RAM=${availMb}/${totalMb}MB | Lenses=${cap.lenses.size} | Thermal=$thermal | " +
                    "HEVC=${cap.displayAndEncoder.maxHevcWidth}x${cap.displayAndEncoder.maxHevcHeight}"
                (cap.lenses.isNotEmpty()) to detail
            }

            // 2. AI Models & Assets Inventory
            runStep(2, "AI Models", "Depth, SR & Vision Model Inventory") {
                val installedCatalog = withContext(Dispatchers.IO) {
                    ModelCatalog.entries.filter { ModelCatalog.isInstalled(context, it) }
                }
                val srFile = withContext(Dispatchers.IO) {
                    TiledRestorationModelRunner.findBestInstalledModelFile(context)
                }
                val depthBuiltIns = withContext(Dispatchers.IO) {
                    DepthModel.builtIns.filter { DepthModelManager.isInstalled(context, it) }
                }
                val detail = "CatalogInstalled=${installedCatalog.size}/${ModelCatalog.entries.size} | " +
                    "BuiltInDepth=${depthBuiltIns.size} | BestSR=${srFile?.name ?: "none"}"
                true to detail
            }

            // 3. Live Preview Readiness
            runStep(3, "Preview", "GL Viewfinder Stability (1.2s)") {
                val hasSurface = host.hasPreviewSurface()
                delay(1200L)
                val stillHasSurface = host.hasPreviewSurface()
                val ok = hasSurface && stillHasSurface
                ok to "surfaceStart=$hasSurface, surfaceEnd=$stillHasSurface"
            }

            // 4. All 21 Rendering Engines Sweep
            runStep(4, "Color Engines", "Sweep All ${RawRenderingEngine.entries.size} Rendering Engines") {
                val engines = RawRenderingEngine.entries
                val failed = mutableListOf<String>()
                engines.forEach { engine ->
                    val errBefore = PLog.getAllLogs().count { it.level == PLog.LogLevel.ERROR }
                    host.setRawColorEngine(engine)
                    delay(120L)
                    val errAfter = PLog.getAllLogs().count { it.level == PLog.LogLevel.ERROR }
                    if (errAfter > errBefore) failed.add(engine.name)
                }
                host.setRawColorEngine(origEngine)
                val detail = if (failed.isEmpty()) {
                    "All ${engines.size} engines switched with 0 new errors"
                } else {
                    "Errors during: ${failed.joinToString()}"
                }
                failed.isEmpty() to detail
            }

            // 5. Pro Scene Modes Sweep (1 per category)
            runStep(5, "Scene Modes", "Test ${sampledModes.size} Pro Scene Categories") {
                val bad = mutableListOf<String>()
                sampledModes.forEach { mode ->
                    host.applySoulProfile(mode)
                    delay(140L)
                    if (host.getActiveSoulProfileId() != mode.id) bad.add(mode.name)
                }
                host.resetSoulProfile()
                val detail = if (bad.isEmpty()) {
                    "Verified ${sampledModes.joinToString { it.category.label }} (total ${CameraSoulProfile.ALL.size} modes defined)"
                } else {
                    "Failed to activate: ${bad.joinToString()}"
                }
                bad.isEmpty() to detail
            }

            // 6. Creative Shaders & Lighting Studio Toggles
            runStep(6, "Shaders & AI", "Toggle Shaders, Lighting, Bokeh & Auto Scene") {
                host.toggleZeroDceNight()
                delay(100L)
                host.toggleNeuralWb()
                delay(100L)
                host.toggleLensOpticalCorrection()
                delay(100L)
                host.setFocusPeakingEnabled(true)
                delay(100L)
                val preset = VirtualLightingStudio.PRESETS.firstOrNull { it.id == "rembrandt" }
                    ?: VirtualLightingStudio.PRESETS.first()
                host.selectVirtualLightingPreset(preset)
                delay(180L)
                host.disableVirtualLighting()
                host.toggleLiveDepthBokeh()
                delay(150L)
                host.setAutoSceneEnabled(true)
                delay(150L)
                host.restoreCreativeFlags(origFlags)
                true to "Cycled Zero-DCE, Neural AWB, LensCorr, FocusPeaking, Lighting(${preset.name}), Bokeh, AutoScene"
            }

            // 7. Zoom Step Check
            runStep(7, "Optics", "Zoom Ratio Sweep (1x -> 2x -> restore)") {
                host.setZoomRatio(1.0f)
                delay(200L)
                val z1 = host.getZoomRatio()
                host.setZoomRatio(2.0f)
                delay(250L)
                val z2 = host.getZoomRatio()
                host.setZoomRatio(origZoom)
                val ok = z2 > z1
                ok to "z1=${"%.2f".format(Locale.US, z1)}x, z2=${"%.2f".format(Locale.US, z2)}x"
            }

            // 8. Real Standard Photo Capture
            runStep(8, "Photo", "Capture Standard Photo (YUV/JPEG)") {
                host.setShootingMode(CaptureMode.PHOTO, useRaw = false)
                delay(450L)
                val t0 = System.currentTimeMillis()
                host.triggerCapture()
                val photoId = host.awaitNextSavedPhoto(timeoutMs = 15_000L)
                val dt = System.currentTimeMillis() - t0
                val ok = !photoId.isNullOrBlank()
                ok to if (ok) "Saved photoId=$photoId in ${dt}ms" else "Timed out waiting for saved photo (${dt}ms)"
            }

            // 9. Real RAW Photo Capture
            runStep(9, "Photo RAW", "Capture Pro RAW Photo") {
                host.setShootingMode(CaptureMode.PHOTO, useRaw = true)
                delay(500L)
                val t0 = System.currentTimeMillis()
                host.triggerCapture()
                val photoId = host.awaitNextSavedPhoto(timeoutMs = 20_000L)
                val dt = System.currentTimeMillis() - t0
                val ok = !photoId.isNullOrBlank()
                ok to if (ok) "Saved RAW photoId=$photoId in ${dt}ms" else "Timed out waiting for RAW save (${dt}ms)"
            }

            // 10. Real Video Recording Start -> 2.5s -> Stop
            runStep(10, "Video", "Record 2.5s Video Clip (Start/Stop)") {
                host.setCaptureMode(CaptureMode.VIDEO)
                delay(700L)
                val tStart = System.currentTimeMillis()
                host.triggerCapture()
                var started = false
                while (System.currentTimeMillis() - tStart < 6_000L) {
                    if (host.isVideoRecording()) {
                        started = true
                        break
                    }
                    delay(100L)
                }
                if (!started) {
                    return@runStep false to "Video recording failed to start within 6000ms"
                }
                val startMs = System.currentTimeMillis() - tStart
                delay(2500L)
                val tStop = System.currentTimeMillis()
                host.triggerCapture()
                var stopped = false
                while (System.currentTimeMillis() - tStop < 10_000L) {
                    if (!host.isVideoRecording() && !host.isVideoProcessing()) {
                        stopped = true
                        break
                    }
                    delay(100L)
                }
                val stopMs = System.currentTimeMillis() - tStop
                stopped to "start=${startMs}ms, record=2500ms, stop=${stopMs}ms, cleanFinish=$stopped"
            }
        } catch (ce: CancellationException) {
            PLog.w(TAG, "Benchmark cancelled by user")
            val cancelledReport = buildAndExport(
                context = context,
                startedAt = startedAt,
                deviceSummary = deviceSummary,
                baselineTs = baselineTs,
                results = results,
            )
            _state.value = BenchmarkUiState(
                status = BenchmarkStatus.CANCELLED,
                currentStepLabel = "Cancelled",
                stepIndex = results.size,
                totalSteps = totalSteps,
                lastReport = cancelledReport,
            )
            throw ce
        } finally {
            // Always restore user's original state cleanly
            runCatching {
                if (host.isVideoRecording()) {
                    host.triggerCapture()
                    delay(500L)
                }
                host.setShootingMode(origMode, useRaw = origUseRaw)
                host.setRawColorEngine(origEngine)
                host.setZoomRatio(origZoom)
                if (host.getCurrentCameraId() != origCameraId) {
                    host.switchCamera()
                }
                if (origSoulId != null) {
                    CameraSoulProfile.ALL.firstOrNull { it.id == origSoulId }?.let { host.applySoulProfile(it) }
                } else {
                    host.resetSoulProfile()
                }
                host.restoreCreativeFlags(origFlags)
            }
        }

        val report = buildAndExport(
            context = context,
            startedAt = startedAt,
            deviceSummary = deviceSummary,
            baselineTs = baselineTs,
            results = results,
        )
        _state.value = BenchmarkUiState(
            status = BenchmarkStatus.DONE,
            currentStepLabel = report.shortSummary,
            stepIndex = totalSteps,
            totalSteps = totalSteps,
            lastReport = report,
        )
        return report
    }

    private fun buildAndExport(
        context: Context,
        startedAt: Long,
        deviceSummary: String,
        baselineTs: Long,
        results: List<BenchmarkStepResult>,
    ): BenchmarkReport {
        val finishedAt = System.currentTimeMillis()
        val newLogs = PLog.getAllLogs().filter { it.timestamp > baselineTs }
        val newWarns = newLogs.filter { it.level == PLog.LogLevel.WARNING }.map { it.getFormattedLog() }
        val newErrs = newLogs.filter { it.level == PLog.LogLevel.ERROR }.map { it.getFormattedLog() }
        val draft = BenchmarkReport(
            startedAtMs = startedAt,
            finishedAtMs = finishedAt,
            deviceSummary = deviceSummary,
            results = results,
            newWarningLogs = newWarns,
            newErrorLogs = newErrs,
        )
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(finishedAt))
        val savedPath = PublicExportHelper.saveTextToDownloads(
            context = context,
            subDir = PublicExportHelper.LOGS_SUBDIR,
            fileName = "scam_benchmark_$stamp.txt",
            content = draft.formatAsText(),
        )
        val finalReport = draft.copy(savedPath = savedPath)
        lastSavedReport = finalReport
        PLog.i(TAG, "Benchmark finished: ${finalReport.shortSummary} | saved=$savedPath")
        return finalReport
    }
}
