package io.github.janhurn9400.liquidy.ui.notifications

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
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
private fun Modifier.glassChip(shape: androidx.compose.ui.graphics.Shape) = this.clip(shape).drawBehind {
    val o = shape.createOutline(size, layoutDirection, this)
    drawOutline(o, Color.White.copy(alpha = CHIP_FILL))
    drawOutline(o, androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.White.copy(alpha = 0.5f), 0.45f to Color.White.copy(alpha = 0.08f),
        1f to Color.White.copy(alpha = 0.28f)), style = androidx.compose.ui.graphics.drawscope.Stroke(1.6f * density))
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
fun GalleryChrome(model: NotificationCenterModel, screenWpt: Float, maxHeightPt: Float, onAdd: () -> Unit) {
    // fades in where it is while the card shrinks, done after ≈ 0.18 s (M-NC-CHROME; gallery spring is slower)
    val g = { ((model.gallery.value - GALLERY_FADE_FROM) / GALLERY_FADE_SPAN).coerceIn(0f, 1f) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = g() * (1f - model.addNew.value) }) {
        // title above the card: 31 pt above its top on the measured phone (96 vs 127 pt), kept that way on other heights
        val cardTop = maxHeightPt * (1f - NcLayout.galleryScale.value) / 2f
        val titleY = cardTop - (GALLERY_CARD_TOP - NcLayout.galleryTitleY.value)
        BasicText("LOCK SCREEN", Modifier.fillMaxWidth().offset(y = (titleY - 9f).dp),
            style = text(13f, FontWeight.SemiBold, Color.White.copy(alpha = 0.85f)))
        val bottom = (NcLayout.customiseY.value - NcLayout.customiseH.value / 2).dp
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = bottom)
            .size(NcLayout.customiseW.value.dp, NcLayout.customiseH.value.dp).pullTap(CircleShape) { if (model.gallery.value > 0.5f) model.customise() }.glassChip(CircleShape),
            contentAlignment = Alignment.Center) { BasicText("Customise", style = text(17f)) }
        // "+" right of it (x measured on a 402 pt screen → kept relative to the centre)
        val plusD = NcLayout.galleryPlus.value
        Box(Modifier.align(Alignment.BottomCenter)
            .offset(x = (NcLayout.galleryPlusX.value - 201f).dp, y = -(NcLayout.customiseY.value - plusD / 2).dp)
            .size(plusD.dp).pullTap(CircleShape) { if (model.gallery.value > 0.5f) onAdd() }.glassChip(CircleShape)) {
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
fun EditChrome(model: NotificationCenterModel, clockBottomPt: Float, widgetsTopPt: Float) {
    val context = LocalContext.current
    // Cancel / Done / boxes fade in where they are (M-NC-CHROME)
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = model.editFade.value }) {
        val y = (NcLayout.editTopBtnY.value - 17f).dp
        GlassCapsule("Cancel", Modifier.padding(start = 20.dp).offset(y = y)) { model.finishEdit(false, context) }
        GlassCapsule("Done", Modifier.align(Alignment.TopEnd).padding(end = 20.dp).offset(y = y)) { model.finishEdit(true, context) }
        // clock box
        val side = NcLayout.editBoxSide.value.dp
        Box(Modifier.padding(horizontal = side).offset(y = NcLayout.editBoxTop.value.dp).fillMaxWidth()
            .height((clockBottomPt + EDIT_BOX_PAD - NcLayout.editBoxTop.value).dp)
            .border(1.5.dp, Color.White.copy(alpha = BOX_LINE), RoundedCornerShape(EDIT_BOX_CORNER.dp))
            .tap { model.sheet = "font" })
        // widget box (when empty: "+ ADD WIDGETS"; with widgets the row itself shows − badges and taps open the sheet too)
        if (LockStyle.widgets.isEmpty()) {
            Box(Modifier.padding(horizontal = side).offset(y = widgetsTopPt.dp).fillMaxWidth().height(NcLayout.widgetSmall.value.dp)
                .clip(RoundedCornerShape(EDIT_BOX_CORNER.dp)).background(Color.White.copy(alpha = 0.08f))
                .border(1.5.dp, Color.White.copy(alpha = BOX_LINE), RoundedCornerShape(EDIT_BOX_CORNER.dp))
                .tap { model.sheet = "widgets" }, contentAlignment = Alignment.Center) {
                BasicText("⊕  ADD WIDGETS", style = text(13f, FontWeight.Bold, Color.White.copy(alpha = 0.9f)))
            }
        }
    }
}

