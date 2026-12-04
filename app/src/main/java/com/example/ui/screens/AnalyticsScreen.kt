package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.AtmosphericGlassBackground
import com.example.ui.components.EmptyStateGlassCard
import com.example.ui.components.FilterChipItem
import com.example.ui.components.GlassBox
import com.example.ui.components.MetricTile
import com.example.ui.components.ScreenHeader
import com.example.ui.theme.AirtelRed
import com.example.ui.theme.CashTeal
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.ElectricIndigo
import com.example.ui.theme.ElectricIndigoLight
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.GlassBorderDefault
import com.example.ui.theme.GlassBorderTop
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.MtnYellow
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianTrack
import com.example.ui.theme.RestrainedGreen
import com.example.ui.theme.RestrainedRed
import com.example.ui.theme.RestrainedYellow
import com.example.ui.theme.SoftWhite
import com.example.ui.theme.SubtleGrey
import com.example.data.model.Money
import com.example.ui.viewmodel.FilterPeriod
import com.example.ui.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun computePeriodRange(period: FilterPeriod): Pair<Long, Long> {
    val cal = Calendar.getInstance()
    val now = cal.timeInMillis
    return when (period) {
        FilterPeriod.TODAY -> {
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            cal.timeInMillis to now
        }
        FilterPeriod.THIS_WEEK -> {
            cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            cal.timeInMillis to now
        }
        FilterPeriod.THIS_MONTH -> {
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            cal.timeInMillis to now
        }
        FilterPeriod.LAST_MONTH -> {
            cal.add(Calendar.MONTH, -1)
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            val start = cal.timeInMillis
            cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
            cal.set(Calendar.HOUR_OF_DAY, 23)
            cal.set(Calendar.MINUTE, 59)
            cal.set(Calendar.SECOND, 59)
            start to cal.timeInMillis
        }
        FilterPeriod.ALL -> 0L to Long.MAX_VALUE
    }
}

private data class TrendBucket(
    val bucketTimestamp: Long,
    val label: String,
    val amount: Double
)

