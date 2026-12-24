package io.github.janhurn9400.liquidy.glass

import android.graphics.BitmapShader
import android.graphics.Matrix as AndroidMatrix
import android.graphics.BlurMaskFilter
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.shapes.RoundedRectangularShape
import io.github.janhurn9400.liquidy.design.DesignTokens
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Fast Liquid Glass for glass that lies directly on the wallpaper (App Library tiles …) — looks the same as [LiquidGlass]
 * with a [WallpaperBackdrop], but without its per-frame cost (docs/GLASS.md › "Fast wallpaper glass").
 *
 * [LiquidGlass] (Kyant drawBackdrop) re-records the backdrop into its own offscreen layer and rebuilds the effect chain
 * (saturation → blur → lens RenderEffect) every frame the element moves, plus an offscreen layer for the clipped
 * content — ~10 tiles = ~20 offscreen passes per frame, measured 31 % janky frames on a Snapdragon 780G (10-18).
 * Here the wallpaper is a texture and ONE AGSL shader per tile does saturation + Kyant's lens (same code) while sampling
 * the wallpaper at the tile's current screen position; per frame only its uniforms change. The (static) shadow and light
 * rim are drawn by separate nodes that are not re-recorded while the tile moves. No offscreen layers at all.
 *
 * The small glass blur (T-GLASS.blur, 0.6 dp) is below what bilinear sampling smooths anyway; larger blur ("Tinted"
 * glass slider) uses a precomputed blurred wallpaper.
 */
@Composable
fun WallpaperGlass(
    wallpaper: ImageBitmap,
    shape: RoundedRectangularShape,
    modifier: Modifier = Modifier,
    thickness: Float = 1f,
    blur: Dp = DesignTokens.glassBlur.dp,
    whiteTint: Float = DesignTokens.glassWhiteTint.value,
    blackTint: Float = DesignTokens.glassTint.value,
    rimAlpha: Float? = null,
    /** false = frosted glass: no lens and no light rims (as in [LiquidGlass]). */
    refraction: Boolean = true,
    /** Blurred wallpaper blended in by [softAmount] (Today view/App Library); default = [LocalWallpaperBlur]. */
    soft: ImageBitmap? = LocalWallpaperBlur.current.blurred,
    softAmount: () -> Float = LocalWallpaperBlur.current.amount,
    content: @Composable BoxScope.() -> Unit = {},
) {
    if (io.github.janhurn9400.liquidy.tuning.DebugOptions.glassOff) {
        LiquidGlass(shape, modifier, content = content) // flat stand-in
        return
    }
    val clarity = GlassClarity.amount
    val tinted = GlassClarity.tintShare(clarity)
    val black = blackTint * (1f - tinted)
    val veil = DesignTokens.glassTintedVeil.value * tinted
    val grey = DesignTokens.glassTintedGrey.value
    val glass = remember { FastGlassState() }

    // Frosted ("Tinted" slider): blurred wallpaper, computed once per radius and shared by all tiles
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val blurPx = maxOf(blur.value, GlassClarity.frostBlurDp(clarity)) * density
    val frostKey = if (blurPx > SHARP_BLUR_PX) (blurPx / FROST_STEP_PX).roundToInt() * FROST_STEP_PX else 0f
    val frosted by produceState(FrostCache.get(wallpaper, frostKey), wallpaper, frostKey) {
        if (frostKey > 0f && value == null) value = FrostCache.compute(wallpaper, frostKey)
    }

    Box(modifier) {
        // 1 · shadow outside the shape: a blurred ROUNDED RECT — Skia draws that analytically on the GPU. A blurred free
        // path was rasterised on the CPU and uploaded again whenever the size changed (folder panel: every frame)
        // (not under clear glass: there the real wallpaper shows through and the shadow would be visible inside)
        // live wallpaper: it moves, so glass stays clear over it unless the user lined up a still picture by hand
        val clear = SystemWallpaper.isLive && !GlassAlign.isAligned
        if (!clear) Spacer(Modifier.matchParentSize().drawBehind { drawGlassShadow(shape, thickness) })
        // 2 · glass fill: the only part that follows the position (reads [FastGlassState.coords] while drawing)
        Spacer(
            Modifier
                .matchParentSize()
                .onGloballyPositioned { glass.coords = it }
                // own render layer: the fill is redrawn every frame the element moves (new wallpaper position) — without
                // this, that invalidation re-recorded the WHOLE parent layer (home page: all icons, labels, widgets) on
                // the main thread every frame, e.g. while pulling down search
                .graphicsLayer()
                .drawWithCache {
                    // the outline is a path: built per size, not on every frame a page or list moves
                    val outline = shape.createOutline(size, layoutDirection, this)
                    onDrawBehind {
                    val c = glass.coords ?: return@onDrawBehind
                    if (!c.isAttached) return@onDrawBehind
                    val shader = glass.shader(wallpaper, frosted ?: wallpaper, soft, softAmount())
                    glass.setUniforms(this, c, shape, thickness, tinted, refraction)
                    // live wallpaper: no readable pixels → clear glass (real wallpaper shows through; tint + rim only)
                    shader.setFloatUniform("clearGlass", if (clear) 1f else 0f)
                    // tints and the light rim are computed in the same shader (one draw, no masks, no layers)
                    glass.setSurface(this, black, whiteTint, veil, grey, if (refraction) rimAlpha ?: DesignTokens.glassRimHighlight.value else 0f)
                    drawOutline(outline, ShaderBrush(shader))
                    }
                }
        )
        content()
        // 4 · dark side rim (iOS 27, measured) — same as LiquidGlass
        if (refraction) GlassRim(shape, Modifier.matchParentSize(), lightAlpha = 0f)
    }
}

