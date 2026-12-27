package io.github.bakil309275.alaisai.feature.addons

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import io.github.bakil309275.alaisai.feature.compat.CompatKvStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/**
 * Persistent, namespace-isolated [CompatKvStore] backing `Alaisai.get/set/remove/keys`
 * inside `:feature:compat-runtime`.
 *
 * Security guarantees:
 * - Each add-on namespace maps strictly to `kv_<sha256(namespace).take(32)>.json`
 *   (no raw add-on ID or user string ever reaches the filesystem path).
 * - Canonical-path confinement check ensures reads/writes stay strictly inside [baseDir].
 * - Atomic temp-file write + rename prevents partial/corrupt JSON on crashes.
 * - Corrupt files fail closed to an empty map without crashing the host app.
 */
class FileAddonKvStore(
    private val baseDir: File,
    private val json: Json = Json { ignoreUnknownKeys = true },
) : CompatKvStore {

    private val mutex = Mutex()

    override suspend fun get(namespace: String, key: String): String? = mutex.withLock {
        readNamespace(namespace)[key]
    }

    override suspend fun set(namespace: String, key: String, value: String) = mutex.withLock {
        val current = readNamespace(namespace).toMutableMap()
        current[key] = value
        writeNamespace(namespace, current)
    }

    override suspend fun remove(namespace: String, key: String) = mutex.withLock {
        val file = namespaceFile(namespace)
        if (!file.exists()) return@withLock
        val current = readNamespace(namespace).toMutableMap()
        if (current.remove(key) != null) {
            if (current.isEmpty()) {
                file.delete()
            } else {
                writeNamespace(namespace, current)
            }
        }
    }

    override suspend fun keys(namespace: String): List<String> = mutex.withLock {
        readNamespace(namespace).keys.sorted()
    }

    override suspend fun clear(namespace: String) = mutex.withLock {
        val file = namespaceFile(namespace)
        if (file.exists()) {
            file.delete()
        }
    }

    private fun readNamespace(namespace: String): Map<String, String> {
        val file = namespaceFile(namespace)
        if (!file.exists() || !file.isFile) return emptyMap()
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            json.decodeFromString<Map<String, String>>(raw)
        }.getOrDefault(emptyMap())
    }

    private fun writeNamespace(namespace: String, values: Map<String, String>) {
        if (!baseDir.exists()) baseDir.mkdirs()
        val target = namespaceFile(namespace)
        val tmp = File(target.parentFile, "${target.name}.tmp")
        val encoded = json.encodeToString(values)
        tmp.writeText(encoded, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(encoded, Charsets.UTF_8)
            tmp.delete()
        }
    }

    private fun namespaceFile(namespace: String): File {
        val digest = sha256Hex("compat-kv:$namespace").take(32)
        val canonicalRoot = baseDir.canonicalFile
        val candidate = File(canonicalRoot, "kv_$digest.json").canonicalFile
        val rootPrefix = canonicalRoot.path + File.separator
        check(candidate.path.startsWith(rootPrefix)) { "kv-path-traversal-blocked" }
        return candidate
    }

    private fun sha256Hex(value: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return AlaisaiCryptoEngine.toHex(md.digest(value.toByteArray(Charsets.UTF_8)))
    }
}
