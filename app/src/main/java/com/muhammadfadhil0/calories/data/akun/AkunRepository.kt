package com.muhammadfadhil0.calories.data.akun

import android.content.Context
import com.muhammadfadhil0.calories.data.settingsPrefs
import com.muhammadfadhil0.calories.data.sync.ProfileSync

class AkunRepository(context: Context) {
    private val context = context.applicationContext
    private val prefs = settingsPrefs(context)

    var name: String
        get() = prefs.getString("name", "Your name").orEmpty()
        set(value) {
            prefs.edit().putString("name", value.trim()).apply()
            ProfileSync.markDirty(context)
        }

    /** "Male", "Female", or "" when not entered yet; used for the calorie recommendation. */
    var sex: String
        get() = prefs.getString("sex", "").orEmpty()
        set(value) {
            prefs.edit().putString("sex", value).apply()
            ProfileSync.markDirty(context)
        }
}

val SEXES = listOf("Male", "Female")
