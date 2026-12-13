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
 *
 * Also provides shared normalization, reference/balance/fee/date extraction,
 * and smart merchant categorization helpers across all telco parsers.
 */
object SmsMessageClassifier {

    private val NON_TXN_OTP_OR_SECURITY = Regex(
        """\b(otp|one[- ]time[- ]pass(?:word|code)|verification code|security code|auth(?:entication)? (?:code|pin)|pin reset|pin changed|pin has been|do not share.*(?:pin|otp|code)|never share.*(?:pin|otp|code)|secret code|your pin is|is your (?:verification )?code)\b""",
        RegexOption.IGNORE_CASE
    )

    private val NON_TXN_PROMO_OR_MARKETING = Regex(
        """\b(stand a chance|stand to win|chance to win|win big|lucky winner|congratulations.*(?:won|winner)|win up to|win zmw|win k\s?\d|jackpot|raffle|weekly draw|promo(?:tion)?|special offer|exclusive offer|limited time offer|bonus (?:data|minutes|airtime)|cashback|discount|enjoy \d+%|enjoy (?:bonus|up to|free)|free (?:data|minutes|airtime|sms|mb|gb)|dial \*\d+# to (?:win|get|buy|activate|enjoy|subscribe)|recharge (?:with|and|your|now|to win|to get)|top\s*up (?:with|and|now)|new tariffs|fees start from|terms apply|t&cs apply|subscribe|unsubscribe|text stop to|opt ?out)\b""",
        RegexOption.IGNORE_CASE
    )

    private val NON_TXN_PENDING_OR_REQUEST = Regex(
        """\b(approve (?:this )?(?:transaction|payment|debit)|enter (?:your )?pin to|pending approval|awaiting approval|waiting for approval|has requested (?:ZMW|K)?\s*\d|confirm payment|reply with (?:pin|1)|ussd push|authorize this)\b""",
        RegexOption.IGNORE_CASE
    )

    private val NON_TXN_LOAN_OFFER_OR_REMINDER = Regex(
        """\b(qualif(?:y|ied) for|eligible for|borrow up to|apply (?:now )?for(?: a)?(?: loan)?|loan offer|loan limit|is due on|due date|overdue|reminder[: ]|please repay|avoid penalty|repay your loan)\b""",
        RegexOption.IGNORE_CASE
    )

    private val NON_TXN_CARRIER_USAGE_OR_EXPIRY = Regex(
        """\b(bundle (?:has )?expired|bundle balance is running low|will expire|expires on|expires in|depleted|used \d+%|data balance is|main (?:account )?balance is|airtime balance is|talktime balance|you have recharged|sos credit|emergency airtime|extra time|borrow airtime|data bundle left)\b""",
        RegexOption.IGNORE_CASE
    )

    private val NON_MOMO_INSTITUTION_SENDER = Regex(
        """^(?:ZANACO|FNB|STANBIC|ABSA|INDO|ACCESS\s*BANK|ATLAS\s*MARA|UBA|NATSAVE|ZRA|NAPSA|BOZ|ECOBANK|INVESTRUST)$""",
        RegexOption.IGNORE_CASE
    )

    private val CONFIRMED_PAYMENT_PURCHASE_MARKERS = Regex(
        """(?:Payment of|You have (?:successfully )?(?:purchased|paid|bought)).*(?:successful|completed|New balance|Bal)""",
        RegexOption.IGNORE_CASE
    )

    private val OFFICIAL_TXN_REF = Regex(
        """\b(?:TID|Txn\.?\s*ID|Trans(?:action)?\.?\s*ID|Financial\s*Transaction\s*Id)\s*:?\s*[A-Za-z0-9._-]{4,}\b""",
        RegexOption.IGNORE_CASE
    )

