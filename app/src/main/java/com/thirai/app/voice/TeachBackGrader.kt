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
 * Rule-based grader for short spoken answers in Tamil, Hindi, either one written in Latin letters, or English.
 * Both languages name the first action first, so when only the order is said, the order decides.
 * It only says CORRECT when the answer states the food order; anything unclear counts as not understood.
 */
object TeachBackGrader {
    /** Devanagari has no word boundary that \b understands, so a Hindi word must not run on into another letter. */
    private const val END = "(?![\\p{L}\\p{M}])"
    private val DONT = Regex("தெரிய(ல|வில்லை|ாது|ாதே)|புரிய(ல|வில்லை)|theriya|teriya|puriya|don'?t know|no idea|not sure" +
        "|पता नहीं|मालूम नहीं|समझ नहीं|pata nahi|patha nahi|maloom nahi|samajh nahi")
    private val PILL = Regex("மாத்திர|மருந்து|maath?ira|mathira|marundhu|marundhu|\\btablet|\\bpill|\\bmedicine|\\bcapsule" +
        "|गोली|दवा|\\bgoli|\\bdawa|\\bdava")
    private val EAT = Regex("சாப்பி|சாப்டு|சாப்ட்|சாப்பா|சோறு|saap|\\bsap|\\bsoru|\\beat|\\bfood|\\bmeal|\\bate\\b|\\blunch|\\bdinner|\\bbreakfast" +
        "|खा|भोजन|\\bkhaa?n|\\bkhaa?k|\\bkhaa?\\b|\\bbhojan")
    private val BEFORE = Regex("முன்ன|முன்பு|முந்தி|சாப்பிடாம|munn|mundhi|\\bbefore\\b|\\bempty stomach" +
        "|खाली पेट|\\bkhali pet|(खाने|खाना|भोजन)\\s*से\\s*पहले|\\b(khane|khana|bhojan)\\s*se\\s*pehle|(पहले|\\bpehle)\\s*(यह\\s*|\\byeh?\\s*)?(गोली|दवा|\\bgoli|\\bdawa)")
    private val AFTER = Regex("(சாப்பா|சாப்பாட்டுக்கு|சாப்பாடு)\\S*\\s*(அப்புறம்|பிறகு|பின்ன)|பிறகு|பின்னாடி|pinnadi|piragu|\\bafter\\b|முடிச்சிட்டு|முடிஞ்சதும்|mudinj|mudich" +
        "|बाद|\\bbaad\\b|\\bbad\\s+me")
    /** "After food" said as one phrase: Hindi puts it after the tablet as often as before it, so it outranks the order. */
    private val AFTER_MEAL = Regex("(खाने|खाना|भोजन)\\s*के\\s*बाद|\\b(khane|khana|bhojan)\\s*ke\\s*baad\\b")
    private val HALF = Regex("பாதி|அரை|\\bpaadh?i|\\bpaath?i|\\barai\\b|\\bhalf\\b|आधी|आधा|\\baa?dh[ia]\\b")
    private val ONE_AND_HALF = Regex("ஒன்றரை|डेढ़|\\bdedh\\b")
    private val TWO = Regex("ரெண்டு|இரண்டு|\\brend|\\birand|\\btwo\\b|(^|\\s)2(\\s|$)|(?<!दे )दो$END|\\bdo\\s+(goli|tablet|dawa)")
    private val ONE = Regex("ஒன்னு|ஒண்ணு|ஒன்று|ஒரு|\\bonnu|\\bonnu?|\\boru\\b|\\bone\\b|(^|\\s)1(\\s|$)|एक$END|\\bek\\b")
    private val COLOURS = mapOf(
        Badge.BLUE_CIRCLE to Regex("நீல|ஊதா நீல|\\bneela|\\bblue|नील|\\bneel[aei]?\\b"),
        Badge.YELLOW_TRIANGLE to Regex("மஞ்சள்|\\bmanjal|\\byellow|पील|\\bpeel[aei]\\b"),
        Badge.RED_SQUARE to Regex("சிவப்பு|செவப்பு|\\bsivappu|\\bsevappu|\\bred\\b|लाल|\\blaa?l\\b"),
        Badge.EMERALD_DIAMOND to Regex("பச்சை|\\bpach?ch?ai|\\bgreen|हरा$END|हरी$END|\\bhar[ai]\\b"),
        Badge.VIOLET_HEXAGON to Regex("கத்திரி|\\bviolet|\\bpurple|बैंगनी|जामुनी|\\bbaingani|\\bjamuni")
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
            AFTER_MEAL.containsMatchIn(t) -> Meal.AFTER_FOOD
            // Tamil and Hindi put the first action first: whichever is mentioned first happens first.
            pill != null && eat != null -> if (pill < eat && EAT.findAll(t).any { it.range.first > pill } && !AFTER.containsMatchIn(t.substring(0, pill))) Meal.BEFORE_FOOD else Meal.AFTER_FOOD
            AFTER.containsMatchIn(t) -> Meal.AFTER_FOOD
            else -> null
        }
        val n = when { ONE_AND_HALF.containsMatchIn(t) -> 1.5f; HALF.containsMatchIn(t) && ONE.containsMatchIn(t) && count == 1.5f -> 1.5f; HALF.containsMatchIn(t) -> 0.5f; TWO.containsMatchIn(t) -> 2f; ONE.containsMatchIn(t) -> 1f; else -> null }
        return when {
            said == null -> Grade.DONT_KNOW
            said != meal -> Grade.WRONG_TIMING
            n == null && count != 1f -> Grade.WRONG_COUNT
            n != null && n != count -> Grade.WRONG_COUNT
            else -> Grade.CORRECT
        }
    }
}
