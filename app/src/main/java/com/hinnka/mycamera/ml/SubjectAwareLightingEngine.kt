package com.hinnka.mycamera.ml

import android.graphics.Bitmap
import android.graphics.RectF
import android.hardware.camera2.params.Face
import android.opengl.GLES30
import android.os.SystemClock
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import com.hinnka.mycamera.utils.PLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Dual-stage Subject Detector & Subject-Aware Auto-Lighting engine:
 * 1) Zero-cost hardware `CaptureResult.STATISTICS_FACES` every frame for instant bounds/centroid.
 * 2) Asynchronous Google ML Kit Subject Segmentation (`enableForegroundConfidenceMask()`)
 *    throttled to ~5 Hz on preview and full-res on final capture, uploaded as `GL_R8` (`uSubjectMask`).
 * 3) Clean fallback to face/center radial mask if Play Services is unavailable.
 */
class SubjectAwareLightingEngine {
    data class SubjectState(
        val hasSubject: Boolean = false,
        val centroidX: Float = 0.5f,
        val centroidY: Float = 0.45f,
        val bounds: RectF? = null,
        val autoSubjectLightEnabled: Boolean = false,
        val backgroundFalloff: Float = 0.35f,
        val usingMlKitMask: Boolean = false,
        val maskWidth: Int = 0,
        val maskHeight: Int = 0,
    )

    private val _state = MutableStateFlow(SubjectState())
    val state: StateFlow<SubjectState> = _state.asStateFlow()

    private val segmenter by lazy {
        runCatching {
            val opts = SubjectSegmenterOptions.Builder()
                .enableForegroundConfidenceMask()
                .build()
            SubjectSegmentation.getClient(opts)
        }.onFailure { err ->
            PLog.w(TAG, "ML Kit SubjectSegmentation unavailable, using fallback: ${err.message}")
        }.getOrNull()
    }

    private val busy = AtomicBoolean(false)
    private var lastRunMs = 0L
    private val maskLock = Any()
    private var reusableMaskBuffer: ByteBuffer? = null
    private var reusableMaskCapacity = 0
    private var reusableConfArray: FloatArray? = null
    private var reusableNormGrid: FloatArray? = null
    @Volatile
    private var latestMaskBytes: ByteBuffer? = null
    @Volatile
    private var latestMaskW = 0
    @Volatile
    private var latestMaskH = 0
    @Volatile
    private var latestMaskHasNormals = false
    @Volatile
    private var latestMaskHasDepthNormals = false
    @Volatile
    private var lastMlKitTimeMs = 0L
    @Volatile
    private var maskVersion = 0L
    private val uploadedMaskVersions = java.util.concurrent.ConcurrentHashMap<Int, Long>()

    private fun obtainMaskBuffer(byteCount: Int): ByteBuffer {
        val existing = reusableMaskBuffer
        if (existing != null && reusableMaskCapacity == byteCount) {
            existing.clear()
            return existing
        }
        return ByteBuffer.allocateDirect(byteCount).also {
            reusableMaskBuffer = it
            reusableMaskCapacity = byteCount
        }
    }

    private fun obtainFloatArray(current: FloatArray?, size: Int, isConf: Boolean): FloatArray {
        if (current != null && current.size == size) return current
        return FloatArray(size).also {
            if (isConf) reusableConfArray = it else reusableNormGrid = it
        }
    }

