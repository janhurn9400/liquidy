package io.github.janhurn9400.liquidy.ui.notifications

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.design.DesignTokens
import io.github.janhurn9400.liquidy.design.NcLayout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import io.github.janhurn9400.liquidy.motion.Motion
import io.github.janhurn9400.liquidy.ui.Inter
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The one card that is swiped open (Options / Clear showing): a tap anywhere else in the Notification Center closes it
 * like the original (NotificationCenter's root catches the tap), and starting to swipe another card closes it too.
 */
object NcSwipeOpen {
    internal var owner: Any? = null
    internal var close: (() -> Unit)? = null
    /** The open row in window px, null when none is open. */
    var bounds: androidx.compose.ui.geometry.Rect? = null
        internal set
    fun closeOpen() { val c = close; owner = null; close = null; bounds = null; c?.invoke() }
    internal fun release(me: Any) { if (owner === me) { owner = null; close = null; bounds = null } }
}

/**
 * Swipe a notification (or a collapsed app stack) to the left, like the original [MEASURED user's iPhone recording 12-01,
 * 14.5–36 s]: the card slides, and glass buttons as tall as the card open on its right — first [clearLabel] ("Clear" /
 * "Clear All") fills the revealed room up to its width, then "Options" grows in to its left. Released past half the
 * open width they stay open, otherwise the card slides back. Pulled past T-SWIPE.fullAt of the row the Clear button
 * takes over the whole room (Options gives way, haptic); releasing there — or tapping Clear — slides the card out to the
 * left and the row collapses before [onClear]. [bottomInset] = room below the card that the buttons leave free (stack peek).
 */
@Composable
fun NcSwipe(
    wallpaper: ImageBitmap,
    clearLabel: String,
    onClear: () -> Unit,
    /** null = only Clear (Live Activities) */
    onOptions: (() -> Unit)?,
    bottomInset: androidx.compose.ui.unit.Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val density = LocalDensity.current.density
    val offset = remember { Animatable(0f) }    // card shift, px (≤ 0)
    val full = remember { Animatable(0f) }      // 0…1 Clear takes over the whole room
    val collapse = remember { Animatable(1f) }  // row height share while being removed
    var armed by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    val dragJob = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    val me = remember { Any() }
    val rowBounds = remember { arrayOfNulls<androidx.compose.ui.geometry.Rect>(1) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { NcSwipeOpen.release(me) } }
    val optW = if (onOptions == null) 0f else NcLayout.swipeOptions.value * density
    val clearW = NcLayout.swipeClear.value * density
    val gap = if (onOptions == null) 0f else NcLayout.swipeGap.value * density
    val cardGap = NcLayout.swipeCardGap.value * density
    val side = NcLayout.side.value * density
    val openShift = optW + gap + clearW + cardGap

    // clip only while the row collapses after Clear: always clipped, the card's rounded bottom + glass edge got cut (user 12-01)
    BoxWithConstraints(Modifier.fillMaxWidth()
        .onGloballyPositioned { rowBounds[0] = it.boundsInWindow(); if (NcSwipeOpen.owner === me) NcSwipeOpen.bounds = rowBounds[0] }
        .graphicsLayer { clip = collapse.value < 1f }.layout { m, c ->
        val p = m.measure(c)
        layout(p.width, (p.height * collapse.value).roundToInt()) { p.place(0, 0) }
    }) {
        val rowW = constraints.maxWidth.toFloat()
        val fullAt = rowW * DesignTokens.swipeFullAt.value

        fun clear() {
            if (clearing) return
            clearing = true
            NcSwipeOpen.release(me)
            scope.launch {
                full.animateTo(1f, Motion.swipeSnap.spec())
                offset.animateTo(-rowW, Motion.swipeSnap.spec())
                collapse.animateTo(0f, Motion.swipeCollapse.spec(visibilityThreshold = 0.001f))
                onClear()
            }
        }
        fun close() { NcSwipeOpen.release(me); scope.launch { offset.animateTo(0f, Motion.ncSwipeBack.spec()) }; scope.launch { full.animateTo(0f, Motion.swipeSnap.spec()) } }

        // ── buttons behind the card (right-aligned to the card's resting right edge) ──
        val room = { (-offset.value - cardGap).coerceAtLeast(0f) }
        val look = cardLook()
        val labelStyle = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = NcLayout.swipeLabel.value.sp, color = look.ink)
        // widths per frame: Clear fills the room up to its width, Options grows in after it; armed → Clear takes all
        fun clearWidth(): Float { val r = room(); val normal = maxOf(minOf(r, clearW), r - optW - gap); return normal + (r - normal) * full.value }
        fun optWidth(): Float = ((room() - clearW - gap).coerceIn(0f, optW)) * (1f - full.value)
        val shape = RoundedCornerShape(NcLayout.cardCorner.value.dp)
        @Composable
        fun SwipeButton(label: String, width: () -> Float, rightOf: () -> Float, onTap: () -> Unit) {
            Box(Modifier.matchParentSize().padding(bottom = bottomInset)) {
                Box(Modifier
                    .layout { m, c ->
                        val w = width().roundToInt().coerceAtLeast(0)
                        val p = m.measure(c.copy(minWidth = w, maxWidth = w, minHeight = c.maxHeight))
                        layout(c.maxWidth, c.maxHeight) { p.place((rightOf() - w).roundToInt(), 0) }
                    }
                    .graphicsLayer { alpha = ((width() / density - BUTTON_FADE_FROM) / BUTTON_FADE_SPAN).coerceIn(0f, 1f) }
                    .pointerInput(Unit) { detectTapGestures { if (width() > 1f) onTap() } }) {
                    CardGlass(Modifier.matchParentSize(), white = look.white)
                    // the label stays put while the button grows (it is clipped, not squeezed)
                    BasicText(label, Modifier.align(Alignment.Center), style = labelStyle, maxLines = 1, softWrap = false)
                }
            }
        }
        val right = { rowW - side }
        SwipeButton(clearLabel, ::clearWidth, right) { clear() }
        if (onOptions != null) SwipeButton("Options", ::optWidth, { right() - clearWidth() - gap }) { close(); onOptions() }

        // ── the card ──
        Box(Modifier
            .offset { IntOffset(offset.value.roundToInt(), 0) }
            .pointerInput(Unit) {
                // open: a tap on the card only closes it — taken in the Initial pass, before the card's own tap sees it
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    if (offset.value >= -1f || clearing) return@awaitEachGesture
                    down.consume()
                    var moved = false
                    while (true) {
                        val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                        if (!moved) c.consume()   // a drag still reaches the draggable below
                        if (!c.pressed) break
                    }
                    if (!moved) close()
                }
            }
            .draggable(rememberDraggableState { dx ->
                if (clearing) return@rememberDraggableState
                if (NcSwipeOpen.owner != null && NcSwipeOpen.owner !== me) NcSwipeOpen.closeOpen() // one open card at a time
                // the finger's moves are applied in order; release waits for the last one (a late snap used to cancel
                // the spring back, the card stayed where it was let go — user 12-01)
                dragJob[0] = scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                    val next = (offset.value + dx).coerceAtMost(0f)
                    offset.snapTo(next)
                    val nowArmed = -next >= fullAt
                    if (nowArmed != armed) {
                        armed = nowArmed
                        io.github.janhurn9400.liquidy.data.Haptics.tick(view)
                        scope.launch { full.animateTo(if (nowArmed) 1f else 0f, Motion.swipeSnap.spec()) }
                    }
                }
            }, Orientation.Horizontal, onDragStopped = { v ->
                dragJob[0]?.join()
                when {
                    armed -> clear()
                    -offset.value > openShift / 2 || v < -SWIPE_FLING -> {
                        NcSwipeOpen.owner = me; NcSwipeOpen.close = { close() }; NcSwipeOpen.bounds = rowBounds[0]
                        offset.animateTo(-openShift, Motion.swipeSnap.spec(), v)
                    }
                    else -> offset.animateTo(0f, Motion.ncSwipeBack.spec(), v)
                }
            })) { content() }
    }
}

private const val BUTTON_FADE_FROM = 12f // pt: a button's label shows once it is this wide…
private const val BUTTON_FADE_SPAN = 30f // …and is fully there this much later
private const val SWIPE_FLING = 1200f   // px/s to the left opens the buttons even when barely moved
