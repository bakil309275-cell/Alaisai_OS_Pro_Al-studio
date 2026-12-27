package io.github.bakil309275.alaisai.feature.addons

import io.github.bakil309275.alaisai.feature.compat.CompatKvStore
import io.github.bakil309275.alaisai.feature.compat.CompatSandboxBundle
import io.github.bakil309275.alaisai.feature.compat.CompatSandboxFile
import io.github.bakil309275.alaisai.feature.compat.CompatSandboxManifest
import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe, strictly namespace-isolated in-memory [CompatKvStore] implementation.
 * Useful for unit tests and ephemeral sandbox sessions; persistent storage can implement
 * [CompatKvStore] backed by encrypted DataStore/Room per add-on namespace.
 */
class InMemoryAddonKvStore : CompatKvStore {
    private val store = ConcurrentHashMap<String, ConcurrentHashMap<String, String>>()

    override suspend fun get(namespace: String, key: String): String? =
        store[namespace]?.get(key)

    override suspend fun set(namespace: String, key: String, value: String) {
        store.computeIfAbsent(namespace) { ConcurrentHashMap() }[key] = value
    }

    override suspend fun remove(namespace: String, key: String) {
        store[namespace]?.remove(key)
    }

    override suspend fun keys(namespace: String): List<String> =
        store[namespace]?.keys()?.toList()?.sorted().orEmpty()

    override suspend fun clear(namespace: String) {
        store.remove(namespace)
    }
}

/**
 * Bridges `:feature:addons` validation strictly into `:feature:compat-runtime`.
 *
 * Guarantees no raw or failed add-on package can ever be converted into a
 * [CompatSandboxBundle]: [AddonValidationResult.Invalid] and tampered SHA-256 seals
 * are unconditionally rejected with [SecurityException].
 */
object ValidatedAddonSandboxLauncher {

    /**
     * Converts a raw `.alaisai-addon.json` payload into a verified [CompatSandboxBundle]
     * only after passing [AddonPackageValidator.validateJson].
     */
    fun fromRawJson(
        rawJson: String,
        allowExternalNetwork: Boolean = false,
    ): CompatSandboxBundle =
        fromValidationResult(
            result = AddonPackageValidator.validateJson(rawJson),
            allowExternalNetwork = allowExternalNetwork,
        )

    /**
     * Accepts only [AddonValidationResult.Valid]; rejects [AddonValidationResult.Invalid].
     */
    fun fromValidationResult(
        result: AddonValidationResult,
        allowExternalNetwork: Boolean = false,
    ): CompatSandboxBundle = when (result) {
        is AddonValidationResult.Valid -> fromValidatedPackage(result.pkg, allowExternalNetwork)
        is AddonValidationResult.Invalid -> throw SecurityException(
            "addon-validation-failed:${result.error.code}",
        )
    }

    /**
     * Maps a [ValidatedAddonPackage] to a verified [CompatSandboxBundle] and verifies
     * the canonical SHA-256 seal end-to-end before returning.
     */
    fun fromValidatedPackage(
        pkg: ValidatedAddonPackage,
        allowExternalNetwork: Boolean = false,
    ): CompatSandboxBundle {
        val bundle = CompatSandboxBundle(
            addonId = pkg.id,
            manifest = CompatSandboxManifest(
                id = pkg.manifest.id,
                name = pkg.manifest.name,
                icon = pkg.manifest.icon,
                version = pkg.manifest.version,
                scripts = pkg.manifest.scripts,
                styles = pkg.manifest.styles,
            ),
            files = pkg.files.map { file ->
                CompatSandboxFile(
                    name = file.name,
                    content = file.content,
                    isBinary = file.isBinary,
                )
            },
            sha256Seal = pkg.sha256,
            validated = true,
            allowExternalNetwork = allowExternalNetwork,
        )
        bundle.requireVerified()
        return bundle
    }
}
