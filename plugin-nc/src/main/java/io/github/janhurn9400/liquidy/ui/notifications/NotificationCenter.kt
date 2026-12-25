package io.github.janhurn9400.liquidy.ui.notifications

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.drawOutline
import io.github.janhurn9400.liquidy.data.LaunchedWhileStarted
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.wrapContentHeight
import android.os.UserHandle
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.zIndex
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.composed
import androidx.compose.foundation.clickable
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.data.LiveActivities
import io.github.janhurn9400.liquidy.data.LockScreen
import io.github.janhurn9400.liquidy.data.NotificationStore
import io.github.janhurn9400.liquidy.data.SystemControls
import io.github.janhurn9400.liquidy.design.NcLayout
import io.github.janhurn9400.liquidy.glass.GlassSurface
import io.github.janhurn9400.liquidy.glass.glassPull
import io.github.janhurn9400.liquidy.glass.glassPullContent
import io.github.janhurn9400.liquidy.motion.Motion
import io.github.janhurn9400.liquidy.ui.Inter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Date
import java.util.Locale
import androidx.compose.ui.layout.layout
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Notification Center state (RESEARCH "Notification Center", M-NC). [progress] = the sheet's bottom edge / screen
 * height: 0 = gone above the screen, 1 = down. Pulled from the home screen the edge follows the finger 1:1; released it
 * springs (M-NC / M-NC-CLOSE) with the finger's velocity.
 */
class NotificationCenterModel(internal val scope: CoroutineScope) : io.github.janhurn9400.liquidy.plugins.NcModel {
    val progress = Animatable(0f)
    /** Edge refraction strength 1 → 0: full while the sheet moves, relaxes once it has covered (M-NC.lensOut). */
    val lens = Animatable(1f)
    override var open by mutableStateOf(false)
        private set
    var dragging by mutableStateOf(false)
        private set
    /** The sheet has been fully down: it hides the home (wallpaper behind, M-NC.cover) until it has left again. */
    var covered by mutableStateOf(false)
        private set
    /** 0…1 how far the face's own wallpaper has faded in over the home once covered (M-NC.coverFade). */
    val coverFade = Animatable(0f)
    val visible: Boolean get() = dragging || open || progress.value > 0.0005f
    override val shown: Float get() = progress.value.coerceIn(0f, 1f)
    override val customising: Boolean get() = editing || gallery.value > 0f

    /** Closing from open: the home icons wait far away (M-UNLOCK prepared) … */
    var onHideFromOpen: () -> Unit = {}
    /** … and zoom in once the sheet has nearly left (M-NC.unlockAt). */
    var onUnlock: () -> Unit = {}

    /** Expanded stack (its stackKey), card showing its actions, card with the reply field. */
    /** Open stacks — several at once like the original (opening one never folds another: that made the list jump). */
    var expanded by mutableStateOf<Set<String>>(emptySet())
    /** Stack fanning out (1 = cards still behind the top card → 0 = in place) and whose (M-NC-STACK.fan). */
    val fan = Animatable(0f)
    var fanKey by mutableStateOf<String?>(null)
    fun expand(key: String) {
        fanKey = key
        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { fan.snapTo(1f); fan.animateTo(0f, Motion.ncStackFan.spec()) }
        expanded = expanded + key
    }
    /**
     * Show less, like the original [recording 12-01 00:12, 11.69 s]: everything below moves up AT ONCE on M-NC-STACK
     * while the cards fold back behind the top card. So the stack closes right away (the list's gap starts gliding shut
     * in the same frame) and the collapsed stack draws the folding cards itself ([foldKey] / [fold] 0 → 1).
     */
    var foldKey by mutableStateOf<String?>(null)
    val fold = Animatable(1f)
    fun collapse(key: String) {
        if (key !in expanded) return
        foldKey = key
        fanKey = null           // the collapsed stack glides to its place (no instant jump)
        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            fold.snapTo(0f)
            expanded = expanded - key
            fold.animateTo(1f, Motion.ncStackFan.spec())
            if (foldKey == key) foldKey = null
        }
    }
    var actionsKey by mutableStateOf<String?>(null)
    var replyKey by mutableStateOf<String?>(null)

    // ── lock-screen editing (RESEARCH "Lock-screen editing") ──
    /** 0 = full face, 1 = shrunk into the gallery card (M-NC-GALLERY). */
    val gallery = Animatable(0f)
    /** The notification list pushed down (pt, 0 = in place) — swiped out of view and back like the original (M-NC-LIST). */
    val listDrop = Animatable(0f)
    /** Edit view: the widget row dragged up / down (pt) between its two places. */
    val widgetDrag = Animatable(0f)
    var listHidden by mutableStateOf(false)
    /** The list is empty or a closed pile: a drag down on it scrolls nothing and may pull Search in. */
    var listStill = false
    /** Display As Stack / Count: the pile has been tapped open. */
    var revealed by mutableStateOf(false)
    /** The Customise view (Cancel / Done, boxes around clock and widgets). */
    var editing by mutableStateOf(false)
        private set
    /** Open sheet: "font", "widgets", "left", "right" (controls) or null. */
    var sheet by mutableStateOf<String?>(null)
    private var before: io.github.janhurn9400.liquidy.data.LockStyle.Snapshot? = null

    override fun openGallery() = enterGallery()

    override fun leaveEditing(c: android.content.Context) {
        if (editing || adding) before?.let { io.github.janhurn9400.liquidy.data.LockStyle.restore(it) }
        editing = false; adding = false; pairOpen = false; sheet = null; deleteStep = 0
        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            gallery.snapTo(0f); addNew.snapTo(0f); addNewBg.snapTo(0f); pair.snapTo(0f); editFade.snapTo(0f)
        }
    }

    fun enterGallery() {
        actionsKey = null; replyKey = null; expanded = emptySet()
        scope.launch { gallery.animateTo(1f, Motion.ncGallery.spec()) }
    }
    fun exitGallery() { deleteStep = 0; scope.launch { gallery.animateTo(0f, Motion.ncGalleryOut.spec()) } }
    /** Gallery, swiped up on a Lock Screen: 0 = nothing, 1 = trash button, 2 = "Delete This Wallpaper". */
    var deleteStep by mutableIntStateOf(0)
    // ── several lock screens (user's recording 2026-11-30 lock-wallpaper-editor) ──
    /** Gallery paging offset in pages from the current face while dragging / settling (M-NC-GALLERY-PAGE). */
    val galleryPage = Animatable(0f)
    /** Editing a new face from Add New: Cancel / Add, variants swipe, then the pair dialog. */
    var adding by mutableStateOf(false)
        private set
    /** "Add" pressed: the Set as Wallpaper Pair / Customise Home Screen panel (M-NC-PAIR). */
    val pair = Animatable(0f)
    var pairOpen by mutableStateOf(false)
        private set
    /** The tapped Featured card zooms into the new-face editor (M-NC-NEWZOOM); its window rect. */
    val newZoom = Animatable(1f)
    var zoomFrom by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)

    /** Release of a horizontal drag in the gallery: [v] in pages/s (positive = towards the next face). */
    fun galleryRelease(v: Float, c: android.content.Context, startPage: Float = 0f) {
        val count = io.github.janhurn9400.liquidy.data.LockStyle.faces.size
        val cur = io.github.janhurn9400.liquidy.data.LockStyle.current
        // a flick turns one page in its direction even when short; otherwise the nearest page
        val page = galleryPage.value
        // the release velocity often arrives as 0 (finger stopped before lifting, a mouse in the emulator): then a drag
        // past a quarter card turns the page too — half a card on the wide unfolded cards was a long way
        val moved = page - startPage
        val flickTo = if (v > GALLERY_FLICK) kotlin.math.floor(page) + 1f else if (v < -GALLERY_FLICK) kotlin.math.ceil(page) - 1f
            else if (moved > GALLERY_TURN) kotlin.math.floor(startPage) + 1f else if (moved < -GALLERY_TURN) kotlin.math.ceil(startPage) - 1f
            else null
        val target = (flickTo ?: kotlin.math.round(page)).coerceIn(-cur.toFloat(), (count - cur).toFloat()) // count = the ADD NEW card
        scope.launch {
            galleryPage.animateTo(target, Motion.ncGalleryPage.spec(), v)
            val idx = cur + target.toInt()
            if (idx in 0 until count && idx != cur) { io.github.janhurn9400.liquidy.data.LockStyle.choose(idx, c); galleryPage.snapTo(0f) }
        }
    }
    val onAddNewCard: Boolean get() = io.github.janhurn9400.liquidy.data.LockStyle.current + kotlin.math.round(galleryPage.value).toInt() >= io.github.janhurn9400.liquidy.data.LockStyle.faces.size

    /** Featured / category picked in Add New: edit a fresh face on that wallpaper (the card zooms out to full size). */
    fun startNewFace(id: String, variant: Int, from: androidx.compose.ui.geometry.Rect?) {
        before = io.github.janhurn9400.liquidy.data.LockStyle.snapshot()
        io.github.janhurn9400.liquidy.data.LockStyle.restore(io.github.janhurn9400.liquidy.data.LockStyle.Snapshot.fresh(id, variant))
        // start values before the first frame (dispatched snaps let the old chrome / the gallery card show for one frame)
        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { editFade.snapTo(0f); gallery.snapTo(0f); galleryPage.snapTo(0f) }
        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { newZoom.snapTo(0f); newZoom.animateTo(1f, Motion.ncNewZoom.spec()) }
        adding = true; editing = true
        zoomFrom = from
        scope.launch { delay(Motion.ncNewChromeDelay.value.toLong()); editFade.animateTo(1f, Motion.ncChrome.spec()) }
        scope.launch { addNew.snapTo(0f); addNewBg.animateTo(0f, Motion.ncAddNewBg.spec()) }
    }
    fun cancelNewFace() {
        before?.let { io.github.janhurn9400.liquidy.data.LockStyle.restore(it) }
        adding = false; editing = false; sheet = null
        enterGallery()
    }
    fun confirmAdd() { pairOpen = true; scope.launch { pair.animateTo(1f, Motion.ncPair.spec()) } }
    fun dismissPair() { pairOpen = false; scope.launch { pair.animateTo(0f, Motion.ncSheetOut.spec()) } }
    /** Pair: the new face is added and its wallpaper also becomes the home's (Android's) wallpaper. */
    fun finishAdd(c: android.content.Context, pairHome: Boolean, setHome: (android.graphics.Bitmap) -> Unit) {
        val fresh = io.github.janhurn9400.liquidy.data.LockStyle.snapshot()
        before?.let { io.github.janhurn9400.liquidy.data.LockStyle.restore(it) }
        io.github.janhurn9400.liquidy.data.LockStyle.addFace(fresh, c)
        if (pairHome) {
            val dm = c.resources.displayMetrics
            LockWallpapers.bitmap(c, fresh.wallpaper, fresh.variant, dm.widthPixels, dm.heightPixels, fresh.extend)?.let { setHome(it.asAndroidBitmap()) }
        }
        adding = false; editing = false; sheet = null
        dismissPair()
        enterGallery()
    }

    /** Gallery "+": the Add New sheet grows out of the button (0…1, M-NC-ADDNEW). */
    val addNew = Animatable(0f)
    /** The gallery blurring and darkening behind it (starts at once; the zoom follows, M-NC-ADDNEW.delay). */
    val addNewBg = Animatable(0f)
    fun openAddNew() {
        scope.launch { addNewBg.animateTo(1f, Motion.ncAddNewBg.spec()) }
        scope.launch { delay(Motion.ncAddNewDelay.value.toLong()); addNew.animateTo(1f, Motion.ncAddNew.spec()) }
    }
    fun closeAddNew() {
        scope.launch { addNew.animateTo(0f, Motion.ncAddNewOut.spec()); addNewBg.animateTo(0f, Motion.ncAddNewBg.spec()) }
    }

    /**
     * While the face has covered the home and until the home's icons zoom back in: below the sheet only the wallpaper
     * (the original: 11.45–11.77 s) — otherwise the home's page dots / dock showed in a strip under the rising sheet.
     */
    var homeHidden by mutableStateOf(false)
        private set

    /** Edit view chrome (Cancel / Done / boxes) 0…1 (M-NC-CHROME). */
    val editFade = Animatable(0f)
    fun customise() {
        before = io.github.janhurn9400.liquidy.data.LockStyle.snapshot()
        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { editFade.snapTo(0f); editFade.animateTo(1f, Motion.ncChrome.spec()) }
        editing = true
        exitGallery()
    }
    /** Done saves, Cancel restores; both go back to the gallery like the original. */
    fun finishEdit(save: Boolean, c: android.content.Context) {
        if (save) io.github.janhurn9400.liquidy.data.LockStyle.save(c) else before?.let { io.github.janhurn9400.liquidy.data.LockStyle.restore(it) }
        editing = false; sheet = null
        enterGallery()
    }
    /** Back: sheet → edit view → gallery → closed. */
    override fun back(c: android.content.Context) { when {
        sheet != null -> sheet = null
        pairOpen -> dismissPair()
        addNew.targetValue > 0f -> closeAddNew()
        adding -> cancelNewFace()
        editing -> finishEdit(false, c)
        gallery.targetValue > 0f -> exitGallery()
        else -> hide()
    } }

    /** Pull from the home screen: [fingerPt] = finger y in pt. */
    override fun pull(fingerPt: Float, screenPt: Float) {
        dragging = true
        if (lens.value < 1f) scope.launch { lens.snapTo(1f) }
        val edge = fingerPt + NcLayout.grab.value
        val p = if (edge <= screenPt) edge / screenPt else 1f + Motion.rubberBand(edge - screenPt, screenPt) / screenPt
        scope.launch { progress.snapTo(p.coerceAtLeast(0f)) }
    }

    /** [velocity] pt/s, positive = down. */
    override fun release(velocity: Float, screenPt: Float) {
        dragging = false
        val f = Motion.ncFlick.value
        val opens = velocity > f || (velocity > -f && progress.value >= Motion.ncCommit.value)
        if (opens) show(velocity / screenPt) else hide(velocity / screenPt)
    }

    private var closeStart = 1f
    fun beginClose() {
        dragging = true
        closeStart = progress.value
        scope.launch { progress.stop() }
        scope.launch { lens.snapTo(1f) }
        if (covered) onHideFromOpen()
    }

    /** Swipe up inside the open sheet: [upPt] how far the finger went up. */
    fun dragClose(upPt: Float, screenPt: Float) {
        val p = closeStart - upPt / screenPt
        val shown = if (p <= 1f) p else 1f + Motion.rubberBand((p - 1f) * screenPt, screenPt) / screenPt
        scope.launch { progress.snapTo(shown.coerceAtLeast(0f)) }
    }

    fun endClose(velocity: Float, screenPt: Float) {
        dragging = false
        val f = Motion.ncFlick.value
        val closes = velocity < -f || (velocity < f && progress.value < 1f - (1f - Motion.ncCommit.value) / 2f)
        if (closes) hide(velocity / screenPt) else show(velocity / screenPt)
    }

    /** [vp] in progress/s. */
    override fun show(vp: Float) {
        open = true
        // opened on its own spring (e.g. Android took the finger over): no drag is going on any more — a stale flag
        // made every swipe up afterwards be ignored (user 12-01, over an app)
        dragging = false
        io.github.janhurn9400.liquidy.data.PerfBoost.kick()
        // released to open: the home behind is gone within ≈ 2 frames, wherever the sheet is — the lock wallpaper fills it
        // while it springs down [MEASURED user's iPhone 12-01 23:13, 6 pulls: 0.9 → 0.2 in one frame after release]
        if (coverFade.targetValue < 1f) scope.launch {
            coverFade.animateTo(1f, androidx.compose.animation.core.tween(
                (Motion.ncHomeOut.value * (1f - coverFade.value)).toInt(), easing = androidx.compose.animation.core.LinearEasing))
            if (covered) homeHidden = true
        }
        scope.launch {
            progress.animateTo(1f, Motion.nc.spec(), vp) {
                if (value >= Motion.ncCover.value && !covered) {
                    covered = true
                    if (coverFade.value >= 1f) homeHidden = true
                    scope.launch { lens.animateTo(0f, Motion.ncLensOut.spec()) }
                }
            }
            // opened again from a half-closed sheet (already covered): relax now
            if (lens.value > 0f && !lens.isRunning) lens.animateTo(0f, Motion.ncLensOut.spec())
        }
    }

    override fun showNow() {
        open = true; dragging = false; covered = true; homeHidden = true
        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            progress.snapTo(1f); coverFade.snapTo(1f); lens.snapTo(0f)
        }
    }

    /** [unlock] false: an app is being opened from here — no home zoom behind it. */
    override fun hide(vp: Float, unlock: Boolean) {
        val fromOpen = covered && unlock
        if (open && fromOpen && !dragging) onHideFromOpen()
        open = false
        scope.launch { lens.snapTo(1f) }
        actionsKey = null; replyKey = null
        var fired = false
        scope.launch {
            progress.animateTo(0f, Motion.ncClose.spec(), vp) {
                if (fromOpen && !fired && value <= Motion.ncUnlockAt.value) { fired = true; homeHidden = false; onUnlock() }
            }
            if (fromOpen && !fired) { homeHidden = false; onUnlock() }
            homeHidden = false
            covered = false; coverFade.snapTo(0f); expanded = emptySet(); revealed = false
            listHidden = false; listDrop.snapTo(0f) // a list pushed out of view is back on the next opening
            LockWallpapers.opens++   // Photo Shuffle: the next opening shows the next photo
            if (editing) { before?.let { io.github.janhurn9400.liquidy.data.LockStyle.restore(it) }; editing = false; adding = false }
            pairOpen = false; pair.snapTo(0f); galleryPage.snapTo(0f)
            sheet = null; gallery.snapTo(0f); addNew.snapTo(0f); addNewBg.snapTo(0f)
        }
    }

    override fun debugStripes(on: Boolean) { NcDebug.stripes = on }

    @Composable
    override fun Content(
        density: Float, screenW: Float, screenH: Float, wallpaper: ImageBitmap,
        iconFor: (String, UserHandle) -> ImageBitmap?,
        drawBackdrop: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
        onAddWallpaper: () -> Unit,
        overApp: Boolean,
    ) = NotificationCenter(this, density, screenW, screenH, wallpaper, iconFor, drawBackdrop, onAddWallpaper, overApp)
}

