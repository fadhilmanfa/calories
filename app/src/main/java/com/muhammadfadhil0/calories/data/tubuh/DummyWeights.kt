package com.muhammadfadhil0.calories.data.tubuh

import android.content.Context
import com.muhammadfadhil0.calories.BuildConfig
import com.muhammadfadhil0.calories.data.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// TEMPORARY: sample weigh-ins to review the weight chart UI. Delete this file and its call in
// MainActivity once approved. Rows are local only (pendingSync = false, "dummy-" uuid), so they
// never reach Supabase and are easy to remove.

private const val DUMMY_PREFIX = "dummy-"
private const val WEEK_MS = 7 * 24 * 60 * 60 * 1000L

// Kg above the profile weight, oldest week first: an uneven downward trend, like real weigh-ins.
private val OFFSETS = listOf(4.2, 3.6, 3.8, 3.0, 2.4, 2.7, 1.9, 1.3, 1.5, 0.6)

suspend fun seedDummyWeights(context: Context) = withContext(Dispatchers.IO) {
    if (!BuildConfig.DEBUG) return@withContext
    val dao = AppDatabase.get(context).weightDao()
    if (dao.byUuid("${DUMMY_PREFIX}0") != null) return@withContext
    val base = TubuhRepository(context).weight.toDoubleOrNull()?.takeIf { it > 0 } ?: 68.0
    val now = System.currentTimeMillis()
    OFFSETS.forEachIndexed { i, offset ->
        // Last one is a week ago, so "Time to weigh in" shows as well.
        val weeksAgo = OFFSETS.size - i
        dao.insert(
            WeightEntry(
                measuredAt = now - weeksAgo * WEEK_MS,
                weightKg = Math.round((base + offset) * 10) / 10.0,
                uuid = "$DUMMY_PREFIX$i",
                pendingSync = false
            )
        )
    }
}
