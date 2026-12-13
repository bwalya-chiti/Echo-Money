package com.example.parser

import com.example.data.model.Money
import com.example.data.model.TransactionSource
import java.util.Locale
import java.util.regex.Pattern

/**
 * Dedicated parser for Bank account SMS alerts (e.g., ZANACO, FNB, STANBIC, ABSA, INDO, ACCESS, UBA, ECOBANK)
 * and Debit/Credit Card alerts (POS/Card/ATM/Monthly maintenance/Overdraft interest).
 *
 * Kept separate from [SmsParsingEngine.parse] so strict Mobile-Money-only filtering tests continue
 * to reject bank alerts unless bank/card ingestion is explicitly invoked.
 */
object BankAndCardSmsParser {

    private val BANK_CARD_SENDER_HINT = Regex(
        """\b(ZANACO|FNB|STANBIC|ABSA|INDO|ACCESS\s*BANK|ATLAS\s*MARA|UBA|NATSAVE|ECOBANK|INVESTRUST|VISA|MASTERCARD|CARD)\b""",
        RegexOption.IGNORE_CASE
    )

    private val CARD_TXN_HINT = Regex(
        """\b(visa|mastercard|debit card|credit card|card ending|card\s*\*{2,}|pos purchase|pos txn|atm card|online card|card payment)\b""",
        RegexOption.IGNORE_CASE
    )

    private val BANK_FEE_OR_INTEREST_HINT = Regex(
        """\b(monthly\s+(?:maintenance|service|ledger|account)\s+fee|account\s+maintenance|ledger\s+fee|sms\s+alert\s+fee|card\s+(?:annual|processing|service)?\s*fee|overdraft\s+interest|loan\s+interest|penalty\s+charge|late\s+payment\s+fee|bank\s+charge)\b""",
        RegexOption.IGNORE_CASE
    )

    fun isBankOrCardAlert(sender: String?, body: String): Boolean {
        val normalized = SmsMessageClassifier.normalizeSms(body)
        if (normalized.length < 15) return false
        if (SmsMessageClassifier.isSecurityOrOtp(normalized)) return false
        if (SmsMessageClassifier.isPromotionalOrSpam(normalized)) return false
        val hasSender = !sender.isNullOrBlank() && BANK_CARD_SENDER_HINT.containsMatchIn(sender)
        val hasBodyBankOrCard = BANK_CARD_SENDER_HINT.containsMatchIn(normalized) ||
            CARD_TXN_HINT.containsMatchIn(normalized) ||
            BANK_FEE_OR_INTEREST_HINT.containsMatchIn(normalized) ||
            Regex("""\b(Avail(?:able)?\s*Bal|Ledger\s*Bal|Account\s*(?:credited|debited))\b""", RegexOption.IGNORE_CASE).containsMatchIn(normalized)
        return (hasSender || hasBodyBankOrCard) &&
            !SmsMessageClassifier.hasMobileMoneyEvidence(sender, normalized) &&
            SmsMessageClassifier.hasCurrencyAmount(normalized)
    }

