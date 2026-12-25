package io.github.janhurn9400.liquidy.motion

import io.github.janhurn9400.liquidy.tuning.tunable

/**
 * All animation parameters. Every value refers to its ID in docs/RESEARCH.md §3.3.
 * No animation value may live in UI code — only here.
 */
object Motion {

    // M-NC-PINCH — pinch on the Lock Screen's notifications changes the layout once the fingers' distance has changed to
    // this share (or its inverse when spreading). [ESTIMATED]
    val ncPinch = tunable("M-NC-PINCH.ratio", "Pinch changes the layout from", "Motion", 0.75f, 0.4f, 0.95f, "×")

    /** M-PAGE.clamp — back onto the last page after pages went away. [ESTIMATED] */
    val pageClamp = androidx.compose.animation.core.spring<Float>(1f, 380f)
    /** M-NOTES.sheet — the Notes sheet comes and goes. [ESTIMATED] */
    val notesSheet = androidx.compose.animation.core.spring<Float>(0.85f, 500f)

    // M-PAGE — page settle. [MEASURED] 4 swipes: response 0.32–0.38 s, ζ 0.89–0.92
    val page = iosSpring("M-PAGE", "Page settle", response = 0.36f, dampingFraction = 0.90f)

    // M-PAGE-THRESH — page change from this finger velocity or this offset. [ESTIMATED]
    // 300 → 120 pt/s: on the iPhone a short little flick already changes the page (user 10-18, real phone vs. iPhone)
    val pageFlingVelocity = tunable("M-PAGE-THRESH.velocity", "Page change from velocity", "Motion", 120f, 50f, 1500f, "pt/s")
    val pageDistanceFraction = tunable("M-PAGE-THRESH.distance", "Page change from offset", "Motion", 0.5f, 0.2f, 0.8f, "×width")

    // M-RUBBER — rubber band at the first/last page edge: (x·d·c)/(d + c·x). [SOURCED] UIScrollView c = 0.55
    val rubberBandC = tunable("M-RUBBER.c", "Rubber band constant", "Motion", 0.55f, 0.1f, 1.0f)
    /** M-RUBBER for a finger travel [x] over a dimension [d] (same unit): (x·d·c)/(d + c·x). */
    fun rubberBand(x: Float, d: Float): Float { val c = rubberBandC.value; return (x * d * c) / (d + c * x) }

    // M-FLICK — a swipe up shorter than this (ms) and at least this long (pt) also counts by its average speed: a quick
    // flick can end before the velocity tracker has enough samples and then reads as 0. [ESTIMATED]
    val flickWindow = tunable("M-FLICK.window", "Short swipe counts by its average", "Motion", 250f, 50f, 600f, "ms")
    val flickMin = tunable("M-FLICK.min", "Shortest flick", "Motion", 24f, 8f, 80f, "pt")

    /** Speed (pt/s, positive = down) to judge a swipe that moved [dyPt] in [millis], the tracker having read [tracked]. */
    fun releaseVelocity(tracked: Float, dyPt: Float, millis: Long): Float {
        if (millis <= 0L || millis > flickWindow.value || kotlin.math.abs(dyPt) < flickMin.value) return tracked
        val average = dyPt * 1000f / millis
        // a tracker pointing the other way saw the finger turn back: believe it
        return if (tracked * average >= 0f && kotlin.math.abs(average) > kotlin.math.abs(tracked)) average else tracked
    }

    // M-PUSH — navigation push like the original's Settings app [MEASURED] user's iPhone recording 2026-11-26
    // (Settings › General, 1.83–2.22 s): the new page slides in from the right, very fast at first with a long soft
    // tail (≈ 55 % after 50 ms, 90 % after 150 ms, at rest after ≈ 330 ms — an exponential ease-out; user: felt too fast,
    // the recording likely drops early frames → 500 ms, ease 4.5); the old page does
    // NOT fade, it moves ≈ ⅓ to the left and dims slightly; the new page casts a shadow onto it. Back = the reverse.
    val pushMs = tunable("M-PUSH.ms", "Push duration", "Motion", 500f, 100f, 800f, "ms")
    val pushEase = tunable("M-PUSH.ease", "Push ease-out steepness", "Motion", 4.5f, 1f, 12f)
    val pushParallax = tunable("M-PUSH.parallax", "Covered page moves", "Motion", 0.3f, 0f, 1f, "×")
    val pushDim = tunable("M-PUSH.dim", "Covered page dims", "Motion", 0.1f, 0f, 0.5f)
    val pushShadow = tunable("M-PUSH.shadow", "Edge shadow of the top page", "Motion", 0.12f, 0f, 0.5f)
    val pushShadowW = tunable("M-PUSH.shadowW", "Edge shadow width", "Motion", 14f, 0f, 60f, "dp")

    // M-GLASS-PULL — Liquid Glass under the finger (user, iOS 27): a soft white shimmer where the finger is; moving the
    // finger stretches the glass along the pull while it stays almost in place; springs back with a small wobble.
    // [ESTIMATED] from the user's description (first try moved it far too much), to be checked against a recording
    // Duo simulator 2026-11-26 (search button dragged in a 150 pt circle) + user: only along x/y (no tilt), the edge
    // opposite the finger stays put, the icon inside never stretches. The first values (≈ +24 % at 250 pt, measured
    // on a drag far outside the button) were "far too much" on the device → much weaker [ESTIMATED]
    val glassPullStretch = tunable("M-GLASS-PULL.stretch", "Glass stretch at most", "Motion", 0.12f, 0f, 1f, "×")
    val glassPullRange = tunable("M-GLASS-PULL.range", "Glass stretch: half at", "Motion", 120f, 10f, 400f, "pt")
    val glassPullThin = tunable("M-GLASS-PULL.thin", "Glass gets thinner across", "Motion", 0.3f, 0f, 1f, "×")
    val glassPullBack = iosSpring("M-GLASS-PULL", "Glass springs back", response = 0.4f, dampingFraction = 0.6f)
    val glassGlowAlpha = tunable("M-GLASS-PULL.glow", "Glass shimmer under the finger", "Motion", 0.35f, 0f, 1f)
    val glassGlowRadius = tunable("M-GLASS-PULL.glowR", "Glass shimmer reach (× size)", "Motion", 0.8f, 0.2f, 2f, "×")
    val glassGlowIn = tunable("M-GLASS-PULL.glowIn", "Glass shimmer in", "Motion", 120f, 0f, 500f, "ms")
    val glassGlowOut = tunable("M-GLASS-PULL.glowOut", "Glass shimmer out", "Motion", 350f, 0f, 1000f, "ms")

    // M-PRESS — icon dimming on touch down: immediate (≤ 1 frame). [MEASURED]
    val pressInDelay = tunable("M-PRESS.delay", "Dimming – delay", "Motion", 0f, 0f, 200f, "ms")
    // M-PRESS-CANCEL — fade back without launching the app. [ESTIMATED]
    val pressOut = iosSpring("M-PRESS-CANCEL", "Dimming back", response = 0.25f, dampingFraction = 1.0f)

    // M-PILL — "Search" ↔ page dots. [MEASURED] crossfade ≈ 0.15 s, dots stay ≈ 0.5 s after settling
    val pillCrossfade = tunable("M-PILL.fade", "Pill crossfade", "Motion", 150f, 0f, 600f, "ms")
    val pillDotsHold = tunable("M-PILL.hold", "Keep dots", "Motion", 500f, 0f, 2000f, "ms")

    // ── Phase 2: edit mode ──────────────────────────────────────────────────
    // M-LONGPRESS — hold time until edit mode. [ESTIMATED] UIKit context menu ≈ 0.5 s
    val longPress = tunable("M-LONGPRESS", "Long press duration", "Editing", 500f, 200f, 1200f, "ms")

    // M-JIGGLE — [MEASURED] 4 icons, sine, random phase per icon, starts immediately at full amplitude
    val jiggleRotation = tunable("M-JIGGLE.rot", "Jiggle – rotation", "Editing", 1.70f, 0f, 5f, "°")
    val jiggleRotationPeriod = tunable("M-JIGGLE.rotP", "Jiggle – rotation period", "Editing", 0.256f, 0.1f, 0.6f, "s")
    val jiggleTranslation = tunable("M-JIGGLE.tr", "Jiggle – offset", "Editing", 0.39f, 0f, 2f, "pt")
    val jigglePeriodX = tunable("M-JIGGLE.xP", "Jiggle – period x", "Editing", 0.268f, 0.1f, 0.6f, "s")
    val jigglePeriodY = tunable("M-JIGGLE.yP", "Jiggle – period y", "Editing", 0.284f, 0.1f, 0.6f, "s")
    // M-JIGGLE-STOP — settling when leaving. [ESTIMATED]
    val jiggleStop = iosSpring("M-JIGGLE-STOP", "Jiggle fade out", response = 0.2f, dampingFraction = 1.0f)

    // M-BADGE — minus badges / edit buttons appear (and disappear: recording1 22.96–23.17 s, same spring fits with
    // 0.34 s / 1.0, rms 0.085 of the size, so one spring for both ways): fitted on recording1 19.38–19.70 s (badge diameter per frame, 59.5 fps):
    // grows without overshoot, response 0.33 s critically damped, rms 0.73 pt (its start is hidden below ≈ 3 pt, the
    // fit is stable for starts 19.26–19.33 s) [MEASURED] — was 0.30 / 0.8 with a small overshoot [ESTIMATED]
    val badge = iosSpring("M-BADGE", "Badge appear", response = 0.33f, dampingFraction = 1.0f)
    // M-BADGE-DRAG — minus badge of a single icon: pick-up → shrinks away (the original fades out as a ghost meanwhile),
    // drop → grows from the centre as soon as the icon has landed; ≈ 0.1 s each without overshoot [MEASURED user iPhone 10-14,
    // 43.32–43.42 s / 44.89–44.99 s]
    val badgeDrag = iosSpring("M-BADGE-DRAG", "Badge on pick-up/drop", response = 0.15f, dampingFraction = 1f)

