package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.AppDatabase
import com.example.data.accounting.AccountingEngine
import com.example.data.accounting.ReconciliationEngine
import com.example.data.model.Account
import com.example.data.model.AppSetting
import com.example.data.model.AuditEvent
import com.example.data.model.Category
import com.example.data.model.InternalTransfer
import com.example.data.model.JournalLine
import com.example.data.model.Money
import com.example.data.model.ReconciliationDiscrepancy
import com.example.data.model.SmsLog
import com.example.data.model.Transaction
import com.example.data.model.TransactionRelationship
import com.example.parser.ParsedTransaction
import com.example.parser.SmsMessageClassifier
import com.example.parser.SmsParsingEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed class IngestionResult {
    data class Success(val transaction: Transaction, val isInternalTransfer: Boolean) : IngestionResult()
    data class Merged(val transaction: Transaction, val reason: String) : IngestionResult()
    data class BalanceUpdated(val provider: String, val newBalanceMinor: Long) : IngestionResult() {
        val newBalance: Double get() = Money.toZmw(newBalanceMinor)
    }
    data class Duplicate(val reason: String) : IngestionResult()
    data class Failed(val error: String) : IngestionResult()
    data class ReviewNeeded(val transaction: Transaction) : IngestionResult()
}

class TransactionRepository(private val database: AppDatabase) {

    private val ledgerMutex = Mutex()

    private val accountDao = database.accountDao()
    private val transactionDao = database.transactionDao()
    private val journalDao = database.journalDao()
    private val transactionRelationshipDao = database.transactionRelationshipDao()
    private val auditEventDao = database.auditEventDao()
    private val discrepancyDao = database.reconciliationDiscrepancyDao()
    private val categoryDao = database.categoryDao()
    private val smsLogDao = database.smsLogDao()
    private val internalTransferDao = database.internalTransferDao()
    private val appSettingDao = database.appSettingDao()

    val accountsFlow: Flow<List<Account>> = accountDao.getAllAccountsFlow()
    val transactionsFlow: Flow<List<Transaction>> = transactionDao.getAllTransactionsFlow()
    val categoriesFlow: Flow<List<Category>> = categoryDao.getAllCategoriesFlow()
    val smsLogsFlow: Flow<List<SmsLog>> = smsLogDao.getAllLogsFlow()
    val internalTransfersFlow: Flow<List<InternalTransfer>> = internalTransferDao.getAllTransfersFlow()
    val reviewNeededFlow: Flow<List<Transaction>> = transactionDao.getTransactionsNeedingReviewFlow()
    val discrepanciesFlow: Flow<List<ReconciliationDiscrepancy>> = discrepancyDao.getUnresolvedDiscrepanciesFlow()
    val auditEventsFlow: Flow<List<AuditEvent>> = auditEventDao.getAllAuditEventsFlow()

    suspend fun getAccounts(): List<Account> = withContext(Dispatchers.IO) {
        accountDao.getAllAccounts()
    }

    suspend fun getTransactions(): List<Transaction> = withContext(Dispatchers.IO) {
        transactionDao.getAllTransactions()
    }

    suspend fun verifyAndRepairLedger() = withContext(Dispatchers.IO) {
        ledgerMutex.withLock {
            database.withTransaction {
                ReconciliationEngine.repairAndSyncLedger(database)
            }
        }
    }

    /**
     * When a wallet has never been manually reconciled (openingBalanceMinor == 0 and reconciledAt == null)
     * and every anchored SMS in history forms a clean, gap-free mathematical chain, automatically sets the
     * implied starting balance before the oldest SMS so the calculated balance matches the latest SMS cleanly.
     */
    suspend fun autoCalibrateOpeningBalancesIfClean(): Int = withContext(Dispatchers.IO) {
        ledgerMutex.withLock {
            database.withTransaction {
                val allTxns = transactionDao.getAllTransactions()
                var calibratedCount = 0
                val now = System.currentTimeMillis()
                for (provider in listOf("AIRTEL", "MTN")) {
                    val acc = accountDao.getAccountByProvider(provider) ?: continue
                    val reported = acc.lastReportedBalanceMinor ?: continue
                    if (acc.openingBalanceMinor != 0L || acc.reconciledAt != null) continue

                    val report = ReconciliationEngine.analyzeWalletIntegrity(
                        provider = provider,
                        openingBalanceMinor = acc.openingBalanceMinor,
                        lastReportedBalanceMinor = reported,
                        transactions = allTxns
                    )
                    val impliedOpening = report.impliedOpeningFromLatestSmsMinor ?: continue
                    if (!report.hasChainGaps && report.anchoredTransactionCount > 0 && impliedOpening >= 0L) {
                        accountDao.updateOpeningBalanceMinor(provider, impliedOpening)
                        accountDao.markReconciledMinor(provider, reported, now)
                        discrepancyDao.resolveAllForProvider(
                            provider,
                            "Auto-calibrated opening balance to ${Money.format(impliedOpening)} from clean SMS history"
                        )
                        auditEventDao.insertAuditEvent(
                            AuditEvent(
                                eventType = "AUTO_OPENING_CALIBRATED",
                                recordTable = "accounts",
                                recordId = acc.id,
                                details = "Initialized $provider starting balance to ${Money.format(impliedOpening)} across ${report.postedTransactionCount} verified SMS"
                            )
                        )
                        calibratedCount++
                    }
                }
                calibratedCount
            }
        }
    }

    suspend fun updateOpeningBalance(provider: String, balance: Double) =
        updateOpeningBalanceMinor(provider, Money.fromZmw(balance))

