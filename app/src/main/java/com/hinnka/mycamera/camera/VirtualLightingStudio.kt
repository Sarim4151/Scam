package com.hinnka.mycamera.camera

import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

enum class LightingCategory(val label: String) {
    PORTRAIT("Portrait"),
    DRAMATIC("Dramatic"),
    NATURAL("Natural"),
    CINEMA("Cinema"),
}

enum class GoboPattern(val id: Int, val label: String) {
    NONE(0, "None"),
    WINDOW_BLINDS(1, "Blinds"),
    DAPPLED_LEAVES(2, "Dappled"),
    ARCH_SHAFT(3, "Shaft"),
}

@Serializable
data class VirtualLightingConfig(
    val enabled: Boolean = false,
    val presetId: String = "rembrandt",
    val azimuthDeg: Float = 45f,
    val elevationDeg: Float = 38f,
    val distance: Float = 1.0f,
    val intensity: Float = 0.65f,
    val softness: Float = 0.55f,
    val fillRatio: Float = 0.25f,
    val rimIntensity: Float = 0.20f,
    val kelvinTemp: Float = 5500f,
    val gelHue: Float = 0f,
    val gelSaturation: Float = 0f,
    val dualGelEnabled: Boolean = false,
    val secondaryHue: Float = 195f,
    val goboPattern: GoboPattern = GoboPattern.NONE,
    val mirrorLeftRight: Boolean = false,
    /** 0 = Off, 1 = Subject Mask, 2 = 3D Normal Map, 3 = Translucent White 3D Object Mesh */
    val debugOverlayMode: Int = 3,
) {
    val effectiveAzimuthDeg: Float
        get() = if (mirrorLeftRight) (360f - azimuthDeg) % 360f else azimuthDeg
}

data class VirtualLightingPreset(
    val id: String,
    val name: String,
    val category: LightingCategory,
    val config: VirtualLightingConfig,
    val swatchColor: Color,
)

object VirtualLightingStudio {
    val PRESETS: List<VirtualLightingPreset> = listOf(
        // Classic Portrait (8)
        p("flat_front", "Flat / Front", LightingCategory.PORTRAIT, 0f, 15f, 1.4f, 0.45f, 0.85f, 0.65f, 0.10f, 5600f),
        p("butterfly", "Butterfly (Paramount)", LightingCategory.PORTRAIT, 0f, 58f, 1.0f, 0.72f, 0.50f, 0.30f, 0.15f, 5500f),
        p("clamshell", "Clamshell", LightingCategory.PORTRAIT, 0f, 48f, 1.1f, 0.68f, 0.65f, 0.55f, 0.20f, 5600f),
        p("loop", "Loop", LightingCategory.PORTRAIT, 32f, 40f, 1.05f, 0.68f, 0.55f, 0.32f, 0.18f, 5400f),
        p("rembrandt", "Rembrandt", LightingCategory.PORTRAIT, 48f, 42f, 0.95f, 0.78f, 0.45f, 0.20f, 0.24f, 5200f),
        p("split", "Split", LightingCategory.PORTRAIT, 90f, 12f, 0.90f, 0.85f, 0.32f, 0.08f, 0.25f, 5200f),
        p("short_key", "Short Key", LightingCategory.PORTRAIT, 62f, 35f, 0.95f, 0.75f, 0.48f, 0.18f, 0.28f, 5300f),
        p("broad_key", "Broad Key", LightingCategory.PORTRAIT, 305f, 32f, 1.10f, 0.66f, 0.62f, 0.38f, 0.18f, 5500f),

        // Dramatic & Fine Art (6)
        p("chiaroscuro", "Chiaroscuro", LightingCategory.DRAMATIC, 58f, 46f, 0.80f, 0.95f, 0.28f, 0.04f, 0.32f, 4800f),
        p("low_key_noir", "Low-Key Noir", LightingCategory.DRAMATIC, 105f, 26f, 0.85f, 0.92f, 0.24f, 0.02f, 0.40f, 4600f, gobo = GoboPattern.WINDOW_BLINDS),
        p("high_key_studio", "High-Key Studio", LightingCategory.DRAMATIC, 10f, 28f, 1.55f, 0.65f, 0.92f, 0.85f, 0.22f, 6200f),
        p("rim_kicker", "Rim / Edge Kicker", LightingCategory.DRAMATIC, 145f, 22f, 0.85f, 0.85f, 0.30f, 0.06f, 0.88f, 6000f),
        p("silhouette", "Silhouette", LightingCategory.DRAMATIC, 180f, 18f, 0.95f, 0.80f, 0.25f, 0.00f, 0.95f, 5800f),
        p("under_light", "Under-Light", LightingCategory.DRAMATIC, 0f, -42f, 0.85f, 0.78f, 0.40f, 0.10f, 0.15f, 4500f),

        // Beauty & Natural (5)
        p("beauty_dish", "Beauty Dish", LightingCategory.NATURAL, 0f, 44f, 0.95f, 0.74f, 0.58f, 0.42f, 0.26f, 5600f),
        p("window_soft", "Window Soft", LightingCategory.NATURAL, 72f, 24f, 1.25f, 0.65f, 0.80f, 0.36f, 0.16f, 6000f),
        p("golden_hour", "Golden Hour", LightingCategory.NATURAL, 290f, 14f, 1.20f, 0.76f, 0.65f, 0.30f, 0.48f, 3200f),
        p("blue_hour", "Blue Hour", LightingCategory.NATURAL, 115f, 22f, 1.35f, 0.62f, 0.78f, 0.42f, 0.35f, 8800f),
        p("dappled_gobo", "Dappled / Gobo", LightingCategory.NATURAL, 52f, 48f, 1.05f, 0.75f, 0.48f, 0.22f, 0.20f, 4900f, gobo = GoboPattern.DAPPLED_LEAVES),

        // Cinematic & Gels (6)
        p("three_point", "Three-Point Studio", LightingCategory.CINEMA, 42f, 38f, 1.10f, 0.72f, 0.60f, 0.35f, 0.55f, 5400f),
        p("teal_amber", "Teal & Amber Gel", LightingCategory.CINEMA, 54f, 30f, 1.00f, 0.82f, 0.52f, 0.25f, 0.55f, 4200f, gelHue = 32f, gelSat = 0.65f, dualGel = true, secHue = 192f),
        p("cyberpunk_gel", "Magenta/Cyan Gel", LightingCategory.CINEMA, 245f, 22f, 0.95f, 0.88f, 0.48f, 0.20f, 0.72f, 5600f, gelHue = 312f, gelSat = 0.78f, dualGel = true, secHue = 185f),
        p("moonlight_shaft", "Moonlight Shaft", LightingCategory.CINEMA, 130f, 52f, 1.00f, 0.82f, 0.36f, 0.10f, 0.50f, 8400f, gelHue = 212f, gelSat = 0.38f, gobo = GoboPattern.ARCH_SHAFT),
        p("candle_glow", "Candle / Practical", LightingCategory.CINEMA, 315f, -10f, 0.75f, 0.85f, 0.44f, 0.12f, 0.22f, 2100f, gelHue = 28f, gelSat = 0.45f),
        p("cross_key", "Cross-Key Editorial", LightingCategory.CINEMA, 68f, 28f, 0.95f, 0.84f, 0.46f, 0.18f, 0.68f, 5000f, gelHue = 15f, gelSat = 0.25f, dualGel = true, secHue = 215f),
    )

