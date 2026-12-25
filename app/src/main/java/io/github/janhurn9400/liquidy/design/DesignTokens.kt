package io.github.janhurn9400.liquidy.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import io.github.janhurn9400.liquidy.tuning.Tunable
import io.github.janhurn9400.liquidy.tuning.tunable

/**
 * All design values (pt = dp). Every value refers to its ID in docs/RESEARCH.md §2.
 * Reference: iPhone 402 × 874 pt, measured from docs/reference/iphone/IMG_3123/3124.
 */
object DesignTokens {

    // ── Grid (T-GRID-*, T-ICON*) [MEASURED] ───────────────────────────────────
    val iconSize = dpToken("T-ICON", "Icon size", "Grid", 64f, 40f, 90f)
    val iconCorner = dpToken("T-ICON-R", "Icon corner radius (continuous)", "Grid", 16.33f, 0f, 32f)
    val gridSide = dpToken("T-GRID-SIDE", "Side margin", "Grid", 30f, 0f, 60f)
    val gridColPitch = dpToken("T-GRID-COLPITCH", "Column pitch centre-to-centre", "Grid", 92.67f, 60f, 120f)
    val gridTop = dpToken("T-GRID-TOP", "Top of row 1", "Grid", 90f, 40f, 160f)
    val gridRowPitch = dpToken("T-GRID-ROWPITCH", "Row pitch", "Grid", 100.33f, 70f, 130f)
    const val GRID_COLUMNS = 4 // T-GRID-COLS
    const val GRID_ROWS = 6    // T-GRID-ROWS

    // ── Label (T-LABEL-*) ────────────────────────────────────────────────────────
    // Baseline relative to the icon top [MEASURED]; font size such that "FaceTime" is ≈ 53 pt wide [DERIVED]
    val labelBaseline = dpToken("T-LABEL-BASELINE", "Label baseline from icon top", "Label", 80.33f, 64f, 100f)
    val labelFontSize = tunable("T-LABEL-SIZE", "Label font size", "Label", 12.25f, 9f, 15f, "sp")
    val labelLetterSpacing = tunable("T-LABEL-TRACKING", "Label tracking", "Label", 0f, -0.5f, 0.5f, "sp")
    val labelWidth = dpToken("T-LABEL-W", "Label max. width", "Label", 88f, 60f, 100f)
    // T-LABEL-COLOR — dark on a light wallpaper, warm [MEASURED] ≈ #493A36 (darkest 2 % of the glyphs)
    val labelColorOnLight = Color(0xFF493A36)
    /** Dark/colourful wallpaper → light text with a slight shadow (iOS adapts labels, recording7). Set from MainActivity. */
    var wallpaperIsDark by androidx.compose.runtime.mutableStateOf(false)
    val labelColor: Color get() = if (wallpaperIsDark) Color.White else labelColorOnLight
    val labelShadow: androidx.compose.ui.graphics.Shadow?
        get() = if (wallpaperIsDark) androidx.compose.ui.graphics.Shadow(Color(0x66000000), androidx.compose.ui.geometry.Offset(0f, 1f), 4f) else null
    /** Brightness (0…1) below which a wallpaper counts as dark [ESTIMATED]: cat ≈ 0.4 → white, grey ≈ 0.75 → dark. */
    // iOS 26/27: labels are almost always white with a shadow (Duo recording 10-08: white even on a light wallpaper);
    // dark text only on very light images
    const val WALLPAPER_DARK_LUMA = 0.82f

    // ── Search pill & page dots (T-PILL*, T-DOTS) [MEASURED] ─────────────────────────
    val pillWidth = dpToken("T-PILL.w", "Pill width", "Pill", 78.67f, 50f, 140f)
    val pillHeight = dpToken("T-PILL.h", "Pill height", "Pill", 30f, 20f, 44f)
    val pillGapToDock = dpToken("T-PILL.gap", "Gap pill → dock", "Pill", 20f, 0f, 50f)
    val pillContentColorOnLight = Color(0xFF6B605D)
    val pillContentColor: Color get() = if (wallpaperIsDark) Color(0xE6FFFFFF) else pillContentColorOnLight
    val pillIconSize = dpToken("T-PILL.icon", "Magnifier size", "Pill", 9.33f, 6f, 16f)
    val pillFontSize = tunable("T-PILL.font", "\"Search\" font size", "Pill", 12.2f, 9f, 17f, "sp")
    val dotSize = dpToken("T-DOTS.size", "Dot diameter", "Pill", 6.33f, 3f, 12f)
    val dotPitch = dpToken("T-DOTS.pitch", "Dot pitch", "Pill", 14f, 6f, 24f)
    val dotInactiveAlpha = tunable("T-DOTS.alpha", "Inactive dot – opacity", "Pill", 0.45f, 0f, 1f)

    // ── Dock (T-DOCK*) [MEASURED] ──────────────────────────────────────────────
    val dockSideInset = dpToken("T-DOCK-INSET.side", "Dock inset side", "Dock", 16.67f, 0f, 40f)
    val dockBottomInset = dpToken("T-DOCK-INSET.bottom", "Dock inset bottom", "Dock", 17f, 0f, 40f)
    val dockHeight = dpToken("T-DOCK.h", "Dock height", "Dock", 103.33f, 70f, 130f)
    val dockCorner = dpToken("T-DOCK-R", "Dock corner radius", "Dock", 38.33f, 0f, 60f)
    val dockIconPitch = dpToken("T-DOCK-ICONS.pitch", "Dock icon pitch", "Dock", 88.22f, 64f, 110f)
    const val DOCK_SLOTS = 4
    /** T-TWEAK-DOCK: an icon of the scrolling dock is gone this far (share of the pitch) past the first / last slot. */
    const val SCROLL_DOCK_FADE = 0.6f
    /** T-TWEAK-SWIPE: how far (dp) a finger travels before a swipe with its own action runs it. */
    const val TWEAK_SWIPE = 48f
    /** T-TWEAK-SHEET: height (share of the screen) and dim behind the sheet of a swiped icon. */
    const val TWEAK_SHEET_SHARE = 0.62f
    const val TWEAK_SHEET_DIM = 0.35f
    /** Folder inside a folder (Tweaks): drawn size in px, white plate alpha (0…255), size the content grows in from. */
    const val SUBFOLDER_TILE_PX = 192
    const val SUBFOLDER_PLATE = 90
    const val SUBFOLDER_FROM = 0.9f

    // ── Liquid Glass (T-GLASS*) — blur/tint [ESTIMATED], edge behaviour [MEASURED] qualitatively ──
    val glassBlur = dpToken("T-GLASS.blur", "Glass blur radius", "Glass", 0.6f, 0f, 40f) // [MEASURED] recording7 (cat): blades of grass in the dock almost sharp → 0.6 dp (was 1.5)
    // Lens (Kyant lens, docs/GLASS.md) [ESTIMATED] — the reference wallpaper is plain, refraction is barely measurable there
    val glassRefraction = dpToken("T-GLASS.refraction", "Refraction height (edge zone)", "Glass", 16f, 0f, 40f) // Kyant example 16 dp
    val glassRefractionAmount = tunable("T-GLASS.amount", "Refraction amount (× height)", "Glass", 1.05f, 0f, 6f, "×") // 3 → 1.05: user's iPhone comparison 10-18 (App Library field, Liquid Glass 100 %) — iPhone refracts far less, applies everywhere
    val glassRefractionCornerShare = tunable("T-GLASS.cornerShare", "Refraction zone max. share of corner radius", "Glass", 0.8f, 0.2f, 1f)
    val glassDepth = tunable("T-GLASS.depth", "Depth effect (0/1)", "Glass", 1f, 0f, 1f)
    val glassSmear = tunable("T-GLASS.smear", "Edge softening (× displacement)", "Glass", 1.5f, 0f, 3f, "×") // [ESTIMATED] removes the streaks on the user's Pixel (detailed wallpaper)
    val glassSaturation = tunable("T-GLASS.saturation", "Saturation boost", "Glass", 1.2f, 0.5f, 2.5f, "×") // [MEASURED] recording7: saturation in the dock ≈ 1.28× outside (was 1.5 → too orange)
    val glassLightAngle = tunable("T-GLASS.lightAngle", "Light direction", "Glass", 90f, 0f, 180f, "°") // 90° = top/bottom bright [MEASURED]
    val glassLightFalloff = tunable("T-GLASS.lightFalloff", "Light falloff", "Glass", 1f, 0f, 4f)
    // Apple: large elements (menus, folders, dialogs) = thicker glass → stronger lens [SOURCED qualitatively, factor ESTIMATED]
    val glassThicknessLarge = tunable("T-GLASS.thickLarge", "Glass thickness large elements (× dock)", "Glass", 1f, 0.5f, 4f, "×") // 2 gave a 24 pt refraction zone = visible double rim; the iOS folder has a narrow zone (IMG_3130)
    val folderPanelBlur = dpToken("T-FOLDER-PANEL.blur", "Folder panel blur", "Folders", 14f, 0f, 40f) // [MEASURED] IMG_3130: inside as blurred as the background (= T-FOLDER-BG.blur)
    val glassShadowRadius = dpToken("T-GLASS.shadowR", "Shadow radius", "Glass", 16f, 0f, 48f)
    val glassShadowAlpha = tunable("T-GLASS.shadowA", "Shadow opacity", "Glass", 0.06f, 0f, 0.4f)
    val glassInnerShadowRadius = dpToken("T-GLASS.innerR", "Inner shadow radius", "Glass", 6f, 0f, 30f)
    val glassInnerShadowAlpha = tunable("T-GLASS.innerA", "Inner shadow opacity", "Glass", 0.06f, 0f, 0.4f)
    // "Clear ↔ Tinted" slider (glass/GlassClarity) [MEASURED] user iPhone 10-14, dock detail against a blurred wallpaper:
    // middle σ ≈ 1.3 pt → radius ≈ 1.4 dp; tinted σ ≥ 4 pt, interior completely smooth → 13 dp [lower bound MEASURED, value ESTIMATED]
    val glassFrostMid = dpToken("T-GLASS.frostMid", "Glass slider middle: blur", "Glass", 1.4f, 0f, 10f)
    val glassFrostTinted = dpToken("T-GLASS.frostTinted", "Glass slider tinted: blur", "Glass", 13f, 0f, 40f)
    // Tinted = neutral grey veil: light gets darker, dark gets lighter, colours paler [MEASURED] user iPhone 10-14:
    // dock 204 → 196, search field 44 → 54, App Library field blue 252 → 224 → grey ≈ 140 (0.55) at ≈ 15 % opacity
    val glassTintedVeil = tunable("T-GLASS.tintedVeil", "Glass slider tinted: grey veil", "Glass", 0.15f, 0f, 0.6f)
    val glassTintedGrey = tunable("T-GLASS.tintedGrey", "Glass slider tinted: veil brightness", "Glass", 0.55f, 0f, 1f)
    val glassTint = tunable("T-GLASS.tint", "Glass darkening", "Glass", 0.08f, 0f, 0.5f)
    val glassWhiteTint = tunable("T-GLASS.white", "Glass brightening", "Glass", 0.0f, 0f, 0.5f)
    val glassRimWidth = dpToken("T-GLASS.rim", "Rim width", "Glass", 1.33f, 0f, 3f) // [MEASURED] recording7: soft transition ≈ 10 px instead of a line
    val glassRimHighlight = tunable("T-GLASS.rimLight", "Light rim top/bottom – opacity", "Glass", 0.38f, 0f, 1f) // user: line too hard; iOS has no hard line
    // iOS 27 draws a dark hairline on the very edge, all around, stronger at the sides than at top/bottom (RESEARCH "Glass edge")
    val glassEdgeWidth = dpToken("T-GLASS.edge", "Dark edge width", "Glass", 0.5f, 0f, 2f) // [MEASURED] ≈ 1 px on the official picture
    val glassRimShadow = tunable("T-GLASS.rimDark", "Dark edge at the sides – opacity", "Glass", 0.38f, 0f, 1f) // [MEASURED] 0.35–0.53
    val glassEdgeTop = tunable("T-GLASS.rimDarkTop", "Dark edge top/bottom – opacity", "Glass", 0.15f, 0f, 1f) // [MEASURED] 0.13–0.22

    // ── Icon feedback (T-PRESS) [MEASURED]: 57 % brightness ≙ black α 0.43 ───────
    val pressDarkAlpha = tunable("T-PRESS.alpha", "Dimming on tap", "Icon", 0.43f, 0f, 1f)

