package com.hinnka.mycamera.camera

import com.hinnka.mycamera.lut.ColorBalanceRgbParams
import com.hinnka.mycamera.lut.FilmEmulationParams
import com.hinnka.mycamera.lut.NaturalPortraitTextureParams
import com.hinnka.mycamera.lut.OpticalBokehProfile
import com.hinnka.mycamera.lut.OpticalFilterParams
import com.hinnka.mycamera.lut.ProMistStrength
import com.hinnka.mycamera.lut.WaveletContrastParams
import com.hinnka.mycamera.raw.RawRenderingEngine

enum class SoulProfileCategory(val label: String) {
    RETRO_FILM("Retro Film"),
    STREET("Street"),
    NATURE("Nature"),
    PEOPLE("People"),
    NIGHT("Night"),
    CINEMA("Cinema"),
}

/**
 * Complete physical camera & scene mode profile bundling recommended rendering engine,
 * framing, Color Balance RGB tints, wavelet micro-contrast, film grain/halation, optical
 * diffusion, portrait texture, vintage bokeh, low-light curve, AWB, lens correction, macro,
 * and focus peaking.
 *
 * When the user enables **Keep Selected Engine**, switching modes preserves their chosen
 * rendering engine while still applying every scene-specific setting automatically.
 */
data class CameraSoulProfile(
    val id: String,
    val name: String,
    val subtitle: String,
    val engine: RawRenderingEngine,
    val category: SoulProfileCategory = SoulProfileCategory.STREET,
    val aspectRatio: AspectRatio? = null,
    val colorBalance: ColorBalanceRgbParams = ColorBalanceRgbParams(),
    val wavelet: WaveletContrastParams = WaveletContrastParams(),
    val film: FilmEmulationParams = FilmEmulationParams(),
    val optical: OpticalFilterParams = OpticalFilterParams(),
    val portraitTexture: NaturalPortraitTextureParams = NaturalPortraitTextureParams.OFF,
    val bokehProfile: OpticalBokehProfile = OpticalBokehProfile.OFF,
    val enableZeroDce: Boolean = false,
    val enableNeuralWb: Boolean = false,
    val enableLensCorrection: Boolean = false,
    val enableMacro: Boolean = false,
    val enableFocusPeaking: Boolean = false,
) {
    companion object {
        val ALL = listOf(
            // --- STREET & URBAN (5) ---
            CameraSoulProfile(
                id = "leica_m9",
                name = "Street Candid (Leica M9)",
                subtitle = "3:2 warm micro-contrast · crisp mid detail · fine grain",
                engine = RawRenderingEngine.Leica,
                category = SoulProfileCategory.STREET,
                aspectRatio = AspectRatio.RATIO_3_2,
                colorBalance = ColorBalanceRgbParams(
                    enabled = true,
                    saturation = 0.04f,
                    shadowTintR = 0.01f, shadowTintB = -0.015f,
                    midtoneTintR = 0.015f, midtoneTintB = -0.015f,
                ),
                wavelet = WaveletContrastParams(fine = 0.08f, medium = 0.14f),
                film = FilmEmulationParams(grainAmount = 0.12f, halationAmount = 0f),
            ),
            CameraSoulProfile(
                id = "street_bw",
                name = "Street B&W (Tri-X)",
                subtitle = "3:2 punchy monochrome · bold texture · silver grain",
                engine = RawRenderingEngine.SilverMonochrome,
                category = SoulProfileCategory.STREET,
                aspectRatio = AspectRatio.RATIO_3_2,
                wavelet = WaveletContrastParams(fine = 0.12f, medium = 0.20f, coarse = 0.10f),
                film = FilmEmulationParams(grainAmount = 0.26f, halationAmount = 0f),
            ),
            CameraSoulProfile(
                id = "xpan_street",
                name = "XPan Panoramic",
                subtitle = "65:24 wide cinema · HNCS medium-format tones",
                engine = RawRenderingEngine.Hncs,
                category = SoulProfileCategory.STREET,
                aspectRatio = AspectRatio.XPAN,
                wavelet = WaveletContrastParams(fine = 0.10f, medium = 0.08f),
            ),
            CameraSoulProfile(
                id = "architecture",
                name = "Architecture Clean",
                subtitle = "4:3 crisp geometry · lens correction · clean shadows",
                engine = RawRenderingEngine.NeutralTone,
                category = SoulProfileCategory.STREET,
                aspectRatio = AspectRatio.RATIO_4_3,
                wavelet = WaveletContrastParams(fine = 0.16f, medium = 0.18f),
                enableLensCorrection = true,
            ),
            CameraSoulProfile(
                id = "rainy_reflections",
                name = "Rainy Street",
                subtitle = "16:9 cool slate shadows · glossy speculars · slight mist",
                engine = RawRenderingEngine.OppoLumoHasselblad,
                category = SoulProfileCategory.STREET,
                aspectRatio = AspectRatio.RATIO_16_9,
                colorBalance = ColorBalanceRgbParams(
                    enabled = true,
                    saturation = 0.06f,
                    shadowTintB = 0.03f,
                    highlightTintR = 0.02f, highlightTintB = -0.01f,
                ),
                wavelet = WaveletContrastParams(fine = 0.10f, medium = 0.10f),
                optical = OpticalFilterParams(proMist = ProMistStrength.ONE_EIGHTH),
                enableZeroDce = true,
            ),

            // --- NATURE & SCENIC (6) ---
            CameraSoulProfile(
                id = "landscape_pro",
                name = "Landscape Pro",
                subtitle = "3:2 crisp front-to-back detail · rich sky & foliage",
                engine = RawRenderingEngine.Hncs,
                category = SoulProfileCategory.NATURE,
                aspectRatio = AspectRatio.RATIO_3_2,
                colorBalance = ColorBalanceRgbParams(enabled = true, saturation = 0.08f, brilliance = 0.10f),
                wavelet = WaveletContrastParams(fine = 0.16f, medium = 0.14f, coarse = 0.06f),
                enableLensCorrection = true,
            ),
            CameraSoulProfile(
                id = "golden_hour",
                name = "Golden Hour",
                subtitle = "3:2 rich amber glow · Pro-Mist 1/8 · gentle halation",
                engine = RawRenderingEngine.Canon,
                category = SoulProfileCategory.NATURE,
                aspectRatio = AspectRatio.RATIO_3_2,
                colorBalance = ColorBalanceRgbParams(
                    enabled = true,
                    saturation = 0.08f,
                    midtoneTintR = 0.03f, midtoneTintB = -0.03f,
                    highlightTintR = 0.05f, highlightTintB = -0.04f,
                ),
                film = FilmEmulationParams(halationAmount = 0.10f),
                optical = OpticalFilterParams(proMist = ProMistStrength.ONE_EIGHTH),
            ),
            CameraSoulProfile(
                id = "blue_hour",
                name = "Blue Hour",
                subtitle = "16:9 cobalt sky · warm city lights · clean shadow toe",
                engine = RawRenderingEngine.OppoLumoHasselblad,
                category = SoulProfileCategory.NATURE,
                aspectRatio = AspectRatio.RATIO_16_9,
                colorBalance = ColorBalanceRgbParams(
                    enabled = true,
                    saturation = 0.06f,
                    shadowTintB = 0.045f,
                    highlightTintR = 0.03f, highlightTintB = -0.02f,
                ),
                wavelet = WaveletContrastParams(fine = 0.08f, medium = 0.10f),
                enableZeroDce = true,
            ),
            CameraSoulProfile(
                id = "sunset_hdr",
                name = "Sunset / Sunrise HDR",
                subtitle = "16:9 ACES 2.0 highlight guard · vibrant warm skies",
                engine = RawRenderingEngine.Aces2,
                category = SoulProfileCategory.NATURE,
                aspectRatio = AspectRatio.RATIO_16_9,
                colorBalance = ColorBalanceRgbParams(
                    enabled = true,
                    saturation = 0.12f,
                    brilliance = 0.08f,
                    highlightTintR = 0.035f, highlightTintB = -0.025f,
                ),
            ),
            CameraSoulProfile(
                id = "fog_mist",
                name = "Fog & Moody Mist",
                subtitle = "3:2 muted atmospheric rolloff · soft Pro-Mist 1/8",
                engine = RawRenderingEngine.OpenDRT,
                category = SoulProfileCategory.NATURE,
                aspectRatio = AspectRatio.RATIO_3_2,
                colorBalance = ColorBalanceRgbParams(
                    enabled = true,
                    saturation = -0.14f,
                    highlightTintB = 0.02f,
                ),
                optical = OpticalFilterParams(proMist = ProMistStrength.ONE_EIGHTH),
            ),
            CameraSoulProfile(
                id = "beach_snow",
                name = "Beach & Bright Snow",
                subtitle = "3:2 clean crisp whites · restrained greens · lens corr.",
                engine = RawRenderingEngine.GalaxyS26,
                category = SoulProfileCategory.NATURE,
                aspectRatio = AspectRatio.RATIO_3_2,
                colorBalance = ColorBalanceRgbParams(
                    enabled = true,
                    brilliance = 0.06f,
                    highlightTintB = 0.015f,
                ),
                enableLensCorrection = true,
            ),
            CameraSoulProfile(
                id = "botanical",
                name = "Botanical / Garden",
                subtitle = "4:3 true natural greens · fine leaf texture · 9-blade bokeh",
                engine = RawRenderingEngine.Hncs,
                category = SoulProfileCategory.NATURE,
                aspectRatio = AspectRatio.RATIO_4_3,
                colorBalance = ColorBalanceRgbParams(enabled = true, saturation = 0.06f, brilliance = 0.06f),
                wavelet = WaveletContrastParams(fine = 0.16f, medium = 0.08f),
                bokehProfile = OpticalBokehProfile.BLADES_9,
            ),

            // --- PEOPLE, PETS & CLOSE-UP (6) ---
            CameraSoulProfile(
                id = "portrait_studio",
                name = "Portrait Studio",
                subtitle = "4:3 Canon skin tones · Natural Texture · Helios swirl",
                engine = RawRenderingEngine.Canon,
                category = SoulProfileCategory.PEOPLE,
                aspectRatio = AspectRatio.RATIO_4_3,
                portraitTexture = NaturalPortraitTextureParams.NATURAL_PRO,
                bokehProfile = OpticalBokehProfile.SWIRLY_HELIOS,
            ),
            CameraSoulProfile(
                id = "window_portrait",
                name = "Soft Window Portrait",
                subtitle = "4:3 gentle skin · subtle warmth · Pro-Mist 1/8 · 7-blade",
                engine = RawRenderingEngine.SoftPortrait,
                category = SoulProfileCategory.PEOPLE,
                aspectRatio = AspectRatio.RATIO_4_3,
                colorBalance = ColorBalanceRgbParams(
                    enabled = true,
                    midtoneTintR = 0.02f, midtoneTintB = -0.015f,
                ),
                optical = OpticalFilterParams(proMist = ProMistStrength.ONE_EIGHTH),
                portraitTexture = NaturalPortraitTextureParams(skinEvenness = 0.22f, subjectDetailPop = 0.18f, skinToneHarmonize = 0.22f),
                bokehProfile = OpticalBokehProfile.BLADES_7,
            ),
            CameraSoulProfile(
                id = "wildlife",
                name = "Pet & Wildlife",
                subtitle = "3:2 true fur/feather micro-detail · crisp subject pop",
                engine = RawRenderingEngine.Hncs,
                category = SoulProfileCategory.PEOPLE,
                aspectRatio = AspectRatio.RATIO_3_2,
                colorBalance = ColorBalanceRgbParams(enabled = true, saturation = 0.06f),
                wavelet = WaveletContrastParams(fine = 0.24f, medium = 0.12f),
                portraitTexture = NaturalPortraitTextureParams(subjectDetailPop = 0.40f),
            ),
            CameraSoulProfile(
                id = "macro_detail",
                name = "Macro Detail",
                subtitle = "4:3 Macro ON · Focus Peaking ON · high fine texture",
                engine = RawRenderingEngine.Hncs,
                category = SoulProfileCategory.PEOPLE,
                aspectRatio = AspectRatio.RATIO_4_3,
                wavelet = WaveletContrastParams(fine = 0.26f, medium = 0.12f),
                bokehProfile = OpticalBokehProfile.BLADES_9,
                enableMacro = true,
                enableFocusPeaking = true,
            ),
            CameraSoulProfile(
                id = "food_cafe",
                name = "Food & Cafe",
                subtitle = "4:3 appetizing warm tones · clean AWB · gentle glow",
                engine = RawRenderingEngine.ApplePhotonic,
                category = SoulProfileCategory.PEOPLE,
                aspectRatio = AspectRatio.RATIO_4_3,
                colorBalance = ColorBalanceRgbParams(
                    enabled = true,
                    saturation = 0.10f,
                    midtoneTintR = 0.025f, midtoneTintB = -0.02f,
                ),
                wavelet = WaveletContrastParams(fine = 0.12f, medium = 0.08f),
                bokehProfile = OpticalBokehProfile.SPHERICAL_GLOW,
                enableNeuralWb = true,
            ),
            CameraSoulProfile(
                id = "product_clean",
                name = "Product Clean",
                subtitle = "4:3 accurate neutral WB · lens corr. · crisp label detail",
                engine = RawRenderingEngine.NeutralTone,
                category = SoulProfileCategory.PEOPLE,
                aspectRatio = AspectRatio.RATIO_4_3,
                wavelet = WaveletContrastParams(fine = 0.14f, medium = 0.12f),
                enableNeuralWb = true,
                enableLensCorrection = true,
            ),

            // --- NIGHT & MOOD (5) ---
            CameraSoulProfile(
                id = "night_city",
                name = "Night City",
                subtitle = "16:9 velvety shadows · Zero-DCE · Neural AWB · soft glow",
                engine = RawRenderingEngine.OppoLumoHasselblad,
                category = SoulProfileCategory.NIGHT,
                aspectRatio = AspectRatio.RATIO_16_9,
                film = FilmEmulationParams(halationAmount = 0.08f),
                enableZeroDce = true,
                enableNeuralWb = true,
            ),
            CameraSoulProfile(
                id = "neon_cyber",
                name = "Neon Cyberpunk",
                subtitle = "16:9 cyan shadows · magenta-safe ACES · halation & mist",
                engine = RawRenderingEngine.Aces2,
                category = SoulProfileCategory.NIGHT,
                aspectRatio = AspectRatio.RATIO_16_9,
                colorBalance = ColorBalanceRgbParams(
                    enabled = true,
                    saturation = 0.12f,
                    shadowTintG = 0.015f, shadowTintB = 0.04f,
                    highlightTintR = 0.03f, highlightTintG = -0.015f, highlightTintB = 0.02f,
                ),
                film = FilmEmulationParams(halationAmount = 0.18f),
                optical = OpticalFilterParams(proMist = ProMistStrength.ONE_EIGHTH),
                enableZeroDce = true,
            ),
            CameraSoulProfile(
                id = "night_noir",
                name = "Night Noir",
                subtitle = "3:2 silver monochrome · deep shadows · silver grain",
                engine = RawRenderingEngine.SilverMonochrome,
                category = SoulProfileCategory.NIGHT,
                aspectRatio = AspectRatio.RATIO_3_2,
                wavelet = WaveletContrastParams(medium = 0.14f, coarse = 0.08f),
                film = FilmEmulationParams(grainAmount = 0.24f, halationAmount = 0f),
                enableZeroDce = true,
            ),
            CameraSoulProfile(
                id = "concert_stage",
                name = "Concert & Stage",
                subtitle = "3:2 spotlight highlight guard · subtle halation & grain",
                engine = RawRenderingEngine.Aces2,
                category = SoulProfileCategory.NIGHT,
                aspectRatio = AspectRatio.RATIO_3_2,
                colorBalance = ColorBalanceRgbParams(enabled = true, saturation = 0.08f),
                film = FilmEmulationParams(grainAmount = 0.14f, halationAmount = 0.16f),
            ),
            CameraSoulProfile(
                id = "astro_milkyway",
                name = "Astro / Milky Way",
                subtitle = "3:2 clean dark sky · Focus Peaking ON · lens corr. ON",
                engine = RawRenderingEngine.OppoLumoHasselblad,
                category = SoulProfileCategory.NIGHT,
                aspectRatio = AspectRatio.RATIO_3_2,
                enableZeroDce = true,
                enableLensCorrection = true,
                enableFocusPeaking = true,
            ),

            // --- FILM & CINEMA (3) ---
            CameraSoulProfile(
                id = "cine_65mm",
                name = "Cine 65mm",
                subtitle = "16:9 JP2499 filmic · Pro-Mist 1/8 · halation · fine grain",
                engine = RawRenderingEngine.Jp2499,
                category = SoulProfileCategory.CINEMA,
                aspectRatio = AspectRatio.RATIO_16_9,
                film = FilmEmulationParams(grainAmount = 0.12f, halationAmount = 0.16f),
                optical = OpticalFilterParams(proMist = ProMistStrength.ONE_EIGHTH),
            ),
            CameraSoulProfile(
                id = "vintage_70s",
                name = "Vintage 70s Film",
                subtitle = "3:2 warm golden nostalgia · Pro-Mist 1/8 · grain & halation",
                engine = RawRenderingEngine.Spektrafilm,
                category = SoulProfileCategory.CINEMA,
                aspectRatio = AspectRatio.RATIO_3_2,
                colorBalance = ColorBalanceRgbParams(
                    enabled = true,
                    saturation = -0.04f,
                    shadowTintR = 0.02f, shadowTintB = -0.02f,
                    highlightTintR = 0.03f, highlightTintB = -0.025f,
                ),
                film = FilmEmulationParams(grainAmount = 0.20f, halationAmount = 0.14f),
                optical = OpticalFilterParams(proMist = ProMistStrength.ONE_EIGHTH),
            ),
            CameraSoulProfile(
                id = "true_hdr",
                name = "True HDR",
                subtitle = "4:3 ACES 2.0 JMh · RGC neon protection · OkLCh gamut",
                engine = RawRenderingEngine.Aces2,
                category = SoulProfileCategory.CINEMA,
                aspectRatio = AspectRatio.RATIO_4_3,
                wavelet = WaveletContrastParams(fine = 0.08f, medium = 0.10f),
            ),
            // --- 22 New Situation-Specific Zero-Tweak Pro Scene Modes ---
            // Street (5)
            CameraSoulProfile(
                id = "tokyo_rain",
                name = "Tokyo Rain",
                subtitle = "Fuji Classic Neg · wet neon cyan shadows & amber highlights",
                engine = RawRenderingEngine.FujifilmClassicNeg,
                category = SoulProfileCategory.STREET,
                aspectRatio = AspectRatio.RATIO_3_2,
                wavelet = WaveletContrastParams(fine = 0.12f, medium = 0.10f),
            ),
            CameraSoulProfile(
                id = "golden_market",
                name = "Golden Market",
                subtitle = "Nikon Rich Portrait · warm spices, golden skin & clean highs",
                engine = RawRenderingEngine.NikonRichPortrait,
                category = SoulProfileCategory.STREET,
                aspectRatio = AspectRatio.RATIO_4_3,
                wavelet = WaveletContrastParams(fine = 0.08f, medium = 0.08f),
            ),
            CameraSoulProfile(
                id = "subway_grime",
                name = "Subway Grime",
                subtitle = "Ricoh GR Positive · punchy contrast & gritty street texture",
                engine = RawRenderingEngine.RicohPositiveFilm,
                category = SoulProfileCategory.STREET,
                aspectRatio = AspectRatio.RATIO_3_2,
                wavelet = WaveletContrastParams(fine = 0.18f, medium = 0.14f),
            ),
            CameraSoulProfile(
                id = "architecture_crisp",
                name = "Architecture Crisp",
                subtitle = "Hasselblad HNCS · faithful straight lines & neutral concrete",
                engine = RawRenderingEngine.Hncs,
                category = SoulProfileCategory.STREET,
                aspectRatio = AspectRatio.RATIO_4_3,
                wavelet = WaveletContrastParams(fine = 0.14f, medium = 0.12f),
            ),
            CameraSoulProfile(
                id = "cafe_window",
                name = "Café Window",
                subtitle = "Fuji Classic Chrome · matte calm tones & soft window light",
                engine = RawRenderingEngine.FujifilmClassicChrome,
                category = SoulProfileCategory.STREET,
                aspectRatio = AspectRatio.RATIO_3_2,
                wavelet = WaveletContrastParams(fine = 0.04f, medium = 0.06f),
            ),
            // Nature (5)
            CameraSoulProfile(
                id = "misty_forest",
                name = "Misty Forest",
                subtitle = "Fuji Eterna · serene muted greens & soft lifted fog",
                engine = RawRenderingEngine.FujifilmEterna,
                category = SoulProfileCategory.NATURE,
                aspectRatio = AspectRatio.RATIO_16_9,
                wavelet = WaveletContrastParams(fine = 0.06f, medium = 0.08f),
            ),
            CameraSoulProfile(
                id = "desert_dunes",
                name = "Desert Dunes",
                subtitle = "Kodak 2383 · sculpted warm sand & deep clean shadows",
                engine = RawRenderingEngine.Kodak2383,
                category = SoulProfileCategory.NATURE,
                aspectRatio = AspectRatio.RATIO_16_9,
                wavelet = WaveletContrastParams(fine = 0.10f, medium = 0.12f),
            ),
            CameraSoulProfile(
                id = "ocean_turquoise",
                name = "Ocean Turquoise",
                subtitle = "Oppo LUMO×H · rich water gradients & smooth sea foam",
                engine = RawRenderingEngine.OppoLumoHasselblad,
                category = SoulProfileCategory.NATURE,
                aspectRatio = AspectRatio.RATIO_16_9,
                wavelet = WaveletContrastParams(fine = 0.08f, medium = 0.10f),
            ),
            CameraSoulProfile(
                id = "alpine_snow",
                name = "Alpine Snow",
                subtitle = "Pixel HDR+ · crisp clean snow without blown highlights",
                engine = RawRenderingEngine.GooglePixelHdr,
                category = SoulProfileCategory.NATURE,
                aspectRatio = AspectRatio.RATIO_4_3,
                wavelet = WaveletContrastParams(fine = 0.10f, medium = 0.08f),
            ),
            CameraSoulProfile(
                id = "autumn_foliage",
                name = "Autumn Foliage",
                subtitle = "Nikon Rich Portrait · golden leaves & warm amber depth",
                engine = RawRenderingEngine.NikonRichPortrait,
                category = SoulProfileCategory.NATURE,
                aspectRatio = AspectRatio.RATIO_3_2,
                wavelet = WaveletContrastParams(fine = 0.10f, medium = 0.10f),
            ),
            // People (4)
            CameraSoulProfile(
                id = "editorial_studio",
                name = "Editorial Studio",
                subtitle = "Hasselblad HNCS · skin texture preserved & smooth roll-off",
                engine = RawRenderingEngine.Hncs,
                category = SoulProfileCategory.PEOPLE,
                aspectRatio = AspectRatio.RATIO_4_3,
                wavelet = WaveletContrastParams(fine = 0.04f, medium = 0.06f),
            ),
            CameraSoulProfile(
                id = "candid_real_tone",
                name = "Candid Real Tone",
                subtitle = "Pixel HDR+ · accurate skin tones across all lighting",
                engine = RawRenderingEngine.GooglePixelHdr,
                category = SoulProfileCategory.PEOPLE,
                aspectRatio = AspectRatio.RATIO_4_3,
                wavelet = WaveletContrastParams(fine = 0.06f, medium = 0.06f),
            ),
            CameraSoulProfile(
                id = "warm_wedding",
                name = "Warm Wedding",
                subtitle = "Samsung Ivory · creamy skin, champagne whites & soft toe",
                engine = RawRenderingEngine.SamsungIvory,
                category = SoulProfileCategory.PEOPLE,
                aspectRatio = AspectRatio.RATIO_3_2,
                wavelet = WaveletContrastParams(fine = 0.02f, medium = 0.04f),
            ),
            CameraSoulProfile(
                id = "concert_performer",
                name = "Concert Performer",
                subtitle = "Sony S-Cinetone · protected stage skin & smooth spotlights",
                engine = RawRenderingEngine.SonySCinetone,
                category = SoulProfileCategory.PEOPLE,
                aspectRatio = AspectRatio.RATIO_3_2,
                wavelet = WaveletContrastParams(fine = 0.08f, medium = 0.08f),
            ),
            // Night (4)
            CameraSoulProfile(
                id = "neon_rain_reflections",
                name = "Neon Rain Reflections",
                subtitle = "RED IPP2 · rich reds/blues & soft neon sign roll-off",
                engine = RawRenderingEngine.RedIpp2,
                category = SoulProfileCategory.NIGHT,
                aspectRatio = AspectRatio.RATIO_16_9,
                wavelet = WaveletContrastParams(fine = 0.08f, medium = 0.10f),
            ),
            CameraSoulProfile(
                id = "blue_hour_city",
                name = "Blue Hour City",
                subtitle = "Xiaomi Leica Auth · moody -0.25 EV dusk & rich reds",
                engine = RawRenderingEngine.XiaomiLeicaAuth,
                category = SoulProfileCategory.NIGHT,
                aspectRatio = AspectRatio.RATIO_16_9,
                wavelet = WaveletContrastParams(fine = 0.10f, medium = 0.08f),
            ),
            CameraSoulProfile(
                id = "candlelight_table",
                name = "Candlelight Table",
                subtitle = "ARRI Reveal · warm intimate glow & smooth low-light skin",
                engine = RawRenderingEngine.ArriReveal,
                category = SoulProfileCategory.NIGHT,
                aspectRatio = AspectRatio.RATIO_3_2,
                wavelet = WaveletContrastParams(fine = 0.04f, medium = 0.06f),
            ),
            CameraSoulProfile(
                id = "milky_way_clear",
                name = "Milky Way Clear",
                subtitle = "ACES 2.0 · deep sky blacks & pinpoint star headroom",
                engine = RawRenderingEngine.Aces2,
                category = SoulProfileCategory.NIGHT,
                aspectRatio = AspectRatio.RATIO_4_3,
                wavelet = WaveletContrastParams(fine = 0.12f, medium = 0.06f),
            ),
            // Cinema (4)
            CameraSoulProfile(
                id = "hollywood_2383",
                name = "Hollywood 2383",
                subtitle = "Kodak 2383 Print · teal-slate shadows & golden highlights",
                engine = RawRenderingEngine.Kodak2383,
                category = SoulProfileCategory.CINEMA,
                aspectRatio = AspectRatio.RATIO_16_9,
                wavelet = WaveletContrastParams(fine = 0.06f, medium = 0.08f),
            ),
            CameraSoulProfile(
                id = "indie_eterna",
                name = "Indie Eterna",
                subtitle = "Fuji Eterna · muted cinematic pastels & wide latitude",
                engine = RawRenderingEngine.FujifilmEterna,
                category = SoulProfileCategory.CINEMA,
                aspectRatio = AspectRatio.RATIO_16_9,
                wavelet = WaveletContrastParams(fine = 0.04f, medium = 0.06f),
            ),
            CameraSoulProfile(
                id = "scifi_steel",
                name = "Sci-Fi Steel",
                subtitle = "RED IPP2 · crisp modern cinema contrast & cool blues",
                engine = RawRenderingEngine.RedIpp2,
                category = SoulProfileCategory.CINEMA,
                aspectRatio = AspectRatio.RATIO_16_9,
                wavelet = WaveletContrastParams(fine = 0.10f, medium = 0.12f),
            ),
            CameraSoulProfile(
                id = "alexa_documentary",
                name = "Alexa Documentary",
                subtitle = "ARRI LogC3 Reveal · natural skin & wide rolled-off highs",
                engine = RawRenderingEngine.ArriReveal,
                category = SoulProfileCategory.CINEMA,
                aspectRatio = AspectRatio.RATIO_16_9,
                wavelet = WaveletContrastParams(fine = 0.04f, medium = 0.08f),
            ),
            // Retro Film Presets (6)
            CameraSoulProfile(
                id = "retro_portra_400",
                name = "Kodak Portra 400",
                subtitle = "Retro Film · creamy warm skin tones, gentle grain & pastel highs",
                engine = RawRenderingEngine.SoftPortrait,
                category = SoulProfileCategory.RETRO_FILM,
                aspectRatio = AspectRatio.RATIO_3_2,
                film = FilmEmulationParams(grainAmount = 0.16f, halationAmount = 0.04f),
                wavelet = WaveletContrastParams(fine = 0.04f, medium = 0.06f),
            ),
            CameraSoulProfile(
                id = "retro_kodachrome_64",
                name = "Kodachrome 64",
                subtitle = "Retro Film · archival slide contrast, deep reds & crisp cyans",
                engine = RawRenderingEngine.FujifilmClassicChrome,
                category = SoulProfileCategory.RETRO_FILM,
                aspectRatio = AspectRatio.RATIO_3_2,
                film = FilmEmulationParams(grainAmount = 0.12f, halationAmount = 0f),
                wavelet = WaveletContrastParams(fine = 0.10f, medium = 0.10f),
            ),
            CameraSoulProfile(
                id = "retro_velvia_50",
                name = "Fuji Velvia 50",
                subtitle = "Retro Film · vivid slide saturation & punchy golden landscapes",
                engine = RawRenderingEngine.RicohPositiveFilm,
                category = SoulProfileCategory.RETRO_FILM,
                aspectRatio = AspectRatio.RATIO_3_2,
                film = FilmEmulationParams(grainAmount = 0.08f, halationAmount = 0f),
                wavelet = WaveletContrastParams(fine = 0.12f, medium = 0.10f),
            ),
            CameraSoulProfile(
                id = "retro_vision3_500t",
                name = "Kodak Vision3 500T",
                subtitle = "Retro Film · tungsten cinema shadows, warm amber glow & halation",
                engine = RawRenderingEngine.Kodak2383,
                category = SoulProfileCategory.RETRO_FILM,
                aspectRatio = AspectRatio.RATIO_16_9,
                film = FilmEmulationParams(grainAmount = 0.22f, halationAmount = 0.18f),
                wavelet = WaveletContrastParams(fine = 0.06f, medium = 0.08f),
            ),
            CameraSoulProfile(
                id = "retro_cinestill_800t",
                name = "CineStill 800T",
                subtitle = "Retro Film · night neon cyan-red palette & signature red halation",
                engine = RawRenderingEngine.FujifilmClassicNeg,
                category = SoulProfileCategory.RETRO_FILM,
                aspectRatio = AspectRatio.RATIO_3_2,
                film = FilmEmulationParams(grainAmount = 0.26f, halationAmount = 0.24f),
                wavelet = WaveletContrastParams(fine = 0.08f, medium = 0.08f),
            ),
            CameraSoulProfile(
                id = "retro_instant_polaroid",
                name = "Instant Polaroid",
                subtitle = "Retro Film · nostalgic fade, soft warm whites & organic grain",
                engine = RawRenderingEngine.FujifilmEterna,
                category = SoulProfileCategory.RETRO_FILM,
                aspectRatio = AspectRatio.RATIO_4_3,
                film = FilmEmulationParams(grainAmount = 0.24f, halationAmount = 0.12f),
                wavelet = WaveletContrastParams(fine = 0.02f, medium = 0.06f),
            ),
        )
    }
}

