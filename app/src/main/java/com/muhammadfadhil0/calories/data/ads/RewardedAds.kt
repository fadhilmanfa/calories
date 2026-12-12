package com.muhammadfadhil0.calories.data.ads

import android.app.Activity
import android.os.Bundle
import com.google.ads.mediation.admob.AdMobAdapter
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.gms.ads.rewarded.ServerSideVerificationOptions
import com.muhammadfadhil0.calories.BuildConfig
import com.muhammadfadhil0.calories.data.ai.AiPlanRepository
import com.muhammadfadhil0.calories.data.supabase
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

private const val GOOGLE_TEST_REWARDED_ID = "ca-app-pub-3940256099942544/5224354917"

/** A failure whose message can be shown as-is. */
class AdException(message: String) : Exception(message)

/**
 * Free plan: one rewarded ad = one AI credit. The credit is added by the server, from AdMob's
 * server-side verification callback (admob-reward), never by the app on its own.
 */
object RewardedAds {
    /** Loads and shows one rewarded ad, then waits until the server has added the credit. */
    suspend fun watchForCredit(activity: Activity, repo: AiPlanRepository) {
        val userId = supabase.auth.currentUserOrNull()?.id ?: throw AdException("Sign in to watch an ad.")
        val before = repo.entitlement?.credits ?: 0
        MobileAds.initialize(activity)
        val ad = load(activity)
        // The user id goes to Google only inside the SSV options, so the callback knows whom to credit.
        ad.setServerSideVerificationOptions(ServerSideVerificationOptions.Builder().setUserId(userId).build())
        if (!show(activity, ad)) throw AdException("Watch the whole ad to get a free scan.")

        // Test ads never send SSV callbacks; while ai_config.allow_client_ad_rewards is on, report it here.
        val testClaim = runCatching {
            supabase.postgrest.rpc("claim_test_ad_reward").decodeAs<JsonObject>()["status"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()
        // Google's test unit never sends SSV callbacks, so without test mode no credit can arrive; say so instead of waiting.
        if (BuildConfig.ADMOB_REWARDED_ID == GOOGLE_TEST_REWARDED_ID && testClaim == "disabled") {
            throw AdException("Test ads don't add credits. Turn on allow_client_ad_rewards in ai_config to test.")
        }
        // The SSV callback usually lands within a few seconds.
        repeat(8) { attempt ->
            val now = runCatching { repo.refreshEntitlement() }.getOrNull()
            if (now != null && now.credits > before) return
            if (now != null && !now.canWatchAd) throw AdException("You've reached today's ad limit. Try again tomorrow or go Pro.")
            if (attempt < 7) delay(1_500)
        }
        throw AdException("Your free scan is on its way. Try again in a moment.")
    }

    private suspend fun load(activity: Activity): RewardedAd = suspendCancellableCoroutine { cont ->
        // Non-personalized ads: this is a health app, so no ad profile is built from it.
        val extras = Bundle().apply { putString("npa", "1") }
        val request = AdRequest.Builder().addNetworkExtrasBundle(AdMobAdapter::class.java, extras).build()
        RewardedAd.load(activity, BuildConfig.ADMOB_REWARDED_ID, request, object : RewardedAdLoadCallback() {
            override fun onAdLoaded(ad: RewardedAd) {
                if (cont.isActive) cont.resume(ad)
            }

            override fun onAdFailedToLoad(error: LoadAdError) {
                if (cont.isActive) cont.resumeWith(Result.failure(AdException("No ad is available right now. Try again later.")))
            }
        })
    }

    /** true when the user earned the reward (watched to the end) before closing the ad. */
    private suspend fun show(activity: Activity, ad: RewardedAd): Boolean = suspendCancellableCoroutine { cont ->
        var earned = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                if (cont.isActive) cont.resume(earned)
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                if (cont.isActive) cont.resumeWith(Result.failure(AdException("The ad couldn't be shown. Try again.")))
            }
        }
        ad.show(activity) { earned = true }
    }
}