/** Plugin entry (docs/PLUGINS.md): bundled into debug builds, downloaded as liquidy-nc.zip in release builds. */
class NotificationCenterPlugin : io.github.janhurn9400.liquidy.plugins.NcPlugin {
    override val id = io.github.janhurn9400.liquidy.plugins.NcPlugin.ID
    override fun createModel(scope: CoroutineScope, onHideFromOpen: () -> Unit, onUnlock: () -> Unit) =
        NotificationCenterModel(scope).also { it.onHideFromOpen = onHideFromOpen; it.onUnlock = onUnlock }
    @Composable override fun Content(host: io.github.janhurn9400.liquidy.plugin.PluginHost) {}
}

/**
 * Notification Center: a clear glass sheet that comes down from the top (the home stays visible through it while it
 * moves), big clock + date like the lock screen, the notifications as glass cards grouped per app into stacks that
 * expand, swipe to delete, long press for actions incl. inline quick reply. Flashlight + camera at the bottom.
 */
@Composable
fun NotificationCenter(
    model: NotificationCenterModel,
    density: Float,
    screenW: Float,
    screenH: Float,
    wallpaper: ImageBitmap,
    /** The launcher's icon for an app (icon packs, styles); null → the app's own icon. */
    iconFor: (String, UserHandle) -> ImageBitmap?,
    /** What lies behind the sheet (wallpaper + home), screen coordinates — bent by the glass edge. */
    drawBackdrop: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = { drawImage(wallpaper) },
    /** Gallery "+": a new look for the wallpaper (opens the launcher's wallpaper editor). */
    onAddWallpaper: () -> Unit = {},
    /** In front of an app (Launcher Settings): closing keeps the NC's own wallpaper below the sheet (user's iPhone). */
    overApp: Boolean = false,
) {
    if (!model.visible) return
    // the sheet lists the Live Activities itself: no Dynamic Island and no banners over it
    androidx.compose.runtime.LaunchedEffect(model) {
        androidx.compose.runtime.snapshotFlow { model.shown > 0.5f }.collect { io.github.janhurn9400.liquidy.ui.island.IslandOverlay.cover(model, it) }
    }
    androidx.compose.runtime.DisposableEffect(model) { onDispose { io.github.janhurn9400.liquidy.ui.island.IslandOverlay.cover(model, false) } }
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // its own lock-screen wallpaper (LockStyle.wallpaper; "home" = the home's). Debug `--ez testbg true` forces the
    // stripes like the reference video's for 1:1 glass comparisons
    val lockId = if (NcDebug.stripes) "stripes" else io.github.janhurn9400.liquidy.data.LockStyle.wallpaper
    val lockVariant = io.github.janhurn9400.liquidy.data.LockStyle.variant
    if (lockId == LockWallpapers.WEATHER) {
        // fetched like for the widget; reading the state here redraws the sky when it arrives or changes
        @Suppress("UNUSED_VARIABLE") val sky = io.github.janhurn9400.liquidy.data.WeatherRepository.state.collectAsState().value
        LaunchedEffect(model.open) { io.github.janhurn9400.liquidy.data.WeatherRepository.refresh(context) }
    }
    val shuffled = LockWallpapers.shuffleKey(lockId, lockVariant)
    val extend = io.github.janhurn9400.liquidy.data.LockStyle.extend
    val lockWall = remember(lockId, lockVariant, shuffled, extend, screenW, screenH) { LockWallpapers.bitmap(context, lockId, lockVariant, screenW.toInt(), screenH.toInt(), extend) }
    val homeWall = wallpaper
    // Depth Effect: only a photo has a subject to cut out; the compact clock is too small to stand behind anything
    val depthPhoto = lockWall?.takeIf { io.github.janhurn9400.liquidy.data.LockStyle.depth && !io.github.janhurn9400.liquidy.data.LockStyle.compact && (lockId.startsWith("photo:") || lockId.startsWith(LockWallpapers.SHUFFLE)) }
    val cutout by androidx.compose.runtime.produceState<ImageBitmap?>(null, depthPhoto) {
        value = null
        if (depthPhoto != null) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            io.github.janhurn9400.liquidy.data.DepthCutout.of(context, depthPhoto.asAndroidBitmap())?.asImageBitmap()
        }
    }
    // Depth Effect steps back when the subject would hide too much of the time
    val subject = remember(cutout, io.github.janhurn9400.liquidy.data.LockStyle.height, io.github.janhurn9400.liquidy.data.LockStyle.font,
        io.github.janhurn9400.liquidy.data.LockStyle.numerals) {
        cutout?.takeIf {
            val lock = io.github.janhurn9400.liquidy.data.LockStyle
            val w = minOf(screenW - 2 * NcLayout.clockSide.value * density, CLOCK_MAX_W * density)
            val top = NcLayout.clockTop.value * density
            io.github.janhurn9400.liquidy.data.DepthCutout.coverage(it.asAndroidBitmap(), ((screenW - w) / 2).toInt(), top.toInt(), ((screenW + w) / 2).toInt(),
                (top + NcLayout.clockHeight.value * density * lock.heightFor(lock.font, lock.height)).toInt()) <= io.github.janhurn9400.liquidy.data.DepthCutout.MAX_CLOCK_COVER
        }
    }
    @Suppress("NAME_SHADOWING") val wallpaper = lockWall ?: wallpaper
    LaunchedEffect(Unit) {
        io.github.janhurn9400.liquidy.data.LockStyle.ensureLoaded(context); SystemControls.refresh(context)
        io.github.janhurn9400.liquidy.data.NotificationOptions.load(context); io.github.janhurn9400.liquidy.data.FocusState.refresh(context)
    }
    val focus = io.github.janhurn9400.liquidy.data.FocusState.focus
    LaunchedEffect(focus) { if (!model.customising) io.github.janhurn9400.liquidy.data.LockStyle.applyFocus(context, focus) }
    val screenPt = screenH / density
    val style = io.github.janhurn9400.liquidy.data.LockStyle
    // where the clock ends and the widgets / list start (pt)
    // every face is one clock whose height the edit handle sets (ClockFaces; the old short "wide" face is gone)
    // compact (iOS 27): the row with date and time is all there is, widgets and list move up below it
    val clockBottomPt = if (style.compact) NcLayout.dateTop.value + NcLayout.dateSize.value * CAP_HEIGHT
        else NcLayout.clockTop.value + NcLayout.clockHeight.value * style.heightFor(style.font, style.height)
    // widgets: right under the clock, or at the bottom above the buttons — the user drags them in the edit view
    // [user's iPhone recording 12-01: 16.5 s under the clock, 37.6 s at the bottom]
    val widgetsHighPt = clockBottomPt + NcLayout.widgetTop.value
    // at the bottom: above the flashlight / camera on a phone [MEASURED]; on wide screens the row fits between them, so it
    // sits on their line and leaves the notifications more room (user 12-01: "too high, you see too little of the list")
    val rowW = io.github.janhurn9400.liquidy.ui.notifications.LockWidgets.units(style.widgets).coerceAtLeast(2) *
        (NcLayout.widgetSmall.value + NcLayout.widgetGap.value)
    val besideButtons = rowW + 2 * (NcLayout.buttonX.value + NcLayout.button.value) < screenW / density
    val widgetsLowPt = if (besideButtons) screenPt - NcLayout.buttonY.value - NcLayout.widgetSmall.value / 2
        else screenPt - NcLayout.widgetFromBottom.value
    val low = style.widgetsLow
    val widgetsTopPt = if (low) widgetsLowPt else widgetsHighPt
    val hasWidgetRow = style.widgets.isNotEmpty() || model.editing
    // under the clock the list starts below the widgets; at the bottom it ends above them (they stay put while it scrolls)
    val listTopPt = (if (hasWidgetRow && !low) widgetsTopPt + NcLayout.widgetSmall.value else clockBottomPt) + NcLayout.listGap.value
    val listBottomPt = if (hasWidgetRow && low) screenPt - widgetsLowPt + NcLayout.listGap.value else null
    val g = { model.gallery.value }
    val galleryCorner = NcLayout.galleryCorner.value * density
    // card pitch in the gallery: card (0.71 of the screen) + gap [MEASURED] 282 + 24 = 306 pt on 402
    val galleryScale = galleryScaleFor(sheetHeightPt = screenH / density)
    val galleryPitch = screenW * galleryScale + NcLayout.galleryGap.value * density
    val listState = rememberLazyListState()
    // how far the list has scrolled up from its start (px): item sizes are remembered as they pass, so the clock keeps
    // moving up correctly even once the header item has left the list's viewport
    val itemSizes = remember { HashMap<Int, Int>() }
    fun listScrollPx(): Float {
        if (model.editing) return 0f
        val idx = listState.firstVisibleItemIndex
        listState.layoutInfo.visibleItemsInfo.forEach { itemSizes[it.index] = it.size }
        var sum = 0f
        for (i in 0 until idx) sum += (itemSizes[i] ?: 0) + NcLayout.gap.value * density
        return sum + listState.firstVisibleItemScrollOffset
    }
    // a clock stretched with the handle is pushed smaller by the list scrolling up, down to its normal height; only then
    // does it move up with the list [user's iPhone recording 12-01 11:48, 9.5–13 s]. The date stays meanwhile.
    val clockStretchPx = if (style.compact) 0f else NcLayout.clockHeight.value * density *
        (style.heightFor(style.font, style.height) - NcLayout.clockHMinScale.value).coerceAtLeast(0f)
    val p = { model.progress.value }
    // how far the NC's own wallpaper covers the sheet (M-NC.cover): 0 while it is clear glass, 1 once arrived
    // while pulled the home fades with the sheet's last stretch (M-NC.cover); once arrived the rest fades on its own clock
    val sheetCover = {
        val ramp = ((p() - Motion.ncCover.value) / (1f - Motion.ncCover.value)).coerceIn(0f, 1f)
        if (model.coverFade.value > 0f) 1f else ramp
    }
    // sheet: bottom edge at p · screen height; drawn taller upwards so an overshoot never shows a gap at the top
    // the sheet's bottom corners snap into the display's own rounded corners like on the original: the radius the
    // device reports (Android 12+), else T-NC.corner (measured on the user's phone)
    val view = androidx.compose.ui.platform.LocalView.current
    val cornerPx = remember(view, density) { sheetCornerPx(view, density) }
    val sheetShape = remember(screenW, screenH, cornerPx) {
        GenericShape { size, _ ->
            val r = cornerPx
            addRoundRect(RoundRect(0f, -size.height, size.width, size.height,
                topLeftCornerRadius = CornerRadius.Zero, topRightCornerRadius = CornerRadius.Zero,
                bottomLeftCornerRadius = CornerRadius(r), bottomRightCornerRadius = CornerRadius(r)))
        }
    }
    // the glass inside the Notification Center (panels, dialog) refracts its own wallpaper, not the home's
    androidx.compose.runtime.CompositionLocalProvider(io.github.janhurn9400.liquidy.ui.home.LocalWallpaper provides wallpaper) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
    // the sheet is as tall as this window, which can be taller than screenH (the gesture bar area): everything aligned
    // with the sheet's edge uses this height — with screenH the lens ended ≈ 23 pt above the real edge (Duo emulator)
    val sheetH = constraints.maxHeight.toFloat()
    // gallery: black behind the shrunk card
    // closing from open: only a wallpaper below the rising sheet until the home zooms in — the home's (original
    // 11.45–11.77 s); in front of an app the NC's own stays until the switch to the app (user's iPhone, 2026-11-30)
    val belowWall = if (overApp) wallpaper else homeWall
    if (model.homeHidden) Box(Modifier.fillMaxSize().drawBehind { drawImage(belowWall) })
    // black at once (the original: 27.87 s) — a fade let the home's dock flash around the shrinking card
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (g() > 0f) 1f else 0f }.background(Color.Black))
    // pulled over an app: what lies below the sheet dims with the edge position (T-NC.dimMax / dimFull)
    // it follows the sheet's rounded bottom corners — a plain rect from the edge left the app undimmed beside the curve
    // (a straight line instead of the corners)
    if (overApp) Box(Modifier.fillMaxSize().drawBehind {
        val edge = p().coerceAtLeast(0f) * size.height
        val a = NcLayout.dimMax.value * (edge / (NcLayout.dimFull.value * density)).coerceIn(0f, 1f)
        if (a > 0f) {
            val r = cornerPx
            drawRect(Color.Black.copy(alpha = a), Offset(0f, edge), Size(size.width, size.height - edge))
            // beside the rounded corners: dimmed like below (the sheet uses the display's own corner radius, so once
            // open these wedges are the display's corners — turning them black only drew black lines mid-way)
            val band = androidx.compose.ui.graphics.Path().apply { addRect(Rect(0f, edge - r, size.width, edge)) }
            val sheet = androidx.compose.ui.graphics.Path().apply {
                addRoundRect(RoundRect(0f, edge - 2 * r, size.width, edge,
                    topLeftCornerRadius = CornerRadius.Zero, topRightCornerRadius = CornerRadius.Zero,
                    bottomLeftCornerRadius = CornerRadius(r), bottomRightCornerRadius = CornerRadius(r)))
            }
            drawPath(androidx.compose.ui.graphics.Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, band, sheet),
                Color.Black.copy(alpha = a))
        }
    })
    Box(
        Modifier
            .fillMaxSize()
            // Lock Screen: swipe left opens the camera, down Search, right Today View [iPhone User Guide]. Cards and widgets
            // that take the drag keep it, and so does a list that can be pushed down.
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!LockScreen.restricted || down.isConsumed || model.editing || model.gallery.value > 0f) return@awaitEachGesture
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var pull: LockScreen.Pull? = null
                    var horizontal = false
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (pull == null && currentEvent.changes.count { it.pressed } > 1) break // two fingers: a pinch
                        val d = c.position - down.position
                        // the list takes every vertical drag, also when there is nothing in it to move
                        if (c.isConsumed && pull == null && !(model.listStill && d.y > 0 && d.y > 2 * abs(d.x))) break
                        tracker.addPosition(c.uptimeMillis, c.position)
                        if (pull == null) {
                            if (-d.x > NcLayout.cameraSwipe.value * density && -d.x > 2 * abs(d.y)) {
                                c.consume()
                                LockControls.secureCamera(context)
                                break
                            }
                            val slop = viewConfiguration.touchSlop
                            if (d.y > slop && d.y > 2 * abs(d.x)) pull = LockScreen.search
                            else if (d.x > slop && d.x > 2 * abs(d.y)) { pull = LockScreen.widgets; horizontal = true }
                        }
                        pull?.let { c.consume(); it.pull((if (horizontal) d.x else d.y).coerceAtLeast(0f) / density) }
                        if (!c.pressed) break
                    }
                    pull?.let { val v = tracker.calculateVelocity(); it.release((if (horizontal) v.x else v.y) / density) }
                }
            }
            // swipe up from the bottom (or anywhere once the list can't scroll further) takes the sheet away with the finger
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (!model.open || model.dragging || model.editing || model.gallery.value > 0f) return@awaitEachGesture
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var taking = false
                    var endDy = 0f
                    var endMs = 0L
                    val slop = viewConfiguration.touchSlop
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        c.historical.forEach { tracker.addPosition(it.uptimeMillis, it.position) }
                        tracker.addPosition(c.uptimeMillis, c.position)
                        val d = c.position - down.position
                        endDy = d.y / density; endMs = c.uptimeMillis - down.uptimeMillis
                        if (!taking && ev.changes.count { it.pressed } > 1) break
                        if (!taking && (abs(d.y) > slop || abs(d.x) > slop)) {
                            val fromBottom = down.position.y > size.height - NcLayout.edgeZone.value * density
                            if (d.y < 0 && abs(d.y) > abs(d.x) && model.replyKey == null && (fromBottom || (!LockScreen.restricted && !model.listHidden && !listState.canScrollForward))) {
                                taking = true
                                model.beginClose()
                            } else break // the list / a card handles it
                        }
                        if (taking) {
                            c.consume()
                            model.dragClose((-(d.y + slop)).coerceAtLeast(0f) / density, screenPt)
                        }
                        if (!c.pressed) break
                    }
                    if (taking) model.endClose(Motion.releaseVelocity(tracker.calculateVelocity().y / density, endDy, endMs), screenPt)
                }
            }
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = (p() - 1f) * size.height
                    val k = g()
                    val a = model.addNewBg.value
                    if (a > 0f) {
                        val b = a * NcLayout.addNewBlur.value * density
                        renderEffect = androidx.compose.ui.graphics.BlurEffect(b, b, androidx.compose.ui.graphics.TileMode.Decal)
                        alpha = 1f - a * ADD_NEW_DIM
                    } else { renderEffect = null; alpha = 1f }
                    val z = model.newZoom.value
                    val from = model.zoomFrom
                    if (k > 0f) {
                        // gallery card: the face shrinks about the screen centre, all corners round (M-NC-GALLERY);
                        // paging moves it sideways by the card pitch (M-NC-GALLERY-PAGE)
                        val sc = 1f + (galleryScale - 1f) * k
                        scaleX = sc; scaleY = sc
                        translationX = -model.galleryPage.value * galleryPitch * k
                        shape = RoundedCornerShape(galleryCorner * k)
                    } else if (z < 1f && from != null) {
                        // new face: the tapped Featured card zooms out to full size (lock-wallpaper-editor 18.0–18.4 s)
                        val sc = from.width / size.width + (1f - from.width / size.width) * z
                        scaleX = sc; scaleY = sc
                        translationX = (from.center.x - size.width / 2) * (1f - z)
                        translationY = (from.center.y - size.height / 2) * (1f - z)
                        shape = RoundedCornerShape(galleryCorner)
                    } else { shape = sheetShape; translationX = 0f }
                    clip = true
                }
                .drawBehind {
                    val ty = (p() - 1f) * size.height
                    // home hidden once the sheet has arrived (M-NC.cover); while moving it is clear glass
                    val cover = sheetCover()
                    if (cover > 0f) {
                        translate(0f, -ty) { drawImage(wallpaper, alpha = cover) }
                    }
                    // released to open: inside the sheet the home zooms out of the screen centre towards the viewer
                    // while it fades, over the lock wallpaper (M-NC.homeOut, measured frame by frame 12-01 23:13)
                    val z = model.coverFade.value
                    if (z > 0f && z < 1f && !model.homeHidden) {
                        val t = z * Motion.ncHomeOut.value / 1000f
                        val a = kotlin.math.exp(-t / (Motion.ncHomeOutTau.value / 1000f))
                        val sc = 1f + Motion.ncHomeOutScale.value *
                            Math.pow((t / (Motion.ncHomeOutScaleAt.value / 1000f)).toDouble(), HOME_OUT_EXP).toFloat()
                        if (a > 0.01f) translate(0f, -ty) {
                            drawContext.canvas.saveLayer(Rect(0f, 0f, size.width, size.height), androidx.compose.ui.graphics.Paint().apply { alpha = a })
                            withTransform({ scale(sc, sc, Offset(size.width / 2, size.height / 2)) }) { drawBackdrop() }
                            drawContext.canvas.restore()
                        }
                    }
                    if (overApp && cover < 1f) {
                        // over an app: a faint grey veil, and a white wash towards the edge (T-NC.appVeil / wash…)
                        drawRect(Color.Black.copy(alpha = NcLayout.appVeil.value * (1f - cover)), Offset(0f, -size.height), Size(size.width, size.height * 2))
                        val wh = NcLayout.washH.value * density
                        drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0f), 1f to Color.White.copy(alpha = NcLayout.washMax.value * (1f - cover)),
                            startY = size.height - wh, endY = size.height), Offset(0f, size.height - wh), Size(size.width, wh))
                    } else {
                        // the glass is a little lighter than what lies behind it (T-NC.haze)
                        drawRect(Color.White.copy(alpha = NcLayout.haze.value), Offset(0f, -size.height), Size(size.width, size.height * 2))
                    }
                }
        ) {
            // thick glass along the bottom edge: bends the home behind, rim light, slight colour fringe (T-NC.lens…)
            // the whole sheet height: the sides refract too (T-NC.lensSide…), not only the bottom band
            val belowPx = (NcLayout.lensAmount.value + 8f) * density
            // only while the sheet moves: settled, it covers the home and there is nothing to bend
            if (!model.editing) SheetLens(
                Modifier.graphicsLayer { alpha = if ((model.covered && model.lens.value <= 0.002f) || g() > 0f) 0f else 1f }.fillMaxWidth()
                    .wrapContentHeight(Alignment.Top, unbounded = true).requiredHeight(((sheetH + belowPx) / density).dp),
                density, bandTopY = { (p() - 1f) * sheetH }, below = belowPx, radiusPx = cornerPx, strength = { model.lens.value }, light = 0f, // no light edge, neither over apps nor on the home (user 11-30)
                tint = if (overApp) Color.Black.copy(alpha = NcLayout.appVeil.value) else Color.White.copy(alpha = NcLayout.haze.value),
                // home hidden (closing from open): the edge bends only the wallpaper, not the home's dots / dock
                drawBackdrop = {
                    if (model.homeHidden) drawImage(belowWall) else drawBackdrop()
                    // what the sheet itself shows there: the lock wallpaper fading in on top (M-NC.cover) — without it the
                    // band showed only the light app while the sheet beside it already showed the wallpaper (a light rim)
                    val cv = sheetCover()
                    if (cv > 0f) drawImage(wallpaper, alpha = cv)
                })
            ClockAndDate(density, screenW, screenH, wallpaper, wallTop = { -(p() - 1f) * sheetH },
                edit = { if (model.editing) model.editFade.value.coerceIn(0f, 1f) else 0f },
                // while pulled the digits bend the app / home behind, then the lock wallpaper as it covers (user 11-30)
                behind = if (model.editing) null else ({
                    translate(0f, -(p() - 1f) * sheetH) {
                        if (model.homeHidden) drawImage(belowWall) else drawBackdrop()
                        val cv = sheetCover()
                        if (cv > 0f) drawImage(wallpaper, alpha = cv)
                    }
                }), scroll = { (listScrollPx() - clockStretchPx).coerceAtLeast(0f) },
                shrink = { listScrollPx().coerceIn(0f, clockStretchPx) }) {
                // fades with the sheet: in from ≈ ⅓ of the pull, full at ≈ ¾ (M-NC.clockFrom / clockTo)
                val pull = ((p() - Motion.ncClockFrom.value) / (Motion.ncClockTo.value - Motion.ncClockFrom.value)).coerceIn(0f, 1f)
                if (model.editing) 1f else pull
            }
            // the subject of the photo, exactly where the wallpaper has it, over the clock and under everything else
            subject?.let { cut -> SpatialSubject(cut, model.open, density, { -(p() - 1f) * sheetH }, sheetCover) }
            // under the clock the widgets scroll away with it; at the bottom they stay put
            if (!model.editing && LockScreen.allows(LockScreen.Access.Widgets)) LockWidgetRow(model, widgetsTopPt, scroll = { if (low) 0f else listScrollPx() })
            if (!model.editing) Box(Modifier.fillMaxSize().graphicsLayer { alpha = (1f - g()).coerceIn(0f, 1f) }) {
                androidx.compose.runtime.CompositionLocalProvider(LocalCardsOverLive provides !model.covered) {
                    NotificationList(model, listState, wallpaper, density, screenW, iconFor, listTopPt, listBottomPt, clockStretchPx)
                }
            }
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = (1f - 2f * g()).coerceIn(0f, 1f) }) { BottomButtons(model, density) }
            // home indicator on the sheet: rides with it while it moves (original 11.6 s); at rest Android's own gesture
            // bar sits there, so ours fades out just before the sheet arrives (two bars would show)
            if (!model.editing) Canvas(Modifier.fillMaxSize().graphicsLayer {
                alpha = (1f - ((p() - BAR_HIDE_FROM) / (1f - BAR_HIDE_FROM)).coerceIn(0f, 1f)) * (1f - 2f * g()).coerceIn(0f, 1f)
            }) {
                val bw = NcLayout.barW.value * density; val bh = NcLayout.barH.value * density
                drawRoundRect(Color.White, Offset((size.width - bw) / 2, size.height - (NcLayout.barBottom.value + NcLayout.barH.value) * density),
                    Size(bw, bh), CornerRadius(bh / 2))
            }
            io.github.janhurn9400.liquidy.ui.common.FixedTextSize {
                if (model.editing) {
                    EditChrome(model, clockBottomPt, widgetsTopPt, otherWidgetSlotPt = if (low) widgetsHighPt else widgetsLowPt,
                        lowSlotPt = widgetsLowPt, lowBesideButtons = besideButtons)
                    // above the edit chrome (its full-screen gestures took the touches): drag between the two places
                    LockWidgetRow(model, widgetsTopPt, otherSlotPt = if (low) widgetsHighPt else widgetsLowPt)
                }
            }
        }
    }
    // gallery (outside the card's transform, below the chrome): a tap on the card goes back to the face (or, on the ADD NEW card, opens Add New); a sideways drag pages
        if (g() > 0f && !model.editing) Box(Modifier.fillMaxSize().pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val tracker = VelocityTracker(); tracker.addPosition(down.uptimeMillis, down.position)
                val start = model.galleryPage.value
                var dragging = false
                scope.launch { model.galleryPage.stop() }
                while (true) {
                    val ev = awaitPointerEvent()
                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                    tracker.addPosition(c.uptimeMillis, c.position)
                    // window coordinates: this layer doesn't move with the card (it used to sit inside the moving,
                    // scaled card — the finger was measured in a frame that moved with it, so the card only half
                    // followed and jumped while the neighbours ran ahead)
                    val dx = c.position.x - down.position.x
                    val dy = c.position.y - down.position.y
                    // swipe up on a Lock Screen offers to delete it [iPhone User Guide]; swipe down puts that away
                    if (!dragging && abs(dy) > viewConfiguration.touchSlop && abs(dy) > abs(dx)) {
                        model.deleteStep = if (dy < 0 && !model.onAddNewCard && style.faces.size > 1) 1 else 0
                        c.consume()
                        return@awaitEachGesture
                    }
                    if (!dragging && abs(dx) > viewConfiguration.touchSlop) { dragging = true; model.deleteStep = 0 }
                    if (dragging) {
                        c.consume()
                        val raw = start - dx / galleryPitch
                        val max = (style.faces.size - style.current).toFloat(); val min = -style.current.toFloat()
                        val shown = when { raw < min -> min - Motion.rubberBand((min - raw) * galleryPitch, galleryPitch) / galleryPitch
                            raw > max -> max + Motion.rubberBand((raw - max) * galleryPitch, galleryPitch) / galleryPitch; else -> raw }
                        scope.launch { model.galleryPage.snapTo(shown) }
                    }
                    if (!c.pressed) break
                }
                if (dragging) model.galleryRelease(-tracker.calculateVelocity().x / galleryPitch, context, start)
                else if (model.deleteStep > 0) model.deleteStep = 0
                else if (model.gallery.targetValue > 0f) { if (model.onAddNewCard) model.openAddNew() else model.exitGallery() }
            }
        })
    // the gallery and editors have measured places: their text stays at the drawn size
    io.github.janhurn9400.liquidy.ui.common.FixedTextSize {
        if (g() > 0f) GalleryNeighbours(model, density, screenW, screenH, galleryPitch, homeWall)
        // Customise / + rims take the colour of the card above them — blended between the cards while swiping
        val faceTints = remember(style.faces, style.current, lockWall) {
            style.faces.mapIndexed { i, f ->
                if (i == style.current) LockWallpapers.bottomTint(lockWall ?: homeWall)
                else LockWallpapers.bottomTint(LockWallpapers.bitmap(context, f.wallpaper, f.variant, TINT_W, TINT_H, f.extend) ?: homeWall)
            } + listOf<Color?>(null) // the ADD NEW card
        }
        val rimTint = {
            val pos = (style.current + model.galleryPage.value).coerceIn(0f, (faceTints.size - 1).toFloat())
            val i = pos.toInt(); val t = pos - i
            val a = faceTints.getOrNull(i) ?: Color.White; val b = faceTints.getOrNull(i + 1) ?: Color.White
            androidx.compose.ui.graphics.lerp(a, b, t)
        }
        if (g() > 0f) GalleryChrome(model, screenW / density, screenH / density, rimTint = rimTint,
            onAdd = { model.openAddNew() })
        AddNewSheet(model, onPick = { model.hide(unlock = false); onAddWallpaper() })
        if (model.editing && model.sheet == null) NewFaceChrome(model)
        PairDialog(model, lockWall ?: homeWall, homeWall, onCustomiseHome = { model.hide(unlock = false); onAddWallpaper() })
        LockSheets(model)
    }
    }
    }
}

