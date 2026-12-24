package io.github.janhurn9400.liquidy.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.R
import io.github.janhurn9400.liquidy.data.AppEntry
import io.github.janhurn9400.liquidy.data.AppShortcut
import io.github.janhurn9400.liquidy.data.NotificationBadges
import io.github.janhurn9400.liquidy.data.NotificationStore
import io.github.janhurn9400.liquidy.data.Tweaks
import io.github.janhurn9400.liquidy.design.DesignTokens
import io.github.janhurn9400.liquidy.glass.GlassSheet
import io.github.janhurn9400.liquidy.glass.SheetRowColor
import io.github.janhurn9400.liquidy.glass.rememberGlassSheetState
import io.github.janhurn9400.liquidy.ui.Inter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What a swipe on an app icon opened (Tweaks): swipe up = [preview], swipe down = the apps kept under it. */
class IconSheetRequest(val key: String, val preview: Boolean)

/** The sheet of a swiped icon. [done] is called once it has slid out. */
@Composable
fun IconSheet(model: HomeModel, request: IconSheetRequest, onOpen: (AppEntry) -> Unit, done: () -> Unit) {
    val app = model.apps[request.key] ?: return
    val sheet = rememberGlassSheetState()
    LaunchedEffect(request) { sheet.open() }
    fun close(then: () -> Unit = {}) = sheet.close { done(); then() }
    androidx.activity.compose.BackHandler { close() }
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // takes every touch next to the sheet: a tap there closes it
        Canvas(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { close() }) {
            drawRect(Color.Black.copy(alpha = DesignTokens.TWEAK_SHEET_DIM * sheet.progress.value))
        }
        GlassSheet(sheet, app.label, heightShare = DesignTokens.TWEAK_SHEET_SHARE, onClose = { close() }) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                if (request.preview) Preview(model, app, density = density, open = { close { onOpen(app) } }, close = { close() })
                else MoreApps(model, app) { other -> close { onOpen(other) } }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ColumnScope.Preview(model: HomeModel, app: AppEntry, density: Float, open: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    // a locked app shows nothing of itself until it is unlocked by opening it
    val locked = model.needsUnlock(app)
    if (!locked) {
        LaunchedEffect(app.key) { NotificationStore.ensureBound(context) }
        val notes = NotificationStore.items.filter { it.pkg == app.component.packageName && it.user == app.user }.take(PREVIEW_NOTES)
        Header(stringResource(R.string.settings_notifications))
        when {
            !NotificationBadges.hasAccess(context) -> SheetRow(stringResource(R.string.tweaks_preview_access)) {
                close(); NotificationBadges.requestAccess(context)
            }
            notes.isEmpty() -> Note(stringResource(R.string.tweaks_preview_none))
            else -> notes.forEach { n ->
                SheetRow(n.title?.toString() ?: n.appLabel, n.text?.toString()) { close(); NotificationStore.open(context, n) }
            }
        }
        var shortcuts by remember(app.key) { mutableStateOf(emptyList<AppShortcut>()) }
        LaunchedEffect(app.key) {
            shortcuts = withContext(Dispatchers.Default) { model.shortcutsOf(app, (DesignTokens.ctxGlyph.value * density).toInt()) }
        }
        if (shortcuts.isNotEmpty()) {
            Header(stringResource(R.string.tweaks_preview_shortcuts))
            shortcuts.forEach { s -> SheetRow(s.label) { close(); model.runShortcut(app, s) } }
        }
    }
    Spacer(Modifier.height(16.dp))
    SheetRow(stringResource(R.string.tweaks_preview_open, app.label), onClick = open)
}

@Composable
private fun ColumnScope.MoreApps(model: HomeModel, app: AppEntry, onOpen: (AppEntry) -> Unit) {
    val context = LocalContext.current
    var choosing by remember(app.key) { mutableStateOf(false) }
    val under = Tweaks.under(app.key)
    if (!choosing) {
        val apps = under.mapNotNull { model.apps[it] }
        if (apps.isEmpty()) Note(stringResource(R.string.tweaks_more_empty))
        apps.forEach { other -> AppRow(model, other) { onOpen(other) } }
        Spacer(Modifier.height(16.dp))
        SheetRow(stringResource(R.string.tweaks_more_choose)) { choosing = true }
    } else {
        SheetRow(stringResource(R.string.done)) { choosing = false }
        Spacer(Modifier.height(16.dp))
        model.apps.values.filter { it.key != app.key }.sortedBy { it.label.lowercase() }.forEach { other ->
            AppRow(model, other, checked = other.key in under) {
                Tweaks.setUnder(context, app.key, if (other.key in under) under - other.key else under + other.key)
            }
        }
    }
}

@Composable
private fun AppRow(model: HomeModel, app: AppEntry, checked: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(ROW_CORNER.dp)).background(SheetRowColor)
        .clickable(remember { MutableInteractionSource() }, null, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.Image(app.icon, null, Modifier.size(36.dp).clip(RoundedCornerShape(9.dp)))
        Spacer(Modifier.width(12.dp))
        BasicText(app.label, Modifier.weight(1f), style = TITLE, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (checked) BasicText("✓", style = TITLE)
    }
}

@Composable
private fun SheetRow(title: String, sub: String? = null, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(ROW_CORNER.dp)).background(SheetRowColor)
        .clickable(remember { MutableInteractionSource() }, null, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp)) {
        BasicText(title, style = TITLE, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!sub.isNullOrBlank()) BasicText(sub, style = SUB, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Header(text: String) = BasicText(text, Modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp), style = SUB)

@Composable
private fun Note(text: String) = BasicText(text, Modifier.padding(start = 4.dp, bottom = 6.dp), style = SUB)

private const val PREVIEW_NOTES = 5
private const val ROW_CORNER = 16
private val TITLE get() = TextStyle(fontFamily = Inter, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Color.White)
private val SUB get() = TextStyle(fontFamily = Inter, fontSize = 14.sp, color = Color.White.copy(alpha = 0.7f))
