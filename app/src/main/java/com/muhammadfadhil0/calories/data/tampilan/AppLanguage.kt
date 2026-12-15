package com.muhammadfadhil0.calories.data.tampilan

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import com.muhammadfadhil0.calories.data.settingsPrefs
import com.muhammadfadhil0.calories.ui.widget.CaloriesWidgetUpdater
import java.util.Locale

/**
 * Languages the app ships. Stored by [name]; local to this phone, never synced.
 * Android's resource code for Indonesian is "in" (it also matches "id").
 */
enum class AppLanguage(val tag: String?) {
    System(null), English("en"), Indonesian("in");

    companion object {
        fun from(value: String?) = entries.firstOrNull { it.name == value } ?: System
        fun fromTag(tag: String?) = when (tag?.substringBefore('-')) {
            "in", "id" -> Indonesian
            "en" -> English
            else -> System
        }
    }
}

private const val KEY_LANGUAGE = "language"

/** The user's choice. Android 13+ keeps it in the system (Settings → App languages); older versions in prefs. */
fun appLanguage(context: Context): AppLanguage =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
        if (locales.isEmpty) AppLanguage.System else AppLanguage.fromTag(locales[0].toLanguageTag())
    } else {
        AppLanguage.from(settingsPrefs(context).getString(KEY_LANGUAGE, null))
    }

/** Saves [language] and redraws [activity] in it (Android 13+ recreates it on its own). */
fun setAppLanguage(activity: Activity, language: AppLanguage) {
    settingsPrefs(activity).edit().putString(KEY_LANGUAGE, language.name).apply()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val locales = language.tag?.let { LocaleList.forLanguageTags(it) } ?: LocaleList.getEmptyLocaleList()
        activity.getSystemService(LocaleManager::class.java).applicationLocales = locales
    } else {
        activity.recreate()
    }
    CaloriesWidgetUpdater.request(activity)
}

/**
 * [base] with the chosen language applied. Needed below Android 13, where the system has no per-app
 * language; there it also sets the default Locale so date formats follow. Android 13+ does both itself.
 */
fun localizedContext(base: Context): Context {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
    val tag = appLanguage(base).tag ?: return base
    val locale = Locale.forLanguageTag(tag)
    Locale.setDefault(locale)
    val config = Configuration(base.resources.configuration).apply { setLocale(locale) }
    return base.createConfigurationContext(config)
}

/** True when [context] shows Indonesian, so AI prompts and replies match the UI. */
fun isIndonesian(context: Context): Boolean =
    context.resources.configuration.locales[0].language.let { it == "in" || it == "id" }
