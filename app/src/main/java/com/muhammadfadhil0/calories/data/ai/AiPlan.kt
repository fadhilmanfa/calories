package com.muhammadfadhil0.calories.data.ai

import com.muhammadfadhil0.calories.R
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.muhammadfadhil0.calories.data.settingsPrefs
import com.muhammadfadhil0.calories.data.supabase
import com.muhammadfadhil0.calories.data.sync.ProfileSync
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.OffsetDateTime

/** How AI requests are paid for. Stored in `profiles.ai_plan`. */
enum class AiPlan(val id: String, val label: String) {
    PRO("pro", "Pro"),
    FREE("free", "Free with ads"),
    BYOK("byok", "Your own API key");

    /** Pro and Free go through the ai-proxy Edge Function with the server's key. */
    val usesServer get() = this != BYOK

    companion object {
        fun from(id: String?) = entries.firstOrNull { it.id == id }

        // Free with ads is shelved: AdMob serves real ads only to apps listed in a supported store.
        // The server side (ad_rewards, admob-reward) is kept; the app code is in git history (commit 80c1dbf).
        val choices = listOf(PRO, BYOK)
    }
}

/** What the server allows right now, from `ai_entitlement()`. Cached so screens can show it offline. */
data class AiEntitlement(
    val proUntil: Long?,
    val proSource: String?,
    val credits: Int,
    val usedToday: Int,
    val proDailyLimit: Int,
    val adsToday: Int,
    val freeDailyAdLimit: Int,
    val proPriceIdr: Int,
    val proPeriodDays: Int
) {
    /** Free users can still earn a credit by watching an ad today. */
    val canWatchAd get() = adsToday < freeDailyAdLimit

    val proActive get() = proUntil != null && proUntil > System.currentTimeMillis()
}

const val AI_PLAN_KEY = "ai_plan"

// Local cache of ai_entitlement(); the server stays the only source of truth.
private const val ENT_FETCHED = "ai_ent_fetched"
private const val ENT_PRO_UNTIL = "ai_ent_pro_until"
private const val ENT_PRO_SOURCE = "ai_ent_pro_source"
private const val ENT_CREDITS = "ai_ent_credits"
private const val ENT_USED = "ai_ent_used_today"
private const val ENT_PRO_LIMIT = "ai_ent_pro_limit"
private const val ENT_ADS = "ai_ent_ads_today"
private const val ENT_AD_LIMIT = "ai_ent_ad_limit"
private const val ENT_PRICE = "ai_ent_price_idr"
private const val ENT_PERIOD = "ai_ent_period_days"

/** Removed on sign-out together with the other per-account keys. */
val AI_ENTITLEMENT_KEYS = listOf(
    ENT_FETCHED, ENT_PRO_UNTIL, ENT_PRO_SOURCE, ENT_CREDITS, ENT_USED, ENT_PRO_LIMIT, ENT_ADS, ENT_AD_LIMIT, ENT_PRICE, ENT_PERIOD
)

class AiPlanRepository(private val context: Context) {
    val prefs: SharedPreferences = settingsPrefs(context)

    /** null until the user picks a plan on the Plan screen. */
    var plan: AiPlan?
        get() = AiPlan.from(prefs.getString(AI_PLAN_KEY, null))
        set(value) {
            prefs.edit().apply { if (value == null) remove(AI_PLAN_KEY) else putString(AI_PLAN_KEY, value.id) }.apply()
            ProfileSync.markDirty(context)
        }

    /** null until fetched once on this phone. */
    val entitlement: AiEntitlement?
        get() = if (!prefs.getBoolean(ENT_FETCHED, false)) null else AiEntitlement(
            proUntil = prefs.getLong(ENT_PRO_UNTIL, 0).takeIf { it > 0 },
            proSource = prefs.getString(ENT_PRO_SOURCE, null),
            credits = prefs.getInt(ENT_CREDITS, 0),
            usedToday = prefs.getInt(ENT_USED, 0),
            proDailyLimit = prefs.getInt(ENT_PRO_LIMIT, 0),
            adsToday = prefs.getInt(ENT_ADS, 0),
            freeDailyAdLimit = prefs.getInt(ENT_AD_LIMIT, 0),
            proPriceIdr = prefs.getInt(ENT_PRICE, 0),
            proPeriodDays = prefs.getInt(ENT_PERIOD, 0)
        )

