package io.github.janhurn9400.liquidy.data

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp

/**
 * Depth Effect: the subject of a lock-screen photo, cut out so that it can stand in front of the clock. DeepLab v3
 * (assets, Apache-2.0) knows people, animals and vehicles; it runs on the device and nothing leaves it. Its 257 px mask
 * is sharpened along the photo's own edges with a guided filter.
 */
object DepthCutout {
    private const val SIDE = 257
    private const val CLASSES = 21
    /** Pascal VOC classes that count as a subject: vehicles, animals, people; not furniture, bottles or plants. */
    private val SUBJECTS = intArrayOf(1, 2, 3, 4, 6, 7, 8, 10, 12, 13, 14, 15, 17, 19)
    private const val MIN_SHARE = 0.03f   // less than this is not a subject [ESTIMATED]
    private const val MAX_SHARE = 0.85f   // more leaves no background to go behind [ESTIMATED]
    private const val GUIDE_RADIUS = 0.012f   // of the longer side [ESTIMATED]
    private const val GUIDE_EPS = 1e-3f
    private const val EDGE_LOW = 0.35f
    private const val EDGE_HIGH = 0.65f

    private var last: Pair<Bitmap, Bitmap?>? = null

    /** The subject of [photo] on a transparent ground, same size; null if there is none. Slow: call off the main thread. */
    @Synchronized
    fun of(context: Context, photo: Bitmap): Bitmap? {
        last?.let { (from, cut) -> if (from === photo) return cut }
        val cut = runCatching { compose(photo, mask(context, photo)) }
            .onFailure { android.util.Log.w("DepthCutout", "no cutout", it) }.getOrNull()
        last = photo to cut
        return cut
    }

