package io.github.janhurn9400.liquidy.ui.notifications

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import io.github.janhurn9400.liquidy.design.NcLayout

// ── Clock ──────────────────────────────────────────────────────────────────────────────────────────────────────────
// The original's lock-screen clock: very tall, condensed digits drawn with one round stroke each, translucent glass
// with a light rim (T-NC.digit…). Drawn as our own stroke geometry — no font asset.

/** Width of [text] drawn by [drawGlassClock] for a digit height [h] (px). */
fun glassClockWidth(text: String, h: Float, density: Float): Float {
    val w = h * NcLayout.digitW.value
    var x = 0f
    text.forEachIndexed { i, ch ->
        x += if (ch == ':') NcLayout.colonW.value * density else w + (if (i < text.lastIndex && text[i + 1] != ':') NcLayout.digitGap.value * density else 0f)
    }
    return x
}

/**
 * Draws [text] (digits and ':') with its top-left at [origin], digits [h] px tall. [strokeShare] = stroke / digit
 * width, [colour] tints the glass, [body] = opacity of the inside (0 = outline only, 1 = solid).
 */
fun DrawScope.drawGlassClock(text: String, origin: Offset, h: Float, density: Float, alpha: Float = 1f,
                             strokeShare: Float = NcLayout.digitStroke.value, colour: Color = Color.White,
                             body: Float = NcLayout.clockBody.value) {
    val w = h * NcLayout.digitW.value
    val s = w * strokeShare
    val path = Path()
    val dots = ArrayList<Offset>()
    var x = origin.x
    text.forEachIndexed { i, ch ->
        if (ch == ':') {
            val cw = NcLayout.colonW.value * density
            dots += Offset(x + cw / 2, origin.y + h * COLON_TOP)
            dots += Offset(x + cw / 2, origin.y + h * COLON_BOTTOM)
            x += cw
        } else {
            digitPath(path, ch, x, origin.y, w, h, s)
            x += w + (if (i < text.lastIndex && text[i + 1] != ':') NcLayout.digitGap.value * density else 0f)
        }
    }
    val rim = NcLayout.clockRim.value * density
    val rimA = if (body >= 1f) 1f else RIM_ALPHA
    val bounds = Rect(origin.x - s, origin.y - s, x + s, origin.y + h + s)
    val st = Stroke(s, cap = StrokeCap.Round, join = StrokeJoin.Round)
    // glass: a light rim, a translucent body (the rim layer with its inside partly punched out)
    drawContext.canvas.saveLayer(bounds, Paint().apply { this.alpha = alpha })
    drawPath(path, colour.copy(alpha = rimA), style = st)
    val dotR = s * COLON_DOT
    dots.forEach { drawCircle(colour.copy(alpha = rimA), dotR, it) }
    val punch = (1f - body / rimA).coerceIn(0f, 1f)
    if (punch > 0f) {
        drawPath(path, Color.Black, style = Stroke((s - 2 * rim).coerceAtLeast(1f), cap = StrokeCap.Round, join = StrokeJoin.Round),
            alpha = punch, blendMode = BlendMode.DstOut)
        dots.forEach { drawCircle(Color.Black, (dotR - rim).coerceAtLeast(0.5f), it, alpha = punch, blendMode = BlendMode.DstOut) }
    }
    // light from the top: a soft brighter top half (the original's digits are lighter at their upper ends)
    drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.White.copy(alpha = TOP_LIGHT), 0.5f to Color.Transparent,
        startY = origin.y, endY = origin.y + h), bounds.topLeft, bounds.size, blendMode = BlendMode.SrcAtop)
    drawContext.canvas.restore()
}

