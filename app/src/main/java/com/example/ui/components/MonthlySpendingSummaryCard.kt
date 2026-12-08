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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.ui.theme.RestrainedGreen
import com.example.ui.theme.RestrainedRed
import com.example.ui.theme.SoftWhite
import com.example.ui.theme.SubtleGrey
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max

enum class MonthlyChartViewMode(val label: String) {
    SPENDING("Spending"),
    IN_VS_OUT("In vs Out")
}

data class MonthlySummaryPoint(
    val startTimestamp: Long,
    val endTimestamp: Long,
    val shortLabel: String,
    val fullLabel: String,
    val spendingMinor: Long,
    val incomeMinor: Long,
    val airtelSpendingMinor: Long,
    val mtnSpendingMinor: Long,
    val otherSpendingMinor: Long,
    val feesMinor: Long,
    val transactionCount: Int,
    val spendingTransactionCount: Int
) {
    val spendingAmount: Double get() = Money.toZmw(spendingMinor)
    val incomeAmount: Double get() = Money.toZmw(incomeMinor)
    val airtelSpendingAmount: Double get() = Money.toZmw(airtelSpendingMinor)
    val mtnSpendingAmount: Double get() = Money.toZmw(mtnSpendingMinor)
    val otherSpendingAmount: Double get() = Money.toZmw(otherSpendingMinor)
    val feesAmount: Double get() = Money.toZmw(feesMinor)
}

