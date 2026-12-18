package com.vsudcst.hayag.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vsudcst.hayag.demo.DemoTransaction

@Composable
internal fun TransactionDetailDialog(
    transaction: DemoTransaction,
    isOfficer: Boolean,
    onVerify: () -> Unit,
    onReject: (String) -> Unit,
    onVoid: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var mode by remember(transaction.id) { mutableStateOf<String?>(null) } // "reject" or "void"
    var reason by remember(transaction.id) { mutableStateOf("") }
    var reasonError by remember(transaction.id) { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            shape = CardRadius,
            color = HayagPalette.Surface,
            border = BorderStroke(1.dp, HayagPalette.Border),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = statusLabel(transaction.status),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor(transaction.status),
                        )
                        Text(
                            text = transaction.description,
                            fontSize = 18.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = HayagPalette.Ink,
                        )
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = HayagPalette.InkSecondary)
                    }
                }

                TabularText(
                    text = signedPesos(transaction.amountCentavos, transaction.income),
                    fontSize = 24.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (transaction.income) HayagPalette.Teal else HayagPalette.Ink,
                )

                HorizontalDivider(color = HayagPalette.Border)

                DetailRow("Type", if (transaction.income) "Income" else "Expense")
                DetailRow("Category", transaction.category)
                DetailRow(if (transaction.income) "Received from" else "Paid to", transaction.payee)
                DetailRow("Date", formatFullDate(transaction.date))
                DetailRow("Added by", transaction.recordedBy)
                transaction.reviewedBy?.let { DetailRow("Reviewed by", it) }
                transaction.statusNote?.let { note ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = ControlRadius,
                        color = HayagPalette.DangerBg,
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (transaction.status == "voided") "Cancellation reason" else "Rejection reason",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = HayagPalette.Danger,
                            )
                            Text(note, fontSize = 13.sp, color = HayagPalette.Ink)
                        }
                    }
                }

                // Sample Receipt Reference Block
                if (!transaction.receiptNumber.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = ControlRadius,
                        color = HayagPalette.Canvas,
                        border = BorderStroke(1.dp, HayagPalette.Border),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Receipt details",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = HayagPalette.Teal,
                            )
                            DetailRow("Receipt #", transaction.receiptNumber)
                            DetailRow("Store / issuer", transaction.receiptIssuer ?: transaction.payee)
                            DetailRow("Amount", pesos(transaction.amountCentavos))
                            Caption(
                                value = "Sample receipt record for testing.",
                                color = HayagPalette.InkMuted,
                            )
                        }
                    }
                }

                if (isOfficer) {
                    HorizontalDivider(color = HayagPalette.Border)
                    when {
                        transaction.canReview && mode == null -> {
                            Caption("Verifying updates the fund balance and adds a note to history.")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { mode = "reject" },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp),
                                    shape = ControlRadius,
                                    border = BorderStroke(1.dp, HayagPalette.Danger.copy(alpha = 0.5f)),
                                ) {
                                    Text("Reject", color = HayagPalette.Danger, fontWeight = FontWeight.SemiBold)
                                }
                                Button(
                                    onClick = onVerify,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp),
                                    shape = ControlRadius,
                                    colors = ButtonDefaults.buttonColors(containerColor = HayagPalette.Teal),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                ) {
                                    Text("Verify", color = Color.White, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        transaction.status == "pending" && transaction.recordedByCurrentUser -> {
                            Caption(
                                value = "Another officer must verify or reject transactions you added.",
                                color = HayagPalette.PendingInk,
                            )
                        }
                        transaction.status == "verified" && mode == null -> {
                            OutlinedButton(
                                onClick = { mode = "void" },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                shape = ControlRadius,
                                border = BorderStroke(1.dp, HayagPalette.Danger.copy(alpha = 0.5f)),
                            ) {
                                Text("Cancel transaction", color = HayagPalette.Danger, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        mode != null -> {
                            val isVoid = mode == "void"
                            OutlinedTextField(
                                value = reason,
                                onValueChange = {
                                    reason = it
                                    reasonError = null
                                },
                                label = { Text(if (isVoid) "Reason for cancelling" else "Reason for rejecting") },
                                isError = reasonError != null,
                                supportingText = reasonError?.let { err -> { Text(err) } },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = false,
                                maxLines = 3,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                TextButton(
                                    onClick = {
                                        mode = null
                                        reason = ""
                                        reasonError = null
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp),
                                ) {
                                    Text("Back", color = HayagPalette.InkSecondary)
                                }
                                Button(
                                    onClick = {
                                        if (reason.trim().isEmpty()) {
                                            reasonError = "Enter a short reason."
                                        } else if (isVoid) {
                                            onVoid(reason)
                                        } else {
                                            onReject(reason)
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp),
                                    shape = ControlRadius,
                                    colors = ButtonDefaults.buttonColors(containerColor = HayagPalette.Danger),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                ) {
                                    Text(if (isVoid) "Confirm cancel" else "Confirm reject", color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(label, fontSize = 13.sp, color = HayagPalette.InkSecondary, modifier = Modifier.weight(0.42f))
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = HayagPalette.Ink,
            modifier = Modifier.weight(0.58f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecordTransactionDialog(
    expenseCategories: List<String>,
    onSubmit: (
        income: Boolean,
        description: String,
        category: String,
        payee: String,
        amountCentavos: Long,
        receiptNumber: String,
        receiptIssuer: String,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    var income by remember { mutableStateOf(false) }
    val incomeCategories = remember { listOf("Membership Fees", "Merchandise", "Events", "Other") }
    val choices = if (income) incomeCategories else expenseCategories.ifEmpty {
        listOf("Intramurals", "Events & Assemblies", "Merchandise & Printing")
    }

    var category by remember(income) { mutableStateOf(choices.first()) }
    var description by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var payee by remember { mutableStateOf("") }
    var receiptNumber by remember { mutableStateOf("") }
    var receiptIssuer by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            shape = CardRadius,
            color = HayagPalette.Surface,
            border = BorderStroke(1.dp, HayagPalette.Border),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Add transaction", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = HayagPalette.Ink)
                    TextButton(onClick = onDismiss) { Text("Cancel", color = HayagPalette.InkSecondary) }
                }

                // Clean Expense / Income toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TypeToggle("Expense", selected = !income, modifier = Modifier.weight(1f)) { income = false }
                    TypeToggle("Income", selected = income, modifier = Modifier.weight(1f)) { income = true }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it; errorMessage = null },
                    label = { Text("Description") },
                    placeholder = { Text(if (income) "e.g., Membership Fees" else "e.g., Intramurals snacks") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; errorMessage = null },
                    label = { Text("Amount (PHP)") },
                    prefix = { Text("₱ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Category", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = HayagPalette.InkSecondary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        choices.forEach { option ->
                            val selected = option == category
                            Surface(
                                shape = ControlRadius,
                                color = if (selected) HayagPalette.TealTint else HayagPalette.Surface,
                                border = BorderStroke(1.dp, if (selected) HayagPalette.Teal else HayagPalette.BorderStrong),
                                modifier = Modifier.clickable { category = option },
                            ) {
                                Text(
                                    text = option,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) HayagPalette.Teal else HayagPalette.Ink,
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = payee,
                    onValueChange = { payee = it; errorMessage = null },
                    label = { Text(if (income) "Received from" else "Paid to") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )

                OutlinedTextField(
                    value = receiptNumber,
                    onValueChange = { receiptNumber = it; errorMessage = null },
                    label = { Text(if (income) "Receipt # (optional)" else "Receipt # (required)") },
                    placeholder = { Text("e.g., OR-4830") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )

                if (!income) {
                    OutlinedTextField(
                        value = receiptIssuer,
                        onValueChange = { receiptIssuer = it },
                        label = { Text("Store / issuer (optional)") },
                        placeholder = { Text("Same as Paid to") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                }

                errorMessage?.let { err ->
                    Text(err, fontSize = 13.sp, color = HayagPalette.Danger, fontWeight = FontWeight.Medium)
                }

                Caption("New entries stay pending until another officer verifies them.")
                Spacer(Modifier.height(2.dp))
                PrimaryActionButton(
                    label = "Save transaction",
                    onClick = {
                        val centavos = parsePesosToCentavos(amountText)
                        when {
                            description.trim().isEmpty() -> errorMessage = "Enter a description."
                            centavos == null -> errorMessage = "Enter a valid amount (up to 2 decimal places)."
                            payee.trim().isEmpty() -> errorMessage = "Enter a payee or source."
                            !income && receiptNumber.trim().isEmpty() ->
                                errorMessage = "Expenses require an official receipt reference."
                            else -> onSubmit(
                                income,
                                description,
                                category,
                                payee,
                                centavos,
                                receiptNumber,
                                receiptIssuer,
                            )
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun TypeToggle(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clickable(onClick = onClick),
        shape = ControlRadius,
        color = if (selected) HayagPalette.TealTint else HayagPalette.Surface,
        border = BorderStroke(1.dp, if (selected) HayagPalette.Teal else HayagPalette.BorderStrong),
    ) {
        Row(
            modifier = Modifier.padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) HayagPalette.Teal else HayagPalette.InkSecondary,
            )
        }
    }
}

@Composable
internal fun RecordFineDialog(
    onSubmit: (memberName: String, reason: String, amountCentavos: Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var memberName by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            shape = CardRadius,
            color = HayagPalette.Surface,
            border = BorderStroke(1.dp, HayagPalette.Border),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Add member fine", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = HayagPalette.Ink)
                    TextButton(onClick = onDismiss) { Text("Cancel", color = HayagPalette.InkSecondary) }
                }

                OutlinedTextField(
                    value = memberName,
                    onValueChange = { memberName = it; errorMessage = null },
                    label = { Text("Member name") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it; errorMessage = null },
                    label = { Text("Reason") },
                    placeholder = { Text("e.g., General Assembly absence") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; errorMessage = null },
                    label = { Text("Amount (PHP)") },
                    prefix = { Text("₱ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                errorMessage?.let {
                    Text(it, fontSize = 13.sp, color = HayagPalette.Danger, fontWeight = FontWeight.Medium)
                }
                PrimaryActionButton(
                    label = "Save fine",
                    onClick = {
                        val centavos = parsePesosToCentavos(amountText)
                        when {
                            memberName.trim().isEmpty() -> errorMessage = "Enter the member's name."
                            reason.trim().isEmpty() -> errorMessage = "Enter a reason."
                            centavos == null -> errorMessage = "Enter a valid amount."
                            else -> onSubmit(memberName, reason, centavos)
                        }
                    },
                )
            }
        }
    }
}

@Composable
internal fun ResetDemoDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HayagPalette.Surface,
        title = { Text("Reset demo data?", fontWeight = FontWeight.Bold, color = HayagPalette.Ink) },
        text = {
            Text(
                text = "This restores Student Council and Arts Society back to their original sample transactions, fines, and history.",
                color = HayagPalette.InkSecondary,
                fontSize = 14.sp,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Reset", color = HayagPalette.Teal, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = HayagPalette.InkSecondary)
            }
        },
    )
}
