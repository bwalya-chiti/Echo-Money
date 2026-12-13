package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ReconciliationStatus
import com.example.data.model.Transaction
import com.example.ui.theme.AbsoluteBlack
import com.example.ui.theme.AirtelRed
import com.example.ui.theme.AirtelRedGlass
import com.example.ui.theme.CashTeal
import com.example.ui.theme.CashTealGlass
import com.example.ui.theme.DeepBlack
import com.example.ui.theme.DeepOceanBlue
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.ElectricIndigo
import com.example.ui.theme.ElectricIndigoLight
import com.example.ui.theme.ElectricTurquoise
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.EmeraldTeal
import com.example.ui.theme.GlassBlue
import com.example.ui.theme.GlassBorderBrush
import com.example.ui.theme.GlassBorderDefault
import com.example.ui.theme.GlassBorderTop
import com.example.ui.theme.IceWhite
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.MtnYellow
import com.example.ui.theme.MtnYellowGlass
import com.example.ui.theme.MutedBlueGrey
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.ObsidianCardGradient
import com.example.ui.theme.ObsidianGlassChip
import com.example.ui.theme.OceanAzure
import com.example.ui.theme.RestrainedGreen
import com.example.ui.theme.RestrainedRed
import com.example.ui.theme.RestrainedYellow
import com.example.ui.theme.ReversalAmber
import com.example.ui.theme.SignalRed
import com.example.ui.theme.SoftWhite
import com.example.ui.theme.SubtleGrey

@Composable
fun AtmosphericGlassBackground(
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") showWatermark: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(MidnightNavy, Color(0xFF071C32), MidnightNavy)
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height

            // Soft Electric Turquoise top-right ambient illumination
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ElectricTurquoise.copy(alpha = 0.13f), Color.Transparent),
                    center = Offset(width * 0.88f, height * 0.08f),
                    radius = width * 0.72f
                )
            )

            // Subtle Emerald Teal & Deep Ocean Blue lower depth wash
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(EmeraldTeal.copy(alpha = 0.12f), Color.Transparent),
                    center = Offset(width * 0.12f, height * 0.72f),
                    radius = width * 0.68f
                )
            )

            // Geometric sonar echo rings in restrained turquoise
            val ringCenter = Offset(width * 0.85f, height * 0.10f)
            drawCircle(
                color = IceWhite.copy(alpha = 0.03f),
                radius = width * 0.36f,
                center = ringCenter,
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = ElectricTurquoise.copy(alpha = 0.055f),
                radius = width * 0.54f,
                center = ringCenter,
                style = Stroke(width = 1.dp.toPx())
            )
        }

        content()
    }
}

@Composable
fun GlassBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    borderBrush: Brush = GlassBorderBrush,
    backgroundBrush: Brush = ObsidianCardGradient,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val baseModifier = modifier
        .clip(shape)
        .background(backgroundBrush)
        .border(BorderStroke(1.dp, borderBrush), shape)
    val finalModifier = if (onClick != null) {
        baseModifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
    } else {
        baseModifier
    }
    Box(
        modifier = finalModifier,
        content = content
    )
}

@Composable
fun ScreenHeader(
    titleLeading: String,
    titleAccent: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    trailingContent: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(ObsidianGlassChip)
                        .border(1.dp, GlassBorderDefault, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = SoftWhite
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
            }
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = titleLeading,
                        color = SoftWhite,
                        style = MaterialTheme.typography.headlineMedium,
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (titleAccent.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = titleAccent,
                            color = ElectricIndigoLight,
                            style = MaterialTheme.typography.headlineMedium,
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        color = MutedSilver,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, content = trailingContent)
        }
    }
}