/** The widgets under the clock; in the edit view each gets a − badge and the row opens Add Widgets. */
@Composable
fun LockWidgetRow(model: NotificationCenterModel, topPt: Float) {
    val ids = LockStyle.widgets
    if (ids.isEmpty()) return
    Row(Modifier.fillMaxWidth().offset(y = topPt.dp).then(if (model.editing) Modifier.tap { model.sheet = "widgets" } else Modifier),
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
            translationX = (px - wPt / 2) * density * (1f - t)
            translationY = (py - hPt / 2) * density * (1f - t)
            alpha = (t / ADD_NEW_FADE).coerceIn(0f, 1f)
            shape = RoundedCornerShape(NcLayout.panelCorner.value.dp); clip = true
        }.background(ADD_NEW_BG).pointerInput(Unit) { detectTapGestures { } }) {
        Column(Modifier.fillMaxSize()
            .padding(top = 20.dp)) {
            Box(Modifier.padding(start = 20.dp).height(34.dp).glassChip(CircleShape).tap { model.closeAddNew() }.padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center) { BasicText("Cancel", style = text(16f)) }
            Spacer(Modifier.height(ADD_NEW_ROW_GAP.dp))
            // categories: a compact left-aligned row of colourful round icons (38.2 s)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                listOf("Photos", "Colour", "Gradient", "Pair").forEach { label ->
                    Column(Modifier.width(56.dp).tap { onPick() }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(ADD_NEW_ICON.dp).clip(CircleShape).background(Color(0xFF2C2C2E)), contentAlignment = Alignment.Center) {
                            Canvas(Modifier.size((ADD_NEW_ICON * 0.62f).dp)) { drawCategory(label) }
                        }
                        BasicText(label, Modifier.padding(top = 6.dp), style = text(12f, FontWeight.Normal))
                    }
                }
            }
            BasicText("Featured", Modifier.padding(start = 20.dp, top = 28.dp), style = text(22f, FontWeight.Bold).copy(textAlign = TextAlign.Start))
            // Featured: lock-screen previews (tall cards with a small clock) in rows of three (38.2 s); picking one gives the
            // Notification Center its own wallpaper (the home's stays as it is)
            val context = LocalContext.current
            val homeWall = io.github.janhurn9400.liquidy.ui.home.LocalWallpaper.current
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LockWallpapers.all.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { preset ->
                            val sel = LockStyle.wallpaper == preset.id
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.width(ADD_NEW_CARD_W.dp).height((ADD_NEW_CARD_W * 2.1f).dp).clip(RoundedCornerShape(14.dp))
                                    .then(if (sel) Modifier.border(2.5.dp, Color.White, RoundedCornerShape(14.dp)) else Modifier)
                                    .tap { LockStyle.wallpaper = preset.id; LockStyle.save(context); model.closeAddNew() }) {
                                    Canvas(Modifier.fillMaxSize()) {
                                        if (preset.id == "home") homeWall?.let { img ->
                                            // the home wallpaper, scaled to fill the card
                                            val sc = maxOf(size.width / img.width, size.height / img.height)
                                            withTransform({ scale(sc, sc, Offset.Zero) }) { drawImage(img) }
                                        } else with(LockWallpapers) { drawPreset(preset.id) }
                                        val h = size.height * 0.27f   // tall clock in the top third like the previews at 38.2 s
                                        val w = glassClockWidth("9:41", h, density)
                                        drawGlassClock("9:41", Offset((size.width - w) / 2, size.height * 0.1f), h, density, body = 1f)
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
    LaunchedEffect(model.sheet) {
        if (model.sheet == "left" || model.sheet == "right") controls.open() else if (controls.visible) controls.close()
    }
    // Font & Colour and Add Widgets: floating clear Liquid Glass panels (79.8 / 133 s); the controls gallery is a dark
    // full-height sheet (161 s)
    FloatingPanel(model, "font", "Font & Colour", FONT_SHEET_H) { FontColour() }
    FloatingPanel(model, "widgets", "Add Widgets", WIDGET_SHEET_H) { AddWidgets(model) }
    GlassSheet(controls, "Controls", heightShare = CONTROL_SHEET_H, onClose = { model.sheet = null }) { ChooseControl(model) }
}

@Composable
private fun BoxWithConstraintsScope.FloatingPanel(model: NotificationCenterModel, key: String, title: String, heightShare: Float,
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
    val h = minOf(maxOf(maxHeight * heightShare, PANEL_MIN_H.dp), maxHeight * PANEL_MAX_SHARE)
    // tap beside the panel closes it (the original has no ×)
    Box(Modifier.fillMaxSize().tap { model.sheet = null })
    io.github.janhurn9400.liquidy.glass.LiquidGlass(io.github.janhurn9400.liquidy.glass.glassRect(NcLayout.panelCorner.value.dp),
        Modifier.align(Alignment.BottomCenter).padding(start = inset, end = inset, bottom = inset).fillMaxWidth().widthIn(max = PANEL_MAX_W.dp).height(h)
            .graphicsLayer { translationY = (1f - p.value) * (size.height + inset.toPx()) }
            .pointerInput(Unit) { detectTapGestures { } },
        thickness = 2f, whiteTint = NcLayout.panelWhite.value, blackTint = NcLayout.panelBlack.value, onWallpaper = true) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(58.dp), contentAlignment = Alignment.Center) { BasicText(title, style = text(17f)) }
            content()
        }
    }
}

