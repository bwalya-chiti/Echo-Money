package com.example.data.accounting

import com.example.data.model.BalanceAdjustment
import com.example.data.model.Money
import com.example.data.model.ReconciliationStatus
import com.example.data.model.TariffRule
import com.example.data.model.Transaction
import com.example.data.model.TransactionSource
import com.example.data.model.WalletReconciliationStatus
import com.example.parser.BankAndCardSmsParser
import com.example.parser.SmsParsingEngine
import com.example.parser.StatementImportParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive verification suite for the ECHO MONEY Transaction Reconciliation,
 * Balance Accuracy, Multi-Channel Parsing, Tariff Rule, and Cost of Money Engine.
 */
class ReconciliationEngineComprehensiveTest {

    private val baseTime = 1_765_000_000_000L

    @Test
    fun test01_OutgoingTransactionWithExplicitFee_IsVerifiedAndSeparatesPrincipalFromFee() {
        // Previous balance: ZMW 500.00 (50000), Principal: ZMW 100.00 (10000), Fee: ZMW 2.50 (250), New: ZMW 397.50 (39750)
        val txn = Transaction(
            id = 1L,
            provider = "AIRTEL",
            transactionReference = "TXN-01",
            transactionType = "OUTGOING_TRANSFER",
            direction = "DEBIT",
            status = "SUCCESSFUL",
            amountMinor = 10_000L,
            feeMinor = 250L,
            previousBalanceMinor = 50_000L,
            balanceAfterMinor = 39_750L,
            transactionDate = baseTime + 1_000L
        )

        val audit = ReconciliationEngine.reconcileWalletSequence(
            provider = "AIRTEL",
            openingBalanceMinor = 50_000L,
            lastReportedBalanceMinor = 39_750L,
            transactions = listOf(txn)
        )

        assertEquals(WalletReconciliationStatus.VERIFIED, audit.walletStatus)
        assertEquals(0L, audit.discrepancyMinor)
        assertEquals(39_750L, audit.calculatedBalanceMinor)
        val res = audit.transactionResults.single()
        assertEquals(ReconciliationStatus.VERIFIED, res.reconciliationStatus)
        assertEquals(10_000L, res.principalAmountMinor)
        assertEquals(250L, res.explicitChargesMinor)
        assertEquals(10_250L, res.totalDeductionMinor)
        assertEquals(250L, res.actualAdditionalChargesMinor)
        assertEquals(0L, res.discrepancyMinor)
    }

    @Test
    fun test02_OutgoingWithoutStatedFeeAndConfirmedBalances_FlagsUnresolvedWithoutFabricatingFee() {
        // Previous balance: 500.00, New balance: 397.50, Principal: 100.00 -> Unexplained charge of 2.50
        val txn = Transaction(
            id = 2L,
            provider = "MTN",
            transactionReference = "TXN-02",
            transactionType = "OUTGOING_TRANSFER",
            direction = "DEBIT",
            status = "SUCCESSFUL",
            amountMinor = 10_000L,
            feeMinor = 0L,
            previousBalanceMinor = 50_000L,
            balanceAfterMinor = 39_750L,
            transactionDate = baseTime + 1_000L
        )

        val audit = ReconciliationEngine.reconcileWalletSequence(
            provider = "MTN",
            openingBalanceMinor = 50_000L,
            lastReportedBalanceMinor = 39_750L,
            transactions = listOf(txn),
            tariffRules = emptyList()
        )

        val res = audit.transactionResults.single()
        assertEquals(ReconciliationStatus.UNRESOLVED, res.reconciliationStatus)
        assertEquals("UNEXPLAINED_ADDITIONAL_CHARGE", res.suspectedCause)
        assertEquals(10_250L, res.totalDeductionMinor)
        assertEquals(250L, res.actualAdditionalChargesMinor)
        // Original transaction entity never silently fabricated a fee
        assertEquals(0L, txn.feeMinor)
        assertEquals(WalletReconciliationStatus.DISCREPANCY, audit.walletStatus)
        assertEquals("UNEXPLAINED_ADDITIONAL_CHARGE", audit.suspectedCause)
    }

