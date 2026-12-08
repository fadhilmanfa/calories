package com.muhammadfadhil0.calories

import com.muhammadfadhil0.calories.data.mealTypeFor
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class MealTypeTest {
    private fun at(hour: Int) = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, hour) }.timeInMillis

    @Test
    fun mealTypeFollowsHour() {
        assertEquals("Breakfast", mealTypeFor(at(7)))
        assertEquals("Lunch", mealTypeFor(at(12)))
        assertEquals("Snack", mealTypeFor(at(16)))
        assertEquals("Dinner", mealTypeFor(at(19)))
        assertEquals("Snack", mealTypeFor(at(23)))
        assertEquals("Snack", mealTypeFor(at(2)))
    }
}
