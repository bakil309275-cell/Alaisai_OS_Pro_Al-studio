package io.github.bakil309275.alaisai.core.network.model

/**
 * Pure-JVM helpers enforcing strict separation between owner-only tools and regular user state.
 */
object OwnerAccessHelper {
    const val MIN_OWNER_KEY_LENGTH = 16

    fun normalizeOwnerKey(raw: String): String = raw.trim()

    fun isOwnerKeyLengthValid(raw: String): Boolean =
        normalizeOwnerKey(raw).length >= MIN_OWNER_KEY_LENGTH

    /**
     * Returns true only when the server explicitly rejects an owner credential (401/403),
     * ensuring offline/timeout/5xx conditions never wipe a legitimately stored owner session.
     */
    fun isOwnerUnauthorizedHttp(statusCode: Int): Boolean =
        statusCode == 401 || statusCode == 403

    /**
     * Regular users must never inherit the owner's personal repository path as a default.
     */
    fun isDisallowedUserDefaultRepo(repo: String): Boolean =
        repo.trim().equals("bakil309275-cell/Alaisai_OS_Pro", ignoreCase = true)
}
