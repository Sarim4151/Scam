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
 * Complete in-app reference guide explaining every camera mode, all 35 RAW rendering engines,
 * all 48 Pro Scene Modes, Concert/Macro/Night/Custom Modes, Video Tuning & Audio DSP,
 * all 14 Pro Lab tabs (with instant live search), every AI/computational model, Virtual Lighting
 * Studio, noise/detail tech, and performance/audit safeguards.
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
            // Latest updates card covering Video, Portrait, Night, Bundled Offline Models, Depth & Gallery tools
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF151515))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "What's New in Scam",
                    color = accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "• Pro Video: Async MediaCodec encoder, live 10-BIT/DROP/HOT/~MM:SS HUD, AE-L/AWB-L pills, live L/R audio meter, -12 dB R-ch Safety Pad, 160 Hz Wind-Cut, Pre-Record (3s/5s), Timelapse (2×–30×), custom bitrate (8–250 Mbps), HLG HDR, APV 4:2:2 probing, RS Deshake GL shader, Waveform IRE, SRT sidecar + FLAG markers, Social Safe Guides, Auto-Stop, Orientation Lock, Rec Delay, Zoom Ramp, Rack Focus A/B, Pause/Resume, Live Snap & Dimmer.\n" +
                        "• Video Background Blur: Off / Natural / Cinema / Portrait / Dreamy / Tilt-Shift using live Depth Model mask with uniform engine colors on subject & background.\n" +
                        "• Portrait Optics Studio (Quick Settings): 35/50/85/135mm presets, virtual aperture f/1.2–f/8.0, bokeh shapes, vintage Helios/Petzval/Noctilux, dual Key + Rim lights, BG styles, LoCA, Skin Polish & Eye Catchlight powered by bundled 6-class selfie_multiclass model, Selfie Ring Fill Light & Headroom Oval Guide.\n" +
                        "• Night Mode: Tone styles (True Night / Balanced / Bright), Star-Trail Light-Painting, Infinity Focus Lock + 4× ★ Loupe, Moon AE (1/250s · ISO 100), Anti-Orange WB, shake auto-abort, and optional Auto AI Night Boost (night_v3.onnx).\n" +
                        "• Pro Controls (Quick Settings): C1–C3 custom slots, Auto-ISO min shutter floor, Auto-Level horizon, FocusTiles Best-Frame scorer, Macro? hint, AEB pill, RGB Clip badge, Per-Lens Tuning (UW/Main/Tele), and Auto High-ISO Denoise.\n" +
                        "• Quick Settings & Depth: Model Selector moved into Quick Settings; dedicated per-mode Depth Model ON/OFF (PHOTO, PRO, MACRO, PORTRAIT, NIGHT, VIDEO).\n" +
                        "• Bundled Offline Models (no download needed): selfie_multiclass_256x256.tflite, face_landmarker.task, night_v2.onnx, night_v3.onnx, pmrid_bayer.onnx, ffdnet_color.onnx, print_model.json.\n" +
                        "• Gallery: Video Frame-Grab (DCIM/Scam_FrameGrabs), Lossless Video Trim (DCIM/Scam_Trimmed), Portrait Refocus (.depth sidecar), multi-model AI tab & Flash precapture fix.",
                    color = Color(0xFFD4D4D8),
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
            }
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
                    "Rendering Engine Picker" to "Switches between all ${com.hinnka.mycamera.raw.RawRenderingEngine.entries.size} calibrated RAW rendering engines live in the viewfinder and on final saved photos.",
                    "Bottom Modes & Pro Lab Pills" to "Scroll the bottom mode strip to access the frosted-glass Modes and Pro Lab shortcut pills right next to Photo/Pro/Night/Video.",
                    "Smooth Haptic Zoom Scrubbing" to "Tap focal pills to jump, or drag horizontally across the zoom capsule for smooth logarithmic zooming with haptic tick detents.",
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
                    "Scene Modes (${com.hinnka.mycamera.camera.CameraSoulProfile.ALL.size} Pro Presets)" to "Open Modes pill (or MORE → Scene Modes) for all ${com.hinnka.mycamera.camera.CameraSoulProfile.ALL.size} calibrated presets across Street, Landscape, Portrait, Macro, Food, Night, Astro, Cinema, and True HDR. Turn ON 'Keep Selected Engine' to use your own rendering engine while auto-applying all mode settings.",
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
                    "Load / Save C1–C3" to "Saves and recalls your complete custom shooting banks (engine, LUT, zoom, EV, Video Log & settings) in 1 tap.",
                ),
            )

            GuideCard(
                title = "S25 Ultra & Pro Computational Extras",
                accent = Color(0xFF34D399),
                items = listOf(
                    "Glass Models ▾ Dropdown (Top-Left)" to "Replaces the old Auto Scene pill. Switch Depth, Object ID & Segmentation models directly on the viewfinder with plain-English descriptions.",
                    "Floating Shutter Button" to "Enable in Pro Lab → Triggers. Drag anywhere on screen for effortless one-hand capture; position persists across restarts.",
                    "High-Zoom Stabilizer / Zoom Lock" to "Automatically shows the STABILIZE / ZOOM LOCKED pill at ≥10× magnification.",
                    "Live Document Corner Guide" to "Crisp amber framing brackets for fast receipt & page scans.",
                    "One-Tap Remaster (Gallery → Edit → ⋯)" to "Zero-download auto-levels, shadow lift, natural vibrance & edge-aware sharpening on any saved photo.",
                    "Gallery AI Restoration & Object Eraser" to "NAFNet Denoise, NAFNet Deblur, GFPGAN Face Restore, Zero-DCE Low-Light, DewarpNet & MI-GAN 512 Object Eraser live in Gallery → Edit → ⋯.",
                    "Live Graduated ND & Pre-Release Buffer" to "Split-horizon soft ND simulation and rolling dynamic-RAM pre-capture buffer controls in Pro Lab → Stack/3D.",
                    "Focus Breathing Comp & Best Take" to "Video focus-pull scale compensation and Laplacian burst sharpness picker.",
                    "Signed Provenance (C2PA-Style ECDSA)" to "Signs capture SHA-256 & metadata with an Android Keystore ECDSA key into Downloads/Scam_Provenance/.",
                    "About" to "Modified by Mohammad Sarim Siddiqui.",
                ),
            )

            GuideCard(
                title = "AI & Computational Models (Download & Delete)",
                accent = Color(0xFF60A5FA),
                items = listOf(
                    "Manage & Delete Models" to "Open Settings → Direct AI Model Downloads (or MORE → Model Links). Installed models show ✓ and exact MB size — tap Delete anytime to free storage cleanly.",
                    "Depth Anything V3 Small (~52 MB)" to "★ BEST DAILY DEPTH — SHA-256 verified GPU FP16. Fast enough for live lighting normals and bokeh.",
                    "Metric3D v2 (FP16)" to "★ BEST FOR 3D NORMALS — real metric 3D depth & surface normals for physically accurate Virtual Lighting Studio.",
                    "TIPSv2-B14 DPT / Apple Depth Pro 2" to "★ SHARP DEPTH / STILL EDGES — finest hair, glass & foliage edges (Depth Pro 2 ~185 MB is best for Gallery Edit).",
                    "MiDaS Small 256 / Depth Anything V2" to "★ BEST FOR LOW RAM — lightweight fast depth fallback for older or 4–6 GB RAM phones.",
                    "DIS-ISNet / ORMBG" to "★ BEST FOR OBJECTS & PRODUCT CUTOUT — ultra-sharp segmentation for mugs, shoes, products & glass edges.",
                    "MODNet / Selfie Multiclass / Hair Segmenter" to "★ BEST PORTRAIT & HAIR MATTING — smooth portrait skin, clothes & hair masks for studio rim light and bokeh.",
                    "UniSal / MagicTouch / EdgeTAM" to "★ BEST AUTO SUBJECT, TAP-TO-MASK & LIVE TRACKING — focus salience, interactive tap masking, and moving-frame tracking.",
                    "MediaPipe Face Mesh (478 3D Landmarks)" to "★ BEST FOR 3D FACE MESH — crisp white triangulated face wireframe running alongside segmentation, object detection & depth.",
                    "MediaPipe Hands / Pose / Gesture" to "★ BEST FOR HANDS, BODY MESH & GESTURE SHUTTER — 21 hand landmarks, 33 body landmarks & palm/peace triggers.",
                    "M-LSD Tiny / PP-OCRv6 Small" to "★ BEST LEADING LINES & OCR SCANNER — geometric lines for composition coaching and fast document text detection.",
                    "EfficientNet-Lite0/2 & EfficientDet-Lite0/2" to "★ BEST FAST SCENE & OBJECT DETECTORS — 1,000-class scene recognition & multi-object boxes for Auto Scene & lighting.",
                    "DeepLab v3 (~3 MB) / Built-in ML Kit" to "Fast 21-class semantic mask and zero-download offline Play Services fallback.",
                    "NAFNet SIDD / NAFNet GoPro / GFPGAN v1.4" to "★ BEST AI DENOISE, MOTION DEBLUR & FACE RESTORE — low-light denoising, shake recovery & blurry-face sharpening.",
                    "MI-GAN 512 / Zero-DCE / DewarpNet" to "★ BEST OBJECT ERASER, LOW-LIGHT AI & DOC UNWARP — on-device inpainting, night curve boost & page flattening.",
                    "Real-ESRGAN x4v3 / QuickSRNet / SESR-M5" to "★ BEST 4X SUPER-RES — tiled mmap super-resolution models (FP32, UINT8 & W8A8) for Auto ESRGAN & zoom.",
                    "Custom .tflite / .task Import" to "Memory-mapped (mmap) loader safely handles large local depth, detection, or restoration models without overflowing Java heap.",
                ),
            )

            GuideCard(
                title = "All ${com.hinnka.mycamera.raw.RawRenderingEngine.entries.size} RAW Rendering Engines",
                accent = Color(0xFFFF7A00),
                items = listOf(
                    "ACES 2.0 / JP2499 / OpenDRT" to "Flagship cinema display transforms with ACES Reference Gamut Compression (stops neon/LED magenta clipping) and OkLCh hue-locked gamut mapping.",
                    "Leica / HNCS / Canon / Lumix" to "True camera-inspired colorimetric profiles calibrated for rangefinder micro-contrast, medium-format smoothness, flattering skin, or crisp hybrid video.",
                    "Samsung Ivory" to "Velvety perceptual display-gamma S-curve, creamy warm-ivory highlights, cool-slate shadows, and protected skin tones.",
                    "Oppo LUMO×H / Oppo Master / Apple Photonic / Galaxy S26 / Sony" to "Flagship smartphone color science with selective hue signatures: iPhone golden-amber warmth & cyan skies, S26 crisp neutral whites & sky/emerald pop, Hasselblad deep forest greens & crimson reds, and fixed OppoMaster peak-preserving HLG→SDR.",
                    "Spektrafilm / Fotufilm / AgX / Sigmoid / Filmic" to "Physical film & scene-referred darkroom curves (exact AgX inverse matrix + Look punch, Darktable Sigmoid Oklab gamut mapping, Darktable Filmic latitude/contrast).",
                    "Neutral / Soft Portrait / Silver Monochrome / Standard" to "Perceptual display-gamma Neutral, gentle Soft Portrait, crisp Silver Monochrome, and NaN-guarded Adobe DCP baseline.",
                    "Google Pixel HDR / Nikon Rich Portrait / Xiaomi Leica Auth" to "Selective camera hues: Pixel cool-cyan skies & neutral whites, Nikon golden skin & emerald foliage, Xiaomi Leica deep crimson, olive greens & steel-navy blues.",
                    "Sony S-Cinetone / Fujifilm Classic Chrome / Classic Neg / Eterna" to "Authentic cinema & film hues: Classic Chrome teal-cyan skies & muted reds, Classic Neg cyan-green foliage & amber-magenta reds, Eterna pastel cinema flatness.",
                    "Ricoh Positive Film / ARRI Reveal / Kodak 2383 / RED IPP2" to "Bold slide reds & cobalt skies (Ricoh), deep cyan-teal skies & print crimson (Kodak 2383), and controlled wide-latitude cinema transforms (ARRI/RED).",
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
                    "Tip: Shoot RAW / Pro for Real Texture" to "Hardware vendor ISPs smooth walls, foliage, and wood grain before Scam receives YUV frames. Merging 6–12 linear RAW frames in Pro mode bypasses that smeared ISP look completely.",
                    "Tip: Keep NR Level FAST (or OFF/MINIMAL)" to "Default NoiseReductionLevel is now FAST (not HIGH_QUALITY) to avoid watercolor smoothing on fine fabric, hair, and paper text. Use Clean Denoise or raw_tuning profiles with restored sabre_luma / spatial_luma revert_factor.",
                    "Tip: JPEG Quality 95–100 & Good WB" to "Scam now enforces a JPEG quality floor of 90 on post-processed saves (keep slider at 95–100 for crisp fine detail). Use Gray Card WB under green/cool indoor LEDs.",
                    "Tip: Enable Engines in Photo Mode" to "Pro Controls → 'Allow Engines in Photo Mode' unlocks all 35 tuned rendering engines outside Pro/Video/Macro, and 'Vivid Color Boost' (OFF default) adds optional skin-safe YUV vibrance.",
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
                title = "Pro Lab — Optics Tab",
                accent = Color(0xFFFF4D36),
                items = listOf(
                    "Tilt-Shift Miniature Lens" to "Shows a live focus-band guide on the viewfinder with adjustable band width (10%–50%).",
                    "Save Last Photo with Tilt-Shift Blur" to "Renders a multi-scale miniature bokeh blur outside your focus band with slight saturation pop → DCIM/Scam/SCAM_*_TILTSHIFT.jpg.",
                    "Slit-Scan / Time-Warp" to "Sweeps a capture bar across the viewfinder (Left→Right / Top→Bottom) over 2–6s and fires the shutter at sweep end.",
                    "Adaptive RAW Pre-Sharpen (raw_detail)" to "Noise-aware pre-tone-mapping sharpening slider (0–100%) to pull crisp lens micro-detail without halos.",
                    "Bilateral LTM Strength & Apply (HDRNet)" to "Halo-free edge-aware local tone mapping in linear space that lifts harsh shadows and tames bright skies → DCIM/Scam/SCAM_*_LTM.jpg.",
                    "Live Color Picker & Kelvin Loupe" to "Samples the center pixel of the last photo and reports exact HEX, RGB, and McCamy correlated color temperature (K).",
                    "ColorChecker Auto-Calibration" to "Samples a neutral/chart center patch and computes per-channel white-balance gains (R/G/B) for accurate color.",
                ),
            )

            Spacer(modifier = Modifier.height(10.dp))

            GuideCard(
                title = "Pro Lab — Video Tab",
                accent = Color(0xFF38BDF8),
                items = listOf(
                    "Gyroflow IMU (.gcsv) Logger" to "Auto-starts zero-allocation gyroscope logging (400–500 Hz) during video and exports on a background thread to Downloads/Scam_Logs/scam_gyro_*.gcsv.",
                    "True CFR Video Lock" to "Locks Camera2 SENSOR_FRAME_DURATION to 1e9/fps during auto-exposure video to eliminate variable-frame-rate desync in editors.",
                    "Motion-Aware Temporal Video Denoise" to "Controls temporal frame-averaging strength (0–100%) with motion rejection to clean low-light video without ghosting.",
                    "Voice & Wind Audio Filter" to "Cycles DSP presets: Off, Wind Cut 120Hz, Voice Isolate, and Outdoor Clean.",
                    "Wi-Fi Remote Shutter + Live MJPEG Stream" to "Starts a local HTTP server at http://<phone-ip>:8088 with remote shutter, start/stop video, and live /stream MJPEG feed.",
                    "Dual-Camera PiP" to "Toggles a draggable corner PiP layout indicator (Top-Right / Top-Left / Bottom-Right / Bottom-Left).",
                    "Synthesize Slow-Mo Mid-Frame (Last 2)" to "Generates a linear-space intermediate frame between your last 2 shots (30→60 fps helper) → DCIM/Scam/SCAM_*_MID.jpg.",
                    "Motion Photo (Rolling Clip)" to "Enables 1.5s living photo capture buffer mode.",
                    "Cinema Log Profiles" to "Full upstream Log list in Video settings now includes S-Log3 (S-Gamut3.Cine), ACEScct (AP1), HLG HDR (BT.2020), LogC4, V-Log, C-Log3, Apple-Log2, F-Log2, L-Log, and Log3G10.",
                ),
            )

            Spacer(modifier = Modifier.height(10.dp))

            GuideCard(
                title = "Pro Lab — Analog Tab",
                accent = Color(0xFFF59E0B),
                items = listOf(
                    "Polaroid / Instant Film Profile" to "Cycles SX-70 Fresh, 600 Expired, Instax Cool, and 600 B&W chemistry profiles.",
                    "Save Last Photo as Polaroid Print" to "Applies authentic tint, radial vignette, and cream/white thick-chin border → DCIM/Scam/SCAM_*_INSTANT.jpg.",
                    "Quartz Date-Stamp ('YY MM DD)" to "Toggles classic burnt-orange monospace LCD date stamp in the bottom-right corner.",
                    "Film Light-Leak Overlay" to "Cycles Amber Warm, Crimson 90s, and Cyan/Teal edge light-leak screen blends.",
                    "Apply Date-Stamp / Light Leak" to "Renders date stamp and/or screen-blended light leak onto your last photo → DCIM/Scam/SCAM_*_RETRO.jpg.",
                    "35mm Film Negative Inverter (Scan)" to "Samples film border to remove orange mask, inverts linearly, and auto-stretches black/white points → DCIM/Scam/SCAM_*_SCAN35.jpg.",
                    "Schwarzschild Reciprocity Failure" to "Models authentic long-exposure film curves for Portra 400, Velvia 50, Ilford HP5+, and CineStill 800T.",
                    "Document Scan Style & Scan Last Photo" to "Crisp Color or Clean B&W high-contrast flat document/receipt enhancement → DCIM/Scam/SCAM_*_DOC.jpg.",
                ),
            )

            Spacer(modifier = Modifier.height(10.dp))

            GuideCard(
                title = "Pro Lab — Stack / 3D Tab",
                accent = Color(0xFF34D399),
                items = listOf(
                    "Mertens Exposure-Fusion HDR (Last 3)" to "Merges your last 2–3 bracketed JPEG shots in linear space (contrast × saturation × well-exposedness) with zero halos → DCIM/Scam/SCAM_*_HDR.jpg.",
                    "Focus Stacking Merger (Last 4)" to "Laplacian sharpness-weighted macro merge across your last 2–4 shots → DCIM/Scam/SCAM_*_FSTACK.jpg.",
                    "Lucky-Imaging Moon Stacker (Last 8)" to "Scores frame sharpness, drops the blurriest frames, and averages the sharpest top 45% → DCIM/Scam/SCAM_*_LUCKY.jpg.",
                    "Panorama Strip Stitcher (Last 4)" to "Cosine-feathered horizontal stitch across 2–4 overlapping shots with RAM-safe scaling → DCIM/Scam/SCAM_*_PANO.jpg.",
                    "3D Anaglyph Mode & Create 3D (Last 2)" to "Fuses left/right shots into Optimized Dubois 3D, True Red/Cyan, Mono 3D, or Side-by-Side Stereo → DCIM/Scam/SCAM_*_3D.jpg.",
                    "3D Orbit / Gaussian Splat Guide" to "Tracks a 20-shot orbit capture around an object and exports Nerfstudio-compatible transforms.json to Downloads/Scam_Logs/scam_3d_transforms_*.json.",
                    "Light-Painting Blend Mode" to "Cycles Peak Light, Comet Fade, and Smooth Water linear blending for Live Composite.",
                    "Add Me (Dual-Shot Merge)" to "Pixel-style dual-shot capture: take scene 1, swap places using the ghost overlay, and merge both shots seamlessly → DCIM/Scam/scam_addme_*.jpg.",
                    "Live Pose Director & Smart Auto-Frame" to "Real-time rule-of-thirds framing advice, 1-tap focal length auto-zoom, and IoU-smoothed Subject Lock tracking reticle.",
                    "Samsung Moon Zoom AI Enhancer" to "Auto-detects the lunar disc, recovers blown highlights, boosts crater micro-contrast, and deepens midnight sky → DCIM/Scam/scam_moon_ai_*.jpg.",
                ),
            )

            Spacer(modifier = Modifier.height(10.dp))

            GuideCard(
                title = "All Scene Modes (${com.hinnka.mycamera.camera.CameraSoulProfile.ALL.size} Presets + Auto)",
                accent = Color(0xFFFB923C),
                items = listOf(
                    "Street & Architecture" to "Street Candid (Leica M9), Street B&W (Tri-X), XPan Panoramic, Architecture Clean, Rainy Street.",
                    "Landscape & Nature" to "Landscape Pro, Golden Hour, Blue Hour, Sunset / Sunrise HDR, Fog & Moody Mist, Beach & Bright Snow, Botanical / Garden.",
                    "Portrait, Pets & Macro" to "Portrait Studio, Soft Window Portrait, Pet & Wildlife, Macro Detail, Food & Cafe, Product Clean.",
                    "Night, Stage & Astro" to "Night City, Neon Cyberpunk, Night Noir, Concert & Stage, Astro / Milky Way.",
                    "Cinema, Film & HDR" to "Cine 65mm, Vintage 70s Film, True HDR.",
                    "Auto Scene Targets" to "Portrait Auto, Night Auto, Pro Auto, Video Auto, Photo Auto (enable 'Keep Selected Engine' anytime to keep your chosen RAW engine).",
                ),
            )

            GuideCard(
                title = "Pro Lab — AI Lab, Cinema FX & Street Tabs (14 Tabs • Searchable)",
                accent = Color(0xFF38BDF8),
                items = listOf(
                    "Instant Search Bar" to "Type any keyword (e.g. grain, moon, dehaze, horizon, nd, raw) at the top of Pro Lab to filter every tool across all 14 tabs live. Tap ✕ to clear.",
                    "AI Lab (8 Zero-Download Tools)" to "Adaptive Scene 3D LUT, Deep WB Rescue (Auto/Shade/Cloudy/Tungsten/Fluorescent), Multi-Scale Exposure Rescue, DeepLPF local filters, Time-of-Day Relight (Golden/Blue/Sunset/Twilight), DarkIR Low-Light Deblur, Astro Dark-Frame Capture/Subtract, and RawLens EV & Clipping Meter.",
                    "Cinema FX (8 Flagship Tools)" to "Optical Halation & Bloom, Anamorphic Flare Streaks (Blue/Amber), Multi-Tier Organic Film Grain (Superfine–Coarse), Auto Best Take (4-frame blink-fixer), ZEISS Multifocal Bokeh (Distagon/Planar/Sonnar/Biotar), Super Stage (-1.0 EV + anti-purple-fringe), Lightning Snap (5-frame action burst), and AI Telescope Boost (3×–10×).",
                    "Street & Optics (8 Classic Tools)" to "Ricoh GR Snap Focus (1.0m/1.5m/2.5m/5.0m/∞), Highlight Diffusion Filter (HDF Black Mist), Hasselblad XPan 65:24 Panorama + gate border, Action Pan motion blur, Glass Reflection Reducer, ZEISS APO Fringe Cleaner, Hypermicro 3.4:1 Texture Polish, and 3×3 Film Contact Sheet strip.",
                ),
            )

            Spacer(modifier = Modifier.height(10.dp))

            GuideCard(
                title = "Pro Lab — All Engines & Cinema Pro (Video) Tabs",
                accent = Color(0xFFF472B6),
                items = listOf(
                    "All Engines (Universal Normal-Photo Finishes)" to "Optional toggles (all OFF by default) applied in one EXIF-preserving decode/encode pass after ANY rendering engine: APO Fringe Cleaner, Color Moiré Reduction, Auto AI Telescope (≥3× only), Hypermicro Polish, Exposure Rescue, Reflection Reducer, Adaptive Scene Balance, Halation, HDF Black Mist, Anamorphic Streaks, Organic Film Grain, and XPan 65:24 Crop.",
                    "Cinema Pro (16 Pro Video Tools)" to "Shutter Angle Rule lock (45°–360° synced to active FPS), Cubic-Eased Rack Focus A→B, Smooth Zoom A→B, Vertigo Dolly-Zoom, Frame & Social Safe Guides (2.39:1 / 1.85:1 / 9:16 Reels / 4:3 / Action Safe), Anamorphic Desqueeze badge, Digital Film Slate + 1kHz sync beep, GOOD/NG CSV Shot Logger (scam_shot_log.csv), Audio Mix Profiles & Audio Eraser (linked to Voice/Wind filter), Speed-Ramp Markers, 360° Horizon Level Guide, Action Mode EIS+ Stability Meter, Timecode HUD, Storage/Thermal Guard Bar, and Non-Interrupting Still Frame Grab.",
                    "Smart Lab (Universal Cross-Device Suite)" to "Dirty Lens / Smudge / Haze Warning, Clipping Predictor & 1-Tap Auto EV Fix, Golden-Ratio / Symmetry / Leading-Diagonal Guides, ND-Filter Calculator (ND8–ND1000), Live Sharpness & Blur Score, Astro Sky-Glow / Light-Pollution Cut, SHA-256 Capture Integrity Stamp (scam_integrity_log.csv), and Battery/Thermal Adaptive AI Guard.",
                    "Studio 2 (Batch 2 Offline Suite)" to "Creative Film Emulations (Teal & Orange / Cross-Process / Infrared / Cinema Fade), Star-Trail 6-Frame Max-Stack, Film Recipe Clipboard Export/Import (SCAM_RECIPE|...), Offline Photography Coach Tip, Shadow Noise Estimator, Composition Balance & Negative-Space Score, Portrait Skin-Tone & Eye-Pop Polish, Food Warmth & Texture Booster, and Gallery Duplicate/Blurry Scanner.",
                    "Studio 3 (Batch 3 Final Offline Suite)" to "Moving-Water Silky Blend (6-frame avg), Traffic Light-Trail Accumulator (8-frame max), Atmospheric Dehaze, Landscape Sky & Foliage Separation, Product Studio Backdrop Polish, Hyperfocal & Focus-Bracket Calculator, and Offline Camera Diagnostics Card.",
                ),
            )

            Spacer(modifier = Modifier.height(10.dp))

            GuideCard(
                title = "New Features & Performance Upgrades",
                accent = Color(0xFF22D3EE),
                items = listOf(
                    "Pro-Only Rendering Engines (Opt-In Photo)" to "Custom RAW rendering engines (Fotufilm, ACES2, AgX, Spektrafilm, etc.) default to Pro/Video/Macro so normal Photo mode opens faster, or enable 'Allow Engines in Photo Mode' to use them everywhere.",
                    "Faster RAW Pipeline (Zero Quality Loss)" to "Ports upstream bit-exact C++ RAW kernels, pooled denoise scratch textures, fused sharpening pass, uniform caching in Fotufilm, and guide-bitmap reuse across all engines.",
                    "8 New Glass & Editorial Frames" to "Added GeoTag, Liquid, Liquid Glass, Liquid Sand, Golden Glass Particles, Inset Glass, Camera Signature, and Editorial Lens Credit frames.",
                    "Auto Tone (AI 3D LUT)" to "Bundled Image-Adaptive 3D LUT model in Gallery → More → Auto Tone (AI 3D LUT) with preview-before-export.",
                    "ONNX Night-to-Day & Low-Light 4× SR" to "Added ONNX Runtime support for Night-to-Day v2/v3, PMRID Bayer RAW denoise, and RRDBNet Low-Light 4× SR (filesDir/onnx_models/).",
                    "Pro Assist & Multiple Exposure" to "Settings → Pro Assist & Multiple Exposure controls Focus Peaking styles/colors, live IRE False Color & Zebra clipping, and 2–9 frame Multiple Exposure blends.",
                    "Saved Edit Versions & Local Masks" to "Gallery → More now includes Saved Edit Versions (named A/B snapshots) and Local Adjustment Masks (Brush, Radial, Linear, Luminance, Subject with undo/redo).",
                    "In-App Crash Diagnostics" to "Fatal crashes automatically save to app storage and can be viewed, copied, or shared under Settings → Crash Diagnostics.",
                    "Spektra Film Profiles & Retro Presets" to "Bundled 28 calibrated Kodak/Fujifilm spectral profiles (Portra, Kodachrome, Velvia, Vision3) and Retro Camera presets.",
                    "Processor-Aware Acceleration" to "Auto-detects MediaTek Dimensity/Helio, Qualcomm Snapdragon, Exynos, and Google Tensor (Settings → Processor Acceleration) to tune performance threads, XNNPACK, NNAPI FP16, FenceSync, and mediump shaders.",
                    "Waveform Monitor & RGB Parade" to "Live Luma Waveform and RGB Parade overlay inside Settings → Pro Assist & Multiple Exposure.",
                    "Gyroflow .gcsv Sidecar Export" to "GyroflowCsvLogger records timestamped gyroscope & accelerometer IMU data (v1.3 .gcsv) for cinema-grade stabilization in Gyroflow.",
                    "Multi-Zone Mixed-Lighting WB" to "Applies smooth luma-weighted cool-shadow and warm-highlight white balance gains for difficult mixed lighting.",
                    "Semantic Layer Finishing" to "Per-layer tuning that cleans sky gradients, boosts foliage clarity, and protects natural skin texture without extra model RAM.",
                    "Custom Tone Profile (.json)" to "Shareable JSON look packages storing rendering engine, film stock, grain, halation, vignette, WB shifts, and contrast.",
                    "Fast 3-Frame Photo Mode" to "Lightweight 3-frame ZSL photo configuration keeping normal Photo mode instant while reserving full multi-frame Sabre/Fotufilm power for Pro mode.",
                    "Luminance-Weighted Live Grain" to "Frame-reseeded organic grain heavier in midtones/shadows and cleaner in pure highlights (Xorshift32 zero-alloc PRNG).",
                    "Focus Rack-Pull Presets (A / B / C)" to "Stores 3 manual focus distances with cubic ease-in-out interpolation for smooth cinema focus pulls.",
                    "HaldCLUT .png Film Importer" to "Safely converts RawTherapee & Film Simulation .png HaldCLUT packs into fast 33³ .cube 3D LUTs.",
                    "Corner-to-Center Lens Aberration Fix" to "Radial lateral chromatic aberration scaling and gentle corner micro-contrast recovery.",
                    "Auto Exposure-Bracket Planner" to "Builds safe -2 / 0 / +2 EV HDR/panorama burst sequences clamped to hardware EV limits.",
                    "Voice-Activated Shutter" to "Crash-safe offline RMS energy-burst shutter with cooldown debounce and graceful permission handling.",
                    "Per-Lens Favorite Profile Memory" to "Remembers film stock, EV bias, rendering engine, and sharpening independently per lens ID.",
                    "EXIF Clipping & Dynamic Range Stats" to "Computes per-channel R/G/B highlight clip %, shadow crush %, and estimated EV dynamic range.",
                    "Wavelet Sharpen & Hot-Pixel Clean" to "RawTherapee-style 3-scale à trous wavelet detail sharpening + impulse outlier filter (Gallery → More → Wavelet Sharpen & Hot-Pixel Clean) — crisp texture without halos.",
                    "MTB Exposure-Fusion Frame Aligner" to "Hugin-inspired coarse-to-fine Median Threshold Bitmap aligner for ghost-free handheld HDR brackets and stacks.",
                    "Universal / Sensor-Specific Tuning" to "100% universal by default; dedicated opt-in toggle under Settings → Sensor-Specific Tuning.",
                    "Concert Mode (Viewfinder → Concert)" to "Venue presets (Indoor Arena, Outdoor Festival, Laser & Strobe, Acoustic / Dim Club) with spotlight EV bias, anti-flicker shutter lock, ISO ceiling, stage WB Kelvin, bass pad/high-pass audio limiter, focus lock assist, gyro stabilization priority, and stealth dim HUD.",
                    "12 Novel Features (Features Hub)" to "Sniper Stillness Shutter, Micro-Tremor Pixel-Shift SR, Synthetic Global Shutter Deskew, Acoustic Transient & Wind Guard, Flicker Phase Lock (Anti-Band), Software CPL Glare Filter, Dual-Light WB Mixer, Virtual ND Motion Brush, Ghost Guide Re-Photography, Film Stock .cube LUT Cloner, Zone-Trap Focus Shutter, and Zero-Spoil Darkroom Roll.",
                    "Open-Source Color & Edit Upgrades" to "Raw-Alchemy Log-LUT-to-RAW Bridge (S-Log3, F-Log2, C-Log, V-Log, LogC3), EmulsionPresets Lightroom .xmp Preset Importer, Chromacal D65-neutral 3×3 CCM Calibrator, Camera Color Matcher, and RapidRAW-style Non-Destructive Edit Stack.",
                    "Sony IMX882 / LYT-600 Noise Profile" to "Selectable calibrated 1/1.95\" binned noise model under Settings → RAW Noise Profile (keeps Universal mode clean by default).",
                    "Custom Engine Studio (Viewfinder → Calibrate)" to "Calibrate your own rendering engine: base tone curve, EV, contrast, highlight shoulder, shadow/black lift, WB temp & tint, saturation, split-tone, sharpening, denoise scales, grain, and halation. Save multiple named engines, copy JSON, or export directly as a .cube 3D LUT to Downloads/Scam_LUTs/.",
                    "Modes Tab: 48 Presets, Favorites & Recent" to "Click any active mode again to toggle it off. Pin favorites with ★, jump via the Recent strip, and view per-mode EV hints directly in Modes.",
                    "Concert Mode (Modes → Concert Mode)" to "Moved cleanly inside the Modes tab. Turning it ON auto-opens settings and shows a compact 34dp active-only icon on the viewfinder, plus live 50/60 Hz Camera2 anti-flicker & bass pad/limiter.",
                    "Pro Macro Mode (Modes → Pro Macro Mode)" to "Auto/Ultra-Wide/Telemacro lens preference, focus peaking (restores on exit), centered 4×/8× Loupe reticle, 5/7/9-frame focus stacking wired to shutter, 2s anti-shake timer, and diffuse warm-white fill-light overlay.",
                    "Custom Modes (Modes → Custom Modes)" to "Save your active rendering engine & EV bias as a reusable named mode with UUID persistence, tap to apply anytime, or delete with ✕.",
                    "Universal Night Mode + 4 Pro Stack Modules" to "Auto/Handheld/Tripod/Astro planner (Dark Shading, Pyramid Motion Align, Star Drift Align, Fast Bilateral Tone) wired to shutter planning with settings inside Night tab & Modes → Night.",
                    "Native Samsung Log LUTs & 48/100 fps" to "5 Resolve-based 65³ Samsung Log LUTs live natively in LUTs → Log, and 48/100 fps live natively inside Video FPS (no separate popup).",
                    "Video Image Tuning & 35-Engine Live Look" to "Tap the yellow Video icon in Video mode for live sharpening (including engine clarity), hardware EDGE/NR ISP modes, contrast/saturation/warmth/tint/highlights/shadows, device-validated bitrate, resolution, FPS, stabilization, Log, and all 35 engine looks (without changing your RAW photo engine).",
                    "Live Video Audio Console DSP" to "In-place stereo PCM gain, tanh soft-knee safety limiter, LOW_CUT (120 Hz) & VOICE_FOCUS (200 Hz + 2 dB lift) high-pass filtering, plus safe AudioRecord handoff before recording starts.",
                    "MagicTouch (Tap to Segment)" to "Fixed live preview & photo dispatch to MediaPipe InteractiveSegmenter (.task) with accurate readiness check and tap-point support.",
                    "RAM Caps, GL Binary Cache & Menu Lag Fix" to "Persistent glProgramBinary shader caching, flat LiquidGlass fast-path for smooth menus, restored dynamic RAM/thermal caps across ZSL/burst/LUT/frame caches, leak fixes, and universal Sensor-Specific Tuning gating (OFF by default).",
                    "All 35 Engines Upgraded + Flagship Hue Signatures" to "HDR-safe perceptual display-gamma grading across all custom engines (zero indoor-darkening 0.18-pivot curves, zero ProPhoto LookTable washout), selective sky/foliage/red/skin hues, GLSL ES 3.00 NaN/pow() guards, and highp sampler2D fix.",
                    "Optical Micro-Acutance & Anti-Smoothing" to "PolyblurMode.SUBTLE + live EngineIspProfile wavelet micro-contrast defaults wired in LutRenderer, restored sabre_luma/spatial_luma revert_factor, middle contrast_gain 0.95, and small/medium sensor luma scale 0.95.",
                    "Fused Rust Night Sight + Clean Deep-Black Curve" to "Single-copy fused nativeNightSightFused (tone lift + skin balance + hot-pixel/chroma + 8×8 CLAHE), Liba 15-frame burst budget, default adaptive Night AWB, dark-scene '☾ Night Sight?' pill, live hold-still progress ring, and deep-black 0.58+ gamma curve.",
                    "Speed, C1–C3 Banks & Clean Video UI" to "Shared daemon thread pools (UniversalEnginePipeline & ZoomUpscaleEnhancer), 32 MP FX cap (JPEG floor 90), parallel Rust AI delta transfer, 4-channel Bayer ONNX runner (pmrid_bayer.onnx), 2% AWB LUT hysteresis, C1–C3 zoom/EV/Video Log recall, Save timing logs, and clean OIS/EIS ▾ video dropdown card.",
                    "Portrait Inline Bokeh & Live Vintage Lenses" to "Pick Bokeh Style (Swirl/Natural/Soap Bubble), Aperture Shape (Round/Hex/Octa/Heart/Anamorphic), and live GLSL Vintage Lens character (Helios-44 Swirl, Noctilux Cat's-Eye, 6/7/9-Blade, Spherical Glow) right in the Portrait viewfinder.",
                    "All-Mode Depth Toggle & 3-Dot AI Model Pickers" to "Depth Model now toggles across all 6 modes (Photo/Pro/Portrait/Video/Night/Macro) and releases GPU/RAM when OFF. Switch Depth Engine, Mask Model, and Scene Model directly from the 3-dot (...) menu without opening Settings.",
                    "Live 6-Vector Oklab ColorSlice (Viewfinder & Export)" to "Open ... → ColorSlice for a floating live 60 fps bar with Hue, Sat, and Density controls for Red, Skin, Yellow, Green, Cyan, and Blue plus global subtractive Film Density.",
                    "6-Stage Live Color Science Pipeline (... → Color Sci.)" to "Single-pass GLES ES 3.00 pipeline combining ACES 1.3 RGC (LED/neon fix), CIE CAT16 adaptation, Dual-Illuminant per-lens CCM matching (UW/Main/Tele), Fitzpatrick I–VI Skin Anchor, Hue-Preserving Highlight Roll-Off, and FPE 3×3 dye crosstalk.",
                    "Gallery Pro Color Grade, WB Repair & Exposure Fix" to "Gallery Edit → More → Pro Color Grade • WB/Exp Fix adds Shades-of-Gray Auto WB + 5 presets, Auto/manual over-under exposure recovery, ASC CDL, 3-way Lift/Gamma/Gain wheels, Oklab film density, 6-vector ColorSlice, and one-tap Copy/Paste Grade.",
                    "14 Framing Guides & 8 Portrait Pose Wireframes" to "Expanded Smart Lab with Portrait, Travel, Food, and Cinema framing overlays plus 8 original portrait pose wireframes.",
                ),
            )

            Spacer(modifier = Modifier.height(10.dp))

            GuideCard(
                title = "Pro Lab — Triggers & Focus Tab",
                accent = Color(0xFFA78BFA),
                items = listOf(
                    "Clap / Sound-Spike Shutter" to "Real AudioRecord peak-dBFS hands-free trigger with tunable sensitivity (-28 to -2 dBFS) and 1.2s cooldown.",
                    "Motion / Lightning-Flash Trigger" to "Enables live frame-delta trigger watching for movement or lightning.",
                    "Palm / Hand-Gesture 3s Timer" to "Uses your live subject mask to arm a hands-free 3s countdown.",
                    "AI Composition Coach" to "Offline rule-of-thirds & horizon framing coach (score 0–100 + hint, zero extra model RAM).",
                    "Lens Sharpness Heatmap" to "Live contrast-zone guide overlay on the viewfinder for checking sharp center vs corners.",
                    "AF Focus-Point Overlay" to "Automatically records every tap-to-focus coordinate per photoId.",
                    "Holy Grail Timelapse EV Ramp" to "Smooth moving-average EV ramping state to eliminate day-to-night timelapse flicker.",
                    "Highlight Recovery Burst" to "Tunes underexposed anchor recovery strength (0–100%) for extreme backlit scenes.",
                ),
            )

            Spacer(modifier = Modifier.height(10.dp))

            GuideCard(
                title = "Pro Lab — Export, Saved AI Models & Quick Tile",
                accent = Color(0xFFFB7185),
                items = listOf(
                    "Export Last Photo as 16-Bit TIFF" to "Writes uncompressed 16-bit-per-channel RGB TIFF with full 300 DPI tags to Downloads/Scam_TIFFs/.",
                    "Privacy-Safe Share (No EXIF/GPS)" to "Strips GPS coordinates, device info, timestamps, and EXIF blocks before opening the Android share sheet.",
                    "Volume Key Action" to "Overrides hardware Volume Up/Down to Shutter, Zoom Step, ±EV Step, or AE/AF Focus Lock.",
                    "Native Ultra HDR (JPEG_R)" to "Toggles Android 14+/16 hardware HDR gainmap capture preference.",
                    "Depth / Object ID / Segmentation Pickers (Saved)" to "All 3 model choices persist permanently across app restarts until you change them. Cycle quickly here or pick full cards above in Camera Guide.",
                    "AI Models & Denoise Importer" to "Opens the catalog to download, import (up to 2 GB mmap), or delete Depth, Detection, Segmentation, SR, and Denoise .tflite models.",
                    "Quick Settings Tile & Gestures" to "Add the Scam Camera tile in Android Quick Settings for 1-tap launch. Tap anywhere on the viewfinder to focus, long-press for AE/AF lock, drag horizontally across the zoom capsule for smooth logarithmic haptic zooming, and scroll the bottom bar for Modes & Pro Lab pills. Flash photos hold torch ON ~2.8s before capture to prevent black frames.",
                    "Dynamic RAM Scaling" to "Auto ESRGAN/SRNet (3072–8192 px), LUT Cache (20–96 LUTs), Burst Super-Res (up to 24 frames), and all CreativeLab processors automatically scale from live free RAM.",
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
                    "Auto Benchmark (12-Step Deep Audit)" to "Camera → MORE → Auto Benchmark tests preview, all ${com.hinnka.mycamera.raw.RawRenderingEngine.entries.size} rendering engines, all ${com.hinnka.mycamera.camera.CameraSoulProfile.ALL.size} Pro Scene Modes, all creative/Bento/video scope toggles, zoom, front/back switch, real Standard + RAW photo capture (with exposure/highlight/color cast stats), and 2.5s video recording, then saves a full report to Downloads/Scam_Logs/scam_benchmark_*.txt.",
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