    // ── Edit mode (T-BADGE, T-EDIT-BTN) [MEASURED] IMG_3124 ─────────────────
    val badgeSize = dpToken("T-BADGE.size", "Minus badge diameter", "Editing", 26f, 14f, 40f)
    val badgeOffsetX = dpToken("T-BADGE.dx", "Badge centre from icon corner x", "Editing", 2.33f, -10f, 15f)
    val badgeOffsetY = dpToken("T-BADGE.dy", "Badge centre from icon corner y", "Editing", 3.17f, -10f, 15f)
    val badgeMinusWidth = dpToken("T-BADGE.minusW", "Minus length", "Editing", 12f, 4f, 20f)
    val badgeMinusHeight = dpToken("T-BADGE.minusH", "Minus thickness", "Editing", 2f, 1f, 4f)
    val badgeHitSlop = dpToken("T-BADGE.hit", "Badge hit zone (extra)", "Editing", 8f, 0f, 20f) // [ESTIMATED]
    // T-CC — Control Center grid [MEASURED] user's iPhone recording 10-19 16-26 (1206 px = 402 pt): 4 columns of 68 pt,
    // gaps 17 pt across / 19 pt down, grid from y = 147 pt, 2×2 platters 30 pt corners, connectivity circles 56 pt
    val ccCell = dpToken("T-CC.cell", "Module size", "Control Center", 68f, 50f, 90f)
    val ccGapX = dpToken("T-CC.gapX", "Gap across", "Control Center", 17f, 4f, 40f)
    val ccGapY = dpToken("T-CC.gapY", "Gap down", "Control Center", 19f, 4f, 40f)
    val ccTop = dpToken("T-CC.top", "Grid top", "Control Center", 147f, 60f, 260f)
    val ccCorner = dpToken("T-CC.corner", "Platter corner", "Control Center", 30f, 10f, 50f)
    val ccInner = dpToken("T-CC.inner", "Connectivity circle", "Control Center", 56f, 30f, 70f)
    val ccInnerInset = dpToken("T-CC.innerInset", "Connectivity inset", "Control Center", 13f, 4f, 30f)
    val ccStatusY = dpToken("T-CC.statusY", "Status row centre", "Control Center", 117f, 60f, 160f)
    val ccButtonY = dpToken("T-CC.buttonY", "+ / power centre", "Control Center", 37f, 10f, 80f)
    val ccButton = dpToken("T-CC.button", "+ / power size", "Control Center", 29f, 20f, 44f)
    val ccArt = dpToken("T-CC.art", "Media artwork", "Control Center", 48f, 30f, 70f)
    val ccBlur = dpToken("T-CC.blur", "Background blur", "Control Center", 26f, 0f, 60f) // [ESTIMATED] visually
    // Duo unfolded: progressive blur ramp starting at the hinge (0 there, full after this width); the left page is only
    // dimmed [MEASURED] simulator unfolded 2026-11-26 (a hard clip, then a crossfade, both showed a visible seam)
    val ccDuoBlurFeather = dpToken("T-CC.duoBlurFeather", "Duo: blur ramp width", "Control Center", 125f, 0f, 300f)
    val ccDim = tunable("T-CC.dim", "Background dim", "Control Center", 0.28f, 0f, 0.8f) // [ESTIMATED] visually
    val ccFill = tunable("T-CC.fill", "Module glass white", "Control Center", 0.11f, 0f, 0.5f) // [ESTIMATED] visually
    val ccEdgeZone = dpToken("T-CC.edge", "Pull zone from the top", "Control Center", 44f, 16f, 120f) // [ESTIMATED]
    val editButtonWidth = dpToken("T-EDIT-BTN.w", "Edit button width", "Editing", 66.67f, 40f, 100f)
    val editButtonHeight = dpToken("T-EDIT-BTN.h", "Edit button height", "Editing", 27.33f, 20f, 44f)
    val editButtonTop = dpToken("T-EDIT-BTN.y", "Edit button top", "Editing", 19f, 0f, 60f)
    val editButtonSide = dpToken("T-EDIT-BTN.x", "Edit button side", "Editing", 35.67f, 0f, 60f)
    val editButtonHitHeight = dpToken("T-EDIT-BTN.hit", "Edit button touch height", "Editing", 48f, 27f, 70f) // [ESTIMATED] iOS HIG min 44 pt + finger offset
    val editButtonCutoutGap = dpToken("T-EDIT-BTN.cutout", "Edit button gap to camera", "Editing", 6f, 0f, 20f) // [ESTIMATED]
    val editGlyphSize = dpToken("T-EDIT-BTN.glyph", "Edit button glyph size", "Editing", 13.67f, 8f, 20f)
    val glyphColor = Color(0xFF493A36) // like T-LABEL-COLOR, measured on checkmark/brush
    // T-DRAG — dragged icon or widget. [MEASURED] user iPhone 10-16, Today view: dragged small widget 182 vs. 163 pt ≈ 1.12×
    val dragScale = tunable("T-DRAG.scale", "Dragged icon – scale", "Editing", 1.12f, 1f, 1.5f, "×")
    val edgeZone = dpToken("T-EDGE", "Edge zone for page change", "Editing", 24f, 8f, 60f) // [ESTIMATED]

    // ── Folder icon (T-FOLDER-ICON) [MEASURED] recording t = 12.1 s, "Utilities" ────────────
    val folderMiniInset = dpToken("T-FOLDER-ICON.inset", "Folder icon inset", "Folders", 10f, 2f, 20f)
    val folderMiniSize = dpToken("T-FOLDER-ICON.mini", "Mini icon size", "Folders", 13f, 6f, 20f)
    val folderMiniPitch = dpToken("T-FOLDER-ICON.pitch", "Mini icon gap", "Folders", 16f, 8f, 24f)
    /** The mini grid was measured for the 64 pt icon → scale with the current icon size (Duo: 60 pt), otherwise it sits off-centre. */
    val folderMiniScale: Float get() = iconSize.value / iconSize.tunable.default
    val folderIconTint = tunable("T-FOLDER-ICON.tint", "Folder icon glass brighten", "Folders", 0.12f, 0f, 0.6f)
    const val FOLDER_COLUMNS = 3
    const val FOLDER_ROWS = 3

    // ── Folder open (T-FOLDER-PANEL/GRID/TITLE/BG) [MEASURED] IMG_3130, unless marked ──
    val folderPanelWidth = dpToken("T-FOLDER-PANEL.w", "Folder panel width", "Folders", 306.33f, 200f, 380f)
    val folderPanelHeight = dpToken("T-FOLDER-PANEL.h", "Folder panel height", "Folders", 352.67f, 200f, 480f)
    val folderPanelCorner = dpToken("T-FOLDER-PANEL.r", "Folder panel corner radius", "Folders", 38.5f, 10f, 60f)
    val folderGridLeft = dpToken("T-FOLDER-GRID.left", "Folder grid inset left", "Folders", 29f, 0f, 60f)
    val folderGridTop = dpToken("T-FOLDER-GRID.top", "Folder grid inset top", "Folders", 28.67f, 0f, 60f)
    val folderRowPitch = dpToken("T-FOLDER-GRID.rowPitch", "Folder row pitch", "Folders", 104.33f, 70f, 130f)
    val folderTitleSize = tunable("T-FOLDER-TITLE.size", "Folder title size", "Folders", 34.5f, 20f, 44f, "sp")
    val folderTitleX = dpToken("T-FOLDER-TITLE.x", "Folder title left", "Folders", 74.33f, 0f, 120f)
    val folderTitleBaselineGap = dpToken("T-FOLDER-TITLE.gap", "Title baseline above panel", "Folders", 35.67f, 0f, 80f)
    val folderPanelTint = tunable("T-FOLDER-PANEL.tint", "Folder panel brighten", "Folders", 0.03f, 0f, 0.8f) // [MEASURED] IMG_3130: inside ≈ outside (132 vs. 136) → clear glass
    val folderBgBlur = dpToken("T-FOLDER-BG.blur", "Background blur with open folder", "Folders", 14f, 0f, 60f) // [DERIVED] visual comparison IMG_3130
    val folderBgDim = tunable("T-FOLDER-BG.dim", "Dim background", "Folders", 0.15f, 0f, 0.5f) // [MEASURED] ≈ −17 % brightness
    val folderMergeScale = tunable("T-MERGE.scale", "Folder hint size", "Folders", 1.22f, 1f, 1.5f, "×") // [MEASURED] edges 93→72 / 187→162 px (user iPhone 10-14)
    val folderMergeRadius = dpToken("T-MERGE.radius", "Folder intent: distance to icon centre", "Folders", 30f, 8f, 40f) // [MEASURED] triggered at ≈ 26 pt distance
    // Zone around an icon in which no reordering happens (folder intent has priority) [ESTIMATED] ≈ icon area
    val folderMergeNear = dpToken("T-MERGE.near", "Over icon: no reflow until distance", "Folders", 48f, 20f, 80f)
    // Folder hint darkens the glass [MEASURED] user iPhone 10-14: glass inside 75 → 53 with surroundings 96 ≈ +30 % black
    val folderMergeDark = tunable("T-MERGE.dark", "Folder hint: darken glass", "Folders", 0.3f, 0f, 0.6f)
    val folderMergeStill = dpToken("T-MERGE.still", "Folder intent: counts as standstill below", "Folders", 4f, 0f, 20f) // [ESTIMATED]

    // ── Search (T-SEARCH) [MEASURED] IMG_3131 + recording 6.2–7.6 s ─────────────────────
    // Per pt of home offset h [MEASURED] recording3 (fits over all drags)
    val searchScalePerPt = tunable("T-SEARCH.scale", "Home screen shrinks per pt", "Search", 0.0011f, 0f, 0.004f, "×/pt")
    val searchDimPerPt = tunable("T-SEARCH.dim", "Dimming per pt", "Search", 0.0052f, 0f, 0.012f, "/pt") // brightness −1.06/pt at 188
    val searchDimMax = tunable("T-SEARCH.dimMax", "Dimming max (open)", "Search", 0.69f, 0f, 0.95f) // open: 59 of 188
    val searchOpenScale = tunable("T-SEARCH.openScale", "Home screen scale open", "Search", 0.92f, 0.7f, 1f, "×") // [MEASURED] recording3: offset −2 pt, scale 0.92
    val searchBlur = dpToken("T-SEARCH.blur", "Background blur while dragging", "Search", 12f, 0f, 60f) // visual comparison
    val searchBlurOpen = dpToken("T-SEARCH.blurOpen", "Background blur open", "Search", 20f, 0f, 60f) // open blurred more strongly (sharpness 0.2 vs 0.45)
    val searchBlockBlur = dpToken("T-SEARCH.blockBlur", "Suggestions blur while fading in", "Search", 6f, 0f, 40f) // visual comparison h = 52 (12 pt was too strong)
    val searchHeaderX = dpToken("T-SEARCH.headerX", "\"Siri Suggestions\" left", "Search", 17f, 0f, 40f)
    val searchHeaderBaseline = dpToken("T-SEARCH.headerY", "Header baseline", "Search", 87.67f, 40f, 140f)
    val searchHeaderSize = tunable("T-SEARCH.headerSize", "Header size", "Search", 15f, 12f, 22f, "sp") // [MEASURED] "Siri Suggestions" = 114 pt wide
    val searchCardSide = dpToken("T-SEARCH.cardSide", "Card side", "Search", 15.67f, 0f, 40f)
    val searchCardTop = dpToken("T-SEARCH.cardTop", "Card top", "Search", 98.33f, 60f, 160f)
    val searchCardHeight = dpToken("T-SEARCH.cardH", "Card height", "Search", 113.67f, 80f, 160f)
    val searchCardCorner = dpToken("T-SEARCH.cardR", "Card corner radius", "Search", 38f, 10f, 60f) // [ESTIMATED]
    val searchCardFill = Color(0x1AFFFFFF) // measured: card ≈ +18 brightness levels above the background
    val searchFieldSide = dpToken("T-SEARCH.fieldSide", "Search field side", "Search", 7.33f, 0f, 30f)
    val searchFieldHeight = dpToken("T-SEARCH.fieldH", "Search field height", "Search", 46.67f, 30f, 60f)
    val searchFieldGap = dpToken("T-SEARCH.fieldGap", "Search field above keyboard", "Search", 9.33f, 0f, 30f)
    val searchFieldTint = tunable("T-SEARCH.fieldTint", "Search field brighten", "Search", 0.18f, 0f, 0.8f) // [MEASURED] IMG_3131: field ≈ 105 vs. surroundings ≈ 63 brightness
    val searchFieldFontSize = tunable("T-SEARCH.fieldFont", "Search field font", "Search", 20f, 14f, 26f, "sp") // [ESTIMATED] from IMG_3131
    val searchFieldPadding = dpToken("T-SEARCH.fieldPad", "Search field padding", "Search", 16f, 4f, 30f) // [ESTIMATED]
    val searchFieldIcon = dpToken("T-SEARCH.fieldIcon", "Search field magnifier", "Search", 17f, 10f, 30f) // [MEASURED roughly] IMG_3131
    val searchFieldIconGap = dpToken("T-SEARCH.fieldIconGap", "Magnifier → text", "Search", 10f, 0f, 24f) // [ESTIMATED]
    val searchLabelGap = dpToken("T-SEARCH.labelGap", "Suggestion: icon → label", "Search", 5f, 0f, 16f) // [ESTIMATED]
    val searchMicSize = dpToken("T-SEARCH.mic", "Microphone glyph", "Search", 19f, 8f, 30f) // [MEASURED roughly] IMG_3131 ≈ 19 pt tall
    val searchGlyphColor = Color(0xF2FFFFFF) // magnifier + microphone in the field white (IMG_3131)
    val searchTextColor = Color.White
    val searchPlaceholderColor = Color(0x99FFFFFF)

