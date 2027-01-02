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
data class SideModuleItem(
    val id: String = "m1",
    val enabled: Boolean = true,
    val style: String = "fan", // "fan", "dual_fan", "vent", "heatpipe", "usb_hub", "oled_meter", "toggle_bank", "audio_jacks"
    val x: Float = 0.04f,      // 0..1 across full keyboard+monitor canvas
    val y: Float = 0.44f,      // 0..1 top of monitor bar to bottom of keyboard
    val sizeDp: Float = 30f,
    val color: Int = 0xFFF97316.toInt(),
    val brightness: Float = 1.0f,
    val speed: Float = 0.9f,
    val glow: Float = 0.72f,
    val locked: Boolean = false
)

fun defaultSideModules(): List<SideModuleItem> = listOf(
    // Top-left & Top-right cooling fans + Bottom-left & Bottom-right chunky exhaust vents!
    SideModuleItem(id = "fl", style = "fan", x = 0.045f, y = 0.46f, sizeDp = 30f, color = 0xFF22D3EE.toInt(), brightness = 1.05f, speed = 0.95f, glow = 0.78f),
    SideModuleItem(id = "fr", style = "fan", x = 0.955f, y = 0.46f, sizeDp = 30f, color = 0xFF22D3EE.toInt(), brightness = 1.05f, speed = 0.95f, glow = 0.78f),
    SideModuleItem(id = "vl", style = "vent", x = 0.045f, y = 0.76f, sizeDp = 28f, color = 0xFFF97316.toInt(), brightness = 1.0f, speed = 0f, glow = 0.72f),
    SideModuleItem(id = "vr", style = "vent", x = 0.955f, y = 0.76f, sizeDp = 28f, color = 0xFFF97316.toInt(), brightness = 1.0f, speed = 0f, glow = 0.72f)
)

@Serializable
data class CustomCableItem(
    val id: String = "c1",
    val enabled: Boolean = true,
    val style: String = "braided_coil", // "braided_coil", "coiled", "thick_usb", "dual_wire", "ribbon"
    val startX: Float = 0.14f,
    val startY: Float = 0.00f,
    val endX: Float = 0.06f,
    val endY: Float = 0.42f,
    val curveX: Float = -26f,
    val curveY: Float = 10f,
    val coilCount: Int = 8,
    val coilWidthDp: Float = 11f,
    val thicknessDp: Float = 3.8f,
    val plugStyle: String = "usb_c", // "usb_c", "hdmi", "aviator", "bare"
    val plugAngle: String = "auto", // legacy shared fallback: "auto", "up", "down", "left", "right", "vertical", "horizontal", "follow"
    val startPlugAngle: String = "", // independent start direction (blank = use plugAngle / smart auto)
    val endPlugAngle: String = "",   // independent end direction (blank = use plugAngle / smart auto)
    val startPlugStyle: String = "", // optional independent start connector style (blank = use plugStyle)
    val endPlugStyle: String = "",   // optional independent end connector style (blank = use plugStyle)
    val color: Int = 0xFF22D3EE.toInt(),
    val glow: Float = 0.35f,
    val locked: Boolean = false
)

fun defaultCustomCables(): List<CustomCableItem> = listOf(
    // 1. Left monitor bottom (DOWN) -> top-left fan top (UP) (dual braided cyan/slate!)
    CustomCableItem(
        id = "tl", style = "dual_braid",
        startX = 0.145f, startY = 0.25f, endX = 0.048f, endY = 0.405f,
        curveX = -16f, curveY = 4f, coilCount = 8, coilWidthDp = 7f,
        thicknessDp = 3.2f, plugStyle = "usb_c_boot", plugAngle = "auto",
        startPlugAngle = "down", endPlugAngle = "up",
        startPlugStyle = "hdmi_latch", endPlugStyle = "usb_c_boot",
        color = 0xFF22D3EE.toInt(), glow = 0.42f
    ),
    // 2. Top-left fan bottom (DOWN) -> left split side edge (LEFT, horizontal into keyboard!)
    CustomCableItem(
        id = "fl_kb", style = "tight_coil",
        startX = 0.048f, startY = 0.485f, endX = 0.118f, endY = 0.56f,
        curveX = -12f, curveY = 10f, coilCount = 8, coilWidthDp = 5.4f,
        thicknessDp = 2.8f, plugStyle = "dc_barrel", plugAngle = "auto",
        startPlugAngle = "down", endPlugAngle = "left",
        startPlugStyle = "dc_barrel", endPlugStyle = "aviator_gx16",
        color = 0xFF38BDF8.toInt(), glow = 0.36f
    ),
    // 3. Center monitor bottom (DOWN) -> left split inner wall (RIGHT)
    CustomCableItem(
        id = "tc", style = "triple_loom",
        startX = 0.48f, startY = 0.25f, endX = 0.445f, endY = 0.45f,
        curveX = 12f, curveY = 8f, coilCount = 7, coilWidthDp = 7f,
        thicknessDp = 3.0f, plugStyle = "rj45_clip", plugAngle = "auto",
        startPlugAngle = "down", endPlugAngle = "right",
        startPlugStyle = "rj45_clip", endPlugStyle = "rj45_clip",
        color = 0xFFF97316.toInt(), glow = 0.34f
    ),
    // 4. Right monitor bottom (DOWN) -> top-right fan top (UP) (dual braided amber!)
    CustomCableItem(
        id = "tr", style = "dual_braid",
        startX = 0.855f, startY = 0.25f, endX = 0.952f, endY = 0.405f,
        curveX = 16f, curveY = 4f, coilCount = 8, coilWidthDp = 7f,
        thicknessDp = 3.2f, plugStyle = "hdmi_latch", plugAngle = "auto",
        startPlugAngle = "down", endPlugAngle = "up",
        startPlugStyle = "hdmi_latch", endPlugStyle = "usb_c_boot",
        color = 0xFFF97316.toInt(), glow = 0.42f
    ),
    // 5. Top-right fan bottom (DOWN) -> right split side edge (RIGHT, horizontal into keyboard!)
    CustomCableItem(
        id = "fr_kb", style = "tight_coil",
        startX = 0.952f, startY = 0.485f, endX = 0.882f, endY = 0.56f,
        curveX = 12f, curveY = 10f, coilCount = 8, coilWidthDp = 5.4f,
        thicknessDp = 2.8f, plugStyle = "dc_barrel", plugAngle = "auto",
        startPlugAngle = "down", endPlugAngle = "right",
        startPlugStyle = "dc_barrel", endPlugStyle = "aviator_gx16",
        color = 0xFFF97316.toInt(), glow = 0.36f
    )
)

