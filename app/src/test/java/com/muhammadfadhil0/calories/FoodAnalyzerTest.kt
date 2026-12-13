package com.muhammadfadhil0.calories

import com.muhammadfadhil0.calories.data.PhotoProblem
import com.muhammadfadhil0.calories.data.PhotoRejectedException
import com.muhammadfadhil0.calories.data.parseAnalysis
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class FoodAnalyzerTest {
    private fun rejection(text: String): PhotoRejectedException = try {
        parseAnalysis(text)
        fail("Expected the photo to be rejected")
        throw AssertionError()
    } catch (e: PhotoRejectedException) {
        e
    }

    @Test
    fun unclearPhotoCarriesTheAiTip() {
        val e = rejection("""{"photo_status": "unclear", "retake_tip": "Turn on more light.", "name": "", "kcal": 0, "protein_g": 0, "carbs_g": 0, "fat_g": 0, "items": []}""")
        assertEquals(PhotoProblem.Unclear, e.problem)
        assertEquals("Turn on more light.", e.tip)
    }

    @Test
    fun notFoodIsRejected() {
        assertEquals(PhotoProblem.NotFood, rejection("""{"photo_status": "not_food", "retake_tip": ""}""").problem)
    }

    @Test
    fun olderIsFoodFalseAnswerStillCountsAsNotFood() {
        assertEquals(PhotoProblem.NotFood, rejection("""{"is_food": false, "name": ""}""").problem)
    }

    @Test
    fun okPhotoIsParsed() {
        val analysis = parseAnalysis(
            """{"photo_status": "ok", "retake_tip": "", "name": "Fried rice", "kcal": 520, "protein_g": 18, "carbs_g": 68, "fat_g": 19,
               "items": [{"name": "Rice", "grams": 200, "kcal": 260}]}"""
        )
        assertEquals("Fried rice", analysis.name)
        assertEquals(520, analysis.kcal)
        assertEquals(1, analysis.items.size)
    }
}
