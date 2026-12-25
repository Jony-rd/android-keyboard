package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.futo.inputmethod.latin.uix.SettingsKey
import org.futo.inputmethod.latin.uix.getSettingBlocking
import org.futo.inputmethod.latin.uix.setSetting

/**
 * All user-adjustable Studio Keys visual, spacing, split divider, top bar, key photo,
 * keyboard lock, and sound options. Saved as one JSON string in DataStore.
 */
@Serializable
data class StudioDesignConfig(
    // Anti-mistap spacing & key sizing
    val deleteLeftGapDp: Float = 8f,
    val spacebarTopGapDp: Float = 8f,
    val horizontalGapScale: Float = 1.0f,
    val verticalGapScale: Float = 1.0f,
    val rowHeightScale: Float = 1.0f,
    val arrowRowHeightScale: Float = 1.0f,
    // Keep every letter key full-width and push Delete right into outer screen margin instead of squishing letters
    val neverSquishLettersForDelete: Boolean = true,

    // Lock keyboard size & position so muscle memory never gets accidentally shifted
    val sizeLocked: Boolean = false,
    // Safe preset loading: don't wipe spacing/sizes when switching visual themes
    val keepSpacingOnPreset: Boolean = true,

    // Crystal water-drop glass look (stays clear so background photo shows right through)
    val glassAllLetters: Boolean = true,
    val glassSpacebar: Boolean = true,
    val glassEnter: Boolean = true,
    val useThemeAccentForGlass: Boolean = false,
    val glassTintColor: Int = 0xFF38BDF8.toInt(),
    val glassTintStrength: Float = 0.09f,
    val glassHighlightStrength: Float = 0.55f,
    val glassRimBrightness: Float = 0.42f,
    val glassShadowDepth: Float = 0.85f,
    val glassCornerRadiusDp: Float = 10f,
    val glassTextShadow: Boolean = true,

    // Bottom cursor arrow row visibility
    // "crystal", "crystal_bold", "neon_rim", "glow_glass", "solid_accent"
    val arrowVisibilityStyle: String = "neon_rim",
    val arrowUseCustomColor: Boolean = true,
    val arrowAccentColor: Int = 0xFF22D3EE.toInt(),
    val arrowIconBrightness: Float = 1.0f,
    val arrowApplyToDelete: Boolean = true,

    // Portrait split keyboard divider
    // "cyberdeck", "fractured", "neon_rail", "minimal", "photo", "none"
    val splitDividerStyle: String = "fractured",
    val splitDividerColor: Int = 0xFF00F0FF.toInt(),
    val splitDividerSecondaryColor: Int = 0xFFFF2A85.toInt(),
    val splitDividerGlow: Float = 0.90f,
    val splitDividerWidthFraction: Float = 0.92f,
    val splitDividerPhotoOpacity: Float = 0.95f,
    val splitDividerPhotoFrame: Boolean = true,

    // Top action bar (undo, redo, floating, split, copy, paste, settings, globe)
    // "spaceship", "cyber_console", "neon_pills", "glass_dock", "plain"
    val topBarStyle: String = "spaceship",
    val topBarFullWidth: Boolean = true,
    val topBarUseDividerColor: Boolean = true,
    val topBarAccentColor: Int = 0xFF00F0FF.toInt(),

    // Key-tap ripple glow & upgraded key popup
    val tapEffectEnabled: Boolean = true,
    // "water_ripple", "neon_ring", "energy_splash", "glass_pulse", "off"
    val tapEffectStyle: String = "water_ripple",
    val tapEffectUseAccent: Boolean = true,
    val tapEffectColor: Int = 0xFF00F0FF.toInt(),
    val tapEffectSize: Float = 1.2f,
    val tapEffectAlpha: Float = 0.85f,
    val tapEffectDurationMs: Float = 360f,
    // "glass_bubble", "neon_chip", "minimal_float", "classic", "hidden"
    val popupStyle: String = "glass_bubble",

    // Live animated GIF / photo keyboard background
    val liveBgEnabled: Boolean = true,
    val liveBgDimAlpha: Float = 0.28f,

    // Separate left / right split half photos (kept razor sharp — clips to 3D stepped shells!)
    val splitHalfBgEnabled: Boolean = true,
    val splitHalfBgOpacity: Float = 0.95f,
    val splitHalfBgDimAlpha: Float = 0.18f,
    val splitHalfBgBlur: Float = 0f, // legacy compat (unused — always razor sharp)

    // Custom photo on individual keys (sharp keycap finishes — zero blurry smudge!)
    val keyPhotoOpacity: Float = 0.92f,
    val keyPhotoBlur: Float = 0f, // legacy compat (unused — always razor sharp)
    val keyPhotoFinish: String = "sharp_matte", // "sharp_matte", "acrylic_glaze", "tinted_glass", "raw"
    val keyPhotoShowLabel: Boolean = true,
    val keyPhotoGlassOverlay: Boolean = true,

    // 3D Stepped Split Shells + AMOLED Underglow (hugs the real staggered key outline!)
    val splitShellEnabled: Boolean = true,
    val splitShellStyle: String = "smoked_acrylic", // "smoked_acrylic", "obsidian_3d", "neon_rim", "photo_fill", "off"
    val splitShellDepthDp: Float = 5.5f,
    val splitShellPaddingDp: Float = 4.5f,
    val splitShellCornerDp: Float = 12f,
    val splitShellOpacity: Float = 0.72f,
    val splitShellUnderglow: Float = 0.85f,
    val splitShellGlowSpreadDp: Float = 14f,
    val splitShellSyncColors: Boolean = false,
    val splitShellLeftColor: Int = 0xFF00F0FF.toInt(),
    val splitShellRightColor: Int = 0xFFFF2A85.toInt(),
    val splitShellRimWidthDp: Float = 1.6f,
    val splitShellShowScrews: Boolean = true,
    val splitShellTapPulse: Boolean = true,
    val splitSpacebarSeam: Boolean = true,

    // Cosmetic 3D Bridge Cables linking both split halves (custom photo maskable + tap pulse!)
    val bridgeCableEnabled: Boolean = true,
    val bridgeCableStyle: String = "coiled_aviator", // "coiled_aviator", "neon_tube", "braided_dual", "cyber_ribbon", "none"
    val bridgeCablePosition: Float = 0.14f, // vertical fraction along split gap (0=top, 1=bottom)
    val bridgeCableThicknessDp: Float = 7.5f,
    val bridgeCableGlow: Float = 0.85f,
    val bridgeCableUseAccent: Boolean = false,
    val bridgeCableColor: Int = 0xFFA855F7.toInt(),
    val bridgeCableTapPulse: Boolean = true,
    val bridgeCableShowPlugs: Boolean = true,
    val bridgeCableUsePhoto: Boolean = true,

    // Interactive Center Trackpad Divider (drag to move cursor + live thumb glow!)
    val trackpadEnabled: Boolean = true,
    val trackpadStyle: String = "trackpad_strip", // "trackpad_strip", "trackpad_orb", "invisible_gap"
    val trackpadSensitivity: Float = 1.0f,
    val trackpadVertical: Boolean = true,
    val trackpadHaptics: Boolean = true,
    val trackpadGlow: Float = 0.90f,
    val trackpadUsePhoto: Boolean = true,

    // Upgraded Suggestion Bar (calmly elevated above the number row!)
    val suggestionBarStyle: String = "oled_visor", // "oled_visor", "word_pods", "minimal_rim", "classic"
    val suggestionBarMatchAccent: Boolean = true,
    val suggestionBarAccentColor: Int = 0xFF00F0FF.toInt(),
    val suggestionBarOpacity: Float = 0.86f,
    val suggestionBarBottomGapDp: Float = 3f,
    val suggestionBarHighlightPrimary: Boolean = true,

    // Upgraded 3D Top Control Console row
    val topBar3dEnabled: Boolean = true,
    val topBar3dDepthDp: Float = 2.6f,
    val topBarLedPips: Boolean = true,

    // Smart auto-pair programming brackets/quotes + auto return to ABC
    val smartAutoPairEnabled: Boolean = true,
    val smartAutoPairQuotes: Boolean = true,
    val smartAutoPairBrackets: Boolean = true,
    val smartAutoPairAngles: Boolean = false,
    val smartAutoPairBacktick: Boolean = true,
    val smartAutoPairSwitchToAbc: Boolean = true,
    val smartAutoPairSkipCloser: Boolean = true,
    val smartAutoPairDeleteBoth: Boolean = true,

    // Satisfying tap sound packs
    // "creamy_thock", "water_drop", "soft_marble", "felt_whisper", "crisp_tactile", "system", "off"
    val soundPack: String = "creamy_thock",
    val soundVolume: Float = 0.90f,
    val soundPitchJitter: Boolean = true
) {
    fun clamped(): StudioDesignConfig = copy(
        deleteLeftGapDp = deleteLeftGapDp.coerceIn(0f, 36f),
        spacebarTopGapDp = spacebarTopGapDp.coerceIn(0f, 36f),
        horizontalGapScale = horizontalGapScale.coerceIn(0.4f, 2.5f),
        verticalGapScale = verticalGapScale.coerceIn(0.4f, 2.5f),
        rowHeightScale = rowHeightScale.coerceIn(0.8f, 1.45f),
        arrowRowHeightScale = arrowRowHeightScale.coerceIn(0.6f, 1.7f),
        glassTintStrength = glassTintStrength.coerceIn(0f, 0.50f),
        glassHighlightStrength = glassHighlightStrength.coerceIn(0f, 1.0f),
        glassRimBrightness = glassRimBrightness.coerceIn(0f, 1.0f),
        glassShadowDepth = glassShadowDepth.coerceIn(0f, 1.6f),
        glassCornerRadiusDp = glassCornerRadiusDp.coerceIn(2f, 24f),
        arrowIconBrightness = arrowIconBrightness.coerceIn(0.6f, 1.0f),
        tapEffectSize = tapEffectSize.coerceIn(0.6f, 2.2f),
        tapEffectAlpha = tapEffectAlpha.coerceIn(0.15f, 1.0f),
        tapEffectDurationMs = tapEffectDurationMs.coerceIn(180f, 700f),
        liveBgDimAlpha = liveBgDimAlpha.coerceIn(0f, 0.85f),
        splitHalfBgOpacity = splitHalfBgOpacity.coerceIn(0.15f, 1.0f),
        splitHalfBgDimAlpha = splitHalfBgDimAlpha.coerceIn(0f, 0.85f),
        splitHalfBgBlur = splitHalfBgBlur.coerceIn(0f, 18f),
        keyPhotoBlur = keyPhotoBlur.coerceIn(0f, 18f),
        splitDividerGlow = splitDividerGlow.coerceIn(0f, 1.0f),
        splitDividerWidthFraction = splitDividerWidthFraction.coerceIn(0.25f, 1.2f),
        splitDividerPhotoOpacity = splitDividerPhotoOpacity.coerceIn(0.1f, 1.0f),
        keyPhotoOpacity = keyPhotoOpacity.coerceIn(0.15f, 1.0f),
        splitShellDepthDp = splitShellDepthDp.coerceIn(0f, 12f),
        splitShellPaddingDp = splitShellPaddingDp.coerceIn(1f, 12f),
        splitShellCornerDp = splitShellCornerDp.coerceIn(4f, 22f),
        splitShellOpacity = splitShellOpacity.coerceIn(0.15f, 1.0f),
        splitShellUnderglow = splitShellUnderglow.coerceIn(0f, 1.0f),
        splitShellGlowSpreadDp = splitShellGlowSpreadDp.coerceIn(4f, 28f),
        splitShellRimWidthDp = splitShellRimWidthDp.coerceIn(0.5f, 3.5f),
        bridgeCablePosition = bridgeCablePosition.coerceIn(0.04f, 0.92f),
        bridgeCableThicknessDp = bridgeCableThicknessDp.coerceIn(3f, 16f),
        bridgeCableGlow = bridgeCableGlow.coerceIn(0f, 1.0f),
        trackpadSensitivity = trackpadSensitivity.coerceIn(0.4f, 2.5f),
        trackpadGlow = trackpadGlow.coerceIn(0f, 1.0f),
        suggestionBarOpacity = suggestionBarOpacity.coerceIn(0.2f, 1.0f),
        suggestionBarBottomGapDp = suggestionBarBottomGapDp.coerceIn(0f, 10f),
        topBar3dDepthDp = topBar3dDepthDp.coerceIn(0f, 6f),
        soundVolume = soundVolume.coerceIn(0f, 1.0f)
    )

    /** Applies [incoming] while preserving the user's spacing, lock, and sound choices if desired. */
    fun mergePreset(incoming: StudioDesignConfig, keepSpacing: Boolean): StudioDesignConfig {
        val merged = if (keepSpacing) {
            incoming.copy(
                deleteLeftGapDp = this.deleteLeftGapDp,
                spacebarTopGapDp = this.spacebarTopGapDp,
                horizontalGapScale = this.horizontalGapScale,
                verticalGapScale = this.verticalGapScale,
                rowHeightScale = this.rowHeightScale,
                arrowRowHeightScale = this.arrowRowHeightScale,
                neverSquishLettersForDelete = this.neverSquishLettersForDelete,
                sizeLocked = this.sizeLocked,
                keepSpacingOnPreset = this.keepSpacingOnPreset,
                liveBgEnabled = this.liveBgEnabled,
                liveBgDimAlpha = this.liveBgDimAlpha,
                splitHalfBgEnabled = this.splitHalfBgEnabled,
                splitHalfBgOpacity = this.splitHalfBgOpacity,
                splitHalfBgDimAlpha = this.splitHalfBgDimAlpha,
                splitHalfBgBlur = this.splitHalfBgBlur,
                keyPhotoBlur = this.keyPhotoBlur,
                keyPhotoFinish = this.keyPhotoFinish,
                trackpadEnabled = this.trackpadEnabled,
                trackpadSensitivity = this.trackpadSensitivity,
                trackpadVertical = this.trackpadVertical,
                trackpadHaptics = this.trackpadHaptics,
                smartAutoPairEnabled = this.smartAutoPairEnabled,
                smartAutoPairQuotes = this.smartAutoPairQuotes,
                smartAutoPairBrackets = this.smartAutoPairBrackets,
                smartAutoPairAngles = this.smartAutoPairAngles,
                smartAutoPairBacktick = this.smartAutoPairBacktick,
                smartAutoPairSwitchToAbc = this.smartAutoPairSwitchToAbc,
                smartAutoPairSkipCloser = this.smartAutoPairSkipCloser,
                smartAutoPairDeleteBoth = this.smartAutoPairDeleteBoth,
                soundPack = this.soundPack,
                soundVolume = this.soundVolume,
                soundPitchJitter = this.soundPitchJitter
            )
        } else {
            incoming.copy(
                sizeLocked = this.sizeLocked,
                keepSpacingOnPreset = this.keepSpacingOnPreset
            )
        }
        return merged.clamped()
    }
}