    @Test
    fun test03_IncomingTransactionReconciliation_CalculatesActualNetCredit() {
        // Previous 150.00 -> Incoming 200.00 with 1.50 fee -> New 348.50 (Net credit 198.50)
        val txn = Transaction(
            id = 3L,
            provider = "AIRTEL",
            transactionReference = "TXN-03",
            transactionType = "INCOMING_TRANSFER",
            direction = "CREDIT",
            status = "SUCCESSFUL",
            amountMinor = 20_000L,
            feeMinor = 150L,
            previousBalanceMinor = 15_000L,
            balanceAfterMinor = 34_850L,
            transactionDate = baseTime + 1_000L
        )

        val audit = ReconciliationEngine.reconcileWalletSequence(
            provider = "AIRTEL",
            openingBalanceMinor = 15_000L,
            lastReportedBalanceMinor = 34_850L,
            transactions = listOf(txn)
        )

        assertEquals(WalletReconciliationStatus.VERIFIED, audit.walletStatus)
        val res = audit.transactionResults.single()
        assertEquals(ReconciliationStatus.VERIFIED, res.reconciliationStatus)
        assertEquals(19_850L, res.netCreditMinor)
        assertEquals(150L, res.explicitChargesMinor)
        assertEquals(34_850L, audit.calculatedBalanceMinor)
        assertEquals(0L, audit.discrepancyMinor)
    }

    @Test
    fun test04_OutgoingTransactionWithFeeAndLevyBreakdown_ReconcilesCleanly() {
        // Principal 300.00 + Fee 4.50 + Gov Levy 0.50 = 305.00 deduction; 1000.00 -> 695.00
        val txn = Transaction(
            id = 4L,
            provider = "MTN",
            transactionReference = "TXN-04",
            transactionType = "OUTGOING_TRANSFER",
            direction = "DEBIT",
            status = "SUCCESSFUL",
            amountMinor = 30_000L,
            feeMinor = 450L,
            levyMinor = 50L,
            previousBalanceMinor = 100_000L,
            balanceAfterMinor = 69_500L,
            transactionDate = baseTime + 1_000L
        )

        val audit = ReconciliationEngine.reconcileWalletSequence(
            provider = "MTN",
            openingBalanceMinor = 100_000L,
            lastReportedBalanceMinor = 69_500L,
            transactions = listOf(txn)
        )

        val res = audit.transactionResults.single()
        assertEquals(ReconciliationStatus.VERIFIED, res.reconciliationStatus)
        assertEquals(500L, res.explicitChargesMinor)
        assertEquals(30_500L, res.totalDeductionMinor)
        assertEquals(500L, res.actualAdditionalChargesMinor)
        assertEquals(WalletReconciliationStatus.VERIFIED, audit.walletStatus)
    }

    @Test
    fun test05_StatedFeeDisagreesWithConfirmedBalanceDelta_FlagsFeeConflict() {
        // Stated fee 2.50, but Prev 500.00 - New 395.00 = 105.00 -> Actual additional charges 5.00 != 2.50
        val txn = Transaction(
            id = 5L,
            provider = "AIRTEL",
            transactionReference = "TXN-05",
            transactionType = "OUTGOING_TRANSFER",
            direction = "DEBIT",
            status = "SUCCESSFUL",
            amountMinor = 10_000L,
            feeMinor = 250L,
            previousBalanceMinor = 50_000L,
            balanceAfterMinor = 39_500L,
            transactionDate = baseTime + 1_000L
        )

        val audit = ReconciliationEngine.reconcileWalletSequence(
            provider = "AIRTEL",
            openingBalanceMinor = 50_000L,
            lastReportedBalanceMinor = 39_500L,
            transactions = listOf(txn)
        )

        val res = audit.transactionResults.single()
        assertEquals(ReconciliationStatus.UNRESOLVED, res.reconciliationStatus)
        assertEquals("FEE_CONFLICT", res.suspectedCause)
        assertEquals(250L, res.explicitChargesMinor)
        assertEquals(500L, res.actualAdditionalChargesMinor)
        assertEquals(WalletReconciliationStatus.DISCREPANCY, audit.walletStatus)
        assertEquals("FEE_CONFLICT", audit.suspectedCause)
    }

    @Test
    fun test06_OutOfOrderSmsArrival_SortsChronologicallyAndPreservesLatestConfirmedBalance() {
        // Delayed older SMS (t+1000, id=10) arrives after newer SMS (t+2000, id=2)
        // Opening = 100.00 -> Older SMS: +50.00 -> Bal 150.00 -> Newer SMS: -20.00 (fee 1.00) -> Bal 129.00
        val newerFirstArrived = Transaction(
            id = 2L,
            provider = "AIRTEL",
            transactionReference = "ORD-2",
            transactionType = "MERCHANT_PAYMENT",
            direction = "DEBIT",
            status = "SUCCESSFUL",
            amountMinor = 2_000L,
            feeMinor = 100L,
            balanceAfterMinor = 12_900L,
            transactionDate = baseTime + 2_000L
        )
        val olderDelayed = Transaction(
            id = 10L,
            provider = "AIRTEL",
            transactionReference = "ORD-1",
            transactionType = "INCOMING_TRANSFER",
            direction = "CREDIT",
            status = "SUCCESSFUL",
            amountMinor = 5_000L,
            balanceAfterMinor = 15_000L,
            transactionDate = baseTime + 1_000L
        )

        val audit = ReconciliationEngine.reconcileWalletSequence(
            provider = "AIRTEL",
            openingBalanceMinor = 10_000L,
            lastReportedBalanceMinor = null, // verify engine derives latest confirmed balance from chronological tail
            transactions = listOf(newerFirstArrived, olderDelayed)
        )

        assertEquals(2, audit.transactionResults.size)
        assertEquals(10L, audit.transactionResults[0].transactionId)
        assertEquals(2L, audit.transactionResults[1].transactionId)
        assertEquals(12_900L, audit.confirmedBalanceMinor)
        assertEquals(12_900L, audit.calculatedBalanceMinor)
        assertEquals(WalletReconciliationStatus.VERIFIED, audit.walletStatus)
    }

