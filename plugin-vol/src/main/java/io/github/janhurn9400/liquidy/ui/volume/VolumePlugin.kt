package io.github.janhurn9400.liquidy.ui.volume

import android.accessibilityservice.AccessibilityService
import android.view.KeyEvent
import androidx.compose.runtime.Composable
import io.github.janhurn9400.liquidy.plugin.PluginHost
import io.github.janhurn9400.liquidy.plugins.VolPlugin

/** Entry of the volume plugin (plugin.json "entry"): the volume bar instead of Android's volume panel. */
class VolumePlugin : VolPlugin {
    override val id = VolPlugin.ID
    override fun onKey(service: AccessibilityService, event: KeyEvent) = VolumeHud.onKey(service, event)
    @Composable override fun PositionEditor(onDone: () -> Unit) = VolumeSetup(onDone)
    @Composable override fun Content(host: PluginHost) {}
}
