package io.github.bakil309275.alaisai.feature.addons

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.Locale

/**
 * Pure-JVM policy controlling whether the per-addon Profile & Lock avatar button
 * next to "مجتمع الإضافة" is visible and active for a given add-on.
 *
 * Defaults:
 * - Official business/sector add-ons, Lawyer, and Vault: ON (true)
 * - Quick Browser (`المتصفح السريع`) and imported/custom add-ons: OFF (false)
 *
 * The app owner can manually override visibility (`مرئي` / `مخفي`) for ANY add-on.
 */
object AddonProfileButtonPolicy {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun isVisible(
        addonKey: String,
        isBrowser: Boolean,
        isCustomOrImported: Boolean,
        ownerOverrides: Map<String, Boolean>,
    ): Boolean {
        val normalized = normalizeKey(addonKey)
        ownerOverrides[normalized]?.let { return it }
        ownerOverrides[addonKey]?.let { return it }
        return !isBrowser && !isCustomOrImported
    }

    fun withOverride(
        current: Map<String, Boolean>,
        addonKey: String,
        enabled: Boolean,
    ): Map<String, Boolean> {
        val next = LinkedHashMap(current)
        next[normalizeKey(addonKey)] = enabled
        return next
    }

    fun normalizeKey(raw: String): String = raw.trim().lowercase(Locale.US)

    fun loadOverrides(rootDir: File): Map<String, Boolean> {
        val file = File(rootDir, OVERRIDES_FILE)
        if (!file.exists()) return emptyMap()
        return runCatching {
            val map = json.decodeFromString<Map<String, Boolean>>(file.readText(Charsets.UTF_8))
            map.entries.associate { (k, v) -> normalizeKey(k) to v }
        }.getOrDefault(emptyMap())
    }

    fun saveOverrides(rootDir: File, overrides: Map<String, Boolean>): Boolean = runCatching {
        if (!rootDir.exists()) rootDir.mkdirs()
        val target = File(rootDir, OVERRIDES_FILE)
        val tmp = File(rootDir, "$OVERRIDES_FILE.tmp")
        val normalized = overrides.entries.associate { (k, v) -> normalizeKey(k) to v }
        tmp.writeText(json.encodeToString(normalized), Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(json.encodeToString(normalized), Charsets.UTF_8)
            tmp.delete()
        }
        true
    }.getOrDefault(false)

    private const val OVERRIDES_FILE = "addon_profile_btn_policy.json"
}

/**
 * Pure-JVM helpers for custom desktop apps created from `لوحة التحكم المركزية`
 * (`تطبيق جديد` / `تعديل التطبيق` matching `reference/src/admin.js`).
 */
object CustomDesktopAppHelper {
    const val TYPE_HTML = "html"
    const val TYPE_URL = "url"
    const val TYPE_NOTES = "notes"
    const val TYPE_ADDON = "addon"

    const val MAX_CONTENT_CHARS = 2_000_000
    const val MAX_NAME_LEN = 60
    const val MAX_ICON_LEN = 8

    fun typeLabel(kind: String): String = when (kind.lowercase(Locale.US)) {
        TYPE_HTML -> "كود HTML/JS"
        TYPE_URL -> "موقع"
        TYPE_NOTES, "native_notes" -> "ملاحظات"
        TYPE_ADDON -> "إضافة"
        else -> kind
    }

