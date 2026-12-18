package com.vsudcst.hayag

import com.vsudcst.hayag.demo.DemoHayagRepository
import com.vsudcst.hayag.journey.FlaskHayagApi
import com.vsudcst.hayag.journey.JourneyException
import com.vsudcst.hayag.journey.JourneyProblem
import com.vsudcst.hayag.ui.parsePesosToCentavos
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoRepositoryTest {
    private fun tempDir(): File = Files.createTempDirectory("hayag-demo-test").toFile()

    @Test
    fun initialBalancesAndRolesMatchCollegeSampleOrganizations() {
        val dir = tempDir()
        try {
            val repo = DemoHayagRepository(dir)
            val council = requireNotNull(repo.workspaceFor(DemoHayagRepository.COUNCIL_UUID))
            val arts = requireNotNull(repo.workspaceFor(DemoHayagRepository.ARTS_UUID))

            assertEquals("officer", council.dashboard.role)
            assertEquals(17_400_00L, council.dashboard.fundBalanceCentavos)
            assertEquals(35_000_00L, council.dashboard.totalBudgetCentavos)
            assertEquals(2, council.pendingReview.size)

            assertEquals("member", arts.dashboard.role)
            assertEquals(8_450_00L, arts.dashboard.fundBalanceCentavos)
            assertEquals(0, arts.pendingReview.size)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun verifyingPendingIntramuralsExpenseUpdatesBalanceBudgetHistoryAndPersists() = runBlocking {
        val dir = tempDir()
        try {
            val repo = DemoHayagRepository(dir)
            val result = repo.verifyTransaction(DemoHayagRepository.COUNCIL_UUID, "tx-sc-101")
            assertTrue(result.ok)

            // Reload from disk to prove JSON persistence
            val reloaded = DemoHayagRepository(dir)
            val council = requireNotNull(reloaded.workspaceFor(DemoHayagRepository.COUNCIL_UUID))
            assertEquals(16_200_00L, council.dashboard.fundBalanceCentavos)
            val intrams = council.dashboard.categories.first { it.name == "Intramurals" }
            assertEquals(8_400_00L, intrams.spentCentavos)
            assertEquals("Verified", council.auditLog.first().action)
            assertEquals(1, council.pendingReview.size)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun twoOfficerRuleBlocksSelfVerificationAndExpenseRequiresReceipt() = runBlocking {
        val dir = tempDir()
        try {
            val repo = DemoHayagRepository(dir)
            val missingReceipt = repo.recordTransaction(
                orgUuid = DemoHayagRepository.COUNCIL_UUID,
                income = false,
                description = "Acquaintance Party Decorations",
                category = "Events & Assemblies",
                payee = "Campus Craft Shop",
                amountCentavos = 1_500_00L,
                receiptNumber = "",
                receiptIssuer = "",
            )
            assertFalse(missingReceipt.ok)

            val recorded = repo.recordTransaction(
                orgUuid = DemoHayagRepository.COUNCIL_UUID,
                income = false,
                description = "Acquaintance Party Decorations",
                category = "Events & Assemblies",
                payee = "Campus Craft Shop",
                amountCentavos = 1_500_00L,
                receiptNumber = "OR-5001",
                receiptIssuer = "Campus Craft Shop",
            )
            assertTrue(recorded.ok)

            val ws = requireNotNull(repo.workspaceFor(DemoHayagRepository.COUNCIL_UUID))
            val ownEntry = ws.transactions.first { it.description == "Acquaintance Party Decorations" }
            assertFalse(ownEntry.canReview)
            val selfVerify = repo.verifyTransaction(DemoHayagRepository.COUNCIL_UUID, ownEntry.id)
            assertFalse(selfVerify.ok)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun cancellingVerifiedTransactionReversesFundBalanceAndResetRestoresSeed() = runBlocking {
        val dir = tempDir()
        try {
            val repo = DemoHayagRepository(dir)
            val cancelled = repo.voidTransaction(DemoHayagRepository.COUNCIL_UUID, "tx-sc-103", "Duplicate entry")
            assertTrue(cancelled.ok)

            val afterCancel = requireNotNull(repo.workspaceFor(DemoHayagRepository.COUNCIL_UUID))
            assertEquals(19_550_00L, afterCancel.dashboard.fundBalanceCentavos)
            assertEquals("Cancelled", afterCancel.auditLog.first().action)

            val reset = repo.resetDemoData()
            assertTrue(reset.ok)
            val restored = requireNotNull(DemoHayagRepository(dir).workspaceFor(DemoHayagRepository.COUNCIL_UUID))
            assertEquals(17_400_00L, restored.dashboard.fundBalanceCentavos)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun markingFinePaidUpdatesCollectedOutstandingAndFundBalance() = runBlocking {
        val dir = tempDir()
        try {
            val repo = DemoHayagRepository(dir)
            val paid = repo.markFinePaid(DemoHayagRepository.COUNCIL_UUID, "fine-sc-1")
            assertTrue(paid.ok)

            val council = requireNotNull(repo.workspaceFor(DemoHayagRepository.COUNCIL_UUID))
            assertEquals(300_00L, council.dashboard.finesCollectedCentavos)
            assertEquals(200_00L, council.dashboard.finesOutstandingCentavos)
            assertEquals(17_550_00L, council.dashboard.fundBalanceCentavos)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun backendTesterAccessCheckAllows200AndBlocks403() = runBlocking {
        var nextStatus = HttpStatusCode.OK
        var nextBody = """{"data":{"authorized":true},"feedback":{"opCode":"OK","message":"ok"}}"""
        val engine = MockEngine { request ->
            assertEquals("/api/auth/tester-access", request.url.encodedPath)
            respond(nextBody, nextStatus, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        HttpClient(engine).use { client ->
            val api = FlaskHayagApi(client, "https://hayag.example.test")
            api.verifyTesterAccess("valid-token")

            nextStatus = HttpStatusCode.Forbidden
            nextBody = """{"data":null,"feedback":{"opCode":"FORBIDDEN","message":"Not authorized"}}"""
            val thrown = runCatching { api.verifyTesterAccess("unapproved-token") }.exceptionOrNull()
            assertTrue(thrown is JourneyException && thrown.problem == JourneyProblem.UNAUTHORIZED_TESTER)
        }
    }

    @Test
    fun pesoParserHandlesExactCentavosAndRejectsInvalidInput() {
        assertEquals(180_000L, parsePesosToCentavos("1800"))
        assertEquals(125_050L, parsePesosToCentavos("1,250.50"))
        assertEquals(9_999L, parsePesosToCentavos("₱99.99"))
        assertNull(parsePesosToCentavos("0"))
        assertNull(parsePesosToCentavos("-10"))
        assertNull(parsePesosToCentavos("10.123"))
        assertNull(parsePesosToCentavos("abc"))
    }
}
