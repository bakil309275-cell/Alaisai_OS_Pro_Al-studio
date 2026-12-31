package io.github.bakil309275.alaisai.core.security.update

import kotlinx.serialization.json.Json
import java.net.URI

/**
 * Pure-JVM policy and manifest check contract shared by the Android update coordinator.
 *
 * Security guarantees:
 * - HTTPS-only manifest & download URLs (no userinfo, no cleartext HTTP, no untrusted redirects).
 * - Optional host allowlist (defaults to GitHub Releases & GitHub Pages for this project).
 * - Never allows downgrade below [installedVersionCode] / [installedVersionName].
 * - Always requires explicit user consent before opening the system browser / Android installer.
 */
data class UpdateCheckOutcome(
    val result: NativeUpdateResult,
    val releaseUrl: String? = null,
    val manifestSha256: String? = null,
    val requiresUserConsent: Boolean = false,
)

interface UpdateManifestFetcher {
    suspend fun fetchUtf8(url: String, maxBytes: Int): ByteArray
}

object TrustedUpdateOrigins {
    val DEFAULT_ALLOWED_HOSTS: Set<String> = setOf(
        "bakil309275-cell.github.io",
        "github.com",
        "api.github.com",
        "objects.githubusercontent.com",
    )

    const val DEFAULT_MANIFEST_URL =
        "https://bakil309275-cell.github.io/Alaisai_OS_Pro/release-manifest.json"
    const val DEFAULT_RELEASES_URL =
        "https://github.com/bakil309275-cell/Alaisai_OS_Pro/releases/latest"

    fun isTrustedHttpsUrl(
        rawUrl: String,
        allowedHosts: Set<String> = DEFAULT_ALLOWED_HOSTS,
    ): Boolean {
        if (!NativeUpdatePolicy.isSafeRemoteOrigin(rawUrl)) return false
        val host = runCatching { URI(rawUrl.trim()).host?.lowercase() }.getOrNull() ?: return false
        val normalizedAllow = allowedHosts.map { it.trim().lowercase() }.toSet()
        return host in normalizedAllow
    }
}

class NativeUpdateLifecycleService(
    private val guardStore: UpdateGuardStore,
    private val engine: NativeUpdateEngine = NativeUpdateEngine(),
    private val fetcher: UpdateManifestFetcher,
    private val allowedHosts: Set<String> = TrustedUpdateOrigins.DEFAULT_ALLOWED_HOSTS,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    },
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    /**
     * Runs the boot-guard check on app startup. Never silently installs or executes code.
     */
    fun onAppStart(): NativeUpdateResult? {
        val current = guardStore.load()
        val (next, event) = engine.onAppBoot(current, clockMs())
        if (next != current) {
            guardStore.save(next)
        }
        return event
    }

    /**
     * Clears the boot-guard flag once the first frame is stably rendered or timeout elapsed.
     */
    fun markUiRenderedSafe(elapsedSinceStartMs: Long, uiAnchorVisible: Boolean) {
        val current = guardStore.load()
        val next = engine.onUiRenderedSafe(current, elapsedSinceStartMs, uiAnchorVisible)
        if (next != current) {
            guardStore.save(next)
        }
    }

    /**
     * Fetches and validates the remote release manifest safely.
     * Enforces trusted HTTPS origin, size cap, anti-downgrade, and optional SHA-256 / signature checks.
     */
    suspend fun checkForUpdates(
        manifestUrl: String = TrustedUpdateOrigins.DEFAULT_MANIFEST_URL,
        fallbackReleaseUrl: String = TrustedUpdateOrigins.DEFAULT_RELEASES_URL,
        installedVersionName: String,
        installedVersionCode: Int,
        isOnline: Boolean,
        manual: Boolean,
    ): UpdateCheckOutcome {
        if (!TrustedUpdateOrigins.isTrustedHttpsUrl(manifestUrl, allowedHosts)) {
            return UpdateCheckOutcome(
                result = NativeUpdateResult(NativeUpdateState.ERROR, reason = "untrusted_update_origin"),
            )
        }
        val safeReleaseUrl = fallbackReleaseUrl.takeIf {
            TrustedUpdateOrigins.isTrustedHttpsUrl(it, allowedHosts)
        }
        val now = clockMs()
        val guardState = guardStore.load()
        val gate = engine.shouldCheck(
            isOnline = isOnline,
            manual = manual,
            guardState = guardState,
            nowMs = now,
        )
        if (gate != null) {
            return UpdateCheckOutcome(
                result = NativeUpdateResult(
                    state = gate,
                    version = installedVersionName,
                    versionCode = installedVersionCode,
                    reason = if (gate == NativeUpdateState.OFFLINE) "network_offline" else "check_cooldown",
                ),
            )
        }

        val rawBytes = try {
            fetcher.fetchUtf8(manifestUrl, MAX_MANIFEST_BYTES)
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val offline = t.message?.contains("offline", ignoreCase = true) == true
            return UpdateCheckOutcome(
                result = NativeUpdateResult(
                    state = if (offline) NativeUpdateState.OFFLINE else NativeUpdateState.ERROR,
                    version = installedVersionName,
                    versionCode = installedVersionCode,
                    reason = if (offline) "network_interrupted" else "manifest_fetch_failed",
                ),
            )
        }

        if (rawBytes.isEmpty() || rawBytes.size > MAX_MANIFEST_BYTES) {
            return UpdateCheckOutcome(
                result = NativeUpdateResult(
                    state = NativeUpdateState.ERROR,
                    reason = "invalid_manifest_size",
                ),
            )
        }

        val manifest = runCatching {
            json.decodeFromString(ReleaseManifest.serializer(), rawBytes.toString(Charsets.UTF_8))
        }.getOrElse {
            return UpdateCheckOutcome(
                result = NativeUpdateResult(
                    state = NativeUpdateState.ERROR,
                    reason = "invalid_manifest_json",
                ),
            )
        }

        val evaluation = engine.evaluateManifest(
            remoteOrigin = manifestUrl,
            remoteManifest = manifest,
            localManifest = null,
            installedVersionName = installedVersionName,
            installedVersionCode = installedVersionCode,
            canonicalManifestBytes = rawBytes,
        )

        guardStore.save(guardState.copy(lastCheckAtMs = now))

        val isUpgrade = evaluation.state == NativeUpdateState.UPDATE_AVAILABLE
        return UpdateCheckOutcome(
            result = evaluation,
            releaseUrl = if (isUpgrade) safeReleaseUrl else null,
            manifestSha256 = manifest.sha256.takeIf { NativeUpdatePolicy.isValidSha256Hex(it) },
            requiresUserConsent = isUpgrade,
        )
    }

    /**
     * Verifies a downloaded update artifact before handing it to Android's package installer.
     * Never bypasses Android's standard installation confirmation UI.
     */
    fun verifyDownloadedArtifact(
        artifactBytes: ByteArray,
        expectedSha256Hex: String,
        signatureBase64: String? = null,
    ): Boolean = engine.verifyArtifact(artifactBytes, expectedSha256Hex, signatureBase64)

    companion object {
        const val MAX_MANIFEST_BYTES = 256 * 1024
    }
}
