package com.hinnka.mycamera.gallery

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Fast, crash-safe CPU renderer applying [LocalAdjustmentProject] masks (Radial, Linear,
 * Brush, Luminance Range, and Subject) with exposure EV, saturation, and subtle contrast.
 */
object LocalAdjustmentApplier {

    fun apply(source: Bitmap, project: LocalAdjustmentProject): Bitmap {
        val active = project.adjustments.filter { it.enabled && it.components.isNotEmpty() }
        if (active.isEmpty() || source.isRecycled || source.width <= 0 || source.height <= 0) return source

        var swSrc: Bitmap? = null
        return try {
            val working = if (source.config == Bitmap.Config.HARDWARE) {
                source.copy(Bitmap.Config.ARGB_8888, false)?.also { swSrc = it } ?: return source
            } else source
            val w = working.width
            val h = working.height
            val px = IntArray(w * h)
            working.getPixels(px, 0, w, 0, 0, w, h)
            val out = IntArray(px.size)

            val invW = 1f / w.coerceAtLeast(1)
            val invH = 1f / h.coerceAtLeast(1)

            for (y in 0 until h) {
                val ny = y * invH
                val row = y * w
                for (x in 0 until w) {
                    val nx = x * invW
                    val idx = row + x
                    val c = px[idx]
                    var r = Color.red(c) / 255f
                    var g = Color.green(c) / 255f
                    var b = Color.blue(c) / 255f
                    val luma = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)

                    for (adj in active) {
                        var maskWeight = 0f
                        for (comp in adj.components) {
                            val wRaw = when (comp.kind) {
                                LocalMaskKind.RADIAL_GRADIENT -> {
                                    val pt = comp.points.firstOrNull()
                                    val cx = pt?.x ?: 0.5f
                                    val cy = pt?.y ?: 0.5f
                                    val rad = (pt?.radius ?: 0.35f).coerceIn(0.05f, 1f)
                                    val dist = sqrt((nx - cx) * (nx - cx) + (ny - cy) * (ny - cy))
                                    (1f - ((dist - rad * (1f - comp.feather)) / (rad * comp.feather).coerceAtLeast(0.02f))).coerceIn(0f, 1f)
                                }
                                LocalMaskKind.LINEAR_GRADIENT -> {
                                    ((ny - 0.3f) / comp.feather.coerceAtLeast(0.15f)).coerceIn(0f, 1f)
                                }
                                LocalMaskKind.LUMINANCE_RANGE -> {
                                    comp.luminanceConstraint?.weightForLuma(luma) ?: 1f
                                }
                                LocalMaskKind.BRUSH -> {
                                    var acc = 0f
                                    for (pt in comp.points) {
                                        val d = sqrt((nx - pt.x) * (nx - pt.x) + (ny - pt.y) * (ny - pt.y))
                                        val rad = pt.radius.coerceIn(0.01f, 1f)
                                        if (d < rad) acc = maxOf(acc, (1f - d / rad) * pt.pressure)
                                    }
                                    acc
                                }
                                LocalMaskKind.SUBJECT -> {
                                    val d = sqrt((nx - 0.5f) * (nx - 0.5f) + (ny - 0.45f) * (ny - 0.45f))
                                    (1f - d / 0.42f).coerceIn(0f, 1f)
                                }
                            }
                            val finalW = if (comp.inverted) 1f - wRaw else wRaw
                            maskWeight = when (comp.operation) {
                                LocalMaskOperation.ADD -> maxOf(maskWeight, finalW)
                                LocalMaskOperation.SUBTRACT -> (maskWeight - finalW).coerceIn(0f, 1f)
                                LocalMaskOperation.INTERSECT -> minOf(maskWeight, finalW)
                            }
                        }
                        if (maskWeight <= 0.005f) continue
                        if (adj.exposureEv != 0f) {
                            val gain = 2f.pow((adj.exposureEv * maskWeight).coerceIn(-3f, 3f))
                            r = (r * gain).coerceIn(0f, 1f)
                            g = (g * gain).coerceIn(0f, 1f)
                            b = (b * gain).coerceIn(0f, 1f)
                        }
                        if (adj.contrast != 0f) {
                            val cFactor = 1f + adj.contrast * 0.6f * maskWeight
                            r = ((r - 0.5f) * cFactor + 0.5f).coerceIn(0f, 1f)
                            g = ((g - 0.5f) * cFactor + 0.5f).coerceIn(0f, 1f)
                            b = ((b - 0.5f) * cFactor + 0.5f).coerceIn(0f, 1f)
                        }
                        if (adj.saturation != 0f) {
                            val yNow = 0.2126f * r + 0.7152f * g + 0.0722f * b
                            val sFactor = 1f + adj.saturation * maskWeight
                            r = (yNow + (r - yNow) * sFactor).coerceIn(0f, 1f)
                            g = (yNow + (g - yNow) * sFactor).coerceIn(0f, 1f)
                            b = (yNow + (b - yNow) * sFactor).coerceIn(0f, 1f)
                        }
                    }
                    out[idx] = Color.argb(
                        Color.alpha(c),
                        (r * 255f + 0.5f).toInt().coerceIn(0, 255),
                        (g * 255f + 0.5f).toInt().coerceIn(0, 255),
                        (b * 255f + 0.5f).toInt().coerceIn(0, 255),
                    )
                }
            }
            Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
        } catch (_: Throwable) {
            source
        } finally {
            swSrc?.let { if (it !== source && !it.isRecycled) it.recycle() }
        }
    }
}