    fun setAutoSubjectLightEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(autoSubjectLightEnabled = enabled)
    }

    fun setBackgroundFalloff(falloff: Float) {
        _state.value = _state.value.copy(backgroundFalloff = falloff.coerceIn(0f, 1f))
    }

    /** Zero-cost per-frame hardware face update for instant AE bias & Light Orb anchoring. */
    fun updateFromHardwareFaces(
        faces: Array<Face>?,
        activeArrayWidth: Int,
        activeArrayHeight: Int,
        sensorOrientation: Int = 90,
        mirrorHorizontal: Boolean = false,
    ) {
        val primary = faces?.maxByOrNull { it.bounds.width() * it.bounds.height() }
        if (primary == null || activeArrayWidth <= 0 || activeArrayHeight <= 0) {
            val prev = _state.value
            if (prev.hasSubject && !prev.usingMlKitMask) {
                _state.value = prev.copy(hasSubject = false, bounds = null)
            }
            return
        }
        val normOri = (sensorOrientation % 360 + 360) % 360
        fun mapPoint(x: Float, y: Float): Pair<Float, Float> {
            val (rx, ry) = when (normOri) {
                90 -> (1f - y) to x
                270 -> y to (1f - x)
                180 -> (1f - x) to (1f - y)
                else -> x to y
            }
            val sx = if (mirrorHorizontal) (1f - rx).coerceIn(0f, 1f) else rx.coerceIn(0f, 1f)
            return sx to ry.coerceIn(0f, 1f)
        }
        val nxRaw = (primary.bounds.centerX().toFloat() / activeArrayWidth).coerceIn(0f, 1f)
        val nyRaw = (primary.bounds.centerY().toFloat() / activeArrayHeight).coerceIn(0f, 1f)
        val (screenX, screenY) = mapPoint(nxRaw, nyRaw)
        val lRaw = (primary.bounds.left.toFloat() / activeArrayWidth).coerceIn(0f, 1f)
        val tRaw = (primary.bounds.top.toFloat() / activeArrayHeight).coerceIn(0f, 1f)
        val rRaw = (primary.bounds.right.toFloat() / activeArrayWidth).coerceIn(0f, 1f)
        val bRaw = (primary.bounds.bottom.toFloat() / activeArrayHeight).coerceIn(0f, 1f)
        val p1 = mapPoint(lRaw, tRaw)
        val p2 = mapPoint(rRaw, bRaw)
        val rect = RectF(
            minOf(p1.first, p2.first),
            minOf(p1.second, p2.second),
            maxOf(p1.first, p2.first),
            maxOf(p1.second, p2.second),
        )
        _state.value = _state.value.copy(
            hasSubject = true,
            centroidX = screenX,
            centroidY = screenY,
            bounds = rect,
        )
    }

    /**
     * Runs ML Kit foreground confidence mask asynchronously (throttled to ~5 Hz for preview,
     * unthrottled when [forceFullCapture] is true). Detects ANY prominent foreground object
     * (people, pets, products, food, plants, vehicles) — not only faces.
     */
    fun processPreviewBitmapAsync(bitmap: Bitmap, forceFullCapture: Boolean = false) {
        val client = segmenter ?: return
        if (bitmap.isRecycled) return
        val now = SystemClock.elapsedRealtime()
        if (!forceFullCapture && now - lastRunMs < PREVIEW_THROTTLE_MS) return
        if (!busy.compareAndSet(false, true)) return
        lastRunMs = now
        val safeCopy = runCatching {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        }.getOrNull() ?: run {
            busy.set(false)
            return
        }
        // Snapshot dimensions from safeCopy BEFORE async call so caller can safely recycle `bitmap`.
        val w = safeCopy.width
        val h = safeCopy.height
        try {
            val inputImage = InputImage.fromBitmap(safeCopy, 0)
            client.process(inputImage)
                .addOnSuccessListener { result ->
                    try {
                        val confBuffer = result.foregroundConfidenceMask ?: return@addOnSuccessListener
                        val total = w * h
                        if (total <= 0) return@addOnSuccessListener
                        confBuffer.rewind()
                        val confValues = synchronized(maskLock) {
                            obtainFloatArray(reusableConfArray, total, isConf = true).also { arr ->
                                for (i in 0 until total) {
                                    arr[i] = if (confBuffer.hasRemaining()) confBuffer.get().coerceIn(0f, 1f) else 0f
                                }
                            }
                        }
                        applyMaskValues(confValues, w, h)
                    } catch (oom: OutOfMemoryError) {
                        PLog.w(TAG, "OOM skipped during SubjectSegmentation mask update: ${oom.message}")
                    } catch (err: Exception) {
                        PLog.w(TAG, "SubjectSegmentation mask update failed: ${err.message}")
                    }
                }
                .addOnFailureListener { err ->
                    PLog.w(TAG, "SubjectSegmentation inference failed: ${err.message}")
                }
                .addOnCompleteListener {
                    if (!safeCopy.isRecycled) safeCopy.recycle()
                    busy.set(false)
                }
        } catch (err: Exception) {
            if (!safeCopy.isRecycled) safeCopy.recycle()
            busy.set(false)
            PLog.w(TAG, "SubjectSegmentation launch failed: ${err.message}")
        }
    }

    /**
     * Uploads a foreground mask produced by a downloaded TFLite segmentation model
     * (`deeplab_v3_seg` or `selfie_multiclass_256`) using the exact same reusable
     * RGBA8 buffer, Sobel 3D bevel normals, and depth-normal preservation.
     */
    fun updateFromExternalMask(mask: FloatArray, w: Int, h: Int) {
        if (w <= 0 || h <= 0 || mask.size < w * h) return
        try {
            applyMaskValues(mask, w, h)
        } catch (oom: OutOfMemoryError) {
            PLog.w(TAG, "OOM skipped during external mask update: ${oom.message}")
        } catch (err: Exception) {
            PLog.w(TAG, "External mask update failed: ${err.message}")
        }
    }

    /**
     * Anchors the subject centroid onto the top detected object box (EfficientDet) when
     * no segmentation mask is active yet (pets, food, cars, products, etc.).
     */
    fun updateFromDetectedObjects(objects: List<DetectedObjectBox>) {
        val top = objects.maxByOrNull { it.score * (it.rect.width() * it.rect.height()).coerceAtLeast(0.05f) }
            ?: return
        val prev = _state.value
        _state.value = if (prev.usingMlKitMask) {
            prev.copy(hasSubject = true, bounds = top.rect)
        } else {
            prev.copy(
                hasSubject = true,
                centroidX = top.rect.centerX().coerceIn(0f, 1f),
                centroidY = top.rect.centerY().coerceIn(0f, 1f),
                bounds = top.rect,
            )
        }
    }

    private fun applyMaskValues(confValues: FloatArray, w: Int, h: Int) {
        val total = w * h
        var sumX = 0.0
        var sumY = 0.0
        var sumW = 0.0
        synchronized(maskLock) {
            for (y in 0 until h) {
                val row = y * w
                for (x in 0 until w) {
                    val c = confValues[row + x]
                    if (c > 0.35f) {
                        sumX += x * c
                        sumY += y * c
                        sumW += c
                    }
                }
            }
            // Reuse direct ByteBuffer (zero per-frame native/GC churn on 6 GB RAM phones).
            // Upload vertically flipped to match OpenGL's bottom-up (v=0 at bottom) UV space.
            val existing = latestMaskBytes
            val keepDepthNormals = latestMaskHasDepthNormals && existing != null && latestMaskW == w && latestMaskH == h
            // Never let a lower-res ML Kit / DeepLab segmentation mask overwrite real Depth Model
            // 3D normals & foreground object mask just because resolutions differ.
            if (latestMaskHasDepthNormals && existing != null && (latestMaskW != w || latestMaskH != h)) {
                return
            }
            val rgba = obtainMaskBuffer(total * 4)
            val relief = 4.5f
            fun sampleConf(sx: Int, sy: Int): Float =
                confValues[sy.coerceIn(0, h - 1) * w + sx.coerceIn(0, w - 1)]

            if (keepDepthNormals && existing != null) {
                existing.rewind()
                for (glY in 0 until h) {
                    val srcY = h - 1 - glY
                    val srcRow = srcY * w
                    for (x in 0 until w) {
                        val idx = (glY * w + x) * 4
                        val depthFg = existing.get(idx).toInt() and 0xFF
                        val mlC = (confValues[srcRow + x] * 255f).toInt().coerceIn(0, 255)
                        // Preserve Depth Model foreground mask for non-person 3D objects (charger, mug, flower)
                        // while still honoring ML Kit / DeepLab person masks where confident.
                        val combined = maxOf(mlC, depthFg).coerceIn(0, 255).toByte()
                        rgba.put(combined)
                        rgba.put(existing.get(idx + 1))
                        rgba.put(existing.get(idx + 2))
                        rgba.put(existing.get(idx + 3))
                    }
                }
            } else {
                // Compute smooth 3D bevel normals directly from the foreground silhouette so
                // Virtual Lighting Studio has real 3D lighting & Norm overlay even WITHOUT a depth model!
                for (glY in 0 until h) {
                    val y = h - 1 - glY
                    for (x in 0 until w) {
                        val c = confValues[y * w + x]
                        val gx = (
                            (sampleConf(x + 1, y - 1) + 2f * sampleConf(x + 1, y) + sampleConf(x + 1, y + 1)) -
                                (sampleConf(x - 1, y - 1) + 2f * sampleConf(x - 1, y) + sampleConf(x - 1, y + 1))
                            ) * 0.25f * relief
                        val gy = (
                            (sampleConf(x - 1, y + 1) + 2f * sampleConf(x, y + 1) + sampleConf(x + 1, y + 1)) -
                                (sampleConf(x - 1, y - 1) + 2f * sampleConf(x, y - 1) + sampleConf(x + 1, y - 1))
                            ) * 0.25f * relief
                        var nx = -gx
                        var ny = gy
                        var nz = 1.0f
                        val invLen = 1.0f / kotlin.math.sqrt(nx * nx + ny * ny + nz * nz)
                        nx *= invLen; ny *= invLen; nz *= invLen
                        rgba.put((c * 255f).toInt().coerceIn(0, 255).toByte())
                        rgba.put(((nx * 0.5f + 0.5f) * 255f).toInt().coerceIn(0, 255).toByte())
                        rgba.put(((ny * 0.5f + 0.5f) * 255f).toInt().coerceIn(0, 255).toByte())
                        rgba.put(((nz * 0.5f + 0.5f) * 255f).toInt().coerceIn(0, 255).toByte())
                    }
                }
                latestMaskHasDepthNormals = false
            }
            rgba.flip()
            latestMaskBytes = rgba
            latestMaskW = w
            latestMaskH = h
            latestMaskHasNormals = true
            maskVersion++
        }
        lastMlKitTimeMs = SystemClock.elapsedRealtime()
        if (sumW > 10.0) {
            _state.value = _state.value.copy(
                hasSubject = true,
                centroidX = (sumX / (sumW * w)).toFloat().coerceIn(0f, 1f),
                centroidY = (sumY / (sumW * h)).toFloat().coerceIn(0f, 1f),
                usingMlKitMask = true,
                maskWidth = w,
                maskHeight = h,
            )
        }
    }

    /**
     * Uploads a normalized [RelativeDepthMap] (disparity, higher = closer) into the
     * shared `GL_R8` `uSubjectMask` buffer so any installed or imported `.tflite` depth
     * model drives live viewfinder bokeh and subject separation directly.
     */
    fun updateFromDepthMap(depthMap: RelativeDepthMap) {
        val w = depthMap.width
        val h = depthMap.height
        val values = depthMap.values
        if (w <= 0 || h <= 0 || values.isEmpty()) return
        try {
            var minVal = Float.POSITIVE_INFINITY
            var maxVal = Float.NEGATIVE_INFINITY
            for (v in values) {
                if (!v.isFinite()) continue
                if (v < minVal) minVal = v
                if (v > maxVal) maxVal = v
            }
            val span = (maxVal - minVal).takeIf { it.isFinite() && it > 1e-5f } ?: return
            var sumX = 0.0
            var sumY = 0.0
            var sumW = 0.0
            synchronized(maskLock) {
                val normGrid = obtainFloatArray(reusableNormGrid, w * h, isConf = false)
                for (y in 0 until h) {
                    val rowOffset = y * w
                    for (x in 0 until w) {
                        val raw = values[rowOffset + x]
                        val norm = if (raw.isFinite()) ((raw - minVal) / span).coerceIn(0f, 1f) else 0f
                        normGrid[rowOffset + x] = norm
                        val fg = (norm * norm * (3f - 2f * norm)).coerceIn(0f, 1f)
                        if (fg > 0.55f) {
                            sumX += x * fg
                            sumY += y * fg
                            sumW += fg
                        }
                    }
                }
                // Pack RGBA8 into reusable buffer: R = foreground confidence, G/B/A = Sobel 3D surface normals.
                val rgba = obtainMaskBuffer(w * h * 4)
                val relief = 6.0f
                fun sample(sx: Int, sy: Int): Float =
                    normGrid[sy.coerceIn(0, h - 1) * w + sx.coerceIn(0, w - 1)]
                for (glY in 0 until h) {
                    val y = h - 1 - glY // Flip top-down Bitmap rows into bottom-up OpenGL texture coordinates
                    for (x in 0 until w) {
                        val norm = normGrid[y * w + x]
                        val fg = (norm * norm * (3f - 2f * norm)).coerceIn(0f, 1f)
                        val gx = (
                            (sample(x + 1, y - 1) + 2f * sample(x + 1, y) + sample(x + 1, y + 1)) -
                                (sample(x - 1, y - 1) + 2f * sample(x - 1, y) + sample(x - 1, y + 1))
                            ) * 0.25f * relief
                        val gy = (
                            (sample(x - 1, y + 1) + 2f * sample(x, y + 1) + sample(x + 1, y + 1)) -
                                (sample(x - 1, y - 1) + 2f * sample(x, y - 1) + sample(x + 1, y - 1))
                            ) * 0.25f * relief
                        var nx = -gx
                        var ny = gy // Inverted because GL +v points up while Bitmap +y points down
                        var nz = 1.0f
                        val invLen = 1.0f / kotlin.math.sqrt(nx * nx + ny * ny + nz * nz)
                        nx *= invLen; ny *= invLen; nz *= invLen
                        rgba.put((fg * 255f).toInt().coerceIn(0, 255).toByte())
                        rgba.put(((nx * 0.5f + 0.5f) * 255f).toInt().coerceIn(0, 255).toByte())
                        rgba.put(((ny * 0.5f + 0.5f) * 255f).toInt().coerceIn(0, 255).toByte())
                        rgba.put(((nz * 0.5f + 0.5f) * 255f).toInt().coerceIn(0, 255).toByte())
                    }
                }
                rgba.flip()
                latestMaskBytes = rgba
                latestMaskW = w
                latestMaskH = h
                latestMaskHasNormals = true
                latestMaskHasDepthNormals = true
                maskVersion++
            }
            val prev = _state.value
            _state.value = prev.copy(
                hasSubject = sumW > 8.0 || prev.hasSubject,
                centroidX = if (sumW > 8.0) (sumX / (sumW * w)).toFloat().coerceIn(0f, 1f) else prev.centroidX,
                centroidY = if (sumW > 8.0) (sumY / (sumW * h)).toFloat().coerceIn(0f, 1f) else prev.centroidY,
                usingMlKitMask = true,
                maskWidth = w,
                maskHeight = h,
            )
        } catch (oom: OutOfMemoryError) {
            PLog.w(TAG, "OOM skipped during depth normal pack: ${oom.message}")
        }
    }

    data class MaskSnapshot(val mask: FloatArray, val width: Int, val height: Int)

    fun getMaskVersion(): Long = maskVersion

    /**
     * Returns a top-down (Bitmap-space, v=0 at top) copy of the latest foreground/object
     * confidence mask (0..1), or null if no mask is currently ready.
     */
    fun copyLatestMaskSnapshot(): MaskSnapshot? = synchronized(maskLock) {
        val bytes = latestMaskBytes ?: return null
        val w = latestMaskW
        val h = latestMaskH
        if (w <= 0 || h <= 0) return null
        val out = FloatArray(w * h)
        for (y in 0 until h) {
            val glY = h - 1 - y // Convert bottom-up GL row back to top-down Bitmap row
            val rowOff = glY * w
            val dstOff = y * w
            for (x in 0 until w) {
                val r = bytes.get((rowOff + x) * 4).toInt() and 0xFF
                out[dstOff + x] = r / 255f
            }
        }
        MaskSnapshot(out, w, h)
    }

    /** Clears the uploaded foreground/depth mask (e.g. when live depth bokeh is disabled). */
    fun clearMask() {
        synchronized(maskLock) {
            latestMaskBytes = null
            latestMaskW = 0
            latestMaskH = 0
            latestMaskHasNormals = false
            latestMaskHasDepthNormals = false
            maskVersion++
            uploadedMaskVersions.clear()
        }
        _state.value = _state.value.copy(
            usingMlKitMask = false,
            maskWidth = 0,
            maskHeight = 0,
        )
    }

    /** Uploads latest foreground confidence mask into an `RGBA8` texture (`uSubjectMask`) on GL thread. */
    fun uploadMaskTextureIfDirty(textureId: Int): Boolean {
        if (textureId == 0) return false
        val version = maskVersion
        if (version == 0L || uploadedMaskVersions[textureId] == version) return false
        synchronized(maskLock) {
            val bytes = latestMaskBytes ?: return false
            val w = latestMaskW
            val h = latestMaskH
            if (w <= 0 || h <= 0) return false
            bytes.rewind()
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
            GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0,
                GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, bytes,
            )
            GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 4)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            uploadedMaskVersions[textureId] = version
            return true
        }
    }

    /** Binds the `uSubjectMask` texture unit and subject-aware lighting uniforms on the GL thread. */
    fun bindMaskAndUniforms(program: Int, textureId: Int, textureUnit: Int = 7) {
        val s = _state.value
        val (hasBytes, hasNormals) = synchronized(maskLock) {
            (latestMaskBytes != null) to latestMaskHasNormals
        }
        val hasActiveMask = s.usingMlKitMask && textureId != 0 && hasBytes
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + textureUnit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, if (hasActiveMask) textureId else 0)
        if (hasActiveMask) {
            uploadMaskTextureIfDirty(textureId)
        }
        val loc = com.hinnka.mycamera.lut.GlUniformCache::loc
        GLES30.glUniform1i(loc(program, "uSubjectMask"), textureUnit)
        GLES30.glUniform1f(loc(program, "uSubjectMaskEnabled"), if (hasActiveMask) 1f else 0f)
        GLES30.glUniform1f(loc(program, "uNormalMapEnabled"), if (hasActiveMask && hasNormals) 1f else 0f)
        // Convert screen-space top-down centroidY to OpenGL bottom-up UV coordinate.
        GLES30.glUniform2f(loc(program, "uSubjectCentroid"), s.centroidX, 1f - s.centroidY)
        GLES30.glUniform1f(
            loc(program, "uSubjectBgFalloff"),
            if (s.autoSubjectLightEnabled) s.backgroundFalloff else 0f,
        )
    }

    fun close() {
        runCatching { segmenter?.close() }
    }

    companion object {
        private const val TAG = "SubjectAwareLighting"
        private const val PREVIEW_THROTTLE_MS = 320L // ~3 Hz live ML Kit (GPU renders mesh & lighting at full 60/120 Hz)

        val GLSL_UNIFORMS = """
            uniform sampler2D uSubjectMask;
            uniform float uSubjectMaskEnabled;
            uniform float uNormalMapEnabled;
            uniform vec2 uSubjectCentroid;
            uniform float uSubjectBgFalloff;
        """.trimIndent()

        val GLSL_FUNCTIONS = """
            float sampleSubjectConfidence(vec2 uv) {
                if (uSubjectMaskEnabled > 0.5) {
                    return texture(uSubjectMask, uv).r;
                }
                return 0.0;
            }

            vec3 applySubjectAwareSeparation(vec3 linearRgb, vec2 uv, float keyLift, float rimBoost) {
                if (uSubjectMaskEnabled <= 0.5) return linearRgb;
                float mask = sampleSubjectConfidence(uv);
                float bgGain = 1.0 - clamp(uSubjectBgFalloff, 0.0, 0.85) * (1.0 - mask);
                float fgGain = 1.0 + keyLift * mask;
                return max(linearRgb * (bgGain * fgGain), vec3(0.0));
            }
        """.trimIndent()
    }
}