@Serializable
data class StudioDesignConfig(
    // Anti-mistap spacing & key sizing
    val deleteLeftGapDp: Float = 8f,
    val spacebarTopGapDp: Float = 8f,
    val horizontalGapScale: Float = 1.0f,
    val verticalGapScale: Float = 1.0f,
    val rowHeightScale: Float = 1.0f,
    val arrowRowHeightScale: Float = 1.0f,
    val arrowRowTopGapDp: Float = 0.0f,
    // Keep every letter key full-width and push Delete right into outer screen margin instead of squishing letters
    val neverSquishLettersForDelete: Boolean = true,

    // Lock keyboard size & position so muscle memory never gets accidentally shifted
    val sizeLocked: Boolean = false,
    // Safe preset loading: don't wipe spacing/sizes when switching visual themes
    val keepSpacingOnPreset: Boolean = true,

    // Crystal water-drop glass look (stays clear so background photo shows right through)
    val glassAllLetters: Boolean = false,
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
    val topBarStyle: String = "sculpted_3d",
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
    // "keycap_3d", "hud_reticle", "typewriter_stamp", "desk_bubble", "crt_chip",
    // "ribbon_banner", "holo_prism", "gauge_dial", "comic_pop", "stealth_rim", "classic", "hidden"
    val popupStyle: String = "keycap_3d",
    val popupDurationMs: Float = 380f,
    val popupScale: Float = 1.12f,
    val popupRiseDp: Float = 10f,
    val popupBgOpacity: Float = 0.94f,
    val popupUseThemeAccent: Boolean = true,
    val popupAccentColor: Int = 0xFF1F6E73.toInt(),

    // Live animated GIF / photo keyboard background
    val liveBgEnabled: Boolean = true,
    val liveBgDimAlpha: Float = 0.28f,
    val liveBgScale: Float = 1.0f,
    val liveBgOffsetX: Float = 0.0f,
    val liveBgOffsetY: Float = 0.0f,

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

    // Split keyboard layout helpers (full edge-to-edge space + duplicate 'y' on left half + separate number row!)
    val splitDuplicateY: Boolean = true,
    val splitFullEdge: Boolean = false,
    // "separate_full" (fixed full-width bar above splits), "fixed_aligned", "split_halves"
    val splitNumberRowMode: String = "separate_full",
    val numberRowBottomGapDp: Float = 5.0f,
    val splitShellIncludeNumbers: Boolean = false,
    val splitShellIncludeBottom: Boolean = false,
    val splitBottomRow: Boolean = true,
    val splitArrowRow: Boolean = true,
    val bottomKeyGapDp: Float = 2.0f,
    val bottomFunctionalWidthScale: Float = 1.0f,

    // Solid 3D Stepped Split Blocks (exact sharp-cornered staircase outline hugging every row!)
    val splitShellEnabled: Boolean = true,
    // "solid_matte", "brushed_metal", "carbon_weave", "cozy_wood", "smoked_acrylic", "obsidian_3d", "neon_rim", "photo_fill", "off"
    val splitShellStyle: String = "solid_matte",
    val splitShellDepthDp: Float = 6.5f,
    val splitShellPaddingDp: Float = 4.0f,
    val splitShellCornerDp: Float = 5f,
    val splitShellOpacity: Float = 0.96f,
    val splitShellUnderglow: Float = 0.42f,
    val splitShellGlowSpreadDp: Float = 12f,
    val splitShellSyncColors: Boolean = true,
    val splitShellUseBodyColor: Boolean = true,
    val splitShellBodyColor: Int = 0xFF1F6E73.toInt(),
    val splitShellLeftColor: Int = 0xFFEA580C.toInt(),
    val splitShellRightColor: Int = 0xFFEA580C.toInt(),
    val splitShellRgbKeys: Boolean = false,
    val splitShellRimWidthDp: Float = 1.6f,
    val splitShellShowScrews: Boolean = true,
    val splitShellTapPulse: Boolean = true,
    val splitSpacebarSeam: Boolean = false,

    // Cosmetic 3D Bridge Cables linking both split blocks (machined plugs + spark dot + photo mask!)
    val bridgeCableEnabled: Boolean = true,
    // "top_arc", "s_curve", "coiled_aviator", "braided_dual", "neon_tube", "spacebar_bridge", "cyber_ribbon", "none"
    val bridgeCableStyle: String = "top_arc",
    val bridgeCablePosition: Float = 0.20f, // vertical fraction along split gap (0=top, 1=bottom)
    val bridgeCableSag: Float = 0.0f, // -1 (high arch) to +1 (deep sag)
    val bridgeCableThicknessDp: Float = 7.0f,
    val bridgeCableGlow: Float = 0.55f,
    val bridgeCableUseAccent: Boolean = true,
    val bridgeCableColor: Int = 0xFFEA580C.toInt(),
    val bridgeCableTapPulse: Boolean = true,
    val bridgeCableShowPlugs: Boolean = true,
    val bridgeCableUsePhoto: Boolean = true,
    // Extreme cable controls: full 2D X/Y anchor placement, horizontal/vertical curve bend, coil frequency & size, layer & spark speed
    val bridgeCableCustomAnchors: Boolean = false,
    val bridgeCableStartX: Float = 0.42f,
    val bridgeCableStartY: Float = 0.25f,
    val bridgeCableEndX: Float = 0.58f,
    val bridgeCableEndY: Float = 0.25f,
    val bridgeCableCurveX: Float = 0.0f,
    val bridgeCableCurveY: Float = -22.0f,
    val bridgeCableCoilCount: Float = 9.0f,
    val bridgeCableCoilWidthDp: Float = 9.0f,
    val bridgeCablePlugScale: Float = 1.0f,
    val bridgeCableLayer: String = "front", // "front" or "behind_keys"
    val bridgeCableTapSpeedMs: Float = 360.0f,
    // Middle cable energy/glow signal style ("comet_orb", "plasma_bolt", "data_packets", "dual_collision", "fiber_core", "heartbeat_wave", "neon_halo", "spark_dot", "off")
    val bridgeCableGlowStyle: String = "comet_orb",
    val bridgeCableGlowUseCustomColor: Boolean = false,
    val bridgeCableGlowColor: Int = 0xFF22D3EE.toInt(),
    val bridgeCableStartPlugStyle: String = "aviator_gx16",
    val bridgeCableEndPlugStyle: String = "aviator_gx16",
    val bridgeCableStartPlugAngle: String = "right",
    val bridgeCableEndPlugAngle: String = "left",

    // Interactive Center Trackpad Divider (drag to move cursor + live thumb glow!)
    val trackpadEnabled: Boolean = true,
    val trackpadStyle: String = "trackpad_strip", // "trackpad_strip", "trackpad_orb", "invisible_gap"
    val trackpadSensitivity: Float = 1.0f,
    val trackpadVertical: Boolean = true,
    val trackpadHaptics: Boolean = true,
    val trackpadGlow: Float = 0.90f,
    val trackpadUsePhoto: Boolean = true,

    // Upgraded Suggestion Bar (elevated 3D visor/pods with independent warm/cozy color!)
    val suggestionBarStyle: String = "quad_monitors", // "quad_monitors", "crt_amber", "classic"
    val suggestionBarMatchAccent: Boolean = false,
    val suggestionBarAccentColor: Int = 0xFFEA580C.toInt(),
    val suggestionBarOpacity: Float = 0.86f,
    val suggestionBarBottomGapDp: Float = 3f,
    val suggestionBarHighlightPrimary: Boolean = true,

    // Upgraded 3D Top Control Console row
    val topBar3dEnabled: Boolean = true,
    val topBar3dDepthDp: Float = 2.6f,
    val topBar3dRimMode: String = "gunmetal", // "classic", "gunmetal", "silver", "accent"
    val topBar3dRimStrength: Float = 0.72f,
    val topBarLedPips: Boolean = false,
    val topBarHeightDp: Float = 50.0f,
    val topBarIconSizeDp: Float = 21.0f,

    // Smart auto-pair programming brackets/quotes + auto return to ABC
    val smartAutoPairEnabled: Boolean = true,
    val smartAutoPairQuotes: Boolean = true,
    val smartAutoPairBrackets: Boolean = true,
    val smartAutoPairAngles: Boolean = false,
    val smartAutoPairBacktick: Boolean = true,
    val smartAutoPairSwitchToAbc: Boolean = true,
    val smartAutoPairSkipCloser: Boolean = true,
    val smartAutoPairDeleteBoth: Boolean = true,

    // Comfortable side margin, center gap protection (stops left-Y collision!), spacebar stick-out
    val splitSideMarginDp: Float = 8.0f,
    val splitCenterGapMinDp: Float = 10.0f,
    val splitSpacebarStickOutDp: Float = 0.0f,

    // Comma vs Emoji thumb comfort controls
    val commaWidthScale: Float = 1.25f,
    val emojiWidthScale: Float = 0.85f,
    val commaEmojiExtraGapDp: Float = 4.0f,

    // Photo wrap mode: "block_wrap" clips left/right photo strictly to each stepped block body!
    val splitHalfPhotoWrapMode: String = "block_wrap",

    // True 3D Sculpted Keycaps (physical vertical skirt/side wall + bevel + dish + travel!)
    val keycap3dEnabled: Boolean = true,
    // "sculpted_matte", "beveled_pbt", "pillowed_toy", "machined_metal", "retro_dish", "flat_solid"
    val keycap3dStyle: String = "sculpted_matte",
    val keycap3dDepthDp: Float = 4.2f,
    val keycap3dBevel: Float = 0.65f,
    val keycap3dRimMode: String = "classic", // "classic", "gunmetal", "silver", "accent"
    val keycap3dRimStrength: Float = 0.68f,
    val keycap3dUseCustomColor: Boolean = true,
    val keycap3dColor: Int = 0xFF232B34.toInt(),
    val keycap3dFuncColor: Int = 0xFF1A222C.toInt(),
    val keycap3dEnterColor: Int = 0xFFEA580C.toInt(),
    val keycap3dSpaceColor: Int = 0xFF202A34.toInt(),
    val keycap3dTextColor: Int = 0xFFF8FAFC.toInt(),

    // Edge Hardware Accessories (fills comfortable outer side margins — NOT jamming keys to bezel!)
    // "none", "usb_glow_bars", "side_cables", "status_leds", "metal_brackets", "dual_usb_ports", "vent_grilles", "cyber_rails"
    val edgeAccessoryStyle: String = "usb_glow_bars",
    val edgeAccessoryColor: Int = 0xFFFF7A18.toInt(),
    val edgeAccessoryGlow: Float = 0.72f,

    // Top bar extra transparency & spacing control
    val topBarBgOpacity: Float = 0.88f,
    val topBarKeyGapDp: Float = 4.0f,
    val topBarShowLiveBg: Boolean = true,
    val topBarTrayOpacity: Float = 0.20f,

    // Cyberdeck hardware monitor display & attachable cable controls
    val suggestionBarGapDp: Float = 2.0f,
    val suggestionBarHeightDp: Float = 46.0f,
    val suggestionBarChassisColor: Int = 0xFFE65C1C.toInt(),
    val suggestionBarBoltsEnabled: Boolean = true,
    val suggestionBarSheenEnabled: Boolean = true,
    val suggestionBarMonitorCables: Boolean = true,
    val suggestionBarCableStyle: String = "coiled", // "coiled", "braided", "thick_usb", "ribbon", "dual_parallel", "off"
    val suggestionBarCableDropToKeys: Boolean = true,
    val suggestionBarCablePlugStyle: String = "hdmi_chunky", // "hdmi_chunky", "usb_c", "aviator", "bare"
    val suggestionBarCableThicknessDp: Float = 3.2f,
    val suggestionBarCableSagDp: Float = 10.0f,
    val suggestionBarCableCoilCount: Int = 9,
    val suggestionBarCableOffsetXDp: Float = 0.0f,
    val suggestionBarCableGlow: Float = 0.25f,
    val suggestionBarCableColor: Int = 0xFF202630.toInt(),
    // 3D angled desk-monitor tilt & real backlit screen physics
    val suggestionBarFullWidth: Boolean = true,
    val suggestionBarHideExpandButton: Boolean = true,
    val suggestionBarTiltDeg: Float = 22.0f,
    val suggestionBarScreenBrightness: Float = 0.95f,
    val suggestionBarScreenTint: String = "cyber_teal",
    val suggestionBarScreenScanlines: Boolean = true,
    val suggestionBarScreenGlow: Float = 0.48f,
    val suggestionBarScreenGlare: Boolean = true,
    // Protruding 3D monitor hardware (top knobs, carry handle, antennas, dongles, rig wires, curved pods)
    val suggestionBarHeadroomDp: Float = 8.0f,
    val suggestionBarCurveDeg: Float = 10.0f,
    val suggestionBarRigWires: Boolean = true,
    val suggestionBarTopAddon: String = "auto", // "auto", "knobs", "handle", "antennas", "dongles", "none"
    // Add/remove-able multi-cable braided coils anywhere on the keyboard canvas
    val customCablesEnabled: Boolean = true,
    val customCablesOverlayMode: Boolean = true, // draws in full-width overlay across BOTH monitors & keys!
    val customCables: List<CustomCableItem> = defaultCustomCables(),
    // Full-width outer-margin cooling vents, heat-pipes & spinning ARGB fans!
    val sideFanEnabled: Boolean = true,
    val sideFanStyle: String = "cyber_vents_fan", // "argb_fan", "dual_mini_fans", "industrial_vent", "heatpipe_vent", "cyber_vents_fan", "off"
    val sideFanSides: String = "both", // "both", "left", "right"
    val sideFanSizeDp: Float = 30.0f,
    val sideFanSpeed: Float = 0.85f,
    val sideFanY: Float = 0.62f,
    val sideFanOffsetXDp: Float = 2.0f,
    val sideFanArgb: Boolean = false,
    val sideFanColor: Int = 0xFF22D3EE.toInt(),
    val sideFanBrightness: Float = 1.05f,
    val sideFanMode: String = "solid", // "solid", "dual_tone", "ice_pulse", "fire_ember", "rainbow_ring"
    val sideFanGlow: Float = 0.72f,
    // Unlimited add/remove side hardware modules (fans on top + vents on bottom + USB hubs + OLED meters!)
    val sideModulesEnabled: Boolean = true,
    val sideModules: List<SideModuleItem> = defaultSideModules(),

    // Center trackpad manual positioning
    val trackpadOffsetXDp: Float = 0.0f,
    val trackpadOffsetYDp: Float = 0.0f,
    val trackpadWidthDp: Float = 22.0f,

    // Nixie Tube Number Row (6 realistic glass tube styles above 1..0!)
    val nixieEnabled: Boolean = true,
    val nixieStyle: String = "walnut_in14", // walnut_in14, brushed_brass, dark_cyber, vintage_bakelite, neon_ice, naked_socket
    val nixieColor: Int = 0xFFFF6A00.toInt(),
    val nixieShowBase: Boolean = true,
    val nixieScale: Float = 1.0f,
    val nixieHeightScale: Float = 1.0f,
    val nixieOffsetYDp: Float = 0.0f,
    val nixieSpacingScale: Float = 1.0f,
    val nixieBrightness: Float = 1.05f,
    val nixieGlow: Float = 0.85f,
    val nixieBaseSpill: Float = 0.82f,

    // Speed-reactive hardware lighting (Amp Jewel Lamps, Warm VU Meters, Vacuum Tubes & Nixie Row!)
    val lightsReactToTyping: Boolean = true,
    val lightsReactiveStrength: Float = 0.85f,
    val ambientDeskGlowEnabled: Boolean = false,
    val ambientDeskGlowColor: Int = 0xFFFF7A18.toInt(),
    val ambientDeskGlowStrength: Float = 0.45f,

    // Small unique tactile typing feedback features
    val activeRowHighlightEnabled: Boolean = true,
    val splitGapBeaconEnabled: Boolean = true,
    val typingEnergyBarEnabled: Boolean = false,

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
        arrowRowHeightScale = arrowRowHeightScale.coerceIn(0.35f, 1.7f),
        arrowRowTopGapDp = arrowRowTopGapDp.coerceIn(0f, 28f),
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
        liveBgScale = liveBgScale.coerceIn(1.0f, 3.5f),
        liveBgOffsetX = liveBgOffsetX.coerceIn(-1.0f, 1.0f),
        liveBgOffsetY = liveBgOffsetY.coerceIn(-1.0f, 1.0f),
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
        splitShellCornerDp = splitShellCornerDp.coerceIn(2f, 16f),
        numberRowBottomGapDp = numberRowBottomGapDp.coerceIn(0f, 22f),
        bridgeCableSag = bridgeCableSag.coerceIn(-2.5f, 2.5f),
        bridgeCablePosition = bridgeCablePosition.coerceIn(-0.15f, 1.15f),
        bridgeCableThicknessDp = bridgeCableThicknessDp.coerceIn(1.5f, 22f),
        bridgeCableGlow = bridgeCableGlow.coerceIn(0f, 1.4f),
        bridgeCableStartX = bridgeCableStartX.coerceIn(-0.02f, 1.02f),
        bridgeCableStartY = bridgeCableStartY.coerceIn(-0.02f, 1.02f),
        bridgeCableEndX = bridgeCableEndX.coerceIn(-0.02f, 1.02f),
        bridgeCableEndY = bridgeCableEndY.coerceIn(-0.02f, 1.02f),
        bridgeCableCurveX = bridgeCableCurveX.coerceIn(-180f, 180f),
        bridgeCableCurveY = bridgeCableCurveY.coerceIn(-180f, 180f),
        bridgeCableCoilCount = bridgeCableCoilCount.coerceIn(2f, 32f),
        bridgeCableCoilWidthDp = bridgeCableCoilWidthDp.coerceIn(2f, 30f),
        bridgeCablePlugScale = bridgeCablePlugScale.coerceIn(0f, 2.5f),
        bridgeCableTapSpeedMs = bridgeCableTapSpeedMs.coerceIn(100f, 950f),
        topBarHeightDp = topBarHeightDp.coerceIn(36f, 68f),
        topBarIconSizeDp = topBarIconSizeDp.coerceIn(14f, 28f),
        splitShellOpacity = splitShellOpacity.coerceIn(0.15f, 1.0f),
        splitShellUnderglow = splitShellUnderglow.coerceIn(0f, 1.0f),
        splitShellGlowSpreadDp = splitShellGlowSpreadDp.coerceIn(4f, 28f),
        splitShellRimWidthDp = splitShellRimWidthDp.coerceIn(0.5f, 3.5f),
        bottomKeyGapDp = bottomKeyGapDp.coerceIn(0f, 14f),
        bottomFunctionalWidthScale = bottomFunctionalWidthScale.coerceIn(0.65f, 1.35f),
        trackpadSensitivity = trackpadSensitivity.coerceIn(0.4f, 2.5f),
        trackpadGlow = trackpadGlow.coerceIn(0f, 1.0f),
        suggestionBarOpacity = suggestionBarOpacity.coerceIn(0.2f, 1.0f),
        suggestionBarBottomGapDp = suggestionBarBottomGapDp.coerceIn(0f, 24f),
        topBar3dDepthDp = topBar3dDepthDp.coerceIn(0f, 6f),
        topBar3dRimStrength = topBar3dRimStrength.coerceIn(0f, 1f),
        splitSideMarginDp = splitSideMarginDp.coerceIn(0f, 90f),
        splitCenterGapMinDp = splitCenterGapMinDp.coerceIn(4f, 32f),
        splitSpacebarStickOutDp = splitSpacebarStickOutDp.coerceIn(-16f, 20f),
        commaWidthScale = commaWidthScale.coerceIn(0.65f, 2.2f),
        emojiWidthScale = emojiWidthScale.coerceIn(0.55f, 1.5f),
        commaEmojiExtraGapDp = commaEmojiExtraGapDp.coerceIn(0f, 14f),
        keycap3dDepthDp = keycap3dDepthDp.coerceIn(0f, 9f),
        keycap3dBevel = keycap3dBevel.coerceIn(0f, 1f),
        keycap3dRimStrength = keycap3dRimStrength.coerceIn(0f, 1f),
        edgeAccessoryGlow = edgeAccessoryGlow.coerceIn(0f, 1f),
        topBarBgOpacity = topBarBgOpacity.coerceIn(0f, 1f),
        topBarKeyGapDp = topBarKeyGapDp.coerceIn(0f, 10f),
        topBarTrayOpacity = topBarTrayOpacity.coerceIn(0f, 1f),
        suggestionBarGapDp = suggestionBarGapDp.coerceIn(0f, 10f),
        suggestionBarHeightDp = suggestionBarHeightDp.coerceIn(34f, 68f),
        suggestionBarTiltDeg = suggestionBarTiltDeg.coerceIn(-38f, 38f),
        suggestionBarScreenBrightness = suggestionBarScreenBrightness.coerceIn(0.25f, 1.4f),
        suggestionBarScreenGlow = suggestionBarScreenGlow.coerceIn(0f, 1f),
        suggestionBarHeadroomDp = suggestionBarHeadroomDp.coerceIn(0f, 18f),
        suggestionBarCurveDeg = suggestionBarCurveDeg.coerceIn(0f, 24f),
        sideFanSizeDp = sideFanSizeDp.coerceIn(20f, 64f),
        sideFanSpeed = sideFanSpeed.coerceIn(0f, 2.0f),
        sideFanY = sideFanY.coerceIn(0.28f, 0.88f),
        sideFanOffsetXDp = sideFanOffsetXDp.coerceIn(-16f, 28f),
        sideFanGlow = sideFanGlow.coerceIn(0f, 1f),
        sideFanBrightness = sideFanBrightness.coerceIn(0.3f, 1.6f),
        suggestionBarCableThicknessDp = suggestionBarCableThicknessDp.coerceIn(1.5f, 6.5f),
        suggestionBarCableSagDp = suggestionBarCableSagDp.coerceIn(-8f, 24f),
        suggestionBarCableCoilCount = suggestionBarCableCoilCount.coerceIn(4, 18),
        suggestionBarCableOffsetXDp = suggestionBarCableOffsetXDp.coerceIn(-28f, 28f),
        suggestionBarCableGlow = suggestionBarCableGlow.coerceIn(0f, 1f),
        trackpadOffsetXDp = trackpadOffsetXDp.coerceIn(-90f, 90f),
        trackpadOffsetYDp = trackpadOffsetYDp.coerceIn(-90f, 90f),
        trackpadWidthDp = trackpadWidthDp.coerceIn(12f, 52f),
        popupDurationMs = popupDurationMs.coerceIn(120f, 900f),
        popupScale = popupScale.coerceIn(0.8f, 1.7f),
        popupRiseDp = popupRiseDp.coerceIn(0f, 28f),
        popupBgOpacity = popupBgOpacity.coerceIn(0.35f, 1.0f),
        nixieScale = nixieScale.coerceIn(0.65f, 1.55f),
        nixieHeightScale = nixieHeightScale.coerceIn(0.50f, 1.35f),
        nixieOffsetYDp = nixieOffsetYDp.coerceIn(-20f, 20f),
        nixieSpacingScale = nixieSpacingScale.coerceIn(0.80f, 1.20f),
        nixieBrightness = nixieBrightness.coerceIn(0.4f, 1.6f),
        nixieGlow = nixieGlow.coerceIn(0f, 1f),
        nixieBaseSpill = nixieBaseSpill.coerceIn(0f, 1f),
        lightsReactiveStrength = lightsReactiveStrength.coerceIn(0f, 1.2f),
        ambientDeskGlowStrength = ambientDeskGlowStrength.coerceIn(0f, 1f),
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
                arrowRowTopGapDp = this.arrowRowTopGapDp,
                neverSquishLettersForDelete = this.neverSquishLettersForDelete,
                splitDuplicateY = this.splitDuplicateY,
                splitFullEdge = this.splitFullEdge,
                splitNumberRowMode = this.splitNumberRowMode,
                numberRowBottomGapDp = this.numberRowBottomGapDp,
                splitBottomRow = this.splitBottomRow,
                splitArrowRow = this.splitArrowRow,
                bottomKeyGapDp = this.bottomKeyGapDp,
                bottomFunctionalWidthScale = this.bottomFunctionalWidthScale,
                splitSideMarginDp = this.splitSideMarginDp,
                splitCenterGapMinDp = this.splitCenterGapMinDp,
                commaWidthScale = this.commaWidthScale,
                emojiWidthScale = this.emojiWidthScale,
                commaEmojiExtraGapDp = this.commaEmojiExtraGapDp,
                sizeLocked = this.sizeLocked,
                keepSpacingOnPreset = this.keepSpacingOnPreset,
                liveBgEnabled = this.liveBgEnabled,
                liveBgDimAlpha = this.liveBgDimAlpha,
                liveBgScale = this.liveBgScale,
                liveBgOffsetX = this.liveBgOffsetX,
                liveBgOffsetY = this.liveBgOffsetY,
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
                splitSpacebarStickOutDp = this.splitSpacebarStickOutDp,
                topBarBgOpacity = this.topBarBgOpacity,
                topBarKeyGapDp = this.topBarKeyGapDp,
                suggestionBarGapDp = this.suggestionBarGapDp,
                suggestionBarHeightDp = this.suggestionBarHeightDp,
                trackpadOffsetXDp = this.trackpadOffsetXDp,
                trackpadOffsetYDp = this.trackpadOffsetYDp,
                trackpadWidthDp = this.trackpadWidthDp,
                popupDurationMs = this.popupDurationMs,
                popupScale = this.popupScale,
                popupRiseDp = this.popupRiseDp,
                activeRowHighlightEnabled = this.activeRowHighlightEnabled,
                splitGapBeaconEnabled = this.splitGapBeaconEnabled,
                typingEnergyBarEnabled = this.typingEnergyBarEnabled,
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
    private fun baseSolid(
        shellStyle: String,
        body: Int,
        rim: Int,
        rightRim: Int = rim,
        keyStyle: String = "sculpted_matte",
        keyColor: Int,
        funcColor: Int,
        enterColor: Int,
        spaceColor: Int = keyColor,
        textColor: Int = 0xFFF8FAFC.toInt(),
        cableStyle: String = "coiled_aviator",
        cableColor: Int = rim,
        edgeStyle: String = "usb_glow_bars",
        edgeColor: Int = rim,
        sugStyle: String = "ultrawide_visor",
        sugAccent: Int = rim,
        sugCables: Boolean = true,
        topStyle: String = "sculpted_3d",
        topOpacity: Float = 0.90f,
        shellDepth: Float = 7.0f,
        keyDepth: Float = 4.6f,
        corner: Float = 5.0f,
        underglow: Float = 0.45f,
        divider: String = "minimal",
        dividerCol: Int = rim,
        dividerSec: Int = enterColor,
        arrowStyle: String = "solid_accent",
        sound: String = "creamy_thock",
        stickOut: Float = 4.0f,
        sideMargin: Float = 8.0f,
        sugGap: Float = 1.5f
    ): StudioDesignConfig = StudioDesignConfig(
        glassAllLetters = false,
        glassSpacebar = false,
        glassEnter = false,
        useThemeAccentForGlass = false,
        keycap3dEnabled = true,
        keycap3dStyle = keyStyle,
        keycap3dDepthDp = keyDepth,
        keycap3dBevel = 0.72f,
        keycap3dUseCustomColor = true,
        keycap3dColor = keyColor,
        keycap3dFuncColor = funcColor,
        keycap3dEnterColor = enterColor,
        keycap3dSpaceColor = spaceColor,
        keycap3dTextColor = textColor,
        splitShellEnabled = true,
        splitShellStyle = shellStyle,
        splitShellDepthDp = shellDepth,
        splitShellPaddingDp = 4.5f,
        splitShellCornerDp = corner,
        splitShellOpacity = 0.97f,
        splitShellUnderglow = underglow,
        splitShellGlowSpreadDp = 12f,
        splitShellSyncColors = (rim == rightRim),
        splitShellUseBodyColor = true,
        splitShellBodyColor = body,
        splitShellLeftColor = rim,
        splitShellRightColor = rightRim,
        splitShellRimWidthDp = 1.7f,
        splitShellShowScrews = true,
        splitShellTapPulse = true,
        splitFullEdge = false,
        splitSideMarginDp = sideMargin,
        splitCenterGapMinDp = 12f,
        splitSpacebarStickOutDp = stickOut,
        splitBottomRow = true,
        splitArrowRow = true,
        splitHalfPhotoWrapMode = "block_wrap",
        bridgeCableEnabled = cableStyle != "none",
        bridgeCableStyle = cableStyle,
        bridgeCableUseAccent = false,
        bridgeCableColor = cableColor,
        bridgeCableGlow = 0.65f,
        bridgeCableThicknessDp = 7.0f,
        bridgeCableShowPlugs = true,
        bridgeCableLayer = "front",
        edgeAccessoryStyle = edgeStyle,
        edgeAccessoryColor = edgeColor,
        edgeAccessoryGlow = 0.72f,
        suggestionBarStyle = sugStyle,
        suggestionBarMatchAccent = false,
        suggestionBarAccentColor = sugAccent,
        suggestionBarCableColor = cableColor,
        suggestionBarMonitorCables = sugCables,
        suggestionBarOpacity = 0.92f,
        suggestionBarGapDp = sugGap,
        suggestionBarHeightDp = 43f,
        topBarStyle = topStyle,
        topBarBgOpacity = topOpacity,
        topBarUseDividerColor = false,
        topBarAccentColor = rim,
        topBar3dEnabled = true,
        topBar3dDepthDp = 3.2f,
        topBarLedPips = true,
        splitDividerStyle = divider,
        splitDividerColor = dividerCol,
        splitDividerSecondaryColor = dividerSec,
        splitDividerGlow = 0.75f,
        arrowVisibilityStyle = arrowStyle,
        arrowUseCustomColor = true,
        arrowAccentColor = enterColor,
        arrowApplyToDelete = true,
        soundPack = sound,
        soundVolume = 0.90f
    )

    val all: List<StudioPreset> = listOf(
        StudioPreset(
            id = "hearth_walnut",
            name = "01. Hearth Walnut",
            description = "Warm solid walnut blocks made for fireplace GIFs — sculpted espresso PBT caps, brass USB side bars & coiled copper cord",
            accentHex = 0xFF5C3A21.toInt(),
            secondaryHex = 0xFFEA580C.toInt(),
            config = baseSolid(
                shellStyle = "cozy_wood", body = 0xFF3A2417.toInt(), rim = 0xFFD97706.toInt(),
                keyStyle = "beveled_pbt", keyColor = 0xFF281C15.toInt(), funcColor = 0xFF1F1510.toInt(),
                enterColor = 0xFFEA580C.toInt(), spaceColor = 0xFF332219.toInt(), textColor = 0xFFFDE68A.toInt(),
                cableStyle = "coiled_aviator", cableColor = 0xFFC27B48.toInt(),
                edgeStyle = "usb_glow_bars", edgeColor = 0xFFF59E0B.toInt(),
                sugStyle = "ultrawide_visor", sugAccent = 0xFFF59E0B.toInt(), topStyle = "desk_switches",
                shellDepth = 7.5f, keyDepth = 5.0f, sound = "creamy_thock"
            )
        ),
        StudioPreset(
            id = "cyberdeck_mk9",
            name = "02. Cyberdeck MK-9",
            description = "Carbon-weave stepped chassis, quad angled monitors linked with jumper cables, armored TRRS cord & dual USB ports",
            accentHex = 0xFF141B26.toInt(),
            secondaryHex = 0xFF10B981.toInt(),
            config = baseSolid(
                shellStyle = "carbon_weave", body = 0xFF111820.toInt(), rim = 0xFF10B981.toInt(),
                keyStyle = "beveled_pbt", keyColor = 0xFF1E2833.toInt(), funcColor = 0xFF141C24.toInt(),
                enterColor = 0xFF10B981.toInt(), spaceColor = 0xFF1A242F.toInt(), textColor = 0xFFD1FAE5.toInt(),
                cableStyle = "trrs_armored", cableColor = 0xFF10B981.toInt(),
                edgeStyle = "dual_usb_ports", edgeColor = 0xFF10B981.toInt(),
                sugStyle = "quad_monitors", sugAccent = 0xFF10B981.toInt(), topStyle = "recessed_console",
                divider = "cyberdeck", dividerCol = 0xFF10B981.toInt(), dividerSec = 0xFF06B6D4.toInt(),
                shellDepth = 8.0f, keyDepth = 5.0f, sound = "crisp_tactile", sugGap = 0.5f
            )
        ),
        StudioPreset(
            id = "teal_copper_rig",
            name = "03. Teal & Copper Rig",
            description = "Deep teal matte blocks, burnt-orange accent enter, twin copper busbars & angled rack display",
            accentHex = 0xFF145359.toInt(),
            secondaryHex = 0xFFEA580C.toInt(),
            config = baseSolid(
                shellStyle = "solid_matte", body = 0xFF13484E.toInt(), rim = 0xFFEA580C.toInt(),
                keyStyle = "sculpted_matte", keyColor = 0xFF1A272B.toInt(), funcColor = 0xFF121C20.toInt(),
                enterColor = 0xFFEA580C.toInt(), spaceColor = 0xFF173035.toInt(), textColor = 0xFFFFF7ED.toInt(),
                cableStyle = "twin_copper", cableColor = 0xFFEA580C.toInt(),
                edgeStyle = "metal_brackets", edgeColor = 0xFFFB923C.toInt(),
                sugStyle = "industrial_rack", sugAccent = 0xFFEA580C.toInt(), topStyle = "sculpted_3d",
                shellDepth = 7.5f, keyDepth = 4.8f, sound = "soft_marble"
            )
        ),
        StudioPreset(
            id = "arcade_plush_3d",
            name = "04. Chunky Toybox 3D",
            description = "Ultra-plump pillowed 3D keycaps inside a warm cream-slate tray — maximum tactile depth like a real sculpted toyboard",
            accentHex = 0xFFF59E0B.toInt(),
            secondaryHex = 0xFF0EA5E9.toInt(),
            config = baseSolid(
                shellStyle = "solid_matte", body = 0xFFD97706.toInt(), rim = 0xFFFDE047.toInt(),
                keyStyle = "pillowed_toy", keyColor = 0xFFF8FAFC.toInt(), funcColor = 0xFFFBBF24.toInt(),
                enterColor = 0xFFEF4444.toInt(), spaceColor = 0xFFF59E0B.toInt(), textColor = 0xFF1E293B.toInt(),
                cableStyle = "bungee_loop", cableColor = 0xFF0EA5E9.toInt(),
                edgeStyle = "status_leds", edgeColor = 0xFF38BDF8.toInt(),
                sugStyle = "word_pods", sugAccent = 0xFFF59E0B.toInt(), topStyle = "desk_switches",
                shellDepth = 8.5f, keyDepth = 6.2f, corner = 11f, underglow = 0.25f, sound = "water_drop"
            )
        ),
        StudioPreset(
            id = "retro_ibm_1984",
            name = "05. Terminal 1984",
            description = "Classic beige-grey concave dish keycaps, amber CRT hood display, flat IDE ribbon cable & cooling vents",
            accentHex = 0xFFB8AD98.toInt(),
            secondaryHex = 0xFFF59E0B.toInt(),
            config = baseSolid(
                shellStyle = "solid_matte", body = 0xFF9C9280.toInt(), rim = 0xFF57534E.toInt(),
                keyStyle = "retro_dish", keyColor = 0xFFE6DEC8.toInt(), funcColor = 0xFFABA18E.toInt(),
                enterColor = 0xFFD97706.toInt(), spaceColor = 0xFFDFD6C0.toInt(), textColor = 0xFF1C1917.toInt(),
                cableStyle = "ribbon_ide", cableColor = 0xFF78716C.toInt(),
                edgeStyle = "vent_grilles", edgeColor = 0xFFF59E0B.toInt(),
                sugStyle = "crt_amber", sugAccent = 0xFFF59E0B.toInt(), topStyle = "recessed_console",
                shellDepth = 8.0f, keyDepth = 5.4f, corner = 4f, underglow = 0.12f, sound = "crisp_tactile"
            )
        ),
        StudioPreset(
            id = "machined_titanium",
            name = "06. CNC Titanium",
            description = "Brushed raw aluminum chassis, metallic sculpted keycaps, angled tablet deck & dual braided cord",
            accentHex = 0xFF64748B.toInt(),
            secondaryHex = 0xFFE2E8F0.toInt(),
            config = baseSolid(
                shellStyle = "brushed_metal", body = 0xFF334155.toInt(), rim = 0xFFCBD5E1.toInt(),
                keyStyle = "machined_metal", keyColor = 0xFF475569.toInt(), funcColor = 0xFF2B3544.toInt(),
                enterColor = 0xFF38BDF8.toInt(), spaceColor = 0xFF3D4B5E.toInt(), textColor = 0xFFFFFFFF.toInt(),
                cableStyle = "braided_dual", cableColor = 0xFF94A3B8.toInt(),
                edgeStyle = "metal_brackets", edgeColor = 0xFFE2E8F0.toInt(),
                sugStyle = "angled_tablet", sugAccent = 0xFFE2E8F0.toInt(), topStyle = "metal_toggles",
                shellDepth = 7.5f, keyDepth = 4.6f, corner = 4f, sound = "soft_marble"
            )
        ),
        StudioPreset(
            id = "obsidian_brass",
            name = "07. Obsidian & Brass",
            description = "Pitch-black solid stone blocks, gold rim trim, USB-C braided gold cord & ultra-clean top switches",
            accentHex = 0xFF0A0A0C.toInt(),
            secondaryHex = 0xFFEAB308.toInt(),
            config = baseSolid(
                shellStyle = "obsidian_3d", body = 0xFF0E0F12.toInt(), rim = 0xFFEAB308.toInt(),
                keyStyle = "beveled_pbt", keyColor = 0xFF18191D.toInt(), funcColor = 0xFF101114.toInt(),
                enterColor = 0xFFEAB308.toInt(), spaceColor = 0xFF15161A.toInt(), textColor = 0xFFFEF08A.toInt(),
                cableStyle = "usb_c_braid", cableColor = 0xFFCA8A04.toInt(),
                edgeStyle = "usb_glow_bars", edgeColor = 0xFFEAB308.toInt(),
                sugStyle = "led_ticker", sugAccent = 0xFFEAB308.toInt(), topStyle = "transparent", topOpacity = 0.25f,
                shellDepth = 8.0f, keyDepth = 4.8f, sound = "creamy_thock"
            )
        ),
        StudioPreset(
            id = "lava_forge",
            name = "08. Forge Ember",
            description = "Scorched charcoal cast-iron plates, molten crimson caps, plasma conduit link & glowing vent grilles",
            accentHex = 0xFF7F1D1D.toInt(),
            secondaryHex = 0xFFF97316.toInt(),
            config = baseSolid(
                shellStyle = "obsidian_3d", body = 0xFF1C1312.toInt(), rim = 0xFFEF4444.toInt(),
                keyStyle = "sculpted_matte", keyColor = 0xFF2B1C1A.toInt(), funcColor = 0xFF1A100F.toInt(),
                enterColor = 0xFFF97316.toInt(), spaceColor = 0xFF241614.toInt(), textColor = 0xFFFFEDD5.toInt(),
                cableStyle = "plasma_conduit", cableColor = 0xFFF97316.toInt(),
                edgeStyle = "vent_grilles", edgeColor = 0xFFEF4444.toInt(),
                sugStyle = "dual_deck", sugAccent = 0xFFF97316.toInt(), topStyle = "cyber_console",
                divider = "fractured", dividerCol = 0xFFEF4444.toInt(), dividerSec = 0xFFF97316.toInt(),
                shellDepth = 8.0f, keyDepth = 5.0f, underglow = 0.65f, sound = "creamy_thock"
            )
        ),
        StudioPreset(
            id = "tactical_olive",
            name = "09. Spec-Ops Olive",
            description = "Matte military olive drag-chain chassis, sand-tan tactile keys, quad field monitors & industrial metal bolts",
            accentHex = 0xFF3F4A33.toInt(),
            secondaryHex = 0xFFD4A373.toInt(),
            config = baseSolid(
                shellStyle = "solid_matte", body = 0xFF2E3625.toInt(), rim = 0xFF849368.toInt(),
                keyStyle = "beveled_pbt", keyColor = 0xFF3F4834.toInt(), funcColor = 0xFF252B1E.toInt(),
                enterColor = 0xFFD97706.toInt(), spaceColor = 0xFF363E2D.toInt(), textColor = 0xFFECF0E1.toInt(),
                cableStyle = "chain_links", cableColor = 0xFF4B5540.toInt(),
                edgeStyle = "metal_brackets", edgeColor = 0xFFD4A373.toInt(),
                sugStyle = "quad_monitors", sugAccent = 0xFFD4A373.toInt(), topStyle = "recessed_console",
                shellDepth = 7.5f, keyDepth = 5.0f, corner = 3f, underglow = 0.15f, sound = "crisp_tactile"
            )
        ),
        StudioPreset(
            id = "synth_studio_88",
            name = "10. Analog Synth 88",
            description = "Studio walnut end-cheeks, zip-tied patch loom, 19-inch rack display & tactile cream/charcoal switches",
            accentHex = 0xFF452C1E.toInt(),
            secondaryHex = 0xFFF43F5E.toInt(),
            config = baseSolid(
                shellStyle = "cozy_wood", body = 0xFF23252A.toInt(), rim = 0xFF9E5A34.toInt(),
                keyStyle = "pillowed_toy", keyColor = 0xFF2E323A.toInt(), funcColor = 0xFF1F2227.toInt(),
                enterColor = 0xFFF43F5E.toInt(), spaceColor = 0xFF3A3F4B.toInt(), textColor = 0xFFF8FAFC.toInt(),
                cableStyle = "zip_tied_loom", cableColor = 0xFFF43F5E.toInt(),
                edgeStyle = "side_cables", edgeColor = 0xFF9E5A34.toInt(),
                sugStyle = "industrial_rack", sugAccent = 0xFFF43F5E.toInt(), topStyle = "desk_switches",
                shellDepth = 8.0f, keyDepth = 5.2f, sound = "soft_marble"
            )
        ),
        StudioPreset(
            id = "arctic_mech_pbt",
            name = "11. Arctic Solid PBT",
            description = "Matte glacier-white thick blocks, crisp charcoal sculpted legends & icy dual-monitor desk rig",
            accentHex = 0xFFE2E8F0.toInt(),
            secondaryHex = 0xFF0284C7.toInt(),
            config = baseSolid(
                shellStyle = "solid_matte", body = 0xFFCBD5E1.toInt(), rim = 0xFF0284C7.toInt(),
                keyStyle = "beveled_pbt", keyColor = 0xFFF8FAFC.toInt(), funcColor = 0xFFE2E8F0.toInt(),
                enterColor = 0xFF0284C7.toInt(), spaceColor = 0xFFF1F5F9.toInt(), textColor = 0xFF0F172A.toInt(),
                cableStyle = "usb_c_braid", cableColor = 0xFF0284C7.toInt(),
                edgeStyle = "usb_glow_bars", edgeColor = 0xFF0284C7.toInt(),
                sugStyle = "dual_deck", sugAccent = 0xFF0284C7.toInt(), topStyle = "desk_switches",
                shellDepth = 7.5f, keyDepth = 4.8f, underglow = 0.25f, sound = "creamy_thock"
            )
        ),
        StudioPreset(
            id = "dual_faction_split",
            name = "12. Dual Faction Split",
            description = "Split identity: Crimson left block vs Cobalt right block linked by helical DNA twin cables",
            accentHex = 0xFFDC2626.toInt(),
            secondaryHex = 0xFF2563EB.toInt(),
            config = baseSolid(
                shellStyle = "brushed_metal", body = 0xFF171A21.toInt(), rim = 0xFFDC2626.toInt(), rightRim = 0xFF2563EB.toInt(),
                keyStyle = "machined_metal", keyColor = 0xFF232833.toInt(), funcColor = 0xFF171B24.toInt(),
                enterColor = 0xFF2563EB.toInt(), spaceColor = 0xFF1F2430.toInt(), textColor = 0xFFFFFFFF.toInt(),
                cableStyle = "helical_dna", cableColor = 0xFFA855F7.toInt(),
                edgeStyle = "cyber_rails", edgeColor = 0xFF2563EB.toInt(),
                sugStyle = "dual_deck", sugAccent = 0xFFDC2626.toInt(), topStyle = "spaceship",
                divider = "neon_rail", dividerCol = 0xFFDC2626.toInt(), dividerSec = 0xFF2563EB.toInt(),
                shellDepth = 7.5f, keyDepth = 4.8f, sound = "crisp_tactile"
            )
        ),
        StudioPreset(
            id = "espresso_brass_desk",
            name = "13. Midnight Espresso",
            description = "Rich roasted coffee chassis, caramel sculpted caps, transparent top bar & ultra-compact fireplace peek gaps",
            accentHex = 0xFF3E291D.toInt(),
            secondaryHex = 0xFFD99A6C.toInt(),
            config = baseSolid(
                shellStyle = "cozy_wood", body = 0xFF241711.toInt(), rim = 0xFFC27B48.toInt(),
                keyStyle = "retro_dish", keyColor = 0xFF382419.toInt(), funcColor = 0xFF261710.toInt(),
                enterColor = 0xFFD99A6C.toInt(), spaceColor = 0xFF2F1E15.toInt(), textColor = 0xFFF5E6D3.toInt(),
                cableStyle = "braided_dual", cableColor = 0xFFC27B48.toInt(),
                edgeStyle = "status_leds", edgeColor = 0xFFD99A6C.toInt(),
                sugStyle = "minimal_rim", sugAccent = 0xFFD99A6C.toInt(), topStyle = "transparent", topOpacity = 0.0f,
                shellDepth = 7.0f, keyDepth = 4.6f, sugGap = 0.5f, sound = "felt_whisper"
            )
        ),
        StudioPreset(
            id = "stealth_carbon_zero",
            name = "14. Stealth Carbon",
            description = "All-black woven carbon matte rig with ultra-subtle titanium edges & zero distracting glare",
            accentHex = 0xFF1F2937.toInt(),
            secondaryHex = 0xFF9CA3AF.toInt(),
            config = baseSolid(
                shellStyle = "carbon_weave", body = 0xFF0F1115.toInt(), rim = 0xFF4B5563.toInt(),
                keyStyle = "sculpted_matte", keyColor = 0xFF16191F.toInt(), funcColor = 0xFF0F1116.toInt(),
                enterColor = 0xFF6B7280.toInt(), spaceColor = 0xFF14171C.toInt(), textColor = 0xFFE5E7EB.toInt(),
                cableStyle = "chain_links", cableColor = 0xFF374151.toInt(),
                edgeStyle = "dual_usb_ports", edgeColor = 0xFF6B7280.toInt(),
                sugStyle = "ultrawide_visor", sugAccent = 0xFF6B7280.toInt(), topStyle = "recessed_console",
                shellDepth = 7.5f, keyDepth = 4.6f, underglow = 0.12f, sound = "felt_whisper"
            )
        ),
        StudioPreset(
            id = "matcha_ceramic",
            name = "15. Matcha Ceramic",
            description = "Calm sage-green solid matte ceramic blocks, warm cream pillowed caps & woven beige desk cord",
            accentHex = 0xFF3F624D.toInt(),
            secondaryHex = 0xFFEFE6D5.toInt(),
            config = baseSolid(
                shellStyle = "solid_matte", body = 0xFF2D4739.toInt(), rim = 0xFF86EFAC.toInt(),
                keyStyle = "pillowed_toy", keyColor = 0xFFEFE6D5.toInt(), funcColor = 0xFFB8CEBE.toInt(),
                enterColor = 0xFFD97706.toInt(), spaceColor = 0xFFE5DBCA.toInt(), textColor = 0xFF1F2937.toInt(),
                cableStyle = "coiled_aviator", cableColor = 0xFF86EFAC.toInt(),
                edgeStyle = "side_cables", edgeColor = 0xFFEFE6D5.toInt(),
                sugStyle = "word_pods", sugAccent = 0xFF86EFAC.toInt(), topStyle = "desk_switches",
                shellDepth = 7.5f, keyDepth = 5.2f, corner = 8f, sound = "water_drop"
            )
        ),
        StudioPreset(
            id = "outrun_arcade",
            name = "16. Outrun Arcade",
            description = "Deep plum-indigo armored blocks, hot pink coiled aviator cable, fiber-optic rails & floating desk display",
            accentHex = 0xFF581C87.toInt(),
            secondaryHex = 0xFFFF2A85.toInt(),
            config = baseSolid(
                shellStyle = "obsidian_3d", body = 0xFF1A102B.toInt(), rim = 0xFFFF2A85.toInt(), rightRim = 0xFF22D3EE.toInt(),
                keyStyle = "beveled_pbt", keyColor = 0xFF27173F.toInt(), funcColor = 0xFF1D1030.toInt(),
                enterColor = 0xFFFF2A85.toInt(), spaceColor = 0xFF221438.toInt(), textColor = 0xFFFDF4FF.toInt(),
                cableStyle = "coiled_aviator", cableColor = 0xFFFF2A85.toInt(),
                edgeStyle = "cyber_rails", edgeColor = 0xFF22D3EE.toInt(),
                sugStyle = "quad_monitors", sugAccent = 0xFFFF2A85.toInt(), topStyle = "neon_pills",
                divider = "cyberdeck", dividerCol = 0xFFFF2A85.toInt(), dividerSec = 0xFF22D3EE.toInt(),
                shellDepth = 8.0f, keyDepth = 5.0f, underglow = 0.72f, sound = "crisp_tactile"
            )
        ),
        StudioPreset(
            id = "desert_sandstone",
            name = "17. Dune Sandstone",
            description = "Warm matte desert tan blocks, terracotta sculpted caps, copper busbars & sunlit aluminum brackets",
            accentHex = 0xFFD4A373.toInt(),
            secondaryHex = 0xFFC2410C.toInt(),
            config = baseSolid(
                shellStyle = "solid_matte", body = 0xFFB08968.toInt(), rim = 0xFFC2410C.toInt(),
                keyStyle = "retro_dish", keyColor = 0xFFEDE0D4.toInt(), funcColor = 0xFF9C7250.toInt(),
                enterColor = 0xFFC2410C.toInt(), spaceColor = 0xFFE6CCB2.toInt(), textColor = 0xFF292524.toInt(),
                cableStyle = "twin_copper", cableColor = 0xFFC2410C.toInt(),
                edgeStyle = "metal_brackets", edgeColor = 0xFFEDE0D4.toInt(),
                sugStyle = "angled_tablet", sugAccent = 0xFFC2410C.toInt(), topStyle = "sculpted_3d",
                shellDepth = 7.5f, keyDepth = 5.0f, underglow = 0.16f, sound = "soft_marble"
            )
        ),
        StudioPreset(
            id = "cobalt_server",
            name = "18. Server Blade 4U",
            description = "Deep cobalt data-center rack chassis, fiber-optic cable bundle, glowing LED ticker & machined steel switches",
            accentHex = 0xFF1D4ED8.toInt(),
            secondaryHex = 0xFF38BDF8.toInt(),
            config = baseSolid(
                shellStyle = "brushed_metal", body = 0xFF0F1E3A.toInt(), rim = 0xFF38BDF8.toInt(),
                keyStyle = "machined_metal", keyColor = 0xFF192B4D.toInt(), funcColor = 0xFF111E36.toInt(),
                enterColor = 0xFF38BDF8.toInt(), spaceColor = 0xFF162745.toInt(), textColor = 0xFFE0F2FE.toInt(),
                cableStyle = "fiber_optic", cableColor = 0xFF38BDF8.toInt(),
                edgeStyle = "vent_grilles", edgeColor = 0xFF38BDF8.toInt(),
                sugStyle = "led_ticker", sugAccent = 0xFF38BDF8.toInt(), topStyle = "metal_toggles",
                shellDepth = 8.0f, keyDepth = 4.6f, sound = "crisp_tactile"
            )
        ),
        StudioPreset(
            id = "sakura_matte",
            name = "19. Sakura Matte",
            description = "Blush rose-chalk solid caps inside a dark plum tray — zero glass, cozy sculpted depth & dual rose cord",
            accentHex = 0xFFBE185D.toInt(),
            secondaryHex = 0xFFFBCFE8.toInt(),
            config = baseSolid(
                shellStyle = "solid_matte", body = 0xFF3B1F2E.toInt(), rim = 0xFFF472B6.toInt(),
                keyStyle = "pillowed_toy", keyColor = 0xFFFCE7F3.toInt(), funcColor = 0xFFF5B8D2.toInt(),
                enterColor = 0xFFDB2777.toInt(), spaceColor = 0xFFFBCFE8.toInt(), textColor = 0xFF3B0764.toInt(),
                cableStyle = "braided_dual", cableColor = 0xFFF472B6.toInt(),
                edgeStyle = "usb_glow_bars", edgeColor = 0xFFF472B6.toInt(),
                sugStyle = "word_pods", sugAccent = 0xFFF472B6.toInt(), topStyle = "desk_switches",
                shellDepth = 7.5f, keyDepth = 5.2f, corner = 9f, sound = "water_drop"
            )
        ),
        StudioPreset(
            id = "hazard_yellow_lab",
            name = "20. Hazard Lab 07",
            description = "Industrial black-steel & caution-yellow armored deck, drag-chain conduit, dual USB ports & CRT bar",
            accentHex = 0xFFEAB308.toInt(),
            secondaryHex = 0xFF18181B.toInt(),
            config = baseSolid(
                shellStyle = "carbon_weave", body = 0xFF18181B.toInt(), rim = 0xFFFACC15.toInt(),
                keyStyle = "beveled_pbt", keyColor = 0xFF27272A.toInt(), funcColor = 0xFF141416.toInt(),
                enterColor = 0xFFFACC15.toInt(), spaceColor = 0xFF202024.toInt(), textColor = 0xFFFEF9C3.toInt(),
                cableStyle = "chain_links", cableColor = 0xFFFACC15.toInt(),
                edgeStyle = "dual_usb_ports", edgeColor = 0xFFFACC15.toInt(),
                sugStyle = "industrial_rack", sugAccent = 0xFFFACC15.toInt(), topStyle = "recessed_console",
                shellDepth = 8.5f, keyDepth = 5.0f, corner = 3f, sound = "crisp_tactile"
            )
        ),
        StudioPreset(
            id = "blood_moon_craft",
            name = "21. Blood Moon Craft",
            description = "Velvet burgundy walnut blocks, warm ivory dish legends, coiled burgundy aviator cord & subtle side LEDs",
            accentHex = 0xFF4C0519.toInt(),
            secondaryHex = 0xFFFB7185.toInt(),
            config = baseSolid(
                shellStyle = "cozy_wood", body = 0xFF2B0E17.toInt(), rim = 0xFFE11D48.toInt(),
                keyStyle = "retro_dish", keyColor = 0xFF3E1824.toInt(), funcColor = 0xFF260D15.toInt(),
                enterColor = 0xFFE11D48.toInt(), spaceColor = 0xFF34141E.toInt(), textColor = 0xFFFFE4E6.toInt(),
                cableStyle = "coiled_aviator", cableColor = 0xFFFB7185.toInt(),
                edgeStyle = "status_leds", edgeColor = 0xFFE11D48.toInt(),
                sugStyle = "ultrawide_visor", sugAccent = 0xFFE11D48.toInt(), topStyle = "sculpted_3d",
                shellDepth = 7.5f, keyDepth = 4.8f, sound = "creamy_thock"
            )
        ),
        StudioPreset(
            id = "raw_wrap_canvas",
            name = "22. Photo Wrap Ready",
            description = "Stepped vinyl-wrap body tuned for your Left/Right block photos & fireplace GIF behind clean matte keycaps",
            accentHex = 0xFF0F172A.toInt(),
            secondaryHex = 0xFF38BDF8.toInt(),
            config = baseSolid(
                shellStyle = "photo_fill", body = 0xFF141820.toInt(), rim = 0xFF38BDF8.toInt(),
                keyStyle = "sculpted_matte", keyColor = 0xFF1C212B.toInt(), funcColor = 0xFF141820.toInt(),
                enterColor = 0xFF38BDF8.toInt(), spaceColor = 0xFF181D26.toInt(), textColor = 0xFFF8FAFC.toInt(),
                cableStyle = "zip_tied_loom", cableColor = 0xFF38BDF8.toInt(),
                edgeStyle = "usb_glow_bars", edgeColor = 0xFF38BDF8.toInt(),
                sugStyle = "floating_glass", sugAccent = 0xFF38BDF8.toInt(), topStyle = "transparent", topOpacity = 0.15f,
                shellDepth = 7.0f, keyDepth = 4.6f, sugGap = 0.5f, sound = "soft_marble"
            )
        ),
        StudioPreset(
            id = "argb_cooling_rig",
            name = "23. ARGB Cooling Rig",
            description = "Spinning rainbow ARGB fans + chunky side exhaust vents + 4 braided yellow coils linking monitors to keys",
            accentHex = 0xFF22D3EE.toInt(),
            secondaryHex = 0xFFFACC15.toInt(),
            config = baseSolid(
                shellStyle = "cyberdeck_beveled", body = 0xFF10151E.toInt(), rim = 0xFF22D3EE.toInt(),
                rightRim = 0xFFA855F7.toInt(), keyStyle = "sculpted_matte", keyColor = 0xFF18202C.toInt(),
                funcColor = 0xFF111827.toInt(), enterColor = 0xFF10B981.toInt(), spaceColor = 0xFF131A24.toInt(),
                textColor = 0xFFF8FAFC.toInt(), cableStyle = "coiled_aviator", cableColor = 0xFF22D3EE.toInt(),
                edgeStyle = "plug_stub", edgeColor = 0xFF22D3EE.toInt(), sugStyle = "quad_monitors",
                sugAccent = 0xFFF97316.toInt(), sideMargin = 32f, shellDepth = 7.5f, keyDepth = 4.8f,
                sound = "creamy_thock"
            ).copy(
                sideFanEnabled = true, sideFanStyle = "cyber_vents_fan", sideFanArgb = true,
                sideFanSizeDp = 32f, sideFanSpeed = 1.0f, sideFanGlow = 0.85f,
                customCablesEnabled = true, customCablesOverlayMode = true,
                customCables = defaultCustomCables(),
                suggestionBarHideExpandButton = true, suggestionBarFullWidth = true
            )
        ),
        StudioPreset(
            id = "yellow_coil_quad",
            name = "24. Yellow Coil Quad",
            description = "Orange-framed 3D Quad Monitors + straight USB/HDMI plugs + yellow braided coils + dual mini fans",
            accentHex = 0xFFFACC15.toInt(),
            secondaryHex = 0xFFEA580C.toInt(),
            config = baseSolid(
                shellStyle = "cyberdeck_beveled", body = 0xFF1B1917.toInt(), rim = 0xFFEA580C.toInt(),
                rightRim = 0xFFFACC15.toInt(), keyStyle = "sculpted_matte", keyColor = 0xFF272420.toInt(),
                funcColor = 0xFF1C1917.toInt(), enterColor = 0xFFEA580C.toInt(), spaceColor = 0xFF211E1B.toInt(),
                textColor = 0xFFFEF3C7.toInt(), cableStyle = "coiled_aviator", cableColor = 0xFFFACC15.toInt(),
                edgeStyle = "vent_grilles", edgeColor = 0xFFEA580C.toInt(), sugStyle = "quad_monitors",
                sugAccent = 0xFFFACC15.toInt(), sideMargin = 30f, shellDepth = 7.5f, keyDepth = 4.8f,
                sound = "clacky_mech"
            ).copy(
                sideFanEnabled = true, sideFanStyle = "dual_mini_fans", sideFanArgb = false,
                sideFanSizeDp = 30f, sideFanSpeed = 0.9f, sideFanGlow = 0.72f,
                customCablesEnabled = true, customCablesOverlayMode = true,
                customCables = defaultCustomCables(),
                suggestionBarTiltDeg = 20f, suggestionBarCurveDeg = 12f,
                suggestionBarHideExpandButton = true, suggestionBarFullWidth = true
            )
        ),
        StudioPreset(
            id = "industrial_vent_crt",
            name = "25. Industrial Vent CRT",
            description = "Retro CRT with top rotary knobs + chunky louvered cooling exhausts + copper heat-pipe vibe",
            accentHex = 0xFFF59E0B.toInt(),
            secondaryHex = 0xFF64748B.toInt(),
            config = baseSolid(
                shellStyle = "brushed_frame", body = 0xFF1E2228.toInt(), rim = 0xFFF59E0B.toInt(),
                keyStyle = "sculpted_matte", keyColor = 0xFF262B33.toInt(), funcColor = 0xFF1B1F26.toInt(),
                enterColor = 0xFFD97706.toInt(), spaceColor = 0xFF20252D.toInt(), textColor = 0xFFF1F5F9.toInt(),
                cableStyle = "braided_dual", cableColor = 0xFFF59E0B.toInt(),
                edgeStyle = "plug_stub", edgeColor = 0xFFF59E0B.toInt(), sugStyle = "crt_top_knobs",
                sugAccent = 0xFFF59E0B.toInt(), sideMargin = 28f, shellDepth = 7.5f, keyDepth = 4.6f,
                sound = "retro_buckling"
            ).copy(
                sideFanEnabled = true, sideFanStyle = "industrial_vent", sideFanArgb = false,
                sideFanSizeDp = 30f, sideFanSpeed = 0f, sideFanGlow = 0.78f,
                suggestionBarScreenTint = "amber_crt",
                customCablesEnabled = true, customCablesOverlayMode = true,
                customCables = defaultCustomCables(),
                suggestionBarHideExpandButton = true, suggestionBarFullWidth = true
            )
        ),
        StudioPreset(
            id = "stealth_red_fan",
            name = "26. Stealth Heatpipe Fan",
            description = "Matte-black gaming deck with crimson ARGB fans, copper heat-pipe glow & dual red/orange braided coils",
            accentHex = 0xFFDC2626.toInt(),
            secondaryHex = 0xFFFB923C.toInt(),
            config = baseSolid(
                shellStyle = "stealth_carbon", body = 0xFF0A0C10.toInt(), rim = 0xFFDC2626.toInt(),
                keyStyle = "sculpted_matte", keyColor = 0xFF12151C.toInt(), funcColor = 0xFF0D0F14.toInt(),
                enterColor = 0xFFDC2626.toInt(), spaceColor = 0xFF101318.toInt(), textColor = 0xFFF8FAFC.toInt(),
                cableStyle = "coiled_aviator", cableColor = 0xFFDC2626.toInt(),
                edgeStyle = "plug_stub", edgeColor = 0xFFDC2626.toInt(), sugStyle = "hex_truss_case",
                sugAccent = 0xFFDC2626.toInt(), sideMargin = 32f, shellDepth = 7.5f, keyDepth = 4.8f,
                sound = "creamy_thock"
            ).copy(
                sideFanEnabled = true, sideFanStyle = "argb_fan", sideFanArgb = false,
                sideFanSizeDp = 34f, sideFanSpeed = 1.25f, sideFanGlow = 0.90f,
                suggestionBarScreenTint = "warm_fire",
                customCablesEnabled = true, customCablesOverlayMode = true,
                customCables = defaultCustomCables().map { it.copy(color = 0xFFEF4444.toInt()) },
                suggestionBarHideExpandButton = true, suggestionBarFullWidth = true
            )
        ),
        StudioPreset(
            id = "fireplace_workshop",
            name = "27. Fireplace Workshop",
            description = "Top cyan fans wired straight to monitors & keyboard + bottom orange vents + triple-loom center harness",
            accentHex = 0xFF22D3EE.toInt(),
            secondaryHex = 0xFFF97316.toInt(),
            config = baseSolid(
                shellStyle = "cyberdeck_beveled", body = 0xFF14181F.toInt(), rim = 0xFFF97316.toInt(),
                rightRim = 0xFF22D3EE.toInt(), keyStyle = "sculpted_matte", keyColor = 0xFF1D222B.toInt(),
                funcColor = 0xFF14181F.toInt(), enterColor = 0xFFF97316.toInt(), spaceColor = 0xFF181C24.toInt(),
                textColor = 0xFFF8FAFC.toInt(), cableStyle = "coiled_aviator", cableColor = 0xFF22D3EE.toInt(),
                edgeStyle = "none", edgeColor = 0xFFF97316.toInt(), sugStyle = "quad_monitors",
                sugAccent = 0xFFF97316.toInt(), sideMargin = 34f, shellDepth = 7.5f, keyDepth = 4.8f,
                sound = "creamy_thock"
            ).copy(
                sideFanEnabled = false,
                sideModulesEnabled = true,
                sideModules = defaultSideModules(),
                customCablesEnabled = true, customCablesOverlayMode = true,
                customCables = defaultCustomCables(),
                typingEnergyBarEnabled = false,
                topBarLedPips = false,
                suggestionBarHideExpandButton = true,
                suggestionBarFullWidth = true
            )
        ),
        StudioPreset(
            id = "server_rack_pro",
            name = "28. 1U Server Rack",
            description = "Rack-mounted monitors with blinky LEDs + dual heat-pipes + OLED voltage meters + flat quad ribbon cables",
            accentHex = 0xFF38BDF8.toInt(),
            secondaryHex = 0xFF22C55E.toInt(),
            config = baseSolid(
                shellStyle = "brushed_frame", body = 0xFF111827.toInt(), rim = 0xFF38BDF8.toInt(),
                rightRim = 0xFF22C55E.toInt(), keyStyle = "sculpted_matte", keyColor = 0xFF1F2937.toInt(),
                funcColor = 0xFF111827.toInt(), enterColor = 0xFF22C55E.toInt(), spaceColor = 0xFF172030.toInt(),
                textColor = 0xFFE2E8F0.toInt(), cableStyle = "cyber_ribbon", cableColor = 0xFF38BDF8.toInt(),
                edgeStyle = "none", edgeColor = 0xFF38BDF8.toInt(), sugStyle = "server_rack",
                sugAccent = 0xFF22C55E.toInt(), sideMargin = 34f, shellDepth = 7.2f, keyDepth = 4.6f,
                sound = "clacky_mech"
            ).copy(
                sideFanEnabled = false,
                sideModulesEnabled = true,
                sideModules = listOf(
                    SideModuleItem(id = "sr1", style = "oled_meter", x = 0.045f, y = 0.44f, sizeDp = 28f, color = 0xFF22C55E.toInt(), brightness = 1.1f, glow = 0.8f),
                    SideModuleItem(id = "sr2", style = "heatpipe", x = 0.045f, y = 0.74f, sizeDp = 28f, color = 0xFF38BDF8.toInt(), brightness = 1.0f, glow = 0.7f),
                    SideModuleItem(id = "sr3", style = "usb_hub", x = 0.955f, y = 0.44f, sizeDp = 28f, color = 0xFF38BDF8.toInt(), brightness = 1.1f, glow = 0.8f),
                    SideModuleItem(id = "sr4", style = "vent", x = 0.955f, y = 0.74f, sizeDp = 28f, color = 0xFF22C55E.toInt(), brightness = 1.0f, glow = 0.7f)
                ),
                customCablesEnabled = true, customCablesOverlayMode = true,
                customCables = listOf(
                    CustomCableItem(id = "rc1", style = "quad_ribbon", startX = 0.16f, startY = 0.25f, endX = 0.052f, endY = 0.405f, curveX = -14f, curveY = 4f, thicknessDp = 3.2f, plugStyle = "molex_4pin", startPlugAngle = "down", endPlugAngle = "up", color = 0xFF38BDF8.toInt(), glow = 0.35f),
                    CustomCableItem(id = "rc2", style = "triple_loom", startX = 0.49f, startY = 0.25f, endX = 0.445f, endY = 0.45f, curveX = 12f, curveY = 6f, thicknessDp = 2.8f, plugStyle = "rj45_clip", startPlugAngle = "down", endPlugAngle = "right", color = 0xFF22C55E.toInt(), glow = 0.4f),
                    CustomCableItem(id = "rc3", style = "dual_coil", startX = 0.84f, startY = 0.25f, endX = 0.948f, endY = 0.405f, curveX = 14f, curveY = 4f, coilCount = 9, coilWidthDp = 5.5f, thicknessDp = 2.6f, plugStyle = "aviator_gx16", startPlugAngle = "down", endPlugAngle = "up", color = 0xFF38BDF8.toInt(), glow = 0.4f)
                ),
                typingEnergyBarEnabled = false,
                topBarLedPips = false,
                suggestionBarHideExpandButton = true,
                suggestionBarFullWidth = true
            )
        )
    )
}

