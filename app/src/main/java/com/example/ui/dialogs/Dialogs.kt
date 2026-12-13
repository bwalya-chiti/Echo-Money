package com.example.ui.dialogs

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.window.Dialog
import com.example.data.accounting.TransactionReconciliationResult
import com.example.data.accounting.WalletIntegrityReport
import com.example.data.accounting.WalletSequenceAuditResult
import com.example.data.model.JournalLine
import com.example.data.model.Money
import com.example.data.model.ReconciliationStatus
import com.example.data.model.Transaction
import com.example.data.model.TransactionSource
import com.example.data.model.WalletReconciliationStatus
import java.math.BigDecimal
import java.math.RoundingMode
import com.example.ui.components.FilterChipItem
import com.example.ui.components.ProviderBadge
import com.example.ui.components.ReconciliationStatusBadge
import com.example.ui.theme.AbsoluteBlack
import com.example.ui.theme.ElectricIndigo
import com.example.ui.theme.ElectricIndigoLight
import com.example.ui.theme.GlassBorderBrush
import com.example.ui.theme.GlassBorderDefault
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianDialogSurface
import com.example.ui.theme.ObsidianGlassCard
import com.example.ui.theme.ObsidianGlassChip
import com.example.ui.theme.RestrainedGreen
import com.example.ui.theme.RestrainedRed
import com.example.ui.theme.RestrainedYellow
import com.example.ui.theme.SoftWhite
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TransactionDetailDialog(
    transaction: Transaction,
    onDismiss: () -> Unit,
    onToggleInternalTransfer: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onReverseTransaction: ((Long, String) -> Unit)? = null,
    onConfirmUnexplainedCharge: ((Long, Long, Boolean) -> Unit)? = null,
    reconciliationResult: TransactionReconciliationResult? = null,
    loadJournalLines: (suspend (Long) -> List<JournalLine>)? = null
) {
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    val sdf = SimpleDateFormat("EEEE, dd MMMM yyyy, HH:mm", Locale.ENGLISH)
    var journalLines by remember { mutableStateOf<List<JournalLine>>(emptyList()) }
    var showReversalPrompt by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var reversalReason by remember { mutableStateOf("Manual correction") }

    LaunchedEffect(transaction.id) {
        if (loadJournalLines != null) {
            journalLines = loadJournalLines(transaction.id)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .clip(RoundedCornerShape(20.dp))
                .border(BorderStroke(1.dp, GlassBorderBrush), RoundedCornerShape(20.dp)),
            color = ObsidianBlack
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ProviderBadge(provider = transaction.provider)
                        ReconciliationStatusBadge(
                            status = reconciliationResult?.reconciliationStatus ?: transaction.reconciliationStatus
                        )
                        if (transaction.status == "REVERSED") {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(RestrainedRed.copy(alpha = 0.2f))
                                    .border(1.dp, RestrainedRed.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("REVERSED", color = RestrainedRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = MutedSilver)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                val isIncome = (transaction.transactionType == "INCOMING_TRANSFER" || transaction.direction == "CREDIT") &&
                    !transaction.isInternalTransfer && transaction.transactionType != "LOAN_DISBURSEMENT"
                val amountColor = when {
                    transaction.status == "REVERSED" -> MutedSilver
                    transaction.isInternalTransfer -> ElectricIndigoLight
                    isIncome -> RestrainedGreen
                    else -> RestrainedRed
                }
                val prefix = if (transaction.isInternalTransfer) "⇄ " else if (isIncome) "+ " else "- "

                Text(
                    text = "$prefix ZMW ${"%,.2f".format(transaction.amount)}",
                    color = amountColor,
                    fontFamily = MonoFontFamily,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )

                if (transaction.direction == "DEBIT" && (transaction.totalChargesMinor > 0L || transaction.effectiveTotalDeductionMinor != transaction.amountMinor)) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Total deduction: ${Money.format(transaction.effectiveTotalDeductionMinor)} (Charges: ${Money.format(transaction.totalChargesMinor)})",
                        color = MutedSilver,
                        fontSize = 12.sp
                    )
                } else if (transaction.direction == "CREDIT" && transaction.totalChargesMinor > 0L) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Net credit: ${Money.format(transaction.effectiveNetCreditMinor)} (Charges: ${Money.format(transaction.totalChargesMinor)})",
                        color = MutedSilver,
                        fontSize = 12.sp
                    )
                }

                val prevBal = reconciliationResult?.previousBalanceMinor ?: transaction.previousBalanceMinor
                val newBal = reconciliationResult?.confirmedNewBalanceMinor ?: transaction.balanceAfterMinor
                val extraAdditionalMinor = if (
                    transaction.direction == "DEBIT" &&
                    prevBal != null &&
                    newBal != null
                ) {
                    ((prevBal - newBal) - transaction.amountMinor - transaction.totalChargesMinor).coerceAtLeast(0L)
                } else 0L
                val isUnresolvedCharge = (reconciliationResult?.reconciliationStatus ?: transaction.reconciliationStatus) == ReconciliationStatus.UNRESOLVED &&
                    extraAdditionalMinor > 0L

                if (isUnresolvedCharge) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(RestrainedYellow.copy(alpha = 0.14f))
                            .border(1.dp, RestrainedYellow.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Unexplained additional deduction of ${Money.format(extraAdditionalMinor)} detected (${Money.format(prevBal!!)} → ${Money.format(newBal!!)}).",
                                color = SoftWhite,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                            if (onConfirmUnexplainedCharge != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            onConfirmUnexplainedCharge(transaction.id, extraAdditionalMinor, false)
                                            onDismiss()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = ElectricIndigo),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1.3f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("confirm_charge_as_fee_button")
                                    ) {
                                        Text("Confirm as Fee", color = SoftWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onConfirmUnexplainedCharge(transaction.id, extraAdditionalMinor, true)
                                            onDismiss()
                                        },
                                        border = BorderStroke(1.dp, RestrainedYellow.copy(alpha = 0.6f)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RestrainedYellow),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("confirm_charge_as_levy_button")
                                    ) {
                                        Text("As Levy", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                if (transaction.status == "REVERSED") {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = transaction.reviewReason ?: "This transaction has been undone with an adjustment.",
                        color = RestrainedRed.copy(alpha = 0.85f),
                        fontSize = 11.sp
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                val friendlyType = when (transaction.transactionType) {
                    "INCOMING_TRANSFER" -> "Money Received"
                    "OUTGOING_TRANSFER" -> "Money Sent"
                    "MERCHANT_PAYMENT" -> "Merchant / Bill Payment"
                    "CASH_WITHDRAWAL" -> "Cash Withdrawal"
                    "CASH_DEPOSIT" -> "Cash Deposit"
                    "LOAN_DISBURSEMENT" -> "Loan Received"
                    "LOAN_REPAYMENT" -> "Loan Repayment"
                    "BANK_CHARGE" -> "Bank Service Charge"
                    "CARD_PAYMENT" -> "Card Payment"
                    "ATM_WITHDRAWAL" -> "ATM Withdrawal"
                    "REFUND" -> "Refund"
                    "REVERSAL" -> "Reversal / Refund"
                    else -> transaction.transactionType.replace("_", " ").lowercase()
                        .replaceFirstChar { it.uppercase() }
                }

                DetailRow("Type", friendlyType)
                DetailRow("Status", transaction.status.lowercase().replaceFirstChar { it.uppercase() })
                DetailRow("Reconciliation", reconciliationResult?.reconciliationStatus ?: transaction.reconciliationStatus)
                DetailRow("Source", transaction.source)
                DetailRow("Category", transaction.categoryName)
                transaction.recipient?.let { DetailRow("Sent To", it) }
                transaction.sender?.let { DetailRow("Received From", it) }
                transaction.description?.let { DetailRow("Notes", it) }
                DetailRow("Date & Time", sdf.format(Date(transaction.transactionDate)))

                DetailRow("Principal Amount", Money.format(transaction.amountMinor))
                if (transaction.feeMinor > 0L) DetailRow("Transaction Fee", Money.format(transaction.feeMinor))
                if (transaction.levyMinor > 0L) DetailRow("Government Levy / Tax", Money.format(transaction.levyMinor))
                if (transaction.interestMinor > 0L) DetailRow("Interest", Money.format(transaction.interestMinor))
                if (transaction.penaltyMinor > 0L) DetailRow("Penalty / Surcharge", Money.format(transaction.penaltyMinor))
                if (transaction.otherChargesMinor > 0L) DetailRow("Other Charges", Money.format(transaction.otherChargesMinor))
                if (transaction.direction == "DEBIT") {
                    DetailRow("Total Deduction", Money.format(transaction.effectiveTotalDeductionMinor))
                } else if (transaction.direction == "CREDIT") {
                    DetailRow("Net Credit", Money.format(transaction.effectiveNetCreditMinor))
                }
                prevBal?.let { DetailRow("Previous Balance", Money.format(it)) }
                newBal?.let { DetailRow("Confirmed New Balance", Money.format(it)) }
                reconciliationResult?.explanation?.let {
                    DetailRow("Reconciliation Note", it)
                }

                if (!transaction.transactionReference.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Reference ID", color = MutedSilver, fontSize = 11.sp)
                            Text(
                                transaction.transactionReference,
                                color = SoftWhite,
                                fontSize = 13.sp,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        IconButton(onClick = {
                            clipboardManager.setText(AnnotatedString(transaction.transactionReference))
                            Toast.makeText(context, "Reference ID copied", Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy reference", tint = ElectricIndigoLight, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                if (transaction.isInternalTransfer) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ElectricIndigo.copy(alpha = 0.15f))
                            .border(BorderStroke(1.dp, ElectricIndigo.copy(alpha = 0.4f)), RoundedCornerShape(10.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "Wallet Transfer: Moved between your own wallets, so it is excluded from income and spending totals.",
                            color = SoftWhite,
                            fontSize = 11.sp
                        )
                    }
                }

                if (journalLines.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Account Breakdown", color = ElectricIndigoLight, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianGlassChip)
                            .border(BorderStroke(1.dp, GlassBorderDefault), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            journalLines.forEach { line ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(line.accountCode, color = SoftWhite, fontSize = 11.sp, fontFamily = MonoFontFamily, fontWeight = FontWeight.SemiBold)
                                        line.description?.let {
                                            Text(it, color = MutedSilver, fontSize = 10.sp)
                                        }
                                    }
                                    if (line.debitMinor > 0) {
                                        Text(
                                            "+ ZMW ${"%.2f".format(Money.toZmw(line.debitMinor))}",
                                            color = RestrainedGreen,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = MonoFontFamily
                                        )
                                    }
                                    if (line.creditMinor > 0) {
                                        Text(
                                            "- ZMW ${"%.2f".format(Money.toZmw(line.creditMinor))}",
                                            color = ElectricIndigoLight,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = MonoFontFamily
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (!transaction.rawSms.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Original SMS Message", color = MutedSilver, fontSize = 11.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(AbsoluteBlack)
                            .border(BorderStroke(1.dp, GlassBorderDefault), RoundedCornerShape(10.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = transaction.rawSms,
                            color = MutedSilver,
                            fontSize = 11.sp,
                            fontFamily = MonoFontFamily
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onReverseTransaction != null && transaction.status != "REVERSED" && transaction.transactionType != "REVERSAL") {
                        OutlinedButton(
                            onClick = { showReversalPrompt = true },
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RestrainedYellow),
                            border = BorderStroke(1.dp, RestrainedYellow.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Undo Transaction", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onToggleInternalTransfer(transaction.id)
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricIndigoLight),
                            border = BorderStroke(1.dp, ElectricIndigo.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (transaction.isInternalTransfer) "Unmark Transfer" else "Mark as Transfer", fontSize = 11.sp)
                        }

                        OutlinedButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RestrainedRed),
                            border = BorderStroke(1.dp, RestrainedRed.copy(alpha = 0.7f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete transaction", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Transaction?", color = SoftWhite) },
            text = {
                Text(
                    "Remove this entry permanently? Your calculated wallet balance will adjust automatically.",
                    color = MutedSilver,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(transaction.id)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RestrainedRed)
                ) {
                    Text("Delete", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = MutedSilver)
                }
            },
            containerColor = ObsidianDialogSurface
        )
    }

    if (showReversalPrompt && onReverseTransaction != null) {
        AlertDialog(
            onDismissRequest = { showReversalPrompt = false },
            title = { Text("Undo Transaction", color = SoftWhite) },
            text = {
                Column {
                    Text(
                        "Instead of erasing history, Echo Money will add an opposite adjustment entry so your wallet balances remain accurate.",
                        color = MutedSilver,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = reversalReason,
                        onValueChange = { reversalReason = it },
                        label = { Text("Reason (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = customTextFieldColors()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onReverseTransaction(transaction.id, reversalReason.ifBlank { "Manual correction" })
                        showReversalPrompt = false
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RestrainedYellow)
                ) {
                    Text("Undo & Record", color = AbsoluteBlack, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showReversalPrompt = false }) {
                    Text("Cancel", color = MutedSilver)
                }
            },
            containerColor = ObsidianDialogSurface
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(text = label, color = MutedSilver, fontSize = 11.sp)
        Text(text = value, color = SoftWhite, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun AddManualTransactionDialog(
    onDismiss: () -> Unit,
    onSave: (Transaction) -> Unit
) {
    var provider by remember { mutableStateOf("AIRTEL") }
    var type by remember { mutableStateOf("EXPENSE") }
    var amountText by remember { mutableStateOf("") }
    var feeText by remember { mutableStateOf("") }
    var levyText by remember { mutableStateOf("") }
    var recipientText by remember { mutableStateOf("") }
    var categoryText by remember { mutableStateOf("General") }
    var descText by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .clip(RoundedCornerShape(20.dp))
                .border(BorderStroke(1.dp, GlassBorderBrush), RoundedCornerShape(20.dp)),
            color = ObsidianBlack
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text("Add Transaction", color = SoftWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(14.dp))

                Text("Wallet / Account", color = MutedSilver, fontSize = 12.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("AIRTEL" to "Airtel", "MTN" to "MTN", "BANK" to "Bank", "CARD" to "Card").forEach { (code, label) ->
                        FilterChipItem(label = label, isSelected = provider == code, onClick = { provider = code })
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text("Transaction Type", color = MutedSilver, fontSize = 12.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "INCOME" to "Money In",
                        "EXPENSE" to "Money Out",
                        "CASH_WITHDRAWAL" to "Cash Out"
                    ).forEach { (code, label) ->
                        FilterChipItem(
                            label = label,
                            isSelected = type == code,
                            onClick = { type = code }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        errorMessage = null
                    },
                    label = { Text("Principal Amount (ZMW)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("manual_amount_input"),
                    colors = customTextFieldColors()
                )

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = feeText,
                        onValueChange = { feeText = it; errorMessage = null },
                        label = { Text("Fee (ZMW)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("manual_fee_input"),
                        colors = customTextFieldColors()
                    )
                    OutlinedTextField(
                        value = levyText,
                        onValueChange = { levyText = it; errorMessage = null },
                        label = { Text("Levy (ZMW)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("manual_levy_input"),
                        colors = customTextFieldColors()
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = recipientText,
                    onValueChange = { recipientText = it },
                    label = { Text(if (type == "INCOME") "Received From" else "Paid To / Shop") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = customTextFieldColors()
                )

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = categoryText,
                    onValueChange = { categoryText = it },
                    label = { Text("Category") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = customTextFieldColors()
                )

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = descText,
                    onValueChange = { descText = it },
                    label = { Text("Notes (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = customTextFieldColors()
                )

                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(errorMessage!!, color = RestrainedRed, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }

                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        border = BorderStroke(1.dp, GlassBorderDefault),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Cancel", color = MutedSilver)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val amountMinor = parseAmountToMinor(amountText)
                            val feeMinor = if (feeText.isBlank()) 0L else parseAmountToMinor(feeText)
                            val levyMinor = if (levyText.isBlank()) 0L else parseAmountToMinor(levyText)
                            if (amountMinor == null || amountMinor <= 0L) {
                                errorMessage = "Please enter an amount greater than 0."
                            } else if (feeMinor == null || feeMinor < 0L || levyMinor == null || levyMinor < 0L) {
                                errorMessage = "Fee and levy must be valid amounts."
                            } else {
                                val resolvedType = when (type) {
                                    "INCOME" -> "INCOMING_TRANSFER"
                                    "EXPENSE" -> if (provider == "CARD") "CARD_PAYMENT" else "OUTGOING_TRANSFER"
                                    else -> if (provider == "BANK" || provider == "CARD") "ATM_WITHDRAWAL" else type
                                }
                                val resolvedDirection = if (type == "INCOME") "CREDIT" else "DEBIT"
                                val totalCharges = feeMinor + levyMinor
                                val totalDed = if (resolvedDirection == "DEBIT") amountMinor + totalCharges else 0L
                                val netCred = if (resolvedDirection == "CREDIT") (amountMinor - totalCharges).coerceAtLeast(0L) else 0L
                                val txn = Transaction(
                                    provider = provider,
                                    transactionType = resolvedType,
                                    direction = resolvedDirection,
                                    amountMinor = amountMinor,
                                    feeMinor = feeMinor,
                                    levyMinor = levyMinor,
                                    totalDeductionMinor = totalDed,
                                    netCreditMinor = netCred,
                                    categoryName = categoryText.ifBlank { if (type == "CASH_WITHDRAWAL") "Cash Withdrawal" else "General" },
                                    recipient = if (type != "INCOME") recipientText.ifBlank { null } else null,
                                    sender = if (type == "INCOME") recipientText.ifBlank { null } else null,
                                    description = descText.ifBlank { null },
                                    transactionDate = System.currentTimeMillis(),
                                    reconciliationStatus = ReconciliationStatus.CALCULATED,
                                    source = TransactionSource.MANUAL
                                )
                                onSave(txn)
                                onDismiss()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricIndigo),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("save_manual_txn_button")
                    ) {
                        Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun parseAmountToMinor(raw: String): Long? {
    val cleaned = raw
        .replace(",", "")
        .replace("ZMW", "", ignoreCase = true)
        .replace("ZMK", "", ignoreCase = true)
        .replace("K", "", ignoreCase = true)
        .trim()
    if (cleaned.isBlank()) return null
    return try {
        BigDecimal(cleaned)
            .multiply(BigDecimal(100))
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    } catch (_: Exception) {
        null
    }
}

private fun parseAmountInput(raw: String): Double? {
    return parseAmountToMinor(raw)?.let { Money.toZmw(it) }
}

@Composable
fun ReconcileDialog(
    provider: String,
    currentOpeningBalance: Double,
    currentReported: Double,
    currentCalculated: Double,
    hasReportedSmsBalance: Boolean = true,
    integrity: WalletIntegrityReport? = null,
    auditResult: WalletSequenceAuditResult? = null,
    onDismiss: () -> Unit,
    onSaveOpeningBalance: (Double) -> Unit,
    onReconcile: (Double) -> Unit,
    onReconcileWithReason: ((Double, String) -> Unit)? = null,
    onQuickSyncToSms: (() -> Unit)? = null
) {
    val openingMinor = integrity?.openingBalanceMinor ?: Money.fromZmw(currentOpeningBalance)
    val netTransactionsMinor = integrity?.netMovementMinor
        ?: (Money.fromZmw(currentCalculated) - openingMinor)
    val calculatedMinor = integrity?.calculatedBalanceMinor ?: Money.fromZmw(currentCalculated)
    val reportedMinor = integrity?.lastReportedBalanceMinor
        ?: if (hasReportedSmsBalance) Money.fromZmw(currentReported) else null
    val netTransactions = Money.toZmw(netTransactionsMinor)

    var openingInput by remember(provider, openingMinor) {
        mutableStateOf(if (openingMinor != 0L) "%.2f".format(Locale.ENGLISH, Money.toZmw(openingMinor)) else "")
    }
    var targetInput by remember(provider, reportedMinor, calculatedMinor, hasReportedSmsBalance) {
        when {
            reportedMinor != null -> mutableStateOf("%.2f".format(Locale.ENGLISH, Money.toZmw(reportedMinor)))
            calculatedMinor != 0L -> mutableStateOf("%.2f".format(Locale.ENGLISH, Money.toZmw(calculatedMinor)))
            else -> mutableStateOf("")
        }
    }
    var adjustmentReason by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val parsedOpeningMinor = parseAmountToMinor(openingInput)
    val parsedTargetMinor = parseAmountToMinor(targetInput)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .clip(RoundedCornerShape(20.dp))
                .border(BorderStroke(1.dp, GlassBorderBrush), RoundedCornerShape(20.dp)),
            color = ObsidianBlack
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Update $provider Balance", color = SoftWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    ReconciliationStatusBadge(
                        status = auditResult?.walletStatus
                            ?: if (!hasReportedSmsBalance) WalletReconciliationStatus.UNRECONCILED else if (calculatedMinor == reportedMinor) WalletReconciliationStatus.VERIFIED else WalletReconciliationStatus.DISCREPANCY
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))

                // Clear Balance Formula Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianGlassChip)
                        .border(BorderStroke(1.dp, GlassBorderDefault), RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        BalanceSummaryLine("Starting Balance", Money.toZmw(openingMinor))
                        if (integrity != null) {
                            BalanceSummaryLine("+ Money In", Money.toZmw(integrity.totalCreditsMinor))
                            BalanceSummaryLine("- Money Out", Money.toZmw(-integrity.totalDebitsMinor))
                            if (integrity.totalFeesMinor > 0L) {
                                BalanceSummaryLine("- Fees", Money.toZmw(-integrity.totalFeesMinor))
                            }
                        } else {
                            BalanceSummaryLine(
                                label = "Recorded Net (In - Out)",
                                amount = netTransactions,
                                signed = true
                            )
                        }
                        BalanceSummaryLine("= Calculated Current", Money.toZmw(calculatedMinor), highlight = true)
                        if (reportedMinor != null) {
                            BalanceSummaryLine("Latest SMS Balance", Money.toZmw(reportedMinor))
                            val diffMinor = calculatedMinor - reportedMinor
                            if (diffMinor != 0L) {
                                BalanceSummaryLine(
                                    label = "Difference",
                                    amount = Money.toZmw(diffMinor),
                                    signed = true
                                )
                            }
                        }
                    }
                }

                // Chain Integrity & Quick-Match Diagnostics
                if (integrity != null && reportedMinor != null && integrity.discrepancyMinor != 0L) {
                    Spacer(modifier = Modifier.height(10.dp))
                    val chainClean = !integrity.hasChainGaps
                    val diagBorder = if (chainClean) ElectricIndigoLight else RestrainedYellow
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(diagBorder.copy(alpha = 0.12f))
                            .border(BorderStroke(1.dp, diagBorder.copy(alpha = 0.35f)), RoundedCornerShape(10.dp))
                            .padding(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val impliedOpening = integrity.impliedOpeningFromLatestSmsMinor
                            val candidateNote = auditResult?.candidateExplanations?.firstOrNull()
                            Text(
                                text = when {
                                    !candidateNote.isNullOrBlank() -> candidateNote
                                    integrity.hasChainGaps -> {
                                        val firstGap = integrity.chainBreaks.first()
                                        "${integrity.chainBreaks.size} SMS gap(s) found (${Money.format(firstGap.gapMinor)} before ${firstGap.currentReference ?: "a recent transaction"})."
                                    }
                                    impliedOpening != null -> {
                                        "Your ${integrity.postedTransactionCount} recorded SMS match sequentially with zero gaps. Implied starting balance: ${Money.format(impliedOpening)}."
                                    }
                                    else -> "Your ledger balance differs from your latest SMS."
                                },
                                color = SoftWhite,
                                fontSize = 11.sp,
                                lineHeight = 16.sp
                            )

                            if (onQuickSyncToSms != null) {
                                Button(
                                    onClick = {
                                        onQuickSyncToSms()
                                        onDismiss()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("dialog_sync_sms_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricIndigo),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = "Sync to Latest SMS Balance (${Money.formatShort(reportedMinor)})",
                                        color = SoftWhite,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Text("Option 1: Set Starting Balance", color = SoftWhite, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("Balance before your first recorded transaction in the app.", color = MutedSilver, fontSize = 11.sp)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = openingInput,
                    onValueChange = {
                        openingInput = it
                        errorMessage = null
                    },
                    label = { Text("Starting Balance (ZMW)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = customTextFieldColors()
                )
                val suggestedOpen = integrity?.impliedOpeningFromLatestSmsMinor
                if (suggestedOpen != null && integrity.discrepancyMinor != 0L && parsedOpeningMinor != suggestedOpen) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            openingInput = "%.2f".format(Locale.ENGLISH, Money.toZmw(suggestedOpen))
                            errorMessage = null
                        },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        border = BorderStroke(1.dp, ElectricIndigoLight.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "Use Suggested Starting Balance (${Money.formatShort(suggestedOpen)})",
                            color = ElectricIndigoLight,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                if (parsedOpeningMinor != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Current Balance will be: ${Money.format(parsedOpeningMinor + netTransactionsMinor)}",
                        color = ElectricIndigoLight,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        val bal = parseAmountInput(openingInput)
                        if (bal == null) {
                            errorMessage = "Please enter a valid starting balance."
                        } else {
                            onSaveOpeningBalance(bal)
                            onDismiss()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricIndigo)
                ) {
                    Text("Save Starting Balance", fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(20.dp))
                Text("Option 2: Enter Your Current Balance", color = SoftWhite, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("Sets your starting balance automatically so Current & Calculated match exactly.", color = MutedSilver, fontSize = 11.sp)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = targetInput,
                    onValueChange = {
                        targetInput = it
                        errorMessage = null
                    },
                    label = { Text("Current Wallet Balance (ZMW)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = customTextFieldColors()
                )
                if (parsedTargetMinor != null) {
                    val impliedOpeningMinor = parsedTargetMinor - netTransactionsMinor
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Starting Balance will adjust to: ${Money.format(impliedOpeningMinor)}",
                        color = if (impliedOpeningMinor < 0L) RestrainedYellow else RestrainedGreen,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = adjustmentReason,
                    onValueChange = { adjustmentReason = it },
                    label = { Text("Adjustment Reason (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("reconcile_reason_input"),
                    colors = customTextFieldColors()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        val bal = parseAmountInput(targetInput)
                        if (bal == null || bal < 0.0) {
                            errorMessage = "Please enter a valid current balance."
                        } else {
                            val cleanReason = adjustmentReason.ifBlank { "Manual wallet reconciliation to confirmed balance" }
                            if (onReconcileWithReason != null) {
                                onReconcileWithReason(bal, cleanReason)
                            } else {
                                onReconcile(bal)
                            }
                            onDismiss()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RestrainedGreen),
                    border = BorderStroke(1.dp, RestrainedGreen)
                ) {
                    Text("Match Current Balance", fontWeight = FontWeight.Bold)
                }

                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(errorMessage!!, color = RestrainedRed, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                    border = BorderStroke(1.dp, GlassBorderDefault)
                ) {
                    Text("Close", color = MutedSilver)
                }
            }
        }
    }
}

@Composable
private fun BalanceSummaryLine(
    label: String,
    amount: Double,
    signed: Boolean = false,
    highlight: Boolean = false
) {
    val formatted = when {
        signed && amount > 0 -> "+ ZMW ${"%,.2f".format(amount)}"
        signed && amount < 0 -> "- ZMW ${"%,.2f".format(kotlin.math.abs(amount))}"
        amount < 0 -> "- ZMW ${"%,.2f".format(kotlin.math.abs(amount))}"
        else -> "ZMW ${"%,.2f".format(amount)}"
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = if (highlight) SoftWhite else MutedSilver,
            fontSize = 11.sp,
            fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Normal
        )
        Text(
            text = formatted,
            color = when {
                highlight -> ElectricIndigoLight
                signed && amount > 0 -> RestrainedGreen
                signed && amount < 0 -> RestrainedRed
                else -> SoftWhite
            },
            fontFamily = MonoFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun SmsTestLabDialog(
    onDismiss: () -> Unit,
    onRunAllFixtures: () -> Unit,
    onRunFixture: ((com.example.ui.viewmodel.TestFixture) -> Unit)? = null,
    onSimulateCustom: (String, String) -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) }
    var customSender by remember { mutableStateOf("AirtelMoney") }
    var customBody by remember { mutableStateOf("") }
    var testResult by remember { mutableStateOf<String?>(null) }
    val fixtures = com.example.ui.viewmodel.MASTER_TEST_FIXTURES

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .border(BorderStroke(1.dp, GlassBorderBrush), RoundedCornerShape(20.dp)),
            color = ObsidianBlack
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("SMS Test Simulator", color = SoftWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("18 Real Zambian SMS Examples", color = ElectricIndigoLight, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = MutedSilver)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = {
                        onRunAllFixtures()
                        testResult = "Ran all 18 sample SMS messages and updated balances."
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricIndigo),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Run All 18 Sample Messages", fontWeight = FontWeight.Bold)
                }

                if (testResult != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(AbsoluteBlack)
                            .border(BorderStroke(1.dp, GlassBorderDefault), RoundedCornerShape(10.dp))
                            .padding(10.dp)
                    ) {
                        Text(testResult!!, color = RestrainedGreen, fontSize = 11.sp)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChipItem(
                        label = "Samples (${fixtures.size})",
                        isSelected = selectedTab == 0,
                        onClick = { selectedTab = 0 }
                    )
                    FilterChipItem(
                        label = "Paste Custom SMS",
                        isSelected = selectedTab == 1,
                        onClick = { selectedTab = 1 }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (selectedTab == 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        fixtures.forEach { fixture ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ObsidianGlassChip)
                                    .border(BorderStroke(1.dp, GlassBorderDefault), RoundedCornerShape(12.dp))
                                    .padding(10.dp)
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            ProviderBadge(provider = if (fixture.sender.contains("MTN", ignoreCase = true)) "MTN" else "AIRTEL")
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(ElectricIndigo.copy(alpha = 0.2f))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(fixture.tag, color = ElectricIndigoLight, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }

                                        Button(
                                            onClick = {
                                                if (onRunFixture != null) {
                                                    onRunFixture(fixture)
                                                } else {
                                                    onSimulateCustom(fixture.sender, fixture.body)
                                                }
                                                testResult = "Tested: ${fixture.title}"
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0x4D087F80), contentColor = SoftWhite),
                                            border = BorderStroke(1.dp, ElectricIndigoLight.copy(alpha = 0.5f)),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text("Run", color = SoftWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(fixture.title, color = SoftWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = fixture.body,
                                        color = MutedSilver,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Column {
                        Text("Test a Custom SMS Message", color = SoftWhite, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("AirtelMoney", "MTNMoMo", "ZanacoBank", "CardAlert").forEach { s ->
                                FilterChipItem(label = s, isSelected = customSender == s, onClick = { customSender = s })
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = customBody,
                            onValueChange = { customBody = it },
                            placeholder = { Text("Paste mobile money SMS text here...", color = MutedSilver, fontSize = 12.sp) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp),
                            colors = customTextFieldColors()
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                if (customBody.isNotBlank()) {
                                    onSimulateCustom(customSender, customBody)
                                    testResult = "Message tested and saved."
                                } else {
                                    testResult = "Please paste an SMS message first."
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = ObsidianGlassCard),
                            border = BorderStroke(1.dp, GlassBorderDefault),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Test & Save SMS", color = SoftWhite)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SetPinDialog(
    onDismiss: () -> Unit,
    onSavePin: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .border(BorderStroke(1.dp, GlassBorderBrush), RoundedCornerShape(20.dp)),
            color = ObsidianBlack
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("Set 4-Digit PIN", color = SoftWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Text("Protect your app with a 4-digit passcode.", color = MutedSilver, fontSize = 12.sp)

                Spacer(modifier = Modifier.height(16.dp))
                OutlinedTextField(
                    value = pin,
                    onValueChange = {
                        if (it.length <= 4 && it.all { char -> char.isDigit() }) {
                            pin = it
                            errorText = null
                        }
                    },
                    label = { Text("Enter 4-digit PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = customTextFieldColors()
                )

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = {
                        if (it.length <= 4 && it.all { char -> char.isDigit() }) {
                            confirmPin = it
                            errorText = null
                        }
                    },
                    label = { Text("Confirm PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = customTextFieldColors()
                )

                if (errorText != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(errorText!!, color = RestrainedRed, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }

                Spacer(modifier = Modifier.height(18.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    OutlinedButton(
                        onClick = onDismiss,
                        border = BorderStroke(1.dp, GlassBorderDefault),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Cancel", color = MutedSilver)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (pin.length != 4) {
                                errorText = "PIN must be 4 digits."
                            } else if (pin != confirmPin) {
                                errorText = "PINs do not match."
                            } else {
                                onSavePin(pin)
                                onDismiss()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricIndigo, contentColor = SoftWhite),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Save PIN", color = SoftWhite, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun SmsPermissionHelpDialog(
    onDismiss: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .border(BorderStroke(1.dp, GlassBorderBrush), RoundedCornerShape(20.dp)),
            color = ObsidianBlack
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Enable SMS Access",
                        color = SoftWhite,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = MutedSilver)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Android 13+ phones automatically block SMS permissions for apps installed outside Google Play (Restricted Settings), even when signed.",
                    color = MutedSilver,
                    fontSize = 12.sp
                )

                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianGlassCard)
                        .border(BorderStroke(1.dp, GlassBorderDefault), RoundedCornerShape(12.dp))
                        .padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "How to allow SMS on Android 13 / 14 / 15+:",
                            color = ElectricIndigoLight,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text("1. Tap Open App Settings below.", color = SoftWhite, fontSize = 12.sp)
                        Text(
                            "2. Tap the 3-dot menu (⋮) in the top-right corner of App Info and choose \"Allow restricted settings\" (if available).",
                            color = SoftWhite,
                            fontSize = 12.sp
                        )
                        Text("3. Open Permissions → SMS → select Allow, then return here.", color = SoftWhite, fontSize = 12.sp)
                        Text(
                            "Tip: You can also import CSV statements or paste SMS in Settings if your device restricts SMS.",
                            color = MutedSilver,
                            fontSize = 11.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = {
                        onDismiss()
                        onOpenAppSettings()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("open_sms_app_settings_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricIndigo,
                        contentColor = SoftWhite
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Open App Settings", fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("dismiss_sms_help_button"),
                    border = BorderStroke(1.dp, GlassBorderDefault),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Not Now", color = MutedSilver)
                }
            }
        }
    }
}

@Composable
fun customTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = SoftWhite,
    unfocusedTextColor = SoftWhite,
    focusedContainerColor = Color(0x660B2940),
    unfocusedContainerColor = Color(0x66030A12),
    focusedBorderColor = ElectricIndigoLight,
    unfocusedBorderColor = GlassBorderDefault,
    focusedLabelColor = ElectricIndigoLight,
    unfocusedLabelColor = MutedSilver
)
