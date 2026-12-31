package io.github.bakil309275.alaisai.feature.compat

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import java.security.MessageDigest

/**
 * Immutable file entry inside a verified legacy add-on sandbox bundle.
 */
data class CompatSandboxFile(
    val name: String,
    val content: String,
    val isBinary: Boolean,
)

/**
 * Normalized manifest metadata passed into the compatibility runtime.
 */
data class CompatSandboxManifest(
    val id: String,
    val name: String,
    val icon: String,
    val version: String,
    val scripts: List<String>,
    val styles: List<String>,
)

/**
 * Validated bundle ready for isolated execution inside `:feature:compat-runtime`.
 *
 * Security contract:
 * - [validated] MUST be `true` (only produced after passing `AddonPackageValidator`).
 * - [sha256Seal] MUST match [CompatSecurityPolicy.computeBundleSha256] for [addonId] + [files].
 * - [allowExternalNetwork] defaults strictly to `false` (all external hosts blocked).
 * - Each add-on receives its own unique virtual HTTPS origin:
 *   `https://a-<sha256(addonId).take(16)>.addons.alaisai.internal`
 *   ensuring automatic cookie/localStorage/WebCrypto isolation across add-ons.
 */
data class CompatSandboxBundle(
    val addonId: String,
    val manifest: CompatSandboxManifest,
    val files: List<CompatSandboxFile>,
    val sha256Seal: String,
    val validated: Boolean,
    val allowExternalNetwork: Boolean = false,
    val allowedExternalHosts: Set<String> = emptySet(),
    val allowPrint: Boolean = false,
    val allowShare: Boolean = false,
    val allowVault: Boolean = false,
) {
    val storageNamespace: String
        get() = "addon:$addonId"

    val virtualHost: String
        get() = CompatSecurityPolicy.virtualHostForAddon(addonId)

    val virtualOrigin: String
        get() = "https://$virtualHost"

    val entryUrl: String
        get() = "$virtualOrigin/index.html"

    /**
     * Throws [SecurityException] if the bundle is unvalidated, empty, tampered, or contains unsafe paths.
     */
    fun requireVerified() {
        if (!validated) {
            throw SecurityException("addon-bundle-not-validated")
        }
        if (files.isEmpty()) {
            throw SecurityException("addon-bundle-empty")
        }
        if (files.none { it.name == "manifest.json" && !it.isBinary }) {
            throw SecurityException("addon-bundle-missing-manifest")
        }
        if (!HEX_SHA256_RE.matches(sha256Seal)) {
            throw SecurityException("addon-bundle-missing-seal")
        }
        for (file in files) {
            if (!CompatSecurityPolicy.isSafeBundlePath(file.name)) {
                throw SecurityException("addon-bundle-unsafe-path")
            }
        }
        val expected = CompatSecurityPolicy.computeBundleSha256(addonId, files)
        if (!MessageDigest.isEqual(
                expected.toByteArray(Charsets.UTF_8),
                sha256Seal.toByteArray(Charsets.UTF_8),
            )
        ) {
            throw SecurityException("addon-bundle-seal-mismatch")
        }
    }

    companion object {
        private val HEX_SHA256_RE = Regex("^[0-9a-f]{64}$")
    }
}

/**
 * Isolated per-add-on key-value persistence backing `Alaisai.get/set/remove/keys`.
 */
interface CompatKvStore {
    suspend fun get(namespace: String, key: String): String?
    suspend fun set(namespace: String, key: String, value: String)
    suspend fun remove(namespace: String, key: String)
    suspend fun keys(namespace: String): List<String>
    suspend fun clear(namespace: String)
}
