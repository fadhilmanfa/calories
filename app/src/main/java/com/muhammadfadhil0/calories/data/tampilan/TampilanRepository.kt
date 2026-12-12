package com.muhammadfadhil0.calories.data.tampilan

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.muhammadfadhil0.calories.data.settingsPrefs
import com.muhammadfadhil0.calories.data.sync.ProfileSync

val THEME_OPTIONS = listOf("System", "Light", "Dark")

class TampilanRepository(context: Context) {
    private val context = context.applicationContext
    private val prefs = settingsPrefs(context)

    /** "System", "Light" or "Dark". */
    var theme: String
        // Older builds stored a dark_mode switch; honour it until a theme is picked.
        get() = prefs.getString(KEY_THEME, null)
            ?: if (prefs.getBoolean("dark_mode", false)) "Dark" else "System"
        set(value) {
            prefs.edit().putString(KEY_THEME, value).apply()
            ProfileSync.markDirty(context)
        }

    companion object {
        const val KEY_THEME = "theme"
    }
}

/**
 * Tells Android 12+ which night mode this app uses, so the launch window and splash already
 * match a Light/Dark choice that differs from the system. Older versions only follow the system there.
 */
fun applyAppNightMode(context: Context, theme: String) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val mode = when (theme) {
        "Dark" -> UiModeManager.MODE_NIGHT_YES
        "Light" -> UiModeManager.MODE_NIGHT_NO
        else -> UiModeManager.MODE_NIGHT_AUTO
    }
    // The system persists this, so only call it when the choice changed (UiModeManager.nightMode reports
    // the system's mode, not the app's, so it can't tell us that).
    val prefs = settingsPrefs(context)
    if (prefs.getString("applied_theme", null) == theme) return
    context.getSystemService(UiModeManager::class.java).setApplicationNightMode(mode)
    prefs.edit().putString("applied_theme", theme).apply()
}

/** Saved theme choice, updated as soon as it changes on the Display page. */
@Composable
fun rememberThemeSetting(context: Context): State<String> {
    val repo = remember(context) { TampilanRepository(context) }
    val state = remember(repo) { mutableStateOf(repo.theme) }
    DisposableEffect(context) {
        // Kept in a local: SharedPreferences holds listeners weakly.
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == TampilanRepository.KEY_THEME) state.value = repo.theme
        }
        val prefs = settingsPrefs(context)
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return state
}
