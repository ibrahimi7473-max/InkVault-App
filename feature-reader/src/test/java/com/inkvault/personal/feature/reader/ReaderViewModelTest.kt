package com.inkvault.personal.feature.reader

import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.Bookmark
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.DocumentBlockNode
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.ReaderThemeChoice
import com.inkvault.personal.core.common.model.ReadingModeLayout
import com.inkvault.personal.core.common.model.ReadingProgress
import com.inkvault.personal.core.common.model.RichDocument
import com.inkvault.personal.core.common.model.RichDocumentCodec
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.pagination.HeuristicTextLayoutMeasurer
import com.inkvault.personal.core.common.repository.BookRepository
import com.inkvault.personal.core.common.repository.BookmarkRepository
import com.inkvault.personal.core.common.repository.ChapterRepository
import com.inkvault.personal.core.common.repository.ReadingProgressRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderViewModelTest {

  private val testDispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `re-paginating with larger font preserves reading anchor block across shifted page indices`() =
    runTest {
      val env = createHarness()
      val blocks =
        (1..28).map { idx ->
          DocumentBlockNode(
            id = "blk-$idx",
            type = if (idx == 1) DocumentBlockType.HEADING else DocumentBlockType.PARAGRAPH,
            headingLevel = 1,
            text =
              "Paragraph $idx — دلِ ناداں تجھے ہوا کیا ہے آخر اس درد کی دوا کیا ہے — Long multilingual line $idx for overflow pagination testing across multiple pages.",
            direction = ParagraphDirection.AUTO,
          )
        }
      val docJson = RichDocumentCodec.encodeToTipTapJson(RichDocument(blocks = blocks))
      env.seedBook(bookId = "b-anchor", contentJson = docJson)

      val vm = env.createReaderViewModel()
      vm.openBook("b-anchor")
      advanceUntilIdle()

      val initialPages = vm.uiState.value.paginatedDocument?.pages.orEmpty()
      assertTrue("Expected multi-page document, got ${initialPages.size}", initialPages.size >= 3)

      // Jump to middle page and capture anchor block
      val targetInitialPage = initialPages.size / 2
      vm.setCurrentPage(targetInitialPage)
      advanceUntilIdle()
      val anchorSlice = initialPages[targetInitialPage].slices.first()

      // Increase font scale substantially -> total pages increase
      vm.setFontScale(1.5f)
      advanceUntilIdle()

      val afterState = vm.uiState.value
      val afterPages = afterState.paginatedDocument?.pages.orEmpty()
      assertTrue(afterPages.size > initialPages.size)
      val currentPage = afterPages[afterState.currentPageIndex]
      assertTrue(
        "Expected current page ${afterState.currentPageIndex} to retain block ${anchorSlice.blockId}",
        currentPage.slices.any { it.blockId == anchorSlice.blockId },
      )
      assertEquals(0, env.chapterWriteAttempts)
      assertEquals(0, env.bookWriteAttempts)
    }

  @Test
  fun `bookmarks toggle and reading progress persist and resume last read page`() =
    runTest {
      val env = createHarness()
      val blocks =
        (1..16).map { idx ->
          DocumentBlockNode(
            id = "b-$idx",
            type = DocumentBlockType.PARAGRAPH,
            text = "Couplet $idx — ہر تمنا دل سے رخصت ہو گئی اب تو آ جا اب تو خلوت ہو گئی — stanza $idx.",
            direction = ParagraphDirection.RTL,
          )
        }
      env.seedBook(
        bookId = "b-resume",
        contentJson = RichDocumentCodec.encodeToTipTapJson(RichDocument(blocks = blocks)),
      )

      val vm1 = env.createReaderViewModel()
      vm1.openBook("b-resume")
      advanceUntilIdle()

      vm1.setReaderTheme(ReaderThemeChoice.DARK_CHARCOAL_GOLD)
      vm1.setReadingMode(ReadingModeLayout.VERTICAL_CONTINUOUS)
      vm1.setCurrentPage(2)
      vm1.saveBookmarkAtCurrentPage("Recite tonight")
      vm1.flushReadingSession(extraSeconds = 90L)
      advanceUntilIdle()

      assertTrue(vm1.uiState.value.isCurrentPageBookmarked)
      assertEquals("Recite tonight", vm1.uiState.value.currentPageBookmark?.note)

      // Reopen in fresh ViewModel -> verifies last page, theme, mode, and cumulative time resume
      val vm2 = env.createReaderViewModel()
      vm2.openBook("b-resume")
      advanceUntilIdle()

      val resumed = vm2.uiState.value
      assertEquals(2, resumed.currentPageIndex)
      assertEquals(ReaderThemeChoice.DARK_CHARCOAL_GOLD, resumed.readerTheme)
      assertEquals(ReadingModeLayout.VERTICAL_CONTINUOUS, resumed.readingMode)
      assertEquals(90L, resumed.totalReadingSeconds)
      assertTrue(resumed.sessionsCount >= 2)

      // Toggle removes bookmark
      vm2.toggleBookmarkCurrentPage()
      advanceUntilIdle()
      assertFalse(vm2.uiState.value.isCurrentPageBookmarked)
    }

  private fun createHarness() = object {
    val books = MutableStateFlow<List<Book>>(emptyList())
    val chapters = MutableStateFlow<List<Chapter>>(emptyList())
    val bookmarks = MutableStateFlow<List<Bookmark>>(emptyList())
    val progresses = MutableStateFlow<List<ReadingProgress>>(emptyList())

    var bookWriteAttempts = 0
    var chapterWriteAttempts = 0

    val bookRepo =
      object : BookRepository {
        override fun observeBooks(includeDeleted: Boolean): Flow<List<Book>> = books

        override fun observeBookById(bookId: String): Flow<Book?> =
          books.map { list -> list.firstOrNull { it.id == bookId } }

        override suspend fun upsertBook(book: Book) {
          bookWriteAttempts++
        }

        override suspend fun updateStatus(bookId: String, status: BookStatus, deletedAtMillis: Long?) {
          bookWriteAttempts++
        }

        override suspend fun updateSortOrders(orderedIds: List<String>) {
          bookWriteAttempts++
        }

        override suspend fun duplicateBook(bookId: String, newBookId: String, copyTitleSuffix: String) {
          bookWriteAttempts++
        }

        override suspend fun assignCoverDesign(bookId: String, coverDesignId: String?) {
          bookWriteAttempts++
        }

        override suspend fun updatePageCountEstimate(bookId: String, pageCountEstimate: Int) {
          bookWriteAttempts++
        }

        override suspend fun deleteBookPermanently(bookId: String) {
          bookWriteAttempts++
        }
      }

    val chapterRepo =
      object : ChapterRepository {
        override fun observeChaptersForBook(bookId: String): Flow<List<Chapter>> =
          chapters.map { list -> list.filter { it.bookId == bookId }.sortedBy { it.orderIndex } }

        override suspend fun getChapterById(chapterId: String): Chapter? =
          chapters.value.firstOrNull { it.id == chapterId }

        override suspend fun upsertChapter(chapter: Chapter) {
          chapterWriteAttempts++
        }

        override suspend fun updateChapterOrders(bookId: String, orderedChapterIds: List<String>) {
          chapterWriteAttempts++
        }

        override suspend fun deleteChapter(chapterId: String) {
          chapterWriteAttempts++
        }
      }

    val bookmarkRepo =
      object : BookmarkRepository {
        override fun observeAllBookmarks(): Flow<List<Bookmark>> = bookmarks

        override fun observeBookmarksForBook(bookId: String): Flow<List<Bookmark>> =
          bookmarks.map { list -> list.filter { it.bookId == bookId }.sortedBy { it.pageIndex } }

        override suspend fun upsertBookmark(bookmark: Bookmark) {
          bookmarks.value = bookmarks.value.filterNot { it.id == bookmark.id } + bookmark
        }

        override suspend fun deleteBookmark(bookmarkId: String) {
          bookmarks.value = bookmarks.value.filterNot { it.id == bookmarkId }
        }
      }

    val progressRepo =
      object : ReadingProgressRepository {
        override fun observeAllProgress(): Flow<List<ReadingProgress>> = progresses

        override fun observeProgressForBook(bookId: String): Flow<ReadingProgress?> =
          progresses.map { list -> list.firstOrNull { it.bookId == bookId } }

        override suspend fun getProgressForBook(bookId: String): ReadingProgress? =
          progresses.value.firstOrNull { it.bookId == bookId }

        override suspend fun upsertProgress(progress: ReadingProgress) {
          progresses.value = progresses.value.filterNot { it.bookId == progress.bookId } + progress
        }
      }

    fun seedBook(bookId: String, contentJson: String) {
      val now = 1_700_000_000_000L
      books.value =
        listOf(
          Book(
            id = bookId,
            title = "Kulliyat",
            primaryScript = ScriptDirection.MIXED,
            createdAtMillis = now,
            updatedAtMillis = now,
          )
        )
      chapters.value =
        listOf(
          Chapter(
            id = "ch-1",
            bookId = bookId,
            title = "Bab-e-Awwal",
            orderIndex = 0,
            contentJson = contentJson,
            wordCount = 120,
            createdAtMillis = now,
            updatedAtMillis = now,
          )
        )
    }

    fun createReaderViewModel(): ReaderViewModel =
      ReaderViewModel(
        bookRepository = bookRepo,
        chapterRepository = chapterRepo,
        bookmarkRepository = bookmarkRepo,
        readingProgressRepository = progressRepo,
        measurer = HeuristicTextLayoutMeasurer(),
        paginationDispatcher = testDispatcher,
      )
  }
}
