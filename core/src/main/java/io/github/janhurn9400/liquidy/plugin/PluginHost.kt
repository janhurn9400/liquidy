package io.github.janhurn9400.liquidy.plugin

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf

/**
 * What the app offers a loaded plugin (docs/PLUGINS.md). Plugins are built in lockstep with the app, so this is not a
 * stable public API: it may change in any release, the plugin ZIP of the same build changes with it.
 */
interface PluginHost {
    /** Application context (plugin code runs in the app's process with the app's class loader as parent). */
    val context: Context
    /** versionCode of the running app; a plugin ZIP is only accepted for the exact build it was made with. */
    val appVersionCode: Int
    /** Asks the host to hide the plugin's UI again (e.g. a closing gesture finished). */
    fun close()
}

/**
 * Entry point of a plugin. The class named in plugin.json ("entry") implements this and has a public no-arg
 * constructor. Phase 2/3 add the CC/NC hooks (model, pull, release, back, open) as sub-interfaces.
 */
interface LiquidyPlugin {
    val id: String
    fun onLoad(host: PluginHost) {}
    @Composable fun Content(host: PluginHost)
}

/** Loaded plugins by id; observable from Compose (the home screen reads e.g. `Plugins.loaded["cc"]`, null = not installed). */
object Plugins {
    val loaded = mutableStateMapOf<String, LiquidyPlugin>()
}
