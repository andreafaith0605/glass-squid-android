package com.vsudcst.hayag.journey

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vsudcst.hayag.BuildConfig
import com.vsudcst.hayag.SupabaseClient
import com.vsudcst.hayag.ui.SignInState
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.status.SessionStatus
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CancellationException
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

    fun completeGoogleSignIn(googleIdToken: String, rawNonce: String) {
        viewModelScope.launch {
            try {
                SupabaseClient.client.auth.signInWith(IDToken) {
                    idToken = googleIdToken
                    provider = Google
                    nonce = rawNonce
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(
                    TAG_AUTH,
                    "stage=supabase_id_token_exchange exception=${e.javaClass.simpleName} category=${safeErrorCategory(e)}"
                )
                mutableSignInState.value = SignInState.Failed("Sign-in failed. Check your connection and try again.")
                return@launch
            }

            if (SupabaseClient.client.auth.currentSessionOrNull() == null) {
                Log.w(
                    TAG_AUTH,
                    "stage=supabase_session_establishment exception=IllegalStateException category=session_not_established"
                )
                mutableSignInState.value = SignInState.Failed("Sign-in failed. Check your connection and try again.")
                return@launch
            }
            attachSession()
        }
    }

    fun onGoogleSignInCancelled() {
        mutableSignInState.value = SignInState.Cancelled
    }

    fun onGoogleSignInInterrupted() {
        if (mutableSignInState.value == SignInState.SigningIn) {
            mutableSignInState.value = SignInState.Ready
        }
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

    private fun safeErrorCategory(exception: Exception): String = when (exception.javaClass.simpleName) {
        "HttpRequestTimeoutException", "SocketTimeoutException" -> "network_timeout"
        "HttpRequestException", "UnknownHostException", "ConnectException" -> "network_error"
        "RestException", "AuthRestException" -> "supabase_auth_rejection"
        else -> "unexpected_exception"
    }

    override fun onCleared() {
        apiClient.close()
    }

    private companion object {
        const val TAG_AUTH = "HayagAuth"
    }
}
