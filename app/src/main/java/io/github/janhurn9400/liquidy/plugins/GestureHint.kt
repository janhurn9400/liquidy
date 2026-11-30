package io.github.janhurn9400.liquidy.plugins

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.R
import io.github.janhurn9400.liquidy.motion.Motion
import io.github.janhurn9400.liquidy.ui.Inter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Right after "Activate" (user, 2026-11-30: stay in Settings, show how to open it instead of opening it): the screen dims
 * a little, a finger dot appears exactly where the pull starts — top right / the Duo status column for the Control
 * Center, top left for the Notification Center — presses, slides down with a trail and fades, in a loop (M-HINT).
 * A small card explains it. Tap = dismiss; the caller also dismisses once the feature really opens (the pulls work
 * over Settings, so it can be tried right there). Doesn't consume pulls: those are taken by the sheet's pull handler.
 */
@Composable
fun GestureHint(id: String, screenWpt: Float, duo: Boolean, duoColumnFromRight: Float, onDismiss: () -> Unit) {
    val cc = id == CcPlugin.ID
    // where the gesture starts (pt)
    val startX = when { !cc -> HINT_SIDE_X; duo -> screenWpt - duoColumnFromRight; else -> screenWpt - HINT_SIDE_X }
    val startY = if (cc && duo) HINT_DUO_Y else HINT_TOP_Y
    val dim = remember { Animatable(0f) }
    val finger = remember { Animatable(0f) } // 0 at the start … 1 at the end of the slide
    val dotAlpha = remember { Animatable(0f) }
    val scale = remember { Animatable(HINT_SCALE_IN) }
    LaunchedEffect(Unit) { dim.animateTo(1f, Motion.hintDim.spec()) }
    LaunchedEffect(Unit) {
        delay(Motion.hintPause.value.toLong())
        while (true) {
            finger.snapTo(0f); dotAlpha.snapTo(0f); scale.snapTo(HINT_SCALE_IN)
            launch { dotAlpha.animateTo(1f, tween(Motion.hintIn.value.toInt())) }
            scale.animateTo(1f, tween(Motion.hintIn.value.toInt(), easing = FastOutSlowInEasing))
            scale.animateTo(HINT_SCALE_PRESSED, tween(Motion.hintPress.value.toInt()))
            finger.animateTo(1f, tween(Motion.hintTravel.value.toInt(), easing = FastOutSlowInEasing))
            dotAlpha.animateTo(0f, tween(Motion.hintOut.value.toInt(), easing = LinearEasing))
            delay(Motion.hintPause.value.toLong())
        }
    }
    val travel = Motion.hintDistance.value
    Box(Modifier.fillMaxSize()
        .graphicsLayer { alpha = dim.value }
        .background(Color.Black.copy(alpha = HINT_DIM))
        .pointerInput(Unit) { detectTapGestures { onDismiss() } }) {
        // trail + finger dot
        Canvas(Modifier.fillMaxSize()) {
            val p = 1.dp.toPx()
            val start = Offset(startX * p, startY * p)
            val now = Offset(start.x, start.y + travel * p * finger.value)
            val a = dotAlpha.value
            if (finger.value > 0f) drawLine(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0f), Color.White.copy(alpha = HINT_TRAIL * a)),
                startY = start.y, endY = now.y), start, now, HINT_DOT * p * 0.55f * scale.value, StrokeCap.Round)
            val r = HINT_DOT / 2 * p * scale.value
            drawCircle(Color.Black.copy(alpha = 0.18f * a), r + 3 * p, now + Offset(0f, 2 * p)) // soft shadow
            drawCircle(Color.White.copy(alpha = 0.92f * a), r, now)
            drawCircle(Color.White.copy(alpha = a), r * 0.42f, now)
        }
        // explanation card next to the end of the slide, on the gesture's side
        val cardX = if (cc) (startX - HINT_CARD_W + HINT_DOT).coerceAtLeast(HINT_MARGIN).coerceAtMost(screenWpt - HINT_CARD_W - HINT_MARGIN)
            else HINT_MARGIN
        Column(Modifier.offset(cardX.dp, (startY + travel + HINT_CARD_GAP).dp).width(HINT_CARD_W.dp)
            .shadow(16.dp, RoundedCornerShape(HINT_CARD_CORNER.dp)).clip(RoundedCornerShape(HINT_CARD_CORNER.dp))
            .background(Color.White).padding(18.dp)) {
            BasicText(stringResource(R.string.hint_title), style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.Black))
            BasicText(stringResource(when { !cc -> R.string.hint_nc; duo -> R.string.hint_cc_duo; else -> R.string.hint_cc }),
                Modifier.padding(top = 4.dp), style = TextStyle(fontFamily = Inter, fontSize = 15.sp, lineHeight = 20.sp, color = HINT_GREY))
            BasicText(stringResource(R.string.hint_done), Modifier.padding(top = 12.dp)
                .clickable(remember { MutableInteractionSource() }, null, onClick = onDismiss),
                style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = HINT_BLUE))
        }
    }
}

private const val HINT_SIDE_X = 56f     // pt from the side for the phone / NC zone (inside T-CC.edge, away from the corner)
private const val HINT_TOP_Y = 16f      // pt: the pull starts at the very top
private const val HINT_DUO_Y = 34f      // pt: the Duo status symbols
private const val HINT_DOT = 44f        // pt finger dot (a fingertip)
private const val HINT_SCALE_IN = 0.6f
private const val HINT_SCALE_PRESSED = 0.86f
private const val HINT_TRAIL = 0.55f
private const val HINT_DIM = 0.28f
private const val HINT_CARD_W = 300f
private const val HINT_CARD_GAP = 36f
private const val HINT_CARD_CORNER = 20f
private const val HINT_MARGIN = 20f
private val HINT_GREY = Color(0xFF8E8E93)
private val HINT_BLUE = Color(0xFF007AFF)
