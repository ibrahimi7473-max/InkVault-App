package com.inkvault.personal.core.database.repository

import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.BookTemplate
import com.inkvault.personal.core.common.model.BookTemplateKind
import com.inkvault.personal.core.common.model.Bookmark
import com.inkvault.personal.core.common.model.CaptureItem
import com.inkvault.personal.core.common.model.Category
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.CoverDesign
import com.inkvault.personal.core.common.model.CoverDocumentCodec
import com.inkvault.personal.core.common.model.CoverOrnamentKind
import com.inkvault.personal.core.common.model.EditorDraftCheckpoint
import com.inkvault.personal.core.common.model.ReadingProgress
import com.inkvault.personal.core.common.model.RichDocumentCodec
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.model.SearchHistoryEntry
import com.inkvault.personal.core.common.model.SearchHit
import com.inkvault.personal.core.common.model.SearchQueryOptions
import com.inkvault.personal.core.common.model.VersionSnapshot
import com.inkvault.personal.core.common.repository.BookRepository
import com.inkvault.personal.core.common.repository.BookmarkRepository
import com.inkvault.personal.core.common.repository.CaptureRepository
import com.inkvault.personal.core.common.repository.CategoryRepository
import com.inkvault.personal.core.common.repository.ChapterRepository
import com.inkvault.personal.core.common.repository.CoverDesignRepository
import com.inkvault.personal.core.common.repository.EditorDraftRepository
import com.inkvault.personal.core.common.repository.ReadingProgressRepository
import com.inkvault.personal.core.common.repository.SearchRepository
import com.inkvault.personal.core.common.repository.TemplateRepository
import com.inkvault.personal.core.common.repository.VersionSnapshotRepository
import com.inkvault.personal.core.common.text.UrduNormalizer
import com.inkvault.personal.core.database.FtsSearchEngine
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

import androidx.room.withTransaction
import com.inkvault.personal.core.database.InkVaultDatabase
import java.util.UUID

class RoomBookRepository(
  private val database: InkVaultDatabase,
  private val bookDao: BookDao,
  private val chapterDao: ChapterDao,
) : BookRepository {
  override fun observeBooks(includeDeleted: Boolean): Flow<List<Book>> =
    bookDao.observeBooks(includeDeleted).map { list -> list.map { it.toDomain() } }

  override fun observeBookById(bookId: String): Flow<Book?> =
    bookDao.observeBookById(bookId).map { it?.toDomain() }

  override suspend fun upsertBook(book: Book) {
    database.withTransaction {
      bookDao.upsertBook(book.toEntity())
      FtsSearchEngine.syncBookChapters(database.openHelper.writableDatabase, book.id)
    }
  }

  override suspend fun updateStatus(bookId: String, status: BookStatus, deletedAtMillis: Long?) {
    database.withTransaction {
      bookDao.updateStatus(
        bookId = bookId,
        status = status,
        deletedAtMillis = deletedAtMillis,
        updatedAtMillis = System.currentTimeMillis(),
      )
      FtsSearchEngine.syncBookChapters(database.openHelper.writableDatabase, bookId)
    }
  }

  override suspend fun updateSortOrders(orderedIds: List<String>) {
    database.withTransaction {
      orderedIds.forEachIndexed { index, id -> bookDao.updateSortOrder(id, index) }
    }
  }

  override suspend fun duplicateBook(
    bookId: String,
    newBookId: String,
    copyTitleSuffix: String,
  ) {
    database.withTransaction {
      val source = bookDao.getBookById(bookId) ?: return@withTransaction
      val now = System.currentTimeMillis()
      val newBook =
        source.copy(
          id = newBookId,
          title = "${source.title}$copyTitleSuffix",
          status = BookStatus.DRAFT,
          syncEnabled = false,
          createdAtMillis = now,
          updatedAtMillis = now,
          deletedAtMillis = null,
        )
      bookDao.upsertBook(newBook)
      val sourceChapters = chapterDao.getChaptersForBookOnce(bookId)
      sourceChapters.forEach { chapter ->
        val copied =
          chapter.copy(
            id = UUID.randomUUID().toString(),
            bookId = newBookId,
            createdAtMillis = now,
            updatedAtMillis = now,
          )
        chapterDao.upsertChapter(copied)
        FtsSearchEngine.syncChapter(
          db = database.openHelper.writableDatabase,
          chapter = copied,
          bookTitle = newBook.title,
          isBookActive = true,
        )
      }
    }
  }

  override suspend fun assignCoverDesign(bookId: String, coverDesignId: String?) =
    bookDao.assignCoverDesign(
      bookId = bookId,
      coverDesignId = coverDesignId,
      updatedAtMillis = System.currentTimeMillis(),
    )

  override suspend fun updatePageCountEstimate(bookId: String, pageCountEstimate: Int) =
    bookDao.updatePageCountEstimate(
      bookId = bookId,
      pageCountEstimate = pageCountEstimate.coerceAtLeast(1),
      updatedAtMillis = System.currentTimeMillis(),
    )

  override suspend fun deleteBookPermanently(bookId: String) {
    database.withTransaction {
      bookDao.deleteBookById(bookId)
      FtsSearchEngine.deleteBook(database.openHelper.writableDatabase, bookId)
    }
  }
}

