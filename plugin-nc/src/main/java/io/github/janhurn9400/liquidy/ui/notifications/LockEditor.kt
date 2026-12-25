package io.github.janhurn9400.liquidy.ui.notifications

import io.github.janhurn9400.liquidy.data.Focus
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.drawText
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.data.LockStyle
import io.github.janhurn9400.liquidy.design.NcLayout
import io.github.janhurn9400.liquidy.glass.GlassSheet
import io.github.janhurn9400.liquidy.glass.rememberGlassSheetState
import io.github.janhurn9400.liquidy.ui.Inter
import io.github.janhurn9400.liquidy.glass.glassPull
import io.github.janhurn9400.liquidy.ui.notifications.LockControls.drawControlGlyph

private fun text(sp: Float, w: FontWeight = FontWeight.SemiBold, c: Color = Color.White) =
    TextStyle(fontFamily = Inter, fontWeight = w, fontSize = sp.sp, color = c, textAlign = TextAlign.Center)

private fun Modifier.tap(onTap: () -> Unit) = pointerInput(onTap) { detectTapGestures { onTap() } }

/** Dark Liquid Glass chip on black (gallery Customise / +): faint fill, light rim brightest at the top [MEASURED 28.3 s crop]. */
private fun Modifier.glassChip(shape: androidx.compose.ui.graphics.Shape, rimTint: () -> Color? = { null }) = this.clip(shape).drawBehind {
    val o = shape.createOutline(size, layoutDirection, this)
    drawOutline(o, Color.White.copy(alpha = CHIP_FILL))
    // the top rim catches the light of the wallpaper card above it (user 2026-11-30: green wallpaper → green rim) — read
    // per frame, so it follows the cards while the gallery is swiped (user 11-30: it only changed on landing)
    val top = rimTint()?.let { androidx.compose.ui.graphics.lerp(Color.White, it, RIM_TINT) } ?: Color.White
    // stronger than first built (user 11-30: "could be more intense")
    drawOutline(o, androidx.compose.ui.graphics.Brush.verticalGradient(0f to top.copy(alpha = RIM_TOP_ALPHA), RIM_REACH to Color.White.copy(alpha = 0.08f),
        1f to Color.White.copy(alpha = 0.28f)), style = androidx.compose.ui.graphics.drawscope.Stroke(RIM_WIDTH * density))
}

/**
 * Liquid Glass under the finger like the Control Center toggles (M-GLASS-PULL): held it shimmers, moved it stretches and
 * springs back; a release without much movement is a tap.
 */
@Composable
private fun Modifier.pullTap(shape: androidx.compose.ui.graphics.Shape, onTap: () -> Unit): Modifier {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val pull = androidx.compose.runtime.remember { io.github.janhurn9400.liquidy.glass.GlassPull(scope) }
    val tapNow = androidx.compose.runtime.rememberUpdatedState(onTap)
    return this.then(Modifier.glassPull(shape) { pull }.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(); down.consume()
            pull.press(down.position)
            var moved = false
            while (true) {
                val ev = awaitPointerEvent()
                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                val d = c.position - down.position
                if (d.getDistance() > viewConfiguration.touchSlop) moved = true
                pull.drag(d); c.consume()
                if (!c.pressed) break
            }
            pull.release()
            if (!moved) tapNow.value()
        }
    })
}

/** Clear Liquid Glass capsule over the wallpaper (edit view Cancel / Done) [MEASURED 50.0 s crop]. */
@Composable
private fun GlassCapsule(label: String, modifier: Modifier, onTap: () -> Unit) {
    io.github.janhurn9400.liquidy.glass.LiquidGlass(io.github.janhurn9400.liquidy.glass.glassCapsule(), modifier.height(34.dp).pullTap(CircleShape, onTap),
        whiteTint = 0.14f, blackTint = 0.05f, onWallpaper = true) {
        Box(Modifier.align(Alignment.Center).padding(horizontal = 16.dp)) { BasicText(label, style = text(16f, FontWeight.SemiBold, Color.White.copy(alpha = 0.85f))) }
    }
}

