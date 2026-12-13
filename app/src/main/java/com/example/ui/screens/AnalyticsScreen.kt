package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.accounting.CostOfMoneyPeriodFilter
import com.example.data.accounting.CostOfMoneySummary
import com.example.data.model.Money
import com.example.data.model.Transaction
import com.example.ui.components.AtmosphericGlassBackground
import com.example.ui.components.BarStackMode
import com.example.ui.components.FilterChipItem
import com.example.ui.components.GlassBox
import com.example.ui.components.MetricTile
import com.example.ui.components.ScreenHeader
import com.example.ui.components.SpendingBarChartCard
import com.example.ui.components.SpendingGranularity
import com.example.ui.components.SpendingPatternsDashboardView
import com.example.ui.components.buildSpendingBuckets
import com.example.ui.components.filterMobileMoneySpending
import com.example.ui.dialogs.customTextFieldColors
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
import com.example.ui.theme.ObsidianDialogSurface
import com.example.ui.theme.ObsidianDivider
import com.example.ui.theme.ObsidianGlassChip
import com.example.ui.theme.ObsidianTrack
import com.example.ui.theme.OceanAzure
import com.example.ui.theme.RestrainedRed
import com.example.ui.theme.RestrainedYellow
import com.example.ui.theme.SoftWhite
import com.example.ui.theme.SubtleGrey
import com.example.ui.viewmodel.FilterPeriod
import com.example.ui.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AnalyticsScreen(
    state: UiState,
    @Suppress("UNUSED_PARAMETER") onPeriodSelect: (FilterPeriod) -> Unit,
    onOpenSpendingBreakdown: () -> Unit = {},
    onSelectTransaction: (Transaction) -> Unit = {},
    onCostOfMoneyPeriodChange: (CostOfMoneyPeriodFilter, Long?, Long?) -> Unit = { _, _, _ -> }
) {
    var granularity by remember { mutableStateOf(SpendingGranularity.DAYS) }
    var stackMode by remember { mutableStateOf(BarStackMode.BY_WALLET) }
    var selectedBucketIndex by remember(granularity) { mutableIntStateOf(-1) }
    var showCustomRangeDialog by remember { mutableStateOf(false) }

    val allSpending = remember(state.transactions) {
        filterMobileMoneySpending(state.transactions, "ALL")
    }
    val buckets = remember(allSpending, granularity) {
        buildSpendingBuckets(allSpending, granularity)
    }

    val airtelSpending = remember(allSpending) {
        Money.toZmw(allSpending.filter { it.provider.equals("AIRTEL", ignoreCase = true) }.sumOf { it.amountMinor })
    }
    val mtnSpending = remember(allSpending) {
        Money.toZmw(allSpending.filter { it.provider.equals("MTN", ignoreCase = true) }.sumOf { it.amountMinor })
    }
    val bankSpending = remember(allSpending) {
        Money.toZmw(allSpending.filter { it.provider.equals("BANK", ignoreCase = true) }.sumOf { it.amountMinor })
    }
    val cardSpending = remember(allSpending) {
        Money.toZmw(allSpending.filter { it.provider.equals("CARD", ignoreCase = true) }.sumOf { it.amountMinor })
    }

    AtmosphericGlassBackground {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("analytics_screen"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                ScreenHeader(
                    titleLeading = "SPENDING",
                    titleAccent = "TRENDS",
                    subtitle = "Analyze spending, channels, and the true cost of money"
                )
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile(
                        title = "Money In",
                        amount = state.metrics.periodIncome,
                        isPositive = true,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        title = "Money Out",
                        amount = state.metrics.periodExpenses,
                        isPositive = false,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Primary Days / Weeks / Months Interactive Bar Chart
            item {
                SpendingBarChartCard(
                    buckets = buckets,
                    granularity = granularity,
                    onGranularityChange = { granularity = it },
                    stackMode = stackMode,
                    onStackModeChange = { stackMode = it },
                    selectedBucketIndex = selectedBucketIndex,
                    onSelectBucketIndex = { selectedBucketIndex = it },
                    onExpandClick = onOpenSpendingBreakdown
                )
            }

            // THE COST OF MONEY Dedicated Analytics Card
            item {
                CostOfMoneyAnalyticsCard(
                    summary = state.costOfMoneySummary,
                    selectedPeriod = state.costOfMoneyPeriod,
                    onSelectPeriod = { period ->
                        if (period == CostOfMoneyPeriodFilter.CUSTOM) {
                            showCustomRangeDialog = true
                        } else {
                            onCostOfMoneyPeriodChange(period, null, null)
                        }
                    }
                )
            }

            // Wallet Outflow Distribution Card
            item {
                GlassBox(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text("Spending by Channel (All Time)", color = SoftWhite, style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(14.dp))
                        val totalWalletSpend = airtelSpending + mtnSpending + bankSpending + cardSpending
                        val sum = totalWalletSpend.coerceAtLeast(1.0)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(12.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(ObsidianTrack),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (airtelSpending > 0) Box(
                                modifier = Modifier
                                    .weight((airtelSpending / sum).toFloat())
                                    .fillMaxSize()
                                    .background(AirtelRed)
                            )
                            if (mtnSpending > 0) Box(
                                modifier = Modifier
                                    .weight((mtnSpending / sum).toFloat())
                                    .fillMaxSize()
                                    .background(MtnYellow)
                            )
                            if (bankSpending > 0) Box(
                                modifier = Modifier
                                    .weight((bankSpending / sum).toFloat())
                                    .fillMaxSize()
                                    .background(OceanAzure)
                            )
                            if (cardSpending > 0) Box(
                                modifier = Modifier
                                    .weight((cardSpending / sum).toFloat())
                                    .fillMaxSize()
                                    .background(ElectricTurquoise)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        val airtelPct = if (totalWalletSpend > 0.0) ((airtelSpending / totalWalletSpend) * 100.0).roundToInt().coerceIn(0, 100) else 0
                        val mtnPct = if (totalWalletSpend > 0.0) ((mtnSpending / totalWalletSpend) * 100.0).roundToInt().coerceIn(0, 100) else 0
                        val bankPct = if (totalWalletSpend > 0.0) ((bankSpending / totalWalletSpend) * 100.0).roundToInt().coerceIn(0, 100) else 0
                        val cardPct = if (totalWalletSpend > 0.0) ((cardSpending / totalWalletSpend) * 100.0).roundToInt().coerceIn(0, 100) else 0
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            CarrierStatItem("Airtel Money", airtelSpending, airtelPct, AirtelRed)
                            CarrierStatItem("MTN MoMo", mtnSpending, mtnPct, MtnYellow)
                            if (bankSpending > 0.0) CarrierStatItem("Bank", bankSpending, bankPct, OceanAzure)
                            if (cardSpending > 0.0) CarrierStatItem("Card", cardSpending, cardPct, ElectricTurquoise)
                        }
                    }
                }
            }

            // Interactive 30-Day Category Patterns View (Donut, Area Trend, Compare)
            item {
                SpendingPatternsDashboardView(
                    transactions = state.transactions,
                    onSelectTransaction = onSelectTransaction
                )
            }

            // Total Period Charges Summary Card
            item {
                GlassBox(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    borderBrush = Brush.verticalGradient(listOf(GlassBorderTop, RestrainedRed.copy(alpha = 0.35f)))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text("Period Fees, Levies & Interest", color = SoftWhite, style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "ZMW ${"%,.2f".format(state.metrics.periodFees)}",
                            color = RestrainedRed,
                            fontFamily = MonoFontFamily,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Includes Airtel Money, MTN MoMo, Bank, Card, Levies, Interest & Penalty charges for your active dashboard period.",
                            color = SubtleGrey,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }

    if (showCustomRangeDialog) {
        CostOfMoneyCustomRangeDialog(
            initialStartMs = state.costOfMoneyCustomStartMs,
            initialEndMs = state.costOfMoneyCustomEndMs,
            onDismiss = { showCustomRangeDialog = false },
            onApply = { startMs, endMs ->
                onCostOfMoneyPeriodChange(CostOfMoneyPeriodFilter.CUSTOM, startMs, endMs)
                showCustomRangeDialog = false
            }
        )
    }
}

@Composable
private fun CostOfMoneyAnalyticsCard(
    summary: CostOfMoneySummary,
    selectedPeriod: CostOfMoneyPeriodFilter,
    onSelectPeriod: (CostOfMoneyPeriodFilter) -> Unit
) {
    val sdf = remember { SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH) }
    val rangeLabel = "${sdf.format(Date(summary.startTimestamp))} – ${sdf.format(Date(summary.endTimestamp))}"

    GlassBox(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cost_of_money_card"),
        shape = RoundedCornerShape(22.dp),
        borderBrush = Brush.verticalGradient(listOf(GlassBorderTop, RestrainedRed.copy(alpha = 0.4f)))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "THE COST OF MONEY",
                        color = ElectricIndigoLight,
                        fontFamily = DisplayFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = rangeLabel,
                        color = SubtleGrey,
                        fontSize = 11.sp
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = Money.format(summary.totalCostOfMoneyMinor),
                        color = RestrainedRed,
                        fontFamily = MonoFontFamily,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.testTag("cost_of_money_total")
                    )
                    Text(
                        text = "${summary.contributingTransactionCount} charge txns",
                        color = MutedSilver,
                        fontSize = 10.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    CostOfMoneyPeriodFilter.DAY to "Day",
                    CostOfMoneyPeriodFilter.WEEK to "Week",
                    CostOfMoneyPeriodFilter.MONTH to "Month",
                    CostOfMoneyPeriodFilter.CUSTOM to "Custom"
                ).forEach { (period, label) ->
                    FilterChipItem(
                        label = label,
                        isSelected = selectedPeriod == period,
                        onClick = { onSelectPeriod(period) },
                        modifier = Modifier.testTag("cost_period_${period.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ObsidianGlassChip)
                    .border(1.dp, GlassBorderDefault, RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CostBreakdownRow("Airtel Money Charges", summary.airtelChargesMinor, AirtelRed)
                    CostBreakdownRow("MTN MoMo Charges", summary.mtnChargesMinor, MtnYellow)
                    CostBreakdownRow("Bank Charges", summary.bankChargesMinor, OceanAzure)
                    CostBreakdownRow("Card Fees", summary.cardFeesMinor, ElectricTurquoise)
                    CostBreakdownRow("Loan Interest", summary.loanInterestMinor, RestrainedYellow)
                    CostBreakdownRow("Loan Processing & Penalties", summary.loanProcessingAndPenaltiesMinor, RestrainedRed)
                    CostBreakdownRow("Government Levies & Taxes", summary.leviesAndTaxesMinor, MutedSilver)
                    CostBreakdownRow("Other Charges", summary.otherChargesMinor, SubtleGrey)
                    HorizontalDivider(color = ObsidianDivider)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Total Cost of Money",
                            color = SoftWhite,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = Money.format(summary.totalCostOfMoneyMinor),
                            color = RestrainedRed,
                            fontFamily = MonoFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CostBreakdownRow(label: String, amountMinor: Long, dotColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                color = if (amountMinor > 0L) SoftWhite else MutedSilver,
                fontSize = 12.sp,
                fontWeight = if (amountMinor > 0L) FontWeight.Medium else FontWeight.Normal
            )
        }
        Text(
            text = Money.format(amountMinor),
            color = if (amountMinor > 0L) SoftWhite else SubtleGrey,
            fontFamily = MonoFontFamily,
            fontSize = 12.sp,
            fontWeight = if (amountMinor > 0L) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun CostOfMoneyCustomRangeDialog(
    initialStartMs: Long?,
    initialEndMs: Long?,
    onDismiss: () -> Unit,
    onApply: (Long, Long) -> Unit
) {
    val sdf = remember { SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH) }
    val now = remember { System.currentTimeMillis() }
    var startText by remember {
        mutableStateOf(sdf.format(Date(initialStartMs ?: (now - 30L * 24 * 60 * 60 * 1000L))))
    }
    var endText by remember {
        mutableStateOf(sdf.format(Date(initialEndMs ?: now)))
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Cost of Money Range", color = SoftWhite) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Enter dates as YYYY-MM-DD or pick a quick window.",
                    color = MutedSilver,
                    fontSize = 12.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(7 to "7D", 30 to "30D", 90 to "90D").forEach { (days, label) ->
                        OutlinedButton(
                            onClick = {
                                val start = now - (days.toLong() * 24 * 60 * 60 * 1000L)
                                startText = sdf.format(Date(start))
                                endText = sdf.format(Date(now))
                                errorMsg = null
                            },
                            border = BorderStroke(1.dp, GlassBorderDefault),
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 42.dp)
                        ) {
                            Text(label, color = ElectricIndigoLight, fontSize = 11.sp)
                        }
                    }
                }
                OutlinedTextField(
                    value = startText,
                    onValueChange = { startText = it; errorMsg = null },
                    label = { Text("Start Date (YYYY-MM-DD)") },
                    singleLine = true,
                    colors = customTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = endText,
                    onValueChange = { endText = it; errorMsg = null },
                    label = { Text("End Date (YYYY-MM-DD)") },
                    singleLine = true,
                    colors = customTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(errorMsg!!, color = RestrainedRed, fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val startDate = runCatching { sdf.parse(startText.trim()) }.getOrNull()
                    val endDate = runCatching { sdf.parse(endText.trim()) }.getOrNull()
                    if (startDate == null || endDate == null) {
                        errorMsg = "Use YYYY-MM-DD format (e.g., 2026-11-01)."
                    } else {
                        val endOfDay = endDate.time + (24L * 60 * 60 * 1000L - 1L)
                        onApply(startDate.time, endOfDay)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricIndigo)
            ) {
                Text("Apply", color = SoftWhite, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel", color = MutedSilver)
            }
        },
        containerColor = ObsidianDialogSurface
    )
}

@Composable
private fun CarrierStatItem(label: String, amount: Double, pct: Int, color: Color) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(label, color = MutedSilver, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = "K ${"%,.0f".format(amount)} ($pct%)",
            color = SoftWhite,
            fontFamily = MonoFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
