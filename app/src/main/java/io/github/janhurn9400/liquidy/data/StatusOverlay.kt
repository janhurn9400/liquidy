package io.github.janhurn9400.liquidy.data

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import io.github.janhurn9400.liquidy.design.StatusOverlayLayout as L
import io.github.janhurn9400.liquidy.ui.home.DuoStatusSymbols
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Duo style: the status symbols (clock + ring) float over other apps at the same spot as on the home screen, so the
 * look continues outside the launcher. Drawn by the optional accessibility service ([PowerButtonService]) as an
 * accessibility overlay: the app below stays full screen and is not moved (Android can only inset whole screen edges —
 * see docs/RESEARCH.md "Status symbols over apps"). The service learns which app is in front (package name only, to hide
 * the symbols over the launcher, the keyboard and System UI) and takes one screenshot per app switch, only to measure how
 * bright the app is behind the symbols (black on light apps, white on dark ones). The image stays in memory, is reduced to
 * one number and released at once; nothing is stored or sent. No periodic captures.
 *
 * Normal phone style ([phone]): Android's status bar stays as it is and nothing floats. Two invisible zones exactly as
 * tall as the status bar take the pulls of the original: right half → Control Center, left half → Notification Center.
 * They are there on the home screen too: a pull from the very top never reaches the launcher's own window, without
 * them Android's shade takes it.
 */
object StatusOverlay {
    private const val TOUCHES = 24
    private const val PREFS = "status_overlay"
    private const val UNKNOWN_APP = "?"
    private const val SYSTEM_UI = "com.android.systemui"
    private const val OPEN_ON_CANCEL = Float.MAX_VALUE // marker: Android took the pull over → open on the spring
    /** While Android's shade may open below our panel: dismiss it again after these delays (ms) [ESTIMATED]. */
    private val SHADE_DROP_MS = longArrayOf(60L, 350L, 900L)
    /** Looks at the status bar after a window event / a tap, and while it is hidden (ms) [ESTIMATED]. */
    private val BAR_CHECK_MS = longArrayOf(100L, 600L, 1500L)
    private const val BAR_POLL_MS = 1000L
    private const val NC_TOUCH_SHARE = 0.4f // the top-left pull zone: this share of the screen width
    private const val APP_ICON_PT = 40f

    /** User setting (Settings › Appearance › Status Bar, Duo only). Off by default: recommended with root, where the
     *  Control Center's switches work directly — without it every switch only opens Android's panel, tiring everywhere. */
    var enabled by mutableStateOf(false)
        private set

    /** User position offset on top of the default app pose (dp; + = right / down), Settings › Symbols over Apps. */
    var offsetX by mutableStateOf(0f)
        private set
    var offsetY by mutableStateOf(0f)
        private set
    /** Packages where the symbols don't float (Android's own status bar shows there instead). */
    var excluded by mutableStateOf<Set<String>>(emptySet())
        private set
    /** Settings page open: the symbols float over the launcher too, so the position sliders can be judged live. */
    private var previewing by mutableStateOf(false)
    /** True while the floating symbols preview over Liquidy's own settings (they then hide their own copy). */
    val isPreviewing: Boolean get() = previewing && host != null && enabled

    fun load(c: Context) {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        enabled = p.getBoolean("on", false)
        offsetX = p.getFloat("dx", 0f); offsetY = p.getFloat("dy", 0f)
        excluded = p.getStringSet("excluded", emptySet()).orEmpty().toSet()
    }

    fun setOffset(c: Context, dx: Float, dy: Float) {
        offsetX = dx.coerceIn(L.OFFSET_X_MIN, L.OFFSET_X_MAX); offsetY = dy.coerceIn(L.OFFSET_Y_MIN, L.OFFSET_Y_MAX)
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat("dx", offsetX).putFloat("dy", offsetY).apply()
        placeTouch()
    }

    fun setShownIn(c: Context, pkg: String, shown: Boolean) {
        excluded = if (shown) excluded - pkg else excluded + pkg
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet("excluded", excluded).apply()
        host?.let { update(it) }
    }

    fun setPreview(on: Boolean) {
        if (previewing == on) return
        previewing = on
        host?.let { update(it) }
    }
    fun set(c: Context, on: Boolean) {
        enabled = on
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
        host?.let { update(it); androidIcons(active() && !phone) }
    }

    private var host: AccessibilityService? = null
    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null
    private var foreground by mutableStateOf<String?>(null)
    /** Package in front (the launcher itself: see [atHome]) — the Dynamic Island leaves out what that app shows anyway. */
    val frontApp: String? get() = foreground
    private var color by mutableStateOf(Color.White)
    /** The floating symbols are hidden while the panel shows its own — by alpha, never by window visibility: showing a
     *  hidden window again takes the system a few frames (a visible blink at the hand-back). */
    private var floatingAlpha by mutableStateOf(1f)
    private val main = Handler(Looper.getMainLooper())
    // one screenshot per app switch, only for the symbol colour — no periodic captures (privacy, battery)
    private val sampler = Runnable { sample() }

    fun attach(s: AccessibilityService) {
        host = s
        load(s); FoldableStyle.load(s); OwnStatusBar.load(s); ShizukuShell.init(s)
        // started (boot, update) while something is open: no window event comes until the next switch — assume an app
        // is in front unless our home activity says otherwise (homeVisible)
        if (foreground == null) foreground = UNKNOWN_APP
        // the (invisible) window exists from the start, so even the first app open needs no window to appear
        if (active() && !phone) ensureWindow(s)
        s.registerReceiver(lockReceiver, android.content.IntentFilter().apply {
            addAction(android.content.Intent.ACTION_SCREEN_OFF); addAction(android.content.Intent.ACTION_SCREEN_ON)
            addAction(android.content.Intent.ACTION_USER_PRESENT)
        // exported: USER_PRESENT comes from System UI, not from the system's own uid, and would never arrive otherwise
        // (all three are protected broadcasts, no app can fake them)
        }, Context.RECEIVER_EXPORTED)
        locked = keyguardLocked(s)
        update(s)
    }

