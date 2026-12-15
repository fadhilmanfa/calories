package com.muhammadfadhil0.calories.data.sync

import android.content.Context
import android.content.SharedPreferences
import com.muhammadfadhil0.calories.data.settingsPrefs
import com.muhammadfadhil0.calories.data.akun.SEXES
import com.muhammadfadhil0.calories.data.ai.AI_PLAN_KEY
import com.muhammadfadhil0.calories.data.ai.AiPlan
import com.muhammadfadhil0.calories.data.supabase
import com.muhammadfadhil0.calories.data.tubuh.MealSchedule
import com.muhammadfadhil0.calories.data.tubuh.PACES
import com.muhammadfadhil0.calories.data.tubuh.ageOn
import com.muhammadfadhil0.calories.ui.widget.CaloriesWidgetUpdater
import io.github.jan.supabase.postgrest.from
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.Locale

/** A row of `public.profiles`: Account, Body & goal and Display settings. AI settings never leave the phone, except the chosen AI plan. */
// Every column is optional: a row created by the auth trigger only has defaults, and a missing
// column must not fail the whole pull.
@Serializable
private data class RemoteProfile(
    val name: String? = null,
    val sex: String? = null,
    val age: Int? = null,
    // Postgres `date`, e.g. "1999-03-12".
    @SerialName("birth_date") val birthDate: String? = null,
    val height: Double? = null,
    val weight: Double? = null,
    @SerialName("target_weight") val targetWeight: Double? = null,
    @SerialName("daily_goal") val dailyGoal: Int? = null,
    @SerialName("daily_goal_auto") val dailyGoalAuto: Boolean? = null,
    val activity: String? = null,
    val pace: Double? = null,
    @SerialName("protein_goal") val proteinGoal: Int? = null,
    val theme: String? = null,
    val reminders: Boolean? = null,
    @SerialName("weigh_in_day") val weighInDay: Int? = null,
    @SerialName("weigh_in_time") val weighInTime: String? = null,
    val onboarded: Boolean? = null,
    @SerialName("ai_plan") val aiPlan: String? = null,
    // Postgres `time`, e.g. "07:30:00".
    @SerialName("breakfast_start") val breakfastStart: String? = null,
    @SerialName("breakfast_end") val breakfastEnd: String? = null,
    @SerialName("lunch_start") val lunchStart: String? = null,
    @SerialName("lunch_end") val lunchEnd: String? = null,
    @SerialName("dinner_start") val dinnerStart: String? = null,
    @SerialName("dinner_end") val dinnerEnd: String? = null
) {
    val mealTimes
        get() = mapOf(
            "breakfast_start" to breakfastStart, "breakfast_end" to breakfastEnd,
            "lunch_start" to lunchStart, "lunch_end" to lunchEnd,
            "dinner_start" to dinnerStart, "dinner_end" to dinnerEnd
        )
}

/**
 * The settings repositories keep reading SharedPreferences; this mirrors those keys to Supabase.
 * A local change sets [DIRTY_KEY] and wins over the server until it has been pushed.
 */
object ProfileSync {
    const val DIRTY_KEY = "profile_dirty"
    const val USER_KEY = "sync_user"

    /** Prefs keys stored in `profiles`; cleared on sign-out. */
    val KEYS = listOf(
        "name", "sex", "age", "birth_date", "height", "weight", "target_weight", "daily_goal", "daily_goal_auto", "activity", "pace", "protein_goal", "theme", "reminders", "weigh_in_day", "weigh_in_time", "onboarded", AI_PLAN_KEY
    ) + MealSchedule.KEYS

    /** Called by every settings setter that Supabase should get. */
    fun markDirty(context: Context) {
        settingsPrefs(context).edit().putLong(DIRTY_KEY, System.nanoTime()).apply()
        SyncWorker.request(context)
        CaloriesWidgetUpdater.request(context)
    }

    internal suspend fun sync(context: Context, uid: String) {
        val prefs = settingsPrefs(context)
        // Settings made on another account must not be pushed into this one.
        if (prefs.getString(USER_KEY, null) != uid) {
            prefs.edit().putString(USER_KEY, uid).apply()
            pull(prefs, uid)
        } else if (prefs.contains(DIRTY_KEY)) {
            push(prefs, uid)
        } else {
            pull(prefs, uid)
        }
    }

