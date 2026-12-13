package com.example.data.accounting

import com.example.data.AppDatabase
import com.example.data.model.AuditEvent
import com.example.data.model.BalanceAdjustment
import com.example.data.model.Money
import com.example.data.model.ReconciliationDiscrepancy
import com.example.data.model.ReconciliationRecord
import com.example.data.model.ReconciliationStatus
import com.example.data.model.TariffRule
import com.example.data.model.Transaction
import com.example.data.model.WalletReconciliationStatus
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
    val lastReconciledTime: Long?,
    val walletStatus: String = if (lastReportedBalanceMinor == null) WalletReconciliationStatus.UNRECONCILED else if (isReconciled) WalletReconciliationStatus.VERIFIED else WalletReconciliationStatus.DISCREPANCY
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

data class TransactionReconciliationResult(
    val transactionId: Long,
    val provider: String,
    val transactionType: String,
    val direction: String,
    val principalAmountMinor: Long,
    val explicitChargesMinor: Long,
    val appliedTariffRuleId: Long? = null,
    val estimatedChargesMinor: Long = 0L,
    val previousBalanceMinor: Long?,
    val newBalanceMinor: Long?,
    val confirmedNewBalanceMinor: Long?,
    val expectedBalanceAfterMinor: Long?,
    val totalDeductionMinor: Long,
    val actualAdditionalChargesMinor: Long,
    val netCreditMinor: Long,
    val discrepancyMinor: Long,
    val reconciliationStatus: String,
    val suspectedCause: String? = null,
    val explanation: String
) {
    val requiresAttention: Boolean
        get() = reconciliationStatus == ReconciliationStatus.UNRESOLVED ||
            reconciliationStatus == ReconciliationStatus.PENDING
}

data class WalletSequenceAuditResult(
    val provider: String,
    val openingBalanceMinor: Long,
    val calculatedBalanceMinor: Long,
    val confirmedBalanceMinor: Long?,
    val lastBalanceUpdate: Long?,
    val discrepancyMinor: Long,
    val walletStatus: String,
    val suspectedCause: String?,
    val candidateExplanations: List<String>,
    val transactionResults: List<TransactionReconciliationResult>,
    val integrityReport: WalletIntegrityReport
)

object ReconciliationEngine {

