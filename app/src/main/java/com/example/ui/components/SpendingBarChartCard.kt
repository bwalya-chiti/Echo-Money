package com.example.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Money
import com.example.data.model.Transaction
import com.example.ui.theme.AirtelRed
import com.example.ui.theme.CashTeal
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.ElectricIndigo
import com.example.ui.theme.ElectricIndigoLight
import com.example.ui.theme.GlassBorderDefault
import com.example.ui.theme.GlassBorderTop
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.MtnYellow
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianGlassChip
import com.example.ui.theme.SoftWhite
import com.example.ui.theme.SubtleGrey
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max

enum class SpendingGranularity(val label: String, val unitSingular: String, val bucketCount: Int) {
    DAYS("Days", "day", 14),
    WEEKS("Weeks", "week", 10),
    MONTHS("Months", "month", 12)
}

enum class BarStackMode(val label: String) {
    BY_WALLET("By Wallet"),
    BY_CATEGORY("By Category")
}

data class SpendingBucket(
    val startTimestamp: Long,
    val endTimestamp: Long,
    val shortLabel: String,
    val fullLabel: String,
    val totalAmount: Double,
    val airtelAmount: Double,
    val mtnAmount: Double,
    val categoryAmounts: Map<String, Double>,
    val transactions: List<Transaction>
)

private val CATEGORY_ORDER = listOf(
    "Transfers & P2P",
    "Merchant & Retail",
    "Bills & Utilities",
    "Airtime & Data",
    "Cash Withdrawals",
    "General & Other"
)

fun categoryColorForChart(category: String): Color {
    return when (category) {
        "Airtime & Data" -> Color(0xFF24D6CE)       // Electric Turquoise
        "Bills & Utilities" -> Color(0xFFF59E0B)    // Reversal / Utility Amber
        "Transfers & P2P" -> Color(0xFF38BDF8)      // Ocean Azure
        "Merchant & Retail" -> Color(0xFFEF4444)    // Signal Red
        "Cash Withdrawals" -> Color(0xFF10B981)     // Emerald Green
        else -> Color(0xFF8CA6B5)                   // Muted Blue Grey
    }
}

fun normalizeSpendingCategory(rawCategory: String, transactionType: String): String {
    val c = rawCategory.lowercase(Locale.ENGLISH)
    return when {
        transactionType == "CASH_WITHDRAWAL" || c.contains("withdraw") || c.contains("cash out") -> "Cash Withdrawals"
        c.contains("bundle") || c.contains("internet") || c.contains("data") || c.contains("airtime") -> "Airtime & Data"
        c.contains("zesco") || c.contains("utility") || c.contains("utilities") || c.contains("electricity") || c.contains("bill") || c.contains("prepaid") -> "Bills & Utilities"
        c.contains("transfer") || c.contains("p2p") || c.contains("sent") || c.contains("outgoing") -> "Transfers & P2P"
        c.contains("merchant") || c.contains("paid") || c.contains("shopping") || c.contains("store") -> "Merchant & Retail"
        else -> "General & Other"
    }
}

fun filterMobileMoneySpending(
    transactions: List<Transaction>,
    providerFilter: String = "ALL"
): List<Transaction> {
    return transactions.filter { txn ->
        val isPosted = txn.status == "SUCCESSFUL" || txn.status == "REVERSED"
        val isSpendingDebit = txn.direction == "DEBIT" &&
            !txn.isInternalTransfer &&
            txn.transactionType !in listOf("LOAN_REPAYMENT", "REVERSAL", "REFUND")
        val matchesProvider = if (providerFilter == "ALL") {
            txn.provider.uppercase() in listOf("AIRTEL", "MTN")
        } else {
            txn.provider.equals(providerFilter, ignoreCase = true)
        }
        isPosted && isSpendingDebit && matchesProvider
    }
}

