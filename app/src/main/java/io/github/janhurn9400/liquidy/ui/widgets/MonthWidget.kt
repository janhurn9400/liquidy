package io.github.janhurn9400.liquidy.ui.widgets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.data.LaunchedWhileStarted
import io.github.janhurn9400.liquidy.ui.Inter
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle as JTextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/** The weeks of [month] as rows of seven, null where the day belongs to a neighbouring month. */
internal fun monthWeeks(month: YearMonth, locale: Locale): List<List<LocalDate?>> {
    val first = WeekFields.of(locale).firstDayOfWeek
    val lead = (month.atDay(1).dayOfWeek.value - first.value + 7) % 7
    val days = List<LocalDate?>(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    return days.chunked(7).map { week -> week + List<LocalDate?>(7 - week.size) { null } }
}

/**
 * Calendar as a month: name and year in red, arrows to leaf through (where the widget is wide enough), this week on a
 * band and today in a red circle [from the original's video; sizes ESTIMATED].
 */
@Composable
internal fun MonthWidget(cols: Int, rows: Int, modifier: Modifier) {
    val locale = Locale.getDefault()
    var today by remember { mutableStateOf(LocalDate.now()) }
    LaunchedWhileStarted(Unit) { while (true) { today = LocalDate.now(); delay(60_000L) } }
    var offset by remember(today) { mutableIntStateOf(0) }
    val month = YearMonth.from(today).plusMonths(offset.toLong())
    val large = rows >= 4
    val size = if (large) 15f else 10f
    fun style(color: Color, sp: Float = size, weight: FontWeight = FontWeight.Medium) =
        TextStyle(fontFamily = Inter, fontWeight = weight, fontSize = sp.sp, color = color, textAlign = TextAlign.Center)
    Column(modifier.background(widgetBackground(Color.Black)).padding(if (large) 16.dp else 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // medium and large have room to leaf through; the title then leads back to this month
            val name = month.month.getDisplayName(if (cols >= 4) JTextStyle.FULL_STANDALONE else JTextStyle.SHORT_STANDALONE, locale)
            BasicText("$name ${month.year}".uppercase(locale), Modifier.weight(1f).then(if (offset != 0) Modifier.widgetTap { offset = 0 } else Modifier),
                style = style(MONTH_RED, size + 1, FontWeight.SemiBold).copy(textAlign = TextAlign.Start), maxLines = 1)
            if (cols >= 4) { Arrow(false) { offset-- }; Arrow(true) { offset++ } }
        }
        val weeks = monthWeeks(month, locale)
        Row(Modifier.fillMaxWidth()) {
            val first = WeekFields.of(locale).firstDayOfWeek
            for (i in 0L until 7) BasicText(first.plus(i).getDisplayName(JTextStyle.NARROW_STANDALONE, locale),
                Modifier.weight(1f), style = style(Color.White.copy(alpha = 0.5f), size - 1))
        }
        weeks.forEach { week ->
            val current = today in week
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Row(Modifier.fillMaxWidth().background(if (current) Color.White.copy(alpha = 0.14f) else Color.Transparent, RoundedCornerShape(50)),
                    verticalAlignment = Alignment.CenterVertically) {
                    week.forEach { day ->
                        Box(Modifier.weight(1f).height((size + if (large) 14 else 6).dp), contentAlignment = Alignment.Center) {
                            if (day == today) Box(Modifier.size((size + if (large) 10 else 6).dp).background(MONTH_RED, CircleShape))
                            if (day != null) BasicText("${day.dayOfMonth}",
                                style = style(Color.White, weight = if (day == today) FontWeight.Bold else FontWeight.Medium), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Arrow(forward: Boolean, onClick: () -> Unit) {
    Canvas(Modifier.size(30.dp, 18.dp).widgetTap(onClick)) {
        val h = size.height * 0.3f; val w = h * 0.6f * if (forward) 1f else -1f
        val c = center; val stroke = 2.dp.toPx()
        drawLine(MONTH_RED, Offset(c.x - w, c.y - h), Offset(c.x + w, c.y), stroke, StrokeCap.Round)
        drawLine(MONTH_RED, Offset(c.x + w, c.y), Offset(c.x - w, c.y + h), stroke, StrokeCap.Round)
    }
}

private val MONTH_RED = Color(0xFFFF453A)
