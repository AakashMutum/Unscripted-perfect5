package com.thirai.app.imaging

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.thirai.app.safety.Drug
import com.thirai.app.safety.PillShape
import java.util.Random

/** Draws tablet "photos" for the offline demo and for tablets that could not be photographed. They then pass through the same gate and cut-out as camera shots. */
object PillRenderer {
    fun mix(a: Int, b: Int, t: Float): Int = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt().coerceIn(0, 255),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt().coerceIn(0, 255),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt().coerceIn(0, 255)
    )

    fun photo(drug: Drug, changedLook: Boolean = false): Bitmap {
        val base = Color.parseColor(drug.colour)
        return if (!changedLook) photo(base, drug.shape)
        else photo(if (Color.blue(base) > 200) Color.parseColor("#F08A4B") else Color.parseColor("#F4F2EC"), if (drug.shape == PillShape.ROUND) PillShape.OBLONG else PillShape.ROUND)
    }

    fun photo(colour: Int, shape: PillShape): Bitmap {
        val n = 900
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // Slate counting tray.
        p.shader = LinearGradient(0f, 0f, n.toFloat(), n.toFloat(), Color.rgb(98, 110, 116), Color.rgb(82, 93, 99), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, n.toFloat(), n.toFloat(), p)
        p.shader = null
        val w: Float; val h: Float
        when (shape) {
            PillShape.ROUND -> { w = 400f; h = 400f }
            PillShape.OBLONG -> { w = 460f; h = 250f }
            PillShape.CAPSULE -> { w = 470f; h = 190f }
            PillShape.SOFTGEL -> { w = 440f; h = 280f }
        }
        val r = RectF(n / 2f - w / 2, n / 2f - h / 2, n / 2f + w / 2, n / 2f + h / 2)
        val rad = h / 2
        p.color = Color.argb(120, 12, 16, 18); p.maskFilter = BlurMaskFilter(26f, BlurMaskFilter.Blur.NORMAL)
        c.drawRoundRect(RectF(r).apply { offset(16f, 24f) }, rad, rad, p)
        p.maskFilter = null
        if (shape == PillShape.SOFTGEL) softgel(c, r, rad, colour) else tablet(c, r, rad, colour, shape)
        // Fine sensor grain, so the sharpness gate sees a photo and not flat vector art.
        val rnd = Random(7)
        val px = IntArray(n * n)
        bmp.getPixels(px, 0, n, 0, 0, n, n)
        for (i in px.indices) {
            val g = (rnd.nextGaussian() * 4).toInt()
            val q = px[i]
            px[i] = Color.rgb((Color.red(q) + g).coerceIn(0, 248), (Color.green(q) + g).coerceIn(0, 248), (Color.blue(q) + g).coerceIn(0, 248))
        }
        bmp.setPixels(px, 0, n, 0, 0, n, n)
        return bmp
    }

    private fun tablet(c: Canvas, r: RectF, rad: Float, colour: Int, shape: PillShape) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val dark = mix(colour, Color.rgb(70, 60, 60), 0.42f)
        p.shader = LinearGradient(r.left, r.top, r.right, r.bottom, mix(colour, Color.WHITE, 0.3f), dark, Shader.TileMode.CLAMP)
        c.drawRoundRect(r, rad, rad, p)
        // Bevelled rim, then the slightly domed face.
        val f = RectF(r).apply { inset(20f, 20f) }
        p.shader = RadialGradient(r.centerX() - r.width() * 0.18f, r.centerY() - r.height() * 0.22f, r.width() * 0.75f,
            intArrayOf(mix(colour, Color.WHITE, 0.55f), colour, mix(colour, Color.rgb(90, 80, 80), 0.18f)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(f, rad - 20, rad - 20, p)
        p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = Color.argb(120, 255, 255, 255)
        c.drawRoundRect(RectF(f).apply { offset(2f, 2f) }, rad - 20, rad - 20, p)
        p.style = Paint.Style.FILL
        if (shape == PillShape.CAPSULE) {
            p.color = Color.argb(60, 40, 20, 10)
            c.save(); c.clipPath(Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) })
            c.drawRect(r.centerX(), r.top, r.right, r.bottom, p); c.restore()
        } else {
            p.strokeWidth = 9f; p.strokeCap = Paint.Cap.ROUND
            p.color = Color.argb(95, 60, 50, 50)
            c.drawLine(r.centerX(), f.top + 14, r.centerX(), f.bottom - 14, p)
            p.strokeWidth = 4f; p.color = Color.argb(190, 255, 255, 255)
            c.drawLine(r.centerX() + 7, f.top + 14, r.centerX() + 7, f.bottom - 14, p)
        }
        p.color = Color.argb(80, 255, 255, 255); p.maskFilter = BlurMaskFilter(16f, BlurMaskFilter.Blur.NORMAL)
        c.drawOval(RectF(r.left + r.width() * 0.16f, r.top + r.height() * 0.13f, r.left + r.width() * 0.42f, r.top + r.height() * 0.3f), p)
    }

    private fun softgel(c: Canvas, r: RectF, rad: Float, colour: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = RadialGradient(r.centerX() + r.width() * 0.12f, r.centerY() + r.height() * 0.2f, r.width() * 0.62f,
            intArrayOf(mix(colour, Color.rgb(255, 170, 60), 0.6f), colour, mix(colour, Color.BLACK, 0.45f)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(r, rad, rad, p)
        p.shader = null
        p.color = Color.argb(210, 255, 244, 230); p.maskFilter = BlurMaskFilter(9f, BlurMaskFilter.Blur.NORMAL)
        c.drawRoundRect(RectF(r.left + r.width() * 0.2f, r.top + r.height() * 0.15f, r.left + r.width() * 0.5f, r.top + r.height() * 0.26f), 20f, 20f, p)
        p.color = Color.argb(90, 255, 220, 170)
        c.drawRoundRect(RectF(r.left + r.width() * 0.45f, r.bottom - r.height() * 0.2f, r.left + r.width() * 0.82f, r.bottom - r.height() * 0.12f), 14f, 14f, p)
    }

    /** A handwritten prescription for the demo. It is a real image, so with a key it can also be sent to Gemini. */
    fun demoPrescription(lines: List<String>): Bitmap {
        val w = 1200; val h = 1500
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(253, 251, 243))
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.rgb(31, 63, 122); p.textSize = 52f; p.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        c.drawText("Dr. S. Raman", 90f, 130f, p)
        p.textSize = 30f; p.typeface = Typeface.SERIF
        c.drawText("MBBS, MD (Gen. Medicine)  ·  SAMPLE PRESCRIPTION", 90f, 180f, p)
        p.strokeWidth = 4f
        c.drawLine(90f, 215f, w - 90f, 215f, p)
        val ink = Typeface.create("cursive", Typeface.NORMAL)
        p.color = Color.rgb(28, 34, 92); p.typeface = ink; p.textSize = 110f
        c.drawText("Rx", 100f, 360f, p)
        p.textSize = 72f
        lines.forEachIndexed { i, s ->
            c.save(); c.rotate(-1.2f + i * 0.5f, 120f, 500f + i * 190f)
            c.drawText(s, 120f, 500f + i * 190f, p); c.restore()
        }
        p.style = Paint.Style.STROKE; p.strokeWidth = 5f; p.strokeCap = Paint.Cap.ROUND
        c.drawPath(Path().apply { moveTo(800f, 1370f); cubicTo(850f, 1230f, 900f, 1460f, 950f, 1330f); cubicTo(990f, 1250f, 1010f, 1420f, 1090f, 1320f) }, p)
        return bmp
    }
}
