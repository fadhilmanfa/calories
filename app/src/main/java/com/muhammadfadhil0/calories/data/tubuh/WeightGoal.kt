package com.muhammadfadhil0.calories.data.tubuh

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/** A weekly weight-change pace. About 7,700 kcal per kg, so 1 kg/week ≈ 1,000 kcal/day off maintenance. */
data class Pace(val kgPerWeek: Double, val label: String) {
    // 4.3 weeks a month, shown rounded so it reads like "±2 kg per month".
    val kgPerMonth: Double get() = (kgPerWeek * 4.3 * 2).roundToInt() / 2.0
    val kcalPerDay: Int get() = (kgPerWeek * 1000).roundToInt()
}

val PACES = listOf(Pace(0.25, "Light"), Pace(0.5, "Moderate"), Pace(0.75, "Fast"), Pace(1.0, "Extreme"))
const val DEFAULT_PACE = 0.5

// Gaining faster than this is mostly fat, so only Light and Moderate apply.
private const val MAX_GAIN_PACE = 0.5

// Within this many kg the goal is to keep weight, so no pace is needed (same rule as the server prompt).
private const val MAINTAIN_MARGIN_KG = 1.0

enum class GoalDirection { Lose, Gain, Maintain }

fun goalDirection(weightKg: Double, targetKg: Double) = when {
    abs(targetKg - weightKg) < MAINTAIN_MARGIN_KG -> GoalDirection.Maintain
    targetKg < weightKg -> GoalDirection.Lose
    else -> GoalDirection.Gain
}

fun pacesFor(direction: GoalDirection) =
    if (direction == GoalDirection.Gain) PACES.filter { it.kgPerWeek <= MAX_GAIN_PACE } else PACES

/** [kgPerWeek] if it's allowed for [direction], else the nearest pace that is. */
fun paceFor(direction: GoalDirection, kgPerWeek: Double): Pace {
    val options = pacesFor(direction)
    return options.minBy { abs(it.kgPerWeek - kgPerWeek) }
}

/** Body mass index: kg divided by height in metres squared. */
fun bmi(heightCm: Double, weightKg: Double): Double = weightKg / ((heightCm / 100) * (heightCm / 100))

// WHO adult ranges.
const val BMI_HEALTHY_MIN = 18.5
const val BMI_HEALTHY_MAX = 25.0 // exclusive: 25 and above is overweight

fun isHealthyWeight(heightCm: Double, weightKg: Double) = bmi(heightCm, weightKg).let { it >= BMI_HEALTHY_MIN && it < BMI_HEALTHY_MAX }

/** Healthy weight for [heightCm]: BMI 18.5–24.9, rounded inward to whole kg. */
fun healthyWeightRange(heightCm: Double): IntRange {
    val meters = heightCm / 100
    return ceil(18.5 * meters * meters).toInt()..(24.9 * meters * meters).toInt()
}

fun activityFactor(activity: String) = when (activity) {
    "Low" -> 1.375
    "High" -> 1.725
    else -> 1.55
}

/** Mifflin-St Jeor resting calories. */
fun bmrKcal(sex: String, age: Int, heightCm: Double, weightKg: Double): Double =
    10 * weightKg + 6.25 * heightCm - 5 * age + sexConstant(sex)

fun sexConstant(sex: String) = if (sex == "Female") -161 else 5

/** Calories that keep the current weight: BMR × activity factor. */
fun maintenanceKcal(sex: String, age: Int, heightCm: Double, weightKg: Double, activity: String): Int =
    (bmrKcal(sex, age, heightCm, weightKg) * activityFactor(activity)).roundToInt()

/**
 * Every step of the automatic daily goal, kept so the info dialog can show the working with the
 * user's own numbers. [adjustment] is negative when losing, positive when gaining, 0 when keeping weight.
 */
data class CalorieBreakdown(
    val sex: String,
    val age: Int,
    val heightCm: Double,
    val weightKg: Double,
    val activity: String,
    val bmr: Double,
    val factor: Double,
    val maintenance: Int,
    val direction: GoalDirection,
    val pace: Pace?,
    val adjustment: Int,
    val beforeMinimum: Int,
    val minimum: Int,
    val goal: Int
) {
    val cappedByMinimum: Boolean get() = beforeMinimum < minimum
}

// Gaining adds at most this much, so the surplus is mostly muscle rather than fat.
private const val MAX_SURPLUS_KCAL = 500

/** The automatic daily goal: maintenance adjusted by the pace toward [targetKg], never below the minimum. */
fun calorieBreakdown(
    sex: String, age: Int, heightCm: Double, weightKg: Double, targetKg: Double, activity: String, paceKgPerWeek: Double
): CalorieBreakdown {
    val bmr = bmrKcal(sex, age, heightCm, weightKg)
    val factor = activityFactor(activity)
    val maintenance = (bmr * factor).roundToInt()
    val direction = goalDirection(weightKg, targetKg)
    val pace = if (direction == GoalDirection.Maintain) null else paceFor(direction, paceKgPerWeek)
    val adjustment = when (direction) {
        GoalDirection.Lose -> -pace!!.kcalPerDay
        GoalDirection.Gain -> minOf(pace!!.kcalPerDay, MAX_SURPLUS_KCAL)
        GoalDirection.Maintain -> 0
    }
    val beforeMinimum = maintenance + adjustment
    val minimum = minimumKcal(sex)
    val goal = ((maxOf(beforeMinimum, minimum) / 10.0).roundToInt() * 10)
    return CalorieBreakdown(
        sex, age, heightCm, weightKg, activity, bmr, factor, maintenance, direction, pace, adjustment, beforeMinimum, minimum, goal
    )
}

/** grams of protein per kg of body weight for each activity level (see autoProteinGoal). */
fun proteinPerKg(activity: String) = when (activity) {
    "Low" -> 1.2
    "High" -> 1.6
    else -> 1.4
}

fun minimumKcal(sex: String) = if (sex == "Female") 1200 else 1500

data class GoalEstimate(val weeks: Int, val date: LocalDate, val kgPerWeek: Double, val cappedByMinimum: Boolean)

/**
 * How long reaching [targetKg] takes at [pace]. When losing, the daily minimum can hold the deficit
 * below the chosen pace; the estimate then uses the slower real pace so the date isn't impossible.
 */
fun estimateGoal(
    sex: String, age: Int, heightCm: Double, weightKg: Double, targetKg: Double, activity: String, pace: Pace,
    today: LocalDate = LocalDate.now()
): GoalEstimate? {
    val direction = goalDirection(weightKg, targetKg)
    if (direction == GoalDirection.Maintain) return null
    var kgPerWeek = pace.kgPerWeek
    var capped = false
    if (direction == GoalDirection.Lose) {
        val room = maintenanceKcal(sex, age, heightCm, weightKg, activity) - minimumKcal(sex)
        val possible = room.coerceAtLeast(0) / 1000.0
        if (possible < kgPerWeek) {
            kgPerWeek = possible
            capped = true
        }
    }
    if (kgPerWeek <= 0) return null
    val weeks = ceil(abs(weightKg - targetKg) / kgPerWeek).toInt()
    return GoalEstimate(weeks, today.plusWeeks(weeks.toLong()), kgPerWeek, capped)
}
