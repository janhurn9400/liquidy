package io.github.janhurn9400.liquidy.ui.notifications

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import io.github.janhurn9400.liquidy.data.NotificationStore
import io.github.janhurn9400.liquidy.data.SystemControls
import io.github.janhurn9400.liquidy.design.NcLayout
import io.github.janhurn9400.liquidy.glass.GlassSurface
import io.github.janhurn9400.liquidy.glass.glassPull
import io.github.janhurn9400.liquidy.glass.glassPullContent
import io.github.janhurn9400.liquidy.motion.Motion
import io.github.janhurn9400.liquidy.ui.Inter
import io.github.janhurn9400.liquidy.ui.common.SwipeToDelete
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Notification Center state (RESEARCH "Notification Center", M-NC). [progress] = the sheet's bottom edge / screen
 * height: 0 = gone above the screen, 1 = down. Pulled from the home screen the edge follows the finger 1:1; released it
 * springs (M-NC / M-NC-CLOSE) with the finger's velocity.
 */
class NotificationCenterModel(private val scope: CoroutineScope) : io.github.janhurn9400.liquidy.plugins.NcModel {
    val progress = Animatable(0f)
    override var open by mutableStateOf(false)
        private set
    var dragging by mutableStateOf(false)
        private set
    /** The sheet has been fully down: it hides the home (wallpaper behind, M-NC.cover) until it has left again. */
    var covered by mutableStateOf(false)
        private set
    val visible: Boolean get() = dragging || open || progress.value > 0.0005f
    override val shown: Float get() = progress.value.coerceIn(0f, 1f)
    override val customising: Boolean get() = editing || gallery.value > 0f

    /** Closing from open: the home icons wait far away (M-UNLOCK prepared) … */
    var onHideFromOpen: () -> Unit = {}
    /** … and zoom in once the sheet has nearly left (M-NC.unlockAt). */
    var onUnlock: () -> Unit = {}

    /** Expanded stack (its stackKey), card showing its actions, card with the reply field. */
    var expanded by mutableStateOf<String?>(null)
    var actionsKey by mutableStateOf<String?>(null)
    var replyKey by mutableStateOf<String?>(null)

    // ── lock-screen editing (RESEARCH "Lock-screen editing") ──
    /** 0 = full face, 1 = shrunk into the gallery card (M-NC-GALLERY). */
    val gallery = Animatable(0f)
    /** The Customise view (Cancel / Done, boxes around clock and widgets). */
    var editing by mutableStateOf(false)
        private set
    /** Open sheet: "font", "widgets", "left", "right" (controls) or null. */
    var sheet by mutableStateOf<String?>(null)
    private var before: io.github.janhurn9400.liquidy.data.LockStyle.Snapshot? = null