    private val OFFICIAL_BALANCE_CHECK = Regex(
        """\b(?:(?:available|current|new|your)\s+)*(?:(?:Airtel\s+Money|MTN\s+(?:Mobile\s+Money|MoMo)|Mobile\s+Money|MoMo)\s+(?:account\s+|wallet\s+|available\s+|current\s+|new\s+)?bal(?:ance)?|(?:account\s+|wallet\s+|available\s+|current\s+|new\s+)?bal(?:ance)?\s+(?:on|for)\s+(?:Airtel\s+Money|MTN\s+(?:Mobile\s+Money|MoMo)|Mobile\s+Money|MoMo))\s*(?:is(?:\s+now)?|[:=-])\s*(?:ZMW|ZMK|K)?\s*[\d,]+(?:\.\d+)?""",
        RegexOption.IGNORE_CASE
    )

    private val CONFIRMED_ACTION_VERB = Regex(
        """\b(received|credited|sent|transferred|transfer of|paid|payment of|withdrawn|cash out|cash deposit|deposit of|loan repayment|reversal|reversed|purchased|bought|airtime purchase|bundle purchase|wallet to bank|bank to wallet|settled|txn failed|transaction failed)\b""",
        RegexOption.IGNORE_CASE
    )

    private val CURRENCY_AMOUNT = Regex(
        """(?:ZMW|ZMK|K)\s*\d[\d,]*(?:\.\d+)?|\d[\d,]*(?:\.\d+)?\s*(?:ZMW|ZMK|K)""",
        RegexOption.IGNORE_CASE
    )

    private val MOBILE_MONEY_EVIDENCE = Regex(
        """\b(airtel\s*money|mtn\s*(?:mobile\s*money|momo)|mobile\s*money|mnowallet|airtel\s*nfs|nasova|fikiliza|financial\s*transaction\s*id|\*115#|yello)\b|\b(?:MP|LN|XX|RV|AT|CO|BK)\d{6}\.\d{4}\.[A-Za-z0-9]+\b|\bAT\d{5,}\b""",
        RegexOption.IGNORE_CASE
    )

    fun normalizeSms(body: String): String {
        return body.replace("\r", " ")
            .replace("\n", " ")
            .replace("\t", " ")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }

    fun cleanReference(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return raw.trim().trimEnd('.', ',', ':', ';', ')', ']', ' ')
            .uppercase(Locale.ENGLISH)
            .takeIf { it.isNotBlank() }
    }

    fun isSecurityOrOtp(body: String): Boolean {
        return NON_TXN_OTP_OR_SECURITY.containsMatchIn(normalizeSms(body))
    }

    fun isPromotionalOrSpam(body: String): Boolean {
        val normalized = normalizeSms(body)
        if (!NON_TXN_PROMO_OR_MARKETING.containsMatchIn(normalized)) return false
        val hasConfirmedPurchase = CONFIRMED_PAYMENT_PURCHASE_MARKERS.containsMatchIn(normalized) &&
            OFFICIAL_TXN_REF.containsMatchIn(normalized)
        return !hasConfirmedPurchase
    }

    fun hasTransactionReference(body: String): Boolean {
        return OFFICIAL_TXN_REF.containsMatchIn(normalizeSms(body))
    }

    fun hasFinancialAction(body: String): Boolean {
        return CONFIRMED_ACTION_VERB.containsMatchIn(normalizeSms(body))
    }

    fun hasCurrencyAmount(body: String): Boolean {
        return CURRENCY_AMOUNT.containsMatchIn(normalizeSms(body))
    }

    /**
     * Returns true when an SMS is definitely NOT a completed/failed mobile-money
     * financial transaction or official wallet balance update.
     */
    fun isNonTransactionalMessage(sender: String?, body: String): Boolean {
        val normalized = normalizeSms(body)
        if (normalized.length < 15) return true

        val trimmedSender = (sender ?: "").trim()
        if (trimmedSender.isNotBlank() &&
            NON_MOMO_INSTITUTION_SENDER.matches(trimmedSender) &&
            !MOBILE_MONEY_EVIDENCE.containsMatchIn(normalized)
        ) {
            return true
        }

        if (NON_TXN_OTP_OR_SECURITY.containsMatchIn(normalized)) return true
        if (NON_TXN_PENDING_OR_REQUEST.containsMatchIn(normalized)) return true
        if (NON_TXN_LOAN_OFFER_OR_REMINDER.containsMatchIn(normalized)) return true
        if (NON_TXN_CARRIER_USAGE_OR_EXPIRY.containsMatchIn(normalized)) return true

        if (isPromotionalOrSpam(normalized)) return true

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
        val normalized = normalizeSms(body)
        if (isNonTransactionalMessage(null, normalized)) return false
        return OFFICIAL_TXN_REF.containsMatchIn(normalized) && CONFIRMED_ACTION_VERB.containsMatchIn(normalized)
    }

