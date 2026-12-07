package com.inkvault.personal.core.common.repository

import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.BookTemplate
import com.inkvault.personal.core.common.model.Bookmark
import com.inkvault.personal.core.common.model.CaptureItem
import com.inkvault.personal.core.common.model.Category
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.CoverDesign
import com.inkvault.personal.core.common.model.EditorDraftCheckpoint
import com.inkvault.personal.core.common.model.ReadingProgress
import com.inkvault.personal.core.common.model.SearchHistoryEntry
import com.inkvault.personal.core.common.model.SearchHit
import com.inkvault.personal.core.common.model.SearchQueryOptions
import com.inkvault.personal.core.common.model.VersionSnapshot
import kotlinx.coroutines.flow.Flow

interface BookRepository {
  fun observeBooks(includeDeleted: Boolean = false): Flow<List<Book>>

  fun observeBookById(bookId: String): Flow<Book?>

  suspend fun upsertBook(book: Book)

  suspend fun updateStatus(bookId: String, status: BookStatus, deletedAtMillis: Long? = null)

  suspend fun updateSortOrders(orderedIds: List<String>)

  suspend fun duplicateBook(bookId: String, newBookId: String, copyTitleSuffix: String = " (Copy)")

  suspend fun assignCoverDesign(bookId: String, coverDesignId: String?)

  suspend fun updatePageCountEstimate(bookId: String, pageCountEstimate: Int)

  suspend fun deleteBookPermanently(bookId: String)
}

interface ChapterRepository {
  fun observeChaptersForBook(bookId: String): Flow<List<Chapter>>

  suspend fun getChapterById(chapterId: String): Chapter?

  suspend fun upsertChapter(chapter: Chapter)

  suspend fun updateChapterOrders(bookId: String, orderedChapterIds: List<String>)

  suspend fun deleteChapter(chapterId: String)
}

interface VersionSnapshotRepository {
  fun observeSnapshotsForChapter(chapterId: String): Flow<List<VersionSnapshot>>

  fun observeSnapshotsForBook(bookId: String): Flow<List<VersionSnapshot>>

  suspend fun createSnapshot(snapshot: VersionSnapshot, maxAutoPerChapter: Int = 25)

  suspend fun getSnapshotById(snapshotId: String): VersionSnapshot?

  suspend fun deleteSnapshot(snapshotId: String)
}

interface EditorDraftRepository {
  suspend fun saveDraft(draft: EditorDraftCheckpoint)

  suspend fun getDraftForChapter(chapterId: String): EditorDraftCheckpoint?

  suspend fun clearDraftForChapter(chapterId: String)
}

interface CategoryRepository {
  fun observeCategories(): Flow<List<Category>>

  suspend fun upsertCategory(category: Category)

  suspend fun deleteCategory(categoryId: String)
}

interface TemplateRepository {
  fun observeTemplates(): Flow<List<BookTemplate>>

  suspend fun upsertTemplate(template: BookTemplate)

  suspend fun deleteCustomTemplate(templateId: String)
}

interface CoverDesignRepository {
  fun observeCovers(): Flow<List<CoverDesign>>

  fun observeCoverTemplates(): Flow<List<CoverDesign>>

  fun observeCoverById(coverId: String): Flow<CoverDesign?>

  suspend fun getCoverById(coverId: String): CoverDesign?

  suspend fun upsertCover(cover: CoverDesign)

  suspend fun duplicateCover(
    sourceId: String,
    newId: String,
    copyName: String,
    asTemplate: Boolean,
  ): CoverDesign?

  suspend fun deleteCover(coverId: String)
}

interface BookmarkRepository {
  fun observeAllBookmarks(): Flow<List<Bookmark>>

  fun observeBookmarksForBook(bookId: String): Flow<List<Bookmark>>

  suspend fun upsertBookmark(bookmark: Bookmark)

  suspend fun deleteBookmark(bookmarkId: String)
}

interface ReadingProgressRepository {
  fun observeAllProgress(): Flow<List<ReadingProgress>>

  fun observeProgressForBook(bookId: String): Flow<ReadingProgress?>

  suspend fun getProgressForBook(bookId: String): ReadingProgress?

  suspend fun upsertProgress(progress: ReadingProgress)
}

interface SearchRepository {
  suspend fun search(options: SearchQueryOptions): List<SearchHit>

  suspend fun rebuildFtsIndex()

  suspend fun getIndexedChapterCount(): Int

  fun observeSearchHistory(limit: Int = 12): Flow<List<SearchHistoryEntry>>

  suspend fun recordSearchHistory(entry: SearchHistoryEntry)

  suspend fun deleteSearchHistory(historyId: String)

  suspend fun clearSearchHistory()
}

interface CaptureRepository {
  fun observeCaptures(): Flow<List<CaptureItem>>

  suspend fun getCaptureById(captureId: String): CaptureItem?

  suspend fun upsertCapture(item: CaptureItem)

  suspend fun markMovedToChapter(captureId: String, bookId: String, chapterId: String)

  suspend fun deleteCapture(captureId: String)
}
