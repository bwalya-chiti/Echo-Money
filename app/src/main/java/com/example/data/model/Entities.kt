package com.example.data.model

import androidx.room.Entity
import androidx.room.Ignore
import androidx.room.Index
import androidx.room.PrimaryKey

object ReconciliationStatus {
    const val VERIFIED = "VERIFIED"
    const val CALCULATED = "CALCULATED"
    const val ESTIMATED = "ESTIMATED"
    const val PENDING = "PENDING"
    const val UNRESOLVED = "UNRESOLVED"
    const val REVERSED = "REVERSED"
    const val DUPLICATE = "DUPLICATE"
}

object WalletReconciliationStatus {
    const val VERIFIED = "VERIFIED"
    const val PROVISIONAL = "PROVISIONAL"
    const val DISCREPANCY = "DISCREPANCY"
    const val UNRECONCILED = "UNRECONCILED"
}

object TransactionSource {
    const val SMS = "SMS"
    const val MANUAL = "MANUAL"
    const val STATEMENT_IMPORT = "STATEMENT_IMPORT"
    const val ADJUSTMENT = "ADJUSTMENT"
}

@Entity(
    tableName = "accounts",
    indices = [
        Index(value = ["provider"], unique = true),
        Index(value = ["accountCode"])
    ]
)
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val provider: String, // AIRTEL, MTN, BANK, CARD, CASH, LENDER, INTERNAL
    val accountCode: String = provider,
    val accountName: String,
    val accountType: String = "ASSET", // ASSET, LIABILITY, EQUITY, INCOME, EXPENSE
    val openingBalanceMinor: Long = 0L,
    val lastReportedBalanceMinor: Long? = null,
    val calculatedBalanceMinor: Long = 0L,
    val lastBalanceUpdate: Long? = null,
    val reconciliationStatus: String = WalletReconciliationStatus.UNRECONCILED,
    val isReconciled: Boolean = true,
    val reconciledAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    val openingBalance: Double
        get() = Money.toZmw(openingBalanceMinor)

    val lastReportedBalance: Double?
        get() = lastReportedBalanceMinor?.let { Money.toZmw(it) }

    val confirmedBalanceMinor: Long?
        get() = lastReportedBalanceMinor

    val calculatedBalance: Double
        get() = Money.toZmw(calculatedBalanceMinor)

    @Ignore
    constructor(
        id: Long = 0,
        provider: String,
        accountName: String,
        openingBalance: Double = 0.0,
        lastReportedBalance: Double? = null,
        lastBalanceUpdate: Long? = null,
        createdAt: Long = System.currentTimeMillis()
    ) : this(
        id = id,
        provider = provider,
        accountCode = provider,
        accountName = accountName,
        accountType = "ASSET",
        openingBalanceMinor = Money.fromZmw(openingBalance),
        lastReportedBalanceMinor = lastReportedBalance?.let { Money.fromZmw(it) },
        calculatedBalanceMinor = Money.fromZmw(openingBalance),
        lastBalanceUpdate = lastBalanceUpdate,
        reconciliationStatus = if (lastReportedBalance != null) WalletReconciliationStatus.VERIFIED else WalletReconciliationStatus.UNRECONCILED,
        isReconciled = true,
        reconciledAt = null,
        createdAt = createdAt
    )
}

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["provider", "transactionReference"]),
        Index(value = ["transactionDate"]),
        Index(value = ["isInternalTransfer"]),
        Index(value = ["transferGroupId"]),
        Index(value = ["status"]),
        Index(value = ["needsReview"]),
        Index(value = ["reconciliationStatus"])
    ]
)
data class Transaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long = 0,
    val provider: String, // AIRTEL, MTN, BANK, CARD, CASH
    val transactionReference: String? = null,
    val transactionType: String, // INCOMING_TRANSFER, OUTGOING_TRANSFER, MERCHANT_PAYMENT, CASH_WITHDRAWAL, CASH_DEPOSIT, LOAN_DISBURSEMENT, LOAN_REPAYMENT, FEE, BANK_CHARGE, CARD_PAYMENT, ATM_WITHDRAWAL, REFUND, REVERSAL, FAILED, BALANCE_UPDATE
    val direction: String = "DEBIT", // CREDIT, DEBIT, NONE
    val status: String = "SUCCESSFUL", // SUCCESSFUL, FAILED, PENDING, REVERSED, UNKNOWN, REVIEW_NEEDED, REJECTED
    val categoryId: Long = 0,
    val categoryName: String = "General",
    val amountMinor: Long = 0L, // Principal transaction amount in Ngwee
    val currency: String = "ZMW",
    val feeMinor: Long = 0L,
    val levyMinor: Long = 0L,
    val interestMinor: Long = 0L,
    val penaltyMinor: Long = 0L,
    val otherChargesMinor: Long = 0L,
    val totalDeductionMinor: Long = 0L,
    val netCreditMinor: Long = 0L,
    val previousBalanceMinor: Long? = null,
    val sender: String? = null,
    val recipient: String? = null,
    val merchantOrAgent: String? = null,
    val description: String? = null,
    val originalTransactionReference: String? = null,
    val transactionDate: Long = System.currentTimeMillis(),
    val detectedAt: Long = System.currentTimeMillis(),
    val balanceAfterMinor: Long? = null, // New / Confirmed balance after transaction
    val rawSms: String? = null,
    val classificationConfidence: Float = 1.0f,
    val isInternalTransfer: Boolean = false,
    val transferGroupId: String? = null,
    val needsReview: Boolean = false,
    val reviewReason: String? = null,
    val reconciliationStatus: String = ReconciliationStatus.PENDING, // VERIFIED, CALCULATED, ESTIMATED, PENDING, UNRESOLVED, REVERSED, DUPLICATE
    val source: String = TransactionSource.SMS, // SMS, MANUAL, STATEMENT_IMPORT, ADJUSTMENT
    val originalMessageIdentifier: String? = null,
    val appliedTariffRuleId: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    val amount: Double
        get() = Money.toZmw(amountMinor)

    val fee: Double
        get() = Money.toZmw(feeMinor)

    val levy: Double
        get() = Money.toZmw(levyMinor)

    val interest: Double
        get() = Money.toZmw(interestMinor)

    val penalty: Double
        get() = Money.toZmw(penaltyMinor)

    val otherCharges: Double
        get() = Money.toZmw(otherChargesMinor)

    val totalChargesMinor: Long
        get() = Money.totalChargesMinor(feeMinor, levyMinor, interestMinor, penaltyMinor, otherChargesMinor)

    val totalCharges: Double
        get() = Money.toZmw(totalChargesMinor)

    val effectiveTotalDeductionMinor: Long
        get() = when {
            direction == "DEBIT" && totalDeductionMinor > 0L -> totalDeductionMinor
            direction == "DEBIT" -> amountMinor + totalChargesMinor
            else -> 0L
        }

    val effectiveNetCreditMinor: Long
        get() = when {
            direction == "CREDIT" && netCreditMinor > 0L -> netCreditMinor
            direction == "CREDIT" -> (amountMinor - totalChargesMinor).coerceAtLeast(0L)
            else -> 0L
        }

    val totalDeduction: Double
        get() = Money.toZmw(effectiveTotalDeductionMinor)

    val netCredit: Double
        get() = Money.toZmw(effectiveNetCreditMinor)

    val previousBalance: Double?
        get() = previousBalanceMinor?.let { Money.toZmw(it) }

    val balanceAfter: Double?
        get() = balanceAfterMinor?.let { Money.toZmw(it) }

    @Ignore
    constructor(
        id: Long = 0,
        accountId: Long = 0,
        provider: String,
        transactionReference: String? = null,
        transactionType: String,
        direction: String = "DEBIT",
        status: String = "SUCCESSFUL",
        categoryId: Long = 0,
        categoryName: String = "General",
        amount: Double = 0.0,
        currency: String = "ZMW",
        fee: Double = 0.0,
        sender: String? = null,
        recipient: String? = null,
        merchantOrAgent: String? = null,
        description: String? = null,
        originalTransactionReference: String? = null,
        transactionDate: Long = System.currentTimeMillis(),
        detectedAt: Long = System.currentTimeMillis(),
        balanceAfter: Double? = null,
        rawSms: String? = null,
        classificationConfidence: Float = 1.0f,
        isInternalTransfer: Boolean = false,
        transferGroupId: String? = null,
        needsReview: Boolean = false,
        reviewReason: String? = null,
        createdAt: Long = System.currentTimeMillis()
    ) : this(
        id = id,
        accountId = accountId,
        provider = provider,
        transactionReference = transactionReference,
        transactionType = transactionType,
        direction = direction,
        status = status,
        categoryId = categoryId,
        categoryName = categoryName,
        amountMinor = Money.fromZmw(amount),
        currency = currency,
        feeMinor = Money.fromZmw(fee),
        levyMinor = 0L,
        interestMinor = 0L,
        penaltyMinor = 0L,
        otherChargesMinor = 0L,
        totalDeductionMinor = if (direction.equals("DEBIT", ignoreCase = true)) Money.fromZmw(amount) + Money.fromZmw(fee) else 0L,
        netCreditMinor = if (direction.equals("CREDIT", ignoreCase = true)) (Money.fromZmw(amount) - Money.fromZmw(fee)).coerceAtLeast(0L) else 0L,
        previousBalanceMinor = null,
        sender = sender,
        recipient = recipient,
        merchantOrAgent = merchantOrAgent,
        description = description,
        originalTransactionReference = originalTransactionReference,
        transactionDate = transactionDate,
        detectedAt = detectedAt,
        balanceAfterMinor = balanceAfter?.let { Money.fromZmw(it) },
        rawSms = rawSms,
        classificationConfidence = classificationConfidence,
        isInternalTransfer = isInternalTransfer,
        transferGroupId = transferGroupId,
        needsReview = needsReview,
        reviewReason = reviewReason,
        reconciliationStatus = if (status == "REVERSED") ReconciliationStatus.REVERSED else if (balanceAfter != null) ReconciliationStatus.VERIFIED else ReconciliationStatus.CALCULATED,
        source = if (rawSms.isNullOrBlank()) TransactionSource.MANUAL else TransactionSource.SMS,
        originalMessageIdentifier = null,
        appliedTariffRuleId = null,
        createdAt = createdAt
    )
}

