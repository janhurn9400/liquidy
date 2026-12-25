package io.github.janhurn9400.liquidy.ui.search

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import io.github.janhurn9400.liquidy.data.AppEntry
import io.github.janhurn9400.liquidy.data.AppLocks
import io.github.janhurn9400.liquidy.data.AppRepository
import io.github.janhurn9400.liquidy.data.AppSearch
import io.github.janhurn9400.liquidy.data.AppSuggestions
import io.github.janhurn9400.liquidy.data.OverlayOwner
import io.github.janhurn9400.liquidy.data.ScreenBackdrop
import io.github.janhurn9400.liquidy.data.StatusOverlay
import io.github.janhurn9400.liquidy.design.DesignTokens
import io.github.janhurn9400.liquidy.design.IslandLayout
import io.github.janhurn9400.liquidy.design.StatusOverlayLayout
import io.github.janhurn9400.liquidy.motion.Motion
import io.github.janhurn9400.liquidy.ui.Inter
import io.github.janhurn9400.liquidy.ui.home.MagnifierGlyph
import io.github.janhurn9400.liquidy.ui.island.IslandOverlay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Search over any app: pull down from the middle of the status bar (or from the Dynamic Island). An accessibility overlay
 * of the app's service with the same page as on the home screen over the blurred app. On the home screen the pull opens the
 * home screen's own search. Phone style only; off by default.
 */
object SearchOverApps {
    private const val PREFS = "search"

    var enabled by mutableStateOf(false)
        private set
    fun load(c: Context) { enabled = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("overApps", false); AppSearch.load(c) }
    fun set(c: Context, on: Boolean) {
        enabled = on
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("overApps", on).apply()
    }

    /** Set by the home screen: opens its own search. */
    var openHome: (() -> Unit)? = null

    private var host: AccessibilityService? = null
    private var scope: CoroutineScope? = null
    private var zone: android.view.View? = null
    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null
    private var state: State? = null
    private var screenTick by mutableStateOf(0)

    /** px the pull zone reaches to each side of the middle — the other zones of the status bar start beyond it. */
    var reachPx by mutableFloatStateOf(0f)
        private set

    fun attach(s: AccessibilityService) {
        detach()
        host = s; load(s)
        val sc = MainScope().also { scope = it }
        sc.launch { snapshotFlow { screenTick; wanted() }.collect { on -> if (on) addZone() else removeZone() } }
        sc.launch { snapshotFlow { StatusOverlay.screenLocked }.collect { if (it) remove() } }
    }

    fun detach() { scope?.cancel(); scope = null; remove(); removeZone(); host = null }
    fun onConfigChanged() { remove(); removeZone(); screenTick++ }
    /** The home screen came to the front (swiped home). */
    fun onHomeShown() { state?.closeSearch(animated = false) }

    /** The island is a window of its own in the same place; it passes its downward swipes on. */
    private fun wanted() = enabled && StatusOverlay.phone && !StatusOverlay.screenLocked && !StatusOverlay.shadeOpen && !StatusOverlay.atHome &&
        StatusOverlay.frontApp.let { it != null && it != "android" && it !in StatusOverlay.excluded } && IslandOverlay.reachPx == 0f

