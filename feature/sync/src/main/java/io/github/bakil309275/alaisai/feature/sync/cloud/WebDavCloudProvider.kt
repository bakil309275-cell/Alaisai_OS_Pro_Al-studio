package io.github.bakil309275.alaisai.feature.sync.cloud

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import io.github.bakil309275.alaisai.feature.sync.SyncException
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.net.URI
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Non-secret WebDAV source config. Credentials are passed separately at runtime
 * (stored strictly in `SecureSessionStore` backed by Android Keystore + Google Tink).
 */
data class WebDavConfig(
    val sourceId: String,
    val sourceName: String,
    val serverUrl: String,
    val username: String,
    val folderName: String = CloudSecurityPolicy.DEFAULT_FOLDER,
)

/**
 * WebDAV cloud provider (`MKCOL`, `PROPFIND`, `PUT`, `GET`, `MOVE`, `DELETE`) matching `src/cloud.js`.
 *
 * Transport security:
 * - Enforces [CloudSecurityPolicy.requireAllowedDavUrl] (`davOk`): HTTPS is required by default,
 *   and HTTP is permitted **ONLY** for local LAN/loopback addresses (`localhost`, `127.*`, `10.*`,
 *   `192.168.*`, `172.16-31.*`, `*.local`).
 * - Android's `network_security_config.xml` remains locked at `cleartextTrafficPermitted="false"`
 *   globally, with a strictly scoped loopback-only exception (`localhost`, `127.0.0.1`).
 * - Enforces same-origin (`scheme + host + port`) verification before attaching Basic Auth, and
 *   refuses cross-origin or HTTPS->HTTP downgrade redirects so credentials never leak.
 * - Rejects `<!DOCTYPE` / `<!ENTITY` XML payloads and disables external entities (XXE defense).
 * - Rejects path traversal (`..`, `%2e`, `%2f`, `%5c`, backslashes) in both requests and responses.
 * - Never logs Basic Auth headers or passwords.
 */
