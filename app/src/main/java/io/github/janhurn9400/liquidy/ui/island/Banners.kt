package io.github.janhurn9400.liquidy.ui.island

import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.graphics.PixelFormat
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import io.github.janhurn9400.liquidy.R
import io.github.janhurn9400.liquidy.data.NotificationStore
import io.github.janhurn9400.liquidy.data.OverlayOwner
import io.github.janhurn9400.liquidy.data.Privileged
import io.github.janhurn9400.liquidy.data.ScreenBackdrop
import io.github.janhurn9400.liquidy.data.SecureSettings
import io.github.janhurn9400.liquidy.data.StatusOverlay
import io.github.janhurn9400.liquidy.design.IslandLayout as L
import io.github.janhurn9400.liquidy.design.NcLayout
import io.github.janhurn9400.liquidy.motion.Motion
import io.github.janhurn9400.liquidy.ui.Inter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Notification banners like the original's instead of Android's own: a glass card zooms out from the left at the top, stays 5 s, tap =
 * open, swipe up = away. Android's pop-ups must be off for that or both would show: its global switch
 * `heads_up_notifications_enabled` (sound and vibration stay), which only works with the secure-settings permission, root
 * or Shizuku — without it banners can't be turned on. Turning banners off puts the switch back.
 */
object Banners {
    private const val PREFS = "banners"
    private const val HEADS_UP = "heads_up_notifications_enabled"

    var enabled by mutableStateOf(false)
        private set

    fun possible(c: Context) = SecureSettings.granted(c) || Privileged.via != Privileged.Via.None

    fun load(c: Context) { enabled = prefs(c).getBoolean("on", false) }

    /** false = Android's pop-ups couldn't be switched, nothing changed. */
    fun set(c: Context, on: Boolean): Boolean {
        if (on && !headsUp(c, false)) return false
        if (!on) { headsUp(c, true); hide() }
        enabled = on
        prefs(c).edit().putBoolean("on", on).apply()
        return true
    }

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Remembers whether WE switched the pop-ups off — someone who had them off before keeps them off. */
    private fun headsUp(c: Context, on: Boolean): Boolean {
        val was = Settings.Global.getInt(c.contentResolver, HEADS_UP, 1) != 0
        if (was == on) return true
        if (on && !prefs(c).getBoolean("switched", false)) return true
        val ok = runCatching { SecureSettings.granted(c) && Settings.Global.putInt(c.contentResolver, HEADS_UP, if (on) 1 else 0) }.getOrDefault(false) ||
            Privileged.run("settings put global $HEADS_UP ${if (on) 1 else 0}")
        if (ok) prefs(c).edit().putBoolean("switched", !on).apply()
        return ok
    }

    private var host: AccessibilityService? = null
    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null
    private var item by mutableStateOf<NotificationStore.Item?>(null)
    private var shot by mutableStateOf<ImageBitmap?>(null)

    fun attach(s: AccessibilityService) { host = s; load(s); if (enabled) headsUp(s, false) }

    /** The service is gone: Android has to show its own pop-ups again, or nothing would. */
    fun detach() {
        host?.let { if (enabled) headsUp(it, true) }
        hide(); host = null
    }

    /** From the notification listener, after the store has read the notification. */
    internal fun onPosted(l: NotificationListenerService, sbn: StatusBarNotification, ranking: NotificationListenerService.RankingMap?) {
        if (!enabled || host == null) return
        val again = item?.key == sbn.key
        if (!pops(l, sbn, ranking)) { if (again) NotificationStore.items.firstOrNull { it.key == sbn.key }?.let { item = it }; return }
        if (StatusOverlay.screenLocked || IslandOverlay.covered) return
        val pm = l.getSystemService(android.os.PowerManager::class.java)
        if (pm?.isInteractive != true) return
        val n = NotificationStore.items.firstOrNull { it.key == sbn.key } ?: return
        if (n.pkg == StatusOverlay.frontApp && !StatusOverlay.atHome) return // the app in front shows it itself
        show(n)
    }

