package com.muhammadfadhil0.calories.data.ai

import android.content.Context
import com.muhammadfadhil0.calories.data.settingsPrefs

const val DEFAULT_MODEL = "claude-opus-5-5"

/** Base URL of the OpenAI-compatible API for each provider; empty for Custom. */
fun defaultEndpointFor(provider: String): String = when (provider) {
    "Claude" -> "https://api.anthropic.com"
    "Gemini" -> "https://generativelanguage.googleapis.com/v1beta/openai"
    "OpenAI" -> "https://api.openai.com/v1"
    "OpenRouter" -> "https://openrouter.ai/api/v1"
    else -> ""
}

/** Scan settings: which AI provider analyzes meal photos. Read by FoodAnalyzer and the AI & scan page. */
class AiSettings(context: Context) {
    // shortcut: API key is plain text in app-private SharedPreferences; use Android Keystore if the key guards paid usage.
    private val prefs = settingsPrefs(context)

    var apiKey: String
        get() = prefs.getString("api_key", "").orEmpty()
        set(value) = prefs.edit().putString("api_key", value).apply()

    var provider: String
        get() = prefs.getString("provider", "Claude").orEmpty()
        set(value) = prefs.edit().putString("provider", value).apply()

    var endpoint: String
        get() = prefs.getString("endpoint", "").orEmpty()
        set(value) = prefs.edit().putString("endpoint", value).apply()

    var model: String
        get() = prefs.getString("model", "").orEmpty()
        set(value) = prefs.edit().putString("model", value).apply()

    /** On: the scan sheet captures by itself once food is in view. Off: the user taps a shutter button. */
    var autoCapture: Boolean
        get() = prefs.getBoolean("auto_capture", true)
        set(value) = prefs.edit().putBoolean("auto_capture", value).apply()

    /** Set by "Don't ask again" on the Analysis sheet: send the food log to the AI without asking first. */
    var skipInsightConsent: Boolean
        get() = prefs.getBoolean("skip_insight_consent", false)
        set(value) = prefs.edit().putBoolean("skip_insight_consent", value).apply()

    /** Switching provider also resets the endpoint, except Custom which keeps the user's own. */
    fun selectProvider(selected: String) {
        provider = selected
        if (selected != "Custom") endpoint = defaultEndpointFor(selected)
    }
}