    suspend fun updateOpeningBalanceMinor(provider: String, minor: Long) = withContext(Dispatchers.IO) {
        ledgerMutex.withLock {
            database.withTransaction {
                val normalizedProvider = provider.uppercase(Locale.ENGLISH).trim()
                ReconciliationEngine.repairAndSyncLedger(database)
                accountDao.updateOpeningBalanceMinor(normalizedProvider, minor)
                val account = accountDao.getAccountByProvider(normalizedProvider)
                if (account?.lastReportedBalanceMinor != null) {
                    ReconciliationEngine.auditBalanceAgainstSms(
                        database,
                        normalizedProvider,
                        account.lastReportedBalanceMinor,
                        "MANUAL_OPENING_UPDATE",
                        System.currentTimeMillis()
                    )
                } else {
                    accountDao.updateIsReconciled(normalizedProvider, true)
                    discrepancyDao.resolveAllForProvider(
                        normalizedProvider,
                        "Starting balance updated to ${Money.format(minor)}"
                    )
                }
                auditEventDao.insertAuditEvent(
                    AuditEvent(
                        eventType = "OPENING_BALANCE_UPDATED",
                        recordTable = "accounts",
                        recordId = null,
                        details = "Opening balance for $normalizedProvider set to ${Money.format(minor)}"
                    )
                )
            }
        }
    }

    suspend fun reconcileAccount(provider: String, targetBalance: Double) =
        reconcileAccountMinor(provider, Money.fromZmw(targetBalance))

    suspend fun reconcileAccountMinor(provider: String, targetMinor: Long) = withContext(Dispatchers.IO) {
        ledgerMutex.withLock {
            database.withTransaction {
                val normalizedProvider = provider.uppercase(Locale.ENGLISH).trim()
                ReconciliationEngine.repairAndSyncLedger(database)
                val netMovementMinor = ReconciliationEngine.calculateNetLedgerMovementMinor(database, normalizedProvider)
                val neededOpeningMinor = targetMinor - netMovementMinor
                val now = System.currentTimeMillis()

                accountDao.updateOpeningBalanceMinor(normalizedProvider, neededOpeningMinor)
                accountDao.markReconciledMinor(normalizedProvider, targetMinor, now)
                // Preserve existing SMS timestamp anchor instead of overwriting with 'now',
                // so future SMS arriving with carrier clock skew or same-day timestamps still update lastReportedBalanceMinor cleanly.
                discrepancyDao.resolveAllForProvider(
                    normalizedProvider,
                    "Reconciled to ${Money.format(targetMinor)} (opening adjusted to ${Money.format(neededOpeningMinor)})"
                )
                auditEventDao.insertAuditEvent(
                    AuditEvent(
                        eventType = "RECONCILED",
                        recordTable = "accounts",
                        recordId = null,
                        details = "Account $normalizedProvider reconciled to ${Money.format(targetMinor)} (opening balance set to ${Money.format(neededOpeningMinor)})"
                    )
                )
            }
        }
    }

    private suspend fun reAuditAccountIfNeeded(provider: String, reference: String?, timestamp: Long) {
        val normalizedProvider = provider.uppercase(Locale.ENGLISH).trim()
        val account = accountDao.getAccountByProvider(normalizedProvider) ?: return
        if (account.lastReportedBalanceMinor != null) {
            ReconciliationEngine.auditBalanceAgainstSms(
                database,
                normalizedProvider,
                account.lastReportedBalanceMinor,
                reference,
                timestamp
            )
        } else {
            accountDao.updateIsReconciled(normalizedProvider, true)
        }
    }

    private suspend fun updateReportedBalanceAndAuditIfCurrent(
        provider: String,
        reportedBalanceMinor: Long,
        reference: String?,
        transactionDate: Long,
        hasExplicitDate: Boolean
    ) {
        val normalizedProvider = provider.uppercase(Locale.ENGLISH).trim()
        val settingKey = "last_explicit_balance_ts_$normalizedProvider"
        val lastExplicitTs = appSettingDao.getSetting(settingKey)?.settingValue?.toLongOrNull()

        if (hasExplicitDate && lastExplicitTs != null && transactionDate < lastExplicitTs) {
            // Historical SMS arrived out of order; preserve newer reported balance and re-audit ledger against it
            reAuditAccountIfNeeded(normalizedProvider, reference, transactionDate)
            return
        }

        accountDao.updateLastReportedBalanceMinor(normalizedProvider, reportedBalanceMinor, transactionDate)
        if (hasExplicitDate) {
            appSettingDao.setSetting(AppSetting(settingKey, transactionDate.toString()))
        }
        ReconciliationEngine.auditBalanceAgainstSms(
            database,
            normalizedProvider,
            reportedBalanceMinor,
            reference,
            transactionDate
        )
    }

    suspend fun insertTransaction(transaction: Transaction): Long = withContext(Dispatchers.IO) {
        ledgerMutex.withLock {
            database.withTransaction {
                val normalizedProvider = transaction.provider.uppercase(Locale.ENGLISH).trim()
                val account = accountDao.getAccountByProvider(normalizedProvider)
                val normalizedTxn = transaction.copy(
                    provider = normalizedProvider,
                    accountId = if (transaction.accountId == 0L) (account?.id ?: 0L) else transaction.accountId
                )
                val id = transactionDao.insertTransaction(normalizedTxn)
                val saved = normalizedTxn.copy(id = id)

                // Post balanced double-entry journal
                AccountingEngine.postTransaction(database, saved)

                if (saved.balanceAfterMinor != null && (saved.status == "SUCCESSFUL" || saved.status == "REVERSED")) {
                    updateReportedBalanceAndAuditIfCurrent(
                        saved.provider,
                        saved.balanceAfterMinor,
                        saved.transactionReference,
                        saved.transactionDate,
                        hasExplicitDate = saved.transactionDate != saved.detectedAt
                    )
                } else {
                    reAuditAccountIfNeeded(saved.provider, saved.transactionReference, saved.transactionDate)
                }
                id
            }
        }
    }

    suspend fun updateTransaction(transaction: Transaction) = withContext(Dispatchers.IO) {
        ledgerMutex.withLock {
            database.withTransaction {
                val normalizedTxn = transaction.copy(
                    provider = transaction.provider.uppercase(Locale.ENGLISH).trim()
                )
                transactionDao.updateTransaction(normalizedTxn)
                journalDao.deleteJournalForTransaction(normalizedTxn.id)
                AccountingEngine.postTransaction(database, normalizedTxn)
                reAuditAccountIfNeeded(
                    normalizedTxn.provider,
                    normalizedTxn.transactionReference,
                    System.currentTimeMillis()
                )
            }
        }
    }

