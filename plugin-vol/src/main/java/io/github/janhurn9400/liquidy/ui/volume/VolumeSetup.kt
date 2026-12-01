package io.github.janhurn9400.liquidy.ui.volume

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.R
import io.github.janhurn9400.liquidy.data.PowerButtonService
import io.github.janhurn9400.liquidy.design.VolLayout
import io.github.janhurn9400.liquidy.motion.Motion
import io.github.janhurn9400.liquidy.ui.Inter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Right after "Activate" (and from Settings › Plugins): the pill is shown where Liquidy thinks the volume buttons are.
 * Drag it beside them; let go and it snaps to the nearest edge — near the top or bottom it turns sideways on the way.
 * The edge and the place along it are saved per display (VolumePosition); pressing a button shows the real bar there.
 */
@Composable
fun VolumeSetup(onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    BackHandler { onDone() }
    // the accessibility service may be switched on meanwhile — follow it while open
    var serviceOn by remember { mutableStateOf(PowerButtonService.enabled(context)) }
    LaunchedEffect(Unit) { while (true) { serviceOn = PowerButtonService.enabled(context); delay(SERVICE_POLL_MS) } }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black.copy(alpha = DIM))
        .clickable(remember { MutableInteractionSource() }, null) {}) {
        val d = LocalDensity.current.density
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        var pos by remember { mutableStateOf(VolumePosition.current(context)) }
        fun centreOf(p: VolumePosition.Pos) = VolumeGeometry(p, w, h, d).rect(1f, 1f, 1f, 0f, 0f).center
        val start = remember(w, h) { centreOf(pos) }
        val cx = remember(w, h) { Animatable(start.x) }
        val cy = remember(w, h) { Animatable(start.y) }
        val turn = remember(w, h) { Animatable(if (pos.horizontal) 1f else 0f) }
        fun nearest(x: Float, y: Float): Int {
            val dist = floatArrayOf(x, y, w - x, h - y)
            return dist.indices.minBy { dist[it] }
        }

        // ── the pill, draggable ──
        Canvas(Modifier.fillMaxSize().pointerInput(w, h) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val c = Offset(cx.value, cy.value)
                val reach = (VolLayout.bigLen.value / 2 + VolLayout.touchSlop.value) * d
                if ((down.position - c).getDistance() > reach) return@awaitEachGesture
                down.consume()
                val tracker = VelocityTracker(); tracker.addPosition(down.uptimeMillis, down.position)
                var sideways = turn.targetValue > 0.5f
                while (true) {
                    val ev = awaitPointerEvent()
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) break
                    ch.consume()
                    tracker.addPosition(ch.uptimeMillis, ch.position)
                    val delta = ch.position - ch.previousPosition
                    scope.launch { cx.snapTo(cx.value + delta.x) }
                    scope.launch { cy.snapTo(cy.value + delta.y) }
                    // near the top / bottom it turns sideways while still held
                    val e = nearest(cx.value, cy.value)
                    val nowSideways = e == VolumePosition.TOP || e == VolumePosition.BOTTOM
                    if (nowSideways != sideways) { sideways = nowSideways; scope.launch { turn.animateTo(if (sideways) 1f else 0f, Motion.volSnap.spec()) } }
                }
                // snap to the nearest edge; along it: where the thin bar's centre ends up (the pill reaches further)
                val e = nearest(cx.value, cy.value)
                val horizontal = e == VolumePosition.TOP || e == VolumePosition.BOTTOM
                val dir = if (horizontal) -1f else 1f
                val pillCentre = if (horizontal) cx.value else cy.value
                val thinCentre = pillCentre - dir * (VolLayout.bigLen.value - VolLayout.thinLen.value) * d / 2
                val p = VolumePosition.Pos(e, (thinCentre / (if (horizontal) w else h)).coerceIn(0f, 1f))
                pos = p
                VolumePosition.save(context, p)
                val to = centreOf(p)
                val v = tracker.calculateVelocity()
                scope.launch { cx.animateTo(to.x, Motion.volSnap.spec(), v.x) }
                scope.launch { cy.animateTo(to.y, Motion.volSnap.spec(), v.y) }
                scope.launch { turn.animateTo(if (horizontal) 1f else 0f, Motion.volSnap.spec()) }
            }
        }) {
            val bw = VolLayout.bigW.value * d; val bl = VolLayout.bigLen.value * d
            val c = Offset(cx.value, cy.value)
            rotate(turn.value * 90f, c) {
                drawVolumePill(Rect(c.x - bw / 2, c.y - bl / 2, c.x + bw / 2, c.y + bl / 2), horizontal = false, loudAtStart = true,
                    level = PREVIEW_LEVEL, big = 1f, glyph = false)
            }
            // the speaker stays upright however the pill lies (user 12-01): at the quiet end, turned with the pill
            val a = Math.toRadians(turn.value * 90.0)
            val r = bl / 2 - bw / 2
            val at = Offset(c.x - r * kotlin.math.sin(a).toFloat(), c.y + r * kotlin.math.cos(a).toFloat())
            drawSpeaker(at, VolLayout.glyph.value * d, PREVIEW_LEVEL, VOL_GLYPH)
        }
        // ── explanation card: milky Liquid Glass over the settings page, above the pill ──
        io.github.janhurn9400.liquidy.glass.LiquidGlass(io.github.janhurn9400.liquidy.glass.glassRect(CARD_CORNER.dp),
            Modifier.align(Alignment.Center).widthIn(max = CARD_MAX_W.dp).padding(horizontal = 40.dp),
            thickness = CARD_THICKNESS, whiteTint = CARD_MILK, blur = CARD_BLUR.dp) {
            Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText(stringResource(R.string.vol_setup_title), style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold,
                    fontSize = 20.sp, color = Color.Black, textAlign = TextAlign.Center))
                BasicText(stringResource(R.string.vol_setup_body), Modifier.padding(top = 8.dp), style = TextStyle(fontFamily = Inter,
                    fontSize = 15.sp, lineHeight = 20.sp, color = Color(0xFF3A3A3C), textAlign = TextAlign.Center))
                if (!serviceOn) {
                    BasicText(stringResource(R.string.vol_setup_service), Modifier.padding(top = 12.dp), style = TextStyle(fontFamily = Inter,
                        fontSize = 13.sp, lineHeight = 18.sp, color = Color(0xFFFF3B30), textAlign = TextAlign.Center))
                    Capsule(stringResource(R.string.vol_setup_service_button), prominent = false) {
                        runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                }
                Capsule(stringResource(R.string.vol_setup_done), prominent = true) { onDone() }
            }
        }
    }
}

@Composable
private fun Capsule(text: String, prominent: Boolean, onClick: () -> Unit) {
    Box(Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(50))
        .background(if (prominent) Color(0xFF007AFF) else Color.White.copy(alpha = 0.55f))
        .clickable(remember { MutableInteractionSource() }, null, onClick = onClick).padding(vertical = 12.dp),
        contentAlignment = Alignment.Center) {
        BasicText(text, style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
            color = if (prominent) Color.White else Color(0xFF007AFF)))
    }
}

private const val DIM = 0.45f
private const val CARD_MAX_W = 380f
private const val CARD_CORNER = 26f
private const val CARD_MILK = 0.72f      // milkier than the usual glass (user 12-01)
private const val CARD_BLUR = 28f        // dp: the page behind must not compete with the text
private const val CARD_THICKNESS = 1.6f
private const val PREVIEW_LEVEL = 0.55f
private const val SERVICE_POLL_MS = 1000L
