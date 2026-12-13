package com.muhammadfadhil0.calories.data.billing

import com.muhammadfadhil0.calories.R
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.muhammadfadhil0.calories.BuildConfig
import com.muhammadfadhil0.calories.data.ai.AiEntitlement
import com.muhammadfadhil0.calories.data.ai.AiPlanRepository
import com.muhammadfadhil0.calories.data.supabase
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** A failure whose message can be shown as-is. */
class CheckoutException(message: String) : Exception(message)

/**
 * Pro bought through Midtrans: midtrans-checkout makes the order and returns a Snap payment page,
 * which opens in the browser. Pro is granted by the server once Midtrans confirms the payment.
 */
object ProCheckout {
    /** Opens the Midtrans payment page for one Pro period. */
    suspend fun start(context: Context) {
        val url = createPaymentPage(context)
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            throw CheckoutException(context.getString(R.string.checkout_no_browser))
        }
    }

    private suspend fun createPaymentPage(context: Context): String = withContext(Dispatchers.IO) {
        val token = supabase.auth.currentAccessTokenOrNull() ?: throw CheckoutException(context.getString(R.string.checkout_sign_in))
        val connection = URL(BuildConfig.SUPABASE_URL.trimEnd('/') + "/functions/v1/midtrans-checkout")
            .openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.doOutput = true
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write("{}".toByteArray()) }
            val code = connection.responseCode
            val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(body) }.getOrNull()
            val url = json?.optString("redirect_url").orEmpty()
            if (code !in 200..299 || url.isEmpty()) {
                throw CheckoutException(json?.optString("error")?.ifEmpty { null } ?: context.getString(R.string.checkout_failed))
            }
            url
        } catch (e: IOException) {
            throw CheckoutException(context.getString(R.string.error_no_connection))
        } finally {
            connection.disconnect()
        }
    }

    /**
     * After returning from the payment page: Midtrans' notification can take a few seconds,
     * so check a few times. Returns the entitlement once Pro is active, or null if it isn't yet.
     */
    suspend fun awaitPro(repo: AiPlanRepository, attempts: Int = 6): AiEntitlement? {
        repeat(attempts) { attempt ->
            val entitlement = runCatching { repo.refreshEntitlement() }.getOrNull()
            if (entitlement?.proActive == true) return entitlement
            if (attempt < attempts - 1) delay(2_000)
        }
        return null
    }
}

/** "Rp25.000", the way Indonesian prices are written. */
fun formatRupiah(amount: Int): String =
    "Rp" + java.text.NumberFormat.getIntegerInstance(java.util.Locale.forLanguageTag("id-ID")).format(amount)
