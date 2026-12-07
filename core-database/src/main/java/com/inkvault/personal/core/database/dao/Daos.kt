package com.inkvault.personal.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.inkvault.personal.core.common.model.BookStatus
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
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
  @Query(
    """
    SELECT * FROM books
    WHERE (:includeDeleted = 1 OR status != 'DELETED')
    ORDER BY sortOrder ASC, updatedAtMillis DESC
    """
  )
  fun observeBooks(includeDeleted: Boolean): Flow<List<BookEntity>>

  @Query("SELECT * FROM books WHERE id = :bookId LIMIT 1")
  fun observeBookById(bookId: String): Flow<BookEntity?>

  @Query("SELECT * FROM books WHERE id = :bookId LIMIT 1")
  suspend fun getBookById(bookId: String): BookEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertBook(book: BookEntity)

  @Query("UPDATE books SET sortOrder = :sortOrder WHERE id = :bookId")
  suspend fun updateSortOrder(bookId: String, sortOrder: Int)

  @Query(
    """
    UPDATE books
    SET status = :status, deletedAtMillis = :deletedAtMillis, updatedAtMillis = :updatedAtMillis
    WHERE id = :bookId
    """
  )
  suspend fun updateStatus(
    bookId: String,
    status: BookStatus,
    deletedAtMillis: Long?,
    updatedAtMillis: Long,
  )

  @Query(
    """
    UPDATE books
    SET coverDesignId = :coverDesignId, updatedAtMillis = :updatedAtMillis
    WHERE id = :bookId
    """
  )
  suspend fun assignCoverDesign(bookId: String, coverDesignId: String?, updatedAtMillis: Long)

  @Query(
    """
    UPDATE books
    SET pageCountEstimate = :pageCountEstimate, updatedAtMillis = :updatedAtMillis
    WHERE id = :bookId
    """
  )
  suspend fun updatePageCountEstimate(
    bookId: String,
    pageCountEstimate: Int,
    updatedAtMillis: Long,
  )

  @Query("DELETE FROM books WHERE id = :bookId")
  suspend fun deleteBookById(bookId: String)

  @Query("SELECT * FROM books ORDER BY sortOrder ASC, createdAtMillis ASC")
  suspend fun getAllOnce(): List<BookEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(books: List<BookEntity>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertMissing(books: List<BookEntity>)

  @Query("DELETE FROM books")
  suspend fun deleteAll()
}

@Dao
interface ChapterDao {
  @Query("SELECT * FROM chapters WHERE bookId = :bookId ORDER BY orderIndex ASC")
  fun observeChaptersForBook(bookId: String): Flow<List<ChapterEntity>>

  @Query("SELECT * FROM chapters WHERE bookId = :bookId ORDER BY orderIndex ASC")
  suspend fun getChaptersForBookOnce(bookId: String): List<ChapterEntity>

  @Query("SELECT * FROM chapters WHERE id = :chapterId LIMIT 1")
  suspend fun getChapterById(chapterId: String): ChapterEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertChapter(chapter: ChapterEntity)

  @Query("UPDATE chapters SET orderIndex = :orderIndex WHERE id = :chapterId AND bookId = :bookId")
  suspend fun updateOrderIndex(bookId: String, chapterId: String, orderIndex: Int)

  @Query("DELETE FROM chapters WHERE id = :chapterId")
  suspend fun deleteChapterById(chapterId: String)

  @Query("SELECT * FROM chapters ORDER BY bookId ASC, orderIndex ASC")
  suspend fun getAllOnce(): List<ChapterEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(chapters: List<ChapterEntity>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertMissing(chapters: List<ChapterEntity>)

  @Query("DELETE FROM chapters")
  suspend fun deleteAll()
}

@Dao
interface CategoryDao {
  @Query("SELECT * FROM categories ORDER BY sortOrder ASC, name ASC")
  fun observeCategories(): Flow<List<CategoryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCategory(category: CategoryEntity)

  @Query("DELETE FROM categories WHERE id = :categoryId")
  suspend fun deleteCategoryById(categoryId: String)

  @Query("SELECT * FROM categories ORDER BY sortOrder ASC, createdAtMillis ASC")
  suspend fun getAllOnce(): List<CategoryEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(categories: List<CategoryEntity>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertMissing(categories: List<CategoryEntity>)

  @Query("DELETE FROM categories")
  suspend fun deleteAll()
}

@Dao
interface TemplateDao {
  @Query("SELECT * FROM book_templates ORDER BY isBuiltIn DESC, name ASC")
  fun observeTemplates(): Flow<List<TemplateEntity>>

