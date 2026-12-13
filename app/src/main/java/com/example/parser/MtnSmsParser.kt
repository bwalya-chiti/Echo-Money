package com.example.parser

import com.example.data.model.Money
import java.util.regex.Pattern

object MtnSmsParser {

    private fun cleanReference(raw: String?): String? = SmsMessageClassifier.cleanReference(raw)

    fun parse(smsBody: String, fallbackTimestamp: Long? = null): ParsedTransaction? {
        val normalized = SmsMessageClassifier.normalizeSms(smsBody)
        if (SmsMessageClassifier.isNonTransactionalMessage(null, normalized)) {
            return null
        }

        val fallbackTid = SmsMessageClassifier.extractTransactionReference(normalized)
        val fallbackBal = SmsMessageClassifier.extractOptionalBalanceMinor(normalized)
        val fallbackPrevBal = SmsMessageClassifier.extractPreviousBalanceMinor(normalized)
        val fallbackCharges = SmsMessageClassifier.extractChargeBreakdown(normalized)
        val fallbackFee = fallbackCharges.feeMinor
        val dateWithPrecision = SmsMessageClassifier.extractOptionalDateWithPrecision(normalized)
        val (resolvedDate, hasAnyDate) = SmsMessageClassifier.resolveTransactionDate(
            parsedFromSms = dateWithPrecision?.first,
            hasTimeInSms = dateWithPrecision?.second == true,
            tid = fallbackTid,
            fallbackTimestamp = fallbackTimestamp
        )
        val effectiveFallbackDate = resolvedDate

        val rawParsed = parseInternal(
            smsBody = smsBody,
            normalized = normalized,
            fallbackTid = fallbackTid,
            fallbackBal = fallbackBal,
            fallbackFee = fallbackFee,
            effectiveFallbackDate = effectiveFallbackDate,
            hasAnyDate = hasAnyDate
        ) ?: return null

        if (rawParsed.transactionType == "FAILED" || rawParsed.transactionType == "BALANCE_UPDATE") {
            return rawParsed.copy(previousBalanceMinor = rawParsed.previousBalanceMinor ?: fallbackPrevBal)
        }

        return rawParsed.copy(
            feeMinor = if (rawParsed.feeMinor > 0L) rawParsed.feeMinor else fallbackCharges.feeMinor,
            levyMinor = maxOf(rawParsed.levyMinor, fallbackCharges.levyMinor),
            interestMinor = maxOf(rawParsed.interestMinor, fallbackCharges.interestMinor),
            penaltyMinor = maxOf(rawParsed.penaltyMinor, fallbackCharges.penaltyMinor),
            otherChargesMinor = maxOf(rawParsed.otherChargesMinor, fallbackCharges.otherChargesMinor),
            previousBalanceMinor = rawParsed.previousBalanceMinor ?: fallbackPrevBal
        )
    }

