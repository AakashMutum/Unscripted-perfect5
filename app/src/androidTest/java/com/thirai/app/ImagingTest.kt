package com.thirai.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.thirai.app.data.*
import com.thirai.app.imaging.*
import com.thirai.app.safety.*
import com.thirai.app.voice.VoiceLines
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ImagingTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val cat = DrugCatalog.fromJson(ctx.assets.open("drugs.json").bufferedReader().readText())
    private val pills = listOf("glimepiride_1", "losartan_25", "telmisartan_40", "metformin_500", "ramipril_5", "vitamin_d3_60000").map { PillCutout.extract(PillRenderer.photo(cat.get(it)!!)) }
    private fun save(b: Bitmap, n: String) = File(ctx.getExternalFilesDir(null), n).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    /** Every picture the app can draw must be read back as exactly the plan that made it. */
    @Test fun everySceneReadsBackExactly() {
        val bad = mutableListOf<String>(); var i = 0
        for (s in Slot.entries) for (m in Meal.entries) for (c in DualRead.VALID_COUNTS) for (f in Freq.entries) for (b in Badge.entries) {
            val pill = pills[i % pills.size].bitmap; val day = i % 7 + 1
            val png = ImageCompositor.render(StripSpec(pill, b, c, s, m, f, day, Totem.of(i)))
            val d = MirrorDecoder.read(png, VoiceLines.dose(m, c)).differences(b, c, s, m, f, day)
            if (d.isNotEmpty()) { bad += "$s $m $c $f $b pill${i % pills.size}: $d"; if (bad.size <= 3) save(png, "bad${bad.size}.png") }
            png.recycle(); i++
        }
        assertTrue("${bad.size}/$i failed\n" + bad.take(12).joinToString("\n"), bad.isEmpty())
    }
    @Test fun wrongScenesAreCaught() {
        fun spec(c: Float = 1f, s: Slot = Slot.NIGHT, m: Meal = Meal.AFTER_FOOD, f: Freq = Freq.WEEKLY, b: Badge = Badge.BLUE_CIRCLE) = StripSpec(pills[0].bitmap, b, c, s, m, f, 7, Totem.LOTUS)
        val say = VoiceLines.dose(Meal.AFTER_FOOD, 1f)
        for (wrong in listOf(spec(c = 0.5f), spec(c = 2f), spec(s = Slot.MORNING), spec(m = Meal.BEFORE_FOOD), spec(f = Freq.DAILY), spec(b = Badge.RED_SQUARE)))
            assertTrue(MirrorDecoder.read(ImageCompositor.render(wrong), say).differences(Badge.BLUE_CIRCLE, 1f, Slot.NIGHT, Meal.AFTER_FOOD, Freq.WEEKLY, 7).isNotEmpty())
        assertTrue(MirrorDecoder.read(ImageCompositor.render(spec()), VoiceLines.dose(Meal.BEFORE_FOOD, 1f)).differences(Badge.BLUE_CIRCLE, 1f, Slot.NIGHT, Meal.AFTER_FOOD, Freq.WEEKLY, 7).isNotEmpty())
    }
    @Test fun gateRejectsBlurAndGlare() {
        val sharp = PillRenderer.photo(cat.get("glimepiride_1")!!)
        assertEquals(QualityGate.check(sharp).toString(), QualityGate.Verdict.OK, QualityGate.check(sharp).verdict)
        val tiny = Bitmap.createScaledBitmap(sharp, 40, 40, true); val blur = Bitmap.createScaledBitmap(tiny, 900, 900, true)
        assertEquals(QualityGate.check(blur).toString(), QualityGate.Verdict.BLURRY, QualityGate.check(blur).verdict)
        val glare = sharp.copy(Bitmap.Config.ARGB_8888, true); Canvas(glare).drawCircle(450f, 450f, 170f, Paint().apply { color = Color.WHITE })
        assertEquals(QualityGate.Verdict.GLARE, QualityGate.check(glare).verdict)
    }
    @Test fun onlyTabletShapesAreCutOutCleanly() {
        for (d in cat.drugs) assertTrue(d.name, PillCutout.extract(PillRenderer.photo(d)).clean)
        val tilted = PillRenderer.photo(cat.get("telmisartan_40")!!); val turned = tilted.copy(Bitmap.Config.ARGB_8888, true)
        Canvas(turned).apply { drawColor(tilted.getPixel(5, 5)); rotate(40f, 450f, 450f); drawBitmap(tilted, 0f, 0f, null) }
        assertTrue(PillCutout.extract(turned).clean)
        val junk = Bitmap.createBitmap(900, 900, Bitmap.Config.ARGB_8888); val c = Canvas(junk); c.drawColor(Color.rgb(60, 60, 60)); val p = Paint().apply { color = Color.rgb(200, 150, 110) }
        c.drawRect(420f, 150f, 500f, 750f, p); c.drawRect(200f, 600f, 700f, 700f, p)
        assertFalse(PillCutout.extract(junk).clean)
    }
    @Test fun refillGuardSeesANewLook() {
        val d = cat.get("glimepiride_1")!!
        val old = PillCutout.extract(PillRenderer.photo(d)).look
        assertFalse(PillCutout.looksDifferent(old, PillCutout.extract(PillRenderer.photo(d)).look))
        assertTrue(PillCutout.looksDifferent(old, PillCutout.extract(PillRenderer.photo(d, true)).look))
    }
    @Test fun samplesForTheEye() {
        val specs = listOf(
            StripSpec(pills[0].bitmap, Badge.BLUE_CIRCLE, 1f, Slot.MORNING, Meal.BEFORE_FOOD, Freq.DAILY, 7, Totem.LOTUS),
            StripSpec(pills[5].bitmap, Badge.EMERALD_DIAMOND, 1f, Slot.AFTERNOON, Meal.AFTER_FOOD, Freq.WEEKLY, 7, Totem.PEACOCK),
            StripSpec(pills[0].bitmap, Badge.RED_SQUARE, 0.5f, Slot.NIGHT, Meal.AFTER_FOOD, Freq.DAILY, 7, Totem.INDIGO))
        val sheet = Bitmap.createBitmap(1620, 1200, Bitmap.Config.ARGB_8888); val c = Canvas(sheet)
        specs.forEachIndexed { i, s -> c.drawBitmap(Bitmap.createScaledBitmap(ImageCompositor.render(s), 540, 1200, true), i * 540f, 0f, null) }
        save(sheet, "sheet.png"); save(ImageCompositor.sticker(specs[1]), "sticker.png")
    }
}