    suspend fun deleteTransaction(id: Long) = withContext(Dispatchers.IO) {
        ledgerMutex.withLock {
            database.withTransaction {
                val existing = transactionDao.getTransactionById(id)
                journalDao.deleteJournalForTransaction(id)
                transactionDao.deleteTransactionById(id)
                auditEventDao.insertAuditEvent(
                    AuditEvent(
                        eventType = "TRANSACTION_DELETED",
                        recordTable = "transactions",
                        recordId = id,
                        details = "Deleted transaction ID $id and corresponding journal lines"
                    )
                )
                if (existing != null) {
                    reAuditAccountIfNeeded(
                        existing.provider,
                        existing.transactionReference,
                        System.currentTimeMillis()
                    )
                }
            }
        }
    }

    suspend fun resolveDiscrepancy(discrepancyId: Long, notes: String) = withContext(Dispatchers.IO) {
        ledgerMutex.withLock {
            discrepancyDao.resolveDiscrepancy(discrepancyId, notes)
        }
    }

    suspend fun toggleInternalTransfer(transactionId: Long) = withContext(Dispatchers.IO) {
        ledgerMutex.withLock {
            database.withTransaction {
                val txn = transactionDao.getTransactionById(transactionId) ?: return@withTransaction
                val updated = txn.copy(
                    isInternalTransfer = !txn.isInternalTransfer,
                    categoryName = if (!txn.isInternalTransfer) "Internal Account Transfer" else "Person-to-Person Transfer"
                )
                transactionDao.updateTransaction(updated)
                journalDao.deleteJournalForTransaction(transactionId)
                AccountingEngine.postTransaction(database, updated)
                reAuditAccountIfNeeded(updated.provider, updated.transactionReference, System.currentTimeMillis())
            }
        }
    }

    suspend fun resolveReview(transactionId: Long, approved: Boolean, correctedCategory: String? = null) = withContext(Dispatchers.IO) {
        ledgerMutex.withLock {
            database.withTransaction {
                val txn = transactionDao.getTransactionById(transactionId) ?: return@withTransaction
                if (approved) {
                    val updated = txn.copy(
                        needsReview = false,
                        reviewReason = null,
                        status = "SUCCESSFUL",
                        categoryName = correctedCategory ?: txn.categoryName
                    )
                    transactionDao.updateTransaction(updated)
                    journalDao.deleteJournalForTransaction(transactionId)
                    AccountingEngine.postTransaction(database, updated)
                    if (updated.balanceAfterMinor != null) {
                        updateReportedBalanceAndAuditIfCurrent(
                            updated.provider,
                            updated.balanceAfterMinor,
                            updated.transactionReference,
                            updated.transactionDate,
                            hasExplicitDate = updated.transactionDate != updated.detectedAt
                        )
                    } else {
                        reAuditAccountIfNeeded(updated.provider, updated.transactionReference, System.currentTimeMillis())
                    }
                } else {
                    val updated = txn.copy(
                        needsReview = false,
                        reviewReason = "Rejected by user",
                        status = "REJECTED"
                    )
                    transactionDao.updateTransaction(updated)
                    journalDao.deleteJournalForTransaction(transactionId)
                    reAuditAccountIfNeeded(updated.provider, updated.transactionReference, System.currentTimeMillis())
                }
            }
        }
    }

    /**
     * Automatically approves and posts pending REVIEW_NEEDED transactions that already have a valid
     * official transaction reference and positive amount, minimizing manual confirmation steps.
     */
    suspend fun autoApproveConfidentReviews(): Int = withContext(Dispatchers.IO) {
        ledgerMutex.withLock {
            database.withTransaction {
                approvePendingReviewsLocked(includeMissingReference = false)
            }
        }
    }

    /**
     * Approves all pending REVIEW_NEEDED transactions in a single batch action.
     */
    suspend fun approveAllPendingReviews(): Int = withContext(Dispatchers.IO) {
        ledgerMutex.withLock {
            database.withTransaction {
                approvePendingReviewsLocked(includeMissingReference = true)
            }
        }
    }

    private suspend fun approvePendingReviewsLocked(includeMissingReference: Boolean): Int {
        val pending = transactionDao.getTransactionsNeedingReview()
        var approvedCount = 0
        val affectedProviders = mutableSetOf<String>()
        for (txn in pending) {
            val isConfident = !txn.transactionReference.isNullOrBlank() && txn.amountMinor > 0L
            if (!includeMissingReference && !isConfident) continue
            val updated = txn.copy(
                needsReview = false,
                reviewReason = null,
                status = "SUCCESSFUL"
            )
            transactionDao.updateTransaction(updated)
            journalDao.deleteJournalForTransaction(updated.id)
            AccountingEngine.postTransaction(database, updated)
            if (updated.balanceAfterMinor != null) {
                updateReportedBalanceAndAuditIfCurrent(
                    updated.provider,
                    updated.balanceAfterMinor,
                    updated.transactionReference,
                    updated.transactionDate,
                    hasExplicitDate = updated.transactionDate != updated.detectedAt
                )
            } else {
                affectedProviders.add(updated.provider)
            }
            approvedCount++
        }
        for (prov in affectedProviders) {
            reAuditAccountIfNeeded(prov, "AUTO_REVIEW_APPROVE", System.currentTimeMillis())
        }
        return approvedCount
    }

    suspend fun getJournalLinesForTransaction(transactionId: Long): List<JournalLine> = withContext(Dispatchers.IO) {
        val entry = journalDao.getJournalEntryForTransaction(transactionId) ?: return@withContext emptyList()
        journalDao.getJournalLinesForEntry(entry.id)
    }