/** The cut-out subject in front of the clock; tilting the phone moves it a little (a two-layer "spatial" photo). */
@Composable
private fun SpatialSubject(cut: ImageBitmap, listening: Boolean, density: Float, top: () -> Float, alpha: () -> Float) {
    val context = LocalContext.current
    var tilt by remember { androidx.compose.runtime.mutableStateOf(Offset.Zero) }
    // the sensor is off while the screen is off or another app is in front
    LaunchedWhileStarted(listening) {
        if (!listening) return@LaunchedWhileStarted
        val parallax = io.github.janhurn9400.liquidy.data.TiltParallax(context) { x, y -> tilt = Offset(x, y) }
        parallax.start()
        try { kotlinx.coroutines.awaitCancellation() } finally { parallax.stop() }
    }
    val spatial = io.github.janhurn9400.liquidy.design.SpatialLayout
    Canvas(Modifier.fillMaxSize().graphicsLayer {
        scaleX = spatial.scale; scaleY = spatial.scale
        // the side tilted away comes towards you: the near layer slides against the far one
        translationX = -tilt.x * spatial.shift * density
        translationY = tilt.y * spatial.shift * density
    }) { drawImage(cut, Offset(0f, top()), alpha = alpha()) }
}

@Composable
private fun ClockAndDate(density: Float, screenW: Float, screenH: Float, wallpaper: ImageBitmap, wallTop: () -> Float,
                         /** 0 … 1 = how far the edit view is in: the date moves up into its box (T-NC.editDateTop) */
                         edit: () -> Float = { 0f },
                         /** draws what really lies behind the clock (sheet coordinates); null = the wallpaper only */
                         behind: (DrawScope.() -> Unit)? = null,
                         /** px the notification list has scrolled up: clock + date move up with it (recording 12-01, 20.2 s) */
                         scroll: () -> Float = { 0f },
                         /** px the stretched clock is pushed smaller by the list (its bottom moves up, the top stays) */
                         shrink: () -> Float = { 0f }, alpha: () -> Float) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedWhileStarted { while (true) { now = System.currentTimeMillis(); delay(1000L - now % 1000L) } }
    val context = LocalContext.current
    val locale = Locale.getDefault()
    val time = remember(now / 60000) {
        val pat = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
        java.text.SimpleDateFormat(pat, locale).format(Date(now))
    }
    val date = remember(now / 60000) {
        java.text.SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale).format(Date(now))
    }
    val measurer = rememberTextMeasurer()
    val dateStyle = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = NcLayout.dateSize.value.sp, color = Color.White)
    val style = io.github.janhurn9400.liquidy.data.LockStyle
    val clockTop = NcLayout.clockTop.value * density
    val avail = minOf(screenW - 2 * NcLayout.clockSide.value * density, CLOCK_MAX_W * density)
    // handle height minus what the list pushes away; the glass mask follows it in SHRINK_STEP_PT steps (rebuilt only
    // while the clock is being squeezed, not while it scrolls)
    val clockH = NcLayout.clockHeight.value * density
    // the latest lambda: it carries the current stretch (the first one captured the style before it was loaded)
    val shrinkNow by androidx.compose.runtime.rememberUpdatedState(shrink)
    val shrinkSteps by remember { androidx.compose.runtime.derivedStateOf { (shrinkNow() / density / SHRINK_STEP_PT).roundToInt() } }
    fun heightNow(shrinkPx: Float) = style.height - shrinkPx / clockH
    // Glass: the digits become a mask + height field once per minute / style change, then one shader per frame
    val glassMask = remember(time, style.numerals, style.font, style.weight, style.solid, style.compact, style.height, screenW, screenH, shrinkSteps) {
        if (style.solid || style.compact) null else buildGlassClockMask(screenW.toInt(), screenH.toInt(), density, GLASS_BLUR_PT * density) {
            drawLockClock(time, measurer, density, screenW / 2, clockTop, clockH, avail,
                colour = Color.White, solid = true, heightScale = heightNow(shrinkSteps * SHRINK_STEP_PT * density))
        }
    }
    val glassShader = remember { GlassClockShader() }
    Canvas(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha(); translationY = -scroll() }) {
        // date: cap top at T-NC.dateTop
        val dl = measurer.measure(date, dateStyle)
        drawDateRow(dl, (NcLayout.dateTop.value + (NcLayout.editDateTop.value - NcLayout.dateTop.value) * edit()) * density, density, style.compact, time)
        // clock in the chosen face: Liquid Glass refracting the wallpaper, or solid colour (LockStyle)
        val m = glassMask
        if (m != null) { if (behind == null) with(glassShader) { drawGlassClockShader(m, wallpaper, wallTop() + scroll(), style.tone, style.clockColour, density) } }
        else if (!style.compact) drawLockClock(time, measurer, density, size.width / 2, clockTop, clockH, avail, heightScale = heightNow(shrink()))
    }
    // glass clock over what really lies behind: a layer drawing it, refracted through the digits (RenderEffect)
    val m = glassMask
    if (m != null && behind != null) Canvas(Modifier.fillMaxSize().graphicsLayer {
        this.alpha = alpha()
        translationY = -scroll() // the digits move up; what lies behind is drawn back where it really is
        renderEffect = with(glassShader) { effect(m, style.tone, style.clockColour, density) }.asComposeRenderEffect()
    }) { translate(0f, scroll()) { behind() } }
}