/** Gallery (long press): title above the card, "Customise" and "+" below it (T-NC.customise… / galleryPlus…). */
@Composable
fun GalleryChrome(model: NotificationCenterModel, screenWpt: Float, maxHeightPt: Float, rimTint: () -> Color?, onAdd: () -> Unit) {
    // fades in where it is while the card shrinks, done after ≈ 0.18 s (M-NC-CHROME; gallery spring is slower)
    val g = { ((model.gallery.value - GALLERY_FADE_FROM) / GALLERY_FADE_SPAN).coerceIn(0f, 1f) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = g() * (1f - model.addNew.value) }) {
        // title above the card: 31 pt above its top on the measured phone (96 vs 127 pt), kept that way on other heights
        val cardTop = maxHeightPt * (1f - galleryScaleFor(maxHeightPt)) / 2f
        val titleY = cardTop - (GALLERY_CARD_TOP - NcLayout.galleryTitleY.value)
        val idx = LockStyle.current + kotlin.math.round(model.galleryPage.value).toInt()
        val title = LockStyle.faces.getOrNull(idx)?.let { LockWallpapers.title(it.wallpaper) } ?: "ADD NEW"
        BasicText(title, Modifier.fillMaxWidth().offset(y = (titleY - 9f).dp),
            style = text(13f, FontWeight.SemiBold, Color.White.copy(alpha = 0.85f)))
        val context = LocalContext.current
        val bottom = (NcLayout.customiseY.value - NcLayout.customiseH.value / 2).dp
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = bottom)
            .size(NcLayout.customiseW.value.dp * (if (model.deleteStep == 2) 1.7f else 1f), NcLayout.customiseH.value.dp)
            // fades with the swipe towards the ADD NEW card (it popped off halfway through the swipe)
            .graphicsLayer { alpha = (LockStyle.faces.size - (LockStyle.current + model.galleryPage.value)).coerceIn(0f, 1f) }
            .pullTap(CircleShape) {
                if (model.gallery.value <= 0.5f) return@pullTap
                when (model.deleteStep) {
                    0 -> if (!model.onAddNewCard) model.customise()
                    1 -> model.deleteStep = 2
                    else -> { model.deleteStep = 0; LockStyle.deleteCurrent(context) }
                }
            }.glassChip(CircleShape, rimTint),
            contentAlignment = Alignment.Center) {
            when (model.deleteStep) {
                0 -> BasicText("Customise", style = text(17f))
                1 -> Canvas(Modifier.size(20.dp).semantics { contentDescription = "Delete" }) { // trash can
                    val w = size.width; val sw = w * 0.09f; val red = Color(0xFFFF453A)
                    drawLine(red, Offset(w * 0.12f, w * 0.22f), Offset(w * 0.88f, w * 0.22f), sw, StrokeCap.Round)
                    drawLine(red, Offset(w * 0.38f, w * 0.1f), Offset(w * 0.62f, w * 0.1f), sw, StrokeCap.Round)
                    drawRoundRect(red, Offset(w * 0.22f, w * 0.22f), Size(w * 0.56f, w * 0.7f), CornerRadius(w * 0.1f), style = Stroke(sw))
                }
                else -> BasicText("Delete This Wallpaper", style = text(15f, c = Color(0xFFFF453A)), maxLines = 1, softWrap = false)
            }
        }
        // page dots: one per face + the ADD NEW card, the current one white (28.6 s)
        val count = LockStyle.faces.size + 1
        val cur = idx.coerceIn(0, count - 1)
        // halfway between the card's bottom and Customise's top (original: 741 / 788 → 765 pt) — a fixed gap above
        // Customise put them into the card on short (unfolded) screens
        val customiseTopFromBottom = NcLayout.customiseY.value + NcLayout.customiseH.value / 2
        val cardBottomFromBottom = cardTop // the card shrinks about the centre: as far from the bottom as from the top
        val dotsFromBottom = (customiseTopFromBottom + cardBottomFromBottom) / 2
        Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height((NcLayout.galleryDot.value * 2).dp)
            .offset(y = -(dotsFromBottom - NcLayout.galleryDot.value).dp)) {
            val d = NcLayout.galleryDot.value * density; val pitch = NcLayout.galleryDotPitch.value * density
            val x0 = size.width / 2 - pitch * (count - 1) / 2
            for (i in 0 until count) drawCircle(if (i == cur) Color.White else Color.White.copy(alpha = GALLERY_DOT_DIM),
                d / 2, Offset(x0 + i * pitch, size.height / 2))
        }
        // "Focus" capsule on the card: shows the Focuses, one of which this Lock Screen can be linked to [iPhone User Guide]
        var choosing by androidx.compose.runtime.remember(LockStyle.current) { androidx.compose.runtime.mutableStateOf(false) }
        val cardBottom = maxHeightPt - cardTop
        if (!model.onAddNewCard) {
            val linked = Focus.of(LockStyle.focus)
            Box(Modifier.align(Alignment.TopCenter)
                .offset(y = (cardBottom - NcLayout.focusAboveCard.value - NcLayout.focusH.value / 2).dp)
                .height(NcLayout.focusH.value.dp).widthIn(min = NcLayout.focusW.value.dp) // grows for "Do Not Disturb"
                .pullTap(CircleShape) { if (model.gallery.value > 0.5f) choosing = !choosing }.glassChip(CircleShape, rimTint)
                .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(FOCUS_GLYPH.dp)) {
                        // chain link: two rounded links, tilted
                        val w = 1.8f * density
                        rotate(-45f) {
                            val lw = size.width * 0.62f; val lh = size.height * 0.36f
                            drawRoundRect(Color.White, Offset(center.x - lw * 0.85f, center.y - lh / 2), Size(lw, lh), CornerRadius(lh / 2), style = Stroke(w))
                            drawRoundRect(Color.White, Offset(center.x - lw * 0.15f, center.y - lh / 2), Size(lw, lh), CornerRadius(lh / 2), style = Stroke(w))
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    BasicText(linked?.let { context.getString(it.label) } ?: "Focus", style = text(15f, FontWeight.SemiBold), maxLines = 1)
                }
            }
        }
        if (!model.onAddNewCard && choosing) {
            Box(Modifier.fillMaxSize().tap { choosing = false })
            io.github.janhurn9400.liquidy.glass.LiquidGlass(io.github.janhurn9400.liquidy.glass.glassRect(22.dp),
                Modifier.align(Alignment.TopCenter)
                    .offset(y = (cardBottom - NcLayout.focusAboveCard.value - NcLayout.focusH.value / 2 - FOCUS_LIST_H - 10f).dp)
                    .width(OPTIONS_MENU_W.dp),
                whiteTint = NcLayout.panelWhite.value, blackTint = NcLayout.panelBlack.value, onWallpaper = true) {
                Column(Modifier.padding(vertical = 6.dp)) {
                    Focus.entries.forEach { f ->
                        OptionRow(context.getString(f.label), LockStyle.focus == f.id) { LockStyle.linkFocus(f, context); choosing = false }
                    }
                }
            }
        }
        // "+" right of it (x measured on a 402 pt screen → kept relative to the centre)
        val plusD = NcLayout.galleryPlus.value
        Box(Modifier.align(Alignment.BottomCenter)
            .offset(x = (NcLayout.galleryPlusX.value - 201f).dp, y = -(NcLayout.customiseY.value - plusD / 2).dp)
            .size(plusD.dp).pullTap(CircleShape) { if (model.gallery.value > 0.5f) onAdd() }.glassChip(CircleShape, rimTint)) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension * 0.2f; val w = 2.4f * density
                drawLine(Color.White, Offset(center.x - r, center.y), Offset(center.x + r, center.y), w, StrokeCap.Round)
                drawLine(Color.White, Offset(center.x, center.y - r), Offset(center.x, center.y + r), w, StrokeCap.Round)
            }
        }
    }
}

/** Edit view chrome on the sheet: Cancel / Done, the clock's box (→ Font & Colour), the widget box (→ Add Widgets). */
@Composable
fun EditChrome(model: NotificationCenterModel, clockBottomPt: Float, widgetsTopPt: Float, otherWidgetSlotPt: Float = widgetsTopPt,
               /** the bottom slot's top: the clock handle may grow down to it */ lowSlotPt: Float = widgetsTopPt,
               /** the bottom slot lies on the line of the flashlight / camera buttons */ lowBesideButtons: Boolean = false) {
    val context = LocalContext.current
    // Cancel / Done / boxes fade in where they are (M-NC-CHROME); a new face: a sideways swipe changes the variant
    val variants = LockWallpapers.variants(LockStyle.wallpaper)
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = model.editFade.value }.pointerInput(variants) {
        // like the original (50 s): also when editing an existing face, not only a new one
        if (variants.isEmpty()) return@pointerInput
        var acc = 0f
        detectHorizontalDragGestures(onDragStart = { acc = 0f }, onDragEnd = {
            val step = if (acc < -VARIANT_SWIPE * density) 1 else if (acc > VARIANT_SWIPE * density) -1 else 0
            if (step != 0) LockStyle.variant = (LockStyle.variant + step).coerceIn(0, variants.lastIndex)
        }) { c, dx -> c.consume(); acc += dx }
    }) {
        val y = (NcLayout.editTopBtnY.value - 17f).dp
        // a new face from Add New: Cancel / Add (lock-wallpaper-editor 19.0 s); otherwise Cancel / Done
        GlassCapsule("Cancel", Modifier.padding(start = 20.dp).offset(y = y)) { if (model.adding) model.cancelNewFace() else model.finishEdit(false, context) }
        GlassCapsule(if (model.adding) "Add" else "Done", Modifier.align(Alignment.TopEnd).padding(end = 20.dp).offset(y = y)) {
            if (model.adding) model.confirmAdd() else model.finishEdit(true, context)
        }
        // the date gets its own box (20.2 s)
        Box(Modifier.padding(horizontal = NcLayout.editBoxSide.value.dp + 4.dp).offset(y = NcLayout.dateBoxTop.value.dp).fillMaxWidth()
            .height(NcLayout.dateBoxH.value.dp).border(1.5.dp, Color.White.copy(alpha = BOX_LINE), CircleShape)
            .then(if (LockStyle.compact) Modifier.tap { model.sheet = "font" } else Modifier)) // compact: the time sits in here
        // clock box
        val side = NcLayout.editBoxSide.value.dp
        val clockBoxTop = NcLayout.dateBoxTop.value + NcLayout.dateBoxH.value + 8f
        if (!LockStyle.compact) Box(Modifier.padding(horizontal = side).offset(y = clockBoxTop.dp).fillMaxWidth()
            .height((clockBottomPt + EDIT_BOX_PAD - clockBoxTop).dp)
            .border(1.5.dp, Color.White.copy(alpha = BOX_LINE), RoundedCornerShape(EDIT_BOX_CORNER.dp))
            .tap { model.sheet = "font" }) {
            // handle at the bottom-right corner: drag down = taller, up = shorter (50.5–56.5 s); live, Cancel restores
            val base = NcLayout.clockHeight.value
            // never taller than the room above the widget row (the unfolded screen is only ≈ 670 pt tall)
            val clockTopPt = NcLayout.clockTop.value
            val room = lowSlotPt - EDIT_BOX_PAD - CLOCK_WIDGET_GAP - clockTopPt
            val maxScale = minOf(NcLayout.clockHMaxScale.value, room / base).coerceAtLeast(NcLayout.clockHMinScale.value)
            // the original offers the handle only on the first face; 🍎 Quirks › Stretch Every Clock Face allows all
            if (LockStyle.canStretch(LockStyle.font)) io.github.janhurn9400.liquidy.ui.home.ResizeHandle(Modifier.align(Alignment.BottomEnd).pointerInput(base, maxScale) {
                var start = 1f; var acc = 0f
                detectDragGestures(onDragStart = { start = LockStyle.height; acc = 0f }) { c, d ->
                    c.consume(); acc += d.y / density
                    LockStyle.height = ((start * base + acc) / base)
                        .coerceIn(NcLayout.clockHMinScale.value, maxScale)
                }
            })
        }
        // widget box (when empty: "+ ADD WIDGETS"; with widgets the row itself shows − badges and taps open the sheet too)
        if (LockStyle.widgets.isEmpty()) {
            // on the buttons' line the empty box stays between them
            val boxSide = if (lowBesideButtons && LockStyle.widgetsLow)
                (NcLayout.buttonX.value + NcLayout.button.value / 2 + CLOCK_WIDGET_GAP).dp else side
            Box(Modifier.padding(horizontal = boxSide).offset { IntOffset(0, ((widgetsTopPt + model.widgetDrag.value) * density).roundToInt()) }
                .fillMaxWidth().height(NcLayout.widgetSmall.value.dp).widgetDrag(model, widgetsTopPt, otherWidgetSlotPt)
                .clip(RoundedCornerShape(EDIT_BOX_CORNER.dp)).background(Color.White.copy(alpha = 0.08f))
                .border(1.5.dp, Color.White.copy(alpha = BOX_LINE), RoundedCornerShape(EDIT_BOX_CORNER.dp))
                .tap { model.sheet = "widgets" }, contentAlignment = Alignment.Center) {
                BasicText("⊕  ADD WIDGETS", style = text(13f, FontWeight.Bold, Color.White.copy(alpha = 0.9f)))
            }
        }
        if (LockStyle.wallpaper.startsWith("photo:") || LockStyle.wallpaper.startsWith(LockWallpapers.SHUFFLE)) {
            // where the original has it (332, 710 pt on 402 × 874); above the widgets when they sit at the bottom
            WallpaperOptions(bottomRowTop = if (LockStyle.widgetsLow) lowSlotPt else null)
        }
    }
}

