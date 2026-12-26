package io.github.janhurn9400.liquidy.ui.volume

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.PowerManager
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import io.github.janhurn9400.liquidy.data.OverlayOwner
import io.github.janhurn9400.liquidy.design.VolLayout
import io.github.janhurn9400.liquidy.motion.Motion
import io.github.janhurn9400.liquidy.ui.Inter
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The volume bar over everything (accessibility overlays of the app's service), like the original
 * [MEASURED user's iPhone recordings 12-01 17:19 + 17:23]:
 * - the first press: a big glass pill grows out of the edge beside the buttons ([VolumePosition]);
 * - the next presses: it turns into a thin bar (M-VOL.morph); ≈ 1 s after the last one it slides back into the edge;
 * - while a button is held a dark crescent bulges in from the edge at that button and pushes the bar in;
 * - held at full / empty, the bar stretches that way and gets thinner, springing back on release;
 * - a tap turns it into the big pill with "Volume" above it (behind dims); a drag sets the volume, past the ends the
 *   pill stretches like the Control Center's sliders.
 * The buttons change the media volume (as on the original); calls and the screen being off stay Android's.
 */
object VolumeHud {
    // the UI dispatcher brings the frame clock the springs need (MainScope has none — crashed on the first press)
    // + the system's animator duration scale (developer option): the overlay's springs ignored it — outside a composition
    //   nothing provides MotionDurationScale
    private val motionScale = object : androidx.compose.ui.MotionDurationScale {
        override val scaleFactor: Float get() = android.animation.ValueAnimator.getDurationScale()
    }
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + androidx.compose.ui.platform.AndroidUiDispatcher.Main + motionScale)
    /** Timers follow a slowed-down animation scale too (never shorter than normal: "animations off" keeps them). */
    private fun scaled(ms: Long) = (ms * android.animation.ValueAnimator.getDurationScale().coerceAtLeast(1f)).toLong()
    private val slide = Animatable(0f)   // 0 inside the edge … 1 out at its gap (M-VOL.slide)
    private val grow = Animatable(0f)    // 0 small … 1 full size, overshoots a little (M-VOL.in)
    private val big = Animatable(1f)     // 1 big pill … 0 thin bar: width, gap, look
    private val bigLen = Animatable(1f)  // … its length: on a spring of its own when tapped (M-VOL.tapLen)
    private val level = Animatable(0f)   // 0…1
    private val press = Animatable(0f)   // crescent 0…1
    private val over = Animatable(0f)    // pt stretched past the end (+ loud end, − quiet end)
    private val dimA = Animatable(0f)
    private var pressedUp by mutableStateOf(true)
    private var expanded by mutableStateOf(false)
    private var hideJob: Job? = null
    private var holdJob: Job? = null
    private var hiding = false
    private var appearJob: Job? = null
    private var pressJob: Job? = null
    private var downAt = 0L
    private var keyHeld = false
    /** Volume keys whose press we took (their release is ours too), and the one that is repeating. */
    private val taken = mutableSetOf<Int>()
    private var heldKey = 0
    private var repeatJob: Job? = null
    private var shotPending = false

    private var host: AccessibilityService? = null
    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null
    private var dimView: ComposeView? = null
    private var dimOwner: OverlayOwner? = null
    private var geo by mutableStateOf<VolumeGeometry?>(null)
    private var win = android.graphics.Rect()
    private var touchable = false
    /** The screen behind the bar's window when it came out (ScreenBackdrop): the big pill is real glass over it. */
    private var backdrop by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)

    private const val STREAM = AudioManager.STREAM_MUSIC

    fun onKey(s: AccessibilityService, e: KeyEvent): Boolean {
        val code = e.keyCode
        val up = code == KeyEvent.KEYCODE_VOLUME_UP
        if (!up && code != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        // releases first: a press we took ends here even if a call or screen-off arrived while it was held
        if (e.action == KeyEvent.ACTION_UP) {
            if (!taken.remove(code)) return false // its press went to Android
            if (code == heldKey) { stopRepeat(); keyUp() }
            return true // down and up both taken, or Android would still react to the release
        }
        if (e.repeatCount > 0) return code in taken // we repeat on our own, see below
        val am = s.getSystemService(AudioManager::class.java)
        val power = s.getSystemService(PowerManager::class.java)
        if (am.mode != AudioManager.MODE_NORMAL) return false // calls, ringing: Android's own handling
        if (!power.isInteractive) return false
        taken.add(code)
        stopRepeat()
        heldKey = code
        keyDown(s, am, up, 0)
        // Android makes key repeats after the accessibility key filter, so a taken key never repeats: a held button
        // is stepped here, with Android's own repeat timing
        repeatJob = scope.launch {
            delay(ViewConfiguration.getKeyRepeatTimeout().toLong())
            var n = 1
            while (am.mode == AudioManager.MODE_NORMAL && power.isInteractive) {
                val max = am.getStreamMaxVolume(STREAM)
                val atEnd = am.getStreamVolume(STREAM).let { if (up) it >= max else it <= 0 }
                keyDown(s, am, up, n++)
                if (atEnd) break // that step started the stretch; nothing left to change
                delay(ViewConfiguration.getKeyRepeatDelay().toLong())
            }
        }
        return true
    }

    private fun stopRepeat() {
        repeatJob?.cancel(); repeatJob = null
        heldKey = 0
    }

    private fun keyDown(s: AccessibilityService, am: AudioManager, up: Boolean, repeat: Int) {
        val max = am.getStreamMaxVolume(STREAM).coerceAtLeast(1)
        val before = am.getStreamVolume(STREAM)
        val atEnd = if (up) before >= max else before <= 0
        runCatching { am.adjustStreamVolume(STREAM, if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0) }
        val target = am.getStreamVolume(STREAM) / max.toFloat()
        hideJob?.cancel()
        val wasOut = (slide.targetValue > 0.5f || appearJob?.isActive == true) && !hiding
        hiding = false
        ensureWindow(s)
        if (!wasOut) {
            // comes out as the big pill, a moment after the press [MEASURED: crescent 0.88 s, pill 1.10 s]: it slides out
            // of the edge on a quick spring while its length grows on a slower one that overshoots a little
            // what lies behind, for the glass — only while nothing of ours is on screen (a shot showing the bar itself was
            // refracted, user 12-01); otherwise the last one stays
            val nothingShown = slide.value <= 0.001f && grow.value <= 0.001f && press.value <= 0.001f && dimA.value <= 0.001f
            if (nothingShown || backdrop == null) {
                if (nothingShown) backdrop = null
                shotPending = true
                io.github.janhurn9400.liquidy.data.ScreenBackdrop.capture(s) { img ->
                    backdrop = img?.let { io.github.janhurn9400.liquidy.data.ScreenBackdrop.crop(it, win.left, win.top, win.width(), win.height()) }
                    shotPending = false
                    // the crescent waited for the shot (1–2 frames) so it isn't in it either
                    // (a quick tap released meanwhile still gets its pulse: keyUp's job takes it out after M-VOL.pressMin)
                    if (keyHeld || android.os.SystemClock.uptimeMillis() - downAt < Motion.volPressMin.value)
                        scope.launch { press.animateTo(1f, Motion.volPress.spec()) }
                }
            }
            appearJob = scope.launch {
                big.snapTo(1f); bigLen.snapTo(1f); level.snapTo(target); grow.snapTo(0f)
                delay(scaled(Motion.volAppearDelay.value.toLong()))
                launch { grow.animateTo(1f, Motion.volIn.spec()) }
                slide.animateTo(1f, Motion.volSlide.spec())
            }
        } else {
            // the next press first pushes the pill in, then turns it into the thin bar [MEASURED 2.00 → 2.13–2.30 s]
            if (repeat == 0 && !expanded && big.targetValue > 0.5f) scope.launch {
                delay(scaled(Motion.volMorphDelay.value.toLong()))
                launch { bigLen.animateTo(0f, Motion.volMorph.spec()) }
                big.animateTo(0f, Motion.volMorph.spec())
            }
            scope.launch { level.animateTo(target, Motion.volLevel.spec()) }
        }
        pressedUp = up
        // the crescent: a pulse on every press — in on a quick spring, held while the button is down
        if (repeat == 0) {
            downAt = android.os.SystemClock.uptimeMillis()
            keyHeld = true
            pressJob?.cancel()
            if (!shotPending) pressJob = scope.launch { press.animateTo(1f, Motion.volPress.spec()) }
        }
        // held at full / empty: the bar stretches that way while the button stays down
        if (atEnd && holdJob?.isActive != true) {
            val to = (if (up) 1f else -1f) * VolLayout.keyStretch.value
            // the level arriving at the end with speed carries on into the stretch (video 2, 9.9 s: no stop in between)
            val v = level.velocity * VolLayout.thinLen.value * (if (up) 1f else -1f)
            holdJob = scope.launch { over.animateTo(to, Motion.volHold.spec(), initialVelocity = if (v * to > 0f) v else 0f) }
        }
        setTouchable(true)
    }

    private fun keyUp() {
        keyHeld = false
        // a quick tap still shows the whole pulse (≈ 0.1 s in, then out) — it used to vanish on the release
        val wait = Motion.volPressMin.value.toLong() - (android.os.SystemClock.uptimeMillis() - downAt)
        pressJob = scope.launch {
            if (wait > 0) delay(scaled(wait))
            press.animateTo(0f, Motion.volPressOut.spec())
        }
        holdJob?.cancel(); holdJob = null
        if (over.value != 0f) scope.launch { over.animateTo(0f, Motion.volStretchBack.spec()) }
        scheduleHide()
    }

    private fun scheduleHide() {
        hideJob?.cancel()
        hideJob = scope.launch {
            delay(scaled(Motion.volHideAfter.value.toLong()))
            hiding = true
            setTouchable(false)
            launch { dimA.animateTo(0f, Motion.volTapWidth.spec()) }
            // aimed past hidden (-1), so it speeds up into the edge like the original; done once it is inside.
            // Stopped from outside: cancelling it from its own frame callback used to cancel this whole job too —
            // `hiding` then stayed set and every press came out big again (never thin) with a new screenshot that
            // still showed the bar (user 12-01)
            val out = launch { slide.animateTo(-1f, Motion.volOut.spec()) }
            androidx.compose.runtime.snapshotFlow { slide.value }.first { it <= 0f }
            out.cancel(); slide.snapTo(0f)
            hiding = false
            expanded = false
            big.snapTo(1f); bigLen.snapTo(1f); grow.snapTo(0f)
        }
    }

    // ── touch: tap → big pill, drag → volume ─────────────────────────────────────────────────────────────────────

    private fun onTouchDown(s: AccessibilityService) {
        hideJob?.cancel(); hiding = false
        if (!expanded) {
            expanded = true
            // tapped [MEASURED 16.84–17.35 s]: the width grows on a slow, calm spring, the length on a quicker one
            scope.launch { big.animateTo(1f, Motion.volTapWidth.spec()) }
            scope.launch { bigLen.animateTo(1f, Motion.volTapLen.spec()) }
            scope.launch { dimA.animateTo(1f, Motion.volTapWidth.spec()) }
        }
        scope.launch { slide.animateTo(1f, Motion.volSlide.spec()) }
        scope.launch { grow.animateTo(1f, Motion.volIn.spec()) }
    }

    // ── windows ──────────────────────────────────────────────────────────────────────────────────────────────────

    private fun params(r: android.graphics.Rect, touch: Boolean, title: String) = WindowManager.LayoutParams(
        r.width(), r.height(), WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            (if (touch) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE),
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = r.left; y = r.top
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        this.title = title
    }

    private fun ensureWindow(s: AccessibilityService) {
        val wm = s.getSystemService(WindowManager::class.java)
        val scr = VolumePosition.screen(s)
        val g = VolumeGeometry(VolumePosition.current(s), scr.w.toFloat(), scr.h.toFloat(), s.resources.displayMetrics.density)
        geo = g
        win = g.windowRect()
        view?.let { v ->
            if (host === s) { runCatching { wm.updateViewLayout(v, params(win, touchable, TITLE)) }; return }
            remove()
        }
        host = s
        // the dimming window first, so the bar lies above it from the start (re-adding the bar later cancelled the
        // finger's touch — dragging didn't work, user 12-01)
        showDim(s)
        val o = OverlayOwner().also { owner = it; it.start() }
        val v = ComposeView(s).apply {
            setViewTreeLifecycleOwner(o); setViewTreeSavedStateRegistryOwner(o)
            setContent { Hud() }
        }
        runCatching { wm.addView(v, params(win, touchable, TITLE)); view = v }
            .onFailure { android.util.Log.w("VolumeHud", "addView", it); o.stop(); owner = null }
    }

    private fun setTouchable(t: Boolean) {
        if (touchable == t) return
        touchable = t
        val v = view ?: return
        val s = host ?: return
        runCatching { s.getSystemService(WindowManager::class.java).updateViewLayout(v, params(win, t, TITLE)) }
    }

    /** The dimming behind the touched pill: a full-screen window of its own that never takes touches. */
    private fun showDim(s: AccessibilityService) {
        if (dimView != null) return
        val wm = s.getSystemService(WindowManager::class.java)
        val scr = VolumePosition.screen(s)
        val o = OverlayOwner().also { dimOwner = it; it.start() }
        val v = ComposeView(s).apply {
            setViewTreeLifecycleOwner(o); setViewTreeSavedStateRegistryOwner(o)
            setContent { Canvas(Modifier.fillMaxSize()) { if (dimA.value > 0.001f) drawRect(Color.Black.copy(alpha = VolLayout.dim.value * dimA.value)) } }
        }
        val all = android.graphics.Rect(0, 0, scr.w, scr.h)
        runCatching { wm.addView(v, params(all, false, "Liquidy volume dim")); dimView = v }.onFailure { o.stop(); dimOwner = null }
    }

    private fun removeDim() {
        val v = dimView ?: return
        runCatching { host?.getSystemService(WindowManager::class.java)?.removeView(v) }
        dimOwner?.stop(); dimOwner = null; dimView = null
    }

    /** The service went away: drop the windows. */
    fun remove() {
        stopRepeat(); taken.clear()
        removeDim()
        val v = view ?: return
        runCatching { host?.getSystemService(WindowManager::class.java)?.removeView(v) }
        owner?.stop(); owner = null; view = null; host = null; touchable = false
    }

    @androidx.compose.runtime.Composable
    private fun Hud() {
        val s = host ?: return
        val g = geo ?: return
        val am = s.getSystemService(AudioManager::class.java)
        val measurer = rememberTextMeasurer()
        val labelStyle = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = VolLayout.label.value.sp, color = Color.White)
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
        // the big pill: Liquid Glass refracting the screenshot behind it; fades to the thin bar's dark track
        val bd = backdrop
        if (bd != null) androidx.compose.foundation.layout.Box(Modifier
            .layout { m, c ->
                val r = g.rect(big.value, slide.value, grow.value, over.value, press.value, bigLen.value, if (pressedUp) 1f else -1f, expanded)
                val w = r.width.roundToInt().coerceAtLeast(1); val h = r.height.roundToInt().coerceAtLeast(1)
                val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
                layout(c.maxWidth, c.maxHeight) { p.place((r.left - win.left).roundToInt(), (r.top - win.top).roundToInt()) }
            }
            // the thin bar is the same Liquid Glass as the pill, just narrower (user 12-01: it turned dark when thin)
            .graphicsLayer { alpha = if (slide.value <= 0.001f && grow.value <= 0.001f) 0f else 1f }) {
            io.github.janhurn9400.liquidy.glass.WallpaperGlass(bd, io.github.janhurn9400.liquidy.glass.glassCapsule(), Modifier.fillMaxSize(),
                thickness = PILL_THICKNESS, soft = null, softAmount = { 0f })
        }
        Canvas(Modifier.fillMaxSize().pointerInput(g) {
            awaitEachGesture {
                val down = awaitFirstDown()
                if (!g.hit(down.position.x + win.left, down.position.y + win.top, slide.value)) return@awaitEachGesture
                down.consume()
                onTouchDown(s)
                val max = am.getStreamMaxVolume(STREAM).coerceAtLeast(1)
                var raw = level.value
                while (true) {
                    val ev = awaitPointerEvent()
                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) break
                    val d = c.position - c.previousPosition
                    // relative, like a slider: towards the loud end = louder
                    raw += g.loudness(d.x, d.y) / (VolLayout.bigLen.value * density)
                    val v = raw.coerceIn(0f, 1f)
                    val excess = (raw - v) * VolLayout.bigLen.value
                    scope.launch { level.snapTo(v) }
                    scope.launch { over.snapTo(Math.signum(excess) * Motion.rubberBand(abs(excess), VolLayout.dragStretch.value)) }
                    val step = (v * max).roundToInt()
                    if (step != am.getStreamVolume(STREAM)) runCatching { am.setStreamVolume(STREAM, step, 0) }
                    c.consume()
                }
                scope.launch { over.animateTo(0f, Motion.volStretchBack.spec()) }
                scheduleHide()
            }
        }) {
            translate(-win.left.toFloat(), -win.top.toFloat()) {
                // crescent at the pressed button — right with the press, before the pill comes out (0.88 vs 1.0 s)
                if (press.value > 0.001f) drawPath(g.crescent(pressedUp, press.value), Color.Black)
                val sh = slide.value
                if (sh <= 0.001f && grow.value <= 0.001f) return@translate
                val r = g.rect(big.value, sh, grow.value, over.value, press.value, bigLen.value, if (pressedUp) 1f else -1f, expanded)
                drawVolumePill(r, g.horizontal, g.loudAtStart, level.value, big.value, glassUnder = bd != null)
                if (expanded && dimA.value > 0.01f) {
                    val tl = measurer.measure("Volume", labelStyle)
                    drawText(tl, topLeft = g.labelAt(r, tl.size.width.toFloat(), tl.size.height.toFloat()), alpha = dimA.value.coerceIn(0f, 1f))
                }
            }
        }
        }
    }

    private const val TITLE = "Liquidy volume"
    private const val PILL_THICKNESS = 1.3f
}

