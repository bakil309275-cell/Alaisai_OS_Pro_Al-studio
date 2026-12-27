package io.github.bakil309275.alaisai.feature.addons

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import io.github.bakil309275.alaisai.feature.compat.CompatSandboxBundle
import java.io.File
import java.security.MessageDigest

/**
 * Result of saving a `.alaisai-addon.json` package into [LocalAddonPackageStore].
 */
sealed interface AddonStoreSaveResult {
    data class Saved(
        val pkg: ValidatedAddonPackage,
        val fileSha256: String,
        val storageRelPath: String,
    ) : AddonStoreSaveResult

    data class Rejected(
        val reasonCode: String,
        val messageAr: String,
    ) : AddonStoreSaveResult
}

/**
 * App-private, integrity-verified storage for `.alaisai-addon.json` packages.
 *
 * Security guarantees:
 * - Every package filename is `pkg_<sha256(addonId).take(32)>.json` (never raw IDs).
 * - Optional catalog SHA-256 verification uses constant-time [MessageDigest.isEqual].
 * - Full [AddonPackageValidator.validateJson] runs before saving AND on every sandbox load.
 * - Bundled catalog asset paths are strictly restricted to `addons/<safe-name>.alaisai-addon.json`.
 * - Atomic temp-file write + rename prevents partial/corrupt files.
 */
