package com.muhammadfadhil0.calories.data.notifikasi

import com.muhammadfadhil0.calories.data.tampilan.localizedContext
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.muhammadfadhil0.calories.MainActivity
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.supabase
import com.muhammadfadhil0.calories.data.tubuh.TubuhRepository
import com.muhammadfadhil0.calories.data.tubuh.isWeighInDue
import io.github.jan.supabase.auth.auth
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit

/**
 * Local weekly weigh-in reminder. WorkManager (not AlarmManager) so it survives reboots without a
 * boot receiver or the exact-alarm permission; a few minutes late is fine for a weekly nudge.
 * Each run posts the notification if it's still due, then queues the next week.
 */
object WeighInReminder {
    private const val WORK_NAME = "weigh_in_reminder"
    private const val CHANNEL_ID = "weigh_in"
    private const val NOTIFICATION_ID = 1001

    /** (Re)queues the next reminder, or cancels it when switched off. Safe to call often. */
    fun schedule(context: Context, policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE) {
        val repo = NotifikasiRepository(context)
        val work = WorkManager.getInstance(context)
        if (!repo.weighInReminder) {
            work.cancelUniqueWork(WORK_NAME)
            return
        }
        val delay = Duration.between(ZonedDateTime.now(), nextReminder(repo, ZonedDateTime.now()))
        val request = OneTimeWorkRequestBuilder<WeighInWorker>()
            .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
            .build()
        work.enqueueUniqueWork(WORK_NAME, policy, request)
    }

    fun cancel(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)

    /** The next chosen weekday and time strictly after [now]. */
    internal fun nextReminder(repo: NotifikasiRepository, now: ZonedDateTime): ZonedDateTime {
        val time = LocalTime.of(repo.weighInTime / 60, repo.weighInTime % 60)
        val candidate = now.with(TemporalAdjusters.nextOrSame(repo.weighInDay)).with(time)
        return if (candidate.isAfter(now)) candidate else candidate.plusWeeks(1)
    }

    /** Android 13+ asks the user; older versions allow it unless turned off in system settings. */
    fun canPost(context: Context): Boolean {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    internal fun post(context: Context) {
        if (!canPost(context)) return
        // Runs from a worker, where only the application context exists; below Android 13 it needs the language applied.
        val text = localizedContext(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, text.getString(R.string.notif_channel_name), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = text.getString(R.string.notif_channel_description)
                }
            )
        }
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_scale)
            .setContentTitle(text.getString(R.string.weight_time_to_weigh_in))
            .setContentText(text.getString(R.string.notif_weigh_in_text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        // canPost checked the permission above; lint can't see that.
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    /** Removes the reminder once the user has weighed in. */
    fun dismiss(context: Context) = NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
}

class WeighInWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        supabase.auth.awaitInitialization()
        val signedIn = supabase.auth.currentUserOrNull() != null
        // Skipped when signed out, during Welcome, or when this week's weight is already logged.
        if (signedIn && TubuhRepository(context).onboarded == true && NotifikasiRepository(context).weighInReminder && isWeighInDue(context)) {
            WeighInReminder.post(context)
        }
        // Appended: REPLACE would cancel this very worker while it is still finishing.
        WeighInReminder.schedule(context, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }
}
