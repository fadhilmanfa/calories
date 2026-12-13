package com.muhammadfadhil0.calories.data.sync

import android.content.Context
import android.util.Log
import com.muhammadfadhil0.calories.data.AppDatabase
import com.muhammadfadhil0.calories.data.settingsPrefs
import com.muhammadfadhil0.calories.data.supabase
import com.muhammadfadhil0.calories.data.tubuh.WeightEntry
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.OffsetDateTime
import kotlin.coroutines.cancellation.CancellationException

/** A row of `public.weight_entries`. */
@Serializable
private data class RemoteWeight(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("measured_at") val measuredAt: String,
    @SerialName("weight_kg") val weightKg: Double,
    @SerialName("deleted_at") val deletedAt: String? = null,
    // Server-set; left out of pushes.
    @SerialName("updated_at") val updatedAt: String? = null
)

/** Same push-then-pull scheme as FoodSync, for weigh-ins. */
object WeightSync {
    const val CURSOR_PREFIX = "sync_weight_cursor_"
    private const val TABLE = "weight_entries"
    private const val PAGE = 500L
    private const val TAG = "WeightSync"

    suspend fun push(context: Context, uid: String, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }) {
        val dao = AppDatabase.get(context).weightDao()
        val pending = dao.pending()
        pending.forEachIndexed { index, entry ->
            onProgress(index, pending.size)
            try {
                if (entry.deleted) {
                    supabase.from(TABLE).upsert(entry.toRemote(uid, deletedAt = Instant.now().toString()))
                    dao.hardDelete(entry.id)
                    return@forEachIndexed
                }
                supabase.from(TABLE).upsert(entry.toRemote(uid, deletedAt = null))
                dao.markSynced(entry.id, entry.updatedAt)
            } catch (e: CancellationException) {
                throw e
            } catch (e: RestException) {
                // A 4xx (e.g. a weight outside the check range) will never be accepted; keep the others syncing.
                if (e.statusCode !in 400..499) throw e
                Log.w(TAG, "Skipping rejected weigh-in ${entry.uuid} (HTTP ${e.statusCode})", e)
            }
        }
        onProgress(pending.size, pending.size)
    }

    suspend fun pull(context: Context, uid: String) {
        val dao = AppDatabase.get(context).weightDao()
        val prefs = settingsPrefs(context)
        val cursorPref = "$CURSOR_PREFIX$uid"
        while (true) {
            val cursor = prefs.getString(cursorPref, null)
            val rows = supabase.from(TABLE).select {
                filter {
                    eq("user_id", uid)
                    if (cursor != null) gt("updated_at", cursor)
                }
                order("updated_at", Order.ASCENDING)
                limit(PAGE)
            }.decodeList<RemoteWeight>()
            for (row in rows) {
                val local = dao.byUuid(row.id)
                if (local?.pendingSync == true) continue
                if (row.deletedAt != null) {
                    local?.let { dao.hardDelete(it.id) }
                    continue
                }
                val merged = (local ?: WeightEntry(measuredAt = 0, weightKg = 0.0)).copy(
                    uuid = row.id,
                    measuredAt = parseTime(row.measuredAt),
                    weightKg = row.weightKg,
                    updatedAt = row.updatedAt?.let(::parseTime) ?: System.currentTimeMillis(),
                    pendingSync = false,
                    deleted = false
                )
                if (local == null) dao.insert(merged) else dao.update(merged)
            }
            rows.lastOrNull()?.updatedAt?.let { prefs.edit().putString(cursorPref, it).apply() }
            if (rows.size < PAGE) break
        }
    }
}

private fun WeightEntry.toRemote(uid: String, deletedAt: String?) = RemoteWeight(
    id = uuid,
    userId = uid,
    measuredAt = Instant.ofEpochMilli(measuredAt).toString(),
    weightKg = weightKg,
    deletedAt = deletedAt
)

// Postgres sends "+00:00" offsets, which Instant.parse rejects before Java 12.
private fun parseTime(text: String) = OffsetDateTime.parse(text).toInstant().toEpochMilli()
