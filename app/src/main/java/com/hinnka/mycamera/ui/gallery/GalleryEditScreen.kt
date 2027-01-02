package com.hinnka.mycamera.ui.gallery

import com.hinnka.mycamera.lut.ColorMatchReferenceStore
import com.hinnka.mycamera.lut.LivePreviewGeometry
import com.hinnka.mycamera.lut.PhotoColorMatch
import android.net.Uri
import androidx.activity.result.PickVisualMediaRequest
import com.hinnka.mycamera.ml.ColorFmModelManager
import com.hinnka.mycamera.ui.prefs.preferenceValue
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.view.TextureView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.zIndex
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.request.ImageRequest
import com.hinnka.mycamera.ui.theme.PremiumGold
import com.hinnka.mycamera.ui.theme.OnAccentColor
import com.hinnka.mycamera.R
import me.saket.telephoto.zoomable.coil.ZoomableAsyncImage
import me.saket.telephoto.zoomable.rememberZoomableImageState
import me.saket.telephoto.zoomable.rememberZoomableState
import com.hinnka.mycamera.gallery.MediaData
import com.hinnka.mycamera.gallery.GalleryManager
import com.hinnka.mycamera.gallery.PostEditGeometry
import com.hinnka.mycamera.model.ColorRecipeParams
import com.hinnka.mycamera.model.RecipeParam
import com.hinnka.mycamera.model.toEffectParams
import com.hinnka.mycamera.ml.DepthModel
import com.hinnka.mycamera.ml.DepthModelDownloadState
import com.hinnka.mycamera.ml.DepthModelManager
import com.hinnka.mycamera.ml.HfModelSource
import com.hinnka.mycamera.ml.AiDenoiseModelManager
import com.hinnka.mycamera.ml.HfModelState
import com.hinnka.mycamera.raw.DcpRole
import com.hinnka.mycamera.raw.RawMgcTuningSnr
import com.hinnka.mycamera.data.LumaDenoiseScope
import com.hinnka.mycamera.data.RawLumaDenoiseCurve
import com.hinnka.mycamera.data.RawTuningConfiguration
import com.hinnka.mycamera.data.RawTuningImagingCodec
import com.hinnka.mycamera.ui.components.LumaDenoiseCurveDetailEditor
import com.hinnka.mycamera.raw.SpectralFilmSelection
import com.hinnka.mycamera.raw.DngEmbeddedProfile
import com.hinnka.mycamera.processor.DenoiseStrength
import com.hinnka.mycamera.processor.BokehStyle
import com.hinnka.mycamera.ui.camera.LutEditBottomSheet
import com.hinnka.mycamera.ui.camera.LutEditorTarget
import com.hinnka.mycamera.ui.components.*
import com.hinnka.mycamera.ui.components.RawEditPanel
import com.hinnka.mycamera.ui.components.RawBaselineColorCorrectionBottomSheet
import com.hinnka.mycamera.data.CameraUiStyle
import com.hinnka.mycamera.ui.theme.AccentColor
import com.hinnka.mycamera.ui.theme.LocalCameraUiStyle
import com.hinnka.mycamera.ui.theme.tabularNumerals
import com.hinnka.mycamera.utils.PLog
import com.hinnka.mycamera.viewmodel.CameraViewModel
import com.hinnka.mycamera.viewmodel.GalleryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import me.saket.telephoto.zoomable.ZoomSpec

import androidx.compose.ui.viewinterop.AndroidView
import android.view.LayoutInflater
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoFrameProcessor
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
import com.hinnka.mycamera.lut.VideoLutEffect
import com.hinnka.mycamera.lut.LutConfig
import com.hinnka.mycamera.video.VideoLogProfile
import com.hinnka.mycamera.ui.camera.autoRotate
import com.hinnka.mycamera.ui.components.RawEditPanelContentMode
import me.saket.telephoto.zoomable.DoubleClickToZoomListener
import me.saket.telephoto.zoomable.ZoomableContentTransformation
import me.saket.telephoto.zoomable.ZoomableState
import com.hinnka.mycamera.ui.icons.AppIcons
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sign
import androidx.compose.ui.input.pointer.util.VelocityTracker

private const val EDIT_TAB_LUT = 0
private const val EDIT_TAB_FRAME = 1
private const val EDIT_TAB_ADJUSTMENTS = 2
private const val EDIT_TAB_DETAIL = 3
private const val EDIT_TAB_RAW = 4
private const val EDIT_TAB_CROP = 5
private const val EDIT_TAB_AI = 6
private const val DEFAULT_COMPUTATIONAL_APERTURE = 1.4f
private const val EDIT_PREVIEW_MIN_ZOOM = 0.25f
private const val EDIT_PREVIEW_DOUBLE_TAP_ZOOM = 3f
private val EditPanelMaxHeight = 544.dp
private val EditPanelCornerRadius = 24.dp
private val EditPanelShape = RoundedCornerShape(topStart = EditPanelCornerRadius, topEnd = EditPanelCornerRadius)
private val EditPanelGlassStyle = LiquidGlassStyle(
    blurRadius = 24.dp,
    refractionAmount = 0.dp,
    saturation = 1f,
    tint = AppPanelMaterial.Tint.copy(alpha = 0.15f),
    highlightAlpha = 0f,
    fallbackColor = AppPanelMaterial.Tint.copy(alpha = 0.55f),
)

private data class EmbeddedDngProfileUiState(
    val options: List<RawEmbeddedDngProfileOption> = emptyList(),
    val defaultProfileId: String? = null,
)

private data class PendingDepthModelDownload(
    val photoId: String,
    val sourcePhotoId: String,
    val model: DepthModel,
    val apertureToEnable: Float?,
)

private data class LiveGpuRenderState(
    val lutId: String?,
    val recipe: ColorRecipeParams,
    val baselineLutId: String?,
    val baselineRecipe: ColorRecipeParams?,
    val rotationDegrees: Int,
    val straightenDegrees: Float,
    val mirrorHorizontal: Boolean,
    val cropRect: android.graphics.RectF?,
    val showOrigin: Boolean,
    val viewportBounds: androidx.compose.ui.geometry.Rect?,
)

private data class PreviewRenderSignature(
    val photoId: String,
    val refreshKey: Long,
    val editLutId: String?,
    val recipeParams: ColorRecipeParams,
    val editFrameId: String?,
    val editFrameCustomProperties: Map<String, String>,
    val editSharpening: Float,
    val editNoiseReduction: Float,
    val editChromaNoiseReduction: Float,
    val editRawExposureCompensation: Float,
    val editRawHighlightsAdjustment: Float,
    val editRawShadowsAdjustment: Float,
    val editRawBlackPointCorrection: Float,
    val editRawWhitePointCorrection: Float,
    val editRawLensShadingCorrectionEnabled: Boolean,
    val editRawDROMode: String,
    val editRawBlackLevelMode: String,
    val editRawCustomBlackLevel: Float,
    val editRawWhiteLevelMode: String,
    val editRawCustomWhiteLevel: Float,
    val editRawCfaCorrectionMode: String,
    val editRawDcpId: String?,
    val editRawCalibrationDcpId: String?,
    val editRawEmbeddedDngProfileId: String?,
    val editRawHncsProfileId: String?,
    val editRawHncsRenderIntent: String,
    val editRawHncsFilmCurveMode: String,
    val editRawRenderingEngine: String,
    val editRawBaselineLutId: String?,
    val editRawBaselineRecipeParams: ColorRecipeParams?,
    val editComputationalAperture: Float?,
    val editBokehStyle: BokehStyle,
    val editDepthModel: DepthModel?,
    val editFocusX: Float?,
    val editFocusY: Float?,
    val editRotationDegrees: Int,
    val editStraightenDegrees: Float,
    val editMirrorHorizontal: Boolean,
    val showOrigin: Boolean,
    val editTab: Int,
)

/**
 * 照片编辑界面
 */