class RoomChapterRepository(
  private val database: InkVaultDatabase,
  private val chapterDao: ChapterDao,
) : ChapterRepository {
  override fun observeChaptersForBook(bookId: String): Flow<List<Chapter>> =
    chapterDao.observeChaptersForBook(bookId).map { list -> list.map { it.toDomain() } }

  override suspend fun getChapterById(chapterId: String): Chapter? =
    chapterDao.getChapterById(chapterId)?.toDomain()

  override suspend fun upsertChapter(chapter: Chapter) {
    database.withTransaction {
      val entity = chapter.toEntity()
      chapterDao.upsertChapter(entity)
      val book = database.bookDao().getBookById(chapter.bookId)
      if (book != null) {
        FtsSearchEngine.syncChapter(
          db = database.openHelper.writableDatabase,
          chapter = entity,
          bookTitle = book.title,
          isBookActive = book.status != BookStatus.DELETED,
        )
      }
    }
  }

  override suspend fun updateChapterOrders(bookId: String, orderedChapterIds: List<String>) {
    database.withTransaction {
      orderedChapterIds.forEachIndexed { index, chapterId ->
        chapterDao.updateOrderIndex(bookId, chapterId, index)
      }
    }
  }

  override suspend fun deleteChapter(chapterId: String) {
    database.withTransaction {
      chapterDao.deleteChapterById(chapterId)
      FtsSearchEngine.deleteChapter(database.openHelper.writableDatabase, chapterId)
    }
  }
}

class RoomVersionSnapshotRepository(
  private val snapshotDao: VersionSnapshotDao,
) : VersionSnapshotRepository {
  override fun observeSnapshotsForChapter(chapterId: String): Flow<List<VersionSnapshot>> =
    snapshotDao.observeSnapshotsForChapter(chapterId).map { list -> list.map { it.toDomain() } }

  override fun observeSnapshotsForBook(bookId: String): Flow<List<VersionSnapshot>> =
    snapshotDao.observeSnapshotsForBook(bookId).map { list -> list.map { it.toDomain() } }

  override suspend fun createSnapshot(snapshot: VersionSnapshot, maxAutoPerChapter: Int) {
    snapshotDao.insertSnapshot(snapshot.toEntity())
    if (snapshot.isAutoSnapshot && snapshot.chapterId != null) {
      snapshotDao.pruneOldAutoSnapshots(snapshot.chapterId!!, maxAutoPerChapter)
    }
  }

  override suspend fun getSnapshotById(snapshotId: String): VersionSnapshot? =
    snapshotDao.getSnapshotById(snapshotId)?.toDomain()

  override suspend fun deleteSnapshot(snapshotId: String) = snapshotDao.deleteSnapshotById(snapshotId)
}

