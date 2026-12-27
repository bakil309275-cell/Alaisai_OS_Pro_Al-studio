package io.github.bakil309275.alaisai.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "posts")
data class PostEntity(
    @PrimaryKey val id: Int,
    val scope: String,
    val ts: Long,
    val text: String,
    val link: String?,
    val mediaJson: String,
    val pin: Boolean,
    val official: Boolean,
    val authorId: Int,
    val authorName: String,
    val authorAvatarVersion: Long,
    val authorKind: String?,
    val scopesJson: String,
    val mine: Boolean,
    val commentsCount: Int,
    val hasVideo: Boolean,
    val cachedAt: Long,
)

@Entity(tableName = "feed_remote_keys")
data class FeedRemoteKeyEntity(
    @PrimaryKey val scope: String,
    /** Lowest unpinned post ID fetched so far — used as `before` cursor for `/v1/posts`. */
    val nextBeforeId: Int?,
    val endReached: Boolean,
    val updatedAt: Long,
)

@Entity(tableName = "post_reactions")
data class PostReactionEntity(
    @PrimaryKey val postId: Int,
    val likeCount: Int = 0,
    val loveCount: Int = 0,
    val clapCount: Int = 0,
    val wowCount: Int = 0,
    val prayCount: Int = 0,
    val myLike: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val totalCount: Int
        get() = likeCount + loveCount + clapCount + wowCount + prayCount
}

@Entity(tableName = "draft_posts")
data class DraftPostEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0L,
    val text: String,
    val targetScope: String,
    val localMediaUri: String?,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "outbox_actions")
data class OutboxActionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val kind: String,
    val payloadJson: String,
    val retryCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "installed_addons")
data class InstalledAddonEntity(
    @PrimaryKey val id: String,
    val title: String,
    val version: String,
    val category: String,
    val schemaJson: String,
    val sortOrder: Int = 0,
    val installedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "desktop_shortcuts")
data class DesktopShortcutEntity(
    @PrimaryKey val id: String,
    val name: String,
    val icon: String,
    val kind: String, // "native_notes" | "addon" | "url" | "builtin"
    val target: String = "",
    val version: String = "1.0.0",
    val description: String = "",
    val sha256: String = "",
    val sortOrder: Int = 0,
    val installedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "notes_items")
data class NoteItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val body: String,
    val pinned: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "local_logs")
data class LocalLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ts: Long = System.currentTimeMillis(),
    val level: String = "INFO", // INFO | WARN | ERROR
    val source: String = "app",
    val message: String,
)

@Entity(tableName = "cloud_sources")
data class CloudSourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val kind: String, // "local" | "alaisai_cloud" | "webdav" | "link"
    val url: String = "",
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

/**
 * Room metadata index for the app-private Vault replacing IndexedDB (`src/vault.js`).
 * Binary payloads live strictly inside `filesDir/vault/`; never stores raw user paths or secrets.
 */
@Entity(
    tableName = "vault_entries",
    indices = [Index(value = ["ns"])],
)
data class VaultEntryEntity(
    @PrimaryKey val id: String, // "$ns\u0001$entryKey"
    val ns: String,
    val entryKey: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sha256: String,
    val storageRelPath: String,
    val encryptedAtRest: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
)

/**
 * Room metadata registry for validated `.alaisai-addon.json` packages stored under app-private files.
 */
@Entity(tableName = "addon_packages")
data class AddonPackageMetaEntity(
    @PrimaryKey val addonId: String,
    val name: String,
    val icon: String,
    val version: String,
    val description: String = "",
    val author: String = "",
    val source: String = "local", // "catalog" | "import" | "local" | "repo"
    val fileCount: Int = 0,
    val totalChars: Int = 0,
    val sha256: String = "",
    val storageDirRelPath: String = "",
    val installedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

