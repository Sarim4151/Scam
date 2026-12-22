package com.hinnka.mycamera.benchmark

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.PowerManager
import com.hinnka.mycamera.BuildConfig
import com.hinnka.mycamera.camera.AspectRatio
import com.hinnka.mycamera.camera.CameraSoulProfile
import com.hinnka.mycamera.camera.DeviceCapabilityProfile
import com.hinnka.mycamera.camera.VirtualLightingPreset
import com.hinnka.mycamera.camera.VirtualLightingStudio
import com.hinnka.mycamera.gallery.GalleryManager
import com.hinnka.mycamera.ml.DepthModel
import com.hinnka.mycamera.ml.DepthModelManager
import com.hinnka.mycamera.ml.ModelCatalog
import com.hinnka.mycamera.ml.TiledRestorationModelRunner
import com.hinnka.mycamera.raw.RawRenderingEngine
import com.hinnka.mycamera.utils.PLog
import com.hinnka.mycamera.utils.PublicExportHelper
import com.hinnka.mycamera.video.CaptureMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
    val engineColorRows: List<String>,
    val modeColorRows: List<String>,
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
        if (engineColorRows.isNotEmpty()) {
            appendLine("--- RENDERING ENGINE PHOTO COLOR AUDIT (${engineColorRows.size}) ---")
            engineColorRows.forEach { appendLine(it) }
            appendLine()
        }
        if (modeColorRows.isNotEmpty()) {
            appendLine("--- PRO SCENE MODE PHOTO COLOR AUDIT (${modeColorRows.size}) ---")
            modeColorRows.forEach { appendLine(it) }
            appendLine()
        }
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
    fun getAspectRatio(): AspectRatio
    fun setAspectRatio(ratio: AspectRatio)
    fun getZoomRatio(): Float
    fun setZoomRatio(ratio: Float)
    fun switchCamera()
    fun getCurrentRawEngine(): RawRenderingEngine
    fun setRawColorEngine(engine: RawRenderingEngine)
    fun isUseRawCapture(): Boolean
    fun setShootingMode(mode: CaptureMode, useRaw: Boolean?)
    fun isAutoSuperResEnabled(): Boolean
    fun setAutoSuperResEnabled(enabled: Boolean)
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
    fun cycleExtraToolsAndRestore(): String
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
        val engineColorRows = mutableListOf<String>()
        val modeColorRows = mutableListOf<String>()
        val baselineLogs = PLog.getAllLogs()
        val baselineTs = baselineLogs.maxOfOrNull { it.timestamp } ?: startedAt

        val origMode = host.getCaptureMode()
        val origUseRaw = host.isUseRawCapture()
        val origAutoSr = host.isAutoSuperResEnabled()
        val origEngine = host.getCurrentRawEngine()
        val origAspectRatio = host.getAspectRatio()
        val origZoom = host.getZoomRatio()
        val origCameraId = host.getCurrentCameraId()
        val origSoulId = host.getActiveSoulProfileId()
        val origFlags = host.snapshotCreativeFlags()

        val totalSteps = 12

        fun updateSubLabel(stepIdx: Int, label: String) {
            _state.value = BenchmarkUiState(
                status = BenchmarkStatus.RUNNING,
                currentStepLabel = label,
                stepIndex = stepIdx,
                totalSteps = totalSteps,
                lastReport = lastSavedReport,
            )
        }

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

            // 4. All 21 Rendering Engines — WAIT & CAPTURE REAL PHOTO ON EACH
            runStep(4, "Color Engines", "Capture Photo on All ${RawRenderingEngine.entries.size} Engines") {
                if (origAutoSr) {
                    host.setAutoSuperResEnabled(false)
                }
                host.setShootingMode(CaptureMode.PHOTO, useRaw = false)
                delay(500L)
                val engines = RawRenderingEngine.entries
                val failed = mutableListOf<String>()
                var warnCount = 0
                var standardLuma: Double? = null
                engines.forEachIndexed { idx, engine ->
                    updateSubLabel(4, "Engine ${idx + 1}/${engines.size}: ${engine.name} (settling & capturing...)")
                    val tsBefore = PLog.getAllLogs().maxOfOrNull { it.timestamp } ?: 0L
                    host.setRawColorEngine(engine)
                    delay(650L)
                    val tShot = System.currentTimeMillis()
                    val photoId = coroutineScope {
                        val waiter = async { host.awaitNextSavedPhoto(timeoutMs = 25_000L) }
                        delay(40L)
                        host.triggerCapture()
                        waiter.await()
                    }
                    val dtShot = System.currentTimeMillis() - tShot
                    val newErrs = PLog.getAllLogs().count { it.timestamp > tsBefore && it.level == PLog.LogLevel.ERROR }
                    if (photoId.isNullOrBlank()) {
                        failed.add("${engine.name}(timeout)")
                        engineColorRows.add("  ${engine.name.padEnd(20)} | FAIL timeout (${dtShot}ms) E=$newErrs")
                    } else {
                        val stats = analyzeSavedPhotoDetail(context, photoId)
                        if (engine == RawRenderingEngine.Standard) {
                            standardLuma = stats.meanLuma
                        }
                        val deltaStr = standardLuma?.let { base ->
                            val d = stats.meanLuma - base
                            " dY=${"%+.1f".format(Locale.US, d)}"
                        } ?: ""
                        if (stats.warningFlag.isNotEmpty()) {
                            warnCount++
                            PLog.w(TAG, "Engine ${engine.name}: ${stats.summary}$deltaStr")
                        }
                        if (newErrs > 0) failed.add("${engine.name}(E=$newErrs)")
                        engineColorRows.add("  ${engine.name.padEnd(20)} | id=${photoId.take(6)} | ${dtShot}ms | ${stats.summary}$deltaStr")
                    }
                    delay(280L)
                }
                host.setRawColorEngine(origEngine)
                val detail = if (failed.isEmpty()) {
                    "Captured all ${engines.size}/${engines.size} engines (color warnings=$warnCount, AutoSR paused)"
                } else {
                    "Issues: ${failed.joinToString()} (warnings=$warnCount)"
                }
                failed.isEmpty() to detail
            }

            // 5. All Pro Scene Modes — WAIT & CAPTURE REAL PHOTO ON EACH
            runStep(5, "Scene Modes", "Capture Photo on All ${CameraSoulProfile.ALL.size} Pro Scene Modes") {
                host.setShootingMode(CaptureMode.PHOTO, useRaw = false)
                delay(400L)
                val bad = mutableListOf<String>()
                var warnCount = 0
                CameraSoulProfile.ALL.forEachIndexed { idx, mode ->
                    updateSubLabel(5, "Mode ${idx + 1}/${CameraSoulProfile.ALL.size}: ${mode.name} (settling & capturing...)")
                    val tsBefore = PLog.getAllLogs().maxOfOrNull { it.timestamp } ?: 0L
                    host.applySoulProfile(mode)
                    if (host.getActiveSoulProfileId() != mode.id) bad.add("${mode.id}(not_active)")
                    delay(700L)
                    val tShot = System.currentTimeMillis()
                    val photoId = coroutineScope {
                        val waiter = async { host.awaitNextSavedPhoto(timeoutMs = 25_000L) }
                        delay(40L)
                        host.triggerCapture()
                        waiter.await()
                    }
                    val dtShot = System.currentTimeMillis() - tShot
                    val newErrs = PLog.getAllLogs().count { it.timestamp > tsBefore && it.level == PLog.LogLevel.ERROR }
                    if (photoId.isNullOrBlank()) {
                        bad.add("${mode.id}(timeout)")
                        modeColorRows.add("  ${mode.id.padEnd(22)} | FAIL timeout (${dtShot}ms) E=$newErrs")
                    } else {
                        val stats = analyzeSavedPhotoDetail(context, photoId)
                        if (stats.warningFlag.isNotEmpty()) {
                            warnCount++
                            PLog.w(TAG, "Mode ${mode.id}: ${stats.summary}")
                        }
                        if (newErrs > 0) bad.add("${mode.id}(E=$newErrs)")
                        modeColorRows.add("  ${mode.id.padEnd(22)} | ${mode.engine.name.padEnd(18)} | id=${photoId.take(6)} | ${dtShot}ms | ${stats.summary}")
                    }
                    delay(280L)
                }
                host.resetSoulProfile()
                host.setAspectRatio(origAspectRatio)
                val ok = bad.isEmpty()
                val detail = if (ok) {
                    "Captured all ${CameraSoulProfile.ALL.size}/${CameraSoulProfile.ALL.size} scene modes (color warnings=$warnCount)"
                } else {
                    "Issues: ${bad.joinToString()} (warnings=$warnCount)"
                }
                ok to detail
            }

            // 6. Creative Shaders & Lighting Studio Toggles
            runStep(6, "Shaders & AI", "Toggle Shaders, Lighting, Bokeh & Auto Scene") {
                host.toggleZeroDceNight()
                delay(90L)
                host.toggleNeuralWb()
                delay(90L)
                host.toggleLensOpticalCorrection()
                delay(90L)
                host.setFocusPeakingEnabled(true)
                delay(90L)
                val preset = VirtualLightingStudio.PRESETS.firstOrNull { it.id == "rembrandt" }
                    ?: VirtualLightingStudio.PRESETS.first()
                host.selectVirtualLightingPreset(preset)
                delay(160L)
                host.disableVirtualLighting()
                host.toggleLiveDepthBokeh()
                delay(140L)
                host.setAutoSceneEnabled(true)
                delay(140L)
                host.restoreCreativeFlags(origFlags)
                true to "Cycled Zero-DCE, Neural AWB, LensCorr, FocusPeaking, Lighting(${preset.name}), Bokeh, AutoScene"
            }

            // 7. All Bento, Optics & Video Scope Toggles
            runStep(7, "Bento & Scopes", "Cycle All Remaining Camera & Video Tools") {
                val summary = host.cycleExtraToolsAndRestore()
                true to summary
            }

            // 8. Zoom Step Check
            runStep(8, "Optics", "Zoom Ratio Sweep (1x -> 2x -> restore)") {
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

            // 9. Front / Back Camera Switch Test
            runStep(9, "Lenses", "Front / Back Camera Switch Test") {
                val startId = host.getCurrentCameraId()
                host.switchCamera()
                delay(1100L)
                val switchedId = host.getCurrentCameraId()
                val changed = switchedId != startId
                if (changed) {
                    host.switchCamera()
                    delay(1000L)
                }
                val endId = host.getCurrentCameraId()
                val restored = endId == startId
                (changed && restored) to "start=$startId -> switched=$switchedId -> restored=$endId"
            }

            // 10. Real Standard Photo Capture + Pixel Exposure/Color Audit (with user's Auto ESRGAN state)
            runStep(10, "Photo", "Capture Standard Photo + Exposure Audit") {
                if (origAutoSr) {
                    host.setAutoSuperResEnabled(true)
                }
                host.setShootingMode(CaptureMode.PHOTO, useRaw = false)
                delay(550L)
                val t0 = System.currentTimeMillis()
                val photoId = coroutineScope {
                    val waiter = async { host.awaitNextSavedPhoto(timeoutMs = 15_000L) }
                    delay(40L)
                    host.triggerCapture()
                    waiter.await()
                }
                val dt = System.currentTimeMillis() - t0
                if (photoId.isNullOrBlank()) {
                    false to "Timed out waiting for saved photo (${dt}ms)"
                } else {
                    val stats = analyzeSavedPhoto(context, photoId)
                    if ("[WARN:" in stats) PLog.w(TAG, "Standard photo exposure/color warning: $stats")
                    val detail = "Saved photoId=$photoId in ${dt}ms | $stats"
                    true to detail
                }
            }

            // 11. Real RAW Photo Capture + Pixel Exposure/Color Audit
            runStep(11, "Photo RAW", "Capture Pro RAW Photo + Exposure Audit") {
                host.setShootingMode(CaptureMode.PHOTO, useRaw = true)
                var waited = 0L
                while (!host.isUseRawCapture() && waited < 3_000L) {
                    delay(100L)
                    waited += 100L
                }
                delay(1200L)
                val t0 = System.currentTimeMillis()
                val photoId = coroutineScope {
                    val waiter = async { host.awaitNextSavedPhoto(timeoutMs = 35_000L) }
                    delay(60L)
                    host.triggerCapture()
                    waiter.await()
                }
                val dt = System.currentTimeMillis() - t0
                if (photoId.isNullOrBlank()) {
                    false to "Timed out waiting for RAW save (${dt}ms, useRaw=${host.isUseRawCapture()})"
                } else {
                    val stats = analyzeSavedPhoto(context, photoId)
                    if ("[WARN:" in stats) PLog.w(TAG, "RAW exposure/color warning: $stats")
                    val detail = "Saved RAW photoId=$photoId in ${dt}ms | $stats"
                    true to detail
                }
            }

            // 12. Real Video Recording Start -> 2.5s -> Stop
            runStep(12, "Video", "Record 2.5s Video Clip (Start/Stop)") {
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
                engineColorRows = engineColorRows,
                modeColorRows = modeColorRows,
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
            // Always restore user's original state cleanly even if cancelled mid-run
            withContext(NonCancellable) {
                runCatching {
                    if (host.isVideoRecording()) {
                        host.triggerCapture()
                        delay(500L)
                    }
                    host.setShootingMode(origMode, useRaw = origUseRaw)
                    host.setAutoSuperResEnabled(origAutoSr)
                    host.setRawColorEngine(origEngine)
                    host.setAspectRatio(origAspectRatio)
                    host.setZoomRatio(origZoom)
                    if (host.getCurrentCameraId() != origCameraId) {
                        host.switchCamera()
                    }
                    if (origSoulId != null) {
                        CameraSoulProfile.ALL.firstOrNull { it.id == origSoulId }?.let { host.applySoulProfile(it) }
                    } else {
                        host.resetSoulProfile()
                    }
                    host.setAspectRatio(origAspectRatio)
                    host.restoreCreativeFlags(origFlags)
                }
            }
        }

        val report = buildAndExport(
            context = context,
            startedAt = startedAt,
            deviceSummary = deviceSummary,
            baselineTs = baselineTs,
            results = results,
            engineColorRows = engineColorRows,
            modeColorRows = modeColorRows,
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
        engineColorRows: List<String>,
        modeColorRows: List<String>,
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
            engineColorRows = engineColorRows,
            modeColorRows = modeColorRows,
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

    private data class PhotoColorStats(
        val meanLuma: Double,
        val warningFlag: String,
        val summary: String,
    )

    private suspend fun analyzeSavedPhoto(context: Context, photoId: String): String =
        analyzeSavedPhotoDetail(context, photoId).summary

    /**
     * Decodes a tiny downsampled copy of a saved photo to report average brightness,
     * shadow/highlight clipping %, and R/G & B/G color cast ratios.
     */
    private suspend fun analyzeSavedPhotoDetail(context: Context, photoId: String): PhotoColorStats =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = GalleryManager.getHighQualityPhotoFile(context, photoId).takeIf { it.exists() && it.length() > 0L }
                    ?: GalleryManager.getPhotoFile(context, photoId)
                if (!file.exists() || file.length() <= 0L) {
                    return@withContext PhotoColorStats(0.0, "[WARN:MISSING]", "file_missing")
                }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 240) {
                    sample *= 2
                }
                val bmp: Bitmap = BitmapFactory.decodeFile(
                    file.absolutePath,
                    BitmapFactory.Options().apply { inSampleSize = sample },
                ) ?: return@withContext PhotoColorStats(0.0, "[WARN:DECODE]", "decode_failed (${file.length() / 1024}KB)")
                val w = bmp.width
                val h = bmp.height
                val pixels = IntArray(w * h)
                bmp.getPixels(pixels, 0, w, 0, 0, w, h)
                bmp.recycle()
                var sumR = 0.0
                var sumG = 0.0
                var sumB = 0.0
                var sumY = 0.0
                var shadowClip = 0
                var hiClip = 0
                val count = pixels.size.coerceAtLeast(1)
                for (px in pixels) {
                    val r = (px shr 16) and 0xFF
                    val g = (px shr 8) and 0xFF
                    val b = px and 0xFF
                    val y = 0.2126 * r + 0.7152 * g + 0.0722 * b
                    sumR += r; sumG += g; sumB += b; sumY += y
                    if (y < 5.0) shadowClip++
                    if (y > 250.0) hiClip++
                }
                val mR = sumR / count
                val mG = (sumG / count).coerceAtLeast(1.0)
                val mB = sumB / count
                val mY = sumY / count
                val sPct = shadowClip * 100.0 / count
                val hPct = hiClip * 100.0 / count
                val flag = when {
                    mY < 12.0 -> " [WARN:DARK]"
                    hPct > 15.0 -> " [WARN:BLOWN]"
                    (mR / mG) > 1.35 || (mB / mG) > 1.35 || (mR / mG) < 0.70 || (mB / mG) < 0.70 -> " [WARN:CAST]"
                    else -> ""
                }
                val sizeKb = file.length() / 1024L
                PhotoColorStats(
                    meanLuma = mY,
                    warningFlag = flag,
                    summary = "${bounds.outWidth}x${bounds.outHeight} ${sizeKb}KB | " +
                        "Luma=${"%.1f".format(Locale.US, mY)}/255 | " +
                        "Shad=${"%.1f".format(Locale.US, sPct)}% Hi=${"%.1f".format(Locale.US, hPct)}% | " +
                        "R/G=${"%.2f".format(Locale.US, mR / mG)} B/G=${"%.2f".format(Locale.US, mB / mG)}$flag",
                )
            }.getOrElse { err -> PhotoColorStats(0.0, "[WARN:ERR]", "stats_err:${err.message}") }
        }
}