class RoomEditorDraftRepository(
  private val draftDao: EditorDraftDao,
) : EditorDraftRepository {
  override suspend fun saveDraft(draft: EditorDraftCheckpoint) =
    draftDao.upsertDraft(draft.toEntity())

  override suspend fun getDraftForChapter(chapterId: String): EditorDraftCheckpoint? =
    draftDao.getDraftForChapter(chapterId)?.toDomain()

  override suspend fun clearDraftForChapter(chapterId: String) =
    draftDao.deleteDraftForChapter(chapterId)
}

class RoomCategoryRepository(private val categoryDao: CategoryDao) : CategoryRepository {
  override fun observeCategories(): Flow<List<Category>> =
    categoryDao.observeCategories().map { list -> list.map { it.toDomain() } }

  override suspend fun upsertCategory(category: Category) =
    categoryDao.upsertCategory(category.toEntity())

  override suspend fun deleteCategory(categoryId: String) =
    categoryDao.deleteCategoryById(categoryId)
}

class RoomTemplateRepository(private val templateDao: TemplateDao) : TemplateRepository {
  override fun observeTemplates(): Flow<List<BookTemplate>> =
    templateDao.observeTemplates().map { list -> list.map { it.toDomain() } }

  override suspend fun upsertTemplate(template: BookTemplate) =
    templateDao.upsertTemplate(template.toEntity())

  override suspend fun deleteCustomTemplate(templateId: String) =
    templateDao.deleteCustomTemplateById(templateId)

  suspend fun ensureBuiltInTemplatesSeeded() {
    if (templateDao.countTemplates() == 0) {
      templateDao.insertBuiltInTemplates(DefaultTemplatesSeeder.builtInTemplates())
    }
  }
}

class RoomCoverDesignRepository(private val coverDesignDao: CoverDesignDao) :
  CoverDesignRepository {
  override fun observeCovers(): Flow<List<CoverDesign>> =
    coverDesignDao.observeCovers().map { list -> list.map { it.toDomain() } }

  override fun observeCoverTemplates(): Flow<List<CoverDesign>> =
    coverDesignDao.observeCoverTemplates().map { list -> list.map { it.toDomain() } }

  override fun observeCoverById(coverId: String): Flow<CoverDesign?> =
    coverDesignDao.observeCoverById(coverId).map { it?.toDomain() }

  override suspend fun getCoverById(coverId: String): CoverDesign? =
    coverDesignDao.getCoverById(coverId)?.toDomain()

  override suspend fun upsertCover(cover: CoverDesign) =
    coverDesignDao.upsertCover(cover.toEntity())

  override suspend fun duplicateCover(
    sourceId: String,
    newId: String,
    copyName: String,
    asTemplate: Boolean,
  ): CoverDesign? {
    val source = coverDesignDao.getCoverById(sourceId) ?: return null
    val now = System.currentTimeMillis()
    val copy =
      source.copy(
        id = newId,
        name = copyName,
        isTemplate = asTemplate,
        isBuiltIn = false,
        createdAtMillis = now,
        updatedAtMillis = now,
      )
    coverDesignDao.upsertCover(copy)
    return copy.toDomain()
  }

  override suspend fun deleteCover(coverId: String) = coverDesignDao.deleteCoverById(coverId)

  suspend fun ensureBuiltInCoverTemplatesSeeded() {
    if (coverDesignDao.countBuiltInTemplates() == 0) {
      coverDesignDao.insertBuiltInCoverTemplates(DefaultCoverTemplatesSeeder.builtInCoverTemplates())
    }
  }
}

class RoomBookmarkRepository(
  private val bookmarkDao: BookmarkDao,
) : BookmarkRepository {
  override fun observeAllBookmarks(): Flow<List<Bookmark>> =
    bookmarkDao.observeAllBookmarks().map { list -> list.map { it.toDomain() } }

  override fun observeBookmarksForBook(bookId: String): Flow<List<Bookmark>> =
    bookmarkDao.observeBookmarksForBook(bookId).map { list -> list.map { it.toDomain() } }

  override suspend fun upsertBookmark(bookmark: Bookmark) =
    bookmarkDao.upsertBookmark(bookmark.toEntity())

  override suspend fun deleteBookmark(bookmarkId: String) =
    bookmarkDao.deleteBookmarkById(bookmarkId)
}

