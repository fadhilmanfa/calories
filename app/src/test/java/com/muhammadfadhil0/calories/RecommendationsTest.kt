package com.muhammadfadhil0.calories

import com.muhammadfadhil0.calories.data.FoodEntry
import com.muhammadfadhil0.calories.data.Tip
import com.muhammadfadhil0.calories.data.recommendationsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationsTest {
    private fun entry(mealType: String, kcal: Int, protein: Int, carbs: Int, fat: Int) =
        FoodEntry(eatenAt = 0, mealType = mealType, name = "Food", kcal = kcal,
            proteinG = protein, carbsG = carbs, fatG = fat, photoPath = "")

    // About 25% protein, 50% carbs, 25% fat.
    private val balancedDay = listOf(
        entry("Breakfast", 500, 31, 62, 14),
        entry("Lunch", 700, 44, 88, 19),
        entry("Dinner", 600, 37, 75, 17)
    )

    @Test
    fun emptyDay_asksToLogAMeal() {
        assertEquals(listOf(Tip(R.string.tip_day_empty)), recommendationsFor(emptyList(), 2000))
    }

    @Test
    fun balancedDay_getsPraise() {
        assertEquals(listOf(Tip(R.string.tip_day_balanced)), recommendationsFor(balancedDay, 2000))
    }

    @Test
    fun overGoal_saysByHowMuch() {
        val tips = recommendationsFor(balancedDay, 1500)
        assertTrue(Tip(R.string.tip_day_over, listOf(300)) in tips)
    }

    @Test
    fun lowProtein_isFlagged() {
        val tips = recommendationsFor(listOf(entry("Breakfast", 1500, 10, 300, 20)), 2000)
        assertTrue(tips.any { it.res == R.string.tip_day_protein_low })
    }

    @Test
    fun missingBreakfast_isFlagged() {
        val tips = recommendationsFor(balancedDay.drop(1), 2000)
        assertTrue(tips.any { it.res == R.string.tip_day_no_breakfast })
    }
}
