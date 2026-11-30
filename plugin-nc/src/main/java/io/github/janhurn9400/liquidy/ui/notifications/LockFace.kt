package io.github.janhurn9400.liquidy.ui.notifications

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.data.LockStyle
import io.github.janhurn9400.liquidy.data.SystemControls
import io.github.janhurn9400.liquidy.data.WeatherRepository
import io.github.janhurn9400.liquidy.design.NcLayout
import io.github.janhurn9400.liquidy.ui.Inter

// ── Clock in the chosen style (LockStyle) ──────────────────────────────────────────────────────────────────────────

private val SERIF = FontFamily(Typeface.create("serif", Typeface.BOLD))

/**
 * Draws the lock-screen clock in LockStyle's font/weight/colour, centred at [cx], digits starting at [top] and at most
 * [maxW] wide; [tallH] = digit height of the tall styles (the wide face scales from it). Returns the clock's bottom (px).
 */
fun DrawScope.drawLockClock(time: String, measurer: TextMeasurer, density: Float, cx: Float, top: Float, tallH: Float, maxW: Float,
                            alpha: Float = 1f, font: Int = LockStyle.font, weight: Float = LockStyle.weight,
                            colour: Color = LockStyle.clockColour, solid: Boolean = LockStyle.solid,
                            /** the edit view's clock handle: height × this, widths unchanged (LockStyle.height) */
                            heightScale: Float = LockStyle.height): Float {
    val body = if (solid) 1f else NcLayout.clockBody.value
    when (font) {
        0, 2 -> {
            // the original narrows a little as it gets lower (≈ 2 % at the lowest, T-NC.clockNarrow)
            val lowest = NcLayout.clockHMinScale.value
            val low = ((1f - heightScale) / (1f - lowest)).coerceIn(0f, 1f)
            var wh = tallH * (1f - NcLayout.clockHandleNarrow.value * low)
            val share = STROKE_MIN + (STROKE_MAX - STROKE_MIN) * weight
            val need = glassClockWidth(time, wh, density)
            if (need > maxW) wh *= maxW / need
            val h = wh * heightScale
            val w = glassClockWidth(time, h, density, wh)
            drawGlassClock(time, Offset(cx - w / 2, top), h, density, alpha, share, colour, if (font == 2) 0f else body, wh)
            return top + h
        }
        else -> {
            // text faces: wide (Inter, short and broad like 131 s) or serif (tall, condensed into the box)
            val wide = font == 1
            // the wide face is short: its height relative to the tall one as measured (86 / 235 pt)
            val px = if (wide) tallH * NcLayout.wideH.value / NcLayout.clockHeight.value else tallH
            val style = TextStyle(fontFamily = if (wide) Inter else SERIF,
                fontWeight = FontWeight((300 + 600 * weight).toInt().coerceIn(100, 900)), fontSize = (MEASURE_SP).sp)
            val l = measurer.measure(time, style)
            val cap = MEASURE_SP.sp.toPx() * CAP_EM
            val sy = px * heightScale / cap
            var sx = (px / cap) * (if (wide) 1f else SERIF_CONDENSE)
            if (l.size.width * sx > maxW) sx = maxW / l.size.width
            val w = l.size.width * sx
            val t = top
            drawContext.canvas.saveLayer(Rect(cx - w / 2 - 20f, t - 20f, cx + w / 2 + 20f, t + px * heightScale + 20f), Paint().apply { this.alpha = alpha })
            translate(cx - w / 2, t) {
                scale(sx, sy, Offset.Zero) {
                    translate(0f, -(l.firstBaseline - cap)) {
                        drawText(l, color = colour.copy(alpha = body))
                        if (!solid) drawText(l, color = colour.copy(alpha = 0.85f),
                            drawStyle = Stroke(NcLayout.clockRim.value * density / sx * 1.4f))
                    }
                }
            }
            drawContext.canvas.restore()
            return t + px * heightScale
        }
    }
}

private const val STROKE_MIN = 0.2f    // weight slider at the left
private const val STROKE_MAX = 0.48f   // … at the right; 0.5 → 0.34 (the original's "0" leaves only a narrow slit, 21.0 s)
private const val MEASURE_SP = 100f
private const val CAP_EM = 0.72f
private const val SERIF_CONDENSE = 0.55f