/** The wallpaper options button of the edit view: Depth Effect and Extend for photo wallpapers. */
@Composable
private fun WallpaperOptions(bottomRowTop: Float?) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        val bottom = if (bottomRowTop == null) OPTIONS_BOTTOM.dp
            else (maxHeight - bottomRowTop.dp + 8.dp).coerceAtLeast(OPTIONS_BOTTOM.dp)
        if (open) Box(Modifier.fillMaxSize().tap { open = false })
        if (open) io.github.janhurn9400.liquidy.glass.LiquidGlass(io.github.janhurn9400.liquidy.glass.glassRect(22.dp),
            Modifier.align(Alignment.BottomEnd).padding(end = OPTIONS_END.dp, bottom = bottom + (OPTIONS_D + 10f).dp).width(OPTIONS_MENU_W.dp),
            whiteTint = NcLayout.panelWhite.value, blackTint = NcLayout.panelBlack.value, onWallpaper = true) {
            Column(Modifier.padding(vertical = 6.dp)) {
                if (!LockStyle.compact) OptionRow("Depth Effect", LockStyle.depth) { LockStyle.depth = !LockStyle.depth }
                OptionRow("Extend", LockStyle.extend) { LockStyle.extend = !LockStyle.extend }
            }
        }
        Canvas(Modifier.align(Alignment.BottomEnd).padding(end = OPTIONS_END.dp, bottom = bottom).size(OPTIONS_D.dp)
            .clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
            .semantics { contentDescription = "Wallpaper Options" }.tap { open = !open }) {
            // two stacked sheets
            val s = size.minDimension
            for ((dy, a) in listOf(0.08f to 0.45f, -0.08f to 1f)) {
                val p = androidx.compose.ui.graphics.Path().apply {
                    moveTo(s * 0.5f, s * (0.34f + dy)); lineTo(s * 0.72f, s * (0.46f + dy))
                    lineTo(s * 0.5f, s * (0.58f + dy)); lineTo(s * 0.28f, s * (0.46f + dy)); close()
                }
                drawPath(p, Color.White.copy(alpha = a), style = Stroke(1.8f * density, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
        }
    }
}

@Composable
private fun OptionRow(label: String, on: Boolean, onTap: () -> Unit) {
    Row(Modifier.fillMaxWidth().semantics { contentDescription = "$label: ${if (on) "On" else "Off"}" }.tap(onTap)
        .padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(24.dp)) { if (on) BasicText("✓", style = text(16f, FontWeight.Bold)) }
        BasicText(label, style = text(16f, FontWeight.Medium))
    }
}

/**
 * The widgets, under the clock or at the bottom (LockStyle.widgetsLow). In the edit view each gets a − badge, a tap
 * opens Add Widgets, and the row can be dragged up / down to the other place — it follows the finger and springs into
 * the nearer slot on release [user's iPhone recording 12-01, 4–14 s]. [scroll] (px) moves it up with the list.
 */
@Composable
fun LockWidgetRow(model: NotificationCenterModel, topPt: Float, scroll: () -> Float = { 0f }, otherSlotPt: Float = topPt) {
    val ids = LockStyle.widgets
    if (ids.isEmpty()) return
    Row(Modifier.fillMaxWidth()
        .offset { IntOffset(0, ((topPt + model.widgetDrag.value) * density - scroll()).roundToInt()) }
        .then(if (model.editing) Modifier.widgetDrag(model, topPt, otherSlotPt).tap { model.sheet = "widgets" } else Modifier),
        horizontalArrangement = Arrangement.spacedBy(NcLayout.widgetGap.value.dp, Alignment.CenterHorizontally)) {
        ids.forEachIndexed { i, id ->
            Box {
                LockWidget(id)
                if (model.editing) MinusBadge(Modifier.align(Alignment.TopStart).offset((-4).dp, (-4).dp)) {
                    LockStyle.widgets = LockStyle.widgets.toMutableList().also { it.removeAt(i) }
                }
            }
        }
    }
}

