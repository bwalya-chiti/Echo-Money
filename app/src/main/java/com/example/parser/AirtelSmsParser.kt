package com.example.parser

import com.example.data.model.Money
import java.util.regex.Pattern

object AirtelSmsParser {

    private fun cleanReference(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return raw.trim().trimEnd('.', ',', ':', ';', ' ')
    }

    fun parse(smsBody: String): ParsedTransaction? {
        val normalized = smsBody.replace("\r", " ").replace("\n", " ").trim()
        if (SmsMessageClassifier.isNonTransactionalMessage(null, normalized)) {
            return null
        }

        // 1. FAILED TRANSACTION
        val pFailed = Pattern.compile(
            "(?:Dear Customer,?\\s*)?TXN Failed with TID:\\s*([A-Za-z0-9._-]+)[,.]?\\s*(Balance not available[^.]*|[^.]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mFailed = pFailed.matcher(normalized)
        if (mFailed.find()) {
            val tid = cleanReference(mFailed.group(1))
            val reason = mFailed.group(2)?.trim() ?: "Failed Transaction"
            return ParsedTransaction(
                provider = "AIRTEL",
                transactionType = "FAILED",
                direction = "NONE",
                status = "FAILED",
                categoryName = "Failed Transaction",
                amountMinor = 0L,
                description = reason,
                transactionReference = tid,
                rawSms = smsBody,
                confidence = 1.0f
            )
        }

        // 2. LOAN PROCEEDS / NASOVA LOAN FROM FIKILIZA
        val pLoan = Pattern.compile(
            "(?:Dear customer\\s+)?you have been credited with a\\s+([A-Za-z0-9_]+)?\\s*loan of\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*from\\s+([^.]+?)\\.?\\s*New balance\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*Txn\\.?\\s*Id:\\s*([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mLoan = pLoan.matcher(normalized)
        if (mLoan.find()) {
            val loanType = mLoan.group(1)?.trim() ?: "NaSova"
            val amountMinor = Money.parseToMinor(mLoan.group(2))
            val lender = mLoan.group(3)?.trim() ?: "FIKILIZA"
            val balanceMinor = Money.parseToMinor(mLoan.group(4))
            val tid = cleanReference(mLoan.group(5))
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
                    transactionType = "LOAN_DISBURSEMENT",
                    direction = "CREDIT",
                    status = "SUCCESSFUL",
                    categoryName = "Loan Proceeds",
                    amountMinor = amountMinor,
                    sender = "$lender ($loanType Loan)",
                    balanceAfterMinor = balanceMinor,
                    transactionReference = tid,
                    rawSms = smsBody,
                    confidence = 1.0f
                )
            }
        }

        // 3. LOAN REPAYMENT AUTO-DEDUCTION / MANUAL REPAYMENT
        // "Your NaSova loan repayment of ZMW 148.00 to FIKILIZA has been processed. New balance: ZMW 102.90. TID: LN261102.1400.P33819"
        val pLoanRepay = Pattern.compile(
            "(?:Your\\s+)?([A-Za-z0-9_]+)?\\s*loan repayment of\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*to\\s+([^.]+?)\\s+has been (?:processed|completed)\\.?\\s*(?:New balance|Bal)\\s*:?\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*(?:TID|Txn\\.?\\s*Id)\\s*:?\\s*([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mLoanRepay = pLoanRepay.matcher(normalized)
        if (mLoanRepay.find()) {
            val loanType = mLoanRepay.group(1)?.trim()
            val amountMinor = Money.parseToMinor(mLoanRepay.group(2))
            val lender = mLoanRepay.group(3)?.trim() ?: "Lender"
            val balanceMinor = Money.parseToMinor(mLoanRepay.group(4))
            val tid = cleanReference(mLoanRepay.group(5))
            val recipientLabel = if (!loanType.isNullOrBlank()) "$lender ($loanType Loan)" else lender
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
                    transactionType = "LOAN_REPAYMENT",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = "Loan Repayment",
                    amountMinor = amountMinor,
                    recipient = recipientLabel,
                    merchantOrAgent = lender,
                    balanceAfterMinor = balanceMinor,
                    transactionReference = tid,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 4. REVERSAL / REFUND (Format A: "Reversal of transaction X has been completed...")
        val pReversalA = Pattern.compile(
            "Reversal of transaction\\s+([A-Za-z0-9._-]+)\\s+has been completed\\.?\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*has been credited back.*?New balance:\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?.*?Txn\\.?\\s*ID:\\s*([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mReversalA = pReversalA.matcher(normalized)
        if (mReversalA.find()) {
            val origTid = cleanReference(mReversalA.group(1))
            val amountMinor = Money.parseToMinor(mReversalA.group(2))
            val balanceMinor = Money.parseToMinor(mReversalA.group(3))
            val tid = cleanReference(mReversalA.group(4))
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
                    transactionType = "REVERSAL",
                    direction = "CREDIT",
                    status = "SUCCESSFUL",
                    categoryName = "Reversal & Refund",
                    amountMinor = amountMinor,
                    balanceAfterMinor = balanceMinor,
                    transactionReference = tid,
                    originalTransactionReference = origTid,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 5. REVERSAL / REFUND (Format B: "Reversal of ZMW 100.00 for TID X completed. New balance ZMW 250.90. TID: Y")
        val pReversalB = Pattern.compile(
            "Reversal of\\s+(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*for\\s+(?:TID|transaction)\\s*:?\\s*([A-Za-z0-9._-]+)\\s+(?:has been )?completed\\.?\\s*(?:New balance|Bal)\\s*:?\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*(?:TID|Txn\\.?\\s*ID)\\s*:?\\s*([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mReversalB = pReversalB.matcher(normalized)
        if (mReversalB.find()) {
            val amountMinor = Money.parseToMinor(mReversalB.group(1))
            val origTid = cleanReference(mReversalB.group(2))
            val balanceMinor = Money.parseToMinor(mReversalB.group(3))
            val tid = cleanReference(mReversalB.group(4))
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
                    transactionType = "REVERSAL",
                    direction = "CREDIT",
                    status = "SUCCESSFUL",
                    categoryName = "Reversal & Refund",
                    amountMinor = amountMinor,
                    balanceAfterMinor = balanceMinor,
                    transactionReference = tid,
                    originalTransactionReference = origTid,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 6. CASH DEPOSIT (AGENT BOOTH DEPOSIT)
        // "Cash deposit of ZMW 200.00 by Agent LUSAKA CENTRAL BOOTH on 2026-11-02 10:00:00. TID: MP261102.1000.C44910. New balance: ZMW 250.90"
        val pCashDeposit = Pattern.compile(
            "Cash deposit of\\s+(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*(?:by|at|from)\\s+(?:Agent\\s+)?(.+?)(?:\\s+on\\s+([\\d/:-]+\\s+[\\d:]+|\\d{2}-\\w+-\\d{4}))?\\.?\\s*(?:TID|Txn\\.?\\s*ID)\\s*:?\\s*([A-Za-z0-9._-]+)\\.?\\s*(?:New balance|Balance|Bal)\\s*:?\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?",
            Pattern.CASE_INSENSITIVE
        )
        val mCashDeposit = pCashDeposit.matcher(normalized)
        if (mCashDeposit.find()) {
            val amountMinor = Money.parseToMinor(mCashDeposit.group(1))
            val agent = mCashDeposit.group(2)?.trim() ?: "Agent"
            val parsedDate = SmsMessageClassifier.parseDateOrNull(mCashDeposit.group(3))
            val tid = cleanReference(mCashDeposit.group(4))
            val balanceMinor = Money.parseToMinor(mCashDeposit.group(5))
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
                    transactionType = "CASH_DEPOSIT",
                    direction = "CREDIT",
                    status = "SUCCESSFUL",
                    categoryName = "Cash Deposit",
                    amountMinor = amountMinor,
                    sender = "Agent: $agent",
                    merchantOrAgent = agent,
                    balanceAfterMinor = balanceMinor,
                    transactionReference = tid,
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 7. PAYMENT TO NFS SETTLEMENT TILL
        val pNfsTill = Pattern.compile(
            "Payment of (?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*Till Number\\s+([^.]+?)\\.?\\s*Airtel Money bal is (?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*TID\\s*:\\s*([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mNfsTill = pNfsTill.matcher(normalized)
        if (mNfsTill.find()) {
            val amountMinor = Money.parseToMinor(mNfsTill.group(1))
            val recipient = mNfsTill.group(2)?.trim()
            val balanceMinor = Money.parseToMinor(mNfsTill.group(3))
            val tid = cleanReference(mNfsTill.group(4))
            val isNfs = recipient?.contains("NFS", ignoreCase = true) == true
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
                    transactionType = "OUTGOING_TRANSFER",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = if (isNfs) "Inter-Bank / NFS Transfer" else "Merchant Payment",
                    amountMinor = amountMinor,
                    recipient = recipient,
                    merchantOrAgent = recipient,
                    balanceAfterMinor = balanceMinor,
                    transactionReference = tid,
                    rawSms = smsBody,
                    confidence = 0.98f,
                    isPotentialInternalTransfer = isNfs
                )
            }
        }

        // 8. PAYMENT TO UTILITY / MERCHANT WITH SUCCESSFUL & OPTIONAL TOKEN / FEE
        // "Payment of ZMW 100.00 to ZESCO PREPAID successful. Token: 4920-1192-3381-0029. Fee: ZMW 0.00. Bal: ZMW 150.90. TID: MP261102.1045.Z88102"
        val pPaymentSuccessful = Pattern.compile(
            "Payment of\\s+(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*to\\s+([^.]+?)\\s+successful\\.?\\s*(?:Token:\\s*([A-Za-z0-9-]+)\\.?\\s*)?(?:(?:Fee|Charge)\\s*:?\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*)?(?:New balance|Bal|Balance)\\s*:?\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*(?:TID|Txn\\.?\\s*ID)\\s*:?\\s*([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mPaymentSuccessful = pPaymentSuccessful.matcher(normalized)
        if (mPaymentSuccessful.find()) {
            val amountMinor = Money.parseToMinor(mPaymentSuccessful.group(1))
            val merchant = mPaymentSuccessful.group(2)?.trim() ?: "Merchant"
            val token = mPaymentSuccessful.group(3)?.trim()
            val feeMinor = Money.parseToMinor(mPaymentSuccessful.group(4))
            val balanceMinor = Money.parseToMinor(mPaymentSuccessful.group(5))
            val tid = cleanReference(mPaymentSuccessful.group(6))
            val lowerMerchant = merchant.lowercase()
            val category = when {
                lowerMerchant.contains("zesco") || lowerMerchant.contains("lwsc") ||
                    lowerMerchant.contains("nwsc") || lowerMerchant.contains("water") ||
                    lowerMerchant.contains("electricity") || lowerMerchant.contains("power") ||
                    lowerMerchant.contains("dstv") || lowerMerchant.contains("gotv") ||
                    lowerMerchant.contains("topstar") -> "Utility Bills"
                lowerMerchant.contains("data") || lowerMerchant.contains("bundle") -> "Internet & Data Bundles"
                lowerMerchant.contains("airtime") -> "Airtime"
                else -> "Merchant Payment"
            }
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
                    transactionType = "MERCHANT_PAYMENT",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = category,
                    amountMinor = amountMinor,
                    feeMinor = feeMinor,
                    recipient = merchant,
                    merchantOrAgent = merchant,
                    description = token?.let { "Token: $it" },
                    balanceAfterMinor = balanceMinor,
                    transactionReference = tid,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 9. MERCHANT PAYMENT ("PAID ZMW 10.00 to ... Charge ... TID ... Bal ... Date: ...")
        val pMerchant = Pattern.compile(
            "PAID (?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*to\\s+([^,]+?)\\s+Charge (?:ZMW|K)?\\s*([\\d,.]+),?\\s*TID\\s*:?\\s*([A-Za-z0-9._-]+?)\\.?\\s*Bal (?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*Date:\\s*([^\\n\\r.]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mMerchant = pMerchant.matcher(normalized)
        if (mMerchant.find()) {
            val amountMinor = Money.parseToMinor(mMerchant.group(1))
            val merchant = mMerchant.group(2)?.trim()
            val feeMinor = Money.parseToMinor(mMerchant.group(3))
            val tid = cleanReference(mMerchant.group(4))
            val balanceMinor = Money.parseToMinor(mMerchant.group(5))
            val parsedDate = SmsMessageClassifier.parseDateOrNull(mMerchant.group(6))
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
                    transactionType = "MERCHANT_PAYMENT",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = "Merchant Payment",
                    amountMinor = amountMinor,
                    feeMinor = feeMinor,
                    recipient = merchant,
                    merchantOrAgent = merchant,
                    balanceAfterMinor = balanceMinor,
                    transactionReference = tid,
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 10. MONEY SENT (SENT MONEY TO P2P)
        val pSentMoney = Pattern.compile(
            "You have sent Money to\\s+([^.]+?)\\s+on\\s+([^.]+?)\\.?\\s*Amount\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*Txn\\.?\\s*ID\\s*:\\s*([A-Za-z0-9._-]+?)\\.?\\s*Your available balance is (?:ZMW|K)?\\s*([\\d,.]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mSentMoney = pSentMoney.matcher(normalized)
        if (mSentMoney.find()) {
            val recipient = mSentMoney.group(1)?.trim()
            val dateOrPhone = mSentMoney.group(2)?.trim()
            val amountMinor = Money.parseToMinor(mSentMoney.group(3))
            val tid = cleanReference(mSentMoney.group(4))
            val balanceMinor = Money.parseToMinor(mSentMoney.group(5))
            val isPhone = dateOrPhone?.matches(Regex("^[0-9+ ]+$")) == true
            val parsedDate = if (isPhone) null else SmsMessageClassifier.parseDateOrNull(dateOrPhone)
            val fullRecipient = if (isPhone) "$recipient ($dateOrPhone)" else recipient
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
                    transactionType = "OUTGOING_TRANSFER",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = "Person-to-Person Transfer",
                    amountMinor = amountMinor,
                    recipient = fullRecipient,
                    balanceAfterMinor = balanceMinor,
                    transactionReference = tid,
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 11. ALTERNATIVE MONEY SENT ("Money sent to X on Date. Amount ZMW Y. Your bal is ZMW Z. TID: T.")
        val pAltSent = Pattern.compile(
            "Money sent to\\s+([^.]+?)\\s+on\\s+([^.]+?)\\.?\\s*Amount\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*Your bal is (?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*TID\\s*:\\s*([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mAltSent = pAltSent.matcher(normalized)
        if (mAltSent.find()) {
            val recipient = mAltSent.group(1)?.trim()
            val dateStr = mAltSent.group(2)?.trim()
            val amountMinor = Money.parseToMinor(mAltSent.group(3))
            val balanceMinor = Money.parseToMinor(mAltSent.group(4))
            val tid = cleanReference(mAltSent.group(5))
            val parsedDate = SmsMessageClassifier.parseDateOrNull(dateStr)
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
                    transactionType = "OUTGOING_TRANSFER",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = "Person-to-Person Transfer",
                    amountMinor = amountMinor,
                    recipient = recipient,
                    balanceAfterMinor = balanceMinor,
                    transactionReference = tid,
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 0.98f
                )
            }
        }

        // 12. MONEY RECEIVED (Format A: "...Dial *115# to check your new Bal. TID: ...")
        val pReceivedA = Pattern.compile(
            "You have received (?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*from\\s+([^.]+?)\\.?\\s*Dial \\*115# to check your new Bal\\.?\\s*TID\\s*:\\s*([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mReceivedA = pReceivedA.matcher(normalized)
        if (mReceivedA.find()) {
            val amountMinor = Money.parseToMinor(mReceivedA.group(1))
            val sender = mReceivedA.group(2)?.trim()
            val tid = cleanReference(mReceivedA.group(3))
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
                    transactionType = "INCOMING_TRANSFER",
                    direction = "CREDIT",
                    status = "SUCCESSFUL",
                    categoryName = "Received Money",
                    amountMinor = amountMinor,
                    sender = sender,
                    transactionReference = tid,
                    rawSms = smsBody,
                    confidence = 0.98f
                )
            }
        }

        // 13. MONEY RECEIVED (Format B: "You have received ZMW 50.00 from Chileshe Mwape (0977112233) on 2026-11-02 09:15:20. TID: MP261102.0915.A10293. Balance: ZMW 50.90")
        val pReceivedB = Pattern.compile(
            "You have received\\s+(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*from\\s+(.+?)(?:\\s+on\\s+([\\d/:-]+\\s+[\\d:]+|\\d{2}-\\w+-\\d{4}))?\\.?\\s*(?:TID|Txn\\.?\\s*ID)\\s*:?\\s*([A-Za-z0-9._-]+)(?:\\.?\\s*(?:New\\s+)?(?:Balance|Bal)\\s*:?\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?)?",
            Pattern.CASE_INSENSITIVE
        )
        val mReceivedB = pReceivedB.matcher(normalized)
        if (mReceivedB.find()) {
            val amountMinor = Money.parseToMinor(mReceivedB.group(1))
            val sender = mReceivedB.group(2)?.trim()
            val parsedDate = SmsMessageClassifier.parseDateOrNull(mReceivedB.group(3))
            val tid = cleanReference(mReceivedB.group(4))
            val balanceMinor = mReceivedB.group(5)?.let { Money.parseToMinor(it) }
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
                    transactionType = "INCOMING_TRANSFER",
                    direction = "CREDIT",
                    status = "SUCCESSFUL",
                    categoryName = "Received Money",
                    amountMinor = amountMinor,
                    sender = sender,
                    balanceAfterMinor = balanceMinor,
                    transactionReference = tid,
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 14. CASH WITHDRAWAL
        val pWithdraw = Pattern.compile(
            "You have withdrawn (?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*from\\s+([^.]+?)\\.?\\s*(?:(?:Fee|Charge)\\s*:?\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*)?(?:Bal is|New balance\\s*:?|Balance\\s*:?)\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*(?:TID|Txn\\.?\\s*ID)\\s*:?\\s*([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mWithdraw = pWithdraw.matcher(normalized)
        if (mWithdraw.find()) {
            val amountMinor = Money.parseToMinor(mWithdraw.group(1))
            val agent = mWithdraw.group(2)?.trim()
            val feeMinor = Money.parseToMinor(mWithdraw.group(3))
            val balanceMinor = Money.parseToMinor(mWithdraw.group(4))
            val tid = cleanReference(mWithdraw.group(5))
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
                    transactionType = "CASH_WITHDRAWAL",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = "Cash Withdrawal",
                    amountMinor = amountMinor,
                    feeMinor = feeMinor,
                    recipient = "Agent: $agent",
                    merchantOrAgent = agent,
                    balanceAfterMinor = balanceMinor,
                    transactionReference = tid,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 15. BALANCE-ONLY NOTIFICATION (Supports "balance", "account balance", "available balance" and "as at <date>")
        val pBalOnly = Pattern.compile(
            "(?:your )?Airtel Money (?:account |available )?balance is\\s*(?:ZMW|K)?\\s*([\\d,.]+)(?:\\s*(?:ZMW|K))?(?:\\s+as at\\s+([\\d/:-]+\\s+[\\d:]+))?",
            Pattern.CASE_INSENSITIVE
        )
        val mBalOnly = pBalOnly.matcher(normalized)
        if (mBalOnly.find() &&
            !normalized.contains("sent", ignoreCase = true) &&
            !normalized.contains("withdrawn", ignoreCase = true) &&
            !normalized.contains("paid", ignoreCase = true) &&
            !normalized.contains("received", ignoreCase = true) &&
            !normalized.contains("deposited", ignoreCase = true) &&
            !normalized.contains("reversal", ignoreCase = true)
        ) {
            val balanceMinor = Money.parseToMinor(mBalOnly.group(1))
            val parsedDate = SmsMessageClassifier.parseDateOrNull(mBalOnly.group(2))
            return ParsedTransaction(
                provider = "AIRTEL",
                transactionType = "BALANCE_UPDATE",
                direction = "NONE",
                status = "SUCCESSFUL",
                categoryName = "Balance Check",
                amountMinor = 0L,
                balanceAfterMinor = balanceMinor,
                transactionDate = parsedDate ?: System.currentTimeMillis(),
                hasExplicitDate = parsedDate != null,
                rawSms = smsBody,
                confidence = 1.0f
            )
        }

        // 16. Hardened fallback (requires confirmed official TID + action verb + positive currency amount)
        if (SmsMessageClassifier.hasConfirmedFallbackSignal(normalized)) {
            val amountPattern = Pattern.compile("(?:ZMW|K)\\s*([\\d,.]+)|([\\d,.]+)\\s*(?:ZMW|K)", Pattern.CASE_INSENSITIVE)
            val amtMatcher = amountPattern.matcher(normalized)
            if (amtMatcher.find()) {
                val amtStr = amtMatcher.group(1) ?: amtMatcher.group(2)
                val amountMinor = Money.parseToMinor(amtStr)
                if (amountMinor > 0L) {
                    val isReversal = normalized.contains("reversal", ignoreCase = true) || normalized.contains("reversed", ignoreCase = true)
                    val isDeposit = normalized.contains("cash deposit", ignoreCase = true)
                    val isWithdrawal = normalized.contains("withdrawn", ignoreCase = true) || normalized.contains("cash out", ignoreCase = true)
                    val isIncome = isReversal || isDeposit || normalized.contains("received", ignoreCase = true) || normalized.contains("credited", ignoreCase = true)
                    val tidPattern = Pattern.compile("(?:TID|Txn\\.?\\s*ID)\\s*:?\\s*([A-Za-z0-9._-]+)", Pattern.CASE_INSENSITIVE)
                    val tidMatcher = tidPattern.matcher(normalized)
                    val tid = if (tidMatcher.find()) cleanReference(tidMatcher.group(1)) else null
                    val balAfterMinor = SmsMessageClassifier.extractOptionalBalanceMinor(normalized)
                    val feeMinor = SmsMessageClassifier.extractOptionalFeeMinor(normalized)
                    val txnType = when {
                        isReversal -> "REVERSAL"
                        isDeposit -> "CASH_DEPOSIT"
                        isWithdrawal -> "CASH_WITHDRAWAL"
                        isIncome -> "INCOMING_TRANSFER"
                        normalized.contains("payment", ignoreCase = true) || normalized.contains("paid", ignoreCase = true) -> "MERCHANT_PAYMENT"
                        else -> "OUTGOING_TRANSFER"
                    }
                    val catName = when (txnType) {
                        "REVERSAL" -> "Reversal & Refund"
                        "CASH_DEPOSIT" -> "Cash Deposit"
                        "CASH_WITHDRAWAL" -> "Cash Withdrawal"
                        "INCOMING_TRANSFER" -> "Received Money"
                        "MERCHANT_PAYMENT" -> "Merchant Payment"
                        else -> "General Expense"
                    }
                    return ParsedTransaction(
                        provider = "AIRTEL",
                        transactionType = txnType,
                        direction = if (isIncome) "CREDIT" else "DEBIT",
                        status = "SUCCESSFUL",
                        categoryName = catName,
                        amountMinor = amountMinor,
                        feeMinor = feeMinor,
                        balanceAfterMinor = balAfterMinor,
                        transactionReference = tid,
                        rawSms = smsBody,
                        confidence = 0.85f,
                        requiresReview = true,
                        reviewReason = "Matched via fallback pattern"
                    )
                }
            }
        }

        return null
    }
}
