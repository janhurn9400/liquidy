package io.github.janhurn9400.liquidy.plugins

import android.content.Context
import android.os.UserHandle
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import io.github.janhurn9400.liquidy.plugin.LiquidyPlugin
import kotlinx.coroutines.CoroutineScope

/**
 * Hooks the home screen uses for the Notification Center, implemented by :plugin-nc (docs/PLUGINS.md). Lives in the app
 * because the plugin is compiled against the app's classes (lockstep build) — no :core split needed.
 * Plugin id "nc"; without it the top-left pull opens Android's notification shade.
 */
interface NcPlugin : LiquidyPlugin {
    /** One model per home screen. [onHideFromOpen]/[onUnlock]: the home icons zoom in like unlocking. */
    fun createModel(scope: CoroutineScope, onHideFromOpen: () -> Unit, onUnlock: () -> Unit): NcModel

    companion object {
        const val ID = "nc"
        /** Entry class; in debug builds it is compiled into the app (bundled), in release builds it is downloaded. */
        const val ENTRY = "io.github.janhurn9400.liquidy.ui.notifications.NotificationCenterPlugin"
    }
}

interface NcModel {
    val open: Boolean
    /** How far the sheet is down, 0…1 (for the status symbols drawn above it). */
    val shown: Float
    /** Editing the lock screen or in its gallery: no status symbols then (like the original). */
    val customising: Boolean
    /** Pull from the home screen: [fingerPt] = finger y in pt. */
    fun pull(fingerPt: Float, screenPt: Float)
    /** [velocity] pt/s, positive = down. */
    fun release(velocity: Float, screenPt: Float)
    fun show(vp: Float = 0f)
    /** Already down, without the pull: the lock screen is there when the display wakes. */
    fun showNow()
    /** The Lock Screen gallery, where faces are switched and customised. */
    fun openGallery() {}
    /** Out of the gallery and the editors at once, unsaved changes dropped: the Lock Screen is locked again. */
    fun leaveEditing(c: Context) {}
    fun hide(vp: Float = 0f, unlock: Boolean = true)
    /** Back: sheet → edit view → gallery → closed. */
    fun back(c: Context)
    /** Debug `--ez testbg`: stripes wallpaper for 1:1 glass comparisons. */
    fun debugStripes(on: Boolean)

    @Composable
    fun Content(
        density: Float, screenW: Float, screenH: Float, wallpaper: ImageBitmap,
        iconFor: (String, UserHandle) -> ImageBitmap?,
        drawBackdrop: DrawScope.() -> Unit,
        onAddWallpaper: () -> Unit,
        /** An app-like full-screen page (Launcher Settings) is in front of the home: closing from open keeps the NC's
         *  own wallpaper below the rising sheet until the end (user's iPhone, over an app), instead of the home's. */
        overApp: Boolean = false,
    )
}
