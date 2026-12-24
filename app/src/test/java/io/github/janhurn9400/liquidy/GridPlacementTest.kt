package io.github.janhurn9400.liquidy

import io.github.janhurn9400.liquidy.ui.home.GridPlacement
import org.junit.Assert.assertEquals
import org.junit.Test

/** Editing the home screen must never move icons that had no reason to move. Widgets are "W…" (2×2), "L…" (4×4). */
class GridPlacementTest {
    private val size: (String) -> Pair<Int, Int> = { k -> when (k[0]) { 'W' -> 2 to 2; 'L' -> 4 to 4; else -> 1 to 1 } }

    /** Top-left cell of every real item. */
    private fun cells(keys: List<String>) = GridPlacement.stripGaps(keys).zip(GridPlacement.placeReal(keys, size).toList()).toMap()
    private fun page(vararg at: Pair<String, Int>) = GridPlacement.canonical(at.toList(), size)

    @Test fun `lifting a widget leaves a hole of its size`() {
        val p = page("W" to 0, "a" to 2, "b" to 6, "c" to 8)
        assertEquals(mapOf("a" to 2, "b" to 6, "c" to 8), cells(GridPlacement.lift(p, "W", size)))
        assertEquals(mapOf("i" to 0, "a" to 2, "b" to 6, "c" to 8), cells(GridPlacement.lift(p, "W", size, instead = "i")))
    }

    @Test fun `an added widget takes empty cells before it pushes icons off the page`() {
        val p = page("a" to 0, "b" to 1, "y" to 20, "z" to 23)
        val after = GridPlacement.keepOnPage(listOf("W") + p, "W", size)
        assertEquals(mapOf("W" to 0, "a" to 2, "b" to 3, "y" to 20, "z" to 23), cells(after))
    }

    @Test fun `a widget dropped above icons in the last row lands where it was dropped`() {
        val p = page("a" to 0, "w" to 20, "x" to 21, "y" to 22, "z" to 23)
        val after = GridPlacement.placeAt(p, "W", 16, size)
        assertEquals(mapOf("a" to 0, "W" to 16, "w" to 18, "x" to 19, "y" to 22, "z" to 23), cells(after))
    }

    @Test fun `a widget grown at the bottom stays on its page and the icons make way`() {
        val p = page(*(0 until 16).map { "i$it" to it }.toTypedArray(), "L" to 16) // was 2×2 at cell 16
        val pages = GridPlacement.flow(listOf(GridPlacement.keepOnPage(p, "L", size)), size)
        assertEquals(8, cells(pages[0])["L"])
        assertEquals((0 until 16).map { "i$it" }, pages.flatMap(GridPlacement::stripGaps).filter { it != "L" })
    }

    @Test fun `empty cells on the next page take up what is pushed over`() {
        val full = (0 until 25).map { "i$it" }
        val next = page("y" to 4, "z" to 23)
        val after = GridPlacement.flow(listOf(full, next), size)
        assertEquals(mapOf("i24" to 0, "y" to 4, "z" to 23), cells(after[1]))
    }

    @Test fun `an icon lifted out of a folder moves nothing, also on a page full to the end`() {
        val p = page("a" to 0, "z" to 23)
        assertEquals(mapOf("a" to 0, "n" to 22, "z" to 23), cells(GridPlacement.addFree(p, "n", size)))
    }
}
