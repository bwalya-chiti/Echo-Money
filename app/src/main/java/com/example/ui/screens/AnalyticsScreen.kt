package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import com.example.data.model.Money
import com.example.data.model.Transaction
import com.example.ui.components.AtmosphericGlassBackground
import com.example.ui.components.BarStackMode
import com.example.ui.components.GlassBox
import com.example.ui.components.MetricTile
import com.example.ui.components.ScreenHeader
import com.example.ui.components.SpendingBarChartCard
import com.example.ui.components.SpendingGranularity
import com.example.ui.components.SpendingPatternsDashboardView
import com.example.ui.components.buildSpendingBuckets
import com.example.ui.components.filterMobileMoneySpending
import com.example.ui.theme.AirtelRed
import com.example.ui.theme.GlassBorderTop
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.MtnYellow
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.ObsidianTrack
import com.example.ui.theme.RestrainedRed
import com.example.ui.theme.SoftWhite
import com.example.ui.theme.SubtleGrey
import com.example.ui.viewmodel.FilterPeriod
import com.example.ui.viewmodel.UiState
import kotlin.math.roundToInt

@Composable
fun AnalyticsScreen(
    state: UiState,
    @Suppress("UNUSED_PARAMETER") onPeriodSelect: (FilterPeriod) -> Unit,
    onOpenSpendingBreakdown: () -> Unit = {},
    onSelectTransaction: (Transaction) -> Unit = {}
) {
    var granularity by remember { mutableStateOf(SpendingGranularity.DAYS) }
    var stackMode by remember { mutableStateOf(BarStackMode.BY_WALLET) }
    var selectedBucketIndex by remember(granularity) { mutableIntStateOf(-1) }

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
                    subtitle = "Analyze mobile money spending by days, weeks & months"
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

            // Wallet Outflow Distribution Card
            item {
                GlassBox(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text("Spending by Wallet (All Time)", color = SoftWhite, style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(14.dp))
                        val sum = (airtelSpending + mtnSpending).coerceAtLeast(1.0)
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
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        val airtelPct = if (airtelSpending + mtnSpending > 0.0) {
                            ((airtelSpending / (airtelSpending + mtnSpending)) * 100.0).roundToInt().coerceIn(0, 100)
                        } else 0
                        val mtnPct = if (mtnSpending > 0.0) (100 - airtelPct).coerceIn(0, 100) else 0
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            CarrierStatItem("Airtel Money", airtelSpending, airtelPct, AirtelRed)
                            CarrierStatItem("MTN MoMo", mtnSpending, mtnPct, MtnYellow)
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

            // Mobile Money Fees Card
            item {
                GlassBox(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    borderBrush = Brush.verticalGradient(listOf(GlassBorderTop, RestrainedRed.copy(alpha = 0.35f)))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text("Mobile Money Fees Paid", color = SoftWhite, style = MaterialTheme.typography.titleMedium)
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
                            text = "Total charges automatically read from your Airtel Money & MTN MoMo messages.",
                            color = SubtleGrey,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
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
