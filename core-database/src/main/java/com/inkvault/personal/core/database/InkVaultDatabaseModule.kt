package com.inkvault.personal.core.database

import android.content.Context
import androidx.sqlite.db.SupportSQLiteOpenHelper
import com.inkvault.personal.core.common.repository.BookRepository
import com.inkvault.personal.core.common.repository.BookmarkRepository
import com.inkvault.personal.core.common.repository.CaptureRepository
import com.inkvault.personal.core.common.repository.CategoryRepository
import com.inkvault.personal.core.common.repository.ChapterRepository
import com.inkvault.personal.core.common.repository.EditorDraftRepository
import com.inkvault.personal.core.common.repository.ReadingProgressRepository
import com.inkvault.personal.core.common.repository.SearchRepository
import com.inkvault.personal.core.common.repository.VersionSnapshotRepository
import com.inkvault.personal.core.database.repository.RoomBookRepository
import com.inkvault.personal.core.database.repository.RoomBookmarkRepository
import com.inkvault.personal.core.database.repository.RoomCaptureRepository
import com.inkvault.personal.core.database.repository.RoomCategoryRepository
import com.inkvault.personal.core.database.repository.RoomChapterRepository
import com.inkvault.personal.core.database.repository.RoomCoverDesignRepository
import com.inkvault.personal.core.database.repository.RoomEditorDraftRepository
import com.inkvault.personal.core.database.repository.RoomReadingProgressRepository
import com.inkvault.personal.core.database.repository.RoomSearchRepository
import com.inkvault.personal.core.database.repository.RoomTemplateRepository
import com.inkvault.personal.core.database.repository.RoomVersionSnapshotRepository

class InkVaultDatabaseModule(
  context: Context,
  openHelperFactory: SupportSQLiteOpenHelper.Factory? = null,
  inMemory: Boolean = false,
) {
  private val database: InkVaultDatabase =
    InkVaultDatabase.create(
      context = context,
      openHelperFactory = openHelperFactory,
      inMemory = inMemory,
    )

  val bookRepository: BookRepository =
    RoomBookRepository(database, database.bookDao(), database.chapterDao())
  val chapterRepository: ChapterRepository =
    RoomChapterRepository(database, database.chapterDao())
  val categoryRepository: CategoryRepository = RoomCategoryRepository(database.categoryDao())
  val templateRepository: RoomTemplateRepository = RoomTemplateRepository(database.templateDao())
  val coverDesignRepository: RoomCoverDesignRepository =
    RoomCoverDesignRepository(database.coverDesignDao())
  val versionSnapshotRepository: VersionSnapshotRepository =
    RoomVersionSnapshotRepository(database.versionSnapshotDao())
  val editorDraftRepository: EditorDraftRepository =
    RoomEditorDraftRepository(database.editorDraftDao())
  val bookmarkRepository: BookmarkRepository = RoomBookmarkRepository(database.bookmarkDao())
  val readingProgressRepository: ReadingProgressRepository =
    RoomReadingProgressRepository(database.readingProgressDao())
  val searchRepository: SearchRepository =
    RoomSearchRepository(database, database.searchHistoryDao())
  val captureRepository: CaptureRepository = RoomCaptureRepository(database.captureDao())
  val vaultSnapshotBridge: com.inkvault.personal.core.database.repository.RoomVaultSnapshotBridge =
    com.inkvault.personal.core.database.repository.RoomVaultSnapshotBridge(database)

  fun close() {
    database.close()
  }
}
