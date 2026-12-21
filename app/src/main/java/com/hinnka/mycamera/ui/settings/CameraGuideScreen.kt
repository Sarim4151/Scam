package com.hinnka.mycamera.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.ml.LiveDepthBackend
import com.hinnka.mycamera.ml.SceneDetectorBackend
import com.hinnka.mycamera.ml.SubjectMaskBackend

/**
 * Complete in-app reference guide explaining every camera mode, all 21 RAW rendering engines,
 * every AI/computational model (and what it does), Virtual Lighting Studio, noise/detail tech,
 * and Pro video tools.
 */
@Composable
fun CameraGuideScreen(
    onBack: (() -> Unit)? = null,
    autoSceneEnabled: Boolean = false,
    activeSceneBackend: com.hinnka.mycamera.ml.SceneDetectorBackend = com.hinnka.mycamera.ml.SceneDetectorBackend.ML_KIT_FAST,
    activeMaskBackend: SubjectMaskBackend = SubjectMaskBackend.AUTO_BEST,
    activeLiveDepthBackend: LiveDepthBackend = LiveDepthBackend.AUTO_FAST,
    keepManualEngine: Boolean = false,
    onKeepManualEngineToggle: ((Boolean) -> Unit)? = null,
    onAutoSceneToggle: ((Boolean) -> Unit)? = null,
    onSceneBackendSelected: ((com.hinnka.mycamera.ml.SceneDetectorBackend) -> Unit)? = null,
    onMaskBackendSelected: ((SubjectMaskBackend) -> Unit)? = null,
    onLiveDepthBackendSelected: ((LiveDepthBackend) -> Unit)? = null,
    onOpenModelCatalog: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val accent = Color(0xFFFF4D36)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0A))
            .then(if (onBack != null) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier),
    ) {
        if (onBack != null) {
            androidx.compose.foundation.layout.Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Text(
                        text = "←",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Text(
                    text = "Scam Guide & Models",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onBack != null) Modifier.fillMaxSize().verticalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (onAutoSceneToggle != null && onSceneBackendSelected != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF151515))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto Scene & Subject Detection",
                                color = accent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Automatically tunes engine, texture, lighting & bokeh per scene",
                                color = Color(0xFFB5B5B5),
                                fontSize = 11.sp,
                            )
                        }
                        androidx.compose.material3.Switch(
                            checked = autoSceneEnabled,
                            onCheckedChange = onAutoSceneToggle,
                        )
                    }
                    if (onKeepManualEngineToggle != null) {
                        androidx.compose.foundation.layout.Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Keep Manual Engine on Mode Switch",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "Switching modes still updates texture/bokeh/low-light without changing your chosen engine",
                                    color = Color(0xFFB5B5B5),
                                    fontSize = 10.sp,
                                    lineHeight = 14.sp,
                                )
                            }
                            androidx.compose.material3.Switch(
                                checked = keepManualEngine,
                                onCheckedChange = onKeepManualEngineToggle,
                            )
                        }
                    }
                    Text(
                        text = "Scene Detection Model (Auto Scene)",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Downloaded .tflite models run directly on the viewfinder. Options marked DOWNLOAD FIRST fall back to ML Kit until installed.",
                        color = Color(0xFF93C5FD),
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                    )
                    com.hinnka.mycamera.ml.SceneDetectorBackend.entries.forEach { backend ->
                        val selected = backend == activeSceneBackend
                        val ready = backend.isReady(context)
                        val badge = when {
                            backend.isBundled -> "BUILT-IN"
                            ready -> "READY ✓"
                            else -> "DOWNLOAD FIRST (fallback: ML Kit)"
                        }
                        androidx.compose.foundation.layout.Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) accent.copy(alpha = 0.22f) else Color(0xFF202020))
                                .clickable { onSceneBackendSelected(backend) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = backend.label,
                                    color = if (selected) accent else Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "$badge · ${backend.description}",
                                    color = if (ready) Color(0xFF7BE495) else Color(0xFFFFB74D),
                                    fontSize = 10.sp,
                                    lineHeight = 14.sp,
                                )
                            }
                            if (selected) {
                                Text("●", color = accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (onMaskBackendSelected != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Live Segmentation Model (Lighting & Bokeh)",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        SubjectMaskBackend.entries.forEach { maskBackend ->
                            val selected = maskBackend == activeMaskBackend
                            val ready = maskBackend.isReady(context)
                            val badge = when {
                                maskBackend.isBundled -> "BUILT-IN"
                                ready -> "READY ✓"
                                else -> "DOWNLOAD FIRST (fallback: ML Kit)"
                            }
                            androidx.compose.foundation.layout.Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) accent.copy(alpha = 0.22f) else Color(0xFF202020))
                                    .clickable { onMaskBackendSelected(maskBackend) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = maskBackend.label,
                                        color = if (selected) accent else Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "$badge · ${maskBackend.description}",
                                        color = if (ready) Color(0xFF7BE495) else Color(0xFFFFB74D),
                                        fontSize = 10.sp,
                                        lineHeight = 14.sp,
                                    )
                                }
                                if (selected) {
                                    Text("●", color = accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    if (onLiveDepthBackendSelected != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Live Depth Model (3D Lighting Normals)",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        LiveDepthBackend.entries.forEach { depthBackend ->
                            val selected = depthBackend == activeLiveDepthBackend
                            val ready = depthBackend.isReady(context)
                            val isHeavy = depthBackend == LiveDepthBackend.APPLE_DEPTH_PRO_2
                            val badge = when {
                                depthBackend.isBundled -> "BUILT-IN"
                                ready && isHeavy -> "READY ✓ (HEAVY)"
                                ready -> "READY ✓"
                                else -> "DOWNLOAD FIRST"
                            }
                            androidx.compose.foundation.layout.Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) accent.copy(alpha = 0.22f) else Color(0xFF202020))
                                    .clickable { onLiveDepthBackendSelected(depthBackend) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = depthBackend.label,
                                        color = if (selected) accent else Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "$badge · ${depthBackend.description}",
                                        color = when {
                                            isHeavy -> Color(0xFFFF8A65)
                                            ready -> Color(0xFF7BE495)
                                            else -> Color(0xFFFFB74D)
                                        },
                                        fontSize = 10.sp,
                                        lineHeight = 14.sp,
                                    )
                                }
                                if (selected) {
                                    Text("●", color = accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    if (onOpenModelCatalog != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Download / Manage AI Models →",
                            color = accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(accent.copy(alpha = 0.14f))
                                .clickable { onOpenModelCatalog() }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }
            GuideCard(
                title = "Camera Modes (Auto-Tuned)",
                accent = accent,
                items = listOf(
                    "Photo" to "Automatically selects HNCS natural color with clean optics and balanced dynamic range.",
                    "Portrait" to "Switches to Canon skin tones, enables Natural Portrait Texture (frequency separation + melanin-safe skin harmonizer + fur/hair pop), Helios-44 swirl bokeh, and prompts to download Depth Anything only if no depth model is installed or imported.",
                    "Night" to "Selects Oppo LUMO×H velvety shadows + Zero-DCE low-light lift. Gyro-aware bursts keep handheld shots sharp and skies dark.",
                    "Pro" to "Uses ACES 2.0 (JMh + RGC neon protection + OkLCh gamut mapping) with clean reference output and full manual SS/ISO/EV/WB/MF.",
                    "Video" to "Uses JP2499 DRT filmic cinema rolloff. Supports Histogram, Vectorscope, Audio Console (with ✕ close), Teleprompter, False Color, Zebras, Anamorphic desqueeze, and 180° shutter.",
                ),
            )

            GuideCard(
                title = "AI & Computational Models (What Each Does)",
                accent = Color(0xFF60A5FA),
                items = listOf(
                    "Depth Anything V2 / V3" to "Estimates real 3D depth maps live in the viewfinder. Powers both Portrait Bokeh AND smoothed 3D surface normals for Virtual Lighting Studio. Prompts for confirmation before downloading (skipped if you imported your own model).",
                    "ML Kit Subject Segmentation" to "Built-in via Play Services (zero extra download). Automatically detects ANY prominent foreground subject — people, pets, food, cars, plants, products — for object-aware lighting and texture pop.",
                    "ML Kit Image Labeling (Auto Scene)" to "Ultra-light offline 400+ scene/object classifier (~15ms) used when Auto Scene is ON. Automatically picks the best engine, texture, bokeh, and low-light profile for Portraits, Pets, Food, Sunsets, Night, Nature, and Street. Switch models anytime (ML Kit Fast / Pure Math / Custom).",
                    "Real-ESRGAN General x4v3 / x4plus" to "4× photo restoration & fine-texture recovery inside Gallery → Edit → 4× Upscale.",
                    "QuickSRNet Large (4×)" to "Fast mobile super-resolution tuned for zoomed crops (>3× digital zoom).",
                    "SESR-M5 (Float / W8A8)" to "Ultra-fast sparse super-resolution for low-power crisp zoom detail. Auto-prepared when auto AI zoom upscale is enabled.",
                    "Custom .tflite Import (Up to 2 GB)" to "Memory-mapped (mmap) loader safely imports large custom depth or restoration models even on 6 GB RAM phones.",
                ),
            )

            GuideCard(
                title = "All 21 RAW Rendering Engines",
                accent = Color(0xFFFF7A00),
                items = listOf(
                    "ACES 2.0 / JP2499 / OpenDRT" to "Flagship cinema display transforms with ACES Reference Gamut Compression (stops neon/LED magenta clipping) and OkLCh hue-locked gamut mapping.",
                    "Leica / HNCS / Canon / Lumix" to "True camera-inspired colorimetric profiles calibrated for rangefinder micro-contrast, medium-format smoothness, flattering skin, or crisp hybrid video.",
                    "Oppo LUMO×H / Oppo Master / Apple Photonic / Galaxy S26 / Sony" to "Flagship smartphone color science with velvety shadows, skin protection, and restrained foliage greens.",
                    "Spektrafilm / Fotufilm / AgX / Sigmoid / Filmic" to "Physical film & scene-referred darkroom curves (with RGC neon protection on AgX/Sigmoid/Filmic).",
                    "Neutral / Soft Portrait / Silver Monochrome / Standard" to "Reference neutral, gentle portrait tones, true high-contrast B&W, and Adobe DCP baseline.",
                ),
            )

            GuideCard(
                title = "Virtual Lighting Studio (25 Styles + 3D Normals)",
                accent = Color(0xFF2EC4B6),
                items = listOf(
                    "Draggable 2D Light Orb" to "Move light 0–360° around your person, pet, or object in real time in linear space.",
                    "View / Mask / Norm Pill" to "Tap inside the Lighting Studio to inspect the live object cutout (Mask) or packed 3D surface normals (Norm).",
                    "Auto Subject Detection" to "Uses hardware face tracking + ML Kit Subject Segmentation + depth-derived 3D normals (Half-Lambert diffuse + Blinn-Phong catchlight + Fresnel rim).",
                    "Camera Soul Profiles" to "Bundles complete Leica M9, XPan Street, Cine 65mm, Night Noir, Portrait Studio, and True HDR setups in 1 tap.",
                ),
            )

            GuideCard(
                title = "Noise, Detail & Color Science",
                accent = Color(0xFF4CD964),
                items = listOf(
                    "Anscombe VST + HDR+ Wiener" to "Transforms signal-dependent Poisson-Gaussian noise into uniform unit-variance noise before overlapping tile Wiener merging — clean shadows without watercolor smoothing.",
                    "AMD FidelityFX CAS / RCAS" to "Adaptive sharpening that enhances soft texture while backing off on sharp edges and high-ISO noise (zero ringing halos).",
                    "Natural Portrait Texture" to "Frequency separation evens blotchy low-frequency skin tone while preserving 100% of pores, hair, and pet fur, with melanin-safe YCbCr harmonizing.",
                    "Per-Lens Gray Card WB" to "Samples the center viewfinder patch to save exact per-lens temperature & tint offsets for tricky indoor LEDs.",
                ),
            )

            GuideCard(
                title = "Pro Video & Capture Tools",
                accent = Color(0xFFE5E7EB),
                items = listOf(
                    "Histogram / Vectorscope / Audio Console" to "Tap any scope pill or the ✕ button to open and close instantly in both Pro and Video modes.",
                    "Live Composite / Multi-Exposure / Virtual ND" to "Open from the MORE drawer for light trails, double exposures, and handheld silky water.",
                    "Focus Peaking / Rack Focus / Zoom Ramp" to "Smooth cinema focus pulls, smooth zoom ramps, and framing guides (2.39:1, 16:9, 4:3, XPAN).",
                ),
            )

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun GuideCard(
    title: String,
    accent: Color,
    items: List<Pair<String, String>>,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF151515))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            color = accent,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
        items.forEach { (heading, body) ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = heading,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = body,
                    color = Color(0xFFB5B5B5),
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
            }
        }
    }
}