    // ── App Library (T-LIB) [MEASURED] recording2 (still frames 3x, rest position t = 9.9 s) ─────
    val libSearchTop = dpToken("T-LIB.searchTop", "App Library search field top", "App Library", 90f, 20f, 140f)
    val libSearchHeight = dpToken("T-LIB.searchH", "App Library search field height", "App Library", 47.33f, 30f, 60f)
    // App Library field over moving tiles: iPhone (user screenshot 10-18, Liquid Glass 100 %) shows the icons below as soft
    // colour smears with only a thin refracted edge — ours mirrored them several times and stayed sharp
    val libSearchBlur = dpToken("T-LIB.searchBlur", "App Library field: blur", "App Library", 7f, 0f, 20f) // [ESTIMATED from screenshot]
    val libSearchSide = dpToken("T-LIB.searchSide", "App Library search field side", "App Library", 26f, 0f, 48f)
    val libSearchIcon = dpToken("T-LIB.searchIcon", "App Library search field magnifier", "App Library", 18f, 10f, 30f)
    val libSearchIconGap = dpToken("T-LIB.searchIconGap", "Magnifier → text", "App Library", 10.5f, 0f, 24f)
    val libSearchFont = tunable("T-LIB.searchFont", "Search field font", "App Library", 17f, 12f, 22f, "sp") // "App Library" ≈ 100 pt wide
    val libSearchTint = tunable("T-LIB.searchTint", "Search field brighten", "App Library", 0.32f, 0f, 0.8f) // field ≈ +30 brightness above the surroundings
    val libSearchTextColorOnLight = Color(0xFF3C302E) // darkest glyph pixels
    val libSearchTextColor: Color get() = if (wallpaperIsDark) Color(0xE6FFFFFF) else libSearchTextColorOnLight
    val libSide = dpToken("T-LIB.side", "App Library side margin", "App Library", 25.67f, 8f, 48f)
    val libGridTop = dpToken("T-LIB.gridTop", "First tile row top", "App Library", 168.67f, 100f, 240f)
    val libGap = dpToken("T-LIB.gap", "Tile gap horizontal", "App Library", 20f, 8f, 40f)
    val libRowPitch = dpToken("T-LIB.rowPitch", "Tile row pitch", "App Library", 200.67f, 150f, 260f)
    val libTileCorner = dpToken("T-LIB.tileR", "Tile corner radius", "App Library", 27.75f, 10f, 50f) // circle fit ≈ 29 pt, continuous
    val libTilePadding = dpToken("T-LIB.tilePad", "Tile padding", "App Library", 12.67f, 4f, 24f)
    val libTileIconGap = dpToken("T-LIB.iconGap", "Gap large icons", "App Library", 12f, 4f, 24f) // large icons = 64 pt
    val libMini = dpToken("T-LIB.mini", "Mini icon size", "App Library", 25.67f, 12f, 32f)
    val libMiniGap = dpToken("T-LIB.miniGap", "Mini icon gap", "App Library", 6f, 0f, 16f)
    val libTileTint = tunable("T-LIB.tint", "Tile glass brighten", "App Library", 0.05f, 0f, 0.6f) // tile ≈ +5 brightness
    val libLabelGap = dpToken("T-LIB.labelGap", "Tile → label baseline", "App Library", 16.67f, 8f, 40f)
    val libRubberBand = tunable("T-LIB.rubber", "Overscroll limit (× screen height)", "App Library", 1f, 0.2f, 2f)
    val libEdgeBlur = dpToken("T-LIB.edgeBlur", "Top edge: blur", "App Library", 10f, 0f, 30f) // scroll edge: tiles above the field blurred
    val libEdgeEnd = dpToken("T-LIB.edgeEnd", "Top edge: blur until", "App Library", 120f, 40f, 200f)
    // List (A–Z) [MEASURED] t = 12.4 s
    val libListFieldRight = dpToken("T-LIB-LIST.fieldRight", "Search field right (list)", "App Library", 302.33f, 200f, 380f)
    val libListFieldInset = dpToken("T-LIB-LIST.fieldInset", "Magnifier left (list)", "App Library", 18.67f, 4f, 40f)
    val libCancelX = dpToken("T-LIB-LIST.cancelX", "\"Cancel\" left", "App Library", 323f, 280f, 380f)
    val libListTop = dpToken("T-LIB-LIST.top", "List content top", "App Library", 150f, 100f, 220f)
    val libListHeader = dpToken("T-LIB-LIST.header", "Letter header height", "App Library", 40f, 20f, 60f)
    val libListHeaderBaseline = dpToken("T-LIB-LIST.headerBase", "Header baseline", "App Library", 32f, 10f, 50f)
    val libListHeaderFont = tunable("T-LIB-LIST.headerFont", "Header font", "App Library", 16f, 12f, 22f, "sp")
    val libListRow = dpToken("T-LIB-LIST.row", "Row height", "App Library", 72f, 40f, 100f)
    val libListIcon = dpToken("T-LIB-LIST.icon", "Row icon", "App Library", 48f, 24f, 64f)
    val libListSide = dpToken("T-LIB-LIST.side", "Rows left", "App Library", 26.33f, 0f, 48f)
    val libListTextX = dpToken("T-LIB-LIST.textX", "Name left", "App Library", 91f, 60f, 120f)
    val libListSepRight = dpToken("T-LIB-LIST.sepRight", "Separator until", "App Library", 371f, 300f, 402f)
    val libListFont = tunable("T-LIB-LIST.font", "Name font", "App Library", 17f, 12f, 22f, "sp")
    /** Width of the measured iPhone (pt): values measured from its right edge are anchored to OUR right edge via [fromRight]. */
    const val IPHONE_WIDTH = 402f
    /** x of an iPhone value [x] (pt from the left on a 402 pt screen) on a screen [screenW] pt wide, kept at the same distance from the right edge. */
    fun fromRight(x: Float, screenW: Float): Float = screenW - (IPHONE_WIDTH - x)
    val libIndexX = dpToken("T-LIB-LIST.indexX", "Index centre", "App Library", 394.33f, 360f, 402f)
    val libIndexTop = dpToken("T-LIB-LIST.indexTop", "Index top", "App Library", 180f, 100f, 260f)
    val libIndexPitch = dpToken("T-LIB-LIST.indexPitch", "Index line pitch", "App Library", 13.6f, 8f, 20f)
    val libIndexFont = tunable("T-LIB-LIST.indexFont", "Index font", "App Library", 11f, 8f, 14f, "sp")
    val libListBlur = dpToken("T-LIB-LIST.blur", "Tiles behind blur", "App Library", 24f, 0f, 60f) // tiles stay visible as colour patches
    val libListDim = tunable("T-LIB-LIST.dim", "Dimming (list)", "App Library", 0.34f, 0f, 0.8f) // brightness 171 → 113
    val libListSeparator = Color(0x40FFFFFF)
    val libIndexColor = Color(0xE6FFFFFF) // index white (recording2 12.4 s)
    val libListPlaceholder = Color(0x99FFFFFF)
    val libListFieldTint = tunable("T-LIB-LIST.fieldTint", "Search field brighten (list)", "App Library", 0.18f, 0f, 0.8f) // field 156 vs. 130
    // Category expanded [MEASURED] t = 18.2 s: no panel, grid = home grid
    val libCatTitleX = dpToken("T-LIB-CAT.titleX", "Category title left", "App Library", 30f, 0f, 60f)
    val libCatTitleBaseline = dpToken("T-LIB-CAT.titleBase", "Category title baseline", "App Library", 325.67f, 200f, 400f)
    val libCatGridTop = dpToken("T-LIB-CAT.gridTop", "Category grid top", "App Library", 371f, 250f, 450f)
    val libCatBlur = dpToken("T-LIB-CAT.blur", "Category: background blur", "App Library", 24f, 0f, 60f)

    // ── Widgets (T-WIDGET) [MEASURED] recording6 0.2 s (weather + calendar, small) ─────────────
    val widgetSmall = dpToken("T-WIDGET.small", "Small widget (edge)", "Widgets", 164f, 120f, 200f) // 2×2
    val widgetWide = dpToken("T-WIDGET.wide", "Medium/large widget width", "Widgets", 349.33f, 300f, 402f) // 4 columns
    val widgetOverhang = dpToken("T-WIDGET.overhang", "Widget overhangs the icon edges", "Widgets", 3.67f, 0f, 10f) // left 26.33 instead of 30
    val widgetTopOffset = dpToken("T-WIDGET.top", "Widget top from icon top", "Widgets", 0.67f, -5f, 10f)
    val widgetCorner = dpToken("T-WIDGET.r", "Widget corner radius (continuous)", "Widgets", 22f, 10f, 40f) // curve ≈ 27 pt long
    val widgetLabelGap = dpToken("T-WIDGET.labelGap", "Widget label baseline below the widget", "Widgets", 16.33f, 8f, 30f) // [ESTIMATED]
    val widgetGlyph = Color.White
    // Today view (T-TODAY) [MEASURED] recording8 12.5 s
    val todayTop = dpToken("T-TODAY.top", "Today: first widget top", "Widgets", 91.67f, 40f, 160f)
    val todaySide = dpToken("T-TODAY.side", "Today: side margin", "Widgets", 26.33f, 0f, 48f)
    val todayGap = dpToken("T-TODAY.gap", "Today: gap between widgets", "Widgets", 21.33f, 4f, 40f)
    val todayBottom = dpToken("T-TODAY.bottom", "Today: space at the bottom", "Widgets", 40f, 0f, 200f)
    val todayBlur = dpToken("T-TODAY.blur", "Today: wallpaper blur", "Widgets", 20f, 0f, 60f) // 30 → 20: user's iPhone comparison 10-18 (Today + App Library too strong) [ESTIMATED]
    val widgetResizeBlur = dpToken("T-WIDGET.resizeBlur", "Content blur while resizing", "Widgets", 14f, 0f, 40f) // [ESTIMATED] visual comparison
    val widgetHandle = dpToken("T-WIDGET.handle", "Resize handle (arc) radius", "Widgets", 15f, 6f, 30f) // recording8 39.6 s
    val widgetHandleHit = dpToken("T-WIDGET.handleHit", "Resize handle hit radius", "Widgets", 26f, 10f, 50f)

    // App open (only with the Animation Module): corner radius of the card on screen [MEASURED] recording9 172–176
    // (circle fit ≈ 60–75 pt incl. Apple's continuous corner; stays constant during the whole motion)
    val appLaunchCorner = dpToken("T-APP-LAUNCH.r", "App open: card corner radius", "Widgets", 62f, 0f, 100f)

    // ── Context menu (T-CTX) [MEASURED] recording4 2.3 s (Phone in the dock, menu above) ─────────
    val ctxWidth = dpToken("T-CTX.w", "Menu width", "Context menu", 250.67f, 180f, 320f)
    val ctxCorner = dpToken("T-CTX.r", "Menu corner radius", "Context menu", 30f, 10f, 50f) // [ESTIMATED] curve ≈ 38 pt long, continuous
    val ctxRow = dpToken("T-CTX.row", "Row height", "Context menu", 42f, 30f, 60f)
    val ctxLine = dpToken("T-CTX.line", "Extra height per additional text line", "Context menu", 19.33f, 14f, 26f)
    val ctxPadV = dpToken("T-CTX.padV", "Padding top/bottom", "Context menu", 10f, 0f, 24f)
    val ctxGlyphX = dpToken("T-CTX.glyphX", "Glyph centre from left", "Context menu", 40.67f, 16f, 60f)
    val ctxGlyph = dpToken("T-CTX.glyph", "Glyph size", "Context menu", 16.33f, 10f, 26f)
    val ctxTextX = dpToken("T-CTX.textX", "Text left", "Context menu", 64.67f, 30f, 90f)
    val ctxTextRight = dpToken("T-CTX.textRight", "Text right margin", "Context menu", 20f, 4f, 40f) // [ESTIMATED] "View Most Recent Call" wraps
    val ctxFont = tunable("T-CTX.font", "Font", "Context menu", 17f, 12f, 22f, "sp")
    val ctxGap = dpToken("T-CTX.gap", "Gap menu ↔ lifted icon", "Context menu", 9f, 0f, 30f)
    val ctxSide = dpToken("T-CTX.side", "Minimum distance to screen edge", "Context menu", 16f, 0f, 40f)
    val ctxDim = tunable("T-CTX.dim", "Dim background", "Context menu", 0.52f, 0f, 0.9f) // brightness 204 → 98
    val ctxBlur = dpToken("T-CTX.blur", "Menu glass blur", "Context menu", 20f, 0f, 40f) // recording4: background behind the menu strongly blurred
    val ctxTint = tunable("T-CTX.tint", "Menu glass brighten", "Context menu", 0.05f, 0f, 0.5f) // menu ≈ +6 above the dimmed background
    val editMenuTint = tunable("T-CTX.editTint", "Edit menu darken", "Context menu", 0.24f, 0f, 0.8f) // recording6 4.9 s: 145 instead of 188 over a light wallpaper
    val ctxPressedFill = Color(0x1FFFFFFF) // row pressed [ESTIMATED]
    val ctxDestructive = Color(0xFFFC7075) // "Remove App" measured
    val ctxText = Color(0xFFFDFAFB)

    // ── Delete dialog (T-ALERT) [ESTIMATED] iOS 26/27 alert style ─────────────────────
    // width, padding, button height and gap measured on the filmed shake alert (RESEARCH "Shake alert"), ±4 pt
    val alertWidth = dpToken("T-ALERT.w", "Dialog width", "Dialog", 270f, 240f, 360f)
    val alertCorner = dpToken("T-ALERT.r", "Dialog corner radius", "Dialog", 34f, 10f, 50f)
    val alertPadding = dpToken("T-ALERT.pad", "Dialog padding", "Dialog", 14f, 8f, 32f)
    val alertButtonHeight = dpToken("T-ALERT.btnH", "Dialog button height", "Dialog", 42f, 36f, 60f)
    val alertButtonGap = dpToken("T-ALERT.gap", "Dialog button gap", "Dialog", 7f, 0f, 16f)
    val alertTitleSize = tunable("T-ALERT.title", "Dialog title size", "Dialog", 17f, 12f, 22f, "sp")
    val alertBodySize = tunable("T-ALERT.body", "Dialog text size", "Dialog", 14f, 10f, 18f, "sp")
    val alertScrim = tunable("T-ALERT.scrim", "Dialog dimming", "Dialog", 0.2f, 0f, 0.6f)
    val alertTint = tunable("T-ALERT.tint", "Dialog glass brighten", "Dialog", 0.55f, 0f, 1f)
    val alertBlur = dpToken("T-ALERT.blur", "Dialog background blur", "Dialog", 20f, 0f, 40f)
    val alertButtonFill = Color(0x1F000000)
    val destructive = Color(0xFFFF3B30)
    val alertText = Color(0xFF1C1C1E)
    val alertSecondaryText = Color(0xFF3C3C43)

