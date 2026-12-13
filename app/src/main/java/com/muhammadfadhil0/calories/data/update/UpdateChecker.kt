package com.muhammadfadhil0.calories.data.update

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val AUTO_CHECK_INTERVAL_MS = 15 * 60 * 1000L

/** Holds the update offered to the user; MainActivity's UpdateGate shows the sheet for it. */
object UpdateChecker {
    enum class Result { AVAILABLE, UP_TO_DATE, FAILED }

    private val _offer = MutableStateFlow<UpdateInfo?>(null)
    val offer: StateFlow<UpdateInfo?> = _offer.asStateFlow()

    private var lastAutoCheck = 0L

    /** Runs whenever the app comes to the foreground; respects "Later" and checks at most every 15 minutes. */
    suspend fun autoCheck(context: Context) {
        val now = System.currentTimeMillis()
        if (now - lastAutoCheck < AUTO_CHECK_INTERVAL_MS) return
        lastAutoCheck = now
        check(context, manual = false)
    }

    /** [manual] is the "Check for updates" row: it ignores "Later". */
    suspend fun check(context: Context, manual: Boolean): Result {
        val info = try {
            UpdateRepository.latest()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!manual) lastAutoCheck = 0L
            return Result.FAILED
        } ?: return Result.UP_TO_DATE
        if (manual || shouldOfferUpdate(context, info)) _offer.value = info
        return Result.AVAILABLE
    }

    fun dismiss() {
        _offer.value = null
    }
}