/**
 * Where the bar and its parts lie on screen for one [VolumePosition.Pos] (screen px). Works in edge coordinates:
 * u = inwards from the edge, v = along it; the loud end is the top of a side edge and the right end of a top / bottom one.
 */
class VolumeGeometry(val pos: VolumePosition.Pos, val w: Float, val h: Float, val density: Float) {
    val horizontal = pos.horizontal
    private val axis = if (horizontal) w else h
    private val d = density
    /** Centre of the thin bar along the edge. */
    private val vc = (pos.along * axis).coerceIn(VolLayout.bigLen.value * d / 2 + MARGIN * d, axis - VolLayout.bigLen.value * d / 2 - MARGIN * d)
    /** loud → quiet runs towards +v on side edges, towards −v on top / bottom ones. */
    private val dir = if (horizontal) -1f else 1f
    /** The loud end of the thin bar; the big pill keeps it (same top on the original, 1.6 s). */
    private val loudEnd = vc - dir * VolLayout.thinLen.value * d / 2
    val loudAtStart = !horizontal

    private fun pt(u: Float, v: Float): Offset = when (pos.edge) {
        VolumePosition.LEFT -> Offset(u, v)
        VolumePosition.RIGHT -> Offset(w - u, v)
        VolumePosition.TOP -> Offset(v, u)
        else -> Offset(v, h - u)
    }
    private fun rectOf(u0: Float, u1: Float, va: Float, vb: Float): Rect {
        val a = pt(u0, va); val b = pt(u1, vb)
        return Rect(minOf(a.x, b.x), minOf(a.y, b.y), maxOf(a.x, b.x), maxOf(a.y, b.y))
    }

