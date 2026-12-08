package com.example.data.accounting

import com.example.data.model.Money
import com.example.data.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM verification of exact minor-unit monetary math, canonical wallet delta formulas,
 * and SMS-chain continuity diagnostics.
 */
class BalanceMathIntegrityTest {

    @Test
    fun testMoneyExactBigDecimalConversion_NoIEEE754Drift() {
        // Classic IEEE-754 drift traps
        assertEquals(1830L, Money.fromZmw(18.30))
        assertEquals(1999L, Money.fromZmw(19.99))
        assertEquals(1L, Money.fromZmw(0.01))
        assertEquals(18326L, Money.fromZmw(183.26))
        assertEquals(14326L, Money.fromZmw(143.26))
        assertEquals(125075L, Money.parseToMinor("ZMW 1,250.75."))
        assertEquals(899L, Money.parseToMinor("K 8.99;"))
        assertEquals(0L, Money.fromZmw(Double.NaN))
        assertEquals(0L, Money.fromZmw(Double.POSITIVE_INFINITY))
    }

    @Test
    fun testCanonicalWalletDeltaFormula_MatchesAllTransactionStates() {
        // Credit minus fee
        assertEquals(9800L, Money.walletDeltaMinor("SUCCESSFUL", "CREDIT", 10000L, 200L))
        // Debit minus (amount + fee)
        assertEquals(-10200L, Money.walletDeltaMinor("SUCCESSFUL", "DEBIT", 10000L, 200L))
        // Reversed original txn still impacts wallet historically until reversal txn offsets it
        assertEquals(-5000L, Money.walletDeltaMinor("REVERSED", "DEBIT", 5000L, 0L))
        // Pending / Failed / Rejected / NONE have zero movement
        assertEquals(0L, Money.walletDeltaMinor("FAILED", "DEBIT", 5000L, 100L))
        assertEquals(0L, Money.walletDeltaMinor("REVIEW_NEEDED", "DEBIT", 5000L, 0L))
        assertEquals(0L, Money.walletDeltaMinor("REJECTED", "CREDIT", 5000L, 0L))
        assertEquals(0L, Money.walletDeltaMinor("SUCCESSFUL", "NONE", 5000L, 0L))
    }

    @Test
    fun testWalletIntegrity_SequentialSmsChainWithMixedEventsAndNullAnchors() {
        val base = 1_764_000_000_000L
        // Opening = 100.00 ZMW (10000)
        // 1) Deposit +200.00 -> Bal 300.00 (30000)
        // 2) Send -50.00 with Fee 2.00 -> Bal 248.00 (24800)
        // 3) Withdraw -40.00 (SMS lacked balanceAfter -> null anchor) -> expected running 208.00
        // 4) Reversal credit +50.00 -> Bal 258.00 (25800)
        // 5) Failed txn 999.00 -> ignored
        val txns = listOf(
            Transaction(
                id = 1L, provider = "airtel", transactionType = "CASH_DEPOSIT",
                direction = "CREDIT", status = "SUCCESSFUL", categoryName = "Cash Deposit",
                amountMinor = 20000L, feeMinor = 0L, balanceAfterMinor = 30000L,
                transactionDate = base + 1000L, transactionReference = "TXN1"
            ),
            Transaction(
                id = 2L, provider = "AIRTEL", transactionType = "OUTGOING_TRANSFER",
                direction = "DEBIT", status = "SUCCESSFUL", categoryName = "Money Sent",
                amountMinor = 5000L, feeMinor = 200L, balanceAfterMinor = 24800L,
                transactionDate = base + 2000L, transactionReference = "TXN2"
            ),
            Transaction(
                id = 3L, provider = "AIRTEL", transactionType = "CASH_WITHDRAWAL",
                direction = "DEBIT", status = "SUCCESSFUL", categoryName = "Cash Withdrawal",
                amountMinor = 4000L, feeMinor = 0L, balanceAfterMinor = null,
                transactionDate = base + 3000L, transactionReference = "TXN3"
            ),
            Transaction(
                id = 4L, provider = "AIRTEL", transactionType = "REVERSAL",
                direction = "CREDIT", status = "SUCCESSFUL", categoryName = "Reversal",
                amountMinor = 5000L, feeMinor = 0L, balanceAfterMinor = 25800L,
                transactionDate = base + 4000L, transactionReference = "TXN4"
            ),
            Transaction(
                id = 5L, provider = "AIRTEL", transactionType = "FAILED",
                direction = "NONE", status = "FAILED", categoryName = "Failed Transaction",
                amountMinor = 99900L, feeMinor = 0L, balanceAfterMinor = null,
                transactionDate = base + 5000L, transactionReference = "TXN5"
            )
        )

        val report = ReconciliationEngine.analyzeWalletIntegrity(
            provider = "AIRTEL",
            openingBalanceMinor = 10000L,
            lastReportedBalanceMinor = 25800L,
            transactions = txns
        )

        assertEquals(25000L, report.totalCreditsMinor)
        assertEquals(9000L, report.totalDebitsMinor)
        assertEquals(200L, report.totalFeesMinor)
        assertEquals(15800L, report.netMovementMinor)
        assertEquals(25800L, report.calculatedBalanceMinor)
        assertEquals(0L, report.discrepancyMinor)
        assertTrue(report.isMatched)
        assertFalse(report.hasChainGaps)
        assertEquals(3, report.anchoredTransactionCount)
        assertEquals(4, report.postedTransactionCount)
        assertEquals(10000L, report.impliedOpeningFromLatestSmsMinor)
        assertEquals(10000L, report.impliedOpeningFromFirstAnchorMinor)
    }

