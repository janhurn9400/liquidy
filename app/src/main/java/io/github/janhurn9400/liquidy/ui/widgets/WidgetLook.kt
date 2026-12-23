package io.github.janhurn9400.liquidy.ui.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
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

/** The colour that widget content is drawn in on the glass plate of Clear and Tinted Dark. */
internal fun widgetInk(look: WidgetLook): Color =
    if (look == WidgetLook.TintedDark) IconAppearance.tint(1f, DesignTokens.TINT_DARK_FG_S) else Color.White

/** The plate behind Clear and Tinted Dark widgets: the same glass as the icons of that style. */
@Composable
internal fun WidgetGlassPlate(look: WidgetLook, modifier: Modifier) {
    val dark = IconAppearance.dark
    val tintedDark = look == WidgetLook.TintedDark
    if (io.github.janhurn9400.liquidy.glass.LocalGlassBackdrop.current != null) {
        io.github.janhurn9400.liquidy.glass.LiquidGlass(
            shape = io.github.janhurn9400.liquidy.glass.glassRect(DesignTokens.widgetCorner.dp), modifier = modifier,
            blur = DesignTokens.WIDGET_STYLE_BLUR.dp, onWallpaper = true, rimAlpha = 0f, // the widget draws its own edge
            blackTint = if (!tintedDark && dark) DesignTokens.CLEAR_DARK_TINT else 0f,
            whiteTint = if (!tintedDark && !dark) DesignTokens.CLEAR_LIGHT_TINT else 0f,
        ) {
            if (tintedDark) {
                val bg = IconAppearance.tint(DesignTokens.TINT_DARK_BG_V, DesignTokens.TINT_DARK_BG_S)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                    listOf(bg.copy(alpha = DesignTokens.TINT_GLASS_TOP), bg.copy(alpha = DesignTokens.TINT_GLASS_BOTTOM)))))
            }
        }
    } else Box(modifier.background(if (tintedDark) IconAppearance.tint(DesignTokens.TINT_DARK_BG_V, DesignTokens.TINT_DARK_BG_S) else Color(0xFF2C2C2E)))
}

/** Colour matrix for our own widgets' content: black → [low], white → [high], alpha unchanged. */
internal fun widgetContentEffect(look: WidgetLook): androidx.compose.ui.graphics.RenderEffect {
    val m = if (look == WidgetLook.Clear) android.graphics.ColorMatrix().apply {
        setSaturation(0f) // then brighter, so coloured text (the calendar's red weekday) still reads on the glass
        postConcat(android.graphics.ColorMatrix().apply { setScale(DesignTokens.CLEAR_WIDGET_GAIN, DesignTokens.CLEAR_WIDGET_GAIN, DesignTokens.CLEAR_WIDGET_GAIN, 1f) })
    }
    else android.graphics.ColorMatrix(IconAppearance.duotone(
        IconAppearance.tint(DesignTokens.TINT_DARK_BG_V, DesignTokens.TINT_DARK_BG_S), widgetInk(look), DesignTokens.TINT_WIDGET_GAIN))
    return android.graphics.RenderEffect.createColorFilterEffect(android.graphics.ColorMatrixColorFilter(m)).asComposeRenderEffect()
}

/**
 * Restyles a widget whose colours we don't control (Android widgets; our own light ones in Dark). The plate colour is
 * read from the picture itself, just inside [area] (left, top, right, bottom in the layer's pixels):
 *  - Dark: a light plate turns dark and grey text on it light; colours stay. Dark widgets are left as they are.
 *  - Clear / Tinted Dark: the plate disappears (our glass lies behind) and what stands out from it is drawn in [ink].
 */
internal fun widgetStyleEffect(look: WidgetLook, area: FloatArray, ink: Color): androidx.compose.ui.graphics.RenderEffect {
    val sh = android.graphics.RuntimeShader(WIDGET_STYLE_AGSL)
    sh.setFloatUniform("area", area[0], area[1], area[2], area[3])
    sh.setFloatUniform("ink", ink.red, ink.green, ink.blue)
    sh.setFloatUniform("mode", if (look == WidgetLook.Dark) 0f else 1f)
    return android.graphics.RenderEffect.createRuntimeShaderEffect(sh, "content").asComposeRenderEffect()
}

private const val WIDGET_STYLE_AGSL = """
uniform shader content;
uniform float4 area;
uniform float3 ink;
uniform float mode;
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
    half4 sum = s0 + s1 + s2 + s3;
    float alpha = float(sum.a) * 0.25;
    float plateL = (v.x + v.y + v.z + v.w - lo4 - hi4) * 0.5;
    float3 col = float3(c.rgb) / float(c.a);
    if (mode < 0.5) {
        if (alpha < 0.5 || plateL < 0.5) return c;
        float hi = max(col.r, max(col.g, col.b));
        float lo = min(col.r, min(col.g, col.b));
        float3 inverted = clamp(col + 1.0 - hi - lo, 0.0, 1.0) * 0.89 + 0.11;
        float3 rgb = mix(inverted, col, smoothstep(0.15, 0.4, hi - lo));
        return half4(half3(rgb) * c.a, c.a);
    }
    float k;
    if (alpha >= 0.5) {
        // distance from the plate: each sample near the plate brightness counts, the odd one out does not
        float4 w = max(float4(0.0), 1.0 - abs(v - plateL) * 8.0) + 0.001;
        float3 plate = (float3(s0.rgb) * w.x + float3(s1.rgb) * w.y + float3(s2.rgb) * w.z + float3(s3.rgb) * w.w)
            / (float(s0.a) * w.x + float(s1.a) * w.y + float(s2.a) * w.z + float(s3.a) * w.w + 0.0001);
        k = clamp(length(col - plate) / 0.6, 0.0, 1.0) * float(c.a);
    } else {
        k = float(c.a) * (0.45 + 0.55 * lum(col));
    }
    return half4(half3(ink) * k, k);
}
"""
