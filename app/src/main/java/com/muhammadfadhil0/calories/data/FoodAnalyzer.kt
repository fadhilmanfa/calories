package com.muhammadfadhil0.calories.data

import android.graphics.Bitmap
import kotlinx.coroutines.delay
import java.util.Calendar

data class Ingredient(val name: String, val grams: Int, val kcal: Int)

data class FoodAnalysis(
    val name: String,
    val kcal: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
    val items: List<Ingredient>
)

// shortcut: fake result with a delay, no real AI. Replace the body with the backend/AI call once the backend exists.
@Suppress("UNUSED_PARAMETER")
suspend fun analyzeFood(photo: Bitmap): FoodAnalysis {
    delay(2000)
    return SAMPLE_ANALYSIS
}

val SAMPLE_ANALYSIS = FoodAnalysis(
    name = "Fried rice with egg",
    kcal = 520,
    proteinG = 18,
    carbsG = 68,
    fatG = 19,
    items = listOf(
        Ingredient("Rice", 200, 260),
        Ingredient("Fried egg", 50, 90),
        Ingredient("Cooking oil", 15, 130),
        Ingredient("Vegetables", 60, 40)
    )
)

val MEAL_TYPES = listOf("Breakfast", "Lunch", "Dinner", "Snack")

fun mealTypeFor(timeMillis: Long): String =
    when (Calendar.getInstance().apply { timeInMillis = timeMillis }.get(Calendar.HOUR_OF_DAY)) {
        in 4..10 -> "Breakfast"
        in 11..15 -> "Lunch"
        in 17..21 -> "Dinner"
        else -> "Snack"
    }
