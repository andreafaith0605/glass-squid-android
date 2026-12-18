package com.vsudcst.hayag.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.vsudcst.hayag.R
import com.vsudcst.hayag.demo.DemoTransaction
import com.vsudcst.hayag.demo.OrgWorkspace
import com.vsudcst.hayag.demo.OrganizationSummary
import com.vsudcst.hayag.journey.DemoFeedback
import com.vsudcst.hayag.journey.JourneyProblem
import com.vsudcst.hayag.journey.JourneyState
import com.vsudcst.hayag.journey.Organization

private enum class WorkspaceTab(val label: String) {
    Overview("Overview"),
    Ledger("Ledger"),
    Budget("Budget"),
    Fines("Fines"),
}

@Composable
internal fun Workspace(
    state: JourneyState,
    summaries: List<OrganizationSummary>,
    activeWorkspace: OrgWorkspace?,
    feedback: DemoFeedback?,
    select: (Organization) -> Unit,
    switch: () -> Unit,
    signOut: () -> Unit,
    refresh: () -> Unit,
    actions: WorkspaceActions,
) {
    val selected = state as? JourneyState.Selected
    val dashboard = activeWorkspace?.dashboard ?: selected?.dashboard
    val transactions = activeWorkspace?.transactions.orEmpty()
    val pendingReview = activeWorkspace?.pendingReview.orEmpty()
    val fines = activeWorkspace?.fines.orEmpty()
    val auditLog = activeWorkspace?.auditLog.orEmpty()
    val categoryNames = activeWorkspace?.categoryNames.orEmpty()
    val isOfficer = dashboard?.role == "officer"

    var menuOpen by remember(selected?.organization?.uuid) { mutableStateOf(false) }
    var currentTab by rememberSaveable(selected?.organization?.uuid) { mutableStateOf(WorkspaceTab.Overview) }
    var ledgerFilter by rememberSaveable(selected?.organization?.uuid) { mutableStateOf("all") }

    var inspectedTxId by remember(selected?.organization?.uuid) { mutableStateOf<String?>(null) }
    var showRecordTx by remember(selected?.organization?.uuid) { mutableStateOf(false) }
    var showRecordFine by remember(selected?.organization?.uuid) { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val inspectedTx: DemoTransaction? = inspectedTxId?.let { id -> transactions.firstOrNull { it.id == id } }

    BackHandler(enabled = selected != null) {
        when {
            menuOpen -> menuOpen = false
            inspectedTxId != null -> inspectedTxId = null
            showRecordTx -> showRecordTx = false
            showRecordFine -> showRecordFine = false
            currentTab != WorkspaceTab.Overview -> currentTab = WorkspaceTab.Overview
            else -> switch()
        }
    }

    Scaffold(
        containerColor = HayagPalette.Canvas,
        contentWindowInsets = if (selected != null && dashboard != null) {
            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
        } else {
            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
        },
        topBar = {
            Surface(color = HayagPalette.Surface) {
                Column(
                    modifier = Modifier.windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    ),
                ) {
                    if (selected == null) {
                        BrandHeader {
                            OutlinedButton(
                                onClick = signOut,
                                shape = ControlRadius,
                                border = BorderStroke(1.dp, HayagPalette.BorderStrong),
                                modifier = Modifier.heightIn(min = 40.dp),
                            ) {
                                Text("Sign out", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = HayagPalette.Ink)
                            }
                        }
                    } else {
                        SelectedOrgTopBar(
                            orgName = selected.organization.name,
                            role = dashboard?.role ?: selected.organization.role,
                            onOpenMenu = { menuOpen = true },
                        )
                    }
                    HorizontalDivider(color = HayagPalette.Border)
                }
            }
        },
        bottomBar = {
            if (selected != null && dashboard != null) {
                WorkspaceBottomBar(
                    currentTab = currentTab,
                    pendingCount = if (isOfficer) pendingReview.size else 0,
                    onSelectTab = { tab ->
                        currentTab = tab
                        if (tab == WorkspaceTab.Ledger && ledgerFilter == "pending" && pendingReview.isEmpty()) {
                            ledgerFilter = "all"
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            key(selected?.organization?.uuid, currentTab) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    feedback?.let { item ->
                        FeedbackStrip(
                            message = item.message,
                            isError = item.isError,
                            onDismiss = actions.onDismissFeedback,
                        )
                    }

                    when {
                        state is JourneyState.Organizations -> {
                            OrganizationPickerContent(
                                items = state.items,
                                summaries = summaries,
                                onSelect = select,
                                onRequestReset = { showResetConfirm = true },
                            )
                        }
                        selected != null && dashboard != null -> {
                            when (currentTab) {
                                WorkspaceTab.Overview -> OverviewTab(
                                    orgName = selected.organization.name,
                                    dashboard = dashboard,
                                    transactions = transactions,
                                    pendingReviewCount = if (activeWorkspace != null) pendingReview.size else dashboard.reviewQueue.size,
                                    onOpenRecordTransaction = { showRecordTx = true },
                                    onOpenReviewQueue = {
                                        ledgerFilter = "pending"
                                        currentTab = WorkspaceTab.Ledger
                                    },
                                    onOpenAllTransactions = {
                                        ledgerFilter = "all"
                                        currentTab = WorkspaceTab.Ledger
                                    },
                                    onInspectTransaction = { inspectedTxId = it.id },
                                )
                                WorkspaceTab.Ledger -> LedgerTab(
                                    isOfficer = isOfficer,
                                    transactions = transactions,
                                    auditLog = auditLog,
                                    selectedFilter = ledgerFilter,
                                    onSelectFilter = { ledgerFilter = it },
                                    onInspectTransaction = { inspectedTxId = it.id },
                                    onOpenRecordTransaction = { showRecordTx = true },
                                )
                                WorkspaceTab.Budget -> BudgetTab(dashboard = dashboard)
                                WorkspaceTab.Fines -> FinesTab(
                                    isOfficer = isOfficer,
                                    dashboard = dashboard,
                                    fines = fines,
                                    onOpenRecordFine = { showRecordFine = true },
                                    onMarkFinePaid = { fine ->
                                        actions.onMarkFinePaid(selected.organization.uuid, fine.id) {}
                                    },
                                )
                            }
                        }
                        selected?.problem != null -> {
                            val denied = selected.problem == JourneyProblem.ACCESS_DENIED
                            StatusBanner(
                                message = if (denied) "Organization access unavailable."
                                else "Couldn’t load the dashboard. Check your connection and try again.",
                                isError = true,
                            )
                            if (!denied) {
                                Button(
                                    onClick = refresh,
                                    shape = ControlRadius,
                                    colors = ButtonDefaults.buttonColors(containerColor = HayagPalette.Teal),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                ) {
                                    Text("Try again", color = Color.White)
                                }
                            }
                            TextButton(onClick = switch) {
                                Text("Switch organization", color = HayagPalette.Teal)
                            }
                        }
                        else -> LoadingBlock("Loading dashboard", "Loading financial totals")
                    }
                }
            }
        }
    }

    // Account & organization sheet
    if (menuOpen && selected != null) {
        WorkspaceMenuOverlay(
            orgName = selected.organization.name,
            displayName = dashboard?.displayName,
            role = dashboard?.role ?: selected.organization.role,
            hasDemoActions = activeWorkspace != null,
            onSwitchOrganization = {
                menuOpen = false
                switch()
            },
            onResetDemo = {
                menuOpen = false
                showResetConfirm = true
            },
            onSignOut = {
                menuOpen = false
                signOut()
            },
            onDismiss = { menuOpen = false },
        )
    }

    // Transaction detail + verification / rejection / voiding dialog
    if (selected != null && inspectedTx != null) {
        TransactionDetailDialog(
            transaction = inspectedTx,
            isOfficer = isOfficer,
            onVerify = {
                actions.onVerifyTransaction(selected.organization.uuid, inspectedTx.id) { result ->
                    if (result.ok) inspectedTxId = null
                }
            },
            onReject = { reason ->
                actions.onRejectTransaction(selected.organization.uuid, inspectedTx.id, reason) { result ->
                    if (result.ok) inspectedTxId = null
                }
            },
            onVoid = { reason ->
                actions.onVoidTransaction(selected.organization.uuid, inspectedTx.id, reason) { result ->
                    if (result.ok) inspectedTxId = null
                }
            },
            onDismiss = { inspectedTxId = null },
        )
    }

    // Record transaction dialog
    if (selected != null && showRecordTx) {
        RecordTransactionDialog(
            expenseCategories = categoryNames,
            onSubmit = { income, description, category, payee, amountCentavos, receiptNumber, receiptIssuer ->
                actions.onRecordTransaction(
                    selected.organization.uuid,
                    income,
                    description,
                    category,
                    payee,
                    amountCentavos,
                    receiptNumber,
                    receiptIssuer,
                ) { result ->
                    if (result.ok) showRecordTx = false
                }
            },
            onDismiss = { showRecordTx = false },
        )
    }

    // Record fine dialog
    if (selected != null && showRecordFine) {
        RecordFineDialog(
            onSubmit = { member, reason, amountCentavos ->
                actions.onRecordFine(selected.organization.uuid, member, reason, amountCentavos) { result ->
                    if (result.ok) showRecordFine = false
                }
            },
            onDismiss = { showRecordFine = false },
        )
    }

    // Reset demo data confirmation
    if (showResetConfirm) {
        ResetDemoDialog(
            onConfirm = {
                showResetConfirm = false
                actions.onResetDemoData()
            },
            onDismiss = { showResetConfirm = false },
        )
    }
}

@Composable
private fun SelectedOrgTopBar(
    orgName: String,
    role: String?,
    onOpenMenu: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .padding(start = 16.dp, end = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onOpenMenu)
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_hayag_mark),
                contentDescription = "Hayag",
                modifier = Modifier.size(30.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = orgName,
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = HayagPalette.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                role?.let {
                    Text(
                        text = "${statusLabel(it)} · Sample data",
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = HayagPalette.InkSecondary,
                    )
                }
            }
        }
        IconButton(onClick = onOpenMenu) {
            Image(
                painter = painterResource(R.drawable.hayag_menu),
                contentDescription = "Open menu",
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun WorkspaceBottomBar(
    currentTab: WorkspaceTab,
    pendingCount: Int,
    onSelectTab: (WorkspaceTab) -> Unit,
) {
    Surface(color = HayagPalette.Surface) {
        Column(
            modifier = Modifier.windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HorizontalDivider(color = HayagPalette.Border)
            Row(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WorkspaceTab.entries.forEach { tab ->
                    val active = tab == currentTab
                    val showDot = tab == WorkspaceTab.Ledger && pendingCount > 0
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onSelectTab(tab) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.55f)
                                .height(2.5.dp)
                                .background(if (active) HayagPalette.Teal else Color.Transparent),
                        )
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(bottom = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = tab.label,
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (active) HayagPalette.Teal else HayagPalette.InkSecondary,
                                maxLines = 1,
                            )
                            if (showDot) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(HayagPalette.PendingInk, CircleShape),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrganizationPickerContent(
    items: List<Organization>,
    summaries: List<OrganizationSummary>,
    onSelect: (Organization) -> Unit,
    onRequestReset: () -> Unit,
) {
    val summaryByUuid = remember(summaries) { summaries.associateBy { it.organization.uuid } }

    PageTitle(
        title = "Choose an organization",
        subtitle = "Select an organization to view its funds.",
    )

    if (summaries.isNotEmpty()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = ControlRadius,
            color = HayagPalette.PendingBg,
            border = BorderStroke(1.dp, HayagPalette.PendingInk.copy(alpha = 0.2f)),
        ) {
            Text(
                text = "Sample organizations are loaded so you can try both Officer and Member views.",
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = HayagPalette.PendingInk,
            )
        }
    }

    LedgerPanel {
        items.forEachIndexed { index, org ->
            if (index > 0) HorizontalDivider(color = HayagPalette.Border)
            val summary = summaryByUuid[org.uuid]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(org) }
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = org.name,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HayagPalette.Ink,
                        )
                        org.role?.let { role ->
                            Text(
                                text = statusLabel(role),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (role == "officer") HayagPalette.Teal else HayagPalette.InkSecondary,
                            )
                        }
                    }
                    if (summary != null) {
                        val pendingText = if (summary.pendingReviewCount > 0) {
                            " · ${summary.pendingReviewCount} pending review"
                        } else {
                            ""
                        }
                        TabularText(
                            text = "${pesos(summary.fundBalanceCentavos)} balance$pendingText",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = HayagPalette.Ink,
                        )
                        Caption(summary.description, color = HayagPalette.InkMuted)
                    }
                }
                Text("›", fontSize = 22.sp, color = HayagPalette.Teal)
            }
        }
    }

    if (summaries.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Caption("Changes persist on this device.", color = HayagPalette.InkMuted)
            TextButton(onClick = onRequestReset) {
                Text("Reset demo data", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = HayagPalette.Teal)
            }
        }
    }
}