    // M-DRAG-LIFT — icon grows while dragging. [ESTIMATED]
    val dragLift = iosSpring("M-DRAG-LIFT", "Lift icon", response = 0.3f, dampingFraction = 0.75f)
    // M-REFLOW — other icons make way. [ESTIMATED] close to the measured system springs (0.34 s, critical)
    val reflow = iosSpring("M-REFLOW", "Reflow", response = 0.42f, dampingFraction = 0.85f) // [MEASURED fit 10-14 19:50 video 39.52–39.80 s, Watch icon back to its slot, 1.3 pt] (was 0.4 / 0.9)
    /**
     * Unlock: the whole home content (icons, widgets, dock) zooms in from far away around the screen centre once the
     * lock screen is gone. Spring on the "distance" 1/scale [MEASURED user iPhone 10-18 15-17-40, 2 unlocks, 60 fps:
     * first visible frame ≈ 4.4×, 1.0 after ≈ 12 frames, fit ±0.05 → ω 16.8 rad/s, ζ 0.8, start 1/14 2.5 frames earlier].
     */
    val unlock = iosSpring("M-UNLOCK", "Unlock zoom", response = 0.374f, dampingFraction = 0.8f)
    val unlockStartDistance = tunable("M-UNLOCK.start", "Unlock zoom – start distance (1/scale)", "Motion", 0.07f, 0.02f, 1f)
    // Every item flies on its own: same spring, but slower the further it is from the centre — the centre arrives
    // first, the edges and the dock last. response × (base + slope · distance / screen width) [MEASURED same video,
    // 6 icons tracked per frame, fit error < 0.01: 0.79 + 0.82·r/W]
    val unlockStaggerBase = tunable("M-UNLOCK.staggerBase", "Unlock zoom – response factor at the centre", "Motion", 0.79f, 0.3f, 2f, "×")
    val unlockStaggerSlope = tunable("M-UNLOCK.staggerSlope", "Unlock zoom – response factor per screen width", "Motion", 0.82f, 0f, 3f, "×")
    /** The spring already runs this long when the first frame is shown (first visible frame ≈ 4.4×) [MEASURED 2.5 frames]. */
    /**
     * Earliest start after the home screen is revealed: fingerprint unlock on Android plays its own circular reveal from
     * the sensor (LineageOS 23.2: 0.19–0.23 s, measured on the Mi 11 Lite) — the icons fly once it has (almost) uncovered
     * the screen, like on iOS after the lock screen is gone. PIN unlock is ready later anyway (≈ 0.47 s) → unaffected.
     */
    val unlockRevealDelay = tunable("M-UNLOCK.reveal", "Unlock zoom – earliest start after reveal", "Motion", 0.18f, 0f, 0.6f, "s")
    val unlockLead = tunable("M-UNLOCK.lead", "Unlock zoom – lead before the first frame", "Motion", 0.042f, 0f, 0.2f, "s")
    /** Today view: widgets make way springily when resizing/moving (iOS: slight overshoot) [ESTIMATED]. */
    /** Page overview open/close: page shrinks into its card in about 0.25 s (recording 10-08 09:55, frame 357–370) [MEASURED roughly]. */
    /** Widget stack settle: measured ≈ 0.27 s to rest, no overshoot (recording 10-08 09:56, frame 858–874). */
    /** Widget flies from the picker to its slot: ≈ 0.25 s (47.70 → 47.95 s) [MEASURED roughly]. */
    val widgetFly = iosSpring("M-WIDGET-FLY", "Widget – flight from the picker", response = 0.55f, dampingFraction = 0.9f)
    /** After landing: 1.12× → 1.0, content sharp (47.95 → 48.2 s). */
    val widgetSettle = iosSpring("M-WIDGET-SETTLE", "Widget – settle", response = 0.45f, dampingFraction = 0.72f)
    val stackSnap = iosSpring("M-STACK", "Widget stack – settle", response = 0.32f, dampingFraction = 1f)
    /** Fade the stack's glass rim/dots in/out (frame 858 on, ≈ 896 gone) [ESTIMATED]. */
    /** After settling the content regrows to full size inside the glass rim: ≈ 0.4 s (frame 865–889) [MEASURED roughly]. */
    val stackGrow = iosSpring("M-STACK.grow", "Widget stack – regrow", response = 0.47f, dampingFraction = 1f)
    val stackFrame = iosSpring("M-STACK.frame", "Widget stack – rim", response = 0.25f, dampingFraction = 1f)
    // M-REMINDER-TICK — ticked in the widget: stays with its filled circle, then fades out of the list [ESTIMATED]
    val reminderTickHold = tunable("M-REMINDER-TICK.hold", "Reminder ticked – stays", "Widgets", 1200f, 0f, 4000f, "ms")
    val reminderTickFade = tunable("M-REMINDER-TICK.fade", "Reminder ticked – fades", "Widgets", 300f, 0f, 1500f, "ms")
    /** "Edit Stack" open/close [ESTIMATED] after recording 10-08 10:21. */
    /** Panel grows from the stack to the centre: ≈ 0.3 s, slightly overshooting (recording 10-08 10:21, frame 288–302). */
    val stackEditor = iosSpring("M-STACK.edit", "Edit stack", response = 0.36f, dampingFraction = 0.82f)
    val pagesOverview = iosSpring("M-PAGES", "Page overview", response = 0.38f, dampingFraction = 1f)
    val todayReflow = iosSpring("M-TODAY-REFLOW", "Today – reflow", response = 0.42f, dampingFraction = 0.78f)
    // User 10-14: icons made way too quickly (before the folder intent) → longer hold next to a slot [ESTIMATED]
    val reflowDelay = tunable("M-REFLOW.delay", "Reflow – delay", "Editing", 300f, 0f, 800f, "ms")
    // M-DROP — icon falls into its slot. [ESTIMATED]
    val drop = iosSpring("M-DROP", "Drop", response = 0.4f, dampingFraction = 0.85f)
    // M-EDGE — page change when the icon is held at the edge [MEASURED] user iPhone 10-14 (26.8–27.9 s): immediately ≈ 5 pt
    // jolt, then the page creeps steadily to ≈ 40 pt ("peeks over"); after ≈ 0.85 s haptics + change with M-PAGE
    val edgeFlipDelay = tunable("M-EDGE.delay", "Hold at edge until page change", "Editing", 850f, 100f, 1500f, "ms")
    val edgePeekNudge = tunable("M-EDGE.nudge", "Edge: first jolt", "Editing", 5f, 0f, 30f, "pt")
    val edgePeekMax = tunable("M-EDGE.peek", "Edge: peek until the change", "Editing", 40f, 0f, 120f, "pt")
    val edgeNudge = iosSpring("M-EDGE.nudge", "Edge: jolt", response = 0.1f, dampingFraction = 1f)
    val edgeFlipRepeat = tunable("M-EDGE.repeat", "Next page change after", "Editing", 900f, 200f, 2000f, "ms")

    // M-ALERT — delete dialog open/close. [ESTIMATED]
    val alert = iosSpring("M-ALERT", "Dialog", response = 0.35f, dampingFraction = 0.85f)

    // ── Phase 3: folders ─────────────────────────────────────────────────────────────
    // M-FOLDER — opening AND closing. [MEASURED] response 0.34 s, ζ 1.0, out of the folder icon
    val folder = iosSpring("M-FOLDER", "Folder open/close", response = 0.34f, dampingFraction = 1.0f)
    // M-FOLDER-HANDOFF — crossfade closed icon ↔ panel in the smallest phase (progress 0…x) [ESTIMATED]
    val folderHandoff = tunable("M-FOLDER.handoff", "Icon↔panel crossfade until progress", "Folders", 0.12f, 0.01f, 0.5f)
    // M-MERGE — folder intent + glass hint [MEASURED] user iPhone 10-14 (10.6 s): reacts as soon as the icon STANDS STILL
    // over the target (hint ≈ 20 ms after stopping); glass grows in ≈ 0.1 s without overshoot (edge 36/76/92 % after 1/3/5 frames)
    val mergeDelay = tunable("M-MERGE.delay", "Standstill over icon until folder intent", "Folders", 60f, 0f, 1200f, "ms")
    val mergeHint = iosSpring("M-MERGE", "Folder hint", response = 0.11f, dampingFraction = 1.0f)
    // M-MERGE-DROP — released icon flies into the folder's free mini slot and shrinks meanwhile [MEASURED] 11.40–11.78 s,
    // fit response 0.46 s, ζ 1.0 (RMS 1.2 %)
    val mergeDrop = iosSpring("M-MERGE-DROP", "Icon flies into the folder", response = 0.46f, dampingFraction = 1.0f)
    // M-FOLDER-OUT — dragging an app out of the open folder: the folder closes only once the icon centre has been outside the
    // panel this long [MEASURED] 23.27 → 23.42 s
    val folderOutDelay = tunable("M-FOLDER-OUT.delay", "Outside the folder until close", "Folders", 150f, 0f, 800f, "ms")

