package io.github.janhurn9400.liquidy.ui.lock

import io.github.janhurn9400.liquidy.plugins.CcPlugin
import io.github.janhurn9400.liquidy.plugins.CcModel
import io.github.janhurn9400.liquidy.design.StatusOverlayLayout
import io.github.janhurn9400.liquidy.design.DesignTokens
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.os.Bundle
import android.os.PowerManager
import android.window.OnBackInvokedDispatcher
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.core.graphics.drawable.toBitmap
import io.github.janhurn9400.liquidy.data.LockScreen
import io.github.janhurn9400.liquidy.data.NotificationStore
import io.github.janhurn9400.liquidy.data.StatusOverlay
import io.github.janhurn9400.liquidy.plugins.NcModel
import io.github.janhurn9400.liquidy.plugins.NcPlugin
import kotlinx.coroutines.flow.filter

/**
 * "Show on Wake": the Notification Center, already down, over Android's keyguard. A swipe up (the same gesture that
 * closes it) asks Android to unlock; Android stays in charge of the PIN and fingerprint. What may be seen and done
 * while locked is decided by [LockScreen.restricted] / [LockScreen.redact].
 */
class LockScreenActivity : ComponentActivity() {
    private var model: NcModel? = null
    private var control: CcModel? = null
    private val search by lazy { LockSearch(this) }
    private val today by lazy { LockToday(this) }
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }

    /** Unlocked by fingerprint or face while we were up. */
    private val unlocked = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { if (!customising) close() }
    }
    /** Unlocked from here to change the Lock Screen: it stays up for that. */
    private var customising = false

    private fun customise() {
        customising = true
        keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() { LockScreen.restricted = false; model?.openGallery() }
            override fun onDismissCancelled() { customising = false; model?.showNow() }
            override fun onDismissError() {
                if (keyguard.isKeyguardLocked) { customising = false; model?.showNow() } else { LockScreen.restricted = false; model?.openGallery() }
            }
        })
    }

    private fun editorBars(editing: Boolean) {
        val bars = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
        bars.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (editing) bars.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
        else bars.show(androidx.core.view.WindowInsetsCompat.Type.statusBars())
        StatusOverlay.setLockEditing(editing)
    }

    override fun onStop() {
        super.onStop()
        // left for somewhere else while changing it (Home): don't stay behind over the next lock
        if (customising && !keyguard.isKeyguardLocked) close()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        window.setDecorFitsSystemWindows(false)
        window.isNavigationBarContrastEnforced = false
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        io.github.janhurn9400.liquidy.plugins.PluginInstaller.loadAll(this)
        val plugin = io.github.janhurn9400.liquidy.plugin.Plugins.loaded[NcPlugin.ID] as? NcPlugin ?: run { close(); return }
        LockScreen.load(this)
        // the service may wake this process for the lock screen alone: locked and hidden apps must be known here too
        io.github.janhurn9400.liquidy.data.AppLocks.load(this)
        io.github.janhurn9400.liquidy.data.AppSearch.load(this)
        lock()
        LockScreen.unlocker = { action -> unlock(action) }
        LockScreen.customise = { customise() }
        LockScreen.search = search; LockScreen.widgets = today
        io.github.janhurn9400.liquidy.design.IconAppearance.load(this)
        io.github.janhurn9400.liquidy.data.FontChoice.load(this)
        io.github.janhurn9400.liquidy.data.FoldableStyle.load(this)
        // exported: USER_PRESENT comes from System UI (a protected broadcast, no app can fake it)
        registerReceiver(unlocked, IntentFilter(Intent.ACTION_USER_PRESENT), RECEIVER_EXPORTED)
        // Back closes nothing here but what was opened on top
        onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) {
            // gallery or editor first: its own Back steps out one layer at a time
            val editor = model?.takeIf { it.customising }
            if (editor != null) editor.back(this)
            else if (!search.back() && !today.back()) control?.takeIf { it.visible }?.back()
        }
        val cc = io.github.janhurn9400.liquidy.plugin.Plugins.loaded[CcPlugin.ID] as? CcPlugin

        val icons = HashMap<String, ImageBitmap?>()
        setContent {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val w = constraints.maxWidth; val h = constraints.maxHeight
                val d = LocalDensity.current.density
                val wall = remember(w, h) {
                    StatusOverlay.homeWallpaper?.let {
                        if (it.width == w && it.height == h) it else Bitmap.createScaledBitmap(it.asAndroidBitmap(), w, h, true).asImageBitmap()
                    } ?: io.github.janhurn9400.liquidy.glass.Wallpaper.generate(w, h)
                }
                val scope = rememberCoroutineScope()
                val m = remember { plugin.createModel(scope, {}, {}).also { model = it } }
                val c = remember { cc?.createModel(scope).also { control = it } }
                // the Lock Screen blurs behind an open Control Center like the Home Screen does
                Box(Modifier.fillMaxSize().graphicsLayer {
                    val r = (c?.shown ?: 0f).coerceIn(0f, 1f) * DesignTokens.ccBlur.value * d
                    renderEffect = if (r > 0.5f) BlurEffect(r, r, TileMode.Clamp) else null
                }) {
                    Box(Modifier.fillMaxSize().drawBehind { drawImage(wall) })
                    m.Content(d, w.toFloat(), h.toFloat(), wall,
                        iconFor = { pkg, _ -> icons.getOrPut(pkg) { appIcon(pkg, d) } },
                        drawBackdrop = { drawImage(wall) }, onAddWallpaper = {})
                }
                today.Content(wall)
                search.Content(wall)
                // Control Center: pull down from the top right [iPhone User Guide], if allowed while locked. A pull that
                // starts in the status bar itself is Android's and can't be taken over.
                // Not over the gallery or editor: the zone would take the taps meant for Done.
                if (c != null && !m.customising && LockScreen.allows(LockScreen.Access.ControlCenter)) {
                    Box(Modifier.align(Alignment.TopEnd).fillMaxWidth(StatusOverlayLayout.PHONE_ZONE_SHARE)
                        .height(CC_ZONE_PT.dp).pointerInput(c) {
                            var pulled = 0f
                            val tracker = VelocityTracker()
                            detectVerticalDragGestures(
                                onDragStart = { pulled = 0f; tracker.resetTracking() },
                                onDragEnd = { c.release(tracker.calculateVelocity().y / d) },
                                onDragCancel = { c.release(0f) },
                            ) { change, dy ->
                                change.consume()
                                pulled += dy
                                tracker.addPosition(change.uptimeMillis, change.position)
                                c.pull((pulled / d).coerceAtLeast(0f), h / d)
                            }
                        })
                    if (c.visible) c.Content(d, w.toFloat(), h.toFloat(), drawBackdrop = { drawImage(wall) })
                }
                // gallery and editor put Cancel / Done at the top: the status bar makes way, like on the original
                LaunchedEffect(m) { snapshotFlow { m.customising }.collect { editorBars(it) } }
                LaunchedEffect(m) {
                    m.showNow()
                    // swiped away: unlock (and come back down if the PIN screen is cancelled)
                    snapshotFlow { !m.open && m.shown <= 0.001f }.filter { it }.collect { unlock(null) }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent) // the screen went off again: fresh, fully down
        customising = false
        // still in the gallery or an editor from before: those need the passcode again
        model?.leaveEditing(this)
        LockScreen.load(this)
        lock()
        control?.takeIf { it.open }?.hide()
        search.hide(); today.hide()
        model?.showNow()
    }

    override fun onResume() {
        super.onResume()
        NotificationStore.ensureBound(this)
        // woken within Android's "lock after" delay: there is no lock screen to stand in front of
        if (!customising && !keyguard.isKeyguardLocked && getSystemService(PowerManager::class.java).isInteractive) close()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(unlocked) }
        LockScreen.restricted = false; LockScreen.unlocker = null; LockScreen.customise = null
        StatusOverlay.setLockEditing(false)
        LockScreen.search = null; LockScreen.widgets = null
        super.onDestroy()
    }

    private fun lock() {
        // still up from before (screen off and on again): what was new stays new
        if (!LockScreen.restricted) LockScreen.lockedSince = System.currentTimeMillis()
        LockScreen.secure = keyguard.isDeviceSecure
        LockScreen.restricted = true
    }

    private fun unlock(action: (() -> Unit)?) {
        keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() {
                LockScreen.restricted = false
                action?.invoke()
                close()
            }
            override fun onDismissCancelled() { model?.showNow() }
            override fun onDismissError() {
                if (keyguard.isKeyguardLocked) model?.showNow() else { LockScreen.restricted = false; action?.invoke(); close() }
            }
        })
    }

    private fun close() {
        finish()
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        else @Suppress("DEPRECATION") overridePendingTransition(0, 0)
    }

    private fun appIcon(pkg: String, density: Float): ImageBitmap? = runCatching {
        val size = (ICON_PT * density).toInt()
        packageManager.getApplicationIcon(pkg).toBitmap(size, size).asImageBitmap()
    }.getOrNull()

    private companion object {
        const val ICON_PT = 40f
        /** How far down from the top a pull for the Control Center may start: below Android's status bar. */
        const val CC_ZONE_PT = 90
    }
}
