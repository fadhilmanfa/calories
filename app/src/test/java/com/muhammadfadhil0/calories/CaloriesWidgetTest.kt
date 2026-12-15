package com.muhammadfadhil0.calories

import com.muhammadfadhil0.calories.ui.widget.remainingKcal
import com.muhammadfadhil0.calories.ui.widget.weekScale
import org.junit.Assert.assertEquals
import org.junit.Test

class CaloriesWidgetTest {
    @Test
    fun remainingNeverGoesNegative() {
        assertEquals(760, remainingKcal(1240, 2000))
        assertEquals(0, remainingKcal(2000, 2000))
        assertEquals(0, remainingKcal(2400, 2000))
    }


    @Test
    fun weekScaleLeavesHeadroomAndFitsTheTallestDay() {
        val normal = weekScale(listOf(0, 1000, 2000), 2000)
        assertEquals(0f, normal[0], 0f)
        assertEquals(2000 / 2400f, normal[2], 0.001f)
        assertEquals(1f, weekScale(listOf(3000, 1500), 2000)[0], 0f)
        assertEquals(0f, weekScale(listOf(0, 0), 0)[1], 0f)
    }
}
