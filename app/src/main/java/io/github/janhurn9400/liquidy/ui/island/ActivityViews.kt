package io.github.janhurn9400.liquidy.ui.island

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.data.LiveActivities
import io.github.janhurn9400.liquidy.data.SystemControls
import io.github.janhurn9400.liquidy.design.IslandLayout as L
import io.github.janhurn9400.liquidy.ui.Inter
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

/** Contents of a Live Activity: the two compact halves, and the expanded card (island and lock screen share it). */

/** Colour an activity is recognised by. */
private fun tintOf(a: LiveActivities.Activity) = when (a.kind) {
    LiveActivities.Kind.Call -> GREEN
    LiveActivities.Kind.Timer -> ORANGE
    LiveActivities.Kind.Navigation -> BLUE
    else -> Color.White
}

/** Left of the camera: artwork, picture or the app's icon. */
@Composable
internal fun CompactLeading(a: LiveActivities.Activity) {
    val img = a.picture ?: a.icon
    val round = a.kind == LiveActivities.Kind.Call
    if (img != null) Image(img, null, Modifier.size(L.COMPACT_ART.dp).clip(if (round) CircleShape else RoundedCornerShape(6.dp)), contentScale = ContentScale.Crop)
}

/** Right of the camera: the one thing that changes. */
@Composable
internal fun CompactTrailing(a: LiveActivities.Activity) {
    when {
        a.kind == LiveActivities.Kind.Music -> Waveform(SystemControls.media.value?.playing == true, artTint(a.picture), Modifier.size(20.dp, 18.dp))
        a.clock != null -> ClockText(a, 13f)
        a.short != null -> Small(a.short, tintOf(a))
        a.progress != null -> Ring(a.progress, tintOf(a))
        else -> a.icon?.let { Image(it, null, Modifier.size(L.COMPACT_ART.dp).clip(RoundedCornerShape(6.dp))) }
    }
}

/** The detached circle of a second activity: its time if it has one, else its picture. */
@Composable
internal fun Minimal(a: LiveActivities.Activity) {
    if (a.clock != null) ClockText(a, 10.5f) else CompactLeading(a)
}

@Composable
private fun Small(t: String, c: Color, size: Float = 13f) = BasicText(t, style = text(size, FontWeight.SemiBold, c), maxLines = 1, softWrap = false)

/**
 * The expanded presentation: picture left, title + text, the clock or waveform right, below it progress and buttons.
 * [island]: the text starts below the camera. Taps outside the buttons are the caller's.
 */
