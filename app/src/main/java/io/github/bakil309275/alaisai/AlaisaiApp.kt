package io.github.bakil309275.alaisai

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import dagger.hilt.android.HiltAndroidApp
import io.github.bakil309275.alaisai.core.security.SecureSessionStore
import io.github.bakil309275.alaisai.fcm.FcmChannels
import io.github.bakil309275.alaisai.feature.sync.EncryptedGitHubSyncEngine
import io.github.bakil309275.alaisai.feature.sync.GitHubSyncConfig
import io.github.bakil309275.alaisai.feature.sync.OkHttpGitHubHttpTransport
import io.github.bakil309275.alaisai.feature.sync.SyncConfigHelper
import io.github.bakil309275.alaisai.feature.sync.SyncException
import io.github.bakil309275.alaisai.feature.sync.work.SyncWorkExecutionResult
import io.github.bakil309275.alaisai.feature.sync.work.SyncWorkExecutor
import io.github.bakil309275.alaisai.feature.sync.work.SyncWorkerBridge
import java.io.File
import javax.inject.Inject

@HiltAndroidApp
class AlaisaiApp : Application() {

    @Inject
    lateinit var sessionStore: SecureSessionStore

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        registerBackgroundSyncExecutor()
    }

    /**
     * Registers a zero-knowledge background check executor for [SyncBackgroundWorker].
     * Never stores the encryption passphrase on disk; checks remote repo/branch availability
     * and remote snapshot SHA cleanly using the hardware-encrypted GitHub PAT.
     */
    private fun registerBackgroundSyncExecutor() {
        val syncMetaFile = File(filesDir, "sync_state.json")
        SyncWorkerBridge.executor = object : SyncWorkExecutor {
            override suspend fun runSync(): SyncWorkExecutionResult {
                val meta = SyncConfigHelper.loadSyncMeta(syncMetaFile)
                if (!meta.autoSyncEnabled) {
                    return SyncWorkExecutionResult.PermanentFailure("disabled")
                }
                val pat = sessionStore.getGithubPat()?.takeIf { it.isNotBlank() }
                    ?: return SyncWorkExecutionResult.PermanentFailure("locked")
                val ownerRepo = SyncConfigHelper.parseOwnerRepo(sessionStore.getSyncRepo())
                    ?: return SyncWorkExecutionResult.PermanentFailure("repo")
                val config = GitHubSyncConfig(
                    owner = ownerRepo.first,
                    repo = ownerRepo.second,
                    branch = sessionStore.getSyncBranch(),
                    path = SyncConfigHelper.DEFAULT_SYNC_FILE_PATH,
                    autoSync = true,
                    lastSha = meta.lastSha,
                    lastSyncMs = meta.lastSyncMs,
                    lastFingerprint = meta.lastFingerprint,
                )
                return try {
                    val engine = EncryptedGitHubSyncEngine(OkHttpGitHubHttpTransport())
                    engine.fetchRemoteFile(config, pat)
                    SyncWorkExecutionResult.Success
                } catch (e: SyncException) {
                    when (e.code) {
                        "offline", "rate", "http" -> SyncWorkExecutionResult.TransientFailure(e.code)
                        else -> SyncWorkExecutionResult.PermanentFailure(e.code)
                    }
                } catch (_: Throwable) {
                    SyncWorkExecutionResult.TransientFailure("offline")
                }
            }
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channels = listOf(
            NotificationChannel(
                FcmChannels.GENERAL,
                "إشعارات عامة",
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
            NotificationChannel(
                FcmChannels.TRANSFERS,
                "التحويلات الواردة",
                NotificationManager.IMPORTANCE_HIGH,
            ),
            NotificationChannel(
                FcmChannels.REQUESTS,
                "قبول/رفض الطلبات",
                NotificationManager.IMPORTANCE_HIGH,
            ),
            NotificationChannel(
                FcmChannels.PURCHASES,
                "طلبات الشراء والاشتراك",
                NotificationManager.IMPORTANCE_HIGH,
            ),
            NotificationChannel(
                FcmChannels.WITHDRAWALS,
                "طلبات السحب",
                NotificationManager.IMPORTANCE_HIGH,
            ),
            NotificationChannel(
                FcmChannels.AGENCY,
                "طلبات الوكالة",
                NotificationManager.IMPORTANCE_HIGH,
            ),
            NotificationChannel(
                FcmChannels.OWNER_ALERT,
                "تنبيهات أمان المالك",
                NotificationManager.IMPORTANCE_HIGH,
            ),
        )
        manager.createNotificationChannels(channels)
    }
}