    /**
     * The bar: [big] 0 thin … 1 pill, [slide] 0 inside the edge … 1 out, [grow] its size while appearing (may overshoot
     * past 1), [over] pt past an end, [push] the crescent pushing it in.
     */
    fun rect(big: Float, slide: Float, grow: Float, over: Float, push: Float, bigLen: Float = big,
             /** +1 the louder button is pressed, −1 the quieter: the bar moves away from it along the edge */
             pressedSign: Float = 1f,
             /** dragged by the finger: past an end the pill mostly follows it (top +14 pt, bottom +8 pt at 19.4 s) */
             touched: Boolean = false): Rect {
        val b = big.coerceIn(0f, 1.1f); val s = slide.coerceIn(0f, 1.2f)
        var bw = lerp(VolLayout.thinW.value, VolLayout.bigW.value, b) * d
        var len = lerp(VolLayout.thinLen.value, VolLayout.bigLen.value, bigLen.coerceIn(0f, 1.2f)) * d
        val gap = lerp(VolLayout.thinGap.value, VolLayout.bigGap.value, b) * d
        val o = abs(over) * d
        // past an end: longer that way and thinner — the thin bar as measured (24 pt → 4 pt wide), the pill like a slider
        if (o > 0f) {
            val keyThin = 1f - (1f - VolLayout.keyStretchW.value / VolLayout.thinW.value) * (abs(over) / VolLayout.keyStretch.value).coerceIn(0f, 1f)
            val sliderThin = 1f / sqrt(1f + o / len)
            bw *= lerp(keyThin, sliderThin, b)
        }
        // grows out of the edge: smaller while coming
        val k = APPEAR_FROM + (1f - APPEAR_FROM) * grow.coerceAtLeast(0f)
        bw *= k; len *= k
        val u0 = gap * s - (1f - s) * bw + push * lerp(VolLayout.crescentPush.value, VolLayout.pushBig.value, b) * d
        // ends along the edge: the loud end stays (the pill grows away from it), scaled about the middle while appearing
        val loud0 = loudEnd + dir * (1f - k) * len / 2 / k
        // pressed: the bar gives way along the edge, away from the button [MEASURED 2.55 / 3.55 s]
        val shift = dir * pressedSign * push * VolLayout.pressShift.value * d
        var vLoud = loud0 + shift; var vQuiet = loud0 + dir * len + shift
        val far = if (touched) DRAG_FAR_SHARE else LOUD_SHARE
        val near = if (touched) DRAG_NEAR_SHARE else LOUD_SHARE - 1f
        if (over > 0f) { vLoud -= dir * o * far; vQuiet -= dir * o * near }
        else if (over < 0f) { vQuiet += dir * o * far; vLoud += dir * o * near }
        return rectOf(u0, u0 + bw, vLoud, vQuiet)
    }

