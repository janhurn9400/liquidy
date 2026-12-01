package io.github.janhurn9400.liquidy.tuning

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Picture
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import io.github.janhurn9400.liquidy.R
import io.github.janhurn9400.liquidy.design.AboutLayout
import io.github.janhurn9400.liquidy.design.DesignTokens
import io.github.janhurn9400.liquidy.glass.ShapeGlass
import java.io.File
import kotlin.math.roundToInt

/**
 * Debug tool (README / store artwork): renders text as REAL Liquid Glass — the About banner's [ShapeGlass] (exact distance
 * field of the glyphs, lens + light rim, same tokens) — over a background image and saves the result as PNG, so artwork
 * shows the app's actual refraction instead of a painted imitation. Debug builds only (MainActivity, extra "glasstext"):
 *
 *   adb push bg.png /sdcard/Android/data/io.github.janhurn9400.liquidy/files/bg.png
 *   adb shell am start -n io.github.janhurn9400.liquidy/.MainActivity --es glasstext 27 \
 *       --ef gx 0.55 --ef gy 0.5 --ef gcap 0.62 [--ei gweight 700] [--ef grefr 0.065] [--ef gthick 1.6] [--ef gwhite 0.06]
 *   adb pull /sdcard/Android/data/io.github.janhurn9400.liquidy/files/glass.png
 *
 * gx / gy: centre of the text box as a share of the image, gcap: cap height as a share of the image height, grefr: the
 * refraction zone as a share of the cap height (AboutLayout.GLASS_EDGE_MAX by default). Output has the input's size.
 */
object GlassTextRenderer {
    fun render(c: Context, text: String, cx: Float, cy: Float, cap: Float, weight: Int, refr: Float, thick: Float, white: Float): File? = runCatching {
        val dir = c.getExternalFilesDir(null) ?: return null
        val bg = BitmapFactory.decodeFile(File(dir, "bg.png").path, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 })
            ?: return null
        val w = bg.width; val h = bg.height
        val base = runCatching { androidx.core.content.res.ResourcesCompat.getFont(c, R.font.inter_variable) }.getOrNull() ?: Typeface.DEFAULT
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(base, weight, false) }
        val b = Rect()
        paint.textSize = 100f; paint.getTextBounds(text, 0, text.length, b)
        paint.textSize = 100f * (h * cap) / b.height(); paint.getTextBounds(text, 0, text.length, b)
        val tx = w * cx - b.width() / 2f - b.left
        val ty = h * cy + b.height() / 2f - b.bottom
        val path = Path(); paint.getTextPath(text, 0, text.length, tx, ty, path)
        val wall = BitmapShader(bg, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        // same as the About banner, scaled by the image: refraction zone a share of the cap height, rim in px of a 3x screen
        val refraction = b.height() * refr
        val density = h / 800f   // artwork is drawn for an 800-pt-high card
        val glass = ShapeGlass.shader(path, w, h, wall, refraction, thick, white, AboutLayout.GLASS_RIM_ALPHA,
            DesignTokens.glassRimWidth.value * density)
        val picture = Picture()
        val cv = picture.beginRecording(w, h)
        cv.drawBitmap(bg, 0f, 0f, null)
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb((AboutLayout.GLASS_SHADOW_ALPHA * 255).roundToInt(), 0, 0, 0)
            maskFilter = BlurMaskFilter(AboutLayout.GLASS_SHADOW * density, BlurMaskFilter.Blur.NORMAL)
        }
        cv.save(); cv.translate(0f, AboutLayout.GLASS_SHADOW * density * 0.35f); cv.drawPath(path, shadow); cv.restore()
        cv.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = glass })
        picture.endRecording()
        // AGSL shaders only run on the GPU: render the picture into a hardware bitmap, then copy it out
        val out = Bitmap.createBitmap(picture, w, h, Bitmap.Config.HARDWARE).copy(Bitmap.Config.ARGB_8888, false)
        val f = File(dir, "glass.png")
        f.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        android.util.Log.i("GlassText", "rendered '$text' ${w}x$h → $f")
        f
    }.onFailure { android.util.Log.e("GlassText", "render failed", it) }.getOrNull()
}