@Entity(
    tableName = "journal_entries",
    indices = [
        Index(value = ["transactionId"]),
        Index(value = ["entryDate"])
    ]
)
data class JournalEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionId: Long? = null,
    val entryDate: Long = System.currentTimeMillis(),
    val description: String,
    val sourceReference: String? = null,
    val postedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "journal_lines",
    indices = [
        Index(value = ["journalEntryId"]),
        Index(value = ["accountId"]),
        Index(value = ["accountCode"])
    ]
)
data class JournalLine(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val journalEntryId: Long,
    val accountId: Long,
    val accountCode: String,
    val debitMinor: Long = 0L,
    val creditMinor: Long = 0L,
    val description: String? = null
)

@Entity(
    tableName = "transaction_relationships",
    indices = [
        Index(value = ["sourceTransactionId"]),
        Index(value = ["targetTransactionId"]),
        Index(value = ["relationshipType"])
    ]
)
data class TransactionRelationship(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val relationshipType: String, // INTERNAL_TRANSFER, REVERSAL_REFUND, LOAN_REPAYMENT, CASH_WITHDRAWAL_DUAL_ENTRY, PARENT_FEE
    val sourceTransactionId: Long,
    val targetTransactionId: Long? = null,
    val matchingEvidence: String,
    val confidence: Float = 1.0f,
    val status: String = "CONFIRMED_AUTO", // CONFIRMED_AUTO, CONFIRMED_USER, PROBABLE, UNMATCHED, REJECTED
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "audit_events",
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["eventType"])
    ]
)
data class AuditEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eventType: String, // SMS_RECEIVED, PARSED, POSTED, DUPLICATE_DETECTED, RELATIONSHIP_CREATED, RECONCILED, ROLLBACK, DISCREPANCY_DETECTED, BALANCE_ADJUSTMENT
    val recordTable: String,
    val recordId: Long? = null,
    val details: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "reconciliation_discrepancies",
    indices = [
        Index(value = ["provider"]),
        Index(value = ["isResolved"])
    ]
)
data class ReconciliationDiscrepancy(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val provider: String,
    val reportedBalanceMinor: Long,
    val calculatedBalanceMinor: Long,
    val discrepancyMinor: Long,
    val transactionReference: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val isResolved: Boolean = false,
    val resolutionNotes: String? = null,
    val explanation: String? = null,
    val suspectedCause: String? = null // MISSING_FEES, POSSIBLE_DUPLICATE, MISSING_REVERSAL, MISSING_TRANSACTION, UNKNOWN
)