    // ── Phase 4: search (swipe down) — rev. 4, [MEASURED] recording3 (8 drags, frame by frame) ──────
    // The control variable is the home offset h (pt). Finger → h with UIScrollView rubber band (M-RUBBER, d = screen height) [DERIVED].
    // NOTHING opens while dragging (not even the keyboard); only on release h ≥ commit decides.
    val searchCommit = tunable("M-SEARCH.commit", "Search opens on release from h", "Search", 60f, 20f, 150f, "pt") // 40 pt cancels, 90 pt opens
    val searchFling = tunable("M-SEARCH.fling", "Search over apps opens on a flick from", "Search", 500f, 100f, 2000f, "pt/s") // [ESTIMATED]
    val searchBlurRamp = tunable("M-SEARCH.blurRamp", "Full blur from h", "Search", 12f, 1f, 60f, "pt") // blur starts almost immediately
    // Block fades in AND sharpens meanwhile; visual comparison: at h ≈ 52 half visible + strongly blurred, at h ≈ 90 sharp (same back and forth)
    val searchBlockFadeStart = tunable("M-SEARCH-BLOCK.fadeStart", "Suggestions fade in from h", "Search", 15f, 0f, 150f, "pt")
    val searchBlockFadeEnd = tunable("M-SEARCH-BLOCK.fadeEnd", "Suggestions fully visible from h", "Search", 65f, 10f, 200f, "pt")
    val searchBlockSharpStart = tunable("M-SEARCH-BLOCK.sharpStart", "Suggestions sharpen from h", "Search", 45f, 0f, 150f, "pt")
    val searchBlockSharpEnd = tunable("M-SEARCH-BLOCK.sharpEnd", "Suggestions fully sharp from h", "Search", 95f, 20f, 250f, "pt")
    // M-SEARCH-MORPH — "Search" pill morphs into the search field, already while dragging [MEASURED] recording5:
    // pill stays sharp, moves along with ¼ of h; morph starts at h ≈ 94 pt, grows in ≈ 0.3 s to FULL field width (≈ 386 pt); back below ≈ 62 pt (recording3)
    val searchPillFollow = tunable("M-SEARCH-MORPH.follow", "Pill follows (× h)", "Search", 0.25f, 0f, 1f, "×")
    val searchMorphOn = tunable("M-SEARCH-MORPH.on", "Pill → search field from h", "Search", 94f, 20f, 200f, "pt")
    val searchMorphOff = tunable("M-SEARCH-MORPH.off", "Search field → pill below h", "Search", 62f, 0f, 200f, "pt")
    // morph width per frame (recording5 4.09–4.45 s, capsule edge, 120 fps source): 0.43 / 0.88, rms 5.7 pt [MEASURED fit] (was 0.3 / 0.9: 10.3 pt)
    val searchMorph = iosSpring("M-SEARCH-MORPH", "Pill ↔ search field", response = 0.43f, dampingFraction = 0.88f)
    // M-SEARCH-KB — keyboard (app-driven): peeks out on morph, comes up with the iOS keyboard spring on release.
    // [MEASURED] spring 0.44 s / ζ 0.85 (recording1); peek ≈ 34 pt, 0.1 s after the morph (recording5)
    val searchKeyboard = iosSpring("M-SEARCH-KB", "Keyboard", response = 0.44f, dampingFraction = 0.85f)
    val searchKeyboardPeek = tunable("M-SEARCH-KB.peek", "Keyboard peeks out on morph", "Search", 34f, 0f, 120f, "pt")
    // Crossfade the content staggered so "Search" (pill) and placeholder (field) never show twice [ESTIMATED]
    val searchMorphPillOut = tunable("M-SEARCH-MORPH.pillOut", "Pill content gone until morph", "Search", 0.35f, 0.05f, 1f)
    val searchMorphFieldIn = tunable("M-SEARCH-MORPH.fieldIn", "Field content from morph", "Search", 0.45f, 0f, 0.95f)
    // Block runs 1:1 with the home screen: offset = h + base (fit: 1.07·h − 31)
    val searchBlockBase = tunable("M-SEARCH-BLOCK.base", "Suggestions offset = h + …", "Search", -31f, -120f, 0f, "pt")
    // M-SEARCH — open: block AND home screen spring back to 0 pt (home screen stays shrunk + dimmed). [MEASURED] 0.46 s / ζ 0.81 (recording1); home return ≈ 0.3 s (recording3)
    val search = iosSpring("M-SEARCH", "Search settle", response = 0.46f, dampingFraction = 0.81f)
    // M-SEARCH-CLOSE — close/cancel. [MEASURED] 0.28 / 0.30 s, ζ 1.0 / 0.97 (recording3)
    val searchClose = iosSpring("M-SEARCH-CLOSE", "Search close", response = 0.29f, dampingFraction = 1.0f)

    // ── Phase 4: App Library ───────────────────────────────────────────────────────
    // M-SCROLL — decelerate like UIScrollView.DecelerationRate.normal = 0.998/ms [SOURCED].
    // v(t) = v0·0.998^(t/ms) = v0·e^(−2.002·t/s). Compose exponentialDecay: v0·e^(−4.2·f·t) → f = 2.002/4.2 = 0.4767 [DERIVED]
    val scrollDecayFriction = tunable("M-SCROLL.friction", "Scroll deceleration (frictionMultiplier)", "App Library", 0.4767f, 0.1f, 2f)
    // M-SCROLL-BOUNCE — spring back after overscrolling. [ESTIMATED] critically damped like the measured system springs
    val scrollBounce = iosSpring("M-SCROLL-BOUNCE", "Spring back", response = 0.4f, dampingFraction = 1.0f)

    // M-LIB-LIST — App Library → A–Z list by pulling down [MEASURED] recording2 10.1–11.9 s / 12.97–13.55 s (frame by frame):
    // As soon as you pull, the tiles blur in ≈ 0.12 s; the list fades in from ≈ 0.3 s, dimming over ≈ 0.75 s.
    // Close ("Cancel"): list gone in ≈ 0.17 s, tiles sharpen again from ≈ 0.19 s (≈ 0.38 s), total ≈ 0.57 s.
    val libTilesOut = tunable("M-LIB-LIST.tilesOut", "Tiles blurred", "App Library", 120f, 0f, 600f, "ms")
    val libListInDelay = tunable("M-LIB-LIST.listDelay", "List fade in from", "App Library", 300f, 0f, 800f, "ms")
    val libListIn = tunable("M-LIB-LIST.listIn", "List fade in", "App Library", 450f, 0f, 1000f, "ms")
    val libListDimIn = tunable("M-LIB-LIST.dimIn", "Dimming (open)", "App Library", 750f, 0f, 1500f, "ms")
    val libListOut = tunable("M-LIB-LIST.listOut", "List fade out", "App Library", 170f, 0f, 600f, "ms")
    val libTilesInDelay = tunable("M-LIB-LIST.tilesDelay", "Tiles sharp from", "App Library", 190f, 0f, 800f, "ms")
    val libTilesIn = tunable("M-LIB-LIST.tilesIn", "Tiles sharp", "App Library", 380f, 0f, 1000f, "ms")
    val libListDimOut = tunable("M-LIB-LIST.dimOut", "Dimming (close)", "App Library", 570f, 0f, 1500f, "ms")
    // While dragging the list follows the finger 1:1, the search field only by ⅓ (ratio constant 3.0 over 0.9 s)
    val libListFieldFollow = tunable("M-LIB-LIST.follow", "Search field follows (× finger)", "App Library", 0.333f, 0f, 1f, "×")
    // Release: list + field spring back, initial velocity 0. Fit: response ≈ 0.5 s, critically damped
    val libListSettle = iosSpring("M-LIB-LIST-SETTLE", "List settle", response = 0.47f, dampingFraction = 1.0f) // [MEASURED fit recording2 11.41–12.2 s, search field rim per frame, 155 → 90 pt: 0.47 / 1.0, rms 0.29 pt] (was 0.5: 0.62 pt)
    // M-LIB-CAT — expand category [MEASURED] recording2 17.50–18.10 s, frame by frame (multi-scale template match):
    // grid + title zoom as ONE group out of the mini cluster (scale 0 → 1); fit response 0.54 s, ζ 0.9, rms 0.005.
    // The 4 cluster icons fly from their mini slots into their grid slots; the cluster in the tile is empty immediately.
    val libCategory = iosSpring("M-LIB-CAT", "Category open", response = 0.54f, dampingFraction = 0.9f)
    // Collapsing is much faster: group back in the cluster in ≈ 0.2 s (18.60–18.81 s) [MEASURED roughly]
    val libCategoryClose = iosSpring("M-LIB-CAT-CLOSE", "Category close", response = 0.32f, dampingFraction = 1.0f)
    // App Library behind: shrinks around (centre, 0.48·height) to 0.88 (fit over 4 anchors) and is gone at progress ≈ 0.55 (blurred + faded out)
    val libCategoryScale = tunable("M-LIB-CAT.scale", "App Library shrinks to", "App Library", 0.88f, 0.7f, 1f, "×")
    val libCategoryScaleEnd = tunable("M-LIB-CAT.scaleEnd", "… reached at progress", "App Library", 0.5f, 0.1f, 1f)
    val libCategoryPivotY = tunable("M-LIB-CAT.pivotY", "Shrink centre (× height)", "App Library", 0.48f, 0f, 1f, "×")
    val libCategoryFadeEnd = tunable("M-LIB-CAT.fadeEnd", "App Library gone at progress", "App Library", 0.55f, 0.1f, 1f)
    val libCategoryTitleFrom = tunable("M-LIB-CAT.titleFrom", "Title fades in from progress", "App Library", 0.5f, 0f, 1f)

