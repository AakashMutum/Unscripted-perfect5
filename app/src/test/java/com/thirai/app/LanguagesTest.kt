package com.thirai.app

import com.thirai.app.data.Meal
import com.thirai.app.lang.Languages
import com.thirai.app.lang.trIn
import com.thirai.app.voice.VoiceLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LanguagesTest {
    private val hindi get() = Languages.find("hi")!!

    @Test fun tamilAndHindiLoadWithEveryVoiceLine() {
        assertTrue(Languages.all().map { it.code }.containsAll(listOf("ta", "hi")))
        for (l in Languages.all()) {
            assertEquals(l.code, setOf(0.5f, 1f, 1.5f, 2f), l.countWords.keys)
            assertEquals(l.code, "", l.countWords[1f])
            assertTrue(l.code, "%s" in l.before && "%s" in l.after)
            for (line in listOf(l.question, l.ateQuestion, l.feelingQuestion, l.nativeName, l.label, l.speechLocale)) assertTrue(l.code, line.isNotBlank())
            assertTrue(l.code, l.ttsLocale.language.isNotBlank())
        }
    }

    @Test fun hindiDoseLinesAreExactAndReversible() {
        assertEquals("यह गोली लीजिए, फिर खाना खाइए।", VoiceLines.dose(Meal.BEFORE_FOOD, 1f, hindi))
        assertEquals("खाना खाने के बाद, यह दो गोली लीजिए।", VoiceLines.dose(Meal.AFTER_FOOD, 2f, hindi))
        assertEquals("यह आधी गोली लीजिए, फिर खाना खाइए।", VoiceLines.dose(Meal.BEFORE_FOOD, 0.5f, hindi))
        for (l in Languages.all()) for (m in Meal.entries) for (c in l.countWords.keys) {
            assertEquals(m to c, VoiceLines.parse(VoiceLines.dose(m, c, l), l))
            // Without a language the sentence alone is enough, which is what the picture check gets.
            assertEquals(m to c, VoiceLines.parse(VoiceLines.dose(m, c, l)))
        }
    }

    @Test fun textFallsBackToEnglishAndFillsTemplates() {
        assertEquals("Refill due", trIn("en", "Refill due", "x"))
        assertEquals("x", trIn("ta", "Refill due", "x"))
        assertEquals("Refill due", trIn("zz", "Refill due", "x"))
        assertEquals("5 दिन में दवा खत्म", trIn("hi", "Refill in 5 days", "x"))
        assertEquals("Lakshmi की तबीयत ठीक नहीं है", hindi.translate("Lakshmi is not feeling well"))
    }

    /** Every counter string written as tr("English", …) and friends has a Hindi entry. */
    @Test fun hindiCoversEveryCounterString() {
        val s = "\"((?:[^\"\\\\]|\\\\.)*)\""
        val patterns = listOf("\\btr\\(\\s*$s", "\\bMessage\\(\\s*$s", "\\bBlocker\\(\\s*Step\\.\\w+,\\s*$s", "\\bGeminiException\\(\\s*$s", "\\btrIn\\(\\s*\\w+,\\s*$s", "\\bwork\\(\\s*$s").map(::Regex)
        val need = Regex("\\bNeed\\(\\s*$s,\\s*$s,\\s*$s")
        val found = mutableSetOf<String>()
        File("src/main/java").walkTopDown().filter { it.extension == "kt" }.forEach { f ->
            val text = f.readText()
            patterns.forEach { p -> p.findAll(text).forEach { found += it.groupValues[1] } }
            need.findAll(text).forEach { found += it.groupValues[1]; found += it.groupValues[3] }
        }
        assertTrue(found.size > 200)
        val missing = found.filter { it !in hindi.ui }
        assertTrue("Missing Hindi: $missing", missing.isEmpty())
    }
}
