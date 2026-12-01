package io.github.janhurn9400.liquidy.plugins

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.R
import io.github.janhurn9400.liquidy.plugin.Plugins
import io.github.janhurn9400.liquidy.ui.Inter
import io.github.janhurn9400.liquidy.motion.Motion
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Tile like the settings category tiles: Control Center = sliders on grey, Notification Center = card + dot on red. */
@Composable
fun PluginTile(id: String, sizePt: Float) {
    val bg = when (id) { CcPlugin.ID -> Color(0xFF636366); VolPlugin.ID -> Color(0xFF5856D6); else -> Color(0xFFFF3B30) }
    val shape = io.github.janhurn9400.liquidy.design.ContinuousRoundedShape((sizePt * TILE_CORNER).dp)
    Box(Modifier.size(sizePt.dp).clip(shape).background(Brush.verticalGradient(
        listOf(bg, Color(bg.red * TILE_SHADE, bg.green * TILE_SHADE, bg.blue * TILE_SHADE)))), contentAlignment = Alignment.Center) {
        if (id == CcPlugin.ID) androidx.compose.foundation.Image(rememberVectorPainter(io.github.janhurn9400.liquidy.ui.home.SettingsGlyphs.Tune), null,
            Modifier.size((sizePt * TILE_GLYPH).dp), colorFilter = ColorFilter.tint(Color.White))
        else if (id == VolPlugin.ID) Canvas(Modifier.size((sizePt * TILE_GLYPH).dp)) {
            // a slim level bar beside a speaker (drawn)
            val s = size.minDimension
            drawRoundRect(Color.White.copy(alpha = 0.35f), Offset(s * 0.62f, s * 0.08f), Size(s * 0.2f, s * 0.84f), CornerRadius(s * 0.1f))
            drawRoundRect(Color.White, Offset(s * 0.62f, s * 0.42f), Size(s * 0.2f, s * 0.5f), CornerRadius(s * 0.1f))
            val body = androidx.compose.ui.graphics.Path().apply {
                moveTo(s * 0.06f, s * 0.4f); lineTo(s * 0.18f, s * 0.4f); lineTo(s * 0.38f, s * 0.24f); lineTo(s * 0.38f, s * 0.76f)
                lineTo(s * 0.18f, s * 0.6f); lineTo(s * 0.06f, s * 0.6f); close()
            }
            drawPath(body, Color.White)
        }
        else Canvas(Modifier.size((sizePt * TILE_GLYPH).dp)) {
            // a notification card with an unread dot (drawn, no SF Symbol)
            val s = size.minDimension; val sw = s * 0.09f
            drawRoundRect(Color.White, Offset(s * 0.08f, s * 0.22f), Size(s * 0.76f, s * 0.62f), CornerRadius(s * 0.16f), style = Stroke(sw))
            drawCircle(bg, s * 0.2f, Offset(s * 0.82f, s * 0.22f))
            drawCircle(Color.White, s * 0.13f, Offset(s * 0.82f, s * 0.22f))
        }
    }
}

/**
 * The action at the end of a plugin row, App-Store-like: "Get" / "Update" capsule, progress ring while downloading,
 * "Installed" / "Built In" as text, "Try Again" after a failure. Reads [PluginInstaller.states] and [PluginRepo].
 */
@Composable
fun PluginAction(id: String, prominent: Boolean = false) {
    val context = LocalContext.current
    val state = PluginInstaller.states[id]
    @Suppress("UNUSED_VARIABLE") val changes = PluginRepo.changes // re-read disk state after install/remove
    val loaded = Plugins.loaded[id] != null
    when {
        // built in (debug / Play build): only on or off
        id in PluginInstaller.bundled -> io.github.janhurn9400.liquidy.ui.welcome.GlassToggle(loaded, { on -> PluginRepo.setEnabled(context, id, on) })
        state is PluginInstaller.State.Downloading -> ProgressRing(if (state.total > 0) state.read.toFloat() / state.total else 0f)
        state is PluginInstaller.State.Verifying -> Status(stringResource(R.string.plugins_checking))
        loaded && PluginRepo.updateAvailable(context, id) -> Capsule(stringResource(R.string.plugins_update), prominent) { PluginRepo.get(context, id) }
        loaded -> Status(stringResource(R.string.plugins_installed), GREEN)
        state is PluginInstaller.State.Failed -> Capsule(stringResource(R.string.plugins_retry), prominent) { PluginRepo.get(context, id) }
        else -> Capsule(stringResource(R.string.plugins_get), prominent) { PluginRepo.get(context, id) }
    }
}