class RoomReadingProgressRepository(
  private val progressDao: ReadingProgressDao,
) : ReadingProgressRepository {
  override fun observeAllProgress(): Flow<List<ReadingProgress>> =
    progressDao.observeAllProgress().map { list -> list.map { it.toDomain() } }

  override fun observeProgressForBook(bookId: String): Flow<ReadingProgress?> =
    progressDao.observeProgressForBook(bookId).map { it?.toDomain() }

  override suspend fun getProgressForBook(bookId: String): ReadingProgress? =
    progressDao.getProgressForBook(bookId)?.toDomain()

  override suspend fun upsertProgress(progress: ReadingProgress) =
    progressDao.upsertProgress(progress.toEntity())
}

class RoomSearchRepository(
  private val database: InkVaultDatabase,
  private val searchHistoryDao: SearchHistoryDao,
) : SearchRepository {
  override suspend fun search(options: SearchQueryOptions): List<SearchHit> =
    withContext(Dispatchers.IO) {
      FtsSearchEngine.search(database.openHelper.readableDatabase, options)
    }

  override suspend fun rebuildFtsIndex() =
    withContext(Dispatchers.IO) {
      FtsSearchEngine.rebuildAll(database.openHelper.writableDatabase)
    }

  override suspend fun getIndexedChapterCount(): Int =
    withContext(Dispatchers.IO) {
      FtsSearchEngine.countIndexedChapters(database.openHelper.readableDatabase)
    }

  override fun observeSearchHistory(limit: Int): Flow<List<SearchHistoryEntry>> =
    searchHistoryDao.observeSearchHistory(limit).map { list -> list.map { it.toDomain() } }

  override suspend fun recordSearchHistory(entry: SearchHistoryEntry) {
    database.withTransaction {
      searchHistoryDao.deleteByNormalizedQuery(entry.normalizedQuery)
      searchHistoryDao.upsertHistory(entry.toEntity())
    }
  }

  override suspend fun deleteSearchHistory(historyId: String) =
    searchHistoryDao.deleteHistoryById(historyId)

  override suspend fun clearSearchHistory() = searchHistoryDao.clearHistory()
}

class RoomCaptureRepository(
  private val captureDao: CaptureDao,
) : CaptureRepository {
  override fun observeCaptures(): Flow<List<CaptureItem>> =
    captureDao.observeCaptures().map { list -> list.map { it.toDomain() } }

  override suspend fun getCaptureById(captureId: String): CaptureItem? =
    captureDao.getCaptureById(captureId)?.toDomain()

  override suspend fun upsertCapture(item: CaptureItem) = captureDao.upsertCapture(item.toEntity())

  override suspend fun markMovedToChapter(captureId: String, bookId: String, chapterId: String) =
    captureDao.markMovedToChapter(
      captureId = captureId,
      bookId = bookId,
      chapterId = chapterId,
      updatedAtMillis = System.currentTimeMillis(),
    )

  override suspend fun deleteCapture(captureId: String) = captureDao.deleteCaptureById(captureId)
}

