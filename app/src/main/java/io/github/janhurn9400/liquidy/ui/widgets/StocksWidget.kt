package io.github.janhurn9400.liquidy.ui.widgets

import io.github.janhurn9400.liquidy.data.LaunchedWhileStarted
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.R
import io.github.janhurn9400.liquidy.data.StocksRepository
import io.github.janhurn9400.liquidy.data.StocksRepository.Quote
import io.github.janhurn9400.liquidy.design.StocksWidgetLayout as L
import io.github.janhurn9400.liquidy.ui.Inter
import kotlinx.coroutines.delay
import java.text.NumberFormat

private fun number(v: Double) = NumberFormat.getNumberInstance().apply { minimumFractionDigits = 2; maximumFractionDigits = 2 }.format(v)
private fun signed(v: Double) = (if (v >= 0) "+" else "−") + number(kotlin.math.abs(v))
private fun colour(q: Quote) = if (q.change >= 0) L.up else L.down
private fun quoteUrl(symbol: String) = "https://finance.yahoo.com/quote/" + android.net.Uri.encode(symbol)

private fun style(size: Float, colour: Color = Color.White, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Inter, fontSize = size.sp, color = colour, fontWeight = weight)

/** Small: the first symbol with its day. Wide: three symbols, large: six. */
@Composable
internal fun StocksWidget(cols: Int, rows: Int, modifier: Modifier, config: String?) {
    val context = LocalContext.current
    val symbols = StocksRepository.symbols(config).take(if (cols < 4) 1 else if (rows >= 4) L.listLarge else L.listWide)
    LaunchedWhileStarted(symbols) { while (true) { StocksRepository.refresh(context, symbols); delay(L.checkMs) } }
    val quotes = symbols.mapNotNull { StocksRepository.quotes[it] }
    StocksContent(quotes, cols, rows, modifier)
}

@Composable
internal fun StocksContent(quotes: List<Quote>, cols: Int, rows: Int, modifier: Modifier) {
    val context = LocalContext.current
    Box(modifier.background(widgetBackground(L.background)).padding(L.pad.dp)) {
        if (quotes.isEmpty()) {
            BasicText(stringResource(R.string.widget_stocks_waiting), Modifier.align(Alignment.Center),
                style = style(L.body, L.grey).copy(textAlign = TextAlign.Center))
        } else if (cols < 4) {
            val q = quotes.first()
            Column(Modifier.fillMaxSize().widgetTap { openLink(context, quoteUrl(q.symbol)) }) {
                BasicText(q.shown, style = style(L.symbol, weight = FontWeight.Bold), maxLines = 1)
                BasicText(q.name, style = style(L.small, L.grey), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spark(q, Modifier.weight(1f).fillMaxWidth().padding(vertical = L.gap.dp), filled = true)
                BasicText(number(q.price), style = style(L.price, weight = FontWeight.SemiBold), maxLines = 1)
                BasicText("${signed(q.change)} (${signed(q.percent)}%)", style = style(L.small, colour(q), FontWeight.SemiBold), maxLines = 1)
            }
        } else {
            val slots = if (rows >= 4) L.listLarge else L.listWide
            Column(Modifier.fillMaxSize()) {
                quotes.forEach { q ->
                    Row(Modifier.weight(1f).fillMaxWidth().widgetTap { openLink(context, quoteUrl(q.symbol)) }, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1.3f)) {
                            BasicText(q.shown, style = style(L.body, weight = FontWeight.Bold), maxLines = 1)
                            BasicText(q.name, style = style(L.small, L.grey), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spark(q, Modifier.weight(1f).height(L.sparkH.dp).padding(horizontal = L.gap.dp), filled = false)
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            BasicText(number(q.price), style = style(L.body, weight = FontWeight.SemiBold), maxLines = 1)
                            Box(Modifier.clip(RoundedCornerShape(L.pillCorner.dp)).background(colour(q)).padding(horizontal = 4.dp)) {
                                BasicText("${signed(q.percent)}%", style = style(L.small, weight = FontWeight.SemiBold), maxLines = 1)
                            }
                        }
                    }
                }
                repeat(slots - quotes.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** The day's curve, with the previous close as a dashed line. */
@Composable
private fun Spark(q: Quote, modifier: Modifier, filled: Boolean) {
    Canvas(modifier) {
        if (q.points.size < 2) return@Canvas
        val previous = q.previous.toFloat()
        val lo = minOf(q.points.min(), previous); val hi = maxOf(q.points.max(), previous)
        val span = (hi - lo).takeIf { it > 0f } ?: 1f
        fun y(v: Float) = size.height * (1f - (v - lo) / span)
        val line = Path()
        q.points.forEachIndexed { i, v ->
            val x = size.width * i / (q.points.size - 1)
            if (i == 0) line.moveTo(x, y(v)) else line.lineTo(x, y(v))
        }
        if (filled) drawPath(Path().apply { addPath(line); lineTo(size.width, size.height); lineTo(0f, size.height); close() },
            Brush.verticalGradient(listOf(colour(q).copy(alpha = L.fill), Color.Transparent)))
        drawLine(L.grey.copy(alpha = 0.6f), Offset(0f, y(previous)), Offset(size.width, y(previous)), 1.dp.toPx(),
            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())))
        drawPath(line, colour(q), style = Stroke(L.line.dp.toPx(), cap = StrokeCap.Round))
    }
}