@Composable
private fun NotificationList(
    model: NotificationCenterModel,
    listState: androidx.compose.foundation.lazy.LazyListState,
    wallpaper: ImageBitmap,
    density: Float,
    screenW: Float,
    iconFor: (String, UserHandle) -> ImageBitmap?,
    listTopPt: Float,
    listBottomPt: Float? = null,
    /** px the list must be able to scroll even when it is short: room to push a stretched clock down to normal */
    pushRoomPx: Float = 0f,
) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val all = NotificationStore.items
    val redact = LockScreen.redact
    val earlier = LockScreen.allows(LockScreen.Access.NotificationCenter)
    val items = if (!LockScreen.restricted) all else remember(all, redact, earlier, LockScreen.lockedSince) {
        NotificationStore.forLockScreen(context, if (earlier) all else NotificationStore.since(all, LockScreen.lockedSince))
    }
    // Now Playing and other Live Activities stand above the notifications (locked without previews: music and timers only)
    val live = if (!LockScreen.allows(LockScreen.Access.LiveActivities)) emptyList()
        else LiveActivities.onLockScreen.filter { !redact || it.kind == LiveActivities.Kind.Music || it.kind == LiveActivities.Kind.Timer }
    val nothing = items.isEmpty() && live.isEmpty()
    androidx.compose.runtime.SideEffect { model.listStill = nothing || piled(model) }
    val stacks = remember(items) { items.groupBy { it.stackKey } }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // nothing left: no hidden list to bring back
    androidx.compose.runtime.LaunchedEffect(nothing) { if (nothing) { model.listHidden = false; model.listDrop.snapTo(0f) } }
    val maxW = NcLayout.maxWidth.value.dp
    val rootWin = remember { floatArrayOf(0f, 0f) }   // this box in window px (tap-outside test for an open swipe)
    var listWidthPx by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    // the list ends above the widgets and the bottom buttons and is cut off there — it never draws over them
    val listBottom = maxOf(NcLayout.buttonY.value + NcLayout.button.value, listBottomPt ?: 0f)
    var options by remember { androidx.compose.runtime.mutableStateOf<List<NotificationStore.Item>?>(null) }
    // the list coming in / going out: no gathering — the cards come up out of the list's lower edge one after another
    // (tuck) while the list grows from slightly smaller [recording 12-01 #2, 18.53–19.12 s]
    fun listGather() = 0f
    /** How far (edge steps) the list's first card is past the lower edge — see [tuck]. */
    fun firstCardEdge(): Float {
        val info = listState.layoutInfo
        val first = info.visibleItemsInfo.firstOrNull { it.key != "section" && (it.key as? String)?.let { k -> k.startsWith("h:") || k.startsWith("live:") } != true } ?: return 0f
        val limit = info.viewportSize.height + info.viewportStartOffset - listBottom * density - model.listDrop.value * density
        return ((first.offset + first.size - limit) / (EDGE_STEP * density)).coerceAtLeast(0f)
    }
    /** Collapsed stacks show up to two cards peeking out under their top card. */
    fun peeksOf(itemKey: Any): Int {
        val entry = stacks.entries.firstOrNull { it.value.first().key == itemKey } ?: return 0
        return if (entry.key in model.expanded) 0 else (entry.value.size - 1).coerceIn(0, 2)
    }
    fun listShrink() = (model.listDrop.value / Motion.ncListGather.value).coerceIn(0f, 1f)
    Box(Modifier.fillMaxSize()
        // Lock Screen: pinch the notifications to change the layout [iPhone User Guide]. The guide gives no direction:
        // fingers together = more compact (list → stack → count) is our guess.
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var start = 0f
                var done = false
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val fingers = ev.changes.filter { it.pressed }
                    if (ev.changes.none { it.pressed }) break
                    if (!LockScreen.restricted || !model.open || model.editing || model.gallery.value > 0f || nothing) continue
                    if (fingers.size >= 2) {
                        val apart = (fingers[0].position - fingers[1].position).getDistance()
                        if (start == 0f) start = apart
                        val ratio = if (start > 0f) apart / start else 1f
                        if (!done && (ratio < Motion.ncPinch.value || ratio > 1f / Motion.ncPinch.value)) {
                            done = true
                            val layouts = io.github.janhurn9400.liquidy.data.NotificationOptions.DisplayAs.entries // list, stack, count
                            val now = if (model.revealed) 0 else io.github.janhurn9400.liquidy.data.NotificationOptions.displayAs.ordinal
                            val next = (now + if (ratio < 1f) 1 else -1).coerceIn(0, layouts.lastIndex)
                            if (next != now) {
                                model.revealed = false
                                model.listHidden = false
                                io.github.janhurn9400.liquidy.data.NotificationOptions.setDisplayAs(context, layouts[next])
                                io.github.janhurn9400.liquidy.data.Haptics.tick(view)
                            }
                        }
                    }
                    // a second finger takes the touch away from cards and the list until all are up
                    if (start > 0f) ev.changes.forEach { it.consume() }
                }
            }
        }
        // long press on an empty spot (no card took the touch) → the gallery, like the original
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (down.isConsumed || !model.open) return@awaitEachGesture
                val longPress = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                        if (!c.pressed || c.isConsumed || (c.position - down.position).getDistance() > viewConfiguration.touchSlop) return@withTimeoutOrNull false
                    }
                    @Suppress("UNREACHABLE_CODE") false
                } == null
                if (longPress && model.gallery.value == 0f && !model.dragging) {
                    io.github.janhurn9400.liquidy.data.Haptics.tick(view)
                    // locked: asks for the passcode first, then the gallery (iPhone User Guide, "Create a custom iPhone Lock Screen")
                    if (LockScreen.restricted) LockScreen.customise?.invoke() else model.enterGallery()
                }
            }
        }
        // a card swiped open (Options / Clear): a tap anywhere else only closes it, like the original
        .onGloballyPositioned { val p = it.positionInWindow(); rootWin[0] = p.x; rootWin[1] = p.y }
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val b = NcSwipeOpen.bounds ?: return@awaitEachGesture
                if (b.contains(androidx.compose.ui.geometry.Offset(down.position.x + rootWin[0], down.position.y + rootWin[1]))) return@awaitEachGesture
                down.consume(); NcSwipeOpen.closeOpen()
                while (true) { // swallow the rest of this touch
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    ev.changes.forEach { it.consume() }
                    if (ev.changes.none { it.pressed }) break
                }
            }
        }
        // push the list down / pull it back up like the original [recording 12-01, 0.3–9 s]: at its top, a drag down moves
        // the whole list with the finger and, released far enough, slides it out of view; hidden, a drag up brings it back
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (!model.open || model.editing || model.gallery.value > 0f || nothing) return@awaitEachGesture
                // a closed pile has nothing to push down
                if (piled(model)) return@awaitEachGesture
                val hidden = model.listHidden
                val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                // the bottom edge belongs to closing the sheet
                if (hidden && down.position.y > size.height - NcLayout.edgeZone.value * density) return@awaitEachGesture
                // hidden = the list's top at its lower edge: it has slid out of view there (cut by tuck), and pulling up
                // brings it back from that edge at once (3.8 s)
                // … plus the edge's pile: every card has faded out there (EDGE_GONE), the sheet is clean
                val hiddenDrop = size.height / density - listBottom - listTopPt + NcLayout.gap.value + EDGE_GONE * EDGE_STEP
                val tracker = VelocityTracker(); tracker.addPosition(down.uptimeMillis, down.position)
                var taking = false
                val slop = viewConfiguration.touchSlop
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                    tracker.addPosition(c.uptimeMillis, c.position)
                    val d = c.position - down.position
                    if (!taking && (abs(d.y) > slop || abs(d.x) > slop)) {
                        if (abs(d.y) > abs(d.x) && ((!hidden && atTop && d.y > 0) || (hidden && d.y < 0))) taking = true else break
                    }
                    if (taking) {
                        c.consume()
                        val drop = if (!hidden) (d.y - slop).coerceAtLeast(0f) / density
                            else (hiddenDrop - (-(d.y + slop)).coerceAtLeast(0f) / density).coerceAtLeast(0f)
                        scope.launch { model.listDrop.snapTo(drop) }
                    }
                    if (!c.pressed) break
                }
                if (!taking) return@awaitEachGesture
                val v = tracker.calculateVelocity().y / density
                val drop = model.listDrop.value
                val hide = if (!hidden) drop > Motion.ncListHideAt.value || v > Motion.ncListFling.value
                    else !(hiddenDrop - drop > Motion.ncListShowAt.value || v < -Motion.ncListFling.value)
                model.listHidden = hide
                scope.launch { model.listDrop.animateTo(if (hide) hiddenDrop else 0f, (if (hide) Motion.ncListHide else Motion.ncListShow).spec(), v) }
            }
        }, contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            // full width, the cards keep maxW through the side padding: a swiped card slides out to the sheet's edge
            // instead of being cut at the list's own edge (LazyColumn clips to its bounds)
            modifier = Modifier.fillMaxSize().onSizeChanged { listWidthPx = it.width }.imePadding()
                .graphicsLayer {
                    translationY = model.listDrop.value * density
                    val sc = 1f - (1f - LIST_IN_SCALE) * listShrink()
                    scaleX = sc; scaleY = sc; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                },
            contentPadding = run {
                val sidePad = ((listWidthPx / density).dp - maxW).coerceAtLeast(0.dp) / 2
                PaddingValues(start = sidePad, end = sidePad, top = listTopPt.dp, bottom = (listBottom + NcLayout.gap.value).dp)
            },
            verticalArrangement = Arrangement.spacedBy(NcLayout.gap.value.dp),
        ) {
            live.forEach { a ->
                val k = "live:${a.key}"
                item(key = k) {
                    Box(Modifier.animateItem(placementSpec = null)
                        .tuck(listState, k, density, listBottom, peeksOf = ::peeksOf, drop = { model.listDrop.value * density })) {
                        NcSwipe(wallpaper, "Clear", onClear = { LiveActivities.clear(a) }, onOptions = null) { LiveCard(model, a) }
                    }
                }
            }
            // "Notification Center" with × (→ Clear → clears all), like the original's lock screen [recording 12-01]
            val listed = if (piled(model)) emptyMap() else stacks
            if (listed.isNotEmpty()) item(key = "section") {
                // pushed down, the header goes soft and fades (4.2–5.2 s)
                SectionHeader(Modifier.animateItem(placementSpec = null)
                    .tuck(listState, "section", density, listBottom, peeksOf = ::peeksOf, drop = { model.listDrop.value * density }).graphicsLayer {
                    // the header stays sharp while the list moves and goes blurry + clear only as its first card reaches the
                    // lower edge — gone before that card is [recording 12-01, 1.05–1.3 s; coming in 18.55–18.87 s]
                    val k = (firstCardEdge() / HEADER_FADE_DEPTH).coerceIn(0f, 1f)
                    val b = k * HEADER_BLUR * density
                    renderEffect = if (b > 0.5f) androidx.compose.ui.graphics.BlurEffect(b, b) else null
                    alpha = 1f - k
                }) {
                    model.expanded = emptySet(); NotificationStore.dismissAll(items.filter { it.clearable })
                }
            }
            // the list's first card: everything gathers behind it while the list is pushed out / pulled in
            val firstCardKey = listed.values.firstOrNull()?.firstOrNull()?.key
            var z = 0f
            listed.forEach { (key, list) ->
                val isOpen = key in model.expanded && list.size > 1
                val stackFirst = list.first().key
                if (isOpen) {
                    // while fanning: the top card stays where the collapsed stack was (it reaches its place below the
                    // header with the fan), the header fades in above it [recording 12-01, 9.8–10.2 s]
                    val fanning = model.fanKey == key
                    val headerShift = {
                        if (model.fanKey != key) 0f else {
                            val h = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "h:$key" }?.size ?: 0
                            (h + NcLayout.gap.value * density) * model.fan.value
                        }
                    }
                    item(key = "h:$key") {
                        StackHeader(if (key == io.github.janhurn9400.liquidy.data.NotificationOptions.SUMMARY_KEY) "Summary" else list.first().appLabel, Modifier.animateItem(placementSpec = null)
                            .tuck(listState, "h:$key", density, listBottom, peeksOf = ::peeksOf, drop = { model.listDrop.value * density })
                            .graphicsLayer { if (model.fanKey == key) alpha = 1f - model.fan.value }
                            .gather(listState, "h:$key", firstCardKey, density, { listGather() }),
                            onLess = { model.collapse(key) },
                            onClear = { model.expanded = model.expanded - key; NotificationStore.dismissAll(list) })
                    }
                    list.forEach { n ->
                        val zi = z; z -= 1f
                        // the stack's top card keeps its key collapsed / expanded, so it glides; the others fan out of it
                        val isTop = n.key == stackFirst
                        item(key = n.key) {
                            Box(Modifier.zIndex(zi)
                                .animateItem(placementSpec = null, fadeInSpec = null, fadeOutSpec = null)
                                .tuck(listState, n.key, density, listBottom, peeksOf = ::peeksOf, drop = { model.listDrop.value * density },
                                    shift = { if (isTop) headerShift() else 0f }, glide = { !(isTop && model.fanKey == key && model.fan.isRunning) })
                                .graphicsLayer { if (isTop) translationY = -headerShift() }
                                .gather(listState, n.key, firstCardKey, density, { listGather() })
                                .gather(listState, n.key, stackFirst, density, { if (model.fanKey == key) model.fan.value else 0f }, headerShift)) {
                                NcSwipe(wallpaper, "Clear", onClear = { NotificationStore.dismiss(n) }, onOptions = { options = listOf(n) }) {
                                    Card(model, n, iconFor, wallpaper, onTap = { openItem(context, model, n) })
                                }
                            }
                        }
                    }
                } else {
                    val zi = z; z -= 1f
                    item(key = stackFirst) {
                        Box(Modifier.zIndex(zi).animateItem(placementSpec = null, fadeInSpec = null)
                            .tuck(listState, stackFirst, density, listBottom, peeksOf = ::peeksOf, drop = { model.listDrop.value * density })
                            .gather(listState, stackFirst, firstCardKey, density, { listGather() })) {
                            // a collapsed stack swipes as a whole: Clear All removes the app's notifications
                            val behind = (list.size - 1).coerceAtMost(2)
                            NcSwipe(wallpaper, if (list.size > 1) "Clear All" else "Clear", onClear = { NotificationStore.dismissAll(list) },
                                onOptions = { options = list }, bottomInset = (NcLayout.peek.value * behind).dp) {
                                Stack(model, list, iconFor, wallpaper) {
                                    if (list.size > 1) model.expand(key) else openItem(context, model, list.first())
                                }
                            }
                        }
                    }
                }
            }
            // a short list still scrolls far enough to push a stretched clock down to its normal height (the original
            // does it with any number of notifications [recording 12-01 11:48, 4.5 s])
            if (pushRoomPx > 0f && !nothing) item(key = "room") {
                androidx.compose.foundation.layout.Spacer(Modifier.fillMaxWidth().layout { m, c ->
                    val info = listState.layoutInfo
                    val others = info.visibleItemsInfo.filter { it.key != "room" }
                    val h = if (others.size < info.totalItemsCount - 1) 0f else {
                        val content = others.sumOf { it.size } + NcLayout.gap.value * density * others.size
                        val avail = info.viewportSize.height - info.beforeContentPadding - info.afterContentPadding
                        (pushRoomPx - (content - avail)).coerceAtLeast(0f)
                    }
                    val p = m.measure(c.copy(minHeight = 0, maxHeight = h.roundToInt()))
                    layout(p.width, h.roundToInt()) { p.place(0, 0) }
                })
            }
        }
        // Display As Stack / Count: everything waits at the bottom until it is tapped
        if (piled(model) && items.isNotEmpty()) Box(Modifier.align(Alignment.BottomCenter).widthIn(max = maxW)
            .padding(bottom = (listBottom + NcLayout.gap.value).dp)) {
            if (io.github.janhurn9400.liquidy.data.NotificationOptions.displayAs == io.github.janhurn9400.liquidy.data.NotificationOptions.DisplayAs.Count) {
                androidx.compose.foundation.text.BasicText(if (items.size == 1) "1 Notification" else "${items.size} Notifications",
                    Modifier.clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { model.revealed = true }
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = NcLayout.title.value.sp, color = Color.White))
            } else NcSwipe(wallpaper, if (items.size > 1) "Clear All" else "Clear",
                onClear = { NotificationStore.dismissAll(items.filter { it.clearable }) }, onOptions = null,
                bottomInset = (NcLayout.peek.value * (items.size - 1).coerceAtMost(2)).dp) {
                Stack(model, items, iconFor, wallpaper) { model.revealed = true }
            }
        }
        options?.let { list -> OptionsMenu(list, wallpaper, onDismiss = { options = null }) }
    }
}

