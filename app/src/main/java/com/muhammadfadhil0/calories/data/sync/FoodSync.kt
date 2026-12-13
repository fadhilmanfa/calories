package com.muhammadfadhil0.calories.data.sync

import android.content.Context
import android.util.Log
import com.muhammadfadhil0.calories.data.AppDatabase
import com.muhammadfadhil0.calories.data.FoodEntry
import com.muhammadfadhil0.calories.data.MEAL_PHOTOS_BUCKET
import com.muhammadfadhil0.calories.data.settingsPrefs
import com.muhammadfadhil0.calories.data.supabase
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import java.io.File
import java.time.Instant
import java.time.OffsetDateTime
import kotlin.coroutines.cancellation.CancellationException

/** A row of `public.food_entries`. */
@Serializable
internal data class RemoteFood(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("eaten_at") val eatenAt: String,
    @SerialName("meal_type") val mealType: String,
    val name: String,
    val kcal: Int,
    @SerialName("protein_g") val proteinG: Int,
    @SerialName("carbs_g") val carbsG: Int,
    @SerialName("fat_g") val fatG: Int,
    val items: JsonElement = JsonArray(emptyList()),
    @SerialName("photo_path") val photoPath: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
    // Server-set; left out of pushes.
    @SerialName("updated_at") val updatedAt: String? = null
)

object FoodSync {
    // Older builds used one cursor for every account; it is only cleaned up now.
    const val CURSOR_KEY = "sync_food_cursor"
    const val CURSOR_PREFIX = "${CURSOR_KEY}_"
    private const val TABLE = "food_entries"
    private const val PAGE = 500L
    private const val TAG = "FoodSync"

    fun cursorKey(uid: String) = "$CURSOR_PREFIX$uid"

    /** Sends every pending row; a row edited again during the push stays pending for the next run. */
    suspend fun push(context: Context, uid: String, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }) {
        val dao = AppDatabase.get(context).foodDao()
        val bucket = supabase.storage.from(MEAL_PHOTOS_BUCKET)
        val pending = dao.pending()
        pending.forEachIndexed { index, entry ->
            onProgress(index, pending.size)
            try {
                if (entry.deleted) {
                    supabase.from(TABLE).upsert(entry.toRemote(uid, entry.remotePhoto, deletedAt = Instant.now().toString()))
                    entry.remotePhoto?.let { path -> runCatching { bucket.delete(path) } }
                    dao.hardDelete(entry.id)
                    return@forEachIndexed
                }
                var remotePhoto = entry.remotePhoto
                val local = File(entry.photoPath)
                // The object is named after the local file, and a replaced photo gets a new file name
                // (updateEntry), so a different name means this photo isn't on the server yet.
                val wanted = "$uid/${local.name}"
                if (entry.photoPath.isNotEmpty() && local.exists() && remotePhoto != wanted) {
                    bucket.upload(wanted, local.readBytes()) {
                        upsert = true
                        contentType = ContentType.Image.JPEG
                    }
                    remotePhoto = wanted
                }
                supabase.from(TABLE).upsert(entry.toRemote(uid, remotePhoto, deletedAt = null))
                // Only once the row points at the new photo; a failed delete just leaves an orphan.
                val replaced = entry.remotePhoto
                if (replaced != null && replaced != remotePhoto) runCatching { bucket.delete(replaced) }
                dao.markSynced(entry.id, entry.updatedAt, remotePhoto)
            } catch (e: CancellationException) {
                throw e
            } catch (e: RestException) {
                // A 4xx means the server will never accept this row (PostgREST validation or a
                // rejected upload such as 413/415); leave the others syncing.
                if (e.statusCode !in 400..499) throw e
                Log.w(TAG, "Skipping rejected entry ${entry.uuid} (HTTP ${e.statusCode})", e)
            }
        }
        onProgress(pending.size, pending.size)
    }

    /** Fetches rows changed since the last pull. Rows with local edits not yet pushed are left alone. */
    suspend fun pull(context: Context, uid: String) {
        val dao = AppDatabase.get(context).foodDao()
        val prefs = settingsPrefs(context)
        // One cursor per account, so switching accounts never skips or replays another user's rows.
        val cursorPref = cursorKey(uid)
        while (true) {
            val cursor = prefs.getString(cursorPref, null)
            val rows = supabase.from(TABLE).select {
                filter {
                    eq("user_id", uid)
                    if (cursor != null) gt("updated_at", cursor)
                }
                order("updated_at", Order.ASCENDING)
                limit(PAGE)
            }.decodeList<RemoteFood>()
            for (row in rows) {
                val local = dao.byUuid(row.id)
                if (local?.pendingSync == true) continue
                if (row.deletedAt != null) {
                    if (local != null) {
                        if (local.photoPath.isNotEmpty()) File(local.photoPath).delete()
                        dao.hardDelete(local.id)
                    }
                    continue
                }
                val merged = row.toLocal(local)
                if (local == null) dao.insert(merged) else dao.update(merged)
                // The photo was replaced on another phone; the new one downloads when it is shown.
                if (local != null && local.photoPath.isNotEmpty() && merged.photoPath != local.photoPath) {
                    File(local.photoPath).delete()
                }
            }
            // The server's own string, so no precision is lost between pulls.
            rows.lastOrNull()?.updatedAt?.let { prefs.edit().putString(cursorPref, it).apply() }
            if (rows.size < PAGE) break
        }
    }
}

private fun FoodEntry.toRemote(uid: String, remotePhoto: String?, deletedAt: String?) = RemoteFood(
    id = uuid,
    userId = uid,
    eatenAt = Instant.ofEpochMilli(eatenAt).toString(),
    mealType = mealType,
    name = name,
    kcal = kcal,
    proteinG = proteinG,
    carbsG = carbsG,
    fatG = fatG,
    items = Json.parseToJsonElement(itemsJson),
    photoPath = remotePhoto,
    deletedAt = deletedAt
)

private fun RemoteFood.toLocal(local: FoodEntry?): FoodEntry {
    val base = local ?: FoodEntry(eatenAt = 0, mealType = "", name = "", kcal = 0, proteinG = 0, carbsG = 0, fatG = 0, photoPath = "")
    // Keep a downloaded photo unless the remote one changed.
    val photoPath = if (local != null && local.remotePhoto == photoPath) local.photoPath else ""
    return base.copy(
        uuid = id,
        eatenAt = parseTime(eatenAt),
        mealType = mealType,
        name = name,
        kcal = kcal,
        proteinG = proteinG,
        carbsG = carbsG,
        fatG = fatG,
        itemsJson = items.toString(),
        photoPath = photoPath,
        remotePhoto = this.photoPath,
        updatedAt = updatedAt?.let(::parseTime) ?: System.currentTimeMillis(),
        pendingSync = false,
        deleted = false
    )
}

// Postgres sends "+00:00" offsets, which Instant.parse rejects before Java 12.
private fun parseTime(text: String) = OffsetDateTime.parse(text).toInstant().toEpochMilli()
