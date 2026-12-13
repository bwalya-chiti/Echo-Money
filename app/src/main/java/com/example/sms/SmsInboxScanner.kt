package com.example.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.example.data.repository.IngestionResult
import com.example.data.repository.TransactionRepository
import com.example.parser.SmsMessageClassifier
import com.example.parser.SmsProviderDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InboxScanResult(
    val scannedMessages: Int = 0,
    val importedTransactions: Int = 0,
    val balanceUpdates: Int = 0,
    val duplicatesSkipped: Int = 0,
    val permissionMissing: Boolean = false
)

object SmsInboxScanner {

    suspend fun scanInbox(
        context: Context,
        repository: TransactionRepository
    ): InboxScanResult = withContext(Dispatchers.IO) {
        val hasReadSms = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasReadSms) {
            return@withContext InboxScanResult(permissionMissing = true)
        }

        val handsFree = com.example.security.SecurityManager(context.applicationContext).isHandsFreeProcessingEnabled()

        var scanned = 0
        var imported = 0
        var balanceUpdates = 0
        var duplicates = 0

        try {
            val projection = arrayOf(
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE
            )
            val cursor = context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                projection,
                null,
                null,
                "${Telephony.Sms.DATE} ASC"
            )

            cursor?.use { c ->
                val addrIdx = c.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyIdx = c.getColumnIndex(Telephony.Sms.BODY)
                val dateIdx = c.getColumnIndex(Telephony.Sms.DATE)

                while (c.moveToNext()) {
                    val sender = if (addrIdx >= 0) c.getString(addrIdx) else null
                    val body = if (bodyIdx >= 0) c.getString(bodyIdx) else null
                    val timestamp = if (dateIdx >= 0) c.getLong(dateIdx) else System.currentTimeMillis()
                    if (body.isNullOrBlank()) continue

                    val isMoMoRelevant = (SmsProviderDetector.detectProvider(sender, body) != "UNKNOWN" ||
                        SmsMessageClassifier.hasMobileMoneyEvidence(sender, body)) &&
                        !SmsMessageClassifier.isNonTransactionalMessage(sender, body)
                    val isBankCardRelevant = com.example.parser.BankAndCardSmsParser.isBankOrCardAlert(sender, body)
                    if (!isMoMoRelevant && !isBankCardRelevant) continue

                    scanned++
                    when (
                        repository.processIncomingSms(
                            sender = sender,
                            body = body,
                            fallbackTimestamp = timestamp,
                            handsFreeAutoPost = handsFree,
                            includeBankAndCard = true
                        )
                    ) {
                        is IngestionResult.Success,
                        is IngestionResult.Merged,
                        is IngestionResult.ReviewNeeded -> imported++
                        is IngestionResult.BalanceUpdated -> balanceUpdates++
                        is IngestionResult.Duplicate -> duplicates++
                        is IngestionResult.Failed -> Unit
                    }
                }
            }
        } catch (_: SecurityException) {
            return@withContext InboxScanResult(permissionMissing = true)
        } catch (_: Exception) {
            // Leave partial progress safe
        }

        val autoApproved = if (handsFree) repository.autoApproveConfidentReviews() else 0
        if (imported > 0 || balanceUpdates > 0 || autoApproved > 0) {
            repository.verifyAndRepairLedger()
        }
        repository.autoCalibrateOpeningBalancesIfClean()

        InboxScanResult(
            scannedMessages = scanned,
            importedTransactions = imported,
            balanceUpdates = balanceUpdates,
            duplicatesSkipped = duplicates,
            permissionMissing = false
        )
    }
}
