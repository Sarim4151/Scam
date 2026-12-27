package com.hinnka.mycamera.raw

import android.content.Context
import com.hinnka.mycamera.R
import com.hinnka.mycamera.data.CustomImportManager
import com.hinnka.mycamera.processor.CalibratedRawNoiseProfile
import com.hinnka.mycamera.processor.PhotonCoreImagingTuning
import com.hinnka.mycamera.processor.RawNoiseProfileSelection
import com.hinnka.mycamera.utils.PLog
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class RawNoiseProfileInfo(
    val id: String,
    val nameMap: Map<String, String>,
    val filePath: String?,
    val isBuiltIn: Boolean,
    val nameResId: Int? = null,
) {
    fun getName(): String {
        val language = Locale.getDefault().language
        return nameMap[language] ?: nameMap["en"] ?: nameMap.values.firstOrNull() ?: id
    }
}

class RawNoiseProfileManager(context: Context) {
    private val appContext = context.applicationContext
    private val customImportManager = CustomImportManager(appContext)
    private val calibratedCache = ConcurrentHashMap<String, CalibratedRawNoiseProfile>()

    /** Calibrated profile used for a RAW whose source carries no usable noise model. */
    val fallbackProfile: CalibratedRawNoiseProfile by lazy {
        val info = checkNotNull(BUILT_IN_PROFILES.firstOrNull { it.id == DEFAULT_PROFILE_ID }) {
            "Bundled RAW noise default is not registered: $DEFAULT_PROFILE_ID"
        }
        checkNotNull(loadCalibratedProfile(info)) {
            "Bundled RAW noise default could not be loaded: $DEFAULT_PROFILE_ID"
        }
    }

    internal val systemCamera2Selection: RawNoiseProfileSelection.Camera2 by lazy {
        RawNoiseProfileSelection.Camera2(fallbackProfile)
    }

    fun getAvailableProfiles(): List<RawNoiseProfileInfo> =
        (BUILT_IN_PROFILES + customImportManager.getCustomRawNoiseProfiles())
            .distinctBy(RawNoiseProfileInfo::id)

    fun resolveSelection(
        requestedId: String?,
    ): RawNoiseProfileSelection {
        val id = requestedId?.takeIf { it.isNotBlank() } ?: DEFAULT_PROFILE_ID
        if (id == SYSTEM_PROFILE_ID) return systemCamera2Selection
        if (id == DEFAULT_PROFILE_ID) return RawNoiseProfileSelection.Calibrated(fallbackProfile)
        // Guard against flagship 1-inch ultra-low-noise profiles (e.g. X9Ultra: 15x lower shot /
        // 194x lower read noise) causing under-denoised gritty high-ISO output on standard sensors
        // when Sensor-Specific Tuning is off (universal mode).
        if ((id == X9_ULTRA_PROFILE_ID || id == X9_ULTRA_3X_PROFILE_ID) &&
            !com.hinnka.mycamera.camera.SensorSpecificTuningState.enabled.value
        ) {
            PLog.w(TAG, "Ultra-low-noise profile $id guarded in Universal mode; using $DEFAULT_PROFILE_ID")
            return RawNoiseProfileSelection.Calibrated(fallbackProfile)
        }
        val info = getAvailableProfiles().firstOrNull { it.id == id }
        val calibrated = info?.let(::loadCalibratedProfile)
        if (calibrated != null) return RawNoiseProfileSelection.Calibrated(calibrated, id)

        PLog.w(TAG, "RAW noise profile unavailable: $id; using $DEFAULT_PROFILE_ID")
        return RawNoiseProfileSelection.Calibrated(fallbackProfile)
    }

    private fun loadCalibratedProfile(info: RawNoiseProfileInfo): CalibratedRawNoiseProfile? {
        if (info.id == PIXEL5_PROFILE_ID) return CalibratedRawNoiseProfile.AGC_GOOGLE_REDFIN_REAR
        calibratedCache[info.id]?.let { return it }
        val path = info.filePath ?: return null
        return runCatching {
            val profile = if (info.isBuiltIn) {
                appContext.assets.open(path).use { input ->
                    CalibratedRawNoiseProfile.parseGcamC(info.id, input)
                }
            } else {
                java.io.File(path).inputStream().use { input ->
                    CalibratedRawNoiseProfile.parseGcamC(info.id, input)
                }
            }
            calibratedCache.putIfAbsent(info.id, profile) ?: profile
        }.onFailure { error ->
            PLog.e(TAG, "Failed to load RAW noise profile: ${info.id}", error)
        }.getOrNull()
    }

