package io.github.bakil309275.alaisai.feature.addons

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import io.github.bakil309275.alaisai.core.security.VaultFileCipher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.security.MessageDigest
import java.util.UUID

/**
 * Metadata-only record stored in the Room index (`vault_entries`).
 * Binary bytes always reside strictly inside app-private `filesDir/vault/`.
 */
data class VaultRecord(
    val id: String,
    val ns: String,
    val key: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sha256: String,
    val storageRelPath: String,
    val encryptedAtRest: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    companion object {
        const val ID_SEPARATOR = "\u0001"
        fun composeId(ns: String, key: String): String = "$ns$ID_SEPARATOR$key"
    }
}

data class VaultUsage(
    val count: Int,
    val totalBytes: Long,
)

data class VaultIntegrityReport(
    val validCount: Int,
    val missingFiles: List<String>,
    val corruptedFiles: List<String>,
) {
    val isHealthy: Boolean
        get() = missingFiles.isEmpty() && corruptedFiles.isEmpty()
}

/**
 * Abstraction over Room (`VaultDao`) so [VaultStorageEngine] can be unit-tested on plain JVM.
 */
interface VaultIndexStore {
    suspend fun list(ns: String): List<VaultRecord>
    suspend fun get(ns: String, key: String): VaultRecord?
    suspend fun upsert(record: VaultRecord)
    suspend fun delete(ns: String, key: String)
    suspend fun clear(ns: String)
    suspend fun usage(ns: String): VaultUsage
}

/**
 * Non-secret bridge connecting Vault namespace binding to `core:security`.
 * Implementations MUST NEVER expose or log user tokens, Owner keys, Cloud keys, or GitHub PATs.
 */
fun interface VaultSecurityBridge {
    /**
     * Returns a non-reversible SHA-256 hex digest identifying the local device scope.
     */
    fun deviceScopeDigest(): String
}

/**
 * App-private Vault storage replacing web IndexedDB `alaisai_vault` (`src/vault.js`).
 *
 * Design guarantees:
 * - Supports files up to **1 GiB** (`MAX_FILE_BYTES`) via streaming I/O (never loads whole file in RAM)
 * - Stores blobs strictly inside `<filesDir>/vault/<nsHash>/<keyHash>.bin` — zero raw user paths on disk
 * - Verifies canonical path containment before every read/write/delete
 * - Writes atomically through a `.tmp` file, enforces size limit mid-stream, and computes SHA-256
 * - Supports Android SAF export/import via [exportToStream] and [importFromStream] without exposing secrets
 * - Never prints filenames, keys, digests, or payloads to logs
 */