/** Display As Stack / Count, not yet tapped open. */
private fun piled(model: NotificationCenterModel) = !model.revealed && io.github.janhurn9400.liquidy.data.NotificationOptions.displayAs !=
    io.github.janhurn9400.liquidy.data.NotificationOptions.DisplayAs.List

/** A Live Activity / Now Playing on the lock screen: the island's expanded contents on notification glass; tap = its app. */
@Composable
private fun LiveCard(model: NotificationCenterModel, a: LiveActivities.Activity) {
    val context = LocalContext.current
    val now by androidx.compose.runtime.rememberUpdatedState(a)
    CardGlass(Modifier.fillMaxWidth().padding(horizontal = NcLayout.side.value.dp).pointerInput(a.key) {
        detectTapGestures { LockScreen.unlockThen { if (LiveActivities.open(context, now)) model.hide(unlock = false) } }
    }, white = cardLook().white) {
        // apps' Live Activities stand on a dark card, Now Playing on plain glass
        if (a.kind != LiveActivities.Kind.Music) Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = NcLayout.liveDark.value),
            io.github.janhurn9400.liquidy.glass.glassRect(NcLayout.cardCorner.value.dp)))
        io.github.janhurn9400.liquidy.ui.island.ActivityCard(a, Modifier.padding(NcLayout.padH.value.dp))
    }
}

