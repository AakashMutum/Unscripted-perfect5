package com.thirai.app.imaging

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import com.thirai.app.data.Badge
import com.thirai.app.data.Freq
import com.thirai.app.data.Meal
import com.thirai.app.data.Slot
import com.thirai.app.voice.VoiceLines
import kotlin.math.abs

/** What a reader who has never seen the prescription understood from the picture and the spoken line. */
data class MirrorReading(val badge: Badge?, val count: Float?, val slot: Slot?, val meal: Meal?, val freq: Freq?, val weekday: Int?) {
    fun differences(badge: Badge, count: Float, slot: Slot, meal: Meal, freq: Freq, weekday: Int): List<String> = buildList {
        if (this@MirrorReading.badge != badge) add("badge: saw ${this@MirrorReading.badge ?: "nothing"}, signed $badge")
        if (this@MirrorReading.count == null || abs(this@MirrorReading.count - count) > 0.01f) add("count: saw ${this@MirrorReading.count ?: "nothing"}, signed $count")
        if (this@MirrorReading.slot != slot) add("time: saw ${this@MirrorReading.slot ?: "nothing"}, signed $slot")
        if (this@MirrorReading.meal != meal) add("food: saw ${this@MirrorReading.meal ?: "a conflict"}, signed $meal")
        if (this@MirrorReading.freq != freq) add("frequency: saw ${this@MirrorReading.freq ?: "nothing"}, signed $freq")
        if (freq == Freq.WEEKLY && this@MirrorReading.freq == Freq.WEEKLY && this@MirrorReading.weekday != weekday) add("weekday: saw ${this@MirrorReading.weekday}, signed $weekday")
    }
}

/**
 * Offline blind reader. It is given only the finished PNG and the spoken sentence, and works from pixels,
 * so a strip painted wrongly is caught even in airplane mode. Anything it cannot read stays null and fails the check.
 */
object MirrorDecoder {
    fun read(png: Bitmap, speech: String): MirrorReading {
        val b = if (png.width == Layout.W && png.height == Layout.H) png else Bitmap.createScaledBitmap(png, Layout.W, Layout.H, true)
        val left = badgeIn(b, Layout.badgeZone(Layout.LEFT)); val right = badgeIn(b, Layout.badgeZone(Layout.RIGHT))
        val order = when {
            left != null && right == null -> Meal.BEFORE_FOOD
            right != null && left == null -> Meal.AFTER_FOOD
            else -> null
        }
        val food = order?.let { foodIn(b, Layout.mealPanel(it)) }
        val spoken = VoiceLines.parse(speech)
        val meal = order?.takeIf { it == food && it == spoken?.first }
        val seen = order?.let { countIn(b, Layout.pillZone(Layout.pillPanel(it))) }
        val count = seen?.takeIf { it == spoken?.second }
        val week = weekIn(b)
        return MirrorReading(left ?: right, count, slotOf(b), meal, if (week == null) Freq.DAILY else Freq.WEEKLY, week?.takeIf { it > 0 })
    }

    private fun slotOf(b: Bitmap): Slot? {
        var r = 0L; var g = 0L; var bl = 0L; var n = 0
        for (y in 180 until 460 step 6) for (x in 330 until 620 step 6) { val c = b.getPixel(x, y); r += Color.red(c); g += Color.green(c); bl += Color.blue(c); n++ }
        val red = r / n; val blue = bl / n; val lum = (r + g + bl) / (3 * n)
        return when { lum < 75 -> Slot.NIGHT; red > blue + 30 -> Slot.MORNING; blue > red + 20 -> Slot.AFTERNOON; else -> null }
    }

