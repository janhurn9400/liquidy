package io.github.janhurn9400.liquidy.ui.widgets

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.janhurn9400.liquidy.data.LaunchedWhileStarted
import androidx.compose.ui.text.drawText
import android.Manifest
import android.content.Context
import io.github.janhurn9400.liquidy.R
import androidx.compose.ui.res.stringResource
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.provider.CalendarContract
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import io.github.janhurn9400.liquidy.glass.widgetGlass
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.github.janhurn9400.liquidy.ui.Inter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle as JTextStyle
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/** Own iOS-like widgets (no Apple asset; structure after recording6/7). */
object IosWidgetTypes {
    const val CLOCK = "ios:clock"
    const val CALENDAR = "ios:calendar"
    const val BATTERY = "ios:battery"
    const val WEATHER = "ios:weather"
    const val PHOTOS = "ios:photos"
    const val REMINDERS = "ios:reminders"
    const val SCREEN_TIME = "ios:screentime"
    const val MUSIC = "ios:music"
    const val SHORTCUTS = "ios:shortcuts"
    const val NOTES = "ios:notes"
    const val STOCKS = "ios:stocks"
    const val NEWS = "ios:news"
    const val CONTACTS = "ios:contacts"
    val all = listOf(CLOCK, CALENDAR, BATTERY, WEATHER, PHOTOS, REMINDERS, SCREEN_TIME, MUSIC, SHORTCUTS, NOTES, STOCKS, NEWS, CONTACTS)
    /** Offered as extra large (4×6, a whole page) — the same ones as in iOS 27; its clock and batteries aren't. */
    val extraLarge = setOf(CALENDAR, WEATHER, PHOTOS, REMINDERS)
}

/** Tapping an own widget opens the matching app (iOS: Calendar → Calendar, Clock → Clock, Batteries → nothing). */
fun openWidgetApp(context: Context, type: String, from: android.graphics.RectF? = null, widgetKey: String? = null) {
    if (type == IosWidgetTypes.REMINDERS) { RemindersStore.sheetOpen = true; return } // own list instead of a third-party app
    if (type == IosWidgetTypes.NOTES) { NotesStore.sheetOpen = true; return }
    val intent = when (type) {
        IosWidgetTypes.CALENDAR -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
        // open the clock APP (its normal start screen), found via the alarm action — only resolved, never sent: sending
        // SHOW_ALARMS is an alarm API that AOSP/LineageOS DeskClock guards with SET_ALARM (we only show a clock)
        IosWidgetTypes.CLOCK -> context.packageManager.resolveActivity(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS), 0)
            ?.activityInfo?.packageName?.let { context.packageManager.getLaunchIntentForPackage(it) }
            ?: Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS)
        IosWidgetTypes.SCREEN_TIME -> Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)
            .takeIf { io.github.janhurn9400.liquidy.data.ScreenTime.today(context) == null } ?: Intent("android.settings.DIGITAL_WELLBEING_SETTINGS")
        // the app that is playing, else any music app
        IosWidgetTypes.MUSIC -> io.github.janhurn9400.liquidy.data.SystemControls.media.value?.controller?.packageName
            ?.let { context.packageManager.getLaunchIntentForPackage(it) }
            ?: Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
        IosWidgetTypes.PHOTOS -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)
        IosWidgetTypes.STOCKS -> Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://finance.yahoo.com/"))
        IosWidgetTypes.NEWS -> Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://news.google.com/"))
        // without the permission the widget asks for it: straight to the app's permission page
        IosWidgetTypes.CONTACTS -> if (io.github.janhurn9400.liquidy.data.FavoriteContacts.allowed(context))
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CONTACTS)
            else Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null))
        else -> return
    }
    val locks = io.github.janhurn9400.liquidy.data.AppLocks
    val target = context.packageManager.resolveActivity(intent, 0)?.activityInfo
    if (target != null && locks.of(context, target.packageName, android.os.Process.myUserHandle()) != io.github.janhurn9400.liquidy.data.AppLocks.State.Open) {
        locks.unlock(context, target.loadLabel(context.packageManager).toString()) { runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
        return
    }
    // with the Animation Module: the app grows out of the widget (same card as for the icon, starting with widget corners)
    val opts = from?.let { io.github.janhurn9400.liquidy.data.AppLaunchTransition.optionsFor(it,
        io.github.janhurn9400.liquidy.design.DesignTokens.widgetCorner.value * io.github.janhurn9400.liquidy.design.UiScale.density(context), widgetKey) }
    widgetKey?.let { k ->
        context.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName?.let { io.github.janhurn9400.liquidy.data.AppLaunchTransition.widgetOrigins[it] = k }
    }
    val ok = runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), opts?.toBundle()) }.isSuccess
    // nothing opened: show the widget again (the open animation had hidden it and waited for a window that never came)
    if (!ok) { io.github.janhurn9400.liquidy.data.AppLaunchTransition.launchingKey.value = null; widgetKey?.let { k -> io.github.janhurn9400.liquidy.data.AppLaunchTransition.widgetOrigins.values.remove(k) } }
}