@SuppressLint("LocalContextGetResourceValueCall")
@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalLayoutApi::class,
    FlowPreview::class
)
@Composable
fun GalleryEditScreen(
    viewModel: GalleryViewModel,
    cameraViewModel: CameraViewModel,
    onBack: () -> Unit,
    onOpenFrameEditor: (String) -> Unit,
    onFilterManagementClick: (String?) -> Unit,
    onCreatePresetClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isPurchased by viewModel.isPurchased.collectAsState()
    val isM3 = LocalCameraUiStyle.current == CameraUiStyle.MATERIAL3
    val colorScheme = MaterialTheme.colorScheme
    val editDepthModel by viewModel.editDepthModel.collectAsState()
    val depthModelState by remember(context.applicationContext, editDepthModel) {
        DepthModelManager.observe(context, editDepthModel)
    }.collectAsState()
    val isDepthModelInstalled = depthModelState is DepthModelDownloadState.Ready
    val isSelectedImportedModelUnavailable = editDepthModel is DepthModel.Imported && !isDepthModelInstalled
    val canSetPreviewFocus by rememberUpdatedState(!isSelectedImportedModelUnavailable && editDepthModel != DepthModel.PORTRAIT_MATTE)
    val importedDepthModels by remember(context.applicationContext) {
        DepthModelManager.observeImported(context)
    }.collectAsState()
    val colorFmModelState by remember(context.applicationContext) {
        ColorFmModelManager.observe(context)
    }.collectAsState()
    val isAiColorMatching by viewModel.isAiColorMatching.collectAsState()
    var pendingColorMatchReference by remember { mutableStateOf<ColorMatchReferenceStore.Source?>(null) }
    var colorMatchReferenceToDelete by remember { mutableStateOf<ColorMatchReferenceStore.Reference?>(null) }
    val colorMatchReferences by ColorMatchReferenceStore.references.collectAsState()
    LaunchedEffect(Unit) { ColorMatchReferenceStore.load(context.applicationContext) }
    val colorMatchReferenceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && viewModel.requireEditPurchase()) {
            pendingColorMatchReference = ColorMatchReferenceStore.Source.NewImage(uri)
        }
    }

    val userPreferencesRepository = remember {
        com.hinnka.mycamera.data.ContentRepository.getInstance(context).userPreferencesRepository
    }
    val userPreferences by userPreferencesRepository.userPreferences.collectAsState(
        initial = com.hinnka.mycamera.data.UserPreferences()
    )
    val currentPhotos by viewModel.currentPhotos.collectAsState()
    val currentPhoto = currentPhotos.getOrNull(viewModel.currentPhotoIndex)
    val editSourcePhoto = currentPhoto?.relatedPhoto ?: currentPhoto
    val hasPortraitMatteSource = editDepthModel == DepthModel.PORTRAIT_MATTE ||
        editSourcePhoto?.metadata?.bokehDepthModel == DepthModel.PORTRAIT_MATTE
    val availableDepthModels = remember(hasPortraitMatteSource, importedDepthModels) {
        buildList {
            if (hasPortraitMatteSource) add(DepthModel.PORTRAIT_MATTE)
            addAll(DepthModel.builtIns.filter(DepthModelManager::isDownloadAvailable))
            addAll(importedDepthModels)
        }
    }
    var pendingDepthModel by remember(currentPhoto?.id, editSourcePhoto?.id) {
        mutableStateOf<PendingDepthModelDownload?>(null)
    }
    var depthModelToDelete by remember { mutableStateOf<DepthModel.Imported?>(null) }
    var deletingDepthModel by remember { mutableStateOf(false) }
    var depthImportPhotoId by rememberSaveable { mutableStateOf<String?>(null) }
    var depthImportSourceId by rememberSaveable { mutableStateOf<String?>(null) }
    var depthModelImportUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val depthModelImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        depthModelImportUri = uri.takeIf {
            currentPhoto?.id == depthImportPhotoId &&
                editSourcePhoto?.id == depthImportSourceId &&
                isPurchased
        }
    }
    fun applyDepthModel(model: DepthModel, apertureToEnable: Float?) {
        viewModel.setDepthModel(model) {
            Toast.makeText(context, R.string.refresh_failed, Toast.LENGTH_SHORT).show()
        }
        apertureToEnable?.let(viewModel::setComputationalAperture)
    }
    fun requestDepthModel(model: DepthModel, apertureToEnable: Float? = null) {
        val photo = currentPhoto ?: return
        val source = editSourcePhoto ?: return
        if (!viewModel.requireEditPurchase()) return
        if (DepthModelManager.isInstalled(context, model)) {
            pendingDepthModel = null
            applyDepthModel(model, apertureToEnable)
        } else if (DepthModelManager.isDownloadAvailable(model)) {
            pendingDepthModel = PendingDepthModelDownload(photo.id, source.id, model, apertureToEnable)
        } else {
            Toast.makeText(context, R.string.depth_model_unavailable, Toast.LENGTH_SHORT).show()
        }
    }
    val editLook by viewModel.editLook.collectAsState()
    val editLutId = editLook.lutId
    val effectiveRecipe = editLook.recipe
    val activeColorMatchReferenceId by produceState<String?>(null, editLutId) {
        value = viewModel.aiColorMatchReferenceId(editLutId)
    }
    val availableLuts = viewModel.selectableEditLuts
    val videoSourceProfile = viewModel.editVideoSourceProfile
    val lutSwipeState = rememberLutSwipeState()
    val density = LocalDensity.current
    val showPaymentDialog = viewModel.showPaymentDialog
    val categoryOrder by preferenceValue { it.categoryOrder }
    val hasCopiedEditSettings by viewModel.hasCopiedEditSettings.collectAsState()

    var isSaving by remember { mutableStateOf(false) }
    var isLoadingPreview by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    val defaultPresetName = stringResource(R.string.preset_new_preset_default)
    var showImageHistogram by remember { mutableStateOf(false) }
    val frameScrollState = rememberLazyListState()
    var showBaselineLutEditSheet by remember { mutableStateOf(false) }
    var baselineLutEditId by remember { mutableStateOf<String?>(null) }
    var showRawBaselineLutSelectorSheet by remember { mutableStateOf(false) }
    val syncAdjustmentsToLut = viewModel.editSyncAdjustmentsToLut

    // 预览 Bitmap 状态
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showAiRestoreCatalog by remember { mutableStateOf(false) }
    var showEditVersionsDialog by remember { mutableStateOf(false) }
    var showLocalMasksDialog by remember { mutableStateOf(false) }
    var isRunningAiRestore by remember(editSourcePhoto?.id) { mutableStateOf(false) }
    var runningAiLabel by remember(editSourcePhoto?.id) { mutableStateOf<String?>(null) }
    var pendingAiBitmap by remember(editSourcePhoto?.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var originalBeforeAiBitmap by remember(editSourcePhoto?.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var showingBeforeAi by remember(editSourcePhoto?.id) { mutableStateOf(false) }
    var pendingAiTag by remember(editSourcePhoto?.id) { mutableStateOf<String?>(null) }
    var showAiSplitSlider by remember(editSourcePhoto?.id) { mutableStateOf(false) }
    var showAiBrushEraser by remember(editSourcePhoto?.id) { mutableStateOf(false) }
    var showProColorGradingSheet by remember(editSourcePhoto?.id) { mutableStateOf(false) }
    val appliedAiSteps = remember(editSourcePhoto?.id) { androidx.compose.runtime.mutableStateListOf<String>() }
    val aiUndoStack = remember(editSourcePhoto?.id) { androidx.compose.runtime.mutableStateListOf<Pair<android.graphics.Bitmap, String>>() }

    LaunchedEffect(editSourcePhoto?.id) {
        val id = editSourcePhoto?.id ?: return@LaunchedEffect
        val savedSteps = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.hinnka.mycamera.gallery.GalleryAiEditStore.loadAppliedSteps(context, id)
        }
        if (savedSteps.isNotEmpty() && appliedAiSteps.isEmpty()) {
            appliedAiSteps.addAll(savedSteps)
        }
        val savedBmp = com.hinnka.mycamera.gallery.GalleryAiEditStore.loadEditedBitmap(context, id)
        if (savedBmp != null && pendingAiBitmap == null) {
            if (originalBeforeAiBitmap == null && previewBitmap != null) {
                originalBeforeAiBitmap = previewBitmap
            }
            pendingAiBitmap = savedBmp
            pendingAiTag = "ai_stack"
            previewBitmap = savedBmp
        }
    }

    BackHandler {
        when {
            showAiBrushEraser -> showAiBrushEraser = false
            showAiSplitSlider -> showAiSplitSlider = false
            else -> {
                pendingDepthModel = null
                viewModel.exitEditMode()
                onBack()
            }
        }
    }
    val aiRestoreScope = rememberCoroutineScope()
    var cropPreviewBitmap by remember(editSourcePhoto?.id) { mutableStateOf<Bitmap?>(null) }
    var thumbnailBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var imageHistogram by remember { mutableStateOf<ImageHistogram?>(null) }
    var isRecipeScrubbing by remember { mutableStateOf(false) }

    // 编辑页 GPU 实时直出预览状态
    var liveSurfaceTexture by remember { mutableStateOf<SurfaceTexture?>(null) }
    var liveSurfaceSize by remember { mutableStateOf(IntSize.Zero) }
    var liveSourceKey by remember(editSourcePhoto?.id) { mutableStateOf<String?>(null) }
    var hasRenderedLiveFrame by remember(editSourcePhoto?.id) { mutableStateOf(false) }
    var previewContentBounds by remember(editSourcePhoto?.id) {
        mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    }
    var settledFullSignature by remember(editSourcePhoto?.id) {
        mutableStateOf<PreviewRenderSignature?>(null)
    }

    // 边框编辑状态
    val editFrameId by viewModel.editFrameId.collectAsState()
    val availableFrames = viewModel.availableFrames
    var editFrameCustomProperties by remember { mutableStateOf(emptyMap<String, String>()) }

    val editSharpening by viewModel.editSharpening.collectAsState()
    val editNoiseReduction by viewModel.editNoiseReduction.collectAsState()
    val editChromaNoiseReduction by viewModel.editChromaNoiseReduction.collectAsState()
    val editRawImagingTuningJson by viewModel.editRawImagingTuningJson.collectAsState()
    val editRawExposureCompensation by viewModel.editRawExposureCompensation.collectAsState()
    val editRawHighlightsAdjustment by viewModel.editRawHighlightsAdjustment.collectAsState()
    val editRawShadowsAdjustment by viewModel.editRawShadowsAdjustment.collectAsState()
    val editRawBlackPointCorrection by viewModel.editRawBlackPointCorrection.collectAsState()
    val editRawWhitePointCorrection by viewModel.editRawWhitePointCorrection.collectAsState()
    val editRawLensShadingCorrectionEnabled by viewModel.editRawLensShadingCorrectionEnabled.collectAsState()
    val editRawDROMode by viewModel.editRawDROMode.collectAsState()
    val editRawBlackLevelMode by viewModel.editRawBlackLevelMode.collectAsState()
    val editRawCustomBlackLevel by viewModel.editRawCustomBlackLevel.collectAsState()
    val editRawWhiteLevelMode by viewModel.editRawWhiteLevelMode.collectAsState()
    val editRawCustomWhiteLevel by viewModel.editRawCustomWhiteLevel.collectAsState()
    val editRawCfaCorrectionMode by viewModel.editRawCfaCorrectionMode.collectAsState()
    val editRawDcpId by viewModel.editRawDcpId.collectAsState()
    val editRawCalibrationDcpId by viewModel.editRawCalibrationDcpId.collectAsState()
    val editRawEmbeddedDngProfileId by
        viewModel.editRawEmbeddedDngProfileId.collectAsState()
    val editRawHncsProfileId by viewModel.editRawHncsProfileId.collectAsState()
    val editRawHncsRenderIntent by viewModel.editRawHncsRenderIntent.collectAsState()
    val editRawHncsFilmCurveMode by viewModel.editRawHncsFilmCurveMode.collectAsState()
    val editRawBaselineLutId by viewModel.editRawBaselineLutId.collectAsState()
    val editRawBaselineRecipeParams by viewModel.editRawBaselineRecipeParams.collectAsState()
    val editRawColorEngine by viewModel.editRawRenderingEngine.collectAsState()
    val editRawToneMappingParameters by viewModel.editRawToneMappingParameters.collectAsState()
    val editRawSpectralFilmStock by viewModel.editRawSpectralFilmStock.collectAsState()
    val editRawSpectralFilmPrint by viewModel.editRawSpectralFilmPrint.collectAsState()
    val editRawFotufilmDocument by viewModel.editRawFotufilmDocument.collectAsState()
    val editRawSpectralFilmTuning by viewModel.editRawSpectralFilmTuning.collectAsState()
    val availableDcps = viewModel.availableDcps
    
    val editComputationalAperture by viewModel.editComputationalAperture.collectAsState()
    val editBokehStyle by viewModel.editBokehStyle.collectAsState()
    val isBokehProcessing by viewModel.isBokehProcessing.collectAsState()
    val isPhotonDenoising by viewModel.isPhotonDenoising.collectAsState()
    val editFocusX by viewModel.editFocusPointX.collectAsState()
    val editFocusY by viewModel.editFocusPointY.collectAsState()

    val editCropRect by viewModel.editCropRect.collectAsState()
    val editCropAspectOption by viewModel.editCropAspectOption.collectAsState()
    val editRotationDegrees by viewModel.editRotationDegrees.collectAsState()
    val editStraightenDegrees by viewModel.editStraightenDegrees.collectAsState()
    val editMirrorHorizontal by viewModel.editMirrorHorizontal.collectAsState()

    val editAiDenoiseEnabled by viewModel.editAiDenoiseEnabled.collectAsState()

    val isRaw = editSourcePhoto?.let { viewModel.isRaw(it.id) } ?: false
    val refreshKey = editSourcePhoto?.id?.let { viewModel.photoRefreshKeys[it] } ?: 0L
    val dngProfileStamp = remember(editSourcePhoto?.id, refreshKey, isRaw) {
        editSourcePhoto
            ?.takeIf { isRaw }
            ?.let { GalleryManager.getDngFile(context, it.id) }
            ?.takeIf { it.exists() }
            ?.let { it.lastModified() xor it.length() }
            ?: 0L
    }
    val embeddedProfileFallbackName = stringResource(
        R.string.settings_raw_profile_tone_map_embedded
    )
    var embeddedDngProfileUiState by remember(editSourcePhoto?.id, dngProfileStamp) {
        mutableStateOf(EmbeddedDngProfileUiState())
    }

    LaunchedEffect(
        editSourcePhoto?.id,
        dngProfileStamp,
        isRaw,
        editSourcePhoto?.metadata?.isImported,
        embeddedProfileFallbackName,
    ) {
        val photo = editSourcePhoto
        embeddedDngProfileUiState = if (photo != null && isRaw) {
            withContext(Dispatchers.IO) {
                val dngFile = GalleryManager.getDngFile(context, photo.id)
                val profiles = DngEmbeddedProfile.readAllFrom(dngFile)
                val isImported = (photo.metadata ?: GalleryManager.loadMetadata(context, photo.id))
                    ?.isImported == true
                val visibleProfiles = if (isImported) profiles else profiles.filterNot { it.isPhotonHdr }
                PLog.d(
                    "GalleryEditScreen",
                    "DNG embedded profiles: " + profiles.joinToString { profile ->
                        "${profile.id}:${profile.profileName}" +
                            "(pgtm=${profile.hasProfileGainTableMap},photon=${profile.isPhotonHdr})"
                    }
                )
                EmbeddedDngProfileUiState(
                    options = visibleProfiles.map { profile ->
                        RawEmbeddedDngProfileOption(
                            id = profile.id,
                            name = profile.profileName
                                .trim()
                                .takeUnless {
                                    it.isEmpty() || it.equals("Embedded", ignoreCase = true)
                                }
                                ?: embeddedProfileFallbackName,
                            hasProfileGainTableMap = profile.hasProfileGainTableMap,
                        )
                    },
                    defaultProfileId = visibleProfiles
                        .firstOrNull { it.id == DngEmbeddedProfile.PRIMARY_PROFILE_ID }
                        ?.id,
                )
            }
        } else {
            EmbeddedDngProfileUiState()
        }
    }
    val activeEmbeddedDngProfileId = editRawEmbeddedDngProfileId
        ?.takeIf { selectedId ->
            embeddedDngProfileUiState.options.any { it.id == selectedId }
        }
        ?: embeddedDngProfileUiState.defaultProfileId

    var showOrigin by remember { mutableStateOf(false) }

    // 编辑标签页状态
    var editTab by remember { mutableIntStateOf(EDIT_TAB_LUT) }
    var areEditControlsHidden by remember { mutableStateOf(false) }
    val previewZoom = remember { mutableFloatStateOf(1f) }
    val isZoomed by remember { derivedStateOf { previewZoom.floatValue > 1.01f } }
    val editTabsScrollState = rememberScrollState()
    val editPanelScrollState = rememberScrollState()
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var topBarHeightPx by remember { mutableIntStateOf(0) }
    var editPanelHeightPx by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val isBaselineLutEditSheetVisible = showBaselineLutEditSheet && baselineLutEditId != null
    val shouldShowEditPanel = !isBaselineLutEditSheetVisible &&
        !showRawBaselineLutSelectorSheet

    fun toggleEditControls() {
        areEditControlsHidden = !areEditControlsHidden
    }

    var previewRenderRequestId by remember { mutableLongStateOf(0L) }
    val shouldCalculateImageHistogram =
        (currentPhoto?.isVideo != true && showImageHistogram) ||
            editTab == EDIT_TAB_ADJUSTMENTS ||
            isBaselineLutEditSheetVisible

    fun currentPreviewSignature(fast: Boolean = false): PreviewRenderSignature? {
        val photo = editSourcePhoto ?: return null
        val rawDevelopIsBaked = isRaw
        val look = editLook
        return PreviewRenderSignature(
            photoId = photo.id,
            refreshKey = refreshKey,
            editLutId = look.lutId,
            recipeParams = look.recipe,
            editFrameId = editFrameId,
            editFrameCustomProperties = editFrameCustomProperties.toMap(),
            editSharpening = if (rawDevelopIsBaked) 0f else editSharpening,
            // 降噪烘焙在底图里（RAW 开发 / JPG 降噪基底），松手后通过 refreshKey 刷新。
            editNoiseReduction = 0f,
            editChromaNoiseReduction = 0f,
            editRawExposureCompensation = if (fast || rawDevelopIsBaked) 0f else editRawExposureCompensation,
            editRawHighlightsAdjustment = if (fast || rawDevelopIsBaked) 0f else editRawHighlightsAdjustment,
            editRawShadowsAdjustment = if (fast || rawDevelopIsBaked) 0f else editRawShadowsAdjustment,
            editRawBlackPointCorrection = if (fast || rawDevelopIsBaked) 0f else editRawBlackPointCorrection,
            editRawWhitePointCorrection = if (fast || rawDevelopIsBaked) 0f else editRawWhitePointCorrection,
            editRawLensShadingCorrectionEnabled = if (fast || rawDevelopIsBaked) false else editRawLensShadingCorrectionEnabled,
            editRawDROMode = if (fast || rawDevelopIsBaked) "" else editRawDROMode,
            editRawBlackLevelMode = if (fast || rawDevelopIsBaked) "" else editRawBlackLevelMode,
            editRawCustomBlackLevel = if (fast || rawDevelopIsBaked) 0f else editRawCustomBlackLevel,
            editRawWhiteLevelMode = if (fast || rawDevelopIsBaked) "" else editRawWhiteLevelMode,
            editRawCustomWhiteLevel = if (fast || rawDevelopIsBaked) 0f else editRawCustomWhiteLevel,
            editRawCfaCorrectionMode = if (fast || rawDevelopIsBaked) "" else editRawCfaCorrectionMode,
            editRawDcpId = if (fast || rawDevelopIsBaked) null else editRawDcpId,
            editRawCalibrationDcpId = if (fast || rawDevelopIsBaked) null else editRawCalibrationDcpId,
            editRawEmbeddedDngProfileId =
                if (fast || rawDevelopIsBaked) null else editRawEmbeddedDngProfileId,
            editRawHncsProfileId =
                if (fast || rawDevelopIsBaked) null else editRawHncsProfileId,
            editRawHncsRenderIntent =
                if (fast || rawDevelopIsBaked) "" else editRawHncsRenderIntent.assetValue,
            editRawHncsFilmCurveMode =
                if (fast || rawDevelopIsBaked) "" else editRawHncsFilmCurveMode.persistedValue,
            editRawRenderingEngine = if (fast || rawDevelopIsBaked) "" else editRawColorEngine.name,
            // RAW develop controls above are baked into original.jpg, while baseline color
            // correction is still applied by PhotoProcessor to that bitmap preview.
            editRawBaselineLutId = editRawBaselineLutId,
            editRawBaselineRecipeParams = editRawBaselineRecipeParams,
            editComputationalAperture = if (fast) 0f else editComputationalAperture,
            editBokehStyle = editBokehStyle,
            editDepthModel = editDepthModel.takeIf { !fast && !showOrigin && (editComputationalAperture ?: 0f) > 0f },
            editFocusX = editFocusX,
            editFocusY = editFocusY,
            editRotationDegrees = editRotationDegrees,
            // 裁剪页通过 Compose Canvas 实时校正，不触发防抖后的 Bitmap 重渲染。
            editStraightenDegrees = if (editTab == EDIT_TAB_CROP) 0f else editStraightenDegrees,
            editMirrorHorizontal = editMirrorHorizontal,
            showOrigin = showOrigin,
            editTab = editTab
        )
    }

    suspend fun renderPreview(
        photo: MediaData,
        maxEdge: Int,
        cancelStaleResult: Boolean
    ) {
        val requestId = ++previewRenderRequestId
        val renderRefreshKey = viewModel.photoRefreshKeys[photo.id]
        val renderOrigin = showOrigin
        val renderSignature = currentPreviewSignature()
        val renderDepthModel = viewModel.editDepthModel.value.takeIf {
            !renderOrigin && (viewModel.editComputationalAperture.value ?: 0f) > 0f
        }
        val isCropPreview = editTab == EDIT_TAB_CROP
        val bitmap = withContext(Dispatchers.IO) {
            viewModel.getPreviewBitmap(
                photo,
                useGlobalEdit = true,
                showOrigin = renderOrigin,
                ignoreCrop = isCropPreview,
                ignoreStraighten = isCropPreview,
                ignoreFrame = isCropPreview,
                maxEdge = maxEdge
            )
        }
        if (renderRefreshKey != viewModel.photoRefreshKeys[photo.id] || renderOrigin != showOrigin ||
            (renderDepthModel != null && renderDepthModel != viewModel.editDepthModel.value)
        ) return
        if ((!cancelStaleResult || requestId == previewRenderRequestId) && bitmap != null) {
            if (isCropPreview) {
                if (editTab == EDIT_TAB_CROP) {
                    cropPreviewBitmap = bitmap
                }
            } else {
                if (pendingAiBitmap != null && !showingBeforeAi) {
                    if (originalBeforeAiBitmap == null) originalBeforeAiBitmap = bitmap
                } else {
                    previewBitmap = bitmap
                }
                if (maxEdge >= 4096) {
                    settledFullSignature = renderSignature
                }
            }
            isLoadingPreview = false
        }
    }



    LaunchedEffect(editSourcePhoto) {
        val photo = editSourcePhoto ?: return@LaunchedEffect
        editFrameCustomProperties = photo.metadata?.customProperties
            ?: viewModel.getEditCustomProperties(photo.id)
    }

    var pendingImportDcpRole by remember { mutableStateOf(DcpRole.PROFILE) }
    val rawDcpLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val photo = editSourcePhoto ?: return@rememberLauncherForActivityResult
        val importRole = pendingImportDcpRole
        scope.launch {
            val importedDcps = viewModel.importRawDcps(uris, targetRole = importRole)
            val failedCount = uris.size - importedDcps.size
            importedDcps.lastOrNull()?.let {
                if (importRole == DcpRole.CAMERA_CALIBRATION) {
                    viewModel.saveRawCalibrationDcpSelection(photo, it.id) {
                        viewModel.refreshRawPreview(photo = photo)
                    }
                } else {
                    viewModel.saveRawDcpSelection(photo, it.id) {
                        viewModel.refreshRawPreview(photo = photo)
                    }
                }
            }
            when {
                importedDcps.size == 1 && failedCount == 0 -> {
                    Toast.makeText(context, context.getString(R.string.raw_dcp_import_success, importedDcps.first().getName()), Toast.LENGTH_SHORT).show()
                }
                importedDcps.isNotEmpty() && failedCount == 0 -> {
                    Toast.makeText(context, context.getString(R.string.raw_dcp_import_success_count, importedDcps.size), Toast.LENGTH_SHORT).show()
                }
                importedDcps.isNotEmpty() -> {
                    Toast.makeText(context, context.getString(R.string.raw_dcp_import_partial, importedDcps.size, failedCount), Toast.LENGTH_SHORT).show()
                }
                else -> {
                    Toast.makeText(context, context.getString(R.string.raw_dcp_import_failed), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val canRenderOriginOnLiveGpu = (editComputationalAperture ?: 0f) <= 0f &&
        !viewModel.hasAppliedAiDenoise() &&
        editNoiseReduction <= 0.001f &&
        editChromaNoiseReduction <= 0.001f
    val isLiveGpuPreviewSupported = editSourcePhoto?.isVideo == false &&
        editTab != EDIT_TAB_CROP &&
        editTab != EDIT_TAB_AI &&
        pendingAiBitmap == null &&
        editFrameId == null &&
        (!showOrigin || canRenderOriginOnLiveGpu)
    val isLiveGpuPreviewActive = isLiveGpuPreviewSupported &&
        liveSourceKey != null &&
        liveSurfaceTexture != null &&
        liveSurfaceSize.width > 0 &&
        liveSurfaceSize.height > 0
    val isZoomedInForDetail = previewZoom.floatValue > 1.02f
    val isSettledPreviewUpToDate = !isRecipeScrubbing &&
        settledFullSignature != null &&
        settledFullSignature == currentPreviewSignature()

    DisposableEffect(Unit) {
        onDispose {
            viewModel.releaseLivePreviewResourcesAsync()
        }
    }

    // 底图常驻 GPU 纹理（仅在切图、RAW 刷新、虚化或降噪基底变更时重新上传一次）
    val grainMatchKey by com.hinnka.mycamera.processor.DepthBokehProcessor.grainMatchScale.collectAsState()
    LaunchedEffect(
        editSourcePhoto?.id,
        refreshKey,
        editComputationalAperture,
        editBokehStyle,
        editDepthModel,
        editFocusX,
        editFocusY,
        grainMatchKey,
        viewModel.hasAppliedAiDenoise(),
    ) {
        val photo = editSourcePhoto ?: return@LaunchedEffect
        if (photo.isVideo) return@LaunchedEffect
        val uploadedKey = viewModel.prepareLivePreviewSource(photo, maxEdge = 1440)
        if (uploadedKey != null) {
            liveSourceKey = uploadedKey
        }
    }

    // 60fps 零回读 GPU 直出渲染循环
    LaunchedEffect(
        editSourcePhoto?.id,
        liveSourceKey,
        liveSurfaceTexture,
        liveSurfaceSize,
        isLiveGpuPreviewSupported,
    ) {
        val photo = editSourcePhoto ?: return@LaunchedEffect
        val sourceKey = liveSourceKey ?: return@LaunchedEffect
        val surfaceTexture = liveSurfaceTexture ?: return@LaunchedEffect
        if (!isLiveGpuPreviewSupported || liveSurfaceSize.width <= 0 || liveSurfaceSize.height <= 0) {
            return@LaunchedEffect
        }
        snapshotFlow {
            LiveGpuRenderState(
                lutId = editLook.lutId,
                recipe = editLook.recipe,
                baselineLutId = editRawBaselineLutId,
                baselineRecipe = editRawBaselineRecipeParams,
                rotationDegrees = editRotationDegrees,
                straightenDegrees = editStraightenDegrees,
                mirrorHorizontal = editMirrorHorizontal,
                cropRect = editCropRect?.let { android.graphics.RectF(it) },
                showOrigin = showOrigin,
                viewportBounds = previewContentBounds,
            )
        }
            .conflate()
            .collect { state ->
                val bounds = state.viewportBounds
                val geometry = if (state.showOrigin) {
                    LivePreviewGeometry(
                        viewportLeft = bounds?.left ?: Float.NaN,
                        viewportTop = bounds?.top ?: Float.NaN,
                        viewportRight = bounds?.right ?: Float.NaN,
                        viewportBottom = bounds?.bottom ?: Float.NaN,
                    )
                } else {
                    val crop = state.cropRect
                    LivePreviewGeometry(
                        rotationDegrees = state.rotationDegrees,
                        straightenDegrees = state.straightenDegrees,
                        mirrorHorizontal = state.mirrorHorizontal,
                        cropLeft = crop?.left ?: 0f,
                        cropTop = crop?.top ?: 0f,
                        cropRight = crop?.right ?: 1f,
                        cropBottom = crop?.bottom ?: 1f,
                        viewportLeft = bounds?.left ?: Float.NaN,
                        viewportTop = bounds?.top ?: Float.NaN,
                        viewportRight = bounds?.right ?: Float.NaN,
                        viewportBottom = bounds?.bottom ?: Float.NaN,
                    )
                }
                val rendered = viewModel.renderLivePreviewFrame(
                    photo = photo,
                    surfaceTexture = surfaceTexture,
                    surfaceWidth = liveSurfaceSize.width,
                    surfaceHeight = liveSurfaceSize.height,
                    sourceKey = sourceKey,
                    geometry = geometry,
                    showOrigin = state.showOrigin,
                )
                if (rendered) {
                    hasRenderedLiveFrame = true
                    isLoadingPreview = false
                }
            }
    }

    // 非 GPU 直出场景（如启用相框、双指放大、裁剪页）保留 1440px 快渲染，且 JPG 与已显影 RAW 均可用（复用内存底图缓存）
    LaunchedEffect(editSourcePhoto?.id, refreshKey) {
        val photo = editSourcePhoto ?: return@LaunchedEffect
        if (photo.isVideo) return@LaunchedEffect
        snapshotFlow {
            if (isLiveGpuPreviewActive && hasRenderedLiveFrame) null else currentPreviewSignature(true)
        }
            .filter { it != null }
            .conflate()
            .collect {
                renderPreview(photo, maxEdge = 1440, cancelStaleResult = false)
            }
    }

    LaunchedEffect(editSourcePhoto?.id, refreshKey) {
        cropPreviewBitmap = null
    }

    // 松手静置后生成 4096px 高清静态预览，支撑 1:1 放大检视、毛玻璃取样与直方图
    LaunchedEffect(editSourcePhoto?.id, refreshKey) {
        val photo = editSourcePhoto ?: return@LaunchedEffect
        if (photo.isVideo) return@LaunchedEffect
        snapshotFlow {
            if (isRecipeScrubbing) null else currentPreviewSignature()
        }
            .filter { it != null }
            .conflate()
            .debounce(250)
            .collectLatest {
                renderPreview(photo, maxEdge = 4096, cancelStaleResult = true)
            }
    }

    LaunchedEffect(editSourcePhoto) {
        val photo = editSourcePhoto ?: return@LaunchedEffect
        thumbnailBitmap = withContext(Dispatchers.IO) {
            viewModel.loadThumbnail(photo)
        }
    }

    LaunchedEffect(shouldCalculateImageHistogram, previewBitmap, isRecipeScrubbing) {
        if (isRecipeScrubbing) return@LaunchedEffect
        val bitmap = previewBitmap
        if (!shouldCalculateImageHistogram || bitmap == null || bitmap.isRecycled) {
            imageHistogram = null
            return@LaunchedEffect
        }

        imageHistogram = try {
            withContext(Dispatchers.Default) {
                ImageHistogram.fromBitmap(bitmap)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            PLog.e(
                "GalleryEditScreen",
                "Failed to calculate histogram from the current preview",
                error,
            )
            null
        }
    }

    LaunchedEffect(editFrameId) {
        editFrameId?.let { lutId ->
            val selectedIndex = availableFrames.indexOfFirst { it.id == lutId }
            if (selectedIndex >= 1) {
                frameScrollState.animateScrollToItem(selectedIndex - 1)
            }
        }
    }

    if (currentPhoto == null) {
        LaunchedEffect(Unit) {
            onBack()
        }
        return
    }
    val currentEditSourcePhoto = editSourcePhoto ?: currentPhoto
    val currentEditMetadata = currentEditSourcePhoto.metadata ?: viewModel.currentMediaMetadata
    val aiDenoiseModelState by remember(context.applicationContext) {
        AiDenoiseModelManager.observe(context)
    }.collectAsState()
    // AI denoise was requested while its model is missing; applied once the model is installed.
    var pendingAiDenoise by remember { mutableStateOf(false) }
    val showAiDenoiseFailure = {
        Toast.makeText(context, context.getString(R.string.ai_denoise_failed), Toast.LENGTH_SHORT).show()
    }
    val startAiDenoise = {
        viewModel.applyAiDenoise(photo = currentEditSourcePhoto) { success ->
            if (!success) {
                viewModel.revertAiDenoiseEnabled()
                showAiDenoiseFailure()
            }
        }
    }
    LaunchedEffect(isPurchased, aiDenoiseModelState, pendingAiDenoise) {
        if (!pendingAiDenoise) return@LaunchedEffect
        if (!isPurchased) {
            pendingAiDenoise = false
            viewModel.revertAiDenoiseEnabled()
        } else if (aiDenoiseModelState is HfModelState.Ready) {
            pendingAiDenoise = false
            startAiDenoise()
        }
    }
    val isImportedRaw = currentEditMetadata?.isImported == true && isRaw

    val previewSourceWidth = previewBitmap?.width?.takeIf { it > 0 }
        ?: currentPhoto.width.takeIf { it > 0 }
    val previewSourceHeight = previewBitmap?.height?.takeIf { it > 0 }
        ?: currentPhoto.height.takeIf { it > 0 }
    val visibleEditPanelHeightPx = if (shouldShowEditPanel && !areEditControlsHidden) {
        editPanelHeightPx
    } else {
        0
    }
    val visibleTopBarHeightPx = if (areEditControlsHidden) 0 else topBarHeightPx
    val allowZoomOutBelowFit = shouldShowEditPanel && !areEditControlsHidden && editTab != EDIT_TAB_CROP
    val viewportHeight = viewportSize.height.toFloat()
    val previewHeightAtFit = if (previewSourceWidth != null && previewSourceHeight != null) {
        val sourceAspectRatio = previewSourceWidth.toFloat() / previewSourceHeight.toFloat()
        (viewportSize.width / sourceAspectRatio).coerceAtMost(viewportHeight)
    } else {
        0f
    }
    val targetPreviewTop = visibleTopBarHeightPx.toFloat().coerceAtMost(viewportHeight)
    val previewTopPx by animateFloatAsState(targetPreviewTop, label = "editPreviewTop")
    val previewBottomPx by animateFloatAsState(
        targetValue = (viewportHeight - visibleEditPanelHeightPx).coerceAtLeast(targetPreviewTop),
        label = "editPreviewBottom",
    )
    val previewBackdrop = rememberLiquidGlassBackdrop()

    var pendingRawPreviewRefresh by remember(currentEditSourcePhoto.id) { mutableStateOf(false) }
    var pendingPhotonPgtmRegeneration by remember(currentEditSourcePhoto.id) { mutableStateOf(false) }
    var pendingLegacyExposureRefresh by remember(currentEditSourcePhoto.id) { mutableStateOf(false) }
    var pendingRawRefreshToast by remember(currentEditSourcePhoto.id) { mutableStateOf(false) }
    val isRefreshingRawPreview = viewModel.refreshingPhotos.contains(currentEditSourcePhoto.id)

    fun refreshRawPreview(
        showResultToast: Boolean = false,
        forceRegeneratePhotonPgtm: Boolean = false,
        refreshLegacyExposure: Boolean = false,
    ) {
        viewModel.refreshRawPreview(
            photo = currentEditSourcePhoto,
            forceRegeneratePhotonPgtm = forceRegeneratePhotonPgtm,
            refreshLegacyExposure = refreshLegacyExposure,
        ) { success ->
            if (showResultToast) {
                Toast.makeText(
                    context,
                    if (success) R.string.refresh_success else R.string.refresh_failed,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun requestRawPreviewRefresh(
        showResultToast: Boolean = false,
        forceRegeneratePhotonPgtm: Boolean = false,
        refreshLegacyExposure: Boolean = false,
    ) {
        if (!isRaw) return
        if (viewModel.refreshingPhotos.contains(currentEditSourcePhoto.id)) {
            pendingPhotonPgtmRegeneration = pendingPhotonPgtmRegeneration || forceRegeneratePhotonPgtm
            pendingLegacyExposureRefresh = pendingLegacyExposureRefresh || refreshLegacyExposure
            pendingRawRefreshToast = pendingRawRefreshToast || showResultToast
            pendingRawPreviewRefresh = true
            return
        }
        refreshRawPreview(
            showResultToast = showResultToast,
            forceRegeneratePhotonPgtm = forceRegeneratePhotonPgtm,
            refreshLegacyExposure = refreshLegacyExposure,
        )
    }

    LaunchedEffect(isRefreshingRawPreview, pendingRawPreviewRefresh, currentEditSourcePhoto.id) {
        if (!isRefreshingRawPreview && pendingRawPreviewRefresh) {
            val forceRegeneratePhotonPgtm = pendingPhotonPgtmRegeneration
            val refreshLegacyExposure = pendingLegacyExposureRefresh
            val showResultToast = pendingRawRefreshToast
            pendingRawPreviewRefresh = false
            pendingPhotonPgtmRegeneration = false
            pendingLegacyExposureRefresh = false
            pendingRawRefreshToast = false
            refreshRawPreview(
                showResultToast = showResultToast,
                forceRegeneratePhotonPgtm = forceRegeneratePhotonPgtm,
                refreshLegacyExposure = refreshLegacyExposure,
            )
        }
    }

    Scaffold(
        containerColor = Color.Black,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { viewportSize = it }
                .padding(it)
                .animateContentSize()
        ) {
            // Draggable Floating Reference Photo
            val referencePhotoUrl = userPreferences.referencePhotoUrl
            var isMinimized by remember { mutableStateOf(false) }
            var isLarge by remember { mutableStateOf(false) }
            
            referencePhotoUrl?.let { url ->
                val density = androidx.compose.ui.platform.LocalDensity.current
                val initialOffsetX = remember(density) { with(density) { 20.dp.toPx() } }
                val initialOffsetY = remember(density) { with(density) { 80.dp.toPx() } }
                
                var offsetX by remember { mutableStateOf(initialOffsetX) }
                var offsetY by remember { mutableStateOf(initialOffsetY) }

                Box(
                    modifier = Modifier
                        .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                offsetX += dragAmount.x
                                offsetY += dragAmount.y
                            }
                        }
                        .zIndex(10f)
                ) {
                    if (isMinimized) {
                        Card(
                            modifier = Modifier
                                .size(48.dp)
                                .clickable { isMinimized = false },
                            shape = CircleShape,
                            colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.8f)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                            border = BorderStroke(1.5.dp, Color.White)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = AppIcons.PushPin,
                                    contentDescription = "Show Reference",
                                    tint = AccentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    } else {
                        val cardSize = if (isLarge) 240.dp else 120.dp
                        Card(
                            modifier = Modifier
                                .width(cardSize),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                            border = BorderStroke(2.dp, Color.White)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    coil.compose.AsyncImage(
                                        model = ImageRequest.Builder(LocalContext.current)
                                            .data(url)
                                            .placeholder(R.mipmap.ic_launcher)
                                            .build(),
                                        contentDescription = "Reference Photo",
                                        modifier = Modifier
                                            .fillMaxWidth(),
                                        contentScale = ContentScale.FillWidth
                                    )
                                    
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.6f))
                                                .clickable { isMinimized = true },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = AppIcons.PushPin,
                                                contentDescription = "Minimize",
                                                tint = Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.6f))
                                                .clickable {
                                                    scope.launch {
                                                        userPreferencesRepository.update { this.referencePhotoUrl = null }
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Close",
                                                tint = Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                                
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color.White)
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                        .clickable { isLarge = !isLarge },
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isLarge) stringResource(R.string.zoom_out) else stringResource(R.string.zoom_in),
                                        color = Color.Black,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 预览区域
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(isZoomed, currentPhoto.isVideo, editTab) {
                        if (
                            !isZoomed &&
                            !currentPhoto.isVideo &&
                            editTab != EDIT_TAB_CROP
                        ) {
                            val switchThreshold = max(size.width * 0.25f, 96.dp.toPx())
                            val flingVelocity = 900.dp.toPx()
                            val minFlingDistance = 48.dp.toPx()
                            val touchSlop = viewConfiguration.touchSlop
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val start = down.position
                                val velocityTracker = VelocityTracker()
                                velocityTracker.addPosition(down.uptimeMillis, start)
                                var swipeDecided = false
                                var swipeTracking = false
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.changes.size > 1) {
                                        // 多指（缩放）时放弃切换
                                        if (swipeTracking) lutSwipeState.cancel()
                                        break
                                    }
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        if (swipeTracking) {
                                            val direction = lutSwipeState.release(
                                                velocityX = velocityTracker.calculateVelocity().x,
                                                flingVelocity = flingVelocity,
                                                minFlingDistance = minFlingDistance,
                                            )
                                            val selectedLut = when {
                                                direction > 0 -> viewModel.switchToPreviousLut()
                                                direction < 0 -> viewModel.switchToNextLut()
                                                else -> null
                                            }
                                            if (selectedLut != null) {
                                                lutSwipeState.commit(direction, selectedLut.getName())
                                            } else {
                                                lutSwipeState.cancel()
                                            }
                                        }
                                        break
                                    }
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    val dx = change.position.x - start.x
                                    val dy = change.position.y - start.y
                                    if (!swipeDecided && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                                        swipeDecided = true
                                        val nextLut = viewModel.peekNextLut()
                                        val prevLut = viewModel.peekPreviousLut()
                                        val targetLut = if (dx > 0f) prevLut else nextLut
                                        // 先确认以横向为主，竖向/斜向手势不触发切换
                                        val horizontal = abs(dx) > abs(dy) * 1.5f
                                        if (horizontal && targetLut != null && targetLut.id != (editLook.lutId ?: "none")) {
                                            swipeTracking = true
                                            lutSwipeState.begin(
                                                width = size.width,
                                                threshold = switchThreshold,
                                                previousName = prevLut?.getName(),
                                                nextName = nextLut?.getName(),
                                            )
                                        } else {
                                            break
                                        }
                                    }
                                    if (swipeTracking) {
                                        change.consume()
                                        lutSwipeState.drag(sign(dx) * max(abs(dx) - touchSlop, 0f))
                                    }
                                }
                            }
                        }
                    }
                    .pointerInput(currentPhoto.isVideo) {
                        if (!currentPhoto.isVideo) awaitPointerEventScope {
                            while (true) {
                                // 确认第一个手指按下，且当前只有一个指针
                                val downEvent = awaitPointerEvent(PointerEventPass.Initial)
                                if (downEvent.type == PointerEventType.Press && downEvent.changes.size == 1) {
                                    val touchSlop = viewConfiguration.touchSlop
                                    val initialPosition = downEvent.changes[0].position
                                    val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                                    var upEvent: PointerEvent? = null
                                    var isMultiTouch = false
                                    var isMoved = false

                                    // 期间如果出现第二个手指或位移过大，立即标志并退出
                                    withTimeoutOrNull(longPressTimeout) {
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Initial)
                                            if (event.changes.size > 1) {
                                                isMultiTouch = true
                                                break
                                            }

                                            val currentPosition = event.changes[0].position
                                            if ((currentPosition - initialPosition).getDistance() > touchSlop) {
                                                isMoved = true
                                                break
                                            }

                                            if (event.type == PointerEventType.Release) {
                                                upEvent = event
                                                break
                                            }
                                        }
                                    }

                                    // 如果既没有多指操作也没有明显位移，才根据结果执行逻辑
                                    if (!isMultiTouch && !isMoved) {
                                        if (upEvent != null) {
                                            // 控制区展开时，预览点击始终优先隐藏控制区；
                                            // 仅在控制区已隐藏时允许点击图像设置景深焦点。
                                            if (!areEditControlsHidden) {
                                                toggleEditControls()
                                            } else if (
                                                editTab == EDIT_TAB_DETAIL &&
                                                canSetPreviewFocus &&
                                                viewModel.editComputationalAperture.value?.let { it > 0f } == true &&
                                                previewBitmap != null
                                            ) {
                                                val tapPosition = upEvent.changes[0].position
                                                val boxWidth = size.width.toFloat()
                                                val boxHeight = size.height.toFloat()
                                                val imageRatio = previewBitmap!!.width.toFloat() / previewBitmap!!.height.toFloat()
                                                val boxRatio = boxWidth / boxHeight

                                                var imageDisplayWidth = boxWidth
                                                var imageDisplayHeight = boxHeight
                                                if (imageRatio > boxRatio) {
                                                    imageDisplayHeight = boxWidth / imageRatio
                                                } else {
                                                    imageDisplayWidth = boxHeight * imageRatio
                                                }

                                                val offsetX = (boxWidth - imageDisplayWidth) / 2f
                                                val offsetY = (boxHeight - imageDisplayHeight) / 2f

                                                val relativeX = (tapPosition.x - offsetX) / imageDisplayWidth
                                                val relativeY = (tapPosition.y - offsetY) / imageDisplayHeight

                                                if (relativeX in 0f..1f && relativeY in 0f..1f) {
                                                    viewModel.setFocusPoint(relativeX, relativeY)
                                                } else {
                                                    toggleEditControls()
                                                }
                                            } else {
                                                toggleEditControls()
                                            }
                                        } else {
                                            // 确认为长按：显示原图
                                            showOrigin = true
                                            // 继续监控直到手指抬起，或者变成多指（开始缩放）
                                            while (true) {
                                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                                if (event.type == PointerEventType.Release || event.changes.size > 1) {
                                                    break
                                                }
                                            }
                                            showOrigin = false
                                        }
                                    }
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                val previewOffsetModifier = Modifier.offset {
                    if (previewHeightAtFit == 0f) return@offset IntOffset.Zero

                    val previewScale = if (currentPhoto.isVideo || editTab == EDIT_TAB_CROP) {
                        1f
                    } else {
                        minOf(previewZoom.floatValue, 1f)
                    }
                    val photoHeight = previewHeightAtFit * previewScale
                    val top = previewTopPx.coerceIn(0f, viewportHeight)
                    val bottom = previewBottomPx.coerceIn(top, viewportHeight)
                    val availableHeight = bottom - top
                    val photoTop = if (photoHeight <= availableHeight) {
                        top + (availableHeight - photoHeight) / 2f
                    } else {
                        (bottom - photoHeight).coerceAtLeast(0f)
                    }
                    val centeredPhotoTop = (viewportHeight - photoHeight) / 2f
                    IntOffset(0, (photoTop - centeredPhotoTop).roundToInt())
                }
                val previewMediaModifier = Modifier
                    .fillMaxSize()
                    .liquidGlassBackdropSource(previewBackdrop)
                    .background(if (isM3) colorScheme.surface else Color.Black)
                    .then(previewOffsetModifier)

                // 显示预览
                if (currentPhoto.isVideo) {
                    if (videoSourceProfile != null) {
                        VideoEditPlayer(
                            photo = currentPhoto,
                            lutConfig = if (showOrigin) null else editLook.lutConfig,
                            recipeParams = if (showOrigin) null else effectiveRecipe,
                            updateLook = showOrigin || !editLook.isLutConfigLoading,
                            sourceLogProfile = videoSourceProfile,
                            modifier = previewMediaModifier
                        )
                    } else {
                        CircularProgressIndicator(color = Color.White)
                    }
                } else if (editTab == EDIT_TAB_CROP && cropPreviewBitmap != null) {
                    val geometryBaseWidth = currentEditSourcePhoto.metadata?.width?.takeIf { it > 0 }
                        ?: currentEditSourcePhoto.width.coerceAtLeast(1)
                    val geometryBaseHeight = currentEditSourcePhoto.metadata?.height?.takeIf { it > 0 }
                        ?: currentEditSourcePhoto.height.coerceAtLeast(1)
                    val (straightenSourceWidth, straightenSourceHeight) =
                        PostEditGeometry.rotatedDimensions(
                            geometryBaseWidth,
                            geometryBaseHeight,
                            editRotationDegrees
                        )
                    val (straightenedWidth, straightenedHeight) =
                        PostEditGeometry.straightenedDimensions(
                            straightenSourceWidth,
                            straightenSourceHeight,
                            editStraightenDegrees
                        )
                    val cropAspectRatio = when (editCropAspectOption) {
                        CropAspectOption.Free -> null
                        CropAspectOption.Original ->
                            straightenSourceWidth.toFloat() / straightenSourceHeight
                        else -> editCropAspectOption.getAspectRatioValue(
                            straightenSourceWidth,
                            straightenSourceHeight
                        )
                    }
                    // Keep the no-black-corner constraint stable while the user drags a free crop
                    // handle. Recomputing it from editCropRect on every pointer move changes the
                    // pointerInput key and cancels the active gesture after each small movement.
                    val effectiveCropAspectRatio = remember(
                        currentEditSourcePhoto.id,
                        editRotationDegrees,
                        editStraightenDegrees,
                        editCropAspectOption,
                        straightenSourceWidth,
                        straightenSourceHeight
                    ) {
                        cropAspectRatio
                            ?: editCropRect?.takeIf { it.width() > 0f && it.height() > 0f }?.let {
                                it.width() * straightenedWidth /
                                    (it.height() * straightenedHeight)
                            }
                            ?: straightenSourceWidth.toFloat() / straightenSourceHeight
                    }
                    val cropBounds = PostEditGeometry.straightenSafeCropRectForAspect(
                        width = straightenSourceWidth,
                        height = straightenSourceHeight,
                        straightenDegrees = editStraightenDegrees,
                        pixelAspect = effectiveCropAspectRatio
                    )
                    CropOverlay(
                        bitmap = cropPreviewBitmap,
                        cropRect = editCropRect ?: cropBounds,
                        cropAspectRatio = cropAspectRatio,
                        straightenDegrees = editStraightenDegrees,
                        geometrySourceWidth = straightenSourceWidth,
                        geometrySourceHeight = straightenSourceHeight,
                        onCropRectChanged = { rect -> viewModel.setCropRect(rect) },
                        aspectOption = editCropAspectOption,
                        contentPadding = 28.dp,
                        modifier = previewMediaModifier
                    )
                } else {
                    val stableSourceMaxEdge = max(
                        currentEditSourcePhoto.metadata?.width?.takeIf { it > 0 } ?: currentEditSourcePhoto.width,
                        currentEditSourcePhoto.metadata?.height?.takeIf { it > 0 } ?: currentEditSourcePhoto.height,
                    ).coerceAtMost(4096)
                    val initialZoomSnapshot = remember(currentEditSourcePhoto.id) {
                        viewModel.consumePendingEditInitialZoom(currentEditSourcePhoto.id)
                    }
                    ZoomableEditImage(
                        previewBitmap = previewBitmap,
                        stableMaxEdge = stableSourceMaxEdge,
                        initialZoomSnapshot = initialZoomSnapshot,
                        viewportSize = viewportSize,
                        allowZoomOutBelowFit = allowZoomOutBelowFit,
                        contentDescription = stringResource(R.string.edit),
                        onZoomChange = { previewZoom.floatValue = it },
                        onContentBoundsChange = { previewContentBounds = it },
                        modifier = previewMediaModifier
                    )

                    // 60fps GPU 直出实时层：同步 ZoomableEditImage 视口包围盒，任意缩放/平移均像素级对齐；
                    // 放大且松手后 4096px 离线精修图就绪时自动让位以呈现完整细节。
                    val showLiveOverlay = isLiveGpuPreviewSupported &&
                        hasRenderedLiveFrame &&
                        (!isZoomedInForDetail || !isSettledPreviewUpToDate)
                    AndroidView(
                        factory = { ctx ->
                            TextureView(ctx).apply {
                                isOpaque = true
                                isClickable = false
                                isFocusable = false
                                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                    override fun onSurfaceTextureAvailable(
                                        surface: SurfaceTexture,
                                        width: Int,
                                        height: Int
                                    ) {
                                        liveSurfaceTexture = surface
                                        liveSurfaceSize = IntSize(width, height)
                                    }

                                    override fun onSurfaceTextureSizeChanged(
                                        surface: SurfaceTexture,
                                        width: Int,
                                        height: Int
                                    ) {
                                        liveSurfaceTexture = surface
                                        liveSurfaceSize = IntSize(width, height)
                                    }

                                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                                        if (liveSurfaceTexture === surface) {
                                            liveSurfaceTexture = null
                                            liveSurfaceSize = IntSize.Zero
                                        }
                                        hasRenderedLiveFrame = false
                                        viewModel.detachLivePreviewSurfaceAsync(
                                            surfaceTexture = surface,
                                            releaseAfterDetach = true,
                                        )
                                        return false
                                    }

                                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                                }
                            }
                        },
                        update = { view ->
                            view.alpha = if (showLiveOverlay) 1f else 0f
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .then(previewOffsetModifier)
                    )
                }

                // 加载指示器
                if (isLoadingPreview) {
                    CircularProgressIndicator(
                        color = AccentColor,
                        modifier = Modifier.size(48.dp)
                    )
                }

                // 虚化 / 降噪基底处理中提示
                AnimatedVisibility(
                    visible = (isBokehProcessing || isPhotonDenoising) && !currentPhoto.isVideo,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = with(density) { visibleTopBarHeightPx.toDp() } + 12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = AccentColor,
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                if (isBokehProcessing) R.string.gallery_bokeh_processing
                                else R.string.gallery_denoise_processing
                            ),
                            color = Color.White,
                            fontSize = 13.sp
                        )
                    }
                }

                // 切换动画只覆盖顶部栏与编辑面板之间的可见预览区，不遮挡控制区
                LutSwipeIndicator(
                    state = lutSwipeState,
                    modifier = Modifier.padding(
                        top = with(density) { visibleTopBarHeightPx.toDp() },
                        bottom = with(density) { visibleEditPanelHeightPx.toDp() },
                    ),
                )

                AnimatedVisibility(
                    visible = showImageHistogram && !currentPhoto.isVideo,
                    enter = fadeIn(animationSpec = tween(150)),
                    exit = fadeOut(animationSpec = tween(150)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                        .padding(top = 64.dp, start = 20.dp, end = 20.dp)
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                ) {
                    RgbHistogramView(
                        histogram = imageHistogram,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(3.15f)
                    )
                }
            }

            AnimatedVisibility(
                visible = !areEditControlsHidden,
                enter = slideInVertically(initialOffsetY = { -it }) + expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it }) + shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isM3) {
                                Modifier.background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            colorScheme.surface.copy(alpha = 0.78f),
                                            colorScheme.surface.copy(alpha = 0.28f),
                                            Color.Transparent
                                        )
                                    )
                                )
                            } else {
                                Modifier
                            }
                        )
                        .onSizeChanged { topBarHeightPx = it.height }
                ) {
                    Spacer(
                        modifier = Modifier.windowInsetsTopHeight(
                            WindowInsets.statusBarsIgnoringVisibility
                        )
                    )
                    TopAppBar(
                        title = {},
                        navigationIcon = {
                            IconButton(onClick = {
                                viewModel.exitEditMode()
                                onBack()
                            }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.back),
                                    tint = if (isM3) colorScheme.onSurface else Color.White
                                )
                            }
                        },
                        actions = {
                            if (isRaw) {
                                val infiniteTransition = rememberInfiniteTransition(label = "refresh")
                                val rotation by infiniteTransition.animateFloat(
                                    initialValue = 0f,
                                    targetValue = 360f,
                                    animationSpec = infiniteRepeatable(
                                        animation = tween(1000, easing = LinearEasing),
                                        repeatMode = RepeatMode.Restart
                                    ),
                                    label = "rotation"
                                )

                                IconButton(
                                    onClick = {
                                        requestRawPreviewRefresh(
                                            showResultToast = true,
                                            forceRegeneratePhotonPgtm =
                                                editRawToneMappingParameters.adaptiveExposureMode.generatesProfileGainTableMap,
                                            refreshLegacyExposure = true,
                                        )
                                    },
                                    enabled = !isRefreshingRawPreview
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = stringResource(R.string.refresh),
                                        tint = if (isM3) {
                                            colorScheme.onSurface.copy(alpha = if (isRefreshingRawPreview) 0.38f else 1f)
                                        } else {
                                            if (isRefreshingRawPreview) Color.White.copy(alpha = 0.5f) else Color.White
                                        },
                                        modifier = Modifier.graphicsLayer {
                                            if (isRefreshingRawPreview) {
                                                rotationZ = rotation
                                            }
                                        }
                                    )
                                }
                            }
                            if (!currentPhoto.isVideo) {
                                if (isM3) {
                                    FilledTonalIconToggleButton(
                                        checked = showImageHistogram,
                                        onCheckedChange = { showImageHistogram = it },
                                        colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                                            containerColor = colorScheme.surfaceContainerHigh.copy(alpha = 0.86f),
                                            contentColor = colorScheme.onSurface,
                                            checkedContainerColor = colorScheme.primaryContainer,
                                            checkedContentColor = colorScheme.onPrimaryContainer
                                        ),
                                        modifier = Modifier.padding(end = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.BarChart,
                                            contentDescription = stringResource(R.string.histogram)
                                        )
                                    }
                                } else {
                                    IconToggleButton(
                                        checked = showImageHistogram,
                                        onCheckedChange = { showImageHistogram = it }
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.BarChart,
                                            contentDescription = stringResource(R.string.histogram),
                                            tint = if (showImageHistogram) AccentColor else Color.White
                                        )
                                    }
                                }
                            }
                            // 保存元数据按钮
                            if (isM3) {
                                FilledIconButton(
                                    onClick = {
                                        val currentLut = availableLuts.find { it.id == editLutId }
                                        if (currentLut?.isVip == true && !isPurchased) {
                                            viewModel.showPaymentDialog = true
                                            return@FilledIconButton
                                        }
                                        isSaving = true
                                        aiRestoreScope.launch {
                                            val aiBmp = pendingAiBitmap
                                            val targetId = currentEditSourcePhoto.id
                                            if (aiBmp != null) {
                                                val stepsToSave = appliedAiSteps.toList().ifEmpty { listOf("AI Edit") }
                                                val ok = com.hinnka.mycamera.gallery.GalleryAiEditStore.saveEditedLayer(
                                                    context, targetId, aiBmp, stepsToSave
                                                )
                                                if (!ok) {
                                                    isSaving = false
                                                    Toast.makeText(context, "Failed to save AI edit layer", Toast.LENGTH_SHORT).show()
                                                    return@launch
                                                }
                                            } else if (aiBmp == null && appliedAiSteps.isEmpty()) {
                                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                    com.hinnka.mycamera.gallery.GalleryAiEditStore.clearEditedLayer(context, targetId)
                                                }
                                            }
                                            viewModel.saveEditMetadata(currentPhoto) { success ->
                                                isSaving = false
                                                if (success) {
                                                    onBack()
                                                }
                                            }
                                        }
                                    },
                                    enabled = !isSaving,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = colorScheme.primary,
                                        contentColor = colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.padding(end = 2.dp)
                                ) {
                                    if (isSaving) {
                                        CircularProgressIndicator(
                                            color = colorScheme.onPrimary,
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = stringResource(R.string.save)
                                        )
                                    }
                                }
                            } else {
                                IconButton(
                                    onClick = {
                                        val currentLut = availableLuts.find { it.id == editLutId }
                                        if (currentLut?.isVip == true && !isPurchased) {
                                            viewModel.showPaymentDialog = true
                                            return@IconButton
                                        }
                                        isSaving = true
                                        aiRestoreScope.launch {
                                            val aiBmp = pendingAiBitmap
                                            val targetId = currentEditSourcePhoto.id
                                            if (aiBmp != null) {
                                                val stepsToSave = appliedAiSteps.toList().ifEmpty { listOf("AI Edit") }
                                                val ok = com.hinnka.mycamera.gallery.GalleryAiEditStore.saveEditedLayer(
                                                    context, targetId, aiBmp, stepsToSave
                                                )
                                                if (!ok) {
                                                    isSaving = false
                                                    Toast.makeText(context, "Failed to save AI edit layer", Toast.LENGTH_SHORT).show()
                                                    return@launch
                                                }
                                            } else if (aiBmp == null && appliedAiSteps.isEmpty()) {
                                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                    com.hinnka.mycamera.gallery.GalleryAiEditStore.clearEditedLayer(context, targetId)
                                                }
                                            }
                                            viewModel.saveEditMetadata(currentPhoto) { success ->
                                                isSaving = false
                                                if (success) {
                                                    onBack()
                                                }
                                            }
                                        }
                                    },
                                    enabled = !isSaving
                                ) {
                                    if (isSaving) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            modifier = Modifier.size(24.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = stringResource(R.string.save),
                                            tint = AccentColor
                                        )
                                    }
                                }
                            }
                            // 更多始终放在 actions 的最右侧。
                            Box {
                                IconButton(onClick = { showMoreMenu = true }) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = stringResource(R.string.more_options),
                                        tint = if (isM3) colorScheme.onSurface else Color.White
                                    )
                                }
                                DropdownMenu(
                                    expanded = showMoreMenu,
                                    onDismissRequest = { showMoreMenu = false },
                                    containerColor = if (isM3) colorScheme.surfaceContainerHigh else MenuDefaults.containerColor
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(if (isRunningAiRestore) "Running AI Restore..." else "AI Restore / 4x Upscale") },
                                        enabled = !isRunningAiRestore && previewBitmap != null,
                                        onClick = {
                                            showMoreMenu = false
                                            val srcBmp = previewBitmap ?: return@DropdownMenuItem
                                            val tfliteFile = com.hinnka.mycamera.ml.TiledRestorationModelRunner.findBestInstalledModelFile(context)
                                            if (tfliteFile == null) {
                                                showAiRestoreCatalog = true
                                                return@DropdownMenuItem
                                            }
                                            isRunningAiRestore = true
                                            aiRestoreScope.launch {
                                                try {
                                                    val enhanced = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                                        val runner = com.hinnka.mycamera.ml.TiledRestorationModelRunner(context)
                                                        try {
                                                            if (runCatching { runner.loadFromFile(tfliteFile) }.isSuccess) {
                                                                runner.enhanceBitmap(srcBmp)
                                                            } else null
                                                        } finally {
                                                            runner.close()
                                                        }
                                                    }
                                                    if (enhanced != null) {
                                                        if (originalBeforeAiBitmap == null) originalBeforeAiBitmap = srcBmp
                                                        pendingAiBitmap = enhanced
                                                        pendingAiTag = "ai_restore"
                                                        showingBeforeAi = false
                                                        previewBitmap = enhanced
                                                        Toast.makeText(
                                                            context,
                                                            "Enhanced with ${tfliteFile.name} — tap More → Export AI Edit to save",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    } else {
                                                        Toast.makeText(
                                                            context,
                                                            "Failed to run ${tfliteFile.name}",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                } finally {
                                                    isRunningAiRestore = false
                                                }
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = AppIcons.AutoAwesome,
                                                contentDescription = null
                                            )
                                        }
                                    )
                                    if (pendingAiBitmap != null) {
                                        DropdownMenuItem(
                                            text = { Text("Export AI Edit to DCIM/Scam") },
                                            onClick = {
                                                showMoreMenu = false
                                                val toSave = pendingAiBitmap ?: return@DropdownMenuItem
                                                val tag = pendingAiTag ?: "ai_edit"
                                                isRunningAiRestore = true
                                                aiRestoreScope.launch {
                                                    try {
                                                        val saved = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                            val tmp = java.io.File.createTempFile("scam_${tag}_", ".jpg", context.cacheDir)
                                                            try {
                                                                val ok = tmp.outputStream().use { toSave.compress(android.graphics.Bitmap.CompressFormat.JPEG, 96, it) }
                                                                ok && com.hinnka.mycamera.utils.PublicExportHelper.saveJpegFileToGallery(context, tmp, "scam_${tag}_${System.currentTimeMillis()}.jpg") != null
                                                            } finally {
                                                                if (tmp.exists()) tmp.delete()
                                                            }
                                                        }
                                                        Toast.makeText(
                                                            context,
                                                            if (saved) "Exported to DCIM/Scam" else "Export failed",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    } finally {
                                                        isRunningAiRestore = false
                                                    }
                                                }
                                            },
                                            leadingIcon = { Icon(imageVector = AppIcons.AutoAwesome, contentDescription = null) }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Compare Before / After (Slider)") },
                                            onClick = {
                                                showMoreMenu = false
                                                if (originalBeforeAiBitmap != null && pendingAiBitmap != null) {
                                                    showAiSplitSlider = true
                                                }
                                            },
                                            leadingIcon = { Icon(imageVector = AppIcons.AutoAwesome, contentDescription = null) }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(if (showingBeforeAi) "Show After AI Edit" else "Show Before (Original)") },
                                            onClick = {
                                                showMoreMenu = false
                                                val before = originalBeforeAiBitmap
                                                val after = pendingAiBitmap
                                                if (before != null && after != null) {
                                                    showingBeforeAi = !showingBeforeAi
                                                    previewBitmap = if (showingBeforeAi) before else after
                                                }
                                            },
                                            leadingIcon = { Icon(imageVector = AppIcons.AutoAwesome, contentDescription = null) }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Discard AI Edit") },
                                            onClick = {
                                                showMoreMenu = false
                                                originalBeforeAiBitmap?.let { previewBitmap = it }
                                                pendingAiBitmap = null
                                                originalBeforeAiBitmap = null
                                                pendingAiTag = null
                                                showingBeforeAi = false
                                                aiUndoStack.clear()
                                                appliedAiSteps.clear()
                                                aiRestoreScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                                    com.hinnka.mycamera.gallery.GalleryAiEditStore.clearEditedLayer(context, currentEditSourcePhoto.id)
                                                }
                                                Toast.makeText(context, "AI edit discarded", Toast.LENGTH_SHORT).show()
                                            },
                                            leadingIcon = { Icon(imageVector = AppIcons.AutoAwesome, contentDescription = null) }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Pro Color Grade • WB/Exp Fix") },
                                        enabled = !isRunningAiRestore && previewBitmap != null,
                                        onClick = {
                                            showMoreMenu = false
                                            showProColorGradingSheet = true
                                        },
                                        leadingIcon = {
                                            Icon(imageVector = AppIcons.AutoAwesome, contentDescription = null)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("One-Tap Remaster (Auto Polish)") },
                                        enabled = !isRunningAiRestore && previewBitmap != null,
                                        onClick = {
                                            showMoreMenu = false
                                            val srcBmp = previewBitmap ?: return@DropdownMenuItem
                                            isRunningAiRestore = true
                                            aiRestoreScope.launch {
                                                try {
                                                    val outBmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                                        com.hinnka.mycamera.utils.OneTapRemaster.remaster(srcBmp)
                                                    }
                                                    if (outBmp != null) {
                                                        if (originalBeforeAiBitmap == null) originalBeforeAiBitmap = srcBmp
                                                        aiUndoStack.add(srcBmp to "One-Tap Remaster")
                                                        if (aiUndoStack.size > 5) aiUndoStack.removeAt(0)
                                                        appliedAiSteps.add("One-Tap Remaster")
                                                        pendingAiBitmap = outBmp
                                                        pendingAiTag = "remaster"
                                                        showingBeforeAi = false
                                                        previewBitmap = outBmp
                                                        Toast.makeText(context, "Remastered — tap ✓ then Export in Gallery", Toast.LENGTH_SHORT).show()
                                                    } else {
                                                        Toast.makeText(context, "Remaster skipped (low memory)", Toast.LENGTH_SHORT).show()
                                                    }
                                                } finally {
                                                    isRunningAiRestore = false
                                                }
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(imageVector = AppIcons.AutoAwesome, contentDescription = null)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Auto Tone (AI 3D LUT)") },
                                        enabled = !isRunningAiRestore && previewBitmap != null,
                                        onClick = {
                                            showMoreMenu = false
                                            val srcBmp = previewBitmap ?: return@DropdownMenuItem
                                            isRunningAiRestore = true
                                            aiRestoreScope.launch {
                                                try {
                                                    val outBmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                                        com.hinnka.mycamera.ml.AdaptiveToneLutRunner.apply(context, srcBmp)
                                                    }
                                                    if (outBmp != null) {
                                                        if (originalBeforeAiBitmap == null) originalBeforeAiBitmap = srcBmp
                                                        aiUndoStack.add(srcBmp to "Auto Tone")
                                                        if (aiUndoStack.size > 5) aiUndoStack.removeAt(0)
                                                        appliedAiSteps.add("Auto Tone")
                                                        pendingAiBitmap = outBmp
                                                        pendingAiTag = "adaptive_tone"
                                                        showingBeforeAi = false
                                                        previewBitmap = outBmp
                                                        Toast.makeText(context, "Auto Tone applied — tap ✓ then Export in Gallery", Toast.LENGTH_SHORT).show()
                                                    } else {
                                                        Toast.makeText(context, "Auto Tone skipped", Toast.LENGTH_SHORT).show()
                                                    }
                                                } finally {
                                                    isRunningAiRestore = false
                                                }
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(imageVector = AppIcons.AutoAwesome, contentDescription = null)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Wavelet Sharpen & Hot-Pixel Clean") },
                                        enabled = !isRunningAiRestore && previewBitmap != null,
                                        onClick = {
                                            showMoreMenu = false
                                            val srcBmp = previewBitmap ?: return@DropdownMenuItem
                                            isRunningAiRestore = true
                                            aiRestoreScope.launch {
                                                try {
                                                    val outBmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                                        com.hinnka.mycamera.raw.WaveletSharpenAndImpulseFilter.apply(srcBmp)
                                                    }
                                                    if (originalBeforeAiBitmap == null) originalBeforeAiBitmap = srcBmp
                                                    pendingAiBitmap = outBmp
                                                    pendingAiTag = "wavelet_sharpen"
                                                    showingBeforeAi = false
                                                    previewBitmap = outBmp
                                                    Toast.makeText(context, "Wavelet sharpened — tap More → Export AI Edit to save", Toast.LENGTH_SHORT).show()
                                                } finally {
                                                    isRunningAiRestore = false
                                                }
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(imageVector = AppIcons.AutoAwesome, contentDescription = null)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Dual-Light WB Balance") },
                                        enabled = !isRunningAiRestore && previewBitmap != null,
                                        onClick = {
                                            showMoreMenu = false
                                            val srcBmp = previewBitmap ?: return@DropdownMenuItem
                                            isRunningAiRestore = true
                                            aiRestoreScope.launch {
                                                try {
                                                    val outBmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                                        com.hinnka.mycamera.gallery.DualLightWbMixer.apply(srcBmp, blend = 0.55f, strength = 0.65f)
                                                    }
                                                    if (originalBeforeAiBitmap == null) originalBeforeAiBitmap = srcBmp
                                                    pendingAiBitmap = outBmp
                                                    pendingAiTag = "dual_light_wb"
                                                    showingBeforeAi = false
                                                    previewBitmap = outBmp
                                                    Toast.makeText(context, "Dual-Light WB applied — tap More → Export AI Edit to save", Toast.LENGTH_SHORT).show()
                                                } finally {
                                                    isRunningAiRestore = false
                                                }
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(imageVector = AppIcons.AutoAwesome, contentDescription = null)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Clone Film Look (.cube LUT)") },
                                        enabled = !isRunningAiRestore && previewBitmap != null,
                                        onClick = {
                                            showMoreMenu = false
                                            val srcBmp = previewBitmap ?: return@DropdownMenuItem
                                            isRunningAiRestore = true
                                            aiRestoreScope.launch {
                                                try {
                                                    val savedPath = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                                        val sig = com.hinnka.mycamera.gallery.FilmStockLutCloner.extractSignature(srcBmp)
                                                        val tmp = java.io.File(context.cacheDir, "scam_cloned_${System.currentTimeMillis()}.cube")
                                                        val text = try {
                                                            com.hinnka.mycamera.gallery.FilmStockLutCloner.exportCubeLut(sig, tmp)
                                                            tmp.readText(Charsets.UTF_8)
                                                        } finally {
                                                            tmp.delete()
                                                        }
                                                        com.hinnka.mycamera.utils.PublicExportHelper.saveTextToDownloads(
                                                            context = context,
                                                            subDir = "Scam_LUTs",
                                                            fileName = "scam_cloned_${System.currentTimeMillis()}.cube",
                                                            content = text,
                                                            mimeType = "text/plain",
                                                        )
                                                    }
                                                    Toast.makeText(context, "Cloned LUT saved: ${savedPath ?: "Downloads/Scam_LUTs"}", Toast.LENGTH_SHORT).show()
                                                } finally {
                                                    isRunningAiRestore = false
                                                }
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(imageVector = AppIcons.AutoAwesome, contentDescription = null)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Saved Edit Versions") },
                                        enabled = editSourcePhoto != null,
                                        onClick = {
                                            showMoreMenu = false
                                            showEditVersionsDialog = true
                                        },
                                        leadingIcon = {
                                            Icon(imageVector = AppIcons.AutoAwesome, contentDescription = null)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Local Adjustment Masks") },
                                        enabled = editSourcePhoto != null,
                                        onClick = {
                                            showMoreMenu = false
                                            showLocalMasksDialog = true
                                        },
                                        leadingIcon = {
                                            Icon(imageVector = AppIcons.AutoAwesome, contentDescription = null)
                                        }
                                    )
                                    val onnxAiTools = listOf(
                                        Triple("night_v3.onnx", "Night-to-Day v3 (ONNX)", "Night enhanced"),
                                        Triple("night_v2.onnx", "Night-to-Day v2 (ONNX)", "Night enhanced"),
                                        Triple("rrdb_sr.onnx", "RRDBNet Low-Light 4× SR (ONNX)", "4× SR enhanced"),
                                    )
                                    onnxAiTools.forEach { (fileName, label, doneLabel) ->
                                        DropdownMenuItem(
                                            text = { Text(label) },
                                            enabled = !isRunningAiRestore && previewBitmap != null,
                                            onClick = {
                                                showMoreMenu = false
                                                val srcBmp = previewBitmap ?: return@DropdownMenuItem
                                                if (!com.hinnka.mycamera.ml.OnnxEnhancementRunner.isModelAvailable(context, fileName)) {
                                                    Toast.makeText(
                                                        context,
                                                        "Place $fileName in files/onnx_models/ or download from Catalog",
                                                        Toast.LENGTH_LONG,
                                                    ).show()
                                                    showAiRestoreCatalog = true
                                                    return@DropdownMenuItem
                                                }
                                                isRunningAiRestore = true
                                                aiRestoreScope.launch {
                                                    try {
                                                        val outBmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                                            val scale = if (fileName.contains("sr")) 4 else 1
                                                            val tile = if (fileName.contains("sr")) 128 else 256
                                                            com.hinnka.mycamera.ml.OnnxEnhancementRunner.runTiledRgb(
                                                                context, fileName, srcBmp, tileSize = tile, scale = scale,
                                                            )
                                                        }
                                                        if (outBmp != null) {
                                                            if (originalBeforeAiBitmap == null) originalBeforeAiBitmap = srcBmp
                                                            pendingAiBitmap = outBmp
                                                            pendingAiTag = fileName.substringBefore('.')
                                                            showingBeforeAi = false
                                                            previewBitmap = outBmp
                                                            Toast.makeText(context, "$doneLabel — tap More → Export AI Edit to save", Toast.LENGTH_SHORT).show()
                                                        } else {
                                                            Toast.makeText(context, "$label returned no output", Toast.LENGTH_SHORT).show()
                                                        }
                                                    } finally {
                                                        isRunningAiRestore = false
                                                    }
                                                }
                                            },
                                            leadingIcon = {
                                                Icon(imageVector = AppIcons.AutoAwesome, contentDescription = null)
                                            }
                                        )
                                    }
                                    val galleryAiTools = listOf(
                                        Triple(com.hinnka.mycamera.ml.SpecializedImageRestoreRunner.ID_NAFNET_DENOISE, "AI Denoise (NAFNet SIDD)", "Denoised"),
                                        Triple(com.hinnka.mycamera.ml.SpecializedImageRestoreRunner.ID_NAFNET_DEBLUR, "AI Motion Deblur (NAFNet GoPro)", "Deblurred"),
                                        Triple(com.hinnka.mycamera.ml.SpecializedImageRestoreRunner.ID_GFPGAN_FACE, "AI Face Restore (GFPGAN v1.4)", "Face restored"),
                                        Triple(com.hinnka.mycamera.ml.SpecializedImageRestoreRunner.ID_ZERO_DCE, "Neural Low-Light (Zero-DCE 512)", "Low-light enhanced"),
                                        Triple(com.hinnka.mycamera.ml.SpecializedImageRestoreRunner.ID_DEWARPNET, "Document Unwarp (DewarpNet)", "Unwarped"),
                                    )
                                    galleryAiTools.forEach { (modelId, label, doneLabel) ->
                                        DropdownMenuItem(
                                            text = { Text(label) },
                                            enabled = !isRunningAiRestore && previewBitmap != null,
                                            onClick = {
                                                showMoreMenu = false
                                                val srcBmp = previewBitmap ?: return@DropdownMenuItem
                                                if (!com.hinnka.mycamera.ml.SpecializedImageRestoreRunner.isModelAvailable(context, modelId)) {
                                                    Toast.makeText(context, "Download $label first", Toast.LENGTH_SHORT).show()
                                                    showAiRestoreCatalog = true
                                                    return@DropdownMenuItem
                                                }
                                                isRunningAiRestore = true
                                                aiRestoreScope.launch {
                                                    try {
                                                        val outBmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                                            com.hinnka.mycamera.ml.SpecializedImageRestoreRunner.processImage(context, modelId, srcBmp)
                                                        }
                                                        if (outBmp != null) {
                                                            if (originalBeforeAiBitmap == null) originalBeforeAiBitmap = srcBmp
                                                            pendingAiBitmap = outBmp
                                                            pendingAiTag = modelId
                                                            showingBeforeAi = false
                                                            previewBitmap = outBmp
                                                            Toast.makeText(context, "$doneLabel — tap More → Export AI Edit to save", Toast.LENGTH_SHORT).show()
                                                        } else {
                                                            Toast.makeText(context, "$label returned no output", Toast.LENGTH_SHORT).show()
                                                        }
                                                    } finally {
                                                        isRunningAiRestore = false
                                                    }
                                                }
                                            },
                                            leadingIcon = {
                                                Icon(imageVector = AppIcons.AutoAwesome, contentDescription = null)
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("AI Object Eraser (Brush / MI-GAN 512)") },
                                        enabled = !isRunningAiRestore && previewBitmap != null,
                                        onClick = {
                                            showMoreMenu = false
                                            val id = com.hinnka.mycamera.ml.SpecializedImageRestoreRunner.ID_MIGAN_INPAINT
                                            if (!com.hinnka.mycamera.ml.SpecializedImageRestoreRunner.isModelAvailable(context, id)) {
                                                Toast.makeText(context, "Download MI-GAN 512 first", Toast.LENGTH_SHORT).show()
                                                showAiRestoreCatalog = true
                                                return@DropdownMenuItem
                                            }
                                            showAiBrushEraser = true
                                        },
                                        leadingIcon = {
                                            Icon(imageVector = AppIcons.AutoAwesome, contentDescription = null)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.copy_settings)) },
                                        onClick = {
                                            showMoreMenu = false
                                            viewModel.copyCurrentEditSettings(
                                                editFrameCustomProperties
                                            )
                                            Toast.makeText(
                                                context,
                                                R.string.copy_settings_success,
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = AppIcons.ContentCopy,
                                                contentDescription = null
                                            )
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.paste_settings)) },
                                        onClick = {
                                            showMoreMenu = false
                                            viewModel
                                                .pasteCopiedEditSettingsToCurrentEdit()
                                                ?.let { pastedCustomProperties ->
                                                    editFrameCustomProperties =
                                                        pastedCustomProperties
                                                    Toast.makeText(
                                                        context,
                                                        R.string.paste_settings_success,
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                        },
                                        enabled = hasCopiedEditSettings,
                                        leadingIcon = {
                                            Icon(
                                                imageVector = AppIcons.ContentCopy,
                                                contentDescription = null
                                            )
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.save_as_preset)) },
                                        onClick = {
                                            showMoreMenu = false
                                            cameraViewModel.draftPreset =
                                                viewModel.createPresetFromCurrentEdit(
                                                    cameraViewModel.prepareCurrentSettingsPresetDraft(
                                                        defaultPresetName
                                                    )
                                                )
                                            onCreatePresetClick()
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = AppIcons.Bookmark,
                                                contentDescription = null
                                            )
                                        }
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent
                        ),
                        windowInsets = WindowInsets(0, 0, 0, 0)
                    )
                }
            }

            // 编辑控制区域
            LaunchedEffect(editTab) {
                if (editTab != EDIT_TAB_ADJUSTMENTS) isRecipeScrubbing = false
            }
            val editPanelBgAlpha by animateFloatAsState(
                targetValue = if (isRecipeScrubbing) 0f else 1f,
                animationSpec = tween(140),
                label = "galleryEditPanelBgAlpha",
            )
            val editHeaderAlpha by animateFloatAsState(
                targetValue = if (isRecipeScrubbing) 0.06f else 1f,
                animationSpec = tween(140),
                label = "galleryEditHeaderAlpha",
            )
            AnimatedVisibility(
                visible = shouldShowEditPanel,
                enter = slideInVertically(initialOffsetY = { it }) + expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                val editPanelContent: @Composable () -> Unit = {
                    Column(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(bottom = if (areEditControlsHidden) 4.dp else 16.dp)
                    ) {
                        Box(modifier = Modifier.graphicsLayer { alpha = editHeaderAlpha }) {
                            EditPanelHeader(
                                collapsed = areEditControlsHidden,
                                selectedTab = editTab,
                                isVideo = currentPhoto.isVideo,
                                isRaw = isRaw,
                                scrollState = editTabsScrollState,
                                onTabSelected = { tab ->
                                    if (tab == EDIT_TAB_CROP && editTab != EDIT_TAB_CROP) {
                                        cropPreviewBitmap = null
                                    }
                                    editTab = tab
                                },
                                onToggle = ::toggleEditControls,
                            )
                        }

                        AnimatedVisibility(
                            visible = !areEditControlsHidden,
                            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
                        ) {
                            Column(
                                modifier = Modifier
                                    .padding(
                                        horizontal = if (editTab == EDIT_TAB_ADJUSTMENTS) {
                                            0.dp
                                        } else {
                                            16.dp
                                        }
                                    )
                                    .verticalScroll(editPanelScrollState)
                            ) {
                                when (editTab) {
                                    EDIT_TAB_LUT -> {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        if (currentPhoto.isVideo && videoSourceProfile != null) {
                                            VideoSourceLogSelector(
                                                profile = videoSourceProfile,
                                                detectedFromFile = viewModel.editVideoProfileDetected,
                                                onProfileSelected = viewModel::selectEditVideoSourceProfile,
                                            )
                                        }
                                        LutSelector(
                                            availableLuts = availableLuts,
                                            currentLutId = editLutId ?: "none",
                                            thumbnail = thumbnailBitmap.takeUnless { videoSourceProfile?.isEnabled == true },
                                            onLutSelected = { viewModel.setEditLut(it) },
                                            onManageClick = { onFilterManagementClick(it) },
                                            categoryOrder = categoryOrder,
                                            showHorizontalHeader = false,
                                            pinNoneToCategoryBar = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        if (!currentPhoto.isVideo) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            AiColorMatchRow(
                                                active = PhotoColorMatch.isId(editLutId),
                                                activeReferenceId = activeColorMatchReferenceId
                                                    .takeIf { PhotoColorMatch.isId(editLutId) },
                                                references = colorMatchReferences,
                                                enabled = !isAiColorMatching,
                                                onAddReference = {
                                                    if (viewModel.requireEditPurchase()) {
                                                        colorMatchReferenceLauncher.launch(
                                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                        )
                                                    }
                                                },
                                                onReuseReference = {
                                                    if (viewModel.requireEditPurchase()) {
                                                        pendingColorMatchReference =
                                                            ColorMatchReferenceStore.Source.Saved(it)
                                                    }
                                                },
                                                onDeleteReference = { colorMatchReferenceToDelete = it },
                                                onRemove = { viewModel.setEditLut(null) },
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))
                                        LutIntensitySlider(
                                            intensity = effectiveRecipe.lutIntensity,
                                            onIntensityChange = { intensity ->
                                                viewModel.updatePhotoRecipeParams { current ->
                                                    RecipeParam.LUT_INTENSITY.setValue(current, intensity)
                                                }
                                            },
                                            enabled = editLutId != null,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    EDIT_TAB_FRAME -> {
                                        Spacer(modifier = Modifier.height(16.dp))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = stringResource(R.string.frame),
                                                color = if (isM3) colorScheme.onSurface else Color.White,
                                                style = if (isM3) {
                                                    MaterialTheme.typography.titleMedium
                                                } else {
                                                    LocalTextStyle.current.copy(fontSize = 16.sp)
                                                }
                                            )

                                            val currentFrame = availableFrames.find {
                                                it.id == editFrameId
                                            }
                                            if (currentFrame?.isEditable == true) {
                                                if (isM3) {
                                                    Surface(
                                                        onClick = { onOpenFrameEditor(currentFrame.id) },
                                                        shape = CircleShape,
                                                        color = colorScheme.surfaceContainerHigh,
                                                        contentColor = colorScheme.primary,
                                                        modifier = Modifier.heightIn(min = 36.dp)
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = AppIcons.Tune,
                                                                contentDescription = null,
                                                                tint = colorScheme.primary,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                            Text(
                                                                text = stringResource(R.string.edit),
                                                                color = colorScheme.onSurface,
                                                                style = MaterialTheme.typography.labelMedium
                                                            )
                                                        }
                                                    }
                                                } else {
                                                    Row(
                                                        modifier = Modifier
                                                            .height(28.dp)
                                                            .clip(RoundedCornerShape(14.dp))
                                                            .background(Color.White.copy(alpha = 0.1f))
                                                            .clickable {
                                                                onOpenFrameEditor(currentFrame.id)
                                                            }
                                                            .padding(horizontal = 9.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = AppIcons.Tune,
                                                            contentDescription = null,
                                                            tint = AccentColor,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                        Text(
                                                            text = stringResource(R.string.edit),
                                                            color = Color.White,
                                                            fontSize = 10.sp
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))
                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            state = frameScrollState
                                        ) {
                                            item {
                                                FrameOption(
                                                    name = stringResource(R.string.none),
                                                    isSelected = editFrameId == null,
                                                    onClick = { viewModel.setEditFrame(null) }
                                                )
                                            }
                                            items(availableFrames) { frame ->
                                                FrameOption(
                                                    name = frame.name,
                                                    isSelected = editFrameId == frame.id,
                                                    isCustom = !frame.isBuiltIn,
                                                    isEditable = frame.isEditable,
                                                    onClick = {
                                                        if (editFrameId == frame.id) {
                                                            if (frame.isEditable) {
                                                                onOpenFrameEditor(frame.id)
                                                            }
                                                        } else {
                                                            viewModel.setEditFrame(frame.id)
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    EDIT_TAB_ADJUSTMENTS -> {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        val applyEffectsToVideo by viewModel.editApplyEffectsToVideo.collectAsState()
                                        val canSyncAdjustmentsToLut = editLutId != null && !PhotoColorMatch.isId(editLutId)

                                        ColorRecipePanel(
                                            currentParams = effectiveRecipe,
                                            onParamChange = { param, value ->
                                                viewModel.updatePhotoRecipeParams { current ->
                                                    param.setValue(current, value)
                                                }
                                            },
                                            onParamsChange = { params ->
                                                viewModel.updatePhotoRecipeParams(displayed = effectiveRecipe, params = params)
                                            },
                                            onRemarksChange = { remarks ->
                                                viewModel.updatePhotoRecipeParams { current ->
                                                    current.copy(remarks = remarks)
                                                }
                                            },
                                            onCurveChange = { channel, points ->
                                                viewModel.updatePhotoRecipeParams { current ->
                                                    when (channel) {
                                                        CurveChannel.MASTER -> current.copy(masterCurvePoints = points)
                                                        CurveChannel.RED -> current.copy(redCurvePoints = points)
                                                        CurveChannel.GREEN -> current.copy(greenCurvePoints = points)
                                                        CurveChannel.BLUE -> current.copy(blueCurvePoints = points)
                                                    }
                                                }
                                            },
                                            onResetAll = viewModel::resetPhotoRecipeParams,
                                            imageHistogram = imageHistogram,
                                            currentEffects = effectiveRecipe.toEffectParams(),
                                            onEffectsChange = { effects ->
                                                viewModel.updatePhotoRecipeParams(
                                                    displayed = effectiveRecipe,
                                                    params = effects.applyTo(effectiveRecipe)
                                                )
                                            },
                                            headerControls = if (
                                                canSyncAdjustmentsToLut || currentPhoto.isMotionPhoto
                                            ) {
                                                {
                                                    Row(
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        if (canSyncAdjustmentsToLut) {
                                                            CompactToggleChip(
                                                                title = stringResource(
                                                                    R.string.edit_sync_lut_recipe
                                                                ),
                                                                checked = syncAdjustmentsToLut,
                                                                onCheckedChange = viewModel::setSyncAdjustmentsToLut
                                                            )
                                                        }

                                                        if (currentPhoto.isMotionPhoto) {
                                                            CompactToggleChip(
                                                                title = stringResource(
                                                                    R.string.settings_use_live_photo
                                                                ),
                                                                checked = applyEffectsToVideo,
                                                                onCheckedChange = {
                                                                    viewModel.setApplyEffectsToVideo(it)
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                            } else {
                                                null
                                            },
                                            containerColor = Color.Transparent,
                                            onScrubbingChange = { isRecipeScrubbing = it },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    EDIT_TAB_DETAIL -> {
                                        Spacer(modifier = Modifier.height(16.dp))
                                        if (!currentPhoto.isVideo) {
                                            val isAiDenoising by viewModel.isAiDenoising.collectAsState()
                                            val aiDenoiseProgress by viewModel.aiDenoiseProgress.collectAsState()

                                            SwitchSettingItem(
                                                title = stringResource(R.string.ai_denoise_title),
                                                description = if (isAiDenoising) stringResource(
                                                    R.string.ai_denoise_processing,
                                                    aiDenoiseProgress * 100
                                                ) else stringResource(R.string.ai_denoise_description),
                                                checked = editAiDenoiseEnabled,
                                                isVip = true,
                                                onCheckedChange = { enabled ->
                                                    if (isAiDenoising) return@SwitchSettingItem
                                                    if (enabled && !viewModel.requireEditPurchase()) {
                                                        return@SwitchSettingItem
                                                    }
                                                    viewModel.setAiDenoiseEnabled(enabled)
                                                    if (enabled) {
                                                        if (AiDenoiseModelManager.isInstalled(context)) {
                                                            startAiDenoise()
                                                        } else {
                                                            pendingAiDenoise = true
                                                        }
                                                    } else {
                                                        viewModel.resetAiDenoise(photo = currentEditSourcePhoto) { success ->
                                                            if (!success) {
                                                                viewModel.revertAiDenoiseEnabled()
                                                                showAiDenoiseFailure()
                                                            }
                                                        }
                                                    }
                                                }
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            // 细节处理调整 (锐化, 降噪, 杂色降噪)
                                            val aperture = editComputationalAperture
                                            val bokehEnabled = aperture != null && aperture > 0f
                                            val canAdjustBokeh = isPurchased && isDepthModelInstalled && bokehEnabled
                                            DepthModelSelector(
                                                selectedModel = editDepthModel,
                                                models = availableDepthModels,
                                                onModelSelected = { requestDepthModel(it) },
                                                onDeleteModel = { depthModelToDelete = it },
                                                onImport = {
                                                    if (viewModel.requireEditPurchase()) {
                                                        depthImportPhotoId = currentPhoto.id
                                                        depthImportSourceId = currentEditSourcePhoto.id
                                                        depthModelImportUri = null
                                                        depthModelImportLauncher.launch(arrayOf("*/*"))
                                                    }
                                                },
                                                enabled = !isSaving && !deletingDepthModel,
                                            )
                                            if (isSelectedImportedModelUnavailable) {
                                                Text(
                                                    text = stringResource(R.string.depth_model_unavailable),
                                                    color = MaterialTheme.colorScheme.error,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    modifier = Modifier.padding(bottom = 8.dp),
                                                )
                                            }
                                            ApertureScaleSettingItem(
                                                title = stringResource(
                                                    R.string.gallery_large_aperture_blur_title
                                                ),
                                                description = stringResource(
                                                    R.string.gallery_large_aperture_blur_description
                                                ),
                                                value = aperture ?: DEFAULT_COMPUTATIONAL_APERTURE,
                                                onValueChange = viewModel::setComputationalAperture,
                                                toggleValue = bokehEnabled,
                                                enabled = canAdjustBokeh,
                                                isVip = true,
                                                onToggleChange = { checked ->
                                                    if (checked) {
                                                        if (!viewModel.requireEditPurchase()) {
                                                            return@ApertureScaleSettingItem
                                                        }
                                                        val requestedAperture = aperture
                                                            ?.takeIf { it > 0f }
                                                            ?: DEFAULT_COMPUTATIONAL_APERTURE
                                                        requestDepthModel(editDepthModel, requestedAperture)
                                                    } else {
                                                        pendingDepthModel = null
                                                        viewModel.setComputationalAperture(null)
                                                    }
                                                }
                                            )
                                            if (canAdjustBokeh) {
                                                BokehStyleSelector(
                                                    selectedStyle = editBokehStyle,
                                                    onStyleSelected = viewModel::setBokehStyle,
                                                )
                                            }
                                        }
                                        SliderSettingItem(
                                            title = stringResource(R.string.settings_noise_reduction),
                                            value = editNoiseReduction,
                                            valueRange = DenoiseStrength.valueRange,
                                            resetValue = 0f,
                                            onValueChange = { viewModel.setNoiseReduction(it) },
                                            onValueChangeFinished = {
                                                if (viewModel.hasAppliedAiDenoise()) {
                                                    // Luma noise reduction runs on the AI output.
                                                    if (isRaw) {
                                                        viewModel.persistCurrentRawEditMetadata(currentEditSourcePhoto) { success ->
                                                            if (success) viewModel.refreshPhotonDenoiseBase(currentEditSourcePhoto)
                                                        }
                                                    } else {
                                                        viewModel.refreshPhotonDenoiseBase(currentEditSourcePhoto)
                                                    }
                                                } else if (isRaw) {
                                                    viewModel.persistCurrentRawEditMetadata(currentEditSourcePhoto) { success ->
                                                        if (success) requestRawPreviewRefresh()
                                                    }
                                                } else {
                                                    viewModel.refreshPhotonDenoiseBase(currentEditSourcePhoto)
                                                }
                                            }
                                        )
                                        SliderSettingItem(
                                            title = stringResource(R.string.settings_chroma_noise_reduction),
                                            value = editChromaNoiseReduction,
                                            valueRange = DenoiseStrength.valueRange,
                                            resetValue = 0f,
                                            enabled = isPurchased || !editAiDenoiseEnabled,
                                            onValueChange = { viewModel.setChromaNoiseReduction(it) },
                                            onValueChangeFinished = {
                                                if (viewModel.hasAppliedAiDenoise()) {
                                                    if (!viewModel.requireEditPurchase()) return@SliderSettingItem
                                                    // Color noise is reduced before AI denoise: run AI denoise again.
                                                    if (isRaw) {
                                                        viewModel.persistCurrentRawEditMetadata(currentEditSourcePhoto) { success ->
                                                            if (success) startAiDenoise()
                                                        }
                                                    } else {
                                                        startAiDenoise()
                                                    }
                                                } else if (isRaw) {
                                                    viewModel.persistCurrentRawEditMetadata(currentEditSourcePhoto) { success ->
                                                        if (success) requestRawPreviewRefresh()
                                                    }
                                                } else {
                                                    viewModel.refreshPhotonDenoiseBase(currentEditSourcePhoto)
                                                }
                                            }
                                        )
                                        if (isRaw) {
                                            val sourceCustomProps = currentEditSourcePhoto.metadata?.customProperties.orEmpty()
                                            val mgcTuning = remember(sourceCustomProps) {
                                                RawMgcTuningSnr.read(sourceCustomProps)
                                            }
                                            val photoLumaScope = LumaDenoiseScope.RAW_MAX
                                            val photoDenoiseSnr = remember(sourceCustomProps) {
                                                RawMgcTuningSnr.readDenoiseSnr(sourceCustomProps)
                                            }
                                            val photoSensorGroup = mgcTuning?.photonSensorSizeGroup
                                            val defaultPhotoLumaCurve = remember(photoSensorGroup, photoLumaScope) {
                                                RawLumaDenoiseCurve.fromProfile(
                                                    RawTuningConfiguration.bundled.imagingForLens(null, photoSensorGroup).profile,
                                                    photoLumaScope,
                                                )
                                            }
                                            val currentPhotoLumaCurve = remember(
                                                editRawImagingTuningJson,
                                                photoSensorGroup,
                                                photoLumaScope,
                                            ) {
                                                val profile = editRawImagingTuningJson?.let { json ->
                                                    runCatching { RawTuningImagingCodec.parse(json) }.getOrNull()
                                                } ?: RawTuningConfiguration.bundled.imagingForLens(null, photoSensorGroup).profile
                                                RawLumaDenoiseCurve.fromProfile(profile, photoLumaScope)
                                            }
                                            LumaDenoiseCurveDetailEditor(
                                                curve = currentPhotoLumaCurve,
                                                defaultCurve = defaultPhotoLumaCurve,
                                                activeSnr = photoDenoiseSnr,
                                                stateKey = "${currentEditSourcePhoto.id}_$photoLumaScope",
                                                enabled = isPurchased || !editAiDenoiseEnabled,
                                                onCommitCurve = { updatedCurve ->
                                                    val nextJson = RawLumaDenoiseCurve.patchPhotoImagingSnapshot(
                                                        currentSnapshotJson = editRawImagingTuningJson,
                                                        sensorSizeGroup = photoSensorGroup,
                                                        scope = photoLumaScope,
                                                        updatedCurve = updatedCurve,
                                                    )
                                                    viewModel.setRawImagingTuningJson(nextJson)
                                                    viewModel.persistCurrentRawEditMetadata(currentEditSourcePhoto) { success ->
                                                        if (success) requestRawPreviewRefresh()
                                                    }
                                                },
                                            )
                                        }
                                    }
                                    EDIT_TAB_RAW -> {
                                        RawEditPanel(
                                            selectedDcpId = editRawDcpId,
                                            selectedCalibrationDcpId = editRawCalibrationDcpId,
                                            availableDcps = availableDcps,
                                            selectedBaselineLutId = editRawBaselineLutId,
                                            onSelectBaselineLut = { lutId ->
                                                viewModel.saveRawBaselineLutSelection(currentEditSourcePhoto, lutId) {
                                                    requestRawPreviewRefresh()
                                                }
                                            },
                                            onEditBaselineRecipe = { lutId ->
                                                baselineLutEditId = lutId
                                                showBaselineLutEditSheet = true
                                            },
                                            availableLuts = availableLuts,
                                            thumbnail = previewBitmap,
                                            rawExposureCompensation = editRawExposureCompensation,
                                            rawAdaptiveExposureMode = editRawToneMappingParameters.adaptiveExposureMode,
                                            rawHighlightsAdjustment = editRawHighlightsAdjustment,
                                            rawShadowsAdjustment = editRawShadowsAdjustment,
                                            rawBlackPointCorrection = editRawBlackPointCorrection,
                                            rawWhitePointCorrection = editRawWhitePointCorrection,
                                            rawBlackLevelMode = editRawBlackLevelMode,
                                            rawCustomBlackLevel = editRawCustomBlackLevel,
                                            rawWhiteLevelMode = editRawWhiteLevelMode,
                                            rawCustomWhiteLevel = editRawCustomWhiteLevel,
                                            rawCfaCorrectionMode = editRawCfaCorrectionMode,
                                            rawRenderingEngine = editRawColorEngine,
                                            rawToneMappingParameters = editRawToneMappingParameters,
                                            spectralFilmSelection = editRawSpectralFilmStock?.let { stock ->
                                                SpectralFilmSelection(
                                                    id = stock,
                                                    tuning = editRawSpectralFilmTuning
                                                )
                                            },
                                            spectralFilmPrint = editRawSpectralFilmPrint,
                                            onSelectDcp = { dcpId ->
                                                viewModel.saveRawDcpSelection(currentEditSourcePhoto, dcpId) {
                                                    requestRawPreviewRefresh()
                                                }
                                            },
                                            onSelectCalibrationDcp = { calibrationDcpId ->
                                                viewModel.saveRawCalibrationDcpSelection(
                                                    currentEditSourcePhoto,
                                                    calibrationDcpId,
                                                ) {
                                                    requestRawPreviewRefresh()
                                                }
                                            },
                                            onImportDcp = { targetRole ->
                                                pendingImportDcpRole = targetRole
                                                rawDcpLauncher.launch(arrayOf("*/*"))
                                            },
                                            onDeleteDcp = { dcp ->
                                                val isDeletingSelectedDcp =
                                                    editRawDcpId == dcp.id || editRawCalibrationDcpId == dcp.id
                                                viewModel.deleteRawDcp(currentEditSourcePhoto, dcp.id) { success ->
                                                    Toast.makeText(
                                                        context,
                                                        if (success) R.string.raw_dcp_delete_success else R.string.raw_dcp_delete_failed,
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                    if (success && isDeletingSelectedDcp) {
                                                        requestRawPreviewRefresh()
                                                    }
                                                }
                                            },
                                            hncsFilmCurveMode = editRawHncsFilmCurveMode,
                                            onHncsFilmCurveModeChange = { mode ->
                                                viewModel.saveRawHncsFilmCurveMode(
                                                    currentEditSourcePhoto,
                                                    mode
                                                ) {
                                                    requestRawPreviewRefresh()
                                                }
                                            },
                                            onRawExposureCompensationChange = {
                                                viewModel.saveRawExposureCompensationValue(currentEditSourcePhoto, it)
                                            },
                                            onRawExposureCompensationReset = {
                                                viewModel.resetRawExposureCompensationValue(currentEditSourcePhoto) { success ->
                                                    if (success) requestRawPreviewRefresh()
                                                }
                                            },
                                            onRawAdaptiveExposureModeChange = { mode ->
                                                val activeEmbeddedHasPgtm = embeddedDngProfileUiState.options
                                                    .firstOrNull { it.id == activeEmbeddedDngProfileId }
                                                    ?.hasProfileGainTableMap == true
                                                viewModel.selectRawAdaptiveExposureModeForEdit(
                                                    mode = mode,
                                                    activeEmbeddedHasPgtm = activeEmbeddedHasPgtm,
                                                )
                                                viewModel.persistCurrentRawEditMetadata(
                                                    currentEditSourcePhoto
                                                ) { success ->
                                                    if (success) {
                                                        requestRawPreviewRefresh(
                                                            forceRegeneratePhotonPgtm = mode.generatesProfileGainTableMap,
                                                        )
                                                    }
                                                }
                                            },
                                            onRawHighlightsAdjustmentChange = {
                                                viewModel.saveRawHighlightsAdjustmentValue(currentEditSourcePhoto, it)
                                            },
                                            onRawShadowsAdjustmentChange = {
                                                viewModel.saveRawShadowsAdjustmentValue(currentEditSourcePhoto, it)
                                            },
                                            onRawBlackPointCorrectionChange = {
                                                viewModel.saveRawBlackPointCorrectionValue(currentEditSourcePhoto, it)
                                            },
                                            onRawWhitePointCorrectionChange = {
                                                viewModel.saveRawWhitePointCorrectionValue(currentEditSourcePhoto, it)
                                            },
                                            onRawBlackLevelModeChange = {
                                                viewModel.saveRawBlackLevelMode(currentEditSourcePhoto, it) {
                                                    requestRawPreviewRefresh()
                                                }
                                            },
                                            onRawCustomBlackLevelChange = {
                                                viewModel.saveRawCustomBlackLevel(currentEditSourcePhoto, it) {
                                                    requestRawPreviewRefresh()
                                                }
                                            },
                                            onRawWhiteLevelModeChange = {
                                                viewModel.saveRawWhiteLevelMode(currentEditSourcePhoto, it) {
                                                    requestRawPreviewRefresh()
                                                }
                                            },
                                            onRawCustomWhiteLevelChange = {
                                                viewModel.saveRawCustomWhiteLevel(currentEditSourcePhoto, it) {
                                                    requestRawPreviewRefresh()
                                                }
                                            },
                                            onRawCfaCorrectionModeChange = {
                                                viewModel.saveRawCfaCorrectionMode(currentEditSourcePhoto, it) {
                                                    requestRawPreviewRefresh()
                                                }
                                            },
                                            onRawColorEngineChange = {
                                                viewModel.saveRawColorEngine(currentEditSourcePhoto, it) {
                                                    requestRawPreviewRefresh()
                                                }
                                            },
                                            onRawToneMappingParametersChange = {
                                                viewModel.saveRawToneMappingParameters(currentEditSourcePhoto, it)
                                            },
                                            embeddedDngProfiles = embeddedDngProfileUiState.options,
                                            selectedEmbeddedDngProfileId = activeEmbeddedDngProfileId,
                                            onSelectEmbeddedDngProfile = { profile ->
                                                viewModel.selectRawEmbeddedDngProfileForEdit(
                                                    profileId = profile.id,
                                                    hasProfileGainTableMap =
                                                        profile.hasProfileGainTableMap,
                                                )
                                            },
                                            onSpectralFilmSelectionChange = {
                                                viewModel.saveRawSpectralFilmSelection(currentEditSourcePhoto, it) {
                                                    requestRawPreviewRefresh()
                                                }
                                            },
                                            onSpectralFilmPrintChange = {
                                                viewModel.saveRawSpectralFilmPrint(currentEditSourcePhoto, it) {
                                                    requestRawPreviewRefresh()
                                                }
                                            },
                                            // The panel ends every Fotufilm change with onAdjustmentEnd, which persists it.
                                            fotufilmDocument = editRawFotufilmDocument,
                                            onFotufilmDocumentChange = { viewModel.editRawFotufilmDocument.value = it },
                                            onAdjustmentStart = { },
                                            onAdjustmentEnd = {
                                                viewModel.persistCurrentRawEditMetadata(currentEditSourcePhoto) {
                                                    requestRawPreviewRefresh()
                                                }
                                            },
                                            onOpenBaselineLutSheet = {
                                                showRawBaselineLutSelectorSheet = true
                                            },
                                            showAdaptiveExposureControl = true,
                                            showDngMetadataControls = true,
                                            contentMode = RawEditPanelContentMode.FULL,
                                            compactLayout = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        SwitchSettingItem(
                                            title = stringResource(R.string.settings_raw_lens_shading_correction),
                                            description = stringResource(R.string.settings_raw_lens_shading_correction_description),
                                            checked = editRawLensShadingCorrectionEnabled,
                                            onCheckedChange = { enabled ->
                                                viewModel.saveRawLensShadingCorrectionEnabled(
                                                    currentEditSourcePhoto,
                                                    enabled
                                                ) { success ->
                                                    if (success) requestRawPreviewRefresh()
                                                }
                                            }
                                        )
                                    }
                                    EDIT_TAB_CROP -> {
                                        if (!currentPhoto.isVideo) {
                                            // 裁剪编辑
                                            val availablePhotoAspectRatios by cameraViewModel.availablePhotoAspectRatios.collectAsState()
                                            CropEditPanel(
                                                selectedOption = editCropAspectOption,
                                                onOptionSelected = { viewModel.setCropAspectOption(it) },
                                                straightenDegrees = editStraightenDegrees,
                                                onStraightenDegreesChanged = {
                                                    viewModel.setStraightenDegrees(it)
                                                },
                                                isHorizontallyMirrored = editMirrorHorizontal,
                                                onRotate = {
                                                    cropPreviewBitmap = null
                                                    viewModel.rotateEditClockwise()
                                                },
                                                onMirrorHorizontal = {
                                                    cropPreviewBitmap = null
                                                    viewModel.toggleEditHorizontalMirror()
                                                },
                                                availableRatios = availablePhotoAspectRatios,
                                                imageWidth = cropPreviewBitmap?.width ?: 1,
                                                imageHeight = cropPreviewBitmap?.height ?: 1
                                            )
                                        }
                                    }
                                    EDIT_TAB_AI -> {
                                        if (!currentPhoto.isVideo) {
                                            GalleryAiEditPanel(
                                                appliedSteps = appliedAiSteps,
                                                isRunning = isRunningAiRestore,
                                                runningLabel = runningAiLabel,
                                                hasCompare = originalBeforeAiBitmap != null && pendingAiBitmap != null,
                                                isComparing = showAiSplitSlider,
                                                onToggleCompare = {
                                                    if (originalBeforeAiBitmap != null && pendingAiBitmap != null) {
                                                        showAiSplitSlider = !showAiSplitSlider
                                                    }
                                                },
                                                onUndoLast = {
                                                    if (aiUndoStack.isNotEmpty()) {
                                                        val (prevBmp, prevLabel) = aiUndoStack.removeAt(aiUndoStack.lastIndex)
                                                        if (appliedAiSteps.isNotEmpty()) appliedAiSteps.removeAt(appliedAiSteps.lastIndex)
                                                        previewBitmap = prevBmp
                                                        showingBeforeAi = false
                                                        if (appliedAiSteps.isEmpty()) {
                                                            pendingAiBitmap = null
                                                            originalBeforeAiBitmap = null
                                                            pendingAiTag = null
                                                            showAiSplitSlider = false
                                                        } else {
                                                            pendingAiBitmap = prevBmp
                                                        }
                                                        Toast.makeText(context, "Undid $prevLabel", Toast.LENGTH_SHORT).show()
                                                    } else if (originalBeforeAiBitmap != null) {
                                                        previewBitmap = originalBeforeAiBitmap
                                                        appliedAiSteps.clear()
                                                        pendingAiBitmap = null
                                                        originalBeforeAiBitmap = null
                                                        pendingAiTag = null
                                                        showAiSplitSlider = false
                                                    }
                                                },
                                                onClearAll = {
                                                    originalBeforeAiBitmap?.let { previewBitmap = it }
                                                    aiUndoStack.clear()
                                                    appliedAiSteps.clear()
                                                    pendingAiBitmap = null
                                                    originalBeforeAiBitmap = null
                                                    pendingAiTag = null
                                                    showingBeforeAi = false
                                                    showAiSplitSlider = false
                                                    aiRestoreScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                                        com.hinnka.mycamera.gallery.GalleryAiEditStore.clearEditedLayer(context, currentEditSourcePhoto.id)
                                                    }
                                                    Toast.makeText(context, "AI edits cleared", Toast.LENGTH_SHORT).show()
                                                },
                                                onOpenLocalMasks = { showLocalMasksDialog = true },
                                                onOpenCatalog = { showAiRestoreCatalog = true },
                                                onOpenBrushEraser = { showAiBrushEraser = true },
                                                onRunTool = { toolId, label, block ->
                                                    val srcBmp = pendingAiBitmap ?: previewBitmap ?: return@GalleryAiEditPanel
                                                    isRunningAiRestore = true
                                                    runningAiLabel = label
                                                    aiRestoreScope.launch {
                                                        try {
                                                            val outBmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                                                block(srcBmp)
                                                            }
                                                            if (outBmp != null) {
                                                                if (originalBeforeAiBitmap == null) originalBeforeAiBitmap = srcBmp
                                                                aiUndoStack.add(srcBmp to label)
                                                                if (aiUndoStack.size > 5) aiUndoStack.removeAt(0)
                                                                appliedAiSteps.add(label)
                                                                pendingAiBitmap = outBmp
                                                                pendingAiTag = toolId
                                                                showingBeforeAi = false
                                                                previewBitmap = outBmp
                                                                Toast.makeText(
                                                                    context,
                                                                    "$label applied (${appliedAiSteps.size} stacked) — tap ✓ then Export in Gallery",
                                                                    Toast.LENGTH_SHORT
                                                                ).show()
                                                            } else {
                                                                Toast.makeText(context, "$label returned no output", Toast.LENGTH_SHORT).show()
                                                            }
                                                        } finally {
                                                            isRunningAiRestore = false
                                                            runningAiLabel = null
                                                        }
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (isM3) {
                    val m3PanelShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                    Surface(
                        color = colorScheme.surfaceContainerLow.copy(alpha = editPanelBgAlpha),
                        contentColor = colorScheme.onSurface,
                        shape = m3PanelShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = EditPanelMaxHeight)
                            .onSizeChanged { editPanelHeightPx = it.height }
                    ) {
                        editPanelContent()
                    }
                } else {
                    LiquidGlassSurface(
                        backdrop = previewBackdrop,
                        cornerRadius = EditPanelCornerRadius,
                        openBottomEdge = true,
                        style = EditPanelGlassStyle,
                        backgroundAlpha = { editPanelBgAlpha },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = EditPanelMaxHeight)
                            .onSizeChanged { editPanelHeightPx = it.height }
                            .clip(EditPanelShape)
                    ) {
                        editPanelContent()
                    }
                }
            }
        }
    }

    if (isBaselineLutEditSheetVisible) {
        LutEditBottomSheet(
            lutId = baselineLutEditId!!,
            editorTarget = LutEditorTarget.BASELINE_RAW,
            imageHistogram = imageHistogram,
            onDismiss = {
                showBaselineLutEditSheet = false
                showRawBaselineLutSelectorSheet = true
            }
        )
    }

    if (showRawBaselineLutSelectorSheet) {
        RawBaselineColorCorrectionBottomSheet(
            selectedLutId = editRawBaselineLutId,
            availableLuts = availableLuts,
            thumbnail = thumbnailBitmap,
            onSelectLut = { lutId ->
                viewModel.saveRawBaselineLutSelection(currentEditSourcePhoto, lutId)
            },
            onEditRecipe = { lutId ->
                baselineLutEditId = lutId
                showRawBaselineLutSelectorSheet = false
                showBaselineLutEditSheet = true
            },
            onDismiss = {
                showRawBaselineLutSelectorSheet = false
            }
        )
    }

    if (showPaymentDialog) {
        val activity = context.findActivity()
        PaymentDialog(
            onDismiss = { viewModel.showPaymentDialog = false },
            onPurchase = {
                if (activity != null) {
                    viewModel.purchase(activity)
                }
                viewModel.showPaymentDialog = false
            }
        )
    }

    // AI color match: download the model first if needed, then run once it is Ready.
    LaunchedEffect(isPurchased, pendingColorMatchReference, colorFmModelState) {
        val reference = pendingColorMatchReference ?: return@LaunchedEffect
        if (!isPurchased) {
            pendingColorMatchReference = null
            return@LaunchedEffect
        }
        if (colorFmModelState !is HfModelState.Ready) return@LaunchedEffect
        pendingColorMatchReference = null
        val photo = editSourcePhoto ?: return@LaunchedEffect
        viewModel.applyAiColorMatch(photo, reference) { success ->
            if (!success) {
                Toast.makeText(context, R.string.ai_color_match_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }
    if (isPurchased && pendingColorMatchReference != null && colorFmModelState !is HfModelState.Ready) {
        var colorFmModelSource by remember { mutableStateOf(HfModelSource.preferred(context)) }
        HfModelDownloadDialog(
            title = stringResource(R.string.ai_color_match_model_title),
            description = stringResource(R.string.ai_color_match_model_description),
            state = colorFmModelState,
            source = colorFmModelSource,
            onSourceChange = { colorFmModelSource = it },
            onDownload = { ColorFmModelManager.download(context, colorFmModelSource) },
            onDismiss = { pendingColorMatchReference = null }
        )
    }
    colorMatchReferenceToDelete?.let { reference ->
        AlertDialog(
            onDismissRequest = { colorMatchReferenceToDelete = null },
            title = { Text(stringResource(R.string.ai_color_match_delete_reference_title)) },
            text = { Text(stringResource(R.string.ai_color_match_delete_reference_message)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteColorMatchReference(reference.id)
                    colorMatchReferenceToDelete = null
                }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { colorMatchReferenceToDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
    if (isAiColorMatching) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.ai_color_match_action)) },
            text = {
                Column {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(stringResource(R.string.ai_color_match_progress))
                }
            },
            confirmButton = {}
        )
    }

    if (isPurchased && pendingAiDenoise) {
        var aiDenoiseModelSource by remember { mutableStateOf(HfModelSource.preferred(context)) }
        HfModelDownloadDialog(
            title = stringResource(R.string.ai_denoise_model_title),
            description = stringResource(R.string.ai_denoise_model_description),
            state = aiDenoiseModelState,
            source = aiDenoiseModelSource,
            onSourceChange = { aiDenoiseModelSource = it },
            onDownload = { AiDenoiseModelManager.download(context, aiDenoiseModelSource) },
            onDismiss = {
                pendingAiDenoise = false
                viewModel.revertAiDenoiseEnabled()
            }
        )
    }

    if (showAiRestoreCatalog) {
        com.hinnka.mycamera.ui.components.AiModelCatalogDialog(
            onDismiss = { showAiRestoreCatalog = false },
        )
    }

    if (showEditVersionsDialog) {
        val activePhotoId = editSourcePhoto?.id
        if (activePhotoId != null) {
            GalleryEditVersionsDialog(
                context = context,
                photoId = activePhotoId,
                currentSnapshotJson = {
                    org.json.JSONObject()
                        .put("tag", pendingAiTag ?: "current")
                        .put("showingBefore", showingBeforeAi)
                        .put("savedAt", System.currentTimeMillis())
                        .toString()
                },
                onApplyVersion = { ver ->
                    runCatching {
                        val obj = org.json.JSONObject(ver.snapshotJson)
                        val tag = obj.optString("tag").takeIf { it.isNotBlank() && it != "current" }
                        pendingAiTag = tag
                        showingBeforeAi = obj.optBoolean("showingBefore", false)
                    }
                    Toast.makeText(context, "Restored version: ${ver.name}", Toast.LENGTH_SHORT).show()
                    showEditVersionsDialog = false
                },
                onDismiss = { showEditVersionsDialog = false },
            )
        }
    }

    if (showLocalMasksDialog) {
        val activePhotoId = editSourcePhoto?.id
        if (activePhotoId != null) {
            GalleryLocalMaskDialog(
                context = context,
                photoId = activePhotoId,
                onApplyProject = { proj ->
                    val baseBmp = pendingAiBitmap ?: previewBitmap ?: return@GalleryLocalMaskDialog
                    if (proj.adjustments.isEmpty()) {
                        return@GalleryLocalMaskDialog
                    }
                    aiRestoreScope.launch {
                        val masked = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            com.hinnka.mycamera.gallery.LocalAdjustmentApplier.apply(baseBmp, proj)
                        }
                        if (originalBeforeAiBitmap == null) originalBeforeAiBitmap = baseBmp
                        aiUndoStack.add(baseBmp to "Local Masks")
                        if (aiUndoStack.size > 5) aiUndoStack.removeAt(0)
                        appliedAiSteps.add("Local Masks")
                        pendingAiBitmap = masked
                        pendingAiTag = "local_masks"
                        showingBeforeAi = false
                        previewBitmap = masked
                    }
                },
                onDismiss = { showLocalMasksDialog = false },
            )
        }
    }

    if (showProColorGradingSheet) {
        val gradeSource = previewBitmap
        if (gradeSource != null && !gradeSource.isRecycled) {
            ProColorGradingSheet(
                sourceBitmap = gradeSource,
                onDismiss = { showProColorGradingSheet = false },
                onApply = { gradeParams ->
                    showProColorGradingSheet = false
                    if (gradeParams.isIdentity()) return@ProColorGradingSheet
                    isRunningAiRestore = true
                    aiRestoreScope.launch {
                        try {
                            val outBmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                com.hinnka.mycamera.processor.ProColorGradingProcessor.apply(gradeSource, gradeParams)
                            }
                            if (originalBeforeAiBitmap == null) originalBeforeAiBitmap = gradeSource
                            aiUndoStack.add(gradeSource to "Pro Color Grade")
                            if (aiUndoStack.size > 5) aiUndoStack.removeAt(0)
                            appliedAiSteps.add("Pro Color Grade")
                            pendingAiBitmap = outBmp
                            pendingAiTag = "pro_color_grade"
                            showingBeforeAi = false
                            previewBitmap = outBmp
                            Toast.makeText(context, "Color Grade applied — tap ✓ then Export", Toast.LENGTH_SHORT).show()
                        } finally {
                            isRunningAiRestore = false
                        }
                    }
                },
            )
        } else {
            showProColorGradingSheet = false
        }
    }
    if (showAiSplitSlider) {
        val beforeBmp = originalBeforeAiBitmap
        val afterBmp = pendingAiBitmap
        if (beforeBmp != null && afterBmp != null) {
            GalleryAiBeforeAfterSlider(
                beforeBitmap = beforeBmp,
                afterBitmap = afterBmp,
                appliedSteps = appliedAiSteps,
                onExport = {
                    val tag = pendingAiTag ?: "ai_edit"
                    showAiSplitSlider = false
                    isRunningAiRestore = true
                    aiRestoreScope.launch {
                        try {
                            val saved = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                val tmp = java.io.File.createTempFile("scam_${tag}_", ".jpg", context.cacheDir)
                                try {
                                    val ok = tmp.outputStream().use { afterBmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 96, it) }
                                    ok && com.hinnka.mycamera.utils.PublicExportHelper.saveJpegFileToGallery(context, tmp, "scam_${tag}_${System.currentTimeMillis()}.jpg") != null
                                } finally {
                                    if (tmp.exists()) tmp.delete()
                                }
                            }
                            Toast.makeText(context, if (saved) "Exported to DCIM/Scam" else "Export failed", Toast.LENGTH_SHORT).show()
                        } finally {
                            isRunningAiRestore = false
                        }
                    }
                },
                onDiscard = {
                    showAiSplitSlider = false
                    previewBitmap = beforeBmp
                    pendingAiBitmap = null
                    originalBeforeAiBitmap = null
                    pendingAiTag = null
                    showingBeforeAi = false
                    aiUndoStack.clear()
                    appliedAiSteps.clear()
                    aiRestoreScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        com.hinnka.mycamera.gallery.GalleryAiEditStore.clearEditedLayer(context, currentEditSourcePhoto.id)
                    }
                    Toast.makeText(context, "AI edit discarded", Toast.LENGTH_SHORT).show()
                },
                onDone = { showAiSplitSlider = false },
            )
        } else {
            showAiSplitSlider = false
        }
    }

    if (showAiBrushEraser) {
        val srcBmp = previewBitmap
        if (srcBmp != null) {
            GalleryAiBrushEraserOverlay(
                sourceBitmap = srcBmp,
                onCancel = { showAiBrushEraser = false },
                onApplyMask = { maskBmp ->
                    showAiBrushEraser = false
                    isRunningAiRestore = true
                    aiRestoreScope.launch {
                        try {
                            val outBmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                try {
                                    com.hinnka.mycamera.ml.SpecializedImageRestoreRunner.inpaint(context, srcBmp, maskBmp)
                                } finally {
                                    if (!maskBmp.isRecycled) maskBmp.recycle()
                                }
                            }
                            if (outBmp != null) {
                                if (originalBeforeAiBitmap == null) originalBeforeAiBitmap = srcBmp
                                aiUndoStack.add(srcBmp to "Object Eraser")
                                if (aiUndoStack.size > 5) aiUndoStack.removeAt(0)
                                appliedAiSteps.add("Object Eraser")
                                pendingAiBitmap = outBmp
                                pendingAiTag = "migan_erase"
                                showingBeforeAi = false
                                previewBitmap = outBmp
                                showAiSplitSlider = true
                                Toast.makeText(context, "Object erased — drag slider to compare", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "MI-GAN returned no output", Toast.LENGTH_SHORT).show()
                            }
                        } finally {
                            isRunningAiRestore = false
                        }
                    }
                },
            )
        } else {
            showAiBrushEraser = false
        }
    }

    val modelImportUri = depthModelImportUri
    if (isPurchased && modelImportUri != null && currentPhoto.id == depthImportPhotoId &&
        currentEditSourcePhoto.id == depthImportSourceId
    ) {
        val photoId = depthImportPhotoId
        val sourceId = depthImportSourceId
        DepthModelImportDialog(
            uri = modelImportUri,
            onDismiss = { depthModelImportUri = null },
            onImported = { model ->
                depthModelImportUri = null
                val activePhoto = viewModel.currentPhotos.value.getOrNull(viewModel.currentPhotoIndex)
                val activeSource = activePhoto?.relatedPhoto ?: activePhoto
                if (activePhoto?.id == photoId && activeSource?.id == sourceId && viewModel.isPurchased.value) {
                    pendingDepthModel = null
                    applyDepthModel(model, apertureToEnable = null)
                }
            },
        )
    }

    depthModelToDelete?.let { model ->
        AlertDialog(
            onDismissRequest = { if (!deletingDepthModel) depthModelToDelete = null },
            title = { Text(stringResource(R.string.depth_model_delete_title, model.displayName)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(model.outputType.labelResId), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.depth_model_delete_message))
                    if (deletingDepthModel) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !deletingDepthModel && !isSaving,
                    onClick = {
                        if (deletingDepthModel || isSaving) return@TextButton
                        deletingDepthModel = true
                        scope.launch {
                            try {
                                DepthModelManager.deleteImportedModel(context, model)
                                depthModelToDelete = null
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                PLog.w("GalleryEditScreen", "Could not delete imported depth model $model", e)
                                Toast.makeText(context, R.string.depth_model_delete_failed, Toast.LENGTH_SHORT).show()
                            } finally {
                                deletingDepthModel = false
                            }
                        }
                    },
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(enabled = !deletingDepthModel, onClick = { depthModelToDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    val depthRequest = pendingDepthModel
    if (depthRequest != null) {
        val requestedModelState by remember(context.applicationContext, depthRequest.model) {
            DepthModelManager.observe(context, depthRequest.model)
        }.collectAsState()
        LaunchedEffect(depthRequest, requestedModelState, isPurchased) {
            if (pendingDepthModel != depthRequest) return@LaunchedEffect
            val activePhoto = viewModel.currentPhotos.value.getOrNull(viewModel.currentPhotoIndex)
            val activeSource = activePhoto?.relatedPhoto ?: activePhoto
            if (activePhoto?.id != depthRequest.photoId || activeSource?.id != depthRequest.sourcePhotoId ||
                !isPurchased
            ) {
                pendingDepthModel = null
                return@LaunchedEffect
            }
            if (requestedModelState is DepthModelDownloadState.Ready) {
                pendingDepthModel = null
                applyDepthModel(depthRequest.model, depthRequest.apertureToEnable)
            }
        }
        if (isPurchased) {
            var depthModelSource by remember(context.applicationContext, depthRequest.model) {
                mutableStateOf(HfModelSource.preferred(context))
            }
            DepthModelDownloadDialog(
                source = depthModelSource,
                onSourceChange = { depthModelSource = it },
                state = requestedModelState,
                onDownload = { DepthModelManager.download(context, depthModelSource, depthRequest.model) },
                onDismiss = { if (pendingDepthModel == depthRequest) pendingDepthModel = null },
                model = depthRequest.model,
            )
        }
    }
}

private fun Context.findActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

@Composable
private fun DepthModelSelector(
    selectedModel: DepthModel,
    models: List<DepthModel>,
    onModelSelected: (DepthModel) -> Unit,
    onDeleteModel: (DepthModel.Imported) -> Unit,
    onImport: () -> Unit,
    enabled: Boolean,
) {
    val isM3 = LocalCameraUiStyle.current == CameraUiStyle.MATERIAL3
    val colorScheme = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Text(
            text = stringResource(R.string.depth_model_download_title),
            color = if (isM3) colorScheme.onSurfaceVariant else Color.White.copy(alpha = 0.72f),
            style = if (isM3) MaterialTheme.typography.labelLarge else LocalTextStyle.current.copy(fontSize = 13.sp),
        )
        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { expanded = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = depthModelDisplayName(selectedModel),
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                containerColor = if (isM3) colorScheme.surfaceContainerHigh else MenuDefaults.containerColor
            ) {
                models.forEach { model ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    depthModelDisplayName(model),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (model is DepthModel.Imported) {
                                    Text(
                                        text = stringResource(model.outputType.labelResId),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        },
                        onClick = {
                            expanded = false
                            onModelSelected(model)
                        },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (model == selectedModel) Icon(Icons.Default.Check, contentDescription = null)
                                if (model is DepthModel.Imported) {
                                    IconButton(
                                        enabled = enabled,
                                        onClick = {
                                            expanded = false
                                            onDeleteModel(model)
                                        },
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = stringResource(R.string.depth_model_delete_title, model.displayName),
                                        )
                                    }
                                }
                            }
                        },
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.depth_model_import_action)) },
                    onClick = {
                        expanded = false
                        onImport()
                    },
                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                )
            }
        }
    }
}

@Composable
private fun BokehStyleSelector(
    selectedStyle: BokehStyle,
    onStyleSelected: (BokehStyle) -> Unit,
) {
    val isM3 = LocalCameraUiStyle.current == CameraUiStyle.MATERIAL3
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
    ) {
        Text(
            text = stringResource(R.string.gallery_bokeh_style_title),
            color = if (isM3) colorScheme.onSurfaceVariant else Color.White.copy(alpha = 0.72f),
            style = if (isM3) MaterialTheme.typography.labelLarge else LocalTextStyle.current.copy(fontSize = 13.sp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BokehStyle.entries.forEach { style ->
                BokehStyleButton(
                    style = style,
                    selected = selectedStyle == style,
                    onClick = { onStyleSelected(style) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        val grainCtx = androidx.compose.ui.platform.LocalContext.current
        androidx.compose.runtime.LaunchedEffect(grainCtx) {
            com.hinnka.mycamera.processor.DepthBokehProcessor.ensureGrainMatchLoaded(grainCtx)
        }
        val grainMatch by com.hinnka.mycamera.processor.DepthBokehProcessor.grainMatchScale.collectAsState()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Background Grain Match",
                color = if (isM3) colorScheme.onSurfaceVariant else Color.White.copy(alpha = 0.72f),
                fontSize = 12.sp,
            )
            Text(
                text = "${(grainMatch * 100f).toInt()}%",
                color = if (isM3) colorScheme.primary else Color(0xFFFF4D36),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Slider(
            value = grainMatch,
            onValueChange = { com.hinnka.mycamera.processor.DepthBokehProcessor.setGrainMatchScale(grainCtx, it) },
            valueRange = 0f..2f,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun BokehStyleButton(
    style: BokehStyle,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isM3 = LocalCameraUiStyle.current == CameraUiStyle.MATERIAL3
    val colorScheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(if (isM3) 14.dp else 10.dp)
    val previewResource = when (style) {
        BokehStyle.DEFAULT -> R.drawable.bokeh_style_swirl_preview
        BokehStyle.NATURAL -> R.drawable.bokeh_style_natural_preview
        BokehStyle.BUBBLE -> R.drawable.bokeh_style_bubble_preview
    }
    val labelResource = when (style) {
        BokehStyle.DEFAULT -> R.string.gallery_bokeh_style_default
        BokehStyle.NATURAL -> R.string.gallery_bokeh_style_natural
        BokehStyle.BUBBLE -> R.string.gallery_bokeh_style_bubble
    }
    Column(
        modifier = modifier
            .clip(shape)
            .background(
                if (isM3) {
                    if (selected) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh
                } else {
                    Color(0xFF121212)
                }
            )
            .then(
                if (isM3) {
                    if (selected) Modifier.border(2.dp, colorScheme.primary, shape) else Modifier
                } else {
                    Modifier.border(
                        width = if (selected) 3.dp else 1.dp,
                        color = if (selected) AccentColor else Color.White.copy(alpha = 0.22f),
                        shape = shape,
                    )
                }
            )
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(if (isM3) 6.dp else 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(previewResource),
            contentDescription = null,
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .clip(RoundedCornerShape(if (isM3) 10.dp else 7.dp)),
            contentScale = ContentScale.Crop,
        )
        Text(
            text = stringResource(labelResource),
            color = if (isM3) {
                if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurface
            } else {
                Color.White
            },
            style = if (isM3) {
                MaterialTheme.typography.labelMedium
            } else {
                LocalTextStyle.current.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium)
            },
            modifier = Modifier.padding(vertical = 6.dp),
        )
    }
}

@Composable
private fun CompactToggleChip(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val isM3 = LocalCameraUiStyle.current == CameraUiStyle.MATERIAL3
    val colorScheme = MaterialTheme.colorScheme
    if (isM3) {
        FilterChip(
            selected = checked,
            onClick = { onCheckedChange(!checked) },
            label = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1
                )
            },
            leadingIcon = if (checked) {
                {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            } else null,
            colors = FilterChipDefaults.filterChipColors(
                containerColor = colorScheme.surfaceContainerHigh,
                labelColor = colorScheme.onSurfaceVariant,
                selectedContainerColor = colorScheme.secondaryContainer,
                selectedLabelColor = colorScheme.onSecondaryContainer,
                selectedLeadingIconColor = colorScheme.onSecondaryContainer
            ),
            border = null,
            shape = CircleShape,
            modifier = modifier.height(32.dp)
        )
        return
    }
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 12.dp else 2.dp,
        label = "compactToggleThumb"
    )
    Row(
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (checked) AccentColor.copy(alpha = 0.18f)
                else Color.White.copy(alpha = 0.1f)
            )
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title,
            color = if (checked) AccentColor else Color.White.copy(alpha = 0.72f),
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .size(width = 24.dp, height = 14.dp)
                .clip(CircleShape)
                .background(
                    if (checked) AccentColor
                    else Color.White.copy(alpha = 0.18f)
                )
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset, y = 2.dp)
                    .size(10.dp)
                    .background(
                        if (checked) OnAccentColor else Color.White.copy(alpha = 0.78f),
                        CircleShape
                    )
            )
        }
    }
}

@Composable
private fun EditPanelHeader(
    collapsed: Boolean,
    selectedTab: Int,
    isVideo: Boolean,
    isRaw: Boolean,
    scrollState: ScrollState,
    onTabSelected: (Int) -> Unit,
    onToggle: () -> Unit,
) {
    val isM3 = LocalCameraUiStyle.current == CameraUiStyle.MATERIAL3
    val colorScheme = MaterialTheme.colorScheme
    val headerModifier = Modifier.fillMaxWidth().height(if (isM3) 52.dp else 48.dp)
    val iconColor = if (isM3) colorScheme.onSurfaceVariant else Color.White.copy(alpha = 0.82f)
    if (collapsed) {
        Row(
            modifier = headerModifier
                .clickable(
                    onClickLabel = stringResource(R.string.edit_panel_expand),
                    role = Role.Button,
                    onClick = onToggle,
                )
                .padding(start = 20.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.edit_panel_title),
                color = if (isM3) colorScheme.onSurface else iconColor,
                style = if (isM3) MaterialTheme.typography.titleSmall else LocalTextStyle.current.copy(fontSize = 14.sp),
                modifier = Modifier.weight(1f),
            )
            Icon(AppIcons.ExpandLess, contentDescription = null, tint = iconColor)
        }
    } else {
        Row(modifier = headerModifier, verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(scrollState)
                    .padding(start = 16.dp, end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(if (isM3) 6.dp else 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TabItem(stringResource(R.string.filter), selectedTab == EDIT_TAB_LUT) {
                    onTabSelected(EDIT_TAB_LUT)
                }
                if (!isVideo) {
                    TabItem(stringResource(R.string.frame), selectedTab == EDIT_TAB_FRAME) {
                        onTabSelected(EDIT_TAB_FRAME)
                    }
                }
                TabItem(stringResource(R.string.edit), selectedTab == EDIT_TAB_ADJUSTMENTS) {
                    onTabSelected(EDIT_TAB_ADJUSTMENTS)
                }
                TabItem(stringResource(R.string.recipe_tab_post), selectedTab == EDIT_TAB_DETAIL) {
                    onTabSelected(EDIT_TAB_DETAIL)
                }
                if (isRaw) {
                    TabItem(stringResource(R.string.gallery_raw_badge), selectedTab == EDIT_TAB_RAW) {
                        onTabSelected(EDIT_TAB_RAW)
                    }
                }
                if (!isVideo) {
                    TabItem(stringResource(R.string.crop), selectedTab == EDIT_TAB_CROP) {
                        onTabSelected(EDIT_TAB_CROP)
                    }
                    TabItem("AI", selectedTab == EDIT_TAB_AI) {
                        onTabSelected(EDIT_TAB_AI)
                    }
                }
            }
            IconButton(onClick = onToggle) {
                Icon(
                    AppIcons.ExpandMore,
                    contentDescription = stringResource(R.string.edit_panel_minimize),
                    tint = iconColor,
                )
            }
        }
    }
}

/**
 * 标签页项
 */
@Composable
private fun TabItem(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val isM3 = LocalCameraUiStyle.current == CameraUiStyle.MATERIAL3
    val colorScheme = MaterialTheme.colorScheme
    if (isM3) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = if (isSelected) colorScheme.secondaryContainer else Color.Transparent,
            contentColor = if (isSelected) colorScheme.onSecondaryContainer else colorScheme.onSurfaceVariant,
            modifier = Modifier.heightIn(min = 36.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
        return
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick
        )
    ) {
        Text(
            text = title,
            color = if (isSelected) Color.White else Color.White.copy(alpha = 0.5f),
            fontSize = 14.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .size(width = 24.dp, height = 2.dp)
                .background(if (isSelected) AccentColor else Color.Transparent)
        )
    }
}

/**
 * LUT 选项
 */
@Composable
private fun FrameOption(
    name: String,
    previewBitmap: Bitmap? = null,
    isSelected: Boolean,
    isVip: Boolean = false,
    isCustom: Boolean = false,  // 添加自定义标识参数
    isEditable: Boolean = false,
    onClick: () -> Unit
) {
    val isM3 = LocalCameraUiStyle.current == CameraUiStyle.MATERIAL3
    val colorScheme = MaterialTheme.colorScheme
    val cardShape = RoundedCornerShape(if (isM3) 12.dp else 8.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(64.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(cardShape)
                .background(
                    if (isM3) {
                        if (isSelected) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh
                    } else {
                        if (isSelected) AccentColor.copy(alpha = 0.3f)
                        else Color.White.copy(alpha = 0.1f)
                    }
                )
                .then(
                    if (isSelected) {
                        Modifier.border(
                            2.dp,
                            if (isM3) colorScheme.primary else AccentColor,
                            cardShape
                        )
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            if (previewBitmap != null) {
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = name.take(2).uppercase(),
                    color = if (isM3) {
                        if (isSelected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant
                    } else {
                        if (isSelected) AccentColor else Color.White.copy(alpha = 0.7f)
                    },
                    style = if (isM3) MaterialTheme.typography.titleMedium else LocalTextStyle.current.copy(fontSize = 16.sp)
                )
            }

            if (isSelected && isEditable) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.3f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .background(
                                if (isM3) colorScheme.primaryContainer else Color.White.copy(alpha = 0.2f),
                                CircleShape
                            )
                            .then(
                                if (isM3) Modifier else Modifier.border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.Tune,
                            contentDescription = stringResource(R.string.edit),
                            tint = if (isM3) colorScheme.onPrimaryContainer else Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            if (showVipBadges && isVip) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .background(
                            color = if (isM3) colorScheme.tertiaryContainer else PremiumGold,
                            shape = RoundedCornerShape(bottomStart = 6.dp)
                        )
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.billing_vip_tag),
                        color = if (isM3) colorScheme.onTertiaryContainer else Color.Black,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 8.sp
                    )
                }
            }

            // 自定义标识
            if (isCustom) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .background(
                            color = if (isM3) colorScheme.secondaryContainer else Color(0xFF4CAF50),
                            shape = RoundedCornerShape(bottomEnd = 6.dp)
                        )
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.custom_tag),
                        color = if (isM3) colorScheme.onSecondaryContainer else Color.White,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 8.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = name,
            color = if (isM3) {
                if (isSelected) colorScheme.primary else colorScheme.onSurfaceVariant
            } else {
                if (isSelected) AccentColor else Color.White.copy(alpha = 0.7f)
            },
            style = if (isM3) MaterialTheme.typography.labelSmall else LocalTextStyle.current.copy(fontSize = 11.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}


/**
 * 用于编辑界面的可缩放图片组件
 * 使用 Telephoto 库支持大尺寸图片查看和缩放
 */
@Composable
private fun ZoomableEditImage(
    previewBitmap: Bitmap?,
    stableMaxEdge: Int,
    initialZoomSnapshot: GalleryViewModel.DetailZoomSnapshot?,
    viewportSize: IntSize,
    allowZoomOutBelowFit: Boolean,
    contentDescription: String,
    onZoomChange: (Float) -> Unit,
    onContentBoundsChange: (androidx.compose.ui.geometry.Rect?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val effectiveMaxEdge = stableMaxEdge.takeIf { it > 0 }
        ?: previewBitmap?.let { max(it.width, it.height) }
        ?: 0
    val maxZoom = if (effectiveMaxEdge > 0) (effectiveMaxEdge / 500f).coerceAtLeast(1f) else 1f
    val zoomState = rememberZoomableState(
        zoomSpec = ZoomSpec(
            maxZoomFactor = maxZoom,
            minZoomFactor = if (allowZoomOutBelowFit) EDIT_PREVIEW_MIN_ZOOM else 1f,
        )
    )
    val imageState = rememberZoomableImageState(zoomableState = zoomState)
    val currentOnZoomChange by rememberUpdatedState(onZoomChange)
    val currentOnContentBoundsChange by rememberUpdatedState(onContentBoundsChange)
    var appliedInitialZoom by remember(initialZoomSnapshot) { mutableStateOf(false) }

    LaunchedEffect(zoomState) {
        snapshotFlow {
            val transformation = zoomState.contentTransformation
            if (transformation.isSpecified) {
                transformation.scaleMetadata.userZoom to zoomState.detailImageBounds()
            } else {
                1f to null
            }
        }.collect { (zoom, bounds) ->
            currentOnZoomChange(zoom)
            currentOnContentBoundsChange(bounds)
        }
    }

    LaunchedEffect(zoomState, initialZoomSnapshot, viewportSize) {
        val target = initialZoomSnapshot ?: return@LaunchedEffect
        if (appliedInitialZoom || target.userZoom <= 1.01f) return@LaunchedEffect
        if (viewportSize.width <= 0 || viewportSize.height <= 0) return@LaunchedEffect
        val transformation = zoomState.awaitContentTransformation()
        val fitScale = transformation.scaleMetadata.initialScale.scaleX
        val maxAllowedFactor = zoomState.zoomSpec.maximum.factor.coerceAtLeast(fitScale)
        val targetFactor = (fitScale * target.userZoom).coerceIn(fitScale, maxAllowedFactor)
        zoomState.zoomTo(zoomFactor = targetFactor, animationSpec = snap())
        val zoomedBounds = zoomState.detailImageBounds()
        if (zoomedBounds.width > 1f && zoomedBounds.height > 1f) {
            val focusX = zoomedBounds.left + zoomedBounds.width * target.focusNormalizedX
            val focusY = zoomedBounds.top + zoomedBounds.height * target.focusNormalizedY
            val delta = androidx.compose.ui.geometry.Offset(
                x = viewportSize.width * 0.5f - focusX,
                y = viewportSize.height * 0.5f - focusY,
            )
            if (abs(delta.x) > 0.5f || abs(delta.y) > 0.5f) {
                zoomState.panBy(offset = delta, animationSpec = snap())
            }
        }
        appliedInitialZoom = true
    }

    LaunchedEffect(zoomState, allowZoomOutBelowFit) {
        if (!allowZoomOutBelowFit) {
            val scale = zoomState.awaitContentTransformation().scaleMetadata
            if (scale.userZoom < 1f) {
                zoomState.zoomTo(scale.initialScale.scaleX, animationSpec = snap())
            }
        }
    }

    val model = ImageRequest.Builder(context)
        .data(previewBitmap)
        .crossfade(false)
        .build()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        ZoomableAsyncImage(
            model = model,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            state = imageState,
            onDoubleClick = EditPreviewDoubleClick,
            modifier = Modifier.fillMaxSize()
        )
    }
}

private suspend fun ZoomableState.awaitContentTransformation(): ZoomableContentTransformation =
    snapshotFlow { contentTransformation }.first { it.isSpecified }

private val EditPreviewDoubleClick = DoubleClickToZoomListener { state, centroid ->
    val transformation = state.contentTransformation
    if (transformation.isSpecified) {
        val scale = transformation.scaleMetadata
        val fitScale = scale.initialScale.scaleX
        val zoomedScale = minOf(EDIT_PREVIEW_DOUBLE_TAP_ZOOM, state.zoomSpec.maximum.factor).coerceAtLeast(fitScale)
        if (scale.userZoom < 1f || transformation.scale.scaleX >= zoomedScale - 0.05f) {
            state.zoomTo(fitScale)
        } else {
            state.zoomTo(zoomedScale, centroid)
        }
    }
}


@Composable
private fun <T> SegmentedControl(
    title: String,
    items: List<T>,
    selectedItem: T,
    onItemSelected: (T) -> Unit,
    itemLabel: @Composable (T) -> String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            items(items) { item ->
                val isSelected = item == selectedItem
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSelected) Color.White.copy(alpha = 0.2f) else Color.Transparent)
                        .border(
                            1.dp,
                            if (isSelected) Color.White else Color.White.copy(alpha = 0.1f),
                            RoundedCornerShape(16.dp)
                        )
                        .clickable { onItemSelected(item) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = itemLabel(item),
                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.6f),
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun VideoEditPlayer(
    photo: MediaData,
    lutConfig: LutConfig?,
    recipeParams: ColorRecipeParams?,
    updateLook: Boolean,
    sourceLogProfile: VideoLogProfile,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val mediaUri = remember(photo.id, photo.uri, photo.sourceUri) {
        photo.sourceUri ?: photo.uri
    }
    
    PLog.d("VideoEditPlayer", "VideoEditPlayer composable recomposing/initializing. photoId: ${photo.id}, mediaUri: $mediaUri")

    var isPlayerActive by remember(photo.id, mediaUri, sourceLogProfile) { mutableStateOf(false) }
    LaunchedEffect(photo.id, mediaUri, sourceLogProfile, updateLook) {
        if (isPlayerActive || !updateLook) return@LaunchedEffect
        delay(150) // Wait for the transitions to complete and EGL context release
        isPlayerActive = true
    }

    val videoLutEffect = remember(photo.id, mediaUri, sourceLogProfile, isPlayerActive) {
        if (!isPlayerActive) return@remember null
        PLog.d("VideoEditPlayer", "Instantiating new VideoLutEffect.")
        VideoLutEffect(lutConfig, recipeParams, sourceLogProfile)
    }
    
    val exoPlayer = remember(videoLutEffect) {
        val effect = videoLutEffect ?: return@remember null
        PLog.d("VideoEditPlayer", "Re-creating loopable ExoPlayer instance for video preview.")
        ExoPlayer.Builder(context, VideoEditRenderersFactory(context, sourceLogProfile.isEnabled)).build().apply {
            setMediaItem(MediaItem.fromUri(mediaUri))
            repeatMode = Player.REPEAT_MODE_ONE
            setVideoEffects(listOf(effect))
            prepare()
            playWhenReady = true
            
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    PLog.d("VideoEditPlayer", "ExoPlayer state changed: $state")
                }
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    PLog.e("VideoEditPlayer", "ExoPlayer encountered playback error!", error)
                }
            })
        }
    }

    LaunchedEffect(lutConfig, recipeParams, updateLook, exoPlayer) {
        if (!updateLook || videoLutEffect == null) return@LaunchedEffect
        PLog.d("VideoEditPlayer", "Updating VideoLutEffect with lutConfig: ${lutConfig?.title}, recipeParams: ${recipeParams != null}")
        videoLutEffect.update(lutConfig, recipeParams)

        // A paused player does not submit another frame to the GL effect pipeline. REDRAW asks the
        // Media3 video graph to process its retained frame again without seeking or changing the
        // playback state, so the controller stays hidden and the new LUT is visible immediately.
        if (exoPlayer != null && !exoPlayer.playWhenReady) {
            exoPlayer.setVideoEffects(VideoFrameProcessor.REDRAW)
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            if (exoPlayer != null) {
                PLog.d("VideoEditPlayer", "Disposing loopable ExoPlayer.")
                exoPlayer.release()
            }
        }
    }

    if (exoPlayer != null) {
        AndroidView(
            factory = {
                PLog.d("VideoEditPlayer", "Creating PlayerView factory.")
                LayoutInflater.from(context).inflate(R.layout.view_motion_photo_player, null) as PlayerView
            },
            update = {
                PLog.d("VideoEditPlayer", "Updating PlayerView with ExoPlayer.")
                it.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                it.useController = true
                it.controllerAutoShow = true
                it.player = exoPlayer
                it.visibility = android.view.View.VISIBLE
            },
            modifier = modifier.autoRotate(matchParentSize = true)
        )
    } else {
        Spacer(modifier = modifier.fillMaxSize())
    }
}

/**
 * AI color match for the photo being edited. The match is this photo's own filter (not in the
 * filter library). Saved [references] can be tapped to match again; the add tile picks a new
 * image, which becomes a new record. [activeReferenceId] marks the reference of the current match.
 */
@Composable
private fun AiColorMatchRow(
    active: Boolean,
    activeReferenceId: String?,
    references: List<ColorMatchReferenceStore.Reference>,
    enabled: Boolean,
    onAddReference: () -> Unit,
    onReuseReference: (ColorMatchReferenceStore.Reference) -> Unit,
    onDeleteReference: (ColorMatchReferenceStore.Reference) -> Unit,
    onRemove: () -> Unit,
) {
    val isM3 = LocalCameraUiStyle.current == CameraUiStyle.MATERIAL3
    val colorScheme = MaterialTheme.colorScheme
    val tileShape = RoundedCornerShape(if (isM3) 12.dp else 8.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (isM3) 16.dp else 12.dp))
            .background(
                if (isM3) {
                    if (active) colorScheme.primaryContainer.copy(alpha = 0.35f) else colorScheme.surfaceContainerHigh
                } else {
                    Color.White.copy(alpha = if (active) 0.12f else 0.06f)
                }
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(if (active) R.string.ai_color_match_active else R.string.ai_color_match_action),
                    modifier = Modifier.weight(1f, fill = false),
                    color = if (isM3) {
                        if (active) colorScheme.primary else colorScheme.onSurface
                    } else {
                        if (active) AccentColor else Color.White
                    },
                    style = MaterialTheme.typography.titleSmall
                )
                VipBadge(Modifier.padding(start = 8.dp))
            }
            if (active) {
                TextButton(
                    onClick = onRemove,
                    enabled = enabled,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.heightIn(min = 32.dp)
                ) {
                    Text(
                        stringResource(R.string.ai_color_match_remove),
                        color = if (isM3) colorScheme.primary else Color.White
                    )
                }
            }
        }
        Text(
            text = stringResource(R.string.ai_color_match_hint),
            color = if (isM3) colorScheme.onSurfaceVariant else Color.White.copy(alpha = 0.6f),
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "add") {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(tileShape)
                        .then(
                            if (isM3) {
                                Modifier
                                    .background(colorScheme.surfaceContainerHighest)
                                    .border(1.dp, colorScheme.outlineVariant, tileShape)
                            } else {
                                Modifier.border(1.dp, Color.White.copy(alpha = 0.3f), tileShape)
                            }
                        )
                        .clickable(enabled = enabled, onClick = onAddReference),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.ai_color_match_add),
                        tint = if (isM3) {
                            colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.38f)
                        } else {
                            Color.White.copy(alpha = if (enabled) 0.8f else 0.3f)
                        }
                    )
                }
            }
            items(references, key = { it.id }) { reference ->
                val selected = reference.id == activeReferenceId
                Box(modifier = Modifier.size(64.dp)) {
                    coil.compose.AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(reference.file)
                            .size(256)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(tileShape)
                            .border(
                                width = if (selected) 2.dp else 0.dp,
                                color = if (selected) {
                                    if (isM3) colorScheme.primary else AccentColor
                                } else {
                                    Color.Transparent
                                },
                                shape = tileShape
                            )
                            .clickable(enabled = enabled) { onReuseReference(reference) }
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(3.dp)
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(
                                if (isM3) colorScheme.surfaceContainerHighest.copy(alpha = 0.88f)
                                else Color.Black.copy(alpha = 0.6f)
                            )
                            .clickable(enabled = enabled) { onDeleteReference(reference) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.delete),
                            tint = if (isM3) colorScheme.onSurface else Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }
    }
}

