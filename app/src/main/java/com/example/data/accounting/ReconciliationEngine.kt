package com.example.data.accounting

import com.example.data.AppDatabase
import com.example.data.model.AuditEvent
import com.example.data.model.Money
import com.example.data.model.ReconciliationDiscrepancy
import com.example.data.model.Transaction
import java.util.Locale

data class AccountReconciliationStatus(
    val provider: String,
    val accountName: String,
    val openingBalanceMinor: Long,
    val totalDebitsMinor: Long,
    val totalCreditsMinor: Long,
    val calculatedBalanceMinor: Long,
    val lastReportedBalanceMinor: Long?,
    val discrepancyMinor: Long,
    val isReconciled: Boolean,
    val lastReconciledTime: Long?
) {
    val openingBalance: Double get() = Money.toZmw(openingBalanceMinor)
    val calculatedBalance: Double get() = Money.toZmw(calculatedBalanceMinor)
    val lastReportedBalance: Double? get() = lastReportedBalanceMinor?.let { Money.toZmw(it) }
    val discrepancy: Double get() = Money.toZmw(discrepancyMinor)
}

data class WalletChainBreak(
    val previousTxnId: Long?,
    val previousReference: String?,
    val currentTxnId: Long,
    val currentReference: String?,
    val timestamp: Long,
    val expectedBalanceMinor: Long,
    val actualBalanceMinor: Long,
    val gapMinor: Long // actual - expected
)

data class WalletIntegrityReport(
    val provider: String,
    val openingBalanceMinor: Long,
    val totalCreditsMinor: Long,
    val totalDebitsMinor: Long,
    val totalFeesMinor: Long,
    val netMovementMinor: Long,
    val calculatedBalanceMinor: Long,
    val lastReportedBalanceMinor: Long?,
    val discrepancyMinor: Long, // calculated - reported
    val impliedOpeningFromLatestSmsMinor: Long?, // reported - netMovement
    val impliedOpeningFromFirstAnchorMinor: Long?, // opening implied before first SMS with balanceAfter
    val anchoredTransactionCount: Int,
    val postedTransactionCount: Int,
    val chainBreaks: List<WalletChainBreak>
) {
    val isMatched: Boolean get() = lastReportedBalanceMinor == null || discrepancyMinor == 0L
    val hasChainGaps: Boolean get() = chainBreaks.isNotEmpty()
    val calculatedBalance: Double get() = Money.toZmw(calculatedBalanceMinor)
    val lastReportedBalance: Double? get() = lastReportedBalanceMinor?.let { Money.toZmw(it) }
    val discrepancy: Double get() = Money.toZmw(discrepancyMinor)
    val impliedOpeningFromLatestSms: Double? get() = impliedOpeningFromLatestSmsMinor?.let { Money.toZmw(it) }
}

object ReconciliationEngine {

