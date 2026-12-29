package com.hinnka.mycamera.camera

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class SmartFramingGuide(val label: String) {
    OFF("Off"),
    RULE_OF_THIRDS("Thirds"),
    GOLDEN_SPIRAL("Golden"),
    CENTER_PORTRAIT("Center"),
    LEADING_LINES("Diagonals");

    fun next(): SmartFramingGuide {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

enum class CreativeModeCategory(val label: String) {
    ALL("All"),
    VIDEO("Video"),
    PHOTO("Photo"),
    LOW_LIGHT("Night"),
    TOOLS("Tools"),
}

enum class CreativeModeId(
    val title: String,
    val subtitle: String,
    val category: CreativeModeCategory,
    val badge: String,
) {
    TRIPLE_LENS_VIEW(
        "Triple Lens View",
        "Instant focal selector across 0.6× / 1× / 2× / 3× rear lenses",
        CreativeModeCategory.VIDEO,
        "MULTI",
    ),
    SWITCHING_VIDEO(
        "Switching Video",
        "Seamless front ↔ rear camera flip during a single video session",
        CreativeModeCategory.VIDEO,
        "VLOG",
    ),
    MULTI_LENS_DIRECTOR(
        "Multi-Lens Director",
        "Keyframe shot planner with timed lens & focus transitions",
        CreativeModeCategory.VIDEO,
        "PRO",
    ),
    SMART_FRAMING(
        "Smart Framing",
        "Live composition guides: Thirds, Golden, Center & Diagonals",
        CreativeModeCategory.TOOLS,
        "GUIDE",
    ),
    DOCUMENT_CAMERA(
        "Document Camera",
        "Crisp scan preset: high shutter, neutral WB, close-focus ready",
        CreativeModeCategory.TOOLS,
        "SCAN",
    ),
    HYPERLAPSE_SLOWMO(
        "Hyperlapse & Slow-Mo",
        "Dedicated 2×–30× Hyperlapse multiplier & high-fps preset",
        CreativeModeCategory.VIDEO,
        "SPEED",
    ),
    ACTION_SNAPSHOT(
        "Action / Sports",
        "Fast 1/1000s motion-freeze shutter + continuous AF priority",
        CreativeModeCategory.PHOTO,
        "FAST",
    ),
    CLONE_BEST_SHOT(
        "Clone & Best Shot",
        "3-frame rapid burst with auto sharpness scoring for best frame",
        CreativeModeCategory.PHOTO,
        "BURST",
    ),
    NIGHT_RAW_SKY_PRO(
        "Night Sky Pro",
        "RAW-ready night sky preset: infinity lock, anti-orange WB & trails",
        CreativeModeCategory.LOW_LIGHT,
        "ASTRO",
    ),
}

data class DirectorShotStep(
    val label: String,
    val zoomRatio: Float,
    val durationSec: Int,
)

data class CreativeModesState(
    val hubOpen: Boolean = false,
    val activeMode: CreativeModeId? = null,
    val smartFraming: SmartFramingGuide = SmartFramingGuide.OFF,
    val directorRunning: Boolean = false,
    val directorStepIndex: Int = 0,
    val directorPlan: List<DirectorShotStep> = listOf(
        DirectorShotStep("Wide Establish", 0.6f, 4),
        DirectorShotStep("Main Subject", 1.0f, 5),
        DirectorShotStep("Close Detail", 2.0f, 4),
    ),
    val hyperlapseMultiplier: Int = 1,
    val documentEnhanceActive: Boolean = false,
)

object CreativeModesStore {
    private val _state = MutableStateFlow(CreativeModesState())
    val state: StateFlow<CreativeModesState> = _state.asStateFlow()

    fun setHubOpen(open: Boolean) {
        _state.update { it.copy(hubOpen = open) }
    }

    fun update(block: (CreativeModesState) -> CreativeModesState) {
        _state.update(block)
    }

    fun cycleSmartFraming(): SmartFramingGuide {
        var next = SmartFramingGuide.OFF
        _state.update { cur ->
            next = cur.smartFraming.next()
            cur.copy(smartFraming = next)
        }
        return next
    }
}
