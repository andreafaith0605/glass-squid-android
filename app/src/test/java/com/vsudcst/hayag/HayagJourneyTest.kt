package com.vsudcst.hayag

import com.vsudcst.hayag.journey.FlaskHayagApi
import com.vsudcst.hayag.journey.HayagJourney
import com.vsudcst.hayag.journey.HayagSession
import com.vsudcst.hayag.journey.JourneyException
import com.vsudcst.hayag.journey.JourneyProblem
import com.vsudcst.hayag.journey.JourneyState
import com.vsudcst.hayag.journey.Organization
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import com.vsudcst.hayag.ui.pesos
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HayagJourneyTest {
    @Test
    fun dashboardRejectsAnotherOrganizationAndRetriesWithExactCentavos() = runBlocking {
        fun payload(uuid: String) = """{"data":{"organizationUuid":"$uuid",
            "role":"member","recent":[],"totalBudgetCentavos":120000,"fundBalanceCentavos":-105,
            "verifiedIncomeCentavos":100,"verifiedExpensesCentavos":205,
            "remainingBudgetCentavos":119795,"pendingCentavos":20,
            "finesCollectedCentavos":40,"finesOutstandingCentavos":50,
            "categories":[{"name":"Travel","allocatedCentavos":120000,"spentCentavos":205}]},
            "feedback":{"opCode":"OK"}}"""
        Fixture(this, Reply(body = access), Reply(body = page(1, listOf(organization))),
            Reply(body = payload("wrong")), Reply(body = payload(organization.uuid)),
            Reply(HttpStatusCode.Forbidden),
        ).use { fixture ->
            val journey = fixture.journey
            journey.start()
            fixture.await<JourneyState.Organizations>()
            journey.select(organization)
            suspend fun loaded() = withTimeout(5000) {
                journey.state.filterIsInstance<JourneyState.Selected>().first {
                    it.dashboard != null || it.problem != null
                }
            }
            assertEquals(JourneyProblem.INVALID_RESPONSE, loaded().problem)
            journey.retry()
            val data = requireNotNull(loaded().dashboard)
            assertEquals("₱-1.05", pesos(data.fundBalanceCentavos))
            assertEquals("₱1,200.00", pesos(data.categories.single().allocatedCentavos))
            assertEquals("/api/organizations/${organization.uuid}/dashboard", fixture.paths().last())
            assertEquals("Bearer access-token", fixture.requests.last().headers[HttpHeaders.Authorization])
            journey.retry()
            val denied = loaded()
            assertEquals(JourneyProblem.ACCESS_DENIED, denied.problem)
            assertNull(denied.dashboard)
        }
    }

    @Test
    fun requiresExplicitResolutionAndThenReachesOrganizationSelection() = runBlocking {
        Fixture(this,
            Reply(HttpStatusCode.NotFound, """{"data":null,"feedback":{"opCode":"NOT_FOUND"}}"""),
            Reply(body = access),
            Reply(body = page(1, listOf(organization))),
        ).use { fixture ->
            fixture.journey.start()
            fixture.await<JourneyState.NeedsResolution>()
            assertEquals(listOf("/api/auth/me"), fixture.paths())

            fixture.journey.resolve()
            val choices = fixture.await<JourneyState.Organizations>()
            assertEquals(listOf(organization), choices.items)
            fixture.journey.select(organization)
            assertEquals(JourneyState.Selected(organization), fixture.journey.state.value)
            assertEquals(listOf("/api/auth/me", "/api/auth/session", "/api/organizations"), fixture.paths())
            assertEquals(listOf(HttpMethod.Get, HttpMethod.Post, HttpMethod.Get), fixture.requests.map { it.method })
            assertEquals("1", fixture.requests.last().url.parameters["page"])
            assertEquals("50", fixture.requests.last().url.parameters["page_size"])
            fixture.requests.forEach { request ->
                assertEquals("Bearer access-token", request.headers[HttpHeaders.Authorization])
                assertNull(request.headers["X-Glass-Squid-Api-Proxy-Key"])
            }
        }
    }

    @Test
    fun aRestoredAccountWithNoMembershipReachesEmptyStateWithoutPosting() = runBlocking {
        Fixture(this, Reply(body = access), Reply(body = page(1, emptyList()))).use { fixture ->
            fixture.journey.start()
            fixture.await<JourneyState.PendingMembership>()
            assertEquals(listOf(HttpMethod.Get, HttpMethod.Get), fixture.requests.map { it.method })
        }
    }

    @Test
    fun anExactMultipleFetchesAnEmptyFinalPage() = runBlocking {
        val full = (1..50).map { Organization("00000000-0000-0000-0000-%012d".format(it), "Organization $it") }
        Fixture(this, Reply(body = access), Reply(body = page(1, full)), Reply(body = page(2, emptyList()))).use { fixture ->
            fixture.journey.start()
            assertEquals(full, fixture.await<JourneyState.Organizations>().items)
            assertEquals(listOf("1", "2"), fixture.requests.drop(1).map { it.url.parameters["page"] })
        }
    }

    @Test
    fun pageFailureDiscardsPartialResultsAndRetryRestartsAtPageOne() = runBlocking {
        val full = (1..50).map { Organization("00000000-0000-0000-0000-%012d".format(it), "Organization $it") }
        Fixture(this, Reply(body = access), Reply(body = page(1, full)),
            Reply(HttpStatusCode.ServiceUnavailable), Reply(body = page(1, listOf(organization))),
        ).use { fixture ->
            fixture.journey.start()
            assertEquals(JourneyProblem.UNAVAILABLE, fixture.await<JourneyState.Failed>().problem)
            fixture.journey.retry()
            assertEquals(listOf(organization), fixture.await<JourneyState.Organizations>().items)
            assertEquals(listOf("1", "2", "1"), fixture.requests.drop(1).map { it.url.parameters["page"] })
        }
    }

    @Test
    fun invalidPageMetadataBlocksOrganizationAccess() = runBlocking {
        Fixture(this, Reply(body = access), Reply(body = page(2, emptyList()))).use { fixture ->
            fixture.journey.start()
            assertEquals(JourneyProblem.INVALID_RESPONSE, fixture.await<JourneyState.Failed>().problem)
        }
    }

    @Test
    fun duplicateOrganizationIdsBlockPartialResults() = runBlocking {
        Fixture(this, Reply(body = access), Reply(body = page(1, listOf(organization, organization)))).use { fixture ->
            fixture.journey.start()
            assertEquals(JourneyProblem.INVALID_RESPONSE, fixture.await<JourneyState.Failed>().problem)
        }
    }

    @Test
    fun oneRefreshReplaysOnlyTheRejectedRequest() = runBlocking {
        Fixture(this, Reply(HttpStatusCode.Unauthorized), Reply(body = access),
            Reply(body = page(1, emptyList())),
        ).use { fixture ->
            fixture.journey.start()
            fixture.await<JourneyState.PendingMembership>()
            assertEquals(1, fixture.session.refreshes)
            assertEquals(listOf("/api/auth/me", "/api/auth/me", "/api/organizations"), fixture.paths())
            assertEquals(listOf("Bearer access-token", "Bearer refreshed-token", "Bearer refreshed-token"),
                fixture.requests.map { it.headers[HttpHeaders.Authorization] })
        }
    }

    @Test
    fun aSecondUnauthorizedResponseClearsTheSessionWithoutAnotherRefresh() = runBlocking {
        Fixture(this, Reply(HttpStatusCode.Unauthorized), Reply(HttpStatusCode.Unauthorized)).use { fixture ->
            fixture.journey.start()
            fixture.await<JourneyState.SignInRequired>()
            assertEquals(1, fixture.session.refreshes)
            assertNull(fixture.session.token)
        }
    }

    @Test
    fun aTemporaryRefreshFailurePreservesTheSessionForManualRetry() = runBlocking {
        Fixture(this, Reply(HttpStatusCode.Unauthorized)).use { fixture ->
            fixture.session.refreshProblem = JourneyProblem.UNAVAILABLE
            fixture.journey.start()
            assertEquals(JourneyProblem.UNAVAILABLE, fixture.await<JourneyState.Failed>().problem)
            assertEquals("access-token", fixture.session.token)
            assertEquals(1, fixture.requests.size)
        }
    }

    @Test
    fun aDeniedAccountNeverLoadsOrganizations() = runBlocking {
        Fixture(this, Reply(HttpStatusCode.Forbidden)).use { fixture ->
            fixture.journey.start()
            assertEquals(JourneyProblem.ACCESS_DENIED, fixture.await<JourneyState.Failed>().problem)
            assertEquals(listOf("/api/auth/me"), fixture.paths())
        }
    }

    @Test
    fun signOutDiscardsTheSelectedOrganization() = runBlocking {
        Fixture(this, Reply(body = access), Reply(body = page(1, listOf(organization)))).use { fixture ->
            fixture.journey.start()
            fixture.await<JourneyState.Organizations>()
            fixture.journey.select(organization)
            fixture.journey.signOut()
            fixture.await<JourneyState.SignInRequired>()
            assertNull(fixture.session.token)
        }
    }

    @Test
    fun unavailableNetworkAllowsManualRetryRecovery() = runBlocking {
        Fixture(
            this,
            Reply(failure = IOException("No network")),
            Reply(body = access),
            Reply(body = page(1, listOf(organization))),
        ).use { fixture ->
            fixture.journey.start()
            assertEquals(JourneyProblem.UNAVAILABLE, fixture.await<JourneyState.Failed>().problem)
            fixture.journey.retry()
            assertEquals(listOf(organization), fixture.await<JourneyState.Organizations>().items)
        }
    }

    @Test
    fun slowResponseTimeoutAllowsManualRetryRecovery() = runBlocking {
        Fixture(
            this,
            Reply(failure = SocketTimeoutException("Read timed out")),
            Reply(body = access),
            Reply(body = page(1, listOf(organization))),
        ).use { fixture ->
            fixture.journey.start()
            assertEquals(JourneyProblem.UNAVAILABLE, fixture.await<JourneyState.Failed>().problem)
            fixture.journey.retry()
            assertEquals(listOf(organization), fixture.await<JourneyState.Organizations>().items)
        }
    }

    @Test
    fun malformedJson200And404BodiesFailClosedWithInvalidResponse() = runBlocking {
        Fixture(
            this,
            Reply(HttpStatusCode.OK, "<html>502 Bad Gateway</html>"),
            Reply(HttpStatusCode.NotFound, "<html>Proxy 404</html>"),
        ).use { fixture ->
            fixture.journey.start()
            assertEquals(JourneyProblem.INVALID_RESPONSE, fixture.await<JourneyState.Failed>().problem)
            fixture.journey.retry()
            assertEquals(JourneyProblem.INVALID_RESPONSE, fixture.await<JourneyState.Failed>().problem)
        }
    }

    @Test
    fun notFoundFeedbackWithUnexpectedDataStillTriggersResolution() = runBlocking {
        Fixture(
            this,
            Reply(HttpStatusCode.NotFound, """{"data":{"detail":"unlinked"},"feedback":{"opCode":"NOT_FOUND"}}"""),
        ).use { fixture ->
            fixture.journey.start()
            assertEquals(JourneyState.NeedsResolution, fixture.await<JourneyState.NeedsResolution>())
        }
    }

    @Test
    fun conflictOnResolutionStopsWithoutLoadingOrganizations() = runBlocking {
        Fixture(
            this,
            Reply(HttpStatusCode.NotFound, """{"data":null,"feedback":{"opCode":"NOT_FOUND"}}"""),
            Reply(HttpStatusCode.Conflict, """{"data":null,"feedback":{"opCode":"CONFLICT"}}"""),
        ).use { fixture ->
            fixture.journey.start()
            fixture.await<JourneyState.NeedsResolution>()
            fixture.journey.resolve()
            assertEquals(JourneyProblem.IDENTITY_CONFLICT, fixture.await<JourneyState.Failed>().problem)
            assertEquals(listOf("/api/auth/me", "/api/auth/session"), fixture.paths())
        }
    }

    @Test
    fun rateLimit429AllowsManualRetryRecovery() = runBlocking {
        Fixture(
            this,
            Reply(HttpStatusCode.TooManyRequests),
            Reply(body = access),
            Reply(body = page(1, listOf(organization))),
        ).use { fixture ->
            fixture.journey.start()
            assertEquals(JourneyProblem.UNAVAILABLE, fixture.await<JourneyState.Failed>().problem)
            fixture.journey.retry()
            assertEquals(listOf(organization), fixture.await<JourneyState.Organizations>().items)
        }
    }

    @Test
    fun blankBaseUrlReportsNotConfiguredWithoutNetworkCalls() = runBlocking {
        Fixture(this, baseUrl = "").use { fixture ->
            fixture.journey.start()
            assertEquals(JourneyProblem.NOT_CONFIGURED, fixture.await<JourneyState.Failed>().problem)
            assertEquals(emptyList<String>(), fixture.paths())
        }
    }

    @Test
    fun blankOrganizationNameOrNonCanonicalUuidIsRejected() = runBlocking {
        val blankName = Organization("12345678-0000-0000-0000-000000000001", "   ")
        val upperUuid = Organization("12345678-0000-0000-0000-00000000000A", "Upper UUID")
        Fixture(
            this,
            Reply(body = access),
            Reply(body = page(1, listOf(blankName))),
            Reply(body = page(1, listOf(upperUuid))),
        ).use { fixture ->
            fixture.journey.start()
            assertEquals(JourneyProblem.INVALID_RESPONSE, fixture.await<JourneyState.Failed>().problem)
            fixture.journey.retry()
            assertEquals(JourneyProblem.INVALID_RESPONSE, fixture.await<JourneyState.Failed>().problem)
        }
    }

    private class Fixture(
        scope: CoroutineScope,
        vararg replies: Reply,
        baseUrl: String = "https://hayag.example.test",
    ) : AutoCloseable {
        val requests = mutableListOf<HttpRequestData>()
        val session = FakeSession()
        private val engine = MockEngine { request ->
            requests.add(request)
            val reply = replies[requests.lastIndex]
            reply.failure?.let { throw it }
            respond(reply.body, reply.status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        private val client = HttpClient(engine)
        val journey = HayagJourney(scope, FlaskHayagApi(client, baseUrl), session)

        fun paths() = requests.map { it.url.encodedPath }

        suspend inline fun <reified T : JourneyState> await(): T =
            withTimeout(5_000) { journey.state.filterIsInstance<T>().first() }

        override fun close() {
            journey.reset()
            client.close()
        }
    }

    private class FakeSession : HayagSession {
        var token: String? = "access-token"
        var refreshes = 0
        var refreshProblem: JourneyProblem? = null

        override fun accessToken() = token
        override suspend fun refresh() {
            refreshes++
            refreshProblem?.let { throw JourneyException(it) }
            token = "refreshed-token"
        }
        override suspend fun clear() { token = null }
        override suspend fun signOut() = clear()
    }

    private data class Reply(
        val status: HttpStatusCode = HttpStatusCode.OK,
        val body: String = "",
        val failure: Exception? = null,
    )

    private companion object {
        val organization = Organization("12345678-0000-0000-0000-000000000001", "Hayag Test Organization")
        const val access = """{"data":{"access":{"state":"available"}},"feedback":{"opCode":"OK"}}"""

        fun page(page: Int, organizations: List<Organization>): String {
            val rows = organizations.joinToString(",") { """{"uuid":"${it.uuid}","name":"${it.name}"}""" }
            return """{"data":{"organizations":[$rows],"pagination":{"page":$page,"pageSize":50,"count":${organizations.size}}},"feedback":{"opCode":"OK"}}"""
        }
    }
}
