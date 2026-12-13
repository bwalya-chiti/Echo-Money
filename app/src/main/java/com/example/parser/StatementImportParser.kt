package com.example.parser

import com.example.data.model.Money
import com.example.data.model.TransactionSource
import java.util.Locale

data class StatementImportResult(
    val parsedTransactions: List<ParsedTransaction>,
    val skippedRows: Int,
    val warnings: List<String>
)

/**
 * Parses imported CSV bank, card, or mobile-money statements into [ParsedTransaction] records.
 * Supports flexible column naming:
 * Date, Provider/Wallet, Type, Direction, Amount/Principal/Debit/Credit, Fee, Levy/Tax,
 * Interest, Penalty, Other Charges, Previous Balance, New/Closing Balance, Reference, Description, Counterparty.
 */
object StatementImportParser {

    fun parseCsv(
        csvContent: String,
        defaultProvider: String = "BANK",
        statementIdentifier: String? = null
    ): StatementImportResult {
        val lines = csvContent.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (lines.size < 2) {
            return StatementImportResult(
                parsedTransactions = emptyList(),
                skippedRows = lines.size,
                warnings = listOf("Statement must contain a header row and at least one transaction row.")
            )
        }

        val headers = splitCsvLine(lines.first()).map { normalizeHeader(it) }
        val colIdx = HeaderIndexMap(headers)

        val results = mutableListOf<ParsedTransaction>()
        val warnings = mutableListOf<String>()
        var skipped = 0

        lines.drop(1).forEachIndexed { zeroBasedRow, line ->
            val rowNum = zeroBasedRow + 2
            val cells = splitCsvLine(line)
            if (cells.all { it.isBlank() }) {
                skipped++
                return@forEachIndexed
            }

            fun cell(idx: Int?): String? =
                if (idx != null && idx in cells.indices) cells[idx].trim().takeIf { it.isNotBlank() } else null

            val rawDate = cell(colIdx.date)
            val parsedDate = rawDate?.let { SmsMessageClassifier.parseDateOrNull(it) }
            if (rawDate != null && parsedDate == null) {
                warnings.add("Row $rowNum: unrecognized date '$rawDate'")
            }

            val debitMinor = cell(colIdx.debit)?.let { parseAmountOrZero(it) } ?: 0L
            val creditMinor = cell(colIdx.credit)?.let { parseAmountOrZero(it) } ?: 0L
            val signedAmountRaw = cell(colIdx.amount)
            val signedAmountMinor = signedAmountRaw?.let { parseSignedAmount(it) } ?: 0L

            val (direction, principalMinor) = when {
                debitMinor > 0L && creditMinor == 0L -> "DEBIT" to debitMinor
                creditMinor > 0L && debitMinor == 0L -> "CREDIT" to creditMinor
                signedAmountMinor < 0L -> "DEBIT" to kotlin.math.abs(signedAmountMinor)
                signedAmountMinor > 0L -> {
                    val dirCell = cell(colIdx.direction)?.uppercase(Locale.ENGLISH)
                    val resolvedDir = when {
                        dirCell == "CREDIT" || dirCell == "CR" || dirCell == "IN" -> "CREDIT"
                        dirCell == "DEBIT" || dirCell == "DR" || dirCell == "OUT" -> "DEBIT"
                        else -> inferDirectionFromType(cell(colIdx.type), cell(colIdx.description))
                    }
                    resolvedDir to signedAmountMinor
                }
                else -> {
                    skipped++
                    warnings.add("Row $rowNum: missing positive amount")
                    return@forEachIndexed
                }
            }

            val provider = normalizeProvider(cell(colIdx.provider) ?: defaultProvider)
            val description = cell(colIdx.description)
            val counterparty = cell(colIdx.counterparty)
            val rawType = cell(colIdx.type)
            val txnType = inferTransactionType(rawType, direction, description, provider)
            val feeMinor = cell(colIdx.fee)?.let { parseAmountOrZero(it) } ?: 0L
            val levyMinor = cell(colIdx.levy)?.let { parseAmountOrZero(it) } ?: 0L
            val interestMinor = cell(colIdx.interest)?.let { parseAmountOrZero(it) } ?: 0L
            val penaltyMinor = cell(colIdx.penalty)?.let { parseAmountOrZero(it) } ?: 0L
            val otherChargesMinor = cell(colIdx.otherCharges)?.let { parseAmountOrZero(it) } ?: 0L
            val prevBalMinor = cell(colIdx.previousBalance)?.let { parseOptionalSignedAmount(it) }
            val newBalMinor = cell(colIdx.newBalance)?.let { parseOptionalSignedAmount(it) }
            val ref = SmsMessageClassifier.cleanReference(cell(colIdx.reference))
            val category = cell(colIdx.category) ?: when (txnType) {
                "INCOMING_TRANSFER" -> if (provider == "BANK") "Bank Credit" else "Received Money"
                "CASH_WITHDRAWAL" -> "Cash Withdrawal"
                "CASH_DEPOSIT" -> "Cash Deposit"
                "LOAN_DISBURSEMENT" -> "Loan Proceeds"
                "LOAN_REPAYMENT" -> "Loan Repayment"
                "REVERSAL", "REFUND" -> "Reversal & Refund"
                "FEE" -> if (provider == "CARD") "Card Fees" else if (provider == "BANK") "Bank Charges" else "Transaction Fees"
                else -> SmsMessageClassifier.categorizeMerchantOrDescription(counterparty, description, "General Expense")
            }

            results.add(
                ParsedTransaction(
                    provider = provider,
                    transactionType = txnType,
                    direction = direction,
                    status = "SUCCESSFUL",
                    categoryName = category,
                    amountMinor = principalMinor,
                    feeMinor = feeMinor,
                    levyMinor = levyMinor,
                    interestMinor = interestMinor,
                    penaltyMinor = penaltyMinor,
                    otherChargesMinor = otherChargesMinor,
                    sender = if (direction == "CREDIT") (counterparty ?: description) else null,
                    recipient = if (direction == "DEBIT") (counterparty ?: description) else null,
                    merchantOrAgent = counterparty,
                    description = description ?: "Statement Import ($provider)",
                    transactionReference = ref,
                    previousBalanceMinor = prevBalMinor,
                    balanceAfterMinor = newBalMinor,
                    transactionDate = parsedDate ?: System.currentTimeMillis(),
                    hasExplicitDate = parsedDate != null,
                    rawSms = line,
                    confidence = 0.96f,
                    source = TransactionSource.STATEMENT_IMPORT,
                    originalMessageIdentifier = statementIdentifier?.let { "$it#row$rowNum" } ?: "CSV#row$rowNum"
                )
            )
        }

        return StatementImportResult(
            parsedTransactions = results,
            skippedRows = skipped,
            warnings = warnings
        )
    }