    /** Probability of "subject" per cell of the model's [SIDE] × [SIDE] grid. */
    private fun mask(context: Context, photo: Bitmap): FloatArray {
        val bytes = context.assets.open("depth_subject.tflite").use { it.readBytes() }
        val model = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes)
        val small = Bitmap.createScaledBitmap(photo, SIDE, SIDE, true)
        val px = IntArray(SIDE * SIDE).also { small.getPixels(it, 0, SIDE, 0, 0, SIDE, SIDE) }
        val input = ByteBuffer.allocateDirect(px.size * 3 * 4).order(ByteOrder.nativeOrder())
        for (c in px) for (shift in intArrayOf(16, 8, 0)) input.putFloat(((c shr shift) and 0xFF) / 127.5f - 1f)
        val output = ByteBuffer.allocateDirect(px.size * CLASSES * 4).order(ByteOrder.nativeOrder())
        Interpreter(model).use { it.run(input.rewind(), output) }
        output.rewind()
        val logits = FloatArray(CLASSES)
        return FloatArray(px.size) {
            for (k in 0 until CLASSES) logits[k] = output.float
            val top = logits.max()
            var all = 0f; var subject = 0f
            for (k in 0 until CLASSES) { val e = exp(logits[k] - top); all += e; if (k in SUBJECTS) subject += e }
            subject / all
        }
    }

    /** Most of the clock that the subject may hide; past that the time could not be read [ESTIMATED]. */
    const val MAX_CLOCK_COVER = 0.5f

    /** Share of the given area (the clock's) that the cut-out subject covers, 0…1. */
    fun coverage(cut: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Float {
        val l = left.coerceIn(0, cut.width); val r = right.coerceIn(l, cut.width)
        val t = top.coerceIn(0, cut.height); val b = bottom.coerceIn(t, cut.height)
        if (r == l || b == t) return 0f
        val px = IntArray((r - l) * (b - t)).also { cut.getPixels(it, 0, r - l, l, t, r - l, b - t) }
        return px.count { (it ushr 24) > 127 } / px.size.toFloat()
    }

    /** [photo] with the mask (a square grid stretched over it) as its alpha, edges following the photo. */
    fun compose(photo: Bitmap, mask: FloatArray): Bitmap? {
        val share = mask.count { it > 0.5f } / mask.size.toFloat()
        if (share < MIN_SHARE || share > MAX_SHARE) return null
        val side = kotlin.math.sqrt(mask.size.toFloat()).toInt()
        // the filter works at half size; the colours stay those of the full photo
        val w = photo.width / 2; val h = photo.height / 2
        if (w < 2 || h < 2) return null
        val half = Bitmap.createScaledBitmap(photo, w, h, true)
        val px = IntArray(w * h).also { half.getPixels(it, 0, w, 0, 0, w, h) }
        val guide = FloatArray(px.size) { val c = px[it]; (0.299f * ((c shr 16) and 0xFF) + 0.587f * ((c shr 8) and 0xFF) + 0.114f * (c and 0xFF)) / 255f }
        val coarse = FloatArray(px.size) { i ->
            val x = ((i % w + 0.5f) * side / w - 0.5f).coerceIn(0f, side - 1f)
            val y = ((i / w + 0.5f) * side / h - 0.5f).coerceIn(0f, side - 1f)
            val x0 = x.toInt(); val y0 = y.toInt(); val x1 = minOf(x0 + 1, side - 1); val y1 = minOf(y0 + 1, side - 1)
            val fx = x - x0; val fy = y - y0
            (mask[y0 * side + x0] * (1 - fx) + mask[y0 * side + x1] * fx) * (1 - fy) + (mask[y1 * side + x0] * (1 - fx) + mask[y1 * side + x1] * fx) * fy
        }
        val fine = guided(coarse, guide, w, h, maxOf(1, (maxOf(w, h) * GUIDE_RADIUS).toInt()), GUIDE_EPS)
        val alpha = IntArray(fine.size) {
            val t = ((fine[it] - EDGE_LOW) / (EDGE_HIGH - EDGE_LOW)).coerceIn(0f, 1f)
            (t * t * (3 - 2 * t) * 255).toInt() shl 24
        }
        val matte = Bitmap.createBitmap(alpha, w, h, Bitmap.Config.ARGB_8888)
        val out = photo.copy(Bitmap.Config.ARGB_8888, true)
        out.setHasAlpha(true)
        android.graphics.Canvas(out).drawBitmap(matte, null, android.graphics.Rect(0, 0, out.width, out.height),
            android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG).apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN) })
        return out
    }

    /** Guided filter (He et al.): [p] smoothed so that its edges fall where those of [guide] are. */
    fun guided(p: FloatArray, guide: FloatArray, w: Int, h: Int, r: Int, eps: Float): FloatArray {
        val meanI = box(guide, w, h, r)
        val meanP = box(p, w, h, r)
        val corrI = box(FloatArray(p.size) { guide[it] * guide[it] }, w, h, r)
        val corrIP = box(FloatArray(p.size) { guide[it] * p[it] }, w, h, r)
        val a = FloatArray(p.size) { (corrIP[it] - meanI[it] * meanP[it]) / (corrI[it] - meanI[it] * meanI[it] + eps) }
        val b = FloatArray(p.size) { meanP[it] - a[it] * meanI[it] }
        val meanA = box(a, w, h, r); val meanB = box(b, w, h, r)
        return FloatArray(p.size) { (meanA[it] * guide[it] + meanB[it]).coerceIn(0f, 1f) }
    }

    /** Mean over a (2r+1)² window, clipped at the edges, in linear time. */
    private fun box(src: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val rows = FloatArray(src.size)
        for (y in 0 until h) {
            var sum = 0f
            for (x in 0..minOf(r, w - 1)) sum += src[y * w + x]
            for (x in 0 until w) {
                rows[y * w + x] = sum / (minOf(x + r, w - 1) - maxOf(x - r, 0) + 1)
                if (x + r + 1 < w) sum += src[y * w + x + r + 1]
                if (x - r >= 0) sum -= src[y * w + x - r]
            }
        }
        val out = FloatArray(src.size)
        for (x in 0 until w) {
            var sum = 0f
            for (y in 0..minOf(r, h - 1)) sum += rows[y * w + x]
            for (y in 0 until h) {
                out[y * w + x] = sum / (minOf(y + r, h - 1) - maxOf(y - r, 0) + 1)
                if (y + r + 1 < h) sum += rows[(y + r + 1) * w + x]
                if (y - r >= 0) sum -= rows[(y - r) * w + x]
            }
        }
        return out
    }
}
