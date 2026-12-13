package com.muhammadfadhil0.calories.data.akun

import android.content.Context
import com.muhammadfadhil0.calories.data.AppDatabase
import com.muhammadfadhil0.calories.data.settingsPrefs
import com.muhammadfadhil0.calories.data.supabase
import com.muhammadfadhil0.calories.data.sync.FoodSync
import com.muhammadfadhil0.calories.data.sync.ProfileSync
import com.muhammadfadhil0.calories.data.sync.SyncWorker
import com.muhammadfadhil0.calories.data.sync.WeightSync
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * Moves what a guest recorded on this phone into the account they sign in to. Until it has run,
 * [SyncWorker] stays away, so a pull can't overwrite the guest's profile before it is uploaded.
 */
object GuestMigration {
    /** Set while the app is used without an account; cleared once the data is in an account. */
    private const val GUEST_KEY = "guest_data_owner"

    enum class Stage { PROFILE, MEALS, WEIGHTS }

    data class Progress(val stage: Stage, val done: Int, val total: Int)

    /** Called while signed out: whatever gets recorded from now on belongs to no account yet. */
    fun markGuest(context: Context) {
        settingsPrefs(context).edit().putBoolean(GUEST_KEY, true).apply()
    }

    fun isPending(context: Context): Boolean = settingsPrefs(context).getBoolean(GUEST_KEY, false)

    /** Meals and weigh-ins waiting to upload; the progress sheet is only worth showing when there are some. */
    suspend fun pendingRows(context: Context): Int = withContext(Dispatchers.IO) {
        val db = AppDatabase.get(context)
        db.foodDao().pending().size + db.weightDao().pending().size
    }

    /**
     * Uploads the guest's profile, meals and weigh-ins to the signed-in account, then hands over to
     * the normal sync, which also pulls what the account already had (the two are merged).
     */
    suspend fun run(context: Context, onProgress: (Progress) -> Unit) = withContext(Dispatchers.IO) {
        val uid = supabase.auth.currentUserOrNull()?.id ?: error("Not signed in")
        val prefs = settingsPrefs(context)

        onProgress(Progress(Stage.PROFILE, 0, 1))
        if (prefs.getString(ProfileSync.USER_KEY, null) != uid) {
            val row = supabase.from("profiles").select(Columns.list("onboarded")) { filter { eq("id", uid) } }
                .decodeSingleOrNull<JsonObject>()
            val serverOnboarded = row?.get("onboarded")?.jsonPrimitive?.booleanOrNull == true
            prefs.edit().apply {
                putString(ProfileSync.USER_KEY, uid)
                // An account that already went through Welcome keeps its own profile; a new one gets the guest's.
                if (serverOnboarded) remove(ProfileSync.DIRTY_KEY) else putLong(ProfileSync.DIRTY_KEY, System.nanoTime())
            }.commit()
        }
        ProfileSync.sync(context, uid)
        onProgress(Progress(Stage.PROFILE, 1, 1))

        FoodSync.push(context, uid) { done, total -> onProgress(Progress(Stage.MEALS, done, total)) }
        WeightSync.push(context, uid) { done, total -> onProgress(Progress(Stage.WEIGHTS, done, total)) }

        // From here this phone belongs to the account: a later sign-in as someone else starts clean.
        prefs.edit().putString(SyncWorker.LAST_UID, uid).remove(GUEST_KEY).commit()
        SyncWorker.request(context)
    }
}