class LocalAddonPackageStore(
    private val baseDir: File,
) {
    /**
     * Verifies optional [expectedSha256] (if non-blank), validates the package schema/files/Base64,
     * and atomically persists the verified raw JSON under [baseDir].
     */
    fun saveValidated(
        rawJson: String,
        expectedSha256: String? = null,
        rawBytesForHash: ByteArray? = null,
    ): AddonStoreSaveResult {
        if (rawJson.length > AddonPackageValidator.MAX_RAW_JSON_CHARS) {
            return AddonStoreSaveResult.Rejected(
                reasonCode = "package-too-large",
                messageAr = "حجم حزمة الإضافة يتجاوز الحد الأقصى المسموح به",
            )
        }

        val bytes = rawBytesForHash ?: rawJson.toByteArray(Charsets.UTF_8)
        val actualFileSha = sha256Hex(bytes)
        val cleanExpected = expectedSha256?.trim()?.lowercase().orEmpty()
        if (cleanExpected.isNotEmpty()) {
            if (!SHA256_RE.matches(cleanExpected) || !constantTimeEquals(actualFileSha, cleanExpected)) {
                return AddonStoreSaveResult.Rejected(
                    reasonCode = "sha256-mismatch",
                    messageAr = "فشل التحقق من سلامة الحزمة (بصمة SHA-256 غير مطابقة)",
                )
            }
        }

        val validation = AddonPackageValidator.validateJson(rawJson)
        if (validation !is AddonValidationResult.Valid) {
            val code = (validation as AddonValidationResult.Invalid).error.code
            return AddonStoreSaveResult.Rejected(
                reasonCode = code,
                messageAr = "تم رفض الحزمة لأسباب أمنية أو تلف في الصيغة ($code)",
            )
        }

        val pkg = validation.pkg
        if (!baseDir.exists()) baseDir.mkdirs()
        val target = packageFile(pkg.id)
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(rawJson, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(rawJson, Charsets.UTF_8)
            tmp.delete()
        }

        return AddonStoreSaveResult.Saved(
            pkg = pkg,
            fileSha256 = actualFileSha,
            storageRelPath = target.name,
        )
    }

    /**
     * Loads and re-verifies a stored package into a sealed [CompatSandboxBundle].
     * Throws [SecurityException] if missing, oversized, invalid, or tampered.
     */
    fun loadVerifiedBundle(
        addonId: String,
        allowExternalNetwork: Boolean = false,
    ): CompatSandboxBundle {
        val file = packageFile(addonId)
        if (!file.exists() || !file.isFile) {
            throw SecurityException("addon-package-not-installed")
        }
        val maxBytes = AddonPackageValidator.MAX_RAW_JSON_CHARS.toLong() * 4L
        if (file.length() > maxBytes) {
            throw SecurityException("addon-package-oversized")
        }
        val raw = file.readText(Charsets.UTF_8)
        val bundle = ValidatedAddonSandboxLauncher.fromRawJson(
            rawJson = raw,
            allowExternalNetwork = allowExternalNetwork,
        )
        if (bundle.addonId != addonId) {
            throw SecurityException("addon-package-id-mismatch")
        }
        return bundle
    }

    /**
     * Loads and re-validates a stored package by ID. Returns null if missing, oversized, or tampered.
     */
    fun loadValidatedPackage(addonId: String): ValidatedAddonPackage? {
        val file = packageFile(addonId)
        if (!file.exists() || !file.isFile) return null
        val maxBytes = AddonPackageValidator.MAX_RAW_JSON_CHARS.toLong() * 4L
        if (file.length() > maxBytes) return null
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        val res = AddonPackageValidator.validateJson(raw)
        return (res as? AddonValidationResult.Valid)?.pkg?.takeIf { it.id == addonId }
    }

    /**
     * Safely scans [baseDir] for stored `pkg_<32-hex>.json` files, validates each package,
     * and returns all intact packages alongside their SHA-256 hex hash.
     */
    fun listVerifiedPackages(): List<Pair<ValidatedAddonPackage, String>> {
        if (!baseDir.exists() || !baseDir.isDirectory) return emptyList()
        val canonicalRoot = baseDir.canonicalFile
        val rootPrefix = canonicalRoot.path + File.separator
        val maxBytes = AddonPackageValidator.MAX_RAW_JSON_CHARS.toLong() * 4L
        val out = ArrayList<Pair<ValidatedAddonPackage, String>>()
        val files = canonicalRoot.listFiles().orEmpty()
            .filter { it.isFile && PKG_FILE_RE.matches(it.name) }
            .sortedBy { it.name }
        for (file in files) {
            val canonical = runCatching { file.canonicalFile }.getOrNull() ?: continue
            if (!canonical.path.startsWith(rootPrefix)) continue
            if (canonical.length() > maxBytes) continue
            val bytes = runCatching { canonical.readBytes() }.getOrNull() ?: continue
            val raw = runCatching { String(bytes, Charsets.UTF_8) }.getOrNull() ?: continue
            val res = AddonPackageValidator.validateJson(raw)
            if (res is AddonValidationResult.Valid) {
                out.add(res.pkg to sha256Hex(bytes))
            }
        }
        return out
    }

    fun exists(addonId: String): Boolean {
        val file = packageFile(addonId)
        return file.exists() && file.isFile
    }

    fun remove(addonId: String): Boolean {
        val file = packageFile(addonId)
        return if (file.exists()) file.delete() else false
    }

    private fun packageFile(addonId: String): File {
        val digest = sha256Hex("addon-pkg:$addonId".toByteArray(Charsets.UTF_8)).take(32)
        val canonicalRoot = baseDir.canonicalFile
        val candidate = File(canonicalRoot, "pkg_$digest.json").canonicalFile
        val rootPrefix = canonicalRoot.path + File.separator
        check(candidate.path.startsWith(rootPrefix)) { "pkg-path-traversal-blocked" }
        return candidate
    }

    companion object {
        private val SHA256_RE = Regex("^[0-9a-f]{64}$")
        private val PKG_FILE_RE = Regex("^pkg_[0-9a-f]{32}\\.json$")
        private val BUNDLED_ASSET_RE = Regex("^addons/[a-zA-Z0-9._-]{1,80}\\.alaisai-addon\\.json$")

        /**
         * Ensures a catalog `file` path points strictly to a bundled `.alaisai-addon.json`
         * inside `assets/addons/` without traversal segments.
         */
        fun isSafeBundledAssetPath(relPath: String): Boolean {
            val clean = relPath.trim()
            if (clean.contains("..") || clean.contains('\\')) return false
            return BUNDLED_ASSET_RE.matches(clean)
        }

        fun sha256Hex(bytes: ByteArray): String {
            val md = MessageDigest.getInstance("SHA-256")
            return AlaisaiCryptoEngine.toHex(md.digest(bytes))
        }

        fun constantTimeEquals(a: String, b: String): Boolean =
            MessageDigest.isEqual(
                a.lowercase().toByteArray(Charsets.UTF_8),
                b.lowercase().toByteArray(Charsets.UTF_8),
            )
    }
}
