package com.example.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsParserUnitTest {

    // 1. Airtel Failed Transaction
    @Test
    fun testAirtel_FailedTransaction() {
        val sms = "Dear Customer, TXN Failed with TID: XX261101.1128.S83424, Balance not available to complete the transaction.. Please try again later.Thank you."
        val parsed = SmsParsingEngine.parse("AirtelMoney", sms)
        assertNotNull(parsed)
        assertEquals("AIRTEL", parsed?.provider)
        assertEquals("FAILED", parsed?.transactionType)
        assertEquals("FAILED", parsed?.status)
        assertEquals("NONE", parsed?.direction)
        assertEquals(0.0, parsed?.amount ?: -1.0, 0.001)
        assertEquals("XX261101.1128.S83424", parsed?.transactionReference)
        assertTrue(parsed?.description?.contains("Balance not available") == true)
    }

    // 2. Airtel NaSova Loan Credit
    @Test
    fun testAirtel_NaSovaLoanCredit() {
        val sms = "Dear customer you have been credited with a NaSova loan of 148.00 ZMW from FIKILIZA. New balance 148.72 ZMW. Txn. Id: LN261101.1131.D86835"
        val parsed = SmsParsingEngine.parse("AirtelMoney", sms)
        assertNotNull(parsed)
        assertEquals("AIRTEL", parsed?.provider)
        assertEquals("LOAN_DISBURSEMENT", parsed?.transactionType)
        assertEquals("CREDIT", parsed?.direction)
        assertEquals("SUCCESSFUL", parsed?.status)
        assertEquals(148.0, parsed?.amount ?: 0.0, 0.001)
        assertEquals(148.72, parsed?.balanceAfter ?: 0.0, 0.001)
        assertEquals("LN261101.1131.D86835", parsed?.transactionReference)
        assertEquals("Loan Proceeds", parsed?.categoryName)
        assertTrue(parsed?.sender?.contains("FIKILIZA") == true)
    }

    // 3. Airtel Till NFS Settlement Payment
    @Test
    fun testAirtel_NfsSettlementTill() {
        val sms = "Payment of ZMW 145.00 Till Number MNOWALLET NFS SETTLEMENT ACCOUNT. Airtel Money bal is ZMW 0.90. TID : MP261101.1131.K33436."
        val parsed = SmsParsingEngine.parse("AirtelMoney", sms)
        assertNotNull(parsed)
        assertEquals("AIRTEL", parsed?.provider)
        assertEquals("OUTGOING_TRANSFER", parsed?.transactionType)
        assertEquals("DEBIT", parsed?.direction)
        assertEquals(145.0, parsed?.amount ?: 0.0, 0.001)
        assertEquals("MNOWALLET NFS SETTLEMENT ACCOUNT", parsed?.recipient)
        assertEquals(0.90, parsed?.balanceAfter ?: 0.0, 0.001)
        assertEquals("MP261101.1131.K33436", parsed?.transactionReference)
        assertTrue(parsed?.isPotentialInternalTransfer == true)
    }

    // 4. Airtel Sent Money with TID
    @Test
    fun testAirtel_SentMoneyWithTid() {
        val sms = "You have sent Money to Bwalya Blessings on 0766313205.Amount K145. Txn. ID : MP261101.1131.K33436.Your available balance is K0.90"
        val parsed = SmsParsingEngine.parse("AirtelMoney", sms)
        assertNotNull(parsed)
        assertEquals("AIRTEL", parsed?.provider)
        assertEquals("OUTGOING_TRANSFER", parsed?.transactionType)
        assertEquals("DEBIT", parsed?.direction)
        assertEquals(145.0, parsed?.amount ?: 0.0, 0.001)
        assertEquals(0.90, parsed?.balanceAfter ?: 0.0, 0.001)
        assertEquals("MP261101.1131.K33436", parsed?.transactionReference)
        assertTrue(parsed?.recipient?.contains("Bwalya Blessings") == true)
    }

    // 5. Airtel Merchant Payment
    @Test
    fun testAirtel_MerchantPayment() {
        val sms = "PAID ZMW 10.00 to GLOBAL PAY COLLECTIONS Charge ZMW 0.00, TID AT77281. Bal ZMW 8.22 Date: 27-October-2026"
        val parsed = SmsParsingEngine.parse("AirtelMoney", sms)
        assertNotNull(parsed)
        assertEquals("AIRTEL", parsed?.provider)
        assertEquals("MERCHANT_PAYMENT", parsed?.transactionType)
        assertEquals("DEBIT", parsed?.direction)
        assertEquals(10.0, parsed?.amount ?: 0.0, 0.001)
        assertEquals("GLOBAL PAY COLLECTIONS", parsed?.recipient)
        assertEquals(0.0, parsed?.fee ?: -1.0, 0.001)
        assertEquals(8.22, parsed?.balanceAfter ?: 0.0, 0.001)
        assertEquals("AT77281", parsed?.transactionReference)
    }

    // 6. Airtel Cash Withdrawal
    @Test
    fun testAirtel_CashWithdrawal() {
        val sms = "You have withdrawn ZMW 200.00 from KABWE AGENT 04. Bal is ZMW 21.04. TID: AT119284."
        val parsed = SmsParsingEngine.parse("AirtelMoney", sms)
        assertNotNull(parsed)
        assertEquals("AIRTEL", parsed?.provider)
        assertEquals("CASH_WITHDRAWAL", parsed?.transactionType)
        assertEquals("DEBIT", parsed?.direction)
        assertEquals(200.0, parsed?.amount ?: 0.0, 0.001)
        assertEquals("Agent: KABWE AGENT 04", parsed?.recipient)
        assertEquals(21.04, parsed?.balanceAfter ?: 0.0, 0.001)
        assertEquals("AT119284", parsed?.transactionReference)
    }

    // 7. Airtel Reversal
    @Test
    fun testAirtel_Reversal() {
        val sms = "Reversal of transaction MP261101.0843.A95608 has been completed. ZMW 5.00 has been credited back to your Airtel Money account. New balance: ZMW 5.90. Txn ID: RV261101.1200.R12345"
        val parsed = SmsParsingEngine.parse("AirtelMoney", sms)
        assertNotNull(parsed)
        assertEquals("AIRTEL", parsed?.provider)
        assertEquals("REVERSAL", parsed?.transactionType)
        assertEquals("CREDIT", parsed?.direction)
        assertEquals(5.0, parsed?.amount ?: 0.0, 0.001)
        assertEquals(5.90, parsed?.balanceAfter ?: 0.0, 0.001)
        assertEquals("MP261101.0843.A95608", parsed?.originalTransactionReference)
        assertEquals("RV261101.1200.R12345", parsed?.transactionReference)
    }

    // 8. Airtel Balance Notification Only
    @Test
    fun testAirtel_BalanceOnly() {
        val sms = "Dear Customer, your Airtel Money balance is ZMW 0.90. Thank you."
        val parsed = SmsParsingEngine.parse("AirtelMoney", sms)
        assertNotNull(parsed)
        assertEquals("AIRTEL", parsed?.provider)
        assertEquals("BALANCE_UPDATE", parsed?.transactionType)
        assertEquals("NONE", parsed?.direction)
        assertEquals(0.0, parsed?.amount ?: -1.0, 0.001)
        assertEquals(0.90, parsed?.balanceAfter ?: 0.0, 0.001)
    }

    // 9. MTN Cash Withdrawal
    @Test
    fun testMtn_CashWithdrawal_AtOnSyntax() {
        val sms = "You have withdrawn 40.00 ZMW from your mobile money account at on 2026-11-01 11:50:00. Your new balance:143.26 ZMW. Financial Transaction Id: 10978934053."
        val parsed = SmsParsingEngine.parse("MTNMoMo", sms)
        assertNotNull(parsed)
        assertEquals("MTN", parsed?.provider)
        assertEquals("CASH_WITHDRAWAL", parsed?.transactionType)
        assertEquals("DEBIT", parsed?.direction)
        assertEquals(40.0, parsed?.amount ?: 0.0, 0.001)
        assertEquals(143.26, parsed?.balanceAfter ?: 0.0, 0.001)
        assertEquals("10978934053", parsed?.transactionReference)
        assertEquals("Cash Withdrawal", parsed?.categoryName)
    }

    // 10. MTN Received from Airtel NFS with Sender and Note
    @Test
    fun testMtn_ReceivedFromAirtelNfsWithDetails() {
        val sms = "Yello.You have received ZMW 145.00 from Airtel NFS - Blessings Bwalya (XXXXXX3205) on your mobile money account at 2026-11-01T11:31:56.375. Message from sender: MP261101.1131.K33436. Financial Transaction ID: 10978746895."
        val parsed = SmsParsingEngine.parse("MTNMoMo", sms)
        assertNotNull(parsed)
        assertEquals("MTN", parsed?.provider)
        assertEquals("INCOMING_TRANSFER", parsed?.transactionType)
        assertEquals("CREDIT", parsed?.direction)
        assertEquals(145.0, parsed?.amount ?: 0.0, 0.001)
        assertEquals("Airtel NFS - Blessings Bwalya (XXXXXX3205)", parsed?.sender)
        assertEquals("MP261101.1131.K33436", parsed?.description)
        assertEquals("10978746895", parsed?.transactionReference)
        assertTrue(parsed?.isPotentialInternalTransfer == true)
    }

    // 11. MTN Generic Received Confirmation
    @Test
    fun testMtn_ReceivedGeneric() {
        val sms = "Yello.You have received ZMW 145.00 from AIRTEL NFS on your mobile money account at 2026-11-01 11:31:56. Message from sender: . Financial Transaction ID: 10978746895. Dial *115# to view balance. Thank you for using Momo from MTN."
        val parsed = SmsParsingEngine.parse("MTNMoMo", sms)
        assertNotNull(parsed)
        assertEquals("MTN", parsed?.provider)
        assertEquals("INCOMING_TRANSFER", parsed?.transactionType)
        assertEquals("CREDIT", parsed?.direction)
        assertEquals(145.0, parsed?.amount ?: 0.0, 0.001)
        assertEquals("10978746895", parsed?.transactionReference)
        assertTrue(parsed?.isPotentialInternalTransfer == true)
    }

    // 12. MTN Data Bundle Purchase
    @Test
    fun testMtn_DataBundlePurchase() {
        val sms = "Yello, Payment of ZMW 5.00 to Mobile Money successful at 2026-10-28 18:34:03. Message: You have successfully purchased K5:6GB/5hrs for 0961234567 valid until 2026-10-28 23:34:03. Your new balance: 138.26 ZMW. Financial Transaction ID: MT772910."
        val parsed = SmsParsingEngine.parse("MTNMoMo", sms)
        assertNotNull(parsed)
        assertEquals("MTN", parsed?.provider)
        assertEquals("MERCHANT_PAYMENT", parsed?.transactionType)
        assertEquals("DEBIT", parsed?.direction)
        assertEquals(5.0, parsed?.amount ?: 0.0, 0.001)
        assertEquals(138.26, parsed?.balanceAfter ?: 0.0, 0.001)
        assertEquals("MT772910", parsed?.transactionReference)
    }

    // 13. MTN Reversal
    @Test
    fun testMtn_Reversal() {
        val sms = "Yello, transaction 10978934053 of ZMW 40.00 has been reversed. Your new balance: 183.26 ZMW. Financial Transaction ID: 10979999999"
        val parsed = SmsParsingEngine.parse("MTNMoMo", sms)
        assertNotNull(parsed)
        assertEquals("MTN", parsed?.provider)
        assertEquals("REVERSAL", parsed?.transactionType)
        assertEquals("CREDIT", parsed?.direction)
        assertEquals(40.0, parsed?.amount ?: 0.0, 0.001)
        assertEquals(183.26, parsed?.balanceAfter ?: 0.0, 0.001)
        assertEquals("10978934053", parsed?.originalTransactionReference)
        assertEquals("10979999999", parsed?.transactionReference)
    }

    // 14. MTN Balance Only
    @Test
    fun testMtn_BalanceOnly() {
        val sms = "Yello, your MTN Mobile Money balance is 143.26 ZMW. Thank you."
        val parsed = SmsParsingEngine.parse("MTNMoMo", sms)
        assertNotNull(parsed)
        assertEquals("MTN", parsed?.provider)
        assertEquals("BALANCE_UPDATE", parsed?.transactionType)
        assertEquals("NONE", parsed?.direction)
        assertEquals(143.26, parsed?.balanceAfter ?: 0.0, 0.001)
        assertEquals(0.0, parsed?.amount ?: -1.0, 0.001)
    }

    // 15. MTN Failed Transaction
    @Test
    fun testMtn_FailedTransaction() {
        val sms = "Yello, transaction failed. Your balance is insufficient to complete the transaction of ZMW 50.00. Financial Transaction ID: FL109783."
        val parsed = SmsParsingEngine.parse("MTNMoMo", sms)
        assertNotNull(parsed)
        assertEquals("MTN", parsed?.provider)
        assertEquals("FAILED", parsed?.transactionType)
        assertEquals("FAILED", parsed?.status)
        assertEquals("NONE", parsed?.direction)
        assertEquals("FL109783", parsed?.transactionReference)
    }

    // 16. Airtel Incoming P2P with Phone and Balance (Fixture 10)
    @Test
    fun testAirtel_IncomingP2P() {
        val sms = "You have received ZMW 50.00 from Chileshe Mwape (0977112233) on 2026-11-02 09:15:20. TID: MP261102.0915.A10293. Balance: ZMW 50.90"
        val parsed = SmsParsingEngine.parse("AirtelMoney", sms)
        assertNotNull(parsed)
        assertEquals("AIRTEL", parsed?.provider)
        assertEquals("INCOMING_TRANSFER", parsed?.transactionType)
        assertEquals("CREDIT", parsed?.direction)
        assertEquals(50.0, parsed?.amount ?: 0.0, 0.001)
        assertEquals(50.90, parsed?.balanceAfter ?: 0.0, 0.001)
        assertEquals("MP261102.0915.A10293", parsed?.transactionReference)
    }

    // 17. Airtel Booth Cash Deposit (Fixture 11 - double checks)
    @Test
    fun testAirtel_CashDeposit_DoubleChecks() {
        val sms = "Cash deposit of ZMW 200.00 by Agent LUSAKA CENTRAL BOOTH on 2026-11-02 10:00:00. TID: MP261102.1000.C44910. New balance: ZMW 250.90"
        val parsed = SmsParsingEngine.parse("AirtelMoney", sms)
        assertNotNull(parsed)
        assertEquals("AIRTEL", parsed?.provider)
        assertEquals("CASH_DEPOSIT", parsed?.transactionType)
        assertEquals("CREDIT", parsed?.direction)
        assertEquals(200.0, parsed?.amount ?: 0.0, 0.001)
        assertEquals(250.90, parsed?.balanceAfter ?: 0.0, 0.001)
        assertEquals("MP261102.1000.C44910", parsed?.transactionReference)
    }

    // 18. Airtel ZESCO Utility Token Payment (Fixture 12)
    @Test
    fun testAirtel_ZescoPayment() {
        val sms = "Payment of ZMW 100.00 to ZESCO PREPAID successful. Token: 4920-1192-3381-0029. Fee: ZMW 0.00. Bal: ZMW 150.90. TID: MP261102.1045.Z88102"
        val parsed = SmsParsingEngine.parse("AirtelMoney", sms)
        assertNotNull(parsed)
        assertEquals("AIRTEL", parsed?.provider)
        assertEquals("MERCHANT_PAYMENT", parsed?.transactionType)
        assertEquals("DEBIT", parsed?.direction)
        assertEquals(100.0, parsed?.amount ?: 0.0, 0.001)
        assertEquals(150.90, parsed?.balanceAfter ?: 0.0, 0.001)
        assertEquals("MP261102.1045.Z88102", parsed?.transactionReference)
        assertEquals("Utility Bills", parsed?.categoryName)
    }

    // 19. MTN P2P Transfer with Fee (Fixture 13)
    @Test
    fun testMtn_P2PTransferWithFee() {
        val sms = "Yello. You have transferred ZMW 80.00 to Mulenga Kaunda (0966445566). Fee: ZMW 2.00. Your new balance: 56.26 ZMW. Financial Transaction ID: 10979102834."
        val parsed = SmsParsingEngine.parse("MTNMoMo", sms)
        assertNotNull(parsed)
        assertEquals("MTN", parsed?.provider)
        assertEquals("OUTGOING_TRANSFER", parsed?.transactionType)
        assertEquals("DEBIT", parsed?.direction)
        assertEquals(80.0, parsed?.amount ?: 0.0, 0.001)
        assertEquals(2.0, parsed?.fee ?: 0.0, 0.001)
        assertEquals(56.26, parsed?.balanceAfter ?: 0.0, 0.001)
        assertEquals("10979102834", parsed?.transactionReference)
    }

    // 20. MTN Reversal (Fixture 14)
    @Test
    fun testMtn_ReversalWithPrecedingAmount() {
        val sms = "Yello. Reversal of ZMW 80.00 for transaction 10979102834 has been completed. Your new balance: 136.26 ZMW. Financial Transaction ID: 10979981240."
        val parsed = SmsParsingEngine.parse("MTNMoMo", sms)
        assertNotNull(parsed)
        assertEquals("MTN", parsed?.provider)
        assertEquals("REVERSAL", parsed?.transactionType)
        assertEquals("CREDIT", parsed?.direction)
        assertEquals(80.0, parsed?.amount ?: 0.0, 0.001)
        assertEquals(136.26, parsed?.balanceAfter ?: 0.0, 0.001)
        assertEquals("10979102834", parsed?.originalTransactionReference)
        assertEquals("10979981240", parsed?.transactionReference)
    }

    // 21. Airtel NaSova Loan Repayment (Fixture 18 - double checks)
    @Test
    fun testAirtel_LoanRepayment_DoubleChecks() {
        val sms = "Your NaSova loan repayment of ZMW 148.00 to FIKILIZA has been processed. New balance: ZMW 102.90. TID: LN261102.1400.P33819"
        val parsed = SmsParsingEngine.parse("AirtelMoney", sms)
        assertNotNull(parsed)
        assertEquals("AIRTEL", parsed?.provider)
        assertEquals("LOAN_REPAYMENT", parsed?.transactionType)
        assertEquals("DEBIT", parsed?.direction)
        assertEquals(148.0, parsed?.amount ?: 0.0, 0.001)
        assertEquals(102.90, parsed?.balanceAfter ?: 0.0, 0.001)
        assertEquals("LN261102.1400.P33819", parsed?.transactionReference)
    }

    // =========================================================================
    // NEGATIVE TESTS: Messages with figures that must NOT be picked up
    // =========================================================================

    // 22. MTN Promotional Offer with prices & figures
    @Test
    fun testRejection_MtnPromotionalDataOfferWithFigures() {
        val sms = "Yello! Dial *117# to get 1GB data for only K10 valid for 24hrs. Don't miss out on high speed streaming!"
        val parsed = SmsParsingEngine.parse("MTN", sms)
        assertNull("Promotional MTN message with figures must be rejected", parsed)
    }

    // 23. Airtel Lottery Campaign with jackpot figures
    @Test
    fun testRejection_AirtelJackpotPromotionWithFigures() {
        val sms = "Dear Customer, Recharge with K20 or more today and stand a chance to win 50,000 ZMW in the weekly draw! Dial *115#."
        val parsed = SmsParsingEngine.parse("Airtel", sms)
        assertNull("Lottery campaign with monetary figures must be rejected", parsed)
    }

    // 24. OTP / Verification Code message mentioning payment figures
    @Test
    fun testRejection_OtpSecurityMessageWithFigures() {
        val sms = "Your OTP is 849201 for authorising your payment of ZMW 145.00 to TechStore. Do not share this PIN with anyone."
        val parsed = SmsParsingEngine.parse("AirtelMoney", sms)
        assertNull("OTP message with transaction figure must be rejected", parsed)
    }

    // 25. Casual peer conversation mentioning figures and kwacha
    @Test
    fun testRejection_CasualPeerChatterWithFigures() {
        val sms = "Hey, call me back when you get 50 kwacha."
        val parsed = SmsParsingEngine.parse("Friend", sms)
        assertNull("Casual peer message with kwacha must be rejected", parsed)
    }

    // 26. Price discussion / shopping text
    @Test
    fun testRejection_ShoppingPriceDiscussion() {
        val sms = "Hey bro, the sneakers cost K450 at Levy Junction. Call me on 0977112233."
        val parsed = SmsParsingEngine.parse("+260977112233", sms)
        assertNull("Shopping chat with K450 figure must be rejected", parsed)
    }

    // 27. Meeting time and room numbers
    @Test
    fun testRejection_MeetingNoticeWithNumbers() {
        val sms = "Meeting scheduled at 14:30 in Boardroom 3. Please bring 15 copies of the proposal."
        val parsed = SmsParsingEngine.parse("Office", sms)
        assertNull("Meeting text with numbers must be rejected", parsed)
    }

    // 28. Airtime loan promotion offer (not confirmed credit)
    @Test
    fun testRejection_AirtimeLoanMarketingOffer() {
        val sms = "You qualify for a loan of K50. Dial *115# to apply now for Siliza airtime."
        val parsed = SmsParsingEngine.parse("AirtelMoney", sms)
        assertNull("Loan marketing offer must be rejected", parsed)
    }

    // 29. Data bundle expiry notice
    @Test
    fun testRejection_DataBundleExpiryNotice() {
        val sms = "Dear Customer, your 2GB data bundle has expired. Dial *117# to buy a new bundle."
        val parsed = SmsParsingEngine.parse("117", sms)
        assertNull("Bundle expiration notice must be rejected", parsed)
    }

    // 17. Fixture 10: Airtel Incoming P2P with Date & Balance
    @Test
    fun testAirtel_IncomingP2P_WithDateAndBalance() {
        val sms = "You have received ZMW 50.00 from Chileshe Mwape (0977112233) on 2026-11-02 09:15:20. TID: MP261102.0915.A10293. Balance: ZMW 50.90"
        val parsed = SmsParsingEngine.parse("AirtelMoney", sms)
        assertNotNull(parsed)
        assertEquals("AIRTEL", parsed?.provider)
        assertEquals("INCOMING_TRANSFER", parsed?.transactionType)
        assertEquals("CREDIT", parsed?.direction)
        assertEquals(5000L, parsed?.amountMinor)
        assertEquals(5090L, parsed?.balanceAfterMinor)
        assertEquals("Chileshe Mwape (0977112233)", parsed?.sender)
        assertEquals("MP261102.0915.A10293", parsed?.transactionReference)
        assertEquals(false, parsed?.requiresReview)
        assertTrue(parsed?.hasExplicitDate == true)
    }

    // 18. Fixture 11: Airtel Cash Deposit
    @Test
    fun testAirtel_CashDeposit() {
        val sms = "Cash deposit of ZMW 200.00 by Agent LUSAKA CENTRAL BOOTH on 2026-11-02 10:00:00. TID: MP261102.1000.C44910. New balance: ZMW 250.90"
        val parsed = SmsParsingEngine.parse("AirtelMoney", sms)
        assertNotNull(parsed)
        assertEquals("AIRTEL", parsed?.provider)
        assertEquals("CASH_DEPOSIT", parsed?.transactionType)
        assertEquals("CREDIT", parsed?.direction)
        assertEquals(20000L, parsed?.amountMinor)
        assertEquals(25090L, parsed?.balanceAfterMinor)
        assertEquals("MP261102.1000.C44910", parsed?.transactionReference)
        assertEquals("LUSAKA CENTRAL BOOTH", parsed?.merchantOrAgent)
    }

    // 19. Fixture 12: Airtel ZESCO Utility Token Payment
    @Test
    fun testAirtel_UtilityPaymentWithToken() {
        val sms = "Payment of ZMW 100.00 to ZESCO PREPAID successful. Token: 4920-1192-3381-0029. Fee: ZMW 0.00. Bal: ZMW 150.90. TID: MP261102.1045.Z88102"
        val parsed = SmsParsingEngine.parse("AirtelMoney", sms)
        assertNotNull(parsed)
        assertEquals("AIRTEL", parsed?.provider)
        assertEquals("MERCHANT_PAYMENT", parsed?.transactionType)
        assertEquals("DEBIT", parsed?.direction)
        assertEquals("Utility Bills", parsed?.categoryName)
        assertEquals(10000L, parsed?.amountMinor)
        assertEquals(0L, parsed?.feeMinor)
        assertEquals(15090L, parsed?.balanceAfterMinor)
        assertEquals("ZESCO PREPAID", parsed?.recipient)
        assertEquals("Token: 4920-1192-3381-0029", parsed?.description)
        assertEquals("MP261102.1045.Z88102", parsed?.transactionReference)
        assertEquals(false, parsed?.requiresReview)
    }

    // 20. Fixture 13: MTN P2P Outgoing Transfer with Fee
    @Test
    fun testMtn_OutgoingTransferWithFee() {
        val sms = "Yello. You have transferred ZMW 80.00 to Mulenga Kaunda (0966445566). Fee: ZMW 2.00. Your new balance: 56.26 ZMW. Financial Transaction ID: 10979102834."
        val parsed = SmsParsingEngine.parse("MTNMoMo", sms)
        assertNotNull(parsed)
        assertEquals("MTN", parsed?.provider)
        assertEquals("OUTGOING_TRANSFER", parsed?.transactionType)
        assertEquals("DEBIT", parsed?.direction)
        assertEquals(8000L, parsed?.amountMinor)
        assertEquals(200L, parsed?.feeMinor)
        assertEquals(5626L, parsed?.balanceAfterMinor)
        assertEquals("Mulenga Kaunda (0966445566)", parsed?.recipient)
        assertEquals("10979102834", parsed?.transactionReference)
        assertEquals(false, parsed?.requiresReview)
    }

    // 21. Fixture 14: MTN Reversal Format B
    @Test
    fun testMtn_ReversalCompletedFormat() {
        val sms = "Yello. Reversal of ZMW 80.00 for transaction 10979102834 has been completed. Your new balance: 136.26 ZMW. Financial Transaction ID: 10979981240."
        val parsed = SmsParsingEngine.parse("MTNMoMo", sms)
        assertNotNull(parsed)
        assertEquals("MTN", parsed?.provider)
        assertEquals("REVERSAL", parsed?.transactionType)
        assertEquals("CREDIT", parsed?.direction)
        assertEquals(8000L, parsed?.amountMinor)
        assertEquals(13626L, parsed?.balanceAfterMinor)
        assertEquals("10979102834", parsed?.originalTransactionReference)
        assertEquals("10979981240", parsed?.transactionReference)
    }

    // 22. Fixture 15: Airtel Reversal Format B
    @Test
    fun testAirtel_ReversalCompletedFormat() {
        val sms = "Reversal of ZMW 100.00 for TID MP261102.1045.Z88102 completed. New balance ZMW 250.90. TID: MP261102.1130.R99102"
        val parsed = SmsParsingEngine.parse("AirtelMoney", sms)
        assertNotNull(parsed)
        assertEquals("AIRTEL", parsed?.provider)
        assertEquals("REVERSAL", parsed?.transactionType)
        assertEquals("CREDIT", parsed?.direction)
        assertEquals(10000L, parsed?.amountMinor)
        assertEquals(25090L, parsed?.balanceAfterMinor)
        assertEquals("MP261102.1045.Z88102", parsed?.originalTransactionReference)
        assertEquals("MP261102.1130.R99102", parsed?.transactionReference)
    }

    // 23. Fixture 16: Airtel Account Balance Enquiry with Timestamp
    @Test
    fun testAirtel_AccountBalanceWithDate() {
        val sms = "Dear Customer, your Airtel Money account balance is ZMW 250.90 as at 02/11/2026 12:00:00. Thank you."
        val parsed = SmsParsingEngine.parse("AirtelMoney", sms)
        assertNotNull(parsed)
        assertEquals("AIRTEL", parsed?.provider)
        assertEquals("BALANCE_UPDATE", parsed?.transactionType)
        assertEquals("NONE", parsed?.direction)
        assertEquals(0L, parsed?.amountMinor)
        assertEquals(25090L, parsed?.balanceAfterMinor)
        assertTrue(parsed?.hasExplicitDate == true)
    }

    // 24. Fixture 17: MTN Available Mobile Money Balance Enquiry
    @Test
    fun testMtn_AvailableBalanceEnquiry() {
        val sms = "Yello! Your available Mobile Money balance is 136.26 ZMW. Financial Transaction Id: 10980011223."
        val parsed = SmsParsingEngine.parse("MTNMoMo", sms)
        assertNotNull(parsed)
        assertEquals("MTN", parsed?.provider)
        assertEquals("BALANCE_UPDATE", parsed?.transactionType)
        assertEquals("NONE", parsed?.direction)
        assertEquals(0L, parsed?.amountMinor)
        assertEquals(13626L, parsed?.balanceAfterMinor)
    }

    // 25. Fixture 18: Airtel NaSova Loan Repayment
    @Test
    fun testAirtel_LoanRepayment() {
        val sms = "Your NaSova loan repayment of ZMW 148.00 to FIKILIZA has been processed. New balance: ZMW 102.90. TID: LN261102.1400.P33819"
        val parsed = SmsParsingEngine.parse("AirtelMoney", sms)
        assertNotNull(parsed)
        assertEquals("AIRTEL", parsed?.provider)
        assertEquals("LOAN_REPAYMENT", parsed?.transactionType)
        assertEquals("DEBIT", parsed?.direction)
        assertEquals(14800L, parsed?.amountMinor)
        assertEquals(10290L, parsed?.balanceAfterMinor)
        assertEquals("LN261102.1400.P33819", parsed?.transactionReference)
    }

    // 26. Non-transactional rejections (numbers + mobile-money mentions that are NOT transactions)
    @Test
    fun testNonTransactionalMessagesWithAmountsAndMoMoKeywords_AreRejected() {
        val cases = listOf(
            "MTNMoMo" to "Yello! Stand a chance to win ZMW 50,000 when you transact using MTN Mobile Money today!",
            "AirtelMoney" to "Dial *115# to buy a K20 data bundle and enjoy 50% bonus with Airtel Money!",
            "AirtelMoney" to "Your OTP is 482190 to confirm payment of ZMW 250.00. Never share your Airtel Money PIN.",
            "MTNMoMo" to "Yello! Please enter your PIN to approve payment of ZMW 120.00 to ZESCO. Pending approval.",
            "AirtelMoney" to "Dear Customer, you qualify for a NaSova loan up to ZMW 1,500 via Airtel Money. Dial *115# to apply.",
            "AirtelMoney" to "Reminder: Your NaSova loan of ZMW 148.00 is due on 10-Nov-2026. Please repay to avoid penalty.",
            "MTN" to "Yello! Your 5GB bundle has expired. Your main account balance is K12.50.",
            "Airtel" to "You have used 90% of your 2GB bundle. Dial *115# to recharge K10 airtime.",
            "ZANACO" to "ZANACO Alert: Debit of ZMW 250.00 at Shoprite. Avail Bal ZMW 1,400.00. Ref: ZNC99123",
            "Friend" to "I paid K150 at the shop just now, check your phone"
        )
        for ((sender, body) in cases) {
            assertNull("Expected null for non-transactional SMS from $sender: $body", SmsParsingEngine.parse(sender, body))
        }
    }

    // 27. Airtel P2P Inline Transfer with Date, Fee, and TID
    @Test
    fun testAirtel_SentDirectWithDateAndFee() {
        val sms = "You have sent ZMW 150.00 to Mutale Banda (0977123456) on 2026-11-03 09:12:00. Fee: ZMW 2.50. Bal: ZMW 47.50. TID: MP261103.0912.A11223."
        val parsed = SmsParsingEngine.parse("AirtelMoney", sms)
        assertNotNull(parsed)
        assertEquals("AIRTEL", parsed?.provider)
        assertEquals("OUTGOING_TRANSFER", parsed?.transactionType)
        assertEquals("DEBIT", parsed?.direction)
        assertEquals(15000L, parsed?.amountMinor)
        assertEquals(250L, parsed?.feeMinor)
        assertEquals(4750L, parsed?.balanceAfterMinor)
        assertEquals("Mutale Banda (0977123456)", parsed?.recipient)
        assertEquals("MP261103.0912.A11223", parsed?.transactionReference)
        assertTrue(parsed?.hasExplicitDate == true)
        assertEquals(false, parsed?.requiresReview)
    }

    // 28. Airtel Airtime & Data Bundle Purchases
    @Test
    fun testAirtel_AirtimeAndBundlePurchases() {
        val airtimeSms = "You have successfully purchased K10.00 Airtel Airtime for 0977123456. Bal: ZMW 90.00. TID: AT261103.1015.B22334"
        val parsedAirtime = SmsParsingEngine.parse("AirtelMoney", airtimeSms)
        assertNotNull(parsedAirtime)
        assertEquals("MERCHANT_PAYMENT", parsedAirtime?.transactionType)
        assertEquals("DEBIT", parsedAirtime?.direction)
        assertEquals("Airtime", parsedAirtime?.categoryName)
        assertEquals(1000L, parsedAirtime?.amountMinor)
        assertEquals(9000L, parsedAirtime?.balanceAfterMinor)
        assertEquals("AT261103.1015.B22334", parsedAirtime?.transactionReference)
        assertEquals(false, parsedAirtime?.requiresReview)

        val bundleSms = "Bundle purchase of ZMW 15.00 (2GB Weekly) successful. Bal: ZMW 65.00. TID: MP261103.1025.D44556"
        val parsedBundle = SmsParsingEngine.parse("AirtelMoney", bundleSms)
        assertNotNull(parsedBundle)
        assertEquals("MERCHANT_PAYMENT", parsedBundle?.transactionType)
        assertEquals("Internet & Data Bundles", parsedBundle?.categoryName)
        assertEquals(1500L, parsedBundle?.amountMinor)
        assertEquals(6500L, parsedBundle?.balanceAfterMinor)
        assertEquals(false, parsedBundle?.requiresReview)
    }

    // 29. Airtel Bank-to-Wallet & Wallet-to-Bank Transfers
    @Test
    fun testAirtel_BankToWalletAndWalletToBank() {
        val b2w = "Bank to Wallet transfer of ZMW 500.00 from ZANACO successful. New balance: ZMW 600.00. TID: BK261103.1100.E55667"
        val parsedIn = SmsParsingEngine.parse("AirtelMoney", b2w)
        assertNotNull(parsedIn)
        assertEquals("INCOMING_TRANSFER", parsedIn?.transactionType)
        assertEquals("CREDIT", parsedIn?.direction)
        assertEquals("Bank to Wallet", parsedIn?.categoryName)
        assertEquals(50000L, parsedIn?.amountMinor)
        assertEquals(60000L, parsedIn?.balanceAfterMinor)
        assertEquals("ZANACO", parsedIn?.sender)

        val w2b = "Wallet to Bank transfer of ZMW 300.00 to ZANACO Acc 1234 successful. Fee: ZMW 5.00. New balance: ZMW 300.00. TID: BK261103.1130.F66778"
        val parsedOut = SmsParsingEngine.parse("AirtelMoney", w2b)
        assertNotNull(parsedOut)
        assertEquals("OUTGOING_TRANSFER", parsedOut?.transactionType)
        assertEquals("DEBIT", parsedOut?.direction)
        assertEquals("Wallet to Bank", parsedOut?.categoryName)
        assertEquals(30000L, parsedOut?.amountMinor)
        assertEquals(500L, parsedOut?.feeMinor)
        assertEquals(30000L, parsedOut?.balanceAfterMinor)
        assertEquals("ZANACO Acc 1234", parsedOut?.recipient)
    }

    // 30. Airtel Cash Out Variant & Received Order Independence + Smart Merchant Categorization
    @Test
    fun testAirtel_CashOutVariant_And_BalanceBeforeTid_And_MerchantCategory() {
        val cashOutSms = "Cash Out of ZMW 200.00 at Agent LUSAKA 01 on 03/11/2026 14:20:00. Fee: ZMW 5.00. New balance: ZMW 100.00. TID: CO261103.1420.H88990"
        val parsedOut = SmsParsingEngine.parse("AirtelMoney", cashOutSms)
        assertNotNull(parsedOut)
        assertEquals("CASH_WITHDRAWAL", parsedOut?.transactionType)
        assertEquals(20000L, parsedOut?.amountMinor)
        assertEquals(500L, parsedOut?.feeMinor)
        assertEquals(10000L, parsedOut?.balanceAfterMinor)
        assertEquals("LUSAKA 01", parsedOut?.merchantOrAgent)
        assertTrue(parsedOut?.hasExplicitDate == true)

        val recSms = "You have received ZMW 50.00 from Chileshe Mwape (0977112233). New balance: ZMW 150.00. TID: MP261103.1200.G77889"
        val parsedRec = SmsParsingEngine.parse("AirtelMoney", recSms)
        assertNotNull(parsedRec)
        assertEquals("INCOMING_TRANSFER", parsedRec?.transactionType)
        assertEquals("Chileshe Mwape (0977112233)", parsedRec?.sender)
        assertEquals(15000L, parsedRec?.balanceAfterMinor)
        assertEquals("MP261103.1200.G77889", parsedRec?.transactionReference)

        val shopSms = "Payment of ZMW 245.50 to SHOPRITE LUSAKA successful. Fee: ZMW 0.00. Bal: ZMW 50.00. TID: MP261103.1500.S99100"
        val parsedShop = SmsParsingEngine.parse("AirtelMoney", shopSms)
        assertNotNull(parsedShop)
        assertEquals("Groceries & Shopping", parsedShop?.categoryName)
        assertEquals(24550L, parsedShop?.amountMinor)
    }

    // 31. MTN Paid ZESCO with Token, Timestamped Transfer, Airtime Purchase, Named Agent Withdrawal & Wallet-to-Bank
    @Test
    fun testMtn_EnhancedFormats() {
        val paidZesco = "Yello. You have paid 120.00 ZMW to ZESCO PREPAID at 2026-11-03 15:00:00. Token: 1234-5678-9012-3456. Fee: 0.00 ZMW. Your new balance: 116.26 ZMW. Financial Transaction Id: 10980345678."
        val parsedZesco = SmsParsingEngine.parse("MTNMoMo", paidZesco)
        assertNotNull(parsedZesco)
        assertEquals("MTN", parsedZesco?.provider)
        assertEquals("MERCHANT_PAYMENT", parsedZesco?.transactionType)
        assertEquals("Utility Bills", parsedZesco?.categoryName)
        assertEquals("ZESCO PREPAID", parsedZesco?.recipient)
        assertEquals("Token: 1234-5678-9012-3456", parsedZesco?.description)
        assertEquals(12000L, parsedZesco?.amountMinor)
        assertEquals(11626L, parsedZesco?.balanceAfterMinor)
        assertTrue(parsedZesco?.hasExplicitDate == true)

        val transferTimed = "Yello. You have transferred 150.00 ZMW to Mwamba Chanda (0966554433) on 2026-11-03 13:45:00. Fee: 3.00 ZMW. Your new balance: 83.26 ZMW. Financial Transaction Id: 10980234567."
        val parsedTransfer = SmsParsingEngine.parse("MTNMoMo", transferTimed)
        assertNotNull(parsedTransfer)
        assertEquals("OUTGOING_TRANSFER", parsedTransfer?.transactionType)
        assertEquals("Mwamba Chanda (0966554433)", parsedTransfer?.recipient)
        assertEquals(15000L, parsedTransfer?.amountMinor)
        assertEquals(300L, parsedTransfer?.feeMinor)
        assertEquals(8326L, parsedTransfer?.balanceAfterMinor)
        assertTrue(parsedTransfer?.hasExplicitDate == true)

        val airtimeMtn = "Yello, you have purchased airtime of ZMW 20.00 for 0966123456. Your new balance: 96.26 ZMW. Financial Transaction Id: 10980567890."
        val parsedAirtime = SmsParsingEngine.parse("MTNMoMo", airtimeMtn)
        assertNotNull(parsedAirtime)
        assertEquals("MERCHANT_PAYMENT", parsedAirtime?.transactionType)
        assertEquals("Airtime", parsedAirtime?.categoryName)
        assertEquals(2000L, parsedAirtime?.amountMinor)
        assertEquals(9626L, parsedAirtime?.balanceAfterMinor)

        val agentWithdraw = "You have withdrawn 40.00 ZMW from your mobile money account at KABWE AGENT on 2026-11-01 11:50:00. Your new balance:143.26 ZMW. Financial Transaction Id: 10978934053."
        val parsedWithdraw = SmsParsingEngine.parse("MTNMoMo", agentWithdraw)
        assertNotNull(parsedWithdraw)
        assertEquals("CASH_WITHDRAWAL", parsedWithdraw?.transactionType)
        assertEquals("KABWE AGENT", parsedWithdraw?.merchantOrAgent)
        assertEquals(4000L, parsedWithdraw?.amountMinor)
        assertTrue(parsedWithdraw?.hasExplicitDate == true)

        val w2bMtn = "Yello. Transfer of ZMW 200.00 to FNB ZAMBIA successful at 2026-11-03 18:30:00. Fee: ZMW 4.00. Your new balance: 382.26 ZMW. Financial Transaction ID: 10980890123."
        val parsedW2b = SmsParsingEngine.parse("MTNMoMo", w2bMtn)
        assertNotNull(parsedW2b)
        assertEquals("OUTGOING_TRANSFER", parsedW2b?.transactionType)
        assertEquals("Wallet to Bank", parsedW2b?.categoryName)
        assertEquals(20000L, parsedW2b?.amountMinor)
        assertEquals(400L, parsedW2b?.feeMinor)
    }

    // 32. Provider Disambiguation when MTN receipt mentions *115# and Bank TID Rejections
    @Test
    fun testProviderDisambiguation_And_NonMomoTidRejection() {
        val mtnWithStar115 = "Yello.You have received ZMW 145.00 from AIRTEL NFS on your mobile money account at 2026-11-01 11:31:56. Message from sender: . Financial Transaction ID: 10978746895. Dial *115# to view balance. Thank you for using Momo from MTN."
        assertEquals("MTN", SmsProviderDetector.detectProvider("", mtnWithStar115))
        val parsed = SmsParsingEngine.parse("", mtnWithStar115)
        assertEquals("MTN", parsed?.provider)

        val fnbDebitWithTid = "FNB Alert: You have paid ZMW 350.00 to Shoprite. Avail Bal ZMW 1,200.00. TID: FNB998812"
        assertNull("Non-MoMo bank SMS even with TID must be rejected", SmsParsingEngine.parse("FNB", fnbDebitWithTid))
    }

    // 33. Diverse Post-Transaction Balance Extraction Formats
    @Test
    fun testPostTransactionBalanceExtraction_AllCommonZambianVariants() {
        // Avail Bal / Available bal
        val availBalSms = "You have received ZMW 50.00 from Chileshe Mwape. Avail Bal: K 150.25. TID: MP261103.1200.G77889"
        val parsedAvail = SmsParsingEngine.parse("AirtelMoney", availBalSms)
        assertNotNull(parsedAvail)
        assertEquals(15025L, parsedAvail?.balanceAfterMinor)

        // Current balance / Curr. Bal
        val currBalSms = "Yello. You have paid ZMW 25.00 to ZESCO. Current balance: ZMW 210.50. Financial Transaction ID: 10980011223."
        val parsedCurr = SmsParsingEngine.parse("MTNMoMo", currBalSms)
        assertNotNull(parsedCurr)
        assertEquals(21050L, parsedCurr?.balanceAfterMinor)

        // Omitted currency on balance ("Your new balance is 143.26.")
        val noCurrencyBalSms = "Yello. You have received ZMW 100.00 from Jane Phiri. Your new balance is 143.26. Financial Transaction ID: 10980011224."
        val parsedNoCurrency = SmsParsingEngine.parse("MTNMoMo", noCurrencyBalSms)
        assertNotNull(parsedNoCurrency)
        assertEquals(14326L, parsedNoCurrency?.balanceAfterMinor)

        // New bal. with dot + K + zero balance
        val zeroBalSms = "Cash Out of ZMW 100.00 at Agent LUSAKA 01. New bal. K 0.00. TID: CO261103.1420.H88991"
        val parsedZero = SmsParsingEngine.parse("AirtelMoney", zeroBalSms)
        assertNotNull(parsedZero)
        assertEquals(0L, parsedZero?.balanceAfterMinor)

        // Closing bal / ZMK / "balance is now"
        val zmkBalSms = "You have sent ZMW 30.00 to Banda. Your Airtel Money balance is now ZMK 1,240.75. TID: MP261103.1600.K12345"
        val parsedZmk = SmsParsingEngine.parse("AirtelMoney", zmkBalSms)
        assertNotNull(parsedZmk)
        assertEquals(124075L, parsedZmk?.balanceAfterMinor)

        // Loan with colon after New balance
        val loanColonSms = "Dear customer you have been credited with a NaSova loan of ZMW 200.00 from FIKILIZA. New balance: ZMW 205.50. Txn. Id: LN261103.1700.D12345"
        val parsedLoan = SmsParsingEngine.parse("AirtelMoney", loanColonSms)
        assertNotNull(parsedLoan)
        assertEquals("LOAN_DISBURSEMENT", parsedLoan?.transactionType)
        assertEquals(20550L, parsedLoan?.balanceAfterMinor)

        // MTN MoMo standalone balance update variant
        val momoBalSms = "Yello, your MTN MoMo balance is now 345.60 ZMW."
        val parsedMomoBal = SmsParsingEngine.parse("MTNMoMo", momoBalSms)
        assertNotNull(parsedMomoBal)
        assertEquals("BALANCE_UPDATE", parsedMomoBal?.transactionType)
        assertEquals(34560L, parsedMomoBal?.balanceAfterMinor)

        // Fallback timestamp used when SMS lacks explicit date in body
        val fixedTs = 1_764_800_000_000L
        val parsedWithTs = SmsParsingEngine.parse("AirtelMoney", availBalSms, fixedTs)
        assertEquals(fixedTs, parsedWithTs?.transactionDate)
        assertTrue(parsedWithTs?.hasExplicitDate == true)
    }

    // 34. Guard: Ignore non-wallet balance clauses (e.g., loan/airtime balance) in favor of wallet balance
    @Test
    fun testBalanceExtraction_SkipsNonWalletBalanceClauses() {
        val mixedSms = "Your NaSova loan repayment of ZMW 50.00 to FIKILIZA has been processed. Remaining loan balance: ZMW 100.00. New wallet balance: ZMW 25.50. TID: LN261103.1800.P99999"
        val parsed = SmsParsingEngine.parse("AirtelMoney", mixedSms)
        assertNotNull(parsed)
        assertEquals(2550L, parsed?.balanceAfterMinor)
    }

    // 35. Guard: Balance before/previous is ignored in favor of post-transaction New balance; TID/phone prose rejected
    @Test
    fun testBalanceExtraction_IgnoresPriorBalanceAndNonCurrencyLongIds() {
        val beforeAfterSms = "Yello. You have sent ZMW 20.00 to Banda. Balance before: ZMW 100.00. New balance: ZMW 80.00. Financial Transaction ID: 10980055441."
        val parsedBeforeAfter = SmsParsingEngine.parse("MTNMoMo", beforeAfterSms)
        assertNotNull(parsedBeforeAfter)
        assertEquals(8000L, parsedBeforeAfter?.balanceAfterMinor)

        val proseLongIdSms = "Yello. You have received ZMW 45.00 from Phiri. Note Bal. 10978746895. Financial Transaction ID: 10978746895."
        val parsedProseId = SmsParsingEngine.parse("MTNMoMo", proseLongIdSms)
        assertNotNull(parsedProseId)
        assertNull("8+ digit integer without currency/decimal must not be misread as balance", parsedProseId?.balanceAfterMinor)
    }

    // 36. Date-only SMS enriched by Airtel TID time & fallback timestamp ordering
    @Test
    fun testDateOnlySms_PreservesTidTimeWhenFallbackIsDifferentDay() {
        val dateOnlySms = "PAID ZMW 5.00 to SOCHESCARE AIRTEL Charge ZMW 0.00, TID mp261101.0843.a95608. Bal ZMW 0.90 Date: 01-November-2026"
        // Fallback is next day -> should keep Nov 01 and take 08:43 from TID instead of midnight 00:00
        val nov02Fallback = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.NOVEMBER, 2, 15, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val parsed = SmsParsingEngine.parse("AirtelMoney", dateOnlySms, nov02Fallback)
        assertNotNull(parsed)
        assertEquals("MP261101.0843.A95608", parsed?.transactionReference)
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = parsed!!.transactionDate }
        assertEquals(2026, cal.get(java.util.Calendar.YEAR))
        assertEquals(java.util.Calendar.NOVEMBER, cal.get(java.util.Calendar.MONTH))
        assertEquals(1, cal.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(8, cal.get(java.util.Calendar.HOUR_OF_DAY))
        assertEquals(43, cal.get(java.util.Calendar.MINUTE))
    }

    // 37. Flexible Fee separators & Debit reversal handling
    @Test
    fun testFeeVariantsAndDebitReversal() {
        val feeSms = "You have sent ZMW 100.00 to Mwamba on 0977112233. Fee is ZMW 2.50. New balance: ZMW 47.50. TID: MP261105.0910.B11223"
        val parsedFee = SmsParsingEngine.parse("AirtelMoney", feeSms)
        assertNotNull(parsedFee)
        assertEquals(250L, parsedFee?.feeMinor)
        assertEquals(4750L, parsedFee?.balanceAfterMinor)

        val debitReversalSms = "Yello. Reversal of ZMW 50.00 has been debited from your mobile money account for transaction 10981112223. Your new balance: 150.00 ZMW. Financial Transaction ID: 10981119999."
        val parsedDebitRev = SmsParsingEngine.parse("MTNMoMo", debitReversalSms)
        assertNotNull(parsedDebitRev)
        assertEquals("REVERSAL", parsedDebitRev?.transactionType)
        assertEquals("DEBIT", parsedDebitRev?.direction)
        assertEquals(5000L, parsedDebitRev?.amountMinor)
        assertEquals(15000L, parsedDebitRev?.balanceAfterMinor)
    }

    // 38. Minimal user involvement: Fallback SMS with official TID auto-posts cleanly without requiring manual review
    @Test
    fun testFallbackWithOfficialTid_AutoPostsWithoutManualReview() {
        val fallbackAirtelSms = "Dear Customer, ZMW 75.00 was paid from your Airtel Money wallet for Water Utilities. New balance: ZMW 125.00. TID: MP261106.1015.C88201"
        val parsedAirtel = SmsParsingEngine.parse("AirtelMoney", fallbackAirtelSms)
        assertNotNull(parsedAirtel)
        assertEquals(7500L, parsedAirtel?.amountMinor)
        assertEquals(12500L, parsedAirtel?.balanceAfterMinor)
        assertEquals(false, parsedAirtel?.requiresReview)
        assertNull(parsedAirtel?.reviewReason)

        val fallbackMtnSms = "Yello, ZMW 40.00 was debited and paid for Solar Utility. Your new balance: ZMW 160.00. Financial Transaction ID: 202611060099."
        val parsedMtn = SmsParsingEngine.parse("MTNMoMo", fallbackMtnSms)
        assertNotNull(parsedMtn)
        assertEquals(4000L, parsedMtn?.amountMinor)
        assertEquals(16000L, parsedMtn?.balanceAfterMinor)
        assertEquals(false, parsedMtn?.requiresReview)
        assertNull(parsedMtn?.reviewReason)
    }
}


