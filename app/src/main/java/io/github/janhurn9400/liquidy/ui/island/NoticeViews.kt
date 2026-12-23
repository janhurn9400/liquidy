package io.github.janhurn9400.liquidy.ui.island

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.R
import io.github.janhurn9400.liquidy.data.SystemNotices.Kind
import io.github.janhurn9400.liquidy.data.SystemNotices.Notice
import io.github.janhurn9400.liquidy.ui.Inter

/** The two halves of a system message in the island: a sign or word left of the camera, its state right of it. */

private fun tintOf(k: Kind) = when (k) {
    Kind.Charging -> Color(0xFF30D158)
    Kind.LowBattery, Kind.Silent -> Color(0xFFFF453A)
    Kind.FocusOn -> Color(0xFF7D7AFF)
    else -> Color.White
}

@Composable
internal fun NoticeLeading(n: Notice) {
    val tint = tintOf(n.kind)
    when (n.kind) {
        Kind.Charging -> Word(stringResource(R.string.island_charging), Color.White)
        Kind.LowBattery -> Word(stringResource(R.string.island_low_battery), tint)
        Kind.Silent -> Sign(BELL, tint, struck = true)
        Kind.Ring -> Sign(BELL, tint)
        Kind.FocusOn, Kind.FocusOff -> Sign(MOON, tint)
        Kind.Headphones -> Sign(HEADPHONES, tint)
        Kind.TorchOn, Kind.TorchOff -> Sign(TORCH, tint)
    }
}

@Composable
internal fun NoticeTrailing(n: Notice) {
    val tint = tintOf(n.kind)
    val percent = n.percent
    if (percent != null) {
        androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Word("$percent%", tint)
            androidx.compose.foundation.layout.Spacer(Modifier.size(5.dp))
            Battery(percent / 100f, tint)
        }
        return
    }
    Word(stringResource(when (n.kind) {
        Kind.Silent -> R.string.island_silent
        Kind.Ring -> R.string.island_ring
        Kind.Headphones -> R.string.island_connected
        Kind.FocusOn, Kind.TorchOn -> R.string.island_on
        else -> R.string.island_off
    }), tint)
}

@Composable
private fun Word(t: String, c: Color) = BasicText(t, style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = c),
    maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 13.sp))

@Composable
private fun Sign(p: androidx.compose.ui.graphics.Path, ink: Color, struck: Boolean = false) = Canvas(Modifier.size(20.dp)) {
    val s = size.minDimension / 24f
    scale(s, s, pivot = Offset.Zero) {
        drawPath(p, ink)
        if (struck) {
            drawLine(Color.Black, Offset(3.6f, 1.8f), Offset(22.2f, 20.4f), 3.2f, StrokeCap.Round)
            drawLine(ink, Offset(3f, 3f), Offset(21f, 21f), 1.8f, StrokeCap.Round)
        }
    }
}

@Composable
private fun Battery(level: Float, ink: Color) = Canvas(Modifier.size(24.dp, 12.dp)) {
    val nub = size.width * 0.08f
    val body = Size(size.width - nub - 1.dp.toPx(), size.height)
    drawRoundRect(Color.White.copy(alpha = 0.4f), size = body, cornerRadius = CornerRadius(size.height * 0.3f), style = Stroke(1.dp.toPx()))
    drawRoundRect(Color.White.copy(alpha = 0.4f), Offset(size.width - nub, size.height * 0.32f), Size(nub, size.height * 0.36f), CornerRadius(nub / 2))
    val pad = 2.dp.toPx()
    drawRoundRect(ink, Offset(pad, pad), Size((body.width - 2 * pad) * level.coerceIn(0.05f, 1f), body.height - 2 * pad), CornerRadius(size.height * 0.18f))
}

private fun p(d: String) = PathParser().parsePathString(d).toPath()
// bell, moon, headphones and flashlight (Material icons, Apache 2.0)
private val BELL = p("M12,22c1.1,0 2,-0.9 2,-2h-4c0,1.1 0.9,2 2,2zM18,16v-5c0,-3.07 -1.63,-5.64 -4.5,-6.32V4c0,-0.83 -0.67,-1.5 -1.5,-1.5s-1.5,0.67 -1.5,1.5v0.68C7.64,5.36 6,7.92 6,11v5l-2,2v1h16v-1l-2,-2z")
private val MOON = p("M12,3a9,9 0,1 0,9 9c0,-0.46 -0.04,-0.92 -0.1,-1.36a5.389,5.389 0,0 1,-4.4 2.26,5.403 5.403,0 0,1 -3.14,-9.8c-0.44,-0.06 -0.9,-0.1 -1.36,-0.1z")
private val HEADPHONES = p("M12,1c-4.97,0 -9,4.03 -9,9v7c0,1.66 1.34,3 3,3h3v-8H5v-2c0,-3.87 3.13,-7 7,-7s7,3.13 7,7v2h-4v8h3c1.66,0 3,-1.34 3,-3v-7c0,-4.97 -4.03,-9 -9,-9z")
private val TORCH = p("M6,2h12v3H6zM6,6v2l2,3v11h8V11l2,-3V6H6zM12,15.5c-0.83,0 -1.5,-0.67 -1.5,-1.5s0.67,-1.5 1.5,-1.5 1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5z")