    // M-CTXMENU — long press on an icon → context menu [MEASURED] recording4 (3 long presses, frame by frame):
    // touch down immediately dark (M-PRESS); from +0.20 s the icon slowly grows to 1.23 (until +0.73 s); from +0.47 s the dark fades out (0.2 s).
    // At +0.82 s the menu opens: icon in ≈ 0.08 s to 1.15 and 10 pt up; menu grows out of the icon (≈ 0.15 s, ≈ 1 % overshoot,
    // text scales along); background to 48 % in ≈ 0.2 s. Close: menu gone in ≈ 0.1 s, background ≈ 0.22 s.
    val ctxDelay = tunable("M-CTXMENU.delay", "Menu opens after", "Context menu", 820f, 300f, 1500f, "ms")
    // held on after the menu is open, the icons start to jiggle (iPhone User Guide, "Perform quick actions"); time [ESTIMATED]
    val ctxToEdit = tunable("M-CTXMENU.toEdit", "Jiggle if still held after", "Context menu", 900f, 300f, 2000f, "ms")
    val ctxGrowDelay = tunable("M-CTXMENU.growDelay", "Icon grows from", "Context menu", 200f, 0f, 800f, "ms")
    val ctxGrowDuration = tunable("M-CTXMENU.grow", "Icon grows over", "Context menu", 530f, 50f, 1200f, "ms")
    val ctxPressScale = tunable("M-CTXMENU.pressScale", "Icon grows to", "Context menu", 1.23f, 1f, 1.5f, "×")
    val ctxPressFadeDelay = tunable("M-CTXMENU.fadeDelay", "Dark fades out from", "Context menu", 470f, 0f, 1000f, "ms")
    val ctxPressFade = tunable("M-CTXMENU.fade", "Dark fades out over", "Context menu", 200f, 0f, 600f, "ms")
    val ctxLiftScale = tunable("M-CTXMENU.liftScale", "Icon with open menu", "Context menu", 1.15f, 1f, 1.5f, "×")
    val ctxLiftY = tunable("M-CTXMENU.liftY", "Icon lifts by", "Context menu", 10f, 0f, 30f, "pt")
    val ctxLift = iosSpring("M-CTXMENU-LIFT", "Lift icon", response = 0.15f, dampingFraction = 1.0f)
    val ctxMenu = iosSpring("M-CTXMENU-OPEN", "Menu open", response = 0.3f, dampingFraction = 0.8f)
    val ctxMenuFrom = tunable("M-CTXMENU.from", "Menu grows from scale", "Context menu", 0.3f, 0f, 1f, "×")
    val ctxMenuClose = iosSpring("M-CTXMENU-CLOSE", "Menu close", response = 0.2f, dampingFraction = 1.0f)
    val ctxDimIn = tunable("M-CTXMENU.dimIn", "Dimming (open)", "Context menu", 200f, 0f, 600f, "ms")
    val ctxDimOut = tunable("M-CTXMENU.dimOut", "Dimming (close)", "Context menu", 220f, 0f, 600f, "ms")

    // M-WPE — wallpaper editor: home screen shrinks to the preview / sheets come up [ESTIMATED] after recording6 (visual comparison)
    val wpeAppear = iosSpring("M-WPE", "Editor open/close", response = 0.45f, dampingFraction = 1.0f)
    val wpeSheet = iosSpring("M-WPE-SHEET", "Sheet open/close", response = 0.4f, dampingFraction = 1.0f)

    // M-WIDGET-RESIZE — handle bottom right in edit mode (recording8 39.5–48 s, frame-by-frame review):
    // the rect follows the finger continuously, icons make way live; blur follows the distance to the nearest size
    // (exactly sharp at small/medium/large — user observation on the iPhone). Release → snaps in, remaining blur fades out.
    val widgetResize = iosSpring("M-WIDGET-RESIZE", "Widget settle", response = 0.35f, dampingFraction = 0.86f)
    val widgetResizeBlurOut = tunable("M-WIDGET-RESIZE.blurOut", "Content sharp again", "Widgets", 220f, 0f, 800f, "ms")

    val switcherOpen = iosSpring("M-SWITCHER", "App switcher: open", response = 0.35f, dampingFraction = 0.9f) // [ESTIMATED]
    val switcherQuit = iosSpring("M-SWITCHER.quit", "App switcher: swipe an app away", response = 0.3f, dampingFraction = 1.0f) // [ESTIMATED]
    // M-HOME-RETURN — app close: home screen (Android wallpaper + icons) appears blurred and sharpens,
    // nothing moves (iOS, user observation). Strength like the open search, spring [ESTIMATED]
    val homeReturn = iosSpring("M-HOME-RETURN", "App close: sharpen", response = 0.45f, dampingFraction = 1.0f)
    // M-APP-OPEN — app open: home screen (Android wallpaper + icons) blurs while the app grows out of the icon [ESTIMATED]
    val appOpen = iosSpring("M-APP-OPEN", "App open: blur", response = 0.35f, dampingFraction = 1.0f)
    val homeReturnBlur = tunable("M-HOME-RETURN.blur", "App close: initial blur", "Motion", 20f, 0f, 60f, "pt")

    // M-APP-LAUNCH — app open (only with the Animation Module) [MEASURED] recording9 2.77 s (Phone in the dock, 60 fps, frame by frame):
    // card opaque from the start, app scaled to card width, anchored at the top, cut off at the bottom. Three critically damped
    // springs: vertical centre fast (0.15 s, rms 0.011), width + horizontal centre 0.26 s (rms 0.007), height 0.30 s (rms 0.015)
    // → card first rises above the dock, then full screen. (iOS's slight trapezoid distortion isn't possible with SurfaceControl.)
    val appLaunch = iosSpring("M-APP-LAUNCH", "App open: width/horizontal", response = 0.26f, dampingFraction = 1.0f)
    val appLaunchY = iosSpring("M-APP-LAUNCH-Y", "App open: vertical centre", response = 0.18f, dampingFraction = 1.0f) // [MEASURED fit recording1 23.69–24.0 s, ≈ 10 pt] (was 0.15)
    val appLaunchH = iosSpring("M-APP-LAUNCH-H", "App open: height", response = 0.26f, dampingFraction = 1.0f) // [MEASURED fit recording1, ≈ 10 pt] (was 0.30)

    /** Makes sure the object is initialised and all tunables are registered. */
    fun touch() = Unit

