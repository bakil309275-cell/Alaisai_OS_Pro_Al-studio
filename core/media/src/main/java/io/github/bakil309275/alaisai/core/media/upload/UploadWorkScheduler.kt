package io.github.bakil309275.alaisai.core.media.upload

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

sealed interface UploadWorkOutcome {
    data class Success(val remoteFileId: String) : UploadWorkOutcome
    data class TransientFailure(val errorCode: String) : UploadWorkOutcome
    data class PermanentFailure(val errorCode: String) : UploadWorkOutcome
}

interface UploadWorkExecutor {
    suspend fun executeUpload(localId: String): UploadWorkOutcome
}

/**
 * Pure-JVM retry policy for background resumable media uploads.
 */
object UploadWorkPolicy {
    const val KEY_LOCAL_UPLOAD_ID = "local_upload_id"
    const val MAX_RETRY_ATTEMPTS = 5
    const val BACKOFF_SECONDS = 20L
    const val WORK_NAME_PREFIX = "alaisai_media_upload_"

    fun uniqueWorkName(localId: String): String = "$WORK_NAME_PREFIX$localId"

    fun shouldRetry(errorCode: String, runAttemptCount: Int): Boolean =
        runAttemptCount < MAX_RETRY_ATTEMPTS && ResumableUploadEngine.isTransient(errorCode)
}

object UploadWorkerBridge {
    @Volatile
    var executor: UploadWorkExecutor? = null
}

/**
 * Background [CoroutineWorker] driving resumable chunked uploads off the main thread
 * (`Dispatchers.IO`) with bounded exponential backoff.
 */
class ResumableUploadWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val localId = inputData.getString(UploadWorkPolicy.KEY_LOCAL_UPLOAD_ID)
            ?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure()
        val executor = UploadWorkerBridge.executor ?: return@withContext Result.failure()
        try {
            when (val outcome = executor.executeUpload(localId)) {
                is UploadWorkOutcome.Success -> Result.success()
                is UploadWorkOutcome.TransientFailure -> {
                    if (UploadWorkPolicy.shouldRetry(outcome.errorCode, runAttemptCount)) {
                        Result.retry()
                    } else {
                        Result.failure()
                    }
                }
                is UploadWorkOutcome.PermanentFailure -> Result.failure()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            if (runAttemptCount < UploadWorkPolicy.MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
        }
    }
}

interface MediaUploadScheduler {
    fun enqueueUpload(localId: String, requireUnmetered: Boolean = false)
    fun cancelUpload(localId: String)
}

class WorkManagerUploadScheduler(
    private val context: Context,
) : MediaUploadScheduler {

    override fun enqueueUpload(localId: String, requireUnmetered: Boolean) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(
                if (requireUnmetered) NetworkType.UNMETERED else NetworkType.CONNECTED,
            )
            .build()

        val request = OneTimeWorkRequestBuilder<ResumableUploadWorker>()
            .setInputData(
                Data.Builder()
                    .putString(UploadWorkPolicy.KEY_LOCAL_UPLOAD_ID, localId)
                    .build(),
            )
            .setConstraints(constraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                UploadWorkPolicy.BACKOFF_SECONDS,
                TimeUnit.SECONDS,
            )
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            UploadWorkPolicy.uniqueWorkName(localId),
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    override fun cancelUpload(localId: String) {
        WorkManager.getInstance(context).cancelUniqueWork(UploadWorkPolicy.uniqueWorkName(localId))
    }
}