    private suspend fun push(prefs: SharedPreferences, uid: String) {
        val stamp = prefs.getLong(DIRTY_KEY, 0)
        val body = buildJsonObject {
            prefs.getString("name", null)?.let { put("name", it) }
            prefs.getString("sex", null)?.takeIf { it in SEXES }?.let { put("sex", it) }
            prefs.getString("age", null)?.toIntOrNull()?.takeIf { it in AGES }?.let { put("age", it) }
            prefs.getString("birth_date", null)?.takeIf { ageOn(it) != null }?.let { put("birth_date", it) }
            prefs.getString("height", null)?.toDoubleOrNull()?.takeIf { it > 0 }?.let { put("height", it) }
            prefs.getString("weight", null)?.toDoubleOrNull()?.takeIf { it > 0 }?.let { put("weight", it) }
            prefs.getString("target_weight", null)?.toDoubleOrNull()?.takeIf { it > 0 }?.let { put("target_weight", it) }
            prefs.getString("daily_goal", null)?.toIntOrNull()?.takeIf { it > 0 }?.let { put("daily_goal", it) }
            prefs.getString("activity", null)?.takeIf { it in ACTIVITIES }?.let { put("activity", it) }
            if (prefs.contains("daily_goal_auto")) put("daily_goal_auto", prefs.getBoolean("daily_goal_auto", true))
            prefs.getString("pace", null)?.toDoubleOrNull()?.takeIf { it in PACE_VALUES }?.let { put("pace", it) }
            if (prefs.contains("protein_goal")) {
                put("protein_goal", prefs.getString("protein_goal", null)?.toIntOrNull()?.takeIf { it > 0 })
            }
            prefs.getString("theme", null)?.takeIf { it in THEMES }?.let { put("theme", it) }
            if (prefs.contains("reminders")) put("reminders", prefs.getBoolean("reminders", true))
            if (prefs.contains("weigh_in_day")) prefs.getInt("weigh_in_day", 1).takeIf { it in 1..7 }?.let { put("weigh_in_day", it) }
            if (prefs.contains("weigh_in_time")) put("weigh_in_time", prefs.getInt("weigh_in_time", 0).toPgTime())
            if (prefs.contains("onboarded")) put("onboarded", prefs.getBoolean("onboarded", false))
            AiPlan.from(prefs.getString(AI_PLAN_KEY, null))?.let { put("ai_plan", it.id) }
            MealSchedule.KEYS.filter(prefs::contains).forEach { put(it, prefs.getInt(it, 0).toPgTime()) }
        }
        if (body.isEmpty()) {
            // Nothing to send; keeping the flag would retry forever.
            prefs.edit().remove(DIRTY_KEY).apply()
            return
        }
        val rows = supabase.from("profiles").update(body) {
            filter { eq("id", uid) }
            select()
        }.decodeList<JsonObject>()
        if (rows.isEmpty()) {
            // Older accounts may predate the auth trigger. Create the row instead of retrying forever.
            val created = supabase.from("profiles").insert(JsonObject(body + ("id" to JsonPrimitive(uid)))) {
                select()
            }.decodeList<JsonObject>()
            if (created.isEmpty()) error("Profile row for $uid is missing")
        }
        // Only clear the flag if nothing was edited while we were pushing.
        if (prefs.getLong(DIRTY_KEY, 0) == stamp) prefs.edit().remove(DIRTY_KEY).apply()
    }

    private suspend fun pull(prefs: SharedPreferences, uid: String) {
        val row = supabase.from("profiles").select { filter { eq("id", uid) } }
            .decodeSingleOrNull<RemoteProfile>() ?: return
        // An edit made while this request was in flight wins.
        if (prefs.contains(DIRTY_KEY)) return
        prefs.edit().apply {
            row.name?.let { putString("name", it) }
            row.sex?.takeIf { it in SEXES }?.let { putString("sex", it) }
            row.age?.let { putString("age", it.toString()) }
            row.birthDate?.takeIf { ageOn(it) != null }?.let { putString("birth_date", it) }
            row.height?.let { putString("height", it.plain()) }
            row.weight?.let { putString("weight", it.plain()) }
            row.targetWeight?.let { putString("target_weight", it.plain()) }
            row.dailyGoal?.let { putString("daily_goal", it.toString()) }
            row.dailyGoalAuto?.let { putBoolean("daily_goal_auto", it) }
            row.pace?.takeIf { it in PACE_VALUES }?.let { putString("pace", it.toString()) }
            row.activity?.takeIf { it in ACTIVITIES }?.let { putString("activity", it) }
            row.proteinGoal?.let { putString("protein_goal", it.toString()) }
            row.theme?.takeIf { it in THEMES }?.let { putString("theme", it) }
            row.reminders?.let { putBoolean("reminders", it) }
            row.weighInDay?.takeIf { it in 1..7 }?.let { putInt("weigh_in_day", it) }
            row.weighInTime?.toMinutes()?.let { putInt("weigh_in_time", it) }
            // A server without the column yet means an account from before Welcome existed.
            putBoolean("onboarded", row.onboarded ?: true)
            AiPlan.from(row.aiPlan)?.let { putString(AI_PLAN_KEY, it.id) }
            row.mealTimes.forEach { (key, time) -> time?.toMinutes()?.let { putInt(key, it) } }
        }.apply()
    }

    private val PACE_VALUES = PACES.map { it.kgPerWeek }.toSet() // matches the profiles check constraint
    private val AGES = 10..120 // matches the profiles check constraint
    private val ACTIVITIES = setOf("Low", "Moderate", "High")
    private val THEMES = setOf("System", "Light", "Dark")

    // 68.0 -> "68", 68.5 -> "68.5", matching what the user would type.
    // Locale.ROOT: some locales would format the digits in another script.
    private fun Int.toPgTime() = String.format(Locale.ROOT, "%02d:%02d", this / 60, this % 60)

    // "07:30:00" -> 450; null for anything unexpected so one bad value doesn't break the pull.
    private fun String.toMinutes(): Int? {
        val parts = split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: return null
        return (hour * 60 + minute).takeIf { hour in 0..23 && minute in 0..59 }
    }

    private fun Double.plain() = if (this % 1.0 == 0.0) toLong().toString() else toString()
}
