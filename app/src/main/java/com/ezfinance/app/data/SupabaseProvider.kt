package com.ezfinance.app.data

import com.ezfinance.app.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest

/**
 * One client, created once. URL and anon/publishable key come from BuildConfig,
 * populated from the gitignored android/local.properties. No service-role key exists.
 *
 * Version-specific API verified from supabase-kt 3.9.0 sources (not older docs):
 * Auth plugin object `Auth`, config fields `autoLoadFromStorage`/`alwaysAutoRefresh`.
 * Docs: https://supabase.com/llms/kotlin.txt and
 * https://supabase.com/docs/reference/kotlin/installing
 */
object SupabaseProvider {

    val isConfigured: Boolean
        get() = BuildConfig.SUPABASE_URL.startsWith("https://") && BuildConfig.SUPABASE_ANON_KEY.isNotBlank()

    val client: SupabaseClient by lazy {
        require(isConfigured) {
            "Supabase credentials missing: add supabase.url and supabase.anonKey to android/local.properties"
        }
        createSupabaseClient(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_ANON_KEY) {
            install(Auth) {
                autoLoadFromStorage = true
                autoSaveToStorage = true
                alwaysAutoRefresh = true
            }
            install(Postgrest)
        }
    }
}