@Composable
private fun Status(text: String, color: Color = GREY) =
    BasicText(text, style = TextStyle(fontFamily = Inter, fontSize = 16.sp, color = color, fontWeight = if (color == GREEN) FontWeight.SemiBold else FontWeight.Normal))

@Composable
private fun Capsule(text: String, prominent: Boolean = false, onClick: () -> Unit) {
    // prominent (showcase card): filled blue like the App Store's main button; otherwise the grey "Get" capsule
    Box(Modifier.height((if (prominent) 34 else 30).dp).clip(RoundedCornerShape(17.dp)).background(if (prominent) BLUE else CAPSULE)
        .clickable(remember { MutableInteractionSource() }, null, onClick = onClick).padding(horizontal = if (prominent) 22.dp else 16.dp),
        contentAlignment = Alignment.Center) {
        BasicText(text, style = TextStyle(fontFamily = Inter, fontSize = (if (prominent) 16 else 15).sp, fontWeight = FontWeight.Bold,
            color = if (prominent) Color.White else BLUE))
    }
}

/** App-Store-style download ring with a small stop square in the middle. */
@Composable
private fun ProgressRing(fraction: Float) = Canvas(Modifier.size(28.dp)) {
    val sw = 2.6.dp.toPx(); val r = (size.minDimension - sw) / 2
    drawCircle(CAPSULE, r, center, style = Stroke(sw))
    drawArc(BLUE, -90f, 360f * fraction.coerceIn(0f, 1f), false, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r),
        style = Stroke(sw, cap = StrokeCap.Round))
    val q = size.minDimension * 0.26f
    drawRoundRect(BLUE, Offset(center.x - q / 2, center.y - q / 2), Size(q, q), CornerRadius(q * 0.2f))
}

/**
 * Store-style main button (M-GET): "Get" → the capsule shrinks into a ring → short spinner → the ring fills with the
 * download (stop square inside) → it grows back into "Activate" (user, 2026-11-30: downloading doesn't switch anything
 * on). "Activate" makes it live with a confirm haptic and runs [onActivated] (Settings: the feature shows itself once);
 * then it reads "Installed". Failure → "Try Again", update → "Update". The ring follows the real bytes but never fills
 * faster than M-GET.fill, so the sequence stays readable.
 */
