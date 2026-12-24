package io.github.janhurn9400.liquidy.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.data.AppEntry
import io.github.janhurn9400.liquidy.data.AppSearch
import io.github.janhurn9400.liquidy.design.AskLayout as L
import com.kyant.shapes.RoundedRectangle
import io.github.janhurn9400.liquidy.design.DesignTokens
import io.github.janhurn9400.liquidy.glass.LiquidGlass
import io.github.janhurn9400.liquidy.ui.Inter
import io.github.janhurn9400.liquidy.ui.home.HomeModel
import io.github.janhurn9400.liquidy.ui.home.MicGlyph

private const val PER_ROW = 4

/**
 * "Search or Ask": a dark glass field that grows out of the island at the top, the suggested apps in a card below it, and the
 * keyboard. The home screen stays sharp behind it; only typing darkens it, under the results. A tap beside it, a swipe up,
 * Back or Home closes it.
 */
@Composable
fun AskPanel(model: HomeModel, onLaunch: (AppEntry, Rect) -> Unit) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val focus = remember { FocusRequester() }
    val none = remember { MutableInteractionSource() }
    fun launch(app: AppEntry, bounds: Rect) { onLaunch(app, bounds); model.closeSearch(animated = false) }

    LaunchedEffect(model.askOpen) {
        if (model.askOpen) { androidx.compose.runtime.withFrameNanos { }; focus.requestFocus(); keyboard?.show() }
        else { focusManager.clearFocus(); keyboard?.hide() }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                var up = 0f
                detectVerticalDragGestures(onDragStart = { up = 0f }) { change, dy ->
                    change.consume()
                    up -= dy
                    if (up > L.SWIPE_CLOSE.dp.toPx() && model.askOpen) model.closeSearch()
                }
            }
            .then(if (model.askOpen) Modifier.clickable(none, null) { model.closeSearch() } else Modifier),
    ) {
        val full = maxWidth.value - 2 * L.SIDE
        val typing = model.query.isNotBlank()
        if (typing) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = model.askAmount.value.coerceIn(0f, 1f) }
                .background(Color.Black.copy(alpha = L.RESULTS_DIM)))
            UniversalResults(model, Modifier, true, ::launch, top = L.TOP + L.FIELD_H + L.GAP)
        }

        // the field: from the island's size to the full width
        val a = model.askAmount.value
        val w = L.FROM_W + (full - L.FROM_W) * a.coerceAtLeast(0f)
        val h = L.FROM_H + (L.FIELD_H - L.FROM_H) * a.coerceAtLeast(0f)
        LiquidGlass(
            shape = RoundedRectangle(minOf(L.FIELD_CORNER, h / 2).dp),
            thickness = DesignTokens.glassThicknessLarge.value,
            blur = L.BLUR.dp, whiteTint = 0f, blackTint = L.DARK,
            modifier = Modifier.offset(x = (L.SIDE + (full - w) / 2).dp, y = L.TOP.dp).size(w.dp, h.dp)
                .graphicsLayer { alpha = (model.askAmount.value * 3f).coerceIn(0f, 1f) }
                .clickable(none, null) { },
        ) {
            Row(
                Modifier.fillMaxWidth().offset(y = (L.FIELD_TEXT_Y - L.FIELD_H / 2).dp).padding(horizontal = L.FIELD_INSET.dp)
                    .align(Alignment.Center)
                    .graphicsLayer { alpha = ((model.askAmount.value - 0.5f) * 2f).coerceIn(0f, 1f) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val style = TextStyle(fontFamily = Inter, fontSize = L.FIELD_TEXT_SP.sp, color = Color.White)
                Box(Modifier.weight(1f)) {
                    if (model.query.isEmpty()) BasicText(searchPlaceholder(), style = style.copy(color = DesignTokens.searchPlaceholderColor), maxLines = 1)
                    BasicTextField(
                        value = model.query, onValueChange = { model.query = it }, singleLine = true, textStyle = style,
                        cursorBrush = SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submitSearch(context, model, onLaunch) }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }
                Spacer(Modifier.width(L.MIC_GAP.dp)) // long typed text stops short of the mic
                MicGlyph(L.MIC.dp, DesignTokens.searchPlaceholderColor)
            }
        }

        // suggested apps
        val rows = AppSearch.suggestionRows
        val apps = if (rows == 0) emptyList() else model.searchSuggestions(PER_ROW * rows)
        if (!typing) Column(Modifier.offset(x = L.SIDE.dp, y = (L.TOP + L.FIELD_H + L.GAP).dp).width(full.dp),
            verticalArrangement = Arrangement.spacedBy(L.GAP.dp)) {
          if (apps.isNotEmpty()) {
            val lines = apps.chunked(PER_ROW)
            LiquidGlass(
                shape = RoundedRectangle(L.CARD_CORNER.dp),
                thickness = DesignTokens.glassThicknessLarge.value,
                blur = L.BLUR.dp, whiteTint = 0f, blackTint = L.DARK,
                modifier = Modifier.fillMaxWidth()
                    .graphicsLayer {
                        val p = ((model.askAmount.value - 0.25f) / 0.75f).coerceAtLeast(0f)
                        alpha = p.coerceIn(0f, 1f)
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        scaleX = 0.85f + 0.15f * p; scaleY = 0.85f + 0.15f * p
                    }
                    .clickable(none, null) { },
            ) {
                Column(Modifier.fillMaxWidth().padding(vertical = L.CARD_PAD.dp), verticalArrangement = Arrangement.spacedBy(L.CARD_ROW_GAP.dp)) {
                    lines.forEach { line ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            line.forEach { app -> SearchAppCell(app) { b -> launch(app, b) } }
                            repeat(PER_ROW - line.size) { Spacer(Modifier.width(DesignTokens.labelWidth.dp).height(1.dp)) }
                        }
                    }
                }
            }
        }
          BeforeSearching(model, Modifier.fillMaxWidth().graphicsLayer { alpha = model.askAmount.value.coerceIn(0f, 1f) },
              maxRows = if (apps.size > PER_ROW) 2 else 4, fill = Color.Black.copy(alpha = L.DARK))
        }
    }
}
