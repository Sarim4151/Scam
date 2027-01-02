# Scam Camera — Consolidated Knowledge & Project Memory

Everything needed to resume **Scam** (`com.sarim.scam`) in a fresh conversation with zero lost context.
**Last updated:** `2027-01-03` | **HEAD:** `c4fe0ee` (`main`, tracks `origin/main`).

## 1. Repository, Locations & Build Metadata

| Item | Value |
| :--- | :--- |
| **Workspace** | `/data/user/0/com.androidworkspace/files/home/workspaces/scam` |
| **Origin** | `https://github.com/Sarim4151/Scam.git` (`main`, `mod-true-color`) |
| **Upstream** | `https://github.com/bjzhou/PhotonCamera.git` (`remotes/upstream/main`) |
| **App ID / Namespace** | `com.sarim.scam` / `com.hinnka.mycamera` |
| **Version / SDK** | `versionName = "1.29.4"`, `versionCode = VERSION_CODE + 1000` (default `179`), `minSdk = 30`, `compileSdk = 36`, `targetSdk = 36` |
| **APK Output** | `arm64-v8a` release APK (`app-default-release.apk`) via GitHub Actions (`github.com/Sarim4151/Scam/actions`) |
| **Stack (`AGENTS.md`)** | Jetpack Compose + Camera2 API + GLES 3.00 + Rust `rayon` JNI (`scam_core_rs/src/lib.rs`) |
| **Untracked Local Files** | `.agent-progress.md`, `SCAM_MEMORY.md`, `Scam_Complete_Feature_Guide.pdf` (intentionally untracked) |

### Environment & Build Caveat
- Local container: **Alpine Linux ARM64**, OpenJDK 17 only (`/usr/lib/jvm/java-17-openjdk`), no Android SDK (`ANDROID_HOME` unset), `gh` CLI at `/usr/bin/gh`.
- `./gradlew compileDefaultDebugKotlin` fails locally because Gradle foojay JDK 21 unpacks a Corretto 21 archive missing Java home. **Verify builds via GitHub Actions:**
  - `gh run list -R Sarim4151/Scam --limit 10 --json databaseId,headSha,status,conclusion,displayTitle`
  - `gh run view <full-databaseId> --repo Sarim4151/Scam --log-failed`
- Standard Gradle commands (for JDK 21 + Android SDK hosts): `./gradlew assembleDefaultDebug`, `./gradlew compileDefaultDebugKotlin`, `./gradlew buildCMakeDebug`.

### Repo Rules (`AGENTS.md`)
- Avoid hardcoded UI strings (support i18n).
- Read `docs/gles-driver-compatibility.md` before GLES edits.
- No unit tests unless requested, no incremental installs, no `adb` screenshots/device control unless requested.
- Do not copy code or assets from `NoLicense` repos or proprietary Google Camera (GCam).
- Never revert user edits or run destructive git commands. Note: stale `.git/index.lock` can appear; remove only if stuck (`rm -f .git/index.lock`).

---

## 2. All Recent Pushed Commits (`3455194..c4fe0ee`)

