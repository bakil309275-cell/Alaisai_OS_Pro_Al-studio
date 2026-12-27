package io.github.bakil309275.alaisai.fcm

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import io.github.bakil309275.alaisai.MainActivity
import io.github.bakil309275.alaisai.core.network.fcm.FcmTokenRegistrar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        serviceScope.launch {
            fcmTokenRegistrar.registerToken(token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val tag = data["tag"].orEmpty()
        val type = tag.ifBlank { data["type"].orEmpty() }
        val title = message.notification?.title ?: data["title"] ?: "العيسائي برو"
        val body = message.notification?.body ?: data["body"].orEmpty()

        val channelId = when {
            tag == "xfer" || type == "transfer" || type == "wallet_transfer" -> FcmChannels.TRANSFERS
            tag.startsWith("sub-") || type == "request_status" || type == "order_status" -> FcmChannels.REQUESTS
            tag == "subreq" || type == "purchase" || type == "subscription" -> FcmChannels.PURCHASES
            tag == "payout" || type == "withdrawal" || type == "withdraw" -> FcmChannels.WITHDRAWALS
            tag == "agent" || type == "agency" || type == "agent_request" -> FcmChannels.AGENCY
            tag == "alert" || type == "owner_alert" || type == "rate_limit" || type == "audit" -> {
                OwnerAlertBus.emit(
                    OwnerActivityAlert(title = title, body = body, eventType = type),
                )
                FcmChannels.OWNER_ALERT
            }
            tag == "owner-approved" || tag == "device-approved" ||
                type == "owner_approved" || type == "device_approved" -> {
                DeviceApprovalBus.emit(
                    DeviceApprovalEvent(
                        title = title,
                        body = body.ifBlank { "تم اعتماد جهازك من المالك، يمكنك الدخول الآن" },
                        ownerReq = tag == "owner-approved" || type == "owner_approved",
                    ),
                )
                FcmChannels.GENERAL
            }
            else -> FcmChannels.GENERAL
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_FCM_TYPE, type)
            if (tag == "owner-approved" || tag == "device-approved" ||
                type == "owner_approved" || type == "device_approved"
            ) {
                putExtra(EXTRA_DEVICE_ACTION, ACTION_ENTER_VERIFIED_DEVICE)
            }
            data.forEach { (k, v) -> putExtra("fcm_$k", v) }
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            System.currentTimeMillis().toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify((System.currentTimeMillis() and 0x7FFFFFFF).toInt(), notification)
    }

    companion object {
        const val EXTRA_FCM_TYPE = "alaisai_fcm_type"
        const val EXTRA_DEVICE_ACTION = "alaisai_device_action"
        const val ACTION_ENTER_VERIFIED_DEVICE = "enter_verified_device"
        private const val DEVICE_APPROVED_NOTIF_ID = 233201

        /**
         * Posts a high-priority local notification when polling confirms the owner/trusted device
         * approved the login challenge. Tapping it opens the app and enters the account directly.
         */
        fun showDeviceApprovedNotification(
            context: Context,
            title: String,
            body: String,
        ) {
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
                val notification = NotificationCompat.Builder(context, FcmChannels.GENERAL)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(pendingIntent)
                    .build()
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                manager.notify(DEVICE_APPROVED_NOTIF_ID, notification)
            }
        }
    }
}
