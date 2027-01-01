package io.github.bakil309275.alaisai.feature.owner

import io.github.bakil309275.alaisai.core.network.model.OwnerAccessHelper
import io.github.bakil309275.alaisai.feature.owner.ui.OwnerConfirmPrompt
import io.github.bakil309275.alaisai.feature.owner.ui.OwnerUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnerUiStateParityTest {

    @Test
    fun ownerUiState_defaultsStayLockedAndFreeOfLeakedSecrets() {
        val state = OwnerUiState()
        assertFalse(state.hasOwnerKey)
        assertFalse(state.loading)
        assertNull(state.error)
        assertNull(state.pushStatus)
        assertTrue(state.guardItems.isEmpty())
    }

    @Test
    fun ownerAccessHelper_enforcesMinimumKeyLengthAndUnauthorizedCodes() {
        assertFalse(OwnerAccessHelper.isOwnerKeyLengthValid("short_key"))
        assertTrue(OwnerAccessHelper.isOwnerKeyLengthValid("1234567890abcdef"))
        assertTrue(OwnerAccessHelper.isOwnerUnauthorizedHttp(401))
        assertTrue(OwnerAccessHelper.isOwnerUnauthorizedHttp(403))
        assertFalse(OwnerAccessHelper.isOwnerUnauthorizedHttp(500))
    }

    @Test
    fun ownerConfirmPrompt_invokesExplicitCallbackOnlyWhenTriggered() {
        var confirmed = false
        val prompt = OwnerConfirmPrompt(
            message = "هل تريد المتابعة؟",
            confirmLabel = "تأكيد",
            onConfirm = { confirmed = true },
        )
        assertFalse(confirmed)
        assertEquals("تأكيد", prompt.confirmLabel)
        prompt.onConfirm()
        assertTrue(confirmed)
    }
}
