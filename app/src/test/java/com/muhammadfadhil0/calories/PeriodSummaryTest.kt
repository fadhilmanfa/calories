package com.muhammadfadhil0.calories

import com.muhammadfadhil0.calories.data.AnalysisRange
import com.muhammadfadhil0.calories.data.FoodEntry
import com.muhammadfadhil0.calories.data.Tip
import com.muhammadfadhil0.calories.data.addDays
import com.muhammadfadhil0.calories.data.periodBounds
import com.muhammadfadhil0.calories.data.recommendationsForPeriod
import com.muhammadfadhil0.calories.data.shiftPeriod
import com.muhammadfadhil0.calories.data.startOfWeek
import com.muhammadfadhil0.calories.data.summarize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class PeriodSummaryTest {
    private val hour = 60 * 60 * 1000L

    private fun date(year: Int, month: Int, day: Int) = Calendar.getInstance().apply {
        clear()
        set(year, month - 1, day)
    }.timeInMillis

    private fun entry(day: Long, kcal: Int, mealType: String = "Lunch", protein: Int = 30, carbs: Int = 60, fat: Int = 15) =
        FoodEntry(eatenAt = day + 12 * hour, mealType = mealType, name = "Food", kcal = kcal,
            proteinG = protein, carbsG = carbs, fatG = fat, photoPath = "")

    // Monday 7 Dec 2026 .. Sunday 13 Dec 2026.
    private val monday = date(2026, 12, 7)

    @Test
    fun weekStartsOnMonday() {
        assertEquals(monday, startOfWeek(date(2026, 12, 10)))
        assertEquals(monday, startOfWeek(date(2026, 12, 13) + 23 * hour)) // Sunday night
        assertEquals(monday, startOfWeek(monday))
    }

    @Test
    fun averageIgnoresEmptyDays() {
        // 5 of 7 days logged; Tue and Thu empty.
        val kcal = listOf(1800, 0, 2200, 0, 1600, 2000, 1900)
        val entries = kcal.mapIndexedNotNull { i, k -> if (k > 0) entry(addDays(monday, i), k) else null }
        val (start, end) = periodBounds(AnalysisRange.Week, monday)
        val s = summarize(entries, start, end, today = addDays(monday, 10), goal = 2000)

        assertEquals(7, s.days.size)
        assertEquals(7, s.elapsedDays)
        assertEquals(5, s.loggedDays)
        assertEquals(9500, s.totalKcal)
        assertEquals(1900, s.avgKcal) // 9500 / 5, not / 7
        assertEquals(4, s.onTargetDays)
        assertEquals(1, s.overDays)
        assertEquals(2200, s.highest!!.kcal)
        assertEquals(1600, s.lowest!!.kcal)
        assertEquals(30, s.avgProteinG)
    }

    @Test
    fun currentWeekOnlyCountsDaysUpToToday() {
        val today = addDays(monday, 2) // Wednesday
        val entries = listOf(entry(monday, 1500), entry(today, 2500))
        val (start, end) = periodBounds(AnalysisRange.Week, today)
        val s = summarize(entries, start, end, today, goal = 2000)

        assertEquals(7, s.days.size) // chart still shows the full week
        assertEquals(3, s.elapsedDays)
        assertEquals(2, s.loggedDays)
        assertEquals(2000, s.avgKcal)
    }

    @Test
    fun februaryHas28Days() {
        val (start, end) = periodBounds(AnalysisRange.Month, date(2027, 2, 14))
        assertEquals(date(2027, 2, 1), start)
        assertEquals(date(2027, 3, 1), end)
        assertEquals(28, summarize(emptyList(), start, end, today = end, goal = 2000).days.size)
    }

    @Test
    fun shiftingMonthFrom31stDoesNotSkipFebruary() {
        assertEquals(date(2027, 2, 1), shiftPeriod(AnalysisRange.Month, date(2027, 1, 31), 1))
    }

    @Test
    fun emptyPeriodHasZeroAverage() {
        val (start, end) = periodBounds(AnalysisRange.Week, monday)
        val s = summarize(emptyList(), start, end, today = end, goal = 2000)
        assertEquals(0, s.loggedDays)
        assertEquals(0, s.avgKcal)
        assertNull(s.highest)
        assertEquals(
            listOf(Tip(R.string.tip_period_empty)),
            recommendationsForPeriod(s, 2000, 95)
        )
    }

    @Test
    fun mealTypesFollowAppOrder() {
        val entries = listOf(entry(monday, 300, "Snack"), entry(monday, 500, "Breakfast"), entry(monday, 700, "Dinner"))
        val (start, end) = periodBounds(AnalysisRange.Week, monday)
        val s = summarize(entries, start, end, today = end, goal = 2000)
        assertEquals(listOf("Breakfast" to 500, "Dinner" to 700, "Snack" to 300), s.kcalByMealType)
    }

    @Test
    fun fewLoggedDaysAsksForMoreLogging() {
        val (start, end) = periodBounds(AnalysisRange.Week, monday)
        val s = summarize(listOf(entry(monday, 1800)), start, end, today = end, goal = 2000)
        assertEquals(Tip(R.string.tip_period_few_days, listOf(1, 7)), recommendationsForPeriod(s, 2000, 30).first())
    }
}