    fun detach() {
        host?.let { h -> runCatching { h.unregisterReceiver(lockReceiver) } }
        closeCc(); closeNc()
        removeWindow(); host = null
        androidIcons(false)
    }

    /** Normal phone style: only the two pull zones, no floating symbols. */
    val phone: Boolean get() = !FoldableStyle.duoStyle

    private fun active() = enabled && (phone || OwnStatusBar.enabled)

    /** Phone style: the Control Center's grid needs this much height — a phone in landscape keeps Android's own panels. */
    private fun roomy(s: AccessibilityService) =
        s.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds.height() / s.resources.displayMetrics.density >= L.PHONE_MIN_HEIGHT

    /** Phone style: no pull zones over Android's lock screen — its notifications must stay behind the lock. */
    private var locked by mutableStateOf(false)
    val screenLocked: Boolean get() = locked

    /** The Lock Screen's gallery or editor is up after an unlock: its top buttons must not lie under a pull zone. */
    private var lockEditing = false
    fun setLockEditing(on: Boolean) {
        if (lockEditing == on) return
        lockEditing = on
        host?.let { update(it) }
    }
    private fun keyguardLocked(c: Context) = c.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true
    private val lockReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: Context, i: android.content.Intent) {
            if (i.action == android.content.Intent.ACTION_SCREEN_OFF) host?.let { LockScreen.onScreenOff(it) }
            markLocked(when (i.action) {
                android.content.Intent.ACTION_SCREEN_OFF -> true
                android.content.Intent.ACTION_USER_PRESENT -> false
                else -> keyguardLocked(c)
            })
        }
    }

    private fun markLocked(on: Boolean) {
        locked = on
        if (!phone) return
        if (on) { closeCc(); closeNc() }
        host?.let { update(it) }
    }

    /** Rotated / resized: the zones and open panels were laid out for the old size. */
    fun onConfigChanged() {
        val s = host ?: return
        if (!phone) return
        closeCc(); closeNc(); hide(); update(s); checkStatusBar()
    }

    private var iconsHidden: Boolean? = null
    private var expandBlocked = false
    private var flagsSent: String? = null

    /**
     * Android's own status icons (clock, notifications, Wi-Fi, battery) would sit right next to ours: hide them all with
     * StatusBarManager disable flags via `cmd statusbar` — allowed for the shell user, so root or Shizuku (tested in the
     * emulator; an icon_blacklist or tint overlay left the battery / did nothing). Without either they stay.
     * While our Control Center is pulled or open, Android's shade must not expand too: its top-edge gesture reads the
     * same finger (both panels opened at once in the emulator) → statusbar-expansion is blocked meanwhile.
     */
    private fun androidIcons(hide: Boolean) { iconsHidden = hide; sendFlags() }

    internal fun blockExpand(on: Boolean) { if (expandBlocked != on) { expandBlocked = on; sendFlags() } }

    private fun sendFlags() {
        val flags = buildList {
            if (iconsHidden == true) addAll(listOf("clock", "notification-icons", "system-icons"))
            if (expandBlocked) add("statusbar-expansion")
        }.joinToString(" ").ifEmpty { "none" }
        if (flags == flagsSent) return
        // remembered only once it worked: right after boot the Shizuku binder / root probe may not be there yet
        Thread {
            if (Privileged.run("cmd statusbar send-disable-flag $flags")) main.post { flagsSent = flags }
        }.start()
    }

    private var home by mutableStateOf(false)
    val atHome: Boolean get() = home

    /**
     * Who draws the Duo symbols on the home screen: the launcher (true) or — while an app opens or closes — the floating
     * window, which carries them between the home pose and the smaller app pose (M-APP-OPEN / M-HOME-RETURN), so
     * the two sets are never on screen at once. The launcher hides its own while false.
     */
    var homeOwnsSymbols by mutableStateOf(true)
        private set
    private var leavingHome = false
    private var returning = false

    /** MainActivity resumed / paused: the launcher draws its own symbols (more reliable than window events — Liquidy's
     *  own app launch transition also reports window changes under its package). */
    val overApp: Boolean get() = !home

    fun homeVisible(on: Boolean) {
        home = on
        val s = host ?: run { homeOwnsSymbols = true; return }
        if (on && shown && floatingAlpha > 0f && !previewing && !phone) {
            // back home: grow into the home pose first, then the launcher takes over (onArrivedHome)
            returning = true; poseMode = PoseMode.Return; poseTick++
            color = Color.White // fades to the launcher's white while growing back
            main.removeCallbacks(sampler)
            return
        }
        // leaving home: the next app's window event comes later — assume an app (excluded ones hide again on their event)
        if (!on) { returning = false; leavingHome = true; foreground = UNKNOWN_APP }
        update(s)
        if (on) homeOwnsSymbols = true
    }

    /** The floating symbols reached the home pose: the launcher draws them again, the floating window can go. */
    private fun onArrivedHome() {
        if (!returning) return
        returning = false
        homeOwnsSymbols = true
        // two frames for the launcher to draw its own, then remove ours (no frame without symbols)
        main.postDelayed({ if (home) host?.let { update(it) } }, L.HANDOVER_MS)
    }

    /** Android's notification shade (or another System UI pane) is open: the symbols step aside. */
    var shadeOpen by mutableStateOf(false)
        private set

    /** Everything that decides whether something shows over apps (`adb shell dumpsys activity service …PowerButtonService`). */
    fun state(): String = "StatusOverlay host=${host != null} enabled=$enabled phone=$phone locked=$locked shadeOpen=$shadeOpen home=$home " +
        "foreground=$foreground roomy=${host?.let { roomy(it) }} excluded=${excluded.size} windows: touch=${describe(touch)} ncTouch=${describe(ncTouch)}"

    private fun describe(v: android.view.View?) = v?.let {
        val off = ((it.layoutParams as? WindowManager.LayoutParams)?.flags ?: 0) and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE != 0
        "${it.width}x${it.height} attached=${it.isAttachedToWindow} touchable=${!off}"
    }

    /** The last touches on the pull zones, for the service's dump: which zone, what, and where (screen px). */
    val touches = ArrayDeque<String>()
    private fun note(zone: String, ev: android.view.MotionEvent) {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_MOVE && touches.lastOrNull()?.startsWith("$zone move") == true) touches.removeLast()
        if (touches.size >= TOUCHES) touches.removeFirst()
        val what = android.view.MotionEvent.actionToString(ev.actionMasked).removePrefix("ACTION_").lowercase()
        touches.addLast("$zone $what x=${ev.rawX.toInt()} y=${ev.rawY.toInt()} t=${ev.eventTime}")
    }

    /** From TYPE_WINDOW_STATE_CHANGED: the package now in front ([changes] = AccessibilityEvent.contentChangeTypes). */
    fun onForeground(pkg: String?, changes: Int = 0) {
        val s = host ?: return
        if (pkg.isNullOrEmpty()) return
        // a missed unlock broadcast must not leave the pull zones off for good: an app coming up asks the keyguard again
        if (locked && !keyguardLocked(s)) markLocked(false)
        if (phone) checkStatusBar()
        // System UI: the shade reports "pane appeared" when it opens and "pane disappeared" when it closes (measured in
        // the emulator); after closing, the app below reports itself again
        if (pkg == SYSTEM_UI) {
            // only a pane appearing or going says anything about the shade; System UI also reports windows of its own
            // (status chips, volume, toasts) with neither, and each of those used to hide the island and the pull zones
            val gone = changes and AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_DISAPPEARED != 0
            val open = !gone && changes and AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_APPEARED != 0
            if (!open && !gone) return
            if (open && phone && (ccView != null || ncView != null)) dropShade(s)
            if (open != shadeOpen) { shadeOpen = open; update(s) }
            return
        }
        if (shadeOpen && pkg != defaultIme(s)) { shadeOpen = false; update(s) }
        if (pkg == foreground) return
        // the keyboard reports its own window, our own windows are decided by homeVisible: keep the app below
        if (pkg == defaultIme(s) || pkg == s.packageName) return
        foreground = pkg
        update(s)
    }

    private fun update(s: AccessibilityService) {
        if (home && returning) return // growing back into the home pose; onArrivedHome decides afterwards
        val pkg = foreground
        val shownHere = pkg !in excluded
        // in an app where the user turned the symbols off, Android's own status bar comes back
        // the settings preview only counts while Liquidy itself is in front (the page stays composed in the background)
        val preview = previewing && home && !phone
        androidIcons(active() && !phone && (home || shownHere))
        val usable = !phone || (!locked && !lockEditing && roomy(s))
        val inApp = !home && pkg != null && pkg != "android" && shownHere
        val show = active() && usable && !shadeOpen && (preview || inApp || (phone && home))
        if (show) { show(s); main.removeCallbacks(sampler); if (!phone) main.postDelayed(sampler, L.SAMPLE_DELAY_MS) } else hide()
    }

    // The floating window stays added once created and is shown / hidden by alpha only: adding a window takes the
    // system a few frames until it is on screen — at app open the launcher had already let go of its symbols by then
    // (a hard cut). Removed only when the service stops.
    private var shown by mutableStateOf(false)
    private enum class PoseMode { App, Leave, Return }
    private var poseMode = PoseMode.App
    private var poseTick by mutableStateOf(0)
    /** False from a pose change until the floating window has applied it — never a frame in the old pose. */
    private var poseReady by mutableStateOf(true)

    private fun show(s: AccessibilityService) {
        val fromHome = leavingHome && !previewing
        leavingHome = false
        if (fromHome) { color = Color.White; poseMode = PoseMode.Leave; poseReady = false; poseTick++ } // launcher's are white
        else if (!shown) { poseMode = PoseMode.App; poseReady = false; poseTick++ }
        shown = true
        if (phone) dropSymbols() else ensureWindow(s)
        showTouch(s)
        showNcTouch(s)
    }

    private fun ensureWindow(s: AccessibilityService) {
        if (view != null) return
        val wm = s.getSystemService(WindowManager::class.java)
        val d = s.resources.displayMetrics.density
        val o = OverlayOwner().also { owner = it; it.start() }
        val v = ComposeView(s).apply {
            setViewTreeLifecycleOwner(o); setViewTreeSavedStateRegistryOwner(o)
            setContent {
                val info by rememberStatusInfo()
                val pose = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(1f) }
                androidx.compose.runtime.LaunchedEffect(poseTick) {
                    when (poseMode) {
                        PoseMode.Leave -> {
                            // leaving home: frames in the home pose on top of the launcher's first, then it lets go
                            pose.snapTo(0f); poseReady = true
                            androidx.compose.runtime.withFrameNanos { }; androidx.compose.runtime.withFrameNanos { }
                            homeOwnsSymbols = false
                            pose.animateTo(1f, io.github.janhurn9400.liquidy.motion.Motion.appOpen.spec())
                        }
                        PoseMode.Return -> {
                            pose.animateTo(0f, io.github.janhurn9400.liquidy.motion.Motion.homeReturn.spec())
                            onArrivedHome()
                        }
                        PoseMode.App -> { pose.snapTo(1f); poseReady = true }
                    }
                }
                val tint by androidx.compose.animation.animateColorAsState(color, label = "symbolColor")
                Box(Modifier.fillMaxSize().graphicsLayer {
                    alpha = if (shown && poseReady) floatingAlpha else 0f
                    val t = pose.value
                    val sc = 1f + (L.SCALE - 1f) * t
                    scaleX = sc; scaleY = sc
                    transformOrigin = TransformOrigin((L.WINDOW_W - L.COLUMN_FROM_RIGHT) / L.WINDOW_W, 0f)
                    translationY = (L.SHIFT_Y + offsetY) * d * t
                    translationX = (L.SHIFT_X + offsetX) * d * t
                }) {
                    DuoStatusSymbols(info, (L.WINDOW_W - L.COLUMN_FROM_RIGHT) * d, d, tint)
                }
            }
        }
        val lp = WindowManager.LayoutParams(
            (L.WINDOW_W * d).roundToInt(), (L.WINDOW_H * d).roundToInt(),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            title = "Liquidy status symbols"
        }
        runCatching { wm.addView(v, lp); view = v }.onFailure { android.util.Log.w("StatusOverlay", "addView", it); owner?.stop(); owner = null }
    }

    private fun hide() {
        main.removeCallbacks(sampler)
        shown = false
        val wm = host?.getSystemService(WindowManager::class.java)
        touch?.let { t -> runCatching { wm?.removeView(t) } }; touch = null
        ncTouch?.let { t -> runCatching { wm?.removeView(t) } }; ncTouch = null
    }

    private fun removeWindow() {
        hide()
        dropSymbols()
    }

    private fun dropSymbols() {
        val v = view ?: return
        runCatching { host?.getSystemService(WindowManager::class.java)?.removeView(v) }
        owner?.stop(); owner = null; view = null
    }

    // ── Control Center over apps (prototype) ─────────────────────────────────────────────────────────────
    // A tap on the symbols opens the Control Center in a full-screen overlay. Its blur is Android's own window
    // background blur (live, no screenshot — like the launcher's App Library, folder and search blur): small dialog
    // windows blur whatever app is behind (full screen: the panel's own window blurs behind it). Duo unfolded: only the right page, as BLUR_STEPS strips
    // from the hinge with a growing radius (the home screen fades its 4 own blur layers; windows can only step).
    private var touch: android.view.View? = null
    private var ccView: ComposeView? = null
    private var ccOwner: OverlayOwner? = null
    private var blurWindows: List<android.app.Dialog> = emptyList()
    private var ccModel: io.github.janhurn9400.liquidy.plugins.CcModel? = null
    private var pullPt = 0f
    private fun ccPlugin() = io.github.janhurn9400.liquidy.plugin.Plugins.loaded[io.github.janhurn9400.liquidy.plugins.CcPlugin.ID]
        as? io.github.janhurn9400.liquidy.plugins.CcPlugin
    private var pendingRelease: Float? = null

    private fun showTouch(s: AccessibilityService) {
        if (touch != null) return
        val wm = s.getSystemService(WindowManager::class.java)
        val d = s.resources.displayMetrics.density
        val t = android.view.View(s)
        // like the home screen's status column: a tap opens, a pull down follows the finger and opens/closes on release
        val slop = android.view.ViewConfiguration.get(s).scaledTouchSlop
        val bounds = wm.currentWindowMetrics.bounds
        val screenPt = bounds.height() / d
        val ph = phone
        var downX = 0f; var downY = 0f; var pulling = false
        var tracker: android.view.VelocityTracker? = null
        t.setOnTouchListener { _, ev ->
            if (ev.actionMasked == android.view.MotionEvent.ACTION_OUTSIDE) { checkStatusBar(); return@setOnTouchListener false }
            note("control", ev)
            when (ev.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX; downY = ev.rawY; pulling = false
                    blockExpand(true)
                    tracker?.recycle(); tracker = android.view.VelocityTracker.obtain().also { it.addMovement(ev) }
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    tracker?.addMovement(ev)
                    val dy = ev.rawY - downY
                    if (!pulling && dy > slop) { pulling = true; openCc(s, tap = false) }
                    if (pulling) { pullPt = (dy - slop).coerceAtLeast(0f) / d; ccModel?.pull(pullPt, screenPt) }
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    tracker?.addMovement(ev)
                    if (!pulling) passTap(ev, downX, downY, slop)
                    // a fast pull may be taken over before our first move past the slop arrives
                    if (ph && !pulling && ev.actionMasked == android.view.MotionEvent.ACTION_CANCEL && ev.rawY >= downY) {
                        pulling = true; openCc(s, tap = false)
                    }
                    if (pulling && ev.actionMasked == android.view.MotionEvent.ACTION_CANCEL) {
                        dropShade(s)
                        // a pull that starts inside the status bar zone is taken over by Android's own top-edge gesture
                        // after a few frames (measured: from the clock it cancels, from the ring it doesn't) — the user
                        // clearly pulled down, so finish opening on the panel's own spring
                        // after the finger's queued snaps (they run on the next frame and would cut the spring short)
                        // (kept as pending too: the panel's first frame may come later than that and would only pull)
                        pendingRelease = OPEN_ON_CANCEL
                        if (ccModel != null) main.postDelayed({ ccModel?.show() }, L.OPEN_AFTER_CANCEL_MS)
                    } else if (pulling) {
                        tracker?.computeCurrentVelocity(1000)
                        val v = (tracker?.yVelocity ?: 0f) / d
                        ccModel?.release(v) ?: run { pendingRelease = v }
                        // pulled too little to show anything: nothing will ever become visible → close it again
                        main.postDelayed({ if (ccModel?.visible == false) closeCc() }, L.CLOSE_CHECK_MS)
                    } else if (!ph && ev.actionMasked == android.view.MotionEvent.ACTION_UP) openCc(s, tap = true)
                    else blockExpand(false)
                    tracker?.recycle(); tracker = null; pulling = false
                }
            }
            true
        }
        val lp = WindowManager.LayoutParams(
            if (ph) zoneW(bounds.width()) else (L.TOUCH_W * d).roundToInt(),
            if (ph) statusBarPx(wm, d) else (L.TOUCH_H * d).roundToInt(),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                (if (ph) WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH else 0),
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            if (!ph) { x = touchX(d); y = touchY(d) }
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            title = "Liquidy status symbols touch"
        }
        // the symbols sit inside Android's right-edge back-gesture zone: without an exclusion the back gesture steals the
        // pull after a few frames (ACTION_CANCEL, measured in the emulator)
        t.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            v.systemGestureExclusionRects = listOf(android.graphics.Rect(0, 0, v.width, v.height))
        }
        if (ph) followStatusBar(t)
        runCatching { wm.addView(t, lp); touch = t }.onFailure { android.util.Log.w("StatusOverlay", "addView touch", it) }
    }

    /** Phone style: the zones are exactly as tall as the status bar, so the app's own toolbar below stays reachable. */
    internal fun statusBarPx(wm: WindowManager, d: Float): Int {
        val top = wm.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.statusBars()).top
        return if (top > 0) top else (L.PHONE_ZONE_FALLBACK_H * d).roundToInt()
    }

    /**
     * Phone style: an app that hides the status bar (video, game, camera) gets its top edge back — the zones let touches
     * through. Our windows lie above the status bar and are told no inset for it, so the window metrics are asked
     * instead, whenever something may have changed ([checkStatusBar]).
     */
    internal fun followStatusBar(t: android.view.View) {
        t.addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) { followed += v; checkStatusBar() }
            override fun onViewDetachedFromWindow(v: android.view.View) { followed -= v }
        })
    }

    private val followed = LinkedHashSet<android.view.View>()
    /** The metrics have reported the status bar as visible at least once; until then "hidden" is not believed. */
    private var barsSeen = false
    private val barCheck = Runnable { syncZones() }

    /** An app settles its system bars a moment after its window event or the tap that asked for it. */
    private fun checkStatusBar() {
        main.removeCallbacks(barCheck)
        BAR_CHECK_MS.forEach { main.postDelayed(barCheck, it) }
    }

    private fun syncZones() {
        val wm = host?.getSystemService(WindowManager::class.java) ?: return
        if (followed.isEmpty()) return
        val visible = wm.currentWindowMetrics.windowInsets.isVisible(android.view.WindowInsets.Type.statusBars())
        if (visible) barsSeen = true
        val hidden = barsSeen && !visible
        val off = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        followed.forEach { v ->
            val lp = v.layoutParams as? WindowManager.LayoutParams ?: return@forEach
            val want = if (hidden) lp.flags or off else lp.flags and off.inv()
            if (want != lp.flags) { lp.flags = want; runCatching { wm.updateViewLayout(v, lp) } }
        }
        // the bars can come back without an event we would see (a back swipe): look again while they are away
        if (hidden) main.postDelayed(barCheck, BAR_POLL_MS)
    }

    /**
     * Phone style without root / Shizuku: [blockExpand] can't stop Android's shade from opening on the same pull. It
     * opens below our panel (an accessibility overlay lies above it) → dismiss it there, before the panel is closed.
     */
    internal fun dropShade(s: AccessibilityService, force: Boolean = false) {
        if (!phone || Privileged.via != Privileged.Via.None) return
        SHADE_DROP_MS.forEach { ms ->
            main.postDelayed({
                if (force || ccView != null || ncView != null) {
                    s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
                    // System UI's "pane gone" event can be missed: the zones must not stay away, or the next pull is Android's
                    if (ms == SHADE_DROP_MS.last() && shadeOpen) { shadeOpen = false; update(s) }
                }
            }, ms)
        }
    }

    /** Phone style: how wide a pull zone is — half the status bar without the Dynamic Island in the middle. */
    private fun zoneW(screenW: Int) = (screenW * L.PHONE_ZONE_SHARE - io.github.janhurn9400.liquidy.ui.island.IslandOverlay.reachPx
        .coerceAtLeast(io.github.janhurn9400.liquidy.ui.search.SearchOverApps.reachPx)).roundToInt()

    /** The island appeared, changed its width or left: the pull zones make room. */
    fun placeZones() {
        if (!phone) return
        val wm = host?.getSystemService(WindowManager::class.java) ?: return
        val w = zoneW(wm.currentWindowMetrics.bounds.width())
        listOfNotNull(touch, ncTouch).forEach { t ->
            val lp = t.layoutParams as? WindowManager.LayoutParams ?: return@forEach
            if (lp.width != w) { lp.width = w; runCatching { wm.updateViewLayout(t, lp) } }
        }
    }

    private fun touchX(d: Float) = ((L.COLUMN_FROM_RIGHT - L.SHIFT_X - offsetX - L.TOUCH_W / 2) * d).roundToInt()
    private fun touchY(d: Float) = (offsetY.coerceAtLeast(0f) * d).roundToInt()

    /** The touch area follows the user's position offset. */
    private fun placeTouch() {
        if (phone) return
        val t = touch ?: return
        val s = host ?: return
        val d = s.resources.displayMetrics.density
        val lp = t.layoutParams as? WindowManager.LayoutParams ?: return
        lp.x = touchX(d); lp.y = touchY(d)
        runCatching { s.getSystemService(WindowManager::class.java).updateViewLayout(t, lp) }
    }

    /** One native-blur window covering [left, right) × full height; radius set per frame while the panel moves. */
    private fun blurWindow(s: AccessibilityService, left: Int, width: Int): android.app.Dialog? = runCatching {
        val dlg = android.app.Dialog(android.view.ContextThemeWrapper(s, android.R.style.Theme_Translucent_NoTitleBar))
        dlg.window?.apply {
            setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
            attributes = attributes.apply {
                gravity = Gravity.TOP or Gravity.START
                x = left; y = 0
                this.width = width; height = WindowManager.LayoutParams.MATCH_PARENT
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                title = "Liquidy Control Center blur"
            }
        }
        dlg.setContentView(android.view.View(s))
        dlg.show()
        dlg
    }.getOrNull()

    private var ccTicket = 0
    private var ncTicket = 0
    private var ccShot by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)

    private fun openCc(s: AccessibilityService, tap: Boolean) {
        if (ccView != null) return
        // the Control Center is a plugin (docs/PLUGINS.md); the service may run before the launcher activity loaded it
        val plugin = ccPlugin() ?: run { io.github.janhurn9400.liquidy.plugins.PluginInstaller.loadAll(s); ccPlugin() }
            ?: run { blockExpand(false); SystemControls.expandQuickSettings(s); return }
        val wm = s.getSystemService(WindowManager::class.java)
        val bounds = wm.currentWindowMetrics.bounds
        val d = s.resources.displayMetrics.density
        val w = bounds.width().toFloat(); val h = bounds.height().toFloat()
        val duo = !phone
        val unfolded = duo && w > h
        // Full screen: the panel's own window blurs behind it (a separate blur window came out narrower than the screen on a
        // Pixel 9 Pro, leaving a sharp strip). Duo unfolded: strip windows, added first so they sit below the panel.
        val blurBehind = wm.isCrossWindowBlurEnabled && !unfolded
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            (if (duo) WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE else 0) or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                (if (blurBehind) WindowManager.LayoutParams.FLAG_BLUR_BEHIND else 0),
            PixelFormat.TRANSLUCENT,
        ).apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            title = "Liquidy Control Center"
        }
        if (wm.isCrossWindowBlurEnabled && unfolded) blurWindows = run {
            val start = (w / 2).roundToInt()
            val feather = L.BLUR_FEATHER * d
            (1..L.BLUR_STEPS).mapNotNull { i ->
                val x0 = start + (feather * (i - 1) / L.BLUR_STEPS).roundToInt()
                val x1 = if (i == L.BLUR_STEPS) bounds.width() else start + (feather * i / L.BLUR_STEPS).roundToInt()
                blurWindow(s, x0, x1 - x0)
            }
        }
        // what lies behind, for the tiles' glass: asked for before our window is added, kept in memory until it closes
        if (!unfolded) {
            val ticket = ++ccTicket
            ScreenBackdrop.capture(s) { if (ticket == ccTicket) ccShot = it }
        }
        val o = OverlayOwner().also { ccOwner = it; it.start() }
        val v = ComposeView(s).apply {
            setViewTreeLifecycleOwner(o); setViewTreeSavedStateRegistryOwner(o)
            setContent {
                // the model's springs need the composition's frame clock
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                val m = androidx.compose.runtime.remember { plugin.createModel(scope).also { it.duo = duo; ccModel = it } }
                // the screenshot only feeds the tiles' glass; unfolded, the native strip windows blur (no picture drawn)
                val shot = ccShot.takeIf { !unfolded }
                m.Content(d, w, h, duo = duo, unfolded = unfolded, statusColumnX = w - L.COLUMN_FROM_RIGHT * d,
                    drawBackdrop = shot?.let { image -> { drawImage(image) } },
                    statusBase = color, statusStartScale = L.SCALE, statusStartShiftY = (L.SHIFT_Y + offsetY) * d,
                    statusStartShiftX = (L.SHIFT_X + offsetX) * d)
                androidx.compose.runtime.LaunchedEffect(m) {
                    // native blur follows the panel like the home screen's (T-CC.blur × progress), stepped per strip
                    launch {
                        androidx.compose.runtime.snapshotFlow { m.shown.coerceIn(0f, 1f) }.collect { p ->
                            val r = io.github.janhurn9400.liquidy.design.DesignTokens.ccBlur.value * d * p
                            blurWindows.forEachIndexed { i, dlg ->
                                dlg.window?.setBackgroundBlurRadius((r * (i + 1f) / blurWindows.size).roundToInt())
                            }
                            val panel = ccView
                            if (blurBehind && panel != null && lp.blurBehindRadius != r.roundToInt()) {
                                lp.blurBehindRadius = r.roundToInt()
                                runCatching { wm.updateViewLayout(panel, lp) }
                            }
                        }
                    }
                    // tap: open; pull: the finger already moved before the first frame — catch up, or finish a quick flick
                    when {
                        tap -> m.show()
                        pendingRelease == OPEN_ON_CANCEL -> { m.pull(pullPt, h / d); m.show(); pendingRelease = null }
                        // release decides by how far the panel is, and pull only gets it there on the next frame
                        pendingRelease != null -> {
                            m.pull(pullPt, h / d); androidx.compose.runtime.withFrameNanos { }
                            m.release(pendingRelease ?: 0f); pendingRelease = null
                        }
                        else -> m.pull(pullPt, h / d)
                    }
                    androidx.compose.runtime.snapshotFlow { m.visible }.first { it }
                    // the panel draws nothing until it is visible: hide the floating symbols only once two frames WITH
                    // the panel's own symbols are out (else a frame without any symbols = flicker)
                    androidx.compose.runtime.withFrameNanos { }; androidx.compose.runtime.withFrameNanos { }
                    main.post { if (ccView != null) floatingAlpha = 0f }
                    // closing: bring the floating symbols back just before the panel stops drawing — at this progress
                    // both stand in the same pose and colour on top of each other
                    androidx.compose.runtime.snapshotFlow {
                        !m.open && m.shown < L.HANDBACK_PROGRESS &&
                            kotlin.math.abs(m.unfoldValue) < L.HANDBACK_PROGRESS && kotlin.math.abs(m.unfoldVelocity) < L.HANDBACK_VELOCITY
                    }.first { it }
                    floatingAlpha = 1f
                    androidx.compose.runtime.snapshotFlow { m.visible }.first { !it }
                    main.post { closeCc() }
                }
            }
        }
        // phone style: Back (the side swipe) closes it like on the home screen
        if (!duo) {
            v.isFocusable = true; v.isFocusableInTouchMode = true
            backGesture(v) { ccModel?.back() }
            v.setOnKeyListener { _, code, ev ->
                if (code == android.view.KeyEvent.KEYCODE_BACK) { if (ev.action == android.view.KeyEvent.ACTION_UP) ccModel?.back(); true } else false
            }
        }
        runCatching { wm.addView(v, lp); ccView = v; if (!duo) v.requestFocus() }.onFailure { o.stop(); ccOwner = null; dropBlur(); return }
    }

    // ── Notification Center over apps ────────────────────────────────────────────────────────────────────
    // A pull from the top left opens the Notification Center over the app in front, like the original. The glass edge
    // of its sheet refracts what lies behind: Liquidy can't read the app's pixels live, so the service takes ONE
    // screenshot when the pull starts (ScreenBackdrop) — while the sheet is pulled the app behind practically never
    // moves. Without a shot (secure window) the edge bends nothing but still dims and tints.
    // Only the pulled sheet shows the app; arrived, it shows the home wallpaper ([homeWallpaper]).
    private var ncTouch: android.view.View? = null
    /** The home screen's wallpaper as the launcher last showed it (null until the launcher ran in this process). */
    @Volatile var homeWallpaper: androidx.compose.ui.graphics.ImageBitmap? = null
    private var ncView: ComposeView? = null
    private var ncOwner: OverlayOwner? = null
    private var ncModel: io.github.janhurn9400.liquidy.plugins.NcModel? = null
    private var ncPullPt = 0f
    private var ncPending: Float? = null
    private var ncShot by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    private fun ncPlugin() = io.github.janhurn9400.liquidy.plugin.Plugins.loaded[io.github.janhurn9400.liquidy.plugins.NcPlugin.ID]
        as? io.github.janhurn9400.liquidy.plugins.NcPlugin

    /** The home screen puts a tap at these screen px into its own window. */
    var homeTap: ((Float, Float) -> Unit)? = null

    // In phone style the zones also lie over the home screen's status strip, where its Edit and Done buttons reach up:
    // a tap that was no pull is meant for them.
    private fun passTap(ev: android.view.MotionEvent, downX: Float, downY: Float, slop: Int) {
        if (!phone || !home || ev.actionMasked != android.view.MotionEvent.ACTION_UP) return
        if (kotlin.math.abs(ev.rawX - downX) <= slop && kotlin.math.abs(ev.rawY - downY) <= slop) homeTap?.invoke(ev.rawX, ev.rawY)
    }

    private fun showNcTouch(s: AccessibilityService) {
        if (ncTouch != null) return
        val wm = s.getSystemService(WindowManager::class.java)
        val d = s.resources.displayMetrics.density
        val t = android.view.View(s)
        val slop = android.view.ViewConfiguration.get(s).scaledTouchSlop
        val bounds = wm.currentWindowMetrics.bounds
        val screenPt = bounds.height() / d
        val ph = phone
        var downX = 0f; var downY = 0f; var pulling = false
        var tracker: android.view.VelocityTracker? = null
        t.setOnTouchListener { _, ev ->
            note("notification", ev)
            when (ev.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX; downY = ev.rawY; pulling = false
                    blockExpand(true)
                    tracker?.recycle(); tracker = android.view.VelocityTracker.obtain().also { it.addMovement(ev) }
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    tracker?.addMovement(ev)
                    val dy = ev.rawY - downY
                    if (!pulling && dy > slop) { pulling = true; openNc(s) }
                    if (pulling) { ncPullPt = (ev.rawY - slop).coerceAtLeast(0f) / d; ncModel?.pull(ncPullPt, screenPt) }
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    tracker?.addMovement(ev)
                    if (!pulling) passTap(ev, downX, downY, slop)
                    if (ph && !pulling && ev.actionMasked == android.view.MotionEvent.ACTION_CANCEL && ev.rawY >= downY) {
                        pulling = true; ncPullPt = (ev.rawY - slop).coerceAtLeast(0f) / d; openNc(s)
                    }
                    if (pulling && ev.actionMasked == android.view.MotionEvent.ACTION_CANCEL) {
                        dropShade(s)
                        // Android's top-edge gesture took the pull over: the user clearly pulled — open on the spring
                        ncPending = OPEN_ON_CANCEL
                        if (ncModel != null) main.postDelayed({ ncModel?.show() }, L.OPEN_AFTER_CANCEL_MS)
                    } else if (pulling) {
                        tracker?.computeCurrentVelocity(1000)
                        val v = (tracker?.yVelocity ?: 0f) / d
                        ncModel?.release(v, screenPt) ?: run { ncPending = v }
                    } else blockExpand(false)
                    tracker?.recycle(); tracker = null; pulling = false
                }
            }
            true
        }
        val lp = WindowManager.LayoutParams(
            if (ph) zoneW(bounds.width()) else (bounds.width() * NC_TOUCH_SHARE).roundToInt(),
            if (ph) statusBarPx(wm, d) else (L.TOUCH_H * d).roundToInt(),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            title = "Liquidy Notification Center touch"
        }
        t.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            v.systemGestureExclusionRects = listOf(android.graphics.Rect(0, 0, v.width, v.height))
        }
        if (ph) followStatusBar(t)
        runCatching { wm.addView(t, lp); ncTouch = t }.onFailure { android.util.Log.w("StatusOverlay", "addView ncTouch", it) }
    }

    private fun openNc(s: AccessibilityService) {
        if (ncView != null) return
        val plugin = ncPlugin() ?: run { io.github.janhurn9400.liquidy.plugins.PluginInstaller.loadAll(s); ncPlugin() }
            ?: run { blockExpand(false); SystemControls.expandNotifications(s); return }
        val wm = s.getSystemService(WindowManager::class.java)
        val bounds = wm.currentWindowMetrics.bounds
        val d = s.resources.displayMetrics.density
        val w = bounds.width().toFloat(); val h = bounds.height().toFloat()
        val icons = HashMap<String, androidx.compose.ui.graphics.ImageBitmap?>()
        // what lies behind: asked for only now that the pull is real, before our window is added
        val ticket = ++ncTicket
        ScreenBackdrop.capture(s) { if (ticket == ncTicket) ncShot = it }
        val o = OverlayOwner().also { ncOwner = it; it.start() }
        val v = ComposeView(s).apply {
            setViewTreeLifecycleOwner(o); setViewTreeSavedStateRegistryOwner(o)
            setContent {
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                val m = androidx.compose.runtime.remember { plugin.createModel(scope, {}, {}).also { ncModel = it } }
                // What the sheet shows once it has arrived is the wallpaper, never the app: the shot is sharp, and the
                // white text on top of it could not be read. The app is only seen through the glass while pulling.
                val wall = androidx.compose.runtime.remember {
                    homeWallpaper?.let {
                        if (it.width == w.toInt() && it.height == h.toInt()) it
                        else Bitmap.createScaledBitmap(it.asAndroidBitmap(), w.toInt(), h.toInt(), true).asImageBitmap()
                    } ?: io.github.janhurn9400.liquidy.glass.Wallpaper.generate(w.toInt(), h.toInt())
                }
                val shot = ncShot
                m.Content(d, w, h, wall,
                    iconFor = { pkg, _ -> icons.getOrPut(pkg) { appIcon(s, pkg) } },
                    drawBackdrop = { shot?.let { drawImage(it) } },
                    onAddWallpaper = {}, overApp = true)
                androidx.compose.runtime.LaunchedEffect(m) {
                    when {
                        ncPending == OPEN_ON_CANCEL -> { m.pull(ncPullPt, h / d); m.show(); ncPending = null }
                        ncPending != null -> { // as in openCc: the pull has to be on screen before release judges it
                            m.pull(ncPullPt, h / d); androidx.compose.runtime.withFrameNanos { }
                            m.release(ncPending ?: 0f, h / d); ncPending = null
                        }
                        else -> m.pull(ncPullPt, h / d)
                    }
                    // gone again (closed, or released too early): drop the window
                    androidx.compose.runtime.snapshotFlow { m.shown > 0.001f || m.open }.first { it }
                    androidx.compose.runtime.snapshotFlow { !m.open && m.shown <= 0.001f }.first { it }
                    main.post { closeNc() }
                }
            }
        }
        // focusable: Back (the side swipe) closes it like on the home screen, and replies can be typed
        v.isFocusable = true; v.isFocusableInTouchMode = true
        backGesture(v) { ncModel?.back(s) }
        v.setOnKeyListener { _, code, ev ->
            if (code == android.view.KeyEvent.KEYCODE_BACK) { if (ev.action == android.view.KeyEvent.ACTION_UP) ncModel?.back(s); true } else false
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            title = "Liquidy Notification Center"
        }
        runCatching { wm.addView(v, lp); ncView = v; v.requestFocus() }.onFailure { o.stop(); ncOwner = null; blockExpand(false) }
        // released too little to show anything: nothing will ever appear → close again
        main.postDelayed({ if (ncModel?.let { !it.open && it.shown <= 0.001f } == true) closeNc() }, L.CLOSE_CHECK_MS)
    }

    /**
     * The home screen came to the front (Android keeps the bottom swipe-home for itself — our window never sees it):
     * the Notification Center over the app goes away with it (phone style: the Control Center too).
     */
    fun onHomeShown() {
        if (phone) ccModel?.let { if (it.open) it.hide() }
        io.github.janhurn9400.liquidy.ui.search.SearchOverApps.onHomeShown()
        ncModel?.let { if (it.open || it.shown > 0f) it.hide(0f, unlock = false) }
    }

    /** The back gesture goes to the window's dispatcher, not to a key listener (targetSdk 36). */
    private fun backGesture(v: android.view.View, back: () -> Unit) {
        val callback = android.window.OnBackInvokedCallback { back() }
        v.addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) {
                v.findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY, callback)
            }
            override fun onViewDetachedFromWindow(v: android.view.View) { v.findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(callback) }
        })
    }

    private fun closeNc() {
        val v = ncView ?: return
        val owner = ncOwner
        ncView = null; ncModel = null; ncOwner = null; ncPending = null; ncShot = null; ncTicket++
        runCatching { host?.getSystemService(WindowManager::class.java)?.removeView(v) }
        owner?.stop()
        blockExpand(false)
    }

    /** An app's icon for the notification cards (Android's own; the launcher's icon pack lives in the activity). */
    private fun appIcon(c: Context, pkg: String): androidx.compose.ui.graphics.ImageBitmap? = runCatching<androidx.compose.ui.graphics.ImageBitmap> {
        val dr = c.packageManager.getApplicationIcon(pkg)
        val size = (APP_ICON_PT * c.resources.displayMetrics.density).roundToInt()
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        dr.setBounds(0, 0, size, size); dr.draw(android.graphics.Canvas(bmp))
        bmp.asImageBitmap()
    }.getOrNull()

    private fun dropBlur() { blurWindows.forEach { runCatching { it.dismiss() } }; blurWindows = emptyList() }

    private fun closeCc() {
        val v = ccView ?: return
        val owner = ccOwner; val blur = blurWindows
        ccView = null; ccModel = null; ccOwner = null; blurWindows = emptyList(); pendingRelease = null; ccShot = null; ccTicket++
        io.github.janhurn9400.liquidy.glass.GlassStill.release()
        // the floating symbols are already back (alpha, see floatingAlpha) — the panel can go
        floatingAlpha = 1f
        runCatching { host?.getSystemService(WindowManager::class.java)?.removeView(v) }
        owner?.stop()
        blur.forEach { runCatching { it.dismiss() } }
        blockExpand(false)
    }

    /** Brightness of the app behind the symbols → black or white symbols (like iOS over light / dark apps). */
    private fun sample() {
        val s = host ?: return
        if (!shown || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        s.takeScreenshot(Display.DEFAULT_DISPLAY, s.mainExecutor, object : AccessibilityService.TakeScreenshotCallback {
            override fun onSuccess(shot: AccessibilityService.ScreenshotResult) {
                val hw = Bitmap.wrapHardwareBuffer(shot.hardwareBuffer, shot.colorSpace)
                shot.hardwareBuffer.close()
                val bmp = hw?.copy(Bitmap.Config.ARGB_8888, false); hw?.recycle()
                bmp ?: return
                val d = s.resources.displayMetrics.density
                val w = (L.WINDOW_W * d).roundToInt().coerceAtMost(bmp.width)
                val h = (L.WINDOW_H * d).roundToInt().coerceAtMost(bmp.height)
                var sum = 0.0; var n = 0
                // our own symbols are in the shot too: sample a coarse grid, the thin strokes barely move the mean
                for (y in 0 until h step 6) for (x in bmp.width - w until bmp.width step 6) {
                    val p = bmp.getPixel(x, y)
                    sum += (0.2126 * ((p shr 16) and 255) + 0.7152 * ((p shr 8) and 255) + 0.0722 * (p and 255)) / 255.0; n++
                }
                bmp.recycle()
                if (n > 0) color = if (sum / n > L.LIGHT_BACKDROP) Color.Black else Color.White
            }
            override fun onFailure(errorCode: Int) {}
        })
    }

    private fun defaultIme(c: Context): String? = android.provider.Settings.Secure.getString(c.contentResolver,
        android.provider.Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/')

    /** Lifecycle for a ComposeView living in a service window (Compose needs a lifecycle + saved state owner). */
}
