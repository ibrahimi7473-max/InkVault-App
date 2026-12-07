package com.inkvault.personal.feature.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.Bookmark
import com.inkvault.personal.core.common.model.ReadingProgress
import com.inkvault.personal.core.common.repository.BookRepository
import com.inkvault.personal.core.common.repository.BookmarkRepository
import com.inkvault.personal.core.common.repository.ReadingProgressRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BookmarkWithBook(
  val bookmark: Bookmark,
  val book: Book?,
)

data class ReadingHistoryItem(
  val book: Book,
  val progress: ReadingProgress,
) {
  val percentComplete: Int
    get() =
      if (progress.totalPagesSnapshot <= 1) 100
      else
        (((progress.lastPageIndex + 1).toFloat() / progress.totalPagesSnapshot.toFloat()) * 100f)
          .toInt()
          .coerceIn(0, 100)
}

data class BookmarksHubUiState(
  val bookmarks: List<BookmarkWithBook> = emptyList(),
  val readingHistory: List<ReadingHistoryItem> = emptyList(),
  val totalReadingSecondsAllBooks: Long = 0L,
)

class BookmarksHubViewModel(
  private val bookRepository: BookRepository,
  private val bookmarkRepository: BookmarkRepository,
  private val readingProgressRepository: ReadingProgressRepository,
) : ViewModel() {

  val uiState: StateFlow<BookmarksHubUiState> =
    combine(
      bookRepository.observeBooks(includeDeleted = false),
      bookmarkRepository.observeAllBookmarks(),
      readingProgressRepository.observeAllProgress(),
    ) { books, bookmarks, progresses ->
      val booksById = books.associateBy { it.id }
      val visibleBookmarks =
        bookmarks
          .filter { booksById.containsKey(it.bookId) }
          .map { BookmarkWithBook(bookmark = it, book = booksById[it.bookId]) }
      val history =
        progresses
          .mapNotNull { prog ->
            booksById[prog.bookId]?.let { book -> ReadingHistoryItem(book = book, progress = prog) }
          }
      BookmarksHubUiState(
        bookmarks = visibleBookmarks,
        readingHistory = history,
        totalReadingSecondsAllBooks = history.sumOf { it.progress.totalReadingSeconds },
      )
    }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BookmarksHubUiState(),
      )

  fun deleteBookmark(bookmarkId: String) {
    viewModelScope.launch { bookmarkRepository.deleteBookmark(bookmarkId) }
  }

  companion object {
    fun factory(
      bookRepository: BookRepository,
      bookmarkRepository: BookmarkRepository,
      readingProgressRepository: ReadingProgressRepository,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return BookmarksHubViewModel(
            bookRepository = bookRepository,
            bookmarkRepository = bookmarkRepository,
            readingProgressRepository = readingProgressRepository,
          ) as T
        }
      }
  }
}
