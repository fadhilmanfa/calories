package com.muhammadfadhil0.calories.data.ai

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.muhammadfadhil0.calories.data.akun.AuthRepository
import io.github.jan.supabase.auth.status.SessionStatus

/** Whether AI features can run: they need an account and a chosen plan (Pro or BYOK). */
enum class AiAccess { GUEST, NEEDS_PLAN, READY }

fun aiAccessOf(signedIn: Boolean, plan: AiPlan?, entitlement: AiEntitlement?): AiAccess = when {
    !signedIn -> AiAccess.GUEST
    // A plan that is no longer offered (Free with ads) or a Pro that ended means choosing again.
    plan == null || plan !in AiPlan.choices || (plan == AiPlan.PRO && entitlement?.proActive == false) -> AiAccess.NEEDS_PLAN
    else -> AiAccess.READY
}

/** A failed refresh (usually offline) keeps the saved session, so it still counts as signed in. */
fun SessionStatus.isSignedIn() = this is SessionStatus.Authenticated || this is SessionStatus.RefreshFailure

@Composable
fun rememberAiAccess(): AiAccess {
    val status by AuthRepository.status.collectAsState()
    val (plan, entitlement) = rememberAiPlanState().value
    return aiAccessOf(status.isSignedIn(), plan, entitlement)
}