    /**
     * Pure-Kotlin wallet ledger & SMS-chain continuity analyzer.
     * Verifies exact minor-unit math across opening balance, debits, credits, fees, and SMS-reported balances,
     * pinpointing whether any mismatch comes from missing starting balance or an unrecorded SMS mid-history.
     */
    fun analyzeWalletIntegrity(
        provider: String,
        openingBalanceMinor: Long,
        lastReportedBalanceMinor: Long?,
        transactions: List<Transaction>
    ): WalletIntegrityReport {
        val normalizedProvider = provider.uppercase(Locale.ENGLISH).trim()
        val postedChronological = transactions
            .filter {
                it.provider.uppercase(Locale.ENGLISH).trim() == normalizedProvider &&
                    (it.status == "SUCCESSFUL" || it.status == "REVERSED") &&
                    it.direction != "NONE" &&
                    it.amountMinor > 0L
            }
            .sortedWith(compareBy<Transaction> { it.transactionDate }.thenBy { it.id })

        var totalCreditsMinor = 0L
        var totalDebitsMinor = 0L
        var totalFeesMinor = 0L
        var netMovementMinor = 0L

        var firstAnchorOpeningMinor: Long? = null
        var lastAnchorBalanceMinor: Long? = null
        var lastAnchorTxn: Transaction? = null
        var deltaSinceLastAnchorMinor = 0L
        var anchoredCount = 0
        val chainBreaks = mutableListOf<WalletChainBreak>()

        for (txn in postedChronological) {
            val delta = Money.walletDeltaMinor(txn)
            netMovementMinor += delta
            when (txn.direction.uppercase(Locale.ENGLISH)) {
                "CREDIT" -> totalCreditsMinor += txn.amountMinor
                "DEBIT" -> totalDebitsMinor += txn.amountMinor
            }
            totalFeesMinor += txn.feeMinor
            deltaSinceLastAnchorMinor += delta

            val reportedAfter = txn.balanceAfterMinor
            if (reportedAfter != null) {
                anchoredCount++
                if (firstAnchorOpeningMinor == null) {
                    firstAnchorOpeningMinor = reportedAfter - netMovementMinor
                } else if (lastAnchorBalanceMinor != null) {
                    val expected = lastAnchorBalanceMinor + deltaSinceLastAnchorMinor
                    val gap = reportedAfter - expected
                    if (gap != 0L) {
                        chainBreaks.add(
                            WalletChainBreak(
                                previousTxnId = lastAnchorTxn?.id,
                                previousReference = lastAnchorTxn?.transactionReference,
                                currentTxnId = txn.id,
                                currentReference = txn.transactionReference,
                                timestamp = txn.transactionDate,
                                expectedBalanceMinor = expected,
                                actualBalanceMinor = reportedAfter,
                                gapMinor = gap
                            )
                        )
                    }
                }
                lastAnchorBalanceMinor = reportedAfter
                lastAnchorTxn = txn
                deltaSinceLastAnchorMinor = 0L
            }
        }

        val calculatedBalanceMinor = openingBalanceMinor + netMovementMinor
        val discrepancyMinor = if (lastReportedBalanceMinor != null) {
            calculatedBalanceMinor - lastReportedBalanceMinor
        } else {
            0L
        }
        val impliedOpeningFromLatestSmsMinor = lastReportedBalanceMinor?.let { it - netMovementMinor }

        return WalletIntegrityReport(
            provider = normalizedProvider,
            openingBalanceMinor = openingBalanceMinor,
            totalCreditsMinor = totalCreditsMinor,
            totalDebitsMinor = totalDebitsMinor,
            totalFeesMinor = totalFeesMinor,
            netMovementMinor = netMovementMinor,
            calculatedBalanceMinor = calculatedBalanceMinor,
            lastReportedBalanceMinor = lastReportedBalanceMinor,
            discrepancyMinor = discrepancyMinor,
            impliedOpeningFromLatestSmsMinor = impliedOpeningFromLatestSmsMinor,
            impliedOpeningFromFirstAnchorMinor = firstAnchorOpeningMinor,
            anchoredTransactionCount = anchoredCount,
            postedTransactionCount = postedChronological.size,
            chainBreaks = chainBreaks
        )
    }

