package com.muhammadfadhil0.calories.data.tubuh

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import com.muhammadfadhil0.calories.data.akun.AkunRepository
import com.muhammadfadhil0.calories.data.akun.SEXES
import com.muhammadfadhil0.calories.data.settingsPrefs
import com.muhammadfadhil0.calories.data.sync.ProfileSync
import java.time.LocalDate
import java.time.Period
import java.util.Calendar
import kotlin.math.roundToInt

private const val DEFAULT_DAILY_GOAL = 2000

data class Goals(val kcal: Int, val proteinG: Int)

/**
 * Goals from Body & goal settings. Read once per composition: Home and Analysis leave composition
 * while Profile is open, so edits show when the user comes back. Fixed values in previews.
 */
@Composable
fun rememberGoals(): Goals {
    val context = LocalContext.current
    if (LocalInspectionMode.current) return Goals(DEFAULT_DAILY_GOAL, 95)
    val repo = remember { TubuhRepository(context) }
    val state = remember { mutableStateOf(Goals(repo.dailyGoalKcal, repo.proteinGoalGrams)) }
    // Follows weigh-ins and synced edits: any setting may change the auto goal.
    DisposableEffect(repo) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            state.value = Goals(repo.dailyGoalKcal, repo.proteinGoalGrams)
        }
        repo.prefs.registerOnSharedPreferenceChangeListener(listener)
        state.value = Goals(repo.dailyGoalKcal, repo.proteinGoalGrams)
        onDispose { repo.prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return state.value
}

/**
 * Whether this account has finished the Welcome screen, kept up to date as sync pulls the profile.
 * null until the first pull on this phone has stored it.
 */
@Composable
fun rememberOnboarded(): State<Boolean?> {
    val context = LocalContext.current
    val repo = remember { TubuhRepository(context) }
    val state = remember { mutableStateOf(repo.onboarded) }
    DisposableEffect(repo) {
        // Prefs keep listeners weakly, so this one lives in the effect.
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == ONBOARDED_KEY || key == null) state.value = repo.onboarded
        }
        repo.prefs.registerOnSharedPreferenceChangeListener(listener)
        state.value = repo.onboarded
        onDispose { repo.prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return state
}

private const val ONBOARDED_KEY = "onboarded"

class TubuhRepository(context: Context) {
    private val context = context.applicationContext
    internal val prefs = settingsPrefs(context)

    var height: String
        get() = prefs.getString("height", "170").orEmpty()
        set(value) {
            prefs.edit().putString("height", value).apply()
            ProfileSync.markDirty(context)
        }

    /** ISO date ("1999-03-12"); empty when not entered yet. Age is derived from it. */
    var birthDate: String
        get() = prefs.getString("birth_date", "").orEmpty()
        set(value) {
            // The stored age follows, for older app versions and the profiles.age column.
            prefs.edit().putString("birth_date", value).putString("age", ageOn(value)?.toString().orEmpty()).apply()
            ProfileSync.markDirty(context)
        }

    /** Years: from the birth date when there is one, else the age typed in older versions; empty when unknown. */
    val age: String
        get() = ageOn(birthDate)?.toString() ?: prefs.getString("age", "").orEmpty()

    var weight: String
        get() = prefs.getString("weight", "68").orEmpty()
        set(value) {
            prefs.edit().putString("weight", value).apply()
            ProfileSync.markDirty(context)
        }

    var targetWeight: String
        get() = prefs.getString("target_weight", "63").orEmpty()
        set(value) {
            prefs.edit().putString("target_weight", value).apply()
            ProfileSync.markDirty(context)
        }

    var dailyGoal: String
        get() = prefs.getString("daily_goal", "$DEFAULT_DAILY_GOAL").orEmpty()
        set(value) {
            prefs.edit().putString("daily_goal", value).apply()
            ProfileSync.markDirty(context)
        }

    /** true: the goal follows body data and pace (see calorieBreakdown); false: the user typed [dailyGoal]. */
    var dailyGoalAuto: Boolean
        get() = prefs.getBoolean("daily_goal_auto", true)
        set(value) {
            prefs.edit().putBoolean("daily_goal_auto", value).apply()
            ProfileSync.markDirty(context)
        }

    /** The automatic goal from what's saved, or null while sex, age, height or weights are missing. */
    fun autoBreakdown(): CalorieBreakdown? {
        val sex = AkunRepository(context).sex.takeIf { it in SEXES } ?: return null
        val age = age.toIntOrNull()?.takeIf { it > 0 } ?: return null
        val height = height.toDoubleOrNull()?.takeIf { it > 0 } ?: return null
        val weight = weight.toDoubleOrNull()?.takeIf { it > 0 } ?: return null
        val target = targetWeight.toDoubleOrNull()?.takeIf { it > 0 } ?: return null
        return calorieBreakdown(sex, age, height, weight, target, activity, pace)
    }

