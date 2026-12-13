package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.EchoMoneyApplication
import com.example.data.accounting.CostOfMoneyPeriodFilter
import com.example.data.accounting.CostOfMoneySummary
import com.example.data.accounting.DailyFinancialStatement
import com.example.data.accounting.ReconciliationEngine
import com.example.data.accounting.ReportingEngine
import com.example.data.accounting.WalletIntegrityReport
import com.example.data.accounting.WalletSequenceAuditResult
import com.example.data.model.Account
import com.example.data.model.BalanceAdjustment
import com.example.data.model.Money
import com.example.data.model.ReconciliationDiscrepancy
import com.example.data.model.ReconciliationRecord
import com.example.data.model.SmsLog
import com.example.data.model.TariffRule
import com.example.data.model.Transaction
import com.example.data.repository.IngestionResult
import com.example.data.repository.StatementCsvImportSummary
import com.example.security.SecurityManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

enum class FilterPeriod {
    TODAY, THIS_WEEK, THIS_MONTH, LAST_MONTH, ALL
}

enum class SortOrder {
    NEWEST, OLDEST, HIGHEST, LOWEST
}

data class FinancialMetrics(
    val combinedBalance: Double = 0.0,
    val airtelReportedBalance: Double = 0.0,
    val airtelCalculatedBalance: Double = 0.0,
    val airtelReconciliationDiff: Double = 0.0,
    val mtnReportedBalance: Double = 0.0,
    val mtnCalculatedBalance: Double = 0.0,
    val mtnReconciliationDiff: Double = 0.0,
    val bankReportedBalance: Double = 0.0,
    val bankCalculatedBalance: Double = 0.0,
    val bankReconciliationDiff: Double = 0.0,
    val cardReportedBalance: Double = 0.0,
    val cardCalculatedBalance: Double = 0.0,
    val cardReconciliationDiff: Double = 0.0,
    val combinedBalanceMinor: Long = 0L,
    val airtelReportedBalanceMinor: Long = 0L,
    val airtelCalculatedBalanceMinor: Long = 0L,
    val airtelReconciliationDiffMinor: Long = 0L,
    val mtnReportedBalanceMinor: Long = 0L,
    val mtnCalculatedBalanceMinor: Long = 0L,
    val mtnReconciliationDiffMinor: Long = 0L,
    val bankReportedBalanceMinor: Long = 0L,
    val bankCalculatedBalanceMinor: Long = 0L,
    val bankReconciliationDiffMinor: Long = 0L,
    val cardReportedBalanceMinor: Long = 0L,
    val cardCalculatedBalanceMinor: Long = 0L,
    val cardReconciliationDiffMinor: Long = 0L,
    val airtelIntegrity: WalletIntegrityReport? = null,
    val mtnIntegrity: WalletIntegrityReport? = null,
    val bankIntegrity: WalletIntegrityReport? = null,
    val cardIntegrity: WalletIntegrityReport? = null,
    val cashCalculatedBalance: Double = 0.0,
    val hasReconciliationDiscrepancy: Boolean = false,
    val hasAirtelReportedBalance: Boolean = false,
    val hasMtnReportedBalance: Boolean = false,
    val hasBankReportedBalance: Boolean = false,
    val hasCardReportedBalance: Boolean = false,
    val hasBankActivity: Boolean = false,
    val hasCardActivity: Boolean = false,
    val periodIncome: Double = 0.0,
    val periodExpenses: Double = 0.0,
    val periodWithdrawals: Double = 0.0,
    val periodInternalTransfers: Double = 0.0,
    val periodFees: Double = 0.0,
    val periodNetCashFlow: Double = 0.0
)

data class UiState(
    val accounts: List<Account> = emptyList(),
    val transactions: List<Transaction> = emptyList(),
    val filteredTransactions: List<Transaction> = emptyList(),
    val reviewItems: List<Transaction> = emptyList(),
    val discrepancies: List<ReconciliationDiscrepancy> = emptyList(),
    val auditEvents: List<com.example.data.model.AuditEvent> = emptyList(),
    val tariffRules: List<TariffRule> = emptyList(),
    val reconciliationRecords: List<ReconciliationRecord> = emptyList(),
    val balanceAdjustments: List<BalanceAdjustment> = emptyList(),
    val walletSequenceAudits: Map<String, WalletSequenceAuditResult> = emptyMap(),
    val systemDiagnostics: com.example.data.repository.SystemDiagnostics? = null,
    val dailyStatement: DailyFinancialStatement? = null,
    val costOfMoneyPeriod: CostOfMoneyPeriodFilter = CostOfMoneyPeriodFilter.MONTH,
    val costOfMoneyCustomStartMs: Long? = null,
    val costOfMoneyCustomEndMs: Long? = null,
    val costOfMoneySummary: CostOfMoneySummary = ReportingEngine.calculateCostOfMoney(emptyList()),
    val metrics: FinancialMetrics = FinancialMetrics(),
    val selectedPeriod: FilterPeriod = FilterPeriod.THIS_MONTH,
    val searchQuery: String = "",
    val providerFilter: String = "ALL", // ALL, AIRTEL, MTN, BANK, CARD
    val typeFilter: String = "ALL", // ALL, INCOME, EXPENSE, INTERNAL, WITHDRAWAL
    val sortOrder: SortOrder = SortOrder.NEWEST,
    val smsLogs: List<SmsLog> = emptyList(),
    val isSmsPermissionGranted: Boolean = false,
    val isNotificationPermissionGranted: Boolean = true,
    val isSoundNotificationsEnabled: Boolean = true,
    val isHandsFreeProcessingEnabled: Boolean = true,
    val messageSnackbar: String? = null,
    val isPinLocked: Boolean = false,
    val isPinConfigured: Boolean = false,
    val isBiometricConfigured: Boolean = false,
    val isDashboardGated: Boolean = false,
    val isSessionAuthenticated: Boolean = false,
    val localBackups: List<com.example.backup.LocalBackupFile> = emptyList(),
    val autoBackupSchedule: String = "DAILY",
    val lastAutoBackupTimestamp: Long? = null,
    val isBackupBusy: Boolean = false,
    val backupProgressMessage: String? = null
)

class EchoMoneyViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as EchoMoneyApplication).repository
    val securityManager = SecurityManager(application)
    val backupManager = com.example.backup.BackupManager(application)

    private val _selectedPeriod = MutableStateFlow(FilterPeriod.THIS_MONTH)
    private val _costOfMoneyPeriod = MutableStateFlow(CostOfMoneyPeriodFilter.MONTH)
    private val _costOfMoneyCustomRange = MutableStateFlow<Pair<Long?, Long?>>(null to null)
    private val _searchQuery = MutableStateFlow("")
    private val _providerFilter = MutableStateFlow("ALL")
    private val _typeFilter = MutableStateFlow("ALL")
    private val _sortOrder = MutableStateFlow(SortOrder.NEWEST)
    private val _isSmsPermissionGranted = MutableStateFlow(false)
    private val _isNotificationPermissionGranted = MutableStateFlow(
        com.example.sms.NotificationHelper.hasNotificationPermission(application)
    )
    private val _isSoundNotificationsEnabled = MutableStateFlow(securityManager.isSoundNotificationsEnabled())
    private val _isHandsFreeProcessingEnabled = MutableStateFlow(securityManager.isHandsFreeProcessingEnabled())
    private val _messageSnackbar = MutableStateFlow<String?>(null)
    private val _localBackups = MutableStateFlow<List<com.example.backup.LocalBackupFile>>(emptyList())
    private val _autoBackupSchedule = MutableStateFlow("DAILY")
    private val _lastAutoBackupTimestamp = MutableStateFlow<Long?>(null)
    private val _isBackupBusy = MutableStateFlow(false)
    private val _backupProgressMessage = MutableStateFlow<String?>(null)
    private val _dailyStatement = MutableStateFlow<DailyFinancialStatement?>(null)
    private val _systemDiagnostics = MutableStateFlow<com.example.data.repository.SystemDiagnostics?>(null)
    private val _navTarget = MutableStateFlow<String?>(null)
    private val _isSessionAuthenticated = MutableStateFlow(false)
    @Volatile private var lastAutoScanTimestampMs: Long = 0L
    @Volatile private var isAutoScanInProgress: Boolean = false
    val navTarget = _navTarget.asStateFlow()

    fun setNavTarget(target: String?) {
        _navTarget.value = target
    }

    fun clearNavTarget() {
        _navTarget.value = null
    }

    val uiState: StateFlow<UiState> = combine(
        combine<Any?, StatePackA>(
            repository.accountsFlow,
            repository.transactionsFlow,
            repository.smsLogsFlow,
            repository.reviewNeededFlow,
            repository.discrepanciesFlow,
            repository.auditEventsFlow,
            repository.tariffRulesFlow,
            repository.reconciliationRecordsFlow,
            repository.balanceAdjustmentsFlow
        ) { args: Array<Any?> ->
            @Suppress("UNCHECKED_CAST")
            StatePackA(
                args[0] as List<Account>,
                args[1] as List<Transaction>,
                args[2] as List<SmsLog>,
                args[3] as List<Transaction>,
                args[4] as List<ReconciliationDiscrepancy>,
                args[5] as List<com.example.data.model.AuditEvent>,
                args[6] as List<TariffRule>,
                args[7] as List<ReconciliationRecord>,
                args[8] as List<BalanceAdjustment>
            )
        },
        combine<Any?, StatePackB>(
            _selectedPeriod,
            _searchQuery,
            _providerFilter,
            _typeFilter,
            _sortOrder,
            _isSmsPermissionGranted,
            _isNotificationPermissionGranted,
            _isSoundNotificationsEnabled,
            _isHandsFreeProcessingEnabled,
            _costOfMoneyPeriod,
            _costOfMoneyCustomRange
        ) { args: Array<Any?> ->
            @Suppress("UNCHECKED_CAST")
            StatePackB(
                args[0] as FilterPeriod,
                args[1] as String,
                args[2] as String,
                args[3] as String,
                args[4] as SortOrder,
                args[5] as Boolean,
                args[6] as Boolean,
                args[7] as Boolean,
                args[8] as Boolean,
                args[9] as CostOfMoneyPeriodFilter,
                args[10] as Pair<Long?, Long?>
            )
        },
        combine<Any?, StatePackC>(
            _messageSnackbar,
            securityManager.isLocked,
            _localBackups,
            _autoBackupSchedule,
            _lastAutoBackupTimestamp,
            _isBackupBusy,
            _backupProgressMessage,
            _dailyStatement,
            _systemDiagnostics,
            _isSessionAuthenticated
        ) { args: Array<Any?> ->
            StatePackC(
                args[0] as String?,
                args[1] as Boolean,
                @Suppress("UNCHECKED_CAST") (args[2] as List<com.example.backup.LocalBackupFile>),
                args[3] as String,
                args[4] as Long?,
                args[5] as Boolean,
                args[6] as String?,
                args[7] as DailyFinancialStatement?,
                args[8] as com.example.data.repository.SystemDiagnostics?,
                args[9] as Boolean
            )
        }
    ) { packA, packB, packC ->
        val accounts = packA.accounts
        val transactions = packA.transactions
        val period = packB.period
        val search = packB.search
        val provFilter = packB.provFilter
        val tFilter = packB.tFilter
        val sort = packB.sort

        val (startTime, endTime) = getPeriodTimeRange(period)

        // Filter transactions
        val filtered = transactions.filter { txn ->
            val inPeriod = if (period == FilterPeriod.ALL) true else txn.transactionDate in startTime..endTime

            val inSearch = if (search.isBlank()) true else {
                val q = search.trim().lowercase()
                (txn.recipient?.lowercase()?.contains(q) == true) ||
                (txn.sender?.lowercase()?.contains(q) == true) ||
                (txn.description?.lowercase()?.contains(q) == true) ||
                (txn.transactionReference?.lowercase()?.contains(q) == true) ||
                (txn.categoryName.lowercase().contains(q)) ||
                (txn.amount.toString().contains(q))
            }

            val inProvider = if (provFilter == "ALL") true else txn.provider.equals(provFilter, ignoreCase = true)

            val inType = when (tFilter) {
                "ALL" -> true
                "INCOME" -> (txn.status == "SUCCESSFUL" || txn.status == "REVERSED") &&
                    txn.direction == "CREDIT" &&
                    !txn.isInternalTransfer &&
                    txn.transactionType != "LOAN_DISBURSEMENT" &&
                    txn.transactionType != "REVERSAL" &&
                    txn.transactionType != "REFUND"
                "EXPENSE" -> (txn.status == "SUCCESSFUL" || txn.status == "REVERSED") &&
                    txn.direction == "DEBIT" &&
                    txn.transactionType != "LOAN_REPAYMENT" &&
                    !txn.isInternalTransfer &&
                    txn.transactionType != "REVERSAL" &&
                    txn.transactionType != "REFUND"
                "INTERNAL" -> txn.isInternalTransfer && (txn.status == "SUCCESSFUL" || txn.status == "REVERSED")
                "WITHDRAWAL" -> txn.transactionType == "CASH_WITHDRAWAL" && (txn.status == "SUCCESSFUL" || txn.status == "REVERSED")
                else -> true
            }

            inPeriod && inSearch && inProvider && inType
        }.let { list ->
            when (sort) {
                SortOrder.NEWEST -> list.sortedByDescending { it.transactionDate }
                SortOrder.OLDEST -> list.sortedBy { it.transactionDate }
                SortOrder.HIGHEST -> list.sortedByDescending { it.amountMinor }
                SortOrder.LOWEST -> list.sortedBy { it.amountMinor }
            }
        }

        // Compute metrics & per-wallet sequence audits
        val metrics = calculateMetrics(accounts, transactions, startTime, endTime, period)
        val sequenceAudits = listOf("AIRTEL", "MTN", "BANK", "CARD").associateWith { prov ->
            val acc = accounts.find { it.provider.equals(prov, ignoreCase = true) }
            ReconciliationEngine.reconcileWalletSequence(
                provider = prov,
                openingBalanceMinor = acc?.openingBalanceMinor ?: 0L,
                lastReportedBalanceMinor = acc?.lastReportedBalanceMinor,
                lastBalanceUpdate = acc?.lastBalanceUpdate,
                transactions = transactions,
                tariffRules = packA.tariffRules,
                adjustments = packA.balanceAdjustments
            )
        }
        val costOfMoneySummary = ReportingEngine.calculateCostOfMoney(
            transactions = transactions,
            period = packB.costPeriod,
            customStartMs = packB.costCustomRange.first,
            customEndMs = packB.costCustomRange.second
        )

        UiState(
            accounts = accounts,
            transactions = transactions,
            filteredTransactions = filtered,
            reviewItems = packA.reviews,
            discrepancies = packA.discrepancies,
            auditEvents = packA.auditEvents,
            tariffRules = packA.tariffRules,
            reconciliationRecords = packA.reconciliationRecords,
            balanceAdjustments = packA.balanceAdjustments,
            walletSequenceAudits = sequenceAudits,
            systemDiagnostics = packC.diagnostics,
            dailyStatement = packC.dailyStatement,
            costOfMoneyPeriod = packB.costPeriod,
            costOfMoneyCustomStartMs = packB.costCustomRange.first,
            costOfMoneyCustomEndMs = packB.costCustomRange.second,
            costOfMoneySummary = costOfMoneySummary,
            metrics = metrics,
            selectedPeriod = period,
            searchQuery = search,
            providerFilter = provFilter,
            typeFilter = tFilter,
            sortOrder = sort,
            smsLogs = packA.smsLogs,
            isSmsPermissionGranted = packB.smsGranted,
            isNotificationPermissionGranted = packB.notifGranted,
            isSoundNotificationsEnabled = packB.soundEnabled,
            isHandsFreeProcessingEnabled = packB.handsFreeEnabled,
            messageSnackbar = packC.snackbar,
            isPinLocked = packC.locked,
            isPinConfigured = securityManager.isPinEnabled(),
            isBiometricConfigured = securityManager.isBiometricEnabled(),
            isDashboardGated = securityManager.isDashboardGated(),
            isSessionAuthenticated = packC.sessionAuthenticated,
            localBackups = packC.localBackups,
            autoBackupSchedule = packC.autoSchedule,
            lastAutoBackupTimestamp = packC.lastAutoTs,
            isBackupBusy = packC.isBusy,
            backupProgressMessage = packC.progressMsg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UiState()
    )

    private data class StatePackA(
        val accounts: List<Account>,
        val transactions: List<Transaction>,
        val smsLogs: List<SmsLog>,
        val reviews: List<Transaction>,
        val discrepancies: List<ReconciliationDiscrepancy>,
        val auditEvents: List<com.example.data.model.AuditEvent>,
        val tariffRules: List<TariffRule>,
        val reconciliationRecords: List<ReconciliationRecord>,
        val balanceAdjustments: List<BalanceAdjustment>
    )

    private data class StatePackB(
        val period: FilterPeriod,
        val search: String,
        val provFilter: String,
        val tFilter: String,
        val sort: SortOrder,
        val smsGranted: Boolean,
        val notifGranted: Boolean,
        val soundEnabled: Boolean,
        val handsFreeEnabled: Boolean,
        val costPeriod: CostOfMoneyPeriodFilter,
        val costCustomRange: Pair<Long?, Long?>
    )

    private data class StatePackC(
        val snackbar: String?,
        val locked: Boolean,
        val localBackups: List<com.example.backup.LocalBackupFile>,
        val autoSchedule: String,
        val lastAutoTs: Long?,
        val isBusy: Boolean,
        val progressMsg: String?,
        val dailyStatement: DailyFinancialStatement?,
        val diagnostics: com.example.data.repository.SystemDiagnostics?,
        val sessionAuthenticated: Boolean
    )

    private fun getPeriodTimeRange(period: FilterPeriod): Pair<Long, Long> {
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
            FilterPeriod.ALL -> {
                0L to Long.MAX_VALUE
            }
        }
    }

    private fun calculateMetrics(
        accounts: List<Account>,
        transactions: List<Transaction>,
        startTime: Long,
        endTime: Long,
        period: FilterPeriod
    ): FinancialMetrics {
        val airtelAcc = accounts.find { it.provider.equals("AIRTEL", ignoreCase = true) }
        val mtnAcc = accounts.find { it.provider.equals("MTN", ignoreCase = true) }
        val bankAcc = accounts.find { it.provider.equals("BANK", ignoreCase = true) }
        val cardAcc = accounts.find { it.provider.equals("CARD", ignoreCase = true) }

        val airtelIntegrity = ReconciliationEngine.analyzeWalletIntegrity(
            provider = "AIRTEL",
            openingBalanceMinor = airtelAcc?.openingBalanceMinor ?: 0L,
            lastReportedBalanceMinor = airtelAcc?.lastReportedBalanceMinor,
            transactions = transactions
        )
        val mtnIntegrity = ReconciliationEngine.analyzeWalletIntegrity(
            provider = "MTN",
            openingBalanceMinor = mtnAcc?.openingBalanceMinor ?: 0L,
            lastReportedBalanceMinor = mtnAcc?.lastReportedBalanceMinor,
            transactions = transactions
        )
        val bankIntegrity = ReconciliationEngine.analyzeWalletIntegrity(
            provider = "BANK",
            openingBalanceMinor = bankAcc?.openingBalanceMinor ?: 0L,
            lastReportedBalanceMinor = bankAcc?.lastReportedBalanceMinor,
            transactions = transactions
        )
        val cardIntegrity = ReconciliationEngine.analyzeWalletIntegrity(
            provider = "CARD",
            openingBalanceMinor = cardAcc?.openingBalanceMinor ?: 0L,
            lastReportedBalanceMinor = cardAcc?.lastReportedBalanceMinor,
            transactions = transactions
        )

        val airtelCalcMinor = airtelIntegrity.calculatedBalanceMinor
        val mtnCalcMinor = mtnIntegrity.calculatedBalanceMinor
        val bankCalcMinor = bankIntegrity.calculatedBalanceMinor
        val cardCalcMinor = cardIntegrity.calculatedBalanceMinor

        val hasBankActivity = bankAcc != null || transactions.any { it.provider.equals("BANK", ignoreCase = true) }
        val hasCardActivity = cardAcc != null || transactions.any { it.provider.equals("CARD", ignoreCase = true) }

        var pGrossIncomeMinor = 0L
        var pGrossExpensesMinor = 0L
        var pLoanProceedsMinor = 0L
        var pLoanRepaymentsMinor = 0L
        var pCreditReversalsMinor = 0L
        var pDebitReversalsMinor = 0L
        var pWithdrawalsMinor = 0L
        var pInternalTransfersMinor = 0L
        var pFeesMinor = 0L

        for (t in transactions) {
            val isPosted = (t.status == "SUCCESSFUL" || t.status == "REVERSED") &&
                t.reconciliationStatus != com.example.data.model.ReconciliationStatus.DUPLICATE &&
                (t.amountMinor > 0L || t.totalChargesMinor > 0L)
            if (!isPosted) continue

            val isCredit = t.direction == "CREDIT"
            val isDebit = t.direction == "DEBIT"

            val inPeriod = if (period == FilterPeriod.ALL) true else t.transactionDate in startTime..endTime
            if (inPeriod) {
                pFeesMinor += t.totalChargesMinor
                if (t.isInternalTransfer) {
                    pInternalTransfersMinor += t.amountMinor
                } else {
                    when (t.transactionType) {
                        "CASH_WITHDRAWAL" -> {
                            pWithdrawalsMinor += t.amountMinor
                            pGrossExpensesMinor += t.amountMinor
                        }
                        "CASH_DEPOSIT" -> {
                            pGrossIncomeMinor += t.amountMinor
                        }
                        "LOAN_DISBURSEMENT" -> pLoanProceedsMinor += t.amountMinor
                        "LOAN_REPAYMENT" -> pLoanRepaymentsMinor += t.amountMinor
                        "FEE" -> {
                            pFeesMinor += t.amountMinor
                        }
                        "REVERSAL", "REFUND" -> {
                            if (t.direction == "DEBIT") {
                                pDebitReversalsMinor += t.amountMinor
                            } else {
                                pCreditReversalsMinor += t.amountMinor
                            }
                        }
                        else -> {
                            if (isCredit) {
                                pGrossIncomeMinor += t.amountMinor
                            } else if (isDebit) {
                                pGrossExpensesMinor += t.amountMinor
                            }
                        }
                    }
                }
            }
        }

        val pIncomeMinor = (pGrossIncomeMinor - pDebitReversalsMinor).coerceAtLeast(0L)
        val pExpensesMinor = (pGrossExpensesMinor - pCreditReversalsMinor).coerceAtLeast(0L)
        val pNetCashFlowMinor = (pGrossIncomeMinor + pLoanProceedsMinor + pCreditReversalsMinor) -
            (pGrossExpensesMinor + pLoanRepaymentsMinor + pDebitReversalsMinor + pFeesMinor)

        val hasAirtelReported = airtelAcc?.lastReportedBalanceMinor != null
        val hasMtnReported = mtnAcc?.lastReportedBalanceMinor != null
        val hasBankReported = bankAcc?.lastReportedBalanceMinor != null
        val hasCardReported = cardAcc?.lastReportedBalanceMinor != null
        val airtelReportedMinor = airtelAcc?.lastReportedBalanceMinor ?: airtelCalcMinor
        val mtnReportedMinor = mtnAcc?.lastReportedBalanceMinor ?: mtnCalcMinor
        val bankReportedMinor = bankAcc?.lastReportedBalanceMinor ?: bankCalcMinor
        val cardReportedMinor = cardAcc?.lastReportedBalanceMinor ?: cardCalcMinor
        val airtelDiffMinor = airtelIntegrity.discrepancyMinor
        val mtnDiffMinor = mtnIntegrity.discrepancyMinor
        val bankDiffMinor = bankIntegrity.discrepancyMinor
        val cardDiffMinor = cardIntegrity.discrepancyMinor
        val hasDiscrepancy = (hasAirtelReported && airtelDiffMinor != 0L) ||
            (hasMtnReported && mtnDiffMinor != 0L) ||
            (hasBankReported && bankDiffMinor != 0L) ||
            (hasCardReported && cardDiffMinor != 0L)
        val combinedMinor = airtelCalcMinor + mtnCalcMinor +
            (if (hasBankActivity) bankCalcMinor else 0L) +
            (if (hasCardActivity) cardCalcMinor else 0L)

        return FinancialMetrics(
            combinedBalance = Money.toZmw(combinedMinor),
            airtelReportedBalance = Money.toZmw(airtelReportedMinor),
            airtelCalculatedBalance = Money.toZmw(airtelCalcMinor),
            airtelReconciliationDiff = Money.toZmw(airtelDiffMinor),
            mtnReportedBalance = Money.toZmw(mtnReportedMinor),
            mtnCalculatedBalance = Money.toZmw(mtnCalcMinor),
            mtnReconciliationDiff = Money.toZmw(mtnDiffMinor),
            bankReportedBalance = Money.toZmw(bankReportedMinor),
            bankCalculatedBalance = Money.toZmw(bankCalcMinor),
            bankReconciliationDiff = Money.toZmw(bankDiffMinor),
            cardReportedBalance = Money.toZmw(cardReportedMinor),
            cardCalculatedBalance = Money.toZmw(cardCalcMinor),
            cardReconciliationDiff = Money.toZmw(cardDiffMinor),
            combinedBalanceMinor = combinedMinor,
            airtelReportedBalanceMinor = airtelReportedMinor,
            airtelCalculatedBalanceMinor = airtelCalcMinor,
            airtelReconciliationDiffMinor = airtelDiffMinor,
            mtnReportedBalanceMinor = mtnReportedMinor,
            mtnCalculatedBalanceMinor = mtnCalcMinor,
            mtnReconciliationDiffMinor = mtnDiffMinor,
            bankReportedBalanceMinor = bankReportedMinor,
            bankCalculatedBalanceMinor = bankCalcMinor,
            bankReconciliationDiffMinor = bankDiffMinor,
            cardReportedBalanceMinor = cardReportedMinor,
            cardCalculatedBalanceMinor = cardCalcMinor,
            cardReconciliationDiffMinor = cardDiffMinor,
            airtelIntegrity = airtelIntegrity,
            mtnIntegrity = mtnIntegrity,
            bankIntegrity = bankIntegrity,
            cardIntegrity = cardIntegrity,
            cashCalculatedBalance = 0.0,
            hasReconciliationDiscrepancy = hasDiscrepancy,
            hasAirtelReportedBalance = hasAirtelReported,
            hasMtnReportedBalance = hasMtnReported,
            hasBankReportedBalance = hasBankReported,
            hasCardReportedBalance = hasCardReported,
            hasBankActivity = hasBankActivity,
            hasCardActivity = hasCardActivity,
            periodIncome = Money.toZmw(pIncomeMinor),
            periodExpenses = Money.toZmw(pExpensesMinor),
            periodWithdrawals = Money.toZmw(pWithdrawalsMinor),
            periodInternalTransfers = Money.toZmw(pInternalTransfersMinor),
            periodFees = Money.toZmw(pFeesMinor),
            periodNetCashFlow = Money.toZmw(pNetCashFlowMinor)
        )
    }

    fun setPeriod(period: FilterPeriod) {
        _selectedPeriod.value = period
    }

    fun setCostOfMoneyPeriod(
        period: CostOfMoneyPeriodFilter,
        customStartMs: Long? = _costOfMoneyCustomRange.value.first,
        customEndMs: Long? = _costOfMoneyCustomRange.value.second
    ) {
        _costOfMoneyPeriod.value = period
        if (period == CostOfMoneyPeriodFilter.CUSTOM) {
            _costOfMoneyCustomRange.value = customStartMs to customEndMs
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setProviderFilter(provider: String) {
        _providerFilter.value = provider
    }

    fun setTypeFilter(type: String) {
        _typeFilter.value = type
    }

    fun setSortOrder(order: SortOrder) {
        _sortOrder.value = order
    }

    fun setSmsPermissionGranted(granted: Boolean) {
        _isSmsPermissionGranted.value = granted
    }

    fun setNotificationPermissionGranted(granted: Boolean) {
        _isNotificationPermissionGranted.value = granted
    }

    fun setSoundNotificationsEnabled(enabled: Boolean) {
        securityManager.setSoundNotificationsEnabled(enabled)
        _isSoundNotificationsEnabled.value = enabled
        com.example.sms.NotificationHelper.createNotificationChannel(getApplication())
        showMessage(if (enabled) "Sound notifications enabled for new transactions" else "Transaction notifications muted")
    }

    fun testSoundNotification() {
        val sent = com.example.sms.NotificationHelper.sendTestTransactionAlert(getApplication())
        if (sent) {
            showMessage("Test sound alert sent")
        } else {
            showMessage("Please allow Notifications first to hear transaction sound alerts")
        }
    }

    fun setHandsFreeProcessingEnabled(enabled: Boolean) {
        securityManager.setHandsFreeProcessingEnabled(enabled)
        _isHandsFreeProcessingEnabled.value = enabled
        if (enabled) {
            viewModelScope.launch {
                val approved = repository.autoApproveConfidentReviews()
                repository.verifyAndRepairLedger()
                refreshDailyStatement()
                refreshSystemDiagnostics()
                val extra = if (approved > 0) " ($approved pending transaction${if (approved == 1) "" else "s"} confirmed automatically)" else ""
                showMessage("Hands-free SMS processing enabled$extra")
            }
        } else {
            showMessage("Manual review enabled for unusual SMS patterns")
        }
    }

    fun approveAllPendingReviews() {
        viewModelScope.launch {
            val count = repository.approveAllPendingReviews()
            if (count > 0) {
                showMessage("Approved $count transaction${if (count == 1) "" else "s"} automatically")
                refreshDailyStatement()
                refreshSystemDiagnostics()
            }
        }
    }

    fun autoScanInboxOnForeground() {
        val now = System.currentTimeMillis()
        if (isAutoScanInProgress || now - lastAutoScanTimestampMs < 15_000L) return
        isAutoScanInProgress = true
        lastAutoScanTimestampMs = now
        viewModelScope.launch {
            try {
                val result = com.example.sms.SmsInboxScanner.scanInbox(getApplication(), repository)
                if (!result.permissionMissing) {
                    val totalUpdated = result.importedTransactions + result.balanceUpdates
                    if (totalUpdated > 0) {
                        showMessage(
                            "Auto-synced ${result.importedTransactions} transaction${if (result.importedTransactions == 1) "" else "s"} & ${result.balanceUpdates} balance update${if (result.balanceUpdates == 1) "" else "s"}"
                        )
                        refreshDailyStatement()
                        refreshSystemDiagnostics()
                    }
                }
            } finally {
                isAutoScanInProgress = false
            }
        }
    }

    fun scanInboxSms(silentIfEmpty: Boolean = false) {
        viewModelScope.launch {
            val result = com.example.sms.SmsInboxScanner.scanInbox(getApplication(), repository)
            if (result.permissionMissing) {
                if (!silentIfEmpty) {
                    showMessage("Please allow SMS access first so Echo Money can read your mobile money messages.")
                }
                return@launch
            }
            val totalUpdated = result.importedTransactions + result.balanceUpdates
            if (totalUpdated > 0) {
                showMessage(
                    "Found ${result.importedTransactions} transaction${if (result.importedTransactions == 1) "" else "s"} and ${result.balanceUpdates} balance update${if (result.balanceUpdates == 1) "" else "s"} from SMS."
                )
            } else if (!silentIfEmpty) {
                showMessage("SMS inbox checked — all mobile money transactions and balances are already up to date.")
            }
            refreshDailyStatement()
            refreshSystemDiagnostics()
        }
    }

    fun dismissSnackbar() {
        _messageSnackbar.value = null
    }

    fun showMessage(msg: String) {
        _messageSnackbar.value = msg
    }

    fun updateOpeningBalance(provider: String, balance: Double) {
        viewModelScope.launch {
            repository.updateOpeningBalance(provider, balance)
            showMessage("$provider opening balance updated to ${Money.format(Money.fromZmw(balance))}")
            refreshDailyStatement()
            refreshSystemDiagnostics()
        }
    }

    fun reconcileAccount(provider: String, targetBalance: Double, reason: String = "Manual wallet reconciliation to confirmed balance") {
        viewModelScope.launch {
            repository.reconcileAccountMinor(provider, Money.fromZmw(targetBalance), reason)
            showMessage("$provider balance updated to match ${Money.format(Money.fromZmw(targetBalance))}")
            refreshDailyStatement()
            refreshSystemDiagnostics()
        }
    }

    fun confirmUnexplainedChargeAsFee(
        transactionId: Long,
        additionalChargeMinor: Long,
        treatAsLevy: Boolean = false
    ) {
        viewModelScope.launch {
            repository.confirmUnexplainedChargeAsFee(transactionId, additionalChargeMinor, treatAsLevy)
            showMessage(
                "Recorded ${Money.format(additionalChargeMinor)} ${if (treatAsLevy) "government levy" else "transaction fee"} and re-verified wallet"
            )
            refreshDailyStatement()
            refreshSystemDiagnostics()
        }
    }

    fun addTariffRule(
        provider: String,
        transactionType: String,
        minZmw: Double,
        maxZmw: Double,
        feeZmw: Double,
        levyZmw: Double = 0.0
    ) {
        viewModelScope.launch {
            val rule = TariffRule(
                provider = provider.uppercase(Locale.ENGLISH).trim(),
                transactionType = transactionType.uppercase(Locale.ENGLISH).trim(),
                minimumAmountMinor = Money.fromZmw(minZmw),
                maximumAmountMinor = if (maxZmw <= 0.0) Long.MAX_VALUE else Money.fromZmw(maxZmw),
                feeMinor = Money.fromZmw(feeZmw),
                levyMinor = Money.fromZmw(levyZmw),
                source = "USER_DEFINED",
                isActive = true
            )
            repository.addTariffRule(rule)
            showMessage("Saved ${rule.provider} tariff rule (${Money.format(rule.totalRuleChargeMinor)})")
        }
    }

    fun deleteTariffRule(ruleId: Long) {
        viewModelScope.launch {
            repository.deleteTariffRule(ruleId)
            showMessage("Tariff rule removed")
        }
    }

    fun importStatementCsv(
        csvContent: String,
        defaultProvider: String = "BANK",
        onResult: (StatementCsvImportSummary) -> Unit = {}
    ) {
        viewModelScope.launch {
            val summary = repository.importStatementCsv(csvContent, defaultProvider)
            showMessage(
                "Statement imported: ${summary.importedCount} saved, ${summary.duplicateCount} duplicates, ${summary.skippedRows} skipped"
            )
            refreshDailyStatement()
            refreshSystemDiagnostics()
            onResult(summary)
        }
    }

    fun syncToReportedSmsBalance(provider: String) {
        viewModelScope.launch {
            val normalized = provider.uppercase().trim()
            val acc = uiState.value.accounts.find { it.provider.equals(normalized, ignoreCase = true) }
            val reportedMinor = acc?.lastReportedBalanceMinor
            if (reportedMinor != null) {
                repository.reconcileAccountMinor(normalized, reportedMinor)
                showMessage("$normalized matched to latest SMS balance (${Money.format(reportedMinor)})")
                refreshDailyStatement()
                refreshSystemDiagnostics()
            } else {
                showMessage("No SMS balance recorded for $normalized yet")
            }
        }
    }

    fun resolveReview(id: Long, approved: Boolean, category: String? = null) {
        viewModelScope.launch {
            repository.resolveReview(id, approved, category)
            showMessage(if (approved) "Transaction confirmed and saved" else "Transaction ignored")
            refreshDailyStatement()
        }
    }

    fun resolveDiscrepancy(id: Long, notes: String) {
        viewModelScope.launch {
            repository.resolveDiscrepancy(id, notes)
            showMessage("Balance mismatch marked as resolved")
            refreshDailyStatement()
        }
    }

    fun refreshDailyStatement(targetDate: Long = System.currentTimeMillis()) {
        viewModelScope.launch {
            val db = com.example.data.AppDatabase.getDatabase(getApplication())
            val statement = ReportingEngine.generateDailyStatement(db, targetDate)
            _dailyStatement.value = statement
        }
    }

    fun addManualTransaction(transaction: Transaction) {
        viewModelScope.launch {
            repository.insertTransaction(transaction)
            showMessage("Transaction saved")
            refreshDailyStatement()
        }
    }

    fun updateTransaction(transaction: Transaction) {
        viewModelScope.launch {
            repository.updateTransaction(transaction)
            showMessage("Transaction updated")
            refreshDailyStatement()
        }
    }

    fun deleteTransaction(id: Long) {
        viewModelScope.launch {
            repository.deleteTransaction(id)
            showMessage("Transaction deleted")
            refreshDailyStatement()
        }
    }

    fun toggleInternalTransfer(id: Long) {
        viewModelScope.launch {
            repository.toggleInternalTransfer(id)
            showMessage("Wallet transfer setting updated")
            refreshDailyStatement()
            refreshSystemDiagnostics()
        }
    }

    suspend fun getJournalLinesForTransaction(id: Long): List<com.example.data.model.JournalLine> {
        return repository.getJournalLinesForTransaction(id)
    }

    fun reverseTransaction(id: Long, reason: String) {
        viewModelScope.launch {
            val rev = repository.postCompensatingReversal(id, reason)
            if (rev != null) {
                showMessage("Adjustment added to undo transaction")
                refreshDailyStatement()
                refreshSystemDiagnostics()
            } else {
                showMessage("This transaction was already undone or not found")
            }
        }
    }

    fun refreshSystemDiagnostics() {
        viewModelScope.launch {
            _systemDiagnostics.value = repository.getSystemDiagnostics()
        }
    }

    fun simulateSmsIngestion(sender: String, body: String, onResult: (String) -> Unit = {}) {
        viewModelScope.launch {
            when (val res = repository.processIncomingSms(sender, body, includeBankAndCard = true)) {
                is IngestionResult.Success -> {
                    val msg = "Saved ${res.transaction.provider} transaction: ZMW ${"%.2f".format(res.transaction.amount)}" +
                        if (res.isInternalTransfer) " (Wallet transfer)" else ""
                    showMessage(msg)
                    onResult(msg)
                }
                is IngestionResult.Merged -> {
                    val msg = "Combined duplicate SMS (ZMW ${"%.2f".format(res.transaction.amount)})"
                    showMessage(msg)
                    onResult(msg)
                }
                is IngestionResult.BalanceUpdated -> {
                    val msg = "${res.provider} balance updated: ZMW ${"%.2f".format(res.newBalance)}"
                    showMessage(msg)
                    onResult(msg)
                }
                is IngestionResult.ReviewNeeded -> {
                    val msg = "Saved for your review: ZMW ${"%.2f".format(res.transaction.amount)}"
                    showMessage(msg)
                    onResult(msg)
                }
                is IngestionResult.Duplicate -> {
                    showMessage("Already recorded: ${res.reason}")
                    onResult("Already recorded: ${res.reason}")
                }
                is IngestionResult.Failed -> {
                    showMessage("Could not read SMS: ${res.error}")
                    onResult("Could not read SMS: ${res.error}")
                }
            }
            refreshDailyStatement()
            refreshSystemDiagnostics()
        }
    }

    val masterFixtures: List<TestFixture> = MASTER_TEST_FIXTURES

    fun runTestFixture(fixture: TestFixture, onResult: (String) -> Unit) {
        simulateSmsIngestion(fixture.sender, fixture.body, onResult)
    }

    fun runAllTestFixtures(onComplete: (Int, Int) -> Unit) {
        viewModelScope.launch {
            var successCount = 0
            var duplicateCount = 0
            for (fixture in MASTER_TEST_FIXTURES) {
                when (repository.processIncomingSms(fixture.sender, fixture.body, includeBankAndCard = true)) {
                    is IngestionResult.Success, is IngestionResult.ReviewNeeded, is IngestionResult.Merged, is IngestionResult.BalanceUpdated -> successCount++
                    is IngestionResult.Duplicate -> duplicateCount++
                    is IngestionResult.Failed -> {}
                }
            }
            showMessage("Processed 18 fixtures: $successCount handled, $duplicateCount duplicates")
            refreshDailyStatement()
            refreshSystemDiagnostics()
            onComplete(successCount, duplicateCount)
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            repository.clearAllData()
            showMessage("All transaction and log data cleared")
            refreshDailyStatement()
            refreshSystemDiagnostics()
        }
    }

    suspend fun exportCsv(): String = repository.exportToCsv()
    suspend fun exportJson(): String = repository.exportToJson()
    suspend fun importJson(json: String): Boolean = repository.importFromJson(json)

    fun unlockApp(pin: String): Boolean {
        return securityManager.unlock(pin)
    }

    fun unlockWithBiometrics(): Boolean {
        return securityManager.unlockWithBiometrics()
    }

    fun setBiometricEnabled(enabled: Boolean) {
        securityManager.setBiometricEnabled(enabled)
        if (enabled) {
            showMessage("Biometric unlock enabled")
        } else {
            showMessage("Biometric unlock disabled")
        }
    }

    fun setPin(pin: String) {
        securityManager.setPin(pin)
        showMessage("Security PIN set successfully")
    }

    fun disablePin() {
        securityManager.disablePin()
        showMessage("Security PIN disabled")
    }

    fun setDashboardGated(enabled: Boolean) {
        securityManager.setDashboardGated(enabled)
        showMessage(if (enabled) "Dashboard security enabled" else "Dashboard security disabled")
    }

    fun authenticateSession() {
        _isSessionAuthenticated.value = true
    }

    init {
        viewModelScope.launch {
            if (securityManager.isHandsFreeProcessingEnabled()) {
                repository.autoApproveConfidentReviews()
            }
            repository.verifyAndRepairLedger()
            repository.autoCalibrateOpeningBalancesIfClean()
            refreshDailyStatement()
            refreshSystemDiagnostics()
        }
        refreshLocalBackups()
        loadAutoBackupSchedule()
    }

    fun refreshLocalBackups() {
        _localBackups.value = backupManager.listLocalBackups()
    }

    private fun loadAutoBackupSchedule() {
        viewModelScope.launch {
            val db = com.example.data.AppDatabase.getDatabase(getApplication())
            val setting = db.appSettingDao().getSetting("auto_backup_schedule")?.settingValue ?: "DAILY"
            _autoBackupSchedule.value = setting
            val lastTs = db.appSettingDao().getSetting("last_auto_backup_timestamp")?.settingValue?.toLongOrNull()
            _lastAutoBackupTimestamp.value = lastTs
        }
    }

    fun updateAutoBackupSchedule(frequency: String) {
        viewModelScope.launch {
            val db = com.example.data.AppDatabase.getDatabase(getApplication())
            db.appSettingDao().setSetting(com.example.data.model.AppSetting("auto_backup_schedule", frequency))
            _autoBackupSchedule.value = frequency
            com.example.backup.BackupScheduler.scheduleAutoBackup(getApplication(), frequency)
            showMessage("Auto backup frequency set to $frequency")
        }
    }

    fun createEncryptedBackup(password: String, onResult: (Result<java.io.File>) -> Unit = {}) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            _backupProgressMessage.value = "Creating password-protected backup..."
            try {
                val res = backupManager.createBackup(password = password, isAuto = false)
                refreshLocalBackups()
                if (res.isSuccess) {
                    showMessage("Encrypted backup saved")
                } else {
                    showMessage("Backup failed: ${res.exceptionOrNull()?.message ?: "Unknown error"}")
                }
                onResult(res)
            } finally {
                _isBackupBusy.value = false
                _backupProgressMessage.value = null
            }
        }
    }

    fun exportEncryptedBackup(password: String, outputStream: java.io.OutputStream, onResult: (Result<java.io.File>) -> Unit = {}) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            _backupProgressMessage.value = "Saving encrypted backup file..."
            try {
                val res = backupManager.createBackup(password = password, isAuto = false, targetOutputStream = outputStream)
                refreshLocalBackups()
                if (res.isSuccess) {
                    showMessage("Backup file exported")
                } else {
                    showMessage("Export failed: ${res.exceptionOrNull()?.message ?: "Unknown error"}")
                }
                onResult(res)
            } finally {
                _isBackupBusy.value = false
                _backupProgressMessage.value = null
            }
        }
    }

    suspend fun inspectBackup(inputStream: java.io.InputStream, password: String): Result<com.example.backup.BackupInspection> {
        return backupManager.inspectBackup(inputStream, password)
    }

    fun restoreBackup(
        inputStream: java.io.InputStream,
        password: String,
        mode: com.example.backup.RestoreMode,
        onResult: (Result<com.example.backup.RestoreResult>) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            _backupProgressMessage.value = if (mode == com.example.backup.RestoreMode.FULL_REPLACE)
                "Saving safety copy & restoring your data..."
            else "Adding missing transactions & checking records..."

            try {
                val res = backupManager.restoreBackup(inputStream, password, mode)
                if (res.isSuccess) {
                    val data = res.getOrNull()
                    if (data != null && data.mode == com.example.backup.RestoreMode.FULL_REPLACE) {
                        showMessage("Restore complete: ${data.transactionsImported} entries loaded")
                    } else if (data != null) {
                        showMessage("Restore complete: ${data.transactionsImported} added, ${data.transactionsSkipped} already existed")
                    }
                    refreshLocalBackups()
                    refreshDailyStatement()
                } else {
                    showMessage("Restore failed: ${res.exceptionOrNull()?.message ?: "Check your password"}")
                }
                onResult(res)
            } finally {
                _isBackupBusy.value = false
                _backupProgressMessage.value = null
            }
        }
    }

    fun deleteLocalBackup(filePath: String) {
        viewModelScope.launch {
            val deleted = backupManager.deleteLocalBackup(filePath)
            if (deleted) {
                refreshLocalBackups()
                showMessage("Backup deleted")
            } else {
                showMessage("Could not delete backup")
            }
        }
    }

    fun deleteAllLocalBackups() {
        viewModelScope.launch {
            val count = _localBackups.value.size
            _localBackups.value.forEach { backupManager.deleteLocalBackup(it.filePath) }
            refreshLocalBackups()
            showMessage("Deleted $count saved backups")
        }
    }
}

