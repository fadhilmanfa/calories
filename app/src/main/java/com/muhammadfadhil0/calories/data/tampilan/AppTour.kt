package com.muhammadfadhil0.calories.data.tampilan

import android.content.Context
import com.muhammadfadhil0.calories.BuildConfig
import com.muhammadfadhil0.calories.data.AppDatabase
import com.muhammadfadhil0.calories.data.settingsPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The first-run tour after Welcome. Local to this phone, never synced: an account whose profile
 * comes from the server never went through Welcome here, so it gets no tour.
 */
object AppTour {
    private const val KEY_PENDING = "tour_pending"
    private const val KEY_DEMO_UUID = "tour_demo_uuid"

    // Debug builds show the tour on every app start, so it can be checked without reinstalling.
    fun isPending(context: Context) = BuildConfig.DEBUG || settingsPrefs(context).getBoolean(KEY_PENDING, false)

    fun markPending(context: Context) {
        settingsPrefs(context).edit().putBoolean(KEY_PENDING, true).apply()
    }

    /** Remembers the sample meal saved during the tour, so [finish] can remove it. */
    fun rememberDemoMeal(context: Context, uuid: String) {
        settingsPrefs(context).edit().putString(KEY_DEMO_UUID, uuid).apply()
    }

    /** Ends the tour and removes the sample meal. Also run on start, in case the app died mid-tour. */
    suspend fun finish(context: Context) {
        val prefs = settingsPrefs(context)
        val uuid = prefs.getString(KEY_DEMO_UUID, null)
        prefs.edit().remove(KEY_PENDING).remove(KEY_DEMO_UUID).apply()
        if (uuid == null) return
        withContext(Dispatchers.IO) {
            val dao = AppDatabase.get(context).foodDao()
            // Saved without pendingSync, so it never reached Supabase: a local delete is enough.
            dao.byUuid(uuid)?.let { entry ->
                dao.hardDelete(entry.id)
                if (entry.photoPath.isNotEmpty()) File(entry.photoPath).delete()
            }
        }
    }

    /** Removes a sample meal left by a tour that was cut short, without ending a tour still to come. */
    suspend fun cleanUpDemoMeal(context: Context) {
        if (settingsPrefs(context).getString(KEY_DEMO_UUID, null) != null) finish(context)
    }
}