private fun digitPath(p: Path, ch: Char, x0: Float, y0: Float, w: Float, h: Float, s: Float) {
    val l = x0 + s / 2; val r = x0 + w - s / 2; val t = y0 + s / 2; val b = y0 + h - s / 2
    val rw = (r - l) / 2; val cx = x0 + w / 2; val m = y0 + h / 2
    fun top() = Rect(l, t, r, t + 2 * rw)
    fun bot() = Rect(l, b - 2 * rw, r, b)
    when (ch) {
        '0' -> p.addRoundRect(RoundRect(l, t, r, b, CornerRadius(rw)))
        '1' -> { val vx = cx + rw * 0.3f; p.moveTo(l + rw * 0.15f, t + rw * 0.85f); p.lineTo(vx, t); p.lineTo(vx, b) }
        '2' -> { p.moveTo(l, t + rw); p.arcTo(top(), 180f, 180f, false); p.lineTo(r, t + rw + h * 0.1f); p.lineTo(l, b); p.lineTo(r, b) }
        '3' -> {
            p.moveTo(l, t + rw); p.arcTo(top(), 180f, 180f, false); p.lineTo(r, b - rw); p.arcTo(bot(), 0f, 180f, false)
            p.moveTo(cx - rw * 0.2f, m); p.lineTo(r, m)
        }
        '4' -> { val vx = r - rw * 0.3f; val by = y0 + h * 0.68f; p.moveTo(vx, b); p.lineTo(vx, t); p.lineTo(l, by); p.lineTo(r, by) }
        '5' -> {
            val tb = m - s * 0.1f
            p.moveTo(r, t); p.lineTo(l, t); p.lineTo(l, tb); p.lineTo(cx, tb)
            p.arcTo(Rect(l, tb, r, tb + 2 * rw), 270f, 90f, false); p.lineTo(r, b - rw); p.arcTo(bot(), 0f, 180f, false)
        }
        '6' -> {
            p.addRoundRect(RoundRect(l, m - s * 0.1f, r, b, CornerRadius(rw)))
            p.moveTo(l, b - rw); p.lineTo(l, t + rw); p.arcTo(top(), 180f, 150f, false)
        }
        '7' -> { p.moveTo(l, t); p.lineTo(r, t); p.lineTo(cx - rw * 0.15f, b) }
        '8' -> { p.addRoundRect(RoundRect(l + s * 0.06f, t, r - s * 0.06f, m, CornerRadius(rw))); p.addRoundRect(RoundRect(l, m, r, b, CornerRadius(rw))) }
        '9' -> {
            p.addRoundRect(RoundRect(l, t, r, m + s * 0.1f, CornerRadius(rw)))
            p.moveTo(r, t + rw); p.lineTo(r, b - rw); p.arcTo(bot(), 0f, 150f, false)
        }
        else -> {}
    }
}

// ── Sheet edge lens ────────────────────────────────────────────────────────────────────────────────────────────────

/**
 * The thick glass at the sheet's bottom edge (T-NC.lens…): draws what lies behind the sheet ([drawBackdrop], screen
 * coordinates) through one AGSL shader that bends it along the rounded edge, splits the colours a little at the rim
 * and adds the rim light. [bandTopY] = screen y of this layer's top; the edge (layer's bottom minus [below]) is where
 * the sheet ends. Outside the sheet the shader is transparent.
 */
@Composable
fun SheetLens(modifier: Modifier, density: Float, bandTopY: () -> Float, below: Float, drawBackdrop: DrawScope.() -> Unit) {
    val shader = remember { RuntimeShader(LENS_SHADER) }
    Canvas(modifier.graphicsLayer {
        shader.setFloatUniform("size", size.width, size.height - below)
        shader.setFloatUniform("radius", NcLayout.corner.value * density)
        shader.setFloatUniform("band", NcLayout.lensBand.value * density)
        shader.setFloatUniform("amount", NcLayout.lensAmount.value * density)
        shader.setFloatUniform("fringe", NcLayout.lensFringe.value)
        shader.setFloatUniform("rim", NcLayout.lensRim.value)
        shader.setFloatUniform("rimW", RIM_PX_PT * density)
        renderEffect = if (io.github.janhurn9400.liquidy.tuning.DebugOptions.glassOff) null else RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
    }) {
        translate(0f, -bandTopY()) { drawBackdrop() }
    }
}