    fun parse(sender: String?, smsBody: String, fallbackTimestamp: Long? = null): ParsedTransaction? {
        val normalized = SmsMessageClassifier.normalizeSms(smsBody)
        if (!isBankOrCardAlert(sender, normalized)) return null

        val isCard = CARD_TXN_HINT.containsMatchIn(normalized) ||
            (sender?.contains("CARD", ignoreCase = true) == true) ||
            (sender?.contains("VISA", ignoreCase = true) == true) ||
            (sender?.contains("MASTERCARD", ignoreCase = true) == true)
        val provider = if (isCard) "CARD" else "BANK"

        val institution = extractInstitutionName(sender, normalized)
        val charges = SmsMessageClassifier.extractChargeBreakdown(normalized)
        val prevBal = SmsMessageClassifier.extractPreviousBalanceMinor(normalized)
        val newBal = SmsMessageClassifier.extractOptionalBalanceMinor(normalized)
        val ref = extractBankReference(normalized)

        val dateWithPrecision = SmsMessageClassifier.extractOptionalDateWithPrecision(normalized)
        val (resolvedDate, hasExplicitDate) = SmsMessageClassifier.resolveTransactionDate(
            parsedFromSms = dateWithPrecision?.first,
            hasTimeInSms = dateWithPrecision?.second == true,
            tid = ref,
            fallbackTimestamp = fallbackTimestamp
        )

        // 1. Standalone Bank/Card Fee, Maintenance Charge, Interest, or Penalty notice
        if (BANK_FEE_OR_INTEREST_HINT.containsMatchIn(normalized) &&
            !normalized.contains("purchase", ignoreCase = true) &&
            !normalized.contains("withdrawn", ignoreCase = true) &&
            !normalized.contains("pos", ignoreCase = true) &&
            !normalized.contains("paid", ignoreCase = true) &&
            !normalized.contains("transfer", ignoreCase = true)
        ) {
            val primaryAmount = extractPrimaryAmountMinor(normalized) ?: return null
            if (primaryAmount <= 0L) return null
            val isInterest = normalized.contains("interest", ignoreCase = true)
            val isPenalty = normalized.contains("penalty", ignoreCase = true) || normalized.contains("late", ignoreCase = true)
            val extraLevy = if (charges.levyMinor != primaryAmount) charges.levyMinor else 0L

            return ParsedTransaction(
                provider = provider,
                transactionType = "FEE",
                direction = "DEBIT",
                status = "SUCCESSFUL",
                categoryName = when {
                    isInterest -> "Interest & Finance Charge"
                    isPenalty -> "Penalty & Late Fee"
                    isCard -> "Card Fees"
                    else -> "Bank Charges"
                },
                amountMinor = primaryAmount,
                feeMinor = 0L,
                levyMinor = extraLevy,
                interestMinor = 0L,
                penaltyMinor = 0L,
                otherChargesMinor = 0L,
                recipient = institution,
                merchantOrAgent = institution,
                description = normalized.take(120),
                transactionReference = ref,
                previousBalanceMinor = prevBal,
                balanceAfterMinor = newBal,
                transactionDate = resolvedDate ?: System.currentTimeMillis(),
                hasExplicitDate = hasExplicitDate,
                rawSms = smsBody,
                confidence = 0.94f,
                source = TransactionSource.SMS
            )
        }

        // 2. General Bank / Card Debit, Credit, ATM Withdrawal, POS Purchase, Refund, Reversal
        val amountMinor = extractPrimaryAmountMinor(normalized) ?: return null
        if (amountMinor <= 0L) return null

        val lower = normalized.lowercase(Locale.ENGLISH)
        val isReversal = lower.contains("reversal") || lower.contains("reversed")
        val isRefund = lower.contains("refund")
        val isCredit = isReversal || isRefund ||
            lower.contains("credit") || lower.contains("credited") ||
            lower.contains("deposited") || lower.contains("received")
        val isWithdrawal = lower.contains("atm") || lower.contains("withdraw") || lower.contains("cash out")
        val isTransfer = lower.contains("transfer") || lower.contains("eft") || lower.contains("rtgs") || lower.contains("ddacc")
        val isLoanRepay = lower.contains("loan repayment") || lower.contains("installment")

        val txnType = when {
            isReversal -> "REVERSAL"
            isRefund -> "REFUND"
            isLoanRepay -> "LOAN_REPAYMENT"
            isCredit -> "INCOMING_TRANSFER"
            isWithdrawal -> "CASH_WITHDRAWAL"
            isTransfer -> "OUTGOING_TRANSFER"
            else -> "MERCHANT_PAYMENT"
        }
        val direction = if (isCredit) "CREDIT" else "DEBIT"
        val counterparty = extractCounterparty(normalized) ?: institution
        val category = when (txnType) {
            "REVERSAL", "REFUND" -> "Reversal & Refund"
            "LOAN_REPAYMENT" -> "Loan Repayment"
            "INCOMING_TRANSFER" -> "Bank Credit"
            "CASH_WITHDRAWAL" -> "ATM / Cash Withdrawal"
            "OUTGOING_TRANSFER" -> "Bank Transfer"
            else -> SmsMessageClassifier.categorizeMerchantOrDescription(
                counterparty,
                normalized,
                if (isCard) "Card Purchase" else "Bank Payment"
            )
        }

        // Avoid counting principal amount itself as an additional charge
        val cleanCharges = sanitizeChargesNotEqualPrincipal(charges, amountMinor, normalized)

        return ParsedTransaction(
            provider = provider,
            transactionType = txnType,
            direction = direction,
            status = "SUCCESSFUL",
            categoryName = category,
            amountMinor = amountMinor,
            feeMinor = cleanCharges.feeMinor,
            levyMinor = cleanCharges.levyMinor,
            interestMinor = cleanCharges.interestMinor,
            penaltyMinor = cleanCharges.penaltyMinor,
            otherChargesMinor = cleanCharges.otherChargesMinor,
            sender = if (direction == "CREDIT") counterparty else institution,
            recipient = if (direction == "DEBIT") counterparty else institution,
            merchantOrAgent = counterparty,
            description = "$institution Alert",
            transactionReference = ref,
            previousBalanceMinor = prevBal,
            balanceAfterMinor = newBal,
            transactionDate = resolvedDate ?: System.currentTimeMillis(),
            hasExplicitDate = hasExplicitDate,
            rawSms = smsBody,
            confidence = 0.93f,
            source = TransactionSource.SMS
        )
    }