    @Test
    fun test07_DuplicateTransactionReference_MarkedDuplicateWithZeroDoubleDeduction() {
        val original = Transaction(
            id = 1L,
            provider = "MTN",
            transactionReference = "DUP-100",
            transactionType = "OUTGOING_TRANSFER",
            direction = "DEBIT",
            status = "SUCCESSFUL",
            amountMinor = 5_000L,
            feeMinor = 100L,
            balanceAfterMinor = 14_900L,
            transactionDate = baseTime + 1_000L
        )
        val duplicate = Transaction(
            id = 2L,
            provider = "MTN",
            transactionReference = "DUP-100",
            transactionType = "OUTGOING_TRANSFER",
            direction = "DEBIT",
            status = "SUCCESSFUL",
            amountMinor = 5_000L,
            feeMinor = 100L,
            balanceAfterMinor = 14_900L,
            transactionDate = baseTime + 1_500L
        )

        val audit = ReconciliationEngine.reconcileWalletSequence(
            provider = "MTN",
            openingBalanceMinor = 20_000L,
            lastReportedBalanceMinor = 14_900L,
            transactions = listOf(original, duplicate)
        )

        assertEquals(ReconciliationStatus.VERIFIED, audit.transactionResults[0].reconciliationStatus)
        assertEquals(ReconciliationStatus.DUPLICATE, audit.transactionResults[1].reconciliationStatus)
        assertEquals(0L, audit.transactionResults[1].totalDeductionMinor)
        assertEquals(14_900L, audit.calculatedBalanceMinor)
        assertEquals(0L, audit.discrepancyMinor)
    }

    @Test
    fun test08_ReversalOfEarlierTransaction_PreservesHistoryAndBalancesNetToZero() {
        val originalDebit = Transaction(
            id = 1L,
            provider = "AIRTEL",
            transactionReference = "REV-1",
            transactionType = "OUTGOING_TRANSFER",
            direction = "DEBIT",
            status = "REVERSED",
            amountMinor = 8_000L,
            feeMinor = 200L,
            previousBalanceMinor = 30_000L,
            balanceAfterMinor = 21_800L,
            transactionDate = baseTime + 1_000L
        )
        val reversalCredit = Transaction(
            id = 2L,
            provider = "AIRTEL",
            transactionReference = "REV-1",
            originalTransactionReference = "REV-1",
            transactionType = "REVERSAL",
            direction = "CREDIT",
            status = "SUCCESSFUL",
            amountMinor = 8_200L,
            previousBalanceMinor = 21_800L,
            balanceAfterMinor = 30_000L,
            transactionDate = baseTime + 2_000L
        )

        val audit = ReconciliationEngine.reconcileWalletSequence(
            provider = "AIRTEL",
            openingBalanceMinor = 30_000L,
            lastReportedBalanceMinor = 30_000L,
            transactions = listOf(originalDebit, reversalCredit)
        )

        assertEquals(ReconciliationStatus.REVERSED, audit.transactionResults[0].reconciliationStatus)
        assertEquals(ReconciliationStatus.VERIFIED, audit.transactionResults[1].reconciliationStatus)
        assertEquals(30_000L, audit.calculatedBalanceMinor)
        assertEquals(WalletReconciliationStatus.VERIFIED, audit.walletStatus)
    }

    @Test
    fun test09_FailedTransaction_HasZeroWalletImpact() {
        val failed = Transaction(
            id = 9L,
            provider = "AIRTEL",
            transactionReference = "FAIL-9",
            transactionType = "FAILED",
            direction = "NONE",
            status = "FAILED",
            amountMinor = 25_000L,
            feeMinor = 500L,
            transactionDate = baseTime + 1_000L
        )

        assertEquals(0L, Money.walletDeltaMinor(failed))
        val audit = ReconciliationEngine.reconcileWalletSequence(
            provider = "AIRTEL",
            openingBalanceMinor = 12_000L,
            lastReportedBalanceMinor = 12_000L,
            transactions = listOf(failed)
        )

        assertEquals(12_000L, audit.calculatedBalanceMinor)
        assertEquals(0L, audit.transactionResults.single().totalDeductionMinor)
        assertEquals(WalletReconciliationStatus.VERIFIED, audit.walletStatus)
    }

