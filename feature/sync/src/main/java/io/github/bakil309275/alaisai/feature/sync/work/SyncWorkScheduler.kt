package io.github.bakil309275.alaisai.feature.sync.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Pure-JVM execution result returned by [SyncWorkExecutor] inside [SyncBackgroundWorker].
 */
sealed interface SyncWorkExecutionResult {
    data object Success : SyncWorkExecutionResult
    data class TransientFailure(val errorCode: String) : SyncWorkExecutionResult
    data class PermanentFailure(val errorCode: String) : SyncWorkExecutionResult
}

interface SyncWorkExecutor {
    suspend fun runSync(): SyncWorkExecutionResult
}

/**
 * Pure-JVM retry/interval policy helpers tested directly without Android instrumentation.
 */
object SyncWorkPolicy {
    const val MIN_PERIODIC_INTERVAL_MINUTES = 15L
    const val DEFAULT_PERIODIC_INTERVAL_MINUTES = 60L
    const val MAX_RETRY_ATTEMPTS = 3
    const val BACKOFF_SECONDS = 30L
    const val UNIQUE_PERIODIC_WORK_NAME = "alaisai_cloud_periodic_sync"
    const val UNIQUE_ONETIME_WORK_NAME = "alaisai_cloud_onetime_sync"

    private val TRANSIENT_ERROR_CODES = setOf("offline", "rate", "http")

    fun normalizeIntervalMinutes(requestedMinutes: Long): Long =
        requestedMinutes.coerceAtLeast(MIN_PERIODIC_INTERVAL_MINUTES)

    fun shouldRetry(errorCode: String, runAttemptCount: Int): Boolean =
        runAttemptCount < MAX_RETRY_ATTEMPTS && errorCode in TRANSIENT_ERROR_CODES
}

/**
 * Registry hook supplying the host app's [SyncWorkExecutor] without requiring Hilt WorkerFactory
 * boilerplate in library tests.
 */
object SyncWorkerBridge {
    @Volatile
    var executor: SyncWorkExecutor? = null
}

/**
 * Background [CoroutineWorker] running cloud synchronization strictly off the main thread
 * (`Dispatchers.IO`) with bounded exponential retry for transient failures.
 */
class SyncBackgroundWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val executor = SyncWorkerBridge.executor ?: return@withContext Result.failure()
        try {
            when (val outcome = executor.runSync()) {
                is SyncWorkExecutionResult.Success -> Result.success()
                is SyncWorkExecutionResult.TransientFailure -> {
                    if (SyncWorkPolicy.shouldRetry(outcome.errorCode, runAttemptCount)) {
                        Result.retry()
                    } else {
                        Result.failure()
                    }
                }
                is SyncWorkExecutionResult.PermanentFailure -> Result.failure()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            if (runAttemptCount < SyncWorkPolicy.MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
        }
    }
}

interface SyncWorkScheduler {
    fun schedulePeriodicSync(
        intervalMinutes: Long = SyncWorkPolicy.DEFAULT_PERIODIC_INTERVAL_MINUTES,
        requireUnmetered: Boolean = false,
    )

    fun enqueueOneTimeSync(requireUnmetered: Boolean = false)
    fun cancelAllSync()
}

/**
 * Production [WorkManager] scheduler enforcing network connectivity constraints,
 * exponential backoff, and battery-friendly periodic intervals (`>= 15 min`).
 */
class WorkManagerSyncScheduler(
    private val context: Context,
) : SyncWorkScheduler {

    override fun schedulePeriodicSync(
        intervalMinutes: Long,
        requireUnmetered: Boolean,
    ) {
        val safeMinutes = SyncWorkPolicy.normalizeIntervalMinutes(intervalMinutes)
        val request = PeriodicWorkRequestBuilder<SyncBackgroundWorker>(safeMinutes, TimeUnit.MINUTES)
            .setConstraints(buildConstraints(requireUnmetered))
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                SyncWorkPolicy.BACKOFF_SECONDS,
                TimeUnit.SECONDS,
            )
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            SyncWorkPolicy.UNIQUE_PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    override fun enqueueOneTimeSync(requireUnmetered: Boolean) {
        val request = OneTimeWorkRequestBuilder<SyncBackgroundWorker>()
            .setConstraints(buildConstraints(requireUnmetered))
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                SyncWorkPolicy.BACKOFF_SECONDS,
                TimeUnit.SECONDS,
            )
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            SyncWorkPolicy.UNIQUE_ONETIME_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    override fun cancelAllSync() {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(SyncWorkPolicy.UNIQUE_PERIODIC_WORK_NAME)
        wm.cancelUniqueWork(SyncWorkPolicy.UNIQUE_ONETIME_WORK_NAME)
    }

    private fun buildConstraints(requireUnmetered: Boolean): Constraints =
        Constraints.Builder()
            .setRequiredNetworkType(
                if (requireUnmetered) NetworkType.UNMETERED else NetworkType.CONNECTED,
            )
            .setRequiresBatteryNotLow(true)
            .build()
}
