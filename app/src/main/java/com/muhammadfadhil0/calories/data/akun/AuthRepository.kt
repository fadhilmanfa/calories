package com.muhammadfadhil0.calories.data.akun

import com.muhammadfadhil0.calories.R
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.muhammadfadhil0.calories.data.ai.AI_ENTITLEMENT_KEYS
import com.muhammadfadhil0.calories.BuildConfig
import com.muhammadfadhil0.calories.data.AUTH_HOST
import com.muhammadfadhil0.calories.data.AUTH_SCHEME
import com.muhammadfadhil0.calories.data.AppDatabase
import com.muhammadfadhil0.calories.data.settingsPrefs
import com.muhammadfadhil0.calories.data.supabase
import com.muhammadfadhil0.calories.data.ai.clearAiLogs
import com.muhammadfadhil0.calories.data.sync.FoodSync
import com.muhammadfadhil0.calories.data.sync.WeightSync
import com.muhammadfadhil0.calories.data.notifikasi.WeighInReminder
import com.muhammadfadhil0.calories.data.sync.ProfileSync
import com.muhammadfadhil0.calories.data.sync.SyncWorker
import com.muhammadfadhil0.calories.ui.widget.CaloriesWidgetUpdater
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

/** Sign-in for Supabase. Every meal and setting in Supabase belongs to the signed-in user (RLS). */
object AuthRepository {
    val status: StateFlow<SessionStatus> get() = supabase.auth.sessionStatus

    val email: String? get() = supabase.auth.currentUserOrNull()?.email

    suspend fun signIn(email: String, password: String, context: Context) {
        supabase.auth.signInWith(Email) {
            this.email = email.trim()
            this.password = password
        }
        // A normal password sign-in is never a recovery session; drop any stale link marker.
        setPasswordRecoveryPending(false, context)
    }

    /** True when the account is ready; false when Supabase first wants the email confirmed. */
    suspend fun signUp(email: String, password: String): Boolean {
        supabase.auth.signUpWith(Email) {
            this.email = email.trim()
            this.password = password
        }
        return supabase.auth.currentSessionOrNull() != null
    }

    /** Google account picker via Credential Manager; [activityContext] must be an Activity. */
    suspend fun signInWithGoogle(activityContext: Context) {
        check(BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotEmpty()) { activityContext.getString(R.string.auth_google_not_set_up) }
        // Google gets the hash; Supabase checks the raw value against it, so a stolen token can't be replayed.
        val rawNonce = UUID.randomUUID().toString()
        val hashedNonce = MessageDigest.getInstance("SHA-256").digest(rawNonce.toByteArray())
            .joinToString("") { "%02x".format(it) }
        val option = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
            .setNonce(hashedNonce)
            .build()
        val result = CredentialManager.create(activityContext)
            .getCredential(activityContext, GetCredentialRequest.Builder().addCredentialOption(option).build())
        val idToken = GoogleIdTokenCredential.createFrom(result.credential.data).idToken
        supabase.auth.signInWith(IDToken) {
            this.idToken = idToken
            provider = Google
            nonce = rawNonce
        }
        setPasswordRecoveryPending(false, activityContext)
    }

    /**
     * Signals that the next signed-in session comes from a password-reset link, so the app asks for
     * a new password instead of dropping the user on Home.
     */
    fun setPasswordRecoveryPending(pending: Boolean, context: Context) {
        settingsPrefs(context).edit().putBoolean(PASSWORD_RECOVERY_KEY, pending).apply()
    }

    fun isPasswordRecoveryPending(context: Context): Boolean =
        settingsPrefs(context).getBoolean(PASSWORD_RECOVERY_KEY, false)

    /**
     * Sends the reset email with a verification code (and the old link, if the template still has it).
     * The link carries `?type=recovery` and opens the app's deep link (PKCE); the flag is set only when
     * a code or link is actually used, never when the email is merely requested.
     */
    suspend fun resetPassword(email: String) {
        supabase.auth.resetPasswordForEmail(email.trim(), redirectUrl = RECOVERY_REDIRECT)
    }

    /**
     * Checks the code from the reset email. On success Supabase signs the user in; the flag is set
     * first so the gate shows SetPassword instead of Home the moment the session appears.
     */
    suspend fun verifyRecoveryCode(email: String, code: String, context: Context) {
        setPasswordRecoveryPending(true, context)
        try {
            supabase.auth.verifyEmailOtp(type = OtpType.Email.RECOVERY, email = email.trim(), token = code.trim())
        } catch (e: Exception) {
            setPasswordRecoveryPending(false, context)
            throw e
        }
    }