@Composable
fun GetButton(id: String, onActivated: (() -> Unit)?) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val state = PluginInstaller.states[id]
    @Suppress("UNUSED_VARIABLE") val changes = PluginRepo.changes
    val loaded = Plugins.loaded[id] != null
    val update = loaded && PluginRepo.updateAvailable(context, id)
    val waiting = !loaded && PluginRepo.pending(context, id) // downloaded, not activated
    val morph = remember { androidx.compose.animation.core.Animatable(0f) } // 0 capsule … 1 ring
    val fill = remember { androidx.compose.animation.core.Animatable(0f) }  // ring progress shown
    val spin = remember { androidx.compose.animation.core.Animatable(0f) }  // spinner angle
    val press = remember { androidx.compose.animation.core.Animatable(1f) }
    var spinning by remember { androidx.compose.runtime.mutableStateOf(false) }
    var busy by remember { androidx.compose.runtime.mutableStateOf(false) }
    var run by remember { androidx.compose.runtime.mutableIntStateOf(0) }

    fun real(s: PluginInstaller.State?) = when (s) {
        is PluginInstaller.State.Downloading -> if (s.total > 0) s.read.toFloat() / s.total else 0f
        PluginInstaller.State.Verifying -> 1f
        else -> 0f
    }
    androidx.compose.runtime.LaunchedEffect(spinning) {
        while (spinning) spin.animateTo(spin.value + 360f, androidx.compose.animation.core.tween(Motion.getSpinMs.value.toInt(),
            easing = androidx.compose.animation.core.LinearEasing))
    }
    androidx.compose.runtime.LaunchedEffect(run) {
        if (run == 0) return@LaunchedEffect
        busy = true; fill.snapTo(0f)
        launch { morph.animateTo(1f, Motion.getMorph.spec()) }
        spinning = true
        val t0 = android.os.SystemClock.uptimeMillis()
        // waiting until the bytes come (or it is already over)
        androidx.compose.runtime.snapshotFlow { PluginInstaller.states[id] }.first {
            it is PluginInstaller.State.Downloading || it == PluginInstaller.State.Verifying ||
                it is PluginInstaller.State.Installed || it is PluginInstaller.State.Failed
        }
        delay((Motion.getWaitMin.value.toLong() - (android.os.SystemClock.uptimeMillis() - t0)).coerceAtLeast(0))
        spinning = false
        while (true) {
            val s = PluginInstaller.states[id]
            if (s is PluginInstaller.State.Failed) break
            val done = s is PluginInstaller.State.Installed
            val target = if (done) 1f else real(s)
            if (target > fill.value) fill.animateTo(target, androidx.compose.animation.core.tween(
                ((target - fill.value) * Motion.getFillMs.value).toInt(), easing = androidx.compose.animation.core.LinearEasing))
            if (done) break
            androidx.compose.runtime.snapshotFlow { PluginInstaller.states[id] }.first { it != s } // next progress step
        }
        if (PluginInstaller.states[id] !is PluginInstaller.State.Failed) delay(Motion.getHold.value.toLong())
        morph.animateTo(0f, Motion.getMorph.spec())
        busy = false
    }

    val failed = state is PluginInstaller.State.Failed && !busy
    val label = when {
        failed -> stringResource(R.string.plugins_retry)
        update -> stringResource(R.string.plugins_update)
        waiting -> stringResource(R.string.plugins_activate)
        loaded -> stringResource(R.string.plugins_installed)
        else -> stringResource(R.string.plugins_get)
    }
    val filled = !loaded || update || failed // blue capsule (Get / Activate / Update / Try Again); "Installed" is grey
    val style = TextStyle(fontFamily = Inter, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = if (filled) Color.White else GREY)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val textW = with(density) { measurer.measure(label, style).size.width.toDp() }
    val m = morph.value
    val w = androidx.compose.ui.unit.lerp(textW + (GET_PAD_H * 2).dp, GET_RING.dp, m)
    val h = androidx.compose.ui.unit.lerp(GET_H.dp, GET_RING.dp, m)
    Box(Modifier.size(width = maxOf(w, GET_RING.dp), height = GET_H.dp), contentAlignment = Alignment.CenterEnd) {
        Box(Modifier.size(w, h)
            .graphicsLayer { scaleX = press.value; scaleY = press.value }
            .clip(RoundedCornerShape(h / 2))
            .background((if (filled) BLUE else CAPSULE).copy(alpha = 1f - m))
            .pointerInput(loaded, update, failed, busy, waiting) {
                detectTapGestures(
                    onPress = {
                        if (busy || (loaded && !update)) return@detectTapGestures
                        scope.launch { press.animateTo(Motion.getPress.value, Motion.pressOut.spec()) }
                        tryAwaitRelease()
                        scope.launch { press.animateTo(1f, Motion.pressOut.spec()) }
                    },
                    onTap = {
                        if (busy || (loaded && !update)) return@detectTapGestures
                        if (waiting) {
                            PluginRepo.activate(context, id)
                            io.github.janhurn9400.liquidy.data.Haptics.confirm(view)
                            onActivated?.invoke()
                        } else { PluginRepo.get(context, id); run++ }
                    })
            },
            contentAlignment = Alignment.Center) {
            BasicText(label, Modifier.graphicsLayer { alpha = (1f - m * 2.5f).coerceIn(0f, 1f) }, style = style, softWrap = false)
            val ringAlpha = ((m - 0.6f) / 0.4f).coerceIn(0f, 1f)
            if (ringAlpha > 0f) Canvas(Modifier.size(GET_RING.dp).graphicsLayer { alpha = ringAlpha }) {
                val sw = 2.6.dp.toPx(); val r = (size.minDimension - sw) / 2
                val tl = Offset(center.x - r, center.y - r); val sz = Size(2 * r, 2 * r)
                drawCircle(CAPSULE, r, center, style = Stroke(sw))
                if (spinning) drawArc(GREY, spin.value - 90f, SPINNER_SWEEP, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
                else {
                    drawArc(BLUE, -90f, 360f * fill.value, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
                    val q = size.minDimension * 0.26f
                    drawRoundRect(BLUE, Offset(center.x - q / 2, center.y - q / 2), Size(q, q), CornerRadius(q * 0.2f))
                }
            }
        }
    }
}

/**
 * App-Store-like presentation of a plugin (Settings › Plugins, setup): tile, name, tagline + download size, the main
 * action, a row of screenshots (tap = full screen), then the description and what it can do. [compact] (setup):
 * without description and feature list.
 */
@Composable
fun PluginShowcase(id: String, cardColor: Color, compact: Boolean = false, onActivated: (() -> Unit)? = null) {
    val cc = id == CcPlugin.ID
    val vol = id == VolPlugin.ID
    val shots = when { cc -> listOf(R.drawable.plugin_cc_shot1, R.drawable.plugin_cc_shot2); vol -> listOf(R.drawable.plugin_vol_shot1, R.drawable.plugin_vol_shot2, R.drawable.plugin_vol_shot3)
        else -> listOf(R.drawable.plugin_nc_shot1, R.drawable.plugin_nc_shot2, R.drawable.plugin_nc_shot3) }
    var zoomed by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Int?>(null) }
    androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(SHOWCASE_CORNER.dp)).background(cardColor)
        .padding(SHOWCASE_PAD.dp)) {
        androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
            PluginTile(id, if (compact) 48f else SHOWCASE_TILE)
            androidx.compose.foundation.layout.Spacer(Modifier.size(14.dp))
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                BasicText(stringResource(PluginRepo.nameRes(id)), style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold,
                    fontSize = (if (compact) 18 else 22).sp, color = Color.Black))
                BasicText(stringResource(when { cc -> R.string.plugin_cc_tagline; vol -> R.string.plugin_vol_tagline; else -> R.string.plugin_nc_tagline }), Modifier.padding(top = 2.dp, end = 10.dp),
                    style = TextStyle(fontFamily = Inter, fontSize = 14.sp, lineHeight = 18.sp, color = GREY))
                val size = PluginRepo.available[id]?.size?.takeIf { it > 0 }
                if (size != null && id !in PluginInstaller.bundled) BasicText(android.text.format.Formatter.formatShortFileSize(LocalContext.current, size),
                    Modifier.padding(top = 2.dp), style = TextStyle(fontFamily = Inter, fontSize = 12.sp, color = GREY))
                // what root / Shizuku add (tap → glass tip bubble, PluginTipBubble)
                PluginExtraChips(id, Modifier.padding(top = 8.dp))
            }
            // built in (debug / Play): on/off switch; otherwise the animated store button
            if (id in PluginInstaller.bundled) PluginAction(id) else GetButton(id, onActivated)
        }
        // volume: where the buttons are can be set again any time
        if (vol && onActivated != null && io.github.janhurn9400.liquidy.plugin.Plugins.loaded.containsKey(VolPlugin.ID))
            BasicText(stringResource(R.string.vol_position), Modifier.padding(top = 10.dp)
                .clickable(remember { MutableInteractionSource() }, null) { onActivated() },
                style = TextStyle(fontFamily = Inter, fontSize = 15.sp, color = BLUE))
        pluginError(id)?.let {
            BasicText(it, Modifier.padding(top = 8.dp), style = TextStyle(fontFamily = Inter, fontSize = 13.sp, color = Color(0xFFFF3B30)))
        }
        // screenshots: real captures of the plugin (Duo, both pages), rounded like device screens
        androidx.compose.foundation.layout.Row(Modifier.padding(top = 16.dp).fillMaxWidth()
            .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
            (if (compact) shots.take(1) else shots).forEach { res ->
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(res), null,
                    Modifier.height((if (compact) SHOT_H_COMPACT else SHOT_H).dp).aspectRatio(SHOT_ASPECT)
                        .clip(RoundedCornerShape(SHOT_CORNER.dp))
                        .border(0.5.dp, Color(0x22000000), RoundedCornerShape(SHOT_CORNER.dp))
                        .clickable(remember { MutableInteractionSource() }, null) { zoomed = res },
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            }
        }
        if (!compact) {
            BasicText(stringResource(when { cc -> R.string.plugin_cc_desc; vol -> R.string.plugin_vol_desc; else -> R.string.plugin_nc_desc }), Modifier.padding(top = 16.dp),
                style = TextStyle(fontFamily = Inter, fontSize = 15.sp, lineHeight = 20.sp, color = Color.Black))
            androidx.compose.ui.res.stringArrayResource(when { cc -> R.array.plugin_cc_features; vol -> R.array.plugin_vol_features; else -> R.array.plugin_nc_features }).forEach { f ->
                androidx.compose.foundation.layout.Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.Top) {
                    Canvas(Modifier.padding(top = 3.dp).size(14.dp)) { // check mark in a blue circle
                        drawCircle(BLUE)
                        val w = size.width
                        drawLine(Color.White, Offset(w * 0.28f, w * 0.52f), Offset(w * 0.44f, w * 0.68f), w * 0.13f, StrokeCap.Round)
                        drawLine(Color.White, Offset(w * 0.44f, w * 0.68f), Offset(w * 0.73f, w * 0.36f), w * 0.13f, StrokeCap.Round)
                    }
                    androidx.compose.foundation.layout.Spacer(Modifier.size(10.dp))
                    BasicText(f, style = TextStyle(fontFamily = Inter, fontSize = 15.sp, lineHeight = 20.sp, color = Color.Black))
                }
            }
        }
    }
    zoomed?.let { res ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { zoomed = null },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black).clickable(remember { MutableInteractionSource() }, null) { zoomed = null },
                contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(res), null, Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit)
            }
        }
    }
}