/**
 * Pure-math Smart Scene Engine Auto-Selector: recommends the strongest rendering engine
 * using live histogram highlight/shadow clipping, detected subject presence, and shooting mode.
 */
object SmartEngineSelector {
    data class Recommendation(
        val engine: RawRenderingEngine,
        val reason: String,
    )

    fun recommend(
        highlightRatio: Float,
        shadowRatio: Float,
        hasFaceOrSubject: Boolean,
        isNight: Boolean,
        isVideo: Boolean,
    ): Recommendation = when {
        isVideo -> Recommendation(RawRenderingEngine.Jp2499, "Filmic shadow density & smooth highlight rolloff")
        isNight -> Recommendation(RawRenderingEngine.OppoLumoHasselblad, "Velvety night shadows & controlled neon LEDs")
        highlightRatio > 0.12f -> Recommendation(RawRenderingEngine.Aces2, "Bright highlights · ACES RGC hue-locked protection")
        hasFaceOrSubject -> Recommendation(RawRenderingEngine.Canon, "Detected subject · flattering natural skin tones")
        shadowRatio > 0.18f -> Recommendation(RawRenderingEngine.OpenDRT, "High contrast scene · clean shadow toe")
        else -> Recommendation(RawRenderingEngine.Hncs, "Balanced scene · Hasselblad natural color")
    }
}

