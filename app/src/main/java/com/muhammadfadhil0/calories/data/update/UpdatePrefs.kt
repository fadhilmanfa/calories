package com.muhammadfadhil0.calories.data.update

import android.content.Context
import com.muhammadfadhil0.calories.data.settingsPrefs

// Local only: none of this is synced to Supabase.
private const val KEY_PENDING_STEP = "pending_update_step"
private const val KEY_SNOOZED_UNTIL = "update_snoozed_until"
private const val SNOOZE_MS = 24 * 60 * 60 * 1000L

/** Toggling the install switch can restart the app's process; this lets the sheet reopen where it was. */
var Context.pendingUpdateStep: String?
    get() = settingsPrefs(this).getString(KEY_PENDING_STEP, null)
    set(value) = settingsPrefs(this).edit().apply {
        if (value == null) remove(KEY_PENDING_STEP) else putString(KEY_PENDING_STEP, value)
    }.apply()

/** "Later" hides an optional update for a day. */
fun snoozeUpdate(context: Context) =
    settingsPrefs(context).edit().putLong(KEY_SNOOZED_UNTIL, System.currentTimeMillis() + SNOOZE_MS).apply()

fun shouldOfferUpdate(context: Context, info: UpdateInfo): Boolean =
    info.required || context.pendingUpdateStep != null ||
        System.currentTimeMillis() >= settingsPrefs(context).getLong(KEY_SNOOZED_UNTIL, 0L)
