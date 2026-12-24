package io.github.janhurn9400.liquidy.ui.notifications

import io.github.janhurn9400.liquidy.data.LockApps
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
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
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import io.github.janhurn9400.liquidy.data.SystemControls
import io.github.janhurn9400.liquidy.data.WeatherRepository
import io.github.janhurn9400.liquidy.design.NcLayout
import io.github.janhurn9400.liquidy.ui.Inter

// ── Clock in the chosen style (LockStyle) ──────────────────────────────────────────────────────────────────────────

/**
 * The six clock faces of the original's Font & Colour sheet, in its order (user's iPhone screenshots 11-30): Sans
 * (heavy grotesque), Rounded, Stencil, Didone (high-contrast serif), Serif (heavy book serif) and Rails (double-line).
 * No system fonts of the original: Inter for the sans faces (Rounded = Inter dilated with round corners, Stencil = Inter
 * with bridges cut out), Playfair Display and Source Serif 4 (all SIL OFL, app/src/main/res/font) for the serifs, Rails
 * from our own digit skeleton. Outlines come as one [android.graphics.Path] (cached) and are drawn as glass or solid.
 */
object ClockFaces {
    const val SANS = 0
    const val ROUNDED = 1
    const val STENCIL = 2
    const val DIDONE = 3
    const val SERIF = 4
    const val RAILS = 5
    const val COUNT = 6

    private var inter: Typeface? = null
    private var playfair: Typeface? = null
    private var serif: Typeface? = null

    fun load(c: Context) {
        if (inter != null) return
        fun font(id: Int) = runCatching { androidx.core.content.res.ResourcesCompat.getFont(c, id) }.getOrNull()
        inter = font(io.github.janhurn9400.liquidy.R.font.inter_variable)
        playfair = font(io.github.janhurn9400.liquidy.R.font.playfair_display)
        serif = font(io.github.janhurn9400.liquidy.R.font.source_serif4)
    }

    /** Rails has no weight (the original hides the weight slider there). */
    fun hasWeight(face: Int) = face != RAILS

    /** Font weight (wght axis) for the slider position 0…1 — each face's own range. */
    private fun range(face: Int) = when (face) {
        ROUNDED -> W_ROUNDED
        STENCIL -> W_STENCIL
        DIDONE -> W_DIDONE
        SERIF -> W_SERIF
        else -> W_SANS
    }
    private fun wght(face: Int, w: Float): Float { val (lo, hi) = range(face); return lo + (hi - lo) * w.coerceIn(0f, 1f) }

    /** Slider position that gives the face's tile weight (the tiles show every face at about semibold) [screenshots]. */
    fun tileWeight(face: Int): Float {
        val (lo, hi) = range(face)
        val target = when (face) { ROUNDED -> TILE_W_ROUNDED; STENCIL -> TILE_W_STENCIL; else -> TILE_W }
        return ((target - lo) / (hi - lo)).coerceIn(0f, 1f)
    }

    /** [dots] = colon dot centres (x, y pairs) of radius [dotR], kept round when the clock is stretched. */
    class Outline(val path: android.graphics.Path, val width: Float, val dots: FloatArray = FloatArray(0), val dotR: Float = 0f,
                  /** stencil bridges, cleared when drawing (see drawGlassShape) */
                  val cuts: android.graphics.Path? = null)
    private val cache = LinkedHashMap<String, Outline>()

    /** Outline of [text] with digits [cap] px tall, top-left at (0, 0). */
    fun outline(text: String, face: Int, weight: Float, cap: Float): Outline {
        val key = "$text|$face|${(weight * 100).roundToInt()}|${cap.roundToInt()}"
        cache[key]?.let { return it }
        val o = if (face == RAILS) rails(text, cap) else fontOutline(text, face, weight, cap)
        if (cache.size > CACHE) cache.remove(cache.keys.first())
        cache[key] = o
        return o
    }

