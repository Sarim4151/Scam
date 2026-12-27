package com.hinnka.mycamera.ui.camera

/**
 * Flagship camera mode hierarchy keeping the primary carousel clean while exposing
 * specialized computational modes under a structured More drawer.
 */
enum class PrimaryCameraTab(val label: String) {
    PHOTO("Photo"),
    PORTRAIT("Portrait"),
    NIGHT("Night"),
    PRO("Pro"),
    VIDEO("Video"),
    MORE("More"),
}

data class SecondaryCameraModeItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String? = null,
)

object ModeCatalog {
    val moreModes = listOf(
        SecondaryCameraModeItem("concert", "Concert Mode", "Spotlight guard, anti-flicker, bass limiter & stealth HUD", "NEW"),
        SecondaryCameraModeItem("darkroom_roll", "Darkroom Roll", "Sealed 12/24/36-frame roll, develop contact sheet later", "NEW"),
        SecondaryCameraModeItem("ghost_guide", "Ghost Guide", "Onion-skin re-photography overlay with edge-match %", "NEW"),
        SecondaryCameraModeItem("zone_trap_focus", "Zone-Trap Focus", "Auto-fire when subject crosses your locked focus plane", "NEW"),
        SecondaryCameraModeItem("multiple_exposure", "Multiple Exposure", "Blend 2–9 shots live with Screen/Add/Lighten", "NEW"),
        SecondaryCameraModeItem("retro_film", "Retro Film", "Portra, Kodachrome, Velvia, Vision3 & Instant looks", "NEW"),
        SecondaryCameraModeItem("document_scan", "Document Scan", "Auto crop & DewarpNet perspective flattening"),
        SecondaryCameraModeItem("light_painting", "Light Painting", "Live Composite trails without blowing highlights"),
        SecondaryCameraModeItem("virtual_nd", "Live ND", "Handheld silky-water long exposure simulation"),
        SecondaryCameraModeItem("super_res", "Super-Res Zoom", "Multi-frame alignment & 12MP+ detail upscaling"),
        SecondaryCameraModeItem("pro_assist", "Pro Assist", "Focus peaking styles & IRE false color / zebras"),
    )
}
