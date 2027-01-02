package com.hinnka.mycamera.ui.camera.m3

import android.content.Context
import android.hardware.camera2.CameraMetadata
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import java.util.Locale
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.camera.AspectRatio
import com.hinnka.mycamera.camera.CameraInfo
import com.hinnka.mycamera.camera.CameraState
import com.hinnka.mycamera.camera.LensType
import com.hinnka.mycamera.camera.PhotoCaptureProgress
import com.hinnka.mycamera.camera.PortraitBokehShape
import com.hinnka.mycamera.camera.PortraitOpticsStore
import com.hinnka.mycamera.camera.PortraitVintageBokeh
import com.hinnka.mycamera.gallery.MediaData
import com.hinnka.mycamera.lut.OpticalBokehProfile
import com.hinnka.mycamera.processor.BokehStyle
import com.hinnka.mycamera.R
import com.hinnka.mycamera.raw.RawRenderingEngine
import com.hinnka.mycamera.ui.camera.CameraParameter
import com.hinnka.mycamera.ui.camera.autoRotate
import com.hinnka.mycamera.ui.camera.buildZoomStopItems
import com.hinnka.mycamera.ui.camera.formatZoomRatioLabel
import com.hinnka.mycamera.ui.camera.includeCurrentZoomStop
import com.hinnka.mycamera.ui.camera.rememberPhotoCaptureProgress
import com.hinnka.mycamera.ui.icons.AppIcons
import com.hinnka.mycamera.ui.prefs.preferenceValue
import com.hinnka.mycamera.ui.theme.RangefinderTypography
import com.hinnka.mycamera.video.CaptureMode
import com.hinnka.mycamera.viewmodel.CameraViewModel
import com.hinnka.mycamera.viewmodel.GalleryViewModel
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.roundToInt

internal val LocalXProAccent = androidx.compose.runtime.compositionLocalOf { Color(0xFFFF6A1A) }
internal val GlassPillFill = Color(0xA80A0A0D)
internal val GlassDeepFill = Color(0xDB060609)
internal val GlassHairline = Color.White.copy(alpha = 0.12f)
internal val GlassAmber: Color
    @Composable
    @androidx.compose.runtime.ReadOnlyComposable
    get() = LocalXProAccent.current
internal val GlassAmberSoft: Color
    @Composable
    @androidx.compose.runtime.ReadOnlyComposable
    get() = LocalXProAccent.current.copy(alpha = 0.16f)
internal val GlassAmberBorder: Color
    @Composable
    @androidx.compose.runtime.ReadOnlyComposable
    get() = LocalXProAccent.current.copy(alpha = 0.78f)
internal val GlassRecordRed = Color(0xFFEF3E36)
internal val XProMono = FontFamily.Monospace
internal val XProTitaniumBrush = Brush.verticalGradient(
    colors = listOf(Color(0xE02C2C34), Color(0xF0121216))
)

internal enum class GlassCameraTab(val label: String) {
    MACRO("Macro"),
    NIGHT("Night"),
    VIDEO("Video"),
    PHOTO("Photo"),
    PORTRAIT("Portrait"),
    PRO("Pro"),
}

@Composable
internal fun Modifier.frostedGlassSurface(
    shape: androidx.compose.ui.graphics.Shape = CircleShape,
    highlighted: Boolean = false,
    deep: Boolean = false,
): Modifier = this
    .clip(shape)
    .background(
        when {
            highlighted -> GlassAmberSoft
            deep -> GlassDeepFill
            else -> GlassPillFill
        }
    )
    .border(
        width = 1.dp,
        color = if (highlighted) GlassAmberBorder else GlassHairline,
        shape = shape,
    )

@Composable
internal fun GlassCircleIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    highlighted: Boolean = false,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .size(size)
            .frostedGlassSurface(CircleShape, highlighted = highlighted)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
