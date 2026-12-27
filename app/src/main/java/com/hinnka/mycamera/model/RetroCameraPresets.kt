package com.hinnka.mycamera.model

/**
 * Curated Retro Camera Mode presets pairing classic bodies, film stocks, and optical character.
 */
data class RetroCameraPreset(
    val id: String,
    val displayName: String,
    val filmStockId: String,
    val formatLabel: String,
    val grainAmount: Float,
    val halationAmount: Float,
    val vignetteAmount: Float,
    val frameId: String? = null,
    val description: String,
) {
    companion object {
        val ALL = listOf(
            RetroCameraPreset(
                id = "portra_400_35mm",
                displayName = "Portra 400",
                filmStockId = "kodak_portra_400",
                formatLabel = "35mm · 3:2",
                grainAmount = 0.25f,
                halationAmount = 0.12f,
                vignetteAmount = 0.18f,
                frameId = "06_kodak_portra_400",
                description = "Warm natural skin tones, soft highlights, classic portrait latitude",
            ),
            RetroCameraPreset(
                id = "kodachrome_64",
                displayName = "Kodachrome 64",
                filmStockId = "kodak_kodachrome_64",
                formatLabel = "35mm Slide",
                grainAmount = 0.16f,
                halationAmount = 0.08f,
                vignetteAmount = 0.22f,
                description = "Rich documentary reds and deep micro-contrast",
            ),
            RetroCameraPreset(
                id = "velvia_100",
                displayName = "Velvia 100",
                filmStockId = "fujifilm_velvia_100",
                formatLabel = "120 Medium",
                grainAmount = 0.12f,
                halationAmount = 0.06f,
                vignetteAmount = 0.15f,
                description = "Vivid emerald greens and punchy landscape saturation",
            ),
            RetroCameraPreset(
                id = "vision3_500t",
                displayName = "Vision3 500T",
                filmStockId = "kodak_vision3_500t",
                formatLabel = "Cine 2.39:1",
                grainAmount = 0.38f,
                halationAmount = 0.42f,
                vignetteAmount = 0.25f,
                frameId = "03_xpan",
                description = "Tungsten cinema stock with signature red halation on night lights",
            ),
            RetroCameraPreset(
                id = "polaroid_instant",
                displayName = "Instant Classic",
                filmStockId = "kodak_gold_200",
                formatLabel = "Instant 4:5",
                grainAmount = 0.30f,
                halationAmount = 0.22f,
                vignetteAmount = 0.30f,
                frameId = "04_polaroid",
                description = "Soft golden nostalgia framed like a classic instant print",
            ),
        )

        fun byId(id: String?): RetroCameraPreset? = ALL.firstOrNull { it.id == id }
    }
}
