package io.github.janhurn9400.liquidy.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.janhurn9400.liquidy.motion.Motion
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * Own pager (ARCHITECTURE decision 1). Position in pages (0 = first page).
 *  - Finger: position follows 1:1 (M-PAGE-DRAG), rubber band beyond the edges (M-RUBBER).
 *  - Release: spring M-PAGE with the finger velocity as initialVelocity.
 *  - New touch during the spring: snapTo stops it in place → takeover without a jump.
 */
@Stable
class PagerState {
    val position = Animatable(0f)

    var pageCount by mutableIntStateOf(1)
    /** First reachable page: −1 = Today view left of page 0 (not in edit mode). */
    var firstPage by mutableIntStateOf(0)
    var isDragging by mutableStateOf(false)
        private set

    /** Unlimited "raw" finger position in pages; it's displayed with rubber band. */
    private var rawPosition = 0f
    private var dragStartPage = 0

    /**
     * Endless pages (Tweaks): the last position is followed by the first again. [position] then runs on past the ends
     * and everything reads it through [pos] and [delta]. Set through [setLoop].
     */
    var loop by mutableStateOf(false)
        private set
    private val ring: Int get() = lastPage - firstPage + 1

    /** Where the pager stands, within the pages. */
    val pos: Float get() = wrap(position.value)

    /** Where [page] stands as seen from the pager, in pages; endless: the shorter way round. */
    fun delta(page: Int): Float {
        val d = page - position.value
        return if (!loop || ring < 2) d else d - ring * floor(d / ring + 0.5f)
    }

    private fun wrap(p: Float): Float = if (!loop || ring < 2) p else p - ring * floor((p - firstPage + 0.5f) / ring)

    suspend fun setLoop(on: Boolean) {
        if (!on && loop) position.snapTo(wrap(position.value))
        loop = on
    }

    /** Current home page (never the Today view: −1 becomes 0). */
    val currentPage: Int get() = pos.roundToInt().coerceIn(0, lastPage)
    private val lastPage: Int get() = (pageCount - 1).coerceAtLeast(0)
    val isScrolling: Boolean get() = isDragging || position.isRunning

    /** Synchronous, so no finger delta is lost; stopping the spring is done by the first snapTo. */
    fun beginDrag() {
        rawPosition = if (loop) position.value else unRubberBand(position.value)
        dragStartPage = position.value.roundToInt().let { if (loop) it else it.coerceIn(firstPage, lastPage) }
        isDragging = true
    }

    /**
     * @param deltaPages positive values = towards higher pages (finger to the left).
     * @return position to display (with rubber band) — the caller sets it via position.snapTo().
     */
    fun dragBy(deltaPages: Float, pageWidthPx: Float): Float {
        rawPosition += deltaPages
        return if (loop) rawPosition else rubberBand(rawPosition, pageWidthPx)
    }

    /** @param velocityPages velocity in pages/s, positive = towards higher pages. */
    suspend fun endDrag(velocityPages: Float, pageWidthPx: Float, density: Float) {
        isDragging = false
        val velocityPt = abs(velocityPages) * pageWidthPx / density
        val p = position.value
        val target = when {
            velocityPt > Motion.pageFlingVelocity.value -> dragStartPage + velocityPages.sign.toInt()
            p - dragStartPage > Motion.pageDistanceFraction.value -> dragStartPage + 1
            dragStartPage - p > Motion.pageDistanceFraction.value -> dragStartPage - 1
            else -> dragStartPage
        }.let { if (loop) it else it.coerceIn(firstPage, lastPage) }
        animateTo(target, velocityPages)
    }

    /** Touch without drag during a running animation: settle to the nearest page (like UIScrollView paging). */
    suspend fun settle() {
        isDragging = false
        val p = position.value
        val target = if (loop) p.roundToInt() else if (p > lastPage) lastPage else if (p < firstPage) firstPage else p.roundToInt()
        animateTo(target, 0f)
    }

    suspend fun animateTo(page: Int, initialVelocity: Float = position.velocity) {
        // endless: bring both back into the pages first (looks the same), so the way there stays the short one
        val back = wrap(position.value) - position.value
        if (back != 0f) position.snapTo(position.value + back)
        position.animateTo(
            targetValue = page + back,
            animationSpec = Motion.page.spec(visibilityThreshold = VISIBILITY_THRESHOLD),
            initialVelocity = initialVelocity,
        )
        if (loop) position.snapTo(wrap(position.value))
    }

    // M-RUBBER: f(x, d, c) = (x·d·c) / (d + c·x), x and d in px
    private fun rubberBand(raw: Float, d: Float): Float {
        val c = Motion.rubberBandC.value
        return when {
            raw < firstPage -> firstPage - rb((firstPage - raw) * d, d, c) / d
            raw > lastPage -> lastPage + rb((raw - lastPage) * d, d, c) / d
            else -> raw
        }
    }

    private fun rb(x: Float, d: Float, c: Float) = (x * d * c) / (d + c * x)

    // Inverse, so a takeover in the middle of the rubber band doesn't jump: x = y·d / (c·(d − y))
    private fun unRubberBand(shown: Float): Float {
        val c = Motion.rubberBandC.value
        fun inv(y: Float) = y / (c * (1f - y)) // in units of d (page width)
        return when {
            shown < firstPage -> firstPage - inv((firstPage - shown).coerceAtMost(0.99f))
            shown > lastPage -> lastPage + inv((shown - lastPage).coerceAtMost(0.99f))
            else -> shown
        }
    }

    private companion object {
        const val VISIBILITY_THRESHOLD = 0.0005f // pages ≈ 0.2 pt
    }
}