    /**
     * Pure-Kotlin wallet ledger & SMS-chain continuity analyzer.
     * Verifies exact minor-unit math across opening balance, debits, credits, all charges
     * (fees, levies, interest, penalties, other charges), and SMS-reported balances.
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
                    it.reconciliationStatus != ReconciliationStatus.DUPLICATE &&
                    it.direction != "NONE" &&
                    (it.amountMinor > 0L || it.totalChargesMinor > 0L)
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
        val seenRefKeys = HashSet<String>()

        for (txn in postedChronological) {
            val refKey = txn.transactionReference?.trim()?.uppercase(Locale.ENGLISH)?.takeIf { it.isNotBlank() }
                ?.let { "${txn.provider.uppercase(Locale.ENGLISH)}:$it:${txn.direction}:${txn.transactionType == "REVERSAL" || txn.transactionType == "REFUND"}" }
            if (refKey != null && !seenRefKeys.add(refKey)) continue

            val delta = Money.walletDeltaMinor(txn)
            netMovementMinor += delta
            when (txn.direction.uppercase(Locale.ENGLISH)) {
                "CREDIT" -> totalCreditsMinor += txn.amountMinor
                "DEBIT" -> totalDebitsMinor += txn.amountMinor
            }
            totalFeesMinor += txn.totalChargesMinor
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
     * Full pure-Kotlin Transaction Reconciliation & Balance Accuracy Engine.
     *
     * Implements:
     * 1. Exact chronological ordering (transactionDate ASC, id ASC).
     * 2. Balance Source of Truth Hierarchy:
     *    Confirmed provider balance -> Principal + explicit charges -> Prior verified balance
     *    -> TariffRule estimation (ESTIMATED only) -> Manual BalanceAdjustment audit.
     * 3. Exact deduction vs credit math:
     *    Outgoing: Total Deduction = Prev - New; Actual Additional Charges = Total Deduction - Principal.
     *    Incoming: Actual Net Credit = New - Prev.
     * 4. Conflict detection when stated fees disagree with confirmed balance delta -> UNRESOLVED.
     * 5. Never fabricates fees when an unexplained balance difference occurs -> UNRESOLVED.
     */
    fun reconcileWalletSequence(
        provider: String,
        openingBalanceMinor: Long,
        lastReportedBalanceMinor: Long?,
        lastBalanceUpdate: Long? = null,
        transactions: List<Transaction>,
        tariffRules: List<TariffRule> = emptyList(),
        adjustments: List<BalanceAdjustment> = emptyList()
    ): WalletSequenceAuditResult {
        val normalizedProvider = provider.uppercase(Locale.ENGLISH).trim()
        val sortedAll = transactions
            .filter { it.provider.uppercase(Locale.ENGLISH).trim() == normalizedProvider }
            .sortedWith(compareBy<Transaction> { it.transactionDate }.thenBy { it.id })

        val results = mutableListOf<TransactionReconciliationResult>()
        val seenRefs = HashSet<String>()

        var runningExpectedBalance = openingBalanceMinor
        var immediatePrevConfirmedBalance: Long? = null
        var highestConfirmedTimestamp = Long.MIN_VALUE
        var latestConfirmedBalanceFromTxns: Long? = null
        var hasEstimatedTransactions = false
        var hasUnresolvedTransactions = false

        for (txn in sortedAll) {
            // Balance-only confirmation event
            if (txn.transactionType == "BALANCE_UPDATE") {
                val confBal = txn.balanceAfterMinor
                if (confBal != null) {
                    immediatePrevConfirmedBalance = confBal
                    if (txn.transactionDate >= highestConfirmedTimestamp) {
                        highestConfirmedTimestamp = txn.transactionDate
                        latestConfirmedBalanceFromTxns = confBal
                    }
                }
                val diff = if (confBal != null) runningExpectedBalance - confBal else 0L
                results.add(
                    TransactionReconciliationResult(
                        transactionId = txn.id,
                        provider = normalizedProvider,
                        transactionType = txn.transactionType,
                        direction = txn.direction,
                        principalAmountMinor = 0L,
                        explicitChargesMinor = 0L,
                        previousBalanceMinor = runningExpectedBalance,
                        newBalanceMinor = confBal ?: runningExpectedBalance,
                        confirmedNewBalanceMinor = confBal,
                        expectedBalanceAfterMinor = runningExpectedBalance,
                        totalDeductionMinor = 0L,
                        actualAdditionalChargesMinor = 0L,
                        netCreditMinor = 0L,
                        discrepancyMinor = diff,
                        reconciliationStatus = if (confBal != null && diff == 0L) ReconciliationStatus.VERIFIED else if (confBal != null) ReconciliationStatus.UNRESOLVED else ReconciliationStatus.CALCULATED,
                        suspectedCause = if (confBal != null && diff != 0L) "MISSING_TRANSACTION" else null,
                        explanation = if (confBal != null && diff == 0L) {
                            "Provider balance update matches ledger (${Money.format(confBal)})."
                        } else if (confBal != null) {
                            "Provider balance check (${Money.format(confBal)}) differs from expected (${Money.format(runningExpectedBalance)})."
                        } else {
                            "Balance check entry recorded."
                        }
                    )
                )
                continue
            }

            // Failed transaction -> zero wallet impact
            if (txn.status == "FAILED" || txn.direction == "NONE") {
                results.add(
                    TransactionReconciliationResult(
                        transactionId = txn.id,
                        provider = normalizedProvider,
                        transactionType = txn.transactionType,
                        direction = txn.direction,
                        principalAmountMinor = 0L,
                        explicitChargesMinor = 0L,
                        previousBalanceMinor = runningExpectedBalance,
                        newBalanceMinor = runningExpectedBalance,
                        confirmedNewBalanceMinor = txn.balanceAfterMinor,
                        expectedBalanceAfterMinor = runningExpectedBalance,
                        totalDeductionMinor = 0L,
                        actualAdditionalChargesMinor = 0L,
                        netCreditMinor = 0L,
                        discrepancyMinor = 0L,
                        reconciliationStatus = ReconciliationStatus.VERIFIED,
                        explanation = "Failed or zero-impact notice; wallet balance unchanged."
                    )
                )
                continue
            }

            // Duplicate check
            val refKey = txn.transactionReference?.trim()?.uppercase(Locale.ENGLISH)?.takeIf { it.isNotBlank() }
                ?.let { "${txn.provider.uppercase()}:$it:${txn.direction}:${txn.transactionType == "REVERSAL" || txn.transactionType == "REFUND"}" }
            val isDuplicate = txn.reconciliationStatus == ReconciliationStatus.DUPLICATE ||
                (refKey != null && !seenRefs.add(refKey))
            if (isDuplicate) {
                results.add(
                    TransactionReconciliationResult(
                        transactionId = txn.id,
                        provider = normalizedProvider,
                        transactionType = txn.transactionType,
                        direction = txn.direction,
                        principalAmountMinor = txn.amountMinor,
                        explicitChargesMinor = txn.totalChargesMinor,
                        previousBalanceMinor = runningExpectedBalance,
                        newBalanceMinor = runningExpectedBalance,
                        confirmedNewBalanceMinor = null,
                        expectedBalanceAfterMinor = runningExpectedBalance,
                        totalDeductionMinor = 0L,
                        actualAdditionalChargesMinor = 0L,
                        netCreditMinor = 0L,
                        discrepancyMinor = 0L,
                        reconciliationStatus = ReconciliationStatus.DUPLICATE,
                        suspectedCause = "POSSIBLE_DUPLICATE",
                        explanation = "Duplicate reference detected; excluded from balance math."
                    )
                )
                continue
            }

            // Pending / Unconfirmed Review item -> does not mutate posted balance yet
            if (txn.status == "PENDING" || txn.status == "REVIEW_NEEDED" || txn.status == "REJECTED") {
                val pendingStatus = if (txn.status == "REJECTED") ReconciliationStatus.DUPLICATE else ReconciliationStatus.PENDING
                results.add(
                    TransactionReconciliationResult(
                        transactionId = txn.id,
                        provider = normalizedProvider,
                        transactionType = txn.transactionType,
                        direction = txn.direction,
                        principalAmountMinor = txn.amountMinor,
                        explicitChargesMinor = txn.totalChargesMinor,
                        previousBalanceMinor = txn.previousBalanceMinor ?: runningExpectedBalance,
                        newBalanceMinor = txn.balanceAfterMinor,
                        confirmedNewBalanceMinor = txn.balanceAfterMinor,
                        expectedBalanceAfterMinor = runningExpectedBalance,
                        totalDeductionMinor = 0L,
                        actualAdditionalChargesMinor = 0L,
                        netCreditMinor = 0L,
                        discrepancyMinor = 0L,
                        reconciliationStatus = pendingStatus,
                        explanation = if (txn.status == "REJECTED") "Rejected transaction excluded." else "Pending confirmation; balance excluded until approved."
                    )
                )
                immediatePrevConfirmedBalance = null
                continue
            }

            // Active posted transaction (SUCCESSFUL or REVERSED original that is offset by its linked reversal)
            val explicitCharges = txn.totalChargesMinor
            val effectivePrevConfirmed = txn.previousBalanceMinor ?: immediatePrevConfirmedBalance
            val confirmedNew = txn.balanceAfterMinor
            val isReversedOriginal = txn.status == "REVERSED"

            val res: TransactionReconciliationResult = if (txn.direction.uppercase(Locale.ENGLISH) == "DEBIT") {
                if (effectivePrevConfirmed != null && confirmedNew != null) {
                    val actualTotalDeduction = effectivePrevConfirmed - confirmedNew
                    val actualAdditionalCharges = actualTotalDeduction - txn.amountMinor
                    val expectedAfter = effectivePrevConfirmed - (txn.amountMinor + explicitCharges)
                    val diff = expectedAfter - confirmedNew

                    val (status, cause, tariffMatchId, estimatedCharges, explanation) = when {
                        isReversedOriginal -> {
                            Tuple5(
                                ReconciliationStatus.REVERSED,
                                null,
                                txn.appliedTariffRuleId,
                                0L,
                                "Original transaction subsequently reversed; history preserved."
                            )
                        }
                        diff == 0L -> {
                            Tuple5(
                                ReconciliationStatus.VERIFIED,
                                null,
                                txn.appliedTariffRuleId,
                                0L,
                                "Confirmed balances match principal (${Money.format(txn.amountMinor)}) + charges (${Money.format(explicitCharges)})."
                            )
                        }
                        explicitCharges > 0L && actualAdditionalCharges != explicitCharges -> {
                            Tuple5(
                                ReconciliationStatus.UNRESOLVED,
                                "FEE_CONFLICT",
                                null,
                                0L,
                                "Stated charges (${Money.format(explicitCharges)}) disagree with confirmed additional deduction (${Money.format(actualAdditionalCharges)}). Needs review."
                            )
                        }
                        explicitCharges == 0L && actualAdditionalCharges > 0L -> {
                            val matchedTariff = TariffEngine.matchAdditionalChargeAgainstTariffs(
                                provider = normalizedProvider,
                                transactionType = txn.transactionType,
                                principalMinor = txn.amountMinor,
                                actualAdditionalChargesMinor = actualAdditionalCharges,
                                transactionTimestamp = txn.transactionDate,
                                rules = tariffRules
                            )
                            if (matchedTariff != null) {
                                Tuple5(
                                    ReconciliationStatus.CALCULATED,
                                    "MISSING_FEES",
                                    matchedTariff.rule.id,
                                    matchedTariff.totalChargesMinor,
                                    "Total deduction (${Money.format(actualTotalDeduction)}) includes ${Money.format(actualAdditionalCharges)} matching tariff rule '${matchedTariff.rule.provider} ${matchedTariff.rule.transactionType}'."
                                )
                            } else {
                                Tuple5(
                                    ReconciliationStatus.UNRESOLVED,
                                    "UNEXPLAINED_ADDITIONAL_CHARGE",
                                    null,
                                    0L,
                                    "Total deduction (${Money.format(actualTotalDeduction)}) exceeds principal (${Money.format(txn.amountMinor)}) by ${Money.format(actualAdditionalCharges)} without a stated fee. Marked for review."
                                )
                            }
                        }
                        else -> {
                            Tuple5(
                                ReconciliationStatus.UNRESOLVED,
                                "MISSING_TRANSACTION",
                                null,
                                0L,
                                "Confirmed balance (${Money.format(confirmedNew)}) disagrees with expected (${Money.format(expectedAfter)}). Possible missed transaction."
                            )
                        }
                    }

                    if (status == ReconciliationStatus.UNRESOLVED) hasUnresolvedTransactions = true

                    TransactionReconciliationResult(
                        transactionId = txn.id,
                        provider = normalizedProvider,
                        transactionType = txn.transactionType,
                        direction = txn.direction,
                        principalAmountMinor = txn.amountMinor,
                        explicitChargesMinor = explicitCharges,
                        appliedTariffRuleId = tariffMatchId,
                        estimatedChargesMinor = estimatedCharges,
                        previousBalanceMinor = effectivePrevConfirmed,
                        newBalanceMinor = confirmedNew,
                        confirmedNewBalanceMinor = confirmedNew,
                        expectedBalanceAfterMinor = expectedAfter,
                        totalDeductionMinor = actualTotalDeduction,
                        actualAdditionalChargesMinor = actualAdditionalCharges,
                        netCreditMinor = 0L,
                        discrepancyMinor = diff,
                        reconciliationStatus = status,
                        suspectedCause = cause,
                        explanation = explanation
                    )
                } else if (confirmedNew != null) {
                    val expectedAfter = runningExpectedBalance - (txn.amountMinor + explicitCharges)
                    val totalDeduction = txn.amountMinor + explicitCharges
                    val status = if (isReversedOriginal) ReconciliationStatus.REVERSED else ReconciliationStatus.VERIFIED
                    TransactionReconciliationResult(
                        transactionId = txn.id,
                        provider = normalizedProvider,
                        transactionType = txn.transactionType,
                        direction = txn.direction,
                        principalAmountMinor = txn.amountMinor,
                        explicitChargesMinor = explicitCharges,
                        appliedTariffRuleId = txn.appliedTariffRuleId,
                        previousBalanceMinor = effectivePrevConfirmed ?: runningExpectedBalance,
                        newBalanceMinor = confirmedNew,
                        confirmedNewBalanceMinor = confirmedNew,
                        expectedBalanceAfterMinor = expectedAfter,
                        totalDeductionMinor = totalDeduction,
                        actualAdditionalChargesMinor = explicitCharges,
                        netCreditMinor = 0L,
                        discrepancyMinor = 0L,
                        reconciliationStatus = status,
                        explanation = if (isReversedOriginal) "Reversed transaction anchored at ${Money.format(confirmedNew)}." else "Confirmed balance anchored at ${Money.format(confirmedNew)}."
                    )
                } else {
                    val tariffMatch = if (explicitCharges == 0L) {
                        TariffEngine.findMatchingTariff(
                            provider = normalizedProvider,
                            transactionType = txn.transactionType,
                            amountMinor = txn.amountMinor,
                            transactionTimestamp = txn.transactionDate,
                            rules = tariffRules
                        )
                    } else null

                    val appliedEst = tariffMatch?.totalChargesMinor ?: 0L
                    val totalDeduction = txn.amountMinor + explicitCharges + appliedEst
                    val expectedAfter = runningExpectedBalance - totalDeduction
                    val status = when {
                        isReversedOriginal -> ReconciliationStatus.REVERSED
                        tariffMatch != null -> {
                            hasEstimatedTransactions = true
                            ReconciliationStatus.ESTIMATED
                        }
                        else -> ReconciliationStatus.CALCULATED
                    }
                    TransactionReconciliationResult(
                        transactionId = txn.id,
                        provider = normalizedProvider,
                        transactionType = txn.transactionType,
                        direction = txn.direction,
                        principalAmountMinor = txn.amountMinor,
                        explicitChargesMinor = explicitCharges,
                        appliedTariffRuleId = tariffMatch?.rule?.id ?: txn.appliedTariffRuleId,
                        estimatedChargesMinor = appliedEst,
                        previousBalanceMinor = effectivePrevConfirmed ?: runningExpectedBalance,
                        newBalanceMinor = expectedAfter,
                        confirmedNewBalanceMinor = null,
                        expectedBalanceAfterMinor = expectedAfter,
                        totalDeductionMinor = totalDeduction,
                        actualAdditionalChargesMinor = explicitCharges + appliedEst,
                        netCreditMinor = 0L,
                        discrepancyMinor = 0L,
                        reconciliationStatus = status,
                        explanation = when (status) {
                            ReconciliationStatus.ESTIMATED -> "Estimated charge (${Money.format(appliedEst)}) applied from tariff rule without provider closing balance."
                            ReconciliationStatus.REVERSED -> "Original transaction subsequently reversed."
                            else -> "Calculated from principal (${Money.format(txn.amountMinor)}) and stated charges (${Money.format(explicitCharges)})."
                        }
                    )
                }
            } else {
                // CREDIT (Incoming transfer, Deposit, Loan disbursement, Reversal credit, Refund)
                val expectedNetCredit = (txn.amountMinor - explicitCharges).coerceAtLeast(0L)
                if (effectivePrevConfirmed != null && confirmedNew != null) {
                    val actualNetCredit = confirmedNew - effectivePrevConfirmed
                    val expectedAfter = effectivePrevConfirmed + expectedNetCredit
                    val diff = expectedAfter - confirmedNew
                    val status = when {
                        isReversedOriginal -> ReconciliationStatus.REVERSED
                        diff == 0L -> ReconciliationStatus.VERIFIED
                        else -> {
                            hasUnresolvedTransactions = true
                            ReconciliationStatus.UNRESOLVED
                        }
                    }
                    val cause = if (status == ReconciliationStatus.UNRESOLVED) {
                        if (txn.transactionType == "REVERSAL" || txn.transactionType == "REFUND") "MISSING_REVERSAL" else "CREDIT_DISCREPANCY"
                    } else null
                    TransactionReconciliationResult(
                        transactionId = txn.id,
                        provider = normalizedProvider,
                        transactionType = txn.transactionType,
                        direction = txn.direction,
                        principalAmountMinor = txn.amountMinor,
                        explicitChargesMinor = explicitCharges,
                        appliedTariffRuleId = txn.appliedTariffRuleId,
                        previousBalanceMinor = effectivePrevConfirmed,
                        newBalanceMinor = confirmedNew,
                        confirmedNewBalanceMinor = confirmedNew,
                        expectedBalanceAfterMinor = expectedAfter,
                        totalDeductionMinor = explicitCharges,
                        actualAdditionalChargesMinor = explicitCharges,
                        netCreditMinor = actualNetCredit,
                        discrepancyMinor = diff,
                        reconciliationStatus = status,
                        suspectedCause = cause,
                        explanation = if (diff == 0L) {
                            "Incoming net credit (${Money.format(actualNetCredit)}) matches confirmed balance increase."
                        } else {
                            "Actual net credit (${Money.format(actualNetCredit)}) differs from expected (${Money.format(expectedNetCredit)}) by ${Money.format(diff)}."
                        }
                    )
                } else if (confirmedNew != null) {
                    val expectedAfter = runningExpectedBalance + expectedNetCredit
                    val status = if (isReversedOriginal) ReconciliationStatus.REVERSED else ReconciliationStatus.VERIFIED
                    TransactionReconciliationResult(
                        transactionId = txn.id,
                        provider = normalizedProvider,
                        transactionType = txn.transactionType,
                        direction = txn.direction,
                        principalAmountMinor = txn.amountMinor,
                        explicitChargesMinor = explicitCharges,
                        previousBalanceMinor = effectivePrevConfirmed ?: runningExpectedBalance,
                        newBalanceMinor = confirmedNew,
                        confirmedNewBalanceMinor = confirmedNew,
                        expectedBalanceAfterMinor = expectedAfter,
                        totalDeductionMinor = explicitCharges,
                        actualAdditionalChargesMinor = explicitCharges,
                        netCreditMinor = expectedNetCredit,
                        discrepancyMinor = 0L,
                        reconciliationStatus = status,
                        explanation = "Incoming credit anchored at confirmed balance ${Money.format(confirmedNew)}."
                    )
                } else {
                    val expectedAfter = runningExpectedBalance + expectedNetCredit
                    val status = if (isReversedOriginal) ReconciliationStatus.REVERSED else ReconciliationStatus.CALCULATED
                    TransactionReconciliationResult(
                        transactionId = txn.id,
                        provider = normalizedProvider,
                        transactionType = txn.transactionType,
                        direction = txn.direction,
                        principalAmountMinor = txn.amountMinor,
                        explicitChargesMinor = explicitCharges,
                        previousBalanceMinor = effectivePrevConfirmed ?: runningExpectedBalance,
                        newBalanceMinor = expectedAfter,
                        confirmedNewBalanceMinor = null,
                        expectedBalanceAfterMinor = expectedAfter,
                        totalDeductionMinor = explicitCharges,
                        actualAdditionalChargesMinor = explicitCharges,
                        netCreditMinor = expectedNetCredit,
                        discrepancyMinor = 0L,
                        reconciliationStatus = status,
                        explanation = "Calculated incoming credit (${Money.format(expectedNetCredit)})."
                    )
                }
            }

            runningExpectedBalance += Money.walletDeltaMinor(txn)
            immediatePrevConfirmedBalance = confirmedNew
            if (confirmedNew != null && txn.transactionDate >= highestConfirmedTimestamp) {
                highestConfirmedTimestamp = txn.transactionDate
                latestConfirmedBalanceFromTxns = confirmedNew
            }
            results.add(res)
        }

        val integrity = analyzeWalletIntegrity(
            provider = normalizedProvider,
            openingBalanceMinor = openingBalanceMinor,
            lastReportedBalanceMinor = lastReportedBalanceMinor ?: latestConfirmedBalanceFromTxns,
            transactions = sortedAll
        )

        val effectiveConfirmedBalance = lastReportedBalanceMinor ?: latestConfirmedBalanceFromTxns
        val overallDiscrepancy = if (effectiveConfirmedBalance != null) {
            integrity.calculatedBalanceMinor - effectiveConfirmedBalance
        } else 0L

        val investigation = investigateDiscrepancyCause(
            integrity = integrity,
            txnResults = results,
            adjustments = adjustments.filter { it.provider.uppercase(Locale.ENGLISH).trim() == normalizedProvider }
        )

        val walletStatus = when {
            effectiveConfirmedBalance == null && integrity.postedTransactionCount == 0 -> WalletReconciliationStatus.UNRECONCILED
            overallDiscrepancy != 0L || hasUnresolvedTransactions || integrity.hasChainGaps -> WalletReconciliationStatus.DISCREPANCY
            hasEstimatedTransactions || effectiveConfirmedBalance == null -> WalletReconciliationStatus.PROVISIONAL
            else -> WalletReconciliationStatus.VERIFIED
        }

        return WalletSequenceAuditResult(
            provider = normalizedProvider,
            openingBalanceMinor = openingBalanceMinor,
            calculatedBalanceMinor = integrity.calculatedBalanceMinor,
            confirmedBalanceMinor = effectiveConfirmedBalance,
            lastBalanceUpdate = lastBalanceUpdate ?: highestConfirmedTimestamp.takeIf { it != Long.MIN_VALUE },
            discrepancyMinor = overallDiscrepancy,
            walletStatus = walletStatus,
            suspectedCause = investigation.first,
            candidateExplanations = investigation.second,
            transactionResults = results,
            integrityReport = integrity
        )
    }

