package io.github.bakil309275.alaisai.push

import android.Manifest
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import io.github.bakil309275.alaisai.AlaisaiApp
import io.github.bakil309275.alaisai.MainActivity
import io.github.bakil309275.alaisai.R
import io.github.bakil309275.alaisai.data.Session

/** يستقبل إشعارات FCM. الرمز الجديد يُحفظ ويُسجَّل لدى الخادم عند فتح التطبيق وتسجيل الدخول. */
class AlaisaiMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        Session(applicationContext).pushToken = token
    }

    override fun onMessageReceived(message: RemoteMessage) {
        // رسائل «notification» في الخلفية يعرضها النظام بنفسه؛ هنا نعرض ما يصل والتطبيق مفتوح أو رسائل البيانات
        val title = message.notification?.title ?: message.data["title"] ?: getString(R.string.app_name)
        val body = message.notification?.body ?: message.data["body"] ?: return
        if (Build_SDK_33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(this, AlaisaiApp.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        NotificationManagerCompat.from(this).notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), n)
    }

    private companion object {
        val Build_SDK_33 = android.os.Build.VERSION.SDK_INT >= 33
    }
}