    private const val SAFE_TID_CAPTURE = "([A-Za-z0-9_-]+(?:\\.(?=[A-Za-z0-9_-]*\\d)[A-Za-z0-9_-]+)*)"

    fun extractTransactionReference(normalized: String): String? {
        val p = Pattern.compile(
            "(?:Financial\\s+Transaction\\s+Id|Transaction\\s+ID|Trans\\.?\\s*ID|Txn\\.?\\s*ID|TID)\\s*:?\\s*$SAFE_TID_CAPTURE",
            Pattern.CASE_INSENSITIVE
        )
        val m = p.matcher(normalized)
        return if (m.find()) cleanReference(m.group(1)) else null
    }

    fun extractLastTransactionReference(normalized: String): String? {
        val p = Pattern.compile(
            "(?:Financial\\s+Transaction\\s+Id|Transaction\\s+ID|Trans\\.?\\s*ID|Txn\\.?\\s*ID|TID)\\s*:?\\s*$SAFE_TID_CAPTURE",
            Pattern.CASE_INSENSITIVE
        )
        val m = p.matcher(normalized)
        var last: String? = null
        while (m.find()) {
            val candidate = cleanReference(m.group(1))
            if (!candidate.isNullOrBlank()) {
                last = candidate
            }
        }
        return last
    }

    private val NON_WALLET_BALANCE_PREFIX_GUARD = Regex(
        """\b(?:airtime|data|bundle|talktime|main(?:\s+account)?|loan|credit|insufficient|minimum|opening|initial|previous|prior|old|not)\s*$""",
        RegexOption.IGNORE_CASE
    )

    private val NON_POST_BALANCE_INFIX_GUARD = Regex(
        """\bbal(?:ance)?\s+(?:before|prior|previous|old|opening|brought\s+forward)\b""",
        RegexOption.IGNORE_CASE
    )

    private val PREFERRED_POST_BALANCE_MARKER = Regex(
        """\b(?:new|after|closing|updated|remaining|available|avail\.?|avl\.?|current|curr\.?|cur\.?)\b""",
        RegexOption.IGNORE_CASE
    )

