package io.github.janhurn9400.liquidy.glass

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.janhurn9400.liquidy.data.frozen
import io.github.janhurn9400.liquidy.design.ContinuousRoundedShape
import io.github.janhurn9400.liquidy.design.DesignTokens

/**
 * The Liquid Glass look of app icons (T-ICON-GLASS). Everything here is computed once into bitmaps: drawing an icon
 * only adds a textured quad or two, nothing is stroked, clipped or blurred per frame.
 */
object IconGlass {
    /** Glass over the icon: a domed sheen, a lit top and bottom edge with a short glow inwards, faint sides. */
    private var sheen: ImageBitmap? = null
    private var sheenCorner = -1f

    private fun sheen(): ImageBitmap {
        val corner = DesignTokens.iconCorner.value / DesignTokens.iconSize.value // live-adjustable in the debug panel
        sheen?.takeIf { sheenCorner == corner }?.let { return it }
        val s = DesignTokens.ICON_GLASS_PX
        val size = s.toFloat()
        return edges(s, size * corner, edge = size * DesignTokens.ICON_GLASS_EDGE_W, glow = size * DesignTokens.ICON_GLASS_GLOW_W,
            fade = 0.3f, lean = DesignTokens.ICON_GLASS_LEAN, dome = DesignTokens.ICON_GLASS_DOME)
            .also { sheen = it; sheenCorner = corner }
    }

