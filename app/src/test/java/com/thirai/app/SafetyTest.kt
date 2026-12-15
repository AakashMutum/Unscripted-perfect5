package com.thirai.app

import com.thirai.app.alarm.Schedule
import com.thirai.app.data.*
import com.thirai.app.safety.*
import com.thirai.app.voice.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId

class SafetyTest {
    private val cat = DrugCatalog.fromJson(File("src/main/assets/drugs.json").readText())
    private fun id(s: String) = cat.match(s)?.drug?.id

    @Test fun handwritingMapsToTheRightDrug() {
        assertEquals("glimepiride_1", id("T. Glimi 1"))
        assertEquals("telmisartan_40", id("T. Telma 40"))
        assertEquals("telmisartan_40", id("T. Tazloc 40"))
        assertEquals("metoprolol_25", id("T. Metoprolol 25"))
        assertEquals("vitamin_d3_60000", id("Cap. D3 60K"))
        assertEquals("vitamin_d3_60000", id("Vitamin D3 60,000 IU"))
        assertEquals("metformin_500", id("Tab Metformin 500mg"))
        assertEquals("amlodipine_5", id("T. Amlo 5"))
        assertEquals("atorvastatin_10", id("T.Atorva 10"))
        assertEquals("telma_am", id("T. Telma AM 40"))
    }
    @Test fun wrongStrengthNeverMatches() { assertNull(cat.match("T. Glimi 7")); assertNull(cat.match("T. Telma 400")) }
    @Test fun missingStrengthAndTyposNeedConfirming() {
        assertFalse(cat.match("T. Telma")!!.exact)
        assertFalse(cat.match("T. Metoprolal 25")!!.exact)
        assertNull(cat.match("T. Xyzabc 10"))
    }
    @Test fun everyCatalogueDrugMatchesItself() = cat.drugs.filter { it.salts.size == 1 && it.status != DrugStatus.NSQ }.forEach { assertEquals(it.name, it.id, id(it.name)) }

    private fun line(rx: String, slot: Slot = Slot.NIGHT) = PlanLine(rxText = rx, drug = cat.match(rx)!!.drug, count = 1f, slot = slot, meal = Meal.AFTER_FOOD, freq = Freq.DAILY, days = 30)

    @Test fun twoBrandsOfOneSaltBlock() {
        assertEquals(Severity.RED, SafetyEngine.check(listOf(line("T. Telma 40"), line("T. Tazloc 40", Slot.MORNING))).single().severity)
        assertEquals(1, SafetyEngine.check(listOf(line("T. Telma 40"), line("T. Telma AM 40"))).size)
        assertEquals(1, SafetyEngine.check(listOf(line("T. Telma 40"), line("T. Telma 40"))).size)
    }
    @Test fun sameTabletTwiceADayIsFine() = assertTrue(SafetyEngine.check(listOf(line("T. Metformin 500", Slot.MORNING), line("T. Metformin 500", Slot.NIGHT))).isEmpty())
    @Test fun oneMedicineAtSeveralTimes() {
        val l = line("Dolo 650").copy(days = 5)
        val all = Times.expand(l, setOf(Slot.NIGHT, Slot.MORNING, Slot.AFTERNOON))
        assertEquals(Slot.entries.toList(), all.map { it.slot }); assertEquals(3, all.map { it.id }.toSet().size); assertEquals(l.id, all.first().id)
        assertTrue(SafetyEngine.check(all).isEmpty())
        assertEquals(15, Times.bagNeed(all[1], all))
        assertEquals(1, DualRead.assignBadges(all).map { it.badge }.toSet().size)
    }
    @Test fun doloIsParacetamolAndPartialNamesAreFound() {
        assertEquals("paracetamol_650", id("Dolo 650")); assertEquals("paracetamol_650", id("T. Dolo 650mg")); assertEquals("paracetamol_500", id("Crocin 500"))
        assertEquals("paracetamol_650", cat.search("dolo 650").first().id)
        assertTrue(cat.search("para").any { it.id == "paracetamol_650" }); assertTrue(cat.search("do").any { it.id == "paracetamol_650" })
        assertEquals(Severity.RED, SafetyEngine.check(listOf(line("Dolo 650"), line("T. Combiflam", Slot.MORNING))).single().severity)
    }
    @Test fun unlistedMedicineNeedsTheOwnersCheck() {
        val d = cat.unlisted("  Zincovit  ")
        assertEquals(d, cat.get(d.id))
        val l = line("Dolo 650").copy(drug = d, rxText = "Zincovit")
        assertEquals(Severity.AMBER, SafetyEngine.check(listOf(l)).single().severity)
        assertTrue(SafetyEngine.check(listOf(l.copy(batchChecked = true))).isEmpty())
        assertEquals(listOf("paracetamol"), cat.unlisted("Dolo 1000").salts)
        assertEquals(DrugStatus.BANNED, cat.unlisted("Rofecoxib 50").status)
    }
    @Test fun bannedBlocksAndNsqNeedsBatchCheck() {
        assertEquals(Severity.RED, SafetyEngine.check(listOf(line("T. Windia 4"))).single().severity)
        val n = line("T. Telma 40").copy(drug = cat.get("demo_nsq_amlodipine"))
        assertEquals(Severity.AMBER, SafetyEngine.check(listOf(n)).single().severity)
        assertTrue(SafetyEngine.check(listOf(n.copy(batchChecked = true))).isEmpty())
    }

