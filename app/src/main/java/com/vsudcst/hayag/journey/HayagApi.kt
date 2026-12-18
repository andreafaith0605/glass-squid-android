package com.vsudcst.hayag.journey

import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.parameter
import io.ktor.client.request.request
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Organization(val uuid: String, val name: String, val role: String? = null)

@Serializable
data class OrganizationPage(val organizations: List<Organization>, val pagination: Pagination)

@Serializable
data class Pagination(val page: Int, val pageSize: Int, val count: Int)

@Serializable
data class Dashboard(
    val organizationUuid: String,
    val totalBudgetCentavos: Long,
    val fundBalanceCentavos: Long,
    val verifiedIncomeCentavos: Long,
    val verifiedExpensesCentavos: Long,
    val remainingBudgetCentavos: Long,
    val pendingCentavos: Long,
    val finesCollectedCentavos: Long,
    val finesOutstandingCentavos: Long,
    val categories: List<CategoryBudget>,
    val role: String,
    val recent: List<RecentTransaction>,
    val displayName: String? = null,
    val reviewQueue: List<RecentTransaction> = emptyList(),
)

@Serializable
data class RecentTransaction(
    val description: String, val category: String, val income: Boolean,
    val amountCentavos: Long, val status: String, val date: String,
)

@Serializable
data class CategoryBudget(val name: String, val allocatedCentavos: Long, val spentCentavos: Long)

interface HayagApi {
    suspend fun dashboard(token: String, uuid: String): Dashboard
    suspend fun readAccount(token: String)
    suspend fun resolveAccount(token: String)
    suspend fun organizations(token: String, page: Int, pageSize: Int): OrganizationPage
}

enum class JourneyProblem {
    SIGN_IN_REQUIRED, NO_LINKED_ACCOUNT, ACCESS_DENIED, UNAUTHORIZED_TESTER,
    IDENTITY_CONFLICT, UNAVAILABLE, INVALID_RESPONSE, NOT_CONFIGURED
}

class JourneyException(val problem: JourneyProblem) : Exception()

class FlaskHayagApi(private val http: HttpClient, baseUrl: String) : HayagApi {
    private val baseUrl = baseUrl.trimEnd('/')
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun readAccount(token: String) {
        readAccess(HttpMethod.Get, "/api/auth/me", token)
    }

    suspend fun verifyTesterAccess(token: String) {
        if (baseUrl.isEmpty()) throw JourneyException(JourneyProblem.NOT_CONFIGURED)
        val response = http.request("$baseUrl/api/auth/tester-access") {
            method = HttpMethod.Get
            bearerAuth(token)
        }
        when (response.status.value) {
            200 -> {
                val envelope = json.decodeFromString<Envelope<TesterAccessData>>(response.bodyAsText())
                if (envelope.feedback.opCode != "OK" || envelope.data?.authorized != true) {
                    throw JourneyException(JourneyProblem.UNAUTHORIZED_TESTER)
                }
            }
            401 -> throw JourneyException(JourneyProblem.SIGN_IN_REQUIRED)
            403 -> throw JourneyException(JourneyProblem.UNAUTHORIZED_TESTER)
            404, 429, in 500..599 -> throw JourneyException(JourneyProblem.UNAVAILABLE)
            else -> throw JourneyException(JourneyProblem.INVALID_RESPONSE)
        }
    }

    override suspend fun resolveAccount(token: String) {
        readAccess(HttpMethod.Post, "/api/auth/session", token)
    }

    override suspend fun organizations(token: String, page: Int, pageSize: Int): OrganizationPage =
        request(HttpMethod.Get, "/api/organizations", token, page, pageSize)

    override suspend fun dashboard(token: String, uuid: String): Dashboard {
        val data = request<Dashboard>(HttpMethod.Get, "/api/organizations/$uuid/dashboard", token)
        if (data.organizationUuid != uuid || data.role !in setOf("member", "officer") ||
            data.recent.size > 3 || data.recent.any { it.amountCentavos <= 0 } || data.categories.any {
                it.name.isBlank() || it.allocatedCentavos < 0 || it.spentCentavos < 0
            }) throw JourneyException(JourneyProblem.INVALID_RESPONSE)
        return data
    }

    private suspend fun readAccess(method: HttpMethod, path: String, token: String) {
        val response: AccessResponse = request(method, path, token)
        if (response.access.state !in setOf("available", "pending_membership")) {
            throw JourneyException(JourneyProblem.INVALID_RESPONSE)
        }
    }

    private suspend inline fun <reified T> request(
        method: HttpMethod,
        path: String,
        token: String,
        page: Int? = null,
        pageSize: Int? = null,
    ): T {
        if (baseUrl.isEmpty()) throw JourneyException(JourneyProblem.NOT_CONFIGURED)
        val response = http.request(baseUrl + path) {
            this.method = method
            bearerAuth(token)
            if (path == "/api/organizations") parameter("include_role", true)
            parameter("page", page)
            parameter("page_size", pageSize)
        }
        when (response.status.value) {
            200 -> Unit
            401 -> throw JourneyException(JourneyProblem.SIGN_IN_REQUIRED)
            403 -> throw JourneyException(JourneyProblem.ACCESS_DENIED)
            404 -> {
                val feedback = json.decodeFromString<FeedbackEnvelope>(response.bodyAsText()).feedback
                val problem = if (path == "/api/auth/me" && feedback.opCode == "NOT_FOUND")
                    JourneyProblem.NO_LINKED_ACCOUNT else JourneyProblem.INVALID_RESPONSE
                throw JourneyException(problem)
            }
            409 -> throw JourneyException(JourneyProblem.IDENTITY_CONFLICT)
            429, in 500..599 -> throw JourneyException(JourneyProblem.UNAVAILABLE)
            else -> throw JourneyException(JourneyProblem.INVALID_RESPONSE)
        }
        val envelope = json.decodeFromString<Envelope<T>>(response.bodyAsText())
        if (envelope.feedback.opCode != "OK" || envelope.data == null) {
            throw JourneyException(JourneyProblem.INVALID_RESPONSE)
        }
        return envelope.data
    }

    @Serializable
    private data class FeedbackEnvelope(val feedback: Feedback)

    @Serializable
    private data class Envelope<T>(val data: T?, val feedback: Feedback)

    @Serializable
    private data class Feedback(val opCode: String)

    @Serializable
    private data class AccessResponse(val access: Access)

    @Serializable
    private data class Access(val state: String)

    @Serializable
    private data class TesterAccessData(val authorized: Boolean = false)
}