@Composable
private fun WorkspaceMenuOverlay(
    orgName: String,
    displayName: String?,
    role: String?,
    hasDemoActions: Boolean,
    onSwitchOrganization: () -> Unit,
    onResetDemo: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
) {
    Popup(
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
            Surface(
                onClick = onDismiss,
                modifier = Modifier.fillMaxSize(),
                color = Color.Black.copy(alpha = 0.24f),
            ) {}
            Surface(
                modifier = Modifier
                    .widthIn(max = 296.dp)
                    .fillMaxHeight(),
                color = HayagPalette.Surface,
                border = BorderStroke(1.dp, HayagPalette.Border),
            ) {
                Column(
                    Modifier
                        .fillMaxHeight()
                        .safeDrawingPadding()
                        .verticalScroll(rememberScrollState()),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_hayag_mark),
                                contentDescription = null,
                                modifier = Modifier.size(26.dp),
                            )
                            Text("Hayag", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = HayagPalette.Ink)
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.semantics { contentDescription = "Close menu" },
                        ) {
                            Text("×", fontSize = 24.sp, color = HayagPalette.Ink)
                        }
                    }
                    HorizontalDivider(color = HayagPalette.Border)
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(orgName, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = HayagPalette.Ink)
                        val meta = listOfNotNull(displayName, role?.let(::statusLabel)).joinToString(" · ")
                        if (meta.isNotBlank()) Caption(meta)
                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = HayagPalette.Border)
                        MenuAction("Switch organization", HayagPalette.Ink, onSwitchOrganization)
                        if (hasDemoActions) {
                            HorizontalDivider(color = HayagPalette.Border)
                            MenuAction("Reset demo data", HayagPalette.Teal, onResetDemo)
                        }
                        HorizontalDivider(color = HayagPalette.Border)
                        MenuAction("Sign out", HayagPalette.Danger, onSignOut)
                        Spacer(Modifier.height(16.dp))
                        Caption(
                            value = "Changes are saved on this device using sample student organization data.",
                            color = HayagPalette.InkMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuAction(label: String, color: Color, onClick: () -> Unit) {
    Text(
        text = label,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 15.dp),
        color = color,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
    )
}