    private fun fontOutline(text: String, face: Int, weight: Float, fullCap: Float): Outline {
        // Rounded grows by r on every side: size the glyphs smaller so the result is [fullCap] tall like the others
        // Rounded grows by r on every side; r follows the weight so the thinnest stays a hairline (screenshots 11-30)
        val rr = ROUND_R_MIN + (ROUND_R - ROUND_R_MIN) * weight.coerceIn(0f, 1f)
        val cap = if (face == ROUNDED) fullCap / (1f + 2 * rr) else fullCap
        val tf = when (face) { DIDONE -> playfair; SERIF -> serif; else -> inter } ?: Typeface.DEFAULT
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = tf
            fontVariationSettings = when (face) {
                SERIF -> "'wght' ${wght(face, weight)}, 'opsz' $SERIF_OPSZ"
                DIDONE -> "'wght' ${wght(face, weight)}"
                else -> "'wght' ${wght(face, weight)}, 'opsz' $INTER_OPSZ" // Inter Display: tighter, like the original's
            }
            // other numeral systems come from Android's fallback fonts: ask for the weight there too
            if (text.any { it.isDigit() && it !in '0'..'9' }) typeface = Typeface.create(
                if (face == SERIF || face == DIDONE) Typeface.SERIF else Typeface.DEFAULT, wght(face, weight).toInt().coerceIn(1, 1000), false)
            textSize = MEASURE
            // lining figures only for Playfair (old-style by default); Inter's 'lnum' switches to a 4 whose counter is filled
            if (face == DIDONE) fontFeatureSettings = "'lnum' 1"
        }
        // digit height = the "8"'s ink (the original's digits are all cap height)
        // other numeral systems: all ten digits, their heights differ and the clock must not jump from minute to minute
        val sample = text.firstOrNull { it.isDigit() }?.let { d ->
            val zero = d - Character.digit(d, 10)
            if (zero == '0') "8" else String(CharArray(10) { zero + it })
        } ?: "8"
        val ref = android.graphics.Rect()
        fun inkBounds() {
            ref.setEmpty()
            val one = android.graphics.Rect()
            sample.forEach { paint.getTextBounds(it.toString(), 0, 1, one); ref.union(one) }
        }
        inkBounds()
        paint.textSize = MEASURE * cap / ref.height()
        inkBounds()
        val baseline = -ref.top.toFloat()
        val tracking = paint.textSize * (when (face) { DIDONE, SERIF -> TRACK_SERIF; else -> TRACK_SANS }) +
            // heavier than the default: bold glyphs grow past their advance — open the spacing so they never touch
            (cap * heavyTrack(face) * ((weight - io.github.janhurn9400.liquidy.data.LockStyle.DEFAULT_WEIGHT) /
                (1f - io.github.janhurn9400.liquidy.data.LockStyle.DEFAULT_WEIGHT)).coerceAtLeast(0f))
        val out = android.graphics.Path()
        val allCuts = android.graphics.Path()
        val dots = ArrayList<Float>()
        var x = 0f
        text.forEachIndexed { i, ch ->
            if (ch == ':') {
                // the original's colon in every face: two large round dots [MEASURED screenshots 11-30: Ø 0.22, at 27 % / 73 %]
                val cw = cap * COLON_W
                dots += x + cw / 2; dots += cap * COLON_Y1; dots += x + cw / 2; dots += cap * COLON_Y2
                x += cw
                return@forEachIndexed
            }
            val glyph = android.graphics.Path()
            paint.getTextPath(ch.toString(), 0, 1, x, baseline, glyph)
            if (face == STENCIL) allCuts.addPath(stencilCuts(glyph, ch))
            out.addPath(glyph)
            x += paint.measureText(ch.toString()) + (if (i < text.lastIndex) tracking else 0f)
        }
        val merged = android.graphics.Path()
        if (face == ROUNDED) {
            // round every corner: grow the outline by r with round joins (the slider's weight range is lower to make up)
            val grown = android.graphics.Path()
            android.graphics.Paint().apply {
                style = android.graphics.Paint.Style.STROKE; strokeWidth = 2 * cap * rr
                strokeJoin = android.graphics.Paint.Join.ROUND; strokeCap = android.graphics.Paint.Cap.ROUND
            }.getFillPath(out, grown)
            if (!merged.op(out, grown, android.graphics.Path.Op.UNION)) { merged.set(out); merged.addPath(grown) }
            merged.offset(cap * rr, cap * rr)
            val sx = widthFor(face, weight)
            merged.transform(android.graphics.Matrix().apply { setScale(sx, 1f) })
            val dx = FloatArray(dots.size) { i -> if (i % 2 == 0) (dots[i] + cap * rr) * sx else dots[i] + cap * rr }
            return Outline(merged, (x + 2 * cap * rr) * sx, dx, fullCap * colonR(weight))
        }
        // merge overlapping contours (variable fonts keep them) so the glass rim only follows the real edge
        // no Path.op UNION here: Skia's path ops filled the 4's counter (and the serif 8s') for these variable-font
        // outlines (user 11-30). The glass is rasterised from the path anyway (nonzero winding fills overlaps right).
        merged.set(out)
        val sx = widthFor(face, weight)
        val scale = android.graphics.Matrix().apply { setScale(sx, 1f) }
        merged.transform(scale); allCuts.transform(scale)
        return Outline(merged, x * sx, FloatArray(dots.size) { i -> if (i % 2 == 0) dots[i] * sx else dots[i] }, cap * colonR(weight),
            allCuts.takeIf { !it.isEmpty })
    }

    /** Stencil: the bridges to cut out of the glyph like the original's (screenshots 3, 11, 12). */
    private fun stencilCuts(glyph: android.graphics.Path, ch: Char): android.graphics.Path {
        val b = android.graphics.RectF().also { glyph.computeBounds(it, true) }
        val gap = b.height() * STENCIL_GAP
        val cuts = android.graphics.Path()
        fun v(xf: Float, y0: Float, y1: Float) = cuts.addRect(b.left + b.width() * xf - gap / 2, b.top + b.height() * y0 - 1f,
            b.left + b.width() * xf + gap / 2, b.top + b.height() * y1 + 1f, android.graphics.Path.Direction.CW)
        fun h(yf: Float, x0: Float, x1: Float) = cuts.addRect(b.left + b.width() * x0 - 1f, b.top + b.height() * yf - gap / 2,
            b.left + b.width() * x1 + 1f, b.top + b.height() * yf + gap / 2, android.graphics.Path.Direction.CW)
        // a cut along the line (x0, y0) → (x1, y1) in bounds fractions, gap wide
        fun slant(x0: Float, y0: Float, x1: Float, y1: Float) {
            val ax = b.left + b.width() * x0; val ay = b.top + b.height() * y0
            val bx = b.left + b.width() * x1; val by = b.top + b.height() * y1
            val len = kotlin.math.hypot(bx - ax, by - ay); val nx = -(by - ay) / len * gap / 2; val ny = (bx - ax) / len * gap / 2
            cuts.moveTo(ax + nx, ay + ny); cuts.lineTo(bx + nx, by + ny); cuts.lineTo(bx - nx, by - ny); cuts.lineTo(ax - nx, ay - ny); cuts.close()
        }
        when (ch) {
            '0' -> v(0.5f, 0f, 1f)
            '8', '3' -> { v(0.5f, 0f, 0.3f); v(0.5f, 0.7f, 1f) }
            '1' -> v(STENCIL_ONE_X, 0f, 0.42f)
            // [screenshots 11 / 12, zoomed]: a cut through the top of the bowl just left of centre, and one parallel to
            // the diagonal that parts the base from it (the base starts with a slanted end)
            '2' -> { v(STENCIL_TWO_TOP_X, 0f, 0.3f); slant(0.41f, 1.04f, 0.61f, 0.73f) }
            '4' -> {}   // uncut, as in the user's screenshot 11-30
            '5' -> v(0.5f, 0.75f, 1f)
            '6' -> { v(0.5f, 0f, 0.35f); v(0.5f, 0.75f, 1f) }   // [screenshot 3, zoomed]: top arc + bottom of the bowl
            '7' -> v(0.62f, 0f, 0.25f)
            '9' -> { v(0.5f, 0f, 0.25f); v(0.5f, 0.65f, 1f) }
            else -> {}
        }
        return cuts
    }

    /**
     * Rails (screenshot 6, zoomed): each digit is one continuous line plus a second line offset to the RIGHT by d —
     * inside the digit on its left sides, outside on its right sides; where that line would run along the top / bottom
     * or into the main line it breaks off (round ends). The colon: a small ring with an arc outside on its right.
     * The outline returned here is the lines' centres; [drawLockClock] strokes them.
     */
    private fun rails(text: String, cap: Float): Outline {
        val d = cap * RAILS_D
        val out = android.graphics.Path()
        var x = 0f
        text.forEachIndexed { i, ch ->
            if (ch == ':') {
                // a small ring with a dot in it, per dot of the colon
                val cw = cap * RAILS_COLON_W
                for (cy in floatArrayOf(RAILS_COLON_Y1, RAILS_COLON_Y2)) {
                    val ring = android.graphics.Path().apply { addCircle(x + cw / 2, cap * cy, cap * RAILS_RING_R, android.graphics.Path.Direction.CW) }
                    out.addPath(ring); strands(ring, d * RAILS_COLON_D, out, minRun = 0.3f)
                }
                x += cw
            } else {
                val dw = railsDigit(ch, x, cap, out)
                x += dw + (if (i < text.lastIndex && text[i + 1] != ':') cap * RAILS_GAP else 0f)
            }
        }
        return Outline(out, x)
    }

    /**
     * One Rails digit drawn line by line: the main line plus the second line, which is always an exact parallel of the
     * main line one line distance [RAILS_D] away — inside on the left of round parts ("C"), outside on their right
     * (")"), beside straight strokes. Per digit only WHICH stretch gets the second line, and on which side, is set,
     * so nothing runs at an angle to its main line. Units: digit height 1; 0 / 1 / 6 / 8 measured on screenshot 6.
     * Adds the centre lines at [x] to [out] and returns the advance (px).
     */
    private fun railsDigit(ch: Char, x: Float, cap: Float, out: android.graphics.Path): Float {
        val d = RAILS_D; val w = RAILS_MW; val top = 0.05f
        val p = android.graphics.Path()
        val steps = 64
        // ellipse arc (screen angles: 0 right, 90 down) offset along its normal: off > 0 outside, < 0 inside
        fun ell(cx: Float, cy: Float, a: Float, b: Float, t0: Float, t1: Float, off: Float = 0f) {
            for (k in 0..steps) {
                val t = Math.toRadians((t0 + (t1 - t0) * k / steps).toDouble())
                val c = kotlin.math.cos(t).toFloat(); val sn = kotlin.math.sin(t).toFloat()
                val nx = b * c; val ny = a * sn; val nl = kotlin.math.hypot(nx, ny)
                val px = cx + a * c + off * nx / nl; val py = cy + b * sn + off * ny / nl
                if (k == 0) p.moveTo(px, py) else p.lineTo(px, py)
            }
        }
        // straight line, optionally moved sideways by off along its left normal (−dy, dx), trimmed to [f0, f1]
        fun seg(x0: Float, y0: Float, x1: Float, y1: Float, off: Float = 0f, f0: Float = 0f, f1: Float = 1f) {
            val len = kotlin.math.hypot(x1 - x0, y1 - y0); val nx = -(y1 - y0) / len * off; val ny = (x1 - x0) / len * off
            p.moveTo(x0 + (x1 - x0) * f0 + nx, y0 + (y1 - y0) * f0 + ny); p.lineTo(x0 + (x1 - x0) * f1 + nx, y0 + (y1 - y0) * f1 + ny)
        }
        // cubic, optionally offset along its left normal, between parameters [t0, t1]
        fun cub(x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float, off: Float = 0f, t0: Float = 0f, t1: Float = 1f) {
            for (k in 0..steps) {
                val t = t0 + (t1 - t0) * k / steps; val u = 1 - t
                val px = u * u * u * x0 + 3 * u * u * t * x1 + 3 * u * t * t * x2 + t * t * t * x3
                val py = u * u * u * y0 + 3 * u * u * t * y1 + 3 * u * t * t * y2 + t * t * t * y3
                val dx = 3 * u * u * (x1 - x0) + 6 * u * t * (x2 - x1) + 3 * t * t * (x3 - x2)
                val dy = 3 * u * u * (y1 - y0) + 6 * u * t * (y2 - y1) + 3 * t * t * (y3 - y2)
                val l = kotlin.math.hypot(dx, dy).coerceAtLeast(1e-4f)
                val qx = px - dy / l * off; val qy = py + dx / l * off
                if (k == 0) p.moveTo(qx, qy) else p.lineTo(qx, qy)
            }
        }
        val INNER_L0 = 100f; val INNER_L1 = 260f   // "C": the left side of a round part, inside
        val OUTER_R0 = 295f; val OUTER_R1 = 425f   // ")": its right side, outside
        var adv = w + d
        when (ch) {
            '0' -> {
                val cx = w / 2; val cy = (top + 1f) / 2; val a = w / 2; val b = (1f - top) / 2
                ell(cx, cy, a, b, 0f, 360f); ell(cx, cy, a, b, INNER_L0, INNER_L1, -d); ell(cx, cy, a, b, OUTER_R0, OUTER_R1, d)
            }
            '1' -> {
                val sx = 0.2f
                seg(sx, top, sx, 1f); seg(sx, 1f, sx, top, d)          // stem + its parallel on the right
                val fx0 = -0.06f; val fy0 = 0.22f; val fx1 = sx - d * 0.9f; val fy1 = 0.08f
                seg(fx0, fy0, fx1, fy1); seg(fx1, fy1, fx0, fy0, -d, 0.25f, 1f)   // flag + its parallel below
                adv = sx + d + 0.06f
            }
            '2' -> {
                val cx = w / 2; val cy = (top + 0.58f) / 2; val a = w / 2; val b = (0.58f - top) / 2
                ell(cx, cy, a, b, 190f, 395f)
                val ex = cx + a * kotlin.math.cos(Math.toRadians(35.0)).toFloat(); val ey = cy + b * kotlin.math.sin(Math.toRadians(35.0)).toFloat()
                seg(ex, ey, 0f, 1f); seg(0f, 1f, w, 1f)
                ell(cx, cy, a, b, OUTER_R0, 390f, d)
                seg(0f, 1f, ex, ey, d, 0.15f, 0.9f)                   // diagonal's parallel on its lower right
                seg(w, 1f, 0f, 1f, d, 0f, 0.72f)                       // bottom bar's parallel above it
            }
            '3' -> {
                val a1 = w / 2 - 0.03f; val b1 = (0.53f - top) / 2; val c1 = (top + 0.53f) / 2
                val b2 = 0.25f; val c2 = 0.75f
                ell(w / 2, c1, a1, b1, 200f, 450f); ell(w / 2, c2, w / 2, b2, 270f, 520f)
                ell(w / 2, c1, a1, b1, 290f, 400f, d); ell(w / 2, c2, w / 2, b2, 320f, 435f, d)
            }
            '4' -> {
                val vx = w * 0.75f; val by = 0.72f
                seg(vx, 1f, vx, top); seg(vx, top, 0f, by); seg(0f, by, w, by)
                seg(vx, top, vx, 1f, -d, 0.22f, 1f)                    // stem's parallel on the right
                seg(0f, by, w, by, d, 0.2f, 0.62f)                     // bar's parallel below
            }
            '5' -> {
                seg(w * 0.95f, top, 0.05f, top); seg(0.05f, top, 0.02f, 0.47f)
                val b = 0.31f; val cy = 0.69f
                ell(w / 2, cy, w / 2, b, 215f, 485f)
                seg(w * 0.95f, top, 0.05f, top, -d, 0f, 0.8f)          // top bar's parallel below
                ell(w / 2, cy, w / 2, b, 300f, 430f, d)
            }
            '6' -> {
                // [screenshot 6, zoomed 3×, digit height 585 px]: two separate parts — a near-round bowl and a hook arc
                // from its upper left over the top to the upper right, not joined to the bowl
                // measured on the reference (digit 207 px): bowl x 0.03–0.556, y 0.396–0.9; hook left end at x 0 / y 0.52,
                // top 0.073, right end x 0.517 / y 0.24 — the hook reaches further left than the bowl
                val bx = 0.293f; val by = 0.648f; val brx = 0.263f; val bry = 0.252f
                ell(bx, by, brx, bry, 0f, 360f)
                ell(bx, by, brx, bry, 90f, 270f, -d)                   // "C" inside, top to bottom
                ell(bx, by, brx, bry, 270f, 450f, d)                   // ")" outside, the whole right half
                val hx = 0.277f; val hy = 0.407f; val hrx = 0.277f; val hry = 0.334f
                ell(hx, hy, hrx, hry, 150f, 330f)                      // the hook
                ell(hx, hy, hrx, hry, 172f, 270f, -d)                  // inside: from the left up to the top
                ell(hx, hy, hrx, hry, 270f, 332f, d)                   // outside: from the top to the right
                adv = bx + brx + d
            }
            '7' -> {
                seg(0f, top, w, top); seg(w, top, w * 0.35f, 1f)
                seg(0f, top, w, top, d, 0f, 0.78f)                      // bar's parallel below
                seg(w, top, w * 0.35f, 1f, -d, 0.18f, 1f)               // diagonal's parallel on its right
            }
            '8' -> {
                // [screenshot 6, zoomed]: two separate ovals with a small gap, a "C" inside each on the left, and one
                // outer line on the right shaped like a 3 — round the top oval, a sharp point in at the waist, round the
                // bottom oval
                val cx = w / 2 + 0.02f
                val at = 0.26f; val ct = 0.28f; val bt = 0.19f          // top oval 0.09 … 0.47
                val ab = 0.275f; val cb = 0.75f; val bb = 0.22f          // bottom oval 0.53 … 0.97 (a clear gap between)
                ell(cx, ct, at, bt, 0f, 360f); ell(cx, cb, ab, bb, 0f, 360f)
                ell(cx, ct, at, bt, 88f, 282f, -d); ell(cx, cb, ab, bb, 88f, 282f, -d)   // the Cs reach far round [zoomed]
                // the 3: top arc (offset d) down to the waist point, then out and round the bottom oval
                val wx = cx + at * RAILS_EIGHT_POINT; val wy = (ct + bt + cb - bb) / 2
                fun off(c: Float, a: Float, b: Float, deg: Float, o: Float): Pair<Float, Float> {
                    val t = Math.toRadians(deg.toDouble()); val co = kotlin.math.cos(t).toFloat(); val sn = kotlin.math.sin(t).toFloat()
                    val nx = b * co; val ny = a * sn; val l = kotlin.math.hypot(nx, ny)
                    return (cx + a * co + o * nx / l) to (c + b * sn + o * ny / l)
                }
                // tangent (unit) of the offset curve at deg, in the direction of increasing angle
                fun dir(a: Float, b: Float, deg: Float): Pair<Float, Float> {
                    val t = Math.toRadians(deg.toDouble()); val x = -a * kotlin.math.sin(t).toFloat(); val y = b * kotlin.math.cos(t).toFloat()
                    val l = kotlin.math.hypot(x, y); return (x / l) to (y / l)
                }
                val k = RAILS_EIGHT_PULL
                // upper half of the 3: round the top oval, then a smooth bend that runs in level (leftwards) to the point
                ell(cx, ct, at, bt, 255f, RAILS_EIGHT_TOP_END, d)
                val (tx, ty) = off(ct, at, bt, RAILS_EIGHT_TOP_END, d); val (tdx, tdy) = dir(at, bt, RAILS_EIGHT_TOP_END)
                cub(tx, ty, tx + tdx * k, ty + tdy * k, wx + k, wy, wx, wy)
                // lower half: leaves the point level (rightwards) and bends into the round of the bottom oval
                val (bx, by) = off(cb, ab, bb, RAILS_EIGHT_BOTTOM_START, d); val (bdx, bdy) = dir(ab, bb, RAILS_EIGHT_BOTTOM_START)
                cub(wx, wy, wx + k, wy, bx - bdx * k, by - bdy * k, bx, by)
                ell(cx, cb, ab, bb, RAILS_EIGHT_BOTTOM_START, 465f, d)
            }
            '9' -> {
                val b = 0.29f; val cy = 0.34f
                ell(w / 2, cy, w / 2, b, 0f, 360f)
                cub(w, cy, w, 0.8f, w * 0.65f, 1f, w * 0.1f, 0.96f)
                cub(w, cy, w, 0.8f, w * 0.65f, 1f, w * 0.1f, 0.96f, -d, 0.3f, 1f)   // stem's parallel outside, right/below
                ell(w / 2, cy, w / 2, b, INNER_L0, INNER_L1, -d)
            }
        }
        p.transform(android.graphics.Matrix().apply { setScale(cap, cap); postTranslate(x, 0f) })
        out.addPath(p)
        return adv * cap
    }

    /** The second line: [skeleton] offset d to the right; dropped where it turns horizontal or comes near the main line. */
    private fun strands(skeleton: android.graphics.Path, d: Float, out: android.graphics.Path, top: Float = -Float.MAX_VALUE, bottom: Float = Float.MAX_VALUE,
                        minRun: Float = RAILS_MIN_RUN) {
        val step = d * 0.08f
        val xs = ArrayList<Float>(); val ys = ArrayList<Float>(); val txs = ArrayList<Float>(); val tys = ArrayList<Float>()
        val cid = ArrayList<Int>()
        val pm = android.graphics.PathMeasure(skeleton, false)
        val pos = FloatArray(2); val tan = FloatArray(2)
        var c = 0
        do {
            val len = pm.length
            if (len > 0f) {
                var t = 0f
                while (t <= len) { pm.getPosTan(t, pos, tan); xs += pos[0]; ys += pos[1]; txs += tan[0]; tys += tan[1]; cid += c; t += step }
                c++
            }
        } while (pm.nextContour())
        val n = xs.size
        val keep = d * RAILS_KEEP
        // collect runs of kept points; short leftovers (a few points where the line flips sides) are dropped
        val run = ArrayList<Float>()
        fun flush() {
            if (run.size / 2 * step >= d * minRun) {
                out.moveTo(run[0], run[1]); var k = 2; while (k < run.size) { out.lineTo(run[k], run[k + 1]); k += 2 }
            }
            run.clear()
        }
        for (i in 0 until n) {
            if (i > 0 && cid[i] != cid[i - 1]) flush()
            // normal pointing right
            var nx = -tys[i]; var ny = txs[i]
            if (nx < 0f) { nx = -nx; ny = -ny }
            val px = xs[i] + nx * d; val py = ys[i] + ny * d
            var ok = nx >= RAILS_MIN_NX && py >= top && py <= bottom
            if (ok) for (j in 0 until n) {
                val dx = xs[j] - px; val dy = ys[j] - py
                if (dx * dx + dy * dy < keep * keep) { ok = false; break }
            }
            if (ok) { run += px; run += py } else flush()
        }
        flush()
    }

    private const val MEASURE = 200f
    private const val COLON_W = 0.30f
    private const val COLON_R = 0.108f
    private const val COLON_R_THIN = 0.042f
    private const val COLON_R_HEAVY = 0.12f
    private const val COLON_Y1 = 0.27f
    private const val COLON_Y2 = 0.73f
    private const val CACHE = 48
    // wght ranges for the slider (left … right) [ESTIMATED from the screenshots: the default knob at 78 % shows heavy digits]
    // [user's screenshots 11-30, slider left / right]: hairline … black in every face (Playfair has no lighter cut than 400)
    private val W_SANS = 100f to 900f
    private val W_ROUNDED = 100f to 860f   // + the round growth
    private val W_STENCIL = 200f to 900f
    private val W_DIDONE = 400f to 900f
    private val W_SERIF = 200f to 900f
    private const val TILE_W = 620f
    private const val TILE_W_ROUNDED = 540f  // + the round growth
    private const val TILE_W_STENCIL = 680f
    private const val SERIF_OPSZ = 20f
    private const val INTER_OPSZ = 32f
    /** Horizontal scale per face so the whole time is as wide as the original's [span / height at 18:06, screenshots]. */
    private fun faceX(face: Int) = when (face) { SANS -> X_SANS; ROUNDED -> X_ROUNDED; STENCIL -> X_STENCIL; DIDONE -> X_DIDONE; SERIF -> X_SERIF; else -> 1f }
    // [user's screenshots 11-30, 20:22 at slider left / right; span ÷ height compared]
    private fun heavyTrack(face: Int) = when (face) { ROUNDED -> 0.10f; SANS -> 0.088f; STENCIL -> 0.115f; else -> 0f }  // × cap at full weight
    // thin digits are broad in the original (as wide as the heavy ones), not spaced out: widen the glyphs
    private fun thinWiden(face: Int) = when (face) { SERIF -> 0.23f; STENCIL -> 0.14f; DIDONE -> 0.115f; ROUNDED -> 0.10f; else -> 0.114f }
    private fun heavyWiden(face: Int) = when (face) { DIDONE -> 0.14f; SERIF -> 0.135f; else -> 0f }        // fat-face digits are broad
    private fun widthFor(face: Int, weight: Float) = faceX(face) *
        (1f + thinWiden(face) * ((io.github.janhurn9400.liquidy.data.LockStyle.DEFAULT_WEIGHT - weight) / io.github.janhurn9400.liquidy.data.LockStyle.DEFAULT_WEIGHT).coerceAtLeast(0f)) *
        (1f + heavyWiden(face) * ((weight - io.github.janhurn9400.liquidy.data.LockStyle.DEFAULT_WEIGHT) / (1f - io.github.janhurn9400.liquidy.data.LockStyle.DEFAULT_WEIGHT)).coerceAtLeast(0f))
    /** The colon's dots follow the weight: fine points when thin, big round dots when heavy. */
    private fun colonR(weight: Float) = COLON_R_THIN + (COLON_R - COLON_R_THIN) * (weight / io.github.janhurn9400.liquidy.data.LockStyle.DEFAULT_WEIGHT).coerceAtMost(1f) +
        (COLON_R_HEAVY - COLON_R) * ((weight - io.github.janhurn9400.liquidy.data.LockStyle.DEFAULT_WEIGHT) / (1f - io.github.janhurn9400.liquidy.data.LockStyle.DEFAULT_WEIGHT)).coerceAtLeast(0f)
    private const val X_SANS = 0.95f
    private const val X_ROUNDED = 1.0f
    private const val X_STENCIL = 0.94f
    private const val X_DIDONE = 0.975f
    private const val X_SERIF = 0.91f     // optical size: sturdy book-serif contrast like screenshot 5
    private const val TRACK_SANS = -0.01f  // em: the original's digits sit close
    private const val TRACK_SERIF = 0f
    private const val ROUND_R = 0.035f
    private const val ROUND_R_MIN = 0.004f     // corner rounding (× digit height)
    private const val STENCIL_GAP = 0.06f  // bridge width (× digit height) [18:06 side by side]
    private const val STENCIL_ONE_X = 0.36f
    private const val STENCIL_TWO_TOP_X = 0.47f
    // Rails [MEASURED screenshot 6, digit height 195 px]: "0" 136 px wide incl. its outer line, lines ≈ 20 px apart,
    // ≈ 5.5 px thick, 27 px between digits; colon = ring + dot
    private const val RAILS_EIGHT_POINT = 0.55f
    private const val RAILS_EIGHT_TOP_END = 380f     // the 3's top round ends here (screen angle, 380 = 20° past right)
    private const val RAILS_EIGHT_BOTTOM_START = 340f
    private const val RAILS_EIGHT_PULL = 0.09f       // length of the bends into / out of the point // the 3's point at the waist: this × the half width right of centre
    private const val RAILS_MW = 0.55f       // main line width of a round digit [screenshot 6: "0" 0.61]
    private const val RAILS_D = 0.087f      // distance between the two lines [MEASURED "1" stems: 17 px centre to centre at 195 px]
    const val RAILS_LINE = 0.028f           // line width
    private const val RAILS_GAP = 0.21f
    private const val RAILS_KEEP = 0.85f    // the second line stays only this × d away from the main line
    private const val RAILS_MIN_NX = 0.08f  // … and only where it runs mostly up / down (breaks at tops and bottoms)
    private const val RAILS_COLON_W = 0.34f
    private const val RAILS_ONE_W = 0.62f
    private const val RAILS_COLON_D = 0.8f   // the colon's arc sits a little closer to its ring
    private const val RAILS_MIN_RUN = 1.5f   // × d: shorter pieces of the second line are left out
    private const val RAILS_COLON_Y1 = 0.30f
    private const val RAILS_COLON_Y2 = 0.74f
    private const val RAILS_RING_R = 0.05f
}

