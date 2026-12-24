package io.github.janhurn9400.liquidy.ui.island

import io.github.janhurn9400.liquidy.data.LaunchedWhileStarted
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import io.github.janhurn9400.liquidy.motion.Motion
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

/** Left of the camera: artwork, picture or the app's icon; a call its handset, a timer its ring. */
@Composable
internal fun CompactLeading(a: LiveActivities.Activity) {
    if (a.kind == LiveActivities.Kind.Call) { Glyph(PHONE, 20f, GREEN); return }
    if (a.kind == LiveActivities.Kind.Timer) { TimerRing(a); return }
    val img = a.picture ?: a.icon
    val round = a.kind == LiveActivities.Kind.Call
    if (img != null) Image(img, null, Modifier.size(L.COMPACT_ART.dp).clip(if (round) CircleShape else RoundedCornerShape(6.dp)), contentScale = ContentScale.Crop)
}

/** Right of the camera: the one thing that changes. */
@Composable
internal fun CompactTrailing(a: LiveActivities.Activity) {
    when {
        a.kind == LiveActivities.Kind.Music -> Waveform(SystemControls.media.value?.playing == true, artTint(a.picture), Modifier.size(20.dp, 18.dp))
        a.kind == LiveActivities.Kind.Call && a.clock == null -> Waveform(true, GREEN, Modifier.size(20.dp, 18.dp))
        a.clock != null -> ClockText(a, 13f)
        a.short != null -> Small(a.short, tintOf(a))
        a.progress != null -> Ring(a.progress, tintOf(a))
        else -> a.icon?.let { Image(it, null, Modifier.size(L.COMPACT_ART.dp).clip(RoundedCornerShape(6.dp))) }
    }
}

/**
 * Text that changes while it is on screen blurs over into the new one, the default for Live Activities
 * (Apple, "Animating data updates in widgets and Live Activities"). Running clocks don't use it.
 */
@Composable
private fun Changing(value: String, content: @Composable (String) -> Unit) {
    val ms = Motion.islandText.value.toInt()
    AnimatedContent(value, transitionSpec = { fadeIn(tween(ms)) togetherWith fadeOut(tween(ms)) }, label = "island text") { shown ->
        val blur by transition.animateDp({ tween(ms) }, label = "island blur") { if (it == EnterExitState.Visible) 0.dp else L.CHANGE_BLUR.dp }
        Box(if (blur > 0.dp) Modifier.blur(blur, BlurredEdgeTreatment.Unbounded) else Modifier) { content(shown) }
    }
}

/** The detached circle of a second activity: its time if it has one, else its picture. */
@Composable
internal fun Minimal(a: LiveActivities.Activity) {
    if (a.clock != null) ClockText(a, 10.5f) else CompactLeading(a)
}

@Composable
private fun Small(t: String, c: Color, size: Float = 13f) = Changing(t) { BasicText(it, style = text(size, FontWeight.SemiBold, c), maxLines = 1, softWrap = false,
    // an app's status can be longer than the space beside the camera: smaller rather than cut off
    autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = size.sp)) }

/**
 * The expanded presentation: picture left, title + text, the clock or waveform right, below it progress and buttons.
 * [island]: the text starts below the camera. Taps outside the buttons are the caller's.
 */
