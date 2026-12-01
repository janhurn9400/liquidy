package io.github.janhurn9400.liquidy.ui.volume

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import android.view.Surface
import io.github.janhurn9400.liquidy.design.VolLayout

/**
 * Where the volume buttons are: an edge of the screen + how far along it (0 = top / left end), set once in the setup
 * (drag the bar beside the buttons, it snaps to the nearest edge). Android has no API for the buttons' position, so it
 * is stored in the display's NATURAL orientation (as the hardware is) and turned with the screen; a foldable keeps one
 * per display size (folded / unfolded), since its buttons sit elsewhere relative to each screen.
 */
object VolumePosition {
    const val LEFT = 0
    const val TOP = 1
    const val RIGHT = 2
    const val BOTTOM = 3

    data class Pos(val edge: Int, val along: Float) {
        val horizontal get() = edge == TOP || edge == BOTTOM
    }

    /** The real display size (px) and rotation right now. */
    data class Screen(val w: Int, val h: Int, val rotation: Int) {
        val turned get() = rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270
        val naturalW get() = if (turned) h else w
        val naturalH get() = if (turned) w else h
    }

    @Suppress("DEPRECATION")
    fun screen(c: Context): Screen {
        val d = c.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val m = android.util.DisplayMetrics().also { d.getRealMetrics(it) }
        return Screen(m.widthPixels, m.heightPixels, d.rotation)
    }

    /** The position for the current display, in screen coordinates of its current rotation. */
    fun current(c: Context): Pos { val s = screen(c); return toScreen(load(c, s) ?: default(), s) }

    /** Saves [p] given in screen coordinates of [s]. */
    fun save(c: Context, p: Pos, s: Screen = screen(c)) {
        val n = toNatural(p, s)
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(key(s) + "_edge", n.edge).putFloat(key(s) + "_along", n.along).apply()
    }

    fun isSet(c: Context): Boolean { val s = screen(c); return load(c, s) != null }

    private fun load(c: Context, s: Screen): Pos? {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val k = key(s)
        if (!p.contains(k + "_edge")) return null
        return Pos(p.getInt(k + "_edge", RIGHT), p.getFloat(k + "_along", VolLayout.defaultAlong.value))
    }

    private fun key(s: Screen) = "pos_${s.naturalW}x${s.naturalH}"

    /**
     * Devices whose button position is known (natural orientation) [ESTIMATED from product photos]; everything else
     * starts on the right edge — where almost every Android phone has them — and is set in the setup.
     */
    private fun default(): Pos = when (Build.DEVICE) {
        "renoir" -> Pos(RIGHT, 0.30f) // Xiaomi Mi 11 Lite 5G
        else -> Pos(RIGHT, VolLayout.defaultAlong.value)
    }

    // ── natural ↔ screen ───────────────────────────────────────────────────────────────────────────────────────────
    // ROTATION_90: the natural top edge is on the left of the screen, the natural right edge on top (each edge one
    // step counter-clockwise); 270 the other way round.

    fun toScreen(p: Pos, s: Screen): Pos {
        val nw = s.naturalW.toFloat(); val nh = s.naturalH.toFloat()
        val (x, y) = point(p, nw, nh)
        val (sx, sy) = when (s.rotation) {
            Surface.ROTATION_90 -> y to nw - x
            Surface.ROTATION_180 -> nw - x to nh - y
            Surface.ROTATION_270 -> nh - y to x
            else -> x to y
        }
        val edge = (p.edge + steps(s.rotation)) % 4
        return Pos(edge, alongOf(edge, sx, sy, s.w.toFloat(), s.h.toFloat()))
    }

    fun toNatural(p: Pos, s: Screen): Pos {
        val w = s.w.toFloat(); val h = s.h.toFloat()
        val nw = s.naturalW.toFloat(); val nh = s.naturalH.toFloat()
        val (sx, sy) = point(p, w, h)
        val (x, y) = when (s.rotation) {
            Surface.ROTATION_90 -> nw - sy to sx
            Surface.ROTATION_180 -> nw - sx to nh - sy
            Surface.ROTATION_270 -> sy to nh - sx
            else -> sx to sy
        }
        val edge = (p.edge + 4 - steps(s.rotation)) % 4
        return Pos(edge, alongOf(edge, x, y, nw, nh))
    }

    /** How many edges an edge moves (LEFT → TOP → RIGHT → BOTTOM order) going from natural to screen. */
    private fun steps(rotation: Int) = when (rotation) {
        Surface.ROTATION_90 -> 3
        Surface.ROTATION_180 -> 2
        Surface.ROTATION_270 -> 1
        else -> 0
    }

    private fun point(p: Pos, w: Float, h: Float) = when (p.edge) {
        LEFT -> 0f to p.along * h
        TOP -> p.along * w to 0f
        RIGHT -> w to p.along * h
        else -> p.along * w to h
    }

    private fun alongOf(edge: Int, x: Float, y: Float, w: Float, h: Float) =
        (if (edge == TOP || edge == BOTTOM) x / w else y / h).coerceIn(0f, 1f)

    private const val PREFS = "volume"
}