    suspend fun postCompensatingReversal(transactionId: Long, reason: String): Transaction? = withContext(Dispatchers.IO) {
        ledgerMutex.withLock {
            database.withTransaction {
                val original = transactionDao.getTransactionById(transactionId) ?: return@withTransaction null
                if (original.status == "REVERSED") return@withTransaction original

                val reversedRef = "REV_${original.transactionReference ?: original.id}"
                val revDirection = if (original.direction == "DEBIT") "CREDIT" else "DEBIT"

                // Mark original as REVERSED
                val updatedOriginal = original.copy(
                    status = "REVERSED",
                    reviewReason = "Compensating adjustment posted: $reason"
                )
                transactionDao.updateTransaction(updatedOriginal)

                // Create the compensating transaction
                val revTxn = Transaction(
                    accountId = original.accountId,
                    provider = original.provider,
                    transactionReference = reversedRef,
                    originalTransactionReference = original.transactionReference ?: original.id.toString(),
                    transactionType = "REVERSAL",
                    direction = revDirection,
                    status = "SUCCESSFUL",
                    categoryName = "Transaction Reversal",
                    amountMinor = original.amountMinor,
                    currency = original.currency,
                    feeMinor = 0L,
                    sender = if (original.direction == "DEBIT") (original.recipient ?: "Reversal Counterparty") else original.sender,
                    recipient = if (original.direction == "DEBIT") original.sender else (original.recipient ?: "Reversal Counterparty"),
                    merchantOrAgent = original.merchantOrAgent,
                    description = "Compensating Reversal for #${original.id}: $reason",
                    transactionDate = System.currentTimeMillis(),
                    detectedAt = System.currentTimeMillis(),
                    balanceAfterMinor = null,
                    rawSms = "MANUAL_COMPENSATING_ADJUSTMENT for #${original.id}: $reason",
                    classificationConfidence = 1.0f,
                    isInternalTransfer = false,
                    transferGroupId = null,
                    needsReview = false,
                    reviewReason = null
                )

                val revId = transactionDao.insertTransaction(revTxn)
                val finalRevTxn = revTxn.copy(id = revId)

                // Link with REVERSAL_REFUND relationship
                transactionRelationshipDao.insertRelationship(
                    TransactionRelationship(
                        relationshipType = "REVERSAL_REFUND",
                        sourceTransactionId = revId,
                        targetTransactionId = original.id,
                        matchingEvidence = "Manual Compensating Reversal: $reason",
                        confidence = 1.0f,
                        status = "CONFIRMED_USER"
                    )
                )

                // Post balanced double-entry journal lines
                AccountingEngine.postTransaction(database, finalRevTxn)

                auditEventDao.insertAuditEvent(
                    AuditEvent(
                        eventType = "TRANSACTION_REVERSED",
                        recordTable = "transactions",
                        recordId = original.id,
                        details = "Compensating reversal #$revId posted for #${original.id}: $reason"
                    )
                )

                reAuditAccountIfNeeded(original.provider, reversedRef, System.currentTimeMillis())

                finalRevTxn
            }
        }
    }

    suspend fun processIncomingSms(
        sender: String?,
        body: String,
        fallbackTimestamp: Long? = null,
        handsFreeAutoPost: Boolean = true
    ): IngestionResult = withContext(Dispatchers.IO) {
        ledgerMutex.withLock {
            database.withTransaction {
                processIncomingSmsLocked(sender, body, fallbackTimestamp, handsFreeAutoPost)
            }
        }
    }