object DefaultCoverTemplatesSeeder {
  fun builtInCoverTemplates(nowMillis: Long = System.currentTimeMillis()): List<CoverDesignEntity> {
    fun buildTemplate(
      id: String,
      name: String,
      primaryHex: String,
      secondaryHex: String,
      accentHex: String,
      textHex: String,
      script: ScriptDirection,
      ornament: CoverOrnamentKind,
      sampleTitle: String,
      sampleSubtitle: String,
    ): CoverDesignEntity {
      val doc =
        CoverDocumentCodec.createStarterDocument(
          title = sampleTitle,
          subtitle = sampleSubtitle,
          author = "Author Name",
          primaryScript = script,
          primaryHex = primaryHex,
          secondaryHex = secondaryHex,
          accentHex = accentHex,
          textHex = textHex,
          ornamentKind = ornament,
        )
      return CoverDesignEntity(
        id = id,
        name = name,
        backgroundHex = primaryHex,
        accentHex = accentHex,
        isTemplate = true,
        isBuiltIn = true,
        layersJson = CoverDocumentCodec.encode(doc),
        thumbnailPath = null,
        createdAtMillis = nowMillis,
        updatedAtMillis = nowMillis,
      )
    }

    return listOf(
      buildTemplate(
        id = "cover_tpl_obsidian_gold",
        name = "Obsidian & Gold",
        primaryHex = "#121318",
        secondaryHex = "#282012",
        accentHex = "#C8A252",
        textHex = "#F2EFE9",
        script = ScriptDirection.MIXED,
        ornament = CoverOrnamentKind.GOLD_DOUBLE_BORDER,
        sampleTitle = "Kulliyat-e-Sukhan",
        sampleSubtitle = "Selected Poetry & Thoughts",
      ),
      buildTemplate(
        id = "cover_tpl_emerald_diwan",
        name = "Royal Emerald Diwan",
        primaryHex = "#0D231C",
        secondaryHex = "#183B2E",
        accentHex = "#D7B462",
        textHex = "#F5F2EA",
        script = ScriptDirection.URDU_RTL,
        ornament = CoverOrnamentKind.CRESCENT_MEDALLION,
        sampleTitle = "دیوانِ سخن",
        sampleSubtitle = "غزلیات و نظمیں",
      ),
      buildTemplate(
        id = "cover_tpl_ivory_classic",
        name = "Warm Ivory Classic",
        primaryHex = "#FAF6EC",
        secondaryHex = "#EBE1CD",
        accentHex = "#9E7828",
        textHex = "#1A1917",
        script = ScriptDirection.ENGLISH_LTR,
        ornament = CoverOrnamentKind.CORNER_FILIGREE,
        sampleTitle = "Collected Letters",
        sampleSubtitle = "Personal Reflections",
      ),
      buildTemplate(
        id = "cover_tpl_crimson_shayari",
        name = "Crimson Velvet",
        primaryHex = "#2D1016",
        secondaryHex = "#16070A",
        accentHex = "#E2BF73",
        textHex = "#F6EFE8",
        script = ScriptDirection.URDU_RTL,
        ornament = CoverOrnamentKind.DIAMOND_CREST,
        sampleTitle = "شامِ غزل",
        sampleSubtitle = "منتخب اشعار",
      ),
      buildTemplate(
        id = "cover_tpl_midnight_sapphire",
        name = "Midnight Sapphire",
        primaryHex = "#0F172A",
        secondaryHex = "#1C2942",
        accentHex = "#C8A252",
        textHex = "#F1EFEA",
        script = ScriptDirection.ENGLISH_LTR,
        ornament = CoverOrnamentKind.CORNER_FILIGREE,
        sampleTitle = "Chronicles of Dusk",
        sampleSubtitle = "A Novel in Three Acts",
      ),
      buildTemplate(
        id = "cover_tpl_sepia_vellum",
        name = "Aged Sepia Vellum",
        primaryHex = "#EFE2C6",
        secondaryHex = "#DCC59B",
        accentHex = "#7E5B1E",
        textHex = "#2C2014",
        script = ScriptDirection.MIXED,
        ornament = CoverOrnamentKind.GOLD_DOUBLE_BORDER,
        sampleTitle = "Private Journal",
        sampleSubtitle = "Marginalia & Notes",
      ),
    )
  }
}