    private fun normalizeHeader(raw: String): String {
        return raw.trim()
            .lowercase(Locale.ENGLISH)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
    }

    private class HeaderIndexMap(private val headers: List<String>) {
        private fun findFirst(vararg aliases: String): Int? {
            for (alias in aliases) {
                val exact = headers.indexOfFirst { it == alias }
                if (exact >= 0) return exact
            }
            for (alias in aliases) {
                val partial = headers.indexOfFirst { it.contains(alias) }
                if (partial >= 0) return partial
            }
            return null
        }

        val date = findFirst("date", "transaction_date", "txn_date", "posted_date", "value_date", "timestamp")
        val provider = findFirst("provider", "wallet", "account", "institution", "network")
        val type = findFirst("transaction_type", "type", "txn_type")
        val direction = findFirst("direction", "dr_cr", "flow")
        val amount = findFirst("principal_amount", "principal", "amount", "value")
        val debit = findFirst("debit", "withdrawal", "paid_out", "money_out")
        val credit = findFirst("credit", "deposit", "paid_in", "money_in")
        val fee = findFirst("fee", "transaction_fee", "charges", "service_charge")
        val levy = findFirst("levy", "gov_levy", "government_levy", "tax", "excise")
        val interest = findFirst("interest", "loan_interest")
        val penalty = findFirst("penalty", "late_fee", "surcharge")
        val otherCharges = findFirst("other_charges", "other_fee", "processing_fee", "maintenance_fee")
        val previousBalance = findFirst("previous_balance", "prev_balance", "opening_balance", "balance_before")
        val newBalance = findFirst("new_balance", "closing_balance", "balance_after", "available_balance", "balance")
        val reference = findFirst("reference", "ref", "transaction_reference", "tid", "txn_id")
        val description = findFirst("description", "narration", "details", "memo", "particulars")
        val counterparty = findFirst("counterparty", "merchant", "recipient", "sender", "payee")
        val category = findFirst("category", "category_name")
    }