    // M-CC — Control Center (user's iPhone recording 10-19 16-26). The finger drives only the background (blur, dim,
    // status row, + / power) [MEASURED] slow pull 7.1–7.7 s: no module visible for most of the pull. Past a threshold the
    // modules appear on their own clock (M-CC-REVEAL): fade in, sharpen, grow slightly and slide down — ≈ 0.13 s.
    // user's iPhone recording 2026-11-29: from the start of the flick the panel moves for ≈ 580 ms and settles with a
    // long soft tail (frame differences 317–900 ms) — the old 0.36 s spring looked rushed
    val cc = iosSpring("M-CC", "Control Center open/close", response = 0.36f, dampingFraction = 0.86f)
    val ccPull = tunable("M-CC.pull", "Background fully shown after", "Control Center", 160f, 40f, 400f, "pt") // [ESTIMATED]
    val ccRevealAt = tunable("M-CC.revealAt", "Modules appear from progress", "Control Center", 0.45f, 0.05f, 0.95f) // [ESTIMATED]
    val ccReveal = iosSpring("M-CC-REVEAL", "Control Center modules appear (fade, sharpen)", response = 0.2f, dampingFraction = 1f) // [MEASURED 11-29 1.17–1.30 s] blur → sharp in ≈ 0.13 s
    // user's iPhone recording 2026-11-29 (fast open 2.05–2.4 s, slow pull 0.95–1.4 s): the modules do NOT slide in from
    // above — they appear blurred where they are (riding the finger's over-pull, then springing up into place) and
    // only shrink slightly into size; the earlier 28 pt slide from above / 0.94 growth looked "different"
    val ccEnterY = tunable("M-CC.enterY", "Modules slide in from", "Control Center", 0f, 0f, 80f, "pt") // [MEASURED] 2026-11-29
    val ccEnterScale = tunable("M-CC.enterScale", "Modules grow from", "Control Center", 1.03f, 0.7f, 1.2f, "×") // [MEASURED] 2026-11-29: ≈ 3 % larger at first
    val ccEnterBlur = tunable("M-CC.enterBlur", "Modules blur while appearing", "Control Center", 8f, 0f, 30f, "pt") // [MEASURED] visually
    // M-CC close — much faster than opening: modules gone in ≈ 80 ms on the phone (recording 10-19, 1.37 s), ≈ 2 frames on
    // the Duo simulator (24.37 s) [MEASURED]
    // modules after a slow pull come from slightly above and settle; closing they fly up while fading [MEASURED 11-29]
    val ccEnterFrom = tunable("M-CC.enterFrom", "Modules settle down from (slow pull)", "Control Center", 9f, 0f, 60f, "pt") // 1.17 s: −9 pt
    val ccEnterPos = iosSpring("M-CC.enterPos", "Modules settle into place", response = 0.42f, dampingFraction = 1f) // [MEASURED fit] −9 → 0 pt, 1.17–1.53 s
    val ccExitLift = tunable("M-CC.exitLift", "Closing: modules fly up by", "Control Center", 80f, 0f, 200f, "pt") // 0 → −78 pt, 1.70–1.83 s
    val ccClose = iosSpring("M-CC-CLOSE", "Control Center close", response = 0.25f, dampingFraction = 1.0f) // [MEASURED fit 11-29 1.75–2.0 s] background clear again
    // M-CC Duo [MEASURED] iPhone Duo simulator iOS 27.1 (folded, recordings 2026-11-25): the modules appear right away
    // (first frame of the pull, faint). The status column does not slide in: its ring is the same object as on the home
    // screen. While the finger is down, ring and modules hang below their place, rubber-banded (slow pull 190 pt → ring
    // 72 pt, modules ≈ 0.8 of that) and spring back on release with a small overshoot (≈ 4 %, lowest after 0.25 s);
    // x stays put. Only past ≈ 40 pt of pull (home time and dots vanish in the same frame) do percent, Wi-Fi, bars and
    // carrier unfold downward out of the ring on their own spring (start ≈ 25 % unfolded, overshoot ≈ 4 % at ≈ 0.37 s),
    // the Wi-Fi glyph slides out of the ring to its slot and the battery glyph fades in inside the ring; closing is the
    // same backwards. The tiles stretch with the pull (taller, slightly narrower); on release they stretch further while
    // flying back (≈ +7 % at ≈ 0.1 s), overshoot upward and squash briefly as if hitting a wall, then settle (≈ 0.4 s).
    // Pulling the open Control Center down stretches them the same way.
    val ccRevealAtDuo = tunable("M-CC.revealAtDuo", "Duo: modules appear from progress", "Control Center", 0.03f, 0f, 0.9f)
    val ccEnterYDuo = tunable("M-CC.enterYDuo", "Duo: modules slide in from", "Control Center", 0f, 0f, 90f, "pt")
    val ccFollowDuo = tunable("M-CC.followDuo", "Duo: ring follows the finger (rubber band)", "Control Center", 0.5f, 0f, 1f, "×")
    val ccFollowRangeDuo = tunable("M-CC.followRangeDuo", "Duo: rubber band range", "Control Center", 300f, 50f, 1000f, "pt")
    val ccFollowModulesDuo = tunable("M-CC.followModulesDuo", "Duo: modules follow (share of the ring)", "Control Center", 0.8f, 0f, 1.5f, "×")
    // user 2026-11-29: "far too fast and not smooth" — slower, softer spring with a visible overshoot [ESTIMATED]
    val ccFollowBack = iosSpring("M-CC-FOLLOW", "Modules spring back to their place after the pull", response = 0.59f, dampingFraction = 0.78f) // [MEASURED fit 11-29 2.47–2.85 s, 2.4 pt] 45 pt below → place (was 0.3 / 1.0: too fast)
    val ccUnfoldAtDuo = tunable("M-CC.unfoldAtDuo", "Duo: status column unfolds after", "Control Center", 40f, 0f, 150f, "pt")
    val ccUnfoldFromDuo = tunable("M-CC.unfoldFromDuo", "Duo: status column starts unfolded", "Control Center", 0.25f, 0f, 0.9f)
    val ccUnfold = iosSpring("M-CC-UNFOLD", "Duo: status column unfold", response = 0.5f, dampingFraction = 0.72f)
    val ccStretchDuo = tunable("M-CC.stretchDuo", "Duo: tiles stretch per pt of follow", "Control Center", 0.0008f, 0f, 0.005f, "1/pt")
    val ccStretchKick = tunable("M-CC.stretchKick", "Duo: extra stretch kick on release", "Control Center", 15f, 0f, 80f, "1/s")
    val ccStretchBack = iosSpring("M-CC-STRETCH", "Duo: tiles stretch back with a squash", response = 0.4f, dampingFraction = 0.58f) // user: 0.4 bounced and squashed too much
    // opening by a tap: the ring/tiles start this far below their place and glide up (M-CC-FOLLOW) — measured on the
    // user's iPhone recording 2026-11-29, modules ≈ 60 pt off when they appear after a flick
    val ccTapStart = tunable("M-CC.tapStart", "Duo: tap-open starts below by", "Control Center", 60f, 0f, 150f, "pt")
    val ccHomeStatusFade = tunable("M-CC.homeStatusFade", "Duo: home time/ring gone at reveal", "Control Center", 0.3f, 0.05f, 1f)
    // M-CC-EDIT — "+" enters edit mode [MEASURED] Duo simulator 2026-11-26 (1.92–2.25 s): + / power and the status
    // column fade, the grid moves ≈ 17 pt up, empty slot circles, "Add a Control" and the page dots fade in, ≈ 0.25 s
    val ccEdit = iosSpring("M-CC-EDIT", "Control Center edit mode", response = 0.3f, dampingFraction = 1.0f)
    val ccEditLift = tunable("M-CC-EDIT.lift", "Edit mode: grid moves up", "Control Center", 17f, 0f, 60f, "pt")
    // M-CC-GALLERY — "Add a Control" panel slides up from below with a little bounce (user 2026-11-26; the simulator
    // loads it for seconds, so no clean recording) [ESTIMATED]
    val ccGallery = iosSpring("M-CC-GALLERY", "Add a Control panel", response = 0.45f, dampingFraction = 0.82f)
    // M-CC-RESIZE [MEASURED] user's iPhone recording 2026-11-26 (4.4–7.0 s): dragging the handle, the module follows the
    // finger continuously (rubber-banded past the smallest/largest size), the others reflow as soon as the nearest size
    // changes, the content crossfades between layouts (round / wide / tall / large), on release it springs to the size
    // (frame by frame 4.65–5.05 s: the glyph stays one sharp element; the text is blurred the further the live size is
    // from a valid size — sharp on a size, strongest halfway — and its layout swaps at the blurriest point)
    // past the smallest/largest size the tile only gives a little, like Liquid Glass under the finger (user 2026-11-26:
    // "not as extremely far"): at most this many pt, half of it after this much finger travel [ESTIMATED]
    // empty edit slots under modules that reflow fade instead of vanishing (M-CC-SLOT-FADE) [ESTIMATED]
    val ccSlotFade = iosSpring("M-CC-SLOT-FADE", "Edit slots: fade under reflowing modules", response = 0.25f, dampingFraction = 1f)
    val ccResizeOver = tunable("M-CC-RESIZE.over", "Resize past the sizes at most", "Control Center", 10f, 0f, 60f, "pt")
    val ccResizeOverRange = tunable("M-CC-RESIZE.overRange", "Resize past the sizes: half at", "Control Center", 40f, 5f, 200f, "pt")
    val ccResizeBlur = tunable("M-CC-RESIZE.blur", "Module text blur halfway between sizes", "Control Center", 8f, 0f, 30f, "pt")
    val ccResizeFadeOut = tunable("M-CC-RESIZE.fadeOut", "Module text fades halfway", "Control Center", 0.6f, 0f, 1f)
    // M-CC-PAGE — Control Center pages: vertical swipe in the grid; the next page slides in, carrying the flick and settling
    // with a ≈ 10 pt overshoot [MEASURED user's iPhone 11-26 18:20, 20.8 s @ 60 fps: response 0.59 s, ζ 0.95, rms 2.4 pt]
    val ccPage = iosSpring("M-CC-PAGE", "Control Center page change", response = 0.59f, dampingFraction = 0.95f)
    // M-CC-PAGE-STAGGER — while pages change the rows don't move as one sheet: each row chases the page on its own spring,
    // the row at the leading edge (in the direction of travel) fast and springy, the trailing one softer. Measured on the
    // user's iPhone 11-26 18:20 (20.9 s, every row tracked @ 60 fps): mid-flight ≈ 9 pt spread per row, overshoot 7 pt
    // (trailing row) → 26 pt (leading row), all settled together after ≈ 0.6 s [DERIVED from the row tracks]
    // While the finger drags, every row chases the page on a short spring (lead fast, trail softer)…
    val ccPageDragLeadResponse = tunable("M-CC-PAGE-STAGGER.dragLeadResponse", "Page drag: leading row response", "Control Center", 0.2f, 0.05f, 0.8f, "s")
    val ccPageDragLeadDamping = tunable("M-CC-PAGE-STAGGER.dragLeadDamping", "Page drag: leading row damping", "Control Center", 0.6f, 0.2f, 1.2f)
    val ccPageDragTrailResponse = tunable("M-CC-PAGE-STAGGER.dragTrailResponse", "Page drag: trailing row response", "Control Center", 0.32f, 0.05f, 0.8f, "s")
    val ccPageDragTrailDamping = tunable("M-CC-PAGE-STAGGER.dragTrailDamping", "Page drag: trailing row damping", "Control Center", 0.9f, 0.2f, 1.2f)
    // …after release every row springs to the target page on its own spring carrying its velocity, so rows overshoot
    // themselves (fitted to the measured 26 pt leading / 7 pt trailing overshoot, ≈ 45 pt spread mid-flight)
    val ccPageLeadResponse = tunable("M-CC-PAGE-STAGGER.leadResponse", "Page change: leading row response", "Control Center", 0.40f, 0.05f, 1.2f, "s") // [MEASURED fit 11-26 18:20, 20.85–21.55 s, per row]
    val ccPageLeadDamping = tunable("M-CC-PAGE-STAGGER.leadDamping", "Page change: leading row damping", "Control Center", 0.70f, 0.2f, 1.2f) // [MEASURED fit 11-26 18:20, 20.85–21.55 s, per row]
    val ccPageTrailResponse = tunable("M-CC-PAGE-STAGGER.trailResponse", "Page change: trailing row response", "Control Center", 0.59f, 0.05f, 1.2f, "s") // [MEASURED fit 11-26 18:20, 20.85–21.55 s, per row]
    val ccPageTrailDamping = tunable("M-CC-PAGE-STAGGER.trailDamping", "Page change: trailing row damping", "Control Center", 0.875f, 0.2f, 1.2f) // [MEASURED fit 11-26 18:20, 20.85–21.55 s, per row]
    // …and while moving fast each module stretches along the motion and narrows (Screen Recording tile measured: up to
    // +6.6 % height / −8 % width at full speed, relaxed again after ≈ 0.3 s) [MEASURED 11-26 18:20, 20.8 s]
    val ccPageStretchMax = tunable("M-CC-PAGE-STRETCH.max", "Page change: max stretch", "Control Center", 0.07f, 0f, 0.2f)
    val ccPageStretchAt = tunable("M-CC-PAGE-STRETCH.at", "Page change: full stretch at speed", "Control Center", 1500f, 200f, 5000f, "pt/s")
    val ccPageFlick = tunable("M-CC-PAGE.flick", "Page flick (pages/s)", "Control Center", 0.6f, 0.1f, 5f)
    // M-CC-RESIZE — modules move/grow to their new spot when the layout reflows [ESTIMATED] like M-REFLOW
    // M-CC-TIMER — the timer ruler drops out at the top; let go, it coasts and settles on a whole minute [ESTIMATED]
    val ccTimer = iosSpring("M-CC-TIMER", "Control Center timer panel opens / closes", response = 0.4f, dampingFraction = 0.85f)
    val ccTimerSnap = iosSpring("M-CC-TIMER.snap", "Timer ruler settles on a minute", response = 0.45f, dampingFraction = 1f)
    val ccTimerFling = tunable("M-CC-TIMER.fling", "Timer ruler: how far a flick coasts", "Control Center", 0.2f, 0f, 0.6f, "s")
    val ccReflow = iosSpring("M-CC-REFLOW", "Control Center modules reflow", response = 0.35f, dampingFraction = 0.85f)
    val ccCommit = tunable("M-CC.commit", "Opens from progress", "Control Center", 0.4f, 0.1f, 0.9f) // [ESTIMATED]
    val ccFlick = tunable("M-CC.flick", "Opens/closes from velocity", "Control Center", 300f, 50f, 1500f, "pt/s") // [ESTIMATED]
    // M-CC-EXPAND — long press: the module grows from its slot into the big panel while the rest fades and blurs
    // [MEASURED] recording 10-19 21.35 s (connectivity) / 36.0 s (brightness): ≈ 0.15 s to the target, small settle after
    val ccExpand = iosSpring("M-CC-EXPAND", "Control Center module expand", response = 0.34f, dampingFraction = 0.84f)
    val ccExpandBlur = tunable("M-CC-EXPAND.blur", "Rest blurred while expanded", "Control Center", 14f, 0f, 40f, "pt") // [MEASURED] visually
    // M-CC-SLIDER-STRETCH — dragging a slider past full/empty stretches it that way (rubber band over its height) and it
    // springs back on release (M-GLASS-PULL), compact and expanded alike [ESTIMATED] user description 2026-11-26
    // user 2026-11-26: the first try overlapped the next tile; on the iPhone it never reaches it → at most ≈ 12 pt longer
    // user 2026-11-26: sliders never grow when touched (the 1.1× press growth made them overlap the next tiles)
    val ccSliderStretch = tunable("M-CC-SLIDER-STRETCH", "Slider stretches past the end (at most)", "Control Center", 8f, 0f, 40f, "pt")
    // M-CC-PRESS — modules grow a little under the finger (glass lift). [ESTIMATED]
    val ccPressScale = tunable("M-CC-PRESS.scale", "Module grows while pressed", "Control Center", 1.1f, 1f, 1.2f, "×")
    val ccPress = iosSpring("M-CC-PRESS", "Module press", response = 0.22f, dampingFraction = 0.7f)
    // the glow of a touched tile reaches its neighbours (WWDC25 session 219); reach and strength [ESTIMATED]
    val ccGlowReach = tunable("M-CC-PRESS.reach", "Glow reaches neighbours", "Control Center", 110f, 0f, 250f, "pt")
    val ccGlowSpread = tunable("M-CC-PRESS.spread", "Glow on neighbours (× own)", "Control Center", 0.5f, 0f, 1f, "×")
    val ccLongPress = tunable("M-CC-PRESS.long", "Long press expands after", "Control Center", 380f, 150f, 900f, "ms") // [ESTIMATED]