    fun extractOptionalBalanceMinor(normalized: String): Long? {
        val labelPrefix =
            "(?:Your\\s+(?:(?:new|available|current|closing|updated|remaining)\\s+)*(?:(?:Airtel\\s+Money|MTN\\s+(?:Mobile\\s+Money|MoMo)|Mobile\\s+Money|MoMo|account|wallet)\\s+)*" +
                "|(?:New|Available|Avail\\.?|Avl\\.?|Current|Curr\\.?|Cur\\.?|Closing|Updated|Remaining|Airtel\\s+Money|MTN\\s+(?:Mobile\\s+Money|MoMo)|Mobile\\s+Money|MoMo|Account|Wallet)\\s+(?:(?:Airtel\\s+Money|MTN\\s+(?:Mobile\\s+Money|MoMo)|Mobile\\s+Money|MoMo|account|wallet)\\s+)*)?" +
                "bal(?:ance)?(?:\\s+after\\s+(?:this\\s+)?(?:transaction|txn))?(?:\\s+(?:on|for)\\s+(?:Airtel\\s+Money|MTN\\s+(?:Mobile\\s+Money|MoMo)|Mobile\\s+Money|MoMo))?(?:\\s+(?:is(?:\\s+now)?|of))?\\s*(?:[:=.-]\\s*)?"

        data class BalanceCandidate(val minor: Long, val priority: Int, val position: Int)
        val candidates = mutableListOf<BalanceCandidate>()

        val currencyPatterns = listOf(
            "$labelPrefix(?:ZMW|ZMK|K)\\s*([\\d,]+(?:\\.\\d+)?)",
            "$labelPrefix([\\d,]+(?:\\.\\d+)?)\\s*(?:ZMW|ZMK|K)\\b"
        )
        for (regex in currencyPatterns) {
            val m = Pattern.compile(regex, Pattern.CASE_INSENSITIVE).matcher(normalized)
            while (m.find()) {
                val contextBefore = normalized.substring(maxOf(0, m.start() - 32), m.start())
                if (NON_WALLET_BALANCE_PREFIX_GUARD.containsMatchIn(contextBefore)) continue
                val matchedPhrase = normalized.substring(m.start(), m.end())
                if (NON_POST_BALANCE_INFIX_GUARD.containsMatchIn(matchedPhrase)) continue
                val rawNum = m.group(1)?.replace(",", "")?.trim()?.trimEnd('.')
                if (!rawNum.isNullOrBlank() && rawNum.toDoubleOrNull() != null) {
                    val minor = Money.parseToMinor(rawNum)
                    if (minor >= 0L) {
                        val priority = if (PREFERRED_POST_BALANCE_MARKER.containsMatchIn(matchedPhrase)) 2 else 1
                        candidates.add(BalanceCandidate(minor, priority, m.start()))
                    }
                }
            }
        }

        if (candidates.isNotEmpty()) {
            return candidates.maxWithOrNull(compareBy<BalanceCandidate> { it.priority }.thenBy { it.position })?.minor
        }

        // Fallback when SMS omits currency symbol on the balance clause (e.g., "Your new balance is 143.26.")
        // Requires explicit separator (is/is now/:/=) so period-ended prose ("...new Bal. 10978746895.") is never misread.
        val explicitSeparatorLabelPrefix =
            "(?:Your\\s+(?:(?:new|available|current|closing|updated|remaining)\\s+)*(?:(?:Airtel\\s+Money|MTN\\s+(?:Mobile\\s+Money|MoMo)|Mobile\\s+Money|MoMo|account|wallet)\\s+)*" +
                "|(?:New|Available|Avail\\.?|Avl\\.?|Current|Curr\\.?|Cur\\.?|Closing|Updated|Remaining|Airtel\\s+Money|MTN\\s+(?:Mobile\\s+Money|MoMo)|Mobile\\s+Money|MoMo|Account|Wallet)\\s+(?:(?:Airtel\\s+Money|MTN\\s+(?:Mobile\\s+Money|MoMo)|Mobile\\s+Money|MoMo|account|wallet)\\s+)*)?" +
                "bal(?:ance)?(?:\\s+after\\s+(?:this\\s+)?(?:transaction|txn))?(?:\\s+is(?:\\s+now)?|\\s*[:=])\\s*" +
                "([\\d,]+(?:\\.\\d{1,2})?)(?=\\s*(?:[.,;!?]|$|\\b(?:TID|Txn|Trans|Financial|Date|Ref|Fee|Thank|Please|Dial)\\b))"
        val mNoCurrency = Pattern.compile(explicitSeparatorLabelPrefix, Pattern.CASE_INSENSITIVE).matcher(normalized)
        while (mNoCurrency.find()) {
            val contextBefore = normalized.substring(maxOf(0, mNoCurrency.start() - 32), mNoCurrency.start())
            if (NON_WALLET_BALANCE_PREFIX_GUARD.containsMatchIn(contextBefore)) continue
            val matchedPhrase = normalized.substring(mNoCurrency.start(), mNoCurrency.end())
            if (NON_POST_BALANCE_INFIX_GUARD.containsMatchIn(matchedPhrase)) continue
            val rawNum = mNoCurrency.group(1)?.replace(",", "")?.trim()?.trimEnd('.') ?: continue
            val digitsOnly = rawNum.replace(".", "")
            // Guard against phone numbers / integer TIDs lacking decimals
            if (!rawNum.contains('.') && digitsOnly.length >= 8) continue
            if (rawNum.toDoubleOrNull() != null) {
                val minor = Money.parseToMinor(rawNum)
                if (minor >= 0L) {
                    val priority = if (PREFERRED_POST_BALANCE_MARKER.containsMatchIn(matchedPhrase)) 2 else 1
                    candidates.add(BalanceCandidate(minor, priority, mNoCurrency.start()))
                }
            }
        }

        return candidates.maxWithOrNull(compareBy<BalanceCandidate> { it.priority }.thenBy { it.position })?.minor
    }