    fun normalizeUrl(raw: String): String? {
        var s = raw.trim()
        if (s.isEmpty()) return null
        if (!Regex("^[a-z][a-z0-9+.-]*:", RegexOption.IGNORE_CASE).containsMatchIn(s)) {
            s = "https://$s"
        }
        val uri = runCatching { URI(s) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
        if (scheme != "http" && scheme != "https") return null
        if (uri.host.isNullOrBlank()) return null
        return uri.toString()
    }

    fun validate(
        name: String,
        type: String,
        content: String,
        isExistingAddon: Boolean = false,
    ): String? {
        if (name.trim().isEmpty()) return "أدخل اسم التطبيق"
        if (name.trim().length > MAX_NAME_LEN) return "اسم التطبيق طويل جداً (الحد $MAX_NAME_LEN)"
        if (isExistingAddon) return null
        if (content.length > MAX_CONTENT_CHARS) return "المحتوى كبير جداً (الحد 2MB)"
        return when (type.lowercase(Locale.US)) {
            TYPE_URL -> if (normalizeUrl(content) == null) "أدخل رابط http/https صالحاً" else null
            TYPE_HTML -> if (content.trim().isEmpty()) "أدخل كود التطبيق" else null
            TYPE_NOTES -> null
            else -> "نوع التطبيق غير مدعوم"
        }
    }

    /**
     * Wraps a user-created HTML/JS app into a valid `alaisai-addon` v1 JSON package
     * so it executes inside the isolated `CompatAddonSandboxView` and can be published
     * to the repository `addons/` folder & Store.
     */
    fun buildHtmlAddonPackageJson(
        id: String,
        name: String,
        icon: String,
        htmlContent: String,
        version: String = "1.0.0",
        description: String = "",
        author: String = "العيسائي برو",
    ): String {
        val safeId = sanitizePublishId(id.ifBlank { name })
        val cleanName = name.trim().take(60).ifEmpty { safeId }
        val cleanIcon = icon.trim().take(8).ifEmpty { "📦" }
        val cleanVersion = if (AddonPackageValidator.VER_RE.matches(version.trim())) version.trim() else "1.0.0"
        val cleanHtml = if (Regex("<!doctype|<html", RegexOption.IGNORE_CASE).containsMatchIn(htmlContent)) {
            htmlContent
        } else {
            buildString {
                append("<!doctype html>\n<html lang=\"ar\" dir=\"rtl\">\n<head>\n")
                append("<meta charset=\"utf-8\">\n")
                append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">\n")
                append("<title>").append(AddonProfileLockStore.safeHtmlEscape(cleanName)).append("</title>\n")
                append("<style>body{font-family:system-ui,-apple-system,sans-serif;margin:0;padding:12px;background:#16161d;color:#f1f2f6}</style>\n")
                append("</head>\n<body>\n")
                append(htmlContent)
                append("\n</body>\n</html>")
            }
        }
        val manifestJson = buildJsonObject {
            put("id", safeId)
            put("name", cleanName)
            put("icon", cleanIcon)
            put("version", cleanVersion)
            put("description", description.trim().take(200).ifEmpty { "تطبيق HTML/JS مخصّص" })
            put("author", author.trim().take(60))
            put("scripts", buildJsonArray {})
            put("styles", buildJsonArray {})
        }.toString()

        return buildJsonObject {
            put("format", "alaisai-addon")
            put("version", 1)
            put("id", safeId)
            put("manifest", Json.parseToJsonElement(manifestJson))
            put(
                "files",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("name", "manifest.json")
                            put("content", manifestJson)
                        },
                    )
                    add(
                        buildJsonObject {
                            put("name", "index.html")
                            put("content", cleanHtml)
                        },
                    )
                },
            )
        }.toString()
    }

    fun sanitizePublishId(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("[\\u0000-\\u001f\\u007f\\\\/:*?\"<>|#]"), "_")
            .trim('.', ' ', '_')
            .take(56)
        return if (cleaned.isNotEmpty() && AddonPackageValidator.isValidAddonName(cleaned)) {
            cleaned
        } else {
            "app_" + sha256Hex(raw.toByteArray(Charsets.UTF_8)).take(10)
        }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        return AlaisaiCryptoEngine.toHex(md.digest(bytes))
    }
}

/**
 * Pure-JVM builder for publishing add-ons to the GitHub repository so that:
 * 1) Readable source files live in `addons/<addonId>/<file>` (exact parity with `src/repo-addons.js`).
 * 2) Built package JSON lives in `catalog/addons/p-<sha12>.alaisai-addon.json`.
 * 3) `catalog/index.json` is updated with the exact SHA-256 so all clients see the add-on
 *    and its updates directly inside the Store (`src/catalog.js` contract).
 */
@Serializable
data class RepoCatalogEntry(
    val id: String,
    val name: String,
    val icon: String,
    val version: String,
    val description: String,
    val author: String,
    val file: String,
    val size: Int,
    val sha256: String,
)

data class RepoPublishFile(
    val repoPath: String,
    val contentBytes: ByteArray,
)

