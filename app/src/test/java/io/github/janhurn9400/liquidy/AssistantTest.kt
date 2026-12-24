package io.github.janhurn9400.liquidy

import io.github.janhurn9400.liquidy.data.assistant.LocalAssistant
import io.github.janhurn9400.liquidy.data.assistant.Lookups
import io.github.janhurn9400.liquidy.data.assistant.Model
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantTest {
    private val apps = listOf("Maps", "Google Maps", "Camera", "Cam Scanner", "Mail")

    @Test fun theNamedAppWins() {
        assertEquals(0, LocalAssistant.matchApp(apps, "maps"))
        assertEquals(1, LocalAssistant.matchApp(apps, "google"))
        assertEquals(2, LocalAssistant.matchApp(apps, "came"))
        assertNull(LocalAssistant.matchApp(apps, "spotify"))
        assertNull(LocalAssistant.matchApp(apps, "  "))
    }

    @Test fun ownSearchServerMustBeEncrypted() {
        assertEquals("https://search.example", Lookups.searxBase(" search.example/ "))
        assertEquals("https://search.example", Lookups.searxBase("https://search.example"))
        assertNull(Lookups.searxBase("http://192.168.1.2"))
        assertNull(Lookups.searxBase("not an address"))
        assertNull(Lookups.searxBase(""))
    }

    @Test fun everyModelIsPinned() {
        Model.entries.forEach {
            assertTrue(it.url.startsWith("https://huggingface.co/"))
            assertEquals(40, it.revision.length)
            assertTrue(it.sha256.matches(Regex("[0-9a-f]{64}")))
        }
    }
}
