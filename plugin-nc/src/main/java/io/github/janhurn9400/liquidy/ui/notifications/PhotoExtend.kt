package io.github.janhurn9400.liquidy.ui.notifications

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader

/**
 * Extend: show the photo's whole width, set lower so there is room for the clock, and continue it above and below. The
 * original draws new content with a generative model; here the photo's top and bottom rows are carried outwards and
 * softened, which suits sky and ground better than busy edges [ESTIMATED].
 */
object PhotoExtend {
    private const val HEADROOM = 0.18f      // share of the screen freed above a photo that would fill it
    private const val TOP_SHARE = 0.65f     // of the free height, for a photo that doesn't: more room on top
    private const val SOFT_W = 12           // width of the far parts' copy
    private const val FEATHER = 0.14f       // of the screen height, from sharp at the photo's edge to soft

    /** Top and bottom (px) of a [srcW] × [srcH] photo placed on a [w] × [h] screen; its width is the screen's. */
    fun place(srcW: Int, srcH: Int, w: Int, h: Int): Pair<Float, Float> {
        val ph = srcH * w.toFloat() / srcW
        val y = if (ph < h * (1f - HEADROOM)) (h - ph) * TOP_SHARE else h * HEADROOM
        return y to y + ph
    }

    fun extend(src: Bitmap, w: Int, h: Int): Bitmap {
        val (top, bottom) = place(src.width, src.height, w, h)
        val scale = w.toFloat() / src.width
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val f = h * FEATHER
        // the outermost row of the photo, carried outwards: nothing of the subject is repeated in the new space
        fun band(from: Float, to: Float, edge: Float, far: Float, row: Int) {
            if (to <= from) return
            val line = Bitmap.createBitmap(src, 0, row, src.width, 1)
            fun carried(b: Bitmap) = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                    setLocalMatrix(Matrix().apply { setScale(w.toFloat() / b.width, 1f) })
                }
            }
            canvas.drawRect(0f, from, w.toFloat(), to, carried(line))
            // away from the photo the streaks dissolve into a few broad colours (small, then smoothly enlarged)
            val soft = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(line, SOFT_W, 1, true), SOFT_W * 16, 1, true)
            val layer = canvas.saveLayer(0f, from, w.toFloat(), to, null)
            canvas.drawRect(0f, from, w.toFloat(), to, carried(soft))
            canvas.drawRect(0f, from, w.toFloat(), to, Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                shader = LinearGradient(0f, edge, 0f, far, 0, -0x1000000, Shader.TileMode.CLAMP)
            })
            canvas.restoreToCount(layer)
        }
        band(0f, kotlin.math.ceil(top), top, top - f, 0)
        band(kotlin.math.floor(bottom), h.toFloat(), bottom, bottom + f, src.height - 1)
        canvas.drawBitmap(src, null, android.graphics.RectF(0f, top, w.toFloat(), bottom), Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }
}
