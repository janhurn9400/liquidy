package io.github.janhurn9400.liquidy

import io.github.janhurn9400.liquidy.data.ScreenTime
import io.github.janhurn9400.liquidy.data.shellQuote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SafetyTest {
    @Test fun `shellQuote keeps any name one word`() {
        for (name in listOf("a/b\$Inner", "x'; echo INJECTED; '", "a;reboot", "\$(id) `id`", "two\nlines")) {
            val out = ProcessBuilder("sh", "-c", "printf %s ${shellQuote(name)}").start().inputStream.bufferedReader().readText()
            assertEquals(name, out)
        }
    }

    /** A privileged permission missing from the module's list can keep a phone from booting. */
    @Test fun `the Magisk module allows every privileged permission the app asks for`() {
        val privileged = listOf("WRITE_SECURE_SETTINGS", "PACKAGE_USAGE_STATS", "CONTROL_REMOTE_APP_TRANSITION_ANIMATIONS")
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val allowed = File("../tools/magisk-module/system/etc/permissions/privapp-permissions-ioshome.xml").readText()
        for (p in privileged) if ("android.permission.$p\"" in manifest) assertTrue(p, "\"android.permission.$p\"" in allowed)
    }

    @Test fun `only one app counts at a time`() {
        val day = ScreenTime.sum(listOf(Triple("a", 0L, true), Triple("b", 10L, true), Triple(ScreenTime.NOTHING, 30L, false)), 100L)
        assertEquals(mapOf("a" to 10L, "b" to 20L), day)
    }

    @Test fun `the cloud backup names nothing private`() {
        val rules = File("src/main/res/xml/data_extraction_rules.xml").readText()
        val included = Regex("""path="([^"]+)\.xml"""").findAll(rules).map { it.groupValues[1] }.toSet()
        assertTrue("layout" in included)
        for (p in listOf("app_locks", "search", "suggestions", "recents", "muted_apps", "notification_options", "weather"))
            assertTrue(p, p !in included)
    }
}