private const val LENS_SHADER = """
uniform shader content;
uniform float2 size;     // width, edge y (layer coordinates)
uniform float radius;
uniform float band;
uniform float amount;
uniform float fringe;
uniform float rim;
uniform float rimW;
// rounded rect from y = -size.y (far above) to size.y, so only the bottom corners matter
float sd(float2 c) {
    float2 p = c - float2(size.x * 0.5, 0.0);
    float2 b = float2(size.x * 0.5, size.y);
    float2 q = abs(p) - b + radius;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
}
half4 main(float2 c) {
    float d = sd(c);
    if (d > 1.0) return half4(0.0);
    float aa = clamp(0.5 - d, 0.0, 1.0);
    if (-d >= band) return half4(0.0);   // deeper inside: the plain sheet (drawn below this layer)
    float e = 1.0;
    float2 g = float2(sd(c + float2(e, 0.0)) - sd(c - float2(e, 0.0)), sd(c + float2(0.0, e)) - sd(c - float2(0.0, e)));
    float gl = length(g);
    g = gl > 0.0001 ? g / gl : float2(0.0, 1.0);
    float x = 1.0 - (-min(d, 0.0)) / band;           // 0 deep … 1 at the edge
    float k = (1.0 - sqrt(max(1.0 - x * x, 0.0))) * amount;
    float2 o = g * k;
    half4 s0 = content.eval(c + o * (1.0 + fringe));
    half4 s1 = content.eval(c + o);
    half4 s2 = content.eval(c + o * (1.0 - fringe));
    half4 col = half4(s0.r, s1.g, s2.b, s1.a);
    float rl = exp(-(d * d) / (2.0 * rimW * rimW));
    col.rgb = min(col.rgb + half3(rim * rl) * col.a, col.aaa);
    // fade into the plain sheet at the band's inner end
    float fade = smoothstep(0.0, 0.35, x);
    return col * half(aa * fade);
}
"""

// ── Lock-screen button glyphs (filled, like the original's symbols) ──────────────────────────────────────────────

fun DrawScope.drawTorchGlyph(c: Color, h: Float) {
    val cx = center.x; val top = center.y - h / 2
    val w = h * 0.42f
    // head: wide top narrowing into the body
    val head = Path().apply {
        moveTo(cx - w / 2, top + h * 0.05f)
        quadraticTo(cx - w / 2, top, cx - w / 2 + h * 0.05f, top)
        lineTo(cx + w / 2 - h * 0.05f, top); quadraticTo(cx + w / 2, top, cx + w / 2, top + h * 0.05f)
        lineTo(cx + w / 2, top + h * 0.2f); lineTo(cx + w * 0.3f, top + h * 0.34f)
        lineTo(cx - w * 0.3f, top + h * 0.34f); lineTo(cx - w / 2, top + h * 0.2f); close()
    }
    drawPath(head, c)
    val bw = w * 0.6f
    drawRoundRect(c, Offset(cx - bw / 2, top + h * 0.37f), Size(bw, h * 0.63f), CornerRadius(bw * 0.28f))
    // the switch: a small dark slot
    drawRoundRect(Color.Black.copy(alpha = 0.45f), Offset(cx - bw * 0.16f, top + h * 0.5f), Size(bw * 0.32f, h * 0.2f), CornerRadius(bw * 0.16f),
        blendMode = BlendMode.DstOut)
}

fun DrawScope.drawCameraGlyph(c: Color, h: Float) {
    val w = h * 1.3f
    val x = center.x - w / 2; val y = center.y - h * 0.38f
    val bodyH = h * 0.8f
    val body = Path().apply {
        addRoundRect(RoundRect(x, y + h * 0.1f, x + w, y + h * 0.1f + bodyH, CornerRadius(h * 0.16f)))
        addRoundRect(RoundRect(center.x - w * 0.2f, y - h * 0.02f, center.x + w * 0.2f, y + h * 0.2f, CornerRadius(h * 0.08f)))
    }
    drawPath(body, c)
    val lc = Offset(center.x, y + h * 0.1f + bodyH * 0.53f)
    drawCircle(Color.Black, h * 0.27f, lc, blendMode = BlendMode.DstOut)
    drawCircle(c, h * 0.18f, lc)
    drawCircle(Color.Black, h * 0.05f, Offset(x + w * 0.83f, y + h * 0.3f), blendMode = BlendMode.DstOut)
}

private const val COLON_DOT = 0.45f      // dot radius / stroke [MEASURED] 20 pt dots, 22 pt stroke
private const val COLON_TOP = 0.35f      // [MEASURED] 21.0 s
private const val COLON_BOTTOM = 0.66f
private const val RIM_ALPHA = 0.85f
private const val TOP_LIGHT = 0.18f
private const val RIM_PX_PT = 1.2f        // rim light width (pt)
