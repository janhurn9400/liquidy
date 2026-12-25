package io.github.janhurn9400.liquidy.plugins

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.R
import io.github.janhurn9400.liquidy.data.Privileged
import io.github.janhurn9400.liquidy.data.ShizukuShell
import io.github.janhurn9400.liquidy.design.PluginTipLayout as L
import io.github.janhurn9400.liquidy.glass.LiquidGlass
import io.github.janhurn9400.liquidy.glass.glassRect
import io.github.janhurn9400.liquidy.motion.Motion
import io.github.janhurn9400.liquidy.ui.Inter
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * What a plugin gains from root or Shizuku: small "+ Shizuku" / "+ Root" chips on its card (a check instead of the plus
 * when this device has it). A tap opens a milky Liquid Glass tip bubble pointing at the chip that explains why. Every
 * plugin works without either — the chips say "more with", never "needs". The bubble is drawn by [PluginTipBubble] in
 * the screen's glass layer (outside the backdrop source the card lives in, or the glass would sample itself).
 */
enum class Extra { Shizuku, Root }

object PluginTip {
    data class Open(val id: String, val extra: Extra, val anchor: Rect)
    var open by mutableStateOf<Open?>(null)
}

private fun bodyRes(id: String) = when (id) {
    CcPlugin.ID -> R.string.tip_cc
    VolPlugin.ID -> R.string.tip_vol
    else -> R.string.tip_nc
}

private fun active(e: Extra) = when (e) {
    Extra.Root -> Privileged.via == Privileged.Via.Root
    Extra.Shizuku -> ShizukuShell.state.value == ShizukuShell.State.Ready
}

private val GREY = Color(0xFF8E8E93)
private val GREEN = Color(0xFF34C759)
private val CHIP = Color(0xFFE9E9EB)
private val BLUE = Color(0xFF007AFF)

/** The chips, one per extra, for a plugin card. */
@Composable
fun PluginExtraChips(id: String, modifier: Modifier = Modifier) {
    @Suppress("UNUSED_VARIABLE") val shz = ShizukuShell.state.value // recompose when Shizuku comes / goes
    Row(modifier) {
        Extra.entries.forEachIndexed { i, e ->
            if (i > 0) Spacer(Modifier.width(L.chipGap.dp))
            var bounds by remember { mutableStateOf(Rect.Zero) }
            val on = active(e)
            Row(Modifier.heightIn(min = L.chipH.dp).clip(RoundedCornerShape(50)).background(CHIP)
                .onGloballyPositioned { bounds = it.boundsInRoot() }
                .clickable(remember { MutableInteractionSource() }, null) { PluginTip.open = PluginTip.Open(id, e, bounds) }
                .padding(horizontal = L.chipPadX.dp), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(L.chipGlyph.dp)) {
                    val w = size.width
                    drawCircle(if (on) GREEN else GREY)
                    if (on) { // check
                        drawLine(Color.White, Offset(w * 0.28f, w * 0.52f), Offset(w * 0.44f, w * 0.68f), w * 0.13f, StrokeCap.Round)
                        drawLine(Color.White, Offset(w * 0.44f, w * 0.68f), Offset(w * 0.73f, w * 0.36f), w * 0.13f, StrokeCap.Round)
                    } else { // plus: "more with"
                        drawLine(Color.White, Offset(w * 0.5f, w * 0.28f), Offset(w * 0.5f, w * 0.72f), w * 0.13f, StrokeCap.Round)
                        drawLine(Color.White, Offset(w * 0.28f, w * 0.5f), Offset(w * 0.72f, w * 0.5f), w * 0.13f, StrokeCap.Round)
                    }
                }
                Spacer(Modifier.width(4.dp))
                BasicText(stringResource(if (e == Extra.Root) R.string.plugin_extra_root else R.string.plugin_extra_shizuku),
                    style = TextStyle(fontFamily = Inter, fontSize = L.chipText.sp, fontWeight = FontWeight.Medium,
                        color = if (on) Color.Black else GREY))
            }
        }
    }
}

/**
 * The tip bubble over the whole screen (place it last, inside the screen's LocalGlassBackdrop): tap anywhere to close.
 * [onSetup] null hides the "Set Up" link (welcome flow).
 */
