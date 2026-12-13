package com.example.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.Account
import com.example.data.model.AppSetting
import com.example.data.model.AuditEvent
import com.example.data.model.BalanceAdjustment
import com.example.data.model.Category
import com.example.data.model.InternalTransfer
import com.example.data.model.JournalEntry
import com.example.data.model.JournalLine
import com.example.data.model.ReconciliationDiscrepancy
import com.example.data.model.ReconciliationRecord
import com.example.data.model.SmsLog
import com.example.data.model.TariffRule
import com.example.data.model.Transaction
import com.example.data.model.TransactionRelationship
import com.example.data.model.WalletReconciliationStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY id ASC")
    fun getAllAccountsFlow(): Flow<List<Account>>

    @Query("SELECT * FROM accounts ORDER BY id ASC")
    suspend fun getAllAccounts(): List<Account>

    @Query("SELECT * FROM accounts WHERE provider = :provider LIMIT 1")
    suspend fun getAccountByProvider(provider: String): Account?

    @Query("SELECT * FROM accounts WHERE accountCode = :code LIMIT 1")
    suspend fun getAccountByCode(code: String): Account?

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getAccountById(id: Long): Account?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAccount(account: Account): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAccounts(accounts: List<Account>)

    @Update
    suspend fun updateAccount(account: Account)

    @Query("UPDATE accounts SET lastReportedBalanceMinor = :balanceMinor, lastBalanceUpdate = :timestamp WHERE provider = :provider")
    suspend fun updateLastReportedBalanceMinor(provider: String, balanceMinor: Long?, timestamp: Long?)

    @Query("UPDATE accounts SET openingBalanceMinor = :balanceMinor WHERE provider = :provider")
    suspend fun updateOpeningBalanceMinor(provider: String, balanceMinor: Long)

    @Query("UPDATE accounts SET calculatedBalanceMinor = :calculatedBalanceMinor, reconciliationStatus = :reconciliationStatus WHERE provider = :provider")
    suspend fun updateCalculatedAndStatus(provider: String, calculatedBalanceMinor: Long, reconciliationStatus: String)

    @Query("UPDATE accounts SET lastReportedBalanceMinor = :balanceMinor, calculatedBalanceMinor = :balanceMinor, lastBalanceUpdate = :timestamp, reconciledAt = :timestamp, reconciliationStatus = 'VERIFIED', isReconciled = 1 WHERE provider = :provider")
    suspend fun markReconciledMinor(provider: String, balanceMinor: Long, timestamp: Long)

    @Query("UPDATE accounts SET openingBalanceMinor = 0, lastReportedBalanceMinor = NULL, calculatedBalanceMinor = 0, lastBalanceUpdate = NULL, reconciliationStatus = 'UNRECONCILED', isReconciled = 1, reconciledAt = NULL WHERE provider = :provider")
    suspend fun resetAccountBalances(provider: String)

    @Query("UPDATE accounts SET isReconciled = :isReconciled, reconciliationStatus = :reconciliationStatus WHERE provider = :provider")
    suspend fun updateReconciliationState(provider: String, isReconciled: Boolean, reconciliationStatus: String)

    @Query("UPDATE accounts SET isReconciled = :isReconciled WHERE provider = :provider")
    suspend fun updateIsReconciled(provider: String, isReconciled: Boolean)

    suspend fun updateLastReportedBalance(provider: String, balance: Double, timestamp: Long) {
        updateLastReportedBalanceMinor(provider, com.example.data.model.Money.fromZmw(balance), timestamp)
    }

    suspend fun updateOpeningBalance(provider: String, balance: Double) {
        updateOpeningBalanceMinor(provider, com.example.data.model.Money.fromZmw(balance))
    }
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY transactionDate DESC")
    fun getAllTransactionsFlow(): Flow<List<Transaction>>

    @Query("SELECT * FROM transactions WHERE transactionDate BETWEEN :startDate AND :endDate ORDER BY transactionDate DESC")
    fun getTransactionsBetweenFlow(startDate: Long, endDate: Long): Flow<List<Transaction>>

    @Query("SELECT * FROM transactions ORDER BY transactionDate DESC")
    suspend fun getAllTransactions(): List<Transaction>

    @Query("SELECT * FROM transactions WHERE UPPER(provider) = UPPER(:provider) ORDER BY transactionDate ASC, id ASC")
    suspend fun getTransactionsForProviderChronological(provider: String): List<Transaction>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionById(id: Long): Transaction?

    @Query("SELECT * FROM transactions WHERE UPPER(provider) = UPPER(:provider) AND UPPER(transactionReference) = UPPER(:reference) LIMIT 1")
    suspend fun getTransactionByReference(provider: String, reference: String): Transaction?

    @Query("SELECT * FROM transactions WHERE UPPER(provider) = UPPER(:provider) AND UPPER(transactionReference) = UPPER(:reference)")
    suspend fun getTransactionsByReference(provider: String, reference: String): List<Transaction>

    @Query("SELECT * FROM transactions WHERE needsReview = 1 ORDER BY transactionDate DESC")
    fun getTransactionsNeedingReviewFlow(): Flow<List<Transaction>>

    @Query("SELECT * FROM transactions WHERE needsReview = 1 ORDER BY transactionDate DESC")
    suspend fun getTransactionsNeedingReview(): List<Transaction>

    @Query("SELECT * FROM transactions WHERE provider = :provider AND amountMinor = :amountMinor AND transactionDate BETWEEN :startTime AND :endTime LIMIT 1")
    suspend fun findPotentialDuplicate(provider: String, amountMinor: Long, startTime: Long, endTime: Long): Transaction?

    @Query("SELECT * FROM transactions WHERE provider = :oppositeProvider AND amountMinor = :amountMinor AND isInternalTransfer = 0 AND transactionDate BETWEEN :startTime AND :endTime LIMIT 1")
    suspend fun findPotentialOppositeTransfer(oppositeProvider: String, amountMinor: Long, startTime: Long, endTime: Long): Transaction?

    @Query("SELECT * FROM transactions WHERE provider = :oppositeProvider AND (UPPER(transactionReference) = UPPER(:reference) OR UPPER(description) LIKE '%' || UPPER(:reference) || '%') LIMIT 1")
    suspend fun findMatchingTransferByReferenceOrNote(oppositeProvider: String, reference: String): Transaction?

    @Query("SELECT * FROM transactions WHERE UPPER(provider) = UPPER(:provider) AND (UPPER(transactionReference) = UPPER(:reference) OR id = :id) LIMIT 1")
    suspend fun findTransactionForReversal(provider: String, reference: String, id: Long = -1L): Transaction?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(transaction: Transaction): Long

    @Update
    suspend fun updateTransaction(transaction: Transaction)

    @Delete
    suspend fun deleteTransaction(transaction: Transaction)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTransactionById(id: Long)

    @Query("DELETE FROM transactions")
    suspend fun deleteAllTransactions()
}

