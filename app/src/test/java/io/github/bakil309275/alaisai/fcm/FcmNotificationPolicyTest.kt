package io.github.bakil309275.alaisai.fcm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FcmNotificationPolicyTest {

    @Test
    fun `routes channels marks sensitive notifications private and detects owner alerts`() {
        val xfer = FcmNotificationPolicy.resolve(
            notificationTitle = "تحويل وارد",
            notificationBody = "تم استلام مبلغ 50",
            data = mapOf("tag" to "xfer", "order_id" to "99"),
        )
        assertEquals(FcmChannels.TRANSFERS, xfer.channelId)
        assertTrue(xfer.isSensitive)
        assertEquals(FcmNotificationPolicy.SENSITIVE_PUBLIC_TEXT, xfer.publicPlaceholderBody)

        val alert = FcmNotificationPolicy.resolve(
            notificationTitle = "تنبيه أمان",
            notificationBody = "نشاط غير معتاد",
            data = mapOf("tag" to "alert"),
        )
        assertEquals(FcmChannels.OWNER_ALERT, alert.channelId)
        assertTrue(alert.isOwnerAlert)
        assertTrue(alert.isSensitive)

        val approved = FcmNotificationPolicy.resolve(
            notificationTitle = "تم الاعتماد",
            notificationBody = "تمت الموافقة على جهازك",
            data = mapOf("tag" to "owner-approved"),
        )
        assertTrue(approved.isDeviceApproved)
        assertTrue(approved.isOwnerDeviceApproved)
        assertTrue(approved.isSensitive)

        val general = FcmNotificationPolicy.resolve(
            notificationTitle = "خبر جديد",
            notificationBody = "منشور عام",
            data = mapOf("post_id" to "42"),
        )
        assertEquals(FcmChannels.GENERAL, general.channelId)
        assertFalse(general.isSensitive)
    }

    @Test
    fun `strips secret keys and unknown entries from intent extras`() {
        val filtered = FcmNotificationPolicy.filterSafeExtras(
            mapOf(
                "tag" to "xfer",
                "order_id" to "123",
                "token" to "secret-tok",
                "auth_bearer" to "Bearer xyz",
                "owner_key" to "ok_123",
                "otp_code" to "654321",
                "pin" to "1122",
                "unknown_raw" to "drop-me",
            ),
        )
        assertEquals("xfer", filtered["tag"])
        assertEquals("123", filtered["order_id"])
        assertNull(filtered["token"])
        assertNull(filtered["auth_bearer"])
        assertNull(filtered["owner_key"])
        assertNull(filtered["otp_code"])
        assertNull(filtered["pin"])
        assertNull(filtered["unknown_raw"])
    }
}
