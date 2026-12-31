package io.github.bakil309275.alaisai.core.database

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import io.github.bakil309275.alaisai.core.database.di.AlaisaiDatabaseMigrations
import io.github.bakil309275.alaisai.core.database.entity.AddonPackageMetaEntity
import io.github.bakil309275.alaisai.core.database.entity.VaultEntryEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlaisaiDatabaseMigrationTest {

    private lateinit var context: Context
    private val testDbName = "alaisai_migration_test.db"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(testDbName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(testDbName)
    }

    private fun createV2SchemaAndSeed(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `posts` (
                `id` INTEGER NOT NULL,
                `scope` TEXT NOT NULL,
                `ts` INTEGER NOT NULL,
                `text` TEXT NOT NULL,
                `link` TEXT,
                `mediaJson` TEXT NOT NULL,
                `pin` INTEGER NOT NULL,
                `official` INTEGER NOT NULL,
                `authorId` INTEGER NOT NULL,
                `authorName` TEXT NOT NULL,
                `authorAvatarVersion` INTEGER NOT NULL,
                `authorKind` TEXT,
                `scopesJson` TEXT NOT NULL,
                `mine` INTEGER NOT NULL,
                `commentsCount` INTEGER NOT NULL,
                `hasVideo` INTEGER NOT NULL,
                `cachedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `feed_remote_keys` (
                `scope` TEXT NOT NULL,
                `nextBeforeId` INTEGER,
                `endReached` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`scope`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `post_reactions` (
                `postId` INTEGER NOT NULL,
                `likeCount` INTEGER NOT NULL,
                `loveCount` INTEGER NOT NULL,
                `clapCount` INTEGER NOT NULL,
                `wowCount` INTEGER NOT NULL,
                `prayCount` INTEGER NOT NULL,
                `myLike` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`postId`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `draft_posts` (
                `localId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `text` TEXT NOT NULL,
                `targetScope` TEXT NOT NULL,
                `localMediaUri` TEXT,
                `createdAt` INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `outbox_actions` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `kind` TEXT NOT NULL,
                `payloadJson` TEXT NOT NULL,
                `retryCount` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `installed_addons` (
                `id` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `version` TEXT NOT NULL,
                `category` TEXT NOT NULL,
                `schemaJson` TEXT NOT NULL,
                `sortOrder` INTEGER NOT NULL,
                `installedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `desktop_shortcuts` (
                `id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `icon` TEXT NOT NULL,
                `kind` TEXT NOT NULL,
                `target` TEXT NOT NULL,
                `version` TEXT NOT NULL,
                `description` TEXT NOT NULL,
                `sha256` TEXT NOT NULL,
                `sortOrder` INTEGER NOT NULL,
                `installedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `notes_items` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `title` TEXT NOT NULL,
                `body` TEXT NOT NULL,
                `pinned` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `local_logs` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `ts` INTEGER NOT NULL,
                `level` TEXT NOT NULL,
                `source` TEXT NOT NULL,
                `message` TEXT NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `cloud_sources` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `name` TEXT NOT NULL,
                `kind` TEXT NOT NULL,
                `url` TEXT NOT NULL,
                `note` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL
            )
            """.trimIndent(),
        )

        // Seed representative user data across all core v2 tables.
        db.execSQL(
            "INSERT INTO `posts` VALUES (101, 'public', 1700000000, 'منشور محفوظ', 'https://example.com', '[]', 1, 1, 7, 'أحمد', 1, 'owner', '[\"public\"]', 1, 3, 0, 1700000100)",
        )
        db.execSQL(
            "INSERT INTO `feed_remote_keys` VALUES ('public', 100, 0, 1700000100)",
        )
        db.execSQL(
            "INSERT INTO `post_reactions` VALUES (101, 5, 2, 1, 0, 4, 1, 1700000200)",
        )
        db.execSQL(
            "INSERT INTO `draft_posts` (`text`, `targetScope`, `localMediaUri`, `createdAt`) VALUES ('مسودة مهمة', 'public', NULL, 1700000300)",
        )
        db.execSQL(
            "INSERT INTO `outbox_actions` (`kind`, `payloadJson`, `retryCount`, `createdAt`) VALUES ('react', '{\"id\":101}', 0, 1700000400)",
        )
        db.execSQL(
            "INSERT INTO `installed_addons` VALUES ('addon_legacy', 'إضافة قديمة', '1.0.0', 'tools', '{}', 0, 1700000500)",
        )
        db.execSQL(
            "INSERT INTO `desktop_shortcuts` VALUES ('sc_1', 'ملاحظاتي', '📝', 'native_notes', '', '1.0.0', 'وصف', 'abc123', 1, 1700000600)",
        )
        db.execSQL(
            "INSERT INTO `notes_items` (`title`, `body`, `pinned`, `updatedAt`) VALUES ('ملاحظة هامة', 'بيانات المستخدم يجب أن لا تُفقد', 1, 1700000700)",
        )
        db.execSQL(
            "INSERT INTO `local_logs` (`ts`, `level`, `source`, `message`) VALUES (1700000800, 'INFO', 'app', 'بدء التشغيل')",
        )
        db.execSQL(
            "INSERT INTO `cloud_sources` (`name`, `kind`, `url`, `note`, `createdAt`) VALUES ('خادمي', 'webdav', 'https://dav.example.com', 'رئيسي', 1700000900)",
        )
        db.version = 2
    }

    private fun openRawV2Database(): SupportSQLiteDatabase {
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(testDbName)
            .callback(
                object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        createV2SchemaAndSeed(db)
                    }

                    override fun onUpgrade(
                        db: SupportSQLiteDatabase,
                        oldVersion: Int,
                        newVersion: Int,
                    ) = Unit
                },
            )
            .build()
        return FrameworkSQLiteOpenHelperFactory().create(config).writableDatabase
    }

    @Test
    fun migration2To3_preservesAllUserDataAndCreatesV3TablesAndIndex() {
        val db = openRawV2Database()
        try {
            AlaisaiDatabaseMigrations.MIGRATION_2_3.migrate(db)

            // Assert v2 tables & exact data preserved intact.
            assertEquals("منشور محفوظ", singleString(db, "SELECT text FROM posts WHERE id = 101"))
            assertEquals(100, singleInt(db, "SELECT nextBeforeId FROM feed_remote_keys WHERE scope = 'public'"))
            assertEquals(5, singleInt(db, "SELECT likeCount FROM post_reactions WHERE postId = 101"))
            assertEquals("مسودة مهمة", singleString(db, "SELECT text FROM draft_posts LIMIT 1"))
            assertEquals("react", singleString(db, "SELECT kind FROM outbox_actions LIMIT 1"))
            assertEquals("إضافة قديمة", singleString(db, "SELECT title FROM installed_addons WHERE id = 'addon_legacy'"))
            assertEquals("ملاحظاتي", singleString(db, "SELECT name FROM desktop_shortcuts WHERE id = 'sc_1'"))
            assertEquals(
                "بيانات المستخدم يجب أن لا تُفقد",
                singleString(db, "SELECT body FROM notes_items WHERE title = 'ملاحظة هامة'"),
            )
            assertEquals("بدء التشغيل", singleString(db, "SELECT message FROM local_logs LIMIT 1"))
            assertEquals("خادمي", singleString(db, "SELECT name FROM cloud_sources LIMIT 1"))

            // Verify new v3 index exists on vault_entries.
            val hasIndex = db.query("PRAGMA index_list(`vault_entries`)").use { cursor ->
                var found = false
                while (cursor.moveToNext()) {
                    if (cursor.getString(cursor.getColumnIndexOrThrow("name")) == "index_vault_entries_ns") {
                        found = true
                    }
                }
                found
            }
            assertTrue("index_vault_entries_ns must exist after migration 2->3", hasIndex)

            // Running migration again must be idempotent and preserve rows.
            db.execSQL(
                "INSERT INTO `vault_entries` VALUES ('ns1\u0001k1', 'ns1', 'k1', 'file.bin', 'application/octet-stream', 128, 'sha', 'vault/f', 1, 1700001000)",
            )
            AlaisaiDatabaseMigrations.MIGRATION_2_3.migrate(db)
            assertEquals("file.bin", singleString(db, "SELECT displayName FROM vault_entries WHERE id = 'ns1\u0001k1'"))
            assertEquals("ملاحظة هامة", singleString(db, "SELECT title FROM notes_items LIMIT 1"))
        } finally {
            db.close()
        }
    }

    @Test
    fun roomOpensMigratedV2Database_withoutSchemaMismatchOrDataLoss() = runTest {
        openRawV2Database().close()

        val roomDb = Room.databaseBuilder(
            context,
            AlaisaiDatabase::class.java,
            testDbName,
        )
            .addMigrations(*AlaisaiDatabaseMigrations.ALL)
            .allowMainThreadQueries()
            .build()

        try {
            val shortcuts = roomDb.desktopDao().getAll()
            assertEquals(1, shortcuts.size)
            assertEquals("ملاحظاتي", shortcuts.first().name)

            val notes = roomDb.noteDao().getAll()
            assertEquals(1, notes.size)
            assertEquals("بيانات المستخدم يجب أن لا تُفقد", notes.first().body)

            val cloudSources = roomDb.cloudSourceDao().getAll()
            assertEquals(1, cloudSources.size)
            assertEquals("خادمي", cloudSources.first().name)

            // Verify new v3 DAOs work seamlessly after migration.
            roomDb.vaultDao().upsert(
                VaultEntryEntity(
                    id = "ns\u0001doc",
                    ns = "ns",
                    entryKey = "doc",
                    displayName = "تقرير.pdf",
                    mimeType = "application/pdf",
                    sizeBytes = 2048L,
                    sha256 = "deadbeef",
                    storageRelPath = "vault/doc",
                    encryptedAtRest = true,
                    updatedAt = 1700002000L,
                ),
            )
            val savedVault = roomDb.vaultDao().getByNsAndKey("ns", "doc")
            assertNotNull(savedVault)
            assertEquals("تقرير.pdf", savedVault?.displayName)

            roomDb.addonPackageMetaDao().upsert(
                AddonPackageMetaEntity(
                    addonId = "pkg_1",
                    name = "حزمة تجريبية",
                    icon = "📦",
                    version = "1.0.0",
                    source = "local",
                ),
            )
            val savedPkg = roomDb.addonPackageMetaDao().getById("pkg_1")
            assertNotNull(savedPkg)
            assertEquals("حزمة تجريبية", savedPkg?.name)
        } finally {
            roomDb.close()
        }
    }

    private fun singleString(db: SupportSQLiteDatabase, sql: String): String =
        db.query(sql).use { c ->
            assertTrue("Expected row for query: $sql", c.moveToFirst())
            c.getString(0)
        }

    private fun singleInt(db: SupportSQLiteDatabase, sql: String): Int =
        db.query(sql).use { c ->
            assertTrue("Expected row for query: $sql", c.moveToFirst())
            c.getInt(0)
        }
}
