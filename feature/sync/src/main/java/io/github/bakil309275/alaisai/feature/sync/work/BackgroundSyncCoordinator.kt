package io.github.bakil309275.alaisai.feature.sync.work

import io.github.bakil309275.alaisai.feature.sync.LocalSyncMeta
import io.github.bakil309275.alaisai.feature.sync.SyncConfigHelper
import io.github.bakil309275.alaisai.feature.sync.SyncException
import kotlinx.coroutines.CancellationException
import java.io.File

/**
 * Outcome of a zero-knowledge background sync check.
 * Never overwrites local user data and never requires storing the encryption passphrase on disk.
 */
enum class BackgroundSyncStatus {
    UP_TO_DATE,
    REMOTE_NEWER,
    CONFLICT,
    REMOTE_MISSING,
    SKIPPED_DISABLED,
    SKIPPED_LOCKED,
    ERROR_TRANSIENT,
    ERROR_PERMANENT,
}

data class BackgroundSyncDecision(
    val status: BackgroundSyncStatus,
    val updatedMeta: LocalSyncMeta,
    val workResult: SyncWorkExecutionResult,
    val userNotice: String? = null,
)

/**
 * Pure-JVM coordinator evaluating remote GitHub snapshot SHA against local sync metadata
 * to detect updates and conflicts cleanly without losing local changes.
 */
object BackgroundSyncCoordinator {

    fun evaluateRemoteSha(
        localMeta: LocalSyncMeta,
        remoteSha: String?,
        nowMs: Long,
        hasLocalUnsyncedChanges: Boolean = false,
    ): BackgroundSyncDecision {
        val cleanRemote = remoteSha?.trim().orEmpty()
        if (cleanRemote.isEmpty()) {
            val next = localMeta.copy(
                lastKnownRemoteSha = "",
                lastBackgroundStatus = BackgroundSyncStatus.REMOTE_MISSING.name,
                lastBackgroundCheckMs = nowMs,
            )
            return BackgroundSyncDecision(
                status = BackgroundSyncStatus.REMOTE_MISSING,
                updatedMeta = next,
                workResult = SyncWorkExecutionResult.Success,
            )
        }

        val lastLocalSha = localMeta.lastSha.trim()
        return when {
            lastLocalSha.isNotEmpty() && cleanRemote == lastLocalSha -> {
                val next = localMeta.copy(
                    lastKnownRemoteSha = cleanRemote,
                    lastBackgroundStatus = BackgroundSyncStatus.UP_TO_DATE.name,
                    lastBackgroundCheckMs = nowMs,
                )
                BackgroundSyncDecision(
                    status = BackgroundSyncStatus.UP_TO_DATE,
                    updatedMeta = next,
                    workResult = SyncWorkExecutionResult.Success,
                )
            }
            lastLocalSha.isNotEmpty() && hasLocalUnsyncedChanges -> {
                val next = localMeta.copy(
                    lastKnownRemoteSha = cleanRemote,
                    lastConflictAtMs = nowMs,
                    lastBackgroundStatus = BackgroundSyncStatus.CONFLICT.name,
                    lastBackgroundCheckMs = nowMs,
                )
                BackgroundSyncDecision(
                    status = BackgroundSyncStatus.CONFLICT,
                    updatedMeta = next,
                    workResult = SyncWorkExecutionResult.Success,
                    userNotice = "تم رصد تعديل أحدث على السحابة مع تغييرات محلية — افتح المزامنة لحل التعارض بأمان.",
                )
            }
            else -> {
                val next = localMeta.copy(
                    lastKnownRemoteSha = cleanRemote,
                    lastBackgroundStatus = BackgroundSyncStatus.REMOTE_NEWER.name,
                    lastBackgroundCheckMs = nowMs,
                )
                val notice = if (localMeta.lastKnownRemoteSha != cleanRemote) {
                    "يتوفر تحديث أحدث للنسخة الاحتياطية المشفّرة على السحابة."
                } else {
                    null
                }
                BackgroundSyncDecision(
                    status = BackgroundSyncStatus.REMOTE_NEWER,
                    updatedMeta = next,
                    workResult = SyncWorkExecutionResult.Success,
                    userNotice = notice,
                )
            }
        }
    }

    suspend fun runCheckAndPersist(
        syncMetaFile: File,
        hasCredentialsAndRepo: Boolean,
        hasLocalUnsyncedChanges: Boolean = false,
        fetchRemoteSha: suspend () -> String?,
        nowMs: () -> Long = { System.currentTimeMillis() },
    ): BackgroundSyncDecision {
        val meta = SyncConfigHelper.loadSyncMeta(syncMetaFile)
        val ts = nowMs()
        if (!meta.autoSyncEnabled) {
            return BackgroundSyncDecision(
                status = BackgroundSyncStatus.SKIPPED_DISABLED,
                updatedMeta = meta.copy(
                    lastBackgroundStatus = BackgroundSyncStatus.SKIPPED_DISABLED.name,
                    lastBackgroundCheckMs = ts,
                ),
                workResult = SyncWorkExecutionResult.PermanentFailure("disabled"),
            )
        }
        if (!hasCredentialsAndRepo) {
            val next = meta.copy(
                lastBackgroundStatus = BackgroundSyncStatus.SKIPPED_LOCKED.name,
                lastBackgroundCheckMs = ts,
            )
            SyncConfigHelper.saveSyncMeta(syncMetaFile, next)
            return BackgroundSyncDecision(
                status = BackgroundSyncStatus.SKIPPED_LOCKED,
                updatedMeta = next,
                workResult = SyncWorkExecutionResult.PermanentFailure("locked"),
            )
        }
        return try {
            val remoteSha = fetchRemoteSha()
            val decision = evaluateRemoteSha(
                localMeta = meta,
                remoteSha = remoteSha,
                nowMs = ts,
                hasLocalUnsyncedChanges = hasLocalUnsyncedChanges,
            )
            SyncConfigHelper.saveSyncMeta(syncMetaFile, decision.updatedMeta)
            decision
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: SyncException) {
            val isTransient = e.code in setOf("offline", "rate", "http")
            val status = if (isTransient) BackgroundSyncStatus.ERROR_TRANSIENT else BackgroundSyncStatus.ERROR_PERMANENT
            val next = meta.copy(
                lastBackgroundStatus = "${status.name}:${e.code}",
                lastBackgroundCheckMs = ts,
            )
            SyncConfigHelper.saveSyncMeta(syncMetaFile, next)
            BackgroundSyncDecision(
                status = status,
                updatedMeta = next,
                workResult = if (isTransient) {
                    SyncWorkExecutionResult.TransientFailure(e.code)
                } else {
                    SyncWorkExecutionResult.PermanentFailure(e.code)
                },
            )
        } catch (_: Throwable) {
            val next = meta.copy(
                lastBackgroundStatus = "${BackgroundSyncStatus.ERROR_TRANSIENT.name}:offline",
                lastBackgroundCheckMs = ts,
            )
            SyncConfigHelper.saveSyncMeta(syncMetaFile, next)
            BackgroundSyncDecision(
                status = BackgroundSyncStatus.ERROR_TRANSIENT,
                updatedMeta = next,
                workResult = SyncWorkExecutionResult.TransientFailure("offline"),
            )
        }
    }
}