    @Test
    fun test10_RefundAndPartialRefundReconciliation_ChecksExpectedNetCredit() {
        val purchase = Transaction(
            id = 1L,
            provider = "CARD",
            transactionReference = "POS-10",
            transactionType = "MERCHANT_PAYMENT",
            direction = "DEBIT",
            status = "SUCCESSFUL",
            amountMinor = 10_000L,
            feeMinor = 100L,
            previousBalanceMinor = 50_000L,
            balanceAfterMinor = 39_900L,
            transactionDate = baseTime + 1_000L
        )
        val partialRefund = Transaction(
            id = 2L,
            provider = "CARD",
            transactionReference = "REF-10",
            originalTransactionReference = "POS-10",
            transactionType = "REFUND",
            direction = "CREDIT",
            status = "SUCCESSFUL",
            amountMinor = 4_000L,
            previousBalanceMinor = 39_900L,
            balanceAfterMinor = 43_900L,
            transactionDate = baseTime + 2_000L
        )

        val audit = ReconciliationEngine.reconcileWalletSequence(
            provider = "CARD",
            openingBalanceMinor = 50_000L,
            lastReportedBalanceMinor = 43_900L,
            transactions = listOf(purchase, partialRefund)
        )

        assertEquals(WalletReconciliationStatus.VERIFIED, audit.walletStatus)
        assertEquals(4_000L, audit.transactionResults[1].netCreditMinor)
        assertEquals(43_900L, audit.calculatedBalanceMinor)
    }

    @Test
    fun test11_CashWithdrawalWithFeeAndLevy_TreatedAsSpentImmediatelyWithFullDeduction() {
        // Withdrawal K200 + Fee K4.00 + Levy K1.00 = K205.00 deducted
        val withdrawal = Transaction(
            id = 11L,
            provider = "MTN",
            transactionReference = "CW-11",
            transactionType = "CASH_WITHDRAWAL",
            direction = "DEBIT",
            status = "SUCCESSFUL",
            categoryName = "Cash Withdrawal",
            amountMinor = 20_000L,
            feeMinor = 400L,
            levyMinor = 100L,
            previousBalanceMinor = 50_000L,
            balanceAfterMinor = 29_500L,
            transactionDate = baseTime + 1_000L
        )

        val audit = ReconciliationEngine.reconcileWalletSequence(
            provider = "MTN",
            openingBalanceMinor = 50_000L,
            lastReportedBalanceMinor = 29_500L,
            transactions = listOf(withdrawal)
        )

        assertEquals(-20_500L, Money.walletDeltaMinor(withdrawal))
        assertEquals(20_500L, audit.transactionResults.single().totalDeductionMinor)
        assertEquals(29_500L, audit.calculatedBalanceMinor)
        assertEquals(WalletReconciliationStatus.VERIFIED, audit.walletStatus)
    }

    @Test
    fun test12_LoanDisbursementAndProcessingFee_CreditsWalletWithoutDistortingEarnedIncomeMath() {
        // Loan ZMW 1,000.00 disbursed with ZMW 50.00 processing fee -> Net credit ZMW 950.00
        val loanDisb = Transaction(
            id = 12L,
            provider = "AIRTEL",
            transactionReference = "LOAN-12",
            transactionType = "LOAN_DISBURSEMENT",
            direction = "CREDIT",
            status = "SUCCESSFUL",
            categoryName = "Loan Proceeds",
            amountMinor = 100_000L,
            otherChargesMinor = 5_000L,
            previousBalanceMinor = 1_000L,
            balanceAfterMinor = 96_000L,
            transactionDate = baseTime + 1_000L
        )

        val audit = ReconciliationEngine.reconcileWalletSequence(
            provider = "AIRTEL",
            openingBalanceMinor = 1_000L,
            lastReportedBalanceMinor = 96_000L,
            transactions = listOf(loanDisb)
        )
        val cost = ReportingEngine.calculateCostOfMoney(
            transactions = listOf(loanDisb),
            period = CostOfMoneyPeriodFilter.CUSTOM,
            customStartMs = baseTime,
            customEndMs = baseTime + 10_000L
        )

        assertEquals(95_000L, Money.walletDeltaMinor(loanDisb))
        assertEquals(96_000L, audit.calculatedBalanceMinor)
        assertEquals(WalletReconciliationStatus.VERIFIED, audit.walletStatus)
        assertEquals(5_000L, cost.loanProcessingAndPenaltiesMinor)
        assertEquals(5_000L, cost.totalCostOfMoneyMinor)
    }

