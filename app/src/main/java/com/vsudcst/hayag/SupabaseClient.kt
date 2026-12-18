package com.vsudcst.hayag

import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.SignOutScope
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.exception.AuthErrorCode
import io.github.jan.supabase.auth.exception.AuthRestException
import com.vsudcst.hayag.journey.HayagSession
import com.vsudcst.hayag.journey.JourneyException
import com.vsudcst.hayag.journey.JourneyProblem

object SupabaseClient : HayagSession {

    val client = createSupabaseClient(
        supabaseUrl = BuildConfig.SUPABASE_URL,
        supabaseKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY
    ) {
        install(Auth) {
            autoLoadFromStorage = true
            autoSaveToStorage = true
            alwaysAutoRefresh = false
            enableLifecycleCallbacks = false
        }
    }

    override fun accessToken(): String? = client.auth.currentAccessTokenOrNull()

    override suspend fun refresh() {
        try {
            client.auth.refreshCurrentSession()
        } catch (e: AuthRestException) {
            if (e.errorCode in setOf(
                    AuthErrorCode.BadJwt, AuthErrorCode.UserNotFound, AuthErrorCode.SessionNotFound,
                    AuthErrorCode.SessionExpired, AuthErrorCode.RefreshTokenNotFound,
                    AuthErrorCode.RefreshTokenAlreadyUsed, AuthErrorCode.InvalidCredentials,
                )
            ) throw JourneyException(JourneyProblem.SIGN_IN_REQUIRED)
            throw e
        }
    }

    override suspend fun clear() = client.auth.clearSession()

    override suspend fun signOut() {
        try {
            client.auth.signOut(SignOutScope.LOCAL)
        } finally {
            clear()
        }
    }
}
