package io.github.bakil309275.alaisai.feature.addons

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class AddonHostPoliciesAndBrowserTest {

    @Test
    fun `profile button policy defaults on for official sectors and off for browser and imported addons`() {
        assertTrue(AddonProfileButtonPolicy.isVisible("sector_biz", isBrowser = false, isCustomOrImported = false, emptyMap()))
        assertTrue(AddonProfileButtonPolicy.isVisible("lawyer", isBrowser = false, isCustomOrImported = false, emptyMap()))
        assertFalse(AddonProfileButtonPolicy.isVisible("browser", isBrowser = true, isCustomOrImported = false, emptyMap()))
        assertFalse(AddonProfileButtonPolicy.isVisible("custom_island", isBrowser = false, isCustomOrImported = true, emptyMap()))

        val overrides = AddonProfileButtonPolicy.withOverride(emptyMap(), "browser", true)
        val overrides2 = AddonProfileButtonPolicy.withOverride(overrides, "sector_biz", false)
        val overrides3 = AddonProfileButtonPolicy.withOverride(overrides2, "custom_island", true)

        assertTrue(AddonProfileButtonPolicy.isVisible("browser", isBrowser = true, isCustomOrImported = false, overrides3))
        assertFalse(AddonProfileButtonPolicy.isVisible("sector_biz", isBrowser = false, isCustomOrImported = false, overrides3))
        assertTrue(AddonProfileButtonPolicy.isVisible("custom_island", isBrowser = false, isCustomOrImported = true, overrides3))
    }

    @Test
    fun `profile button policy persists overrides atomically to disk`() {
        val dir = createTempDirectory("alaisai-policy-").toFile()
        try {
            val saved = AddonProfileButtonPolicy.saveOverrides(
                dir,
                mapOf("Browser" to true, "SECTOR_BIZ" to false),
            )
            assertTrue(saved)
            val loaded = AddonProfileButtonPolicy.loadOverrides(dir)
            assertEquals(true, loaded["browser"])
            assertEquals(false, loaded["sector_biz"])
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `custom desktop app validation and html package builder produce valid addon`() {
        assertNotNull(CustomDesktopAppHelper.validate("", "html", "<h1>Hi</h1>"))
        assertNotNull(CustomDesktopAppHelper.validate("App", "html", "   "))
        assertNotNull(CustomDesktopAppHelper.validate("App", "url", "javascript:alert(1)"))
        assertNull(CustomDesktopAppHelper.validate("ملاحظاتي", "notes", ""))
        assertNull(CustomDesktopAppHelper.validate("موقعي", "url", "https://example.com"))
        assertEquals("https://example.com", CustomDesktopAppHelper.normalizeUrl("example.com"))

        val pkgJson = CustomDesktopAppHelper.buildHtmlAddonPackageJson(
            id = "my_game",
            name = "لعبة تجريبية",
            icon = "🎮",
            htmlContent = "<main><h1>Hello</h1></main>",
        )
        val res = AddonPackageValidator.validateJson(pkgJson)
        assertTrue(res is AddonValidationResult.Valid)
        val pkg = (res as AddonValidationResult.Valid).pkg
        assertEquals("لعبة تجريبية", pkg.manifest.name)
        assertEquals("🎮", pkg.manifest.icon)
        assertTrue(pkg.files.any { it.name == "index.html" && it.content.contains("Hello") })
    }

    @Test
    fun `repo catalog publish helper builds addons folder files and updates index json`() {
        val pkgJson = CustomDesktopAppHelper.buildHtmlAddonPackageJson(
            id = "island_demo",
            name = "أسرار الجزيرة",
            icon = "🌴",
            htmlContent = "<h1>Island</h1>",
            version = "1.2.0",
        )
        val pkg = (AddonPackageValidator.validateJson(pkgJson) as AddonValidationResult.Valid).pkg
        val existingCatalog = """
            {"format":"alaisai-catalog","version":1,"addons":[{"id":"old_addon","name":"قديم","icon":"🧩","version":"1.0.0","description":"","author":"المالك","file":"addons/p-1234567890ab.alaisai-addon.json","size":10,"sha256":"${"a".repeat(64)}"}]}
        """.trimIndent()
        val (entry, files) = RepoCatalogPublishHelper.buildPublishPlan(pkg, existingCatalog)

        assertEquals("island_demo", entry.id)
        assertEquals("1.2.0", entry.version)
        assertTrue(files.any { it.repoPath == "addons/island_demo/manifest.json" })
        assertTrue(files.any { it.repoPath == "addons/island_demo/index.html" })
        assertTrue(files.any { it.repoPath == "catalog/${entry.file}" })

        val updatedIndex = files.first { it.repoPath == RepoCatalogPublishHelper.CATALOG_INDEX_PATH }
            .contentBytes.toString(Charsets.UTF_8)
        val root = Json.parseToJsonElement(updatedIndex).jsonObject
        val ids = root["addons"]!!.jsonArray.map { it.jsonObject["id"]!!.jsonPrimitive.content }
        assertTrue("old_addon" in ids)
        assertTrue("island_demo" in ids)
        assertEquals(1, RepoCatalogPublishHelper.compareSemver("1.2.0", "1.1.9"))
        assertEquals(0, RepoCatalogPublishHelper.compareSemver("1.0.0", "1.0.0"))
        assertEquals(-1, RepoCatalogPublishHelper.compareSemver("1.0.1", "1.1.0"))
    }

    @Test
    fun `quick browser helper matches reference 9 categories and supports CRUD reorder and export`() {
        val defs = QuickBrowserHelper.DEFAULT_CATEGORIES
        assertEquals(9, defs.size)
        assertEquals(30, defs.sumOf { it.sites.size })
        assertTrue(QuickBrowserHelper.isLightTileColor("#ffffff"))
        assertTrue(QuickBrowserHelper.isLightTileColor("#4cc9f0"))
        assertFalse(QuickBrowserHelper.isLightTileColor("#10a37f"))
        assertTrue(QuickBrowserHelper.isAllowedUrl("http://localhost:3000"))
        assertFalse(QuickBrowserHelper.isAllowedUrl("javascript:alert(1)"))

        val added = QuickBrowserHelper.addCategory(defs, "ألعابي", "cat_games")
        assertEquals(10, added.size)
        val moved = QuickBrowserHelper.moveCategory(added, 9, -1)
        assertEquals("cat_games", moved[8].id)
        val renamed = QuickBrowserHelper.renameCategory(moved, 8, "ألعاب مميزة")
        assertEquals("ألعاب مميزة", renamed[8].category)
        val withSite = QuickBrowserHelper.upsertSite(
            renamed,
            "cat_games",
            null,
            QuickBrowserSite("Itch", "إتش", "https://itch.io", "#fa5c5c"),
        )
        assertEquals(1, withSite[8].sites.size)
        val filtered = QuickBrowserHelper.filterCategories(withSite, "chatgpt")
        assertEquals(1, filtered.size)
        assertEquals("ChatGPT", filtered[0].sites[0].nameEn)
        val html = QuickBrowserHelper.buildExportHtml(withSite)
        assertTrue(html.contains("المتصفح السريع"))
        assertTrue(html.contains("31 موقعاً"))
        val deleted = QuickBrowserHelper.deleteCategory(withSite, 8)
        assertEquals(9, deleted.size)
    }
}