object RepoCatalogPublishHelper {
    const val CATALOG_INDEX_PATH = "catalog/index.json"
    private val prettyJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    fun packageFileNameForId(addonId: String): String {
        val digest = sha256Hex(addonId.toByteArray(Charsets.UTF_8)).take(12)
        return "addons/p-$digest.alaisai-addon.json"
    }

    fun packageJsonFromValidated(pkg: ValidatedAddonPackage): String {
        val manifestObj = buildJsonObject {
            put("id", pkg.id)
            put("name", pkg.manifest.name)
            put("icon", pkg.manifest.icon)
            put("version", pkg.manifest.version)
            put("description", pkg.manifest.description)
            put("author", pkg.manifest.author)
            put("scripts", buildJsonArray { pkg.manifest.scripts.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
            put("styles", buildJsonArray { pkg.manifest.styles.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
        }
        return buildJsonObject {
            put("format", "alaisai-addon")
            put("version", 1)
            put("id", pkg.id)
            put("manifest", manifestObj)
            put(
                "files",
                buildJsonArray {
                    pkg.files.forEach { f ->
                        add(
                            buildJsonObject {
                                put("name", f.name)
                                put("content", f.content)
                                if (f.isBinary) put("bin", true)
                            },
                        )
                    }
                },
            )
        }.toString()
    }

    fun buildPublishPlan(
        pkg: ValidatedAddonPackage,
        existingCatalogIndexJson: String?,
        authorFallback: String = "المالك",
    ): Pair<RepoCatalogEntry, List<RepoPublishFile>> {
        require('#' !in pkg.id) { "لا يُسمح بالرمز # في اسم مجلد الإضافة عند النشر." }
        val pkgJson = packageJsonFromValidated(pkg)
        val pkgBytes = pkgJson.toByteArray(Charsets.UTF_8)
        val pkgSha = sha256Hex(pkgBytes)
        val relCatalogFile = packageFileNameForId(pkg.id)

        val entry = RepoCatalogEntry(
            id = pkg.id,
            name = pkg.manifest.name.ifBlank { pkg.id },
            icon = pkg.manifest.icon.ifBlank { "🧩" },
            version = pkg.manifest.version,
            description = pkg.manifest.description,
            author = pkg.manifest.author.ifBlank { authorFallback },
            file = relCatalogFile,
            size = pkgBytes.size,
            sha256 = pkgSha,
        )

        val files = ArrayList<RepoPublishFile>(pkg.files.size + 2)
        // 1) Readable add-on source folder: addons/<id>/<file>
        for (f in pkg.files) {
            val bytes = if (f.isBinary) {
                AlaisaiCryptoEngine.decodeBase64(f.content)
            } else {
                f.content.toByteArray(Charsets.UTF_8)
            }
            files.add(RepoPublishFile("addons/${pkg.id}/${f.name}", bytes))
        }
        // 2) Built Store bundle: catalog/addons/p-<hash12>.alaisai-addon.json
        files.add(RepoPublishFile("catalog/$relCatalogFile", pkgBytes))
        // 3) Updated catalog/index.json
        val updatedCatalog = upsertCatalogIndex(existingCatalogIndexJson, entry)
        files.add(RepoPublishFile(CATALOG_INDEX_PATH, updatedCatalog.toByteArray(Charsets.UTF_8)))
        return entry to files
    }

    fun upsertCatalogIndex(existingJson: String?, entry: RepoCatalogEntry): String {
        val currentList = mutableListOf<JsonObject>()
        if (!existingJson.isNullOrBlank()) {
            val root = runCatching { Json.parseToJsonElement(existingJson).jsonObject }.getOrNull()
            val arr: JsonArray? = root?.get("addons")?.jsonArray
            arr?.forEach { elem ->
                val obj = runCatching { elem.jsonObject }.getOrNull() ?: return@forEach
                val id = obj["id"]?.jsonPrimitive?.content.orEmpty()
                if (id.isNotEmpty() && id != entry.id) {
                    currentList.add(obj)
                }
            }
        }
        currentList.add(
            buildJsonObject {
                put("id", entry.id)
                put("name", entry.name)
                put("icon", entry.icon)
                put("version", entry.version)
                put("description", entry.description)
                put("author", entry.author)
                put("file", entry.file)
                put("size", entry.size)
                put("sha256", entry.sha256)
            },
        )
        val sorted = currentList.sortedBy { it["id"]?.jsonPrimitive?.content.orEmpty() }
        val result = buildJsonObject {
            put("format", "alaisai-catalog")
            put("version", 1)
            put("addons", JsonArray(sorted))
        }
        return prettyJson.encodeToString(JsonObject.serializer(), result) + "\n"
    }

    fun compareSemver(a: String, b: String): Int {
        val xa = a.trim().split('.').map { it.toIntOrNull() ?: 0 }
        val xb = b.trim().split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until 3) {
            val da = xa.getOrElse(i) { 0 }
            val db = xb.getOrElse(i) { 0 }
            if (da != db) return if (da > db) 1 else -1
        }
        return 0
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        return AlaisaiCryptoEngine.toHex(md.digest(bytes))
    }
}

/**
 * Pure-JVM data models and CRUD/export helpers for `المتصفح السريع - بوابة المحترفين`
 * matching `reference/Alaisai_OS_Pro_v2.33.2/addons/المتصفح السريع بوابة المحترفين/main.js`.
 */
@Serializable
data class QuickBrowserSite(
    val nameEn: String,
    val nameAr: String,
    val url: String,
    val color: String = "#4cc9f0",
    val iconKey: String = "",
    val iconDataUrl: String = "",
)

@Serializable
data class QuickBrowserCategory(
    val id: String,
    val category: String,
    val sites: List<QuickBrowserSite> = emptyList(),
)

object QuickBrowserHelper {
    const val STORAGE_KEY = "quickBrowserData_v7"

    val DEFAULT_CATEGORIES: List<QuickBrowserCategory> = listOf(
        QuickBrowserCategory(
            id = "ai",
            category = "الذكاء الاصطناعي",
            sites = listOf(
                QuickBrowserSite("ChatGPT", "شات جي بي تي", "https://chatgpt.com/", "#10a37f", "chatgpt"),
                QuickBrowserSite("Gemini", "جيميني", "https://gemini.google.com/", "#1a73e8", "gemini"),
                QuickBrowserSite("DeepSeek", "ديب سيك", "https://www.deepseek.com/", "#2D5BFF", "deepseek"),
                QuickBrowserSite("Claude", "كلود", "https://claude.ai/", "#d97757", "claude"),
            ),
        ),
        QuickBrowserCategory(
            id = "search",
            category = "البحث والتخزين",
            sites = listOf(
                QuickBrowserSite("Google", "جوجل", "https://www.google.com/", "#4285F4", "google"),
                QuickBrowserSite("Drive", "درايف", "https://drive.google.com/", "#34A853", "drive"),
                QuickBrowserSite("Earth", "إيرث", "https://earth.google.com/", "#4285F4", "earth"),
            ),
        ),
        QuickBrowserCategory(
            id = "webdev",
            category = "تطوير الويب",
            sites = listOf(
                QuickBrowserSite("VS Code", "في إس كود", "https://code.visualstudio.com/", "#007ACC", "vscode"),
                QuickBrowserSite("Stack", "ستاك", "https://stackoverflow.com/", "#F58025", "stack"),
                QuickBrowserSite("MDN", "إم دي إن", "https://developer.mozilla.org/", "#ffffff", "mdn"),
                QuickBrowserSite("W3S", "دبليو 3", "https://www.w3schools.com/", "#04AA6D", "w3s"),
                QuickBrowserSite("GitHub", "جيت هاب", "https://github.com/", "#181717", "github"),
            ),
        ),
        QuickBrowserCategory(
            id = "design",
            category = "التصميم",
            sites = listOf(
                QuickBrowserSite("Figma", "فيجما", "https://www.figma.com/", "#F24E1E", "figma"),
            ),
        ),
        QuickBrowserCategory(
            id = "gamedev",
            category = "تطوير الألعاب",
            sites = listOf(
                QuickBrowserSite("Unity", "يونيتي", "https://unity.com/", "#ffffff", "unity"),
                QuickBrowserSite("Unreal", "أنريل", "https://www.unrealengine.com/", "#ffffff", "unreal"),
                QuickBrowserSite("Godot", "جودو", "https://godotengine.org/", "#478CBF", "godot"),
                QuickBrowserSite("Blender", "بلندر", "https://www.blender.org/", "#F5792A", "blender"),
            ),
        ),
        QuickBrowserCategory(
            id = "hosting",
            category = "الاستضافة",
            sites = listOf(
                QuickBrowserSite("Netlify", "نتليفاي", "https://www.netlify.com/", "#00C7B7", "netlify"),
                QuickBrowserSite("Vercel", "فيرسل", "https://vercel.com/", "#ffffff", "vercel"),
            ),
        ),
        QuickBrowserCategory(
            id = "social",
            category = "التواصل",
            sites = listOf(
                QuickBrowserSite("YouTube", "يوتيوب", "https://www.youtube.com/", "#FF0000", "youtube"),
                QuickBrowserSite("Facebook", "فيسبوك", "https://www.facebook.com/", "#1877F2", "facebook"),
                QuickBrowserSite("WhatsApp", "واتساب", "https://web.whatsapp.com/", "#25D366", "whatsapp"),
                QuickBrowserSite("Instagram", "إنستغرام", "https://www.instagram.com/", "#E4405F", "instagram"),
                QuickBrowserSite("TikTok", "تيك توك", "https://www.tiktok.com/", "#ffffff", "tiktok"),
                QuickBrowserSite("X (Twitter)", "إكس", "https://x.com/", "#000000", "x"),
            ),
        ),
        QuickBrowserCategory(
            id = "news",
            category = "الأخبار",
            sites = listOf(
                QuickBrowserSite("BBC", "بي بي سي", "https://www.bbc.com/", "#BB1919", "bbc"),
                QuickBrowserSite("Al Jazeera", "الجزيرة", "https://www.aljazeera.net/", "#FAB915", "aljazeera"),
            ),
        ),
        QuickBrowserCategory(
            id = "local",
            category = "مشاريعي المحلية",
            sites = listOf(
                QuickBrowserSite("Dashboard", "لوحة التحكم", "http://127.0.0.1:8080", "#4cc9f0", "dashboard"),
                QuickBrowserSite("Server", "الخادم", "http://localhost:3000", "#f72585", "server"),
                QuickBrowserSite("Vite", "تطبيق Vite", "http://localhost:5173", "#7209b7", "vite"),
            ),
        ),
    )

    private val LIGHT_COLORS = setOf("#ffffff", "#fffc00", "#fab915", "#4cc9f0")

    fun isLightTileColor(hex: String): Boolean = hex.trim().lowercase(Locale.US) in LIGHT_COLORS

    fun isAllowedUrl(url: String): Boolean {
        val u = url.trim().lowercase(Locale.US)
        return u.startsWith("https://") ||
            u.startsWith("http://localhost") ||
            u.startsWith("http://127.0.0.1")
    }

    fun inferEnglishNameFromUrl(rawUrl: String): String {
        val host = runCatching { URI(rawUrl.trim()).host.orEmpty() }.getOrDefault("")
            .removePrefix("www.")
            .substringBefore('.')
        return if (host.isNotEmpty()) {
            host.replaceFirstChar { it.uppercase(Locale.US) }
        } else {
            "موقع جديد"
        }
    }

    fun moveCategory(
        categories: List<QuickBrowserCategory>,
        index: Int,
        direction: Int,
    ): List<QuickBrowserCategory> {
        val target = index + direction
        if (index !in categories.indices || target !in categories.indices) return categories
        return categories.toMutableList().apply {
            val tmp = this[index]
            this[index] = this[target]
            this[target] = tmp
        }
    }

    fun moveSite(
        categories: List<QuickBrowserCategory>,
        categoryId: String,
        index: Int,
        direction: Int,
    ): List<QuickBrowserCategory> = categories.map { cat ->
        if (cat.id != categoryId) return@map cat
        val target = index + direction
        if (index !in cat.sites.indices || target !in cat.sites.indices) return@map cat
        val nextSites = cat.sites.toMutableList().apply {
            val tmp = this[index]
            this[index] = this[target]
            this[target] = tmp
        }
        cat.copy(sites = nextSites)
    }

    fun addCategory(categories: List<QuickBrowserCategory>, name: String, id: String): List<QuickBrowserCategory> {
        val clean = name.trim()
        if (clean.isEmpty()) return categories
        return categories + QuickBrowserCategory(id = id, category = clean, sites = emptyList())
    }

    fun renameCategory(categories: List<QuickBrowserCategory>, index: Int, newName: String): List<QuickBrowserCategory> {
        val clean = newName.trim()
        if (clean.isEmpty() || index !in categories.indices) return categories
        return categories.mapIndexed { i, c -> if (i == index) c.copy(category = clean) else c }
    }

    fun deleteCategory(categories: List<QuickBrowserCategory>, index: Int): List<QuickBrowserCategory> {
        if (index !in categories.indices) return categories
        return categories.filterIndexed { i, _ -> i != index }
    }

    fun upsertSite(
        categories: List<QuickBrowserCategory>,
        categoryId: String,
        editingIndex: Int?,
        site: QuickBrowserSite,
    ): List<QuickBrowserCategory> = categories.map { cat ->
        if (cat.id != categoryId) return@map cat
        val next = cat.sites.toMutableList()
        if (editingIndex != null && editingIndex in next.indices) {
            next[editingIndex] = site
        } else {
            next.add(site)
        }
        cat.copy(sites = next)
    }

    fun deleteSite(
        categories: List<QuickBrowserCategory>,
        categoryId: String,
        siteIndex: Int,
    ): List<QuickBrowserCategory> = categories.map { cat ->
        if (cat.id != categoryId || siteIndex !in cat.sites.indices) return@map cat
        cat.copy(sites = cat.sites.filterIndexed { i, _ -> i != siteIndex })
    }

    fun filterCategories(categories: List<QuickBrowserCategory>, query: String): List<QuickBrowserCategory> {
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) return categories
        return categories.mapNotNull { cat ->
            val matchCat = cat.category.lowercase(Locale.US).contains(q)
            val filteredSites = if (matchCat) cat.sites else cat.sites.filter { s ->
                s.nameEn.lowercase(Locale.US).contains(q) || s.nameAr.lowercase(Locale.US).contains(q)
            }
            if (filteredSites.isEmpty()) null else cat.copy(sites = filteredSites)
        }
    }

    fun buildExportHtml(categories: List<QuickBrowserCategory>): String {
        val esc = AddonProfileLockStore::safeHtmlEscape
        val sections = categories.joinToString("\n") { cat ->
            val cards = cat.sites.joinToString("\n") { s ->
                val fg = if (isLightTileColor(s.color)) "#000" else "#fff"
                val iconHtml = if (s.iconDataUrl.startsWith("data:image/")) {
                    """<img src="${esc(s.iconDataUrl)}" alt="" style="width:24px;height:24px;border-radius:4px">"""
                } else {
                    """<span style="font-weight:700;font-size:15px">${esc(s.nameEn.take(1).uppercase(Locale.US))}</span>"""
                }
                """<a href="${esc(s.url)}" target="_blank" rel="noopener" style="display:flex;flex-direction:column;align-items:center;gap:4px;padding:10px 4px;border-radius:10px;background:${esc(s.color)};color:$fg;text-decoration:none;border:1px solid rgba(255,255,255,.12)">$iconHtml<strong style="font-size:12px">${esc(s.nameEn)}</strong><small style="font-size:10px;opacity:.9">${esc(s.nameAr)}</small></a>"""
            }
            """<h3 style="color:#4cc9f0;margin:14px 0 8px;border-bottom:1px solid rgba(255,255,255,.1);padding-bottom:4px">${esc(cat.category)}</h3><div style="display:grid;grid-template-columns:repeat(3,1fr);gap:8px">$cards</div>"""
        }
        val totalSites = categories.sumOf { it.sites.size }
        return """<!doctype html><html lang="ar" dir="rtl"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>المتصفح السريع</title></head><body style="margin:0;padding:12px;background:#0f0f1a;color:#fff;font-family:system-ui,sans-serif"><div style="max-width:650px;margin:auto;background:linear-gradient(145deg,#1a1a2e,#16213e);border-radius:25px;padding:20px"><h1 style="margin:0 0 4px">المتصفح السريع</h1><p style="margin:0 0 16px;color:#94a3b8;font-size:12px">بوابة أدوات المطورين والمصممين</p>$sections<div style="display:flex;justify-content:space-between;background:rgba(0,0,0,.3);border-radius:8px;padding:10px;margin-top:20px;font-size:12px;color:#94a3b8"><span>⚡ سرعة فائقة</span><span>● $totalSites موقعاً</span><span>📁 ${categories.size} أقسام</span></div></div></body></html>"""
    }
}
