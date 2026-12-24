package io.github.janhurn9400.liquidy.ui.control

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.R
import io.github.janhurn9400.liquidy.design.CcLayout as L
import io.github.janhurn9400.liquidy.motion.Motion
import io.github.janhurn9400.liquidy.ui.Inter
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private val ORANGE_TEXT = Color(0xFFFF8A3D)
private const val DIM = 0.35f
private const val FADE_PT = 60f

/**
 * Tapping the timer control: a black panel at the top with a ruler of minutes under a fixed pointer, like the original's.
 * Drag or flick the ruler, "Start Timer" hands the length to the clock app, a tap beside the panel closes it.
 */
@Composable
internal fun TimerPanel(model: ControlCenterModel, centerX: Float, screenPt: Float, density: Float, start: (Int) -> Unit) {
    val width = minOf(screenPt - 2 * L.TIMER_SIDE, L.TIMER_MAX_W)
    val left = (centerX - width / 2).coerceIn(L.TIMER_SIDE, maxOf(L.TIMER_SIDE, screenPt - L.TIMER_SIDE - width))
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val value = model.timerMinutes
    val minutes = value.value.roundToInt().coerceIn(1, L.TIMER_MAX)
    LaunchedEffect(Unit) {
        var last = value.value.roundToInt()
        snapshotFlow { value.value.roundToInt().coerceIn(1, L.TIMER_MAX) }.collect {
            if (it != last) { last = it; view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
        }
    }
    // everything is laid out in pt → px with the Control Center's own scale (UiScale), not the screen's dp
    val d = androidx.compose.ui.platform.LocalDensity.current
    fun dp(pt: Float) = with(d) { (pt * density).toDp() }
    fun sp(pt: Float) = with(d) { (pt * density).toSp() }
    val measurer = rememberTextMeasurer()
    val shape = RoundedCornerShape(dp(L.TIMER_CORNER))

    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { model.closeTimer() } }) {
        Box(Modifier.offset(dp(left), dp(L.TIMER_SIDE)).size(dp(width), dp(L.TIMER_H))
            .graphicsLayer {
                val a = model.timerShown.value
                transformOrigin = TransformOrigin(0.5f, 0f)
                scaleX = 0.35f + 0.65f * a; scaleY = 0.25f + 0.75f * a
                alpha = (a * 2f).coerceIn(0f, 1f)
            }
            .clip(shape).background(Color.Black)
            .pointerInput(Unit) { detectTapGestures { } } // a tap on the panel itself must not close it
            .pointerInput(Unit) {
                val tracker = VelocityTracker()
                var v = 0f
                detectHorizontalDragGestures(
                    onDragStart = { tracker.resetTracking(); v = value.value; scope.launch { value.stop() } },
                    onDragEnd = {
                        val speed = -tracker.calculateVelocity().x / (L.TIMER_PITCH * density) // minutes per second
                        val to = (value.value + speed * Motion.ccTimerFling.value).roundToInt().coerceIn(1, L.TIMER_MAX)
                        scope.launch { value.animateTo(to.toFloat(), Motion.ccTimerSnap.spec(), initialVelocity = speed) }
                    },
                    onDragCancel = { scope.launch { value.animateTo(value.value.roundToInt().coerceIn(1, L.TIMER_MAX).toFloat(), Motion.ccTimerSnap.spec()) } },
                ) { change, dx ->
                    change.consume()
                    tracker.addPointerInputChange(change)
                    v -= dx / (L.TIMER_PITCH * density)
                    val span = width / L.TIMER_PITCH
                    val shown = when {
                        v < 1f -> 1f - Motion.rubberBand(1f - v, span / 4)
                        v > L.TIMER_MAX -> L.TIMER_MAX + Motion.rubberBand(v - L.TIMER_MAX, span / 4)
                        else -> v
                    }
                    scope.launch { value.snapTo(shown) }
                }
            },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val now = value.value
                val cx = size.width / 2
                val half = width / 2 / L.TIMER_PITCH
                for (m in maxOf(0, floor(now - half).toInt())..minOf(L.TIMER_MAX, ceil(now + half).toInt())) {
                    val off = (m - now) * L.TIMER_PITCH // pt from the pointer
                    val edge = ((width / 2 - abs(off) - 12f) / FADE_PT).coerceIn(0f, 1f)
                    if (edge <= 0f) continue
                    val alpha = edge * if (m <= now.roundToInt()) 1f else DIM
                    val x = cx + off * density
                    val w = L.TIMER_TICK_W * density
                    drawRoundRect(ORANGE_TEXT.copy(alpha = alpha), Offset(x - w / 2, L.TIMER_TICKS_TOP * density),
                        Size(w, L.TIMER_TICKS_H * density), CornerRadius(w / 2))
                    if (m % 5 == 0) {
                        val text = measurer.measure("$m", TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold,
                            fontSize = sp(13f), color = ORANGE_TEXT.copy(alpha = alpha)))
                        drawText(text, topLeft = Offset(x - text.size.width / 2f, L.TIMER_NUMBERS_Y * density - text.size.height / 2f))
                    }
                }
                val t = L.TIMER_POINTER * density
                val top = L.TIMER_POINTER_Y * density
                drawPath(Path().apply { moveTo(cx, top); lineTo(cx + t / 2, top + t); lineTo(cx - t / 2, top + t); close() }, ORANGE_TEXT)
            }
            Box(Modifier.fillMaxWidth().offset(y = dp(L.TIMER_ROW_Y - L.TIMER_BUTTON_H / 2)).height(dp(L.TIMER_BUTTON_H))
                .padding(horizontal = dp(L.TIMER_INSET))) {
                Box(Modifier.align(Alignment.CenterStart).height(dp(L.TIMER_BUTTON_H)).clip(CircleShape)
                    .background(ORANGE_TEXT.copy(alpha = 0.18f))
                    .clickable { start(minutes); model.closeTimer() }.padding(horizontal = dp(14f)), contentAlignment = Alignment.Center) {
                    BasicText(stringResource(R.string.cc_timer_start), style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold,
                        fontSize = sp(15f), color = ORANGE_TEXT))
                }
                BasicText(timerText(minutes), Modifier.align(Alignment.CenterEnd).wrapContentHeight(unbounded = true),
                    style = TextStyle(fontFamily = Inter, fontSize = sp(L.TIMER_TIME_SP), color = ORANGE_TEXT, fontFeatureSettings = "tnum"))
            }
        }
    }
}

private fun timerText(minutes: Int) =
    if (minutes < 60) "%d:00".format(minutes) else "%d:%02d:00".format(minutes / 60, minutes % 60)
