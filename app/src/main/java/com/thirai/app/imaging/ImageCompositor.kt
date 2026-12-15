package com.thirai.app.imaging

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import com.thirai.app.data.Badge
import com.thirai.app.data.Freq
import com.thirai.app.data.Meal
import com.thirai.app.data.Slot
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

data class StripSpec(
    val pill: Bitmap, val badge: Badge, val count: Float, val slot: Slot, val meal: Meal,
    val freq: Freq, val weekday: Int, val totem: Totem
)

/** Geometry shared by the painter, the karaoke glow and the mirror decoder. All in 1080 x 2400 space. */
object Layout {
    const val W = 1080
    const val H = 2400
    /** The top quarter stays clear for the system lock-screen clock. */
    val LEFT = RectF(60f, 690f, 482f, 1340f)
    val ARROW = RectF(490f, 945f, 590f, 1085f)
    val RIGHT = RectF(598f, 690f, 1020f, 1340f)
    val WEEK = RectF(270f, 1372f, 810f, 1452f)
    fun pillPanel(m: Meal) = if (m == Meal.BEFORE_FOOD) LEFT else RIGHT
    fun mealPanel(m: Meal) = if (m == Meal.BEFORE_FOOD) RIGHT else LEFT
    fun pillZone(panel: RectF) = RectF(panel.left + 12, panel.top + 12, panel.right - 12, panel.top + 415)
    fun badgeZone(panel: RectF) = RectF(panel.left + 12, panel.top + 432, panel.right - 12, panel.bottom - 12)
}

