package io.github.janhurn9400.liquidy

import io.github.janhurn9400.liquidy.data.CcLayoutStore
import io.github.janhurn9400.liquidy.data.CcLayoutStore.Item
import org.junit.Assert.assertEquals
import org.junit.Test

class CcGroupTest {
    @Test fun aGroupStartsOnANewPageAndDoesNotFillEarlierHoles() {
        val items = listOf(Item("torch", 1, 1), Item("break:1", 4, 0), Item("timer", 1, 1))
        val at = CcLayoutStore.pack(items, 6)
        assertEquals(0 to 0, at["torch"])
        assertEquals(0 to 6, at["timer"])
        assertEquals(2, CcLayoutStore.pages(items, 6))
    }

    @Test fun anEmptyNewGroupIsAPageOfItsOwn() =
        assertEquals(2, CcLayoutStore.pages(listOf(Item("torch", 1, 1), Item("break:1", 4, 0)), 6))
}