@Dao
interface JournalDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJournalEntry(entry: JournalEntry): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJournalLines(lines: List<JournalLine>)

    @Query("SELECT * FROM journal_entries ORDER BY entryDate DESC")
    fun getAllJournalEntriesFlow(): Flow<List<JournalEntry>>

    @Query("SELECT * FROM journal_lines WHERE journalEntryId = :entryId")
    suspend fun getJournalLinesForEntry(entryId: Long): List<JournalLine>

    @Query("SELECT * FROM journal_lines WHERE accountId = :accountId")
    suspend fun getJournalLinesForAccount(accountId: Long): List<JournalLine>

    @Query("SELECT SUM(debitMinor) FROM journal_lines WHERE accountId = :accountId")
    suspend fun getSumDebitsForAccount(accountId: Long): Long?

    @Query("SELECT SUM(creditMinor) FROM journal_lines WHERE accountId = :accountId")
    suspend fun getSumCreditsForAccount(accountId: Long): Long?

    @Query("SELECT * FROM journal_entries WHERE transactionId = :transactionId LIMIT 1")
    suspend fun getJournalEntryForTransaction(transactionId: Long): JournalEntry?

    @Query("SELECT * FROM journal_entries WHERE transactionId = :transactionId")
    suspend fun getJournalEntriesForTransaction(transactionId: Long): List<JournalEntry>

    @Query("SELECT * FROM journal_entries ORDER BY entryDate DESC")
    suspend fun getAllJournalEntries(): List<JournalEntry>

    @Query("SELECT COUNT(*) FROM journal_entries")
    suspend fun getJournalEntryCount(): Int

    @Query("DELETE FROM journal_lines WHERE journalEntryId IN (SELECT id FROM journal_entries WHERE transactionId = :transactionId)")
    suspend fun deleteJournalLinesForTransaction(transactionId: Long)

    @Query("DELETE FROM journal_entries WHERE transactionId = :transactionId")
    suspend fun deleteJournalEntryForTransaction(transactionId: Long)

    @androidx.room.Transaction
    suspend fun deleteJournalForTransaction(transactionId: Long) {
        deleteJournalLinesForTransaction(transactionId)
        deleteJournalEntryForTransaction(transactionId)
    }

    @Query("DELETE FROM journal_entries WHERE transactionId IS NOT NULL AND transactionId NOT IN (SELECT id FROM transactions)")
    suspend fun deleteOrphanedJournalEntries()

    @Query("DELETE FROM journal_lines WHERE journalEntryId NOT IN (SELECT id FROM journal_entries)")
    suspend fun deleteOrphanedJournalLines()

    @Query("DELETE FROM journal_lines")
    suspend fun deleteAllJournalLines()

    @Query("DELETE FROM journal_entries")
    suspend fun deleteAllJournalEntries()
}

