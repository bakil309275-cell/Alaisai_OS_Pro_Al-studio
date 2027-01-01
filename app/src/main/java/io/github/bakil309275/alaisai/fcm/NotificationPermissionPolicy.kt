package io.github.bakil309275.alaisai.fcm

/**
 * Pure-JVM policy deciding when to display a friendly notification permission rationale
 * instead of abruptly launching Android's system dialog on startup.
 */
object NotificationPermissionPolicy {
    const val ANDROID_TIRAMISU_API = 33
    const val PREFS_NAME = "alaisai_ui_prefs"
    const val KEY_NOTIF_RATIONALE_DISMISSED = "notif_rationale_dismissed"

    enum class PromptAction {
        NONE,
        SHOW_RATIONALE,
        READY_FOR_SYSTEM_PROMPT,
    }

    fun evaluate(
        sdkInt: Int,
        permissionGranted: Boolean,
        rationaleDismissedByUser: Boolean,
        splashFinished: Boolean,
    ): PromptAction {
        if (sdkInt < ANDROID_TIRAMISU_API) return PromptAction.NONE
        if (permissionGranted) return PromptAction.NONE
        if (!splashFinished) return PromptAction.NONE
        if (rationaleDismissedByUser) return PromptAction.NONE
        return PromptAction.SHOW_RATIONALE
    }
}
