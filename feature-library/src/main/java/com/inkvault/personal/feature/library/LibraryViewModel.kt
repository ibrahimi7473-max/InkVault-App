package com.inkvault.personal.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.BookTemplate
import com.inkvault.personal.core.common.model.BookshelfLayoutMode
import com.inkvault.personal.core.common.model.BookshelfSortOrder
import com.inkvault.personal.core.common.model.Category
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.CoverDesign
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.repository.BookRepository
import com.inkvault.personal.core.common.repository.CategoryRepository
import com.inkvault.personal.core.common.repository.ChapterRepository
import com.inkvault.personal.core.common.repository.CoverDesignRepository
import com.inkvault.personal.core.common.repository.TemplateRepository
import com.inkvault.personal.core.common.text.UrduNormalizer
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LibraryFilter {
  ACTIVE_ALL,
  DRAFT,
  COMPLETED,
  ARCHIVED,
  TRASH,
}

data class LibraryUiState(
  val books: List<Book> = emptyList(),
  val allActiveCount: Int = 0,
  val totalActivePages: Int = 0,
  val categories: List<Category> = emptyList(),
  val templates: List<BookTemplate> = emptyList(),
  val searchQuery: String = "",
  val filter: LibraryFilter = LibraryFilter.ACTIVE_ALL,
  val selectedCategoryId: String? = null,
  val sortOrder: BookshelfSortOrder = BookshelfSortOrder.RECENTLY_EDITED,
  val layoutMode: BookshelfLayoutMode = BookshelfLayoutMode.TWO_COLUMN_GRID,
  val selectedBook: Book? = null,
  val coverDesignsById: Map<String, CoverDesign> = emptyMap(),
)

