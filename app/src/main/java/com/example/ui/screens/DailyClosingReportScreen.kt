package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Money
import com.example.ui.components.AtmosphericGlassBackground
import com.example.ui.components.GlassBox
import com.example.ui.components.ScreenHeader
import com.example.ui.theme.ElectricIndigo
import com.example.ui.theme.ElectricIndigoLight
import com.example.ui.theme.GlassBorderDefault
import com.example.ui.theme.GlassBorderTop
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.ObsidianDivider
import com.example.ui.theme.ObsidianGlassChip
import com.example.ui.theme.ObsidianHeroGradient
import com.example.ui.theme.RestrainedGreen
import com.example.ui.theme.RestrainedRed
import com.example.ui.theme.RestrainedYellow
import com.example.ui.theme.SoftWhite
import com.example.ui.theme.SubtleGrey
import com.example.ui.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DailyClosingReportScreen(
    uiState: UiState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {}
) {
    val statement = uiState.dailyStatement
    val sdf = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.ENGLISH)
    val dateStr = sdf.format(Date(statement?.dateTimestamp ?: System.currentTimeMillis()))

    AtmosphericGlassBackground(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState())
                .testTag("daily_closing_report_screen")
        ) {
            ScreenHeader(
                titleLeading = "TODAY'S",
                titleAccent = "SUMMARY",
                subtitle = dateStr,
                onBack = onBack,
                trailingContent = {
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(ObsidianGlassChip)
                            .border(1.dp, GlassBorderDefault, CircleShape)
                            .testTag("refresh_daily_statement")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh Summary",
                            tint = ElectricIndigoLight
                        )
                    }
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (statement == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Loading today's summary...", color = MutedSilver)
                }
                return@Column
            }

            // Consolidated Opening & Closing Position
            GlassBox(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                borderBrush = Brush.verticalGradient(listOf(GlassBorderTop, ElectricIndigo.copy(alpha = 0.4f))),
                backgroundBrush = ObsidianHeroGradient
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "TOTAL BALANCE SUMMARY",
                        color = ElectricIndigoLight,
                        style = MaterialTheme.typography.labelMedium,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Started Day With", color = MutedSilver, fontSize = 12.sp)
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = Money.format(statement.openingBalanceTotalMinor),
                                color = SoftWhite,
                                fontFamily = MonoFontFamily,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Ended Day With", color = MutedSilver, fontSize = 12.sp)
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = Money.format(statement.closingBalanceTotalMinor),
                                color = SoftWhite,
                                fontFamily = MonoFontFamily,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "TODAY'S TOTALS",
                color = MutedSilver,
                style = MaterialTheme.typography.labelMedium,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowMetricCard(
                    title = "Net Cash Flow",
                    amountMinor = statement.netExternalCashFlowMinor,
                    subtitle = "Money in minus money out",
                    modifier = Modifier.weight(1f)
                )
                FlowMetricCard(
                    title = "Total Spent",
                    amountMinor = statement.actualExpenditureMinor,
                    subtitle = "Bills, purchases & cash out",
                    isNegativeBad = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowMetricCard(
                    title = "Money Received",
                    amountMinor = statement.externalMoneyReceivedMinor,
                    subtitle = "Excludes loans & refunds",
                    modifier = Modifier.weight(1f)
                )
                FlowMetricCard(
                    title = "Balance Change",
                    amountMinor = statement.netAccountMovementMinor,
                    subtitle = "End minus start of day",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Detailed Movement Breakdown
            GlassBox(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                borderBrush = Brush.verticalGradient(listOf(GlassBorderTop, GlassBorderDefault))
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "DETAILED BREAKDOWN",
                        color = MutedSilver,
                        style = MaterialTheme.typography.labelMedium,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    BreakdownRow("Money Received", statement.externalMoneyReceivedMinor, isCredit = true)
                    BreakdownRow("Loans Received", statement.loanProceedsMinor, isCredit = true, isSpecial = true)
                    BreakdownRow("Refunds & Undone", statement.reversalsMinor, isCredit = true)

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = ObsidianDivider)

                    BreakdownRow("Money Spent", statement.actualExpenditureMinor, isCredit = false)
                    BreakdownRow("Cash Withdrawn (Included Above)", statement.cashWithdrawalsMinor, isCredit = false, isSpecial = true)
                    BreakdownRow("Loan Repayments", statement.loanRepaymentsMinor, isCredit = false, isSpecial = true)
                    BreakdownRow("Mobile Money Fees", statement.feesMinor, isCredit = false)

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = ObsidianDivider)

                    BreakdownRow("Transfers Between Wallets", statement.internalTransfersMinor, isCredit = null)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Plain-language Explanation Card
            GlassBox(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                borderBrush = Brush.verticalGradient(listOf(GlassBorderTop, ElectricIndigo.copy(alpha = 0.25f)))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = ElectricIndigoLight,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "How Today's Totals Are Calculated",
                            color = SoftWhite,
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "• Cash withdrawals are counted as spent immediately when withdrawn from mobile money.\n" +
                            "• Loans received are tracked separately so they don't inflate your income.\n" +
                            "• Transfers between your wallets are excluded from income and spending totals.",
                        color = MutedSilver,
                        style = MaterialTheme.typography.bodySmall,
                        lineHeight = 18.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Reconciliation & Audit Status Footer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val statusColor = if (statement.discrepancyCount == 0) RestrainedGreen else RestrainedRed
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (statement.discrepancyCount == 0) Icons.Default.CheckCircle else Icons.Default.Warning,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (statement.discrepancyCount == 0) "All Wallet Balances Match" else "${statement.discrepancyCount} Balance Issue(s) Found",
                        color = statusColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (statement.pendingReviewCount > 0) {
                    Text(
                        text = "${statement.pendingReviewCount} to Check",
                        color = RestrainedYellow,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
fun FlowMetricCard(
    title: String,
    amountMinor: Long,
    subtitle: String,
    isNegativeBad: Boolean = false,
    modifier: Modifier = Modifier
) {
    GlassBox(
        shape = RoundedCornerShape(16.dp),
        borderBrush = Brush.verticalGradient(listOf(GlassBorderTop, GlassBorderDefault)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(text = title, color = MutedSilver, style = MaterialTheme.typography.labelMedium)
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = Money.format(amountMinor),
                color = when {
                    isNegativeBad -> SoftWhite
                    amountMinor > 0L -> RestrainedGreen
                    amountMinor < 0L -> RestrainedRed
                    else -> SoftWhite
                },
                fontFamily = MonoFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(text = subtitle, color = SubtleGrey, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
fun BreakdownRow(
    label: String,
    amountMinor: Long,
    isCredit: Boolean?,
    isSpecial: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = if (isSpecial) ElectricIndigoLight else MutedSilver,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = when (isCredit) {
                true -> "+ ${Money.format(amountMinor)}"
                false -> "- ${Money.format(amountMinor)}"
                null -> "⇌ ${Money.format(amountMinor)}"
            },
            color = when (isCredit) {
                true -> RestrainedGreen
                false -> SoftWhite
                null -> ElectricIndigoLight
            },
            fontFamily = MonoFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