fun buildSpendingBuckets(
    spendingTxns: List<Transaction>,
    granularity: SpendingGranularity,
    referenceTimeMillis: Long = System.currentTimeMillis()
): List<SpendingBucket> {
    val dayShortFmt = SimpleDateFormat("dd MMM", Locale.ENGLISH)
    val dayFullFmt = SimpleDateFormat("EEE, dd MMM yyyy", Locale.ENGLISH)
    val weekShortFmt = SimpleDateFormat("dd/MM", Locale.ENGLISH)
    val weekRangeFmt = SimpleDateFormat("dd MMM", Locale.ENGLISH)
    val monthShortFmt = SimpleDateFormat("MMM", Locale.ENGLISH)
    val monthFullFmt = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH)

    val buckets = mutableListOf<SpendingBucket>()

    when (granularity) {
        SpendingGranularity.DAYS -> {
            val baseCal = Calendar.getInstance().apply {
                timeInMillis = referenceTimeMillis
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.DAY_OF_MONTH, -(granularity.bucketCount - 1))
            }
            for (i in 0 until granularity.bucketCount) {
                val start = baseCal.timeInMillis
                val endCal = (baseCal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_MONTH, 1)
                }
                val end = endCal.timeInMillis - 1L
                val bucketTxns = spendingTxns.filter { it.transactionDate in start..end }
                buckets.add(
                    createBucket(
                        start = start,
                        end = end,
                        shortLabel = dayShortFmt.format(Date(start)),
                        fullLabel = dayFullFmt.format(Date(start)),
                        txns = bucketTxns
                    )
                )
                baseCal.add(Calendar.DAY_OF_MONTH, 1)
            }
        }

        SpendingGranularity.WEEKS -> {
            val baseCal = Calendar.getInstance().apply {
                timeInMillis = referenceTimeMillis
                firstDayOfWeek = Calendar.MONDAY
                set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.WEEK_OF_YEAR, -(granularity.bucketCount - 1))
            }
            for (i in 0 until granularity.bucketCount) {
                val start = baseCal.timeInMillis
                val endCal = (baseCal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_MONTH, 6)
                    set(Calendar.HOUR_OF_DAY, 23)
                    set(Calendar.MINUTE, 59)
                    set(Calendar.SECOND, 59)
                    set(Calendar.MILLISECOND, 999)
                }
                val end = endCal.timeInMillis
                val bucketTxns = spendingTxns.filter { it.transactionDate in start..end }
                buckets.add(
                    createBucket(
                        start = start,
                        end = end,
                        shortLabel = weekShortFmt.format(Date(start)),
                        fullLabel = "${weekRangeFmt.format(Date(start))} – ${weekRangeFmt.format(Date(end))}",
                        txns = bucketTxns
                    )
                )
                baseCal.add(Calendar.WEEK_OF_YEAR, 1)
            }
        }

        SpendingGranularity.MONTHS -> {
            val baseCal = Calendar.getInstance().apply {
                timeInMillis = referenceTimeMillis
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.MONTH, -(granularity.bucketCount - 1))
            }
            for (i in 0 until granularity.bucketCount) {
                val start = baseCal.timeInMillis
                val endCal = (baseCal.clone() as Calendar).apply {
                    add(Calendar.MONTH, 1)
                }
                val end = endCal.timeInMillis - 1L
                val bucketTxns = spendingTxns.filter { it.transactionDate in start..end }
                val shortLabel = if (baseCal.get(Calendar.MONTH) == Calendar.JANUARY || i == 0) {
                    SimpleDateFormat("MMM yy", Locale.ENGLISH).format(Date(start))
                } else {
                    monthShortFmt.format(Date(start))
                }
                buckets.add(
                    createBucket(
                        start = start,
                        end = end,
                        shortLabel = shortLabel,
                        fullLabel = monthFullFmt.format(Date(start)),
                        txns = bucketTxns
                    )
                )
                baseCal.add(Calendar.MONTH, 1)
            }
        }
    }

    return buckets
}

