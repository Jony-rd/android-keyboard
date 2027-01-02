package org.futo.inputmethod.latin.uix.studio

data class StudioSearchEntry(
    val title: String,
    val subtitle: String,
    val tab: String,
    val keywords: String
)

/**
 * Exposes all Studio Designer tabs & controls to the main Settings Search screen.
 * Tapping a match opens Studio Designer straight to the matching tab!
 */
object StudioSearchIndex {
    val entries: List<StudioSearchEntry> = listOf(
        StudioSearchEntry(
            title = "Studio Workspace (All Controls)",
            subtitle = "Visual drag-and-drop canvas with every Studio option in one dock",
            tab = "Workspace",
            keywords = "studio workspace designer editor canvas layers drag drop dock customize theme"
        ),
        StudioSearchEntry(
            title = "Arrow Key Height & Gap",
            subtitle = "Shrink arrow keys or add space between arrows and bottom row / spacebar",
            tab = "Spacing",
            keywords = "arrow row height gap above arrow bottom row spacebar spacing hit accidentally small"
        ),
        StudioSearchEntry(
            title = "Key Spacing, Row Heights & Gaps",
            subtitle = "Delete gap, spacebar top gap, letter height, side/vertical gaps, comma & emoji width",
            tab = "Spacing",
            keywords = "spacing gap height delete spacebar comma emoji margin split center layout size lock"
        ),
        StudioSearchEntry(
            title = "Display 3D Tilt Angle & Quad Monitors",
            subtitle = "Tilt monitors toward you or back, cockpit curve, brightness, scanlines & top addons",
            tab = "Workspace",
            keywords = "display monitor quad tilt angle 3d toward back curve suggestion bar visor crt amber"
        ),
        StudioSearchEntry(
            title = "Nixie Tube Number Row",
            subtitle = "Glass tube styles (1..0), height, spacing, glow, brightness & base spill",
            tab = "Workspace",
            keywords = "nixie tube number row 1 0 filament glow height honeycomb pcb tilted glass"
        ),
        StudioSearchEntry(
            title = "VU Meters, LED Ladder & Oscilloscope",
            subtitle = "Reactive typing speed meters, tape reels, plasma tube & hardware accessories",
            tab = "Workspace",
            keywords = "vu meter led ladder peak oscilloscope crt tape cassette reel plasma wpm fan amp lamp vacuum tube clock lantern knob"
        ),
        StudioSearchEntry(
            title = "Split Shells, Bridge Cable & Edge Accessories",
            subtitle = "3D stepped block styles, underglow, aviator bridge cable, side plugs & USB bars",
            tab = "Workspace",
            keywords = "shell split block underglow rim screws cable bridge coiled plug side edge accessory usb bracket vent"
        ),
        StudioSearchEntry(
            title = "Keycaps & 3D Depth",
            subtitle = "Keycap styles, 3D wall height, bevel sheen, rim finish & custom key colors",
            tab = "Glass",
            keywords = "keycap 3d depth bevel sheen rim gunmetal silver accent glass matte color enter space"
        ),
        StudioSearchEntry(
            title = "Effects, Tap Ripples & Ambient Desk Glow",
            subtitle = "Water ripple, neon ring, popups, ambient under-desk glow & active row highlight",
            tab = "Effects",
            keywords = "effects ripple glow popup ambient desk warmth reactive light energy bar typing highlight"
        ),
        StudioSearchEntry(
            title = "Arrow Icons & Styling",
            subtitle = "Arrow key symbols, brightness and split arrow row options",
            tab = "Arrows",
            keywords = "arrows icon style brightness symbol split"
        ),
        StudioSearchEntry(
            title = "Center Trackpad & Split Divider",
            subtitle = "Trackpad cursor drag sensitivity, width, glow, position & divider style",
            tab = "Divider",
            keywords = "divider trackpad cursor center strip orb sensitivity width glow position"
        ),
        StudioSearchEntry(
            title = "Photos, Live GIF Background & Framing",
            subtitle = "Live background GIF zoom/pan framing, split half photos & per-key photos",
            tab = "Photos",
            keywords = "photo gif background live framing zoom pan crop split left right key image save export"
        ),
        StudioSearchEntry(
            title = "Coding Auto-Pair & Helpers",
            subtitle = "Smart quotes, brackets, angle brackets, backticks & auto-delete pairs",
            tab = "Coding",
            keywords = "coding auto pair bracket quote angle backtick delete developer"
        ),
        StudioSearchEntry(
            title = "Keyboard Sounds & Mechvibes ZIP Import",
            subtitle = "Tap sound packs, volume, pitch jitter, custom sound clip & .zip pack importer",
            tab = "Sounds",
            keywords = "sound audio thock mechvibes zip pack import volume pitch click keyboard sound"
        ),
        StudioSearchEntry(
            title = "Studio Presets & Copy Setup JSON",
            subtitle = "Save/apply custom setups, keep spacing lock & export setup JSON",
            tab = "Presets",
            keywords = "preset save copy setup json export share backup theme"
        )
    )

    fun search(normalizedQuery: String): List<StudioSearchEntry> {
        if (normalizedQuery.isBlank()) return emptyList()
        val tokens = normalizedQuery.split(" ").filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()
        return entries.filter { entry ->
            val hay = "${entry.title} ${entry.subtitle} ${entry.keywords}".lowercase()
            tokens.all { hay.contains(it) }
        }
    }
}