/**
 * What lies behind a panel, frozen and blurred once, for glass that can't sample its backdrop live (the Control Center,
 * on the home screen and over other apps, where the picture is a screenshot). Window pixels.
 */
class GlassStill private constructor(internal val full: ImageBitmap, internal val blurred: ImageBitmap) {
    /** Mean brightness of the picture, 0…1. */
    fun brightness(): Float = WallpaperRenderer.luminance(blurred)

    companion object {
        suspend fun of(source: ImageBitmap, blurPx: Float): GlassStill {
            val bitmap = source.asAndroidBitmap()
            // a layer snapshot is a hardware bitmap: the blur reads pixels
            val readable = if (bitmap.config != android.graphics.Bitmap.Config.HARDWARE) source else
                bitmap.copy(android.graphics.Bitmap.Config.ARGB_8888, false).asImageBitmap()
            return GlassStill(readable, WallpaperRenderer.softBlur(readable, blurPx, fullSize = false))
        }

        /** Lets go of the pictures the shared shader still holds (they can be a snapshot of another app). */
        fun release() {
            SharedGlassShaders.inputs = null
            val blank = BitmapShader(android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888),
                Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            SharedGlassShaders.fill.setInputShader("wall", blank)
            SharedGlassShaders.fill.setInputShader("soft", blank)
        }
    }
}

/** One element of the folders' glass over a [GlassStill]; drawn from a modifier, so the element can stretch it. */
class GlassPane {
    private val state = FastGlassState()

    fun track(coords: LayoutCoordinates) { state.coords = coords }

    /** Lens, saturation, [black] then [white] tint and the light rim. Returns false while the position is unknown. */
    fun draw(scope: DrawScope, still: GlassStill, outline: Outline, radius: Float, black: Float, white: Float): Boolean = with(scope) {
        val c = state.coords?.takeIf { it.isAttached } ?: return false
        val tinted = GlassClarity.tintShare(GlassClarity.amount)
        val shader = state.shader(still.full, still.blurred, null, 0f)
        state.setUniforms(this, c, radius, radius, radius, radius, 1f, tinted, true)
        shader.setFloatUniform("clearGlass", 0f)
        state.setSurface(this, black, white, DesignTokens.glassTintedVeil.value * tinted, DesignTokens.glassTintedGrey.value,
            DesignTokens.glassRimHighlight.value)
        drawOutline(outline, ShaderBrush(shader))
        return true
    }
}