internal fun GlassTopToolbar(
    activeTab: GlassCameraTab,
    state: CameraState,
    activeEngine: RawRenderingEngine,
    engineStripOpen: Boolean,
    ultraHdrEnabled: Boolean,
    moreOpen: Boolean,
    quickSettingsOpen: Boolean,
    onFlashClick: () -> Unit,
    onHdrToggle: () -> Unit,
    onAspectClick: () -> Unit,
    onEnginePillClick: () -> Unit,
    onTimerClick: () -> Unit,
    onVideoResFpsClick: () -> Unit,
    onVideoFpsClick: () -> Unit = onVideoResFpsClick,
    onMoreClick: () -> Unit,
    onQuickSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isVideo = activeTab == GlassCameraTab.VIDEO || state.captureMode == CaptureMode.VIDEO
    val isRecording = state.videoRecordingState.isRecording
    val flashActive = if (isVideo) state.videoConfig.torchEnabled else state.flashMode != 0

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left cluster
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .frostedGlassSurface(RoundedCornerShape(11.dp), highlighted = flashActive)
                        .clickable(onClick = onFlashClick)
                        .autoRotate(),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (flashActive) AppIcons.FlashOn else AppIcons.FlashOff,
                        contentDescription = "Flash",
                        tint = if (flashActive) GlassAmber else Color.White,
                        modifier = Modifier.size(17.dp),
                    )
                }

                if (!isVideo) {
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .frostedGlassSurface(RoundedCornerShape(11.dp))
                            .clickable(onClick = onAspectClick)
                            .padding(horizontal = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = state.aspectRatio.getDisplayName(),
                            color = Color(0xFFE4E4E7),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = XProMono,
                            letterSpacing = 0.8.sp,
                        )
                    }
                }
                if (activeTab != GlassCameraTab.PRO && !isVideo) {
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .frostedGlassSurface(RoundedCornerShape(11.dp), highlighted = ultraHdrEnabled)
                            .clickable(onClick = onHdrToggle)
                            .padding(horizontal = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "HDR",
                            color = if (ultraHdrEnabled) GlassAmber else Color(0xFFE4E4E7),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = XProMono,
                            letterSpacing = 0.8.sp,
                        )
                    }
                }
            }

            // Center pill: Recording Timer in Video mode, or Active Rendering Engine Pill in Pro mode
            if (isVideo) {
                if (isRecording) {
                    val totalSec = (state.videoRecordingState.elapsedMs / 1000L).coerceAtLeast(0L)
                    val mm = totalSec / 60L
                    val ss = totalSec % 60L
                    val videoTelemetry by com.hinnka.mycamera.video.VideoRecorder.liveTelemetry.collectAsState()
                    val bitLabel = if (videoTelemetry.bitDepth >= 10) "10-BIT" else "8-BIT"
                    val aeLocked = !state.isShutterSpeedAuto && !state.isIsoAuto
                    val awbLocked = state.awbMode == 0
                    val remSec = videoTelemetry.remainingSeconds
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            modifier = Modifier
                                .height(34.dp)
                                .horizontalScroll(rememberScrollState())
                                .frostedGlassSurface(RoundedCornerShape(11.dp), deep = true)
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(GlassRecordRed),
                            )
                            Text(
                                text = String.format("%02d:%02d", mm, ss),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = XProMono,
                            )
                            if (remSec >= 0L) {
                                Text(
                                    text = "~${remSec / 60L}:${String.format("%02d", remSec % 60L)}",
                                    color = if (videoTelemetry.lowStorageWarning) Color(0xFFEF4444) else Color(0xFF9CA3AF),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = XProMono,
                                )
                            }
                            Text(
                                text = bitLabel,
                                color = if (videoTelemetry.bitDepth >= 10) GlassAmber else Color(0xFFD4D4D8),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = XProMono,
                            )
                            Text(
                                text = "DROP ${videoTelemetry.droppedFrames}",
                                color = if (videoTelemetry.droppedFrames > 0L) Color(0xFFF59E0B) else Color(0xFF9CA3AF),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = XProMono,
                            )
                            if (aeLocked) {
                                Text(text = "AE-L", color = GlassAmber, fontSize = 8.sp, fontWeight = FontWeight.Bold, fontFamily = XProMono)
                            }
                            if (awbLocked) {
                                Text(text = "AWB-L", color = Color(0xFF60A5FA), fontSize = 8.sp, fontWeight = FontWeight.Bold, fontFamily = XProMono)
                            }
                            if (videoTelemetry.thermalWarning) {
                                Text(
                                    text = "HOT",
                                    color = Color(0xFFEF4444),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = XProMono,
                                )
                            }
                            Text(
                                text = if (videoTelemetry.markerCount > 0) "FLAG ${videoTelemetry.markerCount}" else "FLAG",
                                color = GlassAmber,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = XProMono,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .clickable { com.hinnka.mycamera.video.VideoRecorder.dropClipMarker() }
                                    .padding(horizontal = 5.dp, vertical = 2.dp),
                            )
                        }
                        // Compact live L/R audio level bar on Video HUD
                        val lNorm = ((videoTelemetry.audioLeftDbfs + 60f) / 60f).coerceIn(0f, 1f)
                        val rNorm = ((videoTelemetry.audioRightDbfs + 60f) / 60f).coerceIn(0f, 1f)
                        Row(
                            modifier = Modifier.width(120.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            listOf(lNorm, rNorm).forEach { lvl ->
                                val barColor = when {
                                    lvl > 0.90f -> Color(0xFFEF4444)
                                    lvl > 0.72f -> Color(0xFFF59E0B)
                                    else -> Color(0xFF22C55E)
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color.White.copy(alpha = 0.18f)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(lvl)
                                            .fillMaxHeight()
                                            .background(barColor),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val videoTelemetry by com.hinnka.mycamera.video.VideoRecorder.liveTelemetry.collectAsState()
                    val bitLabel = if (state.videoConfig.logProfile.isEnabled || videoTelemetry.bitDepth >= 10) "10-BIT" else "8-BIT"
                    Row(
                        modifier = Modifier
                            .height(34.dp)
                            .frostedGlassSurface(RoundedCornerShape(11.dp))
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = state.videoConfig.resolution.displayName,
                            color = Color(0xFFF4F4F5),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = XProMono,
                            letterSpacing = 0.5.sp,
                            modifier = Modifier.clickable(onClick = onVideoResFpsClick),
                        )
                        Text(
                            text = "·",
                            color = Color(0xFF71717A),
                            fontSize = 10.sp,
                        )
                        Text(
                            text = "${state.videoConfig.fps.fps}FPS",
                            color = Color(0xFFF4F4F5),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = XProMono,
                            letterSpacing = 0.5.sp,
                            modifier = Modifier.clickable(onClick = onVideoFpsClick),
                        )
                        Text(
                            text = bitLabel,
                            color = if (bitLabel == "10-BIT") GlassAmber else Color(0xFFA1A1AA),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = XProMono,
                        )
                    }
                }
            } else if (state.isProfessionalMode || activeTab == GlassCameraTab.MACRO) {
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .frostedGlassSurface(RoundedCornerShape(11.dp), highlighted = engineStripOpen)
                        .clickable(onClick = onEnginePillClick)
                        .padding(horizontal = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(GlassAmber),
                    )
                    Text(
                        text = "${glassEngineShortName(activeEngine)} ▾",
                        color = Color(0xFFF4F4F5),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = XProMono,
                        letterSpacing = 0.8.sp,
                    )
                }
            }

            // Right cluster: Timer, More (•••), Settings (⚙)
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!isRecording) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .frostedGlassSurface(RoundedCornerShape(11.dp), highlighted = state.timerSeconds > 0)
                            .clickable(onClick = onTimerClick)
                            .autoRotate(),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.timerSeconds > 0) {
                            Text(
                                text = "${state.timerSeconds}s",
                                color = GlassAmber,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = XProMono,
                            )
                        } else {
                            Icon(
                                imageVector = AppIcons.Timer,
                                contentDescription = "Timer",
                                tint = Color(0xFFE4E4E7),
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .frostedGlassSurface(RoundedCornerShape(11.dp), highlighted = moreOpen)
                        .clickable(onClick = onMoreClick)
                        .autoRotate(),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = AppIcons.MoreHoriz,
                        contentDescription = "More tools",
                        tint = if (moreOpen) GlassAmber else Color(0xFFE4E4E7),
                        modifier = Modifier.size(18.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .frostedGlassSurface(RoundedCornerShape(11.dp), highlighted = quickSettingsOpen)
                        .clickable(onClick = onQuickSettingsClick)
                        .autoRotate(),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = if (quickSettingsOpen) GlassAmber else Color(0xFFE4E4E7),
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }

        // Subtle MSS 2 telemetry readout strip directly under the top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 5.dp, start = 4.dp, end = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = String.format(
                    Locale.US,
                    "MSS 2 · %.0fmm · %.1f×",
                    (state.zoomRatio.coerceAtLeast(0.5f) * 24f),
                    state.zoomRatio.coerceAtLeast(0.5f),
                ),
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 9.5.sp,
                fontFamily = XProMono,
                letterSpacing = 1.1.sp,
            )
            if (!isVideo) {
                Text(
                    text = glassEngineShortName(activeEngine),
                    color = if (state.isProfessionalMode) GlassAmber.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.58f),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = XProMono,
                    letterSpacing = 1.1.sp,
                )
            }
        }
    }
}

