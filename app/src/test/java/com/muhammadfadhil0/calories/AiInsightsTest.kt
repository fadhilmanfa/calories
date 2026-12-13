package com.muhammadfadhil0.calories

import com.muhammadfadhil0.calories.data.AnalysisRange
import com.muhammadfadhil0.calories.data.FoodEntry
import com.muhammadfadhil0.calories.data.addDays
import com.muhammadfadhil0.calories.data.ai.AiException
import com.muhammadfadhil0.calories.data.ai.BodyProfile
import com.muhammadfadhil0.calories.data.ai.InsightInput
import com.muhammadfadhil0.calories.data.ai.insightDataHash
import com.muhammadfadhil0.calories.data.ai.insightPrompt
import com.muhammadfadhil0.calories.data.ai.parseInsight
import com.muhammadfadhil0.calories.data.periodBounds
import com.muhammadfadhil0.calories.data.tubuh.Goals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AiInsightsTest {
    private val hour = 60 * 60 * 1000L

    private fun date(year: Int, month: Int, day: Int) = Calendar.getInstance().apply {
        clear()
        set(year, month - 1, day)
    }.timeInMillis

    private fun entry(id: Long, day: Long, hourOfDay: Int, mealType: String, name: String, kcal: Int) =
        FoodEntry(id = id, eatenAt = day + hourOfDay * hour, mealType = mealType, name = name, kcal = kcal,
            proteinG = 20, carbsG = 50, fatG = 10, photoPath = "")

    // Monday 7 Dec 2026; "today" is Thursday 10 Dec.
    private val monday = date(2026, 12, 7)
    private val today = date(2026, 12, 10)
    private val goals = Goals(2000, 95)
    private val body = BodyProfile("68", "63", "Moderate")

    private fun weekInput(entries: List<FoodEntry>): InsightInput {
        val (start, end) = periodBounds(AnalysisRange.Week, monday)
        return InsightInput(AnalysisRange.Week, start, end, today, entries, goals, body)
    }

    private val weekEntries = listOf(
        entry(1, monday, 8, "Breakfast", "Oatmeal", 400),
        entry(2, monday, 12, "Lunch", "Fried rice", 650),
        entry(3, addDays(monday, 2), 19, "Dinner", "Grilled chicken", 600)
    )

    @Test
    fun promptNamesEveryDayAndToday() {
        val prompt = insightPrompt(weekInput(weekEntries))
        assertTrue(prompt.contains("Today is Thursday, 10 Dec 2026."))
        assertTrue(prompt.contains("Period: one week, Monday, 7 Dec 2026 to Sunday, 13 Dec 2026"))
        assertTrue(prompt.contains("Monday, 7 Dec 2026: 1050 kcal total"))
        assertTrue(prompt.contains("- 08:00 Breakfast: Oatmeal, 400 kcal"))
        assertTrue(prompt.contains("Wednesday, 9 Dec 2026: 600 kcal total"))
        assertTrue(prompt.contains("Daily calorie goal: 2000 kcal"))
    }

    @Test
    fun emptyPastDaysSayNothingLoggedAndFutureDaysAreLeftOut() {
        val prompt = insightPrompt(weekInput(weekEntries))
        assertTrue(prompt.contains("Tuesday, 8 Dec 2026: nothing logged"))
        assertTrue(prompt.contains("Thursday, 10 Dec 2026: nothing logged")) // today counts
        assertFalse(prompt.contains("Friday, 11 Dec"))
        assertTrue(prompt.contains("Days after today are not included"))
    }

    @Test
    fun dayPromptOnlyHasThatDay() {
        val (start, end) = periodBounds(AnalysisRange.Day, monday)
        val dayEntries = weekEntries.filter { it.eatenAt in start until end }
        val prompt = insightPrompt(InsightInput(AnalysisRange.Day, start, end, today, dayEntries, goals, body))
        assertTrue(prompt.contains("Period: one day, Monday, 7 Dec 2026"))
        assertFalse(prompt.contains("Tuesday"))
        assertFalse(prompt.contains("Grilled chicken"))
    }

    @Test
    fun hashChangesWithMealsButNotWithTime() {
        val base = weekInput(weekEntries)
        val edited = weekInput(weekEntries.map { if (it.id == 2L) it.copy(kcal = 700) else it })
        assertNotEquals(insightDataHash(base), insightDataHash(edited))
        // A day passing adds an empty day to the prompt but doesn't change the user's data.
        assertEquals(insightDataHash(base), insightDataHash(base.copy(today = addDays(today, 1))))
    }

    @Test
    fun indonesianPromptUsesIndonesianWords() {
        val prompt = insightPrompt(weekInput(weekEntries), indonesian = true)
        assertTrue(prompt.contains("Hari ini adalah Kamis, 10 Des 2026."))
        assertTrue(prompt.contains("Periode: satu minggu, Senin, 7 Des 2026 sampai Minggu, 13 Des 2026"))
        assertTrue(prompt.contains("Senin, 7 Des 2026: total 1050 kcal"))
        assertTrue(prompt.contains("- 08:00 Sarapan: Oatmeal, 400 kcal"))
        assertTrue(prompt.contains("Selasa, 8 Des 2026: tidak ada catatan"))
        assertTrue(prompt.contains("tingkat aktivitas: Sedang"))
        assertFalse(prompt.contains("Breakfast"))
    }

    @Test
    fun hashDiffersByLanguageButEnglishIsUnchanged() {
        val base = weekInput(weekEntries)
        assertNotEquals(insightDataHash(base), insightDataHash(base, indonesian = true))
        assertEquals(insightDataHash(base), insightDataHash(base, indonesian = false))
    }

    @Test
    fun parsesAnswerWrappedInCodeFence() {
        val text = """
            Here you go:
            ```json
            {"summary": "Good week.", "highlights": [{"title": "Weekend", "detail": "Saturday was high."}], "suggestions": ["Eat more protein."]}
            ```
        """.trimIndent()
        val insight = parseInsight(text)
        assertEquals("Good week.", insight.summary)
        assertEquals(listOf("Weekend" to "Saturday was high."), insight.highlights)
        assertEquals(listOf("Eat more protein."), insight.suggestions)
    }

    @Test(expected = AiException::class)
    fun emptyAnswerIsAnError() {
        parseInsight("""{"summary": "", "highlights": [], "suggestions": []}""")
    }
}