    private fun splitCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    out.add(sb.toString())
                    sb.clear()
                }
                else -> sb.append(ch)
            }
            i++
        }
        out.add(sb.toString())
        return out
    }

    private fun parseAmountOrZero(raw: String): Long {
        val cleaned = raw.replace(Regex("[^0-9.]"), "")
        return if (cleaned.isBlank()) 0L else Money.parseToMinor(cleaned).coerceAtLeast(0L)
    }

    private fun parseSignedAmount(raw: String): Long {
        val trimmed = raw.trim()
        val negative = trimmed.startsWith("-") || (trimmed.startsWith("(") && trimmed.endsWith(")"))
        val mag = parseAmountOrZero(trimmed)
        return if (negative) -mag else mag
    }

    private fun parseOptionalSignedAmount(raw: String): Long? {
        val cleaned = raw.replace(Regex("[^0-9.-]"), "")
        if (cleaned.isBlank()) return null
        return parseSignedAmount(raw)
    }

    private fun normalizeProvider(raw: String): String {
        val up = raw.trim().uppercase(Locale.ENGLISH)
        return when {
            up.contains("AIRTEL") -> "AIRTEL"
            up.contains("MTN") || up.contains("MOMO") -> "MTN"
            up.contains("CARD") || up.contains("VISA") || up.contains("MASTERCARD") -> "CARD"
            up.contains("BANK") || up.contains("ZANACO") || up.contains("FNB") ||
                up.contains("STANBIC") || up.contains("ABSA") || up.contains("INDO") ||
                up.contains("ACCESS") || up.contains("UBA") -> "BANK"
            up == "AIRTEL" || up == "MTN" || up == "BANK" || up == "CARD" -> up
            else -> "BANK"
        }
    }

    private fun inferDirectionFromType(type: String?, desc: String?): String {
        val text = "${type.orEmpty()} ${desc.orEmpty()}".lowercase(Locale.ENGLISH)
        return if (text.contains("credit") || text.contains("deposit") || text.contains("incoming") ||
            text.contains("received") || text.contains("refund") || text.contains("reversal") ||
            text.contains("disbursement")
        ) "CREDIT" else "DEBIT"
    }

    private fun inferTransactionType(
        rawType: String?,
        direction: String,
        desc: String?,
        provider: String
    ): String {
        val up = rawType?.trim()?.uppercase(Locale.ENGLISH) ?: ""
        val known = setOf(
            "INCOMING_TRANSFER", "OUTGOING_TRANSFER", "MERCHANT_PAYMENT",
            "CASH_WITHDRAWAL", "CASH_DEPOSIT", "LOAN_DISBURSEMENT",
            "LOAN_REPAYMENT", "FEE", "REFUND", "REVERSAL", "FAILED"
        )
        if (up in known) return up
        val text = "$up ${desc.orEmpty()}".lowercase(Locale.ENGLISH)
        return when {
            text.contains("reversal") -> "REVERSAL"
            text.contains("refund") -> "REFUND"
            text.contains("loan") && direction == "CREDIT" -> "LOAN_DISBURSEMENT"
            text.contains("loan") -> "LOAN_REPAYMENT"
            text.contains("withdraw") || text.contains("atm") || text.contains("cash out") -> "CASH_WITHDRAWAL"
            text.contains("deposit") -> "CASH_DEPOSIT"
            text.contains("fee") || text.contains("charge") || text.contains("levy") ||
                text.contains("interest") || text.contains("penalty") -> "FEE"
            direction == "CREDIT" -> "INCOMING_TRANSFER"
            text.contains("transfer") -> "OUTGOING_TRANSFER"
            provider == "BANK" -> "OUTGOING_TRANSFER"
            else -> "MERCHANT_PAYMENT"
        }
    }
}
