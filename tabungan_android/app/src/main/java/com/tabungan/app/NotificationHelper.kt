package com.tabungan.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.tabungan.app.ui.AppLanguage
import com.tabungan.app.ui.localized

object NotificationHelper {
    private const val CHANNEL_ID = "tabungan_bills_channel"
    private const val CHANNEL_NAME = "Pengingat Tagihan"
    private const val CHANNEL_DESC = "Notifikasi jatuh tempo tagihan dan status autodebit"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val savedLanguage = context
                .getSharedPreferences("tabungan_prefs", Context.MODE_PRIVATE)
                .getString("app_language", AppLanguage.INDONESIAN.name)
            val language = runCatching {
                AppLanguage.valueOf(savedLanguage ?: AppLanguage.INDONESIAN.name)
            }.getOrDefault(AppLanguage.INDONESIAN)
            val channel = NotificationChannel(
                CHANNEL_ID,
                localized(CHANNEL_NAME, language),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = localized(CHANNEL_DESC, language)
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    fun showBillNotification(context: Context, notificationId: Int, title: String, message: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }
}