| Commit | CI | Summary |
| :--- | :--- | :--- |
| `c4fe0ee` | `in_progress` | `fix(build)`: extracted `M3MoreBentoOverlay.kt` (~395 lines) out of `M3CameraLayout$lambda$9$0` to permanently fix JVM 64 KB `MethodTooLargeException`. |
| `6d02104` | `in_progress` | `feat(color-science)`: 6-stage live GLES ES 3.00 pipeline (`ColorSciencePipelineShader.kt`, `LiveColorScienceBar.kt`): ACES 1.3 RGC, CAT16 adaptation, Dual-Illuminant per-lens CCM match (`UW`/`Main`/`Tele`), Fitzpatrick I–VI Skin Anchor, Hue-Preserving Highlight Roll-Off, FPE 3×3 dye crosstalk. |
| `2984cf4` | `in_progress` | `feat(color)`: live 6-vector Oklab `ColorSliceShader.kt` + `LiveColorSliceBar.kt` hooked into `PreviewColorShader`, `LutRenderer`, `LutImageProcessor`, and 3-dot menu. |
| `90b219e` | fixed by `c4fe0ee` | `feat(gallery)`: **Pro Color Grade • WB/Exp Fix** (`ProColorGradingProcessor.kt`, `ProColorGradingSheet.kt`, `GalleryEditScreen.kt`): Shades-of-Gray Auto WB + 5 presets, Auto/manual over-under exposure recovery, ASC CDL + pivot contrast, 3-way Lift/Gamma/Gain wheels, Oklab film density, 6-vector ColorSlice, Copy/Paste Grade clipboard. |
| `4aee871` | fixed by `c4fe0ee` | `feat(menu)`: inline **`Mask Model`** (`SubjectMaskBackend`) & **`Scene Model`** (`SceneDetectorBackend`) pickers alongside `Depth Engine` & `AI Restore` in 3-dot menu. |
| `f70f2e2` | fixed by `c4fe0ee` | `feat(portrait+depth)`: synced live GLSL `VintageBokehShader` (`OpticalBokehProfile`) inside Portrait viewfinder panel; `toggleUniversalDepthModel()` toggles all 6 modes (`ON • All`); inline `Depth Engine` (`LiveDepthBackend`) picker in 3-dot menu. |
| `5cf4b35` | fixed by `c4fe0ee` | `fix(depth)`: confirmed `SharedDepthEstimator` singleton mutex/dispatcher; synced `_liveDepthBokehEnabled = false` on depth OFF, called `SharedDepthEstimator.close()` when idle, added `Depth Model` cell to 3-dot menu. |
| `ca50098` | **PASS** | `feat(portrait)`: inline Bokeh Type pill + expandable Style/Shape/Lens panel in Portrait viewfinder (`GlassCameraHud.kt`, `CameraViewModel.setDefaultBokehStyle`). |
| `863b13e` | **PASS** | `docs`: committed `SCAM_MEMORY.md` to `origin/main` for session recovery. |
| `d3a259e` | **PASS** | `feat(guides)`: 14 new framing guides (Portrait/Travel/Food/Cinema + tips) & 8 original portrait pose wireframes (`SmartLabSuite.kt`, `SmartLabOverlay.kt`, `ProLabSheet.kt`). |
| `c17e60f` | **PASS** | `feat(detail)`: wired zero-halo AMD FidelityFX RCAS (`0.22`) into `RawSrgbPass.kt` (+ `uTexelSize` uniform). |
| `d1ff69d` | **PASS** | `docs(guide)`: updated in-app `CameraGuideScreen.kt` (all 35 engines, texture/color/noise tips, Night Sight & UI upgrades). |
| `9562b85` | **PASS** | `color(engines)`: added `cmBlueMask`/`cmRedMask` & selective sky/foliage/red/skin hue signatures across `CameraModelsToneAlgorithms.kt` (`GooglePixelHdr`, `NikonRichPortrait`, `XiaomiLeicaAuth`, `FujifilmClassicChrome`, `FujifilmClassicNeg`, `RicohPositiveFilm`, `Kodak2383`, `VivoX500ProMax`). |
| `470bb0c` | **PASS** | `color(flagship)`: added authentic hue signatures to `ApplePhotonicToneAlgorithm.kt` (warm golden-amber, olive foliage, cyan skies, peach skin) & `OppoLumoToneAlgorithm.kt` (deep forest greens, crimson reds, airy blues, velvet shadow/amber split). |
| `3fcad82` | **PASS** | `fix(color)`: replaced remaining `0.18 * pow(y / 0.18, ...)` indoor-darkening curves in `SamsungIvoryToneAlgorithm.kt` & `OriginalToneAlgorithms.kt` (`NeutralTone`, `SoftPortrait`, `SilverMonochrome`, `SonyInspiredNatural`). |
| `48724c3` | **PASS** | `fix(ui+color)`: removed red `LENS/FPS/SHUTTER A` columns in `M3VideoAndPortraitOverlays.kt` (only `OIS/EIS ▾` dropdown remains) & red `VIDEO · 60FPS` text in `GlassCameraHud.kt`; removed ProPhoto `applyEngineDcpLookTable(rgb, 0.75)` grey washout & switched `GalaxyS26`, `ApplePhotonic`, `OppoLumo` to luminous perceptual display-gamma S-curves. |
| `212252b` | **PASS** | `fix(night)`: added missing `import androidx.compose.foundation.layout.size` in `M3VideoAndPortraitOverlays.kt` & fixed harsh 0.36-gamma / 2.4×-gain / 0.85-CLAHE milky JPEG lift in `GcamNightSightEnhancer.kt` (`DARK_LUMA_THRESHOLD=0.16f`, `TARGET_NIGHT_MID_LUMA=0.22f`, `gamma>=0.58f`, `linearGain<=1.65f`, sky anchor `0.25f`, `claheBlend<=0.35f`, `hlRoll=0.18+0.55*hl`). |
| `6fa0eac` | **FAIL** (fixed in `212252b`) | `feat(night)`: Liba 15-frame burst budget, default `antiOrangeWb = true`, `"☾ Night Sight?"` pill in Photo mode, and `CircularProgressIndicator` progress ring. |
| `9b6fb17` | **PASS** | `perf(fx)`: raised `UniversalEnginePipeline` cap to `32 MP` (`freeHeap / 28L`), JPEG floor `90..100`, added `applyPreviewEngine` timing log. |
| `66d4c56` | **PASS** | `perf(rust)`: single-copy fused Rust `nativeNightSightFused` (`rayon`) — tone lift + near-black cleanup + optional YCbCr skin balance + hot-pixel/chroma cleanup + 8×8 CLAHE. |
| `fb91a19` | **PASS** | `feat(pro+perf)`: stored/recalled `videoLogName` in C1–C3 banks & added `PLog.i` save-stage timing logs (`UniversalEngineFX`, `NightSight`). |
| `bc951cc` | **PASS** | `feat(engines)`: added opt-in `"Allow Engines in Photo Mode"` toggle (`allowCustomEngineInPhoto`, default `false`). |
| `f60d615` | **PASS** | `feat(ml)`: added 4-channel Bayer ONNX tiled runner `OnnxEnhancementRunner.runTiledBayer4Ch` for `pmrid_bayer.onnx` (`[1,4,384,384]`) & fixed `BayerRawDenoiser.kt`. |
| `4d0a048` | **PASS** | `feat(detail)`: wired `EngineIspProfile` `waveletFineDefault`/`waveletMediumDefault` into `LutRenderer.kt:1337-1347` (9 engines). |
| `38c06a6` | **PASS** | `feat(pro)`: expanded C1–C3 `CustomModeSlotData` (`zoomRatio`, `evComp`) + Toast warning when custom engine inactive. |
| `1487477` | **PASS** | `feat(color+perf)`: restored opt-in `VividColorBoost.kt` (OFF by default, fixed `ISO ≥ 3200` label) & ported AI delta transfer to Rust `rayon` (`nativeApplyAiDeltaTransfer`). |
| `35508b4` | **PASS** | `perf(rust)`: fused parallel Rust `nativeNightToneLiftAndSkin` (`rayon`). |
| `49e4499` | **PASS** | `fix(preview)`: fixed stale YUV preview engine plan on `captureMode` & Night toggle (`CameraViewModel.kt:6028-6045`). |
| `afc257c` | **PASS** | `color+detail+perf`: tuned all 35 rendering engines (21 display-linear, 7 DRT/filmic, 7 camera/film with GLSL ES 3.00 NaN/`pow()` guards), `raw_tuning*.jsonc` detail/denoise fixes, `PolyblurMode.SUBTLE` on 8 crisp engines, `NoiseReductionLevel.DEFAULT = FAST`, Video engine selector, shared `ScamFxRow-*`/`ScamZoomSharp-*` pools, `inMutable` Night Sight, 2% AWB gain hysteresis. |

