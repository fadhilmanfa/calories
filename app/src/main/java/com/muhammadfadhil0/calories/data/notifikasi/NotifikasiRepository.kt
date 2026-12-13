package com.muhammadfadhil0.calories.data.notifikasi

import android.content.Context
import com.muhammadfadhil0.calories.data.settingsPrefs
import com.muhammadfadhil0.calories.data.sync.ProfileSync
import java.time.DayOfWeek

/** Profile → Notifications. Every change reschedules the reminder. */
class NotifikasiRepository(context: Context) {
    private val context = context.applicationContext
    private val prefs = settingsPrefs(context)

    /** Weekly weigh-in reminder on/off. Reuses the older "reminders" switch, already synced to Supabase. */
    var weighInReminder: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) = save { putBoolean(KEY_ENABLED, value) }

    var weighInDay: DayOfWeek
        get() = DayOfWeek.of(prefs.getInt(KEY_DAY, DayOfWeek.MONDAY.value).coerceIn(1, 7))
        set(value) = save { putInt(KEY_DAY, value.value) }

    /** Minutes after midnight, local time. */
    var weighInTime: Int
        get() = prefs.getInt(KEY_TIME, DEFAULT_TIME).coerceIn(0, 24 * 60 - 1)
        set(value) = save { putInt(KEY_TIME, value) }

    private fun save(block: android.content.SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        ProfileSync.markDirty(context)
        WeighInReminder.schedule(context)
    }

    companion object {
        const val KEY_ENABLED = "reminders"
        const val KEY_DAY = "weigh_in_day"
        const val KEY_TIME = "weigh_in_time"
        // Morning, before breakfast: the most comparable weight from week to week.
        const val DEFAULT_TIME = 7 * 60
    }
}