    /**
     * Ensures journal_entries and journal_lines are strictly synchronized with posted transactions.
     * Removes orphaned/duplicate entries, validates debits == credits and exact wallet delta,
     * repairs any drifted entries, and re-audits wallet reconciliation flags.
     */
    suspend fun repairAndSyncLedger(database: AppDatabase) {
        val journalDao = database.journalDao()
        val transactionDao = database.transactionDao()
        val accountDao = database.accountDao()

        journalDao.deleteOrphanedJournalEntries()
        journalDao.deleteOrphanedJournalLines()

        val accounts = accountDao.getAllAccounts()
        val walletAccountsByProvider = accounts
            .filter { it.accountType == "ASSET" }
            .associateBy { it.provider.uppercase(Locale.ENGLISH).trim() }

        val allTxns = transactionDao.getAllTransactions()
        for (txn in allTxns) {
            val shouldBePosted = (txn.status == "SUCCESSFUL" || txn.status == "REVERSED") &&
                txn.direction != "NONE" &&
                txn.amountMinor > 0L

            val entries = journalDao.getJournalEntriesForTransaction(txn.id)
            if (!shouldBePosted) {
                if (entries.isNotEmpty()) {
                    journalDao.deleteJournalForTransaction(txn.id)
                }
                continue
            }

            if (entries.size != 1) {
                if (entries.isNotEmpty()) {
                    journalDao.deleteJournalForTransaction(txn.id)
                }
                AccountingEngine.postTransaction(database, txn)
                continue
            }

            val entry = entries.first()
            val lines = journalDao.getJournalLinesForEntry(entry.id)
            val totalDebits = lines.sumOf { it.debitMinor }
            val totalCredits = lines.sumOf { it.creditMinor }
            val normalizedProvider = txn.provider.uppercase(Locale.ENGLISH).trim()
            val walletAcc = walletAccountsByProvider[normalizedProvider]
                ?: accountDao.getAccountByCode(AccountingEngine.getWalletAccountCode(normalizedProvider))
            val expectedWalletDelta = Money.walletDeltaMinor(txn)
            val actualWalletDelta = if (walletAcc != null) {
                lines.filter { it.accountId == walletAcc.id || it.accountCode == walletAcc.accountCode }
                    .sumOf { it.debitMinor - it.creditMinor }
            } else {
                expectedWalletDelta
            }

            if (lines.isEmpty() || totalDebits != totalCredits || totalDebits <= 0L || actualWalletDelta != expectedWalletDelta) {
                journalDao.deleteJournalForTransaction(txn.id)
                AccountingEngine.postTransaction(database, txn)
            }
        }

        journalDao.deleteOrphanedJournalLines()

        for (provider in listOf("AIRTEL", "MTN")) {
            val acc = accountDao.getAccountByProvider(provider)
            val reported = acc?.lastReportedBalanceMinor
            if (reported != null) {
                auditBalanceAgainstSms(
                    database = database,
                    provider = provider,
                    reportedBalanceMinor = reported,
                    reference = "LEDGER_SYNC",
                    timestamp = acc.lastBalanceUpdate ?: System.currentTimeMillis()
                )
            } else if (acc != null && !acc.isReconciled) {
                accountDao.updateIsReconciled(provider, true)
            }
        }
    }

    suspend fun calculateNetLedgerMovementMinor(database: AppDatabase, provider: String): Long {
        val accountDao = database.accountDao()
        val journalDao = database.journalDao()

        val normalizedProvider = provider.uppercase(Locale.ENGLISH).trim()
        val walletCode = AccountingEngine.getWalletAccountCode(normalizedProvider)
        val account = accountDao.getAccountByCode(walletCode)
            ?: accountDao.getAccountByProvider(normalizedProvider)
            ?: return 0L

        val debits = journalDao.getSumDebitsForAccount(account.id) ?: 0L
        val credits = journalDao.getSumCreditsForAccount(account.id) ?: 0L
        return debits - credits
    }

    suspend fun calculateRunningBalance(database: AppDatabase, provider: String): Long {
        val accountDao = database.accountDao()
        val journalDao = database.journalDao()

        val normalizedProvider = provider.uppercase(Locale.ENGLISH).trim()
        val walletCode = AccountingEngine.getWalletAccountCode(normalizedProvider)
        val account = accountDao.getAccountByCode(walletCode)
            ?: accountDao.getAccountByProvider(normalizedProvider)
            ?: return 0L

        val debits = journalDao.getSumDebitsForAccount(account.id) ?: 0L
        val credits = journalDao.getSumCreditsForAccount(account.id) ?: 0L

        // In double-entry accounting for ASSET accounts:
        // Asset Balance = Opening Balance + Total Debits - Total Credits
        return account.openingBalanceMinor + debits - credits
    }