    // ── Wallpaper editor (T-WPE) [MEASURED] recording6 7.7 / 17.5 s ─────────────────────────
    val wpePreviewX = dpToken("T-WPE.previewX", "Preview left", "Wallpaper", 60.33f, 20f, 100f)
    val wpePreviewY = dpToken("T-WPE.previewY", "Preview top", "Wallpaper", 131.33f, 60f, 200f)
    val wpePreviewScale = tunable("T-WPE.previewScale", "Preview scale", "Wallpaper", 0.699f, 0.4f, 1f, "×") // 281 / 402
    val wpePreviewCorner = dpToken("T-WPE.previewR", "Preview corner radius", "Wallpaper", 38f, 0f, 60f) // [ESTIMATED] ≈ display corner × 0.7
    val wpeTopY = dpToken("T-WPE.topY", "Cancel/Done centre y", "Wallpaper", 32f, 10f, 60f)
    val wpeTopSide = dpToken("T-WPE.topSide", "Cancel/Done side", "Wallpaper", 39.33f, 0f, 60f) // capsule edge (centre 73 / 329 pt)
    val wpeButtonW = dpToken("T-WPE.btnW", "Cancel/Done width", "Wallpaper", 67.33f, 40f, 100f) // both equally wide
    val wpeButtonH = dpToken("T-WPE.btnH", "Cancel/Done height", "Wallpaper", 27.33f, 20f, 40f) // = T-EDIT-BTN
    val wpeButtonPad = dpToken("T-WPE.btnPad", "Cancel/Done padding", "Wallpaper", 11f, 4f, 24f)
    val wpeButtonFont = tunable("T-WPE.btnFont", "Cancel/Done font", "Wallpaper", 17f, 11f, 20f, "sp") // cap height ≈ 12.7 pt
    val wpeBarY = dpToken("T-WPE.barY", "Circles centre y", "Wallpaper", 797f, 700f, 860f)
    val wpeBarFirstX = dpToken("T-WPE.barX", "first circle centre x", "Wallpaper", 69f, 20f, 120f)
    val wpeBarPitch = dpToken("T-WPE.barPitch", "Circle pitch", "Wallpaper", 60.5f, 40f, 80f)
    val wpeBarDividerX = dpToken("T-WPE.dividerX", "Divider x", "Wallpaper", 291f, 250f, 330f)
    val wpeBarBlurX = dpToken("T-WPE.blurX", "Blur centre x", "Wallpaper", 332f, 290f, 380f)
    val wpeCircle = dpToken("T-WPE.circle", "Circle diameter", "Wallpaper", 40f, 28f, 56f)
    val wpeLabelY = dpToken("T-WPE.labelY", "Caption baseline", "Wallpaper", 833f, 800f, 870f)
    val wpeLabelFont = tunable("T-WPE.labelFont", "Caption font", "Wallpaper", 12f, 9f, 16f, "sp")
    val wpeSheetTop = dpToken("T-WPE-SHEET.top", "Colour sheet top", "Wallpaper", 539.67f, 400f, 700f)
    val wpeSheetSide = dpToken("T-WPE-SHEET.side", "Colour sheet side", "Wallpaper", 6f, 0f, 30f)
    val wpeSheetCorner = dpToken("T-WPE-SHEET.r", "Colour sheet corner radius", "Wallpaper", 40f, 10f, 60f) // [ESTIMATED]
    val wpeSheetTitleY = dpToken("T-WPE-SHEET.titleY", "Title centre y (from sheet)", "Wallpaper", 36.33f, 10f, 60f)
    val wpeSwatchX = dpToken("T-WPE-SHEET.swatchX", "first colour centre x", "Wallpaper", 57.9f, 20f, 90f)
    val wpeSwatchPitch = dpToken("T-WPE-SHEET.pitch", "Colour grid pitch", "Wallpaper", 57.5f, 40f, 70f)
    val wpeSwatchTop = dpToken("T-WPE-SHEET.swatchY", "first row centre y (from sheet)", "Wallpaper", 95.33f, 60f, 140f)
    val wpeSwatch = dpToken("T-WPE-SHEET.swatch", "Colour circle diameter", "Wallpaper", 33f, 20f, 44f)
    val wpeSliderY = dpToken("T-WPE-SHEET.sliderY", "Slider centre y (from sheet)", "Wallpaper", 270.33f, 200f, 320f)
    val wpeSliderX = dpToken("T-WPE-SHEET.sliderX", "Slider left", "Wallpaper", 41.8f, 10f, 80f)
    val wpeSliderH = dpToken("T-WPE-SHEET.sliderH", "Slider track height", "Wallpaper", 14.5f, 4f, 24f)
    val wpeThumb = dpToken("T-WPE-SHEET.thumb", "Slider thumb", "Wallpaper", 32f, 20f, 44f)

    // T-SWIPE — swipe to delete in lists [MEASURED user's iPhone recording 11-26, Messages, 3 px/pt, 30 fps]:
    // round red button 49.3 pt (148 px) grows from a dot as the row slides, right inset 10.7 pt (32 px); pulled further it
    // stretches into a capsule; past the full-swipe point it snaps to the full row width (left edge 87 pt from the screen)
    val swipeButton = dpToken("T-SWIPE.button", "Swipe action: button diameter", "Lists", 49.3f, 30f, 60f)
    val swipeInset = dpToken("T-SWIPE.inset", "Swipe action: inset from the row end", "Lists", 10.7f, 0f, 24f)
    // while swiped the row becomes a highlighted card with rounded ends (36/36/38 on black, right edge ≈ 12 pt radius) [MEASURED]
    val swipeRowCorner = dpToken("T-SWIPE.rowCorner", "Swiped row: corner radius", "Lists", 12f, 0f, 30f)
    // full-swipe point: a 17.3 pt sliver of the row stays at the left (52 px, round right edge), then the inset, then the capsule [MEASURED]
    val swipeSliver = dpToken("T-SWIPE.sliver", "Full swipe: visible row sliver", "Lists", 17.3f, 0f, 40f)
    val swipeFullAt = tunable("T-SWIPE.fullAt", "Full swipe from this share of the row width", "Lists", 0.6f, 0.3f, 0.9f) // red 568 → snap, row ≈ 380 pt [MEASURED]
    /** 18 colours from the iOS colour sheet, sampled (recording6 17.5 s). */
    val wallpaperSwatches = intArrayOf(
        0xFF47D3FE.toInt(), 0xFF6BA2FE.toInt(), 0xFFB185FD.toInt(), 0xFFE14FFE.toInt(), 0xFFFF6BA0.toInt(), 0xFFFE8B7F.toInt(),
        0xFFFF9E73.toInt(), 0xFFFEC66F.toInt(), 0xFFFEE370.toInt(), 0xFFFFFE91.toInt(), 0xFFFFFE8D.toInt(), 0xFFBBF48B.toInt(),
        0xFFACC0A4.toInt(), 0xFF9BB8C0.toInt(), 0xFFC0A9BF.toInt(), 0xFFC9BDB0.toInt(), 0xFFFFFFFF.toInt(), 0xFF000000.toInt(),
    )

    // ── Clear and Tinted Dark, icons and widgets (T-CLEAR / T-TINT-DARK) [MEASURED roughly] recording7 15.6 / 17.2 / 22.4 s
    const val CLEAR_DARK_TINT = 0.35f
    const val TINT_DARK_BG_V = 0.38f
    const val TINT_DARK_BG_S = 1.15f
    const val TINT_DARK_FG_S = 0.45f
    const val TINT_GLASS_TOP = 0.8f    // a bit more transparent at the top (gloss)
    const val TINT_GLASS_BOTTOM = 0.93f
    const val CLEAR_WIDGET_GAIN = 1.5f // [ESTIMATED]

    // ── Tinted icon style, Light variant (T-TINT) [MEASURED] user iPhone 10-16 (iOS 27, hue 315, saturation slider at max):
    // icons AND widgets get the same opaque plate hsv(h, 0.69, 0.54 → 0.51 top to bottom); icon glyphs almost white with
    // a hint of the hue (S 0.07–0.21, V 0.85–1.0); widget text white. Saturations scale with the saturation slider.
    const val TINT_PLATE_S = 0.69f
    const val TINT_PLATE_V_TOP = 0.54f
    const val TINT_PLATE_V_BOTTOM = 0.51f
    const val TINT_GLYPH_S = 0.12f
    const val TINT_GLYPH_V = 0.95f
    /** Widgets: content brightness → plate…glyph; × this so light content (≈ 0.85) already reaches the glyph colour. */
    const val TINT_WIDGET_GAIN = 1.15f
    /** Customise › sun: wallpaper dimming in dark mode [ESTIMATED]. */
    // folder background snapshot: the open folder's icon is cut out (padding and label height as shares of the icon)
    const val FOLDER_SNAP_PAD = 0.2f
    const val FOLDER_SNAP_LABEL = 0.5f
    /** Blur radius (dp) at which the blurred still over a live wallpaper is fully there [ESTIMATED]. */
    const val LIVE_BLUR_FADE = 8f
    const val WALLPAPER_DARK_DIM = 0.3f
    /** Customise › large icons: icon scale (labels hidden, the icon grows into their space) [ESTIMATED]. */
    const val LARGE_ICON_SCALE = 1.2f
    /** Icons: motif brightness gain and minimum lift towards the glyph colour (iOS glyphs are clearly lighter than the
     *  plate everywhere, mostly near white) [DERIVED from the side-by-side comparison with the user's iPhone 10-16;
     *  the user preferred this over flat glyphs and over the icon pack's monochrome icons]. */
    const val TINT_ICON_GAIN = 1.3f
    const val TINT_ICON_FLOOR = 0.35f

    // ── Liquid Glass on app icons (T-ICON-GLASS) [ESTIMATED] after published descriptions of iOS 27 (sharper layers,
    // highlights along the top and bottom edges; edge ≈ 1–1.5 pt and near-black Dark plates from a filmed phone, youtu.be/GngAGGNcT7U); widths and offsets are shares of the icon's edge
    const val ICON_GLASS_PX = 256          // the overlay is drawn once at this size
    const val ICON_GLASS_EDGE_W = 0.018f
    const val ICON_GLASS_EDGE_TOP = 0.85f
    const val ICON_GLASS_EDGE_SIDE = 0.16f
    const val ICON_GLASS_EDGE_BOTTOM = 0.55f
    const val ICON_GLASS_LEAN = 0.35f      // the light comes a little from the left
    const val ICON_GLASS_GLOW = 0.3f
    const val ICON_GLASS_GLOW_W = 0.05f
    const val ICON_GLASS_DOME = 0.1f
    const val WIDGET_GLASS_PIECE = 1.7f    // corner piece of the widget edge, × corner radius (the curve ends inside it)
    const val WIDGET_GLASS_DOME = 0.06f
    const val ICON_DEPTH_SHADOW = 0.3f     // motif above its plate: shadow strength, softness, drop
    const val ICON_DEPTH_BLUR = 0.03f
    const val ICON_DEPTH_DROP = 0.022f
    const val ICON_DEPTH_EDGE = 0.55f      // light along the motif's upper edges
    const val ICON_DEPTH_EDGE_W = 0.012f
    // glass under icons and widgets (the folder's glass plus this) [ESTIMATED]
    const val WIDGET_BUTTON_REACH = 13f    // dp from a symbol's pixel to the fill of the button around it
    const val GLASS_TINT_WASH = 0.7f       // tint colour over the glass, Tinted Light
    const val GLASS_MINI_FILL = 0.16f      // tiny icons in folders and library tiles: a flat film instead of glass
    const val ICON_GLYPH_BOTTOM = 0.82f    // opacity of a one-colour motif at its lower end

    // ── Object rim (T-OBJ-RIM): light edge of icons and widgets [MEASURED] user iPhone 10-18 (2.29 px/pt): plate 43 → edge
    // 102 (white α ≈ 0.28) on the top/bottom hairline, then +14/+9/+5 inwards (glow α ≈ 0.07); sides almost none
    val objectRimLine = tunable("T-OBJ-RIM.line", "Icon/widget rim: light line", "Icon", 0.3f, 0f, 1f)
    val objectRimGlow = tunable("T-OBJ-RIM.glow", "Icon/widget rim: inner glow", "Icon", 0.07f, 0f, 0.5f)

    // ── Wallpaper (own generated gradient; colours sampled from IMG_3123) ───
    val wallpaperBase = Color(0xFFC3C1C0)
    val wallpaperLight = Color(0xFFD4D2CF)
    val wallpaperDark = Color(0xFFB8B6B6)

    fun touch() = Unit
}

/** Tunable in pt = dp. */
class DpToken(val tunable: Tunable) {
    val dp: Dp get() = tunable.value.dp
    val value: Float get() = tunable.value
}

private fun dpToken(id: String, label: String, group: String, default: Float, min: Float, max: Float) =
    DpToken(tunable(id, label, group, default, min, max, "pt"))

/**
 * T-CC-EXP — expanded Control Center modules and small details, all in pt [MEASURED] user's iPhone recording 10-19 16-26
 * (1206 px = 402 pt): connectivity 21.9 s, brightness 36.5 s, media page 53.6 s, open grid 5.2 s.
 */
