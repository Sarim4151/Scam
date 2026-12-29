package com.hinnka.mycamera.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.camera.ModeUpgradeRuntimeState
import com.hinnka.mycamera.data.UserPreferences
import com.hinnka.mycamera.ml.DepthModel
import com.hinnka.mycamera.ml.DepthModelManager
import com.hinnka.mycamera.ml.HfModelSource
import com.hinnka.mycamera.ui.prefs.rememberPreference
import com.hinnka.mycamera.video.AudioConsoleController
import com.hinnka.mycamera.video.MicIsolationMode

/**
 * Unified toggle hub for every per-mode upgrade (Photo, Pro, Macro, Night,
 * Portrait, Video, Gallery). Every feature can be individually toggled ON/OFF
 * or configured with a compact pill selector.
 */
@Composable
fun ModeUpgradesSettingsSection(
    accentColor: Color = Color(0xFFFFB74D),
) {
    // Photo
    var hdrHighlightProtect by rememberPreference(UserPreferences::hdrHighlightProtectEnabled)
    var smartActionFreeze by rememberPreference(UserPreferences::smartActionFreezeEnabled)
    var autoInSensor50Mp by rememberPreference(UserPreferences::autoInSensorCrop50MpEnabled)
    // Pro
    var zebraThreshold by rememberPreference(UserPreferences::zebraThresholdPercent)
    var peakingColor by rememberPreference(UserPreferences::focusPeakingColorName)
    var splitBlinkies by rememberPreference(UserPreferences::splitClippingBlinkiesEnabled)
    // Macro
    var macroPeakingBoost by rememberPreference(UserPreferences::macroAutoPeakingBoostEnabled)
    var macroFlashDiffuser by rememberPreference(UserPreferences::macroFlashDiffuserEnabled)
    var macroGyroStill by rememberPreference(UserPreferences::macroGyroStillShutterEnabled)
    // Night
    var nightModelChoice by rememberPreference(UserPreferences::nightBundledModelChoice)
    var nightSkySplit by rememberPreference(UserPreferences::nightSkyForegroundSplitEnabled)
    var nightTripodLong by rememberPreference(UserPreferences::nightTripodAutoLongEnabled)
    // Portrait
    var portraitFaceAe by rememberPreference(UserPreferences::portraitFacePriorityAeEnabled)
    var portraitEdgeRefine by rememberPreference(UserPreferences::portraitEdgeRefineEnabled)
    var portraitApertureRamp by rememberPreference(UserPreferences::portraitApertureRampEnabled)
    var hybridCoarseDepth by rememberPreference(UserPreferences::hybridCoarseDepthEnabled)
    val context = androidx.compose.ui.platform.LocalContext.current
    var da3Installed by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(
            DepthModelManager.installedModelFileOrNull(context, DepthModel.DEPTH_ANYTHING_V3) != null
        )
    }
    var da3Downloading by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(da3Downloading) {
        if (!da3Downloading) return@LaunchedEffect
        repeat(120) {
            kotlinx.coroutines.delay(1_500L)
            if (DepthModelManager.installedModelFileOrNull(context, DepthModel.DEPTH_ANYTHING_V3) != null) {
                da3Installed = true
                da3Downloading = false
                return@LaunchedEffect
            }
        }
        da3Downloading = false
    }
    // Video
    var videoBgRec by rememberPreference(UserPreferences::videoBackgroundRecordingEnabled)
    var videoAudioFilter by rememberPreference(UserPreferences::videoAudioFilterMode)
    var videoThermalStep by rememberPreference(UserPreferences::videoThermalAutoStepDownEnabled)
    // Gallery
    var galleryVersionsUi by rememberPreference(UserPreferences::galleryNamedVersionsUiEnabled)
    var galleryBatchExport by rememberPreference(UserPreferences::galleryBatchExportEnabled)
    var galleryAiRestore by rememberPreference(UserPreferences::galleryOneTapAiRestoreEnabled)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Mode Upgrades & Feature Toggles",
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = "Turn any upgrade ON or OFF per mode individually.",
            color = Color.White.copy(alpha = 0.62f),
            fontSize = 12.sp,
        )
        val nativeEngineStatus = remember { com.hinnka.mycamera.nativebridge.RustImageEngine.engineInfoSummary() }
        Text(
            text = "⚡ $nativeEngineStatus",
            color = accentColor.copy(alpha = 0.9f),
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(accentColor.copy(alpha = 0.14f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )

        ModeGroupCard("PHOTO MODE") {
            UpgradeToggleRow("ETTR Highlight Protection", "Pull exposure slightly on bright skies to prevent clipping", hdrHighlightProtect) {
                hdrHighlightProtect = it; ModeUpgradeRuntimeState.hdrHighlightProtectEnabled = it
            }
            UpgradeToggleRow("Smart Action / Pet Freeze", "Bias shutter faster when motion is detected", smartActionFreeze) {
                smartActionFreeze = it; ModeUpgradeRuntimeState.smartActionFreezeEnabled = it
            }
            UpgradeToggleRow("Auto 50 MP In-Sensor Crop", "Use full-res stream on 2×–3× daylight crops when supported", autoInSensor50Mp) {
                autoInSensor50Mp = it; ModeUpgradeRuntimeState.autoInSensorCrop50MpEnabled = it
            }
        }

        ModeGroupCard("PRO / MANUAL MODE") {
            UpgradeChipRow("Zebra Threshold", listOf("95%", "98%", "100%"), "${zebraThreshold}%", accentColor) {
                val v = it.removeSuffix("%").toIntOrNull() ?: 98
                zebraThreshold = v; ModeUpgradeRuntimeState.zebraThresholdPercent = v
            }
            UpgradeChipRow("Focus Peaking Color", listOf("AMBER", "RED", "GREEN", "CYAN"), peakingColor, accentColor) {
                peakingColor = it; ModeUpgradeRuntimeState.focusPeakingColorName = it
            }
            UpgradeToggleRow("Split Shadow / Highlight Blinkies", "Separate blue shadow crush from red highlight clip", splitBlinkies) {
                splitBlinkies = it; ModeUpgradeRuntimeState.splitClippingBlinkiesEnabled = it
            }
        }

        ModeGroupCard("MACRO MODE") {
            UpgradeToggleRow("Auto Focus Peaking Boost", "Brighten peaking sensitivity at close macro focus", macroPeakingBoost) {
                macroPeakingBoost = it; ModeUpgradeRuntimeState.macroAutoPeakingBoostEnabled = it
            }
            UpgradeToggleRow("Macro Flash Diffuser Bias", "Soften flash by -0.7 EV so shiny close-ups never clip", macroFlashDiffuser) {
                macroFlashDiffuser = it; ModeUpgradeRuntimeState.macroFlashDiffuserEnabled = it
            }
            UpgradeToggleRow("Micro-Shake Stillness Trigger", "Wait for calm gyro before firing close-up stacks", macroGyroStill) {
                macroGyroStill = it; ModeUpgradeRuntimeState.macroGyroStillShutterEnabled = it
            }
        }

        ModeGroupCard("NIGHT MODE") {
            UpgradeChipRow("Bundled Night AI Model", listOf("V2", "V3"), nightModelChoice, accentColor) {
                nightModelChoice = it; ModeUpgradeRuntimeState.nightBundledModelChoice = it
            }
            UpgradeToggleRow("Sky vs. Foreground Split Denoise", "Protect stars in sky while keeping buildings crisp", nightSkySplit) {
                nightSkySplit = it; ModeUpgradeRuntimeState.nightSkyForegroundSplitEnabled = it
            }
            UpgradeToggleRow("Tripod Auto Long Exposure", "Allow longer stacks when gyro variance is zero", nightTripodLong) {
                nightTripodLong = it; ModeUpgradeRuntimeState.nightTripodAutoLongEnabled = it
            }
        }

        ModeGroupCard("PORTRAIT MODE") {
            UpgradeToggleRow(
                title = "Hybrid Coarse Depth (DA3 + Hair Matte)",
                subtitle = when {
                    da3Installed -> "Ready ✓ · DA3 Small + bundled hair matte (ON/OFF)"
                    da3Downloading -> "Downloading Depth Anything 3 Small (~52 MB)…"
                    else -> "Toggle ON to auto-download DA3 Small (~52 MB) + use bundled hair matte"
                },
                checked = hybridCoarseDepth,
                onCheckedChange = { enable ->
                    if (enable && !da3Installed) {
                        val alreadyHere = DepthModelManager.installedModelFileOrNull(context, DepthModel.DEPTH_ANYTHING_V3) != null
                        if (alreadyHere) {
                            da3Installed = true
                            hybridCoarseDepth = true
                            ModeUpgradeRuntimeState.hybridCoarseDepthEnabled = true
                        } else {
                            da3Downloading = true
                            DepthModelManager.download(
                                context = context,
                                source = HfModelSource.preferred(context),
                                model = DepthModel.DEPTH_ANYTHING_V3,
                            )
                            hybridCoarseDepth = true
                            ModeUpgradeRuntimeState.hybridCoarseDepthEnabled = true
                        }
                    } else {
                        hybridCoarseDepth = enable
                        ModeUpgradeRuntimeState.hybridCoarseDepthEnabled = enable
                    }
                },
            )
            UpgradeToggleRow("Face-Priority AE / Skin-Tone Lock", "Keep backlit portrait faces naturally exposed", portraitFaceAe) {
                portraitFaceAe = it; ModeUpgradeRuntimeState.portraitFacePriorityAeEnabled = it
            }
            UpgradeToggleRow("Hair & Glasses Edge Refinement", "Luminance-edge feathering to remove bokeh halos", portraitEdgeRefine) {
                portraitEdgeRefine = it; ModeUpgradeRuntimeState.portraitEdgeRefineEnabled = it
            }
            UpgradeToggleRow("Aperture Ramp Preview", "Smooth live depth-of-field falloff preview", portraitApertureRamp) {
                portraitApertureRamp = it; ModeUpgradeRuntimeState.portraitApertureRampEnabled = it
            }
        }

        ModeGroupCard("VIDEO MODE") {
            UpgradeToggleRow("Background Video Recording", "Keep recording alive during brief app switch / screen off", videoBgRec) {
                videoBgRec = it; ModeUpgradeRuntimeState.videoBackgroundRecordingEnabled = it
            }
            UpgradeChipRow("Audio Wind / Voice Filter", listOf("OFF", "WIND_CUT", "VOICE_FOCUS"), videoAudioFilter, accentColor) {
                videoAudioFilter = it
                ModeUpgradeRuntimeState.videoAudioFilterMode = it
                AudioConsoleController.applyIsolationMode(
                    when (it) {
                        "WIND_CUT" -> MicIsolationMode.WIND_CUT
                        "VOICE_FOCUS" -> MicIsolationMode.VOICE_FOCUS
                        else -> MicIsolationMode.OFF
                    }
                )
            }
            UpgradeToggleRow("Thermal Auto Step-Down", "Ease heavy GL blur/NR when hot to keep FPS locked", videoThermalStep) {
                videoThermalStep = it; ModeUpgradeRuntimeState.videoThermalAutoStepDownEnabled = it
            }
        }

        ModeGroupCard("GALLERY & EDITOR") {
            UpgradeToggleRow("Named Edit Versions Bar", "Compare Original vs. AI Enhanced non-destructively", galleryVersionsUi) {
                galleryVersionsUi = it; ModeUpgradeRuntimeState.galleryNamedVersionsUiEnabled = it
            }
            UpgradeToggleRow("Batch Export with Engine", "Multi-select photos and export with one look", galleryBatchExport) {
                galleryBatchExport = it; ModeUpgradeRuntimeState.galleryBatchExportEnabled = it
            }
            UpgradeToggleRow("One-Tap AI Restore", "Run DnCNN denoise or Real-ESRGAN on any older photo", galleryAiRestore) {
                galleryAiRestore = it; ModeUpgradeRuntimeState.galleryOneTapAiRestoreEnabled = it
            }
        }
    }
}

@Composable
private fun ModeGroupCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            color = Color.White.copy(alpha = 0.72f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.9.sp,
        )
        content()
    }
}

@Composable
private fun UpgradeToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(text = subtitle, color = Color.White.copy(alpha = 0.56f), fontSize = 11.sp, lineHeight = 14.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun UpgradeChipRow(
    title: String,
    options: List<String>,
    selected: String,
    accentColor: Color,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(text = title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            options.forEach { option ->
                val active = option.equals(selected, ignoreCase = true)
                Text(
                    text = option.replace("_", " "),
                    color = if (active) Color(0xFF10141A) else Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) accentColor else Color.White.copy(alpha = 0.08f))
                        .clickable { onSelect(option) }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}
