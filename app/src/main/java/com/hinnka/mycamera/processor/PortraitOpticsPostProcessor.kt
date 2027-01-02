package com.hinnka.mycamera.processor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.PowerManager
import com.hinnka.mycamera.camera.DeviceCapabilityProfile
import com.hinnka.mycamera.camera.PortraitBackgroundStyle
import com.hinnka.mycamera.camera.PortraitBokehShape
import com.hinnka.mycamera.camera.PortraitOpticsStore
import com.hinnka.mycamera.camera.PortraitVintageBokeh
import com.hinnka.mycamera.ml.RelativeDepthMap
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import kotlin.math.exp
import kotlin.math.hypot

/**
 * Persists compact normalized U8 `.depth` sidecars alongside in-memory LRU caching so
 * Portrait photos can be refocused or re-edited with different apertures even after restart.
 */
object PortraitDepthSidecarStore {
    private const val DIR_NAME = "portrait_depth_sidecars"
    private const val MAX_FILES = 60

    @Volatile var lastDepthMap: RelativeDepthMap? = null
        private set

    fun save(depth: RelativeDepthMap?, context: Context? = null, key: String = "latest") {
        if (depth == null || depth.width <= 0 || depth.height <= 0) return
        lastDepthMap = depth
        if (context != null) {
            runCatching {
                val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
                val file = File(dir, "${key.replace(Regex("[^A-Za-z0-9_-]"), "_")}.depth")
                val vals = depth.values
                var minV = Float.POSITIVE_INFINITY
                var maxV = Float.NEGATIVE_INFINITY
                for (v in vals) {
                    if (v < minV) minV = v
                    if (v > maxV) maxV = v
                }
                val span = (maxV - minV).takeIf { it > 1e-4f } ?: 1f
                val bytes = ByteArray(vals.size) { i ->
                    ((((vals[i] - minV) / span).coerceIn(0f, 1f)) * 255f).toInt().toByte()
                }
                DataOutputStream(file.outputStream().buffered()).use { out ->
                    out.writeInt(depth.width)
                    out.writeInt(depth.height)
                    out.write(bytes)
                }
                val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return@runCatching
                if (files.size > MAX_FILES) {
                    files.drop(MAX_FILES).forEach { runCatching { it.delete() } }
                }
            }
        }
    }

    fun loadFromDisk(context: Context, key: String): RelativeDepthMap? = runCatching {
        val file = File(File(context.filesDir, DIR_NAME), "${key.replace(Regex("[^A-Za-z0-9_-]"), "_")}.depth")
        if (!file.exists() || file.length() < 12L) return null
        DataInputStream(file.inputStream().buffered()).use { inp ->
            val w = inp.readInt()
            val h = inp.readInt()
            if (w <= 0 || h <= 0 || w.toLong() * h.toLong() > 16_000_000L) return null
            val total = w * h
            val bytes = ByteArray(total)
            inp.readFully(bytes)
            val floats = FloatArray(total) { i -> (bytes[i].toInt() and 0xFF) / 255f }
            RelativeDepthMap(w, h, floats)
        }
    }.getOrNull()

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
    /** Maps PortraitOpticsStudio aperture blade shape & vintage lens choice onto OglBokehProcessor's BokehStyle. */
    fun resolveBokehStyle(requested: BokehStyle): BokehStyle {
        val opts = PortraitOpticsStore.state.value
        return when {
            opts.vintageBokeh == PortraitVintageBokeh.HELIOS_44 ||
                opts.vintageBokeh == PortraitVintageBokeh.PETZVAL -> BokehStyle.DEFAULT
            opts.bokehShape == PortraitBokehShape.HEART -> BokehStyle.BUBBLE
            opts.vintageBokeh == PortraitVintageBokeh.NOCTILUX ||
                opts.bokehShape == PortraitBokehShape.ANAMORPHIC_OVAL ||
                opts.bokehShape == PortraitBokehShape.HEX_6 ||
                opts.bokehShape == PortraitBokehShape.OCTA_8 -> BokehStyle.NATURAL
            else -> requested
        }
    }

