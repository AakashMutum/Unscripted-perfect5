package com.thirai.app.voice

import com.thirai.app.data.Meal
import com.thirai.app.lang.Language
import com.thirai.app.lang.Languages

/**
 * Fixed sentences filled from the signed plan, in the patient's language. No model ever writes a line the patient hears.
 * The sentences live in assets/lang; Tamil is the default because it is the language the app was first built for.
 */
object VoiceLines {
    fun dose(meal: Meal, count: Float, lang: Language = Languages.tamil): String {
        val word = requireNotNull(lang.countWords[count]) { "No voice line for count $count in ${lang.code}" }
        return (if (meal == Meal.BEFORE_FOOD) lang.before else lang.after).format(word)
    }

    /**
     * Recovers (meal, count) from a sentence; null unless it is exactly one of the approved lines.
     * With no [lang], every loaded language is tried, so a check that only has the sentence still works.
     */
    fun parse(line: String, lang: Language? = null): Pair<Meal, Float>? {
        val langs = if (lang != null) listOf(lang) else Languages.all()
        for (l in langs) for (m in Meal.entries) for (c in l.countWords.keys) if (dose(m, c, l) == line.trim()) return m to c
        return null
    }

    enum class Part { PILL, ARROW, MEAL }

    /** Which part of the picture the voice is talking about at this point of the clip. Both languages say the first action first. */
    fun partAt(meal: Meal, progress: Float): Part = if (meal == Meal.BEFORE_FOOD) when {
        progress < 0.57f -> Part.PILL
        progress < 0.76f -> Part.ARROW
        else -> Part.MEAL
    } else when {
        progress < 0.37f -> Part.MEAL
        progress < 0.50f -> Part.ARROW
        else -> Part.PILL
    }
}