// ── Widgets under the clock ────────────────────────────────────────────────────────────────────────────────────────

object LockWidgets {
    class Type(val id: String, val label: String, val units: Int)
    val all = listOf(
        Type("battery", "Batteries", 1),
        Type("weather", "Weather", 1),
        Type("calendar", "Up Next", 2),
        Type("weatherWide", "Conditions", 2),
    )
    fun type(id: String) = all.firstOrNull { it.id == id }
    fun units(ids: List<String>) = ids.sumOf { type(it)?.units ?: 0 }
}

/** One lock-screen widget: monochrome, translucent like the original's (small = circle, wide = capsule-rect). */
@Composable
fun LockWidget(id: String, modifier: Modifier = Modifier) {
    val t = LockWidgets.type(id) ?: return
    val small = NcLayout.widgetSmall.value.dp
    val shape = if (t.units == 1) CircleShape else RoundedCornerShape(NcLayout.widgetCorner.value.dp)
    val w = if (t.units == 1) small else small * 2 + NcLayout.widgetGap.value.dp
    Box(modifier.size(w, small).clip(shape).background(Color.White.copy(alpha = WIDGET_FILL)), contentAlignment = Alignment.Center) {
        when (id) {
            "battery" -> BatteryRing()
            "weather" -> WeatherSmall()
            "calendar" -> UpNext()
            "weatherWide" -> WeatherWide()
        }
    }
}

@Composable
private fun BatteryRing() {
    val pct by SystemControls.batteryPercent
    val charging by SystemControls.charging
    Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = size.minDimension * 0.1f
            drawCircle(Color.White.copy(alpha = 0.25f), size.minDimension / 2 - sw / 2, style = Stroke(sw))
            drawArc(Color.White, -90f, 360f * pct / 100f, false, Offset(sw / 2, sw / 2), Size(size.width - sw, size.height - sw),
                style = Stroke(sw, cap = StrokeCap.Round))
        }
        BasicText((if (charging) "⚡" else "") + "$pct", style = label(15f, FontWeight.SemiBold))
    }
}

@Composable
private fun weather(): WeatherRepository.Weather? {
    val context = LocalContext.current
    LaunchedEffect(Unit) { runCatching { WeatherRepository.refresh(context) } }
    val st by WeatherRepository.state.collectAsState()
    return (st as? WeatherRepository.State.Ready)?.w
}

@Composable
private fun WeatherSmall() {
    val w = weather()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (w != null) io.github.janhurn9400.liquidy.ui.widgets.WeatherIcon(w.code, w.day, null, 22.dp)
        BasicText(w?.let { "${it.temp}°" } ?: "--", style = label(17f, FontWeight.SemiBold))
    }
}

