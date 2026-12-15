package com.thirai.app.imaging

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** [clean] is false when no tablet-shaped outline was found and the plain oval had to be used. */
data class Cutout(val bitmap: Bitmap, val look: String, val clean: Boolean)

/**
 * Deterministic cut-out. The tablet is separated from the plain counter by colour distance inside the centre oval.
 * When that is not convincing (white tablet on white paper, busy foil) it falls back to the feathered oval itself.
 */
object PillCutout {
    private const val N = 480

    fun extract(crop: Bitmap): Cutout {
        val src = Bitmap.createScaledBitmap(crop, N, N, true).copy(Bitmap.Config.ARGB_8888, false)
        val px = IntArray(N * N)
        src.getPixels(px, 0, N, 0, 0, N, N)
        val mask = segment(px)
        val out = if (mask != null) applyMask(px, mask) else oval(src)
        val trimmed = trim(out)
        return Cutout(trimmed, signature(trimmed), mask != null)
    }

    private fun segment(px: IntArray): BooleanArray? {
        val ring = ArrayList<Int>()
        for (y in 0 until N step 3) for (x in 0 until N step 3) if (r2(x, y, 0.47) > 1) ring += px[y * N + x]
        fun med(f: (Int) -> Int) = ring.map(f).sorted()[ring.size / 2]
        val br = med(Color::red); val bg = med(Color::green); val bb = med(Color::blue)
        val bl = (br + bg + bb) / 3.0
        val fg = BooleanArray(N * N) {
            val c = px[it]
            val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
            val l = (r + g + b) / 3.0
            val dist = sqrt(((r - br) * (r - br) + (g - bg) * (g - bg) + (b - bb) * (b - bb)).toDouble())
            // A shadow keeps the counter's hue and only gets darker.
            val k = l / max(bl, 1.0)
            val shadow = k in 0.35..0.99 && abs(r - br * k) < 14 && abs(g - bg * k) < 14 && abs(b - bb * k) < 14
            dist > 26 && !shadow && r2(it % N, it / N, 0.5) <= 1
        }
        val blob = largestBlob(fg) ?: return null
        fillHoles(blob)
        val share = blob.count { it } / (Math.PI * 0.25 * N * N)
        if (share !in 0.08..0.93) return null
        var sx = 0L; var sy = 0L; var n = 0
        for (i in blob.indices) if (blob[i]) { sx += i % N; sy += i / N; n++ }
        val off = max(abs(sx / n - N / 2), abs(sy / n - N / 2))
        return blob.takeIf { off < N * 0.2 && ovalness(blob, sx.toDouble() / n, sy.toDouble() / n, n) > 0.93 }
    }

    /** 1.0 for any ellipse at any angle, about 0.97 for long tablets, clearly less for hands, foil edges or furniture. */
    private fun ovalness(m: BooleanArray, cx: Double, cy: Double, n: Int): Double {
        var xx = 0.0; var yy = 0.0; var xy = 0.0
        for (i in m.indices) if (m[i]) { val dx = i % N - cx; val dy = i / N - cy; xx += dx * dx; yy += dy * dy; xy += dx * dy }
        return n / (4 * Math.PI * sqrt((xx / n) * (yy / n) - (xy / n) * (xy / n)))
    }

    private fun r2(x: Int, y: Int, radius: Double): Double {
        val dx = (x - N / 2.0) / (N * radius); val dy = (y - N / 2.0) / (N * radius)
        return dx * dx + dy * dy
    }

    private fun largestBlob(fg: BooleanArray): BooleanArray? {
        val label = IntArray(fg.size)
        val stack = IntArray(fg.size)
        var best = 0; var bestSize = 0; var next = 0
        for (s in fg.indices) {
            if (!fg[s] || label[s] != 0) continue
            next++
            var top = 0; var size = 0
            stack[top++] = s; label[s] = next
            while (top > 0) {
                val i = stack[--top]; size++
                val x = i % N
                for (j in intArrayOf(if (x > 0) i - 1 else -1, if (x < N - 1) i + 1 else -1, i - N, i + N))
                    if (j in fg.indices && fg[j] && label[j] == 0) { label[j] = next; stack[top++] = j }
            }
            if (size > bestSize) { bestSize = size; best = next }
        }
        return if (best == 0) null else BooleanArray(fg.size) { label[it] == best }
    }