/**
 * Draws the lock-screen clock in LockStyle's face/weight/colour, centred at [cx], digits starting at [top] and at most
 * [maxW] wide. [tallH] = the clock's default height (T-NC.clockH), [heightScale] = the edit handle (LockStyle.height).
 * The glyphs keep the proportions they have at the lowest handle position (T-NC.clockHMin — the normal-looking digits of
 * the user's screenshots 11-30) and stretch only vertically above it, like the original's taller clock. Returns the bottom (px).
 */
fun DrawScope.drawLockClock(time: String, @Suppress("UNUSED_PARAMETER") measurer: TextMeasurer?, density: Float, cx: Float, top: Float,
                            tallH: Float, maxW: Float,
                            alpha: Float = 1f, font: Int = LockStyle.font, weight: Float = LockStyle.weight,
                            colour: Color = LockStyle.clockColour, solid: Boolean = LockStyle.solid,
                            heightScale: Float = LockStyle.height, numerals: String = LockStyle.numerals): Float {
    val cap = tallH * NcLayout.clockHMinScale.value
    val shown = Numerals.convert(if (time.length > 2) LockStyle.debugTime ?: time else time, numerals)
    val drawn = Numerals.faceFor(font, numerals)
    val o = ClockFaces.outline(shown, drawn, weight, cap)
    val stretch = (tallH * LockStyle.heightFor(font, heightScale) / cap).coerceAtLeast(1f)
    // taller clock: the digits widen a little too (pure vertical stretch flattens the bowls and thickens horizontals,
    // user 11-30) — as far as the width allows
    val grow = Math.pow(stretch.toDouble(), STRETCH_WIDEN.toDouble()).toFloat()
    val fit = if (o.width * grow > maxW) maxW / (o.width * grow) else 1f
    val w = o.width * grow * fit; val h = cap * fit * stretch
    val placed = android.graphics.Path()
    val m = android.graphics.Matrix().apply { setScale(fit * grow, fit * stretch); postTranslate(cx - w / 2, top) }
    o.path.transform(m, placed)
    // colon dots stay round: centres follow the stretch, the radius only the width. Their own path: added to the
    // digits' path they switched the GPU to another fill method that filled Inter's 4 counter (user 11-30)
    val dotsPath = android.graphics.Path()
    if (o.dots.isNotEmpty()) {
        val pts = o.dots.copyOf(); m.mapPoints(pts)
        var k = 0; while (k < pts.size) { dotsPath.addCircle(pts[k], pts[k + 1], o.dotR * fit * grow, android.graphics.Path.Direction.CW); k += 2 }
    }
    val rim = NcLayout.clockRim.value * density * fit
    if (drawn == ClockFaces.RAILS) {
        // rails are lines only: the outline of a thin stroke
        drawContext.canvas.saveLayer(Rect(cx - w / 2 - 20f, top - 20f, cx + w / 2 + 20f, top + h + 20f), Paint().apply { this.alpha = alpha })
        drawPath(placed.asComposePath(), colour.copy(alpha = if (solid) 1f else RAILS_GLASS_ALPHA),
            style = Stroke(ClockFaces.RAILS_LINE * cap * fit, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawContext.canvas.restore()
    } else {
        val cutsPlaced = o.cuts?.let { android.graphics.Path().also { c -> it.transform(m, c) } }
        drawGlassShape(placed, colour, if (solid) 1f else NcLayout.clockBody.value, rim, alpha, dotsPath, cutsPlaced)
    }
    return top + h
}

/**
 * The date's row with its cap top at [capTop] (px), centred: the date alone, or with [compact] the time before it at the
 * date's height in the clock's face and colour (iOS 27's compact clock — always solid, too small to be glass).
 */
internal fun DrawScope.drawDateRow(date: androidx.compose.ui.text.TextLayoutResult, capTop: Float, density: Float, compact: Boolean, time: String,
                                   font: Int = LockStyle.font, weight: Float = LockStyle.weight, colour: Color = LockStyle.clockColour,
                                   numerals: String = LockStyle.numerals) {
    val cap = NcLayout.dateSize.value.sp.toPx() * CAP_HEIGHT
    val gap = NcLayout.compactGap.value * density
    val timeW = if (compact) ClockFaces.outline(Numerals.convert(LockStyle.debugTime ?: time, numerals), Numerals.faceFor(font, numerals), weight, cap).width else 0f
    val left = (size.width - date.size.width - if (compact) gap + timeW else 0f) / 2
    drawText(date, color = Color.White.copy(alpha = DATE_ALPHA), topLeft = Offset(left + if (compact) timeW + gap else 0f, capTop - (date.firstBaseline - cap)))
    // at the lowest handle position the digits have their plain proportions → tallH × min = cap
    if (compact) drawLockClock(time, null, density, left + timeW / 2, capTop, cap / NcLayout.clockHMinScale.value, timeW + 1f,
        font = font, weight = weight, colour = colour, solid = true, heightScale = NcLayout.clockHMinScale.value, numerals = numerals)
}

private const val RAILS_GLASS_ALPHA = 0.85f
private const val LOCK_REFRESH_MS = 60_000L   // lock widgets read again this often
private const val STRETCH_WIDEN = 0.35f   // width grows with height^this when the clock is stretched [ESTIMATED]

// ── Widgets under the clock ────────────────────────────────────────────────────────────────────────────────────────

object LockWidgets {
    class Type(val id: String, val label: String, val units: Int)
    val all = listOf(
        Type("battery", "Batteries", 1),
        Type("weather", "Weather", 1),
        Type("calendar", "Up Next", 2),
        Type("weatherWide", "Conditions", 2),
        Type("alarm", "Next Alarm", 1),
        Type("date", "Date", 1),
        Type("reminders", "Reminders", 2),
        Type("notes", "Latest Note", 2),
        Type("screenTime", "Screen Time", 1),
        Type("wind", "Wind", 1),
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
    // a fixed frame like the home widgets: a larger system font would push its text out
    val density = androidx.compose.ui.platform.LocalDensity.current
    Box(modifier.size(w, small).clip(shape).background(Color.White.copy(alpha = WIDGET_FILL)), contentAlignment = Alignment.Center) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides
            androidx.compose.ui.unit.Density(density.density, minOf(density.fontScale, 1f))) { LockWidgetContent(id) }
    }
}

@Composable
private fun LockWidgetContent(id: String) {
    // locked without previews: personal widgets only say what they are
    if (io.github.janhurn9400.liquidy.data.LockScreen.redact && id in PERSONAL_WIDGETS) {
        BasicText(LockWidgets.type(id)?.label.orEmpty(), Modifier.padding(horizontal = 6.dp), style = label(12f, FontWeight.SemiBold), maxLines = 2)
        return
    }
    when (id) {
        "battery" -> BatteryRing()
        "weather" -> WeatherSmall()
        "calendar" -> UpNext()
        "weatherWide" -> WeatherWide()
        "alarm" -> NextAlarm()
        "date" -> DayOfMonth()
        "reminders" -> OpenReminders()
        "notes" -> LatestNote()
        "screenTime" -> ScreenTimeSmall()
        "wind" -> WindSmall()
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
private fun WindSmall() {
    val w = weather()
    val wind = w?.windKmh?.let { io.github.janhurn9400.liquidy.data.Units.wind(it) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // the arrow points where the wind is going
        if (wind != null) Canvas(Modifier.size(14.dp)) {
            rotate(w.windFrom + 180f) {
                drawPath(androidx.compose.ui.graphics.Path().apply {
                    moveTo(size.width / 2, 0f); lineTo(size.width * 0.86f, size.height)
                    lineTo(size.width / 2, size.height * 0.74f); lineTo(size.width * 0.14f, size.height); close()
                }, Color.White)
            }
        }
        BasicText(wind?.first?.toString() ?: "--", style = label(17f, FontWeight.SemiBold), maxLines = 1)
        BasicText(wind?.second ?: "Wind", style = label(11f, FontWeight.Normal), maxLines = 1)
    }
}

@Composable
private fun WeatherWide() {
    val w = weather()
    // three short lines: with a large system font or a long condition, side by side got cut off
    Column(Modifier.padding(horizontal = 12.dp).fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (w != null) {
                io.github.janhurn9400.liquidy.ui.widgets.WeatherIcon(w.code, w.day, null, 18.dp)
                BasicText("${w.temp}°", Modifier.padding(start = 6.dp), style = label(15f, FontWeight.SemiBold), maxLines = 1)
            }
        }
        BasicText(w?.let { io.github.janhurn9400.liquidy.ui.widgets.conditionText(it.code, it.day) } ?: "Weather",
            style = label(12f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(w?.let { "H:${it.high}° L:${it.low}°" } ?: "", style = label(12f, FontWeight.Normal), maxLines = 1)
    }
}

@Composable
private fun UpNext() {
    val context = LocalContext.current
    var ev by remember { mutableStateOf<io.github.janhurn9400.liquidy.ui.widgets.CalEvent?>(null) }
    LaunchedEffect(Unit) { while (true) { ev = runCatching { io.github.janhurn9400.liquidy.ui.widgets.loadEvents(context).firstOrNull() }.getOrNull(); kotlinx.coroutines.delay(LOCK_REFRESH_MS) } }
    Column(Modifier.padding(horizontal = 12.dp).fillMaxSize(), verticalArrangement = Arrangement.Center) {
        BasicText(ev?.let { it.time.ifEmpty { "All day" } } ?: "No events", style = label(13f, FontWeight.SemiBold), maxLines = 1)
        BasicText(ev?.title ?: "Today", style = label(14f, FontWeight.Normal), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun NextAlarm() {
    val context = LocalContext.current
    var at by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) { while (true) { at = context.getSystemService(android.app.AlarmManager::class.java)?.nextAlarmClock?.triggerTime; kotlinx.coroutines.delay(LOCK_REFRESH_MS) } }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(20.dp)) {
            LockControls.all.firstOrNull { it.id == "alarm" }?.let { with(LockControls) { drawControlGlyph(it, Color.White, size.height * 0.9f) } }
        }
        BasicText(at?.let { android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(it)) } ?: "None",
            style = label(12f, FontWeight.SemiBold), maxLines = 1)
    }
}

@Composable
private fun OpenReminders() {
    val context = LocalContext.current
    remember { io.github.janhurn9400.liquidy.ui.widgets.RemindersStore.load(context) }
    val open = io.github.janhurn9400.liquidy.ui.widgets.RemindersStore.open
    Column(Modifier.padding(horizontal = 12.dp).fillMaxSize(), verticalArrangement = Arrangement.Center) {
        BasicText(if (open.isEmpty()) "Reminders" else "${open.size} to do", style = label(13f, FontWeight.SemiBold), maxLines = 1)
        if (open.isEmpty()) BasicText("All done", style = label(14f, FontWeight.Normal), maxLines = 1)
        else open.take(2).forEach { BasicText("○ " + it.text, style = label(13f, FontWeight.Normal), maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
private fun LatestNote() {
    val context = LocalContext.current
    remember { io.github.janhurn9400.liquidy.ui.widgets.NotesStore.load(context) }
    val note = io.github.janhurn9400.liquidy.ui.widgets.NotesStore.items.firstOrNull()
    Column(Modifier.padding(horizontal = 12.dp).fillMaxSize(), verticalArrangement = Arrangement.Center) {
        BasicText(note?.title ?: "Notes", style = label(13f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(note?.preview ?: "No notes yet", style = label(13f, FontWeight.Normal), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ScreenTimeSmall() {
    val context = LocalContext.current
    var total by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            total = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { io.github.janhurn9400.liquidy.data.ScreenTime.today(context)?.total }
            kotlinx.coroutines.delay(LOCK_REFRESH_MS)
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // the circle is too small for "3h 12m" on one line
        val minutes = total?.let { it / 60_000 }
        BasicText(minutes?.let { if (it >= 60) "${it / 60}h" else "${it}m" } ?: "--", style = label(17f, FontWeight.SemiBold), maxLines = 1)
        BasicText(minutes?.takeIf { it >= 60 }?.let { "${it % 60}m" } ?: "Screen", style = label(11f, FontWeight.Normal), maxLines = 1)
    }
}

@Composable
private fun DayOfMonth() {
    val now = java.util.Date()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        BasicText(java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault()).format(now).uppercase(), style = label(11f, FontWeight.SemiBold))
        BasicText(java.text.SimpleDateFormat("d", java.util.Locale.getDefault()).format(now), style = label(22f, FontWeight.SemiBold))
    }
}

private fun label(sp: Float, w: FontWeight) = TextStyle(fontFamily = Inter, fontWeight = w, fontSize = sp.sp, color = Color.White)
private const val WIDGET_FILL = 0.14f
private const val APP_GLYPH = 1.4f      // app icon on a bottom button, × the glyph height
private val PERSONAL_WIDGETS = setOf("calendar", "reminders", "notes", "screenTime")

// ── Controls at the bottom ─────────────────────────────────────────────────────────────────────────────────────────

class LockControl(val id: String, val label: String, val path: Path?, val isOn: () -> Boolean, val icon: ImageBitmap? = null,
                  val run: (Context) -> Boolean)

object LockControls {
    private fun p(d: String) = PathParser().parsePathString(d).toPath()
    private fun open(c: Context, i: Intent) = runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

    /** run() returns true when it opened something (→ the Notification Center steps aside). */
    /** The camera over the lock screen: only new photos, nothing from the library (Android's secure camera). */
    fun secureCamera(c: Context) { open(c, Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE)) }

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
    fun byId(context: Context, id: String) =
        if (id.startsWith(LockApps.PREFIX)) LockApps.find(context, id.removePrefix(LockApps.PREFIX))?.let(::app) else all.firstOrNull { it.id == id }

    /** An app as a button (Tweaks). */
    fun app(a: LockApps.App) = LockControl(LockApps.PREFIX + a.key, a.label, null, { false }, a.icon) { LockApps.open(it, a) }

    /** Glyph of [c] centred in the current draw area, [h] px tall. */
    fun DrawScope.drawControlGlyph(c: LockControl, colour: Color, h: Float) {
        val icon = c.icon
        if (icon != null) {
            val s = (h * APP_GLYPH).toInt()
            drawImage(icon, dstOffset = IntOffset((center.x - s / 2f).toInt(), (center.y - s / 2f).toInt()), dstSize = IntSize(s, s))
        } else when (c.id) {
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