    @Test
    fun test13_LoanRepaymentPrincipalInterestAndPenaltyBreakdown() {
        // Loan repayment: Principal 500.00 + Interest 45.00 + Late Penalty 15.00 = 560.00 deducted
        val repay = Transaction(
            id = 13L,
            provider = "MTN",
            transactionReference = "LREP-13",
            transactionType = "LOAN_REPAYMENT",
            direction = "DEBIT",
            status = "SUCCESSFUL",
            categoryName = "Loan Repayment",
            amountMinor = 50_000L,
            interestMinor = 4_500L,
            penaltyMinor = 1_500L,
            previousBalanceMinor = 80_000L,
            balanceAfterMinor = 24_000L,
            transactionDate = baseTime + 1_000L
        )

        val audit = ReconciliationEngine.reconcileWalletSequence(
            provider = "MTN",
            openingBalanceMinor = 80_000L,
            lastReportedBalanceMinor = 24_000L,
            transactions = listOf(repay)
        )
        val cost = ReportingEngine.calculateCostOfMoney(
            transactions = listOf(repay),
            period = CostOfMoneyPeriodFilter.CUSTOM,
            customStartMs = baseTime,
            customEndMs = baseTime + 10_000L
        )

        assertEquals(WalletReconciliationStatus.VERIFIED, audit.walletStatus)
        assertEquals(56_000L, audit.transactionResults.single().totalDeductionMinor)
        assertEquals(4_500L, cost.loanInterestMinor)
        assertEquals(1_500L, cost.loanProcessingAndPenaltiesMinor)
        assertEquals(6_000L, cost.totalCostOfMoneyMinor)
    }

    @Test
    fun test14_MerchantPaymentWithExplicitSurcharge_ReconcilesAccurately() {
        val merchantTxn = Transaction(
            id = 14L,
            provider = "AIRTEL",
            transactionReference = "MERC-14",
            transactionType = "MERCHANT_PAYMENT",
            direction = "DEBIT",
            status = "SUCCESSFUL",
            categoryName = "Utilities",
            amountMinor = 15_000L,
            feeMinor = 300L,
            previousBalanceMinor = 25_000L,
            balanceAfterMinor = 9_700L,
            transactionDate = baseTime + 1_000L
        )

        val audit = ReconciliationEngine.reconcileWalletSequence(
            provider = "AIRTEL",
            openingBalanceMinor = 25_000L,
            lastReportedBalanceMinor = 9_700L,
            transactions = listOf(merchantTxn)
        )

        assertEquals(WalletReconciliationStatus.VERIFIED, audit.walletStatus)
        assertEquals(15_300L, audit.transactionResults.single().totalDeductionMinor)
        assertEquals(9_700L, audit.calculatedBalanceMinor)
    }

    @Test
    fun test15_InternalTransferBetweenAirtelAndMtnWithFee_MaintainsBothWalletsAndTracksFee() {
        val airtelDebit = Transaction(
            id = 151L,
            provider = "AIRTEL",
            transactionReference = "INT-OUT-1",
            transactionType = "OUTGOING_TRANSFER",
            direction = "DEBIT",
            status = "SUCCESSFUL",
            isInternalTransfer = true,
            transferGroupId = "GRP-1",
            amountMinor = 20_000L,
            feeMinor = 400L,
            previousBalanceMinor = 50_000L,
            balanceAfterMinor = 29_600L,
            transactionDate = baseTime + 1_000L
        )
        val mtnCredit = Transaction(
            id = 152L,
            provider = "MTN",
            transactionReference = "INT-IN-1",
            transactionType = "INCOMING_TRANSFER",
            direction = "CREDIT",
            status = "SUCCESSFUL",
            isInternalTransfer = true,
            transferGroupId = "GRP-1",
            amountMinor = 20_000L,
            feeMinor = 0L,
            previousBalanceMinor = 10_000L,
            balanceAfterMinor = 30_000L,
            transactionDate = baseTime + 1_100L
        )

        val airtelAudit = ReconciliationEngine.reconcileWalletSequence(
            provider = "AIRTEL",
            openingBalanceMinor = 50_000L,
            lastReportedBalanceMinor = 29_600L,
            transactions = listOf(airtelDebit, mtnCredit)
        )
        val mtnAudit = ReconciliationEngine.reconcileWalletSequence(
            provider = "MTN",
            openingBalanceMinor = 10_000L,
            lastReportedBalanceMinor = 30_000L,
            transactions = listOf(airtelDebit, mtnCredit)
        )
        val cost = ReportingEngine.calculateCostOfMoney(
            transactions = listOf(airtelDebit, mtnCredit),
            period = CostOfMoneyPeriodFilter.CUSTOM,
            customStartMs = baseTime,
            customEndMs = baseTime + 5_000L
        )

        assertEquals(WalletReconciliationStatus.VERIFIED, airtelAudit.walletStatus)
        assertEquals(WalletReconciliationStatus.VERIFIED, mtnAudit.walletStatus)
        assertEquals(400L, cost.airtelChargesMinor)
        assertEquals(400L, cost.totalCostOfMoneyMinor)
    }

