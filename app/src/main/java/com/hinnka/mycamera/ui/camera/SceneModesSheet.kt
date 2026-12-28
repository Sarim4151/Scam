package com.hinnka.mycamera.ui.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinnka.mycamera.camera.CameraSoulProfile
import com.hinnka.mycamera.camera.ConcertModeProfile
import com.hinnka.mycamera.camera.CustomModesStore
import com.hinnka.mycamera.camera.MacroModeController
import com.hinnka.mycamera.camera.ScamFeaturesHub
import com.hinnka.mycamera.camera.SoulProfileCategory
import com.hinnka.mycamera.camera.UniversalNightModePlanner
import androidx.compose.ui.platform.LocalContext

/**
 * Opaque dark modal picker exposing all 48 calibrated pro photography scene modes.
 * Honors [keepSelectedEngine]: when ON, selecting any mode keeps the user's current
 * rendering engine while applying every scene-specific setting automatically.
 */
@Composable
fun SceneModesSheet(
    visible: Boolean,
    activeProfileId: String?,
    keepSelectedEngine: Boolean,
    accentColor: Color,
    onKeepSelectedEngineChange: (Boolean) -> Unit,
    onSelectProfile: (CameraSoulProfile) -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    currentEngineName: String = "Standard",
    currentEvTenths: Int = 0,
    macroEnabled: Boolean = false,
    onMacroToggle: (Boolean) -> Unit = {},
    onApplyCustomMode: (CustomModesStore.CustomModeEntry) -> Unit = {},
) {
    var selectedCategory by remember { mutableStateOf<SoulProfileCategory?>(null) }
    val concertCfg by ConcertModeProfile.config.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(context) { CustomModesStore.ensureLoaded(context) }
    val customModes by CustomModesStore.modes.collectAsState()
    var showCreateCustom by remember { mutableStateOf(false) }
    var customModeName by remember { mutableStateOf("") }
    val favPrefs = remember(context) {
        context.applicationContext.getSharedPreferences("scam_favorite_modes_prefs", android.content.Context.MODE_PRIVATE)
    }
    var favoriteIds by remember(favPrefs) {
        mutableStateOf(favPrefs.getStringSet("ids", emptySet())?.toSet().orEmpty())
    }
    var recentIds by remember(favPrefs) {
        mutableStateOf(
            favPrefs.getString("recent_ids", "")
                .orEmpty()
                .split(",")
                .filter { it.isNotBlank() }
                .take(4),
        )
    }
    fun recordRecent(id: String) {
        val next = (listOf(id) + recentIds.filter { it != id }).take(4)
        recentIds = next
        favPrefs.edit().putString("recent_ids", next.joinToString(",")).apply()
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { it },
        exit = slideOutVertically { it },
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(Color(0xFF101014))
                .border(1.dp, Color(0xFF2C2C2C), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Pro Scene Modes (${CameraSoulProfile.ALL.size})",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Reset",
                        color = Color(0xFF9CA3AF),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1F1F1F))
                            .clickable { onReset() }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                    Text(
                        text = "✕",
                        color = Color.White,
                        fontSize = 15.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onClose() }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1A1A1A))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Keep Selected Engine",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (keepSelectedEngine) {
                            "Uses your current engine & auto-applies mode settings"
                        } else {
                            "Switches to each mode's recommended engine too"
                        },
                        color = Color(0xFFA1A1AA),
                        fontSize = 10.sp,
                    )
                }
                Switch(
                    checked = keepSelectedEngine,
                    onCheckedChange = onKeepSelectedEngineChange,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CategoryPill("All", selectedCategory == null, accentColor) { selectedCategory = null }
                SoulProfileCategory.entries.forEach { cat ->
                    CategoryPill(cat.label, selectedCategory == cat, accentColor) { selectedCategory = cat }
                }
            }

            val recentProfiles = remember(recentIds) {
                recentIds.mapNotNull { id -> CameraSoulProfile.ALL.firstOrNull { it.id == id } }
            }
            if (recentProfiles.isNotEmpty() && selectedCategory == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Recent:", color = Color(0xFF9CA3AF), fontSize = 10.sp, fontWeight = FontWeight.Medium)
                    recentProfiles.forEach { rp ->
                        val rpActive = rp.id == activeProfileId
                        Text(
                            text = if (rpActive) "${rp.name} •" else rp.name,
                            color = if (rpActive) Color.Black else Color(0xFFE5E7EB),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (rpActive) accentColor else Color(0xFF23232B))
                                .clickable {
                                    recordRecent(rp.id)
                                    onSelectProfile(rp)
                                }
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            val items = remember(selectedCategory, favoriteIds) {
                val base = if (selectedCategory == null) CameraSoulProfile.ALL
                else CameraSoulProfile.ALL.filter { it.category == selectedCategory }
                base.sortedByDescending { it.id in favoriteIds }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (selectedCategory == null || selectedCategory == SoulProfileCategory.NIGHT || selectedCategory == SoulProfileCategory.CINEMA) {
                    item(key = "concert_mode_entry", contentType = "concert_shortcut") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (concertCfg.enabled) Color(0xFF28191B) else Color(0xFF1A1A1F))
                                .border(
                                    1.dp,
                                    if (concertCfg.enabled) accentColor else Color(0xFF2E2E36),
                                    RoundedCornerShape(12.dp),
                                )
                                .clickable {
                                    if (!concertCfg.enabled) {
                                        ConcertModeProfile.setEnabled(true)
                                        ConcertModeProfile.persist(context)
                                        ScamFeaturesHub.setEnabled(context, ScamFeaturesHub.ID_CONCERT_MODE, true)
                                    }
                                    onClose()
                                    ConcertModeProfile.setSheetOpen(true)
                                }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Concert Mode",
                                    color = if (concertCfg.enabled) accentColor else Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = if (concertCfg.enabled) {
                                        "ON (${concertCfg.preset.label}) · Tap for settings"
                                    } else {
                                        "Tap to turn ON & open spotlight, anti-flicker & audio settings"
                                    },
                                    color = Color(0xFFB4B4BC),
                                    fontSize = 10.sp,
                                )
                            }
                            Switch(
                                checked = concertCfg.enabled,
                                onCheckedChange = { on ->
                                    ConcertModeProfile.setEnabled(on)
                                    ConcertModeProfile.persist(context)
                                    ScamFeaturesHub.setEnabled(context, ScamFeaturesHub.ID_CONCERT_MODE, on)
                                    if (on) {
                                        onClose()
                                        ConcertModeProfile.setSheetOpen(true)
                                    }
                                },
                            )
                        }
                    }
                }
                if (selectedCategory == null || selectedCategory == SoulProfileCategory.NATURE || selectedCategory == SoulProfileCategory.PEOPLE) {
                    item(key = "macro_mode_entry", contentType = "macro_shortcut") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (macroEnabled) Color(0xFF17261C) else Color(0xFF1A1A1F))
                                .border(
                                    1.dp,
                                    if (macroEnabled) Color(0xFF34D399) else Color(0xFF2E2E36),
                                    RoundedCornerShape(12.dp),
                                )
                                .clickable {
                                    onClose()
                                    MacroModeController.setSheetOpen(true)
                                }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Pro Macro Mode",
                                    color = if (macroEnabled) Color(0xFF34D399) else Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = if (macroEnabled) {
                                        "ON · Tap for peaking, loupe, focus stack & fill light"
                                    } else {
                                        "Ultra-wide/Telemacro lens, peaking, focus stack & 2s timer"
                                    },
                                    color = Color(0xFFB4B4BC),
                                    fontSize = 10.sp,
                                )
                            }
                            Switch(
                                checked = macroEnabled,
                                onCheckedChange = { on ->
                                    onMacroToggle(on)
                                    if (on) {
                                        onClose()
                                        MacroModeController.setSheetOpen(true)
                                    }
                                },
                            )
                        }
                    }
                }
                if (selectedCategory == null) {
                    item(key = "custom_modes_card", contentType = "custom_modes") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF161922))
                                .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Custom Modes (${customModes.size})",
                                        color = Color(0xFF38BDF8),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "Save current engine ($currentEngineName) & EV (${String.format(java.util.Locale.US, "%+.1f", currentEvTenths / 10f)})",
                                        color = Color(0xFFB4B4BC),
                                        fontSize = 10.sp,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Export",
                                        color = Color(0xFF38BDF8),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color(0xFF1F2937))
                                            .clickable {
                                                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                                CustomModesStore.ensureLoaded(context)
                                                cm?.setPrimaryClip(android.content.ClipData.newPlainText("Scam Custom Modes", CustomModesStore.exportAllJson()))
                                                android.widget.Toast.makeText(context, "Copied ${customModes.size} custom modes JSON", android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                    )
                                    Text(
                                        text = "Import",
                                        color = Color(0xFF34D399),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color(0xFF1F2937))
                                            .clickable {
                                                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                                val clip = cm?.primaryClip
                                                val raw = if (clip != null && clip.itemCount > 0) {
                                                    clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
                                                } else ""
                                                val n = CustomModesStore.importJson(context, raw)
                                                android.widget.Toast.makeText(
                                                    context,
                                                    if (n > 0) "Imported $n custom mode(s)" else "Clipboard has no valid modes JSON",
                                                    android.widget.Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                    )
                                    Text(
                                        text = if (showCreateCustom) "Cancel" else "+ Save",
                                        color = Color.Black,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color(0xFF38BDF8))
                                            .clickable { showCreateCustom = !showCreateCustom }
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                            if (showCreateCustom) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedTextField(
                                        value = customModeName,
                                        onValueChange = { customModeName = it.take(32) },
                                        singleLine = true,
                                        placeholder = { Text("Mode name (e.g. Moody Street)", fontSize = 11.sp, color = Color(0xFF9CA3AF)) },
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White,
                                            focusedBorderColor = Color(0xFF38BDF8),
                                            unfocusedBorderColor = Color(0xFF3F3F46),
                                            cursorColor = Color(0xFF38BDF8),
                                        ),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "Save",
                                        color = Color.Black,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF38BDF8))
                                            .clickable {
                                                CustomModesStore.saveMode(
                                                    context = context,
                                                    name = customModeName,
                                                    engineName = currentEngineName,
                                                    evBiasTenths = currentEvTenths,
                                                )
                                                customModeName = ""
                                                showCreateCustom = false
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                    )
                                }
                            }
                            customModes.forEach { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF1E222E))
                                        .clickable { onApplyCustomMode(entry) }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = "${entry.engineName} · ${String.format(java.util.Locale.US, "%+.1f", entry.evBiasTenths / 10f)} EV",
                                            color = Color(0xFF9CA3AF),
                                            fontSize = 10.sp,
                                        )
                                    }
                                    Text(
                                        text = "✕",
                                        color = Color(0xFF9CA3AF),
                                        fontSize = 13.sp,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { CustomModesStore.deleteMode(context, entry.id) }
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (selectedCategory == SoulProfileCategory.NIGHT) {
                    item(key = "night_mode_settings_shortcut", contentType = "night_shortcut") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1F1B2E))
                                .border(1.dp, Color(0xFFA78BFA).copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                                .clickable {
                                    onClose()
                                    UniversalNightModePlanner.setSheetOpen(true)
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "☾ Night Mode Settings",
                                    color = Color(0xFFA78BFA),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "Auto/Handheld/Tripod/Astro, Highlight Guard, Chroma Cleanup & Pro Stack",
                                    color = Color(0xFFD4D4D8),
                                    fontSize = 10.sp,
                                )
                            }
                            Text(
                                text = "Open →",
                                color = Color(0xFFA78BFA),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                items(items, key = { it.id }, contentType = { "mode_row" }) { profile ->
                    val selected = profile.id == activeProfileId
                    val isFav = profile.id in favoriteIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) accentColor.copy(alpha = 0.20f) else Color(0xFF1A1A1A))
                            .border(
                                width = 1.dp,
                                color = if (selected) accentColor else Color(0xFF2A2A2A),
                                shape = RoundedCornerShape(12.dp),
                            )
                            .clickable {
                                recordRecent(profile.id)
                                onSelectProfile(profile)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.foundation.layout.Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .clickable {
                                    val next = if (isFav) favoriteIds - profile.id else favoriteIds + profile.id
                                    favoriteIds = next
                                    favPrefs.edit().putStringSet("ids", next).apply()
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = if (isFav) "★" else "☆",
                                color = if (isFav) Color(0xFFFACC15) else Color(0xFF6B7280),
                                fontSize = 15.sp,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile.name,
                                color = if (selected) accentColor else Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = profile.subtitle,
                                color = Color(0xFFB4B4B4),
                                fontSize = 10.sp,
                                lineHeight = 14.sp,
                            )
                        }
                        val evHint = recommendedModeEvHint(profile.id)
                        Text(
                            text = if (selected) {
                                "ON · Tap off"
                            } else {
                                val base = if (keepSelectedEngine) "Your Engine" else profile.engine.name
                                if (evHint != null) "$base · $evHint" else base
                            },
                            color = if (selected) accentColor else Color(0xFF9CA3AF),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF101010))
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                }
                item(key = "modes_bottom_spacer") {
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }
}

private fun recommendedModeEvHint(profileId: String): String? = when (profileId) {
    "neon_rain_reflections" -> "-0.7 EV"
    "blue_hour_city" -> "-0.5 EV"
    "concert_performer" -> "-0.7 EV"
    "candlelight_table" -> "-0.3 EV"
    "alpine_snow" -> "+0.3 EV"
    "milky_way_clear" -> "-0.3 EV"
    "tokyo_rain" -> "-0.3 EV"
    else -> null
}

@Composable
private fun CategoryPill(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        color = if (selected) Color.Black else Color.White,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) accentColor else Color(0xFF1F1F1F))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
