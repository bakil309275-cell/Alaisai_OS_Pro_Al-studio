package io.github.bakil309275.alaisai.ui

/**
 * Pure-JVM step-by-step Back navigation policy matching `src/nav.js` and `e2e13.py`.
 * Returns the exact next navigation action without relying on Android runtime state.
 */
data class BackNavSnapshot(
    val showWhatsNew: Boolean = false,
    val showWelcomeAddonsPopup: Boolean = false,
    val hasInspectedAddon: Boolean = false,
    val currentWindowId: String = "HOME",
    val hasActiveDmFriend: Boolean = false,
    val communityTabId: String = "FEED",
    val windowStackDepth: Int = 0,
)

enum class BackNavAction {
    DISMISS_WHATS_NEW,
    DISMISS_WELCOME_POPUP,
    CLOSE_ADDON_INSPECTOR,
    CLOSE_ACTIVE_DM,
    RESET_COMMUNITY_TAB_TO_FEED,
    POP_WINDOW_STACK,
    SHOW_EXIT_CONFIRM,
}

object BackNavigationPolicy {
    fun resolve(snapshot: BackNavSnapshot): BackNavAction = when {
        snapshot.showWhatsNew -> BackNavAction.DISMISS_WHATS_NEW
        snapshot.showWelcomeAddonsPopup -> BackNavAction.DISMISS_WELCOME_POPUP
        snapshot.hasInspectedAddon -> BackNavAction.CLOSE_ADDON_INSPECTOR
        (snapshot.currentWindowId == "CHAT" || snapshot.currentWindowId == "COMMUNITY") &&
            snapshot.hasActiveDmFriend -> BackNavAction.CLOSE_ACTIVE_DM
        snapshot.currentWindowId == "COMMUNITY" &&
            snapshot.communityTabId != "FEED" -> BackNavAction.RESET_COMMUNITY_TAB_TO_FEED
        snapshot.windowStackDepth > 0 -> BackNavAction.POP_WINDOW_STACK
        else -> BackNavAction.SHOW_EXIT_CONFIRM
    }
}
