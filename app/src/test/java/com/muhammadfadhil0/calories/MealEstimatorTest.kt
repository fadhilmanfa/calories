package com.muhammadfadhil0.calories

import com.muhammadfadhil0.calories.data.ai.AiException
import com.muhammadfadhil0.calories.data.parseEstimate
import org.junit.Assert.assertEquals
import org.junit.Test

class MealEstimatorTest {
    private val twoEggs = """{"status": "ok", "name": "Fried rice with egg", "items": [
        {"name": "Fried rice", "unit": "plate", "quantity": 1, "grams": 250, "kcal": 420, "protein_g": 10, "carbs_g": 62, "fat_g": 14},
        {"name": "Fried egg", "unit": "piece", "quantity": 2, "grams": 100, "kcal": 180, "protein_g": 12, "carbs_g": 1, "fat_g": 14}]}"""

    @Test
    fun totalsAreTheSumOfTheItems() {
        val e = parseEstimate(twoEggs)
        assertEquals("Fried rice with egg", e.name)
        assertEquals(600, e.kcal)
        assertEquals(22, e.proteinG)
        assertEquals(28, e.fatG)
    }

    @Test
    fun changingQuantityScalesFromThePerUnitValue() {
        val e = parseEstimate(twoEggs)
        val threeEggs = e.copy(items = e.items.map { if (it.name == "Fried egg") it.copy(quantity = 3.0) else it })
        assertEquals(420 + 270, threeEggs.kcal)
        assertEquals(150, threeEggs.items[1].grams)
        assertEquals("Fried egg (3 pieces)", threeEggs.items[1].toIngredient().name)
    }

    @Test
    fun zeroQuantityCountsAsOneServing() {
        val e = parseEstimate("""{"status": "ok", "name": "Tea", "items": [{"name": "Tea", "unit": "glass", "quantity": 0, "grams": 250, "kcal": 90, "protein_g": 0, "carbs_g": 22, "fat_g": 0}]}""")
        assertEquals(1.0, e.items[0].quantity, 0.0)
        assertEquals(90, e.kcal)
    }

    @Test(expected = AiException::class)
    fun notFoodIsAnError() {
        parseEstimate("""{"status": "not_food", "name": "", "items": []}""")
    }

    @Test(expected = AiException::class)
    fun noItemsIsAnError() {
        parseEstimate("""{"status": "ok", "name": "Something", "items": []}""")
    }
}
