package com.muhammadfadhil0.calories.ui.components

import androidx.compose.runtime.compositionLocalOf

/**
 * Sign-in state and actions for screens inside the app. Provided by MainActivity, which shows the
 * Login and Plan pages above the app. The default (previews) behaves like a signed-in user with a plan.
 */
class AuthActions(
    val signedIn: Boolean,
    /** Signed in with a usable plan: [requestAi] would run its action right away. */
    val aiReady: Boolean,
    /** Opens the Login page. */
    val openLogin: () -> Unit,
    /**
     * Runs [onReady] now when AI can be used; otherwise opens Login or Plan first and runs it once
     * the user is through. Every AI entry point goes through this.
     */
    val requestAi: (onReady: () -> Unit) -> Unit
)

val LocalAuth = compositionLocalOf { AuthActions(signedIn = true, aiReady = true, openLogin = {}, requestAi = { it() }) }
