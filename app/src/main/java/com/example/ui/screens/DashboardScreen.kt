package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Money
import com.example.data.model.Transaction
import com.example.ui.components.AtmosphericGlassBackground
import com.example.ui.components.EmptyStateGlassCard
import com.example.ui.components.FilterChipItem
import com.example.ui.components.GlassBox
import com.example.ui.components.MetricTile
import com.example.ui.components.MonthlySpendingSummaryCard
import com.example.ui.components.TransactionRowCard
import com.example.ui.theme.AirtelRed
import com.example.ui.theme.CashTeal
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.ElectricIndigo
import com.example.ui.theme.ElectricIndigoLight
import com.example.ui.theme.ElectricTurquoise
import com.example.ui.theme.GlassBorderDefault
import com.example.ui.theme.GlassBorderTop
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.MtnYellow
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.ObsidianGlassChip
import com.example.ui.theme.ObsidianHeroGradient
import com.example.ui.theme.ObsidianTrack
import com.example.ui.theme.OceanAzure
import com.example.ui.theme.RestrainedGreen
import com.example.ui.theme.RestrainedRed
import com.example.ui.theme.RestrainedYellow
import com.example.ui.theme.SoftWhite
import com.example.ui.theme.SubtleGrey
import com.example.ui.viewmodel.FilterPeriod
import com.example.ui.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun DashboardScreen(
    state: UiState,
    isBalancesHidden: Boolean,
    onToggleBalancesHidden: () -> Unit,
    onPeriodSelect: (FilterPeriod) -> Unit,
    onRequestSmsPermission: () -> Unit,
    onOpenAddManual: () -> Unit,
    onOpenReconcile: (String) -> Unit,
    onNavigateToAccounts: () -> Unit,
    onSelectTransaction: (Transaction) -> Unit,
    onNavigateToTransactions: () -> Unit,
    onOpenReviewCentre: () -> Unit = {},
    onOpenDailyStatement: () -> Unit = {},
    onOpenSpendingBreakdown: () -> Unit = {}
) {
    val sdf = SimpleDateFormat("dd MMM, HH:mm", Locale.ENGLISH)
    val reviewCount = state.reviewItems.size + state.discrepancies.size

    AtmosphericGlassBackground {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("dashboard_screen"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "ECHO",
                                color = SoftWhite,
                                fontFamily = DisplayFontFamily,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.2.sp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "MONEY",
                                color = ElectricIndigoLight,
                                fontFamily = DisplayFontFamily,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.2.sp
                            )
                        }
                        Text(
                            text = "Track. Monitor. Manage.",
                            color = MutedSilver,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = onToggleBalancesHidden,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .testTag("toggle_privacy_button")
                        ) {
                            Icon(
                                imageVector = if (isBalancesHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (isBalancesHidden) "Show balances" else "Hide balances",
                                tint = MutedSilver,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        val statusColor = if (state.isSmsPermissionGranted) RestrainedGreen else RestrainedRed
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(20.dp))
                                .background(statusColor.copy(alpha = 0.14f))
                                .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                                .clickable(onClick = onRequestSmsPermission)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .testTag("sms_status_pill"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (state.isSmsPermissionGranted) Icons.Default.CheckCircle else Icons.Default.Warning,
                                    contentDescription = if (state.isSmsPermissionGranted) "SMS active" else "Allow SMS",
                                    tint = statusColor,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (state.isSmsPermissionGranted) "SMS Active" else "Allow SMS",
                                    color = statusColor,
                                    fontFamily = DisplayFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Combined Liquidity Hero Card
            item {
                GlassBox(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    borderBrush = Brush.verticalGradient(
                        listOf(GlassBorderTop, ElectricIndigo.copy(alpha = 0.45f), GlassBorderDefault)
                    ),
                    backgroundBrush = ObsidianHeroGradient
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(ElectricIndigo.copy(alpha = 0.18f), Color.Transparent),
                                    center = Offset(size.width * 0.92f, size.height * 0.12f),
                                    radius = size.width * 0.55f
                                )
                            )
                        }

                        Column(modifier = Modifier.padding(20.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(ElectricIndigoLight)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "TOTAL BALANCE",
                                        color = MutedSilver,
                                        style = MaterialTheme.typography.labelMedium,
                                        letterSpacing = 1.sp
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(ElectricIndigo.copy(alpha = 0.18f))
                                        .border(1.dp, ElectricIndigo.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "ZMW",
                                        color = ElectricIndigoLight,
                                        fontFamily = MonoFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = if (isBalancesHidden) "ZMW •••••••" else "ZMW ${"%,.2f".format(state.metrics.combinedBalance)}",
                                color = SoftWhite,
                                fontFamily = MonoFontFamily,
                                fontSize = 30.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.5).sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )

                            // Proportional Mobile Money Share Bar
                            val aBal = state.metrics.airtelCalculatedBalance.coerceAtLeast(0.0)
                            val mBal = state.metrics.mtnCalculatedBalance.coerceAtLeast(0.0)
                            val totalPositive = (aBal + mBal)

                            if (totalPositive > 0.0) {
                                Spacer(modifier = Modifier.height(14.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(ObsidianTrack),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    if (aBal > 0) Box(
                                        modifier = Modifier
                                            .weight((aBal / totalPositive).toFloat())
                                            .fillMaxSize()
                                            .background(AirtelRed)
                                    )
                                    if (mBal > 0) Box(
                                        modifier = Modifier
                                            .weight((mBal / totalPositive).toFloat())
                                            .fillMaxSize()
                                            .background(MtnYellow)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Interactive Carrier Balance Pills
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ProviderGlassMiniCard(
                                    provider = "Airtel Money",
                                    amount = state.metrics.airtelCalculatedBalance,
                                    reportedSmsBalance = if (state.metrics.hasAirtelReportedBalance) state.metrics.airtelReportedBalance else null,
                                    isMatched = !state.metrics.hasAirtelReportedBalance || state.metrics.airtelReconciliationDiffMinor == 0L,
                                    color = AirtelRed,
                                    hideAmount = isBalancesHidden,
                                    onClick = { onOpenReconcile("AIRTEL") },
                                    modifier = Modifier.weight(1f)
                                )
                                ProviderGlassMiniCard(
                                    provider = "MTN MoMo",
                                    amount = state.metrics.mtnCalculatedBalance,
                                    reportedSmsBalance = if (state.metrics.hasMtnReportedBalance) state.metrics.mtnReportedBalance else null,
                                    isMatched = !state.metrics.hasMtnReportedBalance || state.metrics.mtnReconciliationDiffMinor == 0L,
                                    color = MtnYellow,
                                    hideAmount = isBalancesHidden,
                                    onClick = { onOpenReconcile("MTN") },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            if (state.metrics.hasBankActivity || state.metrics.hasCardActivity) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (state.metrics.hasBankActivity) {
                                        ProviderGlassMiniCard(
                                            provider = "Bank Account",
                                            amount = state.metrics.bankCalculatedBalance,
                                            reportedSmsBalance = if (state.metrics.hasBankReportedBalance) state.metrics.bankReportedBalance else null,
                                            isMatched = !state.metrics.hasBankReportedBalance || state.metrics.bankReconciliationDiffMinor == 0L,
                                            color = OceanAzure,
                                            hideAmount = isBalancesHidden,
                                            onClick = { onOpenReconcile("BANK") },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (state.metrics.hasCardActivity) {
                                        ProviderGlassMiniCard(
                                            provider = "Card Account",
                                            amount = state.metrics.cardCalculatedBalance,
                                            reportedSmsBalance = if (state.metrics.hasCardReportedBalance) state.metrics.cardReportedBalance else null,
                                            isMatched = !state.metrics.hasCardReportedBalance || state.metrics.cardReconciliationDiffMinor == 0L,
                                            color = ElectricTurquoise,
                                            hideAmount = isBalancesHidden,
                                            onClick = { onOpenReconcile("CARD") },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Compact 4-Action Quick Strip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionTile(
                        icon = Icons.Default.Add,
                        label = "Add Entry",
                        accent = RestrainedGreen,
                        onClick = onOpenAddManual,
                        modifier = Modifier.weight(1f).testTag("quick_add_entry")
                    )
                    QuickActionTile(
                        icon = Icons.Default.Assessment,
                        label = "Today",
                        accent = ElectricIndigoLight,
                        onClick = onOpenDailyStatement,
                        modifier = Modifier.weight(1f).testTag("quick_daily_report")
                    )
                    QuickActionTile(
                        icon = Icons.Default.AccountBalance,
                        label = "Wallets",
                        accent = CashTeal,
                        onClick = onNavigateToAccounts,
                        modifier = Modifier.weight(1f).testTag("quick_reconcile")
                    )
                    QuickActionTile(
                        icon = Icons.Default.RateReview,
                        label = "To Check",
                        accent = if (reviewCount > 0) RestrainedYellow else MutedSilver,
                        badgeCount = reviewCount,
                        onClick = onOpenReviewCentre,
                        modifier = Modifier.weight(1f).testTag("quick_review")
                    )
                }
            }

            // Actionable Review / Discrepancy Alert Strip (only shown when needed)
            if (reviewCount > 0 || state.metrics.hasReconciliationDiscrepancy) {
                item {
                    val isDiscrepancyOnly = reviewCount == 0 && state.metrics.hasReconciliationDiscrepancy
                    val alertColor = if (reviewCount > 0) RestrainedYellow else RestrainedRed
                    GlassBox(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        borderBrush = Brush.horizontalGradient(listOf(alertColor.copy(alpha = 0.7f), GlassBorderDefault)),
                        backgroundBrush = Brush.horizontalGradient(listOf(alertColor.copy(alpha = 0.16f), Color(0xCC0B2940))),
                        onClick = {
                            if (!isDiscrepancyOnly) {
                                onOpenReviewCentre()
                            } else {
                                onOpenReconcile(if (state.metrics.airtelReconciliationDiffMinor != 0L) "AIRTEL" else "MTN")
                            }
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(alertColor.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = "Attention needed",
                                    tint = alertColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (state.metrics.hasReconciliationDiscrepancy && state.discrepancies.isNotEmpty()) {
                                        "BALANCE DISCREPANCY DETECTED"
                                    } else if (!isDiscrepancyOnly) {
                                        "$reviewCount item${if (reviewCount == 1) "" else "s"} need your attention"
                                    } else {
                                        "BALANCE DISCREPANCY DETECTED"
                                    },
                                    color = SoftWhite,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (state.metrics.hasReconciliationDiscrepancy) {
                                        "Expected ledger differs from provider balance • Tap to review"
                                    } else {
                                        "Tap to check unclear SMS or fee details"
                                    },
                                    color = MutedSilver,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = alertColor,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Daily Statement Snapshot Pill
            item {
                val stmt = state.dailyStatement
                val netFlowStr = if (isBalancesHidden) {
                    "ZMW ••••"
                } else if (stmt != null) {
                    Money.format(stmt.netExternalCashFlowMinor)
                } else {
                    "ZMW 0.00"
                }

                GlassBox(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    borderBrush = Brush.horizontalGradient(listOf(ElectricIndigo.copy(alpha = 0.45f), GlassBorderDefault)),
                    onClick = onOpenDailyStatement
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ElectricIndigo.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Assessment,
                                contentDescription = "Today's Summary",
                                tint = ElectricIndigoLight,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Today's Summary",
                                color = SoftWhite,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Net cash flow today: $netFlowStr • Tap for full view",
                                color = MutedSilver,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = ElectricIndigoLight,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Period Selector
            item {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "PERIOD OVERVIEW",
                            color = MutedSilver,
                            style = MaterialTheme.typography.labelMedium,
                            letterSpacing = 1.sp
                        )
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenSpendingBreakdown)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("dashboard_open_bar_chart"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Spending Bar Chart",
                                color = ElectricIndigoLight,
                                fontFamily = DisplayFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = ElectricIndigoLight,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            FilterPeriod.TODAY to "Today",
                            FilterPeriod.THIS_WEEK to "This Week",
                            FilterPeriod.THIS_MONTH to "This Month",
                            FilterPeriod.LAST_MONTH to "Last Month",
                            FilterPeriod.ALL to "All Time"
                        ).forEach { (period, label) ->
                            FilterChipItem(
                                label = label,
                                isSelected = state.selectedPeriod == period,
                                onClick = { onPeriodSelect(period) }
                            )
                        }
                    }
                }
            }

            // Streamlined 2x2 Primary Metrics + Compact Secondary Strip
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricTile(
                            title = "Money In",
                            amount = state.metrics.periodIncome,
                            isPositive = true,
                            subtitle = "Payments received",
                            hideAmount = isBalancesHidden,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            title = "Money Out",
                            amount = state.metrics.periodExpenses,
                            isPositive = false,
                            subtitle = "Payments, bills & cash out",
                            hideAmount = isBalancesHidden,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricTile(
                            title = "Net Cash Flow",
                            amount = state.metrics.periodNetCashFlow,
                            isPositive = state.metrics.periodNetCashFlow >= 0,
                            subtitle = "Money in minus out",
                            hideAmount = isBalancesHidden,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            title = "Cash Withdrawn",
                            amount = state.metrics.periodWithdrawals,
                            isPositive = null,
                            subtitle = "Spent at withdrawal",
                            hideAmount = isBalancesHidden,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Secondary compact strip: Wallet Transfers & Fees
                    GlassBox(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        borderBrush = Brush.verticalGradient(listOf(GlassBorderDefault, Color(0x0AFFFFFF)))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Between Wallets", color = SubtleGrey, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    text = if (isBalancesHidden) "ZMW ••••" else "ZMW ${"%,.2f".format(state.metrics.periodInternalTransfers)}",
                                    color = ElectricIndigoLight,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(24.dp)
                                    .background(GlassBorderDefault)
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 14.dp),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text("Fees Paid", color = SubtleGrey, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    text = if (isBalancesHidden) "ZMW ••••" else "ZMW ${"%,.2f".format(state.metrics.periodFees)}",
                                    color = RestrainedRed,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Monthly Spending & Transactions Summary Chart
            item {
                MonthlySpendingSummaryCard(
                    transactions = state.transactions,
                    isBalancesHidden = isBalancesHidden,
                    onOpenFullChart = onOpenSpendingBreakdown
                )
            }

            // Recent Transactions Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "RECENT ACTIVITY",
                        color = MutedSilver,
                        style = MaterialTheme.typography.labelMedium,
                        letterSpacing = 1.sp
                    )
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onNavigateToTransactions)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "View All (${state.transactions.size})",
                            color = ElectricIndigoLight,
                            fontFamily = DisplayFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = ElectricIndigoLight,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            // Recent Transactions List
            if (state.transactions.isEmpty()) {
                item {
                    EmptyStateGlassCard(
                        icon = Icons.Default.Sms,
                        title = "No Transactions Recorded Yet",
                        description = "Incoming Airtel Money & MTN MoMo SMS messages are automatically saved here.",
                        action = {
                            Button(
                                onClick = onOpenAddManual,
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricIndigo, contentColor = SoftWhite),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Transaction", fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                }
            } else {
                items(state.transactions.take(6), key = { it.id }) { txn ->
                    TransactionRowCard(
                        transaction = txn,
                        dateFormatted = sdf.format(Date(txn.transactionDate)),
                        onClick = { onSelectTransaction(txn) },
                        hideAmount = isBalancesHidden
                    )
                }
            }
        }
    }
}

@Composable
private fun ProviderGlassMiniCard(
    provider: String,
    amount: Double,
    reportedSmsBalance: Double?,
    isMatched: Boolean,
    color: Color,
    hideAmount: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(ObsidianGlassChip)
            .border(BorderStroke(1.dp, color.copy(alpha = 0.35f)), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = provider,
                color = color,
                fontFamily = DisplayFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (hideAmount) "K ••••" else "K ${"%,.2f".format(amount)}",
            color = SoftWhite,
            fontFamily = MonoFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        if (reportedSmsBalance != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (hideAmount) "SMS: K ••••" else "SMS: K ${"%,.2f".format(reportedSmsBalance)}",
                color = if (isMatched) RestrainedGreen.copy(alpha = 0.85f) else RestrainedYellow,
                fontFamily = MonoFontFamily,
                fontSize = 9.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0
) {
    GlassBox(
        modifier = modifier.defaultMinSize(minHeight = 64.dp),
        shape = RoundedCornerShape(14.dp),
        borderBrush = Brush.verticalGradient(listOf(GlassBorderTop, GlassBorderDefault)),
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                if (badgeCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(RestrainedYellow),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (badgeCount > 9) "9+" else "$badgeCount",
                            color = Color.Black,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = label,
                color = SoftWhite,
                fontFamily = DisplayFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
