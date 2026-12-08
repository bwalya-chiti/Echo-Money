package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.accounting.WalletIntegrityReport
import com.example.data.model.Money
import com.example.data.model.ReconciliationDiscrepancy
import com.example.data.model.Transaction
import com.example.ui.components.AtmosphericGlassBackground
import com.example.ui.components.EmptyStateGlassCard
import com.example.ui.components.GlassBox
import com.example.ui.components.ProviderBadge
import com.example.ui.components.ScreenHeader
import com.example.ui.dialogs.customTextFieldColors
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.ElectricIndigo
import com.example.ui.theme.ElectricIndigoLight
import com.example.ui.theme.GlassBorderDefault
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.ObsidianBlack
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
fun ReviewCentreScreen(
    uiState: UiState,
    onResolveReview: (Long, Boolean, String?) -> Unit,
    onResolveDiscrepancy: (Long, String) -> Unit,
    onSyncToReportedSms: (String) -> Unit = {},
    onApproveAllReviews: () -> Unit = {},
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        "To Confirm (${uiState.reviewItems.size})",
        "Balance Issues (${uiState.discrepancies.size})"
    )

    AtmosphericGlassBackground(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag("review_centre_screen")
        ) {
            ScreenHeader(
                titleLeading = "ITEMS TO",
                titleAccent = "CHECK",
                subtitle = "Confirm unclear messages and balance mismatches",
                onBack = onBack
            )

            Spacer(modifier = Modifier.height(16.dp))

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = ObsidianBlack,
                contentColor = ElectricIndigoLight,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = ElectricIndigoLight
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, GlassBorderDefault, RoundedCornerShape(14.dp))
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = {
                            Text(
                                text = title,
                                color = if (selectedTab == index) ElectricIndigoLight else MutedSilver,
                                fontFamily = DisplayFontFamily,
                                fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 12.sp
                            )
                        },
                        modifier = Modifier.testTag("review_tab_$index")
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (selectedTab == 0) {
                if (uiState.reviewItems.isEmpty()) {
                    EmptyStateGlassCard(
                        icon = Icons.Default.Check,
                        title = "Everything Looks Good",
                        description = "No transactions need checking right now. All messages were read clearly."
                    )
                } else {
                    if (uiState.reviewItems.size > 1) {
                        Button(
                            onClick = onApproveAllReviews,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricIndigo),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("approve_all_reviews_button")
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Approve All (${uiState.reviewItems.size})",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("pending_reviews_list")
                    ) {
                        items(uiState.reviewItems, key = { it.id }) { item ->
                            ReviewItemCard(
                                transaction = item,
                                onApprove = { onResolveReview(item.id, true, null) },
                                onReject = { onResolveReview(item.id, false, null) }
                            )
                        }
                    }
                }
            } else {
                if (uiState.discrepancies.isEmpty()) {
                    EmptyStateGlassCard(
                        icon = Icons.Default.Check,
                        title = "All Balances Match",
                        description = "No balance issues found. Your wallet balances match your SMS statements."
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("discrepancies_list")
                    ) {
                        items(uiState.discrepancies, key = { it.id }) { discrepancy ->
                            val integrity = when (discrepancy.provider.uppercase(Locale.ENGLISH)) {
                                "AIRTEL" -> uiState.metrics.airtelIntegrity
                                "MTN" -> uiState.metrics.mtnIntegrity
                                else -> null
                            }
                            DiscrepancyCard(
                                discrepancy = discrepancy,
                                integrity = integrity,
                                onSyncToSms = { onSyncToReportedSms(discrepancy.provider) },
                                onResolve = { notes -> onResolveDiscrepancy(discrepancy.id, notes) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReviewItemCard(
    transaction: Transaction,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    val sdf = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.ENGLISH)
    val dateStr = sdf.format(Date(transaction.transactionDate))

    GlassBox(
        shape = RoundedCornerShape(18.dp),
        borderBrush = Brush.verticalGradient(listOf(RestrainedYellow.copy(alpha = 0.5f), GlassBorderDefault)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("review_item_${transaction.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                ProviderBadge(provider = transaction.provider)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = transaction.categoryName,
                    color = SoftWhite,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = Money.formatSigned(transaction.amountMinor, transaction.direction),
                    color = if (transaction.direction == "CREDIT") RestrainedGreen else RestrainedRed,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(RestrainedYellow.copy(alpha = 0.12f))
                    .border(1.dp, RestrainedYellow.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = RestrainedYellow,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = transaction.reviewReason ?: "Please confirm this transaction",
                    color = RestrainedYellow,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            if (!transaction.rawSms.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(text = "Original SMS Message", color = SubtleGrey, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = transaction.rawSms,
                    color = MutedSilver,
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    maxLines = 3
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "$dateStr • Ref: ${transaction.transactionReference ?: "None"}",
                color = SubtleGrey,
                fontSize = 11.sp
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onReject,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RestrainedRed),
                    border = BorderStroke(1.dp, RestrainedRed.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("reject_button_${transaction.id}")
                ) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ignore", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onApprove,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricIndigo),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("approve_button_${transaction.id}")
                ) {
                    Icon(imageVector = Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Confirm & Save", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun DiscrepancyCard(
    discrepancy: ReconciliationDiscrepancy,
    integrity: WalletIntegrityReport? = null,
    onSyncToSms: () -> Unit = {},
    onResolve: (String) -> Unit
) {
    val sdf = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.ENGLISH)
    val dateStr = sdf.format(Date(discrepancy.timestamp))
    var showResolveInput by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("Marked as resolved") }

    val diffLabel = if (discrepancy.discrepancyMinor >= 0L) {
        "Diff: +${Money.formatShort(discrepancy.discrepancyMinor)}"
    } else {
        "Diff: -${Money.formatShort(-discrepancy.discrepancyMinor)}"
    }

    GlassBox(
        shape = RoundedCornerShape(18.dp),
        borderBrush = Brush.verticalGradient(listOf(RestrainedRed.copy(alpha = 0.5f), GlassBorderDefault)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("discrepancy_item_${discrepancy.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = RestrainedRed,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${discrepancy.provider} Balance Mismatch",
                    color = SoftWhite,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = diffLabel,
                    color = RestrainedRed,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Latest SMS Balance", color = SubtleGrey, fontSize = 11.sp)
                    Text(
                        Money.format(discrepancy.reportedBalanceMinor),
                        color = RestrainedGreen,
                        fontFamily = MonoFontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Calculated Balance", color = SubtleGrey, fontSize = 11.sp)
                    Text(
                        Money.format(discrepancy.calculatedBalanceMinor),
                        color = if (discrepancy.calculatedBalanceMinor < 0L) RestrainedYellow else SoftWhite,
                        fontFamily = MonoFontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "$dateStr${if (discrepancy.transactionReference != null) " • Ref: ${discrepancy.transactionReference}" else ""}",
                color = SubtleGrey,
                fontSize = 11.sp
            )

            if (integrity != null) {
                Spacer(modifier = Modifier.height(10.dp))
                val isChainClean = !integrity.hasChainGaps
                val noteColor = if (isChainClean) ElectricIndigoLight else RestrainedYellow
                val diagnosticText = when {
                    integrity.hasChainGaps -> {
                        val gapCount = integrity.chainBreaks.size
                        val firstGap = integrity.chainBreaks.first()
                        "$gapCount missing or unrecorded SMS gap${if (gapCount == 1) "" else "s"} detected (e.g. ${Money.format(firstGap.gapMinor)} before ${firstGap.currentReference ?: "recent txn"}). Sync below to match your live SMS balance."
                    }
                    integrity.impliedOpeningFromLatestSmsMinor != null -> {
                        "All ${integrity.postedTransactionCount} recorded SMS match sequentially. Your starting balance before the oldest SMS was ${Money.format(integrity.impliedOpeningFromLatestSmsMinor)}."
                    }
                    else -> null
                }
                if (diagnosticText != null) {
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
                            imageVector = Icons.Default.Info,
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

            AnimatedVisibility(visible = showResolveInput) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Note (Optional)") },
                        colors = customTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { onResolve(notes.ifBlank { "Marked as resolved" }) },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricIndigo),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .align(Alignment.End)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("confirm_resolve_${discrepancy.id}")
                    ) {
                        Text("Confirm Dismiss", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (!showResolveInput) {
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = onSyncToSms,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricIndigo,
                        contentColor = SoftWhite
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("sync_discrepancy_button_${discrepancy.id}")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Sync Balance to SMS (${Money.formatShort(discrepancy.reportedBalanceMinor)})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showResolveInput = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MutedSilver),
                    border = BorderStroke(1.dp, GlassBorderDefault),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("resolve_button_${discrepancy.id}")
                ) {
                    Text("Dismiss Without Adjusting", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}
