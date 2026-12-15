package com.muhammadfadhil0.calories

import com.muhammadfadhil0.calories.ui.widget.remainingKcal
import org.junit.Assert.assertEquals
import org.junit.Test

class CaloriesWidgetTest {
    @Test
    fun remainingNeverGoesNegative() {
        assertEquals(760, remainingKcal(1240, 2000))
        assertEquals(0, remainingKcal(2000, 2000))
        assertEquals(0, remainingKcal(2400, 2000))
    }

}
