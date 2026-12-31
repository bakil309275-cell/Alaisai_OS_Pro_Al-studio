package io.github.bakil309275.alaisai.feature.sync.cloud

import io.github.bakil309275.alaisai.feature.sync.SyncException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream

class GoogleDrivePkceAndProviderTest {

    @Test
    fun `pkce flow uses S256 without client_secret validates state and refreshes or revokes tokens`() = runTest {
        var nowMs = 1_000_000L
        val recordedBodies = mutableListOf<String>()
        val transport = object : CloudHttpTransport {
            override suspend fun execute(request: CloudHttpRequest): CloudHttpResponse {
                val body = request.body?.toString(Charsets.UTF_8).orEmpty()
                recordedBodies.add("${request.url}::$body")
                return when {
                    request.url == GoogleDrivePkceAuth.TOKEN_ENDPOINT && "authorization_code" in body -> {
                        CloudHttpResponse(
                            200,
                            headers = emptyMap(),
                            body = """{"access_token":"acc_1","refresh_token":"ref_1","expires_in":3600}"""
                                .toByteArray(Charsets.UTF_8),
                        )
                    }
                    request.url == GoogleDrivePkceAuth.TOKEN_ENDPOINT && "refresh_token" in body -> {
                        CloudHttpResponse(
                            200,
                            headers = emptyMap(),
                            body = """{"access_token":"acc_2","expires_in":3600}"""
                                .toByteArray(Charsets.UTF_8),
                        )
                    }
                    request.url == GoogleDrivePkceAuth.REVOKE_ENDPOINT -> CloudHttpResponse(200)
                    else -> CloudHttpResponse(404)
                }
            }
        }

        val pkce = GoogleDrivePkceAuth(transport = transport, clockMs = { nowMs })
        val session = pkce.createAuthorizationRequest(clientId = "999111.apps.googleusercontent.com")
        assertTrue(session.codeVerifier.length in 43..128)
        assertEquals(pkce.computeS256Challenge(session.codeVerifier), session.codeChallenge)
        assertTrue(session.authorizationUrl.contains("code_challenge_method=S256"))
        assertTrue(session.authorizationUrl.contains("drive.file"))
        assertFalse(session.authorizationUrl.contains("client_secret"))

        // Wrong state rejected
        try {
            pkce.extractAndValidateAuthCode(
                "${GoogleDrivePkceAuth.DEFAULT_REDIRECT_URI}?state=wrong&code=auth_code_12345",
                session,
            )
            fail("Expected auth_state_mismatch")
        } catch (e: SyncException) {
            assertEquals("auth_state_mismatch", e.code)
        }

        // Valid callback extracts auth code
        val code = pkce.extractAndValidateAuthCode(
            "${GoogleDrivePkceAuth.DEFAULT_REDIRECT_URI}?state=${session.state}&code=auth_code_12345",
            session,
        )
        assertEquals("auth_code_12345", code)

        // Token exchange omits client_secret and calculates expiry
        val tokens = pkce.exchangeAuthCode(session, code)
        assertEquals("acc_1", tokens.accessToken)
        assertEquals("ref_1", tokens.refreshToken)
        assertFalse(tokens.isAccessTokenExpired(nowMs))
        assertTrue(recordedBodies.first().contains("code_verifier=${session.codeVerifier}"))
        assertFalse(recordedBodies.first().contains("client_secret"))

        // Expiry detection + refresh without client_secret
        nowMs += 3_600_000L
        assertTrue(tokens.isAccessTokenExpired(nowMs))
        val refreshed = pkce.refreshAccessToken(tokens)
        assertEquals("acc_2", refreshed.accessToken)
        assertEquals("ref_1", refreshed.refreshToken)
        assertFalse(recordedBodies[1].contains("client_secret"))

        // Revocation succeeds
        assertTrue(pkce.revokeToken(refreshed.refreshToken))

        // Expired PKCE session rejected
        nowMs += GoogleDrivePkceAuth.MAX_SESSION_AGE_MS + 1_000L
        try {
            pkce.extractAndValidateAuthCode(
                "${GoogleDrivePkceAuth.DEFAULT_REDIRECT_URI}?state=${session.state}&code=late_code_12345",
                session,
            )
            fail("Expected auth_expired")
        } catch (e: SyncException) {
            assertEquals("auth_expired", e.code)
        }
    }

