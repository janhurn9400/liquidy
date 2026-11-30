package io.github.janhurn9400.liquidy.ui.notifications

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/**
 * The Notification Center's own lock-screen wallpaper (like the original's lock / home pair): "home" = the same as the
 * home screen (Android's wallpaper), otherwise one of these drawn presets. Picked under "Featured" in Add New.
 */
object LockWallpapers {
    class Preset(val id: String, val label: String)

    val all = listOf(
        Preset("home", "Home Screen"),
        Preset("stripes", "Stripes"),
        Preset("dusk", "Dusk"), Preset("coral", "Coral"), Preset("mint", "Mint"),
        Preset("graphite", "Graphite"), Preset("sunshine", "Sunshine"), Preset("violet", "Violet"),
    )

    private val gradients = mapOf(
        "dusk" to listOf(Color(0xFF2B5876), Color(0xFF4E4376)),
        "coral" to listOf(Color(0xFFFF9A8B), Color(0xFFFF6A88)),
        "mint" to listOf(Color(0xFF1D976C), Color(0xFF93F9B9)),
        "graphite" to listOf(Color(0xFF232526), Color(0xFF414345)),
        "sunshine" to listOf(Color(0xFFF7971E), Color(0xFFFFD200)),
        "violet" to listOf(Color(0xFF6A82FB), Color(0xFFFC5C7D)),
    )

    /** Draws preset [id] over the whole draw area (nothing for "home"). */
    fun DrawScope.drawPreset(id: String) {
        when (id) {
            "stripes" -> {
                // vertical grey bands like the reference recording's lock screen (21.0 s), a little darker at the bottom
                val greys = floatArrayOf(0.22f, 0.32f, 0.12f, 0.45f, 0.28f, 0.05f, 0.38f, 0.18f)
                val band = size.width / greys.size
                greys.forEachIndexed { i, g -> drawRect(Color(g, g, g), Offset(i * band, 0f), Size(band + 1f, size.height)) }
                drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.35f)))
            }
            else -> gradients[id]?.let { drawRect(Brush.verticalGradient(it)) }
        }
    }

    /** Screen-sized bitmap of [id], null for "home" / unknown. */
    fun bitmap(id: String, w: Int, h: Int): ImageBitmap? {
        if (id == "home" || all.none { it.id == id } || w <= 0 || h <= 0) return null
        val img = ImageBitmap(w, h)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(img), Size(w.toFloat(), h.toFloat())) {
            drawPreset(id)
        }
        return img
    }
}