@Serializable
data class CustomStudioPreset(
    val id: String,
    val name: String,
    val config: StudioDesignConfig
)

data class StudioPreset(
    val id: String,
    val name: String,
    val description: String,
    val accentHex: Int,
    val secondaryHex: Int,
    val config: StudioDesignConfig
)

object StudioPresets {
    val all: List<StudioPreset> = listOf(
        StudioPreset(
            id = "acrylic_neon_deck",
            name = "Acrylic Neon Deck",
            description = "3D smoked acrylic shells, cyan/magenta underglow, coiled cable & strip trackpad",
            accentHex = 0xFF00F0FF.toInt(),
            secondaryHex = 0xFFFF2A85.toInt(),
            config = StudioDesignConfig(
                splitShellEnabled = true,
                splitShellStyle = "smoked_acrylic",
                splitShellDepthDp = 6f,
                splitShellUnderglow = 0.92f,
                splitShellGlowSpreadDp = 16f,
                splitShellSyncColors = false,
                splitShellLeftColor = 0xFF00F0FF.toInt(),
                splitShellRightColor = 0xFFFF2A85.toInt(),
                splitShellShowScrews = true,
                bridgeCableEnabled = true,
                bridgeCableStyle = "coiled_aviator",
                bridgeCablePosition = 0.14f,
                bridgeCableColor = 0xFFA855F7.toInt(),
                bridgeCableUseAccent = false,
                trackpadEnabled = true,
                trackpadStyle = "trackpad_strip",
                splitDividerStyle = "trackpad_strip",
                suggestionBarStyle = "oled_visor",
                topBarStyle = "spaceship",
                topBar3dEnabled = true,
                topBarLedPips = true,
                keyPhotoFinish = "sharp_matte"
            )
        ),
        StudioPreset(
            id = "obsidian_amber_orb",
            name = "Obsidian Amber Orb",
            description = "Matte 3D stealth shells, warm amber underglow, neon tube cable & orb trackpad",
            accentHex = 0xFFFF9E2C.toInt(),
            secondaryHex = 0xFFFF5E00.toInt(),
            config = StudioDesignConfig(
                glassTintColor = 0xFFFF9E2C.toInt(),
                useThemeAccentForGlass = false,
                splitDividerColor = 0xFFFF9E2C.toInt(),
                splitDividerSecondaryColor = 0xFFFF5E00.toInt(),
                splitShellEnabled = true,
                splitShellStyle = "obsidian_3d",
                splitShellDepthDp = 7f,
                splitShellOpacity = 0.88f,
                splitShellUnderglow = 0.88f,
                splitShellGlowSpreadDp = 15f,
                splitShellSyncColors = true,
                splitShellLeftColor = 0xFFFF9E2C.toInt(),
                splitShellRightColor = 0xFFFF5E00.toInt(),
                splitShellShowScrews = true,
                bridgeCableEnabled = true,
                bridgeCableStyle = "neon_tube",
                bridgeCablePosition = 0.18f,
                bridgeCableUseAccent = true,
                bridgeCableColor = 0xFFFF9E2C.toInt(),
                trackpadEnabled = true,
                trackpadStyle = "trackpad_orb",
                splitDividerStyle = "trackpad_orb",
                suggestionBarStyle = "word_pods",
                suggestionBarMatchAccent = false,
                suggestionBarAccentColor = 0xFFFF9E2C.toInt(),
                topBarStyle = "cyber_console",
                topBar3dEnabled = true,
                topBarLedPips = true,
                keyPhotoFinish = "sharp_matte"
            )
        ),
        StudioPreset(
            id = "easy_tap_comfort",
            name = "Easy-Tap Comfort",
            description = "Taller cushioned keys, bigger gaps & wider Delete push to stop mistaps",
            accentHex = 0xFF38BDF8.toInt(),
            secondaryHex = 0xFF22D3EE.toInt(),
            config = StudioDesignConfig(
                deleteLeftGapDp = 14f,
                spacebarTopGapDp = 14f,
                horizontalGapScale = 1.32f,
                verticalGapScale = 1.30f,
                rowHeightScale = 1.16f,
                arrowRowHeightScale = 1.18f,
                neverSquishLettersForDelete = true,
                glassRimBrightness = 0.92f,
                glassHighlightStrength = 0.65f,
                splitShellEnabled = true,
                splitShellStyle = "neon_rim",
                splitShellUnderglow = 0.45f,
                splitShellDepthDp = 3.5f,
                suggestionBarStyle = "word_pods",
                keyPhotoFinish = "sharp_matte",
                popupStyle = "glass_bubble",
                tapEffectStyle = "glass_pulse"
            )
        ),
        StudioPreset(
            id = "crystal_clear",
            name = "Crystal Clear",
            description = "Pure water-drop glass over your photo + glowing crack seam",
            accentHex = 0xFF38BDF8.toInt(),
            secondaryHex = 0xFFFF2A85.toInt(),
            config = StudioDesignConfig()
        ),
        StudioPreset(
            id = "cyberdeck",
            name = "Cyberdeck Split",
            description = "Neon cyan & magenta spine, spaceship top bar, crisp arrows",
            accentHex = 0xFF00F0FF.toInt(),
            secondaryHex = 0xFFFF2A85.toInt(),
            config = StudioDesignConfig(
                deleteLeftGapDp = 12f,
                spacebarTopGapDp = 12f,
                horizontalGapScale = 1.25f,
                verticalGapScale = 1.2f,
                rowHeightScale = 1.08f,
                arrowRowHeightScale = 1.1f,
                glassAllLetters = true,
                glassSpacebar = true,
                glassEnter = true,
                useThemeAccentForGlass = false,
                glassTintColor = 0xFF00F0FF.toInt(),
                glassTintStrength = 0.12f,
                glassHighlightStrength = 0.65f,
                glassRimBrightness = 0.72f,
                glassShadowDepth = 1.0f,
                glassCornerRadiusDp = 6f,
                arrowVisibilityStyle = "neon_rim",
                arrowUseCustomColor = true,
                arrowAccentColor = 0xFF00F0FF.toInt(),
                splitDividerStyle = "cyberdeck",
                splitDividerColor = 0xFF00F0FF.toInt(),
                splitDividerSecondaryColor = 0xFFFF2A85.toInt(),
                splitDividerGlow = 0.95f,
                splitDividerWidthFraction = 0.95f,
                topBarStyle = "cyber_console",
                topBarFullWidth = true,
                soundPack = "crisp_tactile",
                soundVolume = 0.90f
            )
        ),
        StudioPreset(
            id = "water_drop",
            name = "Water Droplet",
            description = "Soft glossy raindrop keys with fractured seam & bubble sound",
            accentHex = 0xFF60A5FA.toInt(),
            secondaryHex = 0xFF34D399.toInt(),
            config = StudioDesignConfig(
                deleteLeftGapDp = 10f,
                spacebarTopGapDp = 10f,
                horizontalGapScale = 1.15f,
                verticalGapScale = 1.15f,
                rowHeightScale = 1.06f,
                glassAllLetters = true,
                glassSpacebar = true,
                glassEnter = true,
                useThemeAccentForGlass = false,
                glassTintColor = 0xFF60A5FA.toInt(),
                glassTintStrength = 0.07f,
                glassHighlightStrength = 0.92f,
                glassRimBrightness = 0.50f,
                glassShadowDepth = 1.25f,
                glassCornerRadiusDp = 18f,
                arrowVisibilityStyle = "crystal_bold",
                arrowUseCustomColor = true,
                arrowAccentColor = 0xFF60A5FA.toInt(),
                splitDividerStyle = "fractured",
                splitDividerColor = 0xFF93C5FD.toInt(),
                splitDividerSecondaryColor = 0xFFFFFFFF.toInt(),
                splitDividerGlow = 0.95f,
                topBarStyle = "glass_dock",
                topBarFullWidth = true,
                soundPack = "water_drop",
                soundVolume = 0.92f
            )
        ),
        StudioPreset(
            id = "emerald_mist",
            name = "Emerald Mist",
            description = "Cool jade crystal caps, neon rails & soft marble taps",
            accentHex = 0xFF10B981.toInt(),
            secondaryHex = 0xFF06B6D4.toInt(),
            config = StudioDesignConfig(
                deleteLeftGapDp = 9f,
                spacebarTopGapDp = 10f,
                horizontalGapScale = 1.15f,
                rowHeightScale = 1.05f,
                glassAllLetters = true,
                glassTintColor = 0xFF10B981.toInt(),
                glassTintStrength = 0.13f,
                glassHighlightStrength = 0.52f,
                glassRimBrightness = 0.55f,
                glassShadowDepth = 0.90f,
                glassCornerRadiusDp = 11f,
                arrowVisibilityStyle = "solid_accent",
                arrowUseCustomColor = true,
                arrowAccentColor = 0xFF10B981.toInt(),
                splitDividerStyle = "neon_rail",
                splitDividerColor = 0xFF10B981.toInt(),
                splitDividerSecondaryColor = 0xFF2DD4BF.toInt(),
                splitDividerGlow = 0.85f,
                topBarStyle = "neon_pills",
                topBarFullWidth = true,
                soundPack = "soft_marble",
                soundVolume = 0.90f
            )
        ),
        StudioPreset(
            id = "sunset_amber",
            name = "Sunset Amber",
            description = "Warm golden glass sheen, fractured amber crack & whisper taps",
            accentHex = 0xFFF59E0B.toInt(),
            secondaryHex = 0xFFFB7185.toInt(),
            config = StudioDesignConfig(
                deleteLeftGapDp = 10f,
                spacebarTopGapDp = 10f,
                horizontalGapScale = 1.1f,
                rowHeightScale = 1.05f,
                glassAllLetters = true,
                glassTintColor = 0xFFF59E0B.toInt(),
                glassTintStrength = 0.14f,
                glassHighlightStrength = 0.62f,
                glassRimBrightness = 0.56f,
                glassShadowDepth = 0.85f,
                glassCornerRadiusDp = 13f,
                arrowVisibilityStyle = "neon_rim",
                arrowUseCustomColor = true,
                arrowAccentColor = 0xFFFBBF24.toInt(),
                splitDividerStyle = "fractured",
                splitDividerColor = 0xFFF59E0B.toInt(),
                splitDividerSecondaryColor = 0xFFFB7185.toInt(),
                splitDividerGlow = 0.92f,
                topBarStyle = "spaceship",
                topBarFullWidth = true,
                soundPack = "felt_whisper",
                soundVolume = 0.95f
            )
        ),
        StudioPreset(
            id = "stealth_obsidian",
            name = "Stealth Smoked",
            description = "Clean subtle rims, minimal glare, ultra-quiet felt taps",
            accentHex = 0xFF94A3B8.toInt(),
            secondaryHex = 0xFF475569.toInt(),
            config = StudioDesignConfig(
                deleteLeftGapDp = 10f,
                spacebarTopGapDp = 10f,
                horizontalGapScale = 1.15f,
                rowHeightScale = 1.06f,
                glassAllLetters = true,
                glassTintColor = 0xFF0F172A.toInt(),
                glassTintStrength = 0.24f,
                glassHighlightStrength = 0.25f,
                glassRimBrightness = 0.36f,
                glassShadowDepth = 0.55f,
                glassCornerRadiusDp = 9f,
                arrowVisibilityStyle = "crystal_bold",
                arrowUseCustomColor = true,
                arrowAccentColor = 0xFFE2E8F0.toInt(),
                splitDividerStyle = "minimal",
                splitDividerColor = 0xFF94A3B8.toInt(),
                splitDividerSecondaryColor = 0xFF38BDF8.toInt(),
                splitDividerGlow = 0.55f,
                topBarStyle = "spaceship",
                topBarFullWidth = true,
                soundPack = "felt_whisper",
                soundVolume = 0.85f
            )
        ),
        StudioPreset(
            id = "classic",
            name = "Factory Classic",
            description = "Default flat keys, plain top bar, no divider, system sound",
            accentHex = 0xFF64748B.toInt(),
            secondaryHex = 0xFF94A3B8.toInt(),
            config = StudioDesignConfig(
                deleteLeftGapDp = 0f,
                spacebarTopGapDp = 0f,
                horizontalGapScale = 1.0f,
                verticalGapScale = 1.0f,
                rowHeightScale = 1.0f,
                arrowRowHeightScale = 1.0f,
                glassAllLetters = false,
                glassSpacebar = false,
                glassEnter = false,
                useThemeAccentForGlass = true,
                glassTextShadow = false,
                arrowVisibilityStyle = "crystal",
                arrowUseCustomColor = false,
                splitDividerStyle = "none",
                topBarStyle = "plain",
                topBarFullWidth = false,
                soundPack = "system",
                soundVolume = 0.85f
            )
        )
    )
}

