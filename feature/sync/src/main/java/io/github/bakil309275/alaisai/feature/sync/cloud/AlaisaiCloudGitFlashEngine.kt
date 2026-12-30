package io.github.bakil309275.alaisai.feature.sync.cloud

import io.github.bakil309275.alaisai.feature.sync.SyncException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@Serializable
data class CloudGitFlashConfig(
    val url: String = AlaisaiCloudGitFlashEngine.DEFAULT_CLOUD_URL,
    val key: String,
    val projectName: String = "",
    val publishAfterUpload: Boolean = false,
    val concurrency: Int = AlaisaiCloudGitFlashEngine.DEFAULT_CONCURRENCY,
)

@Serializable
data class CloudProjectSummary(
    val id: String,
    val name: String,
    val slug: String = "",
    val status: String = "",
    val deployType: String = "static",
)

@Serializable
data class CloudManifestFile(
    val path: String,
    val sha: String = "",
    val sizeBytes: Long = 0L,
)

@Serializable
data class CloudAccountInfo(
    val email: String = "",
    val name: String = "",
)

@Serializable
data class CloudUploadFileEntry(
    val path: String,
    val contentBase64: String,
    val rawSizeBytes: Long = 0L,
)

@Serializable
data class CloudUploadSkippedItem(
    val path: String,
    val reason: String,
)

@Serializable
data class CloudUploadBatchResult(
    val savedCount: Int,
    val skipped: List<CloudUploadSkippedItem>,
    val cancelled: Boolean = false,
)

@Serializable
data class CloudChunkedUploadResult(
    val savedCount: Int,
    val savedPaths: List<String>,
    val skipped: List<CloudUploadSkippedItem>,
    val completedChunks: Int,
    val totalChunks: Int,
    val cancelled: Boolean = false,
    val failedAtChunk: Int? = null,
    val errorMessage: String? = null,
)

@Serializable
data class CloudMissingRefItem(
    val path: String,
    val from: String = "",
)

@Serializable
data class CloudPublishResult(
    val url: String,
    val siteOrigin: String,
    val missingAfterCheck: List<CloudMissingRefItem> = emptyList(),
)

@Serializable
data class CloudDownloadLinkResult(
    val token: String,
    val name: String,
    val fileCount: Int,
    val downloadUrl: String,
)

@Serializable
data class CloudLocalFileEntry(
    val path: String,
    val bytes: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CloudLocalFileEntry) return false
        return path == other.path && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int = 31 * path.hashCode() + bytes.contentHashCode()
}

@Serializable
data class CloudDiffEntry(
    val path: String,
    val sizeBytes: Long,
    val localSha: String = "",
    val remoteSha: String = "",
)

@Serializable
data class CloudManifestDiff(
    val newFiles: List<CloudDiffEntry>,
    val changedFiles: List<CloudDiffEntry>,
    val sameFiles: List<CloudDiffEntry>,
    val extraFiles: List<CloudManifestFile>,
)

/**
 * Pure-JVM Alaisai Cloud backend engine for GitFlash.
 *
 * Parity with `reference/Alaisai_OS_Pro_v2.33.2/src/gitflash.js` (lines 25–164 & 253–270):
 * - Account check (`GET /api/auth/me`)
 * - Project listing, search, creation (`GET /api/projects?limit=100`, `POST /api/projects`)
 * - Manifest tree loading (`GET /api/projects/{id}/manifest`)
 * - Git blob SHA-1 hash diff (`blob <size>\0<content>`)
 * - Parallel upload with retry on `429/500/502/503/504` and instant cancel (`POST /api/projects/{id}/upload-folder`)
 * - Batched deletion chunked by 200 (`POST /api/projects/{id}/delete-many`)
 * - Publish + site origin resolution + broken reference check (`POST /api/projects/{id}/publish`, `GET /api/projects/{id}/check`)
 * - Download ZIP link (`POST /api/projects/{id}/download-link`)
 */