    /** The dark crescent at the louder / quieter button, [amount] 0…1. */
    fun crescent(up: Boolean, amount: Float): Path {
        val at = vc + dir * (if (up) VolLayout.upAt.value else VolLayout.downAt.value) * VolLayout.thinLen.value * d
        val half = VolLayout.crescentLen.value * d / 2
        val depth = VolLayout.crescentDepth.value * d * amount
        val outside = -2f * d
        return Path().apply {
            val a = pt(outside, at - half); moveTo(a.x, a.y)
            val c1 = pt(depth * 1.35f, at - half * 0.45f); val c2 = pt(depth * 1.35f, at + half * 0.45f); val e = pt(outside, at + half)
            cubicTo(c1.x, c1.y, c2.x, c2.y, e.x, e.y)
            close()
        }
    }

    /** Screen distance moved towards the loud end. */
    fun loudness(dx: Float, dy: Float) = if (horizontal) dx else -dy

    /** Whether a touch at (x, y) hits the bar (with room around it). */
    fun hit(x: Float, y: Float, shown: Float): Boolean {
        if (shown < 0.5f) return false
        val r = rect(1f, 1f, 1f, 0f, 0f).inflate(VolLayout.touchSlop.value * d)
        return r.contains(Offset(x, y))
    }

    /** "Volume" above the pill on a side edge (aligned with its outer side), beside it towards the middle otherwise. */
    fun labelAt(r: Rect, tw: Float, th: Float): Offset = when (pos.edge) {
        VolumePosition.LEFT -> Offset(r.left, r.top - VolLayout.labelGap.value * d - th)
        VolumePosition.RIGHT -> Offset(r.right - tw, r.top - VolLayout.labelGap.value * d - th)
        VolumePosition.TOP -> Offset(r.left, r.bottom + VolLayout.labelGap.value * d)
        else -> Offset(r.left, r.top - VolLayout.labelGap.value * d - th)
    }

