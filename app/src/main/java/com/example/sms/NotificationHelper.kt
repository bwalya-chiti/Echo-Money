package com.example.sms

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.security.SecurityManager

object NotificationHelper {
    private const val LEGACY_CHANNEL_ID = "echo_money_transactions"
    const val CHANNEL_ID = "echo_money_transactions_sound_v2"
    const val CHANNEL_ID_SILENT = "echo_money_transactions_silent"
    private const val CHANNEL_NAME = "Transaction Alerts (Sound)"
    private const val CHANNEL_NAME_SILENT = "Transaction Alerts (Silent)"

    fun isSoundEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(SecurityManager.PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(SecurityManager.KEY_SOUND_NOTIFICATIONS, true)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // Retire old default-importance channel so upgraded installs receive high-importance sound channel cleanly
            if (manager.getNotificationChannel(LEGACY_CHANNEL_ID) != null) {
                manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
            }

            val defaultSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val soundChannel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Audible alerts for incoming mobile money transactions and balance updates"
                setSound(defaultSoundUri, audioAttributes)
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 180L, 90L, 180L)
                enableLights(true)
            }
            manager.createNotificationChannel(soundChannel)

            val silentChannel = NotificationChannel(
                CHANNEL_ID_SILENT,
                CHANNEL_NAME_SILENT,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Silent notifications for mobile money transactions"
                setSound(null, null)
                enableVibration(false)
            }
            manager.createNotificationChannel(silentChannel)
        }
    }

    fun showTransactionNotification(
        context: Context,
        title: String,
        message: String,
        notificationId: Int = (1000..9999).random()
    ): Boolean {
        if (!hasNotificationPermission(context)) {
            return false
        }

        createNotificationChannel(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("target_screen", "transactions")
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundEnabled = isSoundEnabled(context)
        val channelId = if (soundEnabled) CHANNEL_ID else CHANNEL_ID_SILENT

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(pendingIntent)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)

        if (soundEnabled) {
            val defaultSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            builder.setSound(defaultSoundUri)
                .setDefaults(
                    NotificationCompat.DEFAULT_SOUND or
                        NotificationCompat.DEFAULT_VIBRATE or
                        NotificationCompat.DEFAULT_LIGHTS
                )
                .setPriority(NotificationCompat.PRIORITY_HIGH)
        } else {
            builder.setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
        }

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(notificationId, builder.build())
        return true
    }

    fun sendTestTransactionAlert(context: Context): Boolean {
        return showTransactionNotification(
            context = context,
            title = "Echo Money Sound Alert Active",
            message = "You will hear this alert whenever a new Airtel Money or MTN MoMo SMS arrives.",
            notificationId = 9001
        )
    }
}