/**
 * True while a widget is drawn in the Tinted icon style: widgets then paint their own background black, and [IosWidget]
 * maps the result by brightness from the tint plate (black) to the glyph colour (light content) — like iOS 27, where
 * widgets get the same opaque plate as the icons with light content (T-TINT, measured 10-16).
 */
internal val LocalWidgetTinted = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Background of an own widget: [normal], or black in the Tinted style (becomes the tint plate). */
@Composable
internal fun widgetBackground(normal: Color): Color = if (LocalWidgetTinted.current) Color.Transparent else normal

@Composable
fun IosWidget(type: String, cols: Int, rows: Int = 2, modifier: Modifier = Modifier, config: String? = null) {
    // the glass edge lies over every look; the caller clips to the widget's shape
    Box(modifier.widgetGlass()) { StyledIosWidget(type, cols, rows, Modifier.fillMaxSize(), config) }
}

@Composable
private fun StyledIosWidget(type: String, cols: Int, rows: Int, modifier: Modifier, config: String?) {
    val ia = io.github.janhurn9400.liquidy.design.IconAppearance
    // photos keep their real colours (a tint would falsify them); everything else gets the plate like the icons
    val look = if (type == IosWidgetTypes.PHOTOS) WidgetLook.Original else WidgetLook.current()
    when (look) {
        WidgetLook.Original -> { IosWidgetContent(type, cols, rows, modifier, config); return }
        WidgetLook.Dark -> {
            // most of our widgets are dark already; the shader only turns the ones with a light plate
            val sizeState = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
            val size = sizeState.value
            val dim = if (size.width == 0) null else androidx.compose.runtime.remember(size) {
                widgetStyleEffect(look, floatArrayOf(0f, 0f, size.width.toFloat(), size.height.toFloat()), Color.White)
            }
            IosWidgetContent(type, cols, rows, modifier.onSizeChanged { sizeState.value = it }.graphicsLayer { renderEffect = dim }, config)
            return
        }
        WidgetLook.Clear, WidgetLook.TintedDark -> {
            // glass plate untouched, only the content on it is greyed (Clear) or mapped into the tint (Tinted Dark)
            val content = androidx.compose.runtime.remember(look, ia.hue, ia.saturation) { widgetContentEffect(look) }
            androidx.compose.runtime.CompositionLocalProvider(LocalWidgetTinted provides true) {
                Box(modifier) {
                    WidgetGlassPlate(look, Modifier.fillMaxSize())
                    IosWidgetContent(type, cols, rows, Modifier.fillMaxSize().graphicsLayer { renderEffect = content }, config)
                }
            }
            return
        }
        WidgetLook.TintedLight -> Unit
    }
    val plate = ia.tintPlate(); val glyph = ia.tintGlyph()
    val effect = androidx.compose.runtime.remember(plate, glyph) { tintEffect(plate, glyph) }
    // Tinted widgets are translucent like on iOS (the user's video 10-18: the wallpaper stripes show through the plate):
    // their own background is replaced by dark glass over the wallpaper, and the whole result is mapped into the tint
    androidx.compose.runtime.CompositionLocalProvider(LocalWidgetTinted provides true) {
        Box(modifier.graphicsLayer { renderEffect = effect }) {
            if (io.github.janhurn9400.liquidy.glass.LocalGlassBackdrop.current != null) io.github.janhurn9400.liquidy.glass.LiquidGlass(
                shape = io.github.janhurn9400.liquidy.glass.glassRect(io.github.janhurn9400.liquidy.design.DesignTokens.widgetCorner.dp),
                modifier = Modifier.fillMaxSize(), blur = WIDGET_GLASS_BLUR.dp, blackTint = TINTED_GLASS_DARK, whiteTint = 0f, refraction = false, onWallpaper = true,
            ) else Box(Modifier.fillMaxSize().background(Color.Black))
            IosWidgetContent(type, cols, rows, Modifier.fillMaxSize(), config)
        }
    }
}

