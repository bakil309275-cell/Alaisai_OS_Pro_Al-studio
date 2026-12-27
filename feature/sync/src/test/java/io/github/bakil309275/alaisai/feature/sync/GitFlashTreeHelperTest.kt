package io.github.bakil309275.alaisai.feature.sync

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitFlashTreeHelperTest {

    private val dummyTransport = object : GitHubHttpTransport {
        override suspend fun execute(request: GitHubHttpRequest): GitHubHttpResponse =
            GitHubHttpResponse(statusCode = 404, body = "{}")
    }

    private val engine = GitFlashEngine(dummyTransport)

    private val sampleBlobs = listOf(
        GitTreeBlobEntry("README.md", "sha1", 120L),
        GitTreeBlobEntry("addons/demo/manifest.json", "sha2", 340L),
        GitTreeBlobEntry("addons/demo/main.js", "sha3", 820L),
        GitTreeBlobEntry("addons/other/manifest.json", "sha4", 210L),
        GitTreeBlobEntry("docs/notes.txt", "sha5", 50L),
        GitTreeBlobEntry("assets/logo.png", "sha6", 9_000L),
    )

    @Test
    fun listChildrenAtRootReturnsSortedFoldersThenFiles() {
        val items = GitFlashTreeHelper.listChildrenAt(sampleBlobs, "")
        assertEquals(4, items.size)
        assertEquals(listOf("addons", "assets", "docs", "README.md"), items.map { it.name })
        assertTrue(items[0].isDirectory)
        assertEquals(3, items[0].childCount)
        assertFalse(items[3].isDirectory)
        assertEquals("sha1", items[3].sha)
    }

    @Test
    fun listChildrenAtSubdirectoryNormalizesSlashesAndParent() {
        val items = GitFlashTreeHelper.listChildrenAt(sampleBlobs, "/addons/demo/")
        assertEquals(listOf("main.js", "manifest.json"), items.map { it.name })
        assertEquals("addons", GitFlashTreeHelper.parentDirectory("addons/demo"))
        assertEquals("", GitFlashTreeHelper.parentDirectory("addons"))
        assertEquals("", GitFlashTreeHelper.parentDirectory(""))
    }

    @Test
    fun breadcrumbsBuildsChainFromRoot() {
        val crumbs = GitFlashTreeHelper.breadcrumbs("addons/demo/sub")
        assertEquals(
            listOf(
                "الجذر" to "",
                "addons" to "addons",
                "demo" to "addons/demo",
                "sub" to "addons/demo/sub",
            ),
            crumbs,
        )
    }

    @Test
    fun editableTextPathAllowsSourceAndBlocksBinary() {
        assertTrue(GitFlashTreeHelper.isEditableTextPath("addons/demo/manifest.json"))
        assertTrue(GitFlashTreeHelper.isEditableTextPath("app/Main.kt"))
        assertTrue(GitFlashTreeHelper.isEditableTextPath("README"))
        assertFalse(GitFlashTreeHelper.isEditableTextPath("assets/logo.png"))
        assertFalse(GitFlashTreeHelper.isEditableTextPath("fonts/tajawal.woff2"))
        assertFalse(GitFlashTreeHelper.isEditableTextPath("archive.zip"))
    }

    @Test
    fun buildUpsertDeleteAndRenameValidatePathsAndEncodeBase64() {
        val upsert = GitFlashTreeHelper.buildSingleTextUpsertCommit(engine, "docs/hello.txt", "مرحباً")
        assertEquals("docs/hello.txt", upsert.path)
        assertNotNull(upsert.base64Content)
        assertEquals("مرحباً", String(AlaisaiCryptoEngine.decodeBase64(upsert.base64Content!!), Charsets.UTF_8))

        val del = GitFlashTreeHelper.buildDeleteCommit(engine, "docs/hello.txt")
        assertEquals("docs/hello.txt", del.path)
        assertNull(del.sha)
        assertNull(del.base64Content)

        val rename = GitFlashTreeHelper.buildRenameCommit(engine, "docs/old.txt", "docs/new.txt", "abc123")
        assertEquals(2, rename.size)
        assertEquals("docs/new.txt", rename[0].path)
        assertEquals("abc123", rename[0].sha)
        assertEquals("docs/old.txt", rename[1].path)
        assertNull(rename[1].sha)
    }

    @Test(expected = IllegalArgumentException::class)
    fun buildUpsertRejectsPathTraversal() {
        GitFlashTreeHelper.buildSingleTextUpsertCommit(engine, "../secret.txt", "x")
    }

    @Test(expected = IllegalArgumentException::class)
    fun buildRenameRejectsSamePath() {
        GitFlashTreeHelper.buildRenameCommit(engine, "a.txt", "a.txt", "sha")
    }

    @Test
    fun searchBlobsAndFormatSizeAndStateLabels() {
        val matches = GitFlashTreeHelper.searchBlobs(sampleBlobs, "manifest")
        assertEquals(2, matches.size)
        assertEquals("120 B", GitFlashTreeHelper.formatSize(120L))
        assertEquals("2 KB", GitFlashTreeHelper.formatSize(2048L))
        assertTrue(GitFlashTreeHelper.syncStateLabelAr(RepoAddonSyncState.CONFLICT).contains("تعارض"))
        assertTrue(GitFlashTreeHelper.syncStateLabelAr(RepoAddonSyncState.NEW).contains("جديدة"))
    }
}
