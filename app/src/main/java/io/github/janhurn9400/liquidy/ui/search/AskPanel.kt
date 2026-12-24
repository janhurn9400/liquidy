package io.github.janhurn9400.liquidy.ui.search

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import io.github.janhurn9400.liquidy.R
import io.github.janhurn9400.liquidy.data.assistant.LocalAssistant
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
fun AskPanel(model: HomeModel, onLaunch: (AppEntry, Rect) -> Unit, onVoice: (() -> Unit)? = null) {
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
        val talking = LocalAssistant.turns.isNotEmpty()
        val keyboardH = with(LocalDensity.current) { WindowInsets.ime.getBottom(this).toDp() }
        val answerRoom = (maxHeight - (L.TOP + L.FIELD_H + L.GAP + L.ANSWER_ROOM).dp - keyboardH).coerceAtLeast(L.FIELD_H.dp)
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
                // only the assistant on the phone listens; otherwise the mic is part of the picture, as before
                val listens = onVoice != null && AppSearch.isOnPhone(context, AppSearch.current(context))
                Box(if (listens) Modifier.clickable(none, null) { onVoice?.invoke() } else Modifier) {
                    MicGlyph(L.MIC.dp, if (listens) Color.White else DesignTokens.searchPlaceholderColor)
                }
            }
        }

        // suggested apps
        val rows = AppSearch.suggestionRows
        val apps = if (rows == 0) emptyList() else model.searchSuggestions(PER_ROW * rows)
        if (!typing && talking) Conversation(model, answerRoom,
            Modifier.offset(x = L.SIDE.dp, y = (L.TOP + L.FIELD_H + L.GAP).dp).width(full.dp))
        if (!typing && !talking) Column(Modifier.offset(x = L.SIDE.dp, y = (L.TOP + L.FIELD_H + L.GAP).dp).width(full.dp),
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

/** The assistant's questions and answers, newest at the bottom; below them the installed assistant apps to ask instead. */
@Composable
private fun Conversation(model: HomeModel, maxHeight: Dp, modifier: Modifier) {
    val context = LocalContext.current
    val none = remember { MutableInteractionSource() }
    val scroll = rememberScrollState()
    val turns = LocalAssistant.turns
    val others = remember { AppSearch.others(context).take(1) }
    LaunchedEffect(scroll.maxValue) { scroll.animateScrollTo(scroll.maxValue) }
    Column(modifier.graphicsLayer { alpha = model.askAmount.value.coerceIn(0f, 1f) }, verticalArrangement = Arrangement.spacedBy(L.GAP.dp)) {
        LiquidGlass(
            shape = RoundedRectangle(L.CARD_CORNER.dp),
            thickness = DesignTokens.glassThicknessLarge.value,
            blur = L.BLUR.dp, whiteTint = 0f, blackTint = L.DARK,
            modifier = Modifier.fillMaxWidth().heightIn(max = maxHeight - (L.CHIP_H + L.GAP).dp).clickable(none, null) { },
        ) {
            Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(L.ANSWER_PAD.dp),
                verticalArrangement = Arrangement.spacedBy(L.ANSWER_GAP.dp)) {
                val base = TextStyle(fontFamily = Inter, fontSize = L.ANSWER_SP.sp, color = Color.White)
                turns.forEach { turn ->
                    BasicText(turn.question, style = base.copy(fontSize = L.QUESTION_SP.sp, color = DesignTokens.searchPlaceholderColor))
                    BasicText(
                        when {
                            turn.failed -> stringResource(R.string.assistant_failed)
                            turn.answer.isEmpty() -> stringResource(R.string.assistant_thinking)
                            else -> turn.answer
                        }, style = base,
                    )
                }
            }
        }
        val last = turns.lastOrNull()?.question
        if (last != null) others.forEach { a ->
            LiquidGlass(
                shape = RoundedRectangle((L.CHIP_H / 2).dp),
                thickness = DesignTokens.glassThicknessLarge.value,
                blur = L.BLUR.dp, whiteTint = 0f, blackTint = L.DARK,
                modifier = Modifier.height(L.CHIP_H.dp).clickable(none, null) { AppSearch.ask(context, a, last); model.closeSearch(animated = false) },
            ) {
                BasicText(stringResource(R.string.search_ask, a.label),
                    Modifier.align(Alignment.Center).padding(horizontal = L.CHIP_PAD.dp),
                    style = TextStyle(fontFamily = Inter, fontSize = L.QUESTION_SP.sp, color = Color.White))
            }
        }
    }
}

/**
 * Speaking a question: Android's speech recognizer shows its own sheet, so Liquidy needs no microphone permission.
 * Lives with the home screen, so the result still arrives if the panel was closed meanwhile.
 */
@Composable
fun rememberVoiceQuestion(model: HomeModel): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val said = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!said.isNullOrBlank()) model.askOnPhone(context, said)
    }
    return remember(launcher) {
        {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            runCatching { launcher.launch(intent) }.onFailure { android.util.Log.w("AskPanel", "speech", it) }
        }
    }
}
