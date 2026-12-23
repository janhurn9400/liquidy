package io.github.janhurn9400.liquidy.ui.notifications

import android.graphics.Bitmap

/**
 * Stylised versions of a lock-screen photo, after the two the original's Image Playground offers for photos. These are
 * plain image filters on the device, not generated pictures. Looks [ESTIMATED].
 */
object PhotoStyles {
    const val RETRO = "Retro Illustration"
    const val ANIMATION = "Animation"
    private const val WORK_W = 720   // filtered at this width, then scaled back: fast enough for a variant swipe

    fun apply(photo: Bitmap, style: String): Bitmap {
        val w = minOf(WORK_W, photo.width); val h = (photo.height.toLong() * w / photo.width).toInt().coerceAtLeast(1)
        // shrinking first also smooths the grain, which would otherwise turn into speckle when the tones are cut down
        val small = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(photo, (w / 2).coerceAtLeast(1), (h / 2).coerceAtLeast(1), true), w, h, true)
        val px = IntArray(w * h).also { small.getPixels(it, 0, w, 0, 0, w, h) }
        val out = filter(px, w, h, style == RETRO)
        val flat = Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
        return Bitmap.createScaledBitmap(flat, photo.width, photo.height, true)
    }

    /** Few flat tones with inked outlines: warm and paper-like for retro, bright and clean for animation. */
    fun filter(px: IntArray, w: Int, h: Int, retro: Boolean): IntArray {
        val luma = IntArray(px.size) { val c = px[it]; ((c shr 16 and 255) * 77 + (c shr 8 and 255) * 150 + (c and 255) * 29) shr 8 }
        val levels = if (retro) 4 else 6
        val saturation = if (retro) 0.85f else 1.4f
        val ink = if (retro) 0.35f else 0.6f
        return IntArray(px.size) { i ->
            val x = i % w; val y = i / w
            val l = luma[i]
            val step = (l * levels / 256).coerceAtMost(levels - 1)
            val tone = (step + 0.5f) * 255f / levels
            val gx = luma[i + if (x < w - 1) 1 else 0] - luma[i - if (x > 0) 1 else 0]
            val gy = luma[i + if (y < h - 1) w else 0] - luma[i - if (y > 0) w else 0]
            val edge = ((kotlin.math.abs(gx) + kotlin.math.abs(gy) - EDGE_FROM) / EDGE_SPAN).coerceIn(0f, 1f)
            val shade = 1f - edge * (1f - ink)
            val c = px[i]
            var r = (tone + ((c shr 16 and 255) - l) * saturation) * shade
            var g = (tone + ((c shr 8 and 255) - l) * saturation) * shade
            var b = (tone + ((c and 255) - l) * saturation) * shade
            if (retro) { r = 24f + r * 0.95f; g = 18f + g * 0.88f; b = 22f + b * 0.72f }
            (0xFF shl 24) or (r.toInt().coerceIn(0, 255) shl 16) or (g.toInt().coerceIn(0, 255) shl 8) or b.toInt().coerceIn(0, 255)
        }
    }

    private const val EDGE_FROM = 24
    private const val EDGE_SPAN = 60f
}