    private fun fillHoles(m: BooleanArray) {
        val outside = BooleanArray(m.size)
        val stack = IntArray(m.size)
        var top = 0
        fun push(i: Int) { if (!m[i] && !outside[i]) { outside[i] = true; stack[top++] = i } }
        for (k in 0 until N) { push(k); push((N - 1) * N + k); push(k * N); push(k * N + N - 1) }
        while (top > 0) {
            val i = stack[--top]; val x = i % N
            if (x > 0) push(i - 1)
            if (x < N - 1) push(i + 1)
            if (i >= N) push(i - N)
            if (i < m.size - N) push(i + N)
        }
        for (i in m.indices) if (!outside[i]) m[i] = true
    }

    private fun applyMask(px: IntArray, mask: BooleanArray): Bitmap {
        // Integral image gives a cheap box blur; thresholding the blur smooths the outline and leaves a soft edge.
        val r = 4
        val sum = IntArray((N + 1) * (N + 1))
        for (y in 0 until N) for (x in 0 until N)
            sum[(y + 1) * (N + 1) + x + 1] = (if (mask[y * N + x]) 1 else 0) + sum[y * (N + 1) + x + 1] + sum[(y + 1) * (N + 1) + x] - sum[y * (N + 1) + x]
        val out = IntArray(px.size)
        for (y in 0 until N) for (x in 0 until N) {
            val x0 = max(0, x - r); val y0 = max(0, y - r); val x1 = minOf(N, x + r + 1); val y1 = minOf(N, y + r + 1)
            val c = sum[y1 * (N + 1) + x1] - sum[y0 * (N + 1) + x1] - sum[y1 * (N + 1) + x0] + sum[y0 * (N + 1) + x0]
            val cover = c.toFloat() / ((x1 - x0) * (y1 - y0))
            val a = ((cover - 0.5f) / 0.35f).coerceIn(0f, 1f)
            out[y * N + x] = (px[y * N + x] and 0x00FFFFFF) or ((a * 255).toInt() shl 24)
        }
        return Bitmap.createBitmap(out, N, N, Bitmap.Config.ARGB_8888)
    }

    private fun oval(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(N, N, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawBitmap(src, 0f, 0f, null)
        c.drawRect(0f, 0f, N.toFloat(), N.toFloat(), Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            shader = RadialGradient(N / 2f, N / 2f, N * 0.42f, intArrayOf(Color.BLACK, Color.BLACK, Color.TRANSPARENT), floatArrayOf(0f, 0.95f, 1f), Shader.TileMode.CLAMP)
        })
        return out
    }

    private fun trim(b: Bitmap): Bitmap {
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        var l = b.width; var t = b.height; var r = 0; var bt = 0
        for (i in px.indices) if (Color.alpha(px[i]) > 20) {
            val x = i % b.width; val y = i / b.width
            if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > bt) bt = y
        }
        return if (r <= l || bt <= t) b else Bitmap.createBitmap(b, l, t, r - l + 1, bt - t + 1)
    }

    /** "r,g,b,aspect" of the tablet core: enough to notice a new maker's colour or shape at refill time. */
    private fun signature(b: Bitmap): String {
        var r = 0L; var g = 0L; var bl = 0L; var n = 0
        for (y in 0 until b.height step 4) for (x in 0 until b.width step 4) {
            val c = b.getPixel(x, y)
            if (Color.alpha(c) > 240) { r += Color.red(c); g += Color.green(c); bl += Color.blue(c); n++ }
        }
        if (n == 0) return ""
        return String.format(Locale.US, "%d,%d,%d,%.2f", r / n, g / n, bl / n, b.width.toFloat() / b.height)
    }

    fun looksDifferent(a: String, b: String): Boolean {
        val x = a.split(",").mapNotNull { it.toDoubleOrNull() }
        val y = b.split(",").mapNotNull { it.toDoubleOrNull() }
        if (x.size != 4 || y.size != 4) return false
        val colour = sqrt((0..2).sumOf { (x[it] - y[it]) * (x[it] - y[it]) })
        // Long tablets may be photographed at any angle, so compare elongation, not orientation.
        fun e(v: Double) = max(v, 1 / max(v, 0.01))
        return colour > 45 || abs(e(x[3]) - e(y[3])) > 0.35
    }
}
