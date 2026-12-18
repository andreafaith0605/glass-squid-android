package com.vsudcst.hayag.journey

import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.SerializationException

interface HayagSession {
    fun accessToken(): String?
    suspend fun refresh()
    suspend fun clear()
    suspend fun signOut()
}

sealed interface JourneyState {
    data class Loading(val label: String) : JourneyState
    data object SigningOut : JourneyState
    data object NeedsResolution : JourneyState
    data object PendingMembership : JourneyState
    data class Organizations(val items: List<Organization>) : JourneyState
    data class Selected(
        val organization: Organization,
        val dashboard: Dashboard? = null,
        val problem: JourneyProblem? = null,
    ) : JourneyState
    data class Failed(val problem: JourneyProblem) : JourneyState
    data object SignInRequired : JourneyState
}

class HayagJourney(
    private val scope: CoroutineScope,
    private val api: HayagApi,
    private val session: HayagSession,
) {
    private enum class Step(val label: String) {
        READ_ACCOUNT("Checking account"), RESOLVE_ACCOUNT("Resolving account"), LOAD_ORGANIZATIONS("Loading organizations")
    }

    private val mutableState = MutableStateFlow<JourneyState>(JourneyState.Loading(Step.READ_ACCOUNT.label))
    val state = mutableState.asStateFlow()
    private var job: Job? = null
    private var currentStep = Step.READ_ACCOUNT

    fun start() = run(Step.READ_ACCOUNT)

    fun resolve() {
        if (state.value == JourneyState.NeedsResolution) run(Step.RESOLVE_ACCOUNT)
    }

    fun retry() {
        val selected = state.value as? JourneyState.Selected
        if (selected != null && job?.isActive != true) loadDashboard(selected.organization)
        if (state.value is JourneyState.Failed) run(currentStep)
    }

    fun select(organization: Organization) {
        val choices = state.value as? JourneyState.Organizations ?: return
        if (organization in choices.items) loadDashboard(organization)
    }

    private fun loadDashboard(organization: Organization) {
        val selected = JourneyState.Selected(organization)
        mutableState.value = selected
        job = scope.launch {
            val result = try {
                selected.copy(dashboard = request { api.dashboard(it, organization.uuid) })
            } catch (e: CancellationException) {
                throw e
            } catch (e: JourneyException) {
                ensureActive()
                if (e.problem == JourneyProblem.SIGN_IN_REQUIRED) {
                    onProblem(e.problem)
                    return@launch
                }
                selected.copy(problem = e.problem)
            } catch (_: SerializationException) {
                selected.copy(problem = JourneyProblem.INVALID_RESPONSE)
            } catch (_: Exception) {
                selected.copy(problem = JourneyProblem.UNAVAILABLE)
            }
            ensureActive()
            mutableState.value = result
        }
    }

    fun changeOrganization() {
        if (state.value == JourneyState.PendingMembership || state.value is JourneyState.Selected) {
            job?.cancel()
            run(Step.LOAD_ORGANIZATIONS)
        }
    }

    fun reset() {
        job?.cancel()
        job = null
        mutableState.value = JourneyState.Loading(Step.READ_ACCOUNT.label)
    }

    fun signOut() {
        val previous = job
        previous?.cancel()
        mutableState.value = JourneyState.SigningOut
        job = scope.launch {
            previous?.join()
            try {
                session.signOut()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The session adapter clears local storage even if revocation fails.
            }
            mutableState.value = JourneyState.SignInRequired
        }
    }

    private fun run(step: Step) {
        if (job?.isActive == true) return
        currentStep = step
        mutableState.value = JourneyState.Loading(step.label)
        job = scope.launch {
            try {
                when (step) {
                    Step.READ_ACCOUNT -> request(api::readAccount)
                    Step.RESOLVE_ACCOUNT -> request(api::resolveAccount)
                    Step.LOAD_ORGANIZATIONS -> Unit
                }
                currentStep = Step.LOAD_ORGANIZATIONS
                mutableState.value = JourneyState.Loading(currentStep.label)
                val organizations = loadOrganizations()
                mutableState.value = if (organizations.isEmpty()) JourneyState.PendingMembership
                    else JourneyState.Organizations(organizations)
            } catch (e: CancellationException) {
                throw e
            } catch (e: JourneyException) {
                onProblem(e.problem)
            } catch (_: SerializationException) {
                mutableState.value = JourneyState.Failed(JourneyProblem.INVALID_RESPONSE)
            } catch (_: Exception) {
                mutableState.value = JourneyState.Failed(JourneyProblem.UNAVAILABLE)
            }
        }
    }

    private suspend fun onProblem(problem: JourneyProblem) {
        mutableState.value = when {
            problem == JourneyProblem.NO_LINKED_ACCOUNT && currentStep == Step.READ_ACCOUNT -> JourneyState.NeedsResolution
            problem == JourneyProblem.SIGN_IN_REQUIRED -> JourneyState.SignInRequired
            else -> JourneyState.Failed(problem)
        }
        if (problem == JourneyProblem.SIGN_IN_REQUIRED || problem == JourneyProblem.UNAUTHORIZED_TESTER) {
            try {
                session.clear()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep protected state hidden if local session storage is unavailable.
            }
        }
    }

    private suspend fun <T> request(call: suspend (String) -> T): T {
        val token = session.accessToken() ?: throw JourneyException(JourneyProblem.SIGN_IN_REQUIRED)
        try {
            return call(token)
        } catch (e: JourneyException) {
            if (e.problem != JourneyProblem.SIGN_IN_REQUIRED) throw e
        }
        session.refresh()
        val refreshed = session.accessToken() ?: throw JourneyException(JourneyProblem.SIGN_IN_REQUIRED)
        return call(refreshed)
    }

    private suspend fun loadOrganizations(): List<Organization> {
        val organizations = linkedMapOf<String, Organization>()
        for (page in 1..MAX_PAGES) {
            val result = request { api.organizations(it, page, PAGE_SIZE) }
            val metadata = result.pagination
            if (metadata.page != page || metadata.pageSize != PAGE_SIZE ||
                metadata.count != result.organizations.size || metadata.count !in 0..PAGE_SIZE
            ) throw JourneyException(JourneyProblem.INVALID_RESPONSE)

            for (organization in result.organizations) {
                val canonicalUuid = try {
                    UUID.fromString(organization.uuid).toString()
                } catch (_: IllegalArgumentException) {
                    throw JourneyException(JourneyProblem.INVALID_RESPONSE)
                }
                if (canonicalUuid != organization.uuid || organization.name.isBlank() ||
                    organizations.putIfAbsent(organization.uuid, organization) != null
                ) throw JourneyException(JourneyProblem.INVALID_RESPONSE)
            }
            if (metadata.count < PAGE_SIZE) return organizations.values.toList()
        }
        throw JourneyException(JourneyProblem.INVALID_RESPONSE)
    }

    private companion object {
        const val PAGE_SIZE = 50
        const val MAX_PAGES = 1_000
    }
}
