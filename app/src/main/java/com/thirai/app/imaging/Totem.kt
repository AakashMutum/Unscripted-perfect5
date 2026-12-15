package com.thirai.app.imaging

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Each family member owns a colour, a kolam and a two-note chime, so a shared phone shows whose dose it is without a name. */
enum class Totem(val argb: Int, val petals: Int, val lowHz: Double, val highHz: Double, val en: String, val ta: String) {
    LOTUS(0xFFC2185B.toInt(), 8, 523.25, 783.99, "Lotus", "தாமரை"),
    PEACOCK(0xFF00708A.toInt(), 6, 440.0, 659.25, "Peacock", "மயில்"),
    TURMERIC(0xFFE09B00.toInt(), 5, 587.33, 880.0, "Turmeric", "மஞ்சள்"),
    VERMILION(0xFFD9381E.toInt(), 4, 392.0, 587.33, "Vermilion", "குங்குமம்"),
    LEAF(0xFF2E7D32.toInt(), 3, 493.88, 739.99, "Leaf", "வாழை இலை"),
    INDIGO(0xFF4338A8.toInt(), 7, 349.23, 523.25, "Night", "இரவு வானம்");

    companion object { fun of(i: Int) = entries[Math.floorMod(i, entries.size)] }

    /** Kolam: one unbroken looping line around a ring of rice-flour dots. */
    fun drawKolam(c: Canvas, cx: Float, cy: Float, radius: Float, disc: Boolean = true) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        if (disc) {
            p.color = argb; c.drawCircle(cx, cy, radius, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = radius * 0.05f; p.color = IVORY
            c.drawCircle(cx, cy, radius * 0.91f, p)
        }
        p.style = Paint.Style.STROKE; p.strokeWidth = radius * 0.07f; p.strokeJoin = Paint.Join.ROUND
        p.color = if (disc) IVORY else argb
        val path = Path()
        val steps = 360
        for (i in 0..steps) {
            val t = 2 * PI * i / steps
            val r = radius * (0.50 + 0.26 * cos(petals * t))
            val a = t + 0.34 * sin(petals * t)
            val x = (cx + r * cos(a - PI / 2)).toFloat(); val y = (cy + r * sin(a - PI / 2)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close(); c.drawPath(path, p)
        p.style = Paint.Style.FILL
        c.drawCircle(cx, cy, radius * 0.09f, p)
        for (i in 0 until petals) {
            val a = 2 * PI * i / petals - PI / 2
            c.drawCircle((cx + radius * 0.52 * cos(a)).toFloat(), (cy + radius * 0.52 * sin(a)).toFloat(), radius * 0.07f, p)
        }
    }

    fun drawFrame(c: Canvas, w: Float, h: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val band = Path().apply {
            fillType = Path.FillType.EVEN_ODD
            addRect(0f, 0f, w, h, Path.Direction.CW)
            addRoundRect(RectF(34f, 34f, w - 34f, h - 34f), 64f, 64f, Path.Direction.CW)
        }
        c.drawPath(band, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb })
        p.color = IVORY; p.strokeWidth = 4f
        c.drawRoundRect(RectF(38f, 38f, w - 38f, h - 38f), 60f, 60f, p)
        val r = 74f; val m = 92f
        drawKolam(c, m, m, r); drawKolam(c, w - m, m, r); drawKolam(c, m, h - m, r); drawKolam(c, w - m, h - m, r)
    }
}

const val IVORY = 0xFFFAF8F5.toInt()
val TRANSPARENT = Color.TRANSPARENT