    private fun read(n: String, c: Float? = 1f, m: Meal? = Meal.AFTER_FOOD, conf: Double = 0.95, s: Slot? = Slot.NIGHT, un: Set<String> = emptySet()) = RxRead(n, null, c, s, m, Freq.DAILY, null, 30, conf, un)
    @Test fun dualReadFlags() {
        assertTrue(DualRead.merge(listOf(read("T. Telma 40")), listOf(read("T. Telma 40")), cat).single().flags.isEmpty())
        assertEquals(Flag.AMBER, DualRead.merge(listOf(read("T. Telma 40", 0.5f)), listOf(read("T. Telma 40", 1f)), cat).single().flags[Field.COUNT]!!.flag)
        assertEquals(Flag.AMBER, DualRead.merge(listOf(read("T. Telma 40", m = null)), listOf(read("T. Telma 40", m = null)), cat).single().flags[Field.MEAL]!!.flag)
        assertEquals(Flag.RED, DualRead.merge(listOf(read("T. Telma 40", c = null)), listOf(read("T. Telma 40", c = null)), cat).single().flags[Field.COUNT]!!.flag)
        assertEquals(Flag.RED, DualRead.merge(listOf(read("T. Telma 40", s = null, un = setOf("time_slot"))), listOf(read("T. Telma 40", s = null)), cat).single().flags[Field.SLOT]!!.flag)
        assertTrue(DualRead.merge(listOf(read("T. Telma 40", conf = 0.4)), listOf(read("T. Telma 40")), cat).single().flags.isNotEmpty())
        assertNotNull(DualRead.merge(listOf(read("T. Telma 40")), emptyList(), cat).single().flags[Field.DRUG])
        val twice = DualRead.merge(listOf(read("T. Metformin 500", s = Slot.MORNING), read("T. Metformin 500")), listOf(read("T. Metformin 500"), read("T. Metformin 500", s = Slot.MORNING)), cat)
        assertEquals(2, twice.size); assertTrue(twice.all { it.flags.isEmpty() })
    }
    @Test fun expectedTablets() {
        assertEquals(30, line("T. Telma 40").expectedTablets)
        assertEquals(15, line("T. Telma 40").copy(count = 0.5f).expectedTablets)
        assertEquals(8, line("T. Telma 40").copy(freq = Freq.WEEKLY, days = 56).expectedTablets)
    }

    @Test fun graderUnderstandsPatients() {
        fun g(t: String, m: Meal, c: Float = 1f) = TeachBackGrader.grade(t, m, c, setOf(Badge.BLUE_CIRCLE))
        val b = Meal.BEFORE_FOOD; val a = Meal.AFTER_FOOD
        assertEquals(Grade.CORRECT, g("Kaalaila saapadu munnaadi, rendu vellai maathirai", b, 2f))
        assertEquals(Grade.CORRECT, g("சாப்பாட்டுக்கு முன்னாடி ஒரு மாத்திரை", b))
        assertEquals(Grade.CORRECT, g("மாத்திரை போட்டுட்டு அப்புறம் சாப்பிடுவேன்", b))
        assertEquals(Grade.CORRECT, g("சாப்பிட்டு அப்புறம் மாத்திரை போடுவேன்", a))
        assertEquals(Grade.CORRECT, g("சாப்பாட்டுக்கு அப்புறம் பாதி மாத்திரை", a, 0.5f))
        assertEquals(Grade.CORRECT, g("I will take one tablet after food", a))
        assertEquals(Grade.CORRECT, g("take the tablet and then eat", b))
        assertEquals(Grade.WRONG_TIMING, g("Saapittu appuram maathirai", b))
        assertEquals(Grade.WRONG_TIMING, g("மாத்திரை போட்டுட்டு அப்புறம் சாப்பிடுவேன்", a))
        assertEquals(Grade.WRONG_COUNT, g("சாப்பிட்டு அப்புறம் ரெண்டு மாத்திரை", a))
        assertEquals(Grade.WRONG_COUNT, g("சாப்பிட்டு அப்புறம் மாத்திரை", a, 0.5f))
        assertEquals(Grade.WRONG_PILL, g("சாப்பிட்டு சிவப்பு மாத்திரை", a))
        assertEquals(Grade.DONT_KNOW, g("தெரியல", a)); assertEquals(Grade.DONT_KNOW, g("", a)); assertEquals(Grade.DONT_KNOW, g("சரி சரி", a))
    }
    @Test fun voiceLinesAreExactAndReversible() {
        assertEquals("இந்த மாத்திரை எடுத்துக்கோங்க, அப்புறம் சாப்பிடுங்க.", VoiceLines.dose(Meal.BEFORE_FOOD, 1f))
        for (m in Meal.entries) for (c in DualRead.VALID_COUNTS) assertEquals(m to c, VoiceLines.parse(VoiceLines.dose(m, c)))
        assertNull(VoiceLines.parse("ஏதோ ஒன்று"))
    }

    private val z = ZoneId.of("Asia/Kolkata")
    private fun t(d: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, d, h, m).atZone(z).toInstant().toEpochMilli()
    @Test fun scheduleDailyWeeklyAndEnd() {
        val start = t(15, 10)
        val daily = Schedule.occurrences(Slot.MORNING, Freq.DAILY, 7, start, 3, start, t(30, 0), z)
        assertEquals(listOf(t(16, 8), t(17, 8), t(18, 8)), daily)
        val weekly = Schedule.occurrences(Slot.AFTERNOON, Freq.WEEKLY, 7, start, 14, start, t(31, 0), z)
        assertEquals(listOf(t(20, 13, 30), t(27, 13, 30)), weekly)
        assertTrue(Schedule.occurrences(Slot.MORNING, Freq.DAILY, 7, start, 3, t(19, 0), t(30, 0), z).isEmpty())
    }
}
