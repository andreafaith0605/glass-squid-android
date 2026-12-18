package com.vsudcst.hayag.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vsudcst.hayag.demo.DemoAuditEntry
import com.vsudcst.hayag.demo.DemoFine
import com.vsudcst.hayag.demo.DemoTransaction
import com.vsudcst.hayag.journey.Dashboard

@Composable
internal fun OverviewTab(
    orgName: String,
    dashboard: Dashboard,
    transactions: List<DemoTransaction>,
    pendingReviewCount: Int,
    onOpenRecordTransaction: () -> Unit,
    onOpenReviewQueue: () -> Unit,
    onOpenAllTransactions: () -> Unit,
    onInspectTransaction: (DemoTransaction) -> Unit,
) {
    val isOfficer = dashboard.role == "officer"

    PageTitle(
        title = "Overview",
        subtitle = if (isOfficer) "Current balance, pending reviews, and recent activity."
        else "$orgName · ${statusLabel(dashboard.role)}",
    )

    // Primary financial position block (single flat LedgerTeal container)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CardRadius,
        color = HayagPalette.LedgerTeal,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Fund balance", fontSize = 12.sp, color = Color.White.copy(alpha = 0.82f))
                TabularText(
                    text = pesos(dashboard.fundBalanceCentavos),
                    fontSize = 28.sp,
                    lineHeight = 34.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.18f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                LedgerMiniMetric("Total income", pesos(dashboard.verifiedIncomeCentavos), Modifier.weight(1f))
                LedgerMiniMetric("Total expenses", pesos(dashboard.verifiedExpensesCentavos), Modifier.weight(1f))
            }
            if (dashboard.pendingCentavos > 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Pending review",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.8f),
                    )
                    TabularText(
                        text = pesos(dashboard.pendingCentavos),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFFFD89A),
                    )
                }
            }
        }
    }

    // Contextual officer workflow actions — zero duplication of bottom tabs
    if (isOfficer) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryActionButton(
                label = "Add transaction",
                onClick = onOpenRecordTransaction,
            )
            if (pendingReviewCount > 0) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenReviewQueue),
                    shape = ControlRadius,
                    color = HayagPalette.PendingBg,
                    border = BorderStroke(1.dp, HayagPalette.PendingInk.copy(alpha = 0.22f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Open review queue",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = HayagPalette.PendingInk,
                            )
                            Text(
                                text = "$pendingReviewCount ${if (pendingReviewCount == 1) "item" else "items"} waiting for review",
                                fontSize = 12.sp,
                                color = HayagPalette.InkSecondary,
                            )
                        }
                        Text("→", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = HayagPalette.PendingInk)
                    }
                }
            }
        }
    }

    SectionHeader(
        title = "Recent activity",
        actionLabel = if (transactions.isNotEmpty() || dashboard.recent.isNotEmpty()) "View all" else null,
        onAction = onOpenAllTransactions,
    )

    if (transactions.isNotEmpty()) {
        LedgerPanel {
            transactions.take(5).forEachIndexed { index, tx ->
                if (index > 0) HorizontalDivider(color = HayagPalette.Border)
                DemoTransactionRow(tx = tx, onClick = { onInspectTransaction(tx) })
            }
        }
    } else if (dashboard.recent.isNotEmpty()) {
        // Fallback for non-demo tests that only provide Dashboard.recent
        LedgerPanel {
            dashboard.recent.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider(color = HayagPalette.Border)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(item.description, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = HayagPalette.Ink)
                        Caption("${item.category} · ${formatShortDate(item.date)}")
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        TabularText(
                            text = signedPesos(item.amountCentavos, item.income),
                            color = if (item.income) HayagPalette.Teal else HayagPalette.Ink,
                        )
                        Text(
                            text = statusLabel(item.status),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor(item.status),
                        )
                    }
                }
            }
        }
    } else {
        EmptyStateBox(
            title = "No transactions recorded yet",
            detail = if (isOfficer) "Use Record transaction above to add your first entry."
            else "Verified transactions for this organization will appear here.",
        )
    }
}

@Composable
private fun LedgerMiniMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            color = Color.White.copy(alpha = 0.78f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        TabularText(
            text = value,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = tint,
        )
    }
}