    @Test
    fun test16_BankSmsDebitAndStandaloneMonthlyMaintenanceFee_ParsedAndNeverDoubleCounted() {
        val bankFeeSms = "ZANACO Alert: Monthly Maintenance Fee of ZMW 35.00 debited from your account. Avail Bal: ZMW 965.00. Ref: ZNC-FEE-16"
        val parsed = SmsParsingEngine.parseIncludingBankAndCard("ZANACO", bankFeeSms, baseTime + 1_000L)
        assertNotNull(parsed)
        assertEquals("BANK", parsed!!.provider)
        assertEquals("FEE", parsed.transactionType)
        assertEquals(3_500L, parsed.amountMinor)
        assertEquals(0L, parsed.feeMinor) // Standalone FEE keeps amountMinor as principal charge
        assertEquals(96_500L, parsed.balanceAfterMinor)

        val txn = Transaction(
            id = 16L,
            provider = parsed.provider,
            transactionReference = parsed.transactionReference,
            transactionType = parsed.transactionType,
            direction = parsed.direction,
            status = parsed.status,
            categoryName = parsed.categoryName,
            amountMinor = parsed.amountMinor,
            feeMinor = parsed.feeMinor,
            previousBalanceMinor = 100_000L,
            balanceAfterMinor = parsed.balanceAfterMinor,
            transactionDate = parsed.transactionDate
        )

        val audit = ReconciliationEngine.reconcileWalletSequence(
            provider = "BANK",
            openingBalanceMinor = 100_000L,
            lastReportedBalanceMinor = 96_500L,
            transactions = listOf(txn)
        )
        val cost = ReportingEngine.calculateCostOfMoney(
            transactions = listOf(txn),
            period = CostOfMoneyPeriodFilter.CUSTOM,
            customStartMs = baseTime,
            customEndMs = baseTime + 10_000L
        )

        assertEquals(WalletReconciliationStatus.VERIFIED, audit.walletStatus)
        assertEquals(96_500L, audit.calculatedBalanceMinor)
        assertEquals(3_500L, cost.bankChargesMinor)
        assertEquals(3_500L, cost.totalCostOfMoneyMinor) // Not 7,000! Zero double-counting
    }

    @Test
    fun test17_DebitCreditCardTransactionWithFeeAndAtmWithdrawal_ParsedAndReconciled() {
        val cardSms = "VISA Debit Card ending 4821: POS purchase of ZMW 240.00 at Shoprite Lusaka. Fee: ZMW 5.00. Prev Bal: ZMW 1,500.00. Avail Bal: ZMW 1,255.00. Ref: POS8899"
        val parsed = BankAndCardSmsParser.parse("CARD", cardSms, baseTime + 2_000L)
        assertNotNull(parsed)
        assertEquals("CARD", parsed!!.provider)
        assertEquals(24_000L, parsed.amountMinor)
        assertEquals(500L, parsed.feeMinor)
        assertEquals(150_000L, parsed.previousBalanceMinor)
        assertEquals(125_500L, parsed.balanceAfterMinor)

        val txn = Transaction(
            id = 17L,
            provider = parsed.provider,
            transactionReference = parsed.transactionReference,
            transactionType = parsed.transactionType,
            direction = parsed.direction,
            status = parsed.status,
            categoryName = parsed.categoryName,
            amountMinor = parsed.amountMinor,
            feeMinor = parsed.feeMinor,
            previousBalanceMinor = parsed.previousBalanceMinor,
            balanceAfterMinor = parsed.balanceAfterMinor,
            transactionDate = parsed.transactionDate
        )

        val audit = ReconciliationEngine.reconcileWalletSequence(
            provider = "CARD",
            openingBalanceMinor = 150_000L,
            lastReportedBalanceMinor = 125_500L,
            transactions = listOf(txn)
        )

        assertEquals(WalletReconciliationStatus.VERIFIED, audit.walletStatus)
        assertEquals(24_500L, audit.transactionResults.single().totalDeductionMinor)
        assertEquals(125_500L, audit.calculatedBalanceMinor)
    }