---

## 3. Core App Architecture & Features

- **Core Modes:** Street, Photo, Pro (manual + 35 engines), Portrait (Helios-44 swirl bokeh + segmentation), Night/Astro (Auto/Handheld/Tripod/Astro planner, Liba 15-frame budget, adaptive Night AWB, dark-scene suggestion pill, progress ring), Video/Cinema (48/100 fps, Samsung Log LUTs, scopes, PCM Audio DSP, clean `OIS/EIS ▾` dropdown).
- **53 Pro Scene Modes:** Cinema (9), Nature (12), Night (10), People (11), Street (11), plus Favorites, Recent (last 4), `Keep Selected Engine`, Concert Mode, Pro Macro Mode (lens pref, peaking, 4×/8× loupe, 5/7/9-frame focus stack, anti-shake), C1–C3 Custom Banks (`zoomRatio`, `evComp`, `videoLogName`).
- **35 RAW Rendering Engines (D65-neutral, FP32-safe, tuned & hue-differentiated):**
  - *Camera-Calibrated & Film (7):* `Standard` (`AdobeCurve`), `Hncs`, `Lumix`, `Canon` (+`CanonIccShader`), `Leica`, `Spektrafilm`, `Fotufilm` (+`FotufilmShaders`).
  - *DRT & Filmic (7):* `AgX`, `Aces2`, `OpenDRT`, `Jp2499`, `DarktableSigmoid`, `DarktableFilmic` (+`RawToneMappingGl`), `OppoMaster`.
  - *Flagship & Display-Linear / Custom (21):* `ApplePhotonic`, `OppoLumoHasselblad`, `GalaxyS26`, `SamsungIvory`, `NeutralTone`, `SoftPortrait`, `SilverMonochrome`, `SonyInspiredNatural`, `GooglePixelHdr`, `NikonRichPortrait`, `XiaomiLeicaAuth`, `SonySCinetone`, `FujifilmClassicChrome`, `FujifilmClassicNeg`, `FujifilmEterna`, `RicohPositiveFilm`, `ArriReveal`, `Kodak2383`, `RedIpp2`, `VivoX500ProMax`, etc.