    private suspend fun processIncomingSmsLocked(
        sender: String?,
        body: String,
        fallbackTimestamp: Long?,
        handsFreeAutoPost: Boolean
    ): IngestionResult {
        val hash = SmsParsingEngine.hashMessage(sender, body)

        // 1. Check exact duplicate SMS log (Level 1)
        val existingLog = smsLogDao.getLogByHash(hash)
        if (existingLog != null) {
            return IngestionResult.Duplicate("SMS already processed previously (hash: ${hash.take(8)})")
        }

        // Store raw message before processing
        smsLogDao.insertLog(
            SmsLog(
                messageHash = hash,
                provider = sender ?: "UNKNOWN",
                sender = sender ?: "",
                processingStatus = "PARSING",
                errorMessage = null,
                rawBody = body
            )
        )

        // 2. Parse SMS with specialized parsers
        val parsed: ParsedTransaction? = SmsParsingEngine.parse(sender, body, fallbackTimestamp)
        if (parsed == null) {
            val isNonTxn = SmsMessageClassifier.isNonTransactionalMessage(sender, body)
            smsLogDao.insertLog(
                SmsLog(
                    messageHash = hash,
                    provider = sender ?: "UNKNOWN",
                    sender = sender ?: "",
                    processingStatus = if (isNonTxn) "IGNORED_NON_TXN" else "FAILED_PROCESSING",
                    errorMessage = if (isNonTxn) "Non-transactional message ignored" else "Unrecognized SMS format or pattern",
                    rawBody = body
                )
            )
            return IngestionResult.Failed(
                if (isNonTxn) "Ignored non-transactional message" else "Unrecognized transaction format from SMS"
            )
        }

        // 3. Handle Balance-Only Notifications (Evidence of balance, zero ledger distortion)
        if (parsed.transactionType == "BALANCE_UPDATE") {
            if (parsed.balanceAfterMinor != null) {
                updateReportedBalanceAndAuditIfCurrent(
                    parsed.provider,
                    parsed.balanceAfterMinor,
                    parsed.transactionReference,
                    parsed.transactionDate,
                    parsed.hasExplicitDate
                )
            }
            smsLogDao.insertLog(
                SmsLog(
                    messageHash = hash,
                    provider = parsed.provider,
                    sender = sender ?: "",
                    processingStatus = "POSTED",
                    errorMessage = null,
                    rawBody = body
                )
            )
            return IngestionResult.BalanceUpdated(parsed.provider, parsed.balanceAfterMinor ?: 0L)
        }

        // 4. Handle Failed Transactions (Audit preserved, zero balance impact, direction NONE)
        if (parsed.status == "FAILED" || parsed.transactionType == "FAILED") {
            val account = accountDao.getAccountByProvider(parsed.provider)
            val failedTxn = Transaction(
                accountId = account?.id ?: 0L,
                provider = parsed.provider,
                transactionReference = parsed.transactionReference,
                transactionType = "FAILED",
                direction = "NONE",
                status = "FAILED",
                categoryName = "Failed Transaction",
                amountMinor = 0L,
                description = parsed.description ?: "Transaction Failed",
                transactionDate = parsed.transactionDate,
                detectedAt = System.currentTimeMillis(),
                rawSms = parsed.rawSms,
                classificationConfidence = parsed.confidence,
                isInternalTransfer = false
            )
            val id = transactionDao.insertTransaction(failedTxn)
            smsLogDao.insertLog(
                SmsLog(
                    messageHash = hash,
                    provider = parsed.provider,
                    sender = sender ?: "",
                    processingStatus = "POSTED",
                    errorMessage = null,
                    rawBody = body
                )
            )
            return IngestionResult.Success(failedTxn.copy(id = id), false)
        }

        // 5. Strict Deduplication by Provider + Reference + Matching Direction/Kind (Level 2)
        if (!parsed.transactionReference.isNullOrBlank()) {
            val candidates = transactionDao.getTransactionsByReference(parsed.provider, parsed.transactionReference)
            val isIncomingReversal = parsed.transactionType == "REVERSAL" || parsed.transactionType == "REFUND"
            val existing = candidates.firstOrNull { cand ->
                val isCandReversal = cand.transactionType == "REVERSAL" || cand.transactionType == "REFUND"
                cand.direction == parsed.direction &&
                    cand.status != "FAILED" &&
                    cand.status != "REJECTED" &&
                    isCandReversal == isIncomingReversal
            }
            if (existing != null) {
                // Synthesize companion SMS details (e.g. replace technical NFS Till with actual Person recipient)
                val mergedRecipient = when {
                    !parsed.recipient.isNullOrBlank() && (existing.recipient.isNullOrBlank() || existing.recipient.contains("SETTLEMENT", ignoreCase = true)) -> parsed.recipient
                    else -> existing.recipient ?: parsed.recipient
                }
                val mergedSender = when {
                    !parsed.sender.isNullOrBlank() && (existing.sender.isNullOrBlank() || existing.sender == "AIRTEL NFS") -> parsed.sender
                    else -> existing.sender ?: parsed.sender
                }
                val mergedMerchantOrAgent = existing.merchantOrAgent ?: parsed.merchantOrAgent ?: parsed.recipient
                val mergedDescription = when {
                    !parsed.description.isNullOrBlank() && existing.description.isNullOrBlank() -> parsed.description
                    else -> existing.description
                }
                val mergedBalance = parsed.balanceAfterMinor ?: existing.balanceAfterMinor
                val mergedFee = maxOf(existing.feeMinor, parsed.feeMinor)
                val mergedIsInternal = existing.isInternalTransfer || parsed.isPotentialInternalTransfer

                val merged = existing.copy(
                    recipient = mergedRecipient,
                    sender = mergedSender,
                    merchantOrAgent = mergedMerchantOrAgent,
                    description = mergedDescription,
                    balanceAfterMinor = mergedBalance,
                    feeMinor = mergedFee,
                    isInternalTransfer = mergedIsInternal,
                    categoryName = if (mergedIsInternal && existing.categoryName != "Internal Account Transfer") "Internal Account Transfer" else existing.categoryName
                )
                transactionDao.updateTransaction(merged)

                // Refresh journal entry with merged details before auditing balance
                journalDao.deleteJournalForTransaction(merged.id)
                AccountingEngine.postTransaction(database, merged)

                if (parsed.balanceAfterMinor != null) {
                    updateReportedBalanceAndAuditIfCurrent(
                        parsed.provider,
                        parsed.balanceAfterMinor,
                        parsed.transactionReference,
                        parsed.transactionDate,
                        parsed.hasExplicitDate
                    )
                } else {
                    reAuditAccountIfNeeded(parsed.provider, parsed.transactionReference, parsed.transactionDate)
                }

                smsLogDao.insertLog(
                    SmsLog(
                        messageHash = hash,
                        provider = parsed.provider,
                        sender = sender ?: "",
                        processingStatus = "POSTED",
                        errorMessage = "Merged companion details for TID ${parsed.transactionReference}",
                        rawBody = body
                    )
                )

                return IngestionResult.Merged(merged, "Merged with existing TID ${parsed.transactionReference}")
            }
        } else {
            // Level 3: Semantic deduplication check when transaction reference is missing
            val window = 5 * 60 * 1000L
            val dup = transactionDao.findPotentialDuplicate(
                parsed.provider,
                parsed.amountMinor,
                parsed.transactionDate - window,
                parsed.transactionDate + window
            )
            if (dup != null && dup.amountMinor == parsed.amountMinor && dup.direction == parsed.direction) {
                smsLogDao.insertLog(
                    SmsLog(
                        messageHash = hash,
                        provider = parsed.provider,
                        sender = sender ?: "",
                        processingStatus = "REQUIRES_REVIEW",
                        errorMessage = "Potential duplicate amount ${Money.format(parsed.amountMinor)} without distinct TID",
                        rawBody = body
                    )
                )
                val account = accountDao.getAccountByProvider(parsed.provider)
                val reviewTxn = Transaction(
                    accountId = account?.id ?: 0L,
                    provider = parsed.provider,
                    transactionReference = parsed.transactionReference,
                    transactionType = parsed.transactionType,
                    direction = parsed.direction,
                    status = "REVIEW_NEEDED",
                    categoryName = parsed.categoryName,
                    amountMinor = parsed.amountMinor,
                    feeMinor = parsed.feeMinor,
                    sender = parsed.sender,
                    recipient = parsed.recipient,
                    merchantOrAgent = parsed.merchantOrAgent,
                    description = parsed.description,
                    transactionDate = parsed.transactionDate,
                    balanceAfterMinor = parsed.balanceAfterMinor,
                    rawSms = parsed.rawSms,
                    classificationConfidence = 0.5f,
                    needsReview = true,
                    reviewReason = "Probable duplicate: exact amount within 5 min window"
                )
                val id = transactionDao.insertTransaction(reviewTxn)
                return IngestionResult.ReviewNeeded(reviewTxn.copy(id = id))
            }
        }

        // 6. Handle Reversals & Relationships
        var originalTxnId: Long? = null
        if (parsed.transactionType == "REVERSAL" && !parsed.originalTransactionReference.isNullOrBlank()) {
            val original = transactionDao.getTransactionByReference(parsed.provider, parsed.originalTransactionReference)
            if (original != null) {
                originalTxnId = original.id
                transactionDao.updateTransaction(original.copy(status = "REVERSED"))
            }
        }

        // 7. Level 4: Cross-Network Internal Transfer Matching (Airtel <-> MTN via NFS)
        val oppositeProvider = if (parsed.provider == "AIRTEL") "MTN" else "AIRTEL"
        var isInternal = parsed.isPotentialInternalTransfer
        var transferGroupId: String? = null

        var candidateOpposite: Transaction? = null
        if (!parsed.transactionReference.isNullOrBlank()) {
            candidateOpposite = transactionDao.findMatchingTransferByReferenceOrNote(oppositeProvider, parsed.transactionReference)
        }
        if (candidateOpposite == null && !parsed.description.isNullOrBlank()) {
            candidateOpposite = transactionDao.findMatchingTransferByReferenceOrNote(oppositeProvider, parsed.description)
        }
        if (candidateOpposite == null) {
            val window = 20 * 60 * 1000L
            candidateOpposite = transactionDao.findPotentialOppositeTransfer(
                oppositeProvider,
                parsed.amountMinor,
                parsed.transactionDate - window,
                parsed.transactionDate + window
            )
        }

        val account = accountDao.getAccountByProvider(parsed.provider)
        val accountId = account?.id ?: 0L

        val effectiveRequiresReview = if (handsFreeAutoPost && !parsed.transactionReference.isNullOrBlank()) {
            false
        } else {
            parsed.requiresReview
        }

        val transaction = Transaction(
            accountId = accountId,
            provider = parsed.provider,
            transactionReference = parsed.transactionReference,
            transactionType = parsed.transactionType,
            direction = parsed.direction,
            status = if (effectiveRequiresReview) "REVIEW_NEEDED" else "SUCCESSFUL",
            categoryName = parsed.categoryName,
            amountMinor = parsed.amountMinor,
            currency = parsed.currency,
            feeMinor = parsed.feeMinor,
            sender = parsed.sender,
            recipient = parsed.recipient,
            merchantOrAgent = parsed.merchantOrAgent,
            description = parsed.description,
            originalTransactionReference = parsed.originalTransactionReference,
            transactionDate = parsed.transactionDate,
            detectedAt = System.currentTimeMillis(),
            balanceAfterMinor = parsed.balanceAfterMinor,
            rawSms = parsed.rawSms,
            classificationConfidence = parsed.confidence,
            isInternalTransfer = false,
            transferGroupId = null,
            needsReview = effectiveRequiresReview,
            reviewReason = if (effectiveRequiresReview) parsed.reviewReason else null
        )

        val insertedId = transactionDao.insertTransaction(transaction)

        if (candidateOpposite != null && (isInternal || candidateOpposite.recipient?.contains("NFS", ignoreCase = true) == true || candidateOpposite.sender?.contains("NFS", ignoreCase = true) == true || candidateOpposite.description == parsed.transactionReference)) {
            isInternal = true
            val groupId = "TRANSFER_${parsed.transactionReference ?: candidateOpposite.transactionReference ?: System.currentTimeMillis()}"
            transferGroupId = groupId

            val updatedCurrent = transaction.copy(
                id = insertedId,
                isInternalTransfer = true,
                transferGroupId = groupId,
                categoryName = "Internal Account Transfer"
            )
            transactionDao.updateTransaction(updatedCurrent)

            val updatedOpposite = candidateOpposite.copy(
                isInternalTransfer = true,
                transferGroupId = groupId,
                categoryName = "Internal Account Transfer"
            )
            transactionDao.updateTransaction(updatedOpposite)

            // Re-post opposite transaction's journal entry with updated transfer clearing semantics
            journalDao.deleteJournalForTransaction(candidateOpposite.id)
            AccountingEngine.postTransaction(database, updatedOpposite)

            internalTransferDao.insertTransfer(
                InternalTransfer(
                    sourceTransactionId = if (parsed.direction == "DEBIT") insertedId else candidateOpposite.id,
                    destinationTransactionId = if (parsed.direction == "CREDIT") insertedId else candidateOpposite.id,
                    amountMinor = parsed.amountMinor,
                    status = "MATCHED"
                )
            )

            transactionRelationshipDao.insertRelationship(
                TransactionRelationship(
                    relationshipType = "INTERNAL_TRANSFER",
                    sourceTransactionId = if (parsed.direction == "DEBIT") insertedId else candidateOpposite.id,
                    targetTransactionId = if (parsed.direction == "CREDIT") insertedId else candidateOpposite.id,
                    matchingEvidence = "NFS Cross-network match (${parsed.provider} <-> $oppositeProvider)",
                    confidence = 0.98f,
                    status = "CONFIRMED_AUTO"
                )
            )
        }

        // Post balanced Double-Entry journal entries only when confirmed (not REVIEW_NEEDED)
        val finalTxn = transaction.copy(
            id = insertedId,
            isInternalTransfer = isInternal,
            transferGroupId = transferGroupId,
            categoryName = if (isInternal) "Internal Account Transfer" else transaction.categoryName
        )
        if (!effectiveRequiresReview) {
            AccountingEngine.postTransaction(database, finalTxn)

            // Record relationships for Reversals
            if (parsed.transactionType == "REVERSAL" && originalTxnId != null) {
                transactionRelationshipDao.insertRelationship(
                    TransactionRelationship(
                        relationshipType = "REVERSAL_REFUND",
                        sourceTransactionId = insertedId,
                        targetTransactionId = originalTxnId,
                        matchingEvidence = "Reversal TID ${parsed.originalTransactionReference}",
                        confidence = 1.0f,
                        status = "CONFIRMED_AUTO"
                    )
                )
            }

            // Update provider reported balance & check reconciliation discrepancy
            if (parsed.balanceAfterMinor != null) {
                updateReportedBalanceAndAuditIfCurrent(
                    parsed.provider,
                    parsed.balanceAfterMinor,
                    parsed.transactionReference,
                    parsed.transactionDate,
                    parsed.hasExplicitDate
                )
            } else {
                reAuditAccountIfNeeded(parsed.provider, parsed.transactionReference, parsed.transactionDate)
            }
        }

        // Log processing status in sms_processing
        smsLogDao.insertLog(
            SmsLog(
                messageHash = hash,
                provider = parsed.provider,
                sender = sender ?: "",
                processingStatus = if (effectiveRequiresReview) "REQUIRES_REVIEW" else "POSTED",
                errorMessage = if (effectiveRequiresReview) parsed.reviewReason else null,
                rawBody = body
            )
        )

        auditEventDao.insertAuditEvent(
            AuditEvent(
                eventType = if (effectiveRequiresReview) "TRANSACTION_REVIEW_QUEUED" else "TRANSACTION_POSTED",
                recordTable = "transactions",
                recordId = insertedId,
                details = "${if (effectiveRequiresReview) "Queued for review" else "Posted"} ${finalTxn.transactionType} for ${Money.format(finalTxn.amountMinor)} (Ref: ${finalTxn.transactionReference ?: "N/A"})"
            )
        )

        return if (effectiveRequiresReview) {
            IngestionResult.ReviewNeeded(finalTxn)
        } else {
            IngestionResult.Success(finalTxn, isInternal)
        }
    }

