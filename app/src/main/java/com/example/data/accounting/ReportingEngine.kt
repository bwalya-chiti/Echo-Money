package com.example.data.accounting

import com.example.data.AppDatabase
import com.example.data.model.Money
import com.example.data.model.ReconciliationStatus
import com.example.data.model.Transaction
import java.util.Calendar
import java.util.Locale

enum class CostOfMoneyPeriodFilter {
    DAY,
    WEEK,
    MONTH,
    CUSTOM
}

data class CostOfMoneySummary(
    val period: CostOfMoneyPeriodFilter,
    val startTimestamp: Long,
    val endTimestamp: Long,
    val airtelChargesMinor: Long,
    val mtnChargesMinor: Long,
    val bankChargesMinor: Long,
    val cardFeesMinor: Long,
    val loanInterestMinor: Long,
    val loanProcessingAndPenaltiesMinor: Long,
    val leviesAndTaxesMinor: Long,
    val otherChargesMinor: Long,
    val totalCostOfMoneyMinor: Long,
    val contributingTransactionCount: Int
) {
    val airtelCharges: Double get() = Money.toZmw(airtelChargesMinor)
    val mtnCharges: Double get() = Money.toZmw(mtnChargesMinor)
    val bankCharges: Double get() = Money.toZmw(bankChargesMinor)
    val cardFees: Double get() = Money.toZmw(cardFeesMinor)
    val loanInterest: Double get() = Money.toZmw(loanInterestMinor)
    val loanProcessingAndPenalties: Double get() = Money.toZmw(loanProcessingAndPenaltiesMinor)
    val leviesAndTaxes: Double get() = Money.toZmw(leviesAndTaxesMinor)
    val otherCharges: Double get() = Money.toZmw(otherChargesMinor)
    val totalCostOfMoney: Double get() = Money.toZmw(totalCostOfMoneyMinor)
}

data class DailyFinancialStatement(
    val dateTimestamp: Long,
    val openingBalanceTotalMinor: Long,
    val closingBalanceTotalMinor: Long,
    val externalMoneyReceivedMinor: Long,
    val earnedIncomeMinor: Long,
    val loanProceedsMinor: Long,
    val externalMoneySentMinor: Long,
    val actualExpenditureMinor: Long,
    val loanRepaymentsMinor: Long,
    val cashWithdrawalsMinor: Long,
    val feesMinor: Long,
    val reversalsMinor: Long,
    val internalTransfersMinor: Long,
    val pendingReviewCount: Int,
    val discrepancyCount: Int,
    val netExternalCashFlowMinor: Long,
    val netEarnedIncomeMinor: Long,
    val netAccountMovementMinor: Long
) {
    val openingBalanceTotal: Double get() = Money.toZmw(openingBalanceTotalMinor)
    val closingBalanceTotal: Double get() = Money.toZmw(closingBalanceTotalMinor)
    val externalMoneyReceived: Double get() = Money.toZmw(externalMoneyReceivedMinor)
    val earnedIncome: Double get() = Money.toZmw(earnedIncomeMinor)
    val loanProceeds: Double get() = Money.toZmw(loanProceedsMinor)
    val externalMoneySent: Double get() = Money.toZmw(externalMoneySentMinor)
    val actualExpenditure: Double get() = Money.toZmw(actualExpenditureMinor)
    val loanRepayments: Double get() = Money.toZmw(loanRepaymentsMinor)
    val cashWithdrawals: Double get() = Money.toZmw(cashWithdrawalsMinor)
    val fees: Double get() = Money.toZmw(feesMinor)
    val reversals: Double get() = Money.toZmw(reversalsMinor)
    val internalTransfers: Double get() = Money.toZmw(internalTransfersMinor)
    val netExternalCashFlow: Double get() = Money.toZmw(netExternalCashFlowMinor)
    val netEarnedIncome: Double get() = Money.toZmw(netEarnedIncomeMinor)
    val netAccountMovement: Double get() = Money.toZmw(netAccountMovementMinor)
}

object ReportingEngine {

    private fun computeCombinedWalletDelta(txns: List<Transaction>): Long {
        var delta = 0L
        for (t in txns) {
            if (t.provider.uppercase() !in listOf("AIRTEL", "MTN", "BANK", "CARD")) continue
            delta += Money.walletDeltaMinor(t)
        }
        return delta
    }

