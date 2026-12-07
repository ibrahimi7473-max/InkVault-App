package com.inkvault.personal.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import com.inkvault.personal.core.database.converter.InkVaultConverters
import com.inkvault.personal.core.database.dao.BookDao
import com.inkvault.personal.core.database.dao.BookmarkDao
import com.inkvault.personal.core.database.dao.CaptureDao
import com.inkvault.personal.core.database.dao.CategoryDao
import com.inkvault.personal.core.database.dao.ChapterDao
import com.inkvault.personal.core.database.dao.CoverDesignDao
import com.inkvault.personal.core.database.dao.EditorDraftDao
import com.inkvault.personal.core.database.dao.ReadingProgressDao
import com.inkvault.personal.core.database.dao.SearchHistoryDao
import com.inkvault.personal.core.database.dao.TemplateDao
import com.inkvault.personal.core.database.dao.VersionSnapshotDao
import com.inkvault.personal.core.database.entity.BookEntity
import com.inkvault.personal.core.database.entity.BookmarkEntity
import com.inkvault.personal.core.database.entity.CaptureEntity
import com.inkvault.personal.core.database.entity.CategoryEntity
import com.inkvault.personal.core.database.entity.ChapterEntity
import com.inkvault.personal.core.database.entity.CoverDesignEntity
import com.inkvault.personal.core.database.entity.EditorDraftEntity
import com.inkvault.personal.core.database.entity.ReadingProgressEntity
import com.inkvault.personal.core.database.entity.SearchHistoryEntity
import com.inkvault.personal.core.database.entity.TemplateEntity
import com.inkvault.personal.core.database.entity.VersionSnapshotEntity

@Database(
  entities =
    [
      CategoryEntity::class,
      BookEntity::class,
      ChapterEntity::class,
      TemplateEntity::class,
      CoverDesignEntity::class,
      VersionSnapshotEntity::class,
      EditorDraftEntity::class,
      BookmarkEntity::class,
      ReadingProgressEntity::class,
      CaptureEntity::class,
      SearchHistoryEntity::class,
    ],
  version = 5,
  exportSchema = false,
)
@TypeConverters(InkVaultConverters::class)
abstract class InkVaultDatabase : RoomDatabase() {
  abstract fun bookDao(): BookDao

  abstract fun chapterDao(): ChapterDao

  abstract fun categoryDao(): CategoryDao

  abstract fun templateDao(): TemplateDao

  abstract fun coverDesignDao(): CoverDesignDao

  abstract fun versionSnapshotDao(): VersionSnapshotDao

  abstract fun editorDraftDao(): EditorDraftDao

  abstract fun bookmarkDao(): BookmarkDao

  abstract fun readingProgressDao(): ReadingProgressDao

  abstract fun captureDao(): CaptureDao

  abstract fun searchHistoryDao(): SearchHistoryDao

