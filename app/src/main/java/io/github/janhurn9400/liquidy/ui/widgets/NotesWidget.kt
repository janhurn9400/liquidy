package io.github.janhurn9400.liquidy.ui.widgets

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.R
import io.github.janhurn9400.liquidy.design.NotesLayout as L
import io.github.janhurn9400.liquidy.ui.Inter
import org.json.JSONArray
import org.json.JSONObject

/** The launcher's own notes (Android has no shared notes app). Stored in the app's preferences, newest first. */
object NotesStore {
    data class Note(val id: Long, val text: String, val changed: Long) {
        val title get() = text.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        /** What follows the title, on one line. */
        val preview get() = text.lines().dropWhile { it.isBlank() }.drop(1).filter { it.isNotBlank() }.joinToString(" ") { it.trim() }
    }

    var items by mutableStateOf<List<Note>>(emptyList())
        private set
    private var loaded = false
    var sheetOpen by mutableStateOf(false)

    fun load(c: Context) {
        if (loaded) return
        loaded = true
        items = runCatching {
            val a = JSONArray(c.getSharedPreferences("notes", Context.MODE_PRIVATE).getString("items", "[]"))
            List(a.length()) { a.getJSONObject(it).let { o -> Note(o.getLong("id"), o.getString("t"), o.optLong("at")) } }
        }.getOrDefault(emptyList())
    }

    private fun save(c: Context) {
        val a = JSONArray(); items.forEach { a.put(JSONObject().put("id", it.id).put("t", it.text).put("at", it.changed)) }
        c.getSharedPreferences("notes", Context.MODE_PRIVATE).edit().putString("items", a.toString()).apply()
    }

    /** Writes [text] to the note [id] (null = a new one) and moves it to the top; an emptied note is deleted. */
    fun put(c: Context, id: Long?, text: String, now: Long = System.currentTimeMillis()): Long? {
        load(c)
        val old = items.firstOrNull { it.id == id }
        if (text.isBlank()) { if (old != null) remove(c, old.id); return null }
        if (old?.text == text) return old.id
        val note = Note(old?.id ?: maxOf(now, (items.maxOfOrNull { it.id } ?: 0) + 1), text, now)
        items = listOf(note) + items.filter { it.id != note.id }; save(c)
        return note.id
    }

    fun remove(c: Context, id: Long) { items = items.filter { it.id != id }; save(c) }
}

private fun style(size: Float, colour: Color = Color.White, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Inter, fontSize = size.sp, color = colour, fontWeight = weight)

/** Widget: the latest note (small), or the latest few as a list (wide, large). */
@Composable
internal fun NotesWidget(cols: Int, rows: Int, modifier: Modifier) {
    val context = LocalContext.current
    remember { NotesStore.load(context) }
    val notes = NotesStore.items
    Column(modifier.background(widgetBackground(L.background)).padding(horizontal = L.pad.dp, vertical = L.padV.dp)) {
        BasicText(stringResource(R.string.widget_notes), style = style(L.head, L.accent, FontWeight.SemiBold))
        Spacer(Modifier.height(L.gap.dp))
        if (notes.isEmpty()) BasicText(stringResource(R.string.notes_none), style = style(L.body, L.grey))
        else if (cols < 4 && rows < 4) {
            BasicText(notes[0].title, style = style(L.title, weight = FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            BasicText(notes[0].preview, style = style(L.body, L.grey), maxLines = 3, overflow = TextOverflow.Ellipsis)
        } else notes.take(if (rows >= 4) L.listLarge else L.listWide).forEach { n ->
            BasicText(n.title, style = style(L.title, weight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (rows >= 4) BasicText(n.preview.ifEmpty { " " }, style = style(L.body, L.grey), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(L.gap.dp))
        }
    }
}

/** The list of notes and, after picking one or "New", the page to write on. */
@Composable
fun NotesSheet(amount: () -> Float, onClose: () -> Unit) {
    val context = LocalContext.current
    remember { NotesStore.load(context) }
    var editing by remember { mutableStateOf(false) }
    var id by remember { mutableStateOf<Long?>(null) }
    var text by remember { mutableStateOf("") }
    val noRipple = remember { MutableInteractionSource() }
    fun open(n: NotesStore.Note?) { id = n?.id; text = n?.text.orEmpty(); editing = true }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = amount().coerceIn(0f, 1f) }.background(Color.Black.copy(alpha = 0.35f))
        .clickable(noRipple, null, onClick = onClose).windowInsetsPadding(WindowInsets.ime), contentAlignment = Alignment.Center) {
        Column(Modifier.width(L.sheetW.dp).height(L.sheetH.dp)
            .graphicsLayer { val k = 0.92f + 0.08f * amount(); scaleX = k; scaleY = k }
            .clip(RoundedCornerShape(L.sheetCorner.dp)).background(L.background).clickable(noRipple, null) { }.padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (editing) BasicText("‹ " + stringResource(R.string.widget_notes), Modifier.weight(1f).clickable(noRipple, null) { editing = false },
                    style = style(L.link, L.accent))
                else BasicText(stringResource(R.string.widget_notes), Modifier.weight(1f), style = style(L.sheetTitle, L.accent, FontWeight.Bold))
                BasicText(stringResource(if (editing) R.string.notes_delete else R.string.notes_new), Modifier.clickable(noRipple, null) {
                    if (!editing) open(null) else { id?.let { NotesStore.remove(context, it) }; editing = false }
                }, style = style(L.link, L.accent))
            }
            Spacer(Modifier.height(12.dp))
            // every keystroke is saved, so closing the sheet never loses anything
            if (editing) BasicTextField(text, { text = it; id = NotesStore.put(context, id, it) }, textStyle = style(L.field),
                cursorBrush = SolidColor(L.accent), modifier = Modifier.weight(1f).fillMaxWidth())
            else Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                NotesStore.items.forEach { n ->
                    Column(Modifier.fillMaxWidth().clickable(noRipple, null) { open(n) }.padding(vertical = 8.dp)) {
                        BasicText(n.title, style = style(L.field, weight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicText(n.preview.ifEmpty { " " }, style = style(L.body + 2, L.grey), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(Modifier.fillMaxWidth().height(0.6.dp).background(Color.White.copy(alpha = 0.12f)))
                }
            }
        }
    }
}
