package io.github.bakil309275.alaisai.core.network

import io.github.bakil309275.alaisai.core.network.model.GoogleAuthContractHelper
import io.github.bakil309275.alaisai.core.network.model.GoogleAuthResponse
import io.github.bakil309275.alaisai.core.network.model.UserPrivateDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleAuthContractHelperTest {

    private val validToken = "eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9.valid_google_id_token"
    private val validDid = "device_id_1234567890"

    @Test
    fun `validates idToken did and paired challenge hex fields`() {
        val shortTok = GoogleAuthContractHelper.buildValidatedRequest("short", validDid)
        assertTrue(shortTok is GoogleAuthContractHelper.ValidationResult.Invalid)

        val badDid = GoogleAuthContractHelper.buildValidatedRequest(validToken, "bad")
        assertTrue(badDid is GoogleAuthContractHelper.ValidationResult.Invalid)

        val unpaired = GoogleAuthContractHelper.buildValidatedRequest(
            idToken = validToken,
            did = validDid,
            challengeId = "0123456789abcdef",
            challengeCs = null,
        )
        assertTrue(unpaired is GoogleAuthContractHelper.ValidationResult.Invalid)

        val valid = GoogleAuthContractHelper.buildValidatedRequest(
            idToken = validToken,
            did = validDid,
            challengeId = "0123456789ABCDEF",
            challengeCs = "0123456789ABCDEF01234567",
        )
        assertTrue(valid is GoogleAuthContractHelper.ValidationResult.Valid)
        val req = (valid as GoogleAuthContractHelper.ValidationResult.Valid).request
        assertEquals("0123456789abcdef", req.challengeId)
        assertEquals("0123456789abcdef01234567", req.challengeCs)
    }

    @Test
    fun `classifies authenticated unavailable and http error responses accurately`() {
        val unavailable = GoogleAuthContractHelper.classifyResponse(
            GoogleAuthResponse(unavailable = true, error = "غير مفعلة"),
        )
        assertTrue(unavailable is GoogleAuthContractHelper.Outcome.Unavailable)

        val user = UserPrivateDto(id = 7, name = "Ali")
        val ok = GoogleAuthContractHelper.classifyResponse(
            GoogleAuthResponse(ok = true, token = "sess_tok", user = user),
        )
        assertTrue(ok is GoogleAuthContractHelper.Outcome.Authenticated)
        assertEquals("sess_tok", (ok as GoogleAuthContractHelper.Outcome.Authenticated).token)

        val err401 = GoogleAuthContractHelper.mapHttpError(401)
        assertTrue(err401 is GoogleAuthContractHelper.Outcome.Failed)
        assertEquals(401, (err401 as GoogleAuthContractHelper.Outcome.Failed).code)

        val err410 = GoogleAuthContractHelper.mapHttpError(410)
        assertEquals(410, (err410 as GoogleAuthContractHelper.Outcome.Failed).code)

        val err429 = GoogleAuthContractHelper.mapHttpError(429)
        assertEquals(429, (err429 as GoogleAuthContractHelper.Outcome.Failed).code)

        val err400Unavail = GoogleAuthContractHelper.mapHttpError(400, "خدمة الدخول غير مفعلة حالياً")
        assertTrue(err400Unavail is GoogleAuthContractHelper.Outcome.Unavailable)
    }
}
