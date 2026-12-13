package com.muhammadfadhil0.calories.data

import android.content.Context
import android.content.SharedPreferences

// One file shared by every settings group; key names are unchanged so saved values survive.
fun settingsPrefs(context: Context): SharedPreferences =
    context.getSharedPreferences("settings", Context.MODE_PRIVATE)