@Composable
fun ActivityCard(a: LiveActivities.Activity, modifier: Modifier = Modifier, island: Boolean = false) {
    // calls and timers are one row with round buttons beside the content, like the original's
    when (a.kind) {
        // a call app that doesn't say which button hangs up keeps its own words, in the card below
        LiveActivities.Kind.Call -> if (a.actions.isEmpty() || a.actions.any { it.ends || it.answers }) { CallRow(a, modifier); return }
        LiveActivities.Kind.Timer -> { TimerRow(a, modifier); return }
        else -> Unit
    }
    val context = LocalContext.current
    val media = SystemControls.media.value.takeIf { a.kind == LiveActivities.Kind.Music }
    val output = androidx.compose.ui.res.stringResource(io.github.janhurn9400.liquidy.R.string.island_output)
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            (a.picture ?: a.icon)?.let {
                Image(it, null, Modifier.size(L.ART.dp).clip(if (a.kind == LiveActivities.Kind.Call) CircleShape else RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                // the camera sits at the top middle: the text starts below it
                if (island) Spacer(Modifier.height(16.dp))
                Changing(a.title) { BasicText(it, style = text(16f, FontWeight.SemiBold, Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                if (a.text.isNotBlank()) Changing(a.text) { BasicText(it, style = text(15f, FontWeight.Normal, FAINT), maxLines = if (media != null) 1 else 2, overflow = TextOverflow.Ellipsis) }
            }
            Spacer(Modifier.width(12.dp))
            when {
                media != null -> Waveform(media.playing, artTint(a.picture), Modifier.size(28.dp, 24.dp))
                a.clock != null -> ClockText(a, 17f)
                a.short != null -> Small(a.short, tintOf(a), 17f)
            }
        }
        if (media != null) {
            Spacer(Modifier.height(14.dp))
            MusicProgress(media)
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth()) {
                Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(36.dp), verticalAlignment = Alignment.CenterVertically) {
                    val t = media.controller.transportControls
                    Tap({ t.skipToPrevious() }) { Glyph(PREVIOUS, 32f) }
                    Tap({ if (media.playing) t.pause() else t.play() }) { Glyph(if (media.playing) PAUSE else PLAY, 38f) }
                    Tap({ t.skipToNext() }) { Glyph(NEXT, 32f) }
                }
                // where the sound goes, at the right end like the original's
                Box(Modifier.align(Alignment.CenterEnd).semantics { contentDescription = output }) {
                    Tap({ SystemControls.openOutput(context) }) { Glyph(OUTPUT, 22f, FAINT) }
                }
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
                    Box(Modifier.weight(1f).height(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f))
                        .pointerInput(act) { detectTapGestures { LiveActivities.perform(context, act) } }, contentAlignment = Alignment.Center) {
                        BasicText(act.title, style = text(15f, FontWeight.SemiBold, Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** Caller's picture, line above the name (as the app words it), name, and round decline / answer or hang-up buttons. */
@Composable
private fun CallRow(a: LiveActivities.Activity, modifier: Modifier) {
    Row(modifier.fillMaxWidth().heightIn(min = L.ROUND.dp), verticalAlignment = Alignment.CenterVertically) {
        (a.picture ?: a.icon)?.let {
            Image(it, null, Modifier.size(L.ROUND.dp).clip(CircleShape), contentScale = ContentScale.Crop)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            if (a.clock != null) ClockText(a, 14f)
            else if (a.text.isNotBlank()) Changing(a.text) { BasicText(it, style = text(14f, FontWeight.Normal, FAINT), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Changing(a.title) { BasicText(it, style = text(18f, FontWeight.SemiBold, Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        // hang up always first (left), answer at the outer edge; other actions (speaker …) keep their words in the app
        a.actions.filter { it.ends }.take(1).plus(a.actions.filter { it.answers }.take(1)).forEach { act ->
            Spacer(Modifier.width(12.dp))
            Round(act, if (act.ends) RED else GREEN) { Glyph(PHONE, 26f, Color.White, turn = if (act.ends) HANG_UP_TURN else 0f) }
        }
    }
}

/** Round buttons left, label and large digits right. */
@Composable
private fun TimerRow(a: LiveActivities.Activity, modifier: Modifier) =
    Row(modifier.fillMaxWidth().heightIn(min = L.ROUND.dp), verticalAlignment = Alignment.CenterVertically) {
        // Android's buttons are words only. A sign is shown only for words we know: the second button of many clocks is "+1 min"
        val acts = a.actions.take(2)
        acts.forEachIndexed { i, act ->
            if (i > 0) Spacer(Modifier.width(10.dp))
            when (timerSign(act.title, a.countDown)) {
                TimerSign.Pause -> Round(act, ORANGE.copy(alpha = 0.3f)) { Glyph(PAUSE, 26f, ORANGE) }
                TimerSign.Resume -> Round(act, ORANGE.copy(alpha = 0.3f)) { Glyph(PLAY, 26f, ORANGE) }
                TimerSign.Cancel -> Round(act, Color.White.copy(alpha = 0.2f)) { Glyph(CROSS, 24f) }
                null -> Round(act, Color.White.copy(alpha = 0.2f), words = true) {
                    BasicText(act.title, Modifier.padding(horizontal = 12.dp), style = text(14f, FontWeight.SemiBold, Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        BasicText(a.title, Modifier.padding(end = 8.dp).widthIn(max = 96.dp), style = text(14f, FontWeight.Medium, ORANGE), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (a.clock != null) ClockText(a, 38f, FontWeight.Normal) else BasicText(a.text, style = text(20f, FontWeight.Normal, ORANGE), maxLines = 1)
    }

internal enum class TimerSign { Pause, Resume, Cancel }

/** What a timer's button does, by its words (English and German, the app's languages); null = unknown, then the words are shown. */
internal fun timerSign(title: String, countDown: Boolean): TimerSign? = when (title.trim().lowercase()) {
    "pause", "pausieren", "anhalten" -> TimerSign.Pause
    "stop", "stopp", "stoppen" -> if (countDown) TimerSign.Cancel else TimerSign.Pause // a stopwatch goes on after "Stop"
    "resume", "start", "continue", "fortsetzen", "weiter", "starten" -> TimerSign.Resume
    "cancel", "reset", "delete", "end", "abbrechen", "zurücksetzen", "löschen", "beenden" -> TimerSign.Cancel
    else -> null
}

@Composable
private fun Round(act: LiveActivities.Action, fill: Color, words: Boolean = false, glyph: @Composable () -> Unit) {
    val context = LocalContext.current
    Box((if (words) Modifier.height(L.ROUND.dp).widthIn(min = L.ROUND.dp, max = 92.dp) else Modifier.size(L.ROUND.dp)).clip(CircleShape).background(fill).semantics { contentDescription = act.title }
        .pointerInput(act) { detectTapGestures { LiveActivities.perform(context, act) } }, contentAlignment = Alignment.Center) { glyph() }
}

/** A countdown runs down around the ring; Android doesn't say how long it was, so it counts from when we first saw it. */
@Composable
private fun TimerRing(a: LiveActivities.Activity) {
    val base = a.clock
    if (base == null || !a.countDown) { Ring(1f, ORANGE); return }
    var now by remember(base) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedWhileStarted(base) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    val whole = (base - a.seen).coerceAtLeast(1)
    Ring(((base - now).toFloat() / whole).coerceIn(0f, 1f), ORANGE)
}

@Composable
private fun Tap(onTap: () -> Unit, content: @Composable () -> Unit) {
    val now by androidx.compose.runtime.rememberUpdatedState(onTap)
    Box(Modifier.size(L.BUTTON.dp).pointerInput(Unit) { detectTapGestures { now() } }, contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun Glyph(p: Path, sizePt: Float, ink: Color = Color.White, turn: Float = 0f) = Canvas(Modifier.size(sizePt.dp)) {
    val s = size.minDimension / 24f
    rotate(turn) { scale(s, s, pivot = Offset.Zero) { drawPath(p, ink) } }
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
    LaunchedWhileStarted(m) { while (m.playing) { now = android.os.SystemClock.elapsedRealtime(); delay(500) } }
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
private fun ClockText(a: LiveActivities.Activity, size: Float, weight: FontWeight = FontWeight.SemiBold) {
    val base = a.clock ?: return
    var now by remember(base) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedWhileStarted(base) { while (true) { now = System.currentTimeMillis(); delay(1000 - abs(now - base) % 1000 + 5) } }
    val ms = clockMs(base, a.countDown, now)
    BasicText(span(ms), style = text(size, weight, tintOf(a)).copy(fontFeatureSettings = "tnum"), maxLines = 1, softWrap = false)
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
    LaunchedWhileStarted(playing) { while (playing) { delay(WAVE_STEP_MS); t += WAVE_STEP_MS / 1000f } }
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
private val OUTPUT = p("M6,22h12l-6,-6zM21,3H3c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h4v-2H3V5h18v12h-4v2h4c1.1,0 2,-0.9 2,-2V5c0,-1.1 -0.9,-2 -2,-2z")
// handset (Material "call", Apache 2.0) and a cross with round ends
private val PHONE = p("M6.62,10.79c1.44,2.83 3.76,5.14 6.59,6.59l2.2,-2.2c0.27,-0.27 0.67,-0.36 1.02,-0.24 1.12,0.37 2.33,0.57 3.57,0.57 0.55,0 1,0.45 1,1V20c0,0.55 -0.45,1 -1,1 -9.39,0 -17,-7.61 -17,-17 0,-0.55 0.45,-1 1,-1h3.5c0.55,0 1,0.45 1,1 0,1.25 0.2,2.45 0.57,3.57 0.11,0.35 0.03,0.74 -0.25,1.02l-2.2,2.2z")
private val CROSS = p("M5.2,6.6a1,1 0,0 1,1.4 -1.4L12,10.6l5.4,-5.4a1,1 0,0 1,1.4 1.4L13.4,12l5.4,5.4a1,1 0,0 1,-1.4 1.4L12,13.4l-5.4,5.4a1,1 0,0 1,-1.4 -1.4L10.6,12z")
private const val HANG_UP_TURN = 135f
private val FAINT = Color.White.copy(alpha = 0.6f)
private val GREEN = Color(0xFF30D158)
private val RED = Color(0xFFFF453A)
private val ORANGE = Color(0xFFFF9F0A)
private val BLUE = Color(0xFF0A84FF)
private const val WAVE_STEP_MS = 80L