    // M-SWIPE — swipe to delete [MEASURED user's iPhone 11-26, Messages @ 30 fps]: past the full-swipe point the red capsule
    // snaps to full width in ≈ 3 frames (0.1 s); settle open/closed after release [ESTIMATED]; the deleted row's height
    // collapses in ≈ 3 frames (148 → 100 → 40 → 0 px)
    val swipeSnap = iosSpring("M-SWIPE.snap", "Swipe: snap to full width", response = 0.2f, dampingFraction = 0.95f)
    val swipeSettle = iosSpring("M-SWIPE.settle", "Swipe: open / close", response = 0.35f, dampingFraction = 0.9f)
    // M-TIP — plugin tip bubble grows out of its chip (tail tip) and shrinks back into it. [ESTIMATED] like the
    // context menu growing out of its icon; no recording of the original's tips yet
    val tip = iosSpring("M-TIP", "Plugin tip bubble", response = 0.35f, dampingFraction = 0.82f)
    val swipeCollapse = iosSpring("M-SWIPE.collapse", "Swipe: deleted row collapses", response = 0.22f, dampingFraction = 1f)
    // Notification card back from its Options / Clear position: card text tracked per frame (user's recording 12-01
    // 19:51, 29.6–29.9 s, 201 pt back): 0.46 / 0.84, rms 0.68 pt [MEASURED] — was M-SWIPE.snap 0.2 / 0.95 (far too quick)
    val ncSwipeBack = iosSpring("M-NC-SWIPE.back", "Notification card: back from Options / Clear", response = 0.46f, dampingFraction = 0.84f)

