package io.github.janhurn9400.liquidy.plugins

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.plugin.Plugins

/**
 * Phase-1 spike UI (debug builds only): shows download progress and then the loaded plugin's Composable.
 * `adb shell am start -n io.github.janhurn9400.liquidy/.MainActivity --es testplugin http://10.0.2.2:8765/liquidy-test.zip`
 * Throwaway — replaced by Settings › Plugins in phase 5 (docs/PLUGINS.md).
 */
object PluginSpike {
    var showing by mutableStateOf<String?>(null)
}

@Composable
fun PluginSpikeOverlay() {
    val st = PluginInstaller.state
    val id = PluginSpike.showing
    val plugin = id?.let { Plugins.loaded[it] }
    if (plugin != null) {
        val ctx = LocalContext.current
        val host = remember(ctx) { SpikeHost(ctx.applicationContext) }
        plugin.Content(host)
        return
    }
    val text = when (st) {
        is PluginInstaller.State.Downloading -> "Downloading plugin… ${st.read} / ${if (st.total > 0) st.total else "?"} bytes"
        PluginInstaller.State.Verifying -> "Verifying signature…"
        is PluginInstaller.State.Failed -> "Plugin failed: ${st.message} (tap to dismiss)"
        else -> return
    }
    var dismissed by remember(st) { mutableStateOf(false) }
    if (dismissed) return
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(360.dp).background(Color(0xEE1C1C1E), RoundedCornerShape(20.dp))
                .clickable { dismissed = true }.padding(20.dp)
        ) {
            BasicText(text, style = TextStyle(color = Color.White, fontSize = 16.sp))
            if (st is PluginInstaller.State.Downloading && st.total > 0) {
                Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(4.dp).background(Color(0x33FFFFFF))) {
                    Box(Modifier.fillMaxWidth(st.read.toFloat() / st.total).height(4.dp).background(Color(0xFF0A84FF)))
                }
            }
        }
    }
}