private fun openItem(context: android.content.Context, model: NotificationCenterModel, n: NotificationStore.Item) {
    LockScreen.unlockThen { if (NotificationStore.open(context, n)) model.hide(unlock = false) }
}

/**
 * Moves an item of the list behind the card [toKey] by [amount] (0 = in place, 1 = gathered): its bottom sits one peek
 * below that card's bottom (two at most, the rest hidden), narrower like a stack's peeking cards, and only the part below
 * the card above shows (glass is translucent). Reads the list's layout per frame (graphicsLayer, no recomposition).
 */
private fun Modifier.gather(state: androidx.compose.foundation.lazy.LazyListState, key: String, toKey: String?, density: Float,
                            amount: () -> Float,
                            /** px the [toKey] card is drawn above its laid-out place (the expanding stack's top card) */
                            toShift: () -> Float = { 0f }): Modifier = graphicsLayer {
    val a = amount()
    if (a <= 0f || toKey == null || toKey == key) return@graphicsLayer
    val info = state.layoutInfo.visibleItemsInfo
    val me = info.firstOrNull { it.key == key } ?: return@graphicsLayer
    val first = info.firstOrNull { it.key == toKey } ?: return@graphicsLayer
    if (me.index < first.index) return@graphicsLayer
    val rank = me.index - first.index
    val peeks = rank.coerceAtMost(2)
    val peekPx = NcLayout.peek.value * density * peeks
    val firstTop = first.offset - toShift()
    val target = (firstTop + first.size + peekPx) - (me.offset + me.size)
    translationY = target * a
    scaleX = 1f - a * (2f * NcLayout.peekInset.value * density * peeks / size.width.coerceAtLeast(1f))
    alpha = if (rank > 2) 1f - a else 1f
    // what lies under the card above stays hidden (it would shine through the glass)
    val overlap = ((firstTop + first.size) - (me.offset + translationY)).coerceIn(0f, size.height)
    if (overlap > 0.5f) { clip = true; shape = PeekShape(size.height - overlap, NcLayout.cardCorner.value * density) }
}

/**
 * Notification glass: clear Liquid Glass (refracting edge, light rim, a little blur) with white text — the original's
 * look in light and dark mode; light mode only lightens it more [MEASURED user's screenshot / recording 12-01].
 */
internal class CardLook(val tint: Float, val white: Float, val ink: Color, val peekDarker: Float)

@Composable
internal fun cardLook(): CardLook = if (androidx.compose.foundation.isSystemInDarkTheme())
    CardLook(0f, NcLayout.whiteTint.value, Color.White, PEEK_DARKER)
    else CardLook(0f, NcLayout.lightWhite.value, Color.White, PEEK_DARKER)

/** true while the sheet is being pulled / hasn't covered yet: what lies behind is the home or an app, not the wallpaper. */
internal val LocalCardsOverLive = androidx.compose.runtime.compositionLocalOf { false }

/**
 * One notification-glass surface: refracts the Notification Center's own wallpaper (WallpaperGlass via LiquidGlass) once
 * the sheet has covered; while it is pulled, clear glass (tint + light rim) over what really lies behind — sampling the
 * wallpaper there showed its colours instead of the home / app behind (user 12-01).
 */
@Composable
internal fun CardGlass(modifier: Modifier, white: Float,
                       shape: com.kyant.shapes.RoundedRectangularShape = io.github.janhurn9400.liquidy.glass.glassRect(NcLayout.cardCorner.value.dp),
                       content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {}) {
    if (LocalCardsOverLive.current) {
        androidx.compose.runtime.CompositionLocalProvider(io.github.janhurn9400.liquidy.glass.LocalGlassBackdrop provides null,
            io.github.janhurn9400.liquidy.ui.home.LocalWallpaper provides null) {
            io.github.janhurn9400.liquidy.glass.LiquidGlass(shape, modifier.background(Color.White.copy(alpha = white), shape),
                content = content)
        }
    } else io.github.janhurn9400.liquidy.glass.LiquidGlass(shape, modifier,
        blur = NcLayout.blur.value.dp, whiteTint = white, blackTint = 0f, onWallpaper = true, content = content)
}

/**
 * The list's lower edge (above the widgets / buttons) is no hard cut: cards reaching it pile up there like a stack
 * [user's iPhone recording 12-01 #2, 21.35–21.8 s, 60 fps]: a card passing the edge slides up under the one above and
 * stays as a narrower card peeking out below it; the next one becomes the next, narrower peek, and only past the third
 * it fades away — continuously, nothing pops in or out. [bottomPt] = room kept free below the list.
 */
private fun Modifier.tuck(state: androidx.compose.foundation.lazy.LazyListState, key: String, density: Float, bottomPt: Float,
                          /** cards peeking out under an item (a collapsed stack: 1–2) */ peeksOf: (Any) -> Int = { 0 },
                          /** px the whole list is pushed down (it moves; the edge stays) */ drop: () -> Float = { 0f },
                          /** px this item is drawn ABOVE its laid-out place (an expanding stack's top card) */ shift: () -> Float = { 0f },
                          /** false: this item's jumps are drawn by someone else (the fanning stack's top card) */ glide: () -> Boolean = { true }): Modifier = composed {
    // ONE mover for the list's cards (animateItem's own glide is off): when this item's laid-out place jumps — a stack
    // opens / closes, a card is cleared above it — it stays where it was drawn and springs to the new place on the
    // list's spring (M-NC-STACK, measured on both opening and closing). Scrolling is not a jump: the first visible item
    // moves with the finger, and whatever all items move together is taken out. The edge pile below sees exactly this
    // drawn place, so cards glide into / out of it instead of jumping (two movers used to fight: cards flashed, came up
    // late or from below). Runs outside drawing (no feedback loop).
    val lag = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(state, key) {
        var last: Int? = null
        var anchor: Any? = null
        var anchorOff = 0
        androidx.compose.runtime.snapshotFlow {
            val v = state.layoutInfo.visibleItemsInfo
            Triple(v.firstOrNull { it.key == key }?.offset, v.firstOrNull()?.key, v.firstOrNull()?.offset ?: 0)
        }.collect { (off, ak, ao) ->
            val prev = last; val pAnchor = anchor; val pAnchorOff = anchorOff
            last = off; anchor = ak; anchorOff = ao
            if (off == null || prev == null || ak == null || ak != pAnchor || !glide()) return@collect
            val own = (off - prev) - (ao - pAnchorOff)   // minus what the whole list scrolled
            if (own == 0) return@collect
            launch { lag.snapTo(lag.value - own); lag.animateTo(0f, Motion.ncStack.spec()) }
        }
    }
    graphicsLayer {
        val info = state.layoutInfo
        val items = info.visibleItemsInfo
        val me = items.firstOrNull { it.key == key } ?: return@graphicsLayer
        // item offsets count from below the top content padding (viewportStartOffset = −that padding)
        val limit = info.viewportSize.height + info.viewportStartOffset - bottomPt * density - drop()
        val peekPx = NcLayout.peek.value * density
        val gapPx = NcLayout.gap.value * density
        // one fixed scale for every card (its own height made a short card after a tall one jump between peek levels):
        // depth = how far its bottom is past the edge, in steps of EDGE_STEP. Bottoms only grow down the list, so the
        // peeks keep their order; a card has faded out (EDGE_GONE) before the list drops it at its padding's end.
        val step = EDGE_STEP * density
        /** how many peek steps past the edge an item is (0 = not past it), continuous */
        fun depth(it: androidx.compose.foundation.lazy.LazyListItemInfo): Float =
            ((it.offset + it.size - limit) / step).coerceAtLeast(0f)
        /** where an item's bottom is drawn */
        fun shownBottom(it: androidx.compose.foundation.lazy.LazyListItemInfo): Float {
            val d = depth(it)
            return if (d <= 0f) (it.offset + it.size).toFloat() else limit + peekPx * minOf(d, EDGE_PEEKS)
        }
        val sh = shift()
        val d = ((me.offset + lag.value - sh + me.size - limit) / step).coerceAtLeast(0f)
        if (d <= 0f) { translationY = lag.value; return@graphicsLayer }
        val bottom = limit + peekPx * minOf(d, EDGE_PEEKS)
        // relative to its laid-out place (the header layer takes sh off)
        translationY = bottom - (me.offset - sh + me.size)
        val sidePx = NcLayout.side.value * density
        val inset = NcLayout.peekInset.value * density * minOf(d, EDGE_PEEKS)
        scaleX = 1f - 2f * inset / (size.width - 2f * sidePx).coerceAtLeast(1f)
        alpha = ((EDGE_GONE - d) / (EDGE_GONE - EDGE_PEEKS)).coerceIn(0f, 1f)
        // only what shows below the card drawn above it (glass is translucent)
        val prev = items.lastOrNull { it.index < me.index }
            ?.takeIf { it.key != "section" && (it.key as? String)?.startsWith("h:") != true }
        val above = prev?.let {
            val pb = shownBottom(it) - (bottom - me.size)          // its drawn bottom, in my local coordinates
            val b = if (depth(it) > 0f) 0 else peeksOf(it.key)
            val pInset = NcLayout.peekInset.value * density
            val cardBottom = pb - peekPx * b
            (0..b).map { i -> androidx.compose.ui.geometry.Rect(sidePx + pInset * i, cardBottom + peekPx * i - it.size, size.width - sidePx - pInset * i, cardBottom + peekPx * i) }
        }
        // never above the card it hides under (a tall card pushed up reached over the header)
        val fromTop = above?.minOfOrNull { it.top }?.coerceAtLeast(0f) ?: (bottom - me.size - (bottom - me.size))
        clip = true; shape = BandShape(above, size.height, NcLayout.cardCorner.value * density, sidePx, fromTop)
    }
}

/**
 * The card's rounded shape (inset by [side] like the glass) down to [bottom] (px, local), minus the rounded outline
 * of the card above ([above], local) that covers it.
 */
private class BandShape(private val above: List<androidx.compose.ui.geometry.Rect>?, private val bottom: Float, private val corner: Float,
                        private val side: Float, private val top: Float = 0f) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection,
                               density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.Outline {
        val r = androidx.compose.ui.geometry.CornerRadius(corner)
        // the whole item (swipe buttons run beside the card) down to the edge
        var p = androidx.compose.ui.graphics.Path().apply { addRect(androidx.compose.ui.geometry.Rect(-size.width, top, size.width * 2, bottom)) }
        if (bottom < size.height) p = androidx.compose.ui.graphics.Path.combine(androidx.compose.ui.graphics.PathOperation.Intersect, p,
            androidx.compose.ui.graphics.Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(-size.width, 0f, size.width * 2, bottom, r)) })
        above?.forEach { a -> p = androidx.compose.ui.graphics.Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, p,
            androidx.compose.ui.graphics.Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(a, r)) }) }
        return androidx.compose.ui.graphics.Outline.Generic(p)
    }
}

