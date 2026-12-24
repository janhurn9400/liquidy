package io.github.janhurn9400.liquidy.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/**
 * For text in measured, fixed-size places (icon labels, capsule buttons, editor captions): Android's font size setting
 * does not enlarge it, like the original's Home Screen and editors. A smaller setting still applies. Lists, settings and
 * notifications keep following the setting.
 */
@Composable
fun FixedTextSize(content: @Composable () -> Unit) {
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, minOf(d.fontScale, 1f)), content = content)
}