    /** Memory & Thermal Auto-Guard: returns false under low RAM or high thermal pressure. */
    fun canRunFullQuality(context: Context?): Boolean {
        val res = DeviceCapabilityProfile.current()?.resources
        if (res != null && (res.lowMemory || res.backoffScale < 0.5f)) return false
        if (context != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val pm = context.getSystemService(PowerManager::class.java)
            val headroom = runCatching { pm?.getThermalHeadroom(10) ?: 0f }.getOrDefault(0f)
            if (!headroom.isNaN() && headroom >= 0.92f) return false
        }
        return true
    }

    fun applyIfNeeded(bitmap: Bitmap, depthMap: RelativeDepthMap?, context: Context? = null): Bitmap {
        val opts = PortraitOpticsStore.state.value
        val hasEffect = opts.backgroundStyle != PortraitBackgroundStyle.NORMAL ||
            opts.keyLightEnabled ||
            opts.rimLightEnabled ||
            opts.locaFringing ||
            opts.skinPolish > 0.02f ||
            opts.eyeCatchlight > 0.02f ||
            opts.specularBoost > 0.05f
        if (!hasEffect || bitmap.isRecycled || depthMap == null) return bitmap
        // Skip heavy per-pixel pass under critical memory/thermal pressure so capture never OOMs or stalls.
        if (!canRunFullQuality(context)) return bitmap

        val selfieMasks = if (context != null && (opts.skinPolish > 0.02f || opts.eyeCatchlight > 0.02f)) {
            com.hinnka.mycamera.ml.SelfieMulticlassSegmenter.segment(context, bitmap)
        } else null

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
        if (dW <= 0 || dH <= 0 || dVals.size.toLong() < dW.toLong() * dH.toLong()) {
            return mutable
        }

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

        if (selfieMasks == null && w.toLong() * h.toLong() <= 32_000_000L) {
            val allPx = IntArray(w * h)
            mutable.getPixels(allPx, 0, w, 0, 0, w, h)
            val bgMode = when (opts.backgroundStyle) {
                PortraitBackgroundStyle.NORMAL -> 0
                PortraitBackgroundStyle.COLOR_POP -> 1
                PortraitBackgroundStyle.BW_BACKGROUND -> 2
                PortraitBackgroundStyle.STUDIO_DARK -> 3
            }
            val rustParams = floatArrayOf(
                minV, span, edgeSoft, bgMode.toFloat(),
                opts.specularBoost, if (opts.locaFringing) 1f else 0f,
                if (opts.keyLightEnabled) 1f else 0f, opts.keyLightX, opts.keyLightY, opts.keyLightIntensity,
                if (opts.rimLightEnabled) 1f else 0f, if (opts.rimLightWarm) 1f else 0f, opts.rimLightIntensity,
                opts.eyeCatchlight,
            )
            if (com.hinnka.mycamera.nativebridge.RustImageEngine.portraitOpticsPassInPlace(allPx, w, h, dVals, dW, dH, rustParams)) {
                mutable.setPixels(allPx, 0, w, 0, 0, w, h)
                return mutable
            }
        }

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

                // Subject Eye Catchlight & Natural Skin Polish (6-class SelfieMulticlass masks when available!)
                if (selfieMasks != null) {
                    val mx = (nx * selfieMasks.width).toInt().coerceIn(0, selfieMasks.width - 1)
                    val my = (ny * selfieMasks.height).toInt().coerceIn(0, selfieMasks.height - 1)
                    val mIdx = my * selfieMasks.width + mx
                    val skinMask = (selfieMasks.faceSkin[mIdx] + selfieMasks.bodySkin[mIdx]).coerceIn(0f, 1f)
                    val faceMask = selfieMasks.faceSkin[mIdx].coerceIn(0f, 1f)
                    if (opts.skinPolish > 0.02f && skinMask > 0.25f) {
                        // Gentle skin tone evening (never touches hair, eyes, or clothes)
                        val soft = opts.skinPolish * 0.14f * skinMask
                        val warmMid = (r * 0.45f + g * 0.35f + b * 0.20f)
                        r = lerp(r, warmMid + 0.04f, soft)
                        g = lerp(g, warmMid, soft)
                        b = lerp(b, warmMid - 0.03f, soft)
                    }
                    if (opts.eyeCatchlight > 0.02f && faceMask > 0.30f) {
                        val pop = opts.eyeCatchlight * 0.16f * faceMask
                        r += (r - 0.5f) * pop
                        g += (g - 0.5f) * pop
                        b += (b - 0.5f) * pop
                    }
                } else if (opts.eyeCatchlight > 0.02f && fgMask > 0.35f) {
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
