package io.github.bakil309275.alaisai.core.security.update

import kotlinx.serialization.Serializable
import java.net.URI
import java.security.MessageDigest

/**
 * Release manifest contract corresponding to `src/native-update.js` (`release-manifest.json`),
 * tightened for native Android security:
 * - HTTPS-only remote origins (no embedded userinfo).
 * - Optional SHA-256 verification of both manifest entries and downloaded APK/artifact bytes.
 * - Optional detached signature verification hook ([ReleaseSignatureVerifier]).
 * - Strict path allowlist (`OK` regex) + path traversal rejection + 400-file diff cap.
 * - Safe rollback boot-guard (`ota_boot`) matching the 10-second crash guard & 2.5-second early-safe signal.
 * - Note: Native APK updates themselves are delivered via signed GitHub Releases or Google Play In-App Updates;
 *   this engine provides the pure-JVM verification, rollback, and cooldown contract without executing untrusted JS.
 */
@Serializable
data class ReleaseManifest(
    val version: String = "",
    val versionCode: Int = 0,
    val sha256: String = "",
    val signatureBase64: String = "",
    val minSupportedVersionCode: Int = 0,
    val files: Map<String, String> = emptyMap(),
)

enum class NativeUpdateState {
    OFFLINE,
    CURRENT,
    UPDATE_AVAILABLE,
    UPDATED,
    COOLDOWN,
    ROLLBACK_TRIGGERED,
    ERROR,
}

data class NativeUpdateResult(
    val state: NativeUpdateState,
    val version: String = "",
    val versionCode: Int = 0,
    val changedFilesCount: Int = 0,
    val reason: String = "",
)

data class UpdateBootGuardState(
    val activeVersion: String? = null,
    val bootFlagSet: Boolean = false,
    val lastCheckAtMs: Long = 0L,
    val lastUpdatedAtMs: Long = 0L,
    val lastFailureAtMs: Long = 0L,
)

/**
 * Pluggable cryptographic signature verifier for signed release manifests / APKs.
 */
interface ReleaseSignatureVerifier {
    fun verify(payloadBytes: ByteArray, signatureBase64: String): Boolean
}

object NativeUpdatePolicy {
    const val DEFAULT_REMOTE_ORIGIN = "https://bakil309275-cell.github.io/Alaisai_OS_Pro/"
    const val MAX_CHANGED_FILES = 400
    const val CHECK_COOLDOWN_MS = 3L * 3_600_000L // 3 hours
    const val BOOT_GUARD_TIMEOUT_MS = 10_000L
    const val EARLY_SAFE_RENDER_MS = 2_500L

    private val ALLOWED_PATH_RE = Regex(
        "^(index\\.html|manifest\\.json|privacy\\.html|terms\\.html|assets/|src/|catalog/|addons/|promo/|store/)",
    )
    private val SHA256_HEX_RE = Regex("^[0-9a-fA-F]{64}$")

    fun isSafeRemoteOrigin(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase() ?: return false
        return scheme == "https" && host.isNotBlank() && uri.rawUserInfo.isNullOrEmpty()
    }

    fun isAllowedManifestPath(path: String): Boolean {
        if (path.isBlank() || path.startsWith("/") || '\\' in path || ".." in path) return false
        val lower = path.lowercase()
        if ("%2e" in lower || "%2f" in lower || "%5c" in lower || "%00" in lower) return false
        return ALLOWED_PATH_RE.containsMatchIn(path)
    }

