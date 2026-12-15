package com.muhammadfadhil0.calories.ui.widget

import android.content.Context
import android.os.Build
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.muhammadfadhil0.calories.data.settingsPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.reflect.KClass

/**
 * Hands the widget picker a rendered preview of each widget (Android 15+; older pickers show the
 * app icon). The system drops these on every install or update and rate-limits setting them, so
 * this runs once per install (keyed by its time) and again on a later launch if a call was refused.
 * Local only: nothing here is synced.
 */
object WidgetPreviews {
    private const val KEY = "widget_previews_installed_at"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val receivers: List<KClass<out GlanceAppWidgetReceiver>> = listOf(
        CaloriesWidgetReceiver::class,
        QuickAddWidgetReceiver::class,
        WeekWidgetReceiver::class,
        ProteinWidgetReceiver::class
    )

    fun publishIfNeeded(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val app = context.applicationContext
        val prefs = settingsPrefs(app)
        val installed = app.packageManager.getPackageInfo(app.packageName, 0).lastUpdateTime
        if (prefs.getLong(KEY, 0L) == installed) return
        scope.launch {
            val manager = GlanceAppWidgetManager(app)
            val allSet = receivers.all { receiver ->
                runCatching { manager.setWidgetPreviews(receiver) }.getOrNull() ==
                    GlanceAppWidgetManager.SET_WIDGET_PREVIEWS_RESULT_SUCCESS
            }
            if (allSet) prefs.edit().putLong(KEY, installed).apply()
        }
    }
}
