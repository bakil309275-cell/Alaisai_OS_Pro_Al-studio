package io.github.bakil309275.alaisai.core.network

import io.github.bakil309275.alaisai.core.network.api.AlaisaiApi
import io.github.bakil309275.alaisai.core.network.api.EcoApi
import io.github.bakil309275.alaisai.core.network.model.ChallengeClaimRequest
import io.github.bakil309275.alaisai.core.network.model.ChallengePeekRequest
import io.github.bakil309275.alaisai.core.network.model.ChallengeSendRequest
import io.github.bakil309275.alaisai.core.network.model.ForgotCheckRequest
import io.github.bakil309275.alaisai.core.network.model.GuardAnswerRequest
import io.github.bakil309275.alaisai.core.network.model.LoginRequest
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

/**
 * Real Retrofit + OkHttp contract verification against [MockWebServer] (CI Suite #22).
 *
 * Covers success schemas matching the reference Worker/D1 server (`worker.js` & `eco.js`),
 * Authorization header forwarding, request payloads, HTTP error codes (401/403/404/500),
 * and read timeouts.
 */
class ApiMockWebServerTest {

    private lateinit var server: MockWebServer
    private lateinit var alaisaiApi: AlaisaiApi
    private lateinit var ecoApi: EcoApi

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
        encodeDefaults = true
    }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val baseUrl = server.url("/")
        val okHttp = OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.SECONDS)
            .writeTimeout(2, TimeUnit.SECONDS)
            .build()
        val retrofit = Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttp)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
        alaisaiApi = retrofit.create(AlaisaiApi::class.java)
        ecoApi = retrofit.create(EcoApi::class.java)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun health_parsesSuccessPayloadAndForwardsDeepQuery() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"ok":true,"db":true,"t":1700000123}"""),
        )
        val res = alaisaiApi.health(deep = "1")
        assertTrue(res.ok)
        assertEquals(true, res.db)
        assertEquals(1700000123L, res.t)

        val recorded = server.takeRequest()
        assertEquals("GET", recorded.method)
        assertEquals("/v1/health?deep=1", recorded.path)
    }

    @Test
    fun login_sendsJsonBodyAndParsesToken() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"token":"tok_abc123","user":{"id":5,"ident":"ali","name":"علي"}}"""),
        )
        val res = alaisaiApi.login(
            LoginRequest(ident = "ali", password = "Password#99", did = "device_0123456789abcd"),
        )
        assertEquals("tok_abc123", res.token)
        assertEquals(5, res.user?.id)

        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("/v1/auth/login", recorded.path)
        val sent = recorded.body.readUtf8()
        assertTrue(sent.contains("\"ident\":\"ali\""))
        assertTrue(sent.contains("\"did\":\"device_0123456789abcd\""))
    }

    @Test
    fun ownerEcoContracts_forwardBearerAndDecodeD1JsonShapes() = runTest {
        val bearer = "Bearer owner_secret_key"
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"items":[{"id":7,"uid":42,"name":"وكيل عدن","phone":"777111222","lv":"[0,1,3]","note":"نشط","st":"active","ts":1700000,"vf":1}]}"""),
        )
        val agents = ecoApi.getOwnerAgents(bearer)
        assertEquals(1, agents.items.size)
        assertTrue(agents.items.first().isVerified)
        assertEquals(listOf(0, 1, 3), agents.items.first().parsedLevelIndices)
        val reqAgents = server.takeRequest()
        assertEquals("/v1/eco/owner/agents", reqAgents.path)
        assertEquals(bearer, reqAgents.getHeader("Authorization"))

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"users":[{"id":5,"name":"سالم","ident":"salem","bal":25.0,"earn":4.5}],"cards":[],"payouts":[],"ledger":[]}"""),
        )
        val search = ecoApi.searchOwnerEco(bearer, "salem")
        assertEquals(1, search.users.size)
        assertEquals(25.0, search.users.first().bal, 0.001)
        val reqSearch = server.takeRequest()
        assertEquals("/v1/eco/owner/search?q=salem", reqSearch.path)
        assertEquals(bearer, reqSearch.getHeader("Authorization"))
    }

    @Test
    fun adminStorageProvidersAndGuard_matchReferenceContracts() = runTest {
        val bearer = "Bearer owner_key_xyz"
        server.enqueue(
            MockResponse().setResponseCode(200).setBody("""{"bound":true,"on":true,"limitMB":{"d1":2.0,"r2":50.0}}"""),
        )
        val storage = alaisaiApi.getAdminStorage(bearer)
        assertTrue(storage.bound)
        assertTrue(storage.on)
        assertEquals(50.0, storage.limitMB.r2, 0.001)
        assertEquals(bearer, server.takeRequest().getHeader("Authorization"))

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"email":{"on":true,"mode":"resend","from":"noreply@alaisai.app","url":"","hasKey":true,"hasAuth":false,"ready":true},"sms":{"on":false,"mode":"twilio","accountSid":"","from":"","url":"","hasToken":false,"hasAuth":false,"ready":false},"google":{"on":false,"clientId":"","ready":false},"envMail":true}""",
            ),
        )
        val providers = alaisaiApi.getAdminProviders(bearer)
        assertTrue(providers.email.ready)
        assertFalse(providers.sms.ready)
        assertEquals("/v1/admin/providers", server.takeRequest().path)

        server.enqueue(
            MockResponse().setResponseCode(200).setBody("""{"items":[{"id":"abcdef0123456789","label":"Android 15","ts":1701,"kind":"login"}]}"""),
        )
        val pending = alaisaiApi.getPendingGuardChallenges()
        assertEquals("abcdef0123456789", pending.items.first().id)
        assertEquals("/v1/guard/pending", server.takeRequest().path)

        server.enqueue(
            MockResponse().setResponseCode(200).setBody("""{"ok":true,"code":"654321"}"""),
        )
        val answer = alaisaiApi.answerGuardChallenge(GuardAnswerRequest(id = "abcdef0123456789", yes = true))
        assertTrue(answer.ok)
        assertEquals("654321", answer.code)
        assertEquals("/v1/guard/answer", server.takeRequest().path)
    }

    @Test
    fun newDeviceOwnerApprovalFlow_wireContractMatchesWorkerJs() = runTest {
        // 1. Client asks the owner for approval (method = "owner")
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"ok":true,"method":"owner","ownerReq":true,"st":"pending","expires":86401000,"msg":"تم إرسال طلبك إلى المالك بنجاح"}""",
            ),
        )
        val sendRes = alaisaiApi.sendLoginChallenge(
            ChallengeSendRequest(id = "0123456789abcdef", cs = "0123456789abcdef01234567", method = "owner"),
        )
        assertTrue(sendRes.ok)
        assertTrue(sendRes.ownerReq)
        assertEquals("pending", sendRes.st)
        assertEquals(86401000L, sendRes.expires)
        assertEquals("/v1/auth/challenge/send", server.takeRequest().path)

        // 2. Owner lists guard inbox (`kind = "newdevice"`, `chal = "pending"`)
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"items":[{"id":77,"uid":12,"ip":"203.0.113.5","kind":"newdevice","cat":"dev","sev":1,"text":"طلب اعتماد جهاز جديد","note":"صالح 24 ساعة","st":"new","ts":1700,"ref":"0123456789abcdef","chal":"pending","hasshot":1,"ubanned":0,"ufrozen":0,"ipuntil":0,"uname":"سالم"}]}""",
            ),
        )
        val guardRes = alaisaiApi.getAdminGuard(ownerBearer = "Bearer owner_secret", cat = "dev", view = "new")
        val item = guardRes.items.single()
        assertEquals("newdevice", item.kind)
        assertEquals("pending", item.chal)
        assertEquals("0123456789abcdef", item.ref)
        assertEquals("203.0.113.5", item.ip)
        assertEquals(1, item.hasshot)
        server.takeRequest()

        // 3. Client polls with peek=true and NO `code` field
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"ok":true,"st":"ok","method":"owner","ownerReq":true,"expires":86401000}""",
            ),
        )
        val peekRes = alaisaiApi.peekLoginChallenge(
            ChallengePeekRequest(id = "0123456789abcdef", cs = "0123456789abcdef01234567"),
        )
        assertEquals("ok", peekRes.st)
        val peekReq = server.takeRequest()
        assertEquals("/v1/auth/verify", peekReq.path)
        val peekBody = peekReq.body.readUtf8()
        assertTrue(peekBody.contains("\"peek\":true"))
        assertFalse(peekBody.contains("\"code\""))

        // 4. Client taps "Enter Now" with NO `code` and NO `peek` field
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"ok":true,"st":"done","token":"tok_after_owner","user":{"id":12,"ident":"salem","name":"سالم"}}""",
            ),
        )
        val claimRes = alaisaiApi.claimLoginChallenge(
            ChallengeClaimRequest(id = "0123456789abcdef", cs = "0123456789abcdef01234567"),
        )
        assertEquals("tok_after_owner", claimRes.token)
        val claimReq = server.takeRequest()
        assertEquals("/v1/auth/verify", claimReq.path)
        val claimBody = claimReq.body.readUtf8()
        assertFalse(claimBody.contains("\"code\""))
        assertFalse(claimBody.contains("\"peek\""))

        // 5. Forgot password checkOnly=true has no newPassword key
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"ok":true,"st":"ok","method":"owner","ownerReq":true,"expires":86401000}""",
            ),
        )
        val forgotCheck = alaisaiApi.checkForgotReset(
            ForgotCheckRequest(id = "0123456789abcdef", cs = "0123456789abcdef01234567"),
        )
        assertEquals("ok", forgotCheck.st)
        val forgotBody = server.takeRequest().body.readUtf8()
        assertTrue(forgotBody.contains("\"checkOnly\":true"))
        assertFalse(forgotBody.contains("\"newPassword\""))
    }

    @Test
    fun httpErrors_401_403_404_500_throwHttpExceptionWithExactCode() = runTest {
        val codes = listOf(401, 403, 404, 500)
        for (code in codes) {
            server.enqueue(
                MockResponse()
                    .setResponseCode(code)
                    .setBody("""{"error":"err_$code"}"""),
            )
            try {
                alaisaiApi.getAdminStorage("Bearer bad_key")
                fail("Expected HttpException($code)")
            } catch (e: HttpException) {
                assertEquals(code, e.code())
            }
        }
    }

    @Test
    fun readTimeout_raisesSocketTimeoutException() = runTest {
        val shortClient = OkHttpClient.Builder()
            .connectTimeout(1, TimeUnit.SECONDS)
            .readTimeout(200, TimeUnit.MILLISECONDS)
            .build()
        val fastTimeoutApi = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(shortClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(AlaisaiApi::class.java)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeadersDelay(900, TimeUnit.MILLISECONDS)
                .setBody("""{"ok":true}"""),
        )
        try {
            fastTimeoutApi.health()
            fail("Expected SocketTimeoutException on delayed response")
        } catch (_: SocketTimeoutException) {
            // Expected timeout failure path.
        }
    }
}