    private fun p(
        id: String,
        name: String,
        category: LightingCategory,
        azimuth: Float,
        elevation: Float,
        distance: Float,
        intensity: Float,
        softness: Float,
        fill: Float,
        rim: Float,
        kelvin: Float,
        gelHue: Float = 0f,
        gelSat: Float = 0f,
        dualGel: Boolean = false,
        secHue: Float = 195f,
        gobo: GoboPattern = GoboPattern.NONE,
    ): VirtualLightingPreset {
        val cfg = VirtualLightingConfig(
            enabled = true,
            presetId = id,
            azimuthDeg = azimuth,
            elevationDeg = elevation,
            distance = distance,
            intensity = intensity,
            softness = softness,
            fillRatio = fill,
            rimIntensity = rim,
            kelvinTemp = kelvin,
            gelHue = gelHue,
            gelSaturation = gelSat,
            dualGelEnabled = dualGel,
            secondaryHue = secHue,
            goboPattern = gobo,
        )
        val swatch = if (gelSat > 0.1f) {
            Color.hsv(gelHue, gelSat.coerceIn(0f, 1f), 0.95f)
        } else {
            val rgb = kelvinToLinearRgb(kelvin)
            Color(
                red = rgb[0].pow(1f / 2.2f).coerceIn(0f, 1f),
                green = rgb[1].pow(1f / 2.2f).coerceIn(0f, 1f),
                blue = rgb[2].pow(1f / 2.2f).coerceIn(0f, 1f),
            )
        }
        return VirtualLightingPreset(id, name, category, cfg, swatch)
    }

    /** Tanner Helland Kelvin-to-linear-RGB approximation (normalized around neutral luminance). */
    fun kelvinToLinearRgb(kelvin: Float): FloatArray {
        val temp = (kelvin.coerceIn(1800f, 10000f)) / 100f
        val r = if (temp <= 66f) 255f else 329.69873f * (temp - 60f).pow(-0.13320476f)
        val g = if (temp <= 66f) {
            99.4708f * ln(temp.coerceAtLeast(1f)) - 161.11957f
        } else {
            288.12216f * (temp - 60f).pow(-0.075514846f)
        }
        val b = when {
            temp >= 66f -> 255f
            temp <= 19f -> 0f
            else -> 138.51773f * ln((temp - 10f).coerceAtLeast(1f)) - 305.0448f
        }
        val sr = (r / 255f).coerceIn(0f, 1f).pow(2.2f)
        val sg = (g / 255f).coerceIn(0f, 1f).pow(2.2f)
        val sb = (b / 255f).coerceIn(0f, 1f).pow(2.2f)
        val maxC = maxOf(sr, sg, sb, 1e-4f)
        return floatArrayOf(sr / maxC, sg / maxC, sb / maxC)
    }

    fun hsvToLinearRgb(hueDeg: Float, sat: Float): FloatArray {
        val h = ((hueDeg % 360f) + 360f) % 360f
        val c = sat.coerceIn(0f, 1f)
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = 1f - c
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return floatArrayOf(
            (r1 + m).pow(2.2f),
            (g1 + m).pow(2.2f),
            (b1 + m).pow(2.2f),
        )
    }
}