private fun createBucket(
    start: Long,
    end: Long,
    shortLabel: String,
    fullLabel: String,
    txns: List<Transaction>
): SpendingBucket {
    val total = Money.toZmw(txns.sumOf { it.amountMinor })
    val airtel = Money.toZmw(txns.filter { it.provider.equals("AIRTEL", ignoreCase = true) }.sumOf { it.amountMinor })
    val mtn = Money.toZmw(txns.filter { it.provider.equals("MTN", ignoreCase = true) }.sumOf { it.amountMinor })
    val categories = txns.groupBy { normalizeSpendingCategory(it.categoryName, it.transactionType) }
        .mapValues { (_, items) -> Money.toZmw(items.sumOf { it.amountMinor }) }
    return SpendingBucket(
        startTimestamp = start,
        endTimestamp = end,
        shortLabel = shortLabel,
        fullLabel = fullLabel,
        totalAmount = total,
        airtelAmount = airtel,
        mtnAmount = mtn,
        categoryAmounts = categories,
        transactions = txns.sortedByDescending { it.transactionDate }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpendingBarChartCard(
    buckets: List<SpendingBucket>,
    granularity: SpendingGranularity,
    onGranularityChange: (SpendingGranularity) -> Unit,
    stackMode: BarStackMode,
    onStackModeChange: (BarStackMode) -> Unit,
    selectedBucketIndex: Int,
    onSelectBucketIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onExpandClick: (() -> Unit)? = null
) {
    val totalSpend = remember(buckets) { buckets.sumOf { it.totalAmount } }
    val avgSpend = remember(buckets) { if (buckets.isNotEmpty()) totalSpend / buckets.size else 0.0 }
    val hasAnySpend = remember(buckets) { buckets.any { it.totalAmount > 0.0 } }

    var internalKey by remember(granularity, stackMode, buckets) { mutableIntStateOf(0) }
    LaunchedEffect(granularity, stackMode) {
        internalKey++
    }
    val revealProgress by animateFloatAsState(
        targetValue = if (hasAnySpend) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "spending_bar_reveal"
    )

    val selectedBucket = buckets.getOrNull(selectedBucketIndex)

    GlassBox(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(22.dp),
        borderBrush = Brush.verticalGradient(listOf(GlassBorderTop, ElectricIndigo.copy(alpha = 0.45f)))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mobile Money Spending",
                        color = SoftWhite,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when {
                            selectedBucket != null -> "${selectedBucket.fullLabel} • ZMW ${"%,.2f".format(selectedBucket.totalAmount)}"
                            else -> "Avg ZMW ${"%,.2f".format(avgSpend)} / ${granularity.unitSingular} • Tap a bar"
                        },
                        color = if (selectedBucket != null) NeonCyan else MutedSilver,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(ElectricIndigo.copy(alpha = 0.18f))
                            .border(1.dp, ElectricIndigo.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "K ${"%,.0f".format(totalSpend)}",
                            color = ElectricIndigoLight,
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (onExpandClick != null) {
                        IconButton(
                            onClick = onExpandClick,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ObsidianGlassChip)
                                .border(1.dp, GlassBorderDefault, RoundedCornerShape(10.dp))
                                .testTag("expand_spending_chart_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "Open full spending breakdown",
                                tint = ElectricIndigoLight,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Days / Weeks / Months Segmented Granularity Switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x99030A12))
                    .border(1.dp, GlassBorderDefault, RoundedCornerShape(12.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SpendingGranularity.entries.forEach { option ->
                    val isSelected = granularity == option
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 38.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (isSelected) ElectricIndigo else Color.Transparent)
                            .clickable { onGranularityChange(option) }
                            .testTag("granularity_tab_${option.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = option.label,
                            color = if (isSelected) Color.White else MutedSilver,
                            fontFamily = DisplayFontFamily,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Stack Mode Switcher (By Wallet vs By Category)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BarStackMode.entries.forEach { mode ->
                    FilterChipItem(
                        label = mode.label,
                        isSelected = stackMode == mode,
                        onClick = { onStackModeChange(mode) },
                        modifier = Modifier.testTag("stack_mode_${mode.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (!hasAnySpend) {
                EmptyStateGlassCard(
                    icon = Icons.Default.BarChart,
                    title = "No Spending Recorded",
                    description = "Outgoing payments, bills, and cash withdrawals in this timeframe will appear here."
                )
            } else {
                val maxAmt = (buckets.maxOfOrNull { it.totalAmount } ?: 10.0).coerceAtLeast(10.0)
                val scrollState = rememberScrollState()

                // Auto-scroll to latest bucket (right end) once layout measures updated maxValue
                LaunchedEffect(granularity, buckets.size, scrollState.maxValue) {
                    if (scrollState.maxValue > 0) {
                        scrollState.scrollTo(scrollState.maxValue)
                    }
                }

                val yAxisWidth = 44.dp
                val chartHeight = 196.dp

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val plotAvailableWidth = (maxWidth - yAxisWidth).coerceAtLeast(180.dp)
                    val slotMinWidth = 44.dp
                    val computedPlotWidth = max(plotAvailableWidth.value, buckets.size * slotMinWidth.value).dp

                    Row(modifier = Modifier.fillMaxWidth()) {
                        // Fixed Y-Axis Scale
                        Column(
                            modifier = Modifier
                                .width(yAxisWidth)
                                .height(chartHeight)
                                .padding(end = 6.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(formatCompactMoney(maxAmt), color = SubtleGrey, fontFamily = MonoFontFamily, fontSize = 9.sp)
                            Text(formatCompactMoney(maxAmt * 0.66), color = SubtleGrey, fontFamily = MonoFontFamily, fontSize = 9.sp)
                            Text(formatCompactMoney(maxAmt * 0.33), color = SubtleGrey, fontFamily = MonoFontFamily, fontSize = 9.sp)
                            Text("0", color = SubtleGrey, fontFamily = MonoFontFamily, fontSize = 9.sp)
                        }

                        // Scrollable Bar Plot + X-Axis Labels
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(scrollState)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(computedPlotWidth)
                                    .height(chartHeight)
                            ) {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(buckets) {
                                            detectTapGestures { offset ->
                                                if (buckets.isNotEmpty()) {
                                                    val slotWidth = size.width / buckets.size.toFloat()
                                                    val tapped = (offset.x / slotWidth).toInt().coerceIn(0, buckets.lastIndex)
                                                    onSelectBucketIndex(if (selectedBucketIndex == tapped) -1 else tapped)
                                                }
                                            }
                                        }
                                ) {
                                    val w = size.width
                                    val h = size.height
                                    val topPad = 10.dp.toPx()
                                    val usableHeight = h - topPad

                                    // Dashed Horizontal Gridlines
                                    for (i in 0..3) {
                                        val y = topPad + (usableHeight * i / 3f)
                                        drawLine(
                                            color = Color.White.copy(alpha = 0.08f),
                                            start = Offset(0f, y),
                                            end = Offset(w, y),
                                            strokeWidth = 1.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                                        )
                                    }

                                    // Average Reference Line
                                    if (avgSpend > 0.0) {
                                        val avgY = h - ((avgSpend / maxAmt).toFloat().coerceIn(0f, 1f) * usableHeight)
                                        drawLine(
                                            color = NeonCyan.copy(alpha = 0.48f),
                                            start = Offset(0f, avgY),
                                            end = Offset(w, avgY),
                                            strokeWidth = 1.2.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                                        )
                                    }

                                    val slotWidth = w / buckets.size.toFloat()
                                    val barWidth = (slotWidth * 0.54f).coerceIn(14.dp.toPx(), 28.dp.toPx())
                                    val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                                    buckets.forEachIndexed { index, bucket ->
                                        val centerX = slotWidth * index + slotWidth / 2f
                                        val x = centerX - barWidth / 2f
                                        val isSelected = selectedBucketIndex == index
                                        val totalRatio = (bucket.totalAmount / maxAmt).toFloat().coerceIn(0f, 1f)
                                        val totalBarH = if (bucket.totalAmount > 0.0) {
                                            (totalRatio * usableHeight * revealProgress).coerceAtLeast(4.dp.toPx())
                                        } else {
                                            2.dp.toPx()
                                        }
                                        val barTop = h - totalBarH

                                        if (isSelected) {
                                            drawRoundRect(
                                                color = ElectricIndigoLight.copy(alpha = 0.18f),
                                                topLeft = Offset(x - 4.dp.toPx(), topPad),
                                                size = Size(barWidth + 8.dp.toPx(), usableHeight),
                                                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                                            )
                                        }

                                        if (bucket.totalAmount <= 0.0) {
                                            drawRoundRect(
                                                color = Color.White.copy(alpha = 0.10f),
                                                topLeft = Offset(x, h - 2.dp.toPx()),
                                                size = Size(barWidth, 2.dp.toPx()),
                                                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                                            )
                                        } else {
                                            val segments: List<Pair<Color, Double>> = when (stackMode) {
                                                BarStackMode.BY_WALLET -> listOf(
                                                    AirtelRed to bucket.airtelAmount,
                                                    MtnYellow to bucket.mtnAmount
                                                ).filter { it.second > 0.0 }
                                                BarStackMode.BY_CATEGORY -> CATEGORY_ORDER.mapNotNull { cat ->
                                                    val amt = bucket.categoryAmounts[cat] ?: 0.0
                                                    if (amt > 0.0) categoryColorForChart(cat) to amt else null
                                                }
                                            }

                                            if (segments.size <= 1) {
                                                val singleColor = segments.firstOrNull()?.first ?: ElectricIndigoLight
                                                drawRoundRect(
                                                    brush = Brush.verticalGradient(
                                                        listOf(singleColor, singleColor.copy(alpha = 0.65f))
                                                    ),
                                                    topLeft = Offset(x, barTop),
                                                    size = Size(barWidth, totalBarH),
                                                    cornerRadius = radius
                                                )
                                            } else {
                                                var currentBottom = h
                                                segments.forEachIndexed { segIdx, (segColor, segAmt) ->
                                                    val segFraction = (segAmt / bucket.totalAmount).toFloat()
                                                    val segH = (totalBarH * segFraction).coerceAtLeast(2.dp.toPx())
                                                    val segTop = (currentBottom - segH).coerceAtLeast(barTop)
                                                    val isTopSegment = segIdx == segments.lastIndex
                                                    drawRoundRect(
                                                        color = if (isSelected) segColor else segColor.copy(alpha = 0.90f),
                                                        topLeft = Offset(x, segTop),
                                                        size = Size(barWidth, (currentBottom - segTop).coerceAtLeast(1f)),
                                                        cornerRadius = if (isTopSegment) radius else CornerRadius(1.dp.toPx(), 1.dp.toPx())
                                                    )
                                                    currentBottom = segTop - 1.dp.toPx()
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // X-Axis Labels aligned 1:1 with bars
                            Row(
                                modifier = Modifier
                                    .width(computedPlotWidth)
                                    .defaultMinSize(minHeight = 26.dp)
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                buckets.forEachIndexed { index, bucket ->
                                    val isSelected = selectedBucketIndex == index
                                    Text(
                                        text = bucket.shortLabel,
                                        color = if (isSelected) NeonCyan else SubtleGrey,
                                        fontSize = 9.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Clip,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                onSelectBucketIndex(if (selectedBucketIndex == index) -1 else index)
                                            }
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Legend Chips
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (stackMode == BarStackMode.BY_WALLET) {
                        LegendDotItem("Airtel Money", AirtelRed)
                        LegendDotItem("MTN MoMo", MtnYellow)
                        LegendDotItem("Avg (${formatCompactMoney(avgSpend)})", NeonCyan)
                    } else {
                        val activeCats = remember(buckets) {
                            CATEGORY_ORDER.filter { cat -> buckets.any { (it.categoryAmounts[cat] ?: 0.0) > 0.0 } }
                        }
                        activeCats.forEach { cat ->
                            LegendDotItem(cat, categoryColorForChart(cat))
                        }
                        LegendDotItem("Avg (${formatCompactMoney(avgSpend)})", NeonCyan)
                    }
                }

                // Selected Bar Tooltip / Breakdown Banner
                if (selectedBucket != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0x990B2940))
                            .border(1.dp, NeonCyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = selectedBucket.fullLabel,
                                    color = SoftWhite,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "ZMW ${"%,.2f".format(selectedBucket.totalAmount)}",
                                    color = NeonCyan,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Airtel: K ${"%,.2f".format(selectedBucket.airtelAmount)}",
                                    color = AirtelRed,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "MTN: K ${"%,.2f".format(selectedBucket.mtnAmount)}",
                                    color = MtnYellow,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${selectedBucket.transactions.size} txn${if (selectedBucket.transactions.size == 1) "" else "s"}",
                                    color = MutedSilver,
                                    fontSize = 11.sp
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
private fun LegendDotItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            color = MutedSilver,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun formatCompactMoney(value: Double): String {
    return when {
        value >= 1_000_000 -> "${"%.1f".format(value / 1_000_000)}M"
        value >= 1_000 -> "${"%.1f".format(value / 1_000)}k"
        else -> "${value.toInt()}"
    }
}