/** Failure text for [id] (shown under the row), null if none. */
@Composable
fun pluginError(id: String): String? =
    (PluginInstaller.states[id] as? PluginInstaller.State.Failed)?.let { stringResource(R.string.plugins_failed, it.message) }

// like the settings category tiles (LauncherSettings TILE_*)
private const val TILE_CORNER = 0.225f
private const val TILE_SHADE = 0.94f
private const val TILE_GLYPH = 0.62f
private val GREY = Color(0xFF8E8E93)
private val GREEN = Color(0xFF34C759)
private val BLUE = Color(0xFF007AFF)
private val CAPSULE = Color(0xFFE9E9EB)
private const val SHOWCASE_CORNER = 24f  // like the settings groups
private const val SHOWCASE_PAD = 18f
private const val SHOWCASE_TILE = 64f    // App Store product rows
private const val SHOT_H = 190f          // pt screenshot height in the showcase
private const val SHOT_H_COMPACT = 150f
private const val SHOT_ASPECT = 2854f / 2007f // the captures: Duo unfolded, landscape
private const val SHOT_CORNER = 12f
private const val GET_H = 34f            // store button capsule height
private const val GET_PAD_H = 22f
private const val GET_RING = 30f         // the ring it shrinks into
private const val SPINNER_SWEEP = 90f    // degrees of the waiting arc
