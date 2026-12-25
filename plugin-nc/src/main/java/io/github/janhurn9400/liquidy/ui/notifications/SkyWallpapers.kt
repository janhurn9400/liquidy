package io.github.janhurn9400.liquidy.ui.notifications

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.sin

/**
 * The live lock-screen wallpapers, drawn here (no pictures): Weather shows the sky as it is where you are, Astronomy
 * the Moon's phase, the planets or a starry sky. All looks [ESTIMATED].
 */
internal object SkyWallpapers {
    enum class Sky { Clear, Cloudy, Rain, Snow, Thunder, Fog }

    /** WMO weather code (Open-Meteo) → what to draw. */
    fun skyOf(code: Int): Sky = when (code) {
        0, 1 -> Sky.Clear
        2, 3 -> Sky.Cloudy
        45, 48 -> Sky.Fog
        in 71..77, 85, 86 -> Sky.Snow
        in 95..99 -> Sky.Thunder
        in 51..67, in 80..82 -> Sky.Rain
        else -> Sky.Cloudy
    }

    /** 0 = new moon, 0.5 = full; mean lunation counted from the new moon of 6 January 2000, 18:14 UTC. */
    fun moonPhase(millis: Long): Double {
        val lunations = (millis - 947_182_440_000L) / (29.530588853 * 86_400_000.0)
        return lunations - kotlin.math.floor(lunations)
    }

    /** Where a planet stands seen from above (degrees), from its mean longitude at J2000 and daily motion. */
    fun longitude(planet: Int, millis: Long): Double {
        val days = (millis - 946_728_000_000L) / 86_400_000.0
        val (start, perDay) = ORBITS[planet]
        return ((start + perDay * days) % 360 + 360) % 360
    }

    private val ORBITS = listOf(252.25 to 4.092334, 181.98 to 1.602130, 100.46 to 0.985647, 355.45 to 0.524033,
        34.40 to 0.083085, 49.94 to 0.033444, 313.23 to 0.011728, 304.88 to 0.005981)
    private val PLANETS = listOf(Color(0xFFB7B0A8), Color(0xFFE8C27A), Color(0xFF4A90E2), Color(0xFFD9603B),
        Color(0xFFD8B48A), Color(0xFFE6CF8F), Color(0xFF8FD3DC), Color(0xFF4766D6))

