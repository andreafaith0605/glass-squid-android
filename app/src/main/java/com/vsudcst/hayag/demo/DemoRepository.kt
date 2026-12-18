package com.vsudcst.hayag.demo

import com.vsudcst.hayag.journey.CategoryBudget
import com.vsudcst.hayag.journey.Dashboard
import com.vsudcst.hayag.journey.HayagApi
import com.vsudcst.hayag.journey.JourneyException
import com.vsudcst.hayag.journey.JourneyProblem
import com.vsudcst.hayag.journey.Organization
import com.vsudcst.hayag.journey.OrganizationPage
import com.vsudcst.hayag.journey.Pagination
import com.vsudcst.hayag.journey.RecentTransaction
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class DemoOrganization(
    val uuid: String,
    val name: String,
    val role: String,
    val description: String,
)

@Serializable
data class DemoCategory(
    val id: String,
    val orgUuid: String,
    val name: String,
    val allocatedCentavos: Long,
)

@Serializable
data class DemoTransaction(
    val id: String,
    val orgUuid: String,
    val description: String,
    val category: String,
    val payee: String,
    val income: Boolean,
    val amountCentavos: Long,
    val status: String, // "pending", "verified", "rejected", "voided"
    val date: String, // YYYY-MM-DD
    val recordedBy: String,
    val reviewedBy: String? = null,
    val receiptNumber: String? = null,
    val receiptIssuer: String? = null,
    val statusNote: String? = null,
    val recordedByCurrentUser: Boolean = false,
) {
    val canReview: Boolean
        get() = status == "pending" && !recordedByCurrentUser
}

@Serializable
data class DemoFine(
    val id: String,
    val orgUuid: String,
    val memberName: String,
    val isCurrentUser: Boolean = false,
    val reason: String,
    val date: String,
    val amountCentavos: Long,
    val status: String, // "unpaid", "paid"
    val paidDate: String? = null,
)

@Serializable
data class DemoAuditEntry(
    val id: String,
    val orgUuid: String,
    val timestamp: String,
    val actor: String,
    val action: String,
    val detail: String,
)

@Serializable
data class DemoSnapshot(
    val schemaVersion: Int = DemoHayagRepository.CURRENT_SCHEMA_VERSION,
    val organizations: List<DemoOrganization>,
    val categories: List<DemoCategory>,
    val transactions: List<DemoTransaction>,
    val fines: List<DemoFine>,
    val auditLog: List<DemoAuditEntry>,
)

data class OrganizationSummary(
    val organization: Organization,
    val description: String,
    val fundBalanceCentavos: Long,
    val pendingReviewCount: Int,
)

data class OrgWorkspace(
    val organization: Organization,
    val dashboard: Dashboard,
    val transactions: List<DemoTransaction>,
    val pendingReview: List<DemoTransaction>,
    val fines: List<DemoFine>,
    val auditLog: List<DemoAuditEntry>,
    val categoryNames: List<String>,
)

data class DemoActionResult(
    val ok: Boolean,
    val message: String,
)