object DefaultTemplatesSeeder {
  fun builtInTemplates(nowMillis: Long = System.currentTimeMillis()): List<TemplateEntity> =
    listOf(
      TemplateEntity(
        id = "builtin_blank",
        name = "Blank Book",
        kind = BookTemplateKind.BLANK_BOOK,
        description = "Clean canvas ready for any language or layout.",
        defaultScript = ScriptDirection.MIXED,
        defaultFontId = "inter",
        initialDocumentJson = """{"type":"doc","content":[{"type":"paragraph"}]}""",
        isBuiltIn = true,
        createdAtMillis = nowMillis,
        updatedAtMillis = nowMillis,
      ),
      TemplateEntity(
        id = "builtin_poetry",
        name = "Poetry Collection",
        kind = BookTemplateKind.POETRY_COLLECTION,
        description = "Centered verse stanzas with generous line height for Urdu & English poetry.",
        defaultScript = ScriptDirection.URDU_RTL,
        defaultFontId = "noto_nastaliq_urdu",
        initialDocumentJson = """{"type":"doc","content":[{"type":"heading","attrs":{"level":1,"dir":"auto"}},{"type":"paragraph","attrs":{"dir":"rtl"}}]}""",
        isBuiltIn = true,
        createdAtMillis = nowMillis,
        updatedAtMillis = nowMillis,
      ),
      TemplateEntity(
        id = "builtin_shayari",
        name = "Shayari Collection",
        kind = BookTemplateKind.SHAYARI_COLLECTION,
        description = "Couplets, Ghazals, and Nazms formatted with Nastaliq rhythm and stanza spacing.",
        defaultScript = ScriptDirection.URDU_RTL,
        defaultFontId = "noto_nastaliq_urdu",
        initialDocumentJson = """{"type":"doc","content":[{"type":"heading","attrs":{"level":2,"dir":"rtl"}},{"type":"paragraph","attrs":{"dir":"rtl"}}]}""",
        isBuiltIn = true,
        createdAtMillis = nowMillis,
        updatedAtMillis = nowMillis,
      ),
      TemplateEntity(
        id = "builtin_quotes",
        name = "Quotes Collection",
        kind = BookTemplateKind.QUOTES_COLLECTION,
        description = "Blockquote entries with attribution captions and clean dividers.",
        defaultScript = ScriptDirection.MIXED,
        defaultFontId = "playfair_display",
        initialDocumentJson = """{"type":"doc","content":[{"type":"blockquote","content":[{"type":"paragraph"}]}]}""",
        isBuiltIn = true,
        createdAtMillis = nowMillis,
        updatedAtMillis = nowMillis,
      ),
      TemplateEntity(
        id = "builtin_story_novel",
        name = "Story / Novel",
        kind = BookTemplateKind.STORY_NOVEL,
        description = "Chaptered manuscript structure with serif readability and page breaks.",
        defaultScript = ScriptDirection.ENGLISH_LTR,
        defaultFontId = "playfair_display",
        initialDocumentJson = """{"type":"doc","content":[{"type":"heading","attrs":{"level":1}},{"type":"paragraph"}]}""",
        isBuiltIn = true,
        createdAtMillis = nowMillis,
        updatedAtMillis = nowMillis,
      ),
      TemplateEntity(
        id = "builtin_journal",
        name = "Personal Journal",
        kind = BookTemplateKind.PERSONAL_JOURNAL,
        description = "Dated reflections and private thoughts with flexible mixed-script blocks.",
        defaultScript = ScriptDirection.MIXED,
        defaultFontId = "inter",
        initialDocumentJson = """{"type":"doc","content":[{"type":"heading","attrs":{"level":2}},{"type":"paragraph"}]}""",
        isBuiltIn = true,
        createdAtMillis = nowMillis,
        updatedAtMillis = nowMillis,
      ),
      TemplateEntity(
        id = "builtin_notes",
        name = "Notes Collection",
        kind = BookTemplateKind.NOTES_COLLECTION,
        description = "Structured bulleted and numbered research notes.",
        defaultScript = ScriptDirection.MIXED,
        defaultFontId = "inter",
        initialDocumentJson = """{"type":"doc","content":[{"type":"bulletList","content":[{"type":"listItem","content":[{"type":"paragraph"}]}]}]}""",
        isBuiltIn = true,
        createdAtMillis = nowMillis,
        updatedAtMillis = nowMillis,
      ),
    )
}

internal fun BookEntity.toDomain() =
  Book(
    id = id,
    title = title,
    subtitle = subtitle,
    author = author,
    categoryId = categoryId,
    description = description,
    status = status,
    primaryScript = primaryScript,
    defaultFontId = defaultFontId,
    coverDesignId = coverDesignId,
    pageCountEstimate = pageCountEstimate,
    sortOrder = sortOrder,
    syncEnabled = syncEnabled,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    deletedAtMillis = deletedAtMillis,
  )