val StudioAccentSwatches: List<Pair<String, Int>> = listOf(
    "Cyan" to 0xFF00F0FF.toInt(),
    "Sky" to 0xFF38BDF8.toInt(),
    "Magenta" to 0xFFFF2A85.toInt(),
    "Violet" to 0xFFA855F7.toInt(),
    "Emerald" to 0xFF10B981.toInt(),
    "Lime" to 0xFF84CC16.toInt(),
    "Amber" to 0xFFF59E0B.toInt(),
    "Coral" to 0xFFFB7185.toInt(),
    "Ice" to 0xFFFFFFFF.toInt(),
    "Obsidian" to 0xFF0F172A.toInt()
)

val StudioDesignSetting = SettingsKey(
    stringPreferencesKey("studio_design_v1"),
    ""
)

val StudioCustomPresetsSetting = SettingsKey(
    stringPreferencesKey("studio_custom_presets_v1"),
    "[]"
)

val StudioSavedSizingSnapshotSetting = SettingsKey(
    stringPreferencesKey("studio_saved_sizing_snapshot_v1"),
    ""
)

object StudioConfigStore {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Volatile
    private var cached: StudioDesignConfig? = null

    private val _state = MutableStateFlow(StudioDesignConfig())
    val state: StateFlow<StudioDesignConfig> = _state.asStateFlow()

