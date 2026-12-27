package io.github.bakil309275.alaisai.core.network.api

import kotlinx.serialization.Serializable
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PUT
import retrofit2.http.Path

@Serializable
data class CloudSyncFileDto(
    val key: String = "",
    val size: Long = 0L,
    val updated: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class CloudSyncUsageDto(
    val usedBytes: Long = 0L,
    val quotaBytes: Long? = null,
)

@Serializable
data class CloudSyncListResponse(
    val items: List<CloudSyncFileDto> = emptyList(),
    val files: List<CloudSyncFileDto> = emptyList(),
    val objects: List<CloudSyncFileDto> = emptyList(),
    val usage: CloudSyncUsageDto? = null,
) {
    val allEntries: List<CloudSyncFileDto>
        get() = (items + files + objects).distinctBy { it.key }.filter { it.key.isNotBlank() }
}

/**
 * Alaisai Cloud client matching `src/cloud.js` (`https://alaisai-cloud.bakil309275.workers.dev/api/`).
 * Requires an `alc_` key passed explicitly as `Authorization: Bearer <key>`.
 */
interface AlaisaiCloudApi {

    @GET("auth/me")
    suspend fun checkAccount(@Header("Authorization") bearer: String): ResponseBody

    @GET("sync")
    suspend fun listSync(@Header("Authorization") bearer: String): ResponseBody

    @PUT("sync/{key}")
    suspend fun putSync(
        @Header("Authorization") bearer: String,
        @Path(value = "key", encoded = true) key: String,
        @Body body: RequestBody,
    ): ResponseBody

    @GET("sync/{key}")
    suspend fun getSync(
        @Header("Authorization") bearer: String,
        @Path(value = "key", encoded = true) key: String,
    ): ResponseBody

    @DELETE("sync/{key}")
    suspend fun deleteSync(
        @Header("Authorization") bearer: String,
        @Path(value = "key", encoded = true) key: String,
    ): ResponseBody
}