/**
 * T-ABOUT — Settings › About [ESTIMATED]: banner with the current wallpaper and a large Liquid Glass "27" (user
 * 2026-11-30, like a system update banner), then Software Update. Values relative to the settings groups (24 pt corners, 52 pt rows).
 */
object AboutLayout {
    // banner (user 2026-11-30, like a system update banner): current wallpaper, "Liquidy" on top, a large glass "27"
    const val BANNER_ASPECT = 2.0f // width / height
    const val BANNER_TITLE = 22f   // sp "Liquidy"
    const val DIGITS_H = 0.50f     // glass digits' cap height relative to the banner height
    const val DIGITS_WEIGHT = 700  // Inter weight of the digits
    const val DIGITS_Y = 0.55f     // digits' centre from the top (title above, version below)
    // the digits are real Liquid Glass (T-GLASS lens + light rim on the digit shape, glass/ShapeGlass)
    const val GLASS_EDGE_MAX = 0.065f // refraction zone at most this share of the cap height (< half a stroke at weight 700)
    const val GLASS_THICKNESS = 1.6f  // large element = thicker glass (more refraction), like LiquidGlass(thickness)
    const val GLASS_WHITE = 0.06f  // slight brightening inside the digits
    const val GLASS_RIM_ALPHA = 0.5f  // light rim (Kyant highlight style alpha 0.5 × rim 1)
    const val CUTOUT_GAP = 10f     // pt between a hole-punch camera and the banner
    const val GLASS_SHADOW = 14f   // dp soft shadow under the digits
    const val GLASS_SHADOW_ALPHA = 0.20f
    const val SCRIM = 0.18f        // dark veil at the bottom of the banner (keeps the white text readable)
    const val BADGE_H = 34f        // pt capsule badges (design generation, active style)
    const val BADGE_TILE = 22f     // pt tile inside a badge
    const val UPDATE_ICON = 52f    // pt icon in the update card
    const val NOTES_LINES = 6      // release notes collapsed to this many lines ("More")
    const val BAR_H = 6f           // pt download bar
    const val SPINNER = 18f        // pt spinner
    val DUO_TILE = Color(0xFF30B0C7)
    val PHONE_TILE = Color(0xFF636366)
    val ACCENT = Color(0xFF007AFF)
    val GREEN = Color(0xFF34C759)
    val RED = Color(0xFFFF3B30)
}

object CcLayout {
    // timer panel (RESEARCH "Timer ruler and large connectivity"), measured on a filmed phone, ±2 pt
    const val TIMER_SIDE = 11f        // gap to the screen edges, like the expanded island
    const val TIMER_MAX_W = 408f
    const val TIMER_H = 158f
    const val TIMER_CORNER = 44f
    const val TIMER_NUMBERS_Y = 43f   // centre of the minute numbers
    const val TIMER_TICKS_TOP = 57f
    const val TIMER_TICKS_H = 29f
    const val TIMER_TICK_W = 3.5f
    const val TIMER_PITCH = 8.8f      // one minute
    const val TIMER_POINTER_Y = 92f
    const val TIMER_POINTER = 10f
    const val TIMER_ROW_Y = 122f      // centre of "Start Timer" and the time
    const val TIMER_INSET = 25f
    const val TIMER_BUTTON_H = 36f
    const val TIMER_TIME_SP = 38f
    const val TIMER_DEFAULT = 15      // minutes on first opening
    const val TIMER_MAX = 180         // [ESTIMATED]
    // connectivity at 4 × 4: two columns of four capsules
    const val WIDE_PAD = 10f
    const val WIDE_GAP = 8f
    const val WIDE_ICON = 36f
    // page springs (page + per-row followers, in pages) settle below this: ≈ 0.25 pt on a 490 pt page, not visible
    const val PAGE_SETTLE = 0.0005f
    // compact connectivity: four small circles in the bottom-right quarter
    const val QUAD_D = 25f
    const val QUAD_OFFSET = 15f       // their centres lie ± this around the big circle's centre
    // expanded connectivity: capsule (68), 2 × 2 tiles (153), 3 capsules (68), gaps 17.5, from y = 103
    const val EXP_TOP = 103f
    const val EXP_GAP = 17.5f
    const val EXP_ROW = 68f
    const val EXP_TILE = 153f
    const val EXP_ICON = 41f
    const val EXP_ICON_INSET = 12.5f
    const val EXP_TEXT_X = 62f
    // expanded sliders (brightness/volume): 140 × 370 capsule centred, glyph above, three round buttons below
    const val BIG_SLIDER_W = 140f
    const val BIG_SLIDER_H = 370f
    const val BIG_SLIDER_Y = 252f
    const val BIG_GLYPH_Y = 151f
    const val BIG_GLYPH = 38f
    const val BIG_BUTTON_Y = 730f
    const val BIG_BUTTON_D = 56f
    const val BIG_BUTTON_PITCH = 114.5f
    // expanded media: 325 × 582 panel, 277 artwork
    const val MEDIA_W = 325f
    const val MEDIA_H = 582f
    const val MEDIA_Y = 175f
    const val MEDIA_ART = 277f
    const val MEDIA_INSET = 24f
    // slider glyph centre above the slider bottom
    const val SLIDER_GLYPH_FROM_BOTTOM = 35f
    // + / power stick out of the grid edge
    const val BUTTON_OUT = 2.5f

    // Duo [MEASURED] iPhone Duo simulator iOS 27.1 (951 × 669 pt unfolded, 466 × 678 pt folded)
    // unfolded: the Control Center fills only the right page (right of the hinge, blurred), grid x 535 pt, top 112 pt,
    // + / power centred at y 47 pt (+ at the grid's left edge, power at its right edge)
    const val DUO_OPEN_GRID_FROM_RIGHT = 416f // grid left = width − 416 (951 → 535)
    const val DUO_OPEN_TOP = 112f
    // module pitch 84 pt across and down (68 pt modules, 16 pt gaps) [MEASURED] simulator edit mode 2026-11-26:
    // columns 569/653/737/821, rows 128 … 548 (the phone uses 17/19 pt)
    const val DUO_GAP = 16f
    // folded: grid from x 30 pt, top 109 pt (right of it the status column)
    const val DUO_FOLDED_GRID_LEFT = 30f
    const val DUO_FOLDED_TOP = 109f
    const val DUO_BUTTON_Y = 47f
    // status column below the ring (centre offsets from the ring centre): "100 %" +19, Wi-Fi +60, bars +119, carrier +134
    const val DUO_STATUS_PERCENT = 19f
    const val DUO_STATUS_WIFI = 60f
    const val DUO_STATUS_BARS = 119f
    const val DUO_STATUS_CARRIER = 134f
    // expanded panels must fit 669 pt: connectivity from y 28 with 12 pt gaps and 140 pt tiles; brightness/volume
    // glyph y 56, slider from y 96, buttons at y 560 [DERIVED from the phone layout to fit the Duo height]
    const val DUO_EXP_TOP = 28f
    const val DUO_EXP_GAP = 12f
    const val DUO_EXP_TILE = 140f
    const val DUO_BIG_GLYPH_Y = 56f
    const val DUO_BIG_SLIDER_Y = 96f
    const val DUO_BIG_BUTTON_Y = 560f

    // Edit mode ("+") [MEASURED] Duo simulator 2026-11-26: faint circle on every cell (6 rows), "−" badge Ø 24 pt
    // centred ≈ 8 pt inside the module's top-left, a glass arc hugging the bottom-right corner as resize handle,
    // "⊕ Add a Control" centred 44 pt above the bottom
    const val EDIT_ROWS = 6
    // control modules: the glyph stays centred in the top-left cell at the 1×1 size (share of the cell) in every
    // shape, with no circle of its own; on/off is the whole tile [MEASURED user's iPhone recording]
    const val MODULE_GLYPH_SHARE = 0.42f
    // resizing: the others only reflow once the new size is nearer by this many cells (no jumping back and forth)
    const val RESIZE_HYSTERESIS = 0.3f
    // page dots right of the grid [ESTIMATED] (the original shows small glyphs there)
    const val PAGE_DOT = 7f
    const val PAGE_DOT_PITCH = 16f
    const val PAGE_DOTS_OUT = 14f
    const val PAGE_DOT_TOUCH = 28f
    const val PAGE_DOT_OFF = 0.35f
    const val PAGE_GLYPH = 13f // heart / note / antenna in place of a dot [MEASURED] review video 6:28, filmed phone, ±2
    const val EDIT_SLOT_ALPHA = 0.12f
    // an empty slot under the module being resized fades out only late: from this share of it covered until fully
    // covered (user 11-26 on the original: "fade out, quite at the end") [ESTIMATED]
    const val SLOT_FADE_FROM = 0.6f
    const val EDIT_BADGE = 24f
    const val EDIT_BADGE_OUT = 4f
    const val EDIT_HANDLE_TOUCH = 40f
    const val EDIT_HANDLE_GAP = 1f
    const val EDIT_HANDLE_STROKE = 7f
    const val EDIT_ADD_FROM_BOTTOM = 44f
    const val EDIT_ADD_ABOVE_GESTURES = 22f // Android: keep the button's centre this far above the gesture bar
    // "Add a Control" panel [MEASURED] same simulator: 418 pt wide, centred, top 8 pt, corners 40 pt, dark; search field
    // 44 pt tall at y 33 with 27 pt side insets; controls Ø 62 pt at a 100 pt pitch, name 12 pt below
    const val GALLERY_W = 418f
    const val GALLERY_TOP = 8f
    const val GALLERY_CORNER = 40f
    const val GALLERY_BG = 0xF0282A27
    const val GALLERY_DIM = 0.25f // [ESTIMATED]
    const val GALLERY_ITEM = 62f
    const val GALLERY_FIELD_Y = 33f
    const val GALLERY_FIELD_H = 44f
    const val GALLERY_PITCH = 91f // 4 per row inside 364 pt (418 − 2 × 27)
    // a tap still counts if the finger let go up to this far outside a pulled control [ESTIMATED]
    const val PRESS_TAP_SLACK = 24f
}


/** Duo status symbols floating over other apps (data/StatusOverlay). */
object StatusOverlayLayout {
    // overlay window anchored top-right; the symbols keep the home screen's column centre (47 pt from the right edge)
    const val WINDOW_W = 120f
    const val WINDOW_H = 140f
    const val COLUMN_FROM_RIGHT = 47f
    // over apps the bundle shrinks and moves up (user 11-26: 0.7 / −15 was too small and too high; now the clock top
    // 30 pt → 17 dp, the dots' bottom 96 pt → 71 dp, a little below the 52 dp status bar)
    // user 11-26: 0.82 still a bit big → 0.75, 6 dp further right (towards the screen edge), 3 dp higher
    const val SCALE = 0.75f
    const val SHIFT_Y = -11f
    const val SHIFT_X = 6f
    // user position offset range (dp) for Settings › Symbols over Apps — up only until the clock reaches the edge,
    // right only until the ring reaches it
    const val OFFSET_X_MIN = -60f
    const val OFFSET_X_MAX = 18f
    const val OFFSET_Y_MIN = -10f
    const val OFFSET_Y_MAX = 60f
    // touch area over the (scaled) symbols that opens the Control Center — only this small spot blocks the app below
    const val TOUCH_W = 60f
    const val TOUCH_H = 72f
    // Duo unfolded: native blur strips from the hinge (radius steps up per strip, T-CC.duoBlurFeather wide); 8 instead
    // of 4 (user 11-26: steps faintly visible) — the strips are narrow, the cost is mostly the one wide last strip
    const val BLUR_STEPS = 8
    // width of that ramp over apps (dp): wider than the home screen's measured T-CC.duoBlurFeather (125) because native
    // windows can only step, not fade — a wider ramp hides the steps (user 11-26) [ESTIMATED]
    const val BLUR_FEATHER = 200f
    // a pull too short to show the panel: close its window again after this long (ms)
    const val CLOSE_CHECK_MS = 600L
    // Android took over a pull from the status bar zone: open on the spring after the queued finger snaps (≈ 2 frames)
    const val OPEN_AFTER_CANCEL_MS = 40L
    // closing: below this panel progress the floating symbols take over again (poses are identical there)
    const val HANDBACK_PROGRESS = 0.03f
    // …and the status column has (almost) finished converging into the ring (unfold, per s)
    const val HANDBACK_VELOCITY = 0.5f
    // back home: time for the launcher to draw its own symbols before the floating ones go (ms, ≈ 2 frames)
    const val HANDOVER_MS = 40L
    // luminance (0…1) of the app content behind the symbols above which they turn black
    const val LIGHT_BACKDROP = 0.6f
    // first sample after an app change, once its window has drawn (ms) [ESTIMATED]
    const val SAMPLE_DELAY_MS = 450L
    // normal phone style: pull zones in the status bar, split in the middle like on the home screen (right → Control
    // Center, left → Notification Center); below this screen height (dp, landscape) the panels don't fit [ESTIMATED]
    const val PHONE_ZONE_SHARE = 0.5f
    const val PHONE_MIN_HEIGHT = 600f
    // zone height (dp) should Android report no status bar height (its usual minimum)
    const val PHONE_ZONE_FALLBACK_H = 24f
}

/**
 * T-NC — Notification Center [MEASURED] user's iPhone recording notification-center-lockscreen 2026-11-30 at 21.0 s
 * (1206 px = 402 pt wide, 874 pt tall), RESEARCH "Notification Center". Card values: the recording shows no
 * notifications → [ESTIMATED] from the original's look.
 */
