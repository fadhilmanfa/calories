package com.muhammadfadhil0.calories.ui.widget

import android.content.Context
import android.content.Intent
import com.muhammadfadhil0.calories.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What a widget tap asked the app to open. */
enum class WidgetAction { SCAN, MANUAL, WEEK_ANALYSIS }

/**
 * Hands a widget tap to the app: MainActivity sets it from the launch intent and CaloriesApp runs it
 * once it is on screen, then clears it.
 */
object WidgetLaunch {
    private const val EXTRA = "widget_action"
    private val _pending = MutableStateFlow<WidgetAction?>(null)
    val pending: StateFlow<WidgetAction?> = _pending

    fun intent(context: Context, action: WidgetAction): Intent =
        Intent(context, MainActivity::class.java)
            // A distinct action per target keeps the PendingIntents apart.
            .setAction("${context.packageName}.WIDGET_${action.name}")
            .putExtra(EXTRA, action.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    /** Reads and strips the extra, so a recreated activity doesn't act on it again. */
    fun consumeIntent(intent: Intent?) {
        val name = intent?.getStringExtra(EXTRA) ?: return
        intent.removeExtra(EXTRA)
        _pending.value = WidgetAction.entries.firstOrNull { it.name == name }
    }

    fun clear() {
        _pending.value = null
    }
}
