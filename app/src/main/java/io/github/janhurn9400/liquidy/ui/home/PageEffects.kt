package io.github.janhurn9400.liquidy.ui.home

import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import io.github.janhurn9400.liquidy.data.PageEffect
import io.github.janhurn9400.liquidy.motion.Motion
import kotlin.math.abs

/**
 * Page effects (Settings › Tweaks, M-TWEAK-PAGE) on one page layer. [d] = the page's place minus the pager's, in pages.
 * The layer covers the screen and its icons are already moved by [HomeGeometry.pageShift], so the pivot moves with them.
 * A page at rest in a visible slot (two of them on an unfolded screen) is left as it is.
 */
internal fun GraphicsLayerScope.pageEffect(effect: PageEffect, d: Float, geo: HomeGeometry) {
    // how far the page has left the visible slots: below 0 = going out to the left, above = coming in from the right
    val k = when {
        d < 0f -> d
        d > geo.pagesVisible - 1 -> d - (geo.pagesVisible - 1)
        else -> return
    }.coerceIn(-1f, 1f)
    val shift = geo.pageShift(d)
    val width = if (geo.pagesVisible > 1) geo.pageWidth else size.width
    fun pivot(x: Float, y: Float = 0.5f) { transformOrigin = TransformOrigin((x + shift) / size.width, y) }
    val middle = width / 2
    cameraDistance = Motion.TWEAK_CAMERA * density
    when (effect) {
        PageEffect.None -> Unit
        // the pages wrap around a barrel: they turn away and draw back as they leave
        PageEffect.Barrel -> {
            pivot(middle)
            rotationY = -k * Motion.TWEAK_BARREL_DEG
            val s = 1f - abs(k) * Motion.TWEAK_BARREL_SHRINK
            scaleX = s; scaleY = s
        }
        PageEffect.CubeOut -> { pivot(if (k < 0f) width else 0f); rotationY = k * Motion.TWEAK_CUBE_DEG }
        PageEffect.CubeIn -> { pivot(if (k < 0f) width else 0f); rotationY = -k * Motion.TWEAK_CUBE_DEG }
        // the page coming in slides over one that stays put and sinks away
        PageEffect.Stack -> if (k < 0f) {
            pivot(middle)
            translationX = -shift
            val s = 1f + k * Motion.TWEAK_STACK_SHRINK
            scaleX = s; scaleY = s
            alpha = 1f + k
        }
        PageEffect.Spin -> { pivot(middle); rotationZ = k * Motion.TWEAK_SPIN_DEG }
        // the card turns over in place
        PageEffect.Flip -> {
            pivot(middle)
            translationX = -shift
            rotationY = k * 180f
            alpha = if (abs(k) < 0.5f) 1f else 0f
        }
    }
}
