package io.github.bakil309275.alaisai.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class BackNavigationPolicyTest {

    @Test
    fun resolvesGradualBackStackMatchingSrcNavJsPriority() {
        assertEquals(
            BackNavAction.DISMISS_WHATS_NEW,
            BackNavigationPolicy.resolve(
                BackNavSnapshot(
                    showWhatsNew = true,
                    showWelcomeAddonsPopup = true,
                    hasInspectedAddon = true,
                    windowStackDepth = 2,
                ),
            ),
        )
        assertEquals(
            BackNavAction.DISMISS_WELCOME_POPUP,
            BackNavigationPolicy.resolve(
                BackNavSnapshot(showWelcomeAddonsPopup = true, hasInspectedAddon = true),
            ),
        )
        assertEquals(
            BackNavAction.CLOSE_ADDON_INSPECTOR,
            BackNavigationPolicy.resolve(
                BackNavSnapshot(hasInspectedAddon = true, windowStackDepth = 1),
            ),
        )
        assertEquals(
            BackNavAction.CLOSE_ACTIVE_DM,
            BackNavigationPolicy.resolve(
                BackNavSnapshot(currentWindowId = "CHAT", hasActiveDmFriend = true, windowStackDepth = 1),
            ),
        )
        assertEquals(
            BackNavAction.CLOSE_ACTIVE_DM,
            BackNavigationPolicy.resolve(
                BackNavSnapshot(currentWindowId = "COMMUNITY", hasActiveDmFriend = true, communityTabId = "ME"),
            ),
        )
        assertEquals(
            BackNavAction.RESET_COMMUNITY_TAB_TO_FEED,
            BackNavigationPolicy.resolve(
                BackNavSnapshot(currentWindowId = "COMMUNITY", communityTabId = "OWNER", windowStackDepth = 1),
            ),
        )
        assertEquals(
            BackNavAction.POP_WINDOW_STACK,
            BackNavigationPolicy.resolve(
                BackNavSnapshot(currentWindowId = "COMMUNITY", communityTabId = "FEED", windowStackDepth = 1),
            ),
        )
        assertEquals(
            BackNavAction.SHOW_EXIT_CONFIRM,
            BackNavigationPolicy.resolve(BackNavSnapshot()),
        )
    }
}
