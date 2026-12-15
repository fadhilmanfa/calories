package com.muhammadfadhil0.calories.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.muhammadfadhil0.calories.data.sync.SyncWorker
import com.muhammadfadhil0.calories.ui.widget.CaloriesWidgetUpdater
import io.github.jan.supabase.storage.storage
import kotlin.coroutines.cancellation.CancellationException

/**
 * Saved scans eaten in [start, end), kept up to date as new scans are saved. Empty in previews.
 * Null until the first query returns, so callers can show a loader instead of an empty state.
 * Changing the range keeps the previous list until the new one arrives (no loader flash while swiping dates),
 * unless [keepPrevious] is false: then it is null again until the new range's query returns.
 */
@Composable
fun entriesBetween(start: Long, end: Long, keepPrevious: Boolean = true): List<FoodEntry>? {
    val context = LocalContext.current
    val inPreview = LocalInspectionMode.current
    // Each result is tagged with its range, so a list from the previous range can be told apart.
    val tagged by remember(start, end) {
        val flow = if (inPreview) flowOf(emptyList()) else AppDatabase.get(context).foodDao().forDay(start, end)
        flow.map { (start to end) to it }
    }.collectAsState(initial = if (inPreview) (start to end) to emptyList() else null)
    val (range, entries) = tagged ?: return null
    return if (keepPrevious || range == (start to end)) entries else null
}

/**
 * Days in a row, counting back from [today], whose total is within 1..[goal] kcal; not limited to one week.
 * An empty or over-goal day ends it. Null until the first query returns; 0 in previews.
 */
@Composable
fun onTargetStreak(today: Long, goal: Int): Int? {
    val context = LocalContext.current
    val inPreview = LocalInspectionMode.current
    val rows by remember(today) {
        if (inPreview) flowOf(emptyList()) else AppDatabase.get(context).foodDao().kcalBefore(addDays(today, 1))
    }.collectAsState(initial = if (inPreview) emptyList() else null)
    return remember(rows, today, goal) {
        val perDay = rows?.groupBy { startOfDay(it.eatenAt) }?.mapValues { (_, day) -> day.sumOf { it.kcal } }
            ?: return@remember null
        generateSequence(today) { addDays(it, -1) }
            .takeWhile { (perDay[it] ?: 0) in 1..goal }
            .count()
    }
}

fun startOfDay(millis: Long) = Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** Monday of the week holding [millis], whatever the device locale's first weekday is. */
fun startOfWeek(millis: Long): Long {
    val day = startOfDay(millis)
    // DAY_OF_WEEK: Sunday = 1 ... Saturday = 7; shift so Monday = 0.
    val sinceMonday = (Calendar.getInstance().apply { timeInMillis = day }.get(Calendar.DAY_OF_WEEK) + 5) % 7
    return addDays(day, -sinceMonday)
}

fun startOfMonth(millis: Long) =
    Calendar.getInstance().apply { timeInMillis = startOfDay(millis); set(Calendar.DAY_OF_MONTH, 1) }.timeInMillis

// Calendar, not +24h, so DST days still land on midnight.
fun addDays(millis: Long, days: Int) =
    Calendar.getInstance().apply { timeInMillis = millis; add(Calendar.DAY_OF_YEAR, days) }.timeInMillis

fun addMonths(millis: Long, months: Int) =
    Calendar.getInstance().apply { timeInMillis = millis; add(Calendar.MONTH, months) }.timeInMillis

