package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.model.Transaction
import com.example.ui.components.AtmosphericGlassBackground
import com.example.ui.components.EmptyStateGlassCard
import com.example.ui.components.FilterChipItem
import com.example.ui.components.ScreenHeader
import com.example.ui.components.TransactionRowCard
import com.example.ui.dialogs.customTextFieldColors
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.ElectricIndigoLight
import com.example.ui.theme.GlassBorderDefault
import com.example.ui.theme.GlassBorderTop
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.ObsidianDialogSurface
import com.example.ui.theme.ObsidianGlassCard
import com.example.ui.theme.ObsidianGlassChip
import com.example.ui.theme.SoftWhite
import com.example.ui.theme.SubtleGrey
import com.example.ui.viewmodel.SortOrder
import com.example.ui.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun TransactionsScreen(
    state: UiState,
    isBalancesHidden: Boolean = false,
    onSearchChange: (String) -> Unit,
    onProviderFilter: (String) -> Unit,
    onTypeFilter: (String) -> Unit,
    onSortChange: (SortOrder) -> Unit,
    onSelectTransaction: (Transaction) -> Unit
) {
    val timeSdf = remember { SimpleDateFormat("HH:mm", Locale.ENGLISH) }
    val dateHeaderSdf = remember { SimpleDateFormat("EEE, dd MMM yyyy", Locale.ENGLISH) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val hasActiveFilters = state.searchQuery.isNotBlank() ||
        state.providerFilter != "ALL" ||
        state.typeFilter != "ALL"

    val groupedTransactions = remember(state.filteredTransactions) {
        val nowCal = Calendar.getInstance()
        val todayDay = nowCal.get(Calendar.DAY_OF_YEAR)
        val todayYear = nowCal.get(Calendar.YEAR)

        val yestCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val yestDay = yestCal.get(Calendar.DAY_OF_YEAR)
        val yestYear = yestCal.get(Calendar.YEAR)

        state.filteredTransactions.groupBy { txn ->
            val cal = Calendar.getInstance().apply { timeInMillis = txn.transactionDate }
            val day = cal.get(Calendar.DAY_OF_YEAR)
            val year = cal.get(Calendar.YEAR)
            when {
                day == todayDay && year == todayYear -> "Today"
                day == yestDay && year == yestYear -> "Yesterday"
                else -> dateHeaderSdf.format(Date(txn.transactionDate))
            }
        }
    }

    AtmosphericGlassBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .testTag("transactions_screen")
        ) {
            // Sticky Obsidian Glass Search & Filter Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianGlassCard)
                    .border(
                        1.dp,
                        Brush.verticalGradient(listOf(GlassBorderTop, GlassBorderDefault)),
                        RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp)
                    )
                    .clip(RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                ScreenHeader(
                    titleLeading = "RECENT",
                    titleAccent = "ACTIVITY",
                    subtitle = "${state.filteredTransactions.size} item${if (state.filteredTransactions.size == 1) "" else "s"} • ${
                        if (isBalancesHidden) "ZMW ••••" else "ZMW ${"%,.2f".format(state.filteredTransactions.sumOf { it.amount })}"
                    }"
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = onSearchChange,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("activity_search_input"),
                        placeholder = {
                            Text(
                                "Search name, reference, amount...",
                                color = SubtleGrey,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                tint = ElectricIndigoLight,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            if (state.searchQuery.isNotBlank()) {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(
                                        Icons.Default.Clear,
                                        contentDescription = "Clear search",
                                        tint = MutedSilver,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = customTextFieldColors()
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Box {
                        IconButton(
                            onClick = { sortMenuExpanded = true },
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(ObsidianGlassChip)
                                .border(1.dp, GlassBorderDefault, RoundedCornerShape(14.dp))
                                .testTag("activity_sort_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort transactions", tint = SoftWhite)
                        }

                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false },
                            containerColor = ObsidianDialogSurface
                        ) {
                            listOf(
                                SortOrder.NEWEST to "Newest First",
                                SortOrder.OLDEST to "Oldest First",
                                SortOrder.HIGHEST to "Highest Amount",
                                SortOrder.LOWEST to "Lowest Amount"
                            ).forEach { (order, label) ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = label,
                                            color = if (state.sortOrder == order) ElectricIndigoLight else SoftWhite,
                                            fontWeight = if (state.sortOrder == order) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    trailingIcon = if (state.sortOrder == order) {
                                        { Icon(Icons.Default.Check, contentDescription = null, tint = ElectricIndigoLight, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    onClick = {
                                        onSortChange(order)
                                        sortMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Filter Chips Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasActiveFilters) {
                        Row(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(Color(0x26EF4444))
                                .border(1.dp, Color(0x55EF4444), RoundedCornerShape(11.dp))
                                .clickable {
                                    onSearchChange("")
                                    onProviderFilter("ALL")
                                    onTypeFilter("ALL")
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = "Reset filters", tint = SoftWhite, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reset", color = SoftWhite, fontFamily = DisplayFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    listOf(
                        "ALL" to "All Wallets",
                        "AIRTEL" to "Airtel",
                        "MTN" to "MTN",
                        "BANK" to "Bank",
                        "CARD" to "Card"
                    ).forEach { (code, label) ->
                        FilterChipItem(
                            label = label,
                            isSelected = state.providerFilter == code,
                            onClick = { onProviderFilter(code) }
                        )
                    }

                    Box(
                        modifier = Modifier
                            .height(22.dp)
                            .width(1.dp)
                            .background(GlassBorderDefault)
                    )

                    listOf(
                        "ALL" to "All Types",
                        "INCOME" to "Money In",
                        "EXPENSE" to "Money Out",
                        "INTERNAL" to "Transfers",
                        "WITHDRAWAL" to "Cash Out"
                    ).forEach { (code, label) ->
                        FilterChipItem(
                            label = label,
                            isSelected = state.typeFilter == code,
                            onClick = { onTypeFilter(code) }
                        )
                    }
                }
            }

            // Grouped Transactions List
            if (state.filteredTransactions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateGlassCard(
                        icon = Icons.Default.FilterList,
                        title = "No Matching Transactions",
                        description = if (hasActiveFilters) {
                            "No activity matches your current search or filter selection."
                        } else {
                            "No transactions recorded for this period yet."
                        }
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    groupedTransactions.forEach { (dateLabel, txns) ->
                        item(key = "header_$dateLabel") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, bottom = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = dateLabel.uppercase(),
                                    color = MutedSilver,
                                    fontFamily = DisplayFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                )
                                Text(
                                    text = "${txns.size} item${if (txns.size == 1) "" else "s"}",
                                    color = SubtleGrey,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp
                                )
                            }
                        }
                        items(txns, key = { it.id }) { txn ->
                            TransactionRowCard(
                                transaction = txn,
                                dateFormatted = timeSdf.format(Date(txn.transactionDate)),
                                onClick = { onSelectTransaction(txn) },
                                showReference = true,
                                hideAmount = isBalancesHidden
                            )
                        }
                    }
                }
            }
        }
    }
}