class LibraryViewModel(
  private val bookRepository: BookRepository,
  private val chapterRepository: ChapterRepository,
  private val categoryRepository: CategoryRepository,
  templateRepository: TemplateRepository,
  private val layoutModeFlow: Flow<BookshelfLayoutMode>,
  private val onPersistLayoutMode: suspend (BookshelfLayoutMode) -> Unit,
  coverDesignRepository: CoverDesignRepository? = null,
) : ViewModel() {

  private val searchQuery = MutableStateFlow("")
  private val selectedFilter = MutableStateFlow(LibraryFilter.ACTIVE_ALL)
  private val selectedCategoryId = MutableStateFlow<String?>(null)
  private val sortOrder = MutableStateFlow(BookshelfSortOrder.RECENTLY_EDITED)
  private val selectedBookId = MutableStateFlow<String?>(null)

  private val filterParamsFlow =
    combine(searchQuery, selectedFilter, selectedCategoryId, sortOrder, selectedBookId) {
      query,
      filter,
      catId,
      sort,
      bookId ->
      FilterParams(query, filter, catId, sort, bookId)
    }

  private val coversFlow: Flow<Map<String, CoverDesign>> =
    coverDesignRepository?.observeCovers()?.map { list -> list.associateBy { it.id } }
      ?: flowOf(emptyMap())

  private val baseDataFlow =
    combine(
      bookRepository.observeBooks(includeDeleted = true),
      categoryRepository.observeCategories(),
      templateRepository.observeTemplates(),
      coversFlow,
    ) { allBooks, categories, templates, coverMap ->
      BaseData(allBooks, categories, templates, coverMap)
    }

  val uiState: StateFlow<LibraryUiState> =
    combine(
        baseDataFlow,
        layoutModeFlow,
        filterParamsFlow,
      ) { base, layoutMode, params ->
        val allBooks = base.books
        val categories = base.categories
        val templates = base.templates
        val coverMap = base.coverMap
        val activeBooks =
          allBooks.filter { it.status == BookStatus.DRAFT || it.status == BookStatus.COMPLETED }
        val normalizedQuery = UrduNormalizer.buildSearchTokens(params.query)
        val filtered =
          allBooks
            .filter { book ->
              when (params.filter) {
                LibraryFilter.ACTIVE_ALL ->
                  book.status == BookStatus.DRAFT || book.status == BookStatus.COMPLETED
                LibraryFilter.DRAFT -> book.status == BookStatus.DRAFT
                LibraryFilter.COMPLETED -> book.status == BookStatus.COMPLETED
                LibraryFilter.ARCHIVED -> book.status == BookStatus.ARCHIVED
                LibraryFilter.TRASH -> book.status == BookStatus.DELETED
              }
            }
            .filter { book ->
              params.categoryId == null || book.categoryId == params.categoryId
            }
            .filter { book ->
              if (normalizedQuery.isBlank()) {
                true
              } else {
                val categoryName =
                  categories.firstOrNull { it.id == book.categoryId }?.name.orEmpty()
                val haystack =
                  UrduNormalizer.buildSearchTokens(
                    "${book.title} ${book.subtitle} ${book.author} ${book.description} $categoryName"
                  )
                haystack.contains(normalizedQuery, ignoreCase = true) ||
                  "${book.title} ${book.subtitle} ${book.author} ${book.description}"
                    .contains(params.query.trim(), ignoreCase = true)
              }
            }

        val sorted =
          when (params.sortOrder) {
            BookshelfSortOrder.RECENTLY_EDITED ->
              filtered.sortedByDescending { it.updatedAtMillis }
            BookshelfSortOrder.RECENTLY_CREATED ->
              filtered.sortedByDescending { it.createdAtMillis }
            BookshelfSortOrder.ALPHABETICAL ->
              filtered.sortedBy { it.title.lowercase() }
            BookshelfSortOrder.CUSTOM ->
              filtered.sortedWith(compareBy<Book> { it.sortOrder }.thenByDescending { it.updatedAtMillis })
          }

        LibraryUiState(
          books = sorted,
          allActiveCount = activeBooks.size,
          totalActivePages = activeBooks.sumOf { it.pageCountEstimate },
          categories = categories,
          templates = templates,
          searchQuery = params.query,
          filter = params.filter,
          selectedCategoryId = params.categoryId,
          sortOrder = params.sortOrder,
          layoutMode = layoutMode,
          selectedBook = allBooks.firstOrNull { it.id == params.selectedBookId },
          coverDesignsById = coverMap,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryUiState(),
      )

  fun setSearchQuery(query: String) {
    searchQuery.value = query
  }

  fun setFilter(filter: LibraryFilter) {
    selectedFilter.value = filter
  }

  fun setCategoryFilter(categoryId: String?) {
    selectedCategoryId.value = categoryId
  }

  fun setSortOrder(order: BookshelfSortOrder) {
    sortOrder.value = order
  }

  fun selectBook(bookId: String?) {
    selectedBookId.value = bookId
  }

  fun toggleLayoutMode() {
    val next =
      if (uiState.value.layoutMode == BookshelfLayoutMode.TWO_COLUMN_GRID) {
        BookshelfLayoutMode.COMPACT_LIST
      } else {
        BookshelfLayoutMode.TWO_COLUMN_GRID
      }
    viewModelScope.launch { onPersistLayoutMode(next) }
  }

  fun createBook(
    title: String,
    subtitle: String,
    author: String,
    categoryId: String?,
    description: String,
    primaryScript: ScriptDirection,
    template: BookTemplate?,
  ) {
    val cleanTitle = title.trim()
    if (cleanTitle.isEmpty()) return
    val now = System.currentTimeMillis()
    val bookId = UUID.randomUUID().toString()
    val nextSort = uiState.value.books.size

    viewModelScope.launch {
      val book =
        Book(
          id = bookId,
          title = cleanTitle,
          subtitle = subtitle.trim(),
          author = author.trim(),
          categoryId = categoryId,
          description = description.trim(),
          status = BookStatus.DRAFT,
          primaryScript = primaryScript,
          defaultFontId = template?.defaultFontId ?: defaultFontForScript(primaryScript),
          pageCountEstimate = 1,
          sortOrder = nextSort,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      bookRepository.upsertBook(book)
      chapterRepository.upsertChapter(
        Chapter(
          id = UUID.randomUUID().toString(),
          bookId = bookId,
          title = if (primaryScript == ScriptDirection.URDU_RTL) "باب اول" else "Chapter 1",
          orderIndex = 0,
          contentJson =
            template?.initialDocumentJson ?: """{"type":"doc","content":[{"type":"paragraph"}]}""",
          plainTextPreview = "",
          wordCount = 0,
          scriptDirection = primaryScript,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )
      selectedBookId.value = bookId
    }
  }

  fun updateBookMetadata(
    existing: Book,
    title: String,
    subtitle: String,
    author: String,
    categoryId: String?,
    description: String,
    primaryScript: ScriptDirection,
  ) {
    val cleanTitle = title.trim()
    if (cleanTitle.isEmpty()) return
    viewModelScope.launch {
      bookRepository.upsertBook(
        existing.copy(
          title = cleanTitle,
          subtitle = subtitle.trim(),
          author = author.trim(),
          categoryId = categoryId,
          description = description.trim(),
          primaryScript = primaryScript,
          updatedAtMillis = System.currentTimeMillis(),
        )
      )
    }
  }

  fun updateBookStatus(bookId: String, status: BookStatus) {
    val deletedAt = if (status == BookStatus.DELETED) System.currentTimeMillis() else null
    viewModelScope.launch {
      bookRepository.updateStatus(bookId = bookId, status = status, deletedAtMillis = deletedAt)
    }
  }

  fun duplicateBook(bookId: String) {
    viewModelScope.launch {
      bookRepository.duplicateBook(bookId = bookId, newBookId = UUID.randomUUID().toString())
    }
  }

  fun deleteBookPermanently(bookId: String) {
    viewModelScope.launch {
      if (selectedBookId.value == bookId) selectedBookId.value = null
      bookRepository.deleteBookPermanently(bookId)
    }
  }

  fun moveBookInCustomOrder(bookId: String, delta: Int) {
    val currentIds = uiState.value.books.map { it.id }.toMutableList()
    val index = currentIds.indexOf(bookId)
    if (index == -1) return
    val targetIndex = (index + delta).coerceIn(0, currentIds.lastIndex)
    if (targetIndex == index) return
    val moved = currentIds.removeAt(index)
    currentIds.add(targetIndex, moved)
    sortOrder.value = BookshelfSortOrder.CUSTOM
    viewModelScope.launch { bookRepository.updateSortOrders(currentIds) }
  }

  fun upsertCategory(existingId: String?, name: String, urduName: String) {
    val cleanName = name.trim()
    if (cleanName.isEmpty()) return
    val now = System.currentTimeMillis()
    viewModelScope.launch {
      val existing = existingId?.let { id -> uiState.value.categories.firstOrNull { it.id == id } }
      categoryRepository.upsertCategory(
        Category(
          id = existing?.id ?: UUID.randomUUID().toString(),
          name = cleanName,
          localizedUrduName = urduName.trim(),
          sortOrder = existing?.sortOrder ?: uiState.value.categories.size,
          createdAtMillis = existing?.createdAtMillis ?: now,
        )
      )
    }
  }

  fun deleteCategory(categoryId: String) {
    if (selectedCategoryId.value == categoryId) selectedCategoryId.value = null
    viewModelScope.launch { categoryRepository.deleteCategory(categoryId) }
  }

  private fun defaultFontForScript(script: ScriptDirection): String =
    when (script) {
      ScriptDirection.URDU_RTL -> "noto_nastaliq_urdu"
      ScriptDirection.ENGLISH_LTR -> "playfair_display"
      ScriptDirection.ROMAN_URDU_LTR,
      ScriptDirection.MIXED -> "inter"
    }

  private data class BaseData(
    val books: List<Book>,
    val categories: List<Category>,
    val templates: List<BookTemplate>,
    val coverMap: Map<String, CoverDesign>,
  )

  private data class FilterParams(
    val query: String,
    val filter: LibraryFilter,
    val categoryId: String?,
    val sortOrder: BookshelfSortOrder,
    val selectedBookId: String?,
  )

  companion object {
    fun factory(
      bookRepository: BookRepository,
      chapterRepository: ChapterRepository,
      categoryRepository: CategoryRepository,
      templateRepository: TemplateRepository,
      layoutModeFlow: Flow<BookshelfLayoutMode>,
      onPersistLayoutMode: suspend (BookshelfLayoutMode) -> Unit,
      coverDesignRepository: CoverDesignRepository? = null,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return LibraryViewModel(
            bookRepository = bookRepository,
            chapterRepository = chapterRepository,
            categoryRepository = categoryRepository,
            templateRepository = templateRepository,
            layoutModeFlow = layoutModeFlow,
            onPersistLayoutMode = onPersistLayoutMode,
            coverDesignRepository = coverDesignRepository,
          )
            as T
        }
      }
  }
}
