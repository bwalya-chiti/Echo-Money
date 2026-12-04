package com.example.parser

import com.example.data.model.Money
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.regex.Pattern

/**
 * Classifies SMS messages before financial parsing so non-transactional messages
 * containing currency figures (OTPs, promos, reminders, bundle/airtime usage alerts,
 * pending PIN prompts, casual chats, bank alerts) and non-transactional mobile-money
 * notices are reliably rejected before any fallback parser runs.
 */
object SmsMessageClassifier {

    private val NON_TXN_OTP_OR_SECURITY = Regex(
        """\b(otp|one[- ]time[- ]pass(?:word|code)|verification code|security code|auth(?:entication)? code|pin reset|pin changed|pin has been|do not share.*pin|never share.*pin|secret code|your pin is)\b""",
        RegexOption.IGNORE_CASE
    )

    private val NON_TXN_PROMO_OR_MARKETING = Regex(
        """\b(stand a chance|win up to|win zmw|win k\s?\d|jackpot|raffle|promo(?:tion)?|bonus|cashback|discount|enjoy \d+%|dial \*\d+# to win|new tariffs|fees start from|terms apply|t&cs apply|subscribe|unsubscribe|opt out)\b""",
        RegexOption.IGNORE_CASE
    )

    private val NON_TXN_PENDING_OR_REQUEST = Regex(
        """\b(approve (?:this )?(?:transaction|payment|debit)|enter (?:your )?pin to|pending approval|awaiting approval|waiting for approval|has requested (?:ZMW|K)?\s*\d|confirm payment|reply with pin|ussd push|authorize this)\b""",
        RegexOption.IGNORE_CASE
    )

    private val NON_TXN_LOAN_OFFER_OR_REMINDER = Regex(
        """\b(qualif(?:y|ied) for|eligible for|borrow up to|apply for a? ?loan|loan offer|loan limit|is due on|due date|overdue|reminder[: ]|please repay|avoid penalty|repay your loan)\b""",
        RegexOption.IGNORE_CASE
    )

    private val NON_TXN_CARRIER_USAGE_OR_EXPIRY = Regex(
        """\b(bundle (?:has )?expired|will expire|expires on|expires in|depleted|used \d+%|data balance is|main (?:account )?balance is|airtime balance is|talktime balance|you have recharged|sos credit|extra time|borrow airtime|data bundle left)\b""",
        RegexOption.IGNORE_CASE
    )

    private val CONFIRMED_PAYMENT_PURCHASE_MARKERS = Regex(
        """Payment of (?:ZMW|K)?\s*[\d,.]+.*successful""",
        RegexOption.IGNORE_CASE
    )

    private val OFFICIAL_TXN_REF = Regex(
        """\b(?:TID|Txn\.?\s*ID|Transaction\s*ID|Financial\s*Transaction\s*Id)\s*:?\s*[A-Za-z0-9._-]{4,}\b""",
        RegexOption.IGNORE_CASE
    )

    private val OFFICIAL_BALANCE_CHECK = Regex(
        """\b(?:available\s+|your\s+)?(?:Airtel\s+Money|MTN\s+Mobile\s+Money|Mobile\s+Money)\s+(?:account\s+|available\s+)?balance\s+is\s+(?:ZMW|K)?\s*[\d,.]+""",
        RegexOption.IGNORE_CASE
    )

    private val CONFIRMED_ACTION_VERB = Regex(
        """\b(received|credited|sent|transferred|paid|payment of|withdrawn|cash out|cash deposit|loan repayment|reversal|reversed|txn failed|transaction failed)\b""",
        RegexOption.IGNORE_CASE
    )

    private val CURRENCY_AMOUNT = Regex(
        """(?:ZMW|K)\s*[\d,.]+|[\d,.]+\s*(?:ZMW|K)""",
        RegexOption.IGNORE_CASE
    )