object NcLayout {
    val cameraSwipe = tunable("T-NC.cameraSwipe", "Swipe left for the camera", "Notification Center", 80f, 40f, 200f, "pt") // [ESTIMATED]
    val dateTop = tunable("T-NC.dateTop", "Date: cap top", "Notification Center", 87f, 40f, 200f, "pt")          // [MEASURED] 87–103
    val dateSize = tunable("T-NC.dateSize", "Date: font size", "Notification Center", 21f, 12f, 32f, "sp")       // [MEASURED] cap 16 pt
    val clockTop = tunable("T-NC.clockTop", "Clock: digit top", "Notification Center", 117f, 60f, 260f, "pt")    // [MEASURED]
    val clockHeight = tunable("T-NC.clockH", "Clock: digit height", "Notification Center", 235f, 80f, 320f, "pt") // [MEASURED] 117–352
    val clockSide = tunable("T-NC.clockSide", "Clock: side margin", "Notification Center", 26f, 0f, 80f, "pt")   // [MEASURED] 26–373
    val clockAlpha = tunable("T-NC.clockAlpha", "Clock: opacity (glass)", "Notification Center", 0.82f, 0.3f, 1f) // [ESTIMATED]
    val button = tunable("T-NC.button", "Flashlight/camera: diameter", "Notification Center", 58f, 30f, 80f, "pt") // [MEASURED] 176 px at 9.95 s
    val buttonX = tunable("T-NC.buttonX", "Flashlight/camera: centre from the side", "Notification Center", 75f, 30f, 120f, "pt") // [MEASURED] 224 / 226 px
    val buttonPress = tunable("T-NC.buttonPress", "Flashlight/camera: grows while held", "Notification Center", 1.59f, 1f, 2f, "×") // [MEASURED] rest 93.3 / 58.7 pt (97 at 21.0 s is the overshoot, M-NC-BUTTON)
    val glyph = tunable("T-NC.glyph", "Flashlight/camera: symbol height", "Notification Center", 25f, 10f, 40f, "pt") // [MEASURED] ≈ 24–26 pt
    // clock digits: rounded, very condensed strokes [MEASURED] 21.0 s ("0" 76 pt wide, stroke ≈ 22 pt, gap 10 pt, colon dots 20 pt)
    val digitW = tunable("T-NC.digitW", "Clock: digit width / height", "Notification Center", 0.32f, 0.2f, 0.6f)
    val digitStroke = tunable("T-NC.digitStroke", "Clock: stroke / digit width", "Notification Center", 0.29f, 0.1f, 0.45f)
    val digitGap = tunable("T-NC.digitGap", "Clock: gap between digits", "Notification Center", 10f, 0f, 30f, "pt")
    val colonW = tunable("T-NC.colonW", "Clock: colon cell (incl. gaps)", "Notification Center", 46f, 10f, 80f, "pt")
    val clockRim = tunable("T-NC.clockRim", "Clock: light glass rim width", "Notification Center", 2.5f, 0f, 8f, "pt") // [ESTIMATED]
    val clockBody = tunable("T-NC.clockBody", "Clock: glass body opacity", "Notification Center", 0.55f, 0f, 1f) // [ESTIMATED]
    // the sheet's bottom edge is thick glass: a band that bends what lies behind, light rim, slight colour fringe
    // [MEASURED visually] 9.95 / 10.15 s crops: corners ≈ 45 pt, band ≈ 40 pt, warm/cool fringe on the curved edge
    // 2026-11-30 over an app (ScreenRecording 12-54-46, RESEARCH "Notification Center pulled over an app"): bottom band
    // ≈ 27 pt with a compressed mirror in the last ≈ 5 pt (stronger refraction), rainbow fringes inside the band; the
    // side edges pull content outward over the whole height (≈ 5 pt shift 11 pt from the side) — offset = amount × depth²
    // in the band: sides 26 pt / 16 pt fit both side points (5 pt at 11 pt, ≈ 15 pt at the edge), bottom 27 pt / 18 pt
    // gives the mirror in the last ≈ 6 pt [MEASURED / fitted]
    val lensBand = tunable("T-NC.lensBand", "Sheet edge: refracting band", "Notification Center", 27f, 0f, 120f, "pt")
    val lensAmount = tunable("T-NC.lensAmount", "Sheet edge: refraction", "Notification Center", 18f, 0f, 80f, "pt")
    val lensSideBand = tunable("T-NC.lensSideBand", "Sheet sides: refracting band", "Notification Center", 26f, 0f, 120f, "pt")
    val lensSideAmount = tunable("T-NC.lensSideAmount", "Sheet sides: refraction", "Notification Center", 16f, 0f, 80f, "pt")
    // corner zone: a point 16 pt from the side ≈ 40 pt above the edge moved 9–14 pt (sides alone would give ≈ 4)
    val lensCornerBoost = tunable("T-NC.lensCornerBoost", "Sheet corners: extra refraction", "Notification Center", 25f, 0f, 80f, "pt")
    val lensFringe = tunable("T-NC.lensFringe", "Sheet edge: colour fringe", "Notification Center", 0.15f, 0f, 0.5f)
    val lensRim = tunable("T-NC.lensRim", "Sheet edge: rim light", "Notification Center", 0.35f, 0f, 1f)
    val haze = tunable("T-NC.haze", "Sheet: lighter than behind", "Notification Center", 0.04f, 0f, 0.3f) // [MEASURED] ≈ +8 levels
    val buttonY = tunable("T-NC.buttonY", "Flashlight/camera: centre from the bottom", "Notification Center", 79f, 30f, 140f, "pt") // [MEASURED] 795 / 874
    // 58 pt: fitted to the curved edge over an app (2026-11-30, 175 px circle) — earlier 45 pt was judged by eye. Only
    // the fallback: the sheet uses the display's own corner radius when the device reports one (the original's sheet
    // snaps into the phone's corners)
    val corner = tunable("T-NC.corner", "Sheet: bottom corner radius", "Notification Center", 58f, 0f, 80f, "pt")  // [MEASURED]
    // pulled over an app: the app below the sheet dims with the edge position, 0 → 34 % black, full at 220 pt [MEASURED]
    val dimMax = tunable("T-NC.dimMax", "Over an app: dimming below the sheet", "Notification Center", 0.34f, 0f, 0.8f)
    val dimFull = tunable("T-NC.dimFull", "Over an app: full dimming at edge", "Notification Center", 220f, 20f, 600f, "pt")
    // inside the sheet over an app: a faint grey veil (240 → 234) instead of T-NC.haze, and only a faint white wash over
    // the last ≈ 80 pt (the 240 → 247–252 measured in the grey side margin was mostly the side lens pulling the white
    // card outward — text in the band stays dark and sharp, 2.90 s) [MEASURED 1.77 s / corrected 2026-11-30]
    val appVeil = tunable("T-NC.appVeil", "Over an app: grey veil in the sheet", "Notification Center", 0.025f, 0f, 0.3f)
    val washH = tunable("T-NC.washH", "Over an app: white wash height above the edge", "Notification Center", 80f, 0f, 200f, "pt")
    val washMax = tunable("T-NC.washMax", "Over an app: white wash at the edge", "Notification Center", 0.12f, 0f, 1f)
    val rim = tunable("T-NC.rim", "Sheet: light band at the bottom edge", "Notification Center", 26f, 0f, 80f, "pt") // [ESTIMATED]
    val grab = tunable("T-NC.grab", "Sheet edge below the finger", "Notification Center", 56f, 0f, 160f, "pt")    // [ESTIMATED]
    val edgeZone = tunable("T-NC.closeZone", "Swipe up from the bottom closes", "Notification Center", 120f, 40f, 300f, "pt") // [ESTIMATED]
    val listTop = tunable("T-NC.listTop", "List: first card below the clock", "Notification Center", 378f, 200f, 600f, "pt") // [ESTIMATED]
    val maxWidth = tunable("T-NC.maxWidth", "List: widest (Duo unfolded)", "Notification Center", 402f, 300f, 700f, "pt")
    // cards [ESTIMATED]
    val side = tunable("T-NC-CARD.side", "Card: side margin", "Notification Center", 15f, 0f, 30f, "pt")
    val cardCorner = tunable("T-NC-CARD.corner", "Card: corner radius", "Notification Center", 20f, 8f, 40f, "pt")
    val liveDark = tunable("T-NC.liveDark", "Live Activity card: black over the glass", "Notification Center", 0.55f, 0f, 1f, "α") // [ESTIMATED]
    val padH = tunable("T-NC-CARD.padH", "Card: padding across", "Notification Center", 14f, 6f, 24f, "pt")
    val padV = tunable("T-NC-CARD.padV", "Card: padding down", "Notification Center", 12f, 6f, 24f, "pt")
    val icon = tunable("T-NC-CARD.icon", "Card: app icon", "Notification Center", 38f, 20f, 50f, "pt")
    val gap = tunable("T-NC-CARD.gap", "Card: gap between cards", "Notification Center", 8f, 0f, 20f, "pt")
    val title = tunable("T-NC-CARD.title", "Card: title size", "Notification Center", 15f, 11f, 20f, "sp")
    val body = tunable("T-NC-CARD.body", "Card: text size", "Notification Center", 15f, 11f, 20f, "sp")
    val time = tunable("T-NC-CARD.time", "Card: time size", "Notification Center", 13f, 10f, 18f, "sp")
    val peek = tunable("T-NC-CARD.peek", "Stack: visible edge of each card behind", "Notification Center", 9f, 3f, 20f, "pt")
    val peekInset = tunable("T-NC-CARD.peekInset", "Stack: each card behind narrower by (per side)", "Notification Center", 10f, 0f, 30f, "pt")
    val blur = tunable("T-NC-CARD.blur", "Card: glass blur", "Notification Center", 3f, 0f, 60f, "pt") // clear Liquid Glass: the wallpaper's lines stay readable [user's screenshot 12-01]
    val tint = tunable("T-NC-CARD.tint", "Card: dark tint", "Notification Center", 0.28f, 0f, 0.8f)
    // notifications are clear Liquid Glass with white text in both modes; light mode lightens the glass more [user 12-01]
    val lightWhite = tunable("T-NC-CARD.lightWhite", "Card (light mode): white tint", "Notification Center", 0.16f, 0f, 0.9f) // [MEASURED] 85 → 113 inside, screenshot 12-01
    val whiteTint = tunable("T-NC-CARD.white", "Card: white tint (dark mode)", "Notification Center", 0.05f, 0f, 0.5f) // [MEASURED] 20 → 31 inside, recording 12-01
    // lock-screen editing (RESEARCH "Lock-screen editing") [MEASURED] 28.3 / 50.0 / 79.5 / 133 s, 1 px = 2 pt in the crops
    val listGap = tunable("T-NC.listGap", "List: gap below the clock / widgets", "Notification Center", 26f, 0f, 80f, "pt") // [MEASURED] 352 → 378
    val wideH = tunable("T-NC.wideH", "Wide clock: digit height", "Notification Center", 86f, 40f, 160f, "pt")      // [MEASURED] 133 s: 120–206
    val wideTop = tunable("T-NC.wideTop", "Wide clock: digit top", "Notification Center", 120f, 60f, 200f, "pt")    // [MEASURED]
    val widgetSmall = tunable("T-NC.widgetSmall", "Lock widget: small size", "Notification Center", 60f, 40f, 100f, "pt") // [MEASURED] ring 58 pt, recording 12-01 37.6 s
    val widgetGap = tunable("T-NC.widgetGap", "Lock widget: gap", "Notification Center", 12f, 0f, 30f, "pt")       // [ESTIMATED]
    val widgetCorner = tunable("T-NC.widgetCorner", "Lock widget: wide corner", "Notification Center", 22f, 0f, 40f, "pt") // [ESTIMATED]
    val widgetTop = tunable("T-NC.widgetTop", "Lock widgets: below the clock", "Notification Center", 16f, 0f, 60f, "pt") // [MEASURED] recording 12-01 16.5 s: digits end 205, widget 221 pt
    val galleryScale = tunable("T-NC.galleryScale", "Gallery: card scale", "Notification Center", 0.71f, 0.4f, 1f, "×") // [MEASURED] 28.0 s
    val galleryCorner = tunable("T-NC.galleryCorner", "Gallery: card corner (full size)", "Notification Center", 56f, 0f, 90f, "pt") // [ESTIMATED]
    val galleryTitleY = tunable("T-NC.galleryTitleY", "Gallery: title centre", "Notification Center", 96f, 40f, 160f, "pt") // [MEASURED]
    val customiseW = tunable("T-NC.customiseW", "Gallery: Customise width", "Notification Center", 184f, 100f, 260f, "pt") // [MEASURED] 110–294
    val customiseH = tunable("T-NC.customiseH", "Gallery: Customise height", "Notification Center", 52f, 30f, 70f, "pt") // [MEASURED] 786–838
    val customiseY = tunable("T-NC.customiseY", "Gallery: Customise centre from the bottom", "Notification Center", 62f, 20f, 140f, "pt") // [MEASURED] 812 / 874
    val galleryPlus = tunable("T-NC.galleryPlus", "Gallery: + diameter", "Notification Center", 48f, 30f, 70f, "pt") // [MEASURED]
    val galleryPlusX = tunable("T-NC.galleryPlusX", "Gallery: + centre x", "Notification Center", 340f, 250f, 400f, "pt") // [MEASURED] on 402
    val editTopBtnY = tunable("T-NC.editTopY", "Edit: Cancel/Done centre", "Notification Center", 32f, 10f, 80f, "pt") // [MEASURED] 16–48
    val editBoxSide = tunable("T-NC.editBoxSide", "Edit: clock box side margin", "Notification Center", 20f, 0f, 60f, "pt") // [MEASURED] 20–380
    val editBoxTop = tunable("T-NC.editBoxTop", "Edit: clock box top", "Notification Center", 64f, 20f, 120f, "pt") // [MEASURED] 64–366
    val fontTile = tunable("T-NC.fontTile", "Font & Colour: font tile", "Notification Center", 72f, 40f, 100f, "pt") // [MEASURED] 79.5 s
    val fontPitch = tunable("T-NC.fontPitch", "Font & Colour: font tile pitch", "Notification Center", 96f, 60f, 130f, "pt") // [MEASURED]
    val colourDot = tunable("T-NC.colourDot", "Font & Colour: colour dot", "Notification Center", 32f, 20f, 50f, "pt") // [MEASURED]
    val colourPitch = tunable("T-NC.colourPitch", "Font & Colour: colour dot pitch", "Notification Center", 57f, 36f, 80f, "pt") // [MEASURED]
    // Font & Colour / Add Widgets: floating clear Liquid Glass panel nearly the screen's width, display-like corners
    // [MEASURED] 79.8 s full-res crop: top 453 pt, 4 pt from the sides and the bottom
    val panelInset = tunable("T-NC.panelInset", "Editor panel: inset", "Notification Center", 4f, 0f, 30f, "pt")
    val panelCorner = tunable("T-NC.panelCorner", "Editor panel: corner", "Notification Center", 48f, 10f, 70f, "pt")
    val panelWhite = tunable("T-NC.panelWhite", "Editor panel: white tint", "Notification Center", 0.16f, 0f, 0.6f) // [MEASURED visually]
    val panelBlack = tunable("T-NC.panelBlack", "Editor panel: dark tint", "Notification Center", 0.12f, 0f, 0.6f)
    // Liquid Glass clock (glass slider 0…1 between min and max) [ESTIMATED, compare 21.0 s crop]
    val clockRefractMin = tunable("T-NC.clockRefractMin", "Glass clock: refraction (× zone) at slider 0", "Notification Center", 0.3f, 0f, 3f, "×")
    val clockRefractMax = tunable("T-NC.clockRefractMax", "Glass clock: refraction (× zone) at slider 1", "Notification Center", 1.8f, 0f, 4f, "×")
    val clockMilkMin = tunable("T-NC.clockMilkMin", "Glass clock: tint when clearest", "Notification Center", 0.05f, 0f, 1f)
    val clockMilkMax = tunable("T-NC.clockMilkMax", "Glass clock: extra tint when frosted", "Notification Center", 0.45f, 0f, 1f)
    val clockFrost = tunable("T-NC.clockFrost", "Glass clock: frost (blur radius)", "Notification Center", 3f, 0f, 12f, "pt") // [MEASURED visually] 21.0 s
    val clockGlassRim = tunable("T-NC.clockGlassRim", "Glass clock: rim light", "Notification Center", 0.6f, 0f, 2f)
    val addNewBlur = tunable("T-NC.addNewBlur", "Add New: gallery blur behind", "Notification Center", 40f, 0f, 60f, "pt") // [MEASURED visually] 37.96 s
    val galleryGap = tunable("T-NC.galleryGap", "Gallery: gap between cards", "Notification Center", 24f, 0f, 60f, "pt") // [MEASURED] 342 → 366
    val widgetFromBottom = tunable("T-NC.widgetFromBottom", "Widgets at the bottom: top from the bottom", "Notification Center", 192f, 120f, 400f, "pt") // [MEASURED] recording 12-01 37.6 s: widget centre 157 pt above the bottom
    val variantLabelY = tunable("T-NC.variantY", "Editor: variant name from the bottom", "Notification Center", 80f, 30f, 160f, "pt") // [MEASURED] 794 / 874
    val variantDotsY = tunable("T-NC.variantDotsY", "Editor: variant dots from the bottom", "Notification Center", 50f, 20f, 140f, "pt") // [MEASURED] 824 / 874
    val dateBoxTop = tunable("T-NC.dateBoxTop", "Edit: date box top", "Notification Center", 66f, 30f, 120f, "pt") // [MEASURED] 20.2 s
    val dateBoxH = tunable("T-NC.dateBoxH", "Edit: date box height", "Notification Center", 30f, 16f, 50f, "pt") // [MEASURED] 66–96
    // in the edit view the date moves up into its box: cap top 87 → 74 pt (cap 74–89 in the 66–96 box); the clock stays
    // the home indicator rides at the sheet's bottom while it moves (closing 11.6 s): 144 × 5 pt, 8 pt above the edge
    val barW = tunable("T-NC.barW", "Sheet: home indicator width", "Notification Center", 144f, 40f, 240f, "pt")      // [MEASURED] 21.0 s
    val barH = tunable("T-NC.barH", "Sheet: home indicator height", "Notification Center", 5f, 1f, 12f, "pt")          // [MEASURED]
    val barBottom = tunable("T-NC.barBottom", "Sheet: home indicator above the edge", "Notification Center", 8f, 0f, 30f, "pt") // [MEASURED]
    // gallery: page dots halfway between the card's bottom and Customise (6.7 pt dots, pitch 17.7 pt, current white) and
    // a "Focus" glass capsule 86 × 30 pt centred 51 pt above the card's bottom (28.6 s) [MEASURED]
    val galleryMargin = tunable("T-NC.galleryMargin", "Gallery: room above / below the card", "Notification Center", 130f, 60f, 200f, "pt") // [MEASURED] 127 / 133 on 874
    val galleryDot = tunable("T-NC.galleryDot", "Gallery: dot size", "Notification Center", 6.7f, 2f, 14f, "pt")
    val galleryDotPitch = tunable("T-NC.galleryDotPitch", "Gallery: dot pitch", "Notification Center", 17.7f, 6f, 30f, "pt")
    val focusW = tunable("T-NC.focusW", "Gallery: Focus capsule width", "Notification Center", 86f, 40f, 160f, "pt")
    val focusH = tunable("T-NC.focusH", "Gallery: Focus capsule height", "Notification Center", 30f, 16f, 50f, "pt")
    val focusAboveCard = tunable("T-NC.focusAbove", "Gallery: Focus above the card bottom", "Notification Center", 51f, 10f, 120f, "pt")
    // edit view: a handle at the clock box's bottom-right corner makes the clock taller / shorter continuously; tracked
    // 50.5–56.7 s at 6 fps (digit edges only): height 253 → 97 … 335 pt (0.38 … 1.32 of normal), width 335 → 329 pt —
    // it narrows only ≈ 2 % at the lowest [MEASURED]
    val clockHMinScale = tunable("T-NC.clockHMin", "Clock handle: lowest height (× normal)", "Notification Center", 0.38f, 0.2f, 1f)
    val clockHMaxScale = tunable("T-NC.clockHMax", "Clock handle: highest height (× normal)", "Notification Center", 1.32f, 1f, 1.8f)
    val clockHandleNarrow = tunable("T-NC.clockNarrow", "Clock handle: width lost at the lowest", "Notification Center", 0.02f, 0f, 0.3f)
    // Compact clock (iOS 27, Font & Colour › button at the top right): time before the date in one row, as tall as the date
    val compactGap = tunable("T-NC.compactGap", "Compact clock: gap time – date", "Notification Center", 20f, 2f, 30f, "pt") // [MEASURED] filmed phone, ±3
    val editDateTop = tunable("T-NC.editDateTop", "Edit: date cap top", "Notification Center", 74f, 40f, 200f, "pt") // [MEASURED] 21.0 vs 50.0 s
    val controlDot = tunable("T-NC.controlDot", "Controls gallery: control size", "Notification Center", 60f, 40f, 80f, "pt") // [MEASURED] 161 s
    val header = tunable("T-NC.header", "Expanded stack: app name size", "Notification Center", 21f, 14f, 30f, "sp")
    // [MEASURED user's iPhone recording 12-01, 3 px/pt] list header, cards, count badge, swipe buttons
    val sectionTitle = tunable("T-NC.sectionTitle", "List: 'Notification Center' title size", "Notification Center", 26f, 14f, 32f, "sp") // ink 60 px vs 52 px at 23 sp
    val headerInset = tunable("T-NC.headerInset", "List: headers' extra inset beyond the cards", "Notification Center", 10f, 0f, 30f, "pt") // text at 25 pt
    val headerButton = tunable("T-NC.headerButton", "List: × / Show less height", "Notification Center", 33f, 20f, 44f, "pt")
    val sectionGap = tunable("T-NC.sectionGap", "List: gap below the 'Notification Center' header", "Notification Center", 9f, 0f, 40f, "pt") // centre 757 → card 835 px
    val groupGap = tunable("T-NC.groupGap", "List: gap above an expanded app's header", "Notification Center", 30f, 0f, 60f, "pt") // centres 64 pt apart
    val iconGap = tunable("T-NC-CARD.iconGap", "Card: gap icon → text", "Notification Center", 13f, 4f, 24f, "pt")
    val thumb = tunable("T-NC-CARD.thumb", "Card: thumbnail size", "Notification Center", 31f, 16f, 50f, "pt")
    val countBadge = tunable("T-NC-CARD.count", "Stack: count badge size", "Notification Center", 18f, 10f, 28f, "pt")
    val countInset = tunable("T-NC-CARD.countInset", "Stack: count badge centre inside the icon corner", "Notification Center", 5f, -6f, 12f, "pt")
    val swipeOptions = tunable("T-NC-SWIPE.options", "Swipe: Options button width", "Notification Center", 79f, 40f, 140f, "pt")
    val swipeClear = tunable("T-NC-SWIPE.clear", "Swipe: Clear button width", "Notification Center", 106f, 50f, 160f, "pt")
    val swipeGap = tunable("T-NC-SWIPE.gap", "Swipe: gap between the buttons", "Notification Center", 7f, 0f, 20f, "pt")
    val swipeCardGap = tunable("T-NC-SWIPE.cardGap", "Swipe: gap card → buttons", "Notification Center", 9f, 0f, 20f, "pt")
    val swipeLabel = tunable("T-NC-SWIPE.label", "Swipe: button label size", "Notification Center", 15f, 11f, 20f, "sp")
    val maxLines = 4
}