object ImageCompositor {
    private fun paint() = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    fun render(s: StripSpec): Bitmap {
        val bmp = Bitmap.createBitmap(Layout.W, Layout.H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        ambient(c, s.slot)
        panel(c, Layout.mealPanel(s.meal), s.slot) { r -> if (s.meal == Meal.BEFORE_FOOD) coveredMeal(c, r) else eatenMeal(c, r) }
        val pr = Layout.pillPanel(s.meal)
        panel(c, pr, s.slot) { r -> leaf(c, r, ribY = r.top + 424f) }
        pills(c, Layout.pillZone(pr), s.pill, s.count, s.slot)
        val bz = Layout.badgeZone(pr)
        badge(c, s.badge, bz.centerX(), bz.centerY(), 88f)
        arrow(c)
        if (s.freq == Freq.WEEKLY) weekBar(c, s.weekday)
        s.totem.drawFrame(c, Layout.W.toFloat(), Layout.H.toFloat())
        return bmp
    }

    /** What the lock screen shows between doses: the sky and whose phone moment it is, nothing to act on. */
    fun resting(slot: Slot, totem: Totem): Bitmap {
        val bmp = Bitmap.createBitmap(Layout.W, Layout.H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        ambient(c, slot)
        totem.drawKolam(c, Layout.W / 2f, 1100f, 190f)
        totem.drawFrame(c, Layout.W.toFloat(), Layout.H.toFloat())
        return bmp
    }

    // ---- Time of day -------------------------------------------------------------------------------------------

    private fun ambient(c: Canvas, slot: Slot) {
        val w = Layout.W.toFloat(); val h = Layout.H.toFloat(); val horizon = 1500f
        val p = paint()
        val sky = when (slot) {
            Slot.MORNING -> intArrayOf(Color.rgb(250, 190, 92), Color.rgb(255, 214, 138), Color.rgb(255, 236, 190))
            Slot.AFTERNOON -> intArrayOf(Color.rgb(56, 140, 214), Color.rgb(120, 190, 236), Color.rgb(206, 233, 246))
            Slot.NIGHT -> intArrayOf(Color.rgb(8, 11, 38), Color.rgb(20, 25, 72), Color.rgb(44, 46, 104))
        }
        p.shader = LinearGradient(0f, 0f, 0f, horizon, sky, null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, horizon, p)
        val water = when (slot) {
            Slot.MORNING -> intArrayOf(Color.rgb(240, 178, 96), Color.rgb(140, 84, 44))
            Slot.AFTERNOON -> intArrayOf(Color.rgb(96, 172, 200), Color.rgb(24, 92, 124))
            Slot.NIGHT -> intArrayOf(Color.rgb(28, 32, 84), Color.rgb(6, 8, 26))
        }
        p.shader = LinearGradient(0f, horizon, 0f, h, water, null, Shader.TileMode.CLAMP)
        c.drawRect(0f, horizon, w, h, p)

        val sx = if (slot == Slot.MORNING) 800f else 830f
        val sy = when (slot) { Slot.MORNING -> 540f; Slot.AFTERNOON -> 250f; Slot.NIGHT -> 300f }
        if (slot == Slot.NIGHT) {
            val rnd = Random(11)
            p.shader = null
            repeat(150) {
                p.color = Color.argb(110 + rnd.nextInt(145), 255, 250, 230)
                c.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * (horizon - 80), 1.4f + rnd.nextFloat() * 2.6f, p)
            }
        }
        val glow = if (slot == Slot.NIGHT) Color.argb(90, 190, 200, 255) else Color.argb(200, 255, 250, 214)
        p.shader = RadialGradient(sx, sy, 270f, glow, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawCircle(sx, sy, 270f, p)
        p.shader = null
        if (slot == Slot.NIGHT) {
            p.color = Color.rgb(255, 246, 208)
            val moon = Path().apply { addCircle(sx, sy, 66f, Path.Direction.CW) }
            moon.op(Path().apply { addCircle(sx - 34, sy - 18, 58f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
            c.drawPath(moon, p)
        } else {
            p.color = if (slot == Slot.MORNING) Color.rgb(255, 246, 214) else Color.rgb(255, 254, 240)
            c.drawCircle(sx, sy, if (slot == Slot.MORNING) 78f else 62f, p)
        }
        // Light laid on the water in broken bars.
        val rnd = Random(5)
        p.color = if (slot == Slot.NIGHT) Color.argb(70, 226, 230, 255) else Color.argb(95, 255, 248, 220)
        p.maskFilter = BlurMaskFilter(6f, BlurMaskFilter.Blur.NORMAL)
        var y = horizon + 26
        while (y < h) {
            val half = 34 + (y - horizon) * 0.10f + rnd.nextFloat() * 46
            c.drawRoundRect(RectF(sx - half, y, sx + half * (0.6f + rnd.nextFloat() * 0.5f), y + 11), 6f, 6f, p)
            y += 24 + rnd.nextFloat() * 26
        }
        p.maskFilter = null
        val palm = when (slot) {
            Slot.MORNING -> Color.rgb(96, 56, 26); Slot.AFTERNOON -> Color.rgb(26, 92, 66); Slot.NIGHT -> Color.rgb(3, 5, 20)
        }
        palm(c, 70f, horizon + 12, 1020f, 46f, palm, 1f)
        palm(c, 1040f, horizon + 8, 820f, -60f, palm, 0.85f)
        p.color = palm
        c.drawRect(0f, horizon - 5, w, horizon + 5, p)
    }

    private fun palm(c: Canvas, x: Float, base: Float, height: Float, lean: Float, colour: Int, scale: Float) {
        val p = paint().apply { color = colour; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeWidth = 24f * scale }
        val tx = x + lean; val ty = base - height
        c.drawPath(Path().apply { moveTo(x, base); quadTo(x - lean * 0.4f, base - height * 0.55f, tx, ty) }, p)
        for (i in 0 until 9) {
            val a = -PI + i * PI / 8
            val len = 250f * scale
            val ex = tx + (len * cos(a)).toFloat(); val ey = ty + (len * 0.55 * sin(a)).toFloat() + 110f * scale
            val mx = tx + (len * 0.55 * cos(a)).toFloat(); val my = ty + (len * 0.75 * sin(a)).toFloat() - 20f * scale
            p.strokeWidth = 6f * scale
            c.drawPath(Path().apply { moveTo(tx, ty); quadTo(mx, my, ex, ey) }, p)
            p.strokeWidth = 3.4f * scale
            for (k in 2..15) {
                val t = k / 15f
                val u = 1 - t
                val px = u * u * tx + 2 * u * t * mx + t * t * ex; val py = u * u * ty + 2 * u * t * my + t * t * ey
                val drop = 66f * scale * sin(PI * (0.15 + 0.8 * t)).toFloat()
                c.drawLine(px, py, px + (cos(a) * 16).toFloat(), py + drop, p)
            }
        }
    }

    /** Multiplies the scene by the light of the hour. */
    private fun light(slot: Slot, amount: Float): ColorMatrixColorFilter {
        val (r, g, b) = when (slot) {
            Slot.MORNING -> Triple(1.04f, 0.95f, 0.80f); Slot.AFTERNOON -> Triple(1.0f, 1.0f, 1.0f); Slot.NIGHT -> Triple(0.60f, 0.66f, 0.92f)
        }
        fun m(v: Float) = 1 + (v - 1) * amount
        return ColorMatrixColorFilter(floatArrayOf(m(r), 0f, 0f, 0f, 0f, 0f, m(g), 0f, 0f, 0f, 0f, 0f, m(b), 0f, 0f, 0f, 0f, 0f, 1f, 0f))
    }

    // ---- Panels ------------------------------------------------------------------------------------------------

    private fun panel(c: Canvas, r: RectF, slot: Slot, draw: (RectF) -> Unit) {
        val p = paint()
        p.color = Color.argb(130, 0, 0, 0); p.maskFilter = BlurMaskFilter(26f, BlurMaskFilter.Blur.NORMAL)
        c.drawRoundRect(RectF(r).apply { offset(0f, 14f) }, 46f, 46f, p)
        c.saveLayer(r, Paint().apply { colorFilter = light(slot, 1f) })
        c.clipPath(Path().apply { addRoundRect(r, 46f, 46f, Path.Direction.CW) })
        draw(r)
        c.restore()
        p.maskFilter = null; p.style = Paint.Style.STROKE; p.strokeWidth = 7f; p.color = Color.argb(235, 255, 253, 246)
        c.drawRoundRect(r, 46f, 46f, p)
    }

    private fun leaf(c: Canvas, r: RectF, ribY: Float) {
        val p = paint()
        p.shader = LinearGradient(r.left, r.top, r.right, r.bottom, intArrayOf(Color.rgb(62, 150, 66), Color.rgb(44, 128, 54), Color.rgb(32, 104, 46)), null, Shader.TileMode.CLAMP)
        c.drawRect(r, p)
        p.shader = null; p.strokeWidth = 2f
        var x = r.left - 260
        var i = 0
        while (x < r.right + 60) {
            p.color = if (i++ % 2 == 0) Color.argb(46, 150, 220, 120) else Color.argb(50, 8, 60, 20)
            c.drawLine(x, r.top, x + 70, ribY, p)
            c.drawLine(x + 70, ribY, x, r.bottom, p)
            x += 5.5f
        }
        p.shader = LinearGradient(0f, ribY - 13, 0f, ribY + 13, intArrayOf(Color.rgb(84, 160, 72), Color.rgb(132, 196, 96), Color.rgb(70, 140, 60)), null, Shader.TileMode.CLAMP)
        c.drawRect(r.left, ribY - 13, r.right, ribY + 13, p)
    }

    private fun rice(c: Canvas, cx: Float, cy: Float, sx: Float, sy: Float, n: Int, seed: Long) {
        val p = paint(); val rnd = Random(seed)
        repeat(n) {
            val x = cx + rnd.nextGaussian().toFloat().coerceIn(-2f, 2f) * sx
            val y = cy + rnd.nextGaussian().toFloat().coerceIn(-2f, 2f) * sy
            c.save(); c.rotate(rnd.nextFloat() * 180, x, y)
            p.color = Color.argb(70, 20, 40, 20)
            c.drawOval(RectF(x - 12, y - 3, x + 13, y + 9), p)
            val v = 226 + rnd.nextInt(28)
            p.color = Color.rgb(v, v, v - 10)
            c.drawOval(RectF(x - 12, y - 5, x + 12, y + 5), p)
            c.restore()
        }
    }

    private fun curryLeaf(c: Canvas, x: Float, y: Float, angle: Float, len: Float) {
        val p = paint().apply { color = Color.rgb(24, 78, 30) }
        c.save(); c.rotate(angle, x, y)
        c.drawPath(Path().apply { moveTo(x - len, y); quadTo(x, y - len * 0.42f, x + len, y); quadTo(x, y + len * 0.42f, x - len, y) }, p)
        p.color = Color.rgb(96, 160, 84); p.strokeWidth = 2f; c.drawLine(x - len, y, x + len, y, p)
        c.restore()
    }

    /** Food still under its steel cover: eating comes later. */
    private fun coveredMeal(c: Canvas, r: RectF) {
        leaf(c, r, r.bottom - 150)
        rice(c, r.centerX() - 60, r.centerY() + 150, 62f, 34f, 620, 3)
        val p = paint()
        p.shader = RadialGradient(r.centerX() + 96, r.centerY() + 178, 80f, intArrayOf(Color.rgb(226, 120, 44), Color.rgb(190, 78, 24), Color.rgb(140, 50, 16)), null, Shader.TileMode.CLAMP)
        c.drawOval(RectF(r.centerX() + 10, r.centerY() + 110, r.centerX() + 186, r.centerY() + 246), p)
        p.shader = null
        curryLeaf(c, r.centerX() + 110, r.centerY() + 214, -20f, 26f)
        val cx = r.centerX(); val cy = r.centerY() - 52; val rad = 182f
        p.color = Color.argb(150, 6, 30, 10); p.maskFilter = BlurMaskFilter(24f, BlurMaskFilter.Blur.NORMAL)
        c.drawCircle(cx + 8, cy + 26, rad, p)
        p.maskFilter = null; p.color = Color.BLACK
        val steel = intArrayOf(Color.rgb(246, 247, 249), Color.rgb(150, 155, 162), Color.rgb(232, 234, 238), Color.rgb(128, 133, 140), Color.rgb(242, 244, 246), Color.rgb(160, 165, 172), Color.rgb(246, 247, 249))
        p.shader = SweepGradient(cx, cy, steel, null); c.drawCircle(cx, cy, rad, p)
        p.shader = RadialGradient(cx - 50, cy - 66, rad * 1.25f, intArrayOf(Color.argb(170, 255, 255, 255), Color.argb(0, 255, 255, 255), Color.argb(120, 30, 34, 40)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, rad - 16, p)
        p.shader = null; p.style = Paint.Style.STROKE
        for (k in 0 until 7) { p.strokeWidth = 1.6f; p.color = Color.argb(46, 40, 44, 52); c.drawCircle(cx, cy, 60f + k * 17, p) }
        p.strokeWidth = 5f; p.color = Color.argb(200, 252, 252, 254); c.drawCircle(cx, cy, rad - 15, p)
        p.style = Paint.Style.FILL
        p.color = Color.argb(140, 20, 22, 26); p.maskFilter = BlurMaskFilter(12f, BlurMaskFilter.Blur.NORMAL); c.drawCircle(cx + 8, cy + 14, 40f, p)
        p.maskFilter = null; p.color = Color.BLACK
        p.shader = RadialGradient(cx - 12, cy - 14, 46f, Color.rgb(160, 104, 60), Color.rgb(70, 38, 18), Shader.TileMode.CLAMP); c.drawCircle(cx, cy, 38f, p)
    }

    /** Scattered grains and a wiped smear of sambar: eating is finished. */
    private fun eatenMeal(c: Canvas, r: RectF) {
        leaf(c, r, r.centerY())
        val p = paint()
        p.shader = RadialGradient(r.centerX() - 30, r.centerY() - 70, 190f, Color.rgb(214, 104, 34), Color.rgb(168, 66, 20), Shader.TileMode.CLAMP)
        val x = r.centerX(); val y = r.centerY()
        c.drawPath(Path().apply {
            moveTo(x - 150, y - 60); cubicTo(x - 160, y - 170, x - 30, y - 190, x + 10, y - 130); cubicTo(x + 60, y - 100, x + 140, y - 160, x + 150, y - 90)
            cubicTo(x + 155, y - 40, x + 50, y - 60, x + 10, y - 20); cubicTo(x - 30, y + 30, x - 130, y + 20, x - 150, y - 60)
        }, p)
        c.drawOval(RectF(x + 40, y + 120, x + 130, y + 176), p)
        c.drawOval(RectF(x - 150, y + 170, x - 112, y + 196), p)
        p.shader = null
        // Finger strokes wiped through the gravy.
        p.style = Paint.Style.STROKE; p.strokeWidth = 12f; p.strokeCap = Paint.Cap.ROUND; p.color = Color.rgb(52, 134, 58)
        for (k in 0..2) c.drawPath(Path().apply { moveTo(x - 110f, y - 110f + k * 28); quadTo(x - 20, y - 140f + k * 28, x + 70, y - 96f + k * 26) }, p)
        p.style = Paint.Style.FILL
        rice(c, x - 20, y + 10, 82f, 96f, 74, 9)
        curryLeaf(c, x + 96, y + 40, 35f, 30f); curryLeaf(c, x - 110, y + 110, -50f, 26f)
        p.color = Color.rgb(170, 28, 22)
        c.drawOval(RectF(x - 60, y + 190, x + 8, y + 206), p)
    }

    // ---- Tablets -----------------------------------------------------------------------------------------------

    private fun pills(c: Canvas, zone: RectF, pill: Bitmap, count: Float, slot: Slot) {
        val whole = count.toInt(); val half = count - whole >= 0.49f
        val n = whole + if (half) 1 else 0
        val cellH = zone.height() / n
        val box = if (n == 1) 290f else 178f
        for (i in 0 until n) {
            val cy = zone.top + cellH * (i + 0.5f)
            val img = if (half && i == n - 1) bisect(pill) else pill
            // A half is drawn at the same scale as the whole tablet it was cut from.
            val k = min(box / pill.width, box / pill.height)
            val w = img.width * k; val h = img.height * k
            dropPill(c, img, RectF(zone.centerX() - w / 2, cy - h / 2, zone.centerX() + w / 2, cy + h / 2), slot)
        }
    }

    private fun dropPill(c: Canvas, pill: Bitmap, dst: RectF, slot: Slot) {
        val p = paint()
        val off = IntArray(2)
        val sh = pill.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(22f, BlurMaskFilter.Blur.NORMAL) }, off)
        val k = dst.width() / pill.width
        p.color = Color.argb(150, 4, 26, 8)
        c.drawBitmap(sh, null, RectF(dst.left + off[0] * k + 8, dst.top + off[1] * k + 18, dst.left + (off[0] + sh.width) * k + 8, dst.top + (off[1] + sh.height) * k + 18), p)
        c.drawBitmap(pill, null, dst, paint().apply { colorFilter = light(slot, 0.3f) })
    }

    /** Cuts the tablet photo down the middle with a small saw-tooth edge and a pale chalk face on the cut. */
    fun bisect(pill: Bitmap): Bitmap {
        val w = pill.width; val h = pill.height
        val tooth = h / 46f; val depth = w * 0.009f; val mid = w / 2f
        val edge = Path().apply {
            moveTo(0f, 0f); lineTo(mid, 0f)
            var y = 0f; var out = true
            while (y < h) { y += tooth; lineTo(mid + if (out) depth else -depth, min(y, h.toFloat())); out = !out }
            lineTo(0f, h.toFloat()); close()
        }
        val out = Bitmap.createBitmap((mid + depth + 1).toInt().coerceAtMost(w), h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawPath(edge, paint())
        c.drawBitmap(pill, 0f, 0f, paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN) })
        c.drawPath(edge, paint().apply {
            style = Paint.Style.STROKE; strokeWidth = w * 0.022f; color = Color.argb(150, 255, 255, 250)
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        })
        return out
    }

    // ---- Signs -------------------------------------------------------------------------------------------------

    fun badge(c: Canvas, b: Badge, cx: Float, cy: Float, r: Float, shadow: Boolean = true) {
        fun shape(k: Float): Path = Path().apply {
            when (b) {
                Badge.BLUE_CIRCLE -> addCircle(cx, cy, r * k * 0.92f, Path.Direction.CW)
                Badge.RED_SQUARE -> { val s = r * k * 0.80f; addRoundRect(RectF(cx - s, cy - s, cx + s, cy + s), s * 0.12f, s * 0.12f, Path.Direction.CW) }
                Badge.YELLOW_TRIANGLE -> { moveTo(cx, cy - r * k); lineTo(cx + r * k, cy + r * k * 0.78f); lineTo(cx - r * k, cy + r * k * 0.78f); close() }
                Badge.EMERALD_DIAMOND -> { moveTo(cx, cy - r * k); lineTo(cx + r * k, cy); lineTo(cx, cy + r * k); lineTo(cx - r * k, cy); close() }
                Badge.VIOLET_HEXAGON -> { for (i in 0 until 6) { val a = PI / 3 * i; val x = (cx + r * k * 0.95 * cos(a)).toFloat(); val y = (cy + r * k * 0.95 * sin(a)).toFloat(); if (i == 0) moveTo(x, y) else lineTo(x, y) }; close() }
            }
        }
        val p = paint()
        val rim = paint().apply { color = Color.WHITE; style = Paint.Style.FILL_AND_STROKE; strokeWidth = r * 0.26f; strokeJoin = Paint.Join.ROUND }
        if (shadow) {
            p.color = Color.argb(120, 0, 20, 0); p.maskFilter = BlurMaskFilter(r * 0.16f, BlurMaskFilter.Blur.NORMAL)
            c.save(); c.translate(0f, r * 0.14f); c.drawPath(shape(0.98f), p); c.restore(); p.maskFilter = null
        }
        c.drawPath(shape(0.86f), rim)
        p.color = b.argb
        c.drawPath(shape(0.86f), p)
    }

    private fun arrow(c: Canvas) {
        val a = Layout.ARROW; val y = a.centerY()
        val path = Path().apply {
            moveTo(a.left, y - 20); lineTo(a.left + 46, y - 20); lineTo(a.left + 46, y - 56); lineTo(a.right, y)
            lineTo(a.left + 46, y + 56); lineTo(a.left + 46, y + 20); lineTo(a.left, y + 20); close()
        }
        val p = paint().apply { strokeJoin = Paint.Join.ROUND; style = Paint.Style.FILL_AND_STROKE; strokeWidth = 18f; color = Color.WHITE }
        c.drawPath(path, p)
        p.strokeWidth = 4f; p.color = Color.rgb(217, 56, 30)
        c.drawPath(path, p)
    }

    private fun weekBar(c: Canvas, weekday: Int) {
        val r = Layout.WEEK; val p = paint()
        p.color = Color.rgb(24, 30, 28); c.drawRoundRect(r, 40f, 40f, p)
        for (i in 0 until 7) {
            val x = r.left + 48 + i * (r.width() - 96) / 6
            val on = i == weekday - 1
            p.color = if (on) Color.rgb(255, 92, 40) else Color.rgb(188, 206, 190)
            c.drawCircle(x, r.centerY(), if (on) 27f else 17f, p)
        }
    }

    // ---- Blister sticker ---------------------------------------------------------------------------------------

    /** Print-ready wordless sticker for the foil: badge, count, time of day and food order. */
    fun sticker(s: StripSpec): Bitmap {
        val bmp = Bitmap.createBitmap(1200, 600, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); val p = paint()
        c.drawColor(Color.WHITE)
        p.style = Paint.Style.STROKE; p.strokeWidth = 26f; p.color = s.totem.argb
        c.drawRoundRect(RectF(20f, 20f, 1180f, 580f), 60f, 60f, p)
        p.style = Paint.Style.FILL
        badge(c, s.badge, 210f, 300f, 130f, false)
        val strip = render(s)
        fun copy(src: RectF, dst: RectF) {
            c.save(); c.clipPath(Path().apply { addRoundRect(dst, 36f, 36f, Path.Direction.CW) })
            c.drawBitmap(strip, android.graphics.Rect(src.left.toInt(), src.top.toInt(), src.right.toInt(), src.bottom.toInt()), dst, paint()); c.restore()
        }
        fun square(r: RectF, dy: Float) = RectF(r.left + 8, r.top + dy, r.right - 8, r.top + dy + r.width() - 16)
        fun src(r: RectF, pill: Boolean) = square(r, if (pill) 8f else 60f)
        copy(src(Layout.LEFT, s.meal == Meal.BEFORE_FOOD), RectF(390f, 80f, 620f, 310f))
        copy(Layout.ARROW, RectF(640f, 130f, 730f, 256f))
        copy(src(Layout.RIGHT, s.meal == Meal.AFTER_FOOD), RectF(750f, 80f, 980f, 310f))
        // Sun up, sun high, moon: the active one is large and coloured.
        Slot.entries.forEachIndexed { i, slot ->
            val x = 470f + i * 215f; val y = 450f; val on = slot == s.slot
            p.color = if (on) Color.rgb(26, 66, 50) else Color.rgb(226, 226, 220)
            c.drawCircle(x, y, if (on) 82f else 52f, p)
            p.color = if (on) Color.rgb(255, 205, 80) else Color.rgb(176, 176, 170)
            val k = if (on) 1f else 0.62f
            when (slot) {
                Slot.MORNING -> { c.save(); c.clipRect(x - 80, y - 80, x + 80, y + 14 * k); c.drawCircle(x, y + 12 * k, 38 * k, p); c.restore(); c.drawRoundRect(RectF(x - 52 * k, y + 16 * k, x + 52 * k, y + 26 * k), 5f, 5f, p) }
                Slot.AFTERNOON -> { c.drawCircle(x, y, 28 * k, p); p.strokeWidth = 8 * k; p.strokeCap = Paint.Cap.ROUND; for (a in 0 until 8) { val t = a * PI / 4; c.drawLine((x + 40 * k * cos(t)).toFloat(), (y + 40 * k * sin(t)).toFloat(), (x + 54 * k * cos(t)).toFloat(), (y + 54 * k * sin(t)).toFloat(), p) } }
                Slot.NIGHT -> { val m = Path().apply { addCircle(x, y, 42 * k, Path.Direction.CW) }; m.op(Path().apply { addCircle(x + 22 * k, y - 12 * k, 36 * k, Path.Direction.CW) }, Path.Op.DIFFERENCE); c.drawPath(m, p) }
            }
        }
        if (s.freq == Freq.WEEKLY) for (i in 0 until 7) {
            p.color = if (i == s.weekday - 1) Color.rgb(255, 92, 40) else Color.rgb(200, 206, 200)
            c.drawCircle(1080f, 110f + i * 63f, if (i == s.weekday - 1) 24f else 15f, p)
        }
        return bmp
    }
}
