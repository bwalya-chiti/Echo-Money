package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.accounting.WalletIntegrityReport
import com.example.data.accounting.WalletSequenceAuditResult
import com.example.data.model.Money
import com.example.data.model.WalletReconciliationStatus
import com.example.ui.components.AtmosphericGlassBackground
import com.example.ui.components.GlassBox
import com.example.ui.components.ProviderBadge
import com.example.ui.components.ReconciliationStatusBadge
import com.example.ui.components.ScreenHeader
import com.example.ui.theme.AirtelRed
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.ElectricIndigo
import com.example.ui.theme.ElectricIndigoLight
import com.example.ui.theme.ElectricTurquoise
import com.example.ui.theme.GlassBorderDefault
import com.example.ui.theme.GlassBorderTop
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.MtnYellow
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.ObsidianHeroGradient
import com.example.ui.theme.ObsidianTrack
import com.example.ui.theme.OceanAzure
import com.example.ui.theme.RestrainedGreen
import com.example.ui.theme.RestrainedRed
import com.example.ui.theme.RestrainedYellow
import com.example.ui.theme.SoftWhite
import com.example.ui.theme.SubtleGrey
import com.example.ui.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun AccountsScreen(
    state: UiState,
    isBalancesHidden: Boolean = false,
    onOpenReconcile: (String) -> Unit,
    onQuickMatchSms: (String) -> Unit = {}
) {
    val sdf = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.ENGLISH)

    AtmosphericGlassBackground {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("accounts_screen"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                ScreenHeader(
                    titleLeading = "YOUR",
                    titleAccent = "WALLETS",
                    subtitle = "Compare provider balances with your calculated ledger"
                )
            }

            // Asset Allocation Overview Card
            item {
                val aBal = state.metrics.airtelCalculatedBalance.coerceAtLeast(0.0)
                val mBal = state.metrics.mtnCalculatedBalance.coerceAtLeast(0.0)
                val bBal = if (state.metrics.hasBankActivity) state.metrics.bankCalculatedBalance.coerceAtLeast(0.0) else 0.0
                val cBal = if (state.metrics.hasCardActivity) state.metrics.cardCalculatedBalance.coerceAtLeast(0.0) else 0.0
                val totalPositive = aBal + mBal + bBal + cBal
                val sum = totalPositive.coerceAtLeast(1.0)

                GlassBox(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    borderBrush = Brush.verticalGradient(listOf(GlassBorderTop, ElectricIndigo.copy(alpha = 0.35f))),
                    backgroundBrush = ObsidianHeroGradient
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "TOTAL RECONCILED BALANCES",
                                color = MutedSilver,
                                style = MaterialTheme.typography.labelMedium,
                                letterSpacing = 0.8.sp
                            )
                            Text(
                                text = if (isBalancesHidden) "ZMW ••••••" else "ZMW ${"%,.2f".format(state.metrics.combinedBalance)}",
                                color = SoftWhite,
                                fontFamily = MonoFontFamily,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(ObsidianTrack),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (aBal > 0) Box(modifier = Modifier.weight((aBal / sum).toFloat()).fillMaxSize().background(AirtelRed))
                            if (mBal > 0) Box(modifier = Modifier.weight((mBal / sum).toFloat()).fillMaxSize().background(MtnYellow))
                            if (bBal > 0) Box(modifier = Modifier.weight((bBal / sum).toFloat()).fillMaxSize().background(OceanAzure))
                            if (cBal > 0) Box(modifier = Modifier.weight((cBal / sum).toFloat()).fillMaxSize().background(ElectricTurquoise))
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        val airtelShare = if (totalPositive > 0.0) ((aBal / totalPositive) * 100.0).roundToInt().coerceIn(0, 100) else 0
                        val mtnShare = if (totalPositive > 0.0) ((mBal / totalPositive) * 100.0).roundToInt().coerceIn(0, 100) else 0
                        val bankShare = if (totalPositive > 0.0 && bBal > 0.0) ((bBal / totalPositive) * 100.0).roundToInt().coerceIn(0, 100) else 0
                        val cardShare = if (totalPositive > 0.0 && cBal > 0.0) ((cBal / totalPositive) * 100.0).roundToInt().coerceIn(0, 100) else 0
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            AllocationShareDot("Airtel", airtelShare, AirtelRed)
                            AllocationShareDot("MTN", mtnShare, MtnYellow)
                            if (state.metrics.hasBankActivity) AllocationShareDot("Bank", bankShare, OceanAzure)
                            if (state.metrics.hasCardActivity) AllocationShareDot("Card", cardShare, ElectricTurquoise)
                        }
                    }
                }
            }

            // Airtel Money Glass Card
            item {
                val airtelAcc = state.accounts.find { it.provider.equals("AIRTEL", ignoreCase = true) }
                val audit = state.walletSequenceAudits["AIRTEL"]
                AccountGlassReconciliationCard(
                    provider = "AIRTEL",
                    accountName = "Airtel Money Zambia",
                    brandColor = AirtelRed,
                    openingBalance = airtelAcc?.openingBalance ?: 0.0,
                    reportedBalance = state.metrics.airtelReportedBalance,
                    calculatedBalance = state.metrics.airtelCalculatedBalance,
                    diffMinor = state.metrics.airtelReconciliationDiffMinor,
                    hasReportedSms = airtelAcc?.lastReportedBalanceMinor != null,
                    walletStatus = audit?.walletStatus ?: airtelAcc?.reconciliationStatus ?: WalletReconciliationStatus.UNRECONCILED,
                    lastUpdate = (audit?.lastBalanceUpdate ?: airtelAcc?.lastBalanceUpdate)?.let { sdf.format(Date(it)) },
                    integrity = state.metrics.airtelIntegrity,
                    auditResult = audit,
                    hideAmount = isBalancesHidden,
                    onReconcile = { onOpenReconcile("AIRTEL") },
                    onQuickMatchSms = { onQuickMatchSms("AIRTEL") }
                )
            }

            // MTN MoMo Glass Card
            item {
                val mtnAcc = state.accounts.find { it.provider.equals("MTN", ignoreCase = true) }
                val audit = state.walletSequenceAudits["MTN"]
                AccountGlassReconciliationCard(
                    provider = "MTN",
                    accountName = "MTN MoMo Zambia",
                    brandColor = MtnYellow,
                    openingBalance = mtnAcc?.openingBalance ?: 0.0,
                    reportedBalance = state.metrics.mtnReportedBalance,
                    calculatedBalance = state.metrics.mtnCalculatedBalance,
                    diffMinor = state.metrics.mtnReconciliationDiffMinor,
                    hasReportedSms = mtnAcc?.lastReportedBalanceMinor != null,
                    walletStatus = audit?.walletStatus ?: mtnAcc?.reconciliationStatus ?: WalletReconciliationStatus.UNRECONCILED,
                    lastUpdate = (audit?.lastBalanceUpdate ?: mtnAcc?.lastBalanceUpdate)?.let { sdf.format(Date(it)) },
                    integrity = state.metrics.mtnIntegrity,
                    auditResult = audit,
                    hideAmount = isBalancesHidden,
                    onReconcile = { onOpenReconcile("MTN") },
                    onQuickMatchSms = { onQuickMatchSms("MTN") }
                )
            }

            if (state.metrics.hasBankActivity) {
                item {
                    val bankAcc = state.accounts.find { it.provider.equals("BANK", ignoreCase = true) }
                    val audit = state.walletSequenceAudits["BANK"]
                    AccountGlassReconciliationCard(
                        provider = "BANK",
                        accountName = bankAcc?.accountName ?: "Bank Account",
                        brandColor = OceanAzure,
                        openingBalance = bankAcc?.openingBalance ?: 0.0,
                        reportedBalance = state.metrics.bankReportedBalance,
                        calculatedBalance = state.metrics.bankCalculatedBalance,
                        diffMinor = state.metrics.bankReconciliationDiffMinor,
                        hasReportedSms = bankAcc?.lastReportedBalanceMinor != null,
                        walletStatus = audit?.walletStatus ?: bankAcc?.reconciliationStatus ?: WalletReconciliationStatus.UNRECONCILED,
                        lastUpdate = (audit?.lastBalanceUpdate ?: bankAcc?.lastBalanceUpdate)?.let { sdf.format(Date(it)) },
                        integrity = state.metrics.bankIntegrity,
                        auditResult = audit,
                        hideAmount = isBalancesHidden,
                        onReconcile = { onOpenReconcile("BANK") },
                        onQuickMatchSms = { onQuickMatchSms("BANK") }
                    )
                }
            }

            if (state.metrics.hasCardActivity) {
                item {
                    val cardAcc = state.accounts.find { it.provider.equals("CARD", ignoreCase = true) }
                    val audit = state.walletSequenceAudits["CARD"]
                    AccountGlassReconciliationCard(
                        provider = "CARD",
                        accountName = cardAcc?.accountName ?: "Debit / Credit Card",
                        brandColor = ElectricTurquoise,
                        openingBalance = cardAcc?.openingBalance ?: 0.0,
                        reportedBalance = state.metrics.cardReportedBalance,
                        calculatedBalance = state.metrics.cardCalculatedBalance,
                        diffMinor = state.metrics.cardReconciliationDiffMinor,
                        hasReportedSms = cardAcc?.lastReportedBalanceMinor != null,
                        walletStatus = audit?.walletStatus ?: cardAcc?.reconciliationStatus ?: WalletReconciliationStatus.UNRECONCILED,
                        lastUpdate = (audit?.lastBalanceUpdate ?: cardAcc?.lastBalanceUpdate)?.let { sdf.format(Date(it)) },
                        integrity = state.metrics.cardIntegrity,
                        auditResult = audit,
                        hideAmount = isBalancesHidden,
                        onReconcile = { onOpenReconcile("CARD") },
                        onQuickMatchSms = { onQuickMatchSms("CARD") }
                    )
                }
            }

            if (!state.metrics.hasBankActivity || !state.metrics.hasCardActivity) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!state.metrics.hasBankActivity) {
                            OutlinedButton(
                                onClick = { onOpenReconcile("BANK") },
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("setup_bank_wallet_button"),
                                border = BorderStroke(1.dp, OceanAzure.copy(alpha = 0.45f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = OceanAzure),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Add Bank Balance", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (!state.metrics.hasCardActivity) {
                            OutlinedButton(
                                onClick = { onOpenReconcile("CARD") },
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("setup_card_wallet_button"),
                                border = BorderStroke(1.dp, ElectricTurquoise.copy(alpha = 0.45f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricTurquoise),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Add Card Balance", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Educational Glass Guide Card
            item {
                GlassBox(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    borderBrush = Brush.verticalGradient(listOf(GlassBorderTop, ElectricIndigo.copy(alpha = 0.3f)))
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = ElectricIndigoLight, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Why Balances Might Differ", color = SoftWhite, style = MaterialTheme.typography.titleSmall)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                "• Confirmed Balance: Updated from your newest SMS or bank/card statement.\n" +
                                "• Calculated Balance: Starting balance plus credits minus principal + all fees, levies, interest & penalties.\n" +
                                "• Discrepancy: Flagged whenever fees conflict, an SMS is missing, or charges are unexplained.",
                                color = MutedSilver,
                                style = MaterialTheme.typography.bodySmall,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AllocationShareDot(label: String, pct: Int, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = "$label $pct%",
            color = MutedSilver,
            fontFamily = MonoFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun AccountGlassReconciliationCard(
    provider: String,
    accountName: String,
    brandColor: Color,
    openingBalance: Double,
    reportedBalance: Double,
    calculatedBalance: Double,
    diffMinor: Long,
    hasReportedSms: Boolean,
    walletStatus: String,
    lastUpdate: String?,
    integrity: WalletIntegrityReport? = null,
    auditResult: WalletSequenceAuditResult? = null,
    hideAmount: Boolean = false,
    onReconcile: () -> Unit,
    onQuickMatchSms: () -> Unit = {}
) {
    val diff = Money.toZmw(diffMinor)
    val isBalanced = (!hasReportedSms || diffMinor == 0L) && walletStatus != WalletReconciliationStatus.DISCREPANCY
    val netMovement = calculatedBalance - openingBalance

    GlassBox(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        borderBrush = Brush.verticalGradient(
            listOf(brandColor.copy(alpha = 0.6f), GlassBorderDefault)
        )
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    ProviderBadge(provider = provider)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = accountName,
                            color = SoftWhite,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (lastUpdate != null) {
                            Text("Last balance update: $lastUpdate", color = SubtleGrey, fontSize = 10.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))
                ReconciliationStatusBadge(status = walletStatus)
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Confirmed Balance",
                        color = SubtleGrey,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = when {
                            hideAmount -> "ZMW ••••"
                            !hasReportedSms -> "Not confirmed"
                            else -> "ZMW ${"%,.2f".format(reportedBalance)}"
                        },
                        color = if (hasReportedSms) SoftWhite else MutedSilver,
                        fontFamily = MonoFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Calculated Balance",
                        color = SubtleGrey,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (hideAmount) "ZMW ••••" else "ZMW ${"%,.2f".format(calculatedBalance)}",
                        color = SoftWhite,
                        fontFamily = MonoFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val netStr = if (netMovement >= 0) "+K ${"%,.2f".format(netMovement)}" else "-K ${"%,.2f".format(abs(netMovement))}"
                Text(
                    text = if (hideAmount) "Starting: ZMW ••••" else "Start: K ${"%,.2f".format(openingBalance)} • Net: $netStr",
                    color = SubtleGrey,
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (diffMinor != 0L) {
                    Text(
                        text = if (hideAmount) "Diff: ••••" else "Diff: ZMW ${"%,.2f".format(diff)}",
                        color = RestrainedRed,
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (!isBalanced && !hideAmount) {
                val candidateExplanations = auditResult?.candidateExplanations.orEmpty()
                val diagnosticText = when {
                    candidateExplanations.isNotEmpty() -> candidateExplanations.joinToString("\n• ", prefix = "• ")
                    integrity?.hasChainGaps == true -> {
                        val gapCount = integrity.chainBreaks.size
                        val firstGap = integrity.chainBreaks.first()
                        "$gapCount gap${if (gapCount == 1) "" else "s"} in SMS history (e.g. ${Money.format(firstGap.gapMinor)} before ${firstGap.currentReference ?: "recent txn"})."
                    }
                    integrity?.impliedOpeningFromLatestSmsMinor != null -> {
                        "All ${integrity.postedTransactionCount} recorded SMS match sequentially. Set starting balance to ${Money.format(integrity.impliedOpeningFromLatestSmsMinor)} or sync below."
                    }
                    else -> null
                }
                if (diagnosticText != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    val isChainClean = integrity?.hasChainGaps != true && candidateExplanations.isEmpty()
                    val noteColor = if (isChainClean) ElectricIndigoLight else RestrainedYellow
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(noteColor.copy(alpha = 0.12f))
                            .border(1.dp, noteColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isChainClean) Icons.Default.Info else Icons.Default.Warning,
                            contentDescription = null,
                            tint = noteColor,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = diagnosticText,
                            color = SoftWhite,
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (diffMinor != 0L && hasReportedSms) {
                Button(
                    onClick = onQuickMatchSms,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("sync_sms_button_${provider.lowercase()}"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricIndigo,
                        contentColor = SoftWhite
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (hideAmount) "Sync to Latest SMS Balance" else "Sync to SMS Balance (${Money.formatShort(Money.fromZmw(reportedBalance))})",
                        fontFamily = DisplayFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            OutlinedButton(
                onClick = onReconcile,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("reconcile_button_${provider.lowercase()}"),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricIndigoLight),
                border = BorderStroke(1.dp, ElectricIndigo.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Update $provider Balance",
                    fontFamily = DisplayFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
