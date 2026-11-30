package io.github.janhurn9400.liquidy.plugins

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import io.github.janhurn9400.liquidy.plugin.LiquidyPlugin
import kotlinx.coroutines.CoroutineScope

/**
 * Hooks the home screen and the status overlay over apps use for the Control Center, implemented by :plugin-cc
 * (docs/PLUGINS.md). Plugin id "cc"; without it the top-right pull / the Duo status column open Android's quick settings.
 */
interface CcPlugin : LiquidyPlugin {
    fun createModel(scope: CoroutineScope): CcModel

    companion object {
        const val ID = "cc"
        const val ENTRY = "io.github.janhurn9400.liquidy.ui.control.ControlCenterPlugin"
    }
}

interface CcModel {
    /** 0 closed … 1 open (snapshot state, observable): drives the home blur and the status column fade. */
    val shown: Float
    val open: Boolean
    /** Something of the panel is still on screen (incl. the Duo column folding back). */
    val visible: Boolean
    /** iPhone Duo style (foldables). */
    var duo: Boolean
    /** Duo: the status column unfolding out of the ring (0 = folded) and its speed — the overlay over apps hands the
     *  symbols back only once it has settled. */
    val unfoldValue: Float
    val unfoldVelocity: Float
    /** Finger [pt] below where the pull started. */
    fun pull(pt: Float, screenPt: Float)
    /** [velocity] pt/s, positive = down. */
    fun release(velocity: Float)
    fun show(velocity: Float = 0f)
    fun hide(velocity: Float = 0f)
    /** Back/home: gallery → edit mode → big module → closed. */
    fun back()

    /** Full-screen Control Center; parameters as in ui.control.ControlCenter. */
    @Composable
    fun Content(
        density: Float, screenW: Float, screenH: Float,
        duo: Boolean = false, unfolded: Boolean = false, statusColumnX: Float = 0f,
        drawBackdrop: (DrawScope.() -> Unit)? = null,
        statusBase: Color = Color.White,
        statusStartScale: Float = 1f, statusStartShiftY: Float = 0f, statusStartShiftX: Float = 0f,
    )
}
