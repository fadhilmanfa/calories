package com.muhammadfadhil0.calories.data.sync

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.muhammadfadhil0.calories.data.AppDatabase
import com.muhammadfadhil0.calories.data.akun.AuthRepository
import com.muhammadfadhil0.calories.data.akun.GuestMigration
import com.muhammadfadhil0.calories.data.notifikasi.WeighInReminder
import com.muhammadfadhil0.calories.data.settingsPrefs
import com.muhammadfadhil0.calories.data.supabase
import com.muhammadfadhil0.calories.ui.widget.CaloriesWidgetUpdater
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException

/**
 * Pushes local changes to Supabase, then pulls changes made elsewhere. Runs only with a network,
 * and retries with backoff, so edits made offline reach the server once the phone is back online.
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        supabase.auth.awaitInitialization()
        val uid = supabase.auth.currentUserOrNull()?.id ?: return Result.success()
        val context = applicationContext
        // A guest just signed in: GuestMigration uploads first, then requests a sync itself.
        if (GuestMigration.isPending(context)) return Result.success()
        val prefs = settingsPrefs(context)

        // Deleting the account: a write now would recreate rows the Edge Function is removing.
        // The window also expires, so a killed app can't leave sync disabled forever.
        val deletingAt = prefs.getLong(AuthRepository.ACCOUNT_DELETING_KEY, 0)
        if (deletingAt > 0 && System.currentTimeMillis() - deletingAt < ACCOUNT_DELETE_WINDOW_MS) {
            return Result.success()
        }
        if (deletingAt > 0) prefs.edit().remove(AuthRepository.ACCOUNT_DELETING_KEY).apply()

        // A different account on this phone starts from an empty cache, never from the previous user's rows.
        if (shouldResetForUser(prefs.getString(LAST_UID, null), uid)) {
            clearLocalCache(context, prefs)
        }
        prefs.edit().putString(LAST_UID, uid).apply()

        // Each step runs on its own: a broken profile shouldn't stop the meal photos, or the other way round.
        var error: String? = null
        suspend fun step(name: String, block: suspend () -> Unit) {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "$name failed", e)
                if (error == null) error = "$name: ${e.message ?: e.javaClass.simpleName}"
            }
        }
        step("ProfileSync") { ProfileSync.sync(context, uid) }
        // Day or time may have been changed on another phone.
        WeighInReminder.schedule(context)
        step("FoodSync.push") { FoodSync.push(context, uid) }
        step("FoodSync.pull") { FoodSync.pull(context, uid) }
        step("WeightSync.push") { WeightSync.push(context, uid) }
        step("WeightSync.pull") { WeightSync.pull(context, uid) }

        // Read by the Profile page; null means the last run had no errors.
        prefs.edit().putString(LAST_SYNC_ERROR, error).apply()
        // Meals or the daily goal may have come from another phone.
        CaloriesWidgetUpdater.refresh(context)
        return if (error == null) Result.success() else Result.retry()
    }

    companion object {
        private const val TAG = "SyncWorker"
        const val WORK_NAME = "sync"
        const val LAST_UID = "last_uid"
        const val LAST_SYNC_ERROR = "last_sync_error"

        /** Long enough for the delete-account call, short enough that a killed app doesn't block sync forever. */
        private const val ACCOUNT_DELETE_WINDOW_MS = 120_000L

        /** Call after every local write that Supabase should get, and when the app opens. */
        fun request(context: Context) {
            val work = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            // Appended, so a write made during a running sync still gets its own pass afterwards.
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, work)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}

/** A first run after upgrading (no stored uid) must not wipe the user's data. */
internal fun shouldResetForUser(lastUid: String?, uid: String): Boolean = lastUid != null && lastUid != uid

/** Food, AI output and cursors belong to the account that wrote them; settings are re-pulled from the new one. */
private suspend fun clearLocalCache(context: Context, prefs: SharedPreferences) = withContext(Dispatchers.IO) {
    val db = AppDatabase.get(context)
    db.foodDao().clear()
    db.weightDao().clear()
    db.aiLogDao().clear()
    db.aiInsightDao().clearAll()
    File(context.filesDir, "scans").deleteRecursively()
    File(context.filesDir, "ai_logs").deleteRecursively()
    prefs.edit().apply {
        prefs.all.keys.filter {
            it == FoodSync.CURSOR_KEY || it.startsWith(FoodSync.CURSOR_PREFIX) || it.startsWith(WeightSync.CURSOR_PREFIX)
        }.forEach(::remove)
        (ProfileSync.KEYS + ProfileSync.DIRTY_KEY + ProfileSync.USER_KEY).forEach(::remove)
        remove(AuthRepository.PASSWORD_RECOVERY_KEY)
    }.apply()
}
