package io.github.bakil309275.alaisai.update

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import io.github.bakil309275.alaisai.BuildConfig
import io.github.bakil309275.alaisai.core.network.SharedOkHttpPool
import io.github.bakil309275.alaisai.core.security.update.NativeUpdateLifecycleService
import io.github.bakil309275.alaisai.core.security.update.NativeUpdateResult
import io.github.bakil309275.alaisai.core.security.update.TrustedUpdateOrigins
import io.github.bakil309275.alaisai.core.security.update.UpdateCheckOutcome
import io.github.bakil309275.alaisai.core.security.update.UpdateGuardStore
import io.github.bakil309275.alaisai.core.security.update.UpdateManifestFetcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.net.UnknownHostException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Android lifecycle coordinator connecting [NativeUpdateLifecycleService] to:
 * - [SharedOkHttpPool] (HTTPS-only, zero redirects to untrusted origins, bounded manifest read)
 * - [UpdateGuardStore] (`filesDir/update_guard.json`)
 * - System browser / Android installer handoff ONLY after explicit user consent.
 */
class NativeUpdateCoordinator(
    private val context: Context,
) {
    private val guardStore = UpdateGuardStore(File(context.filesDir, "update_guard.json"))
    private val httpClient = SharedOkHttpPool.newCleanBuilder(
        connectTimeoutSeconds = 10L,
        readTimeoutSeconds = 15L,
        writeTimeoutSeconds = 15L,
    ).build()

    private val fetcher = object : UpdateManifestFetcher {
        override suspend fun fetchUtf8(url: String, maxBytes: Int): ByteArray {
            if (!TrustedUpdateOrigins.isTrustedHttpsUrl(url)) {
                throw SecurityException("untrusted_update_origin")
            }
            val request = Request.Builder()
                .url(url)
                .get()
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache")
                .build()

            return suspendCancellableCoroutine { cont ->
                val call = httpClient.newCall(request)
                cont.invokeOnCancellation { call.cancel() }
                call.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (!cont.isActive) return
                        val mapped = if (e is UnknownHostException) IOException("offline", e) else e
                        cont.resumeWithException(mapped)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        response.use { res ->
                            if (!cont.isActive) return
                            if (!res.isSuccessful) {
                                cont.resumeWithException(IOException("http_${res.code}"))
                                return
                            }
                            val body = res.body ?: run {
                                cont.resume(ByteArray(0))
                                return
                            }
                            try {
                                val bytes = body.byteStream().use { input ->
                                    SharedOkHttpPool.readBoundedBytes(input, maxBytes)
                                }
                                cont.resume(bytes)
                            } catch (e: IOException) {
                                cont.resumeWithException(e)
                            }
                        }
                    }
                })
            }
        }
    }

    private val service = NativeUpdateLifecycleService(
        guardStore = guardStore,
        fetcher = fetcher,
    )

    fun onAppStart(): NativeUpdateResult? = service.onAppStart()

    fun markUiRenderedSafe(elapsedSinceStartMs: Long, uiAnchorVisible: Boolean) {
        service.markUiRenderedSafe(elapsedSinceStartMs, uiAnchorVisible)
    }

    suspend fun checkForUpdates(manual: Boolean): UpdateCheckOutcome = withContext(Dispatchers.IO) {
        service.checkForUpdates(
            installedVersionName = BuildConfig.VERSION_NAME,
            installedVersionCode = BuildConfig.VERSION_CODE,
            isOnline = isNetworkAvailable(),
            manual = manual,
        )
    }

    /**
     * Opens the verified HTTPS release page in the system browser/installer ONLY after explicit user consent.
     * Never performs silent installation or bypasses Android's package installer prompt.
     */
    fun openVerifiedReleaseWithConsent(releaseUrl: String): Boolean {
        if (!TrustedUpdateOrigins.isTrustedHttpsUrl(releaseUrl)) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(releaseUrl.trim())).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun isNetworkAvailable(): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return@runCatching false
        val network = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(false)
}
