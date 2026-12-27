package io.github.bakil309275.alaisai.feature.addons

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class AddonPackageValidatorTest {

    private val validManifest = """{"name":"مكتب المحامي","icon":"⚖️","version":"1.1.2","description":"وصف تجريبي","author":"العيسائي برو","scripts":["js/main.js"],"styles":["style.css"]}"""

    private fun validBasePackage(
        id: String = "مكتب المحامي",
        extraFiles: List<AddonPackageFileDto> = emptyList(),
    ): AddonPackageDto = AddonPackageDto(
        format = "alaisai-addon",
        version = 1,
        id = id,
        files = listOf(
            AddonPackageFileDto(name = "manifest.json", content = validManifest),
            AddonPackageFileDto(name = "index.html", content = "<main id='app'></main>"),
            AddonPackageFileDto(name = "js/main.js", content = "console.log('ok');"),
            AddonPackageFileDto(name = "style.css", content = "body{margin:0}"),
        ) + extraFiles,
    )

    @Test
    fun validPackage_passesAndNormalizesManifest() {
        val result = AddonPackageValidator.validate(validBasePackage())
        assertTrue(result is AddonValidationResult.Valid)
        val pkg = (result as AddonValidationResult.Valid).pkg
        assertEquals("مكتب المحامي", pkg.id)
        assertEquals("1.1.2", pkg.manifest.version)
        assertEquals(listOf("js/main.js"), pkg.manifest.scripts)
        assertEquals(64, pkg.sha256.length)
        assertEquals(4, pkg.files.size)
    }

    @Test
    fun pathTraversal_variantsAreRejected() {
        val badPaths = listOf(
            "../evil.js",
            "js/../../secret.txt",
            "/etc/passwd",
            "js\\main.js",
            "./index.html",
            "js/./main.js",
            "js/%2e%2e/evil.js",
            "js/%2f/evil.js",
            "js/%5c/evil.js",
            "a/b/c/d/e/f/g/h/i.js", // depth 9 > 8
            "trailing/",
            "bad:name.js",
        )
        for (bad in badPaths) {
            assertFalse("Expected path rejected: $bad", AddonPackageValidator.isValidFilePath(bad))
            val res = AddonPackageValidator.validate(
                validBasePackage(extraFiles = listOf(AddonPackageFileDto(name = bad, content = "x"))),
            )
            assertTrue("Expected InvalidFilePath for $bad", res is AddonValidationResult.Invalid)
            val err = (res as AddonValidationResult.Invalid).error
            assertEquals("invalid_file_path", err.code)
        }
    }

    @Test
    fun invalidAddonIds_areRejected() {
        val badIds = listOf("", " ", "../evil", "a/b", "a\\b", "__proto__", "constructor", ".hidden", "dot.", "x".repeat(61))
        for (id in badIds) {
            val res = AddonPackageValidator.validate(validBasePackage(id = id))
            assertTrue("Expected InvalidAddonId for $id", res is AddonValidationResult.Invalid)
            assertEquals("invalid_addon_id", (res as AddonValidationResult.Invalid).error.code)
        }
    }

    @Test
    fun fileCount_over300_orEmpty_isRejected() {
        val emptyRes = AddonPackageValidator.validate(
            AddonPackageDto(format = "alaisai-addon", version = 1, id = "ok-addon", files = emptyList()),
        )
        assertTrue(emptyRes is AddonValidationResult.Invalid)
        assertEquals("invalid_file_count", (emptyRes as AddonValidationResult.Invalid).error.code)

        val tooMany = List(297) { i -> AddonPackageFileDto(name = "f$i.txt", content = "a") }
        val overRes = AddonPackageValidator.validate(validBasePackage(extraFiles = tooMany))
        assertTrue(overRes is AddonValidationResult.Invalid)
        assertEquals("invalid_file_count", (overRes as AddonValidationResult.Invalid).error.code)
    }

    @Test
    fun textFile_over500k_isRejected() {
        val hugeText = "a".repeat(AddonPackageValidator.MAX_FILE_CHARS + 1)
        val res = AddonPackageValidator.validate(
            validBasePackage(extraFiles = listOf(AddonPackageFileDto(name = "big.txt", content = hugeText))),
        )
        assertTrue(res is AddonValidationResult.Invalid)
        assertEquals("file_too_large", (res as AddonValidationResult.Invalid).error.code)
    }

    @Test
    fun binaryFile_overMaxBin_isRejected() {
        val hugeBin = "A".repeat(AddonPackageValidator.MAX_BIN_CHARS + 4)
        val res = AddonPackageValidator.validate(
            validBasePackage(extraFiles = listOf(AddonPackageFileDto(name = "big.bin", content = hugeBin, bin = true))),
        )
        assertTrue(res is AddonValidationResult.Invalid)
        assertEquals("file_too_large", (res as AddonValidationResult.Invalid).error.code)
    }

    @Test
    fun totalPackageSize_over14M_isRejected() {
        // 4 binary files * 3,600,000 valid Base64 chars = 14,400,000 > 14,000,000
        val chunk = "A".repeat(3_600_000)
        val extras = (1..4).map { i ->
            AddonPackageFileDto(name = "assets/b$i.bin", content = chunk, bin = true)
        }
        val res = AddonPackageValidator.validate(validBasePackage(extraFiles = extras))
        assertTrue(res is AddonValidationResult.Invalid)
        assertEquals("package_too_large", (res as AddonValidationResult.Invalid).error.code)
    }

    @Test
    fun corruptedBase64_isRejected() {
        val badValues = listOf(
            "abc",         // length % 4 != 0
            "not*b64!",    // illegal characters
            "A===",        // invalid padding length
            "===A",        // leading padding
            "AA==AAAA",    // padding in middle
        )
        for (bad in badValues) {
            assertFalse("Expected invalid base64: $bad", AddonPackageValidator.isValidBase64(bad))
            val res = AddonPackageValidator.validate(
                validBasePackage(extraFiles = listOf(AddonPackageFileDto(name = "img.png", content = bad, bin = true))),
            )
            assertTrue("Expected InvalidBase64 for $bad", res is AddonValidationResult.Invalid)
            assertEquals("invalid_base64", (res as AddonValidationResult.Invalid).error.code)
        }
        assertTrue(AddonPackageValidator.isValidBase64("SGVsbG8="))
    }

    @Test
    fun duplicatePaths_andInvalidManifest_areRejected() {
        val dupRes = AddonPackageValidator.validate(
            validBasePackage(extraFiles = listOf(AddonPackageFileDto(name = "index.html", content = "dup"))),
        )
        assertTrue(dupRes is AddonValidationResult.Invalid)
        assertEquals("duplicate_file_path", (dupRes as AddonValidationResult.Invalid).error.code)

        val missingManifestRes = AddonPackageValidator.validate(
            AddonPackageDto(
                format = "alaisai-addon",
                version = 1,
                id = "no-manifest",
                files = listOf(AddonPackageFileDto(name = "index.html", content = "<p>hi</p>")),
            ),
        )
        assertTrue(missingManifestRes is AddonValidationResult.Invalid)
        assertEquals("missing_manifest", (missingManifestRes as AddonValidationResult.Invalid).error.code)

        val badManifestRes = AddonPackageValidator.validate(
            AddonPackageDto(
                format = "alaisai-addon",
                version = 1,
                id = "bad-manifest",
                files = listOf(AddonPackageFileDto(name = "manifest.json", content = "[1,2,3]")),
            ),
        )
        assertTrue(badManifestRes is AddonValidationResult.Invalid)
        assertEquals("invalid_manifest", (badManifestRes as AddonValidationResult.Invalid).error.code)
    }

    @Test
    fun validateJson_rejectsWrongFormatAndBadSyntax() {
        assertEquals(
            "invalid_json",
            (AddonPackageValidator.validateJson("{broken") as AddonValidationResult.Invalid).error.code,
        )
        assertEquals(
            "invalid_format",
            (AddonPackageValidator.validateJson("""{"format":"other","version":1}""") as AddonValidationResult.Invalid).error.code,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun resolveSafeChildFile_blocksEscapeOutsideRoot() {
        val root = Files.createTempDirectory("alaisai-addon-test").toFile()
        try {
            AddonPackageValidator.resolveSafeChildFile(root, "../outside.txt")
        } finally {
            root.deleteRecursively()
        }
    }
}