/** Behind the list headers' round buttons: the same glass as the cards. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.ChipGlass() =
    CardGlass(Modifier.matchParentSize(), HEADER_FILL, io.github.janhurn9400.liquidy.glass.glassCapsule())

/** × that turns into a "Clear" capsule on the first tap and clears on the second (the original's list headers). */
@Composable
private fun ClearButton(onClear: () -> Unit) {
    var armed by remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(armed) { if (armed) { kotlinx.coroutines.delay(CLEAR_ARM_MS); armed = false } }
    val h = NcLayout.headerButton.value.dp
    Box(Modifier.height(h).widthIn(min = h).clip(CircleShape)
        .animateContentSize(Motion.ncStack.spec<androidx.compose.ui.unit.IntSize>())
        .pointerInput(Unit) { detectTapGestures { if (armed) { armed = false; onClear() } else armed = true } },
        contentAlignment = Alignment.Center) {
        ChipGlass()
        if (armed) androidx.compose.foundation.text.BasicText("Clear", Modifier.padding(horizontal = 16.dp),
            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 15.sp, color = Color.White))
        else Canvas(Modifier.size(h)) {
            val c = center; val r = size.minDimension * 0.15f; val w = 2.2f * density
            drawLine(Color.White, Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r), w, StrokeCap.Round)
            drawLine(Color.White, Offset(c.x + r, c.y - r), Offset(c.x - r, c.y + r), w, StrokeCap.Round)
        }
    }
}

/** "Notification Center" above the list [MEASURED recording 12-01: 23 pt, text at 25 pt, × 33 pt flush with the cards]. */
@Composable
private fun SectionHeader(modifier: Modifier, onClear: () -> Unit) {
    Row(modifier.fillMaxWidth().padding(start = (NcLayout.side.value + NcLayout.headerInset.value).dp, end = NcLayout.side.value.dp,
        bottom = (NcLayout.sectionGap.value - NcLayout.gap.value).coerceAtLeast(0f).dp),
        verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.text.BasicText("Notification Center", Modifier.weight(1f),
            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = NcLayout.sectionTitle.value.sp, color = Color.White),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        ClearButton(onClear)
    }
}

/** An expanded app: its name, "Show less" with a chevron and × [MEASURED recording 12-01, 10.5 s]. */
@Composable
private fun StackHeader(app: String, modifier: Modifier, onLess: () -> Unit, onClear: () -> Unit) {
    val h = NcLayout.headerButton.value.dp
    Row(modifier.fillMaxWidth().padding(start = (NcLayout.side.value + NcLayout.headerInset.value).dp, end = NcLayout.side.value.dp,
        top = (NcLayout.groupGap.value - NcLayout.gap.value).coerceAtLeast(0f).dp),
        verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.text.BasicText(app, Modifier.weight(1f),
            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = NcLayout.header.value.sp, color = Color.White),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.height(h).clip(CircleShape).pointerInput(Unit) { detectTapGestures { onLess() } }) {
        ChipGlass()
        Row(Modifier.height(h).padding(start = 12.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(14.dp, 9.dp)) {   // chevron down
                val w = 2.2f * density
                drawLine(Color.White, Offset(w, w), Offset(size.width / 2, size.height - w), w, StrokeCap.Round)
                drawLine(Color.White, Offset(size.width / 2, size.height - w), Offset(size.width - w, w), w, StrokeCap.Round)
            }
            Spacer(Modifier.width(10.dp))
            androidx.compose.foundation.text.BasicText("Show less",   // [MEASURED] text 91 px wide at 3 px/pt
                style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = SHOW_LESS_SP.sp, color = Color.White))
        }
        }
        Spacer(Modifier.width(9.dp))
        ClearButton(onClear)
    }
}

/**
 * Options from the swipe [ESTIMATED: the original's menu — mute for an hour / for today, settings]. Mute snoozes the
 * app's notifications with Android, also the ones still to come (MutedApps; they come back afterwards); View Settings opens the app's notification settings.
 */
@Composable
private fun OptionsMenu(list: List<NotificationStore.Item>, wallpaper: ImageBitmap, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val look = cardLook()
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = OPTIONS_DIM)).pointerInput(Unit) { detectTapGestures { onDismiss() } },
        contentAlignment = Alignment.Center) {
        CardGlass(Modifier.width(OPTIONS_W.dp), white = look.white) {
            Column {
                androidx.compose.foundation.text.BasicText(list.first().appLabel, Modifier.padding(start = 18.dp, top = 14.dp, bottom = 6.dp),
                    style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = look.ink.copy(alpha = TIME_ALPHA)))
                @Composable fun Entry(label: String, act: () -> Unit) {
                    androidx.compose.foundation.text.BasicText(label, Modifier.fillMaxWidth()
                        .pointerInput(label) { detectTapGestures { act(); onDismiss() } }.padding(horizontal = 18.dp, vertical = 12.dp),
                        style = TextStyle(fontFamily = Inter, fontSize = 16.sp, color = look.ink))
                }
                Entry("Mute for 1 Hour") { NotificationStore.mute(context, list, HOUR_MS) }
                Entry("Mute for Today") {
                    val end = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_YEAR, 1); set(java.util.Calendar.HOUR_OF_DAY, 0)
                        set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0) }.timeInMillis
                    NotificationStore.mute(context, list, end - System.currentTimeMillis())
                }
                Entry("View Settings") { LockScreen.unlockThen { NotificationStore.openSettings(context, list.first()) } }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

/**
 * Collapsed stack: the newest card on top, up to two narrower cards peeking out below (T-NC-CARD.peek). Right after
 * Show less ([NotificationCenterModel.foldKey]) it also draws the other cards folding from their expanded places (one
 * below the other) back behind the top card while the list below already glides up.
 */
@Composable
private fun Stack(model: NotificationCenterModel, list: List<NotificationStore.Item>, iconFor: (String, UserHandle) -> ImageBitmap?,
                  wallpaper: ImageBitmap, onTap: () -> Unit) {
    val behind = (list.size - 1).coerceAtMost(2)
    val look = cardLook()
    val folding = model.foldKey != null && model.foldKey == list.first().stackKey && list.size > 1
    androidx.compose.ui.layout.Layout(content = {
        // folding cards (deepest first so the upper ones lie on top)
        if (folding) for (i in (list.size - 1) downTo 1) Box(Modifier.zIndex(-i.toFloat())) {
            Card(model, list[i], iconFor, wallpaper, onTap = {})
        }
        for (i in behind downTo 1) {
            CardGlass(Modifier
                    .padding(horizontal = (NcLayout.side.value + NcLayout.peekInset.value * i).dp)
                    .graphicsLayer {
                        // the static peeks take over once the folding cards have arrived
                        if (folding) alpha = ((model.fold.value - PEEK_TAKEOVER) / (1f - PEEK_TAKEOVER)).coerceIn(0f, 1f)
                        clip = true; shape = PeekShape(NcLayout.peek.value * i * density, NcLayout.cardCorner.value * density)
                    },
                white = look.white)
        }
        Card(model, list.first(), iconFor, wallpaper, onTap = onTap, stackCount = list.size)
    }) { ms, c ->
        val nFold = if (folding) list.size - 1 else 0
        val top = ms.last().measure(c)
        val peekPx = NcLayout.peek.value * density
        val gapPx = NcLayout.gap.value * density
        val h = top.height + (peekPx * behind).roundToInt()
        val folds = ms.take(nFold).map { it.measure(c.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)) }
        val peeks = ms.drop(nFold).dropLast(1).map { it.measure(androidx.compose.ui.unit.Constraints.fixed(c.maxWidth, top.height)) }
        layout(c.maxWidth, h) {
            // expanded place of card i (1…): below the previous ones; folded place: its bottom at the top card's + its peek
            if (nFold > 0) {
                val f = model.fold.value
                val heights = (1 until list.size).map { idx -> folds[list.size - 1 - idx].height }
                var y = top.height + gapPx
                heights.forEachIndexed { k, hk ->
                    val rank = k + 1
                    val from = y
                    val to = top.height + peekPx * minOf(rank, 2) - hk
                    val p = folds[list.size - 1 - rank]
                    p.placeWithLayer(0, 0) {
                        translationY = from + (to - from) * f
                        val a = if (rank > 2) 1f - f else 1f
                        alpha = a
                        // hide what lies under the card above (glass is translucent): only below its drawn bottom shows
                        val aboveBottom = if (rank == 1) top.height.toFloat() else {
                            // the card above (rank-1) is drawn at its own interpolated place
                            var yy = top.height + gapPx; var prevTop = 0f; var prevH = 0
                            for (q in 0 until rank - 1) { val hq = heights[q]; val fr = yy; val tq = top.height + peekPx * minOf(q + 1, 2) - hq
                                prevTop = fr + (tq - fr) * f; prevH = hq; yy += hq + gapPx }
                            prevTop + prevH
                        }
                        val overlap = (aboveBottom - translationY).coerceIn(0f, size.height)
                        if (overlap > 0.5f) { clip = true; shape = PeekShape(size.height - overlap, NcLayout.cardCorner.value * density) }
                    }
                    y += hk + gapPx
                }
            }
            peeks.forEachIndexed { idx, p -> val i = behind - idx; p.place(0, (peekPx * i).roundToInt()) }
            top.place(0, 0)
        }
    }
}

/** The part of a card behind the stack's top card that shows: its bottom [visible] px, with the rounded bottom corners. */
private class PeekShape(private val visible: Float, private val corner: Float) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection,
                               density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.Outline {
        val r = androidx.compose.ui.geometry.CornerRadius(corner)
        val z = androidx.compose.ui.geometry.CornerRadius.Zero
        return androidx.compose.ui.graphics.Outline.Rounded(androidx.compose.ui.geometry.RoundRect(
            left = 0f, top = (size.height - visible).coerceAtLeast(0f), right = size.width, bottom = size.height,
            topLeftCornerRadius = z, topRightCornerRadius = z, bottomRightCornerRadius = r, bottomLeftCornerRadius = r))
    }
}