    companion object {
        private const val TAG = "RawNoiseProfileManager"
        const val SYSTEM_PROFILE_ID = RawNoiseProfileSelection.SYSTEM_CAMERA2_ID
        const val AGC26_PROFILE_ID = "builtin_noise_agc26_gc02m1_lmipro"
        const val LGV50_PROFILE_ID = "builtin_noise_lgv50_imx363"
        const val GALAXY_M51_PROFILE_ID = "builtin_noise_galaxym51_gc5035_54"
        const val PIXEL5_PROFILE_ID = "builtin_noise_pixel5_agc"
        const val PIXEL8_PRO_PROFILE_ID = "builtin_noise_pixel8_pro"
        const val X9_ULTRA_PROFILE_ID = "builtin_noise_x9_ultra"
        const val X9_ULTRA_3X_PROFILE_ID = "builtin_noise_x9_ultra_3x"
        const val IMX882_PROFILE_ID = "builtin_noise_imx882_lyt600"
        const val TUNED_DETAIL_PROFILE_ID = "builtin_noise_tuned_detail"
        const val TUNED_BALANCED_PROFILE_ID = "builtin_noise_tuned_balanced"
        const val TUNED_NIGHT_PROFILE_ID = "builtin_noise_tuned_night"
        const val TUNED_ASTRO_PROFILE_ID = "builtin_noise_tuned_astro"
        const val TUNED_LEICA_GRAIN_ID = "builtin_noise_tuned_leica_grain"
        const val TUNED_CRISP_DAYLIGHT_ID = "builtin_noise_tuned_crisp_daylight"
        const val TUNED_PORTRAIT_SKIN_ID = "builtin_noise_tuned_portrait_skin"
        const val TUNED_CINEMA_SHADOWS_ID = "builtin_noise_tuned_cinema_shadows"
        const val TUNED_STREET_CONTRAST_ID = "builtin_noise_tuned_street_contrast"
        const val TUNED_TELEPHOTO_CLEAN_ID = "builtin_noise_tuned_telephoto_clean"
        const val TUNED_GOLDEN_HOUR_ID = "builtin_noise_tuned_golden_hour"
        const val TUNED_MONO_SILVER_ID = "builtin_noise_tuned_mono_silver"
        const val TUNED_INDOOR_STUDIO_ID = "builtin_noise_tuned_indoor_studio"
        const val TUNED_EXTREME_LOWLIGHT_ID = "builtin_noise_tuned_extreme_lowlight"
        const val DEFAULT_PROFILE_ID = PhotonCoreImagingTuning.DEFAULT_CAPTURE_NOISE_PROFILE_ID

        private val BUILT_IN_PROFILES = listOf(
            RawNoiseProfileInfo(
                id = AGC26_PROFILE_ID,
                nameMap = emptyMap(),
                filePath = "noise_profiles/GC02M1_LMIPRO.c",
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_agc26,
            ),
            RawNoiseProfileInfo(
                id = LGV50_PROFILE_ID,
                nameMap = emptyMap(),
                filePath = "noise_profiles/LGV50_IMX363.c",
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_lgv50,
            ),
            RawNoiseProfileInfo(
                id = GALAXY_M51_PROFILE_ID,
                nameMap = emptyMap(),
                filePath = "noise_profiles/GalaxyM51_SLSI_GC5035_54.c",
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_galaxy_m51,
            ),
            RawNoiseProfileInfo(
                id = SYSTEM_PROFILE_ID,
                nameMap = emptyMap(),
                filePath = null,
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_system,
            ),
            RawNoiseProfileInfo(
                id = PIXEL5_PROFILE_ID,
                nameMap = emptyMap(),
                filePath = null,
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_pixel5,
            ),
            RawNoiseProfileInfo(
                id = PIXEL8_PRO_PROFILE_ID,
                nameMap = emptyMap(),
                filePath = "noise_profiles/Pixel8Pro.c",
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_pixel8_pro,
            ),
            RawNoiseProfileInfo(
                id = X9_ULTRA_PROFILE_ID,
                nameMap = emptyMap(),
                filePath = "noise_profiles/X9Ultra.c",
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_x9_ultra,
            ),
            RawNoiseProfileInfo(
                id = X9_ULTRA_3X_PROFILE_ID,
                nameMap = emptyMap(),
                filePath = "noise_profiles/X9Ultra3X.c",
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_x9_ultra_3x,
            ),
            RawNoiseProfileInfo(
                id = IMX882_PROFILE_ID,
                nameMap = emptyMap(),
                filePath = "noise_profiles/Sony_IMX882_LYT600.c",
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_imx882,
            ),
            RawNoiseProfileInfo(
                id = TUNED_DETAIL_PROFILE_ID,
                nameMap = emptyMap(),
                filePath = "noise_profiles/Tuned_Flagship_Detail.c",
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_tuned_detail,
            ),
            RawNoiseProfileInfo(
                id = TUNED_BALANCED_PROFILE_ID,
                nameMap = emptyMap(),
                filePath = "noise_profiles/Tuned_Balanced_Natural.c",
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_tuned_balanced,
            ),
            RawNoiseProfileInfo(
                id = TUNED_NIGHT_PROFILE_ID,
                nameMap = emptyMap(),
                filePath = "noise_profiles/Tuned_Night_Clean.c",
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_tuned_night,
            ),
            RawNoiseProfileInfo(
                id = TUNED_ASTRO_PROFILE_ID,
                nameMap = emptyMap(),
                filePath = "noise_profiles/Tuned_Astro_LowLight.c",
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_tuned_astro,
            ),
            RawNoiseProfileInfo(
                id = TUNED_LEICA_GRAIN_ID,
                nameMap = emptyMap(),
                filePath = "noise_profiles/Tuned_Leica_Grain.c",
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_tuned_leica_grain,
            ),
            RawNoiseProfileInfo(
                id = TUNED_CRISP_DAYLIGHT_ID,
                nameMap = emptyMap(),
                filePath = "noise_profiles/Tuned_Crisp_Daylight.c",
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_tuned_crisp_daylight,
            ),
            RawNoiseProfileInfo(
                id = TUNED_PORTRAIT_SKIN_ID,
                nameMap = emptyMap(),
                filePath = "noise_profiles/Tuned_Portrait_Skin.c",
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_tuned_portrait_skin,
            ),
            RawNoiseProfileInfo(
                id = TUNED_CINEMA_SHADOWS_ID,
                nameMap = emptyMap(),
                filePath = "noise_profiles/Tuned_Cinema_Shadows.c",
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_tuned_cinema_shadows,
            ),
            RawNoiseProfileInfo(
                id = TUNED_STREET_CONTRAST_ID,
                nameMap = emptyMap(),
                filePath = "noise_profiles/Tuned_Street_Contrast.c",
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_tuned_street_contrast,
            ),
            RawNoiseProfileInfo(
                id = TUNED_TELEPHOTO_CLEAN_ID,
                nameMap = emptyMap(),
                filePath = "noise_profiles/Tuned_Telephoto_Clean.c",
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_tuned_telephoto_clean,
            ),
            RawNoiseProfileInfo(
                id = TUNED_GOLDEN_HOUR_ID,
                nameMap = emptyMap(),
                filePath = "noise_profiles/Tuned_Golden_Hour.c",
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_tuned_golden_hour,
            ),
            RawNoiseProfileInfo(
                id = TUNED_MONO_SILVER_ID,
                nameMap = emptyMap(),
                filePath = "noise_profiles/Tuned_Mono_Silver.c",
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_tuned_mono_silver,
            ),
            RawNoiseProfileInfo(
                id = TUNED_INDOOR_STUDIO_ID,
                nameMap = emptyMap(),
                filePath = "noise_profiles/Tuned_Indoor_Studio.c",
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_tuned_indoor_studio,
            ),
            RawNoiseProfileInfo(
                id = TUNED_EXTREME_LOWLIGHT_ID,
                nameMap = emptyMap(),
                filePath = "noise_profiles/Tuned_Extreme_LowLight.c",
                isBuiltIn = true,
                nameResId = R.string.raw_noise_profile_tuned_extreme_lowlight,
            ),
        )
    }
}