    fun decode(raw: String): StudioDesignConfig {
        if (raw.isBlank()) return StudioDesignConfig()
        return try {
            json.decodeFromString<StudioDesignConfig>(raw).clamped()
        } catch (_: Exception) {
            StudioDesignConfig()
        }
    }

    fun encode(config: StudioDesignConfig): String {
        return json.encodeToString(config.clamped())
    }

    @JvmStatic
    fun get(context: Context): StudioDesignConfig {
        cached?.let { return it }
        val loaded = try {
            decode(context.applicationContext.getSettingBlocking(StudioDesignSetting))
        } catch (_: Exception) {
            StudioDesignConfig()
        }
        cached = loaded
        _state.value = loaded
        return loaded
    }

    @JvmStatic
    fun getCachedOrDefault(): StudioDesignConfig = cached ?: StudioDesignConfig()

    suspend fun save(context: Context, config: StudioDesignConfig) {
        val clean = config.clamped()
        cached = clean
        _state.value = clean
        context.applicationContext.setSetting(StudioDesignSetting, encode(clean))
    }

    fun updateCacheFromRaw(raw: String) {
        val clean = decode(raw)
        cached = clean
        _state.value = clean
    }

    // User-saved custom presets
    fun getCustomPresets(context: Context): List<CustomStudioPreset> {
        return try {
            val raw = context.applicationContext.getSettingBlocking(StudioCustomPresetsSetting)
            if (raw.isBlank()) emptyList() else json.decodeFromString<List<CustomStudioPreset>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun saveCustomPresets(context: Context, presets: List<CustomStudioPreset>) {
        context.applicationContext.setSetting(StudioCustomPresetsSetting, json.encodeToString(presets))
    }

    // Exact saved keyboard size/position snapshot (muscle memory backup)
    fun getSavedSizingSnapshot(context: Context): String {
        return try {
            context.applicationContext.getSettingBlocking(StudioSavedSizingSnapshotSetting)
        } catch (_: Exception) {
            ""
        }
    }

    suspend fun saveSizingSnapshot(context: Context, snapshotJson: String) {
        context.applicationContext.setSetting(StudioSavedSizingSnapshotSetting, snapshotJson)
    }
}