@Composable
internal fun GlassContextualSubPills(
    activeTab: GlassCameraTab,
    virtualAperture: Float,
    lightingEnabled: Boolean,
    lightingLabel: String,
    nightSightActive: Boolean,
    onApertureChange: (Float) -> Unit,
    onLightingClick: () -> Unit,
    onNightSightToggle: () -> Unit,
    bokehStyle: BokehStyle = BokehStyle.NATURAL,
    onBokehStyleChange: (BokehStyle) -> Unit = {},
    vintageBokehProfile: OpticalBokehProfile = OpticalBokehProfile.OFF,
    onVintageBokehProfileChange: (OpticalBokehProfile) -> Unit = {},
    onMacroToolsClick: () -> Unit = {},
    onMacroSettingsClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var apertureSliderExpanded by remember(activeTab) { mutableStateOf(false) }
    var bokehPanelExpanded by remember(activeTab) { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (activeTab) {
            GlassCameraTab.PORTRAIT -> {
                val portraitOpts by PortraitOpticsStore.state.collectAsState()
                val baseBokehLabel = stringResource(
                    when (bokehStyle) {
                        BokehStyle.DEFAULT -> R.string.gallery_bokeh_style_default
                        BokehStyle.NATURAL -> R.string.gallery_bokeh_style_natural
                        BokehStyle.BUBBLE -> R.string.gallery_bokeh_style_bubble
                    },
                )
                val activeBokehLabel = when {
                    vintageBokehProfile != OpticalBokehProfile.OFF -> vintageBokehProfile.label
                    portraitOpts.vintageBokeh != PortraitVintageBokeh.OFF -> portraitOpts.vintageBokeh.label
                    portraitOpts.bokehShape != PortraitBokehShape.ROUND -> portraitOpts.bokehShape.label
                    else -> baseBokehLabel
                }
                val hasCustomOpticsBokeh =
                    vintageBokehProfile != OpticalBokehProfile.OFF ||
                        portraitOpts.vintageBokeh != PortraitVintageBokeh.OFF ||
                        portraitOpts.bokehShape != PortraitBokehShape.ROUND ||
                        bokehStyle != BokehStyle.NATURAL

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(top = 4.dp, start = 12.dp, end = 12.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .frostedGlassSurface(RoundedCornerShape(50), highlighted = apertureSliderExpanded)
                            .clickable {
                                apertureSliderExpanded = !apertureSliderExpanded
                                if (apertureSliderExpanded) bokehPanelExpanded = false
                            }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = String.format(Locale.US, "f/%.1f ▾", virtualAperture.takeIf { it > 0f } ?: 2.8f),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .frostedGlassSurface(
                                RoundedCornerShape(50),
                                highlighted = bokehPanelExpanded || hasCustomOpticsBokeh,
                            )
                            .clickable {
                                bokehPanelExpanded = !bokehPanelExpanded
                                if (bokehPanelExpanded) apertureSliderExpanded = false
                            }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "◉ $activeBokehLabel ▾",
                            color = if (bokehPanelExpanded || hasCustomOpticsBokeh) GlassAmber else Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .frostedGlassSurface(RoundedCornerShape(50), highlighted = lightingEnabled)
                            .clickable(onClick = onLightingClick)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "☀ $lightingLabel ▾",
                            color = if (lightingEnabled) GlassAmber else Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }

                AnimatedVisibility(visible = apertureSliderExpanded) {
                    Row(
                        modifier = Modifier
                            .padding(top = 8.dp, start = 36.dp, end = 36.dp)
                            .fillMaxWidth()
                            .frostedGlassSurface(RoundedCornerShape(18.dp), deep = true)
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("f/1.4", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                        Slider(
                            value = virtualAperture.coerceIn(1.2f, 16f),
                            onValueChange = onApertureChange,
                            valueRange = 1.2f..16f,
                            colors = SliderDefaults.colors(
                                thumbColor = GlassAmber,
                                activeTrackColor = GlassAmber,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Text("f/16", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                    }
                }

                AnimatedVisibility(visible = bokehPanelExpanded) {
                    Column(
                        modifier = Modifier
                            .padding(top = 8.dp, start = 20.dp, end = 20.dp)
                            .fillMaxWidth()
                            .frostedGlassSurface(RoundedCornerShape(18.dp), deep = true)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Style", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            BokehStyle.entries.forEach { style ->
                                val selected = bokehStyle == style &&
                                    portraitOpts.vintageBokeh == PortraitVintageBokeh.OFF &&
                                    portraitOpts.bokehShape == PortraitBokehShape.ROUND
                                val label = stringResource(
                                    when (style) {
                                        BokehStyle.DEFAULT -> R.string.gallery_bokeh_style_default
                                        BokehStyle.NATURAL -> R.string.gallery_bokeh_style_natural
                                        BokehStyle.BUBBLE -> R.string.gallery_bokeh_style_bubble
                                    },
                                )
                                Text(
                                    text = label,
                                    color = if (selected) Color.Black else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (selected) GlassAmber else Color.White.copy(alpha = 0.12f))
                                        .clickable {
                                            onBokehStyleChange(style)
                                            if (portraitOpts.vintageBokeh != PortraitVintageBokeh.OFF ||
                                                portraitOpts.bokehShape != PortraitBokehShape.ROUND
                                            ) {
                                                PortraitOpticsStore.update {
                                                    it.copy(
                                                        vintageBokeh = PortraitVintageBokeh.OFF,
                                                        bokehShape = PortraitBokehShape.ROUND,
                                                    )
                                                }
                                            }
                                            if (vintageBokehProfile != OpticalBokehProfile.OFF) {
                                                onVintageBokehProfileChange(OpticalBokehProfile.OFF)
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Shape", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            PortraitBokehShape.entries.forEach { shape ->
                                val selected = portraitOpts.bokehShape == shape
                                Text(
                                    text = shape.label,
                                    color = if (selected) Color.Black else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (selected) GlassAmber else Color.White.copy(alpha = 0.12f))
                                        .clickable {
                                            PortraitOpticsStore.update { it.copy(bokehShape = shape) }
                                            val mappedLive = when (shape) {
                                                PortraitBokehShape.ROUND ->
                                                    if (portraitOpts.vintageBokeh == PortraitVintageBokeh.OFF) OpticalBokehProfile.OFF else vintageBokehProfile
                                                PortraitBokehShape.HEX_6 -> OpticalBokehProfile.BLADES_6
                                                PortraitBokehShape.OCTA_8 -> OpticalBokehProfile.BLADES_9
                                                PortraitBokehShape.HEART -> OpticalBokehProfile.SPHERICAL_GLOW
                                                PortraitBokehShape.ANAMORPHIC_OVAL -> OpticalBokehProfile.SPHERICAL_GLOW
                                            }
                                            onVintageBokehProfileChange(mappedLive)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Lens", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            PortraitVintageBokeh.entries.forEach { lens ->
                                val selected = portraitOpts.vintageBokeh == lens
                                Text(
                                    text = lens.label,
                                    color = if (selected) Color.Black else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (selected) GlassAmber else Color.White.copy(alpha = 0.12f))
                                        .clickable {
                                            PortraitOpticsStore.update { it.copy(vintageBokeh = lens) }
                                            val mappedLive = when (lens) {
                                                PortraitVintageBokeh.OFF -> OpticalBokehProfile.OFF
                                                PortraitVintageBokeh.HELIOS_44,
                                                PortraitVintageBokeh.PETZVAL -> OpticalBokehProfile.SWIRLY_HELIOS
                                                PortraitVintageBokeh.NOCTILUX -> OpticalBokehProfile.CATS_EYE_NOCTILUX
                                            }
                                            onVintageBokehProfileChange(mappedLive)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Vintage", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            OpticalBokehProfile.entries.forEach { profile ->
                                val selected = vintageBokehProfile == profile
                                Text(
                                    text = profile.label,
                                    color = if (selected) Color.Black else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (selected) GlassAmber else Color.White.copy(alpha = 0.12f))
                                        .clickable { onVintageBokehProfileChange(profile) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }

            GlassCameraTab.MACRO -> {
                Row(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .height(36.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .frostedGlassSurface(RoundedCornerShape(50), highlighted = true)
                            .clickable(onClick = onMacroSettingsClick)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "✿ Macro Settings ▾",
                            color = Color(0xFF34D399),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .frostedGlassSurface(RoundedCornerShape(50))
                            .clickable(onClick = onMacroToolsClick)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Focus Fusion",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            GlassCameraTab.NIGHT -> {
                Row(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .height(36.dp)
                        .frostedGlassSurface(RoundedCornerShape(50), highlighted = nightSightActive)
                        .clickable(onClick = onNightSightToggle)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (nightSightActive) "☾ Night Sight HDR+ ▾" else "☾ Auto Night ▾",
                        color = if (nightSightActive) GlassAmber else Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            else -> Unit
        }
    }
}

@Composable
internal fun GlassProSideRailAndScopes(
    focusPeakingActive: Boolean,
    lightingActive: Boolean,
    histogramActive: Boolean,
    lumaBins: FloatArray?,
    onLightingClick: () -> Unit,
    onFocusPeakingClick: () -> Unit,
    onHistogramClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        if (focusPeakingActive) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 16.dp, top = 8.dp)
                    .frostedGlassSurface(RoundedCornerShape(50), deep = true)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(GlassAmber),
                )
                Text(
                    text = "Focus Peaking",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        if (histogramActive && lumaBins != null && lumaBins.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 16.dp, top = 6.dp)
                    .size(width = 148.dp, height = 74.dp)
                    .frostedGlassSurface(RoundedCornerShape(12.dp), deep = true)
                    .clickable(onClick = onHistogramClick)
                    .padding(8.dp),
            ) {
                val canvasAccent = LocalXProAccent.current
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val maxBin = (lumaBins.maxOrNull() ?: 1f).coerceAtLeast(1f)
                    val path = Path()
                    val w = size.width
                    val h = size.height
                    // Subtle grid lines
                    drawLine(
                        Color.White.copy(alpha = 0.12f),
                        Offset(w * 0.5f, 0f),
                        Offset(w * 0.5f, h),
                        1f,
                    )
                    drawLine(
                        Color.White.copy(alpha = 0.12f),
                        Offset(0f, h * 0.5f),
                        Offset(w, h * 0.5f),
                        1f,
                    )
                    path.moveTo(0f, h)
                    lumaBins.forEachIndexed { idx, v ->
                        val x = (idx.toFloat() / (lumaBins.size - 1).coerceAtLeast(1)) * w
                        val y = h - (v / maxBin).coerceIn(0f, 1f) * (h * 0.92f)
                        path.lineTo(x, y)
                    }
                    path.lineTo(w, h)
                    path.close()
                    drawPath(
                        path = path,
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                canvasAccent.copy(alpha = 0.72f),
                                Color(0xFF60A5FA).copy(alpha = 0.72f),
                            )
                        ),
                    )
                }
            }
        }

        // Right-edge vertical frosted quick rail (Lighting, AF/Peaking, Histogram/Scope)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 14.dp, top = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GlassCircleIconButton(
                onClick = onLightingClick,
                highlighted = lightingActive,
                size = 42.dp,
            ) {
                Text(
                    text = "☀",
                    color = if (lightingActive) GlassAmber else Color.White,
                    fontSize = 16.sp,
                )
            }
            GlassCircleIconButton(
                onClick = onFocusPeakingClick,
                highlighted = focusPeakingActive,
                size = 42.dp,
            ) {
                Text(
                    text = "FP",
                    color = if (focusPeakingActive) GlassAmber else Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            GlassCircleIconButton(
                onClick = onHistogramClick,
                highlighted = histogramActive,
                size = 42.dp,
            ) {
                Icon(
                    imageVector = AppIcons.GridView,
                    contentDescription = "Histogram",
                    tint = if (histogramActive) GlassAmber else Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
internal fun GlassZoomCapsule(
    viewModel: CameraViewModel,
    zoomRatio: Float,
    availableCameras: List<CameraInfo>,
    currentCameraId: String,
    onZoomStopClick: (Float) -> Unit,
    onLensSwitch: (String) -> Unit,
    onBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val hostView = LocalView.current
    val currentCamera = availableCameras.find { it.cameraId == currentCameraId }
    val frontCamera = currentCamera?.takeIf { it.lensType == LensType.FRONT }
    val mainCamera = frontCamera ?: availableCameras.find { it.lensType == LensType.BACK_MAIN }
    val customFocalLengths by preferenceValue { it.customFocalLengths }
    val hiddenFocalLengths by preferenceValue { it.hiddenFocalLengths }
    val lensZoomStops = viewModel.calculateLensZoomStops(availableCameras, currentCamera)
    val rawStops = viewModel.allZoomStops(
        lensZoomStops,
        mainCamera,
        currentCamera,
        customFocalLengths,
        hiddenFocalLengths,
    )
    val baseStops = if (rawStops.isNotEmpty()) rawStops else listOf(1f, 2f)
    val displayStops = remember(baseStops, zoomRatio) {
        includeCurrentZoomStop(baseStops, zoomRatio).take(6)
    }
    val items = remember(displayStops, availableCameras, currentCamera) {
        buildZoomStopItems(displayStops, availableCameras, currentCamera)
    }

    val minZoom = remember(baseStops, currentCamera) {
        val rawMin = baseStops.minOrNull() ?: 1f
        if (rawMin < 1f) rawMin.coerceAtLeast(0.5f) else 1f
    }
    // Automatically detect true device optical + digital zoom ceiling (no hardcoded 20x limit!)
    val maxZoom = remember(availableCameras, currentCamera, baseStops) {
        val detected = if (currentCamera?.lensType == LensType.FRONT) {
            currentCamera.maxZoom * currentCamera.displayIntrinsicZoomRatio.coerceAtLeast(1f)
        } else {
            val backMax = availableCameras
                .filter { it.lensType != LensType.FRONT }
                .maxOfOrNull { it.maxZoom * it.displayIntrinsicZoomRatio.coerceAtLeast(1f) }
            maxOf(backMax ?: 10f, baseStops.maxOrNull() ?: 2f)
        }
        detected.coerceIn(2f, 100f)
    }
    val vibrator = remember(hostView.context) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (hostView.context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                hostView.context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()
    }
    fun fireTickHaptic(isDetent: Boolean = false) {
        val vib = vibrator
        if (vib != null && vib.hasVibrator()) {
            val fired = runCatching {
                val durationMs = if (isDetent) 22L else 14L
                val amplitude = if (isDetent) 255 else 185
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val effect = if (vib.hasAmplitudeControl()) {
                        VibrationEffect.createOneShot(durationMs, amplitude)
                    } else {
                        VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
                    }
                    vib.vibrate(effect)
                } else {
                    @Suppress("DEPRECATION")
                    vib.vibrate(durationMs)
                }
                true
            }.getOrDefault(false)
            if (fired) return
        }
        hostView.performHapticFeedback(
            if (isDetent) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.CLOCK_TICK,
            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING,
        )
    }

    var isScrubbing by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var scrubZoom by remember { mutableStateOf(zoomRatio) }
    var lastHapticTick by remember { mutableStateOf(-1) }
    var lastInteractionSeq by remember { mutableStateOf(0) }
    val currentZoomRef = rememberUpdatedState(zoomRatio)
    val currentMinRef = rememberUpdatedState(minZoom)
    val currentMaxRef = rememberUpdatedState(maxZoom)

    LaunchedEffect(zoomRatio, currentCameraId) {
        if (!isDragging) scrubZoom = zoomRatio
    }
    LaunchedEffect(currentCameraId) {
        if (!isDragging) {
            isScrubbing = false
            lastHapticTick = -1
        }
    }
    LaunchedEffect(isScrubbing, isDragging, lastInteractionSeq) {
        if (isScrubbing && !isDragging) {
            kotlinx.coroutines.delay(1100L)
            isScrubbing = false
            lastHapticTick = -1
        }
    }

    fun zoomTickBucket(z: Float): Int = when {
        z < 3f -> (z * 10f).toInt()
        z < 10f -> 30 + ((z - 3f) * 5f).toInt()
        else -> 65 + ((z - 10f) * 2f).toInt()
    }
    fun isMajorZoomDetent(z: Float): Boolean =
        listOf(0.5f, 1f, 2f, 3f, 5f, 10f, 20f).any { abs(z - it) < 0.08f }

    val dragZoomModifier = Modifier.pointerInput(Unit) {
        detectHorizontalDragGestures(
            onDragStart = {
                isDragging = true
                isScrubbing = true
                lastInteractionSeq++
                scrubZoom = currentZoomRef.value.coerceIn(currentMinRef.value, currentMaxRef.value)
                lastHapticTick = zoomTickBucket(scrubZoom)
                fireTickHaptic(isMajorZoomDetent(scrubZoom))
            },
            onDragEnd = {
                isDragging = false
                lastInteractionSeq++
            },
            onDragCancel = {
                isDragging = false
                isScrubbing = false
                lastHapticTick = -1
            },
            onHorizontalDrag = { change, dragAmount ->
                change.consume()
                lastInteractionSeq++
                val lo = kotlin.math.ln(currentMinRef.value.toDouble().coerceAtLeast(0.1))
                val hi = kotlin.math.ln(currentMaxRef.value.toDouble().coerceAtLeast(1.1))
                val curLog = kotlin.math.ln(scrubZoom.toDouble().coerceAtLeast(0.1))
                val sensitivity = (hi - lo) / (260.0 * density)
                val nextLog = (curLog - dragAmount * sensitivity).coerceIn(lo, hi)
                val nextZoom = kotlin.math.exp(nextLog).toFloat()
                    .coerceIn(currentMinRef.value, currentMaxRef.value)
                scrubZoom = nextZoom
                viewModel.setZoomRatio(nextZoom)
                val tick = zoomTickBucket(nextZoom)
                if (tick != lastHapticTick) {
                    lastHapticTick = tick
                    fireTickHaptic(isMajorZoomDetent(nextZoom))
                }
            },
        )
    }

    Column(
        modifier = modifier
            .onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Curved radial arc zoom wheel pops up ONLY while sliding finger (auto-hides after lifting)
        AnimatedVisibility(
            visible = isScrubbing,
            enter = fadeIn(tween(120)) + expandVertically(),
            exit = fadeOut(tween(160)) + shrinkVertically(),
        ) {
            Box(
                modifier = Modifier
                    .padding(bottom = 6.dp)
                    .width(284.dp)
                    .height(86.dp)
                    .clip(RoundedCornerShape(topStart = 140.dp, topEnd = 140.dp, bottomStart = 18.dp, bottomEnd = 18.dp))
                    .then(dragZoomModifier),
                contentAlignment = Alignment.BottomCenter,
            ) {
                val wheelAccent = LocalXProAccent.current
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val wheelR = w * 0.68f
                    val centerX = w / 2f
                    val centerY = wheelR + h * 0.10f

                    // Smoked obsidian curved arc shell
                    drawCircle(
                        color = Color(if (isDragging) 0xE6060609 else 0xC8060609),
                        radius = wheelR + 4.dp.toPx(),
                        center = Offset(centerX, centerY),
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = if (isDragging) 0.24f else 0.14f),
                        radius = wheelR + 4.dp.toPx(),
                        center = Offset(centerX, centerY),
                        style = Stroke(width = 1.dp.toPx()),
                    )

                    val lo = kotlin.math.ln(minZoom.toDouble().coerceAtLeast(0.1))
                    val hi = kotlin.math.ln(maxZoom.toDouble().coerceAtLeast(1.1))
                    val cur = kotlin.math.ln(scrubZoom.toDouble().coerceAtLeast(0.1))
                    val curNorm = ((cur - lo) / (hi - lo).coerceAtLeast(1e-4)).toFloat()

                    val totalAngleSpanDeg = 120f
                    val tickCount = 48
                    val tickOuterR = wheelR - 3.dp.toPx()
                    for (i in 0..tickCount) {
                        val norm = i.toFloat() / tickCount
                        val angleDeg = -90f + (norm - curNorm) * totalAngleSpanDeg
                        if (angleDeg < -130f || angleDeg > -50f) continue
                        val rad = Math.toRadians(angleDeg.toDouble())
                        val isMajor = i % 6 == 0
                        val tickLen = if (isMajor) 13.dp.toPx() else 6.5.dp.toPx()
                        val alphaFade = (1f - (abs(angleDeg + 90f) / 42f)).coerceIn(0.12f, 1f)
                        val x1 = centerX + (tickOuterR * kotlin.math.cos(rad)).toFloat()
                        val y1 = centerY + (tickOuterR * kotlin.math.sin(rad)).toFloat()
                        val x2 = centerX + ((tickOuterR - tickLen) * kotlin.math.cos(rad)).toFloat()
                        val y2 = centerY + ((tickOuterR - tickLen) * kotlin.math.sin(rad)).toFloat()
                        drawLine(
                            color = Color.White.copy(alpha = (if (isMajor) 0.92f else 0.42f) * alphaFade),
                            start = Offset(x1, y1),
                            end = Offset(x2, y2),
                            strokeWidth = (if (isMajor) 2.2.dp else 1.2.dp).toPx(),
                            cap = StrokeCap.Round,
                        )
                    }

                    // Highlighted major focal detent dots along the arc
                    listOf(0.5f, 1f, 2f, 3f, 5f, 10f).filter { it in minZoom..maxZoom }.forEach { stop ->
                        val stopNorm = ((kotlin.math.ln(stop.toDouble()) - lo) / (hi - lo).coerceAtLeast(1e-4)).toFloat()
                        val angleDeg = -90f + (stopNorm - curNorm) * totalAngleSpanDeg
                        if (angleDeg in -126f..-54f) {
                            val rad = Math.toRadians(angleDeg.toDouble())
                            val dotR = tickOuterR - 18.dp.toPx()
                            val dx = centerX + (dotR * kotlin.math.cos(rad)).toFloat()
                            val dy = centerY + (dotR * kotlin.math.sin(rad)).toFloat()
                            val active = abs(stop - scrubZoom) < 0.08f
                            drawCircle(
                                color = if (active) wheelAccent else Color.White.copy(alpha = 0.55f),
                                radius = if (active) 3.5.dp.toPx() else 2.2.dp.toPx(),
                                center = Offset(dx, dy),
                            )
                        }
                    }

                    // Glowing dynamic-accent top center index needle
                    val needleTop = centerY - wheelR - 3.dp.toPx()
                    drawLine(
                        color = wheelAccent,
                        start = Offset(centerX, needleTop),
                        end = Offset(centerX, needleTop + 20.dp.toPx()),
                        strokeWidth = 2.8.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawCircle(
                        color = wheelAccent,
                        radius = 3.2.dp.toPx(),
                        center = Offset(centerX, needleTop),
                    )
                }

                // Crisp monospace focal readout nestled inside the round wheel
                Column(
                    modifier = Modifier.padding(bottom = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = String.format(Locale.US, "‹  %.1f× · %dmm  ›", scrubZoom, (scrubZoom * 24f).roundToInt()),
                        color = GlassAmber,
                        fontSize = 13.sp,
                        fontFamily = XProMono,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    Text(
                        text = String.format(Locale.US, "MAX %.0f×", maxZoom),
                        color = Color.White.copy(alpha = 0.5f),
                        fontSize = 8.5.sp,
                        fontFamily = XProMono,
                        letterSpacing = 1.2.sp,
                    )
                }
            }
        }

        // Compact minimal normal-camera zoom circles — tap to jump, slide finger to pop up the arc wheel
        Row(
            modifier = Modifier
                .frostedGlassSurface(CircleShape)
                .then(dragZoomModifier)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.take(4).forEach { item ->
                val isSelected = abs(item.zoomRatio - zoomRatio) <= 0.06f
                val labelText = formatZoomRatioLabel(item.zoomRatio).replace(".0x", "").replace("x", "")
                Box(
                    modifier = Modifier
                        .size(if (isSelected) 34.dp else 30.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) GlassAmberSoft else Color.Transparent)
                        .border(
                            width = if (isSelected) 1.dp else 0.dp,
                            color = if (isSelected) GlassAmberBorder else Color.Transparent,
                            shape = CircleShape,
                        )
                        .clickable {
                            fireTickHaptic(isDetent = true)
                            val targetCam = item.targetCameraId(currentCameraId)
                            if (targetCam != null && targetCam != currentCameraId && isSelected && item.hasVariantBadge) {
                                onLensSwitch(targetCam)
                            } else {
                                onZoomStopClick(item.zoomRatio)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isSelected) "${labelText}×" else labelText,
                        color = if (isSelected) GlassAmber else Color(0xFFD4D4D8),
                        fontSize = if (isSelected) 10.sp else 9.5.sp,
                        fontFamily = XProMono,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun GlassProParameterDeck(
    state: CameraState,
    selectedParameter: CameraParameter?,
    onParameterClick: (CameraParameter) -> Unit,
    onWhiteBalanceLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val evStep = state.getExposureCompensationStep()
    val evVal = state.exposureCompensation * evStep
    val evRange = state.getExposureCompensationRange()
    val evMin = evRange.lower * evStep
    val evMax = (evRange.upper * evStep).coerceAtLeast(evMin + 0.1f)
    val evProgress = ((evVal - evMin) / (evMax - evMin)).coerceIn(0f, 1f)

    val isoText = if (state.isIsoAuto) "AUTO" else state.iso.toString()
    val isoRange = state.getIsoRange()
    val isoProgress = if (state.isIsoAuto) 0.25f else {
        (log2(state.iso.coerceAtLeast(50).toFloat()) - log2(isoRange.lower.coerceAtLeast(50).toFloat())) /
            (log2(isoRange.upper.coerceAtLeast(100).toFloat()) - log2(isoRange.lower.coerceAtLeast(50).toFloat())).coerceAtLeast(0.1f)
    }.coerceIn(0f, 1f)

    val shutterText = formatShutterNs(state.shutterSpeed)
    val shutterProgress = run {
        val ns = state.shutterSpeed.coerceIn(125_000L, 1_000_000_000L).toFloat()
        val lo = log2(125_000f)
        val hi = log2(1_000_000_000f)
        ((log2(ns) - lo) / (hi - lo)).coerceIn(0f, 1f)
    }

    val isWbAuto = state.awbMode == CameraMetadata.CONTROL_AWB_MODE_AUTO
    val wbTemp = if (isWbAuto) (state.actualAwbTemperature ?: 5600) else state.awbTemperature
    val wbText = "${wbTemp}K"
    val wbProgress = ((wbTemp - state.awbTemperatureMin).toFloat() /
        (state.awbTemperatureMax - state.awbTemperatureMin).coerceAtLeast(100).toFloat()).coerceIn(0f, 1f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(62.dp)
            .frostedGlassSurface(RoundedCornerShape(16.dp), deep = true),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassProCell(
            label = "ISO",
            value = isoText,
            progress = isoProgress,
            selected = selectedParameter == CameraParameter.ISO,
            onClick = { onParameterClick(CameraParameter.ISO) },
            modifier = Modifier.weight(1f),
        )
        GlassVerticalDivider()
        GlassProCell(
            label = "S",
            value = shutterText,
            progress = shutterProgress,
            selected = selectedParameter == CameraParameter.SHUTTER_SPEED,
            onClick = { onParameterClick(CameraParameter.SHUTTER_SPEED) },
            modifier = Modifier.weight(1f),
        )
        GlassVerticalDivider()
        GlassProCell(
            label = "WB",
            value = wbText,
            progress = wbProgress,
            selected = selectedParameter == CameraParameter.WHITE_BALANCE,
            onClick = { onParameterClick(CameraParameter.WHITE_BALANCE) },
            onLongClick = onWhiteBalanceLongClick,
            modifier = Modifier.weight(1f),
        )
        GlassVerticalDivider()
        GlassProCell(
            label = "EV",
            value = String.format("%+.1f", evVal).replace("+0.0", "0.0").replace("-0.0", "0.0"),
            progress = evProgress,
            selected = selectedParameter == CameraParameter.EXPOSURE_COMPENSATION,
            onClick = { onParameterClick(CameraParameter.EXPOSURE_COMPENSATION) },
            modifier = Modifier.weight(1f),
        )
        GlassVerticalDivider()
        Box(
            modifier = Modifier
                .width(52.dp)
                .fillMaxHeight()
                .clickable { onParameterClick(CameraParameter.FOCUS) },
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = AppIcons.OpenInFull,
                    contentDescription = "Manual Focus",
                    tint = if (selectedParameter == CameraParameter.FOCUS || !state.isAutoFocus) GlassAmber else Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (state.isAutoFocus) "AF" else "MF",
                    color = if (!state.isAutoFocus) GlassAmber else Color.White.copy(alpha = 0.72f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun GlassVerticalDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(38.dp)
            .background(Color.White.copy(alpha = 0.12f)),
    )
}

@Composable
private fun GlassProCell(
    label: String,
    value: String,
    progress: Float,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val currentOnClick = rememberUpdatedState(onClick)
    val currentOnLongClick = rememberUpdatedState(onLongClick)
    Column(
        modifier = modifier
            .fillMaxHeight()
            .padding(3.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) GlassAmberSoft else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (selected) GlassAmberBorder else Color.Transparent,
                shape = RoundedCornerShape(12.dp),
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { currentOnClick.value() },
                    onLongPress = { currentOnLongClick.value?.invoke() },
                )
            }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            color = if (selected) GlassAmber else Color(0xFF71717A),
            fontSize = 9.sp,
            fontFamily = XProMono,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.1.sp,
        )
        Text(
            text = value,
            color = if (selected) GlassAmber else Color(0xFFF4F4F5),
            fontSize = 11.5.sp,
            fontFamily = XProMono,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        // Mini slider indicator track matching Screenshot 4
        val trackAccent = LocalXProAccent.current
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp)
                .height(6.dp),
        ) {
            val cy = size.height / 2f
            drawLine(
                color = Color.White.copy(alpha = 0.22f),
                start = Offset(0f, cy),
                end = Offset(size.width, cy),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            val thumbX = (progress.coerceIn(0f, 1f) * size.width)
            drawLine(
                color = if (selected) trackAccent else Color.White.copy(alpha = 0.85f),
                start = Offset(0f, cy),
                end = Offset(thumbX, cy),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = if (selected) trackAccent else Color.White,
                radius = 2.6.dp.toPx(),
                center = Offset(thumbX, cy),
            )
        }
    }
}

private fun formatShutterNs(ns: Long): String {
    if (ns <= 0L) return "AUTO"
    val sec = ns / 1_000_000_000.0
    return if (sec >= 0.5) {
        String.format("%.1fs", sec).replace(".0s", "s")
    } else {
        val denom = (1.0 / sec).roundToInt().coerceAtLeast(1)
        "1/$denom"
    }
}

@Composable
internal fun GlassModeStrip(
    activeTab: GlassCameraTab,
    enabled: Boolean,
    onSelectTab: (GlassCameraTab) -> Unit,
    modifier: Modifier = Modifier,
    modesOpen: Boolean = false,
    proLabOpen: Boolean = false,
    onModesClick: () -> Unit = {},
    onProLabClick: () -> Unit = {},
) {
    val haptic = LocalHapticFeedback.current
    val scrollState = rememberScrollState()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassCameraTab.entries.forEach { tab ->
            val selected = tab == activeTab
            val textColor by animateColorAsState(
                targetValue = if (selected) GlassAmber else Color(0xFF71717A),
                animationSpec = tween(160),
                label = "glassModeText",
            )
            val dotSize by animateDpAsState(
                targetValue = if (selected) 4.dp else 0.dp,
                animationSpec = tween(180),
                label = "glassModeDot",
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(
                        enabled = enabled,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        if (tab != activeTab) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectTab(tab)
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = tab.label.uppercase(Locale.US),
                    color = textColor,
                    fontSize = 11.sp,
                    fontFamily = XProMono,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    letterSpacing = 1.6.sp,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .size(dotSize)
                        .clip(CircleShape)
                        .background(if (selected) GlassAmber else Color.Transparent),
                )
            }
        }

        Spacer(modifier = Modifier.width(4.dp))
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(16.dp)
                .background(Color.White.copy(alpha = 0.22f)),
        )
        Spacer(modifier = Modifier.width(6.dp))

        // Sleek frosted-glass shortcut pills for Scene Modes & Pro Lab
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (modesOpen) GlassAmber.copy(alpha = 0.22f) else GlassPillFill)
                .border(
                    width = 1.dp,
                    color = if (modesOpen) GlassAmber else GlassHairline,
                    shape = RoundedCornerShape(50),
                )
                .clickable(
                    enabled = enabled,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onModesClick()
                }
                .padding(horizontal = 12.dp, vertical = 5.dp),
        ) {
            Text(
                text = "Modes",
                color = if (modesOpen) GlassAmber else Color.White.copy(alpha = 0.92f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp,
            )
        }

        Spacer(modifier = Modifier.width(4.dp))

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (proLabOpen) Color(0x44FF4D36) else GlassPillFill)
                .border(
                    width = 1.dp,
                    color = if (proLabOpen) Color(0xFFFF4D36) else GlassHairline,
                    shape = RoundedCornerShape(50),
                )
                .clickable(
                    enabled = enabled,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onProLabClick()
                }
                .padding(horizontal = 12.dp, vertical = 5.dp),
        ) {
            Text(
                text = "Pro Lab",
                color = if (proLabOpen) Color(0xFFFF7A66) else Color.White.copy(alpha = 0.92f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp,
            )
        }
    }
}

@Composable
internal fun GlassShutterDock(
    activeTab: GlassCameraTab,
    state: CameraState,
    viewModel: CameraViewModel,
    galleryViewModel: GalleryViewModel?,
    latestPhoto: MediaData?,
    canSwitchCamera: Boolean,
    isFilterPanelOpen: Boolean,
    hasActiveLook: Boolean,
    allowLongPressBurst: Boolean,
    onCaptureTap: () -> Unit,
    onGalleryClick: () -> Unit,
    onFilterClick: () -> Unit,
    onSwitchCamera: () -> Unit,
    onGalleryThumbnailBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val captureProcessingState by viewModel.captureProcessingState.collectAsState()
    val capturedThumbnail by viewModel.capturedThumbnail.collectAsState()
    val isRecording = state.videoRecordingState.isRecording
    val isVideo = activeTab == GlassCameraTab.VIDEO || state.captureMode == CaptureMode.VIDEO

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 26.dp, vertical = 6.dp),
    ) {
        // Left: Framed Rounded-Square Gallery Thumbnail (+ Pause button during video recording)
        Row(
            modifier = Modifier.align(Alignment.CenterStart),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(GlassDeepFill)
                    .border(1.5.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .onGloballyPositioned { onGalleryThumbnailBoundsChanged(it.boundsInRoot()) }
                    .autoRotate(),
            ) {
                M3GalleryButton(
                    latestPhoto = latestPhoto,
                    viewModel = galleryViewModel,
                    capturedThumbnail = capturedThumbnail,
                    pendingCount = if (
                        capturedThumbnail == null ||
                        capturedThumbnail?.bitmap != null ||
                        capturedThumbnail?.finalThumbnailLoaded == true
                    ) {
                        captureProcessingState.pendingCount
                    } else {
                        0
                    },
                    onCapturedThumbnailLoaded = viewModel::acknowledgeCapturedThumbnail,
                    onClick = onGalleryClick,
                    size = 50.dp,
                )
            }

            if (isRecording) {
                GlassCircleIconButton(
                    onClick = {
                        if (state.videoRecordingState.isPaused) viewModel.resumeVideoRecording()
                        else viewModel.pauseVideoRecording()
                    },
                    size = 42.dp,
                    modifier = Modifier.autoRotate(),
                ) {
                    Icon(
                        imageVector = if (state.videoRecordingState.isPaused) Icons.Default.PlayArrow else AppIcons.Pause,
                        contentDescription = "Pause/Resume",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Center: Iconic Hollow White Ring Shutter Button
        GlassHollowRingShutter(
            activeTab = activeTab,
            isVideo = isVideo,
            isRecording = isRecording,
            isCapturing = state.isCapturing,
            photoCaptureProgress = state.photoCaptureProgress,
            allowLongPress = allowLongPressBurst && !isVideo,
            onTap = onCaptureTap,
            onLongPressStart = viewModel::startContinuousCapture,
            onLongPressEnd = viewModel::stopContinuousCapture,
            modifier = Modifier.align(Alignment.Center),
        )

        // Right: Looks / LUT Filter + Flip Camera buttons
        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isRecording) {
                GlassCircleIconButton(
                    onClick = { viewModel.captureVideoFrame() },
                    size = 42.dp,
                    modifier = Modifier.autoRotate(),
                ) {
                    Icon(
                        imageVector = AppIcons.CameraAlt,
                        contentDescription = "Video Snapshot",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp),
                    )
                }
            } else {
                GlassCircleIconButton(
                    onClick = onFilterClick,
                    highlighted = isFilterPanelOpen || hasActiveLook,
                    size = 42.dp,
                    modifier = Modifier.autoRotate(),
                ) {
                    Icon(
                        imageVector = AppIcons.ColorFilters,
                        contentDescription = "Filters & Looks",
                        tint = if (isFilterPanelOpen || hasActiveLook) GlassAmber else Color.White,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            GlassCircleIconButton(
                onClick = { if (canSwitchCamera) onSwitchCamera() },
                size = 48.dp,
                modifier = Modifier.autoRotate(),
            ) {
                Icon(
                    imageVector = AppIcons.Cameraswitch,
                    contentDescription = "Switch Camera",
                    tint = if (canSwitchCamera) Color.White else Color.White.copy(alpha = 0.38f),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun GlassHollowRingShutter(
    activeTab: GlassCameraTab,
    isVideo: Boolean,
    isRecording: Boolean,
    isCapturing: Boolean,
    photoCaptureProgress: PhotoCaptureProgress?,
    allowLongPress: Boolean,
    onTap: () -> Unit,
    onLongPressStart: () -> Unit,
    onLongPressEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    var isPressed by remember { mutableStateOf(false) }
    val currentAllowLongPress by rememberUpdatedState(allowLongPress)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnLongPressStart by rememberUpdatedState(onLongPressStart)
    val currentOnLongPressEnd by rememberUpdatedState(onLongPressEnd)

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.91f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "glassShutterScale",
    )

    val captureProgress = rememberPhotoCaptureProgress(
        photoCaptureProgress.takeIf { isCapturing && !isVideo }
    )
    val infiniteTransition = rememberInfiniteTransition(label = "glassCaptureSpin")
    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "glassSpinAngle",
    )

    Box(
        modifier = modifier
            .size(78.dp)
            .scale(pressScale)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        var longPressStarted = false
                        try {
                            if (currentAllowLongPress) {
                                val releasedInTime = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                    tryAwaitRelease()
                                }
                                if (releasedInTime == null) {
                                    longPressStarted = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    currentOnLongPressStart()
                                    tryAwaitRelease()
                                } else if (releasedInTime) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    currentOnTap()
                                }
                            } else {
                                val released = tryAwaitRelease()
                                if (released) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    currentOnTap()
                                }
                            }
                        } finally {
                            isPressed = false
                            if (longPressStarted) {
                                currentOnLongPressEnd()
                            }
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val shutterAccent = LocalXProAccent.current
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)

            // 1. Machined concentric brushed metallic outer ring (scam.html .shutter-outer)
            drawCircle(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.30f),
                        Color(0xFF787882).copy(alpha = 0.14f),
                        Color.White.copy(alpha = 0.38f),
                        Color(0xFF5A5A64).copy(alpha = 0.16f),
                        Color.White.copy(alpha = 0.30f),
                    ),
                    center = center,
                ),
                radius = radius,
                center = center,
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.18f),
                radius = radius - 0.5.dp.toPx(),
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )

            // 2. Dark recessed bezel spacer (.shutter-bezel)
            val bezelRadius = radius - 4.dp.toPx()
            drawCircle(
                color = Color(0xFF08080A),
                radius = bezelRadius,
                center = center,
            )

            // 3. Machined radial-gradient inner cap (.shutter-inner)
            val innerRadius = bezelRadius - 3.dp.toPx()
            if (isVideo) {
                drawCircle(
                    color = GlassRecordRed.copy(alpha = 0.18f),
                    radius = innerRadius,
                    center = center,
                )
                if (isRecording) {
                    val stopSize = 24.dp.toPx()
                    drawRoundRect(
                        color = GlassRecordRed,
                        topLeft = Offset(center.x - stopSize / 2f, center.y - stopSize / 2f),
                        size = Size(stopSize, stopSize),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    )
                } else {
                    drawCircle(
                        color = GlassRecordRed,
                        radius = 23.dp.toPx(),
                        center = center,
                    )
                }
            } else {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White, Color(0xFFE4E4E7), Color(0xFF9CA3AF)),
                        center = Offset(center.x - innerRadius * 0.25f, center.y - innerRadius * 0.28f),
                        radius = innerRadius * 1.45f,
                    ),
                    radius = innerRadius,
                    center = center,
                )
                if (activeTab == GlassCameraTab.NIGHT) {
                    val moonR = 10.dp.toPx()
                    val moonPath = Path().apply {
                        addOval(
                            androidx.compose.ui.geometry.Rect(
                                center.x - moonR,
                                center.y - moonR,
                                center.x + moonR,
                                center.y + moonR,
                            )
                        )
                    }
                    val cutPath = Path().apply {
                        addOval(
                            androidx.compose.ui.geometry.Rect(
                                center.x - moonR * 0.35f,
                                center.y - moonR * 1.15f,
                                center.x + moonR * 1.55f,
                                center.y + moonR * 0.75f,
                            )
                        )
                    }
                    val crescent = Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, moonPath, cutPath)
                    drawPath(path = crescent, color = shutterAccent)
                } else {
                    // 4. Signature glowing dynamic-accent MSS 2 center dot (.shutter-dot)
                    drawCircle(
                        color = shutterAccent.copy(alpha = 0.35f),
                        radius = 9.dp.toPx(),
                        center = center,
                    )
                    drawCircle(
                        color = shutterAccent,
                        radius = 5.5.dp.toPx(),
                        center = center,
                    )
                }
            }

            // Capture progress arc when Night / Multi-frame RAW is capturing
            if (isCapturing && !isVideo) {
                val strokePx = 3.5.dp.toPx()
                val frac = captureProgress.value
                val hasDeterminate = photoCaptureProgress != null && frac > 0f
                val startDeg = if (hasDeterminate) -90f else spinAngle
                val sweepDeg = if (hasDeterminate) 360f * frac.coerceIn(0.05f, 1f) else 100f
                drawArc(
                    color = shutterAccent,
                    startAngle = startDeg,
                    sweepAngle = sweepDeg,
                    useCenter = false,
                    topLeft = Offset(strokePx / 2f, strokePx / 2f),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
    }
}

private fun glassEngineShortName(engine: RawRenderingEngine): String = when (engine) {
    RawRenderingEngine.Standard -> "STD"
    RawRenderingEngine.Hncs -> "HNCS"
    RawRenderingEngine.Lumix -> "LUMIX"
    RawRenderingEngine.Canon -> "CANON"
    RawRenderingEngine.Leica -> "LEICA"
    RawRenderingEngine.OppoMaster -> "OPPO"
    RawRenderingEngine.AgX -> "AgX"
    RawRenderingEngine.Fotufilm -> "FOTU"
    RawRenderingEngine.Spektrafilm -> "SPEKTRA"
    RawRenderingEngine.DarktableSigmoid -> "SIGMOID"
    RawRenderingEngine.DarktableFilmic -> "FILMIC"
    RawRenderingEngine.NeutralTone -> "NEUTRAL"
    RawRenderingEngine.SoftPortrait -> "PORTRAIT"
    RawRenderingEngine.SilverMonochrome -> "SILVER"
    RawRenderingEngine.SonyInspiredNatural -> "SONY"
    RawRenderingEngine.OpenDRT -> "OpenDRT"
    RawRenderingEngine.ApplePhotonic -> "APPLE"
    RawRenderingEngine.OppoLumoHasselblad -> "LUMO×H"
    RawRenderingEngine.GalaxyS26 -> "S26"
    RawRenderingEngine.SamsungIvory -> "IVORY"
    RawRenderingEngine.GooglePixelHdr -> "PIXEL"
    RawRenderingEngine.NikonRichPortrait -> "NIKON"
    RawRenderingEngine.XiaomiLeicaAuth -> "XIAOMI"
    RawRenderingEngine.SonySCinetone -> "SCINE"
    RawRenderingEngine.FujifilmClassicChrome -> "FUJI CC"
    RawRenderingEngine.FujifilmClassicNeg -> "FUJI NC"
    RawRenderingEngine.FujifilmEterna -> "ETERNA"
    RawRenderingEngine.RicohPositiveFilm -> "GR POS"
    RawRenderingEngine.ArriReveal -> "ARRI"
    RawRenderingEngine.Kodak2383 -> "2383"
    RawRenderingEngine.RedIpp2 -> "RED"
    RawRenderingEngine.VivoX500ProMax -> "VIVO X500"
    RawRenderingEngine.VivoX500Natural -> "VIVO NAT"
    RawRenderingEngine.Aces2 -> "ACES2"
    RawRenderingEngine.Jp2499 -> "JP2499"
}
