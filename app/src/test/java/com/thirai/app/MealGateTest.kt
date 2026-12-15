package com.thirai.app

import com.thirai.app.data.Meal
import com.thirai.app.patient.MealAnswer
import com.thirai.app.patient.MealGate
import com.thirai.app.patient.MealOutcome
import org.junit.Assert.assertEquals
import org.junit.Test

class MealGateTest {
    @Test fun afterFoodWaitsForTheMeal() {
        assertEquals(MealOutcome.SHOW_CARD, MealGate.outcome(Meal.AFTER_FOOD, MealAnswer.ATE))
        assertEquals(MealOutcome.SNOOZE, MealGate.outcome(Meal.AFTER_FOOD, MealAnswer.NOT_YET))
    }
    @Test fun beforeFoodIsNeverWithheldButEatingFirstIsFlagged() {
        assertEquals(MealOutcome.SHOW_CARD, MealGate.outcome(Meal.BEFORE_FOOD, MealAnswer.NOT_YET))
        assertEquals(MealOutcome.SHOW_CARD_AND_FLAG, MealGate.outcome(Meal.BEFORE_FOOD, MealAnswer.ATE))
    }
}
