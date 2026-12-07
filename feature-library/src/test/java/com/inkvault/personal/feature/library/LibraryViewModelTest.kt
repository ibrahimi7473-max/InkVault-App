package com.inkvault.personal.feature.library

import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.BookTemplate
import com.inkvault.personal.core.common.model.BookTemplateKind
import com.inkvault.personal.core.common.model.BookshelfLayoutMode
import com.inkvault.personal.core.common.model.BookshelfSortOrder
import com.inkvault.personal.core.common.model.Category
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.repository.BookRepository
import com.inkvault.personal.core.common.repository.CategoryRepository
import com.inkvault.personal.core.common.repository.ChapterRepository
import com.inkvault.personal.core.common.repository.TemplateRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {

  private val dispatcher = UnconfinedTestDispatcher()

  private class FakeBookRepository : BookRepository {
    val books = MutableStateFlow<List<Book>>(emptyList())

    override fun observeBooks(includeDeleted: Boolean): Flow<List<Book>> =
      books.map { list ->
        if (includeDeleted) list else list.filterNot { it.status == BookStatus.DELETED }
      }

    override fun observeBookById(bookId: String): Flow<Book?> =
      books.map { list -> list.firstOrNull { it.id == bookId } }

    override suspend fun upsertBook(book: Book) {
      books.value = books.value.filterNot { it.id == book.id } + book
    }

    override suspend fun updateStatus(bookId: String, status: BookStatus, deletedAtMillis: Long?) {
      books.value =
        books.value.map {
          if (it.id == bookId) it.copy(status = status, deletedAtMillis = deletedAtMillis) else it
        }
    }

    override suspend fun updateSortOrders(orderedIds: List<String>) {
      val indexMap = orderedIds.withIndex().associate { it.value to it.index }
      books.value =
        books.value.map { book ->
          val idx = indexMap[book.id]
          if (idx != null) book.copy(sortOrder = idx) else book
        }
    }

    override suspend fun duplicateBook(
      bookId: String,
      newBookId: String,
      copyTitleSuffix: String,
    ) {
      val original = books.value.firstOrNull { it.id == bookId } ?: return
      books.value =
        books.value +
          original.copy(
            id = newBookId,
            title = original.title + copyTitleSuffix,
            status = BookStatus.DRAFT,
          )
    }

    override suspend fun assignCoverDesign(bookId: String, coverDesignId: String?) {
      books.value =
        books.value.map {
          if (it.id == bookId) it.copy(coverDesignId = coverDesignId) else it
        }
    }

    override suspend fun updatePageCountEstimate(bookId: String, pageCountEstimate: Int) {
      books.value =
        books.value.map {
          if (it.id == bookId) it.copy(pageCountEstimate = pageCountEstimate) else it
        }
    }

    override suspend fun deleteBookPermanently(bookId: String) {
      books.value = books.value.filterNot { it.id == bookId }
    }
  }

  private class FakeChapterRepository : ChapterRepository {
    val chapters = MutableStateFlow<List<Chapter>>(emptyList())

    override fun observeChaptersForBook(bookId: String): Flow<List<Chapter>> =
      chapters.map { list -> list.filter { it.bookId == bookId } }

    override suspend fun getChapterById(chapterId: String): Chapter? =
      chapters.value.firstOrNull { it.id == chapterId }

    override suspend fun upsertChapter(chapter: Chapter) {
      chapters.value = chapters.value.filterNot { it.id == chapter.id } + chapter
    }

    override suspend fun updateChapterOrders(bookId: String, orderedChapterIds: List<String>) = Unit

    override suspend fun deleteChapter(chapterId: String) {
      chapters.value = chapters.value.filterNot { it.id == chapterId }
    }
  }

  private class FakeCategoryRepository : CategoryRepository {
    val categories = MutableStateFlow<List<Category>>(emptyList())

    override fun observeCategories(): Flow<List<Category>> = categories

    override suspend fun upsertCategory(category: Category) {
      categories.value = categories.value.filterNot { it.id == category.id } + category
    }

    override suspend fun deleteCategory(categoryId: String) {
      categories.value = categories.value.filterNot { it.id == categoryId }
    }
  }

  private class FakeTemplateRepository(initial: List<BookTemplate>) : TemplateRepository {
    private val templates = MutableStateFlow(initial)

    override fun observeTemplates(): Flow<List<BookTemplate>> = templates

    override suspend fun upsertTemplate(template: BookTemplate) {
      templates.value = templates.value.filterNot { it.id == template.id } + template
    }

    override suspend fun deleteCustomTemplate(templateId: String) {
      templates.value = templates.value.filterNot { it.id == templateId && !it.isBuiltIn }
    }
  }

  private val builtInTemplates =
    listOf(
      BookTemplate(
        id = "tpl_blank",
        name = "Blank Book",
        kind = BookTemplateKind.BLANK_BOOK,
        description = "Clean slate",
        defaultScript = ScriptDirection.MIXED,
        defaultFontId = "inter",
        initialDocumentJson = """{"type":"doc","content":[{"type":"paragraph"}]}""",
        isBuiltIn = true,
        createdAtMillis = 1L,
        updatedAtMillis = 1L,
      ),
      BookTemplate(
        id = "tpl_shayari",
        name = "Shayari Collection",
        kind = BookTemplateKind.SHAYARI_COLLECTION,
        description = "Couplets",
        defaultScript = ScriptDirection.URDU_RTL,
        defaultFontId = "noto_nastaliq_urdu",
        initialDocumentJson = """{"type":"doc","content":[{"type":"paragraph"}]}""",
        isBuiltIn = true,
        createdAtMillis = 1L,
        updatedAtMillis = 1L,
      ),
    )

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `createBook seeds initial chapter and supports Urdu search, status filters, sorting, duplication, and categories`() =
    runTest {
      val bookRepo = FakeBookRepository()
      val chapterRepo = FakeChapterRepository()
      val categoryRepo = FakeCategoryRepository()
      val templateRepo = FakeTemplateRepository(builtInTemplates)
      val layoutFlow = MutableStateFlow(BookshelfLayoutMode.TWO_COLUMN_GRID)

      val vm =
        LibraryViewModel(
          bookRepository = bookRepo,
          chapterRepository = chapterRepo,
          categoryRepository = categoryRepo,
          templateRepository = templateRepo,
          layoutModeFlow = layoutFlow,
          onPersistLayoutMode = { layoutFlow.value = it },
        )
      backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

      // Category CRUD
      vm.upsertCategory(existingId = null, name = "Ghazals", urduName = "غزلیات")
      val categoryId = vm.uiState.value.categories.first().id

      // Create Urdu RTL book from Shayari template
      vm.createBook(
        title = "کلیاتِ سخن",
        subtitle = "منتخب کلام",
        author = "احمد",
        categoryId = categoryId,
        description = "Personal Urdu shayari",
        primaryScript = ScriptDirection.URDU_RTL,
        template = builtInTemplates[1],
      )
      // Create English book
      vm.createBook(
        title = "Autumn Letters",
        subtitle = "Journal 2026",
        author = "Zayd",
        categoryId = null,
        description = "Personal thoughts",
        primaryScript = ScriptDirection.ENGLISH_LTR,
        template = builtInTemplates[0],
      )

      assertEquals(2, vm.uiState.value.allActiveCount)
      assertEquals(2, vm.uiState.value.totalActivePages)
      assertEquals(2, chapterRepo.chapters.value.size)
      assertTrue(chapterRepo.chapters.value.any { it.title == "باب اول" })
      assertTrue(chapterRepo.chapters.value.any { it.title == "Chapter 1" })

      // Urdu search without diacritic (کلیات matches کلیاتِ)
      vm.setSearchQuery("کلیات")
      assertEquals(1, vm.uiState.value.books.size)
      assertEquals("کلیاتِ سخن", vm.uiState.value.books.first().title)
      vm.setSearchQuery("")

      // Alphabetical sort
      vm.setSortOrder(BookshelfSortOrder.ALPHABETICAL)
      assertEquals("Autumn Letters", vm.uiState.value.books.first().title)

      // Custom sort reordering
      val secondId = vm.uiState.value.books[1].id
      vm.moveBookInCustomOrder(secondId, -1)
      assertEquals(BookshelfSortOrder.CUSTOM, vm.uiState.value.sortOrder)
      assertEquals(secondId, vm.uiState.value.books.first().id)

      // Layout toggle
      vm.toggleLayoutMode()
      assertEquals(BookshelfLayoutMode.COMPACT_LIST, vm.uiState.value.layoutMode)

      // Duplicate book
      vm.duplicateBook(secondId)
      assertEquals(3, vm.uiState.value.allActiveCount)
      assertTrue(vm.uiState.value.books.any { it.title == "کلیاتِ سخن (Copy)" })

      // Status transitions: Completed, Archived, Trash, Delete Permanently
      val targetId = vm.uiState.value.books.first { it.title == "Autumn Letters" }.id
      vm.updateBookStatus(targetId, BookStatus.COMPLETED)
      vm.setFilter(LibraryFilter.COMPLETED)
      assertEquals(1, vm.uiState.value.books.size)

      vm.updateBookStatus(targetId, BookStatus.ARCHIVED)
      vm.setFilter(LibraryFilter.ARCHIVED)
      assertEquals(1, vm.uiState.value.books.size)

      vm.updateBookStatus(targetId, BookStatus.DELETED)
      vm.setFilter(LibraryFilter.TRASH)
      assertEquals(1, vm.uiState.value.books.size)

      vm.deleteBookPermanently(targetId)
      assertTrue(vm.uiState.value.books.isEmpty())

      // Delete category resets category filter if active
      vm.setFilter(LibraryFilter.ACTIVE_ALL)
      vm.setCategoryFilter(categoryId)
      assertEquals(categoryId, vm.uiState.value.selectedCategoryId)
      vm.deleteCategory(categoryId)
      assertNull(vm.uiState.value.selectedCategoryId)
      assertFalse(vm.uiState.value.categories.any { it.id == categoryId })
    }
}