/** Brightness → plate…glyph (black = plate, light content = glyph colour), see [IconAppearance.duotone]. */
private fun tintEffect(plate: Color, glyph: Color): androidx.compose.ui.graphics.RenderEffect {
    val m = android.graphics.ColorMatrix(io.github.janhurn9400.liquidy.design.IconAppearance.duotone(plate, glyph,
        io.github.janhurn9400.liquidy.design.DesignTokens.TINT_WIDGET_GAIN))
    return android.graphics.RenderEffect.createColorFilterEffect(android.graphics.ColorMatrixColorFilter(m)).asComposeRenderEffect()
}

@Composable
private fun IosWidgetContent(type: String, cols: Int, rows: Int, modifier: Modifier, config: String?) {
    // a widget is a fixed frame: a larger system font would push its lower rows out (seen with the weather's hour row)
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides
        androidx.compose.ui.unit.Density(density.density, minOf(density.fontScale, 1f))) { IosWidgetBody(type, cols, rows, modifier, config) }
}

@Composable
private fun IosWidgetBody(type: String, cols: Int, rows: Int, modifier: Modifier, config: String?) {
    when (type) {
        IosWidgetTypes.WEATHER -> WeatherWidget(cols, rows, modifier, io.github.janhurn9400.liquidy.data.WeatherRepository.Place.decode(config))
        IosWidgetTypes.PHOTOS -> PhotoWidget(modifier, config)
        IosWidgetTypes.REMINDERS -> RemindersWidget(cols, rows, modifier)
        IosWidgetTypes.CLOCK -> ClockWidget(modifier, io.github.janhurn9400.liquidy.data.WorldClock.City.decode(config))
        IosWidgetTypes.CALENDAR -> if (rows >= 4) CalendarList(rows, modifier, config) else CalendarWidget(cols, modifier, config)
        IosWidgetTypes.BATTERY -> BatteryWidget(modifier)
        IosWidgetTypes.SCREEN_TIME -> ScreenTimeWidget(cols, modifier)
        IosWidgetTypes.MUSIC -> MusicWidget(cols, modifier)
        IosWidgetTypes.SHORTCUTS -> ShortcutsWidget(cols, rows, modifier)
        IosWidgetTypes.NOTES -> NotesWidget(cols, rows, modifier)
        IosWidgetTypes.STOCKS -> StocksWidget(cols, rows, modifier, config)
        IosWidgetTypes.NEWS -> NewsWidget(cols, rows, modifier)
        IosWidgetTypes.CONTACTS -> ContactsWidget(cols, rows, modifier)
        else -> Box(modifier.background(Color(0xFF1C1C1E)))
    }
}

