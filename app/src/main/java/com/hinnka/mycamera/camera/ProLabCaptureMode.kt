package com.hinnka.mycamera.camera

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ProLabModeGroup(val label: String) {
    AI_LAB("ai_lab"),
    CINEMA_FX("cinema_fx"),
    STREET("street"),
    SMART_LAB("smart_lab"),
    STUDIO_2("studio_2"),
    STUDIO_3("studio_3"),
    SPECIAL("special"),
}

/**
 * Every photo-taking tool from Pro Lab exposed as an armable camera mode:
 * Selecting a mode closes Pro Lab, shows a sleek floating pill above the clear viewfinder,
 * and lets the user frame and shoot with the real shutter button.
 */
enum class ProLabCaptureMode(
    val title: String,
    val hint: String,
    val group: ProLabModeGroup,
    val actionId: String,
) {
    // Special / Stack
    ADD_ME("Add Me", "Shot 1 scene, then Shot 2 with ghost", ProLabModeGroup.SPECIAL, "add_me"),
    MOON_AI("Moon Zoom AI", "Frame moon & tap shutter", ProLabModeGroup.SPECIAL, "moon_ai"),
    GRADUATED_ND("Graduated ND", "Soft split-horizon sky darkening", ProLabModeGroup.SPECIAL, "graduated_nd"),
    PRE_RELEASE("Pre-Release Burst", "Saves moment just before shutter", ProLabModeGroup.SPECIAL, "pre_release"),
    QUICK_SHUTTER("Quick Shutter", "Low-latency fast action/pets/kids", ProLabModeGroup.SPECIAL, "quick_shutter"),
    BEST_TAKE("Best Take Burst", "Scores & picks sharpest frame", ProLabModeGroup.SPECIAL, "best_take"),

    // AI Lab (7)
    ADAPTIVE_LUT("Adaptive 3D LUT", "Dynamic scene color blend", ProLabModeGroup.AI_LAB, "adaptive_lut"),
    WB_RESCUE("WB Rescue", "Fix color cast on shutter", ProLabModeGroup.AI_LAB, "wb_rescue"),
    EXPOSURE_RESCUE("Exposure Rescue", "Lift shadows & recover sky", ProLabModeGroup.AI_LAB, "exposure_rescue"),
    DEEP_LPF("DeepLPF Filters", "Sky ND + subject spotlight", ProLabModeGroup.AI_LAB, "deeplpf"),
    TIME_RELIGHT("Time-of-Day Relight", "Golden/Blue/Sunset/Twilight", ProLabModeGroup.AI_LAB, "relight_mood"),
    NIGHT_DEBLUR("DarkIR Night Deblur", "Anti-ringing night deblur", ProLabModeGroup.AI_LAB, "deblur_night"),
    ASTRO_DARK_SUB("Astro Dark-Sub", "Subtract stored dark frame", ProLabModeGroup.AI_LAB, "astro_subtract"),

    // Cinema FX (8)
    HALATION_BLOOM("Halation & Bloom", "Warm red/amber film glow", ProLabModeGroup.CINEMA_FX, "halation_bloom"),
    ANAMORPHIC("Anamorphic Streaks", "Cinema flare on bright lights", ProLabModeGroup.CINEMA_FX, "anamorphic_streaks"),
    ORGANIC_GRAIN("Organic Film Grain", "Midtone/shadow analog grain", ProLabModeGroup.CINEMA_FX, "organic_grain"),
    AUTO_BEST_TAKE("Auto Best Take", "4-frame sharpest blink-fixer", ProLabModeGroup.CINEMA_FX, "auto_best_take"),
    ZEISS_BOKEH("ZEISS Bokeh", "Distagon/Planar/Sonnar/Biotar", ProLabModeGroup.CINEMA_FX, "zeiss_bokeh"),
    SUPER_STAGE("Super Stage -1EV", "Concert highlight lock", ProLabModeGroup.CINEMA_FX, "super_stage"),
    LIGHTNING_SNAP("Lightning Snap", "5-frame fast action burst", ProLabModeGroup.CINEMA_FX, "lightning_snap"),
    TELESCOPE_BOOST("AI Telescope Boost", "Edge-aware 3x–10x zoom detail", ProLabModeGroup.CINEMA_FX, "telescope_boost"),

    // Street & Optics (7)
    HDF_MIST("HDF Black Mist", "Soft specular highlight glow", ProLabModeGroup.STREET, "hdf_mist"),
    XPAN_65X24("XPan 65:24", "Wide panorama + gate frame", ProLabModeGroup.STREET, "xpan_65x24"),
    ACTION_PAN("Action Pan", "Subject-locked motion blur", ProLabModeGroup.STREET, "action_pan"),
    DEGLARE("Reflection Reducer", "Polarizer glare removal", ProLabModeGroup.STREET, "deglare"),
    APO_CLEAN("APO Fringe Clean", "Lateral CA edge cleanup", ProLabModeGroup.STREET, "apo_clean"),
    HYPERMICRO("Hypermicro Macro", "3.4:1 texture clarity polish", ProLabModeGroup.STREET, "hypermicro"),
    CONTACT_SHEET("3×3 Contact Sheet", "9-frame analog burst strip", ProLabModeGroup.STREET, "contact_sheet"),

    // Smart Lab (1)
    SKYGLOW_CUT("Sky-Glow Cut", "Clean urban night sky", ProLabModeGroup.SMART_LAB, "skyglow_cut"),

    // Studio 2 (4)
    FILM_EMU("Film Emulation", "Teal/Cross/Infrared/Fade", ProLabModeGroup.STUDIO_2, "apply_emu"),
    STAR_TRAILS("Star-Trail Stack", "6-frame max-bright arcs", ProLabModeGroup.STUDIO_2, "star_trails"),
    PORTRAIT_POLISH("Portrait Polish", "Skin warmth + eye catchlight", ProLabModeGroup.STUDIO_2, "portrait_polish"),
    FOOD_BOOST("Food Boost", "Warmth + crisp plate detail", ProLabModeGroup.STUDIO_2, "food_boost"),

    // Studio 3 (5)
    SILKY_WATER("Silky Water 6×", "6-frame smooth long exposure", ProLabModeGroup.STUDIO_3, "silky_water"),
    TRAFFIC_TRAILS("Traffic Trails 8×", "8-frame bright light streaks", ProLabModeGroup.STUDIO_3, "traffic_trails"),
    DEHAZE("Dehaze", "Cut atmospheric haze/smog", ProLabModeGroup.STUDIO_3, "dehaze"),
    LANDSCAPE_SEP("Landscape Sky/Leaf", "Deeper sky + natural greens", ProLabModeGroup.STUDIO_3, "landscape_sep"),
    PRODUCT_STUDIO("Product Studio", "Clean neutral backdrop polish", ProLabModeGroup.STUDIO_3, "product_polish"),
    ;

    companion object {
        fun findByAction(group: ProLabModeGroup, actionId: String): ProLabCaptureMode? =
            entries.firstOrNull { it.group == group && it.actionId == actionId }
    }
}

object ActiveProLabModeStore {
    private val _active = MutableStateFlow<ProLabCaptureMode?>(null)
    val active: StateFlow<ProLabCaptureMode?> = _active.asStateFlow()

    fun select(mode: ProLabCaptureMode?) {
        _active.value = mode
    }

    fun clear() {
        _active.value = null
    }
}
