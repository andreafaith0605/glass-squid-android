package com.vsudcst.hayag.journey

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vsudcst.hayag.BuildConfig
import com.vsudcst.hayag.SupabaseClient
import com.vsudcst.hayag.demo.DemoActionResult
import com.vsudcst.hayag.demo.DemoHayagRepository
import com.vsudcst.hayag.demo.OrgWorkspace
import com.vsudcst.hayag.demo.OrganizationSummary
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

data class DemoFeedback(
    val message: String,
    val isError: Boolean = false,
)

class HayagViewModel(application: Application) : AndroidViewModel(application) {
    private val apiClient = HttpClient(Android) {
        followRedirects = false
        install(HttpTimeout) {
            connectTimeoutMillis = 8_000
            requestTimeoutMillis = 15_000
        }
    }

    @Suppress("unused")
    private val liveApi = FlaskHayagApi(apiClient, BuildConfig.HAYAG_API_BASE_URL)

    private val demoRepository = DemoHayagRepository(
        storageDir = application.filesDir,
        currentUserNameProvider = ::currentSignedInName,
    )

    private val journey = HayagJourney(
        scope = viewModelScope,
        api = demoRepository,
        session = SupabaseClient,
    )

    private val mutableSignInState = MutableStateFlow<SignInState>(SignInState.LoadingSession)
    val signInState: StateFlow<SignInState> = mutableSignInState.asStateFlow()
    val journeyState: StateFlow<JourneyState> = journey.state

    val organizationSummaries: StateFlow<List<OrganizationSummary>> =
        demoRepository.snapshot
            .map { demoRepository.organizationSummaries(it) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = demoRepository.organizationSummaries(),
            )

    val activeWorkspace: StateFlow<OrgWorkspace?> =
        combine(journey.state, demoRepository.snapshot) { state, snapshot ->
            val selected = state as? JourneyState.Selected ?: return@combine null
            demoRepository.workspaceFor(selected.organization.uuid, snapshot)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = null,
        )

    private val mutableFeedback = MutableStateFlow<DemoFeedback?>(null)
    val feedback: StateFlow<DemoFeedback?> = mutableFeedback.asStateFlow()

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
                            val currentJourney = journey.state.value
                            val keepBlockedState = currentJourney in setOf(
                                JourneyState.SignInRequired,
                                JourneyState.SigningOut,
                                JourneyState.Failed(JourneyProblem.UNAUTHORIZED_TESTER),
                            )
                            if (!keepBlockedState) {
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

    fun selectOrganization(organization: Organization) {
        mutableFeedback.value = null
        journey.select(organization)
    }

    fun reloadOrganizations() {
        mutableFeedback.value = null
        journey.changeOrganization()
    }

    fun signOut() {
        mutableFeedback.value = null
        journey.signOut()
    }

    fun dismissFeedback() {
        mutableFeedback.value = null
    }

    fun recordTransaction(
        orgUuid: String,
        income: Boolean,
        description: String,
        category: String,
        payee: String,
        amountCentavos: Long,
        receiptNumber: String,
        receiptIssuer: String,
        onComplete: (DemoActionResult) -> Unit = {},
    ) {
        viewModelScope.launch {
            val result = demoRepository.recordTransaction(
                orgUuid = orgUuid,
                income = income,
                description = description,
                category = category,
                payee = payee,
                amountCentavos = amountCentavos,
                receiptNumber = receiptNumber,
                receiptIssuer = receiptIssuer,
            )
            publish(result)
            onComplete(result)
        }
    }

    fun verifyTransaction(orgUuid: String, transactionId: String, onComplete: (DemoActionResult) -> Unit = {}) {
        viewModelScope.launch {
            val result = demoRepository.verifyTransaction(orgUuid, transactionId)
            publish(result)
            onComplete(result)
        }
    }

    fun rejectTransaction(
        orgUuid: String,
        transactionId: String,
        reason: String,
        onComplete: (DemoActionResult) -> Unit = {},
    ) {
        viewModelScope.launch {
            val result = demoRepository.rejectTransaction(orgUuid, transactionId, reason)
            publish(result)
            onComplete(result)
        }
    }

    fun voidTransaction(
        orgUuid: String,
        transactionId: String,
        reason: String,
        onComplete: (DemoActionResult) -> Unit = {},
    ) {
        viewModelScope.launch {
            val result = demoRepository.voidTransaction(orgUuid, transactionId, reason)
            publish(result)
            onComplete(result)
        }
    }

    fun recordFine(
        orgUuid: String,
        memberName: String,
        reason: String,
        amountCentavos: Long,
        onComplete: (DemoActionResult) -> Unit = {},
    ) {
        viewModelScope.launch {
            val result = demoRepository.recordFine(orgUuid, memberName, reason, amountCentavos)
            publish(result)
            onComplete(result)
        }
    }

    fun markFinePaid(orgUuid: String, fineId: String, onComplete: (DemoActionResult) -> Unit = {}) {
        viewModelScope.launch {
            val result = demoRepository.markFinePaid(orgUuid, fineId)
            publish(result)
            onComplete(result)
        }
    }

    fun resetDemoData() {
        viewModelScope.launch {
            val result = demoRepository.resetDemoData()
            publish(result)
        }
    }

    private fun publish(result: DemoActionResult) {
        mutableFeedback.value = DemoFeedback(message = result.message, isError = !result.ok)
    }

    private fun attachSession() {
        sessionAttached = true
        mutableSignInState.value = SignInState.Authenticated
        journey.start()
    }

    private fun currentSignedInName(): String {
        val user = runCatching { SupabaseClient.client.auth.currentUserOrNull() }.getOrNull()
        val fullName = user?.userMetadata?.get("full_name")?.jsonPrimitive?.contentOrNull?.trim()
        if (!fullName.isNullOrEmpty()) return fullName
        val emailPrefix = user?.email?.substringBefore("@")?.trim()
        if (!emailPrefix.isNullOrEmpty()) return emailPrefix
        return "Demo Officer"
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