// ── Clock (analogue, "Clock · City" in the picker, recording7 8.4 s; night look [MEASURED] user iPhone 10-18) ───────
// Night: grey plate with a slight gradient (58 → 42), slightly lighter dial (57), white numbers 1–12 and hour ticks, grey
// minute ticks, grey city abbreviation above and the hour offset ("-9") below the centre, white hands with a thin neck,
// orange second hand, white ring with an orange dot in the centre. Day: the same layout, white dial, black ink.
@Composable
private fun ClockWidget(modifier: Modifier, city: io.github.janhurn9400.liquidy.data.WorldClock.City? = null) {
    val zone = city?.zoneId ?: java.time.ZoneId.systemDefault()
    var now by remember(zone) { mutableStateOf(LocalTime.now(zone)) }
    LaunchedWhileStarted(zone) { while (true) { now = LocalTime.now(zone); delay(1000L - System.currentTimeMillis() % 1000) } }
    val night = city != null && (now.hour < CLOCK_DAY_FROM || now.hour >= CLOCK_NIGHT_FROM)
    val tinted = LocalWidgetTinted.current
    val dark = night || tinted
    val face = if (night) CLOCK_NIGHT_DIAL else Color.White
    val ink = if (dark) Color.White else Color.Black
    val minorTick = if (dark) CLOCK_NIGHT_MINOR else CLOCK_DAY_MINOR
    val soft = if (dark) CLOCK_NIGHT_LABEL else CLOCK_DAY_LABEL
    val label = city?.name?.filter { it.isLetter() }?.take(3)?.uppercase()
    val offset = city?.zoneId?.let { z ->
        val t = java.time.Instant.now()
        val min = (z.rules.getOffset(t).totalSeconds - java.time.ZoneId.systemDefault().rules.getOffset(t).totalSeconds) / 60
        if (min == 0) null else (if (min > 0) "+" else "-") + kotlin.math.abs(min / 60) + (if (min % 60 != 0) ":%02d".format(kotlin.math.abs(min % 60)) else "")
    }
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val plate = if (tinted) Modifier
        else if (night) Modifier.background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(CLOCK_NIGHT_PLATE_TOP, CLOCK_NIGHT_PLATE_BOTTOM)))
        else Modifier.background(Color(0xFF1C1C1E))
    Box(modifier.then(plate), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension * CLOCK_DIAL_SHARE
            val c = center
            if (!tinted) drawCircle(face, r, c) // tinted: the dial is part of the plate, ticks/hands light (iOS 27)
            fun text(t: String, size: Float, color: Color, at: Offset, weight: androidx.compose.ui.text.font.FontWeight) {
                val m = measurer.measure(t, androidx.compose.ui.text.TextStyle(fontFamily = io.github.janhurn9400.liquidy.ui.Inter,
                    fontWeight = weight, fontSize = (size / density / fontScale).sp, color = color))
                drawText(m, topLeft = Offset(at.x - m.size.width / 2f, at.y - m.size.height / 2f))
            }
            for (i in 0 until 60) {
                val a = Math.toRadians(i * 6.0)
                val long = i % 5 == 0
                val o = r * 0.945f; val inner = r * 0.88f // hour and minute ticks equally long, minute ticks grey [MEASURED]
                drawLine(if (long) ink else minorTick,
                    Offset(c.x + (sin(a) * inner).toFloat(), c.y - (cos(a) * inner).toFloat()),
                    Offset(c.x + (sin(a) * o).toFloat(), c.y - (cos(a) * o).toFloat()),
                    r * 0.017f, StrokeCap.Round)
            }
            for (h in 1..12) {
                val a = Math.toRadians(h * 30.0)
                // [MEASURED] cap height 0.16 r → font 0.22 r, bold, centres on 0.72 r
                text(h.toString(), r * 0.22f, ink, Offset(c.x + (sin(a) * r * 0.72f).toFloat(), c.y - (cos(a) * r * 0.72f).toFloat()),
                    androidx.compose.ui.text.font.FontWeight.Bold)
            }
            if (label != null) text(label, r * 0.2f, soft, Offset(c.x, c.y - r * 0.34f), androidx.compose.ui.text.font.FontWeight.SemiBold)
            if (offset != null) text(offset, r * 0.18f, soft, Offset(c.x, c.y + r * 0.38f), androidx.compose.ui.text.font.FontWeight.SemiBold)
            // hour/minute hand: thin neck from the centre, then the wide rounded body (iOS)
            fun hand(deg: Float, len: Float) = rotate(deg, c) {
                drawLine(ink, c, Offset(c.x, c.y - r * 0.17f), r * 0.025f)
                drawLine(ink, Offset(c.x, c.y - r * 0.17f), Offset(c.x, c.y - r * len), r * 0.075f, StrokeCap.Round)
            }
            hand(((now.hour % 12) + now.minute / 60f) * 30f, 0.52f)
            hand((now.minute + now.second / 60f) * 6f, 0.93f)
            drawCircle(ink, r * 0.07f, c)
            rotate(now.second * 6f, c) { drawLine(CLOCK_SECOND, Offset(c.x, c.y + r * 0.17f), Offset(c.x, c.y - r * 0.98f), r * 0.012f) }
            drawCircle(CLOCK_SECOND, r * 0.045f, c)
            drawCircle(if (dark) CLOCK_NIGHT_DIAL else Color.White, r * 0.015f, c)
        }
    }
}

// ── Calendar (black, red weekday, large number, next events with colour bars — recording6 0.2 s) ─────────
data class CalEvent(val title: String, val time: String, val color: Int, val date: LocalDate = LocalDate.now())