    private val alerted = HashMap<String, Long>()

    /** The conditions under which Android itself would pop it up: importance, Do Not Disturb, no silent update. */
    internal fun pops(l: Context, sbn: StatusBarNotification, ranking: NotificationListenerService.RankingMap?): Boolean {
        val n = sbn.notification
        val known = alerted.put(sbn.key, sbn.postTime)
        if (alerted.size > MAX_KNOWN) alerted.keys.retainAll(NotificationStore.items.map { it.key }.toSet() + sbn.key)
        if (known != null && (known == sbn.postTime || n.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)) return false
        if (sbn.isOngoing || n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return false
        if (sbn.packageName == l.packageName && n.flags and Notification.FLAG_LOCAL_ONLY != 0) return false
        val r = NotificationListenerService.Ranking()
        if (ranking == null || !ranking.getRanking(sbn.key, r)) return false
        return r.importance >= NotificationManager.IMPORTANCE_HIGH && r.matchesInterruptionFilter() && !r.isSuspended
    }

    private fun show(n: NotificationStore.Item) {
        val s = host ?: return
        if (view != null) { item = n; return } // the card on screen takes the new content and stays longer
        shot = null
        ScreenBackdrop.capture(s) { shot = it }
        item = n
        val wm = s.getSystemService(WindowManager::class.java)
        val d = s.resources.displayMetrics.density
        val top = wm.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.statusBars() or
            android.view.WindowInsets.Type.displayCutout()).top
        val o = OverlayOwner().also { owner = it; it.start() }
        val v = ComposeView(s).apply {
            setViewTreeLifecycleOwner(o); setViewTreeSavedStateRegistryOwner(o)
            setContent { Banner(d) }
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            y = top + (L.BANNER_TOP * d).roundToInt()
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            title = "Liquidy banner"
        }
        runCatching { wm.addView(v, lp); view = v }.onFailure { android.util.Log.w("Banners", "addView", it); o.stop(); owner = null }
    }

    private fun hide() {
        val v = view ?: return
        view = null; item = null; shot = null
        runCatching { host?.getSystemService(WindowManager::class.java)?.removeView(v) }
        owner?.stop(); owner = null
    }