    fun enterGallery() {
        actionsKey = null; replyKey = null; expanded = null
        scope.launch { gallery.animateTo(1f, Motion.ncGallery.spec()) }
    }
    fun exitGallery() { scope.launch { gallery.animateTo(0f, Motion.ncGalleryOut.spec()) } }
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
            if (idx in 0 until count && idx != cur) { io.github.janhurn9400.liquidy.data.LockStyle.switchTo(idx, c); galleryPage.snapTo(0f) }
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
            LockWallpapers.bitmap(c, fresh.wallpaper, fresh.variant, dm.widthPixels, dm.heightPixels)?.let { setHome(it.asAndroidBitmap()) }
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
        io.github.janhurn9400.liquidy.data.PerfBoost.kick()
        scope.launch {
            progress.animateTo(1f, Motion.nc.spec(), vp) { if (value >= Motion.ncCover.value) { covered = true; homeHidden = true } }
        }
    }

    /** [unlock] false: an app is being opened from here — no home zoom behind it. */
    override fun hide(vp: Float, unlock: Boolean) {
        val fromOpen = covered && unlock
        if (open && fromOpen && !dragging) onHideFromOpen()
        open = false
        actionsKey = null; replyKey = null
        var fired = false
        scope.launch {
            progress.animateTo(0f, Motion.ncClose.spec(), vp) {
                if (fromOpen && !fired && value <= Motion.ncUnlockAt.value) { fired = true; homeHidden = false; onUnlock() }
            }
            if (fromOpen && !fired) { homeHidden = false; onUnlock() }
            homeHidden = false
            covered = false; expanded = null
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
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // its own lock-screen wallpaper (LockStyle.wallpaper; "home" = the home's). Debug `--ez testbg true` forces the
    // stripes like the reference video's for 1:1 glass comparisons
    val lockId = if (NcDebug.stripes) "stripes" else io.github.janhurn9400.liquidy.data.LockStyle.wallpaper
    val lockVariant = io.github.janhurn9400.liquidy.data.LockStyle.variant
    val lockWall = remember(lockId, lockVariant, screenW, screenH) { LockWallpapers.bitmap(context, lockId, lockVariant, screenW.toInt(), screenH.toInt()) }
    val homeWall = wallpaper
    @Suppress("NAME_SHADOWING") val wallpaper = lockWall ?: wallpaper
    LaunchedEffect(Unit) { io.github.janhurn9400.liquidy.data.LockStyle.ensureLoaded(context); SystemControls.refresh(context) }
    val screenPt = screenH / density
    val style = io.github.janhurn9400.liquidy.data.LockStyle
    // where the clock ends and the widgets / list start (pt)
    // every face is one clock whose height the edit handle sets (ClockFaces; the old short "wide" face is gone)
    val clockBottomPt = NcLayout.clockTop.value + NcLayout.clockHeight.value * style.heightFor(style.font, style.height)
    // widgets: right below the short wide clock, but near the bottom under the tall ones (lock-wallpaper-editor 20.2 s:
    // box 644–730 pt of 874, i.e. 230 pt from the bottom)
    val tallFace = true
    val widgetsTopPt = if (tallFace) screenPt - NcLayout.widgetFromBottom.value else clockBottomPt + NcLayout.widgetTop.value
    val hasWidgetRow = style.widgets.isNotEmpty() || model.editing
    val listTopPt = (if (hasWidgetRow && !tallFace) widgetsTopPt + NcLayout.widgetSmall.value else clockBottomPt) + NcLayout.listGap.value
    val listBottomPt = if (hasWidgetRow && tallFace) NcLayout.widgetFromBottom.value + NcLayout.listGap.value else null
    val g = { model.gallery.value }
    val galleryCorner = NcLayout.galleryCorner.value * density
    // card pitch in the gallery: card (0.71 of the screen) + gap [MEASURED] 282 + 24 = 306 pt on 402
    val galleryScale = galleryScaleFor(sheetHeightPt = screenH / density)
    val galleryPitch = screenW * galleryScale + NcLayout.galleryGap.value * density
    val listState = rememberLazyListState()
    val p = { model.progress.value }
    // how far the NC's own wallpaper covers the sheet (M-NC.cover): 0 while it is clear glass, 1 once arrived
    val sheetCover = { if (model.covered) 1f else ((p() - Motion.ncCover.value) / (1f - Motion.ncCover.value)).coerceIn(0f, 1f) }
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
            // swipe up from the bottom (or anywhere once the list can't scroll further) takes the sheet away with the finger
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (!model.open || model.dragging || model.editing || model.gallery.value > 0f) return@awaitEachGesture
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var taking = false
                    val slop = viewConfiguration.touchSlop
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        tracker.addPosition(c.uptimeMillis, c.position)
                        val d = c.position - down.position
                        if (!taking && (abs(d.y) > slop || abs(d.x) > slop)) {
                            val fromBottom = down.position.y > size.height - NcLayout.edgeZone.value * density
                            if (d.y < 0 && abs(d.y) > abs(d.x) && model.replyKey == null && (fromBottom || !listState.canScrollForward)) {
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
                    if (taking) model.endClose(tracker.calculateVelocity().y / density, screenPt)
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
                Modifier.graphicsLayer { alpha = if ((model.covered && p() >= SETTLED) || g() > 0f) 0f else 1f }.fillMaxWidth()
                    .wrapContentHeight(Alignment.Top, unbounded = true).requiredHeight(((sheetH + belowPx) / density).dp),
                density, bandTopY = { (p() - 1f) * sheetH }, below = belowPx, radiusPx = cornerPx, light = 0f, // no light edge, neither over apps nor on the home (user 11-30)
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
                })) {
                // fades with the sheet: in from ≈ ⅓ of the pull, full at ≈ ¾ (M-NC.clockFrom / clockTo)
                val pull = ((p() - Motion.ncClockFrom.value) / (Motion.ncClockTo.value - Motion.ncClockFrom.value)).coerceIn(0f, 1f)
                if (model.editing) 1f
                else if (listState.firstVisibleItemIndex > 0) 0f
                else (1f - listState.firstVisibleItemScrollOffset / (CLOCK_FADE * density)).coerceIn(0f, 1f) * pull
            }
            LockWidgetRow(model, widgetsTopPt)
            if (!model.editing) Box(Modifier.fillMaxSize().graphicsLayer { alpha = (1f - g()).coerceIn(0f, 1f) }) {
                NotificationList(model, listState, wallpaper, density, screenW, iconFor, listTopPt, listBottomPt)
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
            if (model.editing) EditChrome(model, clockBottomPt, widgetsTopPt)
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
                    if (!dragging && abs(dx) > viewConfiguration.touchSlop) dragging = true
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
                else if (model.gallery.targetValue > 0f) { if (model.onAddNewCard) model.openAddNew() else model.exitGallery() }
            }
        })
    if (g() > 0f) GalleryNeighbours(model, density, screenW, screenH, galleryPitch, homeWall)
    // Customise / + rims take the colour of the card above them — blended between the cards while swiping
    val faceTints = remember(style.faces, style.current, lockWall) {
        style.faces.mapIndexed { i, f ->
            if (i == style.current) LockWallpapers.bottomTint(lockWall ?: homeWall)
            else LockWallpapers.bottomTint(LockWallpapers.bitmap(context, f.wallpaper, f.variant, TINT_W, TINT_H) ?: homeWall)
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

@Composable
private fun ClockAndDate(density: Float, screenW: Float, screenH: Float, wallpaper: ImageBitmap, wallTop: () -> Float,
                         /** 0 … 1 = how far the edit view is in: the date moves up into its box (T-NC.editDateTop) */
                         edit: () -> Float = { 0f },
                         /** draws what really lies behind the clock (sheet coordinates); null = the wallpaper only */
                         behind: (DrawScope.() -> Unit)? = null, alpha: () -> Float) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000L - now % 1000L) } }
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
    // Glass: the digits become a mask + height field once per minute / style change, then one shader per frame
    val glassMask = remember(time, style.font, style.weight, style.solid, style.height, screenW, screenH) {
        if (style.solid) null else buildGlassClockMask(screenW.toInt(), screenH.toInt(), density, GLASS_BLUR_PT * density) {
            drawLockClock(time, measurer, density, screenW / 2, clockTop, NcLayout.clockHeight.value * density, avail,
                colour = Color.White, solid = true)
        }
    }
    val glassShader = remember { GlassClockShader() }
    Canvas(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha() }) {
        // date: cap top at T-NC.dateTop
        val dl = measurer.measure(date, dateStyle)
        val dateCapTop = dl.firstBaseline - NcLayout.dateSize.value.sp.toPx() * CAP_HEIGHT
        drawText(dl, color = Color.White.copy(alpha = DATE_ALPHA),
            topLeft = Offset((size.width - dl.size.width) / 2,
                (NcLayout.dateTop.value + (NcLayout.editDateTop.value - NcLayout.dateTop.value) * edit()) * density - dateCapTop))
        // clock in the chosen face: Liquid Glass refracting the wallpaper, or solid colour (LockStyle)
        val m = glassMask
        if (m != null) { if (behind == null) with(glassShader) { drawGlassClockShader(m, wallpaper, wallTop(), style.tone, style.clockColour, density) } }
        else drawLockClock(time, measurer, density, size.width / 2, clockTop, NcLayout.clockHeight.value * density, avail)
    }
    // glass clock over what really lies behind: a layer drawing it, refracted through the digits (RenderEffect)
    val m = glassMask
    if (m != null && behind != null) Canvas(Modifier.fillMaxSize().graphicsLayer {
        this.alpha = alpha()
        renderEffect = with(glassShader) { effect(m, style.tone, style.clockColour, density) }.asComposeRenderEffect()
    }) { behind() }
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
) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val items = NotificationStore.items
    val stacks = remember(items) { items.groupBy { it.stackKey } }
    val maxW = NcLayout.maxWidth.value.dp
    Box(Modifier.fillMaxSize()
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
                    model.enterGallery()
                }
            }
        }, contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            modifier = Modifier.widthIn(max = maxW).fillMaxSize().imePadding(),
            contentPadding = PaddingValues(top = listTopPt.dp,
                bottom = maxOf(NcLayout.buttonY.value + NcLayout.button.value, listBottomPt ?: 0f).dp),
            verticalArrangement = Arrangement.spacedBy(NcLayout.gap.value.dp),
        ) {
            stacks.forEach { (key, list) ->
                val isOpen = model.expanded == key && list.size > 1
                if (isOpen) {
                    item(key = "h:$key") {
                        StackHeader(list.first().appLabel, Modifier.animateItem(placementSpec = Motion.ncStack.spec()),
                            onLess = { model.expanded = null },
                            onClear = { model.expanded = null; NotificationStore.dismissAll(list) })
                    }
                    items(list, key = { it.key }) { n ->
                        Box(Modifier.animateItem(placementSpec = Motion.ncStack.spec())) {
                            SwipeToDelete(onDelete = { NotificationStore.dismiss(n) }, rowColor = Color.Transparent, highlight = Color.Transparent) {
                                Card(model, n, iconFor, wallpaper, onTap = { openItem(context, model, n) })
                            }
                        }
                    }
                } else {
                    item(key = "s:$key") {
                        Box(Modifier.animateItem(placementSpec = Motion.ncStack.spec())) {
                            // a collapsed stack swipes away as a whole (clears the app's notifications)
                            SwipeToDelete(onDelete = { NotificationStore.dismissAll(list) }, rowColor = Color.Transparent, highlight = Color.Transparent) {
                                Stack(model, list, iconFor, wallpaper) {
                                    if (list.size > 1) model.expanded = key else openItem(context, model, list.first())
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun openItem(context: android.content.Context, model: NotificationCenterModel, n: NotificationStore.Item) {
    if (NotificationStore.open(context, n)) model.hide(unlock = false)
}

@Composable
private fun StackHeader(app: String, modifier: Modifier, onLess: () -> Unit, onClear: () -> Unit) {
    Row(modifier.fillMaxWidth().padding(horizontal = (NcLayout.side.value + 4f).dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.text.BasicText(app, Modifier.weight(1f),
            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = NcLayout.header.value.sp, color = Color.White),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.clip(CircleShape).background(Color.White.copy(alpha = PILL_FILL))
            .pointerInput(Unit) { detectTapGestures { onLess() } }.padding(horizontal = 12.dp, vertical = 6.dp)) {
            androidx.compose.foundation.text.BasicText("Show Less",
                style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color.White))
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(28.dp).clip(CircleShape).background(Color.White.copy(alpha = PILL_FILL))
            .pointerInput(Unit) { detectTapGestures { onClear() } }) {
            Canvas(Modifier.fillMaxSize()) {
                val c = center; val r = size.minDimension * 0.18f; val w = 1.8f * density
                drawLine(Color.White, Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r), w, StrokeCap.Round)
                drawLine(Color.White, Offset(c.x + r, c.y - r), Offset(c.x - r, c.y + r), w, StrokeCap.Round)
            }
        }
    }
}

/** Collapsed stack: the newest card on top, up to two narrower cards peeking out below (T-NC-CARD.peek). */
@Composable
private fun Stack(model: NotificationCenterModel, list: List<NotificationStore.Item>, iconFor: (String, UserHandle) -> ImageBitmap?,
                  wallpaper: ImageBitmap, onTap: () -> Unit) {
    val behind = (list.size - 1).coerceAtMost(2)
    Box(Modifier.fillMaxWidth().padding(bottom = (NcLayout.peek.value * behind).dp)) {
        for (i in behind downTo 1) {
            GlassSurface(wallpaper, RoundedCornerShape(NcLayout.cardCorner.value.dp),
                Modifier.matchParentSize()
                    .padding(horizontal = (NcLayout.side.value + NcLayout.peekInset.value * i).dp)
                    .offset(y = (NcLayout.peek.value * i).dp),
                blur = NcLayout.blur.value.dp, tint = NcLayout.tint.value + PEEK_DARKER * i, whiteTint = NcLayout.whiteTint.value)
        }
        Card(model, list.first(), iconFor, wallpaper, onTap = onTap, stackCount = list.size)
    }
}

@Composable
private fun Card(model: NotificationCenterModel, n: NotificationStore.Item, iconFor: (String, UserHandle) -> ImageBitmap?,
                 wallpaper: ImageBitmap, onTap: () -> Unit, stackCount: Int = 1) {
    val context = LocalContext.current
    val showActions = model.actionsKey == n.key
    val replying = model.replyKey == n.key
    val white = Color.White
    val titleStyle = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = NcLayout.title.value.sp, color = white)
    val bodyStyle = TextStyle(fontFamily = Inter, fontSize = NcLayout.body.value.sp, color = white.copy(alpha = BODY_ALPHA))
    val timeStyle = TextStyle(fontFamily = Inter, fontSize = NcLayout.time.value.sp, color = white.copy(alpha = TIME_ALPHA))
    GlassSurface(wallpaper, RoundedCornerShape(NcLayout.cardCorner.value.dp),
        Modifier.fillMaxWidth().padding(horizontal = NcLayout.side.value.dp)
            .pointerInput(n.key) {
                detectTapGestures(
                    onTap = { if (model.actionsKey != null) { model.actionsKey = null; model.replyKey = null } else onTap() },
                    onLongPress = { model.actionsKey = if (showActions) null else n.key; model.replyKey = null },
                )
            },
        blur = NcLayout.blur.value.dp, tint = NcLayout.tint.value, whiteTint = NcLayout.whiteTint.value) {
        Column(Modifier.padding(horizontal = NcLayout.padH.value.dp, vertical = NcLayout.padV.value.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val icon = iconFor(n.pkg, n.user) ?: n.appIcon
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
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val title = n.title?.toString()?.takeIf { it.isNotBlank() } ?: n.appLabel
                        androidx.compose.foundation.text.BasicText(title, Modifier.weight(1f), style = titleStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.width(6.dp))
                        androidx.compose.foundation.text.BasicText(timeLabel(n.time), style = timeStyle, maxLines = 1)
                    }
                    val lines = if (n.messages.isNotEmpty()) {
                        val shown = if (showActions) n.messages else n.messages.takeLast(1)
                        shown.joinToString("\n") { m -> if (m.sender != null && shown.size > 1) "${m.sender}: ${m.text}" else m.text.toString() }
                    } else n.text?.toString().orEmpty()
                    if (lines.isNotBlank()) androidx.compose.foundation.text.BasicText(lines, style = bodyStyle,
                        maxLines = if (showActions) Int.MAX_VALUE else NcLayout.maxLines, overflow = TextOverflow.Ellipsis)
                    if (stackCount > 1) androidx.compose.foundation.text.BasicText("${stackCount - 1} more notification" + (if (stackCount > 2) "s" else ""),
                        Modifier.padding(top = 2.dp), style = timeStyle)
                }
                val thumb = if (n.messages.isEmpty()) n.largeIcon else null
                if (thumb != null && n.picture == null) {
                    Spacer(Modifier.width(10.dp))
                    Image(thumb, null, Modifier.size(iconDp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                }
            }
            n.picture?.let { pic ->
                Image(pic, null, Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(max = if (showActions) 320.dp else 180.dp)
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
            val c = LockControls.byId(id) ?: return@forEach
            val align = if (side == "left") Alignment.BottomStart else Alignment.BottomEnd
            val pad = if (side == "left") Modifier.padding(start = x, bottom = y) else Modifier.padding(end = x, bottom = y)
            if (id == "none" && !model.editing) return@forEach
            Box(Modifier.align(align).then(pad).size(d)) {
                LockButton(Modifier.fillMaxSize(), on = c.isOn(), editing = model.editing,
                    onEditTap = { model.sheet = side },
                    onHold = { if (c.run(context)) model.hide(unlock = false) }) { tint ->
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
                scope.launch { press.animateTo(0f, Motion.ncButton.spec()) }
            }
        }
        .drawBehind {
            val r = size.minDimension / 2
            // clear glass: faint fill, light rim brighter at the top, white when on
            drawCircle(if (on) Color.White else Color.White.copy(alpha = BUTTON_FILL + BUTTON_PRESS_FILL * press.value), r)
            if (!on) drawCircle(Brush.verticalGradient(0f to Color.White.copy(alpha = BUTTON_RIM), 0.5f to Color.White.copy(alpha = BUTTON_RIM * 0.25f),
                1f to Color.White.copy(alpha = BUTTON_RIM * 0.6f)), r - 0.6f * density, style = androidx.compose.ui.graphics.drawscope.Stroke(1.2f * density))
        }) {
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
private const val SETTLED = 0.995f
private const val GALLERY_FLICK = 0.35f     // pages/s: faster than this turns a page [ESTIMATED]
private const val TINT_W = 16                // px: small wallpaper copies are enough for the rim colour
private const val TINT_H = 32
private const val GALLERY_TURN = 0.25f      // pages dragged that turn a page without a flick [ESTIMATED]
private const val ADD_NEW_DIM = 0.85f       // the gallery fades towards black behind the growing sheet [MEASURED visually 37.81–37.96 s]
internal const val GLASS_BLUR_PT = 14f      // height-field blur ≈ half the digit stroke = the refraction zone
private const val BAR_HIDE_FROM = 0.97f    // progress from which our sheet bar fades into Android's gesture bar
private const val CLOCK_FADE = 150f          // pt of scrolling until the clock is gone
private const val CLOCK_MEASURE_SP = 200f
internal const val CLOCK_MAX_W = 600f         // pt: keep the clock from getting absurdly wide on unfolded screens
internal const val CAP_HEIGHT = 0.727f        // Inter: cap (and digit) height in em
internal const val DATE_ALPHA = 0.92f
private const val BODY_ALPHA = 0.92f
private const val TIME_ALPHA = 0.6f
private const val PILL_FILL = 0.18f
private const val PEEK_DARKER = 0.08f
private const val BUTTON_FILL = 0.12f
private const val BUTTON_PRESS_FILL = 0.18f
private const val BUTTON_RIM = 0.55f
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