    @Test
    fun `googleDrive browsable operations stream large uploads and support folder crud`() = runTest {
        var streamedLength: Long? = null
        var streamedBytes = ByteArray(0)
        var lastMethod = ""
        val tokens = object : GoogleDriveTokenProvider {
            override suspend fun getAccessToken(clientId: String, scope: String, interactive: Boolean): String =
                "live_tok"
            override suspend fun invalidateToken(clientId: String) {}
        }

        val transport = object : CloudHttpTransport {
            override suspend fun execute(request: CloudHttpRequest): CloudHttpResponse {
                lastMethod = request.method
                val writer = request.bodyWriter
                if (writer != null) {
                    streamedLength = request.bodyLength
                    val out = ByteArrayOutputStream()
                    writer(out)
                    streamedBytes = out.toByteArray()
                }
                return when {
                    request.method == "GET" && "mimeType%3D" in request.url && "parents" !in request.url ->
                        CloudHttpResponse(200, headers = emptyMap(), body = """{"files":[{"id":"root_1"}]}""".toByteArray())
                    request.method == "POST" && "fields=id,name,mimeType" in request.url ->
                        CloudHttpResponse(
                            200,
                            headers = emptyMap(),
                            body = """{"id":"sub_1","name":"Docs","mimeType":"application/vnd.google-apps.folder"}""".toByteArray(),
                        )
                    request.method == "GET" && "name%3D" in request.url && "parents" in request.url ->
                        CloudHttpResponse(200, headers = emptyMap(), body = """{"files":[{"id":"sub_1"}]}""".toByteArray())
                    request.method == "GET" && "parents" in request.url ->
                        CloudHttpResponse(
                            200,
                            headers = emptyMap(),
                            body = """{"files":[{"id":"file_1","name":"report.pdf","size":"12","mimeType":"application/pdf"}]}""".toByteArray(),
                        )
                    request.method == "POST" && "uploadType=multipart" in request.url ->
                        CloudHttpResponse(200, headers = emptyMap(), body = """{"id":"f_big","size":"300000"}""".toByteArray())
                    request.method == "PATCH" ->
                        CloudHttpResponse(200, headers = emptyMap(), body = """{"id":"file_1","name":"renamed.pdf"}""".toByteArray())
                    request.method == "GET" && "alt=media" in request.url ->
                        CloudHttpResponse(200, headers = emptyMap(), body = "pdf-bytes".toByteArray())
                    request.method == "DELETE" -> CloudHttpResponse(204)
                    else -> CloudHttpResponse(404)
                }
            }
        }

        val provider = GoogleDriveCloudProvider(
            sourceId = "gd_test",
            clientId = "12345.apps.googleusercontent.com",
            tokenProvider = tokens,
            transport = transport,
        )

        val folder = provider.createDirectory("", "Docs")
        assertTrue(folder.isDirectory)
        assertEquals("Docs", folder.name)

        val items = provider.listPath("Docs")
        assertEquals(1, items.size)
        assertEquals("Docs/report.pdf", items.first().relativePath)

        // Large payload (> 256 KB) uses streaming bodyWriter + bodyLength
        val largeBytes = ByteArray(300_000) { 'A'.code.toByte() }
        val uploaded = provider.putAt("Docs", "big.bin", largeBytes, "application/octet-stream")
        assertEquals("f_big", uploaded.ref)
        assertNotNull(streamedLength)
        assertTrue(streamedBytes.size.toLong() == streamedLength)

        // Rename + download + delete
        provider.renameAt("Docs", "report.pdf", "renamed.pdf")
        assertEquals("PATCH", lastMethod)
        assertArrayEquals("pdf-bytes".toByteArray(), provider.getAt("Docs", "report.pdf"))
        provider.deleteAt("Docs", "report.pdf")
        assertEquals("DELETE", lastMethod)
    }
}