    /** Sticker colour decides, and its outline must agree: a blue square is not a blue circle. */
    private fun badgeIn(b: Bitmap, z: RectF): Badge? {
        val best = Badge.entries.map { badge ->
            var n = 0; var l = 9999; var t = 9999; var r = -1; var bt = -1
            for (y in z.top.toInt() until z.bottom.toInt() step 2) for (x in z.left.toInt() until z.right.toInt() step 2) {
                if (dist(b.getPixel(x, y), badge.argb) < 30) { n++; if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > bt) bt = y }
            }
            Triple(badge, n, if (r > l && bt > t) n * 4.0 / ((r - l + 2) * (bt - t + 2)) else 0.0)
        }.maxBy { it.second }
        if (best.second < 1200) return null
        val ok = when (best.first) {
            Badge.BLUE_CIRCLE -> best.third in 0.70..0.86
            Badge.RED_SQUARE -> best.third > 0.92
            Badge.YELLOW_TRIANGLE, Badge.EMERALD_DIAMOND -> best.third in 0.42..0.60
            Badge.VIOLET_HEXAGON -> best.third in 0.66..0.84
        }
        return best.first.takeIf { ok }
    }

    private fun dist(a: Int, b: Int) = maxOf(abs(Color.red(a) - Color.red(b)), abs(Color.green(a) - Color.green(b)), abs(Color.blue(a) - Color.blue(b)))

    private fun isLeaf(c: Int) = Color.green(c) > 1.28 * Color.red(c) && Color.green(c) > 1.28 * Color.blue(c)

    /** A steel cover is a large grey area; a finished leaf has orange gravy and only loose grains. */
    private fun foodIn(b: Bitmap, r: RectF): Meal? {
        var grey = 0; var orange = 0; var n = 0
        for (y in r.top.toInt() + 12 until r.bottom.toInt() - 12 step 4) for (x in r.left.toInt() + 12 until r.right.toInt() - 12 step 4) {
            val c = b.getPixel(x, y); n++
            if (isLeaf(c)) continue
            if (Color.red(c) > 1.6 * Color.green(c) && Color.red(c) > 1.4 * Color.blue(c)) orange++ else grey++
        }
        return when { grey > 0.28 * n -> Meal.BEFORE_FOOD; grey < 0.20 * n && orange > 0.04 * n -> Meal.AFTER_FOOD; else -> null }
    }

    /** Counts separate tablets; one whose right side is a tall straight cut counts as half. */
    private fun countIn(b: Bitmap, z: RectF): Float? {
        val step = 2
        val w = (z.width() / step).toInt(); val h = (z.height() / step).toInt()
        val fg = BooleanArray(w * h) { !isLeaf(b.getPixel(z.left.toInt() + it % w * step, z.top.toInt() + it / w * step)) }
        val seen = BooleanArray(fg.size); val stack = IntArray(fg.size)
        var total = 0f
        for (s in fg.indices) {
            if (!fg[s] || seen[s]) continue
            var top = 0; stack[top++] = s; seen[s] = true
            var size = 0; var l = w; var r = 0
            val colMin = IntArray(w) { h }; val colMax = IntArray(w) { -1 }
            while (top > 0) {
                val i = stack[--top]; size++
                val x = i % w; val y = i / w
                if (x < l) l = x; if (x > r) r = x
                if (y < colMin[x]) colMin[x] = y; if (y > colMax[x]) colMax[x] = y
                if (x > 0 && fg[i - 1] && !seen[i - 1]) { seen[i - 1] = true; stack[top++] = i - 1 }
                if (x < w - 1 && fg[i + 1] && !seen[i + 1]) { seen[i + 1] = true; stack[top++] = i + 1 }
                if (y > 0 && fg[i - w] && !seen[i - w]) { seen[i - w] = true; stack[top++] = i - w }
                if (y < h - 1 && fg[i + w] && !seen[i + w]) { seen[i + w] = true; stack[top++] = i + w }
            }
            if (size < 500) continue
            val inset = ((r - l) * 0.07f).toInt().coerceAtLeast(1)
            val lh = colMax[l + inset] - colMin[l + inset]; val rh = colMax[r - inset] - colMin[r - inset]
            total += if (rh > lh * 1.45f) 0.5f else 1f
        }
        return total.takeIf { it > 0 }
    }

    /** null = no week bar, 0 = a bar with no day lit, 1..7 = the lit day. */
    private fun weekIn(b: Bitmap): Int? {
        val r = Layout.WEEK; val y = r.centerY().toInt()
        var dark = 0
        val xs = (0 until 7).map { (r.left + 48 + it * (r.width() - 96) / 6).toInt() }
        for (i in 0 until 6) if (dist(b.getPixel((xs[i] + xs[i + 1]) / 2, y), Color.rgb(24, 30, 28)) < 14) dark++
        if (dark < 5) return null
        return xs.indexOfFirst { dist(b.getPixel(it, y), Color.rgb(255, 92, 40)) < 30 } + 1
    }
}
