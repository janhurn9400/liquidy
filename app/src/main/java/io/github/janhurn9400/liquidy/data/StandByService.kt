package io.github.janhurn9400.liquidy.data

import android.service.dreams.DreamService
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import io.github.janhurn9400.liquidy.ui.standby.StandByScreen

/**
 * StandBy: Android's screen saver is the counterpart (it starts while charging). Chosen once in Android's
 * Settings › Display › Screen saver. Swiping changes pages and faces, a tap leaves.
 */
class StandByService : DreamService() {
    private var owner: OverlayOwner? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = true
        isFullscreen = true
        isScreenBright = false
        val o = OverlayOwner().also { owner = it; it.start() }
        window.decorView.apply { setViewTreeLifecycleOwner(o); setViewTreeSavedStateRegistryOwner(o) }
        setContentView(ComposeView(this).apply {
            setViewTreeLifecycleOwner(o); setViewTreeSavedStateRegistryOwner(o)
            setContent { StandByScreen(onExit = ::wakeUp) }
        })
    }

    override fun onDetachedFromWindow() {
        owner?.stop(); owner = null
        super.onDetachedFromWindow()
    }
}