class WebDavCloudProvider(
    private val config: WebDavConfig,
    private val password: String,
    private val transport: CloudHttpTransport,
) : BrowsableCloudProvider {

    override val sourceId: String = config.sourceId
    override val sourceName: String = config.sourceName
    override val type: CloudProviderType = CloudProviderType.WEBDAV

    private val validatedRootUrl: String = CloudSecurityPolicy.requireAllowedDavUrl(config.serverUrl)
    private val safeFolder: String = CloudSecurityPolicy.safeFileName(config.folderName)
    private val folderUrl: String = "$validatedRootUrl/${CloudSecurityPolicy.encodeSegment(safeFolder)}/"

    private val authHeaderValue: String by lazy {
        val raw = "${config.username}:$password".toByteArray(Charsets.UTF_8)
        "Basic ${AlaisaiCryptoEngine.encodeBase64(raw)}"
    }

    @Volatile
    private var folderReady = false

    override suspend fun list(): List<CloudStorageItem> {
        ensureFolder()
        val res = execute(
            CloudHttpRequest(
                method = "PROPFIND",
                url = folderUrl,
                headers = mapOf("Depth" to "1"),
                body = PROPFIND_LIST_XML.toByteArray(Charsets.UTF_8),
                contentType = "application/xml; charset=utf-8",
            ),
        )
        throwIfCommonError(res.statusCode, "تعذّر قراءة المجلد")
        return parsePropfindList(
            xmlText = res.bodyText(),
            includeDirectories = false,
            currentDirUrl = folderUrl,
            subPath = "",
        )
    }

    override suspend fun listPath(subPath: String): List<CloudStorageItem> {
        ensureFolder()
        val cleanSub = CloudSecurityPolicy.normalizeSubPath(subPath)
        val targetUrl = urlForDir(cleanSub)
        val res = execute(
            CloudHttpRequest(
                method = "PROPFIND",
                url = targetUrl,
                headers = mapOf("Depth" to "1"),
                body = PROPFIND_LIST_XML.toByteArray(Charsets.UTF_8),
                contentType = "application/xml; charset=utf-8",
            ),
        )
        if (res.statusCode == 404) {
            throw SyncException("not_found", "المجلد غير موجود", 404)
        }
        throwIfCommonError(res.statusCode, "تعذّر قراءة المجلد")
        return parsePropfindList(
            xmlText = res.bodyText(),
            includeDirectories = true,
            currentDirUrl = targetUrl,
            subPath = cleanSub,
        ).sortedWith(compareByDescending<CloudStorageItem> { it.isDirectory }.thenBy { it.name.lowercase(Locale.ROOT) })
    }

    override suspend fun createDirectory(subPath: String, folderName: String): CloudStorageItem {
        ensureFolder()
        val cleanSub = CloudSecurityPolicy.normalizeSubPath(subPath)
        val safeName = CloudSecurityPolicy.safeFileName(folderName)
        if (!CloudSecurityPolicy.isSafeEntryRef(safeName)) {
            throw SyncException("invalid_ref", "اسم المجلد غير صالح")
        }
        val targetUrl = urlForDir(cleanSub) + CloudSecurityPolicy.encodeSegment(safeName) + "/"
        val res = execute(CloudHttpRequest(method = "MKCOL", url = targetUrl))
        if (res.statusCode == 405) {
            throw SyncException("exists", "المجلد موجود بالفعل", 405)
        }
        if (res.statusCode == 507) {
            throw SyncException("quota_exceeded", "امتلأت المساحة", 507)
        }
        throwIfCommonError(res.statusCode, "تعذّر إنشاء المجلد")
        val rel = CloudSecurityPolicy.joinSubPath(cleanSub, safeName)
        return CloudStorageItem(
            sourceId = sourceId,
            sourceName = sourceName,
            ref = rel,
            name = safeName,
            sizeBytes = 0L,
            contentType = "inode/directory",
            modifiedAtMs = System.currentTimeMillis(),
            isDirectory = true,
            relativePath = rel,
        )
    }

    override suspend fun put(
        name: String,
        bytes: ByteArray,
        contentType: String,
    ): CloudPutResult = putAt(subPath = "", name = name, bytes = bytes, contentType = contentType)

    override suspend fun putAt(
        subPath: String,
        name: String,
        bytes: ByteArray,
        contentType: String,
    ): CloudPutResult {
        ensureFolder()
        val cleanSub = CloudSecurityPolicy.normalizeSubPath(subPath)
        val safeName = CloudSecurityPolicy.safeFileName(name)
        if (!CloudSecurityPolicy.isSafeEntryRef(safeName)) {
            throw SyncException("invalid_ref", "اسم الملف غير صالح")
        }
        val res = execute(
            CloudHttpRequest(
                method = "PUT",
                url = urlForDir(cleanSub) + CloudSecurityPolicy.encodeSegment(safeName),
                body = bytes,
                contentType = contentType,
            ),
        )
        if (res.statusCode == 507) throw SyncException("quota_exceeded", "امتلأت المساحة", 507)
        throwIfCommonError(res.statusCode, "فشل الرفع")
        val ref = CloudSecurityPolicy.joinSubPath(cleanSub, safeName)
        return CloudPutResult(sourceId = sourceId, ref = ref, sizeBytes = bytes.size.toLong())
    }

    override suspend fun get(ref: String): ByteArray {
        if (!CloudSecurityPolicy.isSafeEntryRef(ref)) {
            throw SyncException("invalid_ref", "مسار الملف غير صالح")
        }
        return getAt(subPath = "", name = ref)
    }

    override suspend fun getAt(subPath: String, name: String): ByteArray {
        val cleanSub = CloudSecurityPolicy.normalizeSubPath(subPath)
        if (!CloudSecurityPolicy.isSafeEntryRef(name)) {
            throw SyncException("invalid_ref", "مسار الملف غير صالح")
        }
        val res = execute(
            CloudHttpRequest(
                method = "GET",
                url = urlForDir(cleanSub) + CloudSecurityPolicy.encodeSegment(name),
            ),
        )
        if (res.statusCode == 401) throw SyncException("auth", "بيانات الدخول غير صحيحة", 401)
        if (res.statusCode == 403) throw SyncException("forbidden", "ليست لديك صلاحية قراءة الملف", 403)
        if (!res.isSuccessful) throw SyncException("not_found", "الملف غير موجود", res.statusCode)
        return res.body
    }

    override suspend fun renameAt(subPath: String, oldName: String, newName: String) {
        ensureFolder()
        val cleanSub = CloudSecurityPolicy.normalizeSubPath(subPath)
        if (!CloudSecurityPolicy.isSafeEntryRef(oldName)) {
            throw SyncException("invalid_ref", "الاسم الحالي غير صالح")
        }
        val safeNew = CloudSecurityPolicy.safeFileName(newName)
        if (!CloudSecurityPolicy.isSafeEntryRef(safeNew)) {
            throw SyncException("invalid_ref", "الاسم الجديد غير صالح")
        }
        val dirUrl = urlForDir(cleanSub)
        val srcUrl = dirUrl + CloudSecurityPolicy.encodeSegment(oldName)
        val dstUrl = dirUrl + CloudSecurityPolicy.encodeSegment(safeNew)
        val res = execute(
            CloudHttpRequest(
                method = "MOVE",
                url = srcUrl,
                headers = mapOf(
                    "Destination" to dstUrl,
                    "Overwrite" to "F",
                ),
            ),
        )
        if (res.statusCode == 404) throw SyncException("not_found", "العنصر غير موجود", 404)
        if (res.statusCode == 412) throw SyncException("exists", "يوجد عنصر بنفس الاسم الجديد", 412)
        throwIfCommonError(res.statusCode, "تعذّرت إعادة التسمية")
    }

    override suspend fun delete(ref: String) {
        if (!CloudSecurityPolicy.isSafeEntryRef(ref)) {
            throw SyncException("invalid_ref", "مسار الملف غير صالح")
        }
        deleteAt(subPath = "", name = ref)
    }

    override suspend fun deleteAt(subPath: String, name: String) {
        val cleanSub = CloudSecurityPolicy.normalizeSubPath(subPath)
        if (!CloudSecurityPolicy.isSafeEntryRef(name)) {
            throw SyncException("invalid_ref", "مسار العنصر غير صالح")
        }
        val res = execute(
            CloudHttpRequest(
                method = "DELETE",
                url = urlForDir(cleanSub) + CloudSecurityPolicy.encodeSegment(name),
            ),
        )
        if (res.statusCode == 404) return
        throwIfCommonError(res.statusCode, "فشل الحذف")
    }

    override suspend fun quota(): CloudQuota? = runCatching {
        val res = execute(
            CloudHttpRequest(
                method = "PROPFIND",
                url = folderUrl,
                headers = mapOf("Depth" to "0"),
                body = PROPFIND_QUOTA_XML.toByteArray(Charsets.UTF_8),
                contentType = "application/xml; charset=utf-8",
            ),
        )
        if (!res.isSuccessful) return@runCatching null
        parsePropfindQuota(res.bodyText())
    }.getOrNull()

    private fun urlForDir(cleanSubPath: String): String =
        if (cleanSubPath.isEmpty()) folderUrl else "$folderUrl${CloudSecurityPolicy.encodeSubPath(cleanSubPath)}/"

    private suspend fun ensureFolder() {
        if (folderReady) return
        val res = execute(CloudHttpRequest(method = "MKCOL", url = folderUrl))
        if (res.statusCode == 401) throw SyncException("auth", "بيانات الدخول غير صحيحة", 401)
        if (res.statusCode == 403) throw SyncException("forbidden", "ليست لديك صلاحية للوصول إلى هذا المجلد", 403)
        if (res.statusCode in setOf(200, 201, 301, 405, 409)) {
            folderReady = true
        } else {
            throw SyncException("http", "تعذّر تهيئة مجلد WebDAV (${res.statusCode})", res.statusCode)
        }
    }

    private fun throwIfCommonError(statusCode: Int, fallbackLabel: String) {
        when {
            statusCode == 401 -> throw SyncException("auth", "بيانات الدخول غير صحيحة", 401)
            statusCode == 403 -> throw SyncException("forbidden", "ليست لديك صلاحية لتنفيذ هذا الإجراء", 403)
            statusCode >= 400 -> throw SyncException("http", "$fallbackLabel ($statusCode)", statusCode)
        }
    }

    private suspend fun execute(request: CloudHttpRequest): CloudHttpResponse {
        CloudSecurityPolicy.requireAllowedDavUrl(request.url)
        if (!CloudSecurityPolicy.isSameOrigin(validatedRootUrl, request.url)) {
            throw SyncException("insecure_origin", "تم منع إرسال بيانات الدخول إلى نطاق مختلف عن خادم WebDAV المعتمد.")
        }
        val mergedHeaders = request.headers.toMutableMap().apply {
            put("Authorization", authHeaderValue)
        }
        val response = transport.execute(request.copy(headers = mergedHeaders))
        if (response.statusCode in REDIRECT_STATUS_CODES) {
            val location = response.headers.entries
                .firstOrNull { it.key.equals("Location", ignoreCase = true) }
                ?.value
                ?.trim()
                .orEmpty()
            // Allow MKCOL 301 only when Location is absent or stays on the exact same origin.
            val isSafeMkcolRedirect = request.method.equals("MKCOL", ignoreCase = true) &&
                response.statusCode == 301 &&
                (location.isEmpty() || location.startsWith("/") || CloudSecurityPolicy.isSameOrigin(validatedRootUrl, location))
            if (!isSafeMkcolRedirect) {
                throw SyncException(
                    "redirect_blocked",
                    "رفض الخادم إعادة التوجيه لحماية بيانات الدخول — استخدم رابط WebDAV النهائي مباشرةً.",
                    response.statusCode,
                )
            }
        }
        return response
    }

    private fun parsePropfindList(
        xmlText: String,
        includeDirectories: Boolean,
        currentDirUrl: String,
        subPath: String,
    ): List<CloudStorageItem> {
        val doc = parseSafeXml(xmlText)
        val responses = doc.getElementsByTagNameNS(DAV_NS, "response")
        val currentPathNormalized = normalizedDecodedPath(currentDirUrl)
        val items = ArrayList<CloudStorageItem>(responses.length)
        for (i in 0 until responses.length) {
            val node = responses.item(i) as? Element ?: continue
            val isDir = node.getElementsByTagNameNS(DAV_NS, "collection").length > 0
            if (isDir && !includeDirectories) continue
            val rawHref = firstText(node, "href") ?: continue
            val entryPathNormalized = normalizedDecodedPath(rawHref)
            if (entryPathNormalized == currentPathNormalized) continue
            val rawSegment = rawHref.trimEnd('/').substringAfterLast('/')
            if (rawSegment.isEmpty() || ENCODED_TRAVERSAL_RE.containsMatchIn(rawSegment)) continue
            val decoded = runCatching { URLDecoder.decode(rawSegment, Charsets.UTF_8.name()) }.getOrNull() ?: continue
            val name = decoded.trimEnd('/')
            if (name.isEmpty() || !CloudSecurityPolicy.isSafeEntryRef(name)) continue
            if (!includeDirectories && name == safeFolder) continue
            val relPath = CloudSecurityPolicy.joinSubPath(subPath, name)
            val size = if (isDir) 0L else (firstText(node, "getcontentlength")?.trim()?.toLongOrNull() ?: 0L)
            val contentType = if (isDir) {
                "inode/directory"
            } else {
                firstText(node, "getcontenttype")?.trim().orEmpty().ifEmpty { "application/octet-stream" }
            }
            val modified = parseHttpDate(firstText(node, "getlastmodified"))
            items.add(
                CloudStorageItem(
                    sourceId = sourceId,
                    sourceName = sourceName,
                    ref = relPath,
                    name = name,
                    sizeBytes = size,
                    contentType = contentType,
                    modifiedAtMs = modified,
                    isDirectory = isDir,
                    relativePath = relPath,
                ),
            )
        }
        return items
    }

    private fun normalizedDecodedPath(urlOrPath: String): String {
        val rawPath = runCatching { URI(urlOrPath.trim()).rawPath }.getOrNull() ?: urlOrPath.trim()
        val decoded = runCatching { URLDecoder.decode(rawPath, Charsets.UTF_8.name()) }.getOrDefault(rawPath)
        return decoded.trimEnd('/').ifEmpty { "/" }
    }

    private fun parsePropfindQuota(xmlText: String): CloudQuota? {
        val doc = parseSafeXml(xmlText)
        val avail = doc.getElementsByTagNameNS(DAV_NS, "quota-available-bytes")
            .item(0)?.textContent?.trim()?.toLongOrNull() ?: return null
        val used = doc.getElementsByTagNameNS(DAV_NS, "quota-used-bytes")
            .item(0)?.textContent?.trim()?.toLongOrNull() ?: return null
        return if (avail >= 0L && used >= 0L) CloudQuota(usedBytes = used, totalBytes = used + avail) else null
    }

    private fun parseSafeXml(xmlText: String): org.w3c.dom.Document {
        if (DTD_OR_ENTITY_RE.containsMatchIn(xmlText)) {
            throw SyncException("unsafe_xml", "استجابة WebDAV غير آمنة")
        }
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        factory.isExpandEntityReferences = false
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) } // NOSONAR — SAX feature URI, not HTTP request
        runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) } // NOSONAR — SAX feature URI, not HTTP request
        runCatching { factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(xmlText.toByteArray(Charsets.UTF_8)))
    }

    private fun firstText(parent: Element, localName: String): String? =
        parent.getElementsByTagNameNS(DAV_NS, localName).item(0)?.textContent

    private fun parseHttpDate(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        return runCatching {
            SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss z", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.parse(raw.trim())?.time ?: 0L
        }.getOrDefault(0L)
    }

    companion object {
        private const val DAV_NS = "DAV:"
        private val REDIRECT_STATUS_CODES = setOf(301, 302, 303, 307, 308)
        private val DTD_OR_ENTITY_RE = Regex("<!DOCTYPE|<!ENTITY", RegexOption.IGNORE_CASE)
        private val ENCODED_TRAVERSAL_RE = Regex("%2e|%2f|%5c", RegexOption.IGNORE_CASE)
        private const val PROPFIND_LIST_XML =
            """<?xml version="1.0"?><d:propfind xmlns:d="DAV:"><d:prop><d:getcontentlength/><d:getlastmodified/><d:getcontenttype/><d:resourcetype/></d:prop></d:propfind>"""
        private const val PROPFIND_QUOTA_XML =
            """<?xml version="1.0"?><d:propfind xmlns:d="DAV:"><d:prop><d:quota-available-bytes/><d:quota-used-bytes/></d:prop></d:propfind>"""
    }
}
