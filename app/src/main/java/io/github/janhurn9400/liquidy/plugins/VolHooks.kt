package io.github.janhurn9400.liquidy.plugins

import android.accessibilityservice.AccessibilityService
import android.view.KeyEvent
import androidx.compose.runtime.Composable
import io.github.janhurn9400.liquidy.plugin.LiquidyPlugin

/**
 * Hooks for the volume plugin (:plugin-vol, docs/PLUGINS.md). Plugin id "vol". The app's accessibility service
 * ([io.github.janhurn9400.liquidy.data.PowerButtonService]) filters the volume keys only while it is loaded and hands
 * them over; without it Android's own volume panel shows as usual.
 */
interface VolPlugin : LiquidyPlugin {
    /** A volume key event from the accessibility service. true = handled (Android neither changes nor shows anything). */
    fun onKey(service: AccessibilityService, event: KeyEvent): Boolean

    /** Full-screen editor (after "Activate" and from Settings › Plugins): drag the bar next to the volume buttons. */
    @Composable
    fun PositionEditor(onDone: () -> Unit)

    companion object {
        const val ID = "vol"
        const val ENTRY = "io.github.janhurn9400.liquidy.ui.volume.VolumePlugin"
    }
}