/** Vertical drag of the widget row (or its empty box) between "under the clock" and "at the bottom". */
fun Modifier.widgetDrag(model: NotificationCenterModel, topPt: Float, otherSlotPt: Float): Modifier = pointerInput(topPt, otherSlotPt) {
    val scope = model.scope
    detectVerticalDragGestures(
        onVerticalDrag = { c, dy -> c.consume(); scope.launch { model.widgetDrag.snapTo(model.widgetDrag.value + dy / density) } },
        onDragEnd = {
            val at = topPt + model.widgetDrag.value
            val toOther = kotlin.math.abs(at - otherSlotPt) < kotlin.math.abs(at - topPt)
            if (toOther) {
                // the row is now laid out at the other slot: keep it where the finger left it, then spring in
                LockStyle.widgetsLow = otherSlotPt > topPt
                scope.launch { model.widgetDrag.snapTo(at - otherSlotPt); model.widgetDrag.animateTo(0f, io.github.janhurn9400.liquidy.motion.Motion.ncWidgetSlot.spec()) }
            } else scope.launch { model.widgetDrag.animateTo(0f, io.github.janhurn9400.liquidy.motion.Motion.ncWidgetSlot.spec()) }
        },
        onDragCancel = { scope.launch { model.widgetDrag.animateTo(0f, io.github.janhurn9400.liquidy.motion.Motion.ncWidgetSlot.spec()) } },
    )
}

@Composable
fun MinusBadge(modifier: Modifier, onTap: () -> Unit) {
    Box(modifier.size(24.dp).clip(CircleShape).background(Color(0xFF8E8E93)).tap(onTap)) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension * 0.24f
            drawLine(Color.Black, Offset(center.x - r, center.y), Offset(center.x + r, center.y), 2.2f * density, StrokeCap.Round)
        }
    }
}

/**
 * Add New (gallery "+"): a dark sheet grows out of the + button to full screen while the gallery blurs and darkens
 * behind it (37.78–38.19 s, M-NC-ADDNEW); its content fades in at the end. Categories open the wallpaper editor (the
 * wallpaper stays Android's, so there is no second lock screen to add).
 */
@Composable
fun BoxWithConstraintsScope.AddNewSheet(model: NotificationCenterModel, onPick: () -> Unit) {
    val a = { model.addNew.value }
    var photoPick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var shufflePick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val ctx = LocalContext.current
    if (shufflePick) io.github.janhurn9400.liquidy.ui.wallpaper.PhotoPicker(onClose = { shufflePick = false }, onPickMany = { uris ->
        shufflePick = false
        LockWallpapers.importShuffle(ctx, uris)?.let { model.startNewFace(it, 0, null) }
    }) { }
    if (photoPick) io.github.janhurn9400.liquidy.ui.wallpaper.PhotoPicker(onClose = { photoPick = false }) { uri ->
        photoPick = false
        LockWallpapers.importPhoto(ctx, uri)?.let { model.startNewFace(it, 0, null) }
    }
    if (a() <= 0f && model.addNew.targetValue == 0f) return
    val wPt = maxWidth.value; val hPt = maxHeight.value
    val plusD = NcLayout.galleryPlus.value
    // + button rect (pt): its centre relative to the screen centre as measured on 402 pt
    val px = wPt / 2 + (NcLayout.galleryPlusX.value - 201f); val py = hPt - NcLayout.customiseY.value
    // a scaled-down copy of the full sheet zooms out of the + to full size (content laid out at full size the whole
    // time, aspect kept, corners scaled with it) — 37.957 s: 0.42×, 38.085 s: 0.9×, 38.183 s: 1× (M-NC-ADDNEW)
    Box(Modifier.fillMaxSize().graphicsLayer {
            val t = a().coerceAtLeast(0f)
            val sc = ADD_NEW_FROM + (1f - ADD_NEW_FROM) * t
            scaleX = sc; scaleY = sc
            // starts between the + and the screen centre (5.44 s: 0.45× at 0.62 W / 0.72 H)
            translationX = (px - wPt / 2) * ADD_NEW_ANCHOR * density * (1f - t)
            translationY = (py - hPt / 2) * ADD_NEW_ANCHOR * density * (1f - t)
            alpha = (t / ADD_NEW_FADE).coerceIn(0f, 1f)
            shape = RoundedCornerShape(NcLayout.panelCorner.value.dp); clip = true
        }.background(ADD_NEW_BG).pointerInput(Unit) { detectTapGestures { } }) {
        Column(Modifier.fillMaxSize()
            .padding(top = 20.dp)) {
            Box(Modifier.padding(start = 20.dp).height(34.dp).glassChip(CircleShape).tap { model.closeAddNew() }.padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center) { BasicText("Cancel", style = text(16f)) }
            Spacer(Modifier.height(ADD_NEW_ROW_GAP.dp))
            // categories: a compact left-aligned row of colourful round icons (38.2 s)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("Photos", "Shuffle", "Weather", "Astronomy", "Colour", "Gradient", "Stripes").forEach { label ->
                    Column(Modifier.widthIn(min = 56.dp).tap { // a long name ("Astronomy") widens its column instead of breaking
                        when (label) {
                            "Photos" -> photoPick = true
                            "Shuffle" -> shufflePick = true
                            "Weather" -> model.startNewFace(LockWallpapers.WEATHER, 0, null)
                            "Astronomy" -> model.startNewFace(LockWallpapers.ASTRONOMY, 0, null)
                            "Colour" -> model.startNewFace("colour", 0, null)
                            "Gradient" -> model.startNewFace("gradient", 0, null)
                            else -> model.startNewFace("stripes", 0, null)
                        }
                    }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(ADD_NEW_ICON.dp).clip(CircleShape).background(Color(0xFF2C2C2E)), contentAlignment = Alignment.Center) {
                            Canvas(Modifier.size((ADD_NEW_ICON * 0.62f).dp)) { drawCategory(label) }
                        }
                        BasicText(label, Modifier.padding(top = 6.dp), style = text(12f, FontWeight.Normal), maxLines = 1, softWrap = false)
                    }
                }
            }
            BasicText("Featured", Modifier.padding(start = 20.dp, top = 28.dp), style = text(22f, FontWeight.Bold).copy(textAlign = TextAlign.Start))
            // Featured: lock-screen previews (tall cards with a small clock) in rows of three (38.2 s); picking one gives the
            // Notification Center its own wallpaper (the home's stays as it is)
            val context = LocalContext.current
            val homeWall = io.github.janhurn9400.liquidy.ui.home.LocalWallpaper.current
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LockWallpapers.featured.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { preset ->
                            var rect by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.width(ADD_NEW_CARD_W.dp).height((ADD_NEW_CARD_W * 2.1f).dp).clip(RoundedCornerShape(14.dp))
                                    .then(androidx.compose.ui.Modifier.onGloballyPositioned { rect = it.boundsInWindow() })
                                    .tap { model.startNewFace(preset.id, preset.variant, rect) }) {
                                    Canvas(Modifier.fillMaxSize()) {
                                        if (preset.id == "home") homeWall?.let { img ->
                                            // the home wallpaper, scaled to fill the card
                                            val sc = maxOf(size.width / img.width, size.height / img.height)
                                            withTransform({ scale(sc, sc, Offset.Zero) }) { drawImage(img) }
                                        } else with(LockWallpapers) { drawPreset(preset.id, preset.variant) }
                                        val h = size.height * 0.27f   // tall clock in the top third like the previews at 38.2 s
                                        drawLockClock("9:41", null, density, size.width / 2, size.height * 0.1f, h, size.width * 0.8f,
                                            font = ClockFaces.SANS, weight = LockStyle.DEFAULT_WEIGHT, colour = Color.White, solid = true, heightScale = 1f)
                                    }
                                }
                                BasicText(preset.label, Modifier.padding(top = 4.dp), style = text(12f, FontWeight.Normal))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCategory(kind: String) {
    val s = size.minDimension
    when (kind) {
        "Weather" -> {
            drawCircle(Color(0xFFFFD60A), s * 0.24f, Offset(s * 0.62f, s * 0.36f))
            drawCircle(Color.White, s * 0.22f, Offset(s * 0.4f, s * 0.6f))
            drawCircle(Color.White, s * 0.17f, Offset(s * 0.64f, s * 0.65f))
            drawRect(Color.White, Offset(s * 0.4f, s * 0.6f), Size(s * 0.24f, s * 0.22f))
        }
        "Astronomy" -> {
            drawCircle(Color(0xFFD9D6CF), s * 0.3f, center)
            drawCircle(Color(0xFF2C2C2E), s * 0.27f, center + Offset(s * 0.16f, -s * 0.08f))
        }
        // two photo cards, one behind the other
        "Shuffle" -> {
            val w = size.width * 0.62f; val h = size.height * 0.62f
            drawRoundRect(Color(0xFF5AC8FA), Offset(size.width * 0.3f, size.height * 0.1f), Size(w, h), CornerRadius(w * 0.2f))
            drawRoundRect(Color(0xFFFF9F0A), Offset(size.width * 0.08f, size.height * 0.28f), Size(w, h), CornerRadius(w * 0.2f))
        }
        // a ring of colourful petals (own drawing)
        "Photos" -> listOf(0xFFFF9F0A, 0xFFFFD60A, 0xFF30D158, 0xFF64D2FF, 0xFF0A84FF, 0xFFBF5AF2, 0xFFFF375F, 0xFFFF453A).forEachIndexed { i, c ->
            val a = Math.toRadians(i * 45.0)
            drawCircle(Color(c).copy(alpha = 0.85f), s * 0.2f, Offset(center.x + (s * 0.24f * kotlin.math.cos(a)).toFloat(), center.y + (s * 0.24f * kotlin.math.sin(a)).toFloat()))
        }
        "Colour" -> drawCircle(Color(0xFFFFB37A), s * 0.42f)
        "Gradient" -> drawCircle(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF86E2FF), Color(0xFFE58FF6))), s * 0.42f)
        else -> { drawCircle(Color(0xFFA9C6FF), s * 0.3f, Offset(s * 0.35f, s * 0.5f)); drawCircle(Color(0xFFFFE07A), s * 0.3f, Offset(s * 0.65f, s * 0.5f)) }
    }
}