@Composable
internal fun LedgerTab(
    isOfficer: Boolean,
    transactions: List<DemoTransaction>,
    auditLog: List<DemoAuditEntry>,
    selectedFilter: String,
    onSelectFilter: (String) -> Unit,
    onInspectTransaction: (DemoTransaction) -> Unit,
    onOpenRecordTransaction: () -> Unit,
) {
    val pendingCount = transactions.count { it.status == "pending" }

    PageTitle(
        title = "Ledger",
        subtitle = if (isOfficer) "View transactions, review pending receipts, and check history."
        else "View transactions, receipts, and activity history.",
    )

    if (isOfficer) {
        OutlinedButton(
            onClick = onOpenRecordTransaction,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp),
            shape = ControlRadius,
            border = BorderStroke(1.dp, HayagPalette.Teal),
        ) {
            Text("+ Add transaction", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = HayagPalette.Teal)
        }
    }

    val filters = buildList {
        add("all" to "All")
        if (pendingCount > 0 || isOfficer) {
            add("pending" to if (pendingCount > 0) "Pending ($pendingCount)" else "Pending")
        }
        add("verified" to "Verified")
        add("history" to "History")
    }
    val activeFilter = if (filters.any { it.first == selectedFilter }) selectedFilter else "all"

    UnderlineFilterBar(
        options = filters,
        selectedKey = activeFilter,
        onSelect = onSelectFilter,
    )

    if (activeFilter == "history") {
        if (auditLog.isEmpty()) {
            EmptyStateBox("No audit history yet", "Recorded, verified, rejected, and voided actions appear here.")
        } else {
            LedgerPanel {
                auditLog.forEachIndexed { index, entry ->
                    if (index > 0) HorizontalDivider(color = HayagPalette.Border)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = entry.action,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = when (entry.action) {
                                    "Verified", "Fine paid" -> HayagPalette.Teal
                                    "Rejected", "Cancelled", "Voided" -> HayagPalette.Danger
                                    else -> HayagPalette.Ink
                                },
                            )
                            Text(entry.timestamp, fontSize = 12.sp, color = HayagPalette.InkMuted)
                        }
                        Text(entry.detail, fontSize = 13.sp, lineHeight = 18.sp, color = HayagPalette.Ink)
                        Text("By ${entry.actor}", fontSize = 12.sp, color = HayagPalette.InkMuted)
                    }
                }
            }
        }
        return
    }

    val visible = when (activeFilter) {
        "pending" -> transactions.filter { it.status == "pending" }
        "verified" -> transactions.filter { it.status == "verified" }
        else -> transactions
    }

    if (visible.isEmpty()) {
        EmptyStateBox(
            title = when (activeFilter) {
                "pending" -> "No pending entries"
                "verified" -> "No verified entries"
                else -> "No transactions yet"
            },
            detail = when (activeFilter) {
                "pending" -> "All submitted transactions have been reviewed."
                else -> "Transactions recorded for this organization appear here."
            },
        )
    } else {
        if (activeFilter == "pending" && isOfficer) {
            Caption("Tap any entry to inspect its receipt and verify or reject it.")
        }
        LedgerPanel {
            visible.forEachIndexed { index, tx ->
                if (index > 0) HorizontalDivider(color = HayagPalette.Border)
                DemoTransactionRow(tx = tx, onClick = { onInspectTransaction(tx) })
            }
        }
    }
}

@Composable
private fun DemoTransactionRow(
    tx: DemoTransaction,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = tx.description,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                color = HayagPalette.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                tx.category,
                formatShortDate(tx.date),
                tx.receiptNumber,
            ).joinToString(" · ")
            Text(
                text = meta,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = HayagPalette.InkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            TabularText(
                text = signedPesos(tx.amountCentavos, tx.income),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = when {
                    tx.status == "voided" || tx.status == "rejected" -> HayagPalette.InkMuted
                    tx.income -> HayagPalette.Teal
                    else -> HayagPalette.Ink
                },
            )
            val statusHint = if (tx.status == "pending" && tx.recordedByCurrentUser) {
                "Awaiting another officer"
            } else {
                statusLabel(tx.status)
            }
            Text(
                text = statusHint,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = statusColor(tx.status),
            )
        }
    }
}

@Composable
internal fun BudgetTab(dashboard: Dashboard) {
    PageTitle(
        title = "Budget",
        subtitle = "Track spending against each category budget.",
    )

    val total = dashboard.totalBudgetCentavos
    val spent = dashboard.verifiedExpensesCentavos
    val remaining = dashboard.remainingBudgetCentavos
    val overallFraction = if (total <= 0L) 0f else (spent.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val overTotal = spent > total && total > 0L

    LedgerPanel {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Verified spending", fontSize = 12.sp, color = HayagPalette.InkSecondary)
                    TabularText(
                        text = pesos(spent),
                        fontSize = 22.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (overTotal) HayagPalette.Danger else HayagPalette.Ink,
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Total budget", fontSize = 12.sp, color = HayagPalette.InkSecondary)
                    TabularText(pesos(total), fontSize = 14.sp, color = HayagPalette.InkSecondary)
                }
            }
            LinearMeter(fraction = overallFraction, isOver = overTotal)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Caption(if (remaining < 0L) "Over total budget" else "Remaining budget")
                TabularText(
                    text = pesos(remaining),
                    fontSize = 13.sp,
                    color = if (remaining < 0L) HayagPalette.Danger else HayagPalette.Teal,
                )
            }
        }
    }

    SectionHeader(title = "Categories")

    if (dashboard.categories.isEmpty()) {
        EmptyStateBox("No expense categories", "Budget categories configured for this organization appear here.")
    } else {
        LedgerPanel {
            dashboard.categories.forEachIndexed { index, category ->
                if (index > 0) HorizontalDivider(color = HayagPalette.Border)
                val catAlloc = category.allocatedCentavos
                val catSpent = category.spentCentavos
                val catRem = catAlloc - catSpent
                val over = catSpent > catAlloc
                val frac = if (catAlloc <= 0L) (if (catSpent > 0L) 1f else 0f)
                else (catSpent.toFloat() / catAlloc.toFloat()).coerceIn(0f, 1f)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = category.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HayagPalette.Ink,
                        )
                        TabularText(
                            text = "${pesos(catSpent)} / ${pesos(catAlloc)}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = HayagPalette.InkSecondary,
                        )
                    }
                    LinearMeter(fraction = frac, isOver = over)
                    Text(
                        text = if (over) "Over budget by ${pesos(catSpent - catAlloc)}"
                        else "${pesos(catRem)} remaining",
                        fontSize = 12.sp,
                        fontWeight = if (over) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (over) HayagPalette.Danger else HayagPalette.InkMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun LinearMeter(fraction: Float, isOver: Boolean) {
    val trackColor = if (isOver) HayagPalette.DangerBg else HayagPalette.TealTrack
    val fillColor = if (isOver) HayagPalette.Danger else HayagPalette.Teal
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(5.dp)
            .background(trackColor, ControlRadius),
    ) {
        if (fraction > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(5.dp)
                    .background(fillColor, ControlRadius),
            )
        }
    }
}