    /** The bar's window: everything it can cover (pill, stretch, crescent, label, touch room). */
    fun windowRect(): android.graphics.Rect {
        val depth = (VolLayout.bigGap.value + VolLayout.bigW.value + VolLayout.crescentPush.value + VolLayout.touchSlop.value) * d
        val extra = (VolLayout.keyStretch.value * LOUD_SHARE + VolLayout.touchSlop.value + LABEL_ROOM) * d
        val va = loudEnd - dir * extra
        val vb = loudEnd + dir * ((VolLayout.bigLen.value + VolLayout.keyStretch.value + VolLayout.touchSlop.value) * d + extra)
        val r = rectOf(0f, depth, va, vb)
        return android.graphics.Rect(r.left.toInt(), r.top.toInt(), kotlin.math.ceil(r.right).toInt(), kotlin.math.ceil(r.bottom).toInt())
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    companion object {
        private const val APPEAR_FROM = 0.45f // size it grows from, about its middle [MEASURED fit: bottom starts 125 px short]
        private const val LOUD_SHARE = 1.2f  // held key: of a stretch, the far end moves this much, the near end back 0.2 [MEASURED]
        private const val DRAG_FAR_SHARE = 1.0f   // dragged past the end: far end with the stretch … [MEASURED 18.9–19.4 s]
        private const val DRAG_NEAR_SHARE = 0.57f // … and the near end follows (8 of 14 pt)
        private const val MARGIN = 12f      // pt kept from the screen's ends
        private const val LABEL_ROOM = 34f  // pt for "Volume"
    }
}

/**
 * The bar / pill: glass track (dark and thin, clear and light as the big pill), white level from the quiet end, the
 * speaker at the quiet end once it is big (waves by level, crossed out at 0).
 */
fun DrawScope.drawVolumePill(rect: Rect, horizontal: Boolean, loudAtStart: Boolean, level: Float, big: Float, glyph: Boolean = true,
                             /** real glass is drawn underneath: no tint of our own where the pill is big */
                             glassUnder: Boolean = false) {
    val r = CornerRadius(minOf(rect.width, rect.height) / 2)
    val shape = Path().apply { addRoundRect(RoundRect(rect, r)) }
    val b = big.coerceIn(0f, 1f)
    if (!glassUnder) drawRoundRect(Color.Black.copy(alpha = VolLayout.track.value * (1f - b * BIG_CLEAR)), rect.topLeft, rect.size, r)
    if (b > 0f && !glassUnder) drawRoundRect(Color.White.copy(alpha = BIG_HAZE * b), rect.topLeft, rect.size, r)
    val l = level.coerceIn(0f, 1f)
    clipPath(shape) {
        when {
            horizontal -> drawRect(Color.White, rect.topLeft, Size(rect.width * l, rect.height))
            loudAtStart -> drawRect(Color.White, Offset(rect.left, rect.bottom - rect.height * l), Size(rect.width, rect.height * l))
            else -> drawRect(Color.White, rect.topLeft, Size(rect.width, rect.height * l))
        }
    }
    if (!glassUnder) drawRoundRect(Color.White.copy(alpha = RIM_ALPHA + RIM_BIG * b), rect.topLeft, rect.size, r, style = Stroke(density * RIM_PT))
    if (glyph && b > 0.35f) {
        val a = ((b - 0.35f) / 0.65f).coerceIn(0f, 1f)
        val g = VolLayout.glyph.value * density * (minOf(rect.width, rect.height) / (VolLayout.bigW.value * density)).coerceIn(0f, 1f)
        val thick = minOf(rect.width, rect.height)
        val c = if (horizontal) Offset(rect.left + thick / 2, rect.center.y) else Offset(rect.center.x, rect.bottom - thick / 2)
        drawSpeaker(c, g, l, VOL_GLYPH.copy(alpha = a))
    }
}

/** Speaker with 0–3 waves by level, crossed out when muted (drawn, no symbol font). */
fun DrawScope.drawSpeaker(c: Offset, size: Float, level: Float, color: Color) {
    val s = size
    val x0 = c.x - s * 0.28f // the glyph's visual centre is left of the body
    val body = Path().apply {
        moveTo(x0 - s * 0.30f, c.y - s * 0.13f); lineTo(x0 - s * 0.14f, c.y - s * 0.13f)
        lineTo(x0 + s * 0.08f, c.y - s * 0.34f); lineTo(x0 + s * 0.08f, c.y + s * 0.34f)
        lineTo(x0 - s * 0.14f, c.y + s * 0.13f); lineTo(x0 - s * 0.30f, c.y + s * 0.13f); close()
    }
    drawPath(body, color)
    val stroke = Stroke(s * 0.085f, cap = StrokeCap.Round)
    if (level <= 0f) {
        drawLine(color, Offset(x0 - s * 0.36f, c.y - s * 0.38f), Offset(x0 + s * 0.30f, c.y + s * 0.38f), s * 0.085f, StrokeCap.Round)
        return
    }
    val waves = when { level < 0.34f -> 1; level < 0.67f -> 2; else -> 3 }
    for (i in 0 until waves) {
        val rr = s * (0.16f + 0.15f * i)
        drawArc(color, -50f, 100f, false, Offset(x0 + s * 0.08f - rr * 0.35f, c.y - rr), Size(rr * 2, rr * 2), style = stroke)
    }
}

private const val BIG_CLEAR = 0.7f   // the big pill is clear glass, much lighter than the thin bar
private const val BIG_HAZE = 0.10f
private const val RIM_ALPHA = 0.16f
private const val RIM_BIG = 0.14f
private const val RIM_PT = 0.7f
val VOL_GLYPH = Color(0xFF7C7C80) // [MEASURED] grey speaker on the white level
