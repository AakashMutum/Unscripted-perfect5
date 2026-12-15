package com.thirai.app.voice

import com.thirai.app.data.Meal

/** Fixed sentences filled from the signed plan. No model ever writes a line the patient hears. */
object VoiceLines {
    const val QUESTION = "இதை பார்த்தா, என்ன பண்ணுவீங்க?"
    /** Asked before the dose card: has the patient eaten? */
    const val ATE_QUESTION = "சாப்பிட்டீங்களா?"
    private const val BEFORE = "இந்த %sமாத்திரை எடுத்துக்கோங்க, அப்புறம் சாப்பிடுங்க."
    private const val AFTER = "சாப்பிட்டு முடிஞ்சதும், அப்புறம் இந்த %sமாத்திரை எடுத்துக்கோங்க."
    /** A single tablet uses the plain sentence. Any other count is said aloud, because the picture alone is easy to miss. */
    private val COUNT_WORD = mapOf(0.5f to "பாதி ", 1f to "", 1.5f to "ஒன்றரை ", 2f to "ரெண்டு ")

    fun dose(meal: Meal, count: Float): String {
        val word = requireNotNull(COUNT_WORD[count]) { "No voice line for count $count" }
        return (if (meal == Meal.BEFORE_FOOD) BEFORE else AFTER).format(word)
    }

    /** Recovers (meal, count) from a sentence; null unless it is exactly one of the approved lines. */
    fun parse(line: String): Pair<Meal, Float>? {
        for (m in Meal.entries) for (c in COUNT_WORD.keys) if (dose(m, c) == line.trim()) return m to c
        return null
    }

    enum class Part { PILL, ARROW, MEAL }

    /** Which part of the picture the voice is talking about at this point of the clip. */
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