    suspend fun clearAllData() = withContext(Dispatchers.IO) {
        ledgerMutex.withLock {
            database.withTransaction {
                journalDao.deleteAllJournalLines()
                journalDao.deleteAllJournalEntries()
                discrepancyDao.deleteAllDiscrepancies()
                transactionDao.deleteAllTransactions()
                smsLogDao.deleteAllLogs()
                appSettingDao.clearBalanceTimestamps()
                accountDao.resetAccountBalances("AIRTEL")
                accountDao.resetAccountBalances("MTN")
                accountDao.resetAccountBalances("CASH")
            }
        }
    }

    suspend fun exportToCsv(): String = withContext(Dispatchers.IO) {
        val txns = transactionDao.getAllTransactions()
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ENGLISH)
        val sb = StringBuilder()
        sb.append("ID,Date,Provider,Type,Direction,Status,Category,Amount(ZMW),Fee(ZMW),Sender/Recipient,Balance After(ZMW),Reference,Internal Transfer,Raw SMS\n")
        for (t in txns) {
            val dateStr = sdf.format(Date(t.transactionDate))
            val counterparty = (t.recipient ?: t.sender ?: t.merchantOrAgent ?: "").replace(",", ";")
            val raw = (t.rawSms ?: "").replace("\"", "\"\"").replace("\n", " ")
            val balAfterStr = if (t.balanceAfterMinor != null) Money.format(t.balanceAfterMinor) else ""
            sb.append("${t.id},\"$dateStr\",${t.provider},${t.transactionType},${t.direction},${t.status},\"${t.categoryName}\",${Money.toZmw(t.amountMinor)},${Money.toZmw(t.feeMinor)},\"$counterparty\",\"$balAfterStr\",\"${t.transactionReference ?: ""}\",${t.isInternalTransfer},\"$raw\"\n")
        }
        sb.toString()
    }

    suspend fun exportToJson(): String = withContext(Dispatchers.IO) {
        val txns = transactionDao.getAllTransactions()
        val accounts = accountDao.getAllAccounts()
        val root = JSONObject()

        val accArray = JSONArray()
        for (a in accounts) {
            val obj = JSONObject()
            obj.put("provider", a.provider)
            obj.put("accountName", a.accountName)
            obj.put("openingBalanceMinor", a.openingBalanceMinor)
            obj.put("lastReportedBalanceMinor", a.lastReportedBalanceMinor ?: JSONObject.NULL)
            accArray.put(obj)
        }
        root.put("accounts", accArray)

        val txnArray = JSONArray()
        for (t in txns) {
            val obj = JSONObject()
            obj.put("id", t.id)
            obj.put("provider", t.provider)
            obj.put("reference", t.transactionReference ?: JSONObject.NULL)
            obj.put("type", t.transactionType)
            obj.put("direction", t.direction)
            obj.put("status", t.status)
            obj.put("category", t.categoryName)
            obj.put("amountMinor", t.amountMinor)
            obj.put("feeMinor", t.feeMinor)
            obj.put("sender", t.sender ?: JSONObject.NULL)
            obj.put("recipient", t.recipient ?: JSONObject.NULL)
            obj.put("merchantOrAgent", t.merchantOrAgent ?: JSONObject.NULL)
            obj.put("description", t.description ?: JSONObject.NULL)
            obj.put("date", t.transactionDate)
            obj.put("balanceAfterMinor", t.balanceAfterMinor ?: JSONObject.NULL)
            obj.put("rawSms", t.rawSms ?: JSONObject.NULL)
            obj.put("isInternalTransfer", t.isInternalTransfer)
            txnArray.put(obj)
        }
        root.put("transactions", txnArray)
        root.toString(2)
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val value = optString(key, "").trim()
        return if (value.isEmpty() || value.equals("null", ignoreCase = true)) null else value
    }

    suspend fun importFromJson(jsonString: String): Boolean = withContext(Dispatchers.IO) {
        try {
            ledgerMutex.withLock {
                database.withTransaction {
                    val root = JSONObject(jsonString)
                    if (root.has("accounts")) {
                        val accs = root.getJSONArray("accounts")
                        for (i in 0 until accs.length()) {
                            val obj = accs.getJSONObject(i)
                            val provider = (obj.optNullableString("provider") ?: "").uppercase(Locale.ENGLISH)
                            if (provider.isBlank()) continue
                            val openBalMinor = if (obj.has("openingBalanceMinor") && !obj.isNull("openingBalanceMinor")) {
                                obj.optLong("openingBalanceMinor", 0L)
                            } else {
                                Money.fromZmw(obj.optDouble("openingBalance", 0.0))
                            }
                            accountDao.updateOpeningBalanceMinor(provider, openBalMinor)

                            val reportedMinor = when {
                                obj.has("lastReportedBalanceMinor") && !obj.isNull("lastReportedBalanceMinor") -> obj.getLong("lastReportedBalanceMinor")
                                obj.has("lastReportedBalance") && !obj.isNull("lastReportedBalance") -> Money.fromZmw(obj.getDouble("lastReportedBalance"))
                                else -> null
                            }
                            if (reportedMinor != null) {
                                accountDao.updateLastReportedBalanceMinor(provider, reportedMinor, System.currentTimeMillis())
                            }
                        }
                    }
                    if (root.has("transactions")) {
                        val txns = root.getJSONArray("transactions")
                        for (i in 0 until txns.length()) {
                            val obj = txns.getJSONObject(i)
                            val provider = (obj.optNullableString("provider") ?: "UNKNOWN").uppercase(Locale.ENGLISH)
                            val reference = SmsMessageClassifier.cleanReference(obj.optNullableString("reference"))
                            val direction = obj.optNullableString("direction") ?: "DEBIT"
                            val type = obj.optNullableString("type") ?: "OUTGOING_TRANSFER"
                            val date = obj.optLong("date", System.currentTimeMillis())
                            val amountMinor = if (obj.has("amountMinor") && !obj.isNull("amountMinor")) {
                                obj.optLong("amountMinor", 0L)
                            } else {
                                Money.fromZmw(obj.optDouble("amount", 0.0))
                            }
                            val feeMinor = if (obj.has("feeMinor") && !obj.isNull("feeMinor")) {
                                obj.optLong("feeMinor", 0L)
                            } else {
                                Money.fromZmw(obj.optDouble("fee", 0.0))
                            }
                            val balAfterMinor = when {
                                obj.has("balanceAfterMinor") && !obj.isNull("balanceAfterMinor") -> obj.getLong("balanceAfterMinor")
                                obj.has("balanceAfter") && !obj.isNull("balanceAfter") -> Money.fromZmw(obj.getDouble("balanceAfter"))
                                else -> null
                            }

                            // Deduplicate existing records
                            if (!reference.isNullOrBlank()) {
                                val dupByRef = transactionDao.getTransactionsByReference(provider, reference)
                                    .any { it.direction == direction && it.amountMinor == amountMinor }
                                if (dupByRef) continue
                            } else {
                                val nearDup = transactionDao.findPotentialDuplicate(provider, amountMinor, date - 1000L, date + 1000L)
                                if (nearDup != null && nearDup.direction == direction && nearDup.transactionType == type) continue
                            }

                            val account = accountDao.getAccountByProvider(provider)
                            val t = Transaction(
                                accountId = account?.id ?: 0L,
                                provider = provider,
                                transactionReference = reference,
                                transactionType = type,
                                direction = direction,
                                status = obj.optNullableString("status") ?: "SUCCESSFUL",
                                categoryName = obj.optNullableString("category") ?: "General",
                                amountMinor = amountMinor,
                                feeMinor = feeMinor,
                                sender = obj.optNullableString("sender"),
                                recipient = obj.optNullableString("recipient"),
                                merchantOrAgent = obj.optNullableString("merchantOrAgent"),
                                description = obj.optNullableString("description"),
                                transactionDate = date,
                                balanceAfterMinor = balAfterMinor,
                                rawSms = obj.optNullableString("rawSms"),
                                isInternalTransfer = obj.optBoolean("isInternalTransfer", false)
                            )
                            transactionDao.insertTransaction(t)
                        }
                    }
                    ReconciliationEngine.repairAndSyncLedger(database)
                    true
                }
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun getSystemDiagnostics(): SystemDiagnostics = withContext(Dispatchers.IO) {
        val txns = transactionDao.getAllTransactions()
        val allLogs = smsLogDao.getAllLogs()
        val journalCount = journalDao.getJournalEntryCount()
        val auditCount = auditEventDao.getAuditEventCount()
        val unresolvedDisc = discrepancyDao.getUnresolvedDiscrepancies().size

        SystemDiagnostics(
            totalSmsLogs = allLogs.size,
            successfulSmsLogs = allLogs.count { it.processingStatus == "POSTED" },
            failedSmsLogs = allLogs.count { it.processingStatus.startsWith("FAILED") },
            reviewNeededSmsLogs = allLogs.count { it.processingStatus == "REQUIRES_REVIEW" },
            totalTransactions = txns.size,
            reversedTransactions = txns.count { it.status == "REVERSED" || it.transactionType == "REVERSAL" },
            internalTransfers = txns.count { it.isInternalTransfer },
            totalJournalEntries = journalCount,
            totalAuditEvents = auditCount,
            unresolvedDiscrepancies = unresolvedDisc,
            databaseVersion = 3,
            walModeActive = true
        )
    }
}

data class SystemDiagnostics(
    val totalSmsLogs: Int,
    val successfulSmsLogs: Int,
    val failedSmsLogs: Int,
    val reviewNeededSmsLogs: Int,
    val totalTransactions: Int,
    val reversedTransactions: Int,
    val internalTransfers: Int,
    val totalJournalEntries: Int,
    val totalAuditEvents: Int,
    val unresolvedDiscrepancies: Int,
    val databaseVersion: Int = 3,
    val walModeActive: Boolean = true
)