class DemoHayagRepository(
    storageDir: File?,
    private val accessValidator: (suspend (String) -> Unit)? = null,
    private val currentUserNameProvider: () -> String = { "Demo Officer" },
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
    private val nowProvider: () -> LocalDateTime = { LocalDateTime.now() },
) : HayagApi {
    private val json = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val mutex = Mutex()
    private val storeFile: File? = storageDir?.let { File(it, FILE_NAME) }

    private val mutableSnapshot = MutableStateFlow(loadInitialSnapshot())
    val snapshot: StateFlow<DemoSnapshot> = mutableSnapshot.asStateFlow()

    override suspend fun readAccount(token: String) {
        accessValidator?.invoke(token)
    }

    override suspend fun resolveAccount(token: String) {
        accessValidator?.invoke(token)
    }

    override suspend fun organizations(token: String, page: Int, pageSize: Int): OrganizationPage {
        val all = mutableSnapshot.value.organizations.map {
            Organization(uuid = it.uuid, name = it.name, role = it.role)
        }
        val from = ((page - 1) * pageSize).coerceAtLeast(0)
        val slice = if (from >= all.size) emptyList() else all.subList(from, (from + pageSize).coerceAtMost(all.size))
        return OrganizationPage(
            organizations = slice,
            pagination = Pagination(page = page, pageSize = pageSize, count = slice.size),
        )
    }

    override suspend fun dashboard(token: String, uuid: String): Dashboard {
        val workspace = workspaceFor(uuid) ?: throw JourneyException(JourneyProblem.ACCESS_DENIED)
        return workspace.dashboard
    }

    fun organizationSummaries(state: DemoSnapshot = mutableSnapshot.value): List<OrganizationSummary> =
        state.organizations.mapNotNull { org ->
            val ws = computeWorkspace(state, org.uuid) ?: return@mapNotNull null
            OrganizationSummary(
                organization = ws.organization,
                description = org.description,
                fundBalanceCentavos = ws.dashboard.fundBalanceCentavos,
                pendingReviewCount = if (org.role == "officer") ws.pendingReview.size else 0,
            )
        }

    fun workspaceFor(orgUuid: String, state: DemoSnapshot = mutableSnapshot.value): OrgWorkspace? =
        computeWorkspace(state, orgUuid)

    suspend fun recordTransaction(
        orgUuid: String,
        income: Boolean,
        description: String,
        category: String,
        payee: String,
        amountCentavos: Long,
        receiptNumber: String,
        receiptIssuer: String,
        date: String = todayProvider().toString(),
    ): DemoActionResult = mutex.withLock {
        val current = mutableSnapshot.value
        val org = current.organizations.firstOrNull { it.uuid == orgUuid }
            ?: return DemoActionResult(false, "Organization not found.")
        if (org.role != "officer") {
            return DemoActionResult(false, "Only officers can add transactions.")
        }
        val cleanDesc = description.trim()
        val cleanCategory = category.trim()
        val cleanPayee = payee.trim()
        val cleanReceipt = receiptNumber.trim()
        val cleanIssuer = receiptIssuer.trim().ifEmpty { cleanPayee }

        if (cleanDesc.isEmpty()) return DemoActionResult(false, "Enter a description.")
        if (cleanCategory.isEmpty()) return DemoActionResult(false, "Choose a category.")
        if (cleanPayee.isEmpty()) return DemoActionResult(false, "Enter who it was paid to or received from.")
        if (amountCentavos <= 0L) return DemoActionResult(false, "Amount must be greater than ₱0.00.")
        if (!income && cleanReceipt.isEmpty()) {
            return DemoActionResult(false, "Expenses need a receipt number.")
        }

        val actor = currentUserNameProvider()
        val entry = DemoTransaction(
            id = UUID.randomUUID().toString(),
            orgUuid = orgUuid,
            description = cleanDesc,
            category = cleanCategory,
            payee = cleanPayee,
            income = income,
            amountCentavos = amountCentavos,
            status = "pending",
            date = date,
            recordedBy = actor,
            receiptNumber = cleanReceipt.ifEmpty { null },
            receiptIssuer = cleanIssuer.ifEmpty { null },
            recordedByCurrentUser = true,
        )
        val audit = DemoAuditEntry(
            id = UUID.randomUUID().toString(),
            orgUuid = orgUuid,
            timestamp = timestampNow(),
            actor = actor,
            action = "Added",
            detail = "${if (income) "Income" else "Expense"} \"$cleanDesc\" (${formatPesos(amountCentavos)}) saved for review.",
        )
        commit(
            current.copy(
                transactions = listOf(entry) + current.transactions,
                auditLog = listOf(audit) + current.auditLog,
            )
        )
        DemoActionResult(true, "Saved \"$cleanDesc\" as pending review.")
    }

    suspend fun verifyTransaction(orgUuid: String, transactionId: String): DemoActionResult = mutex.withLock {
        val current = mutableSnapshot.value
        val org = current.organizations.firstOrNull { it.uuid == orgUuid }
            ?: return DemoActionResult(false, "Organization not found.")
        if (org.role != "officer") return DemoActionResult(false, "Only officers can verify transactions.")

        val target = current.transactions.firstOrNull { it.id == transactionId && it.orgUuid == orgUuid }
            ?: return DemoActionResult(false, "Transaction not found.")
        if (target.status != "pending") return DemoActionResult(false, "Only pending transactions can be verified.")
        if (target.recordedByCurrentUser) {
            return DemoActionResult(false, "Another officer must verify transactions you added.")
        }

        val actor = currentUserNameProvider()
        val updated = current.transactions.map {
            if (it.id == transactionId) it.copy(status = "verified", reviewedBy = actor, statusNote = null) else it
        }
        val audit = DemoAuditEntry(
            id = UUID.randomUUID().toString(),
            orgUuid = orgUuid,
            timestamp = timestampNow(),
            actor = actor,
            action = "Verified",
            detail = "\"${target.description}\" (${formatPesos(target.amountCentavos)}) verified and added to fund balance.",
        )
        val next = current.copy(transactions = updated, auditLog = listOf(audit) + current.auditLog)
        commit(next)
        val balance = computeWorkspace(next, orgUuid)?.dashboard?.fundBalanceCentavos
        val suffix = balance?.let { " New balance: ${formatPesos(it)}." }.orEmpty()
        DemoActionResult(true, "Verified \"${target.description}\".$suffix")
    }

    suspend fun rejectTransaction(orgUuid: String, transactionId: String, reason: String): DemoActionResult =
        mutex.withLock {
            val current = mutableSnapshot.value
            val org = current.organizations.firstOrNull { it.uuid == orgUuid }
                ?: return DemoActionResult(false, "Organization not found.")
            if (org.role != "officer") return DemoActionResult(false, "Only officers can reject transactions.")

            val target = current.transactions.firstOrNull { it.id == transactionId && it.orgUuid == orgUuid }
                ?: return DemoActionResult(false, "Transaction not found.")
            if (target.status != "pending") return DemoActionResult(false, "Only pending transactions can be rejected.")
            if (target.recordedByCurrentUser) {
                return DemoActionResult(false, "Another officer must review transactions you added.")
            }
            val cleanReason = reason.trim()
            if (cleanReason.isEmpty()) return DemoActionResult(false, "Enter a reason for rejecting.")

            val actor = currentUserNameProvider()
            val updated = current.transactions.map {
                if (it.id == transactionId) it.copy(status = "rejected", reviewedBy = actor, statusNote = cleanReason)
                else it
            }
            val audit = DemoAuditEntry(
                id = UUID.randomUUID().toString(),
                orgUuid = orgUuid,
                timestamp = timestampNow(),
                actor = actor,
                action = "Rejected",
                detail = "\"${target.description}\" rejected: $cleanReason",
            )
            commit(current.copy(transactions = updated, auditLog = listOf(audit) + current.auditLog))
            DemoActionResult(true, "Rejected \"${target.description}\".")
        }

    suspend fun voidTransaction(orgUuid: String, transactionId: String, reason: String): DemoActionResult =
        mutex.withLock {
            val current = mutableSnapshot.value
            val org = current.organizations.firstOrNull { it.uuid == orgUuid }
                ?: return DemoActionResult(false, "Organization not found.")
            if (org.role != "officer") return DemoActionResult(false, "Only officers can cancel transactions.")

            val target = current.transactions.firstOrNull { it.id == transactionId && it.orgUuid == orgUuid }
                ?: return DemoActionResult(false, "Transaction not found.")
            if (target.status != "verified") return DemoActionResult(false, "Only verified transactions can be cancelled.")
            val cleanReason = reason.trim()
            if (cleanReason.isEmpty()) return DemoActionResult(false, "Enter a reason for cancelling.")

            val actor = currentUserNameProvider()
            val updated = current.transactions.map {
                if (it.id == transactionId) it.copy(status = "voided", reviewedBy = actor, statusNote = cleanReason)
                else it
            }
            val audit = DemoAuditEntry(
                id = UUID.randomUUID().toString(),
                orgUuid = orgUuid,
                timestamp = timestampNow(),
                actor = actor,
                action = "Cancelled",
                detail = "\"${target.description}\" (${formatPesos(target.amountCentavos)}) cancelled: $cleanReason",
            )
            val next = current.copy(transactions = updated, auditLog = listOf(audit) + current.auditLog)
            commit(next)
            val balance = computeWorkspace(next, orgUuid)?.dashboard?.fundBalanceCentavos
            val suffix = balance?.let { " New balance: ${formatPesos(it)}." }.orEmpty()
            DemoActionResult(true, "Cancelled \"${target.description}\".$suffix")
        }

    suspend fun recordFine(
        orgUuid: String,
        memberName: String,
        reason: String,
        amountCentavos: Long,
    ): DemoActionResult = mutex.withLock {
        val current = mutableSnapshot.value
        val org = current.organizations.firstOrNull { it.uuid == orgUuid }
            ?: return DemoActionResult(false, "Organization not found.")
        if (org.role != "officer") return DemoActionResult(false, "Only officers can add fines.")

        val cleanMember = memberName.trim()
        val cleanReason = reason.trim()
        if (cleanMember.isEmpty()) return DemoActionResult(false, "Enter the member's name.")
        if (cleanReason.isEmpty()) return DemoActionResult(false, "Enter the reason for the fine.")
        if (amountCentavos <= 0L) return DemoActionResult(false, "Amount must be greater than ₱0.00.")

        val actor = currentUserNameProvider()
        val fine = DemoFine(
            id = UUID.randomUUID().toString(),
            orgUuid = orgUuid,
            memberName = cleanMember,
            reason = cleanReason,
            date = todayProvider().toString(),
            amountCentavos = amountCentavos,
            status = "unpaid",
        )
        val audit = DemoAuditEntry(
            id = UUID.randomUUID().toString(),
            orgUuid = orgUuid,
            timestamp = timestampNow(),
            actor = actor,
            action = "Fine added",
            detail = "${formatPesos(amountCentavos)} fine added for $cleanMember ($cleanReason).",
        )
        commit(
            current.copy(
                fines = listOf(fine) + current.fines,
                auditLog = listOf(audit) + current.auditLog,
            )
        )
        DemoActionResult(true, "Added ${formatPesos(amountCentavos)} fine for $cleanMember.")
    }

    suspend fun markFinePaid(orgUuid: String, fineId: String): DemoActionResult = mutex.withLock {
        val current = mutableSnapshot.value
        val org = current.organizations.firstOrNull { it.uuid == orgUuid }
            ?: return DemoActionResult(false, "Organization not found.")
        if (org.role != "officer") return DemoActionResult(false, "Only officers can mark fines as paid.")

        val target = current.fines.firstOrNull { it.id == fineId && it.orgUuid == orgUuid }
            ?: return DemoActionResult(false, "Fine record not found.")
        if (target.status == "paid") return DemoActionResult(false, "This fine is already paid.")

        val actor = currentUserNameProvider()
        val today = todayProvider().toString()
        val updatedFines = current.fines.map {
            if (it.id == fineId) it.copy(status = "paid", paidDate = today) else it
        }
        val paymentTx = DemoTransaction(
            id = UUID.randomUUID().toString(),
            orgUuid = orgUuid,
            description = "Fine Payment · ${target.memberName}",
            category = "Fines",
            payee = target.memberName,
            income = true,
            amountCentavos = target.amountCentavos,
            status = "verified",
            date = today,
            recordedBy = actor,
            reviewedBy = actor,
            receiptNumber = "FN-${(1000..9999).random()}",
            receiptIssuer = org.name,
            recordedByCurrentUser = true,
        )
        val audit = DemoAuditEntry(
            id = UUID.randomUUID().toString(),
            orgUuid = orgUuid,
            timestamp = timestampNow(),
            actor = actor,
            action = "Fine paid",
            detail = "Marked ${target.memberName}'s ${formatPesos(target.amountCentavos)} fine as paid.",
        )
        val next = current.copy(
            fines = updatedFines,
            transactions = listOf(paymentTx) + current.transactions,
            auditLog = listOf(audit) + current.auditLog,
        )
        commit(next)
        DemoActionResult(true, "Marked ${target.memberName}'s ${formatPesos(target.amountCentavos)} fine as paid.")
    }

    suspend fun resetDemoData(): DemoActionResult = mutex.withLock {
        val fresh = seedSnapshot()
        commit(fresh)
        DemoActionResult(true, "Sample data reset.")
    }

    private fun computeWorkspace(state: DemoSnapshot, orgUuid: String): OrgWorkspace? {
        val org = state.organizations.firstOrNull { it.uuid == orgUuid } ?: return null
        val txs = state.transactions.filter { it.orgUuid == orgUuid }
            .sortedWith(compareByDescending<DemoTransaction> { it.date }.thenBy { it.id })
        val orgCategories = state.categories.filter { it.orgUuid == orgUuid }
        val orgFines = state.fines.filter { it.orgUuid == orgUuid }
            .sortedWith(compareBy<DemoFine> { it.status == "paid" }.thenByDescending { it.date })
        val orgAudit = state.auditLog.filter { it.orgUuid == orgUuid }

        val verifiedIncome = txs.filter { it.status == "verified" && it.income }.sumOf { it.amountCentavos }
        val verifiedExpenses = txs.filter { it.status == "verified" && !it.income }.sumOf { it.amountCentavos }
        val fundBalance = verifiedIncome - verifiedExpenses
        val pendingTotal = txs.filter { it.status == "pending" }.sumOf { it.amountCentavos }

        val categoryBudgets = orgCategories.map { cat ->
            val spent = txs
                .filter { it.status == "verified" && !it.income && it.category.equals(cat.name, ignoreCase = true) }
                .sumOf { it.amountCentavos }
            CategoryBudget(
                name = cat.name,
                allocatedCentavos = cat.allocatedCentavos,
                spentCentavos = spent,
            )
        }
        val totalBudget = categoryBudgets.sumOf { it.allocatedCentavos }
        val remainingBudget = totalBudget - verifiedExpenses
        val finesCollected = orgFines.filter { it.status == "paid" }.sumOf { it.amountCentavos }
        val finesOutstanding = orgFines.filter { it.status == "unpaid" }.sumOf { it.amountCentavos }

        val reviewQueue = if (org.role == "officer") txs.filter { it.canReview } else emptyList()
        val recent = txs.take(5).map { it.toRecent() }

        val dashboard = Dashboard(
            organizationUuid = org.uuid,
            totalBudgetCentavos = totalBudget,
            fundBalanceCentavos = fundBalance,
            verifiedIncomeCentavos = verifiedIncome,
            verifiedExpensesCentavos = verifiedExpenses,
            remainingBudgetCentavos = remainingBudget,
            pendingCentavos = pendingTotal,
            finesCollectedCentavos = finesCollected,
            finesOutstandingCentavos = finesOutstanding,
            categories = categoryBudgets,
            role = org.role,
            recent = recent,
            displayName = currentUserNameProvider(),
            reviewQueue = reviewQueue.map { it.toRecent() },
        )

        return OrgWorkspace(
            organization = Organization(uuid = org.uuid, name = org.name, role = org.role),
            dashboard = dashboard,
            transactions = txs,
            pendingReview = reviewQueue,
            fines = orgFines,
            auditLog = orgAudit,
            categoryNames = orgCategories.map { it.name },
        )
    }

    private fun DemoTransaction.toRecent() = RecentTransaction(
        description = description,
        category = category,
        income = income,
        amountCentavos = amountCentavos,
        status = status,
        date = date,
    )

    private fun loadInitialSnapshot(): DemoSnapshot {
        val file = storeFile ?: return seedSnapshot()
        if (!file.exists()) {
            val seed = seedSnapshot()
            persistQuietly(seed)
            return seed
        }
        return runCatching {
            val loaded = json.decodeFromString<DemoSnapshot>(file.readText())
            if (loaded.organizations.isEmpty() || loaded.schemaVersion < CURRENT_SCHEMA_VERSION) {
                val upgraded = seedSnapshot()
                persistQuietly(upgraded)
                upgraded
            } else {
                loaded
            }
        }.getOrElse {
            val seed = seedSnapshot()
            persistQuietly(seed)
            seed
        }
    }

    private fun commit(next: DemoSnapshot) {
        mutableSnapshot.value = next
        persistQuietly(next)
    }

    private fun persistQuietly(data: DemoSnapshot) {
        val file = storeFile ?: return
        runCatching {
            file.parentFile?.mkdirs()
            val temp = File(file.parentFile, "$FILE_NAME.tmp")
            temp.writeText(json.encodeToString(data))
            if (file.exists()) file.delete()
            if (!temp.renameTo(file)) {
                file.writeText(temp.readText())
                temp.delete()
            }
        }
    }

    private fun timestampNow(): String = nowProvider().format(AUDIT_TIME_FORMAT)

    private fun formatPesos(centavos: Long): String =
        String.format(Locale.US, "₱%,.2f", java.math.BigDecimal.valueOf(centavos, 2))

    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
        const val COUNCIL_UUID = "11111111-1111-4111-8111-111111111111"
        const val ARTS_UUID = "22222222-2222-4222-8222-222222222222"
        private const val FILE_NAME = "hayag_demo_v1.json"
        private val AUDIT_TIME_FORMAT = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.ENGLISH)

        fun seedSnapshot(): DemoSnapshot = DemoSnapshot(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            organizations = listOf(
                DemoOrganization(
                    uuid = COUNCIL_UUID,
                    name = "Student Council",
                    role = "officer",
                    description = "Add transactions, verify expenses, and manage fines.",
                ),
                DemoOrganization(
                    uuid = ARTS_UUID,
                    name = "Arts Society",
                    role = "member",
                    description = "View organization funds, receipts, budgets, and your fines.",
                ),
            ),
            categories = listOf(
                DemoCategory("cat-sc-intrams", COUNCIL_UUID, "Intramurals", 15_000_00),
                DemoCategory("cat-sc-events", COUNCIL_UUID, "Events & Assemblies", 12_000_00),
                DemoCategory("cat-sc-printing", COUNCIL_UUID, "Merchandise & Printing", 8_000_00),
                DemoCategory("cat-arts-events", ARTS_UUID, "Events & Exhibits", 8_000_00),
                DemoCategory("cat-arts-printing", ARTS_UUID, "Printing & Supplies", 5_000_00),
            ),
            transactions = listOf(
                // Student Council — Pending entries recorded by other officers
                DemoTransaction(
                    id = "tx-sc-101",
                    orgUuid = COUNCIL_UUID,
                    description = "Intramurals Water & Ice",
                    category = "Intramurals",
                    payee = "Campus Refilling Station",
                    income = false,
                    amountCentavos = 1_200_00,
                    status = "pending",
                    date = "2026-12-16",
                    recordedBy = "Mara Cruz",
                    receiptNumber = "OR-4821",
                    receiptIssuer = "Campus Refilling Station",
                    recordedByCurrentUser = false,
                ),
                DemoTransaction(
                    id = "tx-sc-102",
                    orgUuid = COUNCIL_UUID,
                    description = "General Assembly Printing Expenses",
                    category = "Merchandise & Printing",
                    payee = "Baybay Print Shop",
                    income = false,
                    amountCentavos = 650_00,
                    status = "pending",
                    date = "2026-12-15",
                    recordedBy = "Paolo Reyes",
                    receiptNumber = "OR-4819",
                    receiptIssuer = "Baybay Print Shop",
                    recordedByCurrentUser = false,
                ),
                // Student Council — Verified entries: ₱40,650 income - ₱23,250 expenses = ₱17,400 balance
                DemoTransaction(
                    id = "tx-sc-103",
                    orgUuid = COUNCIL_UUID,
                    description = "General Assembly Snacks & Flyers",
                    category = "Events & Assemblies",
                    payee = "Campus Canteen",
                    income = false,
                    amountCentavos = 2_150_00,
                    status = "verified",
                    date = "2026-12-12",
                    recordedBy = "Mara Cruz",
                    reviewedBy = "Bea Santos",
                    receiptNumber = "OR-4792",
                    receiptIssuer = "Campus Canteen",
                ),
                DemoTransaction(
                    id = "tx-sc-104",
                    orgUuid = COUNCIL_UUID,
                    description = "Organization Shirts Printing",
                    category = "Merchandise & Printing",
                    payee = "Leyte Apparel Print",
                    income = false,
                    amountCentavos = 5_400_00,
                    status = "verified",
                    date = "2026-12-10",
                    recordedBy = "Paolo Reyes",
                    reviewedBy = "Bea Santos",
                    receiptNumber = "OR-4765",
                    receiptIssuer = "Leyte Apparel Print",
                ),
                DemoTransaction(
                    id = "tx-sc-105",
                    orgUuid = COUNCIL_UUID,
                    description = "Organization Shirts Collection",
                    category = "Merchandise",
                    payee = "Student Orders (50 pcs)",
                    income = true,
                    amountCentavos = 12_500_00,
                    status = "verified",
                    date = "2026-12-08",
                    recordedBy = "Bea Santos",
                    reviewedBy = "Mara Cruz",
                    receiptNumber = "CR-1018",
                    receiptIssuer = "Student Council",
                ),
                DemoTransaction(
                    id = "tx-sc-106",
                    orgUuid = COUNCIL_UUID,
                    description = "Fine Payment · Carla Mendoza",
                    category = "Fines",
                    payee = "Carla Mendoza",
                    income = true,
                    amountCentavos = 150_00,
                    status = "verified",
                    date = "2026-12-05",
                    recordedBy = "Mara Cruz",
                    reviewedBy = "Bea Santos",
                    receiptNumber = "FN-2041",
                    receiptIssuer = "Student Council",
                ),
                DemoTransaction(
                    id = "tx-sc-107",
                    orgUuid = COUNCIL_UUID,
                    description = "Intramurals Team Jerseys",
                    category = "Intramurals",
                    payee = "Visayas Sportswear",
                    income = false,
                    amountCentavos = 7_200_00,
                    status = "verified",
                    date = "2026-12-02",
                    recordedBy = "Paolo Reyes",
                    reviewedBy = "Mara Cruz",
                    receiptNumber = "OR-4712",
                    receiptIssuer = "Visayas Sportswear",
                ),
                DemoTransaction(
                    id = "tx-sc-108",
                    orgUuid = COUNCIL_UUID,
                    description = "Acquaintance Party Venue & Sound",
                    category = "Events & Assemblies",
                    payee = "Student Center & Audio Rental",
                    income = false,
                    amountCentavos = 8_500_00,
                    status = "verified",
                    date = "2026-11-28",
                    recordedBy = "Bea Santos",
                    reviewedBy = "Paolo Reyes",
                    receiptNumber = "OR-4680",
                    receiptIssuer = "Student Center & Audio Rental",
                ),
                DemoTransaction(
                    id = "tx-sc-109",
                    orgUuid = COUNCIL_UUID,
                    description = "Membership Fees (1st Semester)",
                    category = "Membership Fees",
                    payee = "Enrolled Members (140)",
                    income = true,
                    amountCentavos = 28_000_00,
                    status = "verified",
                    date = "2026-11-20",
                    recordedBy = "Mara Cruz",
                    reviewedBy = "Bea Santos",
                    receiptNumber = "CR-1001",
                    receiptIssuer = "Student Council",
                ),
                // Arts Society (Member role) — ₱12,700 income - ₱4,250 expenses = ₱8,450 balance
                DemoTransaction(
                    id = "tx-arts-201",
                    orgUuid = ARTS_UUID,
                    description = "Organization Shirts Printing",
                    category = "Printing & Supplies",
                    payee = "Leyte Apparel Print",
                    income = false,
                    amountCentavos = 2_800_00,
                    status = "verified",
                    date = "2026-12-11",
                    recordedBy = "Lia Navarro",
                    reviewedBy = "Kenji Tan",
                    receiptNumber = "OR-3108",
                    receiptIssuer = "Leyte Apparel Print",
                ),
                DemoTransaction(
                    id = "tx-arts-202",
                    orgUuid = ARTS_UUID,
                    description = "Acquaintance Party Booth Props",
                    category = "Events & Exhibits",
                    payee = "Campus Bookstore",
                    income = false,
                    amountCentavos = 1_450_00,
                    status = "verified",
                    date = "2026-12-07",
                    recordedBy = "Kenji Tan",
                    reviewedBy = "Lia Navarro",
                    receiptNumber = "OR-3091",
                    receiptIssuer = "Campus Bookstore",
                ),
                DemoTransaction(
                    id = "tx-arts-203",
                    orgUuid = ARTS_UUID,
                    description = "Exhibit Ticket Sales",
                    category = "Events & Exhibits",
                    payee = "Student Visitors",
                    income = true,
                    amountCentavos = 3_200_00,
                    status = "verified",
                    date = "2026-12-05",
                    recordedBy = "Kenji Tan",
                    reviewedBy = "Lia Navarro",
                    receiptNumber = "CR-508",
                    receiptIssuer = "Arts Society",
                ),
                DemoTransaction(
                    id = "tx-arts-204",
                    orgUuid = ARTS_UUID,
                    description = "Membership Fees (1st Semester)",
                    category = "Membership Fees",
                    payee = "Active Members (95)",
                    income = true,
                    amountCentavos = 9_500_00,
                    status = "verified",
                    date = "2026-11-22",
                    recordedBy = "Lia Navarro",
                    reviewedBy = "Kenji Tan",
                    receiptNumber = "CR-501",
                    receiptIssuer = "Arts Society",
                ),
            ),
            fines = listOf(
                DemoFine(
                    id = "fine-sc-1",
                    orgUuid = COUNCIL_UUID,
                    memberName = "Miguel Torres",
                    reason = "General Assembly absence",
                    date = "2026-12-12",
                    amountCentavos = 150_00,
                    status = "unpaid",
                ),
                DemoFine(
                    id = "fine-sc-2",
                    orgUuid = COUNCIL_UUID,
                    memberName = "Rina Alvarez",
                    reason = "Intramurals parade absence",
                    date = "2026-12-09",
                    amountCentavos = 100_00,
                    status = "unpaid",
                ),
                DemoFine(
                    id = "fine-sc-3",
                    orgUuid = COUNCIL_UUID,
                    memberName = "Jomar Villanueva",
                    reason = "Acquaintance Party cleanup absence",
                    date = "2026-12-06",
                    amountCentavos = 100_00,
                    status = "unpaid",
                ),
                DemoFine(
                    id = "fine-sc-4",
                    orgUuid = COUNCIL_UUID,
                    memberName = "Carla Mendoza",
                    reason = "General Assembly absence",
                    date = "2026-12-03",
                    amountCentavos = 150_00,
                    status = "paid",
                    paidDate = "2026-12-05",
                ),
                DemoFine(
                    id = "fine-arts-1",
                    orgUuid = ARTS_UUID,
                    memberName = "Your account",
                    isCurrentUser = true,
                    reason = "General Assembly absence",
                    date = "2026-12-08",
                    amountCentavos = 100_00,
                    status = "unpaid",
                ),
                DemoFine(
                    id = "fine-arts-2",
                    orgUuid = ARTS_UUID,
                    memberName = "Your account",
                    isCurrentUser = true,
                    reason = "Late attendance (Exhibit setup)",
                    date = "2026-11-29",
                    amountCentavos = 50_00,
                    status = "paid",
                    paidDate = "2026-12-01",
                ),
            ),
            auditLog = listOf(
                DemoAuditEntry(
                    id = "aud-sc-1",
                    orgUuid = COUNCIL_UUID,
                    timestamp = "Dec 16, 14:20",
                    actor = "Mara Cruz",
                    action = "Added",
                    detail = "Expense \"Intramurals Water & Ice\" (₱1,200.00) saved with OR-4821.",
                ),
                DemoAuditEntry(
                    id = "aud-sc-2",
                    orgUuid = COUNCIL_UUID,
                    timestamp = "Dec 15, 16:05",
                    actor = "Paolo Reyes",
                    action = "Added",
                    detail = "Expense \"General Assembly Printing Expenses\" (₱650.00) saved with OR-4819.",
                ),
                DemoAuditEntry(
                    id = "aud-sc-3",
                    orgUuid = COUNCIL_UUID,
                    timestamp = "Dec 12, 11:40",
                    actor = "Bea Santos",
                    action = "Verified",
                    detail = "\"General Assembly Snacks & Flyers\" (₱2,150.00) verified with OR-4792.",
                ),
                DemoAuditEntry(
                    id = "aud-sc-4",
                    orgUuid = COUNCIL_UUID,
                    timestamp = "Dec 5, 09:15",
                    actor = "Mara Cruz",
                    action = "Fine paid",
                    detail = "Marked Carla Mendoza's ₱150.00 fine as paid.",
                ),
                DemoAuditEntry(
                    id = "aud-arts-1",
                    orgUuid = ARTS_UUID,
                    timestamp = "Dec 11, 15:10",
                    actor = "Kenji Tan",
                    action = "Verified",
                    detail = "\"Organization Shirts Printing\" (₱2,800.00) verified with OR-3108.",
                ),
            ),
        )
    }
}
