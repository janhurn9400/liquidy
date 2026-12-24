package io.github.janhurn9400.liquidy.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * Look of the Notification Center's lock-screen face, edited like the original's "Customise" (RESEARCH "Lock-screen
 * editing"): clock font / weight / colour / glass or solid, up to four widget units under the clock, and the two
 * controls at the bottom. Kept in SharedPreferences "lockstyle".
 */
object LockStyle {
    /** Clock face, see ui/notifications/ClockFaces (sans, rounded, stencil, didone, serif, rails). */
    var font by mutableIntStateOf(0)
    /** Stroke weight 0…1 (the first slider in Font & Colour). */
    var weight by mutableFloatStateOf(DEFAULT_WEIGHT)
    /** Index into [PALETTE]; 0 = white. */
    var colour by mutableIntStateOf(0)
    /** The second slider: how much Liquid Glass the clock is (0 = milky / frosted, 1 = clear and refracting). */
    var tone by mutableFloatStateOf(0.6f)
    var solid by mutableStateOf(false)
    /** Clock height relative to the default (the edit view's handle, 50.5–56.5 s): the digits keep their width. */
    var height by mutableFloatStateOf(1f)
    /** Compact clock (iOS 27): the time beside the date in one small row; font, weight and glass are kept for the full size. */
    var compact by mutableStateOf(false)
    /** Widgets at the bottom above the buttons (true) or right under the clock (false); dragged in the edit view. */
    var widgetsLow by mutableStateOf(false)
    /** Widget ids in order (see LockWidgets): small ones take one unit, wide ones two; at most 4 units. */
    var widgets by mutableStateOf<List<String>>(emptyList())
    /** The Notification Center's own wallpaper (ui.notifications.LockWallpapers): "home" = same as the home screen. */
    var wallpaper by mutableStateOf("home")
    var left by mutableStateOf("torch")
    var right by mutableStateOf("camera")
    /** The clock's digits (ui.notifications.Numerals, the globe in Font & Colour). */
    var numerals by mutableStateOf("latn")
    /** Extend: the whole photo, moved down, its surroundings continued from its edges (instead of cropping it). */
    var extend by mutableStateOf(false)
    /** Depth Effect: the photo's subject stands in front of the clock. */
    var depth by mutableStateOf(true)
    /** This Lock Screen is linked to the Focus: it shows while Do Not Disturb is on. */
    var focus by mutableStateOf("")   // id of the linked Focus, "" = none
        private set

    const val FONTS = io.github.janhurn9400.liquidy.ui.notifications.ClockFaces.COUNT
    const val UNITS = 4
    /** the original's weight knob sits at ≈ 78 % of the track by default (user's screenshots 11-30) */
    const val DEFAULT_WEIGHT = 0.78f

    /** The original's palette row (79.8 s full-res crop): glass (multicolour swatch), white, cyan, light blue, lavender,
     *  magenta, pink, then warm tints off-screen [MEASURED visually]. */
    val PALETTE = listOf(
        Color(0xFFFFFFFF), Color(0xFFFFFFFF), Color(0xFF86E2FF), Color(0xFFA9C6FF), Color(0xFFD9C8FF),
        Color(0xFFE58FF6), Color(0xFFFFA8C8), Color(0xFFFFB37A), Color(0xFFFFE07A), Color(0xFFB8E6A0),
    )

    val clockColour: Color get() = clockColourOf(colour)
    /** Clock tint of a colour index (the face's own setting — gallery previews draw other faces with theirs). */
    fun clockColourOf(colour: Int): Color = if (colour <= 1) Color.White else lerp(Color.White, PALETTE[colour], COLOUR_STRENGTH)

    /** Variant of the wallpaper (the label + dots at the bottom of the new-face editor: Natural, Mono, …). */
    var variant by mutableIntStateOf(0)

    /** All lock screens (the gallery pages); the current one is mirrored in the fields above. */
    var faces by mutableStateOf<List<Snapshot>>(emptyList())
        private set
    var current by mutableIntStateOf(0)
        private set

    class Snapshot(val font: Int, val weight: Float, val colour: Int, val tone: Float, val solid: Boolean,
                   val widgets: List<String>, val left: String, val right: String, val wallpaper: String, val variant: Int,
                   val height: Float = 1f, val widgetsLow: Boolean = false, val compact: Boolean = false,
                   val focus: String = "", val depth: Boolean = true,
                   val numerals: String = "latn", val extend: Boolean = false) {
        fun toJson() = org.json.JSONObject().put("face", font).put("weight", weight.toDouble()).put("colour", colour)
            .put("tone", tone.toDouble()).put("solid", solid).put("widgets", widgets.joinToString(",")).put("left", left)
            .put("right", right).put("wallpaper", wallpaper).put("variant", variant).put("height", height.toDouble()).put("widgetsLow", widgetsLow)
            .put("compact", compact).put("focusId", focus).put("depth", depth).put("numerals", numerals).put("extend", extend)
        companion object {
            fun fromJson(o: org.json.JSONObject) = Snapshot(if (o.has("face")) o.optInt("face").coerceIn(0, FONTS - 1) else oldFace(o.optInt("font")), o.optDouble("weight", 0.5).toFloat(),
                o.optInt("colour").coerceIn(0, PALETTE.lastIndex), o.optDouble("tone", 0.6).toFloat(), o.optBoolean("solid"),
                o.optString("widgets").split(',').filter { it.isNotBlank() }, o.optString("left", "torch"), o.optString("right", "camera"),
                o.optString("wallpaper", "home"), o.optInt("variant"), o.optDouble("height", 1.0).toFloat(),
                // faces before 0.12.3 always had their widgets at the bottom
                o.optBoolean("widgetsLow", true), o.optBoolean("compact"), o.optString("focusId", if (o.optBoolean("focus")) Focus.Dnd.id else ""), o.optBoolean("depth", true),
                o.optString("numerals", "latn"), o.optBoolean("extend"))
            /** A fresh face with the default look on [wallpaper]. */
            fun fresh(wallpaper: String, variant: Int = 0) = Snapshot(0, DEFAULT_WEIGHT, 0, 0.6f, false, emptyList(), "torch", "camera", wallpaper, variant)
        }
    }

    fun snapshot() = Snapshot(font, weight, colour, tone, solid, widgets, left, right, wallpaper, variant, height, widgetsLow, compact, focus, depth, numerals, extend)
    fun restore(s: Snapshot) {
        font = s.font; weight = s.weight; colour = s.colour; tone = s.tone; solid = s.solid
        widgets = s.widgets; left = s.left; right = s.right; wallpaper = s.wallpaper; variant = s.variant; height = s.height
        widgetsLow = s.widgetsLow; compact = s.compact; focus = s.focus; depth = s.depth; numerals = s.numerals; extend = s.extend
    }

    private fun commitCurrent() {
        val l = faces.toMutableList()
        if (current in l.indices) l[current] = snapshot() else { l.add(snapshot()); current = l.lastIndex }
        faces = l
    }

    /** Gallery: make face [i] the current one. */
    fun switchTo(i: Int, c: Context) {
        commitCurrent()
        if (i !in faces.indices || i == current) return
        current = i; restore(faces[i]); save(c)
    }

    /** A new lock screen from Add New becomes the current one (the gallery then shows it). */
    fun addFace(s: Snapshot, c: Context) {
        commitCurrent()
        faces = faces + s; current = faces.lastIndex; restore(s); save(c)
    }

    /** Gallery "Focus": link the current Lock Screen to [f] (one Lock Screen per Focus), or unlink it. */
    fun linkFocus(f: Focus, c: Context) {
        val id = if (focus == f.id) "" else f.id
        faces = faces.map { if (id.isNotEmpty() && it.focus == id) it.with(focus = "") else it }
        focus = id
        save(c)
    }

    /**
     * The user picked Lock Screen [i] in the gallery: a linked one brings its Focus with it, leaving one ends it
     * (iPhone User Guide, "Link a Focus to your Lock Screen").
     */
    fun choose(i: Int, c: Context) {
        val left = Focus.of(focus)
        switchTo(i, c)
        val now = Focus.of(focus)
        if (now == left) return
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove("beforeFocus").apply()
        if (now != null) Focuses.on(c, now) else if (Focuses.current(c) == left) Focuses.off(c)
    }

    /** Delete the Lock Screen shown in the gallery ("Delete This Wallpaper"); the last one stays. */
    fun deleteCurrent(c: Context) {
        commitCurrent()
        if (faces.size < 2) return
        faces = faces.filterIndexed { i, _ -> i != current }
        current = current.coerceAtMost(faces.lastIndex)
        restore(faces[current])
        // the face to go back to after a Focus was remembered by position
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove("beforeFocus").apply()
        save(c)
    }

    private fun Snapshot.with(focus: String) = Snapshot(font, weight, colour, tone, solid, widgets, left, right, wallpaper,
        variant, height, widgetsLow, compact, focus, depth, numerals, extend)

    /** A Focus went on or off: show its Lock Screen, and afterwards the one that was there before. */
    fun applyFocus(c: Context, on: Focus?) {
        ensureLoaded(c)
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val before = p.getInt("beforeFocus", -1)
        val target = if (on == null) -1 else if (focus == on.id) current else faces.indexOfFirst { it.focus == on.id }
        if (target >= 0) {
            if (target == current) return
            if (before < 0) p.edit().putInt("beforeFocus", current).apply()
            switchTo(target, c)
        } else if (before >= 0) {
            p.edit().remove("beforeFocus").apply()
            switchTo(before, c)
        }
    }

    private var loaded = false
    fun ensureLoaded(c: Context) { if (!loaded) { loaded = true; load(c) } }

    /** Faces up to 0.11 (key "font"): 0 tall glass, 1 wide, 2 outline, 3 serif → the closest of today's [ClockFaces]. */
    private fun oldFace(f: Int) = when (f) {
        2 -> io.github.janhurn9400.liquidy.ui.notifications.ClockFaces.RAILS
        3 -> io.github.janhurn9400.liquidy.ui.notifications.ClockFaces.DIDONE
        else -> io.github.janhurn9400.liquidy.ui.notifications.ClockFaces.SANS
    }

    /** Clock height actually used: the original only lets the first face (Sans) stretch; 🍎 Quirks can allow all. */
    fun heightFor(face: Int, h: Float) =
        if (canStretch(face)) h else io.github.janhurn9400.liquidy.design.NcLayout.clockHMinScale.value
    fun canStretch(face: Int) = face == io.github.janhurn9400.liquidy.ui.notifications.ClockFaces.SANS ||
        io.github.janhurn9400.liquidy.data.Quirks.stretchAllClocks

    /** Debug builds: a fixed time for the clock (prefs key "debugTime") to compare faces with reference screenshots. */
    var debugTime: String? = null
        private set

    fun load(c: Context) {
        io.github.janhurn9400.liquidy.ui.notifications.ClockFaces.load(c)
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if ((c.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) debugTime = p.getString("debugTime", null)
        val arr = p.getString("faces", null)?.let { runCatching { org.json.JSONArray(it) }.getOrNull() }
        if (arr != null && arr.length() > 0) {
            faces = (0 until arr.length()).map { Snapshot.fromJson(arr.getJSONObject(it)) }
            current = p.getInt("current", 0).coerceIn(0, faces.lastIndex)
            restore(faces[current])
            return
        }
        // one face from the first version's single keys
        font = oldFace(p.getInt("font", 0))
        weight = p.getFloat("weight", 0.5f)
        colour = p.getInt("colour", 0).coerceIn(0, PALETTE.lastIndex)
        tone = p.getFloat("tone", 0.6f)
        solid = p.getBoolean("solid", false)
        widgets = p.getString("widgets", "")!!.split(',').filter { it.isNotBlank() }
        left = p.getString("left", "torch")!!
        right = p.getString("right", "camera")!!
        wallpaper = p.getString("wallpaper", "home")!!
        widgetsLow = true // the first version always had its widgets at the bottom
        faces = listOf(snapshot()); current = 0
    }

    fun save(c: Context) {
        commitCurrent()
        val arr = org.json.JSONArray(); faces.forEach { arr.put(it.toJson()) }
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("faces", arr.toString()).putInt("current", current).apply()
    }

    private const val PREFS = "lockstyle"
    private const val COLOUR_STRENGTH = 0.85f
}
