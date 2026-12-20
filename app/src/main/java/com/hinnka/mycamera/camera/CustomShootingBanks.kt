package com.hinnka.mycamera.camera

import android.content.Context
import com.hinnka.mycamera.frame.SmartExifFrameStyle
import com.hinnka.mycamera.lut.ColorBalanceRgbParams
import com.hinnka.mycamera.lut.FilmEmulationParams
import com.hinnka.mycamera.lut.OpticalBokehProfile
import com.hinnka.mycamera.lut.OpticalFilterParams
import com.hinnka.mycamera.lut.ProMistStrength
import com.hinnka.mycamera.raw.RawRenderingEngine
import org.json.JSONObject

/**
 * Leica-style C1 / C2 / C3 custom shooting banks storing Engine + LUT + Color Balance +
 * Film/Optical filters + Bokeh + Aspect Ratio + EXIF Frame in SharedPreferences JSON.
 */
object CustomShootingBanks {
    private const val PREFS_NAME = "scam_custom_shooting_banks"

    enum class BankSlot(val id: String, val label: String) {
        C1("C1", "C1"),
        C2("C2", "C2"),
        C3("C3", "C3"),
    }

    data class ShootingBankSnapshot(
        val slot: BankSlot,
        val engineName: String = RawRenderingEngine.Leica.name,
        val lutId: String? = null,
        val aspectRatioName: String = AspectRatio.RATIO_4_3.name,
        val cbEnabled: Boolean = false,
        val cbSaturation: Float = 0f,
        val cbBrilliance: Float = 0f,
        val grainAmount: Float = 0f,
        val halationAmount: Float = 0f,
        val proMistName: String = ProMistStrength.OFF.name,
        val bokehName: String = OpticalBokehProfile.OFF.name,
        val frameName: String = SmartExifFrameStyle.OFF.name,
        val savedAtMs: Long = 0L,
    ) {
        val isSaved: Boolean get() = savedAtMs > 0L
    }

    fun save(
        context: Context,
        slot: BankSlot,
        engine: RawRenderingEngine,
        lutId: String?,
        aspectRatio: AspectRatio,
        cb: ColorBalanceRgbParams,
        film: FilmEmulationParams,
        optical: OpticalFilterParams,
        bokeh: OpticalBokehProfile,
        frame: SmartExifFrameStyle,
    ): ShootingBankSnapshot {
        val snap = ShootingBankSnapshot(
            slot = slot,
            engineName = engine.name,
            lutId = lutId,
            aspectRatioName = aspectRatio.name,
            cbEnabled = cb.enabled,
            cbSaturation = cb.saturation,
            cbBrilliance = cb.brilliance,
            grainAmount = film.grainAmount,
            halationAmount = film.halationAmount,
            proMistName = optical.proMist.name,
            bokehName = bokeh.name,
            frameName = frame.name,
            savedAtMs = System.currentTimeMillis(),
        )
        val json = JSONObject().apply {
            put("engine", snap.engineName)
            put("lutId", snap.lutId ?: "")
            put("aspect", snap.aspectRatioName)
            put("cbEnabled", snap.cbEnabled)
            put("cbSat", snap.cbSaturation.toDouble())
            put("cbBrill", snap.cbBrilliance.toDouble())
            put("grain", snap.grainAmount.toDouble())
            put("halation", snap.halationAmount.toDouble())
            put("proMist", snap.proMistName)
            put("bokeh", snap.bokehName)
            put("frame", snap.frameName)
            put("ts", snap.savedAtMs)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(slot.id, json.toString())
            .apply()
        return snap
    }

    fun load(context: Context, slot: BankSlot): ShootingBankSnapshot? {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(slot.id, null) ?: return null
        return runCatching {
            val j = JSONObject(raw)
            ShootingBankSnapshot(
                slot = slot,
                engineName = j.optString("engine", RawRenderingEngine.Leica.name),
                lutId = j.optString("lutId", "").takeIf { it.isNotBlank() },
                aspectRatioName = j.optString("aspect", AspectRatio.RATIO_4_3.name),
                cbEnabled = j.optBoolean("cbEnabled", false),
                cbSaturation = j.optDouble("cbSat", 0.0).toFloat(),
                cbBrilliance = j.optDouble("cbBrill", 0.0).toFloat(),
                grainAmount = j.optDouble("grain", 0.0).toFloat(),
                halationAmount = j.optDouble("halation", 0.0).toFloat(),
                proMistName = j.optString("proMist", ProMistStrength.OFF.name),
                bokehName = j.optString("bokeh", OpticalBokehProfile.OFF.name),
                frameName = j.optString("frame", SmartExifFrameStyle.OFF.name),
                savedAtMs = j.optLong("ts", 0L),
            )
        }.getOrNull()
    }
}