@Composable
fun PluginTipBubble(onSetup: (() -> Unit)?) {
    val tip = PluginTip.open
    val scale = remember { Animatable(0f) }
    var shown by remember { mutableStateOf<PluginTip.Open?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(tip) {
        if (tip != null) { shown = tip; scale.snapTo(0f); scale.animateTo(1f, Motion.tip.spec()) }
        else if (shown != null) { scale.animateTo(0f, Motion.tip.spec()); shown = null }
    }
    val t = shown ?: return
    val density = LocalDensity.current.density
    var origin by remember { mutableStateOf(Offset.Zero) }
    var screenW by remember { mutableStateOf(0f) }
    var screenH by remember { mutableStateOf(0f) }
    var bubbleH by remember { mutableStateOf(0f) }
    Box(Modifier.fillMaxSize()
        .onGloballyPositioned { origin = it.positionInRoot(); screenW = it.size.width / density; screenH = it.size.height / density }
        .clickable(remember { MutableInteractionSource() }, null) { PluginTip.open = null }) {
        if (screenW <= 0f) return@Box
        // anchor in this box's pt
        val ax = (t.anchor.center.x - origin.x) / density
        val top = (t.anchor.top - origin.y) / density
        val bottom = (t.anchor.bottom - origin.y) / density
        val w = minOf(L.bubbleMaxW, screenW - 2 * L.bubbleMargin)
        val x = (ax - w / 2).coerceIn(L.bubbleMargin, screenW - L.bubbleMargin - w)
        // below the chip unless it would leave the screen
        val below = bubbleH == 0f || bottom + L.gap + L.arrowH + bubbleH <= screenH - L.bubbleMargin
        val y = if (below) bottom + L.gap + L.arrowH else top - L.gap - L.arrowH - bubbleH
        val tipX = (ax - x).coerceIn(L.bubbleCorner + L.arrowW / 2, w - L.bubbleCorner - L.arrowW / 2)
        val tipY = if (below) -L.arrowH - L.gap else bubbleH + L.arrowH + L.gap
        Box(Modifier.offset { IntOffset((x * density).roundToInt(), (y * density).roundToInt()) }
            .width(w.dp)
            .onGloballyPositioned { bubbleH = it.size.height / density }
            .graphicsLayer {
                val s = scale.value.coerceAtLeast(0f)
                scaleX = s; scaleY = s; alpha = s.coerceAtMost(1f)
                transformOrigin = TransformOrigin(tipX / w, if (bubbleH > 0f) tipY / bubbleH else 0f)
            }
            .drawBehind { // tail: milky fill pointing at the chip
                val tx = tipX * density; val aw = L.arrowW / 2 * density; val ah = L.arrowH * density
                val p = Path().apply {
                    if (below) { moveTo(tx - aw, 1f); lineTo(tx, -ah); lineTo(tx + aw, 1f) }
                    else { moveTo(tx - aw, size.height - 1f); lineTo(tx, size.height + ah); lineTo(tx + aw, size.height - 1f) }
                    close()
                }
                drawPath(p, Color.White.copy(alpha = L.tailAlpha))
                drawPath(p, Color.Black.copy(alpha = L.tailEdge), style = androidx.compose.ui.graphics.drawscope.Stroke(density * 0.5f))
            }
            .clickable(remember { MutableInteractionSource() }, null) { }) {
            LiquidGlass(glassRect(L.bubbleCorner.dp), Modifier, thickness = 1.4f, blur = L.glassBlur.dp, whiteTint = L.glassWhite) {
                // milky: frosted glass + a white veil, readable over screenshots and text alike
                Column(Modifier.background(Color.White.copy(alpha = L.milk), RoundedCornerShape(L.bubbleCorner.dp)).padding(L.bubblePad.dp)) {
                    BasicText(stringResource(if (t.extra == Extra.Root) R.string.tip_title_root else R.string.tip_title_shizuku),
                        style = TextStyle(fontFamily = Inter, fontSize = L.title.sp, fontWeight = FontWeight.SemiBold, color = Color.Black))
                    if (active(t.extra)) BasicText(stringResource(R.string.tip_active), Modifier.padding(top = 2.dp),
                        style = TextStyle(fontFamily = Inter, fontSize = 13.sp, color = GREEN))
                    BasicText(stringResource(bodyRes(t.id)), Modifier.padding(top = 6.dp),
                        style = TextStyle(fontFamily = Inter, fontSize = L.body.sp, lineHeight = 19.sp, color = Color.Black))
                    BasicText(stringResource(if (t.extra == Extra.Root) R.string.tip_root_how else R.string.tip_shizuku_how),
                        Modifier.padding(top = 6.dp),
                        style = TextStyle(fontFamily = Inter, fontSize = 13.sp, lineHeight = 17.sp, color = Color(0xFF3C3C43)))
                    if (onSetup != null && !active(t.extra)) BasicText(stringResource(R.string.tip_setup),
                        Modifier.padding(top = 10.dp).clickable(remember { MutableInteractionSource() }, null) {
                            PluginTip.open = null; scope.launch { onSetup() }
                        },
                        style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = BLUE))
                }
            }
        }
    }
}