@Composable
internal fun FinesTab(
    isOfficer: Boolean,
    dashboard: Dashboard,
    fines: List<DemoFine>,
    onOpenRecordFine: () -> Unit,
    onMarkFinePaid: (DemoFine) -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf("all") }

    PageTitle(
        title = "Fines",
        subtitle = if (isOfficer) "View member fines and mark payments."
        else "Your fine records and payment status.",
    )

    val scopedFines = if (isOfficer) fines else fines.filter { it.isCurrentUser }
    val collected = if (isOfficer) dashboard.finesCollectedCentavos
    else scopedFines.filter { it.status == "paid" }.sumOf { it.amountCentavos }
    val outstanding = if (isOfficer) dashboard.finesOutstandingCentavos
    else scopedFines.filter { it.status == "unpaid" }.sumOf { it.amountCentavos }

    // Clean 2-column summary strip
    LedgerPanel {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(if (isOfficer) "Collected" else "Paid", fontSize = 12.sp, color = HayagPalette.InkSecondary)
                TabularText(
                    text = pesos(collected),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = HayagPalette.Teal,
                )
            }
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(36.dp)
                    .background(HayagPalette.Border),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text("Outstanding", fontSize = 12.sp, color = HayagPalette.InkSecondary)
                TabularText(
                    text = pesos(outstanding),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (outstanding > 0L) HayagPalette.PendingInk else HayagPalette.Ink,
                )
            }
        }
    }

    if (isOfficer) {
        OutlinedButton(
            onClick = onOpenRecordFine,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp),
            shape = ControlRadius,
            border = BorderStroke(1.dp, HayagPalette.Teal),
        ) {
            Text("+ Add fine", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = HayagPalette.Teal)
        }
    }

    UnderlineFilterBar(
        options = listOf("all" to "All", "unpaid" to "Unpaid", "paid" to "Paid"),
        selectedKey = filter,
        onSelect = { filter = it },
    )

    val visible = when (filter) {
        "unpaid" -> scopedFines.filter { it.status == "unpaid" }
        "paid" -> scopedFines.filter { it.status == "paid" }
        else -> scopedFines
    }

    if (visible.isEmpty()) {
        EmptyStateBox(
            title = when (filter) {
                "unpaid" -> "No unpaid fines"
                "paid" -> "No settled fines yet"
                else -> "No fine records"
            },
            detail = if (isOfficer) "Use Record fine above to issue a member fine."
            else "You have no fines recorded in this category.",
        )
    } else {
        LedgerPanel {
            visible.forEachIndexed { index, fine ->
                if (index > 0) HorizontalDivider(color = HayagPalette.Border)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isOfficer) fine.memberName else fine.reason,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = HayagPalette.Ink,
                        )
                        val detail = if (isOfficer) {
                            "${fine.reason} · ${formatShortDate(fine.date)}"
                        } else {
                            val settled = fine.paidDate?.let { " · Paid ${formatShortDate(it)}" }.orEmpty()
                            "Issued ${formatShortDate(fine.date)}$settled"
                        }
                        Text(detail, fontSize = 12.sp, color = HayagPalette.InkMuted)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TabularText(pesos(fine.amountCentavos), fontSize = 14.sp)
                        if (isOfficer && fine.status == "unpaid") {
                            Text(
                                text = "Mark paid",
                                modifier = Modifier
                                    .clickable { onMarkFinePaid(fine) }
                                    .padding(vertical = 2.dp),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = HayagPalette.Teal,
                            )
                        } else {
                            Text(
                                text = statusLabel(fine.status),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = statusColor(fine.status),
                            )
                        }
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(4.dp))
}
