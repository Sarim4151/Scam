package com.hinnka.mycamera.lut

/**
 * EmulsionPresets-compatible Adobe Lightroom / Camera Raw `.xmp` preset importer.
 *
 * Parses core film-emulation sliders (`Exposure2012`, `Contrast2012`, `Highlights2012`,
 * `Shadows2012`, `Whites2012`, `Blacks2012`, `Clarity2012`, `Vibrance`, `Saturation`,
 * `Temperature`, `Tint`) without external XML libraries or APK bloat.
 */
object XmpPresetImporter {

    data class XmpRecipe(
        val name: String,
        val exposureEv: Float = 0f,
        val contrast: Float = 0f,      // -1..1
        val highlights: Float = 0f,    // -1..1
        val shadows: Float = 0f,       // -1..1
        val whites: Float = 0f,        // -1..1
        val blacks: Float = 0f,        // -1..1
        val clarity: Float = 0f,       // -1..1
        val vibrance: Float = 0f,      // -1..1
        val saturation: Float = 0f,    // -1..1
        val temperature: Float = 0f,   // -1..1 normalized delta
        val tint: Float = 0f,          // -1..1 normalized delta
    )

    private val ATTR_REGEX = Regex("""crs:([A-Za-z0-9_]+)="([^"]*)"""")

    fun parse(xmpContent: String, fallbackName: String = "Imported XMP Preset"): XmpRecipe {
        if (xmpContent.isBlank()) return XmpRecipe(fallbackName)
        val map = HashMap<String, String>()
        ATTR_REGEX.findAll(xmpContent).forEach { m ->
            map[m.groupValues[1]] = m.groupValues[2]
        }

        fun norm(key: String, div: Float = 100f): Float {
            val raw = map[key]?.toFloatOrNull() ?: return 0f
            return if (raw.isFinite()) (raw / div).coerceIn(-1f, 1f) else 0f
        }

        val exp = map["Exposure2012"]?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(-4f, 4f) ?: 0f
        val tempRaw = map["IncrementalTemperature"]?.toFloatOrNull()
            ?: map["Temperature"]?.toFloatOrNull()?.let { (it - 5500f) / 35f }
            ?: 0f
        val tintRaw = map["IncrementalTint"]?.toFloatOrNull() ?: map["Tint"]?.toFloatOrNull() ?: 0f

        val name = Regex("""<rdf:li xml:lang="x-default">([^<]+)</rdf:li>""")
            .find(xmpContent)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
            ?: fallbackName

        return XmpRecipe(
            name = name,
            exposureEv = exp,
            contrast = norm("Contrast2012"),
            highlights = norm("Highlights2012"),
            shadows = norm("Shadows2012"),
            whites = norm("Whites2012"),
            blacks = norm("Blacks2012"),
            clarity = norm("Clarity2012"),
            vibrance = norm("Vibrance"),
            saturation = norm("Saturation"),
            temperature = if (tempRaw.isFinite()) (tempRaw / 100f).coerceIn(-1f, 1f) else 0f,
            tint = if (tintRaw.isFinite()) (tintRaw / 100f).coerceIn(-1f, 1f) else 0f,
        )
    }
}
