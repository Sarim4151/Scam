package com.hinnka.mycamera.processor

import android.graphics.Bitmap
import android.graphics.Color
import com.hinnka.mycamera.camera.PortraitBackgroundStyle
import com.hinnka.mycamera.camera.PortraitOpticsStore
import com.hinnka.mycamera.ml.RelativeDepthMap
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Lightweight in-memory sidecar caching the latest Portrait depth map for post-capture
 * aperture/refocus re-editing in Gallery.
 */
object PortraitDepthSidecarStore {
    @Volatile var lastDepthMap: RelativeDepthMap? = null
        private set

    fun save(depth: RelativeDepthMap?) {
        if (depth == null || depth.width <= 0 || depth.height <= 0) return
        lastDepthMap = depth
    }

    fun clear() {
        lastDepthMap = null
    }
}

/**
 * Applies Portrait Optics Studio adjustments directly to the saved Portrait bitmap
 * using the real monocular depth disparity map:
 *  - Background styles (Color Pop / B&W Background / Studio Dark)
 *  - Specular bokeh orb lift on defocused highlights
 *  - Dual Key + Rim directional virtual studio lighting on subject
 *  - Subtle LoCA chromatic bokeh fringing at depth transition band
 *  - Subject Eye Catchlight & micro-pop clarity
 */
object PortraitOpticsPostProcessor {
    fun applyIfNeeded(bitmap: Bitmap, depthMap: RelativeDepthMap?): Bitmap {
        val opts = PortraitOpticsStore.state.value
        val hasEffect = opts.backgroundStyle != PortraitBackgroundStyle.NORMAL ||
            opts.keyLightEnabled ||
            opts.rimLightEnabled ||
            opts.locaFringing ||
            opts.eyeCatchlight > 0.02f ||
            opts.specularBoost > 0.05f
        if (!hasEffect || bitmap.isRecycled || depthMap == null) return bitmap

        val mutable = if (bitmap.isMutable && bitmap.config == Bitmap.Config.ARGB_8888) {
            bitmap
        } else {
            bitmap.copy(Bitmap.Config.ARGB_8888, true) ?: return bitmap
        }
        val w = mutable.width
        val h = mutable.height
        val dW = depthMap.width
        val dH = depthMap.height
        val dVals = depthMap.values

        var minV = Float.POSITIVE_INFINITY
        var maxV = Float.NEGATIVE_INFINITY
        for (i in dVals.indices step 8) {
            val v = dVals[i]
            if (v < minV) minV = v
            if (v > maxV) maxV = v
        }
        val span = (maxV - minV).takeIf { it > 1e-4f } ?: 1f

        val row = IntArray(w)
        val invW = 1f / w.toFloat().coerceAtLeast(1f)
        val invH = 1f / h.toFloat().coerceAtLeast(1f)
        val edgeSoft = (0.14f + opts.hairFeather * 0.22f).coerceIn(0.12f, 0.42f)

        for (y in 0 until h) {
            mutable.getPixels(row, 0, w, 0, y, w, 1)
            val ny = y * invH
            val dy = (ny * dH).toInt().coerceIn(0, dH - 1)
            val dRowOff = dy * dW
            for (x in 0 until w) {
                val nx = x * invW
                val dx = (nx * dW).toInt().coerceIn(0, dW - 1)
                val near = ((dVals[dRowOff + dx] - minV) / span).coerceIn(0f, 1f)
                val bgMask = smoothstep(0.45f - edgeSoft * 0.5f, 0.45f + edgeSoft * 0.5f, 1f - near)
                val fgMask = 1f - bgMask

                val c = row[x]
                var r = Color.red(c) / 255f
                var g = Color.green(c) / 255f
                var b = Color.blue(c) / 255f
                val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b

                // Background styles (strictly applied to far background)
                if (bgMask > 0.01f) {
                    when (opts.backgroundStyle) {
                        PortraitBackgroundStyle.COLOR_POP -> {
                            r = lerp(r, luma, bgMask * 0.88f)
                            g = lerp(g, luma, bgMask * 0.88f)
                            b = lerp(b, luma, bgMask * 0.88f)
                        }
                        PortraitBackgroundStyle.BW_BACKGROUND -> {
                            r = lerp(r, luma, bgMask)
                            g = lerp(g, luma, bgMask)
                            b = lerp(b, luma, bgMask)
                        }
                        PortraitBackgroundStyle.STUDIO_DARK -> {
                            val dim = 1f - bgMask * 0.58f
                            r *= dim
                            g *= dim
                            b *= dim
                        }
                        PortraitBackgroundStyle.NORMAL -> Unit
                    }
                    // Specular bokeh highlight lift on out-of-focus bright orbs
                    if (opts.specularBoost > 0.02f && luma > 0.68f) {
                        val orbLift = (luma - 0.68f) * opts.specularBoost * bgMask * 0.45f
                        r += orbLift
                        g += orbLift
                        b += orbLift
                    }
                }

                // Subtle LoCA chromatic bokeh fringing along transition band
                if (opts.locaFringing) {
                    val band = (1f - kotlin.math.abs(bgMask - 0.5f) * 2f).coerceIn(0f, 1f)
                    if (band > 0.2f) {
                        g += band * 0.022f
                        r -= band * 0.010f
                        b += band * 0.014f
                    }
                }

                // Virtual Key Light (soft radial illumination on foreground subject)
                if (opts.keyLightEnabled && fgMask > 0.05f) {
                    val dist = hypot(nx - opts.keyLightX, ny - opts.keyLightY)
                    val falloff = exp(-(dist * dist) / 0.22f)
                    val gain = 1f + falloff * opts.keyLightIntensity * 0.28f * fgMask
                    r *= gain
                    g *= gain
                    b *= gain
                }

                // Dual-Light Rim Light (separates dark hair/shoulders from dark backgrounds)
                if (opts.rimLightEnabled && fgMask > 0.1f && bgMask > 0.15f) {
                    val dist = hypot(nx - opts.rimLightX, ny - opts.rimLightY)
                    val rim = exp(-(dist * dist) / 0.30f) * (bgMask * fgMask * 4f).coerceIn(0f, 1f) * opts.rimLightIntensity * 0.42f
                    if (opts.rimLightWarm) {
                        r += rim * 1.15f
                        g += rim * 0.85f
                        b += rim * 0.50f
                    } else {
                        r += rim * 0.55f
                        g += rim * 0.90f
                        b += rim * 1.25f
                    }
                }

                // Subject Eye Catchlight & Micro-Pop
                if (opts.eyeCatchlight > 0.02f && fgMask > 0.35f) {
                    val pop = opts.eyeCatchlight * 0.14f * fgMask
                    r += (r - 0.5f) * pop
                    g += (g - 0.5f) * pop
                    b += (b - 0.5f) * pop
                }

                row[x] = Color.argb(
                    255,
                    (r.coerceIn(0f, 1f) * 255f).toInt(),
                    (g.coerceIn(0f, 1f) * 255f).toInt(),
                    (b.coerceIn(0f, 1f) * 255f).toInt(),
                )
            }
            mutable.setPixels(row, 0, w, 0, y, w, 1)
        }
        return mutable
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