    private fun extractInstitutionName(sender: String?, normalized: String): String {
        val mSender = sender?.let { BANK_CARD_SENDER_HINT.find(it) }
        if (mSender != null) return mSender.value.uppercase(Locale.ENGLISH)
        val mBody = BANK_CARD_SENDER_HINT.find(normalized)
        if (mBody != null) return mBody.value.uppercase(Locale.ENGLISH)
        return sender?.trim()?.takeIf { it.isNotBlank() }?.uppercase(Locale.ENGLISH) ?: "BANK"
    }

    private fun extractBankReference(normalized: String): String? {
        SmsMessageClassifier.extractTransactionReference(normalized)?.let { return it }
        val p = Pattern.compile(
            """\b(?:Ref(?:erence)?|Auth(?:\s*Code)?|RRN|Stan|Trace|Receipt)\s*(?:No\.?|#|:|=)?\s*([A-Za-z0-9._-]{4,})\b""",
            Pattern.CASE_INSENSITIVE
        )
        val m = p.matcher(normalized)
        return if (m.find()) SmsMessageClassifier.cleanReference(m.group(1)) else null
    }

    private fun extractPrimaryAmountMinor(normalized: String): Long? {
        val labelledPatterns = listOf(
            """(?:Debit|Credit|Purchase|Payment|Withdrawal|Transfer|Amount|Paid|Spent|Charge|Fee|Interest|Penalty)\s+(?:of\s+)?(?:ZMW|ZMK|K)\s*([\d,]+(?:\.\d+)?)""",
            """(?:Debit|Credit|Purchase|Payment|Withdrawal|Transfer|Amount|Paid|Spent|Charge|Fee|Interest|Penalty)\s+(?:of\s+)?([\d,]+(?:\.\d+)?)\s*(?:ZMW|ZMK|K)\b"""
        )
        for (regex in labelledPatterns) {
            val m = Pattern.compile(regex, Pattern.CASE_INSENSITIVE).matcher(normalized)
            if (m.find()) {
                val minor = Money.parseToMinor(m.group(1))
                if (minor > 0L) return minor
            }
        }
        val generic = Pattern.compile(
            """(?:ZMW|ZMK|K)\s*([\d,]+(?:\.\d+)?)|([\d,]+(?:\.\d+)?)\s*(?:ZMW|ZMK|K)\b""",
            Pattern.CASE_INSENSITIVE
        ).matcher(normalized)
        return if (generic.find()) {
            Money.parseToMinor(generic.group(1) ?: generic.group(2)).takeIf { it > 0L }
        } else {
            null
        }
    }

    private fun extractCounterparty(normalized: String): String? {
        val p = Pattern.compile(
            """\b(?:at|to|from)\s+([A-Za-z0-9 &/'._-]{2,40}?)(?=\s*(?:\.|,|;|\b(?:on|at|Avail|Available|Bal|Balance|Prev|Previous|Fee|Charge|Levy|Ref|TID|Auth)\b|$))""",
            Pattern.CASE_INSENSITIVE
        )
        val m = p.matcher(normalized)
        while (m.find()) {
            val candidate = m.group(1)?.trim() ?: continue
            if (!candidate.matches(Regex("""^[\d/:-]+$""")) &&
                !candidate.contains("your account", ignoreCase = true)
            ) {
                return candidate
            }
        }
        return null
    }

    private fun sanitizeChargesNotEqualPrincipal(
        charges: SmsMessageClassifier.ChargeBreakdown,
        principalMinor: Long,
        normalized: String
    ): SmsMessageClassifier.ChargeBreakdown {
        val explicitFeeClause = Regex("""\b(fee|charge|levy|tax|interest|penalty|surcharge)\s*(?:is|of|[:=-])""", RegexOption.IGNORE_CASE)
            .containsMatchIn(normalized)
        if (explicitFeeClause) return charges
        return charges.copy(
            feeMinor = if (charges.feeMinor == principalMinor) 0L else charges.feeMinor,
            otherChargesMinor = if (charges.otherChargesMinor == principalMinor) 0L else charges.otherChargesMinor
        )
    }
}
