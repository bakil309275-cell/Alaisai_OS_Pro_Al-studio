package io.github.bakil309275.alaisai.feature.sync

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncFeatureEnginesTest {

    private val validToken = "github_pat_1234567890abcdefghij"
    private val json = Json { ignoreUnknownKeys = true }

    private class FakeGitHubTransport(
        private val handler: (GitHubHttpRequest) -> GitHubHttpResponse,
    ) : GitHubHttpTransport {
        val requests = mutableListOf<GitHubHttpRequest>()

        override suspend fun execute(request: GitHubHttpRequest): GitHubHttpResponse {
            requests.add(request)
            return handler(request)
        }
    }

    private fun baseConfig(
        lastSha: String = "",
        lastFingerprint: String = "",
        mirrorAddons: Boolean = false,
        riskAck: Boolean = false,
        addonShas: Map<String, Map<String, String>> = emptyMap(),
    ) = GitHubSyncConfig(
        owner = "bakil309275",
        repo = "private-sync",
        branch = "main",
        path = "alaisai-backup.json",
        mirrorAddons = mirrorAddons,
        plainTextAddonsRiskAcknowledged = riskAck,
        lastSha = lastSha,
        lastFingerprint = lastFingerprint,
        addonShas = addonShas,
    )

    // --- GitHub API & SHA-1 Parity ---

    @Test
    fun `computes exact git blob sha1 matching git hash-object vector`() {
        val sha = GitHubApiSupport.computeGitBlobSha1("hello world\n")
        assertEquals("3b18e512dba79e4c8300dd08aeb37f8e728b8dad", sha)
    }

    @Test
    fun `translates github 401 403 and 429 errors without leaking token`() = runTest {
        val authTransport = FakeGitHubTransport { GitHubHttpResponse(401, body = "Bad creds") }
        val authErr = runCatching {
            GitHubApiSupport.callGitHub(authTransport, validToken, "/repos/a/b")
        }.exceptionOrNull() as SyncException
        assertEquals("auth", authErr.code)
        assertFalse(authErr.message.contains(validToken))

        val forbTransport = FakeGitHubTransport { GitHubHttpResponse(403, headers = mapOf("x-ratelimit-remaining" to "50")) }
        val forbErr = runCatching {
            GitHubApiSupport.callGitHub(forbTransport, validToken, "/repos/a/b")
        }.exceptionOrNull() as SyncException
        assertEquals("forbidden", forbErr.code)

        val rateTransport = FakeGitHubTransport { GitHubHttpResponse(403, headers = mapOf("x-ratelimit-remaining" to "0")) }
        val rateErr = runCatching {
            GitHubApiSupport.callGitHub(rateTransport, validToken, "/repos/a/b")
        }.exceptionOrNull() as SyncException
        assertEquals("rate", rateErr.code)
    }

    // --- EncryptedGitHubSyncEngine (src/sync.js) ---

    @Test
    fun `validates setup parameters matching sync js rules`() {
        val engine = EncryptedGitHubSyncEngine(FakeGitHubTransport { GitHubHttpResponse(200) })
        assertNull(engine.validateSetup("bakil309275", "my-repo", "main", "alaisai-backup.json", validToken, "strong-passphrase"))
        assertTrue(engine.validateSetup("-bad", "my-repo", "main", "a.json", validToken, "12345678") != null)
        assertTrue(engine.validateSetup("user", "..", "main", "a.json", validToken, "12345678") != null)
        assertTrue(engine.validateSetup("user", "repo", "main..bad", "a.json", validToken, "12345678") != null)
        assertTrue(engine.validateSetup("user", "repo", "main", "dir/../secret.json", validToken, "12345678") != null)
        assertTrue(engine.validateSetup("user", "repo", "main", "a.json", "short", "12345678") != null)
        assertTrue(engine.validateSetup("user", "repo", "main", "a.json", validToken, "1234567") != null)
    }

    @Test
    fun `push and pull round trip alaisai-cloud v1 wrapping backup envelope v2`() = runTest {
        var storedContentBase64: String? = null
        var storedSha = "sha-v1"
        val transport = FakeGitHubTransport { req ->
            when {
                req.method == "GET" && req.path.contains("/contents/") -> {
                    if (storedContentBase64 == null) {
                        GitHubHttpResponse(404)
                    } else {
                        GitHubHttpResponse(
                            200,
                            body = """{"type":"file","sha":"$storedSha","encoding":"base64","content":"$storedContentBase64"}""",
                        )
                    }
                }
                req.method == "GET" && req.path == "/repos/bakil309275/private-sync" -> {
                    GitHubHttpResponse(200, body = """{"full_name":"bakil309275/private-sync","private":true}""")
                }
                req.method == "PUT" && req.path.contains("/contents/") -> {
                    val bodyObj = json.parseToJsonElement(req.body!!).jsonObject
                    storedContentBase64 = bodyObj["content"]!!.jsonPrimitive.content
                    GitHubHttpResponse(201, body = """{"content":{"sha":"$storedSha"}}""")
                }
                else -> GitHubHttpResponse(404)
            }
        }
        val engine = EncryptedGitHubSyncEngine(transport, nowIsoProvider = { "2026-12-20T12:00:00.000Z" }, nowMsProvider = { 1000L })
        val payload = """{"data":{"notes":["مرحباً"],"version":2}}"""
        val pushOutcome = engine.push(
            config = baseConfig(),
            token = validToken,
            passphrase = "my-secret-passphrase",
            payloadJson = payload,
            iterations = 1000,
        )
        assertTrue(pushOutcome is SyncPushOutcome.Pushed)
        val pushed = pushOutcome as SyncPushOutcome.Pushed
        assertEquals("sha-v1", pushed.newSha)

        // Ensure remote content is encrypted alaisai-cloud v1 (no plaintext leaked)
        val remoteJson = AlaisaiCryptoEngine.decodeBase64(storedContentBase64!!).toString(Charsets.UTF_8)
        assertTrue(remoteJson.contains("\"format\":\"alaisai-cloud\""))
        assertTrue(remoteJson.contains("\"format\":\"alaisai-backup\""))
        assertFalse(remoteJson.contains("مرحباً"))

        // Pull & decrypt succeeds with right passphrase
        val preview = engine.fetchAndDecryptRemote(pushed.updatedConfig, validToken, "my-secret-passphrase")
        assertEquals("sha-v1", preview.remoteSha)
        assertEquals(payload, preview.decryptedPayloadJson)

        // Pull rejects wrong passphrase cleanly
        val passErr = runCatching {
            engine.fetchAndDecryptRemote(pushed.updatedConfig, validToken, "wrong-passphrase-123")
        }.exceptionOrNull() as SyncException
        assertEquals("pass", passErr.code)
    }

    @Test
    fun `detects sha conflict on push and reports correct check states`() = runTest {
        val transport = FakeGitHubTransport { req ->
            when {
                req.path.contains("/contents/") -> GitHubHttpResponse(
                    200,
                    body = """{"type":"file","sha":"remote-sha-2","encoding":"base64","content":"${AlaisaiCryptoEngine.encodeBase64("{}".toByteArray())}"}""",
                )
                else -> GitHubHttpResponse(200)
            }
        }
        val engine = EncryptedGitHubSyncEngine(transport)
        val sameFp = engine.computeFingerprint("{}")
        val cfgBehind = baseConfig(lastSha = "remote-sha-1", lastFingerprint = sameFp)
        val cfgConflict = baseConfig(lastSha = "remote-sha-1", lastFingerprint = "different-fp")

        assertEquals(SyncState.BEHIND, engine.checkState(cfgBehind, validToken, "{}"))
        assertEquals(SyncState.CONFLICT, engine.checkState(cfgConflict, validToken, "{}"))
        assertEquals(SyncState.LOCKED, engine.checkState(cfgBehind, "", "{}"))

        val pushResult = engine.push(
            config = cfgConflict,
            token = validToken,
            passphrase = "my-secret-passphrase",
            payloadJson = "{}",
            iterations = 1000,
        )
        assertTrue(pushResult is SyncPushOutcome.Conflict)
    }

    // --- GitFlashEngine (src/gitflash.js) ---

    @Test
    fun `gitflash validates paths compares sha1 and commits atomically with force false`() = runTest {
        val refPatchBodies = mutableListOf<String>()
        var treeAttempts = 0
        val transport = FakeGitHubTransport { req ->
            when {
                req.method == "GET" && req.path.endsWith("/git/ref/heads/main") ->
                    GitHubHttpResponse(200, body = """{"object":{"sha":"head-commit-1"}}""")
                req.method == "GET" && req.path.endsWith("/git/commits/head-commit-1") ->
                    GitHubHttpResponse(200, body = """{"sha":"head-commit-1","tree":{"sha":"head-tree-1"}}""")
                req.method == "POST" && req.path.endsWith("/git/blobs") ->
                    GitHubHttpResponse(201, body = """{"sha":"blob-new-sha"}""")
                req.method == "POST" && req.path.endsWith("/git/trees") -> {
                    treeAttempts++
                    // Simulate missing workflow scope rejecting .github/ on first try
                    if (treeAttempts == 1 && req.body!!.contains(".github/")) {
                        GitHubHttpResponse(404)
                    } else {
                        GitHubHttpResponse(201, body = """{"sha":"new-tree-2"}""")
                    }
                }
                req.method == "POST" && req.path.endsWith("/git/commits") ->
                    GitHubHttpResponse(201, body = """{"sha":"new-commit-2","tree":{"sha":"new-tree-2"}}""")
                req.method == "PATCH" && req.path.endsWith("/git/refs/heads/main") -> {
                    refPatchBodies.add(req.body!!)
                    GitHubHttpResponse(200, body = """{"object":{"sha":"new-commit-2"}}""")
                }
                else -> GitHubHttpResponse(404)
            }
        }
        val engine = GitFlashEngine(transport)

        assertTrue(engine.isValidRepoPath("src/app.kt"))
        assertFalse(engine.isValidRepoPath("/leading.txt"))
        assertFalse(engine.isValidRepoPath("trailing/"))
        assertFalse(engine.isValidRepoPath("a//b.txt"))
        assertFalse(engine.isValidRepoPath("a\\b.txt"))
        assertFalse(engine.isValidRepoPath("../escape.txt"))
        assertFalse(engine.isValidRepoPath(".git/config"))

        val sameBytes = "hello world\n".toByteArray(Charsets.UTF_8)
        val sameSha = GitHubApiSupport.computeGitBlobSha1(sameBytes)
        val diff = engine.compare(
            localFiles = listOf(
                GitFlashLocalFile("same.txt", sameBytes),
                GitFlashLocalFile("changed.txt", "new".toByteArray()),
                GitFlashLocalFile("added.txt", "add".toByteArray()),
            ),
            remoteTree = listOf(
                GitTreeBlobEntry("same.txt", sameSha, sameBytes.size.toLong()),
                GitTreeBlobEntry("changed.txt", "old-sha", 3),
                GitTreeBlobEntry("extra.txt", "extra-sha", 5),
            ),
        )
        assertEquals(listOf("added.txt"), diff.newFiles.map { it.relativePath })
        assertEquals(listOf("changed.txt"), diff.changedFiles.map { it.relativePath })
        assertEquals(listOf("same.txt"), diff.sameFiles.map { it.relativePath })
        assertEquals(listOf("extra.txt"), diff.extraRemoteFiles.map { it.path })

        val ref = GitFlashRepoRef("bakil309275", "private-sync", "main")
        val commitRes = engine.commitAtomic(
            ref = ref,
            token = validToken,
            entries = listOf(
                GitFlashCommitEntry("added.txt", base64Content = AlaisaiCryptoEngine.encodeBase64("add".toByteArray())),
                GitFlashCommitEntry(".github/workflows/ci.yml", base64Content = AlaisaiCryptoEngine.encodeBase64("name: ci".toByteArray())),
            ),
            message = "atomic upload",
        )
        assertTrue(commitRes.committed)
        assertEquals(listOf(".github/workflows/ci.yml"), commitRes.skippedGithubPaths)
        val patchJson = json.parseToJsonElement(refPatchBodies.single()).jsonObject
        assertFalse(patchJson["force"]!!.jsonPrimitive.boolean)
    }

    @Test
    fun `gitflash preview caps text at 1mb`() = runTest {
        val bigBase64 = AlaisaiCryptoEngine.encodeBase64(ByteArray(GitFlashEngine.MAX_VIEW_BYTES + 1) { 'a'.code.toByte() })
        val smallBase64 = AlaisaiCryptoEngine.encodeBase64("hello".toByteArray(Charsets.UTF_8))
        val transport = FakeGitHubTransport { req ->
            val content = if (req.path.endsWith("/big")) bigBase64 else smallBase64
            GitHubHttpResponse(200, body = """{"sha":"s","content":"$content"}""")
        }
        val engine = GitFlashEngine(transport)
        val ref = GitFlashRepoRef("bakil309275", "private-sync", "main")
        assertTrue(engine.readBlobForPreview(ref, validToken, "big") is GitFlashBlobPreview.BinaryOrTooLarge)
        val small = engine.readBlobForPreview(ref, validToken, "small") as GitFlashBlobPreview.Text
        assertEquals("hello", small.content)
    }

    // --- RepoAddonsMirrorEngine (src/repo-addons.js) ---

    @Test
    fun `repo addons requires explicit plain text warning ack rejects hash names and enforces deletion whitelist`() = runTest {
        val transport = FakeGitHubTransport { GitHubHttpResponse(200) }
        val mirror = RepoAddonsMirrorEngine(GitFlashEngine(transport))

        // Deletion whitelist checks
        assertTrue(mirror.isDeletableRemotePath("addons/my-addon/manifest.json"))
        assertTrue(mirror.isDeletableRemotePath("catalog/src/my-addon/index.html"))
        assertTrue(mirror.isDeletableRemotePath("catalog/addons/my-addon.alaisai-addon.json"))
        assertFalse(mirror.isDeletableRemotePath("src/main.js"))
        assertFalse(mirror.isDeletableRemotePath(".github/workflows/ci.yml"))
        assertFalse(mirror.isDeletableRemotePath("addons/../secret.txt"))

        // `#` rejected in addon name
        assertTrue(mirror.publishNameError("bad#name") != null)
        assertNull(mirror.publishNameError("good-name"))

        // Explicit security warning gate
        val unackErr = runCatching {
            mirror.mirrorToRemote(
                config = baseConfig(mirrorAddons = true, riskAck = false),
                token = validToken,
                localAddons = emptyList(),
            )
        }.exceptionOrNull() as SyncException
        assertEquals("mirror_warning_not_acknowledged", unackErr.code)
        assertTrue(transport.requests.isEmpty())
    }

    @Test
    fun `repo addons classifies scan states and mirrors only eligible local addons`() = runTest {
        val remoteAddonsManifestSha = GitHubApiSupport.computeGitBlobSha1("""{"name":"A"}""")
        val remoteModifiedSha = GitHubApiSupport.computeGitBlobSha1("""{"name":"B-remote"}""")
        val localB = MirrorLocalAddon("addon-b", "local", listOf(MirrorAddonFile("manifest.json", """{"name":"B-local"}""", false)))
        val localA = MirrorLocalAddon("addon-a", "local", listOf(MirrorAddonFile("manifest.json", """{"name":"A"}""", false)))
        val localGone = MirrorLocalAddon("addon-gone", "local", listOf(MirrorAddonFile("manifest.json", """{"name":"Gone"}""", false)))
        val localHash = MirrorLocalAddon("bad#addon", "local", listOf(MirrorAddonFile("manifest.json", "{}", false)))
        val localCatalog = MirrorLocalAddon("catalog-app", "catalog", listOf(MirrorAddonFile("manifest.json", "{}", false)))
        val localNew = MirrorLocalAddon("new-local", "local", listOf(MirrorAddonFile("manifest.json", """{"name":"New"}""", false)))

        var committedBlobCount = 0
        val transport = FakeGitHubTransport { req ->
            when {
                req.method == "GET" && req.path.endsWith("/git/ref/heads/main") ->
                    GitHubHttpResponse(200, body = """{"object":{"sha":"h1"}}""")
                req.method == "GET" && req.path.endsWith("/git/commits/h1") ->
                    GitHubHttpResponse(200, body = """{"sha":"h1","tree":{"sha":"t1"}}""")
                req.method == "GET" && req.path.contains("/git/trees/t1?recursive=1") ->
                    GitHubHttpResponse(
                        200,
                        body = """{"tree":[
                            {"path":"addons/addon-a/manifest.json","type":"blob","sha":"$remoteAddonsManifestSha"},
                            {"path":"addons/addon-b/manifest.json","type":"blob","sha":"$remoteModifiedSha"},
                            {"path":"addons/only-remote/manifest.json","type":"blob","sha":"rem-sha"}
                        ],"truncated":false}""",
                    )
                req.method == "POST" && req.path.endsWith("/git/blobs") -> {
                    committedBlobCount++
                    GitHubHttpResponse(201, body = """{"sha":"new-blob-$committedBlobCount"}""")
                }
                req.method == "POST" && req.path.endsWith("/git/trees") ->
                    GitHubHttpResponse(201, body = """{"sha":"t2"}""")
                req.method == "POST" && req.path.endsWith("/git/commits") ->
                    GitHubHttpResponse(201, body = """{"sha":"c2","tree":{"sha":"t2"}}""")
                req.method == "PATCH" && req.path.endsWith("/git/refs/heads/main") ->
                    GitHubHttpResponse(200, body = """{"object":{"sha":"c2"}}""")
                else -> GitHubHttpResponse(404)
            }
        }
        val mirror = RepoAddonsMirrorEngine(GitFlashEngine(transport))

        val tracked = mapOf(
            "addon-a" to mapOf("manifest.json" to remoteAddonsManifestSha),
            "addon-b" to mapOf("manifest.json" to GitHubApiSupport.computeGitBlobSha1("""{"name":"B-old"}""")),
            "addon-gone" to mapOf("manifest.json" to GitHubApiSupport.computeGitBlobSha1("""{"name":"Gone"}""")),
        )
        val remoteTree = listOf(
            GitTreeBlobEntry("addons/addon-a/manifest.json", remoteAddonsManifestSha),
            GitTreeBlobEntry("addons/addon-b/manifest.json", remoteModifiedSha),
            GitTreeBlobEntry("addons/only-remote/manifest.json", "rem-sha"),
        )
        val items = mirror.classifyRemoteAddons(remoteTree, listOf(localA, localB, localGone), tracked).associateBy { it.name }
        assertEquals(RepoAddonSyncState.CURRENT, items["addon-a"]?.state)
        assertEquals(RepoAddonSyncState.CONFLICT, items["addon-b"]?.state)
        assertEquals(RepoAddonSyncState.NEW, items["only-remote"]?.state)
        assertEquals(RepoAddonSyncState.GONE, items["addon-gone"]?.state)

        // Mirror skips catalog, skips bad#addon, does NOT overwrite addon-b, does NOT re-upload addon-gone, writes only new-local
        val res = mirror.mirrorToRemote(
            config = baseConfig(mirrorAddons = true, riskAck = true, addonShas = tracked),
            token = validToken,
            localAddons = listOf(localA, localB, localGone, localHash, localCatalog, localNew),
        )
        assertFalse(res.skipped)
        assertEquals(1, res.wroteCount)
        assertEquals(0, res.removedCount)
        assertEquals(1, res.warnings.size)
        assertTrue(res.warnings.single().contains('#'))
        assertTrue(res.committed)
        assertTrue(res.updatedTrackedShas.containsKey("new-local"))
    }

    @Test
    fun `commitInChunks commits every batch incrementally and preserves earlier commits on failure`() = runTest {
        var commitCounter = 0
        var headCommit = "c0"
        var headTree = "t0"
        var blobSeq = 0
        val commitMessages = mutableListOf<String>()

        val okTransport = FakeGitHubTransport { req ->
            when {
                req.method == "GET" && req.path.endsWith("/git/ref/heads/main") ->
                    GitHubHttpResponse(200, body = """{"object":{"sha":"$headCommit"}}""")
                req.method == "GET" && req.path.contains("/git/commits/") ->
                    GitHubHttpResponse(200, body = """{"sha":"$headCommit","tree":{"sha":"$headTree"}}""")
                req.method == "POST" && req.path.endsWith("/git/blobs") -> {
                    val seq = ++blobSeq
                    GitHubHttpResponse(201, body = """{"sha":"blob-$seq"}""")
                }
                req.method == "POST" && req.path.endsWith("/git/trees") ->
                    GitHubHttpResponse(201, body = """{"sha":"t-${commitCounter + 1}"}""")
                req.method == "POST" && req.path.endsWith("/git/commits") -> {
                    commitCounter++
                    val msg = json.parseToJsonElement(req.body!!).jsonObject["message"]!!.jsonPrimitive.content
                    commitMessages.add(msg)
                    GitHubHttpResponse(201, body = """{"sha":"c-$commitCounter","tree":{"sha":"t-$commitCounter"}}""")
                }
                req.method == "PATCH" && req.path.endsWith("/git/refs/heads/main") -> {
                    val obj = json.parseToJsonElement(req.body!!).jsonObject
                    assertFalse(obj["force"]!!.jsonPrimitive.boolean)
                    headCommit = obj["sha"]!!.jsonPrimitive.content
                    headTree = "t-$commitCounter"
                    GitHubHttpResponse(200, body = """{"object":{"sha":"$headCommit"}}""")
                }
                else -> GitHubHttpResponse(404)
            }
        }

        val engine = GitFlashEngine(okTransport)
        val ref = GitFlashRepoRef(owner = "user", repo = "demo", branch = "main")
        val entries = (1..25).map { i ->
            GitFlashCommitEntry(path = "src/f$i.txt", base64Content = "aGVsbG8=")
        }
        val chunkRes = engine.commitInChunks(ref = ref, token = validToken, entries = entries, message = "Batch", chunkSize = 10)
        assertEquals(3, chunkRes.totalChunks)
        assertEquals(3, chunkRes.committedChunks)
        assertEquals(25, chunkRes.committedFiles)
        assertEquals("c-3", chunkRes.lastCommitSha)
        assertNull(chunkRes.failedAtChunk)
        assertEquals(listOf("Batch [1/3]", "Batch [2/3]", "Batch [3/3]"), commitMessages)

        // Now verify partial failure at chunk 3 leaves chunks 1 and 2 (20 files) committed
        var failCommitNum = 0
        var failBlobNum = 0
        val partialTransport = FakeGitHubTransport { req ->
            when {
                req.method == "GET" && req.path.endsWith("/git/ref/heads/main") ->
                    GitHubHttpResponse(200, body = """{"object":{"sha":"p-$failCommitNum"}}""")
                req.method == "GET" && req.path.contains("/git/commits/") ->
                    GitHubHttpResponse(200, body = """{"sha":"p-$failCommitNum","tree":{"sha":"pt-$failCommitNum"}}""")
                req.method == "POST" && req.path.endsWith("/git/blobs") -> {
                    failBlobNum++
                    if (failBlobNum > 20) GitHubHttpResponse(503, body = "Network lost")
                    else GitHubHttpResponse(201, body = """{"sha":"pb-$failBlobNum"}""")
                }
                req.method == "POST" && req.path.endsWith("/git/trees") ->
                    GitHubHttpResponse(201, body = """{"sha":"pt-${failCommitNum + 1}"}""")
                req.method == "POST" && req.path.endsWith("/git/commits") -> {
                    failCommitNum++
                    GitHubHttpResponse(201, body = """{"sha":"p-$failCommitNum","tree":{"sha":"pt-$failCommitNum"}}""")
                }
                req.method == "PATCH" && req.path.endsWith("/git/refs/heads/main") ->
                    GitHubHttpResponse(200, body = """{"object":{"sha":"p-$failCommitNum"}}""")
                else -> GitHubHttpResponse(404)
            }
        }
        val partialEngine = GitFlashEngine(partialTransport)
        val partialRes = partialEngine.commitInChunks(ref = ref, token = validToken, entries = entries, message = "Batch", chunkSize = 10)
        assertEquals(3, partialRes.totalChunks)
        assertEquals(2, partialRes.committedChunks)
        assertEquals(20, partialRes.committedFiles)
        assertEquals("p-2", partialRes.lastCommitSha)
        assertEquals(3, partialRes.failedAtChunk)
        assertTrue(partialRes.errorMessage != null)
    }
}