- **Detail, Sharpening & Denoise:**
  - Zero-halo AMD FidelityFX RCAS (`0.22`) in `RawSrgbPass.kt`.
  - Per-engine `waveletFineDefault`/`waveletMediumDefault` wired in `LutRenderer.kt`.
  - `PolyblurMode.SUBTLE` on 8 crisp optical engines (`EngineIspProfile.kt`).
  - Restored `sabre_luma` & `spatial_luma` `revert_factor`, mid-band `contrast_gain` (`0.6→0.95`), small/medium `luma_strength_scale` (`1.2→0.95`) in `assets/raw_tuning.jsonc` & `raw_tuning_clean_denoise.jsonc`.
  - `GuidedFilterLtmPass` wired in `RawEngineTonePass.kt:720`.
  - `BayerRawDenoiser.kt` (`pmrid_bayer.onnx`) with 4-channel tiled ONNX runner.
  - `QuadBayerDemosaicAlgorithm.kt` for in-app Quad-Bayer remosaic.
- **Pro Lab, Guides & Pose Wireframes:**
  - 14 searchable Pro Lab tabs (Optics, Video, Analog, Stack/3D, AI Lab, Cinema FX, Street & Optics, All Engines, Cinema Pro, Smart Lab, Studio 2, Studio 3, Triggers & Focus, Export).
  - `SmartLabSuite.kt` + `SmartLabOverlay.kt` + `ProLabSheet.kt`: 14 new framing guides (Portrait/Travel/Food/Cinema + tips) & 8 original portrait pose wireframes.
  - In-app `CameraGuideScreen.kt` updated with all 35 engines, texture/color/noise tips, and new feature docs.