    // [MEASURED fit 2026-12-01, 11-30 video 13.40–13.80 s, camera button per frame, 4.2 pt]: released at ≈ 2200 pt/s the
    // edge overshoots 11–17 pt past the bottom and settles. (0.40 / 0.86 had been set by feel the same day — wrong.)
    // open: flashlight + camera glyphs tracked per frame in the user's recording 12-01 19:51 (5 opens: 4 flicks at
    // 3400–4700 pt/s + 1 from rest at 63 %): no overshoot in any, joint fit 0.35 / 1.0, rms 5.2 pt [MEASURED] — was
    // 0.30 / 0.75 (overshot ≈ 15 pt, rms 29.9 pt on the same data; that fit came from an over-app close-up, 11-30)
    val nc = iosSpring("M-NC", "Notification Center open", response = 0.35f, dampingFraction = 1.0f)
    // the edge refraction relaxes once the sheet has covered, instead of stopping on the last frame (user 12-01)
    val ncLensOut = iosSpring("M-NC.lensOut", "Notification Center: edge refraction fades after arriving", response = 0.45f, dampingFraction = 1f) // [ESTIMATED]
    // closing: home indicator riding on the sheet's bottom tracked per frame in 4 quick closes (NC recording 11.8 / 14.3 /
    // 16.0 / 18.0 s, released at ≈ 4000 pt/s), fitted from the release with the finger's velocity: 0.37 / 0.96, rms 1.06 pt
    // (single closes 0.34–0.37 / 0.95–1.0) [MEASURED] — was 0.38 / 0.95 (rms 1.9 pt on the same data)
    val ncClose = iosSpring("M-NC-CLOSE", "Notification Center close", response = 0.37f, dampingFraction = 0.96f)
    val ncFlick = tunable("M-NC.flick", "Opens/closes from velocity", "Notification Center", 300f, 50f, 1500f, "pt/s") // [ESTIMATED]
    // released at rest: 0.44 and 0.47 fall back, 0.63 opens (recording 12-01 19:51, 2.24 / 4.77 / 7.29 s) → the
    // threshold lies between, midpoint [MEASURED bracket] — was 0.45 (would have opened at 0.47)
    val ncCommit = tunable("M-NC.commit", "Opens from progress", "Notification Center", 0.55f, 0.1f, 0.9f)
    // the home stays visible through the sheet while it moves and is gone in ≈ 2 frames as the sheet arrives (10.44–10.47 s)
    val ncCover = tunable("M-NC.cover", "Home hidden from progress", "Notification Center", 0.93f, 0.5f, 1f) // [MEASURED]
    // released to open, inside the sheet the home zooms out of the screen centre while it fades over the lock wallpaper
    // [MEASURED frame by frame, user's iPhone 12-01 23:13, 4 pulls: scale 1 → 1.07 → 1.33 → 1.75 → 2.15, alpha
    // 1 → 0.63 → 0.25 → 0.15 → 0 per 60 fps frame after release]
    val ncHomeOut = tunable("M-NC.homeOut", "Release: home zoom-out lasts", "Notification Center", 120f, 20f, 500f, "ms")
    val ncHomeOutTau = tunable("M-NC.homeOutTau", "Release: home fades with time constant", "Notification Center", 30f, 5f, 200f, "ms")
    val ncHomeOutScale = tunable("M-NC.homeOutScale", "Release: home grows by", "Notification Center", 1.15f, 0f, 4f, "×")
    val ncHomeOutScaleAt = tunable("M-NC.homeOutScaleAt", "Release: … reached after", "Notification Center", 67f, 10f, 300f, "ms")
    // the clock fades with the sheet: in from ≈ ⅓ of the pull, full at ≈ ¾; closing likewise gone below ≈ 40 %
    // (over an app, 2026-11-30, opening 1.0–2.5 s / closing 29–36 s) [MEASURED visually]
    val ncClockFrom = tunable("M-NC.clockFrom", "Clock appears from progress", "Notification Center", 0.35f, 0f, 1f)
    val ncClockTo = tunable("M-NC.clockTo", "Clock full from progress", "Notification Center", 0.75f, 0f, 1f)
    // closing: below the rising sheet only the wallpaper; the icons zoom in once it has left (11.77 → 11.9 s)
    val ncUnlockAt = tunable("M-NC.unlockAt", "Home icons zoom in below progress", "Notification Center", 0.12f, 0f, 0.6f) // [MEASURED]
    // stacks expanding / collapsing — not in the recording (no notifications were shown) [ESTIMATED]
    // flashlight/camera grow while held: 58.7 → peak 97.3 → rest 93.3 pt, fitted on the NC recording 20.77–21.4 s (button
    // width per frame, 60 fps): response 0.31 s, damping 0.56, rms 1.0 pt [MEASURED] — was 0.3 / 0.7 [ESTIMATED]
    val ncButton = iosSpring("M-NC-BUTTON", "Lock button grows while held", response = 0.31f, dampingFraction = 0.56f)
    // released: 93.3 → undershoot 53 → rest 58.7 pt, 21.81–22.4 s: response 0.26 s, damping 0.48, rms 1.0 pt [MEASURED]
    val ncButtonRelease = iosSpring("M-NC-BUTTON.release", "Lock button shrinks on release", response = 0.26f, dampingFraction = 0.48f)
    // long press → the face shrinks into the gallery card (0.71×, about the screen centre) [MEASURED] 27.79–28.2 s, rms 0.3 %
    val ncGallery = iosSpring("M-NC-GALLERY", "Lock gallery: shrink", response = 0.33f, dampingFraction = 0.83f)
    // tap on the card → back to full size [MEASURED] 29.18–29.6 s, rms 0.35 %
    val ncGalleryOut = iosSpring("M-NC-GALLERY.out", "Lock gallery: grow back", response = 0.43f, dampingFraction = 0.88f)
    // Font & Colour / Add Widgets panels slide up from below the screen, critically damped [MEASURED] 79.19–79.6 s (fit 0.53 s /
    // 0.98, rms 1.7 pt); away in ≈ 0.16 s [MEASURED] 78.0–78.16 s
    val ncSheet = iosSpring("M-NC-SHEET", "Lock editor panel in", response = 0.5f, dampingFraction = 1f)
    val ncSheetOut = iosSpring("M-NC-SHEET.out", "Lock editor panel out", response = 0.25f, dampingFraction = 1f)
    // gallery Customise / + / dots and the edit view's Cancel / Done / boxes fade in where they are (no slide) in ≈ 0.18–0.2 s
    // [MEASURED] contrast 0.57 → 1.0 over 27.89–28.05 s; Cancel 77 → 101 over 49.92–50.13 s
    val ncChrome = iosSpring("M-NC-CHROME", "Lock editor chrome fade", response = 0.2f, dampingFraction = 1f)
    // gallery "+" [MEASURED] (frames 37.96–38.09 and 38.09–38.18 s are missing in the recording): the gallery blurs and goes
    // almost black 37.80 → 37.89 s; then a scaled copy of the Add New sheet zooms out of the + to full screen — 0.42× at
    // 37.957 s, 0.9× at 38.085 s, 1× at 38.183 s → critically damped, response ≈ 0.33 s, starting ≈ 80 ms after the tap
    val ncAddNewBg = iosSpring("M-NC-ADDNEW.bg", "Add New: gallery blurs behind", response = 0.15f, dampingFraction = 1f)
    // lock-wallpaper-editor recording 5.25–5.57 s (better frames): blur 5.25 → 5.41 s, card 0.45× at 5.44 s, full at 5.57 s
    val ncAddNewDelay = tunable("M-NC-ADDNEW.delay", "Add New: zoom starts after", "Notification Center", 160f, 0f, 400f, "ms")
    val ncAddNew = iosSpring("M-NC-ADDNEW", "Add New sheet zooms from +", response = 0.28f, dampingFraction = 1f)
    val ncAddNewOut = iosSpring("M-NC-ADDNEW.out", "Add New sheet back into +", response = 0.3f, dampingFraction = 1f)
    // several lock screens (user's recording lock-wallpaper-editor 2026-11-30):
    // gallery paging — cards 282 pt + 24 pt gap; after release critically damped [MEASURED] 34.29–34.76 s, rms 0.8 pt
    val ncGalleryPage = iosSpring("M-NC-GALLERY-PAGE", "Lock gallery: page", response = 0.47f, dampingFraction = 1f)
    // "Add" → Set as Wallpaper Pair panel slides up to 448 pt [MEASURED] 27.19–27.6 s, rms 1 pt
    val ncPair = iosSpring("M-NC-PAIR", "Wallpaper pair panel in", response = 0.41f, dampingFraction = 0.96f)
    // Featured card → new-face editor: the card zooms to full screen (18.0–18.4 s; the first frames are missing) [ESTIMATED]
    val ncNewZoom = iosSpring("M-NC-NEWZOOM", "Featured card zooms into the editor", response = 0.35f, dampingFraction = 1f)
    // the editor's clock, boxes and buttons fade in after the zoom (18.58–18.7 s) [MEASURED visually]
    val ncNewChromeDelay = tunable("M-NC-NEWZOOM.chrome", "Editor chrome after the zoom", "Notification Center", 380f, 0f, 800f, "ms")
    // M-NC-LIST — the notification list pushed out of view / pulled back in [user's iPhone recording 12-01, 6 fps:
    // released at ≈ 1.0 s, gone by ≈ 1.5 s; pulled up too little at 5.8 s, sunk again by 7.0 s] [ESTIMATED from those frames]
    // [MEASURED fit 2026-12-01, 12-01 00:12 video, first card tracked with scale per frame]: pushed out 0.98–1.32 s
    // (2.1 pt), pulled back 8.18–8.88 s (4.7 pt) — both much calmer than the 0.36 s used before
    val ncListHide = iosSpring("M-NC-LIST", "Notification list: slides out", response = 0.69f, dampingFraction = 1f)
    val ncListShow = iosSpring("M-NC-LIST.show", "Notification list: comes back", response = 0.88f, dampingFraction = 1f)
    val ncListHideAt = tunable("M-NC-LIST.hideAt", "Notification list: pushed down this far hides it", "Notification Center", 70f, 20f, 200f, "pt")
    val ncListShowAt = tunable("M-NC-LIST.showAt", "Notification list: pulled up this far shows it", "Notification Center", 120f, 30f, 300f, "pt")
    val ncListFling = tunable("M-NC-LIST.fling", "Notification list: fling that hides / shows at once", "Notification Center", 600f, 100f, 3000f, "pt/s")
    // cards gather behind the first one as the list is pushed down, and fan out as it comes back in [user's iPhone
    // recordings 12-01: 0.5–1.3 s / 18.55–19.7 s]; fully gathered after this much drop [ESTIMATED]
    val ncListGather = tunable("M-NC-LIST.gather", "Notification list: cards gathered after this drop", "Notification Center", 140f, 40f, 400f, "pt")
    // a stack fans out of its top card / folds back in [recording 12-01, 9.8–10.2 s]
    val ncStackFan = iosSpring("M-NC-STACK.fan", "Notification stack: cards fan out / in", response = 0.60f, dampingFraction = 0.90f) // [MEASURED fit 12-01 00:12 9.78–10.4 s, 0.4 pt] (was 0.36)
    val ncWidgetSlot = iosSpring("M-NC-WIDGET", "Lock widgets: spring into their place after a drag", response = 0.35f, dampingFraction = 0.86f) // [ESTIMATED] recording 12-01
    val ncStack = iosSpring("M-NC-STACK", "Notification stack expand: cards below move", response = 0.59f, dampingFraction = 0.83f) // [MEASURED fit 12-01 00:12 9.80–10.4 s, 146 pt, 4.2 pt] (was 0.4 / 0.86)

    // M-GET — store-style Get button of the plugins (Settings › Plugins, setup): the capsule shrinks into a ring, a short
    // spinner, the ring fills with the download, then it grows back into an "Open" capsule. [ESTIMATED] from the App
    // Store's look (no recording yet, RESEARCH "Plugins: Get button"). Our ZIPs load in a blink, so the ring never fills
    // faster than M-GET.fill — the sequence stays readable.
    val getMorph = iosSpring("M-GET.morph", "Get button ↔ ring", response = 0.35f, dampingFraction = 0.86f)
    val getWaitMin = tunable("M-GET.wait", "Get: spinner at least", "Plugins", 600f, 0f, 2000f, "ms")
    val getSpinMs = tunable("M-GET.spin", "Get: one spinner turn", "Plugins", 900f, 200f, 3000f, "ms")
    val getFillMs = tunable("M-GET.fill", "Get: full ring at the earliest after", "Plugins", 1100f, 0f, 4000f, "ms")
    val getHold = tunable("M-GET.hold", "Get: full ring holds", "Plugins", 200f, 0f, 1000f, "ms")
    val getPress = tunable("M-GET.press", "Get: pressed scale", "Plugins", 0.92f, 0.7f, 1f, "×")