/**
 * Shaders shared by ALL glass elements (compiled once — compiling per tile cost frames when the App Library appeared).
 * Safe because drawing happens on the main thread one after another and a RuntimeShader is snapshotted when it is
 * recorded (setting a uniform discards the native instance).
 */
private object SharedGlassShaders {
    val fill by lazy { RuntimeShader(FILL_SHADER) }
    val highlight by lazy { RuntimeShader(HIGHLIGHT_SHADER) }
    val shadow by lazy { RuntimeShader(SHADOW_SHADER) }
    var inputs: Triple<ImageBitmap, ImageBitmap, ImageBitmap?>? = null
}

/** Per-element state + reused objects (nothing is allocated per frame). */
private class FastGlassState {
    var coords: LayoutCoordinates? by mutableStateOf(null, neverEqualPolicy())
    private val fill get() = SharedGlassShaders.fill
    val highlight get() = SharedGlassShaders.highlight
    private val m = Matrix()
    private val m3 = FloatArray(9)

    fun shader(wallpaper: ImageBitmap, base: ImageBitmap, soft: ImageBitmap?, softAmount: Float): RuntimeShader {
        val key = Triple(wallpaper, base, soft)
        if (SharedGlassShaders.inputs != key) {
            SharedGlassShaders.inputs = key
            // the blurred pictures may be smaller than the wallpaper: stretched to its size
            fill.setInputShader("wall", bitmapShader(base, wallpaper))
            fill.setInputShader("soft", bitmapShader(soft ?: base, wallpaper))
        }
        fill.setFloatUniform("softMix", if (soft != null) softAmount.coerceIn(0f, 1f) else 0f)
        return fill
    }

    /** Lens values exactly as in [LiquidGlass]; local → screen mapping of the wallpaper as in [WallpaperBackdrop]. */
    fun setUniforms(scope: DrawScope, c: LayoutCoordinates, shape: RoundedRectangularShape, thickness: Float, tinted: Float, refraction: Boolean) = with(scope) {
        val k = shape.corners(size, layoutDirection, this)
        setUniforms(scope, c, k.topLeft, k.topRight, k.bottomRight, k.bottomLeft, thickness, tinted, refraction)
    }

    fun setUniforms(scope: DrawScope, c: LayoutCoordinates, topLeft: Float, topRight: Float, bottomRight: Float, bottomLeft: Float,
                    thickness: Float, tinted: Float, refraction: Boolean) = with(scope) {
        m.reset()
        c.findRootCoordinates().transformFrom(c, m) // local → root (= wallpaper pixels)
        val v = m.values
        m3[0] = v[0]; m3[1] = v[1]; m3[2] = v[3]
        m3[3] = v[4]; m3[4] = v[5]; m3[5] = v[7]
        m3[6] = v[12]; m3[7] = v[13]; m3[8] = v[15]
        fill.setFloatUniform("toRoot", m3)
        fill.setFloatUniform("size", size.width, size.height)
        fill.setFloatUniform("cornerRadii", topLeft, topRight, bottomRight, bottomLeft)
        fill.setFloatUniform("saturation", DesignTokens.glassSaturation.value)
        val corner = minOf(topLeft, topRight, bottomLeft, bottomRight)
        val height = DesignTokens.glassRefraction.value.dp.toPx().coerceAtMost(corner * DesignTokens.glassRefractionCornerShare.value)
        val amount = (height * DesignTokens.glassRefractionAmount.value * thickness.coerceAtLeast(1f) * (1f - tinted)).coerceAtMost(size.minDimension)
        val on = refraction && height > 0.5f && amount > 0.5f
        fill.setFloatUniform("lensOn", if (on) 1f else 0f)
        fill.setFloatUniform("refractionHeight", height.coerceAtLeast(1f))
        fill.setFloatUniform("refractionAmount", -amount) // Kyant passes it negated (samples inwards)
        fill.setFloatUniform("depthEffect", if (DesignTokens.glassDepth.value > 0.5f) 1f else 0f)
        fill.setFloatUniform("smear", DesignTokens.glassSmear.value)
    }