// ── sheets ─────────────────────────────────────────────────────────────────────────────────────────────────────────

@Composable
fun BoxWithConstraintsScope.LockSheets(model: NotificationCenterModel) {
    val controls = rememberGlassSheetState()
    var numerals by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(model.sheet) {
        if (model.sheet != "font") numerals = false
        if (model.sheet == "left" || model.sheet == "right") controls.open() else if (controls.visible) controls.close()
    }
    // Font & Colour and Add Widgets: floating clear Liquid Glass panels (79.8 / 133 s); the controls gallery is a dark
    // full-height sheet (161 s)
    FloatingPanel(model, "font", "Font & Colour", if (LockStyle.compact) 0f else FONT_SHEET_H,
        minHeight = if (LockStyle.compact) PANEL_COMPACT_H else PANEL_MIN_H, action = { ClockSizeButton() },
        leading = { NumeralsButton(numerals) { numerals = !numerals } }) {
        if (numerals) NumeralsList { numerals = false } else FontColour()
    }
    FloatingPanel(model, "widgets", "Add Widgets", WIDGET_SHEET_H) { AddWidgets(model) }
    GlassSheet(controls, "Controls", heightShare = CONTROL_SHEET_H, onClose = { model.sheet = null }) { ChooseControl(model) }
}

@Composable
private fun BoxWithConstraintsScope.FloatingPanel(model: NotificationCenterModel, key: String, title: String, heightShare: Float,
                                                  /** at the right end of the title row */ action: @Composable () -> Unit = {}, minHeight: Float = PANEL_MIN_H,
                                                  /** at its left end */ leading: @Composable () -> Unit = {},
                                                  content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val p = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    val open = model.sheet == key
    LaunchedEffect(open) {
        if (open) p.animateTo(1f, io.github.janhurn9400.liquidy.motion.Motion.ncSheet.spec())
        else p.animateTo(0f, io.github.janhurn9400.liquidy.motion.Motion.ncSheetOut.spec(visibilityThreshold = 0.001f))
    }
    if (!open && p.value <= 0f) return
    val inset = NcLayout.panelInset.value.dp
    // short (unfolded) screens: never so low that the rows get cut; wide ones: not wider than a phone-ish panel
    val h = minOf(maxOf(maxHeight * heightShare, minHeight.dp), maxHeight * PANEL_MAX_SHARE)
    // tap beside the panel closes it (the original has no ×)
    Box(Modifier.fillMaxSize().tap { model.sheet = null })
    io.github.janhurn9400.liquidy.glass.LiquidGlass(io.github.janhurn9400.liquidy.glass.glassRect(NcLayout.panelCorner.value.dp),
        Modifier.align(Alignment.BottomCenter).padding(start = inset, end = inset, bottom = inset).fillMaxWidth().widthIn(max = PANEL_MAX_W.dp).height(h)
            .graphicsLayer { translationY = (1f - p.value) * (size.height + inset.toPx()) }
            .pointerInput(Unit) { detectTapGestures { } },
        thickness = 2f, whiteTint = NcLayout.panelWhite.value, blackTint = NcLayout.panelBlack.value, onWallpaper = true) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(58.dp), contentAlignment = Alignment.Center) {
                BasicText(title, style = text(17f))
                Box(Modifier.align(Alignment.CenterEnd).padding(end = PANEL_ACTION_END.dp)) { action() }
                Box(Modifier.align(Alignment.CenterStart).padding(start = PANEL_ACTION_END.dp)) { leading() }
            }
            content()
        }
    }
}

/**
 * Full ↔ compact clock (iOS 27): the button at the top right of Font & Colour, two horizontal bars [SOURCED: MacRumors
 * how-to; size and look ESTIMATED]. Compact lights it up.
 */
@Composable
private fun ClockSizeButton() {
    val on = LockStyle.compact
    Canvas(Modifier.size(SIZE_BUTTON_D.dp).clip(CircleShape).background(Color.White.copy(alpha = if (on) 0.9f else 0.16f))
        .semantics { contentDescription = if (on) "Clock Size: Compact" else "Clock Size: Full" }
        .tap { LockStyle.compact = !LockStyle.compact }) {
        val c = if (on) Color.Black else Color.White
        val half = 7.dp.toPx(); val h = 2.5.dp.toPx()
        for (dy in listOf(-3.5.dp.toPx(), 3.5.dp.toPx()))
            drawLine(c, Offset(center.x - half, center.y + dy), Offset(center.x + half, center.y + dy), h, StrokeCap.Round)
    }
}

/** The globe at the top left of Font & Colour: the clock's numeral system. Lit up while the list is open. */
@Composable
private fun NumeralsButton(open: Boolean, onTap: () -> Unit) {
    Canvas(Modifier.size(SIZE_BUTTON_D.dp).clip(CircleShape).background(Color.White.copy(alpha = if (open) 0.9f else 0.16f))
        .semantics { contentDescription = "Numerals" }.tap(onTap)) {
        val c = if (open) Color.Black else Color.White
        val r = size.minDimension * 0.28f; val st = Stroke(1.5f * density)
        drawCircle(c, r, style = st)
        drawOval(c, Offset(center.x - r * 0.45f, center.y - r), Size(r * 0.9f, 2 * r), style = st)
        drawLine(c, Offset(center.x - r, center.y), Offset(center.x + r, center.y), 1.5f * density)
    }
}