    private val MOBILE_MONEY_EVIDENCE = Regex(
        """\b(airtel\s*money|mtn\s*(?:mobile\s*money|momo)|mobile\s*money|mnowallet|airtel\s*nfs|nasova|fikiliza|financial\s*transaction\s*id|\*115#|yello)\b|\b(?:MP|LN|XX|RV)\d{6}\.\d{4}\.[A-Za-z0-9]+\b|\bAT\d{5,}\b""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Returns true when an SMS is definitely NOT a completed/failed mobile-money
     * financial transaction or official wallet balance update.
     */
    fun isNonTransactionalMessage(sender: String?, body: String): Boolean {
        val normalized = body.replace("\r", " ").replace("\n", " ").trim()
        if (normalized.isBlank()) return true

        if (NON_TXN_OTP_OR_SECURITY.containsMatchIn(normalized)) return true
        if (NON_TXN_PENDING_OR_REQUEST.containsMatchIn(normalized)) return true
        if (NON_TXN_LOAN_OFFER_OR_REMINDER.containsMatchIn(normalized)) return true
        if (NON_TXN_CARRIER_USAGE_OR_EXPIRY.containsMatchIn(normalized)) return true

        // Marketing/promo check (exempting confirmed receipt messages with ref & payment confirmation)
        if (NON_TXN_PROMO_OR_MARKETING.containsMatchIn(normalized)) {
            val hasConfirmedPurchase = CONFIRMED_PAYMENT_PURCHASE_MARKERS.containsMatchIn(normalized) &&
                OFFICIAL_TXN_REF.containsMatchIn(normalized)
            if (!hasConfirmedPurchase) return true
        }

        // Official mobile money balance checks are valid balance updates
        if (OFFICIAL_BALANCE_CHECK.containsMatchIn(normalized)) {
            return false
        }

        // Failed transaction notices are valid audit entries
        val isFailureNotice = normalized.contains("TXN Failed", ignoreCase = true) ||
            normalized.contains("transaction failed", ignoreCase = true)
        if (isFailureNotice && (OFFICIAL_TXN_REF.containsMatchIn(normalized) || hasMobileMoneyEvidence(sender, normalized))) {
            return false
        }

        // Regular transaction messages must have an action verb, a reference, and a currency figure
        val hasAction = CONFIRMED_ACTION_VERB.containsMatchIn(normalized)
        val hasRef = OFFICIAL_TXN_REF.containsMatchIn(normalized)
        if (!hasAction || !hasRef) {
            return true
        }
        if (!CURRENCY_AMOUNT.containsMatchIn(normalized)) {
            return true
        }

        return false
    }

    fun hasMobileMoneyEvidence(sender: String?, body: String): Boolean {
        val s = (sender ?: "").trim().uppercase()
        if (s.contains("AIRTEL") || s.contains("MTN") || s.contains("MOMO") || s == "115" || s == "303") {
            return true
        }
        return MOBILE_MONEY_EVIDENCE.containsMatchIn(body)
    }

    fun hasConfirmedFallbackSignal(body: String): Boolean {
        if (isNonTransactionalMessage(null, body)) return false
        return OFFICIAL_TXN_REF.containsMatchIn(body) && CONFIRMED_ACTION_VERB.containsMatchIn(body)
    }

    fun extractOptionalBalanceMinor(normalized: String): Long? {
        val p = Pattern.compile(
            "(?:Your (?:new|available) balance(?: is)?|New balance|Airtel Money bal is|Your bal is|Balance|Bal)\\s*(?:is\\s*)?:?\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?",
            Pattern.CASE_INSENSITIVE
        )
        val m = p.matcher(normalized)
        if (m.find()) {
            val minor = Money.parseToMinor(m.group(1))
            if (minor >= 0L) return minor
        }
        return null
    }

    fun extractOptionalFeeMinor(normalized: String): Long {
        val p = Pattern.compile(
            "(?:Fee|Charge)\\s*:?\\s*(?:ZMW|K)?\\s*([\\d,.]+)\\s*(?:ZMW|K)?",
            Pattern.CASE_INSENSITIVE
        )
        val m = p.matcher(normalized)
        return if (m.find()) Money.parseToMinor(m.group(1)).coerceAtLeast(0L) else 0L
    }

    fun parseDateOrNull(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val formats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss",
            "dd/MM/yyyy HH:mm:ss",
            "dd-MM-yyyy HH:mm:ss",
            "dd-MMMM-yyyy",
            "dd-MMM-yyyy",
            "yyyy-MM-dd",
            "dd/MM/yyyy",
            "dd-MM-yyyy"
        )
        val trimmed = raw.trim()
        for (format in formats) {
            try {
                val sdf = SimpleDateFormat(format, Locale.ENGLISH).apply { isLenient = false }
                val d = sdf.parse(trimmed)
                if (d != null) return d.time
            } catch (_: Exception) {
            }
        }
        return null
    }
}
