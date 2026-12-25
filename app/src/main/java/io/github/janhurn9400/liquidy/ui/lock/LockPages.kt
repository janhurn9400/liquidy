package io.github.janhurn9400.liquidy.ui.lock

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import io.github.janhurn9400.liquidy.MainActivity
import io.github.janhurn9400.liquidy.ui.widgets.openWidgetApp
import androidx.compose.foundation.background
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.ui.Inter
import io.github.janhurn9400.liquidy.ui.widgets.IosWidgetTypes
import io.github.janhurn9400.liquidy.ui.widgets.widgetLabel
import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.janhurn9400.liquidy.data.AppEntry
import io.github.janhurn9400.liquidy.data.AppLocks
import io.github.janhurn9400.liquidy.data.FoldableStyle
import io.github.janhurn9400.liquidy.data.LayoutStore
import io.github.janhurn9400.liquidy.data.LockScreen
import io.github.janhurn9400.liquidy.data.WidgetSpec
import io.github.janhurn9400.liquidy.design.DesignTokens
import io.github.janhurn9400.liquidy.design.UiScale
import io.github.janhurn9400.liquidy.glass.glassRect
import io.github.janhurn9400.liquidy.motion.Motion
import io.github.janhurn9400.liquidy.ui.home.HomeGeometry
import io.github.janhurn9400.liquidy.ui.home.TodayLayout
import io.github.janhurn9400.liquidy.ui.home.WithWallpaperGlass
import io.github.janhurn9400.liquidy.ui.search.SearchOverApps
import io.github.janhurn9400.liquidy.ui.widgets.IosWidget
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Search from the Lock Screen (swipe down, iPhone User Guide): apps only, and opening one asks to unlock. Only while
 * "Today View and Search" is allowed when locked.
 */
internal class LockSearch(private val activity: Context) : LockScreen.Pull {
    private var state by mutableStateOf<SearchOverApps.State?>(null)
    private var backdrop: ImageBitmap? = null

    override fun pull(pt: Float) {
        if (!LockScreen.allows(LockScreen.Access.TodayAndSearch)) return
        val st = state ?: SearchOverApps.State(activity, appsOnly = true, onClosed = { state = null }, onLaunch = ::open).also {
            it.backdrop = backdrop
            if (io.github.janhurn9400.liquidy.data.AppRepository.latest == null) it.searchRepository.reload()
            state = it
        }
        if (!st.searchOpen) st.pull(pt)
    }

    override fun release(velocity: Float) {
        val st = state ?: return
        if (st.searchOpen) return
        if (st.h >= Motion.searchCommit.value || st.h >= Motion.searchBlockFadeStart.value && velocity > Motion.searchFling.value) st.open()
        else st.closeSearch()
    }

    private fun open(st: SearchOverApps.State, app: AppEntry) {
        // the lock screen is gone by the time the app opens
        val c = activity.applicationContext
        val repository = st.searchRepository
        LockScreen.unlockThen {
            val go = { runCatching { repository.launch(app, android.graphics.Rect(), null) }.onFailure { android.util.Log.w("LockSearch", "launch", it) }; Unit }
            if (AppLocks.of(app.key) == AppLocks.State.Open) go() else AppLocks.unlock(c, app.label, go)
        }
    }

    fun back(): Boolean { val st = state ?: return false; st.closeSearch(); return true }
    fun hide() { state = null }

    @Composable
    fun Content(wallpaper: ImageBitmap) {
        backdrop = wallpaper
        state?.let { SearchOverApps.Page(it) }
    }
}

/**
 * Today View from the Lock Screen (swipe right): the launcher's own widgets of the Today View, to look at. Android's widgets
 * stay on the Home Screen (they belong to its widget host). Only while "Today View and Search" is allowed when locked.
 */
internal class LockToday(private val context: Context) : LockScreen.Pull {
    private val shown = Animatable(0f)
    private var visible by mutableStateOf(false)
    private var finger by mutableStateOf<Float?>(null)
    private var goal by mutableStateOf(0f to 0)
    private var speed = 0f
    private var widthPt = 1f

    override fun pull(pt: Float) {
        if (!LockScreen.allows(LockScreen.Access.TodayAndSearch)) return
        visible = true
        finger = (pt / widthPt).coerceIn(0f, 1f)
    }

    override fun release(velocity: Float) {
        val at = finger ?: return
        val open = velocity > Motion.pageFlingVelocity.value || at > Motion.pageDistanceFraction.value && velocity > -Motion.pageFlingVelocity.value
        settle(at, open, velocity)
    }

    private fun settle(from: Float, open: Boolean, velocity: Float) {
        finger = from
        speed = velocity / widthPt
        goal = (if (open) 1f else 0f) to goal.second + 1
    }

    fun back(): Boolean { if (!visible) return false; settle(shown.value, false, 0f); return true }
    fun hide() { visible = false; finger = null; goal = 0f to 0 }

