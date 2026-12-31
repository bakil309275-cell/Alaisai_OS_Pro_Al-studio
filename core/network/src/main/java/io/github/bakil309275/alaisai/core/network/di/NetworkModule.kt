package io.github.bakil309275.alaisai.core.network.di

import retrofit2.converter.kotlinx.serialization.asConverterFactory
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.bakil309275.alaisai.core.network.ServerEndpoints
import io.github.bakil309275.alaisai.core.network.SharedOkHttpPool
import io.github.bakil309275.alaisai.core.network.api.AlaisaiApi
import io.github.bakil309275.alaisai.core.network.api.AlaisaiCloudApi
import io.github.bakil309275.alaisai.core.network.api.EcoApi
import io.github.bakil309275.alaisai.core.network.api.PushApi
import io.github.bakil309275.alaisai.core.network.fcm.FcmTokenRegistrar
import io.github.bakil309275.alaisai.core.network.fcm.WorkerFcmTokenRegistrar
import io.github.bakil309275.alaisai.core.network.interceptor.AuthHeaderInterceptor
import io.github.bakil309275.alaisai.core.network.interceptor.RelayFailoverInterceptor
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        authHeaderInterceptor: AuthHeaderInterceptor,
        relayFailoverInterceptor: RelayFailoverInterceptor,
    ): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            redactHeader("Authorization")
            redactHeader("Cookie")
            redactHeader("Set-Cookie")
            redactHeader("X-Owner-Key")
            redactHeader("X-Cloud-Key")
            // Keep NONE by default to prevent leaking tokens, keys, or query credentials into logs.
            level = HttpLoggingInterceptor.Level.NONE
        }
        return SharedOkHttpPool.newCleanBuilder(
            connectTimeoutSeconds = 15L,
            readTimeoutSeconds = 25L,
            writeTimeoutSeconds = 30L,
        )
            .addInterceptor(authHeaderInterceptor)
            .addInterceptor(relayFailoverInterceptor)
            .addInterceptor(logging)
            .retryOnConnectionFailure(true)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(
        okHttpClient: OkHttpClient,
        json: Json,
    ): Retrofit {
        val contentType = "application/json".toMediaType()
        return Retrofit.Builder()
            .baseUrl(ServerEndpoints.PRIMARY_API)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
    }

    @Provides
    @Singleton
    fun provideAlaisaiApi(retrofit: Retrofit): AlaisaiApi =
        retrofit.create(AlaisaiApi::class.java)

    @Provides
    @Singleton
    fun provideEcoApi(retrofit: Retrofit): EcoApi =
        retrofit.create(EcoApi::class.java)

    @Provides
    @Singleton
    fun providePushApi(retrofit: Retrofit): PushApi =
        retrofit.create(PushApi::class.java)

    @Provides
    @Singleton
    fun provideAlaisaiCloudApi(json: Json): AlaisaiCloudApi {
        val cleanClient = SharedOkHttpPool.newCleanBuilder(
            connectTimeoutSeconds = 15L,
            readTimeoutSeconds = 25L,
            writeTimeoutSeconds = 30L,
        ).build()
        return Retrofit.Builder()
            .baseUrl(ServerEndpoints.ALAISAI_CLOUD_API)
            .client(cleanClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(AlaisaiCloudApi::class.java)
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class FcmBindingModule {

    @Binds
    @Singleton
    abstract fun bindFcmTokenRegistrar(
        impl: WorkerFcmTokenRegistrar,
    ): FcmTokenRegistrar
}