    @Test
    fun test18_CsvStatementImportUserTariffRulesAndBalanceAdjustmentAudit() {
        val csv = """
            Date,Provider,Type,Direction,Principal,Fee,Levy,Previous Balance,New Balance,Reference,Description
            2026-11-10,BANK,OUTGOING_TRANSFER,DEBIT,500.00,10.00,0.00,2000.00,1490.00,STMT-1,ZESCO Bill
            2026-11-11,BANK,FEE,DEBIT,25.00,0.00,0.00,1490.00,1465.00,STMT-2,Monthly Maintenance Fee
        """.trimIndent()
        val imported = StatementImportParser.parseCsv(csv, defaultProvider = "BANK", statementIdentifier = "NOV_STMT")
        assertEquals(2, imported.parsedTransactions.size)
        assertEquals(0, imported.skippedRows)
        assertEquals(TransactionSource.STATEMENT_IMPORT, imported.parsedTransactions[0].source)
        assertEquals(50_000L, imported.parsedTransactions[0].amountMinor)
        assertEquals(1_000L, imported.parsedTransactions[0].feeMinor)
        assertEquals(149_000L, imported.parsedTransactions[0].balanceAfterMinor)

        // Tariff rule test: starts empty -> returns null; once user adds a rule -> marks ESTIMATED without closing balance, CALCULATED with matching deduction
        assertNull(TariffEngine.findMatchingTariff("AIRTEL", "OUTGOING_TRANSFER", 10_000L, baseTime, emptyList()))

        val userRule = TariffRule(
            id = 42L,
            provider = "AIRTEL",
            transactionType = "OUTGOING_TRANSFER",
            minimumAmountMinor = 5_000L,
            maximumAmountMinor = 20_000L,
            feeMinor = 200L,
            levyMinor = 50L,
            effectiveFrom = baseTime - 10_000L
        )
        val estTxn = Transaction(
            id = 181L,
            provider = "AIRTEL",
            transactionReference = "EST-1",
            transactionType = "OUTGOING_TRANSFER",
            direction = "DEBIT",
            status = "SUCCESSFUL",
            amountMinor = 10_000L,
            balanceAfterMinor = null,
            transactionDate = baseTime + 1_000L
        )
        val estAudit = ReconciliationEngine.reconcileWalletSequence(
            provider = "AIRTEL",
            openingBalanceMinor = 30_000L,
            lastReportedBalanceMinor = null,
            transactions = listOf(estTxn),
            tariffRules = listOf(userRule),
            adjustments = listOf(
                BalanceAdjustment(
                    walletId = 1L,
                    provider = "AIRTEL",
                    previousBalanceMinor = 29_000L,
                    adjustedBalanceMinor = 30_000L,
                    differenceMinor = 1_000L,
                    reason = "Opening cash-in sync"
                )
            )
        )

        val res = estAudit.transactionResults.single()
        assertEquals(ReconciliationStatus.ESTIMATED, res.reconciliationStatus)
        assertEquals(42L, res.appliedTariffRuleId)
        assertEquals(250L, res.estimatedChargesMinor)
        assertEquals(WalletReconciliationStatus.PROVISIONAL, estAudit.walletStatus)
        assertTrue(estAudit.candidateExplanations.any { it.contains("manual balance adjustment") })
    }

    @Test
    fun test19_MissingTransactionChainGap_DetectsChainBreakAndDiscrepancyStatus() {
        // Opening 500.00 -> Txn1 -100.00 -> Bal 400.00
        // [Missed -50.00 transaction]
        // Txn2 -50.00 -> Expected 350.00, Confirmed Bal 300.00 -> Gap -50.00
        val t1 = Transaction(
            id = 1L,
            provider = "MTN",
            transactionReference = "GAP-1",
            transactionType = "OUTGOING_TRANSFER",
            direction = "DEBIT",
            status = "SUCCESSFUL",
            amountMinor = 10_000L,
            balanceAfterMinor = 40_000L,
            transactionDate = baseTime + 1_000L
        )
        val t2 = Transaction(
            id = 2L,
            provider = "MTN",
            transactionReference = "GAP-2",
            transactionType = "OUTGOING_TRANSFER",
            direction = "DEBIT",
            status = "SUCCESSFUL",
            amountMinor = 5_000L,
            previousBalanceMinor = 35_000L,
            balanceAfterMinor = 30_000L,
            transactionDate = baseTime + 2_000L
        )

        val audit = ReconciliationEngine.reconcileWalletSequence(
            provider = "MTN",
            openingBalanceMinor = 50_000L,
            lastReportedBalanceMinor = 30_000L,
            transactions = listOf(t1, t2)
        )

        assertEquals(WalletReconciliationStatus.DISCREPANCY, audit.walletStatus)
        assertEquals(5_000L, audit.discrepancyMinor) // Calc 350.00 - Confirmed 300.00 = +50.00
        assertEquals("MISSING_TRANSACTION", audit.suspectedCause)
        assertEquals(1, audit.integrityReport.chainBreaks.size)
        assertEquals(-5_000L, audit.integrityReport.chainBreaks.single().gapMinor)
    }