fun buildMonthlySummaryPoints(
    transactions: List<Transaction>,
    monthCount: Int = 6,
    referenceTimeMillis: Long = System.currentTimeMillis()
): List<MonthlySummaryPoint> {
    val safeMonths = monthCount.coerceIn(1, 24)
    val monthShortFmt = SimpleDateFormat("MMM", Locale.ENGLISH)
    val monthYearShortFmt = SimpleDateFormat("MMM yy", Locale.ENGLISH)
    val monthFullFmt = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH)

    val cal = Calendar.getInstance().apply {
        timeInMillis = referenceTimeMillis
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.MONTH, -(safeMonths - 1))
    }

    val points = mutableListOf<MonthlySummaryPoint>()
    for (i in 0 until safeMonths) {
        val start = cal.timeInMillis
        val nextCal = (cal.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
        val end = nextCal.timeInMillis - 1L

        val monthTxns = transactions.filter { txn ->
            val isPosted = txn.status == "SUCCESSFUL" || txn.status == "REVERSED"
            isPosted &&
                txn.transactionType != "BALANCE_UPDATE" &&
                txn.transactionDate in start..end
        }

        var grossExpenseMinor = 0L
        var grossIncomeMinor = 0L
        var creditReversalMinor = 0L
        var debitReversalMinor = 0L
        var airtelGrossMinor = 0L
        var mtnGrossMinor = 0L
        var otherGrossMinor = 0L
        var feesMinor = 0L
        var spendingTxnCount = 0

        for (txn in monthTxns) {
            feesMinor += txn.feeMinor
            if (txn.isInternalTransfer) continue

            when (txn.transactionType) {
                "CASH_WITHDRAWAL" -> {
                    grossExpenseMinor += txn.amountMinor
                    spendingTxnCount++
                    when (txn.provider.uppercase(Locale.ENGLISH)) {
                        "AIRTEL" -> airtelGrossMinor += txn.amountMinor
                        "MTN" -> mtnGrossMinor += txn.amountMinor
                        else -> otherGrossMinor += txn.amountMinor
                    }
                }
                "CASH_DEPOSIT" -> {
                    grossIncomeMinor += txn.amountMinor
                }
                "LOAN_DISBURSEMENT", "LOAN_REPAYMENT" -> {
                    // Tracked in transactionCount/fees without distorting regular spending/income
                }
                "REVERSAL", "REFUND" -> {
                    if (txn.direction == "DEBIT") {
                        debitReversalMinor += txn.amountMinor
                    } else {
                        creditReversalMinor += txn.amountMinor
                    }
                }
                else -> {
                    if (txn.direction == "CREDIT") {
                        grossIncomeMinor += txn.amountMinor
                    } else if (txn.direction == "DEBIT") {
                        grossExpenseMinor += txn.amountMinor
                        spendingTxnCount++
                        when (txn.provider.uppercase(Locale.ENGLISH)) {
                            "AIRTEL" -> airtelGrossMinor += txn.amountMinor
                            "MTN" -> mtnGrossMinor += txn.amountMinor
                            else -> otherGrossMinor += txn.amountMinor
                        }
                    }
                }
            }
        }

        val netSpendingMinor = (grossExpenseMinor - creditReversalMinor).coerceAtLeast(0L)
        val netIncomeMinor = (grossIncomeMinor - debitReversalMinor).coerceAtLeast(0L)

        val (adjAirtel, adjMtn, adjOther) = if (grossExpenseMinor > 0L && netSpendingMinor < grossExpenseMinor) {
            val scale = netSpendingMinor.toDouble() / grossExpenseMinor.toDouble()
            val scaledAirtel = (airtelGrossMinor * scale).toLong()
            val scaledMtn = (mtnGrossMinor * scale).toLong()
            val remainder = (netSpendingMinor - scaledAirtel - scaledMtn).coerceAtLeast(0L)
            Triple(scaledAirtel, scaledMtn, remainder)
        } else {
            Triple(airtelGrossMinor, mtnGrossMinor, otherGrossMinor)
        }

        val shortLabel = if (i == 0 || cal.get(Calendar.MONTH) == Calendar.JANUARY) {
            monthYearShortFmt.format(Date(start))
        } else {
            monthShortFmt.format(Date(start))
        }

        points.add(
            MonthlySummaryPoint(
                startTimestamp = start,
                endTimestamp = end,
                shortLabel = shortLabel,
                fullLabel = monthFullFmt.format(Date(start)),
                spendingMinor = netSpendingMinor,
                incomeMinor = netIncomeMinor,
                airtelSpendingMinor = adjAirtel,
                mtnSpendingMinor = adjMtn,
                otherSpendingMinor = adjOther,
                feesMinor = feesMinor,
                transactionCount = monthTxns.size,
                spendingTransactionCount = spendingTxnCount
            )
        )

        cal.add(Calendar.MONTH, 1)
    }

    return points
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MonthlySpendingSummaryCard(
    transactions: List<Transaction>,
    isBalancesHidden: Boolean,
    onOpenFullChart: () -> Unit,
    modifier: Modifier = Modifier
) {
    var monthCount by remember { mutableIntStateOf(6) }
    var viewMode by remember { mutableStateOf(MonthlyChartViewMode.SPENDING) }
    var selectedIndex by remember(monthCount, viewMode) { mutableIntStateOf(-1) }

    val points = remember(transactions, monthCount) {
        buildMonthlySummaryPoints(transactions, monthCount)
    }

    val totalSpending = remember(points) { Money.toZmw(points.sumOf { it.spendingMinor }) }
    val totalIncome = remember(points) { Money.toZmw(points.sumOf { it.incomeMinor }) }
    val totalTransactions = remember(points) { points.sumOf { it.transactionCount } }
    val avgMonthlySpending = remember(points) {
        if (points.isNotEmpty()) totalSpending / points.size else 0.0
    }
    val hasAnyActivity = remember(points) {
        points.any { it.spendingMinor > 0L || it.incomeMinor > 0L || it.transactionCount > 0 }
    }

    val revealProgress by animateFloatAsState(
        targetValue = if (hasAnyActivity) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "monthly_summary_reveal"
    )

    val selectedPoint = points.getOrNull(selectedIndex)

    GlassBox(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("monthly_spending_summary_card"),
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
                Text(
                    text = "Monthly Spending Summary",
                    color = SoftWhite,
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(
                    onClick = onOpenFullChart,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianGlassChip)
                        .border(1.dp, GlassBorderDefault, RoundedCornerShape(10.dp))
                        .testTag("monthly_summary_expand_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Open full spending breakdown",
                        tint = ElectricIndigoLight,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val subtitleText = when {
                    selectedPoint != null -> {
                        val amtText = if (isBalancesHidden) "ZMW ••••" else "ZMW ${"%,.2f".format(selectedPoint.spendingAmount)}"
                        "${selectedPoint.fullLabel} • ${selectedPoint.transactionCount} txns • $amtText"
                    }
                    else -> {
                        "${monthCount}M • $totalTransactions txn${if (totalTransactions == 1) "" else "s"} • Tap a bar"
                    }
                }
                Text(
                    text = subtitleText,
                    color = if (selectedPoint != null) NeonCyan else MutedSilver,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(ElectricIndigo.copy(alpha = 0.18f))
                        .border(1.dp, ElectricIndigo.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (isBalancesHidden) "K ••••" else "K ${"%,.0f".format(totalSpending)}",
                        color = ElectricIndigoLight,
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Controls Row: Series Mode (Spending vs In/Out) + Range (6M / 12M)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x99030A12))
                        .border(1.dp, GlassBorderDefault, RoundedCornerShape(12.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MonthlyChartViewMode.entries.forEach { mode ->
                        val isSelected = viewMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 40.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (isSelected) ElectricIndigo else Color.Transparent)
                                .clickable { viewMode = mode }
                                .testTag("monthly_mode_${mode.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                color = if (isSelected) SoftWhite else MutedSilver,
                                fontFamily = DisplayFontFamily,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x99030A12))
                        .border(1.dp, GlassBorderDefault, RoundedCornerShape(12.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(6 to "6M", 12 to "12M").forEach { (count, label) ->
                        val isSelected = monthCount == count
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 44.dp, minHeight = 40.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (isSelected) ElectricIndigo.copy(alpha = 0.85f) else Color.Transparent)
                                .clickable { monthCount = count }
                                .padding(horizontal = 10.dp)
                                .testTag("monthly_range_${count}m"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (isSelected) Color.White else MutedSilver,
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (!hasAnyActivity) {
                EmptyStateGlassCard(
                    icon = Icons.Default.BarChart,
                    title = "No Monthly Activity Yet",
                    description = "Your Airtel Money and MTN MoMo transactions over recent months will appear here automatically."
                )
            } else {
                val maxAmt = when (viewMode) {
                    MonthlyChartViewMode.SPENDING -> (points.maxOfOrNull { it.spendingAmount } ?: 10.0).coerceAtLeast(10.0)
                    MonthlyChartViewMode.IN_VS_OUT -> (points.maxOfOrNull { max(it.spendingAmount, it.incomeAmount) } ?: 10.0).coerceAtLeast(10.0)
                }
                val maxTxnCount = (points.maxOfOrNull { it.transactionCount } ?: 1).coerceAtLeast(1)

                val scrollState = rememberScrollState()
                LaunchedEffect(monthCount, points.size, scrollState.maxValue) {
                    if (scrollState.maxValue > 0) {
                        scrollState.scrollTo(scrollState.maxValue)
                    }
                }

                val yAxisWidth = 44.dp
                val chartHeight = 186.dp

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val plotAvailableWidth = (maxWidth - yAxisWidth).coerceAtLeast(180.dp)
                    val slotMinWidth = if (monthCount <= 6) 44.dp else 46.dp
                    val computedPlotWidth = max(plotAvailableWidth.value, points.size * slotMinWidth.value).dp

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
                            val axisText: (Double) -> String = { v ->
                                if (isBalancesHidden) "•••" else formatMonthlyCompactMoney(v)
                            }
                            Text(axisText(maxAmt), color = SubtleGrey, fontFamily = MonoFontFamily, fontSize = 9.sp)
                            Text(axisText(maxAmt * 0.66), color = SubtleGrey, fontFamily = MonoFontFamily, fontSize = 9.sp)
                            Text(axisText(maxAmt * 0.33), color = SubtleGrey, fontFamily = MonoFontFamily, fontSize = 9.sp)
                            Text(if (isBalancesHidden) "••" else "0", color = SubtleGrey, fontFamily = MonoFontFamily, fontSize = 9.sp)
                        }

                        // Scrollable Bar & Transaction-Trend Plot + X-Axis Labels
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
                                        .pointerInput(points) {
                                            detectTapGestures { offset ->
                                                if (points.isNotEmpty()) {
                                                    val slotWidth = size.width / points.size.toFloat()
                                                    val tapped = (offset.x / slotWidth).toInt().coerceIn(0, points.lastIndex)
                                                    selectedIndex = if (selectedIndex == tapped) -1 else tapped
                                                }
                                            }
                                        }
                                ) {
                                    val w = size.width
                                    val h = size.height
                                    val topPad = 14.dp.toPx()
                                    val usableHeight = h - topPad

                                    // Dashed Horizontal Gridlines (CartesianGrid)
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

                                    // Average Monthly Spending Reference Line in SPENDING mode
                                    if (viewMode == MonthlyChartViewMode.SPENDING && avgMonthlySpending > 0.0) {
                                        val avgY = h - ((avgMonthlySpending / maxAmt).toFloat().coerceIn(0f, 1f) * usableHeight)
                                        drawLine(
                                            color = ElectricIndigoLight.copy(alpha = 0.55f),
                                            start = Offset(0f, avgY),
                                            end = Offset(w, avgY),
                                            strokeWidth = 1.2.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                                        )
                                    }

                                    val slotWidth = w / points.size.toFloat()
                                    val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                                    points.forEachIndexed { index, point ->
                                        val centerX = slotWidth * index + slotWidth / 2f
                                        val isSelected = selectedIndex == index

                                        if (isSelected) {
                                            val highlightW = (slotWidth * 0.78f).coerceAtLeast(26.dp.toPx())
                                            drawRoundRect(
                                                color = ElectricIndigoLight.copy(alpha = 0.16f),
                                                topLeft = Offset(centerX - highlightW / 2f, topPad - 4.dp.toPx()),
                                                size = Size(highlightW, usableHeight + 4.dp.toPx()),
                                                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                                            )
                                        }

                                        if (viewMode == MonthlyChartViewMode.SPENDING) {
                                            val barWidth = (slotWidth * 0.50f).coerceIn(14.dp.toPx(), 28.dp.toPx())
                                            val x = centerX - barWidth / 2f
                                            if (point.spendingAmount <= 0.0) {
                                                drawRoundRect(
                                                    color = Color.White.copy(alpha = 0.10f),
                                                    topLeft = Offset(x, h - 2.dp.toPx()),
                                                    size = Size(barWidth, 2.dp.toPx()),
                                                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                                                )
                                            } else {
                                                val ratio = (point.spendingAmount / maxAmt).toFloat().coerceIn(0f, 1f)
                                                val totalBarH = (ratio * usableHeight * revealProgress).coerceAtLeast(4.dp.toPx())
                                                val barTop = h - totalBarH

                                                val segments = listOf(
                                                    AirtelRed to point.airtelSpendingAmount,
                                                    MtnYellow to point.mtnSpendingAmount,
                                                    CashTeal to point.otherSpendingAmount
                                                ).filter { it.second > 0.0 }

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
                                                        val segFraction = (segAmt / point.spendingAmount).toFloat()
                                                        val segH = (totalBarH * segFraction).coerceAtLeast(2.dp.toPx())
                                                        val segTop = (currentBottom - segH).coerceAtLeast(barTop)
                                                        val isTop = segIdx == segments.lastIndex
                                                        drawRoundRect(
                                                            color = if (isSelected) segColor else segColor.copy(alpha = 0.90f),
                                                            topLeft = Offset(x, segTop),
                                                            size = Size(barWidth, (currentBottom - segTop).coerceAtLeast(1f)),
                                                            cornerRadius = if (isTop) radius else CornerRadius(1.dp.toPx(), 1.dp.toPx())
                                                        )
                                                        currentBottom = segTop - 1.dp.toPx()
                                                    }
                                                }
                                            }
                                        } else {
                                            // Grouped Money In (Green) vs Money Out (Coral/Red)
                                            val pairGap = 3.dp.toPx()
                                            val singleBarW = (slotWidth * 0.28f).coerceIn(8.dp.toPx(), 15.dp.toPx())
                                            val inX = centerX - singleBarW - pairGap / 2f
                                            val outX = centerX + pairGap / 2f

                                            if (point.incomeAmount > 0.0) {
                                                val inRatio = (point.incomeAmount / maxAmt).toFloat().coerceIn(0f, 1f)
                                                val inH = (inRatio * usableHeight * revealProgress).coerceAtLeast(4.dp.toPx())
                                                drawRoundRect(
                                                    brush = Brush.verticalGradient(listOf(RestrainedGreen, RestrainedGreen.copy(alpha = 0.6f))),
                                                    topLeft = Offset(inX, h - inH),
                                                    size = Size(singleBarW, inH),
                                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                                )
                                            } else {
                                                drawRoundRect(
                                                    color = Color.White.copy(alpha = 0.08f),
                                                    topLeft = Offset(inX, h - 2.dp.toPx()),
                                                    size = Size(singleBarW, 2.dp.toPx()),
                                                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                                                )
                                            }

                                            if (point.spendingAmount > 0.0) {
                                                val outRatio = (point.spendingAmount / maxAmt).toFloat().coerceIn(0f, 1f)
                                                val outH = (outRatio * usableHeight * revealProgress).coerceAtLeast(4.dp.toPx())
                                                drawRoundRect(
                                                    brush = Brush.verticalGradient(listOf(RestrainedRed, RestrainedRed.copy(alpha = 0.6f))),
                                                    topLeft = Offset(outX, h - outH),
                                                    size = Size(singleBarW, outH),
                                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                                )
                                            } else {
                                                drawRoundRect(
                                                    color = Color.White.copy(alpha = 0.08f),
                                                    topLeft = Offset(outX, h - 2.dp.toPx()),
                                                    size = Size(singleBarW, 2.dp.toPx()),
                                                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                                                )
                                            }
                                        }
                                    }

                                    // Smooth Cyan Trend Line for Total Transactions Over Time
                                    if (points.size >= 2 && totalTransactions > 0) {
                                        val trendBottom = h - 4.dp.toPx()
                                        val trendUsableH = (usableHeight - 10.dp.toPx()).coerceAtLeast(24.dp.toPx())
                                        val trendOffsets = points.mapIndexed { idx, pt ->
                                            val x = slotWidth * idx + slotWidth / 2f
                                            val ratio = (pt.transactionCount.toFloat() / maxTxnCount.toFloat()).coerceIn(0f, 1f)
                                            val y = trendBottom - (ratio * trendUsableH * revealProgress)
                                            Offset(x, y)
                                        }

                                        val trendPath = Path().apply {
                                            moveTo(trendOffsets[0].x, trendOffsets[0].y)
                                            for (i in 0 until trendOffsets.size - 1) {
                                                val p0 = trendOffsets[i]
                                                val p1 = trendOffsets[i + 1]
                                                val cp1 = Offset(p0.x + (p1.x - p0.x) / 2f, p0.y)
                                                val cp2 = Offset(p0.x + (p1.x - p0.x) / 2f, p1.y)
                                                cubicTo(cp1.x, cp1.y, cp2.x, cp2.y, p1.x, p1.y)
                                            }
                                        }

                                        drawPath(
                                            path = trendPath,
                                            color = NeonCyan.copy(alpha = 0.85f),
                                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                                        )

                                        trendOffsets.forEachIndexed { idx, ptOffset ->
                                            val isSelected = selectedIndex == idx
                                            val dotRadius = if (isSelected) 4.5.dp.toPx() else 3.dp.toPx()
                                            if (isSelected) {
                                                drawCircle(
                                                    color = NeonCyan.copy(alpha = 0.28f),
                                                    radius = 9.dp.toPx(),
                                                    center = ptOffset
                                                )
                                            }
                                            drawCircle(
                                                color = Color(0xFF061629),
                                                radius = dotRadius + 1.2.dp.toPx(),
                                                center = ptOffset
                                            )
                                            drawCircle(
                                                color = NeonCyan,
                                                radius = dotRadius,
                                                center = ptOffset
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // X-Axis Month Labels + Transaction Count badges aligned 1:1 with bars
                            Row(
                                modifier = Modifier
                                    .width(computedPlotWidth)
                                    .defaultMinSize(minHeight = 38.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                points.forEachIndexed { index, point ->
                                    val isSelected = selectedIndex == index
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable {
                                                selectedIndex = if (selectedIndex == index) -1 else index
                                            }
                                            .padding(vertical = 3.dp)
                                            .testTag("monthly_bar_label_$index"),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = point.shortLabel,
                                            color = if (isSelected) SoftWhite else MutedSilver,
                                            fontSize = 9.sp,
                                            lineHeight = 11.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Clip
                                        )
                                        Text(
                                            text = "${point.transactionCount} txn",
                                            color = if (isSelected) NeonCyan else SubtleGrey,
                                            fontFamily = MonoFontFamily,
                                            fontSize = 8.sp,
                                            lineHeight = 10.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Legend Row
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (viewMode == MonthlyChartViewMode.SPENDING) {
                        MonthlyLegendItem("Airtel", AirtelRed)
                        MonthlyLegendItem("MTN MoMo", MtnYellow)
                        if (points.any { it.otherSpendingMinor > 0L }) {
                            MonthlyLegendItem("Other", CashTeal)
                        }
                        val avgLabel = if (isBalancesHidden) "Avg (••••)" else "Avg (${formatMonthlyCompactMoney(avgMonthlySpending)})"
                        MonthlyLegendItem(avgLabel, ElectricIndigoLight, isDashedLine = true)
                        MonthlyLegendItem("Txns ($totalTransactions)", NeonCyan, isTrendLine = true)
                    } else {
                        MonthlyLegendItem(
                            if (isBalancesHidden) "Money In" else "In (${formatMonthlyCompactMoney(totalIncome)})",
                            RestrainedGreen
                        )
                        MonthlyLegendItem(
                            if (isBalancesHidden) "Money Out" else "Out (${formatMonthlyCompactMoney(totalSpending)})",
                            RestrainedRed
                        )
                        MonthlyLegendItem("Txns ($totalTransactions)", NeonCyan, isTrendLine = true)
                    }
                }

                // Selected Month Recharts-Style Inspection Tooltip Card
                if (selectedPoint != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0x990B2940))
                            .border(1.dp, NeonCyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .padding(12.dp)
                            .testTag("monthly_selected_tooltip")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = selectedPoint.fullLabel,
                                    color = SoftWhite,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (isBalancesHidden) "Spent: ZMW ••••" else "Spent: ZMW ${"%,.2f".format(selectedPoint.spendingAmount)}",
                                    color = NeonCyan,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isBalancesHidden) "In: K ••••" else "In: K ${"%,.2f".format(selectedPoint.incomeAmount)}",
                                    color = RestrainedGreen,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${selectedPoint.transactionCount} txn${if (selectedPoint.transactionCount == 1) "" else "s"} (${selectedPoint.spendingTransactionCount} spend)",
                                    color = MutedSilver,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isBalancesHidden) "Airtel: K ••••" else "Airtel: K ${"%,.2f".format(selectedPoint.airtelSpendingAmount)}",
                                    color = AirtelRed,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = if (isBalancesHidden) "MTN: K ••••" else "MTN: K ${"%,.2f".format(selectedPoint.mtnSpendingAmount)}",
                                    color = MtnYellow,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = if (isBalancesHidden) "Fees: K ••••" else "Fees: K ${"%,.2f".format(selectedPoint.feesAmount)}",
                                    color = SubtleGrey,
                                    fontSize = 10.sp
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
private fun MonthlyLegendItem(
    label: String,
    color: Color,
    isDashedLine: Boolean = false,
    isTrendLine: Boolean = false
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        when {
            isDashedLine -> {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.width(5.dp).height(2.dp).background(color))
                    Box(modifier = Modifier.width(5.dp).height(2.dp).background(color))
                }
            }
            isTrendLine -> {
                Box(modifier = Modifier.width(14.dp).height(8.dp), contentAlignment = Alignment.Center) {
                    Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(color))
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(color))
                }
            }
            else -> {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(color)
                )
            }
        }
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            color = MutedSilver,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun formatMonthlyCompactMoney(value: Double): String {
    return when {
        value >= 1_000_000 -> "${"%.1f".format(value / 1_000_000)}M"
        value >= 1_000 -> "${"%.1f".format(value / 1_000)}k"
        else -> "${value.toInt()}"
    }
}
