package io.github.janhurn9400.liquidy.ui.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.unit.dp
import io.github.janhurn9400.liquidy.design.DesignTokens
import io.github.janhurn9400.liquidy.design.IconAppearance
import io.github.janhurn9400.liquidy.design.IconStyle

/** How widgets are drawn for the chosen icon style (IconAppearance), so they match the icons next to them. */
internal enum class WidgetLook {
    Original, Dark, Clear, TintedLight, TintedDark;

    companion object {
        fun current(): WidgetLook = when (IconAppearance.effective) {
            IconStyle.Default -> Original
            IconStyle.Dark -> Dark
            IconStyle.Clear -> Clear
            IconStyle.Tinted -> if (IconAppearance.dark) TintedDark else TintedLight
        }
    }
}

/** The colour that widget content is drawn in where the widget's own colours are dropped. */
internal fun widgetInk(look: WidgetLook): Color = when (look) {
    WidgetLook.TintedDark -> IconAppearance.tint(1f, DesignTokens.TINT_DARK_FG_S)
    WidgetLook.TintedLight -> IconAppearance.tintGlyph()
    else -> Color.White
}

/**
 * The background of every widget: the folder's glass, as clear as the folders, adjusted per
 * style like the icons'. Draws nothing where there is no wallpaper (StandBy is black).
 */
@Composable
internal fun WidgetGlassPlate(look: WidgetLook, modifier: Modifier) {
    if (io.github.janhurn9400.liquidy.glass.LocalGlassBackdrop.current == null) return
    // the folder's glass (same blur and tint). Default and Dark widgets are solid and have no plate
    val shape = io.github.janhurn9400.liquidy.glass.glassRect(DesignTokens.widgetCorner.dp)
    Box(modifier) {
        io.github.janhurn9400.liquidy.glass.LiquidGlass(
            shape = shape, modifier = Modifier.fillMaxSize(), onWallpaper = true,
            rimAlpha = 0f, // the widget draws its own edge
        )
        val wash = when (look) {
            WidgetLook.TintedDark -> IconAppearance.tint(DesignTokens.TINT_DARK_BG_V, DesignTokens.TINT_DARK_BG_S).copy(alpha = DesignTokens.TINT_GLASS_BOTTOM)
            WidgetLook.TintedLight -> IconAppearance.tintPlate().copy(alpha = DesignTokens.GLASS_TINT_WASH)
            else -> null
        }
        if (wash != null) Box(Modifier.fillMaxSize().background(wash, shape))
    }
}

/** Colour matrix for our own widgets' content; null where they keep their colours. */
internal fun widgetContentEffect(look: WidgetLook): androidx.compose.ui.graphics.RenderEffect? {
    val m = when (look) {
        WidgetLook.Original, WidgetLook.Dark -> return null
        WidgetLook.Clear -> android.graphics.ColorMatrix().apply {
            setSaturation(0f) // then brighter, so coloured text (the calendar's red weekday) still reads on the glass
            postConcat(android.graphics.ColorMatrix().apply { setScale(DesignTokens.CLEAR_WIDGET_GAIN, DesignTokens.CLEAR_WIDGET_GAIN, DesignTokens.CLEAR_WIDGET_GAIN, 1f) })
        }
        WidgetLook.TintedDark -> android.graphics.ColorMatrix(IconAppearance.duotone(
            IconAppearance.tint(DesignTokens.TINT_DARK_BG_V, DesignTokens.TINT_DARK_BG_S), widgetInk(look), DesignTokens.TINT_WIDGET_GAIN))
        WidgetLook.TintedLight -> android.graphics.ColorMatrix(IconAppearance.duotone(
            IconAppearance.tintPlate(), widgetInk(look), DesignTokens.TINT_WIDGET_GAIN))
    }
    return android.graphics.RenderEffect.createColorFilterEffect(android.graphics.ColorMatrixColorFilter(m)).asComposeRenderEffect()
}

/**
 * Takes the plate out of a widget whose drawing we don't control (Android widgets), so our glass shows behind it. The
 * plate colour is read just inside [area] (left, top, right, bottom in the layer's pixels):
 *  - Default / Dark: what stands out from the plate keeps its colours; grey writing from a light plate turns light.
 *  - Clear / Tinted: what stands out is drawn in [ink].
 *  A dark symbol on a filled button stays dark in Clear / Tinted: cut out to the glass it would all but vanish over a
 *  bright wallpaper. [reach] (px) is how far to look around a pixel for the fill it sits in.
 * The widget's own rim is dropped (it does not follow our corners). A widget whose edges don't agree on one colour is a
 * picture: Default and Dark leave it as it is, Clear and Tinted desaturate it: a wrong guess must not leave an empty box.
 */
internal fun widgetStyleEffect(look: WidgetLook, area: FloatArray, ink: Color, reach: Float): androidx.compose.ui.graphics.RenderEffect {
    val sh = android.graphics.RuntimeShader(WIDGET_STYLE_AGSL)
    sh.setFloatUniform("area", area[0], area[1], area[2], area[3])
    sh.setFloatUniform("ink", ink.red, ink.green, ink.blue)
    sh.setFloatUniform("reach", reach)
    sh.setFloatUniform("mode", if (look == WidgetLook.Original || look == WidgetLook.Dark) 0f else 1f)
    return android.graphics.RenderEffect.createRuntimeShaderEffect(sh, "content").asComposeRenderEffect()
}