@Composable
private fun NumeralsList(onPicked: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Numerals.all.forEach { n ->
            Row(Modifier.fillMaxWidth().tap { LockStyle.numerals = n.id; onPicked() }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(28.dp)) { if (LockStyle.numerals == n.id) BasicText("✓", style = text(16f, FontWeight.Bold)) }
                BasicText(n.label, style = text(16f, FontWeight.Medium))
                Spacer(Modifier.weight(1f))
                BasicText(Numerals.convert("123", n.id), style = text(16f, FontWeight.Normal, Color.White.copy(alpha = 0.7f)))
            }
        }
    }
}

@Composable
private fun FontColour() {
    val measurer = rememberTextMeasurer()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // compact: only the colours, like the original — faces, weight and glass belong to the full size [SOURCED: Calpaper guide]
        val full = !LockStyle.compact
        // face tiles: "12" in each face, solid white; the selected tile gets a dark fill + light outline; more faces than
        // fit → scrolls sideways [MEASURED user's screenshots 11-30, 2.29 px/pt: tile 74 × 59 pt, pitch 95 pt, digits 33 pt]
        if (full) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = FACE_ROW_PAD.dp),
            horizontalArrangement = Arrangement.spacedBy((FACE_PITCH - FACE_TILE_W).dp)) {
            for (i in 0 until LockStyle.FONTS) {
                val sel = LockStyle.font == i
                val tileShape = RoundedCornerShape(FACE_TILE_R.dp)
                Box(Modifier.size(FACE_TILE_W.dp, FACE_TILE_H.dp).clip(tileShape)
                    .then(if (sel) Modifier.background(Color.Black.copy(alpha = FACE_SEL_FILL)).border(FACE_SEL_LINE.dp, Color.White.copy(alpha = FACE_SEL_LINE_A), tileShape) else Modifier)
                    .tap { LockStyle.font = i }) {
                    Canvas(Modifier.fillMaxSize()) {
                        val cap = FACE_DIGITS.dp.toPx()
                        // at the lowest handle position the clock has its plain proportions → tallH × min = cap
                        val minScale = NcLayout.clockHMinScale.value
                        drawLockClock("12", measurer, density, center.x, (size.height - cap) / 2, cap / minScale, size.width * 0.9f,
                            font = i, weight = ClockFaces.tileWeight(i), colour = Color.White, solid = true, heightScale = minScale)
                    }
                }
            }
        }
        // the original hides the weight slider for faces without weights (Rails); a line divides it from the colours
        if (full && ClockFaces.hasWeight(LockStyle.font)) IosSlider(LockStyle.weight, wedge = true) { LockStyle.weight = it }
        if (full) Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = DIVIDER_A)))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(
            (NcLayout.colourPitch.value - NcLayout.colourDot.value).dp)) {
            LockStyle.PALETTE.forEachIndexed { i, c ->
                val sel = LockStyle.colour == i
                Box(Modifier.size((NcLayout.colourDot.value + 10f).dp).tap { LockStyle.colour = i }, contentAlignment = Alignment.Center) {
                    if (sel) Box(Modifier.fillMaxSize().border(2.5.dp, Color.White, CircleShape))
                    // the first swatch is "glass": a translucent multicolour disc
                    val fill = if (i == 0) Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(
                        listOf(Color(0xCC5E8C9A), Color(0xCC7DA36B), Color(0xCC9C8F5C)))) else Modifier.background(c)
                    Box(Modifier.size(NcLayout.colourDot.value.dp).clip(CircleShape).then(fill))
                }
            }
        }
        if (full) IosSlider(LockStyle.tone) { LockStyle.tone = it }
        // Glass | Solid: no track, the chosen one sits on a light capsule [MEASURED 79.8 s crop]
        if (full) Row(Modifier.fillMaxWidth().padding(horizontal = 40.dp).height(40.dp)) {
            listOf("Glass" to false, "Solid" to true).forEach { (label, solid) ->
                val sel = LockStyle.solid == solid
                Box(Modifier.weight(1f).fillMaxSize().clip(CircleShape).background(if (sel) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                    .tap { LockStyle.solid = solid }, contentAlignment = Alignment.Center) { BasicText(label, style = text(14f)) }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun IosSlider(value: Float, wedge: Boolean = false, onChange: (Float) -> Unit) {
    Box(Modifier.fillMaxWidth().height(30.dp).pointerInput(Unit) {
        detectTapGestures { onChange((it.x / size.width).coerceIn(0f, 1f)) }
    }.pointerInput(Unit) {
        detectDragGestures { c, _ -> onChange((c.position.x / size.width).coerceIn(0f, 1f)) }
    }) {
        Canvas(Modifier.fillMaxSize()) {
            // track: thin line (tone) or a wedge thin → thick (weight); knob = white capsule [MEASURED 79.8 s crop]
            // [MEASURED user's screenshots 11-30: knob 35 × 22 pt, wedge 1.5 → 6 pt]
            val y = size.height / 2; val kw = 35.dp.toPx(); val kh = 22.dp.toPx()
            val x0 = kw / 2; val x1 = size.width - kw / 2
            val x = x0 + (x1 - x0) * value
            if (wedge) {
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(x0, y - 0.75.dp.toPx()); lineTo(x1, y - 3.dp.toPx()); lineTo(x1, y + 3.dp.toPx()); lineTo(x0, y + 0.75.dp.toPx()); close()
                }
                drawPath(path, Color.White.copy(alpha = 0.35f))
            } else {
                drawLine(Color.White.copy(alpha = 0.3f), Offset(x0, y), Offset(x1, y), 4.dp.toPx(), StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.9f), Offset(x0, y), Offset(x, y), 4.dp.toPx(), StrokeCap.Round)
            }
            drawRoundRect(Color.White, Offset(x - kw / 2, y - kh / 2), androidx.compose.ui.geometry.Size(kw, kh),
                androidx.compose.ui.geometry.CornerRadius(kh / 2))
        }
    }
}

@Composable
private fun AddWidgets(model: NotificationCenterModel) {
    val used = LockWidgets.units(LockStyle.widgets)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        BasicText("${LockStyle.UNITS - used} of ${LockStyle.UNITS} spaces free", Modifier.fillMaxWidth(),
            style = text(13f, FontWeight.Normal, Color.White.copy(alpha = 0.6f)))
        LockWidgets.all.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                row.forEach { t ->
                    val fits = used + t.units <= LockStyle.UNITS
                    Column(Modifier.graphicsLayer { alpha = if (fits) 1f else 0.35f }
                        .tap { if (fits) { LockStyle.widgets = LockStyle.widgets + t.id } }, horizontalAlignment = Alignment.CenterHorizontally) {
                        LockWidget(t.id)
                        BasicText(t.label, Modifier.padding(top = 6.dp), style = text(13f, FontWeight.Normal))
                    }
                }
            }
        }
    }
}

