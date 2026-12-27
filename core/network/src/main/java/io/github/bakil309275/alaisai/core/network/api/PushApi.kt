package io.github.bakil309275.alaisai.core.network.api

import io.github.bakil309275.alaisai.core.network.model.EcoPushStatusResponse
import io.github.bakil309275.alaisai.core.network.model.OkResponse
import io.github.bakil309275.alaisai.core.network.model.PushTokenRequest
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST

/**
 * Retrofit contract bound literally to `push.js` (v2.30.0):
 * - `POST /v1/push/register` (user or guest; optional Bearer attaches `uid`)
 * - `POST /v1/push/owner`    (OwnerBearer required)
 * - `POST /v1/push/off`      (removes token from `push_tok`)
 * - `GET  /v1/push/status`   (OwnerBearer required; returns `{ configured, owner, users }`)
 */
interface PushApi {

    @POST("v1/push/register")
    suspend fun registerDevice(@Body body: PushTokenRequest): OkResponse

    @POST("v1/push/owner")
    suspend fun registerOwner(
        @Header("Authorization") ownerBearer: String,
        @Body body: PushTokenRequest,
    ): OkResponse

    @POST("v1/push/off")
    suspend fun unregister(@Body body: PushTokenRequest): OkResponse

    @GET("v1/push/status")
    suspend fun status(@Header("Authorization") ownerBearer: String): EcoPushStatusResponse
}