    /**
     * Pure-Kotlin "THE COST OF MONEY" calculator.
     * Aggregates all Airtel charges, MTN charges, Bank charges, Card fees, Loan interest,
     * Loan processing/penalties, Government levies, and Other charges for the selected period
     * without ever double-counting standalone FEE entries and embedded transaction charges.
     */
    fun calculateCostOfMoney(
        transactions: List<Transaction>,
        period: CostOfMoneyPeriodFilter = CostOfMoneyPeriodFilter.MONTH,
        customStartMs: Long? = null,
        customEndMs: Long? = null,
        referenceTimeMs: Long = System.currentTimeMillis()
    ): CostOfMoneySummary {
        val (startMs, endMs) = resolvePeriodBounds(period, customStartMs, customEndMs, referenceTimeMs)

        var airtel = 0L
        var mtn = 0L
        var bank = 0L
        var card = 0L
        var interest = 0L
        var loanPenalties = 0L
        var levies = 0L
        var other = 0L
        var count = 0

        for (t in transactions) {
            if (t.transactionDate !in startMs..endMs) continue
            if (t.status != "SUCCESSFUL" && t.status != "REVERSED") continue
            if (t.reconciliationStatus == ReconciliationStatus.DUPLICATE) continue

            val provider = t.provider.uppercase(Locale.ENGLISH).trim()
            val hasStandaloneFee = t.transactionType == "FEE" && t.amountMinor > 0L
            val hasSubCharges = t.totalChargesMinor > 0L
            if (!hasStandaloneFee && !hasSubCharges) continue

            count++

            // Sub-charges on any transaction
            levies += t.levyMinor
            interest += t.interestMinor
            loanPenalties += t.penaltyMinor

            if (t.feeMinor > 0L) {
                when (provider) {
                    "AIRTEL" -> airtel += t.feeMinor
                    "MTN" -> mtn += t.feeMinor
                    "BANK" -> bank += t.feeMinor
                    "CARD" -> card += t.feeMinor
                    else -> other += t.feeMinor
                }
            }

            if (t.otherChargesMinor > 0L) {
                when {
                    t.transactionType == "LOAN_REPAYMENT" || t.transactionType == "LOAN_DISBURSEMENT" ->
                        loanPenalties += t.otherChargesMinor
                    provider == "BANK" -> bank += t.otherChargesMinor
                    provider == "CARD" -> card += t.otherChargesMinor
                    else -> other += t.otherChargesMinor
                }
            }

            // Standalone FEE transaction (principal amountMinor IS the fee/interest/penalty/levy)
            if (hasStandaloneFee) {
                val hint = "${t.categoryName} ${t.description.orEmpty()}".lowercase(Locale.ENGLISH)
                when {
                    hint.contains("interest") -> interest += t.amountMinor
                    hint.contains("penalty") || hint.contains("late") || hint.contains("surcharge") ||
                        (hint.contains("loan") && hint.contains("processing")) -> loanPenalties += t.amountMinor
                    hint.contains("levy") || hint.contains("tax") || hint.contains("vat") || hint.contains("excise") ->
                        levies += t.amountMinor
                    provider == "AIRTEL" -> airtel += t.amountMinor
                    provider == "MTN" -> mtn += t.amountMinor
                    provider == "BANK" -> bank += t.amountMinor
                    provider == "CARD" -> card += t.amountMinor
                    else -> other += t.amountMinor
                }
            }
        }

        val total = airtel + mtn + bank + card + interest + loanPenalties + levies + other
        return CostOfMoneySummary(
            period = period,
            startTimestamp = startMs,
            endTimestamp = endMs,
            airtelChargesMinor = airtel,
            mtnChargesMinor = mtn,
            bankChargesMinor = bank,
            cardFeesMinor = card,
            loanInterestMinor = interest,
            loanProcessingAndPenaltiesMinor = loanPenalties,
            leviesAndTaxesMinor = levies,
            otherChargesMinor = other,
            totalCostOfMoneyMinor = total,
            contributingTransactionCount = count
        )
    }