internal fun Book.toEntity() =
  BookEntity(
    id = id,
    title = title,
    subtitle = subtitle,
    author = author,
    categoryId = categoryId,
    description = description,
    status = status,
    primaryScript = primaryScript,
    defaultFontId = defaultFontId,
    coverDesignId = coverDesignId,
    pageCountEstimate = pageCountEstimate,
    sortOrder = sortOrder,
    syncEnabled = syncEnabled,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    deletedAtMillis = deletedAtMillis,
  )

internal fun ChapterEntity.toDomain() =
  Chapter(
    id = id,
    bookId = bookId,
    title = title,
    orderIndex = orderIndex,
    contentJson = contentJson,
    plainTextPreview = plainTextPreview,
    wordCount = wordCount,
    scriptDirection = scriptDirection,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
  )

internal fun Chapter.toEntity(): ChapterEntity {
  val fullText =
    runCatching {
        RichDocumentCodec.extractAllSearchableText(
          RichDocumentCodec.decodeFromTipTapJson(contentJson)
        )
      }
      .getOrDefault("")
      .ifBlank { plainTextPreview }
  return ChapterEntity(
    id = id,
    bookId = bookId,
    title = title,
    orderIndex = orderIndex,
    contentJson = contentJson,
    plainTextPreview = plainTextPreview,
    normalizedSearchText = UrduNormalizer.buildSearchTokens("$title $fullText"),
    wordCount = wordCount,
    scriptDirection = scriptDirection,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
  )
}

internal fun CategoryEntity.toDomain() =
  Category(
    id = id,
    name = name,
    localizedUrduName = localizedUrduName,
    sortOrder = sortOrder,
    createdAtMillis = createdAtMillis,
  )

internal fun Category.toEntity() =
  CategoryEntity(
    id = id,
    name = name,
    localizedUrduName = localizedUrduName,
    sortOrder = sortOrder,
    createdAtMillis = createdAtMillis,
  )

internal fun TemplateEntity.toDomain() =
  BookTemplate(
    id = id,
    name = name,
    kind = kind,
    description = description,
    defaultScript = defaultScript,
    defaultFontId = defaultFontId,
    initialDocumentJson = initialDocumentJson,
    isBuiltIn = isBuiltIn,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
  )

internal fun BookTemplate.toEntity() =
  TemplateEntity(
    id = id,
    name = name,
    kind = kind,
    description = description,
    defaultScript = defaultScript,
    defaultFontId = defaultFontId,
    initialDocumentJson = initialDocumentJson,
    isBuiltIn = isBuiltIn,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
  )

internal fun CoverDesignEntity.toDomain() =
  CoverDesign(
    id = id,
    name = name,
    backgroundHex = backgroundHex,
    accentHex = accentHex,
    isTemplate = isTemplate,
    isBuiltIn = isBuiltIn,
    layersJson = layersJson,
    thumbnailPath = thumbnailPath,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
  )

internal fun CoverDesign.toEntity() =
  CoverDesignEntity(
    id = id,
    name = name,
    backgroundHex = backgroundHex,
    accentHex = accentHex,
    isTemplate = isTemplate,
    isBuiltIn = isBuiltIn,
    layersJson = layersJson,
    thumbnailPath = thumbnailPath,
    createdAtMillis = if (createdAtMillis == 0L) updatedAtMillis else createdAtMillis,
    updatedAtMillis = updatedAtMillis,
  )

internal fun VersionSnapshotEntity.toDomain() =
  VersionSnapshot(
    id = id,
    bookId = bookId,
    chapterId = chapterId,
    label = label,
    isAutoSnapshot = isAutoSnapshot,
    snapshotJson = snapshotJson,
    createdAtMillis = createdAtMillis,
  )

internal fun VersionSnapshot.toEntity() =
  VersionSnapshotEntity(
    id = id,
    bookId = bookId,
    chapterId = chapterId,
    label = label,
    isAutoSnapshot = isAutoSnapshot,
    snapshotJson = snapshotJson,
    createdAtMillis = createdAtMillis,
  )