    /**
     * Surface tints (black, white, grey veil — SrcOver in this order, like LiquidGlass.onDrawSurface) and Kyant's
     * Highlight(width = T-GLASS.rim, Default(angle, falloff)) evaluated per pixel: a stroke of 2·ceil(width) centred on the
     * edge, clipped to the inside, blurred by BlurMaskFilter(width / 2) (σ = 0.57735·r + 0.5), × style alpha 0.5, added (Plus).
     */
    fun setSurface(scope: DrawScope, black: Float, white: Float, veil: Float, grey: Float, rim: Float) = with(scope) {
        fill.setFloatUniform("tints", black, white, veil, grey)
        val w = DesignTokens.glassRimWidth.dp.toPx()
        val on = rim > 0f && w > 0f
        fill.setFloatUniform("rimOn", if (on) 1f else 0f)
        fill.setFloatUniform("rimHalf", ceil(w.coerceAtMost(size.minDimension / 2f)))
        fill.setFloatUniform("rimSigma", (BLUR_RADIUS_TO_SIGMA * w / 2f + BLUR_SIGMA_BIAS).coerceAtLeast(0.01f))
        fill.setFloatUniform("rimAlpha", HIGHLIGHT_STYLE_ALPHA * rim)
        fill.setFloatUniform("lightAngle", Math.toRadians(DesignTokens.glassLightAngle.value.toDouble()).toFloat())
        fill.setFloatUniform("lightFalloff", DesignTokens.glassLightFalloff.value)
    }

    private fun bitmapShader(b: ImageBitmap, over: ImageBitmap) =
        BitmapShader(GpuBitmaps.of(b), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            if (b.width != over.width || b.height != over.height) {
                setLocalMatrix(AndroidMatrix().apply { setScale(over.width.toFloat() / b.width, over.height.toFloat() / b.height) })
                filterMode = BitmapShader.FILTER_MODE_LINEAR // a shader input is sampled nearest otherwise: blocky
            }
        }
}

/**
 * Kyant Shadow(radius, color) with its default offset (radius / 6 down): black × alpha blurred by BlurMaskFilter(radius)
 * (σ = 0.57735·r + 0.5), evaluated per pixel by a shader on the rounded-rect distance (Gaussian edge profile) — every
 * Skia mask/blur variant (free path, rounded rect, clip-out) allocated render targets per element per frame
 * (phone 10-18: 34 → 158 render targets, 5 % → 17 % janky). No clip: the opaque glass fill covers the inside.
 */
private fun DrawScope.drawGlassShadow(shape: RoundedRectangularShape, thickness: Float) {
    val alpha = DesignTokens.glassShadowAlpha.value
    val radius = (DesignTokens.glassShadowRadius.dp * thickness).toPx()
    if (alpha <= 0f || radius <= 0f) return
    val k = shape.corners(size, layoutDirection, this)
    val sigma = BLUR_RADIUS_TO_SIGMA * radius + BLUR_SIGMA_BIAS
    val pad = ceil(sigma * SHADOW_EXTENT_SIGMAS)
    val dy = radius / SHADOW_OFFSET_DIV
    val sh = SharedGlassShaders.shadow.apply {
        setFloatUniform("size", size.width, size.height)
        setFloatUniform("pad", pad)
        setFloatUniform("dy", dy)
        setFloatUniform("cornerRadius", minOf(k.topLeft, k.topRight, k.bottomLeft, k.bottomRight))
        setFloatUniform("sigma", sigma)
        setFloatUniform("alpha", alpha)
    }
    translate(-pad, -pad) {
        drawRect(ShaderBrush(sh), size = androidx.compose.ui.geometry.Size(size.width + 2 * pad, size.height + 2 * pad + dy))
    }
}

