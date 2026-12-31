package io.github.bakil309275.alaisai.core.security.update

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
private data class UpdateBootGuardSnapshot(
    val activeVersion: String? = null,
    val bootFlagSet: Boolean = false,
    val lastCheckAtMs: Long = 0L,
    val lastUpdatedAtMs: Long = 0L,
    val lastFailureAtMs: Long = 0L,
)

/**
 * Atomic non-secret persistence store for [UpdateBootGuardState].
 * Never stores tokens, signing keys, or user credentials.
 */
class UpdateGuardStore(
    private val file: File,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = false
        encodeDefaults = true
    },
) {
    fun load(): UpdateBootGuardState {
        if (!file.exists() || !file.isFile || file.length() > MAX_STATE_BYTES) {
            return UpdateBootGuardState()
        }
        return runCatching {
            val snap = json.decodeFromString(
                UpdateBootGuardSnapshot.serializer(),
                file.readText(Charsets.UTF_8),
            )
            UpdateBootGuardState(
                activeVersion = snap.activeVersion?.takeIf { it.isNotBlank() },
                bootFlagSet = snap.bootFlagSet,
                lastCheckAtMs = snap.lastCheckAtMs.coerceAtLeast(0L),
                lastUpdatedAtMs = snap.lastUpdatedAtMs.coerceAtLeast(0L),
                lastFailureAtMs = snap.lastFailureAtMs.coerceAtLeast(0L),
            )
        }.getOrDefault(UpdateBootGuardState())
    }

    fun save(state: UpdateBootGuardState) {
        val parent = file.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val payload = json.encodeToString(
            UpdateBootGuardSnapshot(
                activeVersion = state.activeVersion,
                bootFlagSet = state.bootFlagSet,
                lastCheckAtMs = state.lastCheckAtMs,
                lastUpdatedAtMs = state.lastUpdatedAtMs,
                lastFailureAtMs = state.lastFailureAtMs,
            ),
        )
        val tmp = File(parent ?: File("."), "${file.name}.tmp")
        tmp.writeText(payload, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            if (file.exists()) file.delete()
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    companion object {
        private const val MAX_STATE_BYTES = 16 * 1024L
    }
}
