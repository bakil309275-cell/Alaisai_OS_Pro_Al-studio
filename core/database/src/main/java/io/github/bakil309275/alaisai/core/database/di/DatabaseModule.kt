package io.github.bakil309275.alaisai.core.database.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.bakil309275.alaisai.core.database.AlaisaiDatabase
import io.github.bakil309275.alaisai.core.database.dao.AddonDao
import io.github.bakil309275.alaisai.core.database.dao.AddonPackageMetaDao
import io.github.bakil309275.alaisai.core.database.dao.CloudSourceDao
import io.github.bakil309275.alaisai.core.database.dao.DesktopDao
import io.github.bakil309275.alaisai.core.database.dao.DraftAndOutboxDao
import io.github.bakil309275.alaisai.core.database.dao.FeedRemoteKeyDao
import io.github.bakil309275.alaisai.core.database.dao.LocalLogDao
import io.github.bakil309275.alaisai.core.database.dao.NoteDao
import io.github.bakil309275.alaisai.core.database.dao.PostDao
import io.github.bakil309275.alaisai.core.database.dao.PostReactionDao
import io.github.bakil309275.alaisai.core.database.dao.VaultDao
import javax.inject.Singleton

private object Migration2To3 : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `vault_entries` (
                `id` TEXT NOT NULL,
                `ns` TEXT NOT NULL,
                `entryKey` TEXT NOT NULL,
                `displayName` TEXT NOT NULL,
                `mimeType` TEXT NOT NULL,
                `sizeBytes` INTEGER NOT NULL,
                `sha256` TEXT NOT NULL,
                `storageRelPath` TEXT NOT NULL,
                `encryptedAtRest` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_vault_entries_ns` ON `vault_entries` (`ns`)",
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `addon_packages` (
                `addonId` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `icon` TEXT NOT NULL,
                `version` TEXT NOT NULL,
                `description` TEXT NOT NULL,
                `author` TEXT NOT NULL,
                `source` TEXT NOT NULL,
                `fileCount` INTEGER NOT NULL,
                `totalChars` INTEGER NOT NULL,
                `sha256` TEXT NOT NULL,
                `storageDirRelPath` TEXT NOT NULL,
                `installedAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`addonId`)
            )
            """.trimIndent(),
        )
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AlaisaiDatabase {
        return Room.databaseBuilder(
            context,
            AlaisaiDatabase::class.java,
            "alaisai_pro.db",
        )
            .addMigrations(Migration2To3)
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
    }

    @Provides
    fun providePostDao(db: AlaisaiDatabase): PostDao = db.postDao()

    @Provides
    fun provideFeedRemoteKeyDao(db: AlaisaiDatabase): FeedRemoteKeyDao = db.feedRemoteKeyDao()

    @Provides
    fun providePostReactionDao(db: AlaisaiDatabase): PostReactionDao = db.postReactionDao()

    @Provides
    fun provideDraftAndOutboxDao(db: AlaisaiDatabase): DraftAndOutboxDao = db.draftAndOutboxDao()

    @Provides
    fun provideAddonDao(db: AlaisaiDatabase): AddonDao = db.addonDao()

    @Provides
    fun provideDesktopDao(db: AlaisaiDatabase): DesktopDao = db.desktopDao()

    @Provides
    fun provideNoteDao(db: AlaisaiDatabase): NoteDao = db.noteDao()

    @Provides
    fun provideLocalLogDao(db: AlaisaiDatabase): LocalLogDao = db.localLogDao()

    @Provides
    fun provideCloudSourceDao(db: AlaisaiDatabase): CloudSourceDao = db.cloudSourceDao()

    @Provides
    fun provideVaultDao(db: AlaisaiDatabase): VaultDao = db.vaultDao()

    @Provides
    fun provideAddonPackageMetaDao(db: AlaisaiDatabase): AddonPackageMetaDao = db.addonPackageMetaDao()
}
