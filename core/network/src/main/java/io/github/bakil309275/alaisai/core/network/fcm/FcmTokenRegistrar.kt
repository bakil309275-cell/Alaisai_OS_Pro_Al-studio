package io.github.bakil309275.alaisai.core.network.fcm

import io.github.bakil309275.alaisai.core.network.api.PushApi
import io.github.bakil309275.alaisai.core.network.model.EcoPushStatusResponse
import io.github.bakil309275.alaisai.core.network.model.PushTokenRequest
import io.github.bakil309275.alaisai.core.security.SecureSessionStore
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Contract for syncing Firebase Cloud Messaging (FCM) tokens with the Worker's `push.js` routes:
 * - `POST /v1/push/register`
 * - `POST /v1/push/owner`
 * - `POST /v1/push/off`
 * - `GET  /v1/push/status`
 */
interface FcmTokenRegistrar {
    suspend fun registerToken(token: String): Result<Unit>
    suspend fun registerOwnerToken(ownerKey: String, token: String? = null): Result<Unit>
    suspend fun unregisterCurrentToken(): Result<Unit>
    suspend fun syncPendingTokenIfAny(): Result<Unit>
    suspend fun fetchStatus(ownerKey: String): Result<EcoPushStatusResponse>
}

@Singleton
class WorkerFcmTokenRegistrar @Inject constructor(
    private val pushApi: PushApi,
    private val sessionStore: SecureSessionStore,
) : FcmTokenRegistrar {

    override suspend fun registerToken(token: String): Result<Unit> = runCatching {
        val clean = token.trim()
        require(TOKEN_REGEX.matches(clean)) { "Invalid FCM token format" }
        sessionStore.setPendingFcmToken(clean)
        val did = sessionStore.getOrCreateDeviceId()
        pushApi.registerDevice(PushTokenRequest(token = clean, did = did))

        // If this device also holds an Owner key, keep its owner registration active.
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() }
        if (ownerKey != null) {
            runCatching {
                pushApi.registerOwner(
                    ownerBearer = "Bearer $ownerKey",
                    body = PushTokenRequest(token = clean, did = did),
                )
            }
        }
    }

    override suspend fun registerOwnerToken(ownerKey: String, token: String?): Result<Unit> =
        runCatching {
            val cleanKey = ownerKey.trim()
            val tok = (token ?: sessionStore.getPendingFcmToken()).orEmpty().trim()
            if (cleanKey.isBlank() || !TOKEN_REGEX.matches(tok)) return@runCatching
            pushApi.registerOwner(
                ownerBearer = "Bearer $cleanKey",
                body = PushTokenRequest(token = tok, did = sessionStore.getOrCreateDeviceId()),
            )
        }

    override suspend fun unregisterCurrentToken(): Result<Unit> = runCatching {
        val tok = sessionStore.getPendingFcmToken()?.trim().orEmpty()
        if (!TOKEN_REGEX.matches(tok)) return@runCatching
        pushApi.unregister(PushTokenRequest(token = tok))
        sessionStore.setPendingFcmToken(null)
    }

    override suspend fun syncPendingTokenIfAny(): Result<Unit> {
        val tok = sessionStore.getPendingFcmToken()?.takeIf { TOKEN_REGEX.matches(it) }
            ?: return Result.success(Unit)
        return registerToken(tok)
    }

    override suspend fun fetchStatus(ownerKey: String): Result<EcoPushStatusResponse> = runCatching {
        val cleanKey = ownerKey.trim()
        require(cleanKey.length >= 16) { "Invalid owner key" }
        pushApi.status(ownerBearer = "Bearer $cleanKey")
    }

    companion object {
        // Matches push.js validation regex: /^[\w:.\-]{20,500}$/
        private val TOKEN_REGEX = Regex("^[\\w:.\\-]{20,500}$")
    }
}