@Entity(
    tableName = "tariff_rules",
    indices = [
        Index(value = ["provider", "transactionType"]),
        Index(value = ["isActive"])
    ]
)
data class TariffRule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val provider: String, // AIRTEL, MTN, BANK, CARD
    val transactionType: String, // OUTGOING_TRANSFER, CASH_WITHDRAWAL, MERCHANT_PAYMENT, LOAN_REPAYMENT, BANK_CHARGE, ATM_WITHDRAWAL, ALL
    val minimumAmountMinor: Long = 0L,
    val maximumAmountMinor: Long = Long.MAX_VALUE,
    val feeMinor: Long = 0L,
    val levyMinor: Long = 0L,
    val effectiveFrom: Long = 0L,
    val effectiveUntil: Long? = null,
    val source: String = "USER_DEFINED", // USER_DEFINED, IMPORTED_TARIFF
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
) {
    val totalRuleChargeMinor: Long
        get() = feeMinor + levyMinor
}

@Entity(
    tableName = "reconciliation_records",
    indices = [
        Index(value = ["transactionId"]),
        Index(value = ["walletId"]),
        Index(value = ["provider"]),
        Index(value = ["status"])
    ]
)
data class ReconciliationRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionId: Long? = null,
    val walletId: Long = 0L,
    val provider: String,
    val expectedBalanceMinor: Long,
    val confirmedBalanceMinor: Long,
    val discrepancyAmountMinor: Long,
    val reconciliationMethod: String, // CONFIRMED_BALANCE_PAIR, STATED_CHARGES, TARIFF_ESTIMATE, MANUAL_ADJUSTMENT, OUT_OF_ORDER_RECHECK
    val status: String, // VERIFIED, CALCULATED, ESTIMATED, PENDING, UNRESOLVED, REVERSED, DUPLICATE
    val notes: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "balance_adjustments",
    indices = [
        Index(value = ["walletId"]),
        Index(value = ["provider"]),
        Index(value = ["timestamp"])
    ]
)
data class BalanceAdjustment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val walletId: Long = 0L,
    val provider: String,
    val previousBalanceMinor: Long,
    val adjustedBalanceMinor: Long,
    val differenceMinor: Long,
    val reason: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "categories")
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val categoryType: String, // INCOME, EXPENSE, SPECIAL
    val isDefault: Boolean = true,
    val icon: String = "category"
)

