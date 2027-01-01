package io.github.bakil309275.alaisai.fcm

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationPermissionPolicyTest {

    @Test
    fun evaluatesAndroid13RationalePromptCorrectly() {
        assertEquals(
            NotificationPermissionPolicy.PromptAction.NONE,
            NotificationPermissionPolicy.evaluate(
                sdkInt = 32,
                permissionGranted = false,
                rationaleDismissedByUser = false,
                splashFinished = true,
            ),
        )
        assertEquals(
            NotificationPermissionPolicy.PromptAction.NONE,
            NotificationPermissionPolicy.evaluate(
                sdkInt = 34,
                permissionGranted = true,
                rationaleDismissedByUser = false,
                splashFinished = true,
            ),
        )
        assertEquals(
            NotificationPermissionPolicy.PromptAction.NONE,
            NotificationPermissionPolicy.evaluate(
                sdkInt = 34,
                permissionGranted = false,
                rationaleDismissedByUser = false,
                splashFinished = false,
            ),
        )
        assertEquals(
            NotificationPermissionPolicy.PromptAction.NONE,
            NotificationPermissionPolicy.evaluate(
                sdkInt = 34,
                permissionGranted = false,
                rationaleDismissedByUser = true,
                splashFinished = true,
            ),
        )
        assertEquals(
            NotificationPermissionPolicy.PromptAction.SHOW_RATIONALE,
            NotificationPermissionPolicy.evaluate(
                sdkInt = 34,
                permissionGranted = false,
                rationaleDismissedByUser = false,
                splashFinished = true,
            ),
        )
    }
}
