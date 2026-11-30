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
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.scale
import io.github.janhurn9400.liquidy.design.NcLayout

// ── Clock ──────────────────────────────────────────────────────────────────────────────────────────────────────────
// The original's lock-screen clock: very tall, condensed digits drawn with one round stroke each, translucent glass
// with a light rim (T-NC.digit…). Drawn as our own stroke geometry — no font asset.

/** Width of [text] drawn by [drawGlassClock] for a digit height [h] (px). */
fun glassClockWidth(text: String, h: Float, density: Float, wh: Float = h): Float {
    val w = wh * NcLayout.digitW.value
    var x = 0f
    text.forEachIndexed { i, ch ->
        x += if (ch == ':') (wh * NcLayout.colonW.value / NcLayout.clockHeight.value) else w + (if (i < text.lastIndex && text[i + 1] != ':') (wh * NcLayout.digitGap.value / NcLayout.clockHeight.value) else 0f)
    }
    return x
}

/**
 * Draws [text] (digits and ':') with its top-left at [origin], digits [h] px tall. [strokeShare] = stroke / digit
 * width, [colour] tints the glass, [body] = opacity of the inside (0 = outline only, 1 = solid).
 */
fun DrawScope.drawGlassClock(text: String, origin: Offset, h: Float, density: Float, alpha: Float = 1f,
                             strokeShare: Float = NcLayout.digitStroke.value, colour: Color = Color.White,
                             body: Float = NcLayout.clockBody.value,
                             /** height the digit widths come from (the clock handle changes [h] only) */
                             wh: Float = h) {
    val w = wh * NcLayout.digitW.value
    val s = w * strokeShare
    val path = Path()
    val dots = ArrayList<Offset>()
    var x = origin.x
    text.forEachIndexed { i, ch ->
        if (ch == ':') {
            val cw = (wh * NcLayout.colonW.value / NcLayout.clockHeight.value)
            dots += Offset(x + cw / 2, origin.y + h * COLON_TOP)
            dots += Offset(x + cw / 2, origin.y + h * COLON_BOTTOM)
            x += cw
        } else {
            digitPath(path, ch, x, origin.y, w, h, s)
            x += w + (if (i < text.lastIndex && text[i + 1] != ':') (wh * NcLayout.digitGap.value / NcLayout.clockHeight.value) else 0f)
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
        '1' -> { val vx = cx + rw * 0.25f; p.moveTo(l + rw * 0.35f, t + rw * 0.55f); p.lineTo(vx, t); p.lineTo(vx, b) }
        '2' -> { p.moveTo(l, t + rw); p.arcTo(top(), 180f, 180f, false); p.lineTo(r, t + rw + h * 0.1f); p.lineTo(l, b); p.lineTo(r, b) }
        '3' -> {
            // flat top bar with a rounded corner; the right side bends in to a waist at the middle and out again into
            // the round lower bowl (21.0 s)
            val c = rw * 0.7f; val k = rw * 0.75f
            p.moveTo(l, t); p.lineTo(r - c, t); p.arcTo(Rect(r - 2 * c, t, r, t + 2 * c), 270f, 90f, false)
            p.lineTo(r, m - k); p.quadraticTo(r, m, cx - rw * 0.1f, m)
            p.quadraticTo(r, m, r, m + k); p.lineTo(r, b - rw); p.arcTo(bot(), 0f, 180f, false)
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
 * The thick glass along the sheet's edges (T-NC.lens…): the bottom band, the corners and both sides over the whole
 * height. Draws what lies behind the sheet ([drawBackdrop], screen coordinates) through one AGSL shader that refracts
 * what lies under the edge (sampled inwards like our other Liquid Glass, so content is pulled outward and mirrored
 * compressed at the rim), splits the colours inside the band
 * and adds the rim light. [bandTopY] = screen y of this layer's top; the edge (layer's bottom minus [below]) is where
 * the sheet ends. Outside the sheet the shader is transparent.
 */
@Composable
fun SheetLens(modifier: Modifier, density: Float, bandTopY: () -> Float, below: Float,
              /** the sheet's own tint (veil / haze), so the band matches the glass next to it */
              tint: Color = Color.Transparent,
              /** bottom corner radius (px) — the display's own, see sheetCornerPx */
              radiusPx: Float = NcLayout.corner.value * density,
              /** 0…1 rim light + lighter bottom band (over an app the original has none: the edge shows only by the
               *  refraction and the dimming behind, user 11-30) */
              light: Float = 1f, drawBackdrop: DrawScope.() -> Unit) {
    val shader = remember { RuntimeShader(LENS_SHADER) }
    Canvas(modifier.graphicsLayer {
        shader.setFloatUniform("size", size.width, size.height - below)
        shader.setFloatUniform("radius", radiusPx)
        shader.setFloatUniform("band", NcLayout.lensBand.value * density)
        shader.setFloatUniform("amount", NcLayout.lensAmount.value * density)
        shader.setFloatUniform("sideBand", NcLayout.lensSideBand.value * density)
        shader.setFloatUniform("sideAmount", NcLayout.lensSideAmount.value * density)
        shader.setFloatUniform("cornerBoost", NcLayout.lensCornerBoost.value * density)
        shader.setFloatUniform("fringe", NcLayout.lensFringe.value)
        shader.setFloatUniform("rim", NcLayout.lensRim.value * light)
        shader.setFloatUniform("lift", light)
        shader.setFloatUniform("rimW", RIM_PX_PT * density)
        shader.setFloatUniform("tint", tint.red, tint.green, tint.blue, tint.alpha)
        renderEffect = if (io.github.janhurn9400.liquidy.tuning.DebugOptions.glassOff) null else RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
    }) {
        translate(0f, -bandTopY()) { drawBackdrop() }
    }
}

private const val LENS_SHADER = """
uniform shader content;
uniform float2 size;     // width, edge y (layer coordinates)
uniform float radius;
uniform float band;        // bottom edge
uniform float amount;
uniform float sideBand;    // side edges (whole height)
uniform float sideAmount;
uniform float cornerBoost;  // extra pull where side and bottom meet (peaks halfway round the corner)
uniform float fringe;
uniform float rim;
uniform float rimW;
uniform float4 tint;       // the sheet's veil / haze (straight colour + alpha)
uniform float lift;        // 0…1 the bottom band's slight lightening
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
    float e = 1.0;
    float2 g = float2(sd(c + float2(e, 0.0)) - sd(c - float2(e, 0.0)), sd(c + float2(0.0, e)) - sd(c - float2(0.0, e)));
    float gl = length(g);
    g = gl > 0.0001 ? g / gl : float2(0.0, 1.0);
    // bottom edge vs sides (the corners blend): each has its own band depth and strength
    float by = abs(g.y);
    float bnd = mix(sideBand, band, by);
    if (-d >= bnd) return half4(0.0);   // deeper inside: the plain sheet (drawn below this layer)
    float x = 1.0 - (-min(d, 0.0)) / bnd;            // 0 deep … 1 at the edge
    // offset grows with the square of the depth into the band — measured: a feature 16 pt from the side shows 11 pt from
    // it (5 pt shift), the side itself shows content ≈ 16–18 pt in; where the curve gets steeper than 1 (the last
    // ≈ 5 pt at the bottom) it samples further in than the pixel moves: the compressed mirror at the rim
    // the corner zone pulls much harder than either edge alone (measured: 9–14 pt vs ≈ 4 from the edges' values)
    float k = x * x * (mix(sideAmount, amount, by) + cornerBoost * 4.0 * by * (1.0 - by));
    float2 o = -g * k;   // inwards, like our Liquid Glass (WallpaperGlass: Kyant passes the amount negated)
    half4 s0 = content.eval(c + o * (1.0 + fringe));
    half4 s1 = content.eval(c + o);
    half4 s2 = content.eval(c + o * (1.0 - fringe));
    half4 col = half4(s0.r, s1.g, s2.b, s1.a);
    float rl = exp(-(d * d) / (2.0 * rimW * rimW));
    col.rgb = mix(col.rgb, half3(tint.rgb) * col.a, half(tint.a));             // same veil / haze as the sheet beside it
    col.rgb = min(col.rgb + half3(rim * rl + 0.06 * x * by * lift) * col.a, col.aaa);   // rim + the bottom band a little lighter (9.95 s)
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

// ── Liquid Glass clock ─────────────────────────────────────────────────────────────────────────────────────────────

/**
 * The clock as real Liquid Glass: the digits are a mask, a blurred copy of it is their height field; one AGSL shader
 * refracts the wallpaper through them (towards the thick middle, like a lens), lifts and tints it and lights the rim
 * from the top. [glass] 0…1 (the second Font & Colour slider) = how clear / refracting vs. milky the glass is.
 */
class GlassClockMask(val mask: android.graphics.Bitmap, val soft: android.graphics.Bitmap, val bounds: Rect, val blurPx: Float)

/** Renders the clock (any face) into a half-resolution mask + a 1/8-resolution blurred height field. */
fun buildGlassClockMask(w: Int, h: Int, density: Float, blurPx: Float, draw: DrawScope.() -> Float): GlassClockMask? {
    if (w <= 0 || h <= 0) return null
    val mw = (w / MASK_DIV).coerceAtLeast(1); val mh = (h / MASK_DIV).coerceAtLeast(1)
    val img = androidx.compose.ui.graphics.ImageBitmap(mw, mh)
    var bottom = 0f
    androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(androidx.compose.ui.unit.Density(density), androidx.compose.ui.unit.LayoutDirection.Ltr,
        androidx.compose.ui.graphics.Canvas(img), Size(mw.toFloat(), mh.toFloat())) {
        scale(1f / MASK_DIV, 1f / MASK_DIV, Offset.Zero) { bottom = draw() }
    }
    val mask = img.asAndroidBitmap()
    // height field: average down to 1/8 resolution, then three box-blur passes (≈ Gaussian)
    val k = SOFT_DIV / MASK_DIV
    val sw = (mw / k).coerceAtLeast(1); val sh = (mh / k).coerceAtLeast(1)
    val px = IntArray(mw * mh); mask.getPixels(px, 0, mw, 0, 0, mw, mh)
    var a = FloatArray(sw * sh)
    for (y in 0 until sh) for (x in 0 until sw) {
        var sum = 0
        for (yy in 0 until k) for (xx in 0 until k) sum += px[(y * k + yy).coerceAtMost(mh - 1) * mw + (x * k + xx).coerceAtMost(mw - 1)] ushr 24
        a[y * sw + x] = sum / (k * k * 255f)
    }
    val r = (blurPx / SOFT_DIV / 2f).toInt().coerceAtLeast(1)
    repeat(3) { a = boxBlur(a, sw, sh, r) }
    val out = IntArray(sw * sh) { (((a[it] * 255f).toInt().coerceIn(0, 255)) shl 24) or 0xFFFFFF }
    val soft = android.graphics.Bitmap.createBitmap(out, sw, sh, android.graphics.Bitmap.Config.ARGB_8888)
    return GlassClockMask(mask, soft, Rect(0f, 0f, w.toFloat(), bottom), blurPx)
}

private fun boxBlur(a: FloatArray, w: Int, h: Int, r: Int): FloatArray {
    val t = FloatArray(a.size); val o = FloatArray(a.size); val n = 2 * r + 1
    for (y in 0 until h) { var s = 0f; for (i in -r..r) s += a[y * w + i.coerceIn(0, w - 1)]
        for (x in 0 until w) { t[y * w + x] = s / n; s += a[y * w + (x + r + 1).coerceAtMost(w - 1)] - a[y * w + (x - r).coerceAtLeast(0)] } }
    for (x in 0 until w) { var s = 0f; for (i in -r..r) s += t[i.coerceIn(0, h - 1) * w + x]
        for (y in 0 until h) { o[y * w + x] = s / n; s += t[(y + r + 1).coerceAtMost(h - 1) * w + x] - t[(y - r).coerceAtLeast(0) * w + x] } }
    return o
}

/** Shader state for one glass clock; [draw] fills the clock area through it. */
class GlassClockShader {
    private val shader = RuntimeShader(CLOCK_SHADER)
    private val paint = android.graphics.Paint()

    /** [wallOffsetY] = where the wallpaper's top lies in this canvas (the sheet moves, the wallpaper stays). */
    fun DrawScope.drawGlassClockShader(m: GlassClockMask, wallpaper: androidx.compose.ui.graphics.ImageBitmap, wallOffsetY: Float,
                                       glass: Float, tint: Color, density: Float,
                                       /** the wallpaper drawn scaled by this (gallery previews use a smaller bitmap) */
                                       wallScale: Float = 1f) {
        val wall = android.graphics.BitmapShader(wallpaper.asAndroidBitmap(), android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
        wall.setLocalMatrix(android.graphics.Matrix().apply { setScale(wallScale, wallScale); postTranslate(0f, wallOffsetY) })
        wall.filterMode = android.graphics.BitmapShader.FILTER_MODE_LINEAR
        shader.setInputShader("wall", wall)
        setup(m, glass, tint, density)
        paint.shader = shader
        drawContext.canvas.nativeCanvas.drawRect(m.bounds.left, m.bounds.top, m.bounds.right, m.bounds.bottom + m.blurPx, paint)
    }

    /**
     * The same glass as a RenderEffect over a layer: the clock refracts whatever that layer draws — what really lies
     * behind the sheet (the app / home while it is pulled, the lock wallpaper once it covers), like the original.
     */
    fun effect(m: GlassClockMask, glass: Float, tint: Color, density: Float): android.graphics.RenderEffect {
        setup(m, glass, tint, density)
        return android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "wall")
    }

    private fun setup(m: GlassClockMask, glass: Float, tint: Color, density: Float) {
        val mask = android.graphics.BitmapShader(m.mask, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
        mask.setLocalMatrix(android.graphics.Matrix().apply { setScale(MASK_DIV.toFloat(), MASK_DIV.toFloat()) })
        mask.filterMode = android.graphics.BitmapShader.FILTER_MODE_LINEAR
        val soft = android.graphics.BitmapShader(m.soft, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
        soft.setLocalMatrix(android.graphics.Matrix().apply { setScale(SOFT_DIV.toFloat(), SOFT_DIV.toFloat()) })
        soft.filterMode = android.graphics.BitmapShader.FILTER_MODE_LINEAR
        shader.setInputShader("mask", mask); shader.setInputShader("soft", soft)
        val zone = m.blurPx
        val amount = zone * io.github.janhurn9400.liquidy.design.DesignTokens.glassRefractionAmount.value *
            (NcLayout.clockRefractMin.value + (NcLayout.clockRefractMax.value - NcLayout.clockRefractMin.value) * glass)
        shader.setFloatUniform("zone", zone)
        shader.setFloatUniform("frost", NcLayout.clockFrost.value * density * (1.2f - glass))
        shader.setFloatUniform("amount", amount)
        shader.setFloatUniform("e", (m.blurPx * 0.2f).coerceAtLeast(1f))
        val milk = NcLayout.clockMilkMax.value * (1f - glass) + NcLayout.clockMilkMin.value
        shader.setFloatUniform("tint", tint.red, tint.green, tint.blue, milk)
        shader.setFloatUniform("saturation", io.github.janhurn9400.liquidy.design.DesignTokens.glassSaturation.value)
        shader.setFloatUniform("rimAlpha", NcLayout.clockGlassRim.value)
        shader.setFloatUniform("lightAngle", Math.toRadians(io.github.janhurn9400.liquidy.design.DesignTokens.glassLightAngle.value.toDouble()).toFloat())
        shader.setFloatUniform("lightFalloff", io.github.janhurn9400.liquidy.design.DesignTokens.glassLightFalloff.value)
    }
}

// Same recipe as our other Liquid Glass (WallpaperGlass / Kyant lens): inside a refraction zone along the edge the
// wallpaper is sampled inwards with a circle-map profile, saturation boost, light rim top/bottom (T-GLASS.lightAngle)
// and a faint darker side rim; the digit's own distance field is approximated by the blurred mask.
private const val CLOCK_SHADER = """
uniform shader wall;
uniform shader mask;
uniform shader soft;
uniform float zone;       // refraction zone (px), ≈ half a stroke
uniform float amount;     // refraction at the very edge (px)
uniform float e;          // gradient step (px)
uniform float4 tint;      // rgb + milkiness
uniform float saturation;
uniform float rimAlpha;
uniform float lightAngle;
uniform float lightFalloff;
uniform float frost;      // px
half4 main(float2 c) {
    half m = mask.eval(c).a;
    if (m < 0.004) return half4(0.0);
    float h = soft.eval(c).a;                                  // ≈ 0.5 on the outline, → 1 deep inside
    float hx = soft.eval(c + float2(e, 0.0)).a - soft.eval(c - float2(e, 0.0)).a;
    float hy = soft.eval(c + float2(0.0, e)).a - soft.eval(c - float2(0.0, e)).a;
    float2 g = float2(hx, hy);
    float gl = length(g);
    float2 n = gl > 0.00001 ? g / gl : float2(0.0);           // inwards
    float depth = clamp((h - 0.5) * 2.0, 0.0, 1.0);          // 0 at the edge … 1 at the zone's inner end
    float x = 1.0 - depth;
    float d = (1.0 - sqrt(max(1.0 - x * x, 0.0))) * amount;  // Kyant circleMap
    // frosted a little: 9 taps around the refracted point (the stripes inside the digits are soft, 21.0 s)
    float2 q = c + n * d;
    half4 col = wall.eval(q) * 0.2;
    for (int i = 0; i < 8; i++) {
        float ang = float(i) * 0.785398;
        col += wall.eval(q + float2(cos(ang), sin(ang)) * frost) * 0.1;
    }
    half l = dot(col.rgb, half3(0.213, 0.715, 0.072));
    col.rgb = mix(half3(l), col.rgb, half(saturation));
    col.rgb = mix(col.rgb, half3(tint.rgb), half(tint.a));
    col.rgb += 0.1;
    // rim: a soft band right at the outline, bright where it faces up/down, darker at the sides (like the dock)
    float mx = mask.eval(c + float2(1.5, 0.0)).a - mask.eval(c - float2(1.5, 0.0)).a;
    float my = mask.eval(c + float2(0.0, 1.5)).a - mask.eval(c - float2(0.0, 1.5)).a;
    float2 mg = float2(mx, my);
    float band = clamp(length(mg) * 1.2, 0.0, 1.0);
    if (band > 0.002) {
        float2 en = mg / length(mg);
        float facing = pow(abs(dot(en, float2(cos(lightAngle), sin(lightAngle)))), lightFalloff);
        // light all around the outline, strongest where it faces up/down; a faint shade on the far sides
        col.rgb += half3(band * rimAlpha * (0.45 + 0.55 * facing));
        col.rgb -= half3(band * rimAlpha * 0.15 * (1.0 - facing));
    }
    return half4(clamp(col.rgb, 0.0, 1.0), 1.0) * m;
}
"""

private const val MASK_DIV = 2
private const val SOFT_DIV = 4
