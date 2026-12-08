package com.example.parser

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.repository.IngestionResult
import com.example.data.repository.TransactionRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LedgerReconciliationTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: TransactionRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        runBlocking<Unit> {
            AppDatabase.populateInitialData(db)
        }
        repository = TransactionRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testAirtelCompanionSms_DeduplicatesAndMerges() = runBlocking {
        // SMS 1: Till Settlement
        val sms1 = "Payment of ZMW 145.00 Till Number MNOWALLET NFS SETTLEMENT ACCOUNT. Airtel Money bal is ZMW 0.90. TID : MP261101.1131.K33436."
        val res1 = repository.processIncomingSms("AirtelMoney", sms1)
        assertTrue(res1 is IngestionResult.Success)

        // SMS 2: Sent Money with SAME TID MP261101.1131.K33436
        val sms2 = "You have sent Money to Bwalya Blessings on 0766313205.Amount K145. Txn. ID : MP261101.1131.K33436.Your available balance is K0.90"
        val res2 = repository.processIncomingSms("AirtelMoney", sms2)
        assertTrue("Companion SMS with same TID should be merged, not duplicated", res2 is IngestionResult.Merged)

        // Verify only ONE transaction is stored in the ledger
        val txns = repository.getTransactions().filter { it.provider == "AIRTEL" }
        assertEquals(1, txns.size)
        val txn = txns.first()
        assertEquals(145.0, txn.amount, 0.001)
        assertEquals("MP261101.1131.K33436", txn.transactionReference)
        // Recipient should be merged with the detailed person name
        assertTrue(txn.recipient?.contains("Bwalya Blessings") == true)
        assertEquals("MNOWALLET NFS SETTLEMENT ACCOUNT", txn.merchantOrAgent)
    }

    @Test
    fun testMtnCompanionSms_DeduplicatesAndMerges() = runBlocking {
        // SMS 1: Detailed with sender name and note TID
        val sms1 = "Yello.You have received ZMW 145.00 from Airtel NFS - Blessings Bwalya (XXXXXX3205) on your mobile money account at 2026-11-01T11:31:56.375. Message from sender: MP261101.1131.K33436. Financial Transaction ID: 10978746895."
        val res1 = repository.processIncomingSms("MTNMoMo", sms1)
        assertTrue(res1 is IngestionResult.Success)

        // SMS 2: Generic receipt for the SAME Financial Transaction ID 10978746895
        val sms2 = "Yello.You have received ZMW 145.00 from AIRTEL NFS on your mobile money account at 2026-11-01 11:31:56. Message from sender: . Financial Transaction ID: 10978746895. Dial *115# to view balance. Thank you for using Momo from MTN."
        val res2 = repository.processIncomingSms("MTNMoMo", sms2)
        assertTrue("Generic MTN confirmation for same TID must be merged", res2 is IngestionResult.Merged)

        val txns = repository.getTransactions().filter { it.provider == "MTN" }
        assertEquals(1, txns.size)
        val txn = txns.first()
        assertEquals(145.0, txn.amount, 0.001)
        assertEquals("10978746895", txn.transactionReference)
        assertEquals("MP261101.1131.K33436", txn.description)
    }

    @Test
    fun testCrossNetworkNfs_MatchedAsInternalTransfer() = runBlocking {
        // Airtel leg: debit K145 with TID MP261101.1131.K33436
        val airtelSms = "Payment of ZMW 145.00 Till Number MNOWALLET NFS SETTLEMENT ACCOUNT. Airtel Money bal is ZMW 0.90. TID : MP261101.1131.K33436."
        repository.processIncomingSms("AirtelMoney", airtelSms)

        // MTN leg: received K145 with sender note MP261101.1131.K33436
        val mtnSms = "Yello.You have received ZMW 145.00 from Airtel NFS - Blessings Bwalya (XXXXXX3205) on your mobile money account at 2026-11-01T11:31:56.375. Message from sender: MP261101.1131.K33436. Financial Transaction ID: 10978746895."
        val res = repository.processIncomingSms("MTNMoMo", mtnSms)
        assertTrue(res is IngestionResult.Success && res.isInternalTransfer)

        val allTxns = repository.getTransactions()
        assertEquals(2, allTxns.size)
        assertTrue("Airtel leg should be marked internal transfer", allTxns.all { it.isInternalTransfer })
        assertNotNull(allTxns.first().transferGroupId)
        assertEquals(allTxns.first().transferGroupId, allTxns.last().transferGroupId)
    }

    @Test
    fun testCashWithdrawal_ExtractsCorrectAmountAndType() = runBlocking {
        val sms = "You have withdrawn 40.00 ZMW from your mobile money account at on 2026-11-01 11:50:00. Your new balance:143.26 ZMW. Financial Transaction Id: 10978934053."
        val res = repository.processIncomingSms("MTNMoMo", sms)
        assertTrue(res is IngestionResult.Success)

        val txns = repository.getTransactions()
        assertEquals(1, txns.size)
        val txn = txns.first()
        assertEquals(40.0, txn.amount, 0.001)
        assertEquals("CASH_WITHDRAWAL", txn.transactionType)
        assertEquals("DEBIT", txn.direction)
        assertEquals(143.26, txn.balanceAfter ?: 0.0, 0.001)
        assertEquals("10978934053", txn.transactionReference)
        assertFalse("Withdrawal is not an internal transfer", txn.isInternalTransfer)
    }

    @Test
    fun testFailedTransaction_DoesNotDebitBalance() = runBlocking {
        val sms = "Dear Customer, TXN Failed with TID: XX261101.1128.S83424, Balance not available to complete the transaction.. Please try again later.Thank you."
        val res = repository.processIncomingSms("AirtelMoney", sms)
        assertTrue(res is IngestionResult.Success)

        val txns = repository.getTransactions()
        assertEquals(1, txns.size)
        val txn = txns.first()
        assertEquals("FAILED", txn.status)
        assertEquals("NONE", txn.direction)
        assertEquals(0.0, txn.amount, 0.001)
    }

    @Test
    fun testBalanceOnly_UpdatesReportedBalanceWithoutLedgerEntry() = runBlocking {
        val sms = "Dear Customer, your Airtel Money balance is ZMW 0.90. Thank you."
        val res = repository.processIncomingSms("AirtelMoney", sms)
        assertTrue(res is IngestionResult.BalanceUpdated)

        val txns = repository.getTransactions()
        assertEquals("Balance only message must not create transaction row", 0, txns.size)

        val accounts = repository.getAccounts()
        val airtel = accounts.find { it.provider == "AIRTEL" }
        assertEquals(0.90, airtel?.lastReportedBalance ?: 0.0, 0.001)
    }

    @Test
    fun testMergedCompanionSms_ReconcileCurrentBalanceHasZeroMismatch() = runBlocking {
        // SMS 1 + Companion SMS 2 share the same TID (triggers journal_entry re-posting)
        val sms1 = "Payment of ZMW 145.00 Till Number MNOWALLET NFS SETTLEMENT ACCOUNT. Airtel Money bal is ZMW 0.90. TID : MP261101.1131.K33436."
        val sms2 = "You have sent Money to Bwalya Blessings on 0766313205.Amount K145. Txn. ID : MP261101.1131.K33436.Your available balance is K0.90"
        repository.processIncomingSms("AirtelMoney", sms1)
        repository.processIncomingSms("AirtelMoney", sms2)

        // Net ledger movement MUST be -145.00 ZMW (-14500 minor), never doubled to -290.00
        val netMovement = com.example.data.accounting.ReconciliationEngine.calculateNetLedgerMovementMinor(db, "AIRTEL")
        assertEquals(-14500L, netMovement)

        // User enters current balance = ZMW 200.90 -> opening should become 200.90 - (-145.00) = 345.90
        repository.reconcileAccount("AIRTEL", 200.90)
        val airtel = repository.getAccounts().find { it.provider == "AIRTEL" }
        assertEquals(34590L, airtel?.openingBalanceMinor)
        assertEquals(20090L, airtel?.lastReportedBalanceMinor)
        assertEquals(20090L, com.example.data.accounting.ReconciliationEngine.calculateRunningBalance(db, "AIRTEL"))
        assertTrue(db.reconciliationDiscrepancyDao().getUnresolvedDiscrepanciesForProvider("AIRTEL").isEmpty())
    }

    @Test
    fun testUpdateOpeningBalance_AutoResolvesMatchingDiscrepancy() = runBlocking {
        val sms = "PAID ZMW 5.00 to SOCHESCARE AIRTEL Charge ZMW 0.00, TID MP261101.0843.A95608. Bal ZMW 0.90 Date: 01-November-2026"
        repository.processIncomingSms("AirtelMoney", sms)
        assertTrue(db.reconciliationDiscrepancyDao().getUnresolvedDiscrepanciesForProvider("AIRTEL").isNotEmpty())

        // Opening was 5.90 -> 5.90 - 5.00 = 0.90 (matches reported SMS balance 0.90)
        repository.updateOpeningBalance("AIRTEL", 5.90)
        assertTrue(db.reconciliationDiscrepancyDao().getUnresolvedDiscrepanciesForProvider("AIRTEL").isEmpty())
    }

    @Test
    fun testSpendingBuckets_DaysWeeksMonthsAggregation() {
        val now = 1_764_892_800_000L // Dec 05 2025 00:00:00 UTC reference
        val dayMs = 24L * 60 * 60 * 1000L
        val txns = listOf(
            com.example.data.model.Transaction(
                provider = "AIRTEL",
                transactionType = "MERCHANT_PAYMENT",
                direction = "DEBIT",
                status = "SUCCESSFUL",
                categoryName = "Utility Bills",
                amount = 100.0,
                transactionDate = now - dayMs
            ),
            com.example.data.model.Transaction(
                provider = "MTN",
                transactionType = "CASH_WITHDRAWAL",
                direction = "DEBIT",
                status = "SUCCESSFUL",
                categoryName = "Cash Withdrawal",
                amount = 50.0,
                transactionDate = now - (10 * dayMs)
            ),
            com.example.data.model.Transaction(
                provider = "AIRTEL",
                transactionType = "OUTGOING_TRANSFER",
                direction = "DEBIT",
                status = "SUCCESSFUL",
                isInternalTransfer = true,
                categoryName = "Internal Account Transfer",
                amount = 300.0,
                transactionDate = now - dayMs
            )
        )

        val spending = com.example.ui.components.filterMobileMoneySpending(txns, "ALL")
        assertEquals(2, spending.size)

        val dayBuckets = com.example.ui.components.buildSpendingBuckets(spending, com.example.ui.components.SpendingGranularity.DAYS, now)
        assertEquals(14, dayBuckets.size)
        assertEquals(150.0, dayBuckets.sumOf { it.totalAmount }, 0.001)

        val weekBuckets = com.example.ui.components.buildSpendingBuckets(spending, com.example.ui.components.SpendingGranularity.WEEKS, now)
        assertEquals(10, weekBuckets.size)
        assertEquals(150.0, weekBuckets.sumOf { it.totalAmount }, 0.001)

        val monthBuckets = com.example.ui.components.buildSpendingBuckets(spending, com.example.ui.components.SpendingGranularity.MONTHS, now)
        assertEquals(12, monthBuckets.size)
        assertEquals(150.0, monthBuckets.sumOf { it.totalAmount }, 0.001)
    }

    @Test
    fun testPostTransactionBalanceExtraction_UpdatesAccountReportedBalance() = runBlocking {
        val mtnSms = "Yello. You have received ZMW 100.00 from Jane Phiri. Your new balance is 243.26. Financial Transaction ID: 10980011224."
        val res1 = repository.processIncomingSms("MTNMoMo", mtnSms, 1_764_800_000_000L)
        assertTrue(res1 is IngestionResult.Success)
        val txn1 = (res1 as IngestionResult.Success).transaction
        assertEquals(24326L, txn1.balanceAfterMinor)

        val airtelSms = "You have sent ZMW 30.00 to Banda. Avail Bal: K 120.50. TID: MP261103.1600.K12345"
        val res2 = repository.processIncomingSms("AirtelMoney", airtelSms, 1_764_800_060_000L)
        assertTrue(res2 is IngestionResult.Success)
        val txn2 = (res2 as IngestionResult.Success).transaction
        assertEquals(12050L, txn2.balanceAfterMinor)

        val accounts = repository.getAccounts()
        assertEquals(24326L, accounts.find { it.provider == "MTN" }?.lastReportedBalanceMinor)
        assertEquals(12050L, accounts.find { it.provider == "AIRTEL" }?.lastReportedBalanceMinor)
    }

    @Test
    fun testReversalSharingReference_IsNotSwallowedByLevel2Merge() = runBlocking {
        repository.updateOpeningBalanceMinor("MTN", 10000L)
        val debitSms = "Yello. You have transferred ZMW 40.00 to Banda (0966111222). Fee: ZMW 1.00. Your new balance: 59.00 ZMW. Financial Transaction ID: 10988887777."
        val res1 = repository.processIncomingSms("MTNMoMo", debitSms)
        assertTrue(res1 is IngestionResult.Success)

        // Suppose reversal cites the same transaction reference (or shares ref) with opposite direction CREDIT
        val reversalSms = "Yello. Reversal of ZMW 40.00 for transaction 10988887777 has been completed. Your new balance: 99.00 ZMW. Financial Transaction ID: 10988887777."
        val res2 = repository.processIncomingSms("MTNMoMo", reversalSms)
        assertTrue("Opposite-direction reversal must not be swallowed as duplicate", res2 is IngestionResult.Success)

        assertEquals(2, repository.getTransactions().size)
        assertEquals(9900L, com.example.data.accounting.ReconciliationEngine.calculateRunningBalance(db, "MTN"))
        assertTrue(db.reconciliationDiscrepancyDao().getUnresolvedDiscrepanciesForProvider("MTN").isEmpty())
    }
}