@Composable
private fun CalendarWidget(cols: Int, modifier: Modifier, config: String? = null) {
    val context = LocalContext.current
    val today = LocalDate.now()
    val events by produceState(emptyList<CalEvent>(), today, config) { value = loadEvents(context, config) }
    val locale = Locale.getDefault()
    Row(modifier.background(widgetBackground(Color.Black)).padding(WIDGET_PAD.dp)) {
        Column(Modifier.then(if (cols >= 4) Modifier.width(MEDIUM_DATE_W.dp) else Modifier.fillMaxWidth())) {
            BasicText(today.dayOfWeek.getDisplayName(JTextStyle.FULL, locale).uppercase(locale),
                style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = RED))
            BasicText(today.dayOfMonth.toString(),
                style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 32.sp, lineHeight = 34.sp, color = Color.White))
            if (cols < 4) {
                Spacer(Modifier.height(6.dp))
                EventList(events, max = 2)
            }
        }
        if (cols >= 4) EventList(events, max = 3, Modifier.fillMaxHeight())
    }
}

/**
 * Large and extra large: today's date on top, below it the coming events grouped by day (iOS "Up Next" / "List"), as many as
 * fit [ESTIMATED: structure sourced, spacing not measured yet].
 */
@Composable
private fun CalendarList(rows: Int, modifier: Modifier, config: String?) {
    val context = LocalContext.current
    val today = LocalDate.now()
    val xl = rows >= 6
    val events by produceState(emptyList<CalEvent>(), today, config, xl) {
        value = loadEvents(context, config, days = if (xl) LIST_DAYS_XL else LIST_DAYS_LARGE, max = if (xl) LIST_MAX_XL else LIST_MAX_LARGE)
    }
    val locale = Locale.getDefault()
    val heading = remember(locale) { java.time.format.DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEEdMMM"), locale) }
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.background(widgetBackground(Color.Black)).padding(WIDGET_PAD.dp)) {
        // only whole rows: count what fits below the date
        var room = maxHeight.value - LIST_DATE_H
        val shown = ArrayList<Pair<LocalDate, List<CalEvent>>>()
        for ((date, list) in events.groupBy { it.date }.toSortedMap()) {
            if (date != today) room -= LIST_HEADING_H
            val n = (room / LIST_ROW_H).toInt().coerceIn(0, list.size)
            if (n == 0) break
            shown += date to list.take(n)
            room -= n * LIST_ROW_H
            if (n < list.size) break
        }
        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.height(LIST_DATE_H.dp)) {
                BasicText(today.dayOfWeek.getDisplayName(JTextStyle.FULL, locale).uppercase(locale),
                    style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = RED))
                BasicText(today.dayOfMonth.toString(),
                    style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 32.sp, lineHeight = 34.sp, color = Color.White))
            }
            if (shown.firstOrNull()?.first != today) Box(Modifier.height(LIST_ROW_H.dp)) { EventList(emptyList(), max = 0) } // "No more events today"
            shown.forEach { (date, list) ->
                if (date != today) Box(Modifier.height(LIST_HEADING_H.dp), contentAlignment = Alignment.CenterStart) {
                    BasicText(date.format(heading).uppercase(locale), maxLines = 1,
                        style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = Color(0x99FFFFFF)))
                }
                list.forEach { e -> Box(Modifier.height(LIST_ROW_H.dp)) { EventList(listOf(e), max = 1) } }
            }
        }
    }
}

@Composable
private fun EventList(events: List<CalEvent>, max: Int, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (events.isEmpty()) {
            BasicText(androidx.compose.ui.res.stringResource(io.github.janhurn9400.liquidy.R.string.no_events),
                style = TextStyle(fontFamily = Inter, fontSize = 12.sp, color = Color(0x99FFFFFF)))
        }
        events.take(max).forEach { e ->
            Row(Modifier.fillMaxWidth().background(Color(e.color).copy(alpha = 0.22f), androidx.compose.foundation.shape.RoundedCornerShape(4.dp))) {
                Box(Modifier.width(3.dp).height(30.dp).background(Color(e.color)))
                Column(Modifier.padding(horizontal = 5.dp, vertical = 2.dp)) {
                    BasicText(e.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = Color(e.color).lighten()))
                    BasicText(e.time, maxLines = 1, style = TextStyle(fontFamily = Inter, fontSize = 10.sp, color = Color(e.color).lighten().copy(alpha = 0.8f)))
                }
            }
        }
    }
}

