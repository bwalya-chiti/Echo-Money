package com.example.parser

import com.example.data.model.Money
import java.util.regex.Pattern

object AirtelSmsParser {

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
            "(?:Dear Customer,?\\s*)?(?:TXN Failed with TID|Transaction failed(?:.*?TID)?)\\s*:?\\s*([A-Za-z0-9_-]+(?:\\.(?=[A-Za-z0-9_-]*\\d)[A-Za-z0-9_-]+)*)[,.]?\\s*(Balance not available[^.]*|[^.]+)?",
            Pattern.CASE_INSENSITIVE
        )
        val mFailed = pFailed.matcher(normalized)
        if (mFailed.find()) {
            val tid = cleanReference(mFailed.group(1)) ?: fallbackTid
            val reason = mFailed.group(2)?.trim()?.takeIf { it.isNotBlank() } ?: "Transaction Failed"
            return ParsedTransaction(
                provider = "AIRTEL",
                transactionType = "FAILED",
                direction = "NONE",
                status = "FAILED",
                categoryName = "Failed Transaction",
                amountMinor = 0L,
                description = reason,
                transactionReference = tid,
                transactionDate = effectiveFallbackDate ?: System.currentTimeMillis(),
                hasExplicitDate = hasAnyDate,
                rawSms = smsBody,
                confidence = 1.0f
            )
        }

        // 2. LOAN PROCEEDS / NASOVA LOAN FROM FIKILIZA
        val pLoan = Pattern.compile(
            "(?:Dear customer\\s+)?you have been credited with a\\s+([A-Za-z0-9_]+)?\\s*loan of\\s*(?:ZMW|ZMK|K)?\\s*([\\d,.]+)\\s*(?:ZMW|ZMK|K)?\\s*from\\s+([^.]+?)\\.?\\s*New\\s+bal(?:ance)?\\s*(?:is\\s*)?:?\\s*(?:ZMW|ZMK|K)?\\s*([\\d,]+(?:\\.\\d+)?)\\s*(?:ZMW|ZMK|K)?\\.?\\s*Txn\\.?\\s*Id:\\s*([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mLoan = pLoan.matcher(normalized)
        if (mLoan.find()) {
            val loanType = mLoan.group(1)?.trim() ?: "NaSova"
            val amountMinor = Money.parseToMinor(mLoan.group(2))
            val lender = mLoan.group(3)?.trim() ?: "FIKILIZA"
            val balanceMinor = mLoan.group(4)?.takeIf { it.isNotBlank() }?.let { Money.parseToMinor(it) } ?: fallbackBal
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
                    transactionDate = effectiveFallbackDate ?: System.currentTimeMillis(),
                    hasExplicitDate = hasAnyDate,
                    rawSms = smsBody,
                    confidence = 1.0f
                )
            }
        }

        // 3. LOAN REPAYMENT AUTO-DEDUCTION / MANUAL REPAYMENT
        val pLoanRepay = Pattern.compile(
            "(?:Your\\s+)?([A-Za-z0-9_]+)?\\s*loan repayment of\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*to\\s+([^.]+?)\\s+has been (?:processed|completed)",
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
                    provider = "AIRTEL",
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

        // 4. REVERSAL / REFUND (Format A: "Reversal of transaction X has been completed...")
        val pReversalA = Pattern.compile(
            "Reversal of transaction\\s+([A-Za-z0-9._-]+)\\s+has been completed\\.?\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*has been credited back",
            Pattern.CASE_INSENSITIVE
        )
        val mReversalA = pReversalA.matcher(normalized)
        if (mReversalA.find()) {
            val origTid = cleanReference(mReversalA.group(1))
            val amountMinor = Money.parseToMinor(mReversalA.group(2))
            val reversalTid = SmsMessageClassifier.extractLastTransactionReference(normalized)?.takeIf { it != origTid }
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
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

        // 5. REVERSAL / REFUND (Format B: "Reversal of ZMW 100.00 for TID X completed...")
        val pReversalB = Pattern.compile(
            "Reversal of\\s+(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*for\\s+(?:TID|transaction)\\s*:?\\s*([A-Za-z0-9._-]+)\\s+(?:has been )?completed",
            Pattern.CASE_INSENSITIVE
        )
        val mReversalB = pReversalB.matcher(normalized)
        if (mReversalB.find()) {
            val amountMinor = Money.parseToMinor(mReversalB.group(1))
            val origTid = cleanReference(mReversalB.group(2))
            val reversalTid = SmsMessageClassifier.extractLastTransactionReference(normalized)?.takeIf { it != origTid }
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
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

        // 6. BANK TO WALLET & WALLET TO BANK TRANSFERS
        val pBankToWallet = Pattern.compile(
            "Bank[- ]to[- ]Wallet transfer of\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*from\\s+([^.]+?)\\s+(?:successful|completed)",
            Pattern.CASE_INSENSITIVE
        )
        val mBankToWallet = pBankToWallet.matcher(normalized)
        if (mBankToWallet.find()) {
            val amountMinor = Money.parseToMinor(mBankToWallet.group(1))
            val bank = mBankToWallet.group(2)?.trim() ?: "Bank"
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
                    transactionType = "INCOMING_TRANSFER",
                    direction = "CREDIT",
                    status = "SUCCESSFUL",
                    categoryName = "Bank to Wallet",
                    amountMinor = amountMinor,
                    feeMinor = fallbackFee,
                    sender = bank,
                    merchantOrAgent = bank,
                    balanceAfterMinor = fallbackBal,
                    transactionReference = fallbackTid,
                    transactionDate = effectiveFallbackDate ?: System.currentTimeMillis(),
                    hasExplicitDate = hasAnyDate,
                    rawSms = smsBody,
                    confidence = 0.98f
                )
            }
        }

        val pWalletToBank = Pattern.compile(
            "Wallet[- ]to[- ]Bank transfer of\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*to\\s+([^.]+?)\\s+(?:successful|completed)",
            Pattern.CASE_INSENSITIVE
        )
        val mWalletToBank = pWalletToBank.matcher(normalized)
        if (mWalletToBank.find()) {
            val amountMinor = Money.parseToMinor(mWalletToBank.group(1))
            val bank = mWalletToBank.group(2)?.trim() ?: "Bank"
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
                    transactionType = "OUTGOING_TRANSFER",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = "Wallet to Bank",
                    amountMinor = amountMinor,
                    feeMinor = fallbackFee,
                    recipient = bank,
                    merchantOrAgent = bank,
                    balanceAfterMinor = fallbackBal,
                    transactionReference = fallbackTid,
                    transactionDate = effectiveFallbackDate ?: System.currentTimeMillis(),
                    hasExplicitDate = hasAnyDate,
                    rawSms = smsBody,
                    confidence = 0.98f
                )
            }
        }

        // 7. AIRTIME & DATA BUNDLE PURCHASE
        val pPurchasedAirtimeOrBundle = Pattern.compile(
            "(?:You have (?:successfully )?(?:purchased|bought)\\s+(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s+([^.]+?)(?:\\s+for\\s+([0-9+]+))?(?:\\s+successful)?|(?:Airtime|Bundle|Data)\\s+purchase of\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*(?:\\(([^)]+)\\))?(?:\\s+for\\s+([0-9+]+))?\\s+(?:successful|completed))",
            Pattern.CASE_INSENSITIVE
        )
        val mPurchase = pPurchasedAirtimeOrBundle.matcher(normalized)
        if (mPurchase.find()) {
            val amtStr = mPurchase.group(1) ?: mPurchase.group(4)
            val amountMinor = Money.parseToMinor(amtStr)
            val itemDesc = (mPurchase.group(2) ?: mPurchase.group(5) ?: if (normalized.contains("bundle", ignoreCase = true) || normalized.contains("data", ignoreCase = true)) "Data Bundle" else "Airtel Airtime").trim()
            val targetNumber = (mPurchase.group(3) ?: mPurchase.group(6))?.trim()
            val catName = SmsMessageClassifier.categorizeMerchantOrDescription(itemDesc, normalized, "Airtime")
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
                    transactionType = "MERCHANT_PAYMENT",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = catName,
                    amountMinor = amountMinor,
                    feeMinor = fallbackFee,
                    recipient = targetNumber?.let { "$itemDesc ($it)" } ?: itemDesc,
                    merchantOrAgent = itemDesc,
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

        // 8. CASH DEPOSIT (AGENT BOOTH DEPOSIT)
        val pCashDeposit = Pattern.compile(
            "Cash deposit of\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*(?:by|at|from)\\s+(?:Agent\\s+)?(.+?)(?:\\s+on\\s+([\\d/:-]+\\s+[\\d:]+|\\d{2}-\\w+-\\d{4}))?\\.?\\s*(?:TID|Txn\\.?\\s*ID|New balance|Balance|Bal)",
            Pattern.CASE_INSENSITIVE
        )
        val mCashDeposit = pCashDeposit.matcher(normalized)
        if (mCashDeposit.find()) {
            val amountMinor = Money.parseToMinor(mCashDeposit.group(1))
            val agent = mCashDeposit.group(2)?.trim() ?: "Agent"
            val parsedDate = SmsMessageClassifier.parseDateOrNull(mCashDeposit.group(3)) ?: effectiveFallbackDate
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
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
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 9. PAYMENT TO NFS SETTLEMENT TILL
        val pNfsTill = Pattern.compile(
            "Payment of (?:ZMW|ZMK|K)?\\s*([\\d,.]+)\\s*(?:ZMW|ZMK|K)?\\s*Till Number\\s+([^.]+?)\\.?\\s*(?:Airtel\\s+Money|New|Available)?\\s*bal(?:ance)?\\s*(?:is\\s*)?:?\\s*(?:ZMW|ZMK|K)?\\s*([\\d,]+(?:\\.\\d+)?)\\s*(?:ZMW|ZMK|K)?\\.?\\s*TID\\s*:\\s*([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mNfsTill = pNfsTill.matcher(normalized)
        if (mNfsTill.find()) {
            val amountMinor = Money.parseToMinor(mNfsTill.group(1))
            val recipient = mNfsTill.group(2)?.trim()
            val balanceMinor = mNfsTill.group(3)?.takeIf { it.isNotBlank() }?.let { Money.parseToMinor(it) } ?: fallbackBal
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
                    feeMinor = fallbackFee,
                    recipient = recipient,
                    merchantOrAgent = recipient,
                    balanceAfterMinor = balanceMinor,
                    transactionReference = tid,
                    transactionDate = effectiveFallbackDate ?: System.currentTimeMillis(),
                    hasExplicitDate = hasAnyDate,
                    rawSms = smsBody,
                    confidence = 0.98f,
                    isPotentialInternalTransfer = isNfs
                )
            }
        }

        // 10. PAYMENT TO UTILITY / MERCHANT WITH SUCCESSFUL & OPTIONAL TOKEN / FEE
        val pPaymentSuccessful = Pattern.compile(
            "Payment of\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?\\s*to\\s+([^.]+?)\\s+(?:successful|completed)\\b",
            Pattern.CASE_INSENSITIVE
        )
        val mPaymentSuccessful = pPaymentSuccessful.matcher(normalized)
        if (mPaymentSuccessful.find()) {
            val amountMinor = Money.parseToMinor(mPaymentSuccessful.group(1))
            val merchant = mPaymentSuccessful.group(2)?.trim() ?: "Merchant"
            val tokenMatcher = Pattern.compile("Token:\\s*([A-Za-z0-9-]+)", Pattern.CASE_INSENSITIVE).matcher(normalized)
            val token = if (tokenMatcher.find()) tokenMatcher.group(1)?.trim() else null
            val category = SmsMessageClassifier.categorizeMerchantOrDescription(merchant, token)
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
                    transactionType = "MERCHANT_PAYMENT",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = category,
                    amountMinor = amountMinor,
                    feeMinor = fallbackFee,
                    recipient = merchant,
                    merchantOrAgent = merchant,
                    description = token?.let { "Token: $it" },
                    balanceAfterMinor = fallbackBal,
                    transactionReference = fallbackTid,
                    transactionDate = effectiveFallbackDate ?: System.currentTimeMillis(),
                    hasExplicitDate = hasAnyDate,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 11. MERCHANT PAYMENT ("PAID ZMW 10.00 to ... Charge ... TID ... Bal ... Date: ...")
        val pMerchant = Pattern.compile(
            "PAID (?:ZMW|ZMK|K)?\\s*([\\d,.]+)\\s*(?:ZMW|ZMK|K)?\\s*to\\s+([^,]+?)\\s+(?:Charge|Fee)\\s*(?:is|of|[:=-])?\\s*(?:ZMW|ZMK|K)?\\s*([\\d,.]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mMerchant = pMerchant.matcher(normalized)
        if (mMerchant.find()) {
            val amountMinor = Money.parseToMinor(mMerchant.group(1))
            val merchant = mMerchant.group(2)?.trim()
            val feeMinor = Money.parseToMinor(mMerchant.group(3)).let { if (it > 0L) it else fallbackFee }
            val category = SmsMessageClassifier.categorizeMerchantOrDescription(merchant, normalized)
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
                    balanceAfterMinor = fallbackBal,
                    transactionReference = fallbackTid,
                    transactionDate = effectiveFallbackDate ?: System.currentTimeMillis(),
                    hasExplicitDate = hasAnyDate,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 12. MONEY SENT (Format A: "You have sent Money to <name> on <date/phone>. Amount K145...")
        val pSentMoney = Pattern.compile(
            "You have sent Money to\\s+([^.]+?)\\s+on\\s+([^.]+?)\\.?\\s*Amount\\s*(?:ZMW|K)?\\s*([\\d,.]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mSentMoney = pSentMoney.matcher(normalized)
        if (mSentMoney.find()) {
            val recipient = mSentMoney.group(1)?.trim()
            val dateOrPhone = mSentMoney.group(2)?.trim()
            val amountMinor = Money.parseToMinor(mSentMoney.group(3))
            val isPhone = dateOrPhone?.matches(Regex("^[0-9+ ]+$")) == true
            val parsedDate = if (isPhone) effectiveFallbackDate else (SmsMessageClassifier.parseDateOrNull(dateOrPhone) ?: effectiveFallbackDate)
            val fullRecipient = if (isPhone) "$recipient ($dateOrPhone)" else recipient
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
                    transactionType = "OUTGOING_TRANSFER",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = "Person-to-Person Transfer",
                    amountMinor = amountMinor,
                    feeMinor = fallbackFee,
                    recipient = fullRecipient,
                    balanceAfterMinor = fallbackBal,
                    transactionReference = fallbackTid,
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 13. MONEY SENT / TRANSFERRED WITH INLINE AMOUNT ("You have sent/transferred ZMW 150.00 to Mutale Banda (0977...) [on Date]...")
        val pSentDirect = Pattern.compile(
            "You have (?:sent|transferred)\\s+(?:ZMW|ZMK|K)?\\s*([\\d,.]+)\\s*(?:ZMW|ZMK|K)?\\s*to\\s+(.+?)(?:\\.|\\s+(?:Fee|Charge|New\\s+bal|Avail(?:able)?\\s+bal|Avl\\.?\\s*bal|Curr(?:ent)?\\s+bal|Closing\\s+bal|Account\\s+bal|Wallet\\s+bal|Your\\s+(?:new|available|current|bal)|Bal(?:ance)?|TID|Txn))",
            Pattern.CASE_INSENSITIVE
        )
        val mSentDirect = pSentDirect.matcher(normalized)
        if (mSentDirect.find()) {
            val amountMinor = Money.parseToMinor(mSentDirect.group(1))
            val (recipient, inlineDate) = SmsMessageClassifier.splitTrailingDate(mSentDirect.group(2))
            val parsedDate = inlineDate ?: effectiveFallbackDate
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
                    transactionType = "OUTGOING_TRANSFER",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = "Person-to-Person Transfer",
                    amountMinor = amountMinor,
                    feeMinor = fallbackFee,
                    recipient = recipient,
                    balanceAfterMinor = fallbackBal,
                    transactionReference = fallbackTid,
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 14. ALTERNATIVE MONEY SENT ("Money sent to X on Date. Amount ZMW Y...")
        val pAltSent = Pattern.compile(
            "Money sent to\\s+([^.]+?)\\s+on\\s+([^.]+?)\\.?\\s*Amount\\s*(?:ZMW|K)?\\s*([\\d,.]+)",
            Pattern.CASE_INSENSITIVE
        )
        val mAltSent = pAltSent.matcher(normalized)
        if (mAltSent.find()) {
            val recipient = mAltSent.group(1)?.trim()
            val dateStr = mAltSent.group(2)?.trim()
            val amountMinor = Money.parseToMinor(mAltSent.group(3))
            val parsedDate = SmsMessageClassifier.parseDateOrNull(dateStr) ?: effectiveFallbackDate
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
                    transactionType = "OUTGOING_TRANSFER",
                    direction = "DEBIT",
                    status = "SUCCESSFUL",
                    categoryName = "Person-to-Person Transfer",
                    amountMinor = amountMinor,
                    feeMinor = fallbackFee,
                    recipient = recipient,
                    balanceAfterMinor = fallbackBal,
                    transactionReference = fallbackTid,
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 0.98f
                )
            }
        }

        // 15. MONEY RECEIVED (Format A: "...Dial *115# to check your new Bal. TID: ...")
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
                    balanceAfterMinor = fallbackBal,
                    transactionReference = tid,
                    transactionDate = effectiveFallbackDate ?: System.currentTimeMillis(),
                    hasExplicitDate = hasAnyDate,
                    rawSms = smsBody,
                    confidence = 0.98f
                )
            }
        }

        // 16. MONEY RECEIVED (Format B: Order-independent Balance, TID & Date)
        val pReceivedB = Pattern.compile(
            "You have received\\s*(?:ZMW|ZMK|K)?\\s*([\\d,.]+)\\s*(?:ZMW|ZMK|K)?\\s*from\\s+(.+?)(?:\\.|\\s+(?:TID|Txn\\.?\\s*ID|Your\\s+(?:new|available|current|bal)|New\\s+bal|Avail(?:able)?\\s+bal|Avl\\.?\\s*bal|Curr(?:ent)?\\s+bal|Closing\\s+bal|Account\\s+bal|Wallet\\s+bal|Balance|Bal))",
            Pattern.CASE_INSENSITIVE
        )
        val mReceivedB = pReceivedB.matcher(normalized)
        if (mReceivedB.find()) {
            val amountMinor = Money.parseToMinor(mReceivedB.group(1))
            val (sender, inlineDate) = SmsMessageClassifier.splitTrailingDate(mReceivedB.group(2))
            val parsedDate = inlineDate ?: effectiveFallbackDate
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
                    transactionType = "INCOMING_TRANSFER",
                    direction = "CREDIT",
                    status = "SUCCESSFUL",
                    categoryName = "Received Money",
                    amountMinor = amountMinor,
                    sender = sender,
                    balanceAfterMinor = fallbackBal,
                    transactionReference = fallbackTid,
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 17. CASH WITHDRAWAL ("You have withdrawn ... from ..." or "Cash Out of ... at/from ...")
        val pWithdraw = Pattern.compile(
            "(?:You have withdrawn|Cash Out of)\\s*(?:ZMW|ZMK|K)?\\s*([\\d,.]+)\\s*(?:ZMW|ZMK|K)?\\s*(?:from|at)\\s+(?:Agent\\s+)?(.+?)(?:\\.|\\s+(?:Fee|Charge|Bal|New\\s+bal|Avail(?:able)?\\s+bal|Avl\\.?\\s*bal|Curr(?:ent)?\\s+bal|Closing\\s+bal|Account\\s+bal|Wallet\\s+bal|Your\\s+(?:new|available|current|bal)|Balance|TID|Txn))",
            Pattern.CASE_INSENSITIVE
        )
        val mWithdraw = pWithdraw.matcher(normalized)
        if (mWithdraw.find()) {
            val amountMinor = Money.parseToMinor(mWithdraw.group(1))
            val (parsedAgent, inlineDate) = SmsMessageClassifier.splitTrailingDate(mWithdraw.group(2))
            val agent = parsedAgent.ifBlank { "Agent" }
            val parsedDate = inlineDate ?: effectiveFallbackDate
            if (amountMinor > 0L) {
                return ParsedTransaction(
                    provider = "AIRTEL",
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
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = smsBody,
                    confidence = 0.99f
                )
            }
        }

        // 18. BALANCE-ONLY NOTIFICATION
        val pBalOnly = Pattern.compile(
            "(?:your\\s+)?(?:current\\s+|new\\s+|available\\s+)?Airtel\\s+Money\\s+(?:account\\s+|wallet\\s+|available\\s+|current\\s+|new\\s+)?bal(?:ance)?\\s*(?:is(?:\\s+now)?|[:=-])\\s*(?:ZMW|ZMK|K)?\\s*([\\d,]+(?:\\.\\d+)?)(?:\\s*(?:ZMW|ZMK|K))?(?:\\s+as at\\s+([\\d/:-]+\\s+[\\d:]+))?",
            Pattern.CASE_INSENSITIVE
        )
        val mBalOnly = pBalOnly.matcher(normalized)
        if (mBalOnly.find() &&
            !normalized.contains("sent", ignoreCase = true) &&
            !normalized.contains("withdrawn", ignoreCase = true) &&
            !normalized.contains("paid", ignoreCase = true) &&
            !normalized.contains("received", ignoreCase = true) &&
            !normalized.contains("deposited", ignoreCase = true) &&
            !normalized.contains("reversal", ignoreCase = true) &&
            !normalized.contains("purchased", ignoreCase = true)
        ) {
            val balanceMinor = Money.parseToMinor(mBalOnly.group(1))
            val parsedDate = SmsMessageClassifier.parseDateOrNull(mBalOnly.group(2)) ?: effectiveFallbackDate
            return ParsedTransaction(
                provider = "AIRTEL",
                transactionType = "BALANCE_UPDATE",
                direction = "NONE",
                status = "SUCCESSFUL",
                categoryName = "Balance Check",
                amountMinor = 0L,
                balanceAfterMinor = balanceMinor,
                transactionReference = fallbackTid,
                transactionDate = parsedDate ?: System.currentTimeMillis(),
                hasExplicitDate = parsedDate != null,
                rawSms = smsBody,
                confidence = 1.0f
            )
        }

        // 19. Hardened fallback (requires confirmed official TID + action verb + positive currency amount)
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
                        provider = "AIRTEL",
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
