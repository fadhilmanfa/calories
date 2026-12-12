package com.muhammadfadhil0.calories

import com.muhammadfadhil0.calories.data.FoodEntry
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
        assertEquals(listOf("Nothing logged yet. Scan a meal to get insights."), recommendationsFor(emptyList(), 2000))
    }

    @Test
    fun balancedDay_getsPraise() {
        assertEquals(listOf("Nicely balanced day. Keep it up!"), recommendationsFor(balancedDay, 2000))
    }

    @Test
    fun overGoal_saysByHowMuch() {
        val tips = recommendationsFor(balancedDay, 1500)
        assertTrue(tips.any { it.startsWith("You're 300 kcal over your goal") })
    }

    @Test
    fun lowProtein_isFlagged() {
        val tips = recommendationsFor(listOf(entry("Breakfast", 1500, 10, 300, 20)), 2000)
        assertTrue(tips.any { it.startsWith("Protein is low") })
    }

    @Test
    fun missingBreakfast_isFlagged() {
        val tips = recommendationsFor(balancedDay.drop(1), 2000)
        assertTrue(tips.any { it.startsWith("No breakfast logged") })
    }
}