    /**
     * A square of [s] px holding the glass edge of a squircle with [radius]: light along the top and bottom that runs
     * out over [fade] of the height, faint sides. All lengths in px.
     */
    private fun edges(s: Int, radius: Float, edge: Float, glow: Float, fade: Float, lean: Float, dome: Float): ImageBitmap {
        val size = s.toFloat()
        val outline = ContinuousRoundedShape(radius.dp).createOutline(Size(size, size), LayoutDirection.Ltr, Density(1f))
        val compose = androidx.compose.ui.graphics.Path()
        when (outline) {
            is androidx.compose.ui.graphics.Outline.Generic -> compose.addPath(outline.path)
            is androidx.compose.ui.graphics.Outline.Rounded -> compose.addRoundRect(outline.roundRect)
            is androidx.compose.ui.graphics.Outline.Rectangle -> compose.addRect(outline.rect)
        }
        val path = compose.asAndroidPath()
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.clipPath(path)
        fun white(a: Float) = android.graphics.Color.argb((a * 255).toInt(), 255, 255, 255)
        fun vertical(top: Float, side: Float, bottom: Float) = LinearGradient(0f, 0f, size * lean, size,
            intArrayOf(white(top), white(side), white(side), white(bottom)), floatArrayOf(0f, fade, 1f - fade, 1f), Shader.TileMode.CLAMP)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (dome > 0f) { // light falls on the upper part
            paint.shader = LinearGradient(0f, 0f, 0f, size * 0.55f, white(dome), white(0f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, size, size, paint)
        }
        paint.style = Paint.Style.STROKE
        // glow inwards from the edge (half of each stroke falls outside the clip)
        paint.shader = vertical(DesignTokens.ICON_GLASS_GLOW, 0f, DesignTokens.ICON_GLASS_GLOW * 0.7f)
        paint.strokeWidth = glow * 2f
        paint.maskFilter = BlurMaskFilter(glow, BlurMaskFilter.Blur.NORMAL)
        c.drawPath(path, paint)
        paint.maskFilter = null
        paint.shader = vertical(DesignTokens.ICON_GLASS_EDGE_TOP, DesignTokens.ICON_GLASS_EDGE_SIDE, DesignTokens.ICON_GLASS_EDGE_BOTTOM)
        paint.strokeWidth = edge * 2f
        c.drawPath(path, paint)
        return bmp.frozen().asImageBitmap()
    }

    /** Widgets come in all sizes: one small square per screen density, drawn in nine pieces. */
    private var widget: ImageBitmap? = null
    private var widgetKey = 0f

    private fun DrawScope.widgetEdges(): ImageBitmap {
        val radius = DesignTokens.widgetCorner.dp.toPx()
        widget?.takeIf { widgetKey == radius }?.let { return it }
        val piece = (radius * DesignTokens.WIDGET_GLASS_PIECE).toInt()
        val icon = DesignTokens.iconSize.dp.toPx() // same line widths as on the icons
        return edges(piece * 3, radius, edge = icon * DesignTokens.ICON_GLASS_EDGE_W, glow = icon * DesignTokens.ICON_GLASS_GLOW_W,
            fade = 1f / 3f, lean = 0f, dome = 0f).also { widget = it; widgetKey = radius }
    }

    fun DrawScope.drawWidgetSheen() {
        val src = widgetEdges()
        val p = src.width / 3
        val w = size.width.toInt()
        val h = size.height.toInt()
        val d = minOf(p, w / 2, h / 2)
        if (d <= 0) return
        val sx = intArrayOf(0, p, 2 * p)
        val dx = intArrayOf(0, d, w - d, w)
        val dy = intArrayOf(0, d, h - d, h)
        for (row in 0..2) for (col in 0..2) {
            val dw = dx[col + 1] - dx[col]
            val dh = dy[row + 1] - dy[row]
            if ((row == 1 && col == 1) || dw <= 0 || dh <= 0) continue // the middle is empty
            drawImage(src, srcOffset = IntOffset(sx[col], sx[row]), srcSize = IntSize(p, p),
                dstOffset = IntOffset(dx[col], dy[row]), dstSize = IntSize(dw, dh))
        }
        // the dome, like on the icons: the clip of the widget rounds it off
        drawRect(Brush.verticalGradient(0f to Color.White.copy(alpha = DesignTokens.WIDGET_GLASS_DOME), 1f to Color.Transparent,
            startY = 0f, endY = d * 1.6f), size = Size(size.width, d * 1.6f))
    }

    fun DrawScope.drawSheen() {
        drawImage(sheen(), dstSize = IntSize(size.width.toInt(), size.height.toInt()))
    }

    /**
     * A soft shadow of [motif]'s shape, a little below it: the motif floats above its plate. Same size as [motif].
     * Alpha only (a quarter of the memory): it draws in the paint's colour, black by default.
     */
    fun shadow(motif: Bitmap): Bitmap {
        val s = motif.width.toFloat()
        val at = IntArray(2)
        val soft = motif.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(s * DesignTokens.ICON_DEPTH_BLUR, BlurMaskFilter.Blur.NORMAL) }, at)
        val out = Bitmap.createBitmap(motif.width, motif.height, Bitmap.Config.ALPHA_8)
        Canvas(out).drawBitmap(soft, at[0].toFloat(), at[1] + s * DesignTokens.ICON_DEPTH_DROP,
            Paint().apply { color = android.graphics.Color.argb((DesignTokens.ICON_DEPTH_SHADOW * 255).toInt(), 0, 0, 0) })
        return out
    }

    /**
     * [motif] as a slab of glass: a little thinner towards the bottom. Alpha only (a quarter of the memory), so it has
     * no colour of its own: draw it with a tint.
     */
    fun translucent(motif: Bitmap): Bitmap {
        val out = motif.extractAlpha() // same size, mutable, ALPHA_8
        val h = out.height.toFloat()
        val paint = Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            shader = LinearGradient(0f, h * 0.25f, 0f, h * 0.8f, android.graphics.Color.BLACK,
                android.graphics.Color.argb((DesignTokens.ICON_GLYPH_BOTTOM * 255).toInt(), 0, 0, 0), Shader.TileMode.CLAMP)
        }
        Canvas(out).drawRect(0f, 0f, out.width.toFloat(), h, paint)
        return out
    }

    /**
     * The layered look of a full-colour icon, drawn into the icon itself: [motif] with its shadow onto [canvas] (which
     * already holds the plate) and a fine light along the motif's upper edges.
     */
    fun drawRaised(canvas: Canvas, motif: Bitmap) {
        val s = motif.width.toFloat()
        canvas.drawBitmap(shadow(motif), 0f, 0f, null)
        canvas.drawBitmap(motif, 0f, 0f, null)
        // the upper edges: the motif minus itself moved down
        val edge = motif.copy(Bitmap.Config.ARGB_8888, true)
        Canvas(edge).apply {
            drawBitmap(motif, 0f, s * DesignTokens.ICON_DEPTH_EDGE_W, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) })
            drawColor(android.graphics.Color.WHITE, PorterDuff.Mode.SRC_IN)
        }
        canvas.drawBitmap(edge, 0f, 0f, Paint().apply { alpha = (DesignTokens.ICON_DEPTH_EDGE * 255).toInt() })
    }
}

/** Draws the icon's glass over its content. The content must already be clipped to the icon's squircle. */
fun Modifier.iconGlass(): Modifier = drawWithContent {
    drawContent()
    with(IconGlass) { drawSheen() }
}

/** The same glass edge for a widget. The content must already be clipped to the widget's shape. */
fun Modifier.widgetGlass(): Modifier = drawWithContent {
    drawContent()
    with(IconGlass) { drawWidgetSheen() }
}
