package com.muhammadfadhil0.calories.data

enum class AnalysisRange { Day, Week, Month }

data class DayTotal(val dayStart: Long, val kcal: Int)

/**
 * One week or month, built from per-day totals.
 * Averages divide by [loggedDays], not calendar days: an empty day is treated as "forgot to log", not as 0 kcal.
 */
data class PeriodSummary(
    /** Every day of the period, future days included (kcal 0), so the chart always has the full width. */
    val days: List<DayTotal>,
    /** Days from the start of the period up to today; the denominator for "x of y days logged". */
    val elapsedDays: Int,
    val loggedDays: Int,
    val totalKcal: Int,
    val avgKcal: Int,
    val onTargetDays: Int,
    val overDays: Int,
    val avgProteinG: Int,
    val avgCarbsG: Int,
    val avgFatG: Int,
    /** kcal per meal type, in [MEAL_TYPES] order, then any unknown type. */
    val kcalByMealType: List<Pair<String, Int>>,
    val highest: DayTotal?,
    val lowest: DayTotal?
)

/** [start, end) of the period holding [anchor]. Day range is a single day. */
fun periodBounds(range: AnalysisRange, anchor: Long): Pair<Long, Long> = when (range) {
    AnalysisRange.Day -> startOfDay(anchor).let { it to addDays(it, 1) }
    AnalysisRange.Week -> startOfWeek(anchor).let { it to addDays(it, 7) }
    AnalysisRange.Month -> startOfMonth(anchor).let { it to addMonths(it, 1) }
}

/** Moves [anchor] by [steps] periods of [range]. */
fun shiftPeriod(range: AnalysisRange, anchor: Long, steps: Int): Long = when (range) {
    AnalysisRange.Day -> addDays(anchor, steps)
    AnalysisRange.Week -> addDays(anchor, 7 * steps)
    // From the 1st, so 31 Jan + 1 month doesn't skip February.
    AnalysisRange.Month -> addMonths(startOfMonth(anchor), steps)
}

/** Pure so it can be unit tested; [entries] must already be limited to [start, end). */
fun summarize(entries: List<FoodEntry>, start: Long, end: Long, today: Long, goal: Int): PeriodSummary {
    val kcalByDay = entries.groupBy { startOfDay(it.eatenAt) }.mapValues { (_, day) -> day.sumOf { it.kcal } }
    val days = generateSequence(start) { addDays(it, 1) }
        .takeWhile { it < end }
        .map { DayTotal(it, kcalByDay[it] ?: 0) }
        .toList()
    val logged = days.filter { it.kcal > 0 }
    val loggedDays = logged.size
    fun avg(total: Int) = if (loggedDays == 0) 0 else total / loggedDays

    val byType = entries.groupBy { it.mealType }.mapValues { (_, list) -> list.sumOf { it.kcal } }
    val typeOrder = MEAL_TYPES + (byType.keys - MEAL_TYPES.toSet()).sorted()

    val total = entries.sumOf { it.kcal }
    return PeriodSummary(
        days = days,
        elapsedDays = days.count { it.dayStart <= today },
        loggedDays = loggedDays,
        totalKcal = total,
        avgKcal = avg(total),
        onTargetDays = logged.count { it.kcal <= goal },
        overDays = logged.count { it.kcal > goal },
        avgProteinG = avg(entries.sumOf { it.proteinG }),
        avgCarbsG = avg(entries.sumOf { it.carbsG }),
        avgFatG = avg(entries.sumOf { it.fatG }),
        kcalByMealType = typeOrder.filter { (byType[it] ?: 0) > 0 }.map { it to byType.getValue(it) },
        highest = logged.maxByOrNull { it.kcal },
        lowest = logged.minByOrNull { it.kcal }
    )
}
