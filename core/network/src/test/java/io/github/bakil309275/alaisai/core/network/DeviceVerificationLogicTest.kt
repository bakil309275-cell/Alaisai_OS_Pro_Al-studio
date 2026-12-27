package io.github.bakil309275.alaisai.core.network

import io.github.bakil309275.alaisai.core.network.model.AdminGuardItemDto
import io.github.bakil309275.alaisai.core.network.model.AuthResponse
import io.github.bakil309275.alaisai.core.network.model.ChallengeClaimRequest
import io.github.bakil309275.alaisai.core.network.model.ChallengePeekRequest
import io.github.bakil309275.alaisai.core.network.model.ChallengeSendResponse
import io.github.bakil309275.alaisai.core.network.model.DeviceVerificationLogic
import io.github.bakil309275.alaisai.core.network.model.ForgotCheckRequest
import io.github.bakil309275.alaisai.core.network.model.LoginChallengeDto
import io.github.bakil309275.alaisai.core.network.model.PersistedChallengeState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceVerificationLogicTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun sampleChallenge(expires: Long = 10_000L): PersistedChallengeState =
        PersistedChallengeState(
            challenge = LoginChallengeDto(
                id = "0123456789abcdef",
                cs = "0123456789abcdef01234567",
                name = "أحمد",
                label = "Pixel 9",
                expires = expires,
            ),
            expires = expires,
        )

    @Test
    fun peekAndClaimRequests_neverSerializeCodeKey_matchingWorkerJs() {
        val peekJson = json.encodeToString(ChallengePeekRequest(id = "0123456789abcdef", cs = "0123456789abcdef01234567"))
        assertTrue(peekJson.contains("\"peek\":true"))
        assertFalse(peekJson.contains("\"code\""))

        val claimJson = json.encodeToString(ChallengeClaimRequest(id = "0123456789abcdef", cs = "0123456789abcdef01234567"))
        assertFalse(claimJson.contains("\"code\""))
        assertFalse(claimJson.contains("\"peek\""))

        val forgotCheckJson = json.encodeToString(ForgotCheckRequest(id = "0123456789abcdef", cs = "0123456789abcdef01234567"))
        assertTrue(forgotCheckJson.contains("\"checkOnly\":true"))
        assertFalse(forgotCheckJson.contains("\"newPassword\""))
    }

    @Test
    fun applySendResponse_ownerRequest_extendsExpiryAndMarksOwnerReq() {
        val cur = sampleChallenge(expires = 1_000L)
        val resp = ChallengeSendResponse(
            ok = true,
            method = "owner",
            ownerReq = true,
            st = "pending",
            expires = 86_401_000L,
            msg = "تم إرسال طلبك إلى المالك",
        )
        val next = DeviceVerificationLogic.applySendResponse(cur, "owner", resp)
        assertTrue(next.ownerReq)
        assertEquals("owner", next.method)
        assertEquals(86_401_000L, next.expires)
        assertEquals("pending", next.st)
        assertEquals("تم إرسال طلبك إلى المالك", next.infoMsg)
    }

    @Test
    fun applySendResponse_unavailable_setsWarningWithoutClearingOwnerReq() {
        val cur = sampleChallenge().copy(ownerReq = true)
        val resp = ChallengeSendResponse(
            ok = false,
            unavailable = true,
            error = "لا يوجد جهاز معتمد مسجل لهذا الحساب حالياً",
        )
        val next = DeviceVerificationLogic.applySendResponse(cur, "trusted", resp)
        assertTrue(next.ownerReq)
        assertEquals("trusted", next.method)
        assertEquals("لا يوجد جهاز معتمد مسجل لهذا الحساب حالياً", next.warnMsg)
        assertEquals(null, next.infoMsg)
    }

    @Test
    fun applyPeekResponse_transitionsPendingToOkAndStopsPolling() {
        val cur = sampleChallenge(expires = 10_000L).copy(ownerReq = true)
        assertTrue(DeviceVerificationLogic.shouldPoll(cur, nowMs = 5_000L))
        assertFalse(DeviceVerificationLogic.shouldPoll(cur, nowMs = 15_000L))

        val approved = DeviceVerificationLogic.applyPeekResponse(
            cur,
            AuthResponse(ok = true, st = "ok", method = "owner", ownerReq = true, expires = 10_000L),
        )
        assertEquals("ok", approved.st)
        assertFalse(DeviceVerificationLogic.shouldPoll(approved, nowMs = 5_000L))
        assertTrue(
            DeviceVerificationLogic.approvalNotificationBody(true, "Pixel 9")
                .contains("من المالك"),
        )
    }

    @Test
    fun canOwnerApproveGuardItem_acceptsNewdeviceAndPwresetWhenPending() {
        val newDev = AdminGuardItemDto(id = 1, kind = "newdevice", st = "new", chal = "pending")
        val legacyNewDev = AdminGuardItemDto(id = 2, kind = "newdev", st = "new", chal = "")
        val pwReset = AdminGuardItemDto(id = 3, kind = "pwreset", st = "new", chal = "pending")
        val approved = AdminGuardItemDto(id = 4, kind = "newdevice", st = "new", chal = "ok")
        val archived = AdminGuardItemDto(id = 5, kind = "newdevice", st = "done", chal = "pending")
        val support = AdminGuardItemDto(id = 6, kind = "support", st = "new", chal = "")

        assertTrue(DeviceVerificationLogic.canOwnerApproveGuardItem(newDev, isArchivedView = false))
        assertTrue(DeviceVerificationLogic.canOwnerApproveGuardItem(legacyNewDev, isArchivedView = false))
        assertTrue(DeviceVerificationLogic.canOwnerApproveGuardItem(pwReset, isArchivedView = false))
        assertFalse(DeviceVerificationLogic.canOwnerApproveGuardItem(approved, isArchivedView = false))
        assertFalse(DeviceVerificationLogic.canOwnerApproveGuardItem(archived, isArchivedView = false))
        assertFalse(DeviceVerificationLogic.canOwnerApproveGuardItem(newDev, isArchivedView = true))
        assertFalse(DeviceVerificationLogic.canOwnerApproveGuardItem(support, isArchivedView = false))

        assertEquals("✅ اعتماد الجهاز", DeviceVerificationLogic.ownerApprovalButtonLabel("newdevice"))
        assertEquals("✅ اعتماد الاستعادة", DeviceVerificationLogic.ownerApprovalButtonLabel("pwreset"))
    }

    @Test
    fun isValidSixDigitCode_acceptsOnlySixDigits() {
        assertTrue(DeviceVerificationLogic.isValidSixDigitCode("123456"))
        assertTrue(DeviceVerificationLogic.isValidSixDigitCode(" 007891 "))
        assertFalse(DeviceVerificationLogic.isValidSixDigitCode("12345"))
        assertFalse(DeviceVerificationLogic.isValidSixDigitCode("1234567"))
        assertFalse(DeviceVerificationLogic.isValidSixDigitCode("12a456"))
    }
}
