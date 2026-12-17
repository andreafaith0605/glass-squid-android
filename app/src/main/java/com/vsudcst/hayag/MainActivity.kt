package com.vsudcst.hayag

import android.os.Bundle
import android.util.Log
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.lifecycle.lifecycleScope
import io.github.jan.supabase.auth.auth
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.IDToken
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.security.SecureRandom
import com.vsudcst.hayag.ui.MainScreen
import com.vsudcst.hayag.ui.SignInState

class MainActivity : AppCompatActivity() {
    private enum class AuthStage(val label: String) {
        CREDENTIAL_MANAGER("credential_manager_request"),
        GOOGLE_CREDENTIAL("google_credential_extraction"),
        SUPABASE_EXCHANGE("supabase_id_token_exchange"),
        SESSION_ESTABLISHMENT("supabase_session_establishment"),
        UNEXPECTED("unexpected_authentication_failure")
    }

    private var authStage = AuthStage.CREDENTIAL_MANAGER
    private var signInState by mutableStateOf<SignInState>(SignInState.LoadingSession)
    private val credentialManager by lazy { CredentialManager.create(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                MainScreen(signInState = signInState, onGoogleSignIn = ::signInWithGoogle)
            }
        }
        lifecycleScope.launch {
            SupabaseClient.client.auth.sessionStatus.collect { status ->
                signInState = when (status) {
                    is io.github.jan.supabase.auth.status.SessionStatus.Authenticated -> SignInState.Authenticated
                    is io.github.jan.supabase.auth.status.SessionStatus.NotAuthenticated -> SignInState.Ready
                    else -> SignInState.LoadingSession
                }
            }
        }
    }

    private fun signInWithGoogle() {
        if (BuildConfig.GOOGLE_WEB_CLIENT_ID.isBlank()) {
            signInState = SignInState.Failed("Google sign-in is not configured on this build.")
            return
        }
        lifecycleScope.launch {
            signInState = SignInState.SigningIn
            authStage = AuthStage.CREDENTIAL_MANAGER
            try {
                val rawNonce = createNonce()
                val googleOption = GetGoogleIdOption.Builder()
                    .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
                    .setNonce(sha256(rawNonce))
                    .setFilterByAuthorizedAccounts(false)
                    .build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(googleOption)
                    .build()
                val result = credentialManager.getCredential(this@MainActivity, request)
                if (result.credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    logAuthFailure(
                        AuthStage.GOOGLE_CREDENTIAL,
                        IllegalStateException("Unsupported credential type"),
                        "unsupported_credential"
                    )
                    signInState = SignInState.Failed("Google did not return a supported sign-in credential.")
                    return@launch
                }

                authStage = AuthStage.GOOGLE_CREDENTIAL
                val googleCredential = try {
                    GoogleIdTokenCredential.createFrom(result.credential.data)
                } catch (e: GoogleIdTokenParsingException) {
                    logAuthFailure(AuthStage.GOOGLE_CREDENTIAL, e, "invalid_google_credential")
                    signInState = SignInState.Failed("Google returned an invalid sign-in credential.")
                    return@launch
                }

                if (googleCredential.idToken.isBlank()) {
                    logAuthFailure(
                        AuthStage.GOOGLE_CREDENTIAL,
                        IllegalStateException("Google ID token is empty"),
                        "missing_google_id_token"
                    )
                    signInState = SignInState.Failed("Google returned an invalid sign-in credential.")
                    return@launch
                }

                authStage = AuthStage.SUPABASE_EXCHANGE
                try {
                    SupabaseClient.client.auth.signInWith(IDToken) {
                        idToken = googleCredential.idToken
                        provider = Google
                        nonce = rawNonce
                    }
                } catch (e: Exception) {
                    logAuthFailure(AuthStage.SUPABASE_EXCHANGE, e, safeErrorCategory(e))
                    signInState = SignInState.Failed("Sign-in failed. Check your connection and try again.")
                    return@launch
                }

                authStage = AuthStage.SESSION_ESTABLISHMENT
                if (SupabaseClient.client.auth.currentSessionOrNull() == null) {
                    logAuthFailure(
                        AuthStage.SESSION_ESTABLISHMENT,
                        IllegalStateException("Supabase returned without a current session"),
                        "session_not_established"
                    )
                    signInState = SignInState.Failed("Sign-in failed. Check your connection and try again.")
                    return@launch
                }
                signInState = SignInState.Authenticated
            } catch (_: GetCredentialCancellationException) {
                Log.i(TAG_AUTH, "stage=${AuthStage.CREDENTIAL_MANAGER.label} category=user_cancelled")
                signInState = SignInState.Cancelled
            } catch (e: GetCredentialException) {
                logAuthFailure(AuthStage.CREDENTIAL_MANAGER, e, "credential_request_failed")
                signInState = SignInState.Failed("Google sign-in could not be completed. Please try again.")
            } catch (e: Exception) {
                logAuthFailure(authStage, e, safeErrorCategory(e))
                signInState = SignInState.Failed("Sign-in failed. Check your connection and try again.")
            }
        }
    }

    private fun logAuthFailure(stage: AuthStage, exception: Exception, category: String) {
        Log.w(
            TAG_AUTH,
            "stage=${stage.label} exception=${exception.javaClass.simpleName} category=$category"
        )
    }

    private fun safeErrorCategory(exception: Exception): String = when (exception.javaClass.simpleName) {
        "HttpRequestTimeoutException", "SocketTimeoutException" -> "network_timeout"
        "HttpRequestException", "UnknownHostException", "ConnectException" -> "network_error"
        "RestException", "AuthRestException" -> "supabase_auth_rejection"
        else -> "unexpected_exception"
    }

    private fun createNonce(): String = ByteArray(32)
        .also(SecureRandom()::nextBytes)
        .joinToString("") { "%02x".format(it) }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

    private companion object {
        const val TAG_AUTH = "HayagAuth"
    }
}
