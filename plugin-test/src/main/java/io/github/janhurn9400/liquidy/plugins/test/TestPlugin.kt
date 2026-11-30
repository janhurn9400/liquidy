package io.github.janhurn9400.liquidy.plugins.test

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.plugin.LiquidyPlugin
import io.github.janhurn9400.liquidy.plugin.PluginHost

/** Spike plugin: exercises state, effects, an interruptible spring, a :core resource and a host callback. */
class TestPlugin : LiquidyPlugin {
    override val id = "test"

    @Composable
    override fun Content(host: PluginHost) {
        var taps by remember { mutableIntStateOf(0) }
        val scale = remember { Animatable(0.6f) }
        LaunchedEffect(taps) {
            scale.snapTo(if (taps == 0) 0.6f else 0.85f)
            scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
        }
        Box(Modifier.fillMaxSize().background(Color(0x99000000)), contentAlignment = Alignment.Center) {
            Column(
                Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }
                    .background(Color(0xFF2C2C2E), RoundedCornerShape(28.dp)).padding(28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val white = TextStyle(color = Color.White, fontSize = 20.sp)
                BasicText("Liquidy test plugin (DexClassLoader)", style = white)
                BasicText(stringResource(io.github.janhurn9400.liquidy.core.R.string.plugin_spike_hello), style = white)
                BasicText("app versionCode ${host.appVersionCode} · taps $taps", style = white)
                Box(Modifier.size(64.dp).background(Color(0xFF0A84FF), RoundedCornerShape(32.dp)).clickable { taps++ })
                BasicText("Close", style = white.copy(color = Color(0xFF0A84FF)), modifier = Modifier.clickable { host.close() })
            }
        }
    }
}