    fun resolvePeriodBounds(
        period: CostOfMoneyPeriodFilter,
        customStartMs: Long? = null,
        customEndMs: Long? = null,
        referenceTimeMs: Long = System.currentTimeMillis()
    ): Pair<Long, Long> {
        if (period == CostOfMoneyPeriodFilter.CUSTOM && customStartMs != null && customEndMs != null) {
            return minOf(customStartMs, customEndMs) to maxOf(customStartMs, customEndMs)
        }
        val cal = Calendar.getInstance().apply {
            timeInMillis = referenceTimeMs
        }
        val endCal = Calendar.getInstance().apply {
            timeInMillis = referenceTimeMs
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        val endMs = customEndMs ?: endCal.timeInMillis
        val startCal = Calendar.getInstance().apply {
            timeInMillis = referenceTimeMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            when (period) {
                CostOfMoneyPeriodFilter.DAY -> Unit
                CostOfMoneyPeriodFilter.WEEK -> add(Calendar.DAY_OF_YEAR, -6)
                CostOfMoneyPeriodFilter.MONTH -> set(Calendar.DAY_OF_MONTH, 1)
                CostOfMoneyPeriodFilter.CUSTOM -> add(Calendar.DAY_OF_YEAR, -29)
            }
        }
        return (customStartMs ?: startCal.timeInMillis) to endMs
    }

    suspend fun generateDailyStatement(database: AppDatabase, targetDate: Long = System.currentTimeMillis()): DailyFinancialStatement {
        val transactionDao = database.transactionDao()
        val accountDao = database.accountDao()
        val discrepancyDao = database.reconciliationDiscrepancyDao()

        val cal = Calendar.getInstance().apply {
            timeInMillis = targetDate
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfDay = cal.timeInMillis
        cal.add(Calendar.DAY_OF_MONTH, 1)
        val endOfDay = cal.timeInMillis - 1

        val allTxns = transactionDao.getAllTransactions()
        val postedTxns = allTxns.filter {
            (it.status == "SUCCESSFUL" || it.status == "REVERSED") &&
                it.reconciliationStatus != ReconciliationStatus.DUPLICATE
        }
        val dayTxns = postedTxns.filter { it.transactionDate in startOfDay..endOfDay }

        var received = 0L
        var earned = 0L
        var loans = 0L
        var sent = 0L
        var actualExpenses = 0L
        var loanRepayments = 0L
        var cashWithdrawals = 0L
        var fees = 0L
        var creditReversals = 0L
        var debitReversals = 0L
        var internalTransfers = 0L

        for (t in dayTxns) {
            fees += t.totalChargesMinor
            when (t.transactionType) {
                "INCOMING_TRANSFER" -> {
                    if (t.isInternalTransfer) {
                        internalTransfers += t.amountMinor
                    } else {
                        received += t.amountMinor
                        val isSalaryOrBiz = t.categoryName.contains("salary", ignoreCase = true) || t.categoryName.contains("business", ignoreCase = true)
                        if (isSalaryOrBiz) earned += t.amountMinor
                    }
                }
                "LOAN_DISBURSEMENT" -> {
                    loans += t.amountMinor
                }
                "OUTGOING_TRANSFER" -> {
                    if (t.isInternalTransfer) {
                        internalTransfers += t.amountMinor
                    } else {
                        sent += t.amountMinor
                        actualExpenses += t.amountMinor
                    }
                }
                "MERCHANT_PAYMENT" -> {
                    sent += t.amountMinor
                    actualExpenses += t.amountMinor
                }
                "CASH_WITHDRAWAL" -> {
                    cashWithdrawals += t.amountMinor
                    sent += t.amountMinor
                    actualExpenses += t.amountMinor
                }
                "CASH_DEPOSIT" -> {
                    received += t.amountMinor
                }
                "LOAN_REPAYMENT" -> {
                    loanRepayments += t.amountMinor
                }
                "FEE" -> {
                    fees += t.amountMinor
                }
                "REVERSAL", "REFUND" -> {
                    if (t.direction == "DEBIT") {
                        debitReversals += t.amountMinor
                    } else {
                        creditReversals += t.amountMinor
                    }
                }
            }
        }

        val accounts = accountDao.getAllAccounts()
        val baseOpeningTotal = accounts
            .filter { it.provider in listOf("AIRTEL", "MTN", "BANK", "CARD") }
            .sumOf { it.openingBalanceMinor }

        val priorDelta = computeCombinedWalletDelta(postedTxns.filter { it.transactionDate < startOfDay })
        val dayDelta = computeCombinedWalletDelta(dayTxns)

        val openingAtStartOfDay = baseOpeningTotal + priorDelta
        val closingAtEndOfDay = openingAtStartOfDay + dayDelta
        val netMovement = closingAtEndOfDay - openingAtStartOfDay

        val netReceived = (received - debitReversals).coerceAtLeast(0L)
        val netSent = (sent - creditReversals).coerceAtLeast(0L)
        val netActualExpenses = (actualExpenses - creditReversals).coerceAtLeast(0L)
        val totalReversals = creditReversals + debitReversals

        val netExternalFlow = (received + loans + creditReversals) - (sent + loanRepayments + debitReversals + fees)
        val netEarned = netReceived - (netActualExpenses + fees)

        val pendingReview = allTxns.count { it.needsReview }
        val unresolvedDiscrepancies = discrepancyDao.getUnresolvedDiscrepancies().size

        return DailyFinancialStatement(
            dateTimestamp = startOfDay,
            openingBalanceTotalMinor = openingAtStartOfDay,
            closingBalanceTotalMinor = closingAtEndOfDay,
            externalMoneyReceivedMinor = netReceived,
            earnedIncomeMinor = earned,
            loanProceedsMinor = loans,
            externalMoneySentMinor = netSent,
            actualExpenditureMinor = netActualExpenses,
            loanRepaymentsMinor = loanRepayments,
            cashWithdrawalsMinor = cashWithdrawals,
            feesMinor = fees,
            reversalsMinor = totalReversals,
            internalTransfersMinor = internalTransfers,
            pendingReviewCount = pendingReview,
            discrepancyCount = unresolvedDiscrepancies,
            netExternalCashFlowMinor = netExternalFlow,
            netEarnedIncomeMinor = netEarned,
            netAccountMovementMinor = netMovement
        )
    }
}
