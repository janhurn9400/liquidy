package io.github.janhurn9400.liquidy.data

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.view.Display
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap

/**
 * What lies behind an overlay over other apps, for real Liquid Glass there (the volume pill, panels pulled over an app):
 * Liquidy can't read another app's pixels live, so the accessibility service takes ONE screenshot the moment the glass
 * is about to appear, and the glass refracts that still (WallpaperGlass with the shot as its "wallpaper"). Android allows
 * about three per second; one per appearance is enough — while a pill or a pulled panel is on screen the app behind
 * barely moves. The shot stays in memory only (never written
 * or logged) and is let go when the glass that asked for it closes. Secure windows (FLAG_SECURE) give no
 * picture → the caller falls back to frosted / dark glass.
 */
object ScreenBackdrop {
    /** The last shot (screen pixels, current rotation), only while it can still be handed out again; else null. */
    @Volatile var last: ImageBitmap? = null
        private set
    private var takenAt = 0L

    /** Takes a screenshot through [s]; [onDone] runs on the main thread with it, or null if Android refused. */
    fun capture(s: AccessibilityService, onDone: (ImageBitmap?) -> Unit) {
        val now = android.os.SystemClock.uptimeMillis()
        // Android refuses shots closer than ≈ 333 ms apart: reuse the last one then
        if (now - takenAt < MIN_INTERVAL_MS && last != null) { onDone(last); return }
        takenAt = now
        val main = s.mainExecutor
        runCatching {
            s.takeScreenshot(Display.DEFAULT_DISPLAY, main, object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(r: AccessibilityService.ScreenshotResult) {
                    val img = runCatching {
                        val hw = Bitmap.wrapHardwareBuffer(r.hardwareBuffer, r.colorSpace)
                        // a software copy: the glass shader samples it with a BitmapShader every frame
                        val sw = hw?.copy(Bitmap.Config.ARGB_8888, false)
                        r.hardwareBuffer.close()
                        sw?.asImageBitmap()
                    }.getOrNull()
                    last = img
                    // only held for the rate limit: after that nobody but the glass that asked keeps it
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ if (last === img) last = null }, MIN_INTERVAL_MS)
                    onDone(img)
                }
                override fun onFailure(errorCode: Int) { android.util.Log.w("ScreenBackdrop", "screenshot failed $errorCode"); onDone(null) }
            })
        }.onFailure { onDone(null) }
    }

    /** The part of [img] under a window at [x], [y] of [w] × [h] px (that window's own coordinates start at 0, 0). */
    fun crop(img: ImageBitmap, x: Int, y: Int, w: Int, h: Int): ImageBitmap? = runCatching {
        val src = img.asAndroidBitmap()
        val l = x.coerceIn(0, src.width - 1); val t = y.coerceIn(0, src.height - 1)
        val out = Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(out).drawBitmap(src, android.graphics.Rect(l, t, minOf(src.width, x + w), minOf(src.height, y + h)),
            android.graphics.Rect(l - x, t - y, minOf(src.width, x + w) - x, minOf(src.height, y + h) - y), null)
        out.asImageBitmap()
    }.getOrNull()

    private const val MIN_INTERVAL_MS = 340L
}