    @Composable
    private fun Banner(d: Float) {
        val n = item ?: return
        val scope = rememberCoroutineScope()
        val y = remember { Animatable(OUT) } // px from its place; starts above the screen
        val appear = remember { Animatable(0f) } // 0 = small and blurred at the left end, 1 = in place
        var h by remember { mutableStateOf(0) }
        fun out() = -(h + (view?.let { (it.layoutParams as? WindowManager.LayoutParams)?.y } ?: 0)).toFloat() - 20f * d
        suspend fun leave(v: Float = 0f) { y.animateTo(out(), Motion.bannerOut.spec(), v); hide() }
        LaunchedEffect(n.key, n.time, n.text) {
            androidx.compose.runtime.withFrameNanos { }
            if (y.value == OUT) y.snapTo(0f)
            // on its own scope: touching the card cancels this effect, the arrival must still finish
            scope.launch { appear.animateTo(1f, Motion.bannerAppear.spec()) }
            y.animateTo(0f, Motion.bannerIn.spec())
            delay(Motion.bannerStay.value.toLong())
            leave()
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Card(n, Modifier.widthIn(max = NcLayout.maxWidth.value.dp).onSizeChanged { h = it.height }
                .graphicsLayer {
                    val p = appear.value
                    val s = L.BANNER_FROM + (1f - L.BANNER_FROM) * p
                    scaleX = s; scaleY = s
                    transformOrigin = TransformOrigin(L.BANNER_PIVOT_X, 0.5f)
                    translationY = y.value
                    alpha = if (y.value == OUT) 0f else (p * 2f).coerceIn(0f, 1f)
                    val blur = (1f - p) * L.BANNER_BLUR * density
                    renderEffect = if (blur > 0.5f) BlurEffect(blur, blur, TileMode.Decal) else null
                }
                .pointerInput(n.key) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume()
                        val tracker = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
                        val start = y.value
                        // the card moves under the finger: measure in screen terms
                        var dy = 0f; var dragging = false
                        while (true) {
                            val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            val now = c.position.y + (y.value - start) - down.position.y
                            tracker.addPosition(c.uptimeMillis, androidx.compose.ui.geometry.Offset(0f, now))
                            if (!c.pressed) break
                            if (!dragging && kotlin.math.abs(now) > viewConfiguration.touchSlop) dragging = true
                            if (dragging) {
                                dy = now; c.consume()
                                scope.launch { y.snapTo(start + if (dy < 0) dy else Motion.rubberBand(dy, size.height.toFloat())) }
                            }
                        }
                        val v = tracker.calculateVelocity().y
                        val s = host
                        when {
                            !dragging -> { if (s != null) NotificationStore.open(s, n); scope.launch { leave() } }
                            dy < -size.height * AWAY_SHARE || v < -AWAY_V * d -> scope.launch { leave(v) }
                            // back to its place, and away on its own a little later
                            else -> scope.launch { y.animateTo(0f, Motion.bannerIn.spec()); delay(Motion.bannerStay.value.toLong() / 2); leave() }
                        }
                    }
                })
        }
    }

    @Composable
    private fun Card(n: NotificationStore.Item, modifier: Modifier) {
        val shape = io.github.janhurn9400.liquidy.glass.glassRect(NcLayout.cardCorner.value.dp)
        val back = shot
        Box(modifier.fillMaxWidth().padding(horizontal = NcLayout.side.value.dp)) {
            // glass over a still of what lies behind; a dark card where Android gives no picture (secure apps)
            if (back != null) io.github.janhurn9400.liquidy.glass.WallpaperGlass(back, shape, Modifier.matchParentSize(), blur = GLASS_BLUR.dp,
                whiteTint = 0f, blackTint = GLASS_DARK, soft = null, softAmount = { 0f })
            else Box(Modifier.matchParentSize().clip(shape).background(FALLBACK))
            Row(Modifier.padding(horizontal = NcLayout.padH.value.dp, vertical = NcLayout.padV.value.dp), verticalAlignment = Alignment.CenterVertically) {
                val size = NcLayout.icon.value.dp
                val face = if (n.messages.isNotEmpty()) n.largeIcon else null
                (face ?: n.appIcon)?.let {
                    Image(it, null, Modifier.size(size).clip(if (face != null) CircleShape else RoundedCornerShape(size * 0.225f)), contentScale = ContentScale.Crop)
                    Spacer(Modifier.width(NcLayout.iconGap.value.dp))
                }
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText(n.title?.toString()?.takeIf { it.isNotBlank() } ?: n.appLabel, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = NcLayout.title.value.sp, color = Color.White))
                        Spacer(Modifier.width(6.dp))
                        BasicText(stringResource(R.string.banner_now), style = TextStyle(fontFamily = Inter, fontSize = NcLayout.time.value.sp, color = Color.White.copy(alpha = 0.6f)))
                    }
                    val body = n.messages.lastOrNull()?.text?.toString() ?: n.text?.toString().orEmpty()
                    if (body.isNotBlank()) BasicText(body, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = Inter, fontSize = NcLayout.body.value.sp, color = Color.White.copy(alpha = 0.92f)))
                }
            }
        }
    }

    private const val OUT = -1e6f        // not placed yet
    private const val AWAY_SHARE = 0.3f
    private const val AWAY_V = 300f      // pt/s
    private const val GLASS_BLUR = 14f
    private const val GLASS_DARK = 0.32f
    private val FALLBACK = Color(0xF02C2C2E)
    private const val MAX_KNOWN = 200
}