    // Auto uses the formula when it can; otherwise (or in manual mode) the stored number.
    val dailyGoalKcal: Int
        get() = (if (dailyGoalAuto) autoBreakdown()?.goal else null)
            ?: dailyGoal.toIntOrNull()?.takeIf { it > 0 } ?: DEFAULT_DAILY_GOAL

    /** kg per week toward the target weight; one of PACES. */
    var pace: Double
        get() = prefs.getString("pace", null)?.toDoubleOrNull() ?: DEFAULT_PACE
        set(value) {
            prefs.edit().putString("pace", value.toString()).apply()
            ProfileSync.markDirty(context)
        }

    var activity: String
        get() = prefs.getString("activity", "Moderate").orEmpty()
        set(value) {
            prefs.edit().putString("activity", value).apply()
            ProfileSync.markDirty(context)
        }

    /** Grams the user typed; empty means the goal follows weight and activity. */
    var proteinGoal: String
        get() = prefs.getString("protein_goal", "").orEmpty()
        set(value) {
            prefs.edit().putString("protein_goal", value).apply()
            ProfileSync.markDirty(context)
        }

    /** When breakfast, lunch and dinner are eaten; decides the meal type of a new scan. */
    var mealSchedule: MealSchedule
        get() = MealSchedule(
            MealSchedule.KEYS.associateWith { prefs.getInt(it, MealSchedule.DEFAULT.minutes.getValue(it)) }
        )
        set(value) {
            prefs.edit().apply { value.minutes.forEach { (key, minute) -> putInt(key, minute) } }.apply()
            ProfileSync.markDirty(context)
        }

    /** Set once the Welcome screen is done; null means not known on this phone yet. */
    var onboarded: Boolean?
        get() = if (prefs.contains(ONBOARDED_KEY)) prefs.getBoolean(ONBOARDED_KEY, false) else null
        set(value) {
            prefs.edit().apply { if (value == null) remove(ONBOARDED_KEY) else putBoolean(ONBOARDED_KEY, value) }.apply()
            ProfileSync.markDirty(context)
        }

    /** The goal in grams: the user's own number, or weight × g/kg for their activity level. */
    val proteinGoalGrams: Int
        get() = proteinGoal.toIntOrNull()?.takeIf { it > 0 }
            ?: autoProteinGoal(weight.toDoubleOrNull() ?: 0.0, activity)
}

// 1.2–1.6 g/kg is the usual range for active adults; more activity sits higher in it.
fun autoProteinGoal(weightKg: Double, activity: String): Int {
    return (weightKg * proteinPerKg(activity)).roundToInt().coerceAtLeast(1)
}

/** Minutes after midnight. [end] is exclusive and may come before [start] for a window that runs past midnight. */
data class MealWindow(val start: Int, val end: Int) {
    operator fun contains(minute: Int) =
        if (start <= end) minute in start until end else minute >= start || minute < end
}

/**
 * Meal times keyed by prefs key ("breakfast_start", ...), which are also the `profiles` column names.
 * The meal types match MEAL_TYPES; a time outside all three windows is a Snack.
 */
data class MealSchedule(val minutes: Map<String, Int>) {
    fun window(meal: String) = MealWindow(minutes.getValue(startKey(meal)), minutes.getValue(endKey(meal)))

    fun with(meal: String, window: MealWindow) =
        MealSchedule(minutes + (startKey(meal) to window.start) + (endKey(meal) to window.end))

    // Overlapping windows: the earlier meal in MEALS wins.
    fun mealTypeAt(timeMillis: Long): String {
        val time = Calendar.getInstance().apply { timeInMillis = timeMillis }
        val minute = time.get(Calendar.HOUR_OF_DAY) * 60 + time.get(Calendar.MINUTE)
        return MEALS.firstOrNull { minute in window(it) } ?: "Snack"
    }

    companion object {
        val MEALS = listOf("Breakfast", "Lunch", "Dinner")
        val KEYS = MEALS.flatMap { listOf(startKey(it), endKey(it)) }

        // The hours the app used before meal times were configurable.
        val DEFAULT = MealSchedule(
            mapOf(
                "breakfast_start" to 4 * 60, "breakfast_end" to 11 * 60,
                "lunch_start" to 11 * 60, "lunch_end" to 16 * 60,
                "dinner_start" to 17 * 60, "dinner_end" to 22 * 60
            )
        )

        private fun startKey(meal: String) = "${meal.lowercase()}_start"
        private fun endKey(meal: String) = "${meal.lowercase()}_end"
    }
}

/** Meal type for a scan eaten at [timeMillis], from the user's meal times. */
fun mealTypeFor(context: Context, timeMillis: Long) = TubuhRepository(context).mealSchedule.mealTypeAt(timeMillis)

/** Whole years from [isoBirthDate] to [today]; null for an empty or malformed date. */
fun ageOn(isoBirthDate: String, today: LocalDate = LocalDate.now()): Int? {
    val born = runCatching { LocalDate.parse(isoBirthDate) }.getOrNull() ?: return null
    return Period.between(born, today).years.takeIf { it >= 0 }
}