    private fun parseInternal(
        smsBody: String,
        normalized: String,
        fallbackTid: String?,
        fallbackBal: Long?,
        fallbackFee: Long,
        effectiveFallbackDate: Long?,
        hasAnyDate: Boolean
    ): ParsedTransaction? {

        // 1. FAILED TRANSACTION
        val pFailed = Pattern.compile(
            "(?:Yello[.,]?\\s*)?transaction failed(?:\\.|,)?\\s*(.*?)(?:(?:Financial\\s+)?Transaction\\s+ID\\s*:\\s*([A-Za-z0-9._-]+))",
            Pattern.CASE_INSENSITIVE
        )
        val mFailed = pFailed.matcher(normalized)
        if (mFailed.find()) {
            val reason = mFailed.group(1)?.trim()?.trimEnd('.', ',') ?: "Transaction Failed"
            val txnId = cleanReference(mFailed.group(2)) ?: fallbackTid
            return ParsedTransaction(
                provider = "MTN",
                transactionType = "FAILED",
                direction = "NONE",
                status = "FAILED",
                categoryName = "Failed Transaction",
                amountMinor = 0L,
                description = reason,
                transactionReference = txnId,
                transactionDate = effectiveFallbackDate ?: System.currentTimeMillis(),
                hasExplicitDate = hasAnyDate,
                rawSms = smsBody,
                confidence = 1.0f
            )
        }

        // 2. BALANCE-ONLY UPDATE
        val pBalOnly = Pattern.compile(
            "(?:your\\s+)?(?:available\\s+|current\\s+|new\\s+)?(?:MTN\\s+)?(?:Mobile\\s+Money|MoMo)\\s+(?:account\\s+|wallet\\s+|available\\s+|current\\s+|new\\s+)?bal(?:ance)?\\s*(?:is(?:\\s+now)?|[:=-])\\s*(?:ZMW|ZMK|K)?\\s*([\\d,]+(?:\\.\\d+)?)\\s*(?:ZMW|ZMK|K)?",
            Pattern.CASE_INSENSITIVE
        )
        val mBalOnly = pBalOnly.matcher(normalized)
        if (mBalOnly.find() &&
            !normalized.contains("withdrawn", ignoreCase = true) &&
            !normalized.contains("payment", ignoreCase = true) &&
            !normalized.contains("paid", ignoreCase = true) &&
            !normalized.contains("received", ignoreCase = true) &&
            !normalized.contains("transferred", ignoreCase = true) &&
            !normalized.contains("sent", ignoreCase = true) &&
            !normalized.contains("deposit", ignoreCase = true) &&
            !normalized.contains("reversal", ignoreCase = true) &&
            !normalized.contains("reversed", ignoreCase = true) &&
            !normalized.contains("purchased", ignoreCase = true)
        ) {
            val balanceMinor = Money.parseToMinor(mBalOnly.group(1))
            return ParsedTransaction(
                provider = "MTN",
                transactionType = "BALANCE_UPDATE",
                direction = "NONE",
                status = "SUCCESSFUL",
                categoryName = "Balance Check",
                amountMinor = 0L,
                balanceAfterMinor = balanceMinor,
                transactionReference = fallbackTid,
                transactionDate = effectiveFallbackDate ?: System.currentTimeMillis(),
                hasExplicitDate = hasAnyDate,
                rawSms = smsBody,
                confidence = 1.0f
            )
        }

        // 2b. LOAN REPAYMENT ON MTN
        val pLoanRepay = Pattern.compile(
            "(?:Yello[.,]?\\s*)?(?:Your\\s+)?([A-Za-z0-9_]+)?\\s*loan repayment of\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*to\\s+([^.]+?)\\s+has been (?:processed|completed)",
            Pattern.CASE_INSENSITIVE
        )
        val mLoanRepay = pLoanRepay.matcher(normalized)
        if (mLoanRepay.find()) {
            val loanType = mLoanRepay.group(1)?.trim()
            val statedAmountMinor = Money.parseToMinor(mLoanRepay.group(2))
            val principalMatcher = Pattern.compile("Principal\\s*(?:Amount)?\\s*(?:is|of|[:=-])?\\s*(?:ZMW|ZMK|K)?\\s*([\\d,]+(?:\\.\\d+)?)", Pattern.CASE_INSENSITIVE).matcher(normalized)
            val explicitPrincipalMinor = if (principalMatcher.find()) Money.parseToMinor(principalMatcher.group(1)) else 0L
            val amountMinor = if (explicitPrincipalMinor > 0L) explicitPrincipalMinor else statedAmountMinor
            val lender = mLoanRepay.group(3)?.trim() ?: "Lender"
            val recipientLabel = if (!loanType.isNullOrBlank()) "$lender ($loanType Loan)" else lender
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "MTN",
                    transactionType = "LOAN_REPAYMENT",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = "Loan Repayment",
                    amountMinor = amountMinor,
                    feeMinor = fallbackFee,
                    recipient = recipientLabel,
                    merchantOrAgent = lender,
                    balanceAfterMinor = fallbackBal,
                    transactionReference = fallbackTid,
                    transactionDate = effectiveFallbackDate ?: System.currentTimeMillis(),
                    hasExplicitDate = hasAnyDate,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 3. MTN CASH WITHDRAWAL (Supports "at on <date>" and "at <Agent> on <date>")
        val pWithdrawnDirect = Pattern.compile(
            "You have withdrawn\\s+(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*from your mobile money account\\s+(?:(?:at\\s+on|at|on)\\s+|at\\s+(.+?)\\s+on\\s+)([\\d-]+\\s+[\\d:]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mWithdrawnDirect = pWithdrawnDirect.matcher(normalized)
        if (mWithdrawnDirect.find()) {
            val amountMinor = Money.parseToMinor(mWithdrawnDirect.group(1))
            val agent = mWithdrawnDirect.group(2)?.trim()?.takeIf { it.isNotBlank() }
            val parsedDate = SmsMessageClassifier.parseDateOrNull(mWithdrawnDirect.group(3)) ?: effectiveFallbackDate
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "MTN",
                    transactionType = "CASH_WITHDRAWAL",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = "Cash Withdrawal",
                    amountMinor = amountMinor,
                    feeMinor = fallbackFee,
                    recipient = agent?.let { "Agent: $it" } ?: "Cash Withdrawal",
                    merchantOrAgent = agent ?: "MTN MoMo Agent",
                    description = "Cash withdrawal from mobile money account",
                    balanceAfterMinor = fallbackBal,
                    transactionReference = fallbackTid,
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 1.0f
                )
            }
        }

        // 4. MTN CASH OUT WITH AGENT & FEE
        val pCashOut = Pattern.compile(
            "(?:Yello[.,]?\\s*)?(?:Cash Out|Withdrawal) of (?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*(?:from|at)\\s+([^.]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mCashOut = pCashOut.matcher(normalized)
        if (mCashOut.find()) {
            val amountMinor = Money.parseToMinor(mCashOut.group(1))
            val agent = mCashOut.group(2)?.trim()?.replace(Regex("\\s+on\\s+\\d.*$", RegexOption.IGNORE_CASE), "")?.trim()
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "MTN",
                    transactionType = "CASH_WITHDRAWAL",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = "Cash Withdrawal",
                    amountMinor = amountMinor,
                    feeMinor = fallbackFee,
                    recipient = "Agent: $agent",
                    merchantOrAgent = agent,
                    balanceAfterMinor = fallbackBal,
                    transactionReference = fallbackTid,
                    transactionDate = effectiveFallbackDate ?: System.currentTimeMillis(),
                    hasExplicitDate = hasAnyDate,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 5. MTN CASH DEPOSIT
        val pCashDeposit = Pattern.compile(
            "(?:Yello[.,]?\\s*)?(?:Cash Deposit|Deposit) of (?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*(?:from|by|at)\\s+([^.]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mCashDeposit = pCashDeposit.matcher(normalized)
        if (mCashDeposit.find()) {
            val amountMinor = Money.parseToMinor(mCashDeposit.group(1))
            val agent = mCashDeposit.group(2)?.trim()?.replace(Regex("\\s+on\\s+\\d.*$", RegexOption.IGNORE_CASE), "")?.trim() ?: "MTN Agent"
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "MTN",
                    transactionType = "CASH_DEPOSIT",
                    direction = "CREDIT",
                    status = "SUCCESSFUL",
                    categoryName = "Cash Deposit",
                    amountMinor = amountMinor,
                    feeMinor = fallbackFee,
                    sender = "Agent: $agent",
                    merchantOrAgent = agent,
                    balanceAfterMinor = fallbackBal,
                    transactionReference = fallbackTid,
                    transactionDate = effectiveFallbackDate ?: System.currentTimeMillis(),
                    hasExplicitDate = hasAnyDate,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 6. REVERSAL (Format A: "Yello, transaction <TID> of ZMW <AMOUNT> has been reversed...")
        val pReversalA = Pattern.compile(
            "(?:Yello[.,]?\\s*)?transaction\\s+([A-Za-z0-9._-]+)\\s+of (?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*has been reversed",
            Pattern.CASE_INSENSITIVE
        )
        val mReversalA = pReversalA.matcher(normalized)
        if (mReversalA.find()) {
            val origTid = cleanReference(mReversalA.group(1))
            val amountMinor = Money.parseToMinor(mReversalA.group(2))
            val reversalTid = SmsMessageClassifier.extractLastTransactionReference(normalized)?.takeIf { it != origTid }
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "MTN",
                    transactionType = "REVERSAL",
                    direction = "CREDIT",
                    status = "SUCCESSFUL",
                    categoryName = "Reversal & Refund",
                    amountMinor = amountMinor,
                    balanceAfterMinor = fallbackBal,
                    transactionReference = reversalTid,
                    originalTransactionReference = origTid,
                    transactionDate = effectiveFallbackDate ?: System.currentTimeMillis(),
                    hasExplicitDate = hasAnyDate,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 7. REVERSAL (Format B: "Yello. Reversal of ZMW 80.00 for transaction 10979102834 has been completed...")
        val pReversalB = Pattern.compile(
            "(?:Yello[.,]?\\s*)?Reversal of\\s+(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*for transaction\\s+([A-Za-z0-9._-]+)\\s+has been completed",
            Pattern.CASE_INSENSITIVE
        )
        val mReversalB = pReversalB.matcher(normalized)
        if (mReversalB.find()) {
            val amountMinor = Money.parseToMinor(mReversalB.group(1))
            val origTid = cleanReference(mReversalB.group(2))
            val reversalTid = SmsMessageClassifier.extractLastTransactionReference(normalized)?.takeIf { it != origTid }
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "MTN",
                    transactionType = "REVERSAL",
                    direction = "CREDIT",
                    status = "SUCCESSFUL",
                    categoryName = "Reversal & Refund",
                    amountMinor = amountMinor,
                    balanceAfterMinor = fallbackBal,
                    transactionReference = reversalTid,
                    originalTransactionReference = origTid,
                    transactionDate = effectiveFallbackDate ?: System.currentTimeMillis(),
                    hasExplicitDate = hasAnyDate,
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
            val parsedDate = SmsMessageClassifier.parseDateOrNull(mReceivedDetailed.group(3)) ?: effectiveFallbackDate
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
                    balanceAfterMinor = fallbackBal,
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
            val parsedDate = SmsMessageClassifier.parseDateOrNull(mReceivedGeneric.group(2)) ?: effectiveFallbackDate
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
                    balanceAfterMinor = fallbackBal,
                    transactionReference = txnId,
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 0.98f,
                    isPotentialInternalTransfer = true
                )
            }
        }

        // 10. GENERAL MTN INCOMING TRANSFER (P2P & Bank-to-Wallet, order-independent Balance & TID)
        val pReceivedGeneral = Pattern.compile(
            "(?:Yello[.,]?\\s*)?You have received\\s+(?:ZMW|ZMK|K)?\\s*([\\d,.]+)\\s*(?:ZMW|ZMK|K)?\\s*from\\s+(.+?)(?:\\s+on your mobile money account(?:\\s+(?:at|on)\\s+([0-9T:. -]+?))?)?(?:\\.|\\s+(?:Your\\s+(?:new|available|current|bal)|New\\s+bal|Avail(?:able)?\\s+bal|Avl\\.?\\s*bal|Curr(?:ent)?\\s+bal|Closing\\s+bal|Account\\s+bal|Wallet\\s+bal|MoMo\\s+bal|Balance|Bal\\b|Financial Transaction|Transaction))",
            Pattern.CASE_INSENSITIVE
        )
        val mReceivedGeneral = pReceivedGeneral.matcher(normalized)
        if (mReceivedGeneral.find()) {
            val amountMinor = Money.parseToMinor(mReceivedGeneral.group(1))
            val (sender, inlineDate) = SmsMessageClassifier.splitTrailingDate(mReceivedGeneral.group(2))
            val parsedDate = SmsMessageClassifier.parseDateOrNull(mReceivedGeneral.group(3)) ?: inlineDate ?: effectiveFallbackDate
            val isBankToWallet = sender.contains("bank", ignoreCase = true)
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "MTN",
                    transactionType = "INCOMING_TRANSFER",
                    direction = "CREDIT",
                    status = "SUCCESSFUL",
                    categoryName = if (isBankToWallet) "Bank to Wallet" else "Received Money",
                    amountMinor = amountMinor,
                    sender = sender,
                    balanceAfterMinor = fallbackBal,
                    transactionReference = fallbackTid,
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 0.98f
                )
            }
        }

        // 11. P2P & WALLET-TO-BANK OUTGOING TRANSFER (supports optional date & fee in any order)
        val pTransferOut = Pattern.compile(
            "(?:Yello[.,]?\\s*)?(?:You have (?:transferred|sent)|Transfer of)\\s+(?:ZMW|ZMK|K)?\\s*([\\d,.]+)\\s*(?:ZMW|ZMK|K)?\\s*to\\s+(.+?)(?:\\.|\\s+(?:Fee|Charge|Your\\s+(?:new|available|current|bal)|New\\s+bal|Avail(?:able)?\\s+bal|Avl\\.?\\s*bal|Curr(?:ent)?\\s+bal|Closing\\s+bal|Account\\s+bal|Wallet\\s+bal|MoMo\\s+bal|Balance|Bal\\b|Financial Transaction|Transaction))",
            Pattern.CASE_INSENSITIVE
        )
        val mTransferOut = pTransferOut.matcher(normalized)
        if (mTransferOut.find()) {
            val amountMinor = Money.parseToMinor(mTransferOut.group(1))
            val (cleanTarget, inlineDate) = SmsMessageClassifier.splitTrailingDate(mTransferOut.group(2))
            val recipient = cleanTarget.replace(Regex("\\s+(?:successful|completed)$", RegexOption.IGNORE_CASE), "").trim()
            val parsedDate = inlineDate ?: effectiveFallbackDate
            val isBankTransfer = recipient.contains("bank", ignoreCase = true) ||
                recipient.contains("zanaco", ignoreCase = true) ||
                recipient.contains("fnb", ignoreCase = true) ||
                recipient.contains("stanbic", ignoreCase = true) ||
                recipient.contains("absa", ignoreCase = true)
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "MTN",
                    transactionType = "OUTGOING_TRANSFER",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = if (isBankTransfer) "Wallet to Bank" else "Person-to-Person Transfer",
                    amountMinor = amountMinor,
                    feeMinor = fallbackFee,
                    recipient = recipient,
                    merchantOrAgent = if (isBankTransfer) recipient else null,
                    balanceAfterMinor = fallbackBal,
                    transactionReference = fallbackTid,
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 12. AIRTIME / DATA BUNDLE SELF PURCHASE ("Yello, you have purchased airtime/data of ZMW 20.00 for 0966...")
        val pAirtimePurchase = Pattern.compile(
            "(?:Yello[.,]?\\s*)?you have (?:successfully )?purchased\\s+(?:(airtime|data|bundle)\\s+of\\s+)?(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?(?:\\s+(?:of\\s+)?([A-Za-z0-9 /]+?))?(?:\\s+for\\s+([0-9+]+))?(?:\\.|\\s+(?:on|at|Fee|Your new balance|New balance|Financial Transaction))",
            Pattern.CASE_INSENSITIVE
        )
        val mAirtimePurchase = pAirtimePurchase.matcher(normalized)
        if (mAirtimePurchase.find()) {
            val kind = (mAirtimePurchase.group(1) ?: mAirtimePurchase.group(3) ?: "Airtime").trim()
            val amountMinor = Money.parseToMinor(mAirtimePurchase.group(2))
            val targetNumber = mAirtimePurchase.group(4)?.trim()
            val catName = SmsMessageClassifier.categorizeMerchantOrDescription(kind, normalized, "Airtime")
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "MTN",
                    transactionType = "MERCHANT_PAYMENT",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = catName,
                    amountMinor = amountMinor,
                    feeMinor = fallbackFee,
                    recipient = targetNumber?.let { "MTN $kind ($it)" } ?: "MTN $kind",
                    merchantOrAgent = "MTN $kind",
                    description = targetNumber?.let { "For $it" },
                    balanceAfterMinor = fallbackBal,
                    transactionReference = fallbackTid,
                    transactionDate = effectiveFallbackDate ?: System.currentTimeMillis(),
                    hasExplicitDate = hasAnyDate,
                    rawSms = smsBody,
                    confidence = 0.98f
                )
            }
        }

        // 13. DATA BUNDLE PAYMENT VIA MOBILE MONEY
        val pDataBundle = Pattern.compile(
            "(?:Yello[.,]?\\s*)?Payment of (?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*to\\s+([^.]+?)\\s*(?:successful|completed) at\\s+([\\d-]+\\s+[\\d:]+)\\.?\\s*Message:\\s*([^.]+?purchased\\s+([^.]+?)\\s+for\\s+([^.]+?)\\s+valid until\\s+([^.]+?))\\.",
            Pattern.CASE_INSENSITIVE
        )
        val mDataBundle = pDataBundle.matcher(normalized)
        if (mDataBundle.find()) {
            val amountMinor = Money.parseToMinor(mDataBundle.group(1))
            val recipient = mDataBundle.group(2)?.trim()
            val parsedDate = SmsMessageClassifier.parseDateOrNull(mDataBundle.group(3)) ?: effectiveFallbackDate
            val bundleDesc = mDataBundle.group(5)?.trim() ?: mDataBundle.group(4)?.trim()
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "MTN",
                    transactionType = "MERCHANT_PAYMENT",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = "Internet & Data Bundles",
                    amountMinor = amountMinor,
                    feeMinor = fallbackFee,
                    recipient = recipient,
                    merchantOrAgent = recipient,
                    description = bundleDesc,
                    balanceAfterMinor = fallbackBal,
                    transactionReference = fallbackTid,
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 14. MERCHANT / BILL PAYMENT ("You have paid ..." or "Payment of ... to ... successful/completed")
        val pMerchantOrBill = Pattern.compile(
            "(?:Yello[.,]?\\s*)?(?:You have paid\\s+(?:ZMW|ZMK|K)?\\s*([\\d,.]+)\\s*(?:ZMW|ZMK|K)?\\s*to\\s+(.+?)|Payment of\\s+(?:ZMW|ZMK|K)?\\s*([\\d,.]+)\\s*(?:ZMW|ZMK|K)?\\s*to\\s+(.+?)\\s+(?:successful|completed))(?:\\.|\\s+(?:Message|Token|Fee|Charge|Your\\s+(?:new|available|current|bal)|New\\s+bal|Avail(?:able)?\\s+bal|Avl\\.?\\s*bal|Curr(?:ent)?\\s+bal|Closing\\s+bal|Account\\s+bal|Wallet\\s+bal|MoMo\\s+bal|Balance|Bal\\b|Financial Transaction|Transaction))",
            Pattern.CASE_INSENSITIVE
        )
        val mMerchantOrBill = pMerchantOrBill.matcher(normalized)
        if (mMerchantOrBill.find()) {
            val amountMinor = Money.parseToMinor(mMerchantOrBill.group(1) ?: mMerchantOrBill.group(3))
            val (recipient, inlineDate) = SmsMessageClassifier.splitTrailingDate(mMerchantOrBill.group(2) ?: mMerchantOrBill.group(4))
            val parsedDate = inlineDate ?: effectiveFallbackDate
            val msgMatcher = Pattern.compile("Message:\\s*([^.]+)", Pattern.CASE_INSENSITIVE).matcher(normalized)
            val msg = if (msgMatcher.find()) msgMatcher.group(1)?.trim()?.takeIf { it.isNotBlank() } else null
            val tokenMatcher = Pattern.compile("Token:\\s*([A-Za-z0-9-]+)", Pattern.CASE_INSENSITIVE).matcher(normalized)
            val token = if (tokenMatcher.find()) "Token: ${tokenMatcher.group(1)?.trim()}" else null
            val desc = token ?: msg
            val catName = SmsMessageClassifier.categorizeMerchantOrDescription(recipient, desc)
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "MTN",
                    transactionType = "MERCHANT_PAYMENT",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = catName,
                    amountMinor = amountMinor,
                    feeMinor = fallbackFee,
                    recipient = recipient,
                    merchantOrAgent = recipient,
                    description = desc,
                    balanceAfterMinor = fallbackBal,
                    transactionReference = fallbackTid,
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 0.98f
                )
            }
        }

