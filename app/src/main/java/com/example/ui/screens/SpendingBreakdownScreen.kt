package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Transaction
import com.example.ui.components.AtmosphericGlassBackground
import com.example.ui.components.BarStackMode
import com.example.ui.components.FilterChipItem
import com.example.ui.components.GlassBox
import com.example.ui.components.MetricTile
import com.example.ui.components.ScreenHeader
import com.example.ui.components.SpendingBarChartCard
import com.example.ui.components.SpendingGranularity
import com.example.ui.components.TransactionRowCard
import com.example.ui.components.buildSpendingBuckets
import com.example.ui.components.categoryColorForChart
import com.example.ui.components.filterMobileMoneySpending
import com.example.ui.components.normalizeSpendingCategory
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.ObsidianTrack
import com.example.ui.theme.SoftWhite
import com.example.ui.theme.SubtleGrey
import com.example.ui.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SpendingBreakdownScreen(
    state: UiState,
    isBalancesHidden: Boolean = false,
    onBack: () -> Unit,
    onSelectTransaction: (Transaction) -> Unit
) {
    var granularity by remember { mutableStateOf(SpendingGranularity.DAYS) }
    var stackMode by remember { mutableStateOf(BarStackMode.BY_WALLET) }
    var providerFilter by remember { mutableStateOf("ALL") }
    var selectedBucketIndex by remember(granularity, providerFilter) { mutableIntStateOf(-1) }

    val spendingTxns = remember(state.transactions, providerFilter) {
        filterMobileMoneySpending(state.transactions, providerFilter)
    }

    val buckets = remember(spendingTxns, granularity) {
        buildSpendingBuckets(spendingTxns, granularity)
    }

    val totalWindowSpend = remember(buckets) { buckets.sumOf { it.totalAmount } }
    val avgPerBucket = remember(buckets) { if (buckets.isNotEmpty()) totalWindowSpend / buckets.size else 0.0 }
    val peakBucket = remember(buckets) { buckets.maxByOrNull { it.totalAmount } }

    val activeBucket = buckets.getOrNull(selectedBucketIndex)
    val inspectedTxns = remember(activeBucket, buckets) {
        activeBucket?.transactions ?: buckets.flatMap { it.transactions }.sortedByDescending { it.transactionDate }
    }
    val inspectedTotal = remember(activeBucket, totalWindowSpend) {
        activeBucket?.totalAmount ?: totalWindowSpend
    }

    val categorySummary = remember(inspectedTxns) {
        inspectedTxns.groupBy { normalizeSpendingCategory(it.categoryName, it.transactionType) }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .toList()
            .sortedByDescending { it.second }
    }
    val sdf = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.ENGLISH) }

    AtmosphericGlassBackground {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("spending_breakdown_screen"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                ScreenHeader(
                    titleLeading = "SPENDING",
                    titleAccent = "BAR CHART",
                    subtitle = "Compare mobile money spending across days, weeks & months",
                    onBack = onBack
                )
            }

            // Wallet Filter Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "ALL" to "All Wallets",
                        "AIRTEL" to "Airtel Money",
                        "MTN" to "MTN MoMo"
                    ).forEach { (code, label) ->
                        FilterChipItem(
                            label = label,
                            isSelected = providerFilter == code,
                            onClick = { providerFilter = code },
                            modifier = Modifier.testTag("spending_wallet_filter_${code.lowercase()}")
                        )
                    }
                }
            }

            // KPI Summary Tiles
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricTile(
                        title = "Total (${granularity.bucketCount} ${granularity.label.lowercase()})",
                        amount = totalWindowSpend,
                        isPositive = false,
                        subtitle = "${inspectedTxns.size} outgoing txns",
                        hideAmount = isBalancesHidden,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        title = "Avg / ${granularity.unitSingular.replaceFirstChar { it.uppercase() }}",
                        amount = avgPerBucket,
                        isPositive = null,
                        subtitle = if (peakBucket != null && peakBucket.totalAmount > 0.0) {
                            "Peak: ${peakBucket.shortLabel} (K ${"%,.0f".format(peakBucket.totalAmount)})"
                        } else {
                            "No spending yet"
                        },
                        hideAmount = isBalancesHidden,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Primary Interactive Bar Chart (Days / Weeks / Months)
            item {
                SpendingBarChartCard(
                    buckets = buckets,
                    granularity = granularity,
                    onGranularityChange = { granularity = it },
                    stackMode = stackMode,
                    onStackModeChange = { stackMode = it },
                    selectedBucketIndex = selectedBucketIndex,
                    onSelectBucketIndex = { selectedBucketIndex = it }
                )
            }

            // Category Breakdown for Inspected Period / Bar
            item {
                GlassBox(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = if (activeBucket != null) "Categories • ${activeBucket.fullLabel}" else "Categories (${granularity.bucketCount} ${granularity.label})",
                            color = SoftWhite,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        if (categorySummary.isEmpty()) {
                            Text(
                                text = "No spending categories recorded in this selection.",
                                color = SubtleGrey,
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                categorySummary.forEach { (catName, amount) ->
                                    val pct = if (inspectedTotal > 0.0) (amount / inspectedTotal).toFloat().coerceIn(0f, 1f) else 0f
                                    val dotColor = categoryColorForChart(catName)
                                    Column {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(dotColor)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = catName,
                                                    color = SoftWhite,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = if (isBalancesHidden) "ZMW ••••" else "ZMW ${"%,.2f".format(amount)} (${(pct * 100).toInt()}%)",
                                                color = MutedSilver,
                                                fontFamily = MonoFontFamily,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(5.dp))
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(ObsidianTrack)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(pct)
                                                    .fillMaxHeight()
                                                    .clip(RoundedCornerShape(3.dp))
                                                    .background(dotColor)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (inspectedTxns.isNotEmpty()) {
                item {
                    Text(
                        text = if (activeBucket != null) {
                            "TRANSACTIONS IN ${activeBucket.fullLabel.uppercase()} (${inspectedTxns.size})"
                        } else {
                            "RECENT SPENDING TRANSACTIONS"
                        },
                        color = MutedSilver,
                        style = MaterialTheme.typography.labelMedium,
                        letterSpacing = 1.sp
                    )
                }

                items(inspectedTxns.take(15), key = { it.id }) { txn ->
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