/** Small version of the meal photo for lists. Call off the main thread: it may download the photo first. */
suspend fun loadThumbnail(context: Context, entry: FoodEntry) = photoFile(context, entry)?.let {
    BitmapFactory.decodeFile(it.path, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap()
}

fun List<Ingredient>.toJson(): String = JSONArray().also { arr ->
    forEach { arr.put(JSONObject().put("name", it.name).put("grams", it.grams).put("kcal", it.kcal)) }
}.toString()

/** Rebuilds what the scan result showed; the sheet is identical for saved and fresh scans. */
fun FoodEntry.toAnalysis(): FoodAnalysis {
    val arr = JSONArray(itemsJson)
    val items = (0 until arr.length()).map {
        arr.getJSONObject(it).let { o -> Ingredient(o.getString("name"), o.getInt("grams"), o.getInt("kcal")) }
    }
    return FoodAnalysis(name, kcal, proteinG, carbsG, fatG, items)
}

/** Full meal photo (already at most 1080 px). Call off the main thread: it may download the photo first. */
suspend fun loadPhoto(context: Context, entry: FoodEntry) =
    photoFile(context, entry)?.let { BitmapFactory.decodeFile(it.path)?.asImageBitmap() }

/** A local photo that never syncs, such as an AI log photo. */
fun loadLocalPhoto(path: String) =
    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap()

/**
 * The meal photo on this phone. Meals pulled from Supabase only know the remote path, so the photo is
 * downloaded once into scans/ and the row remembers it. Null when there is no photo or it can't be fetched.
 */
private suspend fun photoFile(context: Context, entry: FoodEntry): File? {
    if (entry.photoPath.isNotEmpty()) File(entry.photoPath).takeIf { it.exists() }?.let { return it }
    val remote = entry.remotePhoto ?: return null
    return try {
        val bytes = supabase.storage.from(MEAL_PHOTOS_BUCKET).downloadAuthenticated(remote)
        // Same file name as the remote object: FoodSync compares the two to see whether a photo still needs uploading.
        val file = File(context.filesDir, "scans/${remote.substringAfterLast('/')}").apply { parentFile?.mkdirs() }
        file.writeBytes(bytes)
        AppDatabase.get(context).foodDao().setPhotoPath(entry.id, file.path)
        file
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        null
    }
}

suspend fun entryById(context: Context, id: Long): FoodEntry? =
    withContext(Dispatchers.IO) { AppDatabase.get(context).foodDao().byId(id) }

/**
 * Saves edits to a meal. With [newPhoto], the photo is replaced: it gets a new file name, which makes the next
 * sync upload it and remove the old one from Storage, and other phones download it again.
 */
suspend fun updateEntry(context: Context, entry: FoodEntry, newPhoto: Bitmap? = null) {
    val now = System.currentTimeMillis()
    withContext(Dispatchers.IO) {
        val oldPhoto = entry.photoPath
        val photoPath = newPhoto?.let { saveMealPhoto(context, it, "${entry.uuid}-$now.jpg").path } ?: oldPhoto
        AppDatabase.get(context).foodDao()
            .update(entry.copy(photoPath = photoPath, updatedAt = now, pendingSync = true))
        if (newPhoto != null && oldPhoto.isNotEmpty() && oldPhoto != photoPath) File(oldPhoto).delete()
    }
    SyncWorker.request(context)
    CaloriesWidgetUpdater.request(context)
}

/** Saves a meal typed in by hand (no photo); [estimate] carries the quantities the user picked. */
suspend fun addManualEntry(context: Context, name: String, mealType: String, estimate: MealEstimate) = addManualEntry(
    context, name, mealType, estimate.kcal, estimate.proteinG, estimate.carbsG, estimate.fatG,
    estimate.items.map { it.toIngredient() }
)

/** A meal without a photo, typed in by hand or estimated by AI. */
suspend fun addManualEntry(
    context: Context,
    name: String,
    mealType: String,
    kcal: Int,
    proteinG: Int,
    carbsG: Int,
    fatG: Int,
    items: List<Ingredient>
) {
    val now = System.currentTimeMillis()
    AppDatabase.get(context).foodDao().insert(
        FoodEntry(
            updatedAt = now,
            eatenAt = now,
            mealType = mealType,
            name = name,
            kcal = kcal,
            proteinG = proteinG,
            carbsG = carbsG,
            fatG = fatG,
            photoPath = "",
            itemsJson = items.toJson()
        )
    )
    SyncWorker.request(context)
    CaloriesWidgetUpdater.request(context)
}

private const val MAX_PHOTO_SIDE = 1080

/**
 * Writes a meal photo to scans/[fileName], at most 1080 px so it uploads quickly on mobile data and still looks
 * sharp on the detail sheet. [fileName] also becomes the Storage object name, so each photo version needs its own.
 */
suspend fun saveMealPhoto(context: Context, photo: Bitmap, fileName: String): File = withContext(Dispatchers.IO) {
    val file = File(context.filesDir, "scans/$fileName")
    file.parentFile?.mkdirs()
    val scaled = photo.scaledToFit(MAX_PHOTO_SIDE)
    file.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 75, it) }
    if (scaled !== photo) scaled.recycle()
    file
}

private fun Bitmap.scaledToFit(maxSide: Int): Bitmap {
    val longest = maxOf(width, height)
    if (longest <= maxSide) return this
    val scale = maxSide.toFloat() / longest
    return Bitmap.createScaledBitmap(this, (width * scale).toInt(), (height * scale).toInt(), true)
}

/**
 * Opens a photo from the gallery or camera upright (EXIF rotation applied) and already near 1080 px, so a
 * 50 MP camera photo never sits in memory at full size. Null if it can't be read.
 */
suspend fun decodeMealPhoto(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > MAX_PHOTO_SIDE) {
                    val scale = MAX_PHOTO_SIDE.toFloat() / longest
                    decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
                }
                // Hardware bitmaps can't be compressed to JPEG on every version.
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            decodeWithExif(context, uri)
        }
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        null
    }
}

// Before Android 9 there is no ImageDecoder: subsample while decoding, then rotate by hand.
private fun decodeWithExif(context: Context, uri: Uri): Bitmap? {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_PHOTO_SIDE) sample *= 2
    val bitmap = resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val degrees = resolver.openInputStream(uri)?.use {
        when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    } ?: 0f
    if (degrees == 0f) return bitmap
    val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees) }, true)
    if (rotated !== bitmap) bitmap.recycle()
    return rotated
}

/**
 * Removes the meal and its scan photo; the photo is only used by this entry. The row stays hidden until
 * the next sync has removed it from Supabase too.
 */
suspend fun deleteEntry(context: Context, entry: FoodEntry) {
    withContext(Dispatchers.IO) {
        AppDatabase.get(context).foodDao()
            .update(entry.copy(deleted = true, pendingSync = true, updatedAt = System.currentTimeMillis()))
        if (entry.photoPath.isNotEmpty()) File(entry.photoPath).delete()
    }
    SyncWorker.request(context)
    CaloriesWidgetUpdater.request(context)
}