    /** Pro was chosen but has ended (voucher or subscription ran out): the user must choose again. */
    val proEnded: Boolean
        get() = plan == AiPlan.PRO && entitlement?.proActive == false

    suspend fun refreshEntitlement(): AiEntitlement = withContext(Dispatchers.IO) {
        val row = supabase.postgrest.rpc("ai_entitlement").decodeAs<JsonObject>()
        fun str(key: String) = row[key]?.jsonPrimitive?.contentOrNull
        fun int(key: String) = row[key]?.jsonPrimitive?.intOrNull ?: 0
        val proUntil = if (row["pro_active"]?.jsonPrimitive?.booleanOrNull == true) {
            str("pro_until")?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() }
        } else null
        prefs.edit()
            .putBoolean(ENT_FETCHED, true)
            .putLong(ENT_PRO_UNTIL, proUntil ?: 0)
            .putString(ENT_PRO_SOURCE, str("pro_source"))
            .putInt(ENT_CREDITS, int("credits"))
            .putInt(ENT_USED, int("used_today"))
            .putInt(ENT_PRO_LIMIT, int("pro_daily_limit"))
            .putInt(ENT_ADS, int("ads_today"))
            .putInt(ENT_AD_LIMIT, int("free_daily_ad_limit"))
            .putInt(ENT_PRICE, int("pro_price_idr"))
            .putInt(ENT_PERIOD, int("pro_period_days"))
            .apply()
        entitlement!!
    }

    /** Redeems [code]. Returns a message for the user; on success Pro is active and chosen. */
    suspend fun redeemVoucher(code: String): VoucherResult = withContext(Dispatchers.IO) {
        // A voucher on top of active Pro adds days, so the confirmation says "extended".
        val wasPro = entitlement?.proActive == true
        val result = try {
            supabase.postgrest.rpc("redeem_voucher", buildJsonObject { put("p_code", code) }).decodeAs<JsonObject>()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            return@withContext VoucherResult(false, context.getString(R.string.voucher_no_server))
        }
        when (result["status"]?.jsonPrimitive?.contentOrNull) {
            "ok" -> {
                // The server already set profiles.ai_plan; mirror it without waiting for the next pull.
                prefs.edit().putString(AI_PLAN_KEY, AiPlan.PRO.id).apply()
                runCatching { refreshEntitlement() }
                val proUntil = result["pro_until"]?.jsonPrimitive?.contentOrNull
                    ?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() }
                VoucherResult(true, context.getString(R.string.voucher_applied), proUntil, extended = wasPro)
            }
            "already_redeemed" -> VoucherResult(false, context.getString(R.string.voucher_already_used))
            "expired" -> VoucherResult(false, context.getString(R.string.voucher_expired))
            "used_up" -> VoucherResult(false, context.getString(R.string.voucher_used_up))
            "too_many_attempts" -> VoucherResult(false, context.getString(R.string.voucher_too_many))
            else -> VoucherResult(false, context.getString(R.string.voucher_invalid))
        }
    }
}

class VoucherResult(
    val success: Boolean,
    val message: String,
    val proUntil: Long? = null,
    val extended: Boolean = false
)

/** The chosen plan and cached entitlement, updated whenever sync or a refresh writes them. */
@Composable
fun rememberAiPlanState(): State<Pair<AiPlan?, AiEntitlement?>> {
    val context = LocalContext.current
    val repo = remember { AiPlanRepository(context) }
    val state = remember { mutableStateOf(repo.plan to repo.entitlement) }
    DisposableEffect(repo) {
        // Prefs keep listeners weakly, so this one lives in the effect.
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == AI_PLAN_KEY || key.startsWith("ai_ent_")) state.value = repo.plan to repo.entitlement
        }
        repo.prefs.registerOnSharedPreferenceChangeListener(listener)
        state.value = repo.plan to repo.entitlement
        onDispose { repo.prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return state
}
