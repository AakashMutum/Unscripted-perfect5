package com.thirai.app

import com.thirai.app.alarm.Escalation
import com.thirai.app.alarm.GuardianSms
import com.thirai.app.alarm.Refill
import com.thirai.app.data.Badge
import com.thirai.app.data.Issue
import com.thirai.app.data.Meal
import com.thirai.app.data.Patient
import com.thirai.app.patient.Feeling
import com.thirai.app.patient.FeelingGate
import com.thirai.app.voice.Grade
import com.thirai.app.voice.TeachBackGrader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class NewFeaturesTest {
    private val utc = ZoneId.of("UTC")
    private fun at(y: Int, m: Int, d: Int) = ZonedDateTime.of(y, m, d, 9, 0, 0, 0, utc).toInstant().toEpochMilli()

    @Test fun refillCountsDownAndOnlyLongCoursesAreDue() {
        val start = at(2026, 1, 1)
        assertEquals(30, Refill.daysLeft(start, 30, start, utc))
        assertEquals(4, Refill.daysLeft(start, 30, at(2026, 1, 27), utc))
        assertFalse(Refill.dueSoon(start, 30, at(2026, 1, 27), utc))
        assertTrue(Refill.dueSoon(start, 30, at(2026, 1, 28), utc))
        assertEquals(0, Refill.daysLeft(start, 30, at(2026, 1, 31), utc))
        assertTrue(Refill.dueSoon(start, 30, at(2026, 1, 31), utc))
        assertFalse(Refill.dueSoon(start, 30, at(2026, 2, 1), utc))
        // A five-day antibiotic is meant to end.
        assertFalse(Refill.dueSoon(start, 5, at(2026, 1, 4), utc))
    }

    @Test fun escalationGrowsToFullVolumeAndNeverTurnsItDown() {
        assertEquals(0.65f, Escalation.level(0).volume, 0.001f)
        assertEquals(300L, Escalation.level(0).vibrateMs)
        assertEquals(0.75f, Escalation.level(1).volume, 0.001f)
        assertEquals(600L, Escalation.level(1).vibrateMs)
        assertEquals(1f, Escalation.level(10).volume, 0.001f)
        assertEquals(Escalation.BUZZ_MAX_MS, Escalation.level(10).vibrateMs)
        assertEquals(Escalation.level(0), Escalation.level(-3))
        assertEquals(5, Escalation.volumeIndex(Escalation.level(0), 1, 7))
        assertEquals(7, Escalation.volumeIndex(Escalation.level(0), 7, 7))
        assertEquals(7, Escalation.volumeIndex(Escalation.level(4), 0, 7))
    }

    @Test fun graderUnderstandsHindi() {
        fun g(t: String, m: Meal, c: Float = 1f) = TeachBackGrader.grade(t, m, c, setOf(Badge.BLUE_CIRCLE))
        val b = Meal.BEFORE_FOOD; val a = Meal.AFTER_FOOD
        assertEquals(Grade.CORRECT, g("पहले गोली लूंगा, फिर खाना खाऊंगा", b))
        assertEquals(Grade.CORRECT, g("खाने से पहले एक गोली", b))
        assertEquals(Grade.CORRECT, g("खाना खाने के बाद गोली लूंगा", a))
        assertEquals(Grade.CORRECT, g("खाने के बाद दो गोली", a, 2f))
        assertEquals(Grade.CORRECT, g("खाने के बाद आधी गोली", a, 0.5f))
        assertEquals(Grade.CORRECT, g("खाने के बाद डेढ़ गोली", a, 1.5f))
        assertEquals(Grade.CORRECT, g("dawa khane ke baad", a))
        assertEquals(Grade.CORRECT, g("pehle goli phir khana", b))
        assertEquals(Grade.CORRECT, g("khane se pehle do goli", b, 2f))
        assertEquals(Grade.CORRECT, g("दोपहर के खाने के बाद गोली", a))
        assertEquals(Grade.CORRECT, g("खाली पेट गोली", b))
        assertEquals(Grade.CORRECT, g("नीली गोली खाने के बाद", a))
        assertEquals(Grade.WRONG_TIMING, g("खाना खाकर गोली लूंगा", b))
        assertEquals(Grade.WRONG_TIMING, g("पहले एक गोली लूंगा, फिर खाना खाऊंगा", a))
        assertEquals(Grade.WRONG_COUNT, g("खाना खाने के बाद दो गोली लूंगा", a))
        assertEquals(Grade.WRONG_PILL, g("खाने के बाद लाल गोली", a))
        assertEquals(Grade.WRONG_PILL, g("बैंगनी गोली लूंगा", a))
        assertEquals(Grade.DONT_KNOW, g("पता नहीं", a))
        assertEquals(Grade.DONT_KNOW, g("pata nahi", a))
        assertEquals(Grade.DONT_KNOW, g("हाँ ठीक है", a))
        assertEquals(Grade.DONT_KNOW, g("दूसरी गोली लूंगा", a))
    }

    @Test fun guardianSmsIsEnglishThenThePatientsLanguage() {
        val p = Patient(name = "Lakshmi", totem = 0, familyPhone = "+91 98400-12345", language = "hi")
        val text = GuardianSms.message(p, Issue.FEELING_UNWELL, "Telma 40", simulated = false)
        assertEquals("THIRAI: Lakshmi is not feeling well. Said so after the Telma 40 dose. Call to check.\nLakshmi की तबीयत ठीक नहीं है. Telma 40 की खुराक के बाद बताया। फ़ोन करके पूछें।", text)
        assertTrue(GuardianSms.message(p.copy(language = "ta"), Issue.SOS, "Telma 40", simulated = true).startsWith("THIRAI (demo): Lakshmi pressed the help button."))
        assertEquals("+919840012345", GuardianSms.number(p.familyPhone))
        assertEquals("9840012345", GuardianSms.number("98400 12345"))
        assertNull(GuardianSms.number("123"))
        assertNull(GuardianSms.number(""))
    }

    @Test fun onlyAnUnwellAnswerReachesTheGuardian() {
        assertTrue(FeelingGate.tellsGuardian(Feeling.UNWELL))
        assertFalse(FeelingGate.tellsGuardian(Feeling.GOOD))
        assertFalse(FeelingGate.tellsGuardian(Feeling.OKAY))
        assertFalse(FeelingGate.tellsGuardian(null))
    }
}