    // ── Pull zone ────────────────────────────────────────────────────────────────
    private fun addZone() {
        val s = host ?: return
        if (zone != null) return
        val wm = s.getSystemService(WindowManager::class.java)
        val d = s.resources.displayMetrics.density
        if (wm.currentWindowMetrics.bounds.height() / d < StatusOverlayLayout.PHONE_MIN_HEIGHT) return
        val half = IslandLayout.idle.value / 2 * d
        val slop = android.view.ViewConfiguration.get(s).scaledTouchSlop
        val v = android.view.View(s)
        var downY = 0f
        var tracker: android.view.VelocityTracker? = null
        v.setOnTouchListener { _, ev ->
            tracker?.addMovement(ev)
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = ev.rawY; StatusOverlay.blockExpand(true)
                    tracker?.recycle(); tracker = android.view.VelocityTracker.obtain().also { it.addMovement(ev) }
                }
                MotionEvent.ACTION_MOVE -> if (ev.rawY - downY > slop) pull((ev.rawY - downY - slop) / d)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    // Android's own top-edge gesture took a clear pull over: open all the same
                    val taken = ev.actionMasked == MotionEvent.ACTION_CANCEL && ev.rawY > downY
                    tracker?.computeCurrentVelocity(1000)
                    if (taken) { pull(((ev.rawY - downY - slop) / d).coerceAtLeast(1f)); StatusOverlay.dropShade(s, force = true) }
                    release(taken, (tracker?.yVelocity ?: 0f) / d)
                    tracker?.recycle(); tracker = null
                }
            }
            true
        }
        val lp = WindowManager.LayoutParams((half * 2).roundToInt(), StatusOverlay.statusBarPx(wm, d), WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            title = "Liquidy search touch"
        }
        v.addOnLayoutChangeListener { it, _, _, _, _, _, _, _, _ -> it.systemGestureExclusionRects = listOf(android.graphics.Rect(0, 0, it.width, it.height)) }
        StatusOverlay.followStatusBar(v)
        runCatching { wm.addView(v, lp); zone = v; setReach(half) }.onFailure { android.util.Log.w("SearchOverApps", "zone", it) }
    }

    private fun removeZone() {
        val v = zone ?: return
        zone = null
        runCatching { host?.getSystemService(WindowManager::class.java)?.removeView(v) }
        setReach(0f)
    }

    private fun setReach(px: Float) { if (reachPx != px) { reachPx = px; StatusOverlay.placeZones() } }

    /** The finger is [pt] below where the pull began. */
    fun pull(pt: Float) {
        if (!enabled || StatusOverlay.atHome) return
        if (view == null) show()
        state?.takeIf { !it.searchOpen }?.pull(pt)
    }

    /** Finger up. [open]: in any case; otherwise from M-SEARCH.commit on, or with a flick (pt/s) that got as far as the page showing. */
    fun release(open: Boolean = false, velocity: Float = 0f) {
        if (enabled && StatusOverlay.atHome) { if (open || velocity > 0f) openHome?.invoke(); return }
        val st = state
        if (st == null) { StatusOverlay.blockExpand(false); return }
        if (st.searchOpen) return
        if (open || st.h >= Motion.searchCommit.value || st.h >= Motion.searchBlockFadeStart.value && velocity > Motion.searchFling.value) st.open() else st.closeSearch()
    }

    // ── Page ─────────────────────────────────────────────────────────────────────
    internal class State(val c: Context, override val appsOnly: Boolean = false,
                         private val onClosed: () -> Unit, private val onLaunch: (State, AppEntry) -> Unit) : SearchHost {
        fun closed() = onClosed()
        fun open(app: AppEntry) = onLaunch(this, app)
        override var query by mutableStateOf("")
        override var searchOpen by mutableStateOf(false)
        var closing by mutableStateOf(false)
        var instant = false
        /** Pull distance (pt) and share of the open page. */
        var h by mutableFloatStateOf(0f)
        var atRelease = 0f
        val shown = Animatable(0f)
        val offset = Animatable(0f)
        var backdrop by mutableStateOf<ImageBitmap?>(null)
        var ranked by mutableStateOf<List<String>>(emptyList())
        override val searchRepository = AppRepository(c, (DesignTokens.iconSize.value * c.resources.displayMetrics.density).roundToInt())

        override val searchableApps: List<AppEntry> get() = AppRepository.latest.orEmpty().filter { AppLocks.of(it.key) != AppLocks.State.Hidden }
        override val inActivity get() = false
        override val blockOffset get() = if (searchOpen || closing) offset.value else h + Motion.searchBlockBase.value

        private fun ramp(x: Float, a: Float, b: Float) = ((x - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
        /** 0…1 while pulling, carried over into the opening and closing. */
        private fun amount(pull: (Float) -> Float) = when {
            closing -> pull(atRelease).let { if (wasOpen) 1f else it } * shown.value.coerceIn(0f, 1f)
            searchOpen -> pull(atRelease).let { it + (1f - it) * shown.value.coerceIn(0f, 1f) }
            else -> pull(h)
        }
        private var wasOpen = false
        override fun searchBlockAlpha() = amount { ramp(it, Motion.searchBlockFadeStart.value, Motion.searchBlockFadeEnd.value) }
        override fun searchBlockBlurFraction() = 1f - amount { ramp(it, Motion.searchBlockSharpStart.value, Motion.searchBlockSharpEnd.value) }
        fun backdropAmount() = amount { (it / Motion.searchMorphOn.value).coerceIn(0f, 1f) }

        override fun searchSuggestions(count: Int): List<AppEntry> {
            val apps = searchableApps.filter { it.key !in AppSearch.excluded }
            val by = apps.associateBy { it.key }
            return (ranked.mapNotNull { by[it] } + apps).distinct().take(count)
        }
        override fun searchResults(count: Int) = AppSearch.match(searchableApps, query, count)

        fun pull(pt: Float) { h = pt }
        fun open() { atRelease = h; wasOpen = true; searchOpen = true }
        override fun closeSearch(animated: Boolean) {
            if (closing) return
            if (!searchOpen) atRelease = h
            instant = !animated; closing = true; searchOpen = false
        }
    }

    private fun launch(st: State, app: AppEntry) {
        val go = {
            runCatching { st.searchRepository.launch(app, android.graphics.Rect(), null) }.onFailure { android.util.Log.w("SearchOverApps", "launch", it) }
            AppSuggestions(st.c).record(app.key)
        }
        if (AppLocks.of(app.key) == AppLocks.State.Open) go() else AppLocks.unlock(st.c, app.label, go)
    }

    private fun show() {
        val s = host ?: return
        val wm = s.getSystemService(WindowManager::class.java)
        val st = State(s, onClosed = ::remove, onLaunch = ::launch).also { state = it }
        ScreenBackdrop.capture(s) { st.backdrop = it }
        if (AppRepository.latest == null) st.searchRepository.reload()
        val o = OverlayOwner().also { owner = it; it.start() }
        val v = ComposeView(s).apply {
            setViewTreeLifecycleOwner(o); setViewTreeSavedStateRegistryOwner(o)
            setContent { Page(st) }
            isFocusable = true; isFocusableInTouchMode = true
            // the back gesture: Android sends it to the window's dispatcher, not as a key
            val back = android.window.OnBackInvokedCallback { st.closeSearch() }
            addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: android.view.View) {
                    v.findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY, back)
                }
                override fun onViewDetachedFromWindow(v: android.view.View) { v.findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(back) }
            })
        }
        val lp = WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            @Suppress("DEPRECATION")
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            fitInsetsTypes = 0 // the page is drawn behind the bars and reads the keyboard's height itself
            title = "Liquidy search"
        }
        runCatching { wm.addView(v, lp); view = v }.onFailure { android.util.Log.w("SearchOverApps", "page", it); o.stop(); owner = null; state = null }
    }

    private fun remove() {
        val v = view ?: return
        view = null; state = null
        runCatching { host?.getSystemService(WindowManager::class.java)?.removeView(v) }
        owner?.stop(); owner = null
        StatusOverlay.blockExpand(false)
    }

    @Composable
    internal fun Page(st: State) {
        val density = LocalDensity.current
        val focus = remember { FocusRequester() }
        val keyboard = LocalSoftwareKeyboardController.current
        LaunchedEffect(AppRepository.latest) {
            val apps = st.searchableApps
            st.ranked = withContext(Dispatchers.Default) { AppSuggestions(st.c).rank(apps.associateBy { it.key }) }
        }
        LaunchedEffect(st.searchOpen, st.closing) {
            when {
                st.closing -> {
                    keyboard?.hide()
                    if (!st.instant) { if (!st.shownOnce()) st.shown.snapTo(1f); st.shown.animateTo(0f, Motion.searchClose.spec()) }
                    st.closed()
                }
                st.searchOpen -> {
                    st.offset.snapTo(st.atRelease + Motion.searchBlockBase.value)
                    focus.requestFocus(); keyboard?.show()
                    launch { st.offset.animateTo(0f, Motion.search.spec()) }
                    st.shown.animateTo(1f, Motion.search.spec())
                }
            }
        }
        Box(Modifier.fillMaxSize().onPreviewKeyEvent {
            if (it.key != Key.Back) return@onPreviewKeyEvent false
            if (it.type == KeyEventType.KeyUp) st.closeSearch()
            true
        }) {
            // the app behind: its picture, blurred and darkened like the home screen behind its search
            Box(Modifier.fillMaxSize().graphicsLayer {
                val a = st.backdropAmount()
                alpha = a
                val r = DesignTokens.searchBlurOpen.value * a * density.density
                renderEffect = if (r > 0.5f) BlurEffect(r, r, TileMode.Clamp) else null
            }.drawBehind { st.backdrop?.let { drawImage(it, dstSize = androidx.compose.ui.unit.IntSize(size.width.roundToInt(), size.height.roundToInt())) } })
            Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black.copy(alpha = DesignTokens.searchDimMax.value * st.backdropAmount())) })
            SearchOverlay(st, { app, _ -> st.open(app) })
            Field(st, focus)
        }
    }

    private fun State.shownOnce() = shown.value > 0f

    /** The search field above the keyboard, rising from below the screen. */
    @Composable
    private fun Field(st: State, focus: FocusRequester) {
        val ime = WindowInsets.ime; val nav = WindowInsets.navigationBars
        val field = DesignTokens.searchFieldHeight.dp
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            val content: @Composable () -> Unit = {
                Row(Modifier.fillMaxSize().padding(horizontal = DesignTokens.searchFieldPadding.dp), verticalAlignment = Alignment.CenterVertically) {
                    MagnifierGlyph(DesignTokens.searchFieldIcon.dp, DesignTokens.searchGlyphColor)
                    Spacer(Modifier.width(DesignTokens.searchFieldIconGap.dp))
                    val style = TextStyle(fontFamily = Inter, fontSize = DesignTokens.searchFieldFontSize.value.sp, color = DesignTokens.searchTextColor)
                    Box(Modifier.weight(1f)) {
                        if (st.query.isEmpty()) BasicText(if (st.appsOnly) androidx.compose.ui.res.stringResource(io.github.janhurn9400.liquidy.R.string.search) else searchPlaceholder(), style = style.copy(color = DesignTokens.searchPlaceholderColor), maxLines = 1)
                        BasicTextField(st.query, { st.query = it }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true, textStyle = style,
                            cursorBrush = SolidColor(Color.White),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { submitSearch(st.c, st) { app, _ -> st.open(app) } }))
                    }
                }
            }
            val place = Modifier
                .offset {
                    val a = st.backdropAmount()
                    val up = maxOf(ime.getBottom(this), nav.getBottom(this)) + DesignTokens.searchFieldGap.dp.roundToPx()
                    IntOffset(0, (field.toPx() * (1f - a)).roundToInt() - (up * a).roundToInt())
                }
                .graphicsLayer { alpha = st.backdropAmount() }
                .padding(horizontal = DesignTokens.searchFieldSide.dp).fillMaxWidth().height(field)
            val shape = androidx.compose.foundation.shape.CircleShape
            val b = st.backdrop
            if (b != null) io.github.janhurn9400.liquidy.glass.GlassSurface(b, shape, place, blur = DesignTokens.searchBlurOpen.dp,
                tint = DesignTokens.searchDimMax.value, whiteTint = DesignTokens.searchFieldTint.value) { content() }
            else Box(place.drawBehind { drawRoundRect(Color.White.copy(alpha = DesignTokens.searchFieldTint.value), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)) }) { content() }
        }
    }
}
