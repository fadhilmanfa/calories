package com.muhammadfadhil0.calories.data.tubuh

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import com.muhammadfadhil0.calories.data.AppDatabase
import com.muhammadfadhil0.calories.data.addDays
import com.muhammadfadhil0.calories.data.startOfDay
import com.muhammadfadhil0.calories.data.notifikasi.WeighInReminder
import com.muhammadfadhil0.calories.data.sync.SyncWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * One weigh-in. Room is the cache the UI reads; Supabase `weight_entries` is the source of truth
 * (see sync/WeightSync). Same sync columns as FoodEntry.
 */
@Entity(indices = [Index(value = ["uuid"], unique = true)])
data class WeightEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val measuredAt: Long,
    val weightKg: Double,
    @ColumnInfo(defaultValue = "''") val uuid: String = UUID.randomUUID().toString(),
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "1") val pendingSync: Boolean = true,
    @ColumnInfo(defaultValue = "0") val deleted: Boolean = false
)

@Dao
interface WeightDao {
    @Query("SELECT * FROM WeightEntry WHERE deleted = 0 ORDER BY measuredAt")
    fun all(): Flow<List<WeightEntry>>

    @Query("SELECT * FROM WeightEntry WHERE deleted = 0 ORDER BY measuredAt DESC LIMIT 1")
    suspend fun latest(): WeightEntry?

    @Query("SELECT * FROM WeightEntry WHERE deleted = 0 AND measuredAt >= :start AND measuredAt < :end LIMIT 1")
    suspend fun inRange(start: Long, end: Long): WeightEntry?

    @Insert
    suspend fun insert(entry: WeightEntry)

    @Update
    suspend fun update(entry: WeightEntry)

    @Query("SELECT * FROM WeightEntry WHERE pendingSync = 1")
    suspend fun pending(): List<WeightEntry>

    @Query("SELECT * FROM WeightEntry WHERE uuid = :uuid")
    suspend fun byUuid(uuid: String): WeightEntry?

    // Matching updatedAt means nobody edited the row while it was being pushed.
    @Query("UPDATE WeightEntry SET pendingSync = 0 WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markSynced(id: Long, updatedAt: Long)

    @Query("DELETE FROM WeightEntry WHERE id = :id")
    suspend fun hardDelete(id: Long)

    @Query("DELETE FROM WeightEntry")
    suspend fun clear()
}

// Weigh-ins this far apart or more count as a new week; the reminder and the Home card use it.
const val WEIGH_IN_INTERVAL_DAYS = 7

/**
 * Saves today's weight (one entry per day: a second weigh-in replaces the first), makes it the
 * profile weight so goals follow it, and queues a sync.
 */
suspend fun logWeight(context: Context, weightKg: Double, at: Long = System.currentTimeMillis()) {
    withContext(Dispatchers.IO) {
        val dao = AppDatabase.get(context).weightDao()
        val dayStart = startOfDay(at)
        val existing = dao.inRange(dayStart, addDays(dayStart, 1))
        if (existing != null) {
            dao.update(existing.copy(measuredAt = at, weightKg = weightKg, updatedAt = System.currentTimeMillis(), pendingSync = true))
        } else {
            dao.insert(WeightEntry(measuredAt = at, weightKg = weightKg))
        }
        // Only the newest weigh-in sets the profile weight.
        if (dao.latest()?.measuredAt?.let { it <= at } != false) {
            val repo = TubuhRepository(context)
            repo.weight = plainKg(weightKg)
            // Keep the stored goal (and Supabase) in step with the new auto value.
            if (repo.dailyGoalAuto) repo.autoBreakdown()?.goal?.let { repo.dailyGoal = it.toString() }
        }
    }
    SyncWorker.request(context)
    WeighInReminder.dismiss(context)
}

/** True when there's no weigh-in in the last [WEIGH_IN_INTERVAL_DAYS] days. */
suspend fun isWeighInDue(context: Context, now: Long = System.currentTimeMillis()): Boolean = withContext(Dispatchers.IO) {
    weighInDue(AppDatabase.get(context).weightDao().latest()?.measuredAt, now)
}

// A day of slack, so weighing in a little early last week still counts as this week's.
fun weighInDue(latestAt: Long?, now: Long = System.currentTimeMillis()): Boolean =
    latestAt == null || now - latestAt >= (WEIGH_IN_INTERVAL_DAYS - 1) * DAY_MS

private const val DAY_MS = 24 * 60 * 60 * 1000L

/** Every weigh-in, oldest first, kept up to date. Null until the first query returns; empty in previews. */
@Composable
fun rememberWeightEntries(): List<WeightEntry>? {
    val context = LocalContext.current
    val inPreview = LocalInspectionMode.current
    val entries by remember {
        if (inPreview) flowOf(emptyList()) else AppDatabase.get(context).weightDao().all()
    }.collectAsState(initial = if (inPreview) emptyList() else null)
    return entries
}

/** True when this week's weigh-in is still missing; false while loading so no dot flashes. */
@Composable
fun rememberWeighInDue(): Boolean {
    val entries = rememberWeightEntries() ?: return false
    return weighInDue(entries.lastOrNull()?.measuredAt)
}

// 68.0 -> "68", 68.5 -> "68.5", matching what the user would type.
fun plainKg(kg: Double): String = if (kg % 1.0 == 0.0) kg.toLong().toString() else kg.toString()
