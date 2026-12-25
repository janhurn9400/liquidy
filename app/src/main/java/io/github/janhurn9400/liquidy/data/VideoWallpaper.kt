package io.github.janhurn9400.liquidy.data

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.PowerManager
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/**
 * The video the user chose as wallpaper: one private copy (picker URIs expire, the original may be deleted).
 * A launcher can't hand Android a video, so [VideoWallpaperService] is an ordinary live wallpaper that the user
 * confirms once on Android's preview screen (there also: Home Screen only, or lock screen too).
 */
object VideoWallpaper {
    private const val DIR = "video_wallpaper"
    private val engines = LinkedHashSet<() -> Unit>()

    /** Counts chosen videos, so the launcher reloads its still picture. */
    private val versionState = mutableIntStateOf(0)
    val version: Int get() = versionState.intValue

    fun file(context: Context): File? = File(context.filesDir, DIR).listFiles()?.filter { it.name.endsWith(".video") }?.maxByOrNull { it.name }

    /** Android is showing our video wallpaper right now. */
    fun isActive(context: Context): Boolean = runCatching {
        WallpaperManager.getInstance(context).wallpaperInfo?.component == component(context)
    }.getOrDefault(false)

    fun component(context: Context) = ComponentName(context, VideoWallpaperService::class.java)

    /** Copies the chosen video into app storage; false (the previous one stays) if it can't be read as a video. */
    suspend fun keep(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        val tmp = File(dir, "incoming")
        val ok = runCatching {
            context.contentResolver.openInputStream(uri)!!.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            frame(tmp)?.also { it.recycle() } != null
        }.getOrDefault(false)
        if (!ok) { tmp.delete(); return@withContext false }
        val file = File(dir, "${System.currentTimeMillis()}.video")
        if (!tmp.renameTo(file)) { tmp.delete(); return@withContext false }
        dir.listFiles { f -> f != file }?.forEach { it.delete() }
        withContext(Dispatchers.Main) {
            versionState.intValue++
            engines.toList().forEach { it() }
        }
        true
    }

    /** Android's preview screen for the video wallpaper. */
    fun openPreview(context: Context) {
        runCatching {
            context.startActivity(Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component(context)))
        }.onFailure { android.util.Log.w("VideoWallpaper", "no live wallpaper preview", it) }
    }

    /**
     * First frame of the video, cropped to [w]×[h] like the player shows it. The home screen uses it wherever an
     * opaque still picture is needed (Notification Center, label brightness, blur without Android's window blur).
     */
    suspend fun still(context: Context, w: Int, h: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        val src = file(context)?.let(::frame) ?: return@withContext null
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val scale = max(w.toFloat() / src.width, h.toFloat() / src.height)
        val dw = src.width * scale; val dh = src.height * scale
        Canvas(out).drawBitmap(src, null, RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
        src.recycle()
        out.frozen().asImageBitmap()
    }

    internal fun frame(file: File): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(file.path)
            r.getFrameAtTime(0)
        } catch (e: RuntimeException) { null } finally { r.release() }
    }

    internal fun register(reload: () -> Unit) { engines.add(reload) }
    internal fun unregister(reload: () -> Unit) { engines.remove(reload) }
}

/**
 * Plays [VideoWallpaper] muted and in a loop. It runs only while the wallpaper can be seen: Android reports it
 * hidden behind apps and with the display off; battery saver and a dozing (always-on) display pause it too.
 */
class VideoWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = VideoEngine()

    private inner class VideoEngine : Engine() {
        private var player: MediaPlayer? = null
        private var prepared = false
        private var playing: java.io.File? = null
        private var colors: WallpaperColors? = null
        private val power by lazy { getSystemService(PowerManager::class.java) }
        private val reload: () -> Unit = { release(); open(); updateColors() }
        private val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = update()
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            registerReceiver(receiver, IntentFilter().apply {
                addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
                addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON)
            })
            VideoWallpaper.register(reload)
            updateColors()
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) { super.onSurfaceCreated(holder); open() }
        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            if (player == null) VideoWallpaper.file(this@VideoWallpaperService)?.takeIf(::givenUp)?.let(::drawStill)
        }
        override fun onSurfaceDestroyed(holder: SurfaceHolder) { release(); super.onSurfaceDestroyed(holder) }
        override fun onVisibilityChanged(visible: Boolean) = update()
        override fun onDestroy() {
            VideoWallpaper.unregister(reload)
            runCatching { unregisterReceiver(receiver) }
            release()
            super.onDestroy()
        }

        /** Android asks for these for icon tints and light or dark text: taken from the first frame. */
        override fun onComputeColors(): WallpaperColors? = colors

        private fun updateColors() {
            val file = VideoWallpaper.file(this@VideoWallpaperService) ?: return
            Thread {
                val r = MediaMetadataRetriever()
                val c = runCatching {
                    r.setDataSource(file.path)
                    r.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, COLOR_SAMPLE_PX, COLOR_SAMPLE_PX)
                        ?.let { WallpaperColors.fromBitmap(it) }
                }.getOrNull()
                r.release()
                if (c != null) android.os.Handler(mainLooper).post { colors = c; notifyColorsChanged() }
            }.start()
        }

        private fun open() {
            val surface = surfaceHolder?.surface?.takeIf { it.isValid } ?: return
            val file = VideoWallpaper.file(this@VideoWallpaperService) ?: return
            if (givenUp(file)) { drawStill(file); return }
            val p = MediaPlayer()
            runCatching {
                p.setDataSource(file.path)
                p.setSurface(surface)
                p.setVolume(0f, 0f)
                p.isLooping = true
                p.setOnPreparedListener {
                    runCatching {
                        prepared = true
                        it.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING)
                        it.seekTo(0L, MediaPlayer.SEEK_CLOSEST) // a picture even when it starts paused
                        update()
                    }.onFailure { e -> fail(file, e.toString()) }
                }
                p.setOnErrorListener { _, what, extra -> fail(file, "playback error $what/$extra"); true }
                player = p
                playing = file
                p.prepareAsync()
            }.onFailure { if (player == null) p.release(); fail(file, it.toString()) }
        }

        private val failures by lazy { getSharedPreferences("video_wallpaper", MODE_PRIVATE) }

        private fun givenUp(file: java.io.File) = failures.getInt(file.name, 0) >= MAX_FAILURES

        /** A video that keeps failing stays a still picture; choosing a video again starts over (new file name). */
        private fun fail(file: java.io.File, why: String) {
            android.util.Log.w("VideoWallpaper", "can't play: $why")
            failures.edit().putInt(file.name, failures.getInt(file.name, 0) + 1).apply()
            release()
            if (givenUp(file)) drawStill(file) else open()
        }

        private fun drawStill(file: java.io.File) {
            val holder = surfaceHolder ?: return
            runCatching {
                val frame = VideoWallpaper.frame(file) ?: return
                val canvas = holder.lockCanvas() ?: return
                try {
                    val scale = max(canvas.width.toFloat() / frame.width, canvas.height.toFloat() / frame.height)
                    val w = frame.width * scale; val h = frame.height * scale
                    canvas.drawBitmap(frame, null, RectF((canvas.width - w) / 2, (canvas.height - h) / 2,
                        (canvas.width + w) / 2, (canvas.height + h) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
                } finally { holder.unlockCanvasAndPost(canvas) }
                frame.recycle()
            }.onFailure { android.util.Log.w("VideoWallpaper", "no still", it) }
        }

        private fun update() {
            val p = player ?: return
            if (!prepared) return
            val play = isVisible && power.isInteractive && !power.isPowerSaveMode
            runCatching { if (play && !p.isPlaying) p.start() else if (!play && p.isPlaying) {
                p.pause()
                playing?.let { failures.edit().remove(it.name).apply() } // it played fine: old hiccups don't add up
            } }
                .onFailure { android.util.Log.w("VideoWallpaper", "start/pause", it) }
        }

        private fun release() {
            prepared = false
            player?.release()
            player = null
        }
    }

    private companion object {
        const val COLOR_SAMPLE_PX = 128
        const val MAX_FAILURES = 3
    }
}
