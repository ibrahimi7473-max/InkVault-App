package com.inkvault.personal.core.database.repository

import androidx.room.withTransaction
import com.inkvault.personal.core.common.model.RestoreConflictStrategy
import com.inkvault.personal.core.common.model.VaultDatabaseSnapshot
import com.inkvault.personal.core.database.FtsSearchEngine
import com.inkvault.personal.core.database.InkVaultDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class RoomVaultSnapshotBridge(
  private val database: InkVaultDatabase,
) {
  suspend fun exportFullSnapshot(nowMillis: Long = System.currentTimeMillis()): VaultDatabaseSnapshot =
    withContext(Dispatchers.IO) {
      database.withTransaction {
        VaultDatabaseSnapshot(
          categories = database.categoryDao().getAllOnce().map { it.toDomain() },
          books = database.bookDao().getAllOnce().map { it.toDomain() },
          chapters = database.chapterDao().getAllOnce().map { it.toDomain() },
          templates = database.templateDao().getAllOnce().map { it.toDomain() },
          coverDesigns = database.coverDesignDao().getAllOnce().map { it.toDomain() },
          versionSnapshots = database.versionSnapshotDao().getAllOnce().map { it.toDomain() },
          editorDrafts = database.editorDraftDao().getAllOnce().map { it.toDomain() },
          bookmarks = database.bookmarkDao().getAllOnce().map { it.toDomain() },
          readingProgress = database.readingProgressDao().getAllOnce().map { it.toDomain() },
          captures = database.captureDao().getAllOnce().map { it.toDomain() },
          searchHistory = database.searchHistoryDao().getAllOnce().map { it.toDomain() },
          deletedBookIds = emptyList(),
          exportedAtMillis = nowMillis,
        )
      }
    }

  suspend fun restoreSnapshot(
    snapshot: VaultDatabaseSnapshot,
    strategy: RestoreConflictStrategy,
    selectedBookIds: Set<String>? = null,
    isIncrementalArchive: Boolean = false,
  ): RestoreDatabaseStats =
    withContext(Dispatchers.IO) {
      val filtered = filterSnapshotByBookSelection(snapshot, selectedBookIds)
      var restoredBooks = 0
      var restoredChapters = 0

      database.withTransaction {
        val categoryDao = database.categoryDao()
        val bookDao = database.bookDao()
        val chapterDao = database.chapterDao()
        val templateDao = database.templateDao()
        val coverDao = database.coverDesignDao()
        val versionDao = database.versionSnapshotDao()
        val draftDao = database.editorDraftDao()
        val bookmarkDao = database.bookmarkDao()
        val progressDao = database.readingProgressDao()
        val captureDao = database.captureDao()
        val historyDao = database.searchHistoryDao()

        if (strategy == RestoreConflictStrategy.REPLACE_ALL) {
          draftDao.deleteAll()
          versionDao.deleteAll()
          bookmarkDao.deleteAll()
          progressDao.deleteAll()
          chapterDao.deleteAll()
          bookDao.deleteAll()
          categoryDao.deleteAll()
          templateDao.deleteAll()
          coverDao.deleteAll()
          captureDao.deleteAll()
          historyDao.clearHistory()
        } else if (isIncrementalArchive && strategy == RestoreConflictStrategy.MERGE_UPDATE_EXISTING) {
          for (deletedBookId in filtered.deletedBookIds) {
            if (selectedBookIds == null || deletedBookId in selectedBookIds) {
              bookDao.deleteBookById(deletedBookId)
            }
          }
        }

        val existingCategoryIds = categoryDao.getAllOnce().mapTo(mutableSetOf()) { it.id }
        val existingBookIds = bookDao.getAllOnce().mapTo(mutableSetOf()) { it.id }
        val existingChapterIds = chapterDao.getAllOnce().mapTo(mutableSetOf()) { it.id }

        val targetCategories = filtered.categories.map { it.toEntity() }
        val knownCategoryIds = (existingCategoryIds + targetCategories.map { it.id }).toSet()

        val targetBooks =
          filtered.books.map { book ->
            val safeCategoryId = book.categoryId?.takeIf { it in knownCategoryIds }
            book.copy(categoryId = safeCategoryId).toEntity()
          }
        val booksToCount =
          when (strategy) {
            RestoreConflictStrategy.MERGE_KEEP_EXISTING ->
              targetBooks.filter { it.id !in existingBookIds }
            RestoreConflictStrategy.MERGE_UPDATE_EXISTING,
            RestoreConflictStrategy.REPLACE_ALL -> targetBooks
          }
        restoredBooks = booksToCount.size

        val knownBookIdsAfterBooks = (existingBookIds + targetBooks.map { it.id }).toSet()
        val targetChapters =
          filtered.chapters.filter { it.bookId in knownBookIdsAfterBooks }.map { it.toEntity() }
        val chaptersToCount =
          when (strategy) {
            RestoreConflictStrategy.MERGE_KEEP_EXISTING ->
              targetChapters.filter { it.id !in existingChapterIds }
            RestoreConflictStrategy.MERGE_UPDATE_EXISTING,
            RestoreConflictStrategy.REPLACE_ALL -> targetChapters
          }
        restoredChapters = chaptersToCount.size

        val knownChapterIdsAfterChapters = (existingChapterIds + targetChapters.map { it.id }).toSet()
        val targetTemplates = filtered.templates.map { it.toEntity() }
        val targetCovers = filtered.coverDesigns.map { it.toEntity() }
        val targetSnapshots =
          filtered.versionSnapshots.filter { it.bookId in knownBookIdsAfterBooks }.map { it.toEntity() }
        val targetDrafts =
          filtered.editorDrafts
            .filter { it.bookId in knownBookIdsAfterBooks && it.chapterId in knownChapterIdsAfterChapters }
            .map { it.toEntity() }
        val targetBookmarks =
          filtered.bookmarks.filter { it.bookId in knownBookIdsAfterBooks }.map { it.toEntity() }
        val targetProgress =
          filtered.readingProgress.filter { it.bookId in knownBookIdsAfterBooks }.map { it.toEntity() }
        val targetCaptures = filtered.captures.map { it.toEntity() }
        val targetHistory = filtered.searchHistory.map { it.toEntity() }

        when (strategy) {
          RestoreConflictStrategy.MERGE_KEEP_EXISTING -> {
            if (targetCategories.isNotEmpty()) categoryDao.insertMissing(targetCategories)
            if (targetBooks.isNotEmpty()) bookDao.insertMissing(targetBooks)
            if (targetChapters.isNotEmpty()) chapterDao.insertMissing(targetChapters)
            if (targetTemplates.isNotEmpty()) templateDao.insertMissing(targetTemplates)
            if (targetCovers.isNotEmpty()) coverDao.insertMissing(targetCovers)
            if (targetSnapshots.isNotEmpty()) versionDao.insertMissing(targetSnapshots)
            if (targetDrafts.isNotEmpty()) draftDao.insertMissing(targetDrafts)
            if (targetBookmarks.isNotEmpty()) bookmarkDao.insertMissing(targetBookmarks)
            if (targetProgress.isNotEmpty()) progressDao.insertMissing(targetProgress)
            if (targetCaptures.isNotEmpty()) captureDao.insertMissing(targetCaptures)
            if (targetHistory.isNotEmpty()) historyDao.insertMissing(targetHistory)
          }
          RestoreConflictStrategy.MERGE_UPDATE_EXISTING,
          RestoreConflictStrategy.REPLACE_ALL -> {
            if (targetCategories.isNotEmpty()) categoryDao.upsertAll(targetCategories)
            if (targetBooks.isNotEmpty()) bookDao.upsertAll(targetBooks)
            if (targetChapters.isNotEmpty()) chapterDao.upsertAll(targetChapters)
            if (targetTemplates.isNotEmpty()) templateDao.upsertAll(targetTemplates)
            if (targetCovers.isNotEmpty()) coverDao.upsertAll(targetCovers)
            if (targetSnapshots.isNotEmpty()) versionDao.upsertAll(targetSnapshots)
            if (targetDrafts.isNotEmpty()) draftDao.upsertAll(targetDrafts)
            if (targetBookmarks.isNotEmpty()) bookmarkDao.upsertAll(targetBookmarks)
            if (targetProgress.isNotEmpty()) progressDao.upsertAll(targetProgress)
            if (targetCaptures.isNotEmpty()) captureDao.upsertAll(targetCaptures)
            if (targetHistory.isNotEmpty()) historyDao.upsertAll(targetHistory)
          }
        }

        // Always keep built-in templates and built-in cover templates intact.
        templateDao.insertBuiltInTemplates(DefaultTemplatesSeeder.builtInTemplates())
        coverDao.insertBuiltInCoverTemplates(DefaultCoverTemplatesSeeder.builtInCoverTemplates())

        FtsSearchEngine.rebuildAll(database.openHelper.writableDatabase)
      }

      RestoreDatabaseStats(
        restoredBooksCount = restoredBooks,
        restoredChaptersCount = restoredChapters,
      )
    }

  private fun filterSnapshotByBookSelection(
    snapshot: VaultDatabaseSnapshot,
    selectedBookIds: Set<String>?,
  ): VaultDatabaseSnapshot {
    if (selectedBookIds == null) return snapshot
    val selectedBooks = snapshot.books.filter { it.id in selectedBookIds }
    val activeBookIds = selectedBooks.mapTo(mutableSetOf()) { it.id }
    val selectedCategoryIds = selectedBooks.mapNotNullTo(mutableSetOf()) { it.categoryId }
    val selectedCoverIds = selectedBooks.mapNotNullTo(mutableSetOf()) { it.coverDesignId }
    return snapshot.copy(
      categories = snapshot.categories.filter { it.id in selectedCategoryIds },
      books = selectedBooks,
      chapters = snapshot.chapters.filter { it.bookId in activeBookIds },
      coverDesigns = snapshot.coverDesigns.filter { it.id in selectedCoverIds },
      versionSnapshots = snapshot.versionSnapshots.filter { it.bookId in activeBookIds },
      editorDrafts = snapshot.editorDrafts.filter { it.bookId in activeBookIds },
      bookmarks = snapshot.bookmarks.filter { it.bookId in activeBookIds },
      readingProgress = snapshot.readingProgress.filter { it.bookId in activeBookIds },
      captures = snapshot.captures.filter { it.movedToBookId in activeBookIds },
      templates = emptyList(),
      searchHistory = emptyList(),
    )
  }

  suspend fun inspectFtsHealth(): com.inkvault.personal.core.common.model.FtsHealthStatus =
    withContext(Dispatchers.IO) {
      val db = database.openHelper.readableDatabase
      val version = FtsSearchEngine.detectFtsVersion(db)
      val indexed = FtsSearchEngine.countIndexedChapters(db)
      val books = database.bookDao().getAllOnce().associateBy { it.id }
      val activeChapters =
        database.chapterDao().getAllOnce().count { ch ->
          val book = books[ch.bookId]
          book != null && book.status != com.inkvault.personal.core.common.model.BookStatus.DELETED
        }
      com.inkvault.personal.core.common.model.FtsHealthStatus(
        engineVersion = version,
        indexedChaptersCount = indexed,
        activeChaptersCount = activeChapters,
        isHealthy = indexed == activeChapters,
      )
    }

  suspend fun rebuildFtsIndex(): com.inkvault.personal.core.common.model.FtsHealthStatus =
    withContext(Dispatchers.IO) {
      val db = database.openHelper.writableDatabase
      FtsSearchEngine.rebuildAll(db)
      inspectFtsHealth()
    }

  data class RestoreDatabaseStats(
    val restoredBooksCount: Int,
    val restoredChaptersCount: Int,
  )
}
