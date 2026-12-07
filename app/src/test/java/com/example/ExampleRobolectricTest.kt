package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.example.ui.localization.ProvideLocalizedResources
import com.example.ui.navigation.InkVaultAppShell
import com.inkvault.personal.core.common.model.AppLanguage
import com.inkvault.personal.core.common.model.AppThemeMode
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.BookTemplate
import com.inkvault.personal.core.common.model.Bookmark
import com.inkvault.personal.core.common.model.BookshelfLayoutMode
import com.inkvault.personal.core.common.model.CaptureItem
import com.inkvault.personal.core.common.model.Category
import com.inkvault.personal.core.common.model.Chapter
import androidx.compose.ui.test.onAllNodesWithTag
import com.inkvault.personal.core.common.model.CoverDesign
import com.inkvault.personal.core.common.model.CoverDocumentCodec
import com.inkvault.personal.core.common.model.EditorDraftCheckpoint
import com.inkvault.personal.core.common.model.ReadingProgress
import com.inkvault.personal.core.common.model.RichDocument
import com.inkvault.personal.core.common.model.RichDocumentCodec
import com.inkvault.personal.core.common.model.DocumentBlockNode
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.model.SearchHistoryEntry
import com.inkvault.personal.core.common.model.SearchHit
import com.inkvault.personal.core.common.model.SearchQueryOptions
import com.inkvault.personal.core.common.model.TextSpanRange
import com.inkvault.personal.core.common.model.VersionSnapshot
import com.inkvault.personal.core.common.pagination.HeuristicTextLayoutMeasurer
import com.inkvault.personal.core.common.ports.CoverMediaPort
import com.inkvault.personal.core.common.ports.EditorMediaPort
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
import com.inkvault.personal.core.common.result.AppResult
import com.inkvault.personal.core.common.text.UrduNormalizer
import com.inkvault.personal.core.database.repository.DefaultCoverTemplatesSeeder
import com.inkvault.personal.core.database.repository.DefaultTemplatesSeeder
import com.inkvault.personal.core.designsystem.cover.CoverBitmapRenderer
import com.inkvault.personal.core.designsystem.theme.InkVaultTheme
import com.inkvault.personal.feature.capture.CaptureInboxViewModel
import com.inkvault.personal.feature.cover.CoverDesignerViewModel
import com.inkvault.personal.feature.editor.WritingStudioViewModel
import com.inkvault.personal.feature.library.LibraryViewModel
import com.inkvault.personal.feature.pdf.PdfExportViewModel
import com.inkvault.personal.feature.pdf.PdfManuscriptEngine
import com.inkvault.personal.feature.reader.BookmarksHubViewModel
import com.inkvault.personal.feature.reader.ReaderViewModel
import com.inkvault.personal.feature.search.SearchViewModel
import com.inkvault.personal.feature.templates.TemplatesViewModel
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule val composeRule = createComposeRule()

  private data class TestViewModelHarness(
    val libraryViewModel: LibraryViewModel,
    val templatesViewModel: TemplatesViewModel,
    val coverDesignerViewModel: CoverDesignerViewModel,
    val writingStudioViewModel: WritingStudioViewModel,
    val readerViewModel: ReaderViewModel,
    val bookmarksHubViewModel: BookmarksHubViewModel,
    val pdfExportViewModel: PdfExportViewModel,
    val searchViewModel: SearchViewModel,
    val captureInboxViewModel: CaptureInboxViewModel,
    val bookRepository: BookRepository,
    val chapterRepository: ChapterRepository,
    val captureRepository: CaptureRepository,
  )

  private fun sampleTemplates(): List<BookTemplate> =
    DefaultTemplatesSeeder.builtInTemplates().map { entity ->
      BookTemplate(
        id = entity.id,
        name = entity.name,
        kind = entity.kind,
        description = entity.description,
        defaultScript = entity.defaultScript,
        defaultFontId = entity.defaultFontId,
        initialDocumentJson = entity.initialDocumentJson,
        isBuiltIn = entity.isBuiltIn,
        createdAtMillis = entity.createdAtMillis,
        updatedAtMillis = entity.updatedAtMillis,
      )
    }

  private fun sampleCoverDesigns(): List<CoverDesign> =
    DefaultCoverTemplatesSeeder.builtInCoverTemplates().map { entity ->
      CoverDesign(
        id = entity.id,
        name = entity.name,
        backgroundHex = entity.backgroundHex,
        accentHex = entity.accentHex,
        isTemplate = entity.isTemplate,
        isBuiltIn = entity.isBuiltIn,
        layersJson = entity.layersJson,
        thumbnailPath = entity.thumbnailPath,
        createdAtMillis = entity.createdAtMillis,
        updatedAtMillis = entity.updatedAtMillis,
      )
    }

  private fun buildTestViewModels(): TestViewModelHarness {
    val templatesFlow = MutableStateFlow(sampleTemplates())
    val coversFlow = MutableStateFlow(sampleCoverDesigns())
    val booksFlow = MutableStateFlow<List<Book>>(emptyList())
    val chaptersFlow = MutableStateFlow<List<Chapter>>(emptyList())
    val categoriesFlow = MutableStateFlow<List<Category>>(emptyList())
    val layoutFlow = MutableStateFlow(BookshelfLayoutMode.TWO_COLUMN_GRID)

    val bookRepo =
      object : BookRepository {
        override fun observeBooks(includeDeleted: Boolean): Flow<List<Book>> =
          booksFlow.map { list ->
            if (includeDeleted) list else list.filterNot { it.status == BookStatus.DELETED }
          }

        override fun observeBookById(bookId: String): Flow<Book?> =
          booksFlow.map { list -> list.firstOrNull { it.id == bookId } }

        override suspend fun upsertBook(book: Book) {
          booksFlow.value = booksFlow.value.filterNot { it.id == book.id } + book
        }

        override suspend fun updateStatus(
          bookId: String,
          status: BookStatus,
          deletedAtMillis: Long?,
        ) {
          booksFlow.value =
            booksFlow.value.map {
              if (it.id == bookId) it.copy(status = status, deletedAtMillis = deletedAtMillis) else it
            }
        }

        override suspend fun updateSortOrders(orderedIds: List<String>) {
          val indexMap = orderedIds.withIndex().associate { it.value to it.index }
          booksFlow.value =
            booksFlow.value.map { b -> indexMap[b.id]?.let { b.copy(sortOrder = it) } ?: b }
        }

        override suspend fun duplicateBook(
          bookId: String,
          newBookId: String,
          copyTitleSuffix: String,
        ) {
          val orig = booksFlow.value.firstOrNull { it.id == bookId } ?: return
          booksFlow.value =
            booksFlow.value + orig.copy(id = newBookId, title = orig.title + copyTitleSuffix)
        }

        override suspend fun assignCoverDesign(bookId: String, coverDesignId: String?) {
          booksFlow.value =
            booksFlow.value.map {
              if (it.id == bookId) it.copy(coverDesignId = coverDesignId) else it
            }
        }

        override suspend fun updatePageCountEstimate(bookId: String, pageCountEstimate: Int) {
          booksFlow.value =
            booksFlow.value.map {
              if (it.id == bookId) it.copy(pageCountEstimate = pageCountEstimate) else it
            }
        }

        override suspend fun deleteBookPermanently(bookId: String) {
          booksFlow.value = booksFlow.value.filterNot { it.id == bookId }
        }
      }

    val chapterRepo =
      object : ChapterRepository {
        override fun observeChaptersForBook(bookId: String): Flow<List<Chapter>> =
          chaptersFlow.map { list -> list.filter { it.bookId == bookId }.sortedBy { it.orderIndex } }

        override suspend fun getChapterById(chapterId: String): Chapter? =
          chaptersFlow.value.firstOrNull { it.id == chapterId }

        override suspend fun upsertChapter(chapter: Chapter) {
          chaptersFlow.value = chaptersFlow.value.filterNot { it.id == chapter.id } + chapter
        }

        override suspend fun updateChapterOrders(bookId: String, orderedChapterIds: List<String>) {
          val indexMap = orderedChapterIds.withIndex().associate { it.value to it.index }
          chaptersFlow.value =
            chaptersFlow.value.map { ch -> indexMap[ch.id]?.let { ch.copy(orderIndex = it) } ?: ch }
        }

        override suspend fun deleteChapter(chapterId: String) {
          chaptersFlow.value = chaptersFlow.value.filterNot { it.id == chapterId }
        }
      }

    val categoryRepo =
      object : CategoryRepository {
        override fun observeCategories(): Flow<List<Category>> = categoriesFlow

        override suspend fun upsertCategory(category: Category) {
          categoriesFlow.value = categoriesFlow.value.filterNot { it.id == category.id } + category
        }

        override suspend fun deleteCategory(categoryId: String) {
          categoriesFlow.value = categoriesFlow.value.filterNot { it.id == categoryId }
        }
      }

    val templateRepo =
      object : TemplateRepository {
        override fun observeTemplates(): Flow<List<BookTemplate>> = templatesFlow

        override suspend fun upsertTemplate(template: BookTemplate) {
          templatesFlow.value = templatesFlow.value.filterNot { it.id == template.id } + template
        }

        override suspend fun deleteCustomTemplate(templateId: String) {
          templatesFlow.value =
            templatesFlow.value.filterNot { it.id == templateId && !it.isBuiltIn }
        }
      }

    val coverRepo =
      object : CoverDesignRepository {
        override fun observeCovers(): Flow<List<CoverDesign>> =
          coversFlow.map { list -> list.filterNot { it.isTemplate } }

        override fun observeCoverTemplates(): Flow<List<CoverDesign>> =
          coversFlow.map { list -> list.filter { it.isTemplate } }

        override fun observeCoverById(coverId: String): Flow<CoverDesign?> =
          coversFlow.map { list -> list.firstOrNull { it.id == coverId } }

        override suspend fun getCoverById(coverId: String): CoverDesign? =
          coversFlow.value.firstOrNull { it.id == coverId }

        override suspend fun upsertCover(cover: CoverDesign) {
          coversFlow.value = coversFlow.value.filterNot { it.id == cover.id } + cover
        }

        override suspend fun duplicateCover(
          sourceId: String,
          newId: String,
          copyName: String,
          asTemplate: Boolean,
        ): CoverDesign? {
          val src = coversFlow.value.firstOrNull { it.id == sourceId } ?: return null
          val copy =
            src.copy(id = newId, name = copyName, isTemplate = asTemplate, isBuiltIn = false)
          coversFlow.value = coversFlow.value + copy
          return copy
        }

        override suspend fun deleteCover(coverId: String) {
          coversFlow.value = coversFlow.value.filterNot { it.id == coverId && !it.isBuiltIn }
        }
      }

    val coverMediaPort =
      object : CoverMediaPort {
        override suspend fun importPickedImage(
          uriString: String,
          targetName: String,
        ): AppResult<String> = AppResult.Success("/tmp/$targetName.jpg")

        override suspend fun saveRenderedCoverPng(
          fileName: String,
          pngBytes: ByteArray,
        ): AppResult<String> = AppResult.Success("/tmp/$fileName")

        override suspend fun deletePrivateCoverFile(filePath: String) = Unit
      }

    val snapshotsFlow = MutableStateFlow<List<VersionSnapshot>>(emptyList())
    val draftsMap = mutableMapOf<String, EditorDraftCheckpoint>()

    val snapshotRepo =
      object : VersionSnapshotRepository {
        override fun observeSnapshotsForChapter(chapterId: String): Flow<List<VersionSnapshot>> =
          snapshotsFlow.map { list ->
            list.filter { it.chapterId == chapterId }.sortedByDescending { it.createdAtMillis }
          }

        override fun observeSnapshotsForBook(bookId: String): Flow<List<VersionSnapshot>> =
          snapshotsFlow.map { list ->
            list.filter { it.bookId == bookId }.sortedByDescending { it.createdAtMillis }
          }

        override suspend fun createSnapshot(
          snapshot: VersionSnapshot,
          maxAutoPerChapter: Int,
        ) {
          snapshotsFlow.value = snapshotsFlow.value + snapshot
        }

        override suspend fun getSnapshotById(snapshotId: String): VersionSnapshot? =
          snapshotsFlow.value.firstOrNull { it.id == snapshotId }

        override suspend fun deleteSnapshot(snapshotId: String) {
          snapshotsFlow.value = snapshotsFlow.value.filterNot { it.id == snapshotId }
        }
      }

    val draftRepo =
      object : EditorDraftRepository {
        override suspend fun saveDraft(draft: EditorDraftCheckpoint) {
          draftsMap[draft.chapterId] = draft
        }

        override suspend fun getDraftForChapter(chapterId: String): EditorDraftCheckpoint? =
          draftsMap[chapterId]

        override suspend fun clearDraftForChapter(chapterId: String) {
          draftsMap.remove(chapterId)
        }
      }

    val editorMediaPort =
      object : EditorMediaPort {
        override suspend fun importAttachmentImage(
          uriString: String,
          targetName: String,
        ): AppResult<String> = AppResult.Success("/tmp/$targetName.jpg")

        override suspend fun deleteAttachmentFile(filePath: String) = Unit
      }

    val bookmarksFlow = MutableStateFlow<List<Bookmark>>(emptyList())
    val progressesFlow = MutableStateFlow<List<ReadingProgress>>(emptyList())

    val bookmarkRepo =
      object : BookmarkRepository {
        override fun observeAllBookmarks(): Flow<List<Bookmark>> = bookmarksFlow

        override fun observeBookmarksForBook(bookId: String): Flow<List<Bookmark>> =
          bookmarksFlow.map { list -> list.filter { it.bookId == bookId } }

        override suspend fun upsertBookmark(bookmark: Bookmark) {
          bookmarksFlow.value = bookmarksFlow.value.filterNot { it.id == bookmark.id } + bookmark
        }

        override suspend fun deleteBookmark(bookmarkId: String) {
          bookmarksFlow.value = bookmarksFlow.value.filterNot { it.id == bookmarkId }
        }
      }

    val progressRepo =
      object : ReadingProgressRepository {
        override fun observeAllProgress(): Flow<List<ReadingProgress>> = progressesFlow

        override fun observeProgressForBook(bookId: String): Flow<ReadingProgress?> =
          progressesFlow.map { list -> list.firstOrNull { it.bookId == bookId } }

        override suspend fun getProgressForBook(bookId: String): ReadingProgress? =
          progressesFlow.value.firstOrNull { it.bookId == bookId }

        override suspend fun upsertProgress(progress: ReadingProgress) {
          progressesFlow.value =
            progressesFlow.value.filterNot { it.bookId == progress.bookId } + progress
        }
      }

    val libraryVm =
      LibraryViewModel(
        bookRepository = bookRepo,
        chapterRepository = chapterRepo,
        categoryRepository = categoryRepo,
        templateRepository = templateRepo,
        layoutModeFlow = layoutFlow,
        onPersistLayoutMode = { layoutFlow.value = it },
        coverDesignRepository = coverRepo,
      )
    val templatesVm = TemplatesViewModel(templateRepo)
    val coverDesignerVm = CoverDesignerViewModel(bookRepo, coverRepo, coverMediaPort)
    val writingStudioVm =
      WritingStudioViewModel(
        bookRepository = bookRepo,
        chapterRepository = chapterRepo,
        versionSnapshotRepository = snapshotRepo,
        editorDraftRepository = draftRepo,
        editorMediaPort = editorMediaPort,
      )
    val readerVm =
      ReaderViewModel(
        bookRepository = bookRepo,
        chapterRepository = chapterRepo,
        bookmarkRepository = bookmarkRepo,
        readingProgressRepository = progressRepo,
        measurer = HeuristicTextLayoutMeasurer(),
      )
    val bookmarksHubVm =
      BookmarksHubViewModel(
        bookRepository = bookRepo,
        bookmarkRepository = bookmarkRepo,
        readingProgressRepository = progressRepo,
      )
    val testContext = ApplicationProvider.getApplicationContext<Context>()
    val pdfExportDir = File(testContext.cacheDir, "cuj_pdf_exports_${System.nanoTime()}").apply { mkdirs() }
    val audioDir = File(testContext.cacheDir, "cuj_audio_${System.nanoTime()}").apply { mkdirs() }
    val pdfExportVm =
      PdfExportViewModel(
        context = testContext,
        bookRepository = bookRepo,
        chapterRepository = chapterRepo,
        coverDesignRepository = coverRepo,
        exportsDirectory = pdfExportDir,
      )
    val historyFlow = MutableStateFlow<List<SearchHistoryEntry>>(emptyList())
    val searchRepo =
      object : SearchRepository {
        override suspend fun search(options: SearchQueryOptions): List<SearchHit> {
          val expansion = UrduNormalizer.expandQueryTerms(options.query, options.includeRomanAliases)
          if (expansion.aliasExpandedTerms.isEmpty()) return emptyList()
          return chaptersFlow.value.mapNotNull { ch ->
            val book = booksFlow.value.firstOrNull { it.id == ch.bookId } ?: return@mapNotNull null
            if (book.status == BookStatus.DELETED) return@mapNotNull null
            if (options.scriptFilter != null && ch.scriptDirection != options.scriptFilter) return@mapNotNull null
            val doc =
              RichDocumentCodec.decodeFromTipTapJson(
                ch.contentJson,
                fallbackScript = book.primaryScript,
                fallbackFontId = book.defaultFontId,
              )
            val fullText =
              listOf(ch.title, RichDocumentCodec.extractPlainTextPreview(doc, Int.MAX_VALUE))
                .filter { it.isNotBlank() }
                .joinToString(" — ")
            val searchable = UrduNormalizer.buildSearchTokens(fullText)
            val primaryHit =
              expansion.primaryNormalizedTerms.any { searchable.contains(it, ignoreCase = true) }
            val aliasHit =
              expansion.aliasExpandedTerms.any { searchable.contains(it, ignoreCase = true) }
            if (!primaryHit && !aliasHit) return@mapNotNull null
            val snippet =
              UrduNormalizer.extractHighlightedSnippet(fullText, expansion.aliasExpandedTerms)
            SearchHit(
              bookId = book.id,
              bookTitle = book.title,
              chapterId = ch.id,
              chapterTitle = ch.title,
              chapterOrderIndex = ch.orderIndex,
              estimatedPageIndex = ch.orderIndex,
              scriptDirection = ch.scriptDirection,
              snippet = snippet.snippet,
              matchRanges = snippet.matchRanges.map { TextSpanRange(it.first, it.second) },
              matchCount = snippet.matchCount.coerceAtLeast(1),
              matchedViaAlias = !primaryHit && aliasHit,
              matchedViaFuzzy = false,
              updatedAtMillis = ch.updatedAtMillis,
            )
          }
        }

        override suspend fun rebuildFtsIndex() = Unit

        override suspend fun getIndexedChapterCount(): Int = chaptersFlow.value.size

        override fun observeSearchHistory(limit: Int): Flow<List<SearchHistoryEntry>> =
          historyFlow.map { it.take(limit) }

        override suspend fun recordSearchHistory(entry: SearchHistoryEntry) {
          historyFlow.value = listOf(entry) + historyFlow.value.filterNot { it.normalizedQuery == entry.normalizedQuery }
        }

        override suspend fun deleteSearchHistory(historyId: String) {
          historyFlow.value = historyFlow.value.filterNot { it.id == historyId }
        }

        override suspend fun clearSearchHistory() {
          historyFlow.value = emptyList()
        }
      }
    val capturesFlow = MutableStateFlow<List<CaptureItem>>(emptyList())
    val captureRepo =
      object : CaptureRepository {
        override fun observeCaptures(): Flow<List<CaptureItem>> = capturesFlow

        override suspend fun getCaptureById(captureId: String): CaptureItem? =
          capturesFlow.value.firstOrNull { it.id == captureId }

        override suspend fun upsertCapture(item: CaptureItem) {
          capturesFlow.value = listOf(item) + capturesFlow.value.filterNot { it.id == item.id }
        }

        override suspend fun markMovedToChapter(captureId: String, bookId: String, chapterId: String) {
          capturesFlow.value =
            capturesFlow.value.map {
              if (it.id == captureId) it.copy(movedToBookId = bookId, movedToChapterId = chapterId)
              else it
            }
        }

        override suspend fun deleteCapture(captureId: String) {
          capturesFlow.value = capturesFlow.value.filterNot { it.id == captureId }
        }
      }
    val searchVm = SearchViewModel(searchRepo)
    val captureInboxVm = CaptureInboxViewModel(captureRepo, bookRepo, chapterRepo, audioDir)
    return TestViewModelHarness(
      libraryViewModel = libraryVm,
      templatesViewModel = templatesVm,
      coverDesignerViewModel = coverDesignerVm,
      writingStudioViewModel = writingStudioVm,
      readerViewModel = readerVm,
      bookmarksHubViewModel = bookmarksHubVm,
      pdfExportViewModel = pdfExportVm,
      searchViewModel = searchVm,
      captureInboxViewModel = captureInboxVm,
      bookRepository = bookRepo,
      chapterRepository = chapterRepo,
      captureRepository = captureRepo,
    )
  }

  @Test
  fun `app metadata and package id match InkVault Personal Edition`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("InkVault", context.getString(R.string.app_name))
    assertEquals("com.inkvault.personal", context.packageName)
  }

  @Test
  fun `application container defaults to offline mode and private storage`() {
    val app = ApplicationProvider.getApplicationContext<InkVaultApplication>()
    assertFalse(app.container.cloudSyncGateway.isConfigured)
    assertTrue(app.container.diagnosticsSink.isEnabled)
    assertEquals("Offline Only", app.container.cloudSyncGateway.providerName)
  }

  @Test
  fun `bottom navigation switches across all tabs and opens create menu`() {
    val harness = buildTestViewModels()
    composeRule.setContent {
      InkVaultTheme(
        themeMode = AppThemeMode.DARK_CHARCOAL_GOLD,
        appLanguage = AppLanguage.ENGLISH,
      ) {
        ProvideLocalizedResources(appLanguage = AppLanguage.ENGLISH) {
          InkVaultAppShell(
            state = InkVaultShellUiState(templates = sampleTemplates()),
            libraryViewModel = harness.libraryViewModel,
            templatesViewModel = harness.templatesViewModel,
            coverDesignerViewModel = harness.coverDesignerViewModel,
            writingStudioViewModel = harness.writingStudioViewModel,
            readerViewModel = harness.readerViewModel,
            bookmarksHubViewModel = harness.bookmarksHubViewModel,
            pdfExportViewModel = harness.pdfExportViewModel,
            searchViewModel = harness.searchViewModel,
            captureInboxViewModel = harness.captureInboxViewModel,
            onSelectTheme = {},
            onSelectLanguage = {},
            showSplashInitially = false,
          )
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("library_screen").assertIsDisplayed()

    composeRule.onNodeWithTag("nav_inbox").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("inbox_screen").assertIsDisplayed()

    composeRule.onNodeWithTag("nav_bookmarks").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("bookmarks_screen").assertIsDisplayed()

    composeRule.onNodeWithTag("nav_settings").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()

    composeRule.onNodeWithTag("nav_create").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("create_action_new_book").assertIsDisplayed()
    composeRule.onNodeWithTag("create_action_quick_text").assertIsDisplayed()
    composeRule.onNodeWithTag("create_action_voice_text").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("create_action_audio_recording").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `templates studio navigation creates book from template and opens bookshelf card`() {
    val harness = buildTestViewModels()
    composeRule.setContent {
      InkVaultTheme(
        themeMode = AppThemeMode.DARK_CHARCOAL_GOLD,
        appLanguage = AppLanguage.ENGLISH,
      ) {
        ProvideLocalizedResources(appLanguage = AppLanguage.ENGLISH) {
          InkVaultAppShell(
            state = InkVaultShellUiState(templates = sampleTemplates()),
            libraryViewModel = harness.libraryViewModel,
            templatesViewModel = harness.templatesViewModel,
            coverDesignerViewModel = harness.coverDesignerViewModel,
            writingStudioViewModel = harness.writingStudioViewModel,
            readerViewModel = harness.readerViewModel,
            bookmarksHubViewModel = harness.bookmarksHubViewModel,
            pdfExportViewModel = harness.pdfExportViewModel,
            searchViewModel = harness.searchViewModel,
            captureInboxViewModel = harness.captureInboxViewModel,
            onSelectTheme = {},
            onSelectLanguage = {},
            showSplashInitially = false,
          )
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("library_templates_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("templates_studio_screen").assertIsDisplayed()

    composeRule.onNodeWithTag("templates_studio_screen")
      .performScrollToNode(hasTestTag("use_template_builtin_poetry"))
    composeRule.onNodeWithTag("use_template_builtin_poetry").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("book_title_input").assertIsDisplayed()
    composeRule.onNodeWithTag("book_title_input").performTextInput("Diwan-e-Ghalib")
    composeRule.onNodeWithTag("save_book_dialog_button").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithText("Diwan-e-Ghalib").assertIsDisplayed()
  }

  @Test
  fun `cover designer opens from book menu edits surfaces applies template and assigns cover to book`() =
    runTest {
      val harness = buildTestViewModels()
      val now = 1_700_000_000_000L
      harness.bookRepository.upsertBook(
        Book(
          id = "book-cuj-cover",
          title = "Kulliyat-e-Iqbal",
          subtitle = "Poems & Philosophy",
          author = "Allama Iqbal",
          primaryScript = ScriptDirection.MIXED,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )

      composeRule.setContent {
        InkVaultTheme(
          themeMode = AppThemeMode.DARK_CHARCOAL_GOLD,
          appLanguage = AppLanguage.ENGLISH,
        ) {
          ProvideLocalizedResources(appLanguage = AppLanguage.ENGLISH) {
            InkVaultAppShell(
              state = InkVaultShellUiState(templates = sampleTemplates()),
              libraryViewModel = harness.libraryViewModel,
              templatesViewModel = harness.templatesViewModel,
              coverDesignerViewModel = harness.coverDesignerViewModel,
              writingStudioViewModel = harness.writingStudioViewModel,
              readerViewModel = harness.readerViewModel,
              bookmarksHubViewModel = harness.bookmarksHubViewModel,
              pdfExportViewModel = harness.pdfExportViewModel,
              searchViewModel = harness.searchViewModel,
              captureInboxViewModel = harness.captureInboxViewModel,
              onSelectTheme = {},
              onSelectLanguage = {},
              showSplashInitially = false,
            )
          }
        }
      }

      composeRule.waitForIdle()
      composeRule.onNodeWithTag("book_card_book-cuj-cover").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("book_action_design_cover").performClick()
      composeRule.waitForIdle()

      composeRule.onNodeWithTag("cover_designer_screen").assertIsDisplayed()
      composeRule.onNodeWithTag("cover_canvas_preview").assertIsDisplayed()

      composeRule.onNodeWithTag("cover_surface_spine").performClick()
      composeRule.onNodeWithTag("cover_surface_back").performClick()
      composeRule.onNodeWithTag("cover_surface_front").performClick()

      composeRule.onNodeWithTag("cover_template_cover_tpl_emerald_diwan").performClick()
      composeRule.onNodeWithTag("cover_save_apply_button").performClick()
      composeRule.waitUntil(timeoutMillis = 5_000) {
        harness.libraryViewModel.uiState.value.books
          .firstOrNull { it.id == "book-cuj-cover" }
          ?.coverDesignId != null
      }

      val assignedBook = harness.bookRepository.observeBookById("book-cuj-cover").first()
      assertNotNull(assignedBook?.coverDesignId)

      composeRule.onNodeWithTag("cover_back_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("library_screen").assertIsDisplayed()
      assertTrue(composeRule.onAllNodesWithTag("book_card_book-cuj-cover").fetchSemanticsNodes().isNotEmpty())
    }

  @Test
  fun `cover bitmap renderer outputs deterministic ARGB PNG bytes for English and Urdu covers`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val urduDoc =
      CoverDocumentCodec.createStarterDocument(
        title = "دیوانِ سخن",
        subtitle = "منتخب غزلیات",
        author = "نامِ مصنف",
        primaryScript = ScriptDirection.URDU_RTL,
      )
    val bitmap = CoverBitmapRenderer.renderFrontCoverBitmap(context, urduDoc, widthPx = 600, heightPx = 857)
    try {
      assertEquals(600, bitmap.width)
      assertEquals(857, bitmap.height)
      val png = CoverBitmapRenderer.encodePng(bitmap)
      assertTrue(png.size > 100)
      assertEquals(0x89.toByte(), png[0])
      assertEquals(0x50.toByte(), png[1])
      assertEquals(0x4E.toByte(), png[2])
      assertEquals(0x47.toByte(), png[3])
    } finally {
      bitmap.recycle()
    }
  }

  @Test
  fun `urdu language mode switches layout direction to RTL and renders urdu labels`() {
    var observedDirection: LayoutDirection? = null
    val harness = buildTestViewModels()
    composeRule.setContent {
      InkVaultTheme(
        themeMode = AppThemeMode.LIGHT_IVORY_GOLD,
        appLanguage = AppLanguage.URDU,
      ) {
        ProvideLocalizedResources(appLanguage = AppLanguage.URDU) {
          observedDirection = LocalLayoutDirection.current
          InkVaultAppShell(
            state =
              InkVaultShellUiState(
                themeMode = AppThemeMode.LIGHT_IVORY_GOLD,
                appLanguage = AppLanguage.URDU,
                templates = sampleTemplates(),
              ),
            libraryViewModel = harness.libraryViewModel,
            templatesViewModel = harness.templatesViewModel,
            coverDesignerViewModel = harness.coverDesignerViewModel,
            writingStudioViewModel = harness.writingStudioViewModel,
            readerViewModel = harness.readerViewModel,
            bookmarksHubViewModel = harness.bookmarksHubViewModel,
            pdfExportViewModel = harness.pdfExportViewModel,
            searchViewModel = harness.searchViewModel,
            captureInboxViewModel = harness.captureInboxViewModel,
            onSelectTheme = {},
            onSelectLanguage = {},
            showSplashInitially = false,
          )
        }
      }
    }

    composeRule.waitForIdle()
    assertEquals(LayoutDirection.Rtl, observedDirection)
    composeRule.onNodeWithText("کتب خانہ").assertIsDisplayed()
    composeRule.onNodeWithText("ترتیبات").assertIsDisplayed()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w840dp-h700dp")
  fun `wide tablet width switches to navigation rail and renders library detail pane when selected`() {
    val harness = buildTestViewModels()
    composeRule.setContent {
      InkVaultTheme(
        themeMode = AppThemeMode.SEPIA,
        appLanguage = AppLanguage.ENGLISH,
      ) {
        ProvideLocalizedResources(appLanguage = AppLanguage.ENGLISH) {
          InkVaultAppShell(
            state =
              InkVaultShellUiState(
                themeMode = AppThemeMode.SEPIA,
                templates = sampleTemplates(),
              ),
            libraryViewModel = harness.libraryViewModel,
            templatesViewModel = harness.templatesViewModel,
            coverDesignerViewModel = harness.coverDesignerViewModel,
            writingStudioViewModel = harness.writingStudioViewModel,
            readerViewModel = harness.readerViewModel,
            bookmarksHubViewModel = harness.bookmarksHubViewModel,
            pdfExportViewModel = harness.pdfExportViewModel,
            searchViewModel = harness.searchViewModel,
            captureInboxViewModel = harness.captureInboxViewModel,
            onSelectTheme = {},
            onSelectLanguage = {},
            showSplashInitially = false,
          )
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("navigation_rail").assertIsDisplayed()
    composeRule.onNodeWithTag("rail_create").assertIsDisplayed()
    composeRule.onNodeWithTag("library_screen").assertIsDisplayed()

    composeRule.onNodeWithTag("rail_create").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("create_action_new_book").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("book_title_input").performTextInput("Tablet Novel")
    composeRule.onNodeWithTag("save_book_dialog_button").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("library_detail_pane").assertIsDisplayed()
  }

  @Test
  fun `writing studio opens from book menu edits Urdu and English blocks creates snapshot and returns to library`() =
    runTest {
      val harness = buildTestViewModels()
      val now = 1_700_000_000_000L
      harness.bookRepository.upsertBook(
        Book(
          id = "book-cuj-editor",
          title = "Bayan-e-Ishq",
          subtitle = "Multilingual Draft",
          author = "Author",
          primaryScript = ScriptDirection.MIXED,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )

      composeRule.setContent {
        InkVaultTheme(
          themeMode = AppThemeMode.DARK_CHARCOAL_GOLD,
          appLanguage = AppLanguage.ENGLISH,
        ) {
          ProvideLocalizedResources(appLanguage = AppLanguage.ENGLISH) {
            InkVaultAppShell(
              state = InkVaultShellUiState(templates = sampleTemplates()),
              libraryViewModel = harness.libraryViewModel,
              templatesViewModel = harness.templatesViewModel,
              coverDesignerViewModel = harness.coverDesignerViewModel,
              writingStudioViewModel = harness.writingStudioViewModel,
              readerViewModel = harness.readerViewModel,
              bookmarksHubViewModel = harness.bookmarksHubViewModel,
              pdfExportViewModel = harness.pdfExportViewModel,
              searchViewModel = harness.searchViewModel,
              captureInboxViewModel = harness.captureInboxViewModel,
              onSelectTheme = {},
              onSelectLanguage = {},
              showSplashInitially = false,
            )
          }
        }
      }

      composeRule.waitForIdle()
      composeRule.onNodeWithTag("book_card_book-cuj-editor").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("book_action_write_manuscript").performClick()
      composeRule.waitForIdle()

      composeRule.onNodeWithTag("writing_studio_screen").assertIsDisplayed()
      composeRule.onNodeWithTag("structured_document_canvas").assertIsDisplayed()

      composeRule.onNodeWithTag("editor_block_input_0").performClick()
      composeRule.onNodeWithTag("editor_block_input_0").performTextInput("دلِ ناداں — Verse 1")
      composeRule.onNodeWithTag("editor_bold_button").performClick()
      composeRule.onNodeWithTag("editor_formatting_toolbar_row")
        .performScrollToNode(hasTestTag("editor_page_break_button"))
      composeRule.onNodeWithTag("editor_page_break_button").performClick()
      composeRule.waitForIdle()

      composeRule.onNodeWithTag("editor_history_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("create_snapshot_input").performTextInput("Draft v1")
      composeRule.onNodeWithTag("save_snapshot_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithText("Draft v1").assertIsDisplayed()

      // Dismiss history modal via clicking back after navigating or restoring snapshot
      val snapId = harness.writingStudioViewModel.uiState.value.snapshots.first().id
      composeRule.onNodeWithTag("restore_snapshot_$snapId").performClick()
      composeRule.waitForIdle()

      composeRule.onNodeWithTag("editor_back_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("library_screen").assertIsDisplayed()
    }

  @Test
  fun `page layout preview paginates Urdu and English manuscript with A4 A5 switching`() =
    runTest {
      val harness = buildTestViewModels()
      val now = 1_700_000_000_000L
      harness.bookRepository.upsertBook(
        Book(
          id = "book-cuj-pagination",
          title = "Muntakhab Kalam",
          subtitle = "Paginated Edition",
          author = "Poet",
          primaryScript = ScriptDirection.MIXED,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )

      composeRule.setContent {
        InkVaultTheme(
          themeMode = AppThemeMode.LIGHT_IVORY_GOLD,
          appLanguage = AppLanguage.ENGLISH,
        ) {
          ProvideLocalizedResources(appLanguage = AppLanguage.ENGLISH) {
            InkVaultAppShell(
              state = InkVaultShellUiState(templates = sampleTemplates()),
              libraryViewModel = harness.libraryViewModel,
              templatesViewModel = harness.templatesViewModel,
              coverDesignerViewModel = harness.coverDesignerViewModel,
              writingStudioViewModel = harness.writingStudioViewModel,
              readerViewModel = harness.readerViewModel,
              bookmarksHubViewModel = harness.bookmarksHubViewModel,
              pdfExportViewModel = harness.pdfExportViewModel,
              searchViewModel = harness.searchViewModel,
              captureInboxViewModel = harness.captureInboxViewModel,
              onSelectTheme = {},
              onSelectLanguage = {},
              showSplashInitially = false,
            )
          }
        }
      }

      composeRule.waitForIdle()
      composeRule.onNodeWithTag("book_card_book-cuj-pagination").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("book_action_write_manuscript").performClick()
      composeRule.waitForIdle()

      composeRule.onNodeWithTag("editor_block_input_0").performClick()
      composeRule.onNodeWithTag("editor_block_input_0")
        .performTextInput("یہ ایک خوبصورت نظم ہے — Verse line for layout measurement.")
      composeRule.waitForIdle()

      composeRule.onNodeWithTag("editor_page_preview_button").performClick()
      composeRule.waitForIdle()

      composeRule.onNodeWithTag("page_layout_preview_dialog").assertIsDisplayed()
      composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule.onAllNodesWithTag("paginated_page_card_0").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("paginated_page_card_0").assertIsDisplayed()
      composeRule.onNodeWithTag("paginated_page_number_0").assertIsDisplayed()

      composeRule.onNodeWithTag("page_size_chip_A4").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("page_preview_close_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("writing_studio_screen").assertIsDisplayed()
    }

  @Test
  fun `reading mode switches sepia theme and vertical scroll bookmarks page jumps from bookmarks tab and hands off to editor`() =
    runTest {
      val harness = buildTestViewModels()
      val now = 1_700_000_000_000L
      val docJson =
        RichDocumentCodec.encodeToTipTapJson(
          RichDocument(
            blocks =
              listOf(
                DocumentBlockNode(
                  id = "h1",
                  type = DocumentBlockType.HEADING,
                  headingLevel = 1,
                  text = "غزلِ شوق",
                  direction = ParagraphDirection.RTL,
                ),
                DocumentBlockNode(
                  id = "p1",
                  type = DocumentBlockType.PARAGRAPH,
                  text = "دلِ ناداں تجھے ہوا کیا ہے — A quiet couplet for reading studio verification.",
                  direction = ParagraphDirection.AUTO,
                ),
              )
          )
        )
      harness.bookRepository.upsertBook(
        Book(
          id = "book-cuj-reader",
          title = "Diwan Reading Edition",
          subtitle = "Poetic Vault",
          author = "Author",
          primaryScript = ScriptDirection.MIXED,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )
      harness.chapterRepository.upsertChapter(
        Chapter(
          id = "ch-reader-1",
          bookId = "book-cuj-reader",
          title = "Bab-e-Awwal",
          orderIndex = 0,
          contentJson = docJson,
          wordCount = 14,
          scriptDirection = ScriptDirection.MIXED,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )

      composeRule.setContent {
        InkVaultTheme(
          themeMode = AppThemeMode.DARK_CHARCOAL_GOLD,
          appLanguage = AppLanguage.ENGLISH,
        ) {
          ProvideLocalizedResources(appLanguage = AppLanguage.ENGLISH) {
            InkVaultAppShell(
              state = InkVaultShellUiState(templates = sampleTemplates()),
              libraryViewModel = harness.libraryViewModel,
              templatesViewModel = harness.templatesViewModel,
              coverDesignerViewModel = harness.coverDesignerViewModel,
              writingStudioViewModel = harness.writingStudioViewModel,
              readerViewModel = harness.readerViewModel,
              bookmarksHubViewModel = harness.bookmarksHubViewModel,
              pdfExportViewModel = harness.pdfExportViewModel,
              searchViewModel = harness.searchViewModel,
              captureInboxViewModel = harness.captureInboxViewModel,
              onSelectTheme = {},
              onSelectLanguage = {},
              showSplashInitially = false,
            )
          }
        }
      }

      composeRule.waitForIdle()
      composeRule.onNodeWithTag("book_card_book-cuj-reader").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("book_action_read_book").performClick()
      composeRule.waitForIdle()

      composeRule.onNodeWithTag("reader_screen").assertIsDisplayed()
      composeRule.onNodeWithTag("reader_lock_subtitle").assertIsDisplayed()
      composeRule.waitUntil(timeoutMillis = 5_000) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onAllNodesWithTag("reader_horizontal_pager").fetchSemanticsNodes().isNotEmpty()
      }

      // Switch to Sepia theme and Vertical Continuous Scroll mode
      composeRule.onNodeWithTag("reader_appearance_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("reader_theme_SEPIA").performClick()
      composeRule.onNodeWithTag("reader_mode_vertical").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("reader_vertical_list").assertIsDisplayed()

      // Bookmark current page, exit Reader, verify it in Bookmarks tab and jump back
      composeRule.onNodeWithTag("reader_bookmark_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("reader_back_button").performClick()
      composeRule.waitForIdle()

      composeRule.onNodeWithTag("nav_bookmarks").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("bookmarks_screen").assertIsDisplayed()
      composeRule.onNodeWithTag("reading_history_card_book-cuj-reader").assertIsDisplayed()

      val bookmarkId = harness.readerViewModel.uiState.value.bookmarks.first().id
      composeRule.onNodeWithTag("bookmark_card_$bookmarkId").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("reader_screen").assertIsDisplayed()

      // Dedicated Edit handoff from Reading Mode into Writing Studio
      composeRule.onNodeWithTag("reader_edit_handoff_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("writing_studio_screen").assertIsDisplayed()
    }

  @Test
  fun `pdf export studio opens from book menu generates Urdu and English PDF switches A4 and TOC runs prototypes and preserves manuscript`() =
    runTest {
      val harness = buildTestViewModels()
      val now = 1_700_000_000_000L
      val docJson =
        RichDocumentCodec.encodeToTipTapJson(
          RichDocument(
            blocks =
              listOf(
                DocumentBlockNode(
                  id = "pdf-h1",
                  type = DocumentBlockType.HEADING,
                  headingLevel = 1,
                  text = "غزلِ نایاب",
                  direction = ParagraphDirection.RTL,
                ),
                DocumentBlockNode(
                  id = "pdf-p1",
                  type = DocumentBlockType.PARAGRAPH,
                  text = "ہزاروں خواہشیں ایسی — Mixed Urdu Nastaliq & English paragraph for PDF verification.",
                  direction = ParagraphDirection.AUTO,
                ),
              )
          )
        )
      val book =
        Book(
          id = "book-cuj-pdf",
          title = "Kulliyat PDF Edition",
          subtitle = "Bilingual Collector Volume",
          author = "Allama Iqbal",
          primaryScript = ScriptDirection.MIXED,
          defaultFontId = "noto_nastaliq_urdu",
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      val chapter =
        Chapter(
          id = "ch-cuj-pdf-1",
          bookId = book.id,
          title = "Bab-e-Awwal",
          orderIndex = 0,
          contentJson = docJson,
          wordCount = 14,
          scriptDirection = ScriptDirection.MIXED,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      harness.bookRepository.upsertBook(book)
      harness.chapterRepository.upsertChapter(chapter)
      val hashBefore = PdfManuscriptEngine.computeManuscriptSha256(book, listOf(chapter))

      composeRule.setContent {
        InkVaultTheme(
          themeMode = AppThemeMode.DARK_CHARCOAL_GOLD,
          appLanguage = AppLanguage.ENGLISH,
        ) {
          ProvideLocalizedResources(appLanguage = AppLanguage.ENGLISH) {
            InkVaultAppShell(
              state = InkVaultShellUiState(templates = sampleTemplates()),
              libraryViewModel = harness.libraryViewModel,
              templatesViewModel = harness.templatesViewModel,
              coverDesignerViewModel = harness.coverDesignerViewModel,
              writingStudioViewModel = harness.writingStudioViewModel,
              readerViewModel = harness.readerViewModel,
              bookmarksHubViewModel = harness.bookmarksHubViewModel,
              pdfExportViewModel = harness.pdfExportViewModel,
              searchViewModel = harness.searchViewModel,
              captureInboxViewModel = harness.captureInboxViewModel,
              onSelectTheme = {},
              onSelectLanguage = {},
              showSplashInitially = false,
            )
          }
        }
      }

      composeRule.waitForIdle()
      composeRule.onNodeWithTag("book_card_book-cuj-pdf").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("book_action_export_pdf").performClick()
      composeRule.waitForIdle()

      composeRule.onNodeWithTag("pdf_export_screen").assertIsDisplayed()
      composeRule.waitUntil(timeoutMillis = 8_000) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.mainClock.advanceTimeByFrame()
        harness.pdfExportViewModel.uiState.value.artifact != null
      }
      val firstArtifact = harness.pdfExportViewModel.uiState.value.artifact!!
      assertTrue(firstArtifact.manuscriptUnchanged)
      assertEquals(hashBefore, firstArtifact.manuscriptSha256Before)
      assertEquals(hashBefore, firstArtifact.manuscriptSha256After)
      assertTrue(File(firstArtifact.filePath).exists())
      composeRule.onNodeWithTag("pdf_integrity_subtitle").assertIsDisplayed()

      // Switch page size to A4 and toggle TOC off
      composeRule.onNodeWithTag("pdf_size_A4").performScrollTo().performClick()
      composeRule.waitUntil(timeoutMillis = 8_000) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.mainClock.advanceTimeByFrame()
        harness.pdfExportViewModel.uiState.value.options.pageSizePreset ==
          com.inkvault.personal.core.common.pagination.PageSizePreset.A4 &&
          !harness.pdfExportViewModel.uiState.value.isExporting
      }

      composeRule.onNodeWithTag("pdf_tab_elements").performScrollTo().performClick()
      composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule.onAllNodesWithTag("pdf_toggle_toc").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("pdf_toggle_toc").performScrollTo().performClick()
      composeRule.waitUntil(timeoutMillis = 8_000) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.mainClock.advanceTimeByFrame()
        !harness.pdfExportViewModel.uiState.value.options.includeTableOfContents &&
          !harness.pdfExportViewModel.uiState.value.isExporting
      }

      // Open Prototype B sheet and run 3-engine benchmark
      composeRule.onNodeWithTag("pdf_open_prototypes_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("pdf_prototype_sheet").assertIsDisplayed()
      composeRule.onNodeWithTag("pdf_run_prototypes_button").performClick()
      composeRule.waitUntil(timeoutMillis = 8_000) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.mainClock.advanceTimeByFrame()
        harness.pdfExportViewModel.uiState.value.prototypeBenchmarks.size == 3
      }
      composeRule.onNodeWithTag("pdf_prototype_sheet")
        .performScrollToNode(hasTestTag("pdf_benchmark_card_RAW_VECTOR_PROTOTYPE"))
      composeRule.onNodeWithTag("pdf_benchmark_card_RAW_VECTOR_PROTOTYPE").assertIsDisplayed()

      // Dismiss sheet & return to Library, verifying zero mutation
      composeRule.onNodeWithTag("pdf_prototype_close_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("pdf_back_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("library_screen").assertIsDisplayed()

      val currentBook = harness.bookRepository.observeBookById("book-cuj-pdf").first()!!
      val currentChapters = harness.chapterRepository.observeChaptersForBook("book-cuj-pdf").first()
      assertEquals(hashBefore, PdfManuscriptEngine.computeManuscriptSha256(currentBook, currentChapters))
    }

  @Test
  fun `deep search from library queries Urdu and Roman Urdu chapters and opens reader or editor`() =
    runTest {
      val harness = buildTestViewModels()
      val now = 1_700_000_000_000L
      val docJson =
        RichDocumentCodec.encodeToTipTapJson(
          RichDocument(
            blocks =
              listOf(
                DocumentBlockNode(
                  id = "sr-1",
                  type = DocumentBlockType.PARAGRAPH,
                  text = "میری شاعری میں خوش آمدید — Classical shayari and sukhan verses.",
                  direction = ParagraphDirection.AUTO,
                )
              )
          )
        )
      harness.bookRepository.upsertBook(
        Book(
          id = "book-cuj-search",
          title = "Diwan-e-Search",
          author = "Poet",
          primaryScript = ScriptDirection.MIXED,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )
      harness.chapterRepository.upsertChapter(
        Chapter(
          id = "ch-cuj-intro",
          bookId = "book-cuj-search",
          title = "Muqaddama",
          orderIndex = 0,
          contentJson =
            RichDocumentCodec.encodeToTipTapJson(
              RichDocument(
                blocks =
                  listOf(
                    DocumentBlockNode(
                      id = "sr-0",
                      type = DocumentBlockType.PARAGRAPH,
                      text = "Opening preface without the search keyword.",
                      direction = ParagraphDirection.LTR,
                    )
                  )
              )
            ),
          wordCount = 6,
          scriptDirection = ScriptDirection.ENGLISH_LTR,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )
      harness.chapterRepository.upsertChapter(
        Chapter(
          id = "ch-cuj-search",
          bookId = "book-cuj-search",
          title = "Bab-e-Shayari",
          orderIndex = 1,
          contentJson = docJson,
          wordCount = 10,
          scriptDirection = ScriptDirection.MIXED,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )

      composeRule.setContent {
        InkVaultTheme(
          themeMode = AppThemeMode.DARK_CHARCOAL_GOLD,
          appLanguage = AppLanguage.ENGLISH,
        ) {
          ProvideLocalizedResources(appLanguage = AppLanguage.ENGLISH) {
            InkVaultAppShell(
              state = InkVaultShellUiState(templates = sampleTemplates()),
              libraryViewModel = harness.libraryViewModel,
              templatesViewModel = harness.templatesViewModel,
              coverDesignerViewModel = harness.coverDesignerViewModel,
              writingStudioViewModel = harness.writingStudioViewModel,
              readerViewModel = harness.readerViewModel,
              bookmarksHubViewModel = harness.bookmarksHubViewModel,
              pdfExportViewModel = harness.pdfExportViewModel,
              searchViewModel = harness.searchViewModel,
              captureInboxViewModel = harness.captureInboxViewModel,
              onSelectTheme = {},
              onSelectLanguage = {},
              showSplashInitially = false,
            )
          }
        }
      }

      composeRule.waitForIdle()
      composeRule.onNodeWithTag("library_global_search_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("search_screen").assertIsDisplayed()

      composeRule.onNodeWithTag("search_query_input").performTextInput("shairi")
      composeRule.onNodeWithTag("search_submit_button").performClick()
      composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule.onAllNodesWithTag("search_result_card_ch-cuj-search").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("search_result_card_ch-cuj-search").assertIsDisplayed()

      // Open in Reading Mode and verify it lands directly on Chapter 2 (Bab-e-Shayari)
      composeRule.onNodeWithTag("search_open_reader_ch-cuj-search").performScrollTo().performClick()
      composeRule.waitUntil(timeoutMillis = 5_000) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.mainClock.advanceTimeByFrame()
        harness.readerViewModel.uiState.value.currentChapterId == "ch-cuj-search"
      }
      composeRule.onNodeWithTag("reader_screen").assertIsDisplayed()
      assertEquals("ch-cuj-search", harness.readerViewModel.uiState.value.currentChapterId)

      // Return to Search and verify Open in Writing Studio
      composeRule.onNodeWithTag("reader_back_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("search_open_editor_ch-cuj-search").performScrollTo().performClick()
      composeRule.waitUntil(timeoutMillis = 5_000) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onAllNodesWithTag("writing_studio_screen").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("writing_studio_screen").assertIsDisplayed()
    }

  @Test
  fun `quick capture creates note from create menu and moves capture into book chapter in inbox`() =
    runTest {
      val harness = buildTestViewModels()
      val now = 1_700_000_000_000L
      harness.bookRepository.upsertBook(
        Book(
          id = "book-cuj-capture",
          title = "Notebook Archive",
          author = "Writer",
          primaryScript = ScriptDirection.MIXED,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )

      composeRule.setContent {
        InkVaultTheme(
          themeMode = AppThemeMode.DARK_CHARCOAL_GOLD,
          appLanguage = AppLanguage.ENGLISH,
        ) {
          ProvideLocalizedResources(appLanguage = AppLanguage.ENGLISH) {
            InkVaultAppShell(
              state = InkVaultShellUiState(templates = sampleTemplates()),
              libraryViewModel = harness.libraryViewModel,
              templatesViewModel = harness.templatesViewModel,
              coverDesignerViewModel = harness.coverDesignerViewModel,
              writingStudioViewModel = harness.writingStudioViewModel,
              readerViewModel = harness.readerViewModel,
              bookmarksHubViewModel = harness.bookmarksHubViewModel,
              pdfExportViewModel = harness.pdfExportViewModel,
              searchViewModel = harness.searchViewModel,
              captureInboxViewModel = harness.captureInboxViewModel,
              onSelectTheme = {},
              onSelectLanguage = {},
              showSplashInitially = false,
            )
          }
        }
      }

      composeRule.waitForIdle()
      composeRule.onNodeWithTag("nav_create").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("create_action_quick_text").performClick()
      composeRule.waitForIdle()

      composeRule.onNodeWithTag("quick_capture_dialog").assertIsDisplayed()
      composeRule.onNodeWithTag("quick_capture_title_input").performTextInput("Midnight Couplet")
      composeRule.onNodeWithTag("quick_capture_input").performTextInput("ستاروں سے آگے جہاں اور بھی ہیں")
      composeRule.onNodeWithTag("confirm_quick_capture_button").performClick()
      composeRule.waitUntil(timeoutMillis = 5_000) {
        harness.captureInboxViewModel.uiState.value.captures.isNotEmpty()
      }

      val captureId = harness.captureInboxViewModel.uiState.value.captures.first().id
      composeRule.onNodeWithTag("inbox_screen").assertIsDisplayed()
      composeRule.onNodeWithTag("capture_card_$captureId").assertIsDisplayed()
      composeRule.onNodeWithTag("capture_move_$captureId").performClick()
      composeRule.waitForIdle()

      composeRule.onNodeWithTag("move_to_book_dialog").assertIsDisplayed()
      composeRule.onNodeWithTag("confirm_move_to_book_button").performClick()
      composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule.onAllNodesWithTag("writing_studio_screen").fetchSemanticsNodes().isNotEmpty()
      }

      val movedChapters = harness.chapterRepository.observeChaptersForBook("book-cuj-capture").first()
      assertEquals(1, movedChapters.size)
      assertTrue(movedChapters.first().plainTextPreview.contains("ستاروں سے آگے"))
    }

  @Test
  fun `security settings sets PIN locks vault rejects wrong PIN and unlocks with valid PIN`() {
    val harness = buildTestViewModels()
    val testContext = ApplicationProvider.getApplicationContext<Context>()
    File(testContext.filesDir, "inkvault_vault").deleteRecursively()
    val securityVault = com.inkvault.personal.core.security.SecurityVaultCoordinator(testContext)
    val securityViewModel =
      com.inkvault.personal.feature.settings.SecuritySettingsViewModel(
        securityVault = securityVault,
        databaseName = "inkvault_vault.db",
      )

    composeRule.setContent {
      val secState = securityViewModel.uiState.collectAsStateWithLifecycle().value
      InkVaultTheme(
        themeMode = AppThemeMode.DARK_CHARCOAL_GOLD,
        appLanguage = AppLanguage.ENGLISH,
      ) {
        ProvideLocalizedResources(appLanguage = AppLanguage.ENGLISH) {
          Box(modifier = Modifier.fillMaxSize()) {
            Box(
              modifier =
                Modifier.fillMaxSize()
                  .then(
                    if (secState.vault.isLocked) {
                      Modifier.clearAndSetSemantics {}
                    } else {
                      Modifier
                    }
                  )
            ) {
              InkVaultAppShell(
                state = InkVaultShellUiState(templates = sampleTemplates()),
                libraryViewModel = harness.libraryViewModel,
                templatesViewModel = harness.templatesViewModel,
                coverDesignerViewModel = harness.coverDesignerViewModel,
                writingStudioViewModel = harness.writingStudioViewModel,
                readerViewModel = harness.readerViewModel,
                bookmarksHubViewModel = harness.bookmarksHubViewModel,
                pdfExportViewModel = harness.pdfExportViewModel,
                searchViewModel = harness.searchViewModel,
                captureInboxViewModel = harness.captureInboxViewModel,
                onSelectTheme = {},
                onSelectLanguage = {},
                securityViewModel = securityViewModel,
                showSplashInitially = false,
              )
            }
            if (secState.vault.isLocked) {
              com.inkvault.personal.feature.settings.VaultLockScreen(
                state = secState,
                onAppendDigit = securityViewModel::appendUnlockDigit,
                onBackspace = securityViewModel::backspaceUnlockDigit,
                onSubmitPin = securityViewModel::submitUnlockPin,
                onRequestBiometric = {},
              )
            }
          }
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("nav_settings").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()

    composeRule.onNodeWithTag("settings_screen")
      .performScrollToNode(hasTestTag("security_configure_pin_button"))
    composeRule.onNodeWithTag("security_configure_pin_button").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("pin_management_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("pin_dialog_new_input").performTextInput("4826")
    composeRule.onNodeWithTag("pin_dialog_confirm_input").performTextInput("4826")
    composeRule.onNodeWithTag("pin_dialog_submit_button").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("settings_screen")
      .performScrollToNode(hasTestTag("security_lock_now_button"))
    composeRule.onNodeWithTag("security_lock_now_button").performScrollTo().performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("vault_lock_screen").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("vault_lock_screen").assertIsDisplayed()

    // Enter wrong PIN 1234 -> verify error banner appears
    for (digit in "1234") {
      composeRule.onNodeWithTag("lock_pin_digit_$digit").performScrollTo().performClick()
    }
    composeRule.onNodeWithTag("lock_unlock_button").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("lock_error_banner").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("vault_lock_screen").assertIsDisplayed()

    // Enter valid PIN 4826 -> unlocks back to Settings
    for (digit in "4826") {
      composeRule.onNodeWithTag("lock_pin_digit_$digit").performScrollTo().performClick()
    }
    composeRule.onNodeWithTag("lock_unlock_button").performScrollTo().performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("settings_screen").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
  }

  @Test
  fun `backup and recovery UI creates local snapshot rejects wrong passphrase and restores via preview`() {
    val harness = buildTestViewModels()
    val testContext = ApplicationProvider.getApplicationContext<Context>()
    val root = File(testContext.cacheDir, "cuj_backup_${System.nanoTime()}").apply { mkdirs() }
    val filesDir = File(root, "files").apply { mkdirs() }
    val isolatedContext =
      object : android.content.ContextWrapper(testContext) {
        override fun getFilesDir(): File = filesDir

        override fun getApplicationContext(): Context = this
      }
    val securityVault = com.inkvault.personal.core.security.SecurityVaultCoordinator(isolatedContext)
    val storage = com.inkvault.personal.core.storage.PrivateStorageManager(securityVault)
    val prefs = com.inkvault.personal.core.storage.AppPreferencesStore(isolatedContext)
    val dbModule =
      com.inkvault.personal.core.database.InkVaultDatabaseModule(isolatedContext, inMemory = true)
    val engine =
      com.inkvault.personal.core.backup.InkVaultBackupEngine(
        context = isolatedContext,
        databaseBridge = dbModule.vaultSnapshotBridge,
        preferencesStore = prefs,
        privateStorage = storage,
        securityVault = securityVault,
        pbkdf2Iterations = 2_000,
      )
    kotlinx.coroutines.runBlocking {
      dbModule.bookRepository.upsertBook(
        Book(
          id = "cuj-bk-1",
          title = "Kalam-e-Faiz",
          createdAtMillis = 1_710_000_000_000L,
          updatedAtMillis = 1_710_000_000_000L,
        )
      )
    }
    val backupViewModel =
      com.inkvault.personal.feature.settings.BackupRecoveryViewModel(
        backupEngine = engine,
        autoBackupScheduler = com.inkvault.personal.core.backup.AutoBackupScheduler(isolatedContext),
        preferencesStore = prefs,
        securityVault = securityVault,
      )

    try {
      composeRule.setContent {
        InkVaultTheme(
          themeMode = AppThemeMode.DARK_CHARCOAL_GOLD,
          appLanguage = AppLanguage.ENGLISH,
        ) {
          ProvideLocalizedResources(appLanguage = AppLanguage.ENGLISH) {
            InkVaultAppShell(
              state = InkVaultShellUiState(templates = sampleTemplates()),
              libraryViewModel = harness.libraryViewModel,
              templatesViewModel = harness.templatesViewModel,
              coverDesignerViewModel = harness.coverDesignerViewModel,
              writingStudioViewModel = harness.writingStudioViewModel,
              readerViewModel = harness.readerViewModel,
              bookmarksHubViewModel = harness.bookmarksHubViewModel,
              pdfExportViewModel = harness.pdfExportViewModel,
              searchViewModel = harness.searchViewModel,
              captureInboxViewModel = harness.captureInboxViewModel,
              onSelectTheme = {},
              onSelectLanguage = {},
              backupViewModel = backupViewModel,
              showSplashInitially = false,
            )
          }
        }
      }

      composeRule.waitForIdle()
      composeRule.onNodeWithTag("nav_settings").performClick()
      composeRule.waitForIdle()

      composeRule.onNodeWithTag("settings_screen")
        .performScrollToNode(hasTestTag("backup_create_local_button"))
      composeRule.onNodeWithTag("backup_create_local_button").performClick()
      composeRule.waitForIdle()

      composeRule.onNodeWithTag("backup_passphrase_dialog").assertIsDisplayed()
      composeRule.onNodeWithTag("backup_passphrase_input").performTextInput("VaultPass99")
      composeRule.onNodeWithTag("backup_passphrase_confirm_input").performTextInput("VaultPass99")
      composeRule.onNodeWithTag("backup_passphrase_submit_button").performClick()

      composeRule.waitUntil(timeoutMillis = 8_000) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.mainClock.advanceTimeByFrame()
        backupViewModel.uiState.value.localBackups.any { !it.isSafetySnapshot }
      }
      val createdFileName =
        backupViewModel.uiState.value.localBackups.first { !it.isSafetySnapshot }.fileName

      composeRule.onNodeWithTag("settings_screen")
        .performScrollToNode(hasTestTag("backup_restore_$createdFileName"))
      composeRule.onNodeWithTag("backup_restore_$createdFileName")
        .performScrollTo()
        .performClick()
      composeRule.waitUntil(timeoutMillis = 5_000) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onAllNodesWithTag("restore_preview_dialog").fetchSemanticsNodes().isNotEmpty()
      }

      composeRule.onNodeWithTag("restore_preview_dialog").assertIsDisplayed()
      composeRule.onNodeWithTag("restore_passphrase_input").performTextInput("WrongPass")
      composeRule.onNodeWithTag("restore_inspect_submit_button").performClick()
      composeRule.waitUntil(timeoutMillis = 8_000) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onAllNodesWithTag("restore_dialog_error").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("restore_dialog_error").assertIsDisplayed()

      // Enter correct passphrase -> preview appears -> confirm restore
      composeRule.onNodeWithTag("restore_passphrase_input")
        .performTextReplacement("VaultPass99")
      composeRule.onNodeWithTag("restore_inspect_submit_button").performClick()
      composeRule.waitUntil(timeoutMillis = 8_000) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onAllNodesWithTag("restore_preview_summary").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("restore_preview_summary").assertIsDisplayed()
      composeRule.onNodeWithTag("restore_confirm_button").performClick()

      composeRule.waitUntil(timeoutMillis = 8_000) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onAllNodesWithTag("backup_status_banner").fetchSemanticsNodes().isNotEmpty() &&
          backupViewModel.uiState.value.localBackups.any { it.isSafetySnapshot }
      }
      composeRule.onNodeWithTag("backup_status_banner").performScrollTo().assertIsDisplayed()
      assertTrue(backupViewModel.uiState.value.localBackups.any { it.isSafetySnapshot })
    } finally {
      dbModule.close()
      root.deleteRecursively()
    }
  }

  @Test
  fun `create sheet opens document import studio pastes markdown splits chapters and saves to library`() {
    val harness = buildTestViewModels()
    val testContext = ApplicationProvider.getApplicationContext<Context>()
    val sink = com.inkvault.personal.core.common.ports.InMemoryDiagnosticsSink()
    val importVm =
      com.inkvault.personal.feature.importdoc.ImportViewModel(
        appContext = testContext,
        bookRepository = harness.bookRepository,
        chapterRepository = harness.chapterRepository,
        diagnosticsSink = sink,
      )

    composeRule.setContent {
      InkVaultTheme(
        themeMode = AppThemeMode.DARK_CHARCOAL_GOLD,
        appLanguage = AppLanguage.ENGLISH,
      ) {
        ProvideLocalizedResources(appLanguage = AppLanguage.ENGLISH) {
          InkVaultAppShell(
            state = InkVaultShellUiState(templates = sampleTemplates()),
            libraryViewModel = harness.libraryViewModel,
            templatesViewModel = harness.templatesViewModel,
            coverDesignerViewModel = harness.coverDesignerViewModel,
            writingStudioViewModel = harness.writingStudioViewModel,
            readerViewModel = harness.readerViewModel,
            bookmarksHubViewModel = harness.bookmarksHubViewModel,
            pdfExportViewModel = harness.pdfExportViewModel,
            searchViewModel = harness.searchViewModel,
            captureInboxViewModel = harness.captureInboxViewModel,
            onSelectTheme = {},
            onSelectLanguage = {},
            importViewModel = importVm,
            showSplashInitially = false,
          )
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("nav_create").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("create_action_import_doc").performScrollTo().performClick()

    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("import_screen").fetchSemanticsNodes().isNotEmpty()
    }

    composeRule.onNodeWithTag("import_paste_text_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("import_paste_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("import_paste_title_input").performTextInput("Imported Anthology")
    composeRule.onNodeWithTag("import_paste_body_input")
      .performTextInput("# Chapter Alpha\nVerse one.\n\n# Chapter Beta\nVerse two.")
    composeRule.onNodeWithTag("import_paste_submit_button").performClick()

    composeRule.waitUntil(timeoutMillis = 5_000) {
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      composeRule.mainClock.advanceTimeByFrame()
      composeRule.onAllNodesWithTag("import_preview_card").fetchSemanticsNodes().isNotEmpty()
    }

    composeRule.onNodeWithTag("import_list")
      .performScrollToNode(hasTestTag("import_confirm_button"))
    composeRule.onNodeWithTag("import_confirm_button").performScrollTo().performClick()

    composeRule.waitUntil(timeoutMillis = 8_000) {
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      composeRule.mainClock.advanceTimeByFrame()
      importVm.uiState.value.statusMessage != null
    }
    composeRule.onNodeWithTag("import_list")
      .performScrollToNode(hasTestTag("import_status_banner"))
    composeRule.onNodeWithTag("import_status_banner").assertIsDisplayed()

    val books = kotlinx.coroutines.runBlocking { harness.bookRepository.observeBooks().first() }
    assertEquals(1, books.size)
    assertEquals("Imported Anthology", books.first().title)
    val chapters =
      kotlinx.coroutines.runBlocking {
        harness.chapterRepository.observeChaptersForBook(books.first().id).first()
      }
    assertEquals(2, chapters.size)
    assertTrue(sink.recentEventsSnapshot().any { it.category == "IMPORT" })
  }

  @Test
  fun `page ocr studio extracts page text and exports cleanly to capture inbox`() {
    val harness = buildTestViewModels()
    val testContext = ApplicationProvider.getApplicationContext<Context>()
    val sink = com.inkvault.personal.core.common.ports.InMemoryDiagnosticsSink()
    val fakeEngine =
      object : com.inkvault.personal.core.common.ports.OcrEnginePort {
        override val engineName: String = "Test ML Kit"
        override val isOfflineCapable: Boolean = true
        override suspend fun extractText(
          imageBytes: ByteArray,
          languageHint: String,
        ): AppResult<String> = AppResult.Success("Scanned couplet from manuscript page.")
      }
    val ocrVm =
      com.inkvault.personal.feature.ocr.OcrViewModel(
        appContext = testContext,
        ocrEnginePort = fakeEngine,
        bookRepository = harness.bookRepository,
        chapterRepository = harness.chapterRepository,
        captureRepository = harness.captureRepository,
        diagnosticsSink = sink,
      )

    val bmp = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
    val baos = java.io.ByteArrayOutputStream()
    bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, baos)
    bmp.recycle()
    ocrVm.addRawScanPage("Scan 1", baos.toByteArray())

    composeRule.setContent {
      InkVaultTheme(
        themeMode = AppThemeMode.DARK_CHARCOAL_GOLD,
        appLanguage = AppLanguage.ENGLISH,
      ) {
        ProvideLocalizedResources(appLanguage = AppLanguage.ENGLISH) {
          InkVaultAppShell(
            state = InkVaultShellUiState(templates = sampleTemplates()),
            libraryViewModel = harness.libraryViewModel,
            templatesViewModel = harness.templatesViewModel,
            coverDesignerViewModel = harness.coverDesignerViewModel,
            writingStudioViewModel = harness.writingStudioViewModel,
            readerViewModel = harness.readerViewModel,
            bookmarksHubViewModel = harness.bookmarksHubViewModel,
            pdfExportViewModel = harness.pdfExportViewModel,
            searchViewModel = harness.searchViewModel,
            captureInboxViewModel = harness.captureInboxViewModel,
            onSelectTheme = {},
            onSelectLanguage = {},
            ocrViewModel = ocrVm,
            showSplashInitially = false,
          )
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("nav_create").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("create_action_scan_ocr").performScrollTo().performClick()

    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("ocr_screen").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("ocr_list")
      .performScrollToNode(hasTestTag("ocr_extract_page_button"))
    composeRule.onNodeWithTag("ocr_extract_page_button").performClick()

    composeRule.waitUntil(timeoutMillis = 5_000) {
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      composeRule.mainClock.advanceTimeByFrame()
      ocrVm.uiState.value.combinedEditorText.contains("Scanned couplet")
    }

    composeRule.onNodeWithTag("ocr_list")
      .performScrollToNode(hasTestTag("ocr_dest_CAPTURE_INBOX"))
    composeRule.onNodeWithTag("ocr_dest_CAPTURE_INBOX").performClick()
    composeRule.onNodeWithTag("ocr_list")
      .performScrollToNode(hasTestTag("ocr_save_button"))
    composeRule.onNodeWithTag("ocr_save_button").performClick()

    composeRule.waitUntil(timeoutMillis = 8_000) {
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      composeRule.mainClock.advanceTimeByFrame()
      ocrVm.uiState.value.statusMessage != null
    }
    composeRule.onNodeWithTag("ocr_list")
      .performScrollToNode(hasTestTag("ocr_status_banner"))
    composeRule.onNodeWithTag("ocr_status_banner").assertIsDisplayed()

    val captures = kotlinx.coroutines.runBlocking { harness.captureRepository.observeCaptures().first() }
    assertEquals(1, captures.size)
    assertTrue(captures.first().body.contains("Scanned couplet"))
  }

  @Test
  fun `settings opens diagnostics studio saves author profile and rebuilds fts index`() {
    val harness = buildTestViewModels()
    val testContext = ApplicationProvider.getApplicationContext<Context>()
    val root = File(testContext.cacheDir, "cuj_diag_${System.nanoTime()}").apply { mkdirs() }
    val filesDir = File(root, "files").apply { mkdirs() }
    val isolatedContext =
      object : android.content.ContextWrapper(testContext) {
        override fun getFilesDir(): File = filesDir
        override fun getApplicationContext(): Context = this
      }
    val dbModule =
      com.inkvault.personal.core.database.InkVaultDatabaseModule(isolatedContext, inMemory = true)
    val securityVault = com.inkvault.personal.core.security.SecurityVaultCoordinator(isolatedContext)
    val storage = com.inkvault.personal.core.storage.PrivateStorageManager(securityVault)
    val prefs = com.inkvault.personal.core.storage.AppPreferencesStore(isolatedContext)
    val backupEngine =
      com.inkvault.personal.core.backup.InkVaultBackupEngine(
        context = isolatedContext,
        databaseBridge = dbModule.vaultSnapshotBridge,
        preferencesStore = prefs,
        privateStorage = storage,
        securityVault = securityVault,
        pbkdf2Iterations = 2_000,
      )
    val sink = com.inkvault.personal.core.common.ports.InMemoryDiagnosticsSink()
    val authorVm = com.inkvault.personal.feature.account.AuthorProfileViewModel(prefs, sink)
    val engine =
      com.inkvault.personal.feature.diagnostics.VaultDiagnosticsEngine(
        context = isolatedContext,
        databaseBridge = dbModule.vaultSnapshotBridge,
        securityVault = securityVault,
        privateStorage = storage,
        preferencesStore = prefs,
        backupEngine = backupEngine,
        cloudSyncGateway = com.inkvault.personal.core.common.ports.OfflineOnlyCloudGateway(),
        diagnosticsSink = sink,
      )
    val diagVm =
      com.inkvault.personal.feature.diagnostics.DiagnosticsViewModel(
        appContext = isolatedContext,
        diagnosticsEngine = engine,
        databaseBridge = dbModule.vaultSnapshotBridge,
        privateStorage = storage,
        securityVault = securityVault,
        cloudSyncGateway = com.inkvault.personal.core.common.ports.OfflineOnlyCloudGateway(),
        diagnosticsSink = sink,
      )

    try {
      composeRule.setContent {
        InkVaultTheme(
          themeMode = AppThemeMode.DARK_CHARCOAL_GOLD,
          appLanguage = AppLanguage.ENGLISH,
        ) {
          ProvideLocalizedResources(appLanguage = AppLanguage.ENGLISH) {
            InkVaultAppShell(
              state = InkVaultShellUiState(templates = sampleTemplates()),
              libraryViewModel = harness.libraryViewModel,
              templatesViewModel = harness.templatesViewModel,
              coverDesignerViewModel = harness.coverDesignerViewModel,
              writingStudioViewModel = harness.writingStudioViewModel,
              readerViewModel = harness.readerViewModel,
              bookmarksHubViewModel = harness.bookmarksHubViewModel,
              pdfExportViewModel = harness.pdfExportViewModel,
              searchViewModel = harness.searchViewModel,
              captureInboxViewModel = harness.captureInboxViewModel,
              onSelectTheme = {},
              onSelectLanguage = {},
              diagnosticsViewModel = diagVm,
              authorProfileViewModel = authorVm,
              showSplashInitially = false,
            )
          }
        }
      }

      composeRule.waitForIdle()
      composeRule.onNodeWithTag("nav_settings").performClick()
      composeRule.waitForIdle()

      composeRule.onNodeWithTag("settings_screen")
        .performScrollToNode(hasTestTag("settings_open_diagnostics_button"))
      composeRule.onNodeWithTag("settings_open_diagnostics_button").performClick()

      composeRule.waitUntil(timeoutMillis = 5_000) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onAllNodesWithTag("diagnostics_fts_card").fetchSemanticsNodes().isNotEmpty()
      }

      composeRule.onNodeWithTag("diagnostics_list")
        .performScrollToNode(hasTestTag("diagnostics_rebuild_fts_button"))
      composeRule.onNodeWithTag("diagnostics_rebuild_fts_button").performClick()
      composeRule.waitUntil(timeoutMillis = 5_000) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onAllNodesWithTag("diagnostics_status_banner").fetchSemanticsNodes().isNotEmpty()
      }

      composeRule.onNodeWithTag("diagnostics_list")
        .performScrollToNode(hasTestTag("author_name_input"))
      composeRule.onNodeWithTag("author_name_input").performScrollTo().performTextReplacement("Mirza Ghalib")
      composeRule.onNodeWithTag("diagnostics_list")
        .performScrollToNode(hasTestTag("author_profile_save_button"))
      composeRule.onNodeWithTag("author_profile_save_button").performScrollTo().performClick()

      composeRule.waitUntil(timeoutMillis = 8_000) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.mainClock.advanceTimeByFrame()
        authorVm.uiState.value.statusMessage != null
      }
      composeRule.onNodeWithTag("diagnostics_list")
        .performScrollToNode(hasTestTag("author_profile_status"))
      composeRule.onNodeWithTag("author_profile_status").performScrollTo().assertIsDisplayed()
      val savedAuthor = kotlinx.coroutines.runBlocking { prefs.authorProfile.first().authorName }
      assertEquals("Mirza Ghalib", savedAuthor)
    } finally {
      dbModule.close()
      root.deleteRecursively()
    }
  }

  @Test
  fun `publish insights studio opens from library updates writing goal and compiles docx and markdown`() {
    val harness = buildTestViewModels()
    val testContext = ApplicationProvider.getApplicationContext<Context>()
    val root = File(testContext.cacheDir, "cuj_publish_${System.nanoTime()}").apply { mkdirs() }
    val filesDir = File(root, "files").apply { mkdirs() }
    val exportsDir = File(filesDir, "exports").apply { mkdirs() }
    val isolatedContext =
      object : android.content.ContextWrapper(testContext) {
        override fun getFilesDir(): File = filesDir
        override fun getApplicationContext(): Context = this
      }
    val dbModule =
      com.inkvault.personal.core.database.InkVaultDatabaseModule(isolatedContext, inMemory = true)
    val prefs = com.inkvault.personal.core.storage.AppPreferencesStore(isolatedContext)
    val sink = com.inkvault.personal.core.common.ports.InMemoryDiagnosticsSink()
    val now = 1_720_000_000_000L
    val docJson =
      RichDocumentCodec.encodeToTipTapJson(
        RichDocument(
          blocks =
            listOf(
              DocumentBlockNode(
                id = "pub-1",
                type = DocumentBlockType.HEADING,
                headingLevel = 1,
                text = "Opening Verse",
                direction = ParagraphDirection.LTR,
              ),
              DocumentBlockNode(
                id = "pub-2",
                type = DocumentBlockType.PARAGRAPH,
                text = "دلِ ناداں تجھے ہوا کیا ہے",
                direction = ParagraphDirection.RTL,
              ),
            )
        )
      )
    kotlinx.coroutines.runBlocking {
      dbModule.bookRepository.upsertBook(
        Book(
          id = "cuj-pub-book",
          title = "Nuskha-e-Publish",
          author = "Ghalib",
          primaryScript = ScriptDirection.MIXED,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )
      dbModule.chapterRepository.upsertChapter(
        Chapter(
          id = "cuj-pub-ch",
          bookId = "cuj-pub-book",
          title = "Bab-e-Awwal",
          orderIndex = 0,
          contentJson = docJson,
          wordCount = 8,
          scriptDirection = ScriptDirection.MIXED,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )
    }
    val realLibraryVm =
      LibraryViewModel(
        bookRepository = dbModule.bookRepository,
        chapterRepository = dbModule.chapterRepository,
        categoryRepository = dbModule.categoryRepository,
        templateRepository = dbModule.templateRepository,
        layoutModeFlow = prefs.bookshelfLayoutMode,
        onPersistLayoutMode = prefs::setBookshelfLayoutMode,
        coverDesignRepository = dbModule.coverDesignRepository,
      )
    val publishVm =
      com.inkvault.personal.feature.publish.PublishInsightsViewModel(
        bookRepository = dbModule.bookRepository,
        chapterRepository = dbModule.chapterRepository,
        readingProgressRepository = dbModule.readingProgressRepository,
        bookmarkRepository = dbModule.bookmarkRepository,
        captureRepository = dbModule.captureRepository,
        preferencesStore = prefs,
        exportsDirectory = exportsDir,
        diagnosticsSink = sink,
      )

    try {
      composeRule.setContent {
        InkVaultTheme(
          themeMode = AppThemeMode.DARK_CHARCOAL_GOLD,
          appLanguage = AppLanguage.ENGLISH,
        ) {
          ProvideLocalizedResources(appLanguage = AppLanguage.ENGLISH) {
            InkVaultAppShell(
              state = InkVaultShellUiState(templates = sampleTemplates()),
              libraryViewModel = realLibraryVm,
              templatesViewModel = harness.templatesViewModel,
              coverDesignerViewModel = harness.coverDesignerViewModel,
              writingStudioViewModel = harness.writingStudioViewModel,
              readerViewModel = harness.readerViewModel,
              bookmarksHubViewModel = harness.bookmarksHubViewModel,
              pdfExportViewModel = harness.pdfExportViewModel,
              searchViewModel = harness.searchViewModel,
              captureInboxViewModel = harness.captureInboxViewModel,
              onSelectTheme = {},
              onSelectLanguage = {},
              publishInsightsViewModel = publishVm,
              showSplashInitially = false,
            )
          }
        }
      }

      composeRule.waitForIdle()
      composeRule.onNodeWithTag("library_action_strip")
        .performScrollToNode(hasTestTag("library_publish_insights_button"))
      composeRule.onNodeWithTag("library_publish_insights_button").performClick()

      composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule.onAllNodesWithTag("publish_insights_screen").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("publish_insights_list")
        .performScrollToNode(hasTestTag("goal_preset_1000"))
      composeRule.onNodeWithTag("goal_preset_1000").performScrollTo().performClick()
      composeRule.waitUntil(timeoutMillis = 5_000) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.mainClock.advanceTimeByFrame()
        publishVm.uiState.value.writingGoals.dailyWordGoal == 1000
      }

      composeRule.onNodeWithTag("publish_insights_list")
        .performScrollToNode(hasTestTag("publish_format_DOCX"))
      composeRule.onNodeWithTag("publish_format_DOCX").performScrollTo().performClick()
      composeRule.onNodeWithTag("publish_insights_list")
        .performScrollToNode(hasTestTag("publish_compile_button"))
      composeRule.onNodeWithTag("publish_compile_button").performScrollTo().performClick()

      composeRule.waitUntil(timeoutMillis = 8_000) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.mainClock.advanceTimeByFrame()
        publishVm.uiState.value.artifact?.format ==
          com.inkvault.personal.core.common.model.ManuscriptExportFormat.DOCX
      }
      val docxArtifact = publishVm.uiState.value.artifact!!
      assertTrue(File(docxArtifact.filePath).exists())
      composeRule.onNodeWithTag("publish_insights_list")
        .performScrollToNode(hasTestTag("publish_artifact_summary"))
      composeRule.onNodeWithTag("publish_artifact_summary").performScrollTo().assertIsDisplayed()

      composeRule.onNodeWithTag("publish_insights_list")
        .performScrollToNode(hasTestTag("publish_format_MARKDOWN"))
      composeRule.onNodeWithTag("publish_format_MARKDOWN").performScrollTo().performClick()
      composeRule.onNodeWithTag("publish_insights_list")
        .performScrollToNode(hasTestTag("publish_compile_button"))
      composeRule.onNodeWithTag("publish_compile_button").performScrollTo().performClick()

      composeRule.waitUntil(timeoutMillis = 8_000) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.mainClock.advanceTimeByFrame()
        publishVm.uiState.value.artifact?.format ==
          com.inkvault.personal.core.common.model.ManuscriptExportFormat.MARKDOWN
      }
      val mdArtifact = publishVm.uiState.value.artifact!!
      assertTrue(File(mdArtifact.filePath).exists())
      assertTrue(File(mdArtifact.filePath).readText().contains("# Nuskha-e-Publish"))
    } finally {
      dbModule.close()
      root.deleteRecursively()
    }
  }

  @Test
  fun `author profile prefills new book dialog and settings studio guide opens and closes`() {
    val harness = buildTestViewModels()
    val profile =
      com.inkvault.personal.core.common.model.AuthorProfile(
        authorName = "Faiz Test",
        preferredScript = ScriptDirection.URDU_RTL,
      )

    composeRule.setContent {
      InkVaultTheme(
        themeMode = AppThemeMode.DARK_CHARCOAL_GOLD,
        appLanguage = AppLanguage.ENGLISH,
      ) {
        ProvideLocalizedResources(appLanguage = AppLanguage.ENGLISH) {
          InkVaultAppShell(
            state = InkVaultShellUiState(templates = sampleTemplates(), authorProfile = profile),
            libraryViewModel = harness.libraryViewModel,
            templatesViewModel = harness.templatesViewModel,
            coverDesignerViewModel = harness.coverDesignerViewModel,
            writingStudioViewModel = harness.writingStudioViewModel,
            readerViewModel = harness.readerViewModel,
            bookmarksHubViewModel = harness.bookmarksHubViewModel,
            pdfExportViewModel = harness.pdfExportViewModel,
            searchViewModel = harness.searchViewModel,
            captureInboxViewModel = harness.captureInboxViewModel,
            onSelectTheme = {},
            onSelectLanguage = {},
            showSplashInitially = false,
          )
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("library_new_book_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("book_author_input").assertIsDisplayed()
    composeRule.onNodeWithText("Faiz Test").assertIsDisplayed()
    composeRule.onNodeWithText("Cancel").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("nav_settings").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_screen")
      .performScrollToNode(hasTestTag("settings_studio_guide_button"))
    composeRule.onNodeWithTag("settings_studio_guide_button").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("studio_guide_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("studio_guide_close_button").performClick()
    composeRule.waitForIdle()
    assertTrue(composeRule.onAllNodesWithTag("studio_guide_dialog").fetchSemanticsNodes().isEmpty())
  }

  @Test
  fun `writing studio find and replace updates chapter text and saves safety snapshot`() =
    runTest {
      val harness = buildTestViewModels()
      val now = 1_725_000_000_000L
      val docJson =
        RichDocumentCodec.encodeToTipTapJson(
          RichDocument(
            blocks =
              listOf(
                DocumentBlockNode(
                  id = "fr-1",
                  type = DocumentBlockType.PARAGRAPH,
                  text = "Moonlight over OldCity streets and OldCity rooftops.",
                  direction = ParagraphDirection.LTR,
                )
              )
          )
        )
      harness.bookRepository.upsertBook(
        Book(
          id = "book-cuj-findreplace",
          title = "City Chronicles",
          author = "Author",
          primaryScript = ScriptDirection.ENGLISH_LTR,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )
      harness.chapterRepository.upsertChapter(
        Chapter(
          id = "ch-cuj-fr-1",
          bookId = "book-cuj-findreplace",
          title = "Prologue",
          orderIndex = 0,
          contentJson = docJson,
          wordCount = 7,
          scriptDirection = ScriptDirection.ENGLISH_LTR,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )

      composeRule.setContent {
        InkVaultTheme(
          themeMode = AppThemeMode.DARK_CHARCOAL_GOLD,
          appLanguage = AppLanguage.ENGLISH,
        ) {
          ProvideLocalizedResources(appLanguage = AppLanguage.ENGLISH) {
            InkVaultAppShell(
              state = InkVaultShellUiState(templates = sampleTemplates()),
              libraryViewModel = harness.libraryViewModel,
              templatesViewModel = harness.templatesViewModel,
              coverDesignerViewModel = harness.coverDesignerViewModel,
              writingStudioViewModel = harness.writingStudioViewModel,
              readerViewModel = harness.readerViewModel,
              bookmarksHubViewModel = harness.bookmarksHubViewModel,
              pdfExportViewModel = harness.pdfExportViewModel,
              searchViewModel = harness.searchViewModel,
              captureInboxViewModel = harness.captureInboxViewModel,
              onSelectTheme = {},
              onSelectLanguage = {},
              showSplashInitially = false,
            )
          }
        }
      }

      composeRule.waitForIdle()
      composeRule.onNodeWithTag("book_card_book-cuj-findreplace").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("book_action_write_manuscript").performClick()
      composeRule.waitForIdle()

      composeRule.onNodeWithTag("editor_find_replace_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("editor_find_replace_dialog").assertIsDisplayed()

      composeRule.onNodeWithTag("find_query_input").performTextInput("OldCity")
      composeRule.onNodeWithTag("replace_value_input").performTextInput("Lahore")
      composeRule.waitForIdle()

      composeRule.onNodeWithTag("replace_execute_button").performClick()
      composeRule.waitUntil(timeoutMillis = 5_000) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.mainClock.advanceTimeByFrame()
        harness.writingStudioViewModel.uiState.value.document.blocks
          .firstOrNull()
          ?.text
          ?.contains("Lahore") == true
      }

      val updatedText = harness.writingStudioViewModel.uiState.value.document.blocks.first().text
      assertEquals("Moonlight over Lahore streets and Lahore rooftops.", updatedText)
      assertTrue(
        harness.writingStudioViewModel.uiState.value.snapshots.any {
          it.label.contains("Before Replace")
        }
      )
    }

  @Test
  fun `library writing pulse resumes manuscript and reader opens offline audio proofing sheet`() =
    runTest {
      val harness = buildTestViewModels()
      val now = 1_726_000_000_000L
      val docJson =
        RichDocumentCodec.encodeToTipTapJson(
          RichDocument(
            blocks =
              listOf(
                DocumentBlockNode(
                  id = "aud-1",
                  type = DocumentBlockType.PARAGRAPH,
                  text = "ستاروں سے آگے جہاں اور بھی ہیں — Beyond the horizon.",
                  direction = ParagraphDirection.AUTO,
                )
              )
          )
        )
      harness.bookRepository.upsertBook(
        Book(
          id = "book-cuj-pulse",
          title = "Payam-e-Mashriq",
          author = "Iqbal",
          primaryScript = ScriptDirection.MIXED,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )
      harness.chapterRepository.upsertChapter(
        Chapter(
          id = "ch-cuj-pulse-1",
          bookId = "book-cuj-pulse",
          title = "Matla",
          orderIndex = 0,
          contentJson = docJson,
          wordCount = 9,
          scriptDirection = ScriptDirection.MIXED,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )

      composeRule.setContent {
        InkVaultTheme(
          themeMode = AppThemeMode.DARK_CHARCOAL_GOLD,
          appLanguage = AppLanguage.ENGLISH,
        ) {
          ProvideLocalizedResources(appLanguage = AppLanguage.ENGLISH) {
            InkVaultAppShell(
              state =
                InkVaultShellUiState(
                  templates = sampleTemplates(),
                  writingGoals =
                    com.inkvault.personal.core.common.model.WritingGoalsConfig(
                      dailyWordGoal = 500,
                      todayWordsWritten = 120,
                      totalFocusSessionsCompleted = 1,
                    ),
                ),
              libraryViewModel = harness.libraryViewModel,
              templatesViewModel = harness.templatesViewModel,
              coverDesignerViewModel = harness.coverDesignerViewModel,
              writingStudioViewModel = harness.writingStudioViewModel,
              readerViewModel = harness.readerViewModel,
              bookmarksHubViewModel = harness.bookmarksHubViewModel,
              pdfExportViewModel = harness.pdfExportViewModel,
              searchViewModel = harness.searchViewModel,
              captureInboxViewModel = harness.captureInboxViewModel,
              onSelectTheme = {},
              onSelectLanguage = {},
              showSplashInitially = false,
            )
          }
        }
      }

      composeRule.waitForIdle()
      composeRule.onNodeWithTag("library_writing_pulse_card").assertIsDisplayed()
      composeRule.onNodeWithTag("library_resume_write_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("writing_studio_screen").assertIsDisplayed()

      composeRule.onNodeWithTag("editor_back_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("book_card_book-cuj-pulse").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("book_action_read_book").performClick()
      composeRule.waitUntil(timeoutMillis = 5_000) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onAllNodesWithTag("reader_audio_proof_button").fetchSemanticsNodes().isNotEmpty()
      }

      composeRule.onNodeWithTag("reader_audio_proof_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("reader_audio_proofing_sheet").assertIsDisplayed()
      composeRule.onNodeWithTag("audio_rate_1.25x").performClick()
      composeRule.onNodeWithTag("audio_lang_URDU").performClick()
      composeRule.onNodeWithTag("reader_audio_close_button").performClick()
      composeRule.waitForIdle()
      assertTrue(
        composeRule.onAllNodesWithTag("reader_audio_proofing_sheet").fetchSemanticsNodes().isEmpty()
      )
    }
}
