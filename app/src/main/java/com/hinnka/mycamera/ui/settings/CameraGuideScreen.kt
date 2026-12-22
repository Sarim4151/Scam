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
                    "Street" to "Fast candid shooting with punchy Leica-inspired contrast, quick tap-to-focus, and clean minimalist controls.",
                    "Photo" to "Automatically selects HNCS natural color with clean optics, balanced dynamic range, and smart multi-frame noise reduction.",
                    "Pro" to "Uses ACES 2.0 (JMh + RGC neon protection + OkLCh gamut mapping) with clean reference output and full manual Shutter Speed, ISO, EV, White Balance, and Manual Focus.",
                    "Portrait" to "Switches to Canon skin tones, enables Natural Portrait Texture (frequency separation + melanin-safe skin harmonizer + fur/hair pop), Helios-44 swirl bokeh, and works with any installed depth/segmentation model.",
                    "Cinema / Video" to "Uses JP2499 DRT filmic cinema rolloff with Histogram, Vectorscope, Audio Console (with ✕ close), Teleprompter, False Color, Zebras, Anamorphic desqueeze, and 180° shutter.",
                    "Night / Astro" to "Selects Oppo LUMO×H velvety shadows + Zero-DCE low-light lift. Gyro-aware multi-frame bursts keep handheld shots sharp and skies clean; Astro Sigma-Clip removes hot pixels and star streaks.",
                    "Selfie" to "Mirror-aware front-camera capture with Portrait skin protection and Selfie Multiclass 256 hair/skin mask priority when installed.",
                ),
            )

            GuideCard(
                title = "Viewfinder, Top HUD & Lens Controls",
                accent = Color(0xFFF59E0B),
                items = listOf(
                    "RAW / P3 / HDR Badges" to "Shows active capture format (RAW/JPEG), Display P3 wide-gamut color, and UltraHDR gainmap status.",
                    "Rendering Engine Picker" to "Switches between all 21 calibrated RAW rendering engines live in the viewfinder and on final saved photos.",
                    "Aspect Ratio Pill" to "Cycles through 4:3, 16:9, 1:1, and 21:9 (XPan-style wide) across Photo modes.",
                    "A/B Split Compare" to "Divides the viewfinder to compare your active engine/LUT against the clean baseline in real time.",
                    "Histogram & Scopes" to "Tap Histogram (or Vectorscope in Video) to toggle live luminance/color exposure monitoring; tap again or ✕ to close.",
                    "Lens Focal Pills (26 / 35 / 50 / 85 / 200)" to "Switches between physical lenses and optical/in-sensor crop focal lengths cleanly.",
                    "Tap to Focus / Long-Press AE/AF Lock" to "Sets focus & metering directly on your subject; pinned tool pills let you tweak active tools right on the viewfinder.",
                ),
            )

            GuideCard(
                title = "Every MORE Menu (Bento) Option Explained",
                accent = Color(0xFFA78BFA),
                items = listOf(
                    "Scene Modes (26 Pro Presets)" to "Open MORE → Scene Modes for Street Candid, Street B&W, XPan, Architecture, Rainy Street, Landscape Pro, Golden Hour, Blue Hour, Sunset HDR, Fog & Mist, Beach & Snow, Botanical, Portrait Studio, Soft Window Portrait, Pet & Wildlife, Macro, Food & Cafe, Product Clean, Night City, Neon Cyberpunk, Night Noir, Concert & Stage, Astro/Milky Way, Cine 65mm, Vintage 70s, and True HDR. Turn ON 'Keep Selected Engine' to use your own rendering engine while auto-applying all mode settings.",
                    "Lighting Studio" to "Opens the 3D Virtual Lighting Studio (25 styles, draggable orb, View/Mask/Norm overlay, dual-gel & gobo effects).",
                    "Focus Peaking" to "Highlights crisp in-focus edges live in the viewfinder for accurate manual focus.",
                    "Priority + Hyperfocal" to "Cycles AE priority mode (Manual / Shutter / Aperture) alongside live hyperfocal distance readout.",
                    "Macro" to "Enables close-focus optimization for flowers, food, and tabletop details.",
                    "Night / Astro" to "Cycles handheld Night Sight and Astro stacking modes for dark scenes and night skies.",
                    "Virtual ND" to "Simulates physical neutral-density filters (multi-frame averaging) for silky water and motion blur without clipping.",
                    "Vintage Bokeh" to "Applies fast live optical aperture shaping (Helios-44 Swirl, Noctilux Cat's-Eye, 6/7/9-Blade, Spherical Glow) over the subject mask.",
                    "EXIF Frame" to "Adds clean camera-brand borders stamped with focal length, aperture, shutter speed, and ISO.",
                    "Auto Upright" to "Uses device tilt sensors to keep architectural verticals straight.",
                    "Live Comp." to "Brighten-only multi-frame exposure stacking for light painting, fireworks, and star trails without blowing out the background.",
                    "Multi-Exp." to "Combines multiple shots into one artistic double/multiple-exposure photograph.",
                    "Red Night UI" to "Turns camera controls deep red to preserve dark-adapted night vision for astrophotography.",
                    "Focus Bracket" to "Captures a sequence of images shifting focus slightly for later focus stacking.",
                    "Interval" to "Automated intervalometer timer for timelapse sequences.",
                    "Export .cube" to "Exports your active Rendering Engine + Color Balance RGB as a standard 33³ .cube LUT to Downloads/Scam_LUTs/.",
                    "Teleprompter" to "Scrolling on-screen script overlay for talking-head video recording.",
                    "Import Depth" to "Imports any local compatible .tflite depth model (up to 2 GB via mmap, zero heap spike).",
                    "HDR+ Bracket" to "Captures multi-EV exposure brackets and merges highlights + shadows cleanly.",
                    "Lens Cal. (Gray Card)" to "Samples the center viewfinder patch to save exact per-lens WB temperature & tint calibration.",
                    "Mic Input" to "Detects and refreshes USB/Bluetooth/3.5mm external microphones for video.",
                    "Model Links" to "Opens Direct AI Model Downloads to download, inspect size, or delete every Depth, Object, Segmentation, Scene & Super-Res model.",
                    "Depth Bokeh" to "Turns on live subject/depth-separated background blur on the viewfinder.",
                    "Lens Corr." to "Applies geometric distortion, chromatic aberration (TCA), and vignette correction.",
                    "Astro Mode" to "Switches Astro stacking mode (e.g., Sigma-Clip outlier rejection for satellite/airplane trails).",
                    "Match Look (Photo → .cube)" to "Pick any reference photo to extract its shadow/mid/highlight color mood into a usable 3D .cube LUT in Downloads/Scam_LUTs/.",
                    "AEB Bracket" to "Auto Exposure Bracketing (±EV sequence) for tricky high-contrast scenes.",
                    "Blinkies" to "Flashes red/blue clip warnings over blown highlights and crushed shadows.",
                    "Zoom Ramp" to "Smooth motorized-style cinema zoom transitions during video recording.",
                    "Rack Focus" to "Smooth automated focus pulls between two distances while filming.",
                    "Cine Guide" to "Overlays framing guides (2.39:1 scope, 16:9, 4:3, XPAN, safe zones).",
                    "Auto Zoom SR (>3×)" to "Automatically runs your installed SRNet/ESRGAN model after capture whenever zoom is 3× or higher.",
                    "Auto ESRGAN" to "Automatically runs your best installed SESR-M5 / QuickSRNet / Real-ESRGAN model on every captured photo (losslessly copies enhanced JPEG to DCIM/Scam/*_SR.jpg, preserving EXIF).",
                    "Zero-DCE" to "Lightweight neural-inspired curve enhancement that gently lifts dark shadows in low light.",
                    "Neural AWB" to "Adaptive white-balance correction that tames mixed indoor LED/tungsten color casts.",
                    "AI Restore" to "Imports a custom .tflite restoration/upscaling model (shows active model name when ready).",
                    "Load / Save C1 & C2" to "Saves and recalls your complete custom shooting banks (engine, settings, mode setup) in 1 tap.",
                ),
            )

            GuideCard(
                title = "AI & Computational Models (Download & Delete)",
                accent = Color(0xFF60A5FA),
                items = listOf(
                    "Manage & Delete Models" to "Open Settings → Direct AI Model Downloads (or MORE → Model Links). Installed models show ✓ and exact MB size — tap Delete anytime to free storage cleanly.",
                    "Depth Anything V3 Small (~52 MB)" to "Best daily live depth model (SHA-256 verified GPU FP16). Fast enough for live lighting normals and bokeh.",
                    "Apple Depth Pro 2 (~185 MB, Heavy)" to "504×896 still-photo model with finest hair/glass/foliage edges. Recommended for Gallery Edit bokeh — skipped by default on live preview (Auto Fast) so the GPU never stalls.",
                    "Depth Anything V2 Float" to "Qualcomm AI Hub monocular depth option for bokeh and focus zones.",
                    "EfficientNet-Lite0 (~5 MB) / Lite2 (~24 MB)" to "Real on-device TFLite 1,000-class ImageNet scene recognizers wired directly into Auto Scene.",
                    "EfficientDet-Lite0 (~4 MB) / Lite2 (~19 MB)" to "Real multi-object detectors (people, pets, food, cars, plants) that feed Auto Scene and anchor Virtual Lighting.",
                    "DeepLab v3 (~3 MB)" to "21-class semantic object segmentation mask for people, pets, cars, furniture, and foreground objects.",
                    "Selfie Multiclass 256 (~16 MB)" to "6-class portrait, hair, face skin, body skin, and clothes mask — auto-preferred in Portrait / Selfie when installed.",
                    "Built-in ML Kit (Zero Download)" to "Play Services Subject Segmentation & Image Labeling — instant offline fallback whenever no custom model is installed.",
                    "Real-ESRGAN / QuickSRNet / SESR-M5" to "Tiled mmap super-resolution models (FLOAT32, UINT8 & INT8 W8A8 supported) used by Auto ESRGAN, Auto Zoom SR, and Gallery → Edit.",
                    "Custom .tflite Import (Up to 2 GB)" to "Memory-mapped (mmap) loader safely handles large local depth or restoration models without overflowing Java heap.",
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
                    "Auto Subject Detection" to "Uses hardware face tracking + active segmentation mask (Selfie Multiclass / DeepLab v3 / ML Kit) + depth or fast silhouette 3D bevel normals.",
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
                title = "Pro Video & Cinema Tools",
                accent = Color(0xFFE5E7EB),
                items = listOf(
                    "Histogram / Vectorscope / Audio Console" to "Tap any scope pill or the ✕ button to open and close instantly in both Pro and Video modes.",
                    "False Color / Zebras / Anamorphic Desqueeze" to "Exposure mapping in IRE, highlight stripes, and real-time squeezed-lens aspect correction.",
                    "180° Shutter / Horizon Lock" to "Natural cinematic motion blur rule and gyro-stabilized level horizon.",
                    "Live Composite / Multi-Exposure / Virtual ND" to "Open from the MORE drawer for light trails, double exposures, and handheld silky water.",
                    "Focus Peaking / Rack Focus / Zoom Ramp" to "Smooth cinema focus pulls, smooth zoom ramps, and framing guides (2.39:1, 16:9, 4:3, XPAN).",
                ),
            )

            GuideCard(
                title = "Pro Lab (43 Tools — Full Suite)",
                accent = Color(0xFFFF4D36),
                items = listOf(
                    "Where to open" to "Camera → MORE → Pro Lab (43) opens 6 scrollable tabs: Optics, Video, Analog, Stack/3D, Triggers, and Export.",
                    "Optics tab" to "Tilt-Shift miniature lens (live band + offline JPEG blur baker), Slit-Scan / Time-Warp sweep, Adaptive RAW Pre-Sharpen (raw_detail), HDRNet-style Bilateral Local Tone Mapping (halo-free linear balance), Live Color Picker & McCamy Kelvin Loupe (HEX/RGB/K), and ColorChecker center-patch auto white-balance matrix.",
                    "Video tab" to "Gyroflow IMU (.gcsv) logger (zero-allocation primitive buffers, exports on background IO to Downloads/Scam_Logs/scam_gyro_*.gcsv), True CFR Video Lock (locks SENSOR_FRAME_DURATION), Motion-Aware Temporal Video Denoise, Voice & Wind Audio Filter presets, Wi-Fi Remote Shutter + live MJPEG /stream (http://<phone-ip>:8088), Dual-Camera PiP layout badge, Slow-Mo Mid-Frame Synthesis (30→60), Motion Photo buffer, and Cinema Log profiles (S-Log3, ACEScct, HLG HDR, LogC4, V-Log, C-Log3, Apple-Log2, F-Log2, L-Log, Log3G10).",
                    "Analog tab" to "Polaroid / Instant Film chemistry profiles (SX-70 Fresh, 600 Expired, Instax Cool, 600 B&W + real thick-chin border baker), classic burnt-orange Quartz Date-Stamp ('YY MM DD), Film Light Leaks (Amber/Crimson/Teal screen blend), 35mm Film Negative Inverter (orange mask removal + linear inversion + auto percentile stretch), Schwarzschild Reciprocity Failure curves, and high-contrast Document / Receipt Scanner (Crisp Color / Clean B&W).",
                    "Stack/3D tab" to "Mertens Exposure-Fusion HDR (merges last 3 bracketed JPEGs in linear space), Laplacian Focus Stacking Merger (last 4 macro shots), Lucky-Imaging Moon / Detail Stacker (keeps sharpest 45% of last 8), Cosine-Feathered Horizontal Panorama Stitcher (last 4), 3D Red/Cyan Anaglyph (Optimized Dubois, True Color, Mono) & Side-by-Side Stereo Pair, Guided 3D Orbit / Gaussian Splat Capture exporting Nerfstudio transforms.json to Downloads/Scam_Logs/, and Light-Painting Blend Modes (Peak Light / Comet Fade / Smooth Water).",
                    "Triggers tab" to "Hands-free Clap / Sound-Spike Shutter (real AudioRecord peak-dBFS trigger with tunable sensitivity), Motion / Lightning-Flash Trigger, Palm / Hand-Gesture 3s Timer, Offline AI Composition Coach (zero extra RAM), Lens Sharpness Heatmap grid, AF Focus-Point Overlay (recorded on every tap-to-focus), Holy Grail Timelapse EV Ramping, and Highlight Recovery Burst slider.",
                    "Export tab & Quick Tile" to "Export Last Photo as uncompressed 16-bit-per-channel RGB TIFF 300 DPI (Downloads/Scam_TIFFs/), Privacy-Safe Share (strips GPS, timestamp & EXIF before sharing), Hardware Volume-Key Mapping (Shutter / Zoom / ±EV / AE-AF Lock), Native Ultra HDR (JPEG_R) toggle, AI Models & Denoise .tflite Importer, and the Scam Camera pull-down Quick Settings tile.",
                ),
            )

            Spacer(modifier = Modifier.height(12.dp))

            GuideCard(
                title = "Gallery, Public Exports & Diagnostics",
                accent = Color(0xFF94A3B8),
                items = listOf(
                    "Gallery → Edit (Bokeh & AI Restore)" to "Change depth model (including Apple Depth Pro 2), aperture blur, LUTs, color grading, or run tiled ESRGAN/SRNet on any saved photo.",
                    "Downloads/Scam_Logs/" to "Crash traces (auto-saved on crash), Diagnostics logs (Device Profile → Export Log), and 50MP HAL Probe reports save directly to public Downloads — no Android/data/ access needed.",
                    "Downloads/Scam_LUTs/" to "All exported .cube 3D LUTs and photo-matched looks save straight to public Downloads/Scam_LUTs/.",
                    "DCIM/Scam/SCAM_*_SR.jpg" to "When Auto ESRGAN or Auto Zoom SR (>3×) runs, the enhanced EXIF-preserved JPEG is copied losslessly to DCIM/Scam.",
                    "50MP / Max-Resolution HAL Probe" to "Settings → Device Profile → Run 50MP HAL Probe checks every camera ID for Android 12+ MAXIMUM_RESOLUTION streams, high-res sizes, and vendor remosaic keys.",
                    "Auto Benchmark (12-Step Deep Audit)" to "Camera → MORE → Auto Benchmark tests preview, all 21 rendering engines, all 31 Pro Scene Modes, all creative/Bento/video scope toggles, zoom, front/back switch, real Standard + RAW photo capture (with exposure/highlight/color cast stats), and 2.5s video recording, then saves a full report to Downloads/Scam_Logs/scam_benchmark_*.txt.",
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