internal fun EditorDraftEntity.toDomain() =
  EditorDraftCheckpoint(
    chapterId = chapterId,
    bookId = bookId,
    chapterTitle = chapterTitle,
    contentJson = contentJson,
    updatedAtMillis = updatedAtMillis,
  )

internal fun EditorDraftCheckpoint.toEntity() =
  EditorDraftEntity(
    chapterId = chapterId,
    bookId = bookId,
    chapterTitle = chapterTitle,
    contentJson = contentJson,
    updatedAtMillis = updatedAtMillis,
  )

internal fun BookmarkEntity.toDomain() =
  Bookmark(
    id = id,
    bookId = bookId,
    chapterId = chapterId,
    pageIndex = pageIndex,
    note = note,
    createdAtMillis = createdAtMillis,
    chapterTitle = chapterTitle,
    blockId = blockId,
    charOffset = charOffset,
  )

internal fun Bookmark.toEntity() =
  BookmarkEntity(
    id = id,
    bookId = bookId,
    chapterId = chapterId,
    pageIndex = pageIndex,
    note = note,
    createdAtMillis = createdAtMillis,
    chapterTitle = chapterTitle,
    blockId = blockId,
    charOffset = charOffset,
  )

internal fun ReadingProgressEntity.toDomain() =
  ReadingProgress(
    bookId = bookId,
    lastChapterId = lastChapterId,
    lastPageIndex = lastPageIndex,
    totalPagesSnapshot = totalPagesSnapshot,
    readingMode = readingMode,
    readerTheme = readerTheme,
    fontScale = fontScale,
    lineSpacingMultiplier = lineSpacingMultiplier,
    marginPt = marginPt,
    fontOverrideId = fontOverrideId,
    totalReadingSeconds = totalReadingSeconds,
    sessionsCount = sessionsCount,
    lastReadAtMillis = lastReadAtMillis,
  )

internal fun ReadingProgress.toEntity() =
  ReadingProgressEntity(
    bookId = bookId,
    lastChapterId = lastChapterId,
    lastPageIndex = lastPageIndex,
    totalPagesSnapshot = totalPagesSnapshot,
    readingMode = readingMode,
    readerTheme = readerTheme,
    fontScale = fontScale,
    lineSpacingMultiplier = lineSpacingMultiplier,
    marginPt = marginPt,
    fontOverrideId = fontOverrideId,
    totalReadingSeconds = totalReadingSeconds,
    sessionsCount = sessionsCount,
    lastReadAtMillis = lastReadAtMillis,
  )

internal fun CaptureEntity.toDomain() =
  CaptureItem(
    id = id,
    title = title,
    body = body,
    kind = kind,
    audioPath = audioPath,
    audioDurationMillis = audioDurationMillis,
    isVoiceTranscribed = isVoiceTranscribed,
    movedToBookId = movedToBookId,
    movedToChapterId = movedToChapterId,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
  )

internal fun CaptureItem.toEntity() =
  CaptureEntity(
    id = id,
    title = title,
    body = body,
    kind = kind,
    audioPath = audioPath,
    audioDurationMillis = audioDurationMillis,
    isVoiceTranscribed = isVoiceTranscribed,
    movedToBookId = movedToBookId,
    movedToChapterId = movedToChapterId,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
  )

internal fun SearchHistoryEntity.toDomain() =
  SearchHistoryEntry(
    id = id,
    query = query,
    normalizedQuery = normalizedQuery,
    resultCount = resultCount,
    includeAliases = includeAliases,
    includeFuzzy = includeFuzzy,
    searchedAtMillis = searchedAtMillis,
  )

internal fun SearchHistoryEntry.toEntity() =
  SearchHistoryEntity(
    id = id,
    query = query,
    normalizedQuery = normalizedQuery,
    resultCount = resultCount,
    includeAliases = includeAliases,
    includeFuzzy = includeFuzzy,
    searchedAtMillis = searchedAtMillis,
  )