@Composable
private fun FontColour() {
    val measurer = rememberTextMeasurer()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // font tiles: "12" in each face (79.5 s)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            for (i in 0 until LockStyle.FONTS) {
                val sel = LockStyle.font == i
                // selected: dark rounded square with a light outline; others bare [MEASURED 79.8 s crop]
                val tileShape = RoundedCornerShape(16.dp)
                Box(Modifier.size(NcLayout.fontTile.value.dp).clip(tileShape)
                    .then(if (sel) Modifier.background(Color.Black.copy(alpha = 0.28f)).border(2.dp, Color.White.copy(alpha = 0.35f), tileShape) else Modifier)
                    .tap { LockStyle.font = i }) {
                    Canvas(Modifier.fillMaxSize()) {
                        // every face about half the tile tall (the wide one scales from the tall height)
                        val shown = size.height * 0.5f
                        val h = if (i == 1) shown * NcLayout.clockHeight.value / NcLayout.wideH.value else shown
                        drawLockClock("12", measurer, density, center.x, (size.height - shown) / 2, h, size.width * 0.8f,
                            font = i, colour = Color.White, solid = LockStyle.solid)
                    }
                }
            }
        }
        IosSlider(LockStyle.weight, wedge = true) { LockStyle.weight = it }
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
        IosSlider(LockStyle.tone) { LockStyle.tone = it }
        // Glass | Solid: no track, the chosen one sits on a light capsule [MEASURED 79.8 s crop]
        Row(Modifier.fillMaxWidth().padding(horizontal = 40.dp).height(40.dp)) {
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
            val y = size.height / 2; val kw = 26.dp.toPx(); val kh = 17.dp.toPx()
            val x0 = kw / 2; val x1 = size.width - kw / 2
            val x = x0 + (x1 - x0) * value
            if (wedge) {
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(x0, y - 0.6.dp.toPx()); lineTo(x1, y - 3.dp.toPx()); lineTo(x1, y + 3.dp.toPx()); lineTo(x0, y + 0.6.dp.toPx()); close()
                }
                drawPath(path, Color.White.copy(alpha = 0.55f))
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
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)) {
        LockControls.all.chunked(4).forEach { row ->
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

private const val CHIP_FILL = 0.12f
private val ADD_NEW_BG = Color(0xFF1C1C1E)      // [MEASURED visually] 38.2 s: dark grey sheet
private const val ADD_NEW_FROM = 0.15f          // scale the zoom starts from (≈ the + size)
private const val ADD_NEW_FADE = 0.15f          // fades in over the first part of the zoom
private const val ADD_NEW_ROW_GAP = 40f
private const val ADD_NEW_ICON = 46f          // [MEASURED] ≈ 44–48 pt category circles
private const val ADD_NEW_CARD_W = 110f       // [MEASURED] three previews per row on 402 pt        // [MEASURED] categories row ≈ 168 pt, Cancel ≈ 72 pt
private const val GALLERY_FADE_FROM = 0.1f   // gallery progress where the chrome starts to show …
private const val GALLERY_FADE_SPAN = 0.45f  // … and is fully there (≈ 0.18 s into the 0.33 s spring)
private const val GALLERY_CARD_TOP = 127f   // [MEASURED] card top at 28.3 s (874 pt screen)
private const val BOX_LINE = 0.55f
private const val EDIT_BOX_PAD = 14f
private const val EDIT_BOX_CORNER = 22f
private const val FONT_SHEET_H = 0.475f    // [MEASURED] panel 453–870 pt at 79.8 s
private const val WIDGET_SHEET_H = 0.55f   // [MEASURED] 390 / 874 at 133 s
private const val PANEL_MIN_H = 400f
private const val PANEL_MAX_SHARE = 0.68f
private const val PANEL_MAX_W = 600f
private const val CONTROL_SHEET_H = 0.88f  // [MEASURED] nearly full height at 161 s
