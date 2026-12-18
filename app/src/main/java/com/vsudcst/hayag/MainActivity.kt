package com.vsudcst.hayag

import android.os.Bundle
import android.util.Log
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.lifecycleScope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.vsudcst.hayag.journey.HayagViewModel
import com.vsudcst.hayag.ui.MainScreen
import com.vsudcst.hayag.ui.WorkspaceActions
import com.vsudcst.hayag.ui.theme.HayagTheme
import java.security.MessageDigest
import java.security.SecureRandom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private enum class AuthStage(val label: String) {
        CREDENTIAL_MANAGER("credential_manager_request"),
        GOOGLE_CREDENTIAL("google_credential_extraction"),
    }

    private var authStage = AuthStage.CREDENTIAL_MANAGER
    private val viewModel: HayagViewModel by viewModels()
    private val credentialManager by lazy { CredentialManager.create(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.BLACK)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            HayagTheme {
                val signInState by viewModel.signInState.collectAsState()
                val journeyState by viewModel.journeyState.collectAsState()
                val summaries by viewModel.organizationSummaries.collectAsState()
                val activeWorkspace by viewModel.activeWorkspace.collectAsState()
                val feedback by viewModel.feedback.collectAsState()
                MainScreen(
                    signInState = signInState,
                    onGoogleSignIn = ::signInWithGoogle,
                    journeyState = journeyState,
                    onResolve = viewModel::resolveAccount,
                    onRetry = viewModel::retryJourney,
                    onSelectOrganization = viewModel::selectOrganization,
                    onReloadOrganizations = viewModel::reloadOrganizations,
                    onSignOut = viewModel::signOut,
                    organizationSummaries = summaries,
                    activeWorkspace = activeWorkspace,
                    feedback = feedback,
                    workspaceActions = WorkspaceActions(
                        onRecordTransaction = viewModel::recordTransaction,
                        onVerifyTransaction = viewModel::verifyTransaction,
                        onRejectTransaction = viewModel::rejectTransaction,
                        onVoidTransaction = viewModel::voidTransaction,
                        onRecordFine = viewModel::recordFine,
                        onMarkFinePaid = viewModel::markFinePaid,
                        onResetDemoData = viewModel::resetDemoData,
                        onDismissFeedback = viewModel::dismissFeedback,
                    ),
                )
            }
        }
    }

    private fun signInWithGoogle() {
        if (!viewModel.beginGoogleSignIn()) return
        lifecycleScope.launch {
            authStage = AuthStage.CREDENTIAL_MANAGER
            try {
                val rawNonce = createNonce()
                val googleOption = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID)
                    .setNonce(sha256(rawNonce))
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
                    viewModel.onGoogleSignInFailed("Google did not return a supported sign-in credential.")
                    return@launch
                }

                authStage = AuthStage.GOOGLE_CREDENTIAL
                val googleCredential = try {
                    GoogleIdTokenCredential.createFrom(result.credential.data)
                } catch (e: GoogleIdTokenParsingException) {
                    logAuthFailure(AuthStage.GOOGLE_CREDENTIAL, e, "invalid_google_credential")
                    viewModel.onGoogleSignInFailed("Google returned an invalid sign-in credential.")
                    return@launch
                }

                if (googleCredential.idToken.isBlank()) {
                    logAuthFailure(
                        AuthStage.GOOGLE_CREDENTIAL,
                        IllegalStateException("Google ID token is empty"),
                        "missing_google_id_token"
                    )
                    viewModel.onGoogleSignInFailed("Google returned an invalid sign-in credential.")
                    return@launch
                }

                viewModel.completeGoogleSignIn(googleCredential.idToken, rawNonce)
            } catch (_: GetCredentialCancellationException) {
                Log.i(TAG_AUTH, "stage=${AuthStage.CREDENTIAL_MANAGER.label} category=user_cancelled")
                viewModel.onGoogleSignInCancelled()
            } catch (e: NoCredentialException) {
                logAuthFailure(AuthStage.CREDENTIAL_MANAGER, e, "no_google_credential")
                viewModel.onGoogleSignInFailed(
                    "No Google sign-in account was returned. Confirm a Google account is signed in on this device and authorized for this build."
                )
            } catch (e: GetCredentialException) {
                logAuthFailure(AuthStage.CREDENTIAL_MANAGER, e, "credential_request_failed")
                viewModel.onGoogleSignInFailed("Google sign-in could not be completed. Please try again.")
            } catch (e: CancellationException) {
                viewModel.onGoogleSignInInterrupted()
                throw e
            } catch (e: Exception) {
                logAuthFailure(authStage, e, "unexpected_exception")
                viewModel.onGoogleSignInFailed("Sign-in failed. Check your connection and try again.")
            }
        }
    }

    private fun logAuthFailure(stage: AuthStage, exception: Exception, category: String) {
        Log.w(
            TAG_AUTH,
            "stage=${stage.label} exception=${exception.javaClass.simpleName} category=$category"
        )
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