@Composable
fun ProviderBadge(
    provider: String,
    modifier: Modifier = Modifier
) {
    val (glassBg, accentColor, label) = when (provider.uppercase()) {
        "AIRTEL" -> Triple(AirtelRedGlass, AirtelRed, "AIRTEL")
        "MTN" -> Triple(MtnYellowGlass, MtnYellow, "MTN")
        "BANK" -> Triple(Color(0x2438BDF8), OceanAzure, "BANK")
        "CARD" -> Triple(Color(0x2424D6CE), ElectricTurquoise, "CARD")
        "CASH" -> Triple(CashTealGlass, CashTeal, "CASH")
        else -> Triple(Color(0x20FFFFFF), SoftWhite, provider.uppercase())
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(glassBg)
            .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(accentColor)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            color = accentColor,
            fontFamily = DisplayFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun ReconciliationStatusBadge(
    status: String,
    modifier: Modifier = Modifier
) {
    val normalized = status.uppercase()
    val (color, label) = when (normalized) {
        ReconciliationStatus.VERIFIED -> EmeraldGreen to "Verified"
        ReconciliationStatus.CALCULATED -> ElectricTurquoise to "Calculated"
        ReconciliationStatus.ESTIMATED -> ReversalAmber to "Estimated"
        ReconciliationStatus.PENDING -> ReversalAmber to "Pending"
        ReconciliationStatus.UNRESOLVED, "DISCREPANCY" -> SignalRed to "Needs Review"
        ReconciliationStatus.REVERSED -> ReversalAmber to "Reversed"
        ReconciliationStatus.DUPLICATE -> MutedBlueGrey to "Duplicate"
        else -> MutedBlueGrey to normalized.lowercase().replaceFirstChar { it.uppercase() }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.38f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            color = color,
            fontFamily = DisplayFontFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun FilterChipItem(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) EmeraldTeal else DeepOceanBlue.copy(alpha = 0.85f),
        animationSpec = tween(180),
        label = "chip_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) ElectricTurquoise else GlassBorderDefault,
        animationSpec = tween(180),
        label = "chip_border"
    )
    val textColor by animateColorAsState(
        targetValue = if (isSelected) IceWhite else MutedBlueGrey,
        animationSpec = tween(180),
        label = "chip_text"
    )

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 38.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(11.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontFamily = DisplayFontFamily,
            fontSize = 12.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun MetricTile(
    title: String,
    amount: Double,
    isPositive: Boolean? = null,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    hideAmount: Boolean = false
) {
    val accentColor = when (isPositive) {
        true -> RestrainedGreen
        false -> RestrainedRed
        null -> ElectricIndigoLight
    }
    val textColor = when (isPositive) {
        true -> RestrainedGreen
        false -> RestrainedRed
        null -> SoftWhite
    }

    GlassBox(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        borderBrush = Brush.verticalGradient(listOf(GlassBorderTop, GlassBorderDefault))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Text(
                    text = title,
                    color = MutedSilver,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (hideAmount) "ZMW •••••" else "ZMW ${"%,.2f".format(amount)}",
                color = textColor,
                fontFamily = MonoFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    color = SubtleGrey,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun TransactionDirectionAvatar(
    transaction: Transaction,
    modifier: Modifier = Modifier
) {
    val isFailed = transaction.status == "FAILED"
    val isReversal = transaction.transactionType == "REVERSAL" || transaction.transactionType == "REFUND"
    val isNeutral = isFailed || transaction.transactionType == "BALANCE_UPDATE" || transaction.direction == "NONE"
    val isIncome = transaction.direction == "CREDIT" && !transaction.isInternalTransfer && transaction.transactionType != "LOAN_DISBURSEMENT" && !isReversal
    val isWithdrawal = transaction.transactionType == "CASH_WITHDRAWAL"
    val isLoan = transaction.transactionType == "LOAN_DISBURSEMENT" || transaction.transactionType == "LOAN_REPAYMENT"

    val (icon, tint) = when {
        isNeutral -> Icons.Default.Close to MutedBlueGrey
        isReversal -> Icons.Default.SwapHoriz to ReversalAmber
        transaction.isInternalTransfer -> Icons.Default.SwapHoriz to ElectricTurquoise
        isWithdrawal -> Icons.Default.Payments to SignalRed
        isLoan -> Icons.Default.AccountBalance to ReversalAmber
        isIncome -> Icons.Default.ArrowDownward to EmeraldGreen
        else -> Icons.Default.ArrowUpward to SignalRed
    }

    val providerColor = when (transaction.provider.uppercase()) {
        "AIRTEL" -> AirtelRed
        "MTN" -> MtnYellow
        "BANK" -> OceanAzure
        "CARD" -> ElectricTurquoise
        "CASH" -> CashTeal
        else -> ElectricTurquoise
    }

    Box(modifier = modifier.size(42.dp)) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tint.copy(alpha = 0.16f))
                .border(1.dp, tint.copy(alpha = 0.34f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
        }
        // Small carrier dot indicator
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(12.dp)
                .clip(CircleShape)
                .background(MidnightNavy)
                .padding(2.dp)
                .clip(CircleShape)
                .background(providerColor)
        )
    }
}

@Composable
fun TransactionRowCard(
    transaction: Transaction,
    dateFormatted: String,
    onClick: () -> Unit,
    showReference: Boolean = false,
    hideAmount: Boolean = false
) {
    val isFailed = transaction.status == "FAILED"
    val isReversal = transaction.transactionType == "REVERSAL" || transaction.transactionType == "REFUND"
    val isNeutral = isFailed || transaction.transactionType == "BALANCE_UPDATE" || transaction.direction == "NONE"
    val isIncome = transaction.direction == "CREDIT" && !transaction.isInternalTransfer && !isReversal
    val isWithdrawal = transaction.transactionType == "CASH_WITHDRAWAL"
    val isLoan = transaction.transactionType == "LOAN_DISBURSEMENT"

    val amountColor = when {
        isNeutral -> MutedBlueGrey
        isReversal -> ReversalAmber
        transaction.isInternalTransfer -> ElectricTurquoise
        isWithdrawal -> SignalRed
        isIncome -> EmeraldGreen
        else -> SignalRed
    }
    val prefix = when {
        isFailed -> "✕ "
        isNeutral -> ""
        isReversal -> "↺ "
        transaction.isInternalTransfer -> "⇄ "
        isWithdrawal -> "⇊ "
        isIncome -> "+ "
        else -> "- "
    }

    val counterparty = transaction.recipient?.trim()?.takeIf { it.isNotEmpty() && it != "." }
        ?: transaction.sender?.trim()?.takeIf { it.isNotEmpty() && it != "." }
        ?: transaction.merchantOrAgent?.trim()?.takeIf { it.isNotEmpty() && it != "." }
        ?: transaction.description?.trim()?.takeIf { it.isNotEmpty() && it != "." }
        ?: transaction.categoryName.trim().takeIf { it.isNotEmpty() && it != "." }
        ?: when (transaction.transactionType) {
            "CASH_WITHDRAWAL" -> "Cash Withdrawal"
            "LOAN_DISBURSEMENT" -> "Loan Advance"
            "LOAN_REPAYMENT" -> "Loan Repayment"
            "MERCHANT_PAYMENT" -> "Merchant Payment"
            "INTERNAL_TRANSFER" -> "Internal Transfer"
            "INCOMING_TRANSFER" -> "Received Transfer"
            "OUTGOING_TRANSFER" -> "Sent Transfer"
            "FEE" -> "Transaction Charge"
            "REVERSAL" -> "Reversal"
            "BALANCE_UPDATE" -> "Balance Check"
            else -> if (transaction.direction == "CREDIT") "Received Money" else "Mobile Payment"
        }

    GlassBox(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        borderBrush = Brush.verticalGradient(listOf(GlassBorderDefault, Color(0x0AFFFFFF))),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TransactionDirectionAvatar(transaction = transaction)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = counterparty,
                        color = if (isFailed) MutedSilver else SoftWhite,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = transaction.provider,
                            color = when (transaction.provider.uppercase()) {
                                "AIRTEL" -> AirtelRed
                                "MTN" -> MtnYellow
                                "BANK" -> OceanAzure
                                "CARD" -> ElectricTurquoise
                                "CASH" -> CashTeal
                                else -> MutedSilver
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = " • ${transaction.categoryName} • $dateFormatted",
                            color = SubtleGrey,
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (showReference && !transaction.transactionReference.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "TID: ${transaction.transactionReference}",
                                color = MutedSilver.copy(alpha = 0.7f),
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (transaction.reconciliationStatus == ReconciliationStatus.UNRESOLVED ||
                                transaction.reconciliationStatus == ReconciliationStatus.ESTIMATED
                            ) {
                                ReconciliationStatusBadge(status = transaction.reconciliationStatus)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (hideAmount) "ZMW ••••" else "${prefix}ZMW ${"%,.2f".format(transaction.amount)}",
                    color = amountColor,
                    fontFamily = MonoFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(modifier = Modifier.height(2.dp))
                when {
                    isFailed -> Text("FAILED", color = SignalRed, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    transaction.reconciliationStatus == ReconciliationStatus.DUPLICATE -> Text("Duplicate", color = MutedBlueGrey, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    transaction.reconciliationStatus == ReconciliationStatus.UNRESOLVED -> Text("Unresolved", color = SignalRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    isReversal -> Text("Reversal", color = ReversalAmber, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    transaction.isInternalTransfer -> Text("Internal", color = ElectricTurquoise, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    isWithdrawal -> Text("Cash Out", color = SignalRed.copy(alpha = 0.85f), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    isLoan -> Text("Loan", color = ReversalAmber, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    transaction.totalChargesMinor > 0L -> Text("+K${"%.2f".format(transaction.totalCharges)} charges", color = SubtleGrey, fontSize = 10.sp)
                    !showReference && !transaction.transactionReference.isNullOrBlank() && transaction.balanceAfterMinor == null -> Text(
                        transaction.transactionReference.take(10),
                        color = SubtleGrey,
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp
                    )
                }
                if (!isFailed && transaction.balanceAfterMinor != null) {
                    Text(
                        text = if (hideAmount) "Bal: K••••" else "Bal: K${"%,.2f".format(transaction.balanceAfter ?: 0.0)}",
                        color = MutedSilver.copy(alpha = 0.85f),
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyStateGlassCard(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    GlassBox(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        borderBrush = Brush.verticalGradient(listOf(GlassBorderTop, GlassBorderDefault))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(ElectricIndigo.copy(alpha = 0.14f))
                    .border(1.dp, ElectricIndigo.copy(alpha = 0.3f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = ElectricIndigoLight,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                color = SoftWhite,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = description,
                color = MutedSilver,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center
            )
            if (action != null) {
                Spacer(modifier = Modifier.height(16.dp))
                action()
            }
        }
    }
}