@Composable
private fun ChooseControl(model: NotificationCenterModel) {
    val side = model.sheet
    val context = LocalContext.current
    val apps = remember {
        if (io.github.janhurn9400.liquidy.data.Tweaks.lockApps) io.github.janhurn9400.liquidy.data.LockApps.all(context).map(LockControls::app) else emptyList()
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)) {
        (LockControls.all + apps).chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { c ->
                    Column(Modifier.width(84.dp).tap {
                        if (side == "left") LockStyle.left = c.id else LockStyle.right = c.id
                        model.sheet = null
                    }, horizontalAlignment = Alignment.CenterHorizontally) {
                        val d = NcLayout.controlDot.value.dp
                        Box(Modifier.size(d).clip(CircleShape).background(Color.White.copy(alpha = 0.14f))) {
                            Canvas(Modifier.fillMaxSize()) { drawControlGlyph(c, Color.White, size.height * 0.4f) }
                        }
                        BasicText(c.label, Modifier.padding(top = 6.dp), style = text(12f, FontWeight.Normal), maxLines = 2)
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.width(84.dp)) }
            }
        }
    }
}

private const val SIZE_BUTTON_D = 32f      // compact clock button in Font & Colour [ESTIMATED]
private const val PANEL_ACTION_END = 14f
private const val PANEL_COMPACT_H = 140f     // Font & Colour with only the colours (compact clock) [ESTIMATED]
private const val GALLERY_DOT_DIM = 0.35f   // inactive gallery dots [ESTIMATED]
private const val FOCUS_GLYPH = 15f        // link glyph in the Focus capsule (pt)
private const val CHIP_FILL = 0.12f
private const val RIM_TINT = 0.9f          // how much of the card colour the chip rims take (was 0.65)
private const val RIM_TOP_ALPHA = 0.9f     // top of the rim (was 0.6)
private const val RIM_REACH = 0.6f         // share of the chip height the coloured top runs down (was 0.45)
private const val RIM_WIDTH = 2f           // dp (was 1.6)
private val ADD_NEW_BG = Color(0xFF1C1C1E)      // [MEASURED visually] 38.2 s: dark grey sheet
private const val ADD_NEW_FROM = 0.3f           // scale the zoom starts from [MEASURED] 0.45× one frame in
private const val ADD_NEW_ANCHOR = 0.45f        // start centre: this share of the way from the screen centre to the +
private const val ADD_NEW_FADE = 0.15f          // fades in over the first part of the zoom
private const val ADD_NEW_ROW_GAP = 40f
private const val ADD_NEW_ICON = 46f          // [MEASURED] ≈ 44–48 pt category circles
private const val ADD_NEW_CARD_W = 110f       // [MEASURED] three previews per row on 402 pt        // [MEASURED] categories row ≈ 168 pt, Cancel ≈ 72 pt
private const val GALLERY_FADE_FROM = 0.1f   // gallery progress where the chrome starts to show …
private const val GALLERY_FADE_SPAN = 0.45f  // … and is fully there (≈ 0.18 s into the 0.33 s spring)
private const val GALLERY_CARD_TOP = 127f   // [MEASURED] card top at 28.3 s (874 pt screen)
private const val BOX_LINE = 0.55f
private const val OPTIONS_D = 44f            // wallpaper options button [ESTIMATED size]
private const val OPTIONS_END = 48f          // centre at x 332 of 402 [MEASURED 50.0 s]
private const val OPTIONS_BOTTOM = 142f      // centre at y 710 of 874
private const val FOCUS_LIST_H = 180f   // four OptionRows
private const val OPTIONS_MENU_W = 210f
private const val EDIT_BOX_PAD = 14f
private const val EDIT_BOX_CORNER = 22f
// Font & Colour face row [MEASURED user's screenshots 11-30, 920 px = 402 pt]
private const val FACE_TILE_W = 74f
private const val FACE_TILE_H = 59f
private const val FACE_TILE_R = 14f
private const val FACE_PITCH = 95f
private const val FACE_ROW_PAD = 18f
private const val FACE_DIGITS = 33f
private const val FACE_SEL_FILL = 0.22f
private const val FACE_SEL_LINE = 1.5f
private const val FACE_SEL_LINE_A = 0.3f
private const val DIVIDER_A = 0.12f
private const val FONT_SHEET_H = 0.475f    // [MEASURED] panel 453–870 pt at 79.8 s
private const val WIDGET_SHEET_H = 0.55f   // [MEASURED] 390 / 874 at 133 s
private const val PANEL_MIN_H = 400f
private const val PANEL_MAX_SHARE = 0.68f
private const val PANEL_MAX_W = 600f
private const val CONTROL_SHEET_H = 0.88f  // [MEASURED] nearly full height at 161 s

// ── several lock screens ─────────────────────────────────────────────────────────────────────────────────────────

/** The other lock screens left / right of the live card, and the ADD NEW card at the end (lock-wallpaper-editor 33–55 s). */
@Composable
fun GalleryNeighbours(model: NotificationCenterModel, density: Float, screenW: Float, screenH: Float, pitch: Float, homeWall: androidx.compose.ui.graphics.ImageBitmap) {
    val faces = LockStyle.faces
    val cur = LockStyle.current
    val measurer = rememberTextMeasurer()
    val context = LocalContext.current
    // ticks with the minute like the real clock (a preview stuck on the opening minute showed a jump at the switch)
    val now by androidx.compose.runtime.produceState(System.currentTimeMillis() / 60000) {
        while (true) { kotlinx.coroutines.delay(1000L - System.currentTimeMillis() % 1000L); value = System.currentTimeMillis() / 60000 }
    }
    val locale = java.util.Locale.getDefault()
    val timeText = androidx.compose.runtime.remember(now) { java.text.SimpleDateFormat(if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm", locale).format(java.util.Date()) }
    val dateText = androidx.compose.runtime.remember(now) { java.text.SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale).format(java.util.Date()) }
    val dateStyle = androidx.compose.ui.text.TextStyle(fontFamily = io.github.janhurn9400.liquidy.ui.Inter, fontWeight = FontWeight.SemiBold,
        fontSize = NcLayout.dateSize.value.sp, color = Color.White)
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = model.gallery.value.coerceIn(0f, 1f) }) {
        for (j in 0..faces.size) {
            if (j == cur) continue
            val face = faces.getOrNull(j)
            val bmp = androidx.compose.runtime.remember(face?.wallpaper, face?.variant, face?.extend) {
                face?.let { LockWallpapers.bitmap(context, it.wallpaper, it.variant, (screenW / PREVIEW_DIV).toInt(), (screenH / PREVIEW_DIV).toInt(), it.extend) }
            }
            // the face's own glass clock (same mask + shader + its glass setting as the real one) — plain translucent
            // digits switched visibly into the refracting glass when a page turned (user 11-30)
            val clockTop = NcLayout.clockTop.value * density
            val clockW = minOf(screenW - 2 * NcLayout.clockSide.value * density, CLOCK_MAX_W * density)
            val mask = androidx.compose.runtime.remember(timeText, face?.numerals, face?.font, face?.weight, face?.solid, face?.compact, face?.height, screenW, screenH) {
                if (face == null || face.solid || face.compact) null
                else buildGlassClockMask(screenW.toInt(), screenH.toInt(), density, GLASS_BLUR_PT * density) {
                    drawLockClock(timeText, measurer, density, screenW / 2, clockTop, NcLayout.clockHeight.value * density, clockW,
                        font = face.font, weight = face.weight, colour = Color.White, solid = true, heightScale = face.height, numerals = face.numerals)
                }
            }
            val glassShader = androidx.compose.runtime.remember { GlassClockShader() }
            Box(Modifier.fillMaxSize().graphicsLayer {
                val off = (j - cur) - model.galleryPage.value
                alpha = if (kotlin.math.abs(off) > 2.2f) 0f else 1f
                // the neighbours ride along with the current card as it grows back / shrinks: same scale, always one
                // gap beside it — left at their gallery spots they flashed over the growing card (user 11-30)
                val gs = galleryScaleFor(screenH / density)
                val k = model.gallery.value
                val sc = 1f + (gs - 1f) * k
                val gap = pitch - screenW * gs
                scaleX = sc; scaleY = sc
                translationX = -model.galleryPage.value * pitch * k + (j - cur) * (screenW * sc + gap)
                shape = RoundedCornerShape(NcLayout.galleryCorner.value.dp); clip = true
            }) {
                Canvas(Modifier.fillMaxSize()) {
                    if (face == null) {
                        // ADD NEW: a dark card with a + in the middle (54.9 s)
                        drawRect(Color(0xFF1C1C1E))
                        drawCircle(Color.White.copy(alpha = 0.16f), 34.dp.toPx())
                        val r = 12.dp.toPx(); val w = 3.dp.toPx()
                        drawLine(Color.White, Offset(center.x - r, center.y), Offset(center.x + r, center.y), w, StrokeCap.Round)
                        drawLine(Color.White, Offset(center.x, center.y - r), Offset(center.x, center.y + r), w, StrokeCap.Round)
                    } else {
                        val img = bmp ?: homeWall
                        val sc = maxOf(size.width / img.width, size.height / img.height)
                        withTransform({ scale(sc, sc, Offset.Zero) }) { drawImage(img) }
                        // the face's glass is a little lighter than its wallpaper (T-NC.haze) — without it the card turned
                        // brighter the moment it became the current one (user 11-30)
                        drawRect(Color.White.copy(alpha = NcLayout.haze.value))
                        val top = NcLayout.clockTop.value * density
                        // the same time, date and clock width as the face itself: a placeholder "9:41" across the whole
                        // card swapped visibly for the real clock when a page turned (user 11-30)
                        val dl = measurer.measure(dateText, dateStyle)
                        drawDateRow(dl, NcLayout.dateTop.value * density, density, face.compact, timeText, face.font, face.weight, LockStyle.clockColourOf(face.colour), face.numerals)
                        if (mask != null) with(glassShader) {
                            drawGlassClockShader(mask, img, 0f, face.tone, LockStyle.clockColourOf(face.colour), density, wallScale = sc)
                        } else if (!face.compact) drawLockClock(timeText, measurer, density, size.width / 2, top, NcLayout.clockHeight.value * density,
                            clockW, font = face.font, weight = face.weight, colour = LockStyle.clockColourOf(face.colour), solid = face.solid,
                            heightScale = face.height, numerals = face.numerals)
                    }
                }
            }
        }
    }
}

