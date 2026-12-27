package io.github.bakil309275.alaisai.screenshot

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import io.github.bakil309275.alaisai.core.design.theme.AlaisaiTheme
import io.github.bakil309275.alaisai.core.design.theme.ThemeMode
import io.github.bakil309275.alaisai.ui.ExitConfirmDialogContent
import io.github.bakil309275.alaisai.ui.LegalInfoContent
import io.github.bakil309275.alaisai.ui.LegalTab
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Interactive Compose UI tests executed on JVM via Robolectric (no emulator required).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ar-rSA-ldrtl-w360dp-h640dp-xhdpi")
class AlaisaiComposeUiInteractionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun legalInfoContent_switchesTabs_andInvokesCallbacks() {
        var deleteClicks = 0
        var contactClicks = 0
        var closeClicks = 0

        composeRule.setContent {
            AlaisaiTheme(themeMode = ThemeMode.DARK, dynamicColor = false, layoutDirection = LayoutDirection.Rtl) {
                LegalInfoContent(
                    initialTab = LegalTab.PRIVACY,
                    signedIn = true,
                    onRequestDeleteAccount = { deleteClicks++ },
                    onContactOwner = { contactClicks++ },
                    onClose = { closeClicks++ },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("سياسة الخصوصية").assertIsDisplayed()

        composeRule.onNodeWithTag("legal_tabs")
            .performScrollToNode(hasText("📄 الشروط والأحكام"))
        composeRule.onNodeWithText("📄 الشروط والأحكام").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("الشروط والأحكام").assertIsDisplayed()

        composeRule.onNodeWithTag("legal_tabs")
            .performScrollToNode(hasText("🗑 حذف الحساب"))
        composeRule.onNodeWithText("🗑 حذف الحساب").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("حذف الحساب والبيانات").assertIsDisplayed()

        composeRule.onNodeWithTag("legal_body")
            .performScrollToNode(hasTestTag("legal_actions_panel"))
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("legal_delete_account_btn")
            .performScrollTo()
            .performClick()
        assertEquals(1, deleteClicks)

        composeRule.onNodeWithTag("legal_contact_owner_btn")
            .performScrollTo()
            .performClick()
        assertEquals(1, contactClicks)

        composeRule.onNode(hasText("إغلاق") and hasClickAction()).performClick()
        assertEquals(1, closeClicks)
    }

    @Test
    fun exitConfirmDialog_invokesConfirmAndDismiss() {
        var confirmed = 0
        var dismissed = 0

        composeRule.setContent {
            AlaisaiTheme(themeMode = ThemeMode.DARK, dynamicColor = false, layoutDirection = LayoutDirection.Rtl) {
                ExitConfirmDialogContent(
                    tr = { it },
                    onConfirm = { confirmed++ },
                    onDismiss = { dismissed++ },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("نعم، خروج").assertIsDisplayed().performClick()
        assertEquals(1, confirmed)

        composeRule.onNodeWithText("لا، أبقَ").assertIsDisplayed().performClick()
        assertEquals(1, dismissed)
    }
}