    fun isValidSha256Hex(digest: String): Boolean = SHA256_HEX_RE.matches(digest.trim())

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val digits = "0123456789abcdef"
        val chars = CharArray(digest.size * 2)
        for (i in digest.indices) {
            val v = digest[i].toInt() and 0xFF
            chars[i * 2] = digits[v ushr 4]
            chars[i * 2 + 1] = digits[v and 0x0F]
        }
        return String(chars)
    }

    fun verifySha256(bytes: ByteArray, expectedHex: String): Boolean {
        if (!isValidSha256Hex(expectedHex)) return false
        val actual = sha256Hex(bytes).toByteArray(Charsets.US_ASCII)
        val expected = expectedHex.trim().lowercase().toByteArray(Charsets.US_ASCII)
        return MessageDigest.isEqual(actual, expected)
    }

    /**
     * Compares numeric dot-separated semver strings (strips suffixes like `-native-alpha1`).
     * Returns negative if [a] < [b], zero if equal, positive if [a] > [b].
     */
    fun compareVersions(a: String, b: String): Int {
        val pa = parseNumericVersion(a)
        val pb = parseNumericVersion(b)
        val maxLen = maxOf(pa.size, pb.size)
        for (i in 0 until maxLen) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    private fun parseNumericVersion(raw: String): List<Int> {
        val core = raw.trim().substringBefore('-').substringBefore('+').trim()
        if (core.isEmpty()) return listOf(0)
        return core.split('.').map { it.toIntOrNull() ?: 0 }
    }
}

