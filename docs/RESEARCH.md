# RESEARCH.md — iOS 27 home screen → Android (Compose)

As of: 2026-10-06 · Phase 0 (rev. 2: with measurements from the user's screenshots + screen recording), extended since

**Legend**
- **[MEASURED]** — pixel-exact from the native iPhone references in `docs/reference/iphone/` (iOS 27, 1206 × 2622 px @3x = 402 × 874 pt); animations by frame tracking from `recording1.mp4` (60 fps) + spring fit
- **[SOURCED]** — directly from Apple docs/WWDC or a clearly citable source
- **[DERIVED]** — calculated from sourced/measured values (calculation given)
- **[ESTIMATED]** — reasoned assumption → "please check on the iPhone"

Every number that ends up in `Motion.kt`/`DesignTokens.kt` has an ID (`M-…`, `T-…`) that the code refers to. All lengths in **pt = dp**.

### Reference material (from the user, 2026-10-05)
| File | Content |
|---|---|
| IMG_3123 | Home screen page 1 (2 small widgets, 14 icons, "Search" pill, dock) — light grey wallpaper |
| IMG_3124 | Edit mode (minus badges, buttons at the top, page dots in the pill) |
| IMG_3125 | Edit mode + long-press menu (Add Widget / Customise / Edit Wallpaper / Edit Pages) |
| IMG_3126 | Widget gallery (sheet) |
| IMG_3127 | "Customise" panel (Default / Dark / Clear / Tinted) |
| IMG_3128 | Wallpaper editor |
| IMG_3129 | Edit pages |
| IMG_3130 | Open folder "Utilities" |
| IMG_3131 | Search (swipe down) with keyboard |
| IMG_3132 | Today view (left of page 1) |
| recording1.mp4 | 26.5 s: paging, Today view, search ×2, folder close/open/close, edit mode + menu, opening an app (Photos), Control Centre |

Measurement scripts: see `tools/measure/`.

---

## 1. What's new in iOS 27 (relevant to the home screen)

| Topic | Finding | Status | Source |
|---|---|---|---|
| Release | announced 8 June 2026, released 14 Sept 2026 | [SOURCED] | [Macworld](https://www.macworld.com/article/2986799/ios-27-new-iphone-features-release-date-beta-compatiblity-apple-intelligence-siri.html) |
| Liquid Glass | diffuses the background more, **darker rim**, **brighter specular edges** | [SOURCED] + [MEASURED]: pill & dock have a light rim at the top/bottom and a dark edge left/right | [MacRumors](https://www.macrumors.com/2026/06/10/how-liquid-glass-is-changing-in-ios-27/) |
| Glass slider | Settings › Appearance › Liquid Glass: "Clearer ↔ More Tinted" | [SOURCED] | [Six Colors](https://sixcolors.com/post/2026/09/ios-27-review-little-things-mean-a-lot/) |
| Glass slider measurement | User's iPhone 10-14, dock/search field at clear/middle/tinted: blur σ ≈ 0.4 / 1.3 / ≥ 4 pt (tinted completely smooth, refraction invisible), dock colour almost unchanged; tinted without refraction (App Library field: edge only softened) and a neutral grey veil (dock 204→196, search field 44→54, blue 252→224 → grey ≈ 140, ≈ 15 %). Implemented: glass/GlassClarity, T-GLASS.frostMid/frostTinted/tintedVeil/tintedGrey | [MEASURED] | User screenshots |
| App icons | several glass layers, sharper; **tilt sparkle removed**; light rim at the top | [SOURCED] + [MEASURED] rim | [Design Compass](https://designcompass.org/en/2026/09/16/ios-27-liquid-glass-icons/) |
| Icon styles | Default / Dark / Clear / Tinted ("Customise" panel, IMG_3127) | [SOURCED] + screenshot | Design Compass |
| Widgets | new: full-screen widget (XL) | [SOURCED] | [TechCrunch](https://techcrunch.com/2026/06/09/ios-27-features-we-didnt-see-on-stage/) |
| Extra-large widget (4 × 6) | fills a whole Home Screen page, also in the Today view and in Smart Stacks; own size in the size bar and at the end of the resize handle. Offered by Calendar, Photos, Weather, Reminders, Music, News, Notes, Stocks, TV, Home, Shortcuts — not by Clock or Batteries. Foldable simulator: 334 × 550 pt on both displays | [SOURCED] | [MacRumors](https://www.macrumors.com/2026/09/23/50-new-things-iphone-can-do-ios-27/), [app list](https://appdook.com/news/ios-27-extra-large-widgets-iphone-home-screen-apps), [size](https://github.com/ricsantos/ios-widget-sizes) |
| Compact lock-screen clock | Font & Colour › button with two bars at the top right: the time shrinks to the date's height and sits beside it in one row; per lock screen; tapping again brings the full clock back with its font / weight / glass. While compact the panel only offers the colours | [SOURCED] | [MacRumors](https://www.macrumors.com/how-to/ios-use-compact-lock-screen-clock/), [Calpaper](https://calpaper.app/guides/compact-clock-iphone-lock-screen/) |
| Search | swipe down → search with "Siri Suggestions" at the top, search field above the keyboard at the bottom (IMG_3131) | [SOURCED] + screenshot | [Macworld](https://www.macworld.com/article/3236198/ios-27-is-driving-my-fingers-insane.html) |
| Edit menu | Add Widget / Customise / Edit Wallpaper / Edit Pages — **no undo/redo** in the shipped version | [MEASURED] IMG_3125 | — |

Basic structure (4×6, dock of 4, pages, folders, App Library) unchanged. We do **not** build tilt parallax.

---

## 2. Dimensions & shapes — all [MEASURED] from IMG_3123/3124/3130 unless marked otherwise

### 2.1 Device & units
- Reference device: **402 × 874 pt @3x** (iPhone 17 Pro or 16 Pro — same dimensions). Display corner radius 62 pt ([ScreenCorners](https://github.com/kylebshr/ScreenCorners)) [SOURCED].
- 1 pt = 1 dp (error ~2 %) [DERIVED]. Original emulator AVD: **1206 × 2622 px @ 480 dpi = 402 × 874 dp** → screenshots comparable pixel for pixel. (The project now uses the Duo-resolution foldable AVD, see CLAUDE.md.)

### 2.2 Home screen grid

| ID | Value | Pixels (@3x) |
|---|---|---|
| T-ICON | **64 pt** icon (not 60!) | 192 px |
| T-ICON-R | corner radius **16.33 pt** (25.5 % of the edge), *continuous corner* — fit error 0.37 px; a circular arc fits worse (0.64 px). → iOS 27 is rounder than the old 22.5 % | 49 px |
| T-GRID-SIDE | side margin to the icon edge **30 pt** (left = right) | 90 px |
| T-GRID-COLPITCH | column pitch centre to centre **92.67 pt** (gap between icons 28.67 pt) | 278 px |
| T-GRID-TOP | top of row 1 **90 pt** | 270 px |
| T-GRID-ROWPITCH | row pitch **100.33 pt** | 301 px |
| T-GRID-COLS/ROWS | 4 × 6 | — |
| T-LABEL-CAP | label cap height ≈ **9 pt**, cap top 8 pt below the icon, baseline at icon top + **80.33 pt** | 27 px / 24 px / 241 px |
| T-LABEL-W | reference width "FaceTime" = **53 pt** → choose the Inter font size so that width & cap height match (≈ 12–12.5 sp) | 159 px |
| T-LABEL-COLOR | on a light wallpaper **dark, warm tinted** ≈ `#493A36` (iOS tints labels to match the wallpaper) | — |
| T-WIDGET-S | small widget **164.33 × 164.33 pt**, r = **27.75 pt** continuous (fit 0.37 px); vertically exactly 2 rows (icon top row 1 to icon bottom row 2), horizontally **4 pt** wider than the icons on each side; x = 26 / 211.33 pt | 493 px |
| T-WIDGET-LABEL | widget label cap top 8.67 pt below the widget | 26 px |
| T-WIDGET-GRID | S 2×2, M 4×2, L 4×4, XL 4×6 (full screen, iOS 27); height = small + (rows − 2) × row pitch → XL 565 pt, foldable 556 pt (simulator 550) | [SOURCED] layout gist / TechCrunch, height [DERIVED] |
| T-WIDGET-XL | an XL widget keeps its page to itself: what was there moves to the next page if it fits, otherwise onto an own page right behind | [ESTIMATED] |

**Layout formula:** `iconX(col) = 30 + col·92.67`, `iconY(row) = 90 + row·100.33` (pt). Row 6 ends at 655.67 pt + label.

### 2.3 Search pill & page dots

| ID | Value |
|---|---|
| T-PILL | capsule **78.67 × 30 pt**, horizontally centred, top **703.67 pt** (pill → dock gap 20 pt) |
| T-PILL-RIM | light rim at the top/bottom (1–2 px, almost white), dark 1-px edge left/right |
| T-PILL-CONTENT | magnifier (≈ 9.3 pt wide) + "Search", colour ≈ `#6B605D` |
| T-DOTS | in the same pill: dot Ø **6.33 pt**, pitch centre to centre **14 pt**; active white 100 %, inactive white ≈ 45 % |

### 2.4 Dock

| ID | Value |
|---|---|
| T-DOCK-INSET | **16.67 pt** left/right, **17 pt** bottom |
| T-DOCK | glass plate **368.67 × 103.33 pt**, top 753.67 pt |
| T-DOCK-R | corner radius **38.33 pt** (fit 0.5 px). *Not* concentric with the display (that would be 45.3 pt) — refutes the phase-0 estimate |
| T-DOCK-ICONS | 4 × 64 pt, vertically centred (19.67 pt top/bottom), 20 pt inner margin left/right, pitch centre to centre **88.22 pt** (x = 36.67 / 125 / 213.33 / 301.33 pt) |
| T-DOCK-RIM | like the pill: light rim top/bottom, dark edge at the sides; fill slightly darker than the wallpaper (≈ −8 % luminance) |

### 2.5 Folder (open)

| ID | Value |
|---|---|
| T-FOLDER-PANEL | **306.33 × 352.67 pt**, r = **38.5 pt** continuous (fit 0.7 px), **exactly centred on screen** |
| T-FOLDER-GRID | 3 columns, icons 64 pt; column pitch **92.67 pt** (= home screen), row pitch **104.33 pt**; inner margin left 29 pt, top 28.67 pt |
| T-FOLDER-TITLE | "Utilities", bold, ≈ 34 pt (large-title size), white, left-aligned above the panel (≈ 73 pt from the left), [ESTIMATED] size ±2 pt |
| T-FOLDER-BG | home screen behind strongly blurred (icons only colour blobs), slightly darkened |

### 2.6 Edit mode

| ID | Value |
|---|---|
| T-BADGE | minus badge Ø **26 pt**, light grey glass circle, black bar **12 × 2 pt**; centre at icon top-left corner + (2.3 / 3.2) pt |
| T-EDIT-BTN | two glass capsules at the top **66.67 × 27.33 pt**, y = 19 pt, 35.67 pt from the edge; left brush (Customise), right checkmark (Done). Status bar is hidden. Touch zone [ESTIMATED] ≥ 48 pt tall up to the screen top (capsule alone was missed by fingers on the Mi 11 Lite); over a punch-hole camera the capsule moves beside it with a 6 pt gap |
| T-EDIT-PILL | pill shows page dots instead of "Search" |
| T-WIDGET-RESIZE | widgets get a resize handle at the bottom right (circular arc) |

### 2.7 Squircle shape [SOURCED]
"Continuous corner" rectangle made of Bézier curves; the corner starts 1.52866 × r from the edge ([Liam Rosenfeld](https://liamrosenfeld.com/posts/apple_icon_quest/)). Our measurements (icons, widgets, folders) fit this shape much better than circular arcs → `ContinuousRoundedShape(r)` for everything.

### 2.8 Liquid Glass material
Building blocks (AGSL): blur + saturation, edge refraction, light rim top/bottom, dark side edge, tint ("Clear ↔ Tinted"). Rim/edge behaviour [MEASURED] qualitatively; blur radius & refraction strength [ESTIMATED] → debug panel. Reference: [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass).

---

## 3. Springs: Apple → Compose

### 3.1 Apple parameters [SOURCED]
- `Spring(duration: 0.5, bounce: 0.0)` = default; duration = response.
- `.smooth` bounce 0 · `.snappy` 0.15 · `.bouncy` 0.3 (each 0.5 s); `.spring(response: 0.5, dampingFraction: 0.825)`; `.interactiveSpring(0.15, 0.86, blend 0.25)`; `CASpringAnimation` mass 1 / stiffness 100 / damping 10.
- Retargeting keeps the current velocity.
Sources: [Apple – Spring](https://developer.apple.com/documentation/swiftui/spring), [snappy](https://developer.apple.com/documentation/swiftui/animation/snappy(duration:extrabounce:)), [bouncy](https://developer.apple.com/documentation/swiftui/animation/bouncy(duration:extrabounce:)), [spring(response:…)](https://developer.apple.com/documentation/swiftui/animation/spring(response:dampingfraction:blendduration:)), [interactiveSpring](https://developer.apple.com/documentation/swiftui/animation/interactivespring(response:dampingfraction:blendduration:)), [WWDC23](https://developer.apple.com/videos/play/wwdc2023/10158/), [WWDC18](https://developer.apple.com/videos/play/wwdc2018/803/)

### 3.2 Conversion [DERIVED]
```
ω₀ = 2π / response
stiffness    = ω₀² = (2π / response)²          (m = 1, as in Compose)
dampingRatio = dampingFraction ;  from bounce: ζ = 1 − bounce (≥0) or 1/(1+bounce) (<0)
Compose: spring(dampingRatio = ζ, stiffness = (2π/response)²)
```
| response (s) | 0.15 | 0.2 | 0.25 | 0.3 | 0.34 | 0.36 | 0.4 | 0.45 | 0.5 |
|---|---|---|---|---|---|---|---|---|---|
| stiffness | 1754.6 | 987.0 | 631.7 | 438.6 | 341.5 | 304.6 | 246.7 | 195.0 | 157.9 |

Compose `Animatable.animateTo()` starts with `initialVelocity = velocity` → retargeting without a jump. Gesture velocity (VelocityTracker, px/s) goes in 1:1 as `initialVelocity`.

**Fit method for [MEASURED] springs:** position per frame via template matching/cross-correlation, then a least-squares fit of the damped-oscillator solution (free parameters ω₀, ζ, v₀) from the first frame after release. The RMS error is given with each.

### 3.3 Springs & timings per interaction

| ID | Interaction | Value | Status |
|---|---|---|---|
| **M-PAGE** | page snaps after a swipe | **response 0.36 s, ζ 0.90** (4 swipes: 0.32–0.38 s / 0.89–0.92; RMS 0.4–3 pt); flick velocity at release ≈ 2000 pt/s | [MEASURED] |
| M-PAGE-DRAG | finger phase | content follows 1:1 | [MEASURED] |
| M-RUBBER | rubber band at the edge | `(x·d·0.55)/(d + 0.55·x)` | [SOURCED] UIScrollView |
| M-PAGE-THRESH | page-change threshold | > ~300 pt/s or > 50 % offset | [ESTIMATED] |
| **M-PILL** | "Search" pill ↔ dots | at the start of a swipe, crossfade to dots in ≈ 0.15 s; after snapping the dots stay ≈ **0.5 s**, then ≈ 0.15 s back to "Search" | [MEASURED] |
| **M-PRESS** | tapping an icon | touch down: **immediately** (≤ 1 frame) to **57 % brightness** (≙ black overlay α 0.43), **no scaling**; on release back immediately (+ app launch) | [MEASURED] |
| M-PRESS-CANCEL | dragging the finger away without launching | soft fade back? | [ESTIMATED] → check |
| **M-FOLDER** | opening **and** closing a folder | **response 0.34 s, ζ 1.0** (critical, no overshoot; open/close symmetric, RMS < 1 pt). Panel scales from the icon rectangle (scale 64/306.33 = 0.209, centre = folder icon) to the screen centre | [MEASURED] |
| M-MERGE | holding an icon over an app/folder → folder intent | reacts as soon as the icon **comes to rest** over the target (hint ≈ 20 ms after stopping); glass grows to **1.22×** (edges 93→72 / 187→162 px) in ≈ 0.1 s without overshoot (spring ≈ 0.11 s, ζ 1); folder name fades out; triggered at ≈ 26 pt distance between centres | [MEASURED] user's iPhone 10-14, 10.6 s |
| M-MERGE-DROP | releasing over the folder | icon shrinks to mini size and flies into the free mini slot: **response 0.46 s, ζ 1.0** (RMS 1.2 %); folder glass back in ≈ 0.1 s | [MEASURED] 11.40–11.78 s |
| M-FOLDER-PAGE | paging in an open folder | page = panel width, icons clipped at the panel edge, follows the finger, snaps with **M-PAGE** (RMS 1.1 px); editing adds an empty page | [MEASURED] 16.5–18.9 s |
| M-FOLDER-OUT | dragging an app out of an open folder | folder stays open, app hangs on the finger; it closes only **≈ 0.15 s** after the app's centre has left the panel (normal M-FOLDER close) | [MEASURED] 23.27 → 23.42 s |
| M-EDGE | holding an icon at the page edge | immediate ≈ 5 pt nudge, then the page creeps evenly to ≈ 40 pt; after **≈ 0.85 s** haptic + page change (M-PAGE) | [MEASURED] 26.8–27.9 s |
| M-BADGE-DRAG | minus badge when picking up/dropping | pick up: the original at its spot fades out as a ghost, its badge shrinks away in ≈ 0.1 s; drop: the badge grows from its centre as soon as the icon has landed, ≈ 0.1 s without overshoot | [MEASURED] 43.32–43.42 / 44.89–44.99 s |
| T-MERGE.dark | folder hint darkens the folder glass | glass inside 75 → 53 with surroundings at 96 ≈ +30 % black; the folder glass itself grows (no extra light glass patch) | [MEASURED] 10.4 / 10.8 s |
| T-WIDGET-ROWS | widget grid | 2-row widgets only in row pairs (rows 1, 3, 5) — never a single row of apps above a widget; "Widgets in Any Row" under 🍎 Quirks | [SOURCED by user] |
| **M-JIGGLE** | jiggle | **rotation ±1.70°, period 0.256 s**; offset **x ±0.39 pt @ 0.268 s**, **y ±0.39 pt @ 0.284 s** (three slightly different periods → organic); all sine; **random phase per icon**; starts immediately at full amplitude (no fade-in). Applies to grid, dock and widgets | [MEASURED] (4 icons, RMS 0.05° / 0.01 pt) |
| M-EDIT-ENTER | badges/buttons/dots on entering | appear within ~0.1 s; fine curve not measured yet | [ESTIMATED] |
| M-SEARCH-PULL | swipe down (rev. 3, both searches in the recording frame by frame) | blur grows with the finger and is full after ≈ ¼ of the way (icons stay recognisable as colour shapes → radius ≈ 12 pt); home screen moves along (≈ 66 pt at release, open ≈ 90 pt), shrinks (0.94 → 0.89) and darkens (−37 % → −58 %) | [MEASURED] |
| M-SEARCH-BLOCK | "Siri Suggestions" + card | fade in from ≈ ⅓ of the way, come from above (≈ −40 pt) and follow the finger **beyond** the resting position (+80…88 pt); after release spring back **response 0.46 s, ζ 0.81** (RMS 0.3 pt) | [MEASURED] |
| M-SEARCH-KB | keyboard + search field | keyboard starts **already while dragging** (≈ 75 % of the way), spring 0.44 s / 0.85 = same system spring as the block; search field rides on the keyboard. On Android the system drives the IME animation → field attached to `WindowInsets.ime` | [MEASURED] |
| M-SCROLL | App Library scrolling | UIScrollView 0.998/ms → Compose `exponentialDecay(frictionMultiplier = 0.4767)`; spring back [ESTIMATED] | [SOURCED]/[DERIVED] |
| T-LIB | App Library layout (recording2, at rest 9.9 s) | field 26/90, 350×47.33, font 17; tiles 165.33 □, side 25.67, gap 20, rows 200.67, top 168.67; inner padding 12.67, large icons 64 (gap 12), mini 25.67 (gap 6); label baseline +16.67 below the tile | [MEASURED] |
| T-LIB-LIST | A–Z list (12.4 s) | field right 302.33, "Cancel" x 323 (17 pt); header baseline 182, rows 72 pt from 189.67, icon 48 at x 26.33, name x 91 (17 pt white), hairline to 371; index x 394.33, 183–550, 27 characters | [MEASURED] |
| T-LIB-CAT | category expanded (18.2 s) | no panel; title bold 34.5 at x 30, baseline 325.67; grid = home screen grid (x 30, 92.67/100.33), top 371 | [MEASURED] |
| M-LIB-LIST | pull down → list (10.1–11.9 / 12.97–13.55 s) | immediately while dragging: tiles blurred in 0.12 s, list from 0.3 s (0.45 s), darkening 0.75 s (brightness 171 → 113); list follows the finger 1:1, field ⅓; release: spring 0.5/1.0, keyboard up; "Cancel": list gone in 0.17 s, tiles sharp from 0.19 s (0.38 s) | [MEASURED] |
| M-LIB-CAT | category open/close (17.50–18.10 / 18.60–18.81 s) | title + grid zoom as a group out of the mini cluster: spring 0.54/0.9 (rms 0.005); the 4 cluster icons fly individually out of their mini slots; App Library shrinks around (centre, 0.48 H) to 0.88 and is gone at progress ≈ 0.55; closing ≈ 0.32/1.0 | [MEASURED] |
| M-SEARCH-MORPH | "Search" pill → search field (recording5) | the pill stays **sharp** while dragging (not in the blurred layer), moves along with ≈ ¼ of h (23 pt at h = 94). At h ≈ **94 pt** (still while dragging) it expands symmetrically in ≈ 0.3 s to **full field width (≈ 386 pt) × 47 pt** (earlier 338 pt = mis-measurement of an intermediate state); field = clear glass, magnifier + placeholder on the left, microphone on the right; stays at its height until the keyboard reaches it, then rides along and docks at full width. Back below ≈ 62 pt. On iOS the keyboard already peeks out during the morph (Android: not controllable). The field sits directly above the keyboard: `windowSoftInputMode=adjustResize` (+ edge-to-edge) delivers the IME insets frame by frame (with adjustNothing they came as a jump); insets are read in the layout phase → no frame delay. Measured: gap constant at 9–10 pt during the whole keyboard animation | [MEASURED] |
| M-FOLDER-HANDOFF | folder: transition icon ↔ panel | an emulator recording showed a lingering leftover panel (0.25 s) + a hard-vanishing icon → crossfade in the smallest phase (up to progress 0.12) + fine end threshold; closing since 10-15: no crossfade, glass and icons morph fully into the folder icon | [DERIVED] |
| M-CTXMENU | long press on an icon → context menu (recording4) | touch down: immediately 57 % dark; from +0.20 s the icon slowly grows 1.0 → 1.23 (until +0.73 s), from +0.47 s the darkening fades out (until +0.67 s, icon then ~6 % brighter); at **+0.82 s** the menu opens: icon in ~0.08 s to 1.15 and 10 pt up, background in ~0.15 s to −50 %; menu grows out of the icon. Closing ~0.2 s. Entries (Phone): Remove App (red), Require Face ID, Edit Home Screen, app actions | [MEASURED] |
| T-CTX | context menu layout (recording4 2.3 s) | width 250.67, left-aligned with the lifted icon (right-aligned in the right half), 9 pt gap; row 42 pt (+19.33 per extra text line), inner padding 10; symbol centre x 40.67 (16.33 pt), text x 64.67, 17 pt; red #FC7075; background −52 %, not blurred; menu glass strongly blurred. Entries on Android: Remove App, Edit Home Screen, App Info + native app shortcuts (LauncherApps, max. 4, monochrome symbols) | [MEASURED] |
| T-FOLDER-PANEL (rev.) | folder panel is clear glass | IMG_3130: inside ≈ outside (132 vs. 136) → lightening 0.03, blur = background blur 14, darkening as tint | [MEASURED] |
| M-LAUNCH | opening an app | window grows from the icon to full screen in ≈ **0.23 s**, home screen behind blurs | [MEASURED] roughly (phase 6) |
| M-DRAG-LIFT / M-REFLOW / M-DROP / M-BADGE / M-MENU | phase 2 | not in the material yet | [ESTIMATED] (phase-0 values remain the starting point) |
| M-UNLOCK | unlock → home | EVERY item (icon, widget, dock glass, pill) flies in on its own towards the screen centre — same spring, response × (0.79 + 0.82·r/W) (r = item distance from the centre): centre first, edges and dock last [MEASURED 6 icons tracked, fit < 0.01]; home content zooms in around the screen centre after the lock screen is gone; spring on distance 1/scale, response 0.374 s, damping 0.8, start 1/14 (first visible frame ≈ 4.4×, rest after ≈ 12 frames, no visible overshoot; lock screen fade is the system's) | [MEASURED] user iPhone 10-18 15-17-40, 2 unlocks at 60 fps, badge/icon tracking, fit ±0.05 |

### 3.4 Scroll physics [SOURCED]
Deceleration `UIScrollView.DecelerationRate.normal` = 0.998/ms, `.fast` = 0.99/ms ([Apple](https://developer.apple.com/documentation/uikit/uiscrollview/decelerationrate-swift.struct/normal)) — for App Library/Today view.

---

## 4. Behaviour details

| Behaviour | Status |
|---|---|
| Tap: immediate darkening, no scaling, launch on release | [MEASURED] |
| Long press on an empty area in edit mode → glass menu (4 entries, icon + text, lies over the widget, blurs what's below) | [MEASURED] IMG_3125 |
| Edit mode: status bar gone, 2 glass buttons at the top, badges on all icons + widgets + dock | [MEASURED] |
| Swipe down → search; swipe right from page 1 → Today view (widget list, IMG_3132) | [MEASURED] |
| Folder: background blurs strongly, large title above the panel | [MEASURED] |
| Icon tilt/sparkle | removed in iOS 27 [SOURCED] |

---

## 5. Android limits
1. **System wallpaper pixels** are not readable by normal apps (Android 13+, `READ_WALLPAPER_INTERNAL` is privileged) ([docs](https://developer.android.com/reference/android/app/WallpaperManager), [cvzi](https://github.com/cvzi/getwallpaperdrawable)). Current solution: Android draws its own wallpaper behind the transparent window; for glass and blur we read the pixels with all-files access (MANAGE_EXTERNAL_STORAGE) and reproduce Android's crop (glass/WallpaperCropModel), otherwise we draw our own wallpaper.
2. Blur/shaders: `RenderEffect` (31) + AGSL (33) → minSdk 33.
3. Opening apps (phase 6): no remote transition for third parties (`CONTROL_REMOTE_APP_TRANSITION_ANIMATIONS` = signature permission); available: `ActivityOptions.makeScaleUpAnimation`/`makeClipRevealAnimation`. With the optional Animation Module (system app) the own transition works.
4. The keyboard animation belongs to the system (see M-SEARCH-KB).
5. Emulator: 60 Hz + mouse.

---

## 6. Please check on the iPhone

Done by measurement: model/dimensions ✔ · pill exists in iOS 27 ✔ · tap feedback ✔ · icon corner rounder ✔ · no undo/redo ✔ · default icon size ✔

Still open:
- [ ] iOS 27 extra-large widgets: a screenshot of Weather "Forecast", Calendar "List" and Reminders "List" at 4 × 6 (ours are [ESTIMATED]); where do the icons go when a widget on a full page is made extra large?
- [ ] iOS 27 compact clock: does it glide or jump when toggled? (Order and gap are settled: the time is **left** of the
  date, about 20 pt apart [MEASURED], review video 1:32.)
- [ ] iPhone **17 Pro** or **16 Pro**? (dimensions identical — documentation only)
- [ ] Tap an icon and **drag the finger away** (without launching the app): does the darkening fade back softly or jump?
- [ ] How long do you have to press an icon / empty area for edit mode? (feel: ~0.5 s or ~1 s?)
- [ ] Phase 2: a second recording with **dragging an icon** (others move aside), dragging to the edge (page change), deleting an icon, creating a folder by dragging onto another icon. *(Done 10-14.)*
- [ ] Phase 1: a recording with **slow** swiping (hold the finger, release without momentum, also let it snap back) and swiping past the edge of the last page (rubber band).

## Addendum recording6/7 (wallpaper, Customise, glass calibration)

| ID | What | Value | Status |
|---|---|---|---|
| T-WPE | wallpaper editor (recording6 7.7 s) | preview = real home screen 0.699× at (60.33 / 131.33), corner ≈ 38; Cancel/Done capsules 27.33 high, centre y 32; circles Ø 40 at y 797, x 69 + 60.5·i, divider x 291, blur x 332; labels 12 pt, baseline 833 | [MEASURED] |
| T-WPE-SHEET | "Choose Colour" (17.5 s) | glass sheet from y 539.67, sides 6; 6×3 colour circles Ø 33, grid 57.5 from (57.9 / +95.33); slider at +270.33; 18 colours sampled (DesignTokens.wallpaperSwatches) | [MEASURED] |
| T-WPE-PHOTO | photo picker (29.4 s) | sheet from y 62; glass header (X Ø 44, "Photos | Collections", chips 32 high, selected #1BA6FB); grid 3 columns, cells in screen aspect ratio | [MEASURED roughly] |
| T-CUST | Customise sheet (recording7 14.7 / 22.4 s) | glass sheet sides 10, bottom 864; top 594.67 (Tinted: 406); style previews 61 pt at x 67.5/156/244.6/333; labels y 770 (582); light/dark y 836.6 (823); tinted sliders at 643 / 697 | [MEASURED] |
| T-GLASS (rev.) | glass on a photo wallpaper (recording7 2.1 s, cat) | almost sharp in the dock (detail inside ≈ ½ outside) → blur 0.6 dp; saturation inside ≈ 1.28× outside → 1.2 (previously 1.5 = too orange) | [MEASURED] |
| T-CTX.editTint | edit-menu glass | over a light wallpaper 145 instead of 188 → tint 0.24 | [MEASURED] |
| T-LABEL (adaptive) | labels on a dark/colourful wallpaper | white with a slight shadow as soon as the mean brightness < 0.6 | [ESTIMATED] |

## Addendum recording8 (Today view, widgets, resize)

| ID | What | Value | Status |
|---|---|---|---|
| T-WIDGET | widget sizes | small 164 × 164, wide 349.33, large 349.33 × 364.67; extends 3.67 pt beyond the icon edges; corner radius ≈ 22 (continuous); snap only into column 0/2 | [MEASURED] |
| T-TODAY | Today view (12.5 s) | widgets without labels, top 91.67, margin 26.33, gap 21.33; wallpaper strongly blurred; Batteries widget = dark tinted glass (inside ≈ 35 % of the background brightness) | [MEASURED] |
| T-WIDGET-HANDLE | size handle (39.55 s) | curved glass bean ≈ 13 pt thick, centre line 3 pt inside the edge, legs ≈ 26 pt | [MEASURED] |
| M-WIDGET-RESIZE | resize via the handle (39.5–48 s) | frame follows the finger, icons reflow live (always from the starting layout), blur = distance to the next size (user observation), snap spring 0.35/0.86 [ESTIMATED] | [MEASURED]/[ESTIMATED] |
| T-WIDGET-MENU | widget context menu (15.2 s) | size bar at the top (small · medium · large · extra large, greyed out unless the widget offers it), current one with a grey background; menu centred below the widget | [MEASURED] |
| T-PICKER | widget picker (26.5 s) | sheet from 123 pt, search field white 11 % (field 57 vs. sheet 32 brightness), widgets at their real size, title bold + grey subtitle | [MEASURED] |

## Control Center (user's iPhone recording 10-19 16-26, 1206 px = 402 pt)

| ID | Value | Status |
|---|---|---|
| T-CC | 4 columns × 68 pt, gaps 17 pt across / 19 pt down, grid from y = 147 pt; 2×2 platters 152 × 153 pt, corners ≈ 30 pt; connectivity circles 56 pt at 13 pt inset, four small ones 25 pt at ± 15 pt; + / power 29 pt at y = 37 pt; status row y = 117 pt | [MEASURED] 5.2 s |
| T-CC-EXP connectivity | airplane capsule 68 pt from y = 103 pt, 2 × 2 tiles 153 × 153 pt, three capsules 68 pt, gaps 17.5 pt, icon circles 41 pt | [MEASURED] 21.9 s |
| T-CC-EXP brightness | capsule 140 × 370 pt at y = 252 pt, glyph above at y = 151 pt, three 56 pt buttons at y = 730 pt, pitch 114.5 pt | [MEASURED] 36.5 s |
| T-CC-EXP media | panel 325 × 582 pt at y = 175 pt, artwork 277 pt | [MEASURED] 53.6 s (music page) |
| M-CC | the finger drives only the background (blur, dim, status row, + / power); past 45 % of the pull the modules appear on their own clock (M-CC-REVEAL, spring 0.3 s / 0.9 ≈ 0.13 s): fade in, sharpen, grow 0.94 → 1 and slide down 28 pt | [MEASURED] slow pull 7.1–7.7 s (no module during most of the pull), fast pull 1.27 s; thresholds [ESTIMATED] |
| M-CC-EXPAND | module grows from its slot to the big panel in ≈ 0.15 s with a small settle, rest fades and blurs; spring 0.34 s / 0.84. Connectivity: every control travels out of its own compact circle to its capsule/tile (icon circle to the corner, own glass grows, label last) while the platter dissolves | [MEASURED] 21.35–21.55 s, 36.0 s |
| M-CC-PRESS | module grows 1.1× under the finger with a white shimmer where the finger is (M-GLASS-PULL), long press 380 ms | [ESTIMATED] user 2026-11-26: buttons glow and grow when tapped |

Please check on the iPhone: press scale of a module (frame by frame while tapping), the spring of the open/close pull with a slow finger.

### Control Center on the iPhone Duo (simulator iOS 27.1, DeviceHub recording 11-25, 951 × 669 pt unfolded)

| ID | Value | Status |
|---|---|---|
| T-CC Duo unfolded | the Control Center covers only the right page: grid left = width − 416 pt, top 112 pt; only the right page is blurred — progressively, 0 at the hinge to full ≈ 125 pt right of it (T-CC.duoBlurFeather, measured 2026-11-26) — the left page is dimmed; + / power at y 47 pt at the grid edges | [MEASURED] 9.66 s |
| T-CC Duo folded | grid from x 30 pt, top 109 pt | [MEASURED] |
| Status column | replaces the home column (time, ring with Wi-Fi, 4 dots) with ring + battery glyph, "100 %" +19 pt, Wi-Fi +60 pt, bars +119 pt, carrier +134 pt below the ring centre | [MEASURED] |
| M-CC Duo open | modules appear at the start of the pull; while the finger is down ring + modules hang below their place, rubber-banded (slow pull 190 pt → ring 72 pt, modules ≈ 0.8 of that; M-CC.followDuo c = 0.5, range 300 pt) and spring back on release (M-CC-FOLLOW 0.35 s / 0.72, ≈ 4 % overshoot, lowest after 0.25 s); no sideways motion. The tiles stretch with the pull (taller, a little narrower); on release they stretch further while flying back (≈ +7 % at 0.1 s), overshoot upward into a short squash and settle (M-CC-STRETCH 0.4 s / 0.4, kick 25/s × stretch); pulling the open Control Center stretches them again. The ring is the home ring. Only past ≈ 40 pt of pull (home time and dots vanish in that frame) the column unfolds out of the ring on its own spring (M-CC-UNFOLD 0.5 s / 0.72, starts ≈ 25 % unfolded, overshoot ≈ 4 % at 0.37 s): battery glyph fades in inside the ring, the Wi-Fi glyph slides out of the ring to its slot, percent / bars / carrier move down to theirs | [MEASURED] folded, recordings 2026-11-25 (slow pull + hold + release 1.5–4.6 s, fast pull, open); unfolded re-measured 2026-11-26: identical (no sideways slide; the earlier "column slides 33 pt in from the right" was wrong), the home time rides down with the ring and vanishes when the column unfolds (ring ≈ 26 pt low) |
| M-CC Duo close | ≈ 2 frames for the modules; Wi-Fi + carrier flow up into the ring (≈ 130 ms), the ring stays, then the time fades in | [MEASURED] 24.37–24.75 s |
| Expanded panels Duo | connectivity from y 28 pt, 12 pt gaps, 140 pt tiles; slider from y 96 pt, buttons y 560 pt (fit 669 pt) | [DERIVED] — the simulator shows no modules |

Please check on the iPhone Duo: the module contents (the simulator renders only placeholders), long-press expansion.

### Navigation push (Settings-style) — user's iPhone recording 2026-11-26

| ID | Value | Status |
|---|---|---|
| M-PUSH | Settings › General: the new page slides in from the right, exponential ease-out (≈ 55 % after 50 ms, 80 % after 100 ms, 90 % after 150 ms, at rest ≈ 330 ms); the old page does not fade — it moves ≈ ⅓ left and dims slightly; the new page casts a soft edge shadow. Back = reverse. Used by the setup pages, the switch guides and the Settings category and subpages. The user found the measured 330 ms too fast (the screen recording likely drops early frames) → 500 ms, ease 4.5 | [MEASURED] 1.83–2.22 s, then adjusted by the user (dim and shadow strength [ESTIMATED]) |
| M-FLICK | Swipe up that closes Control Center / Notification Center: a swipe of at most 250 ms and at least 24 pt also counts by its average speed, because a very short flick can read as 0 in the velocity tracker (M-CC.flick / M-NC.flick still decide). | [ESTIMATED] |

### Control Center resize and pages — user's iPhone recording 2026-11-26 (17-41-57)

| ID | Value | Status |
|---|---|---|
| M-CC-RESIZE | dragging a module's handle: the tile follows the finger continuously (sizes round 1×1, wide 2×1, tall 1×2, large 2×2); the glyph never moves or scales (centred in the top-left cell, no circle of its own); the corners morph from circle/capsule to the rounded square; the text is set for the nearest size and blurred by the distance to it (sharp on a size, strongest halfway); past 1×1 / 2×2 only a small glass-like overshoot (≤ 10 pt); on release it springs to the size | [MEASURED] 4.4–7.0 s; overshoot and blur strength [ESTIMATED] |
| M-CC-SLOT-FADE | edit mode: empty slot dots under the module being resized fade out by how much of them the live size covers, only late (from 60 % covered to fully covered, CcLayout.SLOT_FADE_FROM); under modules that reflow they fade (0.25 s, ζ 1) instead of vanishing | [ESTIMATED] user's description of the original 11-26 ("fade out quite at the end") |
| M-CC-PAGE | what doesn't fit flows onto further pages (6 rows each); vertical swipe inside the grid turns pages, the next page slides in carrying the flick: response 0.59 s, ζ 0.95 (≈ 10 pt overshoot); adding a control to a full page shows the page it landed on; while a module is resized the other modules' − badges and handles fade out. Modules do NOT move as one sheet (M-CC-PAGE-STAGGER): every row tracked — mid-flight ≈ 9 pt spread per row, the leading row (direction of travel) arrives first and overshoots 26 pt, the trailing one 7 pt (after release every row runs its own spring to the target page carrying its velocity — fitted: leading 0.46 s / ζ 0.66, trailing 0.5 s / ζ 0.8 → 27 / 6 pt overshoot, 47 pt spread; while dragging rows chase the finger on 0.2 s / ζ 0.6 → 0.32 s / ζ 0.9); at speed each module stretches along the motion (+6.6 % height / −8 % width, M-CC-PAGE-STRETCH) | [MEASURED] user's iPhone 11-26 18:20 (20.8 s @ 60 fps, rms 2.4 pt) |

## Status symbols over apps (Duo, tested in the emulator 2026-11-26)
- Goal: the Duo clock + ring stay at their home-screen spot while another app is in front, the app stays full screen.
- Android cannot keep only a region free for apps: insets always cover a whole screen edge. Tested with display-cutout
  resources (root, `cmd overlay fabricate` / an RRO in /product/overlay):
  - right-edge cutout (`@right @bind_right_cutout` + `config_mainBuiltInDisplayCutoutSideOverride`): apps get a
    full-height right inset; edge-to-edge apps pad their content, older ones (Chrome) get a black strip — even with
    `am compat enable ENFORCE_EDGE_TO_EDGE`.
  - top-right cutout no taller than the status bar (156 px here): only the Android status icons move left, apps unchanged.
  - top-right cutout as tall as the ring (≈ 290 px): Chrome gets a black band across the full width, Settings ignores it.
  - `config_mainBuiltInDisplayCutoutRectApproximation` (string) can be fabricated at runtime by root; the side override
    (array) cannot. SystemUI keeps drawing a filled emulated cutout until it restarts.
- Chosen: the symbols float over the app as an accessibility overlay (data/StatusOverlay, no root), black or white from
  the brightness behind them (AccessibilityService.takeScreenshot, once per app switch — no periodic captures; the image is reduced to one
  luminance value and released). Screenshot latency measured in the emulator: 11–182 ms, mostly 10–35 ms.
- On the iPhone Duo the symbols keep their home-screen size and spot inside apps (its apps are laid out around the
  column). Android apps are not, so over apps ours are a deliberate, unavoidable deviation: smaller and higher
  (T: StatusOverlayLayout.SCALE / SHIFT_Y) to stay out of the apps' toolbars. The home screen keeps the measured position.
- Android's own status icons must all go (two batteries look silly): `icon_blacklist` hides Wi-Fi/cellular but not the
  battery and clock on Android 17; transparent SystemUI icon colours (fabricated overlay) changed nothing. Works:
  `cmd statusbar send-disable-flag clock notification-icons system-icons` (StatusBarManager disable flags) — allowed for
  the shell user, so root or Shizuku; `send-disable-flag none` restores.
- Pulling the Control Center from the floating symbols: a downward swipe that starts inside the status bar zone
  (≤ ≈ 55 dp here, 58 dp is free) is handed by the window manager to Android's StatusBar window after a few frames
  (dumpsys input: the touch moves to `StatusBar`), overlays included, even with statusbar-expansion disabled. On the
  home screen it works because the launcher hides the status bar. Tried to keep following via an accessibility service
  observing the touchscreen (setMotionEventSources + hidden setObservedMotionEventSources, Android 15+): only gestures
  that START after switching it on are routed, so it would have to watch every touch permanently — rejected (input
  latency, privacy). Current behaviour: pull from below the zone follows the finger; from inside it the panel opens on
  its spring once Android takes over. Possible later: read the raw touchscreen via root/Shizuku (`getevent`) only
  during such a gesture.

### Normal phone style (2026-12-23, not yet tried on a phone)
- Android's status bar stays; two invisible zones as tall as the status bar take the pulls: right half → Control Center,
  left half → Notification Center (same split as on the home screen, `StatusOverlayLayout.PHONE_ZONE_SHARE`). Not taller,
  or they would cover the apps' toolbars. A tap there does nothing.
- By the finding above every such pull is handed to Android, so the panels open on their spring instead of following the finger.
- With root / Shizuku `statusbar-expansion` is disabled during the pull. Without either Android's shade opens below our
  panel; the service dismisses it (`GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE`) after 60 / 350 / 900 ms [ESTIMATED] and
  whenever System UI reports the shade while a panel is open.
- No zones on the lock screen, in apps switched off, below 600 dp screen height (landscape), or while an app hides the status bar.

## Half-built features finished (2026-12-23)
| ID | Value | Status |
|---|---|---|
| M-REMINDER-TICK | tapping a reminder's circle in the widget ticks it in place: stays 1.2 s with the filled circle, then fades in 0.3 s; a second tap brings it back | [ESTIMATED] |
- Widget Suggestions: on return to the home screen a stack may show one more widget that is nowhere on the home screen
  (Calendar with an event within 50 min, Batteries at ≤ 20 % or charging, Weather with rain coming) while it scores clearly above the
  stack's own. Never saved; "Add to Stack" in its menu keeps it. Thresholds [ESTIMATED] (data/SmartRotate).
- Mute (data/MutedApps): new notifications of a muted app are snoozed as they arrive, except calls, alarms and ongoing
  ones. The original delivers them silently to its Notification Center instead; a listener can't silence without hiding.

## Search (2026-12-23, not yet tried on a phone)
- **Over any app** (`ui/search/SearchOverApps.kt`, opt-in, phone style): pull down in the middle of the status bar or from the Dynamic
  Island. [SOURCED] MacStories and Beebom on iOS 27: the "Search or Ask" field opens from the Island in any app. Layout over apps reuses
  our home search page [ESTIMATED], needs a recording. It shows a still picture of the app behind, not a live one.
- **Show More** [SOURCED] MacStories: four suggested apps become eight.
- **Shortcuts**: the apps' own Android shortcuts; only while Liquidy is the default home app. Locked and hidden apps offer none.
- **Ask**: Android has no system assistant a launcher can query. A question opens the chosen app (Gemini, ChatGPT, Claude …) with the text
  filled in; the user sends it there. No spoken input, answers or on-screen awareness.

## Home Screen gaps (2026-12-23, not yet tried on a phone)
- **Lock / hide apps** (`data/AppLocks.kt`; app menu › Require Unlock): guards only what Liquidy opens and shows. Recents, other launchers,
  Android's settings and its own shade still reach the app; no launcher can change that. Locked: launch, shortcuts and cards ask for the
  screen lock, cards show no text, no Live Activity, the app's Android widgets are covered. Our own photo and calendar widgets are not covered.
  Hidden: only in the App Library's Hidden folder, which always exists (so it gives nothing away) and closes when the home screen is left.
- **Icon ↔ widget**: size bar in the icon's menu; our own widget for the calendar, clock and photos app, else the app's Android widget of
  that size. Menu wording, order and the lock dialog's layout [ESTIMATED], needs a recording.
- **Focus pages** = Android's Do Not Disturb (its modes switch it on too); Android tells no launcher which mode it is, so there is one
  Focus set, not one per Focus. Pages have no ids: the other set is recognised by contents (at least half in common).
- **New apps**: App Library only, or also the home screen (default).
- **Dark / tinted icons**: a motif that is mostly black is turned light, otherwise it vanished on the dark and tinted plates; icons without
  a monochrome layer keep light and dark parts in Clear and Tinted instead of one flat shape. Thresholds [ESTIMATED].

## Dynamic Island, Live Activities, banners (2026-12-23, not yet tried on a phone)
Code: `data/LiveActivities.kt` (what runs), `ui/island/IslandOverlay.kt`, `ActivityViews.kt`, `Banners.kt`. Phone style only, opt-in.
| Value | | Source |
|---|---|---|
| Compact leading / trailing | 52.33 × 36.67 pt each | [SOURCED] developer.apple.com, HIG "Live Activities", 393 × 852 pt |
| Expanded | 371 pt wide (408 on 430 pt), 84–160 pt high, so 11 pt side margin | [SOURCED] / margin [DERIVED] |
| Minimal (second activity) | circle 36.67 pt | [SOURCED] |
| Pill without contents | 126 × 36.67 pt, 11 pt from the top; on Android centred on the camera when that is in the middle | [ESTIMATED] |
| Key line around the island in dark mode | 0.75 pt, white 22 % | existence [SOURCED] HIG; values [ESTIMATED] |
| Timer: round pause and X buttons and the time left; compact: ring and time | round 48 pt | parts [SOURCED] technobezz.com "How to use the Dynamic Island"; order and sizes [ESTIMATED] |
| Call: one row, picture, line above the name, round red and green handset buttons right | round 48 pt | [ESTIMATED] from memory, no page with exact positions found; needs a recording |
| Expanded corner, contents, all M-ISLAND and M-BANNER springs, hold 350 ms, banner 5 s, music stays 60 s after pausing | | [ESTIMATED] — needs a recording |

- **Width**: the middle part is only as wide as the camera needs (cutout + 2 × 10 pt, at least 56 pt, at most 126 pt), so it
  stays clear of Android's status icons (on a Pixel 9 Pro the 126 pt original covered part of the signal bars). The switch
  "Original Island Width" brings the original back.
- **System messages** (data/SystemNotices): charging, low battery (20 / 10 %), silent / ring, Do Not Disturb, headphones,
  flashlight widen the island for 2.5 s; a touch puts it away. Halves 72 pt. Which messages the original shows is from
  general knowledge; wording, colours, width and time [ESTIMATED], needs a recording. No headphone battery level (would need
  Bluetooth access).
- Clearing Now Playing on the lock screen (swipe left, Clear) takes it out of the island too, as in iOS 27 [SOURCED]
  macrumors.com 2026-06-09; it returns when playback is paused and started again. iOS 27's separate alarm volume needs
  nothing here: Android already keeps alarm and ring volume apart.
- Music card: an output button opens Android's output switcher. No star button.
- Which notifications count: ongoing + call (category or CallStyle), navigation, a chronometer that is a timer / stopwatch, or one the
  app asks to promote (Android 16 Live Updates). Music comes from the media session. Order: call, navigation, timer, other, music.
- The island's window is only as large as the pill (the status bar beside it stays touchable, StatusOverlay's pull zones shrink by
  `reachPx`); it grows before the pill expands and shrinks after it has collapsed. No activity = no window.
- An activity is left out while its own app is in front; no island on Android's lock screen, in landscape, under Android's
  shade or over our Notification Center, which lists the same activities as cards (swipe = Clear; music returns when played again).
- Compose announces global state changes only once a ComposeView exists. After a boot the service may be alone, so
  IslandOverlay sends the apply notifications itself.
- Timer buttons come from the clock app as words. Known words (`timerSign`, English and German) become a sign; anything else, such as
  "+1 min", keeps its words in a capsule. A call gets round buttons only if its app says which button hangs up or answers.
- Not like the original yet: a call's speaker and mute buttons, the star button of the music card, a light card in light mode, Live Activities in
  landscape (iOS 27 keeps them there).
- Banners need Android's pop-ups off (`heads_up_notifications_enabled` = 0; sound stays): WRITE_SECURE_SETTINGS, root or Shizuku. Restored
  when banners are turned off or the service stops; someone who had pop-ups off before keeps them off. If Liquidy is uninstalled
  or killed for good while banners are on, the setting stays: `adb shell settings put global heads_up_notifications_enabled 1`.
- **Banner arrival** [MEASURED]: from an iOS 27 review video (youtube.com/watch?v=GngAGGNcT7U, 5:36.8 to 5:37.1, filmed phone,
  30 fps). The banner does not drop from the top: it starts at about a fifth of its size near its left end, faint and blurred,
  and grows into place in about 0.3 s without overshoot (width 19 / 39 / 61 / 82 / 92 / 100 % after 1 / 3 / 4 / 6 / 7 / 9 frames).
  The vertical centre stays put. The blur radius is [ESTIMATED]; how it leaves is not shown in the video.
- Please check on the iPhone: pill size and spring when expanding, the split of the second activity, how long a banner stays and how it leaves.

## Undo and redo of moves (2026-12-23, not yet tried on a phone)
Code: `ui/home/LayoutHistory.kt`, `data/ShakeDetector.kt`. From the same review video (3:55 to 4:20): shaking while editing offers
Undo, Redo and Cancel, and it now goes back more than one step. Only moves can be taken back (dock and folders included);
removing, adding or resizing something starts the history again. Shake strength is [ESTIMATED].

### Control Center opening — user's iPhone recording 2026-11-29

| ID | Value | Status |
|---|---|---|
| M-CC (reveal) | modules don't slide in from above: they appear blurred and faint where they are (riding the finger's rubber-banded over-pull, fast flick ≈ 27 pt below their place after 80 ms, then springing up), ≈ 3 % larger at first, sharp after ≈ 100 ms; background blur + dim follow the finger from the first frame; status row (carrier, battery) is there before the modules | [MEASURED] 0.95–1.4 s (slow), 2.05–2.4 s (fast) |

## Notification Center — user's iPhone recording `notification-center-lockscreen-2026-11-30.mp4` (1206 × 2622 = 402 × 874 pt, 60 fps, VFR)

Method: frame differences over the whole video to find motion segments, a few small crops, then numbers only —
camera button tracked by template matching (vertical, 2 px = 1 pt resolution), clock by vertical shift + scale
search, springs fitted with `tools/measure/springfit.py`. The recording shows **no notifications** (empty lock screen),
so all card/stack values are [ESTIMATED]. Seconds refer to the video.

| ID | Value | Status |
|---|---|---|
| Gesture | 9.4–10.47 s and 12.72–13.75 s: pull from the top left of the home screen. A **clear glass sheet** comes down with the finger 1:1 (camera button moves at ≈ 330 pt/s with the finger 9.85–10.10 s, ≈ 550–840 pt/s 12.74–13.2 s); the home stays fully visible (not blurred) through it; its bottom edge carries the flashlight/camera buttons and a light, refracting rim | [MEASURED] |
| M-NC | open after release: response **0.32 s**, dampingFraction **0.73**, v0 ≈ 1800 pt/s (fit 13.35–13.74 s, rms 1.8 pt); overshoot ≈ 10–20 pt past the rest position (camera 808 vs 798 pt at 13.55 s; clock +14 pt at 10.49 s) | [MEASURED] |
| M-NC.cover | the home is visible through the sheet until it arrives, then gone within ≈ 2 frames (10.44–10.47 s) → lock-screen wallpaper | [MEASURED] |
| Clock ride | clock + date are fixed to the sheet (clock dy −292 pt at 10.20 s while the camera button is −286 pt off); no scaling (scale search 0.9–2.2 → 1.00) | [MEASURED] |
| M-NC-CLOSE | swipe up: sheet follows the finger (≈ 1420 pt/s 11.37–11.55 s), released it flies off the top: response **0.38 s**, dampingFraction **0.95**, v0 ≈ −2500…−3900 pt/s (fit 11.60–11.76 s, rms 0.4 pt). Below the rising sheet: only the wallpaper | [MEASURED] |
| M-NC.unlockAt | home icons zoom in (like unlocking, M-UNLOCK) right after the sheet has left: sheet gone 11.77 s, icons visible 11.9 s; same at 14.2 s | [MEASURED] |
| T-NC.dateTop / dateSize | date ("Mon 30. Nov") cap top 87 pt, cap height 16 pt (≈ 21 pt semibold), centred, x 140–262 | [MEASURED] 21.0 s |
| T-NC.clockTop / clockH / clockSide | clock digits 117–352 pt (235 pt tall), x 26–373 pt — very tall, condensed, glassy (translucent with light edges) | [MEASURED] 21.0 s |
| T-NC.buttonX / buttonY | flashlight / camera centres ≈ 71 pt from the side, 79 pt above the bottom (camera tracked at rest 794–808 pt) | [MEASURED] |
| T-NC.button | diameter ≈ 50 pt (glass circles; edges low-contrast in the crop) | [ESTIMATED] |
| Home indicator | 143 pt wide at y 861–866 pt (Android draws its own) | [MEASURED] |
| Flashlight | 25.1–25.7 s: flashlight on → button turns white, Dynamic-Island light indicator | [MEASURED] visually |
| T-NC-CARD… / M-NC-STACK | cards 12 pt side margin, 24 pt corners, 38 pt app icon, 15/15/13 pt text, stack shows ≤ 2 narrower cards 9 pt below; stack expand 0.4 s / 0.86 | [ESTIMATED] (not in the recording) |

Built (2026-11-30): ui/notifications/NotificationCenter.kt (sheet, clock/date, list, stacks, swipe to delete via
ui/common/SwipeToDelete, long press → actions + inline quick reply), data/NotificationStore.kt (fed by the existing
NotificationBadges listener). Pull zone = the top edge left of the middle (right of it stays the Control Center).

Please check on the iPhone: a pull with real notifications (where the list starts, whether it sits at the bottom or
under the clock, how stacks expand and their spring), the exact card radius/margins, whether the clock fades or
stays when the list scrolls, the swipe-left buttons on a notification (Options / Clear) vs. our red trash button.

### Sheet glass, clock, buttons — closer look (full-resolution crops 9.95 / 10.15 / 13.05 / 21.0 s)

| ID | Value | Status |
|---|---|---|
| T-NC.lens… | the sheet's bottom edge is thick glass: corners ≈ 45 pt, a ≈ 40 pt band that bends what lies behind (icons and labels visibly refracted into the edge), a bright rim line and a faint warm/cool colour fringe on the curved edge; the glass is ≈ 8 levels lighter than what lies behind | [MEASURED visually] |
| T-NC.digit… | clock digits: one round stroke each, very condensed ("0" 76 pt wide on 235 pt, stroke ≈ 22 pt, gap 10 pt), colon = two 20 pt dots at 35 % / 66 % of the height, translucent glass with a lighter rim | [MEASURED] 21.0 s |
| T-NC.button / buttonX | flashlight / camera: 58 pt glass circles (176 px), centres 75 pt from the sides; filled white symbols ≈ 25 pt; held, the circle grows to ≈ 97 pt (T-NC.buttonPress 1.65×) and turns light; on = white circle, dark symbol | [MEASURED] 9.95 / 21.0 / 25.6 s |

## Lock-screen editing (same recording, 27.8–189 s)

Sequence: long press → gallery (27.8 s) · tap card → back (29.2 s) · "+" → Add New sheet with wallpaper categories and
Featured (37.8 s) · Customise → edit view (48–50 s) · tap the clock → Font & Colour (76–112 s) · colour grid "N colours
selected" (118–128 s) · "Add Widgets" (131–150 s) · bottom controls → "Search Controls" gallery (159–178 s) · gallery with
a new photo lock screen (184 s). Positions from 402 pt-wide crops (1 px = 2 pt).

| ID | Value | Status |
|---|---|---|
| M-NC-GALLERY | face shrinks to **0.71×** about the screen centre (clock centre +54 pt): response **0.33 s**, dampingFraction **0.83** (27.79–28.2 s, rms 0.3 %) | [MEASURED] |
| M-NC-GALLERY.out | tap on the card → full size: response **0.43 s**, dampingFraction **0.88** (29.18–29.6 s, rms 0.35 %) | [MEASURED] |
| Gallery layout | title (wallpaper collection name) centre 96 pt; card 60–340 × 132–740 pt; "Focus" pill inside the card at 690 pt; page dots 764 pt; "Customise" capsule 184 × 52 pt centred at 812 pt; "+" 48 pt circle centred at x 340, y 812 | [MEASURED] 28.3 s |
| Edit view | Cancel / Done capsules top left/right (y 16–48 pt); clock framed by a rounded box 20–380 × 64–366 pt; "⊕ ADD WIDGETS" box below; controls get − badges; "CUSTOM" + dots at 794 / 824 pt; a style button at (332, 710) pt | [MEASURED] 50.0 / 53.2 s |
| Font & Colour | sheet from 456 pt (≈ 52 % height): title row 494 pt (globe left = numerals, icon right); font tiles "12" 72 pt, pitch 96 pt at 564 pt (row scrolls: wide, outline, … faces); weight slider 626 pt; colour dots 32 pt, pitch 57 pt at 708 pt (first = glass/white, ring = selected); tone slider 768 pt; Glass / Solid segments 826 pt. Changes restyle the clock live; Solid = opaque (103 s); the wide face is short (86 pt tall, top 120 pt, 131–133 s); numerals menu (Arabic, Bangla, Devanagari …, 113 s) | [MEASURED] 79.5 s |
| Colour grid | "3 / 5 colours selected": multi-select grid of colours (≈ 6 × 6) for gradient clocks | [MEASURED visually] 118–128 s — not built |
| Add Widgets | sheet from 390 pt: 4-column grid of small glass widgets + wide ones, then the app list (Batteries, Calendar, …); widget box 254–336 pt under the wide clock | [MEASURED] 133 s |
| Controls gallery | nearly full-height sheet, "Search Controls" field, sections per app, 60 pt circular controls, 4 per row (pitch 96 pt), labels below | [MEASURED] 161 s |

Materials and entrances (full-res crops 28.3 / 50.0 / 79.8 / 161 s, frame-by-frame contrast / position tracks):

| Element | Material | Comes in | Status |
|---|---|---|---|
| Customise, + (gallery) | dark Liquid Glass on black: faint fill, light rim brightest at the top | fade in where they are (no slide), contrast 0.57 → 1.0 over 27.89–28.05 s, together with the shrink; page dots likewise | [MEASURED] |
| Status bar | — | gone at once when the gallery starts (27.87 s) | [MEASURED] |
| Neighbour cards | lock-screen previews | peek in at the sides at the end (28.18 s) | [MEASURED] |
| Cancel / Done | clear Liquid Glass capsules over the wallpaper, grey-white semibold text | fade in ≈ 0.2 s (Cancel 77 → 101, 49.92–50.13 s) — M-NC-CHROME | [MEASURED] |
| Font & Colour, Add Widgets | floating clear Liquid Glass panel, 4 pt from sides and bottom, display-like corners (≈ 48 pt), top 453 pt | slides up from below, critically damped: M-NC-SHEET 0.5 s / 1.0 (79.19–79.6 s, rms 1.7 pt); away ≈ 0.16 s (78.0–78.16 s) | [MEASURED] |
| Font tiles | selected = dark rounded square with a light outline, others bare | — | [MEASURED] |
| Weight slider | wedge track (thin → thick), white capsule knob | — | [MEASURED] |
| Colour dots | first = translucent multicolour "glass" swatch, white ring on the selected one | — | [MEASURED] |
| Glass / Solid | no track; the chosen one on a light capsule | — | [MEASURED] |
| Controls gallery | dark frosted full-height sheet, search capsule | slides up | [MEASURED visually] |

Second pass (2026-11-30, compared side by side with the video; debug `--ez testbg true` puts grey stripes like the
video's wallpaper behind the Notification Center): the sheet edge refracts inwards like our other Liquid Glass (no
squeeze, ≈ 10 pt); the clock is real Liquid Glass (lens profile along the digit edges, saturation, slight frost, light
rim) and the Font & Colour second slider sets how much glass it is; flashlight/camera and the editor chips stretch under
the finger (GlassPull); the gallery background is black at once; "+" grows a dark Add New sheet out of the button while
the gallery blurs and darkens (37.78–38.19 s, M-NC-ADDNEW estimated from the frames around the missing ones).
Third pass: the recording drops the frames 37.96–38.09 and 38.09–38.18 s (screen recorder), but the ones around them show
the shape: the gallery blurs and goes almost black first (37.80 → 37.89 s), then a scaled copy of the whole Add New
sheet (content laid out, aspect kept) zooms out of the + to full screen — 0.42× at 37.957 s, 0.9× at 38.085 s, 1× at
38.183 s → critically damped, response ≈ 0.33 s, ≈ 80 ms after the tap. Closing from open, below the rising sheet (and
inside its glass edge) there is only the wallpaper until the home zooms in (11.45–11.9 s).

Built (2026-11-30): long press on an empty spot → gallery (Customise, "+" = the launcher's wallpaper editor); Customise →
edit view with Cancel/Done; Font & Colour (4 faces: tall rounded, wide, outline, serif; weight; 8 colours + tone; Glass /
Solid; live); Add Widgets (Batteries, Weather, Up Next, Conditions — up to 4 units, − badges); bottom controls from a
gallery of 13 (flashlight, camera, Do Not Disturb, Silent, Rotation Lock, Wi-Fi, Bluetooth, Airplane, Dark Mode, Location,
Alarm, Timer, Calculator) or none. Kept in data/LockStyle. Not built yet: several lock screens to swipe between, the
multi-colour grid, numerals, the "Focus" link, the Add New wallpaper categories (the wallpaper stays Android's).

## Several lock screens and the new-face editor — user's recording `lock-wallpaper-editor-2026-11-30.mp4` (78 s)

| ID | Value | Status |
|---|---|---|
| Flow | gallery "+" → Add New (5.25 s) → tap a Featured card: it zooms to full screen (18.0–18.4 s) and turns into the new-face editor (Cancel / Add, date box, clock box, layers button, ADD WIDGETS, controls with −, variant name + dots at the bottom: Dynamic / Colour / iOS 27, swiped sideways 20–26 s) → Add (27.1 s) → panel "Set as Wallpaper Pair" / "Customise Home Screen" → the gallery on the new card; cards swipe sideways, the last one is ADD NEW (54.9 s) | [MEASURED] |
| M-NC-ADDNEW | gallery blurs to almost black 5.25 → 5.41 s, then a 0.45× copy of the sheet appears at 0.62 W / 0.72 H (5.44 s, between + and centre) and is full at 5.57 s → delay 160 ms, response 0.28 s, critically damped | [MEASURED] |
| M-NC-NEWZOOM | Featured card → full screen ≈ 0.35 s (first frames missing), editor chrome fades in after ≈ 0.4 s (18.58–18.7 s) | [ESTIMATED] |
| M-NC-PAIR | panel slides up to 448 pt: response 0.41 s, dampingFraction 0.96 (27.19–27.6 s, rms 1 pt); clear Liquid Glass, two phone previews ≈ 100 × 206 pt, "Set as Wallpaper Pair" glass capsule, "Customise Home Screen" plain text | [MEASURED] |
| M-NC-GALLERY-PAGE / T-NC.galleryGap | cards 282 pt + 24 pt gap (pitch 306 pt); after release critically damped, response 0.47 s (34.29–34.76 s, rms 0.8 pt); title above = the collection (PRIDE, COLLECTIONS, PHOTO, ADD NEW) | [MEASURED] |
| T-NC.widgetFromBottom / dateBox | under a tall clock the widget box sits at 644–730 pt (230 pt from the bottom), the date has its own box 66–96 pt, variant name 794 pt, dots 824 pt | [MEASURED] 20.2 s |
| Customise rim | the top rim of Customise / + takes the colour of the wallpaper card above it (user, 2026-11-30) | [MEASURED visually] |

Built: several faces (data/LockStyle faces + current), gallery paging with neighbour previews and the ADD NEW card,
new-face editor with variants (stripes / photos: Natural, Mono, Dim; gradients; colours), Photos via our photo picker,
the pair panel ("Set as Wallpaper Pair" also sets Android's home wallpaper; "Customise Home Screen" opens the home
wallpaper editor). The Notification Center's glass refracts its own wallpaper (LocalWallpaper).

## Plugins: Get button (M-GET, 2026-11-30)

Store-style download button in Settings › Plugins and the setup step (`plugins/PluginUi.kt` `GetButton`). Built from
the App Store's familiar look, **no recording yet → all [ESTIMATED]**:

| ID | Value | Status |
|---|---|---|
| M-GET.morph | capsule (34 pt high) ↔ ring (30 pt) spring, response 0.35 s, ζ 0.86; label fades out by 40 % of the morph, ring fades in from 60 % | [ESTIMATED] |
| M-GET.wait / .spin | grey 90° spinner for at least 600 ms, one turn 900 ms | [ESTIMATED] |
| M-GET.fill | blue ring with stop square follows the real bytes, a full ring takes at least 1.1 s (our ZIPs arrive in a blink) | [ESTIMATED] — deliberately slower than reality |
| M-GET.hold | full ring holds 200 ms, then morphs back into a blue "Activate" capsule; Activate → confirm haptic, live at once, then a grey "Installed" | [ESTIMATED] |
| M-GET.press | pressed scale 0.92, back with M-PRESS-CANCEL | [ESTIMATED] |

Downloading does not switch anything on (user, 2026-11-30): "Activate" makes it live and Settings stay open with a
gesture hint (M-HINT: finger dot appears 220 ms, presses 160 ms, slides 190 pt in 750 ms, fades 260 ms, pause 650 ms;
dim 28 % — all [ESTIMATED], modelled on the system's onboarding hints).

Please check on the iPhone: record an App Store download of a small free app (Get → Open), 60 fps, and compare the
morph timing, ring stroke width, spinner speed and whether the store button shows a spinner before the ring at all.

## Notification Center in front of an app (Launcher Settings), user's iPhone, 2026-11-30

- Pulling down: the sheet's glass edge bends what is really behind — the app (here the settings page), not the home.
- Closing from open: the NC's own wallpaper stays below the rising sheet; only at the end it switches to the app.
  (In front of the home the home's wallpaper shows there instead, then the icons zoom in — measured earlier.)
  Implemented via `NcModel.Content(overApp = settingsOpen)`; the switch happens at M-NC unlockAt like the home's.
  Please check on the iPhone: does the app zoom in at the switch (like the home icons), or does it just appear?

## Notification Center pulled over an app — user's iPhone recording `ScreenRecording_11-30-2026 12-54-46_1.MP4` (1206 × 2622, 60 fps), analysis started 2026-11-30, NOT yet applied

- Below the sheet the app dims with the pull: 0 → 34 % black (grey 240 → 159, white 255 → 170), linear with the
  edge position, full once the edge is ≈ 220 pt down (≈ ¼ screen), then constant. [MEASURED 0.75–1.6 s] — ours: none.
- Inside the sheet the app shows through sharp and undisplaced (no blur); upper part almost unchanged (240 → 234),
  the last ≈ 80 pt above the edge get a white wash (240 → 247–252). [MEASURED 1.77 s] — ours: no wash.
- Bottom edge: thick lens band with large rounded corners; content below is squeezed into a thin line, the side
  edges bend content too (a cell turns bone-shaped near the left edge, 2.9 s); clear rainbow fringes (yellow / cyan /
  pink) along the edge and at the corners; bright rim. [MEASURED visually] — ours: thin band, faint rim, no fringes.
- Flashlight / camera glass buttons ride inside the sheet just above the edge, refracting what is behind.
- The big clock fades in (white) from ≈ ⅓ of the pull; the opaque lock wallpaper replaces the clear glass only at
  the very end (≈ 22.3 s). Closing / partial pulls up: 29–36 s, not analysed yet.
- Measured 2026-11-30 (frames 1.77 s / 2.90 s against 0.1 s without the sheet):
  - bottom corners: radius ≈ 175 px ≈ 58 pt (the straight bottom edge starts ≈ 180 px from the side; 44 px in from
    the side the edge sits 58 px higher — fits a circle of 175 px), i.e. about the display's own corner radius;
  - the sheet's upper part is a faint grey veil (app 240 → 234), the last ≈ 40 pt above the edge brighten slightly
    (245 → 248) before the rim;
  - lens band: app content up to ≈ 27 pt (≈ 80 px) above the bottom edge is displaced — an icon there is stretched
    down towards the edge/corner, content higher up is untouched; along the side edges ≈ 20 pt (≈ 60 px) bend inwards
    (an icon near the left edge turns bone-shaped);
  - in the last ≈ 5 pt at the rim a strongly compressed, mirrored copy of the content just above appears (a text
    row ≈ 40 px tall shrinks to ≈ 10 px) — this is where the fringes are strongest: rainbow (pink / blue / yellow) on
    every contrast edge inside the band, plus a thin yellow-white rim line; outside the band no fringes;
  - flashlight / camera buttons: glass circles ≈ 55 pt, centre ≈ 74 pt from the side and ≈ 73 pt above the bottom
    edge, riding with the sheet; they refract the app below like the band (an icon under one is bent).
  - side edges (both sides identical; tracked the app's card edge, 48 px = 16 pt from the screen side, at five
    sheet lengths, edge at 770 / 1112 / 1630 / 2257 px): content next to the sides is pulled OUTWARD (magnified
    towards the edge) — far above the bottom edge (≥ 300 px ≈ 100 pt) the card edge shows at ≈ 32 px (≈ 11 pt,
    5 pt shift), up to ≈ 2 px on a mid-length sheet; in the corner zone ≈ 100–140 px (35–47 pt) above the bottom
    edge the pull is strongest (card edge at 5–22 px, 9–14 pt shift); in the bottom band (≤ 60 px ≈ 20 pt above the
    edge) it reverses — the card edge appears further IN (37–126 px), part of the compressed mirror at the rim. On a
    short sheet (edge ≈ 570 px) the corner zone covers the whole side: the "S" of the app's large title next to the
    left edge curls into a mirrored, rainbow-fringed hook. [MEASURED frames 1.0–3.7 s at 10 fps]
  - closing / partial pulls (29–36 s): the sheet rises with the NC's own wallpaper below (as implemented); flashlight /
    camera ride with it; the clock moves with the sheet and fades — full while the edge is below ≈ ¾, gone above
    ≈ 40 % (M-NC.clockFrom / clockTo, also used for opening: in from ≈ ⅓).
  - the sheet's bottom corners snap into the phone's own display corners (user): we use the radius the device reports
    (Display/WindowInsets.getRoundedCorner, Android 12+; emulator 85 px), T-NC.corner 58 pt only as fallback.
  - while pulled, the glass clock and the edge lens bend what really lies behind (app / home), crossfading to the lock
    wallpaper with M-NC.cover — like the original (user 11-30).
  Applied 2026-11-30: dimming below the sheet over an app (T-NC.dimMax / dimFull), grey veil + faint wash (the
  measured "wash" was mostly the side lens — corrected), lens on all edges (T-NC.lensSide…), bottom band 27 pt with a
  stronger rim mirror (lensAmount 14 pt), fringes 0.15, corners 58 pt, clock fade with the pull. Lens amounts are
  fitted by eye, not yet checked frame by frame against the video with matching content.

## Volume bar — user's iPhone recordings `ScreenRecording_12-01-2026 17-19-12_1.MP4` (28 s) + `17-23-32_1.MP4` (15 s), 1206 × 2622 @ 60 fps, 3 px/pt

Buttons on the iPhone's left edge; the bar sits beside them. Values in T-VOL / M-VOL (DesignTokens.VolLayout, Motion).

- **First press** [MEASURED 1.0–1.6 s]: a big clear-glass pill grows out of the edge — 47 × 147 pt, 10 pt from the edge,
  white level from the bottom, grey speaker (waves by level, crossed out at 0) at the bottom. Its top = the thin bar's top.
- **Next press** [MEASURED 2.12–2.28 s]: it turns into the thin bar in ≈ 0.17 s — 7.3 × 133 pt, 6 pt from the edge,
  centre at 319 / 874 pt. The speaker disappears.
- **Gone** [MEASURED video 2]: ≈ 0.95 s after the last release it slides back into the edge in ≈ 0.13 s (14.53–14.63 s).
- **Held button** [MEASURED]: a black crescent bulges ≈ 4 pt in from the screen edge at that button (up: 704–952 px,
  i.e. 0.32 × the bar's length above its centre, ≈ 83 pt long) and pushes the bar ≈ 6.3 pt inwards; in ≈ 3 frames,
  out again on release.
- **Held at full / silent** [MEASURED 9.9–11.6 s]: the bar stretches that way while the button stays down — top
  758 → 672 px (+29 pt), bottom −5 pt, i.e. +24 pt longer, and thinner 22 → 12 px (4 pt); approaches over ≈ 1.2 s,
  springs back on release in ≈ 0.4 s.
- **Tap** [MEASURED 16.6–20.2 s]: big pill again with "Volume" above it (left-aligned with it), the screen behind dims
  a little; a drag sets the volume; past the ends it stretches like the Control Center's sliders (user: "same as
  brightness / volume in the Control Center").
- Not measured: how long the big pill stays without a second press; the down button's position (estimated 0.25 × the
  bar below its centre); the glass of the big pill (refraction can't be done in an overlay over other apps — frosted
  tint instead).
- Android: the accessibility service filters the volume keys only while the plugin is loaded
  (FLAG_REQUEST_FILTER_KEY_EVENTS set at runtime); keys injected with `adb shell input` never reach that filter, so
  the emulator is tested with `am start -n …/.MainActivity --ei testvol 24|25 [--ei testvolhold ms]` (debug builds).

### Volume bar — per-frame fits (2026-12-01, every mechanic, least squares on 60 fps edge positions)

| Mechanic | Video segment | Fit (response / damping, start) | Max error |
|---|---|---|---|
| Pill slides out | v1 1.10–1.43 s, left edge 0 → 31 px | 0.35 / 1.0, 0.12 s after the press | 3 px |
| Pill grows (size) | v1 bottom 1045 → 1178 → 1170 px | 0.94 / 0.70 | ≈ 5 px |
| Next press → thin | v1 2.07–2.50 s, right edge 153 → 39 px | 0.43 / 0.90, 70 ms after the press | 22 (sum²) |
| Crescent + push in | v1 2.55 s, 0 → 15 px / 18 → 33 px | 0.25 / 0.85 | 1.1 px |
| Crescent + push out | v1 3.06 s | 0.26 / 0.80 | 0.7 px |
| Level step | v1 3.62 s, fill 958 → 981 px | 0.28 / 0.90 | 0.5 px |
| Bar gives way along the edge | v1 B +9 px (up) / −16 px (down) | ≈ press spring | 1.4 px |
| Held at the end: stretch | v2 11.70 s, top 757 → 672 px | 1.05 / 1.0 (+ level speed carried over) | 3.8 px |
| Release: spring back | v2 11.12 s, top 671 → 757 px | 0.54 / 1.0 | 1.2 px |
| Hide | v2 14.49–14.65 s, whole bar into the edge | 0.68 / 1.0 aimed one width past hidden | 1.4 px |
| Hide delay | v1 9.33 → 10.63 s, single press 11.73 → 13.07 s | 1.3 s after the last release | — |
| Tap → pill | v1 16.84 s, right edge 37 → 177, bottom 1157 → 1202 px | width 0.50 / 0.95, length 0.38 / 0.85 | ≤ 7 px |
| Dragged past the end | v1 18.9–19.4 s | top +14 pt, bottom follows +8 pt, 4 % thinner | — |

Not measurable from the videos: the down button's exact position, the stretch at silent (track empty, assumed
symmetric to full).

### Control Center — per-frame fits (2026-12-01, same method as the volume bar)

| Mechanic | Video segment | Fit | Max error | Before |
|---|---|---|---|---|
| Modules spring back after a flick (hung ≈ 45 pt below) | 11-29 2.47–2.85 s | 0.59 / 0.78 (M-CC-FOLLOW, also the phone over-pull) | 2.4 pt | 0.30 / 1.0 (Duo), 0.36 / 0.86 (phone) |
| Modules settle after a slow pull (from 9 pt above) | 11-29 1.17–1.53 s | 0.42 / 1.0 (M-CC.enterPos) | ≈ 1 pt | no motion |
| Modules sharpen / fade in | 11-29 1.17–1.30 s | ≈ 0.13 s → M-CC-REVEAL 0.2 / 1.0 | — | 0.3 / 0.9 |
| Closing: modules fly up while fading | 11-29 1.70–1.83 s, 0 → −78 pt | M-CC.exitLift 80 pt on M-CC-CLOSE | — | none |
| Closing: background clear again | 11-29 1.75–2.0 s (dock 65 → 124) | 0.25 / 1.0 (M-CC-CLOSE) | — | 0.2 / 1.0 |
| Page change, leading row | 11-26 18:20, 20.85–21.55 s | 0.40 / 0.70 (overshoot 36 pt) | 9 pt | 0.46 / 0.66 |
| Page change, trailing rows | same | 0.59 / 0.875 (overshoot 7 pt) | 5 pt | 0.50 / 0.80 |

Home-screen paging (recording1, 3 throws) fits M-PAGE 0.37 / 0.90 within 3–4 px — unchanged.

### Notification Center — per-frame fits (2026-12-01)

| Mechanic | Video segment | Fit | Max error | Before |
|---|---|---|---|---|
| Sheet opens (camera button tracked) | 11-30 13.40–13.80 s, released ≈ 2200 pt/s | 0.30 / 0.75, overshoots 11–17 pt | 4.2 pt | 0.40 / 0.86 (set by feel) — superseded 12-01 19:51 (no overshoot over the home, below) |
| List pushed out (first card, with scale) | 12-01 00:12 0.98–1.32 s | 0.69 / 1.0 | 2.1 pt | 0.36 / 1.0 |
| List pulled back | 12-01 00:12 8.18–8.88 s | 0.88 / 1.0 | 4.7 pt | 0.36 / 1.0 |
| Stack expands: cards below move 146 pt | 12-01 00:12 9.80–10.4 s | 0.59 / 0.83 | 4.2 pt | 0.40 / 0.86 |
| Stack expands: card fans out of the stack | same | 0.60 / 0.90 | 0.4 pt | 0.36 / 0.90 |

| Sheet opens (flashlight + camera glyphs tracked) | 12-01 19:51: flicks 9.77 / 12.11 / 15.16 / 17.30 s (3400–4700 pt/s) + from rest 7.29 s | 0.35 / 1.0, **no overshoot** in any | 5.2 pt rms | 0.30 / 0.75 (29.9 pt; overshot 15 pt) |
| Sheet falls back (released at rest below the threshold) | 12-01 19:51 2.23 s (0.44), 4.77 s (0.47) | 0.35–0.36 / 1.0 = M-NC-CLOSE (0.37 / 0.96: 9.4 / 5.2 pt) | 8.8 / 5.0 pt | — |
| Open threshold at rest | 12-01 19:51: 0.44, 0.47 fall back, 0.63 opens | 0.55 (midpoint of the bracket) | — | 0.45 |
| Stack collapse (Show less): cards below move up while it folds | 12-01 00:12 11.69–12.18 s (Instagram card, 146 pt, 120 fps) | 0.55 / 0.88 | 1.2 pt | moved only after the fold settled (≈ 0.7 s later) |
| Card back from Options / Clear | 12-01 19:51 29.6–29.9 s (text edge per frame, 201 pt) | 0.46 / 0.84 | 0.68 pt rms | 0.2 / 0.95 (M-SWIPE.snap) |
| Sheet closes (home indicator on the sheet's bottom tracked, 4 quick closes, from the release with its velocity) | NC recording 11.84 / 14.32 / 16.04 / 18.04 s, ≈ 4000 pt/s | 0.37 / 0.96 (single 0.34–0.37 / 0.95–1.0) | 1.06 pt rms | 0.38 / 0.95 (1.9 pt) |

Not fittable from the recordings: the flick velocity threshold (M-NC.flick); the card settling INTO the Options / Clear
position (its text leaves the screen)
(finger-driven the whole time in 12-01 00:12 14–21 s — needs a recording with a quick release).

### Home screen — per-frame fits (2026-12-01)

| Mechanic | Video segment | Fit | Max error | Before |
|---|---|---|---|---|
| App opens: window height / vertical centre / width | recording1 23.69–24.0 s (Photos) | 0.26 / 0.18 / 0.26, critical | ≈ 10 pt (home blurs behind, coarse) | 0.30 / 0.15 / 0.26 |
| Edit mode reflow (icon back to its slot) | 10-14 19:50 39.52–39.80 s (Watch) | 0.42 / 0.85 | 1.3 pt | 0.40 / 0.90 |
| Folder open / close | recording1 (earlier fit) | 0.34 / 1.0 | < 1 pt | unchanged |
| Minus badges appear (edit mode) | recording1 19.38–19.70 s (diameter per frame) | 0.33 / 1.0 | 0.73 pt rms | 0.30 / 0.8 |
| App Library category collapse | recording2 18.55–18.74 s (group width from its icons) | 0.29 / 0.96 | 6.9 pt | 0.32 / 1.0 kept (7.1 pt, within the noise) |
| App Library A–Z list settle | recording2 11.41–12.2 s (search field rim, 155 → 90 pt) | 0.47 / 1.0 | 0.29 pt | 0.5 / 1.0 (0.62 pt) |
| Search pill → field morph (width) | recording5 4.09–4.45 s (capsule edge, 120 fps source) | 0.43 / 0.88, 60 → 350 pt | 5.7 pt | 0.3 / 0.9 (10.3 pt) |
| Minus badges disappear (leaving edit mode) | recording1 22.96–23.17 s | same as appear (0.34 / 1.0) | 0.085 of the size | unchanged (0.33 / 1.0) |
| Lock flashlight / camera grow while held | NC recording 20.77–21.4 s (width per frame) | 0.31 / 0.56, rest 93.3 pt (×1.59), peak 97.3 | 1.0 pt | 0.3 / 0.7, ×1.65 |
| Lock flashlight / camera release | NC recording 21.81–22.4 s | 0.26 / 0.48 (undershoot to 53 pt) | 1.0 pt | same spring as grow |
| Home blur + dim on app open / close | recording9 2.77 / 3.34–3.71 s | blur 0.63 / 1.0 (σ 38 pt), dim 0.36 / 1.0 (46 %), open 0.13 | 1.3 pt / 0.014 | 0.45, 12 pt σ, no dim, off |

Not fittable yet: the app window's flight on closing (Android animates it, not us); search open / close (M-SEARCH,
M-SEARCH-CLOSE, recording1 / 3) could not be re-checked with whole-screen matching — the home is blurred while it moves
and the cancels are finger-driven to the end, so the earlier fits stay, picking up / dropping an icon in edit mode (finger covers the icon in
10-14 19:50; needs a recording with a slow, clear drop).

## App open / close — home blur and dimming (recording9, fitted 2026-12-01)

> **Switched off again (2026-12-02, user):** blurring + darkening the home on app open / close made the open stutter on the phone (a full-screen blur re-rendered every frame while the app was starting); the measured values below stay for reference. The open animation is the earlier one again: the app grows out of the icon, the home stays sharp.

Frame by frame (59.3 fps) at the first open/close (2.77 / 3.34 s): blur σ, brightness and zoom fitted per frame against
the sharp home (zoom = none). Close: σ 38 pt from the start of the close, critically damped 0.63 s (rms 1.3 pt);
brightness ×0.54 → 1 on 0.36 s (rms 0.014). Open: only 4 frames visible beside the card — darkening rises on ≈ 0.13 s.
Ours vs video (blur σ / brightness): 3.442 s 28.4 vs 30 / 0.70 vs 0.67; 3.509 s 19.5 vs 20 / 0.86 vs 0.87; 3.644 s 7.7 vs 8 /
0.98 vs 0.98. M-HOME-RETURN-BLUR / -DIM, M-APP-OPEN [MEASURED]; enabled (was off, waiting for this recording).


### Notification Center: home behind the sheet — user's iPhone recording 12-01 23:13 (21 s, 6 pulls, 60 fps)

Home visibility in the icon area (projection between the home frame and the open lock screen) next to the sheet's
camera button per frame. While the finger pulls, the home stays visible through the clear sheet (0.63–0.9: only the
sheet's tint and clock over it — no fade with the pull). As soon as the finger releases to open, it is gone within
≈ 2 frames (0.9 → 0.2 → 0.12) wherever the sheet is (edge 270 pt above rest at 1.05 s, 550 pt at 3.80 s, 220 pt at
19.05 s); the lock wallpaper fills the sheet while it springs down. → M-NC.coverFade 33 ms from release (show()),
replacing the 0.31 s fade after arriving (fitted on 11-30 13.48 s, which mixed the sheet's edge into the region).

Frame by frame (same recording, model frame = a·zoom(home, s about the screen centre) + (1 − a)·lock, fitted per frame,
4 pulls agree): after release the home inside the sheet zooms out towards the viewer while fading — scale 1 → 1.07 →
1.33 → 1.75 → 2.15, alpha 1 → 0.63 → 0.25 → 0.15 → 0 in the first four 60 fps frames; below the sheet's edge the home
stays as it is. → M-NC.homeOut (120 ms), homeOutTau 30 ms (alpha = e^(−t/τ)), homeOutScale 1.15 at 67 ms with
scale − 1 ∝ t^1.8 (ours per frame: 1.09 / 1.32 / 1.68 / 2.15, alpha 0.57 / 0.33 / 0.19 / 0.11).

## Lock Screen and notifications

- Display As (Count / Stack / List) and Scheduled Summary follow the original's Settings › Notifications [from memory, not measured]. Liquidy keeps List as its default (the layout it had); the original's default is Stack.
- The summary snoozes a chosen app's notifications with Android until the next delivery time (the same way "Mute" does), so Android may still play their sound when they are posted. Calls, alarms, reminders, directions and ongoing ones pass. The delivered ones share one stack. Default times 8:00 and 18:00 [ESTIMATED].
- Photo Shuffle: chosen photos; changes each opening, hourly or daily. The original also changes on tap; not built.
- Focus link: one Lock Screen, shown while Do Not Disturb is on (Android's counterpart of a Focus); the earlier one comes back afterwards.
- Depth Effect (subject in front of the clock) is not built: it needs on-device subject segmentation, which Android does not ship without an extra library.

## Phones larger than 402 × 874 pt

- Seen on a Pixel 9 Pro (427 × 952 dp): the grid stuck to the left with a wider right margin, because columns and rows had fixed positions. Columns now spread so both side margins stay equal (up to 60 pt extra), rows spread by up to 12 pt each; widgets follow. Icons keep their size [ESTIMATED from the original's larger models].

## Finishing

- Holding Flashlight, Timer or Camera in the Control Center offers choices, as a card in the middle (the original grows the control itself). Focus has its own list, see "Focus modes".
- The output button opens Android's output switcher (Android 14+), else the volume panel.
- Screen Time widget: today's time from usage events. StandBy: an Android screen saver (Settings › Display › Screen saver) with widget, photo and clock pages side by side, faces above one another, red 22:00–6:00, a tap leaves; all sizes T-STANDBY [ESTIMATED].
- A phone that reports more than 440 × 956 dp (small "Display size" setting, seen on a Pixel 9 Pro: 512 × 1142) is scaled up to the original's largest model (up to 125 %), so icons, dock and spacing keep their proportions.
- Clear / Tinted: an icon whose plate cannot be removed is masked by contrast against its most common brightness, so it is not a blank or pale square [ESTIMATED].
- Dark / Clear / Tinted take an adaptive icon's foreground layer as the motif. Seen on real apps before: a white figure on black came out inverted, a white drawing on a light plate nearly vanished.
- Depth Effect: DeepLab v3 (TensorFlow/MediaPipe model, Apache-2.0, `app/src/main/assets/depth_subject.tflite`) run on the device with LiteRT (Apache-2.0); people, animals and vehicles only, mask sharpened with a guided filter; drawn over the clock for photo wallpapers, switchable in the editor. Thresholds [ESTIMATED].
- Weather and Astronomy lock-screen wallpapers: drawn in code (SkyWallpapers.kt). Weather follows the app's Open-Meteo data; Astronomy shows the Moon's mean phase, the planets' mean longitudes (not their exact positions) or stars. Looks [ESTIMATED].
- Shortcuts widget (ShortcutsWidget.kt): shows apps' own shortcuts, most used apps first; unlike the original you can't choose them yet. Layout [ESTIMATED].
- Notes widget (NotesWidget.kt): the launcher's own notes, plain text. Layout [ESTIMATED].
- Spatial photos: with Depth Effect on, tilting the phone moves the cut-out subject a few dp against the photo (TiltParallax.kt). The original builds a 3D scene; this is two layers. Values [ESTIMATED].
- Units (Units.kt): temperature and wind speed, Automatic follows the region. Wind is shown by the lock screen's Wind widget.

## Wallpaper options, Extend, numerals and photo styles (2026-12-23)

- Wallpaper options button in the edit view (photo wallpapers) at the measured place (332 / 710 pt): Depth Effect and Extend. Menu layout [ESTIMATED]; it replaces the Depth Effect capsule.
- Extend [SOURCED: MacRumors / 9to5Mac 2026, the original generates new content with Apple Intelligence]: ours shows the photo's whole width, moved down for the clock, and carries its top and bottom rows outwards, softening them. No generative model. Placement [ESTIMATED].
- Numerals (the globe in Font & Colour, seen 113 s of the 11-30 recording): 15 systems, digits from Android's fallback fonts; Rails falls back to Sans. The exact list and order of the original were not measured.
- Photo styles "Retro Illustration" and "Animation" (names from Image Playground [SOURCED: 9to5Mac]) as photo variants: on-device filters, not generated pictures [ESTIMATED]. Making a wallpaper from a text description is not built: it needs an image-generation model or an online service.
## Stocks, News and Contacts widgets

All dimensions and colours are [ESTIMATED] (design/DesignTokens.kt); nothing was measured against the original.
Data: Stocks from Yahoo Finance's public chart and search endpoints (no key, unofficial, may change),
News from Global Voices (CC BY; language edition where there is one) or an RSS/Atom feed the user enters (Google News was dropped: its feed is for personal, non-commercial readers only), Contacts from the starred entries of the address book.
Own widgets sit under the home screen's gesture layer, so their tappable parts register in `ui/widgets/WidgetTaps`.
- Removing a widget right after adding it (nothing moved since) restores the pages, so apps it pushed to the next page come back. A choice for this launcher; not measured on the original.

## Timer ruler and large connectivity (2026-12-24, not yet tried on a phone)
From the iOS 27 review video (youtube.com/watch?v=GngAGGNcT7U, 6:00 to 6:55; a filmed phone, so ±2 pt).
- **Timer** [MEASURED]: tapping the control opens a black panel at the top: minute ticks 8.8 pt apart under a fixed pointer,
  numbers every 5, ticks up to the chosen minute bright and the rest dim, "Start Timer" left and the time right. Holding the
  control still offers the presets. Springs, flick distance, the range up to 180 minutes: [ESTIMATED]. Code: `TimerPanel.kt`.
- **Connectivity 4 × 4** [MEASURED]: in edit mode it resizes to two columns of four capsules inside the grid. Ours holds the
  same eight switches as the expanded panel. Code: `ConnectivityWide`.

## Search or Ask (2026-12-24, not yet tried on a phone)
From the iOS 27 review video (youtube.com/watch?v=GngAGGNcT7U, 9:08 to 9:40; a filmed phone, so ±3 pt). Code: `ui/search/AskPanel.kt`.
- Pulling down from the top **middle** no longer brings the Notification Center: a dark glass field grows out of the island,
  the suggested apps sit in a card below it, the keyboard is up, and the home screen stays sharp behind. Top left still opens
  the Notification Center and top right the Control Center. Phone style only. [MEASURED] sizes and timing.
- The results while typing are the ones of search, on a dimmed background: the video does not show them. [ESTIMATED]
- Swipe down lower on the home screen is still search.

## Battery symbol (2026-12-24, not yet tried on a phone)
From the iOS 27 review video at 4:43 (old and new side by side, percentage off): the outline with a smaller fill inside is
gone. The symbol is one solid capsule whose charged share is opaque. [MEASURED] shape; the faint empty part (40 %) is [ESTIMATED]
because the filmed phone was at 91 %. Own status bar only (`IosStatusBar`).

Also from the video (7:25): the reception bars have fully round ends, a gap of a good half bar and heights of
0.39 / 0.56 / 0.75 / 1. [MEASURED] on the Control Center's cellular tile; the status rows, the tile glyph and the island's
battery use the same shapes.

Before Searching (video 9:35 to 10:05) also has "Suggest App Shortcuts" and "Show Recent Searches", both off on the new
phone. Built in `ui/search/BeforeSearching.kt`; where the rows sit is [ESTIMATED], the video does not show them switched on.

## Lock screen on wake (2026-12-24, not yet tried on a phone)

Settings › Appearance "Show on Wake" (off by default, needs the accessibility service and the Notification Center). At
screen off the service starts `ui/lock/LockScreenActivity` (showWhenLocked), which shows the Notification Center already
down. Android keeps the lock: swipe up = `requestDismissKeyguard`. While locked (`data/LockScreen`): no card actions,
replies or editing; opening anything asks to unlock first; the camera is Android's secure camera; only the flashlight
switches. Without "Show Previews While Locked" (default) notifications show only their app, calendar / reminders / notes /
screen time widgets only their name; VISIBILITY_SECRET notifications never show. Skipped during calls.

## Shake alert (2026-12-24, not yet tried on a phone)
Video 4:19 to 4:23, a filmed phone (±4 pt): card ≈ 270 pt wide, capsules ≈ 42 pt high with 7 pt between them, 14 pt side
padding; the lone title is in the regular weight, about 30 pt below the card's top. [MEASURED] These are the `T-ALERT` sizes, so
the delete dialogs follow. The title names the thing moved ("Undo Move App" / "Undo Move Widget"). With only one way to go
the alert is "Cancel | Undo" side by side (4:08); once a redo exists too, the three capsules are stacked.

## Search engine choice (2026-12-24, not yet tried on a phone)

Settings › Search: Google (default), Yahoo, Bing, DuckDuckGo, Ecosia, the original's list as remembered (not checked
against a source). Web rows and, when switched on, suggestions go only to the chosen engine; Yahoo has no suggestions.

A countdown that has just been started opens the island by itself for ≈ 3.5 s (pause and X on the left, time on the right),
then it collapses (review video 6:22 to 6:28, `M-ISLAND.started`). [MEASURED] ±1 s.

## Liquid Glass settings preview (2026-12-24)
From the review video at 27:28: a light card with title, subtitle and text on top and the picture below, the round button and
search field lying on the picture (≈ 40 pt high). [MEASURED] on a filmed phone, ±4 pt.

## Month calendar widget (2026-12-24, not yet tried on a phone)

`ui/widgets/MonthWidget.kt`: month and year in red, the current week on a band, today in a red circle; medium and large
have arrows, a tap on the title returns to this month. From the original's video (youtube GngAGGNcT7U, ~3:10), sizes
estimated.
## Control Center page indicator (2026-12-24)
Review video around 6:28: in place of plain dots, a heart marks the first page and an antenna the page with the large
connectivity module; a note for the big player's page is the original's usual sign [ESTIMATED, not seen in this video].
Glyphs ≈ 13 pt (`T-CC.PAGE_GLYPH`). [MEASURED] on a filmed phone, ±2 pt.

## Look and feel pass on the user's Pixel (2026-12-24)
- Glass over a detailed wallpaper showed hard streaks around every edge (dock, search pill, icons): the lens stretches a thin
  ring of the picture across the edge zone. The fast wallpaper glass now averages 7 samples along the edge there
  (`T-GLASS.smear`, [ESTIMATED]; checked by computing the lens on the phone's screenshot, not yet on the phone).
- On phones wider than 402 pt the grid columns spread but the dock icons did not. The dock pitch now grows by the same
  amount (review video 2:46: dock icons stand nearly under the grid columns) [MEASURED] filmed phone.

## Opening an app and swiping home on the user's Pixel (screen recordings, 2026-12-24)
- Without the Animation Module the window faded in from the middle of the screen (thumbnail scale-up). It now uses the plain
  scale-up from the icon's rect. Not yet checked on the phone.
- Swiping home, the system's icon surface showed the app's plain icon on a white plate, which then jumped to the glass icon.
  Icons drawn on glass now get no surface: the window shrinks onto the real icon. Not yet checked on the phone.
- Also seen, not changed: the Home Screen's icons are missing for the first part of the swipe home (only wallpaper) and fade in
  near the end. The recording does not show whether the launcher or the system causes this.
## Assistant on the phone (2026-12-24)

Not measured from the original: this is Liquidy's own stand-in for the system assistant. Layout values in `AskLayout` are [ESTIMATED].

- Model: Gemma 4 E2B (2.6 GB) or E4B (3.5 GB), Apache-2.0, from huggingface.co/litert-community, pinned to a revision and checked against its SHA-256. Downloaded by Android's download manager over Wi-Fi only.
- Runtime: LiteRT-LM 0.19.1, GPU first, processor as fallback. Loaded for the first question, dropped one minute after the panel closes.
- Tools: open an app (not locked, hidden or excluded ones), timer, alarm; with the switches on also Wikipedia, Open-Meteo weather and a web search (Brave with the user's key, or the user's SearXNG over https).
- Text from the internet can try to give the model orders, so after a lookup no action runs for that question.
- Other assistant apps only take text; they return no answer, so they are offered as a button that hands the question over.
- Not yet tried on a phone: loading the model, speed, memory use and whether it picks the right tool.

## Tweaks (Settings › Tweaks, data/Tweaks)

Not part of the original: customizations iPhone jailbreaks were known for, all off by default. Own code and artwork, no root.

- Page effects (M-TWEAK-PAGE, `ui/home/PageEffects.kt`): Barrel, Cube, Cube Inside, Stack, Spin, Flip. Angles [ESTIMATED].
- Scrolling dock (normal style): up to 8 apps, four visible (T-TWEAK-DOCK), snaps to an icon (M-TWEAK-DOCK). Icons stored
  in the layout as usual; turning it off moves the extra ones to the home screen.
- Gestures: double tap on an empty spot, swipe up, swipe down (T-TWEAK-SWIPE). Lock screen, screenshot and recent apps
  go through the accessibility service.
- Theme: hide names / badges / search pill, clear dock, own carrier name (Control Center).

Own additions after classic jailbreak tweaks (no tweak code or artwork), none measured on a reference:
- Endless pages (normal style): paging wraps from the last page back to the first, Today View and App Library included.
- Icon swipes: swiping up on an app icon shows its notifications and shortcuts, swiping down the apps kept under it.
- Grid (normal style): 4×6, 4×7, 5×6 or 5×7 with the icon size unchanged and tighter pitches.
- Apps on the lock screen: the two bottom buttons can be any app (hidden apps are not offered); opening goes through unlock, locked apps ask again.
- Folders inside folders: one level. A folder held over another goes into it; tapping it changes the open panel's content and closing steps back out. The inner folder is drawn as a pale tile with its mini grid (not glass).

## Home Screen layout checked against the official iOS 27 product picture (2026-12-24)
apple.com/os/ios, hero phone picture (280 × 572 px, straight on; measured only, not stored or bundled). Icon size, column and
row pitch, side margin, label position, widget size and gap, dock height, side inset and icon pitch, and the gap from the
Search pill to the dock all agree with the tokens to about 1 pt; the pill measures ≈ 76 × 30.5 pt (token 78.7 × 30). No
value changed. [MEASURED] ±1.5 pt.

## Glass edge (2026-12-24)
apple.com/os/ios, the close-up of a glass toolbar capsule (≈ 3 px per pt; measured only, not stored or bundled). The very
edge is a dark hairline ≈ 0.5 pt all around: the background darkens by 0.35–0.53 at the sides and 0.13–0.22 at top and
bottom, with the bright rim directly inside it. Before, we darkened only the sides, at 0.12 over 1.33 pt (T-GLASS.edge,
T-GLASS.rimDark, T-GLASS.rimDarkTop). [MEASURED] from one picture of a light-appearance toolbar.

**Island beside Android's timer chip** (2026-12-24, [MEASURED] on a Pixel 9 Pro screenshot): over an app the compact island covered about 4 dp of the chip, so its two halves are 46 pt wide there for timers and calls (T-ISLAND.chip).
## Control Center glass (2026-12-24)
The tiles now use the folders' glass (lens, light rim, dark hairline) instead of a flat white veil. Their backdrop can't be
sampled live cheaply, so one picture is taken as the panel appears (home screen: our own layers; over other apps: the
accessibility service's screenshot, taken when the finger lands) and blurred by T-CC.blur (`GlassStill`). Secure windows
give no picture and keep the flat fill. Checked in a render; not yet on a phone.

## Glass fixes from the phone check (2026-12-24)
Over a light app the Control Center turned pale grey. The dim now grows until what lies behind is at most
`T-CC.maxBack` bright ([ESTIMATED]). The lock screen buttons and the notification list's header buttons use the
cards' glass instead of a faint fill with an edge.

## Home Screen behaviour checked against the iPhone User Guide (iOS 27), 2026-12-24
Source pages under support.apple.com/guide/iphone/ [SOURCED: behaviour only, not looks]:
- `organize-your-apps-in-folders-iph822ece7dd`: touch and hold a folder, tap Rename.
- `add-edit-and-remove-widgets-iphb8f1bf206`: touch and hold a widget, tap Edit Widget (Edit Stack for a Smart Stack).
- `move-apps-and-widgets-on-the-home-screen-iphd2fc8ce30`: Reset Home Screen Layout removes folders and arranges
  downloaded apps alphabetically after the preinstalled ones. That widgets go too and the confirm wording are [ESTIMATED].
- `find-and-use-your-apps-in-app-library-iph87abad19a`: new apps "Add to Home Screen" or "App Library Only".
- Same page: "Show in App Library" puts notification badges on apps there, off by default. Touch and hold an app
  there until the icons jiggle and it moves to the Home Screen. Badges are on large icons, category and list, not the
  small cluster icons [ESTIMATED]. The hold time is M-CTXMENU.toEdit [ESTIMATED].

## Two documented gestures (2026-12-24)
iPhone User Guide: "Use and customize Control Center" (swipe through the icons on the right edge to jump between groups)
and "Perform quick actions" (touch and hold an app too long before choosing and all apps begin to jiggle;
`M-CTXMENU.toEdit` delay [ESTIMATED]). Both added.

## Matching what is documented (2026-12-24)
Rule from the user: copy only what the original does. Removed: the extra Control Center dim over light pictures (no
source; white text is now hard to read over white, to be captured). Added: the little circle under the page icons while
editing starts a new group (iPhone User Guide, "Use and customize Control Center"); a touched tile's glow reaches its
neighbours (WWDC25 session 219; reach and strength [ESTIMATED]); swiping across the Dynamic Island moves between
activities (User Guide, "Dynamic Island"). A third island bubble is not drawn: no source shows its place.

## Island: what Apple documents (2026-12-24)
- [SOURCED] Swiping up on an incoming call's banner declines it (iPhone User Guide, "Answer or decline incoming calls"). Done for the expanded call while it rings; threshold M-ISLAND.decline is [ESTIMATED].
- [DERIVED] The call banner no longer closes by itself after M-ISLAND.alert while the call rings (the guide has you answer or tap from that banner; it names no timeout).
- [SOURCED] Changed text in a Live Activity blurs over into the new text (Apple, "Animating data updates in widgets and Live Activities"). Duration M-ISLAND.text and the blur radius are [ESTIMATED].
- Searched and not found (still guesses): island spring values, how long an alert or a banner stays, the call card's layout, swiping an activity away, and how Control Center stays readable over a white app.

## Focus modes (2026-12-24)
- [SOURCED] Tapping the Control Center's Focus control lists the Focuses; tapping one turns it on and ends another; ⋯ picks an ending such as "For 1 hour" (iPhone User Guide, "Turn on or schedule a Focus on iPhone").
- [SOURCED] The Lock Screen's Focus button offers Do Not Disturb, Personal, Sleep and Work. A linked Lock Screen appears when its Focus is on, and choosing that Lock Screen turns the Focus on (iPhone User Guide, "Link a Focus to your Lock Screen").
- Android: Do Not Disturb is Android's own. Personal, Sleep and Work are modes Liquidy adds (AutomaticZenRule); they need "Do Not Disturb" access. An app can switch only the modes it added, so Android's Bedtime or Driving mode cannot be chosen and shows as Do Not Disturb. Each mode's people and apps are set in Android's mode settings.
- Not built: custom Focuses, "Until I leave this location", schedules, a Home Screen page set per Focus. "Until this evening" (19:00) and the look of the lists are [ESTIMATED]; the glyphs are Material icons.

## Lock Screen and Search checked against the iPhone User Guide (iOS 27), 2026-12-24
Pages under support.apple.com/guide/iphone/ [SOURCED: behaviour only, looks and distances are ours]:
- `access-features-from-the-lock-screen-iphcd5c65ccf`: swipe left on the Lock Screen opens the camera; swipe up from the
  middle shows earlier notifications (so it no longer unlocks); Show Previews is Always / When Unlocked / Never.
- `wake-unlock-and-lock-iph5a0b5b9c5`: swipe up from the bottom unlocks.
- `create-a-custom-lock-screen-iph4d0e6c351`: swipe up on a Lock Screen in the gallery, trash, Delete This Wallpaper.
- `search-on-iphone-iph3c511548`: × in the search field starts a new search; Search can be taken off the Home Screen.
Camera swipe distance (T-NC.cameraSwipe) and the delete button's look are [ESTIMATED].

Documented but not built: swipe right for widgets, Control Center and swipe-down Search on the Lock Screen, the Allow
Access When Locked switches, pinching notifications to change the layout (the guide gives no direction), quick actions
(timer, Focus) in Search.
## App switcher (2026-12-24)
- [SOURCED] It shows the open apps; you swipe right to browse, tap one to return to it, and swipe an app up to quit it (iPhone User Guide, "Switch between open apps on iPhone" and "Quit and reopen an app on iPhone").
- [ESTIMATED] Card size, spacing, no overlap, icon and name above the card, dimmed blurred wallpaper, tap beside the cards to leave, and M-SWITCHER.
- Android: the swipe up and pause from the bottom edge belongs to the system and cannot be taken over, so Liquidy's opens with a swipe up on the lower quarter of the Home Screen (or the "Recent apps" gesture action). Other apps' tasks and pictures need Shizuku (IActivityTaskManager as the shell user); without it Android's own switcher opens through the accessibility service.
- Privacy: off by default; pictures are held in memory while the switcher is open and dropped when it closes or the home screen is left. Stand-in snapshots (apps that block screenshots) are not shown. Hidden apps are left out, locked apps get no picture and ask to be unlocked. This lock only covers Liquidy: Android's own switcher still shows them.


## What the Lock Screen reaches, 2026-12-25

iPhone User Guide (iOS 27), access-features-from-the-lock-screen-iphcd5c65ccf: swipe right for widgets, swipe down for
Search, swipe down from the top-right corner for Control Center, and "Allow Access When Locked" decides which of them are
reachable. [SOURCED]

- Our choice, not Apple's: Today View, Search and Control Center start switched off.
- Search on the Lock Screen offers apps and the calculator only, and opening an app asks to unlock. Contacts, files,
  photos, settings and shortcuts stay behind the unlock (our caution).
- Today View on the Lock Screen draws the launcher's own widgets with their content, to look at. Android's widgets belong
  to the Home Screen's widget host and are left out (our limit).
- With notifications in the list, a drag down on them still pushes the list down (measured earlier), so Search is pulled
  from above the list, or anywhere when there is none. How the original splits these two is not documented. [ESTIMATED]
- Android keeps pulls that start in its status bar.

## Notification Center, Control Center and widgets against the iPhone User Guide (iOS 27), 2026-12-25

- view-and-respond-to-notifications-iph6534c01bc and change-notification-settings-iph7c3d96bab: "Pinch the notifications
  on the Lock Screen to change the layout" (count, stack, list). [SOURCED] Direction is not stated: fingers together for
  more compact is a guess; the 0.75 threshold (M-NC-PINCH) is [ESTIMATED].
- use-and-customize-control-center-iph59095ec58: the power button is touched and held until it vibrates. [SOURCED] A tap
  no longer opens anything. The menu that follows is Android's (no slider).
- add-edit-and-remove-widgets-iphb8f1bf206: a Smart Stack can be added from the widget gallery. [SOURCED] What a new one
  holds (weather, calendar, reminders), its gallery glyph and its place in the list are our choice.
- Not matched: muting an app keeps the original's notifications in Notification Center, ours are snoozed with Android and
  come back afterwards (a listener cannot silence another app). Disconnecting Wi-Fi without turning it off is not open to apps.
