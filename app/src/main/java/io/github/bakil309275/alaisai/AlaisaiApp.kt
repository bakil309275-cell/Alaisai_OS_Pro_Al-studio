package io.github.bakil309275.alaisai

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import dagger.hilt.android.HiltAndroidApp
import io.github.bakil309275.alaisai.core.security.SecureSessionStore
import io.github.bakil309275.alaisai.fcm.AlaisaiFirebaseMessagingService
import io.github.bakil309275.alaisai.fcm.FcmChannels
import io.github.bakil309275.alaisai.feature.sync.EncryptedGitHubSyncEngine
import io.github.bakil309275.alaisai.feature.sync.GitHubSyncConfig
import io.github.bakil309275.alaisai.feature.sync.OkHttpGitHubHttpTransport
import io.github.bakil309275.alaisai.feature.sync.SyncConfigHelper
import io.github.bakil309275.alaisai.feature.sync.work.BackgroundSyncCoordinator
import io.github.bakil309275.alaisai.feature.sync.work.SyncWorkExecutionResult
import io.github.bakil309275.alaisai.feature.sync.work.SyncWorkExecutor
import io.github.bakil309275.alaisai.feature.sync.work.SyncWorkerBridge
import io.github.bakil309275.alaisai.update.NativeUpdateCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltAndroidApp
class AlaisaiApp : Application() {

    @Inject
    lateinit var sessionStore: SecureSessionStore

    lateinit var updateCoordinator: NativeUpdateCoordinator
        private set

    @Volatile
    var lastBootGuardRollbackNotice: String? = null
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        updateCoordinator = NativeUpdateCoordinator(this)
        val bootEvent = runCatching { updateCoordinator.onAppStart() }.getOrNull()
        if (bootEvent != null) {
            lastBootGuardRollbackNotice = "تم التراجع الآمن إلى النسخة الأساسية بعد تعثّر بدء تشغيل التحديث السابق."
        }
        appScope.launch {
            sessionStore.preloadAsync()
        }
        registerBackgroundSyncExecutor()
    }

    /**
     * Registers a zero-knowledge background check executor for [SyncBackgroundWorker].
     * Never stores the encryption passphrase on disk and never overwrites local data;
     * detects remote SHA changes and conflicts via [BackgroundSyncCoordinator].
     */
    private fun registerBackgroundSyncExecutor() {
        val syncMetaFile = File(filesDir, "sync_state.json")
        SyncWorkerBridge.executor = object : SyncWorkExecutor {
            override suspend fun runSync(): SyncWorkExecutionResult {
                sessionStore.awaitHydrated()
                val pat = sessionStore.getGithubPat()?.takeIf { it.isNotBlank() }
                val ownerRepo = SyncConfigHelper.parseOwnerRepo(sessionStore.getSyncRepo())
                val decision = BackgroundSyncCoordinator.runCheckAndPersist(
                    syncMetaFile = syncMetaFile,
                    hasCredentialsAndRepo = pat != null && ownerRepo != null,
                    fetchRemoteSha = {
                        val safePat = pat ?: return@runCheckAndPersist null
                        val safeRepo = ownerRepo ?: return@runCheckAndPersist null
                        val meta = SyncConfigHelper.loadSyncMeta(syncMetaFile)
                        val config = GitHubSyncConfig(
                            owner = safeRepo.first,
                            repo = safeRepo.second,
                            branch = sessionStore.getSyncBranch(),
                            path = SyncConfigHelper.DEFAULT_SYNC_FILE_PATH,
                            autoSync = true,
                            lastSha = meta.lastSha,
                            lastSyncMs = meta.lastSyncMs,
                            lastFingerprint = meta.lastFingerprint,
                        )
                        val engine = EncryptedGitHubSyncEngine(OkHttpGitHubHttpTransport())
                        engine.fetchRemoteFile(config, safePat)?.sha
                    },
                )
                decision.userNotice?.let { notice ->
                    AlaisaiFirebaseMessagingService.showSyncNoticeNotification(this@AlaisaiApp, notice)
                }
                return decision.workResult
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
