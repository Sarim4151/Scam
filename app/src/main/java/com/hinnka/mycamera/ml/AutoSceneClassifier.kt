package com.hinnka.mycamera.ml

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.hinnka.mycamera.camera.CameraSoulProfile
import com.hinnka.mycamera.camera.SmartEngineSelector
import com.hinnka.mycamera.lut.FilmEmulationParams
import com.hinnka.mycamera.lut.NaturalPortraitTextureParams
import com.hinnka.mycamera.lut.OpticalBokehProfile
import com.hinnka.mycamera.raw.RawRenderingEngine
import com.hinnka.mycamera.utils.PLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

enum class SceneDetectorBackend(
    val label: String,
    val description: String,
    val isBundled: Boolean,
    val catalogModelIds: List<String> = emptyList(),
) {
    ML_KIT_FAST(
        label = "ML Kit Fast",
        description = "Built-in offline 400+ scene & object classifier (~15ms)",
        isBundled = true,
    ),
    EFFICIENTNET_LITE0(
        label = "EfficientNet-Lite0",
        description = "~5 MB TFLite INT8 1,000-class ImageNet scene recognizer",
        isBundled = false,
        catalogModelIds = listOf(TfliteVisionModelRunner.ID_EFFICIENTNET_LITE0),
    ),
    EFFICIENTNET_LITE2(
        label = "EfficientNet-Lite2",
        description = "~24 MB TFLite Float higher-accuracy 1,000-class recognizer",
        isBundled = false,
        catalogModelIds = listOf(TfliteVisionModelRunner.ID_EFFICIENTNET_LITE2),
    ),
    EFFICIENTDET_OBJECTS(
        label = "EfficientDet Objects",
        description = "Uses downloaded EfficientDet-Lite0/2 to detect pets, food, people & cars",
        isBundled = false,
        catalogModelIds = listOf(
            TfliteVisionModelRunner.ID_EFFICIENTDET_LITE2,
            TfliteVisionModelRunner.ID_EFFICIENTDET_LITE0,
        ),
    ),
    HISTOGRAM_MATH(
        label = "Pure Math",
        description = "Zero-ML histogram + subject fallback (instant, zero battery)",
        isBundled = true,
    ),
    ;

    fun isReady(context: Context): Boolean =
        isBundled || catalogModelIds.any { TfliteVisionModelRunner.isModelAvailable(context, it) }

    fun firstInstalledModelId(context: Context): String? =
        catalogModelIds.firstOrNull { TfliteVisionModelRunner.isModelAvailable(context, it) }

    fun next(): SceneDetectorBackend {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

enum class SubjectMaskBackend(
    val label: String,
    val description: String,
    val isBundled: Boolean,
    val catalogModelId: String? = null,
) {
    AUTO_BEST(
        label = "Auto Best",
        description = "Uses Selfie Multiclass / DeepLab v3 if downloaded, else built-in ML Kit",
        isBundled = true,
    ),
    ML_KIT_SUBJECT(
        label = "ML Kit Subject",
        description = "Built-in general foreground subject segmentation",
        isBundled = true,
    ),
    DEEPLAB_V3(
        label = "DeepLab v3 (21-Class)",
        description = "~3 MB TFLite segments people, pets, cars, furniture & foreground objects",
        isBundled = false,
        catalogModelId = TfliteVisionModelRunner.ID_DEEPLAB_V3,
    ),
    SELFIE_MULTICLASS(
        label = "Selfie Multiclass 256",
        description = "~16 MB TFLite 6-class portrait, hair, face & body skin mask",
        isBundled = false,
        catalogModelId = TfliteVisionModelRunner.ID_SELFIE_MULTICLASS,
    ),
    DIS_ISNET(
        label = "DIS-ISNet (Objects)",
        description = "Ultra-sharp general object segmentation (mugs, shoes, products, glass edges)",
        isBundled = false,
        catalogModelId = "dis_isnet_litert",
    ),
    ORMBG(
        label = "ORMBG (Product Cutout)",
        description = "High-accuracy foreground/background separation for Studio & product shots",
        isBundled = false,
        catalogModelId = "ormbg_litert",
    ),
    MODNET(
        label = "MODNet (Portrait & Hair)",
        description = "Smooth real-time portrait matte with fine hair transitions",
        isBundled = false,
        catalogModelId = "modnet_litert",
    ),
    UNISAL_SALIENCY(
        label = "UniSal Saliency (FP16)",
        description = "Predicts the main focal object the human eye looks at for auto-lighting",
        isBundled = false,
        catalogModelId = "unisal_saliency_fp16",
    ),
    HAIR_SEGMENTER(
        label = "MediaPipe Hair Seg",
        description = "Dedicated hair confidence mask for rim lighting & portrait bokeh",
        isBundled = false,
        catalogModelId = "mediapipe_hair_segmenter",
    ),
    MAGIC_TOUCH(
        label = "MagicTouch (Tap to Segment)",
        description = "Interactive tap-to-mask — isolate the exact object you tap (photo & video)",
        isBundled = false,
        catalogModelId = "mediapipe_magic_touch",
    ),
    ;

    fun isReady(context: Context): Boolean {
        if (isBundled) return true
        val id = catalogModelId ?: return false
        if (TfliteVisionModelRunner.isModelAvailable(context, id)) return true
        if (this == MAGIC_TOUCH) {
            return java.io.File(context.filesDir, "ai_models/mediapipe_magic_touch.task").isFile ||
                java.io.File(context.filesDir, "models/mediapipe_magic_touch.task").isFile
        }
        return false
    }

    fun next(): SubjectMaskBackend {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

enum class LiveDepthBackend(
    val label: String,
    val description: String,
    val isBundled: Boolean,
    val builtInModel: DepthModel.BuiltIn? = null,
    val catalogHint: String? = null,
) {
    AUTO_FAST(
        label = "Auto (Fast Only)",
        description = "Uses Depth Anything V3 / imported fast model; skips heavy Apple Depth Pro 2 on live preview",
        isBundled = true,
    ),
    SILHOUETTE_ONLY(
        label = "Silhouette 3D Only (Fastest)",
        description = "Zero depth-GPU overhead — fast 3D bevel normals from your segmentation mask",
        isBundled = true,
    ),
    DEPTH_ANYTHING_V3(
        label = "Depth Anything V3 (~52 MB)",
        description = "Fast GPU FP16 depth normals for smooth live lighting & bokeh",
        isBundled = false,
        builtInModel = DepthModel.DEPTH_ANYTHING_V3,
    ),
    APPLE_DEPTH_PRO_2(
        label = "Apple Depth Pro 2 (~185 MB, Heavy)",
        description = "504×896 still-photo model — best for Gallery bokeh; very slow (~45s startup) on live preview",
        isBundled = false,
        builtInModel = DepthModel.APPLE_DEPTH_PRO_2,
    ),
    METRIC3D_V2(
        label = "Metric3D v2 (FP16)",
        description = "Real metric 3D depth & surface normals for Studio Lighting",
        isBundled = false,
        catalogHint = "metric3d",
    ),
    TIPSV2_B14(
        label = "TIPSv2-B14 DPT (FP16)",
        description = "High-detail DPT monocular depth with sharp object boundaries",
        isBundled = false,
        catalogHint = "tipsv2",
    ),
    MIDAS_SMALL_256(
        label = "MiDaS Small 256 (FP16)",
        description = "Ultra-lightweight fast depth fallback for older or 4–6 GB RAM phones",
        isBundled = false,
        catalogHint = "midas",
    ),
    DEPTH_ANYTHING_V2(
        label = "Depth Anything V2 (Float)",
        description = "Imported monocular depth for Portrait Bokeh & Focus Zones",
        isBundled = false,
        catalogHint = "depth_anything_v2",
    ),
    ;

    fun isReady(context: Context): Boolean = when {
        this == AUTO_FAST || this == SILHOUETTE_ONLY -> true
        builtInModel != null -> DepthModelManager.isInstalled(context, builtInModel)
        catalogHint != null -> DepthModelManager.isImportedMatchInstalled(context, catalogHint)
        else -> false
    }

    fun next(): LiveDepthBackend {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

enum class DetectedScene(val label: String) {
    BALANCED("Balanced"),
    PORTRAIT("Portrait"),
    PET_ANIMAL("Pet / Animal"),
    FOOD("Food"),
    SUNSET_HDR("Sunset / HDR"),
    NIGHT_LOW_LIGHT("Night"),
    NATURE_SKY("Nature / Sky"),
    STREET_ARCH("Street / Arch"),
}

data class AutoSceneState(
    val scene: DetectedScene = DetectedScene.BALANCED,
    val rawLabel: String = "",
    val confidence: Float = 0f,
    val backend: SceneDetectorBackend = SceneDetectorBackend.ML_KIT_FAST,
)

/**
 * Lightweight on-device Auto Scene & Subject Classifier.
 * Identifies humans, pets/animals, food, sunsets, neon/night scenes, nature/sky, and
 * street/architecture at ~1 Hz (only when Auto Scene is ON) and maps each detected scene
 * to the strongest [CameraSoulProfile].
 */
class AutoSceneClassifier {
    private val _state = MutableStateFlow(AutoSceneState())
    val state: StateFlow<AutoSceneState> = _state.asStateFlow()

    private val labeler by lazy {
        runCatching {
            val opts = ImageLabelerOptions.Builder()
                .setConfidenceThreshold(0.42f)
                .build()
            ImageLabeling.getClient(opts)
        }.onFailure { err ->
            PLog.w(TAG, "ML Kit ImageLabeling unavailable, using math fallback: ${err.message}")
        }.getOrNull()
    }

    fun reset() {
        lastRunMs = 0L
        _state.value = _state.value.copy(
            scene = DetectedScene.BALANCED,
            rawLabel = "",
            confidence = 0f,
        )
    }

    private data class ExposureStats(
        val meanLuma: Float,
        val highlightRatio: Float,
        val shadowRatio: Float,
    )

    private fun analyzeExposureStats(bitmap: Bitmap): ExposureStats {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
            return ExposureStats(0.45f, 0f, 0f)
        }
        val stepX = (bitmap.width / 16).coerceAtLeast(1)
        val stepY = (bitmap.height / 16).coerceAtLeast(1)
        var sum = 0.0
        var hi = 0
        var sh = 0
        var n = 0
        var y = stepY / 2
        while (y < bitmap.height) {
            var x = stepX / 2
            while (x < bitmap.width) {
                val px = bitmap.getPixel(x, y)
                val r = ((px shr 16) and 0xFF) / 255f
                val g = ((px shr 8) and 0xFF) / 255f
                val b = (px and 0xFF) / 255f
                val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
                sum += luma
                if (luma > 0.90f) hi++
                if (luma < 0.08f) sh++
                n++
                x += stepX
            }
            y += stepY
        }
        if (n == 0) return ExposureStats(0.45f, 0f, 0f)
        return ExposureStats(
            meanLuma = (sum / n).toFloat(),
            highlightRatio = hi.toFloat() / n,
            shadowRatio = sh.toFloat() / n,
        )
    }

    private val busy = AtomicBoolean(false)
    private var lastRunMs = 0L

    fun setBackend(backend: SceneDetectorBackend) {
        _state.value = _state.value.copy(backend = backend)
    }

    fun classifyWithMath(
        highlightRatio: Float,
        shadowRatio: Float,
        hasFaceOrSubject: Boolean,
        isNight: Boolean,
        isVideo: Boolean,
    ): DetectedScene {
        val rec = SmartEngineSelector.recommend(
            highlightRatio = highlightRatio,
            shadowRatio = shadowRatio,
            hasFaceOrSubject = hasFaceOrSubject,
            isNight = isNight,
            isVideo = isVideo,
        )
        val scene = when {
            isNight -> DetectedScene.NIGHT_LOW_LIGHT
            highlightRatio > 0.12f -> DetectedScene.SUNSET_HDR
            hasFaceOrSubject -> DetectedScene.PORTRAIT
            rec.engine == RawRenderingEngine.Leica -> DetectedScene.STREET_ARCH
            else -> DetectedScene.BALANCED
        }
        _state.value = _state.value.copy(
            scene = scene,
            rawLabel = rec.reason,
            confidence = 1f,
        )
        return scene
    }

    /**
     * Classifies a live preview frame asynchronously (~1 Hz throttle). Safe against recycled bitmaps.
     * Calls [onSceneChanged] only when the top detected scene actually changes.
     */
    fun classifyPreviewBitmapAsync(
        bitmap: Bitmap,
        hasFaceOrSubject: Boolean,
        isNight: Boolean,
        context: Context? = null,
        onSceneChanged: (DetectedScene) -> Unit,
    ) {
        if (bitmap.isRecycled) return
        val stats = runCatching { analyzeExposureStats(bitmap) }.getOrElse { ExposureStats(0.45f, 0f, 0f) }
        val detectedNight = isNight || stats.meanLuma < 0.14f
        val backend = _state.value.backend
        if (backend == SceneDetectorBackend.HISTOGRAM_MATH) {
            val prev = _state.value.scene
            val scene = classifyWithMath(stats.highlightRatio, stats.shadowRatio, hasFaceOrSubject, detectedNight, false)
            if (scene != prev) onSceneChanged(scene)
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (now - lastRunMs < CLASSIFY_THROTTLE_MS) return
        if (!busy.compareAndSet(false, true)) return
        lastRunMs = now

        // Run real downloaded TFLite model when selected & installed.
        if (context != null && !backend.isBundled) {
            val modelId = backend.firstInstalledModelId(context)
            if (modelId != null) {
                try {
                    val (labels, topLabel, topConf) = when (backend) {
                        SceneDetectorBackend.EFFICIENTDET_OBJECTS -> {
                            val dets = TfliteVisionModelRunner.detectObjects(context, modelId, bitmap)
                            val top = dets.firstOrNull()
                            Triple(dets.map { it.label.lowercase() }, top?.label ?: "", top?.score ?: 0f)
                        }
                        else -> {
                            val res = TfliteVisionModelRunner.classifyScene(context, modelId, bitmap)
                            if (res != null) Triple(res.labels, res.topLabel, res.topConfidence)
                            else Triple(emptyList(), "", 0f)
                        }
                    }
                    if (labels.isNotEmpty() || detectedNight) {
                        val mapped = mapLabelsToScene(
                            labels = labels,
                            hasFaceOrSubject = hasFaceOrSubject,
                            isNight = detectedNight,
                        ).let { raw ->
                            if (raw == DetectedScene.BALANCED && stats.highlightRatio > 0.14f) {
                                DetectedScene.SUNSET_HDR
                            } else raw
                        }
                        val prevScene = _state.value.scene
                        _state.value = _state.value.copy(
                            scene = mapped,
                            rawLabel = topLabel.ifBlank { if (detectedNight) "Low Light" else "" },
                            confidence = if (topConf > 0f) topConf else if (detectedNight) 0.9f else 0f,
                        )
                        if (mapped != prevScene) {
                            onSceneChanged(mapped)
                        }
                        busy.set(false)
                        return
                    }
                } catch (err: Exception) {
                    PLog.w(TAG, "${backend.label} failed, falling back to ML Kit: ${err.message}")
                }
            }
        }

        val client = labeler ?: run {
            busy.set(false)
            val prev = _state.value.scene
            val scene = classifyWithMath(stats.highlightRatio, stats.shadowRatio, hasFaceOrSubject, detectedNight, false)
            if (scene != prev) onSceneChanged(scene)
            return
        }
        val safeCopy = runCatching { bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: run {
            busy.set(false)
            return
        }
        client.process(InputImage.fromBitmap(safeCopy, 0))
            .addOnSuccessListener { labels ->
                val best = labels.firstOrNull()
                val mapped = mapLabelsToScene(
                    labels = labels.map { it.text.lowercase() },
                    hasFaceOrSubject = hasFaceOrSubject,
                    isNight = detectedNight,
                ).let { raw ->
                    if (raw == DetectedScene.BALANCED && stats.highlightRatio > 0.14f) {
                        DetectedScene.SUNSET_HDR
                    } else raw
                }
                val prevScene = _state.value.scene
                _state.value = _state.value.copy(
                    scene = mapped,
                    rawLabel = best?.text ?: if (detectedNight) "Low Light" else "",
                    confidence = best?.confidence ?: if (detectedNight) 0.9f else 0f,
                )
                if (mapped != prevScene) {
                    onSceneChanged(mapped)
                }
            }
            .addOnFailureListener { err ->
                PLog.w(TAG, "ImageLabeling failed: ${err.message}")
            }
            .addOnCompleteListener {
                if (!safeCopy.isRecycled) safeCopy.recycle()
                busy.set(false)
            }
    }

    fun close() {
        runCatching { labeler?.close() }
    }

    companion object {
        private const val TAG = "AutoSceneClassifier"
        private const val CLASSIFY_THROTTLE_MS = 1000L

        fun mapLabelsToScene(
            labels: List<String>,
            hasFaceOrSubject: Boolean,
            isNight: Boolean,
        ): DetectedScene {
            fun anyMatch(vararg words: String): Boolean =
                labels.any { lbl -> words.any { w -> lbl.contains(w) } }
            return when {
                isNight || anyMatch("night", "dark", "neon", "concert", "stage", "firework") ->
                    DetectedScene.NIGHT_LOW_LIGHT
                anyMatch("sunset", "sunrise", "dusk", "sunlight", "cloud", "horizon") ->
                    DetectedScene.SUNSET_HDR
                anyMatch("dog", "cat", "bird", "pet", "animal", "horse", "wildlife", "fur", "puppy", "kitten") ->
                    DetectedScene.PET_ANIMAL
                anyMatch("food", "dish", "meal", "coffee", "dessert", "fruit", "drink", "restaurant") ->
                    DetectedScene.FOOD
                anyMatch("selfie", "portrait", "smile", "face", "person", "people", "human") || hasFaceOrSubject ->
                    DetectedScene.PORTRAIT
                anyMatch("plant", "flower", "tree", "forest", "grass", "mountain", "beach", "lake", "nature", "sky") ->
                    DetectedScene.NATURE_SKY
                anyMatch("building", "architecture", "street", "road", "city", "urban", "bridge") ->
                    DetectedScene.STREET_ARCH
                else -> DetectedScene.BALANCED
            }
        }

        fun profileForScene(scene: DetectedScene): CameraSoulProfile = when (scene) {
            DetectedScene.PORTRAIT -> CameraSoulProfile(
                id = "auto_portrait",
                name = "Auto Portrait",
                subtitle = "Canon skin tones · Natural Texture",
                engine = RawRenderingEngine.Canon,
                portraitTexture = NaturalPortraitTextureParams(skinEvenness = 0.18f, subjectDetailPop = 0.22f, skinToneHarmonize = 0.22f),
            )
            DetectedScene.PET_ANIMAL -> CameraSoulProfile(
                id = "auto_pet",
                name = "Auto Pet / Animal",
                subtitle = "HNCS color · crisp fur/feather micro-detail",
                engine = RawRenderingEngine.Hncs,
                portraitTexture = NaturalPortraitTextureParams(subjectDetailPop = 0.40f),
            )
            DetectedScene.FOOD -> CameraSoulProfile(
                id = "auto_food",
                name = "Auto Food",
                subtitle = "Apple Photonic warm appetizing tones",
                engine = RawRenderingEngine.ApplePhotonic,
            )
            DetectedScene.SUNSET_HDR -> CameraSoulProfile(
                id = "auto_sunset",
                name = "Auto Sunset / HDR",
                subtitle = "ACES 2.0 JMh · RGC highlight protection",
                engine = RawRenderingEngine.Aces2,
            )
            DetectedScene.NIGHT_LOW_LIGHT -> CameraSoulProfile(
                id = "auto_night",
                name = "Auto Night",
                subtitle = "Oppo LUMO×H · velvety night shadows",
                engine = RawRenderingEngine.OppoLumoHasselblad,
            )
            DetectedScene.NATURE_SKY -> CameraSoulProfile(
                id = "auto_nature",
                name = "Auto Nature",
                subtitle = "HNCS natural foliage & sky",
                engine = RawRenderingEngine.Hncs,
            )
            DetectedScene.STREET_ARCH -> CameraSoulProfile(
                id = "auto_street",
                name = "Auto Street",
                subtitle = "Leica micro-contrast · fine organic grain",
                engine = RawRenderingEngine.Leica,
                film = FilmEmulationParams(grainAmount = 0.10f),
            )
            DetectedScene.BALANCED -> CameraSoulProfile(
                id = "auto_balanced",
                name = "Auto Balanced",
                subtitle = "HNCS natural color · clean optics",
                engine = RawRenderingEngine.Hncs,
            )
        }
    }
}