private fun Color.lighten() = Color(red + (1 - red) * 0.35f, green + (1 - green) * 0.35f, blue + (1 - blue) * 0.35f, alpha)

/** The device's calendars (id, name, colour) for the widget setting "Calendars". */
internal fun deviceCalendars(context: Context): List<Triple<Long, String, Int>> {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return emptyList()
    val out = ArrayList<Triple<Long, String, Int>>()
    runCatching {
        context.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, arrayOf(CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, CalendarContract.Calendars.CALENDAR_COLOR), null, null, null)?.use { c ->
            while (c.moveToNext()) out += Triple(c.getLong(0), c.getString(1) ?: "", c.getInt(2) or (0xFF shl 24))
        }
    }
    return out
}

/**
 * The next [max] events within [days] days, today + tomorrow by default (only with calendar permission; without it the list
 * stays empty). [config] = selected calendar ids, comma-separated; null = all.
 */
suspend fun loadEvents(context: Context, config: String? = null, days: Int = 2, max: Int = 4): List<CalEvent> = withContext(Dispatchers.IO) {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return@withContext emptyList()
    val now = System.currentTimeMillis()
    val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
        .let { ContentUrisCompat.appendRange(it, now, now + days * 24 * 3600_000L) }.build()
    val proj = arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
        CalendarContract.Instances.DISPLAY_COLOR, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.CALENDAR_ID)
    val only = config?.split(',')?.mapNotNull { it.toLongOrNull() }?.toSet()
    val fmt = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
    val out = mutableListOf<CalEvent>()
    runCatching {
        context.contentResolver.query(uri, proj, null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
            while (c.moveToNext() && out.size < max) {
                val end = c.getLong(2)
                if (end < now) continue
                if (only != null && c.getLong(5) !in only) continue
                val time = if (c.getInt(4) == 1) "" else fmt.format(java.util.Date(c.getLong(1))) + " – " + fmt.format(java.util.Date(end))
                // all-day events are stored as midnight UTC; one that has already begun counts for today
                val zone = if (c.getInt(4) == 1) java.time.ZoneOffset.UTC else java.time.ZoneId.systemDefault()
                val date = java.time.Instant.ofEpochMilli(c.getLong(1)).atZone(zone).toLocalDate()
                out += CalEvent(c.getString(0) ?: "", time, c.getInt(3) or (0xFF shl 24), maxOf(date, LocalDate.now()))
            }
        }
    }
    out
}

private object ContentUrisCompat {
    fun appendRange(b: android.net.Uri.Builder, start: Long, end: Long): android.net.Uri.Builder {
        android.content.ContentUris.appendId(b, start); android.content.ContentUris.appendId(b, end); return b
    }
}

// ── Batteries (ring + percent, iOS "Batteries") ────────────────────────────────────────────────
@Composable
private fun BatteryWidget(modifier: Modifier) {
    val context = LocalContext.current
    var level by remember { mutableStateOf(batteryLevel(context)) }
    LaunchedWhileStarted { while (true) { level = batteryLevel(context); delay(60_000) } }
    Box(modifier, contentAlignment = Alignment.Center) {
        // Tinted glass like iOS "Batteries" (recording8 12.5 s: inside ≈ 35 % of the background brightness, colour stays)
        if (LocalWidgetTinted.current) Unit // tinted: the glass behind comes from IosWidget
        else if (io.github.janhurn9400.liquidy.glass.LocalGlassBackdrop.current != null) io.github.janhurn9400.liquidy.glass.LiquidGlass(
            shape = io.github.janhurn9400.liquidy.glass.glassRect(io.github.janhurn9400.liquidy.design.DesignTokens.widgetCorner.dp),
            modifier = Modifier.fillMaxSize(), blur = WIDGET_GLASS_BLUR.dp, blackTint = WIDGET_GLASS_DARK, whiteTint = 0f, onWallpaper = true,
        ) else Box(Modifier.fillMaxSize().background(Color(0xFF1C1C1E)))
        Canvas(Modifier.fillMaxSize().padding(BATTERY_PAD.dp)) {
            val sw = size.minDimension * 0.09f
            val r = size.minDimension / 2 - sw / 2
            drawCircle(Color(0xFF3A3A3C), r, style = Stroke(sw))
            val color = if (level <= 20) Color(0xFFFF3B30) else Color(0xFF34C759)
            drawArc(color, -90f, 360f * level / 100f, false, Offset(center.x - r, center.y - r),
                androidx.compose.ui.geometry.Size(2 * r, 2 * r), style = Stroke(sw, cap = StrokeCap.Round))
        }
        BasicText("$level %", style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, color = Color.White))
    }
}