    @Test
    fun testWalletIntegrity_MissingOpeningBalancePinpointsExactImpliedStartingBalance() {
        val base = 1_764_000_000_000L
        // Actual starting balance was 590 (K5.90), user has 0 opening balance
        // Txn1: -500 -> Bal 90; Txn2: +1000 -> Bal 1090
        val txns = listOf(
            Transaction(
                id = 1L, provider = "AIRTEL", transactionType = "MERCHANT_PAYMENT",
                direction = "DEBIT", status = "SUCCESSFUL", categoryName = "Utilities",
                amountMinor = 500L, feeMinor = 0L, balanceAfterMinor = 90L,
                transactionDate = base + 1000L, transactionReference = "A1"
            ),
            Transaction(
                id = 2L, provider = "AIRTEL", transactionType = "INCOMING_TRANSFER",
                direction = "CREDIT", status = "SUCCESSFUL", categoryName = "Received",
                amountMinor = 1000L, feeMinor = 0L, balanceAfterMinor = 1090L,
                transactionDate = base + 2000L, transactionReference = "A2"
            )
        )

        val report = ReconciliationEngine.analyzeWalletIntegrity(
            provider = "AIRTEL",
            openingBalanceMinor = 0L,
            lastReportedBalanceMinor = 1090L,
            transactions = txns
        )

        assertFalse(report.isMatched)
        assertFalse("Clean chain despite wrong opening balance", report.hasChainGaps)
        assertEquals(-590L, report.discrepancyMinor) // calc 500 - rep 1090
        assertEquals(590L, report.impliedOpeningFromLatestSmsMinor)
        assertEquals(590L, report.impliedOpeningFromFirstAnchorMinor)
    }

    @Test
    fun testWalletIntegrity_DetectsMidHistoryMissedSmsGap() {
        val base = 1_764_000_000_000L
        // Opening 10000
        // Txn1: -2000 -> Bal 8000 (clean)
        // [Missed -1500 SMS!]
        // Txn2: -1000 -> Expected 7000, actual Bal 5500 -> Gap = -1500
        val txns = listOf(
            Transaction(
                id = 1L, provider = "MTN", transactionType = "OUTGOING_TRANSFER",
                direction = "DEBIT", status = "SUCCESSFUL", categoryName = "Money Sent",
                amountMinor = 2000L, feeMinor = 0L, balanceAfterMinor = 8000L,
                transactionDate = base + 1000L, transactionReference = "M1"
            ),
            Transaction(
                id = 2L, provider = "MTN", transactionType = "OUTGOING_TRANSFER",
                direction = "DEBIT", status = "SUCCESSFUL", categoryName = "Money Sent",
                amountMinor = 1000L, feeMinor = 0L, balanceAfterMinor = 5500L,
                transactionDate = base + 2000L, transactionReference = "M2"
            )
        )

        val report = ReconciliationEngine.analyzeWalletIntegrity(
            provider = "MTN",
            openingBalanceMinor = 10000L,
            lastReportedBalanceMinor = 5500L,
            transactions = txns
        )

        assertFalse(report.isMatched)
        assertTrue(report.hasChainGaps)
        assertEquals(1, report.chainBreaks.size)
        val brk = report.chainBreaks.first()
        assertEquals("M1", brk.previousReference)
        assertEquals("M2", brk.currentReference)
        assertEquals(7000L, brk.expectedBalanceMinor)
        assertEquals(5500L, brk.actualBalanceMinor)
        assertEquals(-1500L, brk.gapMinor)
        assertNull(report.takeIf { it.isMatched })
    }

    @Test
    fun testImpliedOpeningBalance_ResolvesNegativeInitialFlowWithoutGaps() {
        val base = 1793520000000L
        val txns = listOf(
            Transaction(
                id = 1L, provider = "MTN", transactionType = "CASH_WITHDRAWAL",
                direction = "DEBIT", status = "SUCCESSFUL", categoryName = "Cash Withdrawal",
                amountMinor = 40000L, feeMinor = 0L, balanceAfterMinor = 12612L,
                transactionDate = base + 1000L, transactionReference = "M10"
            ),
            Transaction(
                id = 2L, provider = "MTN", transactionType = "INCOMING_TRANSFER",
                direction = "CREDIT", status = "SUCCESSFUL", categoryName = "Received Money",
                amountMinor = 4132L, feeMinor = 0L, balanceAfterMinor = 16744L,
                transactionDate = base + 2000L, transactionReference = "M11"
            )
        )

        val report = ReconciliationEngine.analyzeWalletIntegrity(
            provider = "MTN",
            openingBalanceMinor = 0L,
            lastReportedBalanceMinor = 16744L,
            transactions = txns
        )

        assertFalse(report.hasChainGaps)
        assertEquals(-35868L, report.calculatedBalanceMinor)
        assertEquals(-52612L, report.discrepancyMinor)
        assertEquals(52612L, report.impliedOpeningFromLatestSmsMinor)
    }
}