    // M-ABOUT — Settings › About software update [ESTIMATED] like the system's Software Update page: the update card
    // grows in when a release is found, the download bar follows the bytes smoothly (spinner: M-GET.spin)
    val aboutReveal = iosSpring("M-ABOUT.reveal", "About: update card grows in", response = 0.35f, dampingFraction = 1f)
    val aboutProgress = iosSpring("M-ABOUT.progress", "About: download bar", response = 0.3f, dampingFraction = 1f)

    // M-HINT — gesture hint after activating a plugin (user, 2026-11-30): a finger dot appears where the pull starts,
    // presses, slides down with a trail, fades, repeats. [ESTIMATED] like the system's onboarding hints
    val hintIn = tunable("M-HINT.in", "Hint: finger appears", "Plugins", 220f, 0f, 1000f, "ms")
    val hintPress = tunable("M-HINT.press", "Hint: finger presses", "Plugins", 160f, 0f, 1000f, "ms")
    val hintTravel = tunable("M-HINT.travel", "Hint: finger slides down", "Plugins", 750f, 100f, 3000f, "ms")
    val hintDistance = tunable("M-HINT.distance", "Hint: slide distance", "Plugins", 190f, 40f, 600f, "pt")
    val hintOut = tunable("M-HINT.out", "Hint: finger fades", "Plugins", 260f, 0f, 1000f, "ms")
    val hintPause = tunable("M-HINT.pause", "Hint: pause before the next round", "Plugins", 650f, 0f, 3000f, "ms")
    val hintDim = iosSpring("M-HINT.dim", "Hint: dimming in/out", response = 0.3f, dampingFraction = 1f)

    // Volume plugin [MEASURED user's iPhone recordings 12-01 17:19 + 17:23] unless marked
    // fitted to the recording's per-frame positions (least squares, error ≤ 2 px): slide 0 → 31 px from 1.00 s,
    // the pill's bottom 1045 → 1178 (1.65 s) → 1170 px from 0.95 s
    val volAppearDelay = tunable("M-VOL.delay", "Volume pill: comes out after the press", "Volume", 125f, 0f, 500f, "ms") // crescent 0.88 s → pill 0.95–1.00 s
    val volSlide = iosSpring("M-VOL.slide", "Volume pill: slides out of the edge", response = 0.35f, dampingFraction = 1f) // [MEASURED fit]
    val volIn = iosSpring("M-VOL.in", "Volume pill: grows to full size, overshoots and settles slowly", response = 0.94f, dampingFraction = 0.7f) // [MEASURED fit]
    val volMorphDelay = tunable("M-VOL.morphDelay", "Volume pill: turns thin this long after the press", "Volume", 70f, 0f, 400f, "ms") // press 2.00 → 2.07 s
    val volMorph = iosSpring("M-VOL.morph", "Volume pill → thin bar on the next press", response = 0.43f, dampingFraction = 0.9f) // [MEASURED fit] right edge 153 → 39 px, 2.07–2.50 s
    // hiding [MEASURED fit, 1.4 px, video 2 14.49–14.65 s]: the bar slides into the edge as a whole, slow at first, then faster — a spring aimed one bar-width past hidden
    val volOut = iosSpring("M-VOL.out", "Volume bar slides back into the edge", response = 0.68f, dampingFraction = 1f)
    val volHideAfter = tunable("M-VOL.hide", "Volume bar: slides away after the last release", "Volume", 1300f, 300f, 5000f, "ms") // 9.33 → 10.63 s, single press 11.73 → 13.07 s (0.95 s was one outlier)
    val volLevel = iosSpring("M-VOL.level", "Volume level follows a press", response = 0.28f, dampingFraction = 0.9f) // [MEASURED fit, 0.5 px] fill top 958 → 981 px, 3.62 s
    val volPress = iosSpring("M-VOL.press", "Button crescent + push: in", response = 0.25f, dampingFraction = 0.85f) // [MEASURED fit, ≤ 1.1 px] crescent 0 → 15 px, push 18 → 33 px, 2.55 s
    val volPressOut = iosSpring("M-VOL.pressOut", "Button crescent + push: out", response = 0.26f, dampingFraction = 0.8f) // [MEASURED fit, ≤ 0.7 px] 3.06 s
    val volPressMin = tunable("M-VOL.pressMin", "Button crescent: shown at least", "Volume", 130f, 0f, 400f, "ms") // held 2.10–2.13 s after a tap
    val volHold = iosSpring("M-VOL.hold", "At the end: bar stretches while the button is held", response = 1.05f, dampingFraction = 1f) // [MEASURED fit, 3.8 px] top 757 → 672 px, 11.70 s (video 2)
    val volStretchBack = iosSpring("M-VOL.back", "Stretched bar springs back", response = 0.54f, dampingFraction = 1f) // [MEASURED fit, 1.2 px] top 671 → 757 px, 11.12 s (video 2)
    val volGrow = iosSpring("M-VOL.grow", "Touched again: pill back to full size", response = 0.38f, dampingFraction = 0.85f) // as M-VOL.tapLen
    // tapping the thin bar [MEASURED fit 16.84–17.35 s, right edge 37 → 177 px, bottom 1157 → 1202 px]: width and length
    // grow on different springs — one 0.3 s spring for both was nearly twice as fast ("hectic", user 12-01)
    val volTapWidth = iosSpring("M-VOL.tapWidth", "Tapped: width grows into the pill", response = 0.5f, dampingFraction = 0.95f)
    val volTapLen = iosSpring("M-VOL.tapLen", "Tapped: length grows into the pill", response = 0.38f, dampingFraction = 0.85f)
    val volSnap = iosSpring("M-VOL.snap", "Volume setup: bar snaps to the nearest edge", response = 0.4f, dampingFraction = 0.78f) // [ESTIMATED]

    // M-ISLAND — Dynamic Island: compact ↔ expanded, appearing, second activity splitting off [ESTIMATED]
    val islandOpen = iosSpring("M-ISLAND.open", "Island – expand", response = 0.42f, dampingFraction = 0.76f)
    val islandClose = iosSpring("M-ISLAND.close", "Island – collapse", response = 0.38f, dampingFraction = 0.86f)
    val islandShow = iosSpring("M-ISLAND.show", "Island – activity appears / leaves", response = 0.45f, dampingFraction = 0.78f)
    val islandPress = iosSpring("M-ISLAND.press", "Island – swells while held", response = 0.3f, dampingFraction = 0.8f)
    val islandPressScale = tunable("M-ISLAND.pressScale", "Island – size while held", "Dynamic Island", 1.05f, 1f, 1.2f, "×")
    val islandHold = tunable("M-ISLAND.hold", "Island – hold until it expands", "Dynamic Island", 350f, 100f, 1000f, "ms")
    val islandAlert = tunable("M-ISLAND.alert", "Island – stays expanded on its own", "Dynamic Island", 5000f, 1000f, 15000f, "ms")
    val islandStarted = tunable("M-ISLAND.started", "Island – a timer just started stays expanded", "Dynamic Island", 3500f, 1000f, 8000f, "ms") // [MEASURED] ≈ 3–4 s
    val islandDecline = tunable("M-ISLAND.decline", "Island – swipe up on a ringing call to decline", "Dynamic Island", 24f, 12f, 60f, "pt") // [ESTIMATED]
    val islandText = tunable("M-ISLAND.text", "Island – changed text blurs over", "Dynamic Island", 250f, 100f, 600f, "ms") // [ESTIMATED]
    val islandNotice = tunable("M-ISLAND.notice", "Island – system message stays", "Dynamic Island", 2500f, 1000f, 8000f, "ms")
    // M-ASK — "Search or Ask" grows out of the island [MEASURED] video, 30 fps: full width after 2 frames, settled after ≈ 8
    val askOpen = iosSpring("M-ASK", "Search or Ask opens / closes", response = 0.32f, dampingFraction = 0.86f)

    // M-BANNER — a notification zooms out of its left end, stays, goes up
    val bannerAppear = iosSpring("M-BANNER.appear", "Banner – zooms in from the left", response = 0.4f, dampingFraction = 1f) // [MEASURED] iOS 27 video, 30 fps
    val bannerIn = iosSpring("M-BANNER.in", "Banner – back into place after a drag", response = 0.5f, dampingFraction = 0.82f) // [ESTIMATED]
    val bannerOut = iosSpring("M-BANNER.out", "Banner – goes up", response = 0.35f, dampingFraction = 1f)
    val bannerStay = tunable("M-BANNER.stay", "Banner – stays", "Notifications", 5000f, 1000f, 15000f, "ms")

    // M-TWEAK-PAGE — page effects (Settings › Tweaks), per page of swipe distance [ESTIMATED, no original to measure]
    const val TWEAK_CUBE_DEG = 90f
    const val TWEAK_BARREL_DEG = 70f
    const val TWEAK_BARREL_SHRINK = 0.22f
    const val TWEAK_STACK_SHRINK = 0.3f
    const val TWEAK_SPIN_DEG = 30f
    const val TWEAK_CAMERA = 14f
    /** M-TWEAK-DOCK: how much of its release speed (s of travel) the scrolling dock carries before it snaps to an icon. */
    const val TWEAK_DOCK_FLING = 0.15f
}
