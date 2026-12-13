package com.muhammadfadhil0.calories.data.ai

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import com.muhammadfadhil0.calories.data.AiLogEntry
import com.muhammadfadhil0.calories.data.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import java.io.File

private const val KEEP_LOGS = 100 // older entries and their photos are removed
private const val MAX_TEXT = 20_000 // a runaway response shouldn't bloat the database
private const val PHOTO_SIDE = 512

/**
 * Saves one AI request. Blocking; call it from a background thread.
 * Never throws: a failed log must not fail the feature that was logged.
 */
fun recordAiCall(
    context: Context,
    startedAt: Long,
    feature: String,
    provider: String,
    model: String,
    success: Boolean,
    request: String,
    response: String,
    error: String?,
    photo: Bitmap?
) {
    runCatching {
        val photoPath = photo?.let { saveLogPhoto(context, it, startedAt) }
        val dao = AppDatabase.get(context).aiLogDao()
        dao.insert(
            AiLogEntry(
                startedAt = startedAt,
                durationMs = System.currentTimeMillis() - startedAt,
                feature = feature,
                provider = provider,
                model = model,
                success = success,
                request = request.take(MAX_TEXT),
                response = response.take(MAX_TEXT),
                error = error,
                photoPath = photoPath
            )
        )
        val old = dao.olderThanNewest(KEEP_LOGS)
        if (old.isNotEmpty()) {
            dao.delete(old)
            old.forEach { it.photoPath?.let(::File)?.delete() }
        }
    }
}

/** All logged AI requests, newest first. Null until the first query returns; empty in previews. */
@Composable
fun aiLogs(): List<AiLogEntry>? {
    val context = LocalContext.current
    val inPreview = LocalInspectionMode.current
    val logs by remember {
        if (inPreview) flowOf(emptyList()) else AppDatabase.get(context).aiLogDao().all()
    }.collectAsState(initial = if (inPreview) emptyList() else null)
    return logs
}

suspend fun clearAiLogs(context: Context) = withContext(Dispatchers.IO) {
    val dao = AppDatabase.get(context).aiLogDao()
    val photos = dao.allNow().mapNotNull { it.photoPath }
    dao.clear()
    photos.forEach { File(it).delete() }
}

private fun saveLogPhoto(context: Context, photo: Bitmap, startedAt: Long): String {
    val scale = PHOTO_SIDE.toFloat() / maxOf(photo.width, photo.height)
    val small = if (scale < 1f) {
        Bitmap.createScaledBitmap(photo, (photo.width * scale).toInt(), (photo.height * scale).toInt(), true)
    } else photo
    val file = File(context.filesDir, "ai_logs/$startedAt.jpg").apply { parentFile?.mkdirs() }
    file.outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 80, it) }
    return file.path
}
