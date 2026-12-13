package com.example.data.accounting

import com.example.data.AppDatabase
import com.example.data.model.Account
import com.example.data.model.AuditEvent
import com.example.data.model.JournalEntry
import com.example.data.model.JournalLine
import com.example.data.model.ReconciliationStatus
import com.example.data.model.Transaction

object AccountingEngine {

    // Standard Account Codes
    const val ASSET_AIRTEL = "ASSET_AIRTEL"
    const val ASSET_MTN = "ASSET_MTN"
    const val ASSET_BANK = "ASSET_BANK"
    const val ASSET_CARD = "ASSET_CARD"
    const val ASSET_CASH = "ASSET_CASH"

    const val LIAB_NASOVA = "LIAB_NASOVA"
    const val LIAB_FIKILIZA = "LIAB_FIKILIZA"
    const val LIAB_LOAN_GENERAL = "LIAB_LOAN_GENERAL"

    const val EQUITY_OPENING = "EQUITY_OPENING"
    const val EQUITY_RECONCILIATION = "EQUITY_RECONCILIATION"

    const val INC_TRANSFERS = "INC_TRANSFERS"
    const val INC_CASH_DEPOSIT = "INC_CASH_DEPOSIT"
    const val INC_SALARY = "INC_SALARY"
    const val INC_BUSINESS = "INC_BUSINESS"
    const val INC_OTHER = "INC_OTHER"

    const val EXP_MERCHANT = "EXP_MERCHANT"
    const val EXP_P2P = "EXP_P2P"
    const val EXP_WITHDRAWAL = "EXP_WITHDRAWAL"
    const val EXP_AIRTIME = "EXP_AIRTIME"
    const val EXP_DATA = "EXP_DATA"
    const val EXP_UTILITIES = "EXP_UTILITIES"
    const val EXP_FEES = "EXP_FEES"
    const val EXP_LEVIES = "EXP_LEVIES"
    const val EXP_LOAN_INTEREST = "EXP_LOAN_INTEREST"
    const val EXP_PENALTIES = "EXP_PENALTIES"
    const val EXP_OTHER_CHARGES = "EXP_OTHER_CHARGES"
    const val EXP_GENERAL = "EXP_GENERAL"

    const val CLEARING_TRANSFER = "CLEARING_TRANSFER"
    const val CLEARING_LOAN_REPAYMENT = "CLEARING_LOAN_REPAYMENT"

    fun getWalletAccountCode(provider: String): String {
        return when (provider.uppercase().trim()) {
            "AIRTEL" -> ASSET_AIRTEL
            "MTN" -> ASSET_MTN
            "BANK" -> ASSET_BANK
            "CARD" -> ASSET_CARD
            "CASH" -> ASSET_CASH
            else -> "ASSET_${provider.uppercase().trim()}"
        }
    }

    private fun getWalletDisplayName(provider: String): String {
        return when (provider.uppercase().trim()) {
            "AIRTEL" -> "Airtel Money Zambia"
            "MTN" -> "MTN Mobile Money Zambia"
            "BANK" -> "Bank Account"
            "CARD" -> "Debit / Credit Card"
            "CASH" -> "Cash Account"
            else -> "${provider.uppercase().trim()} Wallet"
        }
    }

    private fun getExpenseAccountCode(categoryName: String): String {
        val lower = categoryName.lowercase()
        return when {
            lower.contains("interest") -> EXP_LOAN_INTEREST
            lower.contains("penalty") || lower.contains("late") -> EXP_PENALTIES
            lower.contains("levy") || lower.contains("tax") -> EXP_LEVIES
            lower.contains("withdraw") || lower.contains("cash out") || lower.contains("atm") -> EXP_WITHDRAWAL
            lower.contains("data") || lower.contains("bundle") || lower.contains("internet") -> EXP_DATA
            lower.contains("airtime") -> EXP_AIRTIME
            lower.contains("merchant") || lower.contains("pos") -> EXP_MERCHANT
            lower.contains("p2p") || lower.contains("person") || lower.contains("sent") -> EXP_P2P
            lower.contains("utility") || lower.contains("bill") || lower.contains("electricity") -> EXP_UTILITIES
            lower.contains("bank charge") || lower.contains("card fee") -> EXP_OTHER_CHARGES
            lower.contains("fee") || lower.contains("charge") -> EXP_FEES
            else -> EXP_GENERAL
        }
    }

    private fun getIncomeAccountCode(categoryName: String): String {
        val lower = categoryName.lowercase()
        return when {
            lower.contains("deposit") -> INC_CASH_DEPOSIT
            lower.contains("salary") || lower.contains("wage") -> INC_SALARY
            lower.contains("business") || lower.contains("sales") -> INC_BUSINESS
            else -> INC_TRANSFERS
        }
    }