data class TestFixture(
    val id: Int,
    val title: String,
    val sender: String,
    val body: String,
    val tag: String,
    val expectedType: String
)

val MASTER_TEST_FIXTURES = listOf(
    TestFixture(
        1, "Airtel Failed - Insufficient Balance", "AirtelMoney",
        "Dear Customer, TXN Failed with TID: XX261101.1128.S83424, Balance not available to complete the transaction.. Please try again later.Thank you.",
        "Failed TXN", "FAILED"
    ),
    TestFixture(
        2, "Airtel NaSova Loan Credit from FIKILIZA", "AirtelMoney",
        "Dear customer you have been credited with a NaSova loan of 148.00 ZMW from FIKILIZA. New balance 148.72 ZMW. Txn. Id: LN261101.1131.D86835",
        "Loan Proceeds", "LOAN_DISBURSEMENT"
    ),
    TestFixture(
        3, "Airtel NFS Till Settlement Outgoing (K145)", "AirtelMoney",
        "Payment of ZMW 145.00 Till Number MNOWALLET NFS SETTLEMENT ACCOUNT. Airtel Money bal is ZMW 0.90. TID : MP261101.1131.K33436.",
        "Till Transfer", "OUTGOING_TRANSFER"
    ),
    TestFixture(
        4, "Airtel Sent Money Companion (K145 Same TID)", "AirtelMoney",
        "You have sent Money to Bwalya Blessings on 0766313205.Amount K145. Txn. ID : MP261101.1131.K33436.Your available balance is K0.90",
        "P2P Companion", "OUTGOING_TRANSFER"
    ),
    TestFixture(
        5, "Airtel Merchant Payment to SochesCare (K5)", "AirtelMoney",
        "PAID ZMW 5.00 to SOCHESCARE AIRTEL Charge ZMW 0.00, TID MP261101.0843.A95608. Bal ZMW 0.90 Date: 01-November-2026",
        "Merchant Pay", "MERCHANT_PAYMENT"
    ),
    TestFixture(
        6, "MTN NFS Incoming with Sender Note (K145)", "MTNMoMo",
        "Yello.You have received ZMW 145.00 from Airtel NFS - Blessings Bwalya (XXXXXX3205) on your mobile money account at 2026-11-01T11:31:56.375. Message from sender: MP261101.1131.K33436. Financial Transaction ID: 10978746895.",
        "NFS Incoming", "INCOMING_TRANSFER"
    ),
    TestFixture(
        7, "MTN Duplicate Generic Receipt for same TID", "MTNMoMo",
        "Yello.You have received ZMW 145.00 from AIRTEL NFS on your mobile money account at 2026-11-01 11:31:56. Message from sender: . Financial Transaction ID: 10978746895. Dial *115# to view balance. Thank you for using Momo from MTN.",
        "MTN Duplicate", "DUPLICATE_MERGE"
    ),
    TestFixture(
        8, "MTN Agent Cash Withdrawal (K40)", "MTNMoMo",
        "You have withdrawn 40.00 ZMW from your mobile money account at on 2026-11-01 11:50:00. Your new balance:143.26 ZMW. Financial Transaction Id: 10978934053.",
        "Cash Withdrawal", "CASH_WITHDRAWAL"
    ),
    TestFixture(
        9, "MTN Data Bundle Purchase (K5)", "MTNMoMo",
        "Yello, Payment of ZMW 5.00 to Mobile Money successful at 2026-10-28 18:34:03. Message: You have successfully purchased K5:6GB/5hrs for 0961234567 valid until 2026-10-28 23:34:03. Your new balance: 138.26 ZMW. Financial Transaction ID: MT772910.",
        "Data Bundle", "MERCHANT_PAYMENT"
    ),
    TestFixture(
        10, "Airtel Incoming P2P Transfer (K50)", "AirtelMoney",
        "You have received ZMW 50.00 from Chileshe Mwape (0977112233) on 2026-11-02 09:15:20. TID: MP261102.0915.A10293. Balance: ZMW 50.90",
        "P2P Inbound", "INCOMING_TRANSFER"
    ),
    TestFixture(
        11, "Airtel Booth Agent Cash Deposit (K200)", "AirtelMoney",
        "Cash deposit of ZMW 200.00 by Agent LUSAKA CENTRAL BOOTH on 2026-11-02 10:00:00. TID: MP261102.1000.C44910. New balance: ZMW 250.90",
        "Cash Deposit", "CASH_DEPOSIT"
    ),
    TestFixture(
        12, "Airtel ZESCO Electricity Token Payment (K100)", "AirtelMoney",
        "Payment of ZMW 100.00 to ZESCO PREPAID successful. Token: 4920-1192-3381-0029. Fee: ZMW 0.00. Bal: ZMW 150.90. TID: MP261102.1045.Z88102",
        "Utility Bill", "MERCHANT_PAYMENT"
    ),
    TestFixture(
        13, "MTN P2P Transfer with Transaction Fee (K80 + K2 Fee)", "MTNMoMo",
        "Yello. You have transferred ZMW 80.00 to Mulenga Kaunda (0966445566). Fee: ZMW 2.00. Your new balance: 56.26 ZMW. Financial Transaction ID: 10979102834.",
        "P2P Out + Fee", "OUTGOING_TRANSFER"
    ),
    TestFixture(
        14, "MTN Transaction Reversal Credit (K80)", "MTNMoMo",
        "Yello. Reversal of ZMW 80.00 for transaction 10979102834 has been completed. Your new balance: 136.26 ZMW. Financial Transaction ID: 10979981240.",
        "MTN Reversal", "REVERSAL"
    ),
    TestFixture(
        15, "Airtel Transaction Reversal Credit (K100)", "AirtelMoney",
        "Reversal of ZMW 100.00 for TID MP261102.1045.Z88102 completed. New balance ZMW 250.90. TID: MP261102.1130.R99102",
        "Airtel Reversal", "REVERSAL"
    ),
    TestFixture(
        16, "Airtel Balance Enquiry Notification", "AirtelMoney",
        "Dear Customer, your Airtel Money account balance is ZMW 250.90 as at 02/11/2026 12:00:00. Thank you.",
        "Balance Check", "BALANCE_UPDATE"
    ),
    TestFixture(
        17, "MTN Balance Enquiry Notification", "MTNMoMo",
        "Yello! Your available Mobile Money balance is 136.26 ZMW. Financial Transaction Id: 10980011223.",
        "Balance Check", "BALANCE_UPDATE"
    ),
    TestFixture(
        18, "Airtel NaSova Loan Repayment Auto-Deduction (K148)", "AirtelMoney",
        "Your NaSova loan repayment of ZMW 148.00 to FIKILIZA has been processed. New balance: ZMW 102.90. TID: LN261102.1400.P33819",
        "Loan Repayment", "LOAN_REPAYMENT"
    )
)
