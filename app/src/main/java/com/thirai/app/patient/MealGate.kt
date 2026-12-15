package com.thirai.app.patient

import com.thirai.app.data.Meal

enum class MealAnswer { ATE, NOT_YET }
enum class MealOutcome { SHOW_CARD, SNOOZE, SHOW_CARD_AND_FLAG }

/** What the patient's answer to "have you eaten?" means for the dose. Pure, so it can be tested on the JVM. */
object MealGate {
    /** The card is never withheld for a before-food tablet taken after eating, because that is the pharmacist's call. It is flagged instead. */
    fun outcome(meal: Meal, answer: MealAnswer): MealOutcome = when (meal) {
        Meal.AFTER_FOOD -> if (answer == MealAnswer.ATE) MealOutcome.SHOW_CARD else MealOutcome.SNOOZE
        Meal.BEFORE_FOOD -> if (answer == MealAnswer.NOT_YET) MealOutcome.SHOW_CARD else MealOutcome.SHOW_CARD_AND_FLAG
    }
}

enum class Feeling { GOOD, OKAY, UNWELL }

/** After the tick: how the patient says they feel. Only "unwell" reaches the guardian. */
object FeelingGate {
    /** Seconds the faces wait for an answer before the card closes on its own. */
    const val WAIT_MS = 20_000L

    fun tellsGuardian(answer: Feeling?): Boolean = answer == Feeling.UNWELL
}
