package io.github.janhurn9400.liquidy.ui.notifications

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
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
import io.github.janhurn9400.liquidy.ui.notifications.LockControls.drawControlGlyph

private fun text(sp: Float, w: FontWeight = FontWeight.SemiBold, c: Color = Color.White) =
    TextStyle(fontFamily = Inter, fontWeight = w, fontSize = sp.sp, color = c, textAlign = TextAlign.Center)

private fun Modifier.tap(onTap: () -> Unit) = pointerInput(onTap) { detectTapGestures { onTap() } }

/** Gallery (long press): title above the card, "Customise" and "+" below it (T-NC.customise… / galleryPlus…). */
@Composable
fun GalleryChrome(model: NotificationCenterModel, screenWpt: Float, maxHeightPt: Float, onAdd: () -> Unit) {
    val g = { model.gallery.value }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = g().coerceIn(0f, 1f) }) {
        // title above the card: 31 pt above its top on the measured phone (96 vs 127 pt), kept that way on other heights
        val cardTop = maxHeightPt * (1f - NcLayout.galleryScale.value) / 2f
        val titleY = cardTop - (GALLERY_CARD_TOP - NcLayout.galleryTitleY.value)
        BasicText("LOCK SCREEN", Modifier.fillMaxWidth().offset(y = (titleY - 9f).dp),
            style = text(13f, FontWeight.SemiBold, Color.White.copy(alpha = 0.85f)))
        val bottom = (NcLayout.customiseY.value - NcLayout.customiseH.value / 2).dp
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = bottom)
            .size(NcLayout.customiseW.value.dp, NcLayout.customiseH.value.dp).clip(CircleShape)
            .background(Color.White.copy(alpha = CHIP_FILL)).tap { if (model.gallery.value > 0.5f) model.customise() },
            contentAlignment = Alignment.Center) { BasicText("Customise", style = text(17f)) }
        // "+" right of it (x measured on a 402 pt screen → kept relative to the centre)
        val plusD = NcLayout.galleryPlus.value
        Box(Modifier.align(Alignment.BottomCenter)
            .offset(x = (NcLayout.galleryPlusX.value - 201f).dp, y = -(NcLayout.customiseY.value - plusD / 2).dp)
            .size(plusD.dp).clip(CircleShape).background(Color.White.copy(alpha = CHIP_FILL))
            .tap { if (model.gallery.value > 0.5f) onAdd() }) {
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
    Box(Modifier.fillMaxSize()) {
        val y = (NcLayout.editTopBtnY.value - 16f).dp
        Box(Modifier.padding(start = 20.dp).offset(y = y).height(32.dp).clip(CircleShape).background(Color.White.copy(alpha = CHIP_FILL))
            .tap { model.finishEdit(false, context) }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            BasicText("Cancel", style = text(15f))
        }
        Box(Modifier.align(Alignment.TopEnd).padding(end = 20.dp).offset(y = y).height(32.dp).clip(CircleShape)
            .background(Color.White.copy(alpha = CHIP_FILL)).tap { model.finishEdit(true, context) }.padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center) { BasicText("Done", style = text(15f)) }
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

// ── sheets ─────────────────────────────────────────────────────────────────────────────────────────────────────────

@Composable
fun BoxWithConstraintsScope.LockSheets(model: NotificationCenterModel) {
    val font = rememberGlassSheetState()
    val widgets = rememberGlassSheetState()
    val controls = rememberGlassSheetState()
    LaunchedEffect(model.sheet) {
        if (model.sheet == "font") font.open() else if (font.visible) font.close()
        if (model.sheet == "widgets") widgets.open() else if (widgets.visible) widgets.close()
        if (model.sheet == "left" || model.sheet == "right") controls.open() else if (controls.visible) controls.close()
    }
    GlassSheet(font, "Font & Colour", heightShare = FONT_SHEET_H, onClose = { model.sheet = null }) { FontColour() }
    GlassSheet(widgets, "Add Widgets", heightShare = WIDGET_SHEET_H, onClose = { model.sheet = null }) { AddWidgets(model) }
    GlassSheet(controls, "Controls", heightShare = CONTROL_SHEET_H, onClose = { model.sheet = null }) { ChooseControl(model) }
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
                Box(Modifier.size(NcLayout.fontTile.value.dp).clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = if (sel) 0.22f else 0.08f)).tap { LockStyle.font = i }) {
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
        IosSlider(LockStyle.weight) { LockStyle.weight = it }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(
            (NcLayout.colourPitch.value - NcLayout.colourDot.value).dp)) {
            LockStyle.PALETTE.forEachIndexed { i, c ->
                val sel = LockStyle.colour == i
                Box(Modifier.size((NcLayout.colourDot.value + 8f).dp).tap { LockStyle.colour = i }, contentAlignment = Alignment.Center) {
                    if (sel) Box(Modifier.fillMaxSize().border(2.dp, Color.White, CircleShape))
                    Box(Modifier.size(NcLayout.colourDot.value.dp).clip(CircleShape).background(c))
                }
            }
        }
        if (LockStyle.colour != 0) IosSlider(LockStyle.tone) { LockStyle.tone = it }
        // Glass | Solid
        Row(Modifier.fillMaxWidth().height(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).padding(3.dp)) {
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
private fun IosSlider(value: Float, onChange: (Float) -> Unit) {
    Box(Modifier.fillMaxWidth().height(30.dp).pointerInput(Unit) {
        detectTapGestures { onChange((it.x / size.width).coerceIn(0f, 1f)) }
    }.pointerInput(Unit) {
        detectDragGestures { c, _ -> onChange((c.position.x / size.width).coerceIn(0f, 1f)) }
    }) {
        Canvas(Modifier.fillMaxSize()) {
            val h = 6.dp.toPx(); val y = size.height / 2; val knob = 13.dp.toPx()
            val x = knob + (size.width - 2 * knob) * value
            drawLine(Color.White.copy(alpha = 0.2f), Offset(knob, y), Offset(size.width - knob, y), h, StrokeCap.Round)
            drawLine(Color.White.copy(alpha = 0.85f), Offset(knob, y), Offset(x, y), h, StrokeCap.Round)
            drawCircle(Color.White, knob, Offset(x, y))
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

private const val CHIP_FILL = 0.2f
private const val GALLERY_CARD_TOP = 127f   // [MEASURED] card top at 28.3 s (874 pt screen)
private const val BOX_LINE = 0.55f
private const val EDIT_BOX_PAD = 14f
private const val EDIT_BOX_CORNER = 22f
private const val FONT_SHEET_H = 0.52f     // [MEASURED] sheet top 456 / 874 pt at 79.5 s
private const val WIDGET_SHEET_H = 0.55f   // [MEASURED] 390 / 874 at 133 s
private const val CONTROL_SHEET_H = 0.88f  // [MEASURED] nearly full height at 161 s