@Composable
fun AnalyticsScreen(
    state: UiState,
    onPeriodSelect: (FilterPeriod) -> Unit
) {
    val spendingTxns = remember(state.transactions, state.selectedPeriod) {
        val (startTime, endTime) = computePeriodRange(state.selectedPeriod)
        state.transactions.filter {
            val inPeriod = if (state.selectedPeriod == FilterPeriod.ALL) true else it.transactionDate in startTime..endTime
            inPeriod &&
                it.status == "SUCCESSFUL" &&
                it.direction == "DEBIT" &&
                it.transactionType != "CASH_WITHDRAWAL" &&
                it.transactionType != "LOAN_REPAYMENT" &&
                it.transactionType != "REVERSAL" &&
                it.transactionType != "REFUND" &&
                !it.isInternalTransfer
        }
    }
    val totalSpending = remember(spendingTxns) { Money.toZmw(spendingTxns.sumOf { it.amountMinor }) }

    val categoryTotals = remember(spendingTxns) {
        spendingTxns.groupBy { it.categoryName }
            .mapValues { entry -> Money.toZmw(entry.value.sumOf { it.amountMinor }) }
            .toList()
            .sortedByDescending { it.second }
    }

    val airtelSpending = remember(spendingTxns) { Money.toZmw(spendingTxns.filter { it.provider == "AIRTEL" }.sumOf { it.amountMinor }) }
    val mtnSpending = remember(spendingTxns) { Money.toZmw(spendingTxns.filter { it.provider == "MTN" }.sumOf { it.amountMinor }) }
    val cashSpending = remember(spendingTxns) { Money.toZmw(spendingTxns.filter { it.provider == "CASH" }.sumOf { it.amountMinor }) }

    // Chronologically bucketed and sorted trend points
    val chartPoints = remember(spendingTxns, state.selectedPeriod) {
        val hourFmt = SimpleDateFormat("HH:00", Locale.ENGLISH)
        val dayFmt = SimpleDateFormat("dd MMM", Locale.ENGLISH)
        val monthFmt = SimpleDateFormat("MMM yy", Locale.ENGLISH)

        spendingTxns.groupBy { txn ->
            val cal = Calendar.getInstance().apply { timeInMillis = txn.transactionDate }
            when (state.selectedPeriod) {
                FilterPeriod.TODAY -> {
                    cal.set(Calendar.MINUTE, 0)
                    cal.set(Calendar.SECOND, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                }
                FilterPeriod.THIS_WEEK, FilterPeriod.THIS_MONTH -> {
                    cal.set(Calendar.HOUR_OF_DAY, 0)
                    cal.set(Calendar.MINUTE, 0)
                    cal.set(Calendar.SECOND, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                }
                else -> {
                    cal.set(Calendar.DAY_OF_MONTH, 1)
                    cal.set(Calendar.HOUR_OF_DAY, 0)
                    cal.set(Calendar.MINUTE, 0)
                    cal.set(Calendar.SECOND, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                }
            }
            cal.timeInMillis
        }.entries
            .sortedBy { it.key }
            .takeLast(10)
            .map { (bucketTs, txns) ->
                val label = when (state.selectedPeriod) {
                    FilterPeriod.TODAY -> hourFmt.format(Date(bucketTs))
                    FilterPeriod.THIS_WEEK, FilterPeriod.THIS_MONTH -> dayFmt.format(Date(bucketTs))
                    else -> monthFmt.format(Date(bucketTs))
                }
                TrendBucket(bucketTs, label, Money.toZmw(txns.sumOf { it.amountMinor }))
            }
    }

    var selectedBarIndex by remember(chartPoints) { mutableIntStateOf(-1) }
    val chartReveal by animateFloatAsState(
        targetValue = if (chartPoints.isNotEmpty()) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "chart_reveal"
    )

    val categoryPalette = remember {
        listOf(ElectricIndigoLight, CashTeal, AirtelRed, MtnYellow, NeonCyan, ElectricViolet)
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
                    subtitle = "See where your money goes over time"
                )
            }

            item {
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

            // Interactive Spending Bar Chart Card
            item {
                GlassBox(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    borderBrush = Brush.verticalGradient(listOf(GlassBorderTop, ElectricIndigo.copy(alpha = 0.4f)))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Spending Over Time", color = SoftWhite, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (selectedBarIndex in chartPoints.indices) {
                                        val point = chartPoints[selectedBarIndex]
                                        "${point.label} • ZMW ${"%,.2f".format(point.amount)}"
                                    } else {
                                        "Tap any bar to see the amount"
                                    },
                                    color = if (selectedBarIndex in chartPoints.indices) ElectricIndigoLight else SubtleGrey,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (selectedBarIndex in chartPoints.indices) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ElectricIndigo.copy(alpha = 0.18f))
                                    .border(1.dp, ElectricIndigo.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "ZMW ${"%,.2f".format(totalSpending)}",
                                    color = ElectricIndigoLight,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        if (chartPoints.isEmpty()) {
                            EmptyStateGlassCard(
                                icon = Icons.Default.BarChart,
                                title = "No Spending Data",
                                description = "No outflow transactions captured for this period yet."
                            )
                        } else {
                            val maxAmt = (chartPoints.maxOfOrNull { it.amount } ?: 1.0).coerceAtLeast(10.0)
                            val yAxisWidth = 46.dp

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                            ) {
                                // Y-Axis Reference Scale
                                Column(
                                    modifier = Modifier
                                        .width(yAxisWidth)
                                        .fillMaxHeight()
                                        .padding(end = 6.dp),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text(formatCompactZmw(maxAmt), color = SubtleGrey, fontFamily = MonoFontFamily, fontSize = 9.sp)
                                    Text(formatCompactZmw(maxAmt / 2.0), color = SubtleGrey, fontFamily = MonoFontFamily, fontSize = 9.sp)
                                    Text("0", color = SubtleGrey, fontFamily = MonoFontFamily, fontSize = 9.sp)
                                }

                                // Canvas Chart Area
                                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    Canvas(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .pointerInput(chartPoints) {
                                                detectTapGestures { offset ->
                                                    if (chartPoints.isNotEmpty()) {
                                                        val slotWidth = size.width / chartPoints.size.toFloat()
                                                        val tapped = (offset.x / slotWidth).toInt().coerceIn(0, chartPoints.lastIndex)
                                                        selectedBarIndex = if (selectedBarIndex == tapped) -1 else tapped
                                                    }
                                                }
                                            }
                                    ) {
                                        // Grid lines
                                        for (i in 0..2) {
                                            val y = i * (size.height - 8.dp.toPx()) / 2f + 4.dp.toPx()
                                            drawLine(
                                                color = Color.White.copy(alpha = 0.06f),
                                                start = Offset(0f, y),
                                                end = Offset(size.width, y),
                                                strokeWidth = 1.dp.toPx()
                                            )
                                        }

                                        val slotWidth = size.width / chartPoints.size.toFloat()
                                        val barWidth = (slotWidth * 0.56f).coerceIn(10.dp.toPx(), 26.dp.toPx())
                                        val usableHeight = size.height - 12.dp.toPx()

                                        chartPoints.forEachIndexed { index, bucket ->
                                            val slotCenter = slotWidth * index + slotWidth / 2f
                                            val x = slotCenter - barWidth / 2f
                                            val ratio = (bucket.amount / maxAmt).toFloat().coerceIn(0.03f, 1f)
                                            val barHeight = ratio * usableHeight * chartReveal
                                            val y = size.height - barHeight
                                            val isSelected = selectedBarIndex == index

                                            if (isSelected) {
                                                drawRoundRect(
                                                    color = ElectricIndigoLight.copy(alpha = 0.22f),
                                                    topLeft = Offset(x - 4.dp.toPx(), y - 4.dp.toPx()),
                                                    size = Size(barWidth + 8.dp.toPx(), barHeight + 4.dp.toPx()),
                                                    cornerRadius = CornerRadius(9.dp.toPx(), 9.dp.toPx())
                                                )
                                            }

                                            drawRoundRect(
                                                brush = Brush.verticalGradient(
                                                    if (isSelected) listOf(NeonCyan, ElectricIndigoLight)
                                                    else listOf(ElectricIndigoLight, ElectricIndigo)
                                                ),
                                                topLeft = Offset(x, y),
                                                size = Size(barWidth, barHeight),
                                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Aligned X-Axis Labels
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = yAxisWidth)
                            ) {
                                chartPoints.forEachIndexed { index, bucket ->
                                    Text(
                                        text = bucket.label,
                                        color = if (selectedBarIndex == index) ElectricIndigoLight else SubtleGrey,
                                        fontSize = 9.sp,
                                        fontWeight = if (selectedBarIndex == index) FontWeight.Bold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Clip,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Carrier Outflow Distribution Card
            item {
                GlassBox(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text("Spending by Wallet", color = SoftWhite, style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(14.dp))
                        val sum = (airtelSpending + mtnSpending + cashSpending).coerceAtLeast(1.0)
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
                            if (cashSpending > 0) Box(
                                modifier = Modifier
                                    .weight((cashSpending / sum).toFloat())
                                    .fillMaxSize()
                                    .background(CashTeal)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            CarrierStatItem("Airtel", airtelSpending, (airtelSpending / sum * 100).toInt(), AirtelRed)
                            CarrierStatItem("MTN", mtnSpending, (mtnSpending / sum * 100).toInt(), MtnYellow)
                            CarrierStatItem("Cash", cashSpending, (cashSpending / sum * 100).toInt(), CashTeal)
                        }
                    }
                }
            }

            // Categories Breakdown Card
            item {
                GlassBox(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text("Spending by Category", color = SoftWhite, style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(14.dp))
                        if (categoryTotals.isEmpty()) {
                            Text("No categorized expenses in this period", color = SubtleGrey, style = MaterialTheme.typography.bodySmall)
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                categoryTotals.forEachIndexed { idx, (catName, amount) ->
                                    val pct = if (totalSpending > 0) (amount / totalSpending).toFloat().coerceIn(0f, 1f) else 0f
                                    val dotColor = categoryPalette[idx % categoryPalette.size]
                                    val animatedProgress by animateFloatAsState(
                                        targetValue = pct,
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        label = "cat_progress_$idx"
                                    )
                                    Column {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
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
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "ZMW ${"%,.2f".format(amount)} (${(pct * 100).toInt()}%)",
                                                color = MutedSilver,
                                                fontFamily = MonoFontFamily,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(7.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(ObsidianTrack)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(animatedProgress)
                                                    .fillMaxHeight()
                                                    .clip(RoundedCornerShape(4.dp))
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

private fun formatCompactZmw(value: Double): String {
    return when {
        value >= 1_000_000 -> "${"%.1f".format(value / 1_000_000)}M"
        value >= 1_000 -> "${"%.1f".format(value / 1_000)}k"
        else -> "${value.toInt()}"
    }
}