class VaultStorageEngine(
    private val vaultRootDir: File,
    private val indexStore: VaultIndexStore,
    private val securityBridge: VaultSecurityBridge,
    private val maxFileBytes: Long = MAX_FILE_BYTES,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val fileCipherProvider: (suspend () -> VaultFileCipher?)? = null,
) {
    suspend fun list(ns: String): List<VaultRecord> = withContext(ioDispatcher) {
        validateNamespace(ns)
        indexStore.list(ns)
    }

    suspend fun usage(ns: String): VaultUsage = withContext(ioDispatcher) {
        validateNamespace(ns)
        indexStore.usage(ns)
    }

    suspend fun getMetadata(ns: String, key: String): VaultRecord? = withContext(ioDispatcher) {
        validateNamespace(ns)
        validateKey(key)
        indexStore.get(ns, key)
    }

    /**
     * Imports a file stream (e.g., from Android SAF `ContentResolver.openInputStream`) into the private Vault.
     * Refuses secret-like internal metadata keys and never copies app credentials.
     */
    suspend fun importFromStream(
        ns: String,
        key: String,
        displayName: String,
        mimeType: String,
        inputStream: InputStream,
    ): VaultRecord = putStream(ns, key, displayName, mimeType, inputStream)

    suspend fun putStream(
        ns: String,
        key: String,
        displayName: String,
        mimeType: String,
        inputStream: InputStream,
    ): VaultRecord = withContext(ioDispatcher) {
        validateNamespace(ns)
        validateKey(key)
        require(maxFileBytes > 0L) { "Invalid maxFileBytes" }

        val nsHash = sha256Hex("${securityBridge.deviceScopeDigest()}:$ns").take(16)
        val keyHash = sha256Hex("$ns:$key").take(24)
        val relPath = "$nsHash/$keyHash.bin"
        val targetFile = resolveVaultFile(relPath)
        targetFile.parentFile?.mkdirs()

        val tempFile = File(targetFile.parentFile, "$keyHash.${UUID.randomUUID()}.tmp")
        val md = MessageDigest.getInstance("SHA-256")
        var totalBytes = 0L
        val recordId = VaultRecord.composeId(ns, key)
        val cipher = fileCipherProvider?.invoke()
        val aad = buildVaultAad(securityBridge.deviceScopeDigest(), recordId)

        try {
            FileOutputStream(tempFile).use { out ->
                if (cipher != null) {
                    val limitedInput = LimitedInputStream(inputStream, maxFileBytes)
                    cipher.encryptStream(
                        input = limitedInput,
                        output = out,
                        aad = aad,
                    ) { chunk, len ->
                        totalBytes += len.toLong()
                        md.update(chunk, 0, len)
                    }
                } else {
                    val buffer = ByteArray(STREAM_BUFFER_BYTES)
                    while (true) {
                        val read = inputStream.read(buffer)
                        if (read <= 0) break
                        totalBytes += read.toLong()
                        if (totalBytes > maxFileBytes) {
                            throw IllegalArgumentException("file-exceeds-vault-limit")
                        }
                        md.update(buffer, 0, read)
                        out.write(buffer, 0, read)
                    }
                }
                out.fd.sync()
            }

            if (targetFile.exists() && !targetFile.delete()) {
                throw IllegalStateException("vault-replace-failed")
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            val record = VaultRecord(
                id = recordId,
                ns = ns,
                key = key,
                name = sanitizeDisplayName(displayName, key),
                mimeType = sanitizeMimeType(mimeType),
                sizeBytes = totalBytes,
                sha256 = AlaisaiCryptoEngine.toHex(md.digest()),
                storageRelPath = relPath,
                encryptedAtRest = cipher != null,
                updatedAt = System.currentTimeMillis(),
            )
            try {
                indexStore.upsert(record)
            } catch (e: Throwable) {
                targetFile.delete()
                throw e
            }
            record
        } catch (e: Throwable) {
            tempFile.delete()
            throw e
        }
    }

    /**
     * Opens a streaming reader for a stored Vault entry after verifying path confinement.
     * Transparently decrypts `AVLT1`-encrypted entries while preserving legacy plaintext reads.
     */
    suspend fun openInputStream(ns: String, key: String): InputStream? = withContext(ioDispatcher) {
        validateNamespace(ns)
        validateKey(key)
        val record = indexStore.get(ns, key) ?: return@withContext null
        val file = resolveVaultFile(record.storageRelPath)
        if (!file.isFile) return@withContext null
        val isEncrypted = record.encryptedAtRest || hasEncryptedHeader(file)
        if (!isEncrypted) {
            return@withContext FileInputStream(file)
        }
        val cipher = fileCipherProvider?.invoke()
            ?: throw IllegalStateException("vault-cipher-unavailable")
        val aad = buildVaultAad(securityBridge.deviceScopeDigest(), record.id)
        val pipeIn = PipedInputStream(STREAM_BUFFER_BYTES)
        val pipeOut = PipedOutputStream(pipeIn)
        val readerThread = Thread {
            try {
                pipeOut.use { out ->
                    FileInputStream(file).use { input ->
                        cipher.decryptStream(input, out, aad) { _, _ -> }
                    }
                }
            } catch (_: Throwable) {
                runCatching { pipeOut.close() }
                runCatching { pipeIn.close() }
            }
        }
        readerThread.isDaemon = true
        readerThread.start()
        pipeIn
    }

    /**
     * Exports a stored entry to an external stream (e.g., Android SAF `ContentResolver.openOutputStream`)
     * while transparently decrypting and verifying plaintext SHA-256 integrity on read.
     */
    suspend fun exportToStream(
        ns: String,
        key: String,
        outputStream: OutputStream,
    ): Boolean = withContext(ioDispatcher) {
        validateNamespace(ns)
        validateKey(key)
        val record = indexStore.get(ns, key) ?: return@withContext false
        val file = resolveVaultFile(record.storageRelPath)
        if (!file.isFile) return@withContext false

        val md = MessageDigest.getInstance("SHA-256")
        val isEncrypted = record.encryptedAtRest || hasEncryptedHeader(file)
        if (isEncrypted) {
            val cipher = fileCipherProvider?.invoke()
                ?: throw IllegalStateException("vault-cipher-unavailable")
            val aad = buildVaultAad(securityBridge.deviceScopeDigest(), record.id)
            FileInputStream(file).use { input ->
                cipher.decryptStream(input, outputStream, aad) { chunk, len ->
                    md.update(chunk, 0, len)
                }
            }
        } else {
            FileInputStream(file).use { input ->
                val buffer = ByteArray(STREAM_BUFFER_BYTES)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    md.update(buffer, 0, read)
                    outputStream.write(buffer, 0, read)
                }
            }
        }
        val actualHash = AlaisaiCryptoEngine.toHex(md.digest())
        if (!MessageDigest.isEqual(
                actualHash.toByteArray(Charsets.UTF_8),
                record.sha256.toByteArray(Charsets.UTF_8),
            )
        ) {
            throw IllegalStateException("vault-integrity-mismatch")
        }
        true
    }

    suspend fun delete(ns: String, key: String): Boolean = withContext(ioDispatcher) {
        validateNamespace(ns)
        validateKey(key)
        val record = indexStore.get(ns, key) ?: return@withContext false
        val file = runCatching { resolveVaultFile(record.storageRelPath) }.getOrNull()
        file?.delete()
        indexStore.delete(ns, key)
        true
    }

    suspend fun clear(ns: String) = withContext(ioDispatcher) {
        validateNamespace(ns)
        val entries = indexStore.list(ns)
        for (entry in entries) {
            val file = runCatching { resolveVaultFile(entry.storageRelPath) }.getOrNull()
            file?.delete()
        }
        indexStore.clear(ns)
    }

    suspend fun verifyIndexIntegrity(ns: String): VaultIntegrityReport = withContext(ioDispatcher) {
        validateNamespace(ns)
        val entries = indexStore.list(ns)
        var valid = 0
        val missing = mutableListOf<String>()
        val corrupted = mutableListOf<String>()

        for (entry in entries) {
            val file = runCatching { resolveVaultFile(entry.storageRelPath) }.getOrNull()
            if (file == null || !file.isFile) {
                missing.add(entry.key)
                continue
            }
            val isEncrypted = entry.encryptedAtRest || hasEncryptedHeader(file)
            val checkResult = runCatching {
                if (isEncrypted) {
                    val cipher = fileCipherProvider?.invoke()
                        ?: throw IllegalStateException("vault-cipher-unavailable")
                    val aad = buildVaultAad(securityBridge.deviceScopeDigest(), entry.id)
                    val md = MessageDigest.getInstance("SHA-256")
                    var plainBytes = 0L
                    FileInputStream(file).use { input ->
                        cipher.decryptStream(input, NullOutputStream, aad) { chunk, len ->
                            plainBytes += len.toLong()
                            md.update(chunk, 0, len)
                        }
                    }
                    Pair(plainBytes, AlaisaiCryptoEngine.toHex(md.digest()))
                } else {
                    Pair(file.length(), computeFileSha256(file))
                }
            }.getOrNull()
            if (checkResult == null || checkResult.first != entry.sizeBytes || checkResult.second != entry.sha256) {
                corrupted.add(entry.key)
            } else {
                valid++
            }
        }
        VaultIntegrityReport(
            validCount = valid,
            missingFiles = missing,
            corruptedFiles = corrupted,
        )
    }

    private fun hasEncryptedHeader(file: File): Boolean = runCatching {
        BufferedInputStream(FileInputStream(file)).use { input ->
            val prefix = ByteArray(VaultFileCipher.MAGIC_LENGTH)
            val read = input.read(prefix)
            read == VaultFileCipher.MAGIC_LENGTH && VaultFileCipher.hasVaultMagic(prefix)
        }
    }.getOrDefault(false)

    private fun buildVaultAad(deviceScope: String, recordId: String): String =
        "$deviceScope|$recordId"

    private fun resolveVaultFile(relPath: String): File {
        require(relPath.isNotBlank() && !relPath.contains("..") && !relPath.startsWith('/') && !relPath.contains('\\')) {
            "Invalid vault relative path"
        }
        val canonicalRoot = vaultRootDir.canonicalFile
        if (!canonicalRoot.exists()) canonicalRoot.mkdirs()
        val candidate = File(canonicalRoot, relPath).canonicalFile
        val rootPrefix = canonicalRoot.path + File.separator
        require(candidate.path.startsWith(rootPrefix)) { "Vault path escape blocked" }
        return candidate
    }

    private fun computeFileSha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(STREAM_BUFFER_BYTES)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                md.update(buffer, 0, read)
            }
        }
        return AlaisaiCryptoEngine.toHex(md.digest())
    }

    private class LimitedInputStream(
        private val delegate: InputStream,
        private val maxBytes: Long,
    ) : InputStream() {
        private var count = 0L

        override fun read(): Int {
            val b = delegate.read()
            if (b >= 0) {
                count++
                if (count > maxBytes) throw IllegalArgumentException("file-exceeds-vault-limit")
            }
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = delegate.read(b, off, len)
            if (n > 0) {
                count += n.toLong()
                if (count > maxBytes) throw IllegalArgumentException("file-exceeds-vault-limit")
            }
            return n
        }
    }

    private object NullOutputStream : OutputStream() {
        override fun write(b: Int) = Unit
        override fun write(b: ByteArray, off: Int, len: Int) = Unit
    }

    companion object {
        const val MAX_FILE_BYTES = 1_073_741_824L // 1 GiB (matches src/vault.js)
        private const val STREAM_BUFFER_BYTES = 64 * 1024
        private val SIMPLE_NS_RE = Regex("^[A-Za-z0-9_-]{1,64}$")
        private val KEY_RE = Regex("^[A-Za-z0-9._:-]{1,96}$")
        private val FORBIDDEN_NAMESPACES = setOf("__proto__", "constructor", "prototype")

        fun validateNamespace(ns: String) {
            require(ns !in FORBIDDEN_NAMESPACES) { "Forbidden vault namespace" }
            val valid = if (ns.startsWith("addon:")) {
                AddonPackageValidator.isValidAddonName(ns.removePrefix("addon:"))
            } else {
                SIMPLE_NS_RE.matches(ns)
            }
            require(valid) { "Invalid vault namespace" }
        }

        fun validateKey(key: String) {
            require(KEY_RE.matches(key) && key != "." && key != ".." && !key.contains("..")) {
                "Invalid vault key"
            }
        }

        fun sanitizeDisplayName(name: String, fallback: String): String =
            name.ifBlank { fallback }
                .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]"), "_")
                .take(120)
                .ifBlank { "file" }

        fun sanitizeMimeType(mime: String): String =
            mime.trim().take(100).ifBlank { "application/octet-stream" }

        private fun sha256Hex(value: String): String {
            val md = MessageDigest.getInstance("SHA-256")
            return AlaisaiCryptoEngine.toHex(md.digest(value.toByteArray(Charsets.UTF_8)))
        }
    }
}