/**
 * GPU-resident (HARDWARE) copies of the sampled images. A mutable software bitmap in a shader is uploaded to the GPU
 * again on EVERY draw (simpleperf: ≈ 40 % of the RenderThread in glTexSubImage2D/texture allocation while a folder
 * opened) — a hardware bitmap lives on the GPU once. Weak keys: copies go with their source.
 */
private object GpuBitmaps {
    private val map = java.util.WeakHashMap<android.graphics.Bitmap, android.graphics.Bitmap>()
    fun of(img: ImageBitmap): android.graphics.Bitmap {
        val src = img.asAndroidBitmap()
        if (src.config == android.graphics.Bitmap.Config.HARDWARE) return src
        return synchronized(map) {
            map.getOrPut(src) { runCatching { src.copy(android.graphics.Bitmap.Config.HARDWARE, false) }.getOrNull() ?: src }
        }
    }
}

/** Blurred wallpaper copies for frosted glass, shared by all tiles (key: wallpaper + rounded radius). */
private object FrostCache {
    private val map = HashMap<Pair<ImageBitmap, Float>, ImageBitmap>()
    fun get(w: ImageBitmap, r: Float): ImageBitmap? = if (r <= 0f) null else synchronized(map) { map[w to r] }
    suspend fun compute(w: ImageBitmap, r: Float): ImageBitmap {
        get(w, r)?.let { return it }
        val b = WallpaperRenderer.softBlur(w, r, fullSize = false)
        synchronized(map) {
            map.keys.removeAll { it.first !== w } // old wallpaper
            map[w to r] = b
        }
        return b
    }
}

private const val SHARP_BLUR_PX = 2.5f   // below that, bilinear sampling ≈ the RenderEffect blur
private const val FROST_STEP_PX = 4f     // slider steps that share one blurred copy
private const val SHADOW_OFFSET_DIV = 6f // Kyant Shadow default offset = radius / 6
private const val HIGHLIGHT_STYLE_ALPHA = 0.5f // Kyant HighlightStyle.Default colour alpha
private const val BLUR_RADIUS_TO_SIGMA = 0.57735f // Skia: BlurMaskFilter radius → Gaussian sigma
private const val BLUR_SIGMA_BIAS = 0.5f
private const val SHADOW_EXTENT_SIGMAS = 3f // the Gaussian is ≈ 0 beyond 3σ

private const val SDF = """
float radiusAt(float2 coord, float4 radii) {
    if (coord.x >= 0.0) {
        if (coord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (coord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}
float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(cornerCoord, 0.0)) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}
float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        return sign(coord) * normalize(max(cornerCoord, 0.0));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}
"""

