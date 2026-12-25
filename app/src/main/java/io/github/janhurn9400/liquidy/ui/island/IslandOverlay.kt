package io.github.janhurn9400.liquidy.ui.island

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.ObserverHandle
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import io.github.janhurn9400.liquidy.data.Haptics
import io.github.janhurn9400.liquidy.data.LiveActivities
import io.github.janhurn9400.liquidy.data.OverlayOwner
import io.github.janhurn9400.liquidy.data.StatusOverlay
import io.github.janhurn9400.liquidy.data.SystemNotices
import io.github.janhurn9400.liquidy.design.IslandLayout as L
import io.github.janhurn9400.liquidy.motion.Motion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The Dynamic Island: a black pill around the front camera that shows the running [LiveActivities] over the home screen and
 * every app (accessibility overlay of the app's service). One activity: picture left, live value right of the camera; two:
 * the second splits off as a circle. Tap = open the app, hold = expanded with buttons, swipe towards the middle = put
 * it away (an empty pill stays; swipe out from the middle or tap it to bring it back). [SystemNotices] (charging, silent
 * mode …) widen it for a moment. Without an activity or a message there is no window at all. Not on the lock screen, in landscape, in Duo style, or for the app that is itself in front.
 *
 * The window is only as large as the pill, so everything beside it stays touchable; while expanded it takes the top strip
 * of the screen and a touch outside the pill collapses it.
 */
object IslandOverlay {
    private const val PREFS = "island"

    /** User setting (Settings › Appearance › Status Bar), off by default. */
    var enabled by mutableStateOf(false)
        private set

    /** A Notification Center (the home's or the one over apps) is down: the activities are listed there. */
    private var coveredBy by mutableStateOf<Set<Any>>(emptySet())
    val covered: Boolean get() = coveredBy.isNotEmpty()
    fun cover(owner: Any, on: Boolean) { coveredBy = if (on) coveredBy + owner else coveredBy - owner }

    /** The original's width between the two halves; off = only as wide as the camera needs, clear of Android's status icons. */
    var wideGap by mutableStateOf(false)
        private set

    fun load(c: Context) {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        enabled = p.getBoolean("on", false); wideGap = p.getBoolean("wide", false)
    }
    fun setWide(c: Context, on: Boolean) {
        wideGap = on
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("wide", on).apply()
    }
    fun set(c: Context, on: Boolean) {
        enabled = on
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
    }

    private var host: AccessibilityService? = null
    private var scope: CoroutineScope? = null
    private var writes: ObserverHandle? = null
    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null
    private var large = false

    /** Put away with a swipe (keys); a new activity shows the island again. */
    private var away by mutableStateOf<Set<String>>(emptySet())
    /** Expanded activity, null = compact. */
    private var expandedKey by mutableStateOf<String?>(null)
    private var alertJob: Job? = null
    private val rang = HashSet<String>()
    /** Bumped on rotation / resize. */
    private var screenTick by mutableStateOf(0)

    fun attach(s: AccessibilityService) {
        detach()
        host = s; load(s)
        val sc = MainScope().also { scope = it }
        // Compose only announces state changes once some ComposeView exists; after a boot the service may be alone
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val due = java.util.concurrent.atomic.AtomicBoolean()
        writes = Snapshot.registerGlobalWriteObserver {
            if (due.compareAndSet(false, true)) main.post { due.set(false); Snapshot.sendApplyNotifications() }
        }
        SystemNotices.start(s)
        sc.launch { snapshotFlow { screenTick; listOf(wanted(), activities().size, messageShown, wideGap, byChip()) }.collect { sync() } }
        // an incoming call opens on its own
        sc.launch {
            snapshotFlow { LiveActivities.all.filter { it.ringing }.map { it.key } }.collect { keys ->
                if (expandedKey in rang && expandedKey !in keys) expandedKey = null // answered or over
                rang.retainAll(keys.toSet())
                // the call banner stays for as long as it rings
                keys.firstOrNull { rang.add(it) }?.let { alert(it, Float.POSITIVE_INFINITY) }
            }
        }
        // and so does a countdown that has just been started, for a moment (the original's "Start Timer")
        sc.launch {
            val known = HashSet<String>()
            snapshotFlow { LiveActivities.all.filter { it.kind == LiveActivities.Kind.Timer && it.countDown }.map { it.key to it.seen } }.collect { timers ->
                known.retainAll(timers.map { it.first }.toSet())
                timers.firstOrNull { (key, seen) -> known.add(key) && System.currentTimeMillis() - seen < JUST_STARTED_MS }
                    ?.let { (key, _) -> if (running().any { it.key == key }) alert(key, Motion.islandStarted.value) }
            }
        }
    }

    fun detach() { SystemNotices.stop(); messageShown = false; scope?.cancel(); scope = null; writes?.dispose(); writes = null; remove(); host = null }

    fun state(): String = "Island host=${host != null} enabled=$enabled covered=$covered running=${running().map { it.kind.name + ":" + it.pkg }} " +
        "away=${away.size} wanted=${wanted()} window=${view?.isAttachedToWindow}"

    fun onConfigChanged() { expandedKey = null; remove(); screenTick++ }

    /** What may stand in the island right now: not the app in front, it shows that itself. */
    private fun running() = LiveActivities.onIsland.filter { StatusOverlay.atHome || it.pkg != StatusOverlay.frontApp }
    /** How far swipes across the island have moved on through the activities (iPhone User Guide, "Dynamic Island"). */
    private var turn by mutableStateOf(0)
    private fun activities(): List<LiveActivities.Activity> {
        val list = running().filter { it.key !in away }
        if (list.size < 2) return list
        val first = Math.floorMod(turn, list.size)
        return list.drop(first) + list.take(first)
    }

    private fun wanted() = enabled && StatusOverlay.phone && !StatusOverlay.screenLocked && !StatusOverlay.shadeOpen && !covered &&
        (running().isNotEmpty() || SystemNotices.current != null)

    /** A message is on screen, until the island has narrowed again: the window stays wide that long. */
    private var messageShown by mutableStateOf(false)

    private fun alert(key: String, stays: Float = Motion.islandAlert.value) {
        away = away - key; expandedKey = key
        alertJob?.cancel()
        alertJob = if (stays.isInfinite()) null else scope?.launch { delay(stays.toLong()); if (expandedKey == key) expandedKey = null }
    }

    // ── window ───────────────────────────────────────────────────────────────

    /** px the island reaches to each side of the screen's middle — the pull zones in the status bar start beyond it. */
    var reachPx by mutableFloatStateOf(0f)
        private set

    /** Width in pt between the two halves: the original's, or no more than the camera in the middle needs. */
    internal fun middle(cameraPt: Float?, wide: Boolean): Float =
        if (wide) L.idle.value else max(L.FIT_MIN, (cameraPt ?: 0f) + 2 * L.FIT_MARGIN).coerceAtMost(L.idle.value)

    /** Over an app Android shows its own chip for a timer or a call beside the clock: the pill stays clear of it. */
    private fun byChip(kind: LiveActivities.Kind? = running().firstOrNull()?.kind) =
        StatusOverlay.overApp && (kind == LiveActivities.Kind.Timer || kind == LiveActivities.Kind.Call)

    private fun middlePx(wm: WindowManager, d: Float, chip: Boolean = byChip()) =
        middle(camera(wm, d)?.let { it.width() / d }, wideGap && !chip) * d

    private fun reach(wm: WindowManager, d: Float, count: Int): Float {
        val half = if (messageShown || SystemNotices.current != null) L.noticeSide.value else if (byChip()) L.sideByChip.value else L.side.value
        return middlePx(wm, d) / 2 + max(half, if (count > 1) L.gap.value + L.height.value else 0f) * d
    }

    /** The camera in the middle of the top edge, null = none there. */
    private fun camera(wm: WindowManager, d: Float): android.graphics.Rect? {
        val m = wm.currentWindowMetrics
        return m.windowInsets.displayCutout?.boundingRectTop?.takeIf { !it.isEmpty && abs(it.exactCenterX() - m.bounds.width() / 2f) < CENTRED * d }
    }

    private fun sync() {
        val s = host ?: return
        val live = running().map { it.key }.toSet()
        if (away.any { it !in live && LiveActivities.all.none { a -> a.key == it } }) away = away.filter { k -> LiveActivities.all.any { it.key == k } }.toSet()
        if (expandedKey != null && expandedKey !in live) expandedKey = null
        val wm = s.getSystemService(WindowManager::class.java)
        val d = s.resources.displayMetrics.density
        val tall = wm.currentWindowMetrics.bounds.height() / d >= io.github.janhurn9400.liquidy.design.StatusOverlayLayout.PHONE_MIN_HEIGHT
        if (!wanted() || !tall) { expandedKey = null; leaving = view != null; if (view == null) setReach(0f); return }
        leaving = false
        ensure(s, wm)
        setReach(reach(wm, d, activities().size))
        resize()
    }

    /** Set when the last activity ended: the pill shrinks away first, then the window goes. */
    private var leaving by mutableStateOf(false)

    private fun setReach(px: Float) { if (reachPx != px) { reachPx = px; StatusOverlay.placeZones() } }

    private fun params(s: AccessibilityService, wm: WindowManager, large: Boolean): WindowManager.LayoutParams {
        val d = s.resources.displayMetrics.density
        val top = topPx(wm, d)
        val slack = (SLACK * d).roundToInt()
        return WindowManager.LayoutParams(
            if (large) WindowManager.LayoutParams.MATCH_PARENT else (reach(wm, d, activities().size) * 2).roundToInt() + 2 * slack,
            if (large) (L.WINDOW_H * d).roundToInt() else (top + L.height.value * d).roundToInt() + slack,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            title = "Liquidy Dynamic Island"
        }
    }

    /** Top of the pill: centred on a camera in the middle of the top edge, else as far down as the original's. */
    private fun topPx(wm: WindowManager, d: Float): Float {
        val cam = camera(wm, d)
        return if (cam != null) (cam.exactCenterY() - L.height.value * d / 2).coerceAtLeast(0f) else L.top.value * d
    }

    private fun ensure(s: AccessibilityService, wm: WindowManager) {
        if (view != null) return
        val d = s.resources.displayMetrics.density
        val top = topPx(wm, d)
        val width = wm.currentWindowMetrics.bounds.width().toFloat()
        val o = OverlayOwner().also { owner = it; it.start() }
        val v = ComposeView(s).apply {
            setViewTreeLifecycleOwner(o); setViewTreeSavedStateRegistryOwner(o)
            setContent {
                // the pill's size is fixed: a larger system font would cut its text off
                val density = androidx.compose.ui.platform.LocalDensity.current
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(density.density, minOf(density.fontScale, 1f))) { Island(d, top, width) }
            }
        }
        // a touch anywhere else collapses it (the window isn't touch modal: the app below still gets that touch)
        v.setOnTouchListener { _, ev -> if (ev.actionMasked == android.view.MotionEvent.ACTION_OUTSIDE) { expandedKey = null; true } else false }
        large = false
        runCatching { wm.addView(v, params(s, wm, false)); view = v }.onFailure { android.util.Log.w("IslandOverlay", "addView", it); o.stop(); owner = null }
    }

    /** Large before it grows, small again only after it has shrunk. */
    private fun resize(to: Boolean = large) {
        val s = host ?: return; val v = view ?: return
        large = to
        val wm = s.getSystemService(WindowManager::class.java)
        runCatching { wm.updateViewLayout(v, params(s, wm, to)) }
    }

    private fun remove() {
        val v = view ?: return
        runCatching { host?.getSystemService(WindowManager::class.java)?.removeView(v) }
        owner?.stop(); owner = null; view = null; large = false; leaving = false
        setReach(0f)
    }

    // ── drawing ──────────────────────────────────────────────────────────────

    @Composable
    private fun Island(d: Float, top: Float, screenW: Float) {
        val list = activities()
        val open = remember { Animatable(0f) }      // 0 compact … 1 expanded
        val show = remember { Animatable(0f) }      // 0 empty pill … 1 with its two halves
        val exist = remember { Animatable(0f) }     // the pill itself
        val split = remember { Animatable(0f) }     // second activity detached
        val press = remember { Animatable(1f) }
        val message = remember { Animatable(0f) }   // 0 activities … 1 a system message
        val anim = rememberCoroutineScope() // carries the frame clock (the service's scope has none)
        // the last contents stay while they animate out
        val main = remember { mutableStateOf<LiveActivities.Activity?>(null) }
        val second = remember { mutableStateOf<LiveActivities.Activity?>(null) }
        val big = remember { mutableStateOf<LiveActivities.Activity?>(null) }
        val notice = SystemNotices.current
        val said = remember { mutableStateOf<SystemNotices.Notice?>(null) }
        if (notice != null) said.value = notice
        list.firstOrNull()?.let { main.value = it }
        list.getOrNull(1)?.let { second.value = it }
        val chip = byChip(main.value?.kind)
        val compactSide = if (chip) L.sideByChip.value else L.side.value
        val middle = if (host != null) middlePx(host!!.getSystemService(WindowManager::class.java), d, chip) / d else L.idle.value
        LiveActivities.all.firstOrNull { it.key == expandedKey }?.let { big.value = it }
        LaunchedEffect(leaving) {
            exist.animateTo(if (leaving) 0f else 1f, Motion.islandShow.spec())
            if (leaving) remove()
        }
        val filled = list.isNotEmpty() || notice != null
        val two = list.size > 1 && notice == null
        LaunchedEffect(filled) { show.animateTo(if (filled) 1f else 0f, Motion.islandShow.spec()) }
        LaunchedEffect(two) { split.animateTo(if (two) 1f else 0f, Motion.islandShow.spec()) }
        LaunchedEffect(notice != null) {
            if (notice != null) { messageShown = true; expandedKey = null }
            message.animateTo(if (notice != null) 1f else 0f, Motion.islandShow.spec())
            if (notice == null) messageShown = false
        }
        LaunchedEffect(expandedKey != null) {
            if (expandedKey != null) { resize(true); open.animateTo(1f, Motion.islandOpen.spec()) }
            else { open.animateTo(0f, Motion.islandClose.spec()); if (large) resize(false) }
        }
        var bigH by remember { mutableFloatStateOf(L.expandedMin.value * d) }
        val bigW = minOf(screenW - 2 * L.expandedSide.value * d, L.MAX_W * d)
        val h0 = L.height.value * d
        val dark = androidx.compose.foundation.isSystemInDarkTheme()

        /** The pill in this window's px ([w] = window width). */
        fun pill(w: Float): Rect {
            val o = open.value; val e = exist.value.coerceAtLeast(0f)
            val side = compactSide + (L.noticeSide.value - compactSide) * message.value
            val left = (middle / 2 + side * show.value) * d * e
            val right = (middle / 2 + side * show.value * (1f - split.value)) * d * e
            fun mix(a: Float, b: Float) = a + (b - a) * o
            val h = mix(h0 * e, bigH)
            val k = press.value * (1f - o) + o
            val l = mix(left, bigW / 2) * k; val r = mix(right, bigW / 2) * k
            return Rect(w / 2 - l, top + (h0 - h0 * e) / 2 * (1f - o), w / 2 + r, top + (h0 - h0 * e) / 2 * (1f - o) + h * k)
        }
        fun circle(w: Float): Rect {
            // splits off the pill's right end
            val at = w / 2 + middle / 2 * d + (L.gap.value * d + h0) * split.value - h0
            return Rect(Offset(at, top), Size(h0, h0))
        }

        Box(Modifier.fillMaxSize()
            .pointerInput(middle, compactSide) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val w = size.width.toFloat()
                    val onPill = pill(w).inflate(TOUCH_SLACK * d).contains(down.position)
                    val onCircle = split.value > 0.5f && open.value < 0.5f && circle(w).inflate(TOUCH_SLACK * d).contains(down.position)
                    if (!onPill && !onCircle) { expandedKey = null; return@awaitEachGesture }
                    down.consume(); alertJob?.cancel()
                    if (SystemNotices.current != null) { SystemNotices.dismiss(); return@awaitEachGesture } // a touch puts a message away
                    val target = if (onCircle && !pill(w).contains(down.position)) second.value else if (open.value > 0.5f) big.value else main.value
                    val isOpen = expandedKey != null
                    if (!isOpen) anim.launch { press.animateTo(Motion.islandPressScale.value, Motion.islandPress.spec()) }
                    val slop = viewConfiguration.touchSlop
                    var moved = Offset.Zero; var up = false
                    val search = io.github.janhurn9400.liquidy.ui.search.SearchOverApps
                    var searching = false; var done = false; var held = false
                    try {
                    held = withTimeoutOrNull(Motion.islandHold.value.toLong()) {
                        while (true) {
                            val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            moved = c.position - down.position
                            if (!c.pressed) { up = true; break }
                            c.consume()
                            if (moved.getDistance() > slop) break
                        }
                    } == null
                    if (held && !isOpen && target != null && list().isNotEmpty()) {
                        view?.let { Haptics.tick(it) }
                        expandedKey = target.key
                    } else if (!up) while (true) { // a swipe: follow it to its end
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        moved = c.position - down.position
                        if (!c.pressed) { up = true; break }
                        c.consume()
                        // downwards: search, which follows the finger
                        if (!isOpen && search.enabled && (searching || moved.y > slop && moved.y > abs(moved.x))) { searching = true; search.pull((moved.y - slop) / d) }
                    }
                    if (searching) { search.release(open = moved.y / d > Motion.searchCommit.value); done = true }
                    } finally { if (searching && !done) search.release(open = true) } // Android's top-edge gesture took it over
                    anim.launch { press.animateTo(1f, Motion.islandPress.spec()) }
                    val inwards = -moved.x * (down.position.x - w / 2)
                    when {
                        held || searching -> Unit
                        moved.getDistance() <= slop -> if (list().isEmpty()) away = emptySet() else if (target != null) {
                            expandedKey = null
                            LiveActivities.open(this@IslandOverlay.host ?: return@awaitEachGesture, target)
                        }
                        isOpen -> {
                            val ringing = LiveActivities.all.firstOrNull { it.key == expandedKey && it.ringing }
                            if (ringing == null) { if (moved.y < -slop || inwards > 0f) expandedKey = null }
                            // swiping up on the call banner declines (iPhone User Guide, "Answer or decline incoming calls")
                            else if (up && -moved.y > Motion.islandDecline.value * d && -moved.y > abs(moved.x)) {
                                ringing.actions.firstOrNull { it.ends }?.let { a -> this@IslandOverlay.host?.let { LiveActivities.perform(it, a) } }
                                expandedKey = null
                            }
                        }
                        abs(moved.x) > abs(moved.y) -> when {
                            away.isNotEmpty() && inwards <= 0f -> away = emptySet()
                            list().size > 1 -> turn += if (moved.x < 0f) 1 else -1
                            inwards > 0f -> away = away + list().map { it.key }
                        }
                    }
                }
            }
            .drawBehind {
                val r = pill(size.width)
                if (split.value > 0.001f) {
                    val c = circle(size.width); val a = (1f - open.value * 3f).coerceIn(0f, 1f) * exist.value.coerceIn(0f, 1f)
                    drawRoundRect(Color.Black.copy(alpha = a), c.topLeft, c.size, CornerRadius(h0 / 2))
                }
                val corner = h0 / 2 + (L.expandedCorner.value * d - h0 / 2) * open.value.coerceIn(0f, 1f)
                val round = CornerRadius(minOf(corner, r.height / 2))
                if (r.width > 1f) drawRoundRect(Color.Black, r.topLeft, r.size, round)
                if (r.width > 1f && dark) {
                    val line = Stroke(L.KEY_LINE * d); val ink = Color.White.copy(alpha = L.KEY_ALPHA * exist.value.coerceIn(0f, 1f))
                    drawRoundRect(ink, r.topLeft, r.size, round, line)
                    if (split.value > 0.5f && open.value < 0.05f) circle(size.width).let { drawRoundRect(ink, it.topLeft, it.size, CornerRadius(h0 / 2), line) }
                }
            }) {
            val seen = { ((1f - open.value * 3f).coerceIn(0f, 1f) * ((show.value - 0.5f) * 2f).coerceIn(0f, 1f)) }
            val small = { seen() * (1f - message.value * 2f).coerceIn(0f, 1f) }
            if (open.value < 0.4f) {
                said.value?.takeIf { notice != null || message.value > 0.5f }?.let { n ->
                    val shown = { seen() * ((message.value - 0.5f) * 2f).coerceIn(0f, 1f) }
                    Half(shown, { w -> pill(w).left }, L.noticeSide.value, d, h0, top, Alignment.CenterStart) { NoticeLeading(n) }
                    Half(shown, { w -> pill(w).right - L.noticeSide.value * d }, L.noticeSide.value, d, h0, top, Alignment.CenterEnd) { NoticeTrailing(n) }
                }
                main.value?.let { a ->
                    Half(small, { w -> pill(w).left }, compactSide, d, h0, top, Alignment.CenterStart) { if (two && a.clock != null) Minimal(a) else CompactLeading(a) } // a countdown stays readable beside a second activity
                    Half({ small() * (1f - split.value * 2f).coerceIn(0f, 1f) }, { w -> pill(w).right - compactSide * d }, compactSide, d, h0, top, Alignment.CenterEnd) { CompactTrailing(a) }
                }
                if (split.value > 0.01f) second.value?.let { a ->
                    Box(Modifier.at({ w -> circle(w) }).graphicsLayer { alpha = small() * split.value.coerceIn(0f, 1f) }, contentAlignment = Alignment.Center) { Minimal(a) }
                }
            }
            val b = big.value
            if (b != null && (expandedKey != null || open.value > 0.05f)) {
                Box(Modifier
                    .layout { m, c ->
                        // laid out at its final width, revealed by the growing pill
                        val p = m.measure(Constraints(minWidth = bigW.roundToInt(), maxWidth = bigW.roundToInt()))
                        val h = p.height.toFloat().coerceIn(L.expandedMin.value * d, L.WINDOW_H * d - top - SLACK * d)
                        if (bigH != h) bigH = h
                        layout(c.maxWidth, c.maxHeight) { p.placeRelative(((c.maxWidth - bigW) / 2).roundToInt(), top.roundToInt()) }
                    }
                    .graphicsLayer {
                        val t = open.value
                        alpha = ((t - 0.3f) / 0.7f).coerceIn(0f, 1f)
                        val s = 0.85f + 0.15f * t; scaleX = s; scaleY = s
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                        val blur = (1f - t).coerceIn(0f, 1f) * 14f * d
                        renderEffect = if (blur > 0.5f) androidx.compose.ui.graphics.BlurEffect(blur, blur) else null
                        clip = true
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(L.expandedCorner.value.dp)
                    }) { ActivityCard(b, Modifier.padding(L.PAD.dp), island = true) }
            }
        }
    }

    private fun list() = activities()

    /** One half beside the camera, [left] px from the window's edge, content at its outer end (concentric with the pill). */
    @Composable
    private fun Half(alpha: () -> Float, left: (Float) -> Float, width: Float, d: Float, h: Float, top: Float, side: Alignment, content: @Composable () -> Unit) {
        Box(Modifier.at { w -> Rect(Offset(left(w), top), Size(width * d, h)) }.graphicsLayer { this.alpha = alpha() },
            contentAlignment = side) { Box(Modifier.padding(horizontal = L.halfInset.value.dp)) { content() } }
    }

    private fun Modifier.at(r: (Float) -> Rect) = layout { m, c ->
        val q = r(c.maxWidth.toFloat())
        val p = m.measure(Constraints.fixed(q.width.roundToInt().coerceAtLeast(0), q.height.roundToInt().coerceAtLeast(0)))
        layout(c.maxWidth, c.maxHeight) { p.place(q.left.roundToInt(), q.top.roundToInt()) }
    }

    private const val SLACK = 6f        // dp around the pill in its small window (overshoot, swelling)
    private const val TOUCH_SLACK = 4f
    private const val CENTRED = 24f     // dp a camera may lie off the middle
    private const val JUST_STARTED_MS = 3000L
}
