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
