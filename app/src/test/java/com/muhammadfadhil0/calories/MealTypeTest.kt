package com.muhammadfadhil0.calories

import com.muhammadfadhil0.calories.data.tubuh.MealSchedule
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class MealTypeTest {
    private fun at(hour: Int) = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, hour) }.timeInMillis

    @Test
    fun mealTypeFollowsHour() {
        assertEquals("Breakfast", MealSchedule.DEFAULT.mealTypeAt(at(7)))
        assertEquals("Lunch", MealSchedule.DEFAULT.mealTypeAt(at(12)))
        assertEquals("Snack", MealSchedule.DEFAULT.mealTypeAt(at(16)))
        assertEquals("Dinner", MealSchedule.DEFAULT.mealTypeAt(at(19)))
        assertEquals("Snack", MealSchedule.DEFAULT.mealTypeAt(at(23)))
        assertEquals("Snack", MealSchedule.DEFAULT.mealTypeAt(at(2)))
    }
}