@Composable
private fun Card(model: NotificationCenterModel, n: NotificationStore.Item, iconFor: (String, UserHandle) -> ImageBitmap?,
                 wallpaper: ImageBitmap, onTap: () -> Unit, stackCount: Int = 1) {
    val context = LocalContext.current
    val showActions = model.actionsKey == n.key
    val replying = model.replyKey == n.key
    val look = cardLook()
    val white = look.ink
    val titleStyle = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = NcLayout.title.value.sp, color = white)
    val bodyStyle = TextStyle(fontFamily = Inter, fontSize = NcLayout.body.value.sp, color = white.copy(alpha = BODY_ALPHA))
    val timeStyle = TextStyle(fontFamily = Inter, fontSize = NcLayout.time.value.sp, color = white.copy(alpha = TIME_ALPHA))
    CardGlass(Modifier.fillMaxWidth().padding(horizontal = NcLayout.side.value.dp)
            .pointerInput(n.key) {
                detectTapGestures(
                    onTap = { if (model.actionsKey != null) { model.actionsKey = null; model.replyKey = null } else onTap() },
                    // no actions or replies on a locked screen
                    onLongPress = { if (!LockScreen.restricted) model.actionsKey = if (showActions) null else n.key; model.replyKey = null },
                )
            }, white = look.white) {
        Column(Modifier.padding(horizontal = NcLayout.padH.value.dp, vertical = NcLayout.padV.value.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // own (debug test) notifications carry their made-up app's icon
                val icon = (if (n.pkg == context.packageName || n.pkg == NotificationStore.TESTER_PKG) n.appIcon else null)
                    ?: iconFor(n.pkg, n.user) ?: n.appIcon
                val iconDp = NcLayout.icon.value.dp
                Box(Modifier.size(iconDp)) {
                    // conversations: the sender's photo with the app icon as a small badge (like the original)
                    val avatar = if (n.messages.isNotEmpty()) n.largeIcon else null
                    if (avatar != null) {
                        Image(avatar, null, Modifier.size(iconDp).clip(CircleShape), contentScale = ContentScale.Crop)
                        if (icon != null) Image(icon, null, Modifier.size(iconDp * BADGE_SHARE).align(Alignment.BottomEnd)
                            .offset(x = 3.dp, y = 3.dp).clip(RoundedCornerShape(iconDp * BADGE_SHARE * ICON_CORNER)))
                    } else if (icon != null) {
                        Image(icon, null, Modifier.size(iconDp).clip(RoundedCornerShape(iconDp * ICON_CORNER)))
                    }
                    // collapsed stack: how many, as a white badge on the icon's top-right corner [recording 12-01, 0.3 s]
                    if (stackCount > 1) {
                        val b = NcLayout.countBadge.value.dp; val inset = NcLayout.countInset.value.dp
                        Box(Modifier.align(Alignment.TopEnd).offset(x = b / 2 - inset, y = -(b / 2 - inset)).size(b)
                            .clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                            androidx.compose.foundation.text.BasicText("$stackCount", style = TextStyle(fontFamily = Inter,
                                fontWeight = FontWeight.SemiBold, fontSize = (NcLayout.countBadge.value * COUNT_TEXT).sp, color = COUNT_INK))
                        }
                    }
                }
                Spacer(Modifier.width(NcLayout.iconGap.value.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val title = n.title?.toString()?.takeIf { it.isNotBlank() } ?: n.appLabel
                        androidx.compose.foundation.text.BasicText(title, Modifier.weight(1f), style = titleStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.width(6.dp))
                        // a closed summary stack says what it is
                        val summary = stackCount > 1 && n.stackKey == io.github.janhurn9400.liquidy.data.NotificationOptions.SUMMARY_KEY
                        androidx.compose.foundation.text.BasicText((if (summary) "Summary · " else "") + timeLabel(n.time), style = timeStyle, maxLines = 1)
                    }
                    val lines = if (n.messages.isNotEmpty()) {
                        val shown = if (showActions) n.messages else n.messages.takeLast(1)
                        shown.joinToString("\n") { m -> if (m.sender != null && shown.size > 1) "${m.sender}: ${m.text}" else m.text.toString() }
                    } else n.text?.toString().orEmpty()
                    // the thumbnail sits on the right below the time, beside the text [recording 12-01: 31 pt]
                    Row(verticalAlignment = Alignment.Top) {
                        if (lines.isNotBlank()) androidx.compose.foundation.text.BasicText(lines, Modifier.weight(1f), style = bodyStyle,
                            maxLines = if (showActions) Int.MAX_VALUE else NcLayout.maxLines, overflow = TextOverflow.Ellipsis)
                        else Spacer(Modifier.weight(1f))
                        // a picture shows as this thumbnail in the list; big only when long-pressed (like the original)
                        val thumb = if (n.picture != null) (if (showActions) null else n.picture)
                            else if (n.messages.isEmpty()) n.largeIcon else null
                        if (thumb != null) {
                            Spacer(Modifier.width(10.dp))
                            Image(thumb, null, Modifier.padding(top = 3.dp).size(NcLayout.thumb.value.dp).clip(RoundedCornerShape(THUMB_CORNER.dp)),
                                contentScale = ContentScale.Crop)
                        }
                    }
                }
            }
            n.picture?.takeIf { showActions }?.let { pic ->
                Image(pic, null, Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(max = 320.dp)
                    .clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
            }
            AnimatedVisibility(showActions && n.actions.isNotEmpty(), enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Column(Modifier.padding(top = 10.dp)) {
                    if (replying) {
                        n.replyAction?.let { a -> ReplyField(a.title.toString()) { text ->
                            if (NotificationStore.reply(context, a, text)) { model.replyKey = null; model.actionsKey = null }
                        } }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            n.actions.take(3).forEach { a ->
                                Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = PILL_FILL))
                                    .pointerInput(a) {
                                        detectTapGestures {
                                            if (a.remoteInput != null) model.replyKey = n.key
                                            else if (NotificationStore.perform(context, a)) model.actionsKey = null
                                        }
                                    }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                    androidx.compose.foundation.text.BasicText(a.title.toString(), style = titleStyle.copy(fontSize = 14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReplyField(hint: String, onSend: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focus.requestFocus(); keyboard?.show() }
    fun send() { val t = text.trim(); if (t.isNotEmpty()) { keyboard?.hide(); onSend(t); text = "" } }
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(Color.White.copy(alpha = PILL_FILL)).padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).padding(vertical = 9.dp)) {
            if (text.isEmpty()) androidx.compose.foundation.text.BasicText(hint,
                style = TextStyle(fontFamily = Inter, fontSize = 15.sp, color = Color.White.copy(alpha = TIME_ALPHA)))
            BasicTextField(text, { text = it }, Modifier.fillMaxWidth().focusRequester(focus),
                textStyle = TextStyle(fontFamily = Inter, fontSize = 15.sp, color = Color.White),
                cursorBrush = SolidColor(Color.White), singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }))
        }
        // send: round arrow button (filled once there is text)
        Box(Modifier.size(30.dp).clip(CircleShape).background(if (text.isBlank()) Color.White.copy(alpha = PILL_FILL) else SEND_BLUE)
            .pointerInput(Unit) { detectTapGestures { send() } }) {
            Canvas(Modifier.fillMaxSize()) {
                val c = center; val s = size.minDimension; val w = 2.2f * density
                drawLine(Color.White, Offset(c.x, c.y + s * 0.22f), Offset(c.x, c.y - s * 0.22f), w, StrokeCap.Round)
                drawLine(Color.White, Offset(c.x - s * 0.18f, c.y - s * 0.04f), Offset(c.x, c.y - s * 0.22f), w, StrokeCap.Round)
                drawLine(Color.White, Offset(c.x + s * 0.18f, c.y - s * 0.04f), Offset(c.x, c.y - s * 0.22f), w, StrokeCap.Round)
            }
        }
    }
}

/** The two controls at the bottom (default flashlight + camera, LockStyle.left / right; T-NC.button / buttonX / buttonY):
 *  glass circles that grow while held (T-NC.buttonPress); holding runs them, like the original. In the edit view a tap
 *  picks another control and the − badge removes it. */
@Composable
private fun BottomButtons(model: NotificationCenterModel, density: Float) {
    val context = LocalContext.current
    val style = io.github.janhurn9400.liquidy.data.LockStyle
    Box(Modifier.fillMaxSize()) {
        val d = NcLayout.button.value.dp
        val x = (NcLayout.buttonX.value - NcLayout.button.value / 2).dp
        val y = (NcLayout.buttonY.value - NcLayout.button.value / 2).dp
        listOf("left" to style.left, "right" to style.right).forEach { (side, id) ->
            val c = LockControls.byId(context, id) ?: return@forEach
            val align = if (side == "left") Alignment.BottomStart else Alignment.BottomEnd
            val pad = if (side == "left") Modifier.padding(start = x, bottom = y) else Modifier.padding(end = x, bottom = y)
            if (id == "none" && !model.editing) return@forEach
            Box(Modifier.align(align).then(pad).size(d)) {
                LockButton(Modifier.fillMaxSize(), on = c.isOn(), editing = model.editing,
                    onEditTap = { model.sheet = side },
                    onHold = {
                        // locked: the flashlight works, the camera opens as the secure camera, the rest asks to unlock
                        if (LockScreen.restricted && id == "camera") LockControls.secureCamera(context)
                        else if (id == "torch") c.run(context)
                        else LockScreen.unlockThen { if (c.run(context)) model.hide(unlock = false) }
                    }) { tint ->
                    with(LockControls) { drawControlGlyph(c, tint, NcLayout.glyph.value * density) }
                }
                if (model.editing && id != "none") MinusBadge(Modifier.align(Alignment.TopStart).offset((-6).dp, (-6).dp)) {
                    if (side == "left") style.left = "none" else style.right = "none"
                }
            }
        }
    }
}

@Composable
private fun LockButton(modifier: Modifier, on: Boolean, editing: Boolean = false, onEditTap: () -> Unit = {}, onHold: () -> Unit,
                       glyph: androidx.compose.ui.graphics.drawscope.DrawScope.(Color) -> Unit) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val view = androidx.compose.ui.platform.LocalView.current
    val press = remember { Animatable(0f) }
    // Liquid Glass under the finger like the Control Center toggles: held it grows and shimmers, moved it stretches
    // along the pull and springs back (GlassPull, M-GLASS-PULL); a long press switches / opens
    val pull = remember { io.github.janhurn9400.liquidy.glass.GlassPull(scope) }
    Box(modifier
        .graphicsLayer {
            val k = 1f + (NcLayout.buttonPress.value - 1f) * press.value
            scaleX = k; scaleY = k
        }
        .glassPull(CircleShape) { pull }
        .pointerInput(editing) {
            if (editing) { detectTapGestures { onEditTap() }; return@pointerInput }
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                pull.press(down.position)
                scope.launch { press.animateTo(1f, Motion.ncButton.spec()) }
                var fired = false
                val long = scope.launch {
                    delay(viewConfiguration.longPressTimeoutMillis)
                    fired = true
                    io.github.janhurn9400.liquidy.data.Haptics.tick(view); onHold()
                }
                while (true) {
                    val ev = awaitPointerEvent()
                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                    val d = c.position - down.position
                    if (d.getDistance() > viewConfiguration.touchSlop && !fired) long.cancel()
                    pull.drag(d); c.consume()
                    if (!c.pressed) break
                }
                long.cancel()
                pull.release()
                scope.launch { press.animateTo(0f, Motion.ncButtonRelease.spec()) }
            }
        }
        .drawBehind { if (on) drawCircle(Color.White, size.minDimension / 2) }) {
        // off: the same glass as the cards, brighter under the finger
        if (!on) CardGlass(Modifier.matchParentSize(), BUTTON_FILL, io.github.janhurn9400.liquidy.glass.glassCapsule())
        if (!on) Canvas(Modifier.matchParentSize()) { drawCircle(Color.White.copy(alpha = BUTTON_PRESS_FILL * press.value), size.minDimension / 2) }
        Canvas(Modifier.fillMaxSize().glassPullContent { pull }.graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }) {
            glyph(if (on) Color.Black else Color.White)
        }
    }
}

private fun timeLabel(t: Long): String {
    val d = System.currentTimeMillis() - t
    return when {
        d < DateUtils.MINUTE_IN_MILLIS -> "now"
        d < DateUtils.DAY_IN_MILLIS -> DateUtils.getRelativeTimeSpanString(t, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE).toString()
        else -> java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT).format(Date(t))
    }
}

// drawing constants (look, not layout) [ESTIMATED]
private const val GALLERY_FLICK = 0.35f     // pages/s: faster than this turns a page [ESTIMATED]
private const val TINT_W = 16                // px: small wallpaper copies are enough for the rim colour
private const val TINT_H = 32
private const val GALLERY_TURN = 0.25f      // pages dragged that turn a page without a flick [ESTIMATED]
private const val ADD_NEW_DIM = 0.85f       // the gallery fades towards black behind the growing sheet [MEASURED visually 37.81–37.96 s]
internal const val GLASS_BLUR_PT = 14f      // height-field blur ≈ half the digit stroke = the refraction zone
private const val BAR_HIDE_FROM = 0.97f    // progress from which our sheet bar fades into Android's gesture bar
private const val CLOCK_MEASURE_SP = 200f
internal const val CLOCK_MAX_W = 600f         // pt: keep the clock from getting absurdly wide on unfolded screens
internal const val CAP_HEIGHT = 0.727f        // Inter: cap (and digit) height in em
internal const val DATE_ALPHA = 0.92f
private const val BODY_ALPHA = 0.92f
private const val TIME_ALPHA = 0.6f
private const val PILL_FILL = 0.18f
private const val HEADER_FILL = 0.1f    // × / Show less: lighter glass than around it [MEASURED] +20…25 levels (screenshot + recording 12-01)
private const val SHOW_LESS_SP = 13f
private const val EDGE_STEP = 78f        // pt per peek step at the edge (a card + gap, recording 12-01 #2)
private const val PEEK_TAKEOVER = 0.85f // fold progress from which the static peeks fade in under the folding cards
private const val EDGE_GONE = 2.6f       // steps past the edge where a card has faded out completely
private const val EDGE_PEEKS = 2f        // cards piled up as peeks at the list's lower edge [recording 12-01 #2, 21.6 s]
private const val LIST_IN_SCALE = 0.88f  // [MEASURED] card 156 vs 178 px wide at 18.53 s, recording 12-01 #2
private const val FAN_SETTLE_MS = 50L   // the collapsed stack takes the top card's place before glides return
private const val HEADER_FADE_DEPTH = 0.5f // edge steps of the first card until the header is gone
private const val HEADER_BLUR = 8f      // dp
private const val CLEAR_ARM_MS = 3000L  // "Clear" turns back into × when not confirmed
private const val OPTIONS_DIM = 0.35f
private const val OPTIONS_W = 260f
private const val HOUR_MS = 60L * 60 * 1000
private const val THUMB_CORNER = 7f
private const val COUNT_TEXT = 0.72f    // count digits relative to the badge
private val COUNT_INK = Color(0xFF3A3A3C)
private const val PEEK_DARKER = 0.08f
private const val BUTTON_FILL = 0.12f
private const val BUTTON_PRESS_FILL = 0.18f
private const val BADGE_SHARE = 0.42f
private const val ICON_CORNER = 0.225f
private val SEND_BLUE = Color(0xFF0A84FF)

/** Debug-only switches for comparing against the reference video. */
object NcDebug { var stripes by mutableStateOf(false) }

/** The display's bottom-left corner radius in px as the device reports it (Android 12+), else T-NC.corner. */
internal fun sheetCornerPx(view: android.view.View, density: Float): Float {
    val reported = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S)
        (view.rootWindowInsets?.getRoundedCorner(android.view.RoundedCorner.POSITION_BOTTOM_LEFT)
            ?: view.display?.getRoundedCorner(android.view.RoundedCorner.POSITION_BOTTOM_LEFT))?.radius ?: 0
    else 0
    return if (reported > 0) reported.toFloat() else NcLayout.corner.value * density
}

/**
 * Gallery card scale: the original leaves ≈ 130 pt above and below the card (127–741 pt on 874) for the title, dots and
 * Customise; T-NC.galleryScale (0.71) only on screens tall enough — on the short unfolded screen a fixed 0.71 left no
 * room between card, dots and Customise.
 */
internal fun galleryScaleFor(sheetHeightPt: Float): Float =
    minOf(NcLayout.galleryScale.value, (sheetHeightPt - 2 * NcLayout.galleryMargin.value) / sheetHeightPt).coerceAtLeast(0.3f)

private const val SHRINK_STEP_PT = 1f // glass clock mask rebuilt per this much squeeze

private const val HOME_OUT_EXP = 1.8 // the home's zoom accelerates: scale − 1 ∝ t^1.8 [MEASURED fit 12-01 23:13]
