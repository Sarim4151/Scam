package com.hinnka.mycamera.utils

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.Signature
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow

data class ComputationalExtrasConfig(
    val graduatedNdEnabled: Boolean = false,
    val graduatedNdStops: Float = 2.0f,
    val graduatedNdHorizon: Float = 0.45f,
    val preReleaseEnabled: Boolean = false,
    val focusBreathingCompEnabled: Boolean = false,
    val bestTakePickerEnabled: Boolean = false,
    val signedProvenanceEnabled: Boolean = false,
)

object ComputationalExtrasStore {
    private val _state = MutableStateFlow(ComputationalExtrasConfig())
    val state: StateFlow<ComputationalExtrasConfig> = _state.asStateFlow()

    fun update(transform: (ComputationalExtrasConfig) -> ComputationalExtrasConfig) {
        _state.value = transform(_state.value)
    }
}

/**
 * Software computational photography extras:
 * 1) Live Graduated ND (split-horizon exponential attenuation)
 * 2) Pre-Release / Pro Capture dynamic-RAM ring buffer
 * 3) Focus Breathing Compensation scale math
 * 4) Best Take sharpness & exposure burst scorer
 * 5) C2PA-style Android Keystore ECDSA signed provenance manifest
 */
object ComputationalExtras {

    /** Applies an OM System-style soft split-horizon graduated ND filter above [horizonFrac]. */
    fun applyGraduatedNd(
        source: Bitmap,
        horizonFrac: Float = 0.45f,
        stops: Float = 2.0f,
        feather: Float = 0.16f,
    ): Bitmap? {
        if (source.isRecycled) return null
        val w = source.width
        val h = source.height
        if (w < 4 || h < 4) return null
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        val topGain = 2.0.pow(-stops.coerceIn(0.5f, 4.0f).toDouble()).toFloat()
        val f = feather.coerceIn(0.05f, 0.35f)
        for (y in 0 until h) {
            val ny = y.toFloat() / (h - 1).coerceAtLeast(1)
            val t = ((horizonFrac - ny + f * 0.5f) / f).coerceIn(0f, 1f)
            val smooth = t * t * (3f - 2f * t)
            val gain = 1f + (topGain - 1f) * smooth
            if (gain >= 0.999f) continue
            val row = y * w
            for (x in 0 until w) {
                val c = px[row + x]
                val r = (((c shr 16) and 0xFF) * gain).toInt().coerceIn(0, 255)
                val g = (((c shr 8) and 0xFF) * gain).toInt().coerceIn(0, 255)
                val b = ((c and 0xFF) * gain).toInt().coerceIn(0, 255)
                px[row + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
            it.setPixels(px, 0, w, 0, 0, w, h)
        }
    }

    /**
     * Smooth crop-scale multiplier (1.00..1.08) to cancel subtle FOV zoom-pumping during
     * video focus pulls.
     */
    fun computeFocusBreathingScale(focusDistanceDiopters: Float, strength: Float = 1.0f): Float {
        val norm = (focusDistanceDiopters / 10f).coerceIn(0f, 1f)
        return 1f + 0.08f * norm * strength.coerceIn(0f, 1.5f)
    }

    /** Scores a bitmap by Laplacian-like edge energy and balanced midtone exposure. */
    fun scoreFrameQuality(bmp: Bitmap): Float {
        if (bmp.isRecycled || bmp.width < 16 || bmp.height < 16) return 0f
        val w = bmp.width
        val h = bmp.height
        val step = maxOf(1, minOf(w, h) / 64)
        var edgeSum = 0.0
        var lumaSum = 0.0
        var count = 0
        var y = step
        while (y < h - step) {
            var x = step
            while (x < w - step) {
                val c = bmp.getPixel(x, y)
                val r = bmp.getPixel(x + step, y)
                val d = bmp.getPixel(x, y + step)
                val lc = (c shr 8) and 0xFF
                val lr = (r shr 8) and 0xFF
                val ld = (d shr 8) and 0xFF
                edgeSum += abs(lr - lc) + abs(ld - lc)
                lumaSum += lc
                count++
                x += step
            }
            y += step
        }
        if (count == 0) return 0f
        val avgEdge = (edgeSum / count).toFloat()
        val avgLuma = (lumaSum / count).toFloat() / 255f
        val exposurePenalty = abs(avgLuma - 0.48f) * 40f
        return avgEdge - exposurePenalty
    }

    /** Picks the index of the sharpest, best-exposed frame from a burst. */
    fun pickBestBurstIndex(frames: List<Bitmap>): Int {
        if (frames.isEmpty()) return -1
        var bestIdx = 0
        var bestScore = Float.NEGATIVE_INFINITY
        frames.forEachIndexed { idx, bmp ->
            val s = scoreFrameQuality(bmp)
            if (s > bestScore) {
                bestScore = s
                bestIdx = idx
            }
        }
        return bestIdx
    }

    /** Rolling RAM ring buffer for Pro Capture / Pre-Release buffering. */
    class PreReleaseRingBuffer(private val capacity: Int = 8) {
        private val lock = Any()
        private val frames = ArrayDeque<Bitmap>()

        fun push(frame: Bitmap) {
            if (frame.isRecycled) return
            synchronized(lock) {
                while (frames.size >= capacity) {
                    val evicted = frames.removeFirst()
                    if (!evicted.isRecycled) evicted.recycle()
                }
                frames.addLast(frame)
            }
        }

        fun drainAll(): List<Bitmap> = synchronized(lock) {
            val out = frames.toList()
            frames.clear()
            out
        }

        fun clear() = synchronized(lock) {
            frames.forEach { if (!it.isRecycled) it.recycle() }
            frames.clear()
        }
    }

    private const val KEY_ALIAS = "scam_provenance_ecdsa_v1"

    /**
     * Signs a photo's SHA-256 hash & capture metadata using an Android Keystore ECDSA key
     * (C2PA-style software provenance proof) and saves a JSON manifest to Downloads/Scam_Provenance/.
     */
    fun signCaptureProvenanceManifest(
        context: Context,
        photoFile: File,
        engineName: String,
    ): String? {
        if (!photoFile.exists() || photoFile.length() <= 0L) return null
        return runCatching {
            val sha256 = MessageDigest.getInstance("SHA-256").let { md ->
                photoFile.inputStream().use { input ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        md.update(buf, 0, n)
                    }
                }
                md.digest().joinToString("") { "%02x".format(it) }
            }
            val stamp = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())
            val payload = "scam_c2pa|$sha256|$stamp|$engineName|${Build.MODEL}"
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (!ks.containsAlias(KEY_ALIAS)) {
                val kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
                kpg.initialize(
                    KeyGenParameterSpec.Builder(
                        KEY_ALIAS,
                        KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY,
                    )
                        .setDigests(KeyProperties.DIGEST_SHA256)
                        .build(),
                )
                kpg.generateKeyPair()
            }
            val privateKey = ks.getKey(KEY_ALIAS, null) as java.security.PrivateKey
            val sig = Signature.getInstance("SHA256withECDSA").apply {
                initSign(privateKey)
                update(payload.toByteArray(Charsets.UTF_8))
            }.sign()
            val sigB64 = Base64.encodeToString(sig, Base64.NO_WRAP)
            val json = """
                {
                  "schema": "scam.provenance.v1",
                  "file": "${photoFile.name}",
                  "sha256": "$sha256",
                  "capturedAtUtc": "$stamp",
                  "engine": "$engineName",
                  "device": "${Build.MANUFACTURER} ${Build.MODEL}",
                  "algorithm": "SHA256withECDSA (AndroidKeyStore)",
                  "signature": "$sigB64"
                }
            """.trimIndent()
            PublicExportHelper.saveTextToDownloads(
                context = context,
                subDir = "Scam_Provenance",
                fileName = "${photoFile.nameWithoutExtension}.c2pa_manifest.json",
                content = json,
            )
        }.getOrNull()
    }
}