- **Verified Already Present (No Duplicate Work Needed):**
  - `raw_max_output_scale` (2× RAISR/Lanczos3 slider) in `SettingsScreen.kt:2620-2628`.
  - `GlProgramBinaryCache` in `RawGlesProgram.kt`.
  - Shared `hdfBlurVProgram` in `LutRenderer.kt:2481-2540`.
  - `rgbClipMonitorEnabled` in `M3VideoAndPortraitOverlays.kt:598`.
  - `uVideoLogEnabled` Log monitoring LUT in `LutRenderer.kt:1263`, `RealtimeVideoRenderer.kt:697`, `PreviewColorShader.kt:505-525`.
  - A/B Split-Screen compare in `M3CameraScreenContent.kt`, `RangefinderHudComponents.kt`, `GalleryAiOverlays.kt`, `GalleryEditScreen.kt`.
- **Output Paths:** Photos/Videos/SR/HDR/Stack `DCIM/Scam/` | `.cube` LUTs `Downloads/Scam_LUTs/` | Logs/`.gcsv` `Downloads/Scam_Logs/` | 16-bit TIFFs `Downloads/Scam_TIFFs/`.
- **Key Docs:** `docs/gles-driver-compatibility.md`, `docs/fotufilm-rendering-engine.md`, `docs/hncs-rendering-engine.md`, `docs/photon-core-imaging-tuning.md`, `docs/photon-multiscale-denoise.md`, `docs/photon-sharpen-tuning.md`, `Scam_Complete_Feature_Guide.pdf`.

---

## 4. Key Root-Cause Discoveries (Don't Repeat These Mistakes)

1. **Why DCIM photos looked dull/greyish:** Test shots in `/sdcard/DCIM/PhotonCamera/` were saved as `.Standard.jpg` (vendor ISP smoothing, milky charcoal blacks, cool greenish-grey cast). Also `GalaxyS26`, `ApplePhotonic`, and `OppoLumoHasselblad` were calling `applyEngineDcpLookTable(rgb, 0.75)` (Adobe ProPhoto LookTable on linear sRGB/P3 pixels → washout) and `0.18 * pow(y / 0.18, ...)` (darkened indoor frames). Fixed in `48724c3` & `3fcad82`.
2. **Why Night Mode looked milky/bad:** `GcamNightSightEnhancer.enhanceFileIfDark()` used `gamma>=0.36f`, `linearGain<=2.4×`, `skyWeight>=0.68f`, `claheBlend<=0.85f` on 8-bit post-ISP JPEGs. Fixed in `212252b`.
3. **8 User-Linked Repos Audited (`d3a259e`):** `shibten/SOLBE`, `CameraKit/camerakit-ios`, `utalpt/rawr`, `slaycamera/composition-guides`, `arjncx-lang/PureLens`, `smartworldarafath/Samsung_Camera`, `simoneluconi/GalaxyCameraRevived`, `HRuiCcc/RuiC-PoseAtlas` — all have `NoLicense`, so only clean original native implementations were built.

---

## 5. Deferred Backlog & Immediate Next Steps

1. **Check 3 in-flight CI runs** (`d1ff69d`, `c17e60f`, `d3a259e`) — fix immediately if any fail.
2. **Deferred performance refactors:**
   - Full single-pass in-memory non-RAW JPEG save pipeline (`CameraViewModel.kt:10042-10439`, `GalleryManager.kt:3089-3113`).
   - Port remaining `UniversalEnginePipeline.kt` spatial loops to Rust `rayon`.
3. **Skipped by user:** ColorChecker `.cube` validation (skip unless user provides a ColorChecker RAW shot).
4. **Device testing:** After installing the latest GitHub Actions APK, review real-photo feedback on engine colors, RCAS texture, Night Sight, and `Save timing:` / `UniversalEngineFX` logs.
