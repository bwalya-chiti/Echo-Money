package com.example.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.example.EchoMoneyApplication
import com.example.data.repository.IngestionResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SmsBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val fullBody = StringBuilder()
        var sender: String? = null
        for (msg in messages) {
            sender = msg.displayOriginatingAddress ?: msg.originatingAddress
            fullBody.append(msg.displayMessageBody ?: msg.messageBody)
        }

        val bodyText = fullBody.toString()
        if (bodyText.isBlank()) return

        val pendingResult = goAsync()
        val app = context.applicationContext as? EchoMoneyApplication
        val repository = app?.repository ?: com.example.data.repository.TransactionRepository(
            com.example.data.AppDatabase.getDatabase(context.applicationContext)
        )

        val handsFree = com.example.security.SecurityManager(context.applicationContext).isHandsFreeProcessingEnabled()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val result = repository.processIncomingSms(
                    sender = sender,
                    body = bodyText,
                    handsFreeAutoPost = handsFree,
                    includeBankAndCard = true
                )
                when (result) {
                    is IngestionResult.Success -> {
                        val t = result.transaction
                        val amountText = com.example.data.model.Money.format(t.amountMinor)
                        val title = if (result.isInternalTransfer) {
                            "Wallet Transfer: $amountText"
                        } else {
                            "${t.provider} ${t.categoryName}: $amountText"
                        }
                        val party = t.recipient?.let { "To: $it" }
                            ?: t.sender?.let { "From: $it" }
                            ?: t.description
                            ?: "Saved automatically"
                        val balSuffix = t.balanceAfterMinor?.let { " • Bal: ${com.example.data.model.Money.format(it)}" } ?: ""
                        NotificationHelper.showTransactionNotification(context, title, "$party$balSuffix")
                    }
                    is IngestionResult.ReviewNeeded -> {
                        val t = result.transaction
                        val amountText = com.example.data.model.Money.format(t.amountMinor)
                        NotificationHelper.showTransactionNotification(
                            context,
                            "Check Transaction: $amountText",
                            "Saved for confirmation in Echo Money."
                        )
                    }
                    is IngestionResult.Merged -> {
                        Log.d("SmsReceiver", "Merged companion SMS record")
                    }
                    is IngestionResult.BalanceUpdated -> {
                        Log.d("SmsReceiver", "Balance updated for ${result.provider}")
                    }
                    is IngestionResult.Duplicate -> {
                        Log.d("SmsReceiver", "Duplicate SMS ignored")
                    }
                    is IngestionResult.Failed -> {
                        Log.d("SmsReceiver", "Non-transactional or unsupported SMS ignored")
                    }
                }
            } catch (e: Exception) {
                Log.e("SmsReceiver", "Error processing SMS: ${e.javaClass.simpleName}")
            } finally {
                pendingResult.finish()
            }
        }
    }
}