    data class ChargeBreakdown(
        val feeMinor: Long = 0L,
        val levyMinor: Long = 0L,
        val interestMinor: Long = 0L,
        val penaltyMinor: Long = 0L,
        val otherChargesMinor: Long = 0L
    ) {
        val totalChargesMinor: Long
            get() = feeMinor + levyMinor + interestMinor + penaltyMinor + otherChargesMinor
    }

    fun extractPreviousBalanceMinor(normalized: String): Long? {
        val prevPrefix =
            "(?:Your\\s+)?(?:Previous|Prev\\.?|Prior|Old|Opening)\\s+" +
                "(?:(?:Airtel\\s+Money|MTN\\s+(?:Mobile\\s+Money|MoMo)|Mobile\\s+Money|MoMo|Account|Wallet|Bank|Card|Available|Avail\\.?)\\s+)*" +
                "bal(?:ance)?(?:\\s+(?:was|is|of))?\\s*(?:[:=.-]\\s*)?"
        val altPrefix =
            "(?:Your\\s+)?(?:(?:Airtel\\s+Money|MTN\\s+(?:Mobile\\s+Money|MoMo)|Mobile\\s+Money|MoMo|Account|Wallet|Bank|Card)\\s+)*" +
                "bal(?:ance)?\\s+(?:before|prior\\s+to)(?:\\s+(?:this\\s+)?(?:transaction|txn))?(?:\\s+(?:was|is|of))?\\s*(?:[:=.-]\\s*)?"

        val patterns = listOf(
            "$prevPrefix(?:ZMW|ZMK|K)\\s*([\\d,]+(?:\\.\\d+)?)",
            "$prevPrefix([\\d,]+(?:\\.\\d+)?)\\s*(?:ZMW|ZMK|K)\\b",
            "$altPrefix(?:ZMW|ZMK|K)\\s*([\\d,]+(?:\\.\\d+)?)",
            "$altPrefix([\\d,]+(?:\\.\\d+)?)\\s*(?:ZMW|ZMK|K)\\b",
            "$prevPrefix(?:ZMW|ZMK|K)?\\s*([\\d,]+\\.\\d{2})(?=\\s*(?:[.,;!?]|$|\\b(?:New|Curr|Avail|Fee|TID|Txn|Ref)\\b))"
        )
        for (regex in patterns) {
            val m = Pattern.compile(regex, Pattern.CASE_INSENSITIVE).matcher(normalized)
            if (m.find()) {
                val rawNum = m.group(1)?.replace(",", "")?.trim()?.trimEnd('.')
                if (!rawNum.isNullOrBlank() && rawNum.toDoubleOrNull() != null) {
                    val minor = Money.parseToMinor(rawNum)
                    if (minor >= 0L) return minor
                }
            }
        }
        return null
    }

