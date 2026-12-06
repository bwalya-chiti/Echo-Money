package com.example.ui.components

import com.example.data.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class MonthlySpendingSummaryTest {

    private fun monthDate(year: Int, monthZeroBased: Int, day: Int = 15): Long {
        return Calendar.getInstance().apply {
            set(year, monthZeroBased, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `buildMonthlySummaryPoints aggregates spending income wallets and transaction counts per month`() {
        val refTime = monthDate(2026, Calendar.DECEMBER, 6)

        val txns = listOf(
            // Oct 2026: Airtel P2P out (100.00 + 2.50 fee) + MTN Income (500.00)
            Transaction(
                id = 1,
                provider = "AIRTEL",
                transactionType = "OUTGOING_TRANSFER",
                direction = "DEBIT",
                status = "SUCCESSFUL",
                amount = 100.0,
                fee = 2.50,
                transactionDate = monthDate(2026, Calendar.OCTOBER, 10)
            ),
            Transaction(
                id = 2,
                provider = "MTN",
                transactionType = "INCOMING_TRANSFER",
                direction = "CREDIT",
                status = "SUCCESSFUL",
                amount = 500.0,
                fee = 0.0,
                transactionDate = monthDate(2026, Calendar.OCTOBER, 12)
            ),
            // Dec 2026: MTN cash withdrawal (250.00) + Airtel merchant (75.00) + BALANCE_UPDATE (ignored) + FAILED (ignored)
            Transaction(
                id = 3,
                provider = "MTN",
                transactionType = "CASH_WITHDRAWAL",
                direction = "DEBIT",
                status = "SUCCESSFUL",
                amount = 250.0,
                fee = 5.0,
                transactionDate = monthDate(2026, Calendar.DECEMBER, 2)
            ),
            Transaction(
                id = 4,
                provider = "AIRTEL",
                transactionType = "MERCHANT_PAYMENT",
                direction = "DEBIT",
                status = "SUCCESSFUL",
                amount = 75.0,
                fee = 0.0,
                transactionDate = monthDate(2026, Calendar.DECEMBER, 5)
            ),
            Transaction(
                id = 5,
                provider = "AIRTEL",
                transactionType = "BALANCE_UPDATE",
                direction = "NONE",
                status = "SUCCESSFUL",
                amount = 0.0,
                transactionDate = monthDate(2026, Calendar.DECEMBER, 5)
            ),
            Transaction(
                id = 6,
                provider = "MTN",
                transactionType = "OUTGOING_TRANSFER",
                direction = "DEBIT",
                status = "FAILED",
                amount = 999.0,
                transactionDate = monthDate(2026, Calendar.DECEMBER, 5)
            )
        )

        val points = buildMonthlySummaryPoints(txns, monthCount = 6, referenceTimeMillis = refTime)
        assertEquals(6, points.size)

        // Index 0 = July 2026, Index 3 = October 2026, Index 5 = December 2026
        val oct = points[3]
        assertEquals("Oct", oct.shortLabel)
        assertEquals(100.0, oct.spendingAmount, 0.001)
        assertEquals(100.0, oct.airtelSpendingAmount, 0.001)
        assertEquals(0.0, oct.mtnSpendingAmount, 0.001)
        assertEquals(500.0, oct.incomeAmount, 0.001)
        assertEquals(2.50, oct.feesAmount, 0.001)
        assertEquals(2, oct.transactionCount)
        assertEquals(1, oct.spendingTransactionCount)

        val dec = points[5]
        assertEquals("Dec", dec.shortLabel)
        assertEquals(325.0, dec.spendingAmount, 0.001)
        assertEquals(75.0, dec.airtelSpendingAmount, 0.001)
        assertEquals(250.0, dec.mtnSpendingAmount, 0.001)
        assertEquals(5.0, dec.feesAmount, 0.001)
        assertEquals(2, dec.transactionCount) // BALANCE_UPDATE and FAILED excluded
        assertEquals(2, dec.spendingTransactionCount)
    }

    @Test
    fun `buildMonthlySummaryPoints excludes internal transfers from spending and nets reversals`() {
        val refTime = monthDate(2026, Calendar.DECEMBER, 6)

        val txns = listOf(
            Transaction(
                id = 1,
                provider = "AIRTEL",
                transactionType = "OUTGOING_TRANSFER",
                direction = "DEBIT",
                status = "SUCCESSFUL",
                amount = 400.0,
                isInternalTransfer = true,
                transactionDate = monthDate(2026, Calendar.DECEMBER, 1)
            ),
            Transaction(
                id = 2,
                provider = "MTN",
                transactionType = "MERCHANT_PAYMENT",
                direction = "DEBIT",
                status = "SUCCESSFUL",
                amount = 150.0,
                transactionDate = monthDate(2026, Calendar.DECEMBER, 2)
            ),
            Transaction(
                id = 3,
                provider = "MTN",
                transactionType = "REFUND",
                direction = "CREDIT",
                status = "SUCCESSFUL",
                amount = 50.0,
                transactionDate = monthDate(2026, Calendar.DECEMBER, 3)
            )
        )

        val points = buildMonthlySummaryPoints(txns, monthCount = 12, referenceTimeMillis = refTime)
        assertEquals(12, points.size)

        val dec = points.last()
        assertEquals(100.0, dec.spendingAmount, 0.001)
        assertEquals(100.0, dec.mtnSpendingAmount, 0.001)
        assertEquals(3, dec.transactionCount)
        assertTrue(dec.startTimestamp < dec.endTimestamp)
    }
}
