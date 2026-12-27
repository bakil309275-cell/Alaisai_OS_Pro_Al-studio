package io.github.bakil309275.alaisai.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import io.github.bakil309275.alaisai.core.database.dao.AddonDao
import io.github.bakil309275.alaisai.core.database.dao.CloudSourceDao
import io.github.bakil309275.alaisai.core.database.dao.DesktopDao
import io.github.bakil309275.alaisai.core.database.dao.DraftAndOutboxDao
import io.github.bakil309275.alaisai.core.database.dao.FeedRemoteKeyDao
import io.github.bakil309275.alaisai.core.database.dao.LocalLogDao
import io.github.bakil309275.alaisai.core.database.dao.NoteDao
import io.github.bakil309275.alaisai.core.database.dao.PostDao
import io.github.bakil309275.alaisai.core.database.dao.AddonPackageMetaDao
import io.github.bakil309275.alaisai.core.database.dao.PostReactionDao
import io.github.bakil309275.alaisai.core.database.dao.VaultDao
import io.github.bakil309275.alaisai.core.database.entity.AddonPackageMetaEntity
import io.github.bakil309275.alaisai.core.database.entity.CloudSourceEntity
import io.github.bakil309275.alaisai.core.database.entity.DesktopShortcutEntity
import io.github.bakil309275.alaisai.core.database.entity.DraftPostEntity
import io.github.bakil309275.alaisai.core.database.entity.FeedRemoteKeyEntity
import io.github.bakil309275.alaisai.core.database.entity.InstalledAddonEntity
import io.github.bakil309275.alaisai.core.database.entity.LocalLogEntity
import io.github.bakil309275.alaisai.core.database.entity.NoteItemEntity
import io.github.bakil309275.alaisai.core.database.entity.OutboxActionEntity
import io.github.bakil309275.alaisai.core.database.entity.PostEntity
import io.github.bakil309275.alaisai.core.database.entity.PostReactionEntity
import io.github.bakil309275.alaisai.core.database.entity.VaultEntryEntity

@Database(
    entities = [
        PostEntity::class,
        FeedRemoteKeyEntity::class,
        PostReactionEntity::class,
        DraftPostEntity::class,
        OutboxActionEntity::class,
        InstalledAddonEntity::class,
        DesktopShortcutEntity::class,
        NoteItemEntity::class,
        LocalLogEntity::class,
        CloudSourceEntity::class,
        VaultEntryEntity::class,
        AddonPackageMetaEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class AlaisaiDatabase : RoomDatabase() {
    abstract fun postDao(): PostDao
    abstract fun feedRemoteKeyDao(): FeedRemoteKeyDao
    abstract fun postReactionDao(): PostReactionDao
    abstract fun draftAndOutboxDao(): DraftAndOutboxDao
    abstract fun addonDao(): AddonDao
    abstract fun desktopDao(): DesktopDao
    abstract fun noteDao(): NoteDao
    abstract fun localLogDao(): LocalLogDao
    abstract fun cloudSourceDao(): CloudSourceDao
    abstract fun vaultDao(): VaultDao
    abstract fun addonPackageMetaDao(): AddonPackageMetaDao
}