/** Today's time in apps; the wide one names the three most used. Without "Usage access" it says so (tap opens it). */
@Composable
private fun ScreenTimeWidget(cols: Int, modifier: Modifier) {
    val context = LocalContext.current
    var day by remember { mutableStateOf<io.github.janhurn9400.liquidy.data.ScreenTime.Day?>(null) }
    LaunchedWhileStarted {
        while (true) { day = withContext(Dispatchers.Default) { io.github.janhurn9400.liquidy.data.ScreenTime.today(context) }; delay(60_000) }
    }
    val tinted = LocalWidgetTinted.current
    val ink = if (tinted) Color.White else Color.Black
    Row(modifier.background(widgetBackground(Color.White)).padding(WIDGET_PAD.dp)) {
        Column(Modifier.weight(1f)) {
            BasicText(stringResource(R.string.widget_screen_time), style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp, color = ink.copy(alpha = 0.55f)), maxLines = 1)
            BasicText(day?.let { io.github.janhurn9400.liquidy.data.ScreenTime.text(it.total) } ?: stringResource(R.string.widget_screen_time_access),
                style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = if (day == null) 14.sp else 30.sp, color = ink))
        }
        if (cols >= 4) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            day?.top?.forEach { (name, ms) ->
                Row {
                    BasicText(name, Modifier.weight(1f), style = TextStyle(fontFamily = Inter, fontSize = 14.sp, color = ink), maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    BasicText(io.github.janhurn9400.liquidy.data.ScreenTime.text(ms),
                        style = TextStyle(fontFamily = Inter, fontSize = 14.sp, color = ink.copy(alpha = 0.55f)))
                }
            }
        }
    }
}

private fun batteryLevel(context: Context): Int {
    val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return 0
    val l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0); val s = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
    return (l * 100 / s.coerceAtLeast(1))
}

private val RED = Color(0xFFFF3B30)
private const val WIDGET_PAD = 16f   // [ESTIMATED] padding of iOS widgets
private const val MEDIUM_DATE_W = 110f
// Calendar list (large / extra large) [ESTIMATED]
private const val LIST_DATE_H = 60f     // weekday + day number
private const val LIST_HEADING_H = 26f  // day heading above its events
private const val LIST_ROW_H = 36f      // event 32 pt + gap
private const val LIST_DAYS_LARGE = 7
private const val LIST_DAYS_XL = 14
private const val LIST_MAX_LARGE = 8
private const val LIST_MAX_XL = 16
private const val CLOCK_DIAL_SHARE = 0.434f // dial radius ÷ widget edge [MEASURED 10-18: 182 / 420 px, side by side]
private val CLOCK_NIGHT_PLATE_TOP = Color(0xFF3A3A3C)    // [MEASURED] plate 58 at the top …
private val CLOCK_NIGHT_PLATE_BOTTOM = Color(0xFF2A2A2C) // … 42 at the bottom
private val CLOCK_NIGHT_DIAL = Color(0xFF39393B)         // [MEASURED] 57
private val CLOCK_NIGHT_MINOR = Color(0xFF8A8A8E)        // grey minute ticks
private val CLOCK_NIGHT_LABEL = Color(0xFFB4B4B8)        // [MEASURED] city/offset ≈ 180
private val CLOCK_DAY_MINOR = Color(0xFF9A9A9A)
private val CLOCK_DAY_LABEL = Color(0xFF8E8E93)
private val CLOCK_SECOND = Color(0xFFFF9F0A)
private const val CLOCK_DAY_FROM = 6     // iOS: light dial from 6 h …
private const val CLOCK_NIGHT_FROM = 18  // … dark from 18 h (local time of the city) [ESTIMATED]
private const val BATTERY_PAD = 30f
private const val WIDGET_GLASS_BLUR = 24f
private const val TINTED_GLASS_DARK = 0.55f // tinted widgets: glass over the wallpaper, darkened so text stays legible [ESTIMATED]
private const val WIDGET_GLASS_DARK = 0.22f // Duo [reference 10_today/01_home]: translucent glass, not opaque
