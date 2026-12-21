package com.hinnka.mycamera.ml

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

enum class SceneDetectorBackend(val label: String, val description: String) {
    ML_KIT_FAST("ML Kit Fast", "Built-in offline 400+ scene & object classifier (~15ms)"),
    EFFICIENTNET_LITE0("EfficientNet-Lite0", "~5 MB LiteRT 1,000-class object classifier (fallback: ML Kit until imported)"),
    MOBILENET_V4_SMALL("MobileNetV4-Small", "~10 MB edge NPU/GPU backbone (fallback: ML Kit until imported)"),
    PLACES365("Places365", "~45 MB 365-environment recognizer: beach, cafe, forest, street (fallback: ML Kit until imported)"),
    MOBILECLIP2("MobileCLIP2", "~150 MB zero-shot any-prompt scene matcher (fallback: ML Kit until imported)"),
    HISTOGRAM_MATH("Pure Math", "Zero-ML histogram + subject fallback (instant, zero battery)"),
    ;

    fun next(): SceneDetectorBackend {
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
                .setConfidenceThreshold(0.55f)
                .build()
            ImageLabeling.getClient(opts)
        }.onFailure { err ->
            PLog.w(TAG, "ML Kit ImageLabeling unavailable, using math fallback: ${err.message}")
        }.getOrNull()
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
        onSceneChanged: (DetectedScene) -> Unit,
    ) {
        if (bitmap.isRecycled) return
        val backend = _state.value.backend
        if (backend == SceneDetectorBackend.HISTOGRAM_MATH) {
            val scene = classifyWithMath(0f, 0f, hasFaceOrSubject, isNight, false)
            onSceneChanged(scene)
            return
        }
        val client = labeler ?: return
        val now = SystemClock.elapsedRealtime()
        if (now - lastRunMs < CLASSIFY_THROTTLE_MS) return
        if (!busy.compareAndSet(false, true)) return
        lastRunMs = now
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
                    isNight = isNight,
                )
                val prevScene = _state.value.scene
                _state.value = _state.value.copy(
                    scene = mapped,
                    rawLabel = best?.text ?: "",
                    confidence = best?.confidence ?: 0f,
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
                subtitle = "Canon skin tones · Natural Texture · Helios swirl",
                engine = RawRenderingEngine.Canon,
                portraitTexture = NaturalPortraitTextureParams.NATURAL_PRO,
                bokehProfile = OpticalBokehProfile.SWIRLY_HELIOS,
            )
            DetectedScene.PET_ANIMAL -> CameraSoulProfile(
                id = "auto_pet",
                name = "Auto Pet / Animal",
                subtitle = "HNCS color · crisp fur/feather micro-detail",
                engine = RawRenderingEngine.Hncs,
                portraitTexture = NaturalPortraitTextureParams(subjectDetailPop = 0.45f),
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
                subtitle = "Oppo LUMO×H · velvety shadows · low-light lift",
                engine = RawRenderingEngine.OppoLumoHasselblad,
                enableZeroDce = true,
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