class NativeUpdateEngine(
    private val signatureVerifier: ReleaseSignatureVerifier? = null,
    private val requireSignature: Boolean = false,
) {
    /**
     * Evaluates whether a check should run given connectivity and the 3-hour cooldown.
     */
    fun shouldCheck(
        isOnline: Boolean,
        manual: Boolean,
        guardState: UpdateBootGuardState,
        nowMs: Long,
    ): NativeUpdateState? {
        if (!isOnline) return NativeUpdateState.OFFLINE
        if (!manual && guardState.lastCheckAtMs > 0L && nowMs - guardState.lastCheckAtMs < NativeUpdatePolicy.CHECK_COOLDOWN_MS) {
            return NativeUpdateState.COOLDOWN
        }
        return null
    }

    /**
     * Evaluates a remote [ReleaseManifest] against the currently installed version and manifest.
     */
    fun evaluateManifest(
        remoteOrigin: String,
        remoteManifest: ReleaseManifest,
        localManifest: ReleaseManifest?,
        installedVersionName: String,
        installedVersionCode: Int,
        canonicalManifestBytes: ByteArray? = null,
    ): NativeUpdateResult {
        if (!NativeUpdatePolicy.isSafeRemoteOrigin(remoteOrigin)) {
            return NativeUpdateResult(NativeUpdateState.ERROR, reason = "insecure_remote_origin")
        }
        if (remoteManifest.version.isBlank()) {
            return NativeUpdateResult(NativeUpdateState.ERROR, reason = "missing_remote_version")
        }
        if (requireSignature || remoteManifest.signatureBase64.isNotBlank()) {
            val verifier = signatureVerifier
            if (verifier == null || canonicalManifestBytes == null || remoteManifest.signatureBase64.isBlank()) {
                return NativeUpdateResult(NativeUpdateState.ERROR, reason = "missing_signature_verifier_or_payload")
            }
            if (!verifier.verify(canonicalManifestBytes, remoteManifest.signatureBase64)) {
                return NativeUpdateResult(NativeUpdateState.ERROR, reason = "invalid_signature")
            }
        }

        // Prevent downgrade below installed APK versionCode or versionName
        if (remoteManifest.versionCode > 0 && remoteManifest.versionCode < installedVersionCode) {
            return NativeUpdateResult(
                state = NativeUpdateState.CURRENT,
                version = installedVersionName,
                versionCode = installedVersionCode,
                reason = "remote_older_than_installed",
            )
        }
        if (remoteManifest.versionCode == 0 && NativeUpdatePolicy.compareVersions(remoteManifest.version, installedVersionName) < 0) {
            return NativeUpdateResult(
                state = NativeUpdateState.CURRENT,
                version = installedVersionName,
                versionCode = installedVersionCode,
                reason = "remote_semver_older_than_installed",
            )
        }

        // Diff files for manifest-based resource bundles (mirroring `src/native-update.js`)
        if (remoteManifest.files.isNotEmpty()) {
            val localFiles = localManifest?.files.orEmpty()
            val unsafePath = remoteManifest.files.keys.firstOrNull { !NativeUpdatePolicy.isAllowedManifestPath(it) }
            if (unsafePath != null) {
                return NativeUpdateResult(NativeUpdateState.ERROR, reason = "disallowed_manifest_path")
            }
            val todo = remoteManifest.files.filter { (path, hash) -> localFiles[path] != hash }
            if (todo.size > NativeUpdatePolicy.MAX_CHANGED_FILES) {
                return NativeUpdateResult(NativeUpdateState.ERROR, reason = "too_many_changed_files")
            }
            if (todo.isNotEmpty()) {
                return NativeUpdateResult(
                    state = NativeUpdateState.UPDATE_AVAILABLE,
                    version = remoteManifest.version,
                    versionCode = remoteManifest.versionCode,
                    changedFilesCount = todo.size,
                )
            }
        }

        val newerVersion =
            (remoteManifest.versionCode > installedVersionCode && remoteManifest.versionCode > 0) ||
                NativeUpdatePolicy.compareVersions(remoteManifest.version, installedVersionName) > 0

        return if (newerVersion) {
            NativeUpdateResult(
                state = NativeUpdateState.UPDATE_AVAILABLE,
                version = remoteManifest.version,
                versionCode = remoteManifest.versionCode,
                changedFilesCount = remoteManifest.files.size,
            )
        } else {
            NativeUpdateResult(
                state = NativeUpdateState.CURRENT,
                version = remoteManifest.version,
                versionCode = remoteManifest.versionCode,
            )
        }
    }

    /**
     * Verifies downloaded artifact bytes against expected SHA-256 and optional detached signature.
     */
    fun verifyArtifact(
        bytes: ByteArray,
        expectedSha256Hex: String,
        signatureBase64: String? = null,
    ): Boolean {
        if (bytes.isEmpty()) return false
        if (!NativeUpdatePolicy.verifySha256(bytes, expectedSha256Hex)) return false
        if (requireSignature || !signatureBase64.isNullOrBlank()) {
            val verifier = signatureVerifier ?: return false
            if (signatureBase64.isNullOrBlank()) return false
            return verifier.verify(bytes, signatureBase64)
        }
        return true
    }

    /**
     * Rollback boot-guard state machine matching `ota_boot` in `src/native-update.js`:
     * - If `bootFlagSet` is still true on startup, rollback immediately to bundled baseline.
     * - Otherwise, if an updated version is active, arm `bootFlagSet = true` until early UI render or 10s elapses.
     */
    fun onAppBoot(
        state: UpdateBootGuardState,
        nowMs: Long,
    ): Pair<UpdateBootGuardState, NativeUpdateResult?> {
        if (state.bootFlagSet) {
            val rolledBack = state.copy(
                activeVersion = null,
                bootFlagSet = false,
                lastFailureAtMs = nowMs,
            )
            return rolledBack to NativeUpdateResult(
                state = NativeUpdateState.ROLLBACK_TRIGGERED,
                reason = "previous_update_failed_boot_guard",
            )
        }
        if (!state.activeVersion.isNullOrBlank()) {
            return state.copy(bootFlagSet = true) to null
        }
        return state to null
    }

    fun onUiRenderedSafe(
        state: UpdateBootGuardState,
        elapsedSinceLoadMs: Long,
        uiAnchorVisible: Boolean,
    ): UpdateBootGuardState {
        if (!state.bootFlagSet) return state
        val safe = (uiAnchorVisible && elapsedSinceLoadMs >= NativeUpdatePolicy.EARLY_SAFE_RENDER_MS) ||
            elapsedSinceLoadMs >= NativeUpdatePolicy.BOOT_GUARD_TIMEOUT_MS
        return if (safe) state.copy(bootFlagSet = false) else state
    }

    fun onUpdateCommitted(
        state: UpdateBootGuardState,
        newVersion: String,
        nowMs: Long,
    ): UpdateBootGuardState = state.copy(
        activeVersion = newVersion,
        bootFlagSet = false,
        lastUpdatedAtMs = nowMs,
        lastCheckAtMs = nowMs,
    )
}
