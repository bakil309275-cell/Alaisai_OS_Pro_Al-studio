package io.github.bakil309275.alaisai.core.network

import io.github.bakil309275.alaisai.core.network.model.AdminProvidersResponse
import io.github.bakil309275.alaisai.core.network.model.AdminStorageResponse
import io.github.bakil309275.alaisai.core.network.model.AdminUsersResponse
import io.github.bakil309275.alaisai.core.network.model.EcoAdsResponse
import io.github.bakil309275.alaisai.core.network.model.EcoBackupsResponse
import io.github.bakil309275.alaisai.core.network.model.EcoConfigDto
import io.github.bakil309275.alaisai.core.network.model.EcoContractRules
import io.github.bakil309275.alaisai.core.network.model.EcoMeResponse
import io.github.bakil309275.alaisai.core.network.model.EcoOwnerAgentsResponse
import io.github.bakil309275.alaisai.core.network.model.EcoOwnerLedgerResponse
import io.github.bakil309275.alaisai.core.network.model.EcoOwnerSearchResponse
import io.github.bakil309275.alaisai.core.network.model.EcoRewardRequest
import io.github.bakil309275.alaisai.core.network.model.EcoRewardResponse
import io.github.bakil309275.alaisai.core.network.model.EcoSpendRequest
import io.github.bakil309275.alaisai.core.network.model.EcoSpendResponse
import io.github.bakil309275.alaisai.core.network.model.GuardAnswerResponse
import io.github.bakil309275.alaisai.core.network.model.GuardPendingResponse
import io.github.bakil309275.alaisai.core.network.model.OwnerAccessHelper
import io.github.bakil309275.alaisai.core.network.model.SubAckRequest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM contract & validation suite for Batch #8 (CI Suite #21).
 * Verifies exact JSON shapes from `eco.js` and `worker.js` and clamps matching `ecoSanitize`.
 */