@Dao
interface TransactionRelationshipDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRelationship(rel: TransactionRelationship): Long

    @Query("SELECT * FROM transaction_relationships WHERE sourceTransactionId = :txnId OR targetTransactionId = :txnId")
    suspend fun getRelationshipsForTransaction(txnId: Long): List<TransactionRelationship>

    @Query("SELECT * FROM transaction_relationships ORDER BY createdAt DESC")
    fun getAllRelationshipsFlow(): Flow<List<TransactionRelationship>>

    @Update
    suspend fun updateRelationship(rel: TransactionRelationship)
}

@Dao
interface AuditEventDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditEvent(event: AuditEvent): Long

    @Query("SELECT * FROM audit_events ORDER BY timestamp DESC")
    fun getAllAuditEventsFlow(): Flow<List<AuditEvent>>

    @Query("SELECT COUNT(*) FROM audit_events")
    suspend fun getAuditEventCount(): Int

    @Query("SELECT * FROM audit_events ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentAuditEvents(limit: Int): List<AuditEvent>
}

@Dao
interface ReconciliationDiscrepancyDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDiscrepancy(discrepancy: ReconciliationDiscrepancy): Long

    @Query("SELECT * FROM reconciliation_discrepancies WHERE isResolved = 0 ORDER BY timestamp DESC")
    fun getUnresolvedDiscrepanciesFlow(): Flow<List<ReconciliationDiscrepancy>>

    @Query("SELECT * FROM reconciliation_discrepancies WHERE isResolved = 0 ORDER BY timestamp DESC")
    suspend fun getUnresolvedDiscrepancies(): List<ReconciliationDiscrepancy>

    @Query("UPDATE reconciliation_discrepancies SET isResolved = 1, resolutionNotes = :notes WHERE id = :id")
    suspend fun resolveDiscrepancy(id: Long, notes: String)

    @Query("SELECT * FROM reconciliation_discrepancies WHERE provider = :provider AND isResolved = 0 ORDER BY timestamp DESC")
    suspend fun getUnresolvedDiscrepanciesForProvider(provider: String): List<ReconciliationDiscrepancy>

    @Query("UPDATE reconciliation_discrepancies SET isResolved = 1, resolutionNotes = :notes WHERE provider = :provider AND isResolved = 0")
    suspend fun resolveAllForProvider(provider: String, notes: String)

    @Query("DELETE FROM reconciliation_discrepancies")
    suspend fun deleteAllDiscrepancies()
}