    @Composable
    fun Content(wallpaper: ImageBitmap) {
        if (!visible) return
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
            val base = LocalDensity.current
            val duo = FoldableStyle.duoStyle
            val density = base.density * remember(duo, w, h) { UiScale.compute(duo, w.toInt(), h.toInt(), base.density) }
            widthPt = w / density
            val nav = WindowInsets.navigationBars.getBottom(base).toFloat()
            val geo = remember(w, h, density, nav, duo) { HomeGeometry(density, w, h, nav, duo) }
            val saved = remember { LayoutStore(context).load() }
            val widgets = saved?.widgets.orEmpty()
            val keys = remember(saved) { saved?.today.orEmpty().filter { widgets[it]?.shown() != null } }
            val rects = TodayLayout.place(keys, { k -> widgets[k]?.let { it.cols to it.rows } ?: (2 to 2) }, geo, density)

            androidx.compose.runtime.LaunchedEffect(finger) {
                val f = finger ?: return@LaunchedEffect
                shown.snapTo(f)
            }
            androidx.compose.runtime.LaunchedEffect(goal) {
                val (target, n) = goal
                if (n == 0) return@LaunchedEffect
                finger = null
                shown.animateTo(target, Motion.page.spec(), speed)
                if (target == 0f) visible = false
            }
            // the Lock Screen behind, blurred like behind the Today View on the Home Screen
            Box(Modifier.fillMaxSize().graphicsLayer {
                val a = shown.value.coerceIn(0f, 1f)
                alpha = a
                val r = DesignTokens.searchBlurOpen.value * a * density
                renderEffect = if (r > 0.5f) BlurEffect(r, r, TileMode.Clamp) else null
            }.drawBehind { drawImage(wallpaper) })
            val scope = rememberCoroutineScope()
            val scroll = rememberScrollState()
            Box(Modifier.fillMaxSize()
                .offset { IntOffset((-(1f - shown.value) * w).roundToInt(), 0) }
                // swipe left goes back to the Lock Screen
                .pointerInput(Unit) {
                    var moved = 0f
                    val tracker = VelocityTracker()
                    detectHorizontalDragGestures(
                        onDragStart = { moved = 0f; tracker.resetTracking() },
                        onDragEnd = { release(tracker.calculateVelocity().x / density) },
                        onDragCancel = { settle(shown.value, true, 0f) },
                    ) { change, dx ->
                        change.consume()
                        moved += dx
                        tracker.addPosition(change.uptimeMillis, change.position)
                        finger = (1f + moved / w).coerceIn(0f, 1f)
                    }
                }
                .statusBarsPadding()
                .verticalScroll(scroll)
            ) {
                val content = TodayLayout.contentHeight(rects, density, duo && geo.unfolded)
                CompositionLocalProvider(LocalDensity provides Density(density, base.fontScale)) {
                    Box(Modifier.size((w / density).dp, (content / density).dp)) {
                        rects.forEach { (key, r) -> widgets[key]?.shown()?.let { spec -> Cell(spec, r, density, wallpaper) } }
                    }
                }
            }
        }
    }

    /** What of a widget can be drawn here: a stack shows its first widget of the launcher's own. */
    private fun WidgetSpec.shown(): WidgetSpec? = when (type) {
        "android" -> null
        "stack" -> stack.firstNotNullOfOrNull { it.shown() }
        else -> this
    }

    private fun open(type: String) {
        // the Lock Screen is gone by the time anything opens
        val app = context.applicationContext
        LockScreen.unlockThen {
            openWidgetApp(app, type)
            // Reminders and Notes are sheets on the Home Screen: go there to see them
            if (type == IosWidgetTypes.REMINDERS || type == IosWidgetTypes.NOTES)
                runCatching { app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    @Composable
    private fun Cell(spec: WidgetSpec, r: Rect, density: Float, wallpaper: ImageBitmap) {
        Box(Modifier.offset { IntOffset(r.left.roundToInt(), r.top.roundToInt()) }
            .size((r.width / density).dp, (r.height / density).dp)
            .clip(glassRect(DesignTokens.widgetCorner.dp))
            // a tap opens the widget's app, after the passcode; parts with their own tap (a contact, a story) come first
            .then(if (spec.type in NOTHING_TO_OPEN) Modifier else Modifier.clickable(remember { MutableInteractionSource() }, null) { open(spec.type) })) {
            WithWallpaperGlass(wallpaper) {
                // locked without previews: personal widgets only say what they are, like the Lock Screen's own
                if (LockScreen.redact && spec.type in PERSONAL) Box(Modifier.fillMaxSize().background(Color(0xFF1C1C1E)), Alignment.Center) {
                    BasicText(widgetLabel(spec), style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Color.White))
                } else IosWidget(spec.type, spec.cols, spec.rows, Modifier.fillMaxSize(), spec.config)
            }
        }
    }
}

private val PERSONAL = setOf(IosWidgetTypes.CALENDAR, IosWidgetTypes.MONTH, IosWidgetTypes.REMINDERS, IosWidgetTypes.NOTES,
    IosWidgetTypes.SCREEN_TIME, IosWidgetTypes.CONTACTS)

/** Widgets that open nothing on the Home Screen either (see [openWidgetApp]): no passcode to ask for. */
private val NOTHING_TO_OPEN = setOf(IosWidgetTypes.BATTERY, IosWidgetTypes.WEATHER)
