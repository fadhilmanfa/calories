package com.muhammadfadhil0.calories.data

import androidx.annotation.StringRes
import com.muhammadfadhil0.calories.R

/** One tip as a string resource and its format args, so the UI shows it in the current language. */
data class Tip(@StringRes val res: Int, val args: List<Any> = emptyList())

/** Rule-based tips for one day of [entries]; runs on device until a backend can give smarter advice. */
fun recommendationsFor(entries: List<FoodEntry>, goal: Int): List<Tip> {
    if (entries.isEmpty()) return listOf(Tip(R.string.tip_day_empty))

    val total = entries.sumOf { it.kcal }
    val proteinKcal = entries.sumOf { it.proteinG } * 4
    val carbsKcal = entries.sumOf { it.carbsG } * 4
    val fatKcal = entries.sumOf { it.fatG } * 9
    // Shares use macro energy, not logged kcal, so they always add up to 100%.
    val macroKcal = (proteinKcal + carbsKcal + fatKcal).coerceAtLeast(1)

    val tips = mutableListOf<Tip>()
    when {
        total > goal -> tips += Tip(R.string.tip_day_over, listOf(total - goal))
        total < goal / 2 -> tips += Tip(R.string.tip_day_under)
    }
    if (proteinKcal * 100 < macroKcal * 15) tips += Tip(R.string.tip_day_protein_low)
    if (fatKcal * 100 > macroKcal * 35) tips += Tip(R.string.tip_day_fat_high)
    if (carbsKcal * 100 > macroKcal * 60) tips += Tip(R.string.tip_day_carbs_high)
    if (entries.none { it.mealType == "Breakfast" }) tips += Tip(R.string.tip_day_no_breakfast)
    val snackKcal = entries.filter { it.mealType == "Snack" }.sumOf { it.kcal }
    if (snackKcal * 100 > total * 25) tips += Tip(R.string.tip_day_snacks)

    return tips.ifEmpty { listOf(Tip(R.string.tip_day_balanced)) }
}

/** Same rules as [recommendationsFor], applied to a week or month's daily averages. */
fun recommendationsForPeriod(summary: PeriodSummary, goal: Int, proteinGoal: Int): List<Tip> {
    if (summary.loggedDays == 0) return listOf(Tip(R.string.tip_period_empty))

    val proteinKcal = summary.avgProteinG * 4
    val carbsKcal = summary.avgCarbsG * 4
    val fatKcal = summary.avgFatG * 9
    val macroKcal = (proteinKcal + carbsKcal + fatKcal).coerceAtLeast(1)

    val tips = mutableListOf<Tip>()
    // Averages from one or two days say little, so ask for more logging first.
    if (summary.loggedDays * 2 < summary.elapsedDays) {
        tips += Tip(R.string.tip_period_few_days, listOf(summary.loggedDays, summary.elapsedDays))
    }
    when {
        summary.avgKcal > goal -> tips += Tip(R.string.tip_period_over, listOf(summary.avgKcal - goal))
        summary.avgKcal < goal / 2 -> tips += Tip(R.string.tip_period_under)
    }
    if (summary.overDays > 0 && summary.overDays * 2 >= summary.loggedDays) {
        tips += Tip(R.string.tip_period_over_days, listOf(summary.overDays, summary.loggedDays))
    }
    if (summary.avgProteinG < proteinGoal * 8 / 10) {
        tips += Tip(R.string.tip_period_protein_low, listOf(summary.avgProteinG, proteinGoal))
    }
    if (fatKcal * 100 > macroKcal * 35) tips += Tip(R.string.tip_period_fat_high)
    if (carbsKcal * 100 > macroKcal * 60) tips += Tip(R.string.tip_period_carbs_high)
    val snackKcal = summary.kcalByMealType.firstOrNull { it.first == "Snack" }?.second ?: 0
    if (snackKcal * 100 > summary.totalKcal * 25) tips += Tip(R.string.tip_period_snacks)

    return tips.ifEmpty { listOf(Tip(R.string.tip_period_balanced)) }
}