@Composable
fun ActivityCard(a: LiveActivities.Activity, modifier: Modifier = Modifier, island: Boolean = false) {
    val context = LocalContext.current
    val media = SystemControls.media.value.takeIf { a.kind == LiveActivities.Kind.Music }
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            (a.picture ?: a.icon)?.let {
                Image(it, null, Modifier.size(L.ART.dp).clip(if (a.kind == LiveActivities.Kind.Call) CircleShape else RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                // the camera sits at the top middle: the text starts below it
                if (island) Spacer(Modifier.height(16.dp))
                BasicText(a.title, style = text(16f, FontWeight.SemiBold, Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (a.text.isNotBlank()) BasicText(a.text, style = text(15f, FontWeight.Normal, FAINT), maxLines = if (media != null) 1 else 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(12.dp))
            when {
                media != null -> Waveform(media.playing, artTint(a.picture), Modifier.size(28.dp, 24.dp))
                a.clock != null -> ClockText(a, if (a.kind == LiveActivities.Kind.Timer) 34f else 17f)
                a.short != null -> Small(a.short, tintOf(a), 17f)
            }
        }
        if (media != null) {
            Spacer(Modifier.height(14.dp))
            MusicProgress(media)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(44.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                val t = media.controller.transportControls
                Tap({ t.skipToPrevious() }) { Glyph(PREVIOUS, 32f) }
                Tap({ if (media.playing) t.pause() else t.play() }) { Glyph(if (media.playing) PAUSE else PLAY, 38f) }
                Tap({ t.skipToNext() }) { Glyph(NEXT, 32f) }
            }
        }
        a.progress?.let {
            Spacer(Modifier.height(12.dp))
            Bar(it, tintOf(a))
        }
        if (a.actions.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                a.actions.take(3).forEach { act ->
                    val fill = when { act.ends -> RED; act.answers -> GREEN; a.kind == LiveActivities.Kind.Timer -> ORANGE.copy(alpha = 0.28f); else -> Color.White.copy(alpha = 0.18f) }
                    val ink = if (a.kind == LiveActivities.Kind.Timer && !act.ends) ORANGE else Color.White
                    Box(Modifier.weight(1f).height(40.dp).clip(CircleShape).background(fill)
                        .pointerInput(act) { detectTapGestures { LiveActivities.perform(context, act) } }, contentAlignment = Alignment.Center) {
                        BasicText(act.title, style = text(15f, FontWeight.SemiBold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun Tap(onTap: () -> Unit, content: @Composable () -> Unit) {
    val now by androidx.compose.runtime.rememberUpdatedState(onTap)
    Box(Modifier.size(L.BUTTON.dp).pointerInput(Unit) { detectTapGestures { now() } }, contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun Glyph(p: Path, sizePt: Float) = Canvas(Modifier.size(sizePt.dp)) {
    val s = size.minDimension / 24f
    scale(s, s, pivot = Offset.Zero) { drawPath(p, Color.White) }
}

@Composable
private fun Bar(p: Float, c: Color) = Canvas(Modifier.fillMaxWidth().height(6.dp)) {
    val r = CornerRadius(size.height / 2)
    drawRoundRect(Color.White.copy(alpha = 0.22f), cornerRadius = r)
    if (p > 0f) drawRoundRect(c, size = Size((size.width * p).coerceAtLeast(size.height), size.height), cornerRadius = r)
}

@Composable
private fun Ring(p: Float, c: Color) = Canvas(Modifier.size(20.dp)) {
    val w = size.width * 0.14f
    val st = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    val tl = Offset(w / 2, w / 2); val sz = Size(size.width - w, size.height - w)
    drawArc(Color.White.copy(alpha = 0.25f), 0f, 360f, false, tl, sz, style = st)
    drawArc(c, -90f, 360f * p, false, tl, sz, style = st)
}

@Composable
private fun MusicProgress(m: SystemControls.Media) {
    // ticks only while it plays and is on screen
    var now by remember(m) { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
    LaunchedEffect(m) { while (m.playing) { now = android.os.SystemClock.elapsedRealtime(); delay(500) } }
    val pos = (m.position + if (m.playing) ((now - m.positionAt) * m.speed).toLong() else 0L).coerceIn(0L, m.duration.coerceAtLeast(0L))
    if (m.duration <= 0) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        BasicText(span(pos), style = text(12f, FontWeight.Medium, FAINT))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) { Bar(pos.toFloat() / m.duration, Color.White.copy(alpha = 0.85f)) }
        Spacer(Modifier.width(10.dp))
        BasicText("-" + span(m.duration - pos), style = text(12f, FontWeight.Medium, FAINT))
    }
}

/** Running time of a call, stopwatch or timer. */
@Composable
private fun ClockText(a: LiveActivities.Activity, size: Float) {
    val base = a.clock ?: return
    var now by remember(base) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(base) { while (true) { now = System.currentTimeMillis(); delay(1000 - abs(now - base) % 1000 + 5) } }
    val ms = clockMs(base, a.countDown, now)
    BasicText(span(ms), style = text(size, FontWeight.SemiBold, tintOf(a)).copy(fontFeatureSettings = "tnum"), maxLines = 1, softWrap = false)
}

/** ms a clock shows: a countdown rounds up (1 s left until it is over), a running one down. */
internal fun clockMs(base: Long, countDown: Boolean, now: Long): Long =
    if (countDown) (base - now + 999).coerceAtLeast(0) else (now - base).coerceAtLeast(0)

internal fun span(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

/** Dancing bars while music plays, flat when paused. Steps at 12 fps — a full-rate animation would run all day. */
@Composable
private fun Waveform(playing: Boolean, color: Color, modifier: Modifier) {
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) { while (playing) { delay(WAVE_STEP_MS); t += WAVE_STEP_MS / 1000f } }
    Canvas(modifier) {
        val n = 5; val w = size.width / (n * 1.7f)
        for (i in 0 until n) {
            val k = if (!playing) 0.18f else 0.3f + 0.7f * abs(sin(t * (3.1f + i * 0.9f) + i * 1.7f))
            val h = (size.height * k).coerceAtLeast(w)
            val x = (size.width - w) * i / (n - 1)
            drawRoundRect(color, Offset(x, (size.height - h) / 2), Size(w, h), CornerRadius(w / 2))
        }
    }
}

/** The artwork's average colour, light enough to read on black. */
@Composable
private fun artTint(art: ImageBitmap?): Color = remember(art) {
    if (art == null) return@remember Color.White
    runCatching {
        val src = art.asAndroidBitmap().let { if (it.config == android.graphics.Bitmap.Config.HARDWARE) it.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else it }
        val px = android.graphics.Bitmap.createScaledBitmap(src, 1, 1, true).getPixel(0, 0)
        val hsv = FloatArray(3); android.graphics.Color.colorToHSV(px, hsv)
        hsv[2] = hsv[2].coerceAtLeast(0.85f); hsv[1] = hsv[1].coerceAtMost(0.65f)
        Color(android.graphics.Color.HSVToColor(hsv))
    }.getOrDefault(Color.White)
}

private fun text(size: Float, w: FontWeight, c: Color) = TextStyle(fontFamily = Inter, fontWeight = w, fontSize = size.sp, color = c)

private fun p(d: String) = PathParser().parsePathString(d).toPath()
private val PLAY = p("M7,4.5v15c0,0.8 0.85,1.3 1.55,0.9l12.5,-7.5c0.65,-0.4 0.65,-1.4 0,-1.8L8.55,3.6C7.85,3.2 7,3.7 7,4.5z")
private val PAUSE = p("M6,4h4v16H6zM14,4h4v16h-4z")
private val NEXT = p("M2,6.5v11c0,0.6 0.65,0.95 1.15,0.6L11,12.6v4.9c0,0.6 0.65,0.95 1.15,0.6l8.1,-5.5c0.45,-0.3 0.45,-0.9 0,-1.2l-8.1,-5.5C11.65,5.55 11,5.9 11,6.5v4.9L3.15,5.9C2.65,5.55 2,5.9 2,6.5z")
private val PREVIOUS = p("M22,6.5v11c0,0.6 -0.65,0.95 -1.15,0.6L13,12.6v4.9c0,0.6 -0.65,0.95 -1.15,0.6l-8.1,-5.5c-0.45,-0.3 -0.45,-0.9 0,-1.2l8.1,-5.5C12.35,5.55 13,5.9 13,6.5v4.9l7.85,-5.5C21.35,5.55 22,5.9 22,6.5z")
private val FAINT = Color.White.copy(alpha = 0.6f)
private val GREEN = Color(0xFF30D158)
private val RED = Color(0xFFFF453A)
private val ORANGE = Color(0xFFFF9F0A)
private val BLUE = Color(0xFF0A84FF)
private const val WAVE_STEP_MS = 80L
