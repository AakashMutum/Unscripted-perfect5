package com.thirai.app.voice

import com.thirai.app.data.Badge
import com.thirai.app.data.Meal

enum class Grade(val en: String, val ta: String) {
    CORRECT("Understood", "புரிந்தது"),
    WRONG_COUNT("Wrong count", "எண்ணிக்கை தவறு"),
    WRONG_TIMING("Wrong food timing", "சாப்பாட்டு நேரம் தவறு"),
    WRONG_PILL("Wrong tablet", "தவறான மாத்திரை"),
    DONT_KNOW("Not understood", "புரியவில்லை")
}

/**
 * Rule-based grader for short spoken answers in Tamil, romanised Tamil or English.
 * It only says CORRECT when the answer states the food order; anything unclear counts as not understood.
 */
object TeachBackGrader {
    private val DONT = Regex("தெரிய(ல|வில்லை|ாது|ாதே)|புரிய(ல|வில்லை)|theriya|teriya|puriya|don'?t know|no idea|not sure")
    private val PILL = Regex("மாத்திர|மருந்து|maath?ira|mathira|marundhu|marundhu|\\btablet|\\bpill|\\bmedicine|\\bcapsule")
    private val EAT = Regex("சாப்பி|சாப்டு|சாப்ட்|சாப்பா|சோறு|saap|\\bsap|\\bsoru|\\beat|\\bfood|\\bmeal|\\bate\\b|\\blunch|\\bdinner|\\bbreakfast")
    private val BEFORE = Regex("முன்ன|முன்பு|முந்தி|சாப்பிடாம|munn|mundhi|\\bbefore\\b|\\bempty stomach")
    private val AFTER = Regex("(சாப்பா|சாப்பாட்டுக்கு|சாப்பாடு)\\S*\\s*(அப்புறம்|பிறகு|பின்ன)|பிறகு|பின்னாடி|pinnadi|piragu|\\bafter\\b|முடிச்சிட்டு|முடிஞ்சதும்|mudinj|mudich")
    private val HALF = Regex("பாதி|அரை|\\bpaadh?i|\\bpaath?i|\\barai\\b|\\bhalf\\b")
    private val TWO = Regex("ரெண்டு|இரண்டு|\\brend|\\birand|\\btwo\\b|(^|\\s)2(\\s|$)")
    private val ONE = Regex("ஒன்னு|ஒண்ணு|ஒன்று|ஒரு|\\bonnu|\\bonnu?|\\boru\\b|\\bone\\b|(^|\\s)1(\\s|$)")
    private val COLOURS = mapOf(
        Badge.BLUE_CIRCLE to Regex("நீல|ஊதா நீல|\\bneela|\\bblue"), Badge.YELLOW_TRIANGLE to Regex("மஞ்சள்|\\bmanjal|\\byellow"),
        Badge.RED_SQUARE to Regex("சிவப்பு|செவப்பு|\\bsivappu|\\bsevappu|\\bred\\b"), Badge.EMERALD_DIAMOND to Regex("பச்சை|\\bpach?ch?ai|\\bgreen"),
        Badge.VIOLET_HEXAGON to Regex("கத்திரி|\\bviolet|\\bpurple")
    )

    /** @param pillColour badge whose colour the tablet itself resembles, so "the red one" is right for a red capsule. */
    fun grade(answer: String, meal: Meal, count: Float, badges: Set<Badge>, pillColour: Badge? = null): Grade {
        val t = answer.lowercase().trim()
        if (t.isEmpty() || DONT.containsMatchIn(t)) return Grade.DONT_KNOW

        val named = COLOURS.filterValues { it.containsMatchIn(t) }.keys
        if (named.isNotEmpty() && named.none { it in badges || it == pillColour }) return Grade.WRONG_PILL

        val pill = PILL.find(t)?.range?.first
        val eat = EAT.find(t)?.range?.first
        val said = when {
            BEFORE.containsMatchIn(t) && !AFTER.containsMatchIn(t) -> Meal.BEFORE_FOOD
            Regex("\\bafter\\b").containsMatchIn(t) && !Regex("then").containsMatchIn(t) -> Meal.AFTER_FOOD
            // Tamil puts the first action first: whichever is mentioned first happens first.
            pill != null && eat != null -> if (pill < eat && EAT.findAll(t).any { it.range.first > pill } && !AFTER.containsMatchIn(t.substring(0, pill))) Meal.BEFORE_FOOD else Meal.AFTER_FOOD
            AFTER.containsMatchIn(t) -> Meal.AFTER_FOOD
            else -> null
        }
        val n = when { HALF.containsMatchIn(t) && ONE.containsMatchIn(t) && count == 1.5f -> 1.5f; HALF.containsMatchIn(t) -> 0.5f; TWO.containsMatchIn(t) -> 2f; ONE.containsMatchIn(t) -> 1f; else -> null }
        return when {
            said == null -> Grade.DONT_KNOW
            said != meal -> Grade.WRONG_TIMING
            n == null && count != 1f -> Grade.WRONG_COUNT
            n != null && n != count -> Grade.WRONG_COUNT
            else -> Grade.CORRECT
        }
    }
}