class AlaisaiCloudGitFlashEngine(
    private val transport: CloudHttpTransport,
    private val json: Json = Json { ignoreUnknownKeys = true; encodeDefaults = true },
    private val retryDelayMs: (attempt: Int, statusCode: Int) -> Long = { attempt, status ->
        if (status == 429) 4_000L else 1_500L * attempt
    },
    private val maxRetries: Int = 4,
) {

    suspend fun checkAccount(cfg: CloudGitFlashConfig): CloudAccountInfo {
        val clean = normalizeAndValidate(cfg)
        val root = executeJson(clean, "GET", "/auth/me", bodyJson = null, resilient = false)
        val userObj = root?.get("user") as? JsonObject
        val email = userObj?.get("email")?.jsonPrimitive?.contentOrNull
            ?: root?.get("email")?.jsonPrimitive?.contentOrNull
            ?: ""
        val name = userObj?.get("name")?.jsonPrimitive?.contentOrNull
            ?: root?.get("name")?.jsonPrimitive?.contentOrNull
            ?: ""
        return CloudAccountInfo(email = email, name = name)
    }

    suspend fun listProjects(cfg: CloudGitFlashConfig): List<CloudProjectSummary> {
        val clean = normalizeAndValidate(cfg)
        val root = executeJson(clean, "GET", "/projects?limit=100", bodyJson = null, resilient = false)
        val arr = root?.get("projects") as? JsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            parseProject(obj)
        }
    }

    suspend fun createProject(
        cfg: CloudGitFlashConfig,
        name: String,
        deployType: String = "static",
    ): CloudProjectSummary {
        val clean = normalizeAndValidate(cfg)
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_PROJECT_NAME_LEN) {
            throw SyncException("invalid_project_name", "اسم المشروع غير صالح (1–80 حرفاً)")
        }
        val payload = JsonObject(
            mapOf(
                "name" to JsonPrimitive(trimmed),
                "deployType" to JsonPrimitive(deployType.ifBlank { "static" }),
            ),
        )
        val root = executeJson(clean, "POST", "/projects", bodyJson = json.encodeToString(JsonObject.serializer(), payload), resilient = false)
        val projObj = root?.get("project") as? JsonObject
            ?: throw SyncException("create_failed", "تعذّر إنشاء المشروع على سحابة العيسائي")
        return parseProject(projObj)
            ?: throw SyncException("create_failed", "استجابة إنشاء المشروع غير مكتملة")
    }

    suspend fun getManifest(cfg: CloudGitFlashConfig, projectId: String): List<CloudManifestFile> {
        val clean = normalizeAndValidate(cfg)
        val pid = projectId.trim()
        if (pid.isEmpty()) throw SyncException("invalid_project", "معرّف المشروع فارغ")
        val root = executeJson(clean, "GET", "/projects/$pid/manifest", bodyJson = null, resilient = false)
        val files = root?.get("files") as? JsonArray ?: return emptyList()
        return files.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val path = obj["path"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (path.isEmpty()) return@mapNotNull null
            CloudManifestFile(
                path = path,
                sha = obj["sha"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                sizeBytes = obj["size"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
            )
        }
    }

    suspend fun uploadFilesParallel(
        cfg: CloudGitFlashConfig,
        projectId: String,
        files: List<CloudUploadFileEntry>,
        concurrency: Int = cfg.concurrency,
        isCancelled: AtomicBoolean = AtomicBoolean(false),
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): CloudUploadBatchResult {
        val clean = normalizeAndValidate(cfg)
        val pid = projectId.trim()
        if (pid.isEmpty()) throw SyncException("invalid_project", "معرّف المشروع فارغ")
        if (files.isEmpty()) return CloudUploadBatchResult(savedCount = 0, skipped = emptyList(), cancelled = false)

        val bad = files.firstOrNull { !isValidCloudPath(it.path) }
        if (bad != null) {
            throw SyncException("invalid_path", "مسار غير صالح: ${bad.path}")
        }

        val workers = concurrency.coerceIn(1, MAX_CONCURRENCY).coerceAtMost(files.size)
        val queueIndex = AtomicInteger(0)
        val doneCount = AtomicInteger(0)
        val savedCount = AtomicInteger(0)
        val skippedMutex = Mutex()
        val skipped = mutableListOf<CloudUploadSkippedItem>()

        coroutineScope {
            repeat(workers) {
                launch {
                    while (!isCancelled.get()) {
                        val idx = queueIndex.getAndIncrement()
                        if (idx >= files.size) break
                        val entry = files[idx]
                        try {
                            val bodyObj = JsonObject(
                                mapOf(
                                    "files" to JsonArray(
                                        listOf(
                                            JsonObject(
                                                mapOf(
                                                    "path" to JsonPrimitive(entry.path),
                                                    "content" to JsonPrimitive(entry.contentBase64),
                                                ),
                                            ),
                                        ),
                                    ),
                                ),
                            )
                            val root = executeJson(
                                cfg = clean,
                                method = "POST",
                                path = "/projects/$pid/upload-folder",
                                bodyJson = json.encodeToString(JsonObject.serializer(), bodyObj),
                                resilient = true,
                                isCancelled = isCancelled,
                            )
                            val count = root?.get("count")?.jsonPrimitive?.intOrNull ?: 1
                            savedCount.addAndGet(count)
                            val skippedArr = root?.get("skipped") as? JsonArray
                            if (skippedArr != null && skippedArr.isNotEmpty()) {
                                skippedMutex.withLock {
                                    skippedArr.forEach { el ->
                                        val so = el as? JsonObject ?: return@forEach
                                        skipped.add(
                                            CloudUploadSkippedItem(
                                                path = so["path"]?.jsonPrimitive?.contentOrNull ?: entry.path,
                                                reason = so["reason"]?.jsonPrimitive?.contentOrNull ?: "skipped",
                                            ),
                                        )
                                    }
                                }
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (err: Exception) {
                            if (isCancelled.get()) break
                            skippedMutex.withLock {
                                skipped.add(
                                    CloudUploadSkippedItem(
                                        path = entry.path,
                                        reason = err.message ?: "upload_failed",
                                    ),
                                )
                            }
                        }
                        onProgress(doneCount.incrementAndGet(), files.size)
                    }
                }
            }
        }

        return CloudUploadBatchResult(
            savedCount = savedCount.get(),
            skipped = skipped.toList(),
            cancelled = isCancelled.get(),
        )
    }

    /**
     * Uploads [files] to Alaisai Cloud in bounded batches (`chunkSize` files and <= 6 MB encoded payload)
     * with automatic retry on transient failures and an [onBatchSaved] callback invoked **immediately**
     * after each batch succeeds so callers can persist progress checkpoints for resuming later.
     */
    suspend fun uploadFilesInChunks(
        cfg: CloudGitFlashConfig,
        projectId: String,
        files: List<CloudUploadFileEntry>,
        chunkSize: Int = DEFAULT_CHUNK_SIZE,
        maxBatchBytes: Int = MAX_BATCH_BYTES,
        isCancelled: AtomicBoolean = AtomicBoolean(false),
        onProgress: (doneFiles: Int, totalFiles: Int, chunkIndex: Int, totalChunks: Int) -> Unit = { _, _, _, _ -> },
        onBatchSaved: (
            chunkIndex: Int,
            totalChunks: Int,
            savedPaths: List<String>,
            skippedItems: List<CloudUploadSkippedItem>,
        ) -> Unit = { _, _, _, _ -> },
    ): CloudChunkedUploadResult {
        val clean = normalizeAndValidate(cfg)
        val pid = projectId.trim()
        if (pid.isEmpty()) throw SyncException("invalid_project", "معرّف المشروع فارغ")
        if (files.isEmpty()) {
            return CloudChunkedUploadResult(
                savedCount = 0,
                savedPaths = emptyList(),
                skipped = emptyList(),
                completedChunks = 0,
                totalChunks = 0,
            )
        }
        val bad = files.firstOrNull { !isValidCloudPath(it.path) }
        if (bad != null) {
            throw SyncException("invalid_path", "مسار غير صالح: ${bad.path}")
        }

        val safeChunk = chunkSize.coerceIn(1, MAX_CHUNK_SIZE)
        val safeMaxBytes = maxBatchBytes.coerceAtLeast(1)
        val batches = mutableListOf<List<CloudUploadFileEntry>>()
        var current = mutableListOf<CloudUploadFileEntry>()
        var currentBytes = 0
        for (entry in files) {
            val entryBytes = entry.contentBase64.length + entry.path.length + 64
            if (current.isNotEmpty() && (current.size >= safeChunk || currentBytes + entryBytes > safeMaxBytes)) {
                batches.add(current.toList())
                current = mutableListOf()
                currentBytes = 0
            }
            current.add(entry)
            currentBytes += entryBytes
        }
        if (current.isNotEmpty()) batches.add(current.toList())

        val totalChunks = batches.size
        var doneFiles = 0
        var savedCount = 0
        var completedChunks = 0
        val allSavedPaths = mutableListOf<String>()
        val allSkipped = mutableListOf<CloudUploadSkippedItem>()

        for ((index, batch) in batches.withIndex()) {
            val chunkNo = index + 1
            if (isCancelled.get()) {
                return CloudChunkedUploadResult(
                    savedCount = savedCount,
                    savedPaths = allSavedPaths.toList(),
                    skipped = allSkipped.toList(),
                    completedChunks = completedChunks,
                    totalChunks = totalChunks,
                    cancelled = true,
                )
            }
            val bodyObj = JsonObject(
                mapOf(
                    "files" to JsonArray(
                        batch.map { entry ->
                            JsonObject(
                                mapOf(
                                    "path" to JsonPrimitive(entry.path),
                                    "content" to JsonPrimitive(entry.contentBase64),
                                ),
                            )
                        },
                    ),
                ),
            )
            try {
                val root = executeJson(
                    cfg = clean,
                    method = "POST",
                    path = "/projects/$pid/upload-folder",
                    bodyJson = json.encodeToString(JsonObject.serializer(), bodyObj),
                    resilient = true,
                    isCancelled = isCancelled,
                )
                val batchSkipped = mutableListOf<CloudUploadSkippedItem>()
                val skippedArr = root?.get("skipped") as? JsonArray
                skippedArr?.forEach { el ->
                    val so = el as? JsonObject ?: return@forEach
                    batchSkipped.add(
                        CloudUploadSkippedItem(
                            path = so["path"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                            reason = so["reason"]?.jsonPrimitive?.contentOrNull ?: "skipped",
                        ),
                    )
                }
                val skippedSet = batchSkipped.map { it.path }.toSet()
                val batchSavedPaths = batch.map { it.path }.filter { it !in skippedSet }
                val count = root?.get("count")?.jsonPrimitive?.intOrNull ?: batchSavedPaths.size
                savedCount += count
                allSavedPaths.addAll(batchSavedPaths)
                allSkipped.addAll(batchSkipped)
                completedChunks++
                doneFiles += batch.size
                onBatchSaved(chunkNo, totalChunks, batchSavedPaths, batchSkipped)
                onProgress(doneFiles, files.size, chunkNo, totalChunks)
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Exception) {
                if (isCancelled.get()) {
                    return CloudChunkedUploadResult(
                        savedCount = savedCount,
                        savedPaths = allSavedPaths.toList(),
                        skipped = allSkipped.toList(),
                        completedChunks = completedChunks,
                        totalChunks = totalChunks,
                        cancelled = true,
                    )
                }
                return CloudChunkedUploadResult(
                    savedCount = savedCount,
                    savedPaths = allSavedPaths.toList(),
                    skipped = allSkipped.toList(),
                    completedChunks = completedChunks,
                    totalChunks = totalChunks,
                    failedAtChunk = chunkNo,
                    errorMessage = err.message ?: "تعذّر رفع الدفعة $chunkNo/$totalChunks",
                )
            }
        }

        return CloudChunkedUploadResult(
            savedCount = savedCount,
            savedPaths = allSavedPaths.toList(),
            skipped = allSkipped.toList(),
            completedChunks = completedChunks,
            totalChunks = totalChunks,
        )
    }

    suspend fun deleteMany(
        cfg: CloudGitFlashConfig,
        projectId: String,
        paths: List<String>,
        isCancelled: AtomicBoolean = AtomicBoolean(false),
    ): Int {
        val clean = normalizeAndValidate(cfg)
        val pid = projectId.trim()
        if (pid.isEmpty()) throw SyncException("invalid_project", "معرّف المشروع فارغ")
        val valid = paths.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (valid.isEmpty()) return 0
        var deleted = 0
        valid.chunked(DELETE_CHUNK_SIZE).forEach { chunk ->
            if (isCancelled.get()) throw SyncException("cancelled", "تم الإيقاف")
            val bodyObj = JsonObject(
                mapOf("paths" to JsonArray(chunk.map { JsonPrimitive(it) })),
            )
            executeJson(
                cfg = clean,
                method = "POST",
                path = "/projects/$pid/delete-many",
                bodyJson = json.encodeToString(JsonObject.serializer(), bodyObj),
                resilient = true,
                isCancelled = isCancelled,
            )
            deleted += chunk.size
        }
        return deleted
    }

    suspend fun publishProject(
        cfg: CloudGitFlashConfig,
        projectId: String,
        slug: String = "",
    ): CloudPublishResult {
        val clean = normalizeAndValidate(cfg)
        val pid = projectId.trim()
        if (pid.isEmpty()) throw SyncException("invalid_project", "معرّف المشروع فارغ")
        val pubRoot = executeJson(clean, "POST", "/projects/$pid/publish", bodyJson = "{}", resilient = true)
        val relUrl = pubRoot?.get("url")?.jsonPrimitive?.contentOrNull
            ?: if (slug.isNotBlank()) "/sites/$slug/" else "/sites/$pid/"
        val siteOrigin = runCatching {
            val originRes = transport.execute(
                CloudHttpRequest(
                    method = "GET",
                    url = "${clean.url}/api/site-origin",
                    headers = mapOf("Accept" to "application/json"),
                ),
            )
            if (originRes.isSuccessful) {
                val parsed = json.parseToJsonElement(originRes.bodyText()) as? JsonObject
                parsed?.get("origin")?.jsonPrimitive?.contentOrNull?.trimEnd('/')
            } else {
                null
            }
        }.getOrNull() ?: clean.url

        val missing = runCatching { checkProject(clean, pid) }.getOrDefault(emptyList())
        val fullUrl = if (relUrl.startsWith("http://") || relUrl.startsWith("https://")) {
            relUrl
        } else {
            siteOrigin + (if (relUrl.startsWith("/")) relUrl else "/$relUrl")
        }
        return CloudPublishResult(
            url = fullUrl,
            siteOrigin = siteOrigin,
            missingAfterCheck = missing,
        )
    }

    suspend fun checkProject(cfg: CloudGitFlashConfig, projectId: String): List<CloudMissingRefItem> {
        val clean = normalizeAndValidate(cfg)
        val pid = projectId.trim()
        val root = executeJson(clean, "GET", "/projects/$pid/check", bodyJson = null, resilient = false)
        val miss = root?.get("missing") as? JsonArray ?: return emptyList()
        return miss.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val path = obj["path"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (path.isEmpty()) return@mapNotNull null
            CloudMissingRefItem(
                path = path,
                from = obj["from"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            )
        }
    }

    suspend fun createDownloadLink(cfg: CloudGitFlashConfig, projectId: String): CloudDownloadLinkResult {
        val clean = normalizeAndValidate(cfg)
        val pid = projectId.trim()
        if (pid.isEmpty()) throw SyncException("invalid_project", "معرّف المشروع فارغ")
        val root = executeJson(clean, "POST", "/projects/$pid/download-link", bodyJson = "{}", resilient = false)
        val token = root?.get("token")?.jsonPrimitive?.contentOrNull.orEmpty()
        val fileCount = root?.get("files")?.jsonPrimitive?.intOrNull ?: 0
        val name = root?.get("name")?.jsonPrimitive?.contentOrNull ?: "project.zip"
        if (token.isEmpty() || fileCount <= 0) {
            throw SyncException("empty_project", "المشروع فارغ أو لا يمكن إنشاء رابط تنزيل")
        }
        return CloudDownloadLinkResult(
            token = token,
            name = name,
            fileCount = fileCount,
            downloadUrl = "${clean.url}/api/download/$token",
        )
    }

    private suspend fun executeJson(
        cfg: CloudGitFlashConfig,
        method: String,
        path: String,
        bodyJson: String?,
        resilient: Boolean,
        isCancelled: AtomicBoolean = AtomicBoolean(false),
    ): JsonObject? {
        val fullUrl = "${cfg.url}/api$path"
        val headers = buildMap {
            put("Authorization", "Bearer ${cfg.key}")
            put("Accept", "application/json")
            if (bodyJson != null) put("Content-Type", "application/json")
        }
        val limit = if (resilient) maxRetries else 1
        var attempt = 0
        while (true) {
            if (isCancelled.get()) throw SyncException("cancelled", "تم الإيقاف")
            val response = try {
                transport.execute(
                    CloudHttpRequest(
                        method = method,
                        url = fullUrl,
                        headers = headers,
                        body = bodyJson?.toByteArray(Charsets.UTF_8),
                        contentType = if (bodyJson != null) "application/json" else null,
                    ),
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Exception) {
                if (isCancelled.get()) throw SyncException("cancelled", "تم الإيقاف")
                if (resilient && ++attempt < limit) {
                    delay(retryDelayMs(attempt, 0))
                    continue
                }
                throw SyncException("network", err.message ?: "تعذّر الاتصال بالعيسائي كلاود")
            }

            if (response.isSuccessful) {
                val txt = response.bodyText().trim()
                if (txt.isEmpty()) return null
                return runCatching { json.parseToJsonElement(txt) as? JsonObject }.getOrNull()
            }

            val code = response.statusCode
            if (resilient && code in RETRYABLE_STATUS && ++attempt < limit) {
                delay(retryDelayMs(attempt, code))
                continue
            }

            val parsedErr = runCatching {
                val obj = json.parseToJsonElement(response.bodyText()) as? JsonObject
                obj?.get("message")?.jsonPrimitive?.contentOrNull
                    ?: obj?.get("error")?.jsonPrimitive?.contentOrNull
            }.getOrNull()
            throw SyncException("http_$code", parsedErr?.takeIf { it.isNotBlank() } ?: "HTTP $code")
        }
    }

    private fun parseProject(obj: JsonObject): CloudProjectSummary? {
        val id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (id.isEmpty() || name.isEmpty()) return null
        return CloudProjectSummary(
            id = id,
            name = name,
            slug = obj["slug"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            status = obj["status"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            deployType = obj["deployType"]?.jsonPrimitive?.contentOrNull ?: "static",
        )
    }

    private fun normalizeAndValidate(cfg: CloudGitFlashConfig): CloudGitFlashConfig {
        val cleanUrl = cfg.url.trim().trimEnd('/')
        val cleanKey = cfg.key.trim()
        val err = validateCloudConfig(cleanUrl, cleanKey)
        if (err != null) throw SyncException("invalid_config", err)
        return cfg.copy(url = cleanUrl, key = cleanKey)
    }

    companion object {
        const val DEFAULT_CLOUD_URL = "https://alaisai-cloud.bakil309275.workers.dev"
        const val DEFAULT_CONCURRENCY = 8
        const val MAX_CONCURRENCY = 30
        const val DEFAULT_CHUNK_SIZE = 15
        const val MAX_CHUNK_SIZE = 40
        const val MAX_BATCH_BYTES = 6 * 1024 * 1024
        const val MAX_PROJECT_NAME_LEN = 80
        const val MAX_PATH_LEN = 249
        const val DELETE_CHUNK_SIZE = 200

        private val URL_RE = Regex("""^https://[\w.-]+(:\d+)?$""")
        private val KEY_RE = Regex("""^alc_[\w-]{16,}$""")
        private val INVALID_PATH_RE = Regex("""^/|/$|//|\\|[\u0000-\u001f]""")
        private val RETRYABLE_STATUS = setOf(429, 500, 502, 503, 504)

        fun validateCloudConfig(url: String, key: String): String? {
            val cleanUrl = url.trim().trimEnd('/')
            val cleanKey = key.trim()
            if (!URL_RE.matches(cleanUrl) || !KEY_RE.matches(cleanKey)) {
                return "تحقق من رابط العيسائي كلاود والمفتاح (alc_…)"
            }
            return null
        }

        fun isValidCloudPath(path: String): Boolean {
            if (path.isEmpty() || path.length > MAX_PATH_LEN) return false
            if (INVALID_PATH_RE.containsMatchIn(path)) return false
            return path.split('/').none { it == "." || it == ".." || it == ".git" }
        }

        fun filterProjects(projects: List<CloudProjectSummary>, query: String): List<CloudProjectSummary> {
            val q = query.trim().lowercase()
            if (q.isEmpty()) return projects
            return projects.filter { p ->
                p.name.lowercase().contains(q) || p.slug.lowercase().contains(q)
            }
        }

        private const val B64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

        /**
         * Pure-Kotlin RFC-4648 Base64 encoder (safe on Android `minSdk = 24` and pure JVM tests).
         */
        fun encodeBase64(bytes: ByteArray): String {
            if (bytes.isEmpty()) return ""
            val out = StringBuilder(((bytes.size + 2) / 3) * 4)
            var i = 0
            while (i < bytes.size) {
                val b0 = bytes[i].toInt() and 0xFF
                val has1 = i + 1 < bytes.size
                val has2 = i + 2 < bytes.size
                val b1 = if (has1) bytes[i + 1].toInt() and 0xFF else 0
                val b2 = if (has2) bytes[i + 2].toInt() and 0xFF else 0
                val triple = (b0 shl 16) or (b1 shl 8) or b2
                out.append(B64_ALPHABET[(triple shr 18) and 0x3F])
                out.append(B64_ALPHABET[(triple shr 12) and 0x3F])
                out.append(if (has1) B64_ALPHABET[(triple shr 6) and 0x3F] else '=')
                out.append(if (has2) B64_ALPHABET[triple and 0x3F] else '=')
                i += 3
            }
            return out.toString()
        }

        /**
         * Exact Git blob SHA-1 hash matching `src/gitflash.js` `gitSha`:
         * `SHA-1("blob <size>\0<content>")`.
         */
        fun gitBlobSha1Hex(bytes: ByteArray): String {
            val header = "blob ${bytes.size}\u0000".toByteArray(Charsets.UTF_8)
            val digest = MessageDigest.getInstance("SHA-1") // NOSONAR — Git blob object ID protocol mandates SHA-1 (not for security/passwords)
            digest.update(header)
            digest.update(bytes)
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        fun compareManifest(
            localFiles: List<CloudLocalFileEntry>,
            remoteFiles: List<CloudManifestFile>,
            rootPrefix: String = "",
        ): CloudManifestDiff {
            val cleanRoot = rootPrefix.trim().trim('/')
            val prefix = if (cleanRoot.isNotEmpty()) "$cleanRoot/" else ""
            val remoteByPath = remoteFiles.associateBy { it.path }

            val newList = mutableListOf<CloudDiffEntry>()
            val changedList = mutableListOf<CloudDiffEntry>()
            val sameList = mutableListOf<CloudDiffEntry>()
            val seenPaths = mutableSetOf<String>()

            for (local in localFiles) {
                val fullPath = prefix + local.path
                seenPaths.add(fullPath)
                val remote = remoteByPath[fullPath]
                val localSha = gitBlobSha1Hex(local.bytes)
                val entry = CloudDiffEntry(
                    path = fullPath,
                    sizeBytes = local.bytes.size.toLong(),
                    localSha = localSha,
                    remoteSha = remote?.sha.orEmpty(),
                )
                when {
                    remote == null -> newList.add(entry)
                    remote.sizeBytes > 0L && remote.sizeBytes != local.bytes.size.toLong() -> changedList.add(entry)
                    remote.sha.isNotEmpty() && remote.sha == localSha -> sameList.add(entry)
                    else -> changedList.add(entry)
                }
            }

            val extraList = remoteFiles.filter { r ->
                (prefix.isEmpty() || r.path.startsWith(prefix)) && r.path !in seenPaths
            }

            return CloudManifestDiff(
                newFiles = newList,
                changedFiles = changedList,
                sameFiles = sameList,
                extraFiles = extraList,
            )
        }
    }
}
