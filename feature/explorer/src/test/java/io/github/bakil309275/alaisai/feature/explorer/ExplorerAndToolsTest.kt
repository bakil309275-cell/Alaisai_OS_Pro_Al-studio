package io.github.bakil309275.alaisai.feature.explorer

import io.github.bakil309275.alaisai.feature.addons.VaultIndexStore
import io.github.bakil309275.alaisai.feature.addons.VaultRecord
import io.github.bakil309275.alaisai.feature.addons.VaultStorageEngine
import io.github.bakil309275.alaisai.feature.addons.VaultUsage
import io.github.bakil309275.alaisai.feature.sync.cloud.SafFileEntry
import io.github.bakil309275.alaisai.feature.sync.cloud.SafFileSystem
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ExplorerAndToolsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    // -------------------------------------------------------------------------
    // ExplorerPathGuard (path traversal, depth, conflict validation)
    // -------------------------------------------------------------------------

    @Test
    fun pathGuard_blocksTraversalEncodedSeparatorsAndExcessiveDepth() {
        assertTrue(ExplorerPathGuard.isSafeRelativePath("docs/notes.txt"))
        assertTrue(ExplorerPathGuard.isSafeRelativePath("مجلد/ملف-2026.json"))

        assertFalse(ExplorerPathGuard.isSafeRelativePath("../secret.txt"))
        assertFalse(ExplorerPathGuard.isSafeRelativePath("a/../../b.txt"))
        assertFalse(ExplorerPathGuard.isSafeRelativePath("/etc/passwd"))
        assertFalse(ExplorerPathGuard.isSafeRelativePath("dir\\file.txt"))
        assertFalse(ExplorerPathGuard.isSafeRelativePath("C:/windows/system32"))
        assertFalse(ExplorerPathGuard.isSafeRelativePath("bad%2e%2e/x.txt"))
        assertFalse(ExplorerPathGuard.isSafeRelativePath("bad%2ffile.txt"))
        assertFalse(ExplorerPathGuard.isSafeRelativePath("bad:name*.txt"))
        assertFalse(ExplorerPathGuard.isSafeRelativePath("a/b/c/d/e/f/g/h/i.txt")) // depth 9 > 8
        assertFalse(ExplorerPathGuard.isSafeRelativePath(""))

        assertTrue(ExplorerPathGuard.shouldSkip("proj/.git/config"))
        assertTrue(ExplorerPathGuard.shouldSkip("proj/node_modules/x.js"))
        assertTrue(ExplorerPathGuard.shouldSkip("dir/.DS_Store"))
        assertFalse(ExplorerPathGuard.shouldSkip("dir/index.html"))

        val crumbs = ExplorerPathGuard.breadcrumbs("Vault", "src/ui/home")
        assertEquals(listOf("Vault", "src", "ui", "home"), crumbs.map { it.label })
        assertEquals("src/ui", crumbs[2].path)
        assertEquals("src", ExplorerPathGuard.parentOf("src/ui"))

        val existing = listOf("docs", "readme.md", "sub/a.js")
        assertNotNull(ExplorerPathGuard.validateNewPath("docs", existing))
        assertNotNull(ExplorerPathGuard.validateNewPath("readme.md/child.txt", existing))
        assertNotNull(ExplorerPathGuard.validateNewPath("sub", existing))
        assertNotNull(ExplorerPathGuard.validateNewPath("../evil.txt", existing))
        assertNull(ExplorerPathGuard.validateNewPath("sub/b.js", existing))
    }

    // -------------------------------------------------------------------------
    // ExplorerFilterSort (search, sort by name/size/modified/type, dirs first)
    // -------------------------------------------------------------------------

    @Test
    fun filterAndSort_ordersDirectoriesFirstAndFiltersCaseInsensitively() {
        val entries = listOf(
            ExplorerEntry("1", "zeta.txt", "zeta.txt", isDirectory = false, sizeBytes = 50L, mimeType = "text/plain", modifiedAtMs = 300L),
            ExplorerEntry("2", "alpha.json", "alpha.json", isDirectory = false, sizeBytes = 500L, mimeType = "application/json", modifiedAtMs = 100L),
            ExplorerEntry("3", "Docs", "Docs", isDirectory = true, sizeBytes = 0L, mimeType = "inode/directory", modifiedAtMs = 200L),
            ExplorerEntry("4", "ملاحظة.md", "ملاحظة.md", isDirectory = false, sizeBytes = 120L, mimeType = "text/markdown", modifiedAtMs = 400L),
        )

        val byName = ExplorerFilterSort.filterAndSort(entries, sortField = ExplorerSortField.NAME, sortOrder = ExplorerSortOrder.ASC)
        assertEquals(listOf("Docs", "alpha.json", "zeta.txt", "ملاحظة.md"), byName.map { it.name })

        val bySizeDesc = ExplorerFilterSort.filterAndSort(entries, sortField = ExplorerSortField.SIZE, sortOrder = ExplorerSortOrder.DESC)
        assertEquals(listOf("Docs", "alpha.json", "ملاحظة.md", "zeta.txt"), bySizeDesc.map { it.name })

        val byModifiedAsc = ExplorerFilterSort.filterAndSort(entries, sortField = ExplorerSortField.MODIFIED, sortOrder = ExplorerSortOrder.ASC)
        assertEquals(listOf("Docs", "alpha.json", "zeta.txt", "ملاحظة.md"), byModifiedAsc.map { it.name })

        val searchJson = ExplorerFilterSort.filterAndSort(entries, query = "JSON")
        assertEquals(listOf("alpha.json"), searchJson.map { it.name })

        val searchArabic = ExplorerFilterSort.filterAndSort(entries, query = "ملاحظ")
        assertEquals(listOf("ملاحظة.md"), searchArabic.map { it.name })
    }

    // -------------------------------------------------------------------------
    // ExplorerController over VaultStorageEngine + SAF
    // -------------------------------------------------------------------------

    @Test
    fun explorerController_supportsVaultAndSafCrudPreviewIntegrityAndTraversalDefense() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val rootDir = tempFolder.newFolder("vault_root")
        val indexStore = InMemoryVaultIndexStore()
        val vaultEngine = VaultStorageEngine(
            vaultRootDir = rootDir,
            indexStore = indexStore,
            securityBridge = { "device-scope-test-digest" },
            ioDispatcher = dispatcher,
        )
        val safFs = FakeSafFileSystem()
        val controller = ExplorerController(
            vaultEngine = vaultEngine,
            vaultNamespace = "explorer",
            safFileSystem = safFs,
            ioDispatcher = dispatcher,
        )

        // Import Arabic-named text file into Vault
        val textContent = "مرحباً من مستكشف العيسائي"
        val imported = controller.importIntoVault(
            displayName = "تقرير.txt",
            mimeType = "text/plain",
            inputStream = ByteArrayInputStream(textContent.toByteArray(Charsets.UTF_8)),
        )
        assertEquals("تقرير.txt", imported.name)

        // List & sort from Vault
        val vaultList = controller.listEntries(ExplorerRootKind.SYSTEM_VAULT, query = "تقرير")
        assertEquals(1, vaultList.size)

        // Preview text
        val preview = controller.preview(imported)
        assertTrue(preview is ExplorerPreviewContent.Text)
        assertEquals(textContent, (preview as ExplorerPreviewContent.Text).text)

        // Oversized preview protection
        val hugeMeta = imported.copy(sizeBytes = ExplorerPathGuard.MAX_PREVIEW_BYTES + 10L)
        assertTrue(controller.preview(hugeMeta) is ExplorerPreviewContent.TooLarge)

        // Integrity check
        val report = controller.verifyVaultIntegrity()
        assertTrue(report.isHealthy)
        assertEquals(1, report.validCount)

        // Reject traversal on import and delete
        try {
            controller.importIntoVault("../escape.txt", "text/plain", ByteArrayInputStream(byteArrayOf(1)))
            fail("Expected ExplorerException on traversal import")
        } catch (e: ExplorerException) {
            assertEquals("invalid_path", e.code)
        }
        try {
            controller.deleteEntry(imported.copy(path = "../../secret.bin"))
            fail("Expected ExplorerException on traversal delete")
        } catch (e: ExplorerException) {
            assertEquals("invalid_path", e.code)
        }

        // Delete from Vault
        assertTrue(controller.deleteEntry(imported))
        assertTrue(controller.listEntries(ExplorerRootKind.SYSTEM_VAULT).isEmpty())

        // SAF folder round-trip & traversal rejection
        val safEntry = controller.writeToSaf("backup.json", """{"ok":true}""".toByteArray(Charsets.UTF_8), "application/json")
        assertEquals(1, controller.listEntries(ExplorerRootKind.SAF_FOLDER).size)
        val safPreview = controller.preview(safEntry)
        assertEquals("""{"ok":true}""", (safPreview as ExplorerPreviewContent.Text).text)
        assertTrue(controller.deleteEntry(safEntry))
        assertTrue(controller.listEntries(ExplorerRootKind.SAF_FOLDER).isEmpty())

        try {
            controller.writeToSaf("../bad.txt", byteArrayOf(1))
            fail("Expected invalid_path for SAF traversal")
        } catch (e: ExplorerException) {
            assertEquals("invalid_path", e.code)
        }
    }

    // -------------------------------------------------------------------------
    // TreeOperations (5-level max depth, duplicate rejection, CRUD & move)
    // -------------------------------------------------------------------------

    @Test
    fun treeOperations_enforcesFiveLevelsDuplicatesMoveRenameAndDelete() {
        var tree = TreeOperations.addNode(emptyList(), null, "الجذر").getOrThrow()
        assertTrue(TreeOperations.addNode(tree, null, "الجذر").isFailure)

        val l1Id = tree.first().id
        tree = TreeOperations.addNode(tree, l1Id, "المستوى 2").getOrThrow()
        val l2Id = tree.first().children.first().id
        tree = TreeOperations.addNode(tree, l2Id, "المستوى 3").getOrThrow()
        val l3Id = TreeOperations.find(tree, l2Id)!!.node.children.first().id
        tree = TreeOperations.addNode(tree, l3Id, "المستوى 4").getOrThrow()
        val l4Id = TreeOperations.find(tree, l3Id)!!.node.children.first().id
        tree = TreeOperations.addNode(tree, l4Id, "المستوى 5").getOrThrow()
        val l5Id = TreeOperations.find(tree, l4Id)!!.node.children.first().id

        // Depth 6 must be rejected
        assertTrue(TreeOperations.addNode(tree, l5Id, "ممنوع 6").isFailure)
        assertEquals(5, TreeOperations.flatten(tree).size)
        assertTrue(TreeOperations.label(tree, l5Id).contains("الجذر › المستوى 2"))

        // Rename & move siblings
        tree = TreeOperations.addNode(tree, null, "ثانٍ").getOrThrow()
        val secondId = tree[1].id
        tree = TreeOperations.moveNode(tree, secondId, -1)
        assertEquals("ثانٍ", tree.first().name)
        tree = TreeOperations.renameNode(tree, secondId, "ثانٍ معدّل").getOrThrow()
        assertEquals("ثانٍ معدّل", tree.first().name)

        tree = TreeOperations.deleteNode(tree, secondId)
        assertEquals(1, tree.size)
    }

    // -------------------------------------------------------------------------
    // SafeZipExtractor (valid extraction, Zip Slip defense, zip bomb & file cap)
    // -------------------------------------------------------------------------

    @Test
    fun safeZipExtractor_extractsValidEntriesAndBlocksZipSlipAndBombs() {
        val validZip = buildZip(
            "docs/readme.txt" to "hello".toByteArray(Charsets.UTF_8),
            "docs/.DS_Store" to byteArrayOf(1, 2, 3), // ignored
            "src/app.js" to "console.log(1);".toByteArray(Charsets.UTF_8),
        )
        val extracted = SafeZipExtractor.readEntries(ByteArrayInputStream(validZip))
        assertEquals(listOf("docs/readme.txt", "src/app.js"), extracted.map { it.path })

        val zipSlip = buildZip("../../evil.txt" to "pwn".toByteArray(Charsets.UTF_8))
        try {
            SafeZipExtractor.readEntries(ByteArrayInputStream(zipSlip))
            fail("Expected zip_slip rejection")
        } catch (e: ExplorerException) {
            assertEquals("zip_slip", e.code)
        }

        val bombZip = buildZip("big.txt" to ByteArray(2_048) { 'A'.code.toByte() })
        try {
            SafeZipExtractor.readEntries(ByteArrayInputStream(bombZip), maxEntryBytes = 1_024L)
            fail("Expected zip_entry_too_large rejection")
        } catch (e: ExplorerException) {
            assertEquals("zip_entry_too_large", e.code)
        }

        val totalCapZip = buildZip(
            "a.txt" to ByteArray(600),
            "b.txt" to ByteArray(600),
        )
        try {
            SafeZipExtractor.readEntries(ByteArrayInputStream(totalCapZip), maxTotalBytes = 1_000L)
            fail("Expected zip_bomb rejection")
        } catch (e: ExplorerException) {
            assertEquals("zip_bomb", e.code)
        }

        val manyZip = buildZip(
            "f1.txt" to byteArrayOf(1),
            "f2.txt" to byteArrayOf(2),
            "f3.txt" to byteArrayOf(3),
        )
        try {
            SafeZipExtractor.readEntries(ByteArrayInputStream(manyZip), maxFiles = 2)
            fail("Expected zip_too_many_files rejection")
        } catch (e: ExplorerException) {
            assertEquals("zip_too_many_files", e.code)
        }
    }

    @Test
    fun safeZipExtractor_enforcesCompressionRatioAndCleansPartialFilesOnCancel() {
        // Highly compressible 1.2 MB zero buffer triggers compression-ratio zip bomb check.
        val zeros = ByteArray(1_200_000)
        val bombZip = buildZip("bomb.bin" to zeros)
        try {
            SafeZipExtractor.readEntries(ByteArrayInputStream(bombZip))
            fail("Expected compression-ratio zip_bomb rejection")
        } catch (e: ExplorerException) {
            assertEquals("zip_bomb", e.code)
        }

        // Verify mobile in-memory caps are strictly tighter than streaming disk caps.
        assertTrue(SafeZipExtractor.MAX_IN_MEMORY_ENTRY_BYTES < SafeZipExtractor.MAX_ENTRY_BYTES)
        assertTrue(SafeZipExtractor.MAX_IN_MEMORY_TOTAL_BYTES < SafeZipExtractor.MAX_TOTAL_BYTES)

        // Cancellation mid-archive MUST remove previously extracted partial files.
        val destDir = tempFolder.newFolder("zip_cancel_dest")
        val multiZip = buildZip(
            "first.txt" to "hello".toByteArray(),
            "second.txt" to "world".toByteArray(),
        )
        var calls = 0
        try {
            SafeZipExtractor.extractToDirectory(
                inputStream = ByteArrayInputStream(multiZip),
                destDir = destDir,
                isCancelled = {
                    calls++
                    calls >= 4
                },
            )
            fail("Expected zip_cancelled exception")
        } catch (e: ExplorerException) {
            assertEquals("zip_cancelled", e.code)
        }
        val leftovers = destDir.walkTopDown().filter { it.isFile }.toList()
        assertTrue("Expected zero partial files after cancel, found $leftovers", leftovers.isEmpty())
    }

    private fun buildZip(vararg items: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            for ((name, bytes) in items) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private class InMemoryVaultIndexStore : VaultIndexStore {
        private val records = mutableMapOf<String, VaultRecord>()

        override suspend fun list(ns: String): List<VaultRecord> =
            records.values.filter { it.ns == ns }.sortedByDescending { it.updatedAt }

        override suspend fun get(ns: String, key: String): VaultRecord? =
            records[VaultRecord.composeId(ns, key)]

        override suspend fun upsert(record: VaultRecord) {
            records[record.id] = record
        }

        override suspend fun delete(ns: String, key: String) {
            records.remove(VaultRecord.composeId(ns, key))
        }

        override suspend fun clear(ns: String) {
            records.keys.removeAll { it.startsWith("$ns${VaultRecord.ID_SEPARATOR}") }
        }

        override suspend fun usage(ns: String): VaultUsage {
            val list = list(ns)
            return VaultUsage(count = list.size, totalBytes = list.sumOf { it.sizeBytes })
        }
    }

    private class FakeSafFileSystem : SafFileSystem {
        private val files = mutableMapOf<String, Pair<String, ByteArray>>()

        override suspend fun listFiles(): List<SafFileEntry> =
            files.map { (name, pair) -> SafFileEntry(name, pair.second.size.toLong(), pair.first, 100L) }

        override suspend fun writeFile(safeName: String, bytes: ByteArray, contentType: String) {
            files[safeName] = contentType to bytes.copyOf()
        }

        override suspend fun readFile(safeName: String): ByteArray =
            files[safeName]?.second?.copyOf() ?: throw ExplorerException("not_found", "missing")

        override suspend fun deleteFile(safeName: String) {
            files.remove(safeName)
        }
    }
}
