package io.github.janhurn9400.liquidy.design

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue

/**
 * Duo style unfolded on foldables narrower than the Duo (e.g. Galaxy Z Fold 823 pt, Pixel Fold ≈ 880 pt):
 * the whole UI is scaled down uniformly so the width in pt matches that of the Duo. That way all
 * measured proportions (margins, distance of the two pages, paths out of view, icon and widget sizes) stay like on the Duo —
 * instead of squeezing icons at original size. Larger displays (tablets) are enlarged up to 125 %.
 */
object UiScale {
    var factor by mutableFloatStateOf(1f)
        private set

    /** Width of the Duo inner display (pt) that is scaled to. */
    private const val DUO_WIDTH_PT = 951.3f
    /** Not smaller than 78 % — otherwise text would become illegible. */
    private const val MIN_FACTOR = 0.78f

    /** Width of the Duo outer display (pt) — folded (e.g. Z Fold outer display 369 pt) is scaled to it. */
    private const val DUO_FOLDED_WIDTH_PT = 466f

    /** Height of the Duo (pt) unfolded / folded — the height must also suffice for 6 rows. */
    private const val DUO_HEIGHT_PT = 667f
    private const val DUO_FOLDED_HEIGHT_PT = 678f
    /** Larger displays (tablets): enlarge up to 125 % so it doesn't look lost (iPad: larger icons). */
    private const val MAX_FACTOR = 1.25f
    /** Within 3 % of the reference: unchanged. */
    private const val SAME_SIZE_TOLERANCE = 0.03f

    /**
     * Phones: the layout is measured on a 402 × 874 pt iPhone. Narrower/shorter screens (e.g. 360 dp at 480 dpi, ColorOS
     * port 10-18: 4th column and 6th row ran off the screen) are scaled down uniformly like the Duo; about equally sized
     * phones stay unchanged (Mi 11 Lite LineageOS 393 dp), larger phones keep the original size (iPhone Pro Max = larger screen, same sizes).
     */
    private const val PHONE_WIDTH_PT = 402f
    private const val PHONE_HEIGHT_PT = 874f
    /** Android's tablet limit: below it a screen counts as a phone. */
    private const val TABLET_WIDTH_PT = 600f
    /** Large screens: a window flatter than this can't hold the six rows and the dock at full size [ESTIMATED]. */
    private const val MIN_FULL_SIZE_HEIGHT_PT = 780f

    fun compute(duo: Boolean, widthPx: Int, heightPx: Int, density: Float): Float {
        if (widthPx <= 0 || heightPx <= 0) return 1f
        if (!duo) {
            val short = minOf(widthPx, heightPx) / density
            // Large screen with Duo style off, window too flat for the phone layout (unfolded foldable in landscape
            // ≈ 841 × 701 dp): the search pill lay over the last row
            val tall = heightPx / density
            if (short >= TABLET_WIDTH_PT && tall < MIN_FULL_SIZE_HEIGHT_PT) return (tall / PHONE_HEIGHT_PT).coerceAtLeast(MIN_FACTOR)
            val f = minOf(short / PHONE_WIDTH_PT, maxOf(widthPx, heightPx) / density / PHONE_HEIGHT_PT)
            return if (f >= 1f - SAME_SIZE_TOLERANCE) 1f else f.coerceAtLeast(MIN_FACTOR)
        }
        val unfolded = io.github.janhurn9400.liquidy.data.FoldableStyle.isWide(widthPx.toFloat(), heightPx.toFloat())
        val f = minOf(widthPx / density / (if (unfolded) DUO_WIDTH_PT else DUO_FOLDED_WIDTH_PT),
            heightPx / density / (if (unfolded) DUO_HEIGHT_PT else DUO_FOLDED_HEIGHT_PT))
        // The Duo itself and almost equally sized displays: unchanged
        return if (kotlin.math.abs(f - 1f) < SAME_SIZE_TOLERANCE) 1f else f.coerceIn(MIN_FACTOR, MAX_FACTOR)
    }

    fun update(f: Float) { factor = f }

    /** px per pt as the UI uses it (instead of displayMetrics.density). */
    fun density(c: Context): Float = c.resources.displayMetrics.density * factor
}