    suspend fun updatePassword(password: String, context: Context) {
        supabase.auth.updateUser { this.password = password }
        setPasswordRecoveryPending(false, context)
    }

    /** Leaves the reset screen without changing the password: forget the link's session and return to Login. */
    suspend fun cancelPasswordRecovery(context: Context) {
        setPasswordRecoveryPending(false, context)
        signOut(context)
    }

    /**
     * Deletes the server-side account through the delete-account Edge Function, which verifies the
     * access token, removes photos and rows, then removes the auth user. Local data goes next.
     */
    suspend fun deleteAccount(context: Context) {
        val token = supabase.auth.currentAccessTokenOrNull() ?: error(context.getString(R.string.auth_not_signed_in))
        val prefs = settingsPrefs(context)
        // Stop queued/running syncs and tell any new worker to stay away until this finishes.
        prefs.edit().putLong(ACCOUNT_DELETING_KEY, System.currentTimeMillis()).apply()
        SyncWorker.cancel(context)
        try {
            val url = URL(BuildConfig.SUPABASE_URL.trimEnd('/') + "/functions/v1/delete-account")
            val response = withContext(Dispatchers.IO) {
                val connection = url.openConnection() as HttpURLConnection
                try {
                    connection.requestMethod = "POST"
                    connection.connectTimeout = 15_000
                    connection.readTimeout = 60_000
                    connection.setRequestProperty("Authorization", "Bearer $token")
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write("{}".toByteArray()) }
                    val code = connection.responseCode
                    val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                        ?.bufferedReader()?.use { it.readText() }.orEmpty()
                    code to body
                } finally {
                    connection.disconnect()
                }
            }
            if (response.first !in 200..299) error(context.getString(R.string.auth_delete_failed_code, response.first))
        } catch (e: Exception) {
            // The account still exists; let sync run again.
            prefs.edit().remove(ACCOUNT_DELETING_KEY).apply()
            throw e
        }
        // The auth user is gone, so the session can no longer refresh; clear everything local too.
        signOut(context)
    }

    /**
     * Signs out and removes this account's meals, photos, AI logs and synced settings from the
     * phone, so the next account starts clean. The API key is removed too.
     */
    suspend fun signOut(context: Context) {
        SyncWorker.cancel(context)
        WeighInReminder.cancel(context)
        WeighInReminder.dismiss(context)
        try {
            supabase.auth.signOut()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            // Offline: still forget the session on this phone.
            supabase.auth.clearSession()
        }
        withContext(Dispatchers.IO) {
            val db = AppDatabase.get(context)
            db.foodDao().clear()
            db.weightDao().clear()
            db.aiInsightDao().clearAll()
            // Deletes the AI log rows and their photos.
            clearAiLogs(context)
            File(context.filesDir, "scans").deleteRecursively()
            File(context.filesDir, "ai_logs").deleteRecursively()
            val prefs = settingsPrefs(context)
            prefs.edit().apply {
                (ProfileSync.KEYS + ProfileSync.DIRTY_KEY + ProfileSync.USER_KEY + FoodSync.CURSOR_KEY +
                    SyncWorker.LAST_UID + SyncWorker.LAST_SYNC_ERROR + PASSWORD_RECOVERY_KEY +
                    ACCOUNT_DELETING_KEY + AI_ENTITLEMENT_KEYS).forEach(::remove)
                prefs.all.keys.filter { it.startsWith(FoodSync.CURSOR_PREFIX) || it.startsWith(WeightSync.CURSOR_PREFIX) }
                    .forEach(::remove)
                // The API key belongs to the person, not the app; never keep it for the next account.
                listOf("api_key", "provider", "endpoint", "model", "skip_insight_consent").forEach(::remove)
            }.apply()
        }
        CaloriesWidgetUpdater.refresh(context)
    }

    const val PASSWORD_RECOVERY_KEY = "password_recovery_pending"

    /** Set while the delete-account call runs, so a sync worker can't write rows for the account being removed. */
    const val ACCOUNT_DELETING_KEY = "account_deleting"

    private val RECOVERY_REDIRECT = "$AUTH_SCHEME://$AUTH_HOST?type=recovery"
}