@Dao
interface TariffRuleDao {
    @Query("SELECT * FROM tariff_rules ORDER BY provider ASC, minimumAmountMinor ASC")
    fun getAllTariffRulesFlow(): Flow<List<TariffRule>>

    @Query("SELECT * FROM tariff_rules WHERE isActive = 1 ORDER BY provider ASC, minimumAmountMinor ASC")
    suspend fun getActiveTariffRules(): List<TariffRule>

    @Query("SELECT * FROM tariff_rules WHERE UPPER(provider) = UPPER(:provider) AND isActive = 1 ORDER BY minimumAmountMinor ASC")
    suspend fun getActiveTariffRulesForProvider(provider: String): List<TariffRule>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTariffRule(rule: TariffRule): Long

    @Update
    suspend fun updateTariffRule(rule: TariffRule)

    @Query("DELETE FROM tariff_rules WHERE id = :id")
    suspend fun deleteTariffRule(id: Long)

    @Query("DELETE FROM tariff_rules")
    suspend fun deleteAllTariffRules()
}

@Dao
interface ReconciliationRecordDao {
    @Query("SELECT * FROM reconciliation_records ORDER BY createdAt DESC")
    fun getAllRecordsFlow(): Flow<List<ReconciliationRecord>>

    @Query("SELECT * FROM reconciliation_records WHERE UPPER(provider) = UPPER(:provider) ORDER BY createdAt DESC")
    suspend fun getRecordsForProvider(provider: String): List<ReconciliationRecord>

    @Query("SELECT * FROM reconciliation_records WHERE transactionId = :transactionId ORDER BY createdAt DESC")
    suspend fun getRecordsForTransaction(transactionId: Long): List<ReconciliationRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: ReconciliationRecord): Long

    @Query("DELETE FROM reconciliation_records")
    suspend fun deleteAllRecords()
}

@Dao
interface BalanceAdjustmentDao {
    @Query("SELECT * FROM balance_adjustments ORDER BY timestamp DESC")
    fun getAllAdjustmentsFlow(): Flow<List<BalanceAdjustment>>

    @Query("SELECT * FROM balance_adjustments WHERE UPPER(provider) = UPPER(:provider) ORDER BY timestamp DESC")
    suspend fun getAdjustmentsForProvider(provider: String): List<BalanceAdjustment>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAdjustment(adjustment: BalanceAdjustment): Long

    @Query("DELETE FROM balance_adjustments")
    suspend fun deleteAllAdjustments()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY name ASC")
    fun getAllCategoriesFlow(): Flow<List<Category>>

    @Query("SELECT * FROM categories ORDER BY name ASC")
    suspend fun getAllCategories(): List<Category>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategories(categories: List<Category>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategory(category: Category): Long
}

@Dao
interface SmsLogDao {
    @Query("SELECT * FROM sms_processing ORDER BY receivedAt DESC")
    fun getAllLogsFlow(): Flow<List<SmsLog>>

    @Query("SELECT * FROM sms_processing ORDER BY receivedAt DESC")
    suspend fun getAllLogs(): List<SmsLog>

    @Query("SELECT * FROM sms_processing WHERE messageHash = :hash LIMIT 1")
    suspend fun getLogByHash(hash: String): SmsLog?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: SmsLog): Long

    @Query("DELETE FROM sms_processing")
    suspend fun deleteAllLogs()
}

@Dao
interface InternalTransferDao {
    @Query("SELECT * FROM internal_transfers ORDER BY createdAt DESC")
    fun getAllTransfersFlow(): Flow<List<InternalTransfer>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransfer(transfer: InternalTransfer): Long
}

@Dao
interface AppSettingDao {
    @Query("SELECT * FROM app_settings WHERE settingKey = :key LIMIT 1")
    suspend fun getSetting(key: String): AppSetting?

    @Query("SELECT * FROM app_settings WHERE settingKey = :key LIMIT 1")
    fun getSettingFlow(key: String): Flow<AppSetting?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setSetting(setting: AppSetting)

    @Query("DELETE FROM app_settings WHERE settingKey LIKE 'last_explicit_balance_ts_%'")
    suspend fun clearBalanceTimestamps()
}