/**
 * Automatic mode-aware defaults applied when switching camera modes (`PHOTO`, `PORTRAIT`,
 * `NIGHT`, `PRO`, `VIDEO`) so each mode immediately starts with its strongest tuning.
 */
object ModeAutoPreset {
    fun forTabName(tabName: String): CameraSoulProfile = when (tabName.uppercase()) {
        "PORTRAIT" -> CameraSoulProfile(
            id = "mode_portrait",
            name = "Portrait Auto",
            subtitle = "Canon skin tones · clean natural rendering",
            engine = RawRenderingEngine.Canon,
            category = SoulProfileCategory.PEOPLE,
        )
        "NIGHT" -> CameraSoulProfile(
            id = "mode_night",
            name = "Night Auto",
            subtitle = "Oppo LUMO×H · velvety night shadows",
            engine = RawRenderingEngine.OppoLumoHasselblad,
            category = SoulProfileCategory.NIGHT,
        )
        "PRO" -> CameraSoulProfile(
            id = "mode_pro",
            name = "Pro Auto",
            subtitle = "ACES 2.0 · RGC neon protection · clean reference",
            engine = RawRenderingEngine.Aces2,
            category = SoulProfileCategory.CINEMA,
        )
        "VIDEO" -> CameraSoulProfile(
            id = "mode_video",
            name = "Video Auto",
            subtitle = "JP2499 DRT · filmic cinema rolloff",
            engine = RawRenderingEngine.Jp2499,
            category = SoulProfileCategory.CINEMA,
        )
        else -> CameraSoulProfile(
            id = "mode_photo",
            name = "Photo Auto",
            subtitle = "HNCS natural color · clean optics",
            engine = RawRenderingEngine.Hncs,
            category = SoulProfileCategory.STREET,
        )
    }
}
