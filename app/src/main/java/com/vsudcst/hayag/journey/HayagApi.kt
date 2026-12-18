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
data class Organization(val uuid: String, val name: String)

@Serializable
data class OrganizationPage(val organizations: List<Organization>, val pagination: Pagination)

@Serializable
data class Pagination(val page: Int, val pageSize: Int, val count: Int)

interface HayagApi {
    suspend fun readAccount(token: String)
    suspend fun resolveAccount(token: String)
    suspend fun organizations(token: String, page: Int, pageSize: Int): OrganizationPage
}

enum class JourneyProblem {
    SIGN_IN_REQUIRED, NO_LINKED_ACCOUNT, ACCESS_DENIED, IDENTITY_CONFLICT, UNAVAILABLE, INVALID_RESPONSE,
    NOT_CONFIGURED
}

class JourneyException(val problem: JourneyProblem) : Exception()

class FlaskHayagApi(private val http: HttpClient, baseUrl: String) : HayagApi {
    private val baseUrl = baseUrl.trimEnd('/')
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun readAccount(token: String) {
        readAccess(HttpMethod.Get, "/api/auth/me", token)
    }

    override suspend fun resolveAccount(token: String) {
        readAccess(HttpMethod.Post, "/api/auth/session", token)
    }

    override suspend fun organizations(token: String, page: Int, pageSize: Int): OrganizationPage =
        request(HttpMethod.Get, "/api/organizations", token, page, pageSize)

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
}