    fun extractChargeBreakdown(normalized: String): ChargeBreakdown {
        val claimedSpans = mutableListOf<IntRange>()

        fun overlapsClaimed(start: Int, end: Int): Boolean {
            return claimedSpans.any { span -> start < span.last && end > span.first }
        }

        fun extractFirstNonOverlapping(labelRegex: String, suffixKeyword: String? = null): Long {
            val patterns = buildList {
                add("(?:$labelRegex)\\s*(?:is|of|[:=-])?\\s*(?:ZMW|ZMK|K)\\s*(\\d[\\d,]*(?:\\.\\d+)?)")
                add("(?:$labelRegex)\\s*(?:is|of|[:=-])?\\s*(\\d[\\d,]*(?:\\.\\d+)?)\\s*(?:ZMW|ZMK|K)\\b")
                if (suffixKeyword != null) {
                    add("(?:ZMW|ZMK|K)\\s*(\\d[\\d,]*(?:\\.\\d+)?)\\s*(?:$suffixKeyword)\\b")
                }
            }
            for (regex in patterns) {
                val m = Pattern.compile(regex, Pattern.CASE_INSENSITIVE).matcher(normalized)
                while (m.find()) {
                    if (!overlapsClaimed(m.start(), m.end())) {
                        val value = Money.parseToMinor(m.group(1)).coerceAtLeast(0L)
                        claimedSpans.add(m.start()..m.end())
                        return value
                    }
                }
            }
            return 0L
        }

        val levyMinor = extractFirstNonOverlapping(
            labelRegex = """Gov(?:ernment|t)?\.?\s*Levy|Mobile\s+Money\s+Levy|Excise\s+(?:Duty|Levy)|Levy|Tax|VAT""",
            suffixKeyword = """levy|tax"""
        )
        val interestMinor = extractFirstNonOverlapping(
            labelRegex = """Loan\s+Interest|Overdraft\s+Interest|Interest(?:\s+(?:Charged|Amount|Fee))?|Finance\s+Charge""",
            suffixKeyword = """interest"""
        )
        val penaltyMinor = extractFirstNonOverlapping(
            labelRegex = """Late\s+(?:Payment\s+)?Fee|Penalty(?:\s+Fee|\s+Charge)?|Arrears\s+Fee|Overdue\s+Fee|Default\s+Fee|Surcharge""",
            suffixKeyword = """penalty|surcharge"""
        )
        val otherChargesMinor = extractFirstNonOverlapping(
            labelRegex = """Processing\s+Fee|Ledger\s+Fee|Maintenance\s+Fee|Monthly\s+(?:Maintenance\s+|Account\s+)?Fee|Admin(?:istration)?\s+Fee|Bank\s+Charges?|Card\s+Fee|POS\s+Fee|Handling\s+Fee|Other\s+Charges?"""
        )
        val feeMinor = extractFirstNonOverlapping(
            labelRegex = """Transaction\s+Fee|Txn\.?\s*Fee|Transfer\s+Fee|Withdrawal\s+Fee|Cash\s*Out\s+Fee|Service\s+Charges?|Commission|Charges?|Fee""",
            suffixKeyword = """fee|charge"""
        )

        return ChargeBreakdown(
            feeMinor = feeMinor,
            levyMinor = levyMinor,
            interestMinor = interestMinor,
            penaltyMinor = penaltyMinor,
            otherChargesMinor = otherChargesMinor
        )
    }

    fun extractOptionalFeeMinor(normalized: String): Long {
        return extractChargeBreakdown(normalized).feeMinor
    }

    fun extractOptionalDate(normalized: String): Long? {
        return extractOptionalDateWithPrecision(normalized)?.first
    }

    fun extractOptionalDateWithPrecision(normalized: String): Pair<Long, Boolean>? {
        val dateTimePatterns = listOf(
            "(?:Date|as at|at on|on|at)\\s*:?\\s*(\\d{4}-\\d{2}-\\d{2}[T ]\\d{2}:\\d{2}:\\d{2}(?:\\.\\d{1,3})?)",
            "(?:Date|as at|at on|on|at)\\s*:?\\s*(\\d{4}-\\d{2}-\\d{2}\\s+\\d{2}:\\d{2})",
            "(?:Date|as at|at on|on|at)\\s*:?\\s*(\\d{2}[/-]\\d{2}[/-]\\d{2,4}\\s+\\d{2}:\\d{2}(?::\\d{2})?)",
            "(?:Date|as at|at on|on|at)\\s*:?\\s*(\\d{1,2}-[A-Za-z]{3,9}-\\d{2,4}\\s+\\d{2}:\\d{2}(?::\\d{2})?)",
            "\\b(\\d{4}-\\d{2}-\\d{2}[T ]\\d{2}:\\d{2}:\\d{2}(?:\\.\\d{1,3})?)\\b"
        )
        for (regex in dateTimePatterns) {
            val m = Pattern.compile(regex, Pattern.CASE_INSENSITIVE).matcher(normalized)
            if (m.find()) {
                val parsed = parseDateOrNull(m.group(1))
                if (parsed != null) return parsed to true
            }
        }
        val dateOnlyPatterns = listOf(
            "(?:Date|as at|at on|on|at)\\s*:?\\s*(\\d{2}[/-]\\d{2}[/-]\\d{2,4})",
            "(?:Date|as at|at on|on|at)\\s*:?\\s*(\\d{1,2}-[A-Za-z]{3,9}-\\d{2,4})",
            "(?:Date|as at|at on|on|at)\\s*:?\\s*(\\d{4}-\\d{2}-\\d{2})"
        )
        for (regex in dateOnlyPatterns) {
            val m = Pattern.compile(regex, Pattern.CASE_INSENSITIVE).matcher(normalized)
            if (m.find()) {
                val parsed = parseDateOrNull(m.group(1))
                if (parsed != null) return parsed to false
            }
        }
        return null
    }