// Kyant's RoundedRectRefractionShader (backdrop 2.0.1), content = saturated wallpaper sampled at the screen position
private const val FILL_SHADER = """
uniform shader wall;
uniform shader soft;
uniform float softMix;
uniform float3x3 toRoot;
uniform float2 size;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;
uniform float smear;         // sideways softening of the refracted edge (× displacement)
uniform float saturation;
uniform float lensOn;
uniform float4 tints;        // black, white, veil alpha, veil grey
uniform float clearGlass;    // 1 = transparent base (live wallpaper behind, not readable)
uniform float rimOn;
uniform float rimHalf;       // half stroke width (px)
uniform float rimSigma;
uniform float rimAlpha;
uniform float lightAngle;
uniform float lightFalloff;
$SDF
float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}
half4 content(float2 p) {
    float3 r = toRoot * float3(p, 1.0);
    float2 q = r.xy / r.z;
    half4 c = wall.eval(q);
    if (softMix > 0.0) c = mix(c, soft.eval(q), half(softMix));
    half l = dot(c.rgb, half3(0.213, 0.715, 0.072));
    c.rgb = mix(half3(l), c.rgb, half(saturation));
    return c;
}
half4 lensed(float2 coord) {
    if (lensOn < 0.5) return content(coord);
    float2 halfSize = size * 0.5;
    float2 centeredCoord = coord - halfSize;
    float radius = radiusAt(coord, cornerRadii);
    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    if (-sd >= refractionHeight) {
        return content(coord);
    }
    sd = min(sd, 0.0);
    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = normalize(gradSdRoundedRect(centeredCoord, halfSize, gradRadius) + depthEffect * normalize(centeredCoord));
    float2 q = coord + d * grad;
    float spread = abs(d) * smear;
    if (spread < 1.0) return content(q);
    // the lens stretches a thin ring of the picture across the whole edge zone, which shows as hard streaks on a detailed
    // wallpaper. Real glass diffuses: average a few samples along the edge, more the further the light is bent.
    float2 side = float2(-grad.y, grad.x) * (spread / 6.0);
    half4 sum = content(q) + content(q + side) + content(q - side) + content(q + 2.0 * side) + content(q - 2.0 * side)
        + content(q + 3.0 * side) + content(q - 3.0 * side);
    return sum / 7.0;
}
float gaussCdf(float x) { return 1.0 / (1.0 + exp(-1.702 * x)); } // logistic ≈ Gaussian CDF (AGSL has no tanh/erf)
half4 main(float2 coord) {
    half4 c = clearGlass > 0.5 ? half4(0.0) : lensed(coord);
    // SrcOver of the tints on a premultiplied base (also on the transparent one)
    c = mix(c, half4(0.0, 0.0, 0.0, 1.0), half(tints.x));
    c = mix(c, half4(1.0), half(tints.y));
    c = mix(c, half4(half3(tints.w), 1.0), half(tints.z));
    if (rimOn > 0.5) {
        float2 halfSize = size * 0.5;
        float2 centeredCoord = coord - halfSize;
        float radius = radiusAt(coord, cornerRadii);
        float inside = -sdRoundedRect(centeredCoord, halfSize, radius);
        float cov = gaussCdf((rimHalf - inside) / rimSigma) - gaussCdf((-rimHalf - inside) / rimSigma);
        // only near the edge: on a capsule's centre line the gradient is normalize(0) = NaN (a visible line through the
        // page dots); Kyant only evaluates it inside its stroke band
        if (cov > 0.002) {
            float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
            float2 grad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);
            float intensity = pow(abs(dot(grad, float2(cos(lightAngle), sin(lightAngle)))), lightFalloff);
            if (intensity == intensity) { // skip NaN
                half v = half(rimAlpha * cov * intensity);
                c = min(c + half4(v, v, v, v), half4(1.0)); // Plus (premultiplied)
            }
        }
    }
    return c;
}
"""

// Kyant's DefaultHighlightShader (backdrop 2.0.1)
private const val HIGHLIGHT_SHADER = """
uniform float2 size;
uniform float4 cornerRadii;
layout(color) uniform half4 color;
uniform float angle;
uniform float falloff;
$SDF
half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = coord - halfSize;
    float radius = radiusAt(coord, cornerRadii);
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);
    float2 normal = float2(cos(angle), sin(angle));
    float d = dot(grad, normal);
    float intensity = pow(abs(d), falloff);
    return color * intensity;
}
"""

// Blurred rounded rect (drop shadow): Gaussian edge profile on the signed distance, premultiplied black
private const val SHADOW_SHADER = """
uniform float2 size;
uniform float pad;
uniform float dy;
uniform float cornerRadius;
uniform float sigma;
uniform float alpha;
float sdRR(float2 p, float2 h, float r) {
    float2 q = abs(p) - (h - float2(r));
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}
half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 p = coord - float2(pad, pad + dy) - halfSize;
    float sd = sdRR(p, halfSize, min(cornerRadius, min(halfSize.x, halfSize.y)));
    float a = alpha / (1.0 + exp(1.702 * sd / sigma));
    return half4(0.0, 0.0, 0.0, half(a));
}
"""
