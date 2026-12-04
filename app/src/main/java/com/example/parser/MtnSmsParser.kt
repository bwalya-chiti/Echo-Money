package com.example.parser

import com.example.data.model.Money
import java.util.regex.Pattern

object MtnSmsParser {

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
            "(?:Yello[.,]?\\s*)?transaction failed(?:\\.|,)?\\s*(.*?)(?:Financial Transaction ID\\s*:\\s*([A-Za-z0-9._-]+))",
            Pattern.CASE_INSENSITIVE
        )
        val mFailed = pFailed.matcher(normalized)
        if (mFailed.find()) {
            val reason = mFailed.group(1)?.trim()?.trimEnd('.', ',') ?: "Transaction Failed"
            val txnId = cleanReference(mFailed.group(2))
            return ParsedTransaction(
                provider = "MTN",
                transactionType = "FAILED",
                direction = "NONE",
                status = "FAILED",
                categoryName = "Failed Transaction",
                amountMinor = 0L,
                description = reason,
                transactionReference = txnId,
                rawSms = smsBody,
                confidence = 1.0f
            )
        }

        // 2. BALANCE-ONLY UPDATE (Checked early so "Yello! Your available Mobile Money balance is ..." never hits expense fallback)
        val pBalOnly = Pattern.compile(
            "(?:your\\s+)?(?:available\\s+)?(?:MTN\\s+)?Mobile Money\\s+(?:account\\s+|available\\s+)?balance is\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?",
            Pattern.CASE_INSENSITIVE
        )
        val mBalOnly = pBalOnly.matcher(normalized)
        if (mBalOnly.find() &&
            !normalized.contains("withdrawn", ignoreCase = true) &&
            !normalized.contains("payment", ignoreCase = true) &&
            !normalized.contains("received", ignoreCase = true) &&
            !normalized.contains("transferred", ignoreCase = true) &&
            !normalized.contains("sent", ignoreCase = true) &&
            !normalized.contains("deposit", ignoreCase = true) &&
            !normalized.contains("reversal", ignoreCase = true) &&
            !normalized.contains("reversed", ignoreCase = true)
        ) {
            val balanceMinor = Money.parseToMinor(mBalOnly.group(1))
            val tidPattern = Pattern.compile("Financial Transaction Id\\s*:\\s*([A-Za-z0-9._-]+)", Pattern.CASE_INSENSITIVE)
            val tidMatcher = tidPattern.matcher(normalized)
            val txnId = if (tidMatcher.find()) cleanReference(tidMatcher.group(1)) else null
            return ParsedTransaction(
                provider = "MTN",
                transactionType = "BALANCE_UPDATE",
                direction = "NONE",
                status = "SUCCESSFUL",
                categoryName = "Balance Check",
                amountMinor = 0L,
                balanceAfterMinor = balanceMinor,
                transactionReference = txnId,
                rawSms = smsBody,
                confidence = 1.0f
            )
        }

        // 3. MTN CASH WITHDRAWAL (DIRECT MATCH)
        // "You have withdrawn 40.00 ZMW from your mobile money account at on 2026-11-01 11:50:00. Your new balance:143.26 ZMW. Financial Transaction Id: 10978934053."
        val pWithdrawnDirect = Pattern.compile(
            "You have withdrawn\\s+(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*from your mobile money account\\s+(?:at\\s+on|at|on)?\\s*([\\d-]+\\s+[\\d:]+)\\.?\\s*(?:Fee\\s*:?\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*)?Your new balance\\s*:\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*Financial Transaction Id\\s*:\\s*([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mWithdrawnDirect = pWithdrawnDirect.matcher(normalized)
        if (mWithdrawnDirect.find()) {
            val amountMinor = Money.parseToMinor(mWithdrawnDirect.group(1))
            val parsedDate = SmsMessageClassifier.parseDateOrNull(mWithdrawnDirect.group(2))
            val feeMinor = Money.parseToMinor(mWithdrawnDirect.group(3))
            val balanceMinor = Money.parseToMinor(mWithdrawnDirect.group(4))
            val txnId = cleanReference(mWithdrawnDirect.group(5))
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "MTN",
                    transactionType = "CASH_WITHDRAWAL",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = "Cash Withdrawal",
                    amountMinor = amountMinor,
                    feeMinor = feeMinor,
                    recipient = "Cash Withdrawal",
                    merchantOrAgent = "MTN MoMo Agent",
                    description = "Cash withdrawal from mobile money account",
                    balanceAfterMinor = balanceMinor,
                    transactionReference = txnId,
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 1.0f
                )
            }
        }

        // 4. MTN CASH OUT WITH AGENT & FEE
        val pCashOut = Pattern.compile(
            "(?:Yello[.,]?\\s*)?(?:Cash Out|Withdrawal) of (?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*from\\s+([^.]+?)\\.?\\s*(?:Fee\\s*:?\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*)?Your new balance:\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*Financial Transaction ID:\\s*([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mCashOut = pCashOut.matcher(normalized)
        if (mCashOut.find()) {
            val amountMinor = Money.parseToMinor(mCashOut.group(1))
            val agent = mCashOut.group(2)?.trim()
            val feeMinor = Money.parseToMinor(mCashOut.group(3))
            val balanceMinor = Money.parseToMinor(mCashOut.group(4))
            val txnId = cleanReference(mCashOut.group(5))
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "MTN",
                    transactionType = "CASH_WITHDRAWAL",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = "Cash Withdrawal",
                    amountMinor = amountMinor,
                    feeMinor = feeMinor,
                    recipient = "Agent: $agent",
                    merchantOrAgent = agent,
                    balanceAfterMinor = balanceMinor,
                    transactionReference = txnId,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 5. MTN CASH DEPOSIT
        val pCashDeposit = Pattern.compile(
            "(?:Yello[.,]?\\s*)?(?:Cash Deposit|Deposit) of (?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*(?:from|by|at)\\s+([^.]+?)\\.?\\s*Your new balance:\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*Financial Transaction ID:\\s*([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mCashDeposit = pCashDeposit.matcher(normalized)
        if (mCashDeposit.find()) {
            val amountMinor = Money.parseToMinor(mCashDeposit.group(1))
            val agent = mCashDeposit.group(2)?.trim() ?: "MTN Agent"
            val balanceMinor = Money.parseToMinor(mCashDeposit.group(3))
            val txnId = cleanReference(mCashDeposit.group(4))
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "MTN",
                    transactionType = "CASH_DEPOSIT",
                    direction = "CREDIT",
                    status = "SUCCESSFUL",
                    categoryName = "Cash Deposit",
                    amountMinor = amountMinor,
                    sender = "Agent: $agent",
                    merchantOrAgent = agent,
                    balanceAfterMinor = balanceMinor,
                    transactionReference = txnId,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 6. REVERSAL (Format A: "Yello, transaction <TID> of ZMW <AMOUNT> has been reversed...")
        val pReversalA = Pattern.compile(
            "(?:Yello[.,]?\\s*)?transaction\\s+([A-Za-z0-9._-]+)\\s+of (?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*has been reversed\\.?\\s*Your new balance:\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*Financial Transaction ID:\\s*([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mReversalA = pReversalA.matcher(normalized)
        if (mReversalA.find()) {
            val origTid = cleanReference(mReversalA.group(1))
            val amountMinor = Money.parseToMinor(mReversalA.group(2))
            val balanceMinor = Money.parseToMinor(mReversalA.group(3))
            val txnId = cleanReference(mReversalA.group(4))
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "MTN",
                    transactionType = "REVERSAL",
                    direction = "CREDIT",
                    status = "SUCCESSFUL",
                    categoryName = "Reversal & Refund",
                    amountMinor = amountMinor,
                    balanceAfterMinor = balanceMinor,
                    transactionReference = txnId,
                    originalTransactionReference = origTid,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 7. REVERSAL (Format B: "Yello. Reversal of ZMW 80.00 for transaction 10979102834 has been completed. Your new balance: 136.26 ZMW. Financial Transaction ID: 10979981240.")
        val pReversalB = Pattern.compile(
            "(?:Yello[.,]?\\s*)?Reversal of\\s+(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*for transaction\\s+([A-Za-z0-9._-]+)\\s+has been completed\\.?\\s*Your new balance:\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*Financial Transaction ID:\\s*([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mReversalB = pReversalB.matcher(normalized)
        if (mReversalB.find()) {
            val amountMinor = Money.parseToMinor(mReversalB.group(1))
            val origTid = cleanReference(mReversalB.group(2))
            val balanceMinor = Money.parseToMinor(mReversalB.group(3))
            val txnId = cleanReference(mReversalB.group(4))
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "MTN",
                    transactionType = "REVERSAL",
                    direction = "CREDIT",
                    status = "SUCCESSFUL",
                    categoryName = "Reversal & Refund",
                    amountMinor = amountMinor,
                    balanceAfterMinor = balanceMinor,
                    transactionReference = txnId,
                    originalTransactionReference = origTid,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 8. MONEY RECEIVED FROM AIRTEL NFS (WITH SENDER DETAILS & NOTE REFERENCE)
        val pReceivedDetailed = Pattern.compile(
            "(?:Yello[.,]?\\s*)?You have received (?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*from\\s+([^.]+?)\\s+on your mobile money account at\\s+([0-9T:. -]+?)\\.?\\s*Message from sender:\\s*(.*?)\\.?\\s*Financial Transaction ID:\\s*([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mReceivedDetailed = pReceivedDetailed.matcher(normalized)
        if (mReceivedDetailed.find()) {
            val amountMinor = Money.parseToMinor(mReceivedDetailed.group(1))
            val sender = mReceivedDetailed.group(2)?.trim()
            val parsedDate = SmsMessageClassifier.parseDateOrNull(mReceivedDetailed.group(3))
            val rawNote = mReceivedDetailed.group(4)?.trim()
            val cleanNote = rawNote?.trimEnd('.', ' ')?.takeIf { it.isNotBlank() }
            val txnId = cleanReference(mReceivedDetailed.group(5))
            val isAirtelNfs = sender?.contains("AIRTEL", ignoreCase = true) == true && sender.contains("NFS", ignoreCase = true)
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "MTN",
                    transactionType = "INCOMING_TRANSFER",
                    direction = "CREDIT",
                    status = "SUCCESSFUL",
                    categoryName = "Received Money",
                    amountMinor = amountMinor,
                    sender = sender,
                    description = cleanNote,
                    transactionReference = txnId,
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 0.99f,
                    isPotentialInternalTransfer = isAirtelNfs
                )
            }
        }

        // 9. MONEY RECEIVED FROM AIRTEL NFS (GENERIC)
        val pReceivedGeneric = Pattern.compile(
            "(?:Yello[.,]?\\s*)?You have received (?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*from\\s+AIRTEL NFS\\s+on your mobile money account at\\s+([0-9T:. -]+?)\\.?\\s*(?:Message from sender:.*?\\.?\\s*)?Financial Transaction ID:\\s*([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mReceivedGeneric = pReceivedGeneric.matcher(normalized)
        if (mReceivedGeneric.find()) {
            val amountMinor = Money.parseToMinor(mReceivedGeneric.group(1))
            val parsedDate = SmsMessageClassifier.parseDateOrNull(mReceivedGeneric.group(2))
            val txnId = cleanReference(mReceivedGeneric.group(3))
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "MTN",
                    transactionType = "INCOMING_TRANSFER",
                    direction = "CREDIT",
                    status = "SUCCESSFUL",
                    categoryName = "Received Money",
                    amountMinor = amountMinor,
                    sender = "AIRTEL NFS",
                    transactionReference = txnId,
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 0.98f,
                    isPotentialInternalTransfer = true
                )
            }
        }

        // 10. GENERAL MTN P2P INCOMING TRANSFER
        val pReceivedGeneral = Pattern.compile(
            "(?:Yello[.,]?\\s*)?You have received\\s+(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*from\\s+(.+?)(?:\\s+on your mobile money account(?:\\s+at\\s+([0-9T:. -]+?))?)?\\.\\s*(?:Your new balance\\s*:\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*)?Financial Transaction ID:\\s*([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mReceivedGeneral = pReceivedGeneral.matcher(normalized)
        if (mReceivedGeneral.find()) {
            val amountMinor = Money.parseToMinor(mReceivedGeneral.group(1))
            val sender = mReceivedGeneral.group(2)?.trim()
            val parsedDate = SmsMessageClassifier.parseDateOrNull(mReceivedGeneral.group(3))
            val balanceMinor = mReceivedGeneral.group(4)?.let { Money.parseToMinor(it) }
            val txnId = cleanReference(mReceivedGeneral.group(5))
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "MTN",
                    transactionType = "INCOMING_TRANSFER",
                    direction = "CREDIT",
                    status = "SUCCESSFUL",
                    categoryName = "Received Money",
                    amountMinor = amountMinor,
                    sender = sender,
                    balanceAfterMinor = balanceMinor,
                    transactionReference = txnId,
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 0.98f
                )
            }
        }

        // 11. P2P OUTGOING TRANSFER ("Yello. You have transferred ZMW 80.00 to Mulenga Kaunda (0966445566). Fee: ZMW 2.00. Your new balance: 56.26 ZMW. Financial Transaction ID: 10979102834.")
        val pTransferOut = Pattern.compile(
            "(?:Yello[.,]?\\s*)?You have (?:transferred|sent)\\s+(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*to\\s+([^.]+?)\\.?\\s*(?:Fee\\s*:?\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*)?Your new balance\\s*:\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*Financial Transaction ID\\s*:\\s*([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mTransferOut = pTransferOut.matcher(normalized)
        if (mTransferOut.find()) {
            val amountMinor = Money.parseToMinor(mTransferOut.group(1))
            val recipient = mTransferOut.group(2)?.trim()
            val feeMinor = Money.parseToMinor(mTransferOut.group(3))
            val balanceMinor = Money.parseToMinor(mTransferOut.group(4))
            val txnId = cleanReference(mTransferOut.group(5))
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "MTN",
                    transactionType = "OUTGOING_TRANSFER",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = "Person-to-Person Transfer",
                    amountMinor = amountMinor,
                    feeMinor = feeMinor,
                    recipient = recipient,
                    balanceAfterMinor = balanceMinor,
                    transactionReference = txnId,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 12. DATA BUNDLE PAYMENT
        val pDataBundle = Pattern.compile(
            "(?:Yello[.,]?\\s*)?Payment of (?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*to\\s+([^.]+?)\\s*successful at\\s+([\\d-]+\\s+[\\d:]+)\\.?\\s*Message:\\s*([^.]+?purchased\\s+([^.]+?)\\s+for\\s+([^.]+?)\\s+valid until\\s+([^.]+?))\\.\\s*Your new balance:\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*Financial Transaction ID:\\s*([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mDataBundle = pDataBundle.matcher(normalized)
        if (mDataBundle.find()) {
            val amountMinor = Money.parseToMinor(mDataBundle.group(1))
            val recipient = mDataBundle.group(2)?.trim()
            val parsedDate = SmsMessageClassifier.parseDateOrNull(mDataBundle.group(3))
            val bundleDesc = mDataBundle.group(5)?.trim() ?: mDataBundle.group(4)?.trim()
            val balanceMinor = Money.parseToMinor(mDataBundle.group(8))
            val txnId = cleanReference(mDataBundle.group(9))
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "MTN",
                    transactionType = "MERCHANT_PAYMENT",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = "Internet & Data Bundles",
                    amountMinor = amountMinor,
                    recipient = recipient,
                    merchantOrAgent = recipient,
                    description = bundleDesc,
                    balanceAfterMinor = balanceMinor,
                    transactionReference = txnId,
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 13. OTHER MOBILE MONEY PAYMENT
        val pOtherPayment = Pattern.compile(
            "(?:Yello[.,]?\\s*)?Payment of (?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*to\\s+([^.]+?)\\s*successful at\\s+([^.]+?)\\.?\\s*(?:Message:\\s*([^.]*?)\\.?\\s*)?(?:Fee\\s*:?\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*)?Your new balance:\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\.?\\s*Financial Transaction ID:\\s*([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mOtherPayment = pOtherPayment.matcher(normalized)
        if (mOtherPayment.find()) {
            val amountMinor = Money.parseToMinor(mOtherPayment.group(1))
            val recipient = mOtherPayment.group(2)?.trim()
            val parsedDate = SmsMessageClassifier.parseDateOrNull(mOtherPayment.group(3))
            val msg = mOtherPayment.group(4)?.trim()?.takeIf { it.isNotBlank() }
            val feeMinor = Money.parseToMinor(mOtherPayment.group(5))
            val balanceMinor = Money.parseToMinor(mOtherPayment.group(6))
            val txnId = cleanReference(mOtherPayment.group(7))
            val isData = recipient?.contains("data", ignoreCase = true) == true || msg?.contains("data", ignoreCase = true) == true
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "MTN",
                    transactionType = "MERCHANT_PAYMENT",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = if (isData) "Internet & Data Bundles" else "Merchant Payment",
                    amountMinor = amountMinor,
                    feeMinor = feeMinor,
                    recipient = recipient,
                    merchantOrAgent = recipient,
                    description = msg,
                    balanceAfterMinor = balanceMinor,
                    transactionReference = txnId,
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 0.97f
                )
            }
        }

        // 14. Hardened Fallback (ONLY when official Financial Transaction ID + confirmed action verb exist; never on "Yello" alone)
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
                    val txnIdPattern = Pattern.compile("Financial Transaction Id\\s*:\\s*([A-Za-z0-9._-]+)", Pattern.CASE_INSENSITIVE)
                    val txnIdMatcher = txnIdPattern.matcher(normalized)
                    val txnId = if (txnIdMatcher.find()) cleanReference(txnIdMatcher.group(1)) else null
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
                        provider = "MTN",
                        transactionType = txnType,
                        direction = if (isIncome) "CREDIT" else "DEBIT",
                        status = "SUCCESSFUL",
                        categoryName = catName,
                        amountMinor = amountMinor,
                        feeMinor = feeMinor,
                        balanceAfterMinor = balAfterMinor,
                        transactionReference = txnId,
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