private const val WIDGET_STYLE_AGSL = """
uniform shader content;
uniform float4 area;
uniform float3 ink;
uniform float mode;
uniform float reach;
float lum(float3 c) { return dot(c, float3(0.299, 0.587, 0.114)); }
half4 main(float2 p) {
    half4 c = content.eval(p);
    if (c.a < 0.004) return c;
    float2 size = area.zw - area.xy;
    half4 s0 = content.eval(area.xy + size * float2(0.5, 0.05));
    half4 s1 = content.eval(area.xy + size * float2(0.5, 0.95));
    half4 s2 = content.eval(area.xy + size * float2(0.05, 0.5));
    half4 s3 = content.eval(area.xy + size * float2(0.95, 0.5));
    // the average of the two middle samples by brightness, so that one sample hitting text doesn't count
    float4 v = float4(lum(float3(s0.rgb)), lum(float3(s1.rgb)), lum(float3(s2.rgb)), lum(float3(s3.rgb)));
    float lo4 = min(min(v.x, v.y), min(v.z, v.w));
    float hi4 = max(max(v.x, v.y), max(v.z, v.w));
    float plateL = (v.x + v.y + v.z + v.w - lo4 - hi4) * 0.5;
    float alpha = float(s0.a + s1.a + s2.a + s3.a) * 0.25;
    float3 col = float3(c.rgb) / float(c.a);
    float k;
    if (alpha < 0.5) {
        // no plate: the widget is see-through already
        if (mode < 0.5) return c;
        k = float(c.a) * (0.45 + 0.55 * lum(col));
        return half4(half3(ink) * k, k);
    }
    // how many samples are near the plate brightness; fewer than three means a picture
    float4 w = step(abs(v - plateL), float4(0.12));
    float agreeing = w.x + w.y + w.z + w.w;
    if (agreeing < 2.5) { // a picture: in Clear and Tinted the system takes its colour away (HIG, Widgets)
        if (mode < 0.5) return c;
        return half4(half3(ink * lum(float3(c.rgb))), c.a);
    }
    // average only the samples that match closely, so that one landing on a button doesn't shift the colour
    float4 close_ = step(abs(v - plateL), float4(0.03));
    if (close_.x + close_.y + close_.z + close_.w > 1.5) w = close_;
    float3 plate = (float3(s0.rgb) * w.x + float3(s1.rgb) * w.y + float3(s2.rgb) * w.z + float3(s3.rgb) * w.w)
        / (float(s0.a) * w.x + float(s1.a) * w.y + float(s2.a) * w.z + float(s3.a) * w.w + 0.0001);
    float away = length(col - plate);
    // the widget's own rim: its corners are not those of our glass, so a border drawn there shows as a second outline.
    // Anything this close to where the widget ends goes.
    for (int i = 0; i < 8; i++) {
        float t = float(i) * 0.785398;
        if (content.eval(p + reach * 0.45 * float2(cos(t), sin(t))).a < 0.5) return half4(0.0);
    }
    // writing close to the plate's colour still has to show, and as solid letters
    // a few levels off the plate is still the plate (anti-aliasing, faint fills that would show as outlines)
    if (away < 0.035) return half4(0.0);
    float low = clamp((away - 0.035) / 0.185, 0.0, 1.0);
    if (mode > 0.5) {
        // one ink, so shades carry the picture: the further in brightness from the plate, the stronger. A filled button
        // and the symbol on it then differ, instead of both turning into one white disc.
        // colour counts as ink too, or a coloured logo comes out fainter than its own soft edges and looks hollow
        float colour = smoothstep(0.1, 0.3, max(col.r, max(col.g, col.b)) - min(col.r, min(col.g, col.b)));
        float shade = clamp(max(abs(lum(col) - plateL) * 1.2, 0.75 * low * colour), 0.0, 1.0);
        // a pixel with a fill on most sides is a symbol (or its button): what isn't ink there is dark, not glass
        float inside = 0.0;
        if (shade < 0.9) {
            for (int i = 0; i < 8; i++) {
                float t = float(i) * 0.785398;
                half4 n = content.eval(p + reach * float2(cos(t), sin(t)));
                if (n.a > 0.5) inside += step(0.3, abs(lum(float3(n.rgb) / float(n.a)) - plateL) * 1.2);
            }
        }
        bool filled = inside > 5.5;
        // writing on the bare plate gets a floor. A filled button keeps its true shade, so its symbol stands out
        k = (filled ? shade : max(shade, 0.75 * low)) * float(c.a);
        float alpha_ = filled ? k + (1.0 - k) * 0.8 * float(c.a) : k;
        return half4(half3(ink) * k, alpha_);
    }
    k = low * float(c.a);
    float3 rgb = col;
    if (plateL > 0.5) {
        float hi = max(col.r, max(col.g, col.b));
        float lo = min(col.r, min(col.g, col.b));
        float3 inverted = clamp(col + 1.0 - hi - lo, 0.0, 1.0);
        rgb = mix(inverted, col, smoothstep(0.15, 0.4, hi - lo));
    }
    return half4(half3(rgb) * k, k);
}
"""
