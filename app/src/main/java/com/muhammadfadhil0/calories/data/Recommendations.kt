package com.muhammadfadhil0.calories.data

/** Rule-based tips for one day of [entries]; runs on device until a backend can give smarter advice. */
fun recommendationsFor(entries: List<FoodEntry>, goal: Int): List<String> {
    if (entries.isEmpty()) return listOf("Nothing logged yet. Scan a meal to get insights.")

    val total = entries.sumOf { it.kcal }
    val proteinKcal = entries.sumOf { it.proteinG } * 4
    val carbsKcal = entries.sumOf { it.carbsG } * 4
    val fatKcal = entries.sumOf { it.fatG } * 9
    // Shares use macro energy, not logged kcal, so they always add up to 100%.
    val macroKcal = (proteinKcal + carbsKcal + fatKcal).coerceAtLeast(1)

    val tips = mutableListOf<String>()
    when {
        total > goal -> tips += "You're ${total - goal} kcal over your goal. Try a lighter next meal."
        total < goal / 2 -> tips += "You've eaten well under your goal. Make sure you're getting enough energy."
    }
    if (proteinKcal * 100 < macroKcal * 15) tips += "Protein is low. Add eggs, chicken, fish, tofu or tempeh."
    if (fatKcal * 100 > macroKcal * 35) tips += "Fat is high. Choose grilled or steamed over fried food."
    if (carbsKcal * 100 > macroKcal * 60) tips += "Carbs are high. Swap some rice or noodles for vegetables."
    if (entries.none { it.mealType == "Breakfast" }) tips += "No breakfast logged. A morning meal helps avoid overeating later."
    val snackKcal = entries.filter { it.mealType == "Snack" }.sumOf { it.kcal }
    if (snackKcal * 100 > total * 25) tips += "Snacks are over a quarter of your day. Try fruit or nuts instead."

    return tips.ifEmpty { listOf("Nicely balanced day. Keep it up!") }
}

/** Same rules as [recommendationsFor], applied to a week or month's daily averages. */
fun recommendationsForPeriod(summary: PeriodSummary, goal: Int, proteinGoal: Int): List<String> {
    if (summary.loggedDays == 0) return listOf("Nothing logged in this period. Scan a meal to get insights.")

    val proteinKcal = summary.avgProteinG * 4
    val carbsKcal = summary.avgCarbsG * 4
    val fatKcal = summary.avgFatG * 9
    val macroKcal = (proteinKcal + carbsKcal + fatKcal).coerceAtLeast(1)

    val tips = mutableListOf<String>()
    // Averages from one or two days say little, so ask for more logging first.
    if (summary.loggedDays * 2 < summary.elapsedDays) {
        tips += "You logged ${summary.loggedDays} of ${summary.elapsedDays} days. Log more days for a reliable picture."
    }
    when {
        summary.avgKcal > goal -> tips += "You're averaging ${summary.avgKcal - goal} kcal/day over your goal."
        summary.avgKcal < goal / 2 -> tips += "Your daily average is well under your goal. Make sure you're getting enough energy."
    }
    if (summary.overDays > 0 && summary.overDays * 2 >= summary.loggedDays) {
        tips += "You went over your goal on ${summary.overDays} of ${summary.loggedDays} logged days."
    }
    if (summary.avgProteinG < proteinGoal * 8 / 10) {
        tips += "Protein averages ${summary.avgProteinG} g/day, below your ${proteinGoal} g goal. Add eggs, chicken, fish, tofu or tempeh."
    }
    if (fatKcal * 100 > macroKcal * 35) tips += "Fat is high on average. Choose grilled or steamed over fried food."
    if (carbsKcal * 100 > macroKcal * 60) tips += "Carbs are high on average. Swap some rice or noodles for vegetables."
    val snackKcal = summary.kcalByMealType.firstOrNull { it.first == "Snack" }?.second ?: 0
    if (snackKcal * 100 > summary.totalKcal * 25) tips += "Snacks are over a quarter of your calories. Try fruit or nuts instead."

    return tips.ifEmpty { listOf("Nicely balanced period. Keep it up!") }
}
