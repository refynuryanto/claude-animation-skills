package com.tebakbola.app.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.tebakbola.app.MainActivity
import com.tebakbola.app.R
import com.tebakbola.app.TebakBolaApp
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

private const val CHANNEL = "umum"

// Memakai token FCM klasik karena skema database menyimpan fcm_token.
@Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
class PushService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        (application as TebakBolaApp).container.syncFcmToken()
    }

    /** Hanya dipanggil saat aplikasi terbuka; di latar belakang sistem yang menampilkannya. */
    override fun onMessageReceived(message: RemoteMessage) {
        val notification = message.notification ?: return
        val manager = NotificationManagerCompat.from(this)
        if (!manager.areNotificationsEnabled()) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Info pertandingan & kuis", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val built = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(notification.title)
            .setContentText(notification.body)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(message.messageId.hashCode(), built)
        } catch (_: SecurityException) {
            // Izin dicabut di antara pengecekan dan pengiriman.
        }
    }
}

/** Null bila Firebase belum dikonfigurasi (google-services.json tidak ada) atau token gagal diambil. */
@Suppress("DEPRECATION")
suspend fun fetchFcmToken(context: Context): String? {
    if (FirebaseApp.getApps(context).isEmpty()) return null
    return suspendCancellableCoroutine { continuation ->
        FirebaseMessaging.getInstance().token.addOnCompleteListener {
            continuation.resume(if (it.isSuccessful) it.result else null)
        }
    }
}
