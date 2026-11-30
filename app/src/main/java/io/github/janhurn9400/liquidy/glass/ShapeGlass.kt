package io.github.janhurn9400.liquidy.glass

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RuntimeShader
import android.graphics.Shader
import io.github.janhurn9400.liquidy.design.DesignTokens
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Liquid Glass on an arbitrary path (Settings › About: the large "27"): the same lens + light rim as [WallpaperGlass]
 * (Kyant's RoundedRectRefractionShader / DefaultHighlightShader), but the signed distance of a rounded rect is replaced by
 * a real distance field of the path — an exact Euclidean distance transform of its mask (Felzenszwalb & Huttenlocher),
 * baked once into a bitmap with the depth below the edge and the outward normal. The outline itself is the sharp
 * anti-aliased mask, so the font's corners stay exactly as they are. Static: build it once per size (drawWithCache).
 */
object ShapeGlass {
    /**
     * @param wall the wallpaper in the same coordinates as [path]
     * @param refraction refraction zone (px): how far below the edge the lens bends
     * @param thickness more refraction for large glass (like LiquidGlass(thickness))
     */
    fun shader(path: Path, widthPx: Int, heightPx: Int, wall: Shader, refraction: Float, thickness: Float,
               white: Float, rimAlpha: Float, rimWidthPx: Float): RuntimeShader {
        val w = widthPx.coerceAtLeast(1); val h = heightPx.coerceAtLeast(1)
        // sharp mask: coverage
        val shape = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
        Canvas(shape).drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG))
        // distance field at FIELD_SCALE resolution (smooth enough, sampled with linear filtering)
        val fw = ceil(w * FIELD_SCALE).toInt().coerceAtLeast(1); val fh = ceil(h * FIELD_SCALE).toInt().coerceAtLeast(1)
        val small = Bitmap.createBitmap(fw, fh, Bitmap.Config.ALPHA_8)
        Canvas(small).apply { scale(fw / w.toFloat(), fh / h.toFloat()); drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG)) }
        val maxDepth = refraction + rimWidthPx * 2f
        val field = bake(small, maxDepth * FIELD_SCALE)
        val light = Math.toRadians(DesignTokens.glassLightAngle.value.toDouble())
        return RuntimeShader(SHADER).apply {
            setInputShader("wall", wall)
            setInputShader("shape", BitmapShader(shape, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP))
            setInputShader("field", BitmapShader(field, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                .apply { filterMode = BitmapShader.FILTER_MODE_LINEAR })
            setFloatUniform("fieldScale", fw / w.toFloat(), fh / h.toFloat())
            setFloatUniform("maxDepth", maxDepth)
            setFloatUniform("refractionHeight", refraction.coerceAtLeast(1f))
            setFloatUniform("refractionAmount", refraction * DesignTokens.glassRefractionAmount.value * thickness)
            setFloatUniform("saturation", DesignTokens.glassSaturation.value)
            setFloatUniform("white", white)
            setFloatUniform("rimHalf", ceil(rimWidthPx))
            setFloatUniform("rimSigma", (BLUR_RADIUS_TO_SIGMA * rimWidthPx / 2f + BLUR_SIGMA_BIAS).coerceAtLeast(0.01f))
            setFloatUniform("rimAlpha", rimAlpha)
            setFloatUniform("light", cos(light).toFloat(), sin(light).toFloat())
            setFloatUniform("lightFalloff", DesignTokens.glassLightFalloff.value)
        }
    }

    /** ARGB field: R, G = outward normal (0.5 + n / 2), B = depth below the edge / [maxDepth] (field px), A = 255. */
    private fun bake(mask: Bitmap, maxDepth: Float): Bitmap {
        val w = mask.width; val h = mask.height
        val alpha = ByteArray(w * h).also { mask.copyPixelsToBuffer(java.nio.ByteBuffer.wrap(it)) }
        val inf = 1e20f
        // squared distance to the nearest outside pixel
        val d = FloatArray(w * h) { if ((alpha[it].toInt() and 0xFF) >= 128) inf else 0f }
        val n = max(w, h)
        val f = FloatArray(n); val out = FloatArray(n); val v = IntArray(n); val z = FloatArray(n + 1)
        for (x in 0 until w) { for (y in 0 until h) f[y] = d[y * w + x]; edt1d(f, h, out, v, z); for (y in 0 until h) d[y * w + x] = out[y] }
        for (y in 0 until h) { for (x in 0 until w) f[x] = d[y * w + x]; edt1d(f, w, out, v, z); for (x in 0 until w) d[y * w + x] = out[x] }
        // depth with sub-pixel edge from the anti-aliased coverage, then lightly smoothed for clean normals
        val depth = FloatArray(w * h) { i ->
            val a = (alpha[i].toInt() and 0xFF) / 255f
            if (a <= 0f) 0f else max(sqrt(d[i]) - 1f + a, 0f)
        }
        val smooth = boxBlur(boxBlur(depth, w, h), w, h)
        val px = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            val gx = smooth[y * w + min(x + 1, w - 1)] - smooth[y * w + max(x - 1, 0)]
            val gy = smooth[min(y + 1, h - 1) * w + x] - smooth[max(y - 1, 0) * w + x]
            val len = sqrt(gx * gx + gy * gy)
            // outward = against the depth gradient
            val nx = if (len > 1e-5f) -gx / len else 0f; val ny = if (len > 1e-5f) -gy / len else 0f
            val r = ((nx * 0.5f + 0.5f) * 255f).roundToInt(); val g = ((ny * 0.5f + 0.5f) * 255f).roundToInt()
            val b = (min(depth[i] / maxDepth, 1f) * 255f).roundToInt()
            px[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    /** 1D squared Euclidean distance transform (Felzenszwalb & Huttenlocher 2012). */
    private fun edt1d(f: FloatArray, n: Int, d: FloatArray, v: IntArray, z: FloatArray) {
        var k = 0; v[0] = 0; z[0] = -Float.MAX_VALUE; z[1] = Float.MAX_VALUE
        for (q in 1 until n) {
            fun inter(p: Int) = ((f[q] + q * q) - (f[p] + p * p)) / (2f * q - 2f * p)
            var s = inter(v[k])
            while (s <= z[k]) { k--; s = inter(v[k]) }
            k++; v[k] = q; z[k] = s; z[k + 1] = Float.MAX_VALUE
        }
        k = 0
        for (q in 0 until n) {
            while (z[k + 1] < q) k++
            val p = v[k]; d[q] = (q - p).toFloat() * (q - p) + f[p]
        }
    }

    private fun boxBlur(src: FloatArray, w: Int, h: Int): FloatArray {
        val tmp = FloatArray(w * h); val dst = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var s = 0f; for (k in -1..1) s += src[y * w + (x + k).coerceIn(0, w - 1)]; tmp[y * w + x] = s / 3f
        }
        for (y in 0 until h) for (x in 0 until w) {
            var s = 0f; for (k in -1..1) s += tmp[(y + k).coerceIn(0, h - 1) * w + x]; dst[y * w + x] = s / 3f
        }
        return dst
    }

    private const val FIELD_SCALE = 0.5f
    private const val BLUR_RADIUS_TO_SIGMA = 0.57735f // Skia: BlurMaskFilter radius → Gaussian sigma
    private const val BLUR_SIGMA_BIAS = 0.5f

    private const val SHADER = """
uniform shader wall;
uniform shader shape;
uniform shader field;
uniform float2 fieldScale;
uniform float maxDepth;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float saturation;
uniform float white;
uniform float rimHalf;
uniform float rimSigma;
uniform float rimAlpha;
uniform float2 light;
uniform float lightFalloff;
float circleMap(float x) { return 1.0 - sqrt(1.0 - x * x); }
float gaussCdf(float x) { return 1.0 / (1.0 + exp(-1.702 * x)); }
half4 content(float2 p) {
    half4 c = wall.eval(p);
    half l = dot(c.rgb, half3(0.213, 0.715, 0.072));
    c.rgb = mix(half3(l), c.rgb, half(saturation));
    return c;
}
half4 main(float2 p) {
    float cov = float(shape.eval(p).a);
    if (cov <= 0.0) return half4(0.0);
    half4 f = field.eval(p * fieldScale);
    float depth = float(f.b) * maxDepth;
    float2 n = float2(f.rg) * 2.0 - 1.0;
    float nl = length(n);
    float2 outward = nl > 0.2 ? n / nl : float2(0.0);
    half4 c;
    if (depth >= refractionHeight || nl <= 0.2) {
        c = content(p);
    } else {
        float d = circleMap(1.0 - depth / refractionHeight) * refractionAmount;
        c = content(p + d * outward);
    }
    c = mix(c, half4(1.0), half(white));
    float band = gaussCdf((rimHalf - depth) / rimSigma) - gaussCdf((-rimHalf - depth) / rimSigma);
    if (band > 0.002 && nl > 0.2) {
        half v = half(rimAlpha * band * pow(abs(dot(outward, light)), lightFalloff));
        c = min(c + half4(v), half4(1.0));
    }
    return c * half(cov);
}
"""
}