@Composable
private fun WeatherWide() {
    val w = weather()
    Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (w != null) io.github.janhurn9400.liquidy.ui.widgets.WeatherIcon(w.code, w.day, null, 28.dp)
        Column(Modifier.padding(start = 8.dp)) {
            BasicText(w?.let { "${it.temp}° " + io.github.janhurn9400.liquidy.ui.widgets.conditionText(it.code, it.day) } ?: "Weather",
                style = label(14f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(w?.let { "H:${it.high}° L:${it.low}°" } ?: "", style = label(13f, FontWeight.Normal), maxLines = 1)
        }
    }
}

@Composable
private fun UpNext() {
    val context = LocalContext.current
    var ev by remember { mutableStateOf<io.github.janhurn9400.liquidy.ui.widgets.CalEvent?>(null) }
    LaunchedEffect(Unit) { ev = runCatching { io.github.janhurn9400.liquidy.ui.widgets.loadEvents(context).firstOrNull() }.getOrNull() }
    Column(Modifier.padding(horizontal = 12.dp).fillMaxSize(), verticalArrangement = Arrangement.Center) {
        BasicText(ev?.time ?: "No events", style = label(13f, FontWeight.SemiBold), maxLines = 1)
        BasicText(ev?.title ?: "Today", style = label(14f, FontWeight.Normal), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private fun label(sp: Float, w: FontWeight) = TextStyle(fontFamily = Inter, fontWeight = w, fontSize = sp.sp, color = Color.White)
private const val WIDGET_FILL = 0.14f

// ── Controls at the bottom ─────────────────────────────────────────────────────────────────────────────────────────

class LockControl(val id: String, val label: String, val path: Path?, val isOn: () -> Boolean, val run: (Context) -> Boolean)

object LockControls {
    private fun p(d: String) = PathParser().parsePathString(d).toPath()
    private fun open(c: Context, i: Intent) = runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

    /** run() returns true when it opened something (→ the Notification Center steps aside). */
    val all: List<LockControl> by lazy { listOf(
        LockControl("torch", "Flashlight", null, { SystemControls.torch.value }) { SystemControls.toggleTorch(it); false },
        LockControl("camera", "Camera", null, { false }) { open(it, Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) },
        LockControl("dnd", "Do Not Disturb", P.moon, { SystemControls.dnd.value }) { SystemControls.toggleDnd(it); false },
        LockControl("silent", "Silent Mode", P.bellOff, { SystemControls.silent.value }) { SystemControls.toggleSilent(it); false },
        LockControl("rotation", "Rotation Lock", P.rotationLock, { SystemControls.rotationLock.value }) { SystemControls.toggleRotationLock(it); false },
        LockControl("wifi", "Wi-Fi", P.wifi, { SystemControls.wifi.value }) { SystemControls.toggleWifi(it); false },
        LockControl("bluetooth", "Bluetooth", P.bluetooth, { SystemControls.bluetooth.value }) { SystemControls.toggleBluetooth(it); false },
        LockControl("airplane", "Airplane Mode", P.airplane, { SystemControls.airplane.value }) { SystemControls.toggleAirplane(it); false },
        LockControl("dark", "Dark Mode", P.contrast, { SystemControls.darkMode.value }) { SystemControls.toggleDarkMode(it); false },
        LockControl("location", "Location", P.location, { SystemControls.location.value }) { SystemControls.toggleLocation(it); false },
        LockControl("alarm", "Alarm", P.alarm, { false }) { open(it, Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS)) },
        LockControl("timer", "Timer", P.timer, { false }) { open(it, Intent(android.provider.AlarmClock.ACTION_SHOW_TIMERS)) },
        LockControl("calculator", "Calculator", P.calculator, { false }) {
            open(it, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR))
        },
        LockControl("none", "None", null, { false }) { false },
    ) }
    fun byId(id: String) = all.firstOrNull { it.id == id }

    /** Glyph of [c] centred in the current draw area, [h] px tall. */
    fun DrawScope.drawControlGlyph(c: LockControl, colour: Color, h: Float) {
        when (c.id) {
            "torch" -> drawTorchGlyph(colour, h)
            "camera" -> drawCameraGlyph(colour, h * 0.82f)
            else -> c.path?.let { path ->
                val s = h * 1.1f / 24f
                translate(center.x - 12f * s, center.y - 12f * s) { scale(s, s, Offset.Zero) { drawPath(path, colour) } }
            }
        }
    }
}

/** Glyphs: Material icon paths (Apache 2.0) — no SF Symbols. */
private object P {
    private fun p(d: String) = PathParser().parsePathString(d).toPath()
    val wifi = p("M1,9l2,2c4.97,-4.97 13.03,-4.97 18,0l2,-2C16.93,2.93 7.08,2.93 1,9zM9,17l3,3 3,-3c-1.65,-1.66 -4.34,-1.66 -6,0zM5,13l2,2c2.76,-2.76 7.24,-2.76 10,0l2,-2C15.14,9.14 8.87,9.14 5,13z")
    val bluetooth = p("M17.71,7.71L12,2h-1v7.59L6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 11,14.41V22h1l5.71,-5.71 -4.3,-4.29 4.3,-4.29zM13,5.83l1.88,1.88L13,9.59V5.83zM14.88,16.29L13,18.17v-3.76l1.88,1.88z")
    val airplane = p("M21,16v-2l-8,-5V3.5C13,2.67 12.33,2 11.5,2S10,2.67 10,3.5V9l-8,5v2l8,-2.5V19l-2,1.5V22l3.5,-1 3.5,1v-1.5L13,19v-5.5l8,2.5z")
    val moon = p("M12.3,2.5c-5.2,0.4 -9.3,4.7 -9.3,10 0,5.5 4.5,10 10,10 5.3,0 9.6,-4.1 10,-9.3 -1.3,1.7 -3.4,2.8 -5.7,2.8 -4,0 -7.2,-3.2 -7.2,-7.2 0,-2.3 1.1,-4.4 2.2,-6.3z")
    val bell = p("M12,22c1.1,0 2,-0.9 2,-2h-4c0,1.1 0.89,2 2,2zM18,16v-5c0,-3.07 -1.64,-5.64 -4.5,-6.32V4c0,-0.83 -0.67,-1.5 -1.5,-1.5s-1.5,0.67 -1.5,1.5v0.68C7.63,5.36 6,7.92 6,11v5l-2,2v1h16v-1l-2,-2z")
    val bellOff = p("M12,22c1.1,0 2,-0.9 2,-2h-4c0,1.1 0.89,2 2,2zM18,11c0,-3.07 -1.64,-5.64 -4.5,-6.32V4c0,-0.83 -0.67,-1.5 -1.5,-1.5s-1.5,0.67 -1.5,1.5v0.68c-0.15,0.03 -0.29,0.08 -0.42,0.12L18,13.68V11zM5.41,3.35L4,4.76l2.81,2.81C6.29,8.57 6,9.73 6,11v5l-2,2v1h14.24l1.74,1.74 1.41,-1.41L5.41,3.35z")
    val rotationLock = p("M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10c4.75,0 8.73,-3.31 9.75,-7.75h-2.07C18.7,17.6 15.6,20 12,20c-4.41,0 -8,-3.59 -8,-8s3.59,-8 8,-8c2.21,0 4.2,0.9 5.65,2.35L15,9h7V2l-2.95,2.95C17.26,3.13 14.76,2 12,2zM14.5,11v-1c0,-1.38 -1.12,-2.5 -2.5,-2.5S9.5,8.62 9.5,10v1C8.950,11 8.5,11.45 8.5,12v3.5c0,0.55 0.45,1 1,1h5c0.55,0 1,-0.45 1,-1V12c0,-0.55 -0.45,-1 -1,-1zM13.3,11h-2.6v-1c0,-0.72 0.58,-1.3 1.3,-1.3s1.3,0.58 1.3,1.3v1z")
    val contrast = p("M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM12,20V4c4.41,0 8,3.59 8,8s-3.59,8 -8,8z")
    val timer = p("M12,3c-4.97,0 -9,4.03 -9,9s4.03,9 9,9 9,-4.03 9,-9h-2c0,3.87 -3.13,7 -7,7s-7,-3.13 -7,-7 3.13,-7 7,-7V3zM12,3v6h-0.01l-0.99,-0.01V3zM11.3,12.7l-3.6,-4.9 0.8,-0.6 4.9,3.6c0.5,0.4 0.6,1.1 0.2,1.6 -0.4,0.5 -1.1,0.6 -1.6,0.2 -0.3,-0.2 -0.5,-0.5 -0.7,-0.9z")
    val calculator = p("M6,2h12c1.1,0 2,0.9 2,2v16c0,1.1 -0.9,2 -2,2H6c-1.1,0 -2,-0.9 -2,-2V4c0,-1.1 0.9,-2 2,-2zM7,5v4h10V5H7zM7,11v2h2v-2H7zM11,11v2h2v-2h-2zM15,11v2h2v-2h-2zM7,15v2h2v-2H7zM11,15v2h2v-2h-2zM15,15v4h2v-4h-2z")
    val alarm = p("M22,5.72l-4.6,-3.86 -1.29,1.53 4.6,3.86L22,5.72zM7.88,3.39L6.6,1.86 2,5.71l1.29,1.53 4.59,-3.85zM12.5,8H11v6l4.75,2.85 0.75,-1.23 -4,-2.37V8zM12,4c-4.97,0 -9,4.03 -9,9s4.02,9 9,9c4.97,0 9,-4.03 9,-9s-4.03,-9 -9,-9zM12,20c-3.87,0 -7,-3.13 -7,-7s3.13,-7 7,-7 7,3.13 7,7 -3.13,7 -7,7z")
    val location = p("M21,3L3,10.53v0.98l6.84,2.65L12.48,21h0.98L21,3z")
}
