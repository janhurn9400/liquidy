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
    /** 0 = tall rounded (default), 1 = wide, 2 = outline, 3 = serif. */
    var font by mutableIntStateOf(0)
    /** Stroke weight 0…1 (the first slider in Font & Colour). */
    var weight by mutableFloatStateOf(0.5f)
    /** Index into [PALETTE]; 0 = white. */
    var colour by mutableIntStateOf(0)
    /** The second slider: how much Liquid Glass the clock is (0 = milky / frosted, 1 = clear and refracting). */
    var tone by mutableFloatStateOf(0.6f)
    var solid by mutableStateOf(false)
    /** Widget ids in order (see LockWidgets): small ones take one unit, wide ones two; at most 4 units. */
    var widgets by mutableStateOf<List<String>>(emptyList())
    /** The Notification Center's own wallpaper (ui.notifications.LockWallpapers): "home" = same as the home screen. */
    var wallpaper by mutableStateOf("home")
    var left by mutableStateOf("torch")
    var right by mutableStateOf("camera")

    const val FONTS = 4
    const val UNITS = 4

    /** The original's palette row (79.8 s full-res crop): glass (multicolour swatch), white, cyan, light blue, lavender,
     *  magenta, pink, then warm tints off-screen [MEASURED visually]. */
    val PALETTE = listOf(
        Color(0xFFFFFFFF), Color(0xFFFFFFFF), Color(0xFF86E2FF), Color(0xFFA9C6FF), Color(0xFFD9C8FF),
        Color(0xFFE58FF6), Color(0xFFFFA8C8), Color(0xFFFFB37A), Color(0xFFFFE07A), Color(0xFFB8E6A0),
    )

    val clockColour: Color get() = if (colour <= 1) Color.White else lerp(Color.White, PALETTE[colour], COLOUR_STRENGTH)

    class Snapshot(val font: Int, val weight: Float, val colour: Int, val tone: Float, val solid: Boolean,
                   val widgets: List<String>, val left: String, val right: String)

    fun snapshot() = Snapshot(font, weight, colour, tone, solid, widgets, left, right)
    fun restore(s: Snapshot) {
        font = s.font; weight = s.weight; colour = s.colour; tone = s.tone; solid = s.solid
        widgets = s.widgets; left = s.left; right = s.right
    }

    private var loaded = false
    fun ensureLoaded(c: Context) { if (!loaded) { loaded = true; load(c) } }

    fun load(c: Context) {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        font = p.getInt("font", 0).coerceIn(0, FONTS - 1)
        weight = p.getFloat("weight", 0.5f)
        colour = p.getInt("colour", 0).coerceIn(0, PALETTE.lastIndex)
        tone = p.getFloat("tone", 0.6f)
        solid = p.getBoolean("solid", false)
        widgets = p.getString("widgets", "")!!.split(',').filter { it.isNotBlank() }
        left = p.getString("left", "torch")!!
        wallpaper = p.getString("wallpaper", "home")!!
        right = p.getString("right", "camera")!!
    }

    fun save(c: Context) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("font", font).putFloat("weight", weight).putInt("colour", colour).putFloat("tone", tone)
            .putBoolean("solid", solid).putString("widgets", widgets.joinToString(","))
            .putString("left", left).putString("right", right).putString("wallpaper", wallpaper).apply()
    }

    private const val PREFS = "lockstyle"
    private const val COLOUR_STRENGTH = 0.85f
}
