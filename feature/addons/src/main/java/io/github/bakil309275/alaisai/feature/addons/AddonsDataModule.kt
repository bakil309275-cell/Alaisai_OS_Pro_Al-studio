package io.github.bakil309275.alaisai.feature.addons

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.bakil309275.alaisai.core.security.AesGcmVaultFileCipher
import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import io.github.bakil309275.alaisai.core.security.SecureSessionStore
import java.io.File
import java.security.MessageDigest
import javax.inject.Singleton

/**
 * Hilt DI module wiring Phase 7a private Vault storage inside `context.filesDir/vault/`
 * with the Room index (`RoomVaultIndexStore`) and a non-secret SHA-256 device binding derived
 * from [SecureSessionStore.getOrCreateDeviceId].
 *
 * Raw tokens, Owner keys, Cloud keys, and GitHub PATs are NEVER passed into Vault or SAF exports.
 */
@Module
@InstallIn(SingletonComponent::class)
object AddonsVaultProvidesModule {

    @Provides
    @Singleton
    fun provideVaultSecurityBridge(
        sessionStore: SecureSessionStore,
    ): VaultSecurityBridge = VaultSecurityBridge {
        val did = sessionStore.getOrCreateDeviceId()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("alaisai-vault-scope:$did".toByteArray(Charsets.UTF_8))
        AlaisaiCryptoEngine.toHex(digest)
    }

    @Provides
    @Singleton
    fun provideVaultStorageEngine(
        @ApplicationContext context: Context,
        indexStore: VaultIndexStore,
        securityBridge: VaultSecurityBridge,
        sessionStore: SecureSessionStore,
    ): VaultStorageEngine = VaultStorageEngine(
        vaultRootDir = File(context.filesDir, "vault"),
        indexStore = indexStore,
        securityBridge = securityBridge,
        fileCipherProvider = {
            sessionStore.getOrCreateVaultFileKeyHex()?.let { keyHex ->
                AesGcmVaultFileCipher.fromHex(keyHex)
            }
        },
    )
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AddonsVaultBindingsModule {

    @Binds
    @Singleton
    abstract fun bindVaultIndexStore(
        impl: RoomVaultIndexStore,
    ): VaultIndexStore
}
