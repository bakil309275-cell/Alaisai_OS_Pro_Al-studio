package io.github.bakil309275.alaisai.core.database.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import io.github.bakil309275.alaisai.core.database.entity.CloudSourceEntity
import io.github.bakil309275.alaisai.core.database.entity.DesktopShortcutEntity
import io.github.bakil309275.alaisai.core.database.entity.DraftPostEntity
import io.github.bakil309275.alaisai.core.database.entity.FeedRemoteKeyEntity
import io.github.bakil309275.alaisai.core.database.entity.InstalledAddonEntity
import io.github.bakil309275.alaisai.core.database.entity.LocalLogEntity
import io.github.bakil309275.alaisai.core.database.entity.NoteItemEntity
import io.github.bakil309275.alaisai.core.database.entity.OutboxActionEntity
import io.github.bakil309275.alaisai.core.database.entity.PostEntity
import io.github.bakil309275.alaisai.core.database.entity.AddonPackageMetaEntity
import io.github.bakil309275.alaisai.core.database.entity.PostReactionEntity
import io.github.bakil309275.alaisai.core.database.entity.VaultEntryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PostDao {
    @Query("SELECT * FROM posts WHERE scope = :scope ORDER BY pin DESC, id DESC")
    fun pagingSource(scope: String): PagingSource<Int, PostEntity>

    @Query("SELECT * FROM posts WHERE scope = :scope AND hasVideo = 1 ORDER BY pin DESC, id DESC")
    fun videoOnlyPagingSource(scope: String): PagingSource<Int, PostEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(posts: List<PostEntity>)

    @Query("DELETE FROM posts WHERE scope = :scope")
    suspend fun clearScope(scope: String)

    @Query("DELETE FROM posts WHERE id = :postId")
    suspend fun deleteById(postId: Int)
}

@Dao
interface FeedRemoteKeyDao {
    @Query("SELECT * FROM feed_remote_keys WHERE scope = :scope")
    suspend fun getKey(scope: String): FeedRemoteKeyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(key: FeedRemoteKeyEntity)

    @Query("DELETE FROM feed_remote_keys WHERE scope = :scope")
    suspend fun delete(scope: String)
}

@Dao
interface PostReactionDao {
    @Query("SELECT * FROM post_reactions WHERE postId IN (:postIds)")
    fun observeReactions(postIds: List<Int>): Flow<List<PostReactionEntity>>

    @Query("SELECT * FROM post_reactions")
    fun observeAll(): Flow<List<PostReactionEntity>>

    @Query("SELECT * FROM post_reactions WHERE postId = :postId")
    suspend fun getById(postId: Int): PostReactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<PostReactionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: PostReactionEntity)
}

@Dao
interface DraftAndOutboxDao {
    @Query("SELECT * FROM draft_posts ORDER BY createdAt DESC")
    fun observeDrafts(): Flow<List<DraftPostEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDraft(draft: DraftPostEntity): Long

    @Query("DELETE FROM draft_posts WHERE localId = :localId")
    suspend fun deleteDraft(localId: Long)

    @Query("SELECT * FROM outbox_actions ORDER BY createdAt ASC")
    suspend fun getPendingOutbox(): List<OutboxActionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueAction(action: OutboxActionEntity): Long

    @Query("DELETE FROM outbox_actions WHERE id = :id")
    suspend fun deleteOutboxAction(id: Long)
}

@Dao
interface AddonDao {
    @Query("SELECT * FROM installed_addons ORDER BY sortOrder ASC, installedAt DESC")
    fun observeAll(): Flow<List<InstalledAddonEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(addon: InstalledAddonEntity)
}

@Dao
interface DesktopDao {
    @Query("SELECT * FROM desktop_shortcuts ORDER BY sortOrder ASC, installedAt ASC")
    fun observeAll(): Flow<List<DesktopShortcutEntity>>

    @Query("SELECT * FROM desktop_shortcuts ORDER BY sortOrder ASC, installedAt ASC")
    suspend fun getAll(): List<DesktopShortcutEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: DesktopShortcutEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<DesktopShortcutEntity>)

    @Query("DELETE FROM desktop_shortcuts WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM desktop_shortcuts")
    suspend fun count(): Int
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes_items ORDER BY pinned DESC, updatedAt DESC")
    fun observeAll(): Flow<List<NoteItemEntity>>

    @Query("SELECT * FROM notes_items ORDER BY pinned DESC, updatedAt DESC")
    suspend fun getAll(): List<NoteItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: NoteItemEntity): Long

    @Query("DELETE FROM notes_items WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface LocalLogDao {
    @Query("SELECT * FROM local_logs ORDER BY ts DESC LIMIT 200")
    fun observeAll(): Flow<List<LocalLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: LocalLogEntity)

    @Query("DELETE FROM local_logs")
    suspend fun clearAll()
}

@Dao
interface CloudSourceDao {
    @Query("SELECT * FROM cloud_sources ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<CloudSourceEntity>>

    @Query("SELECT * FROM cloud_sources ORDER BY createdAt ASC")
    suspend fun getAll(): List<CloudSourceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CloudSourceEntity): Long

    @Query("DELETE FROM cloud_sources WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface VaultDao {
    @Query("SELECT * FROM vault_entries WHERE ns = :ns ORDER BY updatedAt DESC")
    fun observeByNamespace(ns: String): Flow<List<VaultEntryEntity>>

    @Query("SELECT * FROM vault_entries WHERE ns = :ns ORDER BY updatedAt DESC")
    suspend fun listByNamespace(ns: String): List<VaultEntryEntity>

    @Query("SELECT * FROM vault_entries WHERE id = :id")
    suspend fun getById(id: String): VaultEntryEntity?

    @Query("SELECT * FROM vault_entries WHERE ns = :ns AND entryKey = :entryKey")
    suspend fun getByNsAndKey(ns: String, entryKey: String): VaultEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: VaultEntryEntity)

    @Query("DELETE FROM vault_entries WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM vault_entries WHERE ns = :ns")
    suspend fun deleteByNamespace(ns: String)

    @Query("SELECT COUNT(*) FROM vault_entries WHERE ns = :ns")
    suspend fun countByNamespace(ns: String): Int

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM vault_entries WHERE ns = :ns")
    suspend fun usageBytesByNamespace(ns: String): Long
}

@Dao
interface AddonPackageMetaDao {
    @Query("SELECT * FROM addon_packages ORDER BY installedAt DESC")
    fun observeAll(): Flow<List<AddonPackageMetaEntity>>

    @Query("SELECT * FROM addon_packages WHERE addonId = :addonId")
    suspend fun getById(addonId: String): AddonPackageMetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(meta: AddonPackageMetaEntity)

    @Query("DELETE FROM addon_packages WHERE addonId = :addonId")
    suspend fun deleteById(addonId: String)
}

