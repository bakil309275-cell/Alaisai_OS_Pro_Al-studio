package io.github.bakil309275.alaisai.fcm

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import io.github.bakil309275.alaisai.MainActivity
import io.github.bakil309275.alaisai.R
import io.github.bakil309275.alaisai.core.network.fcm.FcmTokenRegistrar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

object FcmChannels {
    // Matches push.js FCM HTTP v1 payload: android.notification.channel_id = 'alaisai_default'
    const val GENERAL = "alaisai_default"
    const val TRANSFERS = "alaisai_transfers"
    const val REQUESTS = "alaisai_requests"
    const val PURCHASES = "alaisai_purchases"
    const val WITHDRAWALS = "alaisai_withdrawals"
    const val AGENCY = "alaisai_agency"
    const val OWNER_ALERT = "alaisai_owner_alert"
}

data class OwnerActivityAlert(
    val title: String,
    val body: String,
    val eventType: String,
    val timestamp: Long = System.currentTimeMillis(),
)

/**
 * In-process bus delivering unusual-activity alerts to the open Owner UI
 * so MainActivity/Shell can play an alert chime and show a modal dialog immediately.
 */
object OwnerAlertBus {
    private val _alerts = MutableSharedFlow<OwnerActivityAlert>(extraBufferCapacity = 8)
    val alerts: SharedFlow<OwnerActivityAlert> = _alerts.asSharedFlow()

    fun emit(alert: OwnerActivityAlert) {
        _alerts.tryEmit(alert)
    }
}

data class DeviceApprovalEvent(
    val title: String,
    val body: String,
    val ownerReq: Boolean,
    val timestamp: Long = System.currentTimeMillis(),
)

/**
 * In-process bus delivering new-device approval events (from polling or FCM)
 * so the user immediately hears a chime and sees a one-tap "Enter Now" banner.
 */
object DeviceApprovalBus {
    private val _events = MutableSharedFlow<DeviceApprovalEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<DeviceApprovalEvent> = _events.asSharedFlow()

    fun emit(event: DeviceApprovalEvent) {
        _events.tryEmit(event)
    }
}

@AndroidEntryPoint
class AlaisaiFirebaseMessagingService : FirebaseMessagingService() {

    @Inject
    lateinit var fcmTokenRegistrar: FcmTokenRegistrar

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        if (token.isBlank()) return
        serviceScope.launch {
            try {
                fcmTokenRegistrar.registerToken(token)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Token registration retries safely on next app launch/login.
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        runCatching {
            val resolved = FcmNotificationPolicy.resolve(
                notificationTitle = message.notification?.title,
                notificationBody = message.notification?.body,
                data = message.data,
            )
            val type = resolved.safeExtras["tag"].orEmpty()
                .ifBlank { resolved.safeExtras["type"].orEmpty() }

            if (resolved.isOwnerAlert) {
                OwnerAlertBus.emit(
                    OwnerActivityAlert(
                        title = resolved.title,
                        body = resolved.body,
                        eventType = type,
                    ),
                )
            }
            if (resolved.isDeviceApproved) {
                DeviceApprovalBus.emit(
                    DeviceApprovalEvent(
                        title = resolved.title,
                        body = resolved.body.ifBlank { "تم اعتماد جهازك من المالك، يمكنك الدخول الآن" },
                        ownerReq = resolved.isOwnerDeviceApproved,
                    ),
                )
            }

            if (!canPostNotifications(this)) return

            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_FCM_TYPE, type)
                if (resolved.isDeviceApproved) {
                    putExtra(EXTRA_DEVICE_ACTION, ACTION_ENTER_VERIFIED_DEVICE)
                }
                resolved.safeExtras.forEach { (k, v) -> putExtra("fcm_$k", v) }
            }
            val requestCode = (System.currentTimeMillis() and 0x7FFFFFFF).toInt()
            val pendingIntent = PendingIntent.getActivity(
                this,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val builder = NotificationCompat.Builder(this, resolved.channelId)
                .setSmallIcon(R.drawable.ic_stat_alaisai)
                .setContentTitle(resolved.title)
                .setContentText(resolved.body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(resolved.body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)

            if (resolved.isSensitive) {
                val publicVersion = NotificationCompat.Builder(this, resolved.channelId)
                    .setSmallIcon(R.drawable.ic_stat_alaisai)
                    .setContentTitle(FcmNotificationPolicy.DEFAULT_TITLE)
                    .setContentText(resolved.publicPlaceholderBody)
                    .build()
                builder
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setPublicVersion(publicVersion)
            }

            val manager = getSystemService(NotificationManager::class.java) ?: return
            manager.notify(requestCode, builder.build())
        }
    }

    companion object {
        const val EXTRA_FCM_TYPE = "alaisai_fcm_type"
        const val EXTRA_DEVICE_ACTION = "alaisai_device_action"
        const val ACTION_ENTER_VERIFIED_DEVICE = "enter_verified_device"
        private const val DEVICE_APPROVED_NOTIF_ID = 233201
        private const val SYNC_STATUS_NOTIF_ID = 233202

        fun canPostNotifications(context: Context): Boolean =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }

        /**
         * Posts a high-priority local notification when polling confirms the owner/trusted device
         * approved the login challenge. Tapping it opens the app and enters the account directly.
         */
        fun showDeviceApprovedNotification(
            context: Context,
            title: String,
            body: String,
        ) {
            if (!canPostNotifications(context)) return
            runCatching {
                val intent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_DEVICE_ACTION, ACTION_ENTER_VERIFIED_DEVICE)
                }
                val pendingIntent = PendingIntent.getActivity(
                    context,
                    DEVICE_APPROVED_NOTIF_ID,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val publicVersion = NotificationCompat.Builder(context, FcmChannels.GENERAL)
                    .setSmallIcon(R.drawable.ic_stat_alaisai)
                    .setContentTitle(FcmNotificationPolicy.DEFAULT_TITLE)
                    .setContentText(FcmNotificationPolicy.SENSITIVE_PUBLIC_TEXT)
                    .build()
                val notification = NotificationCompat.Builder(context, FcmChannels.GENERAL)
                    .setSmallIcon(R.drawable.ic_stat_alaisai)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setPublicVersion(publicVersion)
                    .setAutoCancel(true)
                    .setContentIntent(pendingIntent)
                    .build()
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                manager.notify(DEVICE_APPROVED_NOTIF_ID, notification)
            }
        }

        /**
         * Posts a non-sensitive background sync status notification (e.g., remote update or conflict).
         */
        fun showSyncNoticeNotification(
            context: Context,
            body: String,
        ) {
            if (!canPostNotifications(context) || body.isBlank()) return
            runCatching {
                val intent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pendingIntent = PendingIntent.getActivity(
                    context,
                    SYNC_STATUS_NOTIF_ID,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val notification = NotificationCompat.Builder(context, FcmChannels.GENERAL)
                    .setSmallIcon(R.drawable.ic_stat_alaisai)
                    .setContentTitle("مزامنة العيسائي برو")
                    .setContentText(body.take(240))
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body.take(240)))
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setAutoCancel(true)
                    .setContentIntent(pendingIntent)
                    .build()
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                manager.notify(SYNC_STATUS_NOTIF_ID, notification)
            }
        }
    }
}