    private data class Tuple5<A, B, C, D, E>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E)

    fun investigateDiscrepancyCause(
        integrity: WalletIntegrityReport,
        txnResults: List<TransactionReconciliationResult>,
        adjustments: List<BalanceAdjustment> = emptyList()
    ): Pair<String?, List<String>> {
        val causes = mutableListOf<String>()
        var primaryCode: String? = null

        val unresolvedFeeConflicts = txnResults.filter {
            it.suspectedCause == "FEE_CONFLICT" || it.suspectedCause == "UNEXPLAINED_ADDITIONAL_CHARGE"
        }
        if (unresolvedFeeConflicts.isNotEmpty()) {
            primaryCode = unresolvedFeeConflicts.first().suspectedCause
            val extraSum = unresolvedFeeConflicts.sumOf { it.actualAdditionalChargesMinor - it.explicitChargesMinor }
            causes.add(
                "${unresolvedFeeConflicts.size} transaction(s) have unstated or conflicting fees/charges totaling ${Money.format(extraSum)}."
            )
        }

        if (integrity.chainBreaks.isNotEmpty()) {
            if (primaryCode == null) primaryCode = "MISSING_TRANSACTION"
            val totalChainGap = integrity.chainBreaks.sumOf { it.gapMinor }
            causes.add(
                "${integrity.chainBreaks.size} balance chain gap(s) totaling ${Money.format(totalChainGap)} suggest missed SMS or unrecorded debits/credits."
            )
        }

        if (integrity.impliedOpeningFromFirstAnchorMinor != null &&
            integrity.openingBalanceMinor != integrity.impliedOpeningFromFirstAnchorMinor &&
            !integrity.hasChainGaps &&
            integrity.discrepancyMinor != 0L
        ) {
            if (primaryCode == null) primaryCode = "MISSING_OPENING_BALANCE"
            causes.add(
                "Clean chain implies opening balance of ${Money.format(integrity.impliedOpeningFromFirstAnchorMinor)} vs configured ${Money.format(integrity.openingBalanceMinor)}."
            )
        }

        val duplicateWarnings = txnResults.filter { it.reconciliationStatus == ReconciliationStatus.DUPLICATE }
        if (duplicateWarnings.isNotEmpty()) {
            if (primaryCode == null) primaryCode = "POSSIBLE_DUPLICATE"
            causes.add("${duplicateWarnings.size} duplicate transaction(s) detected and isolated.")
        }

        if (adjustments.isNotEmpty()) {
            causes.add("${adjustments.size} manual balance adjustment(s) recorded in audit history.")
        }

        if (causes.isEmpty() && integrity.discrepancyMinor != 0L) {
            primaryCode = "MISSING_TRANSACTION"
            causes.add(
                "Calculated balance (${Money.format(integrity.calculatedBalanceMinor)}) differs from provider balance (${Money.format(integrity.lastReportedBalanceMinor ?: 0L)}) by ${Money.format(integrity.discrepancyMinor)}."
            )
        }

        return primaryCode to causes
    }

    /**
     * Ensures journal_entries and journal_lines are strictly synchronized with posted transactions,
     * removes orphaned/duplicate entries, validates debits == credits and exact wallet delta,
     * and updates account reconciliation state & ReconciliationRecord snapshots.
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
                txn.reconciliationStatus != ReconciliationStatus.DUPLICATE &&
                txn.direction != "NONE" &&
                (txn.amountMinor > 0L || txn.totalChargesMinor > 0L)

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

        val assetProviders = (accountDao.getAllAccounts()
            .filter { it.accountType == "ASSET" }
            .map { it.provider.uppercase(Locale.ENGLISH).trim() } + listOf("AIRTEL", "MTN")).distinct()

        for (provider in assetProviders) {
            val acc = accountDao.getAccountByProvider(provider) ?: continue
            val reported = acc.lastReportedBalanceMinor
            if (reported != null) {
                auditBalanceAgainstSms(
                    database = database,
                    provider = provider,
                    reportedBalanceMinor = reported,
                    reference = "LEDGER_SYNC",
                    timestamp = acc.lastBalanceUpdate ?: System.currentTimeMillis()
                )
            } else {
                val calculated = calculateRunningBalance(database, provider)
                val status = if (allTxns.any { it.provider.equals(provider, true) && it.status == "SUCCESSFUL" }) {
                    WalletReconciliationStatus.PROVISIONAL
                } else {
                    WalletReconciliationStatus.UNRECONCILED
                }
                accountDao.updateCalculatedAndStatus(provider, calculated, status)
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
            lastReconciledTime = account.reconciledAt,
            walletStatus = account.reconciliationStatus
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
        val transactionDao = database.transactionDao()
        val tariffRuleDao = database.tariffRuleDao()
        val adjustmentDao = database.balanceAdjustmentDao()
        val discrepancyDao = database.reconciliationDiscrepancyDao()
        val reconciliationRecordDao = database.reconciliationRecordDao()
        val auditEventDao = database.auditEventDao()

        val account = accountDao.getAccountByProvider(normalizedProvider)
        val providerTxns = transactionDao.getTransactionsForProviderChronological(normalizedProvider)
        val tariffRules = tariffRuleDao.getActiveTariffRules()
        val adjustments = adjustmentDao.getAdjustmentsForProvider(normalizedProvider)

        val sequenceAudit = reconcileWalletSequence(
            provider = normalizedProvider,
            openingBalanceMinor = account?.openingBalanceMinor ?: 0L,
            lastReportedBalanceMinor = reportedBalanceMinor,
            lastBalanceUpdate = timestamp,
            transactions = providerTxns,
            tariffRules = tariffRules,
            adjustments = adjustments
        )

        // Update transaction-level reconciliation statuses & total deductions when changed
        val resById = sequenceAudit.transactionResults.associateBy { it.transactionId }
        for (txn in providerTxns) {
            val res = resById[txn.id] ?: continue
            val newStatus = if (txn.needsReview && res.reconciliationStatus == ReconciliationStatus.CALCULATED) {
                ReconciliationStatus.PENDING
            } else {
                res.reconciliationStatus
            }
            val newTotalDed = if (txn.direction == "DEBIT") res.totalDeductionMinor else txn.totalDeductionMinor
            val newNetCredit = if (txn.direction == "CREDIT") res.netCreditMinor else txn.netCreditMinor
            if (txn.reconciliationStatus != newStatus ||
                txn.totalDeductionMinor != newTotalDed ||
                txn.netCreditMinor != newNetCredit ||
                txn.appliedTariffRuleId != res.appliedTariffRuleId
            ) {
                transactionDao.updateTransaction(
                    txn.copy(
                        reconciliationStatus = newStatus,
                        totalDeductionMinor = newTotalDed,
                        netCreditMinor = newNetCredit,
                        appliedTariffRuleId = res.appliedTariffRuleId
                    )
                )
            }
        }

        val walletStatus = sequenceAudit.walletStatus
        val isClean = discrepancyMinor == 0L && walletStatus != WalletReconciliationStatus.DISCREPANCY
        accountDao.updateCalculatedAndStatus(
            provider = normalizedProvider,
            calculatedBalanceMinor = calculated,
            reconciliationStatus = walletStatus
        )
        accountDao.updateIsReconciled(
            provider = normalizedProvider,
            isReconciled = discrepancyMinor == 0L
        )

        reconciliationRecordDao.insertRecord(
            ReconciliationRecord(
                walletId = account?.id ?: 0L,
                provider = normalizedProvider,
                expectedBalanceMinor = calculated,
                confirmedBalanceMinor = reportedBalanceMinor,
                discrepancyAmountMinor = discrepancyMinor,
                reconciliationMethod = if (reference == "LEDGER_SYNC") "OUT_OF_ORDER_RECHECK" else "CONFIRMED_BALANCE_PAIR",
                status = walletStatus,
                notes = buildString {
                    if (!reference.isNullOrBlank()) append("Ref: $reference. ")
                    if (!sequenceAudit.suspectedCause.isNullOrBlank()) append("Cause: ${sequenceAudit.suspectedCause}. ")
                    append(sequenceAudit.candidateExplanations.joinToString(" "))
                }.trim(),
                createdAt = timestamp
            )
        )

        if (discrepancyMinor == 0L) {
            discrepancyDao.resolveAllForProvider(
                normalizedProvider,
                "Auto-resolved: ledger balance matches reported SMS balance (${Money.format(reportedBalanceMinor)})"
            )
            return
        }

        val explanationSummary = sequenceAudit.candidateExplanations.firstOrNull()
            ?: "Discrepancy of ${Money.format(discrepancyMinor)} detected against reported balance"

        val existing = discrepancyDao.getUnresolvedDiscrepanciesForProvider(normalizedProvider)
        val alreadyTracked = existing.any {
            it.reportedBalanceMinor == reportedBalanceMinor &&
                it.calculatedBalanceMinor == calculated &&
                it.suspectedCause == sequenceAudit.suspectedCause
        }
        if (alreadyTracked) return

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
                resolutionNotes = explanationSummary,
                explanation = sequenceAudit.candidateExplanations.joinToString("\n"),
                suspectedCause = sequenceAudit.suspectedCause
            )
        )

        auditEventDao.insertAuditEvent(
            AuditEvent(
                eventType = "DISCREPANCY_DETECTED",
                recordTable = "reconciliation_discrepancies",
                recordId = null,
                details = "Provider $normalizedProvider reported ${Money.format(reportedBalanceMinor)} vs calculated ${Money.format(calculated)} (diff: ${Money.format(discrepancyMinor)}). Cause: ${sequenceAudit.suspectedCause ?: "UNSPECIFIED"}"
            )
        )
    }
}