class Batch8ContractAndGuardTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun sanitizeConfigUpdate_clampsAllNumericBounds() {
        val sanitized = EcoContractRules.sanitizeConfigUpdate(
            commissionPct = 150,
            addonCommissionPct = -5,
            minPayout = 99_999,
            xferMax = 0,
            xferDaily = 500_000,
        )
        assertEquals(90, sanitized.commissionPct)
        assertEquals(0, sanitized.addonCommissionPct)
        assertEquals(1_000, sanitized.minPayout)
        assertEquals(1, sanitized.xferMax)
        assertEquals(100_000, sanitized.xferDaily)
    }

    @Test
    fun normalizeAgentStatus_acceptsKnownValuesAndFallsBackSafely() {
        assertEquals("active", EcoContractRules.normalizeAgentStatus("active"))
        assertEquals("pending", EcoContractRules.normalizeAgentStatus("pending"))
        assertEquals("off", EcoContractRules.normalizeAgentStatus("off"))
        assertEquals("active", EcoContractRules.normalizeAgentStatus("suspended"))
        assertEquals("active", EcoContractRules.normalizeAgentStatus(""))
    }

    @Test
    fun isValidGuardChallengeId_enforcesStrict16HexPattern() {
        assertTrue(EcoContractRules.isValidGuardChallengeId("0123456789abcdef"))
        assertTrue(EcoContractRules.isValidGuardChallengeId("  deadbeefcafebabe  "))
        assertFalse(EcoContractRules.isValidGuardChallengeId("0123456789abcde")) // 15 chars
        assertFalse(EcoContractRules.isValidGuardChallengeId("0123456789abcdef0")) // 17 chars
        assertFalse(EcoContractRules.isValidGuardChallengeId("0123456789ABCDEF")) // uppercase rejected
        assertFalse(EcoContractRules.isValidGuardChallengeId("0123456789abcdeg")) // non-hex
        assertFalse(EcoContractRules.isValidGuardChallengeId(""))
    }

    @Test
    fun ecoOwnerAgentsResponse_parsesSqliteJsonStringLvSafely() {
        val raw = """
            {"items":[{"id":7,"uid":42,"name":"وكيل صنعاء","phone":"777000111","lv":"[0,2,2,9]","note":"معتمد","st":"pending","ts":1700000000,"vf":1}]}
        """.trimIndent()
        val parsed = json.decodeFromString<EcoOwnerAgentsResponse>(raw)
        assertEquals(1, parsed.items.size)
        val agent = parsed.items.first()
        assertEquals(7, agent.id)
        assertTrue(agent.isVerified)
        assertEquals(listOf(0, 2, 9), agent.parsedLevelIndices)
        assertEquals(listOf(0, 2), EcoContractRules.parseAgentLevels(agent.lv, maxLevels = 6))
    }

    @Test
    fun ecoOwnerSearchAndLedger_parseServerPayloads() {
        val ledgerRaw = """
            {"items":[{"id":12,"ts":1700001,"uid":5,"kind":"redeem","bal":10.5,"earn":0.0,"ref":"C-1","meta":"pin","name":"أحمد"}]}
        """.trimIndent()
        val ledger = json.decodeFromString<EcoOwnerLedgerResponse>(ledgerRaw)
        assertEquals(10.5, ledger.items.first().bal, 0.001)

        val searchRaw = """
            {
              "users":[{"id":5,"name":"أحمد","ident":"ahmed","bal":12.0,"earn":3.5}],
              "cards":[{"ref":"R1","batch":"B1","pkgname":"ذهبية","price":5.0,"hint":"1234","used_by":5,"used_at":1700,"revoked":0}],
              "payouts":[{"id":9,"uid":5,"amt":3.0,"method":"bank","acct":"77","st":"pending","ts":1701,"name":"أحمد"}],
              "ledger":[{"id":12,"ts":1700001,"uid":5,"kind":"gift","bal":-1.0,"earn":0.75,"ref":"G1","meta":""}]
            }
        """.trimIndent()
        val search = json.decodeFromString<EcoOwnerSearchResponse>(searchRaw)
        assertEquals(1, search.users.size)
        assertTrue(search.cards.first().isUsed)
        assertFalse(search.cards.first().isRevoked)
        assertEquals(3.0, search.payouts.first().amt, 0.001)
        assertEquals(0.75, search.ledger.first().earn, 0.001)
    }

    @Test
    fun adminUsersStorageProvidersAndGuard_parseServerPayloadsWithoutSecrets() {
        val usersRaw = """
            {"users":[{"id":1,"ident":"ali","name":"علي","ts":100,"banned":1}],"reports":[{"post":14,"n":3}]}
        """.trimIndent()
        val users = json.decodeFromString<AdminUsersResponse>(usersRaw)
        assertTrue(users.users.first().isBanned)
        assertEquals(3, users.reports.first().n)

        val storageRaw = """{"bound":true,"on":false,"limitMB":{"d1":2.0,"r2":15.0}}"""
        val storage = json.decodeFromString<AdminStorageResponse>(storageRaw)
        assertTrue(storage.bound)
        assertFalse(storage.on)
        assertEquals(15.0, storage.limitMB.r2, 0.001)

        val providersRaw = """
            {
              "email":{"on":true,"mode":"resend","from":"noreply@example.com","url":"","hasKey":true,"hasAuth":false,"ready":true},
              "sms":{"on":false,"mode":"twilio","accountSid":"","from":"","url":"","hasToken":false,"hasAuth":false,"ready":false},
              "google":{"on":false,"clientId":"","ready":false},
              "envMail":true
            }
        """.trimIndent()
        val providers = json.decodeFromString<AdminProvidersResponse>(providersRaw)
        assertTrue(providers.email.ready)
        assertTrue(providers.envMail)
        assertFalse(providers.sms.ready)

        val pendingRaw = """{"items":[{"id":"abcdef0123456789","label":"Chrome Linux","ts":999,"kind":"login"}]}"""
        val pending = json.decodeFromString<GuardPendingResponse>(pendingRaw)
        assertEquals("login", pending.items.first().kind)
        assertTrue(EcoContractRules.isValidGuardChallengeId(pending.items.first().id))

        val answerRaw = """{"ok":true,"code":"482913"}"""
        val answer = json.decodeFromString<GuardAnswerResponse>(answerRaw)
        assertTrue(answer.ok)
        assertEquals("482913", answer.code)
    }

    @Test
    fun batch12Dtos_adsRewardBackupsAndSubAck_roundTripSafely() {
        val adsRaw = """
            {"items":[{"id":15,"business":"متجر النور","text":"خصم ٢٠٪","region":"صنعاء","views":128}]}
        """.trimIndent()
        val ads = json.decodeFromString<EcoAdsResponse>(adsRaw)
        assertEquals(1, ads.items.size)
        assertEquals(15, ads.items.first().id)
        assertEquals(128, ads.items.first().views)

        val rewardReqJson = json.encodeToString(EcoRewardRequest(ad = "15"))
        assertTrue(rewardReqJson.contains("\"ad\":\"15\""))
        val rewardRes = json.decodeFromString<EcoRewardResponse>(
            """{"ok":true,"reward":"cash","amount":0.25,"bal":4.75}""",
        )
        assertTrue(rewardRes.ok)
        assertEquals(0.25, rewardRes.amount ?: 0.0, 0.001)
        assertEquals(4.75, rewardRes.bal ?: 0.0, 0.001)

        val backupsRaw = """
            {"items":[{"id":3,"ts":1735000000,"kind":"auto","size":49152}]}
        """.trimIndent()
        val backups = json.decodeFromString<EcoBackupsResponse>(backupsRaw)
        assertEquals(1, backups.items.size)
        assertEquals("auto", backups.items.first().kind)
        assertEquals(49152L, backups.items.first().size)

        val ackJson = json.encodeToString(SubAckRequest(id = 42, rk = "rk_secret_1"))
        assertTrue(ackJson.contains("\"id\":42"))
        assertTrue(ackJson.contains("\"rk\":\"rk_secret_1\""))
    }

    @Test
    fun batch13Dtos_ecoSpendAndCatalogOwnership_roundTripSafely() {
        val reqJson = json.encodeToString(
            EcoSpendRequest(
                kind = "ad",
                id = "ad_week",
                business = "متجر النور",
                text = "عروض حصرية",
                region = "صنعاء",
            ),
        )
        assertTrue(reqJson.contains("\"kind\":\"ad\""))
        assertTrue(reqJson.contains("\"id\":\"ad_week\""))
        assertTrue(reqJson.contains("\"region\":\"صنعاء\""))

        val res = json.decodeFromString<EcoSpendResponse>("""{"ok":true,"bal":12.5}""")
        assertTrue(res.ok)
        assertEquals(12.5, res.bal, 0.001)

        val cfg = json.decodeFromString<EcoConfigDto>(
            """
            {
              "plans":[{"id":"pro","name":"برو","price":5.0,"features":["بلا إعلانات"]}],
              "channels":[{"id":"vip","icon":"⭐","name":"قناة VIP","price":2.0,"owner":4}],
              "addons":[{"id":"tax","name":"الضرائب","price":3.0,"dev":7}],
              "adPackages":[{"id":"ad_week","name":"أسبوع","price":4.0,"desc":"ترويج"}]
            }
            """.trimIndent(),
        )
        assertEquals(1, cfg.plans.size)
        assertEquals(1, cfg.channels.size)
        assertEquals(1, cfg.addons.size)
        assertEquals(1, cfg.adPackages.size)

        val me = json.decodeFromString<EcoMeResponse>(
            """{"uid":8,"bal":12.5,"owned":[{"kind":"plan","id":"pro"}]}""",
        )
        assertEquals(1, me.owned.size)
        assertEquals("plan", me.owned.first().kind)
        assertEquals("pro", me.owned.first().id)
    }

    @Test
    fun ownerAccessHelper_enforcesKeyLengthUnauthorizedRevocationAndRepoIsolation() {
        assertEquals("abc123", OwnerAccessHelper.normalizeOwnerKey("  abc123  "))
        assertFalse(OwnerAccessHelper.isOwnerKeyLengthValid(""))
        assertFalse(OwnerAccessHelper.isOwnerKeyLengthValid("short_key_15chr"))
        assertTrue(OwnerAccessHelper.isOwnerKeyLengthValid("valid_key_16char"))
        assertTrue(OwnerAccessHelper.isOwnerKeyLengthValid("   valid_key_16char   "))

        assertTrue(OwnerAccessHelper.isOwnerUnauthorizedHttp(401))
        assertTrue(OwnerAccessHelper.isOwnerUnauthorizedHttp(403))
        assertFalse(OwnerAccessHelper.isOwnerUnauthorizedHttp(500))
        assertFalse(OwnerAccessHelper.isOwnerUnauthorizedHttp(503))
        assertFalse(OwnerAccessHelper.isOwnerUnauthorizedHttp(429))
        assertFalse(OwnerAccessHelper.isOwnerUnauthorizedHttp(0))

        assertTrue(OwnerAccessHelper.isDisallowedUserDefaultRepo("bakil309275-cell/Alaisai_OS_Pro"))
        assertTrue(OwnerAccessHelper.isDisallowedUserDefaultRepo("  BAKIL309275-CELL/alaisai_os_pro  "))
        assertFalse(OwnerAccessHelper.isDisallowedUserDefaultRepo(""))
        assertFalse(OwnerAccessHelper.isDisallowedUserDefaultRepo("my-user/my-private-sync"))
    }
}
