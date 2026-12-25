package io.github.janhurn9400.liquidy.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import io.github.janhurn9400.liquidy.data.AppSearch
import io.github.janhurn9400.liquidy.design.ContinuousRoundedShape
import io.github.janhurn9400.liquidy.design.DesignTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val GLYPH = 18f

/**
 * What shows before anything is typed, besides the suggested apps: one shortcut each of the apps most likely meant, and the
 * last searches. Each only when switched on (Settings › Search › Before Searching).
 */
@Composable
internal fun BeforeSearching(model: SearchHost, modifier: Modifier,
    /** How many rows fit between the suggested apps and the keyboard. */
    maxRows: Int,
    /** Behind the rows; darker where the home screen stays sharp. */
    fill: Color = DesignTokens.searchCardFill) {
    val context = LocalContext.current
    remember { AppSearch.load(context) }
    val glyphPx = with(LocalDensity.current) { GLYPH.dp.roundToPx() }
    val wanted = AppSearch.suggestShortcuts
    val apps = if (wanted) model.searchSuggestions(maxRows * 2) else emptyList()
    val found by produceState(emptyList<AppSearch.Hit>(), apps.map { it.key }) {
        value = withContext(Dispatchers.Default) {
            model.searchRepository.shortcutIndex(apps).filter { it.second.isNotBlank() }.distinctBy { it.first.key }.take(maxRows)
                .map { (app, label, info) -> AppSearch.Hit(app, model.searchRepository.shortcut(label, info, glyphPx)) }
        }
    }
    val last = if (AppSearch.showRecent) AppSearch.recent else emptyList()
    // half each when both have something to show
    val shortcuts = if (wanted) found.take(maxOf(maxRows / 2, maxRows - last.size)) else emptyList()
    val recent = last.take(maxRows - shortcuts.size)
    if (shortcuts.isEmpty() && recent.isEmpty()) return
    val none = remember { MutableInteractionSource() }
    Column(modifier.clip(ContinuousRoundedShape(DesignTokens.searchCardCorner.dp)).background(fill)
        .clickable(none, null) { }) {
        shortcuts.forEachIndexed { i, hit ->
            ShortcutRow(hit, i == shortcuts.lastIndex && recent.isEmpty()) {
                model.searchRepository.startShortcut(hit.shortcut, android.graphics.Rect())
                model.closeSearch(animated = false)
            }
        }
        recent.forEachIndexed { i, q -> WebRow(q, q, i == recent.lastIndex) { model.query = q } }
    }
}