/**
 * Volume plugin (:plugin-vol): the bar beside the volume buttons that replaces Android's volume panel.
 * [MEASURED user's iPhone recordings 12-01 17:19 + 17:23, 3 px/pt]: first press a big glass pill, further presses a
 * thin bar; a dark crescent bulges in from the edge at the pressed button while it is held.
 */
object VolLayout {
    val thinW = tunable("T-VOL.thinW", "Volume bar: width (thin)", "Volume", 7.3f, 3f, 20f, "pt")          // [MEASURED] 22 px
    val thinLen = tunable("T-VOL.thinLen", "Volume bar: length (thin)", "Volume", 133f, 60f, 300f, "pt")   // [MEASURED] 758–1158 px
    val thinGap = tunable("T-VOL.thinGap", "Volume bar: gap to the edge (thin)", "Volume", 6f, 0f, 30f, "pt") // [MEASURED] 18 px
    val bigW = tunable("T-VOL.bigW", "Volume pill: width (big)", "Volume", 47f, 20f, 90f, "pt")              // [MEASURED] 140 px
    val bigLen = tunable("T-VOL.bigLen", "Volume pill: length (big)", "Volume", 147f, 60f, 300f, "pt")       // [MEASURED] 760–1200 px
    val bigGap = tunable("T-VOL.bigGap", "Volume pill: gap to the edge (big)", "Volume", 10f, 0f, 40f, "pt")  // [MEASURED]
    val glyph = tunable("T-VOL.glyph", "Volume pill: speaker glyph size", "Volume", 20f, 8f, 40f, "pt")      // [MEASURED] ≈ 60 px
    val label = tunable("T-VOL.label", "Volume pill: \"Volume\" label size", "Volume", 15f, 8f, 24f, "sp")  // [ESTIMATED]
    val labelGap = tunable("T-VOL.labelGap", "Volume pill: label above the pill", "Volume", 8f, 0f, 30f, "pt") // [ESTIMATED]
    val dim = tunable("T-VOL.dim", "Volume pill: dimming behind while touched", "Volume", 0.25f, 0f, 0.8f)   // [ESTIMATED]
    val track = tunable("T-VOL.track", "Volume bar: dark glass opacity", "Volume", 0.45f, 0f, 1f)            // [ESTIMATED]
    val crescentDepth = tunable("T-VOL.crescent", "Button crescent: depth", "Volume", 5f, 0f, 15f, "pt")      // [MEASURED] 14–15 px
    val crescentLen = tunable("T-VOL.crescentLen", "Button crescent: length", "Volume", 100f, 20f, 200f, "pt") // [MEASURED] ≈ 300 px at full depth
    val crescentPush = tunable("T-VOL.push", "Button crescent: pushes the bar in by", "Volume", 6.3f, 0f, 20f, "pt") // [MEASURED] 18→37 px
    val pressShift = tunable("T-VOL.pressShift", "Button crescent: moves the bar away from the pressed button", "Volume", 4f, 0f, 15f, "pt") // [MEASURED] +9 px (up), −16 px (down)
    val pushBig = tunable("T-VOL.pushBig", "Button crescent: pushes the big pill in by", "Volume", 3f, 0f, 20f, "pt") // [MEASURED] 31→40 px, 2.0–2.1 s
    /** Where the buttons' centres sit relative to the thin bar's centre, × its length (loud end negative). */
    val upAt = tunable("T-VOL.upAt", "Button crescent: louder button at (× bar)", "Volume", -0.32f, -1f, 1f) // [MEASURED]
    val downAt = tunable("T-VOL.downAt", "Button crescent: quieter button at (× bar)", "Volume", 0.25f, -1f, 1f) // [ESTIMATED]
    val keyStretch = tunable("T-VOL.keyStretch", "At the end: held button stretches the bar by", "Volume", 24f, 0f, 60f, "pt") // [MEASURED] 758→672 px
    val keyStretchW = tunable("T-VOL.keyStretchW", "At the end: bar width when fully stretched", "Volume", 4f, 1f, 20f, "pt") // [MEASURED] 12 px
    val dragStretch = tunable("T-VOL.dragStretch", "Dragged past the end: stretch at most", "Volume", 16f, 0f, 60f, "pt") // [ESTIMATED] 19.4 s
    val touchSlop = tunable("T-VOL.touch", "Volume bar: extra touch room around it", "Volume", 16f, 0f, 40f, "pt")
    /** Thin bar's centre along its edge when nothing is set and the device is unknown (0 = top / left). */
    val defaultAlong = tunable("T-VOL.along", "Volume bar: default position along the edge", "Volume", 0.365f, 0f, 1f) // [MEASURED] iPhone 319 / 874 pt
}