    /**
     * Posts double-entry journal lines for a transaction, separating Principal from
     * Fee, Government Levy, Interest, Penalty, and Other Charges.
     * Enforces the fundamental invariant: Total Debits == Total Credits.
     */
    suspend fun postTransaction(database: AppDatabase, transaction: Transaction): JournalEntry? {
        if ((transaction.status != "SUCCESSFUL" && transaction.status != "REVERSED") ||
            transaction.direction == "NONE" ||
            transaction.reconciliationStatus == ReconciliationStatus.DUPLICATE ||
            (transaction.amountMinor <= 0L && transaction.totalChargesMinor <= 0L)
        ) {
            return null
        }

        val journalDao = database.journalDao()
        val accountDao = database.accountDao()
        val auditEventDao = database.auditEventDao()

        // Ensure core mobile-money accounts and the transaction's wallet account exist
        ensureAccountExists(accountDao, ASSET_AIRTEL, "Airtel Money Zambia", "ASSET")
        ensureAccountExists(accountDao, ASSET_MTN, "MTN Mobile Money Zambia", "ASSET")

        val normalizedProvider = transaction.provider.uppercase().trim()
        val walletAccountCode = getWalletAccountCode(normalizedProvider)
        val walletAccount = ensureAccountExists(
            accountDao,
            walletAccountCode,
            getWalletDisplayName(normalizedProvider),
            "ASSET"
        )

        val journalEntry = JournalEntry(
            transactionId = transaction.id,
            entryDate = transaction.transactionDate,
            description = transaction.description ?: "${transaction.transactionType} via $normalizedProvider",
            sourceReference = transaction.transactionReference
        )

        val entryId = journalDao.insertJournalEntry(journalEntry)
        val lines = mutableListOf<JournalLine>()

        if (transaction.amountMinor > 0L) {
            when (transaction.transactionType.uppercase()) {
                "INCOMING_TRANSFER" -> {
                    if (transaction.isInternalTransfer) {
                        val clearingAccount = ensureAccountExists(accountDao, CLEARING_TRANSFER, "Internal Transfer Clearing", "ASSET")
                        lines.add(JournalLine(journalEntryId = entryId, accountId = walletAccount.id, accountCode = walletAccountCode, debitMinor = transaction.amountMinor, creditMinor = 0L, description = "Received internal transfer"))
                        lines.add(JournalLine(journalEntryId = entryId, accountId = clearingAccount.id, accountCode = CLEARING_TRANSFER, debitMinor = 0L, creditMinor = transaction.amountMinor, description = "Transfer clearing credit"))
                    } else {
                        val incomeCode = getIncomeAccountCode(transaction.categoryName)
                        val incomeAccount = ensureAccountExists(accountDao, incomeCode, transaction.categoryName, "INCOME")
                        lines.add(JournalLine(journalEntryId = entryId, accountId = walletAccount.id, accountCode = walletAccountCode, debitMinor = transaction.amountMinor, creditMinor = 0L, description = "Wallet credited"))
                        lines.add(JournalLine(journalEntryId = entryId, accountId = incomeAccount.id, accountCode = incomeCode, debitMinor = 0L, creditMinor = transaction.amountMinor, description = "Income recognized"))
                    }
                }

                "OUTGOING_TRANSFER", "MERCHANT_PAYMENT" -> {
                    if (transaction.isInternalTransfer) {
                        val clearingAccount = ensureAccountExists(accountDao, CLEARING_TRANSFER, "Internal Transfer Clearing", "ASSET")
                        lines.add(JournalLine(journalEntryId = entryId, accountId = clearingAccount.id, accountCode = CLEARING_TRANSFER, debitMinor = transaction.amountMinor, creditMinor = 0L, description = "Transfer clearing debit"))
                        lines.add(JournalLine(journalEntryId = entryId, accountId = walletAccount.id, accountCode = walletAccountCode, debitMinor = 0L, creditMinor = transaction.amountMinor, description = "Wallet debited"))
                    } else {
                        val expCode = getExpenseAccountCode(transaction.categoryName)
                        val expAccount = ensureAccountExists(accountDao, expCode, transaction.categoryName, "EXPENSE")
                        lines.add(JournalLine(journalEntryId = entryId, accountId = expAccount.id, accountCode = expCode, debitMinor = transaction.amountMinor, creditMinor = 0L, description = "Expense recognized"))
                        lines.add(JournalLine(journalEntryId = entryId, accountId = walletAccount.id, accountCode = walletAccountCode, debitMinor = 0L, creditMinor = transaction.amountMinor, description = "Wallet debited"))
                    }
                }

                "CASH_WITHDRAWAL" -> {
                    // Money withdrawn from mobile money is treated as spent immediately (no Cash in Hand tracking).
                    val withdrawalExpAccount = ensureAccountExists(accountDao, EXP_WITHDRAWAL, "Cash Withdrawal", "EXPENSE")
                    lines.add(JournalLine(journalEntryId = entryId, accountId = withdrawalExpAccount.id, accountCode = EXP_WITHDRAWAL, debitMinor = transaction.amountMinor, creditMinor = 0L, description = "Cash withdrawal spent immediately"))
                    lines.add(JournalLine(journalEntryId = entryId, accountId = walletAccount.id, accountCode = walletAccountCode, debitMinor = 0L, creditMinor = transaction.amountMinor, description = "Wallet withdrawal"))
                }

                "CASH_DEPOSIT" -> {
                    val depositIncomeAccount = ensureAccountExists(accountDao, INC_CASH_DEPOSIT, "Cash Deposit", "INCOME")
                    lines.add(JournalLine(journalEntryId = entryId, accountId = walletAccount.id, accountCode = walletAccountCode, debitMinor = transaction.amountMinor, creditMinor = 0L, description = "Wallet deposit"))
                    lines.add(JournalLine(journalEntryId = entryId, accountId = depositIncomeAccount.id, accountCode = INC_CASH_DEPOSIT, debitMinor = 0L, creditMinor = transaction.amountMinor, description = "Cash deposited into wallet"))
                }

                "LOAN_DISBURSEMENT" -> {
                    val liabCode = when {
                        transaction.sender?.contains("FIKILIZA", ignoreCase = true) == true -> LIAB_FIKILIZA
                        transaction.sender?.contains("NASOVA", ignoreCase = true) == true -> LIAB_NASOVA
                        else -> LIAB_LOAN_GENERAL
                    }
                    val liabAccount = ensureAccountExists(accountDao, liabCode, transaction.sender ?: "Loan Liability", "LIABILITY")
                    lines.add(JournalLine(journalEntryId = entryId, accountId = walletAccount.id, accountCode = walletAccountCode, debitMinor = transaction.amountMinor, creditMinor = 0L, description = "Loan funds received into wallet"))
                    lines.add(JournalLine(journalEntryId = entryId, accountId = liabAccount.id, accountCode = liabCode, debitMinor = 0L, creditMinor = transaction.amountMinor, description = "Loan liability incurred"))
                }

                "LOAN_REPAYMENT" -> {
                    val liabCode = when {
                        transaction.recipient?.contains("FIKILIZA", ignoreCase = true) == true -> LIAB_FIKILIZA
                        transaction.recipient?.contains("NASOVA", ignoreCase = true) == true -> LIAB_NASOVA
                        else -> CLEARING_LOAN_REPAYMENT
                    }
                    val liabAccount = ensureAccountExists(accountDao, liabCode, "Loan Repayment", "LIABILITY")
                    lines.add(JournalLine(journalEntryId = entryId, accountId = liabAccount.id, accountCode = liabCode, debitMinor = transaction.amountMinor, creditMinor = 0L, description = "Loan liability principal reduction"))
                    lines.add(JournalLine(journalEntryId = entryId, accountId = walletAccount.id, accountCode = walletAccountCode, debitMinor = 0L, creditMinor = transaction.amountMinor, description = "Wallet debited for loan repayment principal"))
                }

                "FEE" -> {
                    val feeExpCode = getExpenseAccountCode(transaction.categoryName)
                    val feeExpAccount = ensureAccountExists(accountDao, feeExpCode, transaction.categoryName, "EXPENSE")
                    lines.add(JournalLine(journalEntryId = entryId, accountId = feeExpAccount.id, accountCode = feeExpCode, debitMinor = transaction.amountMinor, creditMinor = 0L, description = "Standalone fee/charge recognized"))
                    lines.add(JournalLine(journalEntryId = entryId, accountId = walletAccount.id, accountCode = walletAccountCode, debitMinor = 0L, creditMinor = transaction.amountMinor, description = "Wallet debited for charge"))
                }

                "REVERSAL", "REFUND" -> {
                    if (transaction.direction == "DEBIT") {
                        val incCode = getIncomeAccountCode(transaction.categoryName)
                        val incAccount = ensureAccountExists(accountDao, incCode, transaction.categoryName, "INCOME")
                        lines.add(JournalLine(journalEntryId = entryId, accountId = incAccount.id, accountCode = incCode, debitMinor = transaction.amountMinor, creditMinor = 0L, description = "Income reversed"))
                        lines.add(JournalLine(journalEntryId = entryId, accountId = walletAccount.id, accountCode = walletAccountCode, debitMinor = 0L, creditMinor = transaction.amountMinor, description = "Wallet debited via reversal"))
                    } else {
                        val expCode = getExpenseAccountCode(transaction.categoryName)
                        val expAccount = ensureAccountExists(accountDao, expCode, transaction.categoryName, "EXPENSE")
                        lines.add(JournalLine(journalEntryId = entryId, accountId = walletAccount.id, accountCode = walletAccountCode, debitMinor = transaction.amountMinor, creditMinor = 0L, description = "Wallet re-credited via reversal"))
                        lines.add(JournalLine(journalEntryId = entryId, accountId = expAccount.id, accountCode = expCode, debitMinor = 0L, creditMinor = transaction.amountMinor, description = "Expense reversed"))
                    }
                }

                else -> {
                    if (transaction.direction == "CREDIT") {
                        val incomeAccount = ensureAccountExists(accountDao, INC_OTHER, "Other Income", "INCOME")
                        lines.add(JournalLine(journalEntryId = entryId, accountId = walletAccount.id, accountCode = walletAccountCode, debitMinor = transaction.amountMinor, creditMinor = 0L, description = "Credit"))
                        lines.add(JournalLine(journalEntryId = entryId, accountId = incomeAccount.id, accountCode = INC_OTHER, debitMinor = 0L, creditMinor = transaction.amountMinor, description = "Income"))
                    } else {
                        val expAccount = ensureAccountExists(accountDao, EXP_GENERAL, "General Expense", "EXPENSE")
                        lines.add(JournalLine(journalEntryId = entryId, accountId = expAccount.id, accountCode = EXP_GENERAL, debitMinor = transaction.amountMinor, creditMinor = 0L, description = "Expense"))
                        lines.add(JournalLine(journalEntryId = entryId, accountId = walletAccount.id, accountCode = walletAccountCode, debitMinor = 0L, creditMinor = transaction.amountMinor, description = "Debit"))
                    }
                }
            }
        }

        // Separate charge component journal lines
        suspend fun addChargePair(chargeMinor: Long, expCode: String, expName: String, label: String) {
            if (chargeMinor <= 0L) return
            val expAccount = ensureAccountExists(accountDao, expCode, expName, "EXPENSE")
            lines.add(JournalLine(journalEntryId = entryId, accountId = expAccount.id, accountCode = expCode, debitMinor = chargeMinor, creditMinor = 0L, description = label))
            lines.add(JournalLine(journalEntryId = entryId, accountId = walletAccount.id, accountCode = walletAccountCode, debitMinor = 0L, creditMinor = chargeMinor, description = "Wallet $label debit"))
        }

        addChargePair(transaction.feeMinor, EXP_FEES, "Transaction Fees", "Transaction fee charge")
        addChargePair(transaction.levyMinor, EXP_LEVIES, "Government Levies & Taxes", "Government levy/tax charge")
        addChargePair(transaction.interestMinor, EXP_LOAN_INTEREST, "Loan & Overdraft Interest", "Interest charge")
        addChargePair(transaction.penaltyMinor, EXP_PENALTIES, "Penalties & Late Fees", "Penalty/late fee charge")
        addChargePair(transaction.otherChargesMinor, EXP_OTHER_CHARGES, "Other Service Charges", "Service/processing charge")

        // STRICT INVARIANT ENFORCEMENT: Total Debits MUST equal Total Credits
        val totalDebits = lines.sumOf { it.debitMinor }
        val totalCredits = lines.sumOf { it.creditMinor }
        check(totalDebits == totalCredits) {
            "Accounting Invariant Violation: Debits ($totalDebits) != Credits ($totalCredits) for Txn ${transaction.id}"
        }

        journalDao.insertJournalLines(lines)

        auditEventDao.insertAuditEvent(
            AuditEvent(
                eventType = "JOURNAL_POSTED",
                recordTable = "journal_entries",
                recordId = entryId,
                details = "Posted ${lines.size} journal lines for TID ${transaction.transactionReference ?: transaction.id} ($totalDebits minor units)"
            )
        )

        return journalEntry.copy(id = entryId)
    }

    private suspend fun ensureAccountExists(
        accountDao: com.example.data.dao.AccountDao,
        code: String,
        name: String,
        type: String
    ): Account {
        val existingByCode = accountDao.getAccountByCode(code)
        if (existingByCode != null) return existingByCode
        val provider = if (code.startsWith("ASSET_")) code.removePrefix("ASSET_") else "INTERNAL"
        if (code.startsWith("ASSET_")) {
            val existingByProvider = accountDao.getAccountByProvider(provider)
            if (existingByProvider != null) return existingByProvider
        }
        val newAccount = Account(
            provider = provider,
            accountCode = code,
            accountName = name,
            accountType = type,
            openingBalanceMinor = 0L
        )
        val id = accountDao.insertAccount(newAccount)
        if (id > 0L) return newAccount.copy(id = id)
        return accountDao.getAccountByCode(code)
            ?: accountDao.getAccountByProvider(provider)
            ?: newAccount
    }
}