/** Variant name + dots at the bottom (new face 20–26 s, editing an existing one 50 s); a sideways swipe changes it. */
@Composable
fun NewFaceChrome(model: NotificationCenterModel) {
    val names = LockWallpapers.variants(LockStyle.wallpaper)
    if (names.isEmpty()) return
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = model.editFade.value }) {
        BasicText(names[LockStyle.variant.coerceIn(0, names.lastIndex)], Modifier.align(Alignment.BottomCenter)
            .padding(bottom = (NcLayout.variantLabelY.value - 9f).dp), style = text(15f))
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = (NcLayout.variantDotsY.value - 3f).dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            names.indices.forEach { i ->
                Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White.copy(alpha = if (i == LockStyle.variant) 0.95f else 0.35f)))
            }
        }
    }
}

/**
 * "Add" → floating Liquid Glass panel (27.2–27.6 s, M-NC-PAIR): the new lock screen next to the home screen, "Set as
 * Wallpaper Pair" (the home gets the same picture) or "Customise Home Screen" (the home's wallpaper editor).
 */
@Composable
fun BoxWithConstraintsScope.PairDialog(model: NotificationCenterModel, lockWall: androidx.compose.ui.graphics.ImageBitmap,
                                       homeWall: androidx.compose.ui.graphics.ImageBitmap, onCustomiseHome: () -> Unit) {
    val p = { model.pair.value }
    if (p() <= 0f && !model.pairOpen) return
    val context = LocalContext.current
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = p().coerceIn(0f, 1f) }.background(Color.Black.copy(alpha = 0.25f)).tap { model.dismissPair() })
    val inset = NcLayout.panelInset.value.dp
    val h = minOf(maxOf(maxHeight * PAIR_SHARE, PANEL_MIN_H.dp), maxHeight * PANEL_MAX_SHARE)
    // phone previews shrink on short (unfolded) screens so both buttons stay visible
    val phoneW = minOf(PAIR_PHONE_W, (h.value - PAIR_BUTTONS_H) / 2.06f)
    io.github.janhurn9400.liquidy.glass.LiquidGlass(io.github.janhurn9400.liquidy.glass.glassRect(NcLayout.panelCorner.value.dp),
        Modifier.align(Alignment.BottomCenter).padding(start = inset, end = inset, bottom = inset).fillMaxWidth().widthIn(max = PANEL_MAX_W.dp).height(h)
            .graphicsLayer { translationY = (1f - p()) * (size.height + inset.toPx()) }
            .pointerInput(Unit) { detectTapGestures { } },
        thickness = 2f, whiteTint = NcLayout.panelWhite.value, blackTint = NcLayout.panelBlack.value, onWallpaper = true) {
        Column(Modifier.fillMaxSize().padding(top = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // both previews show what "Set as Wallpaper Pair" makes of them: the new picture on the lock screen AND the
                // home (showing the current home picture there promised a pair that wasn't the result, user 11-30)
                listOf(lockWall, lockWall).forEach { img ->
                    Box(Modifier.width(phoneW.dp).height((phoneW * 2.06f).dp).clip(RoundedCornerShape(16.dp))) {
                        Canvas(Modifier.fillMaxSize()) {
                            val sc = maxOf(size.width / img.width, size.height / img.height)
                            withTransform({ scale(sc, sc, Offset.Zero) }) { drawImage(img) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Box(Modifier.fillMaxWidth().padding(horizontal = 48.dp).height(52.dp).glassChip(CircleShape).pullTap(CircleShape) {
                model.finishAdd(context, pairHome = true) { b ->
                    Thread { runCatching { android.app.WallpaperManager.getInstance(context).setBitmap(b, null, true, android.app.WallpaperManager.FLAG_SYSTEM) } }.start()
                }
            }, contentAlignment = Alignment.Center) { BasicText("Set as Wallpaper Pair", style = text(18f, FontWeight.Medium)) }
            Spacer(Modifier.height(18.dp))
            BasicText("Customise Home Screen", Modifier.tap { model.finishAdd(context, pairHome = false) { }; onCustomiseHome() },
                style = text(18f, FontWeight.Medium))
        }
    }
}

private const val PREVIEW_DIV = 3f         // neighbour cards draw a third-size wallpaper
private const val CLOCK_WIDGET_GAP = 12f   // pt kept between the clock box and the widget row when the clock grows
private const val VARIANT_SWIPE = 50f      // dp sideways that change the variant [ESTIMATED]
private const val PAIR_SHARE = 0.49f       // [MEASURED] panel top 448 / 874 pt
private const val PAIR_PHONE_W = 100f      // [MEASURED] two previews ≈ 100 × 206 pt (27.7 s)
private const val PAIR_BUTTONS_H = 180f    // pt the two buttons + gaps need below the previews
