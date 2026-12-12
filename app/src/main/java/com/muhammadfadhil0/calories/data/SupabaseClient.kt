package com.muhammadfadhil0.calories.data

import com.muhammadfadhil0.calories.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.storage.Storage

/** Deep link the auth emails and OAuth redirects come back to; also in AndroidManifest.xml. */
const val AUTH_SCHEME = "com.muhammadfadhil0.calories"
const val AUTH_HOST = "auth-callback"

/** The app's single Supabase client. The session is saved on the device and refreshed by the library. */
val supabase: SupabaseClient by lazy {
    createSupabaseClient(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_PUBLISHABLE_KEY) {
        install(Auth) {
            // PKCE keeps the tokens out of the redirect URL the browser can see.
            flowType = FlowType.PKCE
            scheme = AUTH_SCHEME
            host = AUTH_HOST
        }
        install(Postgrest)
        install(Storage)
    }
}

const val MEAL_PHOTOS_BUCKET = "meal-photos"