    fun DrawScope.weather(code: Int, day: Boolean) {
        val sky = skyOf(code)
        val dull = sky != Sky.Clear
        drawRect(Brush.verticalGradient(when {
            day && !dull -> listOf(Color(0xFF2E6FC4), Color(0xFF8FC3EE))
            day -> listOf(Color(0xFF52667E), Color(0xFF97A8B8))
            !dull -> listOf(Color(0xFF070B1F), Color(0xFF26345C))
            else -> listOf(Color(0xFF11151F), Color(0xFF343B4A))
        }))
        val w = size.width; val h = size.height
        if (sky == Sky.Clear) {
            if (day) {
                val c = Offset(w * 0.8f, h * 0.12f)
                drawCircle(Brush.radialGradient(listOf(Color(0xCCFFF3C4), Color(0x00FFF3C4)), c, w * 0.6f), w * 0.6f, c)
                drawCircle(Color(0xFFFFF4CF), w * 0.09f, c)
            } else stars(120, h * 0.75f)
            return
        }
        if (sky != Sky.Fog) for ((x, y, r) in listOf(Triple(0.2f, 0.16f, 0.26f), Triple(0.75f, 0.24f, 0.32f), Triple(0.35f, 0.42f, 0.22f), Triple(0.9f, 0.55f, 0.24f)))
            cloud(Offset(w * x, h * y), w * r, Color.White.copy(alpha = if (day) 0.28f else 0.12f))
        val random = java.util.Random(7)
        when (sky) {
            Sky.Rain, Sky.Thunder -> repeat(150) {
                val x = random.nextFloat() * w; val y = h * 0.2f + random.nextFloat() * h * 0.8f
                drawLine(Color.White.copy(alpha = 0.35f), Offset(x, y), Offset(x - w * 0.012f, y + h * 0.028f), w * 0.004f, StrokeCap.Round)
            }
            Sky.Snow -> repeat(170) {
                drawCircle(Color.White.copy(alpha = 0.8f), w * (0.003f + random.nextFloat() * 0.007f), Offset(random.nextFloat() * w, random.nextFloat() * h))
            }
            Sky.Fog -> repeat(7) {
                val y = h * (0.25f + it * 0.11f)
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.3f), Color.Transparent), y, y + h * 0.12f),
                    Offset(0f, y), Size(w, h * 0.12f))
            }
            else -> {}
        }
        if (sky == Sky.Thunder) drawPath(Path().apply {
            moveTo(w * 0.62f, h * 0.27f); lineTo(w * 0.5f, h * 0.45f); lineTo(w * 0.58f, h * 0.45f)
            lineTo(w * 0.48f, h * 0.62f); lineTo(w * 0.7f, h * 0.41f); lineTo(w * 0.61f, h * 0.41f); lineTo(w * 0.7f, h * 0.27f); close()
        }, Color(0xFFFFE680))
    }

    private fun DrawScope.cloud(c: Offset, r: Float, colour: Color) {
        // one path, so the overlapping puffs don't darken each other
        drawPath(Path().apply {
            addOval(Rect(c, r * 0.62f))
            addOval(Rect(c + Offset(-r * 0.6f, r * 0.2f), r * 0.42f))
            addOval(Rect(c + Offset(r * 0.62f, r * 0.18f), r * 0.46f))
            addRect(Rect(c.x - r * 0.6f, c.y + r * 0.2f, c.x + r * 0.62f, c.y + r * 0.62f))
        }, colour)
    }

    private fun DrawScope.stars(count: Int, below: Float) {
        val random = java.util.Random(11)
        repeat(count) {
            val at = Offset(random.nextFloat() * size.width, random.nextFloat() * below)
            drawCircle(Color.White.copy(alpha = 0.25f + random.nextFloat() * 0.65f), size.width * (0.0015f + random.nextFloat() * 0.0035f), at)
        }
    }

    /** [variant]: 0 Moon, 1 Solar System, 2 Stars. */
    fun DrawScope.astronomy(variant: Int, millis: Long) {
        drawRect(Color(0xFF02030A))
        val w = size.width; val h = size.height
        stars(if (variant == 2) 520 else 160, h)
        when (variant) {
            0 -> moon(Offset(w / 2, h * 0.58f), w * 0.4f, moonPhase(millis))
            1 -> {
                val c = Offset(w / 2, h * 0.6f)
                drawCircle(Brush.radialGradient(listOf(Color(0x88FFD27A), Color.Transparent), c, w * 0.14f), w * 0.14f, c)
                drawCircle(Color(0xFFFFD27A), w * 0.04f, c)
                PLANETS.forEachIndexed { i, colour ->
                    val r = w * (0.085f + 0.052f * i)
                    drawCircle(Color.White.copy(alpha = 0.14f), r, c, style = Stroke(w * 0.002f))
                    val a = Math.toRadians(longitude(i, millis))
                    // counter-clockwise, as seen from the north
                    val p = c + Offset((cos(a) * r).toFloat(), (-sin(a) * r).toFloat())
                    val size = w * if (i == 4 || i == 5) 0.022f else if (i > 5) 0.017f else 0.012f
                    drawCircle(colour, size, p)
                    if (i == 5) drawOval(colour.copy(alpha = 0.8f), p - Offset(size * 2f, size * 0.55f), Size(size * 4f, size * 1.1f), style = Stroke(w * 0.003f))
                }
            }
            else -> drawRect(Brush.linearGradient(listOf(Color.Transparent, Color(0x2A8FA8FF), Color(0x1FFFC9E0), Color.Transparent),
                Offset(0f, h * 0.2f), Offset(w, h * 0.75f)))
        }
    }

    private fun DrawScope.moon(c: Offset, r: Float, phase: Double) {
        val disc = Rect(c, r)
        drawCircle(Color(0xFF17181D), r, c)
        val waxing = phase < 0.5
        // the line between day and night is half an ellipse, from a full half circle through a straight line to the other side
        val k = cos(2 * Math.PI * phase).toFloat()
        val lit = Path().apply {
            arcTo(disc, -90f, if (waxing) 180f else -180f, true)
            val half = r * k * if (waxing) 1f else -1f
            val inner = Rect(c.x - kotlin.math.abs(half), c.y - r, c.x + kotlin.math.abs(half), c.y + r)
            arcTo(inner, 90f, if (half >= 0f) -180f else 180f, false)
            close()
        }
        drawPath(lit, Color(0xFFD9D6CF))
        val random = java.util.Random(3)
        drawContext.canvas.save(); drawContext.canvas.clipPath(lit)
        repeat(26) {
            val a = random.nextFloat() * 6.283f; val d = kotlin.math.sqrt(random.nextFloat()) * r * 0.9f
            drawCircle(Color(0x22000000), r * (0.03f + random.nextFloat() * 0.14f), c + Offset(cos(a) * d, sin(a) * d))
        }
        drawContext.canvas.restore()
    }
}