        // 15. Hardened Fallback (ONLY when official Financial Transaction ID + confirmed action verb exist; never on "Yello" alone)
        if (SmsMessageClassifier.hasConfirmedFallbackSignal(normalized)) {
            val amountPattern = Pattern.compile("(?:ZMW|ZMK|K)\\s*(\\d[\\d,]*(?:\\.\\d+)?)|(\\d[\\d,]*(?:\\.\\d+)?)\\s*(?:ZMW|ZMK|K)", Pattern.CASE_INSENSITIVE)
            val amtMatcher = amountPattern.matcher(normalized)
            if (amtMatcher.find()) {
                val amtStr = amtMatcher.group(1) ?: amtMatcher.group(2)
                val amountMinor = Money.parseToMinor(amtStr)
                if (amountMinor > 0L) {
                    val isReversal = normalized.contains("reversal", ignoreCase = true) || normalized.contains("reversed", ignoreCase = true)
                    val isDebitReversal = isReversal && normalized.contains("debited", ignoreCase = true)
                    val isDeposit = normalized.contains("cash deposit", ignoreCase = true) || normalized.contains("deposit of", ignoreCase = true)
                    val isWithdrawal = normalized.contains("withdrawn", ignoreCase = true) || normalized.contains("cash out", ignoreCase = true)
                    val isIncome = (!isDebitReversal && isReversal) || isDeposit || normalized.contains("received", ignoreCase = true) || normalized.contains("credited", ignoreCase = true)
                    val isPayment = normalized.contains("payment", ignoreCase = true) || normalized.contains("paid", ignoreCase = true) || normalized.contains("purchased", ignoreCase = true)
                    val txnType = when {
                        isReversal -> "REVERSAL"
                        isDeposit -> "CASH_DEPOSIT"
                        isWithdrawal -> "CASH_WITHDRAWAL"
                        isIncome -> "INCOMING_TRANSFER"
                        isPayment -> "MERCHANT_PAYMENT"
                        else -> "OUTGOING_TRANSFER"
                    }
                    val catName = when (txnType) {
                        "REVERSAL" -> "Reversal & Refund"
                        "CASH_DEPOSIT" -> "Cash Deposit"
                        "CASH_WITHDRAWAL" -> "Cash Withdrawal"
                        "INCOMING_TRANSFER" -> "Received Money"
                        "MERCHANT_PAYMENT" -> SmsMessageClassifier.categorizeMerchantOrDescription(null, normalized, "Merchant Payment")
                        else -> "General Expense"
                    }
                    val needsManualReview = fallbackTid.isNullOrBlank()
                    return ParsedTransaction(
                        provider = "MTN",
                        transactionType = txnType,
                        direction = if (isIncome) "CREDIT" else "DEBIT",
                        status = "SUCCESSFUL",
                        categoryName = catName,
                        amountMinor = amountMinor,
                        feeMinor = fallbackFee,
                        balanceAfterMinor = fallbackBal,
                        transactionReference = fallbackTid,
                        transactionDate = effectiveFallbackDate ?: System.currentTimeMillis(),
                        hasExplicitDate = hasAnyDate,
                        rawSms = smsBody,
                        confidence = 0.85f,
                        requiresReview = needsManualReview,
                        reviewReason = if (needsManualReview) "Matched via fallback pattern" else null
                    )
                }
            }
        }

        return null
    }
}