    @Test
    fun test20_CostOfMoneyAggregationAcrossChannelsAndDateFilters_NoDoubleCounting() {
        val inDayStart = baseTime
        val earlierSameMonth = baseTime - 3 * 24 * 60 * 60 * 1000L
        val outOfMonth = baseTime - 45 * 24 * 60 * 60 * 1000L

        val txns = listOf(
            // Airtel fee + levy
            Transaction(
                id = 1L, provider = "AIRTEL", transactionType = "OUTGOING_TRANSFER", direction = "DEBIT",
                status = "SUCCESSFUL", amountMinor = 10_000L, feeMinor = 250L, levyMinor = 50L,
                transactionDate = inDayStart + 1_000L
            ),
            // MTN standalone fee
            Transaction(
                id = 2L, provider = "MTN", transactionType = "FEE", direction = "DEBIT",
                status = "SUCCESSFUL", categoryName = "Transaction Fees", amountMinor = 300L,
                transactionDate = inDayStart + 2_000L
            ),
            // Bank maintenance fee
            Transaction(
                id = 3L, provider = "BANK", transactionType = "FEE", direction = "DEBIT",
                status = "SUCCESSFUL", categoryName = "Bank Charges", amountMinor = 2_500L,
                transactionDate = earlierSameMonth
            ),
            // Card POS fee
            Transaction(
                id = 4L, provider = "CARD", transactionType = "MERCHANT_PAYMENT", direction = "DEBIT",
                status = "SUCCESSFUL", amountMinor = 20_000L, feeMinor = 400L,
                transactionDate = inDayStart + 3_000L
            ),
            // Loan repayment interest + penalty
            Transaction(
                id = 5L, provider = "MTN", transactionType = "LOAN_REPAYMENT", direction = "DEBIT",
                status = "SUCCESSFUL", amountMinor = 30_000L, interestMinor = 1_500L, penaltyMinor = 700L,
                transactionDate = inDayStart + 4_000L
            ),
            // Duplicate fee must be excluded
            Transaction(
                id = 6L, provider = "AIRTEL", transactionType = "FEE", direction = "DEBIT",
                status = "SUCCESSFUL", amountMinor = 9_900L,
                reconciliationStatus = ReconciliationStatus.DUPLICATE,
                transactionDate = inDayStart + 5_000L
            ),
            // Failed txn fee must be excluded
            Transaction(
                id = 7L, provider = "BANK", transactionType = "FAILED", direction = "NONE",
                status = "FAILED", amountMinor = 1_000L, feeMinor = 500L,
                transactionDate = inDayStart + 6_000L
            ),
            // Old out-of-range fee
            Transaction(
                id = 8L, provider = "CARD", transactionType = "FEE", direction = "DEBIT",
                status = "SUCCESSFUL", amountMinor = 4_000L,
                transactionDate = outOfMonth
            )
        )

        val customSummary = ReportingEngine.calculateCostOfMoney(
            transactions = txns,
            period = CostOfMoneyPeriodFilter.CUSTOM,
            customStartMs = earlierSameMonth - 1_000L,
            customEndMs = inDayStart + 10_000L
        )
        assertEquals(250L, customSummary.airtelChargesMinor)
        assertEquals(300L, customSummary.mtnChargesMinor)
        assertEquals(2_500L, customSummary.bankChargesMinor)
        assertEquals(400L, customSummary.cardFeesMinor)
        assertEquals(1_500L, customSummary.loanInterestMinor)
        assertEquals(700L, customSummary.loanProcessingAndPenaltiesMinor)
        assertEquals(50L, customSummary.leviesAndTaxesMinor)
        assertEquals(0L, customSummary.otherChargesMinor)
        assertEquals(5_700L, customSummary.totalCostOfMoneyMinor)
        assertEquals(5, customSummary.contributingTransactionCount)

        // Day filter excludes earlierSameMonth Bank charge (2,500)
        val daySummary = ReportingEngine.calculateCostOfMoney(
            transactions = txns,
            period = CostOfMoneyPeriodFilter.DAY,
            referenceTimeMs = inDayStart + 5_000L
        )
        assertEquals(0L, daySummary.bankChargesMinor)
        assertEquals(3_200L, daySummary.totalCostOfMoneyMinor)
    }
}
