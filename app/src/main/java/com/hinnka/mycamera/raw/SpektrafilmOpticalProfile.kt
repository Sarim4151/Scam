package com.hinnka.mycamera.raw

import android.content.Context
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Optical material/geometry profile used by SpektraFilm's spatial finishing stage.
 * Values are explicit model inputs, not claims of measured calibration. A profile can be
 * replaced by measured stock/lens/scanner data without changing the renderer contract.
 */
internal data class SpektrafilmOpticalProfile(
    val filmBaseThicknessMm: Float = 0.13f,
    val filmBaseRefractiveIndex: Float = 1.48f,
    val imageScalePixelsPerMm: Float = 30f,
    val halationOpticalDepth: Float = 0.72f,
    val halationAngularExponent: Float = 1.6f,
    val halationDiffuseShare: Float = 0.18f,
    val halationDiffuseSigmaMm: Float = 0.025f,
    val halationBounceRetention: Float = 0.24f,
    val diffusionParticleRadiusUm: Float = 12f,
    val diffusionParticleSpread: Float = 0.45f,
    val diffusionInteractedFraction: Float = 0.19f,
    val diffusionAlbedo: Float = 0.92f,
    val cameraPsfSigmaPixels: Float = 0.42f,
    val enlargerPsfSigmaPixels: Float = 0.35f,
    val scannerPsfSigmaPixels: Float = 0.55f,
    val calibrationStatus: String = "estimated",
) {
    fun normalized(): SpektrafilmOpticalProfile = copy(
        filmBaseThicknessMm = filmBaseThicknessMm.finiteClamp(0.02f, 0.5f),
        filmBaseRefractiveIndex = filmBaseRefractiveIndex.finiteClamp(1.01f, 2.2f),
        imageScalePixelsPerMm = imageScalePixelsPerMm.finiteClamp(1f, 500f),
        halationOpticalDepth = halationOpticalDepth.finiteClamp(0f, 4f),
        halationAngularExponent = halationAngularExponent.finiteClamp(0f, 8f),
        halationDiffuseShare = halationDiffuseShare.finiteClamp(0f, 1f),
        halationDiffuseSigmaMm = halationDiffuseSigmaMm.finiteClamp(0f, 0.5f),
        halationBounceRetention = halationBounceRetention.finiteClamp(0f, 0.95f),
        diffusionParticleRadiusUm = diffusionParticleRadiusUm.finiteClamp(0.1f, 100f),
        diffusionParticleSpread = diffusionParticleSpread.finiteClamp(0.05f, 1.5f),
        diffusionInteractedFraction = diffusionInteractedFraction.finiteClamp(0f, 1f),
        diffusionAlbedo = diffusionAlbedo.finiteClamp(0f, 1f),
        cameraPsfSigmaPixels = cameraPsfSigmaPixels.finiteClamp(0f, 8f),
        enlargerPsfSigmaPixels = enlargerPsfSigmaPixels.finiteClamp(0f, 8f),
        scannerPsfSigmaPixels = scannerPsfSigmaPixels.finiteClamp(0f, 8f),
    )

    /** Film-base round-trip geometry from Fotufilm's FilmBase.haloRadiusMM(). */
    fun halationRadiusPixels(): Float {
        val p = normalized()
        val criticalAngle = asin(1f / p.filmBaseRefractiveIndex)
        val angularMoment = ((p.halationAngularExponent + 1f) / (p.halationAngularExponent + 2f))
            .coerceIn(0.25f, 1f)
        val geometricRadiusMm = 2f * p.filmBaseThicknessMm * tan(criticalAngle) * angularMoment
        val diffuseSigmaPx = p.halationDiffuseSigmaMm * p.imageScalePixelsPerMm
        val baseSigmaPx = geometricRadiusMm * p.imageScalePixelsPerMm / 2.0f
        return sqrt(baseSigmaPx * baseSigmaPx + diffuseSigmaPx * diffuseSigmaPx).coerceAtLeast(0.5f)
    }

    /** Three-scale approximation of repeated return/scatter energy; weights are normalized. */
    fun halationWeights(): FloatArray {
        val p = normalized()
        val opticalReturn = 1f - exp(-p.halationOpticalDepth)
        val bounce = p.halationBounceRetention
        val first = opticalReturn
        val angularRetention = (p.halationAngularExponent + 1f) / (p.halationAngularExponent + 2f)
        val second = opticalReturn * bounce * angularRetention
        val third = second * bounce * angularRetention
        val diffuse = p.halationDiffuseShare
        val raw = floatArrayOf(first * (1f - diffuse), second, third + first * diffuse)
        val sum = raw.sum().coerceAtLeast(1e-6f)
        return FloatArray(3) { raw[it] / sum }
    }

    /** Particle-scatter scale follows the log-normal median and spread of Fotufilm's filter model. */
    fun diffusionRadiusPixels(focalLengthMm: Float = 50f, pixelPitchMm: Float = 0.004f): Float {
        val p = normalized()
        val radiusMm = p.diffusionParticleRadiusUm * 1e-3f
        // Airy first-zero radius: 1.22 * wavelength * focalLength / (2 * particleRadius).
        // 550 nm is the neutral reference wavelength; per-record spectral centroids are
        // not yet available in the SpektraFilm shader interface.
        val airyRadiusMm = 1.22f * 0.00055f * max(focalLengthMm, 1e-3f) / (2f * radiusMm)
        val airyRadiusPx = airyRadiusMm / max(pixelPitchMm, 1e-5f)
        val spreadFactor = exp(0.5f * p.diffusionParticleSpread * p.diffusionParticleSpread)
        return (airyRadiusPx * spreadFactor * p.diffusionInteractedFraction * p.diffusionAlbedo)
            .coerceIn(0.5f, 32f)
    }

    fun stageRadii(): FloatArray {
        val p = normalized()
        return floatArrayOf(
            halationRadiusPixels(),
            diffusionRadiusPixels(),
            max(0.5f, p.cameraPsfSigmaPixels),
            max(0.5f, p.enlargerPsfSigmaPixels),
            max(0.5f, p.scannerPsfSigmaPixels),
        )
    }

    private fun Float.finiteClamp(minimum: Float, maximum: Float): Float =
        (if (isFinite()) this else minimum).coerceIn(minimum, maximum)

    companion object {
        val DEFAULT = SpektrafilmOpticalProfile()
        @Volatile private var cachedProfiles: JSONObject? = null

        /** Loads a stock override over the shared profile; unknown stocks safely use defaults. */
        fun load(context: Context, stockId: String?): SpektrafilmOpticalProfile {
            val root = cachedProfiles ?: synchronized(this) {
                cachedProfiles ?: runCatching {
                    context.assets.open("spektrafilm/optical_profiles.json").bufferedReader().use {
                        JSONObject(it.readText())
                    }
                }.getOrNull()?.also { cachedProfiles = it }
            } ?: return DEFAULT
            val base = root.optJSONObject("default") ?: JSONObject()
            val stock = stockId?.let { root.optJSONObject("stocks")?.optJSONObject(it) } ?: JSONObject()
            val merged = JSONObject(base.toString())
            val keys = stock.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                merged.put(key, stock.get(key))
            }
            fun number(key: String, fallback: Float) = merged.optDouble(key, fallback.toDouble()).toFloat()
            val status = merged.optString("calibrationStatus", "estimated")
                .takeIf { it == "estimated" || it == "measured" } ?: "estimated"
            return SpektrafilmOpticalProfile(
                filmBaseThicknessMm = number("filmBaseThicknessMm", DEFAULT.filmBaseThicknessMm),
                filmBaseRefractiveIndex = number("filmBaseRefractiveIndex", DEFAULT.filmBaseRefractiveIndex),
                imageScalePixelsPerMm = number("imageScalePixelsPerMm", DEFAULT.imageScalePixelsPerMm),
                halationOpticalDepth = number("halationOpticalDepth", DEFAULT.halationOpticalDepth),
                halationAngularExponent = number("halationAngularExponent", DEFAULT.halationAngularExponent),
                halationDiffuseShare = number("halationDiffuseShare", DEFAULT.halationDiffuseShare),
                halationDiffuseSigmaMm = number("halationDiffuseSigmaMm", DEFAULT.halationDiffuseSigmaMm),
                halationBounceRetention = number("halationBounceRetention", DEFAULT.halationBounceRetention),
                diffusionParticleRadiusUm = number("diffusionParticleRadiusUm", DEFAULT.diffusionParticleRadiusUm),
                diffusionParticleSpread = number("diffusionParticleSpread", DEFAULT.diffusionParticleSpread),
                diffusionInteractedFraction = number("diffusionInteractedFraction", DEFAULT.diffusionInteractedFraction),
                diffusionAlbedo = number("diffusionAlbedo", DEFAULT.diffusionAlbedo),
                cameraPsfSigmaPixels = number("cameraPsfSigmaPixels", DEFAULT.cameraPsfSigmaPixels),
                enlargerPsfSigmaPixels = number("enlargerPsfSigmaPixels", DEFAULT.enlargerPsfSigmaPixels),
                scannerPsfSigmaPixels = number("scannerPsfSigmaPixels", DEFAULT.scannerPsfSigmaPixels),
                calibrationStatus = status,
            ).normalized()
        }
    }
}