    /**
     * Parses standard Airtel TID timestamp prefix e.g. MP261101.0843.A95608 -> 2026-11-01 08:43:00.
     */
    fun parseTidTimestamp(tid: String?): Long? {
        if (tid.isNullOrBlank()) return null
        val m = Pattern.compile("^[A-Z]{2}(\\d{2})(\\d{2})(\\d{2})\\.(\\d{2})(\\d{2})\\.", Pattern.CASE_INSENSITIVE).matcher(tid.trim())
        if (!m.find()) return null
        return try {
            val year = 2000 + m.group(1)!!.toInt()
            val month = m.group(2)!!.toInt()
            val day = m.group(3)!!.toInt()
            val hour = m.group(4)!!.toInt()
            val minute = m.group(5)!!.toInt()
            if (month !in 1..12 || day !in 1..31 || hour !in 0..23 || minute !in 0..59) return null
            java.util.Calendar.getInstance().apply {
                set(year, month - 1, day, hour, minute, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Resolves an accurate transaction timestamp, enriching date-only SMS strings (like "Date: 01-November-2026")
     * with same-day time-of-day from [fallbackTimestamp] or embedded Airtel TID so same-day SMS preserve chronological order.
     */
    fun resolveTransactionDate(
        parsedFromSms: Long?,
        hasTimeInSms: Boolean,
        tid: String?,
        fallbackTimestamp: Long?
    ): Pair<Long?, Boolean> {
        if (parsedFromSms != null) {
            if (hasTimeInSms) return parsedFromSms to true
            val smsCal = java.util.Calendar.getInstance().apply { timeInMillis = parsedFromSms }
            // Check same-day fallbackTimestamp first (has exact inbox seconds)
            if (fallbackTimestamp != null) {
                val fbCal = java.util.Calendar.getInstance().apply { timeInMillis = fallbackTimestamp }
                if (smsCal.get(java.util.Calendar.YEAR) == fbCal.get(java.util.Calendar.YEAR) &&
                    smsCal.get(java.util.Calendar.DAY_OF_YEAR) == fbCal.get(java.util.Calendar.DAY_OF_YEAR)
                ) {
                    return fallbackTimestamp to true
                }
            }
            // Otherwise check same-day TID time (e.g. MP261101.0843 -> 08:43)
            val tidTs = parseTidTimestamp(tid)
            if (tidTs != null) {
                val tidCal = java.util.Calendar.getInstance().apply { timeInMillis = tidTs }
                if (smsCal.get(java.util.Calendar.YEAR) == tidCal.get(java.util.Calendar.YEAR) &&
                    smsCal.get(java.util.Calendar.DAY_OF_YEAR) == tidCal.get(java.util.Calendar.DAY_OF_YEAR)
                ) {
                    return tidTs to true
                }
            }
            return parsedFromSms to true
        }
        if (fallbackTimestamp != null) return fallbackTimestamp to true
        return null to false
    }

    fun splitTrailingDate(raw: String?): Pair<String, Long?> {
        if (raw.isNullOrBlank()) return "" to null
        val trimmed = raw.trim().trimEnd('.')
        val trailingDateRegex = Pattern.compile(
            "^(.*?)\\s+(?:at\\s+on|on|at)\\s+(\\d{4}-\\d{2}-\\d{2}[T ]\\d{2}:\\d{2}(?::\\d{2}(?:\\.\\d{1,3})?)?|\\d{2}[/-]\\d{2}[/-]\\d{2,4}(?:\\s+\\d{2}:\\d{2}(?::\\d{2})?)?|\\d{1,2}-[A-Za-z]{3,9}-\\d{2,4}(?:\\s+\\d{2}:\\d{2}(?::\\d{2})?)?)\\s*$",
            Pattern.CASE_INSENSITIVE
        )
        val m = trailingDateRegex.matcher(trimmed)
        if (m.find()) {
            val cleanText = m.group(1)?.trim()?.trimEnd('.') ?: trimmed
            val parsedDate = parseDateOrNull(m.group(2))
            if (parsedDate != null) {
                return cleanText to parsedDate
            }
        }
        return trimmed to null
    }

    fun categorizeMerchantOrDescription(
        merchantOrCounterparty: String?,
        description: String? = null,
        defaultCategory: String = "Merchant Payment"
    ): String {
        val combined = listOfNotNull(merchantOrCounterparty, description).joinToString(" ").lowercase(Locale.ENGLISH)
        return when {
            combined.contains("zesco") || combined.contains("lwsc") || combined.contains("nwsc") ||
                combined.contains("kwsc") || combined.contains("swsc") || combined.contains("water") ||
                combined.contains("sewerage") || combined.contains("electricity") || combined.contains("power") ||
                combined.contains("prepaid") || combined.contains("dstv") || combined.contains("multichoice") ||
                combined.contains("gotv") || combined.contains("topstar") || combined.contains("zuku") ||
                combined.contains("starlink") || combined.contains("liquid") -> "Utility Bills"
            combined.contains("data") || combined.contains("bundle") || combined.contains("internet") ||
                combined.contains("wifi") || combined.contains("fibre") || combined.contains("gb/") ||
                combined.contains("mb/") -> "Internet & Data Bundles"
            combined.contains("airtime") || combined.contains("talktime") || combined.contains("recharge") ||
                combined.contains("topup") || combined.contains("top-up") -> "Airtime"
            combined.contains("loan") || combined.contains("nasova") || combined.contains("fikiliza") ||
                combined.contains("kongola") || combined.contains("siliza") -> "Loan Repayment"
            combined.contains("shoprite") || combined.contains("pick n pay") || combined.contains("picknpay") ||
                combined.contains("choppies") || combined.contains("spar") || combined.contains("melissa") ||
                combined.contains("cheers") || combined.contains("supermarket") || combined.contains("grocery") -> "Groceries & Shopping"
            combined.contains("hungry lion") || combined.contains("kfc") || combined.contains("debonairs") ||
                combined.contains("steers") || combined.contains("galitos") || combined.contains("nandos") ||
                combined.contains("pizza") || combined.contains("restaurant") || combined.contains("cafe") -> "Food & Dining"
            combined.contains("total") || combined.contains("puma") || combined.contains("engen") ||
                combined.contains("rubis") || combined.contains("mount meru") || combined.contains("fuel") ||
                combined.contains("petrol") || combined.contains("diesel") || combined.contains("yango") ||
                combined.contains("ulendo") || combined.contains("toll") -> "Transport & Fuel"
            combined.contains("clinic") || combined.contains("hospital") || combined.contains("pharmacy") ||
                combined.contains("chemist") || combined.contains("medical") -> "Healthcare"
            combined.contains("school") || combined.contains("university") || combined.contains("unza") ||
                combined.contains("cbu") || combined.contains("college") || combined.contains("tuition") -> "Education"
            else -> defaultCategory
        }
    }

    fun parseDateOrNull(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val formats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd HH:mm",
            "dd/MM/yyyy HH:mm:ss",
            "dd/MM/yyyy HH:mm",
            "dd-MM-yyyy HH:mm:ss",
            "dd-MM-yyyy HH:mm",
            "dd/MM/yy HH:mm:ss",
            "dd/MM/yy HH:mm",
            "dd-MMMM-yyyy HH:mm:ss",
            "dd-MMMM-yyyy",
            "dd-MMM-yyyy HH:mm:ss",
            "dd-MMM-yyyy HH:mm",
            "dd-MMM-yyyy",
            "dd-MMM-yy HH:mm:ss",
            "dd-MMM-yy",
            "yyyy-MM-dd",
            "dd/MM/yyyy",
            "dd-MM-yyyy",
            "dd/MM/yy"
        )
        val trimmed = raw.trim().trimEnd('.', ',')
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