/**
 * T-ISLAND — Dynamic Island. Compact / minimal / expanded sizes [SOURCED] Apple's design guidelines for Live Activities
 * (393 × 852 pt screens, fetched 2026-12-23); the rest [ESTIMATED] until compared with a recording.
 */
/** "Search or Ask" (RESEARCH "Search or Ask"), measured on a filmed phone, ±3 pt. */
object AskLayout {
    const val TOP = 11f            // like the island
    const val SIDE = 8f
    const val FIELD_H = 97f        // the upper part stays free for the camera
    const val FIELD_TEXT_Y = 55f   // centre of the text row from the top of the field
    const val FIELD_CORNER = 44f
    const val FIELD_INSET = 34f
    const val FIELD_TEXT_SP = 20f
    const val MIC = 22f
    const val MIC_GAP = 12f        // [ESTIMATED] between the typed text and the mic
    const val FROM_W = 126f        // it grows out of the island's size
    const val FROM_H = 37f
    const val GAP = 15f
    const val CARD_PAD = 24f       // above and below a row of suggestions
    const val CARD_ROW_GAP = 14f
    const val CARD_CORNER = 32f
    const val SWIPE_CLOSE = 48f
    const val DARK = 0.55f         // [ESTIMATED] how dark the glass is
    const val BLUR = 8f            // [ESTIMATED]
    const val RESULTS_DIM = 0.82f  // [ESTIMATED] behind the results while typing
    /** The top-edge pull opens it when it starts within this share of the width around the middle. */
    const val ZONE_SHARE = 0.34f
    // The on-phone assistant's answers [ESTIMATED]
    const val ANSWER_SP = 17f
    const val QUESTION_SP = 14f
    const val ANSWER_PAD = 20f
    const val ANSWER_GAP = 12f
    const val CHIP_H = 40f
    const val CHIP_PAD = 18f
    const val ANSWER_ROOM = 24f   // kept free under the answers, above the keyboard
}

/** The app switcher (ui/home/AppSwitcherView). All [ESTIMATED]: Apple publishes no dimensions. */
object SwitcherLayout {
    const val CARD_SCALE = 0.68f   // of the screen, both ways
    const val GAP = 16f            // dp between cards
    const val CORNER = 28f
    const val HEADER = 32f         // icon and name above a card
    const val ICON = 24f
    const val BIG_ICON = 72f       // card without a picture
    const val BLUR = 30f
    const val DIM = 0.35f
    const val FROM_SCALE = 1.12f   // cards start this large and settle
    const val QUIT_AT = 0.25f      // of the card's height, dragged up
    const val QUIT_FLING = 800f    // dp/s upwards
    const val SWIPE_FROM = 0.75f   // the home gesture starts below this part of the screen
}

object IslandLayout {
    // Banner arriving (RESEARCH "Banner arrival", M-BANNER.appear): size it starts at, point it grows from, blur it sharpens from
    const val BANNER_FROM = 0.2f       // [MEASURED]
    const val BANNER_PIVOT_X = 0.09f   // [MEASURED] share of the width; vertically it grows from the middle
    const val BANNER_BLUR = 12f        // [ESTIMATED]

    val top = tunable("T-ISLAND.top", "Island: top (no camera in the middle)", "Dynamic Island", 11f, 0f, 40f, "pt")
    val height = tunable("T-ISLAND.h", "Island: height", "Dynamic Island", 36.67f, 24f, 60f, "pt")           // [SOURCED]
    val idle = tunable("T-ISLAND.idle", "Island: width without activity", "Dynamic Island", 126f, 30f, 200f, "pt")
    val side = tunable("T-ISLAND.side", "Island: leading / trailing width", "Dynamic Island", 52.33f, 20f, 90f, "pt") // [SOURCED]
    val sideByChip = tunable("T-ISLAND.chip", "Island: leading / trailing width beside Android's timer chip", "Dynamic Island", 46f, 20f, 90f, "pt") // [MEASURED] 4 dp overlap on a Pixel 9 Pro
    val halfInset = tunable("T-ISLAND.inset", "Island: content inset at both ends", "Dynamic Island", 8f, 0f, 24f, "pt")
    val expandedSide = tunable("T-ISLAND.margin", "Island expanded: side margin", "Dynamic Island", 11f, 0f, 40f, "pt") // [DERIVED] (393 − 371) / 2
    val expandedCorner = tunable("T-ISLAND.corner", "Island expanded: corner", "Dynamic Island", 44f, 10f, 60f, "pt")
    val expandedMin = tunable("T-ISLAND.minH", "Island expanded: least height", "Dynamic Island", 84f, 60f, 160f, "pt") // [SOURCED]
    val gap = tunable("T-ISLAND.gap", "Island: gap to the second activity", "Dynamic Island", 6f, 0f, 20f, "pt")
    val noticeSide = tunable("T-ISLAND.notice", "Island: leading / trailing width of a system message", "Dynamic Island", 72f, 40f, 110f, "pt") // [ESTIMATED]
    const val FIT_MIN = 56f            // narrowest middle part when it fits around the camera
    const val FIT_MARGIN = 10f         // black left and right of the camera then
    const val MAX_W = 408f             // [SOURCED] widest expanded presentation
    const val WINDOW_H = 260f          // room for the expanded island + its overshoot
    const val PAD = 18f                // expanded: content inset
    const val ART = 60f                // expanded: artwork / picture
    const val COMPACT_ART = 24f
    const val ROUND = 48f              // call / timer: round buttons and the caller's picture
    /** Thin light line around the pill in dark mode ([SOURCED] HIG: "a key line appears around the Dynamic Island"). */
    const val KEY_LINE = 0.75f
    const val CHANGE_BLUR = 6f         // [ESTIMATED] blur of text while it changes
    const val KEY_ALPHA = 0.22f
    const val BUTTON = 48f
    // banners: the notification card's metrics (T-NC) in a window of their own
    const val BANNER_TOP = 8f
    const val BANNER_WINDOW_H = 220f
}

/**
 * Plugin extras (T-TIP): the small "+ Shizuku" / "+ Root" chips on a plugin's card and the milky Liquid Glass tip
 * bubble that explains them. [DERIVED] from the settings rows (13 pt secondary text) and the context menu's glass.
 */
object PluginTipLayout {
    const val chipH = 22f          // chip height, pt
    const val chipPadX = 8f        // inner horizontal padding, pt
    const val chipGap = 6f         // between chips, pt
    const val chipGlyph = 12f      // check / plus circle, pt
    const val chipText = 12f       // sp
    const val bubbleMaxW = 300f    // pt
    const val bubbleMargin = 16f   // distance to the screen edges, pt
    const val bubbleCorner = 30f   // pt (round like the original's popovers)
    const val bubblePad = 16f      // pt
    const val arrowW = 18f         // tail base, pt
    const val arrowH = 9f          // tail height, pt
    const val gap = 4f             // tail tip ↔ chip, pt
    const val milk = 0.55f         // white veil inside the glass (milky, text stays readable)
    const val glassWhite = 0.45f   // the glass's own white tint (on top of its blur)
    const val glassBlur = 28f      // dp, stronger than the dock's so the backdrop turns milky
    const val tailAlpha = 0.94f    // the tail is a plain milky fill under the glass edge
    const val tailEdge = 0.10f     // hairline on the tail so it shows on white cards
    const val title = 15f          // sp
    const val body = 14f           // sp
}

/** StandBy (T-STANDBY): a screen saver with pages side by side, each with faces above one another [ESTIMATED]. */
object StandByLayout {
    const val nightFrom = 22            // hour from which everything turns red
    const val nightTo = 6
    val nightInk = Color(0xFFFF3B30)
    const val clockShareWide = 0.22f    // clock size ÷ screen width
    const val clockShareTall = 0.28f
    const val thinShare = 1.15f         // the thin face is a little larger
    const val dialShare = 0.8f          // analogue dial ÷ shorter screen side
    const val lineSize = 20f            // date line, sp
    const val lineAlpha = 0.75f
    const val widgetShare = 0.42f       // one widget ÷ longer screen side
    const val widgetMax = 0.78f         // … but never more than this of the shorter side
    const val widgetGap = 24f           // pt
    const val dot = 6f
    const val dotGap = 8f
    const val dotBottom = 14f
    const val dotIdleAlpha = 0.35f
    const val recentPhotos = 30
}

/** The Music widget (T-WIDGET-MUSIC) [ESTIMATED]. */
object MusicWidgetLayout {
    val background = Color(0xFF1C1C1E)
    val artEmpty = Color(0xFF3A3A3C)
    const val pad = 16f
    const val artSmall = 64f
    const val artWide = 112f
    const val artCorner = 8f
    const val titleSize = 15f           // sp
    const val artistSize = 13f          // sp
    const val artistAlpha = 0.6f
    const val button = 36f
    const val glyph = 22f
    const val refreshMs = 1000L
}

/** The Shortcuts widget, all [ESTIMATED]. */
object ShortcutsWidgetLayout {
    val background = Color(0xFF1C1C1E)
    val tiles = listOf(Color(0xFFFF6B6B) to Color(0xFFE5484D), Color(0xFF5AA9FF) to Color(0xFF2F7CF6), Color(0xFF4CD4A8) to Color(0xFF1FA67A),
        Color(0xFFFFB340) to Color(0xFFF08A00), Color(0xFFB98CFF) to Color(0xFF8A55E6), Color(0xFFFF85B8) to Color(0xFFE2508C))
    val glassTile = Color.White.copy(alpha = 0.16f)   // tiles in the Clear and Tinted icon styles
    const val pad = 11f
    const val gap = 8f
    const val corner = 16f
    const val tilePad = 8f
    const val icon = 24f
    const val textSize = 12f            // sp
    const val minTextSize = 8f
    const val hintAlpha = 0.65f
    const val refreshMs = 60_000L
    const val usageWindowMs = 7L * 24 * 60 * 60 * 1000
}

/** The Notes widget and its sheet, all [ESTIMATED]. */
object NotesLayout {
    val background = Color(0xFF1C1C1E)
    val accent = Color(0xFFFFD60A)
    val grey = Color(0xFF8E8E93)
    const val pad = 16f
    const val padV = 14f
    const val gap = 5f
    const val head = 15f            // sp, like the other text sizes
    const val title = 14f
    const val body = 13f
    const val listWide = 4
    const val listLarge = 6
    const val sheetW = 380f
    const val sheetH = 460f
    const val sheetCorner = 38f
    const val sheetTitle = 28f
    const val link = 16f
    const val field = 17f
}

/** Depth Effect with tilt: the subject moves a little against its background, all [ESTIMATED]. */
object SpatialLayout {
    /** Slightly larger than the photo, so that the shifted subject still covers its own place in it. */
    const val scale = 1.03f
    const val shift = 3f
}

/** The Stocks widget, all [ESTIMATED]. */
object StocksWidgetLayout {
    val background = Color(0xFF1C1C1E)
    val grey = Color(0xFF8E8E93)
    val up = Color(0xFF30D158)
    val down = Color(0xFFFF453A)
    const val pad = 14f
    const val gap = 6f
    const val symbol = 17f          // sp, like the other text sizes
    const val price = 20f
    const val body = 14f
    const val small = 12f
    const val sparkH = 24f
    const val line = 1.5f
    const val fill = 0.35f          // alpha under the curve of the small widget
    const val pillCorner = 4f
    const val listWide = 3
    const val listLarge = 6
    const val checkMs = 60_000L     // how often the repository is asked whether its quotes are too old
}

/** The News widget, all [ESTIMATED]. */
object NewsWidgetLayout {
    val background = Color(0xFF1C1C1E)
    val accent = Color(0xFFFF375F)
    val grey = Color(0xFF8E8E93)
    const val pad = 15f
    const val padV = 13f
    const val gap = 6f
    const val head = 14f            // sp, like the other text sizes
    const val title = 13f
    const val source = 11f
    const val linesSmall = 5
    const val listWide = 2
    const val listLarge = 5
    const val checkMs = 5 * 60_000L
}

/** The Contacts widget, all [ESTIMATED]. */
object ContactsWidgetLayout {
    val background = Color(0xFF1C1C1E)
    val grey = Color(0xFF8E8E93)
    val monogramTop = Color(0xFFA5ABB8)
    val monogramBottom = Color(0xFF858994)
    const val pad = 14f
    const val gap = 10f
    const val nameGap = 6f
    const val initials = 20f        // sp, like the other text sizes
    const val name = 12f
    const val hint = 13f
    const val columns = 4
    const val rowsLarge = 3
    const val refreshMs = 60_000L
}
