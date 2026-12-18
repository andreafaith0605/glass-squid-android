package com.vsudcst.hayag.journey

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vsudcst.hayag.BuildConfig
import com.vsudcst.hayag.SupabaseClient
import com.vsudcst.hayag.ui.SignInState
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class HayagViewModel : ViewModel() {
    private val apiClient = HttpClient(Android) {
        followRedirects = false
        install(HttpTimeout) {
            connectTimeoutMillis = 8_000
            requestTimeoutMillis = 15_000
        }
    }
    private val journey = HayagJourney(
        scope = viewModelScope,
        api = FlaskHayagApi(apiClient, BuildConfig.HAYAG_API_BASE_URL),
        session = SupabaseClient,
    )

    private val mutableSignInState = MutableStateFlow<SignInState>(SignInState.LoadingSession)
    val signInState: StateFlow<SignInState> = mutableSignInState.asStateFlow()
    val journeyState: StateFlow<JourneyState> = journey.state

    private var sessionAttached = false

    init {
        viewModelScope.launch {
            SupabaseClient.client.auth.sessionStatus.collect { status ->
                when (status) {
                    is SessionStatus.Authenticated -> {
                        if (!sessionAttached && mutableSignInState.value != SignInState.SigningIn) {
                            attachSession()
                        }
                    }
                    is SessionStatus.NotAuthenticated -> {
                        if (sessionAttached) {
                            sessionAttached = false
                            if (journey.state.value !in setOf(JourneyState.SignInRequired, JourneyState.SigningOut)) {
                                journey.reset()
                                mutableSignInState.value = SignInState.Ready
                            }
                        } else if (mutableSignInState.value == SignInState.LoadingSession) {
                            mutableSignInState.value = SignInState.Ready
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    fun beginGoogleSignIn(): Boolean {
        if (mutableSignInState.value == SignInState.SigningIn) return false
        if (BuildConfig.GOOGLE_WEB_CLIENT_ID.isBlank()) {
            mutableSignInState.value = SignInState.Failed("Google sign-in is not configured on this build.")
            return false
        }
        mutableSignInState.value = SignInState.SigningIn
        return true
    }

    fun onGoogleSignInSucceeded() = attachSession()

    fun onGoogleSignInCancelled() {
        mutableSignInState.value = SignInState.Cancelled
    }

    fun onGoogleSignInFailed(message: String) {
        mutableSignInState.value = SignInState.Failed(message)
    }

    fun resolveAccount() = journey.resolve()

    fun retryJourney() = journey.retry()

    fun selectOrganization(organization: Organization) = journey.select(organization)

    fun reloadOrganizations() = journey.changeOrganization()

    fun signOut() = journey.signOut()

    private fun attachSession() {
        sessionAttached = true
        mutableSignInState.value = SignInState.Authenticated
        journey.start()
    }

    override fun onCleared() {
        super.onCleared()
        apiClient.close()
    }
}
