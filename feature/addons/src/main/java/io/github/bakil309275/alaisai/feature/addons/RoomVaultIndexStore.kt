package io.github.bakil309275.alaisai.feature.addons

import io.github.bakil309275.alaisai.core.database.dao.VaultDao
import io.github.bakil309275.alaisai.core.database.entity.VaultEntryEntity
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Room-backed implementation of [VaultIndexStore] persisting metadata in `vault_entries`.
 */
@Singleton
class RoomVaultIndexStore @Inject constructor(
    private val vaultDao: VaultDao,
) : VaultIndexStore {

    override suspend fun list(ns: String): List<VaultRecord> =
        vaultDao.listByNamespace(ns).map { it.toRecord() }

    override suspend fun get(ns: String, key: String): VaultRecord? =
        vaultDao.getByNsAndKey(ns, key)?.toRecord()

    override suspend fun upsert(record: VaultRecord) {
        vaultDao.upsert(record.toEntity())
    }

    override suspend fun delete(ns: String, key: String) {
        vaultDao.deleteById(VaultRecord.composeId(ns, key))
    }

    override suspend fun clear(ns: String) {
        vaultDao.deleteByNamespace(ns)
    }

    override suspend fun usage(ns: String): VaultUsage =
        VaultUsage(
            count = vaultDao.countByNamespace(ns),
            totalBytes = vaultDao.usageBytesByNamespace(ns),
        )
}

fun VaultEntryEntity.toRecord(): VaultRecord = VaultRecord(
    id = id,
    ns = ns,
    key = entryKey,
    name = displayName,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    sha256 = sha256,
    storageRelPath = storageRelPath,
    encryptedAtRest = encryptedAtRest,
    updatedAt = updatedAt,
)

fun VaultRecord.toEntity(): VaultEntryEntity = VaultEntryEntity(
    id = id,
    ns = ns,
    entryKey = key,
    displayName = name,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    sha256 = sha256,
    storageRelPath = storageRelPath,
    encryptedAtRest = encryptedAtRest,
    updatedAt = updatedAt,
)