  @Query("SELECT COUNT(*) FROM book_templates")
  suspend fun countTemplates(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertTemplate(template: TemplateEntity)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertBuiltInTemplates(templates: List<TemplateEntity>)

  @Query("DELETE FROM book_templates WHERE id = :templateId AND isBuiltIn = 0")
  suspend fun deleteCustomTemplateById(templateId: String)

  @Query("SELECT * FROM book_templates ORDER BY isBuiltIn DESC, name ASC")
  suspend fun getAllOnce(): List<TemplateEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(templates: List<TemplateEntity>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertMissing(templates: List<TemplateEntity>)

  @Query("DELETE FROM book_templates")
  suspend fun deleteAll()
}

@Dao
interface CoverDesignDao {
  @Query("SELECT * FROM cover_designs WHERE isTemplate = 0 ORDER BY updatedAtMillis DESC")
  fun observeCovers(): Flow<List<CoverDesignEntity>>

  @Query("SELECT * FROM cover_designs WHERE isTemplate = 1 ORDER BY isBuiltIn DESC, name ASC")
  fun observeCoverTemplates(): Flow<List<CoverDesignEntity>>

  @Query("SELECT * FROM cover_designs WHERE id = :coverId LIMIT 1")
  fun observeCoverById(coverId: String): Flow<CoverDesignEntity?>

  @Query("SELECT * FROM cover_designs WHERE id = :coverId LIMIT 1")
  suspend fun getCoverById(coverId: String): CoverDesignEntity?

  @Query("SELECT COUNT(*) FROM cover_designs WHERE isTemplate = 1 AND isBuiltIn = 1")
  suspend fun countBuiltInTemplates(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCover(cover: CoverDesignEntity)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertBuiltInCoverTemplates(templates: List<CoverDesignEntity>)

  @Query("DELETE FROM cover_designs WHERE id = :coverId AND isBuiltIn = 0")
  suspend fun deleteCoverById(coverId: String)

  @Query("SELECT * FROM cover_designs ORDER BY isTemplate ASC, updatedAtMillis DESC")
  suspend fun getAllOnce(): List<CoverDesignEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(covers: List<CoverDesignEntity>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertMissing(covers: List<CoverDesignEntity>)

  @Query("DELETE FROM cover_designs")
  suspend fun deleteAll()
}

@Dao
interface VersionSnapshotDao {
  @Query("SELECT * FROM version_snapshots WHERE chapterId = :chapterId ORDER BY createdAtMillis DESC")
  fun observeSnapshotsForChapter(chapterId: String): Flow<List<VersionSnapshotEntity>>

  @Query("SELECT * FROM version_snapshots WHERE bookId = :bookId ORDER BY createdAtMillis DESC")
  fun observeSnapshotsForBook(bookId: String): Flow<List<VersionSnapshotEntity>>

  @Query("SELECT * FROM version_snapshots WHERE id = :snapshotId LIMIT 1")
  suspend fun getSnapshotById(snapshotId: String): VersionSnapshotEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSnapshot(snapshot: VersionSnapshotEntity)

  @Query("DELETE FROM version_snapshots WHERE id = :snapshotId")
  suspend fun deleteSnapshotById(snapshotId: String)

  @Query(
    """
    DELETE FROM version_snapshots
    WHERE chapterId = :chapterId
      AND isAutoSnapshot = 1
      AND id NOT IN (
        SELECT id FROM version_snapshots
        WHERE chapterId = :chapterId AND isAutoSnapshot = 1
        ORDER BY createdAtMillis DESC
        LIMIT :keepCount
      )
    """
  )
  suspend fun pruneOldAutoSnapshots(chapterId: String, keepCount: Int)

  @Query("SELECT * FROM version_snapshots ORDER BY createdAtMillis DESC")
  suspend fun getAllOnce(): List<VersionSnapshotEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(snapshots: List<VersionSnapshotEntity>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertMissing(snapshots: List<VersionSnapshotEntity>)

  @Query("DELETE FROM version_snapshots")
  suspend fun deleteAll()
}

@Dao
interface EditorDraftDao {
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertDraft(draft: EditorDraftEntity)

  @Query("SELECT * FROM editor_drafts WHERE chapterId = :chapterId LIMIT 1")
  suspend fun getDraftForChapter(chapterId: String): EditorDraftEntity?

  @Query("DELETE FROM editor_drafts WHERE chapterId = :chapterId")
  suspend fun deleteDraftForChapter(chapterId: String)

  @Query("SELECT * FROM editor_drafts ORDER BY updatedAtMillis DESC")
  suspend fun getAllOnce(): List<EditorDraftEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(drafts: List<EditorDraftEntity>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertMissing(drafts: List<EditorDraftEntity>)

  @Query("DELETE FROM editor_drafts")
  suspend fun deleteAll()
}

@Dao
interface BookmarkDao {
  @Query("SELECT * FROM bookmarks ORDER BY createdAtMillis DESC")
  fun observeAllBookmarks(): Flow<List<BookmarkEntity>>

  @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY pageIndex ASC, createdAtMillis DESC")
  fun observeBookmarksForBook(bookId: String): Flow<List<BookmarkEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertBookmark(bookmark: BookmarkEntity)

  @Query("DELETE FROM bookmarks WHERE id = :bookmarkId")
  suspend fun deleteBookmarkById(bookmarkId: String)

  @Query("SELECT * FROM bookmarks ORDER BY createdAtMillis DESC")
  suspend fun getAllOnce(): List<BookmarkEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(bookmarks: List<BookmarkEntity>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertMissing(bookmarks: List<BookmarkEntity>)

  @Query("DELETE FROM bookmarks")
  suspend fun deleteAll()
}

@Dao
interface ReadingProgressDao {
  @Query("SELECT * FROM reading_progress ORDER BY lastReadAtMillis DESC")
  fun observeAllProgress(): Flow<List<ReadingProgressEntity>>

  @Query("SELECT * FROM reading_progress WHERE bookId = :bookId LIMIT 1")
  fun observeProgressForBook(bookId: String): Flow<ReadingProgressEntity?>

  @Query("SELECT * FROM reading_progress WHERE bookId = :bookId LIMIT 1")
  suspend fun getProgressForBook(bookId: String): ReadingProgressEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertProgress(progress: ReadingProgressEntity)

  @Query("SELECT * FROM reading_progress ORDER BY lastReadAtMillis DESC")
  suspend fun getAllOnce(): List<ReadingProgressEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(progressList: List<ReadingProgressEntity>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertMissing(progressList: List<ReadingProgressEntity>)

  @Query("DELETE FROM reading_progress")
  suspend fun deleteAll()
}

@Dao
interface CaptureDao {
  @Query("SELECT * FROM captures ORDER BY createdAtMillis DESC")
  fun observeCaptures(): Flow<List<CaptureEntity>>

  @Query("SELECT * FROM captures WHERE id = :captureId LIMIT 1")
  suspend fun getCaptureById(captureId: String): CaptureEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCapture(capture: CaptureEntity)

  @Query(
    """
    UPDATE captures
    SET movedToBookId = :bookId, movedToChapterId = :chapterId, updatedAtMillis = :updatedAtMillis
    WHERE id = :captureId
    """
  )
  suspend fun markMovedToChapter(
    captureId: String,
    bookId: String,
    chapterId: String,
    updatedAtMillis: Long,
  )

  @Query("DELETE FROM captures WHERE id = :captureId")
  suspend fun deleteCaptureById(captureId: String)

  @Query("SELECT * FROM captures ORDER BY createdAtMillis DESC")
  suspend fun getAllOnce(): List<CaptureEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(captures: List<CaptureEntity>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertMissing(captures: List<CaptureEntity>)

  @Query("DELETE FROM captures")
  suspend fun deleteAll()
}

@Dao
interface SearchHistoryDao {
  @Query("SELECT * FROM search_history ORDER BY searchedAtMillis DESC LIMIT :limit")
  fun observeSearchHistory(limit: Int): Flow<List<SearchHistoryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertHistory(entry: SearchHistoryEntity)

  @Query("DELETE FROM search_history WHERE normalizedQuery = :normalizedQuery")
  suspend fun deleteByNormalizedQuery(normalizedQuery: String)

  @Query("DELETE FROM search_history WHERE id = :historyId")
  suspend fun deleteHistoryById(historyId: String)

  @Query("DELETE FROM search_history")
  suspend fun clearHistory()

  @Query("SELECT * FROM search_history ORDER BY searchedAtMillis DESC")
  suspend fun getAllOnce(): List<SearchHistoryEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(entries: List<SearchHistoryEntity>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertMissing(entries: List<SearchHistoryEntity>)
}
