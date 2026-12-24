package io.github.janhurn9400.liquidy.ui.lock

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
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }

    /** Unlocked by fingerprint or face while we were up. */
    private val unlocked = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = close()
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
        lock()
        LockScreen.unlocker = { action -> unlock(action) }
        // exported: USER_PRESENT comes from System UI (a protected broadcast, no app can fake it)
        registerReceiver(unlocked, IntentFilter(Intent.ACTION_USER_PRESENT), RECEIVER_EXPORTED)
        // Back closes nothing here
        onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) {}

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
                Box(Modifier.fillMaxSize().drawBehind { drawImage(wall) })
                m.Content(d, w.toFloat(), h.toFloat(), wall,
                    iconFor = { pkg, _ -> icons.getOrPut(pkg) { appIcon(pkg, d) } },
                    drawBackdrop = { drawImage(wall) }, onAddWallpaper = {})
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
        LockScreen.load(this)
        lock()
        model?.showNow()
    }

    override fun onResume() {
        super.onResume()
        NotificationStore.ensureBound(this)
        // woken within Android's "lock after" delay: there is no lock screen to stand in front of
        if (!keyguard.isKeyguardLocked && getSystemService(PowerManager::class.java).isInteractive) close()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(unlocked) }
        LockScreen.restricted = false; LockScreen.unlocker = null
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

    private companion object { const val ICON_PT = 40f }
}
