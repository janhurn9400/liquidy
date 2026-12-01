package io.github.janhurn9400.liquidy.tuning

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.janhurn9400.liquidy.glass.Wallpaper
import io.github.janhurn9400.liquidy.ui.notifications.ClockFaces
import io.github.janhurn9400.liquidy.ui.notifications.GlassClockShader
import io.github.janhurn9400.liquidy.ui.notifications.buildGlassClockMask
import io.github.janhurn9400.liquidy.ui.notifications.drawLockClock
import java.io.File

/**
 * "Glass Art" (debug builds with the plugins compiled in, own launcher entry): README / store artwork made with the app's
 * real glass. A 2:1 card shows files/bg.png (else a generated gradient) and text drawn exactly like the Notification
 * Center's glass clock — the digits become a mask + height field (buildGlassClockMask / drawLockClock) and the clock's
 * shader (GlassClockShader) refracts the background through them. Defaults: "27" in the Rounded face, the clearest
 * glass with a wide refraction zone. Tap the card, or start it with --ez export true, to save it as files/glass.png:
 *
 *   adb push bg.png /sdcard/Android/data/io.github.janhurn9400.liquidy/files/bg.png
 *   adb shell am start -n io.github.janhurn9400.liquidy/.tuning.GlassArtActivity --ez export true
 *   adb pull /sdcard/Android/data/io.github.janhurn9400.liquidy/files/glass.png
 *
 * Options: --es text 27, --ei face 1 (ClockFaces: 0 Sans, 1 Rounded, …), --ef weight 1 (0…1 like the Font & Colour
 * slider), --ef cx 0.525 / --ef cy 0.5 (centre, share of the card), --ef cap 0.66 (digit height, share of the card
 * height), --ef zone 34 (refraction zone in pt; the clock uses 14), --ef glass 1.15 (the clock's clear ↔ frosted slider:
 * 1 = clearest the app offers, a little above removes the last frost and tint).
 */
class GlassArtActivity : ComponentActivity() {
    private var card = Rect.Zero

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        ClockFaces.load(this)
        val i = intent
        val text = i.getStringExtra("text") ?: "27"
        val face = i.getIntExtra("face", ClockFaces.ROUNDED)
        val weight = i.getFloatExtra("weight", 1f)
        val cx = i.getFloatExtra("cx", 0.525f); val cy = i.getFloatExtra("cy", 0.5f)
        val capShare = i.getFloatExtra("cap", 0.66f)
        val zonePt = i.getFloatExtra("zone", 34f)
        val glass = i.getFloatExtra("glass", 1.15f)
        val file = File(getExternalFilesDir(null), "bg.png")
        val bg = (if (file.exists()) BitmapFactory.decodeFile(file.path) else null)?.asImageBitmap()
            ?: Wallpaper.generateColorful(1600, 800)
        setContent {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(2f).align(Alignment.TopCenter)
                    .onGloballyPositioned { card = it.boundsInWindow() }
                    .clickable(remember { MutableInteractionSource() }, null) { export() }) {
                    val density = LocalDensity.current.density
                    val wPx = constraints.maxWidth; val hPx = constraints.maxHeight
                    Image(bg, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                    // the clock's recipe: cap = tallH × T-NC.clockHMin for a face that doesn't stretch (Rounded keeps its
                    // proportions); Sans would stretch to tallH
                    val cap = hPx * capShare
                    val tallH = cap / io.github.janhurn9400.liquidy.design.NcLayout.clockHMinScale.value
                    val mask = remember(wPx, hPx) {
                        buildGlassClockMask(wPx, hPx, density, zonePt * density) {
                            drawLockClock(text, null, density, wPx * cx, hPx * cy - cap / 2, tallH, wPx.toFloat(),
                                font = face, weight = weight, colour = Color.White, solid = true, heightScale = 1f)
                        }
                    }
                    val shader = remember { GlassClockShader() }
                    Canvas(Modifier.fillMaxSize()) {
                        if (mask != null) with(shader) {
                            drawGlassClockShader(mask, bg, 0f, glass, Color.White, density, wallScale = size.width / bg.width)
                        }
                    }
                }
            }
        }
        if (i.getBooleanExtra("export", false)) Handler(Looper.getMainLooper()).postDelayed({ export() }, EXPORT_DELAY_MS)
    }

    /** The card as it is on screen (glass included) → files/glass.png. */
    private fun export() {
        val r = card.takeIf { it.width > 0f } ?: return
        val bmp = Bitmap.createBitmap(r.width.toInt(), r.height.toInt(), Bitmap.Config.ARGB_8888)
        PixelCopy.request(window, android.graphics.Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt()), bmp, { res ->
            if (res != PixelCopy.SUCCESS) { android.util.Log.e("GlassArt", "PixelCopy failed: $res"); return@request }
            val f = File(getExternalFilesDir(null), "glass.png")
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            android.util.Log.i("GlassArt", "exported ${bmp.width}x${bmp.height} → $f")
        }, Handler(Looper.getMainLooper()))
    }

    private companion object { const val EXPORT_DELAY_MS = 2500L }
}