@Entity(
    tableName = "sms_processing",
    indices = [Index(value = ["messageHash"], unique = true)]
)
data class SmsLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val messageHash: String,
    val provider: String,
    val sender: String = "",
    val processingStatus: String, // RECEIVED, STORED, PARSING, PARSED, VALIDATED, MATCHED, POSTED, DUPLICATE, REQUIRES_REVIEW, FAILED_PROCESSING, IGNORED_NON_TXN
    val errorMessage: String? = null,
    val rawBody: String,
    val receivedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "internal_transfers")
data class InternalTransfer(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceTransactionId: Long,
    val destinationTransactionId: Long,
    val amountMinor: Long,
    val status: String = "MATCHED",
    val createdAt: Long = System.currentTimeMillis()
) {
    val amount: Double
        get() = Money.toZmw(amountMinor)

    @Ignore
    constructor(
        id: Long = 0,
        sourceTransactionId: Long,
        destinationTransactionId: Long,
        amount: Double,
        status: String = "MATCHED",
        createdAt: Long = System.currentTimeMillis()
    ) : this(
        id = id,
        sourceTransactionId = sourceTransactionId,
        destinationTransactionId = destinationTransactionId,
        amountMinor = Money.fromZmw(amount),
        status = status,
        createdAt = createdAt
    )
}

@Entity(tableName = "app_settings")
data class AppSetting(
    @PrimaryKey val settingKey: String,
    val settingValue: String
)