    suspend fun getAccountStatus(database: AppDatabase, provider: String): AccountReconciliationStatus? {
        val accountDao = database.accountDao()
        val journalDao = database.journalDao()

        val normalizedProvider = provider.uppercase(Locale.ENGLISH).trim()
        val walletCode = AccountingEngine.getWalletAccountCode(normalizedProvider)
        val account = accountDao.getAccountByCode(walletCode)
            ?: accountDao.getAccountByProvider(normalizedProvider)
            ?: return null

        val debits = journalDao.getSumDebitsForAccount(account.id) ?: 0L
        val credits = journalDao.getSumCreditsForAccount(account.id) ?: 0L
        val calculated = account.openingBalanceMinor + debits - credits
        val reported = account.lastReportedBalanceMinor

        val discrepancy = if (reported != null) calculated - reported else 0L
        val isReconciled = reported == null || discrepancy == 0L

        return AccountReconciliationStatus(
            provider = normalizedProvider,
            accountName = account.accountName,
            openingBalanceMinor = account.openingBalanceMinor,
            totalDebitsMinor = debits,
            totalCreditsMinor = credits,
            calculatedBalanceMinor = calculated,
            lastReportedBalanceMinor = reported,
            discrepancyMinor = discrepancy,
            isReconciled = isReconciled,
            lastReconciledTime = account.reconciledAt
        )
    }

    suspend fun auditBalanceAgainstSms(
        database: AppDatabase,
        provider: String,
        reportedBalanceMinor: Long,
        reference: String?,
        timestamp: Long
    ) {
        val normalizedProvider = provider.uppercase(Locale.ENGLISH).trim()
        val calculated = calculateRunningBalance(database, normalizedProvider)
        val discrepancyMinor = calculated - reportedBalanceMinor

        val accountDao = database.accountDao()
        val discrepancyDao = database.reconciliationDiscrepancyDao()
        val auditEventDao = database.auditEventDao()

        accountDao.updateIsReconciled(normalizedProvider, discrepancyMinor == 0L)

        if (discrepancyMinor == 0L) {
            discrepancyDao.resolveAllForProvider(
                normalizedProvider,
                "Auto-resolved: ledger balance matches reported SMS balance (${Money.format(reportedBalanceMinor)})"
            )
            return
        }

        val existing = discrepancyDao.getUnresolvedDiscrepanciesForProvider(normalizedProvider)
        val alreadyTracked = existing.any {
            it.reportedBalanceMinor == reportedBalanceMinor &&
                it.calculatedBalanceMinor == calculated
        }
        if (alreadyTracked) return

        // Supersede stale unresolved discrepancies for this provider whose reported/calculated snapshot changed
        for (stale in existing) {
            discrepancyDao.resolveDiscrepancy(
                stale.id,
                "Superseded by updated balance check (${Money.format(reportedBalanceMinor)} vs ${Money.format(calculated)})"
            )
        }

        discrepancyDao.insertDiscrepancy(
            ReconciliationDiscrepancy(
                provider = normalizedProvider,
                reportedBalanceMinor = reportedBalanceMinor,
                calculatedBalanceMinor = calculated,
                discrepancyMinor = discrepancyMinor,
                transactionReference = reference,
                timestamp = timestamp,
                isResolved = false,
                resolutionNotes = "Discrepancy of ${Money.format(discrepancyMinor)} detected against reported balance"
            )
        )

        auditEventDao.insertAuditEvent(
            AuditEvent(
                eventType = "DISCREPANCY_DETECTED",
                recordTable = "reconciliation_discrepancies",
                recordId = null,
                details = "Provider $normalizedProvider reported ${Money.format(reportedBalanceMinor)} but ledger calculated ${Money.format(calculated)} (difference: ${Money.format(discrepancyMinor)})"
            )
        )
    }
}