val StudioAccentSwatches: List<Pair<String, Int>> = listOf(
    // Signature Teal & Warm Orange + Cozy Coffee Dusk palette
    "Deep Teal" to 0xFF1F6E73.toInt(),
    "Slate Teal" to 0xFF155E63.toInt(),
    "Burnt Orange" to 0xFFEA580C.toInt(),
    "Espresso" to 0xFF3E291D.toInt(),
    "Walnut" to 0xFF5C3A21.toInt(),
    "Caramel" to 0xFFD99A6C.toInt(),
    "Cinnamon" to 0xFFC27B48.toInt(),
    "Latte" to 0xFFEED6B8.toInt(),
    "Dusty Rose" to 0xFFC08497.toInt(),
    "Dusk Amber" to 0xFFF59E0B.toInt(),
    // Clean neutrals & classic accents
    "Ivory" to 0xFFE2E8F0.toInt(),
    "Steel" to 0xFF64748B.toInt(),
    "Graphite" to 0xFF1E242D.toInt(),
    "Crimson" to 0xFFDC2626.toInt(),
    "Cyan" to 0xFF00F0FF.toInt(),
    "Sky" to 0xFF38BDF8.toInt(),
    "Magenta" to 0xFFFF2A85.toInt(),
    "Violet" to 0xFFA855F7.toInt(),
    "Emerald" to 0xFF10B981.toInt(),
    "Ice" to 0xFFFFFFFF.toInt()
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

    // Runtime-only Caps Lock mirror so Suggestion bar shows & inserts ALL CAPS live
    private val _isCapsLocked = MutableStateFlow(false)
    val isCapsLocked: StateFlow<Boolean> = _isCapsLocked.asStateFlow()
    fun setCapsLocked(locked: Boolean) {
        if (_isCapsLocked.value != locked) _isCapsLocked.value = locked
    }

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