  companion object {
    const val DATABASE_NAME = "inkvault_vault.db"

    val MIGRATION_1_2 =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `cover_designs` (
              `id` TEXT NOT NULL,
              `name` TEXT NOT NULL,
              `backgroundHex` TEXT NOT NULL,
              `accentHex` TEXT NOT NULL,
              `isTemplate` INTEGER NOT NULL,
              `isBuiltIn` INTEGER NOT NULL,
              `layersJson` TEXT NOT NULL,
              `thumbnailPath` TEXT,
              `createdAtMillis` INTEGER NOT NULL,
              `updatedAtMillis` INTEGER NOT NULL,
              PRIMARY KEY(`id`)
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_cover_designs_isTemplate` ON `cover_designs` (`isTemplate`)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_cover_designs_updatedAtMillis` ON `cover_designs` (`updatedAtMillis`)"
          )
        }
      }

    val MIGRATION_2_3 =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `version_snapshots` (
              `id` TEXT NOT NULL,
              `bookId` TEXT NOT NULL,
              `chapterId` TEXT,
              `label` TEXT NOT NULL,
              `isAutoSnapshot` INTEGER NOT NULL,
              `snapshotJson` TEXT NOT NULL,
              `createdAtMillis` INTEGER NOT NULL,
              PRIMARY KEY(`id`),
              FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_version_snapshots_bookId` ON `version_snapshots` (`bookId`)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_version_snapshots_chapterId` ON `version_snapshots` (`chapterId`)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_version_snapshots_createdAtMillis` ON `version_snapshots` (`createdAtMillis`)"
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `editor_drafts` (
              `chapterId` TEXT NOT NULL,
              `bookId` TEXT NOT NULL,
              `chapterTitle` TEXT NOT NULL,
              `contentJson` TEXT NOT NULL,
              `updatedAtMillis` INTEGER NOT NULL,
              PRIMARY KEY(`chapterId`),
              FOREIGN KEY(`chapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_editor_drafts_bookId` ON `editor_drafts` (`bookId`)"
          )
        }
      }

    val MIGRATION_3_4 =
      object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `bookmarks` (
              `id` TEXT NOT NULL,
              `bookId` TEXT NOT NULL,
              `chapterId` TEXT NOT NULL,
              `pageIndex` INTEGER NOT NULL,
              `note` TEXT NOT NULL,
              `createdAtMillis` INTEGER NOT NULL,
              `chapterTitle` TEXT NOT NULL,
              `blockId` TEXT NOT NULL,
              `charOffset` INTEGER NOT NULL,
              PRIMARY KEY(`id`),
              FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_bookmarks_bookId` ON `bookmarks` (`bookId`)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_bookmarks_createdAtMillis` ON `bookmarks` (`createdAtMillis`)"
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `reading_progress` (
              `bookId` TEXT NOT NULL,
              `lastChapterId` TEXT NOT NULL,
              `lastPageIndex` INTEGER NOT NULL,
              `totalPagesSnapshot` INTEGER NOT NULL,
              `readingMode` TEXT NOT NULL,
              `readerTheme` TEXT NOT NULL,
              `fontScale` REAL NOT NULL,
              `lineSpacingMultiplier` REAL NOT NULL,
              `marginPt` REAL NOT NULL,
              `fontOverrideId` TEXT,
              `totalReadingSeconds` INTEGER NOT NULL,
              `sessionsCount` INTEGER NOT NULL,
              `lastReadAtMillis` INTEGER NOT NULL,
              PRIMARY KEY(`bookId`),
              FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_reading_progress_lastReadAtMillis` ON `reading_progress` (`lastReadAtMillis`)"
          )
        }
      }

    val MIGRATION_4_5 =
      object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `captures` (
              `id` TEXT NOT NULL,
              `title` TEXT NOT NULL,
              `body` TEXT NOT NULL,
              `kind` TEXT NOT NULL,
              `audioPath` TEXT,
              `audioDurationMillis` INTEGER NOT NULL,
              `isVoiceTranscribed` INTEGER NOT NULL,
              `movedToBookId` TEXT,
              `movedToChapterId` TEXT,
              `createdAtMillis` INTEGER NOT NULL,
              `updatedAtMillis` INTEGER NOT NULL,
              PRIMARY KEY(`id`)
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_captures_createdAtMillis` ON `captures` (`createdAtMillis`)"
          )
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_captures_kind` ON `captures` (`kind`)")

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `search_history` (
              `id` TEXT NOT NULL,
              `query` TEXT NOT NULL,
              `normalizedQuery` TEXT NOT NULL,
              `resultCount` INTEGER NOT NULL,
              `includeAliases` INTEGER NOT NULL,
              `includeFuzzy` INTEGER NOT NULL,
              `searchedAtMillis` INTEGER NOT NULL,
              PRIMARY KEY(`id`)
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_search_history_searchedAtMillis` ON `search_history` (`searchedAtMillis`)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_search_history_normalizedQuery` ON `search_history` (`normalizedQuery`)"
          )

          FtsSearchEngine.rebuildAll(db)
        }
      }

    fun create(
      context: Context,
      openHelperFactory: SupportSQLiteOpenHelper.Factory? = null,
      inMemory: Boolean = false,
    ): InkVaultDatabase {
      val builder =
        if (inMemory) {
          Room.inMemoryDatabaseBuilder(context.applicationContext, InkVaultDatabase::class.java)
        } else {
          Room.databaseBuilder(
            context.applicationContext,
            InkVaultDatabase::class.java,
            DATABASE_NAME,
          )
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
        }
      builder.addCallback(
        object : Callback() {
          override fun onCreate(db: SupportSQLiteDatabase) {
            FtsSearchEngine.ensureFtsTable(db)
          }

          override fun onOpen(db: SupportSQLiteDatabase) {
            val createdNow = FtsSearchEngine.ensureFtsTable(db)
            if (createdNow) {
              FtsSearchEngine.rebuildAll(db)
            }
          }
        }
      )
      if (openHelperFactory != null) {
        builder.openHelperFactory(openHelperFactory)
      }
      return builder.build()
    }
  }
}
